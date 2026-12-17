<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\LiveMatch;
use App\Models\SavedTeam;
use App\Models\Tournament;
use App\Models\TournamentTeam;
use App\Models\User;
use App\Services\Tournaments\TournamentBoard;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Validation\Rule;

/**
 * The host running a tournament: entering teams, drawing up fixtures, adding knockout games.
 * Every write answers with the tournament as GET /api/tournaments/{id} reads it, so the app
 * redraws from one response.
 */
class TournamentBoardController extends Controller
{
    private const MAX_TEAMS = 64;

    private const MAX_SQUAD = 30;

    /** POST /api/tournaments/{id}/teams  {name, emblem?, members: [{id?, name, isCaptain?, isViceCaptain?, isBench?}]} */
    public function addTeam(Request $request, string $id): JsonResponse
    {
        [$t, $user, $error] = $this->hostOnly($request, $id);
        if ($error) {
            return $error;
        }

        $v = $request->validate([
            'name' => ['required', 'string', 'min:2', 'max:60'],
            'emblem' => ['nullable', 'string', 'max:20', 'regex:/^[a-z0-9_]+$/'],
            'members' => ['present', 'array', 'max:'.self::MAX_SQUAD],
            'members.*.id' => ['nullable', 'string', 'max:40'],
            'members.*.name' => ['required', 'string', 'max:60'],
            'members.*.isCaptain' => ['nullable', 'boolean'],
            'members.*.isViceCaptain' => ['nullable', 'boolean'],
            'members.*.isBench' => ['nullable', 'boolean'],
        ]);

        if (TournamentTeam::query()->where('tournament_id', $t->id)->count() >= self::MAX_TEAMS) {
            return response()->json(['error' => 'A tournament can have up to '.self::MAX_TEAMS.' teams.'], 422);
        }
        $key = SavedTeam::keyFor($v['name']);
        if (TournamentTeam::query()->where('tournament_id', $t->id)->where('name_key', $key)->exists()) {
            return response()->json(['error' => 'There is already a team called "'.trim($v['name']).'" in this tournament.'], 422);
        }

        TournamentTeam::query()->create([
            'tournament_id' => $t->id,
            'name' => $v['name'],
            'emblem' => $v['emblem'] ?? null,
            'members' => self::cleanMembers($v['members']),
            'sort' => (int) TournamentTeam::query()->where('tournament_id', $t->id)->max('sort') + 1,
            'created_by' => $user->id,
        ]);

        return $this->board($t, $user, 201);
    }

    /** DELETE /api/tournaments/{id}/teams/{team} — only before the team has played. */
    public function removeTeam(Request $request, string $id, string $team): JsonResponse
    {
        [$t, $user, $error] = $this->hostOnly($request, $id);
        if ($error) {
            return $error;
        }
        $tt = TournamentTeam::query()->where('tournament_id', $t->id)->find($team);
        if ($tt === null) {
            return response()->json(['error' => 'Team not found'], 404);
        }

        $theirs = LiveMatch::query()->where('tournament_id', $t->id)
            ->where(fn ($q) => $q->where('tournament_home_team_id', $tt->id)->orWhere('tournament_away_team_id', $tt->id));
        if ((clone $theirs)->whereRaw('lower(status) != ?', ['scheduled'])->exists()) {
            return response()->json(['error' => $tt->name.' has already played. A team that has played stays in the tournament.'], 422);
        }

        DB::transaction(function () use ($theirs, $tt): void {
            (clone $theirs)->delete();
            $tt->delete();
        });

        return $this->board($t, $user);
    }

