<?php

declare(strict_types=1);

namespace App\Services;

use App\Models\LiveMatch;
use App\Models\User;
use App\Support\CricketRules;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\DB;

/**
 * A player's last few innings, with the bat and with the ball.
 *
 * Replayed from `match_actions`, the same log the scorecard and the career tables read,
 * so a form line can never disagree with the match it came from. Only matches the
 * player was actually in a squad for are considered, and only completed ones.
 *
 * Two things the reference cards for this screen show that are NOT here:
 *
 *   · a spin-versus-pace breakdown of a batter's runs. No delivery in our log records
 *     the bowler's type — the scorer only started being asked this week — so the table
 *     would be invented. It returns null until there is something real to put in it.
 *   · a "top six dismissal" rate for a bowler. Batting position is not recorded
 *     anywhere; the order a player came in at is not the same as their listed position,
 *     and we do not store either.
 *
 * Dot-ball and boundary percentages ARE real: every delivery in the log says what it
 * was, so those are counted rather than estimated.
 */
final class PlayerFormService
{
    /** How many recent innings a form card shows. */
    private const INNINGS = 5;

    /** How far back to look for them. A player with a long gap has a short form line. */
    private const MATCH_WINDOW = 25;

    private const CACHE_MINUTES = 10;

    /**
     * @return array{
     *   batting: array<string,mixed>|null,
     *   bowling: array<string,mixed>|null
     * }
     */
    public function forPlayer(string $playerId): array
    {
        $id = trim($playerId);
        if ($id === '' || strtolower($id) === 'null') {
            return ['batting' => null, 'bowling' => null];
        }

        return Cache::remember(
            'player_form:' . $id,
            now()->addMinutes(self::CACHE_MINUTES),
            fn () => $this->build($id),
        );
    }

    /** @return array{batting: array<string,mixed>|null, bowling: array<string,mixed>|null} */
    private function build(string $id): array
    {
        $matches = LiveMatch::query()
            ->finished()
            ->where(function ($q) use ($id): void {
                $q->where('home_squad', 'like', '%"' . $id . '"%')
                  ->orWhere('away_squad', 'like', '%"' . $id . '"%');
            })
            ->orderByRaw('COALESCE(completed_at, updated_at) DESC')
            ->limit(self::MATCH_WINDOW)
            ->get();

        $batting = [];
        $bowling = [];
        // Every dismissal in the window, not just the last five innings: five is too few
        // to say anything about how a batter gets out.
        $howOut = [];
        $battedInnings = 0;
        $stands = [];
        // The player's own line in each match of the window, keyed by match id, for the
        // profile's match history: what they did, next to the scoreboard.
        $lines = [];

        foreach ($matches as $match) {
            $opponent = $this->opponentLabel($match);
            $played = optional($match->completed_at ?? $match->updated_at)->format('d/m/y') ?? '';

            $names = [];
            foreach (array_merge((array) $match->home_squad, (array) $match->away_squad) as $m) {
                if (is_array($m) && ($m['id'] ?? '') !== '') {
                    $names[(string) $m['id']] = (string) ($m['name'] ?? '');
                }
            }
            foreach ($this->replay($match, $id) as $line) {
                foreach ($line['stands'] as $st) {
                    $stands[] = $st + [
                        'partnerName' => $names[$st['partner']] ?? '',
                        'matchId' => (int) $match->id,
                        'match' => $opponent,
                        'date' => $played,
                    ];
                }
                $mid = (string) $match->id;
                if ($line['batted']) {
                    $b = $lines[$mid]['bat'] ?? ['runs' => 0, 'balls' => 0, 'fours' => 0, 'sixes' => 0, 'notOut' => true];
                    $lines[$mid]['bat'] = [
                        'runs' => $b['runs'] + $line['runs'],
                        'balls' => $b['balls'] + $line['balls'],
                        'fours' => $b['fours'] + $line['fours'],
                        'sixes' => $b['sixes'] + $line['sixes'],
                        'notOut' => ! $line['out'],
                    ];
                }
                if ($line['bowled']) {
                    $w = $lines[$mid]['bowl'] ?? ['balls' => 0, 'runs' => 0, 'wickets' => 0];
                    $w = ['balls' => $w['balls'] + $line['ballsBowled'], 'runs' => $w['runs'] + $line['conceded'], 'wickets' => $w['wickets'] + $line['wickets']];
                    $w['overs'] = $this->oversText($w['balls']);
                    $lines[$mid]['bowl'] = $w;
                }
                if ($line['batted']) {
                    $battedInnings++;
                    if ($line['out']) {
                        $howOut[] = $line['how'];
                    }
                    $batting[] = [
                        'runs' => $line['runs'],
                        'balls' => $line['balls'],
                        'notOut' => ! $line['out'],
                        'fours' => $line['fours'],
                        'sixes' => $line['sixes'],
                        'match' => $opponent,
                        'date' => $played,
                    ];
                }
                if ($line['bowled']) {
                    $bowling[] = [
                        'overs' => $this->oversText($line['ballsBowled']),
                        'maidens' => $line['maidens'],
                        'runs' => $line['conceded'],
                        'wickets' => $line['wickets'],
                        'dots' => $line['dots'],
                        'legalBalls' => $line['ballsBowled'],
                        'boundariesConceded' => $line['boundariesConceded'],
                        'match' => $opponent,
                        'date' => $played,
                    ];
                }
            }
        }

        return [
            'batting' => $this->battingBlock(array_slice($batting, 0, self::INNINGS)),
            'bowling' => $this->bowlingBlock(array_slice($bowling, 0, self::INNINGS)),
            'dismissals' => $this->dismissalBlock($howOut, $battedInnings),
            'partnerships' => $this->partnershipBlock($stands),
            'matches' => $lines === [] ? null : $lines,
        ];
    }

