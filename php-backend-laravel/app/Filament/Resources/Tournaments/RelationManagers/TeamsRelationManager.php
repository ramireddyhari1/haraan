<?php

declare(strict_types=1);

namespace App\Filament\Resources\Tournaments\RelationManagers;

use App\Models\AdminAction;
use App\Models\LiveMatch;
use App\Models\SavedTeam;
use App\Models\Tournament;
use App\Models\TournamentTeam;
use App\Services\Tournaments\TournamentManager;
use Filament\Actions\Action;
use Filament\Forms\Components\Repeater;
use Filament\Forms\Components\Select;
use Filament\Forms\Components\TextInput;
use Filament\Forms\Components\Toggle;
use Filament\Notifications\Notification;
use Filament\Resources\RelationManagers\RelationManager;
use Filament\Schemas\Components\Utilities\Set;
use Filament\Tables\Columns\TextColumn;
use Filament\Tables\Table;
use Illuminate\Database\Eloquent\Model;
use InvalidArgumentException;

/**
 * A tournament's teams and squads. Same rules as the host's app (one captain, one vice, an
 * id kept only for a real player, a team that has played stays) — plus what the app can't
 * do yet: change a squad, which flows into every game not yet started.
 */
class TeamsRelationManager extends RelationManager
{
    protected static string $relationship = 'teams';

    protected static ?string $title = 'Teams';

    protected $listeners = ['tournament-changed' => '$refresh'];

    public function isReadOnly(): bool
    {
        return false;
    }

    public static function getBadge(Model $ownerRecord, string $pageClass): ?string
    {
        return (string) TournamentTeam::where('tournament_id', $ownerRecord->getKey())->count();
    }

    public function table(Table $table): Table
    {
        return $table
            ->columns([
                TextColumn::make('sort')->label('#')->sortable(),
                TextColumn::make('name')->weight('bold')->searchable(),
                TextColumn::make('squad')->label('Squad')
                    ->getStateUsing(fn (TournamentTeam $t): string => count($t->playingEleven()).' playing'.(count($t->bench()) ? ' · '.count($t->bench()).' bench' : '')),
                TextColumn::make('captain')->label('Captain')
                    ->getStateUsing(fn (TournamentTeam $t): string => collect((array) $t->members)->firstWhere('isCaptain', true)['name'] ?? '—'),
                TextColumn::make('played')->label('Games')
                    ->getStateUsing(fn (TournamentTeam $t): int => LiveMatch::where('tournament_id', $t->tournament_id)
                        ->where(fn ($q) => $q->where('tournament_home_team_id', $t->id)->orWhere('tournament_away_team_id', $t->id))->count()),
            ])
            ->defaultSort('sort')
            ->headerActions([$this->addTeam()])
            ->recordActions([$this->editTeam(), $this->removeTeam()])
            ->emptyStateHeading('No teams yet')
            ->emptyStateDescription('Add them here, or the host adds them in the app.');
    }

    private function addTeam(): Action
    {
        return Action::make('addTeam')
            ->label('Add team')
            ->icon('heroicon-m-plus')
            ->modalWidth('4xl')
            ->schema($this->teamFields(withSaved: true))
            ->action(function (array $data, Action $action): void {
                $this->attempt(function () use ($data): void {
                    $tt = app(TournamentManager::class)->addTeam($this->tournament(), (string) $data['name'], ($data['emblem'] ?? null) ?: null, (array) ($data['members'] ?? []), auth()->user());
                    AdminAction::log('tournament.team_added', ['team' => $tt->name, 'players' => count((array) $tt->members)], $this->tournament());
                }, 'Team added', $action);
            });
    }

