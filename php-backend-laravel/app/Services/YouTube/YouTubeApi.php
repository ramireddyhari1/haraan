<?php

declare(strict_types=1);

namespace App\Services\YouTube;

use App\Models\YouTubeConnection;
use Illuminate\Http\Client\ConnectionException;
use Illuminate\Http\Client\Response;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\Http;

/**
 * The few Google OAuth and YouTube Data API v3 calls YouTube Live needs, over plain HTTP
 * (no Google SDK). Every call that costs quota is counted in {@see YouTubeQuota}.
 *
 * OAuth uses the same WEB client as Google sign-in (`services.google.client_id`) plus its
 * secret (`services.google.client_secret`, env GOOGLE_CLIENT_SECRET): the app asks Google for a
 * one-time server auth code for that client, and only the server can turn it into a refresh
 * token. The refresh token never goes back to a phone.
 */
final class YouTubeApi
{
    public const SCOPE = 'https://www.googleapis.com/auth/youtube.force-ssl';

    private const TOKEN_URL = 'https://oauth2.googleapis.com/token';

    private const REVOKE_URL = 'https://oauth2.googleapis.com/revoke';

    private const API = 'https://www.googleapis.com/youtube/v3';

    public static function configured(): bool
    {
        return (string) config('services.google.client_id') !== ''
            && (string) config('services.google.client_secret') !== '';
    }

    /**
     * Turn the app's one-time server auth code into tokens.
     *
     * @return array{access_token: string, refresh_token: ?string, expires_in: int, scope: string}
     *
     * @throws YouTubeRefused
     */
    public function exchangeCode(string $code): array
    {
        try {
            $res = Http::asForm()->timeout(15)->post(self::TOKEN_URL, [
                'code' => $code,
                'client_id' => (string) config('services.google.client_id'),
                'client_secret' => (string) config('services.google.client_secret'),
                'grant_type' => 'authorization_code',
                // Server auth codes minted on Android carry no redirect URI.
                'redirect_uri' => '',
            ]);
        } catch (ConnectionException) {
            throw new YouTubeRefused('Couldn’t reach Google. Check your internet and try again.', 'google_unreachable', 502);
        }

        if (! $res->ok() || (string) $res->json('access_token') === '') {
            throw new YouTubeRefused('Google didn’t accept that sign-in. Please try connecting again.', 'code_rejected', 422);
        }

        return [
            'access_token' => (string) $res->json('access_token'),
            'refresh_token' => $res->json('refresh_token') !== null ? (string) $res->json('refresh_token') : null,
            'expires_in' => (int) ($res->json('expires_in') ?? 3600),
            'scope' => (string) ($res->json('scope') ?? ''),
        ];
    }

    /**
     * A short-lived access token for a connected channel, cached until just before it expires.
     *
     * @throws YouTubeRefused 'reconnect' when the player has taken Haraan's access away
     */
    public function accessToken(YouTubeConnection $connection): string
    {
        if ($connection->isRevoked()) {
            throw self::reconnect();
        }

        $key = 'youtube:access:'.$connection->id.':'.substr(hash('sha256', (string) $connection->refresh_token), 0, 16);
        $cached = Cache::get($key);
        if (is_string($cached) && $cached !== '') {
            return $cached;
        }

        try {
            $res = Http::asForm()->timeout(15)->post(self::TOKEN_URL, [
                'client_id' => (string) config('services.google.client_id'),
                'client_secret' => (string) config('services.google.client_secret'),
                'grant_type' => 'refresh_token',
                'refresh_token' => (string) $connection->refresh_token,
            ]);
        } catch (ConnectionException) {
            throw new YouTubeRefused('Couldn’t reach YouTube. Check your internet and try again.', 'google_unreachable', 502);
        }

        if ($res->status() === 400 || $res->status() === 401) {
            if ((string) $res->json('error') === 'invalid_grant') {
                $connection->forceFill(['revoked_at' => now()])->save();
                throw self::reconnect();
            }
        }
        $token = (string) ($res->json('access_token') ?? '');
        if (! $res->ok() || $token === '') {
            throw new YouTubeRefused('YouTube isn’t answering right now. Try again in a minute.', 'youtube_error', 502);
        }

        Cache::put($key, $token, max(60, (int) ($res->json('expires_in') ?? 3600) - 120));

        return $token;
    }

    /** Best effort: tell Google to drop the grant. Never throws. */
    public function revoke(string $refreshToken): void
    {
        try {
            Http::asForm()->timeout(10)->post(self::REVOKE_URL, ['token' => $refreshToken]);
        } catch (\Throwable) {
            // The row is deleted either way; the player can also remove access in their Google account.
        }
    }

    /**
     * The channel the token belongs to, or null when the Google account has no channel yet.
     *
     * @return array{id: string, title: string, thumbnail: ?string}|null
     */
    public function myChannel(string $accessToken): ?array
    {
        $res = $this->call($accessToken, 'get', '/channels', ['part' => 'snippet', 'mine' => 'true'], null, 1);
        $item = $res->json('items.0');
        if (! is_array($item) || ! isset($item['id'])) {
            return null;
        }

        return [
            'id' => (string) $item['id'],
            'title' => (string) ($item['snippet']['title'] ?? ''),
            'thumbnail' => $item['snippet']['thumbnails']['default']['url'] ?? null,
        ];
    }

    /** Whether YouTube lets this channel live stream (it must be turned on once, then waits 24 h). */
    public function liveEnabled(string $accessToken): bool
    {
        try {
            $this->call($accessToken, 'get', '/liveBroadcasts', ['part' => 'id', 'mine' => 'true', 'maxResults' => 1], null, 1);
        } catch (YouTubeRefused $e) {
            if ($e->reason === 'live_not_enabled') {
                return false;
            }
            throw $e;
        }

        return true;
    }

