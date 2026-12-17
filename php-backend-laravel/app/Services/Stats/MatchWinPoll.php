<?php

declare(strict_types=1);

namespace App\Services\Stats;

use App\Models\LiveMatch;
use App\Models\User;
use App\Support\PlatformRules;
use Illuminate\Support\Facades\DB;

/**
 * "Who will win?" on the Live tab. Each signed-in viewer picks one side once, any time
 * before the match ends; the split is shown after you vote, and to everyone once the
 * match is over. Switched on and off in /control → Platform rules → Who will win.
 */
final class MatchWinPoll
{
    public const SIDES = ['home', 'away'];

    public static function enabled(): bool
    {
        return PlatformRules::bool('win_poll.enabled');
    }

    /** Votes are taken until the match is over: finished, given a result, or abandoned. */
    public static function isOpen(LiveMatch $match): bool
    {
        return self::enabled() && ! $match->scoringLocked();
    }

    /**
     * The block the match payload carries, or null when switched off.
     *
     * @return array{open: bool, canVote: bool, home: int, away: int, total: int, mine: ?string}|null
     */
    public static function summary(LiveMatch $match, ?User $viewer): ?array
    {
        if (! self::enabled()) {
            return null;
        }

        $counts = DB::table('match_win_votes')
            ->where('match_id', $match->id)
            ->selectRaw('side, COUNT(*) as votes')
            ->groupBy('side')
            ->pluck('votes', 'side')
            ->map(fn ($n): int => (int) $n);

        $mine = null;
        if ($viewer !== null) {
            $mine = DB::table('match_win_votes')
                ->where('match_id', $match->id)
                ->where('user_id', $viewer->id)
                ->value('side');
        }

        $home = (int) ($counts['home'] ?? 0);
        $away = (int) ($counts['away'] ?? 0);

        return [
            'open'    => self::isOpen($match),
            // Guests see the poll but are asked to sign in to vote.
            'canVote' => $viewer !== null && ! (bool) ($viewer->is_guest ?? false),
            'home'    => $home,
            'away'    => $away,
            'total'   => $home + $away,
            'mine'    => $mine !== null ? (string) $mine : null,
        ];
    }

    /** Record the viewer's pick. One vote per viewer per match; a second one is ignored. */
    public static function vote(LiveMatch $match, User $viewer, string $side): void
    {
        DB::table('match_win_votes')->insertOrIgnore([
            'match_id'   => $match->id,
            'user_id'    => $viewer->id,
            'side'       => $side,
            'created_at' => now(),
            'updated_at' => now(),
        ]);
    }
}
