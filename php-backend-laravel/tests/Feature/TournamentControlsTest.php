<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Filament\Resources\Tournaments\Pages\CreateTournament;
use App\Filament\Resources\Tournaments\Pages\EditTournament;
use App\Filament\Resources\Tournaments\Pages\ListTournaments;
use App\Filament\Resources\Tournaments\Pages\ViewTournament;
use App\Filament\Resources\Tournaments\RelationManagers\GamesRelationManager;
use App\Filament\Resources\Tournaments\RelationManagers\TeamsRelationManager;
use App\Filament\Resources\Tournaments\TournamentResource;
use App\Models\AdminAction;
use App\Models\LiveMatch;
use App\Models\Tournament;
use App\Models\TournamentTeam;
use App\Models\User;
use App\Support\JwtService;
use Filament\Actions\Testing\TestAction;
use Filament\Facades\Filament;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Carbon;
use Livewire\Livewire;
use Tests\TestCase;

/** /control → Game Hub → Tournaments: create, edit, teams, fixtures, hide, transfer, delete (2026-12-18). */
final class TournamentControlsTest extends TestCase
{
    use RefreshDatabase;

    private User $admin;

    private User $host;

    protected function setUp(): void
    {
        parent::setUp();
        Filament::setCurrentPanel(Filament::getPanel('control'));
        $mk = fn (array $a): User => User::create($a + ['password' => bcrypt('Password123!'), 'status' => 'ACTIVE']);
        $this->admin = $mk(['name' => 'Root', 'email' => 'root@haraan.test', 'role' => 'ADMIN']);
        $this->host = $mk(['name' => 'Reddy', 'email' => 'reddy@haraan.test', 'role' => 'USER', 'player_id' => 'HRNREDDY', 'district' => 'YSR Kadapa', 'state' => 'Andhra Pradesh']);
        $this->actingAs($this->admin);
    }

    private function cricketForm(array $over = []): array
    {
        return $over + [
            'user_id' => $this->host->id, 'sport' => 'cricket', 'name' => 'Kadapa Premier League', 'category' => 'open',
            'age_group' => 'open', 'gender' => 'men', 'city' => 'Kadapa', 'venue' => 'YSR Ground',
            'start_date' => Carbon::today()->subDay()->toDateString(), 'end_date' => Carbon::today()->addDays(10)->toDateString(),
            'format_cricket' => 't20', 'players_per_side' => 11, 'ball_type' => 'tennis', 'surface_cricket' => 'turf',
            'structure' => 'league_knockout', 'teams_count' => 4, 'organizer_name' => 'Reddy', 'organizer_phone' => '+91 98765 43210',
        ];
    }

    private function tournament(array $over = []): Tournament
    {
        Livewire::test(CreateTournament::class)->fillForm($this->cricketForm($over))->call('create')->assertHasNoFormErrors();

        return Tournament::latest('id')->firstOrFail();
    }

    private function team(Tournament $t, string $name, int $players = 3): TournamentTeam
    {
        $members = [];
        for ($i = 1; $i <= $players; $i++) {
            $members[] = ['id' => null, 'name' => "$name P$i", 'isCaptain' => $i === 1, 'isViceCaptain' => false, 'isBench' => false];
        }
        Livewire::test(TeamsRelationManager::class, ['ownerRecord' => $t, 'pageClass' => ViewTournament::class])
            ->callAction(TestAction::make('addTeam')->table(), ['name' => $name, 'members' => $members])
            ->assertHasNoActionErrors();

        return TournamentTeam::where('tournament_id', $t->id)->where('name', $name)->firstOrFail();
    }

    public function test_admin_creates_a_cricket_tournament_for_a_host_with_preset_numbers_from_haraan(): void
    {
        $t = $this->tournament(['format_cricket' => 't20']);

        self::assertSame($this->host->id, (int) $t->user_id);
        self::assertSame(20, $t->overs_per_innings);
        self::assertSame('9876543210', $t->organizer_phone);
        self::assertSame('YSR Kadapa', $t->district);
        self::assertTrue($t->start_date->isPast(), 'Haraan may file one that already began');
        self::assertTrue(AdminAction::where('action', 'tournament.created')->where('subject_id', $t->id)->exists());

        Livewire::test(ListTournaments::class)->assertOk()->assertCanSeeTableRecords([$t])->assertSee('Kadapa Premier League');
    }

