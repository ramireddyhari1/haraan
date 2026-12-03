<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\AppSetting;
use App\Models\Event;
use App\Models\HostProfile;
use App\Models\MemberPlan;
use App\Models\User;
use App\Support\ContentCache;
use App\Support\JwtService;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Tests\TestCase;

/**
 * /api/events and /api/config are polled by every open app, so their shared parts are cached
 * (ContentCache). These pin the two things that must never go wrong: an admin save is
 * served at once, and one viewer's personal flags never leak into another's response.
 */
class PolledScreenCacheTest extends TestCase
{
    use RefreshDatabase;

    private function user(string $email): User
    {
        return User::create(['name' => $email, 'email' => $email, 'password' => bcrypt('secret'), 'role' => 'user', 'status' => 'active']);
    }

    private function token(User $user): string
    {
        return JwtService::issue(['sub' => $user->id], (string) config('app.jwt_secret', env('JWT_SECRET', 'change_me')));
    }

    private function event(User $host, string $title): Event
    {
        return Event::create([
            'title' => $title, 'category' => 'Music', 'venue' => 'Quake Arena', 'city' => 'Hyderabad',
            'date' => now()->addWeek(), 'time' => '19:00', 'price' => 499, 'status' => 'published',
            'partner_id' => $host->id,
        ]);
    }

    public function test_the_events_list_is_shared_but_an_event_save_is_served_at_once(): void
    {
        $event = $this->event($this->user('host@example.test'), 'Old Title');
        $this->getJson('/api/events')->assertJsonPath('data.0.title', 'Old Title');

        // A write that skips the model (no save hook) is served from the cache: proof it is cached.
        DB::table('events')->where('id', $event->id)->update(['title' => 'Raw Write']);
        $this->getJson('/api/events')->assertJsonPath('data.0.title', 'Old Title');

        // A real save (what /control does) drops the cache.
        $event->refresh()->update(['title' => 'New Title']);
        $this->getJson('/api/events')->assertJsonPath('data.0.title', 'New Title');
    }

    public function test_a_ticket_tier_save_drops_the_events_list(): void
    {
        $event = $this->event($this->user('host@example.test'), 'Show');
        $this->getJson('/api/events')->assertOk();

        DB::table('events')->where('id', $event->id)->update(['title' => 'Renamed']);
        $event->slots()->create(['label' => 'Evening', 'starts_at' => now()->addWeek(), 'ends_at' => now()->addWeek()->addHours(3)]);

        $this->getJson('/api/events')->assertJsonPath('data.0.title', 'Renamed');
    }

    public function test_following_a_host_is_per_viewer_on_the_shared_list(): void
    {
        $host = $this->user('host@example.test');
        HostProfile::create(['user_id' => $host->id, 'slug' => 'quake', 'display_name' => 'Quake', 'about' => 'Gigs', 'is_public' => true]);
        $this->event($host, 'Show');
        $fan = $this->user('fan@example.test');
        $other = $this->user('other@example.test');
        DB::table('host_followers')->insert(['host_id' => $host->id, 'user_id' => $fan->id]);

        // The fan warms the cache first; their flag must not reach anyone else.
        $this->withToken($this->token($fan))->getJson('/api/events')->assertJsonPath('data.0.host.isFollowing', true);
        $this->withToken($this->token($other))->getJson('/api/events')->assertJsonPath('data.0.host.isFollowing', false);
        $this->withoutToken()->getJson('/api/events')->assertJsonPath('data.0.host.isFollowing', false);
    }

    public function test_a_search_is_never_cached(): void
    {
        $event = $this->event($this->user('host@example.test'), 'Rock Night');
        $this->getJson('/api/events?search=Rock')->assertJsonCount(1, 'data');

        DB::table('events')->where('id', $event->id)->update(['title' => 'Jazz Night']);
        $this->getJson('/api/events?search=Rock')->assertJsonCount(0, 'data');
    }

    public function test_membership_and_setting_saves_drop_the_cached_config_parts(): void
    {
        $calls = 0;
        $build = function () use (&$calls): int { return ++$calls; };

        ContentCache::remember('config', 'probe', 60, $build);
        ContentCache::remember('config', 'probe', 60, $build);
        $this->assertSame(1, $calls, 'second read is served from the cache');

        MemberPlan::query()->firstOrFail()->touch();   // the banner's plan catalogue
        ContentCache::remember('config', 'probe', 60, $build);
        $this->assertSame(2, $calls, 'a plan save drops it');

        AppSetting::set('membership.promo_title', 'Go Pro', 'membership');   // /control membership settings
        ContentCache::remember('config', 'probe', 60, $build);
        $this->assertSame(3, $calls, 'a settings save drops it');

        $this->getJson('/api/config')->assertOk()->assertJsonStructure(['membership_promo']);
    }
}
