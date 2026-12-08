<?php

declare(strict_types=1);

namespace App\Services;

use App\Support\ActionboardXp;
use Illuminate\Support\Carbon;
use Illuminate\Support\Facades\DB;

/**
 * ActionBoard leaderboards.
 *
 * Monthly boards (District / State / India) are computed live from the XP
 * ledger so they always reflect the latest settled matches. Only RANKED XP
 * counts, and only verified (non-guest, located) players appear — casual and
 * guest play can never reach these boards.
 *
 * The All-Time Hall of Fame reads the pre-aggregated users.ranked_xp so early
 * users keep their legacy standing while the monthly boards give everyone a
 * fresh start each month.
 */
final class LeaderboardService
{
    /**
     * Monthly ranked board for a scope.
     *
     * @param  'india'|'state'|'district'  $scope
     * @param  string|null  $month     'YYYY-MM' (defaults to current month)
     * @param  string|null  $location  required for state/district scope
     * @return list<array<string, mixed>>
     */
    public function monthly(
        string $scope,
        ?string $month = null,
        ?string $location = null,
        int $limit = 100,
        ?string $sport = null,
        /**
         * 'batting' | 'bowling': the cricket bat/ball boards, ranked by the month's batting
         * XP (runs) or bowling XP (wickets) instead of total XP.
         */
        ?string $role = null,
    ): array {
        $month = $month ?: Carbon::now()->format('Y-m');

        $query = DB::table('match_xp_ledger as l')
            ->join('users as u', 'u.player_id', '=', 'l.player_id')
            ->where('l.is_ranked', true)
            ->where('l.season_month', $month)
            ->where('u.is_guest', false)
            ->whereNotNull('u.district')
            ->whereNotNull('u.state');

        // One sport, when asked for. "all" and a missing value both mean every sport —
        // the board is cross-sport by default, which is what it has always been.
        $sport = $sport !== null ? strtolower(trim($sport)) : null;
        if ($sport !== null && $sport !== '' && $sport !== 'all') {
            $query->where('l.sport', $sport);
        }

        if ($scope === 'state' && $location !== null) {
            $query->where('u.state', $location);
        } elseif ($scope === 'district' && $location !== null) {
            $query->where('u.district', $location);
        }

        // Bat board = batting XP (earned by runs), Ball board = bowling XP (wickets); the
        // main board = total XP. Anyone who scored (or took a wicket) is on that board,
        // whatever their profile role says.
        $xpCol = match ($role) {
            'batting' => 'l.bat_xp',
            'bowling' => 'l.bowl_xp',
            default => 'l.xp',
        };

        // The bat and ball boards are read as "who took the most wickets this month", so
        // that is what they rank by (the user's call, 2026-12-09) — XP only breaks a tie.
        // Ranking them by XP put a 3-wicket bowler above a 6-wicket one, because the
        // trust and same-opponent multipliers weigh more than the wickets themselves.
        // The XP board is unchanged: it ranks by XP, which is the whole point of it.
        $statCol = match ($role) {
            'batting' => 'l.runs',
            'bowling' => 'l.wickets',
            default => null,
        };
        $rows = $query
            ->groupBy('l.player_id', 'u.name', 'u.avatar', 'u.player_avatar', 'u.district', 'u.state')
            ->selectRaw('l.player_id, u.name, u.avatar, u.player_avatar, u.district, u.state, '
                . "SUM({$xpCol}) as month_xp, SUM(l.xp) as total_xp, SUM(l.runs) as l_runs, SUM(l.wickets) as l_wickets, "
                . 'COUNT(l.id) as matches')
            // A board of batters holds everyone who scored, even where the multipliers
            // rounded their XP to nothing.
            ->when($statCol !== null, fn ($q) => $q->havingRaw("SUM({$statCol}) > 0"))
            ->orderByRaw(match ($role) {
                'batting' => 'l_runs DESC, month_xp DESC',
                'bowling' => 'l_wickets DESC, month_xp DESC',
                default => 'month_xp DESC',
            })
            ->orderBy('u.name')
            ->limit($limit)
            ->get();

        $out = $this->ranked($rows, 'month_xp');

        // The bat/ball boards rank by batting/bowling XP and show the cricket behind it: runs for the
        // batters, wickets for the bowlers - the month's figures from player_match_stats
        // (public finished matches), the scorecard's own per-match numbers.
        if (($role === 'batting' || $role === 'bowling') && $out !== []) {
            $from = Carbon::parse($month . '-01')->startOfMonth();
            $figures = DB::table('player_match_stats as s')
                ->join('live_matches as m', 'm.id', '=', 's.match_id')
                ->whereIn('s.player_id', array_column($out, 'player_id'))
                ->where('s.sport', 'cricket')
                ->where('s.played', true)
                ->where('m.is_private', false)
                ->whereNotNull('m.completed_at')
                ->whereBetween('m.completed_at', [$from->toDateTimeString(), $from->copy()->endOfMonth()->toDateTimeString()])
                ->groupBy('s.player_id')
                ->selectRaw('s.player_id, SUM(s.runs) as runs, SUM(s.balls) as balls, '
                    . 'SUM(s.wickets) as wickets, SUM(s.runs_conceded) as runs_conceded')
                ->get()
                ->keyBy('player_id');
            foreach ($out as $i => $row) {
                $f = $figures->get($row['player_id']);
                // Runs and wickets from the ledger - exactly the ones that earned the XP.
                $out[$i]['runs'] = (int) ($rows[$i]->l_runs ?? 0);
                $out[$i]['balls'] = (int) ($f->balls ?? 0);
                $out[$i]['wickets'] = (int) ($rows[$i]->l_wickets ?? 0);
                $out[$i]['runs_conceded'] = (int) ($f->runs_conceded ?? 0);
                $out[$i]['total_xp'] = (int) ($rows[$i]->total_xp ?? 0);
            }
        }

        return $out;
    }

