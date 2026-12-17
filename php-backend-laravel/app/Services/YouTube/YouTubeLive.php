<?php

declare(strict_types=1);

namespace App\Services\YouTube;

use App\Events\MatchUpdated;
use App\Models\LiveMatch;
use App\Models\MatchStream;
use App\Models\User;
use App\Models\YouTubeConnection;
use App\Services\Membership\MemberEntitlements;
use App\Support\Membership\MemberFeature;
use App\Support\PlatformRules;
use Illuminate\Support\Facades\Log;

/**
 * YouTube Live for matches: a scorer connects their own YouTube channel once, then goes live
 * from the phone. Haraan creates the broadcast on THEIR channel and hands the phone an RTMPS
 * address + stream key; the video goes phone → YouTube and never touches this server.
 *
 * Who may go live: the match's scorer (its creator — the same rule as score-action and live
 * commentary), while the match isn't finished, with YouTube Live on in /control.
 *
 * Every way a stream ends goes through {@see self::end()}, which finishes the broadcast on
 * YouTube after the response (so a finishing scorer never waits on Google) and nudges the match
 * channel so open match pages drop the player.
 */
final class YouTubeLive
{
    /** How often the streaming phone reports in. */
    public const HEARTBEAT_SECONDS = 20;

    public function __construct(
        private readonly YouTubeApi $api,
        private readonly MemberEntitlements $entitlements,
    ) {}

    /** YouTube Live can run at all right now (switch on and the OAuth client configured). */
    public static function available(): bool
    {
        return PlatformRules::bool('youtube.enabled') && YouTubeApi::configured();
    }

    // ── Channel connection ───────────────────────────────────────────────────────────────

    /** @return array<string, mixed> what the app shows on the Connect YouTube card */
    public function connectionState(User $user): array
    {
        $row = YouTubeConnection::query()->where('user_id', $user->id)->first();

        return [
            'available' => self::available(),
            // The plan gate (Hero at launch). The app shows a lock and the upgrade sheet.
            'allowed' => $this->entitlements->allows($user, MemberFeature::MATCHES_YOUTUBE_LIVE),
            'connected' => $row !== null && ! $row->isRevoked(),
            'needsReconnect' => $row !== null && $row->isRevoked(),
            'channelId' => $row?->channel_id,
            'channelTitle' => $row?->channel_title,
            'channelThumbnail' => $row?->channel_thumbnail,
            // null = not checked; false = turn live on at youtube.com/features and wait 24 h.
            'liveEnabled' => $row?->live_enabled,
        ];
    }

    /**
     * Connect (or reconnect) a channel from the app's one-time server auth code. Needs the
     * plan feature too: connecting is only ever a step towards going live.
     *
     * @return array<string, mixed>
     *
     * @throws YouTubeRefused
     */
    public function connect(User $user, string $authCode): array
    {
        $this->assertAvailable();
        $this->entitlements->authorize($user, MemberFeature::MATCHES_YOUTUBE_LIVE);

        $tokens = $this->api->exchangeCode($authCode);
        if (! in_array(YouTubeApi::SCOPE, explode(' ', $tokens['scope']), true)) {
            throw new YouTubeRefused('Haraan needs permission to manage your YouTube live streams. Connect again and tick the YouTube box.', 'scope_missing', 422);
        }

        $existing = YouTubeConnection::query()->where('user_id', $user->id)->first();
        // Google returns a refresh token only on a fresh consent. The app forces one, but if it
        // ever comes back without, an existing grant for this player is still good.
        $refresh = $tokens['refresh_token'] ?? ($existing !== null && ! $existing->isRevoked() ? (string) $existing->refresh_token : null);
        if ($refresh === null || $refresh === '') {
            throw new YouTubeRefused('Google didn’t give Haraan lasting access. Remove Haraan at myaccount.google.com/permissions, then connect again.', 'no_refresh_token', 422);
        }

        $channel = $this->api->myChannel($tokens['access_token']);
        if ($channel === null) {
            throw new YouTubeRefused('This Google account doesn’t have a YouTube channel yet. Create one in the YouTube app, then connect again.', 'no_channel', 422);
        }

        $liveEnabled = $this->api->liveEnabled($tokens['access_token']);

        if ($existing !== null && $tokens['refresh_token'] !== null && (string) $existing->refresh_token !== $tokens['refresh_token']) {
            $this->api->revoke((string) $existing->refresh_token);
        }

        YouTubeConnection::query()->updateOrCreate(['user_id' => $user->id], [
            'channel_id' => $channel['id'],
            'channel_title' => mb_substr($channel['title'], 0, 200),
            'channel_thumbnail' => $channel['thumbnail'],
            'refresh_token' => $refresh,
            'live_enabled' => $liveEnabled,
            'live_checked_at' => now(),
            'connected_at' => now(),
            'revoked_at' => null,
        ]);

        return $this->connectionState($user);
    }

