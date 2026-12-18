<?php

declare(strict_types=1);

namespace App\Filament\Resources\Tournaments\Pages;

use App\Filament\Resources\Tournaments\TournamentActions;
use App\Filament\Resources\Tournaments\TournamentResource;
use App\Filament\Resources\Tournaments\Widgets\TournamentBoardWidget;
use App\Models\Tournament;
use Filament\Actions\ActionGroup;
use Filament\Actions\EditAction;
use Filament\Resources\Pages\ViewRecord;
use Filament\Schemas\Schema;

/** One tournament: where it stands, its table, and every call Haraan can make on it. */
class ViewTournament extends ViewRecord
{
    protected static string $resource = TournamentResource::class;

    public function getTitle(): string
    {
        return (string) $this->getRecord()->name;
    }

    public function getSubheading(): ?string
    {
        /** @var Tournament $t */
        $t = $this->getRecord();

        return collect([
            Tournament::sportLabel((string) $t->sport),
            $t->formatName(),
            Tournament::STRUCTURES[$t->structure] ?? null,
            $t->start_date?->format('j M').' – '.$t->end_date?->format('j M Y'),
            TournamentResource::stateOf($t)['label'],
        ])->filter()->join(' · ');
    }

    /** The summary above already reads out every detail; Edit details changes them. */
    public function content(Schema $schema): Schema
    {
        return $schema->components([$this->getRelationManagersContentComponent()]);
    }

    protected function getHeaderWidgets(): array
    {
        return [TournamentBoardWidget::class, \App\Filament\Resources\Tournaments\Widgets\TournamentTableWidget::class];
    }

    public function getHeaderWidgetsColumns(): int|array
    {
        return 1;
    }

    protected function getHeaderActions(): array
    {
        return [
            EditAction::make()->label('Edit details')->icon('heroicon-m-pencil-square'),
            ActionGroup::make([
                TournamentActions::hide(),
                TournamentActions::unhide(),
            ])->label('Who sees it')->icon('heroicon-m-eye')->color('gray')->button(),
            ActionGroup::make([
                ActionGroup::make([
                    TournamentActions::whatsappHost(),
                    TournamentActions::transfer(),
                    \Filament\Actions\Action::make('openHost')->label('Host\'s profile')->icon('heroicon-m-user')
                        ->visible(fn (): bool => $this->getRecord()->user_id !== null)
                        ->url(fn (): string => route('filament.control.resources.app-users.view', $this->getRecord()->user_id)),
                ])->dropdown(false),
                ActionGroup::make([TournamentActions::delete()])->dropdown(false),
            ])->label('More')->icon('heroicon-m-ellipsis-horizontal')->color('gray')->button(),
        ];
    }

    /** The board widget and the relation tables read the tournament when they render. */
    protected function afterActionCalled(\Filament\Actions\Action $action): void
    {
        $this->record->refresh();
        $this->dispatch('tournament-changed');
    }
}
