<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\MatchXpLedger;
use App\Models\Notification;
use App\Models\PlayerMatchStat;
use App\Models\User;
use App\Services\Social\ComebackNotifier;
use App\Services\Social\MatchNotifier;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Carbon;
use Illuminate\Support\Facades\DB;
use Tests\Feature\Rewards\RewardFixtures;
use Tests\TestCase;

/** The month's highest score in a district, and the weekly invite to players who stopped. */
final class PlayerEncouragementTest extends TestCase
{
    use RefreshDatabase;
    use RewardFixtures;

    protected function setUp(): void
    {
        parent::setUp();
        Carbon::setTestNow('2026-12-18 12:30:00'); // Friday 6 PM in India
    }

    protected function tearDown(): void
    {
        Carbon::setTestNow();
        parent::tearDown();
    }

    private function named(string $name, string $district = 'YSR Kadapa'): User
    {
        $u = $this->player();
        $u->forceFill(['name' => $name, 'district' => $district])->save();

        return $u;
    }

    /** @return list<Notification> */
    private function alerts(User $u, string $kind): array
    {
        return Notification::query()->where('audience_value', (string) $u->id)->where('source', $kind)->orderBy('id')->get()->all();
    }

    /** @param array<int, array{0: User, 1: int}> $scores */
    private function scored(array $scores, bool $ranked = true): LiveMatch
    {
        $m = LiveMatch::create(['title' => 'x', 'home' => 'Ants', 'away' => 'Bees', 'sport' => 'cricket', 'status' => 'Ants won by 5 runs', 'is_ranked' => $ranked]);
        foreach ($scores as [$u, $runs]) {
            MatchXpLedger::create(['player_id' => $u->player_id, 'match_id' => $m->id, 'sport' => 'cricket', 'xp' => 10, 'runs' => $runs, 'base_xp' => 25,
                'trust_level' => 'medium', 'trust_multiplier' => 1, 'diversity_multiplier' => 1, 'is_ranked' => $ranked,
                'season_month' => '2026-12', 'awarded_at' => now()]);
        }
        app(MatchNotifier::class)->topScores($m);
        app(MatchNotifier::class)->topScores($m);

        return $m;
    }

    public function test_the_months_best_score_in_the_district_is_told_once(): void
    {
        [$a, $b] = [$this->named('Hari'), $this->named('Ravi')];
        $this->scored([[$a, 40], [$b, 35]]);
        $rows = $this->alerts($a, MatchNotifier::TOP_SCORE);
        self::assertCount(1, $rows);
        self::assertSame('Highest score in YSR Kadapa this month: 40 by you!', $rows[0]->title);
        self::assertSame([], $this->alerts($b, MatchNotifier::TOP_SCORE));

        $this->scored([[$b, 40]]);
        self::assertSame([], $this->alerts($b, MatchNotifier::TOP_SCORE), 'equalled is not beaten');
        $this->scored([[$b, 92]]);
        self::assertCount(1, $this->alerts($b, MatchNotifier::TOP_SCORE));
    }

    public function test_small_scores_unranked_games_and_other_districts(): void
    {
        [$a, $b, $far] = [$this->named('Hari'), $this->named('Ravi'), $this->named('Far', 'Annamayya')];
        $this->scored([[$a, 29]]);
        $this->scored([[$a, 80]], ranked: false);
        self::assertSame([], $this->alerts($a, MatchNotifier::TOP_SCORE));
        $this->scored([[$b, 60], [$far, 45]]);
        self::assertCount(1, $this->alerts($far, MatchNotifier::TOP_SCORE), 'best in their own district');
        $this->rules(['match_alerts.top_score' => false]);
        $this->scored([[$a, 99]]);
        self::assertSame([], $this->alerts($a, MatchNotifier::TOP_SCORE));
    }

