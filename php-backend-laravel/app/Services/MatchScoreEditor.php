<?php

declare(strict_types=1);

namespace App\Services;

use App\Events\MatchUpdated;
use App\Http\Controllers\Api\MatchesController;
use App\Models\AdminAction;
use App\Models\LiveMatch;
use App\Models\MatchEvent;
use App\Models\User;
use App\Support\CricketRules;
use App\Support\SportRules;
use Illuminate\Contracts\Cache\LockTimeoutException;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\DB;
use InvalidArgumentException;

/**
 * Haraan's score corrections from /control → Matches → Score (2026-12-18).
 *
 * A score is never typed in: cricket's board is replayed from the ball log (`match_actions`)
 * and every other sport's from its event log (`match_events`). So a correction edits the
 * log — change a ball, remove one, put a missed one back where it was bowled — and the
 * score, the result line, the scorecard, careers and the leaderboard all follow from the
 * same replay the scorer's own undo uses. A typed-in number would be wiped by the next
 * undo; a corrected log never is.
 *
 * Cricket edits hold the same per-match lock as the scorer's phone, so a ball arriving
 * mid-correction waits for it instead of being lost. Every change is in the admin log.
 */
final class MatchScoreEditor
{
    public const DELIVERIES = ['runs', 'wide', 'noball', 'bye', 'legbye', 'wicket'];

    /** What a delivery can be changed to, as the scorer's keypad names it. */
    public const DELIVERY_LABELS = [
        'runs' => 'Runs off the bat',
        'wide' => 'Wide',
        'noball' => 'No ball',
        'bye' => 'Byes',
        'legbye' => 'Leg byes',
        'wicket' => 'Wicket',
    ];

    public const DISMISSALS = [
        'bowled' => 'Bowled',
        'caught' => 'Caught',
        'lbw' => 'LBW',
        'runout' => 'Run out',
        'stumped' => 'Stumped',
        'hitwicket' => 'Hit wicket',
        'retiredhurt' => 'Retired hurt (not out)',
        'retiredout' => 'Retired out',
    ];

    /** Keys a delivery's payload carries; the rest (commentary, client data) is kept as it was. */
    private const DELIVERY_KEYS = ['value', 'runs_off_bat', 'dismissal', 'wicket_type', 'out_role', 'runs', 'new_batsman_id', 'fielder_id', 'last_man'];

    // ── Cricket: reading the log ────────────────────────────────────────────

    /**
     * The ball log as a scorebook: each row with where it fell (innings, over.ball), who
     * was facing and bowling, and the score after it — replayed in memory, nothing saved.
     *
     * @return list<array<string, mixed>>
     */
    public function cricketLog(LiveMatch $match): array
    {
        $sim = clone $match;
        foreach (['home_score' => 0, 'away_score' => 0, 'overs' => '0.0', 'crr' => '0.00', 'batters' => [], 'bowler' => [], 'over_summary' => [], 'timeline' => []] as $k => $v) {
            $sim->{$k} = $v;
        }

        $rows = [];
        $innings = 0;
        $legal = 0;
        $wickets = [];
        foreach (DB::table('match_actions')->where('match_id', $match->id)->orderBy('id')->get() as $act) {
            $payload = json_decode((string) $act->payload, true) ?: [];
            $type = (string) $act->action_type;
            if ($type === 'start') {
                $innings++;
                $legal = 0;
            }
            // Scorebook numbering: the sixth ball is 0.6, and a wide is numbered with the ball it preceded.
            $ballNo = intdiv($legal, 6).'.'.(($legal % 6) + 1);
            if (in_array($type, ['runs', 'bye', 'legbye', 'wicket'], true)) {
                $legal++;
            }
            $striker = (string) (($sim->batters[0]['name'] ?? '') ?: '');
            $bowler = (string) (($sim->bowler['name'] ?? '') ?: '');

            MatchesController::applyAction($sim, $type, $payload);

            if ($type === 'wicket' && CricketRules::countsAsWicket($payload)) {
                $wickets[$innings] = ($wickets[$innings] ?? 0) + 1;
            }
            $summary = is_array($sim->over_summary) ? $sim->over_summary : [];
            $batting = $summary === [] ? 'home' : (((array) end($summary))['batting'] ?? 'home');
            $runs = $batting === 'away' ? (int) $sim->away_score : (int) $sim->home_score;

            $rows[] = [
                'id' => (int) $act->id,
                'innings' => max(1, $innings),
                'type' => $type,
                'is_delivery' => in_array($type, self::DELIVERIES, true),
                'label' => $this->describe($match, $type, $payload),
                'ball' => in_array($type, self::DELIVERIES, true) ? $ballNo : null,
                'overs_after' => (string) $sim->overs,
                'striker' => $type === 'start' ? null : ($striker ?: null),
                'bowler' => $type === 'start' ? null : ($bowler ?: null),
                'batting' => $batting === 'away' ? ($match->away ?: 'Team 2') : ($match->home ?: 'Team 1'),
                'score_after' => $runs.'/'.($wickets[max(1, $innings)] ?? 0),
                'payload' => $payload,
                'by_admin' => ($payload['_admin'] ?? null) !== null,
                'at' => $act->created_at,
            ];
        }

        return $rows;
    }

