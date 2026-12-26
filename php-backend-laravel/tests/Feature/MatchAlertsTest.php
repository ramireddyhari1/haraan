<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Jobs\SendMatchAlert;
use App\Jobs\SendNotificationPush;
use App\Models\LiveMatch;
use App\Models\Notification;
use App\Models\User;
use App\Services\MatchCompletion;
use App\Services\Social\MatchNotifier;
use App\Support\JwtService;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Carbon;
use Illuminate\Support\Facades\Bus;
use Tests\Feature\Rewards\RewardFixtures;
use Tests\TestCase;

/** The alerts a player gets about a match they are in. */
final class MatchAlertsTest extends TestCase
{
    use RefreshDatabase;
    use RewardFixtures;

    protected function tearDown(): void
    {
        Carbon::setTestNow();
        parent::tearDown();
    }

    /** @return list<Notification> */
    private function alerts(User $user, string $kind): array
    {
        return Notification::query()->where('audience_type', 'user')->where('audience_value', (string) $user->id)
            ->where('source', $kind)->orderBy('id')->get()->all();
    }

    private function squad(User ...$users): array
    {
        return array_map(static fn (User $u): array => ['id' => $u->player_id, 'name' => $u->name], $users);
    }

    /** @return array{0: LiveMatch, 1: callable, 2: User, 3: User, 4: User} match, act, scorer (in no squad), two batters, bowler */
    private function cricket(array $attributes = []): array
    {
        [$scorer, $a, $b, $c, $d] = [$this->player(), $this->player(), $this->player(), $this->player(), $this->player()];
        foreach ([$scorer, $a, $b, $c, $d] as $i => $u) {
            $u->forceFill(['name' => 'Player '.chr(65 + $i)])->save();
        }
        $m = LiveMatch::create(array_merge([
            'title' => 'A v B', 'home' => 'ANT', 'away' => 'BEE', 'home_full' => 'Ants', 'away_full' => 'Bees',
            'home_score' => 0, 'away_score' => 0, 'status' => 'Scheduled', 'sport' => 'cricket',
            'competition' => '20 Over Match', 'user_id' => $scorer->id, 'base_xp' => 25, 'match_type' => 'casual',
            'home_squad' => $this->squad($a, $b), 'away_squad' => $this->squad($c, $d),
        ], $attributes));
        $token = JwtService::issueForUser($scorer, (string) config('app.jwt_secret', env('JWT_SECRET', 'change_me')));
        $act = fn (array $body) => $this->withHeader('Authorization', 'Bearer '.$token)
            ->postJson("/api/matches/{$m->id}/score-action", $body)->assertSuccessful();

        return [$m, $act, $scorer, $a, $c, $b];
    }

    private function start(callable $act, User $a, User $b, User $bowler, int $innings = 1, int $team = 1): void
    {
        $act(['type' => 'start', 'innings' => $innings, 'batting_team' => $team, 'striker_id' => $a->player_id,
            'non_striker_id' => $b->player_id, 'bowler_id' => $bowler->player_id]);
    }

    public function test_a_match_with_a_start_time_reminds_its_players_once(): void
    {
        Carbon::setTestNow('2026-12-27 11:00:00'); // 4:30 PM in India
        [$m, , $scorer, $a, $c] = $this->cricket(['scheduled_at' => '2026-12-27 12:00:00', 'venue' => 'Village ground']);
        $outsider = $this->player();

        $this->artisan('matches:alert-upcoming')->assertSuccessful();
        self::assertSame([], $this->alerts($a, MatchNotifier::SOON), 'an hour ahead is too early');

        Carbon::setTestNow('2026-12-27 11:35:00');
        $this->artisan('matches:alert-upcoming');
        $this->artisan('matches:alert-upcoming');

        foreach ([$a, $c, $scorer] as $u) {
            self::assertCount(1, $this->alerts($u, MatchNotifier::SOON));
        }
        self::assertSame('Ants vs Bees starts at 5:30 PM at Village ground.', $this->alerts($a, MatchNotifier::SOON)[0]->body);
        self::assertSame('haraan://match/'.$m->id, $this->alerts($a, MatchNotifier::SOON)[0]->deep_link);
        self::assertSame([], $this->alerts($outsider, MatchNotifier::SOON));

        // Moved to a new time: worth saying again.
        $m->update(['scheduled_at' => '2026-12-27 12:03:00']);
        $this->artisan('matches:alert-upcoming');
        self::assertCount(2, $this->alerts($a, MatchNotifier::SOON));
    }

