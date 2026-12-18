<?php

declare(strict_types=1);

namespace App\Filament\Resources\LiveMatches\Widgets;

use App\Models\AdminAction;
use App\Models\LiveMatch;
use App\Models\PlayerMatchStat;
use App\Models\User;
use Filament\Widgets\Widget;

/** Both squads with each player's numbers, and everything Haraan has done to the match. */
class MatchPlayersWidget extends Widget
{
    public ?LiveMatch $record = null;

    protected int|string|array $columnSpan = 'full';

    protected static bool $isLazy = false;

    /** The match page fires this after every action, so the block shows the new state. */
    protected $listeners = ['match-changed' => '$refresh'];

    protected string $view = 'filament.resources.live-matches.players';

    /** @return array<string,mixed> */
    protected function getViewData(): array
    {
        $m = $this->record?->fresh();
        if ($m === null) {
            return ['sides' => [], 'history' => []];
        }

        $stats = PlayerMatchStat::where('match_id', $m->id)->get();
        $byKey = fn (array $p) => $stats->first(fn (PlayerMatchStat $s): bool => ($p['id'] ?? null) !== null && (string) $s->player_id === (string) $p['id'])
            ?? $stats->first(fn (PlayerMatchStat $s): bool => $s->player_name !== null && strcasecmp((string) $s->player_name, (string) ($p['name'] ?? '')) === 0);
        $players = User::whereIn('player_id', collect([...(array) $m->home_squad, ...(array) $m->away_squad])->pluck('id')->filter()->all())
            ->get(['id', 'player_id'])->keyBy('player_id');
        $cricket = in_array(strtolower((string) ($m->sport ?: 'cricket')), ['cricket', ''], true);

        $sides = [];
        foreach (['home' => [$m->home_full ?: $m->home, $m->home_squad], 'away' => [$m->away_full ?: $m->away, $m->away_squad]] as [$team, $squad]) {
            $rows = [];
            foreach ((array) $squad as $p) {
                if (! is_array($p)) {
                    continue;
                }
                $s = $byKey($p);
                $line = null;
                if ($s !== null && $cricket) {
                    $bits = [];
                    if ((int) $s->balls > 0 || (int) $s->runs > 0) {
                        $bits[] = $s->runs.' ('.$s->balls.')';
                    }
                    if ((int) $s->wickets > 0 || (float) $s->overs_bowled > 0) {
                        $bits[] = $s->wickets.'/'.$s->runs_conceded.((float) $s->overs_bowled > 0 ? ' in '.$s->overs_bowled : '');
                    }
                    $line = $bits ? implode(' · ', $bits) : null;
                }
                $u = isset($p['id']) ? $players->get((string) $p['id']) : null;
                $rows[] = [
                    'name' => (string) ($p['name'] ?? 'Player'),
                    'role' => ! empty($p['isCaptain']) ? 'captain' : (! empty($p['isViceCaptain']) ? 'vice-captain' : null),
                    'guest' => empty($p['id']),
                    'line' => $line,
                    'url' => $u ? route('filament.control.resources.app-users.view', $u->id) : null,
                ];
            }
            $sides[] = ['team' => $team ?: 'Team', 'rows' => $rows];
        }

        $history = AdminAction::with('user:id,name')->where('subject_type', 'LiveMatch')->where('subject_id', $m->id)
            ->latest('id')->limit(15)->get()
            ->map(fn (AdminAction $a): array => [
                'what' => self::words($a->action, (array) $a->meta),
                'who' => $a->user?->name ?? 'System',
                'when' => $a->created_at?->format('j M, g:i A'),
            ])->all();

        return ['sides' => $sides, 'history' => $history];
    }

    /** @param array<string,mixed> $meta */
    private static function words(string $action, array $meta): string
    {
        $why = isset($meta['reason']) ? ' — '.$meta['reason'] : '';

        return match ($action) {
            'match.finished' => 'Finished: '.($meta['result'] ?? ''),
            'match.abandoned' => 'Marked abandoned',
            'match.reopened' => 'Reopened for scoring',
            'match.edited' => 'Edited '.implode(', ', array_keys((array) ($meta['changes'] ?? []))),
            'match.trust_set' => 'Trust set to '.ucfirst((string) ($meta['after']['trust'] ?? '')).' · '.number_format((int) ($meta['after']['xp'] ?? 0)).' XP',
            'match.xp_removed' => 'Removed '.number_format((int) ($meta['xp'] ?? 0)).' XP'.$why,
            'match.xp_restored' => 'Gave XP back',
            'match.hidden' => 'Hidden from the app'.$why,
            'match.unhidden' => 'Shown in the app again',
            'match.made_private' => 'Made private',
            'match.made_public' => 'Made public',
            'match.featured' => 'Featured everywhere',
            'match.unfeatured' => 'Stopped featuring',
            'match.joining_opened' => 'Started taking players',
            'match.joining_closed' => 'Stopped taking players',
            'match.owner_changed' => 'Given to another scorer',
            'match.creator_messaged' => 'WhatsApp sent to the creator',
            'match.commentary_stopped' => 'Commentary taken off air',
            'match.join_accepted' => 'Let '.($meta['player'] ?? 'a player').' join',
            'match.join_declined' => 'Turned down '.($meta['player'] ?? 'a player'),
            'match.score.ball_edited' => 'Ball changed: '.($meta['before'] ?? '').' → '.($meta['after'] ?? '').$why,
            'match.score.ball_removed' => 'Removed from the log: '.($meta['was'] ?? '').$why,
            'match.score.ball_added' => 'Ball added: '.($meta['ball'] ?? '').$why,
            'match.score.recomputed' => 'Board replayed from the ball log'.(isset($meta['score_after']) ? ' · '.$meta['score_after'] : ''),
            'match.score.event_removed' => 'Removed: '.($meta['was'] ?? 'an event').$why,
            'match.score.event_restored' => 'Put back: '.($meta['event'] ?? 'an event').$why,
            'match.score.event_added' => 'Added: '.($meta['event'] ?? 'an event').$why,
            'match.score.board_set' => 'Score set by hand'.$why,
            default => str_replace(['match.', '_'], ['', ' '], $action),
        };
    }
}
