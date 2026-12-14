<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\User;
use App\Support\JwtService;
use App\Support\PlatformRules;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * The profile's career layer: Trophies (match awards from the scorecard), Badges (milestone
 * ladders per sport), the career path card (earned tags + next goals) and profile views.
 */
class ProfileCareerBuildingTest extends TestCase
{
    use RefreshDatabase;

    private function player(string $pid, string $sport = 'Cricket', string $email = ''): User
    {
        $u = new User;
        $u->forceFill([
            'name' => 'Player '.$pid, 'email' => $email ?: strtolower($pid).'@haraan.test',
            'password' => Hash::make('secret123'), 'status' => 'active', 'role' => 'user', 'is_guest' => false,
            'player_id' => $pid, 'primary_sport' => $sport, 'district' => 'YSR Kadapa', 'state' => 'Andhra Pradesh',
        ])->save();

        return $u;
    }

    private function as(User $u): static
    {
        return $this->withHeader('Authorization', 'Bearer '.JwtService::issueForUser($u, (string) config('app.jwt_secret', env('JWT_SECRET', 'change_me'))));
    }

    private function finishedMatch(string $sport = 'cricket'): int
    {
        return DB::table('live_matches')->insertGetId([
            'title' => 'RB vs RK', 'home' => 'RB', 'away' => 'RK', 'status' => 'Completed',
            'sport' => $sport, 'competition' => 'Gully Cup', 'match_type' => 'casual',
            'home_squad' => json_encode([]), 'away_squad' => json_encode([]),
            'completed_at' => now(), 'created_at' => now(), 'updated_at' => now(),
        ]);
    }

    private function cricketLine(int $match, string $pid, string $side, array $bat, array $bowl): void
    {
        DB::table('player_match_stats')->insert([
            'match_id' => $match, 'player_id' => $pid, 'player_name' => $pid, 'player_key' => $pid,
            'sport' => 'cricket', 'side' => $side, 'played' => true, 'result' => $side === 'home' ? 'win' : 'loss',
            'runs' => $bat['runs'], 'balls' => $bat['balls'], 'wickets' => $bowl['wickets'],
            'stats' => json_encode(['batting' => ['innings' => [$bat]], 'bowling' => ['innings' => [$bowl]]]),
            'created_at' => now(), 'updated_at' => now(),
        ]);
    }

    private function career(string $pid, string $sport, int $matches, int $wins, array $totals): void
    {
        DB::table('player_sport_careers')->insert([
            'player_id' => $pid, 'sport' => $sport, 'matches' => $matches, 'wins' => $wins,
            'losses' => 0, 'draws' => 0, 'totals' => json_encode($totals), 'bests' => json_encode([]),
            'created_at' => now(), 'updated_at' => now(),
        ]);
    }

    // ------------------------------------------------------------------------ trophies

    public function test_trophies_go_to_the_best_batter_and_bowler_of_the_match(): void
    {
        $this->player('HRNA');
        $this->player('HRNB');
        $m = $this->finishedMatch();
        $this->cricketLine($m, 'HRNA', 'home', ['runs' => 63, 'balls' => 41, 'out' => false], ['wickets' => 0, 'runs' => 20, 'balls' => 12]);
        $this->cricketLine($m, 'HRNB', 'away', ['runs' => 12, 'balls' => 10, 'out' => true], ['wickets' => 4, 'runs' => 37, 'balls' => 35]);

        $a = $this->getJson('/api/players/HRNA/trophies')->assertOk()->json();
        $this->assertSame(1, $a['total']);
        $this->assertSame('best_batter', $a['trophies'][0]['award']);
        $this->assertSame('63* (41)', $a['trophies'][0]['figures']);
        $this->assertSame('RK', $a['trophies'][0]['match']['opponent']);

        $b = $this->getJson('/api/players/HRNB/trophies')->json();
        $this->assertSame(['best_bowler'], array_column($b['trophies'], 'award'));
        $this->assertSame('4/37 (5.5 ov)', $b['trophies'][0]['figures']);
    }

