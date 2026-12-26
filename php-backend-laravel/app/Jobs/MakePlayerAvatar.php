<?php

declare(strict_types=1);

namespace App\Jobs;

use App\Models\DeviceToken;
use App\Models\User;
use App\Services\Fcm\FcmClient;
use App\Services\PlayerAvatarMaker;
use Illuminate\Bus\Queueable;
use Illuminate\Contracts\Queue\ShouldQueue;
use Illuminate\Foundation\Bus\Dispatchable;
use Illuminate\Queue\InteractsWithQueue;
use Illuminate\Support\Facades\Log;
use Illuminate\Support\Facades\Storage;

/**
 * Makes one player's AI avatar in the background (queue "avatars"), from the face photo the
 * request already checked and cropped. The image model is slow and, when busy, slower than
 * any web request may wait — so it runs here, a few at a time, with retries, and the player
 * is pushed when it is ready.
 *
 * Production runs dedicated workers for this queue (haraan-queue-avatars@N), so a burst of
 * new players never delays chat pushes or live-score broadcasts on the default queue.
 */
final class MakePlayerAvatar implements ShouldQueue
{
    use Dispatchable;
    use InteractsWithQueue;
    use Queueable;

    /** Google's image model times out in bursts; a second or third try usually gets through. */
    public int $tries = 3;

    /** Past the 120 s image call plus the file work, so the job never dies before the call. */
    public int $timeout = 180;

    /** @return list<int> */
    public function backoff(): array
    {
        return [15, 45];
    }

    public function __construct(
        public int $userId,
        public string $photoPath,
        public string $mime,
    ) {}

    public function handle(PlayerAvatarMaker $maker, FcmClient $fcm): void
    {
        $user = User::find($this->userId);
        $disk = Storage::disk('local');
        if (! $user instanceof User || ! $disk->exists($this->photoPath)) {
            if ($user instanceof User) {
                $maker->setStatus($user, null);
            }

            return;
        }

        // Deleted since they asked: their face photo goes, and is not sent to the AI.
        if (strtolower((string) $user->status) === 'deleted') {
            $disk->delete($this->photoPath);
            $maker->setStatus($user, null);

            return;
        }

        // Still "making" on a retry — keeps the stale-job clock from expiring mid-retry.
        $maker->setStatus($user, 'making');
        $started = microtime(true);
        $result = $maker->finish($user, (string) $disk->get($this->photoPath), $this->mime);
        $seconds = (int) round(microtime(true) - $started);
        if (! $result['ok']) {
            Log::info('player avatar try failed', ['user' => $this->userId, 'try' => $this->attempts(), 'seconds' => $seconds, 'retry' => $result['retry'] ?? true]);
            if (($result['retry'] ?? true) === false) {
                // Google refused this photo for good: say so now, not after three tries.
                $this->fail(new \RuntimeException((string) ($result['error'] ?? PlayerAvatarMaker::BLOCKED_ERROR)));

                return;
            }
            // Throwing hands it back to the queue for the next try (backoff above); the last
            // failure lands in failed().
            throw new \RuntimeException('avatar not made: ' . ($result['error'] ?? 'unknown'));
        }

        Log::info('player avatar made', ['user' => $this->userId, 'try' => $this->attempts(), 'seconds' => $seconds]);
        $disk->delete($this->photoPath);
        $maker->setStatus($user, null);
        $this->push($user, $fcm, 'Your player avatar is ready', 'Open your profile to see it.', 'player_avatar');
    }

    public function failed(?\Throwable $e): void
    {
        Log::warning('player avatar job gave up: ' . ($e?->getMessage() ?? ''), ['user' => $this->userId]);
        Storage::disk('local')->delete($this->photoPath);
        $user = User::find($this->userId);
        if (! $user instanceof User) {
            return;
        }
        $blocked = $e !== null && $e->getMessage() === PlayerAvatarMaker::BLOCKED_ERROR;
        app(PlayerAvatarMaker::class)->setStatus(
            $user,
            'failed',
            $blocked ? PlayerAvatarMaker::BLOCKED_ERROR : 'We couldn’t make your avatar just now. Please try again in a few minutes.',
        );
        // The app no longer waits on a spinner, so a failure has to reach the player too.
        $this->push(
            $user,
            app(FcmClient::class),
            'Your avatar wasn’t made',
            $blocked ? 'Try another clear, front-facing photo from your profile.' : 'Open your profile to try again.',
            'player_avatar_failed',
        );
    }

    /** A push to the player's phones. Best effort: the profile shows the state anyway. */
    private function push(User $user, FcmClient $fcm, string $title, string $body, string $type): void
    {
        if (! $fcm->isConfigured()) {
            return;
        }
        try {
            DeviceToken::pushable()->where('user_id', $user->id)->get()->each(function (DeviceToken $device) use ($fcm, $title, $body, $type): void {
                $result = $fcm->send($device->token, $title, $body, ['type' => $type]);
                if ($result === FcmClient::INVALID) {
                    $device->delete();
                }
            });
        } catch (\Throwable $e) {
            Log::warning('player avatar push failed: ' . $e->getMessage());
        }
    }
}
