<?php

declare(strict_types=1);

namespace App\Services\Tournaments;

use App\Http\Controllers\Api\LiveMatchController;
use App\Models\LiveMatch;
use App\Models\Tournament;
use App\Models\TournamentTeam;
use App\Models\User;
use App\Support\ActionboardXp;
use App\Support\MediaUrl;
use Illuminate\Support\Facades\Cache;

/**
 * Everything a tournament page shows beyond its announcement: the teams entered, the
 * fixtures (real matches carrying `tournament_id`), and the points table read from their
 * results. Cricket only for now: a points table needs a sport's own idea of a result and a
 * run rate, and cricket is what is played in tournaments on Haraan today.
 */
final class TournamentBoard
{
    public const STAGES = [
        'league' => 'League',
        'round' => 'Round',
        'quarter_final' => 'Quarter-final',
        'semi_final' => 'Semi-final',
        'eliminator' => 'Eliminator',
        'qualifier' => 'Qualifier',
        'final' => 'Final',
    ];

    /** Structures that rank teams in a table before (or instead of) knockouts. */
    private const TABLE_STRUCTURES = ['league', 'league_knockout', 'groups_knockout'];

    public static function supportsFixtures(Tournament $t): bool
    {
        return strtolower((string) $t->sport) === 'cricket' && self::oversFor($t) > 0;
    }

    /** Overs a side, as every fixture is played; 0 when the format isn't over-limited. */
    public static function oversFor(Tournament $t): int
    {
        if ((int) $t->overs_per_innings > 0) {
            return (int) $t->overs_per_innings;
        }
        if ((int) $t->balls_per_innings > 0) {
            return (int) ceil(((int) $t->balls_per_innings) / 6);
        }

        return 0;
    }

    public static function hasTable(Tournament $t): bool
    {
        return in_array((string) $t->structure, self::TABLE_STRUCTURES, true);
    }

    /**
     * Every pairing once (circle method), round by round, so no team plays twice in a row
     * while others wait. With an odd count one team sits out each round.
     *
     * @param  array<int, TournamentTeam>  $teams
     * @return array<int, array{0: TournamentTeam, 1: TournamentTeam}>
     */
    public static function roundRobin(array $teams): array
    {
        $list = array_values($teams);
        if (count($list) % 2 === 1) {
            $list[] = null;
        }
        $n = count($list);
        $pairs = [];
        for ($round = 0; $round < $n - 1; $round++) {
            for ($i = 0; $i < $n / 2; $i++) {
                $a = $list[$i];
                $b = $list[$n - 1 - $i];
                if ($a !== null && $b !== null) {
                    // Alternate who is listed first so nobody is always the "home" side.
                    $pairs[] = ($round % 2 === 0) ? [$a, $b] : [$b, $a];
                }
            }
            // Keep the first team fixed, rotate the rest one place.
            $fixed = array_shift($list);
            $last = array_pop($list);
            array_unshift($list, $last);
            array_unshift($list, $fixed);
        }

        return $pairs;
    }

    /** The stage a first knockout round is, by how many teams are in it. */
    public static function firstKnockoutStage(int $teams): string
    {
        return match (true) {
            $teams <= 2 => 'final',
            $teams <= 4 => 'semi_final',
            $teams <= 8 => 'quarter_final',
            default => 'round',
        };
    }

