<?php

declare(strict_types=1);

namespace App\Filament\Pages;

use App\Models\AdminAction;
use App\Support\ScoringHealth;
use BackedEnum;
use Filament\Actions\Action;
use Filament\Forms\Components\TextInput;
use Filament\Forms\Components\Toggle;
use Filament\Forms\Concerns\InteractsWithForms;
use Filament\Forms\Contracts\HasForms;
use Filament\Notifications\Notification;
use Filament\Pages\Page;
use Filament\Schemas\Components\Section;
use Filament\Schemas\Schema;

/**
 * Platform → Scoring health. The hourly check of recent cricket matches (see
 * {@see ScoringHealth}): switch it on/off, set how far back it looks, run it now, and see or
 * dismiss what it found.
 */
class ScoringHealthPage extends Page implements HasForms
{
    use InteractsWithForms;

    protected string $view = 'filament.pages.scoring-health';

    protected static string|BackedEnum|null $navigationIcon = 'heroicon-o-shield-check';

    protected static string|\UnitEnum|null $navigationGroup = 'Platform';

    protected static ?string $title = 'Scoring health';

    protected static ?string $slug = 'scoring-health';

    public ?array $data = [];

    public static function canAccess(): bool
    {
        return auth()->user()?->isSuperAdmin() ?? false;
    }

    public static function getNavigationBadge(): ?string
    {
        $n = ScoringHealth::openCount();

        return $n > 0 ? (string) $n : null;
    }

    public static function getNavigationBadgeColor(): ?string
    {
        return 'danger';
    }

    public function mount(): void
    {
        $s = ScoringHealth::settings();
        $this->form->fill(['enabled' => $s['enabled'], 'days' => $s['days']]);
    }

    public function form(Schema $schema): Schema
    {
        return $schema
            ->components([
                Section::make('Check')
                    ->description('Every hour, the cricket matches scored in the last few days are replayed from their ball log and checked for faults: an over with more than 6 legal balls, the same wicket logged twice, a scoreboard that disagrees with its ball log, a scorecard that doesn\'t add up, an innings started twice, and a result the scores contradict.')
                    ->columns(['default' => 1, 'md' => 2])
                    ->schema([
                        Toggle::make('enabled')->label('Run the check every hour'),
                        TextInput::make('days')
                            ->label('Look back (days)')
                            ->numeric()
                            ->minValue(1)
                            ->maxValue(ScoringHealth::DAYS_MAX)
                            ->helperText('Matches with a ball scored in this many days are checked.'),
                    ]),
            ])
            ->statePath('data');
    }

    public function save(): void
    {
        $state = $this->form->getState();
        ScoringHealth::save((bool) ($state['enabled'] ?? true), $state['days'] ?? null);
        $s = ScoringHealth::settings();
        AdminAction::log('scoring_health.updated', ['enabled' => $s['enabled'], 'days' => $s['days']]);
        Notification::make()->title('Scoring health settings saved')->success()->send();
    }

    public function runNow(): void
    {
        $issues = ScoringHealth::run();
        AdminAction::log('scoring_health.run', ['issues' => count($issues)]);
        Notification::make()
            ->title($issues === [] ? 'No scoring issues found' : count($issues).' scoring issue(s) found')
            ->{$issues === [] ? 'success' : 'warning'}()
            ->send();
    }

    public function ignoreIssue(int $matchId, string $kind): void
    {
        ScoringHealth::ignore($matchId, $kind);
        AdminAction::log('scoring_health.ignored', ['match_id' => $matchId, 'kind' => $kind]);
        Notification::make()->title("Match {$matchId} hidden from this list")->success()->send();
    }

    /** For the view. */
    public function getViewData(): array
    {
        $s = ScoringHealth::settings();

        return [
            'issues' => $s['issues'],
            'lastRunAt' => $s['last_run_at'],
            'kinds' => ScoringHealth::KINDS,
        ];
    }

    protected function getHeaderActions(): array
    {
        return [
            Action::make('runNow')
                ->label('Run check now')
                ->icon('heroicon-m-play')
                ->color('gray')
                ->action(fn () => $this->runNow()),
            Action::make('save')
                ->label('Save changes')
                ->icon('heroicon-m-check')
                ->action(fn () => $this->save()),
        ];
    }
}
