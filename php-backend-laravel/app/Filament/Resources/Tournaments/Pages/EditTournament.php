<?php

declare(strict_types=1);

namespace App\Filament\Resources\Tournaments\Pages;

use App\Filament\Resources\Tournaments\TournamentForm;
use App\Filament\Resources\Tournaments\TournamentResource;
use App\Models\AdminAction;
use App\Models\Tournament;
use Filament\Resources\Pages\EditRecord;
use Illuminate\Database\Eloquent\Model;

class EditTournament extends EditRecord
{
    protected static string $resource = TournamentResource::class;

    public function getSubheading(): ?string
    {
        return 'Changes show in the app at once. A format change applies to games drawn from now on; games already drawn keep their overs.';
    }

    protected function mutateFormDataBeforeFill(array $data): array
    {
        /** @var Tournament $t */
        $t = $this->getRecord();

        return TournamentForm::fromRecord($t);
    }

    protected function handleRecordUpdate(Model $record, array $data): Model
    {
        /** @var Tournament $record */
        $data['sport'] ??= $record->sport; // disabled once games are drawn
        $cols = TournamentForm::columns($data, $record);
        $before = $record->only(array_keys($cols));
        $record->forceFill($cols)->save();
        $changed = array_keys(array_filter($cols, fn ($v, $k) => ($before[$k] ?? null) != $v, ARRAY_FILTER_USE_BOTH));
        if ($changed !== []) {
            AdminAction::log('tournament.edited', ['changed' => $changed], $record);
        }

        return $record;
    }

    protected function getRedirectUrl(): string
    {
        return TournamentResource::getUrl('view', ['record' => $this->getRecord()]);
    }
}
