<?php

declare(strict_types=1);

namespace App\Services\Stats;

use App\Models\LiveMatch;
use App\Models\User;
use App\Support\PlatformRules;
use Illuminate\Support\Facades\DB;

/**
 * Likes on the MVP tab's award cards. Any signed-in viewer can like every player once;
 * liking again takes it back. Finished matches only. Switched on and off in
 * /control → Platform rules → Award likes.
 */
final class MatchAwardLikes
{
    public static function enabled(): bool
    {
        return PlatformRules::bool('award_likes.enabled');
    }

    public static function isOpen(LiveMatch $match): bool
    {
        return self::enabled() && $match->isFinished();
    }

    /**
     * The block the match payload carries, or null while live / switched off.
     *
     * @return array{canLike: bool, counts: array<string, int>, mine: list<string>}|null
     */
    public static function summary(LiveMatch $match, ?User $viewer): ?array
    {
        if (! self::isOpen($match)) {
            return null;
        }

        $counts = DB::table('match_award_likes')
            ->where('match_id', $match->id)
            ->selectRaw('player_name, COUNT(*) as likes')
            ->groupBy('player_name')
            ->pluck('likes', 'player_name')
            ->map(fn ($n): int => (int) $n)
            ->all();

        $mine = [];
        if ($viewer !== null) {
            $mine = DB::table('match_award_likes')
                ->where('match_id', $match->id)
                ->where('user_id', $viewer->id)
                ->pluck('player_name')
                ->map(fn ($n): string => (string) $n)
                ->values()
                ->all();
        }

        return [
            // Guests see the counts but are asked to sign in to like.
            'canLike' => $viewer !== null && ! (bool) ($viewer->is_guest ?? false),
            // Keyed by the player's name as the MVP card shows it. An empty map encodes
            // as {} (not []) so clients can always read it as an object.
            'counts'  => (object) $counts,
            'mine'    => $mine,
        ];
    }

    /** Like, or take back a like. Returns whether the viewer now likes this player. */
    public static function toggle(LiveMatch $match, User $viewer, string $name, string $playerId): bool
    {
        $key = ['match_id' => $match->id, 'user_id' => $viewer->id, 'player_name' => $name];
        if (DB::table('match_award_likes')->where($key)->delete() > 0) {
            return false;
        }
        DB::table('match_award_likes')->insertOrIgnore($key + [
            'player_id'  => $playerId !== '' ? $playerId : null,
            'created_at' => now(),
            'updated_at' => now(),
        ]);

        return true;
    }
}