    /** Each trophy carries the scorecard line the app prints: value and unit, then team vs team. */
    public function test_trophies_carry_scorecard_sections_and_both_teams(): void
    {
        $this->player('HRNA');
        $this->player('HRNB');
        $m = $this->finishedMatch();
        $this->cricketLine($m, 'HRNA', 'home', ['runs' => 63, 'balls' => 41, 'out' => false, 'fours' => 5, 'sixes' => 4], ['wickets' => 0, 'runs' => 20, 'balls' => 12]);
        $this->cricketLine($m, 'HRNB', 'away', ['runs' => 12, 'balls' => 10, 'out' => true], ['wickets' => 4, 'runs' => 37, 'balls' => 35, 'maidens' => 0]);

        $a = $this->getJson('/api/players/HRNA/trophies')->json('trophies.0');
        $this->assertSame([['title' => 'Batting', 'items' => [
            ['v' => '63*', 'u' => '(41)'], ['v' => '5', 'u' => '4s'], ['v' => '4', 'u' => '6s'], ['v' => '153.66', 'u' => 'SR'],
        ]]], $a['sections']);
        $this->assertSame('RB', $a['match']['team']);
        $this->assertSame('RK', $a['match']['opponent']);

        $b = $this->getJson('/api/players/HRNB/trophies')->json('trophies.0');
        $this->assertSame([['title' => 'Bowling', 'items' => [
            ['v' => '5.5', 'u' => 'Ov.'], ['v' => '0', 'u' => 'M'], ['v' => '37', 'u' => 'R'], ['v' => '4', 'u' => 'W'], ['v' => '6.34', 'u' => 'E'],
        ]]], $b['sections']);
        $this->assertSame('RK', $b['match']['team']);
    }

    public function test_a_tie_at_the_top_gives_both_players_the_award_and_low_scores_earn_nothing(): void
    {
        $this->player('HRNA');
        $this->player('HRNB');
        $m = $this->finishedMatch();
        $this->cricketLine($m, 'HRNA', 'home', ['runs' => 8, 'balls' => 6, 'out' => true], ['wickets' => 1, 'runs' => 10, 'balls' => 6]);
        $this->cricketLine($m, 'HRNB', 'away', ['runs' => 8, 'balls' => 6, 'out' => true], ['wickets' => 1, 'runs' => 10, 'balls' => 6]);

        foreach (['HRNA', 'HRNB'] as $pid) {
            // 8 runs is under the default 10-run minimum: no best batter, but both share best bowler.
            $this->assertSame(['best_bowler'], array_column($this->getJson("/api/players/$pid/trophies")->json('trophies'), 'award'));
        }

        PlatformRules::save(['player_profile.trophy_min_runs' => 5]);
        $this->assertContains('best_batter', array_column($this->getJson('/api/players/HRNA/trophies')->json('trophies'), 'award'));
    }

    public function test_football_top_scorer_and_the_admin_switch(): void
    {
        $this->player('HRNF', 'Football');
        $m = $this->finishedMatch('football');
        DB::table('player_match_stats')->insert([
            ['match_id' => $m, 'player_id' => 'HRNF', 'player_name' => 'F', 'player_key' => 'f', 'sport' => 'football', 'side' => 'home', 'played' => true, 'result' => 'win', 'runs' => 0, 'balls' => 0, 'wickets' => 0, 'stats' => json_encode(['goals' => 2]), 'created_at' => now(), 'updated_at' => now()],
            ['match_id' => $m, 'player_id' => null, 'player_name' => 'Guest', 'player_key' => 'g', 'sport' => 'football', 'side' => 'away', 'played' => true, 'result' => 'loss', 'runs' => 0, 'balls' => 0, 'wickets' => 0, 'stats' => json_encode(['goals' => 1]), 'created_at' => now(), 'updated_at' => now()],
        ]);

        $t = $this->getJson('/api/players/HRNF/trophies')->json('trophies');
        $this->assertSame('top_scorer', $t[0]['award']);
        $this->assertSame('2 goals', $t[0]['figures']);

        PlatformRules::save(['player_profile.trophies_enabled' => false]);
        $this->assertSame(0, $this->getJson('/api/players/HRNF/trophies')->json('total'));
        $this->assertFalse($this->getJson('/api/players/HRNF')->json('career_tabs.trophies'));
    }

