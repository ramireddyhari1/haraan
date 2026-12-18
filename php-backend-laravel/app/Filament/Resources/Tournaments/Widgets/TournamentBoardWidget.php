<?php

declare(strict_types=1);

namespace App\Filament\Resources\Tournaments\Widgets;

use App\Filament\Resources\Tournaments\TournamentResource;
use App\Models\LiveMatch;
use App\Models\Tournament;
use App\Models\TournamentTeam;
use App\Services\Tournaments\TournamentBoard;
use Filament\Widgets\Widget;

/**
 * Top of a tournament's page: the tournament, how it sits on Haraan, and what needs a
 * person — the same ruled block as the match and user pages.
 */
class TournamentBoardWidget extends Widget
{
    public ?Tournament $record = null;

    protected int|string|array $columnSpan = 'full';

    protected static bool $isLazy = false;

    protected $listeners = ['tournament-changed' => '$refresh'];

    protected string $view = 'filament.summary-ledger';

    /** @return array<string,mixed> */
    protected function getViewData(): array
    {
        $t = $this->record?->fresh(['user']);
        if ($t === null) {
            return ['columns' => [], 'attention' => []];
        }

        $teams = TournamentTeam::where('tournament_id', $t->id)->orderBy('sort')->orderBy('id')->get();
        $fixtures = TournamentBoard::fixtures($t);
        $played = $fixtures->filter(fn (LiveMatch $m) => in_array(TournamentBoard::outcome($m)['state'], ['won', 'tied', 'no_result'], true))->count();
        $live = $fixtures->filter(fn (LiveMatch $m) => TournamentBoard::outcome($m)['state'] === 'live')->count();
        $table = TournamentBoard::hasTable($t) ? TournamentBoard::pointsTable($t, $teams->all(), $fixtures) : [];
        $progress = $fixtures->isEmpty() ? ['champion' => null, 'next' => null, 'note' => null] : TournamentBoard::progress($t, $teams, $fixtures, $table);

        $tournament = [
            ['State', TournamentResource::stateOf($t)['label'], $t->start_date?->format('j M').' – '.$t->end_date?->format('j M Y')],
            ['Format', $t->formatLabel() ?: $t->formatName(), Tournament::STRUCTURES[$t->structure] ?? null],
            ['Who plays', $t->eligibilityLabel(), $t->categoryLabel()],
            ['Where', $t->venue ?: $t->city, collect([$t->city, $t->district, $t->state])->filter()->unique()->join(', ') ?: null],
            ['Entry', $t->entry_fee ? '₹'.number_format((int) $t->entry_fee).' a '.$t->entryNoun() : 'Free', $t->prize_pool ? 'Prizes: '.$t->prize_pool : null],
        ];
        $running = [
            ['Teams', number_format($teams->count()), $t->teams_count ? 'of '.$t->teams_count.' expected' : null],
            ['Games', number_format($fixtures->count()), $fixtures->isEmpty() ? null : $played.' played'.($live ? ', '.$live.' live' : '')],
            ['Champion', $progress['champion']?->name ?? '—', null],
            ['Host', $t->user?->name ?? 'Unknown', $t->user?->player_id],
            ['Organiser', $t->organizer_name ?: '—', $t->organizer_phone ? '+91 '.$t->organizer_phone : null],
        ];

        $attention = [];
        if ($t->hidden_at !== null) {
            $attention[] = ['danger', 'Hidden from the app', trim(($t->hidden_reason ?? '').' · '.$t->hidden_at->format('j M')), null];
        }
        if (! TournamentBoard::supportsFixtures($t)) {
            $attention[] = ['warn', 'No fixtures for this format yet', 'Fixtures and the points table work for limited-overs cricket. Its games are made in the app as ordinary matches.', null];
        } elseif ($fixtures->isEmpty()) {
            $attention[] = ['warn', $teams->count() < 2 ? 'Add at least two teams' : 'Fixtures not drawn yet', $teams->count() < 2 ? 'Below, under Teams.' : 'Below, under Games → Draw fixtures.', null];
        }
        if ($progress['next'] ?? null) {
            $attention[] = ['warn', 'Ready to draw the '.TournamentBoard::roundName($progress['next']['stage']), 'Below, under Games → Draw next round.', null];
        }
        if ($progress['note'] ?? null) {
            $attention[] = ['warn', $progress['note'], null, null];
        }
        if ($t->end_date?->isPast() && $fixtures->contains(fn (LiveMatch $m) => TournamentBoard::outcome($m)['state'] === 'scheduled')) {
            $attention[] = ['warn', 'Ended with games never played', 'Remove them, or move the end date.', null];
        }

        $columns = [['Tournament', $tournament], ['Running it', $running]];

        return ['columns' => $columns, 'attention' => $attention];
    }
}
