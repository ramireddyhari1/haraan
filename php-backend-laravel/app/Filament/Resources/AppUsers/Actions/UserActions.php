<?php

declare(strict_types=1);

namespace App\Filament\Resources\AppUsers\Actions;

use App\Filament\Resources\AppUsers\AppUserResource;
use App\Models\AdminAction;
use App\Models\FeedRestriction;
use App\Models\MemberPlan;
use App\Models\MemberSubscription;
use App\Models\Notification as InboxNotice;
use App\Models\PlayerPost;
use App\Models\PlayerReport;
use App\Models\User;
use App\Models\XpAdjustment;
use App\Services\AccountMerger;
use App\Services\Membership\MemberEntitlements;
use App\Services\Membership\MemberSubscriptions;
use App\Services\PlayerXpLedgerService;
use App\Services\UserDataExport;
use App\Support\AdminWhatsApp;
use App\Support\JwtService;
use Filament\Actions\Action;
use Filament\Actions\BulkAction;
use Filament\Forms\Components\CheckboxList;
use Filament\Forms\Components\Select;
use Filament\Forms\Components\TextInput;
use Filament\Forms\Components\Textarea;
use Filament\Forms\Components\Toggle;
use Filament\Notifications\Notification;
use Filament\Schemas\Components\Text;
use Filament\Schemas\Components\Utilities\Get;
use Illuminate\Support\Carbon;
use Illuminate\Support\Collection;
use Illuminate\Support\HtmlString;
use Symfony\Component\HttpFoundation\StreamedResponse;

/**
 * Every operator action on an app user, built once and used in three places: the
 * profile page header, the ⋯ menu on each list row, and the bulk bar when rows are
 * ticked. Each one asks for a reason where the decision matters and writes it to the
 * audit log (AdminAction) against the account.
 *
 * Who may do what:
 *  - Super-admins and Operations: everything on the account and its moderation.
 *  - Super-admins only: memberships, data export and merging accounts.
 */
final class UserActions
{
    /** How long a suspension lasts. Keys are days; 'ban' never ends. */
    public const LENGTHS = [
        '1' => '24 hours',
        '3' => '3 days',
        '7' => '7 days',
        '30' => '30 days',
        'ban' => 'Permanently (ban)',
    ];

    // ── Account ─────────────────────────────────────────────────────────────

    public static function suspend(): Action
    {
        return Action::make('suspend')
            ->label('Suspend')
            ->icon('heroicon-m-no-symbol')
            ->color('danger')
            ->visible(fn (User $record): bool => self::canManage() && $record->isAccountActive() && ! self::isSelf($record))
            ->modalHeading(fn (User $record): string => 'Suspend '.self::name($record).'?')
            ->modalDescription('They are signed out on every device at once and cannot sign in until it ends. The reason is shown to them in the app.')
            ->modalSubmitActionLabel('Suspend')
            ->schema(self::suspendFields())
            ->action(function (array $data, User $record): void {
                self::applySuspension($record, $data);
                Notification::make()->success()->title(self::name($record).' suspended')
                    ->body(self::lengthSentence($data['length']))->send();
            });
    }

    public static function reactivate(): Action
    {
        return Action::make('reactivate')
            ->label('Lift suspension')
            ->icon('heroicon-m-check-circle')
            ->color('success')
            ->visible(fn (User $record): bool => self::canManage() && ! $record->isAccountActive()
                && strtoupper((string) $record->status) !== 'DELETED')
            ->requiresConfirmation()
            ->modalHeading(fn (User $record): string => 'Let '.self::name($record).' back in?')
            ->modalDescription(fn (User $record): string => filled($record->suspension_reason)
                ? 'Suspended for: '.$record->suspension_reason
                : 'They can sign in again straight away.')
            ->modalSubmitActionLabel('Lift suspension')
            ->action(function (User $record): void {
                self::applyReactivation($record);
                Notification::make()->success()->title(self::name($record).' can sign in again')->send();
            });
    }

    public static function signOut(): Action
    {
        return Action::make('signOutEverywhere')
            ->label('Sign out everywhere')
            ->icon('heroicon-m-arrow-right-on-rectangle')
            ->color('gray')
            ->visible(fn (): bool => self::canManage())
            ->requiresConfirmation()
            ->modalHeading('Sign out of every device?')
            ->modalDescription('Their app and website sessions end now. They can sign straight back in.')
            ->modalSubmitActionLabel('Sign out')
            ->action(function (User $record): void {
                $v = JwtService::revokeAllFor($record);
                AdminAction::log('user.sessions_revoked', ['token_version' => $v], $record);
                Notification::make()->success()->title('Signed out on every device')->send();
            });
    }

