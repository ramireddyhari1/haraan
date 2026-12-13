<?php

declare(strict_types=1);

namespace App\Filament\Pages;

use App\Models\AdminAction;
use App\Support\ActionBoardTour;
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
 * Platform → ActionBoard tour. The one-time spotlight walkthrough a new player gets on first
 * opening the ActionBoard: switch it on/off, reword or drop each step and the buttons, and show
 * it once more on every phone. Served in GET /api/config → "actionboard_tour".
 */
class ActionBoardTourSettings extends Page implements HasForms
{
    use InteractsWithForms;

    protected string $view = 'filament.pages.launch-splash-settings';

    protected static string|BackedEnum|null $navigationIcon = 'heroicon-o-cursor-arrow-ripple';

    protected static string|\UnitEnum|null $navigationGroup = 'Platform';

    protected static ?string $title = 'ActionBoard tour';

    public ?array $data = [];

    public static function canAccess(): bool
    {
        return auth()->user()?->isSuperAdmin() ?? false;
    }

    public function mount(): void
    {
        $s = ActionBoardTour::settings();
        $fill = [
            'enabled' => $s['enabled'],
            'button' => $s['button'],
            'seconds' => $s['seconds'],
        ];
        foreach ($s['steps'] as $step) {
            $fill["on_{$step['key']}"] = $step['on'];
            $fill["title_{$step['key']}"] = $step['title'];
        }
        $this->form->fill($fill);
    }

    public function form(Schema $schema): Schema
    {
        $steps = [];
        $n = 1;
        foreach (ActionBoardTour::STEPS as $key => $def) {
            $steps[] = Section::make("Step {$n} — {$def['label']}")
                ->compact()
                ->columns(['default' => 1, 'md' => 4])
                ->schema([
                    Toggle::make("on_{$key}")->label('Show this step'),
                    TextInput::make("title_{$key}")
                        ->label('Headline')
                        ->maxLength(ActionBoardTour::TITLE_MAX)
                        ->placeholder($def['title'])
                        ->helperText('Leave empty for the default.')
                        ->columnSpan(['default' => 1, 'md' => 3]),
                ]);
            $n++;
        }

        return $schema
            ->components([
                Section::make('Tour')
                    ->description('Shown each time a new player opens the ActionBoard, playing the steps in a loop until they tap the button — then never again on that install. The app keeps its own copy for when the server can\'t be reached.')
                    ->columns(['default' => 1, 'md' => 3])
                    ->schema([
                        Toggle::make('enabled')->label('Show the tour to new players'),
                        TextInput::make('button')
                            ->label('Button (ends the tour for good)')
                            ->maxLength(ActionBoardTour::BUTTON_MAX)
                            ->placeholder(ActionBoardTour::DEFAULT_BUTTON),
                        TextInput::make('seconds')
                            ->label('Seconds per step')
                            ->numeric()
                            ->minValue(ActionBoardTour::SECONDS_MIN)
                            ->maxValue(ActionBoardTour::SECONDS_MAX)
                            ->helperText('The steps play by themselves and loop until the player taps the button.'),
                    ]),
                ...$steps,
            ])
            ->statePath('data');
    }

    public function save(bool $showAgain = false): void
    {
        $state = $this->form->getState();
        $steps = [];
        foreach (array_keys(ActionBoardTour::STEPS) as $key) {
            $steps[$key] = ['on' => (bool) ($state["on_{$key}"] ?? true), 'title' => $state["title_{$key}"] ?? null];
        }

        ActionBoardTour::save(
            (bool) ($state['enabled'] ?? true),
            $state['button'] ?? null,
            $state['seconds'] ?? null,
            $steps,
            $showAgain,
        );

        AdminAction::log('actionboard_tour.updated', ActionBoardTour::settings());
        Notification::make()
            ->title($showAgain ? 'Tour saved — every phone will show it once more' : 'ActionBoard tour saved')
            ->body('Phones pick it up the next time they load the app config.')
            ->success()
            ->send();
    }

    protected function getHeaderActions(): array
    {
        return [
            Action::make('showAgain')
                ->label('Save & show again on every phone')
                ->icon('heroicon-m-arrow-path')
                ->color('gray')
                ->requiresConfirmation()
                ->modalDescription('Every player — new and existing — sees the tour once more the next time they open the ActionBoard.')
                ->action(fn () => $this->save(true)),
            Action::make('save')
                ->label('Save changes')
                ->icon('heroicon-m-check')
                ->action(fn () => $this->save()),
        ];
    }
}
