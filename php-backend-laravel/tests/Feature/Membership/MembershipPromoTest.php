<?php

declare(strict_types=1);

namespace Tests\Feature\Membership;

use App\Filament\Clusters\Finance\Pages\MembershipSettingsPage;
use App\Models\User;
use Filament\Facades\Filament;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Livewire\Livewire;
use Tests\TestCase;

/**
 * The membership banner at the top of the app's Actionboard (/api/config → membership_promo):
 * free plan → every paid plan on sale; Pro → what Hero adds; Hero → nothing. Real on-sale
 * prices only, and every switch and word is the admin's.
 */
class MembershipPromoTest extends TestCase
{
    use MembershipFixtures;
    use RefreshDatabase;

    public function test_a_free_viewer_is_offered_every_paid_plan_at_its_monthly_price(): void
    {
        $pro = $this->sellable('pro');
        $this->sellable('pro', 'year');
        $hero = $this->sellable('hero');

        $promo = $this->getJson('/api/config')->assertOk()->json('membership_promo');

        // Hero leads by default; the admin can put another plan first.
        $this->assertSame('join', $promo['kind']);
        $this->assertSame('hero', $promo['plan_code']);
        $this->assertSame(['hero', 'pro'], array_column($promo['plans'], 'code'));
        $this->assertSame([$hero->amount_paise, $pro->amount_paise], array_column($promo['plans'], 'price_paise'));
        $this->assertSame('Go further with '.$this->plan('hero')->name.' or '.$this->plan('pro')->name, $promo['title']);
        $this->assertSame(3, $promo['snooze_days']);
        $this->assertSame('Get '.$this->plan('hero')->name, $promo['cta']);
        // The offer is stated in Hero's own figures: what it adds over the free plan.
        $this->assertNotEmpty($promo['extras']);
        $this->assertContains('ads.hidden', array_column($promo['extras'], 'key'));
    }

    public function test_the_full_screen_poster_rides_with_the_offer_and_follows_the_admin(): void
    {
        $this->sellable('pro');

        $promo = $this->getJson('/api/config')->json('membership_promo');
        $this->assertSame(['every_days' => 1, 'auto_close_seconds' => 8], $promo['interstitial']);
        $this->assertNull($promo['poster_url']); // no upload → the app draws its own

        \App\Models\AppSetting::set(\App\Support\Membership\MembershipSettings::storageKey('promo_poster'), 'membership/posters/eetha.jpg', 'membership');
        \App\Models\AppSetting::set(\App\Support\Membership\MembershipSettings::storageKey('interstitial_seconds'), '0', 'membership');
        $promo = $this->getJson('/api/config')->json('membership_promo');
        $this->assertStringEndsWith('/storage/membership/posters/eetha.jpg', $promo['poster_url']);
        $this->assertSame(0, $promo['interstitial']['auto_close_seconds']);

        \App\Models\AppSetting::set(\App\Support\Membership\MembershipSettings::storageKey('interstitial_enabled'), '0', 'membership');
        $this->assertNull($this->getJson('/api/config')->json('membership_promo.interstitial'));
        // The banner itself is unaffected.
        $this->assertSame('join', $this->getJson('/api/config')->json('membership_promo.kind'));
    }

    public function test_a_benefit_picture_uploaded_in_control_reaches_the_plans_and_the_offer(): void
    {
        $this->sellable('pro');
        $this->sellable('hero');
        \App\Models\MemberFeatureDefinition::query()->where('key', 'tracking.bowling_sessions')
            ->update(['image_path' => 'membership/features/bowling-session.jpg']);

        $hero = collect($this->getJson('/api/membership/plans')->json('data.plans'))->firstWhere('code', 'hero');
        $bowling = collect($hero['features'])->firstWhere('key', 'tracking.bowling_sessions');
        $this->assertStringEndsWith('/storage/membership/features/bowling-session.jpg', $bowling['image_url']);
        // Benefits without a picture say so, and the app falls back to the line icon.
        $this->assertNull(collect($hero['features'])->firstWhere('key', 'ads.hidden')['image_url']);

        $extra = collect($this->getJson('/api/config')->json('membership_promo.extras'))->firstWhere('key', 'tracking.bowling_sessions');
        $this->assertStringEndsWith('/storage/membership/features/bowling-session.jpg', $extra['image_url']);
    }

