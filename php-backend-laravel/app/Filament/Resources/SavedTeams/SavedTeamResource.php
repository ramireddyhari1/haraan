<?php

declare(strict_types=1);

namespace App\Filament\Resources\SavedTeams;

use App\Filament\Resources\SavedTeams\Pages\EditSavedTeam;
use App\Filament\Resources\SavedTeams\Pages\ListSavedTeams;
use App\Models\SavedTeam;
use BackedEnum;
use Filament\Actions\Action;
use Filament\Actions\BulkActionGroup;
use Filament\Actions\DeleteBulkAction;
use Filament\Actions\EditAction;
use Filament\Forms\Components\Repeater;
use Filament\Forms\Components\TextInput;
use Filament\Forms\Components\Toggle;
use Filament\Resources\Resource;
use Filament\Schemas\Components\Section;
use Filament\Schemas\Schema;
use Filament\Tables\Columns\IconColumn;
use Filament\Tables\Columns\TextColumn;
use Filament\Tables\Filters\TernaryFilter;
use Filament\Tables\Table;

/**
 * Teams players saved in Create Match. Rename one, fix its players, or hide it (a hidden team
 * no longer shows in anyone's search; matches already played with it are untouched).
 * The switches — on/off, teams per player, biggest squad — are in Platform rules → Saved teams.
 */
class SavedTeamResource extends Resource
{
    protected static ?string $model = SavedTeam::class;

    protected static string|BackedEnum|null $navigationIcon = 'heroicon-o-user-group';

    protected static ?string $cluster = \App\Filament\Clusters\GameHub\GameHubCluster::class;

    protected static ?int $navigationSort = 4;

    protected static ?string $navigationLabel = 'Saved teams';

    protected static ?string $modelLabel = 'saved team';

    protected static ?string $recordTitleAttribute = 'name';

    public static function canAccess(): bool
    {
        return auth()->user()?->canManage('gamehub') ?? false;
    }

    public static function canCreate(): bool
    {
        // Teams are made by players in the app; /control looks after them.
        return false;
    }

    public static function form(Schema $schema): Schema
    {
        return $schema->components([
            Section::make('Team')
                ->columns(3)
                ->schema([
                    TextInput::make('name')->required()->minLength(2)->maxLength(60),
                    TextInput::make('sport')->required()->maxLength(30),
                    TextInput::make('emblem')->label('Icon number')->numeric()->minValue(0)->maxValue(999)
                        ->helperText('Which of the app\'s team icons it shows.'),
                    Toggle::make('is_hidden')->label('Hidden from search')
                        ->helperText('Players can no longer find or use it. Matches already played are untouched.'),
                ]),
            Section::make('Players')
                ->description('Player ID (HRN…) for a registered player, empty for a guest. The app shows a registered player\'s current name and photo.')
                ->schema([
                    Repeater::make('members')
                        ->hiddenLabel()
                        ->columns(4)
                        ->reorderable()
                        ->defaultItems(0)
                        ->schema([
                            TextInput::make('id')->label('Player ID')->maxLength(40),
                            TextInput::make('name')->required()->maxLength(60),
                            Toggle::make('isCaptain')->label('Captain')->inline(false),
                            Toggle::make('isViceCaptain')->label('Vice-captain')->inline(false),
                        ])
                        ->itemLabel(fn (array $state): ?string => $state['name'] ?? null),
                ]),
        ]);
    }

    public static function table(Table $table): Table
    {
        return $table
            ->columns([
                TextColumn::make('name')->weight('bold')->searchable(['name', 'name_key'])
                    ->description(fn (SavedTeam $t) => ucfirst($t->sport)),
                TextColumn::make('players')->label('Players')
                    ->getStateUsing(fn (SavedTeam $t) => $t->playerCount()),
                TextColumn::make('creator.name')->label('Made by')
                    ->description(fn (SavedTeam $t) => $t->creator?->player_id)
                    ->searchable(),
                TextColumn::make('times_used')->label('Used')->numeric()->sortable(),
                TextColumn::make('last_used_at')->label('Last used')->since()->placeholder('Never')->sortable(),
                IconColumn::make('is_hidden')->label('Hidden')->boolean(),
                TextColumn::make('created_at')->since()->sortable()->toggleable(isToggledHiddenByDefault: true),
            ])
            ->filters([
                TernaryFilter::make('is_hidden')->label('Hidden'),
            ])
            ->defaultSort('updated_at', 'desc')
            ->recordActions([
                Action::make('hide')
                    ->label(fn (SavedTeam $t) => $t->is_hidden ? 'Show' : 'Hide')
                    ->icon(fn (SavedTeam $t) => $t->is_hidden ? 'heroicon-o-eye' : 'heroicon-o-eye-slash')
                    ->color('gray')
                    ->action(fn (SavedTeam $t) => $t->update(['is_hidden' => ! $t->is_hidden])),
                EditAction::make(),
            ])
            ->toolbarActions([
                BulkActionGroup::make([DeleteBulkAction::make()]),
            ])
            ->emptyStateHeading('No saved teams yet')
            ->emptyStateDescription('Players save teams from Create Match → Teams & squads.');
    }

    public static function getPages(): array
    {
        return [
            'index' => ListSavedTeams::route('/'),
            'edit' => EditSavedTeam::route('/{record}/edit'),
        ];
    }
}