    /**
     * Ask YouTube again whether live is on (after the player turned it on).
     *
     * @return array<string, mixed>
     *
     * @throws YouTubeRefused
     */
    public function recheck(User $user): array
    {
        $this->assertAvailable();
        $row = $this->connection($user);
        $live = $this->api->liveEnabled($this->api->accessToken($row));
        $row->forceFill(['live_enabled' => $live, 'live_checked_at' => now()])->save();

        return $this->connectionState($user);
    }

    /** Disconnect: end the player's streams, revoke the grant at Google, forget the channel. */
    public function disconnect(User $user): void
    {
        // Finished on YouTube now, while the grant still works (the after-response copy queued
        // by end() then finds no connection and does nothing).
        MatchStream::query()->open()->where('user_id', $user->id)->get()
            ->each(function (MatchStream $s): void {
                $this->end($s, 'streamer');
                $this->finishOnYouTube($s->id);
            });

        $row = YouTubeConnection::query()->where('user_id', $user->id)->first();
        if ($row === null) {
            return;
        }
        $token = (string) $row->refresh_token;
        $row->delete();
        $this->api->revoke($token);
    }

    // ── Streams ──────────────────────────────────────────────────────────────────────────

    /**
     * Create a broadcast on the scorer's channel for this match and hand back where to send video.
     *
     * @return array<string, mixed>
     *
     * @throws YouTubeRefused
     */
    public function start(User $user, LiveMatch $match): array
    {
        if ((int) $match->user_id !== (int) $user->id) {
            throw new YouTubeRefused('Only the match’s scorer can stream it.', 'not_scorer', 403);
        }
        if ($match->isFinished()) {
            throw new YouTubeRefused('This match has finished.', 'match_finished', 422);
        }
        $this->assertAvailable();
        // The plan gate — before YouTube is touched.
        $this->entitlements->authorize($user, MemberFeature::MATCHES_YOUTUBE_LIVE);
        if ($match->is_private && ! PlatformRules::bool('youtube.private_matches')) {
            throw new YouTubeRefused('Streaming isn’t available on private matches.', 'private_match', 422);
        }

        $row = $this->connection($user);
        if ($row->live_enabled === false) {
            // Checked before: ask YouTube again — the 24 hours may be over.
            $this->recheck($user);
            $row->refresh();
            if ($row->live_enabled === false) {
                throw new YouTubeRefused('Live streaming isn’t turned on for your YouTube channel yet. Turn it on at youtube.com/features — new channels then wait 24 hours.', 'live_not_enabled', 409);
            }
        }
        if (! YouTubeQuota::canStartBroadcast()) {
            throw new YouTubeRefused('YouTube Live is busy today. Please try again tomorrow.', 'quota', 503);
        }

        $token = $this->api->accessToken($row);

        // One stream per match: a second phone (or a restart after a crash) replaces the old one.
        MatchStream::query()->open()->where('match_id', $match->id)->get()
            ->each(fn (MatchStream $s) => $this->end($s, 'restarted', notify: false));

        $privacy = $match->is_private ? 'unlisted' : PlatformRules::string('youtube.default_privacy');
        $privacy = in_array($privacy, ['public', 'unlisted'], true) ? $privacy : 'public';
        $title = $this->title($match);

        $broadcastId = null;
        try {
            $broadcast = $this->api->createBroadcast($token, $title, $this->description($match), $privacy);
            $broadcastId = $broadcast['id'];
            $stream = $this->api->createStream($token, $title);
            $this->api->bind($token, $broadcastId, $stream['id']);
        } catch (YouTubeRefused $e) {
            if ($e->reason === 'live_not_enabled') {
                $row->forceFill(['live_enabled' => false, 'live_checked_at' => now()])->save();
            }
            if ($broadcastId !== null) {
                try {
                    $this->api->deleteBroadcast($token, $broadcastId);
                } catch (YouTubeRefused) {
                    // Auto-stop never fires for a broadcast that never went live; it stays
                    // "upcoming" on their channel. Rare, harmless, and they can delete it.
                }
            }
            throw $e;
        }

        if ($stream['url'] === '' || $stream['key'] === '') {
            throw new YouTubeRefused('YouTube didn’t give a stream address. Please try again.', 'youtube_error', 502);
        }

        $row->forceFill(['live_enabled' => true, 'live_checked_at' => now()])->save();

        $session = MatchStream::create([
            'match_id' => $match->id,
            'user_id' => $user->id,
            'source' => 'phone',
            'broadcast_id' => $broadcastId,
            'stream_id' => $stream['id'],
            'video_id' => $broadcastId,
            'privacy' => $privacy,
            'ingest_url' => $stream['url'],
            'stream_key' => $stream['key'],
            'status' => MatchStream::STATUS_CREATED,
            'last_heartbeat_at' => now(),
        ]);

        return $this->streamerPayload($session);
    }

