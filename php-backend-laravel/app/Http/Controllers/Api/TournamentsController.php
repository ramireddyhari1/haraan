<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\Tournament;
use App\Models\User;
use App\Services\Tournaments\TournamentDetails;
use App\Services\Membership\MemberEntitlements;
use App\Services\ReputationService;
use App\Support\Membership\MemberFeature;
use App\Support\Operations;
use App\Support\PlatformRules;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Carbon;
use Illuminate\Validation\Rule;

/**
 * Player-hosted tournaments in every sport the app scores: create one from the app's
 * tournament wizard, read it back on its detail page, and list a player's own on their profile.
 */
final class TournamentsController extends Controller
{
    /** A host making more than this many in a day is spamming the directory, not organising. */

    /**
     * POST /api/tournaments — multipart, so the banner and logo travel with the details and
     * a tournament is never saved half-dressed. Arrays arrive as `format_rules[best_of]`,
     * `events[]` and `options[shuttle]`.
     */
    public function store(Request $request): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        // Emergency switch (/control → Operations).
        Operations::assertTournamentCreationOpen();

        if (! ReputationService::canCreateRankedTournament($user)) {
            return response()->json([
                'error' => 'Your trust score is too low to host a tournament.',
            ], 403);
        }

        // The sport decides every other rule, so it is settled first.
        $sport = (string) $request->validate([
            'sport' => ['required', Rule::in(Tournament::sportKeys())],
        ])['sport'];
        // Rules, the phone check and the 180-day cap are shared with /control's create.
        $v = $request->validate(TournamentDetails::rules($sport, $request->all()));
        $phone = TournamentDetails::checks($v);

        $createdToday = Tournament::query()
            ->where('user_id', $user->id)
            ->where('created_at', '>=', now()->subDay())
            ->count();
        if ($createdToday >= PlatformRules::int('creation.tournaments_per_day')) {
            return response()->json([
                'error' => 'You have created a lot of tournaments today. Try again tomorrow.',
            ], 429);
        }

        // How many tournaments a member may run at once is a member plan limit. Checked after
        // validation so a bad form still gets its field errors. "Running" means it hasn't
        // finished: its end date is today or later. Throws EntitlementDenied (403).
        $running = Tournament::query()
            ->where('user_id', $user->id)
            ->whereDate('end_date', '>=', Carbon::today())
            ->count();
        app(MemberEntitlements::class)->assertWithinLimit($user, MemberFeature::TOURNAMENTS_ACTIVE_HOSTED, $running);

        $tournament = Tournament::query()->create(TournamentDetails::columns($sport, $v, $phone, $user->district, $user->state) + [
            'user_id' => $user->id,
            'banner_path' => $request->hasFile('banner')
                ? '/storage/' . $request->file('banner')->store('tournaments/banners', 'public')
                : null,
            'logo_path' => $request->hasFile('logo')
                ? '/storage/' . $request->file('logo')->store('tournaments/logos', 'public')
                : null,
        ]);

        return response()->json([
            'message' => 'Tournament created',
            'data' => self::payload($tournament->load('user'), $user),
        ], 201);
    }

    /** GET /api/tournaments/{id} — public; `mine` is set for the host. */
    public function show(Request $request, string $id): JsonResponse
    {
        $tournament = Tournament::query()->with('user')->find($id);
        $viewer = $request->attributes->get('auth_user');
        $viewer = $viewer instanceof User ? $viewer : null;
        // Hidden by Haraan: gone for everyone but its host.
        if ($tournament === null || ! $tournament->isVisibleTo($viewer)) {
            return response()->json(['error' => 'Tournament not found'], 404);
        }

        return response()->json([
            // The board (teams, fixtures, points table) only here: the profile's list of
            // tournaments doesn't need it.
            'data' => self::payload($tournament, $viewer)
                + ['board' => \App\Services\Tournaments\TournamentBoard::payload($tournament, $viewer)],
        ]);
    }

    /**
     * The tournaments one player hosts, for their profile tab: running ones first, then
     * upcoming soonest-first, then finished most-recent-first.
     *
     * @return array<int, array<string, mixed>>
     */
    public static function listForHost(User $host, ?User $viewer): array
    {
        $today = Carbon::today()->toDateString();

        return Tournament::query()
            ->with('user')
            ->where('user_id', $host->id)
            ->when($viewer === null || (int) $viewer->id !== (int) $host->id, fn ($q) => $q->whereNull('hidden_at'))
            ->orderByRaw(
                'CASE WHEN start_date <= ? AND end_date >= ? THEN 0 WHEN start_date > ? THEN 1 ELSE 2 END',
                [$today, $today, $today],
            )
            ->orderByRaw('CASE WHEN end_date >= ? THEN start_date END ASC', [$today])
            ->orderByDesc('end_date')
            ->limit(100)
            ->get()
            ->map(fn (Tournament $t) => self::payload($t, $viewer))
            ->values()
            ->all();
    }

    /** @return array<string, mixed> */
    public static function payload(Tournament $t, ?User $viewer): array
    {
        $host = $t->user;

        return [
            'id' => (string) $t->id,
            'sport' => $t->sport,
            'sport_label' => Tournament::sportLabel($t->sport),
            'name' => $t->name,
            'category' => $t->category,
            'category_label' => $t->categoryLabel(),
            'description' => $t->description,
            'banner' => $t->banner_path,
            'logo' => $t->logo_path,
            'gender' => $t->gender,
            'age_group' => $t->age_group,
            'eligibility_label' => $t->eligibilityLabel(),
            'city' => $t->city,
            'venue' => $t->venue,
            'district' => $t->district,
            'state' => $t->state,
            'latitude' => $t->latitude,
            'longitude' => $t->longitude,
            'start_date' => $t->start_date->toDateString(),
            'end_date' => $t->end_date->toDateString(),
            'phase' => $t->phase(),
            'match_format' => $t->match_format,
            'format_name' => $t->format_name,
            'format_short' => $t->formatName(),
            'format_label' => $t->formatLabel(),
            'format_rules' => $t->format_rules,
            'events' => $t->events ?? [],
            'event_labels' => $t->eventLabels(),
            'options' => $t->options,
            'overs_per_innings' => $t->overs_per_innings,
            'balls_per_innings' => $t->balls_per_innings,
            'innings_per_side' => $t->innings_per_side,
            'match_days' => $t->match_days,
            'players_per_side' => $t->players_per_side,
            'ball_type' => $t->ball_type,
            'surface' => $t->surface,
            'surface_label' => $t->surfaceLabel(),
            // The tournament page's format section, already worded for the sport.
            'format_details' => $t->formatDetails(),
            // "team" or "entry" — what the entry fee and the count are per.
            'entry_noun' => $t->entryNoun(),
            'structure' => $t->structure,
            'structure_label' => Tournament::STRUCTURES[$t->structure] ?? $t->structure,
            'teams_count' => $t->teams_count,
            'entry_fee' => $t->entry_fee,
            'prize_pool' => $t->prize_pool,
            'organizer_name' => $t->organizer_name,
            'organizer_phone' => $t->organizer_phone,
            'host' => $host === null ? null : [
                'player_id' => $host->player_id,
                'name' => $host->name,
                'username' => $host->username,
            ],
            'mine' => $viewer !== null && (int) $viewer->id === (int) $t->user_id,
            'created_at' => $t->created_at?->toIso8601String(),
        ];
    }
}
