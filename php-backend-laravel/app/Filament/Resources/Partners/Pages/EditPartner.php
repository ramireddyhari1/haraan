<?php

namespace App\Filament\Resources\Partners\Pages;

use App\Filament\Actions\ResetPasswordAction;
use App\Filament\Resources\Partners\PartnerResource;
use Filament\Resources\Pages\EditRecord;

class EditPartner extends EditRecord
{
    protected static string $resource = PartnerResource::class;

    /**
     * No Delete here: events.partner_id cascades, so it deleted the partner's events and
     * their bookings. Closing an account is Account → Suspend → Permanently on their page.
     */
    protected function getHeaderActions(): array
    {
        return [
            ResetPasswordAction::make(),
        ];
    }
}
