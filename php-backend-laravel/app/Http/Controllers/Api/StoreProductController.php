<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\StoreProduct;
use Illuminate\Http\JsonResponse;
use Illuminate\Support\Facades\Cache;

/**
 * GET /api/store/products — the Store tab's products. Public: browsing needs no account.
 * Cached briefly; a product save in /control clears it (StoreProduct::booted).
 */
class StoreProductController extends Controller
{
    public function index(): JsonResponse
    {
        $payload = Cache::remember(StoreProduct::API_CACHE_KEY, 60, static function (): array {
            $tag = StoreProduct::amazonTag();

            return [
                // Amazon requires this statement wherever its affiliate links appear.
                'disclosure' => 'As an Amazon Associate, Haraan earns from qualifying purchases.',
                'products' => StoreProduct::query()->live()->get()
                    ->map(fn (StoreProduct $p) => $p->toApi($tag))
                    ->values()
                    ->all(),
            ];
        });

        return response()->json($payload);
    }
}
