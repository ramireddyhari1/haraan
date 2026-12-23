<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\DeviceToken;
use App\Models\Notification;
use App\Models\NotificationRead;
use App\Models\User;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;

/**
 * The app's bell inbox. Lists the delivered notifications that target the
 * signed-in user (global + their segment), with per-user read state, and lets
 * the app mark them read. Admins compose/send from the Filament "Notifications"
 * resource; delivery to open apps rides the existing Reverb `notifications` signal.
 */
final class NotificationsController extends Controller
{
    /**
     * GET /api/notifications
     * The user's inbox (newest first) + unread count.
     */
    public function index(Request $request): JsonResponse
    {
        $user = $this->user($request);
        if (!$user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $readIds = NotificationRead::query()
            ->where('user_id', $user->id)
            ->pluck('notification_id')
            ->all();
        $readSet = array_flip($readIds);

        $rows = Notification::query()
            ->sent()
            ->forUser($user)
            ->limit(50)
            ->get();

        // A player alert (follow / congratulations / like / comment) names the player who
        // did it in its link; resolve "do I follow them already" for all of them in one
        // query so a follow alert can offer "Follow back" only when it means something.
        $actorOf = static function (Notification $n): ?string {
            if (! in_array($n->source, \App\Services\Social\SocialNotifier::KINDS, true)) {
                return null;
            }

            return preg_match('#^haraan://player/(HRN[0-9A-Za-z]+)$#', (string) $n->deep_link, $m) === 1 ? $m[1] : null;
        };
        $actorIds = $rows->map($actorOf)->filter()->unique()->values()->all();
        $followed = $actorIds === [] ? [] : array_flip(
            $user->following()->whereIn('player_id', $actorIds)->pluck('player_id')->all()
        );

        // A reward notice names its badges in words ("…: new badge: 10 Matches, 5 wins").
        // Look each name up once so the app can draw the real medal (tier + icon), the same
        // artwork the profile and MVP tab use, instead of a stand-in.
        $badgeNames = static function (Notification $n): array {
            if ($n->source !== 'rewards' || preg_match('/new badges?:\s*([^·]+)/iu', (string) $n->body, $m) !== 1) {
                return [];
            }

            return array_values(array_filter(array_map('trim', explode(', ', $m[1])), fn ($v) => $v !== ''));
        };
        $allNames = $rows->flatMap($badgeNames)->map(fn ($v) => mb_strtolower($v))->unique()->values()->all();
        $art = [];
        if ($allNames !== []) {
            foreach (\App\Models\BadgeDefinition::query()
                ->whereIn(\Illuminate\Support\Facades\DB::raw('lower(name)'), $allNames)
                ->get(['name', 'tier', 'icon']) as $d) {
                $art[mb_strtolower((string) $d->name)] ??= ['tier' => (string) $d->tier, 'icon' => (string) $d->icon];
            }
        }

        // Whether each join request can still be answered, and how it ended if not.
        $joins = \App\Services\JoinRequestNotices::forInbox($user, $rows);

        $items = $rows
            ->map(fn (Notification $n): array => [
                'id'         => $n->id,
                'title'      => $n->title,
                'body'       => $n->body,
                'image_url'  => $n->image_url,
                'deep_link'  => $n->deep_link,
                // What kind of notice this is ('rewards', 'composer', null for the rest).
                // The app styles a reward differently from a join request; without this it
                // has to guess from the deep link.
                'source'     => $n->source,
                // The player behind a player alert, and whether you follow them.
                'actor_id'   => $actorOf($n),
                // The medals a reward notice is about, in the order it names them.
                'badges'     => array_values(array_filter(array_map(
                    fn (string $name): ?array => isset($art[mb_strtolower($name)])
                        ? ['name' => $name] + $art[mb_strtolower($name)]
                        : null,
                    $badgeNames($n),
                ))),
                'following'  => ($a = $actorOf($n)) !== null ? isset($followed[$a]) : null,
                'join'       => $joins[(int) $n->id] ?? null,
                'read'       => isset($readSet[$n->id]),
                'created_at' => ($n->sent_at ?? $n->created_at)?->toIso8601String(),
            ])->all();

        $unread = 0;
        foreach ($items as $i) {
            if (!$i['read']) {
                $unread++;
            }
        }

        return response()->json([
            'unread'        => $unread,
            'notifications' => $items,
        ]);
    }

    /**
     * POST /api/notifications/read   { id?: int }
     * Marks one notification read, or (no id) every one currently in the inbox.
     */
    public function markRead(Request $request): JsonResponse
    {
        $user = $this->user($request);
        if (!$user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $data = $request->validate([
            'id' => ['nullable', 'integer'],
        ]);

        $query = Notification::query()->sent()->forUser($user);
        if (($data['id'] ?? null) !== null) {
            $query->where('id', (int) $data['id']);
        }
        $ids = $query->pluck('id')->all();

        $now = now();
        foreach ($ids as $id) {
            NotificationRead::query()->firstOrCreate(
                ['notification_id' => $id, 'user_id' => $user->id],
                ['read_at' => $now],
            );
        }

        return response()->json(['ok' => true, 'marked' => count($ids)]);
    }

    /**
     * POST /api/devices/register   { token: string, platform?: string }
     * Stores/refreshes this device's FCM token (Phase 2 delivery). Idempotent.
     */
    public function registerDevice(Request $request): JsonResponse
    {
        $user = $this->user($request);
        if (!$user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $data = $request->validate([
            'token'    => ['required', 'string', 'max:512'],
            'platform' => ['nullable', 'string', 'in:android,ios,web'],
        ]);

        DeviceToken::query()->updateOrCreate(
            ['token' => $data['token']],
            [
                'user_id'      => $user->id,
                'platform'     => $data['platform'] ?? 'android',
                'last_seen_at' => now(),
            ],
        );

        return response()->json(['ok' => true]);
    }

    private function user(Request $request): ?User
    {
        $user = $request->attributes->get('auth_user');

        return $user instanceof User ? $user : null;
    }
}
