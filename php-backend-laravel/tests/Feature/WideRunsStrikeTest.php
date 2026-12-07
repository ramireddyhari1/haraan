<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Http\Controllers\Api\LiveMatchController;
use App\Models\LiveMatch;
use App\Models\User;
use App\Services\CricketInsights;
use App\Support\CricketRules;
use App\Support\JwtService;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * Runs taken on a wide are extras, but the batters still crossed. "WD+1" must swap the
 * strike, while a wide to the boundary ("WD+4") must not. Live scoring and every replay
 * read the same rule, so they agree on who faces the next ball.
 */
final class WideRunsStrikeTest extends TestCase
{
    use RefreshDatabase;

    public function test_runs_run_counts_what_the_batters_ran(): void
    {
        self::assertSame(0, CricketRules::runsRun('wide', 0, 1), 'a plain wide');
        self::assertSame(1, CricketRules::runsRun('wide', 0, 2), 'WD+1');
        self::assertSame(4, CricketRules::runsRun('wide', 0, 5), 'wide to the boundary');
        self::assertSame(3, CricketRules::runsRun('bye', 0, 3));
        self::assertSame(1, CricketRules::runsRun('legbye', 0, 1));
        self::assertSame(1, CricketRules::runsRun('noball', 1, 1), 'no ball: runs off the bat');
        self::assertSame(3, CricketRules::runsRun('runs', 3, 0));
    }

    public function test_live_scoring_and_replays_swap_strike_on_odd_runs_off_a_wide(): void
    {
        $creator = User::create([
            'name' => 'Scorer', 'email' => 'scorer@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => 'HRNS1', 'is_guest' => false,
            'state' => 'Andhra Pradesh', 'district' => 'NTR', 'primary_sport' => 'Cricket',
            'sport_attributes' => ['role' => 'Batter', 'batting' => 'Right', 'bowling' => 'Right-arm medium'],
        ]);
        $m = LiveMatch::create([
            'title' => 'A v B', 'home' => 'ANT', 'away' => 'BEE', 'home_full' => 'Ants', 'away_full' => 'Bees',
            'home_score' => 0, 'away_score' => 0, 'status' => 'Scheduled', 'sport' => 'cricket',
            'competition' => '5 Over Match', 'user_id' => $creator->id,
            'home_squad' => [['id' => 'A1', 'name' => 'Asha'], ['id' => 'A2', 'name' => 'Arun']],
            'away_squad' => [['id' => 'B1', 'name' => 'Bala']],
        ]);
        $token = JwtService::issueForUser($creator, (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me')));
        $act = fn (array $body) => $this->withHeaders(['Authorization' => 'Bearer '.$token])
            ->postJson("/api/matches/{$m->id}/score-action", $body)->assertSuccessful();
        $onStrike = fn () => $m->fresh()->batters[0]['name'] ?? null;

        $act(['type' => 'start', 'innings' => 1, 'batting_team' => 1, 'striker_id' => 'A1', 'non_striker_id' => 'A2', 'bowler_id' => 'B1']);
        self::assertSame('Asha', $onStrike());

        $act(['type' => 'wide', 'value' => 2]);           // WD+1: they ran one
        self::assertSame('Arun', $onStrike(), 'one run on a wide swaps ends');

        $act(['type' => 'runs', 'value' => 4]);           // Arun 4
        $act(['type' => 'wide', 'value' => 5]);           // wide to the boundary, nobody ran
        self::assertSame('Arun', $onStrike(), 'a boundary wide keeps the strike');

        $act(['type' => 'wide', 'value' => 3]);           // WD+2: crossed twice
        self::assertSame('Arun', $onStrike(), 'two runs on a wide keep the strike');

        $act(['type' => 'runs', 'value' => 6]);           // Arun 6 more

        // The replays put those 10 runs under Arun, not Asha.
        $split = app(CricketInsights::class)->facts($m->fresh())['innings'][0]['partnerships'][0]['split'];
        $byName = collect($split)->keyBy('name');
        self::assertSame(10, $byName['Arun']['runs']);
        self::assertSame(0, $byName['Asha']['runs']);

        // And the commentary names Arun as the batter on the six.
        $feed = app(LiveMatchController::class)->commentaryFeed($m->fresh());
        $six = collect($feed)->first(fn ($i) => ($i['label'] ?? '') === '6');
        self::assertNotNull($six);
        self::assertStringContainsString('Arun', $six['text']);
        self::assertStringNotContainsString('Asha', $six['text']);
    }
}
