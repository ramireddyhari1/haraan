<?php

declare(strict_types=1);

namespace App\Filament\Pages;

use App\Models\AdminAction;
use App\Support\LaunchSplash;
use BackedEnum;
use Filament\Actions\Action;
use Filament\Forms\Components\CheckboxList;
use Filament\Forms\Components\Radio;
use Filament\Forms\Components\TextInput;
use Filament\Forms\Concerns\InteractsWithForms;
use Filament\Forms\Contracts\HasForms;
use Filament\Notifications\Notification;
use Filament\Pages\Page;
use Filament\Schemas\Components\Section;
use Filament\Schemas\Components\Utilities\Get;
use Filament\Schemas\Schema;

/**
 * Platform → Launch splash. Picks which cinematic film the Haraan app plays on a cold start
 * (ActionBoard ball, Events ticket, Pulse turf — taking turns, one always, or none) and the
 * line under each. Served in GET /api/config → "splash"; the app uses it from the next launch.
 */
class LaunchSplashSettings extends Page implements HasForms
{
    use InteractsWithForms;

    protected string $view = 'filament.pages.launch-splash-settings';

    protected static string|BackedEnum|null $navigationIcon = 'heroicon-o-film';

    protected static string|\UnitEnum|null $navigationGroup = 'Platform';

    protected static ?string $title = 'Launch splash';

    public ?array $data = [];

    public static function canAccess(): bool
    {
        return auth()->user()?->isSuperAdmin() ?? false;
    }

    public function mount(): void
    {
        $s = LaunchSplash::settings();
        $this->form->fill([
            'mode' => $s['mode'],
            'films' => $s['films'],
            'line_ball' => $s['lines']['ball'],
            'line_ticket' => $s['lines']['ticket'],
            'line_turf' => $s['lines']['turf'],
            'line_trio' => $s['lines']['trio'],
        ]);
    }

    public function form(Schema $schema): Schema
    {
        $line = fn (string $film, string $label) => TextInput::make("line_{$film}")
            ->label($label)
            ->maxLength(LaunchSplash::LINE_MAX)
            ->placeholder(LaunchSplash::DEFAULT_LINES[$film])
            ->helperText('Leave empty for the default.');

        return $schema
            ->components([
                Section::make('Which film plays')
                    ->description('The app saves this and uses it from the next launch — the splash starts before the network answers.')
                    ->schema([
                        Radio::make('mode')
                            ->label('On each cold start')
                            ->options(LaunchSplash::MODES)
                            ->required()
                            ->live(),
                        CheckboxList::make('films')
                            ->label('Films that take turns')
                            ->options(LaunchSplash::FILMS)
                            ->required()
                            ->minItems(1)
                            ->visible(fn (Get $get): bool => $get('mode') === 'rotate'),
                    ]),
                Section::make('Line under each film')
                    ->schema([
                        $line('ball', 'ActionBoard (ball)'),
                        $line('ticket', 'Events (ticket)'),
                        $line('turf', 'Pulse (turf)'),
                        $line('trio', 'All three'),
                    ]),
            ])
            ->statePath('data');
    }

    public function save(): void
    {
        $state = $this->form->getState();

        LaunchSplash::save(
            (string) ($state['mode'] ?? 'rotate'),
            (array) ($state['films'] ?? LaunchSplash::DEFAULT_FILMS),
            [
                'ball' => $state['line_ball'] ?? null,
                'ticket' => $state['line_ticket'] ?? null,
                'turf' => $state['line_turf'] ?? null,
                'trio' => $state['line_trio'] ?? null,
            ],
        );

        AdminAction::log('splash.updated', LaunchSplash::settings());
        Notification::make()->title('Launch splash saved')->body('Phones pick it up on their next launch.')->success()->send();
    }

    protected function getHeaderActions(): array
    {
        return [
            Action::make('save')
                ->label('Save changes')
                ->icon('heroicon-m-check')
                ->action('save'),
        ];
    }
}
