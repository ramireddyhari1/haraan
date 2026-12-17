<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\User;
use App\Support\JwtService;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Carbon;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/** Running a tournament: teams, fixtures that are real matches, and the points table. */
class TournamentBoardTest extends TestCase
{
    use RefreshDatabase;

    private function player(string $username): User
    {
        $p = User::create([
            'name' => ucfirst($username), 'email' => $username.'@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'username' => $username,
            'player_id' => 'HRN'.strtoupper(substr(md5($username), 0, 7)), 'is_guest' => false,
            'district' => 'YSR Kadapa', 'state' => 'Andhra Pradesh', 'primary_sport' => 'cricket', 'trust_score' => 100,
        ]);
        \App\Models\MemberEntitlementOverride::create([
            'user_id' => $p->id,
            'feature_key' => \App\Support\Membership\MemberFeature::TOURNAMENTS_ACTIVE_HOSTED,
            'enabled' => true, 'limit_value' => null, 'reason' => 'test fixture',
        ]);

        return $p;
    }

    private function auth(User $u): array
    {
        return ['Authorization' => 'Bearer '.JwtService::issueForUser($u, (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me'))), 'Accept' => 'application/json'];
    }

    private function tournament(User $host, string $structure = 'league_knockout'): string
    {
        return (string) $this->post('/api/tournaments', [
            'sport' => 'cricket', 'name' => 'Kadapa Box League', 'category' => 'open', 'gender' => 'men',
            'age_group' => 'open', 'city' => 'Kadapa', 'venue' => 'YSR Ground',
            'start_date' => Carbon::today()->addDay()->toDateString(),
            'end_date' => Carbon::today()->addDays(9)->toDateString(),
            'match_format' => 'box', 'overs_per_innings' => 6, 'players_per_side' => 6,
            'ball_type' => 'tennis', 'surface' => 'turf', 'structure' => $structure, 'teams_count' => 4,
            'organizer_name' => 'Reddy', 'organizer_phone' => '9876543210',
        ], $this->auth($host))->assertCreated()->json('data.id');
    }

    private function addTeam(User $host, string $tid, string $name, int $players = 3)
    {
        $members = [];
        for ($i = 1; $i <= $players; $i++) {
            $members[] = ['id' => null, 'name' => "$name P$i", 'isCaptain' => $i === 1];
        }

        return $this->postJson("/api/tournaments/$tid/teams", ['name' => $name, 'emblem' => 'action2', 'members' => $members], $this->auth($host));
    }

    private function finish(string $matchId, string $status, int $home, int $away): void
    {
        LiveMatch::query()->whereKey($matchId)->update([
            'status' => $status, 'home_score' => $home, 'away_score' => $away, 'completed_at' => now(),
        ]);
    }

    public function test_host_enters_teams_draws_a_league_and_the_table_follows_results(): void
    {
        $host = $this->player('reddy');
        $tid = $this->tournament($host);

        foreach (['Kadapa Kings', 'Proddatur Lions', 'Rayachoti Riders', 'Pulivendula Stars'] as $name) {
            $this->addTeam($host, $tid, $name)->assertCreated();
        }
        $this->addTeam($host, $tid, 'kadapa  KINGS')->assertStatus(422);

        $board = $this->postJson("/api/tournaments/$tid/fixtures/generate", [], $this->auth($host))
            ->assertCreated()->json('data.board');
        $this->assertCount(6, $board['fixtures']);
        $this->assertSame('Match 1', $board['fixtures'][0]['label']);
        $this->assertSame('scheduled', $board['fixtures'][0]['state']);
        // The host gets the squads the toss needs; the captain flag rides along.
        $this->assertCount(3, $board['fixtures'][0]['squad_a']);
        $this->assertTrue($board['fixtures'][0]['squad_a'][0]['isCaptain']);
        // Every pairing exactly once.
        $pairs = collect($board['fixtures'])->map(fn ($f) => collect([$f['home']['team_id'], $f['away']['team_id']])->sort()->implode('-'))->unique();
        $this->assertCount(6, $pairs);

        // A fixture is a real scheduled match the host can start like any other.
        $m = LiveMatch::find($board['fixtures'][0]['match_id']);
        $this->assertSame('6 Over Match', $m->competition);
        $this->assertSame((int) $host->id, (int) $m->user_id);
        $this->assertSame('tournament', $m->match_type);
        $this->assertSame('action2', $m->home_emblem);
        $this->assertSame('box', $m->sport_state['format']['ground']);
        $this->getJson('/api/matches/scheduled', $this->auth($host))->assertOk()->assertJsonCount(6, 'data');

        // Drawn once only.
        $this->postJson("/api/tournaments/$tid/fixtures/generate", [], $this->auth($host))->assertStatus(422);

        $f = $board['fixtures'];
        $this->finish($f[0]['match_id'], $f[0]['home']['name'].' won by 12 runs', 60, 48);
        $this->finish($f[1]['match_id'], 'Match tied', 50, 50);
        $this->finish($f[2]['match_id'], 'Abandoned', 0, 0);

        $table = $this->getJson("/api/tournaments/$tid")->assertOk()->json('data.board.points_table');
        $byId = collect($table)->keyBy('team_id');
        $winner = $byId[$f[0]['home']['team_id']];
        $this->assertSame(1, $winner['won']);
        $this->assertGreaterThanOrEqual(2, $winner['points']);
        $this->assertSame('L', collect($byId[$f[0]['away']['team_id']]['form'])->first());
        $this->assertSame(1, $byId[$f[1]['home']['team_id']]['tied']);
        $this->assertSame(1, $byId[$f[2]['away']['team_id']]['no_result']);
        $this->assertSame(1, $table[0]['position']);
        $this->assertSame(6, collect($table)->sum('points'));

        // A team that has played can't be removed; the game itself can't be deleted either.
        $this->deleteJson("/api/tournaments/$tid/teams/".$f[0]['home']['team_id'], [], $this->auth($host))->assertStatus(422);
        $this->deleteJson("/api/tournaments/$tid/fixtures/".$f[0]['match_id'], [], $this->auth($host))->assertStatus(422);
        // An unplayed one can.
        $this->deleteJson("/api/tournaments/$tid/fixtures/".$f[5]['match_id'], [], $this->auth($host))->assertOk()
            ->assertJsonCount(5, 'data.board.fixtures');

        // Knockouts are added one game at a time, labelled by stage.
        $two = collect($table)->take(2)->pluck('team_id')->all();
        $this->postJson("/api/tournaments/$tid/fixtures", ['home_team_id' => $two[0], 'away_team_id' => $two[1], 'stage' => 'final'], $this->auth($host))
            ->assertCreated()->assertJsonPath('data.board.fixtures.5.label', 'Final');
    }

    public function test_only_the_host_runs_it_and_a_knockout_draws_its_first_round(): void
    {
        $host = $this->player('reddy');
        $other = $this->player('ravi');
        $tid = $this->tournament($host, 'knockout');

        $this->addTeam($other, $tid, 'Gatecrashers')->assertStatus(403);
        $this->postJson("/api/tournaments/$tid/teams", ['name' => 'X', 'members' => []])->assertStatus(401);

        foreach (['A Team', 'B Team', 'C Team', 'D Team'] as $name) {
            $this->addTeam($host, $tid, $name)->assertCreated();
        }
        $this->addTeam($host, $tid, 'Solo', 1)->assertCreated();
        // One player is not a side.
        $this->postJson("/api/tournaments/$tid/fixtures/generate", [], $this->auth($host))
            ->assertStatus(422)->assertJsonPath('error', 'Each team needs at least two players: Solo.');
        $solo = collect($this->getJson("/api/tournaments/$tid")->json('data.board.teams'))->firstWhere('name', 'Solo');
        $this->deleteJson("/api/tournaments/$tid/teams/".$solo['id'], [], $this->auth($host))->assertOk();

        $board = $this->postJson("/api/tournaments/$tid/fixtures/generate", [], $this->auth($host))->assertCreated()->json('data.board');
        $this->assertSame(['Semi-final 1', 'Semi-final 2'], collect($board['fixtures'])->pluck('label')->all());
        $this->assertFalse($board['has_table']);
        $this->assertSame([], $board['points_table']);

        // Others see the board but not the squads.
        $seen = $this->getJson("/api/tournaments/$tid", $this->auth($other))->json('data.board');
        $this->assertFalse($seen['can_manage']);
        $this->assertArrayNotHasKey('squad_a', $seen['fixtures'][0]);
    }

    public function test_league_then_semis_then_final_crowns_a_champion(): void
    {
        $host = $this->player('reddy');
        $tid = $this->tournament($host);
        foreach (['A Team', 'B Team', 'C Team', 'D Team'] as $name) {
            $this->addTeam($host, $tid, $name)->assertCreated();
        }
        $board = $this->postJson("/api/tournaments/$tid/fixtures/generate", [], $this->auth($host))->assertCreated()->json('data.board');
        $this->assertNull($board['next_round']);
        $this->assertSame('Finish the 6 league games left, then draw the semi-finals from the table.', $board['next_round_note']);
        $this->postJson("/api/tournaments/$tid/fixtures/next-round", [], $this->auth($host))->assertStatus(422);

        // A beats everyone, B beats C and D, C beats D: table A, B, C, D.
        $rank = ['A Team' => 4, 'B Team' => 3, 'C Team' => 2, 'D Team' => 1];
        foreach ($board['fixtures'] as $f) {
            $win = $rank[$f['home']['name']] > $rank[$f['away']['name']] ? $f['home']['name'] : $f['away']['name'];
            $this->finish($f['match_id'], $win.' won by 5 runs', 0, 0);
        }
        $board = $this->getJson("/api/tournaments/$tid", $this->auth($host))->json('data.board');
        $this->assertSame(['A Team', 'B Team', 'C Team', 'D Team'], collect($board['points_table'])->pluck('name')->all());
        $this->assertSame('Draw the semi-finals', $board['next_round']['title']);
        $this->assertSame(['A Team', 'D Team'], [$board['next_round']['pairs'][0]['home']['name'], $board['next_round']['pairs'][0]['away']['name']]);
        $this->assertSame(['B Team', 'C Team'], [$board['next_round']['pairs'][1]['home']['name'], $board['next_round']['pairs'][1]['away']['name']]);
        // Viewers don't get the host's button.
        $this->assertNull($this->getJson("/api/tournaments/$tid")->json('data.board.next_round'));

        $board = $this->postJson("/api/tournaments/$tid/fixtures/next-round", [], $this->auth($host))->assertCreated()->json('data.board');
        $semis = collect($board['fixtures'])->where('stage', 'semi_final')->values();
        $this->assertSame(['Semi-final 1', 'Semi-final 2'], $semis->pluck('label')->all());
        $this->assertNull($board['next_round']);

        // D upsets A; B wins the other: the final is D v B.
        $this->finish($semis[0]['match_id'], 'D Team won by 2 wickets', 0, 0);
        $this->finish($semis[1]['match_id'], 'B Team won by 9 runs', 0, 0);
        $board = $this->postJson("/api/tournaments/$tid/fixtures/next-round", [], $this->auth($host))->assertCreated()->json('data.board');
        $final = collect($board['fixtures'])->firstWhere('stage', 'final');
        $this->assertSame(['D Team', 'B Team'], [$final['home']['name'], $final['away']['name']]);
        $this->assertNull($board['champion']);

        $this->finish($final['match_id'], 'B Team won by 1 run', 0, 0);
        $board = $this->getJson("/api/tournaments/$tid")->json('data.board');
        $this->assertSame('B Team', $board['champion']['name']);
        $this->postJson("/api/tournaments/$tid/fixtures/next-round", [], $this->auth($host))->assertStatus(422);

        // The match page links back to its tournament.
        $this->getJson('/api/live-matches/'.$final['match_id'])->assertOk()->assertJsonPath('tournament.id', $tid);
    }

    public function test_a_knockout_with_an_odd_team_gives_a_bye(): void
    {
        $host = $this->player('reddy');
        $tid = $this->tournament($host, 'knockout');
        foreach (['A Team', 'B Team', 'C Team'] as $name) {
            $this->addTeam($host, $tid, $name)->assertCreated();
        }
        $board = $this->postJson("/api/tournaments/$tid/fixtures/generate", [], $this->auth($host))->assertCreated()->json('data.board');
        $this->assertCount(1, $board['fixtures']);
        $this->finish($board['fixtures'][0]['match_id'], 'A Team won by 3 runs', 0, 0);

        $board = $this->postJson("/api/tournaments/$tid/fixtures/next-round", [], $this->auth($host))->assertCreated()->json('data.board');
        $final = collect($board['fixtures'])->firstWhere('stage', 'final');
        $this->assertSame(['A Team', 'C Team'], [$final['home']['name'], $final['away']['name']]);
    }
}
