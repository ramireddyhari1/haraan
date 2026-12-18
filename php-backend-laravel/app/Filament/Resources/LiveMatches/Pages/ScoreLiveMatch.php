<?php

declare(strict_types=1);

namespace App\Filament\Resources\LiveMatches\Pages;

use App\Filament\Resources\LiveMatches\Actions\MatchActions;
use App\Filament\Resources\LiveMatches\LiveMatchResource;
use App\Models\LiveMatch;
use App\Models\MatchEvent;
use App\Services\MatchScoreEditor;
use Filament\Actions\Action;
use Filament\Forms\Components\Radio;
use Filament\Forms\Components\Select;
use Filament\Forms\Components\TextInput;
use Filament\Forms\Components\Textarea;
use Filament\Forms\Components\Toggle;
use Filament\Notifications\Notification;
use Filament\Resources\Pages\Concerns\InteractsWithRecord;
use Filament\Resources\Pages\Page;
use Filament\Schemas\Components\Utilities\Get;
use Illuminate\Support\Collection;
use InvalidArgumentException;

/**
 * /control → Matches → a match → Score. Haraan corrects the scoring log itself — a ball,
 * a goal, a point — and the board, result, scorecard and careers replay from it.
 */
class ScoreLiveMatch extends Page
{
    use InteractsWithRecord;

    protected static string $resource = LiveMatchResource::class;

    protected string $view = 'filament.resources.live-matches.score';

    public function mount(int|string $record): void
    {
        $this->record = $this->resolveRecord($record);
    }

    public static function canAccess(array $parameters = []): bool
    {
        return MatchActions::canManage();
    }

    public function getTitle(): string
    {
        return 'Score · '.MatchActions::name($this->getRecord());
    }

    public function getSubheading(): ?string
    {
        return $this->isCricket()
            ? 'Change, remove or add balls. The board, result line, scorecard and careers replay from the ball log.'
            : 'Remove, put back or add events. The score and result replay from the event log.';
    }

    public function getBreadcrumbs(): array
    {
        return [
            LiveMatchResource::getUrl() => 'Matches',
            LiveMatchResource::getUrl('view', ['record' => $this->getRecord()]) => MatchActions::name($this->getRecord()),
            'Score',
        ];
    }

    // ── What the view reads ────────────────────────────────────────────────

    public function isCricket(): bool
    {
        return strtolower((string) ($this->getRecord()->sport ?: 'cricket')) === 'cricket';
    }

    public function match(): LiveMatch
    {
        return $this->getRecord();
    }

    /** @return Collection<int, array{innings: int, batting: string, rows: list<array>}> */
    public function innings(): Collection
    {
        return collect(app(MatchScoreEditor::class)->cricketLog($this->getRecord()))
            ->groupBy('innings')
            ->map(fn (Collection $rows, int $n): array => [
                'innings' => $n,
                'batting' => (string) ($rows->last()['batting'] ?? ''),
                'score' => (string) ($rows->last()['score_after'] ?? '0/0'),
                'balls' => (string) ($rows->last()['overs_after'] ?? '0.0'),
                'rows' => $rows->values()->all(),
            ])->values();
    }

    public function events(): Collection
    {
        return app(MatchScoreEditor::class)->eventLog($this->getRecord());
    }

    public function hasLog(): bool
    {
        return app(MatchScoreEditor::class)->hasLog($this->getRecord());
    }

    // ── Header ─────────────────────────────────────────────────────────────

    protected function getHeaderActions(): array
    {
        return [
            $this->insertBall('appendBall')->label('Add a ball at the end')->button(),
            $this->newEvent('appendEvent')->label('Add an event')->button(),
            $this->setBoardAction()->button(),
            Action::make('replay')
                ->label('Replay the board')
                ->icon('heroicon-m-arrow-path')
                ->color('gray')
                ->visible(fn (): bool => $this->isCricket() && $this->hasLog())
                ->requiresConfirmation()
                ->modalDescription('Rebuilds the score, batters, bowler and overs from the ball log, changing nothing in it. Use it when the board disagrees with its own log.')
                ->action(fn () => $this->run(fn (MatchScoreEditor $e) => $e->recompute($this->getRecord()))),
            Action::make('back')
                ->label('Back to match')
                ->color('gray')
                ->url(fn (): string => LiveMatchResource::getUrl('view', ['record' => $this->getRecord()])),
        ];
    }

