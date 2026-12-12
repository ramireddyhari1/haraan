<?php

declare(strict_types=1);

namespace App\Services\Stats;

use App\Models\LiveMatch;
use App\Models\PlayerMatchStat;
use App\Models\User;
use App\Services\AvatarCutout;
use App\Support\MediaUrl;

/**
 * Cricket milestones: the career marks a player crosses (500 runs, 25 wickets, 10 matches)
 * and the single-match feats worth a card (a fifty, a three-for, and in box cricket the 25
 * or the two-for that decides a 6-over game).
 *
 * Read straight from `player_match_stats` — the rows the profile's career numbers are
 * summed from — so a "500 career runs" card can never disagree with the profile.
 *
 * Two readers: the match's MVP tab (what THIS match produced, for everyone in it) and the
 * profile's Milestones tab (everything ONE player has reached, newest first, and the road
 * to each next mark).
 */
final class CricketMilestones
{
    /** Career marks worth announcing, per stat. */
    public const MARKS = [
        'runs' => [50, 100, 250, 500, 750, 1000, 1500, 2000, 2500, 3000, 4000, 5000, 7500, 10000],
        'wickets' => [5, 10, 25, 50, 75, 100, 150, 200, 250, 300, 400, 500],
        'matches' => [5, 10, 25, 50, 100, 150, 200, 250, 300, 400, 500],
        'sixes' => [10, 25, 50, 100, 150, 200, 300, 500],
    ];

    /**
     * Box cricket: 6 overs or fewer, which is most of what is played on Haraan. Unknown
     * length counts as box, because that is what an unlabelled match nearly always is.
     */
    public static function isBox(?array $sportState, ?string $competition): bool
    {
        $overs = (int) ($sportState['format']['overs'] ?? 0);
        if ($overs <= 0 && preg_match('/(\d+)\s*Over/i', (string) $competition, $m) === 1) {
            $overs = (int) $m[1];
        }

        return $overs <= 6;
    }

    /** @return array{runs:int, wickets:int, sixes:int, matches:int} one row's career-additive figures */
    private static function sum(PlayerMatchStat $row): array
    {
        $s = (array) $row->stats;
        $t = ['runs' => 0, 'wickets' => 0, 'sixes' => 0, 'matches' => (bool) ($row->played ?? true) ? 1 : 0];
        foreach ($s['batting']['innings'] ?? [] as $inn) {
            $t['runs'] += (int) ($inn['runs'] ?? 0);
            $t['sixes'] += (int) ($inn['sixes'] ?? 0);
        }
        foreach ($s['bowling']['innings'] ?? [] as $inn) {
            $t['wickets'] += (int) ($inn['wickets'] ?? 0);
        }

        return $t;
    }

    /**
     * The career marks crossed between [before] and [after], highest one per stat.
     *
     * @return list<array<string, mixed>>
     */
    private static function crossings(array $before, array $after): array
    {
        $out = [];
        foreach (self::MARKS as $stat => $marks) {
            $was = (int) ($before[$stat] ?? 0);
            $now = (int) ($after[$stat] ?? 0);
            $crossed = null;
            foreach ($marks as $mark) {
                if ($was < $mark && $now >= $mark) {
                    $crossed = $mark;
                }
            }
            if ($crossed !== null) {
                $out[] = ['kind' => 'career', 'stat' => $stat, 'mark' => $crossed, 'total' => $now, 'next' => self::nextMark($stat, $now)];
            }
        }

        return $out;
    }

    public static function nextMark(string $stat, int $total): ?int
    {
        foreach (self::MARKS[$stat] ?? [] as $mark) {
            if ($mark > $total) {
                return $mark;
            }
        }

        return null;
    }

