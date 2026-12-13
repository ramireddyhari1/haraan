<?php

declare(strict_types=1);

namespace App\Services\Stats;

use App\Models\LiveMatch;
use App\Models\User;
use App\Support\PlatformRules;
use Illuminate\Support\Facades\DB;

/**
 * The fan vote on the MVP tab: viewers pick their own Player of the match.
 *
 * Opens when the match finishes and stays open for `fan_vote.open_hours`; the tally is
 * shown to everyone, next to the official Player of the match. Switched on and off, and
 * the window set, in /control → Platform rules → Fan vote.
 */
final class MatchFanVote
{
    public static function enabled(): bool
    {
        return PlatformRules::bool('fan_vote.enabled');
    }

    /** Null while the match is live (no vote yet) or when the vote is switched off. */
    public static function closesAt(LiveMatch $match): ?\Carbon\CarbonInterface
    {
        if (! self::enabled() || ! $match->isFinished()) {
            return null;
        }

        return $match->completed_at->copy()->addHours(max(1, PlatformRules::int('fan_vote.open_hours')));
    }

    public static function isOpen(LiveMatch $match): bool
    {
        $closes = self::closesAt($match);

        return $closes !== null && now()->lt($closes);
    }

    /**
     * The block the match payload carries, or null when there is no vote for this match.
     *
     * @return array{open: bool, closesAt: string, total: int, mine: string, canVote: bool, results: list<array{name: string, playerId: string, votes: int}>}|null
     */
    public static function summary(LiveMatch $match, ?User $viewer): ?array
    {
        $closes = self::closesAt($match);
        if ($closes === null) {
            return null;
        }

        $rows = DB::table('match_fan_votes')
            ->where('match_id', $match->id)
            ->selectRaw('player_name, MAX(player_id) as player_id, COUNT(*) as votes')
            ->groupBy('player_name')
            ->orderByDesc('votes')
            ->orderBy('player_name')
            ->get();

        $mine = '';
        if ($viewer !== null) {
            $mine = (string) (DB::table('match_fan_votes')
                ->where('match_id', $match->id)
                ->where('user_id', $viewer->id)
                ->value('player_name') ?? '');
        }

        return [
            'open'     => now()->lt($closes),
            'closesAt' => $closes->toIso8601String(),
            'total'    => (int) $rows->sum('votes'),
            'mine'     => $mine,
            // Guests see the tally but are asked to sign in to vote.
            'canVote'  => $viewer !== null && ! (bool) ($viewer->is_guest ?? false),
            'results'  => $rows->map(fn ($r): array => [
                'name'     => (string) $r->player_name,
                'playerId' => (string) ($r->player_id ?? ''),
                'votes'    => (int) $r->votes,
            ])->values()->all(),
        ];
    }

    /** Record (or change) this viewer's vote. */
    public static function cast(LiveMatch $match, User $viewer, string $name, string $playerId): void
    {
        DB::table('match_fan_votes')->updateOrInsert(
            ['match_id' => $match->id, 'user_id' => $viewer->id],
            ['player_name' => $name, 'player_id' => $playerId !== '' ? $playerId : null, 'updated_at' => now(), 'created_at' => now()],
        );
    }
}