    public static function toggleVerified(): Action
    {
        return Action::make('toggleVerified')
            ->label(fn (User $record): string => $record->is_verified ? 'Remove blue tick' : 'Give blue tick')
            ->icon('heroicon-m-check-badge')
            ->color(fn (User $record): string => $record->is_verified ? 'gray' : 'info')
            ->visible(fn (): bool => self::canManage())
            ->requiresConfirmation()
            ->modalHeading(fn (User $record): string => $record->is_verified ? 'Remove the blue tick?' : 'Give '.self::name($record).' a blue tick?')
            ->modalDescription(fn (User $record): string => $record->is_verified
                ? 'The tick disappears from their name everywhere in the app.'
                : 'A blue tick shows beside their name on their profile, in matches and on the boards.')
            ->action(function (User $record): void {
                $record->is_verified = ! $record->is_verified;
                $record->save();
                AdminAction::log($record->is_verified ? 'user.verified' : 'user.unverified', [], $record);
                Notification::make()->success()->title($record->is_verified ? 'Blue tick given' : 'Blue tick removed')->send();
            });
    }

    // ── Player ──────────────────────────────────────────────────────────────

    public static function adjustXp(): Action
    {
        return Action::make('adjustXp')
            ->label('Adjust XP')
            ->icon('heroicon-m-plus-circle')
            ->color('gray')
            ->visible(fn (User $record): bool => self::canManage() && filled($record->player_id))
            ->modalHeading(fn (User $record): string => 'Adjust XP · '.self::name($record))
            ->modalDescription(fn (User $record): string => 'Now: '.number_format((int) $record->ranked_xp).' ranked, '
                .number_format((int) $record->casual_xp).' casual. Changes the all-time total and Hall of Fame; monthly boards are not touched.')
            ->modalSubmitActionLabel('Save')
            ->schema([
                Select::make('pool')->label('Which XP')->options(XpAdjustment::POOLS)->default('ranked')->required()->native(false),
                TextInput::make('amount')->label('Amount')->integer()->required()
                    ->minValue(-100000)->maxValue(100000)->notIn(['0'])
                    ->helperText('Use a minus sign to take XP away, e.g. -250.'),
                Textarea::make('reason')->label('Reason')->required()->maxLength(300)->rows(2)
                    ->helperText('Kept with the correction and in the audit log.'),
            ])
            ->action(function (array $data, User $record): void {
                $amount = (int) $data['amount'];
                XpAdjustment::query()->create([
                    'user_id' => $record->id,
                    'player_id' => (string) $record->player_id,
                    'pool' => $data['pool'],
                    'amount' => $amount,
                    'reason' => $data['reason'],
                    'created_by' => auth()->id(),
                ]);
                PlayerXpLedgerService::reaggregatePlayerXp((string) $record->player_id);
                AdminAction::log('user.xp_adjusted', ['pool' => $data['pool'], 'amount' => $amount, 'reason' => $data['reason']], $record);
                $record->refresh();
                Notification::make()->success()
                    ->title(($amount > 0 ? '+' : '').number_format($amount).' '.strtolower(XpAdjustment::POOLS[$data['pool']]))
                    ->body('Now '.number_format((int) $record->ranked_xp).' ranked, '.number_format((int) $record->casual_xp).' casual.')
                    ->send();
            });
    }

    // ── Messages ────────────────────────────────────────────────────────────

    public static function message(): Action
    {
        return Action::make('message')
            ->label('Send notification')
            ->icon('heroicon-m-bell')
            ->color('gray')
            ->visible(fn (): bool => self::canManage())
            ->modalHeading(fn (User $record): string => 'Notify '.self::name($record))
            ->modalDescription('Arrives as a push notification and stays in their Alerts inbox.')
            ->modalSubmitActionLabel('Send')
            ->schema(self::messageFields())
            ->action(function (array $data, User $record): void {
                self::sendNotice([$record->id], $data);
                AdminAction::log('user.notified', ['title' => $data['title']], $record);
                Notification::make()->success()->title('Sent to '.self::name($record))->send();
            });
    }

