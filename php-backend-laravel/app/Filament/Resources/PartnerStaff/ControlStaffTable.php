<?php

declare(strict_types=1);

namespace App\Filament\Resources\PartnerStaff;

use App\Filament\Resources\AppUsers\Actions\UserActions;
use App\Filament\Resources\Partners\PartnerResource;
use App\Models\AdminAction;
use App\Models\User;
use Filament\Actions\Action;
use Filament\Actions\ActionGroup;
use Filament\Actions\BulkAction;
use Filament\Actions\BulkActionGroup;
use Filament\Actions\EditAction;
use Filament\Forms\Components\CheckboxList;
use Filament\Forms\Components\Select;
use Filament\Notifications\Notification;
use Filament\Schemas\Components\Utilities\Set;
use Filament\Tables\Columns\TextColumn;
use Filament\Tables\Filters\SelectFilter;
use Filament\Tables\Table;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Support\Collection;
use Symfony\Component\HttpFoundation\StreamedResponse;

/**
 * /control → Partner staff: every partner's desk and gate logins in one list, in plain
 * text (no pill per cell), with the account actions Haraan needs when a partner calls —
 * resend the set-password link, change what they can do, sign out, suspend or close.
 */
final class ControlStaffTable
{
    public static function configure(Table $table): Table
    {
        return $table
            ->defaultSort('created_at', 'desc')
            ->columns([
                TextColumn::make('name')
                    ->weight('semibold')
                    ->description(fn (User $r): ?string => $r->phone ?: $r->email)
                    ->searchable(['name', 'email', 'phone']),
                TextColumn::make('parentPartner.name')
                    ->label('Works for')
                    ->url(fn (User $r): ?string => $r->parent_partner_id ? PartnerResource::getUrl('view', ['record' => $r->parent_partner_id]) : null)
                    ->color('primary')
                    ->searchable(),
                TextColumn::make('role_preset')
                    ->label('Role')
                    ->getStateUsing(fn (User $r): string => PartnerStaffResource::presetOptions()[$r->staffRolePreset()] ?? 'Custom')
                    ->description(fn (User $r): string => self::canDo($r)),
                TextColumn::make('scope')
                    ->label('Where')
                    ->getStateUsing(fn (User $r): string => PartnerStaffResource::scopeLabel($r)),
                TextColumn::make('last_seen_at')
                    ->label('Last opened')
                    ->since()
                    ->placeholder('Never signed in')
                    ->sortable(),
                // Plain words; red only when blocked.
                TextColumn::make('status')
                    ->label('Account')
                    ->formatStateUsing(fn (?string $state, User $r): string => match (strtoupper((string) $state)) {
                        '', 'ACTIVE' => 'Active',
                        'SUSPENDED' => 'Suspended'.($r->suspended_until ? ' · until '.$r->suspended_until->format('j M') : ''),
                        'BANNED' => 'Closed',
                        'DELETED' => 'Removed by partner',
                        default => ucfirst(strtolower((string) $state)),
                    })
                    ->color(fn (?string $state): ?string => match (strtoupper((string) $state)) {
                        '', 'ACTIVE' => null,
                        'DELETED' => 'gray',
                        default => 'danger',
                    }),
                TextColumn::make('created_at')->label('Added')->date('j M Y')->sortable()->toggleable(isToggledHiddenByDefault: true),
            ])
            ->filters([
                SelectFilter::make('parent_partner_id')
                    ->label('Works for')
                    ->options(fn (): array => User::query()->where('role', 'PARTNER')->whereNull('parent_partner_id')
                        ->whereHas('deskStaff')->orderBy('name')->pluck('name', 'id')->all())
                    ->searchable(),
                SelectFilter::make('role_preset')
                    ->label('Role')
                    ->options(PartnerStaffResource::presetOptions())
                    ->query(function (Builder $query, array $data): Builder {
                        $key = $data['value'] ?? null;
                        if (! filled($key)) {
                            return $query;
                        }
                        $ids = (clone $query)->get(['id', 'staff_permissions'])
                            ->filter(fn (User $u): bool => $u->staffRolePreset() === $key)->pluck('id');

                        return $query->whereIn('id', $ids);
                    }),
                SelectFilter::make('state')
                    ->label('Account')
                    ->options(['active' => 'Active', 'never' => 'Never signed in', 'blocked' => 'Suspended or closed', 'removed' => 'Removed by partner'])
                    ->query(fn (Builder $query, array $data): Builder => match ($data['value'] ?? null) {
                        'active' => $query->whereRaw("upper(coalesce(status, 'ACTIVE')) = 'ACTIVE'"),
                        'never' => $query->whereNull('last_seen_at')->currentTeam(),
                        'removed' => $query->whereRaw("upper(status) = 'DELETED'"),
                        'blocked' => $query->whereRaw('upper(status) in (?, ?)', ['SUSPENDED', 'BANNED']),
                        default => $query,
                    }),
            ])
            ->recordUrl(fn (User $r): string => PartnerStaffResource::getUrl('edit', ['record' => $r]))
            ->recordActions([
                ActionGroup::make([
                    ActionGroup::make([
                        self::sendLink(),
                        self::changeRole(),
                        UserActions::whatsapp(),
                    ])->dropdown(false),
                    ActionGroup::make([
                        UserActions::signOut(),
                        UserActions::suspend(),
                        UserActions::reactivate(),
                        EditAction::make()->label('Edit details'),
                    ])->dropdown(false),
                ])->tooltip('More')->color('gray'),
            ])
            ->toolbarActions([
                BulkActionGroup::make([
                    ...array_values(array_filter(UserActions::bulk(), fn (BulkAction $a): bool => in_array($a->getName(), ['bulkSuspend', 'bulkReactivate', 'bulkSignOut'], true))),
                    self::bulkCsv(),
                ])->label('With selected'),
            ])
            ->emptyStateHeading('No partner staff')
            ->emptyStateDescription('Partners add desk and gate staff from their own app or console.');
    }

