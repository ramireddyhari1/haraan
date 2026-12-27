<?php

declare(strict_types=1);

namespace App\Filament\Pages;

use App\Models\AdminAction;
use App\Services\Ops\AlertWhatsApp;
use App\Services\Ops\HostReport;
use App\Services\Ops\ServerAlerts;
use App\Services\Ops\ServerHealth;
use App\Support\BusinessClock;
use BackedEnum;
use Filament\Actions\Action;
use Filament\Forms\Components\TagsInput;
use Filament\Forms\Components\Toggle;
use Filament\Notifications\Notification;
use Filament\Pages\Page;

/**
 * Live server / infrastructure health for the ops team — the "is the box OK?" screen, so an
 * operator can see CPU, memory, disk and every service the app leans on from /control
 * without SSH. Polls itself every 10 s (wire:poll in the view).
 *
 * The checks live in {@see ServerHealth}; {@see ServerAlerts} runs the same ones every minute
 * and messages the chosen numbers. Super-admins only. The page only reads, apart from asking
 * for a backup and saving who gets the alerts; both are logged.
 */
class ServerStatus extends Page
{
    protected string $view = 'filament.pages.server-status';

    protected static string|BackedEnum|null $navigationIcon = 'heroicon-o-server-stack';

    protected static string|\UnitEnum|null $navigationGroup = 'Platform';

    protected static ?string $title = 'Server status';

    protected static ?string $navigationLabel = 'Server status';

    protected static ?int $navigationSort = 90;

    /** @var array<int,array<string,mixed>> Host meters (CPU / memory / disk). */
    public array $meters = [];

    /** @var array<int,array<string,mixed>> One row per service the app depends on. */
    public array $services = [];

    /** @var array<int,array<string,mixed>> The programs that must be running. */
    public array $workers = [];

    /** @var array<int,array<string,mixed>> Every scheduled job and its last run. */
    public array $tasks = [];

    /** @var array<int,array<string,mixed>> */
    public array $backups = [];

    /** @var array<int,array<string,mixed>> Restart, updates, certificate, blocked logins. */
    public array $security = [];

    /** @var array<string,mixed> The last day's app errors, grouped. */
    public array $errors = [];

    /** @var array{enabled?: bool, numbers?: list<string>} */
    public array $alerts = [];

    /** @var array<string,string|null> Plain facts about the box: host, OS, uptime. */
    public array $facts = [];

    /** Time of the last probe (IST, H:i:s), shown in the header. */
    public ?string $checkedAt = null;

    public static function canAccess(): bool
    {
        return auth()->user()?->isSuperAdmin() ?? false;
    }

    public function mount(): void
    {
        $this->refresh();
    }

    /** Polled by wire:poll — re-runs every probe. */
    public function refresh(): void
    {
        $health = app(ServerHealth::class);
        $this->meters = $health->meters();
        $this->services = $health->services();
        $this->workers = $health->workers();
        $this->tasks = $health->tasks();
        $this->backups = $health->backups();
        $this->security = $health->security();
        $this->errors = $health->errors();
        $this->alerts = ServerAlerts::settings();

        $this->facts = [
            'host' => (string) (gethostname() ?: 'unknown host'),
            'os' => trim(php_uname('s') . ' ' . php_uname('r')),
            'uptime' => $health->uptime(),
        ];

        $this->checkedAt = BusinessClock::now()->format('H:i:s');
    }

    private function whatsAppProblem(string $problem): string
    {
        return match (true) {
            $problem === ServerAlerts::WAITING => 'WhatsApp still has to approve the alert message.',
            str_contains($problem, '131049') => 'WhatsApp blocked it as a marketing message.',
            default => 'WhatsApp or MSG91 refused it.',
        };
    }

