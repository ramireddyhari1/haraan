<?php

declare(strict_types=1);

namespace App\Filament\Resources\Tournaments;

use App\Filament\Clusters\GameHub\GameHubCluster;
use App\Filament\Resources\Tournaments\Pages\CreateTournament;
use App\Filament\Resources\Tournaments\Pages\EditTournament;
use App\Filament\Resources\Tournaments\Pages\ListTournaments;
use App\Filament\Resources\Tournaments\Pages\ViewTournament;
use App\Filament\Resources\Tournaments\RelationManagers\GamesRelationManager;
use App\Filament\Resources\Tournaments\RelationManagers\TeamsRelationManager;
use App\Models\Tournament;
use BackedEnum;
use Filament\Actions\ViewAction;
use Filament\Facades\Filament;
use Filament\Resources\Resource;
use Filament\Schemas\Schema;
use Filament\Tables\Columns\TextColumn;
use Filament\Tables\Filters\SelectFilter;
use Filament\Tables\Table;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Support\Carbon;

/**
 * /control → Game Hub → Tournaments (2026-12-18): every tournament players host, and every
 * call Haraan makes on one — create one for a host, edit any detail, run its teams, fixtures
 * and knockout rounds, hide it, hand it to another host, or delete it. /control only: these
 * belong to players, not to a venue partner.
 */
class TournamentResource extends Resource
{
    protected static ?string $model = Tournament::class;

    protected static ?string $cluster = GameHubCluster::class;

    protected static string|BackedEnum|null $navigationIcon = 'heroicon-o-trophy';

    protected static ?string $navigationLabel = 'Tournaments';

    protected static ?string $modelLabel = 'tournament';

    protected static ?int $navigationSort = 12;

    protected static ?string $recordTitleAttribute = 'name';

    public static function canAccess(): bool
    {
        return Filament::getCurrentPanel()?->getId() !== 'partner' && (auth()->user()?->canManage('gamehub') ?? false);
    }

    public static function canCreate(): bool
    {
        return static::canAccess();
    }

    public static function canEdit($record): bool
    {
        return static::canAccess();
    }

    public static function canDelete($record): bool
    {
        return false; // TournamentActions::delete() — super admin, with a reason
    }

    public static function canDeleteAny(): bool
    {
        return false;
    }

    public static function form(Schema $schema): Schema
    {
        return TournamentForm::configure($schema);
    }

    public static function table(Table $table): Table
    {
        return $table
            ->modifyQueryUsing(fn (Builder $query) => $query->with('user')->withCount(['teams as entered_teams', 'games as games_total']))
            ->columns([
                TextColumn::make('name')->weight('bold')->searchable(['name', 'organizer_name', 'city'])
                    ->description(fn (Tournament $t): string => collect([Tournament::sportLabel((string) $t->sport), $t->formatName(), $t->city])->filter()->join(' · ')),
                TextColumn::make('state_label')->label('State')->badge()
                    ->getStateUsing(fn (Tournament $t): string => self::stateOf($t)['label'])
                    ->color(fn (Tournament $t): string => self::stateOf($t)['color']),
                TextColumn::make('start_date')->label('Dates')->sortable()
                    ->formatStateUsing(fn (Tournament $t): string => $t->start_date?->format('j M').' – '.$t->end_date?->format('j M Y')),
                TextColumn::make('entered_teams')->label('Teams')
                    ->formatStateUsing(fn (Tournament $t, $state): string => $state.($t->teams_count ? ' of '.$t->teams_count : '')),
                TextColumn::make('games_total')->label('Games'),
                TextColumn::make('user.name')->label('Host')->searchable()
                    ->description(fn (Tournament $t): ?string => $t->user?->player_id),
                TextColumn::make('created_at')->label('Made')->since()->sortable()->toggleable(isToggledHiddenByDefault: true),
            ])
            ->filters([
                SelectFilter::make('sport')->options(collect(Tournament::sportKeys())->mapWithKeys(fn ($s) => [$s => Tournament::sportLabel($s)])->all()),
                SelectFilter::make('structure')->options(Tournament::STRUCTURES),
            ])
            ->defaultSort('start_date', 'desc')
            ->recordActions([ViewAction::make()])
            ->recordUrl(fn (Tournament $t): string => self::getUrl('view', ['record' => $t]))
            ->emptyStateHeading('No tournaments here')
            ->emptyStateDescription('Players host tournaments from the app. Create one for a host with "New tournament".');
    }

    /** @return array{key: string, label: string, color: string} */
    public static function stateOf(Tournament $t): array
    {
        if ($t->hidden_at !== null) {
            return ['key' => 'hidden', 'label' => 'Hidden', 'color' => 'danger'];
        }

        return match ($t->phase()) {
            'running', 'live', 'ongoing' => ['key' => 'running', 'label' => 'Running', 'color' => 'success'],
            'upcoming' => ['key' => 'upcoming', 'label' => 'Coming up', 'color' => 'info'],
            default => ['key' => 'finished', 'label' => 'Finished', 'color' => 'gray'],
        };
    }

    public static function applyState(Builder $q, string $state): Builder
    {
        $today = Carbon::today()->toDateString();

        return match ($state) {
            'running' => $q->whereNull('hidden_at')->whereDate('start_date', '<=', $today)->whereDate('end_date', '>=', $today),
            'upcoming' => $q->whereNull('hidden_at')->whereDate('start_date', '>', $today),
            'finished' => $q->whereNull('hidden_at')->whereDate('end_date', '<', $today),
            'hidden' => $q->whereNotNull('hidden_at'),
            default => $q,
        };
    }

    public static function getRelations(): array
    {
        return [TeamsRelationManager::class, GamesRelationManager::class];
    }

    public static function getPages(): array
    {
        return [
            'index' => ListTournaments::route('/'),
            'create' => CreateTournament::route('/create'),
            'view' => ViewTournament::route('/{record}'),
            'edit' => EditTournament::route('/{record}/edit'),
        ];
    }
}