    // ── Cricket ────────────────────────────────────────────────────────────

    public function editBallAction(): Action
    {
        return Action::make('editBall')
            ->label('Change')
            ->icon('heroicon-m-pencil-square')
            ->iconButton()
            ->color('gray')
            ->tooltip('Change this ball')
            ->modalHeading('Change this ball')
            ->modalWidth('lg')
            ->fillForm(fn (array $arguments): array => $this->formFromPayload((int) $arguments['id']))
            ->schema(fn (): array => $this->deliveryFields())
            ->modalSubmitActionLabel('Save and replay')
            ->action(fn (array $data, array $arguments) => $this->run(
                fn (MatchScoreEditor $e) => $e->editDelivery($this->getRecord(), (int) $arguments['id'], $data, (string) $data['reason'])
            ));
    }

    public function addBallAction(): Action
    {
        return $this->insertBall('addBall')->label('Add a missed ball before this one')->iconButton()
            ->tooltip('Add a missed ball before this one');
    }

    private function insertBall(string $name): Action
    {
        return Action::make($name)
            ->icon('heroicon-m-plus')
            ->color('gray')
            ->visible(fn (): bool => $this->isCricket() && MatchActions::canManage())
            ->modalHeading(fn (array $arguments): string => isset($arguments['before']) ? 'Add a missed ball here' : 'Add a ball at the end')
            ->modalDescription(fn (array $arguments): string => isset($arguments['before'])
                ? 'It goes in just before the ball you picked; everything after moves along one.'
                : 'It goes after the last thing in the log, as if the scorer had tapped it.')
            ->modalWidth('lg')
            ->fillForm(['type' => 'runs', 'value' => 0])
            ->schema(fn (): array => $this->deliveryFields())
            ->modalSubmitActionLabel('Add and replay')
            ->action(fn (array $data, array $arguments) => $this->run(
                fn (MatchScoreEditor $e) => $e->insertDelivery($this->getRecord(), isset($arguments['before']) ? (int) $arguments['before'] : null, $data, (string) $data['reason'])
            ));
    }

    public function removeBallAction(): Action
    {
        return Action::make('removeBall')
            ->label('Remove')
            ->icon('heroicon-m-trash')
            ->iconButton()
            ->color('danger')
            ->tooltip('Remove from the log')
            ->modalHeading('Remove this from the log?')
            ->modalDescription('Everything after it replays without it. This is the scorer\'s undo, for any ball — not only the last.')
            ->schema([Textarea::make('reason')->label('Why')->required()->rows(2)->maxLength(255)])
            ->modalSubmitActionLabel('Remove and replay')
            ->action(fn (array $data, array $arguments) => $this->run(
                fn (MatchScoreEditor $e) => $e->deleteAction($this->getRecord(), (int) $arguments['id'], (string) $data['reason'])
            ));
    }

