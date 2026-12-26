<?php

declare(strict_types=1);

namespace App\Services\Social;

use App\Jobs\SendMatchAlert;
use App\Models\LiveMatch;
use App\Models\MatchXpLedger;
use App\Models\Notification;
use App\Models\PlayerMatchStat;
use App\Models\User;
use App\Services\CareerBattingService;
use App\Services\LeaderboardService;
use App\Services\Rewards\RewardEngine;
use App\Services\Stats\CricketMilestones;
use App\Support\BusinessClock;
use App\Support\PlatformRules;
use App\Support\Rewards\RewardContext;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\Log;
use Throwable;

/**
 * Tells the players IN a match about it: it starts soon, it has started, they just made a
 * fifty or took three wickets, and how it ended — with their own figures, the XP it gave
 * them and their place on the boards when that is a top ten.
 *
 * Only registered players of that match hear about it; nobody gets a daily nudge. Each
 * alert is a bell-inbox row for one player, so it also reaches the phone through the same
 * push every notification uses. Every kind is sent once per match (per mark, for
 * milestones), however often the match is undone, reopened or re-settled.
 *
 * Never throws: an alert is never allowed to break the scoring it rides on.
 */
final class MatchNotifier
{
    /** notifications.source, ≤ 12 characters. */
    public const SOON = 'match_soon';

    public const START = 'match_start';

    public const MILESTONE = 'milestone';

    public const RESULT = 'match_result';

    public const XP = 'match_xp';

    public const TOP_SCORE = 'top_score';

    /** A scorer's mis-tap is undone well inside this; the milestone is re-checked after it. */
    public const MILESTONE_DELAY_SECONDS = 45;

    private const RUN_MARKS = [100 => 'A hundred!', 50 => 'Fifty!'];

    private const WICKET_MARKS = [5 => 'Five wickets!', 3 => 'Three wickets!'];

    public static function link(int $matchId): string
    {
        return 'haraan://match/'.$matchId;
    }

    private static function on(string $rule): bool
    {
        return PlatformRules::bool('match_alerts.enabled') && PlatformRules::bool('match_alerts.'.$rule);
    }

    // ── What the scoring paths call: cheap, queued ──────────────────────────────

    public static function matchStarted(LiveMatch $match): void
    {
        self::quietly($match, function () use ($match): void {
            if (self::on('start')) {
                SendMatchAlert::dispatch((int) $match->id, self::START);
            }
        });
    }

    /** After every ball: queue a look when someone at the crease or bowling is past a mark. */
    public static function ballScored(LiveMatch $match): void
    {
        self::quietly($match, function () use ($match): void {
            if (! self::on('milestones')) {
                return;
            }
            $firstRuns = CricketMilestones::isBox($match->sport_state, $match->competition) ? 25 : 50;
            foreach ((array) $match->batters as $b) {
                self::queueMark($match, (string) ($b['id'] ?? ''), 'r', self::markFor((int) ($b['runs'] ?? 0), [100, 50, $firstRuns]));
            }
            $bowler = (array) $match->bowler;
            self::queueMark($match, (string) ($bowler['id'] ?? ''), 'w', self::markFor((int) ($bowler['wickets'] ?? 0), [5, 3]));
        });
    }

    public static function markKey(int $matchId, string $playerId, string $what): string
    {
        return "match-alert:{$matchId}:{$playerId}:{$what}";
    }

    private static function queueMark(LiveMatch $match, string $playerId, string $what, ?int $mark): void
    {
        $registered = $playerId !== '' && $mark !== null && collect($match->home_squad)->merge($match->away_squad ?? [])
            ->contains(fn ($p): bool => is_array($p) && (string) ($p['id'] ?? '') === $playerId);
        // One look per mark; the look gives the key back when the ball was undone meanwhile.
        if ($registered && Cache::add(self::markKey((int) $match->id, $playerId, $what.$mark), 1, now()->addDay())) {
            SendMatchAlert::dispatch((int) $match->id, self::MILESTONE, $playerId, $what.$mark)
                ->delay(now()->addSeconds(self::MILESTONE_DELAY_SECONDS));
        }
    }