    /** "4", "Wide +1", "W · caught (Rahul)", "Bowler → Arjun". */
    public function describe(LiveMatch $match, string $type, array $p): string
    {
        $name = fn ($id): string => $this->playerName($match, $id);

        return match ($type) {
            'start' => 'Innings starts · '.$name($p['striker_id'] ?? null).' & '.$name($p['non_striker_id'] ?? null).', '.$name($p['bowler_id'] ?? null).' to bowl',
            'runs' => ((int) ($p['value'] ?? 0)).' run'.(((int) ($p['value'] ?? 0)) === 1 ? '' : 's'),
            'wide' => 'Wide'.(((int) ($p['value'] ?? 1)) > 1 ? ' +'.(((int) $p['value']) - 1) : ''),
            'noball' => 'No ball'.(((int) ($p['runs_off_bat'] ?? 0)) > 0 ? ' +'.((int) $p['runs_off_bat']).' off the bat' : ''),
            'bye' => ((int) ($p['value'] ?? 1)).' bye'.(((int) ($p['value'] ?? 1)) === 1 ? '' : 's'),
            'legbye' => ((int) ($p['value'] ?? 1)).' leg bye'.(((int) ($p['value'] ?? 1)) === 1 ? '' : 's'),
            'wicket' => 'Wicket · '.(self::DISMISSALS[CricketRules::dismissal($p)] ?? 'out')
                .(CricketRules::wicketRuns($p) > 0 ? ' after '.CricketRules::wicketRuns($p).' run'.(CricketRules::wicketRuns($p) === 1 ? '' : 's') : '')
                .(CricketRules::nonStrikerOut($p) ? ' (non-striker)' : '')
                .(! empty($p['new_batsman_id']) ? ' · in: '.$name($p['new_batsman_id']) : ''),
            'change_bowler' => 'New bowler · '.$name($p['bowler_id'] ?? null),
            'change_batsman' => 'Batter changed · '.$name($p['id'] ?? null).' ('.(($p['role'] ?? 'striker') === 'striker' ? 'striker' : 'non-striker').')',
            'swap_strike' => 'Strike swapped by hand',
            default => ucfirst(str_replace('_', ' ', $type)),
        };
    }

    /** Both squads, for pickers: id => "Name (Team)". */
    public function squadOptions(LiveMatch $match): array
    {
        $out = [];
        foreach (['home' => $match->home_squad, 'away' => $match->away_squad] as $side => $squad) {
            foreach ((array) $squad as $p) {
                if (isset($p['id']) && (string) $p['id'] !== '') {
                    $out[(string) $p['id']] = ($p['name'] ?? $p['id']).' ('.($side === 'home' ? ($match->home ?: 'Team 1') : ($match->away ?: 'Team 2')).')';
                }
            }
        }

        return $out;
    }

    // ── Cricket: changing the log ───────────────────────────────────────────

