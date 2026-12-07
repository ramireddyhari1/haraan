<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\SavedTeam;
use App\Models\User;
use App\Support\PlatformRules;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;

/**
 * Saved teams for Create Match: build a side once, then anyone finds it by name and uses it.
 *
 *   GET    /api/teams?q=&sport=   q under 2 letters → my teams (made by me or with me in them);
 *                                 otherwise every visible team whose name has q in it
 *   POST   /api/teams             save a team
 *   POST   /api/teams/{id}        change it (its creator only)
 *   DELETE /api/teams/{id}        delete it (its creator only)
 *   POST   /api/teams/{id}/used   counted when a match is created with it (orders the search)
 *
 * On/off, how many teams one player may keep and the biggest squad are in /control →
 * Platform rules → Saved teams; every team can be seen, edited or hidden in /control →
 * GameHub → Saved teams.
 */
final class SavedTeamsController extends Controller
{
    public function index(Request $request): JsonResponse
    {
        $user = $this->user($request);
        if ($user === null) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }
        if (! PlatformRules::bool('saved_teams.enabled')) {
            return response()->json(['enabled' => false, 'teams' => []]);
        }

        $q = SavedTeam::keyFor((string) $request->query('q', ''));
        $sport = strtolower(trim((string) $request->query('sport', '')));

        $query = SavedTeam::query()->visible()->with('creator:id,name,player_id,district');
        if ($sport !== '') {
            $query->where('sport', $sport);
        }

        if (mb_strlen($q) < 2) {
            $teams = $query->for($user)->orderByDesc('updated_at')->limit(30)->get();
        } else {
            $like = '%' . str_replace(['\\', '%', '_'], ['\\\\', '\\%', '\\_'], $q) . '%';
            // Mine first, then names that START with what was typed, then the most used.
            $teams = $query->whereRaw("name_key LIKE ? ESCAPE '\\'", [$like])
                ->orderByRaw('CASE WHEN created_by = ? THEN 0 ELSE 1 END', [$user->id])
                ->orderByRaw("CASE WHEN name_key LIKE ? ESCAPE '\\' THEN 0 ELSE 1 END", [
                    str_replace(['\\', '%', '_'], ['\\\\', '\\%', '\\_'], $q) . '%',
                ])
                ->orderByDesc('times_used')
                ->orderByDesc('updated_at')
                ->limit(20)
                ->get();
        }