    // -------------------------------------------------------------------------- badges

    public function test_badges_are_ladders_in_the_players_own_sports(): void
    {
        $this->player('HRNC');
        $this->career('HRNC', 'cricket', 6, 4, ['runs' => 120, 'sixes' => 3, 'wickets' => 2]);

        $res = $this->getJson('/api/players/HRNC/badges')->assertOk()->json();
        $ladders = collect($res['ladders']);
        $runs = $ladders->first(fn ($l) => $l['sport'] === 'cricket' && $l['metric'] === 'runs');
        $this->assertNotNull($runs);
        $this->assertSame(120, $runs['value']);
        $this->assertSame(250, $runs['next_threshold']);
        $this->assertSame(1, $runs['unlocked'], '100 runs reached, 250 not');
        $this->assertTrue($runs['rungs'][0]['unlocked']);

        $matches = $ladders->first(fn ($l) => $l['sport'] === 'cricket' && $l['metric'] === 'sport_matches');
        $this->assertSame(6, $matches['value']);
        $this->assertSame(1, $matches['unlocked'], '5 matches reached');

        // A cricketer is never shown football's goal ladder.
        $this->assertNull($ladders->first(fn ($l) => $l['metric'] === 'goals'));
        $this->assertGreaterThan(0, $res['total']);
    }

    public function test_a_footballer_sees_football_ladders_not_cricket_ones(): void
    {
        $this->player('HRNF', 'Football');
        $ladders = collect($this->getJson('/api/players/HRNF/badges')->json('ladders'));

        $this->assertNotNull($ladders->first(fn ($l) => $l['metric'] === 'goals'));
        $this->assertNull($ladders->first(fn ($l) => $l['metric'] === 'runs'));
        $this->assertNull($ladders->first(fn ($l) => $l['metric'] === 'high_score'), 'Half Century is cricket’s');
    }

    // ---------------------------------------------------------------------- career path

    public function test_a_new_player_gets_first_goals_and_no_tags(): void
    {
        $this->player('HRNN');
        $path = $this->getJson('/api/players/HRNN')->assertOk()->json('career_path');

        $this->assertSame([], $path['tags']);
        $this->assertCount(3, $path['next']);
        $this->assertContains('First Match', array_column($path['next'], 'label'));
        $this->assertSame(0, $path['next'][0]['value']);
    }

    public function test_tags_wait_for_fifty_matches_and_show_how_many_are_left(): void
    {
        $u = $this->player('HRNL');
        $this->career('HRNL', 'cricket', 32, 25, [
            'runs' => 2000, 'balls_faced' => 1000, 'outs' => 20, 'batting_innings' => 32, 'sixes' => 120,
        ]);

        $path = $this->as($u)->getJson('/api/players/HRNL')->json('career_path');
        $this->assertSame([], $path['tags']);
        $this->assertSame(['sport' => 'cricket', 'matches' => 32, 'needed' => 50], $path['locked']);

        PlatformRules::save(['player_profile.tags_min_matches' => 30]);
        $path = $this->getJson('/api/players/HRNL')->json('career_path');
        $this->assertNull($path['locked']);
        $this->assertContains('hard_hitter', array_column($path['tags'], 'key'));
    }