    /**
     * POST /api/tournaments/{id}/fixtures/generate — every league game (each team plays each
     * other once) or, for a knockout, the first round. Only once: after that the host adds
     * games one at a time.
     */
    public function generate(Request $request, string $id): JsonResponse
    {
        [$t, $user, $error] = $this->hostOnly($request, $id);
        if ($error) {
            return $error;
        }
        if ($e = $this->fixturesUnsupported($t)) {
            return $e;
        }

        $teams = TournamentTeam::query()->where('tournament_id', $t->id)->orderBy('sort')->orderBy('id')->get();
        if ($teams->count() < 2) {
            return response()->json(['error' => 'Add at least two teams first.'], 422);
        }
        $short = $teams->filter(fn (TournamentTeam $tt) => count($tt->playingEleven()) < 2)->pluck('name')->all();
        if ($short !== []) {
            return response()->json(['error' => 'Each team needs at least two players: '.implode(', ', $short).'.'], 422);
        }
        if (LiveMatch::query()->where('tournament_id', $t->id)->exists()) {
            return response()->json(['error' => 'Fixtures are already drawn. Add more games one at a time.'], 422);
        }

        $league = TournamentBoard::hasTable($t);
        $pairs = [];
        if ($league) {
            $pairs = TournamentBoard::roundRobin($teams->all());
            $stage = 'league';
        } else {
            $list = $teams->values()->all();
            for ($i = 0; $i + 1 < count($list); $i += 2) {
                $pairs[] = [$list[$i], $list[$i + 1]];
            }
            $stage = TournamentBoard::firstKnockoutStage(count($list));
        }

        DB::transaction(function () use ($t, $pairs, $stage): void {
            $no = TournamentBoard::nextMatchNo($t);
            foreach ($pairs as [$home, $away]) {
                TournamentBoard::createFixture($t, $home, $away, $stage, $no++);
            }
        });

        return $this->board($t, $user, 201);
    }

    /** POST /api/tournaments/{id}/fixtures  {home_team_id, away_team_id, stage} — one game. */
    /** Draws the next knockout round: from the table after the league, or from the winners. */
    public function nextRound(Request $request, string $id): JsonResponse
    {
        [$t, $user, $error] = $this->hostOnly($request, $id);
        if ($error) {
            return $error;
        }
        if ($e = $this->fixturesUnsupported($t)) {
            return $e;
        }

        return DB::transaction(function () use ($t, $user): JsonResponse {
            $teams = TournamentTeam::query()->where('tournament_id', $t->id)->orderBy('sort')->orderBy('id')->lockForUpdate()->get();
            $fixtures = TournamentBoard::fixtures($t);
            $table = TournamentBoard::hasTable($t) ? TournamentBoard::pointsTable($t, $teams->all(), $fixtures) : [];
            $next = TournamentBoard::progress($t, $teams, $fixtures, $table)['next'];
            if ($next === null || $next['pairs'] === []) {
                return response()->json(['error' => 'The next round can\'t be drawn yet.'], 422);
            }
            $no = TournamentBoard::nextMatchNo($t);
            foreach ($next['pairs'] as [$home, $away]) {
                TournamentBoard::createFixture($t, $home, $away, $next['stage'], $no++);
            }

            return $this->board($t, $user, 201);
        });
    }

    public function addFixture(Request $request, string $id): JsonResponse
    {
        [$t, $user, $error] = $this->hostOnly($request, $id);
        if ($error) {
            return $error;
        }
        if ($e = $this->fixturesUnsupported($t)) {
            return $e;
        }
        $v = $request->validate([
            'home_team_id' => ['required', 'integer'],
            'away_team_id' => ['required', 'integer', 'different:home_team_id'],
            'stage' => ['required', Rule::in(array_keys(TournamentBoard::STAGES))],
        ]);
        $home = TournamentTeam::query()->where('tournament_id', $t->id)->find($v['home_team_id']);
        $away = TournamentTeam::query()->where('tournament_id', $t->id)->find($v['away_team_id']);
        if ($home === null || $away === null) {
            return response()->json(['error' => 'Pick two teams from this tournament.'], 422);
        }
        foreach ([$home, $away] as $tt) {
            if (count($tt->playingEleven()) < 2) {
                return response()->json(['error' => $tt->name.' needs at least two players.'], 422);
            }
        }
        if (LiveMatch::query()->where('tournament_id', $t->id)->count() >= 400) {
            return response()->json(['error' => 'This tournament has as many games as it can hold.'], 422);
        }

        TournamentBoard::createFixture($t, $home, $away, $v['stage'], TournamentBoard::nextMatchNo($t));

        return $this->board($t, $user, 201);
    }

