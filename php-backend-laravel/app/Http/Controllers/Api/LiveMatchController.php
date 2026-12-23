<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\LiveMatch;
use App\Models\MatchViewer;
use App\Models\User;
use App\Services\AvatarCutout;
use App\Services\CricketInsights;
use App\Services\Membership\MemberEntitlements;
use App\Support\Membership\MemberFeature;
use App\Support\MatchGeocoder;
use App\Support\MatchProximity;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;

/**
 * Public, read-only live-match detail for the Android app's Match Details screen.
 * Maps the loosely-structured LiveMatch record (managed via the web Control Room)
 * onto the flat shape the app's MatchUiState expects. Derived/ambiguous fields
 * (target, RRR, run equation) are omitted when the source can't supply them.
 */
class LiveMatchController extends Controller
{
    /**
     * Public list for the GameHub live-scores feed. Live matches first, then the
     * most recently updated. Returns a compact row shape the app list renders.
     * GET /api/live-matches
     */
    public function index(Request $request): JsonResponse
    {
        // Every public match is returned to every viewer, guests included.
        // ?scope=local|featured|all narrows to one slice.
        $viewer = $request->attributes->get('auth_user');
        $viewer = $viewer instanceof User ? $viewer : null;
        $scope = $request->query('scope');
        $scope = is_string($scope) ? strtolower($scope) : null;

        $near = $this->viewerPosition($request, $viewer);

        // Ranking happens in PHP, not SQL: the sort blends a haversine distance
        // with place-name tiers, which no portable ORDER BY can express. We pull a
        // bounded candidate set (freshest first) and rank that.
        $matches = LiveMatch::query()
            ->visibleTo($viewer, $scope)
            ->orderByDesc('updated_at')
            ->limit(200)
            ->get();

        // Most matches were created without a GPS fix and carry only place names, so
        // give each one real coordinates geocoded from those names (in memory, cached)
        // — exactly what the web ActionBoard does. Without this every distanceKm comes
        // back null and the app can't show "2.4 km" chips or rank by true distance.
        // Only worth doing when the viewer has a position to measure against.
        if ($near->hasPosition()) {
            $geocoder = new MatchGeocoder();
            $matches->each(fn (LiveMatch $m) => $geocoder->ensureCoords($m));
        }

        $matches = $near->sort($matches)->take(40);

        // Who on each card the viewer knows — friends by follow, and the real accounts the
        // app intersects with the viewer's own contacts on the device. Empty for guests.
        $people = (new \App\Services\FriendsPlaying())->forFeed($viewer, $matches);

        // Venue badges for the whole page in one query, not a booking + venue lookup per card.
        $bookingIds = $matches->pluck('venue_booking_id')->filter()->unique()->values();
        $bookings = $bookingIds->isEmpty()
            ? collect()
            : \App\Models\Booking::query()->with('venue')->whereIn('id', $bookingIds)->get()->keyBy('id');

        $data = $matches->map(function (LiveMatch $m) use ($viewer, $near, $people, $bookings): array {
            // Which side is batting (latest over's tag)? Drives score/overs attribution and
            // lets the app put the batting side on top of the card.
            $overSummary = is_array($m->over_summary) ? $m->over_summary : [];
            $battingTeam = 1;
            for ($i = count($overSummary) - 1; $i >= 0; $i--) {
                $tag = $overSummary[$i]['batting'] ?? null;
                if ($tag !== null && $tag !== '') {
                    $battingTeam = ($tag === $m->away || $tag === 'away') ? 2 : 1;
                    break;
                }
            }
            $overs = (string) ($m->overs ?? '');

            // `score_text` is a CRICKET score ("120/4"), and only cricket can carry the
            // batting side's wickets in it. Every other sport has its scoreline derived
            // into home_score/away_score, where score_text holds the whole line ("2 - 1")
            // — using it here printed that whole line as team 1's score and left team 2
            // showing a bare number, so a 49-50 basketball game read "49 - 50 | 50".
            $isCricket = strtolower((string) ($m->sport ?: 'cricket')) === 'cricket';
            // A set sport's scoreline is SETS won, so a match in its first set reads "0 - 0"
            // even while a rally is being played — the card looked idle on a live game. The
            // points in the current set go in the small slot cricket uses for overs, so the
            // card reads "0 (2)" — sets big, rally beneath, which is how these sports are
            // actually scored.
            $setRally = ['', ''];
            if (! $isCricket) {
                $state = is_array($m->sport_state) ? $m->sport_state : [];
                $current = $state['current'] ?? null;
                $points = $state['points'] ?? null;   // tennis: the 15/30/40 ladder
                if (is_array($points) && count($points) >= 2) {
                    $setRally = [(string) $points[0], (string) $points[1]];
                } elseif (is_array($current) && count($current) >= 2
                    && ((int) $current[0] > 0 || (int) $current[1] > 0)) {
                    $setRally = [(string) $current[0], (string) $current[1]];
                }
            }
            $scoreText = $isCricket ? (string) ($m->score_text ?: '') : '';
            $homeScore = ($battingTeam === 1 && $scoreText !== '') ? $scoreText : (string) ($m->home_score ?? 0);
            $awayScore = ($battingTeam === 2 && $scoreText !== '') ? $scoreText : (string) ($m->away_score ?? 0);
            return [
                'id'          => (string) $m->id,
                'team1'       => (string) $m->home,
                // Full names for the card's rows ("Current Team"); team1/team2 stay the codes.
                'team1Full'   => (string) ($m->home_full ?: $m->home),
                'team2Full'   => (string) ($m->away_full ?: $m->away),
                'team2'       => (string) $m->away,
                'team1Logo'   => $this->absoluteLogo($m->home_logo),
                'team2Logo'   => $this->absoluteLogo($m->away_logo),
                'team1Emblem' => (string) ($m->home_emblem ?? ''),
                'team2Emblem' => (string) ($m->away_emblem ?? ''),
                'score1'      => $homeScore,
                'score2'      => $awayScore,
                'overs1'      => $isCricket ? ($battingTeam === 2 ? '' : $overs) : $setRally[0],
                'overs2'      => $isCricket ? ($battingTeam === 2 ? $overs : '') : $setRally[1],
                'battingTeam' => $battingTeam,
                'status'      => $this->resultStatus($m),
                // Which sport this is, so the app's Cricket/Badminton/Football boards
                // can filter for real. Defaults to cricket: every match created before
                // the column existed is one, and an untagged match must not vanish
                // from the only board that currently works.
                'sport'       => strtolower((string) ($m->sport ?: 'cricket')),
                'venue'       => (string) ($m->venue ?? ''),
                // Set only when this match sits on a confirmed Haraan booking — the card
                // shows the venue's real name in place of the typed one when it is.
                'venueBadge'  => $this->venueBadge($m, $bookings),
                'competition' => (string) ($m->competition ?? ''),
                // "Box cricket", "Turf pitch"… for the card's format line ('' when unset).
                'groundLabel' => self::groundLabel($m),
                'isLive'      => strtolower((string) $m->status) === 'live',
                // Play stopped by the scorer (rain…): {reason, at}, else null.
                'paused'      => self::pausedState($m),
                // Ended = completed_at is stamped. Cricket writes its result into status
                // ("X won by 3 wickets"), so the app can't tell finished from status alone.
                'isFinished'  => $m->isFinished(),
                // When it ended (epoch seconds), so the Finished tab can list the latest
                // result first — the feed itself is ranked by distance.
                'completedAt' => $m->completed_at?->getTimestamp(),
                // When a match not yet started is due (epoch seconds, null when no time was
                // picked) and when it was made — the home card's "next match" skips
                // fixtures nobody ever started.
                'scheduledAt' => $m->scheduled_at?->getTimestamp(),
                'createdAt'   => $m->created_at?->getTimestamp(),
                'visibility'  => (string) ($m->visibility ?? LiveMatch::VIS_LOCAL),
                'district'    => (string) ($m->district ?? ''),
                'locality'    => (string) ($m->locality ?? ''),
                // Whether the signed-in viewer created this match — lets the app tag their
                // own matches in the feed so they can spot them at a glance.
                'isMine'      => $viewer !== null && (int) $m->user_id === (int) $viewer->id,
                // Everyone sees every public match now, so "district" is a grouping
                // hint, not an access rule: true only when this match sits in the
                // viewer's own district. Always false for guests (no district).
                'isLocalToViewer' => $viewer !== null
                    && (string) ($viewer->district ?? '') !== ''
                    && (string) $m->district === (string) $viewer->district,

                // Admin curation, shown as a ⭐ on the card rather than its own
                // section — the list stays one scannable column.
                'isFeatured'  => (string) $m->visibility === LiveMatch::VIS_FEATURED,
                // Measured km from the viewer, or null when either side has no GPS
                // fix (every match created before 2026-07-21). The app shows the
                // chip only when this is present — never a guessed distance.
                'distanceKm'  => $this->roundKm($near->distanceKm($m)),
                // Friends playing in this match (up to 3, plus the full count), and every
                // linked account in its squads for the app's on-device contacts match.
                'friends'      => $people[(string) $m->id]['friends'] ?? [],
                'friendsCount' => $people[(string) $m->id]['friendsCount'] ?? 0,
                'playerIds'    => $people[(string) $m->id]['playerIds'] ?? [],
            ];
        })->all();

        return response()->json(['data' => $data]);
    }

    /**
     * Where the viewer is, for ranking. Device location (sent by the app on every
     * feed fetch) wins over the profile, because the profile records where someone
     * signed up — not where they are standing today. Guests supply device location
     * too, which is the whole point: proximity must not require an account.
     */
    private function viewerPosition(Request $request, ?User $viewer): MatchProximity
    {
        $num = static function ($v): ?float {
            return is_numeric($v) ? (float) $v : null;
        };
        $str = static function ($v): string {
            return is_string($v) ? trim($v) : '';
        };

        $lat = $num($request->query('lat'));
        $lng = $num($request->query('lng'));

        return new MatchProximity(
            latitude: ($lat !== null && $lat >= -90 && $lat <= 90) ? $lat : null,
            longitude: ($lng !== null && $lng >= -180 && $lng <= 180) ? $lng : null,
            locality: $str($request->query('locality')),
            district: $str($request->query('district')) ?: (string) ($viewer->district ?? ''),
            state: $str($request->query('state')) ?: (string) ($viewer->state ?? ''),
        );
    }

    /** One decimal is all a distance chip needs; null stays null. */
    private function roundKm(?float $km): ?float
    {
        return $km === null ? null : round($km, 1);
    }

    public function show(Request $request, string $id): JsonResponse
    {
        $match = LiveMatch::find($id);
        if ($match === null) {
            return response()->json(['error' => 'Match not found.'], 404);
        }

        // A LOCAL or private match must not be reachable by guessing its id.
        $viewer = $request->attributes->get('auth_user');
        $viewer = $viewer instanceof User ? $viewer : null;
        if (!$match->isVisibleTo($viewer)) {
            return response()->json(['error' => 'Match not found.'], 404);
        }

        return response()->json($this->matchDetail($match, $viewer));
    }

    /**
     * The web match page's heartbeat: is a ball in play, and has anything been scored since
     * the page rendered? Two values, so a watcher can poll every few seconds without paying
     * for the full replayed detail — the page reloads only when `v` moves.
     * GET /api/live-matches/{id}/pulse
     */
    public function pulse(Request $request, string $id): JsonResponse
    {
        $match = LiveMatch::find($id);
        $viewer = $request->attributes->get('auth_user');
        if ($match === null || ! $match->isVisibleTo($viewer instanceof User ? $viewer : null)) {
            return response()->json(['error' => 'Match not found.'], 404);
        }

        return response()->json([
            'live' => strtolower((string) $match->status) === 'live',
            'ballInPlay' => strtolower((string) $match->status) === 'live'
                && \App\Support\BallInPlay::since($match->id) !== null,
            // What the scorer says is happening to it: in the air, catch dropped…
            'ballMoment' => strtolower((string) $match->status) === 'live'
                ? \App\Support\BallInPlay::moment($match->id) : null,
            'v' => self::scoreVersion($match),
            // Someone is calling the match live: the page shows (or drops) its speaker.
            'commentary' => app(\App\Services\MatchCommentary::class)->publicState($match)['onAir'],
            // The scorer's YouTube video, once it is live: the page shows (or drops) the player.
            'youtube' => app(\App\Services\YouTube\YouTubeLive::class)->publicState($match)['videoId'],
        ]);
    }

    /**
     * Moves whenever the scoreboard does: a ball adds a row, an undo removes one (so the
     * count drops even when the max id is reused), and a finish or correction touches the
     * match row itself.
     */
    public static function scoreVersion(LiveMatch $match): string
    {
        $log = DB::table('match_actions')->where('match_id', $match->id)
            ->selectRaw('COUNT(*) as n, MAX(id) as m')->first();

        return ((int) ($log->n ?? 0)).'.'.((int) ($log->m ?? 0)).'.'.optional($match->updated_at)->timestamp;
    }

    /**
     * Detail lookup by private-match share code. The code itself is the grant —
     * anyone holding it (even a guest) may watch. Public matches are not exposed
     * here; use the id route for those.
     * GET /api/live-matches/code/{code}
     */
    public function showByCode(Request $request, string $code): JsonResponse
    {
        $match = LiveMatch::byJoinCode($code)->where('is_private', true)->first();
        if ($match === null) {
            return response()->json(['error' => 'No match found for that code.'], 404);
        }

        // The creator may open their own private match by code; identify them if a token
        // happens to ride along so they still get the scorer entry.
        $viewer = $request->attributes->get('auth_user');
        $viewer = $viewer instanceof User ? $viewer : null;

        return response()->json($this->matchDetail($match, $viewer));
    }

