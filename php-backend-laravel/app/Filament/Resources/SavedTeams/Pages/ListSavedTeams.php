<?php

declare(strict_types=1);

namespace App\Filament\Resources\SavedTeams\Pages;

use App\Filament\Resources\SavedTeams\SavedTeamResource;
use Filament\Resources\Pages\ListRecords;

class ListSavedTeams extends ListRecords
{
    protected static string $resource = SavedTeamResource::class;

    public function getSubheading(): ?string
    {
        return 'Teams players saved in Create Match. On/off and limits: Platform rules → Saved teams.';
    }
}
