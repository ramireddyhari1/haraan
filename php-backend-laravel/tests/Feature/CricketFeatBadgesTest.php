<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\PlayerMatchStat;
use App\Models\User;
use App\Services\CareerBattingService;
use App\Services\Rewards\BadgeService;
use App\Services\Stats\PlayerCareerService;
use App\Support\JwtService;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * Cricket feat badges: feats seen ball by ball (hat-trick, boundary over, winning runs),
 * counted per match into the career, unlocking ladders that rank up Bronze → Platinum (or
 * Legend from the first time), plus the profile showcase and the live form badges.
 */
class CricketFeatBadgesTest extends TestCase
{
    use RefreshDatabase;

    private function player(string $pid, string $district = 'YSR Kadapa'): User
    {
        $u = new User;
        $u->forceFill([
            'name' => 'Player '.$pid, 'email' => strtolower($pid).'@haraan.test',
            'password' => Hash::make('secret123'), 'status' => 'active', 'role' => 'user', 'is_guest' => false,
            'player_id' => $pid, 'primary_sport' => 'Cricket', 'district' => $district, 'state' => 'Andhra Pradesh',
        ])->save();

        return $u;
    }

    private function as(User $u): static
    {
        return $this->withHeader('Authorization', 'Bearer '.JwtService::issueForUser($u, (string) config('app.jwt_secret', env('JWT_SECRET', 'change_me'))));
    }

    /** @param list<array{0: string, 1: array}> $log */
    private function replay(array $log): array
    {
        $scorer = $this->player('HRS'.random_int(100, 999));
        $m = LiveMatch::create([
            'user_id' => $scorer->id, 'title' => 'Ants vs Bees', 'home' => 'ANT', 'away' => 'BEE',
            'home_score' => 0, 'away_score' => 0, 'status' => 'Live', 'sport' => 'cricket',
            'home_squad' => [['id' => 'A1', 'name' => 'Asha'], ['id' => 'A2', 'name' => 'Arun']],
            'away_squad' => [['id' => 'B1', 'name' => 'Bala'], ['id' => 'B2', 'name' => 'Bhanu']],
        ]);
        foreach ($log as [$type, $payload]) {
            DB::table('match_actions')->insert([
                'match_id' => $m->id, 'action_type' => $type, 'payload' => json_encode($payload),
                'created_by' => $scorer->id, 'created_at' => now(), 'updated_at' => now(),
            ]);
        }

        return CareerBattingService::replayMatch($m);
    }

    private function career(string $pid, array $totals, int $matches = 10): void
    {
        DB::table('player_sport_careers')->insert([
            'player_id' => $pid, 'sport' => 'cricket', 'matches' => $matches, 'wins' => 0,
            'losses' => 0, 'draws' => 0, 'totals' => json_encode($totals), 'bests' => json_encode([]),
            'created_at' => now(), 'updated_at' => now(),
        ]);
    }

    private function ledger(string $pid, bool $won, int $xp, $at): void
    {
        static $match = 9000;
        DB::table('match_xp_ledger')->insert([
            'player_id' => $pid, 'match_id' => ++$match, 'xp' => $xp, 'won' => $won,
            'season_month' => $at->format('Y-m'), 'awarded_at' => $at, 'created_at' => $at, 'updated_at' => $at,
        ]);
    }

    // ------------------------------------------------------------------- the replay

    public function test_a_hat_trick_spans_overs_and_a_wide_does_not_break_it(): void
    {
        $dot = ['runs', ['value' => 0]];
        $out = fn (string $next): array => ['wicket', ['dismissal' => 'bowled', 'new_batsman_id' => $next]];
        $innings = $this->replay([
            ['start', ['striker_id' => 'A1', 'non_striker_id' => 'A2', 'bowler_id' => 'B1']],
            $dot, $dot, $dot, $dot, $dot, $out('A3'),          // B1: wicket on the last ball
            ['change_bowler', ['bowler_id' => 'B2']],
            $dot, $dot, $dot, $dot, $dot, $dot,                // B2's over doesn't break B1's run
            ['change_bowler', ['bowler_id' => 'B1']],
            ['wide', ['value' => 1]],                          // nor does a wide
            $out('A4'), $out('A5'),
        ]);

        $this->assertSame(1, $innings[0]['bowling']['B1']['hattricks']);
        $this->assertSame(0, $innings[0]['bowling']['B2']['hattricks']);
    }

