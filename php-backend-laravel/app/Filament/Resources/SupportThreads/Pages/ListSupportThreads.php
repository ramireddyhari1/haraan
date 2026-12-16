<?php

namespace App\Filament\Resources\SupportThreads\Pages;

use App\Filament\Resources\SupportThreads\SupportThreadResource;
use App\Models\SupportThread;
use Filament\Resources\Pages\ListRecords;
use Filament\Schemas\Components\Tabs\Tab;
use Illuminate\Contracts\View\View;
use Illuminate\Database\Eloquent\Builder;

class ListSupportThreads extends ListRecords
{
    protected static string $resource = SupportThreadResource::class;

    protected function getHeaderActions(): array
    {
        return [\App\Filament\Resources\SupportThreads\Actions\SupportActions::editQuickReplies()];
    }

    /**
     * The views (Needs reply, Mine…) are drawn by list-header as one line of counts you
     * click; Filament's own tab strip is hidden there because it rendered as a stacked
     * box in the middle of the page.
     */
    public function getHeader(): ?View
    {
        $views = [];
        foreach (self::views() as $key => [$label, $scope]) {
            $views[] = [
                'key' => $key,
                'label' => $label,
                'count' => $scope === null ? null : $scope(SupportThreadResource::getEloquentQuery())->count(),
            ];
        }

        return view('filament.resources.support-threads.list-header', [
            'views' => $views,
            'active' => $this->activeTab ?: $this->getDefaultActiveTab(),
            'actions' => $this->getCachedHeaderActions(),
        ]);
    }

    /** @return array<string, array{0:string, 1:?callable}> */
    private static function views(): array
    {
        return [
            'waiting' => ['need a reply', fn (Builder $query) => $query->where('admin_unread_count', '>', 0)],
            'mine' => ['with you', fn (Builder $query) => $query->where('assigned_to', auth()->id())->where('status', '!=', 'closed')],
            'unassigned' => ['with nobody', fn (Builder $query) => $query->whereNull('assigned_to')->where('status', '!=', 'closed')],
            'pending' => ['waiting on them', fn (Builder $query) => $query->where('status', 'pending')],
            'closed' => ['closed', fn (Builder $query) => $query->where('status', 'closed')],
            'all' => ['all', null],
        ];
    }

    public function getTabs(): array
    {
        $tabs = [];
        foreach (self::views() as $key => [$label, $scope]) {
            $tab = Tab::make(ucfirst($label));
            $tabs[$key] = $scope === null ? $tab : $tab->modifyQueryUsing($scope);
        }

        return $tabs;
    }

    /**
     * Open on what needs doing — unless the link asks for one person's conversations
     * (the "Support chats" link on a profile), which must all show, answered or not.
     */
    public function getDefaultActiveTab(): string|int|null
    {
        return filled(request()->input('tableFilters.user_id.value')) ? 'all' : 'waiting';
    }

    /** Picking a person in the filter shows all of their conversations, not just unanswered ones. */
    public function updatedTableFilters(): void
    {
        parent::updatedTableFilters();

        if (filled($this->tableFilters['user_id']['value'] ?? null)) {
            $this->activeTab = 'all';
        }
    }
}