    /**
     * Presence heartbeat for the Match Details screen: "I'm watching this match", answered
     * with how many people are watching it right now.
     * POST /api/live-matches/{id}/watching
     *
     * Deliberately NOT folded into the detail payload above: that response is ETag'd, and a
     * count that ticks on its own would turn every 12s score poll from a 304 into a full
     * re-download. This is a tiny separate call the app makes only while a match is live.
     */
    public function watching(Request $request, string $id): JsonResponse
    {
        $match = LiveMatch::find($id);
        if ($match === null) {
            return response()->json(['error' => 'Match not found.'], 404);
        }

        $viewer = $request->attributes->get('auth_user');
        $viewer = $viewer instanceof User ? $viewer : null;
        // Same visibility gate as show(): presence must not confirm a hidden match exists.
        if (!$match->isVisibleTo($viewer)) {
            return response()->json(['error' => 'Match not found.'], 404);
        }

        return $this->recordWatcher($request, $match, $viewer);
    }

    /**
     * Presence heartbeat for a PRIVATE match opened by share code — same contract as
     * watching(), with the code as the grant.
     * POST /api/live-matches/code/{code}/watching
     */
    public function watchingByCode(Request $request, string $code): JsonResponse
    {
        $match = LiveMatch::byJoinCode($code)->where('is_private', true)->first();
        if ($match === null) {
            return response()->json(['error' => 'No match found for that code.'], 404);
        }

        $viewer = $request->attributes->get('auth_user');
        $viewer = $viewer instanceof User ? $viewer : null;

        return $this->recordWatcher($request, $match, $viewer);
    }

    /**
     * Cast (or change) the viewer's fan vote for Player of the match.
     * POST /api/live-matches/{id}/fan-vote  {player: "<name as on the MVP card>"}
     */
    public function fanVote(Request $request, string $id): JsonResponse
    {
        $match = LiveMatch::find($id);
        $viewer = $request->attributes->get('auth_user');
        if (! $viewer instanceof User || (bool) ($viewer->is_guest ?? false)) {
            return response()->json(['error' => 'Sign in to vote.'], 401);
        }
        if ($match === null || ! $match->isVisibleTo($viewer)) {
            return response()->json(['error' => 'Match not found.'], 404);
        }
        if (! \App\Services\Stats\MatchFanVote::isOpen($match)) {
            return response()->json(['error' => 'Voting is closed for this match.'], 422);
        }

        $name = trim((string) $request->input('player', ''));
        // Only someone who played in this match, as the MVP tab names them.
        $pick = collect($this->matchDetail($match, $viewer)['mvp'] ?? [])
            ->first(fn ($p): bool => mb_strtolower((string) ($p['name'] ?? '')) === mb_strtolower($name));
        if ($name === '' || $pick === null) {
            return response()->json(['error' => 'Pick a player from this match.'], 422);
        }
        $pid = (string) ($pick['playerId'] ?? '');
        if ($pid !== '' && $pid === (string) ($viewer->player_id ?? '')) {
            return response()->json(['error' => "You can't vote for yourself."], 422);
        }

        \App\Services\Stats\MatchFanVote::cast($match, $viewer, (string) $pick['name'], $pid);

        return response()->json(['fanVote' => \App\Services\Stats\MatchFanVote::summary($match, $viewer)]);
    }

    /**
     * Like a player's award card on the MVP tab, or take the like back.
     * POST /api/live-matches/{id}/award-like  {player: "<name as on the MVP card>"}
     */
    public function awardLike(Request $request, string $id): JsonResponse
    {
        $match = LiveMatch::find($id);
        $viewer = $request->attributes->get('auth_user');
        if (! $viewer instanceof User || (bool) ($viewer->is_guest ?? false)) {
            return response()->json(['error' => 'Sign in to like.'], 401);
        }
        if ($match === null || ! $match->isVisibleTo($viewer)) {
            return response()->json(['error' => 'Match not found.'], 404);
        }
        if (! \App\Services\Stats\MatchAwardLikes::isOpen($match)) {
            return response()->json(['error' => 'Likes are off for this match.'], 422);
        }

        $name = trim((string) $request->input('player', ''));
        // Only someone who played in this match, as the MVP tab names them.
        $pick = collect($this->matchDetail($match, $viewer)['mvp'] ?? [])
            ->first(fn ($p): bool => mb_strtolower((string) ($p['name'] ?? '')) === mb_strtolower($name));
        if ($name === '' || $pick === null) {
            return response()->json(['error' => 'Pick a player from this match.'], 422);
        }
        $pid = (string) ($pick['playerId'] ?? '');
        if ($pid !== '' && $pid === (string) ($viewer->player_id ?? '')) {
            return response()->json(['error' => "You can't like your own card."], 422);
        }

        \App\Services\Stats\MatchAwardLikes::toggle($match, $viewer, (string) $pick['name'], $pid);

        return response()->json(['awardLikes' => \App\Services\Stats\MatchAwardLikes::summary($match, $viewer)]);
    }

    /**
     * POST /api/live-matches/{id}/win-vote  {side: "home"|"away"}
     * "Who will win?" on the Live tab. One pick per signed-in viewer, before the match ends.
     */
    public function winVote(Request $request, string $id): JsonResponse
    {
        $match = LiveMatch::find($id);
        $viewer = $request->attributes->get('auth_user');
        if (! $viewer instanceof User || (bool) ($viewer->is_guest ?? false)) {
            return response()->json(['error' => 'Sign in to vote.'], 401);
        }
        if ($match === null || ! $match->isVisibleTo($viewer)) {
            return response()->json(['error' => 'Match not found.'], 404);
        }
        if (! \App\Services\Stats\MatchWinPoll::isOpen($match)) {
            return response()->json(['error' => 'Voting has closed for this match.'], 422);
        }
        $side = strtolower(trim((string) $request->input('side', '')));
        if (! in_array($side, \App\Services\Stats\MatchWinPoll::SIDES, true)) {
            return response()->json(['error' => 'Pick a team.'], 422);
        }

        \App\Services\Stats\MatchWinPoll::vote($match, $viewer, $side);

        return response()->json(['winPoll' => \App\Services\Stats\MatchWinPoll::summary($match, $viewer)]);
    }

    /** Upsert this viewer's presence row and answer with the live audience size. */
    private function recordWatcher(Request $request, LiveMatch $match, ?User $viewer): JsonResponse
    {
        $count = MatchViewer::heartbeat(
            (int) $match->id,
            $this->viewerKey($request, $viewer),
            $viewer?->id,
        );

        return response()->json([
            'watching' => $count,
            // So a client can pace itself off the server's window instead of hardcoding it.
            'windowSeconds' => MatchViewer::PRESENCE_WINDOW_SECONDS,
            // Whether this viewer may open the audience list. Answered here rather than made
            // the app's business, so the rule lives in one place and the app can't award
            // itself the privilege by flipping a local flag.
            'canSeeViewers' => $viewer !== null
                && app(MemberEntitlements::class)->allows($viewer, MemberFeature::MATCHES_SEE_VIEWERS),
        ]);
    }

    /**
     * Who is watching this match right now.
     * GET /api/live-matches/{id}/viewers
     *
     * A Pro or Hero member (matches.see_viewers, set per plan in /control) gets to see the
     * room. Everybody else gets the number and nothing else — the count is public, the
     * audience is not.
     *
     * Signed-in viewers appear as themselves: the same name, handle, photo and tick their
     * public profile already shows, and nothing that isn't on it. Everyone else appears as
     * "Haraan Guest" — no install id, no IP, no device, nothing that could be turned back
     * into a person. That is the whole point of the guest row: the count stays honest
     * without the anonymous half of the audience being identified to anyone.
     */
    public function viewers(Request $request, string $id): JsonResponse
    {
        $match = LiveMatch::find($id);
        if ($match === null) {
            return response()->json(['error' => 'Match not found.'], 404);
        }

        $viewer = $request->attributes->get('auth_user');
        $viewer = $viewer instanceof User ? $viewer : null;
        if (!$match->isVisibleTo($viewer)) {
            return response()->json(['error' => 'Match not found.'], 404);
        }

        return $this->audience($match, $viewer);
    }

    /** The same list for a private match opened by share code. */
    public function viewersByCode(Request $request, string $code): JsonResponse
    {
        $match = LiveMatch::byJoinCode($code)->where('is_private', true)->first();
        if ($match === null) {
            return response()->json(['error' => 'No match found for that code.'], 404);
        }

        $viewer = $request->attributes->get('auth_user');
        $viewer = $viewer instanceof User ? $viewer : null;

        return $this->audience($match, $viewer);
    }

    /** Assemble the audience, gated on the member plan. */
    private function audience(LiveMatch $match, ?User $viewer): JsonResponse
    {
        if ($viewer === null) {
            return response()->json(['error' => 'Sign in to see who is watching.'], 401);
        }
        // Throws EntitlementDenied → the shared 403 upgrade_required body.
        app(MemberEntitlements::class)->authorize($viewer, MemberFeature::MATCHES_SEE_VIEWERS);

        $rows = MatchViewer::query()
            ->where('match_id', $match->id)
            ->present()
            ->with('user:id,name,username,avatar,is_verified')
            ->orderByDesc('last_seen_at')
            ->limit(100)
            ->get();

        $people = [];
        $guests = 0;
        foreach ($rows as $row) {
            $user = $row->user;
            if ($user === null) {
                $guests++;
                continue;
            }
            $people[] = [
                'user_id'     => (int) $user->id,
                'name'        => (string) ($user->name ?? ''),
                'username'    => (string) ($user->username ?? ''),
                'avatar'      => \App\Support\MediaUrl::resolve($user->avatar),
                'is_verified' => (bool) $user->is_verified,
                'is_guest'    => false,
                'is_you'      => (int) $user->id === (int) $viewer->id,
            ];
        }

        // The anonymous half of the room, as rows rather than a footnote — the list should
        // add up to the number on the chip, or it reads as though people went missing.
        for ($i = 0; $i < $guests; $i++) {
            $people[] = [
                'user_id'     => null,
                'name'        => 'Haraan Guest',
                'username'    => '',
                'avatar'      => null,
                'is_verified' => false,
                'is_guest'    => true,
                'is_you'      => false,
            ];
        }

        return response()->json([
            'watching'      => $rows->count(),
            'signedIn'      => $rows->count() - $guests,
            'guests'        => $guests,
            'windowSeconds' => MatchViewer::PRESENCE_WINDOW_SECONDS,
            'viewers'       => $people,
        ]);
    }

    /**
     * The Haraan-venue badge for a match, or null.
     *
     * Resolved ONLY from `venue_booking_id` → a CONFIRMED booking → that booking's venue.
     * Deliberately never from the free-text `venue` column: that field is whatever the creator
     * typed, so keying a trust mark off it would let anyone earn one by spelling a turf's name
     * correctly. The same booking is what already auto-verifies the match at x1.25 XP
     * (VenueVerificationService — "the moat"); this just makes that visible, so the badge can
     * never disagree with the trust the platform already granted.
     *
     * There is no negative counterpart. A match on a maidan is not "unverified" — it is the
     * normal case, and marking it would be an insult dressed up as a feature.
     */
    /** @param \Illuminate\Support\Collection<int, \App\Models\Booking>|null $preloaded bookings keyed by id */
    private function venueBadge(LiveMatch $match, ?\Illuminate\Support\Collection $preloaded = null): ?array
    {
        if ($preloaded !== null) {
            // Same rule as VenueVerificationService::findValidBooking (confirmed, any owner).
            $booking = $match->venue_booking_id ? $preloaded->get($match->venue_booking_id) : null;
            if ($booking !== null && strtoupper((string) $booking->status) !== 'CONFIRMED') {
                $booking = null;
            }
        } else {
            $booking = \App\Services\VenueVerificationService::findValidBooking($match->venue_booking_id);
        }
        if ($booking === null) {
            return null;
        }

        $venue = $booking->venue;
        if ($venue === null || trim((string) $venue->name) === '') {
            return null;
        }

        return [
            'venueId' => (int) $venue->id,
            'name'    => (string) $venue->name,
            // The area, so the chip can stay short and still say WHERE.
            'area'    => (string) ($venue->location ?? ''),
        ];
    }

    /**
     * A stable, non-identifying key for whoever is asking. Signed-in viewers are keyed by
     * user id (so the same person on phone and web counts once). Guests send the app's
     * random install id, which we hash — and if there's none, we fall back to a hash of
     * ip + user-agent. No raw IP is ever stored.
     */
    private function viewerKey(Request $request, ?User $viewer): string
    {
        if ($viewer !== null) {
            return 'u:' . $viewer->id;
        }

        $client = (string) ($request->input('viewer') ?? '');
        $client = preg_replace('/[^A-Za-z0-9_-]/', '', $client) ?? '';
        if ($client !== '') {
            return 'd:' . substr(hash('sha256', $client), 0, 40);
        }

        return 'a:' . substr(hash('sha256', $request->ip() . '|' . (string) $request->userAgent()), 0, 40);
    }