    public function test_a_match_under_way_or_cancelled_is_not_announced_as_starting(): void
    {
        [$live, , , $a] = $this->cricket(['scheduled_at' => now()->addMinutes(10), 'status' => 'Live']);
        [, , , $b] = $this->cricket(['scheduled_at' => now()->addMinutes(10), 'status' => 'Abandoned']);
        $this->artisan('matches:alert-upcoming');
        self::assertSame([], $this->alerts($a, MatchNotifier::SOON));
        self::assertSame([], $this->alerts($b, MatchNotifier::SOON));
    }

    public function test_a_start_time_from_the_phone_is_kept_as_the_same_instant(): void
    {
        Carbon::setTestNow('2026-12-27 06:00:00');
        $user = $this->player();
        $id = $this->asMember($user)->postJson('/api/matches', [
            'matchType' => 'casual', 'playersPerSide' => 11, 'overs' => 20, 'teamA' => 'Ants XI', 'teamB' => 'Bees XI',
            'venue' => 'Village ground', 'locality' => 'Kadapa', 'latitude' => 14.42, 'longitude' => 78.22,
            'scheduledAt' => '2026-12-27T17:30:00+05:30',
        ])->assertSuccessful()->json('data.id');

        $m = LiveMatch::query()->findOrFail($id);
        self::assertSame('2026-12-27 12:00:00', $m->scheduled_at->utc()->toDateTimeString());
        self::assertStringContainsString('5:30 PM', (string) $m->time);
        self::assertStringContainsString('5:30 PM', (string) $this->getJson("/api/live-matches/{$id}")->json('startLabel'));
    }

    public function test_the_start_tells_the_players_but_not_the_scorer_and_only_once(): void
    {
        [, $act, $scorer, $a, $c, $b] = $this->cricket();
        $this->start($act, $a, $b, $c);
        $act(['type' => 'undo']);
        $this->start($act, $a, $b, $c);

        self::assertCount(1, $this->alerts($a, MatchNotifier::START));
        self::assertCount(1, $this->alerts($c, MatchNotifier::START));
        self::assertSame([], $this->alerts($scorer, MatchNotifier::START));
    }

    public function test_other_sports_announce_their_start_too(): void
    {
        [$m, , , $a] = $this->cricket(['sport' => 'football', 'competition' => 'Football']);
        app(\App\Services\MatchEventRecorder::class)->record($m, ['kind' => 'goal', 'side' => 'home']);
        self::assertCount(1, $this->alerts($a, MatchNotifier::START));
    }

    public function test_a_fifty_is_congratulated_once(): void
    {
        [, $act, , $a, $c, $b] = $this->cricket();
        $this->start($act, $a, $b, $c);
        for ($i = 0; $i < 8; $i++) {
            $this->overIfNeeded($act, $i, $c, $a, $b);
            $act(['type' => 'runs', 'value' => 6]);
        }
        self::assertSame([], $this->alerts($a, MatchNotifier::MILESTONE), '48 is not fifty');
        $act(['type' => 'runs', 'value' => 6]);
        $act(['type' => 'runs', 'value' => 6]);

        $rows = array_merge($this->alerts($a, MatchNotifier::MILESTONE), $this->alerts($b, MatchNotifier::MILESTONE));
        self::assertCount(1, $rows);
        self::assertSame('Fifty!', $rows[0]->title);
        self::assertSame('You have 54 off 9 balls in Ants vs Bees. Well batted.', $rows[0]->body);
    }