    /** @return list<\Filament\Schemas\Components\Component|\Filament\Forms\Components\Field> */
    private function deliveryFields(): array
    {
        $squad = app(MatchScoreEditor::class)->squadOptions($this->getRecord());
        $is = fn (string ...$types) => fn (Get $get): bool => in_array($get('type'), $types, true);
        $out = fn (string ...$how) => fn (Get $get): bool => $get('type') === 'wicket' && in_array($get('dismissal'), $how, true);
        $runs = fn (int $from, int $to): array => array_combine(range($from, $to), array_map('strval', range($from, $to)));

        $batter = $squad === []
            ? TextInput::make('new_batsman_id')->label('New batter')->maxLength(60)->helperText('This side has no squad — type a name, or leave empty.')
            : Select::make('new_batsman_id')->label('New batter')->options($squad)->searchable()->placeholder('Nobody (the innings ends)');

        return [
            Radio::make('type')->label('The ball was')->options(MatchScoreEditor::DELIVERY_LABELS)->required()->inline()->live(),
            Select::make('value')->label('Runs off the bat')->options($runs(0, 7))->required()->visible($is('runs'))->default(0),
            Select::make('extra')->label('Runs run on the wide')->options($runs(0, 6))->default(0)->visible($is('wide'))
                ->helperText('The wide\'s own 1 run is added for you; 4 = a wide to the boundary.'),
            Select::make('runs_off_bat')->label('Runs off the bat')->options($runs(0, 7))->default(0)->visible($is('noball'))
                ->helperText('The no-ball\'s own 1 run is added for you.'),
            Select::make('bye_value')->label('Runs')->options($runs(1, 7))->default(1)->required()->visible($is('bye', 'legbye')),
            Select::make('dismissal')->label('How out')->options(MatchScoreEditor::DISMISSALS)->required()->live()->visible($is('wicket')),
            Radio::make('out_role')->label('Who was run out')->options(['striker' => 'Striker', 'non_striker' => 'Non-striker'])->default('striker')->inline()->visible($out('runout')),
            Select::make('runs')->label('Runs completed before the run-out')->options($runs(0, 6))->default(0)->visible($out('runout')),
            Select::make('fielder_id')->label('Fielder')->options($squad)->searchable()->visible($out('caught', 'runout', 'stumped')),
            $batter->visible($is('wicket')),
            Toggle::make('last_man')->label('Last man stands — the survivor bats on alone')->visible($is('wicket'))
                ->helperText('Then pick the survivor as the new batter.'),
            Textarea::make('reason')->label('Why')->required()->rows(2)->maxLength(255)->placeholder('e.g. Scorer tapped 4, it was a 6 — checked with both captains'),
        ];
    }

    private function formFromPayload(int $id): array
    {
        $row = collect(app(MatchScoreEditor::class)->cricketLog($this->getRecord()))->firstWhere('id', $id);
        $p = (array) ($row['payload'] ?? []);
        $type = (string) ($row['type'] ?? 'runs');

        return [
            'type' => $type,
            'value' => (int) ($p['value'] ?? 0),
            'bye_value' => max(1, (int) ($p['value'] ?? 1)),
            'extra' => max(0, (int) ($p['value'] ?? 1) - 1),
            'runs_off_bat' => (int) ($p['runs_off_bat'] ?? 0),
            'dismissal' => \App\Support\CricketRules::dismissal($p) ?: null,
            'out_role' => \App\Support\CricketRules::nonStrikerOut($p) ? 'non_striker' : 'striker',
            'runs' => (int) ($p['runs'] ?? 0),
            'fielder_id' => isset($p['fielder_id']) ? (string) $p['fielder_id'] : null,
            'new_batsman_id' => isset($p['new_batsman_id']) ? (string) $p['new_batsman_id'] : null,
            'last_man' => \App\Support\CricketRules::lastMan($p),
        ];
    }

    // ── Other sports ───────────────────────────────────────────────────────

    public function addEventAction(): Action
    {
        return $this->newEvent('addEvent')->label('Add a missed event after this one')->iconButton()
            ->tooltip('Add a missed event after this one');
    }

    private function newEvent(string $name): Action
    {
        return Action::make($name)
            ->modalHeading(fn (array $arguments): string => isset($arguments['after']) ? 'Add a missed event here' : 'Add an event at the end')
            ->icon('heroicon-m-plus')
            ->color('gray')
            ->visible(fn (): bool => ! $this->isCricket() && MatchActions::canManage())
            ->modalWidth('lg')
            ->fillForm(['side' => 'home'])
            ->schema(fn (): array => [
                Select::make('kind')->label('What happened')->options(app(MatchScoreEditor::class)->eventKinds($this->getRecord()))->required(),
                Radio::make('side')->label('For')->inline()->required()->options([
                    'home' => $this->getRecord()->home ?: 'Team 1',
                    'away' => $this->getRecord()->away ?: 'Team 2',
                ]),
                TextInput::make('player_name')->label('Player')->maxLength(120),
                TextInput::make('minute')->label('Minute')->numeric()->minValue(0)->maxValue(200)
                    ->visible(fn (): bool => strtolower((string) $this->getRecord()->sport) === 'football'),
                Textarea::make('reason')->label('Why')->required()->rows(2)->maxLength(255),
            ])
            ->modalSubmitActionLabel('Add and replay')
            ->action(function (array $data, array $arguments): void {
                $this->run(function (MatchScoreEditor $e) use ($data, $arguments): void {
                    $e->addEvent($this->getRecord(), $data, isset($arguments['after']) ? (int) $arguments['after'] : null, (string) $data['reason']);
                });
            });
    }

