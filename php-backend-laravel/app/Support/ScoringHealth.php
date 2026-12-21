<?php

declare(strict_types=1);

namespace App\Support;

use App\Http\Controllers\Api\LiveMatchController;
use App\Http\Controllers\Api\MatchesController;
use App\Models\AppSetting;
use App\Models\LiveMatch;
use Illuminate\Support\Facades\DB;
use Throwable;

/**
 * A standing check on live cricket scoring. Each run replays the recent matches' ball logs
 * and looks for the faults that reached real matches on 2026-12-15: a seven-ball over, the
 * same wicket logged twice (match 134 — a phantom all-out that finished a match still being
 * played), a board that disagrees with its own log, a scorecard whose lines don't add up to
 * its total, an innings started twice (match 76, "won by 10 wickets" after one run), and a
 * result line the scores contradict. What it finds is listed in /control → Scoring health.
 *
 * Settings and the last result live in app_settings (group "scoring_health").
 */
final class ScoringHealth
{
    public const GROUP = 'scoring_health';

    public const DAYS_DEFAULT = 3;

    public const DAYS_MAX = 90;

    /** Listed per run, at most. */
    public const MAX_ISSUES = 200;

    public const KINDS = [
        'long_over' => 'Over with more than 6 legal balls',
        'duplicate_wicket' => 'Same wicket logged twice',
        'board_mismatch' => 'Scoreboard disagrees with the ball log',
        'scorecard_sum' => 'Scorecard doesn\'t add up',
        'repeated_start' => 'Innings started twice',
        'result_mismatch' => 'Result contradicts the scores',
        'check_failed' => 'Match could not be checked',
    ];

    private const DELIVERIES = ['runs', 'wide', 'noball', 'bye', 'legbye', 'wicket'];

    /** @return array{enabled: bool, days: int, last_run_at: ?string, issues: list<array>, ignored: list<string>} */
    public static function settings(): array
    {
        $raw = AppSetting::group(self::GROUP);

        return [
            'enabled' => ($raw['scoring_health_enabled'] ?? '1') === '1',
            'days' => self::days($raw['scoring_health_days'] ?? null),
            'last_run_at' => $raw['scoring_health_last_run_at'] ?? null,
            'issues' => json_decode((string) ($raw['scoring_health_issues'] ?? '[]'), true) ?: [],
            'ignored' => json_decode((string) ($raw['scoring_health_ignored'] ?? '[]'), true) ?: [],
        ];
    }

    public static function save(bool $enabled, int|float|string|null $days): void
    {
        AppSetting::set('scoring_health_enabled', $enabled ? '1' : '0', self::GROUP);
        AppSetting::set('scoring_health_days', (string) self::days($days), self::GROUP);
    }

    /** Hide one finding (match + kind) from the list for good, e.g. old test data. */
    public static function ignore(int $matchId, string $kind): void
    {
        $s = self::settings();
        $key = $matchId.':'.$kind;
        if (! in_array($key, $s['ignored'], true)) {
            $s['ignored'][] = $key;
        }
        AppSetting::set('scoring_health_ignored', json_encode(array_values($s['ignored'])), self::GROUP);
        $left = array_values(array_filter($s['issues'], fn ($i) => ($i['match_id'].':'.$i['kind']) !== $key));
        AppSetting::set('scoring_health_issues', json_encode($left), self::GROUP);
    }

    /** Open findings, for the /control menu badge. */
    public static function openCount(): int
    {
        return count(self::settings()['issues']);
    }

    /**
     * Check every cricket match changed in the last [days] days and store what is wrong.
     *
     * @return list<array{match_id: int, title: string, kind: string, detail: string}>
     */
    public static function run(?int $days = null): array
    {
        $s = self::settings();
        $days = self::days($days ?? $s['days']);
        $ignored = array_flip($s['ignored']);

        $ids = DB::table('match_actions')
            ->where('created_at', '>=', now()->subDays($days))
            ->distinct()->pluck('match_id');

        $issues = [];
        foreach (LiveMatch::query()->whereIn('id', $ids)->orderByDesc('id')->get() as $m) {
            if (strtolower((string) ($m->sport ?: 'cricket')) !== 'cricket') {
                continue;
            }
            foreach (self::check($m) as [$kind, $detail]) {
                if (isset($ignored[$m->id.':'.$kind])) {
                    continue;
                }
                $issues[] = [
                    'match_id' => (int) $m->id,
                    'title' => trim((string) (($m->home_full ?: $m->home).' v '.($m->away_full ?: $m->away))),
                    'status' => (string) $m->status,
                    'kind' => $kind,
                    'detail' => $detail,
                ];
                if (count($issues) >= self::MAX_ISSUES) {
                    break 2;
                }
            }
        }

        AppSetting::set('scoring_health_issues', json_encode($issues), self::GROUP);
        AppSetting::set('scoring_health_last_run_at', now()->toIso8601String(), self::GROUP);

        return $issues;
    }

