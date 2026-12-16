<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\AcademyFeePayment;
use App\Models\Booking;
use App\Models\BookingPayment;
use App\Models\Event;
use App\Models\LiveMatch;
use App\Models\BatchAttendance;
use App\Models\BatchEnrollment;
use App\Models\CustomerPackage;
use App\Models\PackageRedemption;
use App\Models\VenuePackage;
use App\Models\PartnerManager;
use App\Models\PartnerPayoutAccount;
use App\Support\PayoutAccountEditor;
use App\Models\PayoutBatch;
use App\Models\User;
use App\Filament\Resources\PartnerStaff\PartnerStaffResource;
use Illuminate\Support\Str;
use App\Support\JwtService;
use App\Models\ShiftSession;
use App\Models\Venue;
use App\Models\VenueBatch;
use App\Models\VenueBlock;
use App\Models\VenueBlockedDate;
use App\Models\VenueCourt;
use App\Models\VenueSlot;
use App\Services\BookingLedger;
use App\Services\BookingNotifier;
use App\Services\BookingService;
use App\Services\PartnerSettlement;
use App\Services\RazorpayGateway;
use App\Support\BusinessClock;
use App\Support\CourtOccupancy;
use App\Support\VenueDayGrid;
use App\Support\PartnerInsights;
use App\Support\BookingReport;
use App\Support\PartnerCapabilities;
use App\Support\PartnerLane;
use Illuminate\Http\JsonResponse;
use Illuminate\Support\Carbon;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Illuminate\Support\Facades\Log;

/**
 * Read/dashboard API for the partner mobile app. Everything is scoped to the
 * signed-in partner (auth.jwt + auth.partner). Successful bookings carry the
 * status "CONFIRMED"; cancelled/refunded/failed are excluded from money math.
 *
 * Ticket check-in is intentionally NOT here — the app reuses the existing
 * host-gated flow: GET /api/bookings/resolve/{code} and
 * PATCH /api/bookings/{id}/check-in.
 */
class PartnerController extends Controller
{
    private const PAID = 'CONFIRMED';

    /** Case-insensitive money statuses, matching the web analytics widgets. */
    private const PAID_STATUSES = ['confirmed', 'paid', 'completed'];

    /** A fee falling due within this many days shows as "due soon". */
    private const FEE_DUE_SOON_DAYS = 5;

    /** A pass expiring within this many days shows as "expiring soon". */
    private const PASS_EXPIRY_SOON_DAYS = 7;

    public function __construct(
        private readonly BookingService $bookings,
        private readonly BookingLedger $ledger,
        private readonly RazorpayGateway $razorpay,
    ) {
    }

    /**
     * The branch behind a `{id}` route parameter, or a 404.
     *
     * Every venue-scoped endpoint resolves its branch through here so the tenant
     * boundary and the per-staff branch assignment are applied in exactly one
     * place. `User::branches()` is always a real query, so a branch the caller may
     * not touch is not "forbidden" — it does not exist, and `findOrFail` says 404
     * rather than leaking that the id belongs to a sibling branch.
     */
    private function branch(Request $request, string $id): Venue
    {
        return $request->user()->branches()->findOrFail($id);
    }

    /**
     * Branches in play for a request: all the caller may see, or just the one they
     * asked for with `?venue_id=`.
     *
     * The business-level screens (overview, bookings, customers, payouts) sum
     * across every branch by default — that is the owner's "All branches" view.
     * Passing a branch id narrows them to it, which is what the switcher does.
     * An id the caller may not reach yields an empty set rather than an error, so
     * a stale switcher selection reads as "nothing here" instead of a broken page.
     *
     * @return \Illuminate\Support\Collection<int, int>
     */
    private function branchIds(Request $request)
    {
        $query = $request->user()->branches();
        $only = $this->branchFilter($request);

        if ($only !== null) {
            $query->where('id', $only);
        }

        return $query->pluck('id');
    }

    /** The `?venue_id=` the caller asked to narrow to, or null for all branches. */
    private function branchFilter(Request $request): ?int
    {
        $raw = $request->query('venue_id');

        return (is_string($raw) && $raw !== '' && ctype_digit($raw)) ? (int) $raw : null;
    }

    /**
     * GET /api/partner/context — who this is, what they run, and which branches
     * they may act on. The first call a client makes after signing in.
     *
     * Everything the shell needs to draw itself comes from here, so the app never
     * has to infer its own shape:
     *
     *   business.capabilities   which sections exist at all
     *   branches[]              what the switcher offers — already scoped, so a
     *                           desk person is simply not told the others exist
     *   altitude                owner | manager | desk — which nav graph to mount
     *
     * `altitude` decides layout, never access. A client that ignores it and calls
     * a branch endpoint it shouldn't still gets a 404 from {@see branch()}.
     */
    public function context(Request $request): JsonResponse
    {
        $user = $request->user();
        $owner = $user->isDeskStaff()
            ? User::query()->find($user->effectivePartnerId())
            : $user;

        // A desk person whose owner row has vanished has no business to belong to;
        // fall back to their own record rather than dereferencing null.
        $owner ??= $user;

        $businessCaps = PartnerCapabilities::forBusiness($owner);

        $branches = $user->branches()
            ->orderBy('branch_label')
            ->orderBy('name')
            ->get()
            ->map(fn (Venue $v): array => [
                'id'           => $v->id,
                'name'         => $v->name,
                'branch'       => $v->branchName(),
                'code'         => $v->branch_code,
                'kind'         => $v->kind ?? 'sports',
                'city'         => $v->city ?? $v->location ?? null,
                'is_active'    => (bool) $v->is_active,
                'capabilities' => PartnerCapabilities::forBranch($v, $owner),
            ])
            ->values();

        return response()->json([
            'business' => [
                'id'   => $owner->id,
                'name' => $owner->name,
                // ONE dimension. `type` is the stored value the app already knows
                // ('event' | 'venue' | 'cafe'); `lane` is the console it mounts,
                // derived, so a client never has to hold the mapping itself.
                'type'         => $owner->partner_type ?? 'venue',
                'type_label'   => PartnerLane::typeLabel($owner->partner_type),
                'lane'         => $owner->partnerLane(),
                'capabilities' => $businessCaps,
            ],
            'user' => [
                'id'          => $user->id,
                'name'        => $user->name,
                'altitude'    => $user->partnerAltitude(),
                'permissions' => $user->isDeskStaff()
                    ? ($user->staff_permissions ?? [])
                    : User::STAFF_PERMISSIONS,
            ],
            'branches' => $branches,
        ]);
    }

    /** GET /api/partner/overview — headline numbers for the home screen. */
    public function overview(Request $request): JsonResponse
    {
        $partnerId = $request->user()->effectivePartnerId();

        $venueIds = $this->branchIds($request);
        $onOneBranch = $this->branchFilter($request) !== null;

        // Events carry a partner, never a venue, so there is no honest way to say
        // which BRANCH an event belongs to. Rather than let a chain's ticket
        // revenue land inside one branch's total — "Koramangala made ₹4L" when
        // most of it was a citywide event — a branch-scoped overview drops events
        // from the money entirely and says so in `scope`.
        //
        // Attributing events to a branch needs `events.venue_id`; until that
        // exists, silence is the only truthful answer here.
        $eventIds = $onOneBranch
            ? collect()
            : Event::query()->where('partner_id', $partnerId)->pluck('id');

        $paid = fn () => Booking::query()
            ->where('status', self::PAID)
            ->where(function ($q) use ($eventIds, $venueIds): void {
                $q->whereIn('event_id', $eventIds)->orWhereIn('venue_id', $venueIds);
            });

        // 14-day revenue trend across everything in scope, for the home hero
        // sparkline. Gaps filled with 0.
        // Fourteen LOCAL days: a booking at 1 AM IST belongs to that morning,
        // not to the previous UTC date.
        $start = BusinessClock::now()->startOfDay()->subDays(13);
        $rows = (clone $paid())->where('created_at', '>=', $start->copy()->utc())->get(['total_amount', 'convenience_fee', 'booking_type', 'created_at']);
        $byDay = [];
        foreach ($rows as $row) {
            $k = BusinessClock::local($row->created_at)->format('Y-m-d');
            // Slot money only: the online fees are Haraan's, not the partner's revenue.
            $byDay[$k] = ($byDay[$k] ?? 0) + $row->slotValue();
        }
        $trend = [];
        for ($i = 0; $i < 14; $i++) {
            $trend[] = round($byDay[$start->copy()->addDays($i)->format('Y-m-d')] ?? 0, 2);
        }

        return response()->json([
            'partner' => [
                'name' => $request->user()->name,
                'type' => $request->user()->partner_type, // 'event' | 'venue' | null
            ],
            // What these numbers actually cover, so the app can title the screen
            // "Koramangala" vs "All branches" instead of guessing from its own state.
            'scope' => [
                'venue_id'        => $this->branchFilter($request),
                'branches'        => $venueIds->count(),
                'includes_events' => ! $onOneBranch,
            ],
            'events' => [
                'total'    => $eventIds->count(),
                'upcoming' => $onOneBranch ? 0 : Event::query()->where('partner_id', $partnerId)
                    ->whereDate('date', '>=', BusinessClock::today())->count(),
            ],
            'venues' => [
                'total' => $venueIds->count(),
            ],
            'sales' => [
                'revenue'        => round((float) (clone $paid())->sum(DB::raw(Booking::SLOT_VALUE_SQL)), 2),
                'tickets_sold'   => (int) (clone $paid())->sum('quantity'),
                'bookings_total' => (clone $paid())->count(),
                // Today at the venue, not the server's UTC day.
                'bookings_today' => (clone $paid())->whereBetween('created_at', BusinessClock::dayBoundsUtc())->count(),
                'online'         => (clone $paid())->where('channel', 'online')->count(),
                'offline'        => (clone $paid())->where('channel', 'offline')->count(),
                'cancelled'      => Booking::query()
                    ->whereRaw('lower(status) in (?, ?, ?)', ['cancelled', 'refunded', 'failed'])
                    ->where(function ($q) use ($eventIds, $venueIds): void {
                        $q->whereIn('event_id', $eventIds)->orWhereIn('venue_id', $venueIds);
                    })->count(),
            ],
            'trend' => $trend,
        ]);
    }

    /** GET /api/partner/events — the partner's own events with a sales rollup. */
    public function events(Request $request): JsonResponse
    {
        $partnerId = $request->user()->effectivePartnerId();

        $events = Event::query()
            ->where('partner_id', $partnerId)
            ->orderByDesc('date')
            ->get()
            ->map(fn (Event $e): array => $this->eventSummary($e));

        return response()->json(['data' => $events]);
    }

    /** GET /api/partner/events/{id} — one event, its sales and recent bookings. */
    public function showEvent(Request $request, string $id): JsonResponse
    {
        $partnerId = $request->user()->effectivePartnerId();

        $event = Event::query()->where('partner_id', $partnerId)->findOrFail($id);

        $bookings = Booking::query()
            ->where('event_id', $event->id)
            ->with(['user:id,name', 'payments'])
            ->latest()
            ->limit(50)
            ->get()
            ->map(fn (Booking $b): array => $this->bookingSummary($b));

        return response()->json([
            'event'    => $this->eventSummary($event),
            'bookings' => $bookings,
        ]);
    }

    /**
     * GET /api/partner/manager — the Haraan employee assigned to this partner in
     * /control, for the card on top of Venues. Desk staff see their owner's manager.
     * `data` is null when nobody is assigned (or the card is hidden); the client then
     * shows plain Haraan support using `support_whatsapp`.
     */
    public function manager(Request $request): JsonResponse
    {
        $row = PartnerManager::query()
            ->with('manager')
            ->where('partner_id', $request->user()->effectivePartnerId())
            ->first();

        return response()->json([
            'data' => $row?->toCard(),
            'support_whatsapp' => \App\Models\AppSetting::get('support_whatsapp') ?: null,
        ]);
    }

    /** GET /api/partner/venues — the partner's own venues with a bookings rollup. */
    public function venues(Request $request): JsonResponse
    {
        $venues = $request->user()->branches()
            ->orderBy('branch_label')
            ->orderBy('name')
            ->get()
            ->map(fn (Venue $v): array => $this->venueSummary($v));

        return response()->json(['data' => $venues]);
    }

    /** GET /api/partner/venues/{id} — one venue, its slots and upcoming bookings. */
    public function showVenue(Request $request, string $id): JsonResponse
    {
        $venue = $request->user()->branches()->with('slots')->findOrFail($id);

        $bookings = Booking::query()
            ->where('venue_id', $venue->id)
            ->with(['user:id,name', 'payments'])
            ->orderByDesc('slot_date')
            ->limit(50)
            ->get()
            ->map(fn (Booking $b): array => $this->bookingSummary($b));

        return response()->json([
            'venue'    => $this->venueSummary($venue),
            'slots'    => $venue->slots->map(fn ($s): array => [
                'id'    => $s->id,
                'label' => $s->label ?? $s->name ?? null,
                'price' => $s->price ?? null,
            ]),
            'bookings' => $bookings,
        ]);
    }

    /**
     * GET /api/partner/bookings — a unified recent-sales feed across the
     * partner's events and venues, newest first.
     */
    public function bookings(Request $request): JsonResponse
    {
        $partnerId = $request->user()->effectivePartnerId();
        $venueIds = $this->branchIds($request);
        // Same rule as overview(): an event has no branch, so narrowing to one
        // branch drops events rather than pretending they happened there.
        $onOneBranch = $this->branchFilter($request) !== null;

        // ?date=Y-m-d: that day's venue bookings, all of them — what the desk's day list
        // and its Collected/Due add up. The feed used to be only the latest 100 rows, so
        // at a busy venue a day's advance bookings dropped out of its own totals.
        $date = $request->query('date');
        $date = is_string($date) && preg_match('/^\d{4}-\d{2}-\d{2}$/', $date) ? $date : null;

        $bookings = Booking::query()
            ->when($date !== null, fn ($q) => $q
                ->whereIn('venue_id', $venueIds)
                ->whereDate('slot_date', $date))
            ->when($date === null, fn ($q) => $q->where(function ($q) use ($partnerId, $venueIds, $onOneBranch): void {
                $q->whereIn('venue_id', $venueIds);

                if (! $onOneBranch) {
                    $q->orWhereHas('event', fn ($e) => $e->where('partner_id', $partnerId));
                }
            }))
            ->with(['event:id,title', 'venue:id,name,branch_label', 'user:id,name,phone,email', 'payments'])
            ->latest()
            ->limit($date !== null ? 1000 : 100)
            ->get()
            ->map(fn (Booking $b): array => $this->bookingSummary($b) + [
                'event'  => $b->event?->title,
                'venue'  => $b->venue?->name,
                // Which outlet took it — the only way to read a mixed chain feed.
                'branch' => $b->venue?->branchName(),
            ]);

        return response()->json(['data' => $bookings]);
    }

    /** Pull the ticket code out of `haraan:ticket:<code>`, or accept it raw. */
    private static function ticketCodeOf(string $raw): string
    {
        $raw = trim($raw);

        if (preg_match('/ticket[:\/]([A-Za-z0-9]{6,})/i', $raw, $m) === 1) {
            return $m[1];
        }

        return $raw;
    }

    /**
     * GET /api/partner/today — the shift board.
     *
     * Home used to open on all-time revenue and a strip counting how many venues
     * the owner has. Neither answers the question somebody actually opens this
     * app between customers to ask, which is "what is happening on my courts
     * today, and who owes me money". This endpoint answers exactly that and
     * nothing else.
     *
     * Two rules it holds to:
     *  - Capacity counts CELLS, court by court, the same unit the desk grid draws,
     *    so "6 of 54" here and the grid over there can never disagree.
     *  - Money outstanding is `total - paid`, never the full total of an unpaid
     *    row: a booking half-settled in cash is not still owed in full.
     */
    public function today(Request $request): JsonResponse
    {
        $venues = $request->user()->branches()
            ->when($this->branchFilter($request), fn ($q, $id) => $q->where('id', $id))
            ->get(['id', 'name', 'branch_label', 'slot_minutes']);
        $slotLength = fn ($venueId): int => (int) ($venues->firstWhere('id', $venueId)?->slotLength() ?? 60);

        // The venue's today. In UTC this flipped at 05:30 IST, so from midnight
        // until then Home showed yesterday's sheet under "TODAY".
        $date = BusinessClock::today();

        if ($venues->isEmpty()) {
            return response()->json(['data' => $this->emptyDay($date)]);
        }

        $venueIds = $venues->pluck('id');

        // A venue closed for maintenance has no capacity today — counting its
        // slots would report an occupancy the owner cannot possibly fill.
        $blocked = VenueBlockedDate::query()
            ->whereIn('venue_id', $venueIds)->whereDate('date', $date)
            ->pluck('venue_id')->map(fn ($v) => (int) $v)->all();

        // Each venue's rows for today by the one day rule the website and checkout use.
        $day = Carbon::parse($date);
        $slotsByVenue = VenueSlot::query()->whereIn('venue_id', $venueIds)->where('is_available', true)
            ->get(['id', 'venue_id', 'day', 'time'])
            ->groupBy('venue_id')
            ->map(fn ($rows) => VenueSlot::forDate($rows, $day));
        $slots = $slotsByVenue->flatten(1);
        $slotById = $slots->keyBy('id');

        $courtsByVenue = VenueCourt::query()
            ->whereIn('venue_id', $venueIds)->where('is_active', true)
            ->get(['id', 'venue_id', 'name'])
            ->groupBy('venue_id');

        $capacity = 0;
        foreach ($venues as $venue) {
            if (in_array((int) $venue->id, $blocked, true)) {
                continue;
            }
            $slotCount = ($slotsByVenue->get($venue->id) ?? collect())->count();
            // A venue with no courts configured still sells its slots once.
            $courtCount = max(($courtsByVenue->get($venue->id) ?? collect())->count(), 1);
            $capacity += $slotCount * $courtCount;
        }

        $bookings = Booking::query()
            ->where('booking_type', 'venue')
            ->whereIn('venue_id', $venueIds)
            ->whereDate('slot_date', $date)
            ->with(['user:id,name', 'payments'])
            ->get();

        // A PENDING row is a player on the payment screen (or a checkout the release job
        // hasn't expired yet). It holds the court while it lasts, but it is not a sale:
        // counting it put "3 of 2 slots booked" on Home and inflated Expected and Due.
        $live = $bookings->reject(fn (Booking $b): bool => $this->isDead($b)
            || strtolower((string) $b->status) === 'pending');

        // What the customers were charged (an online booking's tax included), so a
        // booking paid in full can't read as owing nothing while "collected" tops "expected".
        // Slot money only — the partner sees court prices, never the online fees or tax
        // (Haraan's), so "expected", "collected" and "due" are all in slot rupees.
        $expected = round((float) $live->sum(fn (Booking $b): float => $b->slotValue()), 2);
        $collected = round((float) $live->sum(fn (Booking $b): float => $b->partnerPaid()), 2);
        // Where the money is: online came through Haraan (paid out later), the rest the
        // desk already holds. Read off the ledger rows, not the booking's last method —
        // an advance paid online + the balance in cash is two ways, not one.
        $split = self::paidSplit($live);
        $atVenueDue = round((float) $live->sum(fn (Booking $b): float => (float) ($b->pay_at_venue ?? 0) > 0 ? $b->balanceDue() : 0.0), 2);

        // Booked = court-hours taken, the same unit as the total, so the two can't
        // disagree the way "3 of 2" did. Each booking is placed by its slot or its own
        // hours, and a booking with no court takes every court.
        $occupied = [];
        foreach ($live as $b) {
            if (in_array((int) $b->venue_id, $blocked, true)) {
                continue;
            }
            $venueSlots = $slotsByVenue->get($b->venue_id) ?? collect();
            $courtIds = ($courtsByVenue->get($b->venue_id) ?? collect())->pluck('id')->map(fn ($id): int => (int) $id)->all();
            foreach ($this->slotIdsFor($b, $venueSlots, $slotLength($b->venue_id)) as $slotId) {
                foreach ($this->courtIdsFor($b, $courtIds) as $courtId) {
                    $occupied[$b->venue_id.'-'.$courtId.'-'.$slotId] = true;
                }
            }
        }
        $bookedCells = min(count($occupied), $capacity);

        $courtName = function (Booking $b) use ($courtsByVenue): string {
            $court = ($courtsByVenue->get($b->venue_id) ?? collect())
                ->firstWhere('id', (int) ($b->venue_court_id ?? 0));

            return (string) ($court->name ?? '');
        };
        $venueName = fn (Booking $b): string => (string) ($venues->firstWhere('id', $b->venue_id)?->name ?? '');

        $now = BusinessClock::now();
        $rows = $live->map(function (Booking $b) use ($slotById, $date, $now, $courtName, $venueName, $slotLength): array {
            // The slot's label, or the booking's own start: online and WhatsApp bookings
            // carry times but no slot, and read "—" in Next up, sorted last and never
            // went "on court".
            $time = $this->displayTime($b, $slotById);
            $start = $this->startOf($date, $time);
            // The booking's own hours when it has them, else one of the venue's slots (30
            // or 60 min); when the time can't be parsed at all it sorts last, not vanishes.
            $endMin = $this->endMinutesOf($b->end_time);
            $startMin = BookingService::timeToMinutes($b->start_time);
            $end = $start !== null && $endMin !== null && $startMin !== null && $endMin > $startMin
                ? $start->copy()->addMinutes($endMin - $startMin)
                : $start?->copy()->addMinutes($slotLength($b->venue_id));

            return [
                'time'     => $time,
                'sort'     => $start?->timestamp ?? PHP_INT_MAX,
                'running'  => $start !== null && $end !== null && $now->betweenIncluded($start, $end),
                'past'     => $end !== null && $now->greaterThan($end),
                'customer' => $b->isDeskBooking()
                    ? ($b->guest_name ?: 'Walk-in')
                    : ($b->attendee_name ?: $b->user?->name ?: 'Guest'),
                'venue'    => $venueName($b),
                'court'    => $courtName($b),
                'amount'   => $b->slotValue(),
                'paid'     => strtolower((string) $b->payment_status) === 'paid',
                // Owed at the counter: an advance booking's balance, or a walk-in's unpaid hour.
                'due'      => $b->balanceDue(),
                'advance'  => (float) ($b->pay_at_venue ?? 0) > 0,
                'walk_in'  => strtolower((string) $b->channel) === 'offline',
            ];
        })->sortBy('sort')->values();

        // What is still to come, with anything on court right now pinned in front.
        $ahead = $rows->filter(fn (array $r): bool => $r['running'] || ! $r['past'])->values();

        return response()->json([
            'data' => [
                'date'      => $date,
                'day_label' => BusinessClock::now()->format('D, j M'),
                // Whether the venues have ANY slots, on any day. Home's "get set up"
                // screen keys off this, not today's capacity: a closed day or a weekday
                // with no rows has no capacity either, and showed an established venue
                // "isn't bookable yet".
                'setup'     => [
                    'has_slots' => VenueSlot::query()->whereIn('venue_id', $venueIds)->where('is_available', true)->exists(),
                ],
                'capacity'  => [
                    'total'  => $capacity,
                    'booked' => $bookedCells,
                    'done'   => $rows->where('past', true)->count(),
                ],
                'money'     => [
                    'expected'  => $expected,
                    'collected' => $collected,
                    'due'       => round((float) $live->sum(fn (Booking $b): float => $b->balanceDue()), 2),
                    'online'    => $split['online'],
                    'cash'      => $split['cash'],
                    'upi'       => $split['upi'],
                    'card'      => $split['card'],
                    // Balances advance bookers still owe at the venue today.
                    'at_venue_due' => $atVenueDue,
                ],
                'chase'     => $this->chaseTotal($venueIds),
                'closed'    => $venues->whereIn('id', $blocked)
                    ->map(fn (Venue $v): array => ['id' => (int) $v->id, 'name' => (string) $v->name])
                    ->values(),
                'next'      => $ahead->take(4)->map(fn (array $r): array => collect($r)->except('sort')->all())->values(),
            ],
        ]);
    }

