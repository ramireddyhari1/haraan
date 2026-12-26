<?php

declare(strict_types=1);

namespace App\Services;

use App\Models\LiveMatch;
use App\Models\User;
use App\Services\Rewards\RewardEngine;
use App\Support\ActionboardXp;
use Illuminate\Support\Carbon;
use Illuminate\Support\Facades\Log;

/**
 * Haraan ActionBoard verification state machine.
 *
 *   Completed → openVerification() → verification_status = 'pending'
 *                                     (72h deadline starts)
 *
 *   pending → both captains confirm   → settle('medium')
 *           → organizer verifies       → settle('high')
 *           → Haraan venue/booking      → settle('verified')
 *           → deadline passes           → expire() → settle('low') as 'expired'
 *
 * Trust is monotonic — confirmations can only ever *raise* it. Settling sets
 * the trust level and recomputes whether the match is Ranked. XP award lands
 * on top of this in Sprint 3 (see the hook in settle()).
 */
final class MatchVerificationService
{
    /**
     * Open the verification window. Called the moment a match is Completed.
     * Idempotent: re-completing a match does not reset an existing window.
     */
    public static function openVerification(LiveMatch $match): void
    {
        if ($match->is_private) {
            return; // private matches never enter the verification/XP pipeline
        }
        if ($match->verification_status === 'settled') {
            return; // already resolved
        }
        if ($match->verification_status === 'pending') {
            return; // window already open
        }

        $match->update([
            'verification_status'   => 'pending',
            'verification_deadline' => Carbon::now()->addHours(ActionboardXp::verificationWindowHours()),
        ]);
    }

    /**
     * Record a captain's confirmation of the result. When both captains have
     * confirmed, the match settles at Medium trust (unless already higher).
     *
     * @param  string  $side  'home' | 'away'
     */
    public static function confirmByCaptain(LiveMatch $match, string $side): LiveMatch
    {
        if (!in_array($side, ['home', 'away'], true)) {
            return $match;
        }

        $match->update([
            $side === 'home' ? 'home_captain_confirmed' : 'away_captain_confirmed' => true,
        ]);
        $match->refresh();

        if ($match->home_captain_confirmed && $match->away_captain_confirmed) {
            self::settle($match, 'medium');
        }

        return $match;
    }

    /**
     * Whether a captain's confirmation can still change this match: it is waiting in its
     * window, or it settled/expired at low trust (confirming raises it to medium).
     * Private and unfinished matches never take confirmations.
     */
    public static function canBeConfirmed(LiveMatch $match): bool
    {
        if ($match->is_private) {
            return false;
        }
        if ($match->verification_status === 'pending') {
            return true;
        }

        return in_array($match->verification_status, ['settled', 'expired'], true)
            && ActionboardXp::trustRank($match->trust_level ?? 'low') < ActionboardXp::trustRank('medium');
    }

    /**
     * The side this user may confirm right now, or null. A confirmation has to come from
     * that side: its captain or vice-captain when the creator marked them, otherwise a
     * registered player in that side's squad — and only once per side.
     */
    public static function confirmableSideFor(LiveMatch $match, User $user): ?string
    {
        if (! self::canBeConfirmed($match)) {
            return null;
        }
        $side = $match->sideOf($user);
        if (! in_array($side, ['home', 'away'], true)) {
            return null;
        }
        if ($side === 'home' ? $match->home_captain_confirmed : $match->away_captain_confirmed) {
            return null;
        }
        $leaders = $match->leadersOf($side);
        if ($leaders !== [] && ! in_array((string) $user->player_id, array_map(
            static fn (array $p): string => (string) ($p['id'] ?? ''), $leaders), true)) {
            return null;
        }

        return $side;
    }

    /**
     * A tournament organizer verifies the result → High trust.
     */
    public static function verifyByOrganizer(LiveMatch $match, User $organizer): LiveMatch
    {
        $match->update([
            'verified_by' => $organizer->id,
            'verified_at' => Carbon::now(),
        ]);

        return self::settle($match, 'high');
    }

    /**
     * Result confirmed by a Haraan venue / turf booking → Verified trust.
     */
    public static function verifyByVenue(LiveMatch $match, ?int $bookingId = null): LiveMatch
    {
        $match->update([
            'venue_booking_id' => $bookingId,
            'verified_at'      => Carbon::now(),
        ]);

        return self::settle($match, 'verified');
    }

    /**
     * Settle the match at (at least) the given trust level. Monotonic — never
     * downgrades an already-achieved trust. Recomputes Ranked eligibility.
     */
    public static function settle(LiveMatch $match, string $trustLevel): LiveMatch
    {
        $waited = $match->verification_status === 'pending';

        // Never downgrade trust already achieved.
        $newTrust = ActionboardXp::trustRank($trustLevel) >= ActionboardXp::trustRank($match->trust_level ?? 'low')
            ? $trustLevel
            : $match->trust_level;

        $match->update([
            'trust_level'         => $newTrust,
            'verification_status' => 'settled',
            'is_ranked'           => self::qualifiesForRanked($match, $newTrust),
        ]);
        $match->refresh();

        // Award XP for this settlement (idempotent — replaces prior rows), then tell whoever
        // it moved down their district's board.
        $passes = app(Social\RankPassNotifier::class);
        $places = $passes->snapshot($match);
        PlayerXpLedgerService::award($match);
        $passes->notify($match, $places);
        try {
            app(Social\MatchNotifier::class)->topScores($match);
        } catch (\Throwable $e) {
            Log::error('match alerts: top score failed', ['match_id' => $match->id, 'error' => $e->getMessage()]);
            report($e);
        }

        // Post-match rewards: locked money-value rewards unlock once the result is trusted
        // enough. Separate from competitive XP, and never allowed to break a settlement.
        try {
            app(RewardEngine::class)->onSettled($match);
        } catch (\Throwable $e) {
            Log::error('rewards: settlement hook failed', ['match_id' => $match->id, 'error' => $e->getMessage()]);
            report($e);
        }

        // The result alert said the XP was still to come; this is it.
        if ($waited) {
            try {
                app(Social\MatchNotifier::class)->xpArrived($match);
            } catch (\Throwable $e) {
                Log::error('match alerts: settlement hook failed', ['match_id' => $match->id, 'error' => $e->getMessage()]);
                report($e);
            }
        }

        return $match;
    }

