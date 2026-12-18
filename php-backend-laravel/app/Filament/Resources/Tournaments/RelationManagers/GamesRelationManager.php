<?php

declare(strict_types=1);

namespace App\Filament\Resources\Tournaments\RelationManagers;

use App\Events\MatchUpdated;
use App\Filament\Resources\LiveMatches\LiveMatchResource;
use App\Models\AdminAction;
use App\Models\LiveMatch;
use App\Models\Tournament;
use App\Models\TournamentTeam;
use App\Services\Tournaments\TournamentBoard;
use App\Services\Tournaments\TournamentManager;
use App\Support\BusinessClock;
use Filament\Actions\Action;
use Filament\Forms\Components\DateTimePicker;
use Filament\Forms\Components\Select;
use Filament\Forms\Components\TextInput;
use Filament\Notifications\Notification;
use Filament\Resources\RelationManagers\RelationManager;
use Filament\Tables\Columns\TextColumn;
use Filament\Tables\Table;
use Illuminate\Database\Eloquent\Model;
use InvalidArgumentException;

/**
 * A tournament's games: draw the fixtures, the next knockout round, or one game; set when and
 * where each is played; open any game's page or score. A game is an ordinary match, so every
 * match control (finish, score edit, hide…) works on it too.
 */
class GamesRelationManager extends RelationManager
{
    protected static string $relationship = 'games';

    protected static ?string $title = 'Games';

    protected $listeners = ['tournament-changed' => '$refresh'];

    public function isReadOnly(): bool
    {
        return false;
    }

    public static function getBadge(Model $ownerRecord, string $pageClass): ?string
    {
        return (string) LiveMatch::where('tournament_id', $ownerRecord->getKey())->count();
    }

    public function table(Table $table): Table
    {
        return $table
            ->columns([
                TextColumn::make('tournament_match_no')->label('#')->sortable(),
                TextColumn::make('tournament_stage')->label('Stage')
                    ->formatStateUsing(fn ($state): string => TournamentBoard::STAGES[(string) $state] ?? (string) $state),
                TextColumn::make('title')->label('Game')->weight('bold')
                    ->getStateUsing(fn (LiveMatch $m): string => ($m->home_full ?: $m->home).' vs '.($m->away_full ?: $m->away))
                    ->description(fn (LiveMatch $m): ?string => LiveMatchResource::scoreLine($m)),
                TextColumn::make('state')->label('Result')->badge()
                    ->getStateUsing(fn (LiveMatch $m): string => LiveMatchResource::stateOf($m)['label'])
                    ->color(fn (LiveMatch $m): string => match (LiveMatchResource::stateOf($m)['key']) {
                        'live' => 'success', 'finished' => 'gray', 'stuck', 'abandoned' => 'danger', default => 'info',
                    }),
                TextColumn::make('scheduled_at')->label('When')->placeholder('Not set')
                    ->formatStateUsing(fn ($state): string => $state ? BusinessClock::local($state)->format('j M, g:i A') : ''),
                TextColumn::make('venue')->label('Ground')->toggleable(),
            ])
            ->defaultSort('tournament_match_no')
            ->headerActions([$this->generate(), $this->nextRound(), $this->addGame()])
            ->recordActions([
                Action::make('open')->label('Open')->icon('heroicon-m-arrow-top-right-on-square')->color('gray')
                    ->url(fn (LiveMatch $m): string => LiveMatchResource::getUrl('view', ['record' => $m])),
                Action::make('score')->label('Score')->icon('heroicon-m-calculator')->color('gray')
                    ->visible(fn (LiveMatch $m): bool => strtolower((string) $m->status) !== 'scheduled')
                    ->url(fn (LiveMatch $m): string => LiveMatchResource::getUrl('score', ['record' => $m])),
                $this->schedule(),
                $this->removeGame(),
            ])
            ->recordUrl(fn (LiveMatch $m): string => LiveMatchResource::getUrl('view', ['record' => $m]))
            ->emptyStateHeading('No games yet')
            ->emptyStateDescription(fn (): string => TournamentBoard::supportsFixtures($this->tournament())
                ? 'Add teams, then Draw fixtures: every league game, or the first knockout round.'
                : 'Fixtures work for limited-overs cricket for now.');
    }

    private function generate(): Action
    {
        return Action::make('generate')
            ->label('Draw fixtures')
            ->icon('heroicon-m-sparkles')
            ->visible(fn (): bool => TournamentBoard::supportsFixtures($this->tournament()) && ! LiveMatch::where('tournament_id', $this->tournament()->id)->exists())
            ->requiresConfirmation()
            ->modalDescription(fn (): string => TournamentBoard::hasTable($this->tournament())
                ? 'Every team plays every other team once. The games show in the app as Scheduled, ready for the host to score.'
                : 'The first knockout round, in team order: 1 v 2, 3 v 4…')
            ->action(fn (Action $action) => $this->attempt(function (): string {
                $n = app(TournamentManager::class)->generate($this->tournament());
                AdminAction::log('tournament.fixtures_drawn', ['games' => $n], $this->tournament());

                return $n.' '.($n === 1 ? 'game' : 'games').' drawn';
            }, $action));
    }

