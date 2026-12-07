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

        $rows = $query
            ->groupBy('l.player_id', 'u.name', 'u.avatar', 'u.player_avatar', 'u.district', 'u.state')
            ->selectRaw('l.player_id, u.name, u.avatar, u.player_avatar, u.district, u.state, '
                . 'SUM(l.xp) as month_xp, COUNT(l.id) as matches')
            ->orderByDesc('month_xp')
            ->orderBy('u.name')
            ->limit($limit)
            ->get();

        return $this->ranked($rows, 'month_xp');
    }

    /**
     * Monthly CRICKET board by bat or by ball, for the bat/ball switch on the District and
     * State tabs. Read from player_match_stats (the per-match figures the scorecard
     * already settles), for public finished matches of the month, registered located
     * players only, the same as the XP board.
     *
     *   batting: most runs, then fewer balls faced
     *   bowling: most wickets, then fewer runs conceded
     *
     * @param  'batting'|'bowling'  $board
     * @param  'india'|'state'|'district'  $scope
     * @return list<array<string, mixed>>
     */
    public function cricketStat(
        string $board,
        string $scope,
        ?string $month = null,
        ?string $location = null,
        int $limit = 100,
    ): array {
        $month = $month ?: Carbon::now()->format('Y-m');
        $from = Carbon::parse($month . '-01')->startOfMonth();
        $to = $from->copy()->endOfMonth();

        $query = DB::table('player_match_stats as s')
            ->join('live_matches as m', 'm.id', '=', 's.match_id')
            ->join('users as u', 'u.player_id', '=', 's.player_id')
            ->where('s.sport', 'cricket')
            ->where('s.played', true)
            ->where('m.is_private', false)
            ->whereNotNull('m.completed_at')
            ->whereBetween('m.completed_at', [$from->toDateTimeString(), $to->toDateTimeString()])
            ->where('u.is_guest', false)
            ->whereNotNull('u.district')
            ->whereNotNull('u.state');

        if ($scope === 'state' && $location !== null) {
            $query->where('u.state', $location);
        } elseif ($scope === 'district' && $location !== null) {
            $query->where('u.district', $location);
        }

        $query->groupBy('s.player_id', 'u.name', 'u.avatar', 'u.player_avatar', 'u.district', 'u.state')
            ->selectRaw('s.player_id, u.name, u.avatar, u.player_avatar, u.district, u.state, '
                . 'SUM(s.runs) as runs, SUM(s.balls) as balls, SUM(s.wickets) as wickets, '
                . 'SUM(s.runs_conceded) as runs_conceded, COUNT(DISTINCT s.match_id) as matches');

        if ($board === 'bowling') {
            $query->havingRaw('SUM(s.wickets) > 0')
                ->orderByDesc('wickets')->orderBy('runs_conceded');
        } else {
            $query->havingRaw('SUM(s.runs) > 0')
                ->orderByDesc('runs')->orderBy('balls');
        }
        $rows = $query->orderBy('u.name')->limit($limit)->get();

        $out = $this->ranked($rows, $board === 'bowling' ? 'wickets' : 'runs');
        foreach ($rows->values() as $i => $r) {
            $out[$i]['board'] = $board;
            $out[$i]['runs'] = (int) $r->runs;
            $out[$i]['balls'] = (int) $r->balls;
            $out[$i]['wickets'] = (int) $r->wickets;
            $out[$i]['runs_conceded'] = (int) $r->runs_conceded;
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
