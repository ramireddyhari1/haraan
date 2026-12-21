<?php

declare(strict_types=1);

namespace App\Support;

/**
 * The dismissal rules cricket's three readers must agree on: the live board
 * (MatchesController::applyAction), the scorecard (LiveMatchController::buildInningsCards)
 * and the career replay (CareerBattingService). Before this they each assumed every wicket
 * belonged to the bowler and to the striker, so a run-out padded the bowler's figures and a
 * non-striker run out at the bowler's end recorded the wrong batter as out.
 */
final class CricketRules
{
    /** Normalise the scorer's dismissal key: "Run out", "run_out", "runout" → "runout". */
    public static function dismissal(array $payload): string
    {
        $how = strtolower(trim((string) ($payload['dismissal'] ?? $payload['wicket_type'] ?? '')));

        return str_replace([' ', '_', '-'], '', $how);
    }

    /**
     * Does the bowler get the wicket? Bowled, caught, LBW, stumped and hit wicket do. A
     * run-out, a retirement, obstruction, handling and timed out never do. An unrecorded
     * dismissal (every ball scored before the scorer asked) keeps the old credit — history
     * is not rewritten on a guess.
     */
    public static function bowlerCredited(array $payload): bool
    {
        return ! in_array(self::dismissal($payload), [
            'runout', 'retiredhurt', 'retired', 'retiredout', 'obstructingthefield',
            'obstructing', 'timedout', 'handledtheball', 'handled',
        ], true);
    }

    /** A batter who retires hurt is not out and does not count against the side. */
    public static function countsAsWicket(array $payload): bool
    {
        return self::dismissal($payload) !== 'retiredhurt';
    }

    /**
     * Which batter is out: the striker, unless the scorer marked the non-striker (a run-out at
     * the bowler's end). Only a run-out can remove the non-striker.
     */
    public static function nonStrikerOut(array $payload): bool
    {
        $role = strtolower(str_replace(['-', ' '], '_', trim((string) ($payload['out_role'] ?? ''))));

        return self::dismissal($payload) === 'runout' && in_array($role, ['non_striker', 'nonstriker'], true);
    }

    /**
     * "Last man stands" (gully cricket): the side is down to one batter and the scorer chose
     * to let them bat on alone rather than close the innings. That wicket carries
     * `last_man: true` and names the SURVIVOR as `new_batsman_id`, so every replay puts the
     * same player at both ends: a strike swap swaps them with themself, and every run and
     * ball lands on their one line without any replay having to know about this rule.
     */
    public static function lastMan(array $payload): bool
    {
        return filter_var($payload['last_man'] ?? false, FILTER_VALIDATE_BOOLEAN);
    }

    /**
     * Runs the batters actually ran on a delivery: the count that decides whether they
     * crossed and the strike changes. A wide's `value` includes the 1-run penalty, so
     * "WD+1" (value 2) is one run and swaps ends. A wide to the boundary (value 5) is
     * four, so it doesn't. Byes and leg byes swap on their own count, and everything
     * else on the runs off the bat. Every replay and the live scorer read this, so they
     * agree on who is on strike.
     */
    public static function runsRun(string $type, int $runsOffBat, int $extras, array $payload = []): int
    {
        return match ($type) {
            'wide' => max(0, $extras - self::penalty('wide', $payload)),
            'bye', 'legbye' => $extras,
            default => $runsOffBat,
        };
    }

    /**
     * Runs the batters completed before a run-out ("ran one, out going for the second").
     * They are runs off the bat, credited to the striker and charged to the bowler, and the
     * batters have crossed on an odd number — `out_role` names the end AFTER that crossing.
     * Only a run-out can carry runs; every other dismissal is 0.
     */
    public static function wicketRuns(array $payload): int
    {
        if (self::dismissal($payload) !== 'runout') {
            return 0;
        }

        return max(0, min(6, (int) ($payload['runs'] ?? 0)));
    }

    /** Scorebook text for a dismissal: "c Rahul b Arjun", "run out (Imran)", "b Arjun". */
    public static function dismissalText(array $payload, string $bowler, string $fielder = ''): string
    {
        $how = self::dismissal($payload);
        $b = trim($bowler);
        $f = trim($fielder);

        return match ($how) {
            'bowled' => $b !== '' ? "b {$b}" : 'bowled',
            'lbw' => 'lbw' . ($b !== '' ? " b {$b}" : ''),
            'caught' => match (true) {
                $f !== '' && $f === $b => "c & b {$b}",
                $f !== '' => "c {$f}" . ($b !== '' ? " b {$b}" : ''),
                default => $b !== '' ? "c b {$b}" : 'caught',
            },
            'runout' => $f !== '' ? "run out ({$f})" : 'run out',
            'stumped' => ($f !== '' ? "st {$f}" : 'st') . ($b !== '' ? " b {$b}" : ''),
            'hitwicket' => 'hit wicket' . ($b !== '' ? " b {$b}" : ''),
            'retiredhurt' => 'retired hurt',
            'retired', 'retiredout' => 'retired out',
            default => $b !== '' ? "b {$b}" : 'out',
        };
    }

    /**
     * Match rules a scorer can set for a gully game (wide and no-ball runs, whether either is
     * a legal ball). They are STAMPED on each delivery when it is bowled, as `penalty` and
     * `legal`, so changing a rule mid-match never rewrites a ball already scored, and every
     * replay below reads the ball, not the match's current settings. A ball with no stamp
     * is the standard rule: one run, bowled again.
     */
    public static function penalty(string $type, array $payload): int
    {
        if ($type !== 'wide' && $type !== 'noball') {
            return 0;
        }

        return array_key_exists('penalty', $payload)
            ? max(0, min(5, (int) $payload['penalty']))
            : 1;
    }

    /** Whether a delivery counts towards the over. Wides and no-balls don't, unless stamped `legal`. */
    public static function isLegal(string $type, array $payload): bool
    {
        if ($type !== 'wide' && $type !== 'noball') {
            return true;
        }

        return filter_var($payload['legal'] ?? false, FILTER_VALIDATE_BOOLEAN);
    }

    /** The match settings a scorer starts from: standard cricket, prompts as before. */
    public const DEFAULT_MATCH_RULES = [
        'wide_runs' => 1,
        'wide_legal' => false,
        'noball_runs' => 1,
        'noball_legal' => false,
        // The "where did it go" prompt on a dot ball, and on 1s/2s/3s. Boundaries always ask.
        'ww_dots' => false,
        'ww_runs' => false,
        // Ask which stroke a boundary was (only where the match's plan allows it at all).
        'shot_types' => true,
    ];

    /**
     * A match's settings (sport_state.cricket_rules) laid over the defaults, each value
     * clamped to its own type and range. Unknown keys are dropped.
     *
     * @param  array<string, mixed>|null  $stored
     * @return array<string, int|bool>
     */
    public static function matchRules(?array $stored): array
    {
        $out = self::DEFAULT_MATCH_RULES;
        foreach ((array) $stored as $key => $value) {
            if (! array_key_exists($key, $out)) {
                continue;
            }
            $out[$key] = is_bool(self::DEFAULT_MATCH_RULES[$key])
                ? filter_var($value, FILTER_VALIDATE_BOOLEAN)
                : max(0, min(5, (int) $value));
        }

        return $out;
    }
}
