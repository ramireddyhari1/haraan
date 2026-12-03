<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Http\Requests\Event\StoreEventRequest;
use App\Http\Requests\Event\UpdateEventRequest;
use App\Http\Resources\EventResource;
use App\Models\Event;
use App\Models\User;
use App\Support\CityResolver;
use App\Support\ContentCache;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;

/**
 * CRUD operations for events.
 */
final class EventsController extends Controller
{
    /**
     * GET /api/events — the list the app's Events tab reads.
     *
     * Published only, always. This route sits outside the auth.jwt group, so it is
     * wide open: it used to apply no status filter at all and served every app user
     * the admin's drafts (a test listing, "REDDY LIVE TEST", was live in the app's
     * For You rail — the website never showed it, which is how the mismatch surfaced).
     *
     * The old `?status=` parameter is gone rather than defaulted. Nothing passes it,
     * and honouring it on a public route would be the same leak with an extra step —
     * `?status=draft` would just hand the drafts back. Anything that legitimately
     * needs unpublished events is an admin surface: Filament queries Eloquent
     * directly, and the partner console has its own authenticated endpoints.
     *
     * lower(status) because the column carries mixed casing (see the Event mutator).
     */
    public function index(Request $request): JsonResponse
    {
        // Local-first, never filtered: all published events are returned, but the
        // viewer's city floats to the top so "near me" leads. The native app can't
        // read the header's haraan_city cookie, so it passes ?city=; the web falls
        // back to that cookie (CityResolver). Ordered in the DB so the float survives
        // pagination — a page of the newest events won't bury the local ones.
        $city = trim((string) $request->query('city', '')) ?: CityResolver::selected();

        $query = Event::query()
            // ticketTypes: the card price comes from the tiers via Event::fromPrice(),
            // so without this the list is one extra query per event.
            ->with(['partner.hostProfile', 'slots', 'ticketTypes'])
            // A finished event drops out of "what's on" — it used to sit in the app's
            // Events tab forever, and was still bookable. Detail pages keep working.
            ->notFinished()
            ->whereRaw('lower(status) = ?', ['published']);

        if ($request->filled('search')) {
            $term = (string) $request->query('search');
            $query->where(function ($q) use ($term): void {
                $q->where('title', 'like', "%{$term}%")
                  ->orWhere('location', 'like', "%{$term}%")
                  ->orWhere('venue', 'like', "%{$term}%");
            });
        }

        if (! empty($city)) {
            $query->orderByRaw('CASE WHEN lower(city) = lower(?) THEN 0 ELSE 1 END', [$city]);
        }
        $query->orderByDesc('created_at');

        // Clamped: an unbounded ?limit= let one request pull every event with its tiers.
        $limit = min(50, max(1, (int) $request->query('limit', '20')));

        if ($request->filled('search')) {
            return EventResource::collection($query->paginate($limit))->response();
        }

        // The unsearched list is the Events tab every phone polls, and it is the same for
        // everyone in a city — so it is built once and shared (10 s; any event / tier / slot
        // save drops it at once, see ContentCache). It is built as a guest, then each
        // viewer's own "following this host" flags are filled in below.
        $page = max(1, (int) $request->query('page', '1'));
        $key = 'list:'.md5(json_encode([mb_strtolower((string) $city), $limit, $page]));
        $payload = ContentCache::remember('events', $key, 10, function () use ($query, $limit, $request): array {
            $asGuest = $request->duplicate();
            $asGuest->setUserResolver(static fn () => null);

            return EventResource::collection($query->paginate($limit))->response($asGuest)->getData(true);
        });

        return response()->json($this->withFollowing($payload, $request->user()));
    }

    /**
     * Set host.isFollowing on a shared (guest-built) list for [$viewer] — one query for the
     * whole page instead of the one-per-card the resource does.
     *
     * @param  array<string, mixed>  $payload
     * @return array<string, mixed>
     */
    private function withFollowing(array $payload, mixed $viewer): array
    {
        if (! $viewer instanceof User || empty($payload['data'])) {
            return $payload;
        }
        $slugs = collect($payload['data'])->pluck('host.slug')->filter()->unique()->values();
        if ($slugs->isEmpty()) {
            return $payload;
        }
        $followed = DB::table('host_followers')
            ->join('host_profiles', 'host_profiles.user_id', '=', 'host_followers.host_id')
            ->where('host_followers.user_id', $viewer->id)
            ->whereIn('host_profiles.slug', $slugs)
            ->pluck('host_profiles.slug')
            ->flip();

        foreach ($payload['data'] as $i => $row) {
            if (is_array($row['host'] ?? null)) {
                $payload['data'][$i]['host']['isFollowing'] = isset($followed[$row['host']['slug']]);
            }
        }

        return $payload;
    }