    /**
     * Send a WhatsApp from Haraan's business number, typed here — not wa.me on the
     * staff member's own phone. {@see AdminWhatsApp} picks free text or the template.
     */
    public static function whatsapp(): Action
    {
        return Action::make('whatsapp')
            ->label('Send WhatsApp')
            ->icon('heroicon-m-chat-bubble-oval-left')
            ->color('gray')
            ->visible(fn (User $record): bool => self::canManage() && AdminWhatsApp::number($record) !== null)
            ->modalHeading(fn (User $record): string => 'WhatsApp to '.self::name($record))
            ->modalDescription(fn (User $record): string => 'To +'.AdminWhatsApp::number($record)
                .', from Haraan\'s WhatsApp number. '.AdminWhatsApp::explain($record))
            ->modalSubmitActionLabel('Send')
            ->modalSubmitAction(fn (Action $action, User $record) => AdminWhatsApp::mode($record) === AdminWhatsApp::MODE_BLOCKED ? false : $action)
            ->extraModalFooterActions(fn (User $record): array => [
                Action::make('openWa')->label('Open in my WhatsApp instead')->color('gray')->link()
                    ->url('https://wa.me/'.AdminWhatsApp::number($record))->openUrlInNewTab(),
            ])
            ->schema(fn (User $record): array => AdminWhatsApp::mode($record) === AdminWhatsApp::MODE_BLOCKED ? [] : [
                Textarea::make('message')->label('Message')->required()->rows(5)
                    ->maxLength(AdminWhatsApp::mode($record) === AdminWhatsApp::MODE_TEXT ? 4000 : 900),
            ])
            ->action(function (User $record, array $data, Action $action): void {
                $mode = AdminWhatsApp::send($record, (string) ($data['message'] ?? ''), auth()->user());
                if ($mode === null) {
                    Notification::make()->danger()->title('Not sent')
                        ->body('WhatsApp didn\'t take it. Platform → Messaging shows the reason.')->send();
                    $action->halt();
                }
                Notification::make()->success()->title('Sent on WhatsApp')
                    ->body($mode === AdminWhatsApp::MODE_TEMPLATE ? 'Sent inside the Haraan team message.' : null)->send();
            });
    }

    // ── Membership ──────────────────────────────────────────────────────────

    public static function grantMembership(): Action
    {
        return Action::make('grantMembership')
            ->label('Give free membership')
            ->icon('heroicon-m-gift')
            ->color('gray')
            ->visible(fn (User $record): bool => self::isSuper() && self::membership($record) === null)
            ->modalHeading(fn (User $record): string => 'Free membership for '.self::name($record))
            ->modalDescription('No payment is taken. It ends by itself on the date you pick.')
            ->modalSubmitActionLabel('Give membership')
            ->schema([
                Select::make('plan_id')->label('Plan')->required()->native(false)
                    ->options(fn (): array => MemberPlan::query()->where('is_active', true)->where('is_default', false)
                        ->orderBy('rank')->pluck('name', 'id')->all()),
                Select::make('days')->label('For')->required()->native(false)->default('30')
                    ->options(['7' => '7 days', '30' => '30 days', '90' => '3 months', '365' => '1 year', 'forever' => 'No end date']),
                Textarea::make('note')->label('Reason')->required()->maxLength(255)->rows(2),
            ])
            ->action(function (array $data, User $record): void {
                $plan = MemberPlan::query()->findOrFail($data['plan_id']);
                $until = $data['days'] === 'forever' ? null : Carbon::now()->addDays((int) $data['days']);
                app(MemberSubscriptions::class)->grant($record, $plan, $until, auth()->user(), (string) $data['note']);
                MemberEntitlements::flush((int) $record->id);
                AdminAction::log('user.membership_granted', ['plan' => $plan->code, 'until' => $until?->toIso8601String(), 'note' => $data['note']], $record);
                Notification::make()->success()->title($plan->name.' given')
                    ->body($until ? 'Until '.$until->format('j M Y') : 'No end date')->send();
            });
    }

