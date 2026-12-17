<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\LiveMatch;
use App\Models\MatchStream;
use App\Models\User;
use App\Services\YouTube\YouTubeLive;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;

/**
 * YouTube Live over HTTP. The video goes phone → YouTube; these endpoints connect the player's
 * channel and create/end the broadcasts on it.
 *
 * Channel (auth.jwt, under /api/youtube): state, connect, re-check live, disconnect.
 * Streaming (auth.jwt + actionboard.profile, under /api/matches): go live, heartbeat, end.
 */
final class YouTubeLiveController extends Controller
{
    public function __construct(private readonly YouTubeLive $youtube) {}

    /** GET /api/youtube */
    public function show(Request $request): JsonResponse
    {
        return response()->json($this->youtube->connectionState($this->user($request)));
    }

    /** POST /api/youtube/connect {auth_code} */
    public function connect(Request $request): JsonResponse
    {
        $data = $request->validate(['auth_code' => ['required', 'string', 'max:2048']]);

        return response()->json($this->youtube->connect($this->user($request), (string) $data['auth_code']));
    }

    /** POST /api/youtube/check */
    public function check(Request $request): JsonResponse
    {
        return response()->json($this->youtube->recheck($this->user($request)));
    }

    /** DELETE /api/youtube */
    public function disconnect(Request $request): JsonResponse
    {
        $user = $this->user($request);
        $this->youtube->disconnect($user);

        return response()->json($this->youtube->connectionState($user));
    }

    /** POST /api/matches/{id}/stream */
    public function start(Request $request, string $id): JsonResponse
    {
        $user = $this->user($request);
        $match = LiveMatch::query()->find($id);
        if ($match === null) {
            return response()->json(['error' => 'Match not found.'], 404);
        }

        return response()->json($this->youtube->start($user, $match), 201);
    }

    /** POST /api/matches/{id}/stream/{stream}/heartbeat {connected: bool} */
    public function heartbeat(Request $request, string $id, string $stream): JsonResponse
    {
        $row = $this->ownStream($request, $id, $stream);
        if ($row === null) {
            return response()->json(['error' => 'Stream not found.'], 404);
        }

        return response()->json($this->youtube->heartbeat($row, $request->boolean('connected')));
    }

    /** DELETE /api/matches/{id}/stream/{stream} */
    public function stop(Request $request, string $id, string $stream): JsonResponse
    {
        $row = $this->ownStream($request, $id, $stream);
        if ($row === null) {
            return response()->json(['error' => 'Stream not found.'], 404);
        }

        $this->youtube->end($row, 'streamer');

        return response()->json(['stream' => $row->id, 'onAir' => false, 'reason' => $row->ended_reason]);
    }

    private function user(Request $request): User
    {
        $user = $request->attributes->get('auth_user');
        abort_unless($user instanceof User, 401, 'Unauthorized');

        return $user;
    }

    private function ownStream(Request $request, string $matchId, string $streamId): ?MatchStream
    {
        return MatchStream::query()
            ->whereKey($streamId)
            ->where('match_id', $matchId)
            ->where('user_id', $this->user($request)->id)
            ->first();
    }
}