    /** A scheduled match between two of the tournament's teams, ready for its toss. */
    public static function createFixture(Tournament $t, TournamentTeam $home, TournamentTeam $away, string $stage, int $matchNo): LiveMatch
    {
        $overs = self::oversFor($t);
        $squad = static fn (TournamentTeam $team): array => self::squadOf($team, false);
        $bench = static fn (TournamentTeam $team): array => self::squadOf($team, true);
        $benchHome = $bench($home);
        $benchAway = $bench($away);

        return LiveMatch::query()->create([
            'title' => $home->name.' vs '.$away->name,
            'sport' => 'cricket',
            'sport_state' => array_filter([
                'format' => array_filter([
                    'kind' => 'cricket',
                    'overs' => $overs,
                    'ball' => $t->ball_type,
                    // A box-cricket tournament plays in the cage: the scorer draws it, and
                    // the match tags read box rules.
                    'ground' => strtolower((string) $t->match_format) === 'box' ? 'box' : null,
                ], static fn ($v) => $v !== null),
                'ball' => $t->ball_type,
                'bench' => ($benchHome !== [] || $benchAway !== []) ? ['home' => $benchHome, 'away' => $benchAway] : null,
            ], static fn ($v) => $v !== null),
            'home' => self::shortName($home->name),
            'away' => self::shortName($away->name),
            'home_full' => $home->name,
            'away_full' => $away->name,
            'home_emblem' => $home->emblem,
            'away_emblem' => $away->emblem,
            // Starts with the overs: the scorer reads a match's length from this label.
            'competition' => $overs.' Over Match',
            'venue' => $t->venue ?: ($t->city ?: 'Custom Match'),
            'status' => 'Scheduled',
            'time' => 'Scheduled',
            'home_score' => 0,
            'away_score' => 0,
            'overs' => '0.0',
            'crr' => '0.00',
            'batters' => [],
            'bowler' => [],
            'timeline' => [],
            'over_summary' => [],
            'home_squad' => $squad($home),
            'away_squad' => $squad($away),
            'user_id' => $t->user_id,
            'match_type' => 'tournament',
            'base_xp' => ActionboardXp::baseXpForType('tournament'),
            'trust_level' => 'low',
            'verification_status' => 'none',
            'is_ranked' => false,
            'is_private' => false,
            'join_code' => null,
            'open_to_join' => false,
            'slots_needed' => 0,
            'visibility' => LiveMatch::VIS_LOCAL,
            'district' => $t->district,
            'state' => $t->state,
            'latitude' => $t->latitude,
            'longitude' => $t->longitude,
            'tournament_id' => $t->id,
            'tournament_home_team_id' => $home->id,
            'tournament_away_team_id' => $away->id,
            'tournament_stage' => $stage,
            'tournament_match_no' => $matchNo,
        ]);
    }

    /** The squad as a match stores it — public for TournamentManager's squad edits. */
    public static function squadFor(TournamentTeam $team, bool $bench): array
    {
        return self::squadOf($team, $bench);
    }

    /** The squad as a match stores it: players on the field, or the bench. */
    private static function squadOf(TournamentTeam $team, bool $bench): array
    {
        $out = [];
        foreach ((array) $team->members as $m) {
            if (! is_array($m) || (bool) ($m['isBench'] ?? false) !== $bench) {
                continue;
            }
            $name = trim((string) ($m['name'] ?? ''));
            if ($name === '') {
                continue;
            }
            $entry = ['id' => ($m['id'] ?? null) ?: null, 'name' => $name];
            if (! empty($m['isCaptain'])) {
                $entry['isCaptain'] = true;
            }
            if (! empty($m['isViceCaptain'])) {
                $entry['isViceCaptain'] = true;
            }
            $out[] = $entry;
        }

        return $out;
    }

    /** "Kadapa Kings" → "KK"; one word → its first three letters. Same rule as Create Match. */
    public static function shortName(string $name): string
    {
        $words = preg_split('/\s+/', trim($name)) ?: [];
        if (count($words) >= 2) {
            $initials = '';
            foreach ($words as $w) {
                $c = preg_replace('/[^a-zA-Z0-9]/', '', $w);
                if ($c !== '') {
                    $initials .= strtoupper($c[0]);
                }
                if (strlen($initials) >= 3) {
                    break;
                }
            }
            if ($initials !== '') {
                return $initials;
            }
        }
        $clean = (string) preg_replace('/[^a-zA-Z0-9]/', '', $name);

        return strtoupper(substr($clean !== '' ? $clean : $name, 0, 3));
    }

    /** @return \Illuminate\Support\Collection<int, LiveMatch> */
    public static function fixtures(Tournament $t)
    {
        return LiveMatch::query()
            ->where('tournament_id', $t->id)
            ->orderBy('tournament_match_no')
            ->orderBy('id')
            ->get();
    }

    public static function nextMatchNo(Tournament $t): int
    {
        return (int) LiveMatch::query()->where('tournament_id', $t->id)->max('tournament_match_no') + 1;
    }

