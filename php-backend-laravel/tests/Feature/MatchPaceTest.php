<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\User;
use App\Services\MatchVerificationService;
use App\Services\VenueVerificationService;
use App\Support\PlatformRules;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * A farmed match is given away by its clock. Squad size and trust already cost a
 * farmer something, but nothing stopped one person creating match after match and
 * tapping out twenty overs in two minutes. Anything quicker than
 * `xp.min_seconds_per_over` now stays off the boards — silently: the match keeps its
 * XP and its scorecard, only `is_ranked` is withheld.
 */
final class MatchPaceTest extends TestCase
{
    use RefreshDatabase;

    private function squad(): void
    {
        foreach (['HRNH1', 'HRNH2', 'HRNA1', 'HRNA2'] as $pid) {
            User::firstOrCreate(['player_id' => $pid], [
                'name' => "P {$pid}", 'email' => strtolower($pid).'@haraan.test', 'password' => Hash::make('secret123'),
                'role' => 'user', 'status' => 'active', 'is_guest' => false,
                'state' => 'Andhra Pradesh', 'district' => 'YSR Kadapa',
            ]);
        }
    }

    /**
     * A finished cricket match of `$balls` balls that took `$minutes` to play.
     */
    private function match(int $balls, int $minutes, string $sport = 'cricket'): LiveMatch
    {
        $this->squad();
        $m = LiveMatch::create([
            'title' => 'VON vs MAD', 'home' => 'VON', 'away' => 'MAD', 'home_score' => 90, 'away_score' => 60,
            'status' => 'VON won by 30 runs', 'sport' => $sport, 'result' => 'home',
            'home_squad' => [['id' => 'HRNH1', 'name' => 'H1'], ['id' => 'HRNH2', 'name' => 'H2']],
            'away_squad' => [['id' => 'HRNA1', 'name' => 'A1'], ['id' => 'HRNA2', 'name' => 'A2']],
        ]);
        // The clock: created when play began, completed $minutes later.
        $started = now()->subMinutes($minutes);
        $m->forceFill(['created_at' => $started, 'completed_at' => now()])->save();

        if ($balls > 0) {
            DB::table('player_match_stats')->insert([
                'match_id' => $m->id, 'player_id' => 'HRNA1', 'player_name' => 'A1',
                'runs' => 0, 'balls' => 0, 'wickets' => 2,
                'overs_bowled' => intdiv($balls, 6).'.'.($balls % 6), 'runs_conceded' => 40,
                'sport' => $sport, 'side' => 'away', 'played' => true,
                'created_at' => now(), 'updated_at' => now(),
            ]);
        }

        VenueVerificationService::onMatchCompleted($m);

        return $m->refresh();
    }

    /** 62 balls in 7 minutes — the quickest real match on Haraan — still ranks. */
    public function test_a_real_match_keeps_its_rank(): void
    {
        self::assertTrue((bool) $this->match(balls: 62, minutes: 7)->is_ranked);
    }

    /** The same 62 balls "scored" in under a minute never reaches the boards. */
    public function test_a_tapped_out_match_is_not_ranked(): void
    {
        $m = $this->match(balls: 62, minutes: 1);

        self::assertFalse((bool) $m->is_ranked);
        // Silently: the match itself is untouched, and its XP is still credited.
        self::assertSame('VON won by 30 runs', $m->status);
        self::assertNotNull($m->completed_at);
    }

    /** Slow is never suspicious — a match created the night before is just slow. */
    public function test_a_long_match_keeps_its_rank(): void
    {
        self::assertTrue((bool) $this->match(balls: 40, minutes: 868)->is_ranked);
    }

    /** No scorecard to measure: the check fails open rather than punishing honest data. */
    public function test_a_match_with_no_scorecard_keeps_its_rank(): void
    {
        self::assertTrue((bool) $this->match(balls: 0, minutes: 1)->is_ranked);
    }

    /** Other sports have no overs, so the gate never applies to them. */
    public function test_another_sport_is_untouched(): void
    {
        self::assertTrue((bool) $this->match(balls: 62, minutes: 1, sport: 'football')->is_ranked);
    }

    /** Turning the rule off restores the old behaviour exactly. */
    public function test_zero_turns_the_check_off(): void
    {
        PlatformRules::save(['xp.min_seconds_per_over' => 0]);

        self::assertTrue((bool) $this->match(balls: 62, minutes: 1)->is_ranked);
    }

    /** A three-ball "match" can be kept off the boards by the minimum-balls rule. */
    public function test_minimum_balls_keeps_a_token_match_off_the_boards(): void
    {
        PlatformRules::save(['xp.min_balls_ranked' => 12]);

        self::assertFalse((bool) $this->match(balls: 3, minutes: 5)->is_ranked);
        self::assertTrue((bool) $this->match(balls: 62, minutes: 20)->is_ranked);
    }

    /** The rules change applies to matches already settled, via actionboard:rerank. */
    public function test_rerank_applies_the_pace_rule_to_settled_matches(): void
    {
        PlatformRules::save(['xp.min_seconds_per_over' => 0]);
        $m = $this->match(balls: 62, minutes: 1);
        self::assertTrue((bool) $m->is_ranked);

        PlatformRules::save(['xp.min_seconds_per_over' => 25]);
        self::assertTrue(MatchVerificationService::rerank($m));
        self::assertFalse((bool) $m->refresh()->is_ranked);
    }
}