    /**
     * All-Time Hall of Fame — pre-aggregated ranked XP across all seasons.
     *
     * @return list<array<string, mixed>>
     */
    public function allTime(int $limit = 100): array
    {
        $rows = DB::table('users')
            ->where('is_guest', false)
            ->whereNotNull('district')
            ->whereNotNull('state')
            ->where('ranked_xp', '>', 0)
            ->orderByDesc('ranked_xp')
            ->orderBy('name')
            ->limit($limit)
            ->get(['player_id', 'name', 'avatar', 'player_avatar', 'district', 'state', 'ranked_xp', 'trust_score']);

        return $this->ranked($rows, 'ranked_xp');
    }

    /**
     * Attach a 1-based rank to each row, normalizing the XP column to `xp`.
     *
     * @param  \Illuminate\Support\Collection<int, object>  $rows
     * @return list<array<string, mixed>>
     */
    private function ranked($rows, string $xpKey): array
    {
        $out = [];
        $rank = 1;
        foreach ($rows as $r) {
            $out[] = [
                'rank'        => $rank++,
                'player_id'   => $r->player_id,
                'name'        => $r->name,
                'avatar'      => $r->avatar ?? null,
                // The AI player-card portrait (null until the player makes one).
                'player_avatar' => $r->player_avatar ?? null,
                // The same avatar with its background removed, when it has been cut out.
                'player_avatar_cut' => ($cut = \App\Services\AvatarCutout::existing($r->player_avatar ?? null)) !== '' ? $cut : null,
                'district'    => $r->district,
                'state'       => $r->state,
                'xp'          => (int) ($r->{$xpKey} ?? 0),
                'matches'     => isset($r->matches) ? (int) $r->matches : null,
                'trust_score' => isset($r->trust_score) ? (int) $r->trust_score : null,
            ];
        }
        return $out;
    }

    /** Valid scopes for the monthly board. */
    public static function isValidScope(string $scope): bool
    {
        return in_array($scope, ['india', 'state', 'district'], true);
    }
}