    public function test_nothing_is_offered_without_a_price_on_sale(): void
    {
        $this->assertNull($this->getJson('/api/config')->json('membership_promo'));
    }

    public function test_a_pro_member_is_shown_what_hero_adds(): void
    {
        $this->sellable('pro');
        $hero = $this->sellable('hero');
        $user = $this->member();
        $this->paidSubscription($user, 'pro');

        $promo = $this->asMember($user)->getJson('/api/config')->assertOk()->json('membership_promo');

        $this->assertSame('upgrade', $promo['kind']);
        $this->assertSame('hero', $promo['plan_code']);
        $this->assertSame($this->plan('pro')->name, $promo['current_plan_name']);
        $this->assertSame($hero->amount_paise, $promo['price_paise']);
        $this->assertSame('Upgrade to '.$this->plan('hero')->name, $promo['title']);
        $this->assertNotEmpty($promo['extras']);
        // Bowling sessions are Hero-only, so they are part of the upgrade pitch.
        $this->assertContains('tracking.bowling_sessions', array_column($promo['extras'], 'key'));
        // Every extra is something Hero has and is better than Pro's.
        $proFeatures = collect($this->getJson('/api/membership/plans')->json('data.plans'))->firstWhere('code', 'pro')['features'];
        $proByKey = collect($proFeatures)->keyBy('key');
        foreach ($promo['extras'] as $extra) {
            $mine = $proByKey->get($extra['key']);
            $this->assertTrue(
                $mine === null || ! $mine['enabled'] || ($extra['unlimited'] && ! $mine['unlimited']) || ($extra['limit'] ?? 0) > ($mine['limit'] ?? 0),
                "{$extra['key']} is not an upgrade over Pro",
            );
        }
    }

    public function test_a_hero_member_sees_nothing(): void
    {
        $this->sellable('pro');
        $this->sellable('hero');
        $user = $this->member();
        $this->paidSubscription($user, 'hero');

        $this->asMember($user)->getJson('/api/config')->assertOk()->assertJsonPath('membership_promo', null);
    }

    public function test_the_admin_controls_switches_order_and_words(): void
    {
        $this->sellable('pro');
        $this->sellable('hero');
        Filament::setCurrentPanel(Filament::getPanel('control'));
        $this->actingAs(User::create([
            'name' => 'Admin', 'email' => 'admin@haraan.test', 'password' => bcrypt('secret123'),
            'role' => 'ADMIN', 'status' => 'active',
        ]));

        Livewire::test(MembershipSettingsPage::class)
            ->set('data.promo_plan', 'pro')
            ->set('data.promo_title', 'Be a :plan')
            ->set('data.promo_cta', 'Join now')
            ->set('data.promo_snooze_days', 7)
            ->call('save')
            ->assertHasNoErrors();

        $promo = $this->getJson('/api/config')->json('membership_promo');
        $this->assertSame('pro', $promo['plan_code']);
        $this->assertSame(['pro', 'hero'], array_column($promo['plans'], 'code'));
        $this->assertSame('Be a '.$this->plan('pro')->name, $promo['title']);
        $this->assertSame('Join now', $promo['cta']);
        $this->assertSame(7, $promo['snooze_days']);

        // Each audience has its own switch.
        Livewire::test(MembershipSettingsPage::class)
            ->set('data.promo_enabled', false)
            ->set('data.upgrade_enabled', false)
            ->call('save')
            ->assertHasNoErrors();

        $this->assertNull($this->getJson('/api/config')->json('membership_promo'));
        $pro = $this->member();
        $this->paidSubscription($pro, 'pro');
        $this->asMember($pro)->getJson('/api/config')->assertJsonPath('membership_promo', null);
    }
}
