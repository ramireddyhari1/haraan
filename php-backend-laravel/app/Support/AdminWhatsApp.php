<?php

declare(strict_types=1);

namespace App\Support;

use App\Models\AdminAction;
use App\Models\MessageTemplate;
use App\Models\User;
use App\Services\TemplateResolver;
use App\Services\WhatsAppService;

/**
 * A WhatsApp message typed by Haraan staff in /control and sent from Haraan's own
 * business number — instead of opening wa.me on the staff member's personal phone.
 *
 * WhatsApp decides how it may go:
 *  - the person wrote to Haraan in the last 24 hours → free text, exactly as typed;
 *  - otherwise only an approved template may start the chat → the text rides in
 *    `admin.direct_message` ("Hi {name}, this is a message from the Haraan team…");
 *  - neither → it can't be sent, and the modal says why instead of failing silently.
 */
final class AdminWhatsApp
{
    public const TEMPLATE_KEY = 'admin.direct_message';

    public const MODE_TEXT = 'text';

    public const MODE_TEMPLATE = 'template';

    public const MODE_BLOCKED = 'blocked';

    /** The number in E.164 digits (91XXXXXXXXXX), or null when it can't be messaged. */
    public static function number(User $user): ?string
    {
        $d = preg_replace('/\D+/', '', (string) $user->phone) ?? '';
        if (strlen($d) === 10) {
            $d = '91'.$d;
        }

        return strlen($d) >= 11 && strlen($d) <= 15 ? $d : null;
    }

    public static function mode(User $user): string
    {
        $n = self::number($user);
        if ($n === null) {
            return self::MODE_BLOCKED;
        }
        if (app(TemplateResolver::class)->hasOpenServiceWindow('whatsapp', $n)) {
            return self::MODE_TEXT;
        }

        return self::template() !== null ? self::MODE_TEMPLATE : self::MODE_BLOCKED;
    }

    /** The approved template, or null while it is unregistered / awaiting WhatsApp. */
    public static function template(): ?MessageTemplate
    {
        $t = MessageTemplate::query()->where('key', self::TEMPLATE_KEY)->where('channel', 'whatsapp')
            ->where('is_active', true)->first();

        return $t !== null && $t->isApproved() && filled($t->provider_template_id) ? $t : null;
    }

    public static function firstName(User $user): string
    {
        $first = trim((string) strtok(trim((string) $user->name), ' '));

        return $first !== '' ? $first : 'there';
    }

    /** One line saying how the message will go, for the modal. */
    public static function explain(User $user): string
    {
        return match (self::mode($user)) {
            self::MODE_TEXT => 'They wrote to Haraan on WhatsApp in the last 24 hours, so it goes exactly as you type it.',
            self::MODE_TEMPLATE => 'They haven\'t written to Haraan in the last 24 hours. WhatsApp only lets a business start a chat '
                .'with an approved template, so it goes as: "Hi '.self::firstName($user).', this is a message from the Haraan team. '
                .'[your message] You can reply to this chat if you have any questions." Line breaks become spaces.',
            default => self::number($user) === null
                ? 'There is no usable phone number on this account.'
                : 'Can\'t send yet. They haven\'t written to Haraan in the last 24 hours, and the "Message from the Haraan team" '
                    .'template (haraan_team_message) isn\'t approved. Submit it in MSG91, then mark it approved in Platform → Templates.',
        };
    }

    /**
     * Send it. Returns the mode used, or null when nothing went out (blocked, or the
     * provider refused — the messaging ledger has the provider's reason).
     */
    public static function send(User $user, string $message, ?User $staff = null): ?string
    {
        $message = trim($message);
        $mode = self::mode($user);
        $n = self::number($user);
        if ($message === '' || $n === null || $mode === self::MODE_BLOCKED) {
            return null;
        }

        $wa = app(WhatsAppService::class);
        $partnerId = strtoupper((string) $user->role) === 'PARTNER' ? $user->id : null;

        $ok = $mode === self::MODE_TEXT
            ? $wa->sendMessage($n, $message, new MessageContext(
                partnerId: $partnerId,
                category: MessageContext::SERVICE,
                contextType: 'user',
                contextId: $user->id,
            ))
            : $wa->sendTemplate($n, (string) self::template()?->provider_template_id, [self::firstName($user), $message],
                new MessageContext(
                    partnerId: $partnerId,
                    category: MessageContext::UTILITY,
                    templateKey: self::TEMPLATE_KEY,
                    contextType: 'user',
                    contextId: $user->id,
                ),
                (string) (self::template()?->locale ?: 'en'));

        AdminAction::log($ok ? 'user.whatsapp_sent' : 'user.whatsapp_failed', [
            'mode' => $mode,
            'message' => mb_substr($message, 0, 500),
            'by' => $staff?->name,
        ], $user);

        return $ok ? $mode : null;
    }
}
