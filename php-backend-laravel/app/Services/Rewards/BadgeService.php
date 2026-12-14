<?php

declare(strict_types=1);

namespace App\Services\Rewards;

use App\Models\BadgeDefinition;
use App\Models\PlayerBadge;
use App\Models\PlayerSportCareer;
use App\Models\PlayerStreak;
use App\Models\User;
use App\Support\Rewards\BadgeMetrics;
use App\Support\SportRules;
use Illuminate\Database\UniqueConstraintViolationException;
use Illuminate\Support\Collection;
use Illuminate\Support\Facades\DB;

/**
 * Persistent badges. A badge unlocks once — the row in player_badges records when and in
 * which match — and is never re-locked. Definitions (name, icon, tier, metric, threshold) are
 * edited in /control → Rewards → Badges; every metric is computed from real data.
 */
final class BadgeService
{
    /** @return Collection<int, BadgeDefinition> */
    public function definitions(): Collection
    {
        return BadgeDefinition::query()->where('is_active', true)->orderBy('sort')->orderBy('id')->get();
    }

    /**
     * The player's value for every metric.
     *
     * @return array<string, int|null>
     */
    public function metrics(User $user): array
    {
        $pid = (string) $user->player_id;
        $ledger = $pid === '' ? collect() : DB::table('match_xp_ledger')
            ->where('player_id', $pid)->orderBy('awarded_at')->orderBy('id')->get(['won', 'mom']);

        $bestWinStreak = 0;
        $run = 0;
        foreach ($ledger as $r) {
            $run = (bool) $r->won ? $run + 1 : 0;
            $bestWinStreak = max($bestWinStreak, $run);
        }

        $highScore = $pid === '' ? 0 : (int) (DB::table('player_career_batting')->where('player_id', $pid)->value('high_score') ?? 0);
        $streakBest = (int) (PlayerStreak::query()->where('user_id', $user->id)->where('kind', PlayerStreak::PLAY_WEEK)->value('best') ?? 0);

        // Career in each sport the player has finished a match in, keyed the way badge
        // metrics name them (sport_matches, sport_wins, runs, goals, points_won…).
        $sports = [];
        if ($pid !== '') {
            foreach (PlayerSportCareer::query()->where('player_id', $pid)->get() as $c) {
                $sports[(string) $c->sport] = ['sport_matches' => (int) $c->matches, 'sport_wins' => (int) $c->wins]
                    + array_filter((array) $c->totals, static fn ($v): bool => is_int($v));
            }
        }

        return [
            'sports' => $sports,
            'matches_played' => $ledger->count(),
            'wins' => $ledger->filter(fn ($r) => (bool) $r->won)->count(),
            'player_of_match' => $ledger->filter(fn ($r) => (bool) $r->mom)->count(),
            'best_win_streak' => $bestWinStreak,
            'high_score' => $highScore,
            'career_wickets' => (int) ($user->career_wickets ?? 0),
            'district_rank' => $user->rank_district !== null ? (int) $user->rank_district : null,
            'play_streak_weeks' => $streakBest,
        ];
    }

    /** The player's value for one badge: global metrics directly, career metrics in its sport. */
    public function valueFor(BadgeDefinition $def, array $metrics): ?int
    {
        if (! BadgeMetrics::isSportMetric($def->metric)) {
            $v = $metrics[$def->metric] ?? null;

            return $v === null ? null : (int) $v;
        }
        $sport = BadgeMetrics::sportFor($def->metric, $def->sport);
        if ($sport === null) {
            // sport_matches / sport_wins with no sport: the best of any sport.
            return (int) collect($metrics['sports'] ?? [])->max(fn (array $s) => $s[$def->metric] ?? 0);
        }

        return (int) ($metrics['sports'][$sport][$def->metric] ?? 0);
    }

    /**
     * The sports whose badges this player should see: every sport they have a finished match
     * in, plus the main sport they chose — so a new cricketer sees cricket's road, not eight.
     *
     * @return list<string>
     */
    public function sportsFor(User $user, array $metrics): array
    {
        $sports = array_keys($metrics['sports'] ?? []);
        if (filled($user->primary_sport)) {
            $sports[] = SportRules::normalise((string) $user->primary_sport);
        }
        if ($sports === []) {
            $sports[] = 'cricket';
        }

        return array_values(array_unique($sports));
    }

