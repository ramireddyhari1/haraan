<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api;

use App\Events\MatchUpdated;
use App\Http\Controllers\Controller;
use App\Http\Requests\Match\StoreMatchRequest;
use App\Models\LiveMatch;
use App\Models\MatchEvent;
use App\Models\MatchGround;
use App\Models\ReputationEvent;
use App\Models\User;
use App\Services\GroundInsightsService;
use App\Services\GroundResolver;
use App\Services\MatchCompletion;
use App\Services\Social\MatchNotifier;
use App\Services\MatchEventRecorder;
use App\Services\MatchVerificationService;
use App\Services\Membership\SportInsightsAccess;
use App\Services\PlayerInningsIQ;
use App\Services\ReputationService;
use App\Services\Scoring\EventGuard;
use App\Services\VenueVerificationService;
use App\Support\ActionboardXp;
use App\Support\BallInPlay;
use App\Support\CricketRules;
use App\Support\Operations;
use App\Support\SportRules;
use Illuminate\Contracts\Cache\LockTimeoutException;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Carbon;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Log;
use Illuminate\Support\Facades\Storage;

/**
 * ActionBoard matches — create + verification lifecycle.
 */
final class MatchesController extends Controller
{
    /**
     * Create a match from the Create Match wizard. Born as Scheduled at Low
     * trust; XP unlocks only once the result is verified.
     */
    public function store(StoreMatchRequest $request): JsonResponse
    {
        $authUser = $request->attributes->get('auth_user');
        if (! $authUser instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        // Emergency switch (/control → Operations).
        Operations::assertMatchCreationOpen();

        $v = $request->validated();
        $type = $v['matchType'];
        $isPrivate = $request->boolean('isPrivate');

        // Serial abusers (low trust) cannot create ranked-tier tournaments. Private
        // matches earn no XP/rank, so the trust gate doesn't apply to them.
        if (! $isPrivate && $type === 'tournament' && ! ReputationService::canCreateRankedTournament($authUser)) {
            return response()->json([
                'error' => 'Your trust score is too low to create tournament matches.',
            ], 403);
        }

        // Attach a Haraan turf booking (auto-verifies on completion). Must be a
        // CONFIRMED booking owned by the creator.
        $venueBookingId = null;
        if (! empty($v['venueBookingId'])) {
            $booking = VenueVerificationService::findValidBooking((int) $v['venueBookingId'], (int) $authUser->id);
            if ($booking === null) {
                return response()->json([
                    'error' => 'That venue booking is not valid or not yours.',
                ], 422);
            }
            $venueBookingId = (int) $booking->id;
        }

        $match = LiveMatch::query()->create([
            'title' => $v['teamA'].' vs '.$v['teamB'],
            // Stamp the sport so the feed/detail can branch and the match is never
            // mislabelled as cricket. Defaults to cricket when the client omits it.
            'sport' => $v['sport'] ?? 'cricket',
            // What ends the match, in that sport's own terms — overs, halves × length,
            // or games × points. Lives alongside the live score under `sport_state`
            // (the scorer's own writes array_merge over this, so it survives).
            // rules_version stamps the scoring-rules generation this match is played under,
            // so later rule fixes never re-read a finished result (see SportRules::version).
            // Cricket keeps its own pipeline and has no rules generation to stamp.
            'sport_state' => array_filter([
                'format' => $v['format'] ?? null,
                // Tennis, tape, leather… The match camera turns its measured flight into
                // release speed with this ball's air drag; it was validated and then dropped.
                'ball' => $v['ball'] ?? null,
                'rules_version' => strtolower((string) ($v['sport'] ?? 'cricket')) === 'cricket'
                    ? null : SportRules::CURRENT_VERSION,
                // Substitutes, per side. Not in home_squad/away_squad on purpose: those are
                // the players on the field, and everything that counts players reads them.
                'bench' => (! empty($v['benchA']) || ! empty($v['benchB'])) ? [
                    'home' => self::normalizeSquad($v['benchA'] ?? []),
                    'away' => self::normalizeSquad($v['benchB'] ?? []),
                ] : null,
            ], static fn ($x) => $x !== null) ?: null,
            // Short code for compact displays (hero monogram, live list); full name kept for headers.
            'home' => self::shortName($v['teamA']),
            'away' => self::shortName($v['teamB']),
            'home_full' => $v['teamA'],
            'away_full' => $v['teamB'],
            'home_emblem' => $v['teamAEmblem'] ?? null,
            'away_emblem' => $v['teamBEmblem'] ?? null,
            // Reads in the sport's own terms. This was unconditionally
            // "{overs} Over Match", so a football match announced itself as a 20-over game.
            'competition' => self::competitionLabel($v),
            'venue' => $v['venue'] ?? 'Custom Match',
            'status' => 'Scheduled',
            // Future kick-off, when the creator scheduled one; NULL = play now. Status
            // stays 'Scheduled' either way until the toss takes it Live.
            // The phone sends its own offset (+05:30); columns hold UTC, like every other time.
            'scheduled_at' => isset($v['scheduledAt']) ? Carbon::parse($v['scheduledAt'])->utc() : null,
            // A human label for compact rows. A scheduled match shows its date; a
            // play-now match keeps the plain "Scheduled" marker until it goes Live.
            'time' => isset($v['scheduledAt'])
                ? Carbon::parse($v['scheduledAt'])->format('D, d M · g:i A')
                : 'Scheduled',
            'home_score' => 0,
            'away_score' => 0,
            'overs' => '0.0',
            'crr' => '0.00',
            'batters' => [],
            'bowler' => [],
            'timeline' => [],
            'over_summary' => [],
            'home_squad' => self::normalizeSquad($v['squadA'] ?? []),
            'away_squad' => self::normalizeSquad($v['squadB'] ?? []),
            'user_id' => $authUser->id,

            // ActionBoard ranking
            'match_type' => $type,
            'base_xp' => ActionboardXp::baseXpForType($type),
            'trust_level' => 'low',
            'verification_status' => 'none',
            'is_ranked' => false,
            'venue_booking_id' => $venueBookingId,

            // Private mode: a closed scoreboard reachable only by share code. No XP,
            // never ranked, hidden from feeds. Immutable once created.
            'is_private' => $isPrivate,
            'join_code' => $isPrivate ? self::generateJoinCode() : null,

            // "Looking for players": open to join-requests from nearby players. Private
            // matches are never open (they're closed by definition).
            'open_to_join' => ! $isPrivate && $request->boolean('openToJoin'),
            'slots_needed' => (! $isPrivate && $request->boolean('openToJoin'))
                ? (int) ($v['slotsNeeded'] ?? 0)
                : 0,

            // Geo-scoped visibility: born LOCAL, stamped with the creator's district
            // (and state, for the future STATE tier). Reach beyond the district is
            // granted by an admin — never chosen at creation.
            'visibility' => LiveMatch::VIS_LOCAL,
            // District comes from the GPS fix taken at creation when we have one —
            // that's where the match actually is. The creator's profile district is
            // only a fallback (it's where they signed up, not necessarily where they
            // are playing today).
            'district' => $v['district'] ?? $authUser->district,
            'state' => $authUser->state,
            'locality' => $v['locality'] ?? null,

            // The GPS fix itself — mandatory for public matches. Powers distance
            // sorting in the near-me feed; a place name alone can't be measured.
            'latitude' => $v['latitude'] ?? null,
            'longitude' => $v['longitude'] ?? null,
        ]);

        return response()->json([
            'message' => 'Match created',
            'data' => $match,
        ], 201);
    }

    /**
     * The signed-in creator's matches that haven't started yet — status still
     * 'Scheduled' (the toss hasn't taken them Live). Covers BOTH cases the app's
     * Scheduled tab needs:
     *   • future kick-offs the creator picked a time for (scheduled_at set), and
     *   • "play now" matches created but whose toss was skipped (scheduled_at null) —
     *     the resume-later case, which previously had no way back to the toss.
     *
     * Returns a rich payload (squads, emblems, private/join code, format) so the app
     * can rebuild the toss/scorer setup and start the match without another round trip.
     * GET /api/matches/scheduled
     */
    public function scheduled(Request $request): JsonResponse
    {
        $authUser = $request->attributes->get('auth_user');
        if (! $authUser instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        // lower(status): the column is mixed-case across historical rows, so match
        // case-insensitively rather than on the literal 'Scheduled'.
        $matches = LiveMatch::query()
            ->where('user_id', $authUser->id)
            ->whereRaw('lower(status) = ?', ['scheduled'])
            // Soonest kick-off first; the not-yet-started "play now" matches
            // (scheduled_at NULL) fall to the end, after the timed ones.
            ->orderByRaw('scheduled_at IS NULL')
            ->orderBy('scheduled_at')
            ->orderByDesc('created_at')
            ->limit(50)
            ->get();

        $data = $matches->map(fn (LiveMatch $m): array => self::draftOf($m))->all();

        return response()->json(['data' => $data]);
    }

    /**
     * A match as the create wizard needs it: sides, emblems, squads (with captains),
     * bench, format, tier and place. The Scheduled tab resumes from it, and "Play again"
     * starts a new match from it.
     *
     * @return array<string, mixed>
     */
    private static function draftOf(LiveMatch $m): array
    {
        $squad = static function ($raw): array {
            $out = [];
            foreach ((is_array($raw) ? $raw : []) as $p) {
                if (is_array($p)) {
                    // Captain and vice-captain ride along, so a rematch keeps its leaders.
                    $out[] = array_filter([
                        'id' => $p['id'] ?? null,
                        'name' => (string) ($p['name'] ?? ''),
                        'isCaptain' => ! empty($p['isCaptain']) ?: null,
                        'isViceCaptain' => ! empty($p['isViceCaptain']) ?: null,
                    ], static fn ($v, $k) => $v !== null || $k === 'id', ARRAY_FILTER_USE_BOTH);
                } elseif (is_string($p) && $p !== '') {
                    $out[] = ['id' => null, 'name' => $p];
                }
            }

            return $out;
        };
        $format = is_array($m->sport_state) ? ($m->sport_state['format'] ?? null) : null;

        return [
            'id' => (string) $m->id,
            'sport' => strtolower((string) ($m->sport ?: 'cricket')),
            'teamA' => (string) ($m->home_full ?: $m->home),
            'teamB' => (string) ($m->away_full ?: $m->away),
            'teamAEmblem' => (string) ($m->home_emblem ?? ''),
            'teamBEmblem' => (string) ($m->away_emblem ?? ''),
            'squadA' => $squad($m->home_squad),
            'squadB' => $squad($m->away_squad),
            'benchA' => $squad(is_array($m->sport_state) ? ($m->sport_state['bench']['home'] ?? []) : []),
            'benchB' => $squad(is_array($m->sport_state) ? ($m->sport_state['bench']['away'] ?? []) : []),
            'isPrivate' => (bool) $m->is_private,
            'joinCode' => (string) ($m->join_code ?? ''),
            'venue' => (string) ($m->venue ?? ''),
            'locality' => (string) ($m->locality ?? ''),
            // ISO-8601 kick-off, or null for a "play now" match awaiting its toss.
            'scheduledAt' => $m->scheduled_at?->toIso8601String(),
            'format' => is_array($format) ? $format : null,
            // casual | league | tournament: the tier the match was created as.
            'matchType' => strtolower((string) ($m->match_type ?: 'casual')),
        ];
    }

    /**
     * GET /api/matches/{id}/rematch: the same sides, squads and format as a played match,
     * to create it again ("Play again" on the result screen). Nothing is created here.
     * A private match is offered only to its creator; a public one is already public.
     */
    public function rematch(Request $request, string $id): JsonResponse
    {
        $authUser = $request->attributes->get('auth_user');
        if (! $authUser instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }
        $m = LiveMatch::query()->find((int) $id);
        if (! $m || ($m->is_private && (int) $m->user_id !== (int) $authUser->id)) {
            return response()->json(['error' => 'Match not found'], 404);
        }

        return response()->json(['data' => self::draftOf($m)]);
    }

    /**
     * Generate a short, human-shareable, collision-checked join code for a private
     * match, e.g. "HRN-7K2Q". Avoids ambiguous characters (0/O, 1/I).
     */
    private static function generateJoinCode(): string
    {
        $alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
        do {
            $suffix = '';
            for ($i = 0; $i < 4; $i++) {
                $suffix .= $alphabet[random_int(0, strlen($alphabet) - 1)];
            }
            $code = 'HRN-'.$suffix;
        } while (LiveMatch::where('join_code', $code)->exists());

        return $code;
    }

    /**
     * Upload a custom team logo for one side of a match. Stored on the public
     * disk and served from /storage/team-logos/...; a stored logo takes
     * precedence over the emblem when the match is rendered.
     * POST /api/matches/{id}/team-logo  (multipart: side, logo)
     */
    public function uploadTeamLogo(Request $request, string $id): JsonResponse
    {
        $authUser = $request->attributes->get('auth_user');
        if (! $authUser instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $match = LiveMatch::query()->find($id);
        if ($match === null) {
            return response()->json(['error' => 'Match not found'], 404);
        }
        if ((int) $match->user_id !== (int) $authUser->id) {
            return response()->json(['error' => 'Only the match creator can set team logos.'], 403);
        }

        $validated = $request->validate([
            'side' => ['required', 'string', 'in:home,away'],
            'logo' => ['required', 'image', 'mimes:jpg,jpeg,png,webp', 'max:2048'], // 2 MB
        ]);

        $side = $validated['side'];
        $column = $side === 'home' ? 'home_logo' : 'away_logo';

        // Replace any previous upload for this side.
        $previous = $match->{$column};
        if (is_string($previous) && str_starts_with($previous, '/storage/')) {
            Storage::disk('public')
                ->delete(substr($previous, strlen('/storage/')));
        }

        $path = $request->file('logo')->store('team-logos', 'public');
        $url = '/storage/'.$path;

        $match->update([$column => $url]);

        return response()->json([
            'message' => 'Team logo updated',
            'side' => $side,
            'url' => $url,
        ]);
    }

    /**
     * Mark a match Completed: freeze stats and open the 72h verification window.
     */
    public function complete(Request $request, string $id): JsonResponse
    {
        // Only the creator (the scorer) ends a match. Anyone else finishing it would stop the
        // live board, trigger verification and move careers for a game they aren't running.
        $gate = $this->gateScorer($request, $id);
        if ($gate instanceof JsonResponse) {
            return $gate;
        }
        $match = $gate;

        // Cricket ended EARLY (rain, light, people leaving): the scorer says how it ended.
        // Without this a cut-short game could only sit Live until the stale closer marked it
        // Abandoned — and an abandoned match credits nobody, so every ball of it was lost.
        // Like a real scorebook, a no-result game still counts everyone's runs and wickets.
        $status = null;
        $outcome = $request->input('outcome');
        if ($outcome !== null && ! $match->isFinished()) {
            if (strtolower((string) ($match->sport ?: 'cricket')) !== 'cricket') {
                return response()->json(['error' => 'outcome is only for cricket'], 422);
            }
            $home = trim((string) ($match->home_full ?: $match->home)) ?: 'Home';
            $away = trim((string) ($match->away_full ?: $match->away)) ?: 'Away';
            $status = match ((string) $outcome) {
                'home' => $home.' won · ended early',
                'away' => $away.' won · ended early',
                'tie' => 'Match tied',
                'no_result' => 'No result',
                default => false,
            };
            if ($status === false) {
                return response()->json(['error' => 'outcome must be home, away, tie or no_result'], 422);
            }
        }

        // Per-player stats, careers, rankings, the ground's record and verification all
        // follow — after the response, so this tap returns at once. A result line cricket
        // already wrote ("KDW won by 3 wickets") is kept rather than replaced by "Completed".
        app(MatchCompletion::class)->finish($match, $status);

        return response()->json(['message' => 'Match completed', 'data' => $match->fresh()]);
    }

    /**
     * A captain confirms the result. Both captains confirming → Medium trust.
     */
    public function confirm(Request $request, string $id): JsonResponse
    {
        $authUser = $request->attributes->get('auth_user');
        if (! $authUser instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $match = LiveMatch::query()->find($id);
        if ($match === null) {
            return response()->json(['error' => 'Match not found'], 404);
        }
        // Pending matches wait for both captains. A match that already settled at LOW trust
        // (no captain marked → settled on finish, or the window lapsed) can still be raised:
        // trust only ever goes up, so a late confirmation is safe.
        if (! MatchVerificationService::canBeConfirmed($match)) {
            return response()->json(['error' => 'This result is already confirmed.'], 409);
        }

        $side = (string) $request->input('side');
        if (! in_array($side, ['home', 'away'], true)) {
            return response()->json(['error' => 'side must be home or away'], 422);
        }

        // A result confirmation is what turns a match into ranked XP, so it has to come from
        // that side (its captain/vice-captain when marked, else a registered squad player).
        // Nobody confirms for the opposition, and each side signs once.
        if ($match->sideOf($authUser) !== $side) {
            return response()->json(['error' => 'Only a player on that side can confirm its result.'], 403);
        }
        if ($side === 'home' ? $match->home_captain_confirmed : $match->away_captain_confirmed) {
            return response()->json(['message' => 'Already confirmed', 'data' => $match]);
        }
        if (MatchVerificationService::confirmableSideFor($match, $authUser) !== $side) {
            return response()->json(['error' => "Only this side's captain or vice-captain can confirm its result."], 403);
        }

        $match = MatchVerificationService::confirmByCaptain($match, $side);

        return response()->json(['message' => 'Confirmation recorded', 'data' => $match->fresh()]);
    }

    /**
     * Higher-trust verification: organizer (High) or Haraan venue (Verified).
     */
    public function verify(Request $request, string $id): JsonResponse
    {
        $authUser = $request->attributes->get('auth_user');
        if (! $authUser instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $match = LiveMatch::query()->find($id);
        if ($match === null) {
            return response()->json(['error' => 'Match not found'], 404);
        }

        $method = (string) $request->input('method', 'organizer');

        if ($method === 'organizer') {
            if (! ReputationService::canVerifyResults($authUser)) {
                return response()->json([
                    'error' => 'You are not an authorized organizer, or your trust score is too low to verify results.',
                ], 403);
            }
            $match = MatchVerificationService::verifyByOrganizer($match, $authUser);
        } elseif ($method === 'venue') {
            // Verify against a real booking: prefer the explicit one, else the
            // booking attached to the match. Caller must own it (or be organizer).
            $bookingId = $request->integer('bookingId') ?: (int) $match->venue_booking_id;
            $booking = VenueVerificationService::findValidBooking($bookingId);
            if ($booking === null) {
                return response()->json(['error' => 'No valid Haraan booking for this match'], 422);
            }
            if ((int) $booking->user_id !== (int) $authUser->id && ! ReputationService::canOrganize($authUser)) {
                return response()->json(['error' => 'You cannot verify this venue booking'], 403);
            }
            $match = MatchVerificationService::verifyByVenue($match, (int) $booking->id);
        } else {
            return response()->json(['error' => 'method must be organizer or venue'], 422);
        }

        return response()->json(['message' => 'Match verified', 'data' => $match->fresh()]);
    }

    /**
     * File a dispute against a match, penalizing the target player's trust.
     * Body: targetPlayerId, type (default match_dispute), reason.
     */
    public function dispute(Request $request, string $id): JsonResponse
    {
        $authUser = $request->attributes->get('auth_user');
        if (! $authUser instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $match = LiveMatch::query()->find($id);
        if ($match === null) {
            return response()->json(['error' => 'Match not found'], 404);
        }

        $targetPlayerId = (string) $request->input('targetPlayerId');
        if ($targetPlayerId === '') {
            return response()->json(['error' => 'targetPlayerId is required'], 422);
        }

        $type = (string) $request->input('type', 'match_dispute');
        if (! ActionboardXp::isValidPenalty($type)) {
            return response()->json(['error' => 'Invalid penalty type'], 422);
        }

        // A dispute costs the target trust score, so it can only come from someone who was
        // in the match, only about someone else who was, and only once per pair per match.
        $isParticipant = (int) $match->user_id === (int) $authUser->id || $match->sideOf($authUser) !== null;
        if (! $isParticipant && ! $authUser->isSuperAdmin()) {
            return response()->json(['error' => 'Only players in this match can raise a dispute.'], 403);
        }
        if ((string) $authUser->player_id === $targetPlayerId) {
            return response()->json(['error' => 'You cannot dispute yourself.'], 422);
        }
        $target = User::query()->where('player_id', $targetPlayerId)->first();
        if ($target === null || $match->sideOf($target) === null) {
            return response()->json(['error' => 'That player is not in this match.'], 422);
        }
        $already = ReputationEvent::query()
            ->where('match_id', $match->id)
            ->where('player_id', $targetPlayerId)
            ->where('reported_by', $authUser->id)
            ->exists();
        if ($already) {
            return response()->json(['error' => 'You have already disputed this player for this match.'], 409);
        }

        $event = ReputationService::penalize(
            playerId: $targetPlayerId,
            type: $type,
            reason: $request->input('reason'),
            matchId: (int) $match->id,
            reportedBy: (int) $authUser->id,
        );

        if ($event === null) {
            return response()->json(['error' => 'Could not record dispute'], 422);
        }

        $target = User::where('player_id', $targetPlayerId)->first();

        return response()->json([
            'message' => 'Dispute recorded',
            'player_id' => $targetPlayerId,
            'penalty' => $event->amount,
            'new_trust_score' => $target?->trust_score,
        ]);
    }

    /**
     * Normalize wizard squad input (plain names or {id,name}) into the stored
     * {id, name} shape. Names that match a registered player_id are resolved.
     */
    /**
     * The competition line shown on the card and in headers, phrased in the sport's own
     * terms: "20 Over Match", "2 x 25 min", "Doubles - best of 3 to 21". Falls back to
     * the sport name when a client sends no format (older app builds).
     *
     * @param  array<string, mixed>  $v  Validated create payload.
     */
    private static function competitionLabel(array $v): string
    {
        $format = is_array($v['format'] ?? null) ? $v['format'] : [];

        switch ($format['kind'] ?? ($v['sport'] ?? 'cricket')) {
            case 'football':
                $halves = (int) ($format['halves'] ?? 2);
                $length = (int) ($format['halfLengthMin'] ?? 45);

                return $halves.' x '.$length.' min';

            case 'badminton':
                $bestOf = (int) ($format['bestOf'] ?? 3);
                $points = (int) ($format['pointsTo'] ?? 21);
                $side = ($format['doubles'] ?? false) ? 'Doubles' : 'Singles';
                $games = $bestOf === 1 ? 'one game' : 'best of '.$bestOf;

                return $side.' - '.$games.' to '.$points;

            default:
                $overs = (int) ($format['overs'] ?? $v['overs'] ?? 0);

                return $overs > 0 ? $overs.' Over Match' : 'Custom Match';
        }
    }

    /**
     * Derive a short, neat team code from a full name. Multi-word names become initials
     * ("Royal Challengers" → "RC"); single words take their first 3 letters
     * ("keerthipalle" → "KEE"). Used for compact displays so long names don't crowd the UI.
     */
    private static function shortName(string $name): string
    {
        $name = trim($name);
        if ($name === '') {
            return '';
        }
        $words = preg_split('/\s+/', $name) ?: [];
        if (count($words) >= 2) {
            $initials = '';
            foreach ($words as $w) {
                $c = preg_replace('/[^a-zA-Z0-9]/', '', $w);
                if ($c !== '') {
                    $initials .= strtoupper($c[0]);
                }
                if (strlen($initials) >= 3) {
                    break;
                }
            }
            if ($initials !== '') {
                return $initials;
            }
        }
        $clean = preg_replace('/[^a-zA-Z0-9]/', '', $name);

        return strtoupper(substr($clean, 0, 3));
    }

    private static function normalizeSquad(array $squad): array
    {
        // Collect candidate names/ids
        $rawNames = [];
        foreach ($squad as $p) {
            if (is_array($p)) {
                $rawNames[] = (string) ($p['name'] ?? $p['id'] ?? '');
            } else {
                $rawNames[] = (string) $p;
            }
        }
        $rawNames = array_values(array_filter(array_map('trim', $rawNames)));

        if ($rawNames === []) {
            return [];
        }

        // Resolve any that match a registered player_id (so Ranked rules apply).
        $registered = User::query()
            ->whereIn('player_id', $rawNames)
            ->get()
            ->keyBy('player_id');

        $resolved = [];
        foreach ($squad as $p) {
            $name = is_array($p) ? (string) ($p['name'] ?? '') : (string) $p;
            $name = trim($name);
            if ($name === '') {
                continue;
            }
            $explicitId = is_array($p) ? ($p['id'] ?? null) : null;

            if ($explicitId) {
                $entry = ['id' => $explicitId, 'name' => $name];
            } elseif ($registered->has($name)) {
                $entry = ['id' => $name, 'name' => $registered[$name]->name];
            } else {
                $entry = ['id' => null, 'name' => $name];
            }

            // Captain / vice-captain, as the create wizard marks them. Only stored when set,
            // so squads without leaders keep their old two-key shape.
            if (is_array($p)) {
                if (filter_var($p['isCaptain'] ?? false, FILTER_VALIDATE_BOOLEAN)) {
                    $entry['isCaptain'] = true;
                }
                if (filter_var($p['isViceCaptain'] ?? false, FILTER_VALIDATE_BOOLEAN)) {
                    $entry['isViceCaptain'] = true;
                }
            }
            $resolved[] = $entry;
        }

        return self::oneCaptainOneVice($resolved);
    }

    /**
     * A side has at most one captain and one vice-captain, and they are different people.
     * The first flag wins; later duplicates are dropped rather than rejecting the squad.
     *
     * @param  array<int, array<string, mixed>>  $squad
     * @return array<int, array<string, mixed>>
     */
    private static function oneCaptainOneVice(array $squad): array
    {
        $captain = false;
        $vice = false;
        foreach ($squad as $i => $entry) {
            if (! empty($entry['isCaptain'])) {
                if ($captain) {
                    unset($squad[$i]['isCaptain']);
                } else {
                    $captain = true;
                    unset($squad[$i]['isViceCaptain']);

                    continue;
                }
            }
            if (! empty($squad[$i]['isViceCaptain'])) {
                if ($vice) {
                    unset($squad[$i]['isViceCaptain']);
                } else {
                    $vice = true;
                }
            }
        }

        return array_values($squad);
    }

    /**
     * The ground this match is played at, and what has happened there before.
     *
     * Public: a ground's history is not private to the people playing on it, and the
     * Insights tab is readable by anyone watching the match.
     *
     * The shape carries its own honesty. `confidence` says how much the numbers are
     * worth, `hasTrends` says whether the client may draw conclusions at all, and every
     * rate ships with the sample it came from — "4 of 7", never a bare "57%".
     */
    /**
     * Cricket IQ — one player's innings in this match, explained.
     *
     * Public for the same reason the ground is: the Insights tab is readable by anyone
     * watching the match, and how many balls somebody faced is not a secret.
     *
     * `?player=` picks whose innings; without it the top scorer is used, which is who a
     * reader opening the block almost always means.
     */
    public function iq(Request $request, string $id): JsonResponse
    {
        $match = LiveMatch::query()->find($id);
        if ($match === null || ! $this->canRead($request, $match)) {
            return response()->json(['error' => 'Match not found'], 404);
        }

        // Cricket IQ is advanced insights for the match's sport. Authorised before the
        // service is touched, so its after-response model call never runs for a viewer who
        // isn't entitled. Throws EntitlementDenied (403).
        $viewer = $request->attributes->get('auth_user');
        app(SportInsightsAccess::class)
            ->authorizeMatch($viewer instanceof User ? $viewer : null, $match);

        $service = app(PlayerInningsIQ::class);
        $facts = $service->forMatch($match, $request->query('player') ?: null);
        if ($facts === null) {
            return response()->json(['available' => false]);
        }

        // The written line is generated AFTER this response goes out, so the first reader
        // of an innings gets the figures immediately and the prose on their next look.
        $service->refreshAfterResponse($match, $facts);

        return response()->json(['available' => true] + $facts);
    }

    public function ground(Request $request, string $id): JsonResponse
    {
        $match = LiveMatch::query()->find($id);
        if ($match === null || ! $this->canRead($request, $match)) {
            return response()->json(['error' => 'Match not found'], 404);
        }

        $ground = $match->ground_id !== null
            ? MatchGround::find($match->ground_id)
            : app(GroundResolver::class)->resolve($match);

        if ($ground === null) {
            return response()->json(['data' => null]);
        }

        // A ground whose stats have never been computed gets them now — the first view
        // of a card should not be empty because nothing has completed since deploy.
        if ($ground->stats_at === null) {
            $ground = app(GroundInsightsService::class)->refresh($ground);
        }

        $stats = [];
        if ($ground->matches_played > 0) {
            $stats[] = ['label' => 'Matches played', 'value' => (string) $ground->matches_played];
        }
        if ($ground->hasTrends()) {
            if ($ground->first_innings_avg > 0) {
                $stats[] = ['label' => '1st innings avg', 'value' => (string) $ground->first_innings_avg];
            }
            if ($ground->highest_total > 0) {
                $stats[] = ['label' => 'Highest total', 'value' => (string) $ground->highest_total];
            }
            if ($ground->best_individual > 0) {
                $stats[] = [
                    'label' => 'Best innings',
                    'value' => (string) $ground->best_individual,
                    'note' => $ground->best_individual_by,
                ];
            }
            if ($ground->boundary_percent > 0) {
                $stats[] = ['label' => 'Runs in boundaries', 'value' => $ground->boundary_percent.'%'];
            }
            if ($ground->run_rate !== null) {
                $stats[] = ['label' => 'Run rate', 'value' => (string) $ground->run_rate];
            }
            if ($ground->decided_matches > 0) {
                $stats[] = [
                    'label' => 'Batting first won',
                    // The sample IS the figure. "4 of 7" cannot be misread as a rate
                    // measured over a season, which is exactly how "57%" would read.
                    'value' => $ground->batting_first_wins.' of '.$ground->decided_matches,
                ];
            }
        }

        // The two-part bar. The reference card this layout comes from splits wickets by
        // PACE and SPIN; we do not know a bowler's type on any historical delivery, so
        // that bar would be invented. This is the same shape carrying a split we
        // actually measure — how the runs at this ground were made.
        $split = null;
        if ($ground->hasTrends() && $ground->boundary_percent > 0) {
            $split = [
                'title' => 'How runs are made here',
                'leftLabel' => 'Boundaries',
                'leftPercent' => $ground->boundary_percent,
                'rightLabel' => 'Running',
                'rightPercent' => max(0, 100 - $ground->boundary_percent),
            ];
        }

        // Sentences, computed rather than written. Every number in them appears in the
        // figures above; a model gets to phrase these later, not to produce them.
        $bullets = [];
        if ($ground->hasTrends()) {
            if ($ground->boundary_percent > 0) {
                $bullets[] = $ground->boundary_percent.'% of the runs here come in boundaries.';
            }
            if ($ground->decided_matches > 0) {
                $bullets[] = 'Teams batting first have won '.$ground->batting_first_wins
                    .' of the last '.$ground->decided_matches.' matches.';
            }
            if ($ground->first_innings_avg > 0) {
                $bullets[] = 'A first innings here averages '.$ground->first_innings_avg.'.';
            }
        }

        return response()->json(['data' => [
            'id' => (string) $ground->id,
            'name' => $ground->name,
            'split' => $split,
            'bullets' => $bullets,
            'address' => $ground->formatted_address,
            'locality' => $ground->locality,
            'district' => $ground->district,
            'latitude' => $ground->latitude,
            'longitude' => $ground->longitude,
            // A real satellite tile of the actual ground. Null without a key, and the
            // card then shows its own drawn header rather than a broken image.
            'mapUrl' => $this->groundMapUrl($ground),
            'matchesPlayed' => $ground->matches_played,
            // The two figures the app needs as NUMBERS rather than as display strings.
            // The card compares this innings against them, and a comparison cannot be
            // built by parsing digits back out of a label like "1st innings avg".
            // Zero means "not enough matches here to say", never "an average of nought".
            'firstInningsAvg' => $ground->hasTrends() ? (int) $ground->first_innings_avg : 0,
            'highestTotal' => $ground->hasTrends() ? (int) $ground->highest_total : 0,
            'confidence' => $ground->confidence(),
            'hasTrends' => $ground->hasTrends(),
            'note' => $ground->hasTrends()
                ? null
                : 'Ground data is building. Trends appear once five matches here have been scored ball by ball.',
            'stats' => $stats,
        ]]);
    }

    /** Google Static Maps, satellite, centred on the ground. Null with no key. */
    private function groundMapUrl(MatchGround $ground): ?string
    {
        $key = trim((string) config('services.google_maps.server_key'));
        if ($key === '' || $ground->latitude === null || $ground->longitude === null) {
            return null;
        }

        return 'https://maps.googleapis.com/maps/api/staticmap?'.http_build_query([
            'center' => $ground->latitude.','.$ground->longitude,
            // 17 frames a cricket ground without losing the surroundings that make it
            // recognisable to someone who has played there.
            'zoom' => 17,
            'size' => '640x360',
            'scale' => 2,
            'maptype' => 'satellite',
            'key' => $key,
        ]);
    }

    public function scoreAction(Request $request, string $id): JsonResponse
    {
        $authUser = $request->attributes->get('auth_user');
        if (! $authUser instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $match = LiveMatch::query()->find($id);
        if ($match === null) {
            return response()->json(['error' => 'Match not found'], 404);
        }

        if ((int) $match->user_id !== (int) $authUser->id) {
            return response()->json(['error' => 'Unauthorized: Only the creator can score this match.'], 403);
        }

        // One action at a time per match. Each action reads the match row, applies itself
        // and saves the whole row back, so two landing together (a second phone on the same
        // account, a resend racing a slow first send) would both log a row while the board
        // kept only one of them — the scorer and the viewers then disagree on the score.
        try {
            return Cache::lock('score-action:'.$match->id, 20)
                ->block(10, fn () => $this->scoreActionLocked($request, (string) $match->id, $authUser));
        } catch (LockTimeoutException) {
            // A 5xx: the phone's queue keeps the action and sends it again.
            return response()->json(['error' => 'Still saving the previous ball — trying again.'], 503);
        }
    }

    private function scoreActionLocked(Request $request, string $id, User $authUser): JsonResponse
    {
        // Read inside the lock: the row as the previous action left it.
        $match = LiveMatch::query()->find($id);
        if ($match === null) {
            return response()->json(['error' => 'Match not found'], 404);
        }

        // Offline scoring: the phone queues every action under its own id and resends until
        // one send is acknowledged. A resend of something already logged is answered as a
        // success and changes nothing — checked first, so the resent winning ball of a match
        // that has since finished is not refused as "locked" and retried forever.
        $clientId = self::clientIdFrom($request);
        if ($clientId !== null && (string) $request->input('type') !== 'undo'
            && DB::table('match_actions')->where('match_id', $match->id)->where('client_id', $clientId)->exists()) {
            return self::alreadyRecorded($match);
        }

        $status = strtolower((string) $match->status);
        // Only undo may touch a finished match (taking back the winning ball reopens it).
        if ($match->scoringLocked() && (string) $request->input('type') !== 'undo') {
            return response()->json(['error' => 'This match has finished. Its score is locked.'], 422);
        }
        $wasFinished = $match->isFinished();

        $type = (string) $request->input('type');
        if ($type === '') {
            return response()->json(['error' => 'Action type is required'], 422);
        }

        if ($type !== 'start' && $type !== 'undo' && $status !== 'live') {
            return response()->json(['error' => 'Match is not live.'], 422);
        }

        // BALL on the scorer's keypad: the bowler is running in. Not a delivery — nothing
        // is logged or scored — so it returns before the action log is touched. Viewers
        // refetch on the nudge and play the delivery animation until the result lands.
        // A moment on the ball in play — in the air, catch dropped, misfield… — for viewers.
        // Like BALL it is a live caption, not a ball: nothing is logged.
        if ($type === 'moment') {
            $moment = (string) $request->input('moment');
            if (! in_array($moment, BallInPlay::MOMENTS, true)) {
                return response()->json(['error' => 'Unknown moment.'], 422);
            }
            if (! BallInPlay::mark($match->id, $moment)) {
                return response()->json(['error' => 'No ball is in play.'], 422);
            }
            MatchUpdated::dispatch($match->id);

            return response()->json(['message' => 'ok', 'moment' => $moment]);
        }
        if ($type === 'delivery' || $type === 'delivery_cancel') {
            $type === 'delivery'
                ? BallInPlay::start($match->id)
                // Called dead: a paired camera throws this ball's footage away.
                : BallInPlay::clear($match->id, cancelled: true);
            MatchUpdated::dispatch($match->id);

            return response()->json([
                'message' => 'ok',
                'ballInPlay' => $type === 'delivery',
                'ballSeq' => BallInPlay::lastSeq($match->id),
            ]);
        }
        // Every real action ends the ball in play: the result is in (or it was undone).
        BallInPlay::clear($match->id);

        $overs = $match->overs ?? '0.0';
        $parts = explode('.', $overs);
        $overNum = (int) ($parts[0] ?? 0);
        $ballNum = (int) ($parts[1] ?? 0);

        $inningsCount = DB::table('match_actions')
            ->where('match_id', $match->id)
            ->where('action_type', 'start')
            ->count();
        $currentInnings = $inningsCount > 0 ? $inningsCount : 1;

        if ($type === 'start') {
            $currentInnings = (int) $request->input('innings', $inningsCount + 1);
        }

        $deliveryTypes = ['runs', 'wide', 'noball', 'bye', 'legbye', 'wicket'];
        $payload = $request->all();

        // The same innings started again before a ball was bowled (openers re-picked, a
        // resend from an older app). Innings are counted by 'start' rows, so a second row
        // made the first innings look like a chase: match 76 was "won by 10 wickets" after
        // one run. It replaces the start it repeats; the chase always swaps the batting side.
        if ($type === 'start' && $inningsCount > 0) {
            $lastStart = DB::table('match_actions')->where('match_id', $match->id)
                ->where('action_type', 'start')->orderByDesc('id')->first();
            $lastPayload = json_decode((string) $lastStart->payload, true) ?: [];
            $sameSide = (int) ($lastPayload['batting_team'] ?? 1) === (int) ($payload['batting_team'] ?? 1);
            $bowledSince = DB::table('match_actions')->where('match_id', $match->id)
                ->where('id', '>', $lastStart->id)->whereIn('action_type', $deliveryTypes)->exists();
            if ($sameSide && ! $bowledSince) {
                // The toss line rides on the first start only; keep it.
                $payload += array_intersect_key($lastPayload, ['decision' => true, 'innings' => true]);
                DB::table('match_actions')->where('id', $lastStart->id)->update([
                    'payload' => json_encode($payload),
                    'client_id' => $clientId ?? $lastStart->client_id,
                    'updated_at' => now(),
                ]);
                $this->rebuildMatchState($match);
                self::stampScoreLine($match);
                $match->save();
                MatchUpdated::dispatch($match->id);

                return response()->json(['message' => 'Score updated successfully', 'data' => $match->fresh()]);
            }
        }

        // A guest side (no squad) has no one to name when a wicket falls, so the phone sends
        // an empty incoming batter. Every replay then dropped that batter: their runs were on
        // the total but on nobody's line, and the live header called them "Guest Player".
        // They get the next number after the openers ("Batter 1", "Batter 2") instead —
        // unless this wicket ends the innings and no one walks in.
        if ($type === 'wicket' && trim((string) ($payload['new_batsman_id'] ?? '')) === '' && ! CricketRules::lastMan($payload)) {
            $summary = is_array($match->over_summary) ? $match->over_summary : [];
            $batting = $summary === [] ? 'home' : ((array) end($summary))['batting'] ?? 'home';
            $squad = $batting === 'away' ? ($match->away_squad ?? []) : ($match->home_squad ?? []);
            $falls = self::countInningsWickets($match, $currentInnings) + (CricketRules::countsAsWicket($payload) ? 1 : 0);
            if (empty($squad) && $falls < self::allOutWicketsFor($squad)) {
                $wicketRows = DB::table('match_actions')->where('match_id', $match->id)
                    ->where('innings', $currentInnings)->where('action_type', 'wicket')->count();
                $payload['new_batsman_id'] = 'Batter '.($wicketRows + 3);
            }
        }

        // Enforce the match over-limit: once the innings has bowled its full quota of
        // legal balls, no further deliveries are accepted (this is what stopped a
        // "20 over" innings running on to 22.1). `overs` resets to 0.0 each innings.
        if (in_array($type, $deliveryTypes, true)) {
            $maxOvers = self::maxOversFor($match);
            if ($maxOvers > 0 && self::oversToBalls((string) ($match->overs ?? '0.0')) >= $maxOvers * 6) {
                return response()->json([
                    'error' => "Innings complete — {$maxOvers} overs bowled.",
                ], 422);
            }
        }

        if ($type === 'undo') {
            // An offline-queued undo names the action it takes back (`undo_of`, that action's
            // client id). Sent twice, the second finds nothing and removes nothing — a plain
            // "delete the last row" would take a second ball with it.
            $undoOf = self::clientIdFrom($request, 'undo_of');
            $lastAction = $undoOf !== null
                ? DB::table('match_actions')->where('match_id', $match->id)->where('client_id', $undoOf)->first()
                : DB::table('match_actions')->where('match_id', $match->id)->orderByDesc('id')->first();
            if ($undoOf !== null && $lastAction === null) {
                return self::alreadyRecorded($match);
            }

            if ($lastAction) {
                DB::table('match_actions')->where('id', $lastAction->id)->delete();
            }

            $this->rebuildMatchState($match);

            // Undoing the winning ball un-finishes the match; re-derive the result from the
            // log that is left, and let careers follow either way.
            $innings = (int) DB::table('match_actions')->where('match_id', $match->id)
                ->where('action_type', 'start')->count();
            self::maybeCompleteMatch($match, max(1, $innings));
            self::stampScoreLine($match);
            $completion = app(MatchCompletion::class);
            if (LiveMatch::statusMeansFinished($match->status)) {
                $match->save();
                $completion->refreshAfterCorrection($match);
            } elseif ($wasFinished) {
                $completion->reopen($match);
            } else {
                $match->save();
            }
        } else {
            try {
                DB::table('match_actions')->insert([
                    'match_id' => $match->id,
                    'innings' => $currentInnings,
                    'over_number' => $overNum,
                    'ball_number' => $ballNum,
                    'action_type' => $type,
                    'client_id' => $clientId,
                    'payload' => json_encode($payload),
                    'version' => 1,
                    'created_by' => $authUser->id,
                    'created_at' => now(),
                    'updated_at' => now(),
                ]);
            } catch (\Illuminate\Database\UniqueConstraintViolationException) {
                // Two sends of the same action raced past the check above: one row won.
                return self::alreadyRecorded($match);
            }

            self::applyAction($match, $type, $payload);
            // End the match the moment the chase is won / the 2nd innings is over.
            self::maybeCompleteMatch($match, $currentInnings);
            self::stampScoreLine($match);
            if (! $wasFinished && LiveMatch::statusMeansFinished($match->status)) {
                // The same completion path the Finish button takes: stats, careers,
                // rankings, the ground's record and verification all follow.
                app(MatchCompletion::class)->finish($match, (string) $match->status);
            } else {
                $match->save();
            }
            // The players hear about it: under way, or a fifty just made.
            if ($type === 'start' && $inningsCount === 0) {
                MatchNotifier::matchStarted($match);
            } elseif (in_array($type, $deliveryTypes, true)) {
                MatchNotifier::ballScored($match);
            }
        }

        // Push "this match changed" so watchers refetch instantly (cricket per-ball).
        MatchUpdated::dispatch($match->id);

        return response()->json([
            'message' => 'Score updated successfully',
            'data' => $match->fresh(),
        ]);
    }

    /**
     * Close out a chase: in the 2nd innings, finish the match as soon as the chasing
     * side passes the target, or when its overs/wickets run out. Sets a human result
     * string on `status` so the app stops "LIVE" and shows the outcome.
     */
    private static function maybeCompleteMatch(LiveMatch $match, int $inningsCount): void
    {
        if ($inningsCount < 2) {
            return; // 1st innings ends via the over-limit guard, not a chase result.
        }
        if (strtolower((string) $match->status) === 'completed') {
            return;
        }

        $overSummary = is_array($match->over_summary) ? $match->over_summary : [];
        $battingTeam = 1;
        if (! empty($overSummary)) {
            $last = end($overSummary);
            $battingTeam = (($last['batting'] ?? 'home') === 'away') ? 2 : 1;
        }
        $chasing = $battingTeam === 2 ? (int) $match->away_score : (int) $match->home_score;
        $defending = $battingTeam === 2 ? (int) $match->home_score : (int) $match->away_score;
        $chasingName = (string) ($battingTeam === 2 ? ($match->away_full ?: $match->away) : ($match->home_full ?: $match->home));
        $defendingName = (string) ($battingTeam === 2 ? ($match->home_full ?: $match->home) : ($match->away_full ?: $match->away));

        $maxOvers = self::maxOversFor($match);
        $ballsBowled = self::oversToBalls((string) ($match->overs ?? '0.0'));
        $wickets = self::countInningsWickets($match, $inningsCount);
        // All out depends on the chasing side's squad size (a 7-a-side team is all out at
        // 6, not 10) — otherwise a small-squad chase that's bowled out under the target
        // would never register as complete and the match would stay "LIVE" forever.
        $chasingSquad = $battingTeam === 2 ? ($match->away_squad ?? []) : ($match->home_squad ?? []);
        $allOut = self::allOutWicketsFor($chasingSquad);
        // The last batter chose to bat on alone: the side is out only when they are too.
        if (self::lastManStands($match, $inningsCount)) {
            $allOut += 1;
        }

        if ($chasing > $defending) {
            $wktsLeft = max(0, $allOut - $wickets);
            $match->status = "$chasingName won by $wktsLeft ".($wktsLeft === 1 ? 'wicket' : 'wickets');

            return;
        }

        $inningsDone = ($maxOvers > 0 && $ballsBowled >= $maxOvers * 6) || $wickets >= $allOut;
        if ($inningsDone) {
            $match->status = match (true) {
                $chasing === $defending => 'Match tied',
                default => "$defendingName won by ".($defending - $chasing).' runs',
            };
        }
    }

    /**
     * How many wickets make a side "all out" — one fewer than the batters available, so a
     * 7-a-side team is all out at 6. Clamped to 1..10; falls back to 10 when no squad was
     * entered (guests-only matches).
     */
    private static function allOutWicketsFor($squad): int
    {
        $n = is_array($squad) ? count($squad) : 0;

        return $n >= 2 ? max(1, min(10, $n - 1)) : 10;
    }

    /**
     * The batting side's line, "68/2", into `score_text` — what every feed and card reads
     * for a cricket score. Live scoring never wrote it (only the admin panel and seed
     * commands did), so a match scored from the app showed runs alone ("68") on the
     * ActionBoard, the website and the partner screens. Wickets come from the action log,
     * the same count the result line uses, so an undo can't leave a stale figure.
     */
    private static function stampScoreLine(LiveMatch $match): void
    {
        if (strtolower((string) ($match->sport ?: 'cricket')) !== 'cricket') {
            return;
        }
        $innings = (int) DB::table('match_actions')->where('match_id', $match->id)->where('action_type', 'start')->count();
        if ($innings === 0) {
            $match->score_text = null;

            return;
        }
        $summary = is_array($match->over_summary) ? $match->over_summary : [];
        $last = $summary === [] ? [] : (array) end($summary);
        $battingTeam = (($last['batting'] ?? 'home') === 'away') ? 2 : 1;
        $runs = $battingTeam === 2 ? (int) $match->away_score : (int) $match->home_score;
        $match->score_text = $runs . '/' . self::countInningsWickets($match, $innings);
    }

    /** Count wickets that fell in a given innings from the action log. */
    /** Did this innings' last batter carry on alone ("last man stands")? */
    public static function lastManStands(LiveMatch $match, int $innings): bool
    {
        return DB::table('match_actions')
            ->where('match_id', $match->id)
            ->where('innings', $innings)
            ->where('action_type', 'wicket')
            ->pluck('payload')
            ->contains(fn ($p) => CricketRules::lastMan(json_decode((string) $p, true) ?: []));
    }

    private static function countInningsWickets(LiveMatch $match, int $innings): int
    {
        // Retired hurt is recorded as a wicket action but is not a wicket.
        return DB::table('match_actions')
            ->where('match_id', $match->id)
            ->where('innings', $innings)
            ->where('action_type', 'wicket')
            ->pluck('payload')
            ->filter(fn ($p) => CricketRules::countsAsWicket(json_decode((string) $p, true) ?: []))
            ->count();
    }

    /** A phone-made action id: plain characters, 8-64 long; null when absent or malformed. */
    private static function clientIdFrom(Request $request, string $key = 'client_id'): ?string
    {
        $v = trim((string) $request->input($key, ''));

        return preg_match('/^[A-Za-z0-9-]{8,64}$/', $v) === 1 ? $v : null;
    }

    /** The answer to a resend: success, nothing changed, so the phone drops it from its queue. */
    private static function alreadyRecorded(LiveMatch $match): JsonResponse
    {
        return response()->json([
            'message' => 'Already recorded',
            'duplicate' => true,
            'data' => $match->fresh(),
        ]);
    }

    /**
     * Replay the whole ball log onto the board and settle the result the log gives — the
     * tail of an undo, shared with /control's score editor (MatchScoreEditor). Returns true
     * when the log alone finishes the match. Saving and the completion follow-through are
     * the caller's: an undo reopens a finished match, an admin correction may keep it.
     */
    public static function replayLog(LiveMatch $match): bool
    {
        self::rebuildMatchState($match);
        $innings = (int) DB::table('match_actions')->where('match_id', $match->id)
            ->where('action_type', 'start')->count();
        self::maybeCompleteMatch($match, max(1, $innings));
        self::stampScoreLine($match);

        return LiveMatch::statusMeansFinished($match->status);
    }

    /** Over quota per innings, parsed from the format label; 0 = no limit. */
    public static function oversLimit(LiveMatch $match): int
    {
        return self::maxOversFor($match);
    }

    private static function rebuildMatchState(LiveMatch $match): void
    {
        $match->status = 'Scheduled';
        $match->home_score = 0;
        $match->away_score = 0;
        $match->overs = '0.0';
        $match->crr = '0.00';
        $match->batters = [];
        $match->bowler = [];
        $match->over_summary = [];
        $match->timeline = [];
        $match->save();

        $actions = DB::table('match_actions')
            ->where('match_id', $match->id)
            ->orderBy('id', 'asc')
            ->get();

        foreach ($actions as $act) {
            $payload = json_decode($act->payload, true) ?: [];
            self::applyAction($match, $act->action_type, $payload);
        }

        $match->save();
    }

    public static function applyAction(LiveMatch $match, string $type, array $payload): void
    {
        if ($type === 'start') {
            $battingTeam = (int) ($payload['batting_team'] ?? 1);
            $strikerId = $payload['striker_id'] ?? null;
            $nonStrikerId = $payload['non_striker_id'] ?? null;
            $bowlerId = $payload['bowler_id'] ?? null;

            $strikerName = self::findPlayerName($match, $strikerId);
            $nonStrikerName = self::findPlayerName($match, $nonStrikerId);
            $bowlerName = self::findPlayerName($match, $bowlerId);

            $match->status = 'Live';
            // Persist the toss outcome (e.g. "Team A • Bat") so the hero/info show it.
            if (! empty($payload['decision'])) {
                $match->decision = (string) $payload['decision'];
            }
            $match->batters = [
                ['id' => $strikerId, 'name' => $strikerName, 'runs' => 0, 'balls' => 0],
                ['id' => $nonStrikerId, 'name' => $nonStrikerName, 'runs' => 0, 'balls' => 0],
            ];
            $match->bowler = [
                'id' => $bowlerId,
                'name' => $bowlerName,
                'runs' => 0,
                'wickets' => 0,
                'overs' => '0.0',
                'maidens' => 0,
                'figures' => '0-0',
            ];
            $match->over_summary = [
                [
                    'over' => 1,
                    'runs' => 0,
                    'balls' => [],
                    'batting' => $battingTeam === 2 ? 'away' : 'home',
                ],
            ];
            $match->overs = '0.0';
            $match->crr = '0.00';

            return;
        }

        if ($type === 'change_bowler') {
            $bowlerId = $payload['bowler_id'] ?? null;
            $bowlerName = self::findPlayerName($match, $bowlerId);

            // The incoming bowler comes on with THEIR spell, not the outgoing bowler's: the
            // outgoing spell is banked under 'spells', and a bowler back for another over
            // carries on from their banked figures (a first over starts at 0-0).
            $prev = (array) ($match->bowler ?? []);
            $spells = (array) ($prev['spells'] ?? []);
            $prevKey = (string) (($prev['id'] ?? '') ?: ($prev['name'] ?? ''));
            if ($prevKey !== '') {
                $spells[$prevKey] = array_intersect_key($prev, array_flip(['runs', 'wickets', 'overs', 'maidens', 'figures']));
            }
            $back = (array) ($spells[(string) ($bowlerId ?: $bowlerName)] ?? []);
            $match->bowler = [
                'id' => $bowlerId,
                'name' => $bowlerName,
                'runs' => (int) ($back['runs'] ?? 0),
                'wickets' => (int) ($back['wickets'] ?? 0),
                'overs' => (string) ($back['overs'] ?? '0.0'),
                'maidens' => (int) ($back['maidens'] ?? 0),
                'figures' => (string) ($back['figures'] ?? '0-0'),
                'spells' => $spells,
            ];

            $overSummary = $match->over_summary ?? [];
            if (! empty($overSummary)) {
                $lastOver = end($overSummary);
                $legalBalls = self::countLegalBalls($lastOver);
                if ($legalBalls >= 6) {
                    $newOverNum = count($overSummary) + 1;
                    $batting = $lastOver['batting'] ?? 'home';
                    $overSummary[] = [
                        'over' => $newOverNum,
                        'runs' => 0,
                        'balls' => [],
                        'batting' => $batting,
                    ];
                    $match->over_summary = $overSummary;
                }
            }

            return;
        }

        // The scorer swapped ends by hand (a missed single, a wrong rotation). Figures go
        // with the batter; nothing else about the innings changes.
        if ($type === 'swap_strike') {
            $batters = $match->batters ?? [];
            if (count($batters) >= 2) {
                [$batters[0], $batters[1]] = [$batters[1], $batters[0]];
                $match->batters = $batters;
            }

            return;
        }

        if ($type === 'change_batsman') {
            $role = $payload['role'] ?? 'striker';
            $batsmanId = $payload['id'] ?? null;
            $batsmanName = self::findPlayerName($match, $batsmanId);

            $batters = $match->batters ?? [];
            if ($role === 'striker') {
                $batters[0] = ['id' => $batsmanId, 'name' => $batsmanName, 'runs' => 0, 'balls' => 0];
            } else {
                $batters[1] = ['id' => $batsmanId, 'name' => $batsmanName, 'runs' => 0, 'balls' => 0];
            }
            $match->batters = $batters;

            return;
        }

        $isLegal = true;
        $runsOffBat = 0;
        $extras = 0;
        $wicket = false;
        $ballLabel = '';

        if ($type === 'runs') {
            $runsOffBat = (int) ($payload['value'] ?? 0);
            $ballLabel = (string) $runsOffBat;
        } elseif ($type === 'wide') {
            // The match rules in force when it was bowled ride on the ball itself: `penalty`
            // (runs a wide is worth, 0-5) and `legal` (counts towards the over). See CricketRules.
            $isLegal = CricketRules::isLegal('wide', $payload);
            $extras = (int) ($payload['value'] ?? 1);
            // Runs taken off a wide ride on the label ("WD+1"), as the over log already
            // writes them — a bare "WD" hid the run everywhere the over is drawn.
            $ran = CricketRules::runsRun('wide', 0, $extras, $payload);
            $ballLabel = $ran > 0 ? 'WD+'.$ran : 'WD';
        } elseif ($type === 'noball') {
            $isLegal = CricketRules::isLegal('noball', $payload);
            $runsOffBat = (int) ($payload['runs_off_bat'] ?? 0);
            $extras = CricketRules::penalty('noball', $payload);
            $ballLabel = $runsOffBat > 0 ? 'NB+'.$runsOffBat : 'NB';
        } elseif ($type === 'bye') {
            $extras = (int) ($payload['value'] ?? 1);
            $ballLabel = $extras > 1 ? $extras.'B' : 'BYE';
        } elseif ($type === 'legbye') {
            $extras = (int) ($payload['value'] ?? 1);
            $ballLabel = $extras > 1 ? $extras.'LB' : 'LB';
        } elseif ($type === 'wicket') {
            $wicket = true;
            // A run-out can come after completed runs; they count off the bat.
            $runsOffBat = CricketRules::wicketRuns($payload);
            $ballLabel = 'W';
        }

        $overSummary = $match->over_summary ?? [];
        $battingTeam = 1;
        if (! empty($overSummary)) {
            $lastOver = end($overSummary);
            $battingTeam = ($lastOver['batting'] ?? 'home') === 'away' ? 2 : 1;
            // The last over already has its six legal balls and no bowler change opened the
            // next one (the bowler picker never sent, an older app's undo took back the
            // change instead of the ball). The ball belongs to a new over, never a seventh
            // ball in this one — the viewers' over log already counts it that way.
            if (self::countLegalBalls($lastOver) >= 6) {
                $overSummary[] = [
                    'over' => count($overSummary) + 1,
                    'runs' => 0,
                    'balls' => [],
                    'batting' => $lastOver['batting'] ?? 'home',
                ];
            }
        }

        $totalRuns = $runsOffBat + $extras;

        if ($battingTeam === 2) {
            $match->away_score += $totalRuns;
        } else {
            $match->home_score += $totalRuns;
        }

        $batters = $match->batters ?? [];
        if (! empty($batters)) {
            $striker = $batters[0] ?? null;
            if ($striker) {
                if ($type !== 'wide') {
                    // `?? 0`: a crease row written by an older build (or seeded) can lack
                    // the counters, and a missing key here crashed the ball AFTER it was
                    // logged — the delivery saved, the scoreboard row never did.
                    $striker['runs'] = (int) ($striker['runs'] ?? 0) + $runsOffBat;
                    $striker['balls'] = (int) ($striker['balls'] ?? 0) + 1;
                }
                $batters[0] = $striker;
            }
        }

        $bowler = $match->bowler ?? [];
        if (! empty($bowler)) {
            // Same guard as the striker above: never trust the spell row to be complete.
            $bowler['runs'] = (int) ($bowler['runs'] ?? 0);
            $bowler['wickets'] = (int) ($bowler['wickets'] ?? 0);
            if ($type !== 'bye' && $type !== 'legbye') {
                $bowler['runs'] += $totalRuns;
            }
            if ($isLegal) {
                $bowler['overs'] = self::addBallToOvers((string) ($bowler['overs'] ?? '0.0'));
            }
            if ($wicket && CricketRules::bowlerCredited($payload)) {
                $bowler['wickets'] += 1;
            }
            $bowler['figures'] = $bowler['wickets'].'-'.$bowler['runs'];
            $match->bowler = $bowler;
        }

        if (! empty($overSummary)) {
            $lastIdx = count($overSummary) - 1;
            $balls = $overSummary[$lastIdx]['balls'] ?? [];
            // The over keeps its own count of legal balls: a wide played as a legal ball
            // still reads "WD", so the labels alone can no longer say when the over is done.
            $overSummary[$lastIdx]['legal'] = self::countLegalBalls($overSummary[$lastIdx]) + ($isLegal ? 1 : 0);
            $balls[] = $ballLabel;
            $overSummary[$lastIdx]['balls'] = $balls;
            $overSummary[$lastIdx]['runs'] += $totalRuns;
            $match->over_summary = $overSummary;
        }

        if ($isLegal) {
            $match->overs = self::addBallToOvers($match->overs);
        }

        $runsToSwap = CricketRules::runsRun($type, $runsOffBat, $extras, $payload);
        if ($runsToSwap % 2 !== 0 && ! empty($batters) && count($batters) >= 2) {
            $temp = $batters[0];
            $batters[0] = $batters[1];
            $batters[1] = $temp;
        }

        if ($wicket) {
            $newBatsmanId = $payload['new_batsman_id'] ?? null;
            $newBatsmanName = self::findPlayerName($match, $newBatsmanId);
            // A run-out at the bowler's end removes the non-striker; the new batter takes
            // that end and the striker stays on strike.
            $slot = CricketRules::nonStrikerOut($payload) && count($batters) >= 2 ? 1 : 0;
            if (CricketRules::lastMan($payload) && count($batters) >= 2) {
                // Last man stands: no one comes in. The survivor keeps their figures and is
                // the whole crease, so every swap below (needs two) leaves them on strike.
                $batters = [$batters[1 - $slot]];
            } else {
                $batters[$slot] = ['id' => $newBatsmanId, 'name' => $newBatsmanName, 'runs' => 0, 'balls' => 0];
            }
        }

        if ($isLegal && ! empty($overSummary)) {
            $lastOver = end($overSummary);
            $legalBalls = self::countLegalBalls($lastOver);
            if ($legalBalls >= 6 && count($batters) >= 2) {
                $temp = $batters[0];
                $batters[0] = $batters[1];
                $batters[1] = $temp;
            }
        }

        $match->batters = $batters;

        $oversFloat = self::oversToBalls($match->overs) / 6.0;
        if ($oversFloat > 0) {
            $currentScore = $battingTeam === 2 ? $match->away_score : $match->home_score;
            $match->crr = sprintf('%.2f', $currentScore / $oversFloat);
        } else {
            $match->crr = '0.00';
        }
    }

    private static function findPlayerName(LiveMatch $match, $id): string
    {
        if (empty($id) || strtolower((string) $id) === 'null') {
            return 'Guest Player';
        }
        $homeSquad = $match->home_squad ?? [];
        foreach ($homeSquad as $p) {
            if (isset($p['id']) && $p['id'] == $id) {
                return $p['name'] ?? '';
            }
        }
        $awaySquad = $match->away_squad ?? [];
        foreach ($awaySquad as $p) {
            if (isset($p['id']) && $p['id'] == $id) {
                return $p['name'] ?? '';
            }
        }

        return (string) $id;
    }

    /**
     * Legal balls bowled in an over of over_summary. The over's own `legal` count when it has
     * one (a match rule can make a wide or no-ball legal); else counted from the labels, as
     * an over written before that count existed.
     */
    private static function countLegalBalls(array $over): int
    {
        if (array_key_exists('legal', $over)) {
            return (int) $over['legal'];
        }
        $balls = (array) ($over['balls'] ?? []);
        $count = 0;
        foreach ($balls as $b) {
            $bUpper = strtoupper((string) $b);
            // "WD+1" / "NB+4" are still wides and no-balls: not a legal ball.
            if (! str_starts_with($bUpper, 'WD') && ! str_starts_with($bUpper, 'NB')) {
                $count++;
            }
        }

        return $count;
    }

    private static function addBallToOvers(string $overs): string
    {
        $parts = explode('.', $overs);
        $ov = (int) ($parts[0] ?? 0);
        $ball = (int) ($parts[1] ?? 0);
        if ($ball >= 5) {
            return ($ov + 1).'.0';
        } else {
            return $ov.'.'.($ball + 1);
        }
    }

    private static function oversToBalls(string $overs): int
    {
        $parts = explode('.', $overs);
        $ov = (int) ($parts[0] ?? 0);
        $ball = (int) ($parts[1] ?? 0);

        return ($ov * 6) + $ball;
    }

    /**
     * Per-innings over quota for a match, parsed from the "{n} Over Match" competition
     * label set at creation. Returns 0 when no limit can be determined (unlimited).
     */
    private static function maxOversFor(LiveMatch $match): int
    {
        if (preg_match('/(\d+)/', (string) ($match->competition ?? ''), $m)) {
            return (int) $m[1];
        }

        return 0;
    }

    /**
     * Record a football / badminton event (goal, card, sub, point).
     *
     * The client never sends a score — it says what happened, and
     * {@see MatchEventRecorder} re-derives the scoreline from the events. That is
     * what stops a dropped request or a double-tap leaving a scoreboard that
     * disagrees with its own timeline.
     *
     * Cricket keeps its own per-ball pipeline (scoreAction) and is refused here, so
     * there is never a second, competing way to move a cricket score.
     */
    /**
     * Adjust a match-stat tally (shots, corners, fouls…) by one. `op=inc` records a
     * stat event; `op=dec` deletes that side's most recent event of the same kind (a
     * mis-tap correction). Stat events never touch the score — only goals do — so this
     * is safe to call freely during a live match. Returns the fresh football payload,
     * so the scorer stays in sync with the server's own tallies.
     * POST /api/matches/{id}/stat
     */
    public function adjustStat(Request $request, string $id, MatchEventRecorder $recorder): JsonResponse
    {
        $gate = $this->gateScorer($request, $id);
        if ($gate instanceof JsonResponse) {
            return $gate;
        }
        /** @var LiveMatch $match */
        $match = $gate;

        if (strtolower((string) $match->sport) === 'cricket') {
            return response()->json(['error' => 'Cricket matches are scored through /score-action.'], 422);
        }

        $data = $request->validate([
            // The countable stat kinds only — never a scoring kind, so this endpoint
            // can't be used to move the score.
            'kind' => ['required', 'string', 'in:shot,shot_on,shot_off,shot_blocked,corner,foul,offside,save,free_kick'],
            'side' => ['required', 'in:home,away'],
            'op' => ['required', 'in:inc,dec'],
        ]);

        if ($data['op'] === 'inc') {
            $recorder->record($match, ['kind' => $data['kind'], 'side' => $data['side']], $request->attributes->get('auth_user'));
        } else {
            $last = MatchEvent::query()
                ->where('live_match_id', $match->id)
                ->where('kind', $data['kind'])
                ->where('side', $data['side'])
                ->orderByDesc('sequence')
                ->first();
            if ($last !== null) {
                $recorder->undo($match, $last);
            }
        }

        return response()->json($this->eventState($match->fresh(), $recorder), 200);
    }

    public function recordEvent(Request $request, string $id, MatchEventRecorder $recorder): JsonResponse
    {
        $gate = $this->gateScorer($request, $id);
        if ($gate instanceof JsonResponse) {
            return $gate;
        }

        /** @var LiveMatch $match */
        $match = $gate;

        if (strtolower((string) $match->sport) === 'cricket') {
            return response()->json([
                'error' => 'Cricket matches are scored through /score-action.',
            ], 422);
        }

        $data = $request->validate([
            'client_event_id' => ['nullable', 'string', 'max:64'],
            'kind' => ['required', 'string', 'max:20'],
            'side' => ['nullable', 'in:home,away'],
            'minute' => ['nullable', 'integer', 'min:0', 'max:200'],
            'player_name' => ['nullable', 'string', 'max:120'],
            'player_id' => ['nullable', 'integer', 'exists:users,id'],
            'related_name' => ['nullable', 'string', 'max:120'],
            'detail' => ['nullable', 'string', 'max:30'],
            'note' => ['nullable', 'string', 'max:200'],
        ]);

        // A retry of a tap that already landed is answered from the log, not refused as a
        // duplicate or re-checked against a state it has itself changed.
        $isRetry = ! empty($data['client_event_id']) && MatchEvent::query()
            ->withoutGlobalScope(MatchEvent::ACTIVE_SCOPE)
            ->where('live_match_id', $match->id)
            ->where('client_event_id', $data['client_event_id'])
            ->exists();

        if (! $isRetry && ($reason = app(EventGuard::class)->refusal($match, $data)) !== null) {
            return response()->json(['error' => $reason, 'code' => 'rule_violation'], 422);
        }

        $recorder->record($match, $data, $request->attributes->get('auth_user'));
        // A correction to a finished match's log moves its stats and careers too.
        app(MatchCompletion::class)->refreshAfterCorrection($match->fresh() ?? $match);

        return response()->json($this->eventState($match->fresh(), $recorder), 201);
    }

    /** Undo the last event — the scorer's mis-tap button. */
    public function undoEvent(Request $request, string $id, MatchEventRecorder $recorder): JsonResponse
    {
        $gate = $this->gateScorer($request, $id);
        if ($gate instanceof JsonResponse) {
            return $gate;
        }

        /** @var LiveMatch $match */
        $match = $gate;

        // With a side, undoes that team's last goal — the "−" beside its tally.
        $side = $request->input('side');
        $side = in_array($side, ['home', 'away'], true) ? $side : null;
        // A scorer's feed row undoes exactly the event it shows.
        $sequence = $request->filled('sequence') ? (int) $request->input('sequence') : null;

        // "Undo the last one" can't tell a second press from the same press delivered twice
        // — that is how a real kabaddi raid point was lost on 2026-09-15. Naming the event
        // (sequence) is always safe and idempotent; an unnamed undo right after another is
        // refused, and the scorer can simply tap again.
        if ($sequence === null && $recorder->recentlyUndone($match)) {
            return response()->json([
                'error' => 'An undo was just applied. Tap undo again if you meant to remove another event.',
                'code' => 'undo_debounced',
            ], 409);
        }

        $authUser = $request->attributes->get('auth_user');
        if ($recorder->undoLast($match, $side, $sequence, $authUser instanceof User ? $authUser : null) === null) {
            return response()->json(['error' => 'Nothing to undo'], 422);
        }
        app(MatchCompletion::class)->refreshAfterCorrection($match->fresh() ?? $match);

        return response()->json($this->eventState($match->fresh(), $recorder));
    }

    /**
     * Undone events a scorer can put back, newest first.
     */
    public function undoneEvents(Request $request, string $id, MatchEventRecorder $recorder): JsonResponse
    {
        $gate = $this->gateScorer($request, $id);
        if ($gate instanceof JsonResponse) {
            return $gate;
        }

        return response()->json(['data' => $recorder->undoneEvents($gate)->map(fn (MatchEvent $e) => [
            'id' => $e->id,
            'sequence' => $e->sequence,
            'kind' => $e->kind,
            'side' => $e->side,
            'player_name' => $e->player_name,
            'detail' => $e->detail,
            'minute' => $e->minute,
            'headline' => $e->headline(),
            'undone_at' => $e->undone_at?->toIso8601String(),
        ])->values()]);
    }

    /**
     * Restore an undone event to its original place in the log. Creator only.
     */
    public function restoreEvent(Request $request, string $id, string $eventId, MatchEventRecorder $recorder): JsonResponse
    {
        $gate = $this->gateScorer($request, $id);
        if ($gate instanceof JsonResponse) {
            return $gate;
        }

        $event = MatchEvent::query()->withoutGlobalScope(MatchEvent::ACTIVE_SCOPE)
            ->where('live_match_id', $gate->id)
            ->whereKey((int) $eventId)
            ->first();

        if ($event === null || ! $event->isUndone()) {
            return response()->json(['error' => 'That event is not undone.'], 422);
        }

        $recorder->restore($gate, $event);
        app(MatchCompletion::class)->refreshAfterCorrection($gate->fresh() ?? $gate);

        return response()->json($this->eventState($gate->fresh(), $recorder));
    }

    /**
     * Update the per-sport score shape — the clock and half for football, the
     * games/serve for badminton. Merged, not replaced, so a client that only knows
     * about the clock cannot wipe the rest.
     */
    public function updateSportState(Request $request, string $id, MatchEventRecorder $recorder): JsonResponse
    {
        $gate = $this->gateScorer($request, $id);
        if ($gate instanceof JsonResponse) {
            return $gate;
        }

        /** @var LiveMatch $match */
        $match = $gate;

        $incoming = $request->input('state');
        if (! is_array($incoming)) {
            return response()->json(['error' => 'state must be an object'], 422);
        }

        $current = is_array($match->sport_state) ? $match->sport_state : [];
        // The rules generation is the server's to stamp, never the client's.
        unset($incoming['rules_version']);
        // `rules` is merged key by key: turning on mat scoring must not wipe another rule.
        if (is_array($incoming['rules'] ?? null) && is_array($current['rules'] ?? null)) {
            $incoming['rules'] = array_merge($current['rules'], $incoming['rules']);
        }
        $match->forceFill(['sport_state' => array_merge($current, $incoming)])->save();

        // The format and the scoring rules change what the log MEANS (a best-of, mat
        // scoring), so the board is replayed under them straight away.
        if (array_key_exists('format', $incoming) || array_key_exists('rules', $incoming)) {
            $recorder->resync($match);
        }

        // A clock started or stopped is news to everyone watching, same as a goal.
        MatchUpdated::dispatch($match->id);

        return response()->json(['sport_state' => $match->fresh()?->sport_state]);
    }

    /**
     * The scorer's match settings for a casual (gully) cricket match: how many overs a side,
     * what a wide and a no-ball are worth and whether either counts as a ball, and when the
     * "where did it go" prompt appears. Changeable mid-match from the scorer.
     *
     * The wide / no-ball rules apply to balls bowled from now on: the phone stamps each extra
     * with the rule in force (CricketRules::penalty / isLegal), so nothing already scored
     * changes. Overs can't drop below what the batting side has already faced.
     */
    public function updateCricketSettings(Request $request, string $id): JsonResponse
    {
        $gate = $this->gateScorer($request, $id);
        if ($gate instanceof JsonResponse) {
            return $gate;
        }
        /** @var LiveMatch $match */
        $match = $gate;

        if (strtolower((string) ($match->sport ?: 'cricket')) !== 'cricket') {
            return response()->json(['error' => 'Match settings are for cricket matches.'], 422);
        }
        // Finished by its result line too ("X won by 12 runs"), not only once stamped.
        if ($match->completed_at !== null || LiveMatch::statusMeansFinished((string) $match->status)) {
            return response()->json(['error' => 'Match is completed and locked.'], 422);
        }
        // Ranked and tournament games play standard rules, so their results compare.
        if (strtolower((string) ($match->match_type ?: 'casual')) !== 'casual' || $match->tournament_id !== null) {
            return response()->json(['error' => 'Match rules can only be changed in a casual match.'], 422);
        }

        $v = $request->validate([
            'overs' => ['sometimes', 'integer', 'min:1', 'max:50'],
            'rules' => ['sometimes', 'array'],
            'rules.wide_runs' => ['sometimes', 'integer', 'min:0', 'max:5'],
            'rules.noball_runs' => ['sometimes', 'integer', 'min:0', 'max:5'],
            'rules.wide_legal' => ['sometimes', 'boolean'],
            'rules.noball_legal' => ['sometimes', 'boolean'],
            'rules.ww_dots' => ['sometimes', 'boolean'],
            'rules.ww_runs' => ['sometimes', 'boolean'],
            'rules.shot_types' => ['sometimes', 'boolean'],
        ]);

        $state = is_array($match->sport_state) ? $match->sport_state : [];

        if (isset($v['overs'])) {
            $overs = (int) $v['overs'];
            // `overs` is the innings in progress: it starts again at 0.0 for the chase.
            $bowled = self::oversToBalls((string) ($match->overs ?? '0.0'));
            $done = intdiv($bowled, 6).'.'.($bowled % 6);
            $innings = (int) DB::table('match_actions')->where('match_id', $match->id)
                ->where('action_type', 'start')->count();
            if ($overs * 6 < $bowled) {
                return response()->json([
                    'error' => "This innings is already at {$done} overs — pick at least ".(int) ceil($bowled / 6).'.',
                ], 422);
            }
            // In the chase, cutting the overs to exactly what's been bowled would end the
            // match from a settings screen with no result recorded. Ending early is Stop play.
            if ($innings >= 2 && $overs * 6 <= $bowled) {
                return response()->json([
                    'error' => "The chase is at {$done} overs — pick more than that, or use Stop play to end the match.",
                ], 422);
            }
            // The quota is read from the competition line ("10 Over Match"), so it changes there.
            $match->competition = $overs.' Over Match';
            $format = is_array($state['format'] ?? null) ? $state['format'] : [];
            if ($format !== []) {
                $format['overs'] = $overs;
                $state['format'] = $format;
            }
        }

        if (isset($v['rules'])) {
            $state['cricket_rules'] = CricketRules::matchRules(
                array_merge((array) ($state['cricket_rules'] ?? []), $v['rules'])
            );
        }

        $match->sport_state = $state;
        $match->save();
        MatchUpdated::dispatch($match->id);

        return response()->json([
            'overs' => self::maxOversFor($match),
            'rules' => CricketRules::matchRules($state['cricket_rules'] ?? null),
        ]);
    }

    /** Read the timeline. Same visibility rules as the match itself. */
    public function events(Request $request, string $id, MatchEventRecorder $recorder): JsonResponse
    {
        $match = LiveMatch::query()->find($id);

        if ($match === null || ! $this->canRead($request, $match)) {
            return response()->json(['error' => 'Match not found'], 404);
        }

        return response()->json($this->eventState($match, $recorder));
    }

    /**
     * Creator-only scoring gate, shared by every event route.
     *
     * @return LiveMatch|JsonResponse the match, or the refusal to return
     */
    private function gateScorer(Request $request, string $id): LiveMatch|JsonResponse
    {
        $authUser = $request->attributes->get('auth_user');
        if (! $authUser instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $match = LiveMatch::query()->find($id);
        if ($match === null) {
            return response()->json(['error' => 'Match not found'], 404);
        }

        if ((int) $match->user_id !== (int) $authUser->id) {
            return response()->json(['error' => 'Unauthorized: Only the creator can score this match.'], 403);
        }

        if (strtolower((string) $match->status) === 'completed') {
            return response()->json(['error' => 'Match is completed and locked.'], 422);
        }

        return $match;
    }

    /** @return array<string, mixed> */
    /**
     * May this request read the match? The same rule as the detail endpoint: anyone for a
     * public match; for a private one, the creator, a registered squad member, an admin,
     * or whoever presents the match's share code. A refusal is reported as 404 so a
     * private match's existence isn't confirmed to someone probing ids.
     */
    private function canRead(Request $request, LiveMatch $match): bool
    {
        $viewer = $request->attributes->get('auth_user');
        if ($match->isVisibleTo($viewer instanceof User ? $viewer : null)) {
            return true;
        }

        $code = strtoupper(trim((string) $request->query('code', '')));

        return $code !== '' && $match->join_code !== null
            && hash_equals(strtoupper((string) $match->join_code), $code);
    }

    private function eventState(LiveMatch $match, MatchEventRecorder $recorder): array
    {
        return [
            'home_score' => (int) $match->home_score,
            'away_score' => (int) $match->away_score,
            'score_text' => $match->score_text,
            'sport_state' => is_array($match->sport_state) ? $match->sport_state : null,
            'football' => $recorder->footballPayload($match),
        ];
    }
}