    /**
     * The feats in one match row. mark = runs or wickets; total = balls faced or runs conceded.
     *
     * @return list<array<string, mixed>>
     */
    private static function feats(PlayerMatchStat $row, bool $box): array
    {
        $s = (array) $row->stats;
        $out = [];
        $feat = static fn (string $stat, int $mark, int $total): array => [
            'kind' => 'feat', 'stat' => $stat, 'mark' => $mark, 'total' => $total, 'next' => null,
        ];

        $bestRuns = 0;
        $bestBalls = 0;
        $sixes = 0;
        foreach ($s['batting']['innings'] ?? [] as $inn) {
            $sixes += (int) ($inn['sixes'] ?? 0);
            if ((int) ($inn['runs'] ?? 0) > $bestRuns) {
                $bestRuns = (int) $inn['runs'];
                $bestBalls = (int) ($inn['balls'] ?? 0);
            }
        }
        $batFeat = false;
        if ($bestRuns >= 50) {
            $out[] = $feat($bestRuns >= 100 ? 'hundred' : 'fifty', $bestRuns, $bestBalls);
            $batFeat = true;
        } elseif ($box && $bestRuns >= 25) {
            $out[] = $feat('box_25', $bestRuns, $bestBalls);
            $batFeat = true;
        }
        // A blitz only when it isn't already the 25 above: 15+ at a strike rate of 200+.
        if ($box && ! $batFeat && $bestRuns >= 15 && $bestBalls > 0 && $bestRuns >= 2 * $bestBalls) {
            $out[] = $feat('blitz', $bestRuns, $bestBalls);
        }
        if ($box && $sixes >= 3) {
            $out[] = $feat('sixes', $sixes, $bestRuns);
        }

        $bestW = 0;
        $bestR = 0;
        $hattricks = 0;
        foreach ($s['bowling']['innings'] ?? [] as $inn) {
            $hattricks += (int) ($inn['hattricks'] ?? 0);
            if ((int) ($inn['wickets'] ?? 0) > $bestW) {
                $bestW = (int) $inn['wickets'];
                $bestR = (int) ($inn['runs'] ?? 0);
            }
        }
        if ($hattricks > 0) {
            $out[] = $feat('hattrick', 3, $bestR);
        } elseif ($bestW >= 3) {
            $out[] = $feat($bestW >= 5 ? 'five_for' : 'three_for', $bestW, $bestR);
        } elseif ($box && $bestW >= 2) {
            $out[] = $feat('box_two', $bestW, $bestR);
        }

        return $out;
    }

    /** Biggest news first: big feats, then career marks by size, then the smaller feats. */
    private static function rank(array $m): int
    {
        return match ($m['kind'].':'.$m['stat']) {
            'feat:hundred' => 950, 'feat:five_for' => 940, 'feat:hattrick' => 935,
            'feat:fifty' => 500, 'feat:three_for' => 490,
            'feat:box_25' => 470, 'feat:box_two' => 460, 'feat:sixes' => 450, 'feat:blitz' => 440,
            default => (int) min(990, 300 + (int) $m['mark'] / ($m['stat'] === 'runs' ? 5 : 1)),
        };
    }

    /** @return array<string, array{avatar:string, avatarCut:string}> */
    private static function avatars(array $playerIds): array
    {
        $out = [];
        $rows = User::whereIn('player_id', array_values(array_unique($playerIds)))
            ->where('is_guest', false)
            ->pluck('player_avatar', 'player_id');
        foreach ($rows as $pid => $av) {
            $av = (string) $av;
            $cut = $av !== '' ? AvatarCutout::existing($av) : '';
            $out[(string) $pid] = [
                'avatar' => (string) (MediaUrl::resolve($av) ?? ''),
                'avatarCut' => (string) (MediaUrl::resolve($cut) ?? ''),
            ];
        }

        return $out;
    }

    /**
     * What one finished match produced, for everyone in it.
     *
     * @return list<array<string, mixed>>
     */
    public function forMatch(LiveMatch $match): array
    {
        if ($match->completed_at === null) {
            return [];
        }
        $box = self::isBox($match->sport_state, $match->competition);

        $here = PlayerMatchStat::query()
            ->where('match_id', $match->id)->where('sport', 'cricket')->whereNotNull('player_id')
            ->get();
        if ($here->isEmpty()) {
            return [];
        }
        $pids = $here->pluck('player_id')->map(fn ($p) => (string) $p)->unique()->values()->all();

        // Every finished match up to and including this one, for everyone in it.
        $rows = PlayerMatchStat::query()
            ->join('live_matches', 'live_matches.id', '=', 'player_match_stats.match_id')
            ->whereNotNull('live_matches.completed_at')
            ->where('player_match_stats.sport', 'cricket')
            ->whereIn('player_match_stats.player_id', $pids)
            ->where(function ($q) use ($match) {
                $q->where('live_matches.completed_at', '<', $match->completed_at)
                    ->orWhere('live_matches.id', $match->id);
            })
            ->get(['player_match_stats.*']);

        $after = [];
        $thisRow = [];
        foreach ($rows as $row) {
            $pid = (string) $row->player_id;
            foreach (self::sum($row) as $k => $v) {
                $after[$pid][$k] = ($after[$pid][$k] ?? 0) + $v;
            }
            if ((int) $row->match_id === (int) $match->id) {
                $thisRow[$pid] = $row;
            }
        }

        $out = [];
        foreach ($thisRow as $pid => $row) {
            $mine = self::sum($row);
            $before = [];
            foreach ($after[$pid] as $k => $v) {
                $before[$k] = $v - ($mine[$k] ?? 0);
            }
            $base = ['playerId' => $pid, 'name' => (string) ($row->player_name ?? '')];
            foreach (array_merge(self::crossings($before, $after[$pid]), self::feats($row, $box)) as $m) {
                $out[] = $base + $m;
            }
        }

        usort($out, fn (array $a, array $b): int => self::rank($b) <=> self::rank($a));
        $out = array_slice($out, 0, 12);

        $av = self::avatars(array_column($out, 'playerId'));
        foreach ($out as &$row) {
            $row += $av[$row['playerId']] ?? ['avatar' => '', 'avatarCut' => ''];
        }
        unset($row);

        return $out;
    }