    /** @return Collection<int, BadgeDefinition> */
    public function relevantDefinitions(User $user, array $metrics): Collection
    {
        $sports = $this->sportsFor($user, $metrics);

        return $this->definitions()->filter(static function (BadgeDefinition $d) use ($sports): bool {
            $sport = BadgeMetrics::sportFor($d->metric, $d->sport);

            return $sport === null || in_array($sport, $sports, true);
        })->values();
    }

    /**
     * Record every badge the player has now reached but doesn't hold yet.
     *
     * @param  bool  $celebrate  false records them as already celebrated (a baseline or a
     *                           profile read), so the app never announces them
     * @return list<PlayerBadge> the badges unlocked by this call
     */
    public function sync(User $user, ?int $matchId, bool $celebrate): array
    {
        $metrics = $this->metrics($user);
        $held = PlayerBadge::query()->where('user_id', $user->id)->pluck('badge_key')->all();
        $new = [];

        foreach ($this->definitions() as $def) {
            if (in_array($def->key, $held, true) || ! BadgeMetrics::exists($def->metric)) {
                continue;
            }
            if (! BadgeMetrics::reached($def->metric, $this->valueFor($def, $metrics), (int) $def->threshold)) {
                continue;
            }

            try {
                $new[] = PlayerBadge::query()->create([
                    'user_id' => $user->id,
                    'badge_key' => $def->key,
                    'match_id' => $matchId,
                    'unlocked_at' => now(),
                    'celebrated_at' => $celebrate ? null : now(),
                ]);
            } catch (UniqueConstraintViolationException) {
                // Unlocked concurrently by another run — that run owns the celebration.
            }
        }

        return $new;
    }

    /**
     * The profile's achievements list — same shape and keys the app always read
     * (key, icon, label, tier, unlocked, progress), now backed by persisted unlocks.
     *
     * @return list<array<string, mixed>>
     */
    public function forProfile(User $user): array
    {
        // Anything reached but not yet recorded is recorded quietly (no celebration on a read).
        $this->sync($user, null, false);

        $metrics = $this->metrics($user);
        $held = PlayerBadge::query()->where('user_id', $user->id)->pluck('unlocked_at', 'badge_key');

        // The original badges only. The per-sport ladders live on the Badges tab (ladders());
        // listing them here would turn the Stats tab's grid in older apps into dozens of tiles.
        return $this->relevantDefinitions($user, $metrics)
            ->reject(fn (BadgeDefinition $d): bool => BadgeMetrics::isSportMetric($d->metric))
            ->map(function (BadgeDefinition $def) use ($metrics, $held): array {
            $unlocked = $held->has($def->key);
            $value = $this->valueFor($def, $metrics);
            $progress = null;
            if (! $unlocked && $def->show_progress && $def->metric !== 'district_rank') {
                $progress = min((int) $value, (int) $def->threshold).'/'.(int) $def->threshold;
            }

            return [
                'key' => $def->key,
                'icon' => $def->icon,
                'label' => $def->name,
                'tier' => $def->tier,
                'unlocked' => $unlocked,
                'progress' => $progress,
                'unlocked_at' => $unlocked ? optional($held->get($def->key))->toIso8601String() : null,
            ];
        })->values()->all();
    }

