<?php

declare(strict_types=1);

namespace App\Services\Stats;

use App\Models\LiveMatch;
use App\Models\PlayerMatchStat;
use App\Support\PlatformRules;
use App\Support\SportRules;
use Illuminate\Support\Collection;
use Illuminate\Support\Facades\DB;

/**
 * The profile's Trophies tab: every finished match in which this player was the best at
 * something, with the figures that earned it.
 *
 * Awards are decided on read from player_match_stats (the same rows the career is built
 * from), so they can never disagree with the scorecard. Nothing is stored and nothing is
 * invented: an award needs a real figure above zero, and a tie at the top gives the award to
 * everyone tied — the scorebook can't separate them, so neither do we.
 *
 *  - Cricket: best batter (most runs, then fewest balls), best bowler (most wickets, then
 *    fewest runs conceded), player of the match (match_xp_ledger.mom).
 *  - Football: top scorer (goals), playmaker (assists).
 *  - Basketball: top scorer (points). Kabaddi: best raider (raid points), best defender
 *    (tackle points). Badminton, table tennis, volleyball, tennis: most points won.
 */
final class PlayerTrophies
{
    /**
     * @return array{total: int, counts: array<string, int>, trophies: list<array<string, mixed>>}
     */
    public function forPlayer(string $playerId): array
    {
        $empty = ['total' => 0, 'counts' => [], 'trophies' => []];
        if ($playerId === '' || ! PlatformRules::bool('player_profile.trophies_enabled')) {
            return $empty;
        }

        $mine = PlayerMatchStat::query()
            ->join('live_matches', 'live_matches.id', '=', 'player_match_stats.match_id')
            ->whereNotNull('live_matches.completed_at')
            ->where('player_match_stats.player_id', $playerId)
            ->orderByDesc('live_matches.completed_at')
            ->limit(max(1, PlatformRules::int('player_profile.trophies_match_window')))
            ->get(['player_match_stats.*']);
        if ($mine->isEmpty()) {
            return $empty;
        }

        $matchIds = $mine->pluck('match_id')->unique()->values()->all();
        $allRows = PlayerMatchStat::query()->whereIn('match_id', $matchIds)->get()->groupBy('match_id');
        $matches = LiveMatch::query()->whereIn('id', $matchIds)->get()->keyBy('id');
        $mom = DB::table('match_xp_ledger')->where('player_id', $playerId)->whereIn('match_id', $matchIds)
            ->where('mom', true)->pluck('match_id')->map(fn ($id) => (int) $id)->all();

        $trophies = [];
        foreach ($mine as $row) {
            $match = $matches->get($row->match_id);
            if ($match === null) {
                continue;
            }
            $sport = SportRules::normalise((string) ($row->sport ?: 'cricket'));
            $rows = $allRows->get($row->match_id, collect());
            foreach ($this->awardsFor($sport, $row, $rows, in_array((int) $row->match_id, $mom, true)) as $award) {
                $trophies[] = $award + ['sport' => $sport, 'match' => $this->matchSummary($match, $row)];
            }
        }

        $counts = [];
        foreach ($trophies as $t) {
            $counts[$t['award']] = ($counts[$t['award']] ?? 0) + 1;
        }

        return ['total' => count($trophies), 'counts' => $counts, 'trophies' => $trophies];
    }