    public function test_settling_a_real_match_reaches_the_top_score_check(): void
    {
        $this->rules(['xp.min_seconds_per_over' => 0, 'xp.min_balls_ranked' => 0, 'match_alerts.top_score_min' => 1]);
        $u = array_map(fn (string $n): User => $this->named($n), ['A', 'B', 'C', 'D']);
        $m = $this->finishedMatch([$u[0], $u[1]], [$u[2], $u[3]], ['sport' => 'cricket', 'user_id' => $u[0]->id], followThrough: false);
        $row = ['match_id' => $m->id, 'innings' => 1, 'over_number' => 0, 'ball_number' => 0, 'version' => 1, 'created_by' => $u[0]->id, 'created_at' => now(), 'updated_at' => now()];
        DB::table('match_actions')->insert($row + ['action_type' => 'start', 'payload' => json_encode(['batting_team' => 1, 'striker_id' => $u[0]->player_id, 'non_striker_id' => $u[1]->player_id, 'bowler_id' => $u[2]->player_id])]);
        DB::table('match_actions')->insert($row + ['action_type' => 'runs', 'payload' => json_encode(['value' => 6])]);
        app(\App\Services\MatchCompletion::class)->followThrough((int) $m->id, true);
        $this->settle($m, 'medium');
        self::assertCount(1, $this->alerts($u[0], MatchNotifier::TOP_SCORE));
    }

    /** @param list<User> $home @param list<User> $away */
    private function game(int $daysAgo, array $home, array $away = [], array $attributes = []): void
    {
        $m = LiveMatch::create(array_merge(['title' => 'x', 'home' => 'Ants', 'away' => 'Bees', 'sport' => 'cricket', 'status' => 'Completed',
            'completed_at' => now()->subDays($daysAgo), 'is_private' => false], $attributes));
        foreach (['home' => $home, 'away' => $away] as $side => $users) {
            foreach ($users as $u) {
                PlayerMatchStat::create(['match_id' => $m->id, 'sport' => 'cricket', 'side' => $side, 'player_key' => $u->player_id,
                    'player_id' => $u->player_id, 'user_id' => $u->id, 'player_name' => $u->name, 'played' => true, 'stats' => []]);
            }
        }
    }

    public function test_a_player_who_stopped_is_invited_when_teammates_still_play(): void
    {
        [$me, $ravi, $sai, $rival] = [$this->named('Hari'), $this->named('Ravi'), $this->named('Sai'), $this->named('Rival')];
        $this->game(20, [$me, $ravi, $sai], [$rival]);
        $this->game(3, [$ravi, $sai], [$rival]);
        $this->game(1, [$ravi], [$rival]);
        $this->game(1, [$rival]); // no teammate in it

        $this->artisan('players:invite-back', ['--dry-run' => true])->assertSuccessful();
        self::assertSame(0, Notification::query()->where('source', ComebackNotifier::KIND)->count());

        $this->artisan('players:invite-back')->assertSuccessful();
        $this->artisan('players:invite-back');
        $rows = $this->alerts($me, ComebackNotifier::KIND);
        self::assertCount(1, $rows);
        self::assertSame('Your teammates played 2 matches this week', $rows[0]->title);
        self::assertSame('Ravi and Sai played. Join the next one!', $rows[0]->body);
        self::assertSame(1, Notification::query()->where('source', ComebackNotifier::KIND)->count(), 'players who played this week are not asked');
    }

    public function test_no_invite_without_teammates_playing_or_from_private_games_or_blocked_players(): void
    {
        [$me, $ravi, $other, $blocked, $pal] = [$this->named('Hari'), $this->named('Ravi'), $this->named('Other'), $this->named('Blocked'), $this->named('Pal')];
        $this->game(20, [$me, $ravi]);
        $this->game(2, [$other]);
        $this->game(2, [$ravi], [], ['is_private' => true]);
        $this->game(20, [$pal, $blocked]);
        $this->game(2, [$blocked]);
        DB::table('player_blocks')->insert(['blocker_id' => $pal->id, 'blocked_id' => $blocked->id, 'created_at' => now(), 'updated_at' => now()]);
        self::assertSame([], app(ComebackNotifier::class)->due());
    }

    public function test_someone_who_never_answers_is_left_alone_after_three(): void
    {
        [$me, $ravi] = [$this->named('Hari'), $this->named('Ravi')];
        $this->game(10, [$me, $ravi]);
        for ($week = 0; $week < 5; $week++) {
            $this->game(1, [$ravi]);
            $this->artisan('players:invite-back');
            Carbon::setTestNow(now()->addDays(7));
        }
        self::assertCount(3, $this->alerts($me, ComebackNotifier::KIND));
    }

    public function test_the_invite_can_be_switched_off(): void
    {
        [$me, $ravi] = [$this->named('Hari'), $this->named('Ravi')];
        $this->game(20, [$me, $ravi]);
        $this->game(1, [$ravi]);
        $this->rules(['match_alerts.comeback' => false]);
        self::assertSame([], app(ComebackNotifier::class)->due());
    }
}