    /**
     * What a fixture's result means for the table.
     *
     * @return array{state: string, winner: ?int, home: ?array{runs:int,wickets:int,balls:int,allOut:bool}, away: ?array{runs:int,wickets:int,balls:int,allOut:bool}}
     *   state: scheduled | live | won | tied | no_result; winner: the winning team's id.
     */
    public static function outcome(LiveMatch $m): array
    {
        $status = strtolower(trim((string) $m->status));
        $sides = self::sideTotals($m);
        $base = ['winner' => null] + $sides;

        if (! $m->scoringLocked()) {
            return ['state' => $status === 'scheduled' ? 'scheduled' : 'live'] + $base;
        }
        if ($status === 'abandoned' || str_contains($status, 'no result')) {
            return ['state' => 'no_result'] + $base;
        }
        if (str_contains($status, 'tied')) {
            return ['state' => 'tied'] + $base;
        }

        // The result line names the winner ("Kadapa Kings won by 12 runs", "… won · ended
        // early"); the runs decide only when it doesn't.
        $homeId = (int) $m->tournament_home_team_id;
        $awayId = (int) $m->tournament_away_team_id;
        foreach ([[$m->home_full, $homeId], [$m->away_full, $awayId], [$m->home, $homeId], [$m->away, $awayId]] as [$name, $id]) {
            $name = strtolower(trim((string) $name));
            if ($name !== '' && str_starts_with($status, $name.' won')) {
                return ['state' => 'won', 'winner' => $id] + $sides;
            }
        }
        $h = $sides['home']['runs'] ?? (int) $m->home_score;
        $a = $sides['away']['runs'] ?? (int) $m->away_score;
        if ($h === $a) {
            return ['state' => 'tied'] + $base;
        }

        return ['state' => 'won', 'winner' => $h > $a ? $homeId : $awayId] + $sides;
    }

    /**
     * Each side's runs, wickets and legal balls, from the ball-log scorecard.
     *
     * @return array{home: ?array{runs:int,wickets:int,balls:int,allOut:bool}, away: ?array{runs:int,wickets:int,balls:int,allOut:bool}}
     */
    private static function sideTotals(LiveMatch $m): array
    {
        if (strtolower((string) $m->status) === 'scheduled') {
            return ['home' => null, 'away' => null];
        }
        $cards = self::cards($m);
        $out = ['home' => null, 'away' => null];
        foreach ($cards as $card) {
            $side = ((int) ($card['battingTeam'] ?? 1)) === 2 ? 'away' : 'home';
            $squad = $side === 'home' ? (array) $m->home_squad : (array) $m->away_squad;
            $allOutAt = count($squad) >= 2 ? max(1, min(10, count($squad) - 1)) : 10;
            [$o, $b] = array_pad(explode('.', (string) ($card['overs'] ?? '0.0')), 2, '0');
            $prev = $out[$side] ?? ['runs' => 0, 'wickets' => 0, 'balls' => 0, 'allOut' => false];
            $wickets = (int) ($card['wickets'] ?? 0);
            $out[$side] = [
                'runs' => $prev['runs'] + (int) ($card['runs'] ?? 0),
                'wickets' => $prev['wickets'] + $wickets,
                'balls' => $prev['balls'] + ((int) $o) * 6 + (int) $b,
                'allOut' => $prev['allOut'] || $wickets >= $allOutAt,
            ];
        }

        return $out;
    }

    /** The ball-log scorecards, cached against the match's last change. */
    private static function cards(LiveMatch $m): array
    {
        if (strtolower((string) $m->status) === 'scheduled') {
            return [];
        }
        $key = 'tournament-cards:'.$m->id.':'.($m->updated_at?->timestamp ?? 0);

        return Cache::remember($key, now()->addDay(), static fn (): array => app(LiveMatchController::class)->inningsCardsFor($m));
    }