    /**
     * Create the broadcast (the video viewers watch). Auto-start/stop: it goes live when video
     * arrives and ends itself when the video stops, so a phone that dies never leaves it running.
     *
     * @return array{id: string}
     */
    public function createBroadcast(string $accessToken, string $title, string $description, string $privacy): array
    {
        $res = $this->call($accessToken, 'post', '/liveBroadcasts', ['part' => 'snippet,status,contentDetails'], [
            'snippet' => [
                'title' => mb_substr($title, 0, 100),
                'description' => mb_substr($description, 0, 4900),
                'scheduledStartTime' => now()->toIso8601ZuluString(),
            ],
            'status' => [
                'privacyStatus' => $privacy,
                'selfDeclaredMadeForKids' => false,
            ],
            'contentDetails' => [
                'enableAutoStart' => true,
                'enableAutoStop' => true,
                'enableDvr' => true,
                'latencyPreference' => 'ultraLow',
                'monitorStream' => ['enableMonitorStream' => false],
            ],
        ], 50);

        return ['id' => (string) $res->json('id')];
    }

    /**
     * Create the ingest point the phone pushes video into.
     *
     * @return array{id: string, url: string, key: string}
     */
    public function createStream(string $accessToken, string $title): array
    {
        $res = $this->call($accessToken, 'post', '/liveStreams', ['part' => 'snippet,cdn,contentDetails'], [
            'snippet' => ['title' => mb_substr($title, 0, 100)],
            'cdn' => ['ingestionType' => 'rtmp', 'resolution' => 'variable', 'frameRate' => 'variable'],
            'contentDetails' => ['isReusable' => false],
        ], 50);

        $info = (array) $res->json('cdn.ingestionInfo');
        // RTMPS keeps the stream key off the wire in clear text; plain RTMP only as a fallback.
        $url = (string) ($info['rtmpsIngestionAddress'] ?? $info['ingestionAddress'] ?? '');

        return ['id' => (string) $res->json('id'), 'url' => $url, 'key' => (string) ($info['streamName'] ?? '')];
    }

    public function bind(string $accessToken, string $broadcastId, string $streamId): void
    {
        $this->call($accessToken, 'post', '/liveBroadcasts/bind', ['id' => $broadcastId, 'streamId' => $streamId, 'part' => 'id'], null, 50);
    }

    /** Move a live broadcast to "complete" (the video stays on the channel as a replay). */
    public function complete(string $accessToken, string $broadcastId): void
    {
        $this->call($accessToken, 'post', '/liveBroadcasts/transition', ['broadcastStatus' => 'complete', 'id' => $broadcastId, 'part' => 'status'], null, 50);
    }

    /** Remove a broadcast that never went live, so no empty "upcoming" video sits on the channel. */
    public function deleteBroadcast(string $accessToken, string $broadcastId): void
    {
        $this->call($accessToken, 'delete', '/liveBroadcasts', ['id' => $broadcastId], null, 50);
    }

    /**
     * @param  array<string, mixed>  $query
     * @param  array<string, mixed>|null  $body
     *
     * @throws YouTubeRefused
     */
    private function call(string $accessToken, string $method, string $path, array $query, ?array $body, int $units): Response
    {
        $url = self::API.$path.'?'.http_build_query($query);
        try {
            $request = Http::withToken($accessToken)->acceptJson()->timeout(20);
            $res = match ($method) {
                'post' => $body === null ? $request->withBody('', 'application/json')->post($url) : $request->post($url, $body),
                'delete' => $request->delete($url),
                default => $request->get($url),
            };
        } catch (ConnectionException) {
            throw new YouTubeRefused('Couldn’t reach YouTube. Check your internet and try again.', 'google_unreachable', 502);
        } finally {
            // Google charges for the attempt, answered or not.
            YouTubeQuota::spend($units);
        }

        if ($res->successful()) {
            return $res;
        }

        throw self::refusalFor($res);
    }

    private static function refusalFor(Response $res): YouTubeRefused
    {
        $reason = (string) ($res->json('error.errors.0.reason') ?? $res->json('error.status') ?? '');
        if ($res->status() === 401) {
            return self::reconnect();
        }

        return match ($reason) {
            'liveStreamingNotEnabled', 'livePermissionBlocked' => new YouTubeRefused(
                'Live streaming isn’t turned on for your YouTube channel yet. Turn it on at youtube.com/features — new channels then wait 24 hours.',
                'live_not_enabled', 409,
            ),
            'insufficientLivePermissions' => new YouTubeRefused(
                'This YouTube channel isn’t allowed to live stream right now. Check youtube.com/features.',
                'live_not_allowed', 409,
            ),
            'quotaExceeded', 'dailyLimitExceeded', 'rateLimitExceeded', 'userRequestsExceedRateLimit' => new YouTubeRefused(
                'YouTube Live is busy right now. Please try again in a little while.',
                'quota', 503,
            ),
            'invalidTransition', 'redundantTransition' => new YouTubeRefused('Not live on YouTube.', 'invalid_transition', 409),
            // The grant lacks the YouTube permission (it was unticked on Google's consent screen).
            'authError', 'insufficientPermissions', 'ACCESS_TOKEN_SCOPE_INSUFFICIENT' => self::reconnect(),
            default => new YouTubeRefused('YouTube said no to that. Please try again in a minute.', 'youtube_error', 502),
        };
    }

    private static function reconnect(): YouTubeRefused
    {
        return new YouTubeRefused('Your YouTube connection has expired. Connect YouTube again.', 'reconnect', 409);
    }
}