    public static function extendMembership(): Action
    {
        return Action::make('extendMembership')
            ->label('Extend free membership')
            ->icon('heroicon-m-calendar-days')
            ->color('gray')
            ->visible(fn (User $record): bool => self::isSuper()
                && self::membership($record)?->provider === MemberSubscription::PROVIDER_ADMIN)
            ->modalHeading('Extend membership')
            ->modalDescription(fn (User $record): string => ($e = self::membership($record)?->current_period_end)
                ? 'Ends '.$e->format('j M Y').' now.' : 'Has no end date now.')
            ->schema([
                Select::make('days')->label('Add')->required()->native(false)->default('30')
                    ->options(['7' => '7 days', '30' => '30 days', '90' => '3 months', '365' => '1 year', 'forever' => 'Remove the end date']),
            ])
            ->action(function (array $data, User $record): void {
                $sub = self::membership($record);
                if ($sub === null) {
                    return;
                }
                $from = $sub->current_period_end && $sub->current_period_end->isFuture() ? $sub->current_period_end->copy() : Carbon::now();
                $until = $data['days'] === 'forever' ? null : $from->addDays((int) $data['days']);
                app(MemberSubscriptions::class)->extendGrant($sub, $until, auth()->user());
                MemberEntitlements::flush((int) $record->id);
                AdminAction::log('user.membership_extended', ['until' => $until?->toIso8601String()], $record);
                Notification::make()->success()->title('Extended')->body($until ? 'Until '.$until->format('j M Y') : 'No end date')->send();
            });
    }

    public static function endMembership(): Action
    {
        return Action::make('endMembership')
            ->label(fn (User $record): string => self::membership($record)?->provider === MemberSubscription::PROVIDER_ADMIN
                ? 'End free membership' : 'Cancel paid membership')
            ->icon('heroicon-m-x-circle')
            ->color('danger')
            ->visible(fn (User $record): bool => self::isSuper() && self::membership($record) !== null)
            ->modalHeading('End this membership?')
            ->modalDescription(fn (User $record): string => self::membership($record)?->provider === MemberSubscription::PROVIDER_ADMIN
                ? 'It ends now and they go back to the free plan.'
                : 'Their Razorpay subscription is cancelled at the end of the period they have paid for. No refund is made here.')
            ->schema([Textarea::make('reason')->label('Reason')->required()->maxLength(255)->rows(2)])
            ->action(function (array $data, User $record): void {
                $sub = self::membership($record);
                if ($sub === null) {
                    return;
                }
                $svc = app(MemberSubscriptions::class);
                $sub->provider === MemberSubscription::PROVIDER_ADMIN
                    ? $svc->revokeGrant($sub, auth()->user(), (string) $data['reason'])
                    : $svc->cancelSubscription($sub, true, auth()->user());
                MemberEntitlements::flush((int) $record->id);
                AdminAction::log('user.membership_ended', ['provider' => $sub->provider, 'reason' => $data['reason']], $record);
                Notification::make()->success()->title('Membership ended')->send();
            });
    }

    // ── Moderation ──────────────────────────────────────────────────────────

    public static function limitFeed(): Action
    {
        return Action::make('limitFeed')
            ->label('Limit posting')
            ->icon('heroicon-m-speaker-x-mark')
            ->color('gray')
            ->visible(fn (): bool => self::canManage())
            ->modalHeading(fn (User $record): string => 'Limit '.self::name($record).' on the Home feed')
            ->modalDescription('Softer than a suspension: they can still sign in, play and book.')
            ->modalSubmitActionLabel('Apply')
            ->schema([
                CheckboxList::make('types')->label('What to stop')->options(FeedRestriction::TYPES)->required(),
                Select::make('days')->label('For')->required()->native(false)->default('7')
                    ->options(['1' => '24 hours', '7' => '7 days', '30' => '30 days', 'forever' => 'Until lifted']),
                Textarea::make('reason')->label('Reason')->required()->maxLength(300)->rows(2),
            ])
            ->action(function (array $data, User $record): void {
                $until = $data['days'] === 'forever' ? null : now()->addDays((int) $data['days']);
                foreach ($data['types'] as $type) {
                    FeedRestriction::query()->create([
                        'user_id' => $record->id, 'type' => $type, 'until' => $until,
                        'reason' => $data['reason'], 'created_by' => auth()->id(),
                    ]);
                }
                AdminAction::log('user.feed_limited', ['types' => $data['types'], 'until' => $until?->toIso8601String(), 'reason' => $data['reason']], $record);
                Notification::make()->success()->title('Limits applied')->send();
            });
    }