    /** Strike changes at the end of an over; hand it back so one batter faces everything. */
    private function overIfNeeded(callable $act, int $ball, User $bowler, User $a, User $b): void
    {
        if ($ball > 0 && $ball % 6 === 0) {
            $act(['type' => 'change_bowler', 'bowler_id' => $bowler->player_id]);
            $act(['type' => 'swap_strike']);
        }
    }

    public function test_an_undone_milestone_is_never_sent_and_can_be_earned_again(): void
    {
        [$m, $act, , $a, $c, $b] = $this->cricket(['competition' => '6 Over Match']);
        $this->start($act, $a, $b, $c);
        for ($i = 0; $i < 4; $i++) {
            $act(['type' => 'runs', 'value' => 6]);
        }
        Bus::fake([SendMatchAlert::class]);
        $act(['type' => 'runs', 'value' => 6]);
        Bus::assertDispatchedTimes(SendMatchAlert::class, 1);
        $job = Bus::dispatched(SendMatchAlert::class)->first();
        self::assertNotNull($job->delay);

        $act(['type' => 'undo']);
        $job->handle(app(MatchNotifier::class));
        self::assertSame([], $this->alerts($a, MatchNotifier::MILESTONE));

        $act(['type' => 'runs', 'value' => 4]);
        Bus::assertDispatchedTimes(SendMatchAlert::class, 2);
        $job->handle(app(MatchNotifier::class));
        self::assertSame('25 up!', $this->alerts($a, MatchNotifier::MILESTONE)[0]->title);
    }

    public function test_three_wickets_are_congratulated(): void
    {
        [$m, $act, , $a, $c, $b] = $this->cricket();
        $home = $m->home_squad;
        for ($i = 0; $i < 6; $i++) {
            $home[] = ['id' => null, 'name' => 'Guest '.$i];
        }
        $m->update(['home_squad' => $home]);
        $this->start($act, $a, $b, $c);
        for ($i = 0; $i < 3; $i++) {
            $act(['type' => 'wicket', 'wicket_type' => 'bowled', 'new_batsman_id' => 'Guest '.$i]);
        }
        self::assertSame('Three wickets!', $this->alerts($c, MatchNotifier::MILESTONE)[0]->title);
        self::assertStringStartsWith('You have 3 for 0', $this->alerts($c, MatchNotifier::MILESTONE)[0]->body);
    }

    public function test_the_result_carries_the_figures_the_xp_and_a_top_ten_place(): void
    {
        [$m, $act, , $a, $c, $b] = $this->cricket(['competition' => '1 Over Match', 'sport_state' => ['format' => ['overs' => 1]]]);
        $this->start($act, $a, $b, $c);
        for ($i = 0; $i < 6; $i++) {
            $act(['type' => 'runs', 'value' => 2]);
        }
        $d = User::query()->where('player_id', $m->fresh()->away_squad[1]['id'])->sole();
        // Already on this month's board from an earlier ranked match.
        \Illuminate\Support\Facades\DB::table('match_xp_ledger')->insert([
            'player_id' => $a->player_id, 'match_id' => 9999, 'sport' => 'cricket', 'xp' => 40, 'base_xp' => 25, 'trust_level' => 'medium',
            'trust_multiplier' => 1, 'diversity_multiplier' => 1, 'is_ranked' => true, 'season_month' => now()->format('Y-m'),
            'awarded_at' => now(), 'created_at' => now(), 'updated_at' => now(),
        ]);
        $this->start($act, $c, $d, $a, 2, 2);
        for ($i = 0; $i < 6; $i++) {
            $act(['type' => 'runs', 'value' => 0]);
        }
        $m->refresh();
        self::assertTrue($m->isFinished());
        app(MatchCompletion::class)->followThrough((int) $m->id, true);
        app(MatchCompletion::class)->followThrough((int) $m->id, true);

        $won = $this->alerts($a, MatchNotifier::RESULT);
        self::assertCount(1, $won);
        self::assertSame('You won!', $won[0]->title);
        self::assertStringContainsString('Ants won by 12 runs', $won[0]->body);
        self::assertStringContainsString('You made 12 off 6.', $won[0]->body);
        self::assertMatchesRegularExpression('/You earned \d+ XP\./', $won[0]->body);
        self::assertStringContainsString("You are No. 1 in India this month. You're the best!", $won[0]->body);

        $lost = $this->alerts($c, MatchNotifier::RESULT)[0];
        self::assertSame('Match finished', $lost->title);
        self::assertStringNotContainsString('No.', $lost->body, 'no place claimed for a player who is not on a board');
        self::assertSame([], $this->alerts($a, MatchNotifier::XP), 'the XP is already in the result');
    }