    /**
     * The locked badge the player is closest to, with their real value against its threshold —
     * "what am I about to unlock?". Rank badges are left out (lower is better, no bar fits).
     *
     * @return array{key: string, name: string, icon: string, tier: string, value: int, threshold: int}|null
     */
    public function nextFor(User $user): ?array
    {
        $metrics = $this->metrics($user);
        $held = PlayerBadge::query()->where('user_id', $user->id)->pluck('badge_key')->all();
        $best = null;
        $bestRatio = -1.0;

        foreach ($this->relevantDefinitions($user, $metrics) as $def) {
            if (in_array($def->key, $held, true) || $def->metric === 'district_rank' || ! BadgeMetrics::exists($def->metric)) {
                continue;
            }
            $value = (int) $this->valueFor($def, $metrics);
            $threshold = max(1, (int) $def->threshold);
            $ratio = $value / $threshold;
            if ($ratio < 1 && $ratio > $bestRatio) {
                $bestRatio = $ratio;
                $best = ['key' => $def->key, 'name' => $def->name, 'icon' => $def->icon, 'tier' => $def->tier, 'metric' => $def->metric, 'value' => $value, 'threshold' => $threshold];
            }
        }

        return $best;
    }

    /**
     * The Badges tab: one ladder per (sport, metric), rungs in threshold order, each with the
     * player's real value and the next rung. Sports run main sport first; within a sport,
     * ladders keep the /control sort order.
     *
     * @return array{unlocked: int, total: int, ladders: list<array<string, mixed>>}
     */
    public function ladders(User $user): array
    {
        $this->sync($user, null, false);
        $metrics = $this->metrics($user);
        $held = PlayerBadge::query()->where('user_id', $user->id)->pluck('unlocked_at', 'badge_key');
        $sports = $this->sportsFor($user, $metrics);
        $main = filled($user->primary_sport) ? SportRules::normalise((string) $user->primary_sport) : null;

        $groups = $this->relevantDefinitions($user, $metrics)
            // One ladder per sport and TITLE, so the original "50 Wickets" (career_wickets) sits on
            // the same Wickets ladder as the scorebook rungs around it.
            ->groupBy(fn (BadgeDefinition $d): string => (BadgeMetrics::sportFor($d->metric, $d->sport) ?? '').'|'.(BadgeMetrics::LADDER_TITLES[$d->metric] ?? $d->metric));

        $ladders = [];
        foreach ($groups as $key => $defs) {
            [$sport] = explode('|', (string) $key, 2);
            $metric = (string) $defs->sortBy('threshold')->first()->metric;
            $rank = $metric === 'district_rank';
            $defs = $defs->sortBy(fn (BadgeDefinition $d) => $rank ? -$d->threshold : $d->threshold)->values();
            $value = $this->valueFor($defs->first(), $metrics);
            $rungs = $defs->map(fn (BadgeDefinition $d): array => [
                'key' => $d->key,
                'label' => $d->name,
                'description' => $d->description ?: null,
                'icon' => $d->icon,
                'tier' => $d->tier,
                'threshold' => (int) $d->threshold,
                'unlocked' => $held->has($d->key),
                'unlocked_at' => $held->has($d->key) ? optional($held->get($d->key))->toIso8601String() : null,
            ])->all();
            $next = collect($rungs)->first(fn (array $r): bool => ! $r['unlocked']);
            $ladders[] = [
                'sport' => $sport === '' ? null : $sport,
                'metric' => $metric,
                'title' => BadgeMetrics::LADDER_TITLES[$metric] ?? $metric,
                // A rank has no bar (lower is better); everything else shows value / next rung.
                'value' => $rank ? null : (int) $value,
                'next_threshold' => $rank || $next === null ? null : $next['threshold'],
                'unlocked' => collect($rungs)->where('unlocked', true)->count(),
                'rungs' => $rungs,
                '_order' => [
                    $sport === '' ? 0 : ($sport === $main ? 1 : 2 + (int) array_search($sport, $sports, true)),
                    (int) $defs->min('sort'),
                ],
            ];
        }

        usort($ladders, fn (array $a, array $b): int => $a['_order'] <=> $b['_order']);
        $ladders = array_map(static function (array $l): array {
            unset($l['_order']);

            return $l;
        }, $ladders);

        return [
            'unlocked' => (int) array_sum(array_column($ladders, 'unlocked')),
            'total' => (int) array_sum(array_map(static fn (array $l): int => count($l['rungs']), $ladders)),
            'ladders' => $ladders,
        ];
    }

