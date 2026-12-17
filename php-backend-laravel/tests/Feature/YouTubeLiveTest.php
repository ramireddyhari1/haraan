<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\MatchStream;
use App\Models\User;
use App\Models\YouTubeConnection;
use App\Services\MatchCompletion;
use App\Services\Membership\MemberEntitlements;
use App\Services\YouTube\YouTubeApi;
use App\Services\YouTube\YouTubeQuota;
use App\Support\PlatformRules;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Http\Client\Request as HttpRequest;
use Illuminate\Support\Facades\Http;
use Tests\Feature\Membership\MembershipFixtures;
use Tests\TestCase;

/**
 * YouTube Live: a scorer connects their own channel, goes live on a match, the match page shows
 * the video once the phone's feed is up, and every way a stream can end ends it on YouTube.
 */
class YouTubeLiveTest extends TestCase
{
    use MembershipFixtures;
    use RefreshDatabase;

    /** What liveBroadcasts.list answers: a channel with live turned on, or not. */
    private bool $liveEnabled = true;

    private bool $transitionWorks = true;

    /** @var list<string> */
    private array $calls = [];

    protected function setUp(): void
    {
        parent::setUp();
        $this->configureRazorpay();
        config([
            'services.google.client_id' => 'web-client.apps.googleusercontent.com',
            'services.google.client_secret' => 'web-secret',
        ]);

        Http::fake(function (HttpRequest $request) {
            $url = $request->url();
            $this->calls[] = $request->method().' '.preg_replace('/\?.*/', '', $url);

            if (str_starts_with($url, 'https://oauth2.googleapis.com/token')) {
                if (($request->data()['grant_type'] ?? '') === 'authorization_code') {
                    return ($request->data()['code'] ?? '') === 'good-code'
                        ? Http::response(['access_token' => 'at-1', 'refresh_token' => 'rt-1', 'expires_in' => 3600, 'scope' => 'openid '.YouTubeApi::SCOPE])
                        : Http::response(['error' => 'invalid_grant'], 400);
                }

                return ($request->data()['refresh_token'] ?? '') === 'rt-1'
                    ? Http::response(['access_token' => 'at-2', 'expires_in' => 3600])
                    : Http::response(['error' => 'invalid_grant'], 400);
            }
            if (str_starts_with($url, 'https://oauth2.googleapis.com/revoke')) {
                return Http::response([]);
            }
            if (str_contains($url, '/youtube/v3/channels')) {
                return Http::response(['items' => [['id' => 'UC123', 'snippet' => ['title' => 'Kadapa Cricket', 'thumbnails' => ['default' => ['url' => 'https://yt3/x.jpg']]]]]]);
            }
            if (str_contains($url, '/youtube/v3/liveBroadcasts/bind')) {
                return Http::response(['id' => 'vid123']);
            }
            if (str_contains($url, '/youtube/v3/liveBroadcasts/transition')) {
                return $this->transitionWorks
                    ? Http::response(['id' => 'vid123', 'status' => ['lifeCycleStatus' => 'complete']])
                    : Http::response(['error' => ['code' => 403, 'errors' => [['reason' => 'invalidTransition']]]], 403);
            }
            if (str_contains($url, '/youtube/v3/liveBroadcasts')) {
                if ($request->method() === 'GET') {
                    return $this->liveEnabled
                        ? Http::response(['items' => []])
                        : Http::response(['error' => ['code' => 403, 'errors' => [['reason' => 'liveStreamingNotEnabled']]]], 403);
                }
                if ($request->method() === 'DELETE') {
                    return Http::response(null, 204);
                }

                return Http::response(['id' => 'vid123', 'snippet' => ['title' => $request->data()['snippet']['title'] ?? '']]);
            }
            if (str_contains($url, '/youtube/v3/liveStreams')) {
                return Http::response(['id' => 'stream-1', 'cdn' => ['ingestionInfo' => [
                    'ingestionAddress' => 'rtmp://a.rtmp.youtube.com/live2',
                    'rtmpsIngestionAddress' => 'rtmps://a.rtmps.youtube.com/live2',
                    'streamName' => 'abcd-efgh-ijkl',
                ]]]);
            }

            return Http::response([], 404);
        });
    }