    /**
     * Leaders across every game played so far: runs, wickets, sixes. Players are told apart
     * by team and name, the only identity a scorecard keeps.
     *
     * @param  \Illuminate\Support\Collection<int, LiveMatch>  $fixtures
     * @return array{runs: array<int, array<string, mixed>>, wickets: array<int, array<string, mixed>>, sixes: array<int, array<string, mixed>>}
     */
    public static function stats($fixtures, $teamsById): array
    {
        $bat = [];
        $bowl = [];
        foreach ($fixtures as $m) {
            $sides = [1 => (int) $m->tournament_home_team_id, 2 => (int) $m->tournament_away_team_id];
            $seenBat = [];
            $seenBowl = [];
            foreach (self::cards($m) as $card) {
                $battingNo = ((int) ($card['battingTeam'] ?? 1)) === 2 ? 2 : 1;
                $batTeam = $sides[$battingNo];
                $bowlTeam = $sides[3 - $battingNo];
                foreach ((array) ($card['batters'] ?? []) as $b) {
                    $name = trim((string) ($b['name'] ?? ''));
                    if ($name === '') {
                        continue;
                    }
                    $k = $batTeam.'|'.mb_strtolower($name);
                    $row = $bat[$k] ?? ['name' => $name, 'team_id' => $batTeam, 'innings' => 0, 'runs' => 0, 'balls' => 0, 'fours' => 0, 'sixes' => 0, 'outs' => 0, 'best' => -1, 'best_out' => true];
                    if (! isset($seenBat[$k])) {
                        $row['innings']++;
                        $seenBat[$k] = true;
                    }
                    $r = (int) ($b['runs'] ?? 0);
                    $row['runs'] += $r;
                    $row['balls'] += (int) ($b['balls'] ?? 0);
                    $row['fours'] += (int) ($b['fours'] ?? 0);
                    $row['sixes'] += (int) ($b['sixes'] ?? 0);
                    $row['outs'] += ! empty($b['out']) ? 1 : 0;
                    if ($r > $row['best']) {
                        $row['best'] = $r;
                        $row['best_out'] = ! empty($b['out']);
                    }
                    $bat[$k] = $row;
                }
                foreach ((array) ($card['bowlers'] ?? []) as $b) {
                    $name = trim((string) ($b['name'] ?? ''));
                    if ($name === '') {
                        continue;
                    }
                    $k = $bowlTeam.'|'.mb_strtolower($name);
                    $row = $bowl[$k] ?? ['name' => $name, 'team_id' => $bowlTeam, 'innings' => 0, 'wickets' => 0, 'runs' => 0, 'balls' => 0, 'best_w' => -1, 'best_r' => 0];
                    if (! isset($seenBowl[$k])) {
                        $row['innings']++;
                        $seenBowl[$k] = true;
                    }
                    $w = (int) ($b['wickets'] ?? 0);
                    $r = (int) ($b['runs'] ?? 0);
                    $row['wickets'] += $w;
                    $row['runs'] += $r;
                    $row['balls'] += (int) ($b['balls'] ?? 0);
                    if ($w > $row['best_w'] || ($w === $row['best_w'] && $r < $row['best_r'])) {
                        $row['best_w'] = $w;
                        $row['best_r'] = $r;
                    }
                    $bowl[$k] = $row;
                }
            }
        }

        $team = static function (int $id) use ($teamsById): array {
            $tt = $teamsById->get($id);

            return ['team_id' => (string) $id, 'team' => $tt ? self::shortName($tt->name) : '', 'emblem' => $tt?->emblem];
        };
        $batRow = static fn (array $r): array => ['name' => $r['name']] + $team($r['team_id']) + [
            'innings' => $r['innings'], 'runs' => $r['runs'], 'balls' => $r['balls'], 'fours' => $r['fours'], 'sixes' => $r['sixes'],
            'strike_rate' => $r['balls'] > 0 ? sprintf('%.1f', $r['runs'] * 100 / $r['balls']) : '-',
            'best' => $r['best'] < 0 ? '-' : $r['best'].($r['best_out'] ? '' : '*'),
        ];
        $runs = array_values(array_filter($bat, static fn ($r) => $r['runs'] > 0));
        usort($runs, static fn ($a, $b) => [$b['runs'], $a['balls'], $a['name']] <=> [$a['runs'], $b['balls'], $b['name']]);
        $sixes = array_values(array_filter($bat, static fn ($r) => $r['sixes'] > 0));
        usort($sixes, static fn ($a, $b) => [$b['sixes'], $b['runs'], $a['name']] <=> [$a['sixes'], $a['runs'], $b['name']]);
        $wkts = array_values(array_filter($bowl, static fn ($r) => $r['wickets'] > 0));
        usort($wkts, static fn ($a, $b) => [$b['wickets'], $a['runs'], $a['name']] <=> [$a['wickets'], $b['runs'], $b['name']]);

        return [
            'runs' => array_map($batRow, array_slice($runs, 0, 10)),
            'sixes' => array_map($batRow, array_slice($sixes, 0, 5)),
            'wickets' => array_map(static fn (array $r): array => ['name' => $r['name']] + $team($r['team_id']) + [
                'innings' => $r['innings'], 'wickets' => $r['wickets'], 'runs' => $r['runs'],
                'overs' => intdiv($r['balls'], 6).'.'.($r['balls'] % 6),
                'economy' => $r['balls'] > 0 ? sprintf('%.2f', $r['runs'] * 6 / $r['balls']) : '-',
                'best' => $r['best_w'].'/'.$r['best_r'],
            ], array_slice($wkts, 0, 10)),
        ];
    }