    /**
     * GET /api/partner/insights?week=Y-m-d — the charts under Home: channel split, the
     * week's bars against last week, busy hours and tomorrow's open slots.
     * Scoped like Home: every branch the caller may see, or `?venue_id=`.
     */
    /**
     * GET /api/partner/reviews?venue_id=&stars= — what players said about this partner's
     * venues: the average and 5→1 spread, plus the latest reviews. Live reviews only —
     * a review Haraan hid or deleted doesn't reach the partner, and partners never edit
     * a customer's words. The partner app and web app had no way to read these at all.
     */
    public function reviews(Request $request): JsonResponse
    {
        $venues = $request->user()->branches()
            ->when($this->branchFilter($request), fn ($q, $id) => $q->where('id', $id))
            ->get(['id', 'name']);
        $ids = $venues->pluck('id');

        $base = \App\Models\VenueReview::query()->whereIn('venue_id', $ids)->where('is_active', true);
        $spread = (clone $base)->selectRaw('rating, count(*) n')->groupBy('rating')->pluck('n', 'rating');
        $count = (int) $spread->sum();
        $stars = (int) $request->query('stars', 0);

        $rows = (clone $base)
            ->when($stars >= 1 && $stars <= 5, fn ($q) => $q->where('rating', $stars))
            ->latest()
            ->limit(60)
            ->get();
        $names = $venues->pluck('name', 'id');

        return response()->json(['data' => [
            'average' => $count > 0 ? round((float) (clone $base)->avg('rating'), 1) : null,
            'count' => $count,
            'spread' => collect([5, 4, 3, 2, 1])->mapWithKeys(fn (int $s) => [$s => (int) ($spread[$s] ?? 0)]),
            'this_month' => (clone $base)->where('created_at', '>=', now()->subDays(30))->count(),
            'reviews' => $rows->map(fn (\App\Models\VenueReview $r) => [
                'id' => $r->id,
                'name' => $r->name,
                'rating' => (int) $r->rating,
                'text' => (string) ($r->text ?? ''),
                'ago' => $r->agoLabel(),
                'played' => $r->isFromBooker(),
                'venue' => (string) ($names[$r->venue_id] ?? ''),
            ])->values(),
        ]]);
    }

    public function insights(Request $request): JsonResponse
    {
        $venues = $request->user()->branches()
            ->when($this->branchFilter($request), fn ($q, $id) => $q->where('id', $id))
            ->get(['id', 'name', 'slot_minutes']);

        $week = $request->query('week');

        return response()->json([
            'data' => (new PartnerInsights())->build($venues, is_string($week) ? $week : null),
        ]);
    }

    /**
     * GET /api/partner/insights/customers?period=week|month — the people behind the new vs
     * returning card, scoped like Home.
     */
    public function insightCustomers(Request $request): JsonResponse
    {
        $venues = $request->user()->branches()
            ->when($this->branchFilter($request), fn ($q, $id) => $q->where('id', $id))
            ->get(['id', 'name', 'slot_minutes']);
        $period = $request->query('period') === 'week' ? 'week' : 'month';

        return response()->json(['data' => (new PartnerInsights())->customers($venues, $period)]);
    }

    /**
     * The day's slot rows a booking occupies.
     *
     * Its own slot when it was sold against one; otherwise every slot whose hour its
     * start–end window overlaps. The app and web checkouts, WhatsApp and the bot store
     * start/end times and NO slot id — matching on the id alone is how a paid 7 AM
     * booking sat on the desk grid as "Open".
     *
     * @param  \Illuminate\Support\Collection<int, VenueSlot>  $slots  the day's rows for this venue
     * @return list<int>
     */
    private function slotIdsFor(Booking $b, $slots, int $length = 60): array
    {
        return CourtOccupancy::slotIdsFor($b, $slots, $length);
    }

    /**
     * The court columns a booking occupies: its own court, or — for a booking with no
     * court, which is a booking of the whole venue — every court.
     *
     * @param  list<int>  $courtIds  the venue's active courts ([] when it has none)
     * @return list<int>
     */
    private function courtIdsFor(Booking $b, array $courtIds): array
    {
        return CourtOccupancy::courtIdsFor($b, $courtIds);
    }

    /** Minutes-of-day a booking ends; midnight ("00:00" / "24:00") is the end of the day. */
    private function endMinutesOf(?string $label): ?int
    {
        return CourtOccupancy::endMinutesOf($label);
    }

    /** The time a booking starts, for display: its slot's label, else its own start. */
    private function displayTime(Booking $b, $slotById): string
    {
        $slotTime = (string) ($slotById->get($b->venue_slot_id)?->time ?? '');
        if ($slotTime !== '') {
            return $slotTime;
        }

        $start = BookingService::timeToMinutes($b->start_time);

        return $start === null ? '' : Carbon::today()->addMinutes($start)->format('g:i A');
    }

    /** A day with no venues in scope still has to answer in the same shape. */
    private function emptyDay(string $date): array
    {
        return [
            'date'      => $date,
            'day_label' => BusinessClock::now()->format('D, j M'),
            'setup'     => ['has_slots' => false],
            'capacity'  => ['total' => 0, 'booked' => 0, 'done' => 0],
            'money'     => ['expected' => 0.0, 'collected' => 0.0, 'due' => 0.0],
            'chase'     => ['count' => 0, 'amount' => 0.0],
            'closed'    => [],
            'next'      => [],
        ];
    }

    /**
     * Money owed across every date, not just today — the chase list does not
     * reset at midnight.
     *
     * Rows worth nothing are skipped: a zero-rupee booking carrying an "unpaid"
     * status is a data artefact, and counting it puts a debt on screen that
     * nobody can ever collect.
     */
    private function chaseTotal($venueIds): array
    {
        $owed = Booking::query()
            ->where('booking_type', 'venue')
            ->whereIn('venue_id', $venueIds)
            ->whereRaw('lower(coalesce(payment_status, ?)) <> ?', ['unpaid', 'paid'])
            ->where('total_amount', '>', 0)
            ->get(['status', 'booking_type', 'total_amount', 'tax_amount', 'amount_paid'])
            // A hold waiting on a QR is not money owed; it pays or it lapses.
            ->reject(fn (Booking $b): bool => $this->isDead($b) || strtolower((string) $b->status) === 'pending');

        return [
            'count'  => $owed->count(),
            'amount' => round(
                (float) $owed->sum(fn (Booking $b): float => $b->balanceDue()),
                2,
            ),
        ];
    }

    /**
     * Cancelled, refunded, failed and expired rows are not part of any day's numbers.
     *
     * `expired` is an online checkout whose payment hold ran out: the player never
     * paid and the slot went back on sale. Leaving it out of this list counted two
     * abandoned checkouts (₹640 + ₹55.90) as ₹696 "to collect" on a day with nothing
     * booked, and sent the desk chasing money nobody owed.
     */
    private function isDead(Booking $b): bool
    {
        return CourtOccupancy::isDead($b);
    }

    /** Booking statuses that carry no money and hold no slot. */
    private const DEAD_STATUSES = ['cancelled', 'refunded', 'failed', 'expired'];

    /**
     * A slot's start as a real moment.
     *
     * `venue_slots.time` is free text a partner typed ("6:00 AM"), and
     * `venue_slots.day` beside it is a TEMPLATE weekday, not a date — reading the
     * day from there is what put "Monday" under a Tuesday header in the bookings
     * feed. The date always comes from the caller.
     */
    private function startOf(string $date, string $time): ?Carbon
    {
        $time = trim($time);
        if ($time === '') {
            return null;
        }

        // A slot's "6:00 AM" is venue wall-clock time, so it is read in the
        // business zone; parsed in UTC it was 5½ hours late, and "on court" lit up
        // for the wrong booking.
        return BusinessClock::at($date, $time);
    }

    /**
     * GET /api/partner/matches — the games actually being played on this
     * partner's courts.
     *
     * Two groups, and the split is the whole point:
     *
     *   confirmed  the match sits on a CONFIRMED booking at one of these venues
     *              (`live_matches.venue_booking_id` -> `bookings.venue_id`). That
     *              is not an inference — the player booked this turf.
     *   nearby     a public match whose GPS lands inside {@see self::NEARBY_M} of
     *              the venue. Almost certainly on this turf; not provably so.
     *
     * They stay separate rather than merged and sorted, because an owner reading
     * "3 matches on right now" has to be able to tell which of the three the house
     * can actually vouch for. Private matches appear in neither group: their share
     * code is the only grant, and a venue owner does not hold it.
     */
    public function matches(Request $request): JsonResponse
    {
        $venues = $request->user()->branches()
            ->when($this->branchFilter($request), fn ($q, $id) => $q->where('id', $id))
            ->get(['id', 'name', 'location', 'branch_label', 'latitude', 'longitude']);

        if ($venues->isEmpty()) {
            return response()->json(['data' => ['confirmed' => [], 'nearby' => []]]);
        }

        // Booking -> venue in one lookup, so mapping each match below stays a
        // memory read instead of a query inside a loop.
        $bookingVenue = Booking::query()
            ->whereIn('venue_id', $venues->pluck('id'))
            ->pluck('venue_id', 'id');

        $byId = $venues->keyBy('id');
        $confirmed = collect();

        if ($bookingVenue->isNotEmpty()) {
            $confirmed = LiveMatch::query()
                ->whereIn('venue_booking_id', $bookingVenue->keys())
                ->where('updated_at', '>=', now()->subDays(30))
                ->orderByDesc('id')
                ->limit(80)
                ->get()
                ->map(function (LiveMatch $m) use ($bookingVenue, $byId): array {
                    $venue = $byId->get($bookingVenue[$m->venue_booking_id] ?? null);

                    return $this->matchRow($m, $venue, 'booking', null);
                });
        }

        $nearby = $this->nearbyMatches($venues, $confirmed->pluck('id'));

        return response()->json([
            'data' => [
                'confirmed' => $this->sortMatches($confirmed)->values(),
                'nearby'    => $this->sortMatches($nearby)->values(),
            ],
        ]);
    }

    /** How close a match's GPS has to land to count as "on this turf". */
    private const NEARBY_M = 200;

    /**
     * Public matches sitting on top of these venues by coordinates alone.
     *
     * SQL narrows with a bounding box per venue — a box can use the geo index
     * where haversine cannot — and the real circle is applied in PHP after, which
     * is what stops a corner of the box counting as "here". A venue with no
     * coordinates contributes nothing rather than matching everything.
     *
     * @param  \Illuminate\Support\Collection<int, Venue>  $venues
     * @param  \Illuminate\Support\Collection<int, string>  $excludeIds
     */
    private function nearbyMatches($venues, $excludeIds)
    {
        $located = $venues->filter(fn (Venue $v) => $v->latitude !== null && $v->longitude !== null);
        if ($located->isEmpty()) {
            return collect();
        }

        // ~200 m as degrees of latitude. Longitude degrees shrink towards the
        // poles, so the box is widened by 1/cos(lat) per venue below; skipping
        // that clips its east and west edges.
        $dLat = self::NEARBY_M / 111320;

        $rows = LiveMatch::query()
            ->whereNotNull('latitude')
            ->whereNotNull('longitude')
            ->where('is_private', false)
            ->where('updated_at', '>=', now()->subDays(7))
            ->when($excludeIds->isNotEmpty(), fn ($q) => $q->whereNotIn('id', $excludeIds))
            ->where(function ($q) use ($located, $dLat): void {
                foreach ($located as $v) {
                    $lat = (float) $v->latitude;
                    $lng = (float) $v->longitude;
                    $dLng = $dLat / max(cos(deg2rad($lat)), 0.01);
                    $q->orWhere(function ($b) use ($lat, $lng, $dLat, $dLng): void {
                        $b->whereBetween('latitude', [$lat - $dLat, $lat + $dLat])
                            ->whereBetween('longitude', [$lng - $dLng, $lng + $dLng]);
                    });
                }
            })
            ->orderByDesc('id')
            ->limit(120)
            ->get();

        return $rows->map(function (LiveMatch $m) use ($located): ?array {
            // Nearest venue wins, so a match between two of this partner's own
            // outlets is filed under the one it is actually on.
            $best = null;
            $bestM = null;
            foreach ($located as $v) {
                $d = $this->metresBetween(
                    (float) $m->latitude,
                    (float) $m->longitude,
                    (float) $v->latitude,
                    (float) $v->longitude,
                );
                if ($bestM === null || $d < $bestM) {
                    $bestM = $d;
                    $best = $v;
                }
            }

            return ($bestM !== null && $bestM <= self::NEARBY_M)
                ? $this->matchRow($m, $best, 'nearby', (int) round($bestM))
                : null;
        })->filter();
    }

    /** Great-circle distance in metres. */
    private function metresBetween(float $lat1, float $lng1, float $lat2, float $lng2): float
    {
        $dLat = deg2rad($lat2 - $lat1);
        $dLng = deg2rad($lng2 - $lng1);
        $a = sin($dLat / 2) ** 2
            + cos(deg2rad($lat1)) * cos(deg2rad($lat2)) * sin($dLng / 2) ** 2;

        return 6371000 * 2 * atan2(sqrt($a), sqrt(1 - $a));
    }

    /** Live first, then most recent — what is happening now sits at the top. */
    private function sortMatches($rows)
    {
        return $rows->sortByDesc(fn (array $r): string => ($r['isLive'] ? '1' : '0') . ($r['sortAt'] ?? ''));
    }

    /**
     * One match as the partner app reads it.
     *
     * Scores are read off the row rather than re-derived: cricket carries the
     * batting side's line in `score_text` ("120/4") while every other sport keeps
     * a plain number per side — the same rule the public match feed applies.
     */
    private function matchRow(LiveMatch $m, ?Venue $venue, string $source, ?int $distanceM): array
    {
        $status = strtolower((string) ($m->status ?? ''));
        $isCricket = strtolower((string) ($m->sport ?: 'cricket')) === 'cricket';
        $scoreText = $isCricket ? (string) ($m->score_text ?: '') : '';

        // Which side is batting: the latest over's `batting` tag, the rule the public feed
        // and the scorecard use. Without it the batting line ("25/0", 1.1 ov) landed on
        // the home side whoever was in, and the card disagreed with the scorecard.
        $battingTeam = 1;
        if ($isCricket) {
            $overSummary = is_array($m->over_summary) ? $m->over_summary : [];
            for ($i = count($overSummary) - 1; $i >= 0; $i--) {
                $tag = $overSummary[$i]['batting'] ?? null;
                if ($tag !== null && $tag !== '') {
                    $battingTeam = ($tag === $m->away || $tag === 'away') ? 2 : 1;
                    break;
                }
            }
        }

        // A set sport's scoreline counts SETS, so a live volleyball game in its
        // first set reads "0 - 0" and the card looks idle while a rally is being
        // played. The points inside the current set go in the small slot cricket
        // uses for overs — same rule the public match feed applies.
        $rally = ['', ''];
        if (! $isCricket) {
            $state = is_array($m->sport_state) ? $m->sport_state : [];
            $points = $state['points'] ?? null;    // tennis: the 15/30/40 ladder
            $current = $state['current'] ?? null;  // everything else: raw points
            if (is_array($points) && count($points) >= 2) {
                $rally = [(string) $points[0], (string) $points[1]];
            } elseif (is_array($current) && count($current) >= 2
                && ((int) $current[0] > 0 || (int) $current[1] > 0)) {
                $rally = [(string) $current[0], (string) $current[1]];
            }
        }

        return [
            'id'         => (string) $m->id,
            'sport'      => strtolower((string) ($m->sport ?: 'cricket')),
            'title'      => (string) ($m->title ?? ''),
            'home'       => (string) $m->home,
            'away'       => (string) $m->away,
            'score1'     => ($battingTeam === 1 && $scoreText !== '') ? $scoreText : (string) ($m->home_score ?? 0),
            'score2'     => ($battingTeam === 2 && $scoreText !== '') ? $scoreText : (string) ($m->away_score ?? 0),
            'overs'      => $isCricket ? (string) ($m->overs ?? '') : '',
            // 1 = home, 2 = away. The overs belong to this side.
            'battingTeam' => $battingTeam,
            'rally1'     => $rally[0],
            'rally2'     => $rally[1],
            'status'     => (string) ($m->status ?? ''),
            'isLive'     => $status === 'live',
            'isFinished' => in_array($status, ['completed', 'finished', 'ended'], true),
            'startsAt'   => optional($m->scheduled_at)->toIso8601String(),
            'time'       => in_array(strtolower(trim((string) ($m->time ?? ''))),
                ['', 'scheduled', 'live', 'completed', 'finished', 'upcoming'], true)
                ? '' : (string) $m->time,
            'typedVenue' => (string) ($m->venue ?? ''),
            'venueId'    => $venue !== null ? (int) $venue->id : null,
            'venueName'  => (string) ($venue->name ?? ''),
            'branch'     => $venue !== null ? $venue->branchName() : '',
            'source'     => $source,
            'distanceM'  => $distanceM,
            // Sort key, kept out of the client's way: scheduled time when there is
            // one, otherwise when the scorer last touched it.
            'sortAt'     => (string) (optional($m->scheduled_at)->toIso8601String()
                ?: optional($m->updated_at)->toIso8601String()),
        ];
    }