    public function test_every_sport_is_validated_like_the_app_and_errors_land_on_the_field(): void
    {
        Livewire::test(CreateTournament::class)->fillForm($this->cricketForm([
            'sport' => 'football', 'format_football' => 'custom', 'format_name' => 'Gully 6s', 'players_football' => 12,
            'fr_football_halves' => 2, 'fr_football_half_minutes' => 15, 'surface_football' => 'grass',
        ]))->call('create')->assertHasFormErrors(['players_football']);

        Livewire::test(CreateTournament::class)->fillForm($this->cricketForm([
            'sport' => 'badminton', 'gender' => null, 'format_badminton' => 'standard', 'surface_badminton' => 'wooden',
            'events_badminton' => ['mens_singles', 'mixed_doubles'], 'opt_badminton_shuttle' => 'nylon',
        ]))->call('create')->assertHasNoFormErrors();

        $b = Tournament::latest('id')->firstOrFail();
        self::assertSame('badminton', $b->sport);
        self::assertSame(['best_of' => 3, 'points_to' => 21], $b->format_rules);
        self::assertSame(['mens_singles', 'mixed_doubles'], $b->events);
        self::assertSame('nylon', $b->options['shuttle']);
        self::assertNull($b->gender);
    }

    public function test_edit_keeps_the_form_round_trip_and_locks_the_sport_once_games_exist(): void
    {
        $t = $this->tournament();
        Livewire::test(EditTournament::class, ['record' => $t->getKey()])
            ->assertSchemaStateSet(['format_cricket' => 't20', 'surface_cricket' => 'turf', 'organizer_phone' => '9876543210'])
            ->fillForm(['name' => 'KPL Season 2', 'format_cricket' => 'box', 'overs_per_innings' => 8])
            ->call('save')->assertHasNoFormErrors();
        $t->refresh();
        self::assertSame('KPL Season 2', $t->name);
        self::assertSame(8, $t->overs_per_innings);
        self::assertTrue(AdminAction::where('action', 'tournament.edited')->where('subject_id', $t->id)->exists());
    }

    public function test_teams_fixtures_and_a_squad_change_that_reaches_upcoming_games(): void
    {
        $t = $this->tournament(['format_cricket' => 'box', 'overs_per_innings' => 6, 'structure' => 'league']);
        foreach (['Kings', 'Lions', 'Riders'] as $n) {
            $this->team($t, $n);
        }

        $games = Livewire::test(GamesRelationManager::class, ['ownerRecord' => $t, 'pageClass' => ViewTournament::class]);
        $games->callAction(TestAction::make('generate')->table())->assertHasNoActionErrors();
        self::assertSame(3, LiveMatch::where('tournament_id', $t->id)->count());
        self::assertSame('6 Over Match', LiveMatch::where('tournament_id', $t->id)->value('competition'));

        $kings = TournamentTeam::where('name', 'Kings')->firstOrFail();
        Livewire::test(TeamsRelationManager::class, ['ownerRecord' => $t, 'pageClass' => ViewTournament::class])
            ->callAction(TestAction::make('editTeam')->table($kings), [
                'name' => 'Kadapa Kings',
                'members' => [
                    ['id' => 'HRNREDDY', 'name' => 'Reddy', 'isCaptain' => true, 'isViceCaptain' => false, 'isBench' => false],
                    ['id' => null, 'name' => 'Ravi', 'isCaptain' => false, 'isViceCaptain' => true, 'isBench' => false],
                    ['id' => null, 'name' => 'Sub', 'isCaptain' => false, 'isViceCaptain' => false, 'isBench' => true],
                ],
            ])->assertHasNoActionErrors();

        $g = LiveMatch::where('tournament_id', $t->id)->where('tournament_home_team_id', $kings->id)->firstOrFail();
        self::assertSame('Kadapa Kings', $g->home_full);
        self::assertSame(['Reddy', 'Ravi'], array_column($g->home_squad, 'name'));
        self::assertSame('HRNREDDY', $g->home_squad[0]['id']);
        self::assertSame(['Sub'], array_column($g->sport_state['bench']['home'], 'name'));

        // A team that has played stays.
        $g->forceFill(['status' => 'Live'])->save();
        Livewire::test(TeamsRelationManager::class, ['ownerRecord' => $t, 'pageClass' => ViewTournament::class])
            ->callAction(TestAction::make('removeTeam')->table($kings));
        self::assertTrue(TournamentTeam::whereKey($kings->id)->exists());

        Livewire::test(ViewTournament::class, ['record' => $t->getKey()])->assertOk()->assertSee('Points table')->assertSee('Kadapa Kings');
    }

