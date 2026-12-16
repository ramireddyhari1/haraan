<?php

namespace App\Filament\Resources\Partners\Pages;

use App\Filament\Resources\Partners\PartnerResource;
use Filament\Actions\CreateAction;
use Filament\Resources\Pages\ListRecords;

class ListPartners extends ListRecords
{
    protected static string $resource = PartnerResource::class;

    protected function getHeaderActions(): array
    {
        return [
            CreateAction::make()->label('Add partner'),
        ];
    }

    /** One line of linked figures above the table. */
    protected function getHeaderWidgets(): array
    {
        return [
            \App\Filament\Resources\Partners\Widgets\PartnersHeadlineWidget::class,
        ];
    }
}