    /**
     * POST /api/partner/check-in — resolve a scanned ticket code and mark it
     * arrived, in one call. Only succeeds if the ticket belongs to one of this
     * partner's own events or venues. Idempotent: re-scanning reports "already".
     */
    public function checkInByCode(Request $request): JsonResponse
    {
        $partnerId = $request->user()->effectivePartnerId();
        // A scanner hands over the whole QR payload, `haraan:ticket:<code>`, while
        // a person typing hands over the bare code. The lookup below matches
        // `ticket_code` exactly, so until this extraction existed every genuine
        // scan came back "Ticket not found" — the web check-in page has always
        // applied this rule; the API had not.
        $code = self::ticketCodeOf((string) $request->input('code'));

        if ($code === '') {
            return response()->json(['error' => 'Missing ticket code'], 422);
        }

        $booking = Booking::query()->where('ticket_code', $code)->first();
        if ($booking === null) {
            return response()->json(['error' => 'Ticket not found'], 404);
        }

        $ownsEvent = $booking->event_id !== null
            && Event::query()->where('id', $booking->event_id)->where('partner_id', $partnerId)->exists();
        $ownsVenue = $booking->venue_id !== null
            && Venue::query()->where('id', $booking->venue_id)->where('partner_id', $partnerId)->exists();

        if (! $ownsEvent && ! $ownsVenue) {
            return response()->json(['error' => 'This ticket is not for your event'], 403);
        }

        // Per-staff assignment scoping (Phase 3): a desk person limited to specific
        // events/venues may only check in those; null means all of the owner's.
        $actor = $request->user();
        if ($booking->event_id !== null
            && ($allowedEvents = $actor->scopedEventIds()) !== null
            && ! in_array((int) $booking->event_id, $allowedEvents, true)) {
            return response()->json(['error' => 'This event is not assigned to you'], 403);
        }
        if ($booking->venue_id !== null
            && ($allowedVenues = $actor->scopedVenueIds()) !== null
            && ! in_array((int) $booking->venue_id, $allowedVenues, true)) {
            return response()->json(['error' => 'This venue is not assigned to you'], 403);
        }

        if (in_array(strtolower((string) $booking->status), self::DEAD_STATUSES, true)) {
            return response()->json(['status' => 'invalid', 'booking' => $this->bookingSummary($booking)], 409);
        }

        if ((int) $booking->checked_in_count >= (int) $booking->quantity) {
            return response()->json(['status' => 'already', 'booking' => $this->bookingSummary($booking)]);
        }

        $booking->checked_in_count = (int) $booking->quantity;
        $booking->checked_in_at = now();
        $booking->save();

        return response()->json(['status' => 'ok', 'booking' => $this->bookingSummary($booking)]);
    }

    /**
     * GET /api/partner/venues/{id}/day?date=YYYY-MM-DD — the day-grid: every slot
     * with its booked/capacity for that date, plus the bookings in each slot.
     */
    public function venueDay(Request $request, string $id): JsonResponse
    {
        $venue = $this->branch($request, $id);

        $date = $request->query('date');
        $date = is_string($date) && strtotime($date) ? date('Y-m-d', strtotime($date)) : BusinessClock::today();

        // Shared with the web "Day bookings" page so the two grids can't drift.
        return response()->json(VenueDayGrid::build($venue, $date));
    }

    /** POST /api/partner/venues/{id}/bookings — create a walk-in (offline) booking. */
    public function storeOfflineBooking(Request $request, string $id): JsonResponse
    {
        $data = $request->validate([
            'slotId'     => ['nullable', 'integer'],
            'courtId'    => ['nullable', 'integer'],
            'date'       => ['required', 'date'],
            'duration'   => ['nullable', 'integer', 'min:1', 'max:12'],
            'guestName'  => ['nullable', 'string', 'max:120'],
            'guestPhone' => ['nullable', 'string', 'max:30'],
            // How the customer pays — and there are only two ways. OFFLINE: the money is
            // in hand at the counter (cash, the venue's own UPI, card) or a pass is used,
            // so the booking is confirmed and paid at once. ONLINE: a Razorpay UPI QR or
            // link, so the booking is a HOLD until Razorpay reports the payment and lapses
            // on its own if it never comes. There is no "pay later": an unpaid walk-in
            // held a court it never paid for.
            'paymentMethod' => ['required', 'string', 'in:cash,upi,upi_qr,card,link,package'],
            // Which of the customer's passes to spend a session from.
            'customerPackageId' => ['nullable', 'integer'],
            // The app can open Razorpay's own checkout (prefilled with the customer's
            // number). Older builds can't, and still get the hosted payment page.
            'nativeCheckout' => ['nullable', 'boolean'],
        ]);

        // Resolve the branch before booking — a caller must not be able to create a
        // booking on another tenant's venue, or on a branch of their own business
        // they were never assigned to, by passing its id.
        $partnerId = $request->user()->effectivePartnerId();
        $venue = $this->branch($request, $id);
        $method = (string) $data['paymentMethod'];
        $online = in_array($method, ['link', 'upi_qr'], true);

        $booking = $this->bookings->createOfflineVenueBooking(
            $request->user(),
            (int) $venue->id,
            isset($data['slotId']) ? (int) $data['slotId'] : null,
            (string) $data['date'],
            $data['guestName'] ?? null,
            $data['guestPhone'] ?? null,
            isset($data['courtId']) ? (int) $data['courtId'] : null,
            isset($data['duration']) ? (int) $data['duration'] : 1,
            // The hold outlives the desk's payment timer by a little, for its last check.
            $online ? \App\Support\PlatformRules::int('bookings.desk_qr_minutes') + 2 : null,
        );

        $amount = (float) $booking->total_amount;
        if ($online && $amount <= 0) {
            // Nothing to pay online: it's simply booked.
            $booking = $this->bookings->confirmDeskHold($booking);
        }
        $payLink = null;
        $payLinkId = null;
        $payment = null;

        // Money that physically changed hands at the desk is recorded straight away;
        // the ledger recomputes amount_paid/payment_status in the same transaction.
        if ($method === 'package') {
            // Spend a session instead of taking money. The pass was already paid
            // for when it was sold, so the booking is settled without a payment.
            // A pass locked to another branch is not spendable here, however many
            // sessions are left on it — so the branch filter is part of finding the
            // pass, not a check applied to the one we happened to pick first.
            $pkg = CustomerPackage::query()
                ->where('partner_id', $partnerId)
                ->usableAtVenue((int) $venue->id)
                ->when(! empty($data['customerPackageId']), fn ($q) => $q->where('id', $data['customerPackageId']))
                ->when(empty($data['customerPackageId']), fn ($q) => $q->where('customer_phone', (string) $this->digits($data['guestPhone'] ?? '')))
                ->with('package')->withCount('redemptions')
                ->orderBy('expires_at')
                ->get()
                ->first(fn (CustomerPackage $c): bool => $c->isUsableAt((int) $venue->id));

            if ($pkg === null) {
                // Refuse rather than silently charge: the desk chose "use a pass",
                // and quietly making it payable would be a different transaction.
                $booking->delete();

                return response()->json([
                    'error' => 'No usable package for that customer at '.$venue->branchName().'.',
                ], 422);
            }

            PackageRedemption::query()->create([
                'customer_package_id'  => $pkg->id,
                'booking_id'           => $booking->id,
                // Which branch gave the session away — unrecoverable afterwards.
                'redeemed_at_venue_id' => $venue->id,
            ]);

            // Zero-rate the booking so it can't also appear as money owed.
            $booking->total_amount = 0;
            $booking->amount_paid = 0;
            $booking->payment_status = 'paid';
            $booking->save();
        } elseif (in_array($method, ['cash', 'upi', 'card'], true) && $amount > 0) {
            $this->ledger->collect($booking, $amount, $method, $request->user());
            $booking->refresh();
        } elseif (in_array($method, ['link', 'upi_qr'], true) && $amount > 0) {
            // Best-effort: a QR or link that can't be minted must not lose the booking
            // the partner just took — the desk sheet says so and offers cash or cancel.
            $payment = $this->mintDeskPayment($booking, $venue, $method, (bool) ($data['nativeCheckout'] ?? false));
            if ($payment['kind'] === 'link') {
                $payLink = $payment['url'];
                $payLinkId = $payment['id'];
            }
        }

        // Confirmation to the CUSTOMER (WhatsApp, with the booking code + QR link).
        //
        // ONLY once the money is actually in. The ticket carries a QR that gets someone
        // through the gate, so sending it against an unpaid "pay by link" booking hands
        // out free entry — the customer holds a valid ticket whether or not they ever pay.
        // For the link path the confirmation is sent by the payment webhook instead, when
        // Razorpay reports the capture ({@see RazorpayBilling::applyPaidPaymentLink()}).
        //
        // BookingNotifier is guest-only for walk-ins, so this can never fire the
        // customer's ticket at the venue's own phone.
        $notified = false;
        $isPaid = strtolower((string) $booking->payment_status) === 'paid' || $amount <= 0;
        if ($isPaid && trim((string) ($data['guestPhone'] ?? '')) !== '') {
            BookingNotifier::dispatch($booking);
            $notified = true;
        }

        return response()->json([
            'status'         => 'ok',
            'booking'        => $this->slotBooking($booking),
            'payment_method' => $method,
            'payment_link'   => $payLink,
            'payment_link_id' => $payLinkId,
            // What the desk shows while it waits: a UPI QR or a link, with its timer.
            'payment'        => $payment,
            'notified'       => $notified,
        ], 201);
    }

    /**
     * Mint what the customer pays the booking's balance with: a Razorpay UPI QR, or a
     * payment link.
     *
     * When Razorpay won't make a UPI QR (the QR product isn't enabled on the account),
     * the desk gets a link with `present: page`: the app opens Razorpay's own payment
     * page right there on the desk phone for the customer to pay on. It is never drawn
     * as a QR — a URL QR is a web page UPI apps refuse as "external".
     *
     * `present` tells the app how to show it: `qr` (draw the UPI QR), `page` (open the
     * payment page in the app), `share` (a link the desk chose to send).
     *
     * @return array{kind: string, present: string, id: string|null, qr: string|null, url: string|null, image_url: string|null, amount: float, expires_in: int, error: string|null}
     */
    private function mintDeskPayment(Booking $booking, Venue $venue, string $want, bool $native = false): array
    {
        // What is still owed against what the customer was CHARGED: an online booking's
        // tax sits outside total_amount, so total − paid asked an advance booker for less
        // than the balance and left it 'partial' after they paid it.
        $amount = $booking->balanceDue();
        $minutes = \App\Support\PlatformRules::int('bookings.desk_qr_minutes');
        $paise = (int) round($amount * 100);
        $notes = ['booking_id' => (string) $booking->id];
        $result = [
            'kind' => $want, 'present' => $want === 'upi_qr' ? 'qr' : 'share',
            'id' => null, 'qr' => null, 'url' => null, 'image_url' => null,
            'amount' => $amount, 'expires_in' => $minutes * 60, 'error' => null,
        ];

        if ($want === 'upi_qr') {
            try {
                $qr = $this->razorpay->createUpiQr($paise, $venue->name, 'Booking #'.$booking->id.' at '.$venue->name, $minutes, $notes);
                if ($qr['id'] !== '' && ($qr['upi'] !== null || $qr['image_url'] !== null)) {
                    return array_merge($result, ['id' => $qr['id'], 'qr' => $qr['upi'], 'image_url' => $qr['upi'] === null ? $qr['image_url'] : null]);
                }
            } catch (\Throwable $e) {
                Log::warning("Booking {$booking->id}: UPI QR unavailable, opening the payment page instead: ".$e->getMessage());
            }
        }

        // The customer pays on the desk phone. A build that has Razorpay's own checkout
        // gets an ORDER: the checkout opens natively with the customer's number already
        // in, where Razorpay's hosted link page hides the number it was given and asks
        // for it again.
        if ($want === 'upi_qr' && $native) {
            try {
                $order = $this->razorpay->createOrder($paise, 'desk-'.$booking->id.'-'.time(), 'INR', $notes);
                $orderId = (string) ($order['id'] ?? '');
                if ($orderId !== '') {
                    // On the hold too, so the lapsed-hold sweep asks Razorpay before it
                    // writes the booking off, and the order webhook can confirm it.
                    $booking->forceFill(['razorpay_order_id' => $orderId])->save();

                    return array_merge($result, [
                        'kind' => 'order', 'present' => 'checkout', 'id' => $orderId,
                        'checkout' => [
                            'key'         => $this->razorpay->publicKey(),
                            'order_id'    => $orderId,
                            'name'        => $venue->name,
                            'description' => 'Booking #'.$booking->id,
                            'contact'     => $this->checkoutPhone($booking->guest_phone),
                            'customer'    => $booking->guest_name ?: null,
                        ],
                    ]);
                }
            } catch (\Throwable $e) {
                Log::warning("Booking {$booking->id}: desk checkout order failed, opening the payment page instead: ".$e->getMessage());
            }
        }

        // The page the customer pays on at the desk needs no SMS; a link the desk chose
        // to send does.
        $onPage = $want === 'upi_qr';

        try {
            $link = $this->razorpay->createPaymentLink(
                $paise,
                'Booking at '.$venue->name,
                $booking->guest_name ?: null,
                $this->checkoutPhone($booking->guest_phone),
                $notes,
                notifySms: ! $onPage,
            );

            return array_merge($result, [
                'kind' => 'link', 'present' => $onPage ? 'page' : 'share',
                'id' => $link['id'] ?: null, 'url' => $link['short_url'],
            ]);
        } catch (\Throwable $e) {
            Log::warning("Booking {$booking->id}: payment link failed: ".$e->getMessage());

            return array_merge($result, [
                'error' => $e->getCode() === 422
                    ? 'Online payment needs at least ₹1. Take cash for this one.'
                    : 'Could not start an online payment right now. Take cash or try again.',
            ]);
        }
    }

    /**
     * The customer's number the way Razorpay takes it: +91 and ten digits. The desk
     * types it with spaces ("97013 77681").
     */
    private function checkoutPhone(?string $phone): ?string
    {
        $digits = preg_replace('/\D+/', '', (string) $phone) ?? '';
        if (strlen($digits) === 12 && str_starts_with($digits, '91')) {
            $digits = substr($digits, 2);
        }
        if (strlen($digits) === 11 && str_starts_with($digits, '0')) {
            $digits = substr($digits, 1);
        }

        return strlen($digits) === 10 ? '+91'.$digits : ($digits !== '' ? '+'.$digits : null);
    }

    /** A booking on a branch this caller may act on, or 404. */
    private function deskBooking(Request $request, string $id): Booking
    {
        return Booking::query()
            ->where('id', $id)
            ->whereIn('venue_id', $request->user()->branches()->select('id'))
            ->firstOrFail();
    }

    /**
     * Ask Razorpay whether a desk QR or link has been paid, and settle it the first
     * time it has. Refuses a QR/link minted for a different booking — otherwise one
     * paid QR could settle every booking its id was replayed against.
     *
     * @return array{paid: bool, status: string}
     */
    private function settleDeskPayment(Booking $booking, string $kind, string $gatewayId): array
    {
        $state = match ($kind) {
            'upi_qr' => $this->razorpay->upiQrStatus($gatewayId),
            'order'  => $this->razorpay->orderStatus($gatewayId),
            default  => $this->razorpay->paymentLinkStatus($gatewayId),
        };

        // Every desk QR/link is minted with its booking id in the notes, so a missing
        // or different one is never ours to settle.
        if ($state['booking_id'] !== (string) $booking->id) {
            abort(422, 'That payment belongs to a different booking.');
        }

        if (! $state['paid']) {
            return ['paid' => false, 'status' => $state['status']];
        }

        $paymentId = $state['payment_id'];

        // An online walk-in is a hold: confirming it also books the money (idempotent on
        // the payment id). One paid after its hold lapsed is reclaimed if the court is
        // still free, and refunded automatically if someone else has it.
        if (in_array(strtoupper((string) $booking->status), ['PENDING', 'EXPIRED'], true)) {
            try {
                $this->bookings->confirmReservation([(int) $booking->id], $paymentId);
            } catch (\Symfony\Component\HttpKernel\Exception\ConflictHttpException $e) {
                return ['paid' => false, 'status' => 'refunded', 'error' => $e->getMessage()];
            }
            $booking->refresh();
            BookingNotifier::dispatch($booking);

            return ['paid' => true, 'status' => 'paid'];
        }

        $already = $paymentId !== null && BookingPayment::query()
            ->where('booking_id', $booking->id)->where('reference', $paymentId)->exists();

        if (! $already) {
            $amount = $state['amount_paid'] > 0 ? $state['amount_paid'] : $booking->balanceDue();
            $this->ledger->collect($booking, $amount, 'online', null, $paymentId, match ($kind) {
                'upi_qr' => 'Razorpay UPI QR',
                'order'  => 'Razorpay checkout',
                default  => 'Razorpay payment link',
            });
            $booking->refresh();
            // The money is real now, so the ticket may go out.
            BookingNotifier::dispatch($booking);
        }

        return ['paid' => true, 'status' => 'paid'];
    }

    /** Stop a desk QR or link taking money (replaced, abandoned, or paid another way). */
    private function closeDeskPayment(string $kind, string $gatewayId): void
    {
        // An order can't be closed. Its checkout only lives on the desk's screen, and a
        // payment that lands late is still settled (or refunded) by its order id.
        match ($kind) {
            'upi_qr' => $this->razorpay->closeUpiQr($gatewayId),
            'order'  => null,
            default  => $this->razorpay->cancelPaymentLink($gatewayId),
        };
    }

