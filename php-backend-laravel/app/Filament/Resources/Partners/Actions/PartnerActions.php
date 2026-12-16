<?php

declare(strict_types=1);

namespace App\Filament\Resources\Partners\Actions;

use App\Filament\Resources\AppUsers\Actions\UserActions;
use App\Filament\Resources\Users\UserResource;
use App\Models\AdminAction;
use App\Models\PartnerManager;
use App\Models\User;
use App\Support\JwtService;
use App\Support\PartnerUpdates;
use Filament\Actions\Action;
use Filament\Actions\BulkAction;
use Filament\Forms\Components\Select;
use Filament\Forms\Components\TextInput;
use Filament\Forms\Components\Textarea;
use Filament\Notifications\Notification;
use Illuminate\Support\Collection;
use Illuminate\Support\Facades\DB;
use Symfony\Component\HttpFoundation\StreamedResponse;

/**
 * Operator actions that only make sense for a partner. Account actions that work the
 * same for anyone (suspend with a reason, lift, sign out, WhatsApp) come from
 * {@see UserActions} so the two pages behave alike.
 *
 * The Partners resource is super-admin only, so these don't add their own gate.
 */
final class PartnerActions
{
    /**
     * A note from Haraan in the partner's updates feed — the partner app's bell, a push,
     * and WhatsApp (through PartnerUpdates, which already does all three).
     */
    public static function message(): Action
    {
        return Action::make('messagePartner')
            ->label('Send update')
            ->icon('heroicon-m-bell')
            ->color('gray')
            ->visible(fn (User $record): bool => $record->parent_partner_id === null)
            ->modalHeading(fn (User $record): string => 'Send '.($record->name ?: 'this partner').' an update')
            ->modalDescription('Shows in their partner app’s updates, as a push, and on WhatsApp.')
            ->modalSubmitActionLabel('Send')
            ->schema(self::messageFields())
            ->action(function (array $data, User $record): void {
                $ok = self::sendUpdate($record, $data);
                $ok
                    ? Notification::make()->success()->title('Sent to '.$record->name)->send()
                    : Notification::make()->danger()->title('Not sent')->body('This account can’t receive partner updates.')->send();
            });
    }

    public static function assignManager(): Action
    {
        return Action::make('assignManager')
            ->label(fn (User $record): string => $record->partnerManager?->manager_id ? 'Change Haraan manager' : 'Assign Haraan manager')
            ->icon('heroicon-m-user-circle')
            ->color('gray')
            ->visible(fn (User $record): bool => $record->parent_partner_id === null)
            ->modalHeading('Haraan manager')
            ->modalDescription('The employee shown on top of their Venues screen, with Call and WhatsApp.')
            ->fillForm(fn (User $record): array => ['manager_id' => $record->partnerManager?->manager_id])
            ->schema([self::managerSelect()])
            ->action(function (array $data, User $record): void {
                self::setManager($record, $data['manager_id'] ?? null);
                Notification::make()->success()->title(filled($data['manager_id'] ?? null) ? 'Manager assigned' : 'Manager removed')->send();
            });
    }

    /** Sign out every desk-staff login under this partner (not the owner). */
    public static function signOutDesk(): Action
    {
        return Action::make('signOutDesk')
            ->label(fn (User $record): string => 'Sign out desk staff ('.$record->deskStaff()->count().')')
            ->icon('heroicon-m-arrow-right-on-rectangle')
            ->color('gray')
            ->visible(fn (User $record): bool => $record->parent_partner_id === null && $record->deskStaff()->exists())
            ->requiresConfirmation()
            ->modalHeading('Sign out all their desk staff?')
            ->modalDescription('Every desk-staff login under this partner ends now. They can sign straight back in.')
            ->action(function (User $record): void {
                $n = 0;
                foreach ($record->deskStaff()->get() as $staff) {
                    JwtService::revokeAllFor($staff);
                    $n++;
                }
                AdminAction::log('partner.desk_signed_out', ['count' => $n], $record);
                Notification::make()->success()->title($n.' desk '.str('login')->plural($n).' signed out')->send();
            });
    }