    /**
     * Who the player bats with, and the stands they put on. Partners are other players'
     * ids from the squad, so each comes with their own name and face.
     *
     * @param  list<array<string,mixed>>  $stands
     * @return array<string,mixed>|null
     */
    private function partnershipBlock(array $stands): ?array
    {
        $stands = array_values(array_filter($stands, fn ($s) => $s['partner'] !== ''));
        if ($stands === []) {
            return null;
        }
        $ids = array_values(array_unique(array_column($stands, 'partner')));
        $people = User::query()->whereIn('player_id', $ids)
            ->get(['player_id', 'name', 'avatar', 'player_avatar'])->keyBy('player_id');
        $who = function (string $pid, string $fallback) use ($people): array {
            $u = $people->get($pid);

            return [
                'id' => $pid,
                'name' => (string) ($u?->name ?: ($fallback !== '' ? $fallback : $pid)),
                'avatar' => (string) ($u?->avatar ?? ''),
                'playerAvatar' => (string) ($u?->player_avatar ?? ''),
            ];
        };

        usort($stands, fn ($a, $b) => [$b['runs'], $a['balls']] <=> [$a['runs'], $b['balls']]);
        $best = [];
        foreach (array_slice($stands, 0, 3) as $st) {
            $best[] = [
                'partner' => $who($st['partner'], $st['partnerName']),
                'runs' => $st['runs'],
                'balls' => $st['balls'],
                'mine' => $st['mine'],
                'theirs' => $st['theirs'],
                'matchId' => $st['matchId'],
                'match' => $st['match'],
                'date' => $st['date'],
            ];
        }

        $by = [];
        foreach ($stands as $st) {
            $k = $st['partner'];
            $by[$k] ??= ['id' => $k, 'fallback' => $st['partnerName'], 'runs' => 0, 'balls' => 0, 'stands' => 0, 'best' => 0];
            $by[$k]['runs'] += $st['runs'];
            $by[$k]['balls'] += $st['balls'];
            $by[$k]['stands']++;
            $by[$k]['best'] = max($by[$k]['best'], $st['runs']);
        }
        usort($by, fn ($a, $b) => $b['runs'] <=> $a['runs']);
        $partners = [];
        foreach (array_slice($by, 0, 4) as $row) {
            $partners[] = [
                'partner' => $who($row['id'], $row['fallback']),
                'runs' => $row['runs'],
                'balls' => $row['balls'],
                'stands' => $row['stands'],
                'best' => $row['best'],
            ];
        }

        return [
            'stands' => count($stands),
            'runs' => array_sum(array_column($stands, 'runs')),
            'best' => $best,
            'partners' => $partners,
        ];
    }

