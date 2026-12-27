<?php

declare(strict_types=1);

namespace App\Services\Ops;

use App\Models\AppSetting;
use App\Models\DeviceToken;
use App\Models\Notification;
use App\Models\User;
use App\Services\Fcm\FcmClient;
use App\Services\WhatsAppService;
use App\Support\AdminWhatsApp;
use App\Support\MessageContext;
use App\Support\PhoneNumber;
use Illuminate\Support\Facades\Log;
use Throwable;

/**
 * Tells the chosen phone numbers, by WhatsApp and by app push, when something on the server breaks, and when it is fine
 * again. One message per problem, a reminder after a day, nothing for a blip.
 *
 * Sends straight to the phone instead of through the queue: a stopped queue is one of the
 * things it has to report.
 */
final class ServerAlerts
{
    private const GROUP = 'server_alerts';

    /** Checks in a row (one a minute) before a problem is real, or over. */
    private const CONFIRM = 2;

    private const REMIND_SECONDS = 86400;

    private const LINK = 'https://haraan.app/control/server-status';

    public function __construct(private readonly FcmClient $fcm, private readonly WhatsAppService $whatsapp) {}

    /** @return array{enabled: bool, numbers: list<string>} numbers in E.164, "+919876543210" */
    public static function settings(): array
    {
        $raw = AppSetting::group(self::GROUP);

        return [
            'enabled' => ($raw['server_alerts_enabled'] ?? '0') === '1',
            'numbers' => array_values(array_filter((array) json_decode((string) ($raw['server_alerts_numbers'] ?? '[]'), true), 'is_string')),
        ];
    }

    /** @param array<string> $numbers */
    public static function save(bool $enabled, array $numbers): void
    {
        $clean = array_values(array_unique(array_map(fn ($n): string => PhoneNumber::e164((string) $n), $numbers)));
        AppSetting::set('server_alerts_enabled', $enabled ? '1' : '0', self::GROUP);
        AppSetting::set('server_alerts_numbers', (string) json_encode($clean), self::GROUP);
    }

    /**
     * @param  list<array<string,mixed>>  $rows  from {@see ServerHealth::all()}
     * @return array{new: list<string>, over: list<string>}
     */
    public function run(array $rows): array
    {
        $to = $this->recipients();
        if (! $to['enabled'] || $to['numbers'] === []) {
            return ['new' => [], 'over' => []];
        }

        $file = OpsState::path('alerts.json');
        $state = OpsState::read($file);
        $new = $over = $remind = [];
        foreach ($rows as $row) {
            $key = (string) $row['key'];
            $bad = $row['status'] === 'down' || ($row['status'] === 'warn' && ($row['alert'] ?? false));
            $s = ($state[$key] ?? []) + ['bad' => 0, 'good' => 0, 'told' => 0];
            $s['bad'] = $bad ? $s['bad'] + 1 : 0;
            $s['good'] = $bad ? 0 : $s['good'] + 1;
            $state[$key] = $s;

            // Nobody is woken for something that can wait until morning.
            $wait = $row['status'] === 'warn' && $this->night();
            if ($bad && ! $wait && $s['told'] === 0 && $s['bad'] >= ($row['delay'] ?? self::CONFIRM)) {
                $new[$key] = $row;
            } elseif ($bad && $s['told'] > 0 && now()->timestamp - $s['told'] >= self::REMIND_SECONDS && ! $this->night()) {
                $remind[$key] = $row;
            } elseif (! $bad && $s['told'] > 0 && $s['good'] >= self::CONFIRM) {
                $over[$key] = $row;
            }
        }

        // "told" only moves once a message got out: with the internet down this tries again each minute.
        if ($new !== [] && $this->tell($to, ...$this->words($new, 'Server problem'))) {
            foreach (array_keys($new) as $k) {
                $state[$k]['told'] = now()->timestamp;
            }
        }
        if ($remind !== [] && $this->tell($to, ...$this->words($remind, 'Still a problem'))) {
            foreach (array_keys($remind) as $k) {
                $state[$k]['told'] = now()->timestamp;
            }
        }
        if ($over !== []) {
            $names = implode(', ', array_column($over, 'name'));
            if ($this->tell($to, 'Server is OK again', "{$names}: working normally.")) {
                foreach (array_keys($over) as $k) {
                    $state[$k]['told'] = 0;
                }
            }
        }

        // Only what is still being counted needs keeping.
        $state = array_filter($state, fn (array $s): bool => $s['bad'] > 0 || $s['told'] > 0);
        OpsState::edit($file, fn (): array => $state);

        return ['new' => array_keys($new), 'over' => array_keys($over)];
    }