    public function test_a_player_connects_their_channel_and_the_refresh_token_is_stored_encrypted(): void
    {
        $user = $this->hero();

        $this->asMember($user)->getJson('/api/youtube')
            ->assertOk()->assertJsonPath('connected', false)->assertJsonPath('available', true);

        $this->asMember($user)->postJson('/api/youtube/connect', ['auth_code' => 'good-code'])
            ->assertOk()
            ->assertJsonPath('connected', true)
            ->assertJsonPath('channelTitle', 'Kadapa Cricket')
            ->assertJsonPath('liveEnabled', true)
            ->assertJsonMissingPath('refresh_token');

        $row = YouTubeConnection::query()->where('user_id', $user->id)->firstOrFail();
        $this->assertSame('rt-1', $row->refresh_token);
        $this->assertNotSame('rt-1', \DB::table('youtube_connections')->value('refresh_token'));
        $this->assertSame(2, YouTubeQuota::used());
    }

    public function test_a_bad_code_and_a_channel_without_live_are_explained(): void
    {
        $user = $this->hero();
        $this->asMember($user)->postJson('/api/youtube/connect', ['auth_code' => 'bad'])
            ->assertStatus(422)->assertJsonPath('code', 'code_rejected');

        $this->liveEnabled = false;
        $this->asMember($user)->postJson('/api/youtube/connect', ['auth_code' => 'good-code'])
            ->assertOk()->assertJsonPath('liveEnabled', false);

        $match = $this->match($user);
        $this->asMember($user)->postJson("/api/matches/{$match->id}/stream")
            ->assertStatus(409)->assertJsonPath('code', 'live_not_enabled');
        $this->assertSame(0, MatchStream::count());

        // They turned it on and waited: the next go-live checks again and works.
        $this->liveEnabled = true;
        $this->asMember($user)->postJson("/api/matches/{$match->id}/stream")->assertCreated();
    }

    public function test_go_live_creates_a_broadcast_and_the_match_page_shows_it_once_video_arrives(): void
    {
        $user = $this->connected();
        $match = $this->match($user);

        $res = $this->asMember($user)->postJson("/api/matches/{$match->id}/stream")
            ->assertCreated()
            ->assertJsonPath('ingestUrl', 'rtmps://a.rtmps.youtube.com/live2')
            ->assertJsonPath('streamKey', 'abcd-efgh-ijkl')
            ->assertJsonPath('videoId', 'vid123')
            ->assertJsonPath('privacy', 'public');
        $streamId = (int) $res->json('stream');

        // Created but no video yet: viewers see nothing.
        $this->getJson("/api/live-matches/{$match->id}")->assertJsonPath('youtubeStream.live', false);
        $this->getJson("/api/live-matches/{$match->id}/pulse")->assertJsonPath('youtube', null);

        $this->asMember($user)->postJson("/api/matches/{$match->id}/stream/{$streamId}/heartbeat", ['connected' => true])
            ->assertOk()->assertJsonPath('onAir', true)->assertJsonPath('status', 'live');

        $this->getJson("/api/live-matches/{$match->id}")
            ->assertJsonPath('youtubeStream.live', true)
            ->assertJsonPath('youtubeStream.videoId', 'vid123')
            ->assertJsonPath('youtubeStream.channel', 'Kadapa Cricket')
            ->assertJsonMissingPath('youtubeStream.streamKey');
        $this->getJson("/api/live-matches/{$match->id}/pulse")->assertJsonPath('youtube', 'vid123');
        // The website plays it under the scoreboard, on every tab, with no stream secrets.
        foreach (['', '/scorecard'] as $tab) {
            $this->get("/gamehub/actionboard/match/{$match->id}{$tab}")->assertOk()
                ->assertSee('data-yt-keep="vid123"', false)
                ->assertSee('youtube-nocookie.com/embed/vid123', false)
                ->assertSee('LIVE on Kadapa Cricket')
                ->assertDontSee('abcd-efgh-ijkl');
        }

        $this->asMember($user)->deleteJson("/api/matches/{$match->id}/stream/{$streamId}")
            ->assertOk()->assertJsonPath('onAir', false);
        $this->assertContains('POST https://www.googleapis.com/youtube/v3/liveBroadcasts/transition', $this->calls);
        $this->getJson("/api/live-matches/{$match->id}")->assertJsonPath('youtubeStream.live', false);
        $this->get("/gamehub/actionboard/match/{$match->id}")->assertOk()->assertDontSee('youtube-nocookie.com/embed', false);
    }