    /**
     * The streaming phone reporting in. `connected` = its RTMP connection to YouTube is up.
     * Answers whether it should keep streaming: this is how a phone learns its stream was
     * ended by the match finishing, /control, or another phone.
     *
     * @return array<string, mixed>
     */
    public function heartbeat(MatchStream $stream, bool $connected): array
    {
        if (! $stream->isEnded()) {
            $match = $stream->match;
            if (! PlatformRules::bool('youtube.enabled')) {
                $this->end($stream, 'switched_off');
            } elseif ($match === null || $match->isFinished()) {
                $this->end($stream, 'match_finished');
            }
        }

        if ($stream->isEnded()) {
            return $this->offAir($stream);
        }

        $wentLive = $connected && $stream->status === MatchStream::STATUS_CREATED;
        $stream->forceFill([
            'last_heartbeat_at' => now(),
            'status' => $wentLive ? MatchStream::STATUS_LIVE : $stream->status,
            'started_at' => $wentLive ? now() : $stream->started_at,
        ])->save();

        if ($wentLive) {
            MatchUpdated::dispatch($stream->match_id);
        }

        return [
            'stream' => $stream->id,
            'onAir' => true,
            'status' => $stream->status,
            'videoId' => $stream->video_id,
        ];
    }

    /** The open stream on this match, or null. Ends one whose phone went quiet. */
    public function current(LiveMatch $match): ?MatchStream
    {
        $stream = MatchStream::query()->open()->where('match_id', $match->id)->latest('id')->first();
        if ($stream === null) {
            return null;
        }

        $lastSeen = $stream->last_heartbeat_at ?? $stream->created_at;
        if ($lastSeen === null || $lastSeen->lt(now()->subMinutes(PlatformRules::int('youtube.stale_minutes')))) {
            $this->end($stream, 'stale');

            return null;
        }

        return $stream;
    }

    /**
     * What match pages need to show the video. Only once the phone's video is actually
     * reaching YouTube — never an empty "waiting" player.
     *
     * @return array{live: bool, videoId: string|null, watchUrl: string|null, channel: string|null}
     */
    public function publicState(LiveMatch $match): array
    {
        $stream = (! PlatformRules::bool('youtube.enabled') || $match->isFinished()) ? null : $this->current($match);
        $live = $stream !== null && $stream->status === MatchStream::STATUS_LIVE;

        return [
            'live' => $live,
            'videoId' => $live ? $stream->video_id : null,
            'watchUrl' => $live ? $stream->watchUrl() : null,
            'channel' => $live ? YouTubeConnection::query()->where('user_id', $stream->user_id)->value('channel_title') : null,
        ];
    }

    /** Close every open stream on a match (it finished). */
    public function endForMatch(LiveMatch|int $match): void
    {
        $id = $match instanceof LiveMatch ? $match->id : $match;
        MatchStream::query()->open()->where('match_id', $id)->get()
            ->each(fn (MatchStream $s) => $this->end($s, 'match_finished'));
    }

