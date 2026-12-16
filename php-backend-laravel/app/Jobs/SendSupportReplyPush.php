<?php

declare(strict_types=1);

namespace App\Jobs;

use App\Models\DeviceToken;
use App\Models\SupportMessage;
use App\Services\Fcm\FcmClient;
use Illuminate\Bus\Queueable;
use Illuminate\Contracts\Queue\ShouldQueue;
use Illuminate\Foundation\Bus\Dispatchable;
use Illuminate\Queue\InteractsWithQueue;
use Illuminate\Support\Str;

/**
 * "Haraan support replied" on the player's phone. Without it a reply waited until they
 * opened the chat again by chance. Taps open the support chat (`haraan://support`;
 * app builds before that link just open the app).
 */
final class SendSupportReplyPush implements ShouldQueue
{
    use Dispatchable;
    use InteractsWithQueue;
    use Queueable;

    public function __construct(public int $messageId)
    {
    }

    public function handle(FcmClient $fcm): void
    {
        if (! $fcm->isConfigured()) {
            return;
        }
        $message = SupportMessage::query()->with('thread')->find($this->messageId);
        $userId = $message?->thread?->user_id;
        if ($message === null || $message->sender_type !== 'admin' || $userId === null) {
            return;
        }

        $body = Str::limit(trim((string) $message->body), 140);
        $data = [
            'type' => 'support',
            'thread_id' => (string) $message->thread_id,
            'deep_link' => 'haraan://support',
        ];

        DeviceToken::pushable()
            ->where('user_id', $userId)
            ->where('platform', '!=', DeviceToken::PLATFORM_WEB)
            ->chunkById(50, function ($tokens) use ($fcm, $body, $data): void {
                foreach ($tokens as $device) {
                    if ($fcm->send($device->token, 'Haraan support', $body, $data) === FcmClient::INVALID) {
                        $device->delete();
                    }
                }
            });
    }
}