    /**
     * @param  Collection<int, PlayerMatchStat>  $rows  everyone in the match
     * @return list<array{award: string, title: string, figures: string, lead: string}>
     */
    private function awardsFor(string $sport, PlayerMatchStat $me, Collection $rows, bool $isMom): array
    {
        $out = [];
        if ($sport === 'cricket') {
            $bat = fn (PlayerMatchStat $r): array => $this->batting($r);
            $bowl = fn (PlayerMatchStat $r): array => $this->bowling($r);

            $mineBat = $bat($me);
            $minRuns = max(1, PlatformRules::int('player_profile.trophy_min_runs'));
            if ($mineBat['runs'] >= $minRuns) {
                $best = $rows->every(function (PlayerMatchStat $r) use ($bat, $mineBat, $me): bool {
                    if ($r->is($me)) {
                        return true;
                    }
                    $o = $bat($r);

                    return $o['runs'] < $mineBat['runs'] || ($o['runs'] === $mineBat['runs'] && $o['balls'] >= $mineBat['balls']);
                });
                if ($best) {
                    $out[] = ['award' => 'best_batter', 'title' => 'Best batter', 'lead' => (string) $mineBat['runs'],
                        'figures' => $mineBat['runs'].($mineBat['not_out'] ? '*' : '').' ('.$mineBat['balls'].')',
                        'sections' => [$this->battingSection($mineBat)]];
                }
            }

            $mineBowl = $bowl($me);
            $minWkts = max(1, PlatformRules::int('player_profile.trophy_min_wickets'));
            if ($mineBowl['wickets'] >= $minWkts) {
                $best = $rows->every(function (PlayerMatchStat $r) use ($bowl, $mineBowl, $me): bool {
                    if ($r->is($me)) {
                        return true;
                    }
                    $o = $bowl($r);

                    return $o['wickets'] < $mineBowl['wickets'] || ($o['wickets'] === $mineBowl['wickets'] && $o['runs'] >= $mineBowl['runs']);
                });
                if ($best) {
                    $out[] = ['award' => 'best_bowler', 'title' => 'Best bowler', 'lead' => (string) $mineBowl['wickets'],
                        'figures' => $mineBowl['wickets'].'/'.$mineBowl['runs'].' ('.intdiv($mineBowl['balls'], 6).'.'.($mineBowl['balls'] % 6).' ov)',
                        'sections' => [$this->bowlingSection($mineBowl)]];
                }
            }

            if ($isMom) {
                $parts = [];
                if ($mineBat['balls'] > 0 || $mineBat['runs'] > 0) {
                    $parts[] = $mineBat['runs'].($mineBat['not_out'] ? '*' : '').' ('.$mineBat['balls'].')';
                }
                if ($mineBowl['balls'] > 0) {
                    $parts[] = $mineBowl['wickets'].'/'.$mineBowl['runs'];
                }
                $sections = [];
                if ($mineBat['balls'] > 0 || $mineBat['runs'] > 0) {
                    $sections[] = $this->battingSection($mineBat);
                }
                if ($mineBowl['balls'] > 0) {
                    $sections[] = $this->bowlingSection($mineBowl);
                }
                $out[] = ['award' => 'player_of_match', 'title' => 'Player of the match', 'lead' => '',
                    'figures' => implode(' · ', $parts), 'sections' => $sections];
            }

            return $out;
        }

        // Every other sport: the leader in the figure(s) that sport is scored by.
        $leads = match (true) {
            $sport === 'football' => [['goals', 'top_scorer', 'Top scorer', 'goal'], ['assists', 'playmaker', 'Playmaker', 'assist']],
            $sport === 'basketball' => [['points', 'top_scorer', 'Top scorer', 'point']],
            $sport === 'kabaddi' => [['raid_points', 'best_raider', 'Best raider', 'raid point'], ['tackle_points', 'best_defender', 'Best defender', 'tackle point']],
            in_array(SportRules::family($sport), [SportRules::SETS, SportRules::TENNIS], true) => [['points_won', 'most_points', 'Most points won', 'point']],
            default => [],
        };

        foreach ($leads as [$stat, $award, $title, $unit]) {
            $mineV = (int) (((array) $me->stats)[$stat] ?? 0);
            if ($mineV <= 0) {
                continue;
            }
            $best = $rows->every(fn (PlayerMatchStat $r): bool => $r->is($me) || (int) (((array) $r->stats)[$stat] ?? 0) <= $mineV);
            if ($best) {
                $out[] = ['award' => $award, 'title' => $title, 'lead' => (string) $mineV,
                    'figures' => $mineV.' '.$unit.($mineV === 1 ? '' : 's'),
                    'sections' => [$this->otherSection($sport, (array) $me->stats)]];
            }
        }

        return $out;
    }

    /** @return array{runs: int, balls: int, not_out: bool, fours: int, sixes: int} */
    private function batting(PlayerMatchStat $r): array
    {
        $runs = 0;
        $balls = 0;
        $fours = 0;
        $sixes = 0;
        $notOut = false;
        foreach (((array) $r->stats)['batting']['innings'] ?? [] as $inn) {
            $runs += (int) ($inn['runs'] ?? 0);
            $balls += (int) ($inn['balls'] ?? 0);
            $fours += (int) ($inn['fours'] ?? 0);
            $sixes += (int) ($inn['sixes'] ?? 0);
            $notOut = ! ($inn['out'] ?? false);
        }

        return ['runs' => $runs, 'balls' => $balls, 'not_out' => $notOut && $balls > 0, 'fours' => $fours, 'sixes' => $sixes];
    }