    public static function liftFeedLimits(): Action
    {
        return Action::make('liftFeedLimits')
            ->label('Lift posting limits')
            ->icon('heroicon-m-speaker-wave')
            ->color('gray')
            ->visible(fn (User $record): bool => self::canManage()
                && FeedRestriction::query()->active()->where('user_id', $record->id)->exists())
            ->requiresConfirmation()
            ->modalHeading('Lift every posting limit?')
            ->modalDescription(fn (User $record): string => 'Active now: '.FeedRestriction::query()->active()->where('user_id', $record->id)
                ->pluck('type')->map(fn ($t) => FeedRestriction::TYPES[$t] ?? $t)->implode(', ').'.')
            ->action(function (User $record): void {
                $n = FeedRestriction::query()->active()->where('user_id', $record->id)
                    ->update(['lifted_at' => now(), 'lifted_by' => auth()->id()]);
                AdminAction::log('user.feed_limits_lifted', ['count' => $n], $record);
                Notification::make()->success()->title('Limits lifted')->send();
            });
    }

    public static function closeReports(): Action
    {
        return Action::make('closeReports')
            ->label(fn (User $record): string => 'Close reports ('.self::openReports($record).')')
            ->icon('heroicon-m-flag')
            ->color('gray')
            ->visible(fn (User $record): bool => self::canManage() && self::openReports($record) > 0)
            ->modalHeading('Close the open reports against this player')
            ->modalDescription('Records who decided and when. This does not change their account; suspend or limit them separately.')
            ->schema([
                Select::make('outcome')->label('Outcome')->required()->native(false)
                    ->options(['actioned' => 'Acted on', 'dismissed' => 'Dismissed — nothing wrong']),
            ])
            ->action(function (array $data, User $record): void {
                $n = PlayerReport::query()->where('reported_id', $record->id)->where('status', 'open')
                    ->update(['status' => $data['outcome'], 'reviewed_at' => now(), 'reviewed_by' => auth()->id()]);
                AdminAction::log('user.reports_closed', ['count' => $n, 'outcome' => $data['outcome']], $record);
                Notification::make()->success()->title($n.' report'.($n === 1 ? '' : 's').' closed')->send();
            });
    }

    public static function hidePosts(): Action
    {
        return Action::make('hidePosts')
            ->label(fn (User $record): string => 'Hide all posts ('.self::visiblePosts($record).')')
            ->icon('heroicon-m-eye-slash')
            ->color('danger')
            ->visible(fn (User $record): bool => self::canManage() && self::visiblePosts($record) > 0)
            ->modalHeading('Hide every post by this player?')
            ->modalDescription('Their posts and photos stop showing anywhere. They can be shown again one by one from Home feed → Posts.')
            ->schema([Textarea::make('reason')->label('Reason')->required()->maxLength(300)->rows(2)])
            ->action(function (array $data, User $record): void {
                $n = PlayerPost::query()->where('user_id', $record->id)->where('status', PlayerPost::STATUS_VISIBLE)
                    ->update([
                        'status' => PlayerPost::STATUS_HIDDEN, 'moderated_by' => auth()->id(),
                        'moderated_at' => now(), 'moderation_reason' => $data['reason'],
                    ]);
                AdminAction::log('user.posts_hidden', ['count' => $n, 'reason' => $data['reason']], $record);
                Notification::make()->success()->title($n.' post'.($n === 1 ? '' : 's').' hidden')->send();
            });
    }

    // ── Data ────────────────────────────────────────────────────────────────

    public static function exportData(): Action
    {
        return Action::make('exportData')
            ->label('Download their data')
            ->icon('heroicon-m-arrow-down-tray')
            ->color('gray')
            ->visible(fn (): bool => self::isSuper())
            ->requiresConfirmation()
            ->modalHeading('Download everything we hold about this person?')
            ->modalDescription('One JSON file: profile, bookings, payments, matches, posts, memberships and the rest. Passwords, tokens and the team\'s internal notes are left out. The download is recorded in the audit log.')
            ->modalSubmitActionLabel('Download')
            ->action(function (User $record): StreamedResponse {
                $data = app(UserDataExport::class)->build($record);
                AdminAction::log('user.data_exported', ['tables' => count($data['data'])], $record);
                $file = 'haraan-'.($record->player_id ?: 'user-'.$record->id).'-'.now()->format('Ymd').'.json';

                return response()->streamDownload(
                    fn () => print (json_encode($data, JSON_PRETTY_PRINT | JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES)),
                    $file,
                    ['Content-Type' => 'application/json'],
                );
            });
    }