    public function removeEventAction(): Action
    {
        return Action::make('removeEvent')
            ->label('Remove')
            ->icon('heroicon-m-trash')
            ->iconButton()
            ->color('danger')
            ->tooltip('Take it out of the score')
            ->modalHeading('Take this event out?')
            ->modalDescription('It stays in the log, crossed out, and can be put back.')
            ->schema([Textarea::make('reason')->label('Why')->required()->rows(2)->maxLength(255)])
            ->action(fn (array $data, array $arguments) => $this->run(
                fn (MatchScoreEditor $e) => $e->removeEvent($this->getRecord(), (int) $arguments['id'], (string) $data['reason'])
            ));
    }

    public function restoreEventAction(): Action
    {
        return Action::make('restoreEvent')
            ->label('Put back')
            ->icon('heroicon-m-arrow-uturn-left')
            ->iconButton()
            ->color('gray')
            ->tooltip('Put it back')
            ->schema([Textarea::make('reason')->label('Why')->required()->rows(2)->maxLength(255)])
            ->action(fn (array $data, array $arguments) => $this->run(
                fn (MatchScoreEditor $e) => $e->restoreEvent($this->getRecord(), (int) $arguments['id'], (string) $data['reason'])
            ));
    }

    // ── No log at all ──────────────────────────────────────────────────────

    public function setBoardAction(): Action
    {
        return Action::make('setBoard')
            ->label('Set the score by hand')
            ->icon('heroicon-m-pencil')
            ->color('gray')
            ->visible(fn (): bool => ! $this->hasLog() && MatchActions::canManage())
            ->modalDescription('This match was never scored in the app, so there is no log to correct. What you type is what everyone sees.')
            ->fillForm(fn (): array => $this->getRecord()->only(['home_score', 'away_score', 'score_text', 'overs']))
            ->schema(fn (): array => [
                TextInput::make('home_score')->label(($this->getRecord()->home ?: 'Team 1').' score')->numeric()->minValue(0)->required(),
                TextInput::make('away_score')->label(($this->getRecord()->away ?: 'Team 2').' score')->numeric()->minValue(0)->required(),
                TextInput::make('score_text')->label('Score line shown on cards')->maxLength(40)->placeholder('e.g. 142/6')
                    ->visible(fn (): bool => $this->isCricket()),
                TextInput::make('overs')->label('Overs')->maxLength(8)->placeholder('e.g. 18.4')->visible(fn (): bool => $this->isCricket()),
                Textarea::make('reason')->label('Why')->required()->rows(2)->maxLength(255),
            ])
            ->action(fn (array $data) => $this->run(
                fn (MatchScoreEditor $e) => $e->setBoard($this->getRecord(), $data, (string) $data['reason'])
            ));
    }

    // ── Running a change ───────────────────────────────────────────────────

    private function run(callable $change): void
    {
        try {
            $result = $change(app(MatchScoreEditor::class));
        } catch (InvalidArgumentException $e) {
            Notification::make()->title('Not changed')->body($e->getMessage())->danger()->send();

            return;
        }

        $this->getRecord()->refresh();
        $m = $this->getRecord();
        $score = $this->isCricket() ? ($m->score_text ?: '—') : ((int) $m->home_score.' – '.(int) $m->away_score);
        $body = 'Now '.$score.' · '.LiveMatchResource::stateOf($m)['label'].'.';
        if (is_array($result) && ($result['newly_finished'] ?? false)) {
            $body .= ' The log now finishes the match; stats, careers and rewards are updating.';
        } elseif (is_array($result) && ($result['kept_result'] ?? false)) {
            $body .= ' The match stays ended with its result line — the ball log alone no longer decides it. Use "Finish with a result" to change the line, or "Reopen for scoring".';
        }

        Notification::make()->title('Saved — board replayed')->body($body)->success()->send();
    }
}
