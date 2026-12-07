<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\MatchXpLedger;
use App\Models\User;
use App\Services\VenueVerificationService;
use App\Support\PlatformRules;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * A cricket match pays XP for what each player did: batting XP for runs, bowling XP for
 * wickets and win XP for the winners, all added into the total. The Bat board ranks by
 * batting XP, the Ball board by bowling XP, the main board by the total.
 */
final class SplitXpTest extends TestCase
{
    use RefreshDatabase;

    private function player(string $pid): User
    {
        return User::create([
            'name' => "P {$pid}", 'email' => strtolower($pid).'@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => $pid, 'is_guest' => false,
            'state' => 'Andhra Pradesh', 'district' => 'YSR Kadapa', 'player_role' => 'All-rounder',
        ]);
    }

    private function playedMatch(): LiveMatch
    {
        $users = array_map(fn (string $pid): User => $this->player($pid), ['HRNH1', 'HRNH2', 'HRNA1', 'HRNA2']);
        $m = LiveMatch::create([
            'title' => 'VON vs MAD', 'home' => 'VON', 'away' => 'MAD', 'home_score' => 10, 'away_score' => 0,
            'status' => 'Live', 'sport' => 'cricket',
            'home_squad' => [['id' => 'HRNH1', 'name' => 'H1'], ['id' => 'HRNH2', 'name' => 'H2']],
            'away_squad' => [['id' => 'HRNA1', 'name' => 'A1'], ['id' => 'HRNA2', 'name' => 'A2']],
        ]);
        // Home bats: H1 hits 4 + 6, then A1 bowls H2 out.
        $log = [
            ['start', ['batting_team' => 1, 'striker_id' => 'HRNH1', 'non_striker_id' => 'HRNH2', 'bowler_id' => 'HRNA1']],
            ['runs', ['value' => 4]],
            ['runs', ['value' => 6]],
            ['swap_strike', []],
            ['wicket', ['dismissal' => 'bowled', 'new_batsman_id' => '']],
        ];
        foreach ($log as [$type, $payload]) {
            DB::table('match_actions')->insert([
                'match_id' => $m->id, 'action_type' => $type, 'payload' => json_encode($payload),
                'created_by' => $users[0]->id, 'created_at' => now(), 'updated_at' => now(),
            ]);
        }
        $m->update(['status' => 'VON won by 10 runs', 'completed_at' => now()]);
        VenueVerificationService::onMatchCompleted($m);

        return $m->refresh();
    }

    private function row(LiveMatch $m, string $pid): MatchXpLedger
    {
        return MatchXpLedger::where('match_id', $m->id)->where('player_id', $pid)->firstOrFail();
    }

    public function test_runs_wickets_and_the_win_each_earn_their_own_xp(): void
    {
        PlatformRules::save(['xp.bat_per_run' => 2.0, 'xp.bowl_per_wicket' => 40.0, 'xp.win_xp' => 20.0]);
        $m = $this->playedMatch();
        self::assertSame('low', $m->trust_level); // ×0.25

        $h1 = $this->row($m, 'HRNH1');
        self::assertSame(10, $h1->runs);
        self::assertSame(5, $h1->bat_xp);     // 10 runs × 2 × 0.25
        self::assertSame(5, $h1->win_xp);     // 20 × 0.25, even unconfirmed
        self::assertSame(0, $h1->bowl_xp);
        $play = (int) round($m->base_xp * 0.25);
        self::assertSame($play + 5 + 5, $h1->xp);

        $a1 = $this->row($m, 'HRNA1');
        self::assertSame(1, $a1->wickets);
        self::assertSame(10, $a1->bowl_xp);   // 1 × 40 × 0.25
        self::assertSame(0, $a1->win_xp);
        self::assertSame($play + 10, $a1->xp);
    }

    public function test_bat_and_ball_boards_rank_by_their_own_xp(): void
    {
        $this->playedMatch();

        $bat = $this->getJson('/api/leaderboards/state?location=Andhra%20Pradesh&sport=cricket&board=batting')
            ->assertOk()->json('data');
        self::assertCount(1, $bat); // only H1 scored
        self::assertSame('HRNH1', $bat[0]['player_id']);
        self::assertSame(10, $bat[0]['runs']);

        $ball = $this->getJson('/api/leaderboards/state?location=Andhra%20Pradesh&sport=cricket&board=bowling')
            ->assertOk()->json('data');
        self::assertSame('HRNA1', $ball[0]['player_id']);
        self::assertSame(1, $ball[0]['wickets']);

        $all = $this->getJson('/api/leaderboards/state?location=Andhra%20Pradesh&sport=cricket')
            ->assertOk()->json('data');
        self::assertCount(4, $all);
    }

    public function test_reaward_recomputes_after_the_rates_change(): void
    {
        $m = $this->playedMatch();
        PlatformRules::save(['xp.bat_per_run' => 4.0]);
        $this->artisan('actionboard:rerank', ['--reaward' => true])->assertSuccessful();

        self::assertSame(10, $this->row($m, 'HRNH1')->bat_xp); // 10 × 4 × 0.25
    }
}