    /**
     * POST /api/partner/bookings/{id}/payment-request { kind, replaceKind?, replaceId? }
     * — a fresh UPI QR or link for the balance, after the last one's timer ran out. The
     * old one is closed first, so the customer can't pay both.
     */
    public function paymentRequest(Request $request, string $id): JsonResponse
    {
        $data = $request->validate([
            'kind'        => ['required', 'string', 'in:upi_qr,link'],
            'replaceKind' => ['nullable', 'string', 'in:upi_qr,link,order'],
            'replaceId'   => ['nullable', 'string', 'max:64'],
            'nativeCheckout' => ['nullable', 'boolean'],
        ]);

        $booking = $this->deskBooking($request, $id);

        if (! empty($data['replaceId'])) {
            $oldKind = $data['replaceKind'] ?? $data['kind'];
            $this->closeDeskPayment($oldKind, $data['replaceId']);
            // The old one may have been paid just before it closed.
            try {
                if ($this->settleDeskPayment($booking, $oldKind, $data['replaceId'])['paid']) {
                    return response()->json(['paid' => true, 'booking' => $this->slotBooking($booking->refresh()), 'payment' => null]);
                }
            } catch (\Symfony\Component\HttpKernel\Exception\HttpException $e) {
                throw $e;
            } catch (\Throwable) {
                // Unknown — carry on; a later capture still settles by its own id.
            }
        }

        $booking->refresh();
        if (strtoupper((string) $booking->status) === 'CANCELLED') {
            return response()->json(['error' => 'This booking was cancelled.'], 422);
        }
        if (strtolower((string) $booking->payment_status) === 'paid') {
            return response()->json(['paid' => true, 'booking' => $this->slotBooking($booking), 'payment' => null]);
        }

        $venue = Venue::query()->findOrFail($booking->venue_id);

        return response()->json([
            'paid'    => false,
            'booking' => $this->slotBooking($booking),
            'payment' => $this->mintDeskPayment($booking, $venue, $data['kind'], (bool) ($data['nativeCheckout'] ?? false)),
        ]);
    }

    /**
     * POST /api/partner/bookings/{id}/collect { method, closeKind?, closeId? } — the
     * customer paid the balance at the desk after all (cash, their own UPI, card).
     *
     * Closes the open QR/link first and checks it once more: if the customer paid it
     * in the meantime, that settles the booking and nothing is recorded twice.
     */
    public function collectAtDesk(Request $request, string $id): JsonResponse
    {
        $data = $request->validate([
            'method'    => ['required', 'string', 'in:cash,upi,card'],
            'closeKind' => ['nullable', 'string', 'in:upi_qr,link,order'],
            'closeId'   => ['nullable', 'string', 'max:64'],
        ]);

        $booking = $this->deskBooking($request, $id);

        if (! empty($data['closeId'])) {
            $kind = $data['closeKind'] ?? 'upi_qr';
            $this->closeDeskPayment($kind, $data['closeId']);
            try {
                if ($this->settleDeskPayment($booking, $kind, $data['closeId'])['paid']) {
                    return response()->json(['paid' => true, 'via' => 'online', 'booking' => $this->slotBooking($booking->refresh())]);
                }
            } catch (\Symfony\Component\HttpKernel\Exception\HttpException $e) {
                throw $e;
            } catch (\Throwable) {
                // Razorpay unreachable: the QR is closed (or closes itself), so taking
                // cash now cannot be doubled by a later scan of it.
            }
        }

        $booking->refresh();
        if (strtoupper((string) $booking->status) === 'CANCELLED') {
            return response()->json(['error' => 'This booking was cancelled.'], 422);
        }
        // The customer may already have paid online with the confirm lost (UPI app switch):
        // settle that first, so the desk only takes what's really still owed.
        $booking = $this->bookings->settleCapturedOrderBeforeDesk($booking);

        // An online walk-in is still a hold. Confirm it BEFORE taking the cash: if the hold
        // lapsed and the court was sold, this refuses and no money has changed hands.
        if (in_array(strtoupper((string) $booking->status), ['PENDING', 'EXPIRED'], true)) {
            $booking = $this->bookings->confirmDeskHold($booking);
        }

        // Never paid online: Haraan's online fee and tax were never charged, so the desk
        // takes the slot price only.
        $booking->dropUnchargedOnlineCharges();

        // The balance against what was charged (tax included), so an advance booking's
        // balance taken in cash actually settles it.
        $due = $booking->balanceDue();
        if ($due > 0) {
            $this->ledger->collect($booking, $due, $data['method'], $request->user());
            $booking->refresh();
            if (trim((string) $booking->guest_phone) !== '') {
                BookingNotifier::dispatch($booking);
            }
        }

        return response()->json(['paid' => true, 'via' => $data['method'], 'booking' => $this->slotBooking($booking)]);
    }

    /**
     * POST /api/partner/bookings/{id}/payment-status { linkId } — has this walk-in's
     * payment link been paid yet?
     *
     * Asks Razorpay directly rather than waiting on a webhook, so the desk can watch the
     * payment land while the customer is still at the counter — and so a venue whose
     * webhook was never configured still gets paid bookings settled.
     *
     * Settles exactly once: the payment id is the ledger row's reference, so polling this
     * every few seconds (or racing the webhook) cannot collect the same money twice.
     */
    public function paymentStatus(Request $request, string $id): JsonResponse
    {
        $data = $request->validate([
            // A payment link (older builds send only this), or a desk UPI QR.
            'linkId'  => ['required_without_all:qrId,orderId', 'nullable', 'string', 'max:64'],
            'qrId'    => ['required_without_all:linkId,orderId', 'nullable', 'string', 'max:64'],
            // Razorpay's own checkout, opened on the desk phone.
            'orderId' => ['required_without_all:linkId,qrId', 'nullable', 'string', 'max:64'],
            // The desk's timer ran out: stop the QR/link taking money, then check once
            // more so a payment that landed in the last second still counts.
            'close'  => ['nullable', 'boolean'],
        ]);

        // Scope to the branches this caller may act on: a booking id alone must not
        // expose another tenant's — or another branch's — payment state.
        $booking = $this->deskBooking($request, $id);
        $kind = ! empty($data['qrId']) ? 'upi_qr' : (! empty($data['orderId']) ? 'order' : 'link');
        $gatewayId = (string) ($data['qrId'] ?? $data['orderId'] ?? $data['linkId']);

        if (! empty($data['close'])) {
            $this->closeDeskPayment($kind, $gatewayId);
        }

        if (strtolower((string) $booking->payment_status) === 'paid') {
            return response()->json(['paid' => true, 'status' => 'paid', 'booking' => $this->slotBooking($booking)]);
        }

        try {
            $state = $this->settleDeskPayment($booking, $kind, $gatewayId);
        } catch (\Symfony\Component\HttpKernel\Exception\HttpException $e) {
            throw $e;
        } catch (\Throwable $e) {
            // "Don't know yet" — never report unpaid on an unreachable gateway.
            return response()->json(['paid' => false, 'status' => 'unknown', 'error' => 'Could not reach Razorpay'], 200);
        }

        return response()->json([
            'paid'    => $state['paid'],
            'status'  => $state['status'],
            'booking' => $this->slotBooking($booking->refresh()),
        ]);
    }

    /** PATCH /api/partner/bookings/{id}/cancel — cancel a booking on my event/venue. */
    public function cancelBooking(Request $request, string $id): JsonResponse
    {
        $booking = $this->bookings->cancelAsPartner($request->user(), $id);

        return response()->json(['status' => 'cancelled', 'booking' => $this->slotBooking($booking)]);
    }

    /** POST /api/partner/venues/{id}/block — close a date (maintenance/holiday). */
    public function blockDate(Request $request, string $id): JsonResponse
    {
        $venue = $this->branch($request, $id);
        $data = $request->validate(['date' => ['required', 'date']]);

        VenueBlockedDate::query()->firstOrCreate([
            'venue_id' => $venue->id,
            'date'     => date('Y-m-d', strtotime((string) $data['date'])),
        ]);

        return response()->json(['status' => 'blocked', 'date' => $data['date']]);
    }

    /** DELETE /api/partner/venues/{id}/block — reopen a previously closed date. */
    public function unblockDate(Request $request, string $id): JsonResponse
    {
        $venue = $this->branch($request, $id);
        $data = $request->validate(['date' => ['required', 'date']]);

        VenueBlockedDate::query()->where('venue_id', $venue->id)
            ->whereDate('date', date('Y-m-d', strtotime((string) $data['date'])))->delete();

        return response()->json(['status' => 'unblocked', 'date' => $data['date']]);
    }

    /**
     * POST /api/partner/venues/{id}/court-blocks — take one court off sale for a window
     * today or later (maintenance, private hire, coaching…) without a booking or payment.
     *
     * Checked against the same grid the desk is looking at: any booked, held or already
     * blocked court-hour inside the window refuses the whole block, so the desk can never
     * block over a customer. Blocks are visible and editable by admins in /control
     * (Venue blocks), with `created_by` saying which partner login made it.
     */
    public function blockCourt(Request $request, string $id): JsonResponse
    {
        $venue = $this->branch($request, $id);
        $data = $request->validate([
            'court_id' => ['required', 'integer'],
            'date'     => ['required', 'date_format:Y-m-d'],
            'start'    => ['required', 'date_format:H:i'],
            'end'      => ['required', 'string', 'regex:/^([01]\d|2[0-4]):[0-5]\d$/'],
            'kind'     => ['required', 'string', 'in:'.implode(',', array_keys(VenueBlock::KINDS))],
            'note'     => ['nullable', 'string', 'max:80'],
        ]);

        $court = VenueCourt::query()->where('venue_id', $venue->id)->findOrFail($data['court_id']);
        $from = BookingService::timeToMinutes($data['start']);
        $to = in_array($data['end'], ['00:00', '24:00'], true) ? 24 * 60 : BookingService::timeToMinutes($data['end']);

        if ($from === null || $to === null || $to <= $from) {
            return response()->json(['message' => 'The block has to end after it starts.'], 422);
        }
        if ($data['date'] < BusinessClock::today()) {
            return response()->json(['message' => 'That day has already gone.'], 422);
        }

        $grid = VenueDayGrid::build($venue, $data['date']);
        if (! empty($grid['is_blocked'])) {
            return response()->json(['message' => 'The venue is closed that day.'], 409);
        }

        $len = $venue->slotLength();
        $covered = 0;
        foreach ($grid['slots'] as $slot) {
            $s = BookingService::timeToMinutes($slot['time'] ?? null);
            if ($s === null || $s >= $to || $s + $len <= $from) {
                continue;
            }
            foreach ($slot['courts'] as $cell) {
                if ((int) $cell['court_id'] !== (int) $court->id) {
                    continue;
                }
                $at = date('g:i A', mktime(intdiv($s, 60), $s % 60));
                if ($cell['is_booked'] || $cell['is_held']) {
                    return response()->json(['message' => "{$court->name} is booked at {$at}. Cancel or move that booking first."], 409);
                }
                if ($cell['block'] !== null) {
                    return response()->json(['message' => "{$court->name} is already blocked at {$at}."], 409);
                }
                $covered++;
            }
        }
        if ($covered === 0) {
            return response()->json(['message' => "{$court->name} has no slots in that window."], 422);
        }

        $block = VenueBlock::query()->create([
            'venue_id'       => $venue->id,
            'venue_court_id' => $court->id,
            'kind'           => $data['kind'],
            'title'          => trim((string) ($data['note'] ?? '')) ?: null,
            'starts_on'      => $data['date'],
            'ends_on'        => $data['date'],
            'weekday'        => null,
            'start_time'     => sprintf('%02d:%02d', intdiv($from, 60), $from % 60),
            'end_time'       => sprintf('%02d:%02d', intdiv($to, 60), $to % 60),
            'created_by'     => $request->user()->id,
        ]);

        return response()->json(['data' => VenueDayGrid::block($block)], 201);
    }

    /**
     * DELETE /api/partner/venues/{id}/court-blocks/{blockId} — reopen a court. Only the
     * one-off, single-court blocks the desk can make; recurring or whole-venue blocks
     * stay with whoever set them up in /control.
     */
    public function unblockCourt(Request $request, string $id, string $blockId): JsonResponse
    {
        $venue = $this->branch($request, $id);
        $block = VenueBlock::query()->where('venue_id', $venue->id)->findOrFail($blockId);

        if (! VenueDayGrid::block($block)['removable']) {
            return response()->json(['message' => 'This block was set up by Haraan. Ask us to change it.'], 403);
        }

        $block->delete();

        return response()->json(['status' => 'unblocked', 'id' => (int) $blockId]);
    }

    /**
     * GET /api/partner/staff — the owner's desk team, with what each person did
     * today, plus everything the add/edit sheet needs (role presets, the places a
     * person can be assigned to). Owner-only.
     */
    public function staff(Request $request): JsonResponse
    {
        $ownerId = $request->user()->effectivePartnerId();

        $people = User::query()->where('parent_partner_id', $ownerId)->currentTeam()
            ->with(['assignedVenues:id,name', 'assignedEvents:id,title'])
            ->orderBy('name')->get();

        $today = $this->staffTodayStats($people->pluck('id')->all());

        return response()->json([
            'data'        => $people->map(fn (User $u): array => $this->staffRow($u, $today))->values(),
            'permissions' => User::STAFF_PERMISSIONS,
            'presets'     => collect(User::STAFF_ROLE_PRESETS)
                ->map(fn (array $p, string $key): array => ['key' => $key, 'label' => $p['label'], 'permissions' => $p['permissions']])
                ->values(),
            'venues'      => Venue::query()->where('partner_id', $ownerId)->orderBy('name')->get(['id', 'name'])
                ->map(fn (Venue $v): array => ['id' => $v->id, 'name' => $v->name])->values(),
            'events'      => Event::query()->where('partner_id', $ownerId)
                ->orderByDesc('id')->limit(60)->get(['id', 'title'])
                ->map(fn (Event $e): array => ['id' => $e->id, 'name' => $e->title])->values(),
        ]);
    }

    /**
     * POST /api/partner/staff — add a desk person. Owner-only.
     *
     * With no password the person is emailed a link to set their own, so the
     * owner never has to say a password out loud across the counter.
     */
    public function createStaff(Request $request): JsonResponse
    {
        $ownerId = $request->user()->effectivePartnerId();

        $data = $request->validate([
            'name'          => ['required', 'string', 'max:120'],
            'email'         => ['required', 'email', 'max:190', 'unique:users,email'],
            'password'      => ['nullable', 'string', 'min:6'],
            'permissions'   => ['array'],
            'permissions.*' => ['string', 'in:'.implode(',', User::STAFF_PERMISSIONS)],
            'venue_ids'     => ['array'],
            'venue_ids.*'   => ['integer'],
            'event_ids'     => ['array'],
            'event_ids.*'   => ['integer'],
        ], [
            'email.unique' => 'That email already has a Haraan account. Use a different one for this desk login.',
        ]);

        $owner = User::query()->find($ownerId);
        $invite = empty($data['password']);

        $staff = User::query()->create([
            'name'              => $data['name'],
            'email'             => $data['email'],
            'password'          => Hash::make($invite ? Str::random(40) : $data['password']),
            'role'              => 'PARTNER',
            'status'            => 'ACTIVE',
            'partner_type'      => $owner?->partner_type,
            'parent_partner_id' => $ownerId,
            'staff_permissions' => $this->cleanPermissions($data['permissions'] ?? []),
        ]);

        $this->syncStaffPlaces($staff, $ownerId, $data);

        $invited = $invite && $this->sendStaffInvite($staff, $owner);

        return response()->json([
            'status'  => 'ok',
            'invited' => $invited,
            'staff'   => $this->staffRow($staff->load(['assignedVenues:id,name', 'assignedEvents:id,title']), []),
        ], 201);
    }

    /** POST /api/partner/staff/{id} — change a desk person's name, access or places. Owner-only. */
    public function updateStaff(Request $request, string $id): JsonResponse
    {
        $ownerId = $request->user()->effectivePartnerId();
        $staff = User::query()->where('parent_partner_id', $ownerId)->currentTeam()->findOrFail($id);

        $data = $request->validate([
            'name'          => ['sometimes', 'string', 'max:120'],
            'permissions'   => ['sometimes', 'array'],
            'permissions.*' => ['string', 'in:'.implode(',', User::STAFF_PERMISSIONS)],
            'venue_ids'     => ['sometimes', 'array'],
            'venue_ids.*'   => ['integer'],
            'event_ids'     => ['sometimes', 'array'],
            'event_ids.*'   => ['integer'],
        ]);

        if (array_key_exists('name', $data)) {
            $staff->name = $data['name'];
        }
        if (array_key_exists('permissions', $data)) {
            $staff->staff_permissions = $this->cleanPermissions($data['permissions']);
        }
        $staff->save();
        $this->syncStaffPlaces($staff, $ownerId, $data);

        return response()->json([
            'status' => 'ok',
            'staff'  => $this->staffRow($staff->load(['assignedVenues:id,name', 'assignedEvents:id,title']), $this->staffTodayStats([$staff->id])),
        ]);
    }

    /**
     * POST /api/partner/staff/{id}/suspend {suspended: bool} — pause or restore a
     * desk person. Pausing also signs them out of every device at once; a pause
     * that left the phone logged in would not be a pause.
     */
    public function suspendStaff(Request $request, string $id): JsonResponse
    {
        $ownerId = $request->user()->effectivePartnerId();
        $staff = User::query()->where('parent_partner_id', $ownerId)->currentTeam()->findOrFail($id);
        $suspend = $request->boolean('suspended', true);

        $staff->status = $suspend ? 'SUSPENDED' : 'ACTIVE';
        $staff->save();
        if ($suspend) {
            JwtService::revokeAllFor($staff);
        }

        return response()->json([
            'status' => 'ok',
            'staff'  => $this->staffRow($staff->load(['assignedVenues:id,name', 'assignedEvents:id,title']), $this->staffTodayStats([$staff->id])),
        ]);
    }

    /** POST /api/partner/staff/{id}/invite — email the set-your-password link again. Owner-only. */
    public function inviteStaff(Request $request, string $id): JsonResponse
    {
        $ownerId = $request->user()->effectivePartnerId();
        $staff = User::query()->where('parent_partner_id', $ownerId)->currentTeam()->findOrFail($id);

        if (! $this->sendStaffInvite($staff, User::query()->find($ownerId))) {
            return response()->json(['error' => 'The invite email could not be sent. Try again in a minute.'], 502);
        }

        return response()->json(['status' => 'sent', 'email' => $staff->email]);
    }

    /** DELETE /api/partner/staff/{id} — remove a desk person. Owner-only. */
    public function deleteStaff(Request $request, string $id): JsonResponse
    {
        $ownerId = $request->user()->effectivePartnerId();
        $staff = User::query()->where('parent_partner_id', $ownerId)->currentTeam()->where('id', $id)->first();

        // Closed, not deleted: a delete took their shift and cash-drawer history with it.
        $staff?->removeFromTeam();

        return response()->json(['status' => 'deleted']);
    }

    /** @param array<int, string> $perms @return array<int, string> */
    private function cleanPermissions(array $perms): array
    {
        return array_values(array_intersect($perms, User::STAFF_PERMISSIONS));
    }

    /**
     * Assign the person to places — only ever ones the owner owns, so a crafted
     * id can't hand a desk person someone else's venue. Empty = everywhere.
     *
     * @param array<string, mixed> $data
     */
    private function syncStaffPlaces(User $staff, int $ownerId, array $data): void
    {
        if (array_key_exists('venue_ids', $data)) {
            $ids = Venue::query()->where('partner_id', $ownerId)->whereIn('id', $data['venue_ids'])->pluck('id')->all();
            $staff->assignedVenues()->sync($ids);
        }
        if (array_key_exists('event_ids', $data)) {
            $ids = Event::query()->where('partner_id', $ownerId)->whereIn('id', $data['event_ids'])->pluck('id')->all();
            $staff->assignedEvents()->sync($ids);
        }
    }

    private function sendStaffInvite(User $staff, ?User $owner): bool
    {
        try {
            return PartnerStaffResource::sendInvite($staff, $owner?->name);
        } catch (\Throwable $e) {
            Log::warning('Staff invite failed', ['staff' => $staff->id, 'error' => $e->getMessage()]);

            return false;
        }
    }