    /**
     * Public accessor for the assembled detail payload, so the server-rendered web
     * match pages can render from the exact same data the app's Match Details screen
     * consumes (score, live crease, replayed innings cards, commentary feed).
     */
    public function detailPayload(LiveMatch $match, ?User $viewer = null): array
    {
        return $this->matchDetail($match, $viewer);
    }

    /** Build the flat detail payload the app's Match Details screen expects. */
    private function matchDetail(LiveMatch $match, ?User $viewer = null): array
    {
        $overSummary = is_array($match->over_summary) ? $match->over_summary : [];
        $batters = is_array($match->batters) ? $match->batters : [];
        $bowler = is_array($match->bowler) ? $match->bowler : [];
        $probability = is_array($match->probability) ? $match->probability : [];

        // Which side is batting? Use the most recent over's `batting` tag if present,
        // matching the home/away short name; default to home (team1).
        $battingTeam = 1;
        for ($i = count($overSummary) - 1; $i >= 0; $i--) {
            $tag = $overSummary[$i]['batting'] ?? null;
            if ($tag !== null && $tag !== '') {
                $battingTeam = ($tag === $match->away || $tag === 'away') ? 2 : 1;
                break;
            }
        }

        $homeScoreText = $match->score_text ?: ((string) ($match->home_score ?? 0));
        $awayScoreText = (string) ($match->away_score ?? 0);
        // The hero shows the batting side as the headline score.
        $score = $battingTeam === 2 ? $awayScoreText : $homeScoreText;
        $opponentScore = $battingTeam === 2 ? $homeScoreText : $awayScoreText;

        // Crease batters: [0] = striker, [1] = non-striker.
        $striker = $batters[0] ?? null;
        $nonStriker = $batters[1] ?? null; // detail payload built below

        // This over + last-3 momentum, derived from over_summary (newest last).
        $thisOver = [];
        if (!empty($overSummary)) {
            $last = $overSummary[count($overSummary) - 1];
            $thisOver = array_values(array_filter(
                array_map('strval', $last['balls'] ?? []),
                fn ($b) => $b !== ''
            ));
        }
        $commentary = $this->buildCommentary($match);
        $recentOvers = [];
        foreach (array_slice($overSummary, -3) as $idx => $over) {
            $balls = array_map('strval', $over['balls'] ?? []);
            $recentOvers[] = [
                'label' => (string) ($over['over'] ?? ($over['label'] ?? '')),
                'runs' => (int) ($over['runs'] ?? $this->sumBalls($balls)),
                'balls' => $balls,
            ];
        }

        // Only the match creator may score it — this gates the "Score" button in the
        // app's Match Details header. Absent/false for everyone else (and guests).
        // The creator may score their own match — until it is finished. A completed match
        // still offered the Score button, and points recorded there would edit a result
        // that has already been frozen and (once settled) paid out XP against.
        $canScore = $viewer !== null
            && (int) $match->user_id === (int) $viewer->id
            && ! $match->scoringLocked();

        // Why scoring would be REFUSED even though this is the viewer's own match.
        //
        // /score-action sits behind the actionboard.profile gate, so a creator with an
        // incomplete profile saw a Score button, opened the scorer, and had every single
        // ball rejected. The button was telling the truth about ownership and lying about
        // usability. The client can now say what is actually wrong, up front.
        $scoreBlocked = '';
        if ($canScore && ! $viewer->isActionboardProfileComplete()) {
            $scoreBlocked = 'profile_incomplete';
        }

        // Replay once, then derive the live partnership + last wicket from the current innings.
        $cards = $this->buildInningsCards($match);
        $liveCard = !empty($cards) ? end($cards) : null;

        // Hero headline scores must carry wickets — but `home_score`/`away_score` are
        // run-only integers and `score_text` is only ever set by the admin panel, so an
        // app-scored match would otherwise show "45" with no "/wkts". Rebuild each side's
        // score from the replayed innings (runs AND wickets); fall back to the raw columns
        // for admin-managed matches that have no ball-by-ball log.
        foreach ($cards as $c) {
            $t = (int) ($c['battingTeam'] ?? 1);
            $line = ((int) ($c['runs'] ?? 0)) . '/' . ((int) ($c['wickets'] ?? 0));
            if ($t === 2) { $awayScoreText = $line; } else { $homeScoreText = $line; }
        }
        $score = $battingTeam === 2 ? $awayScoreText : $homeScoreText;
        $opponentScore = $battingTeam === 2 ? $homeScoreText : $awayScoreText;
        $partnership = null;
        $lastWicket = null;
        if ($liveCard !== null) {
            $partnership = [
                'runs'  => (int) ($liveCard['partnershipRuns'] ?? 0),
                'balls' => (int) ($liveCard['partnershipBalls'] ?? 0),
            ];
            if (!empty($liveCard['fow'])) {
                $lw = end($liveCard['fow']);
                $name = (string) ($lw['batter'] ?? '');
                $stat = null;
                foreach (($liveCard['batters'] ?? []) as $bb) {
                    if ((string) ($bb['name'] ?? '') === $name) { $stat = $bb; break; }
                }
                if ($name !== '') {
                    $lastWicket = [
                        'name'  => $name,
                        'runs'  => (int) ($stat['runs'] ?? 0),
                        'balls' => (int) ($stat['balls'] ?? 0),
                    ];
                }
            }
        }

        return [
            'creatorId' => (int) $match->user_id,
            'canScore' => $canScore,
            // The wagon-wheel prompt belongs to the match, so it follows the creator's plan,
            // not whoever happens to be holding the scorer.
            // Live commentary: is someone on air (the speaker icon). The listen pass itself is
            // fetched on tap, never sent in this ETag'd payload.
            'liveCommentary' => app(\App\Services\MatchCommentary::class)->publicState($match),
            // The scorer streaming the match to their YouTube channel: the player above the score.
            'youtubeStream' => app(\App\Services\YouTube\YouTubeLive::class)->publicState($match),
            'shotPlotting' => app(MemberEntitlements::class)->allows(
                User::query()->find($match->user_id),
                MemberFeature::MATCHES_SHOT_PLOTTING,
            ),
            // Naming the shot behind a boundary: its own plan feature, on the same terms.
            'shotTypes' => app(MemberEntitlements::class)->allows(
                User::query()->find($match->user_id),
                MemberFeature::MATCHES_SHOT_TYPES,
            ),
            // The scorer's match settings (wide / no-ball rules, wagon-wheel prompts), and
            // whether this match may change them: only a casual game.
            'cricketRules' => \App\Support\CricketRules::matchRules(
                is_array($match->sport_state) ? ($match->sport_state['cricket_rules'] ?? null) : null
            ),
            'rulesEditable' => strtolower((string) ($match->match_type ?: 'casual')) === 'casual',
            'scoreBlocked' => $scoreBlocked,
            // Play stopped (rain, bad light…) without ending the match. The scorer sets
            // sport_state.paused = {reason, at}; viewers show it in place of the live feel.
            'paused' => $this->pausedState($match),
            'isPrivate' => (bool) $match->is_private,
            // A tournament fixture links back to its tournament (the ⋮ menu's Go to tournament).
            'tournament' => $match->tournament_id
                ? (($tn = \App\Models\Tournament::query()->find($match->tournament_id)) ? ['id' => (string) $tn->id, 'name' => (string) $tn->name] : null)
                : null,
            'joinCode' => (string) ($match->join_code ?? ''),
            // Squads carry each member's photo where the entry is linked to an account, so
            // the scorer's batter/bowler pickers can show a face instead of the same generic
            // bat icon on every row. Blank for guests and free-hand names, which is the norm
            // - see the monogram fallback in ScoringScreen.
            'homeSquad' => $this->squadWithPhotos($match->home_squad ?: [], (string) ($match->sport ?: 'cricket')),
            'awaySquad' => $this->squadWithPhotos($match->away_squad ?: [], (string) ($match->sport ?: 'cricket')),
            'team1' => $match->home,
            'team1Full' => $match->home_full ?: $match->home,
            'team1Logo' => $this->absoluteLogo($match->home_logo),
            'team1Emblem' => (string) ($match->home_emblem ?? ''),
            'team2' => $match->away,
            'team2Full' => $match->away_full ?: $match->away,
            'team2Logo' => $this->absoluteLogo($match->away_logo),
            'team2Emblem' => (string) ($match->away_emblem ?? ''),
            'score' => $score,
            'overs' => (string) ($match->overs ?? ''),
            'crr' => (string) ($match->crr ?? ''),
            'status' => $match->score_text ?: $this->resultStatus($match),
            'isLive' => strtolower((string) $match->status) === 'live',
            // Over for good (a result, or abandoned). Not the same as "not live": a match
            // that hasn't started isn't live either, and its viewers must keep refreshing.
            'isFinished' => $match->scoringLocked(),
            // Which detail screen to open. MatchUiState.sport existed with the comment
            // "drives which scorer/view opens" but was never populated — so every match,
            // football included, rendered the cricket scorecard.
            'sport' => strtolower((string) ($match->sport ?: 'cricket')),
            // Football/badminton scoreline + timeline. Null for cricket, which keeps
            // its own per-ball payload below.
            'football' => strtolower((string) $match->sport) === 'football'
                ? app(\App\Services\MatchEventRecorder::class)->footballPayload($match)
                : null,
            // The rally / points board — volleyball, basketball, kabaddi, tennis, table
            // tennis. Null for cricket and football, which each have their own shape
            // above, so a client can switch on whichever one is present.
            'board' => app(\App\Services\MatchEventRecorder::class)->boardPayload($match),
            'formatLabel' => (string) ($match->competition ?? ''),
            // The ground it is played on (box cricket, matting, turf...), set at create time
            // under sport_state.format.ground. Blank when the creator never picked one.
            'groundLabel' => self::groundLabel($match),
            'venue' => (string) ($match->venue ?? ''),
            // When the match began. `scheduled_at` is the time the creator SET; it is null
            // for the many matches started on the spot, and there `created_at` is the honest
            // answer. The flag says which one this is so the client can label it "Starts" vs
            // "Started" rather than guessing, and neither is invented when both are absent.
            'startLabel' => $this->startLabel($match),
            'startIsScheduled' => $match->scheduled_at !== null,
            'venueBadge' => $this->venueBadge($match),
            'inningsLabel' => (string) ($match->status ?? ''),
            'battingTeam' => $battingTeam,
            // How many innings have begun (one 'start' action each) — lets the scorer know
            // whether the 2nd innings is already underway after a reload.
            'innings' => max(1, (int) DB::table('match_actions')
                ->where('match_id', $match->id)
                ->where('action_type', 'start')
                ->count()),
            'opponentScore' => $opponentScore,
            // The current innings' last batter is batting on alone ("last man stands"), so
            // a reopened scorer keeps one batter at the crease and the side out one later.
            'lastMan' => MatchesController::lastManStands($match, max(1, (int) DB::table('match_actions')
                ->where('match_id', $match->id)
                ->where('action_type', 'start')
                ->count())),
            'winProbTeam1' => isset($probability['home']) ? round(((float) $probability['home']) / 100.0, 4) : 0.5,
            'striker' => $striker['name'] ?? '',
            'strikerStats' => $striker ? "{$striker['runs']} ({$striker['balls']})" : '',
            'nonStriker' => $nonStriker['name'] ?? '',
            'nonStrikerStats' => $nonStriker ? "{$nonStriker['runs']} ({$nonStriker['balls']})" : '',
            'bowler' => $bowler['name'] ?? '',
            'bowlerStats' => $bowler ? trim(($bowler['figures'] ?? '') . ' (' . ($bowler['overs'] ?? '') . ')') : '',
            'thisOver' => $thisOver,
            // The scorer tapped BALL and the result is not in yet: viewers play the
            // delivery animation. Only while live — a finished match has no next ball.
            'ballInPlay' => strtolower((string) $match->status) === 'live'
                && \App\Support\BallInPlay::since($match->id) !== null,
            // What the scorer says is happening to it: in the air, catch dropped…
            'ballMoment' => strtolower((string) $match->status) === 'live'
                ? \App\Support\BallInPlay::moment($match->id) : null,
            'recentOvers' => $recentOvers,
            // Every over of the current innings, newest first, with who bowled it, who
            // faced it and the score when it ended — the app's "Recent overs" list.
            'overLog' => $this->overLog($commentary),
            'toss' => (string) ($match->decision ?? ''),
            // The Info tab's CREX-style history: each side's last five results, the two
            // sides' head to head, and a last-ten comparison. Read from finished public
            // cricket matches between the same team names; null when there is none.
            'matchup' => $this->matchup($match),
            // Full per-innings scorecards, replayed from the ball-by-ball log so the
            // scorecard tab shows EVERY innings, batter and bowler — not just the live two.
            'inningsCards' => $cards,
            // Ball-by-ball commentary feed (newest first), replayed from the log.
            'commentary' => $commentary,
            // Impact ranking (MVP tab) derived from the same replayed cards.
            'mvp' => $mvp = $this->buildMvp($match, $cards, $viewer),
            // Which side won: 1 = team1/home, 2 = team2/away, 0 = live, tied or unknown.
            // Same reading the XP ledger uses, so the MVP tab's Player of the Match always
            // comes from the side the ledger paid the win to.
            'winnerTeam' => match (\App\Services\Stats\MatchPlayerStatsCalculator::resultFor($match)) {
                'home' => 1,
                'away' => 2,
                default => 0,
            },
            // Milestones this match produced: career marks crossed (1,000 runs, 50 wickets,
            // 25 matches...) and the feats of the day (fifty, five-for). Finished matches only.
            'milestones' => $this->buildMilestones($match),
            // Badges the players unlocked with this match (the reward engine stamps each
            // unlock with the match that earned it). Finished matches only.
            // Ahead of them, the fun one-match tags ("Thirty Club!", "Net Ripper!") worked
            // out from the MVP figures — box cricket and normal grounds have their own sets.
            'badgesUnlocked' => array_slice(array_merge(
                $this->buildMatchTags($match, $mvp, $cards),
                $this->buildBadgesUnlocked($match),
            ), 0, 40),
            // Fan vote: viewers pick their own Player of the match after the match ends.
            // Null while live, or when switched off in /control.
            'fanVote' => \App\Services\Stats\MatchFanVote::summary($match, $viewer),
            // Likes on the award cards: any viewer can like every player once.
            'awardLikes' => \App\Services\Stats\MatchAwardLikes::summary($match, $viewer),
            // "Who will win?" on the Live tab: votes until the match ends, then the final split.
            'winPoll' => \App\Services\Stats\MatchWinPoll::summary($match, $viewer),
            // Current partnership + last wicket, derived from the live innings — real
            // values (no "0(0)" / "N/A" placeholders) or null when there's nothing yet.
            'partnership' => $partnership,
            'lastWicket' => $lastWicket,
        ];
    }