    /**
     * The next few locked badges the player is closest to, nearest first — the profile's
     * "career path". A new player gets their first rungs ("First Match") rather than nothing.
     *
     * @return list<array{key: string, label: string, icon: string, tier: string, sport: string|null, metric: string, value: int, threshold: int}>
     */
    public function upcoming(User $user, int $limit = 3): array
    {
        $metrics = $this->metrics($user);
        $held = PlayerBadge::query()->where('user_id', $user->id)->pluck('badge_key')->all();
        $out = [];
        $seenLadders = [];

        $candidates = $this->relevantDefinitions($user, $metrics)
            ->reject(fn (BadgeDefinition $d): bool => in_array($d->key, $held, true) || $d->metric === 'district_rank')
            ->sortBy('threshold');

        foreach ($candidates as $def) {
            $sport = BadgeMetrics::sportFor($def->metric, $def->sport);
            $ladder = ($sport ?? '').'|'.$def->metric;
            if (isset($seenLadders[$ladder])) {
                continue; // only the next rung of each ladder
            }
            $seenLadders[$ladder] = true;
            $value = (int) $this->valueFor($def, $metrics);
            $threshold = max(1, (int) $def->threshold);
            if ($value >= $threshold) {
                continue;
            }
            $out[] = [
                'key' => $def->key, 'label' => $def->name, 'icon' => $def->icon, 'tier' => $def->tier,
                'sport' => $sport, 'metric' => $def->metric, 'value' => $value, 'threshold' => $threshold,
                '_ratio' => $value / $threshold,
            ];
        }

        usort($out, fn (array $a, array $b): int => [$b['_ratio'], $a['threshold']] <=> [$a['_ratio'], $b['threshold']]);

        return array_map(static function (array $r): array {
            unset($r['_ratio']);

            return $r;
        }, array_slice($out, 0, $limit));
    }

    /** How many badges a profile can pin to its showcase. */
    public const SHOWCASE_SIZE = 3;

    /**
     * The badges at the top of a profile — the ones a player shows off. Their own pins when
     * they chose some (still held, still active), else their rarest: highest tier first, the
     * most recent first within a tier. Feat badges carry how many times the feat was done.
     *
     * @return list<array{key: string, label: string, description: string|null, icon: string, tier: string, sport: string|null, count: int, pinned: bool, unlocked_at: string|null}>
     */
    public function showcase(User $user): array
    {
        $this->sync($user, null, false); // anything reached but not yet recorded, quietly
        $held = PlayerBadge::query()->where('user_id', $user->id)->pluck('unlocked_at', 'badge_key');
        if ($held->isEmpty()) {
            return [];
        }
        $defs = $this->definitions()->whereIn('key', $held->keys()->all())->keyBy('key');
        if ($defs->isEmpty()) {
            return [];
        }

        $pins = array_values(array_filter(
            (array) ($user->badge_showcase ?? []),
            static fn ($k): bool => is_string($k) && $defs->has($k),
        ));
        $pinned = $pins !== [];
        if (! $pinned) {
            $rank = BadgeMetrics::TIER_RANK;
            $pins = $defs->sort(function (BadgeDefinition $a, BadgeDefinition $b) use ($rank, $held): int {
                return [($rank[$b->tier] ?? 0), optional($held->get($b->key))->getTimestamp() ?? 0]
                    <=> [($rank[$a->tier] ?? 0), optional($held->get($a->key))->getTimestamp() ?? 0];
            })
                // One badge per ladder: "Half-Century ×10" says it all, without "×3" beside it.
                ->unique(fn (BadgeDefinition $d): string => ($d->sport ?? '').'|'.$d->metric)
                ->keys()->all();
        }

        $metrics = $this->metrics($user);

        return array_map(function (string $key) use ($defs, $held, $metrics, $pinned): array {
            /** @var BadgeDefinition $d */
            $d = $defs->get($key);
            $counted = BadgeMetrics::isFeat($d->metric) || $d->metric === 'player_of_match';

            return [
                'key' => $d->key,
                'label' => $d->name,
                'description' => $d->description ?: null,
                'icon' => $d->icon,
                'tier' => $d->tier,
                'sport' => BadgeMetrics::sportFor($d->metric, $d->sport),
                'count' => $counted ? (int) $this->valueFor($d, $metrics) : 0,
                'pinned' => $pinned,
                'unlocked_at' => optional($held->get($d->key))->toIso8601String(),
            ];
        }, array_slice($pins, 0, self::SHOWCASE_SIZE));
    }

