<?php

declare(strict_types=1);

namespace App\Filament\Resources\PartnerStaff\Pages;

use App\Filament\Resources\PartnerStaff\PartnerStaffResource;
use App\Models\User;
use Filament\Actions\Action;
use Filament\Notifications\Notification;
use Filament\Resources\Pages\EditRecord;
use Filament\Support\Icons\Heroicon;

class EditPartnerStaff extends EditRecord
{
    protected static string $resource = PartnerStaffResource::class;

    protected function getHeaderActions(): array
    {
        if (PartnerStaffResource::onControl()) {
            // No Delete: their shift and cash-drawer history goes with the row.
            return [
                \App\Filament\Resources\AppUsers\Actions\UserActions::reactivate(),
                \Filament\Actions\ActionGroup::make([
                    \Filament\Actions\ActionGroup::make([
                        \App\Filament\Resources\PartnerStaff\ControlStaffTable::sendLink(),
                        \App\Filament\Resources\AppUsers\Actions\UserActions::whatsapp(),
                    ])->dropdown(false),
                    \Filament\Actions\ActionGroup::make([
                        \App\Filament\Resources\AppUsers\Actions\UserActions::signOut(),
                        \App\Filament\Resources\AppUsers\Actions\UserActions::suspend(),
                    ])->dropdown(false),
                ])->label('Account')->icon('heroicon-m-user')->color('gray')->button(),
                Action::make('openPartner')
                    ->label('Open partner')
                    ->icon('heroicon-m-arrow-top-right-on-square')
                    ->color('gray')
                    ->visible(fn (): bool => $this->record->parent_partner_id !== null)
                    ->url(fn (): string => \App\Filament\Resources\Partners\PartnerResource::getUrl('view', ['record' => $this->record->parent_partner_id])),
            ];
        }

        return [
            Action::make('resendInvite')
                ->label('Send set-password link')
                ->icon(Heroicon::OutlinedEnvelope)
                ->color('gray')
                ->requiresConfirmation()
                ->modalDescription(fn (): string => "Email a fresh set-password link to {$this->record->email}.")
                ->action(function (): void {
                    PartnerStaffResource::sendInvite($this->record);
                    Notification::make()->title('Invite sent')->success()->send();
                }),
            Action::make('toggleStatus')
                ->label(fn (): string => $this->isSuspended() ? 'Reactivate' : 'Suspend')
                ->icon(fn (): \BackedEnum => $this->isSuspended() ? Heroicon::OutlinedCheckCircle : Heroicon::OutlinedNoSymbol)
                ->color(fn (): string => $this->isSuspended() ? 'success' : 'warning')
                ->requiresConfirmation()
                ->action(function (): void {
                    $this->record->status = $this->isSuspended() ? 'ACTIVE' : 'SUSPENDED';
                    $this->record->save();
                    Notification::make()
                        ->title($this->isSuspended() ? 'Suspended' : 'Reactivated')
                        ->success()
                        ->send();
                }),
            PartnerStaffResource::removeAction()
                ->after(fn () => $this->redirect(PartnerStaffResource::getUrl('index'))),
        ];
    }

    private function isSuspended(): bool
    {
        return strtoupper((string) $this->record->status) === 'SUSPENDED';
    }

    /**
     * @param  array<string, mixed>  $data
     * @return array<string, mixed>
     */
    protected function mutateFormDataBeforeSave(array $data): array
    {
        $data['staff_permissions'] = array_values(array_intersect(
            $data['staff_permissions'] ?? [],
            User::STAFF_PERMISSIONS,
        ));

        return $data;
    }

    protected function afterSave(): void
    {
        if (PartnerStaffResource::onControl() && $this->record->wasChanged()) {
            \App\Models\AdminAction::log('partner_staff.updated', [
                'fields' => array_values(array_diff(array_keys($this->record->getChanges()), ['updated_at'])),
            ], $this->record);
        }
    }
}