    /**
     * What comes after the games played so far: the knockout round to draw, or why it can't
     * be drawn yet, and the champion once there is one.
     *
     * Knockouts are followed by who is still in, not by round: a team is out once it loses a
     * knockout game. So byes (an odd number of teams) simply carry a team into the next round.
     *
     * @param  \Illuminate\Support\Collection<int, TournamentTeam>  $teams
     * @param  \Illuminate\Support\Collection<int, LiveMatch>  $fixtures
     * @param  array<int, array<string, mixed>>  $table  the points table, ranked
     * @return array{champion: ?TournamentTeam, next: ?array{stage: string, pairs: array<int, array{0: TournamentTeam, 1: TournamentTeam}>, bye: ?TournamentTeam}, note: ?string}
     */
    public static function progress(Tournament $t, $teams, $fixtures, array $table): array
    {
        $none = ['champion' => null, 'next' => null, 'note' => null];
        $byId = $teams->keyBy('id');
        if ($fixtures->isEmpty() || $teams->count() < 2) {
            return $none;
        }
        $structure = (string) $t->structure;
        $league = $fixtures->filter(fn (LiveMatch $m) => $m->tournament_stage === 'league');
        $knockout = $fixtures->filter(fn (LiveMatch $m) => $m->tournament_stage !== 'league');
        $done = static fn (LiveMatch $m): bool => in_array(self::outcome($m)['state'], ['won', 'tied', 'no_result'], true);

        if ($knockout->isEmpty()) {
            if (! self::hasTable($t) || $league->isEmpty()) {
                return $none;
            }
            $left = $league->reject($done)->count();
            if ($structure === 'league') {
                if ($left > 0) {
                    return $none;
                }

                return ['champion' => $byId->get((int) ($table[0]['team_id'] ?? 0)), 'next' => null, 'note' => null];
            }
            $size = $teams->count() >= 4 ? 4 : 2;
            $stage = self::firstKnockoutStage($size);
            if ($left > 0) {
                return ['note' => 'Finish the '.$left.' league '.($left === 1 ? 'game' : 'games').' left, then draw the '.self::roundName($stage).' from the table.'] + $none;
            }
            $top = array_values(array_filter(array_map(fn ($r) => $byId->get((int) $r['team_id']), array_slice($table, 0, $size))));
            if (count($top) < $size) {
                return $none;
            }
            $pairs = $size === 4 ? [[$top[0], $top[3]], [$top[1], $top[2]]] : [[$top[0], $top[1]]];

            return ['champion' => null, 'next' => ['stage' => $stage, 'pairs' => $pairs, 'bye' => null], 'note' => null];
        }

        // Knockouts under way.
        $entrants = $structure === 'knockout'
            ? $teams->pluck('id')->map(fn ($id) => (int) $id)->all()
            : $knockout->flatMap(fn (LiveMatch $m) => [(int) $m->tournament_home_team_id, (int) $m->tournament_away_team_id])->unique()->values()->all();
        $out = [];
        $lastWin = [];
        foreach ($knockout as $m) {
            $o = self::outcome($m);
            if (in_array($o['state'], ['scheduled', 'live'], true)) {
                return $none;
            }
            if ($o['state'] !== 'won') {
                return ['note' => 'A knockout game ended without a winner. Add the next game yourself with Add a game.'] + $none;
            }
            $h = (int) $m->tournament_home_team_id;
            $a = (int) $m->tournament_away_team_id;
            $out[$o['winner'] === $h ? $a : $h] = true;
            $lastWin[$o['winner']] = (int) $m->tournament_match_no;
        }
        $alive = array_values(array_filter($entrants, fn ($id) => ! isset($out[$id]) && $byId->has($id)));
        // Winners in the order their games were played, so game 1's winner meets game 2's;
        // a team that hasn't played a knockout yet (a bye) goes last.
        usort($alive, fn ($x, $y) => [$lastWin[$x] ?? PHP_INT_MAX, $x] <=> [$lastWin[$y] ?? PHP_INT_MAX, $y]);
        if (count($alive) === 1) {
            return ['champion' => $byId->get($alive[0]), 'next' => null, 'note' => null];
        }
        if (count($alive) < 1) {
            return $none;
        }
        $teamsAlive = array_map(fn ($id) => $byId->get($id), $alive);
        $bye = count($teamsAlive) % 2 === 1 ? array_pop($teamsAlive) : null;
        $pairs = [];
        for ($i = 0; $i + 1 < count($teamsAlive); $i += 2) {
            $pairs[] = [$teamsAlive[$i], $teamsAlive[$i + 1]];
        }

        return ['champion' => null, 'next' => ['stage' => self::firstKnockoutStage(count($alive)), 'pairs' => $pairs, 'bye' => $bye], 'note' => null];
    }