    /** @param list<int> $marks highest first */
    private static function markFor(int $value, array $marks): ?int
    {
        foreach ($marks as $mark) {
            if ($value >= $mark) {
                return $mark;
            }
        }

        return null;
    }

    private static function quietly(LiveMatch $match, callable $work): void
    {
        try {
            $work();
        } catch (Throwable $e) {
            Log::warning('match alert failed: '.$e->getMessage(), ['match_id' => $match->id]);
        }
    }

    // ── The alerts themselves ───────────────────────────────────────────────────

    /** Matches starting within the reminder window. @return int alerts sent */
    public function upcoming(): int
    {
        if (! self::on('soon')) {
            return 0;
        }
        $sent = 0;
        $matches = LiveMatch::query()
            ->whereRaw('lower(status) = ?', ['scheduled'])
            ->whereNull('completed_at')->whereNull('hidden_at')
            ->where('scheduled_at', '>', now())
            ->where('scheduled_at', '<=', now()->addMinutes(PlatformRules::int('match_alerts.soon_minutes')))
            ->get();

        foreach ($matches as $match) {
            $justMade = $match->created_at?->gt(now()->subMinutes(15)) ?? false;
            $body = $this->name($match).' starts at '.BusinessClock::local($match->scheduled_at)->format('g:i A').$this->place($match).'.';
            foreach ($this->players($match) as [$user]) {
                // The creator doesn't need reminding of what they set up minutes ago.
                if ($justMade && (int) $user->id === (int) $match->user_id) {
                    continue;
                }
                // The time is in the words, so a match moved to a new time reminds again.
                $sent += (int) $this->send($user, $match, self::SOON, 'Your match starts soon', $body, ['body' => $body]);
            }
        }

        return $sent;
    }

    public function started(LiveMatch $match): void
    {
        if (! self::on('start') || strtolower(trim((string) $match->status)) !== 'live') {
            return;
        }
        foreach ($this->players($match) as [$user]) {
            // Whoever is scoring started it.
            if ((int) $user->id !== (int) $match->user_id) {
                $this->send($user, $match, self::START, 'Your match has started', $this->name($match).' is live now. Follow the score.');
            }
        }
    }

    /** Re-read from the ball log, so a run that was undone is never congratulated. */
    public function milestone(LiveMatch $match, string $playerId, string $what): void
    {
        $user = User::query()->where('player_id', $playerId)->where('is_guest', false)->first();
        if ($user === null || ! self::on('milestones')) {
            return;
        }
        $mark = (int) substr($what, 1);
        $batting = $what[0] === 'r';
        $best = null;
        foreach (CareerBattingService::replayMatch($match) as $innings) {
            $row = $innings[$batting ? 'batting' : 'bowling'][$playerId] ?? null;
            if ($row !== null && ($best === null || $row[$batting ? 'runs' : 'wickets'] > $best[$batting ? 'runs' : 'wickets'])) {
                $best = $row;
            }
        }
        if ($best === null || $best[$batting ? 'runs' : 'wickets'] < $mark) {
            Cache::forget(self::markKey((int) $match->id, $playerId, $what));

            return;
        }

        $title = $batting ? (self::RUN_MARKS[$mark] ?? $mark.' up!') : (self::WICKET_MARKS[$mark] ?? $mark.' wickets!');
        $body = $batting
            ? "You have {$best['runs']} off {$best['balls']} balls in {$this->name($match)}. Well batted."
            : "You have {$best['wickets']} for {$best['runs']} in {$this->name($match)}. Well bowled.";
        $this->send($user, $match, self::MILESTONE, $title, $body, ['title' => $title]);
    }

