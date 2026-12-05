<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Services\VenueVerificationService;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Tests\TestCase;

/** With no captain on either side, the creator finishing the match settles the result at once. */
final class NoCaptainMatchSettlesTest extends TestCase
{
    use RefreshDatabase;

    private function match(array $homeSquad): LiveMatch
    {
        return LiveMatch::create([
            'title' => 'RB vs BB', 'home' => 'RB', 'away' => 'BB', 'home_score' => 40, 'away_score' => 38,
            'status' => 'RB won by 1 wicket', 'sport' => 'cricket', 'completed_at' => now(),
            'home_squad' => $homeSquad,
            'away_squad' => [['id' => 'HRN00179', 'name' => 'Neeru']],
        ]);
    }

    public function test_no_captains_settles_now_at_low_trust(): void
    {
        $m = $this->match([['id' => 'HRN00064', 'name' => 'Reddy']]);

        VenueVerificationService::onMatchCompleted($m);

        $m->refresh();
        self::assertSame('settled', $m->verification_status);
        self::assertSame('low', $m->trust_level);
        self::assertFalse((bool) $m->is_ranked);
    }

    public function test_a_named_captain_still_gets_the_confirmation_window(): void
    {
        $m = $this->match([['id' => 'HRN00064', 'name' => 'Reddy', 'isCaptain' => true]]);

        VenueVerificationService::onMatchCompleted($m);

        self::assertSame('pending', $m->refresh()->verification_status);
    }
}
