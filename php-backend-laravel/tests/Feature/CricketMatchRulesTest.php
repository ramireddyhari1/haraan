<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\User;
use App\Support\JwtService;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * Gully match settings, changed from the scorer: what a wide and a no-ball are worth, whether
 * either counts as a ball, and the overs a side. The wide / no-ball rule rides on each ball
 * (`penalty`, `legal`), so the live board and the scorecard replay must read it the same way.
 */
final class CricketMatchRulesTest extends TestCase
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
            'competition' => '5 Over Match', 'user_id' => $creator->id, 'match_type' => 'casual',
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

    private function settings(array $body)
    {
        return $this->withHeaders(['Authorization' => 'Bearer '.$this->token])
            ->postJson("/api/matches/{$this->m->id}/cricket-settings", $body);
    }

    /** The first innings card from the full replay (scorecard tab). */
    private function card(): array
    {
        $res = $this->withHeaders(['Authorization' => 'Bearer '.$this->token])
            ->getJson("/api/live-matches/{$this->m->id}")->assertOk();

        return $res->json('data.inningsCards.0') ?? $res->json('inningsCards.0');
    }

    public function test_a_wide_played_as_a_legal_ball_completes_the_over(): void
    {
        foreach ([1, 0, 2, 0, 4] as $r) {
            $this->act(['type' => 'runs', 'value' => $r])->assertSuccessful();
        }
        // Wide worth 1, counted as a ball: the sixth legal ball.
        $this->act(['type' => 'wide', 'value' => 1, 'penalty' => 1, 'legal' => true])->assertSuccessful();

        $m = $this->m->fresh();
        self::assertSame('1.0', $m->overs);
        self::assertSame(8, (int) $m->home_score);
        $over = $m->over_summary[0];
        self::assertSame(['1', '0', '2', '0', '4', 'WD'], $over['balls']);
        self::assertSame(6, $over['legal']);

        // The next ball opens over 2, never a seventh ball of over 1.
        $this->act(['type' => 'change_bowler', 'bowler_id' => 'B2'])->assertSuccessful();
        $this->act(['type' => 'runs', 'value' => 1])->assertSuccessful();
        self::assertSame('1.1', $this->m->fresh()->overs);

        $card = $this->card();
        self::assertSame('1.1', $card['overs']);
        self::assertSame(9, $card['runs']);
    }

    public function test_a_free_wide_adds_nothing_and_is_bowled_again(): void
    {
        $this->act(['type' => 'wide', 'value' => 0, 'penalty' => 0])->assertSuccessful();
        // Free wide the batters ran one off: one run, and they crossed.
        $this->act(['type' => 'wide', 'value' => 1, 'penalty' => 0])->assertSuccessful();

        $m = $this->m->fresh();
        self::assertSame(1, (int) $m->home_score);
        self::assertSame('0.0', $m->overs);
        self::assertSame(['WD', 'WD+1'], $m->over_summary[0]['balls']);
        // One run ran: the batters swapped ends.
        self::assertSame('A2', $m->batters[0]['id']);

        $card = $this->card();
        self::assertSame(1, $card['runs']);
        self::assertSame(1, $card['extras']['wd']);
    }

    public function test_a_no_ball_worth_two_counts_both_on_board_and_card(): void
    {
        $this->act(['type' => 'noball', 'runs_off_bat' => 4, 'penalty' => 2])->assertSuccessful();

        $m = $this->m->fresh();
        self::assertSame(6, (int) $m->home_score);
        self::assertSame('0.0', $m->overs);

        $card = $this->card();
        self::assertSame(6, $card['runs']);
        self::assertSame(2, $card['extras']['nb']);
    }

    public function test_an_unstamped_extra_keeps_the_standard_rule(): void
    {
        $this->act(['type' => 'wide', 'value' => 2])->assertSuccessful();
        $this->act(['type' => 'noball', 'runs_off_bat' => 1])->assertSuccessful();

        $m = $this->m->fresh();
        self::assertSame(4, (int) $m->home_score);
        self::assertSame('0.0', $m->overs);
        self::assertSame(['WD+1', 'NB+1'], $m->over_summary[0]['balls']);
    }

    public function test_the_scorer_saves_rules_and_overs_and_viewers_see_them(): void
    {
        $this->settings([
            'overs' => 8,
            'rules' => ['wide_runs' => 0, 'wide_legal' => true, 'ww_dots' => true, 'bogus' => 1],
        ])->assertOk()
            ->assertJsonPath('overs', 8)
            ->assertJsonPath('rules.wide_runs', 0)
            ->assertJsonPath('rules.wide_legal', true)
            ->assertJsonPath('rules.noball_runs', 1)
            ->assertJsonMissingPath('rules.bogus');

        $m = $this->m->fresh();
        self::assertSame('8 Over Match', $m->competition);

        // A second save changes one rule and keeps the rest.
        $this->settings(['rules' => ['noball_runs' => 2]])->assertOk()
            ->assertJsonPath('rules.wide_legal', true)
            ->assertJsonPath('rules.noball_runs', 2);

        $res = $this->withHeaders(['Authorization' => 'Bearer '.$this->token])
            ->getJson("/api/live-matches/{$this->m->id}")->assertOk();
        $data = $res->json('data') ?? $res->json();
        self::assertSame(0, $data['cricketRules']['wide_runs']);
        self::assertSame(2, $data['cricketRules']['noball_runs']);
        self::assertTrue($data['rulesEditable']);
        self::assertSame('8 Over Match', $data['formatLabel']);
    }

    public function test_overs_cannot_drop_below_what_has_been_bowled(): void
    {
        $this->settings(['overs' => 3])->assertOk();
        foreach (range(1, 6) as $_) {
            $this->act(['type' => 'runs', 'value' => 1])->assertSuccessful();
        }
        $this->act(['type' => 'change_bowler', 'bowler_id' => 'B2'])->assertSuccessful();
        $this->act(['type' => 'runs', 'value' => 1])->assertSuccessful();

        // 1.1 bowled: one over is too few, two is fine.
        $this->settings(['overs' => 1])->assertStatus(422);
        $this->settings(['overs' => 2])->assertOk();
        self::assertSame('2 Over Match', $this->m->fresh()->competition);
    }

    public function test_only_the_creator_of_a_casual_match_may_change_it(): void
    {
        $other = User::create([
            'name' => 'Other', 'email' => 'other@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => 'HRNO1', 'is_guest' => false,
        ]);
        $otherToken = JwtService::issueForUser($other, (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me')));
        $this->withHeaders(['Authorization' => 'Bearer '.$otherToken])
            ->postJson("/api/matches/{$this->m->id}/cricket-settings", ['overs' => 6])
            ->assertStatus(403);

        $this->m->forceFill(['match_type' => 'ranked'])->save();
        $this->settings(['rules' => ['wide_runs' => 0]])->assertStatus(422);
    }

    private function bowlOver(int $runs = 1): void
    {
        foreach (range(1, 6) as $_) {
            $this->act(['type' => 'runs', 'value' => $runs])->assertSuccessful();
        }
    }

    private function startChase(): void
    {
        $this->act(['type' => 'start', 'innings' => 2, 'batting_team' => 2, 'striker_id' => 'B1', 'non_striker_id' => 'B2', 'bowler_id' => 'A1'])
            ->assertSuccessful();
    }

    public function test_overs_can_be_added_after_the_first_innings_ran_its_quota(): void
    {
        $this->settings(['overs' => 1])->assertOk();
        $this->bowlOver();
        // Quota bowled: the server refuses a seventh ball.
        $this->act(['type' => 'runs', 'value' => 1])->assertStatus(422);

        // "Make it two overs": the innings opens again, next bowler on.
        $this->settings(['overs' => 2])->assertOk();
        $this->act(['type' => 'change_bowler', 'bowler_id' => 'B2'])->assertSuccessful();
        $this->act(['type' => 'runs', 'value' => 4])->assertSuccessful();

        $m = $this->m->fresh();
        self::assertSame('1.1', $m->overs);
        self::assertSame(10, (int) $m->home_score);
        self::assertCount(2, $m->over_summary);
    }

    public function test_the_chase_overs_can_change_but_not_to_what_is_already_bowled(): void
    {
        $this->settings(['overs' => 2])->assertOk();
        $this->bowlOver();
        $this->act(['type' => 'change_bowler', 'bowler_id' => 'B2'])->assertSuccessful();
        $this->bowlOver();
        $this->startChase();
        $this->bowlOver(0);

        // 1.0 bowled in the chase: 1 over would end the match from settings.
        $this->settings(['overs' => 1])->assertStatus(422);
        // Longer chase is fine, and the rules change mid-chase too.
        $this->settings(['overs' => 3, 'rules' => ['noball_runs' => 2]])->assertOk();
        self::assertSame('3 Over Match', $this->m->fresh()->competition);
        self::assertSame('Live', $this->m->fresh()->status);
    }

    public function test_a_chase_that_ends_on_a_legal_wide_finishes_the_match(): void
    {
        $this->settings(['overs' => 1, 'rules' => ['wide_runs' => 1, 'wide_legal' => true]])->assertOk();
        $this->bowlOver(1); // 6/0 off 1 over: target 7
        $this->startChase();
        foreach (range(1, 5) as $_) {
            $this->act(['type' => 'runs', 'value' => 1])->assertSuccessful();
        }
        // Last ball a wide worth 1 that counts as a ball: scores level, quota done.
        $this->act(['type' => 'wide', 'value' => 1, 'penalty' => 1, 'legal' => true])->assertSuccessful();

        $m = $this->m->fresh();
        self::assertSame('1.0', $m->overs);
        self::assertSame('Match tied', $m->status);
        // A finished match can't have its settings changed.
        $this->settings(['overs' => 2])->assertStatus(422);
    }

    public function test_undo_keeps_a_legal_wide_counted_as_a_ball(): void
    {
        foreach ([1, 0] as $r) {
            $this->act(['type' => 'runs', 'value' => $r])->assertSuccessful();
        }
        $this->act(['type' => 'wide', 'value' => 0, 'penalty' => 0, 'legal' => true])->assertSuccessful();
        $this->act(['type' => 'runs', 'value' => 2, 'client_id' => 'ball-undo-001'])->assertSuccessful();
        $this->act(['type' => 'undo', 'client_id' => 'undo-undo-001', 'undo_of' => 'ball-undo-001'])->assertSuccessful();

        $m = $this->m->fresh();
        // Replayed from the log: 1, 0, free legal wide = three balls, one run.
        self::assertSame('0.3', $m->overs);
        self::assertSame(1, (int) $m->home_score);
        self::assertSame(3, $m->over_summary[0]['legal']);

        // And three more legal balls close the over on the sixth, not the seventh.
        foreach (range(1, 3) as $_) {
            $this->act(['type' => 'runs', 'value' => 0])->assertSuccessful();
        }
        self::assertSame('1.0', $this->m->fresh()->overs);
    }

    public function test_a_legal_no_ball_counts_for_the_bowler_and_the_over(): void
    {
        $this->act(['type' => 'noball', 'runs_off_bat' => 2, 'penalty' => 1, 'legal' => true])->assertSuccessful();

        $m = $this->m->fresh();
        self::assertSame('0.1', $m->overs);
        self::assertSame(3, (int) $m->home_score);
        $card = $this->card();
        self::assertSame('0.1', $card['overs']);
        self::assertSame(3, $card['runs']);
    }

    public function test_a_tournament_fixture_keeps_standard_rules(): void
    {
        DB::table('live_matches')->where('id', $this->m->id)->update(['tournament_id' => 999]);
        $this->settings(['overs' => 6])->assertStatus(422);
    }
}
