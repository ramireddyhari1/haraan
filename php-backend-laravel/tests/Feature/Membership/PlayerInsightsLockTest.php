<?php

declare(strict_types=1);

namespace Tests\Feature\Membership;

use App\Models\MemberPlanEntitlement;
use App\Models\User;
use App\Services\Membership\MemberEntitlements;
use App\Support\Membership\MemberFeature;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Tests\TestCase;

/** The profile Insights tab is locked by the VIEWER's plan: Free/signed-out locked, Pro open. */
class PlayerInsightsLockTest extends TestCase
{
    use MembershipFixtures;
    use RefreshDatabase;

    private User $profile;

    protected function setUp(): void
    {
        parent::setUp();
        $this->configureRazorpay();
        $this->profile = $this->player();
        $this->profile->forceFill(['player_id' => 'HRN90001'])->save();
    }

    public function test_the_feature_is_seeded_free_off_pro_and_hero_on(): void
    {
        $values = MemberPlanEntitlement::query()
            ->where('feature_key', MemberFeature::INSIGHTS_PLAYER)
            ->get()
            ->mapWithKeys(fn (MemberPlanEntitlement $e) => [$e->plan->code => (bool) $e->enabled])
            ->all();

        $this->assertFalse($values['free']);
        $this->assertTrue($values['pro']);
        $this->assertTrue($values['hero']);
    }

    public function test_a_signed_out_viewer_gets_the_lock(): void
    {
        $lock = $this->getJson('/api/players/HRN90001')->assertOk()->json('insights_lock');

        $this->assertSame('upgrade_required', $lock['code']);
        $this->assertNotEmpty($lock['message']);
    }

    public function test_a_free_viewer_gets_the_lock(): void
    {
        $viewer = $this->member();

        $this->asMember($viewer)->getJson('/api/players/HRN90001')
            ->assertOk()->assertJsonPath('insights_lock.code', 'upgrade_required');
    }

    public function test_a_pro_viewer_sees_insights_unlocked(): void
    {
        $viewer = $this->member();
        MemberEntitlements::flush();
        $this->paidSubscription($viewer, 'pro');

        $this->asMember($viewer)->getJson('/api/players/HRN90001')
            ->assertOk()->assertJsonPath('insights_lock', null);
    }
}