    /** "Bookings, Check-in" — what the role actually lets them do. */
    private static function canDo(User $r): string
    {
        $perms = array_map(fn (string $p): string => PartnerStaffResource::PERM_SHORT[$p] ?? ucfirst($p), $r->staff_permissions ?? []);

        return $perms === [] ? 'No access' : implode(', ', $perms);
    }

    public static function sendLink(): Action
    {
        return Action::make('sendSetPasswordLink')
            ->label('Send set-password link')
            ->icon('heroicon-m-envelope')
            ->requiresConfirmation()
            ->modalHeading('Send a set-password link?')
            ->modalDescription(fn (User $record): string => 'Emails a link to '.$record->email.' to choose a new password. It works for 60 minutes. Their current password keeps working until they use it.')
            ->modalSubmitActionLabel('Send')
            ->action(function (User $record): void {
                $ok = PartnerStaffResource::sendInvite($record);
                AdminAction::log('partner_staff.password_link_sent', [], $record);
                $ok
                    ? Notification::make()->success()->title('Link sent to '.$record->email)->send()
                    : Notification::make()->danger()->title('The email didn’t go out')->body('Check the email senders in Platform settings.')->send();
            });
    }

    public static function changeRole(): Action
    {
        return Action::make('changeRole')
            ->label('Change role')
            ->icon('heroicon-m-key')
            ->modalHeading(fn (User $record): string => 'What can '.($record->name ?: 'they').' do?')
            ->modalDescription('Takes effect the next time their app or console asks the server.')
            ->fillForm(fn (User $record): array => [
                'preset' => $record->staffRolePreset(),
                'permissions' => $record->staff_permissions ?? [],
            ])
            ->schema([
                Select::make('preset')
                    ->label('Role')
                    ->options(PartnerStaffResource::presetOptions())
                    ->selectablePlaceholder(false)
                    ->native(false)
                    ->live()
                    ->afterStateUpdated(function (?string $state, Set $set): void {
                        if ($state !== null && isset(User::STAFF_ROLE_PRESETS[$state])) {
                            $set('permissions', User::STAFF_ROLE_PRESETS[$state]['permissions']);
                        }
                    }),
                CheckboxList::make('permissions')
                    ->label('Can')
                    ->options(PartnerStaffResource::PERM_SHORT)
                    ->columns(2),
            ])
            ->action(function (array $data, User $record): void {
                $from = $record->staff_permissions ?? [];
                $to = array_values(array_intersect($data['permissions'] ?? [], User::STAFF_PERMISSIONS));
                $record->staff_permissions = $to;
                $record->save();
                AdminAction::log('partner_staff.permissions_changed', ['from' => $from, 'to' => $to], $record);
                Notification::make()->success()->title('Role saved')->send();
            });
    }

    private static function bulkCsv(): BulkAction
    {
        return BulkAction::make('bulkStaffCsv')
            ->label('Download CSV')
            ->icon('heroicon-m-arrow-down-tray')
            ->action(function (Collection $records): StreamedResponse {
                AdminAction::log('partner_staff.csv_exported', ['count' => $records->count()]);

                return response()->streamDownload(function () use ($records): void {
                    $out = fopen('php://output', 'w');
                    fputcsv($out, ['ID', 'Name', 'Works for', 'Role', 'Can', 'Phone', 'Email', 'Account', 'Last opened', 'Added']);
                    foreach ($records as $r) {
                        fputcsv($out, [
                            $r->id, $r->name, $r->parentPartner?->name,
                            PartnerStaffResource::presetOptions()[$r->staffRolePreset()] ?? 'Custom', self::canDo($r),
                            $r->phone, $r->email, $r->status, $r->last_seen_at?->format('Y-m-d H:i'), $r->created_at?->format('Y-m-d'),
                        ]);
                    }
                    fclose($out);
                }, 'haraan-partner-staff-'.now()->format('Ymd-His').'.csv', ['Content-Type' => 'text/csv']);
            });
    }
}
