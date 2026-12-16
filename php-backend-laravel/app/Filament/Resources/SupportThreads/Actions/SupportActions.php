<?php

declare(strict_types=1);

namespace App\Filament\Resources\SupportThreads\Actions;

use App\Filament\Resources\Users\UserResource;
use App\Models\AdminAction;
use App\Models\SupportCategory;
use App\Models\SupportThread;
use App\Models\User;
use App\Models\UserNote;
use App\Services\SupportChat;
use Filament\Actions\Action;
use Filament\Actions\BulkAction;
use Filament\Forms\Components\Repeater;
use Filament\Forms\Components\Select;
use Filament\Forms\Components\Textarea;
use Filament\Forms\Components\TextInput;
use Filament\Forms\Components\Toggle;
use Filament\Notifications\Notification;
use Illuminate\Support\Collection;
use Illuminate\Support\Facades\DB;

/**
 * Support inbox actions. Every change is written to the admin log, so "who closed
 * this?" has an answer.
 */
final class SupportActions
{
    public static function assignToMe(): Action
    {
        return Action::make('assignToMe')
            ->label('Assign to me')
            ->icon('heroicon-m-user-plus')
            ->visible(fn (SupportThread $record): bool => $record->assigned_to !== auth()->id())
            ->action(function (SupportThread $record): void {
                self::assign($record, (int) auth()->id());
                Notification::make()->title('Assigned to you')->success()->send();
            });
    }

    public static function assignTo(): Action
    {
        return Action::make('assignTo')
            ->label('Assign to…')
            ->icon('heroicon-m-users')
            ->modalHeading('Who should answer this?')
            ->fillForm(fn (SupportThread $record): array => ['assigned_to' => $record->assigned_to])
            ->schema([self::staffSelect()])
            ->modalSubmitActionLabel('Assign')
            ->action(function (array $data, SupportThread $record): void {
                self::assign($record, filled($data['assigned_to'] ?? null) ? (int) $data['assigned_to'] : null);
                Notification::make()->title(filled($data['assigned_to'] ?? null) ? 'Assigned' : 'Unassigned')->success()->send();
            });
    }

    public static function setTopic(): Action
    {
        return Action::make('setTopic')
            ->label('Set topic')
            ->icon('heroicon-m-tag')
            ->fillForm(fn (SupportThread $record): array => ['category_id' => $record->category_id])
            ->schema([
                Select::make('category_id')->label('Topic')
                    ->options(fn (): array => SupportCategory::query()->orderBy('label')->pluck('label', 'id')->all())
                    ->placeholder('No topic'),
            ])
            ->action(function (array $data, SupportThread $record): void {
                $from = $record->category_id;
                $record->forceFill(['category_id' => $data['category_id'] ?? null])->save();
                AdminAction::log('support.topic_set', ['from' => $from, 'to' => $record->category_id], $record);
                Notification::make()->title('Topic saved')->success()->send();
            });
    }

    public static function close(): Action
    {
        return Action::make('close')
            ->label('Close')
            ->icon('heroicon-m-check-circle')
            ->visible(fn (SupportThread $record): bool => $record->status !== 'closed')
            ->modalHeading('Close this conversation?')
            ->modalDescription('If they write again, a new conversation starts.')
            ->schema([
                Textarea::make('message')->label('Last message to them (optional)')->rows(2)->maxLength(4000),
            ])
            ->modalSubmitActionLabel('Close')
            ->action(function (array $data, SupportThread $record): void {
                self::closeThread($record, $data['message'] ?? null);
                Notification::make()->title('Closed')->success()->send();
            });
    }

    public static function reopen(): Action
    {
        return Action::make('reopen')
            ->label('Reopen')
            ->icon('heroicon-m-arrow-path')
            ->visible(fn (SupportThread $record): bool => $record->status === 'closed')
            ->action(function (SupportThread $record): void {
                $record->forceFill(['status' => 'open'])->save();
                AdminAction::log('support.reopened', [], $record);
                Notification::make()->title('Reopened')->success()->send();
            });
    }

    /** Put it back in "Needs reply" — for a chat someone opened but couldn't answer yet. */
    public static function markUnanswered(): Action
    {
        return Action::make('markUnanswered')
            ->label('Mark as needing a reply')
            ->icon('heroicon-m-bell-alert')
            ->visible(fn (SupportThread $record): bool => $record->status !== 'closed' && (int) $record->admin_unread_count === 0)
            ->action(function (SupportThread $record): void {
                $record->forceFill(['admin_unread_count' => 1, 'status' => 'open'])->save();
                AdminAction::log('support.marked_unanswered', [], $record);
                Notification::make()->title('Back in Needs reply')->success()->send();
            });
    }