    /**
     * The match is over. Sent on the first finish only; after a correction the words of the
     * alert already in the inbox follow the new result, without ringing again.
     */
    public function finished(LiveMatch $match, bool $first): void
    {
        if (! self::on('result') || ! $match->isFinished()) {
            return;
        }
        $xp = MatchXpLedger::query()->where('match_id', $match->id)->pluck('xp', 'player_id');
        $stats = PlayerMatchStat::query()->where('match_id', $match->id)->whereNotNull('player_id')->get()->keyBy('player_id');
        $boards = [];

        foreach ($this->players($match) as [$user, $side]) {
            $title = match (RewardContext::outcomeFor($match, $side)) {
                'won' => 'You won!',
                'tied' => 'Match tied',
                default => 'Match finished',
            };
            $parts = [$this->resultLine($match), $this->figures($match, $stats->get($user->player_id))];
            if ($xp->has($user->player_id)) {
                $parts[] = 'You earned '.(int) $xp[$user->player_id].' XP.';
                $parts[] = $this->standing($user, $boards);
            } elseif ($match->verification_status === 'pending' && $side !== '') {
                $parts[] = 'Your XP comes once both captains confirm the result.';
            }
            $body = implode(' ', array_filter($parts));

            $old = $this->existing($user, $match, self::RESULT)->first();
            if ($old !== null) {
                $old->forceFill(['title' => $title, 'body' => mb_substr($body, 0, 300)])->saveQuietly();
            } elseif ($first) {
                $this->send($user, $match, self::RESULT, $title, $body);
            }
        }
    }

    /** XP that had to wait for the captains (or for their time to run out) has arrived. */
    public function xpArrived(LiveMatch $match): void
    {
        if (! self::on('result')) {
            return;
        }
        $xp = MatchXpLedger::query()->where('match_id', $match->id)->pluck('xp', 'player_id');
        $boards = [];
        foreach ($this->players($match) as [$user]) {
            $points = (int) ($xp[$user->player_id] ?? 0);
            if ($points > 0) {
                $body = trim("From {$this->name($match)}. ".$this->standing($user, $boards));
                $this->send($user, $match, self::XP, "You earned {$points} XP", $body);
            }
        }
    }

    /**
     * "Highest score in YSR Kadapa this month: 92 by you!" Read from the XP ledger, the
     * matches the leaderboard itself counts, so a private or tapped-out game sets no record.
     */
    public function topScores(LiveMatch $match): void
    {
        if (! self::on('top_score') || ! $match->is_ranked) {
            return;
        }
        $month = now()->format('Y-m');
        $board = fn () => MatchXpLedger::query()->from('match_xp_ledger as l')->join('users as u', 'u.player_id', '=', 'l.player_id')
            ->where('u.is_guest', false)->where('l.is_ranked', true)->where('l.season_month', $month);

        $here = $board()->where('l.match_id', $match->id)->where('l.runs', '>=', PlatformRules::int('match_alerts.top_score_min'))
            ->whereNotNull('u.district')->where('u.district', '!=', '')
            ->orderByDesc('l.runs')->get(['l.player_id', 'l.runs', 'u.district']);

        foreach ($here->groupBy('district') as $district => $rows) {
            $best = (int) $rows->first()->runs;
            $before = (int) $board()->where('u.district', $district)->where('l.match_id', '!=', $match->id)->max('l.runs');
            // Beaten, not equalled; and two players level in one match share it with nobody.
            if ($best <= $before || $rows->where('runs', $best)->count() > 1) {
                continue;
            }
            $user = User::query()->where('player_id', $rows->first()->player_id)->first();
            if ($user !== null) {
                $this->send($user, $match, self::TOP_SCORE, "Highest score in {$district} this month: {$best} by you!",
                    "You made it in {$this->name($match)}. Nobody in {$district} has scored more this month.");
            }
        }
    }

    // ── Words ───────────────────────────────────────────────────────────────────

    private function name(LiveMatch $match): string
    {
        $home = trim((string) ($match->home_full ?: $match->home));
        $away = trim((string) ($match->away_full ?: $match->away));

        return $home !== '' && $away !== '' ? "{$home} vs {$away}" : 'Your match';
    }