        return response()->json([
            'enabled' => true,
            'teams' => $this->cards($teams, $user),
        ]);
    }

    public function store(Request $request): JsonResponse
    {
        $user = $this->user($request);
        if ($user === null) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }
        if (! PlatformRules::bool('saved_teams.enabled')) {
            return response()->json(['error' => 'Saving teams is switched off right now.'], 403);
        }

        $max = PlatformRules::int('saved_teams.max_per_player');
        if (SavedTeam::query()->where('created_by', $user->id)->count() >= $max) {
            return response()->json([
                'error' => "You can keep up to {$max} teams. Delete one you no longer use first.",
            ], 422);
        }

        $data = $this->validated($request);
        if ($data instanceof JsonResponse) {
            return $data;
        }

        $team = SavedTeam::create($data + ['created_by' => $user->id]);

        return response()->json(['team' => $this->cards(collect([$team->load('creator')]), $user)[0]], 201);
    }

    public function update(Request $request, int $id): JsonResponse
    {
        $user = $this->user($request);
        if ($user === null) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }
        $team = SavedTeam::query()->find($id);
        if ($team === null || $team->is_hidden) {
            return response()->json(['error' => 'Team not found.'], 404);
        }
        if ((int) $team->created_by !== (int) $user->id) {
            return response()->json(['error' => 'Only the player who made this team can change it.'], 403);
        }

        $data = $this->validated($request);
        if ($data instanceof JsonResponse) {
            return $data;
        }
        $team->fill($data)->save();

        return response()->json(['team' => $this->cards(collect([$team->load('creator')]), $user)[0]]);
    }

    public function destroy(Request $request, int $id): JsonResponse
    {
        $user = $this->user($request);
        if ($user === null) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }
        $team = SavedTeam::query()->find($id);
        if ($team === null) {
            return response()->json(['ok' => true]);
        }
        if ((int) $team->created_by !== (int) $user->id) {
            return response()->json(['error' => 'Only the player who made this team can delete it.'], 403);
        }
        $team->delete();

        return response()->json(['ok' => true]);
    }

    public function used(Request $request, int $id): JsonResponse
    {
        if ($this->user($request) === null) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }
        SavedTeam::query()->whereKey($id)->update([
            'times_used' => \Illuminate\Support\Facades\DB::raw('times_used + 1'),
            'last_used_at' => now(),
        ]);

        return response()->json(['ok' => true]);
    }

    private function user(Request $request): ?User
    {
        $u = $request->attributes->get('auth_user');

        return $u instanceof User ? $u : null;
    }

    /**
     * Name, sport, icon and players, cleaned. Registered players are matched to real accounts
     * by Player ID (an unknown ID is turned away, not saved as a ghost); their name comes
     * from the account, so a saved team never carries a stale or invented name.
     *
     * @return array<string, mixed>|JsonResponse
     */
    private function validated(Request $request): array|JsonResponse
    {
        $maxPlayers = PlatformRules::int('saved_teams.max_players');
        $v = $request->validate([
            'name' => ['required', 'string', 'min:2', 'max:60'],
            'sport' => ['nullable', 'string', 'max:30'],
            'emblem' => ['nullable', 'integer', 'min:0', 'max:999'],
            'members' => ['required', 'array', 'min:1', "max:{$maxPlayers}"],
            'members.*.id' => ['nullable', 'string', 'max:40'],
            'members.*.name' => ['nullable', 'string', 'max:60'],
            'members.*.isGuest' => ['nullable', 'boolean'],
            'members.*.isCaptain' => ['nullable', 'boolean'],
            'members.*.isViceCaptain' => ['nullable', 'boolean'],
            // Substitutes kept with the team: loaded onto the bench, not into the playing side.
            'members.*.isBench' => ['nullable', 'boolean'],
        ], [
            'members.max' => "A saved team can have up to {$maxPlayers} players.",
            'members.min' => 'Add at least one player to save the team.',
        ]);

        $ids = collect($v['members'])->map(fn ($m) => trim((string) ($m['id'] ?? '')))->filter()->unique()->values();
        $accounts = $ids->isEmpty() ? collect() : User::query()
            ->whereIn('player_id', $ids->all())
            ->where('is_guest', false)
            ->get(['id', 'player_id', 'name'])
            ->keyBy('player_id');

        $members = [];
        $seen = [];
        $captain = false;
        $vice = false;
        foreach ($v['members'] as $m) {
            $id = trim((string) ($m['id'] ?? ''));
            if ($id !== '') {
                $account = $accounts->get($id);
                if ($account === null) {
                    return response()->json(['error' => "No player with ID {$id}."], 422);
                }
                if (isset($seen[$id])) {
                    continue;
                }
                $seen[$id] = true;
                $name = (string) $account->name;
            } else {
                $name = trim((string) ($m['name'] ?? ''));
                if (mb_strlen($name) < 2) {
                    continue;
                }
            }
            $isBench = (bool) ($m['isBench'] ?? false);
            // One captain and one vice-captain, never the same player, never off the bench.
            $isC = ! $isBench && ! $captain && (bool) ($m['isCaptain'] ?? false);
            $isVc = ! $isBench && ! $vice && ! $isC && (bool) ($m['isViceCaptain'] ?? false);
            $captain = $captain || $isC;
            $vice = $vice || $isVc;
            $members[] = [
                'id' => $id,
                'name' => $name,
                'isGuest' => $id === '',
                'isCaptain' => $isC,
                'isViceCaptain' => $isVc,
                'isBench' => $isBench,
            ];
        }
        if ($members === []) {
            return response()->json(['error' => 'Add at least one player to save the team.'], 422);
        }

        return [
            'name' => $v['name'],
            'sport' => strtolower(trim((string) ($v['sport'] ?? ''))) ?: 'cricket',
            'emblem' => (int) ($v['emblem'] ?? 0),
            'members' => $members,
        ];
    }

    /**
     * The app's shape. Registered players carry their CURRENT photo and @handle, read fresh
     * from their account, so a team saved months ago still shows today's faces.
     *
     * @param  \Illuminate\Support\Collection<int, SavedTeam>  $teams
     * @return list<array<string, mixed>>
     */
    private function cards($teams, User $viewer): array
    {
        $ids = $teams->flatMap(fn (SavedTeam $t) => collect((array) $t->members)->pluck('id'))->filter()->unique()->values();
        $accounts = $ids->isEmpty() ? collect() : User::query()
            ->whereIn('player_id', $ids->all())
            ->get(['player_id', 'name', 'username', 'avatar'])
            ->keyBy('player_id');

        return $teams->map(function (SavedTeam $t) use ($accounts, $viewer) {
            $members = collect((array) $t->members)->map(function (array $m) use ($accounts) {
                $a = $m['id'] !== '' ? $accounts->get($m['id']) : null;

                return [
                    'id' => (string) $m['id'],
                    'name' => (string) ($a->name ?? $m['name']),
                    'username' => $a->username ?? null,
                    'avatar' => $a->avatar ?? null,
                    'playerAvatarCut' => $a ? \App\Services\AvatarCutout::existing($a->player_avatar) : '',
                    'memberBadge' => $a && app(\App\Services\Membership\MemberEntitlements::class)->allows($a, \App\Support\Membership\MemberFeature::PROFILE_MEMBER_BADGE)
                        ? app(\App\Services\Membership\MemberEntitlements::class)->for($a)->plan->code
                        : null,
                    'isGuest' => (bool) ($m['isGuest'] ?? false),
                    'isCaptain' => (bool) ($m['isCaptain'] ?? false),
                    'isViceCaptain' => (bool) ($m['isViceCaptain'] ?? false),
                    'isBench' => (bool) ($m['isBench'] ?? false),
                ];
            })->values()->all();

            return [
                'id' => $t->id,
                'name' => $t->name,
                'sport' => $t->sport,
                'emblem' => $t->emblem,
                'players' => count($members),
                'members' => $members,
                'is_mine' => (int) $t->created_by === (int) $viewer->id,
                'created_by' => $t->creator === null ? null : [
                    'name' => $t->creator->name,
                    'player_id' => $t->creator->player_id,
                    'district' => $t->creator->district,
                ],
                'times_used' => $t->times_used,
                'updated_at' => $t->updated_at?->toIso8601String(),
            ];
        })->values()->all();
    }
}
