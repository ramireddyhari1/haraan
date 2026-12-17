<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Filament\Pages\ScoringHealthPage;
use App\Models\LiveMatch;
use App\Models\User;
use App\Support\JwtService;
use App\Support\ScoringHealth;
use Filament\Facades\Filament;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Livewire\Livewire;
use Tests\TestCase;

/** The hourly scoring check finds the faults that reached real matches, and only those. */
final class ScoringHealthTest extends TestCase
{
    use RefreshDatabase;

    private User $scorer;

    private function match(): LiveMatch
    {
        $this->scorer ??= User::create([
            'name' => 'Scorer', 'email' => 'scorer@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => 'HRNS1', 'is_guest' => false,
            'state' => 'Andhra Pradesh', 'district' => 'NTR', 'primary_sport' => 'Cricket',
            'sport_attributes' => ['role' => 'Batter', 'batting' => 'Right', 'bowling' => 'Right-arm medium'],
        ]);

        return LiveMatch::create([
            'title' => 'A v B', 'home' => 'ANT', 'away' => 'BEE', 'home_full' => 'Ants', 'away_full' => 'Bees',
            'home_score' => 0, 'away_score' => 0, 'status' => 'Scheduled', 'sport' => 'cricket',
            'competition' => '5 Over Match', 'user_id' => $this->scorer->id,
            'home_squad' => [['id' => 'A1', 'name' => 'Asha'], ['id' => 'A2', 'name' => 'Arun'], ['id' => 'A3', 'name' => 'Anil'], ['id' => 'A4', 'name' => 'Akhil']],
            'away_squad' => [['id' => 'B1', 'name' => 'Bala'], ['id' => 'B2', 'name' => 'Bhanu']],
        ]);
    }

