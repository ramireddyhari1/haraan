<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Tests\TestCase;

/** The profile Insights tab's "How they got out": counted off the scorer's dismissal key. */
class PlayerFormDismissalsTest extends TestCase
{
    use RefreshDatabase;

    /** One finished match where H1 opens and is out on the first ball with `$wicket`. */
    private function inningsOut(array $wicket): void
    {
        $m = LiveMatch::create([
            'title' => 'A vs B', 'home' => 'A', 'away' => 'B', 'status' => 'Completed',
            'user_id' => User::factory()->create()->id,
            'home_squad' => [['id' => 'H1', 'name' => 'Arun'], ['id' => 'H2', 'name' => 'Bala'], ['id' => 'H3', 'name' => 'Chetan']],
            'away_squad' => [['id' => 'SAI', 'name' => 'Sai']],
        ]);
        $m->completed_at = now();
        $m->save();
        foreach ([
            ['start', ['batting_team' => 1, 'striker_id' => 'H1', 'non_striker_id' => 'H2', 'bowler_id' => 'SAI']],
            ['runs', ['value' => 4]],
            ['wicket', $wicket + ['new_batsman_id' => 'H3']],
        ] as [$type, $p]) {
            DB::table('match_actions')->insert([
                'match_id' => $m->id, 'created_by' => $m->user_id, 'action_type' => $type,
                'payload' => json_encode($p), 'created_at' => now(), 'updated_at' => now(),
            ]);
        }
    }

    public function test_dismissals_are_tallied_by_how_they_happened(): void
    {
        $this->inningsOut(['dismissal' => 'caught']);
        $this->inningsOut(['dismissal' => 'Caught']);
        $this->inningsOut(['dismissal' => 'bowled']);
        $this->inningsOut([]); // scored before the scorer asked how

        $d = $this->getJson('/api/players/H1/form')->assertOk()->json('data.dismissals');

        $this->assertSame(4, $d['innings']);
        $this->assertSame(4, $d['outs']);
        $this->assertSame(['label' => 'Caught', 'count' => 2], $d['kinds'][0]);
        $kinds = collect($d['kinds'])->pluck('count', 'label')->all();
        $this->assertSame(1, $kinds['Bowled']);
        $this->assertSame(1, $kinds['Not recorded']);
    }

    public function test_a_batter_never_out_has_no_dismissal_block(): void
    {
        $this->inningsOut(['dismissal' => 'caught']);

        // H2 stood at the non-striker's end and never faced a ball, so never batted.
        $this->assertNull($this->getJson('/api/players/H2/form')->assertOk()->json('data.dismissals'));
    }

    public function test_partnerships_name_the_partner_and_count_the_stand(): void
    {
        User::factory()->create(['player_id' => 'H2', 'name' => 'Bala Krishna']);
        $this->inningsOut(['dismissal' => 'caught']);
        $this->inningsOut(['dismissal' => 'bowled']);

        $p = $this->getJson('/api/players/H1/form')->assertOk()->json('data.partnerships');

        $this->assertSame(2, $p['stands']);
        $this->assertSame(8, $p['runs']);
        // Arun hit the four, then was out: a 4-run stand off 2 balls, all of it his.
        $this->assertSame(4, $p['best'][0]['runs']);
        $this->assertSame(2, $p['best'][0]['balls']);
        $this->assertSame(4, $p['best'][0]['mine']);
        $this->assertSame('Bala Krishna', $p['best'][0]['partner']['name']);
        $this->assertSame(['id' => 'H2', 'runs' => 8, 'stands' => 2], [
            'id' => $p['partners'][0]['partner']['id'],
            'runs' => $p['partners'][0]['runs'],
            'stands' => $p['partners'][0]['stands'],
        ]);
    }

    public function test_each_match_carries_the_players_own_line(): void
    {
        $this->inningsOut(['dismissal' => 'caught']);

        $bat = $this->getJson('/api/players/H1/form')->assertOk()->json('data.matches');
        $line = array_values($bat)[0]['bat'];
        $this->assertSame(['runs' => 4, 'balls' => 2, 'fours' => 1, 'sixes' => 0, 'notOut' => false], $line);

        $bowl = array_values($this->getJson('/api/players/SAI/form')->assertOk()->json('data.matches'))[0]['bowl'];
        $this->assertSame(1, $bowl['wickets']);
        $this->assertSame(4, $bowl['runs']);
        $this->assertSame('0.2', $bowl['overs']);
    }

    public function test_an_innings_names_both_teams_in_full_on_the_day_it_was_played(): void
    {
        $this->inningsOut(['dismissal' => 'caught']);
        $m = LiveMatch::query()->latest('id')->first();
        $m->forceFill(['home_full' => 'vs Stars', 'away_full' => 'Labbipet Lions', 'completed_at' => '2026-10-20 18:00:00'])->save();

        $line = $this->getJson('/api/players/H1/form')->assertOk()->json('data.batting.innings.0');

        $this->assertSame('vs Stars vs Labbipet Lions', $line['match']);
        $this->assertSame('20/10/26', $line['date']);
    }
}
