<?php

declare(strict_types=1);

namespace App\Filament\Resources\LiveMatches\Widgets;

use App\Filament\Resources\LiveMatches\Actions\MatchActions;
use App\Filament\Resources\LiveMatches\LiveMatchResource;
use App\Models\LiveMatch;
use App\Models\MatchCommentarySession;
use App\Models\MatchJoinRequest;
use App\Models\MatchViewer;
use Filament\Widgets\Widget;

/**
 * Top of a match's page: the match, how it sits on Haraan (who sees it, trust, XP),
 * and what needs a person — the same ruled block as the user and partner pages.
 */
class MatchSummaryWidget extends Widget
{
    public ?LiveMatch $record = null;

    protected int|string|array $columnSpan = 'full';

    protected static bool $isLazy = false;

    /** The match page fires this after every action, so the block shows the new state. */
    protected $listeners = ['match-changed' => '$refresh'];

    protected string $view = 'filament.summary-ledger';

    /** @return array<string,mixed> */
    protected function getViewData(): array
    {
        $m = $this->record?->fresh();
        if ($m === null) {
            return ['columns' => [], 'attention' => []];
        }

        $state = LiveMatchResource::stateOf($m);
        $match = [
            ['State', $state['label'], $m->isFinished() ? $m->completed_at?->format('j M Y, g:i A') : null],
            ['Score', LiveMatchResource::scoreLine($m) ?: '—', $m->overs && $m->overs !== '0.0' ? $m->overs.' overs' : null],
            ['Sport', ucfirst(str_replace('_', ' ', (string) ($m->sport ?: 'cricket'))), $m->competition ?: null],
            ['Ground', $m->venue ?: '—', collect([$m->locality, $m->district])->filter()->join(', ') ?: null],
            ['Starts', ($at = $m->scheduled_at ?? $m->created_at) ? \App\Support\BusinessClock::local($at)->format('j M Y, g:i A') : '—', null],
        ];

        $xp = MatchActions::xpTotal($m);
        $viewers = MatchViewer::where('match_id', $m->id)->count();
        $onHaraan = [
            ['Created by', $m->user?->name ?? 'Unknown', $m->created_at?->format('j M Y')],
            ['Who sees it', match (true) {
                $m->hidden_at !== null => 'Hidden by Haraan',
                $m->is_private => 'Private',
                $m->visibility === LiveMatch::VIS_FEATURED => 'Everyone · featured',
                default => 'Everyone',
            }, $m->is_private && $m->join_code ? 'code '.$m->join_code : null],
            ['Trust', $m->isFinished() ? ucfirst((string) ($m->trust_level ?: 'low')) : 'Set when finished', match ($m->verification_status) {
                'pending' => 'waiting for captains'.($m->verification_deadline ? ' until '.$m->verification_deadline->format('j M, g:i A') : ''),
                'expired' => 'captains never confirmed',
                'voided' => 'XP removed by Haraan',
                'settled' => 'settled',
                default => null,
            }],
            ['Ranked', $m->is_ranked ? 'Yes' : 'No', null],
            ['XP given', number_format($xp), $xp > 0 ? MatchActions::xpPlayers($m).' players' : null],
            ['Watched by', number_format($viewers), null],
        ];

        $attention = [];
        if ($m->hidden_at !== null) {
            $attention[] = ['danger', 'Hidden from the app', trim(($m->hidden_reason ?? '').' · '.($m->hiddenBy?->name ?? 'Haraan').', '.$m->hidden_at->format('j M')), null];
        }
        if ($m->verification_status === 'voided') {
            $attention[] = ['danger', 'XP removed', 'Nothing can give it XP until you give it back.', null];
        }
        if ($state['key'] === 'stuck') {
            $attention[] = ['danger', 'Live, but nothing scored for '.$m->updated_at?->diffForHumans(null, true), 'Finish it with a result or mark it abandoned.', null];
        }
        $pending = MatchJoinRequest::where('match_id', $m->id)->where('status', MatchJoinRequest::PENDING)->count();
        if ($pending > 0) {
            $attention[] = ['warn', $pending.' '.str('player')->plural($pending).' asking to join', 'Below, under Join requests.', null];
        }
        if (MatchCommentarySession::query()->open()->where('match_id', $m->id)->exists()) {
            $attention[] = ['warn', 'Commentary is on air', null, null];
        }
        if ($m->verification_status === 'pending') {
            $attention[] = ['warn', 'Waiting for the captains to confirm', 'Set trust yourself if you have checked the result.', null];
        }

        return ['columns' => [['Match', $match], ['On Haraan', $onHaraan]], 'attention' => $attention];
    }
}
