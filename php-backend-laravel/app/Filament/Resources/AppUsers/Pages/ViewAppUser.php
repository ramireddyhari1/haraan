<?php

declare(strict_types=1);

namespace App\Filament\Resources\AppUsers\Pages;

use App\Filament\Actions\ResetPasswordAction;
use App\Filament\Resources\AppUsers\Actions\UserActions;
use App\Filament\Resources\AppUsers\AppUserResource;
use App\Filament\Resources\AppUsers\Schemas\UserInfolist;
use App\Filament\Resources\AppUsers\Widgets\UserSpendChartWidget;
use App\Models\AdminAction;
use App\Models\User;
use App\Support\JwtService;
use Filament\Actions\Action;
use Filament\Actions\ActionGroup;
use Filament\Actions\EditAction;
use Filament\Notifications\Notification;
use Filament\Resources\Pages\ViewRecord;

/**
 * Enterprise User 360 overview page — the single pane of glass for an app user.
 * Leads with telemetry, identity, sports profile, financial history, and relation tabs.
 */
class ViewAppUser extends ViewRecord
{
    protected static string $resource = AppUserResource::class;

    public function mount(int | string $record): void
    {
        parent::mount($record);

        $operator = auth()->user();
        $target = $this->getRecord();

        // Audit unmasked PII views by privileged operators
        if ($operator && $target && $operator->id !== $target->id && UserInfolist::canViewPii($target)) {
            AdminAction::log('user.pii_viewed', [
                'channel' => 'view_app_user_page',
                'accessed_fields' => ['email', 'phone', 'date_of_birth'],
            ], $target);
        }
    }

    public function getTitle(): string
    {
        $record = $this->getRecord();
        $name = (string) ($record->name ?: 'User');
        $memberId = (string) ($record->player_id ?: User::memberId($record->id));

        return "{$name} · {$memberId}";
    }

    protected function getHeaderWidgets(): array
    {
        // One block of plain facts; the spend chart only when there is spend to draw —
        // twelve flat zeros is an empty chart pretending to be data.
        return array_values(array_filter([
            \App\Filament\Resources\AppUsers\Widgets\UserSummaryWidget::class,
            (float) $this->getRecord()->lifetime_spend > 0 ? UserSpendChartWidget::class : null,
        ]));
    }

    public function getHeaderWidgetsColumns(): int | array
    {
        return 1;
    }