    /**
     * Expire matches whose verification window has lapsed without confirmation.
     * Settles them at Low trust, flagged 'expired'. Returns the count expired.
     */
    public static function expireOverdue(): int
    {
        $overdue = LiveMatch::query()
            ->where('verification_status', 'pending')
            ->whereNotNull('verification_deadline')
            ->where('verification_deadline', '<', Carbon::now())
            ->get();

        foreach ($overdue as $match) {
            self::settle($match, 'low');
            $match->update(['verification_status' => 'expired']);
        }

        return $overdue->count();
    }

    /**
     * Re-check Ranked eligibility for an already-settled match under today's rules and
     * re-credit its XP (same month, idempotent). Used after the ranking rules change.
     * Returns true when the match's ranked flag changed.
     */
    public static function rerank(LiveMatch $match): bool
    {
        if ($match->is_private || ! in_array($match->verification_status, ['settled', 'expired'], true)) {
            return false;
        }

        $ranked = self::qualifiesForRanked($match, (string) ($match->trust_level ?? 'low'));
        if ($ranked === (bool) $match->is_ranked) {
            return false;
        }

        $match->update(['is_ranked' => $ranked]);
        PlayerXpLedgerService::award($match->refresh());

        return true;
    }

    /**
     * A match is Ranked only when trust >= medium AND both sides field enough
     * distinct registered players. Low-trust / guest-heavy games stay Casual.
     */
    private static function qualifiesForRanked(LiveMatch $match, string $trust): bool
    {
        // Private matches are never ranked, regardless of trust or squad size.
        if ($match->is_private) {
            return false;
        }
        if (!ActionboardXp::meetsRankedTrust($trust)) {
            return false;
        }

        if (! self::playedAtHumanPace($match)) {
            return false;
        }

        $min = ActionboardXp::rankedMinPlayersPerSide();

        return $match->distinctRegisteredPlayers('home') >= $min
            && $match->distinctRegisteredPlayers('away') >= $min;
    }

    /**
     * Was this cricket match really played, or tapped out to farm XP?
     *
     * Squad size and trust already cost a farmer something, but nothing stopped one
     * person creating match after match and scoring twenty overs in two minutes. The
     * clock gives that away: on Haraan a real over takes 40 to 115 seconds, and no
     * scorer beats the lower end of that by much. A match quicker than
     * `xp.min_seconds_per_over` (or shorter than `xp.min_balls_ranked`) therefore does
     * not reach the boards.
     *
     * It fails OPEN everywhere it cannot measure — another sport, no scorecard, no
     * timestamps — so an honest match is never shut out by missing data. Taking longer
     * is always fine: a match created the night before is simply slow, not suspicious.
     * The player is told nothing; the match keeps its XP and its scorecard, and only
     * `is_ranked` is withheld.
     */
    private static function playedAtHumanPace(LiveMatch $match): bool
    {
        $minPerOver = ActionboardXp::minSecondsPerOver();
        $minBalls = ActionboardXp::minBallsRanked();
        if ($minPerOver <= 0 && $minBalls <= 0) {
            return true;
        }

        $balls = self::ballsBowled($match);
        if ($balls <= 0) {
            return true;
        }
        if ($minBalls > 0 && $balls < $minBalls) {
            return false;
        }
        if ($minPerOver <= 0) {
            return true;
        }

        $from = $match->created_at;
        $to = $match->completed_at ?? $match->updated_at;
        if ($from === null || $to === null) {
            return true;
        }

        $seconds = $to->getTimestamp() - $from->getTimestamp();
        if ($seconds <= 0) {
            return false;
        }

        return ($seconds / ($balls / 6)) >= $minPerOver;
    }

    /**
     * Balls bowled in a cricket match, read from the scorecard the boards themselves
     * read — every bowler's overs, in cricket's base-6 text. `insights_balls` and the
     * match's own `overs` (one innings only) are the fallbacks, in that order.
     */
    private static function ballsBowled(LiveMatch $match): int
    {
        if (strtolower((string) ($match->sport ?: 'cricket')) !== 'cricket') {
            return 0;
        }

        $balls = 0;
        $overs = \Illuminate\Support\Facades\DB::table('player_match_stats')
            ->where('match_id', $match->id)
            ->where('sport', 'cricket')
            ->pluck('overs_bowled');
        foreach ($overs as $o) {
            $parts = explode('.', trim((string) $o));
            $balls += ((int) ($parts[0] ?? 0) * 6) + (int) ($parts[1] ?? 0);
        }
        if ($balls > 0) {
            return $balls;
        }

        if (($match->insights_balls ?? 0) > 0) {
            return (int) $match->insights_balls;
        }

        $parts = explode('.', trim((string) ($match->overs ?? '0.0')));

        return ((int) ($parts[0] ?? 0) * 6) + (int) ($parts[1] ?? 0);
    }
}