    private function score(LiveMatch $m, array $actions): void
    {
        $token = JwtService::issueForUser($this->scorer, (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me')));
        foreach ($actions as $a) {
            $this->withHeaders(['Authorization' => 'Bearer '.$token])
                ->postJson("/api/matches/{$m->id}/score-action", $a)->assertSuccessful();
        }
    }

    private function kinds(LiveMatch $m): array
    {
        return array_values(array_unique(array_column(ScoringHealth::check($m->fresh()), 0)));
    }

    public function test_a_cleanly_scored_match_has_no_issues(): void
    {
        $m = $this->match();
        $this->score($m, [
            ['type' => 'start', 'batting_team' => 1, 'striker_id' => 'A1', 'non_striker_id' => 'A2', 'bowler_id' => 'B1'],
            ['type' => 'runs', 'value' => 4], ['type' => 'wide', 'value' => 2], ['type' => 'runs', 'value' => 1],
            ['type' => 'wicket', 'dismissal' => 'bowled', 'new_batsman_id' => 'A3', 'out_role' => 'striker'],
            ['type' => 'runs', 'value' => 6], ['type' => 'noball', 'runs_off_bat' => 4], ['type' => 'bye', 'value' => 2],
            ['type' => 'runs', 'value' => 0],
            ['type' => 'change_bowler', 'bowler_id' => 'B2'],
            ['type' => 'runs', 'value' => 1],
        ]);

        self::assertSame([], ScoringHealth::check($m->fresh()));
    }

    public function test_it_catches_match_134s_duplicate_wicket_and_seven_ball_over(): void
    {
        $m = $this->match();
        $this->score($m, [['type' => 'start', 'batting_team' => 1, 'striker_id' => 'A1', 'non_striker_id' => 'A2', 'bowler_id' => 'B1']]);
        // What an older server let through: the same wicket twice, the second a 7th ball.
        $summary = [['over' => 1, 'runs' => 0, 'balls' => ['0', '0', '0', '0', '0', 'W', 'W'], 'batting' => 'home']];
        foreach ([['runs', ['type' => 'runs', 'value' => 0]]] as $_) {
            for ($i = 0; $i < 5; $i++) {
                DB::table('match_actions')->insert(['match_id' => $m->id, 'innings' => 1, 'over_number' => 0, 'ball_number' => $i, 'action_type' => 'runs', 'payload' => '{"type":"runs","value":0}', 'version' => 1, 'created_by' => $this->scorer->id, 'created_at' => now(), 'updated_at' => now()]);
            }
        }
        foreach ([5, 6] as $b) {
            DB::table('match_actions')->insert(['match_id' => $m->id, 'innings' => 1, 'over_number' => 0, 'ball_number' => $b, 'action_type' => 'wicket',
                'payload' => '{"type":"wicket","dismissal":"caught","new_batsman_id":"A3","out_role":"striker"}', 'version' => 1, 'created_by' => $this->scorer->id, 'created_at' => now(), 'updated_at' => now()]);
        }
        $m->forceFill(['over_summary' => $summary])->save();

        $kinds = $this->kinds($m);
        self::assertContains('duplicate_wicket', $kinds);
        self::assertContains('long_over', $kinds);
        self::assertContains('board_mismatch', $kinds, 'the stored board no longer matches its log');
    }

    public function test_it_catches_match_76s_double_start_and_impossible_result(): void
    {
        $m = $this->match();
        $start = '{"type":"start","batting_team":1,"striker_id":"A1","non_striker_id":"A2","bowler_id":"B1"}';
        foreach ([$start, $start] as $p) {
            DB::table('match_actions')->insert(['match_id' => $m->id, 'innings' => 1, 'over_number' => 0, 'ball_number' => 0, 'action_type' => 'start', 'payload' => $p, 'version' => 1, 'created_by' => $this->scorer->id, 'created_at' => now(), 'updated_at' => now()]);
        }
        DB::table('match_actions')->insert(['match_id' => $m->id, 'innings' => 2, 'over_number' => 0, 'ball_number' => 0, 'action_type' => 'runs', 'payload' => '{"type":"runs","value":1}', 'version' => 1, 'created_by' => $this->scorer->id, 'created_at' => now(), 'updated_at' => now()]);
        $m->forceFill(['status' => 'Ants won by 10 wickets', 'home_score' => 1, 'overs' => '0.1'])->save();

        $kinds = $this->kinds($m);
        self::assertContains('repeated_start', $kinds);
        self::assertContains('result_mismatch', $kinds);
    }

    public function test_run_lists_recent_issues_and_ignore_hides_them_for_good(): void
    {
        $m = $this->match();
        $this->score($m, [['type' => 'start', 'batting_team' => 1, 'striker_id' => 'A1', 'non_striker_id' => 'A2', 'bowler_id' => 'B1'], ['type' => 'runs', 'value' => 4]]);
        $m->forceFill(['home_score' => 9])->save(); // the board drifted from its log

        $issues = ScoringHealth::run();
        self::assertSame(['board_mismatch'], array_column($issues, 'kind'));
        self::assertSame(1, ScoringHealth::openCount());

        ScoringHealth::ignore($m->id, 'board_mismatch');
        self::assertSame(0, ScoringHealth::openCount());
        self::assertSame([], ScoringHealth::run(), 'an ignored finding stays hidden on the next run');
    }

    public function test_the_control_page_saves_settings_and_runs_the_check(): void
    {
        $admin = User::create(['name' => 'Admin', 'email' => 'admin@example.test', 'password' => 'secret123', 'role' => 'ADMIN', 'status' => 'active']);
        $this->actingAs($admin);
        Filament::setCurrentPanel(Filament::getPanel('control'));

        Livewire::test(ScoringHealthPage::class)
            ->assertSuccessful()
            ->assertSee('No open issues')
            ->fillForm(['enabled' => false, 'days' => 7])
            ->call('save')
            ->call('runNow')
            ->assertSee('Last checked');

        $s = ScoringHealth::settings();
        self::assertFalse($s['enabled']);
        self::assertSame(7, $s['days']);
        self::assertNotNull($s['last_run_at']);

        $this->artisan('scoring:health')->expectsOutput('Scoring health check is switched off in /control.')->assertSuccessful();
    }

    public function test_the_page_is_listed_in_control_and_opens_for_an_admin(): void
    {
        // A page missing from AdminPanelProvider::pages() still passes Livewire tests but has
        // no route, so no admin could ever reach it.
        $admin = User::create(['name' => 'Admin', 'email' => 'admin2@example.test', 'password' => 'secret123', 'role' => 'ADMIN', 'status' => 'active']);
        $this->actingAs($admin)->get('/control/scoring-health')->assertOk()->assertSee('Scoring health');
    }
}