    /** A staff-only note on the person (their profile's Notes), never shown to them. */
    public static function addNote(): Action
    {
        return Action::make('addNote')
            ->label('Note about them')
            ->icon('heroicon-m-pencil-square')
            ->visible(fn (SupportThread $record): bool => $record->user_id !== null)
            ->modalHeading('Note about this person')
            ->modalDescription('Only Haraan staff see this. It appears under Notes on their profile.')
            ->schema([
                TextInput::make('title')->label('Title')->required()->maxLength(120),
                Textarea::make('content')->label('Note')->required()->rows(3)->maxLength(2000),
                Toggle::make('is_pinned')->label('Pin to the top of their profile'),
            ])
            ->action(function (array $data, SupportThread $record): void {
                UserNote::create([
                    'user_id' => $record->user_id,
                    'author_id' => auth()->id(),
                    'category' => UserNote::CATEGORY_SUPPORT,
                    'title' => $data['title'],
                    'content' => $data['content'],
                    'is_pinned' => (bool) ($data['is_pinned'] ?? false),
                ]);
                Notification::make()->title('Note saved')->success()->send();
            });
    }

    /** List-page header: edit the saved replies offered above the composer. */
    public static function editQuickReplies(): Action
    {
        return Action::make('editQuickReplies')
            ->label('Quick replies')
            ->icon('heroicon-m-bolt')
            ->color('gray')
            ->modalHeading('Quick replies')
            ->modalDescription('Shown above the reply box. Click one to put it in the box; you can still edit it before sending.')
            ->fillForm(fn (): array => ['replies' => array_map(fn (string $t): array => ['text' => $t], SupportChat::quickReplies())])
            ->schema([
                Repeater::make('replies')
                    ->hiddenLabel()
                    ->schema([Textarea::make('text')->hiddenLabel()->rows(2)->required()->maxLength(1000)])
                    ->addActionLabel('Add a reply')
                    ->reorderable()
                    ->maxItems(20)
                    ->defaultItems(0),
            ])
            ->modalSubmitActionLabel('Save')
            ->action(function (array $data): void {
                SupportChat::saveQuickReplies(array_column($data['replies'] ?? [], 'text'));
                AdminAction::log('support.quick_replies_saved', ['count' => count($data['replies'] ?? [])]);
                Notification::make()->title('Quick replies saved')->success()->send();
            });
    }

    /** @return list<BulkAction> */
    public static function bulk(): array
    {
        return [
            BulkAction::make('bulkAssign')
                ->label('Assign to…')
                ->icon('heroicon-m-users')
                ->schema([self::staffSelect()])
                ->deselectRecordsAfterCompletion()
                ->action(function (array $data, Collection $records): void {
                    $to = filled($data['assigned_to'] ?? null) ? (int) $data['assigned_to'] : null;
                    $records->each(fn (SupportThread $t) => self::assign($t, $to));
                    Notification::make()->title('Updated '.$records->count().' '.str('conversation')->plural($records->count()))->success()->send();
                }),
            BulkAction::make('bulkClose')
                ->label('Close')
                ->icon('heroicon-m-check-circle')
                ->requiresConfirmation()
                ->modalDescription('Closes the selected conversations without sending anything.')
                ->deselectRecordsAfterCompletion()
                ->action(function (Collection $records): void {
                    $n = 0;
                    foreach ($records as $t) {
                        if ($t->status !== 'closed') {
                            self::closeThread($t, null);
                            $n++;
                        }
                    }
                    Notification::make()->title('Closed '.$n)->success()->send();
                }),
            BulkAction::make('bulkMarkRead')
                ->label('Mark as read')
                ->icon('heroicon-m-envelope-open')
                ->deselectRecordsAfterCompletion()
                ->action(function (Collection $records): void {
                    SupportThread::query()->whereKey($records->modelKeys())->update(['admin_unread_count' => 0]);
                    AdminAction::log('support.marked_read', ['count' => $records->count()]);
                    Notification::make()->title('Marked as read')->success()->send();
                }),
        ];
    }

    // ── shared ──────────────────────────────────────────────────────────────

    private static function staffSelect(): Select
    {
        return Select::make('assigned_to')
            ->label('Staff member')
            ->options(fn (): array => User::query()
                ->whereIn(DB::raw('upper(role)'), UserResource::STAFF_ROLES)
                ->orderBy('name')->pluck('name', 'id')->all())
            ->searchable()
            ->placeholder('Nobody');
    }

    public static function assign(SupportThread $thread, ?int $userId): void
    {
        $from = $thread->assigned_to;
        $thread->forceFill(['assigned_to' => $userId])->save();
        AdminAction::log('support.assigned', ['from' => $from, 'to' => $userId], $thread);
    }

    public static function closeThread(SupportThread $thread, ?string $lastMessage): void
    {
        if (filled($lastMessage) && auth()->user() instanceof User) {
            app(SupportChat::class)->replyAsStaff($thread, auth()->user(), (string) $lastMessage, close: true);
        } else {
            $thread->forceFill(['status' => 'closed', 'admin_unread_count' => 0])->save();
        }
        AdminAction::log('support.closed', ['with_message' => filled($lastMessage)], $thread);
    }
}
