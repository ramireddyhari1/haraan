<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\User;
use App\Services\DistrictService;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;

/**
 * District Home — the local community snapshot for the GameHub District tab.
 */
final class DistrictsController extends Controller
{
    /**
     * GET /api/districts/summary
     * Defaults to the signed-in viewer's district/state; ?district= & ?state=
     * override (so any district page can be browsed). Optional auth.
     */
    public function summary(Request $request, DistrictService $service): JsonResponse
    {
        $viewer = $request->attributes->get('auth_user');
        $viewer = $viewer instanceof User ? $viewer : null;

        $district = $request->query('district') ?: $viewer?->district;
        $state = $request->query('state') ?: $viewer?->state;

        if (empty($district)) {
            return response()->json([
                'error' => 'No district yet. Complete your profile to unlock your District Home.',
            ], 422);
        }

        // A signed-out phone sends only the district its GPS resolved to, and the
        // geocoder's name can differ from the one players saved ("Kadapa" vs "YSR Kadapa").
        // Read both off the players registered there, so the District board can still
        // rank the right state.
        if (empty($state)) {
            [$district, $state] = $this->placeFromPlayers((string) $district);
        }

        return response()->json([
            'data' => $service->summary((string) $district, $state !== null ? (string) $state : null),
        ]);
    }

    /**
     * The district as players spell it and the state most of them give, matched exactly
     * (any case) first, else where one name contains the other. Unchanged + null when
     * no player names it.
     *
     * @return array{0: string, 1: string|null}
     */
    private function placeFromPlayers(string $district): array
    {
        $needle = mb_strtolower(trim($district));
        if ($needle === '') {
            return [$district, null];
        }
        $base = fn () => User::query()
            ->where('is_guest', false)
            ->whereNotNull('state')->where('state', '!=', '')
            ->whereNotNull('district')->where('district', '!=', '');

        $row = $base()->whereRaw('LOWER(district) = ?', [$needle])
            ->selectRaw('district, state, COUNT(*) AS n')->groupBy('district', 'state')
            ->orderByDesc('n')->first();
        if ($row === null && mb_strlen($needle) >= 4) {
            $row = $base()
                ->where(fn ($q) => $q->whereRaw('LOWER(district) LIKE ?', ['%'.$needle.'%'])
                    ->orWhereRaw('? LIKE \'%\' || LOWER(district) || \'%\'', [$needle]))
                ->selectRaw('district, state, COUNT(*) AS n')->groupBy('district', 'state')
                ->orderByDesc('n')->first();
        }

        return $row === null ? [$district, null] : [(string) $row->district, (string) $row->state];
    }
}
