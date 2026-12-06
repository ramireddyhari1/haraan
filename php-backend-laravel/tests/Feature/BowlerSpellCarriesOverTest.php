<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Http\Controllers\Api\MatchesController;
use App\Models\LiveMatch;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Tests\TestCase;

/** A bowler back for another over carries on from their own figures, not 0-0. */
class BowlerSpellCarriesOverTest extends TestCase
{
    use RefreshDatabase;

    private function over(LiveMatch $m, array $runs): void
    {
        foreach ($runs as $r) {
            MatchesController::applyAction($m, 'runs', ['value' => $r]);
        }
    }

    public function test_a_returning_bowler_keeps_their_spell(): void
    {
        $m = LiveMatch::create([
            'title' => 'A vs B', 'home' => 'A', 'away' => 'B', 'status' => 'Scheduled',
            'home_squad' => [['id' => 'H1', 'name' => 'Bat One'], ['id' => 'H2', 'name' => 'Bat Two']],
            'away_squad' => [['id' => 'SAI', 'name' => 'Sai'], ['id' => 'RAVI', 'name' => 'Ravi']],
        ]);

        MatchesController::applyAction($m, 'start', ['batting_team' => 1, 'striker_id' => 'H1', 'non_striker_id' => 'H2', 'bowler_id' => 'SAI']);
        $this->over($m, [1, 1, 4, 1, 1, 4]);              // Sai: 1.0 - 12

        MatchesController::applyAction($m, 'change_bowler', ['bowler_id' => 'RAVI']);
        $this->assertSame('0.0', $m->bowler['overs']);    // Ravi's first over starts clean
        $this->over($m, [1, 1, 1, 1, 1, 1]);              // Ravi: 1.0 - 6

        MatchesController::applyAction($m, 'change_bowler', ['bowler_id' => 'SAI']);
        $this->assertSame('Sai', $m->bowler['name']);
        $this->assertSame('1.0', $m->bowler['overs']);
        $this->assertSame(12, $m->bowler['runs']);

        $this->over($m, [6]);
        $this->assertSame('1.1', $m->bowler['overs']);
        $this->assertSame(18, $m->bowler['runs']);
        $this->assertSame('0-18', $m->bowler['figures']);
    }

    /** Injured mid-over: the new bowler finishes the SAME over; it doesn't roll early. */
    public function test_a_mid_over_change_finishes_the_same_over(): void
    {
        $m = LiveMatch::create([
            'title' => 'A vs B', 'home' => 'A', 'away' => 'B', 'status' => 'Scheduled',
            'home_squad' => [['id' => 'H1', 'name' => 'Bat One'], ['id' => 'H2', 'name' => 'Bat Two']],
            'away_squad' => [['id' => 'SAI', 'name' => 'Sai'], ['id' => 'RAVI', 'name' => 'Ravi']],
        ]);

        MatchesController::applyAction($m, 'start', ['batting_team' => 1, 'striker_id' => 'H1', 'non_striker_id' => 'H2', 'bowler_id' => 'SAI']);
        $this->over($m, [1, 4]);                                         // Sai: 0.2 - 5
        MatchesController::applyAction($m, 'change_bowler', ['bowler_id' => 'RAVI', 'reason' => 'injury']);

        $this->assertCount(1, $m->over_summary);                         // still over 1
        $this->assertSame('Ravi', $m->bowler['name']);
        $this->assertSame('0.0', $m->bowler['overs']);
        $this->assertSame('0.2', $m->bowler['spells']['SAI']['overs']);

        $this->over($m, [0, 0, 0, 0]);                                   // Ravi bowls the rest
        $this->assertCount(1, $m->over_summary);
        $this->assertSame('0.4', $m->bowler['overs']);
        $this->assertSame('1.0', $m->overs);
    }
}
