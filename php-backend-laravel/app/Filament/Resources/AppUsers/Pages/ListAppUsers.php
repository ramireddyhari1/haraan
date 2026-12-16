<?php

declare(strict_types=1);

namespace App\Filament\Resources\AppUsers\Pages;

use App\Filament\Resources\AppUsers\AppUserResource;
use Filament\Resources\Pages\ListRecords;

class ListAppUsers extends ListRecords
{
    protected static string $resource = AppUserResource::class;

    /** One line of linked figures above the table. */
    protected function getHeaderWidgets(): array
    {
        return [
            \App\Filament\Resources\AppUsers\Widgets\AppUsersHeadlineWidget::class,
        ];
    }
}