    /** @return array{whatsapp: int, push: int} how many of each went out */
    public function test(): array
    {
        return $this->deliver($this->recipients(), 'Server alerts are working', 'You’ll get a message like this when something on the server needs a look.');
    }

    /**
     * Who to tell. Kept in a file as well, so a broken database can still be reported.
     *
     * @return array{enabled: bool, numbers: list<string>, users: list<int>, phones: list<array{token: string, admin: bool}>, template: ?array{name: string, locale: string}}
     */
    private function recipients(): array
    {
        $file = OpsState::path('alert-recipients.json');
        try {
            $settings = self::settings();
            $users = $settings['numbers'] === [] ? collect() : User::query()
                ->where(function ($q) use ($settings): void {
                    foreach ($settings['numbers'] as $n) {
                        $q->orWhere('phone', $n)->orWhere('phone', ltrim($n, '+'))->orWhere('phone', substr($n, -10));
                    }
                })->get()->filter(fn (User $u): bool => $u->isAccountActive())->keyBy('id');
            $template = AdminWhatsApp::template();
            $to = $settings + [
                'users' => $users->keys()->all(),
                'phones' => DeviceToken::pushable()->whereIn('user_id', $users->keys())->get()
                    ->map(fn (DeviceToken $d): array => ['token' => (string) $d->token, 'admin' => $users[$d->user_id]->isSuperAdmin()])->values()->all(),
                'template' => $template ? ['name' => (string) $template->provider_template_id, 'locale' => (string) ($template->locale ?: 'en')] : null,
            ];
            OpsState::edit($file, fn (): array => $to);

            return $to;
        } catch (Throwable $e) {
            Log::warning('server alerts: using the saved recipients: ' . $e->getMessage());

            return OpsState::read($file) + ['enabled' => false, 'numbers' => [], 'users' => [], 'phones' => [], 'template' => null];
        }
    }

    /** @param array<string,array<string,mixed>> $rows @return array{0: string, 1: string} */
    private function words(array $rows, string $lead): array
    {
        $first = reset($rows);
        if (count($rows) === 1) {
            return ["{$lead}: {$first['name']}", trim(($first['note'] ?? ($first['status'] === 'down' ? 'Down' : 'Needs a look')) . '. ' . $first['detail'])];
        }

        return ["{$lead}: " . count($rows) . ' things', implode(', ', array_map(fn (array $r): string => $r['name'] . (filled($r['note'] ?? null) ? ' (' . mb_strtolower((string) $r['note']) . ')' : ''), $rows))];
    }

    /** WhatsApp and push, then the bell inbox. True when at least one message got out. */
    private function tell(array $to, string $title, string $body): bool
    {
        if (array_sum($this->deliver($to, $title, $body)) === 0) {
            return false;
        }
        foreach ($to['users'] as $id) {
            try {
                Notification::query()->create([
                    'title' => mb_substr($title, 0, 120), 'body' => mb_substr($body, 0, 400),
                    'audience_type' => 'user', 'audience_value' => (string) $id,
                    'status' => 'sent', 'pushed_at' => now(), 'source' => 'server',
                ]);
            } catch (Throwable $e) {
                Log::warning('server alert inbox row failed: ' . $e->getMessage());
            }
        }

        return true;
    }

    /** @return array{whatsapp: int, push: int} */
    private function deliver(array $to, string $title, string $body): array
    {
        $sent = ['whatsapp' => 0, 'push' => 0];
        if ($to['template'] !== null) {
            foreach ($to['numbers'] as $number) {
                try {
                    // The team template: "Hi {name}, this is a message from the Haraan team. {text}"
                    $ok = $this->whatsapp->sendTemplate($number, $to['template']['name'], ['there', mb_substr("{$title}. {$body}", 0, 500)],
                        new MessageContext(category: MessageContext::UTILITY, templateKey: AdminWhatsApp::TEMPLATE_KEY, contextType: 'server_alert'), $to['template']['locale']);
                    $sent['whatsapp'] += $ok ? 1 : 0;
                } catch (Throwable $e) {
                    Log::warning('server alert WhatsApp failed: ' . $e->getMessage());
                }
            }
        }
        foreach ($to['phones'] as $phone) {
            // Only a super admin can open the page the alert is about.
            $data = ['type' => 'server'] + ($phone['admin'] ? ['deep_link' => self::LINK] : []);
            $sent['push'] += $this->fcm->send($phone['token'], mb_substr($title, 0, 120), mb_substr($body, 0, 400), $data) === FcmClient::OK ? 1 : 0;
        }

        return $sent;
    }

    private function night(): bool
    {
        $hour = (int) now('Asia/Kolkata')->format('G');

        return $hour >= 22 || $hour < 7;
    }
}
