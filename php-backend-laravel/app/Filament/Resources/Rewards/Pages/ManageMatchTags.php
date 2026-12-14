<?php

declare(strict_types=1);

namespace App\Filament\Resources\Rewards\Pages;

use App\Filament\Resources\Rewards\MatchTagResource;
use Filament\Actions\CreateAction;
use Filament\Resources\Pages\ManageRecords;

class ManageMatchTags extends ManageRecords
{
    protected static string $resource = MatchTagResource::class;

    protected function getHeaderActions(): array
    {
        return [CreateAction::make()->label('New match tag')];
    }
}