    /**
     * How the player got out, counted off the scorer's own dismissal key. A wicket the
     * scorer recorded without saying how (every ball before the question was asked) is
     * counted as "Not recorded" rather than guessed into one of the others.
     *
     * @param  list<string>  $howOut  normalised dismissal keys, one per dismissal
     * @return array<string,mixed>|null
     */
    private function dismissalBlock(array $howOut, int $innings): ?array
    {
        if ($howOut === []) {
            return null;
        }
        $labels = [
            'bowled' => 'Bowled',
            'caught' => 'Caught',
            'lbw' => 'LBW',
            'runout' => 'Run out',
            'stumped' => 'Stumped',
            'hitwicket' => 'Hit wicket',
            'retired' => 'Retired out',
            'retiredout' => 'Retired out',
        ];
        $counts = [];
        foreach ($howOut as $how) {
            $label = $labels[$how] ?? ($how === '' ? 'Not recorded' : 'Other');
            $counts[$label] = ($counts[$label] ?? 0) + 1;
        }
        arsort($counts);
        $kinds = [];
        foreach ($counts as $label => $n) {
            $kinds[] = ['label' => $label, 'count' => $n];
        }

        return [
            'innings' => $innings,
            'outs' => count($howOut),
            'kinds' => $kinds,
        ];
    }

    /** @param list<array<string,mixed>> $innings */
    private function battingBlock(array $innings): ?array
    {
        if ($innings === []) {
            return null;
        }

        $runs = array_sum(array_column($innings, 'runs'));
        $balls = array_sum(array_column($innings, 'balls'));
        $notOuts = count(array_filter($innings, fn ($i) => $i['notOut']));
        $dismissals = count($innings) - $notOuts;

        return [
            'innings' => $innings,
            'totals' => [
                // Labelled the way a scorecard labels them, because that is what the
                // reader is comparing against.
                ['label' => 'R', 'value' => (string) $runs],
                ['label' => 'Avg', 'value' => $dismissals > 0
                    ? number_format($runs / $dismissals, 2, '.', '')
                    : '-'],
                ['label' => 'SR', 'value' => $balls > 0
                    ? number_format($runs * 100 / $balls, 2, '.', '')
                    : '-'],
                ['label' => 'NO', 'value' => (string) $notOuts],
            ],
        ];
    }

    /** @param list<array<string,mixed>> $spells */
    private function bowlingBlock(array $spells): ?array
    {
        if ($spells === []) {
            return null;
        }

        $runs = array_sum(array_column($spells, 'runs'));
        $wickets = array_sum(array_column($spells, 'wickets'));
        $balls = array_sum(array_column($spells, 'legalBalls'));
        $dots = array_sum(array_column($spells, 'dots'));
        $boundaries = array_sum(array_column($spells, 'boundariesConceded'));

        $efficiency = [];
        if ($balls > 0) {
            // Both counted off the ball log, not modelled. A dot is a delivery that
            // conceded nothing; a boundary is one that went for four or six.
            $efficiency[] = ['label' => 'Dot balls', 'value' => round($dots * 100 / $balls, 2) . '%'];
            $efficiency[] = ['label' => 'Boundary balls', 'value' => round($boundaries * 100 / $balls, 2) . '%'];
        }

        return [
            'innings' => $spells,
            'totals' => [
                ['label' => 'R', 'value' => (string) $runs],
                ['label' => 'W', 'value' => (string) $wickets],
                ['label' => 'SR', 'value' => $wickets > 0
                    ? number_format($balls / $wickets, 2, '.', '')
                    : '-'],
                ['label' => 'Eco', 'value' => $balls > 0
                    ? number_format($runs * 6 / $balls, 2, '.', '')
                    : '-'],
            ],
            'efficiency' => $efficiency,
        ];
    }