    /**
     * Replay the action log into a ball-by-ball commentary feed (newest delivery first).
     * Each entry carries the over marker, a human line, and the outcome flags the app
     * uses to colour the ball bubble.
     */
    /**
     * Public so the scoring path can ask for the same replay it would otherwise have to
     * reimplement: after a ball is recorded, MatchesController needs the line for THAT
     * delivery, and the crease it belongs to is only knowable by replaying the log.
     */
    public function commentaryFeed(LiveMatch $match): array
    {
        return $this->buildCommentary($match);
    }

    private function buildCommentary(LiveMatch $match): array
    {
        $actions = DB::table('match_actions')
            ->where('match_id', $match->id)
            ->orderBy('id', 'asc')
            ->get();

        $feed = [];
        $recentSpoken = []; // the last few ball lines, so the phrase bank doesn't repeat itself
        $inningsNo = 0;
        $battingName = '';
        $striker = '';
        $nonStriker = '';
        $bowler = '';
        $legalBalls = 0;
        $careerCache = []; // id -> real career line (looked up once per match build)
        $photoCache  = []; // id -> profile photo URL (same, one lookup per player)
        // The crease is tracked by NAME for the commentary text and by ID for the face —
        // a dismissal card needs the out batter's id to fetch their photo, and the id is
        // the only thing that survives two players sharing a name.
        $strikerId = null;
        $nonStrikerId = null;

        // Milestone tracking. Deliberately mirrors buildInningsCards' arithmetic EXACTLY —
        // striker is credited on every delivery except a wide, partnership takes runs plus
        // extras — because a "fifty" card that disagreed with the scorecard beside it would
        // be worse than no card at all.
        $bat = [];              // name => ['runs','balls','fours','sixes','mark']
        $pRuns = 0; $pBalls = 0; $pMark = 0;
        $teamRuns = 0; $wkts = 0;
        $inningsTotals = [];    // innings number => final runs, for the chase target
        $target = null;

        $ensure = static function (array &$bat, string $name): void {
            if ($name !== '' && ! isset($bat[$name])) {
                $bat[$name] = ['runs' => 0, 'balls' => 0, 'fours' => 0, 'sixes' => 0, 'mark' => 0];
            }
        };

        foreach ($actions as $act) {
            $type = (string) $act->action_type;
            $p = json_decode($act->payload, true) ?: [];

            if ($type === 'start') {
                $inningsNo++;
                $bt = (int) ($p['batting_team'] ?? 1);
                $battingName = (string) ($bt === 2 ? ($match->away_full ?: $match->away) : ($match->home_full ?: $match->home));
                $strikerId = $p['striker_id'] ?? null;
                $nonStrikerId = $p['non_striker_id'] ?? null;
                $striker = $this->resolvePlayerName($match, $strikerId);
                $nonStriker = $this->resolvePlayerName($match, $nonStrikerId);
                $bowler = $this->resolvePlayerName($match, $p['bowler_id'] ?? null);
                $legalBalls = 0;
                if ($inningsNo > 1) {
                    $inningsTotals[$inningsNo - 1] = $teamRuns;
                    $target = $teamRuns + 1;
                }
                $bat = []; $pRuns = 0; $pBalls = 0; $pMark = 0; $teamRuns = 0; $wkts = 0;
                $ensure($bat, $striker);
                $ensure($bat, $nonStriker);
                $feed[] = ['innings' => $inningsNo, 'over' => '', 'kind' => 'header',
                    'text' => "Innings $inningsNo — $battingName", 'label' => '', 'runs' => 0,
                    'wicket' => false, 'boundary' => false, 'battingName' => $battingName];
                // Opening pair: each opener is a "new batter" arriving at the crease.
                $feed[] = $this->batterInLine($inningsNo, '', $striker, $strikerId, $battingName, $careerCache, $photoCache);
                $feed[] = $this->batterInLine($inningsNo, '', $nonStriker, $nonStrikerId, $battingName, $careerCache, $photoCache);
                continue;
            }
            if ($type === 'change_bowler') {
                $bowler = $this->resolvePlayerName($match, $p['bowler_id'] ?? null);
                continue;
            }
            if ($type === 'swap_strike') {
                [$striker, $nonStriker] = [$nonStriker, $striker];
                [$strikerId, $nonStrikerId] = [$nonStrikerId, $strikerId];
                continue;
            }
            if ($type === 'change_batsman') {
                $name = $this->resolvePlayerName($match, $p['id'] ?? null);
                if (($p['role'] ?? 'striker') === 'striker') {
                    $striker = $name; $strikerId = $p['id'] ?? null;
                } else {
                    $nonStriker = $name; $nonStrikerId = $p['id'] ?? null;
                }
                continue;
            }

            $isLegal = true; $runsOffBat = 0; $extras = 0; $wicket = false;
            $label = ''; $outcome = '';
            switch ($type) {
                case 'runs':
                    $runsOffBat = (int) ($p['value'] ?? 0);
                    $label = (string) $runsOffBat;
                    $outcome = match ($runsOffBat) { 0 => 'no run', 1 => '1 run', 4 => 'FOUR', 6 => 'SIX', default => "$runsOffBat runs" };
                    break;
                case 'wide':   $isLegal = \App\Support\CricketRules::isLegal('wide', $p); $extras = (int) ($p['value'] ?? 1); $label = 'wd'; $wdRan = \App\Support\CricketRules::runsRun('wide', 0, $extras, $p); $outcome = 'wide' . ($wdRan > 0 ? " +" . $wdRan : ''); break;
                case 'noball': $isLegal = \App\Support\CricketRules::isLegal('noball', $p); $runsOffBat = (int) ($p['runs_off_bat'] ?? 0); $extras = \App\Support\CricketRules::penalty('noball', $p); $label = 'nb'; $outcome = 'no ball' . ($runsOffBat > 0 ? ", $runsOffBat run(s)" : ''); break;
                case 'bye':    $extras = (int) ($p['value'] ?? 1); $label = 'b'; $outcome = "$extras bye" . ($extras > 1 ? 's' : ''); break;
                case 'legbye': $extras = (int) ($p['value'] ?? 1); $label = 'lb'; $outcome = "$extras leg bye" . ($extras > 1 ? 's' : ''); break;
                case 'wicket':
                    $wicket = true; $label = 'W'; $this->matchForDismissals = $match;
                    $runsOffBat = \App\Support\CricketRules::wicketRuns($p);
                    $outcome = 'OUT! ' . $this->dismissalText($p, $bowler)
                        . ($runsOffBat > 0 ? ", $runsOffBat run" . ($runsOffBat > 1 ? 's' : '') . ' completed' : '');
                    break;
                default: continue 2;
            }

            // What the board has always shown, and what a written line is expanded FROM.
            $shorthand = trim(($bowler !== '' ? "$bowler to " : '') . ($striker !== '' ? "$striker, " : '') . $outcome);

            $overNo = intdiv($legalBalls, 6);
            $ballInOver = ($legalBalls % 6) + 1;
            $overMark = "$overNo.$ballInOver";
            // `out_role` names the end AFTER any crossing on the runs completed, so on an
            // odd number the batter named is the other one from the ball's striker.
            $outIsStriker = ! \App\Support\CricketRules::nonStrikerOut($p);
            if ($wicket && \App\Support\CricketRules::wicketRuns($p) % 2 === 1) {
                $outIsStriker = ! $outIsStriker;
            }
            $outBatter = $outIsStriker ? $striker : $nonStriker;
            $outBatterId = $outIsStriker ? $strikerId : $nonStrikerId;

            // The commentator's sentence, from the /control phrase bank (no AI). The shorthand
            // still rides along below, so a client that wants the terse feed never re-derives it.
            $fielderName = '';
            if ($wicket && ! empty($p['fielder_id'])) {
                $fielderName = $this->resolvePlayerName($match, $p['fielder_id']);
            }
            $spoken = \App\Services\TemplateCommentary::choose($shorthand, [
                'type' => $type,
                'runs' => $runsOffBat,
                'extras' => $extras,
                'how' => $wicket ? \App\Support\CricketRules::dismissal($p) : '',
                'batter' => $wicket ? $outBatter : $striker,
                'bowler' => $bowler,
                'fielder' => $fielderName,
                'team' => $battingName,
                'seed' => (int) $act->id,
            ], $recentSpoken);
            $recentSpoken[] = $spoken;
            if (count($recentSpoken) > 4) {
                array_shift($recentSpoken);
            }

            $feed[] = [
                'innings'  => $inningsNo,
                'over'     => $overMark,
                'kind'     => 'ball',
                'text'      => $spoken,
                'shorthand' => $shorthand,
                'actionId'  => (int) $act->id,
                // The parts, separately. The collapsed shorthand is ambiguous when a name
                // is missing ("kishore to no run" reads as a batter called "no run"), so
                // anything WRITING from these facts must get them labelled, not parsed.
                'bowler'    => $bowler,
                'striker'   => $striker,
                'outcome'   => $outcome,
                'label'    => $label,
                'runs'     => $runsOffBat + $extras,
                // The batter's share of `runs`, for the player sheet's Batting tab.
                'batRuns'  => $runsOffBat,
                'wicket'   => $wicket,
                'boundary' => ($type === 'runs' && ($runsOffBat === 4 || $runsOffBat === 6)),
                'battingName' => $battingName,
                // The out batter's identity + real face travel with the wicket so the app
                // can put the player, not a monogram, on the dismissal card. Resolved only
                // on wickets — no other ball renders a card to hang a photo on.
                'playerId' => $wicket ? (string) ($outBatterId ?? '') : '',
                'photo'    => $wicket ? $this->avatarFor($outBatterId, $photoCache) : null,
            ];

            if ($isLegal) {
                $legalBalls++;
            }

            // ── Running figures, same rules as the scorecard ──
            $total = $runsOffBat + $extras;
            $teamRuns += $total;
            $pRuns += $total;
            if ($isLegal) {
                $pBalls++;
            }
            if ($wicket) {
                $wkts++;
            }
            $ensure($bat, $striker);
            if ($striker !== '' && $type !== 'wide' && isset($bat[$striker])) {
                $bat[$striker]['runs'] += $runsOffBat;
                $bat[$striker]['balls'] += 1;
                if ($type === 'runs' && $runsOffBat === 4) $bat[$striker]['fours'] += 1;
                if ($type === 'runs' && $runsOffBat === 6) $bat[$striker]['sixes'] += 1;
            }

            // ── Milestones ──
            // A batter's fifty, hundred, and every fifty after. `mark` remembers the last
            // one announced so a player cannot be congratulated twice for the same fifty
            // when the feed is rebuilt, and cannot skip one by hitting a six through it.
            if ($striker !== '' && isset($bat[$striker])) {
                $b = $bat[$striker];
                $reached = intdiv($b['runs'], 50) * 50;
                if ($reached >= 50 && $reached > $b['mark']) {
                    $bat[$striker]['mark'] = $reached;
                    $shots = [];
                    if ($b['fours'] > 0) $shots[] = $b['fours'] . 'x4';
                    if ($b['sixes'] > 0) $shots[] = $b['sixes'] . 'x6';
                    $feed[] = [
                        'innings' => $inningsNo, 'over' => $overMark, 'kind' => 'milestone',
                        'milestoneKind' => $reached >= 100 ? 'century' : 'fifty',
                        'text' => $striker . ($reached >= 100
                            ? ($reached > 100 ? " moves to $reached" : ' brings up a HUNDRED')
                            : ($reached > 50 ? " moves to $reached" : ' brings up a FIFTY')),
                        'detail' => trim($b['runs'] . ' off ' . $b['balls']
                            . ($shots ? '  ·  ' . implode('  ·  ', $shots) : '')),
                        'label' => (string) $reached,
                        'runs' => 0, 'wicket' => false, 'boundary' => false,
                        'battingName' => $battingName,
                        'playerId' => (string) ($strikerId ?? ''),
                        'photo' => $this->avatarFor($strikerId, $photoCache),
                    ];
                }
            }

            // A fifty stand. Announced on the partnership, not on either batter, because a
            // stand belongs to the pair — and it is dropped the moment a wicket falls.
            $pReached = intdiv($pRuns, 50) * 50;
            if (! $wicket && $pReached >= 50 && $pReached > $pMark) {
                $pMark = $pReached;
                $pair = array_values(array_filter([$striker, $nonStriker]));
                $feed[] = [
                    'innings' => $inningsNo, 'over' => $overMark, 'kind' => 'milestone',
                    'milestoneKind' => 'partnership',
                    'text' => ($pair ? implode(' & ', $pair) . ' — ' : '') . "$pReached partnership",
                    'detail' => $pRuns . ' runs off ' . $pBalls . ' balls, unbroken',
                    'label' => (string) $pReached,
                    'runs' => 0, 'wicket' => false, 'boundary' => false,
                    'battingName' => $battingName, 'playerId' => '', 'photo' => null,
                ];
            }

            // The chase settled. Only in the second innings, and only once.
            if ($target !== null && $teamRuns >= $target) {
                $feed[] = [
                    'innings' => $inningsNo, 'over' => $overMark, 'kind' => 'milestone',
                    'milestoneKind' => 'target',
                    'text' => "$battingName win the chase",
                    'detail' => "Target $target reached in $overMark overs",
                    'label' => 'WON',
                    'runs' => 0, 'wicket' => false, 'boundary' => false,
                    'battingName' => $battingName, 'playerId' => '', 'photo' => null,
                ];
                $target = null;
            }

            // Partnership is broken by the wicket, not by the runs.
            if ($wicket) {
                $pRuns = 0; $pBalls = 0; $pMark = 0;
            }

            // Strike rotation (so the next line names the right batter).
            $runsToSwap = \App\Support\CricketRules::runsRun($type, $runsOffBat, $extras, $p);
            if ($runsToSwap % 2 === 1) {
                [$striker, $nonStriker] = [$nonStriker, $striker];
                [$strikerId, $nonStrikerId] = [$nonStrikerId, $strikerId];
            }
            if ($wicket) {
                $newId = $p['new_batsman_id'] ?? null;
                if (\App\Support\CricketRules::nonStrikerOut($p)) {
                    $nonStrikerId = $newId;
                    $nonStriker = $this->resolvePlayerName($match, $newId);
                } else {
                    $strikerId = $newId;
                    $striker = $this->resolvePlayerName($match, $newId);
                }
                // The incoming batter walks in — emit their "new batter" card at this over.
                $inName = $this->resolvePlayerName($match, $newId);
                // Last man stands: the survivor bats on, nobody walks in.
                if ($inName !== '' && ! \App\Support\CricketRules::lastMan($p)) {
                    $feed[] = $this->batterInLine($inningsNo, $overMark, $inName, $newId, $battingName, $careerCache, $photoCache);
                }
            }
            if ($isLegal && $legalBalls % 6 === 0) {
                [$striker, $nonStriker] = [$nonStriker, $striker];
                [$strikerId, $nonStrikerId] = [$nonStrikerId, $strikerId];
            }
        }

        return array_reverse($feed);
    }

