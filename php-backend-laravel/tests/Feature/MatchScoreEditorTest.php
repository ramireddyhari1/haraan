<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Filament\Resources\LiveMatches\Pages\ScoreLiveMatch;
use App\Models\AdminAction;
use App\Models\LiveMatch;
use App\Models\MatchEvent;
use App\Models\User;
use App\Services\MatchEventRecorder;
use App\Services\MatchScoreEditor;
use App\Support\JwtService;
use Filament\Actions\Testing\TestAction;
use Filament\Facades\Filament;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Livewire\Livewire;
use Tests\TestCase;

/** /control → Matches → Score: Haraan corrects the scoring log and the board replays (2026-12-18). */
final class MatchScoreEditorTest extends TestCase
{
    use RefreshDatabase;

    private User $admin;

    private User $creator;

    private LiveMatch $m;

    protected function setUp(): void
    {
        parent::setUp();
        Filament::setCurrentPanel(Filament::getPanel('control'));
        $mk = fn (array $a): User => User::create($a + ['password' => bcrypt('Password123!'), 'status' => 'ACTIVE']);
        $this->admin = $mk(['name' => 'Root', 'email' => 'root@haraan.test', 'role' => 'ADMIN']);
        $this->creator = User::create([
            'name' => 'Scorer', 'email' => 'scorer@haraan.test', 'password' => bcrypt('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => 'HRNS1', 'is_guest' => false,
            'state' => 'Andhra Pradesh', 'district' => 'NTR', 'primary_sport' => 'Cricket',
            'sport_attributes' => ['role' => 'Batter', 'batting' => 'Right', 'bowling' => 'Right-arm medium'],
        ]);
        $this->m = LiveMatch::create([
            'home' => 'ANT', 'away' => 'BEE', 'home_score' => 0, 'away_score' => 0, 'status' => 'Scheduled',
            'sport' => 'cricket', 'competition' => '2 Over Match', 'user_id' => $this->creator->id,
            'home_squad' => [['id' => 'A1', 'name' => 'Asha'], ['id' => 'A2', 'name' => 'Arun'], ['id' => 'A3', 'name' => 'Anil']],
            'away_squad' => [['id' => 'B1', 'name' => 'Bala'], ['id' => 'B2', 'name' => 'Bhanu'], ['id' => 'B3', 'name' => 'Bose']],
        ]);
        $this->act(['type' => 'start', 'innings' => 1, 'batting_team' => 1, 'striker_id' => 'A1', 'non_striker_id' => 'A2', 'bowler_id' => 'B1']);
    }

    private function act(array $body)
    {
        $token = JwtService::issueForUser($this->creator, (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me')));

        $r = $this->withHeaders(["Authorization" => "Bearer ".$token])->postJson("/api/matches/{$this->m->id}/score-action", $body); return $r;
    }

    /** @return list<int> */
    private function ballIds(): array
    {
        return DB::table('match_actions')->where('match_id', $this->m->id)->where('action_type', '!=', 'start')->orderBy('id')->pluck('id')->map(fn ($i) => (int) $i)->all();
    }

    private function balls(): array
    {
        return array_map(fn ($o) => $o['balls'], $this->m->fresh()->over_summary);
    }

    public function test_a_four_that_was_a_six_is_changed_and_the_board_replays(): void
    {
        foreach ([1, 4, 0] as $i => $r) {
            $this->act(['type' => 'runs', 'value' => $r, 'client_id' => "ball-000{$i}"])->assertSuccessful();
        }
        $this->actingAs($this->admin);
        [, $four] = $this->ballIds();

        Livewire::test(ScoreLiveMatch::class, ['record' => $this->m->getKey()])->assertOk()
            ->assertSee('Innings 1')->assertSee('4 runs')
            ->callAction(TestAction::make('editBall')->arguments(['id' => $four]), ['type' => 'runs', 'value' => 6, 'reason' => 'It cleared the rope'])
            ->assertHasNoActionErrors();

        $m = $this->m->fresh();
        self::assertSame(7, (int) $m->home_score);
        self::assertSame('7/0', $m->score_text);
        self::assertSame([['1', '6', '0']], $this->balls());
        // The phone's id stays on its ball: a resend is still recognised as already logged.
        $this->act(['type' => 'runs', 'value' => 4, 'client_id' => 'ball-0001'])->assertJson(['duplicate' => true]);
        self::assertSame(7, (int) $m->fresh()->home_score);
        self::assertTrue(AdminAction::where('action', 'match.score.ball_edited')->where('subject_id', $m->id)->exists());
    }

    public function test_a_missed_ball_goes_in_where_it_was_bowled_and_resends_still_dedupe(): void
    {
        foreach ([1, 2, 3] as $i => $r) {
            $this->act(['type' => 'runs', 'value' => $r, 'client_id' => "ball-000{$i}"])->assertSuccessful();
        }
        $this->actingAs($this->admin);
        [, $two] = $this->ballIds();

        app(MatchScoreEditor::class)->insertDelivery($this->m, $two, ['type' => 'wide', 'extra' => 0], 'Missed wide');

        self::assertSame([['1', 'WD', '2', '3']], $this->balls());
        self::assertSame(7, (int) $this->m->fresh()->home_score);
        self::assertSame('0.3', $this->m->fresh()->overs);
        foreach (['ball-0000', 'ball-0001', 'ball-0002'] as $cid) {
            $this->act(['type' => 'runs', 'value' => 6, 'client_id' => $cid])->assertJson(['duplicate' => true]);
        }
        self::assertSame(7, (int) $this->m->fresh()->home_score);
    }

    public function test_any_ball_can_be_removed_and_the_scorer_carries_on(): void
    {
        foreach ([1, 4, 2] as $r) {
            $this->act(['type' => 'runs', 'value' => $r])->assertSuccessful();
        }
        $this->actingAs($this->admin);
        [$one] = $this->ballIds();

        app(MatchScoreEditor::class)->deleteAction($this->m, $one, 'Phantom tap');
        self::assertSame([['4', '2']], $this->balls());
        self::assertSame(6, (int) $this->m->fresh()->home_score);

        $this->act(['type' => 'runs', 'value' => 1])->assertSuccessful();
        self::assertSame([['4', '2', '1']], $this->balls());
        self::assertSame('0.3', $this->m->fresh()->overs);
    }

    public function test_a_correction_that_wins_the_chase_finishes_the_match(): void
    {
        // Innings 1: 6 runs in 2 overs (12 balls: one 6 then 11 dots).
        $this->act(['type' => 'runs', 'value' => 6])->assertSuccessful();
        for ($i = 0; $i < 11; $i++) {
            $this->act(['type' => 'runs', 'value' => 0])->assertSuccessful();
        }
        $this->act(['type' => 'start', 'innings' => 2, 'batting_team' => 2, 'striker_id' => 'B1', 'non_striker_id' => 'B2', 'bowler_id' => 'A1'])->assertSuccessful();
        $this->act(['type' => 'runs', 'value' => 4])->assertSuccessful();
        self::assertNull($this->m->fresh()->completed_at);

        $this->actingAs($this->admin);
        $last = DB::table('match_actions')->where('match_id', $this->m->id)->max('id');
        app(MatchScoreEditor::class)->editDelivery($this->m, (int) $last, ['type' => 'runs', 'value' => 7], 'Overthrows missed');

        $m = $this->m->fresh();
        self::assertNotNull($m->completed_at);
        self::assertStringContainsString('won by', (string) $m->status);
    }

    public function test_a_match_ended_by_hand_stays_ended_when_the_log_no_longer_decides_it(): void
    {
        $this->act(['type' => 'runs', 'value' => 4])->assertSuccessful();
        $this->m->fresh()->forceFill(['status' => 'ANT won (rain)', 'completed_at' => now()])->save();
        $this->actingAs($this->admin);

        $res = app(MatchScoreEditor::class)->editDelivery($this->m, $this->ballIds()[0], ['type' => 'runs', 'value' => 2], 'Was a two');

        self::assertTrue($res['kept_result']);
        $m = $this->m->fresh();
        self::assertSame('ANT won (rain)', $m->status);
        self::assertNotNull($m->completed_at);
        self::assertSame(2, (int) $m->home_score);
    }

    public function test_a_wicket_correction_brings_in_the_named_batter(): void
    {
        $this->act(['type' => 'runs', 'value' => 0])->assertSuccessful();
        $this->actingAs($this->admin);

        app(MatchScoreEditor::class)->editDelivery($this->m, $this->ballIds()[0], [
            'type' => 'wicket', 'dismissal' => 'caught', 'fielder_id' => 'B2', 'new_batsman_id' => 'A3',
        ], 'Caught at slip, scored as a dot');

        $m = $this->m->fresh();
        self::assertSame('0/1', $m->score_text);
        self::assertSame(['Anil', 'Arun'], array_column($m->batters, 'name'));
        self::assertSame(1, (int) $m->bowler['wickets']);
    }

    public function test_an_innings_start_with_balls_after_it_cannot_be_removed(): void
    {
        $this->act(['type' => 'runs', 'value' => 1])->assertSuccessful();
        $this->actingAs($this->admin);
        $start = (int) DB::table('match_actions')->where('match_id', $this->m->id)->where('action_type', 'start')->value('id');

        $this->expectException(\InvalidArgumentException::class);
        app(MatchScoreEditor::class)->deleteAction($this->m, $start, 'x');
    }

    public function test_football_goals_are_added_in_place_removed_and_put_back(): void
    {
        $f = LiveMatch::create(['home' => 'FCA', 'away' => 'FCB', 'sport' => 'football', 'status' => 'Live', 'user_id' => $this->creator->id, 'home_score' => 0, 'away_score' => 0]);
        $rec = app(MatchEventRecorder::class);
        $g1 = $rec->record($f, ['kind' => 'goal', 'side' => 'home', 'player_name' => 'Ravi', 'minute' => 10]);
        $rec->record($f, ['kind' => 'goal', 'side' => 'away', 'player_name' => 'Sam', 'minute' => 40]);
        $this->actingAs($this->admin);
        $ed = app(MatchScoreEditor::class);

        $ed->addEvent($f, ['kind' => 'goal', 'side' => 'home', 'player_name' => 'Kiran', 'minute' => 20], $g1->sequence, 'Missed goal');
        self::assertSame([2, 1], [(int) $f->fresh()->home_score, (int) $f->fresh()->away_score]);
        self::assertSame(['Ravi', 'Kiran', 'Sam'], MatchEvent::where('live_match_id', $f->id)->orderBy('sequence')->pluck('player_name')->all());

        $ed->removeEvent($f, $g1->id, 'Offside');
        self::assertSame(1, (int) $f->fresh()->home_score);
        $ed->restoreEvent($f, $g1->id, 'VAR said onside');
        self::assertSame(2, (int) $f->fresh()->home_score);

        Livewire::test(ScoreLiveMatch::class, ['record' => $f->getKey()])->assertOk()->assertSee('Kiran')->assertSee('added by Haraan');
    }

    public function test_a_match_with_no_log_can_have_its_score_set_by_hand_and_one_with_a_log_cannot(): void
    {
        $this->actingAs($this->admin);
        $bare = LiveMatch::create(['home' => 'X', 'away' => 'Y', 'sport' => 'cricket', 'status' => 'Live', 'user_id' => $this->creator->id]);

        Livewire::test(ScoreLiveMatch::class, ['record' => $bare->getKey()])
            ->callAction(TestAction::make('setBoard'), ['home_score' => 120, 'away_score' => 98, 'score_text' => '120/4', 'overs' => '20.0', 'reason' => 'Paper scorebook'])
            ->assertHasNoActionErrors();
        self::assertSame('120/4', $bare->fresh()->score_text);

        $this->expectException(\InvalidArgumentException::class);
        app(MatchScoreEditor::class)->setBoard($this->m, ['home_score' => 1, 'away_score' => 1], 'x');
    }
}