    public function test_xp_that_waits_for_the_captains_is_told_when_it_comes(): void
    {
        [$a, $b] = [$this->player(), $this->player()];
        $match = $this->finishedMatch([$a], [$b]);

        self::assertStringContainsString('once both captains confirm', $this->alerts($a, MatchNotifier::RESULT)[0]->body);
        self::assertStringContainsString('Reds 2 - 1 Blues', $this->alerts($a, MatchNotifier::RESULT)[0]->body);
        self::assertSame([], $this->alerts($a, MatchNotifier::XP));

        $this->settle($match, 'medium');
        $this->settle($match, 'high');
        self::assertCount(1, $this->alerts($a, MatchNotifier::XP));
        self::assertStringStartsWith('You earned ', $this->alerts($a, MatchNotifier::XP)[0]->title);
    }

    public function test_a_corrected_result_rewords_the_alert_without_ringing_again(): void
    {
        [$a, $b] = [$this->player(), $this->player()];
        $match = $this->finishedMatch([$a], [$b]);
        Bus::fake([SendNotificationPush::class]);

        $match->update(['home_score' => 0]);
        app(MatchCompletion::class)->followThrough((int) $match->id, false);

        self::assertCount(1, $this->alerts($a, MatchNotifier::RESULT));
        self::assertStringContainsString('Reds 0 - 1 Blues', $this->alerts($a, MatchNotifier::RESULT)[0]->body);
        Bus::assertNotDispatched(SendNotificationPush::class);
    }

    public function test_a_private_match_tells_its_players_and_promises_no_xp(): void
    {
        [$a, $b] = [$this->player(), $this->player()];
        $this->finishedMatch([$a], [$b], ['is_private' => true]);
        self::assertStringNotContainsString('XP', $this->alerts($a, MatchNotifier::RESULT)[0]->body);
    }

    public function test_each_switch_in_control_turns_its_alert_off(): void
    {
        $this->rules(['match_alerts.start' => false, 'match_alerts.soon' => false, 'match_alerts.result' => false]);
        [, $act, , $a, $c, $b] = $this->cricket(['scheduled_at' => now()->addMinutes(10)]);
        $this->artisan('matches:alert-upcoming');
        $this->start($act, $a, $b, $c);
        [$x, $y] = [$this->player(), $this->player()];
        $this->finishedMatch([$x], [$y]);

        self::assertSame(0, Notification::query()->whereIn('source', [MatchNotifier::SOON, MatchNotifier::START, MatchNotifier::RESULT])->count());
    }

    public function test_the_bell_lists_a_match_alert(): void
    {
        [, $act, , $a, $c, $b] = $this->cricket();
        $this->start($act, $a, $b, $c);
        $rows = $this->asMember($a)->getJson('/api/notifications')->assertOk()->json('notifications');
        self::assertSame('match_start', $rows[0]['source']);
        self::assertFalse($rows[0]['read']);
    }
}
