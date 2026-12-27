<?php

declare(strict_types=1);

namespace App\Services\Ops;

use App\Models\MessageLog;
use App\Models\MessageTemplate;
use App\Services\WhatsAppService;
use App\Support\MessageContext;
use App\Support\PhoneNumber;
use Illuminate\Support\Facades\Http;
use Throwable;

/**
 * Server alerts over WhatsApp: their own Utility template, and what really became of a message.
 *
 * They don't use the team template (haraan_team_message): WhatsApp files that under Marketing,
 * and drops marketing messages with error 131049 after MSG91 has already answered "success".
 */
final class AlertWhatsApp
{
    public const KEY = 'ops.server_alert';

    public const NAME = 'haraan_server_alert';

    public const BODY = "Haraan server alert\n\nWhat: {{1}}\nDetails: {{2}}\nTime: {{3}}\n\nThis is an automatic status message for the Haraan system administrator.";

    /** Looks at the delivery report this often, one second apart. A refusal is known within about a second. */
    private const LOOKS = 6;

    public function __construct(private readonly WhatsAppService $whatsapp) {}

    /** The row /control → Templates shows. Draft until WhatsApp approves it. */
    public static function row(): MessageTemplate
    {
        return MessageTemplate::query()->firstOrCreate(['key' => self::KEY], [
            'name' => 'Server alert', 'channel' => 'whatsapp', 'category' => 'utility', 'locale' => 'en',
            'body' => self::BODY, 'provider_template_id' => self::NAME, 'status' => 'draft', 'is_active' => true,
            'variables' => ['1' => 'what happened', '2' => 'details', '3' => 'time in India'],
        ]);
    }

    /** @return array{name: string, locale: string}|null null until it is approved */
    public static function template(): ?array
    {
        $row = self::row();

        return $row->is_active && $row->isApproved() && filled($row->provider_template_id)
            ? ['name' => (string) $row->provider_template_id, 'locale' => (string) ($row->locale ?: 'en')] : null;
    }

    /** Turns the template on by itself once WhatsApp has approved it, but only as Utility. */
    public function checkApproval(): void
    {
        $row = self::row();
        if ($row->isApproved()) {
            return;
        }
        $number = preg_replace('/\D/', '', (string) config('services.whatsapp.msg91.integrated_number'));
        $data = (array) $this->msg91()->get("/whatsapp/get-template/{$number}/")->json('data');
        foreach ($data as $t) {
            if (! is_array($t) || ($t['name'] ?? '') !== $row->provider_template_id || strtoupper((string) ($t['category'] ?? '')) !== 'UTILITY') {
                continue;
            }
            foreach ((array) ($t['languages'] ?? []) as $l) {
                if (strtolower((string) ($l['status'] ?? '')) === 'approved' && ($l['language'] ?? '') === $row->locale) {
                    $row->update(['status' => 'approved']);
                }
            }
        }
    }

    /**
     * @param  array{name: string, locale: string}  $template
     * @return string|null null when it is delivered or on its way, otherwise why it isn't
     */
    public function send(string $number, array $template, string $what, string $details): ?string
    {
        $vars = [mb_substr($what, 0, 120), mb_substr($details, 0, 500), now('Asia/Kolkata')->format('j M, g:i A')];
        try {
            $ok = $this->whatsapp->sendTemplate($number, $template['name'], $vars,
                new MessageContext(category: MessageContext::UTILITY, templateKey: self::KEY, contextType: 'server_alert'), $template['locale']);
        } catch (Throwable $e) {
            return $e->getMessage();
        }

        return $ok ? $this->refusal($number) : 'MSG91 refused it';
    }

    private function refusal(string $number): ?string
    {
        try {
            $log = MessageLog::query()->where('template_key', self::KEY)->where('recipient', PhoneNumber::e164($number))->latest('id')->first();
            $id = (string) $log?->provider_message_id;
            $today = now('Asia/Kolkata')->toDateString();
            for ($i = 0; $id !== '' && $i < self::LOOKS; $i++) {
                \Illuminate\Support\Sleep::for(1)->second();
                $rows = (array) $this->msg91()->post("/report/logs/wa?startDate={$today}&endDate={$today}")->json('data');
                $row = collect($rows)->first(fn ($r): bool => is_array($r) && ($r['requestId'] ?? null) === $id);
                $status = strtolower((string) ($row['status'] ?? ''));
                if ($status === 'failed') {
                    $why = (string) ($row['failureReason'] ?? 'WhatsApp refused it');
                    $log->forceFill(['status' => 'failed', 'error' => $why])->save();

                    return $why;
                }
                if (in_array($status, ['sent', 'delivered', 'read'], true)) {
                    return null;
                }
            }
        } catch (Throwable) {
            // No report is not a refusal.
        }

        return null;
    }

    private function msg91(): \Illuminate\Http\Client\PendingRequest
    {
        $c = (array) config('services.whatsapp.msg91');

        return Http::withHeaders(['authkey' => (string) ($c['auth_key'] ?? ''), 'accept' => 'application/json'])
            ->baseUrl(rtrim((string) ($c['base_url'] ?? 'https://control.msg91.com/api/v5'), '/'))->connectTimeout(3)->timeout(8);
    }
}