    public static function merge(): Action
    {
        return Action::make('mergeDuplicate')
            ->label('Merge duplicate account')
            ->icon('heroicon-m-arrows-pointing-in')
            ->color('danger')
            ->visible(fn (User $record): bool => self::isSuper() && $record->isAccountActive())
            ->modalHeading(fn (User $record): string => 'Merge a duplicate into '.self::name($record))
            ->modalDescription('Pick the OTHER account this person made. Its bookings, payments, matches, XP, posts, follows, chats and memberships move here; then it is erased and can never sign in again. This cannot be undone.')
            ->modalSubmitActionLabel('Merge and erase the duplicate')
            ->schema([
                Select::make('duplicate_id')
                    ->label('Duplicate account')
                    ->required()
                    ->searchable()
                    ->live()
                    ->getSearchResultsUsing(fn (string $search, User $record): array => AppUserResource::getEloquentQuery()
                        ->whereKeyNot($record->id)
                        ->whereRaw('upper(coalesce(status, \'\')) != ?', ['DELETED'])
                        ->where(fn ($q) => $q->where('name', 'like', "%{$search}%")->orWhere('phone', 'like', "%{$search}%")
                            ->orWhere('email', 'like', "%{$search}%")->orWhere('player_id', 'like', "%{$search}%")
                            ->orWhere('username', 'like', "%{$search}%"))
                        ->limit(20)->get()
                        ->mapWithKeys(fn (User $u): array => [$u->id => self::pickerLabel($u)])->all())
                    ->getOptionLabelUsing(fn ($value): string => ($u = User::query()->find($value)) ? self::pickerLabel($u) : (string) $value)
                    ->helperText('Search by name, phone, email, username or Player ID.'),
                Text::make(function (Get $get, User $record): HtmlString {
                    $dup = $get('duplicate_id') ? User::query()->find($get('duplicate_id')) : null;
                    if ($dup === null) {
                        return new HtmlString('');
                    }
                    $rows = app(AccountMerger::class)->preview($dup, $record);
                    if ($rows === []) {
                        return new HtmlString('<p style="font-size:13px;color:#64748b">Nothing to move — that account has no bookings, matches or posts.</p>');
                    }
                    $li = collect($rows)->map(fn ($n, $k) => '<tr><td style="padding:2px 12px 2px 0;color:#475569">'.e(str_replace(['_', '.'], [' ', ' → '], $k))
                        .'</td><td style="text-align:right;font-variant-numeric:tabular-nums">'.number_format($n).'</td></tr>')->implode('');

                    return new HtmlString('<p style="font-size:13px;margin:0 0 6px;color:#0f172a">Rows that will move here:</p><table style="font-size:13px">'.$li.'</table>');
                }),
                Toggle::make('confirm')->label('I have checked this is the same person')->accepted()->required(),
                Textarea::make('reason')->label('Reason')->required()->maxLength(300)->rows(2),
            ])
            ->action(function (array $data, User $record): void {
                $dup = User::query()->findOrFail($data['duplicate_id']);
                try {
                    $result = app(AccountMerger::class)->merge($dup, $record);
                } catch (\InvalidArgumentException $e) {
                    Notification::make()->danger()->title('Not merged')->body($e->getMessage())->send();

                    return;
                }
                AdminAction::log('user.merged', ['duplicate_id' => $dup->id, 'reason' => $data['reason']] + $result, $record);
                Notification::make()->success()->title('Merged')
                    ->body(array_sum($result['moved']).' rows moved; the duplicate was erased.')->persistent()->send();
            });
    }

    // ── Bulk (list) ─────────────────────────────────────────────────────────