    /**
     * GET /api/events/{id} — public, so published only. Filtering the list alone would
     * have left the back door open: a draft's full detail was fetchable by id.
     */
    public function show(string $id, Request $request): JsonResponse
    {
        $event = Event::query()
            ->with(['partner.hostProfile', 'slots', 'ticketTypes'])
            ->whereRaw('lower(status) = ?', ['published'])
            ->where('id', $id)
            ->first();

        if ($event === null) {
            return response()->json(['error' => 'Event not found'], 404);
        }

        // Record the open for Views analytics (best-effort; never blocks the response).
        \App\Support\EventViewRecorder::record($event, $request);

        return response()->json(['data' => (new EventResource($event))->asDetail()]);
    }

    public function store(StoreEventRequest $request): JsonResponse
    {
        $authUser = $request->attributes->get('auth_user');

        if (!$authUser instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }

        // Only partners (hosts) and Haraan admins create events. Any signed-in player could
        // before — and publish it straight away.
        if (! $authUser->isSuperAdmin() && ! $authUser->hasRoleEither(['PARTNER'])) {
            return response()->json(['error' => 'Only event hosts can create events.'], 403);
        }

        $validated = $request->validated();

        $event = Event::query()->create([
            'title'           => $validated['title'],
            'description'     => $validated['description'] ?? '',
            'category'        => $validated['category'] ?? 'GENERAL',
            'booking_format'  => $validated['bookingFormat'] ?? 'HYBRID',
            'visibility'      => $validated['visibility'] ?? 'PUBLIC',
            'access_code'     => $validated['accessCode'] ?? null,
            'location'        => $validated['location'] ?? '',
            'venue'           => $validated['venue'] ?? '',
            'date'            => $validated['date'] ?? null,
            'time'            => $validated['time'] ?? '',
            'price'           => (float) ($validated['price'] ?? 0),
            'total_slots'     => (int) ($validated['totalSlots'] ?? 0),
            'available_slots' => (int) ($validated['availableSlots'] ?? $validated['totalSlots'] ?? 0),
            'images'          => $validated['images'] ?? [],
            'status'          => $validated['status'] ?? 'DRAFT',
            'partner_id'      => $authUser->id,
            'seat_rows'       => $validated['seatRows'] ?? null,
            'seats_per_row'   => $validated['seatsPerRow'] ?? null,
            'seat_selection'  => (bool) ($validated['seatSelection'] ?? true),
        ]);

        return response()->json([
            'message' => 'Event created',
            'data'    => new EventResource($event),
        ], 201);
    }

    public function update(UpdateEventRequest $request, string $id): JsonResponse
    {
        $event = Event::query()->find($id);

        if ($event === null) {
            return response()->json(['error' => 'Event not found'], 404);
        }

        // Only the event's own host (or a desk user of that host) and Haraan admins may edit
        // it. This had no check at all: any signed-in app user could change any event's
        // price, status and ticket counts.
        $authUser = $request->attributes->get('auth_user');
        if (! $authUser instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }
        if (! $authUser->isSuperAdmin() && (int) $event->partner_id !== (int) $authUser->effectivePartnerId()) {
            return response()->json(['error' => 'Forbidden'], 403);
        }

        $validated = $request->validated();

        $event->fill(array_filter([
            'title'           => $validated['title'] ?? null,
            'description'     => $validated['description'] ?? null,
            'category'        => $validated['category'] ?? null,
            'location'        => $validated['location'] ?? null,
            'venue'           => $validated['venue'] ?? null,
            'date'            => $validated['date'] ?? null,
            'time'            => $validated['time'] ?? null,
            'price'           => isset($validated['price']) ? (float) $validated['price'] : null,
            'status'          => $validated['status'] ?? null,
            'images'          => $validated['images'] ?? null,
            'total_slots'     => isset($validated['totalSlots']) ? (int) $validated['totalSlots'] : null,
            'available_slots' => isset($validated['availableSlots']) ? (int) $validated['availableSlots'] : null,
        ], static fn ($v) => $v !== null));

        $event->save();

        return response()->json([
            'message' => 'Event updated',
            'data'    => new EventResource($event),
        ]);
    }

    public function categories(): JsonResponse
    {
        return response()->json([
            'data' => [
                'SPORTS', 'MUSIC', 'COMEDY', 'WORKSHOP', 'ADVENTURE',
                'FOOD', 'NIGHTLIFE', 'FESTIVAL', 'THEATER', 'EXHIBITION',
            ],
        ]);
    }
}
