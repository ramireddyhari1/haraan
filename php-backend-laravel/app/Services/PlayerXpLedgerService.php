<?php

declare(strict_types=1);

namespace App\Services;

use App\Models\LiveMatch;
use App\Models\MatchXpLedger;
use App\Models\User;
use App\Support\ActionboardXp;
use App\Services\ReputationService;
use App\Services\Stats\MatchPlayerStatsCalculator;
use App\Support\Rewards\RewardContext;
use Illuminate\Support\Carbon;
use Illuminate\Support\Facades\DB;

/**
 * Awards XP for a settled match.
 *
 *   XP = (base_xp + win/MOM bonus) × trust × diversity      play XP
 *      + runs × xp.bat_per_run × trust × diversity            batting XP
 *      + wickets × xp.bowl_per_wicket × trust × diversity     bowling XP
 *      + (won ? xp.win_xp : 0) × trust × diversity            win XP (any trust)
 *
 *   • bonuses count only at trust >= medium
 *   • diversity multiplier decays the n-th match vs the SAME opponents this month
 *   • ranked match XP → users.ranked_xp; otherwise → users.casual_xp
 *
 * Idempotent: re-settling a match replaces its ledger rows and re-aggregates
 * the affected players' totals, so it can be called safely more than once.
 */
final class PlayerXpLedgerService
{
    public static function award(LiveMatch $match): void
    {
        // Private matches never earn XP — they are pure scoreboards. Hard backstop:
        // with no ledger rows written, they are automatically absent from every
        // leaderboard and XP total.
        if ($match->is_private) {
            return;
        }

        // XP removed by Haraan (/control → Matches → Remove XP) stays removed, whatever
        // re-settles the match later (venue verify, expiry, a rules re-rank).
        if ($match->verification_status === 'voided') {
            return;
        }

        // Only registered players (id present) earn XP. Guests are ignored.
        $homeIds = self::registeredIds($match->home_squad ?? []);
        // A player listed on both sides (a gully "common player") is credited once, for the
        // home side, the same side RewardEngine::participants() gives them. Crediting both
        // sides wrote a second (player, match) row and broke the unique index (matches 135,
        // 139 on 2026-12-17).
        $awayIds = array_values(array_diff(self::registeredIds($match->away_squad ?? []), $homeIds));

        // One unit: a failure part-way must not leave half the match credited.
        DB::transaction(fn () => self::writeLedger($match, $homeIds, $awayIds));
    }

    /**
     * @param  list<string>  $homeIds
     * @param  list<string>  $awayIds
     */
    private static function writeLedger(LiveMatch $match, array $homeIds, array $awayIds): void
    {
        // Players whose totals we must recompute (include any previously credited).
        $previously = MatchXpLedger::where('match_id', $match->id)->pluck('player_id')->all();
        // A re-award (late confirmation, re-ranking) keeps the match in the month it was first
        // credited, so a November game raised in December doesn't jump boards.
        $firstAwardedAt = MatchXpLedger::where('match_id', $match->id)->min('awarded_at');

        // Idempotency: wipe prior rows for this match before recomputing.
        MatchXpLedger::where('match_id', $match->id)->delete();

        $trust      = $match->trust_level ?? 'low';
        $trustMult  = ActionboardXp::trustMultiplier($trust);
        $bonusOK    = ActionboardXp::trustRank($trust) >= ActionboardXp::trustRank(ActionboardXp::RANKED_MIN_TRUST);
        $isRanked   = (bool) $match->is_ranked;
        $awardedAt  = $firstAwardedAt !== null ? Carbon::parse($firstAwardedAt) : Carbon::now();
        $month      = $awardedAt->format('Y-m');

        // What each player did: runs and wickets from the scorecard, for batting and
        // bowling XP (cricket only - other sports have no such split yet).
        $figures = self::cricketFigures($match);

        $sides = [
            ['ids' => $homeIds, 'opp' => $awayIds, 'side' => 'home'],
            ['ids' => $awayIds, 'opp' => $homeIds, 'side' => 'away'],
        ];

        foreach ($sides as $s) {
            $opponentKey = self::opponentKey($s['opp']);

            foreach ($s['ids'] as $pid) {
                $occurrence = self::priorSameOpponentCount($pid, $month, $opponentKey, $match) + 1;
                $diversity  = ActionboardXp::diversityMultiplier($occurrence);

                // live_matches.result is never written by any scoring path; the outcome
                // comes from the result line, the same reading the rewards use.
                $sideWon = RewardContext::outcomeFor($match, $s['side']) === 'won';
                $won = $bonusOK && $sideWon;
                $mom = $bonusOK && $match->mom_player_id !== null && (string) $match->mom_player_id === (string) $pid;

                $effectiveBase = $match->base_xp
                    + ($won ? (int) round($match->base_xp * ActionboardXp::winBonusFraction()) : 0)
                    + ($mom ? (int) round($match->base_xp * ActionboardXp::momBonusFraction()) : 0);

                $mult    = $trustMult * $diversity;
                $runs    = (int) ($figures[$pid]['runs'] ?? 0);
                $wickets = (int) ($figures[$pid]['wickets'] ?? 0);
                $batXp   = (int) round($runs * ActionboardXp::batXpPerRun() * $mult);
                $bowlXp  = (int) round($wickets * ActionboardXp::bowlXpPerWicket() * $mult);
                $winXp   = $sideWon ? (int) round(ActionboardXp::winXp() * $mult) : 0;

                // Total = play XP (base + confirmed-match bonuses) + batting + bowling + win.
                $xp = (int) round($effectiveBase * $mult) + $batXp + $bowlXp + $winXp;

                MatchXpLedger::create([
                    'player_id'            => $pid,
                    'match_id'             => $match->id,
                    // Stamped at award time so a leaderboard can be asked for one sport
                    // without joining every match row in the month.
                    'sport'                => strtolower((string) ($match->sport ?: 'cricket')),
                    'xp'                   => $xp,
                    'bat_xp'               => $batXp,
                    'bowl_xp'              => $bowlXp,
                    'win_xp'               => $winXp,
                    'runs'                 => $runs,
                    'wickets'              => $wickets,
                    'base_xp'              => $match->base_xp,
                    'trust_level'          => $trust,
                    'trust_multiplier'     => $trustMult,
                    'diversity_multiplier' => $diversity,
                    'is_ranked'            => $isRanked,
                    'won'                  => $won,
                    'mom'                  => $mom,
                    'opponent_key'         => $opponentKey,
                    'season_month'         => $month,
                    'awarded_at'           => $awardedAt,
                ]);
            }
        }

        // Re-aggregate every affected player (current + previously credited).
        $affected = array_unique(array_merge($homeIds, $awayIds, $previously));
        foreach ($affected as $pid) {
            self::reaggregatePlayerXp($pid);
        }
    }