    /** @return list<BulkAction> */
    public static function bulk(): array
    {
        return [
            BulkAction::make('bulkNotify')
                ->label('Send notification')
                ->icon('heroicon-m-bell')
                ->visible(fn (): bool => self::canManage())
                ->modalHeading('Notify the selected users')
                ->modalDescription('Each gets a push notification and an Alerts inbox entry.')
                ->schema(self::messageFields())
                ->deselectRecordsAfterCompletion()
                ->action(function (array $data, Collection $records): void {
                    self::sendNotice($records->pluck('id')->all(), $data);
                    AdminAction::log('users.bulk_notified', ['count' => $records->count(), 'title' => $data['title']]);
                    Notification::make()->success()->title('Sent to '.$records->count().' users')->send();
                }),

            BulkAction::make('bulkSuspend')
                ->label('Suspend')
                ->icon('heroicon-m-no-symbol')
                ->color('danger')
                ->visible(fn (): bool => self::canManage())
                ->modalHeading('Suspend the selected users')
                ->modalDescription('Each is signed out at once and shown the reason. You and staff accounts are skipped.')
                ->schema(self::suspendFields())
                ->deselectRecordsAfterCompletion()
                ->action(function (array $data, Collection $records): void {
                    $n = 0;
                    foreach ($records as $u) {
                        if ($u->isAccountActive() && ! self::isSelf($u)) {
                            self::applySuspension($u, $data);
                            $n++;
                        }
                    }
                    Notification::make()->success()->title($n.' suspended')->body(self::lengthSentence($data['length']))->send();
                }),

            BulkAction::make('bulkReactivate')
                ->label('Lift suspension')
                ->icon('heroicon-m-check-circle')
                ->visible(fn (): bool => self::canManage())
                ->requiresConfirmation()
                ->deselectRecordsAfterCompletion()
                ->action(function (Collection $records): void {
                    $n = 0;
                    foreach ($records as $u) {
                        if (! $u->isAccountActive() && strtoupper((string) $u->status) !== 'DELETED') {
                            self::applyReactivation($u);
                            $n++;
                        }
                    }
                    Notification::make()->success()->title($n.' can sign in again')->send();
                }),

            BulkAction::make('bulkVerify')
                ->label('Give blue tick')
                ->icon('heroicon-m-check-badge')
                ->visible(fn (): bool => self::canManage())
                ->requiresConfirmation()
                ->deselectRecordsAfterCompletion()
                ->action(fn (Collection $records) => self::bulkVerified($records, true)),

            BulkAction::make('bulkUnverify')
                ->label('Remove blue tick')
                ->icon('heroicon-m-x-mark')
                ->visible(fn (): bool => self::canManage())
                ->requiresConfirmation()
                ->deselectRecordsAfterCompletion()
                ->action(fn (Collection $records) => self::bulkVerified($records, false)),

            BulkAction::make('bulkSignOut')
                ->label('Sign out everywhere')
                ->icon('heroicon-m-arrow-right-on-rectangle')
                ->visible(fn (): bool => self::canManage())
                ->requiresConfirmation()
                ->deselectRecordsAfterCompletion()
                ->action(function (Collection $records): void {
                    foreach ($records as $u) {
                        JwtService::revokeAllFor($u);
                        AdminAction::log('user.sessions_revoked', ['bulk' => true], $u);
                    }
                    Notification::make()->success()->title($records->count().' signed out')->send();
                }),

            BulkAction::make('bulkCsv')
                ->label('Download CSV')
                ->icon('heroicon-m-arrow-down-tray')
                ->visible(fn (): bool => self::canManage())
                ->action(function (Collection $records): StreamedResponse {
                    AdminAction::log('users.csv_exported', ['count' => $records->count()]);
                    $pii = self::isSuper();

                    return response()->streamDownload(function () use ($records, $pii): void {
                        $out = fopen('php://output', 'w');
                        fputcsv($out, array_merge(['Player ID', 'Name', 'Username'], $pii ? ['Phone', 'Email'] : [],
                            ['District', 'State', 'Status', 'Blue tick', 'Ranked XP', 'Casual XP', 'Bookings', 'Spend (INR)', 'Joined', 'Last seen']));
                        foreach ($records as $u) {
                            fputcsv($out, array_merge(
                                [$u->player_id, $u->name, $u->username],
                                $pii ? [$u->phone, \App\Support\ContactPrefill::isRealEmail($u->email) ? $u->email : ''] : [],
                                [$u->district, $u->state, $u->status, $u->is_verified ? 'yes' : '', (int) $u->ranked_xp, (int) $u->casual_xp,
                                    (int) $u->bookings_count, (float) $u->lifetime_spend, $u->created_at?->format('Y-m-d'), $u->last_seen_at?->format('Y-m-d H:i')],
                            ));
                        }
                        fclose($out);
                    }, 'haraan-users-'.now()->format('Ymd-His').'.csv', ['Content-Type' => 'text/csv']);
                }),
        ];
    }

    // ── Shared pieces ───────────────────────────────────────────────────────