    /** Change what a delivery was (a 4 that was a 6, runs that were a wide, the wrong dismissal). */
    public function editDelivery(LiveMatch $match, int $actionId, array $data, string $reason): array
    {
        return $this->underLock($match, function (LiveMatch $m) use ($actionId, $data, $reason): array {
            $row = $this->actionRow($m, $actionId);
            if (! in_array($row->action_type, self::DELIVERIES, true)) {
                throw new InvalidArgumentException('Only a ball can be changed here — innings starts and bowler changes are not deliveries.');
            }
            $before = $this->describe($m, (string) $row->action_type, json_decode((string) $row->payload, true) ?: []);
            [$type, $payload] = $this->deliveryFrom($m, $data, json_decode((string) $row->payload, true) ?: []);

            DB::table('match_actions')->where('id', $row->id)->update([
                'action_type' => $type,
                'payload' => json_encode($payload),
                'version' => DB::raw('version + 1'),
                'updated_at' => now(),
            ]);

            return ['log' => 'match.score.ball_edited', 'meta' => [
                'action_id' => $row->id, 'before' => $before, 'after' => $this->describe($m, $type, $payload), 'reason' => $reason,
            ]];
        });
    }

    /** Take a ball (or a mistaken bowler/batter change) out of the log. */
    public function deleteAction(LiveMatch $match, int $actionId, string $reason): array
    {
        return $this->underLock($match, function (LiveMatch $m) use ($actionId, $reason): array {
            $row = $this->actionRow($m, $actionId);
            if ($row->action_type === 'start') {
                $later = DB::table('match_actions')->where('match_id', $m->id)->where('id', '>', $row->id)->exists();
                if ($later) {
                    throw new InvalidArgumentException('An innings start with balls after it can\'t be removed — that would merge two innings. Remove its balls first, or edit them.');
                }
            }
            $what = $this->describe($m, (string) $row->action_type, json_decode((string) $row->payload, true) ?: []);
            DB::table('match_actions')->where('id', $row->id)->delete();

            return ['log' => 'match.score.ball_removed', 'meta' => [
                'action_id' => $row->id, 'type' => $row->action_type, 'was' => $what, 'reason' => $reason,
            ]];
        });
    }

    /**
     * Put a missed ball into the log, before $beforeId (or at the end when null). The log
     * replays in id order, so the rows from that point move down one place: each keeps its
     * content, and the freed slot takes the new ball.
     */
    public function insertDelivery(LiveMatch $match, ?int $beforeId, array $data, string $reason): array
    {
        return $this->underLock($match, function (LiveMatch $m) use ($beforeId, $data, $reason): array {
            if (! DB::table('match_actions')->where('match_id', $m->id)->where('action_type', 'start')->exists()) {
                throw new InvalidArgumentException('No innings has started yet — the scorer\'s toss and openers come first.');
            }
            if ($beforeId !== null) {
                $first = DB::table('match_actions')->where('match_id', $m->id)->orderBy('id')->first();
                if ($first !== null && (int) $first->id === $beforeId) {
                    throw new InvalidArgumentException('A ball can\'t go before the first innings starts.');
                }
                $this->actionRow($m, $beforeId);
            }
            [$type, $payload] = $this->deliveryFrom($m, $data, []);

            $cols = ['action_type', 'payload', 'client_id', 'created_by', 'version', 'created_at'];
            $newRow = [
                'action_type' => $type,
                'payload' => json_encode($payload),
                'client_id' => null,
                'created_by' => (int) (auth()->id() ?? $m->user_id),
                'version' => 1,
                'created_at' => now(),
            ];

            $newId = DB::table('match_actions')->insertGetId(array_merge($newRow, [
                'match_id' => $m->id, 'innings' => 1, 'over_number' => 0, 'ball_number' => 0, 'updated_at' => now(),
            ]));

            if ($beforeId !== null) {
                $moving = DB::table('match_actions')->where('match_id', $m->id)
                    ->where('id', '>=', $beforeId)->where('id', '<', $newId)->orderBy('id')->get();
                $contents = [$newRow];
                foreach ($moving as $r) {
                    $contents[] = array_intersect_key((array) $r, array_flip($cols));
                }
                // Free every client id first: (match_id, client_id) is unique.
                DB::table('match_actions')->where('match_id', $m->id)->where('id', '>=', $beforeId)->update(['client_id' => null]);
                $slots = $moving->pluck('id')->push($newId)->values();
                foreach ($slots as $i => $slotId) {
                    DB::table('match_actions')->where('id', $slotId)->update(array_merge($contents[$i], ['updated_at' => now()]));
                }
            }

            return ['log' => 'match.score.ball_added', 'meta' => [
                'before_action_id' => $beforeId, 'ball' => $this->describe($m, $type, $payload), 'reason' => $reason,
            ]];
        });
    }