    protected function getHeaderActions(): array
    {
        return [
            Action::make('refresh')
                ->label('Check now')
                ->icon('heroicon-m-arrow-path')
                ->color('gray')
                ->action(function (): void {
                    $this->refresh();
                    Notification::make()->title('Checked just now')->success()->send();
                }),
            Action::make('backup')
                ->label('Back up now')
                ->icon('heroicon-m-archive-box-arrow-down')
                ->color('gray')
                ->visible(fn (): bool => app(HostReport::class)->fresh())
                ->disabled(fn (): bool => app(HostReport::class)->backupRunning())
                ->requiresConfirmation()
                ->modalHeading('Back up now?')
                ->modalDescription('Saves the database and all uploaded files to the backup disk, replacing today’s copy. The site keeps working.')
                ->modalSubmitActionLabel('Back up')
                ->action(function (): void {
                    $ok = app(HostReport::class)->requestBackup();
                    AdminAction::log($ok ? 'server.backup_requested' : 'server.backup_request_failed');
                    $this->refresh();
                    $ok
                        ? Notification::make()->title('Backup starts within a minute')->body('This page shows when it’s done.')->success()->send()
                        : Notification::make()->title('Couldn’t ask for a backup')->body('The server isn’t taking requests right now. The nightly backup isn’t affected.')->danger()->send();
                }),
            Action::make('alerts')
                ->label('Alerts')
                ->icon('heroicon-m-bell-alert')
                ->color('gray')
                ->modalHeading('Server alerts')
                ->modalDescription('A message when something breaks, a reminder each day it stays broken, and one more when it’s fine. Small warnings wait until 7 AM.')
                ->modalSubmitActionLabel('Save')
                ->modalWidth('lg')
                ->fillForm(fn (): array => ServerAlerts::settings())
                ->schema([
                    Toggle::make('enabled')->label('Send alerts')->live(),
                    TagsInput::make('numbers')
                        ->label('Phone numbers')
                        ->placeholder('Type a number and press Enter')
                        ->helperText(fn (): string => AlertWhatsApp::template() !== null
                            ? 'Each gets a WhatsApp message. Haraan accounts on that number also get it in the app.'
                            : 'Haraan accounts on that number get it in the app. WhatsApp starts once WhatsApp approves the alert message.')
                        ->requiredIfAccepted('enabled')
                        ->nestedRecursiveRules(['regex:/^\+?[0-9 ]{10,16}$/'])
                        ->validationMessages(['required_if_accepted' => 'Add at least one number.', '*.regex' => 'Use a 10-digit phone number.']),
                ])
                ->extraModalFooterActions(fn (): array => [
                    Action::make('testAlert')
                        ->label('Send a test')
                        ->color('gray')
                        ->visible(fn (): bool => ServerAlerts::settings()['numbers'] !== [])
                        ->tooltip('Goes to the saved numbers')
                        ->action(function (): void {
                            $sent = app(ServerAlerts::class)->test();
                            AdminAction::log('server.alert_test', $sent);
                            $lines = [
                                $sent['whatsapp'] > 0 ? 'WhatsApp: sent.' : 'WhatsApp: not delivered. ' . $this->whatsAppProblem((string) $sent['problem']),
                                $sent['push'] > 0 ? "App: sent to {$sent['push']} signed-in " . ($sent['push'] === 1 ? 'phone.' : 'phones.') : 'App: nobody is signed in on these numbers.',
                            ];
                            $note = Notification::make()->body(implode(' ', $lines))->persistent();
                            match (true) {
                                $sent['whatsapp'] > 0 => $note->title('Test sent')->success(),
                                $sent['push'] > 0 => $note->title('Test sent to the app only')->warning(),
                                default => $note->title('The test didn’t go out')->danger(),
                            };
                            $note->send();
                        }),
                ])
                ->action(function (array $data): void {
                    ServerAlerts::save((bool) $data['enabled'], (array) ($data['numbers'] ?? []));
                    $this->alerts = ServerAlerts::settings();
                    AdminAction::log('server.alerts_saved', ['on' => $this->alerts['enabled'], 'numbers' => count($this->alerts['numbers'])]);
                    Notification::make()->title($this->alerts['enabled'] ? 'Alerts are on' : 'Alerts are off')->success()->send();
                }),
        ];
    }
}
