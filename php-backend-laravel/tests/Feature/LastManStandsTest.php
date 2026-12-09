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

/**
 * Gully "last man stands": a three-player side down to one batter can let them bat on
 * alone. The survivor keeps the strike on every ball, every run is theirs, and the side is
 * all out only when they are.
 */
class LastManStandsTest extends TestCase
{
    use RefreshDatabase;

    private function match(): LiveMatch
    {
        return LiveMatch::create([
            'title' => 'A vs B', 'home' => 'A', 'away' => 'B', 'status' => 'Scheduled',
            'user_id' => User::factory()->create()->id,
            'home_squad' => [['id' => 'SAI', 'name' => 'Sai'], ['id' => 'RAVI', 'name' => 'Ravi']],
            'away_squad' => [['id' => 'H1', 'name' => 'Arun'], ['id' => 'H2', 'name' => 'Bala'], ['id' => 'H3', 'name' => 'Chetan']],
        ]);
    }

    private function act(LiveMatch $m, string $type, array $p, int $innings = 1): void
    {
        DB::table('match_actions')->insert([
            'match_id' => $m->id, 'created_by' => $m->user_id, 'innings' => $innings,
            'action_type' => $type, 'payload' => json_encode($p),
            'created_at' => now(), 'updated_at' => now(),
        ]);
        MatchesController::applyAction($m, $type, $p);
    }

    private function complete(LiveMatch $m, int $innings): void
    {
        $fn = new \ReflectionMethod(MatchesController::class, 'maybeCompleteMatch');
        $fn->invoke(null, $m, $innings);
    }

    /** Home sets 10 off one over; away (three players) chases from 0/0. */
    private function intoTheChase(): LiveMatch
    {
        $m = $this->match();
        $this->act($m, 'start', ['batting_team' => 1, 'striker_id' => 'SAI', 'non_striker_id' => 'RAVI', 'bowler_id' => 'H1']);
        $this->act($m, 'runs', ['value' => 6]);
        $this->act($m, 'runs', ['value' => 4]);
        $this->act($m, 'start', ['innings' => 2, 'batting_team' => 2, 'striker_id' => 'H1', 'non_striker_id' => 'H2', 'bowler_id' => 'SAI'], 2);

        return $m;
    }

    public function test_the_last_batter_bats_on_alone_and_keeps_the_strike(): void
    {
        $m = $this->intoTheChase();
        $this->act($m, 'wicket', ['dismissal' => 'bowled', 'new_batsman_id' => 'H3'], 2);   // Arun out, Chetan in
        // Chetan out: only Bala is left, and the scorer lets him carry on.
        $this->act($m, 'wicket', ['dismissal' => 'bowled', 'new_batsman_id' => 'H2', 'last_man' => true, 'out_role' => 'striker'], 2);
        $this->complete($m, 2);
        $this->assertStringNotContainsString('won', (string) $m->status);   // not all out yet

        $this->assertCount(1, $m->batters);
        $this->assertSame('Bala', $m->batters[0]['name']);

        // A single, a bye and the over's last ball: Bala stays on strike through all of them.
        $this->act($m, 'runs', ['value' => 1], 2);
        $this->act($m, 'bye', ['value' => 1], 2);
        $this->act($m, 'runs', ['value' => 3], 2);
        $this->act($m, 'runs', ['value' => 0], 2);   // 6th legal ball
        $this->complete($m, 2);
        $this->assertCount(1, $m->batters);
        $this->assertSame('Bala', $m->batters[0]['name']);
        $this->assertSame(4, (int) $m->batters[0]['runs']);
        $this->assertSame(4, (int) $m->batters[0]['balls']);
        $this->assertStringNotContainsString('won', (string) $m->status);

        $m->save();
        $ctl = app(LiveMatchController::class);
        $cards = (fn () => $this->buildInningsCards($m))->call($ctl);
        $bat = collect($cards[1]['batters'])->keyBy('name');
        $this->assertCount(3, $bat);                               // no duplicate Bala row
        $this->assertSame(4, (int) $bat['Bala']['runs']);
        $this->assertSame(4, (int) $bat['Bala']['balls']);
        $this->assertFalse((bool) $bat['Bala']['out']);
        $this->assertSame(2, (int) $cards[1]['wickets']);

        // Commentary: nobody "walks in" on the last-man wicket.
        $feed = (fn () => $this->buildCommentary($m))->call($ctl);
        $walkIns = collect($feed)->where('kind', 'batter_in')->where('innings', 2)->pluck('text')->sort()->values()->all();
        $this->assertSame(['Arun', 'Bala', 'Chetan'], $walkIns);
        $this->assertTrue(MatchesController::lastManStands($m, 2));
        $this->assertFalse(MatchesController::lastManStands($m, 1));

        // Bala out too: NOW the side is all out and the defenders win.
        $this->act($m, 'wicket', ['dismissal' => 'caught', 'new_batsman_id' => ''], 2);
        $this->complete($m, 2);
        $this->assertSame('A won by 5 runs', (string) $m->status);
    }

    public function test_the_lone_batter_can_win_the_chase(): void
    {
        $m = $this->intoTheChase();
        $this->act($m, 'wicket', ['dismissal' => 'bowled', 'new_batsman_id' => 'H3'], 2);
        $this->act($m, 'wicket', ['dismissal' => 'bowled', 'new_batsman_id' => 'H2', 'last_man' => true, 'out_role' => 'striker'], 2);
        $this->act($m, 'runs', ['value' => 6], 2);
        $this->act($m, 'runs', ['value' => 6], 2);
        $this->complete($m, 2);
        // Three batters, two down, one still in: won by 1 wicket.
        $this->assertSame('B won by 1 wicket', (string) $m->status);
    }

    public function test_without_last_man_the_innings_ends_at_one_batter_left(): void
    {
        $m = $this->intoTheChase();
        $this->act($m, 'wicket', ['dismissal' => 'bowled', 'new_batsman_id' => 'H3'], 2);
        $this->act($m, 'wicket', ['dismissal' => 'bowled', 'new_batsman_id' => ''], 2);
        $this->complete($m, 2);
        $this->assertSame('A won by 10 runs', (string) $m->status);
    }
}