    public function test_other_sports_pages_show_the_stream_too(): void
    {
        $user = $this->connected();
        $match = LiveMatch::create(['sport' => 'football', 'status' => 'live', 'home' => 'KDK', 'away' => 'NLW', 'title' => 'KDK vs NLW']);
        $match->forceFill(['user_id' => $user->id])->save();
        $streamId = (int) $this->asMember($user)->postJson("/api/matches/{$match->id}/stream")->assertCreated()->json('stream');
        $this->asMember($user)->postJson("/api/matches/{$match->id}/stream/{$streamId}/heartbeat", ['connected' => true])->assertOk();

        $this->get("/gamehub/actionboard/match/{$match->id}")->assertOk()
            ->assertSee('class="smx-yt"', false)
            ->assertSee('youtube-nocookie.com/embed/vid123', false);
    }

    public function test_only_the_scorer_may_stream_and_private_matches_go_unlisted(): void
    {
        $owner = $this->connected();
        $other = $this->player();
        $match = $this->match($owner);

        $this->asMember($other)->postJson("/api/matches/{$match->id}/stream")
            ->assertStatus(403)->assertJsonPath('code', 'not_scorer');

        $match->forceFill(['is_private' => true])->save();
        $this->asMember($owner)->postJson("/api/matches/{$match->id}/stream")
            ->assertCreated()->assertJsonPath('privacy', 'unlisted');

        PlatformRules::save(['youtube.private_matches' => false]);
        $this->asMember($owner)->postJson("/api/matches/{$match->id}/stream")
            ->assertStatus(422)->assertJsonPath('code', 'private_match');
    }

    public function test_not_connected_and_switched_off_are_refused_before_youtube_is_called(): void
    {
        $user = $this->hero();
        $match = $this->match($user);

        $this->asMember($user)->postJson("/api/matches/{$match->id}/stream")
            ->assertStatus(409)->assertJsonPath('code', 'not_connected');

        PlatformRules::save(['youtube.enabled' => false]);
        $this->asMember($user)->postJson("/api/matches/{$match->id}/stream")
            ->assertStatus(503)->assertJsonPath('code', 'youtube_off');
        $this->assertSame([], $this->calls);
    }

    public function test_finishing_the_match_ends_the_stream_and_the_phone_hears_why(): void
    {
        $user = $this->connected();
        $match = $this->match($user);
        $streamId = (int) $this->asMember($user)->postJson("/api/matches/{$match->id}/stream")->json('stream');

        app(MatchCompletion::class)->finish($match);

        $stream = MatchStream::query()->findOrFail($streamId);
        $this->assertSame('match_finished', $stream->ended_reason);
        $this->asMember($user)->postJson("/api/matches/{$match->id}/stream/{$streamId}/heartbeat", ['connected' => true])
            ->assertOk()->assertJsonPath('onAir', false)->assertJsonPath('reason', 'match_finished');
    }

    public function test_a_phone_that_goes_quiet_is_ended_and_a_never_live_broadcast_is_deleted(): void
    {
        $user = $this->connected();
        $match = $this->match($user);
        $streamId = (int) $this->asMember($user)->postJson("/api/matches/{$match->id}/stream")->json('stream');
        $this->transitionWorks = false;

        $this->travel(PlatformRules::int('youtube.stale_minutes') + 1)->minutes();
        $this->getJson("/api/live-matches/{$match->id}")->assertJsonPath('youtubeStream.live', false);

        $this->assertSame('stale', MatchStream::query()->findOrFail($streamId)->ended_reason);
        $this->assertContains('DELETE https://www.googleapis.com/youtube/v3/liveBroadcasts', $this->calls);
    }