    /** "semi-finals", "final", "quarter-finals", "next round". */
    public static function roundName(string $stage): string
    {
        return match ($stage) {
            'final' => 'final',
            'semi_final' => 'semi-finals',
            'quarter_final' => 'quarter-finals',
            default => 'next round',
        };
    }

    /**
     * The league table: two points a win, one for a tie or no result, ranked by points, then
     * net run rate, then wins. NRR as cricket counts it: a side bowled out is charged its full
     * overs; matches without a result don't count towards it.
     *
     * @param  array<int, TournamentTeam>  $teams
     * @param  \Illuminate\Support\Collection<int, LiveMatch>  $fixtures
     * @return array<int, array<string, mixed>>
     */
    public static function pointsTable(Tournament $t, array $teams, $fixtures): array
    {
        $quotaBalls = self::oversFor($t) * 6;
        $rows = [];
        foreach ($teams as $team) {
            $rows[$team->id] = [
                'team_id' => (string) $team->id, 'name' => $team->name, 'short' => self::shortName($team->name),
                'emblem' => $team->emblem, 'logo' => $team->logo_path ? MediaUrl::resolve($team->logo_path) : null,
                'played' => 0, 'won' => 0, 'lost' => 0, 'tied' => 0, 'no_result' => 0, 'points' => 0,
                'for_runs' => 0, 'for_balls' => 0, 'against_runs' => 0, 'against_balls' => 0, 'form' => [],
            ];
        }

        foreach ($fixtures as $m) {
            if ($m->tournament_stage !== 'league') {
                continue;
            }
            $h = (int) $m->tournament_home_team_id;
            $a = (int) $m->tournament_away_team_id;
            if (! isset($rows[$h], $rows[$a])) {
                continue;
            }
            $o = self::outcome($m);
            if (! in_array($o['state'], ['won', 'tied', 'no_result'], true)) {
                continue;
            }
            foreach ([$h, $a] as $id) {
                $rows[$id]['played']++;
            }
            if ($o['state'] === 'won') {
                $loser = $o['winner'] === $h ? $a : $h;
                $rows[$o['winner']]['won']++;
                $rows[$o['winner']]['points'] += 2;
                $rows[$o['winner']]['form'][] = 'W';
                $rows[$loser]['lost']++;
                $rows[$loser]['form'][] = 'L';
            } else {
                $col = $o['state'] === 'tied' ? 'tied' : 'no_result';
                foreach ([$h, $a] as $id) {
                    $rows[$id][$col]++;
                    $rows[$id]['points'] += 1;
                    $rows[$id]['form'][] = $o['state'] === 'tied' ? 'T' : 'N';
                }
            }

            if ($o['state'] !== 'no_result' && $o['home'] !== null && $o['away'] !== null) {
                $faced = static fn (array $s): int => ($s['allOut'] && $quotaBalls > 0) ? $quotaBalls : $s['balls'];
                $rows[$h]['for_runs'] += $o['home']['runs'];
                $rows[$h]['for_balls'] += $faced($o['home']);
                $rows[$h]['against_runs'] += $o['away']['runs'];
                $rows[$h]['against_balls'] += $faced($o['away']);
                $rows[$a]['for_runs'] += $o['away']['runs'];
                $rows[$a]['for_balls'] += $faced($o['away']);
                $rows[$a]['against_runs'] += $o['home']['runs'];
                $rows[$a]['against_balls'] += $faced($o['home']);
            }
        }

        $out = [];
        foreach ($rows as $r) {
            $nrr = null;
            if ($r['for_balls'] > 0 && $r['against_balls'] > 0) {
                $nrr = $r['for_runs'] / ($r['for_balls'] / 6) - $r['against_runs'] / ($r['against_balls'] / 6);
            }
            $r['nrr_value'] = $nrr;
            $r['nrr'] = $nrr === null ? '-' : sprintf('%+.3f', $nrr);
            $r['form'] = array_slice($r['form'], -5);
            unset($r['for_runs'], $r['for_balls'], $r['against_runs'], $r['against_balls']);
            $out[] = $r;
        }
        usort($out, static fn ($x, $y) => [$y['points'], $y['nrr_value'] ?? -INF, $y['won'], $x['name']]
            <=> [$x['points'], $x['nrr_value'] ?? -INF, $x['won'], $y['name']]);
        foreach ($out as $i => &$r) {
            $r['position'] = $i + 1;
            unset($r['nrr_value']);
        }

        return $out;
    }