    private function nextRound(): Action
    {
        return Action::make('nextRound')
            ->label(fn (): string => ($n = $this->next()) ? 'Draw the '.TournamentBoard::roundName($n['stage']) : 'Draw next round')
            ->icon('heroicon-m-forward')
            ->color('gray')
            ->visible(fn (): bool => $this->next() !== null)
            ->requiresConfirmation()
            ->modalDescription(function (): string {
                $n = $this->next();
                $pairs = collect($n['pairs'] ?? [])->map(fn ($p) => $p[0]->name.' v '.$p[1]->name)->join(', ');

                return 'Games: '.$pairs.'.'.(($n['bye'] ?? null) ? ' '.$n['bye']->name.' gets a bye.' : '');
            })
            ->action(fn (Action $action) => $this->attempt(function (): string {
                $n = app(TournamentManager::class)->nextRound($this->tournament());
                AdminAction::log('tournament.round_drawn', ['games' => $n], $this->tournament());

                return 'Next round drawn';
            }, $action));
    }

    private function addGame(): Action
    {
        return Action::make('addGame')
            ->label('Add a game')
            ->icon('heroicon-m-plus')
            ->color('gray')
            ->visible(fn (): bool => TournamentBoard::supportsFixtures($this->tournament()))
            ->schema(fn (): array => [
                Select::make('home')->label('Team 1')->required()->options($this->teamOptions()),
                Select::make('away')->label('Team 2')->required()->options($this->teamOptions())->different('home'),
                Select::make('stage')->label('Stage')->required()->options(TournamentBoard::STAGES)
                    ->default(TournamentBoard::hasTable($this->tournament()) ? 'league' : 'round'),
            ])
            ->action(fn (array $data, Action $action) => $this->attempt(function () use ($data): string {
                $m = app(TournamentManager::class)->addFixture($this->tournament(), (int) $data['home'], (int) $data['away'], (string) $data['stage']);
                AdminAction::log('tournament.game_added', ['match_id' => $m->id, 'stage' => $data['stage']], $this->tournament());

                return 'Game added';
            }, $action));
    }

    private function schedule(): Action
    {
        return Action::make('schedule')
            ->label('When & where')
            ->icon('heroicon-m-calendar')
            ->color('gray')
            ->fillForm(fn (LiveMatch $m): array => ['scheduled_at' => $m->scheduled_at, 'venue' => $m->venue])
            ->schema([
                DateTimePicker::make('scheduled_at')->label('Starts at')->seconds(false)->timezone(BusinessClock::zone()),
                TextInput::make('venue')->label('Ground')->maxLength(120),
            ])
            ->action(function (LiveMatch $m, array $data): void {
                $m->forceFill(['scheduled_at' => $data['scheduled_at'] ?: null, 'venue' => trim((string) ($data['venue'] ?? '')) ?: $m->venue])->save();
                MatchUpdated::dispatch($m->id);
                AdminAction::log('tournament.game_scheduled', ['match_id' => $m->id, 'at' => $data['scheduled_at'], 'venue' => $m->venue], $this->tournament());
                Notification::make()->success()->title('Saved')->send();
            });
    }

    private function removeGame(): Action
    {
        return Action::make('removeGame')
            ->label('Remove')
            ->icon('heroicon-m-trash')
            ->color('danger')
            ->visible(fn (LiveMatch $m): bool => strtolower((string) $m->status) === 'scheduled')
            ->requiresConfirmation()
            ->modalDescription('Only a game that hasn\'t started can be removed.')
            ->action(fn (LiveMatch $record, Action $action) => $this->attempt(function () use ($record): string {
                $id = $record->id;
                app(TournamentManager::class)->removeFixture($record);
                AdminAction::log('tournament.game_removed', ['match_id' => $id], $this->tournament());

                return 'Game removed';
            }, $action));
    }

    /** @return array{stage: string, pairs: array, bye: ?TournamentTeam}|null */
    private function next(): ?array
    {
        $t = $this->tournament();
        if (! TournamentBoard::supportsFixtures($t)) {
            return null;
        }
        $teams = TournamentTeam::where('tournament_id', $t->id)->orderBy('sort')->orderBy('id')->get();
        $fixtures = TournamentBoard::fixtures($t);
        if ($fixtures->isEmpty()) {
            return null;
        }
        $table = TournamentBoard::hasTable($t) ? TournamentBoard::pointsTable($t, $teams->all(), $fixtures) : [];
        $next = TournamentBoard::progress($t, $teams, $fixtures, $table)['next'];

        return ($next !== null && $next['pairs'] !== []) ? $next : null;
    }

    /** @return array<int, string> */
    private function teamOptions(): array
    {
        return TournamentTeam::where('tournament_id', $this->tournament()->id)->orderBy('sort')->orderBy('id')->pluck('name', 'id')->all();
    }

    private function attempt(callable $change, Action $action): void
    {
        try {
            $done = $change();
        } catch (InvalidArgumentException $e) {
            Notification::make()->danger()->title('Not changed')->body($e->getMessage())->send();
            $action->halt();

            return;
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