    public function test_going_live_again_replaces_the_old_stream(): void
    {
        $user = $this->connected();
        $match = $this->match($user);
        $first = (int) $this->asMember($user)->postJson("/api/matches/{$match->id}/stream")->json('stream');
        $second = (int) $this->asMember($user)->postJson("/api/matches/{$match->id}/stream")->json('stream');

        $this->assertNotSame($first, $second);
        $this->assertSame('restarted', MatchStream::query()->findOrFail($first)->ended_reason);
        $this->assertSame(1, MatchStream::query()->open()->count());
    }

    public function test_a_revoked_grant_asks_to_reconnect_and_quota_is_guarded(): void
    {
        $user = $this->connected();
        $match = $this->match($user);
        YouTubeConnection::query()->where('user_id', $user->id)->firstOrFail()->forceFill(['refresh_token' => 'gone'])->save();

        $this->asMember($user)->postJson("/api/matches/{$match->id}/stream")
            ->assertStatus(409)->assertJsonPath('code', 'reconnect');
        $this->asMember($user)->getJson('/api/youtube')->assertJsonPath('needsReconnect', true);

        $this->asMember($user)->postJson('/api/youtube/connect', ['auth_code' => 'good-code'])->assertJsonPath('connected', true);
        YouTubeQuota::spend(PlatformRules::int('youtube.daily_quota') - 100);
        $this->asMember($user)->postJson("/api/matches/{$match->id}/stream")
            ->assertStatus(503)->assertJsonPath('code', 'quota');
    }

    public function test_disconnect_ends_streams_and_revokes_the_grant(): void
    {
        $user = $this->connected();
        $match = $this->match($user);
        $streamId = (int) $this->asMember($user)->postJson("/api/matches/{$match->id}/stream")->json('stream');

        $this->asMember($user)->deleteJson('/api/youtube')->assertOk()->assertJsonPath('connected', false);

        $this->assertSame(0, YouTubeConnection::count());
        $this->assertNotNull(MatchStream::query()->findOrFail($streamId)->ended_at);
        $this->assertContains('POST https://oauth2.googleapis.com/revoke', $this->calls);
    }

    public function test_youtube_live_is_part_of_hero(): void
    {
        $free = $this->player();
        $match = $this->match($free);

        $this->asMember($free)->getJson('/api/youtube')->assertJsonPath('allowed', false);
        $this->asMember($free)->postJson('/api/youtube/connect', ['auth_code' => 'good-code'])
            ->assertStatus(403)->assertJsonPath('code', 'upgrade_required')->assertJsonPath('upgrade_plan', 'hero');

        $this->paidSubscription($free, 'pro');
        MemberEntitlements::flush();
        $this->asMember($free)->postJson("/api/matches/{$match->id}/stream")
            ->assertStatus(403)->assertJsonPath('feature', 'matches.youtube_live');
        $this->assertSame([], $this->calls);

        $this->paidSubscription($free, 'hero');
        MemberEntitlements::flush();
        $this->asMember($free)->getJson('/api/youtube')->assertJsonPath('allowed', true);
        $this->asMember($free)->postJson('/api/youtube/connect', ['auth_code' => 'good-code'])->assertOk();
        $this->asMember($free)->postJson("/api/matches/{$match->id}/stream")->assertCreated();
    }

    private function hero(): User
    {
        $user = $this->player();
        $this->paidSubscription($user, 'hero');
        MemberEntitlements::flush();

        return $user;
    }

    private function connected(): User
    {
        $user = $this->hero();
        $this->asMember($user)->postJson('/api/youtube/connect', ['auth_code' => 'good-code'])->assertOk();
        $this->calls = [];

        return $user;
    }

    private function match(User $owner): LiveMatch
    {
        $match = LiveMatch::create(['sport' => 'cricket', 'status' => 'live', 'home' => 'KDK', 'away' => 'NLW', 'title' => 'KDK vs NLW']);
        $match->forceFill(['user_id' => $owner->id])->save();

        return $match;
    }
}