    /**
     * Build a "new batter" feed entry. Carries the batter's real career line (or null when
     * they're a guest / have no completed matches yet) so the app can show RUNS/BALLS/AVG.
     */
    private function batterInLine(int $inningsNo, string $over, string $name, $id, string $battingName, array &$cache, array &$photoCache): array
    {
        return [
            'innings'     => $inningsNo,
            'over'        => $over,
            'kind'        => 'batter_in',
            'text'        => $name,
            'label'       => '',
            'runs'        => 0,
            'wicket'      => false,
            'boundary'    => false,
            'battingName' => $battingName,
            'playerId'    => (string) ($id ?? ''),
            'photo'       => $this->avatarFor($id, $photoCache),
            'career'      => $this->careerFor($id, $cache),
        ];
    }

    /**
     * Squad entries with a `photo` added wherever the member is a real, non-guest account.
     *
     * Deliberately ADDITIVE: the stored shape ({id, name}) is passed through untouched and
     * a key is appended, so nothing that already reads these arrays can break. Resolution
     * is by the squad's own id - never by name, because a name match deciding whose face
     * appears next to "select new batsman" is exactly the kind of guess that puts the wrong
     * person on screen.
     *
     * @param  array<int,mixed> $squad
     * @return array<int,mixed>
     */
    private function squadWithPhotos(array $squad, string $sport = 'cricket'): array
    {
        $cache = [];

        // One lookup for the whole squad's blue ticks rather than one per member. Verified
        // is admin-granted and rare, so the map is almost always tiny.
        $ids = [];
        foreach ($squad as $member) {
            $id = is_array($member) ? trim((string) ($member['id'] ?? '')) : '';
            if ($id !== '' && strtolower($id) !== 'null') {
                $ids[] = $id;
            }
        }
        $users = $ids === []
            ? collect()
            : User::whereIn('player_id', $ids)
                ->where('is_guest', false)
                ->get()
                ->keyBy('player_id');

        // Pro / Hero ring on the player's face — the same rule as the profile's
        // member_badge: the plan code only while that plan includes the badge.
        $entitlements = app(MemberEntitlements::class);
        $badges = $users->map(fn (User $u) => $entitlements->allows($u, MemberFeature::PROFILE_MEMBER_BADGE)
            ? $entitlements->for($u)->plan->code
            : null);

        // Career strike rates for the scorecard's "Yet to bat" grid, in one lookup. The same
        // record, by the same id, as the profile's Career and the "new batter" card.
        $strikeRates = $sport === 'cricket' && $ids !== []
            ? \App\Models\PlayerCareerBatting::whereIn('player_id', $ids)
                ->get()
                ->mapWithKeys(fn ($row) => [$row->player_id => $row->strikeRate()])
            : collect();

        return array_map(function ($member) use (&$cache, $users, $badges, $strikeRates, $sport) {
            if (! is_array($member)) {
                return $member;
            }
            $id = trim((string) ($member['id'] ?? ''));
            $real = $id !== '' && strtolower($id) !== 'null';
            $member['photo'] = $real ? (string) ($this->avatarFor($id, $cache) ?? '') : '';
            $member['is_verified'] = $real && (bool) ($users[$id]->is_verified ?? false);
            $member['member_badge'] = $real ? ($badges[$id] ?? null) : null;
            // Their AI player avatar (made once from a face photo), for the live board.
            $member['player_avatar'] = $real ? (string) ($users[$id]->player_avatar ?? '') : '';
            // The same avatar without its background (made beside it), for the live board.
            $member['player_avatar_cut'] = $member['player_avatar'] !== '' ? AvatarCutout::existing($member['player_avatar']) : '';
            // What they play, from their own profile ("Batter · RH bat"), for the Squads tab.
            $member['role'] = $real && isset($users[$id]) ? self::playingRole($users[$id], $sport) : '';
            // Career strike rate; null for typed names and anyone with no career balls faced.
            $member['bat_sr'] = $real ? ($strikeRates[$id] ?? null) : null;

            return $member;
        }, $squad);
    }

    /**
     * What a finished match should SAY.
     *
     * Cricket rewrites `status` on completion with a real result ("babu won by 3
     * wickets"), but every other sport was left holding the literal word "Completed" - so
     * a badminton card that knew it was 1-0 still refused to say who had won.
     *
     * Deliberately scoped to NON-cricket. Cricket's margin is runs or wickets depending on
     * which side batted second, and "BAB won 25-22" is not a thing anyone says about a
     * cricket match; a wrong result line is worse than a dull one, so cricket keeps
     * whatever it already wrote.
     *
     * Anything that is not a bare "completed" passes straight through - that covers Live,
     * Scheduled, and every result string already stored.
     */
    private function resultStatus(LiveMatch $m): string
    {
        $status = trim((string) ($m->status ?? ''));
        if (strtolower($status) !== 'completed') {
            return $status;
        }
        if (strtolower((string) ($m->sport ?: 'cricket')) === 'cricket') {
            return $status;
        }

        $h = (int) ($m->home_score ?? 0);
        $a = (int) ($m->away_score ?? 0);
        // Nothing was ever scored - there is no result to report, only an end.
        if ($h === 0 && $a === 0) {
            return $status;
        }
        if ($h === $a) {
            return "Match tied $h-$a";
        }

        return $h > $a
            ? trim((string) $m->home) . " won $h-$a"
            : trim((string) $m->away) . " won $a-$h";
    }

    /**
     * Insights for one match: the derived figures, plus a written read when there is one.
     */
    /**
     * GET /api/live-matches/{id}/player-stats — every player's figures in this match, for any
     * sport: computed from the live log while the match is on, read from storage once it has
     * finished. Same visibility as the detail.
     */
    public function playerStats(Request $request, string $id): JsonResponse
    {
        $match = LiveMatch::query()->find($id);
        $viewer = $request->attributes->get('auth_user');
        if ($match === null || ! $match->isVisibleTo($viewer instanceof User ? $viewer : null)) {
            return response()->json(['error' => 'Match not found'], 404);
        }

        return response()->json([
            'matchId' => (string) $match->id,
            'sport' => strtolower((string) ($match->sport ?: 'cricket')),
            'finished' => $match->isFinished(),
            'players' => app(\App\Services\Stats\MatchPlayerStatsService::class)->forMatch($match),
        ]);
    }

    public function insights(Request $request, string $id): JsonResponse
    {
        $match = LiveMatch::query()->find($id);
        if ($match === null) {
            return response()->json(['error' => 'Match not found'], 404);
        }
        // Same gate as the detail: insights name players, so a private match's insights
        // must not be reachable by guessing its id either.
        $viewer = $request->attributes->get('auth_user');
        if (! $match->isVisibleTo($viewer instanceof User ? $viewer : null)) {
            return response()->json(['error' => 'Match not found'], 404);
        }

        // Advanced insights are a member plan feature, per sport. Checked AFTER visibility
        // (a hidden match stays a 404, never a paywall that confirms it exists) and BEFORE
        // anything is built — no replay, no Gemini call, no after-response AI job runs for a
        // viewer who isn't entitled. Throws EntitlementDenied (403).
        try {
            app(\App\Services\Membership\SportInsightsAccess::class)
                ->authorizeMatch($viewer instanceof User ? $viewer : null, $match);
        } catch (\App\Services\Membership\EntitlementDenied $denied) {
            // Still a 403 — an older app keeps the plain lock card it knows — but the body
            // now carries a PREVIEW, so a newer one can show the tab's own figures blurred
            // behind the lock instead of a card claiming there is something here. The
            // preview is the ball-log replay only, the same arithmetic as the scorecard:
            // the written read is what the plan actually pays for, and no model is called
            // and no after-response job queued for a viewer who is not entitled.
            return response()->json($denied->toArray() + ['preview' => $this->insightsPreview($match)], 403);
        }

        // Every other sport reads its own event log through its own builder — goals and
        // assists, threes and free throws, raid and tackle points, set points saved.
        if (strtolower((string) ($match->sport ?: 'cricket')) !== 'cricket') {
            return response()->json(app(\App\Services\Insights\SportInsights::class)->for($match));
        }

        $service = app(CricketInsights::class);
        $facts = $service->facts($match);
        $live = strtolower((string) $match->status) === 'live';

        $analysis = $service->analysis($match, $facts, allowWrite: ! $live);
        if ($live && $service->isConfigured()) {
            dispatch(function () use ($match, $facts, $service): void {
                $service->analysis($match->fresh() ?? $match, $facts, allowWrite: true);
            })->afterResponse();
        }

        // One verified line per innings, at the top of the tab. Null whenever Gemini is
        // unreachable or said a number we never sent it — the app carries its own
        // rule-based sentence for exactly that case, so a null costs nothing.
        $headliner = app(\App\Services\InningsHeadline::class);
        $innings = array_map(function (array $inn) use ($match, $headliner): array {
            $inn['headline'] = $headliner->for((int) $match->id, $inn);

            return $inn;
        }, $facts['innings']);

        return response()->json([
            'matchId' => (string) $match->id,
            'innings' => $innings,
            'balls' => $facts['totalBalls'],
            'analysis' => $analysis,
            'analysisAt' => $match->insights_at?->toIso8601String(),
        ]);
    }

    /**
     * The blurred-out teaser behind an insights paywall: the figures, never the prose.
     *
     * @return array<string, mixed>
     */
    private function insightsPreview(LiveMatch $match): array
    {
        try {
            if (strtolower((string) ($match->sport ?: 'cricket')) !== 'cricket') {
                return app(\App\Services\Insights\SportInsights::class)->for($match);
            }

            $facts = app(CricketInsights::class)->facts($match);
            // `headline` and `analysis` are the model's words — they are the feature, so
            // they are not in the preview at any blur radius.
            $innings = array_map(static function (array $inn): array {
                unset($inn['headline']);

                return $inn;
            }, $facts['innings'] ?? []);

            return [
                'matchId' => (string) $match->id,
                'innings' => $innings,
                'balls' => $facts['totalBalls'] ?? 0,
            ];
        } catch (\Throwable $e) {
            // A preview is a nicety; never let it turn a paywall into a 500.
            return [];
        }
    }

