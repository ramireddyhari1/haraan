<?php

namespace App\Filament\Resources\SupportThreads\Tables;

use App\Filament\Resources\SupportThreads\Actions\SupportActions;

use App\Models\SupportThread;
use App\Services\Membership\MemberEntitlements;
use App\Support\Membership\MemberFeature;
use Filament\Actions\ActionGroup;
use Illuminate\Database\Eloquent\Builder;
use Filament\Tables\Columns\TextColumn;
use Filament\Tables\Columns\ViewColumn;
use Filament\Tables\Filters\SelectFilter;
use Filament\Tables\Table;

class SupportThreadsTable
{
    public static function configure(Table $table): Table
    {
        return $table
            ->modifyQueryUsing(fn (Builder $query): Builder => $query->with(['user', 'assignee', 'category', 'latestMessage']))
            ->extraAttributes(['class' => 'stx-table'])
            ->recordUrl(fn (SupportThread $r): string => \App\Filament\Resources\SupportThreads\SupportThreadResource::getUrl('edit', ['record' => $r]))
            ->columns([
                TextColumn::make('user.name')
                    ->label('Person')
                    ->weight(fn (SupportThread $r): string => $r->admin_unread_count > 0 ? 'bold' : 'medium')
                    ->placeholder('Account gone')
                    ->description(fn (SupportThread $r): ?string => self::planOf($r))
                    ->searchable(),
                // What they actually said — the row is useless without it.
                ViewColumn::make('preview')
                    ->label('Last message')
                    ->view('filament.resources.support-threads.conversation-cell'),
                TextColumn::make('last_message_at')
                    ->label('When')
                    ->since()
                    ->dateTimeTooltip()
                    ->color(fn (SupportThread $r): ?string => $r->admin_unread_count > 0 ? 'danger' : 'gray')
                    ->sortable(),
                TextColumn::make('assignee.name')
                    ->label('With')
                    ->formatStateUsing(fn (?string $state, SupportThread $r): string => $r->assigned_to === auth()->id() ? 'You' : (string) $state)
                    ->placeholder('Nobody')
                    ->searchable(),
                TextColumn::make('status')
                    ->label('Status')
                    ->formatStateUsing(fn (?string $state): string => match ($state) {
                        'open' => 'Waiting on us',
                        'pending' => 'Waiting on them',
                        'closed' => 'Closed',
                        default => ucfirst((string) $state),
                    })
                    ->color(fn (?string $state): ?string => $state === 'closed' ? 'gray' : null),
            ])
            ->defaultSort('last_message_at', 'desc')
            ->filters([
                SelectFilter::make('status')
                    ->options([
                        'open'    => 'Waiting on us',
                        'pending' => 'Waiting on them',
                        'closed'  => 'Closed',
                    ]),
                SelectFilter::make('assigned_to')
                    ->label('With')
                    ->options(fn (): array => \App\Models\User::query()
                        ->whereIn('id', SupportThread::query()->whereNotNull('assigned_to')->select('assigned_to'))
                        ->orderBy('name')->pluck('name', 'id')->all())
                    ->searchable(),
                SelectFilter::make('user_id')
                    ->label('Person')
                    ->relationship('user', 'name')
                    ->searchable(),
                SelectFilter::make('category_id')
                    ->label('Topic')
                    ->relationship('category', 'label')
                    ->preload(),
            ])
            ->recordActions([
                ActionGroup::make([
                    ActionGroup::make([
                        SupportActions::assignToMe(),
                        SupportActions::assignTo(),
                        SupportActions::setTopic(),
                    ])->dropdown(false),
                    ActionGroup::make([
                        SupportActions::markUnanswered(),
                        SupportActions::close(),
                        SupportActions::reopen(),
                    ])->dropdown(false),
                ])
                    ->icon('heroicon-m-ellipsis-horizontal')
                    ->color('gray')
                    ->tooltip('More'),
            ])
            ->toolbarActions([
                \Filament\Actions\BulkActionGroup::make(SupportActions::bulk())->label('With selected'),
            ])
            ->emptyStateHeading('No conversations here')
            ->emptyStateDescription('People write to Haraan from the help chat in the app and on the website.');
    }

    /** "Pro member" under the name when their plan gets priority support. */
    private static function planOf(SupportThread $r): ?string
    {
        if ($r->user === null) {
            return null;
        }
        try {
            $ent = app(MemberEntitlements::class);

            return $ent->allows($r->user, MemberFeature::SUPPORT_PRIORITY) ? $ent->for($r->user)->plan->name.' member' : null;
        } catch (\Throwable) {
            return null;
        }
    }
}