    /**
     * Recompute a player's All-Time ranked/casual XP and trust score from the
     * ledger. Deterministic, so safe to re-run.
     */
    public static function reaggregatePlayerXp(string $playerId): void
    {
        $user = User::where('player_id', $playerId)->first();
        if (!$user) {
            return;
        }

        $rankedXp = (int) MatchXpLedger::where('player_id', $playerId)->where('is_ranked', true)->sum('xp');
        $casualXp = (int) MatchXpLedger::where('player_id', $playerId)->where('is_ranked', false)->sum('xp');

        // Hand corrections from /control → Users → Adjust XP. Added here, not written to
        // the totals directly, so the next settled match doesn't undo them. Never below 0.
        $rankedXp = max(0, $rankedXp + \App\Models\XpAdjustment::totalFor($playerId, 'ranked'));
        $casualXp = max(0, $casualXp + \App\Models\XpAdjustment::totalFor($playerId, 'casual'));

        // Trust recovery: +N per ranked match, capped. Penalties (disputes etc.)
        // will subtract here once that subsystem exists (Sprint 5).
        $rankedMatches = MatchXpLedger::where('player_id', $playerId)->where('is_ranked', true)->count();
        $penalties = ReputationService::totalPenalties($playerId);
        $trustScore = ActionboardXp::TRUST_SCORE_START
            + ($rankedMatches * ActionboardXp::trustRecoveryPerRankedMatch())
            - $penalties;
        $trustScore = max(ActionboardXp::TRUST_SCORE_MIN, min(ActionboardXp::TRUST_SCORE_MAX, $trustScore));

        $user->update([
            'ranked_xp'   => $rankedXp,
            'casual_xp'   => $casualXp,
            'trust_score' => $trustScore,
        ]);
    }

    // ── helpers ─────────────────────────────────────────────────────────────

    /**
     * Runs and wickets per registered player in a cricket match, keyed by player_id.
     *
     * @return array<string, array{runs: int, wickets: int}>
     */
    private static function cricketFigures(LiveMatch $match): array
    {
        if (strtolower((string) ($match->sport ?: 'cricket')) !== 'cricket') {
            return [];
        }

        try {
            $rows = app(MatchPlayerStatsCalculator::class)->forMatch($match);
        } catch (\Throwable $e) {
            // XP must still settle if the scorecard can't be read; it just has no split.
            report($e);

            return [];
        }

        $out = [];
        foreach ($rows as $r) {
            $pid = $r['player_id'] ?? null;
            if ($pid === null || $pid === '') {
                continue;
            }
            $pid = (string) $pid;
            $out[$pid] ??= ['runs' => 0, 'wickets' => 0];
            $out[$pid]['runs'] += (int) ($r['stats']['batting']['runs'] ?? 0);
            $out[$pid]['wickets'] += (int) ($r['stats']['bowling']['wickets'] ?? 0);
        }

        return $out;
    }

    /** Sorted list of registered player_ids from a squad (drops guests/dupes). */
    private static function registeredIds(array $squad): array
    {
        $ids = [];
        foreach ($squad as $p) {
            $id = is_array($p) ? ($p['id'] ?? null) : null;
            if (!empty($id)) {
                $ids[(string) $id] = true;
            }
        }
        // array_keys casts numeric strings to int — force back to string.
        $ids = array_map('strval', array_keys($ids));
        sort($ids);
        return $ids;
    }

    /** Stable key identifying a set of opponents (for same-pair decay). */
    private static function opponentKey(array $opponentIds): string
    {
        return $opponentIds === [] ? '' : implode('|', $opponentIds);
    }

    /**
     * How many earlier matches this month pitted this player against the same
     * opponents. "Earlier" = lower match created_at (tie-break id).
     */
    private static function priorSameOpponentCount(string $playerId, string $month, string $opponentKey, LiveMatch $current): int
    {
        if ($opponentKey === '') {
            return 0;
        }

        return (int) MatchXpLedger::query()
            ->from('match_xp_ledger as l')
            ->join('live_matches as m', 'm.id', '=', 'l.match_id')
            ->where('l.player_id', $playerId)
            ->where('l.season_month', $month)
            ->where('l.opponent_key', $opponentKey)
            ->where('l.match_id', '!=', $current->id)
            ->where(function ($q) use ($current): void {
                $q->where('m.created_at', '<', $current->created_at)
                  ->orWhere(function ($q2) use ($current): void {
                      $q2->where('m.created_at', '=', $current->created_at)
                         ->where('m.id', '<', $current->id);
                  });
            })
            ->count();
    }
}
