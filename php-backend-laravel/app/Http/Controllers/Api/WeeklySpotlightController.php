<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\User;
use App\Services\HomeFeed;
use App\Services\WeeklySpotlight;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;

final class WeeklySpotlightController extends Controller
{
    /** "2026-12-07:HRN00228" — the week the post belongs to and the player it features. */
    private const KEY = '/^\d{4}-\d{2}-\d{2}:[A-Za-z0-9_-]{1,40}$/';

    /**
     * GET /api/actionboard/weekly-spotlight?lat=&lng= — the week's featured players for the
     * ActionBoard Home feed (optional auth: a signed-in player's district leads). `items` is
     * one post per player, best first, each with its likes, comments and shares; `data` is
     * the first, or null when the area had no finished match last week.
     */
    public function show(Request $request): JsonResponse
    {
        $me = $this->viewer($request);
        $lat = is_numeric($request->query('lat')) ? (float) $request->query('lat') : null;
        $lng = is_numeric($request->query('lng')) ? (float) $request->query('lng') : null;
        if ($lat !== null && (abs($lat) > 90 || abs((float) $lng) > 180)) {
            $lat = $lng = null;
        }

        $items = WeeklySpotlight::for($me, $lat, $lng);
        $keys = array_map(fn (array $c): string => $c['week_start'].':'.$c['player']['player_id'], $items);
        $likes = $this->countBy('spotlight_likes', $keys);
        $comments = DB::table('spotlight_comments')->whereIn('spotlight_key', $keys)->whereNull('hidden_at')
            ->selectRaw('spotlight_key, count(*) n')->groupBy('spotlight_key')->pluck('n', 'spotlight_key');
        $shares = $this->countBy('spotlight_shares', $keys);
        $mine = $me === null ? collect() : DB::table('spotlight_likes')->where('user_id', $me->id)
            ->whereIn('spotlight_key', $keys)->pluck('spotlight_key')->flip();

        foreach ($items as $i => $c) {
            $k = $keys[$i];
            $items[$i] += [
                'key' => $k,
                'like_count' => (int) ($likes[$k] ?? 0),
                'liked' => $mine->has($k),
                'comment_count' => (int) ($comments[$k] ?? 0),
                'share_count' => (int) ($shares[$k] ?? 0),
            ];
        }

        return response()->json(['data' => $items[0] ?? null, 'items' => $items]);
    }

    /** POST /api/actionboard/weekly-spotlight/{key}/like and /unlike (auth). */
    public function like(Request $request, string $key): JsonResponse
    {
        return $this->setLike($request, $key, true);
    }

    public function unlike(Request $request, string $key): JsonResponse
    {
        return $this->setLike($request, $key, false);
    }

    /** GET /api/actionboard/weekly-spotlight/{key}/comments — oldest first, optional auth. */
    public function comments(string $key): JsonResponse
    {
        if (! preg_match(self::KEY, $key)) {
            return response()->json(['error' => 'Not found'], 404);
        }
        $rows = DB::table('spotlight_comments as c')->join('users as u', 'u.id', '=', 'c.user_id')
            ->where('c.spotlight_key', $key)->whereNull('c.hidden_at')->orderBy('c.id')->limit(300)
            ->get(['c.id', 'c.body', 'c.created_at', 'u.player_id', 'u.username', 'u.name', 'u.avatar']);

        return response()->json(['results' => $rows->map(fn (object $r): array => $this->comment($r))->values()]);
    }

    /** POST /api/actionboard/weekly-spotlight/{key}/comments (auth) — the feed's own rules. */
    public function addComment(Request $request, string $key): JsonResponse
    {
        $user = $this->viewer($request);
        if ($user === null) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }
        if (! preg_match(self::KEY, $key)) {
            return response()->json(['error' => 'Not found'], 404);
        }
        if ($blocked = HomeFeed::commentingBlockedReason($user)) {
            return response()->json(['error' => $blocked], 403);
        }
        $body = trim((string) $request->validate(['body' => ['required', 'string', 'max:500']])['body']);
        if ($body === '') {
            return response()->json(['error' => 'Empty comment'], 422);
        }
        if (HomeFeed::blockedWordIn($body) !== null) {
            return response()->json(['error' => 'Your comment has words that aren’t allowed on Haraan.'], 422);
        }

        $id = DB::table('spotlight_comments')->insertGetId([
            'spotlight_key' => $key, 'user_id' => $user->id, 'body' => $body,
            'created_at' => now(), 'updated_at' => now(),
        ]);

        return response()->json($this->comment((object) [
            'id' => $id, 'body' => $body, 'created_at' => now(), 'player_id' => $user->player_id,
            'username' => $user->username, 'name' => $user->name, 'avatar' => $user->avatar,
        ]) + [
            'comment_count' => DB::table('spotlight_comments')->where('spotlight_key', $key)->whereNull('hidden_at')->count(),
        ], 201);
    }

    /** POST /api/actionboard/weekly-spotlight/{key}/share — counts a share (optional auth). */
    public function share(Request $request, string $key): JsonResponse
    {
        if (! preg_match(self::KEY, $key)) {
            return response()->json(['error' => 'Not found'], 404);
        }
        DB::table('spotlight_shares')->insert([
            'spotlight_key' => $key, 'user_id' => $this->viewer($request)?->id,
            'created_at' => now(), 'updated_at' => now(),
        ]);

        return response()->json(['share_count' => DB::table('spotlight_shares')->where('spotlight_key', $key)->count()]);
    }

    private function setLike(Request $request, string $key, bool $liked): JsonResponse
    {
        $user = $this->viewer($request);
        if ($user === null) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }
        if (! preg_match(self::KEY, $key)) {
            return response()->json(['error' => 'Not found'], 404);
        }
        if ($liked) {
            DB::table('spotlight_likes')->insertOrIgnore([
                'spotlight_key' => $key, 'user_id' => $user->id, 'created_at' => now(), 'updated_at' => now(),
            ]);
        } else {
            DB::table('spotlight_likes')->where('spotlight_key', $key)->where('user_id', $user->id)->delete();
        }

        return response()->json([
            'liked' => $liked,
            'like_count' => DB::table('spotlight_likes')->where('spotlight_key', $key)->count(),
        ]);
    }

    /** @param list<string> $keys */
    private function countBy(string $table, array $keys): \Illuminate\Support\Collection
    {
        return DB::table($table)->whereIn('spotlight_key', $keys)
            ->selectRaw('spotlight_key, count(*) n')->groupBy('spotlight_key')->pluck('n', 'spotlight_key');
    }

    private function comment(object $r): array
    {
        return [
            'id' => (int) $r->id,
            'body' => $r->body,
            'created_at' => \Illuminate\Support\Carbon::parse($r->created_at)->toIso8601String(),
            'author' => ['player_id' => $r->player_id, 'username' => $r->username, 'name' => $r->name, 'avatar' => $r->avatar],
        ];
    }

    private function viewer(Request $request): ?User
    {
        $me = $request->attributes->get('auth_user');

        return $me instanceof User ? $me : null;
    }
}
