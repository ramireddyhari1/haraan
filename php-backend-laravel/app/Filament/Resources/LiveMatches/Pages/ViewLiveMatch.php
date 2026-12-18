<?php

declare(strict_types=1);

namespace App\Filament\Resources\LiveMatches\Pages;

use App\Filament\Resources\LiveMatches\Actions\MatchActions;
use App\Filament\Resources\LiveMatches\LiveMatchResource;
use App\Filament\Resources\LiveMatches\Widgets\MatchPlayersWidget;
use App\Filament\Resources\LiveMatches\Widgets\MatchSummaryWidget;
use Filament\Actions\Action;
use Filament\Actions\ActionGroup;
use Filament\Resources\Pages\ViewRecord;

/** One match: what happened, what it is worth, who sees it — and every fix Haraan can make. */
class ViewLiveMatch extends ViewRecord
{
    protected static string $resource = LiveMatchResource::class;

    public function getTitle(): string
    {
        return MatchActions::name($this->getRecord());
    }

    public function getSubheading(): ?string
    {
        $m = $this->getRecord();

        return collect([
            ucfirst(str_replace('_', ' ', (string) ($m->sport ?: 'cricket'))),
            $m->competition,
            LiveMatchResource::stateOf($m)['label'],
        ])->filter()->join(' · ');
    }

    protected function getHeaderWidgets(): array
    {
        return [MatchSummaryWidget::class, MatchPlayersWidget::class];
    }

    public function getHeaderWidgetsColumns(): int|array
    {
        return 1;
    }

    protected function getHeaderActions(): array
    {
        return [
            MatchActions::finish()->button()->color('primary'),
            MatchActions::reopen()->button(),
            Action::make('editScore')->label('Edit score')->icon('heroicon-m-calculator')->color('gray')->button()
                ->visible(fn (): bool => MatchActions::canManage())
                ->url(fn (): string => LiveMatchResource::getUrl('score', ['record' => $this->getRecord()])),

            ActionGroup::make([
                ActionGroup::make([
                    MatchActions::edit(),
                    MatchActions::abandon(),
                ])->dropdown(false),
                ActionGroup::make([
                    MatchActions::setTrust(),
                    MatchActions::removeXp(),
                    MatchActions::restoreXp(),
                ])->dropdown(false),
            ])->label('Fix')->icon('heroicon-m-wrench')->color('gray')->button(),

            ActionGroup::make([
                MatchActions::hide(),
                MatchActions::unhide(),
                MatchActions::privacy(),
                MatchActions::feature(),
                MatchActions::joining(),
            ])->label('Who sees it')->icon('heroicon-m-eye')->color('gray')->button(),

            ActionGroup::make([
                ActionGroup::make([
                    MatchActions::whatsappCreator(),
                    MatchActions::transfer(),
                    Action::make('openCreator')->label('Creator\'s profile')->icon('heroicon-m-user')
                        ->visible(fn (): bool => $this->getRecord()->user_id !== null)
                        ->url(fn (): string => route('filament.control.resources.app-users.view', $this->getRecord()->user_id)),
                ])->dropdown(false),
                ActionGroup::make([
                    MatchActions::stopCommentary(),
                    MatchActions::openOnWebsite(),
                ])->dropdown(false),
                ActionGroup::make([
                    MatchActions::delete(),
                ])->dropdown(false),
            ])->label('More')->icon('heroicon-m-ellipsis-horizontal')->color('gray')->button(),
        ];
    }

    /** Widgets read the record when they render; a changed match must show at once. */
    protected function afterActionCalled(Action $action): void
    {
        $this->record->refresh();
        $this->dispatch('match-changed');
    }
}