    /**
     * What each person did at the desk today: money they physically took (net of
     * refunds they gave) and the shift they have open right now, if any.
     *
     * @param array<int, int> $ids
     * @return array<int, array{collected: float, payments: int, shift: ?array}>
     */
    private function staffTodayStats(array $ids): array
    {
        if ($ids === []) {
            return [];
        }

        [$from, $to] = BusinessClock::dayBoundsUtc();
        $out = [];

        BookingPayment::query()
            ->whereIn('collected_by', $ids)
            ->whereBetween('collected_at', [$from, $to])
            ->selectRaw('collected_by, SUM(amount) as total, SUM(CASE WHEN amount > 0 THEN 1 ELSE 0 END) as n')
            ->groupBy('collected_by')
            ->get()
            ->each(function ($row) use (&$out): void {
                $out[(int) $row->collected_by] = ['collected' => round((float) $row->total, 2), 'payments' => (int) $row->n, 'shift' => null];
            });

        // Package sales and academy fees are desk money too.
        $extra = function (string $who, $rows) use (&$out): void {
            foreach ($rows as $row) {
                $uid = (int) $row->{$who};
                $out[$uid] ??= ['collected' => 0.0, 'payments' => 0, 'shift' => null];
                $out[$uid]['collected'] = round($out[$uid]['collected'] + (float) $row->total, 2);
                $out[$uid]['payments'] += (int) $row->n;
            }
        };
        $extra('collected_by', CustomerPackage::query()
            ->whereIn('collected_by', $ids)->whereBetween('created_at', [$from, $to])
            ->selectRaw('collected_by, SUM(amount_paid) as total, COUNT(*) as n')->groupBy('collected_by')->get());
        $extra('collected_by', AcademyFeePayment::query()
            ->whereIn('collected_by', $ids)->whereIn('method', AcademyFeePayment::DESK_METHODS)
            ->whereBetween('collected_at', [$from, $to])
            ->selectRaw('collected_by, SUM(amount) as total, COUNT(*) as n')->groupBy('collected_by')->get());

        ShiftSession::query()
            ->whereIn('user_id', $ids)
            ->whereNull('closed_at')
            ->with('venue:id,name')
            ->orderByDesc('opened_at')
            ->get()
            ->each(function (ShiftSession $s) use (&$out): void {
                $uid = (int) $s->user_id;
                $out[$uid] ??= ['collected' => 0.0, 'payments' => 0, 'shift' => null];
                $out[$uid]['shift'] ??= [
                    'venue'     => $s->venue?->name,
                    'opened_at' => $s->opened_at ? Carbon::parse($s->opened_at)->toIso8601String() : null,
                ];
            });

        return $out;
    }

    /**
     * @param array<int, array{collected: float, payments: int, shift: ?array}> $today
     * @return array<string, mixed>
     */
    private function staffRow(User $u, array $today): array
    {
        $suspended = strtoupper((string) $u->status) === 'SUSPENDED';
        $preset = $u->staffRolePreset();
        $stats = $today[$u->id] ?? ['collected' => 0.0, 'payments' => 0, 'shift' => null];

        return [
            'id'           => $u->id,
            'name'         => $u->name,
            'email'        => $u->email,
            'permissions'  => $u->staff_permissions ?? [],
            'role'         => $preset,
            'role_label'   => User::STAFF_ROLE_PRESETS[$preset]['label'] ?? 'Custom',
            // pending = invited, never signed in yet
            'state'        => $suspended ? 'suspended' : ($u->last_seen_at === null ? 'pending' : 'active'),
            'last_seen_at' => $u->last_seen_at?->toIso8601String(),
            'venues'       => $u->relationLoaded('assignedVenues')
                ? $u->assignedVenues->map(fn ($v): array => ['id' => $v->id, 'name' => $v->name])->values()->all() : [],
            'events'       => $u->relationLoaded('assignedEvents')
                ? $u->assignedEvents->map(fn ($e): array => ['id' => $e->id, 'name' => $e->title])->values()->all() : [],
            'today'        => [
                'collected' => $stats['collected'],
                'payments'  => $stats['payments'],
            ],
            'on_shift'     => $stats['shift'],
        ];
    }

    /**
     * GET /api/partner/reports/bookings?from=&to=&format=csv|json
     * A downloadable booking report across the partner's events + venues.
     */
    public function bookingsReport(Request $request)
    {
        $partnerId = $request->user()->effectivePartnerId();
        $data = $request->validate([
            'from'   => ['nullable', 'date'],
            'to'     => ['nullable', 'date'],
            'format' => ['nullable', 'in:csv,json'],
            // booked = by the day the booking was made (the default); played = by its date.
            'by'     => ['nullable', 'in:booked,played'],
        ]);

        $from = isset($data['from']) ? date('Y-m-d', strtotime($data['from'])) : BusinessClock::now()->subDays(30)->toDateString();
        $to = isset($data['to']) ? date('Y-m-d', strtotime($data['to'])) : BusinessClock::today();
        $by = $data['by'] ?? 'booked';

        if (($data['format'] ?? 'csv') === 'json') {
            return response()->json([
                'from'    => $from,
                'to'      => $to,
                'by'      => $by,
                // Who the report is for, so the PDF can carry the business name.
                'partner' => (string) (User::query()->find($partnerId)?->name ?? ''),
                'headers' => BookingReport::headers(),
                'rows'    => BookingReport::rows($partnerId, $from, $to, $by),
            ]);
        }

        $csv = BookingReport::csv($partnerId, $from, $to, $by);
        $filename = "bookings_{$from}_to_{$to}.csv";

        return response($csv, 200, [
            'Content-Type'        => 'text/csv',
            'Content-Disposition' => "attachment; filename=\"{$filename}\"",
        ]);
    }

    /**
     * GET /api/partner/academy — coaching batches with roster, attendance and fee
     * health, plus the day's summary the Academy screen opens on.
     */
    public function academy(Request $request): JsonResponse
    {
        $partnerId = $request->user()->effectivePartnerId();
        $today = BusinessClock::todayDate();
        $soon = $today->copy()->addDays(self::FEE_DUE_SOON_DAYS);

        $batches = $this->batchQuery($request)
            ->with('venue:id,name')
            ->withCount(['enrollments' => fn ($q) => $q->where('is_active', true)])
            ->orderByDesc('is_active')->orderBy('start_time')->orderBy('name')
            ->get();

        $ids = $batches->pluck('id')->all();
        $active = BatchEnrollment::query()->whereIn('venue_batch_id', $ids)->where('is_active', true);

        $overdue = (clone $active)->whereNotNull('paid_until')->whereDate('paid_until', '<', $today)
            ->selectRaw('venue_batch_id, count(*) as n')->groupBy('venue_batch_id')->pluck('n', 'venue_batch_id');
        $dueSoon = (clone $active)->whereNotNull('paid_until')
            ->whereDate('paid_until', '>=', $today)->whereDate('paid_until', '<=', $soon)
            ->selectRaw('venue_batch_id, count(*) as n')->groupBy('venue_batch_id')->pluck('n', 'venue_batch_id');
        $presentToday = BatchAttendance::query()
            ->join('batch_enrollments', 'batch_enrollments.id', '=', 'batch_attendance.batch_enrollment_id')
            ->whereIn('batch_enrollments.venue_batch_id', $ids)
            ->where('batch_enrollments.is_active', true)
            ->whereDate('batch_attendance.date', $today->toDateString())
            ->selectRaw('batch_enrollments.venue_batch_id as b, count(*) as n')
            ->groupBy('batch_enrollments.venue_batch_id')->pluck('n', 'b');

        $rows = $batches->map(fn (VenueBatch $b): array => [
            'id'            => $b->id,
            'name'          => $b->name,
            'coach'         => $b->coach_name,
            'sport'         => $b->sport,
            'days'          => $b->daysList(),
            'start_time'    => $b->start_time,
            'end_time'      => $b->end_time,
            'monthly_fee'   => $b->monthly_fee,
            'capacity'      => $b->capacity,
            'students'      => (int) $b->enrollments_count,
            'overdue'       => (int) ($overdue[$b->id] ?? 0),
            'due_soon'      => (int) ($dueSoon[$b->id] ?? 0),
            'present_today' => (int) ($presentToday[$b->id] ?? 0),
            'runs_today'    => $b->runsOn($today),
            'is_active'     => (bool) $b->is_active,
            'venue_id'      => $b->venue_id,
            'venue'         => $b->venue?->name,
        ]);

        [$monthFrom] = BusinessClock::dayBoundsUtc($today->copy()->startOfMonth()->toDateString());
        $collectedMonth = (int) AcademyFeePayment::query()
            ->where('partner_id', $partnerId)
            ->whereIn('method', AcademyFeePayment::DESK_METHODS)
            ->whereHas('enrollment', fn ($q) => $q->whereIn('venue_batch_id', $ids))
            ->where('collected_at', '>=', $monthFrom)
            ->sum('amount');

        $live = $rows->where('is_active', true);

        return response()->json([
            'data'    => $rows->values(),
            'summary' => [
                'batches_today'   => $live->where('runs_today', true)->count(),
                'students'        => $live->sum('students'),
                'present_today'   => $live->sum('present_today'),
                'overdue'         => $live->sum('overdue'),
                'due_soon'        => $live->sum('due_soon'),
                'collected_month' => $collectedMonth,
            ],
            'venues'  => $request->user()->branches()->orderBy('name')->get(['venues.id', 'venues.name'])
                ->map(fn (Venue $v): array => ['id' => $v->id, 'name' => $v->name])->values(),
        ]);
    }

    /** POST /api/partner/academy[/{id}] — create or edit a batch (and pause/resume it). */
    public function saveBatch(Request $request, ?string $id = null): JsonResponse
    {
        $data = $request->validate([
            'name'       => ['required', 'string', 'max:120'],
            'coachName'  => ['nullable', 'string', 'max:120'],
            'sport'      => ['nullable', 'string', 'max:60'],
            'days'       => ['nullable', 'array'],
            'days.*'     => ['string', 'max:12'],
            'startTime'  => ['nullable', 'string', 'max:5'],
            'endTime'    => ['nullable', 'string', 'max:5'],
            'monthlyFee' => ['required', 'integer', 'min:0'],
            'capacity'   => ['nullable', 'integer', 'min:1', 'max:500'],
            'venueId'    => ['nullable', 'integer'],
            'isActive'   => ['nullable', 'boolean'],
        ]);

        $partnerId = $request->user()->effectivePartnerId();

        // A batch can only sit at a branch this person may act on.
        $venueId = null;
        if (! empty($data['venueId'])) {
            $venueId = (int) $this->branch($request, (string) $data['venueId'])->id;
        }

        $days = array_values(array_filter(array_map(
            static fn ($d): string => ucfirst(strtolower(substr(trim((string) $d), 0, 3))),
            $data['days'] ?? [],
        )));

        $attrs = [
            'partner_id'  => $partnerId,
            'venue_id'    => $venueId,
            'name'        => $data['name'],
            'coach_name'  => $data['coachName'] ?? null,
            'sport'       => $data['sport'] ?? null,
            'days'        => $days === [] ? null : $days,
            'start_time'  => $data['startTime'] ?? null,
            'end_time'    => $data['endTime'] ?? null,
            'monthly_fee' => $data['monthlyFee'],
            'capacity'    => $data['capacity'] ?? null,
        ];
        if (array_key_exists('isActive', $data) && $data['isActive'] !== null) {
            $attrs['is_active'] = (bool) $data['isActive'];
        }

        $batch = $id === null
            ? VenueBatch::query()->create($attrs)
            : tap($this->batchQuery($request)->findOrFail($id))->update($attrs);

        return response()->json(['status' => 'ok', 'id' => $batch->id], $id === null ? 201 : 200);
    }

    /**
     * POST /api/partner/academy/{id}/enroll — put a student on a batch and take
     * their first fees.
     *
     * Re-enrolling the same number EXTENDS the existing seat rather than adding a
     * second one: a roster that counts one child twice is wrong in both directions
     * (capacity and fees owed). A full batch refuses a NEW student.
     */
    public function enrollStudent(Request $request, string $id): JsonResponse
    {
        $data = $request->validate([
            'studentName'   => ['required', 'string', 'max:120'],
            'studentPhone'  => ['required', 'string', 'max:20'],
            'amountPaid'    => ['nullable', 'integer', 'min:0'],
            'months'        => ['nullable', 'integer', 'min:1', 'max:24'],
            'paymentMethod' => ['nullable', 'string', 'in:cash,upi,card'],
        ]);

        $batch = $this->batchQuery($request)->findOrFail($id);
        $phone = $this->digits($data['studentPhone']);

        if ($phone === null) {
            return response()->json(['error' => 'A valid phone number is required.'], 422);
        }

        $existing = BatchEnrollment::query()
            ->where('venue_batch_id', $batch->id)->where('student_phone', $phone)->first();
        $isNewSeat = $existing === null || ! $existing->is_active;

        if ($isNewSeat && $batch->capacity !== null) {
            $taken = BatchEnrollment::query()->where('venue_batch_id', $batch->id)->where('is_active', true)->count();
            if ($taken >= $batch->capacity) {
                return response()->json([
                    'error' => "{$batch->name} is full ({$taken} of {$batch->capacity}). Raise the capacity or pick another batch.",
                ], 422);
            }
        }

        $enrollment = DB::transaction(function () use ($request, $batch, $existing, $phone, $data): BatchEnrollment {
            $enrollment = $existing ?? new BatchEnrollment([
                'venue_batch_id' => $batch->id,
                'student_phone'  => $phone,
            ]);
            $enrollment->fill([
                'partner_id'   => $batch->partner_id,
                'student_name' => $data['studentName'],
                'is_active'    => true,
            ]);
            $enrollment->amount_paid = (int) ($enrollment->amount_paid ?? 0);
            $enrollment->save();

            $this->collectFee(
                $request,
                $enrollment,
                $batch,
                (int) ($data['months'] ?? 1),
                $data['amountPaid'] ?? null,
                $data['paymentMethod'] ?? 'cash',
            );

            return $enrollment->refresh();
        });

        return response()->json([
            'status'     => 'ok',
            'enrollment' => $this->enrollmentRow($enrollment, BusinessClock::todayDate()),
        ], 201);
    }

    /**
     * POST /api/partner/academy/enrollments/{id}/fee — collect fees for a student
     * already on the batch. Extends their cover from whichever is later: today, or
     * the date they're already paid to.
     */
    public function collectBatchFee(Request $request, string $id): JsonResponse
    {
        $data = $request->validate([
            'months'        => ['required', 'integer', 'min:1', 'max:24'],
            'amount'        => ['nullable', 'integer', 'min:0'],
            'paymentMethod' => ['required', 'string', 'in:cash,upi,card'],
        ]);

        $enrollment = $this->enrollmentQuery($request)->findOrFail($id);
        $batch = $enrollment->batch;

        $payment = DB::transaction(fn (): AcademyFeePayment => $this->collectFee(
            $request, $enrollment, $batch, (int) $data['months'], $data['amount'] ?? null, $data['paymentMethod'],
        ));

        return response()->json([
            'status'  => 'ok',
            'payment' => $this->feeRow($payment),
            'student' => $this->enrollmentRow($enrollment->refresh(), BusinessClock::todayDate()),
        ], 201);
    }

    /** GET /api/partner/academy/enrollments/{id} — one student: fees paid and recent attendance. */
    public function enrollmentDetail(Request $request, string $id): JsonResponse
    {
        $enrollment = $this->enrollmentQuery($request)->with('batch')->findOrFail($id);
        $today = BusinessClock::todayDate();

        $payments = $enrollment->payments()->with('collector:id,name')->limit(60)->get()
            ->map(fn (AcademyFeePayment $p): array => $this->feeRow($p));

        // The last 12 days this batch ran, newest last, with whether they came.
        $runs = $this->recentRuns($enrollment->batch, $today, 12);
        $came = BatchAttendance::query()->where('batch_enrollment_id', $enrollment->id)
            ->whereDate('date', '>=', $runs[0] ?? $today->toDateString())
            ->pluck('date')->map(fn ($d): string => Carbon::parse($d)->toDateString())->all();

        return response()->json([
            'student'    => $this->enrollmentRow($enrollment, $today),
            'batch'      => [
                'id' => $enrollment->batch->id, 'name' => $enrollment->batch->name,
                'monthly_fee' => $enrollment->batch->monthly_fee,
            ],
            'payments'   => $payments,
            'attendance' => array_map(fn (string $d): array => ['date' => $d, 'present' => in_array($d, $came, true)], $runs),
        ]);
    }

    /**
     * POST /api/partner/academy/enrollments/{id}/remove — take a student off the
     * batch. The seat frees up; their fee and attendance history stays, and
     * enrolling the same number again brings it back.
     */
    public function removeStudent(Request $request, string $id): JsonResponse
    {
        $enrollment = $this->enrollmentQuery($request)->findOrFail($id);
        $enrollment->forceFill(['is_active' => false])->save();

        return response()->json(['status' => 'removed']);
    }

    /** GET /api/partner/academy/{id}/roster?date= — students, who's in today, and their last few sessions. */
    public function batchRoster(Request $request, string $id): JsonResponse
    {
        $batch = $this->batchQuery($request)->findOrFail($id);

        $date = $request->query('date');
        $date = is_string($date) && strtotime($date) ? Carbon::parse($date) : BusinessClock::todayDate();

        $enrollments = BatchEnrollment::query()
            ->where('venue_batch_id', $batch->id)->where('is_active', true)
            ->orderBy('student_name')
            ->get();

        // Recent sessions for the dots under each name — one query for the batch.
        $runs = $this->recentRuns($batch, $date, 8);
        $marks = BatchAttendance::query()
            ->whereIn('batch_enrollment_id', $enrollments->pluck('id'))
            ->whereDate('date', '>=', $runs[0] ?? $date->toDateString())
            ->whereDate('date', '<=', $date->toDateString())
            ->get(['batch_enrollment_id', 'date'])
            ->groupBy('batch_enrollment_id')
            ->map(fn ($rows) => $rows->map(fn ($r): string => Carbon::parse($r->date)->toDateString())->all());

        $rows = $enrollments->map(function (BatchEnrollment $e) use ($date, $runs, $marks): array {
            $mine = $marks[$e->id] ?? [];

            return $this->enrollmentRow($e, $date) + [
                'recent' => array_map(fn (string $d): bool => in_array($d, $mine, true), $runs),
            ];
        });

        return response()->json([
            'batch'      => [
                'id' => $batch->id, 'name' => $batch->name, 'coach' => $batch->coach_name,
                'monthly_fee' => $batch->monthly_fee, 'capacity' => $batch->capacity,
                'start_time' => $batch->start_time, 'end_time' => $batch->end_time,
                'days' => $batch->daysList(), 'sport' => $batch->sport, 'is_active' => (bool) $batch->is_active,
                'venue_id' => $batch->venue_id,
            ],
            'date'       => $date->toDateString(),
            'runs_today' => $batch->runsOn($date),
            'data'       => $rows,
        ]);
    }

    /**
     * POST /api/partner/academy/attendance — mark a student present or absent.
     *
     * Present is a row; absent is the absence of one. Marking twice is the same
     * fact, so the unique index makes a double-tap idempotent rather than a
     * duplicate attendance.
     */
    public function markAttendance(Request $request): JsonResponse
    {
        $data = $request->validate([
            'enrollmentId' => ['required', 'integer'],
            'date'         => ['required', 'date'],
            'present'      => ['required', 'boolean'],
        ]);

        $enrollment = $this->enrollmentQuery($request)->findOrFail($data['enrollmentId']);
        $date = Carbon::parse($data['date'])->toDateString();
        $this->setPresent($enrollment->id, $date, (bool) $data['present']);

        return response()->json(['status' => 'ok', 'student' => $this->enrollmentRow($enrollment, Carbon::parse($date))]);
    }

