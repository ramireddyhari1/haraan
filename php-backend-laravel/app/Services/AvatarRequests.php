<?php

declare(strict_types=1);

namespace App\Services;

use App\Models\AvatarRequest;
use App\Models\Notification;
use App\Models\User;
use App\Support\MediaUrl;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\Log;
use Illuminate\Support\Facades\Storage;
use Throwable;

/**
 * Avatars made by hand: the player's checked face photo waits here, someone on the team makes
 * the avatar from it and uploads it in /control → Player avatars.
 *
 * The player hears about each step through the bell inbox, which also pushes to the phone:
 * photo received, avatar ready, or another photo needed.
 */
final class AvatarRequests
{
    /** notifications.source for all three notices. */
    public const SOURCE = 'avatar';

    /** Puts the photo (already on the private disk) in the queue. One waiting photo per player. */
    public function open(User $user, string $photoPath, string $mime): AvatarRequest
    {
        // Two taps at once must not become two requests.
        [$request, $new] = Cache::lock('avatar-request:' . $user->id, 10)->block(5, function () use ($user, $photoPath, $mime): array {
            $waiting = AvatarRequest::waitingFor($user);
            if ($waiting !== null) {
                Storage::disk('local')->delete($photoPath);

                return [$waiting, false];
            }

            return [AvatarRequest::query()->create([
                'user_id' => $user->id,
                'status' => AvatarRequest::WAITING,
                'face_photo' => $photoPath,
                'mime' => $mime,
            ]), true];
        });

        if ($new) {
            $this->notify($user, 'Photo received', 'Your player avatar is being made and will arrive soon. We’ll tell you when it’s ready.');
        }

        return $request;
    }

    /**
     * The player has their avatar, however it was made: closes the waiting request and tells
     * them. Nothing happens when they had none waiting. $photoKept: users.face_photo now
     * points at the request's photo, so the file must stay.
     */
    public function settle(User $user, bool $photoKept = false): void
    {
        $request = AvatarRequest::waitingFor($user);
        if ($request === null) {
            return;
        }
        $this->close($request, AvatarRequest::DONE, null, $photoKept);
        $this->notify(
            $user,
            'You got your avatar',
            'Your Haraan player avatar is ready. Tap to see it on your profile.',
            MediaUrl::resolve((string) $user->player_avatar),
        );
    }

    /** The photo can't be used: it is deleted and the player is told why, so they can send another. */
    public function reject(AvatarRequest $request, string $problem): bool
    {
        if ($request->status !== AvatarRequest::WAITING) {
            return false;
        }
        $this->close($request, AvatarRequest::REJECTED, mb_substr(trim($problem), 0, 300));
        if ($request->user instanceof User) {
            $this->notify($request->user, 'Your avatar needs a new photo', $request->problem . ' Open your profile to send another.');
        }

        return true;
    }

    /**
     * The player already has an avatar but it needs doing again: the avatar is taken down and
     * they are asked for a new photo, with the reason.
     */
    public function askForNew(User $user, string $problem): void
    {
        app(PlayerAvatarMaker::class)->reset($user);
        $request = AvatarRequest::waitingFor($user) ?? AvatarRequest::query()->create(['user_id' => $user->id, 'status' => AvatarRequest::WAITING]);
        $this->reject($request->setRelation('user', $user), $problem);
    }

    /** One nudge a day to a player who was asked for another photo and hasn't sent one. */
    public function remind(AvatarRequest $request): bool
    {
        if (! $request->unanswered() || $request->reminded_at?->isAfter(now()->subDay())) {
            return false;
        }
        $request->forceFill(['reminded_at' => now()])->save();
        $this->notify($request->user, 'We still need your photo', 'Send a clear front-facing photo from your profile and we’ll make your player avatar.');

        return true;
    }

    /** Junk: off the list and deleted, and the player hears nothing. They can still send a photo. */
    public function remove(AvatarRequest $request): bool
    {
        if ($request->status !== AvatarRequest::WAITING) {
            return false;
        }
        $this->close($request, AvatarRequest::REMOVED, null);

        return true;
    }

    /** A better photo of the same player, found by the team, in place of the one they sent. */
    public function swapPhoto(AvatarRequest $request, string $bytes, string $mime): void
    {
        [$bytes, $mime] = PlayerAvatarMaker::shrink($bytes, $mime);
        $ext = match ($mime) { 'image/png' => 'png', 'image/webp' => 'webp', default => 'jpg' };
        $old = (string) $request->face_photo;
        $path = 'face-photos/' . $request->user_id . '-' . strtolower(\Illuminate\Support\Str::random(16)) . '.' . $ext;
        Storage::disk('local')->put($path, $bytes);
        $request->forceFill(['face_photo' => $path, 'mime' => $mime])->save();
        if ($old !== '') {
            Storage::disk('local')->delete($old);
        }
    }

    /** Account deletion: no photo and no trace of the requests is kept. */
    public function forget(User $user): void
    {
        foreach (AvatarRequest::query()->where('user_id', $user->id)->get() as $request) {
            if (filled($request->face_photo)) {
                Storage::disk('local')->delete((string) $request->face_photo);
            }
            $request->delete();
        }
    }

    private function close(AvatarRequest $request, string $status, ?string $problem, bool $photoKept = false): void
    {
        if (! $photoKept && filled($request->face_photo)) {
            Storage::disk('local')->delete((string) $request->face_photo);
        }
        $request->forceFill([
            'status' => $status,
            'problem' => $problem,
            'face_photo' => null,
            'handled_by' => auth()->id(),
            'handled_at' => now(),
        ])->save();
    }

    /** Never throws: a notice must not break the upload it rides on. */
    private function notify(User $user, string $title, string $body, ?string $image = null): void
    {
        try {
            Notification::query()->create([
                'title' => $title,
                'body' => mb_substr($body, 0, 400),
                'image_url' => $image ?: null,
                'deep_link' => filled($user->player_id) ? 'haraan://player/' . $user->player_id : null,
                'audience_type' => 'user',
                'audience_value' => (string) $user->id,
                'status' => 'sent',
                'source' => self::SOURCE,
            ]);
        } catch (Throwable $e) {
            Log::warning('avatar notice failed: ' . $e->getMessage(), ['user' => $user->id]);
        }
    }
}
