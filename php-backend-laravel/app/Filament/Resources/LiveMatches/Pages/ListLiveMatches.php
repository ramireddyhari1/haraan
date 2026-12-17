<?php

namespace App\Filament\Resources\LiveMatches\Pages;

use App\Filament\Resources\LiveMatches\LiveMatchResource;
use Filament\Resources\Pages\ListRecords;
use Filament\Schemas\Components\Tabs\Tab;
use Illuminate\Contracts\View\View;
use Illuminate\Database\Eloquent\Builder;

/**
 * The matches list opens on a line of real counts you can click (live, finished,
 * abandoned…) instead of four boxed tiles whose "Completed" missed every cricket
 * match — those keep their result line ("Power won by 2 wickets") as status.
 */
class ListLiveMatches extends ListRecords
{
    protected static string $resource = LiveMatchResource::class;

    /** key => [label, red when not zero] */
    private const VIEWS = [
        'all' => ['all matches', false],
        'live' => ['live', false],
        'stuck' => ['stuck live', true],
        'scheduled' => ['not started', false],
        'finished' => ['finished', false],
        'abandoned' => ['abandoned', false],
        'private' => ['private', false],
        'hidden' => ['hidden', false],
        'xp_removed' => ['XP removed', false],
    ];

    public function getDefaultActiveTab(): string|int|null
    {
        return 'all';
    }

    public function getTabs(): array
    {
        $tabs = [];
        foreach (self::VIEWS as $key => [$label]) {
            $tabs[$key] = $key === 'all'
                ? Tab::make(ucfirst($label))
                // The closure's parameter must be named $query: Filament injects by name.
                : Tab::make(ucfirst($label))->modifyQueryUsing(fn (Builder $query) => LiveMatchResource::applyState($query, $key));
        }

        return $tabs;
    }

    public function getHeader(): ?View
    {
        $views = [];
        foreach (self::VIEWS as $key => [$label, $alert]) {
            $count = LiveMatchResource::applyState(LiveMatchResource::getEloquentQuery(), $key)->count();
            // Empty moderation views stay out of the way.
            if ($count === 0 && in_array($key, ['stuck', 'hidden', 'xp_removed', 'private'], true) && $this->activeTab !== $key) {
                continue;
            }
            $views[] = ['key' => $key, 'label' => $label, 'count' => $count, 'alert' => $alert];
        }

        return view('filament.resources.live-matches.list-header', [
            'views' => $views,
            'active' => $this->activeTab ?: 'all',
        ]);
    }
}