    /** @return list<\Filament\Schemas\Components\Component|\Filament\Forms\Components\Field> */
    private static function suspendFields(): array
    {
        return [
            Select::make('length')->label('For')->options(self::LENGTHS)->default('7')->required()->native(false),
            Textarea::make('reason')->label('Reason — shown to them')->required()->maxLength(300)->rows(2)
                ->placeholder('e.g. Abusive messages to other players'),
        ];
    }

    /** @return list<\Filament\Forms\Components\Field> */
    private static function messageFields(): array
    {
        return [
            TextInput::make('title')->label('Title')->required()->maxLength(80),
            Textarea::make('body')->label('Message')->required()->maxLength(500)->rows(3),
            TextInput::make('deep_link')->label('Opens (optional)')->maxLength(255)
                ->placeholder('haraan://… or https://haraan.app/…')
                ->rule('regex:/^(haraan:\/\/|https:\/\/(www\.)?haraan\.app\/)/'),
        ];
    }

    /** @param array{length:string,reason:string} $data */
    private static function applySuspension(User $user, array $data): void
    {
        $ban = (string) $data['length'] === 'ban';
        $user->status = $ban ? 'BANNED' : 'SUSPENDED';
        $user->suspension_reason = mb_substr(trim((string) $data['reason']), 0, 300);
        $user->suspended_until = $ban ? null : now()->addDays((int) $data['length']);
        $user->suspended_at = now();
        $user->save(); // the model's saving hook signs them out everywhere

        AdminAction::log($ban ? 'user.banned' : 'user.suspended', [
            'reason' => $user->suspension_reason,
            'until' => $user->suspended_until?->toIso8601String(),
        ], $user);
    }

    private static function applyReactivation(User $user): void
    {
        $was = ['status' => $user->status, 'reason' => $user->suspension_reason];
        $user->status = 'ACTIVE';
        $user->save(); // clears reason and end date

        AdminAction::log('user.reactivated', $was, $user);
    }

    /** @param list<int> $userIds */
    private static function sendNotice(array $userIds, array $data): void
    {
        foreach ($userIds as $id) {
            InboxNotice::query()->create([
                'title' => $data['title'],
                'body' => $data['body'],
                'deep_link' => filled($data['deep_link'] ?? null) ? $data['deep_link'] : null,
                'audience_type' => 'user',
                'audience_value' => (string) $id,
                'status' => 'sent',
                'source' => 'composer',
            ]);
        }
    }

    private static function bulkVerified(Collection $records, bool $on): void
    {
        $n = 0;
        foreach ($records as $u) {
            if ((bool) $u->is_verified !== $on) {
                $u->is_verified = $on;
                $u->save();
                AdminAction::log($on ? 'user.verified' : 'user.unverified', ['bulk' => true], $u);
                $n++;
            }
        }
        Notification::make()->success()->title($on ? "Blue tick given to {$n}" : "Blue tick removed from {$n}")->send();
    }

    public static function membership(User $user): ?MemberSubscription
    {
        return app(MemberEntitlements::class)->activeSubscription($user);
    }

    public static function openReports(User $user): int
    {
        return PlayerReport::query()->where('reported_id', $user->id)->where('status', 'open')->count();
    }

    public static function visiblePosts(User $user): int
    {
        return PlayerPost::query()->where('user_id', $user->id)->where('status', PlayerPost::STATUS_VISIBLE)->count();
    }

    private static function lengthSentence(string|int $length): string
    {
        // Select keys that look like numbers arrive as ints.
        $length = (string) $length;

        return $length === 'ban' ? 'Banned until someone lifts it.' : 'Lifts by itself after '.self::LENGTHS[$length].'.';
    }

    private static function pickerLabel(User $u): string
    {
        $contact = $u->phone ?: (\App\Support\ContactPrefill::isRealEmail($u->email) ? $u->email : '');

        return trim(($u->name ?: 'Unnamed').' · '.($u->player_id ?: '#'.$u->id).($contact ? ' · '.$contact : ''));
    }

    private static function name(User $u): string
    {
        return (string) ($u->name ?: 'this user');
    }

    private static function isSelf(User $u): bool
    {
        return (int) auth()->id() === (int) $u->id;
    }

    private static function canManage(): bool
    {
        $u = auth()->user();

        return $u !== null && ($u->isSuperAdmin() || $u->hasRoleEither(['OPS']));
    }

    private static function isSuper(): bool
    {
        return auth()->user()?->isSuperAdmin() ?? false;
    }
}