    /** The one way a stream ends. Safe to call twice. */
    public function end(MatchStream $stream, string $reason, bool $notify = true): void
    {
        if ($stream->isEnded()) {
            return;
        }

        $wasLive = $stream->status === MatchStream::STATUS_LIVE;
        $stream->forceFill([
            'status' => MatchStream::STATUS_ENDED,
            'ended_at' => now(),
            'ended_reason' => $reason,
        ])->save();

        $id = $stream->id;
        dispatch(fn () => app(self::class)->finishOnYouTube($id))->afterResponse();

        if ($notify && $wasLive) {
            MatchUpdated::dispatch($stream->match_id);
        }
    }

    /**
     * Finish the broadcast on the channel: "complete" if it went live (the replay stays on
     * their channel), deleted if it never did. Never throws — YouTube's auto-stop ends a
     * live broadcast on its own a minute after video stops anyway.
     */
    public function finishOnYouTube(int $streamId): void
    {
        $stream = MatchStream::query()->find($streamId);
        if ($stream === null || $stream->broadcast_id === null) {
            return;
        }
        $row = YouTubeConnection::query()->where('user_id', $stream->user_id)->first();
        if ($row === null || $row->isRevoked()) {
            return;
        }

        try {
            $token = $this->api->accessToken($row);
            try {
                $this->api->complete($token, (string) $stream->broadcast_id);
            } catch (YouTubeRefused $e) {
                if ($e->reason !== 'invalid_transition') {
                    throw $e;
                }
                // Never went live (or already complete): delete only one that never went live.
                if ($stream->started_at === null) {
                    $this->api->deleteBroadcast($token, (string) $stream->broadcast_id);
                }
            }
        } catch (YouTubeRefused $e) {
            $stream->forceFill(['last_error' => mb_substr($e->getMessage(), 0, 300)])->save();
            Log::info('youtube.finish_failed', ['stream' => $stream->id, 'reason' => $e->reason]);
        }
    }

    /** @return array<string, mixed> what the streaming phone needs */
    public function streamerPayload(MatchStream $stream): array
    {
        return [
            'stream' => $stream->id,
            'onAir' => true,
            'status' => $stream->status,
            'ingestUrl' => (string) $stream->ingest_url,
            'streamKey' => (string) $stream->stream_key,
            'videoId' => $stream->video_id,
            'watchUrl' => $stream->watchUrl(),
            'privacy' => $stream->privacy,
            'heartbeatSeconds' => self::HEARTBEAT_SECONDS,
        ];
    }

    /** @return array<string, mixed> */
    private function offAir(MatchStream $stream): array
    {
        return [
            'stream' => $stream->id,
            'onAir' => false,
            'reason' => $stream->ended_reason,
            'message' => match ($stream->ended_reason) {
                'match_finished' => 'The match finished, so the stream ended.',
                'switched_off' => 'YouTube Live has been switched off for now.',
                'restarted' => 'You went live from another phone.',
                'admin' => 'Haraan ended your stream.',
                'stale' => 'This phone stopped responding, so the stream was ended.',
                default => 'Your stream has ended.',
            },
        ];
    }

    /** @throws YouTubeRefused */
    private function assertAvailable(): void
    {
        if (! PlatformRules::bool('youtube.enabled')) {
            throw new YouTubeRefused('YouTube Live is switched off for now.', 'youtube_off', 503);
        }
        if (! YouTubeApi::configured()) {
            throw new YouTubeRefused('YouTube Live isn’t available right now. Try again later.', 'unavailable', 503);
        }
    }

    /** @throws YouTubeRefused */
    private function connection(User $user): YouTubeConnection
    {
        $row = YouTubeConnection::query()->where('user_id', $user->id)->first();
        if ($row === null) {
            throw new YouTubeRefused('Connect your YouTube channel first.', 'not_connected', 409);
        }
        if ($row->isRevoked()) {
            throw new YouTubeRefused('Your YouTube connection has expired. Connect YouTube again.', 'reconnect', 409);
        }

        return $row;
    }

    private function title(LiveMatch $match): string
    {
        $title = trim((string) ($match->title ?? ''));
        if ($title === '') {
            $title = trim((string) $match->home).' vs '.trim((string) $match->away);
        }

        return mb_substr($title, 0, 80).' · Live';
    }

    private function description(LiveMatch $match): string
    {
        $lines = ['Streamed live with Haraan.'];
        if (! $match->is_private) {
            $lines[] = 'Live score and scorecard: '.route('site.gamehub.actionboard.match', ['id' => $match->id]);
        }

        return implode("\n\n", $lines);
    }
}