    /** "Match 7", or "Semi-final 2" when there is more than one of that stage. */
    private static function label(LiveMatch $m, array $stageCounts, array &$stageSeen): string
    {
        $stage = (string) $m->tournament_stage;
        if ($stage === 'league' || $stage === '') {
            return 'Match '.(int) $m->tournament_match_no;
        }
        $stageSeen[$stage] = ($stageSeen[$stage] ?? 0) + 1;
        $name = self::STAGES[$stage] ?? ucfirst($stage);

        return ($stageCounts[$stage] ?? 1) > 1 ? $name.' '.$stageSeen[$stage] : $name;
    }

    private static function scoreLine(?array $side): ?string
    {
        if ($side === null) {
            return null;
        }
        $overs = intdiv($side['balls'], 6).'.'.($side['balls'] % 6);

        return $side['runs'].'/'.$side['wickets'].' ('.$overs.')';
    }

    /**
     * The board the app draws: teams, fixtures, table. A host additionally gets each
     * fixture's squads, which the toss needs to start it.
     *
     * @return array<string, mixed>
     */
    public static function payload(Tournament $t, ?User $viewer): array
    {
        $mine = $viewer !== null && (int) $viewer->id === (int) $t->user_id;
        $teams = TournamentTeam::query()->where('tournament_id', $t->id)->orderBy('sort')->orderBy('id')->get();
        $byId = $teams->keyBy('id');
        $fixtures = self::fixtures($t);

        $stageCounts = [];
        foreach ($fixtures as $m) {
            $stageCounts[(string) $m->tournament_stage] = ($stageCounts[(string) $m->tournament_stage] ?? 0) + 1;
        }
        $stageSeen = [];
        $team = static function (?TournamentTeam $tt, LiveMatch $m, string $side): array {
            return [
                'team_id' => $tt ? (string) $tt->id : null,
                'name' => (string) ($side === 'home' ? ($m->home_full ?: $m->home) : ($m->away_full ?: $m->away)),
                'short' => (string) ($side === 'home' ? $m->home : $m->away),
                'emblem' => $side === 'home' ? $m->home_emblem : $m->away_emblem,
                'logo' => $tt?->logo_path ? MediaUrl::resolve($tt->logo_path) : null,
            ];
        };
        $squad = static fn ($raw): array => array_values(array_map(static fn ($p) => array_filter([
            'id' => is_array($p) ? ($p['id'] ?? null) : null,
            'name' => is_array($p) ? (string) ($p['name'] ?? '') : (string) $p,
            'isCaptain' => is_array($p) && ! empty($p['isCaptain']) ? true : null,
            'isViceCaptain' => is_array($p) && ! empty($p['isViceCaptain']) ? true : null,
        ], static fn ($v, $k) => $v !== null || $k === 'id', ARRAY_FILTER_USE_BOTH), array_filter((array) $raw)));

        $rows = [];
        foreach ($fixtures as $m) {
            $o = self::outcome($m);
            $row = [
                'match_id' => (string) $m->id,
                'label' => self::label($m, $stageCounts, $stageSeen),
                'stage' => (string) $m->tournament_stage,
                'stage_label' => self::STAGES[(string) $m->tournament_stage] ?? '',
                'state' => $o['state'],
                'status' => (string) $m->status,
                'home' => $team($byId->get((int) $m->tournament_home_team_id), $m, 'home') + ['score' => self::scoreLine($o['home'])],
                'away' => $team($byId->get((int) $m->tournament_away_team_id), $m, 'away') + ['score' => self::scoreLine($o['away'])],
                'winner_team_id' => $o['winner'] !== null ? (string) $o['winner'] : null,
                'scheduled_at' => $m->scheduled_at?->toIso8601String(),
                'venue' => (string) ($m->venue ?? ''),
            ];
            if ($mine && $o['state'] === 'scheduled') {
                $row['squad_a'] = $squad($m->home_squad);
                $row['squad_b'] = $squad($m->away_squad);
            }
            $rows[] = $row;
        }

        $supports = self::supportsFixtures($t);
        $table = self::hasTable($t) ? self::pointsTable($t, $teams->all(), $fixtures) : [];
        $progress = self::progress($t, $teams, $fixtures, $table);
        $brief = static fn (TournamentTeam $tt): array => [
            'team_id' => (string) $tt->id, 'name' => $tt->name, 'short' => self::shortName($tt->name),
            'emblem' => $tt->emblem, 'logo' => $tt->logo_path ? MediaUrl::resolve($tt->logo_path) : null,
        ];
        $next = $progress['next'];

        return [
            'can_manage' => $mine,
            'supports_fixtures' => $supports,
            'fixtures_note' => $supports ? null
                : (strtolower((string) $t->sport) === 'cricket'
                    ? 'Fixtures work for limited-overs formats for now.'
                    : 'Fixtures and the points table are for cricket tournaments for now.'),
            'has_table' => self::hasTable($t),
            'stages' => collect(self::STAGES)->map(fn ($label, $key) => ['key' => $key, 'label' => $label])->values()->all(),
            'teams' => $teams->map(fn (TournamentTeam $tt) => $tt->toApi() + [
                'emblem' => $tt->emblem,
                'short' => self::shortName($tt->name),
            ])->values()->all(),
            'fixtures' => $rows,
            'points_table' => $table,
            'champion' => $progress['champion'] ? $brief($progress['champion']) : null,
            // Only the host draws the next round; viewers just see the champion.
            'next_round' => ($mine && $next !== null) ? [
                'stage' => $next['stage'],
                'title' => 'Draw the '.self::roundName($next['stage']),
                'pairs' => array_map(fn ($p) => ['home' => $brief($p[0]), 'away' => $brief($p[1])], $next['pairs']),
                'bye' => $next['bye'] ? $brief($next['bye']) : null,
            ] : null,
            'next_round_note' => $mine ? $progress['note'] : null,
            'stats' => self::stats($fixtures->reject(fn (LiveMatch $m) => strtolower((string) $m->status) === 'scheduled'), $byId),
        ];
    }
}
