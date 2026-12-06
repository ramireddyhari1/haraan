<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\SavedTeam;
use App\Models\User;
use App\Support\JwtService;
use App\Support\PlatformRules;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/** Build a side once; anyone finds it by name and uses it; only its maker changes it. */
class SavedTeamsTest extends TestCase
{
    use RefreshDatabase;

    private int $n = 0;

    private function player(string $pid, string $name): User
    {
        $this->n++;

        return User::create([
            'name' => $name, 'email' => "p{$this->n}@haraan.test", 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'username' => "p{$this->n}", 'player_id' => $pid,
            'is_guest' => false, 'avatar' => "/storage/avatars/{$pid}.jpg",
        ]);
    }

    private function as(User $u): static
    {
        return $this->withHeader('Authorization', 'Bearer ' . JwtService::issueForUser($u, (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me'))));
    }

    private function save(User $u, string $name, array $members, array $extra = [])
    {
        return $this->as($u)->postJson('/api/teams', ['name' => $name, 'sport' => 'cricket', 'emblem' => 3, 'members' => $members] + $extra);
    }

    public function test_a_team_is_saved_once_and_anyone_finds_and_uses_it(): void
    {
        $ravi = $this->player('HRN00001', 'Ravi Kumar');
        $sai = $this->player('HRN00002', 'Sai Teja');
        $other = $this->player('HRN00003', 'Someone Else');

        $this->save($ravi, '  Kadapa   Kings ', [
            ['id' => 'HRN00001', 'name' => 'whatever the app sent', 'isCaptain' => true],
            ['id' => 'HRN00002', 'name' => 'Sai'],
            ['id' => '', 'name' => 'Guest Gopi', 'isGuest' => true],
        ])->assertCreated()->assertJsonPath('team.name', 'Kadapa Kings')->assertJsonPath('team.players', 3);

        // Someone else searches part of the name and gets the whole squad, faces included.
        $res = $this->as($other)->getJson('/api/teams?q=kings')->assertOk();
        $team = $res->json('teams.0');
        $this->assertSame('Kadapa Kings', $team['name']);
        $this->assertFalse($team['is_mine']);
        $this->assertSame('Ravi Kumar', $team['members'][0]['name']);            // the account's name
        $this->assertTrue($team['members'][0]['isCaptain']);
        $this->assertSame('/storage/avatars/HRN00002.jpg', $team['members'][1]['avatar']);
        $this->assertTrue($team['members'][2]['isGuest']);

        // With no search: my teams — ones I made, and ones I play in.
        $this->as($sai)->getJson('/api/teams')->assertJsonPath('teams.0.name', 'Kadapa Kings');
        $this->assertSame([], $this->as($other)->getJson('/api/teams')->json('teams'));

        // Creating a match with it counts as a use.
        $this->as($other)->postJson("/api/teams/{$team['id']}/used")->assertOk();
        $this->assertSame(1, SavedTeam::find($team['id'])->times_used);
    }

    public function test_only_the_maker_changes_or_deletes_it(): void
    {
        $ravi = $this->player('HRN00001', 'Ravi');
        $other = $this->player('HRN00003', 'Other');
        $id = $this->save($ravi, 'Kings', [['id' => 'HRN00001']])->json('team.id');

        $this->as($other)->postJson("/api/teams/{$id}", ['name' => 'Mine now', 'members' => [['id' => 'HRN00003']]])->assertForbidden();
        $this->as($other)->deleteJson("/api/teams/{$id}")->assertForbidden();

        $this->as($ravi)->postJson("/api/teams/{$id}", ['name' => 'Kings XI', 'members' => [['id' => 'HRN00001'], ['id' => 'HRN00003']]])
            ->assertOk()->assertJsonPath('team.players', 2);
        $this->as($ravi)->deleteJson("/api/teams/{$id}")->assertOk();
        $this->assertNull(SavedTeam::find($id));
    }

    public function test_unknown_players_and_empty_teams_are_turned_away(): void
    {
        $ravi = $this->player('HRN00001', 'Ravi');

        $this->save($ravi, 'Ghosts', [['id' => 'HRN99999']])->assertStatus(422)->assertJsonPath('error', 'No player with ID HRN99999.');
        $this->save($ravi, 'Empty', [])->assertStatus(422);
        $this->assertSame(0, SavedTeam::count());
    }

    public function test_control_limits_and_switch_take_effect(): void
    {
        $ravi = $this->player('HRN00001', 'Ravi');

        PlatformRules::save(['saved_teams.max_per_player' => 1, 'saved_teams.max_players' => 2]);
        $this->save($ravi, 'Too big', [['id' => 'HRN00001'], ['name' => 'G One'], ['name' => 'G Two']])->assertStatus(422);
        $this->save($ravi, 'One', [['id' => 'HRN00001']])->assertCreated();
        $this->save($ravi, 'Two', [['id' => 'HRN00001']])->assertStatus(422);

        PlatformRules::save(['saved_teams.enabled' => false]);
        $this->as($ravi)->getJson('/api/teams?q=one')->assertJsonPath('enabled', false)->assertJsonPath('teams', []);

        // A team /control hides no longer shows in anyone's search.
        PlatformRules::save(['saved_teams.enabled' => true]);
        SavedTeam::query()->update(['is_hidden' => true]);
        $this->assertSame([], $this->as($ravi)->getJson('/api/teams?q=one')->json('teams'));
    }

    public function test_the_saved_teams_page_is_in_control(): void
    {
        // The team first: the app's API call signs in as the player for the rest of the test.
        $ravi = $this->player('HRN00501', 'Ravi');
        $this->save($ravi, 'Kings', [['id' => 'HRN00501']])->assertCreated();
        $team = SavedTeam::first();

        \Filament\Facades\Filament::setCurrentPanel(\Filament\Facades\Filament::getPanel('control'));
        $this->actingAs(User::create([
            'name' => 'Admin', 'email' => 'admin@haraan.test', 'password' => bcrypt('secret123'),
            'role' => 'ADMIN', 'status' => 'active',
        ]));

        \Livewire\Livewire::test(\App\Filament\Resources\SavedTeams\Pages\ListSavedTeams::class)
            ->assertCanSeeTableRecords([$team]);
        \Livewire\Livewire::test(\App\Filament\Resources\SavedTeams\Pages\EditSavedTeam::class, ['record' => $team->getKey()])
            ->fillForm(['name' => 'Kings Renamed', 'is_hidden' => true])
            ->call('save')
            ->assertHasNoFormErrors();
        $this->assertSame('kings renamed', $team->refresh()->name_key);
        $this->assertTrue($team->is_hidden);
    }
}