    /** @return list<array{0: string, 1: string}> [kind, detail] for one cricket match. */
    public static function check(LiveMatch $m): array
    {
        $out = [];
        try {
            $actions = DB::table('match_actions')->where('match_id', $m->id)->orderBy('id')->get();
            if ($actions->isEmpty()) {
                return [];
            }

            // A seven-ball over in the board as saved.
            foreach ((array) $m->over_summary as $o) {
                // The over's own count when it has one: a match rule can make a wide legal.
                $legal = array_key_exists('legal', (array) $o)
                    ? (int) $o['legal']
                    : count(array_filter((array) ($o['balls'] ?? []), fn ($b) => ! preg_match('/^(WD|NB)/i', (string) $b)));
                if ($legal > 6) {
                    $out[] = ['long_over', 'Over '.($o['over'] ?? '?').' has '.$legal.' legal balls: '.implode(', ', (array) $o['balls'])];
                }
            }

            // The same incoming batter twice in one innings = the same wicket logged twice.
            $seen = [];
            $lastStart = null;
            $deliverySinceStart = false;
            foreach ($actions as $a) {
                $p = json_decode((string) $a->payload, true) ?: [];
                if ($a->action_type === 'start') {
                    $side = (int) ($p['batting_team'] ?? 1);
                    if ($lastStart !== null && $lastStart === $side && ! $deliverySinceStart) {
                        $out[] = ['repeated_start', "Innings started again (row {$a->id}) before a ball was bowled"];
                    }
                    $lastStart = $side;
                    $deliverySinceStart = false;

                    continue;
                }
                if (in_array($a->action_type, self::DELIVERIES, true)) {
                    $deliverySinceStart = true;
                }
                // A batter swapped out before facing (wrong one picked) may walk in again at
                // the next wicket — match 121 — so a replacement clears what was seen.
                if ($a->action_type === 'change_batsman') {
                    $seen = [];
                }
                if ($a->action_type === 'wicket' && ! CricketRules::lastMan($p)) {
                    $in = trim((string) ($p['new_batsman_id'] ?? ''));
                    if ($in !== '') {
                        $k = $a->innings.'|'.$in;
                        if (isset($seen[$k])) {
                            $out[] = ['duplicate_wicket', "Rows {$seen[$k]} and {$a->id} both bring in {$in} (innings {$a->innings})"];
                        }
                        $seen[$k] = $a->id;
                    }
                }
            }

            // The saved board against a fresh replay of its own log.
            $r = $m->replicate();
            $r->status = 'Scheduled';
            $r->home_score = 0;
            $r->away_score = 0;
            $r->overs = '0.0';
            $r->crr = '0.00';
            $r->batters = [];
            $r->bowler = [];
            $r->over_summary = [];
            foreach ($actions as $a) {
                MatchesController::applyAction($r, (string) $a->action_type, json_decode((string) $a->payload, true) ?: []);
            }
            if ((int) $m->home_score !== (int) $r->home_score || (int) $m->away_score !== (int) $r->away_score || (string) $m->overs !== (string) $r->overs) {
                $out[] = ['board_mismatch', "Saved {$m->home_score}-{$m->away_score} ({$m->overs} ov), ball log gives {$r->home_score}-{$r->away_score} ({$r->overs} ov)"];
            }

            // What viewers see: the replayed scorecards.
            $cards = app(LiveMatchController::class)->detailPayload($m)['inningsCards'] ?? [];
            foreach ($cards as $c) {
                $n = (int) ($c['number'] ?? 0);
                $bat = array_sum(array_map(fn ($b) => (int) ($b['runs'] ?? 0), $c['batters'] ?? []));
                $ext = (int) ($c['extras']['total'] ?? 0);
                if ($bat + $ext !== (int) $c['runs']) {
                    $out[] = ['scorecard_sum', "Innings {$n}: batters {$bat} + extras {$ext} ≠ total {$c['runs']}"];
                }
                $outs = count(array_filter($c['batters'] ?? [], fn ($b) => ! empty($b['out'])));
                if ($outs !== (int) $c['wickets']) {
                    $out[] = ['scorecard_sum', "Innings {$n}: {$outs} batters out but {$c['wickets']} wickets"];
                }
            }

            $st = (string) $m->status;
            if (count($cards) >= 2) {
                [$first, $chase] = [$cards[0], $cards[1]];
                if ((int) ($first['battingTeam'] ?? 0) === (int) ($chase['battingTeam'] ?? -1)) {
                    $out[] = ['result_mismatch', "Both innings were batted by the same side ({$first['battingName']}) — the result line came from a fake chase"];
                }
                if (preg_match('/won by (\d+) runs?/', $st, $mm) && (int) $first['runs'] - (int) $chase['runs'] !== (int) $mm[1]) {
                    $out[] = ['result_mismatch', "“{$st}” but the innings were {$first['runs']} and {$chase['runs']}"];
                }
                if (preg_match('/won by \d+ wickets?/', $st) && (int) $chase['runs'] <= (int) $first['runs']) {
                    $out[] = ['result_mismatch', "“{$st}” but the chase made {$chase['runs']} of {$first['runs']}"];
                }
            } elseif (preg_match('/won by \d+ (runs?|wickets?)/', $st)) {
                $out[] = ['result_mismatch', "“{$st}” but only one innings was scored"];
            }
        } catch (Throwable $e) {
            $out[] = ['check_failed', substr($e->getMessage(), 0, 200)];
        }

        return $out;
    }

    private static function days(int|float|string|null $v): int
    {
        $n = (int) ($v ?? self::DAYS_DEFAULT);

        return $n < 1 ? self::DAYS_DEFAULT : min($n, self::DAYS_MAX);
    }
}
