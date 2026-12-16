<?php

declare(strict_types=1);

namespace App\Filament\Resources\Partners\Widgets;

use App\Models\Booking;
use App\Models\PartnerSubscription;
use App\Models\User;
use App\Services\PartnerSettlement;
use Filament\Widgets\Widget;
use Illuminate\Support\Facades\DB;

/**
 * The top of a partner's page: one ruled block — money, what they run, and what needs a
 * person — in place of six boxed tiles that filled every partner with the same shapes
 * ("Customers reached", "Avg ₹0 per order") whether or not anything was there.
 * Money uses {@see PartnerSettlement}, the same maths as payouts.
 */
class PartnerSummaryWidget extends Widget
{
    public ?User $record = null;

    protected int|string|array $columnSpan = 'full';

    protected static bool $isLazy = false;

    protected string $view = 'filament.summary-ledger';

    private const PAID = ['confirmed', 'paid', 'completed', 'checked_in'];

    /** @return array<string,mixed> */
    protected function getViewData(): array
    {
        $p = $this->record;
        if ($p === null) {
            return ['columns' => [], 'attention' => []];
        }
        if ($p->parent_partner_id !== null) {
            return $this->deskStaffView($p);
        }

        $s = app(PartnerSettlement::class);
        $inr = fn (float $v): string => PartnerSettlement::inr($v);
        $sum = $s->summary($p->id);
        $net = $s->netFigures($p->id);
        $month = (float) $s->bookings($p->id)->whereIn(DB::raw('lower(status)'), self::PAID)
            ->where('created_at', '>=', now()->startOfMonth())->sum('total_amount');
        $paidCount = (int) $s->bookings($p->id)->whereIn(DB::raw('lower(status)'), self::PAID)->count();
        $acct = $p->payoutAccount;

        $money = [
            ['Earned', $inr($sum['collected']), $paidCount.' paid '.str('booking')->plural($paidCount)],
            ['This month', $inr($month), now()->format('F')],
            ['Owed now', $inr($sum['available']), match (true) {
                $acct === null => 'no payout account',
                $acct->verified_at === null => 'payout account not verified',
                default => 'to '.$acct->summaryLine(),
            }],
            ['Paid out', $inr($net['paidOut']), $sum['inFlight'] > 0 ? $inr($sum['inFlight']).' on the way' : null],
        ];

        $venues = (int) $p->venues()->count();
        $liveVenues = (int) $p->venues()->where('is_active', true)->count();
        $events = (int) $p->events()->count();
        $liveEvents = (int) $p->events()->whereRaw("lower(status) = 'published'")->count();
        $desk = (int) $p->deskStaff()->count();
        $plan = PartnerSubscription::query()->with('plan')->where('partner_id', $p->id)->latest('id')->get()
            ->first(fn (PartnerSubscription $sub) => $sub->isLive());

        $runs = [];
        if ($venues > 0) {
            $runs[] = ['Venues', $liveVenues.' of '.$venues.' open', null];
        }
        if ($events > 0) {
            $runs[] = ['Events', $liveEvents.' of '.$events.' live', null];
        }
        if ($runs === []) {
            $runs[] = ['Listings', 'Nothing listed yet', null];
        }
        $runs[] = ['Desk staff', $desk > 0 ? (string) $desk : 'None', null];
        $runs[] = ['Plan', $plan?->plan?->name ?? 'Free', $plan?->current_period_end ? 'until '.$plan->current_period_end->format('j M Y') : null];
        $runs[] = ['Haraan manager', $p->partnerManager?->manager?->name ?? 'Nobody', null];

        $attention = [];
        if (! $p->isAccountActive()) {
            $what = strtoupper((string) $p->status) === 'BANNED' ? 'Closed' : 'Suspended';
            $attention[] = ['danger', $what.($p->suspended_until ? ' until '.$p->suspended_until->format('j M Y, g:i A') : ''), $p->suspension_reason, null];
        }
        if ($venues === 0 && $events === 0) {
            $attention[] = ['warn', 'Has nothing listed', 'They can’t earn until a venue or event is added.', null];
        }
        $acctUrl = route('filament.control.finance.resources.partner-payout-accounts.index', ['tableSearch' => (string) $p->name]);
        if ($acct === null) {
            $attention[] = ['warn', 'No payout account', $sum['available'] > 0 ? $inr($sum['available']).' is waiting to be paid.' : null, $acctUrl];
        } elseif ($acct->verified_at === null) {
            $attention[] = ['warn', 'Payout account not verified', null, $acctUrl];
        } elseif ($acct->hasPendingChange()) {
            $attention[] = ['warn', 'Asked to change their payout account', $acct->pending_at ? 'on '.$acct->pending_at->format('j M') : null, $acctUrl];
        }
        $chats = (int) $p->supportThreads()->whereIn('status', ['open', 'pending'])->count();
        if ($chats > 0) {
            $attention[] = ['warn', $chats.' support '.str('chat')->plural($chats).' waiting', null,
                route('filament.control.resources.support-threads.index', ['tableFilters' => ['user_id' => ['value' => $p->id]]])];
        }
        $refunds = (int) $s->bookings($p->id)->whereIn(DB::raw('lower(status)'), ['refunded'])
            ->where('updated_at', '>=', now()->subDays(30))->count();
        if ($refunds >= 3) {
            $attention[] = ['warn', $refunds.' refunds in the last 30 days', null, null];
        }

        return ['columns' => [['Money', $money], ['Runs', $runs]], 'attention' => $attention];
    }

    /** @return array<string,mixed> */
    private function deskStaffView(User $p): array
    {
        $owner = $p->parentPartner;
        $attention = [];
        if (! $p->isAccountActive()) {
            $attention[] = ['danger', 'Suspended', $p->suspension_reason, null];
        }

        return [
            'columns' => [['Desk staff', [
                ['Works for', $owner?->name ?? '—', null],
                ['Last opened', $p->last_seen_at?->diffForHumans() ?? 'Never', null],
            ]]],
            'attention' => $attention,
        ];
    }
}