    private function place(LiveMatch $match): string
    {
        $venue = trim((string) $match->venue);

        return $venue === '' || $venue === 'Custom Match' ? '' : ' at '.$venue;
    }

    /** "Seethapuram won by 21 runs." for cricket; the score for a sport that has no such line. */
    private function resultLine(LiveMatch $match): string
    {
        $status = trim((string) $match->status);
        if (! in_array(strtolower($status), ['completed', 'finished', ''], true)) {
            return $this->name($match).': '.$status.'.';
        }

        return strtolower((string) ($match->sport ?: 'cricket')) === 'cricket'
            ? $this->name($match).'.'
            : trim((string) ($match->home_full ?: $match->home)).' '.(int) $match->home_score.' - '
                .(int) $match->away_score.' '.trim((string) ($match->away_full ?: $match->away)).'.';
    }

    private function figures(LiveMatch $match, ?PlayerMatchStat $row): string
    {
        if ($row === null || strtolower((string) ($match->sport ?: 'cricket')) !== 'cricket') {
            return '';
        }
        $did = [];
        if ((int) $row->balls > 0) {
            $did[] = 'made '.(int) $row->runs.' off '.(int) $row->balls;
        }
        if ((int) $row->wickets > 0) {
            $did[] = 'took '.(int) $row->wickets.((int) $row->wickets === 1 ? ' wicket' : ' wickets');
        }

        return $did === [] ? '' : 'You '.implode(' and ', $did).'.';
    }

    /**
     * Their place this month on the widest board where they are in the top ten, read from
     * the same board the app shows.
     *
     * @param  array<string, array<string, int>>  $boards  boards already read for this match
     */
    private function standing(User $user, array &$boards): string
    {
        if (! self::on('top_ten')) {
            return '';
        }
        foreach (['india' => 'India', 'state' => (string) $user->state, 'district' => (string) $user->district] as $scope => $place) {
            if ($place === '') {
                continue;
            }
            $boards[$scope.':'.$place] ??= array_column(
                app(LeaderboardService::class)->monthly($scope, null, $scope === 'india' ? null : $place, 10), 'rank', 'player_id');
            $rank = $boards[$scope.':'.$place][$user->player_id] ?? null;
            if ($rank !== null) {
                return $rank === 1
                    ? "You are No. 1 in {$place} this month. You're the best!"
                    : "You are No. {$rank} in {$place} this month, in the top 10!";
            }
        }

        return '';
    }

    // ── Sending ─────────────────────────────────────────────────────────────────

    /** @return list<array{0: User, 1: string}> */
    private function players(LiveMatch $match): array
    {
        return array_values(array_filter(
            app(RewardEngine::class)->participants($match),
            static fn (array $row): bool => ! $row[0]->is_guest,
        ));
    }

    /** @param array<string, string> $same what makes it the same alert, beyond kind and match */
    private function existing(User $user, LiveMatch $match, string $kind, array $same = [])
    {
        return Notification::query()
            ->where('audience_type', 'user')->where('audience_value', (string) $user->id)
            ->where('source', $kind)->where('deep_link', self::link((int) $match->id))
            ->where($same);
    }

    /** @param array<string, string> $same */
    private function send(User $user, LiveMatch $match, string $kind, string $title, string $body, array $same = []): bool
    {
        try {
            $title = mb_substr($title, 0, 120);
            $body = mb_substr($body, 0, 300);
            if (isset($same['body'])) {
                $same['body'] = $body;
            }
            if ($this->existing($user, $match, $kind, $same)->exists()) {
                return false;
            }
            Notification::query()->create([
                'title' => $title,
                'body' => $body,
                'deep_link' => self::link((int) $match->id),
                'audience_type' => 'user',
                'audience_value' => (string) $user->id,
                'status' => 'sent',
                'source' => $kind,
            ]);

            return true;
        } catch (Throwable $e) {
            Log::warning('match alert failed: '.$e->getMessage(), ['kind' => $kind, 'match_id' => $match->id, 'user_id' => $user->id]);

            return false;
        }
    }
}