    /** POST /api/partner/academy/{id}/attendance/all — everyone on the batch in (or out) at once. */
    public function markAllAttendance(Request $request, string $id): JsonResponse
    {
        $data = $request->validate([
            'date'    => ['required', 'date'],
            'present' => ['required', 'boolean'],
        ]);

        $batch = $this->batchQuery($request)->findOrFail($id);
        $date = Carbon::parse($data['date'])->toDateString();

        $ids = BatchEnrollment::query()->where('venue_batch_id', $batch->id)->where('is_active', true)->pluck('id');
        DB::transaction(function () use ($ids, $date, $data): void {
            foreach ($ids as $eid) {
                $this->setPresent((int) $eid, $date, (bool) $data['present']);
            }
        });

        return response()->json(['status' => 'ok', 'marked' => $ids->count()]);
    }

    private function setPresent(int $enrollmentId, string $date, bool $present): void
    {
        if ($present) {
            // whereDate, not firstOrCreate: the column is cast to a date and can be
            // stored with a time component, so an exact-match lookup misses the row
            // that's already there and the insert then trips the unique index — a
            // 500 for what is simply "already marked". The index still guards the
            // data; this makes the double-tap a no-op instead of an error.
            $already = BatchAttendance::query()
                ->where('batch_enrollment_id', $enrollmentId)
                ->whereDate('date', $date)
                ->exists();

            if (! $already) {
                BatchAttendance::query()->create(['batch_enrollment_id' => $enrollmentId, 'date' => $date]);
            }

            return;
        }

        BatchAttendance::query()->where('batch_enrollment_id', $enrollmentId)->whereDate('date', $date)->delete();
    }

    /**
     * Record one fee payment and extend the student's cover. The enrolment's
     * `amount_paid` is kept as the ledger's sum so older readers stay correct.
     */
    private function collectFee(
        Request $request,
        BatchEnrollment $enrollment,
        VenueBatch $batch,
        int $months,
        ?int $amount,
        string $method,
    ): AcademyFeePayment {
        $today = BusinessClock::todayDate();
        $base = $enrollment->paid_until !== null && $enrollment->paid_until->gte($today)
            ? $enrollment->paid_until->copy()
            : $today->copy();
        $until = $base->addMonths($months);
        $collector = $request->user();

        $payment = AcademyFeePayment::query()->create([
            'batch_enrollment_id' => $enrollment->id,
            'partner_id'          => $batch->partner_id,
            'venue_id'            => $batch->venue_id,
            'amount'              => $amount ?? $batch->monthly_fee * $months,
            'method'              => $method,
            'months'              => $months,
            'paid_until'          => $until->toDateString(),
            'collected_by'        => $collector?->id,
            'shift_session_id'    => $this->deskShiftFor($collector, $batch->venue_id, $method),
            'collected_at'        => now(),
        ]);

        $enrollment->forceFill([
            'paid_until'  => $until->toDateString(),
            'amount_paid' => (int) AcademyFeePayment::query()->where('batch_enrollment_id', $enrollment->id)->sum('amount'),
        ])->save();

        return $payment;
    }

    /**
     * The drawer this money goes into, the same way a walk-in's does: the
     * collector's open shift at that branch, opened if they hadn't started one.
     * Money taken where there is no branch joins no drawer.
     */
    private function deskShiftFor(?User $collector, ?int $venueId, string $method): ?int
    {
        if ($collector === null || $venueId === null) {
            return null;
        }
        if (! in_array($method, AcademyFeePayment::DESK_METHODS, true)) {
            return null;
        }

        return app(\App\Services\ShiftService::class)->current($collector, $venueId)->id;
    }

    /** The last [$n] dates this batch ran, up to and including [$until], oldest first. */
    private function recentRuns(VenueBatch $batch, Carbon $until, int $n): array
    {
        $out = [];
        $d = $until->copy();
        // No dots for days before the batch existed (in the venue's own day).
        $born = BusinessClock::local($batch->created_at ?? now())->startOfDay();
        for ($i = 0; $i < 90 && count($out) < $n; $i++) {
            if ($batch->runsOn($d) && $d->gte($born)) {
                $out[] = $d->toDateString();
            }
            $d->subDay();
        }

        return array_reverse($out);
    }

    /** Batches this caller may see: their owner's, narrowed to assigned branches for desk staff. */
    private function batchQuery(Request $request): \Illuminate\Database\Eloquent\Builder
    {
        $user = $request->user();
        $scoped = $user->scopedVenueIds();

        return VenueBatch::query()
            ->where('partner_id', $user->effectivePartnerId())
            ->when($scoped !== null, fn ($q) => $q->where(fn ($w) => $w->whereNull('venue_id')->orWhereIn('venue_id', $scoped)));
    }

    private function enrollmentQuery(Request $request): \Illuminate\Database\Eloquent\Builder
    {
        $batchIds = $this->batchQuery($request)->select('id');

        return BatchEnrollment::query()->whereIn('venue_batch_id', $batchIds);
    }

    /** @return array<string, mixed> */
    private function enrollmentRow(BatchEnrollment $e, Carbon $date): array
    {
        $today = BusinessClock::todayDate();
        $until = $e->paid_until;

        return [
            'id'           => $e->id,
            'name'         => $e->student_name,
            'phone'        => $e->student_phone,
            'paid_until'   => optional($until)->toDateString(),
            'overdue'      => $until !== null && $until->lt($today),
            // Days past due (positive) or days of cover left (negative = still paid).
            'days_overdue' => $until !== null ? (int) $until->diffInDays($today, false) : null,
            'due_soon'     => $until !== null && $until->gte($today) && $until->lte($today->copy()->addDays(self::FEE_DUE_SOON_DAYS)),
            'present'      => BatchAttendance::query()
                ->where('batch_enrollment_id', $e->id)->whereDate('date', $date->toDateString())->exists(),
            'attended'     => $e->attendance()->count(),
            'amount_paid'  => (int) $e->amount_paid,
        ];
    }

    /** @return array<string, mixed> */
    private function feeRow(AcademyFeePayment $p): array
    {
        return [
            'id'           => $p->id,
            'amount'       => $p->amount,
            'method'       => $p->method,
            'months'       => $p->months,
            'paid_until'   => optional($p->paid_until)->toDateString(),
            'collected_at' => $p->collected_at?->toIso8601String(),
            'collected_by' => $p->relationLoaded('collector') ? $p->collector?->name : null,
        ];
    }

    /** GET /api/partner/packages — the offers this venue sells, who's on one, and how sales are going. */
    public function packages(Request $request): JsonResponse
    {
        $partnerId = $request->user()->effectivePartnerId();
        [$monthFrom] = BusinessClock::dayBoundsUtc(BusinessClock::todayDate()->startOfMonth()->toDateString());

        $sales = CustomerPackage::query()->where('partner_id', $partnerId)
            ->selectRaw('venue_package_id, count(*) as sold, sum(case when created_at >= ? then amount_paid else 0 end) as month_amount, sum(case when created_at >= ? then 1 else 0 end) as month_sold', [$monthFrom, $monthFrom])
            ->groupBy('venue_package_id')->get()->keyBy('venue_package_id');

        $packages = VenuePackage::query()
            ->where('partner_id', $partnerId)
            ->with('venue:id,name')
            ->orderByDesc('is_active')->orderBy('price')
            ->get()
            ->map(fn (VenuePackage $p): array => [
                'id'            => $p->id,
                'name'          => $p->name,
                'price'         => $p->price,
                'sessions'      => $p->sessions,
                'per_session'   => $p->perSession(),
                'validity_days' => $p->validity_days,
                'is_active'     => (bool) $p->is_active,
                // Null = sellable and spendable at every branch.
                'venue_id'      => $p->venue_id,
                'venue'         => $p->venue?->name,
                'sold'          => (int) ($sales[$p->id]->sold ?? 0),
                'sold_month'    => (int) ($sales[$p->id]->month_sold ?? 0),
            ]);

        // Active holders — the desk's "who's on a pass" list, narrowed to passes
        // this branch can actually honour when a branch is selected.
        $holders = CustomerPackage::query()
            ->where('partner_id', $partnerId)
            ->usableAtVenue($this->branchFilter($request))
            ->with('package:id,name,venue_id')
            ->withCount('redemptions')
            ->orderByDesc('created_at')
            ->limit(200)
            ->get()
            ->map(fn (CustomerPackage $c): array => $this->holderRow($c))
            ->filter(fn (array $r): bool => $r['remaining'] > 0)
            ->values();

        return response()->json([
            'data'    => $packages,
            'holders' => $holders,
            'summary' => [
                'active_holders' => $holders->where('usable', true)->count(),
                'expiring_soon'  => $holders->where('expiring_soon', true)->count(),
                'sold_month'     => (int) $sales->sum('month_sold'),
                'sold_month_amount' => (int) $sales->sum('month_amount'),
            ],
        ]);
    }

    /** POST /api/partner/packages[/{id}] — create or update an offer (and pause/resume it). */
    public function savePackage(Request $request, ?string $id = null): JsonResponse
    {
        $data = $request->validate([
            'name'         => ['required', 'string', 'max:120'],
            'price'        => ['required', 'integer', 'min:1'],
            'sessions'     => ['required', 'integer', 'min:1', 'max:500'],
            'validityDays' => ['nullable', 'integer', 'min:1', 'max:1095'],
            'venueId'      => ['nullable', 'integer'],
            'isActive'     => ['nullable', 'boolean'],
        ]);

        $partnerId = $request->user()->effectivePartnerId();

        // A venue-scoped package must belong to this partner, or one tenant could
        // attach an offer to another tenant's venue.
        $venueId = null;
        if (! empty($data['venueId'])) {
            $venueId = (int) $this->branch($request, (string) $data['venueId'])->id;
        }

        // Editing an offer never rewrites passes already sold: each sale copied its
        // own sessions, price and expiry when it was made.
        $attrs = [
            'partner_id'    => $partnerId,
            'venue_id'      => $venueId,
            'name'          => $data['name'],
            'price'         => $data['price'],
            'sessions'      => $data['sessions'],
            'validity_days' => $data['validityDays'] ?? null,
            'is_active'     => $data['isActive'] ?? true,
        ];

        $package = $id === null
            ? VenuePackage::query()->create($attrs)
            : tap(VenuePackage::query()->where('partner_id', $partnerId)->findOrFail($id))->update($attrs);

        return response()->json(['status' => 'ok', 'id' => $package->id], $id === null ? 201 : 200);
    }

    /**
     * POST /api/partner/packages/{id}/sell — sell a package to a customer.
     *
     * The sale joins the collector's drawer like a walk-in's money does, so the
     * close-out expects it.
     */
    public function sellPackage(Request $request, string $id): JsonResponse
    {
        $data = $request->validate([
            'customerPhone' => ['required', 'string', 'max:20'],
            'customerName'  => ['nullable', 'string', 'max:120'],
            'paymentMethod' => ['nullable', 'string', 'in:cash,upi,card'],
            // Which branch's desk took the money. Optional so a single-branch
            // partner's existing app build keeps working unchanged.
            'venueId'       => ['nullable', 'integer'],
        ]);

        $partnerId = $request->user()->effectivePartnerId();
        $package = VenuePackage::query()->where('partner_id', $partnerId)->findOrFail($id);

        if (! $package->is_active) {
            return response()->json(['error' => "{$package->name} is paused. Resume it before selling."], 422);
        }

        $phone = $this->digits($data['customerPhone']);

        if ($phone === null) {
            return response()->json(['error' => 'A valid phone number is required.'], 422);
        }

        // Credit the sale to the branch that made it: the one the desk says it is
        // at, else the branch the offer is locked to. A chain-wide pass sold by a
        // client that doesn't send a branch stays null rather than being credited
        // to an arbitrary one — an unattributed sale is recoverable, a wrongly
        // attributed one silently distorts every branch report built on it.
        $soldAt = $data['venueId'] ?? null;
        $soldAt = $soldAt !== null
            ? (int) $this->branch($request, (string) $soldAt)->id
            : $package->venue_id;

        $method = $data['paymentMethod'] ?? 'cash';
        $collector = $request->user();

        $sold = CustomerPackage::query()->create([
            'venue_package_id' => $package->id,
            'partner_id'       => $partnerId,
            'sold_at_venue_id' => $soldAt,
            'customer_phone'   => $phone,
            'customer_name'    => $data['customerName'] ?? null,
            'sessions_total'   => $package->sessions,
            'amount_paid'      => $package->price,
            'payment_method'   => $method,
            'collected_by'     => $collector?->id,
            'shift_session_id' => $this->deskShiftFor($collector, $soldAt, $method),
            'expires_at'       => $package->validity_days !== null
                ? now()->addDays($package->validity_days)
                : null,
        ]);

        return response()->json([
            'status' => 'ok',
            'holder' => $this->holderRow($sold->fresh(['package'])->loadCount('redemptions')),
        ], 201);
    }

    /** GET /api/partner/packages/holders/{id} — one pass: every session spent, where and when. */
    public function packageHolderDetail(Request $request, string $id): JsonResponse
    {
        $partnerId = $request->user()->effectivePartnerId();
        $pass = CustomerPackage::query()->where('partner_id', $partnerId)
            ->with('package:id,name,venue_id')->withCount('redemptions')->findOrFail($id);

        $venueNames = Venue::query()->where('partner_id', $partnerId)->pluck('name', 'id');

        $uses = $pass->redemptions()->with('booking:id,slot_date,slot_label,start_time,venue_court_id')
            ->latest()->get()
            ->map(fn (PackageRedemption $r): array => [
                'id'      => $r->id,
                'at'      => $r->created_at?->toIso8601String(),
                'date'    => $r->booking?->slot_date ? Carbon::parse($r->booking->slot_date)->toDateString() : null,
                'slot'    => $r->booking?->slot_label,
                'venue'   => $r->redeemed_at_venue_id !== null ? ($venueNames[$r->redeemed_at_venue_id] ?? null) : null,
            ]);

        return response()->json([
            'holder' => $this->holderRow($pass) + [
                'sold_on'        => $pass->created_at?->toDateString(),
                'amount_paid'    => (int) $pass->amount_paid,
                'payment_method' => $pass->payment_method,
            ],
            'uses'   => $uses,
        ]);
    }

    /**
     * GET /api/partner/packages/holder?phone=&venue_id= — what this number has
     * left, and may actually spend HERE. Drives the walk-in sheet's "use a
     * session" option.
     *
     * The branch filter is not cosmetic. Without it a pass sold as "Koramangala
     * only" is offered by every other branch's desk, the desk spends it, and the
     * customer has been given a session the offer never entitled them to. The
     * query used to filter on `partner_id` alone, which was invisible while every
     * partner had exactly one venue and wrong the day one had two.
     */
    public function packageHolder(Request $request): JsonResponse
    {
        $partnerId = $request->user()->effectivePartnerId();
        $phone = $this->digits((string) $request->query('phone', ''));
        $venueId = $this->branchFilter($request);

        if ($phone === null) {
            return response()->json(['data' => []]);
        }

        $rows = CustomerPackage::query()
            ->where('partner_id', $partnerId)
            ->where('customer_phone', $phone)
            ->usableAtVenue($venueId)
            ->with('package:id,name,venue_id')
            ->withCount('redemptions')
            ->get()
            ->filter(fn (CustomerPackage $c): bool => $c->isUsableAt($venueId))
            ->map(fn (CustomerPackage $c): array => $this->holderRow($c))
            ->values();

        return response()->json(['data' => $rows]);
    }

    /** @return array<string, mixed> */
    private function holderRow(CustomerPackage $c): array
    {
        $used = (int) ($c->redemptions_count ?? $c->used());

        return [
            'id'         => $c->id,
            'name'       => $c->customer_name ?: 'Guest',
            'phone'      => $c->customer_phone,
            'package'    => $c->package?->name ?? 'Package',
            'total'      => $c->sessions_total,
            'used'       => $used,
            'remaining'  => max($c->sessions_total - $used, 0),
            'expires_at' => optional($c->expires_at)->toDateString(),
            'expired'    => $c->isExpired(),
            // Days of validity left (null = never expires); the desk nudges a
            // customer to use or renew before the pass lapses.
            'expires_in_days' => $c->expires_at !== null && ! $c->isExpired()
                ? (int) BusinessClock::todayDate()->diffInDays(BusinessClock::local($c->expires_at)->startOfDay(), false)
                : null,
            'expiring_soon' => $c->expires_at !== null && ! $c->isExpired()
                && BusinessClock::local($c->expires_at)->lte(BusinessClock::now()->addDays(self::PASS_EXPIRY_SOON_DAYS)),
            'sold_on'    => $c->created_at?->toDateString(),
            'usable'     => max($c->sessions_total - $used, 0) > 0 && ! $c->isExpired(),
            // Null = valid at every branch. The desk needs to see this before it
            // promises a customer their pass works somewhere it doesn't.
            'valid_at_venue_id' => $c->package?->venue_id,
        ];
    }

    /**
     * GET /api/partner/customers — who books here, how often, and what they spend.
     *
     * Identity is keyed on PHONE, never on user_id. A desk walk-in carries the
     * PARTNER's user_id (the desk created the row), so grouping by user would
     * collapse every walk-in into one customer — the venue owner, listed as its
     * own best customer. Online bookings use the booker's account phone; walk-ins
     * use the number the desk typed.
     *
     * Rows without any phone can't be told apart from each other, so they're
     * counted in the totals but not listed as named customers.
     */
    public function customers(Request $request): JsonResponse
    {
        $partnerId = $request->user()->effectivePartnerId();
        $q = trim((string) $request->query('q', ''));

        $rows = app(PartnerSettlement::class)->bookings($partnerId)
            ->whereIn(DB::raw('lower(status)'), self::PAID_STATUSES)
            ->with('user:id,name,phone')
            ->orderByDesc('created_at')
            ->limit(5000)
            ->get(['id', 'user_id', 'booking_type', 'channel', 'guest_name', 'guest_phone', 'total_amount', 'convenience_fee', 'slot_date', 'created_at']);

        $byPhone = [];
        $anonymous = 0;

        foreach ($rows as $b) {
            $isDesk = $b->isDeskBooking();

            $phone = $this->digits($isDesk ? $b->guest_phone : ($b->user->phone ?? $b->guest_phone));
            $name = trim((string) ($isDesk
                ? ($b->guest_name ?: '')
                : ($b->user->name ?? $b->guest_name ?? ''))) ?: 'Guest';

            if ($phone === null) {
                $anonymous++;
                continue;
            }

            $when = ($b->slot_date ?? $b->created_at);

            if (! isset($byPhone[$phone])) {
                $byPhone[$phone] = [
                    'name' => $name,
                    'phone' => $phone,
                    'bookings' => 0,
                    'spent' => 0.0,
                    'last_visit' => null,
                    'first_visit' => null,
                ];
            }

            $c = &$byPhone[$phone];
            $c['bookings']++;
            $c['spent'] += $b->slotValue();
            // Keep the most recently used name — people get re-typed at the desk.
            if ($c['last_visit'] === null || ($when !== null && $when->gt($c['last_visit']))) {
                $c['last_visit'] = $when;
                $c['name'] = $name;
            }
            if ($c['first_visit'] === null || ($when !== null && $when->lt($c['first_visit']))) {
                $c['first_visit'] = $when;
            }
            unset($c);
        }

        $all = array_values($byPhone);

        if ($q !== '') {
            $needle = mb_strtolower($q);
            $all = array_values(array_filter($all, fn (array $c): bool => str_contains(mb_strtolower($c['name']), $needle)
                || str_contains($c['phone'], preg_replace('/[^0-9]/', '', $q) ?: $needle)));
        }

        // Best customers first — the list is for "who should I look after".
        usort($all, fn (array $x, array $y): int => $y['spent'] <=> $x['spent']);

        $repeat = count(array_filter($all, fn (array $c): bool => $c['bookings'] > 1));

        return response()->json([
            'summary' => [
                'total'     => count($all),
                'repeat'    => $repeat,
                'anonymous' => $anonymous,
            ],
            'data' => array_map(fn (array $c): array => [
                'name'       => $c['name'],
                'phone'      => $c['phone'],
                'bookings'   => $c['bookings'],
                'spent'      => round($c['spent'], 2),
                'is_repeat'  => $c['bookings'] > 1,
                'last_visit' => optional($c['last_visit'])->toDateString(),
            ], array_slice($all, 0, 300)),
        ]);
    }