    public function test_a_dot_ball_breaks_the_run(): void
    {
        $out = fn (string $next): array => ['wicket', ['dismissal' => 'bowled', 'new_batsman_id' => $next]];
        $innings = $this->replay([
            ['start', ['striker_id' => 'A1', 'non_striker_id' => 'A2', 'bowler_id' => 'B1']],
            $out('A3'), $out('A4'), ['runs', ['value' => 0]], $out('A5'),
        ]);

        $this->assertSame(0, $innings[0]['bowling']['B1']['hattricks']);
    }

    public function test_four_boundaries_in_one_over_and_the_winning_runs(): void
    {
        $innings = $this->replay([
            ['start', ['striker_id' => 'A1', 'non_striker_id' => 'A2', 'bowler_id' => 'B1']],
            ['runs', ['value' => 4]], ['runs', ['value' => 6]], ['runs', ['value' => 4]], ['runs', ['value' => 4]],
            ['runs', ['value' => 0]], ['runs', ['value' => 0]],                 // 18 off the over
            ['start', ['striker_id' => 'B1', 'non_striker_id' => 'B2', 'bowler_id' => 'A1']],
            ['runs', ['value' => 6]], ['runs', ['value' => 6]], ['wide', ['value' => 1]],
            ['runs', ['value' => 4]],                                         // 17: not yet
            ['runs', ['value' => 2]],                                         // 19: won
            ['runs', ['value' => 1]],                                         // after the win: no credit
        ]);

        $this->assertSame(1, $innings[0]['batting']['A1']['boundary_overs']);
        $this->assertSame(0, $innings[0]['batting']['A1']['winning_runs'], 'the first innings has no chase');
        $this->assertSame(1, $innings[1]['batting']['B1']['winning_runs']);
        $this->assertSame(0, $innings[1]['batting']['B1']['boundary_overs'], 'three boundaries, not four');
    }

    // ------------------------------------------------------------------- the career

    public function test_feats_are_counted_once_per_innings_spell_or_match(): void
    {
        $row = fn (array $bat, array $bowl, int $catches = 0): PlayerMatchStat => new PlayerMatchStat([
            'match_id' => 1, 'played' => true,
            'stats' => ['batting' => ['innings' => $bat], 'bowling' => ['innings' => $bowl], 'fielding' => ['catches' => $catches]],
        ]);
        $bat = fn (int $runs, int $balls, int $sixes = 0, array $x = []): array => $x + ['runs' => $runs, 'balls' => $balls, 'fours' => 0, 'sixes' => $sixes, 'out' => true];
        $bowl = fn (int $w, int $runs, int $balls, array $x = []): array => $x + ['wickets' => $w, 'runs' => $runs, 'balls' => $balls, 'maidens' => 0];

        [$t] = app(PlayerCareerService::class)->cricketTotals([
            $row([$bat(104, 50, 6, ['winning_runs' => 1])], [$bowl(5, 20, 18, ['hattricks' => 1, 'maidens' => 1])], 3),
            $row([$bat(32, 15, 0, ['boundary_overs' => 1])], [$bowl(3, 8, 12)]),
            $row([$bat(55, 60)], [$bowl(0, 30, 12)]),
        ]);

        $this->assertSame(2, $t['feat_fifty'], '104 and 55');
        $this->assertSame(1, $t['feat_century']);
        $this->assertSame(2, $t['feat_quickfire'], '104 off 50 and 32 off 15; 55 off 60 is too slow');
        $this->assertSame(1, $t['feat_six_machine']);
        $this->assertSame(1, $t['feat_boundary_rush']);
        $this->assertSame(1, $t['feat_finisher']);
        $this->assertSame(1, $t['feat_hattrick']);
        $this->assertSame(1, $t['feat_five_for']);
        $this->assertSame(2, $t['feat_three_for'], 'a five-for is also a three-for');
        $this->assertSame(1, $t['feat_maiden']);
        $this->assertSame(1, $t['feat_tight_spell'], '8 off 2 overs; 20 off 3 and 30 off 2 are not');
        $this->assertSame(1, $t['feat_safe_hands']);
        $this->assertSame(2, $t['feat_all_rounder'], '104 & 5 and 32 & 3; 55 & 0 is not');
    }

