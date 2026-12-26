<?php

namespace Tests\Feature\Web;

use App\Models\Event;
use App\Models\HomeBlock;
use App\Models\LiveMatch;
use App\Models\StoreProduct;
use App\Models\User;
use App\Support\PlatformRules;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Tests\TestCase;

/** The website's phone pages carry what the app's Events, Pulse and Store tabs do. */
class AppParityPagesTest extends TestCase
{
    use RefreshDatabase;

    private function event(string $title, string $category, int $days, array $more = []): Event
    {
        $host = User::firstOrCreate(['email' => 'host@haraan.test'], ['name' => 'Host', 'password' => bcrypt('secret123'), 'role' => 'PARTNER', 'status' => 'active']);

        return Event::create(array_merge([
            'partner_id' => $host->id,
            'title' => $title, 'category' => $category, 'date' => now()->addDays($days),
            'time' => '7:00 PM', 'venue' => 'Town Hall', 'location' => 'Vijayawada',
            'price' => 100, 'status' => 'published',
        ], $more));
    }

    public function test_events_and_store_carry_the_three_lanes(): void
    {
        foreach (['/events' => 'Events', '/gamehub' => 'Pulse', '/store' => 'Store'] as $path => $label) {
            $html = $this->get($path)->assertOk()->getContent();
            // Pulse has a second strip inside its own phone bar; CSS shows one at a time.
            $this->assertSame($path === '/gamehub' ? 2 : 1, substr_count($html, 'class="lanes"'), $path);
            $this->assertMatchesRegularExpression('~lanes__tab is-on"[^>]*>.*?<span>'.$label.'</span>~s', $html);
        }
    }

    public function test_a_category_with_only_finished_events_is_not_offered(): void
    {
        $this->event('Live tonight', 'MUSIC', 3);
        $this->event('City fair', 'FESTIVAL', 5, ['is_sold_out' => true]);
        $this->event('Old comedy night', 'COMEDY', -20);

        $this->get('/events')->assertOk()
            ->assertSee('data-cat="music"', false)
            ->assertSee('data-cat="festival"', false)
            ->assertDontSee('data-cat="comedy"', false)
            ->assertSee('SOLD OUT');
    }

    public function test_pulse_shows_the_panels_edited_in_control(): void
    {
        HomeBlock::query()->delete();
        HomeBlock::create(['type' => 'tile_group', 'title' => 'Run it', 'sort_order' => 1, 'is_active' => true, 'config' => [
            'color' => 'red;background:url(x)', 'hero_text' => 'Run it on Haraan',
            'items' => [['title' => 'Score your match', 'action' => 'create_match'], ['title' => 'Odd link', 'action' => 'url', 'url' => 'javascript:alert(1)']],
        ]]);
        HomeBlock::create(['type' => 'promo_cards', 'title' => 'Hidden rail', 'sort_order' => 2, 'is_active' => false, 'config' => ['items' => [['title' => 'Nope', 'action' => 'store']]]]);

        $this->get('/gamehub')->assertOk()
            ->assertSee('Run it on Haraan')->assertSee('Score your match')
            ->assertSee('background: #0F8A4E', false)
            ->assertDontSee('javascript:alert', false)
            ->assertDontSee('Hidden rail');
    }

    public function test_pulse_shows_the_next_match_when_nothing_is_live(): void
    {
        LiveMatch::create(['title' => 'A v B', 'home' => 'RED', 'away' => 'BLU', 'home_full' => 'Reds', 'away_full' => 'Blues', 'home_score' => 0, 'away_score' => 0,
            'status' => 'Scheduled', 'sport' => 'cricket', 'scheduled_at' => now()->addDay(), 'visibility' => 'public']);

        $this->get('/gamehub')->assertOk()->assertSee('Next match')->assertSee('Reds');
    }

    public function test_store_lists_products_with_the_amazon_tag_and_statement(): void
    {
        StoreProduct::query()->delete();
        StoreProduct::create(['title' => 'Test bat', 'image' => 'https://m.media-amazon.com/x.jpg', 'product_url' => 'https://www.amazon.in/dp/B000000001',
            'source' => 'amazon', 'sport' => 'cricket', 'category' => 'bats', 'is_active' => true]);

        $this->get('/store')->assertOk()->assertSee('Test bat')
            ->assertSee('/dp/B000000001?tag=', false)
            ->assertSee('As an Amazon Associate');
        $this->get('/store?category=balls')->assertOk()->assertDontSee('Test bat');
    }

    public function test_only_signed_in_people_are_asked_to_get_the_app(): void
    {
        $this->get('/events')->assertOk()->assertDontSee('id="getApp"', false);

        $user = User::create(['name' => 'Asha', 'email' => 'asha@haraan.test', 'password' => bcrypt('secret123'), 'role' => 'USER', 'status' => 'active', 'age' => 25, 'gender' => 'Male']);
        $this->actingAs($user)->get('/events')->assertOk()->assertSee('id="getApp"', false);

        PlatformRules::save(['app.web_prompt_enabled' => false]);
        $this->actingAs($user)->get('/events')->assertOk()->assertDontSee('id="getApp"', false);
    }
}
