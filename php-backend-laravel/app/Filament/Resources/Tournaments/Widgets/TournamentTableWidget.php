<?php

declare(strict_types=1);

namespace App\Filament\Resources\Tournaments\Widgets;

use App\Models\Tournament;
use App\Models\TournamentTeam;
use App\Services\Tournaments\TournamentBoard;
use Filament\Widgets\Widget;

/** The points table exactly as the app draws it (2 for a win, 1 for a tie or no result, NRR). */
class TournamentTableWidget extends Widget
{
    public ?Tournament $record = null;

    protected int|string|array $columnSpan = 'full';

    protected static bool $isLazy = false;

    protected $listeners = ['tournament-changed' => '$refresh'];

    protected string $view = 'filament.resources.tournaments.points-table';

    /** @return array<string,mixed> */
    protected function getViewData(): array
    {
        $t = $this->record?->fresh();
        if ($t === null || ! TournamentBoard::hasTable($t)) {
            return ['rows' => [], 'show' => false];
        }
        $teams = TournamentTeam::where('tournament_id', $t->id)->orderBy('sort')->orderBy('id')->get();
        $fixtures = TournamentBoard::fixtures($t);

        return ['rows' => TournamentBoard::pointsTable($t, $teams->all(), $fixtures), 'show' => $fixtures->isNotEmpty()];
    }
}