    /**
     * Everything one player has reached, newest match first, each with the match it
     * happened in; and where each career total stands against its next mark.
     *
     * @return array<string, mixed>
     */
    public function forPlayer(string $pid): array
    {
        $rows = PlayerMatchStat::query()
            ->join('live_matches', 'live_matches.id', '=', 'player_match_stats.match_id')
            ->whereNotNull('live_matches.completed_at')
            ->where('player_match_stats.sport', 'cricket')
            ->where('player_match_stats.player_id', $pid)
            ->orderBy('live_matches.completed_at')
            ->orderBy('live_matches.id')
            ->get([
                'player_match_stats.*',
                'live_matches.completed_at as m_completed_at',
                'live_matches.sport_state as m_sport_state',
                'live_matches.competition as m_competition',
                'live_matches.home as m_home', 'live_matches.away as m_away',
                'live_matches.home_full as m_home_full', 'live_matches.away_full as m_away_full',
            ]);

        $totals = ['runs' => 0, 'wickets' => 0, 'sixes' => 0, 'matches' => 0];
        $groups = [];
        foreach ($rows as $row) {
            $before = $totals;
            foreach (self::sum($row) as $k => $v) {
                $totals[$k] += $v;
            }
            $state = is_string($row->m_sport_state) ? json_decode($row->m_sport_state, true) : $row->m_sport_state;
            $box = self::isBox(is_array($state) ? $state : null, (string) $row->m_competition);
            $match = [
                'matchId' => (int) $row->match_id,
                'date' => $row->m_completed_at ? \Illuminate\Support\Carbon::parse($row->m_completed_at)->toDateString() : null,
                'title' => trim(((string) ($row->m_home ?: $row->m_home_full)).' vs '.((string) ($row->m_away ?: $row->m_away_full))),
                'box' => $box,
            ];
            $found = array_merge(self::crossings($before, $totals), self::feats($row, $box));
            usort($found, fn (array $a, array $b): int => self::rank($b) <=> self::rank($a));
            $group = [];
            foreach ($found as $m) {
                $group[] = ['playerId' => $pid, 'name' => (string) ($row->player_name ?? '')] + $m + $match;
            }
            $groups[] = $group;
        }
        // Newest match first; inside a match, biggest news first.
        $list = array_merge([], ...array_reverse($groups));

        $name = (string) (User::where('player_id', $pid)->value('name') ?? ($rows->last()?->player_name ?? ''));
        $av = self::avatars([$pid])[$pid] ?? ['avatar' => '', 'avatarCut' => ''];
        foreach ($list as &$m) {
            $m['name'] = $name !== '' ? $name : $m['name'];
            $m += $av;
        }
        unset($m);

        $road = [];
        foreach (self::MARKS as $stat => $marks) {
            $last = 0;
            foreach ($marks as $mark) {
                if ($mark <= $totals[$stat]) {
                    $last = $mark;
                }
            }
            $road[] = ['stat' => $stat, 'total' => $totals[$stat], 'last' => $last, 'next' => self::nextMark($stat, $totals[$stat])];
        }

        return [
            'name' => $name,
            'avatar' => $av['avatar'],
            'avatarCut' => $av['avatarCut'],
            'road' => $road,
            'milestones' => $list,
        ];
    }
}