    /** @return array{wickets: int, runs: int, balls: int, maidens: int} */
    private function bowling(PlayerMatchStat $r): array
    {
        $w = 0;
        $runs = 0;
        $balls = 0;
        $maidens = 0;
        foreach (((array) $r->stats)['bowling']['innings'] ?? [] as $inn) {
            $w += (int) ($inn['wickets'] ?? 0);
            $runs += (int) ($inn['runs'] ?? 0);
            $balls += (int) ($inn['balls'] ?? 0);
            $maidens += (int) ($inn['maidens'] ?? 0);
        }

        return ['wickets' => $w, 'runs' => $runs, 'balls' => $balls, 'maidens' => $maidens];
    }

    /*
     * Scorecard lines for a trophy card, laid out the way a scorebook writes them:
     * each item is a bold value with a grey unit after it ("63* (41)", "4 4s", "153.66 SR").
     * Every value is read from the same innings rows as the award — nothing is derived
     * beyond the strike rate and economy the scorecard itself shows.
     */

    /** @param array{runs: int, balls: int, not_out: bool, fours: int, sixes: int} $b */
    private function battingSection(array $b): array
    {
        $items = [['v' => $b['runs'].($b['not_out'] ? '*' : ''), 'u' => '('.$b['balls'].')']];
        $items[] = ['v' => (string) $b['fours'], 'u' => '4s'];
        $items[] = ['v' => (string) $b['sixes'], 'u' => '6s'];
        if ($b['balls'] > 0) {
            $items[] = ['v' => number_format($b['runs'] * 100 / $b['balls'], 2, '.', ''), 'u' => 'SR'];
        }

        return ['title' => 'Batting', 'items' => $items];
    }

    /** @param array{wickets: int, runs: int, balls: int, maidens: int} $b */
    private function bowlingSection(array $b): array
    {
        $items = [
            ['v' => intdiv($b['balls'], 6).'.'.($b['balls'] % 6), 'u' => 'Ov.'],
            ['v' => (string) $b['maidens'], 'u' => 'M'],
            ['v' => (string) $b['runs'], 'u' => 'R'],
            ['v' => (string) $b['wickets'], 'u' => 'W'],
        ];
        if ($b['balls'] > 0) {
            $items[] = ['v' => number_format($b['runs'] * 6 / $b['balls'], 2, '.', ''), 'u' => 'E'];
        }

        return ['title' => 'Bowling', 'items' => $items];
    }

    /** The other sports' line: the figures that sport is scored by, as recorded. @param array<string, mixed> $stats */
    private function otherSection(string $sport, array $stats): array
    {
        $fields = match (true) {
            $sport === 'football' => [['goals', 'Goals'], ['assists', 'Assists'], ['shots', 'Shots'], ['saves', 'Saves']],
            $sport === 'basketball' => [['points', 'Pts'], ['rebounds', 'Reb'], ['assists', 'Ast'], ['three_pointers', '3PM']],
            $sport === 'kabaddi' => [['raid_points', 'Raid'], ['tackle_points', 'Tackle'], ['bonus_points', 'Bonus']],
            default => [['points_won', 'Points'], ['aces', 'Aces'], ['sets_won', 'Sets']],
        };
        $items = [];
        foreach ($fields as [$key, $unit]) {
            if (array_key_exists($key, $stats)) {
                $items[] = ['v' => (string) (int) $stats[$key], 'u' => $unit];
            }
        }

        return ['title' => ucfirst(str_replace('_', ' ', $sport)), 'items' => $items];
    }

    /** @return array<string, mixed> */
    private function matchSummary(LiveMatch $m, PlayerMatchStat $me): array
    {
        $home = (string) ($m->home_full ?: $m->home);
        $away = (string) ($m->away_full ?: $m->away);
        $opponent = $me->side === 'home' ? $away : ($me->side === 'away' ? $home : null);

        return [
            'id' => (int) $m->id,
            'title' => $m->title ?: trim($home.' vs '.$away),
            'home' => $home,
            'away' => $away,
            'opponent' => $opponent,
            // The player's own side, so the card can read "Kadapa Kings vs Rayachoti Riders".
            'team' => $me->side === 'home' ? $home : ($me->side === 'away' ? $away : null),
            'competition' => $m->competition,
            'result' => $me->result,
            'date' => optional($m->completed_at)->toIso8601String(),
        ];
    }
}