    /** @return list<BulkAction> */
    public static function bulk(): array
    {
        return [
            BulkAction::make('bulkMessage')
                ->label('Send update')
                ->icon('heroicon-m-bell')
                ->modalHeading('Send the selected partners an update')
                ->modalDescription('Desk-staff accounts in the selection are skipped.')
                ->schema(self::messageFields())
                ->deselectRecordsAfterCompletion()
                ->action(function (array $data, Collection $records): void {
                    $n = 0;
                    foreach ($records as $p) {
                        $n += self::sendUpdate($p, $data) ? 1 : 0;
                    }
                    Notification::make()->success()->title('Sent to '.$n.' '.str('partner')->plural($n))->send();
                }),

            BulkAction::make('bulkManager')
                ->label('Assign Haraan manager')
                ->icon('heroicon-m-user-circle')
                ->schema([self::managerSelect()])
                ->deselectRecordsAfterCompletion()
                ->action(function (array $data, Collection $records): void {
                    $n = 0;
                    foreach ($records as $p) {
                        if ($p->parent_partner_id === null) {
                            self::setManager($p, $data['manager_id'] ?? null);
                            $n++;
                        }
                    }
                    Notification::make()->success()->title('Updated '.$n.' '.str('partner')->plural($n))->send();
                }),

            ...array_values(array_filter(UserActions::bulk(), fn (BulkAction $a): bool => in_array($a->getName(), ['bulkSuspend', 'bulkReactivate', 'bulkSignOut'], true))),

            BulkAction::make('bulkPartnerCsv')
                ->label('Download CSV')
                ->icon('heroicon-m-arrow-down-tray')
                ->action(function (Collection $records): StreamedResponse {
                    AdminAction::log('partners.csv_exported', ['count' => $records->count()]);
                    $settlement = app(\App\Services\PartnerSettlement::class);

                    return response()->streamDownload(function () use ($records, $settlement): void {
                        $out = fopen('php://output', 'w');
                        fputcsv($out, ['ID', 'Name', 'Type', 'Phone', 'Email', 'Status', 'Venues', 'Events', 'Owed now (INR)', 'Payout account', 'Haraan manager', 'Joined']);
                        foreach ($records as $p) {
                            $acct = $p->payoutAccount;
                            fputcsv($out, [
                                $p->id, $p->name, \App\Support\PartnerLane::typeLabel($p->partner_type), $p->phone,
                                \App\Support\ContactPrefill::isRealEmail($p->email) ? $p->email : '', $p->status,
                                $p->venues()->count(), $p->events()->count(),
                                $p->parent_partner_id ? '' : round($settlement->available($p->id)),
                                $acct === null ? 'none' : ($acct->verified_at ? 'verified' : 'not verified'),
                                $p->partnerManager?->manager?->name, $p->created_at?->format('Y-m-d'),
                            ]);
                        }
                        fclose($out);
                    }, 'haraan-partners-'.now()->format('Ymd-His').'.csv', ['Content-Type' => 'text/csv']);
                }),
        ];
    }

    // ── Shared pieces ───────────────────────────────────────────────────────

    /** @return list<\Filament\Forms\Components\Field> */
    private static function messageFields(): array
    {
        return [
            TextInput::make('title')->label('Title')->required()->maxLength(120),
            Textarea::make('body')->label('Message')->required()->maxLength(500)->rows(3),
            Select::make('screen')->label('Opens')->native(false)->default('home')
                ->options(['home' => 'Home', 'venues' => 'Venues', 'payouts' => 'Payouts', 'account' => 'Account']),
        ];
    }

    private static function managerSelect(): Select
    {
        return Select::make('manager_id')
            ->label('Employee')
            ->options(fn (): array => User::query()
                ->whereIn(DB::raw('upper(role)'), UserResource::STAFF_ROLES)
                ->orderBy('name')->pluck('name', 'id')->all())
            ->searchable()
            ->placeholder('Nobody — show plain Haraan support');
    }

    private static function setManager(User $partner, mixed $managerId): void
    {
        $managerId = filled($managerId) ? (int) $managerId : null;
        $row = PartnerManager::query()->firstOrNew(['partner_id' => $partner->id]);
        $from = $row->manager_id;
        $row->manager_id = $managerId;
        if (! $row->exists) {
            $row->is_visible = true;
        }
        $row->save();
        AdminAction::log('partner.manager_set', ['from' => $from, 'to' => $managerId], $partner);
    }

    /** @param array{title:string,body:string,screen?:string} $data */
    private static function sendUpdate(User $partner, array $data): bool
    {
        if ($partner->parent_partner_id !== null) {
            return false;
        }
        // Its own audit row doubles as the update's subject, so two messages sent a minute
        // apart stay two messages (PartnerUpdates merges repeats about the same subject).
        $log = AdminAction::query()->create([
            'user_id' => auth()->id(),
            'action' => 'partner.messaged',
            'subject_type' => 'User',
            'subject_id' => $partner->id,
            'meta' => ['title' => $data['title']],
            'ip' => request()->ip(),
        ]);

        return PartnerUpdates::record(
            (int) $partner->id, 'message', $data['title'], $data['body'], $data['screen'] ?? 'home', $log,
        ) !== null;
    }
}