    public function test_tags_come_from_real_figures_and_follow_the_admin_thresholds(): void
    {
        $this->player('HRNH');
        PlatformRules::save(['player_profile.tags_max' => 12]); // every tag, to check each rule
        // A batter who hits hard and a bowler who is cheap but rarely strikes.
        $this->career('HRNH', 'cricket', 60, 40, [
            'runs' => 1200, 'balls_faced' => 750, 'outs' => 40, 'batting_innings' => 58,
            'fours' => 90, 'sixes' => 70,
            'wickets' => 20, 'balls_bowled' => 600, 'runs_conceded' => 640, 'dots_bowled' => 290,
            'catches' => 30, 'run_outs' => 3, 'stumpings' => 0,
        ]);

        $tags = collect($this->getJson('/api/players/HRNH')->json('career_path.tags'))->keyBy('key');
        $this->assertSame('Strike rate 160.0 over 750 balls', $tags['hard_hitter']['why']);
        $this->assertSame('bat', $tags['hard_hitter']['kind']);
        $this->assertTrue($tags->has('run_machine'), '1200 runs at 30.0');
        $this->assertFalse($tags->has('anchor'), 'a hard hitter is not an anchor');
        $this->assertSame('Economy 6.40 over 100 overs', $tags['economical']['why']);
        $this->assertTrue($tags->has('dot_ball_bowler'), '48% dots');
        $this->assertFalse($tags->has('strike_bowler'), 'a wicket every 30 balls');
        $this->assertFalse($tags->has('wicket_taker'));
        $this->assertSame('30 catches', $tags['safe_hands']['why']);
        $this->assertFalse($tags->has('all_rounder'), 'only 20 wickets');

        // The header shows two: the best batting tag, then the best bowling one.
        $keys = array_column($this->getJson('/api/players/HRNH')->json('career_path.tags'), 'key');
        $this->assertSame(['hard_hitter', 'economical', 'safe_hands'], array_slice($keys, 0, 3));

        PlatformRules::save(['player_profile.tag_hard_hitter_strike_rate' => 170]);
        $tags = collect($this->getJson('/api/players/HRNH')->json('career_path.tags'))->keyBy('key');
        $this->assertFalse($tags->has('hard_hitter'));
        $this->assertTrue($tags->has('anchor'), 'below the hard-hitting mark, a 30 average is an anchor');

        PlatformRules::save(['player_profile.career_path_enabled' => false]);
        $this->assertNull($this->getJson('/api/players/HRNH')->json('career_path'));
    }

    public function test_a_wicket_taking_all_rounder_leads_with_all_rounder(): void
    {
        $this->player('HRNA');
        $this->career('HRNA', 'cricket', 80, 40, [
            'runs' => 900, 'balls_faced' => 800, 'outs' => 60, 'batting_innings' => 70,
            'wickets' => 70, 'balls_bowled' => 900, 'runs_conceded' => 1200,
            'catches' => 10, 'run_outs' => 12, 'stumpings' => 0,
        ]);

        $keys = array_column($this->getJson('/api/players/HRNA')->json('career_path.tags'), 'key');
        $this->assertSame('all_rounder', $keys[0]);
        $this->assertContains('wicket_taker', $keys);
        $this->assertContains('strike_bowler', $keys, 'a wicket every 12.9 balls');
        $this->assertContains('rocket_arm', $keys);
        $this->assertNotContains('economical', $keys, 'economy 8.00');
    }

    // --------------------------------------------------------------------------- views

    public function test_views_count_people_once_a_day_and_never_the_owner(): void
    {
        $owner = $this->player('HRNO');
        $viewer = $this->player('HRNV');

        $this->as($viewer)->getJson('/api/players/HRNO')->assertJsonPath('profile_views', 1);
        $this->as($viewer)->getJson('/api/players/HRNO')->assertJsonPath('profile_views', 1);
        $this->as($owner)->getJson('/api/players/HRNO')->assertJsonPath('profile_views', 1);
        $this->as($owner)->getJson('/api/players/me')->assertJsonPath('profile_views', 1);

        PlatformRules::save(['player_profile.views_public' => false]);
        $this->as($viewer)->getJson('/api/players/HRNO')->assertJsonPath('profile_views', null);
        $this->as($owner)->getJson('/api/players/me')->assertJsonPath('profile_views', 1);
    }

    // ------------------------------------------------------------------------ stats line