    /**
     * History for the Info tab, matched on team name (full name, else the short code),
     * case-insensitively — teams here are typed per match, not stored entities, so a name
     * is the only key there is. Only finished, public, unhidden cricket matches count,
     * and only ones that ended before this one did. Null when neither side has any.
     */
    private function matchup(LiveMatch $match): ?array
    {
        if (strtolower((string) ($match->sport ?: 'cricket')) !== 'cricket') {
            return null;
        }
        $key = fn ($full, $code): string => mb_strtolower(trim((string) ($full ?: $code)));
        $a = $key($match->home_full, $match->home);
        $b = $key($match->away_full, $match->away);
        if ($a === '' || $b === '' || $a === $b) {
            return null;
        }

        $homeKey = "LOWER(TRIM(COALESCE(NULLIF(home_full, ''), home)))";
        $awayKey = "LOWER(TRIM(COALESCE(NULLIF(away_full, ''), away)))";
        $pool = LiveMatch::query()
            ->where('id', '!=', $match->id)
            ->whereNotNull('completed_at')
            ->when($match->completed_at, fn ($q) => $q->where('completed_at', '<', $match->completed_at))
            ->where('is_private', false)
            ->whereNull('hidden_at')
            ->where(fn ($q) => $q->whereNull('sport')->orWhere('sport', '')->orWhere('sport', 'cricket'))
            ->where(function ($q) use ($a, $b, $homeKey, $awayKey) {
                foreach ([$a, $b] as $n) {
                    $q->orWhereRaw("$homeKey = ?", [$n])->orWhereRaw("$awayKey = ?", [$n]);
                }
            })
            ->orderByDesc('completed_at')
            ->limit(120)
            ->get();

        // One finished match, read from one side's point of view.
        $read = function (LiveMatch $m) use ($key): array {
            $overSummary = is_array($m->over_summary) ? $m->over_summary : [];
            $batting = 1;
            for ($i = count($overSummary) - 1; $i >= 0; $i--) {
                $tag = $overSummary[$i]['batting'] ?? null;
                if ($tag !== null && $tag !== '') {
                    $batting = ($tag === $m->away || $tag === 'away') ? 2 : 1;
                    break;
                }
            }
            $text = (string) ($m->score_text ?: '');
            $home = ($batting === 1 && $text !== '') ? $text : (string) ((int) $m->home_score);
            $away = ($batting === 2 && $text !== '') ? $text : (string) ((int) $m->away_score);

            return [
                'm' => $m,
                'homeKey' => $key($m->home_full, $m->home),
                'awayKey' => $key($m->away_full, $m->away),
                'home' => $home,
                'away' => $away,
                'result' => \App\Services\Stats\MatchPlayerStatsCalculator::resultFor($m),
            ];
        };
        $rows = $pool->map($read);

        $sideOf = fn (array $r, string $team): ?string => $r['homeKey'] === $team ? 'home' : ($r['awayKey'] === $team ? 'away' : null);
        $outcome = function (array $r, string $side): string {
            // resultFor() folds "no result" in with ties; the chip should not call it a tie.
            if (str_contains(strtolower((string) $r['m']->status), 'no result')) {
                return '-';
            }

            return match ($r['result']) {
                'draw' => 'T',
                null => '-',
                $side => 'W',
                default => 'L',
            };
        };
        $runs = fn (string $score): int => (int) preg_replace('/\D.*$/', '', $score);

        $card = function (array $r) {
            $m = $r['m'];
            $at = $m->completed_at ?: $m->created_at;

            return [
                'id' => (string) $m->id,
                'title' => trim(((string) ($m->competition ?? '')).($at ? ' on '.\Illuminate\Support\Carbon::parse($at)->timezone(config('app.timezone'))->format('d M') : '')),
                'team1' => (string) ($m->home_full ?: $m->home),
                'team1Code' => (string) $m->home,
                // An uploaded crest, else the default emblem the creator picked (action1..4).
                'team1Logo' => $this->absoluteLogo($m->home_logo) ?: (string) ($m->home_emblem ?? ''),
                'score1' => $r['home'],
                'team2' => (string) ($m->away_full ?: $m->away),
                'team2Code' => (string) $m->away,
                // An uploaded crest, else the default emblem the creator picked (action1..4).
                'team2Logo' => $this->absoluteLogo($m->away_logo) ?: (string) ($m->away_emblem ?? ''),
                'score2' => $r['away'],
                'winner' => match ($r['result']) { 'home' => 1, 'away' => 2, default => 0 },
                'result' => $this->resultStatus($m),
            ];
        };

        $teams = [];
        foreach ([$a, $b] as $team) {
            $mine = $rows->filter(fn ($r) => $sideOf($r, $team) !== null)->values();
            $last10 = $mine->take(10);
            // A bare "0" is a side that never batted (the match ended first), not a score.
            $scores = $last10->map(fn ($r) => $sideOf($r, $team) === 'home' ? $r['home'] : $r['away'])
                ->reject(fn (string $s) => trim($s) === '0' || trim($s) === '')
                ->map($runs)->values();
            $wins = $last10->filter(fn ($r) => $outcome($r, $sideOf($r, $team)) === 'W')->count();
            $teams[] = [
                // Newest first, like CREX's chips.
                'form' => $mine->take(5)->map(fn ($r) => [
                    'id' => (string) $r['m']->id,
                    'r' => $outcome($r, $sideOf($r, $team)),
                ])->values()->all(),
                'compare' => $last10->isEmpty() ? null : [
                    'played' => $last10->count(),
                    'winPct' => (int) round($wins * 100 / $last10->count()),
                    'avg' => $scores->isEmpty() ? null : (int) round($scores->avg()),
                    'high' => $scores->isEmpty() ? null : (int) $scores->max(),
                    'low' => $scores->isEmpty() ? null : (int) $scores->min(),
                ],
            ];
        }

        $h2h = $rows->filter(fn ($r) => ($r['homeKey'] === $a && $r['awayKey'] === $b) || ($r['homeKey'] === $b && $r['awayKey'] === $a))->take(10)->values();
        $winsA = $h2h->filter(fn ($r) => $outcome($r, $sideOf($r, $a)) === 'W')->count();
        $winsB = $h2h->filter(fn ($r) => $outcome($r, $sideOf($r, $b)) === 'W')->count();

        if ($teams[0]['form'] === [] && $teams[1]['form'] === []) {
            return null;
        }

        return [
            'teams' => $teams,
            'h2h' => [
                'played' => $h2h->count(),
                'wins' => [$winsA, $winsB],
                'matches' => $h2h->take(5)->map($card)->values()->all(),
            ],
        ];
    }

    /** "21 Aug 2026, 5:15 PM" for the start of a match, or '' when nothing is recorded. */
    private function startLabel(LiveMatch $match): string
    {
        $at = $match->scheduled_at ?: $match->created_at;
        if (! $at) {
            return '';
        }

        try {
            return \Illuminate\Support\Carbon::parse($at)
                ->timezone(config('app.timezone'))
                ->format('j M Y, g:i A');
        } catch (\Throwable $e) {
            return '';
        }
    }

    /**
     * A player's real profile photo for a player id, memoised per match build. Null for
     * guests, unregistered names, and anyone who simply hasn't uploaded one — the app
     * falls back to initials rather than a stock silhouette.
     */
    private function avatarFor($id, array &$cache): ?string
    {
        $key = trim((string) ($id ?? ''));
        if ($key === '' || strtolower($key) === 'null') {
            return null;
        }
        if (array_key_exists($key, $cache)) {
            return $cache[$key];
        }
        $raw = \App\Models\User::where('player_id', $key)->value('avatar');
        return $cache[$key] = \App\Support\MediaUrl::resolve($raw !== null ? (string) $raw : null);
    }

    /** Real career batting for a player id, memoised per match build. Null if none/guest. */
    private function careerFor($id, array &$cache): ?array
    {
        $key = trim((string) ($id ?? ''));
        if ($key === '' || strtolower($key) === 'null') {
            return null;
        }
        if (array_key_exists($key, $cache)) {
            return $cache[$key];
        }
        $row = \App\Models\PlayerCareerBatting::where('player_id', $key)->first();
        $cache[$key] = $row ? [
            'innings'   => (int) $row->innings,
            'runs'      => (int) $row->runs,
            'balls'     => (int) $row->balls,
            'highScore' => (int) $row->high_score,
            'avg'       => $row->average(),     // float | null
            'sr'        => $row->strikeRate(),  // float | null
        ] : null;
        return $cache[$key];
    }

    /** The per-innings scorecards, for code outside this controller (tournament tables). */
    public function inningsCardsFor(LiveMatch $match): array
    {
        return $this->buildInningsCards($match);
    }

