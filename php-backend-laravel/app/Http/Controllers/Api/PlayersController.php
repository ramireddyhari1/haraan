<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\BonusXpEntry;
use App\Models\LiveMatch;
use App\Models\MatchEvent;
use App\Models\MatchXpLedger;
use App\Models\PlayerCareerBatting;
use App\Models\PlayerCareerBowling;
use App\Models\PlayerCareerFielding;
use App\Models\PlayerPost;
use App\Models\PlayerReport;
use App\Models\PlayerSportCareer;
use App\Models\PostComment;
use App\Models\PostLike;
use App\Models\PostReport;
use App\Models\PostSave;
use App\Models\User;
use App\Services\CareerBattingService;
use App\Services\HomeFeed;
use App\Services\Membership\MemberEntitlements;
use App\Services\PlayerCareerAnalysis;
use App\Services\PlayerFormService;
use App\Services\Rewards\BadgeService;
use App\Support\Membership\MemberFeature;
use App\Support\OrganizationResolver;
use App\Support\PlatformRules;
use App\Support\SportRules;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Collection;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Storage;
use Illuminate\Validation\Rule;
use Illuminate\Validation\ValidationException;

/**
 * Player directory lookups + the logged-in player's ActionBoard profile.
 */
final class PlayersController extends Controller
{
    /**
     * The logged-in player's full ActionBoard card.
     * GET /api/players/me
     */
    public function me(Request $request): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        return response()->json($this->profilePayload($user, $user));
    }

    /**
     * Any player's public ActionBoard card, by their Player ID (HRN…). Same shape as
     * {@see me()} so the app opens the real profile from the leaderboard instead of a
     * fabricated one. Public (read-only) — no auth required.
     * GET /api/players/{playerId}
     */
    public function show(Request $request, string $playerId): JsonResponse
    {
        $user = User::query()
            ->where('player_id', $playerId)
            ->where('is_guest', false)
            ->first();

        if (! $user instanceof User) {
            return response()->json(['error' => 'No player with that ID'], 404);
        }

        // The viewer, when there is one: a signed-out visitor still gets the profile,
        // just with no follow state to settle a button against.
        $viewer = $request->attributes->get('auth_user');
        app(\App\Services\ProfileViews::class)->record($user, $viewer instanceof User ? $viewer : null, $request);

        return response()->json($this->profilePayload($user->refresh(), $viewer));
    }

    /**
     * Assemble a player's full ActionBoard card (profile + ranks + career + recent
     * matches + achievements). Shared by {@see me()} and {@see show()}.
     *
     * @return array<string, mixed>
     */
    /** @return array{message: string, code: string, plan: string, upgrade_plan: ?string}|null */
    private function insightsLock(?User $viewer): ?array
    {
        try {
            app(MemberEntitlements::class)->authorize($viewer, MemberFeature::INSIGHTS_PLAYER);

            return null;
        } catch (\App\Services\Membership\EntitlementDenied $e) {
            return [
                'message' => $e->getMessage(),
                'code' => $e->reason,
                'plan' => $e->planCode,
                'upgrade_plan' => $e->upgradePlanCode,
            ];
        }
    }

    private function profilePayload(User $user, mixed $viewer = null): array
    {
        $pid = $user->player_id;
        $month = now()->format('Y-m');

        $monthRankedXp = (int) MatchXpLedger::where('player_id', $pid)
            ->where('is_ranked', true)
            ->where('season_month', $month)
            ->sum('xp');

        $recent = DB::table('match_xp_ledger as l')
            ->join('live_matches as m', 'm.id', '=', 'l.match_id')
            ->where('l.player_id', $pid)
            ->orderByDesc('l.awarded_at')
            ->limit(10)
            ->get([
                'm.id as match_id', 'm.title', 'm.home', 'm.away', 'm.match_type',
                'l.xp', 'l.trust_level', 'l.is_ranked', 'l.won', 'l.mom', 'l.awarded_at',
            ])
            ->map(fn ($r) => [
                'match_id' => (int) $r->match_id,
                'title' => $r->title ?: ($r->home.' vs '.$r->away),
                'home' => $r->home,
                'away' => $r->away,
                'match_type' => $r->match_type,
                'xp' => (int) $r->xp,
                'trust_level' => $r->trust_level,
                'is_ranked' => (bool) $r->is_ranked,
                'won' => (bool) $r->won,
                'mom' => (bool) $r->mom,
                'awarded_at' => $r->awarded_at,
            ])
            ->all();

        // Matches the player has played whose XP is not in yet. The ledger is written only
        // when the result settles (both captains confirm, or the 72h window runs out), so a
        // game finished last night was missing from the profile for up to three days.
        $recent = $this->withUnsettledMatches($pid, $recent);

        // The scoreboard for each of those matches, in the shape the ActionBoard card
        // already reads. The profile used to list a match as one line of text and an XP
        // number — the same game the feed draws as a scorecard. There is no reason for
        // a player's own history to be the poorest view of it in the app.
        $recent = $this->attachMatchCards($recent, $pid);

        return [
            // The profile's Insights tab, for whoever is looking (signed out counts as Free):
            // null when their plan covers it, else the lock the app draws over the blurred tab.
            'insights_lock' => $this->insightsLock($viewer instanceof User ? $viewer : null),
            'id' => $user->id,
            'player_id' => $pid,
            'username' => $user->username,
            'name' => $user->name,
            'bio' => $user->bio,
            'avatar' => $user->avatar,
            // The AI player-card portrait, made once from a front-face photo. The profile shows
            // it first and the photo above on a swipe. Null until the player makes one.
            'player_avatar' => $user->player_avatar,
            'avatar_setup' => $this->avatarSetup($user),
            'district' => $user->district,
            'state' => $user->state,
            'player_role' => $user->player_role,
            'batting_style' => $user->batting_style,
            'bowling_style' => $user->bowling_style,
            'primary_sport' => $user->primary_sport,
            'sport_attributes' => $user->sport_attributes,
            'is_organizer' => (bool) ($user->is_organizer ?? false),
            // Blue tick. Admin-granted in /control — the app only ever reads it, so a
            // profile can't award itself one.
            'is_verified' => (bool) ($user->is_verified ?? false),
            // Pro / Hero mark — the plan code when the owner's plan includes the badge,
            // otherwise null. Resolved by the one entitlement engine, never by plan name here.
            'member_badge' => app(MemberEntitlements::class)->allows($user, MemberFeature::PROFILE_MEMBER_BADGE)
                ? app(MemberEntitlements::class)->for($user)->plan->code
                : null,
            'profile_complete' => $user->isActionboardProfileComplete(),
            // Account privacy (Instagram-style). Private accounts are hidden from the Home feed.
            'is_private' => ! $user->privacy_public_profile,
            'about' => $this->aboutPayload($user),

            'ranked_xp' => (int) ($user->ranked_xp ?? 0),
            'casual_xp' => (int) ($user->casual_xp ?? 0),
            'trust_score' => (int) ($user->trust_score ?? 100),
            'month_ranked_xp' => $monthRankedXp,

            'rank_district' => $user->rank_district,
            'rank_state' => $user->rank_state,
            'rank_country' => $user->rank_country,

            // Cricket's career, kept at this key unchanged so older app builds that read
            // career.runs / career.wickets keep working.
            'career' => [
                'matches' => (int) ($user->career_matches ?? 0),
                'runs' => (int) ($user->career_runs ?? 0),
                'balls' => (int) ($user->career_balls ?? 0),
                'wickets' => (int) ($user->career_wickets ?? 0),
                'overs_bowled' => $user->career_overs_bowled ?? '0.0',
            ],

            // The same question asked in the player's OWN sport. `career` above is
            // cricket-only (runs/wickets), so a footballer's profile was advertising
            // batting figures that can never be anything but zero.
            'sport_career' => $this->sportCareer($user),

            // The full record, one entry per sport this player has actually played.
            // `career` and `sport_career` above are a handful of totals; this is the
            // batting and bowling line a cricketer expects to see about themselves,
            // and it carries the other sports on the same shape so the profile can
            // simply offer them as tabs.
            'career_book' => $this->careerBook($user),

            // The social graph. The follow system was built and wired into player
            // SEARCH, but the profile — the one screen where following belongs —
            // never received any of it: no counts, no button, no way to tell whether
            // you already follow the person you are looking at.
            'social' => $this->socialState($user, $viewer),

            // What this player still has to fill in, in THEIR sport's terms. The app
            // used to compute this itself against cricket's fields, so a footballer was
            // asked for a batting style and could never reach 100% however complete
            // their profile actually was.
            'profile_completion' => $this->profileCompletion($user),

            'recent_matches' => $recent,
            'achievements' => $this->buildAchievements($pid, $user),

            // The badges this player shows off at the top of their profile (their pins, else
            // their rarest), and the live form badges they hold right now (On Fire…).
            'badge_showcase' => PlatformRules::bool('player_profile.badges_enabled') ? app(BadgeService::class)->showcase($user) : [],
            'form_badges' => PlatformRules::bool('player_profile.badges_enabled') ? app(BadgeService::class)->form($user) : [],

            // The career layer: earned tags + the next milestones, which of the Trophies /
            // Badges tabs are on, and how many people opened this profile. Each is switched
            // and tuned in /control → Platform rules → Player profile.
            'career_path' => app(\App\Services\Stats\PlayerCareerPath::class)->forUser($user),
            'career_tabs' => [
                'trophies' => PlatformRules::bool('player_profile.trophies_enabled'),
                'badges' => PlatformRules::bool('player_profile.badges_enabled'),
            ],
            'profile_views' => app(\App\Services\ProfileViews::class)->countFor(
                $user,
                $viewer instanceof User && (int) $viewer->id === (int) $user->id,
            ),
            // Reward currency — deliberately separate from ranked/casual XP and never ranked.
            'bonus_xp' => BonusXpEntry::totalFor((int) $user->id),
        ];
    }

    /**
     * How complete this profile is, measured against what the player's OWN sport
     * requires — {@see User::SPORT_REQUIRED_ATTRS}, the same list
     * {@see User::isActionboardProfileComplete()} gates on.
     *
     * Returns KEYS, not sentences: the app owns the wording so a label can change
     * without a deploy, exactly as with `sport_career`.
     *
     * Deliberately profile FIELDS only. "Play a match" is not a field you can fill in,
     * and the empty-state card already asks for it — counting it here meant a fully
     * filled-in profile still read as incomplete.
     *
     * @return array<string, mixed>
     */
    private function profileCompletion(User $user): array
    {
        $attrs = is_array($user->sport_attributes) ? $user->sport_attributes : [];

        // Ordered: identity first, then the sport's own attributes.
        $checks = [
            'state' => filled($user->state),
            'district' => filled($user->district),
            'avatar' => filled($user->avatar),
        ];

        foreach (User::SPORT_REQUIRED_ATTRS[$user->primary_sport] ?? [] as $key) {
            $checks[$key] = ! empty($attrs[$key]);
        }

        $missing = array_keys(array_filter($checks, static fn (bool $ok): bool => ! $ok));
        $total = count($checks);

        return [
            'pct' => $total === 0 ? 100 : (int) round((($total - count($missing)) / $total) * 100),
            'missing' => array_values($missing),
        ];
    }

    /**
     * Follower graph for the profile header, plus whether the viewer already follows
     * this player so the button opens in the right state instead of flickering.
     *
     * [$viewer] is null for a signed-out visitor — a public profile still renders, it
     * just cannot offer a Follow button.
     *
     * @return array<string, mixed>
     */
    private function socialState(User $user, mixed $viewer): array
    {
        $isSelf = $viewer instanceof User && (int) $viewer->id === (int) $user->id;
        $blocked = $viewer instanceof User && ! $isSelf && $viewer->hasBlocked($user);

        return [
            'followers_count' => $user->followers()->count(),
            'following_count' => $user->following()->count(),
            // Hearts on this player's MVP-tab award cards, summed over every match.
            'likes_count' => filled($user->player_id)
                ? DB::table('match_award_likes')->where('player_id', (string) $user->player_id)->count()
                : 0,
            // Never true for your own profile: you cannot follow yourself, and the
            // button slot becomes Share there instead.
            'is_following' => $viewer instanceof User && ! $isSelf && $viewer->isFollowing($user),
            // The other half of "mutual". Messaging requires both directions, and the
            // client cannot work that out from is_following alone.
            'follows_me' => $viewer instanceof User && ! $isSelf && $user->isFollowing($viewer),
            'is_self' => $isSelf,
            // A signed-out viewer has no follow state to act on at all, and neither has
            // anyone looking at a profile they've blocked — the button becomes Unblock.
            'can_follow' => $viewer instanceof User && ! $isSelf && ! $blocked,
            // Only the viewer's OWN block is reported. Telling someone they have been
            // blocked hands them the information a block exists to withhold, so
            // `is_blocked_by` is deliberately absent from every payload.
            'is_blocked' => $blocked,
            // "Stop seeing their posts" — the viewer's own private feed mute. Null when there
            // is no signed-in viewer or it's your own profile (nothing to mute), so the app
            // shows the bell only where it means something.
            'feed_muted' => $viewer instanceof User && ! $isSelf
                ? \Illuminate\Support\Facades\DB::table('player_feed_mutes')
                    ->where('user_id', $viewer->id)->where('muted_user_id', $user->id)->exists()
                : null,
        ];
    }

    /**
     * Career figures phrased in the player's own sport.
     *
     * Every number here is derived from a real record — the ball log for cricket, the
     * `match_events` timeline for football, squad membership for match counts. Where a
     * sport has no per-player record, this returns FEWER cells rather than inventing
     * one: badminton points are recorded per side, not per player, so a badminton
     * player gets matches only. An empty-but-honest profile beats a padded one.
     *
     * @return array<string, mixed>
     */
    /**
     * A player's recent form with bat and ball, for the match Insights tab.
     *
     * Public and per-player rather than per-match: the Insights tab asks for the one
     * player the reader tapped, so a squad of twenty-two is twenty-two cheap requests
     * spread over the time somebody spends looking, not one request that replays a
     * season before the tab can draw.
     */
    public function form(string $playerId): JsonResponse
    {
        $service = app(PlayerFormService::class);
        $form = $service->forPlayer($playerId);
        $style = $service->styleLine($playerId);

        return response()->json(['data' => [
            'playerId' => $playerId,
            'battingStyle' => $style['batting'],
            'bowlingStyle' => $style['bowling'],
            'batting' => $form['batting'],
            'bowling' => $form['bowling'],
            // How they got out across the recent window, by the scorer's dismissal key.
            'dismissals' => $form['dismissals'] ?? null,
            // The stands they put on and the partners they put them on with (recent window).
            'partnerships' => $form['partnerships'] ?? null,
            // The player's own bat / ball line in each recent match, by match id.
            'matches' => $form['matches'] ?? null,
            // Named so the app can say why a panel is missing instead of drawing an
            // empty table: the split needs a bowler type on historical deliveries and
            // there is none, and batting position is recorded nowhere.
            'unavailable' => [
                'spinVsPace' => 'Bowler type has only just started being recorded, so there is nothing to split yet.',
            ],
        ]]);
    }

    /**
     * Every sport this player has a record in, each as {key, label, matches, headline,
     * groups}. The app renders it without knowing any sport's rules: `headline` is the
     * three numbers that lead, `groups` are the labelled tables under them.
     *
     * Values are formatted STRINGS on purpose. An average is "-" until a player has
     * been out, best bowling reads "4/23", and milestones read "3 / 0" — none of those
     * survive being an int, and the alternative is six format rules in the client.
     */
    /**
     * Hydrate ledger rows with the real scoreline, badges and place of each match.
     *
     * Mirrors {@see LiveMatchController::index}'s row shape field for field, so the
     * profile card and the feed card are fed identically and cannot drift apart.
     */
    /**
     * Adds the live and finished matches this player is in a squad of that have no ledger
     * row yet (not private, not abandoned), marked `xp_pending`, and keeps the newest ten.
     *
     * @param  list<array<string, mixed>>  $recent  ledger rows, newest first
     * @return list<array<string, mixed>>
     */
    private function withUnsettledMatches(?string $pid, array $recent): array
    {
        if ($pid === null || $pid === '') {
            return $recent;
        }
        $have = array_map(fn ($r) => (int) $r['match_id'], $recent);
        $needle = '%"' . $pid . '"%'; // player ids are letters and digits only

        $rows = DB::table('live_matches')
            ->where(fn ($q) => $q->where('home_squad', 'like', $needle)->orWhere('away_squad', 'like', $needle))
            ->where('is_private', false)
            ->whereRaw('LOWER(status) <> ?', ['abandoned'])
            ->where(fn ($q) => $q->whereNotNull('completed_at')->orWhereRaw('LOWER(status) = ?', ['live']))
            ->orderByDesc('id')
            ->limit(20)
            ->get(['id', 'title', 'home', 'away', 'match_type', 'trust_level', 'home_squad', 'away_squad', 'completed_at', 'updated_at']);

        foreach ($rows as $m) {
            if (in_array((int) $m->id, $have, true)) {
                continue;
            }
            $ids = [];
            foreach ([$m->home_squad, $m->away_squad] as $squad) {
                foreach ((array) (json_decode((string) $squad, true) ?: []) as $p) {
                    if (is_array($p)) {
                        $ids[] = (string) ($p['id'] ?? '');
                    }
                }
            }
            if (! in_array($pid, $ids, true)) {
                continue; // the id appeared somewhere else in the JSON, not as a squad member
            }
            $recent[] = [
                'match_id' => (int) $m->id,
                'title' => $m->title ?: ($m->home . ' vs ' . $m->away),
                'home' => $m->home,
                'away' => $m->away,
                'match_type' => $m->match_type,
                'xp' => 0,
                'xp_pending' => true,
                'trust_level' => $m->trust_level ?: 'low',
                'is_ranked' => false,
                'won' => false,
                'mom' => false,
                'awarded_at' => (string) ($m->completed_at ?? $m->updated_at),
            ];
        }

        usort($recent, fn ($a, $b) => strcmp((string) $b['awarded_at'], (string) $a['awarded_at']));

        return array_slice($recent, 0, 10);
    }

    /**
     * The scoreboard for each match, plus the player's real outcome in it.
     *
     * `won` from the ledger is the WIN-BONUS flag: it is false for every match below medium
     * trust, so a self-scored game the player's side won read as a loss in Recent form. The
     * outcome is read from the match instead (the same reading rewards and stats use), and
     * the list is put in the order the matches were PLAYED: a ledger row is stamped when the
     * result settles, up to 72h later.
     */
    private function attachMatchCards(array $recent, ?string $pid = null): array
    {
        $ids = array_values(array_filter(array_map(fn ($r) => (int) ($r['match_id'] ?? 0), $recent)));
        if ($ids === []) {
            return $recent;
        }
        $matches = LiveMatch::query()->whereIn('id', $ids)->get()->keyBy('id');

        foreach ($recent as $i => $row) {
            $m = $matches->get((int) ($row['match_id'] ?? 0));
            if ($m === null) {
                continue;
            }

            $recent[$i]['card'] = $this->matchCard($m);

            $side = null;
            foreach (['home' => $m->home_squad, 'away' => $m->away_squad] as $key => $squad) {
                foreach ((array) $squad as $member) {
                    if (is_array($member) && $pid !== null && $pid !== '' && (string) ($member['id'] ?? '') === $pid) {
                        $side = $key;
                    }
                }
            }
            $outcome = match (true) {
                strtolower((string) $m->status) === 'live' && ! $m->isFinished() => 'live',
                $side === null => 'unknown',
                default => \App\Support\Rewards\RewardContext::outcomeFor($m, $side),
            };
            $recent[$i]['outcome'] = $outcome;
            // Which side of the card was theirs (team1 = home), so the row can mark it.
            $recent[$i]['side'] = $side;
            $recent[$i]['won'] = $outcome === 'won';
            $recent[$i]['played_at'] = (string) ($m->completed_at ?? $m->updated_at ?? $row['awarded_at'] ?? '');
        }

        // Live first, then newest finished first.
        usort($recent, function ($a, $b): int {
            $live = (int) (($b['outcome'] ?? '') === 'live') <=> (int) (($a['outcome'] ?? '') === 'live');

            return $live !== 0 ? $live : strcmp((string) ($b['played_at'] ?? ''), (string) ($a['played_at'] ?? ''));
        });

        return $recent;
    }

    /**
     * The scoreboard card for one match — the same shape the feed row carries, so the
     * profile's match history and its tournaments tab draw with the feed's composable.
     *
     * @return array<string, mixed>
     */
    private function matchCard(LiveMatch $m): array
    {
        // Which side batted last — drives score attribution and which team the card
        // puts on top. Same derivation the feed uses.
        $overSummary = is_array($m->over_summary) ? $m->over_summary : [];
        $battingTeam = 1;
        for ($j = count($overSummary) - 1; $j >= 0; $j--) {
            $tag = $overSummary[$j]['batting'] ?? null;
            if ($tag !== null && $tag !== '') {
                $battingTeam = ($tag === $m->away || $tag === 'away') ? 2 : 1;
                break;
            }
        }

        // score_text carries wickets, which only cricket has. On every other sport it
        // holds the whole line ("2 - 1") and must not be printed as one side's score.
        $isCricket = strtolower((string) ($m->sport ?: 'cricket')) === 'cricket';
        $scoreText = $isCricket ? (string) ($m->score_text ?: '') : '';
        $overs = (string) ($m->overs ?? '');

        return [
            'team1' => (string) $m->home,
            'team2' => (string) $m->away,
            'team1Full' => (string) ($m->home_full ?? ''),
            'team2Full' => (string) ($m->away_full ?? ''),
            'team1Logo' => $this->absoluteMatchLogo($m->home_logo),
            'team2Logo' => $this->absoluteMatchLogo($m->away_logo),
            'team1Emblem' => (string) ($m->home_emblem ?? ''),
            'team2Emblem' => (string) ($m->away_emblem ?? ''),
            'score1' => ($battingTeam === 1 && $scoreText !== '') ? $scoreText : (string) ($m->home_score ?? 0),
            'score2' => ($battingTeam === 2 && $scoreText !== '') ? $scoreText : (string) ($m->away_score ?? 0),
            'overs1' => $isCricket && $battingTeam !== 2 ? $overs : '',
            'overs2' => $isCricket && $battingTeam === 2 ? $overs : '',
            'battingTeam' => $battingTeam,
            'sport' => strtolower((string) ($m->sport ?: 'cricket')),
            'status' => (string) ($m->status ?? ''),
            'isLive' => strtolower((string) $m->status) === 'live',
            'result' => (string) ($m->result ?? ''),
            'competition' => (string) ($m->competition ?? ''),
            'venue' => (string) ($m->venue ?? ''),
            'district' => (string) ($m->district ?? ''),
            'locality' => (string) ($m->locality ?? ''),
        ];
    }

    /** A stored logo path made absolute; blank stays blank so the app draws its emblem. */
    private function absoluteMatchLogo(?string $path): string
    {
        $p = trim((string) $path);
        if ($p === '' || str_starts_with($p, 'http')) {
            return $p;
        }

        return rtrim(config('app.url', ''), '/').'/'.ltrim($p, '/');
    }

    private function careerBook(User $user): array
    {
        $pid = (string) $user->player_id;
        // "Table Tennis" is stored as the name setup shows; matches key it table_tennis.
        $primary = str_replace(' ', '_', strtolower(trim((string) ($user->primary_sport ?? 'cricket')))) ?: 'cricket';

        // What they have actually played, counted once per sport. A player who has
        // never finished a match still gets their primary sport, so the tab strip is
        // never empty on a brand-new profile.
        $played = [];
        if ($pid !== '') {
            $rows = LiveMatch::query()
                ->selectRaw('lower(sport) as sport, count(*) as played')
                ->finished()
                ->where(function ($q) use ($pid): void {
                    $q->where('home_squad', 'like', '%"'.$pid.'"%')
                        ->orWhere('away_squad', 'like', '%"'.$pid.'"%');
                })
                ->groupBy(DB::raw('lower(sport)'))
                ->get();
            foreach ($rows as $row) {
                $key = (string) ($row->sport ?: 'cricket');
                $played[$key] = (int) $row->played;
            }
        }
        if (! isset($played[$primary])) {
            $played[$primary] = 0;
        }

        // The player's own sport leads; the rest follow by how much they have played.
        uksort($played, function (string $a, string $b) use ($played, $primary): int {
            if ($a === $primary) {
                return -1;
            }
            if ($b === $primary) {
                return 1;
            }

            return $played[$b] <=> $played[$a];
        });

        $book = [];
        foreach ($played as $sport => $matches) {
            $book[] = $sport === 'cricket'
                ? $this->cricketCareer($user, $pid, $matches)
                : $this->otherSportCareer($user, $sport, $matches);
        }

        return ['primary' => $primary, 'sports' => $book];
    }

    /** Cricket: the batting and bowling lines, replayed from the ball log. */
    private function cricketCareer(User $user, string $pid, int $matches): array
    {
        $bat = CareerBattingService::forPlayer($pid);
        $bowl = $pid === '' ? null : PlayerCareerBowling::where('player_id', $pid)->first();
        $field = $pid === '' ? null : PlayerCareerFielding::where('player_id', $pid)->first();

        // The replay only counts matches a player actually appeared in. career_matches
        // is the same number, so prefer whichever is larger rather than showing a zero
        // next to a career that plainly exists.
        $matches = max($matches, (int) ($user->career_matches ?? 0));

        // The per-sport totals carry what the career tables do not: matches per discipline,
        // ducks, and the bowler's dots / wides / no-balls.
        $sportCareer = $pid === '' ? null : \App\Models\PlayerSportCareer::query()
            ->where('player_id', $pid)->where('sport', 'cricket')->first();
        $totals = (array) ($sportCareer?->totals ?? []);
        $totals['matches'] = $matches;
        $totals['_bests'] = (array) ($sportCareer?->bests ?? []);
        $groups = $this->cricketGroups($bat, $bowl, $field, $totals);
        $runs = (int) ($bat->runs ?? 0);
        $wickets = (int) ($bowl->wickets ?? 0);

        // An empty cricket career has two different causes and the player deserves to
        // know which: they have not played yet, or they played a match nobody scored
        // ball by ball. Neither is "cricket does not track this".
        $note = null;
        if ($groups === []) {
            $note = $matches > 0
                ? 'These matches were not scored ball by ball, so there is no batting or bowling line from them yet.'
                : 'Your batting and bowling line builds itself from the first match someone scores ball by ball.';
        }

        return [
            'key' => 'cricket',
            'label' => 'Cricket',
            'matches' => $matches,
            'note' => $note,
            // Where the runs actually went. Only boundaries the scorer placed are in
            // here, so the wheel is a record of real shots, never a reconstruction.
            'wagon' => $this->wagon($bat),
            // Three sentences about the figures above, written by a model that was
            // handed those figures and forbidden to produce any of its own.
            'analysis' => $this->careerAnalysis($user),
            // True when the owner's plan doesn't include the AI read. The app shows its own
            // player an invitation in the card's place; everyone else simply sees no card.
            'analysis_locked' => ! app(MemberEntitlements::class)->allows($user, MemberFeature::AI_CAREER_READ),
            'headline' => [
                ['label' => 'Matches', 'value' => (string) $matches],
                ['label' => 'Runs', 'value' => (string) $runs],
                ['label' => 'Wickets', 'value' => (string) $wickets],
            ],
            'groups' => $groups,
            // The first finished cricket match they appeared in, as a link to its scorecard.
            'debut' => $this->cricketDebut($pid),
            // The same record cut by format (Gully / T10 / T20 / One Day / Test). The
            // block above stays the whole career, so older apps read exactly what they did.
            'formats' => $this->cricketFormats($pid),
        ];
    }

    private static function matchIdOrNull(mixed $id): ?string
    {
        return is_numeric($id) && (int) $id > 0 ? (string) (int) $id : null;
    }

    /** The first finished cricket match this player has a line in. */
    private function cricketDebut(string $pid): ?array
    {
        if ($pid === '') {
            return null;
        }
        $id = \App\Models\PlayerMatchStat::query()
            ->join('live_matches', 'live_matches.id', '=', 'player_match_stats.match_id')
            ->whereNotNull('live_matches.completed_at')
            ->where('player_match_stats.player_id', $pid)
            ->where('player_match_stats.sport', 'cricket')
            ->orderBy('live_matches.completed_at')
            ->value('player_match_stats.match_id');

        return $id === null ? null : self::debutPayload((int) $id);
    }

    /** "Kadapa Kings vs Rayachoti Riders", where and when, keyed to the match. */
    private static function debutPayload(int $matchId): ?array
    {
        $m = LiveMatch::query()->find($matchId, ['id', 'title', 'home', 'away', 'venue', 'competition', 'completed_at']);
        if ($m === null) {
            return null;
        }
        $title = trim((string) $m->title) !== '' ? (string) $m->title : trim($m->home.' vs '.$m->away);

        return [
            'match_id' => (string) $m->id,
            'title' => $title,
            'where' => trim((string) ($m->venue ?: $m->competition)) ?: null,
            'date' => $m->completed_at?->toDateString(),
        ];
    }

    /**
     * Batting, bowling and fielding cards from one set of career lines. Used for the whole
     * career (read from the career tables) and for each format (built from match rows).
     *
     * @return list<array<string, mixed>>
     */
    private function cricketGroups(?PlayerCareerBatting $bat, ?PlayerCareerBowling $bowl, ?PlayerCareerFielding $field, array $t = []): array
    {
        $n = static fn (string $k): int => (int) ($t[$k] ?? 0);
        $matches = $n('matches');
        $innings = (int) ($bat->innings ?? 0);
        $outs = (int) ($bat->outs ?? 0);
        $runs = (int) ($bat->runs ?? 0);
        $balls = (int) ($bat->balls ?? 0);

        $groups = [];
        if ($innings > 0 || $runs > 0) {
            $fours = (int) ($bat->fours ?? 0);
            $sixes = (int) ($bat->sixes ?? 0);
            $boundaryRuns = $fours * 4 + $sixes * 6;
            $groups[] = [
                'title' => 'Batting',
                'lead' => ['label' => 'Runs', 'value' => (string) $runs],
                // How the runs were made. A strike rate says how fast; this says how -
                // and it is the difference between a player who milks singles and one
                // who clears the rope, which no total can express.
                'visual' => $runs > 0 ? [
                    'kind' => 'split',
                    'title' => 'How the runs came',
                    'caption' => $boundaryRuns > 0
                        ? round($boundaryRuns * 100 / max(1, $runs)).'% of your runs in boundaries'
                        : null,
                    'segments' => [
                        ['label' => 'Sixes', 'value' => $sixes * 6],
                        ['label' => 'Fours', 'value' => $fours * 4],
                        ['label' => 'Running', 'value' => max(0, $runs - $boundaryRuns)],
                    ],
                ] : null,
                // The scorecard order every cricketer reads: how often, how many, how well,
                // then the milestones. Matches sits beside Innings - "30 matches, 22 innings".
                'stats' => [
                    ['label' => 'Matches', 'value' => (string) max($n('batting_matches'), $matches)],
                    ['label' => 'Innings', 'value' => (string) $innings],
                    ['label' => 'Not out', 'value' => (string) max(0, $innings - $outs)],
                    ['label' => 'Runs', 'value' => (string) $runs],
                    // Tappable: opens the match the highest score was made in.
                    ['label' => 'Highest', 'value' => (string) (int) ($bat->high_score ?? 0)
                        .(($t['_bests']['high_score_not_out'] ?? false) ? '*' : ''),
                        'match_id' => self::matchIdOrNull($t['_bests']['high_score_match_id'] ?? null)],
                    ['label' => 'Average', 'value' => self::num($bat?->average())],
                    ['label' => 'Strike rate', 'value' => self::num($bat?->strikeRate())],
                    ['label' => 'Balls', 'value' => (string) $balls],
                    ['label' => '30s', 'value' => (string) (int) ($bat->thirties ?? 0)],
                    ['label' => '50s', 'value' => (string) (int) ($bat->fifties ?? 0)],
                    ['label' => '100s', 'value' => (string) (int) ($bat->hundreds ?? 0)],
                    ['label' => '4s', 'value' => (string) (int) ($bat->fours ?? 0)],
                    ['label' => '6s', 'value' => (string) (int) ($bat->sixes ?? 0)],
                    ['label' => 'Ducks', 'value' => (string) $n('ducks')],
                ],
            ];
        }

        $bowlBalls = (int) ($bowl->balls ?? 0);
        $wickets = (int) ($bowl->wickets ?? 0);
        if ($bowlBalls > 0 || $wickets > 0) {
            $economy = $bowl?->economy();
            $groups[] = [
                'title' => 'Bowling',
                'lead' => ['label' => 'Wickets', 'value' => (string) $wickets],
                // An economy rate means nothing to most players as a bare decimal. On a
                // 0-15 scale with the verdict written out, it reads at a glance.
                'visual' => $economy === null ? null : [
                    'kind' => 'meter',
                    'title' => 'Economy',
                    'value' => $economy,
                    'max' => 15,
                    'caption' => $economy.' runs per over — '.match (true) {
                        $economy < 5 => 'tight',
                        $economy < 7 => 'steady',
                        $economy < 9 => 'gettable',
                        default => 'expensive',
                    },
                ],
                'stats' => [
                    ['label' => 'Matches', 'value' => (string) max($n('bowling_matches'), (int) ($bowl->innings ?? 0) > 0 ? 1 : 0)],
                    ['label' => 'Innings', 'value' => (string) (int) ($bowl->innings ?? 0)],
                    ['label' => 'Overs', 'value' => $bowl?->oversText() ?? '0.0'],
                    ['label' => 'Maidens', 'value' => (string) (int) ($bowl->maidens ?? 0)],
                    ['label' => 'Wickets', 'value' => (string) $wickets],
                    ['label' => 'Runs', 'value' => (string) (int) ($bowl->runs ?? 0)],
                    ['label' => 'Best', 'value' => $bowl?->bestText() ?? '-',
                        'match_id' => self::matchIdOrNull($t['_bests']['best_bowling']['match_id'] ?? null)],
                    ['label' => '3 wickets', 'value' => (string) (int) ($bowl->three_fers ?? 0)],
                    ['label' => '5 wickets', 'value' => (string) (int) ($bowl->five_fers ?? 0)],
                    ['label' => 'Economy', 'value' => self::num($bowl?->economy())],
                    ['label' => 'Strike rate', 'value' => self::num($bowl?->strikeRate())],
                    ['label' => 'Average', 'value' => self::num($bowl?->average())],
                    ['label' => 'Dot balls', 'value' => (string) $n('dots_bowled')],
                    ['label' => 'Wides', 'value' => (string) $n('wides')],
                    ['label' => 'No balls', 'value' => (string) $n('no_balls')],
                ],
            ];
        }

        $catches = (int) ($field->catches ?? 0);
        $runOuts = (int) ($field->run_outs ?? 0);
        $stumpings = (int) ($field->stumpings ?? 0);
        $dismissals = $catches + $runOuts + $stumpings;
        // A fielding line exists from the first match: zero catches is a record too.
        if ($dismissals > 0 || ($matches > 0 && $groups !== [])) {
            $groups[] = [
                'title' => 'Fielding',
                'lead' => ['label' => 'Dismissals', 'value' => (string) $dismissals],
                'visual' => $dismissals === 0 ? null : [
                    'kind' => 'split',
                    'title' => 'How they went',
                    'caption' => null,
                    'segments' => [
                        ['label' => 'Catches', 'value' => $catches],
                        ['label' => 'Run outs', 'value' => $runOuts],
                        ['label' => 'Stumpings', 'value' => $stumpings],
                    ],
                ],
                'stats' => [
                    ['label' => 'Matches', 'value' => (string) max($matches, 1)],
                    ['label' => 'Catches', 'value' => (string) $catches],
                    ['label' => 'Run outs', 'value' => (string) $runOuts],
                    ['label' => 'Stumpings', 'value' => (string) $stumpings],
                ],
            ];
        }

        return $groups;
    }

    /**
     * Cricket formats, by the overs a side the match was set up with. A match stores its
     * overs, not a name, so the name is read off the length: the same bands the create
     * screen's presets sit in (Gully 6, T10, T20) plus the long forms.
     */
    private const CRICKET_FORMATS = [
        ['key' => 'gully', 'label' => 'Gully', 'detail' => 'Up to 6 overs a side', 'min' => 1, 'max' => 6],
        ['key' => 't10', 'label' => 'T10', 'detail' => '7 to 10 overs a side', 'min' => 7, 'max' => 10],
        ['key' => 't20', 'label' => 'T20', 'detail' => '11 to 20 overs a side', 'min' => 11, 'max' => 20],
        ['key' => 'odi', 'label' => 'One Day', 'detail' => '21 to 50 overs a side', 'min' => 21, 'max' => 50],
        ['key' => 'test', 'label' => 'Test', 'detail' => 'More than 50 overs a side', 'min' => 51, 'max' => PHP_INT_MAX],
    ];

    /** The overs a side a match was created with, or null when it never said. */
    private static function matchOvers(?string $sportState, ?string $competition): ?int
    {
        $state = is_string($sportState) ? json_decode($sportState, true) : null;
        $overs = is_array($state) ? ($state['format']['overs'] ?? null) : null;
        if (is_numeric($overs) && (int) $overs > 0) {
            return (int) $overs;
        }
        // Older matches only carry it in the title the server wrote: "10 Over Match".
        if (is_string($competition) && preg_match('/(\d+)\s*Over/i', $competition, $m) === 1) {
            return (int) $m[1] > 0 ? (int) $m[1] : null;
        }

        return null;
    }

    /**
     * The player's cricket record cut by format, one entry per format they have finished
     * a match in, in the order of the bands. Empty when nothing is known.
     *
     * @return list<array<string, mixed>>
     */
    private function cricketFormats(string $pid): array
    {
        if ($pid === '') {
            return [];
        }
        $rows = \App\Models\PlayerMatchStat::query()
            ->join('live_matches', 'live_matches.id', '=', 'player_match_stats.match_id')
            ->whereNotNull('live_matches.completed_at')
            ->where('player_match_stats.player_id', $pid)
            ->where('player_match_stats.sport', 'cricket')
            ->orderBy('live_matches.completed_at')
            ->get([
                'player_match_stats.*',
                'live_matches.sport_state as m_sport_state',
                'live_matches.competition as m_competition',
            ]);
        if ($rows->isEmpty()) {
            return [];
        }

        $byFormat = [];
        foreach ($rows as $row) {
            $overs = self::matchOvers($row->m_sport_state, $row->m_competition);
            if ($overs === null) {
                continue;
            }
            foreach (self::CRICKET_FORMATS as $f) {
                if ($overs >= $f['min'] && $overs <= $f['max']) {
                    $byFormat[$f['key']][] = $row;
                    break;
                }
            }
        }

        $careers = app(\App\Services\Stats\PlayerCareerService::class);
        $out = [];
        foreach (self::CRICKET_FORMATS as $f) {
            $list = $byFormat[$f['key']] ?? [];
            if ($list === []) {
                continue;
            }
            [$t, $b] = $careers->cricketTotals($list);

            // Unsaved career lines, so the format reads through the very same card code
            // (and the same average / economy rules) as the whole career.
            $bat = $t['batting_innings'] > 0 ? (new PlayerCareerBatting)->forceFill([
                'innings' => $t['batting_innings'], 'runs' => $t['runs'], 'balls' => $t['balls_faced'],
                'fours' => $t['fours'], 'sixes' => $t['sixes'], 'outs' => $t['outs'],
                'high_score' => $b['high_score'], 'thirties' => $t['thirties'],
                'fifties' => $t['fifties'], 'hundreds' => $t['hundreds'],
            ]) : null;
            $bowl = $t['bowling_innings'] > 0 ? (new PlayerCareerBowling)->forceFill([
                'innings' => $t['bowling_innings'], 'balls' => $t['balls_bowled'], 'runs' => $t['runs_conceded'],
                'wickets' => $t['wickets'], 'maidens' => $t['maidens'],
                'best_wickets' => (int) ($b['best_bowling']['wickets'] ?? 0),
                'best_runs' => (int) ($b['best_bowling']['runs'] ?? 0),
                'three_fers' => $t['three_fers'], 'five_fers' => $t['five_fers'],
            ]) : null;
            $field = ($t['catches'] + $t['run_outs'] + $t['stumpings']) > 0 ? (new PlayerCareerFielding)->forceFill([
                'catches' => $t['catches'], 'run_outs' => $t['run_outs'], 'stumpings' => $t['stumpings'],
            ]) : null;

            $matches = count(array_filter($list, static fn ($r): bool => (bool) $r->played)) ?: count($list);
            $groups = $this->cricketGroups($bat, $bowl, $field, ['matches' => $matches, '_bests' => $b] + $t);
            $out[] = [
                'key' => $f['key'],
                'label' => $f['label'],
                'detail' => $f['detail'],
                'matches' => $matches,
                'headline' => [
                    ['label' => 'Matches', 'value' => (string) $matches],
                    ['label' => 'Runs', 'value' => (string) $t['runs']],
                    ['label' => 'Wickets', 'value' => (string) $t['wickets']],
                ],
                'groups' => $groups,
                // Rows are in completion order, so the first is the debut in this format.
                'debut' => self::debutPayload((int) $list[0]->match_id),
                'note' => $groups === []
                    ? 'These '.$f['label'].' matches were not scored ball by ball, so there is no batting or bowling line from them yet.'
                    : null,
            ];
        }

        return $out;
    }

    /**
     * The career wagon wheel: eight regions, each with the shots and runs the player
     * actually hit there.
     *
     * Returns null rather than an empty wheel — a ground with no dots on it says the
     * feature is broken, when the truth is that nobody placed a boundary yet.
     *
     * @return array<string,mixed>|null
     */
    private function wagon(?PlayerCareerBatting $bat): ?array
    {
        $zones = $bat?->zones;
        if (! is_array($zones) || $zones === []) {
            return null;
        }

        $out = [];
        $total = 0;
        $shots = 0;
        foreach ($zones as $z) {
            $index = (int) ($z['zone'] ?? 0);
            $runs = (int) ($z['runs'] ?? 0);
            $total += $runs;
            $shots += (int) ($z['shots'] ?? 0);
            $out[] = [
                'zone' => $index,
                'label' => PlayerCareerBatting::ZONE_LABELS[$index] ?? 'Unknown',
                'shots' => (int) ($z['shots'] ?? 0),
                'fours' => (int) ($z['fours'] ?? 0),
                'sixes' => (int) ($z['sixes'] ?? 0),
                'runs' => $runs,
            ];
        }
        if ($total <= 0) {
            return null;
        }

        // Strongest region, so the card can say in words what the drawing shows.
        $best = $out[0];
        foreach ($out as $z) {
            if ($z['runs'] > $best['runs']) {
                $best = $z;
            }
        }

        return [
            'title' => 'Where the runs go',
            'total' => $total,
            'shots' => $shots,
            'zones' => $out,
            'caption' => $best['runs'].' of these runs went '.strtolower($best['label'])
                .' — '.(int) round($best['runs'] * 100 / $total).'% of the placed boundaries.',
        ];
    }

    /**
     * The written read, if one has been generated for the player's current figures.
     *
     * @return array<string,mixed>|null
     */
    private function careerAnalysis(User $user): ?array
    {
        // A member plan feature. Checked before any model call so a plan without it costs
        // nothing — not even the after-response refresh.
        if (! app(MemberEntitlements::class)->allows($user, MemberFeature::AI_CAREER_READ)) {
            return null;
        }

        $service = app(PlayerCareerAnalysis::class);
        // Schedule the write for after this response, then serve whatever is already
        // cached. The profile is never slower than the database because of this card.
        $service->refreshAfterResponse($user, $service->facts($user));
        $written = $service->cached($user);
        if ($written === null) {
            return null;
        }

        return [
            'title' => 'The read on your game',
            'lines' => $written['lines'],
            // Named, not hidden. A reader is entitled to know which sentences on a page
            // of real figures were written by a model rather than counted.
            'source' => 'Written by Haraan AI from your own figures.',
        ];
    }

    /** Every other sport: what its own scorer actually records, and nothing more. */
    private function otherSportCareer(User $user, string $sport, int $matches): array
    {
        $label = ucwords(str_replace('_', ' ', $sport));
        $pid = (string) $user->player_id;
        $career = $pid === '' ? null : PlayerSportCareer::query()
            ->where('player_id', $pid)->where('sport', $sport)->first();

        // The rollup is the truth once a match in this sport has finished; before that the
        // squad count is all there is.
        $matches = max($matches, (int) ($career?->matches ?? 0));
        $t = is_array($career?->totals) ? $career->totals : [];
        $best = is_array($career?->bests) ? $career->bests : [];
        $n = static fn (string $k): int => (int) ($t[$k] ?? 0);
        $perMatch = fn (int $v): string => $matches > 0 ? self::num(round($v / $matches, 1)) : '-';

        $headline = [['label' => 'Matches', 'value' => (string) $matches]];
        if ($career !== null && ($career->wins + $career->losses + $career->draws) > 0) {
            $headline[] = ['label' => 'Won', 'value' => (string) $career->wins];
        }
        $groups = [];
        $split = static fn (string $title, array $segments): ?array => array_sum(array_column($segments, 'value')) > 0
            ? ['kind' => 'split', 'title' => $title, 'caption' => null, 'segments' => $segments]
            : null;

        switch ($sport) {
            case 'football':
                $headline[] = ['label' => 'Goals', 'value' => (string) $n('goals')];
                $headline[] = ['label' => 'Assists', 'value' => (string) $n('assists')];
                $groups[] = [
                    'title' => 'Attacking',
                    'lead' => ['label' => 'Goals', 'value' => (string) $n('goals')],
                    'visual' => $split('Goal involvements', [
                        ['label' => 'Goals', 'value' => $n('goals')],
                        ['label' => 'Assists', 'value' => $n('assists')],
                    ]),
                    'stats' => [
                        ['label' => 'Assists', 'value' => (string) $n('assists')],
                        ['label' => 'Involvements', 'value' => (string) ($n('goals') + $n('assists'))],
                        ['label' => 'Per match', 'value' => $matches > 0 ? self::num(round(($n('goals') + $n('assists')) / $matches, 2)) : '-'],
                        ['label' => 'Most in a match', 'value' => (string) ($best['goals'] ?? 0)],
                    ],
                ];
                if ($n('yellow_cards') + $n('red_cards') > 0) {
                    $groups[] = [
                        'title' => 'Discipline',
                        'lead' => ['label' => 'Yellow cards', 'value' => (string) $n('yellow_cards')],
                        'visual' => null,
                        'stats' => [['label' => 'Red cards', 'value' => (string) $n('red_cards')]],
                    ];
                }
                break;

            case 'basketball':
                $headline[] = ['label' => 'Points', 'value' => (string) $n('points')];
                $groups[] = [
                    'title' => 'Scoring',
                    'lead' => ['label' => 'Points per game', 'value' => $perMatch($n('points'))],
                    'visual' => $split('Where the points came from', [
                        ['label' => '2PT', 'value' => $n('two_pointers') * 2],
                        ['label' => '3PT', 'value' => $n('three_pointers') * 3],
                        ['label' => 'FT', 'value' => $n('free_throws')],
                    ]),
                    'stats' => [
                        ['label' => 'Points', 'value' => (string) $n('points')],
                        ['label' => 'Threes', 'value' => (string) $n('three_pointers')],
                        ['label' => 'Free throws', 'value' => (string) $n('free_throws')],
                        ['label' => 'Career high', 'value' => (string) ($best['points'] ?? 0)],
                    ],
                ];
                $groups[] = [
                    'title' => 'All-round',
                    'lead' => ['label' => 'Rebounds', 'value' => (string) $n('rebounds')],
                    'visual' => null,
                    'stats' => [
                        ['label' => 'Assists', 'value' => (string) $n('assists')],
                        ['label' => 'Steals', 'value' => (string) $n('steals')],
                        ['label' => 'Blocks', 'value' => (string) $n('blocks')],
                    ],
                ];
                break;

            case 'kabaddi':
                $headline[] = ['label' => 'Points', 'value' => (string) $n('points')];
                $groups[] = [
                    'title' => 'Raiding',
                    'lead' => ['label' => 'Raid points', 'value' => (string) ($n('raid_points') + $n('bonus_points'))],
                    'visual' => $split('Raid points', [
                        ['label' => 'Touch', 'value' => $n('raid_points')],
                        ['label' => 'Bonus', 'value' => $n('bonus_points')],
                    ]),
                    'stats' => [
                        ['label' => 'Raids', 'value' => (string) $n('raids')],
                        ['label' => 'Super raids', 'value' => (string) $n('super_raids')],
                        ['label' => 'Best match', 'value' => (string) ($best['points'] ?? 0)],
                    ],
                ];
                $groups[] = [
                    'title' => 'Defence',
                    'lead' => ['label' => 'Tackle points', 'value' => (string) $n('tackle_points')],
                    'visual' => null,
                    'stats' => [['label' => 'Super tackles', 'value' => (string) $n('super_tackles')]],
                ];
                break;

            case 'tennis':
                $headline[] = ['label' => 'Sets won', 'value' => (string) $n('sets_won')];
                $held = $n('service_games') > 0 ? (int) round($n('service_games_held') * 100 / $n('service_games')).'%' : '-';
                $groups[] = [
                    'title' => 'Match play',
                    'lead' => ['label' => 'Games won', 'value' => (string) $n('games_won')],
                    'visual' => null,
                    'stats' => [
                        ['label' => 'Aces', 'value' => (string) $n('aces')],
                        ['label' => 'Double faults', 'value' => (string) $n('double_faults')],
                        ['label' => 'Breaks', 'value' => (string) $n('breaks')],
                        ['label' => 'Service holds', 'value' => $held],
                    ],
                ];
                break;

            default: // volleyball, badminton, table tennis
                if ($n('points_won') + $n('games_won') > 0) {
                    $noun = SportRules::setNoun($sport) === 'Game' ? 'Games' : 'Sets';
                    $headline[] = ['label' => $noun.' won', 'value' => (string) $n('games_won')];
                    $groups[] = [
                        'title' => 'Rallies',
                        'lead' => ['label' => 'Points won', 'value' => (string) $n('points_won')],
                        'visual' => null,
                        'stats' => array_values(array_filter([
                            ['label' => 'Aces', 'value' => (string) $n('aces')],
                            $n('winners') > 0 ? ['label' => $sport === 'volleyball' ? 'Kills' : 'Winners', 'value' => (string) $n('winners')] : null,
                            $n('blocks') > 0 ? ['label' => 'Blocks', 'value' => (string) $n('blocks')] : null,
                        ])),
                    ];
                }
        }

        $note = null;
        if ($groups === []) {
            $note = $matches === 0
                ? 'No finished '.strtolower($label).' matches yet.'
                : 'No individual figures recorded in these matches — only results.';
        }

        return [
            'key' => $sport,
            'label' => $label,
            'matches' => $matches,
            'note' => $note,
            'headline' => $headline,
            'groups' => $groups,
        ];
    }

    /** A rate as it should read, or "-" when there is honestly no number yet. */
    private static function num(?float $value): string
    {
        if ($value === null) {
            return '-';
        }

        return rtrim(rtrim(number_format($value, 2, '.', ''), '0'), '.') ?: '0';
    }

    private function sportCareer(User $user): array
    {
        $sport = str_replace(' ', '_', strtolower(trim((string) ($user->primary_sport ?? 'cricket'))));
        $pid = (string) $user->player_id;

        if ($sport === 'cricket' || $sport === '') {
            return [
                'sport' => 'cricket',
                'matches' => (int) ($user->career_matches ?? 0),
                'runs' => (int) ($user->career_runs ?? 0),
                'wickets' => (int) ($user->career_wickets ?? 0),
            ];
        }

        // Matches played in THIS sport. career_matches is written by the cricket ball-log
        // replay, so it is always 0 for a footballer no matter how many games they play.
        $matches = $pid === '' ? 0 : LiveMatch::query()
            ->whereRaw('lower(sport) = ?', [$sport])
            ->finished()
            ->where(function ($q) use ($pid): void {
                $q->where('home_squad', 'like', '%"'.$pid.'"%')
                    ->orWhere('away_squad', 'like', '%"'.$pid.'"%');
            })
            ->count();

        if ($sport === 'football') {
            $tally = function (string $kind) use ($user): int {
                return (int) MatchEvent::query()
                    ->where('player_id', $user->id)
                    ->where('kind', $kind)
                    ->count();
            };

            return [
                'sport' => 'football',
                'matches' => $matches,
                // Own goals deliberately excluded — they move the opposition's score and
                // are not the player's goal tally.
                'goals' => $tally(MatchEvent::GOAL),
                'assists' => $tally(MatchEvent::ASSIST),
            ];
        }

        // Badminton (and anything newer): points are recorded per side, so there is no
        // honest per-player figure to show yet.
        return [
            'sport' => $sport,
            'matches' => $matches,
        ];
    }

    /**
     * Real, earned achievements — now persisted badges (player_badges), so each carries the
     * moment it unlocked. Definitions come from /control → Rewards → Badges; the ten original
     * keys, icons and tiers are kept, and locked ones still carry a "progress" hint.
     */
    private function buildAchievements(?string $pid, User $user): array
    {
        return app(BadgeService::class)->forProfile($user);
    }

    /**
     * Create / complete the ActionBoard player profile. The saving hook on the
     * User model mints a structured Player ID once state + district are present.
     * POST /api/players/profile
     */
    public function saveProfile(Request $request): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $sports = array_keys(User::SPORT_REQUIRED_ATTRS);

        $validated = $request->validate([
            'name' => ['required', 'string', 'max:255'],
            // Nullable so older clients (and existing accounts) keep saving fine — the
            // app asks for one, but a profile without a handle is still valid.
            'username' => ['nullable', 'string', 'max:30'],
            'state' => ['required', 'string', 'max:255'],
            'district' => ['required', 'string', 'max:255'],
            // Multi-sport: the chosen sport drives which attributes are required (below).
            'primary_sport' => ['required', 'string', 'in:'.implode(',', $sports)],
            'sport_attributes' => ['required', 'array'],
            // Crex-style "About" fields — optional so older clients still work.
            'gender' => ['nullable', 'string', 'in:Male,Female,Other'],
            'date_of_birth' => ['nullable', 'date'],
            'birth_place' => ['nullable', 'string', 'max:255'],
            'height' => ['nullable', 'string', 'max:50'],
            'nationality' => ['nullable', 'string', 'max:100'],
            // Instagram-style account privacy, chosen at profile creation. Private hides the
            // player's posts from the public Home feed (and their profile from the public).
            // Nullable so older clients that never send it keep their current setting.
            'is_private' => ['nullable', 'boolean'],
        ]);

        // Handle: validated here rather than via a `unique:` rule so the shape complaint
        // and the taken complaint come back as distinct, specific messages. Re-checked on
        // save even though the app checks availability live — the live check is a
        // courtesy, this is the guarantee (two people can claim the same handle between
        // one keystroke and the next).
        $username = User::normalizeUsername($validated['username'] ?? null);
        if ($username !== '') {
            if ($reason = User::usernameRejection($username)) {
                throw ValidationException::withMessages(['username' => $reason]);
            }
            if (! User::usernameIsFree($username, (int) $user->id)) {
                throw ValidationException::withMessages(['username' => 'That username is already taken.']);
            }
        }

        $sport = $validated['primary_sport'];
        $attrsIn = $validated['sport_attributes'];

        // Keep only this sport's known keys, and require each to be a non-empty string.
        $attrs = [];
        foreach (User::SPORT_REQUIRED_ATTRS[$sport] as $key) {
            $value = is_string($attrsIn[$key] ?? null) ? trim($attrsIn[$key]) : '';
            if ($value === '') {
                throw ValidationException::withMessages([
                    "sport_attributes.$key" => "Missing $key for $sport.",
                ]);
            }
            $attrs[$key] = mb_substr($value, 0, 100);
        }

        // Map the chosen state/district onto the canonical org tree so the user
        // gets a home organization (drives district leaderboards + future scoping).
        $orgId = OrganizationResolver::districtUnitId($validated['state'], $validated['district']);

        $user->update([
            'name' => $validated['name'],
            // Never clear an existing handle just because a client omitted the field.
            'username' => $username !== '' ? $username : $user->username,
            'state' => $validated['state'],
            'district' => $validated['district'],
            'organization_id' => $orgId,
            'primary_sport' => $sport,
            'sport_attributes' => $attrs,
            // Mirror cricket into the legacy columns so existing screens/leaderboards keep working.
            'player_role' => $sport === 'Cricket' ? $attrs['role'] : $user->player_role,
            'batting_style' => $sport === 'Cricket' ? $attrs['batting'] : $user->batting_style,
            'bowling_style' => $sport === 'Cricket' ? $attrs['bowling'] : $user->bowling_style,
            'gender' => $validated['gender'] ?? $user->gender,
            'date_of_birth' => $validated['date_of_birth'] ?? $user->date_of_birth,
            'birth_place' => $validated['birth_place'] ?? $user->birth_place,
            'height' => $validated['height'] ?? $user->height,
            'nationality' => $validated['nationality'] ?? $user->nationality,
            // Public account = posts eligible for the Home feed. Only touched when the
            // client actually sends the choice, so an omitted field never flips privacy.
            'privacy_public_profile' => $request->has('is_private')
                ? ! $request->boolean('is_private')
                : $user->privacy_public_profile,
            'is_guest' => false,
        ]);

        // Mirror the home org into the membership pivot as the primary unit.
        if ($orgId !== null) {
            $user->organizations()->syncWithoutDetaching([$orgId => ['is_primary' => true]]);
        }
        $user->refresh();

        return response()->json([
            'message' => 'Player profile saved',
            'player_id' => $user->player_id,
            'username' => $user->username,
            'profile_complete' => $user->isActionboardProfileComplete(),
            'name' => $user->name,
            'state' => $user->state,
            'district' => $user->district,
            'primary_sport' => $user->primary_sport,
            'sport_attributes' => $user->sport_attributes,
            'is_private' => ! $user->privacy_public_profile,
            'about' => $this->aboutPayload($user),
        ]);
    }

    /**
     * Inline edit of just the display name + bio (the profile's Edit button). Lighter than
     * saveProfile, which requires the full setup payload (state/district/sport/attributes).
     * POST /api/players/profile/basics
     */
    public function updateBasics(Request $request): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $validated = $request->validate([
            'name' => ['required', 'string', 'max:255'],
            'bio' => ['nullable', 'string', 'max:160'],
        ]);

        $user->update([
            'name' => trim($validated['name']),
            'bio' => isset($validated['bio']) ? trim((string) $validated['bio']) : null,
        ]);

        return response()->json([
            'name' => $user->name,
            'bio' => $user->bio,
        ]);
    }

    /**
     * Upload / replace the logged-in player's profile photo.
     * POST /api/players/avatar  (multipart: avatar=<image>)
     */
    public function uploadAvatar(Request $request): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        // 12 MB: older app builds send the camera original untouched (6–8 MB is normal), and a
        // 4 MB cap turned those players away with a 422. It is shrunk below either way.
        $request->validate([
            'avatar' => ['required', 'image', 'mimes:jpg,jpeg,png,webp', 'max:12288'],
        ]);

        // Replace any previous upload so we don't orphan files on the public disk.
        $previous = $user->avatar;
        if (is_string($previous) && str_starts_with($previous, '/storage/')) {
            Storage::disk('public')
                ->delete(substr($previous, strlen('/storage/')));
        }

        // A profile photo is never shown bigger than 1080px: store that, upright, not the
        // camera's 4000px original that every screen showing it would download.
        $file = $request->file('avatar');
        [$bytes, $mime] = \App\Services\PlayerAvatarMaker::shrink(
            (string) file_get_contents($file->getRealPath()),
            $file->getMimeType() ?: 'image/jpeg',
            1080,
        );
        $ext = match ($mime) { 'image/png' => 'png', 'image/webp' => 'webp', default => 'jpg' };
        $path = 'avatars/'.\Illuminate\Support\Str::random(40).'.'.$ext;
        Storage::disk('public')->put($path, $bytes);
        $url = '/storage/'.$path;

        $user->update(['avatar' => $url]);

        return response()->json([
            'message' => 'Profile photo updated',
            'avatar' => $url,
            'url' => $url,
        ]);
    }

    /**
     * Whether this player may (still) make their AI avatar, and whether setup insists on it.
     * The app reads these instead of its own idea of the rules.
     *
     * @return array{enabled: bool, required: bool, can_make: bool}
     */
    private function avatarSetup(User $user): array
    {
        $maker = app(\App\Services\PlayerAvatarMaker::class);
        $enabled = $maker->enabled();

        return [
            'enabled' => $enabled,
            'required' => $enabled && PlatformRules::bool('player_avatar.required'),
            'can_make' => $enabled && ! $maker->locked($user) && ! $maker->waiting($user),
            // Their photo is in and the avatar is on its way.
            'waiting' => $maker->waiting($user),
            // Why the last photo couldn't be used, shown when they are asked for another.
            'problem' => $enabled && ($last = $maker->status($user))['status'] === 'failed' ? ($last['error'] ?? null) : null,
        ];
    }

    /**
     * POST /api/players/player-avatar — a front-face photo in, the AI avatar out.
     * One-time: once made, only /control can let the player make it again.
     */
    public function makePlayerAvatar(Request $request): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $request->validate([
            'photo' => ['required', 'image', 'mimes:jpg,jpeg,png,webp', 'max:12288'], // 12 MB
        ]);

        // The photo is checked here (a few seconds) and the avatar is made on the "avatars"
        // queue; the app polls GET /player-avatar and gets a push when it is ready.
        $result = app(\App\Services\PlayerAvatarMaker::class)->queue($user, $request->file('photo'));
        if (! $result['ok']) {
            return response()->json(['error' => $result['error'] ?? 'Could not make the avatar.'], $result['status'] ?? 422);
        }

        $user->refresh();

        // Builds before 1.0.93 wait for the finished avatar in this response and know no 202.
        // A 503 with a sentence is what they show — and their setup lets the player carry on.
        if (! $request->boolean('async')) {
            return response()->json([
                'error' => app(\App\Services\PlayerAvatarMaker::class)->acceptedMessage(),
            ], 503);
        }

        return response()->json([
            'status' => 'making',
            'message' => app(\App\Services\PlayerAvatarMaker::class)->acceptedMessage(),
            'player_avatar' => $user->player_avatar,
            'avatar' => $user->avatar,
            'avatar_setup' => $this->avatarSetup($user),
        ], 202);
    }

    /**
     * GET /api/players/player-avatar — where the avatar stands: making | ready | failed | none.
     */
    public function playerAvatarStatus(Request $request): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $status = app(\App\Services\PlayerAvatarMaker::class)->status($user);

        return response()->json([
            'status' => $status['status'],
            'error' => $status['error'] ?? null,
            'player_avatar' => $user->player_avatar,
            'avatar' => $user->avatar,
            'avatar_setup' => $this->avatarSetup($user),
        ]);
    }

    /**
     * The Crex-style "About" block for a user.
     */
    private function aboutPayload(User $user): array
    {
        return [
            'gender' => $user->gender,
            'date_of_birth' => $user->date_of_birth?->format('Y-m-d'),
            'birth_place' => $user->birth_place,
            'height' => $user->height,
            'nationality' => $user->nationality,
        ];
    }

    /**
     * Resolve a registered player by their member ID.
     * GET /api/players/lookup?playerId=HRN00042
     */
    public function lookup(Request $request): JsonResponse
    {
        $playerId = trim((string) $request->query('playerId', ''));
        if ($playerId === '') {
            return response()->json(['error' => 'playerId is required'], 422);
        }

        // Accepts EITHER a Player ID or a username, so the old exact-ID flow keeps
        // working while a handle (with or without a leading @) resolves the same way.
        $handle = User::normalizeUsername(ltrim($playerId, '@'));

        $user = User::query()
            ->where('is_guest', false)
            ->where(function ($q) use ($playerId, $handle): void {
                $q->where('player_id', $playerId);
                if ($handle !== '') {
                    $q->orWhere('username', $handle);
                }
            })
            ->first();

        if ($user === null) {
            return response()->json(['error' => 'No player with that ID'], 404);
        }

        return response()->json($this->playerCard($user));
    }

    /**
     * Is this handle free? GET /api/players/username-available?username=…
     *
     * Answers shape and availability separately so the app can say WHY, rather than
     * greying out a button. Never reveals anything about the holder of a taken handle.
     */
    public function usernameAvailable(Request $request): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        $raw = (string) $request->query('username', '');
        $normalized = User::normalizeUsername(ltrim(trim($raw), '@'));

        if ($normalized === '') {
            return response()->json(['available' => false, 'reason' => 'Enter a username.'], 200);
        }
        if ($reason = User::usernameRejection($normalized)) {
            return response()->json(['available' => false, 'username' => $normalized, 'reason' => $reason], 200);
        }

        $free = User::usernameIsFree($normalized, $user instanceof User ? (int) $user->id : null);

        return response()->json([
            'available' => $free,
            'username' => $normalized,
            'reason' => $free ? null : 'That username is already taken.',
        ]);
    }

    /**
     * Find players to add to a squad. GET /api/players/search?q=…
     *
     * This is the reason usernames exist: before it, building a side meant typing each
     * teammate's Player ID (HRN-000123) from memory. Matches username first (prefix,
     * then contains), then name, then an exact Player ID.
     *
     * Honours `privacy_discoverable`: a player who has opted out never appears here.
     * They can still be added by their exact Player ID, which only someone they gave it
     * to would know.
     */
    public function search(Request $request): JsonResponse
    {
        $q = trim((string) $request->query('q', ''));
        if (mb_strlen($q) < 2) {
            return response()->json(['results' => []]);
        }

        $handle = User::normalizeUsername(ltrim($q, '@'));
        $escaped = str_replace(['\\', '%', '_'], ['\\\\', '\%', '\_'], $handle);
        $like = '%'.$escaped.'%';
        $prefix = $escaped.'%';

        $me = $request->attributes->get('auth_user');
        // The social search hides the viewer; the squad picker opts in, because the
        // person creating a match is usually playing in it.
        $includeSelf = $request->boolean('include_self');

        $rows = User::query()
            ->where('is_guest', false)
            ->where(function ($sub): void {
                // Opted-out players are excluded, but the column is nullable on every
                // account created before the privacy toggles shipped — treat null as
                // discoverable so the directory isn't empty.
                $sub->whereNull('privacy_discoverable')->orWhere('privacy_discoverable', true);
            })
            // ESCAPE is explicit: SQLite has no default escape character, so without it
            // `\_` matched only a literal backslash and every handle with an underscore
            // was unfindable.
            ->where(function ($sub) use ($like, $q): void {
                $sub->whereRaw("username LIKE ? ESCAPE '\\'", [$like])
                    ->orWhereRaw("name LIKE ? ESCAPE '\\'", [$like])
                    ->orWhereRaw('UPPER(player_id) = ?', [mb_strtoupper($q)]);
            })
            ->when($me instanceof User && ! $includeSelf, fn ($query) => $query->where('id', '!=', $me->id))
            // Prefix matches on the handle first — typing "vir" should surface @virat
            // before someone whose surname merely contains those letters.
            ->orderByRaw("CASE WHEN username LIKE ? ESCAPE '\\' THEN 0 WHEN username IS NOT NULL THEN 1 ELSE 2 END", [$prefix])
            ->orderByDesc('ranked_xp')
            ->limit(20)
            ->get();

        return response()->json([
            'results' => $this->playerCards($rows, $me instanceof User ? $me : null),
        ]);
    }

    /**
     * "Players to follow" — the photo cards on the ActionBoard Live tab and Home feed.
     *
     * Everything about the row is /control's (Platform rules → Players to follow): where
     * it shows, its heading, how many, the order, the filters and the pinned
     * players. Runs and wickets are the users.career_* totals, which CareerBattingService
     * rebuilds from the ball log on every completed match.
     */
    public function spotlight(Request $request): JsonResponse
    {
        $me = $request->attributes->get('auth_user');
        $viewer = $me instanceof User ? $me : null;
        $limit = PlatformRules::int('player_cards.count');

        // Pinned first, in the order /control typed them. The filters don't apply to them.
        $pinned = collect(preg_split('/[\s,]+/', PlatformRules::string('player_cards.pinned')) ?: [])
            ->filter()
            ->map(fn (string $ref) => $this->resolvePlayer($ref))
            ->filter(fn (?User $u) => $u !== null && $u->id !== $viewer?->id && ! $u->is_guest)
            ->unique('id')
            ->values();

        $followed = $viewer !== null && PlatformRules::bool('player_cards.hide_followed')
            ? $viewer->following()->pluck('users.id')->all()
            : [];

        $photoOnly = PlatformRules::bool('player_cards.photo_only');
        $taken = $pinned->pluck('id')->merge($followed)->all();
        $reasons = [];
        // Everyone the row may show: real, discoverable players other than the viewer, not
        // already on the row and not already followed.
        $pool = fn () => User::query()
            ->where('is_guest', false)
            ->whereNotNull('player_id')
            ->where(fn ($sub) => $sub->whereNull('privacy_discoverable')->orWhere('privacy_discoverable', true))
            ->when($viewer !== null, fn ($q) => $q->where('id', '!=', $viewer->id))
            ->whereNotIn('id', $taken);
        $room = fn (): int => max(0, $limit - $pinned->count() - count($reasons));
        // Whether a player has a face to show: a stored avatar whose file is gone counts as none.
        $faces = [];
        $hasFace = function (User $u) use (&$faces): bool {
            return $faces[$u->id] ??= self::avatarFileExists($u->avatar);
        };
        // The groups in order, each a ranked list: [reason, players].
        $groups = [];

        // 1. People the viewer may know: in their phone book (the app sends the player ids it
        //    matched; nothing is stored), following them, or followed by people they follow.
        if ($viewer !== null) {
            $contactIds = collect((array) $request->input('contacts', []))
                ->filter(fn ($v) => is_string($v) && $v !== '')->take(500)->values()->all();
            $contacts = $contactIds === [] ? [] : User::query()->whereIn('player_id', $contactIds)->pluck('id')->all();
            $followsMe = DB::table('player_follows')->where('followee_id', $viewer->id)->pluck('follower_id')->all();
            $iFollow = $viewer->following()->pluck('users.id')->all();
            $mutuals = $iFollow === [] ? [] : DB::table('player_follows')
                ->whereIn('follower_id', $iFollow)
                ->selectRaw('followee_id, COUNT(*) AS n')
                ->groupBy('followee_id')
                ->pluck('n', 'followee_id')
                ->all();
            $score = [];
            foreach ($contacts as $id) {
                $score[$id] = ($score[$id] ?? 0) + 1000;
            }
            foreach ($followsMe as $id) {
                $score[$id] = ($score[$id] ?? 0) + 500;
            }
            foreach ($mutuals as $id => $n) {
                $score[$id] = ($score[$id] ?? 0) + 10 * (int) $n;
            }
            if ($score !== []) {
                $groups[] = ['known', $pool()->whereIn('id', array_keys($score))->get()
                    ->sortByDesc(fn (User $u) => $score[$u->id])->values()];
            }
        }

        // 2. Popular: the most followed players.
        $minFollowers = PlatformRules::int('player_cards.popular_min_followers');
        if ($minFollowers > 0) {
            $groups[] = ['popular', $pool()
                ->withCount('followers')
                ->has('followers', '>=', $minFollowers)
                ->orderByDesc('followers_count')
                ->limit($limit * 3 + 20)
                ->get()];
        }

        // 3. Everyone else, by /control's order; the match minimum applies to these strangers only.
        $order = PlatformRules::string('player_cards.order');
        $minMatches = PlatformRules::int('player_cards.min_matches');
        $ranked = fn (array $skip) => $pool()->whereNotIn('id', $skip)
            ->when($minMatches > 0, fn ($q) => $q->where('career_matches', '>=', $minMatches))
            ->when($order === 'runs', fn ($q) => $q->orderByDesc('career_runs'))
            ->when($order === 'wickets', fn ($q) => $q->orderByDesc('career_wickets'))
            ->when($order === 'all_round', fn ($q) => $q->orderByRaw('(COALESCE(career_runs, 0) + 20 * COALESCE(career_wickets, 0)) DESC'))
            ->when($order === 'xp', fn ($q) => $q->orderByDesc('ranked_xp'))
            ->when($order === 'matches', fn ($q) => $q->orderByDesc('career_matches'))
            ->orderByDesc('ranked_xp');
        // Newcomers: players who joined in the last few days get a spot of their own, before
        // other strangers and whatever their matches, so a fresh signup is seen and followed.
        $newDays = PlatformRules::int('player_cards.new_days');
        if ($newDays > 0) {
            $groups[] = ['joined', $pool()
                ->where('created_at', '>=', now()->subDays($newDays))
                ->orderByDesc('created_at')
                ->limit($limit * 2 + 10)
                ->get()];
        }
        // Over-fetch: dead photo files count as no photo, and a mixed row draws from a wider pool.
        $groups[] = ['photo', $ranked($taken)->whereNotNull('avatar')->where('avatar', '!=', '')->limit($limit * 3 + 20)->get()];
        if (! $photoOnly) {
            $groups[] = ['new', $ranked($taken)->limit($limit * 3 + 20)->get()];
        }

        // Mixed (the default): every load draws a different handful from each group, so a pull
        // to refresh brings new faces. The group order and faces-first below still hold.
        if (PlatformRules::bool('player_cards.mix')) {
            $groups = array_map(fn (array $g) => [$g[0], $g[1]->shuffle()->values()], $groups);
        }

        // Faces first: every player with a photo, group by group, before any blank tile — a
        // contact without a photo waits behind a stranger with one. Blank tiles then fill what
        // is left in the same group order, unless the row is photo-only.
        foreach ($photoOnly ? [true] : [true, false] as $wantFace) {
            foreach ($groups as [$reason, $users]) {
                foreach ($users as $u) {
                    if ($room() <= 0) {
                        break 3;
                    }
                    if (in_array($u->id, $taken, true) || $hasFace($u) !== $wantFace) {
                        continue;
                    }
                    $taken[] = $u->id;
                    // A stranger with a dead photo file reads as new, not photo.
                    $reasons[$u->id] = [$u, $reason === 'photo' && ! $wantFace ? 'new' : $reason];
                }
            }
        }

        $players = $pinned->concat(collect($reasons)->map(fn (array $r) => $r[0])->values())->take($limit)->values();
        $entitlements = app(MemberEntitlements::class);
        // Each player's career in their own main sport, read once for the whole row.
        $careers = PlayerSportCareer::query()
            ->whereIn('player_id', $players->pluck('player_id')->filter()->all())
            ->get()
            ->keyBy(fn (PlayerSportCareer $c) => $c->player_id.'|'.$c->sport);
        $cards = collect($this->playerCards($players, $viewer))
            ->map(fn (array $card, int $i) => array_merge([
                // A guest has no follow state; null is what the app reads as "sign in to follow".
                'is_following' => $viewer === null ? null : $card['is_following'],
            ], $card, [
                'is_following' => $viewer === null ? null : $card['is_following'],
                // The two numbers under the name, in the language of the player's own sport.
                'stats' => self::spotlightStats($players[$i], $careers),
                // Why this card is here: pinned, known (contact / follows you / mutuals),
                // popular, photo or new.
                'reason' => isset($reasons[$players[$i]->id]) ? $reasons[$players[$i]->id][1] : 'pinned',
                // A photo whose file is gone is no photo: the app then draws its default
                // player picture instead of an empty tile with a letter on it.
                'avatar' => self::avatarFileExists($card['avatar'] ?? null) ? $card['avatar'] : null,
                'runs' => (int) ($players[$i]->career_runs ?? 0),
                'wickets' => (int) ($players[$i]->career_wickets ?? 0),
                // Pro / Hero mark — the same rule as the profile's member_badge: the plan code
                // only while that plan includes the badge.
                'member_badge' => $entitlements->allows($players[$i], MemberFeature::PROFILE_MEMBER_BADGE)
                    ? $entitlements->for($players[$i])->plan->code
                    : null,
            ]))
            ->all();

        return response()->json([
            'title' => PlatformRules::string('player_cards.title'),
            'live_enabled' => PlatformRules::bool('player_cards.live_enabled'),
            'home_enabled' => PlatformRules::bool('player_cards.home_enabled'),
            'players' => $cards,
        ]);
    }

    /**
     * The two numbers a "Players to follow" card shows, chosen by the player's main sport:
     * cricket R/W, football G/A, basketball PTS/REB, kabaddi PTS/TKL, and for every other sport
     * (badminton, tennis, volleyball…) matches Won/Lost. Zeros are shown as zeros.
     *
     * @param  \Illuminate\Support\Collection<string, PlayerSportCareer>  $careers  keyed "player_id|sport"
     * @return array<int, array{label: string, value: int}>
     */
    private static function spotlightStats(User $player, \Illuminate\Support\Collection $careers): array
    {
        $sport = str_replace(' ', '_', strtolower(trim((string) $player->primary_sport))) ?: 'cricket';
        if ($sport === 'cricket') {
            return [
                ['label' => 'R', 'value' => (int) ($player->career_runs ?? 0)],
                ['label' => 'W', 'value' => (int) ($player->career_wickets ?? 0)],
            ];
        }

        $career = $careers->get($player->player_id.'|'.$sport);
        $t = is_array($career?->totals) ? $career->totals : [];
        $n = static fn (string $k): int => (int) ($t[$k] ?? 0);

        return match ($sport) {
            'football' => [['label' => 'G', 'value' => $n('goals')], ['label' => 'A', 'value' => $n('assists')]],
            'basketball' => [['label' => 'PTS', 'value' => $n('points')], ['label' => 'REB', 'value' => $n('rebounds')]],
            'kabaddi' => [['label' => 'PTS', 'value' => $n('points')], ['label' => 'TKL', 'value' => $n('tackle_points')]],
            default => [
                ['label' => 'Won', 'value' => (int) ($career?->wins ?? 0)],
                ['label' => 'Lost', 'value' => (int) ($career?->losses ?? 0)],
            ],
        };
    }

    /**
     * Whether an avatar value points at something that can actually be shown. A remote URL is
     * trusted; an uploaded one ("/storage/avatars/x.png" or "avatars/x.png") must still exist
     * on the public disk — a deleted or never-synced file otherwise shows as a broken tile.
     */
    private static function avatarFileExists(?string $avatar): bool
    {
        $avatar = trim((string) $avatar);
        if ($avatar === '') {
            return false;
        }
        if (preg_match('#^https?://#i', $avatar) === 1 && ! str_contains($avatar, '/storage/')) {
            return true;
        }
        $path = ltrim((string) preg_replace('#^(https?://[^/]+)?/?storage/#i', '', $avatar), '/');

        return $path !== '' && \Illuminate\Support\Facades\Storage::disk('public')->exists($path);
    }

    /**
     * Follow a player.
     *
     * Idempotent and self-reporting: the response always carries the resulting
     * state and follower count, so the client can settle the button from the
     * server's answer instead of guessing — which is what stops a double-tap on a
     * slow connection leaving the UI out of sync with the database.
     */
    public function follow(Request $request, string $playerId): JsonResponse
    {
        $me = $request->attributes->get('auth_user');

        if (! $me instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $target = $this->resolvePlayer($playerId);

        if ($target === null) {
            return response()->json(['error' => 'Player not found'], 404);
        }

        $wasFollowing = $me->following()->whereKey($target->id)->exists();
        if (! $me->follow($target)) {
            return response()->json([
                'error' => $target->id === $me->id
                    ? 'You cannot follow yourself'
                    : 'That account cannot be followed',
            ], 422);
        }
        if (! $wasFollowing) {
            app(\App\Services\Social\SocialNotifier::class)->followed($me, $target);
        }

        return response()->json($this->followState($target, $me));
    }

    public function unfollow(Request $request, string $playerId): JsonResponse
    {
        $me = $request->attributes->get('auth_user');

        if (! $me instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $target = $this->resolvePlayer($playerId);

        if ($target === null) {
            return response()->json(['error' => 'Player not found'], 404);
        }

        $me->unfollow($target);

        return response()->json($this->followState($target, $me));
    }

    /** Who follows this player. */
    /**
     * Block a player. Instant and private: no review, no notification to them. The
     * model tears down the follow rows in both directions, so this also answers
     * "why did my follower count drop".
     */
    public function block(Request $request, string $playerId): JsonResponse
    {
        $me = $request->attributes->get('auth_user');

        if (! $me instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $target = $this->resolvePlayer($playerId);

        if ($target === null) {
            return response()->json(['error' => 'Player not found'], 404);
        }

        if (! $me->block($target)) {
            return response()->json(['error' => 'You cannot block yourself'], 422);
        }

        return response()->json([
            'player_id' => $target->player_id,
            'is_blocked' => true,
            // Both sides were severed, so the client's cached follow state is now wrong.
            'is_following' => false,
            'follows_me' => false,
            'followers_count' => $target->followers()->count(),
        ]);
    }

    /**
     * POST /api/players/{player}/feed-mute — `{ muted: true|false }`. Stops (or restarts)
     * this player's posts and stories in the viewer's Home feed. Private: the other player
     * is never told, and follow / messaging are untouched. Returns the settled state.
     */
    public function feedMute(Request $request, string $playerId): JsonResponse
    {
        $me = $request->attributes->get('auth_user');
        if (! $me instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }
        $target = $this->resolvePlayer($playerId);
        if ($target === null) {
            return response()->json(['error' => 'Player not found'], 404);
        }
        if ((int) $target->id === (int) $me->id) {
            return response()->json(['error' => 'You cannot mute yourself'], 422);
        }

        $muted = $request->boolean('muted', true);
        $table = DB::table('player_feed_mutes');
        if ($muted) {
            $table->insertOrIgnore([
                'user_id' => $me->id, 'muted_user_id' => $target->id,
                'created_at' => now(), 'updated_at' => now(),
            ]);
        } else {
            $table->where('user_id', $me->id)->where('muted_user_id', $target->id)->delete();
        }

        return response()->json(['player_id' => $target->player_id, 'feed_muted' => $muted]);
    }

    /** Lift a block. Follows are not restored — following again is a fresh decision. */
    public function unblock(Request $request, string $playerId): JsonResponse
    {
        $me = $request->attributes->get('auth_user');

        if (! $me instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $target = $this->resolvePlayer($playerId);

        if ($target === null) {
            return response()->json(['error' => 'Player not found'], 404);
        }

        $me->unblock($target);

        return response()->json([
            'player_id' => $target->player_id,
            'is_blocked' => false,
            'is_following' => $me->isFollowing($target),
            'follows_me' => $target->isFollowing($me),
            'followers_count' => $target->followers()->count(),
        ]);
    }

    /**
     * Report a player to the moderation queue.
     *
     * One OPEN report per pair: re-reporting the same person while the first is still
     * unreviewed updates that report rather than filling the queue with duplicates a
     * moderator has to read through. The response is the same either way, so the
     * reporter never learns whether their earlier report is still open.
     */
    public function report(Request $request, string $playerId): JsonResponse
    {
        $me = $request->attributes->get('auth_user');

        if (! $me instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $target = $this->resolvePlayer($playerId);

        if ($target === null) {
            return response()->json(['error' => 'Player not found'], 404);
        }

        if ((int) $target->id === (int) $me->id) {
            return response()->json(['error' => 'You cannot report yourself'], 422);
        }

        $data = $request->validate([
            'reason' => ['required', 'string', Rule::in(PlayerReport::REASONS)],
            'details' => ['nullable', 'string', 'max:1000'],
        ]);

        PlayerReport::updateOrCreate(
            [
                'reporter_id' => $me->id,
                'reported_id' => $target->id,
                'status' => 'open',
            ],
            [
                'reason' => $data['reason'],
                'details' => $data['details'] ?? null,
            ],
        );

        return response()->json(['reported' => true]);
    }

    public function followers(Request $request, string $playerId): JsonResponse
    {
        return $this->followList($request, $playerId, 'followers');
    }

    /** Who this player follows. */
    public function following(Request $request, string $playerId): JsonResponse
    {
        return $this->followList($request, $playerId, 'following');
    }

    /**
     * GET /api/players/{player}/posts — the player's photo grid, newest first. Public:
     * anyone who can see the profile can see the posts. [mine] tells the client whether
     * to offer delete on each cell.
     */
    public function posts(Request $request, string $playerId): JsonResponse
    {
        $target = $this->resolvePlayer($playerId);
        if ($target === null) {
            return response()->json(['error' => 'Player not found'], 404);
        }

        $me = $request->attributes->get('auth_user');
        $mine = $me instanceof User && $me->id === $target->id;

        // Moderated posts: a hidden one stays on its author's own grid (marked, so they know it
        // left the feed); a removed one is gone for everybody.
        $posts = PlayerPost::query()
            ->where('user_id', $target->id)
            ->when($mine,
                fn ($q) => $q->where('status', '!=', PlayerPost::STATUS_REMOVED),
                fn ($q) => $q->visible())
            ->orderByDesc('id')
            ->limit(120)
            ->get();

        return response()->json([
            'results' => $posts->map(fn (PlayerPost $p) => [
                'id' => (int) $p->id,
                'image' => $p->image_path,
                'caption' => $p->caption,
                'created_at' => $p->created_at?->toIso8601String(),
                'mine' => $mine,
                'status' => $p->status ?? PlayerPost::STATUS_VISIBLE,
            ])->values(),
        ]);
    }

    /**
     * GET /api/players/{player}/tournaments — the tournaments this player hosts, for the
     * profile's Tournaments tab. Public, like the rest of a profile; `mine` marks the host.
     */
    public function tournaments(Request $request, string $playerId): JsonResponse
    {
        $target = $this->resolvePlayer($playerId);
        if ($target === null) {
            return response()->json(['error' => 'Player not found'], 404);
        }

        $me = $request->attributes->get('auth_user');

        return response()->json([
            'results' => TournamentsController::listForHost($target, $me instanceof User ? $me : null),
        ]);
    }

    /**
     * GET /api/players/{player}/trophies — the profile's Trophies tab: match awards this
     * player won (best batter, best bowler, top scorer…), newest first. Public, like the rest
     * of a profile.
     */
    public function trophies(string $playerId): JsonResponse
    {
        $target = $this->resolvePlayer($playerId);
        if ($target === null) {
            return response()->json(['error' => 'Player not found'], 404);
        }

        return response()->json(app(\App\Services\Stats\PlayerTrophies::class)->forPlayer((string) $target->player_id));
    }

    /**
     * GET /api/players/{player}/milestones — the profile's Milestones tab: every career mark
     * and match feat this player has reached (newest first) and the road to each next mark.
     */
    public function milestones(string $playerId): JsonResponse
    {
        $target = $this->resolvePlayer($playerId);
        if ($target === null) {
            return response()->json(['error' => 'Player not found'], 404);
        }

        return response()->json(app(\App\Services\Stats\CricketMilestones::class)->forPlayer((string) $target->player_id));
    }

    /**
     * PUT /api/players/me/badges/showcase {keys: [..]} — pin up to three earned badges to the
     * top of the profile, in order. An empty list unpins them (the rarest show instead).
     */
    public function setBadgeShowcase(Request $request): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }
        $data = $request->validate([
            'keys' => ['present', 'array', 'max:'.BadgeService::SHOWCASE_SIZE],
            'keys.*' => ['string', 'max:40'],
        ]);

        try {
            $showcase = app(BadgeService::class)->setShowcase($user, $data['keys']);
        } catch (\InvalidArgumentException $e) {
            return response()->json(['error' => $e->getMessage()], 422);
        }

        return response()->json(['badge_showcase' => $showcase]);
    }

    /**
     * GET /api/players/{player}/badges — the profile's Badges tab: one milestone ladder per
     * sport and figure, with the player's real value against the next rung.
     */
    public function badges(string $playerId): JsonResponse
    {
        $target = $this->resolvePlayer($playerId);
        if ($target === null) {
            return response()->json(['error' => 'Player not found'], 404);
        }
        if (! PlatformRules::bool('player_profile.badges_enabled')) {
            return response()->json(['unlocked' => 0, 'total' => 0, 'ladders' => []]);
        }

        return response()->json(app(BadgeService::class)->ladders($target));
    }

    /**
     * POST /api/players/posts — add a photo post (one or many images = carousel).
     *
     * Accepts `images[]` (multi) or a single `image` (older clients). The first image is the
     * cover, stored on `player_posts.image_path` so pre-carousel readers keep working; every
     * image also gets a `post_images` row in order.
     */
    public function storePost(Request $request): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        if ($blocked = HomeFeed::postingBlockedReason($user)) {
            return response()->json(['error' => $blocked], 403);
        }

        $request->validate([
            'images' => ['sometimes', 'array', 'max:'.\App\Support\PlatformRules::int('home_feed.max_images')],
            'images.*' => ['image', 'mimes:jpg,jpeg,png,webp', 'max:8192'], // 8 MB each
            'image' => ['sometimes', 'image', 'mimes:jpg,jpeg,png,webp', 'max:8192'],
            'caption' => ['nullable', 'string', 'max:300'],
        ]);
        if (HomeFeed::blockedWordIn($request->input('caption')) !== null) {
            return response()->json(['error' => 'Your caption has words that aren’t allowed on Haraan.'], 422);
        }

        // Normalize to an ordered list of uploaded files.
        $files = $request->file('images');
        if (! is_array($files) || count($files) === 0) {
            $single = $request->file('image');
            $files = $single ? [$single] : [];
        }
        if (count($files) === 0) {
            return response()->json(['error' => 'No image provided'], 422);
        }

        $paths = [];
        foreach ($files as $file) {
            $paths[] = '/storage/'.$file->store('posts', 'public');
        }

        $post = PlayerPost::create([
            'user_id' => $user->id,
            'image_path' => $paths[0],
            'caption' => $request->input('caption'),
        ]);
        foreach ($paths as $i => $p) {
            $post->images()->create(['image_path' => $p, 'position' => $i]);
        }

        return response()->json([
            'id' => (int) $post->id,
            'image' => $post->image_path,
            'images' => $paths,
            'caption' => $post->caption,
            'created_at' => $post->created_at?->toIso8601String(),
            'like_count' => 0,
            'liked' => false,
            'mine' => true,
        ], 201);
    }

    /** POST /api/players/posts/{id}/caption — edit your own post's caption. */
    public function updatePost(Request $request, int $id): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $post = PlayerPost::query()->find($id);
        // A removed post is evidence for a moderation decision — its author can't edit or erase it.
        if ($post === null || $post->status === PlayerPost::STATUS_REMOVED) {
            return response()->json(['error' => 'Not found'], 404);
        }
        if ((int) $post->user_id !== (int) $user->id) {
            return response()->json(['error' => 'Not your post'], 403);
        }

        $validated = $request->validate([
            'caption' => ['nullable', 'string', 'max:300'],
        ]);
        $caption = isset($validated['caption']) ? trim((string) $validated['caption']) : null;
        if (HomeFeed::blockedWordIn($caption) !== null) {
            return response()->json(['error' => 'Your caption has words that aren’t allowed on Haraan.'], 422);
        }
        $post->update(['caption' => ($caption === '' ? null : $caption)]);

        return response()->json([
            'id' => (int) $post->id,
            'caption' => $post->caption,
        ]);
    }

    /** DELETE /api/players/posts/{id} — remove your own post (file + row). */
    public function destroyPost(Request $request, int $id): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $post = PlayerPost::query()->find($id);
        // A removed post is evidence for a moderation decision — its author can't edit or erase it.
        if ($post === null || $post->status === PlayerPost::STATUS_REMOVED) {
            return response()->json(['error' => 'Not found'], 404);
        }
        if ((int) $post->user_id !== (int) $user->id) {
            return response()->json(['error' => 'Not your post'], 403);
        }

        // Delete every image file (cover + carousel), then the row (cascade drops post_images).
        $paths = $post->images()->pluck('image_path')->all();
        if (empty($paths)) {
            $paths = [$post->image_path];
        }
        foreach ($paths as $path) {
            if (is_string($path) && str_starts_with($path, '/storage/')) {
                Storage::disk('public')->delete(substr($path, strlen('/storage/')));
            }
        }
        $post->delete();

        return response()->json(['deleted' => true]);
    }

    /**
     * GET /api/posts/feed — the Instagram-style Home feed.
     *
     * Recent photo posts from PUBLIC accounts only (privacy_public_profile), newest
     * first, each carrying its author card + like state. A `stories` strip (one entry
     * per recent public poster) rides along in the same payload so the Home screen
     * renders in a single round trip. Optional auth: guests see the feed but every
     * post reads `liked=false` and `mine=false`.
     */
    public function feed(Request $request): JsonResponse
    {
        $me = $request->attributes->get('auth_user');
        $meId = $me instanceof User ? (int) $me->id : null;

        // What to show — moderation, pins, ordering and every /control rule — is decided in
        // one place, shared with the website's /feed.
        $posts = HomeFeed::posts();

        // The viewer's private mutes: those players' posts and stories leave THIS feed only.
        if ($meId !== null) {
            $mutedIds = DB::table('player_feed_mutes')->where('user_id', $meId)->pluck('muted_user_id')->all();
            if ($mutedIds !== []) {
                $posts = $posts->reject(fn (PlayerPost $p): bool => in_array((int) $p->user_id, array_map('intval', $mutedIds), true))->values();
            }
        }

        $likedIds = [];
        $savedIds = [];
        if ($meId !== null && $posts->isNotEmpty()) {
            $postIds = $posts->pluck('id');
            $likedIds = PostLike::query()
                ->where('user_id', $meId)
                ->whereIn('post_id', $postIds)
                ->pluck('post_id')
                ->flip()
                ->all();
            $savedIds = PostSave::query()
                ->where('user_id', $meId)
                ->whereIn('post_id', $postIds)
                ->pluck('post_id')
                ->flip()
                ->all();
        }

        $items = $posts->map(function (PlayerPost $p) use ($likedIds, $savedIds, $meId): array {
            $author = $p->user;

            return [
                'id' => (int) $p->id,
                'image' => $p->image_path,
                'images' => $p->imagePaths(),
                'caption' => $p->caption,
                'created_at' => $p->created_at?->toIso8601String(),
                'like_count' => (int) $p->likes_count,
                'liked' => isset($likedIds[$p->id]),
                'comment_count' => (int) $p->comments_count,
                'saved' => isset($savedIds[$p->id]),
                'mine' => $meId !== null && (int) $p->user_id === $meId,
                'pinned' => $p->isPinned(),
                'featured' => (bool) $p->featured,
                'author' => [
                    'player_id' => $author?->player_id,
                    'username' => $author?->username,
                    'name' => $author?->name,
                    'avatar' => $author?->avatar,
                    'verified' => (bool) ($author?->is_verified ?? false),
                ],
            ];
        })->values();

        $stories = HomeFeed::storyPosts($posts)->map(function (PlayerPost $p): array {
            $author = $p->user;

            return [
                'player_id' => $author?->player_id,
                'username' => $author?->username,
                'name' => $author?->name,
                'avatar' => $author?->avatar,
                'image' => $p->image_path,
            ];
        })->values();

        return response()->json([
            'stories' => $stories,
            'posts' => $items,
            // The feed's chrome: older apps ignore it and keep drawing what they always did.
            'rules' => HomeFeed::clientRules(),
        ]);
    }

    /**
     * POST /api/players/posts/{id}/report — report a post (or, with `comment_id`, one comment
     * under it). Lands in /control → ActionBoard Home → Reported posts.
     */
    public function reportPost(Request $request, int $id): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $validated = $request->validate([
            'reason' => ['required', 'string', 'in:'.implode(',', array_keys(PostReport::REASONS))],
            'details' => ['nullable', 'string', 'max:500'],
            'comment_id' => ['nullable', 'integer'],
        ]);

        $post = PlayerPost::query()->find($id);
        if ($post === null || ! HomeFeed::viewable($post, $user)) {
            return response()->json(['error' => 'Not found'], 404);
        }
        if ((int) $post->user_id === (int) $user->id && empty($validated['comment_id'])) {
            return response()->json(['error' => 'You can’t report your own post'], 422);
        }

        $comment = null;
        if (! empty($validated['comment_id'])) {
            $comment = PostComment::query()->where('post_id', $post->id)->find((int) $validated['comment_id']);
            if ($comment === null) {
                return response()->json(['error' => 'Comment not found'], 404);
            }
        }

        $details = isset($validated['details']) ? trim((string) $validated['details']) : null;
        $hidden = HomeFeed::report($user, $post, $comment, $validated['reason'], $details === '' ? null : $details);

        return response()->json(['reported' => true, 'hidden' => $hidden], 201);
    }

    /** POST /api/players/posts/{id}/like — like a post. Idempotent. */
    public function likePost(Request $request, int $id): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $post = PlayerPost::query()->find($id);
        if ($post === null || ! HomeFeed::viewable($post, $user)) {
            return response()->json(['error' => 'Not found'], 404);
        }

        $like = PostLike::query()->firstOrCreate([
            'post_id' => (int) $post->id,
            'user_id' => (int) $user->id,
        ]);
        if ($like->wasRecentlyCreated && $post->user instanceof User) {
            app(\App\Services\Social\SocialNotifier::class)->likedPost($user, $post->user, (int) $post->id);
        }

        return response()->json([
            'liked' => true,
            'like_count' => (int) $post->likes()->count(),
        ]);
    }

    /** DELETE /api/players/posts/{id}/like — remove your like. Idempotent. */
    public function unlikePost(Request $request, int $id): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $post = PlayerPost::query()->find($id);
        if ($post === null || ! HomeFeed::viewable($post, $user)) {
            return response()->json(['error' => 'Not found'], 404);
        }

        PostLike::query()
            ->where('post_id', (int) $post->id)
            ->where('user_id', (int) $user->id)
            ->delete();

        return response()->json([
            'liked' => false,
            'like_count' => (int) $post->likes()->count(),
        ]);
    }

    /** GET /api/posts/{id}/comments — the comment thread, oldest first. Optional auth. */
    public function comments(Request $request, int $id): JsonResponse
    {
        $me = $request->attributes->get('auth_user');
        $post = PlayerPost::query()->find($id);
        if ($post === null || ! HomeFeed::viewable($post, $me instanceof User ? $me : null)) {
            return response()->json(['error' => 'Not found'], 404);
        }

        $rows = PostComment::query()
            ->with('user')
            ->where('post_id', $post->id)
            ->visible()
            ->orderBy('id')
            ->limit(300)
            ->get();

        return response()->json([
            'results' => $rows->map(fn (PostComment $c) => [
                'id' => (int) $c->id,
                'body' => $c->body,
                'created_at' => $c->created_at?->toIso8601String(),
                'author' => [
                    'player_id' => $c->user?->player_id,
                    'username' => $c->user?->username,
                    'name' => $c->user?->name,
                    'avatar' => $c->user?->avatar,
                ],
            ])->values(),
        ]);
    }

    /** POST /api/players/posts/{id}/comments — add a comment. */
    public function addComment(Request $request, int $id): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        if ($blocked = HomeFeed::commentingBlockedReason($user)) {
            return response()->json(['error' => $blocked], 403);
        }

        $validated = $request->validate([
            'body' => ['required', 'string', 'max:500'],
        ]);
        $body = trim($validated['body']);
        if ($body === '') {
            return response()->json(['error' => 'Empty comment'], 422);
        }
        if (HomeFeed::blockedWordIn($body) !== null) {
            return response()->json(['error' => 'Your comment has words that aren’t allowed on Haraan.'], 422);
        }

        $post = PlayerPost::query()->find($id);
        if ($post === null || ! HomeFeed::viewable($post, $user)) {
            return response()->json(['error' => 'Not found'], 404);
        }

        $comment = PostComment::create([
            'post_id' => (int) $post->id,
            'user_id' => (int) $user->id,
            'body' => $body,
        ]);
        if ($post->user instanceof User) {
            app(\App\Services\Social\SocialNotifier::class)->commented($user, $post->user, $body);
        }

        return response()->json([
            'id' => (int) $comment->id,
            'body' => $comment->body,
            'created_at' => $comment->created_at?->toIso8601String(),
            'comment_count' => (int) $post->visibleComments()->count(),
            'author' => [
                'player_id' => $user->player_id,
                'username' => $user->username,
                'name' => $user->name,
                'avatar' => $user->avatar,
            ],
        ], 201);
    }

    /** POST /api/players/posts/{id}/save — bookmark a post. Idempotent. */
    public function savePost(Request $request, int $id): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $post = PlayerPost::query()->find($id);
        if ($post === null || ! HomeFeed::viewable($post, $user)) {
            return response()->json(['error' => 'Not found'], 404);
        }

        PostSave::query()->firstOrCreate([
            'post_id' => (int) $post->id,
            'user_id' => (int) $user->id,
        ]);

        return response()->json(['saved' => true]);
    }

    /** DELETE /api/players/posts/{id}/save — remove the bookmark. Idempotent. */
    public function unsavePost(Request $request, int $id): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        $post = PlayerPost::query()->find($id);
        if ($post === null || ! HomeFeed::viewable($post, $user)) {
            return response()->json(['error' => 'Not found'], 404);
        }

        PostSave::query()
            ->where('post_id', (int) $post->id)
            ->where('user_id', (int) $user->id)
            ->delete();

        return response()->json(['saved' => false]);
    }

    /** Shared body of followers()/following(). */
    private function followList(Request $request, string $playerId, string $relation): JsonResponse
    {
        $target = $this->resolvePlayer($playerId);

        if ($target === null) {
            return response()->json(['error' => 'Player not found'], 404);
        }

        $me = $request->attributes->get('auth_user');

        $rows = $target->{$relation}()
            ->where('is_guest', false)
            ->orderByDesc('player_follows.created_at')
            ->limit(100)
            ->get();

        return response()->json([
            'results' => $this->playerCards($rows, $me instanceof User ? $me : null),
        ]);
    }

    /** Accepts an HRN player id or an @handle, so deep links work either way. */
    private function resolvePlayer(string $playerId): ?User
    {
        $playerId = trim($playerId);

        if (str_starts_with($playerId, '@')) {
            return User::query()
                ->where('username', User::normalizeUsername(ltrim($playerId, '@')))
                ->first();
        }

        return User::query()->where('player_id', $playerId)->first();
    }

    /** @return array{is_following: bool, followers_count: int, player_id: string|null} */
    private function followState(User $target, User $viewer): array
    {
        return [
            'player_id' => $target->player_id,
            'is_following' => $viewer->isFollowing($target),
            'followers_count' => $target->followers()->count(),
        ];
    }

    /**
     * Map a set of players to cards, resolving the viewer's follow state for all of
     * them in ONE query rather than per row — a 20-result search that asks
     * "am I following this one?" twenty times is the classic N+1 that makes a
     * search feel sluggish on a phone.
     *
     * @param  Collection<int, User>  $players
     * @return array<int, array<string, mixed>>
     */
    private function playerCards($players, ?User $viewer): array
    {
        $followedIds = [];

        if ($viewer !== null && $players->isNotEmpty()) {
            $followedIds = $viewer->following()
                ->whereIn('users.id', $players->pluck('id'))
                ->pluck('users.id')
                ->flip()
                ->all();
        }

        return $players->map(fn (User $u) => $this->playerCard($u, isset($followedIds[$u->id])))->all();
    }

    /** The one shape every player-picker in the app reads. */
    private function playerCard(User $user, ?bool $isFollowing = null): array
    {
        return [
            'player_id' => $user->player_id,
            'username' => $user->username,
            'name' => $user->name,
            'district' => $user->district,
            'state' => $user->state,
            'avatar' => $user->avatar,
            // Their AI player avatar and its transparent cut-out, when they have made one —
            // the squad picker stands the player in their row with it.
            'player_avatar' => (string) ($user->player_avatar ?? ''),
            'player_avatar_cut' => \App\Services\AvatarCutout::existing($user->player_avatar),
            // Pro / Hero mark, by the same rule as the profile's member_badge.
            'member_badge' => app(MemberEntitlements::class)->allows($user, MemberFeature::PROFILE_MEMBER_BADGE)
                ? app(MemberEntitlements::class)->for($user)->plan->code
                : null,
            // Social signal — a search result with nothing but a name reads dead.
            // These are already on the row, so they cost nothing to include.
            'primary_sport' => $user->primary_sport,
            'matches' => (int) ($user->career_matches ?? 0),
            'xp' => (int) ($user->ranked_xp ?? 0),
            'is_following' => $isFollowing,
        ];
    }
}
