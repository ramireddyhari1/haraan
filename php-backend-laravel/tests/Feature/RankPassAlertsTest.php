<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\MatchXpLedger;
use App\Models\Notification;
use App\Models\User;
use App\Services\Social\RankPassNotifier;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Carbon;
use Illuminate\Support\Facades\DB;
use Tests\Feature\Rewards\RewardFixtures;
use Tests\TestCase;

/** "Ravi just passed you": the district board, before and after a match gives its XP. */
final class RankPassAlertsTest extends TestCase
{
    use RefreshDatabase;
    use RewardFixtures;

    protected function setUp(): void
    {
        parent::setUp();
        Carbon::setTestNow('2026-12-15 10:00:00');
        // The test games finish the second they are made; pace is another suite's business.
        $this->rules(['xp.min_seconds_per_over' => 0, 'xp.min_balls_ranked' => 0]);
    }

    protected function tearDown(): void
    {
        Carbon::setTestNow();
        parent::tearDown();
    }

    private function named(string $name, int $xp = 0, string $district = 'YSR Kadapa'): User
    {
        $u = $this->player();
        $u->forceFill(['name' => $name, 'district' => $district])->save();
        if ($xp > 0) {
            MatchXpLedger::create([
                'player_id' => $u->player_id, 'match_id' => 900000 + $u->id, 'sport' => 'football', 'xp' => $xp, 'base_xp' => 25,
                'trust_level' => 'medium', 'trust_multiplier' => 1, 'diversity_multiplier' => 1, 'is_ranked' => true,
                'season_month' => '2026-12', 'awarded_at' => now(),
            ]);
        }

        return $u;
    }

    /** A ranked match won by $home, confirmed by both captains. */
    private function rankedMatch(array $home, array $away, array $attributes = []): void
    {
        $this->settle($this->finishedMatch($home, $away, $attributes), 'medium');
    }

    /** @return list<Notification> */
    private function alerts(User $u): array
    {
        return Notification::query()->where('audience_value', (string) $u->id)->where('source', RankPassNotifier::KIND)->orderBy('id')->get()->all();
    }

    public function test_a_player_who_did_not_play_is_told_who_passed_them(): void
    {
        $me = $this->named('Hari', 10);
        $safe = $this->named('Safe', 5000);
        $ravi = $this->named('Ravi', 9);
        $this->rankedMatch([$ravi, $this->named('B')], [$this->named('C'), $this->named('D')]);

        $rows = $this->alerts($me);
        self::assertCount(1, $rows);
        self::assertSame('Ravi just passed you', $rows[0]->title);
        $rank = array_search($me->player_id, array_column(app(\App\Services\LeaderboardService::class)->monthly('district', null, 'YSR Kadapa'), 'player_id', 'rank'), true);
        self::assertSame("You're now No. {$rank} in YSR Kadapa this month. Play a match to take your place back.", $rows[0]->body);
        self::assertSame('haraan://player/'.$ravi->player_id, $rows[0]->deep_link);
        self::assertSame([], $this->alerts($safe));
        self::assertSame([], $this->alerts($ravi), 'the one who climbed is not told they were passed');
    }

    public function test_only_one_in_a_day_however_often_places_change(): void
    {
        $me = $this->named('Hari', 10);
        $this->rankedMatch([$this->named('Ravi', 9), $this->named('B')], [$this->named('C'), $this->named('D')]);
        $this->rankedMatch([$this->named('Sai', 8), $this->named('E')], [$this->named('F'), $this->named('G')]);
        self::assertCount(1, $this->alerts($me));

        Carbon::setTestNow('2026-12-16 11:00:00');
        $this->rankedMatch([$this->named('Teja', 7), $this->named('H')], [$this->named('I'), $this->named('J')]);
        self::assertCount(2, $this->alerts($me));
    }

    public function test_settling_the_same_match_again_does_not_tell_twice(): void
    {
        $me = $this->named('Hari', 10);
        $match = $this->finishedMatch([$this->named('Ravi', 9), $this->named('B')], [$this->named('C'), $this->named('D')]);
        $this->settle($match, 'medium');
        Carbon::setTestNow('2026-12-17 11:00:00');
        $this->settle($match, 'high');
        self::assertCount(1, $this->alerts($me), 'Ravi was already ahead');
    }

    public function test_matches_that_do_not_count_for_the_board_tell_nobody(): void
    {
        $me = $this->named('Hari', 1);
        $squads = fn (): array => [[$this->named('Ravi'), $this->named('B')], [$this->named('C'), $this->named('D')]];
        // One registered player a side is too few to be ranked.
        $this->rankedMatch([$this->named('Solo')], [$this->named('Other')]);
        [$h, $a] = $squads();
        $this->rankedMatch($h, $a, ['is_private' => true]);
        self::assertSame([], $this->alerts($me));
    }

    public function test_another_district_is_not_affected(): void
    {
        $far = $this->named('Far', 10, 'Annamayya');
        $this->rankedMatch([$this->named('Ravi', 9), $this->named('B')], [$this->named('C'), $this->named('D')]);
        self::assertSame([], $this->alerts($far));
    }

    public function test_a_blocked_player_is_never_named(): void
    {
        $me = $this->named('Hari', 10);
        $ravi = $this->named('Ravi', 9);
        $others = [$this->named('B'), $this->named('C'), $this->named('D')];
        foreach ([$ravi, ...$others] as $u) {
            DB::table('player_blocks')->insert(['blocker_id' => $me->id, 'blocked_id' => $u->id, 'created_at' => now(), 'updated_at' => now()]);
        }
        $this->rankedMatch([$ravi, $others[0]], [$others[1], $others[2]]);
        self::assertSame([], $this->alerts($me));
    }

    public function test_the_switch_and_the_top_limit_in_control(): void
    {
        $this->rules(['social_alerts.rank_passed_top' => 1]);
        $this->named('First', 5000);
        $second = $this->named('Hari', 10);
        $this->rankedMatch([$this->named('Ravi', 9), $this->named('B')], [$this->named('C'), $this->named('D')]);
        self::assertSame([], $this->alerts($second), 'second place is outside a top 1');

        $this->rules(['social_alerts.rank_passed_top' => 50, 'social_alerts.rank_passed' => false]);
        $this->rankedMatch([$this->named('Sai', 9), $this->named('E')], [$this->named('F'), $this->named('G')]);
        self::assertSame(0, Notification::query()->where('source', RankPassNotifier::KIND)->count());
    }
}