    /**
     * Replay the ball-by-ball action log into complete per-innings scorecards.
     * The live match row only keeps the current crease + bowler, so the full card
     * (all batters, all bowlers, extras, fall of wickets) is rebuilt here from
     * `match_actions`, which retains the entire history.
     */
    private function buildInningsCards(LiveMatch $match): array
    {
        $this->matchForDismissals = $match;
        $actions = DB::table('match_actions')
            ->where('match_id', $match->id)
            ->orderBy('id', 'asc')
            ->get();

        $cards = [];
        $cur = null;       // working innings
        $finalize = function () use (&$cards, &$cur) {
            if ($cur === null) {
                return;
            }
            $extrasTotal = $cur['extras']['wd'] + $cur['extras']['nb'] + $cur['extras']['b'] + $cur['extras']['lb'];
            $overs = intdiv($cur['legalBalls'], 6) . '.' . ($cur['legalBalls'] % 6);
            $rr = $cur['legalBalls'] > 0 ? sprintf('%.2f', $cur['runs'] / ($cur['legalBalls'] / 6.0)) : '0.00';
            $cards[] = [
                'number'       => $cur['number'],
                'battingTeam'  => $cur['battingTeam'],
                'battingName'  => $cur['battingName'],
                'runs'         => $cur['runs'],
                'wickets'      => $cur['wickets'],
                'overs'        => $overs,
                'runRate'      => $rr,
                'extras'       => ['total' => $extrasTotal] + $cur['extras'],
                'batters'      => array_values($cur['batters']),
                'bowlers'      => array_values($cur['bowlers']),
                'fow'          => $cur['fow'],
                // Catches, stumpings and run-outs by the fielding side, when the scorer
                // named who took them. Feeds the MVP figures and the catch match tags.
                'fielding'     => array_values($cur['fielding'] ?? []),
                'partnershipRuns'  => $cur['pRuns'],
                'partnershipBalls' => $cur['pBalls'],
            ];
            $cur = null;
        };

        $ensureBatter = function (&$cur, string $name) {
            if ($name === '') {
                return;
            }
            if (!isset($cur['batters'][$name])) {
                $cur['batters'][$name] = [
                    'name' => $name, 'runs' => 0, 'balls' => 0, 'fours' => 0,
                    // After the highest order, not the count: a replaced batter can leave
                    // the card (below), and the count would then hand out a taken number.
                    'sixes' => 0, 'out' => false, 'dismissal' => 'not out',
                    'order' => max([0, ...array_column($cur['batters'], 'order')]) + 1,
                ];
            }
        };
        $ensureBowler = function (&$cur, string $name) {
            if ($name === '') {
                return;
            }
            if (!isset($cur['bowlers'][$name])) {
                $cur['bowlers'][$name] = [
                    'name' => $name, 'balls' => 0, 'runs' => 0, 'wickets' => 0,
                    'maidens' => 0, 'order' => count($cur['bowlers']) + 1,
                ];
            }
        };

        foreach ($actions as $act) {
            $type = (string) $act->action_type;
            $p = json_decode($act->payload, true) ?: [];

            if ($type === 'start') {
                $finalize();
                $battingTeam = (int) ($p['batting_team'] ?? 1);
                $battingName = $battingTeam === 2
                    ? ($match->away_full ?: $match->away)
                    : ($match->home_full ?: $match->home);
                $cur = [
                    'number' => count($cards) + 1,
                    'battingTeam' => $battingTeam,
                    'battingName' => (string) $battingName,
                    'runs' => 0, 'wickets' => 0, 'legalBalls' => 0,
                    'extras' => ['wd' => 0, 'nb' => 0, 'b' => 0, 'lb' => 0],
                    'batters' => [], 'bowlers' => [], 'fow' => [], 'fielding' => [],
                    'striker' => $this->resolvePlayerName($match, $p['striker_id'] ?? null),
                    'nonStriker' => $this->resolvePlayerName($match, $p['non_striker_id'] ?? null),
                    'bowler' => $this->resolvePlayerName($match, $p['bowler_id'] ?? null),
                    'overRuns' => 0,
                    // Current (unbroken) partnership — reset on each wicket.
                    'pRuns' => 0, 'pBalls' => 0,
                ];
                $ensureBatter($cur, $cur['striker']);
                $ensureBatter($cur, $cur['nonStriker']);
                $ensureBowler($cur, $cur['bowler']);
                continue;
            }

            if ($cur === null) {
                continue;
            }

            if ($type === 'change_bowler') {
                $cur['bowler'] = $this->resolvePlayerName($match, $p['bowler_id'] ?? null);
                $ensureBowler($cur, $cur['bowler']);
                continue;
            }
            if ($type === 'swap_strike') {
                [$cur['striker'], $cur['nonStriker']] = [$cur['nonStriker'], $cur['striker']];
                continue;
            }
            if ($type === 'change_batsman') {
                $name = $this->resolvePlayerName($match, $p['id'] ?? null);
                // The batter leaving the crease. One who never faced a ball (the wrong
                // opener picked) never batted: off the card, back to "did not bat" -
                // not "not out 0 (0)" for someone who was never in. One who had batted
                // walked off unbeaten: retired, not still at the crease.
                $role = ($p['role'] ?? 'striker') === 'striker' ? 'striker' : 'nonStriker';
                $old = (string) ($cur[$role] ?? '');
                $otherEnd = $role === 'striker' ? ($cur['nonStriker'] ?? '') : ($cur['striker'] ?? '');
                if ($old !== '' && $old !== $name && $old !== $otherEnd && isset($cur['batters'][$old])
                    && ! $cur['batters'][$old]['out']) {
                    if ((int) $cur['batters'][$old]['balls'] === 0 && (int) $cur['batters'][$old]['runs'] === 0) {
                        unset($cur['batters'][$old]);
                    } else {
                        $cur['batters'][$old]['dismissal'] = 'retired';
                    }
                }
                if (($p['role'] ?? 'striker') === 'striker') {
                    $cur['striker'] = $name;
                } else {
                    $cur['nonStriker'] = $name;
                }
                $ensureBatter($cur, $name);
                continue;
            }

            // ── A delivery ──
            $isLegal = true;
            $runsOffBat = 0;
            $extras = 0;
            $wicket = false;
            switch ($type) {
                case 'runs':   $runsOffBat = (int) ($p['value'] ?? 0); break;
                case 'wide':   $isLegal = \App\Support\CricketRules::isLegal('wide', $p); $extras = (int) ($p['value'] ?? 1); $cur['extras']['wd'] += $extras; break;
                case 'noball': $isLegal = \App\Support\CricketRules::isLegal('noball', $p); $runsOffBat = (int) ($p['runs_off_bat'] ?? 0); $extras = \App\Support\CricketRules::penalty('noball', $p); $cur['extras']['nb'] += $extras; break;
                case 'bye':    $extras = (int) ($p['value'] ?? 1); $cur['extras']['b'] += $extras; break;
                case 'legbye': $extras = (int) ($p['value'] ?? 1); $cur['extras']['lb'] += $extras; break;
                case 'wicket': $wicket = true; $runsOffBat = \App\Support\CricketRules::wicketRuns($p); break;
                default: continue 2;
            }
            $total = $runsOffBat + $extras;
            $cur['runs'] += $total;
            $cur['pRuns'] += $total;
            if ($isLegal) {
                $cur['pBalls'] += 1;
            }

            // Start of a new over → reset the bowler's running over tally (for maidens).
            if ($isLegal && $cur['legalBalls'] % 6 === 0) {
                $cur['overRuns'] = 0;
            }

            // Striker: faces the ball (except a wide); byes/legbyes add no batting runs.
            $sName = $cur['striker'];
            if ($sName !== '' && isset($cur['batters'][$sName]) && $type !== 'wide') {
                $cur['batters'][$sName]['runs'] += $runsOffBat;
                $cur['batters'][$sName]['balls'] += 1;
                if ($type === 'runs' && $runsOffBat === 4) $cur['batters'][$sName]['fours'] += 1;
                if ($type === 'runs' && $runsOffBat === 6) $cur['batters'][$sName]['sixes'] += 1;
            }

            // Bowler: charged everything except byes/legbyes; counts legal balls; maidens.
            $bName = $cur['bowler'];
            if ($bName !== '' && isset($cur['bowlers'][$bName])) {
                if ($type !== 'bye' && $type !== 'legbye') {
                    $cur['bowlers'][$bName]['runs'] += $total;
                    $cur['overRuns'] += $total;
                }
                if ($isLegal) {
                    $cur['bowlers'][$bName]['balls'] += 1;
                }
                if ($wicket && \App\Support\CricketRules::bowlerCredited($p)) {
                    $cur['bowlers'][$bName]['wickets'] += 1;
                }
            }

            if ($isLegal) {
                $cur['legalBalls'] += 1;
            }

            // Strike rotation on odd runs (byes/legbyes swap on their run count too).
            $runsToSwap = \App\Support\CricketRules::runsRun($type, $runsOffBat, $extras, $p);
            if ($runsToSwap % 2 === 1) {
                [$cur['striker'], $cur['nonStriker']] = [$cur['nonStriker'], $cur['striker']];
            }

            if ($wicket) {
                $countsAsWicket = \App\Support\CricketRules::countsAsWicket($p);
                if ($countsAsWicket) {
                    $cur['wickets'] += 1;
                }
                $nonStrikerOut = \App\Support\CricketRules::nonStrikerOut($p);
                $outName = $nonStrikerOut ? $cur['nonStriker'] : $cur['striker'];
                if ($outName !== '' && isset($cur['batters'][$outName])) {
                    // Retired hurt is not out — the batter can come back and carries on.
                    $cur['batters'][$outName]['out'] = $countsAsWicket;
                    $cur['batters'][$outName]['dismissal'] = $this->dismissalText($p, $bName);
                }
                // Who took it, when the scorer said: a catch, a stumping or a run-out.
                $how = \App\Support\CricketRules::dismissal($p);
                $field = match ($how) {
                    'caught' => 'catches', 'stumped' => 'stumpings', 'runout' => 'runOuts', default => null,
                };
                $fielderName = $field !== null ? $this->resolvePlayerName($match, $p['fielder_id'] ?? null) : '';
                if ($field !== null && $fielderName !== '') {
                    $cur['fielding'][$fielderName] ??= ['name' => $fielderName, 'catches' => 0, 'stumpings' => 0, 'runOuts' => 0];
                    $cur['fielding'][$fielderName][$field] += 1;
                }
                $oversStr = intdiv($cur['legalBalls'], 6) . '.' . ($cur['legalBalls'] % 6);
                $cur['fow'][] = [
                    'wicketNo' => $cur['wickets'],
                    'score'    => $cur['runs'],
                    'over'     => $oversStr,
                    'batter'   => $outName,
                ];
                $newName = $this->resolvePlayerName($match, $p['new_batsman_id'] ?? null);
                // The new batter takes the end the dismissed one left.
                if ($nonStrikerOut) {
                    $cur['nonStriker'] = $newName;
                } else {
                    $cur['striker'] = $newName;
                }
                $ensureBatter($cur, $newName);
                // A wicket starts a fresh partnership.
                $cur['pRuns'] = 0;
                $cur['pBalls'] = 0;
            }

            // Over complete → swap ends + tally a maiden if the bowler conceded nothing.
            if ($isLegal && $cur['legalBalls'] % 6 === 0) {
                if ($bName !== '' && isset($cur['bowlers'][$bName]) && $cur['overRuns'] === 0) {
                    $cur['bowlers'][$bName]['maidens'] += 1;
                }
                [$cur['striker'], $cur['nonStriker']] = [$cur['nonStriker'], $cur['striker']];
            }
        }

        $finalize();
        return $cards;
    }

    /**
     * Rank every player who actually did something by an "impact points" score, for the
     * MVP tab. Built purely from the replayed innings cards ([buildInningsCards]) so it
     * agrees with the scorecard to the ball — no separate source of truth, no estimates.
     *
     * Points (kept deliberately simple so the app can explain it in one line):
     *   batting  = runs + 1/four + 2/six, plus a strike-rate bonus once they've faced
     *              10 balls (below that a cameo SR is noise, not impact)
     *   bowling  = 20/wicket + 8/maiden, plus an economy bonus once they've bowled a
     *              full over
     *
     * Fielding is deliberately absent: the scorer never captures the fielder (see
     * [dismissalText]), so catches/run-outs cannot be credited to anyone without
     * inventing them.
     *
     * A player's team is unambiguous — batters belong to the innings' batting side,
     * bowlers to the other one — so batting and bowling spells across both innings
     * aggregate onto one row. Keyed by display name, exactly like the replay itself.
     */
    /**
     * The badges this match unlocked, rarest tier first: who, which badge, and the faces to
     * put beside it (profile photo, AI avatar and its cut-out).
     *
     * @return list<array<string, mixed>>
     */
    private function buildBadgesUnlocked(LiveMatch $match): array
    {
        if ($match->completed_at === null) {
            return [];
        }
        try {
            $rows = \App\Models\PlayerBadge::query()
                ->join('users', 'users.id', '=', 'player_badges.user_id')
                ->join('badge_definitions', 'badge_definitions.key', '=', 'player_badges.badge_key')
                ->where('player_badges.match_id', $match->id)
                ->get([
                    'player_badges.badge_key', 'player_badges.unlocked_at',
                    'users.player_id', 'users.name', 'users.avatar', 'users.player_avatar',
                    'badge_definitions.name as badge_name', 'badge_definitions.description',
                    'badge_definitions.icon', 'badge_definitions.tier', 'badge_definitions.sort',
                ]);
            $tierRank = ['legend' => 5, 'platinum' => 4, 'gold' => 3, 'silver' => 2, 'bronze' => 1];
            $out = $rows->map(function ($r) {
                $av = (string) ($r->player_avatar ?? '');
                $cut = $av !== '' ? AvatarCutout::existing($av) : '';

                return [
                    'playerId' => (string) $r->player_id,
                    'name' => (string) $r->name,
                    'photo' => (string) (\App\Support\MediaUrl::resolve($r->avatar) ?? ''),
                    'avatar' => (string) (\App\Support\MediaUrl::resolve($av) ?? ''),
                    'avatarCut' => (string) (\App\Support\MediaUrl::resolve($cut) ?? ''),
                    'key' => (string) $r->badge_key,
                    'label' => (string) $r->badge_name,
                    'description' => (string) ($r->description ?? ''),
                    'icon' => (string) $r->icon,
                    'tier' => strtolower((string) $r->tier),
                ];
            })->sortByDesc(fn (array $b) => $tierRank[$b['tier']] ?? 0)->values()->all();

            return array_slice($out, 0, 30);
        } catch (\Throwable $e) {
            report($e);

            return [];
        }
    }

    /** One-match tags from the MVP figures — see MatchTags. */
    private function buildMatchTags(LiveMatch $match, array $mvp, array $cards = []): array
    {
        try {
            return \App\Services\Stats\MatchTags::forMatch($match, $mvp, $cards);
        } catch (\Throwable $e) {
            report($e);

            return [];
        }
    }

    /** What this match meant beyond its scorecard — see CricketMilestones. */
    private function buildMilestones(LiveMatch $match): array
    {
        try {
            return app(\App\Services\Stats\CricketMilestones::class)->forMatch($match);
        } catch (\Throwable $e) {
            report($e);

            return [];
        }
    }