    /** Replay the log onto the board with no change to it — for a board that disagrees with its log. */
    public function recompute(LiveMatch $match): array
    {
        return $this->underLock($match, fn (): array => ['log' => 'match.score.recomputed', 'meta' => []]);
    }

    // ── Other sports: the event log ─────────────────────────────────────────

    /** Kinds Haraan can add for a sport: kind|detail => label. */
    public function eventKinds(LiveMatch $match): array
    {
        $sport = SportRules::normalise((string) ($match->sport ?: 'football'));

        return match ($sport) {
            'football' => ['goal' => 'Goal', 'own_goal' => 'Own goal (counts for the other side)', 'yellow' => 'Yellow card', 'red' => 'Red card'],
            'basketball' => ['point|2' => 'Field goal (2)', 'point|3' => 'Three (3)', 'point|1' => 'Free throw (1)'],
            'kabaddi' => ['point|raid' => 'Raid point (1)', 'point|tackle' => 'Tackle point (1)', 'point|bonus' => 'Bonus (1)', 'point|all_out' => 'All out (2)', 'point|super_raid' => 'Super raid (3)'],
            default => ['point' => 'Point'],
        };
    }

    /** Every event, undone ones included, oldest first. */
    public function eventLog(LiveMatch $match)
    {
        return MatchEvent::query()->withoutGlobalScope(MatchEvent::ACTIVE_SCOPE)
            ->where('live_match_id', $match->id)->orderBy('sequence')->orderBy('id')->get();
    }

    public function removeEvent(LiveMatch $match, int $eventId, string $reason): void
    {
        $event = MatchEvent::query()->where('live_match_id', $match->id)->findOrFail($eventId);
        app(MatchEventRecorder::class)->undo($match, $event, auth()->user());
        $this->afterEventChange($match, 'match.score.event_removed', ['event_id' => $eventId, 'was' => $event->headline(), 'reason' => $reason]);
    }

    public function restoreEvent(LiveMatch $match, int $eventId, string $reason): void
    {
        $event = MatchEvent::query()->withoutGlobalScope(MatchEvent::ACTIVE_SCOPE)
            ->where('live_match_id', $match->id)->findOrFail($eventId);
        app(MatchEventRecorder::class)->restore($match, $event);
        $this->afterEventChange($match, 'match.score.event_restored', ['event_id' => $eventId, 'event' => $event->headline(), 'reason' => $reason]);
    }

    /**
     * Add a missed event, after the event with sequence $afterSequence (null = at the end).
     * Later events move up one sequence so the replay sees it where it happened — which
     * matters for set sports, where a point belongs to one set and not the next.
     */
    public function addEvent(LiveMatch $match, array $data, ?int $afterSequence, string $reason): MatchEvent
    {
        $sport = SportRules::normalise((string) ($match->sport ?: 'football'));
        if ($sport === 'cricket') {
            throw new InvalidArgumentException('Cricket is corrected ball by ball.');
        }
        [$kind, $detail] = array_pad(explode('|', (string) $data['kind'], 2), 2, null);
        if (! array_key_exists((string) $data['kind'], $this->eventKinds($match))) {
            throw new InvalidArgumentException('That event isn\'t part of '.str_replace('_', ' ', $sport).'.');
        }
        $side = in_array($data['side'] ?? null, ['home', 'away'], true) ? $data['side'] : throw new InvalidArgumentException('Pick a side.');

        $recorder = app(MatchEventRecorder::class);
        $event = $recorder->record($match, array_filter([
            'kind' => $kind,
            'side' => $side,
            'detail' => $detail,
            'minute' => isset($data['minute']) && $data['minute'] !== '' ? (int) $data['minute'] : null,
            'player_name' => trim((string) ($data['player_name'] ?? '')) ?: null,
            'note' => 'Added by Haraan',
        ], fn ($v) => $v !== null), auth()->user());

        if ($afterSequence !== null) {
            DB::transaction(function () use ($match, $event, $afterSequence, $recorder): void {
                $later = MatchEvent::query()->withoutGlobalScope(MatchEvent::ACTIVE_SCOPE)
                    ->where('live_match_id', $match->id)->where('sequence', '>', $afterSequence)
                    ->where('id', '!=', $event->id)->orderByDesc('sequence')->get();
                foreach ($later as $e) {
                    $e->forceFill(['sequence' => $e->sequence + 1])->save();
                }
                $event->forceFill(['sequence' => $afterSequence + 1])->save();
                $recorder->resync($match->fresh() ?? $match);
            });
            MatchUpdated::dispatch($match->id);
        }

        $this->afterEventChange($match, 'match.score.event_added', [
            'event_id' => $event->id, 'event' => $event->fresh()?->headline(), 'after_sequence' => $afterSequence, 'reason' => $reason,
        ]);

        return $event;
    }

