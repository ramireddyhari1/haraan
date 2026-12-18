<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\LiveMatch;
use App\Models\Tournament;
use App\Models\TournamentTeam;
use App\Models\User;
use App\Services\Tournaments\TournamentBoard;
use App\Services\Tournaments\TournamentManager;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Validation\Rule;
use InvalidArgumentException;

/**
 * The host running a tournament: entering teams, drawing up fixtures, adding knockout games.
 * Every write answers with the tournament as GET /api/tournaments/{id} reads it, so the app
 * redraws from one response. The rules live in TournamentManager, shared with /control.
 */
class TournamentBoardController extends Controller
{
    public function __construct(private readonly TournamentManager $manager) {}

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
            'members' => ['present', 'array', 'max:'.TournamentManager::MAX_SQUAD],
            'members.*.id' => ['nullable', 'string', 'max:40'],
            'members.*.name' => ['required', 'string', 'max:60'],
            'members.*.isCaptain' => ['nullable', 'boolean'],
            'members.*.isViceCaptain' => ['nullable', 'boolean'],
            'members.*.isBench' => ['nullable', 'boolean'],
        ]);

        return $this->attempt(fn () => $this->manager->addTeam($t, $v['name'], $v['emblem'] ?? null, $v['members'], $user), $t, $user, 201);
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

        return $this->attempt(fn () => $this->manager->removeTeam($tt), $t, $user);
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

        return $this->attempt(fn () => $this->manager->generate($t), $t, $user, 201);
    }

    /** Draws the next knockout round: from the table after the league, or from the winners. */
    public function nextRound(Request $request, string $id): JsonResponse
    {
        [$t, $user, $error] = $this->hostOnly($request, $id);
        if ($error) {
            return $error;
        }

        return $this->attempt(fn () => $this->manager->nextRound($t), $t, $user, 201);
    }

    /** POST /api/tournaments/{id}/fixtures  {home_team_id, away_team_id, stage} — one game. */
    public function addFixture(Request $request, string $id): JsonResponse
    {
        [$t, $user, $error] = $this->hostOnly($request, $id);
        if ($error) {
            return $error;
        }
        try {
            $this->manager->assertFixtures($t);
        } catch (InvalidArgumentException $e) {
            return response()->json(['error' => $e->getMessage()], 422);
        }
        $v = $request->validate([
            'home_team_id' => ['required', 'integer'],
            'away_team_id' => ['required', 'integer', 'different:home_team_id'],
            'stage' => ['required', Rule::in(array_keys(TournamentBoard::STAGES))],
        ]);

        return $this->attempt(fn () => $this->manager->addFixture($t, (int) $v['home_team_id'], (int) $v['away_team_id'], $v['stage']), $t, $user, 201);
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

        return $this->attempt(fn () => $this->manager->removeFixture($m), $t, $user);
    }

    /** Run a change; a refusal is a 422 with its sentence, success the redrawn board. */
    private function attempt(callable $change, Tournament $t, User $user, int $code = 200): JsonResponse
    {
        try {
            $change();
        } catch (InvalidArgumentException $e) {
            return response()->json(['error' => $e->getMessage()], 422);
        }

        return $this->board($t, $user, $code);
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

    private function board(Tournament $t, User $user, int $code = 200): JsonResponse
    {
        return response()->json([
            'data' => TournamentsController::payload($t, $user) + ['board' => TournamentBoard::payload($t, $user)],
        ], $code);
    }
}
