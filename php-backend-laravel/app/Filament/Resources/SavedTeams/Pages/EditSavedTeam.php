<?php

declare(strict_types=1);

namespace App\Filament\Resources\SavedTeams\Pages;

use App\Filament\Resources\SavedTeams\SavedTeamResource;
use Filament\Actions\DeleteAction;
use Filament\Resources\Pages\EditRecord;

class EditSavedTeam extends EditRecord
{
    protected static string $resource = SavedTeamResource::class;

    protected function getHeaderActions(): array
    {
        return [DeleteAction::make()];
    }

    /** A row with a Player ID is a registered player; one without is a guest. */
    protected function mutateFormDataBeforeSave(array $data): array
    {
        $data['members'] = collect($data['members'] ?? [])->map(fn (array $m) => [
            'id' => trim((string) ($m['id'] ?? '')),
            'name' => trim((string) ($m['name'] ?? '')),
            'isGuest' => trim((string) ($m['id'] ?? '')) === '',
            'isCaptain' => (bool) ($m['isCaptain'] ?? false),
            'isViceCaptain' => (bool) ($m['isViceCaptain'] ?? false),
        ])->values()->all();

        return $data;
    }

    protected function getRedirectUrl(): string
    {
        return $this->getResource()::getUrl('index');
    }
}