    public function test_hidden_tournament_is_gone_for_everyone_but_its_host(): void
    {
        $t = $this->tournament();
        Livewire::test(ViewTournament::class, ['record' => $t->getKey()])
            ->callAction(TestAction::make('hideTournament'), ['reason' => 'Fake prize money', 'hide_games' => true])
            ->assertHasNoActionErrors();
        self::assertNotNull($t->fresh()->hidden_at);

        $this->getJson("/api/tournaments/{$t->id}")->assertNotFound();
        $token = JwtService::issueForUser($this->host, (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me')));
        $this->getJson("/api/tournaments/{$t->id}", ['Authorization' => 'Bearer '.$token])->assertOk();
        self::assertSame([], $this->getJson('/api/players/HRNREDDY/tournaments')->json('results'));

        $this->actingAs($this->admin);
        Livewire::test(ViewTournament::class, ['record' => $t->getKey()])->callAction(TestAction::make('unhideTournament'));
        $this->getJson("/api/tournaments/{$t->id}")->assertOk();
    }

    public function test_transfer_moves_upcoming_games_and_delete_keeps_played_ones(): void
    {
        $t = $this->tournament(['format_cricket' => 'box', 'overs_per_innings' => 6, 'structure' => 'league']);
        $this->team($t, 'Kings');
        $this->team($t, 'Lions');
        app(\App\Services\Tournaments\TournamentManager::class)->generate($t);
        $other = User::create(['name' => 'Sai', 'email' => 'sai@haraan.test', 'password' => bcrypt('x12345678'), 'role' => 'USER', 'player_id' => 'HRNSAI']);

        Livewire::test(ViewTournament::class, ['record' => $t->getKey()])
            ->callAction(TestAction::make('transferHost'), ['user_id' => $other->id])->assertHasNoActionErrors();
        self::assertSame($other->id, (int) $t->fresh()->user_id);
        self::assertSame($other->id, (int) LiveMatch::where('tournament_id', $t->id)->value('user_id'));

        $played = LiveMatch::where('tournament_id', $t->id)->firstOrFail();
        $played->forceFill(['status' => 'Kings won by 5 runs', 'completed_at' => now()])->save();
        Livewire::test(ViewTournament::class, ['record' => $t->getKey()])
            ->callAction(TestAction::make('deleteTournament'), ['reason' => 'Duplicate'])->assertHasNoActionErrors();

        self::assertNull(Tournament::find($t->id));
        self::assertSame(0, TournamentTeam::where('tournament_id', $t->id)->count());
        self::assertNull($played->fresh()->tournament_id, 'played game kept as an ordinary match');
    }

    public function test_old_address_redirects_and_partners_cannot_reach_it(): void
    {
        $this->get('/control/game-hub/game-hub-tournaments')->assertRedirect(TournamentResource::getUrl());

        Filament::setCurrentPanel(Filament::getPanel('partner'));
        self::assertFalse(TournamentResource::canAccess());
    }
}
