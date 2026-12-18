<?php

declare(strict_types=1);

namespace App\Filament\Resources\Tournaments\Pages;

use App\Filament\Resources\Tournaments\TournamentForm;
use App\Filament\Resources\Tournaments\TournamentResource;
use App\Models\AdminAction;
use App\Models\Tournament;
use App\Models\User;
use Filament\Resources\Pages\CreateRecord;
use Illuminate\Database\Eloquent\Model;
use Illuminate\Validation\ValidationException;

/**
 * Haraan creates a tournament for a host. Same validation as the app's wizard (a past start
 * date is allowed here); no trust gate, daily cap or plan limit — those guard players.
 */
class CreateTournament extends CreateRecord
{
    protected static string $resource = TournamentResource::class;

    protected static bool $canCreateAnother = false;

    public function getSubheading(): ?string
    {
        return 'The host you pick runs it in the app — teams, fixtures and scoring — and you can do all of that here too.';
    }

    protected function handleRecordCreation(array $data): Model
    {
        $host = User::find($data['user_id'] ?? null);
        if ($host === null) {
            throw ValidationException::withMessages(['data.user_id' => 'Pick the host player.']);
        }
        $cols = TournamentForm::columns($data);
        // The host's district and state when none were typed, as the app does.
        $cols['district'] ??= $host->district;
        $cols['state'] ??= $host->state;
        $t = Tournament::query()->create($cols + ['user_id' => $host->id]);
        AdminAction::log('tournament.created', ['name' => $t->name, 'sport' => $t->sport, 'host' => $host->id], $t);

        return $t;
    }

    protected function getRedirectUrl(): string
    {
        return TournamentResource::getUrl('view', ['record' => $this->getRecord()]);
    }
}