    /** Digits-only phone, or null when there aren't enough to identify anyone. */
    private function digits(?string $raw): ?string
    {
        $d = preg_replace('/[^0-9]/', '', (string) $raw);

        return ($d !== null && strlen($d) >= 10) ? substr($d, -10) : null;
    }

    /**
     * GET /api/partner/payouts — the settlement home: balance, where the money is
     * sent, and the history of settlements.
     *
     * The arithmetic comes from {@see PartnerSettlement} — the same service the web
     * Payouts page and /control settle against, so a partner can never see one
     * "available" figure in the app and a different one on the web.
     */
    public function payouts(Request $request): JsonResponse
    {
        $partnerId = $request->user()->effectivePartnerId();
        $settlement = app(PartnerSettlement::class);
        $s = $settlement->summary($partnerId);
        $net = $settlement->netFigures($partnerId);

        $account = PartnerPayoutAccount::query()->where('partner_id', $partnerId)->first();

        $batches = PayoutBatch::query()
            ->where('partner_id', $partnerId)
            ->orderByDesc('created_at')
            ->limit(50)
            ->get()
            ->map(fn (PayoutBatch $b): array => [
                'id'        => $b->id,
                'amount'    => round((float) $b->amount, 2),
                'gross'     => round($b->gross(), 2),
                'deducted'  => $b->totalDeductions(),
                'status'    => $b->status,
                'is_paid'   => $b->isPaid(),
                'method'    => $b->method,
                'reference' => $b->reference,
                'period'    => $this->batchPeriod($b),
                'date'      => optional($b->processed_at ?? $b->created_at)->toDateString(),
            ]);

        return response()->json([
            'balance' => [
                'available' => round($s['available'], 2),
                // What reaches the bank: net of commission, GST and tax held back.
                'in_flight' => round($net['inFlightNet'], 2),
                'settled'   => round($net['paidOut'], 2),
                'withheld'  => round($net['withheld'], 2),
                'collected' => round($s['collected'], 2),
                // How `collected` is reached, so it can be checked against Razorpay:
                // paid online (incl. tax) − tax − Haraan commission = collected. Cash and
                // the venue's own UPI/card never pass through Haraan and aren't in it.
                'breakdown' => (function () use ($settlement, $partnerId): array {
                    $b = $settlement->collectedBreakdown($partnerId);

                    return [
                        'paid_online' => round($b['gross'] + $b['tax'], 2),
                        'tax'         => $b['tax'],
                        'commission'  => $b['commission'],
                        'net'         => $b['net'],
                    ];
                })(),
            ],
            'account' => $account === null ? null : [
                'method'         => $account->method,
                'account_holder' => $account->account_holder,
                'bank_name'      => $account->bank_name,
                // The destination itself is masked — a stolen phone must not be able
                // to read back where the venue's money goes. Changing it requires
                // re-entering it in full, same rule as the web page.
                'masked'         => $this->maskDestination($account),
                'ifsc'           => $account->method === 'bank' ? $account->ifsc_code : null,
                'verified'       => $account->verified_at !== null,
                'verified_on'    => $account->verified_at?->toIso8601String(),
                'changed'        => PayoutAccountEditor::changeLine($account, $request->user()),
            ],
            // A change the owner asked for, waiting on Haraan finance. Money keeps going
            // to `account` until it's approved.
            'pending' => $this->pendingChange($account),
            // Why the last request was turned down, until the next one.
            'pending_rejected' => $account?->pending_note,
            // direct | approve | haraan_only (Platform rules → Settlement accounts).
            'change_mode' => PayoutAccountEditor::partnerMode(),
            // Only the owner changes where money goes (and only if Haraan lets owners);
            // desk staff with Reports can read it.
            'can_edit' => PayoutAccountEditor::partnerMayChange($request->user()),
            // Who else can see and change this, so a change by someone else is never a surprise.
            'manager' => \App\Models\PartnerManager::query()->where('partner_id', $partnerId)->first()?->toCard(),
            'batches' => $batches,
        ]);
    }

    /**
     * POST /api/partner/payouts/account — set where settlements are sent.
     *
     * Saving always clears `verified_at`: a destination that changed is a
     * destination nobody has checked yet.
     */
    public function savePayoutAccount(Request $request): JsonResponse
    {
        $data = $request->validate([
            'method'        => ['required', 'string', 'in:bank,upi'],
            'accountHolder' => ['required', 'string', 'max:120'],
            'bankName'      => ['nullable', 'string', 'max:120'],
            'accountNumber' => ['nullable', 'string', 'max:34'],
            'ifsc'          => ['nullable', 'string', 'max:15'],
            'upiVpa'        => ['nullable', 'string', 'max:120'],
        ]);

        // Each method needs its own destination, or the row is a promise to pay
        // money to nowhere.
        if ($data['method'] === 'bank') {
            $request->validate([
                'accountNumber' => ['required', 'string', 'min:6', 'max:34'],
                'ifsc'          => ['required', 'string', 'min:6', 'max:15'],
            ]);
        } else {
            $request->validate(['upiVpa' => ['required', 'string', 'min:3', 'max:120']]);
        }

        // Desk staff can read the destination but never redirect the owner's money.
        if ($request->user()->parent_partner_id !== null) {
            return response()->json(['message' => 'Only the venue owner can change the settlement account.'], 403);
        }
        if (! PayoutAccountEditor::partnerMayChange($request->user())) {
            return response()->json(['message' => 'Your settlement account is managed by Haraan. Call your Haraan manager to change it.'], 403);
        }

        $partnerId = $request->user()->effectivePartnerId();

        [$result, $account] = app(PayoutAccountEditor::class)->submitByPartner($partnerId, [
            'method'         => $data['method'],
            'account_holder' => $data['accountHolder'],
            'bank_name'      => $data['bankName'] ?? null,
            'account_number' => $data['accountNumber'] ?? null,
            'ifsc_code'      => $data['ifsc'] ?? null,
            'upi_vpa'        => $data['upiVpa'] ?? null,
        ], $request->user());

        return response()->json([
            'status'  => 'ok',
            // saved: the account changed now. pending: it waits for Haraan finance and
            // the verified account keeps receiving money until then.
            'result'  => $result,
            'message' => $result === PayoutAccountEditor::RESULT_PENDING
                ? 'Sent to Haraan. Your money keeps going to your verified account until they approve the new one.'
                : 'Saved. Haraan checks it before the next transfer.',
            'account' => [
                'method'         => $account->method,
                'account_holder' => $account->account_holder,
                'bank_name'      => $account->bank_name,
                'masked'         => $this->maskDestination($account),
                'verified'       => $account->verified_at !== null,
            ],
            'pending' => $this->pendingChange($account),
        ]);
    }

    /** DELETE /api/partner/payouts/account/pending — the owner withdraws their request. */
    public function cancelPayoutChange(Request $request): JsonResponse
    {
        if ($request->user()->parent_partner_id !== null) {
            return response()->json(['message' => 'Only the venue owner can change the settlement account.'], 403);
        }
        $account = PartnerPayoutAccount::query()->where('partner_id', $request->user()->effectivePartnerId())->first();
        if ($account !== null) {
            app(PayoutAccountEditor::class)->cancelPending($account);
        }

        return response()->json(['status' => 'ok']);
    }

    /** @return array<string, mixed>|null */
    private function pendingChange(?PartnerPayoutAccount $account): ?array
    {
        $p = $account?->pendingAsAccount();
        if ($p === null) {
            return null;
        }

        return [
            'method'         => $p->method,
            'account_holder' => $p->account_holder,
            'bank_name'      => $p->bank_name,
            'masked'         => $this->maskDestination($p),
            'ifsc'           => $p->method === 'bank' ? $p->ifsc_code : null,
            'requested_at'   => $account->pending_at?->toIso8601String(),
        ];
    }

    /** "HDFC •••• 4821" / "venue@upi" with the handle kept readable. */
    private function maskDestination(PartnerPayoutAccount $a): string
    {
        if ($a->method === 'upi') {
            $vpa = (string) $a->upi_vpa;
            $at = strpos($vpa, '@');

            if ($at === false || $at <= 2) {
                return $vpa;
            }

            return substr($vpa, 0, 2).str_repeat('•', max($at - 2, 1)).substr($vpa, $at);
        }

        $num = preg_replace('/\s+/', '', (string) $a->account_number);
        $tail = strlen((string) $num) > 4 ? substr((string) $num, -4) : (string) $num;

        return trim(((string) $a->bank_name).' •••• '.$tail);
    }

    private function batchPeriod(PayoutBatch $b): ?string
    {
        if ($b->period_start === null || $b->period_end === null) {
            return null;
        }

        return $b->period_start->format('d M').' – '.$b->period_end->format('d M');
    }

    /** GET /api/partner/venues/{id}/courts — courts with their base + peak pricing. */
    public function venueCourts(Request $request, string $id): JsonResponse
    {
        $venue = $this->branch($request, $id);

        $courts = VenueCourt::query()->where('venue_id', $venue->id)
            ->orderBy('sort_order')->get()
            ->map(fn (VenueCourt $c): array => $this->courtRow($c, (int) ($venue->price ?? 0)));

        return response()->json([
            'venue_price' => (int) ($venue->price ?? 0),
            'data'        => $courts,
        ]);
    }

    /**
     * POST /api/partner/venues/{id}/courts/{courtId} — set a court's base and peak pricing.
     *
     * Peak needs a price AND a schedule to mean anything ({@see VenueCourt::isPeak()}), so
     * clearing either one turns peak off rather than leaving a rate that silently never
     * applies — or worse, one that applies to every hour.
     */
    public function saveCourt(Request $request, string $id, string $courtId): JsonResponse
    {
        $data = $request->validate([
            'price'     => ['nullable', 'integer', 'min:0'],
            'peakPrice' => ['nullable', 'integer', 'min:0'],
            'peakDays'  => ['nullable', 'array'],
            'peakDays.*' => ['string', 'max:12'],
            'peakStart' => ['nullable', 'string', 'max:5'],
            'peakEnd'   => ['nullable', 'string', 'max:5'],
        ]);

        $venue = $this->branch($request, $id);
        $court = VenueCourt::query()->where('venue_id', $venue->id)->findOrFail($courtId);

        if (array_key_exists('price', $data)) {
            $court->price = $data['price'];
        }

        $peakPrice = $data['peakPrice'] ?? null;
        // Normalise to the 3-letter capitalised form isPeak() compares against.
        $days = array_values(array_filter(array_map(
            static fn ($d): string => ucfirst(strtolower(substr(trim((string) $d), 0, 3))),
            $data['peakDays'] ?? [],
        )));
        $start = trim((string) ($data['peakStart'] ?? '')) ?: null;
        $end = trim((string) ($data['peakEnd'] ?? '')) ?: null;

        $hasSchedule = $days !== [] || ($start !== null && $end !== null);

        if ($peakPrice === null || $peakPrice <= 0 || ! $hasSchedule) {
            $court->peak_price = null;
            $court->peak_days = null;
            $court->peak_start = null;
            $court->peak_end = null;
        } else {
            $court->peak_price = $peakPrice;
            $court->peak_days = $days === [] ? null : $days;
            $court->peak_start = $start;
            $court->peak_end = $end;
        }

        $court->save();

        return response()->json([
            'status' => 'ok',
            'court'  => $this->courtRow($court, (int) ($venue->price ?? 0)),
        ]);
    }

    /** @return array<string, mixed> */
    private function courtRow(VenueCourt $c, int $venuePrice): array
    {
        return [
            'id'          => $c->id,
            'name'        => $c->name,
            'sports'      => $c->sportsList(),
            'is_active'   => (bool) $c->is_active,
            'price'       => (int) ($c->price ?? $venuePrice),
            'has_own_price' => $c->price !== null,
            'peak_price'  => $c->peak_price !== null && (int) $c->peak_price > 0 ? (int) $c->peak_price : null,
            'peak_days'   => $c->peakDaysList(),
            'peak_start'  => $c->peak_start,
            'peak_end'    => $c->peak_end,
        ];
    }

    /** GET /api/partner/venues/{id}/slots — the venue's price/slot rows. */
    public function venueSlots(Request $request, string $id): JsonResponse
    {
        $venue = $this->branch($request, $id);

        return response()->json(['data' => $this->orderedSlots($venue)]);
    }

    /**
     * POST /api/partner/venues/{id}/slots            — create a slot
     * POST /api/partner/venues/{id}/slots/{slotId}   — update a slot
     */
    public function saveSlot(Request $request, string $id, ?string $slotId = null): JsonResponse
    {
        $venue = $this->branch($request, $id);

        $data = $request->validate([
            'day'       => ['nullable', 'string', 'max:40'],
            'time'      => ['required', 'string', 'max:60'],
            'price'     => ['nullable', 'numeric', 'min:0'],
            'capacity'  => ['nullable', 'integer', 'min:1'],
            'isOpen'    => ['nullable', 'boolean'],
            // Which of the venue's sports this time runs for. Absent = unchanged,
            // [] = every sport (the pre-column behaviour).
            'sports'    => ['nullable', 'array'],
            // Nullable per entry because ConvertEmptyStringsToNull turns a blank chip
            // into null: a stray empty entry should be dropped by the normalisation
            // below, not 422 the whole save.
            'sports.*'  => ['nullable', 'string', 'max:40'],
            // A price per court: {"<courtId>": 500}. Absent = unchanged; a court left out
            // or set to 0/null charges its own rate (or the all-courts price above).
            'courtPrices'   => ['nullable', 'array'],
            'courtPrices.*' => ['nullable', 'numeric', 'min:0'],
        ]);

        // Say no to what the rest of the system can't read, instead of storing it. A day
        // like "Mon-Fri" used to be saved as "Every day" (so it ran on weekends too), and a
        // time like "06:00 AM - 07:00 AM" was stored as typed and then sold nowhere online.
        $time = VenueSlot::normaliseTime($data['time']);
        if ($time === null) {
            return response()->json(['error' => 'Enter the start time, like 6:00 AM.'], 422);
        }
        $dayIn = trim((string) ($data['day'] ?? ''));
        if ($dayIn !== '' && VenueSlot::normaliseDay($dayIn) === VenueSlot::EVERY_DAY
            && ! in_array(strtolower(str_replace([' ', '-'], '', $dayIn)), ['everyday', 'daily', 'all'], true)) {
            return response()->json(['error' => 'Pick one day, or Every day. For Mon–Fri, add the slot to each day or use Generate slots.'], 422);
        }

        // One row per day and start time. A second 6 AM Monday row drew twice on the desk
        // and split bookings between two rows that look identical.
        $day = $dayIn !== '' ? VenueSlot::normaliseDay($dayIn) : null;
        $current = $slotId !== null ? VenueSlot::query()->where('venue_id', $venue->id)->find($slotId) : null;
        $checkDay = $day ?? ($current !== null ? VenueSlot::normaliseDay($current->day) : VenueSlot::EVERY_DAY);
        $clash = VenueSlot::query()->where('venue_id', $venue->id)
            ->when($slotId !== null, fn ($q) => $q->where('id', '!=', $slotId))
            ->get()
            ->first(fn (VenueSlot $s): bool => VenueSlot::normaliseDay($s->day) === $checkDay
                && VenueSlot::startMinutes($s->time) === VenueSlot::startMinutes($time));
        if ($clash !== null) {
            return response()->json(['error' => "There's already a {$time} slot on ".($checkDay === VenueSlot::EVERY_DAY ? 'every day' : $checkDay).'. Edit that one instead.'], 422);
        }

        $attrs = [
            'time'         => $time,
            'is_available' => $data['isOpen'] ?? true,
        ];

        // Both are optional, so an update that omits one must keep what the slot
        // already has — `?? 0` here would quietly wipe a rate the partner set from
        // another screen. On create the column defaults are the right answer:
        // capacity 1, and a null price meaning "charge the venue rate".
        foreach (['price', 'capacity'] as $optional) {
            if (array_key_exists($optional, $data) && $data[$optional] !== null) {
                $attrs[$optional] = $data[$optional];
            }
        }

        // Same rule, but an empty list is a real answer here — "this time runs for
        // every sport" — so only an absent key leaves the slot's sports alone.
        if (array_key_exists('sports', $data) && $data['sports'] !== null) {
            $attrs['sports'] = array_values(array_unique(array_filter(
                array_map(static fn ($s): string => trim((string) $s), $data['sports']),
            )));
        }

        if (array_key_exists('courtPrices', $data) && $data['courtPrices'] !== null) {
            $mine = VenueCourt::query()->where('venue_id', $venue->id)->pluck('id')->map(fn ($id): int => (int) $id)->all();
            $prices = [];
            foreach ($data['courtPrices'] as $courtId => $price) {
                if (! in_array((int) $courtId, $mine, true)) {
                    return response()->json(['error' => 'That court is not at this venue.'], 422);
                }
                if ($price !== null && (float) $price > 0) {
                    $prices[(string) (int) $courtId] = (float) $price;
                }
            }
            $attrs['court_prices'] = $prices === [] ? null : $prices;
        }

        // `day` is NOT NULL — only overwrite it when supplied, so an update that
        // omits it keeps the existing value.
        if ($day !== null) {
            $attrs['day'] = $day;
        }

        if ($slotId !== null) {
            $slot = VenueSlot::query()->where('venue_id', $venue->id)->findOrFail($slotId);
            $slot->update($attrs);
        } else {
            $attrs['day'] = $attrs['day'] ?? 'Every day';
            $attrs['venue_id'] = $venue->id;
            $attrs['sort_order'] = (int) VenueSlot::query()->where('venue_id', $venue->id)->max('sort_order') + 1;
            $slot = VenueSlot::query()->create($attrs);
        }

        // Read back before serialising: on a create that left price and capacity to
        // the column defaults, the in-memory model has neither attribute set and
        // would report capacity 0 for a row the database stores as 1.
        $slot->refresh();

        return response()->json(['status' => 'ok', 'slot' => $this->slotRow($slot)]);
    }

    /** DELETE /api/partner/venues/{id}/slots/{slotId} — remove a slot. */
    /**
     * POST /api/partner/venues/{id}/slots/generate
     * { open: "6:00 AM", close: "11:00 PM", step: 30|60, days: ["Every day"] | ["Monday", …],
     *   price?: number, capacity?: int, mode: "add"|"replace" }
     *
     * Builds every slot between opening and closing in one go ({@see SlotGenerator}).
     */
    public function generateSlots(Request $request, string $id): JsonResponse
    {
        $venue = $this->branch($request, $id);

        $data = $request->validate([
            'open'     => ['required', 'string', 'max:20'],
            'close'    => ['required', 'string', 'max:20'],
            'step'     => ['required', 'integer', 'in:30,60'],
            'days'     => ['nullable', 'array'],
            'days.*'   => ['string', 'max:20'],
            'price'    => ['nullable', 'numeric', 'min:0'],
            'capacity' => ['nullable', 'integer', 'min:1', 'max:50'],
            'mode'     => ['nullable', 'in:add,replace'],
        ]);

        try {
            $result = \App\Support\SlotGenerator::generate(
                $venue,
                $data['open'],
                $data['close'],
                (int) $data['step'],
                array_values($data['days'] ?? []),
                isset($data['price']) ? (float) $data['price'] : null,
                (int) ($data['capacity'] ?? 1),
                $data['mode'] ?? 'add',
            );
        } catch (\InvalidArgumentException $e) {
            return response()->json(['error' => $e->getMessage()], 422);
        }

        $slots = $this->orderedSlots($venue);

        return response()->json([
            'status'  => 'ok',
            'created' => $result['created'],
            'kept'    => $result['kept'],
            'removed' => $result['removed'],
            'step'    => (int) $data['step'],
            'data'    => $slots,
        ]);
    }