    // ── Any sport: a match with no log ──────────────────────────────────────

    public function hasLog(LiveMatch $match): bool
    {
        return DB::table('match_actions')->where('match_id', $match->id)->exists()
            || MatchEvent::query()->withoutGlobalScope(MatchEvent::ACTIVE_SCOPE)->where('live_match_id', $match->id)->exists();
    }

    /**
     * Set the board by hand — only for a match with no log at all (made before scoring
     * existed, or never scored in the app). With a log, the next replay would undo it.
     */
    public function setBoard(LiveMatch $match, array $data, string $reason): void
    {
        if ($this->hasLog($match)) {
            throw new InvalidArgumentException('This match has a scoring log. Correct the log instead — a typed score would be wiped by the next undo.');
        }
        $before = $match->only(['home_score', 'away_score', 'score_text', 'overs']);
        $match->forceFill([
            'home_score' => (int) $data['home_score'],
            'away_score' => (int) $data['away_score'],
            'score_text' => trim((string) ($data['score_text'] ?? '')) ?: null,
            'overs' => trim((string) ($data['overs'] ?? '')) ?: ($match->overs ?? '0.0'),
        ])->save();
        app(MatchCompletion::class)->refreshAfterCorrection($match);
        MatchUpdated::dispatch($match->id);
        AdminAction::log('match.score.board_set', ['before' => $before, 'after' => $match->only(array_keys($before)), 'reason' => $reason], $match);
    }

    // ── Internals ───────────────────────────────────────────────────────────

    /**
     * Run a cricket log change under the scorer's lock, replay the board, and settle the
     * result: the log may now finish the match (a chase now won), or no longer finish it.
     * A match Haraan or the scorer already ended (or abandoned) stays ended with its line
     * when the log alone doesn't decide it — reopening is its own deliberate action.
     *
     * @param  callable(LiveMatch): array{log: string, meta: array}  $change
     * @return array{status: string, kept_result: bool, newly_finished: bool, score: ?string}
     */
    private function underLock(LiveMatch $match, callable $change): array
    {
        if (strtolower((string) ($match->sport ?: 'cricket')) !== 'cricket') {
            throw new InvalidArgumentException('Only cricket has a ball log.');
        }

        try {
            return Cache::lock('score-action:'.$match->id, 20)->block(10, function () use ($match, $change): array {
                $m = LiveMatch::query()->findOrFail($match->id);
                $wasFinished = $m->isFinished();
                $wasAbandoned = $m->isAbandoned();
                $prevStatus = $m->status;
                $prevCompleted = $m->completed_at;

                [$audit, $finishedByLog] = DB::transaction(function () use ($m, $change): array {
                    $audit = $change($m);
                    $this->restampColumns($m);

                    return [$audit, MatchesController::replayLog($m)];
                });

                $kept = false;
                $newlyFinished = false;
                $completion = app(MatchCompletion::class);
                if ($finishedByLog) {
                    if ($wasFinished) {
                        $m->save();
                        $completion->refreshAfterCorrection($m);
                    } else {
                        $completion->finish($m, (string) $m->status);
                        $newlyFinished = true;
                    }
                } elseif ($wasFinished || $wasAbandoned) {
                    $m->status = $prevStatus;
                    $m->completed_at = $prevCompleted;
                    $m->save();
                    $kept = true;
                    if ($wasFinished) {
                        $completion->refreshAfterCorrection($m);
                    }
                } else {
                    $m->save();
                }
                MatchUpdated::dispatch($m->id);

                $match->setRawAttributes($m->getAttributes(), true);
                AdminAction::log($audit['log'], array_merge($audit['meta'], [
                    'score_after' => $m->score_text, 'status_after' => $m->status,
                ]), $m);

                return ['status' => (string) $m->status, 'kept_result' => $kept, 'newly_finished' => $newlyFinished, 'score' => $m->score_text];
            });
        } catch (LockTimeoutException) {
            throw new InvalidArgumentException('The scorer is saving a ball right now — try again in a moment.');
        }
    }

