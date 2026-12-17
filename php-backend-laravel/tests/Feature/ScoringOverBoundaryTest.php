<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\User;
use App\Support\JwtService;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * Seven-ball overs and a scorer whose board disagreed with the viewers' (match 134,
 * 2026-12-15): the app's UNDO after the next bowler was picked took back the bowler change
 * on the server but the ball on the phone; the re-entered ball then landed as a seventh
 * ball of the finished over.
 */
final class ScoringOverBoundaryTest extends TestCase
{
    use RefreshDatabase;

    private LiveMatch $m;

    private string $token;

    protected function setUp(): void
    {
        parent::setUp();
        $creator = User::create([
            'name' => 'Scorer', 'email' => 'scorer@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => 'HRNS1', 'is_guest' => false,
            'state' => 'Andhra Pradesh', 'district' => 'NTR', 'primary_sport' => 'Cricket',
            'sport_attributes' => ['role' => 'Batter', 'batting' => 'Right', 'bowling' => 'Right-arm medium'],
        ]);
        $this->m = LiveMatch::create([
            'title' => 'A v B', 'home' => 'ANT', 'away' => 'BEE', 'home_full' => 'Ants', 'away_full' => 'Bees',
            'home_score' => 0, 'away_score' => 0, 'status' => 'Scheduled', 'sport' => 'cricket',
            'competition' => '5 Over Match', 'user_id' => $creator->id,
            'home_squad' => [['id' => 'A1', 'name' => 'Asha'], ['id' => 'A2', 'name' => 'Arun'], ['id' => 'A3', 'name' => 'Anil']],
            'away_squad' => [['id' => 'B1', 'name' => 'Bala'], ['id' => 'B2', 'name' => 'Bhanu']],
        ]);
        $this->token = JwtService::issueForUser($creator, (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me')));
        $this->act(['type' => 'start', 'innings' => 1, 'batting_team' => 1, 'striker_id' => 'A1', 'non_striker_id' => 'A2', 'bowler_id' => 'B1']);
    }

    private function act(array $body)
    {
        return $this->withHeaders(['Authorization' => 'Bearer '.$this->token])
            ->postJson("/api/matches/{$this->m->id}/score-action", $body);
    }

    private function overs(): array
    {
        return array_map(fn ($o) => $o['balls'], $this->m->fresh()->over_summary);
    }

    public function test_a_ball_after_six_without_a_bowler_change_opens_the_next_over(): void
    {
        foreach ([1, 0, 2, 0, 4, 1] as $r) {
            $this->act(['type' => 'runs', 'value' => $r])->assertSuccessful();
        }
        // No change_bowler: the next ball must not become a seventh ball of over 1.
        $this->act(['type' => 'runs', 'value' => 6])->assertSuccessful();

        self::assertSame([['1', '0', '2', '0', '4', '1'], ['6']], $this->overs());
        self::assertSame('1.1', $this->m->fresh()->overs);
        self::assertSame(14, (int) $this->m->fresh()->home_score);
    }

    public function test_undo_by_name_of_ball_and_bowler_change_rebuilds_a_six_ball_over(): void
    {
        foreach ([1, 0, 2, 0, 4] as $i => $r) {
            $this->act(['type' => 'runs', 'value' => $r, 'client_id' => "ball-000{$i}"])->assertSuccessful();
        }
        $this->act(['type' => 'wicket', 'dismissal' => 'bowled', 'new_batsman_id' => 'A3', 'client_id' => 'ball-0005'])->assertSuccessful();
        $this->act(['type' => 'change_bowler', 'bowler_id' => 'B2', 'client_id' => 'bowl-0001'])->assertSuccessful();

        // The fixed app's UNDO takes back the bowler change AND the ball, latest first.
        $this->act(['type' => 'undo', 'client_id' => 'undo-0001', 'undo_of' => 'bowl-0001'])->assertSuccessful();
        $this->act(['type' => 'undo', 'client_id' => 'undo-0002', 'undo_of' => 'ball-0005'])->assertSuccessful();
        // The corrected ball, then the bowler change again.
        $this->act(['type' => 'runs', 'value' => 1, 'client_id' => 'ball-0006'])->assertSuccessful();
        $this->act(['type' => 'change_bowler', 'bowler_id' => 'B2', 'client_id' => 'bowl-0002'])->assertSuccessful();

        $m = $this->m->fresh();
        self::assertSame([['1', '0', '2', '0', '4', '1'], []], $this->overs());
        self::assertSame('8/0', $m->score_text);
        self::assertSame('Bhanu', $m->bowler['name']);
        self::assertSame(0, DB::table('match_actions')->where('match_id', $m->id)->where('action_type', 'wicket')->count());
    }

    public function test_a_repeated_start_before_any_ball_replaces_the_first(): void
    {
        // Match 76: five 'start's for innings 1 made one run look like a won chase.
        $this->act(['type' => 'start', 'batting_team' => 1, 'striker_id' => 'A2', 'non_striker_id' => 'A1', 'bowler_id' => 'B2'])->assertSuccessful();
        $this->act(['type' => 'runs', 'value' => 1])->assertSuccessful();

        $m = $this->m->fresh();
        self::assertSame(1, DB::table('match_actions')->where('match_id', $m->id)->where('action_type', 'start')->count());
        self::assertSame('Live', $m->status, 'one run in the first innings finishes nothing');
        self::assertSame('Bhanu', $m->bowler['name'], 'the re-picked opening bowler is on');
        self::assertSame('Arun', collect($m->batters)->firstWhere('runs', 1)['name']);
    }

    public function test_the_chase_start_still_opens_the_second_innings(): void
    {
        $this->act(['type' => 'runs', 'value' => 2])->assertSuccessful();
        $this->act(['type' => 'start', 'innings' => 2, 'batting_team' => 2, 'striker_id' => 'B1', 'non_striker_id' => 'B2', 'bowler_id' => 'A1'])->assertSuccessful();

        self::assertSame(2, DB::table('match_actions')->where('match_id', $this->m->id)->where('action_type', 'start')->count());
    }

    public function test_a_guest_sides_incoming_batters_are_numbered_and_on_the_scorecard(): void
    {
        $guest = LiveMatch::create([
            'title' => 'G v H', 'home' => 'GUE', 'away' => 'HOS', 'home_score' => 0, 'away_score' => 0,
            'status' => 'Scheduled', 'sport' => 'cricket', 'competition' => '5 Over Match', 'user_id' => $this->m->user_id,
        ]);
        $act = fn (array $b) => $this->withHeaders(['Authorization' => 'Bearer '.$this->token])
            ->postJson("/api/matches/{$guest->id}/score-action", $b)->assertSuccessful();
        $act(['type' => 'start', 'batting_team' => 1, 'striker_id' => 'Batter 1', 'non_striker_id' => 'Batter 2', 'bowler_id' => 'Bowler']);
        $act(['type' => 'runs', 'value' => 4]);
        $act(['type' => 'wicket', 'dismissal' => 'bowled', 'new_batsman_id' => '', 'out_role' => 'striker']);
        $act(['type' => 'runs', 'value' => 6]);
        $act(['type' => 'wicket', 'dismissal' => 'lbw', 'new_batsman_id' => null, 'out_role' => 'striker']);
        $act(['type' => 'runs', 'value' => 2]);

        $card = $this->getJson("/api/live-matches/{$guest->id}")->assertOk()->json('data.inningsCards.0')
            ?? $this->getJson("/api/live-matches/{$guest->id}")->json('inningsCards.0');
        $byName = collect($card['batters'])->keyBy('name');
        self::assertSame(6, $byName['Batter 3']['runs'], 'the first incoming batter keeps their six');
        self::assertTrue($byName['Batter 3']['out']);
        self::assertSame(2, $byName['Batter 4']['runs']);
        self::assertSame($card['runs'], collect($card['batters'])->sum('runs') + $card['extras']['total']);
        self::assertSame('Batter 4', $guest->fresh()->batters[0]['name']);
        // Not started, live and finished are three states: viewers poll until finished.
        $detail = $this->getJson("/api/live-matches/{$guest->id}")->assertOk();
        self::assertFalse((bool) ($detail->json('data.isFinished') ?? $detail->json('isFinished')));
    }

    public function test_an_action_waits_its_turn_while_another_is_being_saved(): void
    {
        // Another request holds the match: this one is told to come back (the phone's queue
        // resends a 5xx), and nothing is logged twice or lost. A shared store (prod runs Redis):
        // the in-memory test store lost the held lock somewhere in the full suite.
        config(['cache.default' => 'file']);
        Cache::store('file')->forget('score-action:'.$this->m->id);
        $lock = Cache::lock('score-action:'.$this->m->id, 20);
        self::assertTrue($lock->get());
        try {
            $res = $this->act(['type' => 'runs', 'value' => 4, 'client_id' => 'ball-locked']);
        } finally {
            $lock->release();
        }
        $res->assertStatus(503);
        self::assertSame(0, (int) $this->m->fresh()->home_score);

        $this->act(['type' => 'runs', 'value' => 4, 'client_id' => 'ball-locked'])->assertSuccessful();
        self::assertSame(4, (int) $this->m->fresh()->home_score);
    }
}