    /** GET /api/partner/venues/{id}/hours — the venue's opening hours, day by day. */
    public function venueHours(Request $request, string $id): JsonResponse
    {
        return response()->json($this->hoursPayload($this->branch($request, $id)));
    }

    /**
     * POST /api/partner/venues/{id}/hours — set when the venue is open, day by day.
     *
     * Body: `days` keyed Mon…Sun, each {open, close} in 24-hour "HH:MM" or null for closed;
     * `slot_minutes` 30|60. Open and close the same ("00:00"–"00:00") means open 24 hours; a
     * close earlier than the open runs past midnight. Saving rebuilds the slot template from
     * the hours the same way /control does — times still inside the hours keep their prices.
     */
    public function saveVenueHours(Request $request, string $id): JsonResponse
    {
        $venue = $this->branch($request, $id);

        $time = ['nullable', 'string', 'regex:/^([01]\d|2[0-3]):[0-5]\d$/'];
        $data = $request->validate([
            'days'         => ['required', 'array'],
            'days.*'       => ['nullable', 'array'],
            'days.*.open'  => $time,
            'days.*.close' => $time,
            'slot_minutes' => ['nullable', 'integer', 'in:30,60'],
        ]);

        $map = [];
        foreach (['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'] as $key) {
            $day = $data['days'][$key] ?? null;
            if (is_array($day) && ! empty($day['open']) && ! empty($day['close'])) {
                $map[$key] = ['open' => $day['open'], 'close' => $day['close']];
            }
        }
        if ($map === []) {
            return response()->json(['error' => 'Keep at least one day open. To stop bookings for a day, mark that date closed on the desk.'], 422);
        }

        // One unit: the rebuild deletes the old slot rows before writing the new ones, so
        // a failure part-way must put everything back rather than leave the venue with no
        // slots at all (and nothing on sale).
        \Illuminate\Support\Facades\DB::transaction(function () use ($venue, $map, $data): void {
            $venue->forceFill([
                'hours_json'   => $map,
                'slot_minutes' => (int) ($data['slot_minutes'] ?? $venue->slotLength()),
            ])->save();
            $venue->forceFill(['hours' => $venue->displayHours()])->save();
            $venue->regenerateSlotsFromHours();
        });

        return response()->json(['status' => 'ok'] + $this->hoursPayload($venue->fresh()));
    }

    /** @return array<string, mixed> */
    private function hoursPayload(Venue $venue): array
    {
        $days = [];
        foreach (['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'] as $key) {
            $days[$key] = $venue->hoursForWeekday($key);
        }

        return [
            'set'          => is_array($venue->hours_json) && $venue->hours_json !== [],
            'days'         => $days,
            'slot_minutes' => $venue->slotLength(),
            'display'      => $venue->displayHours(),
            'slots'        => $venue->slots()->count(),
        ];
    }

    public function deleteSlot(Request $request, string $id, string $slotId): JsonResponse
    {
        $venue = $this->branch($request, $id);

        VenueSlot::query()->where('venue_id', $venue->id)->where('id', $slotId)->delete();

        return response()->json(['status' => 'deleted']);
    }

    /**
     * The venue's slot rows as the week reads: Every day first, then Monday → Sunday, each
     * in clock order. sort_order put a 5 AM added today after Sunday 10 PM.
     *
     * @return list<array<string, mixed>>
     */
    private function orderedSlots(Venue $venue): array
    {
        $dayRank = array_flip([VenueSlot::EVERY_DAY, ...VenueSlot::WEEKDAYS]);

        return VenueSlot::query()->where('venue_id', $venue->id)->get()
            ->sortBy(fn (VenueSlot $s): array => [
                $dayRank[VenueSlot::normaliseDay($s->day)] ?? 99,
                VenueSlot::startMinutes($s->time) ?? PHP_INT_MAX,
            ])
            ->map(fn (VenueSlot $s): array => $this->slotRow($s))
            ->values()->all();
    }

    /** @return array<string, mixed> */
    private function slotRow(VenueSlot $s): array
    {
        return [
            'id'       => $s->id,
            'day'      => $s->day,
            'time'     => $s->time,
            'price'    => (float) $s->price,
            'capacity' => (int) $s->capacity,
            // Empty list = runs for every sport the venue offers.
            'sports'   => $s->sportsList(),
            // court id => price this slot charges on that court; courts not listed use
            // `price` above, else their own rate.
            'court_prices' => (object) $s->courtPriceList(),
            'is_open'  => (bool) $s->is_available,
        ];
    }

    /** @return array<string, mixed> */
    private function slotBooking(Booking $x): array
    {
        return VenueDayGrid::booking($x);
    }

    /**
     * GET /api/partner/events/{id}/analytics — per-event performance, mirroring
     * the web host-analytics page (same real booking data, same math).
     */
    public function eventAnalytics(Request $request, string $id): JsonResponse
    {
        $partnerId = $request->user()->effectivePartnerId();
        $event = Event::query()->where('partner_id', $partnerId)->findOrFail($id);

        $paid = fn () => Booking::query()->where('event_id', $event->id)
            ->whereIn(DB::raw('lower(status)'), self::PAID_STATUSES);

        $revenue   = (float) $paid()->sum('total_amount');
        $attendees = (int) $paid()->sum('quantity');
        $orders    = (int) $paid()->count();
        $checkedIn = (int) $paid()->sum('checked_in_count');

        $capacity  = max((int) $event->total_slots, 0);
        $available = max((int) $event->available_slots, 0);
        $sold      = max($capacity - $available, 0);
        $views     = max((int) $event->views, 0);

        // 14-day sales series (revenue + tickets per day), gaps filled with 0.
        // Fourteen LOCAL days: a booking at 1 AM IST belongs to that morning,
        // not to the previous UTC date.
        $start = BusinessClock::now()->startOfDay()->subDays(13);
        $rows = (clone $paid())->where('created_at', '>=', $start->copy()->utc())
            ->get(['total_amount', 'quantity', 'created_at']);
        $byDay = [];
        foreach ($rows as $row) {
            $k = BusinessClock::local($row->created_at)->format('Y-m-d');
            $byDay[$k]['rev'] = ($byDay[$k]['rev'] ?? 0) + (float) $row->total_amount;
            $byDay[$k]['qty'] = ($byDay[$k]['qty'] ?? 0) + (int) $row->quantity;
        }
        $series = [];
        for ($i = 0; $i < 14; $i++) {
            $day = $start->copy()->addDays($i);
            $k = $day->format('Y-m-d');
            $series[] = [
                'label'   => $day->format('d M'),
                'revenue' => round($byDay[$k]['rev'] ?? 0, 2),
                'tickets' => (int) ($byDay[$k]['qty'] ?? 0),
            ];
        }

        // Revenue split by ticket tier.
        $names = $event->ticketTypes()->pluck('name', 'id');
        $byTier = (clone $paid())->groupBy('ticket_type_id')->get([
            'ticket_type_id',
            DB::raw('COUNT(*) as orders'),
            DB::raw('SUM(quantity) as tickets'),
            DB::raw('SUM(total_amount) as revenue'),
        ])->map(fn ($r): array => [
            'name'    => $r->ticket_type_id === null ? 'Untiered' : ($names[$r->ticket_type_id] ?? 'Deleted tier'),
            'orders'  => (int) $r->orders,
            'tickets' => (int) $r->tickets,
            'revenue' => round((float) $r->revenue, 2),
            'pct'     => $revenue > 0 ? (int) round(((float) $r->revenue) / $revenue * 100) : 0,
        ])->values();

        return response()->json([
            'title' => $event->title,
            'stats' => [
                'revenue'         => round($revenue, 2),
                'orders'          => $orders,
                'attendees'       => $attendees,
                'avg_per_attendee' => $attendees > 0 ? round($revenue / $attendees, 2) : 0.0,
                'checked_in'      => $checkedIn,
                'show_up_pct'     => $attendees > 0 ? (int) round($checkedIn / $attendees * 100) : 0,
                'no_shows'        => max($attendees - $checkedIn, 0),
                'fill_pct'        => $capacity > 0 ? (int) round($sold / $capacity * 100) : 0,
                'seats_left'      => $available,
                'views'           => $views,
                'conversion_pct'  => $views > 0 ? round($orders / $views * 100, 2) : 0.0,
            ],
            'sales'    => $series,
            'by_tier'  => $byTier,
        ]);
    }

    /**
     * GET /api/partner/venues/{id}/analytics — per-venue performance, mirroring
     * the web venue-owner analytics page.
     */
    public function venueAnalytics(Request $request, string $id): JsonResponse
    {
        $venue = $this->branch($request, $id);

        $paid = fn () => Booking::query()->where('booking_type', 'venue')
            ->where('venue_id', $venue->id)
            ->whereIn(DB::raw('lower(status)'), self::PAID_STATUSES);

        // Slot money only — the online fees are Haraan's.
        $revenue   = (float) $paid()->sum(DB::raw(Booking::SLOT_VALUE_SQL));
        $bookings  = (int) $paid()->count();
        $checkedIn = (int) $paid()->sum('checked_in_count');

        $slotsOffered   = (int) $venue->slots()->count();
        $weeklyCapacity = (int) $venue->slots()->sum('capacity');
        $bookings30d = (int) Booking::query()->where('booking_type', 'venue')
            ->where('venue_id', $venue->id)
            ->where('created_at', '>=', now()->subDays(30))->count();
        $capacity30d = (int) round($weeklyCapacity * 4.3);
        $utilization = $capacity30d > 0 ? min(100, (int) round($bookings30d / $capacity30d * 100)) : 0;

        $upcoming = (int) Booking::query()->where('booking_type', 'venue')
            ->where('venue_id', $venue->id)
            ->whereIn(DB::raw('lower(status)'), self::PAID_STATUSES)
            ->whereDate('slot_date', '>=', BusinessClock::today())->count();

        $distinctUsers = (int) $paid()->distinct('user_id')->count('user_id');
        $repeatUsers = (int) Booking::query()->where('booking_type', 'venue')
            ->where('venue_id', $venue->id)
            ->whereIn(DB::raw('lower(status)'), self::PAID_STATUSES)
            ->select('user_id')->groupBy('user_id')
            ->havingRaw('COUNT(*) > 1')->get()->count();

        // 14-day bookings series.
        // Fourteen LOCAL days: a booking at 1 AM IST belongs to that morning,
        // not to the previous UTC date.
        $start = BusinessClock::now()->startOfDay()->subDays(13);
        $rows = (clone $paid())->where('created_at', '>=', $start->copy()->utc())
            ->get(['total_amount', 'convenience_fee', 'booking_type', 'created_at']);
        $byDay = [];
        foreach ($rows as $row) {
            $k = BusinessClock::local($row->created_at)->format('Y-m-d');
            $byDay[$k]['rev'] = ($byDay[$k]['rev'] ?? 0) + $row->slotValue();
            $byDay[$k]['cnt'] = ($byDay[$k]['cnt'] ?? 0) + 1;
        }
        $series = [];
        for ($i = 0; $i < 14; $i++) {
            $day = $start->copy()->addDays($i);
            $k = $day->format('Y-m-d');
            $series[] = [
                'label'    => $day->format('d M'),
                'revenue'  => round($byDay[$k]['rev'] ?? 0, 2),
                'bookings' => (int) ($byDay[$k]['cnt'] ?? 0),
            ];
        }

        return response()->json([
            'name'  => $venue->name,
            'stats' => [
                'revenue'         => round($revenue, 2),
                'bookings'        => $bookings,
                'avg_booking'     => $bookings > 0 ? round($revenue / $bookings, 2) : 0.0,
                'utilization_pct' => $utilization,
                'bookings_30d'    => $bookings30d,
                'capacity_30d'    => $capacity30d,
                'upcoming'        => $upcoming,
                'checked_in'      => $checkedIn,
                'show_up_pct'     => $bookings > 0 ? (int) round($checkedIn / $bookings * 100) : 0,
                'repeat_pct'      => $distinctUsers > 0 ? (int) round($repeatUsers / $distinctUsers * 100) : 0,
                'slots_offered'   => $slotsOffered,
                'rating'          => $venue->rating ? round((float) $venue->rating, 1) : null,
                'reviews'         => (int) ($venue->reviews_count ?? 0),
            ],
            'sales' => $series,
        ]);
    }

    /** @return array<string, mixed> */
    private function eventSummary(Event $e): array
    {
        $paid = Booking::query()->where('event_id', $e->id)->where('status', self::PAID);

        return [
            'id'           => $e->id,
            'title'        => $e->title,
            'category'     => $e->category,
            'date'         => optional($e->date)->toDateString() ?? $e->date,
            'time'         => $e->time,
            'status'       => $e->status,
            'total_slots'  => (int) $e->total_slots,
            'seats_left'   => (int) $e->available_slots,
            'tickets_sold' => (int) (clone $paid)->sum('quantity'),
            'revenue'      => round((float) (clone $paid)->sum('total_amount'), 2),
        ];
    }

    /** @return array<string, mixed> */
    private function venueSummary(Venue $v): array
    {
        $paid = Booking::query()->where('venue_id', $v->id)->where('status', self::PAID);

        return [
            'id'       => $v->id,
            'name'     => $v->name,
            'branch'   => $v->branchName(),
            'code'     => $v->branch_code,
            'kind'     => $v->kind ?? 'sports',
            'location' => $v->location ?? null,
            // Same resolver the public venue list uses, so the partner sees the
            // exact photo customers see rather than a second source of truth.
            'image'    => \App\Support\VenuePhoto::url(
                is_array($v->images) ? ($v->images[0] ?? null) : null,
                960,
            ),
            'sports'   => is_array($v->sports) ? array_values(array_filter($v->sports)) : [],
            'bookings' => (clone $paid)->count(),
            'revenue'  => round((float) (clone $paid)->sum(DB::raw(Booking::SLOT_VALUE_SQL)), 2),
            // Haraan's cut, set in /control — the partner reads it, never sets it.
            'commission_percent' => $v->commissionPercent(),
            'commission_label'   => $v->commissionLabel(),
        ];
    }

    /** @return array<string, mixed> */
    private function bookingSummary(Booking $b): array
    {
        return [
            'id'           => $b->id,
            'ticket_code'  => $b->ticket_code,
            'quantity'     => (int) $b->quantity,
            // The slot price only: the online fees and tax are Haraan's and never shown to
            // the partner. amount − amount_paid is still the real balance (fees and tax are
            // always paid online up front).
            'amount'       => $b->slotValue(),
            // > 0 when they chose Pay advance: this much is to be collected at the venue.
            'pay_at_venue' => round((float) ($b->pay_at_venue ?? 0), 2),
            'status'       => $b->status,
            'checked_in'   => (int) $b->checked_in_count,
            'slot_date'    => optional($b->slot_date)->toDateString() ?? $b->slot_date,
            'slot_label'   => $b->slot_label,
            'created_at'   => optional($b->created_at)->toIso8601String(),
            // Who it was for, and how it was taken — a desk feed of identical
            // venue names tells the owner nothing about which booking is which.
            // Guest fields first: an offline row's user_id is the PARTNER.
            'customer'     => $b->isDeskBooking()
                ? ($b->guest_name ?: 'Walk-in')
                : ($b->attendee_name ?: $b->user?->name ?: 'Guest'),
            'channel'      => $b->channel ?? 'online',
            // How to reach them, for the desk's Call / WhatsApp. A desk booking's user is
            // the PARTNER, so its contact is the guest's alone — never the account's,
            // which would put the venue's own number on the customer's line.
            'phone'        => $b->isDeskBooking()
                ? ($b->guest_phone ?: null)
                : ($b->attendee_phone ?: $b->user?->phone ?: null),
            'email'        => $b->isDeskBooking()
                ? null
                : ($b->attendee_email ?: $b->user?->email ?: null),
            'amount_paid'  => $b->partnerPaid(),
            'payment_status' => $b->payment_status,
            // HOW it was taken, not just whether. Reads the last collected row on
            // the ledger; null means no money was ever recorded against this
            // booking, which is a different statement from "unpaid by choice".
            'payment_method' => $b->relationLoaded('payments')
                ? $b->payments->last(fn ($p) => (float) $p->amount > 0)?->method
                : null,
            // Every way the money came in, from the ledger: an advance paid online and
            // the balance in cash is online + cash, not "cash" for the lot.
            'paid_split' => $b->relationLoaded('payments') ? self::paidSplit(collect([$b])) : null,
            // Each payment on its own, when and how it came in: an advance paid online in
            // the morning and the balance in cash that evening are two lines in a feed.
            'payments' => $b->relationLoaded('payments') ? self::partnerPayments($b) : null,
        ];
    }

    /**
     * Money in by how it came, summed off the booking_payments ledger (refund rows are
     * negative, so they net out). `online` is anything through Razorpay — checkout, a
     * desk QR or link — which Haraan pays out later; cash / upi / card is in the till.
     *
     * @param  \Illuminate\Support\Collection<int, Booking>  $bookings  with `payments` loaded
     * @return array{online: float, cash: float, upi: float, card: float}
     */
    private static function paidSplit($bookings): array
    {
        $out = ['online' => 0.0, 'cash' => 0.0, 'upi' => 0.0, 'card' => 0.0];
        foreach ($bookings as $b) {
            foreach (self::partnerPayments($b) as $p) {
                $key = in_array($p['method'], ['cash', 'upi', 'card'], true) ? $p['method'] : 'online';
                $out[$key] += $p['amount'];
            }
        }

        return array_map(fn (float $v): float => round(max($v, 0.0), 2), $out);
    }

    /**
     * A booking's payments as the partner sees them: slot money only. The online fees and
     * tax rode along on the first online payment (₹136 = ₹120 slot advance + ₹16 fee), so
     * they come off the online payments first; a payment that was all fees drops out.
     *
     * @return list<array{method: string, amount: float, at: string|null}>
     */
    private static function partnerPayments(Booking $b): array
    {
        $charges = $b->chargesOnTop();
        $rows = [];
        foreach ($b->payments ?? [] as $p) {
            $amount = (float) $p->amount;
            if ($amount <= 0) {
                continue;
            }
            $rows[] = [
                'method' => strtolower((string) $p->method),
                'amount' => $amount,
                'at'     => optional($p->collected_at ?? $p->created_at)->toIso8601String(),
            ];
        }

        // Online payments carry the fees first. Whatever is left (an online hold settled
        // in full at the desk, fee and all) comes off the desk payments, so the split
        // always adds up to Booking::partnerPaid() — the "collected" figure.
        foreach ([false, true] as $deskPass) {
            foreach ($rows as $i => $r) {
                if ($charges <= 0) {
                    break 2;
                }
                if (in_array($r['method'], Booking::DESK_PAYMENT_METHODS, true) !== $deskPass) {
                    continue;
                }
                $take = min($charges, $r['amount']);
                $rows[$i]['amount'] -= $take;
                $charges -= $take;
            }
        }

        $out = [];
        foreach ($rows as $r) {
            if ($r['amount'] <= 0.004) {
                continue;
            }
            $r['amount'] = round($r['amount'], 2);
            $out[] = $r;
        }

        return $out;
    }
}
