<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Http\Controllers\Api\LiveMatchController;
use App\Http\Controllers\Api\MatchesController;
use App\Models\LiveMatch;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Tests\TestCase;

/** "Ran one, run out going for the second": the run counts, and the right batter goes. */
class RunOutRunsCompletedTest extends TestCase
{
    use RefreshDatabase;

    private function match(): LiveMatch
    {
        $m = LiveMatch::create([
            'title' => 'A vs B', 'home' => 'A', 'away' => 'B', 'status' => 'Scheduled',
            'user_id' => User::factory()->create()->id,
            'home_squad' => [['id' => 'H1', 'name' => 'Arun'], ['id' => 'H2', 'name' => 'Bala'], ['id' => 'H3', 'name' => 'Chetan']],
            'away_squad' => [['id' => 'SAI', 'name' => 'Sai'], ['id' => 'RAVI', 'name' => 'Ravi']],
        ]);

        return $m;
    }

    private function act(LiveMatch $m, string $type, array $p): void
    {
        DB::table('match_actions')->insert([
            'match_id' => $m->id, 'created_by' => $m->user_id, 'action_type' => $type, 'payload' => json_encode($p),
            'created_at' => now(), 'updated_at' => now(),
        ]);
        MatchesController::applyAction($m, $type, $p);
    }

    public function test_one_run_then_the_striker_is_run_out(): void
    {
        $m = $this->match();
        $this->act($m, 'start', ['batting_team' => 1, 'striker_id' => 'H1', 'non_striker_id' => 'H2', 'bowler_id' => 'SAI']);
        // Arun on strike runs one, crosses, and is run out going back: after the crossing
        // he is at the non-striker's end, which is what `out_role` names.
        $this->act($m, 'wicket', ['dismissal' => 'runout', 'runs' => 1, 'out_role' => 'non_striker', 'new_batsman_id' => 'H3']);

        $this->assertSame(1, (int) $m->home_score);
        $this->assertSame('Bala', $m->batters[0]['name']);        // Bala on strike
        $this->assertSame('Chetan', $m->batters[1]['name']);      // new batter at Arun's end
        $this->assertSame(1, (int) $m->bowler['runs']);
        $this->assertSame(0, (int) $m->bowler['wickets']);        // run-out: not the bowler's

        $m->save();
        $cards = (fn () => $this->buildInningsCards($m))->call(app(LiveMatchController::class));
        $bat = collect($cards[0]['batters'])->keyBy('name');
        $this->assertSame(1, (int) $bat['Arun']['runs']);
        $this->assertTrue((bool) $bat['Arun']['out']);
        $this->assertFalse((bool) ($bat['Bala']['out'] ?? false));
    }

    public function test_other_dismissals_never_carry_runs(): void
    {
        $m = $this->match();
        $this->act($m, 'start', ['batting_team' => 1, 'striker_id' => 'H1', 'non_striker_id' => 'H2', 'bowler_id' => 'SAI']);
        $this->act($m, 'wicket', ['dismissal' => 'bowled', 'runs' => 3, 'new_batsman_id' => 'H3']);

        $this->assertSame(0, (int) $m->home_score);
        $this->assertSame('Chetan', $m->batters[0]['name']);
    }
}
