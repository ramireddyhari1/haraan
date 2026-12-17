<?php

declare(strict_types=1);

namespace App\Filament\Resources\LiveMatches\RelationManagers;

use App\Models\AdminAction;
use App\Models\LiveMatch;
use App\Models\MatchJoinRequest;
use App\Services\MatchJoinDecision;
use Filament\Actions\Action;
use Filament\Forms\Components\Radio;
use Filament\Notifications\Notification;
use Filament\Resources\RelationManagers\RelationManager;
use Filament\Tables\Columns\TextColumn;
use Filament\Tables\Table;
use Illuminate\Database\Eloquent\Model;

/** Players asking to play in this match. The creator answers in the app; Haraan can answer here. */
class JoinRequestsRelationManager extends RelationManager
{
    protected static string $relationship = 'joinRequests';

    protected static ?string $title = 'Join requests';

    protected static bool $isLazy = false;

    public static function canViewForRecord(Model $ownerRecord, string $pageClass): bool
    {
        return $ownerRecord instanceof LiveMatch && $ownerRecord->joinRequests()->exists();
    }

    public function isReadOnly(): bool
    {
        return false;
    }

    public function table(Table $table): Table
    {
        return $table
            ->modifyQueryUsing(fn ($query) => $query->with('requester:id,name,phone,player_id'))
            ->defaultSort('created_at', 'desc')
            ->paginated(false)
            ->columns([
                TextColumn::make('requester.name')->label('Player')->weight('medium')
                    ->description(fn (MatchJoinRequest $r): ?string => $r->message ?: null),
                TextColumn::make('created_at')->label('Asked')->since(),
                TextColumn::make('status')->label('Answer')
                    ->formatStateUsing(fn (string $state, MatchJoinRequest $r): string => match ($state) {
                        MatchJoinRequest::PENDING => 'Waiting',
                        MatchJoinRequest::ACCEPTED => 'In, '.($r->side === 'away' ? ($this->getOwnerRecord()->away ?: 'Team 2') : ($this->getOwnerRecord()->home ?: 'Team 1')),
                        MatchJoinRequest::DECLINED => 'Turned down',
                        default => ucfirst($state),
                    }),
            ])
            ->recordActions([
                Action::make('accept')->label('Let them play')->button()->size('sm')
                    ->visible(fn (MatchJoinRequest $r): bool => $r->status === MatchJoinRequest::PENDING && ! $this->getOwnerRecord()->isFinished())
                    ->modalHeading(fn (MatchJoinRequest $r): string => 'Add '.$r->requester?->name.' to the match?')
                    ->modalDescription('They get a notice that they\'re in.')
                    ->schema(fn (): array => [Radio::make('side')->label('Team')->required()->default('home')->options([
                        'home' => $this->getOwnerRecord()->home ?: 'Team 1',
                        'away' => $this->getOwnerRecord()->away ?: 'Team 2',
                    ])])
                    ->action(function (MatchJoinRequest $r, array $data): void {
                        MatchJoinDecision::accept($r, $this->getOwnerRecord(), $data['side']);
                        AdminAction::log('match.join_accepted', ['player' => $r->requester?->name, 'side' => $data['side']], $this->getOwnerRecord());
                        Notification::make()->success()->title('They\'re in')->send();
                        $this->dispatch('match-changed');
                    }),
                Action::make('decline')->label('Turn down')->color('gray')->size('sm')
                    ->visible(fn (MatchJoinRequest $r): bool => $r->status === MatchJoinRequest::PENDING)
                    ->requiresConfirmation()
                    ->action(function (MatchJoinRequest $r): void {
                        MatchJoinDecision::decline($r, $this->getOwnerRecord());
                        AdminAction::log('match.join_declined', ['player' => $r->requester?->name], $this->getOwnerRecord());
                        Notification::make()->success()->title('Turned down')->send();
                        $this->dispatch('match-changed');
                    }),
            ]);
    }
}