    /** DELETE /api/tournaments/{id}/fixtures/{match} — a game that hasn't started. */
    public function removeFixture(Request $request, string $id, string $match): JsonResponse
    {
        [$t, $user, $error] = $this->hostOnly($request, $id);
        if ($error) {
            return $error;
        }
        $m = LiveMatch::query()->where('tournament_id', $t->id)->find($match);
        if ($m === null) {
            return response()->json(['error' => 'Game not found'], 404);
        }
        if (strtolower((string) $m->status) !== 'scheduled') {
            return response()->json(['error' => 'This game has started, so it stays.'], 422);
        }
        $m->delete();

        return $this->board($t, $user);
    }

    /** @return array{0: ?Tournament, 1: ?User, 2: ?JsonResponse} */
    private function hostOnly(Request $request, string $id): array
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return [null, null, response()->json(['error' => 'Unauthorized'], 401)];
        }
        $t = Tournament::query()->with('user')->find($id);
        if ($t === null) {
            return [null, $user, response()->json(['error' => 'Tournament not found'], 404)];
        }
        if ((int) $t->user_id !== (int) $user->id) {
            return [$t, $user, response()->json(['error' => 'Only the host can change this tournament.'], 403)];
        }

        return [$t, $user, null];
    }

    private function fixturesUnsupported(Tournament $t): ?JsonResponse
    {
        if (TournamentBoard::supportsFixtures($t)) {
            return null;
        }

        return response()->json(['error' => strtolower((string) $t->sport) === 'cricket'
            ? 'Fixtures work for limited-overs formats for now.'
            : 'Fixtures are for cricket tournaments for now.'], 422);
    }

    private function board(Tournament $t, User $user, int $code = 200): JsonResponse
    {
        return response()->json([
            'data' => TournamentsController::payload($t, $user) + ['board' => TournamentBoard::payload($t, $user)],
        ], $code);
    }

    /**
     * Names trimmed, blanks dropped, one captain and one vice-captain at most, and an id kept
     * only when it is a real Haraan player — a guest is a name with no id.
     *
     * @param  array<int, array<string, mixed>>  $members
     * @return array<int, array<string, mixed>>
     */
    private static function cleanMembers(array $members): array
    {
        $ids = array_values(array_filter(array_map(fn ($m) => trim((string) ($m['id'] ?? '')), $members)));
        $real = $ids === [] ? collect() : User::query()->whereIn('player_id', $ids)->pluck('name', 'player_id');

        $out = [];
        $seen = [];
        $captain = false;
        $vice = false;
        foreach ($members as $m) {
            $name = trim((string) preg_replace('/\s+/u', ' ', (string) ($m['name'] ?? '')));
            if ($name === '') {
                continue;
            }
            $pid = trim((string) ($m['id'] ?? ''));
            $pid = ($pid !== '' && $real->has($pid)) ? $pid : null;
            $dupKey = $pid ?? 'name:'.mb_strtolower($name);
            if (isset($seen[$dupKey])) {
                continue;
            }
            $seen[$dupKey] = true;

            $entry = ['id' => $pid, 'name' => $name];
            if (! empty($m['isCaptain']) && ! $captain) {
                $entry['isCaptain'] = true;
                $captain = true;
            } elseif (! empty($m['isViceCaptain']) && ! $vice) {
                $entry['isViceCaptain'] = true;
                $vice = true;
            }
            if (! empty($m['isBench'])) {
                $entry['isBench'] = true;
            }
            $out[] = $entry;
        }

        return $out;
    }
}
