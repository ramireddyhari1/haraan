<?php

declare(strict_types=1);

namespace App\Services\Social;

use App\Models\Notification;
use App\Models\User;
use App\Support\MediaUrl;
use App\Support\PlatformRules;
use Illuminate\Support\Facades\Log;
use Throwable;

/**
 * Tells a player when another player does something TO them: follows them, sends them a
 * congratulations, likes or comments on their post. Each one is a bell-inbox row aimed at
 * that one player (audience_type=user), so it also reaches the phone through the same FCM
 * fan-out every notification uses.
 *
 * The row carries who did it, so the inbox can lead with their face:
 *  - source     = the kind (follow | congrats | like | comment), ≤ 12 chars
 *  - title      = the actor's display name
 *  - body       = what they did ("started following you")
 *  - image_url  = the actor's photo (absolute URL)
 *  - deep_link  = where a tap goes
 *
 * Never throws: a notice is never allowed to break the follow / like / send it rides on.
 */
final class SocialNotifier
{
    public const KINDS = ['follow', 'congrats', 'like', 'comment'];

    public function followed(User $actor, User $target): void
    {
        if (! $this->allowed('social_alerts.follow', $actor, $target)) {
            return;
        }
        // Follow, unfollow, follow again shouldn't ring twice in a week.
        $link = 'haraan://player/'.$actor->player_id;
        if ($this->recent($target, 'follow', $link, 24 * 7)) {
            return;
        }
        $this->send($actor, $target, 'follow', 'started following you', $link);
    }

    /**
     * A congratulations card sent in chat. The chat message already pushed to the phone,
     * so this row is marked pushed: it lives in the inbox only, no second buzz.
     */
    public function congratulated(User $actor, User $target, string $award, ?string $match, int $conversationId): void
    {
        if (! $this->allowed('social_alerts.congrats', $actor, $target)) {
            return;
        }
        $what = $award !== '' ? 'congratulated you on '.$award : 'congratulated you';
        if ($match !== null && $match !== '') {
            $what .= ' · '.$match;
        }
        $this->send($actor, $target, 'congrats', $what, 'haraan://chat/'.$conversationId, alreadyPushed: true);
    }

    public function likedPost(User $actor, User $owner, int $postId): void
    {
        if (! $this->allowed('social_alerts.likes', $actor, $owner)) {
            return;
        }
        $link = 'haraan://player/'.$actor->player_id;
        // Unlike + like again is the same like.
        if ($this->recent($owner, 'like', $link, 24 * 7, 'liked your photo')) {
            return;
        }
        $this->send($actor, $owner, 'like', 'liked your photo', $link);
    }

    public function commented(User $actor, User $owner, string $comment): void
    {
        if (! $this->allowed('social_alerts.comments', $actor, $owner)) {
            return;
        }
        $text = trim(preg_replace('/\s+/u', ' ', $comment) ?? '');
        if (mb_strlen($text) > 120) {
            $text = mb_substr($text, 0, 119).'…';
        }
        $this->send($actor, $owner, 'comment', 'commented: '.$text, 'haraan://player/'.$actor->player_id);
    }

    private function allowed(string $rule, User $actor, User $target): bool
    {
        if ($actor->id === $target->id || $target->is_guest || $actor->is_guest) {
            return false;
        }
        if (! PlatformRules::bool('social_alerts.enabled') || ! PlatformRules::bool($rule)) {
            return false;
        }

        return ! User::blockExistsBetween($actor, $target);
    }

    private function recent(User $target, string $kind, string $link, int $hours, ?string $body = null): bool
    {
        return Notification::query()
            ->where('audience_type', 'user')
            ->where('audience_value', (string) $target->id)
            ->where('source', $kind)
            ->where('deep_link', $link)
            ->when($body !== null, fn ($q) => $q->where('body', $body))
            ->where('created_at', '>=', now()->subHours($hours))
            ->exists();
    }

    private function send(User $actor, User $target, string $kind, string $body, string $link, bool $alreadyPushed = false): void
    {
        try {
            $name = trim((string) ($actor->name ?: $actor->username ?: 'A player'));
            $row = [
                'title' => mb_substr($name, 0, 120),
                'body' => mb_substr($body, 0, 300),
                'image_url' => $actor->avatar ? MediaUrl::resolve((string) $actor->avatar) : null,
                'deep_link' => $link,
                'audience_type' => 'user',
                'audience_value' => (string) $target->id,
                'status' => 'sent',
                'source' => $kind,
            ];
            if ($alreadyPushed) {
                $row['pushed_at'] = now();
            }
            Notification::query()->create($row);
        } catch (Throwable $e) {
            Log::warning('social notification failed: '.$e->getMessage(), ['kind' => $kind, 'target' => $target->id]);
        }
    }
}