    /** The bowler's dots, wides and no-balls are counted ball by ball from the scorer's log. */
    public function test_the_replay_counts_dot_balls_wides_and_no_balls(): void
    {
        $scorer = $this->player('HRNS');
        $m = \App\Models\LiveMatch::create([
            'user_id' => $scorer->id,
            'title' => 'Ants vs Bees', 'home' => 'ANT', 'away' => 'BEE', 'home_score' => 0, 'away_score' => 0,
            'status' => 'Live', 'sport' => 'cricket',
            'home_squad' => [['id' => 'A1', 'name' => 'Asha'], ['id' => 'A2', 'name' => 'Arun']],
            'away_squad' => [['id' => 'B1', 'name' => 'Bala']],
        ]);
        $log = [
            ['start', ['batting_team' => 1, 'striker_id' => 'A1', 'non_striker_id' => 'A2', 'bowler_id' => 'B1']],
            ['runs', ['value' => 0]],                       // dot
            ['wide', ['value' => 1]],                       // wide, not a ball
            ['runs', ['value' => 4]],
            ['legbye', ['value' => 1]],                     // not the bowler's run: a dot to him
            ['noball', ['runs_off_bat' => 0]],              // no-ball, not a ball
            ['wicket', ['dismissal' => 'bowled', 'new_batsman_id' => '']],  // dot
        ];
        foreach ($log as [$type, $payload]) {
            DB::table('match_actions')->insert([
                'match_id' => $m->id, 'action_type' => $type, 'payload' => json_encode($payload),
                'created_by' => $scorer->id, 'created_at' => now(), 'updated_at' => now(),
            ]);
        }

        $b = \App\Services\CareerBattingService::replayMatch($m)[0]['bowling']['B1'];
        $this->assertSame(4, $b['balls']);
        $this->assertSame(3, $b['dots']);
        $this->assertSame(1, $b['wides']);
        $this->assertSame(1, $b['noballs']);
    }

    /**
     * The Stats tab reads like a scorebook: Matches beside Innings (a match where they did
     * not bat is still a match), ducks counted, and bowling extras carried through.
     */
    public function test_the_stats_line_has_matches_innings_and_ducks(): void
    {
        $this->player('HRNA');
        $line = function (array $bat, ?array $bowl): void {
            $m = $this->finishedMatch();
            $stats = ['batting' => ['innings' => $bat === [] ? [] : [$bat]]];
            if ($bowl !== null) {
                $stats['bowling'] = ['innings' => [$bowl]];
            }
            DB::table('player_match_stats')->insert([
                'match_id' => $m, 'player_id' => 'HRNA', 'player_name' => 'A', 'player_key' => 'HRNA',
                'sport' => 'cricket', 'side' => 'home', 'played' => true, 'result' => 'win',
                'runs' => $bat['runs'] ?? 0, 'balls' => $bat['balls'] ?? 0, 'wickets' => 0,
                'stats' => json_encode($stats), 'created_at' => now(), 'updated_at' => now(),
            ]);
        };
        $line(['runs' => 0, 'balls' => 3, 'out' => true, 'fours' => 0, 'sixes' => 0], ['wickets' => 2, 'runs' => 20, 'balls' => 24, 'maidens' => 0, 'dots' => 9, 'wides' => 2, 'noballs' => 1]);
        $line(['runs' => 35, 'balls' => 20, 'out' => false, 'fours' => 4, 'sixes' => 1], null);
        $line([], ['wickets' => 1, 'runs' => 30, 'balls' => 24, 'maidens' => 0, 'dots' => 6, 'wides' => 0, 'noballs' => 0]);
        app(\App\Services\Stats\PlayerCareerService::class)->refresh(['HRNA']);

        $groups = collect($this->getJson('/api/players/HRNA')->assertOk()->json('career_book.sports.0.groups'))->keyBy('title');
        $bat = collect($groups['Batting']['stats'])->pluck('value', 'label');
        $this->assertSame('3', $bat['Matches']);
        $this->assertSame('2', $bat['Innings']);
        $this->assertSame('1', $bat['Not out']);
        $this->assertSame('1', $bat['Ducks']);
        $this->assertSame('1', $bat['30s']);

        $bowl = collect($groups['Bowling']['stats'])->pluck('value', 'label');
        $this->assertSame('2', $bowl['Matches']);
        $this->assertSame('15', $bowl['Dot balls']);
        $this->assertSame('2', $bowl['Wides']);
        $this->assertSame('1', $bowl['No balls']);

        $this->assertSame('3', collect($groups['Fielding']['stats'])->pluck('value', 'label')['Matches']);
    }
}