    private function buildMvp(LiveMatch $match, array $cards, ?User $viewer = null): array
    {
        if (empty($cards)) {
            return [];
        }

        $teamName = fn (int $team): string => $team === 2
            ? (string) ($match->away_full ?: $match->away)
            : (string) ($match->home_full ?: $match->home);

        // Squad name -> player id. The scorecard's batter and bowler names come from the
        // squad the scorer picked from, so this is an exact join rather than a fuzzy match
        // on a person's name - which is the only kind of join worth making when the result
        // decides whose FACE appears on a card.
        $idByName = [];
        foreach ([$match->home_squad ?: [], $match->away_squad ?: []] as $squad) {
            foreach ((array) $squad as $member) {
                $memberName = trim((string) (is_array($member) ? ($member['name'] ?? '') : ''));
                $memberId = trim((string) (is_array($member) ? ($member['id'] ?? '') : ''));
                if ($memberName !== '' && $memberId !== '' && strtolower($memberId) !== 'null') {
                    $idByName[mb_strtolower($memberName)] = $memberId;
                }
            }
        }
        $photoCache = [];

        // Whether the VIEWER already follows each of these players, resolved for the whole
        // ranking in one query rather than one per card. Empty for a signed-out visitor,
        // whose Follow buttons have no state to settle against and so are not offered.
        $followed = [];
        $viewerPlayerId = $viewer instanceof User ? (string) $viewer->player_id : '';

        // Which squad ids are REAL accounts. A squad id alone proves nothing - seeded and
        // legacy matches carry ids like "DEMO_AR" that no user owns, and offering Follow on
        // one of those ships a button whose only possible outcome is a 404.
        $userIdByPlayerId = collect();
        if ($idByName !== []) {
            $squadIds = array_values(array_unique(array_values($idByName)));
            $userIdByPlayerId = User::whereIn('player_id', $squadIds)
                ->where('is_guest', false)
                ->pluck('id', 'player_id');
        }

        if ($viewer instanceof User) {
            if ($userIdByPlayerId->isNotEmpty()) {
                $following = array_flip(
                    DB::table('player_follows')
                        ->where('follower_id', $viewer->id)
                        ->whereIn('followee_id', $userIdByPlayerId->values()->all())
                        ->pluck('followee_id')
                        ->all()
                );
                foreach ($userIdByPlayerId as $pid => $uid) {
                    $followed[(string) $pid] = isset($following[$uid]);
                }
            }
        }

        $rows = [];
        $blank = static fn (string $name, int $team): array => [
            'name' => $name, 'team' => $team,
            'runs' => 0, 'ballsFaced' => 0, 'fours' => 0, 'sixes' => 0, 'out' => false,
            'wickets' => 0, 'ballsBowled' => 0, 'runsConceded' => 0, 'maidens' => 0,
            'catches' => 0, 'stumpings' => 0, 'runOuts' => 0,
        ];

        foreach ($cards as $card) {
            $battingTeam = (int) ($card['battingTeam'] ?? 1);
            $bowlingTeam = $battingTeam === 2 ? 1 : 2;

            foreach (($card['batters'] ?? []) as $b) {
                $name = trim((string) ($b['name'] ?? ''));
                if ($name === '') {
                    continue;
                }
                $rows[$name] ??= $blank($name, $battingTeam);
                $rows[$name]['runs']       += (int) ($b['runs'] ?? 0);
                $rows[$name]['ballsFaced'] += (int) ($b['balls'] ?? 0);
                $rows[$name]['fours']      += (int) ($b['fours'] ?? 0);
                $rows[$name]['sixes']      += (int) ($b['sixes'] ?? 0);
                $rows[$name]['out']         = $rows[$name]['out'] || (bool) ($b['out'] ?? false);
            }

            foreach (($card['bowlers'] ?? []) as $bw) {
                $name = trim((string) ($bw['name'] ?? ''));
                if ($name === '') {
                    continue;
                }
                $rows[$name] ??= $blank($name, $bowlingTeam);
                $rows[$name]['wickets']      += (int) ($bw['wickets'] ?? 0);
                $rows[$name]['ballsBowled']  += (int) ($bw['balls'] ?? 0);
                $rows[$name]['runsConceded'] += (int) ($bw['runs'] ?? 0);
                $rows[$name]['maidens']      += (int) ($bw['maidens'] ?? 0);
            }

            foreach (($card['fielding'] ?? []) as $fd) {
                $name = trim((string) ($fd['name'] ?? ''));
                if ($name === '') {
                    continue;
                }
                $rows[$name] ??= $blank($name, $bowlingTeam);
                $rows[$name]['catches']   += (int) ($fd['catches'] ?? 0);
                $rows[$name]['stumpings'] += (int) ($fd['stumpings'] ?? 0);
                $rows[$name]['runOuts']   += (int) ($fd['runOuts'] ?? 0);
            }
        }

        $out = [];
        foreach ($rows as $r) {
            // Someone who never faced or bowled a ball has no impact to rank.
            if ($r['ballsFaced'] <= 0 && $r['ballsBowled'] <= 0) {
                continue;
            }

            $batPoints = 0;
            $sr = null;
            if ($r['ballsFaced'] > 0) {
                $batPoints = $r['runs'] + $r['fours'] + (2 * $r['sixes']);
                $sr = $r['runs'] * 100.0 / $r['ballsFaced'];
                if ($r['ballsFaced'] >= 10) {
                    $batPoints += match (true) {
                        $sr >= 150 => 8,
                        $sr >= 120 => 4,
                        $sr < 60   => -4,
                        default    => 0,
                    };
                }
            }

            $bowlPoints = 0;
            $econ = null;
            if ($r['ballsBowled'] > 0) {
                $bowlPoints = (20 * $r['wickets']) + (8 * $r['maidens']);
                $econ = $r['runsConceded'] * 6.0 / $r['ballsBowled'];
                if ($r['ballsBowled'] >= 6) {
                    $bowlPoints += match (true) {
                        $econ <= 4  => 8,
                        $econ <= 6  => 4,
                        $econ >= 12 => -4,
                        default     => 0,
                    };
                }
            }

            $overs = intdiv($r['ballsBowled'], 6) . '.' . ($r['ballsBowled'] % 6);

            // Blank for a guest, an unregistered name, or anyone who has not uploaded a
            // photo. The app draws a monogram in that case rather than a stock silhouette.
            $playerId = $idByName[mb_strtolower($r['name'])] ?? '';

            $out[] = [
                'name'         => $r['name'],
                'playerId'     => $playerId,
                'photo'        => $playerId === '' ? '' : (string) ($this->avatarFor($playerId, $photoCache) ?? ''),
                // A button is only offered when it can be both truthful and useful: a real
                // linked player, a signed-in viewer, and not the viewer themselves.
                'canFollow'    => $playerId !== ''
                    && $viewer instanceof User
                    && $playerId !== $viewerPlayerId
                    && $userIdByPlayerId->has($playerId),
                'isFollowing'  => $playerId !== '' && ($followed[$playerId] ?? false),
                'team'         => $r['team'],
                'teamName'     => $teamName($r['team']),
                'points'       => max(0, $batPoints + $bowlPoints),
                'batPoints'    => $batPoints,
                'bowlPoints'   => $bowlPoints,
                // Pre-formatted display lines; blank when they didn't bat / bowl.
                'batLine'      => $r['ballsFaced'] > 0
                    ? $r['runs'] . ($r['out'] ? '' : '*') . ' (' . $r['ballsFaced'] . ')'
                    : '',
                'bowlLine'     => $r['ballsBowled'] > 0
                    ? $r['wickets'] . '-' . $r['runsConceded'] . ' (' . $overs . ')'
                    : '',
                'strikeRate'   => $sr === null ? '' : sprintf('%.1f', $sr),
                'econ'         => $econ === null ? '' : sprintf('%.1f', $econ),
                'runs'         => $r['runs'],
                'ballsFaced'   => $r['ballsFaced'],
                'fours'        => $r['fours'],
                'sixes'        => $r['sixes'],
                'wickets'      => $r['wickets'],
                'ballsBowled'  => $r['ballsBowled'],
                'runsConceded' => $r['runsConceded'],
                'maidens'      => $r['maidens'],
                'out'          => $r['out'],
                'catches'      => $r['catches'],
                'stumpings'    => $r['stumpings'],
                'runOuts'      => $r['runOuts'],
            ];
        }

        // Highest impact first; ties broken by wickets, then runs, so the ordering is
        // stable across refreshes rather than shuffling on equal points.
        usort($out, function (array $a, array $b): int {
            return [$b['points'], $b['wickets'], $b['runs'], $a['name']]
                <=> [$a['points'], $a['wickets'], $a['runs'], $b['name']];
        });

        return $out;
    }

    /** Resolve a player id (or guest name) to a display name via the match squads. */
    private function resolvePlayerName(LiveMatch $match, $id): string
    {
        if (empty($id) || strtolower((string) $id) === 'null') {
            return '';
        }
        foreach (($match->home_squad ?? []) as $pl) {
            if (isset($pl['id']) && (string) $pl['id'] === (string) $id) {
                return (string) ($pl['name'] ?? $id);
            }
        }
        foreach (($match->away_squad ?? []) as $pl) {
            if (isset($pl['id']) && (string) $pl['id'] === (string) $id) {
                return (string) ($pl['name'] ?? $id);
            }
        }
        return (string) $id; // guests come through as their own name
    }

    /** Short dismissal label, e.g. "b Siva". Falls back to a plain "out". */
    private function dismissalText(array $payload, string $bowler): string
    {
        // The fielder is named when the scorer said who took it (asked since Aug 2026).
        $fielderId = $payload['fielder_id'] ?? null;
        $fielder = empty($fielderId) ? '' : ($this->matchForDismissals !== null
            ? $this->resolvePlayerName($this->matchForDismissals, $fielderId)
            : '');

        return \App\Support\CricketRules::dismissalText($payload, $bowler, $fielder);
    }

    /** The match whose squads resolve a fielder's name inside dismissalText(). */
    private ?LiveMatch $matchForDismissals = null;

    /**
     * A player's role in this match's sport, from their profile: "Batter · RH bat",
     * "Bowler · Right-arm fast", "All-rounder · Right-arm off-spin", "Wicket-keeper · LH bat".
     * Other sports use the position/role they set for that sport. Blank when unknown.
     */
    public static function playingRole(User $u, string $sport): string
    {
        $attrs = is_array($u->sport_attributes) ? $u->sport_attributes : [];
        $primary = strtolower(trim((string) $u->primary_sport));
        $sport = strtolower(trim($sport)) ?: 'cricket';

        if ($sport === 'cricket') {
            $fromAttrs = $primary === 'cricket';
            $role = trim((string) ($fromAttrs ? ($attrs['role'] ?? '') : '') ?: (string) $u->player_role);
            $bat = trim((string) ($fromAttrs ? ($attrs['batting'] ?? '') : '') ?: (string) $u->batting_style);
            $bowl = trim((string) ($fromAttrs ? ($attrs['bowling'] ?? '') : '') ?: (string) $u->bowling_style);
            $hand = match (true) {
                str_starts_with(strtolower($bat), 'right') => 'RH bat',
                str_starts_with(strtolower($bat), 'left') => 'LH bat',
                default => '',
            };
            $bowls = $bowl !== '' && ! str_contains(strtolower($bowl), "doesn") ? $bowl : '';
            $label = match (strtolower($role)) {
                'batsman', 'batter' => 'Batter',
                'bowler' => 'Bowler',
                'all-rounder', 'allrounder', 'all rounder' => 'All-rounder',
                'wicket-keeper', 'wicketkeeper', 'wicket keeper' => 'Wicket-keeper',
                default => '',
            };
            if ($label === '') {
                return '';
            }
            $detail = match ($label) {
                'Bowler', 'All-rounder' => $bowls ?: $hand,
                default => $hand,
            };

            return $detail !== '' ? "$label · $detail" : $label;
        }

        // Another sport: only when it is the sport their profile is set up for.
        if ($primary !== $sport) {
            return '';
        }
        foreach (['position', 'role', 'format', 'grip'] as $key) {
            $v = trim((string) ($attrs[$key] ?? ''));
            if ($v !== '') {
                return mb_substr($v, 0, 40);
            }
        }

        return '';
    }

    /** The ground type as a short label for the scoreboard header, or '' when unset. */
    public static function groundLabel(LiveMatch $match): string
    {
        $state = is_array($match->sport_state) ? $match->sport_state : [];
        $ground = strtolower(trim((string) ($state['format']['ground'] ?? '')));

        return match ($ground) {
            'box' => 'Box cricket',
            'turf' => 'Turf pitch',
            'matting' => 'Matting pitch',
            'cement' => 'Cement pitch',
            'astro' => 'Astro turf',
            'mud' => 'Mud pitch',
            default => '',
        };
    }

    /**
     * A live match the scorer has paused: `{reason, at}` (at = epoch ms), else null. Only
     * while the match is still live — a finished match is never "paused".
     */
    public static function pausedState(LiveMatch $match): ?array
    {
        if (strtolower((string) $match->status) !== 'live') {
            return null;
        }
        $p = is_array($match->sport_state) ? ($match->sport_state['paused'] ?? null) : null;
        if (! is_array($p)) {
            return null;
        }
        $reason = mb_substr(trim((string) ($p['reason'] ?? '')), 0, 60);

        return [
            'reason' => $reason !== '' ? $reason : 'Play stopped',
            'at' => (int) ($p['at'] ?? 0),
        ];
    }

    /** Make a stored logo path absolute so the app can load it directly. */
    private function absoluteLogo(?string $logo): string
    {
        $logo = trim((string) $logo);
        if ($logo === '') {
            return '';
        }
        if (str_starts_with($logo, 'http://') || str_starts_with($logo, 'https://')) {
            return $logo;
        }
        return url($logo);
    }

    /** Sum the numeric run value of a list of ball codes (ignores W, wd, nb, etc.). */
    /**
     * The current innings, over by over, newest first, from the replayed commentary:
     * `over` (1-based), `bowler`, `batters` (who faced, in order), `balls` (chip labels),
     * `runs` (in the over) and `score` (the innings total when the over ended, "R-W").
     *
     * @param  array<int, array<string, mixed>>  $feed  buildCommentary's output (newest first)
     * @return list<array<string, mixed>>
     */
    private function overLog(array $feed): array
    {
        $innings = 0;
        foreach ($feed as $e) {
            $innings = max($innings, (int) ($e['innings'] ?? 0));
        }

        $overs = [];
        $total = 0;
        $wkts = 0;
        foreach (array_reverse($feed) as $e) {
            if (($e['kind'] ?? '') !== 'ball' || (int) ($e['innings'] ?? 0) !== $innings) {
                continue;
            }
            $no = (int) explode('.', (string) ($e['over'] ?? '0'))[0] + 1;
            $runs = (int) ($e['runs'] ?? 0);
            $wicket = (bool) ($e['wicket'] ?? false);
            $total += $runs;
            $wkts += $wicket ? 1 : 0;

            $ball = match ((string) ($e['label'] ?? '')) {
                'W' => 'W',
                'wd' => $runs > 1 ? 'WD+' . ($runs - 1) : 'WD',
                'nb' => $runs > 1 ? 'NB+' . ($runs - 1) : 'NB',
                'b' => $runs . 'B',
                'lb' => $runs . 'LB',
                default => (string) $runs,
            };

            $o = $overs[$no] ?? ['over' => $no, 'bowler' => '', 'batters' => [], 'balls' => [], 'runs' => 0, 'score' => ''];
            $bowler = (string) ($e['bowler'] ?? '');
            if ($o['bowler'] === '' && $bowler !== '') {
                $o['bowler'] = $bowler;
            }
            $striker = (string) ($e['striker'] ?? '');
            if ($striker !== '' && ! in_array($striker, $o['batters'], true)) {
                $o['batters'][] = $striker;
            }
            $o['balls'][] = $ball;
            $o['runs'] += $runs;
            $o['score'] = $total . '-' . $wkts;
            $overs[$no] = $o;
        }

        return array_values(array_reverse($overs));
    }

    private function sumBalls(array $balls): int
    {
        $total = 0;
        foreach ($balls as $b) {
            if (is_numeric($b)) {
                $total += (int) $b;
            }
        }
        return $total;
    }
}
