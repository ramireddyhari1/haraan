<?php

declare(strict_types=1);

namespace App\Models;

use Illuminate\Database\Eloquent\Model;
use Illuminate\Database\Eloquent\Relations\BelongsTo;

/**
 * One face photo a player sent for their avatar, and what the team did with it.
 *
 * waiting → done (an avatar was uploaded), rejected (they were asked for another photo) or
 * removed (junk; the player was not told).
 */
class AvatarRequest extends Model
{
    public const WAITING = 'waiting';

    public const DONE = 'done';

    public const REJECTED = 'rejected';

    /** Junk, taken off the list without telling the player. */
    public const REMOVED = 'removed';

    /** Why a photo can't be used: label for the team => sentence for the player. */
    public const PROBLEMS = [
        'no_face' => ['No face in the photo', 'We couldn’t see a face. Use a clear front-facing photo of yourself.'],
        'not_front' => ['Not facing the camera', 'Face the camera straight on, like a passport photo.'],
        'covered' => ['Face is covered', 'Your face is covered. Take off sunglasses, mask or cap and try again.'],
        'too_dark' => ['Too dark or blurry', 'The photo is too dark or blurry. Try again in good light.'],
        'many_faces' => ['More than one person', 'More than one person is in this photo. Use a photo of just you.'],
        'not_a_photo' => ['Not a real photo', 'Use a real photo of yourself, not a drawing or a screenshot.'],
    ];

    protected $guarded = [];

    protected $casts = ['handled_at' => 'datetime', 'reminded_at' => 'datetime'];

    public function user(): BelongsTo
    {
        return $this->belongsTo(User::class);
    }

    public function handler(): BelongsTo
    {
        return $this->belongsTo(User::class, 'handled_by');
    }

    /** Asked for another photo, and still nothing from them: no newer photo, no avatar. */
    public function unanswered(): bool
    {
        return $this->status === self::REJECTED
            && $this->user instanceof User
            && blank($this->user->player_avatar)
            && strtolower((string) $this->user->status) !== 'deleted'
            && ! self::query()->where('user_id', $this->user_id)->where('id', '>', $this->id)->exists();
    }

    public static function waitingFor(User $user): ?self
    {
        return self::query()->where('user_id', $user->id)->where('status', self::WAITING)->oldest('id')->first();
    }
}