    /**
     * Pin up to {@see SHOWCASE_SIZE} held badges, in order. An empty list unpins them all, so
     * the showcase goes back to the player's rarest badges.
     *
     * @param  list<string>  $keys
     *
     * @throws \InvalidArgumentException when a key is not a badge the player holds
     */
    public function setShowcase(User $user, array $keys): array
    {
        $keys = array_values(array_unique(array_map('strval', $keys)));
        if (count($keys) > self::SHOWCASE_SIZE) {
            throw new \InvalidArgumentException('Pin up to '.self::SHOWCASE_SIZE.' badges.');
        }
        $held = PlayerBadge::query()->where('user_id', $user->id)->whereIn('badge_key', $keys)->pluck('badge_key')->all();
        $active = $this->definitions()->whereIn('key', $keys)->pluck('key')->all();
        foreach ($keys as $k) {
            if (! in_array($k, $held, true) || ! in_array($k, $active, true)) {
                throw new \InvalidArgumentException('You can only pin badges you have earned.');
            }
        }

        $user->forceFill(['badge_showcase' => $keys === [] ? null : $keys])->saveQuietly();

        return $this->showcase($user);
    }

    /**
     * Form badges: live status, not trophies. They are held only while the run lasts, so they
     * are computed on read and never stored in player_badges.
     *  - On Fire / Unstoppable: the player's current run of wins (3+ / 5+), newest match back.
     *  - Player of the Week: the most XP in the player's district since Monday.
     *
     * @return list<array{key: string, label: string, icon: string, tier: string, detail: string}>
     */
    public function form(User $user): array
    {
        $pid = (string) $user->player_id;
        if ($pid === '') {
            return [];
        }
        $out = [];

        $recent = DB::table('match_xp_ledger')->where('player_id', $pid)
            ->orderByDesc('awarded_at')->orderByDesc('id')->limit(50)->pluck('won');
        $run = 0;
        foreach ($recent as $won) {
            if (! (bool) $won) {
                break;
            }
            $run++;
        }
        if ($run >= 5) {
            $out[] = ['key' => 'form_unstoppable', 'label' => 'Unstoppable', 'icon' => 'feat_bolt', 'tier' => 'platinum', 'detail' => $run.' wins in a row'];
        } elseif ($run >= 3) {
            $out[] = ['key' => 'form_on_fire', 'label' => 'On Fire', 'icon' => 'feat_flame', 'tier' => 'gold', 'detail' => $run.' wins in a row'];
        }

        if (filled($user->district)) {
            $top = DB::table('match_xp_ledger')
                ->join('users', 'users.player_id', '=', 'match_xp_ledger.player_id')
                ->where('users.district', $user->district)
                ->where('match_xp_ledger.awarded_at', '>=', now()->startOfWeek())
                ->groupBy('match_xp_ledger.player_id')
                ->selectRaw('match_xp_ledger.player_id as pid, SUM(match_xp_ledger.xp) as xp')
                ->orderByDesc('xp')->orderBy('pid')
                ->first();
            if ($top !== null && (string) $top->pid === $pid && (int) $top->xp > 0) {
                $out[] = ['key' => 'form_player_of_week', 'label' => 'Player of the Week', 'icon' => 'feat_crown', 'tier' => 'legend',
                    'detail' => 'Most XP in '.$user->district.' this week'];
            }
        }

        return $out;
    }

    /** Badges unlocked in this match that the player hasn't seen celebrated yet, plus seen ones. */
    public function forMatch(User $user, int $matchId): Collection
    {
        return PlayerBadge::query()->with('definition')
            ->where('user_id', $user->id)->where('match_id', $matchId)
            ->orderBy('id')->get();
    }
}