    // ------------------------------------------------------------------- the badges

    public function test_feat_ladders_rank_up_and_legend_feats_start_at_legend(): void
    {
        $this->player('HRFA');
        $this->career('HRFA', ['feat_fifty' => 4, 'feat_hattrick' => 1]);

        $ladders = collect($this->getJson('/api/players/HRFA/badges')->assertOk()->json('ladders'));
        $fifty = $ladders->first(fn ($l) => $l['metric'] === 'feat_fifty');
        $this->assertSame('Half-Century', $fifty['title']);
        $this->assertSame(['bronze', 'silver', 'gold', 'platinum'], array_column($fifty['rungs'], 'tier'));
        $this->assertSame(2, $fifty['unlocked'], 'once and 3 times, not 10');
        $this->assertSame(10, $fifty['next_threshold']);

        $hat = $ladders->first(fn ($l) => $l['metric'] === 'feat_hattrick');
        $this->assertSame(['legend'], array_column($hat['rungs'], 'tier'));
        $this->assertTrue($hat['rungs'][0]['unlocked']);
    }

    public function test_the_showcase_shows_the_rarest_until_the_player_pins_their_own(): void
    {
        $u = $this->player('HRFB');
        $this->career('HRFB', ['feat_fifty' => 12, 'feat_hattrick' => 1, 'feat_maiden' => 1]);

        $show = $this->getJson('/api/players/HRFB')->assertOk()->json('badge_showcase');
        $this->assertCount(3, $show);
        $this->assertSame('cr_hattrick_1', $show[0]['key'], 'Legend first');
        $this->assertSame('cr_fifty_10', $show[1]['key'], 'the top rung of a ladder, not every rung');
        $this->assertSame(12, $show[1]['count']);
        $this->assertFalse($show[0]['pinned']);

        $this->as($u)->putJson('/api/players/me/badges/showcase', ['keys' => ['cr_maiden_1', 'cr_fifty_3']])
            ->assertOk()->assertJsonPath('badge_showcase.0.key', 'cr_maiden_1')->assertJsonPath('badge_showcase.0.pinned', true);
        $this->assertSame(['cr_maiden_1', 'cr_fifty_3'], array_column($this->getJson('/api/players/HRFB')->json('badge_showcase'), 'key'));

        // Only earned badges, and no more than three.
        $this->as($u)->putJson('/api/players/me/badges/showcase', ['keys' => ['cr_century_1']])->assertStatus(422);
        $this->as($u)->putJson('/api/players/me/badges/showcase', ['keys' => ['cr_fifty_1', 'cr_fifty_3', 'cr_fifty_10', 'cr_maiden_1']])->assertStatus(422);

        // Unpinning all goes back to the rarest.
        $this->as($u)->putJson('/api/players/me/badges/showcase', ['keys' => []])->assertOk()
            ->assertJsonPath('badge_showcase.0.key', 'cr_hattrick_1');
    }

    public function test_form_badges_last_only_as_long_as_the_run(): void
    {
        $u = $this->player('HRFC');
        $rival = $this->player('HRFD');
        $now = now();
        $this->ledger('HRFC', false, 10, $now->copy()->subDays(20));
        $this->ledger('HRFC', true, 30, $now->copy()->startOfWeek()->addHour());
        $this->ledger('HRFC', true, 30, $now->copy()->startOfWeek()->addHours(2));
        $this->ledger('HRFC', true, 30, $now->copy()->startOfWeek()->addHours(3));
        $this->ledger('HRFD', true, 50, $now->copy()->startOfWeek()->addHour());

        $form = collect(app(BadgeService::class)->form($u->fresh()))->keyBy('key');
        $this->assertSame('3 wins in a row', $form['form_on_fire']['detail']);
        $this->assertTrue($form->has('form_player_of_week'), '90 XP beats 50 in the district');
        $this->assertSame([], app(BadgeService::class)->form($rival->fresh()));

        // A loss ends the run, and the flame goes out.
        $this->ledger('HRFC', false, 5, $now->copy()->startOfWeek()->addHours(4));
        $this->assertFalse(collect(app(BadgeService::class)->form($u->fresh()))->contains('key', 'form_on_fire'));
    }
}