    private function editTeam(): Action
    {
        return Action::make('editTeam')
            ->label('Edit')
            ->icon('heroicon-m-pencil-square')
            ->modalWidth('4xl')
            ->modalDescription('Games not yet started take the new name and squad. Games already started keep the line-up they were played with.')
            ->fillForm(fn (TournamentTeam $record): array => [
                'name' => $record->name, 'emblem' => $record->emblem,
                'members' => array_map(fn ($m) => [
                    'id' => $m['id'] ?? null, 'name' => $m['name'] ?? '',
                    'isCaptain' => ! empty($m['isCaptain']), 'isViceCaptain' => ! empty($m['isViceCaptain']), 'isBench' => ! empty($m['isBench']),
                ], (array) $record->members),
            ])
            ->schema($this->teamFields(withSaved: false))
            ->action(function (TournamentTeam $record, array $data, Action $action): void {
                $this->attempt(function () use ($record, $data): void {
                    app(TournamentManager::class)->updateTeam($record, (string) $data['name'], ($data['emblem'] ?? null) ?: null, (array) ($data['members'] ?? []));
                    AdminAction::log('tournament.team_edited', ['team' => $record->name], $this->tournament());
                }, 'Team saved', $action);
            });
    }

    private function removeTeam(): Action
    {
        return Action::make('removeTeam')
            ->label('Remove')
            ->icon('heroicon-m-trash')
            ->color('danger')
            ->requiresConfirmation()
            ->modalDescription('Its games not yet started go too. A team that has played can\'t be removed.')
            ->action(function (TournamentTeam $record, Action $action): void {
                $name = $record->name;
                $this->attempt(function () use ($record, $name): void {
                    app(TournamentManager::class)->removeTeam($record);
                    AdminAction::log('tournament.team_removed', ['team' => $name], $this->tournament());
                }, 'Removed '.$name, $action);
            });
    }

    /** @return array<int, mixed> */
    private function teamFields(bool $withSaved): array
    {
        $fields = [];
        if ($withSaved) {
            $fields[] = Select::make('from_saved')->label('Start from a saved team (optional)')->searchable()->live()
                ->getSearchResultsUsing(fn (string $search): array => SavedTeam::query()->where('is_hidden', false)
                    ->where('name', 'like', "%{$search}%")->limit(20)->get()
                    ->mapWithKeys(fn (SavedTeam $s): array => [$s->id => $s->name.' · '.ucfirst((string) $s->sport).' · '.count((array) $s->members).' players'])->all())
                ->getOptionLabelUsing(fn ($value): ?string => SavedTeam::find($value)?->name)
                ->afterStateUpdated(function ($state, Set $set): void {
                    $s = $state ? SavedTeam::find($state) : null;
                    if ($s === null) {
                        return;
                    }
                    $set('name', $s->name);
                    $set('members', array_map(fn ($m) => [
                        'id' => $m['id'] ?? null, 'name' => $m['name'] ?? '',
                        'isCaptain' => ! empty($m['isCaptain']), 'isViceCaptain' => ! empty($m['isViceCaptain']), 'isBench' => false,
                    ], (array) $s->members));
                })
                ->dehydrated(false);
        }

        return array_merge($fields, [
            TextInput::make('name')->label('Team name')->required()->minLength(2)->maxLength(60),
            TextInput::make('emblem')->label('Icon key')->maxLength(20)->regex('/^[a-z0-9_]+$/')
                ->helperText('Optional: which of the app\'s team icons it shows.'),
            Repeater::make('members')->label('Squad')
                ->helperText('Player ID (HRN…) for a registered player — their runs then count in their career. Leave it empty for a guest. Two players at least to play.')
                ->columns(5)->reorderable()->defaultItems(0)->maxItems(TournamentManager::MAX_SQUAD)
                ->addActionLabel('Add player')
                ->schema([
                    TextInput::make('id')->label('Player ID')->maxLength(40),
                    TextInput::make('name')->required()->maxLength(60),
                    Toggle::make('isCaptain')->label('Captain')->inline(false),
                    Toggle::make('isViceCaptain')->label('Vice-captain')->inline(false),
                    Toggle::make('isBench')->label('Bench')->inline(false),
                ])
                ->itemLabel(fn (array $state): ?string => $state['name'] ?? null),
        ]);
    }

    private function attempt(callable $change, string $done, Action $action): void
    {
        try {
            $change();
        } catch (InvalidArgumentException $e) {
            Notification::make()->danger()->title('Not changed')->body($e->getMessage())->send();
            $action->halt();
        }
        Notification::make()->success()->title($done)->send();
        $this->dispatch('tournament-changed');
    }

    private function tournament(): Tournament
    {
        /** @var Tournament */
        return $this->getOwnerRecord();
    }
}