    /** innings / over_number / ball_number on every row, as the scorer would have stamped them. */
    private function restampColumns(LiveMatch $m): void
    {
        $innings = 0;
        $legal = 0;
        foreach (DB::table('match_actions')->where('match_id', $m->id)->orderBy('id')->get(['id', 'action_type']) as $r) {
            if ($r->action_type === 'start') {
                $innings++;
                $legal = 0;
            }
            DB::table('match_actions')->where('id', $r->id)->update([
                'innings' => max(1, $innings), 'over_number' => intdiv($legal, 6), 'ball_number' => $legal % 6,
            ]);
            if (in_array($r->action_type, ['runs', 'bye', 'legbye', 'wicket'], true)) {
                $legal++;
            }
        }
    }

    /**
     * A delivery from the form: type + the payload the scorer's keypad would have sent,
     * keeping whatever else the original carried (commentary, ids from the phone).
     *
     * @return array{0: string, 1: array}
     */
    private function deliveryFrom(LiveMatch $m, array $d, array $original): array
    {
        $type = (string) ($d['type'] ?? '');
        if (! in_array($type, self::DELIVERIES, true)) {
            throw new InvalidArgumentException('Pick what the ball was.');
        }
        $p = array_diff_key($original, array_flip(array_merge(self::DELIVERY_KEYS, ['type', 'payload'])));
        $n = fn (string $k, int $min, int $max, int $def): int => max($min, min($max, (int) ($d[$k] ?? $def)));

        $fields = match ($type) {
            'runs' => ['value' => $n('value', 0, 7, 0)],
            'wide' => ['value' => 1 + $n('extra', 0, 6, 0)],
            'noball' => ['runs_off_bat' => $n('runs_off_bat', 0, 7, 0)],
            'bye', 'legbye' => ['value' => $n('bye_value', 1, 7, 1)],
            'wicket' => array_filter([
                'dismissal' => array_key_exists((string) ($d['dismissal'] ?? ''), self::DISMISSALS) ? $d['dismissal'] : throw new InvalidArgumentException('Pick how the batter was out.'),
                'out_role' => ($d['dismissal'] ?? '') === 'runout' && ($d['out_role'] ?? '') === 'non_striker' ? 'non_striker' : null,
                'runs' => ($d['dismissal'] ?? '') === 'runout' && $n('runs', 0, 6, 0) > 0 ? $n('runs', 0, 6, 0) : null,
                'fielder_id' => in_array($d['dismissal'] ?? '', ['caught', 'runout', 'stumped'], true) ? (($d['fielder_id'] ?? null) ?: null) : null,
                'new_batsman_id' => ($d['new_batsman_id'] ?? null) ?: null,
                'last_man' => ! empty($d['last_man']) ? true : null,
            ], fn ($v) => $v !== null),
        };

        $p = array_merge($p, $fields, ['type' => $type, '_admin' => (int) (auth()->id() ?? 0)]);
        // The phone sends its fields twice — top level (what the replay reads) and under
        // `payload` — so the copy is kept in step for any reader of the nested one.
        $p['payload'] = $fields;

        return [$type, $p];
    }

    private function actionRow(LiveMatch $m, int $id): object
    {
        $row = DB::table('match_actions')->where('match_id', $m->id)->where('id', $id)->first();
        if ($row === null) {
            throw new InvalidArgumentException('That ball is no longer in the log — the page will refresh.');
        }

        return $row;
    }

    private function afterEventChange(LiveMatch $match, string $log, array $meta): void
    {
        $fresh = $match->fresh() ?? $match;
        app(MatchCompletion::class)->refreshAfterCorrection($fresh);
        AdminAction::log($log, array_merge($meta, ['score_after' => $fresh->home_score.'-'.$fresh->away_score]), $fresh);
    }

    private function playerName(LiveMatch $match, $id): string
    {
        if ($id === null || $id === '' || strtolower((string) $id) === 'null') {
            return 'Guest';
        }
        foreach ([(array) $match->home_squad, (array) $match->away_squad] as $squad) {
            foreach ($squad as $p) {
                if (isset($p['id']) && (string) $p['id'] === (string) $id) {
                    return (string) ($p['name'] ?? $id);
                }
            }
        }

        return (string) $id;
    }
}