    protected function getHeaderActions(): array
    {
        // Six plain menus instead of a row of a dozen buttons. "Lift suspension" stays out
        // in the open while the account is blocked, because that is the thing to see.
        return [
            UserActions::reactivate(),
            EditAction::make()->label('Edit details'),

            ActionGroup::make([
                UserActions::message(),
                UserActions::whatsapp(),
            ])->label('Message')->icon('heroicon-m-chat-bubble-left-right')->color('gray')->button(),

            ActionGroup::make([
                UserActions::toggleVerified(),
                UserActions::adjustXp(),
                // Support fixes one player's avatar: upload their front-face photo and the AI makes it
                // (the player's one-time limit doesn't apply here), or set a finished picture as it is.
                Action::make('updateAvatar')
                    ->label(fn (): string => filled($this->getRecord()->player_avatar) ? 'Update avatar' : 'Make avatar')
                    ->icon('heroicon-m-user-circle')
                    ->color('primary')
                    ->modalHeading(fn (): string => 'Avatar for ' . ($this->getRecord()->name ?: 'this player'))
                    ->modalDescription('Upload a finished avatar, or a clear front-face photo for Haraan AI to turn into one. Their profile photo is not touched.')
                    ->modalSubmitActionLabel('Save avatar')
                    ->schema([
                        \Filament\Schemas\Components\Text::make(fn (): \Illuminate\Support\HtmlString => new \Illuminate\Support\HtmlString(
                            filled($this->getRecord()->player_avatar)
                                ? '<div style="display:flex;gap:12px;align-items:center"><img src="' . e(\App\Support\MediaUrl::resolve($this->getRecord()->player_avatar)) . '" style="width:84px;height:96px;object-fit:cover;border-radius:10px;background:#0D2B4A"><span style="color:#64748b;font-size:13px">Current avatar — saving replaces it.</span></div>'
                                : '<span style="color:#64748b;font-size:13px">No avatar yet.</span>'
                        )),
                        \Filament\Forms\Components\FileUpload::make('photo')
                            ->label('Picture')
                            ->image()
                            ->acceptedFileTypes(['image/jpeg', 'image/png', 'image/webp'])
                            ->maxSize(8192)
                            ->storeFiles(false)
                            ->required(),
                        \Filament\Forms\Components\Toggle::make('as_is')
                            ->label('This is already a finished avatar — use it as it is (no AI)')
                            ->helperText('Off: Haraan AI makes the avatar from the photo, about Rs 12 each time.')
                            ->default(fn (): bool => app(\App\Services\PlayerAvatarMaker::class)->byHand()),
                    ])
                    ->action(function (array $data): void {
                        $record = $this->getRecord();
                        $file = $data['photo'] ?? null;
                        if (! $file instanceof \Livewire\Features\SupportFileUploads\TemporaryUploadedFile) {
                            Notification::make()->title('Choose a photo first')->danger()->send();

                            return;
                        }
                        $bytes = (string) $file->get();
                        $mime = (string) ($file->getMimeType() ?: 'image/jpeg');
                        $maker = app(\App\Services\PlayerAvatarMaker::class);

                        if ((bool) ($data['as_is'] ?? false)) {
                            $maker->setAsIs($record, $bytes, $mime);
                            AdminAction::log('user.avatar_set', ['as_is' => true], $record);
                            Notification::make()->title('Avatar saved')->success()->send();

                            return;
                        }

                        $result = $maker->makeFromBytes($record, $bytes, $mime, byAdmin: true);
                        if (! $result['ok']) {
                            Notification::make()->title('Avatar not made')->body($result['error'] ?? '')->danger()->persistent()->send();

                            return;
                        }
                        AdminAction::log('user.avatar_set', ['as_is' => false], $record);
                        Notification::make()->title('Avatar made')->body('It shows on their profile now.')->success()->send();
                    }),

                // The AI avatar is one-time for the player; this is the only way to let them redo it.
                Action::make('remakeAvatar')
                    ->label('Ask for a new avatar photo')
                    ->icon('heroicon-m-arrow-path')
                    ->color('gray')
                    ->visible(fn (): bool => filled($this->getRecord()->player_avatar))
                    ->modalHeading('Ask this player for a new avatar photo?')
                    ->modalDescription('Their current avatar is removed and they get a notification with the reason. They can then send a new photo from their profile. Their profile photo is not touched.')
                    ->modalSubmitActionLabel('Remove avatar and ask')
                    ->schema(\App\Filament\Pages\PlayerAvatarsPage::problemFields())
                    ->action(function (array $data): void {
                        $record = $this->getRecord();
                        app(\App\Services\AvatarRequests::class)->askForNew($record, \App\Filament\Pages\PlayerAvatarsPage::problemSentence($data));
                        AdminAction::log('user.avatar_reset', [], $record);

                        Notification::make()->title('They have been asked for a new photo')->success()->send();
                    }),
                Action::make('recalculateKpis')
                    ->label('Recount spend and bookings')
                    ->icon('heroicon-m-arrow-path')
                    ->action(function (): void {
                        $this->getRecord()->recalculateKpiMetrics();
                        Notification::make()->title('Recounted')->success()->send();
                    }),
            ])->label('Player')->icon('heroicon-m-trophy')->color('gray')->button(),

            ActionGroup::make([
                UserActions::grantMembership(),
                UserActions::extendMembership(),
                UserActions::endMembership(),
            ])->label('Membership')->icon('heroicon-m-star')->color('gray')->button()
                ->visible(fn (): bool => auth()->user()?->isSuperAdmin() ?? false),

            ActionGroup::make([
                UserActions::closeReports(),
                UserActions::limitFeed(),
                UserActions::liftFeedLimits(),
                UserActions::hidePosts(),
            ])->label('Moderation')->icon('heroicon-m-shield-exclamation')->color('gray')->button(),

            ActionGroup::make([
                ActionGroup::make([
                    UserActions::signOut(),
                    ResetPasswordAction::make(),
                ])->dropdown(false),
                ActionGroup::make([
                    UserActions::exportData(),
                    UserActions::merge(),
                ])->dropdown(false),
                ActionGroup::make([
                    UserActions::suspend(),
                ])->dropdown(false),
            ])->label('Account')->icon('heroicon-m-user')->color('gray')->button(),

            ActionGroup::make([
                Action::make('jumpBookings')
                    ->label('Bookings')
                    ->icon('heroicon-m-calendar-days')
                    ->url(fn (): string => route('filament.control.events.resources.bookings.index', [
                        'tableFilters' => ['user_id' => ['value' => $this->getRecord()->id]],
                    ]))
                    ->openUrlInNewTab(),

                Action::make('jumpSupport')
                    ->label('Support chats')
                    ->icon('heroicon-m-chat-bubble-left-right')
                    ->url(fn (): string => route('filament.control.resources.support-threads.index', [
                        'tableFilters' => ['user_id' => ['value' => $this->getRecord()->id]],
                    ]))
                    ->openUrlInNewTab(),

                Action::make('jumpMatches')
                    ->label('Matches')
                    ->icon('heroicon-m-trophy')
                    ->url(fn (): string => route('filament.control.game-hub.resources.live-matches.index', [
                        'tableFilters' => ['user_id' => ['value' => $this->getRecord()->id]],
                    ]))
                    ->openUrlInNewTab(),

                Action::make('jumpSubscriptions')
                    ->label('Memberships')
                    ->icon('heroicon-m-funnel')
                    ->url(fn (): string => route('filament.control.finance.resources.member-subscriptions.index', [
                        'tableFilters' => ['user_id' => ['value' => $this->getRecord()->id]],
                    ]))
                    ->openUrlInNewTab(),

                Action::make('jumpRewards')
                    ->label('Rewards')
                    ->icon('heroicon-m-gift')
                    ->url(fn (): string => route('filament.control.resources.rewards.reward-grants.index', [
                        'tableFilters' => ['user_id' => ['value' => $this->getRecord()->id]],
                    ]))
                    ->openUrlInNewTab(),

                Action::make('jumpModeration')
                    ->label('Reports about them')
                    ->icon('heroicon-m-flag')
                    ->url(fn (): string => route('filament.control.resources.player-reports.index', [
                        'tableFilters' => ['reported_id' => ['value' => $this->getRecord()->id]],
                    ]))
                    ->openUrlInNewTab(),
            ])
                ->label('Open in')
                ->icon('heroicon-m-arrow-top-right-on-square')
                ->color('gray')
                ->button(),
        ];
    }

    private function isActive(): bool
    {
        $record = $this->getRecord();

        return $record instanceof User && $record->isAccountActive();
    }
}