    /**
     * One match, replayed for one player.
     *
     * @return list<array<string,mixed>> one entry per innings the player appeared in
     */
    private function replay(LiveMatch $match, string $id): array
    {
        $actions = DB::table('match_actions')
            ->where('match_id', $match->id)
            ->orderBy('id')
            ->get();

        $out = [];
        $cur = null;
        $striker = '';
        $nonStriker = '';
        $bowler = '';
        $overCharged = 0;
        $overBowler = '';
        $legal = 0;
        // The stand this player is in right now: their partner, the runs the pair added
        // (extras included, as a scorecard counts a partnership) and who made them.
        $stand = null;
        $closeStand = function () use (&$stand, &$cur): void {
            if ($stand !== null && $cur !== null && ($stand['runs'] > 0 || $stand['balls'] > 0)) {
                $cur['stands'][] = $stand;
            }
            $stand = null;
        };

        $blank = fn () => [
            'batted' => false, 'runs' => 0, 'balls' => 0, 'fours' => 0, 'sixes' => 0, 'out' => false, 'how' => '',
            'bowled' => false, 'ballsBowled' => 0, 'conceded' => 0, 'wickets' => 0,
            'dots' => 0, 'maidens' => 0, 'boundariesConceded' => 0, 'stands' => [],
        ];

        foreach ($actions as $action) {
            $type = (string) $action->action_type;
            $p = json_decode((string) $action->payload, true) ?: [];

            if ($type === 'start') {
                $closeStand();
                if ($cur !== null && ($cur['batted'] || $cur['bowled'] || $cur['stands'] !== [])) {
                    $out[] = $cur;
                }
                $cur = $blank();
                $striker = self::clean($p['striker_id'] ?? null);
                $nonStriker = self::clean($p['non_striker_id'] ?? null);
                $bowler = self::clean($p['bowler_id'] ?? null);
                $overBowler = $bowler;
                $overCharged = 0;
                $legal = 0;
                continue;
            }
            if ($cur === null) {
                continue;
            }
            if ($type === 'change_bowler') {
                $bowler = self::clean($p['bowler_id'] ?? null);
                if ($overBowler === '') {
                    $overBowler = $bowler;
                }
                continue;
            }
            if ($type === 'swap_strike') {
                [$striker, $nonStriker] = [$nonStriker, $striker];
                continue;
            }
            if ($type === 'change_batsman') {
                if (($p['role'] ?? 'striker') === 'striker') {
                    $striker = self::clean($p['id'] ?? null);
                } else {
                    $nonStriker = self::clean($p['id'] ?? null);
                }
                continue;
            }

            $offBat = 0;
            $extras = 0;
            $isLegal = true;
            $wicket = false;
            switch ($type) {
                case 'runs':   $offBat = (int) ($p['value'] ?? 0); break;
                case 'wide':   $isLegal = \App\Support\CricketRules::isLegal('wide', $p); $extras = (int) ($p['value'] ?? 1); break;
                case 'noball': $isLegal = \App\Support\CricketRules::isLegal('noball', $p); $offBat = (int) ($p['runs_off_bat'] ?? 0); $extras = \App\Support\CricketRules::penalty('noball', $p); break;
                case 'bye':
                case 'legbye': $extras = (int) ($p['value'] ?? 1); break;
                case 'wicket': $wicket = true; $offBat = \App\Support\CricketRules::wicketRuns($p); break;
                default: continue 2;
            }

            // ── Partnership ── whenever the player is at the crease with someone.
            $partner = $striker === $id ? $nonStriker : ($nonStriker === $id ? $striker : null);
            if ($partner === null || $partner === '') {
                $closeStand();
            } elseif ($stand === null || $stand['partner'] !== $partner) {
                $closeStand();
                $stand = ['partner' => $partner, 'runs' => 0, 'balls' => 0, 'mine' => 0, 'theirs' => 0];
            }
            if ($stand !== null) {
                $stand['runs'] += $offBat + $extras;
                if ($isLegal) {
                    $stand['balls']++;
                }
                if ($type !== 'wide') {
                    if ($striker === $id) {
                        $stand['mine'] += $offBat;
                    } else {
                        $stand['theirs'] += $offBat;
                    }
                }
            }

            // ── With the bat ──
            if ($striker === $id && $type !== 'wide') {
                $cur['batted'] = true;
                $cur['runs'] += $offBat;
                $cur['balls']++;
                if ($type === 'runs' && $offBat === 4) $cur['fours']++;
                if ($type === 'runs' && $offBat === 6) $cur['sixes']++;
            }

            // ── With the ball ──
            if ($bowler === $id) {
                $cur['bowled'] = true;
                if ($type !== 'bye' && $type !== 'legbye') {
                    $cur['conceded'] += $offBat + $extras;
                }
                if ($isLegal) {
                    $cur['ballsBowled']++;
                    if ($offBat + $extras === 0) {
                        $cur['dots']++;
                    }
                }
                if ($offBat === 4 || $offBat === 6) {
                    $cur['boundariesConceded']++;
                }
                if ($wicket) {
                    $cur['wickets']++;
                }
            }
            if ($bowler !== '' && $type !== 'bye' && $type !== 'legbye') {
                $overCharged += $offBat + $extras;
            }

            // Strike rotation, then the wicket — the scorecard's order: `out_role` names
            // the end after any crossing on runs completed before a run-out.
            $swap = \App\Support\CricketRules::runsRun($type, $offBat, $extras, $p);
            if ($swap % 2 === 1) {
                [$striker, $nonStriker] = [$nonStriker, $striker];
            }
            if ($wicket) {
                $closeStand();
                $incoming = self::clean($p['new_batsman_id'] ?? null);
                if (CricketRules::nonStrikerOut($p)) {
                    if ($nonStriker === $id && CricketRules::countsAsWicket($p)) {
                        $cur['out'] = true;
                        $cur['how'] = CricketRules::dismissal($p);
                    }
                    $nonStriker = $incoming;
                } else {
                    if ($striker === $id && CricketRules::countsAsWicket($p)) {
                        $cur['out'] = true;
                        $cur['how'] = CricketRules::dismissal($p);
                    }
                    $striker = $incoming;
                }
            }

            if ($isLegal) {
                $legal++;
                if ($legal % 6 === 0) {
                    if ($overCharged === 0 && $overBowler === $id) {
                        $cur['maidens']++;
                    }
                    // Ends change at the over.
                    [$striker, $nonStriker] = [$nonStriker, $striker];
                    $overCharged = 0;
                    $overBowler = '';
                }
            }
        }
        $closeStand();
        if ($cur !== null && ($cur['batted'] || $cur['bowled'] || $cur['stands'] !== [])) {
            $out[] = $cur;
        }

        return $out;
    }

    private function opponentLabel(LiveMatch $match): string
    {
        $home = trim((string) ($match->home_full ?: $match->home));
        $away = trim((string) ($match->away_full ?: $match->away));

        // Never trim() with ' vs' here: that strips letters, and "Lions" lost its last "s".
        return implode(' vs ', array_filter([$home, $away], fn ($side) => $side !== ''));
    }

    private function oversText(int $balls): string
    {
        return intdiv($balls, 6) . '.' . ($balls % 6);
    }

    private static function clean($value): string
    {
        $s = trim((string) ($value ?? ''));

        return ($s === '' || strtolower($s) === 'null') ? '' : $s;
    }

    /** The role line under a player's name, from their profile. Blank when unset. */
    public function styleLine(string $playerId): array
    {
        $user = User::where('player_id', $playerId)->first();
        if ($user === null) {
            return ['batting' => '', 'bowling' => ''];
        }

        return [
            'batting' => trim((string) ($user->batting_style ?? '')),
            'bowling' => trim((string) ($user->bowling_style ?? '')),
        ];
    }
}
