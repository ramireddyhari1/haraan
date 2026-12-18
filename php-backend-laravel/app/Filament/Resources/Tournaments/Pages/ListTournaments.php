<?php

declare(strict_types=1);

namespace App\Filament\Resources\Tournaments\Pages;

use App\Filament\Resources\Tournaments\TournamentResource;
use App\Models\Tournament;
use Filament\Actions\CreateAction;
use Filament\Resources\Pages\ListRecords;
use Filament\Schemas\Components\Tabs\Tab;
use Illuminate\Database\Eloquent\Builder;

class ListTournaments extends ListRecords
{
    protected static string $resource = TournamentResource::class;

    public function getSubheading(): ?string
    {
        return 'Every tournament hosted in the app. Open one to run its teams, fixtures and knockouts, or create one for a host.';
    }

    protected function getHeaderActions(): array
    {
        return [CreateAction::make()->label('New tournament')->icon('heroicon-m-plus')];
    }

    public function getTabs(): array
    {
        $count = fn (string $state): int => TournamentResource::applyState(Tournament::query(), $state)->count();

        return [
            'running' => Tab::make('Running')->badge($count('running'))
                ->modifyQueryUsing(fn (Builder $q) => TournamentResource::applyState($q, 'running')),
            'upcoming' => Tab::make('Coming up')->badge($count('upcoming'))
                ->modifyQueryUsing(fn (Builder $q) => TournamentResource::applyState($q, 'upcoming')),
            'finished' => Tab::make('Finished')->badge($count('finished'))
                ->modifyQueryUsing(fn (Builder $q) => TournamentResource::applyState($q, 'finished')),
            'hidden' => Tab::make('Hidden')->badge($count('hidden') ?: null)
                ->modifyQueryUsing(fn (Builder $q) => TournamentResource::applyState($q, 'hidden')),
            'all' => Tab::make('All'),
        ];
    }

    public function getDefaultActiveTab(): string|int|null
    {
        return 'all';
    }
}
