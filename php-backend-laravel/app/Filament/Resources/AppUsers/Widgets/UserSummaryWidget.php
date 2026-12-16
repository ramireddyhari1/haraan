<?php

declare(strict_types=1);

namespace App\Filament\Resources\AppUsers\Widgets;

use App\Filament\Resources\AppUsers\Actions\UserActions;
use App\Filament\Resources\AppUsers\AppUserResource;
use App\Models\DeviceToken;
use App\Models\FeedRestriction;
use App\Models\ReputationEvent;
use App\Models\User;
use Filament\Widgets\Widget;
use Illuminate\Support\Facades\DB;

/**
 * The top of a player's page: one ruled block of plain facts, replacing twelve boxed
 * tiles ("Verified Citizen", "Critical Sybil Risk", "100% booking fulfillment rate")
 * that dressed every account up the same way whether anything was there or not.
 *
 * Three columns — money, play, and what needs a person. A line only appears when it
 * has something to say; the last column says "Nothing open" rather than listing zeros.
 */
class UserSummaryWidget extends Widget
{
    public ?User $record = null;

    protected int|string|array $columnSpan = 'full';

    /** One cheap block — no "Loading…" placeholder box first. */
    protected static bool $isLazy = false;

    protected string $view = 'filament.summary-ledger';

    private const PAID = ['confirmed', 'paid', 'completed', 'checked_in'];

    private const LOST = ['cancelled', 'canceled', 'refunded', 'failed'];

    /** @return array<string,mixed> */
    protected function getViewData(): array
    {
        $u = $this->record;
        if ($u === null) {
            return ['columns' => [], 'attention' => []];
        }
        if ($u->last_kpi_calculated_at === null) {
            $u->recalculateKpiMetrics();
        }

        // Money
        $paid = (int) $u->bookings()->whereIn(DB::raw('lower(status)'), self::PAID)->count();
        $lost = (int) $u->bookings()->whereIn(DB::raw('lower(status)'), self::LOST)->count();
        $sub = UserActions::membership($u);
        $money = [
            ['Spent', '₹'.number_format((float) $u->lifetime_spend), $paid > 0 ? $paid.' paid '.str('booking')->plural($paid) : 'No paid bookings'],
        ];
        if ($lost > 0) {
            $money[] = ['Cancelled or refunded', (string) $lost, null];
        }
        $money[] = ['Membership', $sub?->plan?->name ?? 'Free plan', $sub === null ? null : (
            $sub->provider === \App\Models\MemberSubscription::PROVIDER_ADMIN
                ? 'Given free'.($sub->current_period_end ? ' · ends '.$sub->current_period_end->format('j M Y') : ' · no end date')
                : ($sub->current_period_end ? 'Paid · renews '.$sub->current_period_end->format('j M Y') : 'Paid')
        )];

        // Play
        $play = [];
        if (filled($u->player_id)) {
            $play[] = ['Matches', number_format((int) $u->matches_played_count), null];
            $play[] = ['XP', number_format((int) $u->ranked_xp).' ranked', number_format((int) $u->casual_xp).' casual'];
            $penalties = (int) ReputationEvent::query()->where('player_id', $u->player_id)->count();
            $play[] = ['Trust', (int) $u->trust_score.' / 100', $penalties > 0 ? $penalties.' '.str('penalty')->plural($penalties) : null];
            if ((int) $u->career_runs > 0 || (int) $u->career_wickets > 0) {
                $play[] = ['Cricket', number_format((int) $u->career_runs).' runs', number_format((int) $u->career_wickets).' wickets'];
            }
        } else {
            $play[] = ['Matches', 'Not set up as a player', null];
        }

        // Needs a person — only what is true right now.
        $attention = [];
        if (! $u->isAccountActive()) {
            $what = strtoupper((string) $u->status) === 'BANNED' ? 'Banned' : 'Suspended';
            $when = $u->suspended_until ? ' until '.$u->suspended_until->format('j M Y, g:i A') : '';
            $attention[] = ['danger', $what.$when, $u->suspension_reason, null];
        }
        $reports = UserActions::openReports($u);
        if ($reports > 0) {
            $attention[] = ['warn', $reports.' open '.str('report')->plural($reports).' about them', null,
                route('filament.control.resources.player-reports.index', ['tableFilters' => ['reported_id' => ['value' => $u->id]]])];
        }
        $limits = FeedRestriction::query()->active()->where('user_id', $u->id)->get();
        if ($limits->isNotEmpty()) {
            $attention[] = ['warn', 'Posting limited: '.$limits->map(fn ($r) => strtolower(FeedRestriction::TYPES[$r->type] ?? $r->type))->unique()->implode(', '),
                $limits->first()->until ? 'until '.$limits->max('until')->format('j M Y') : 'until lifted', null];
        }
        $openChats = (int) $u->supportThreads()->whereIn('status', ['open', 'pending'])->count();
        if ($openChats > 0) {
            $attention[] = ['warn', $openChats.' support '.str('chat')->plural($openChats).' waiting', null,
                route('filament.control.resources.support-threads.index', ['tableFilters' => ['user_id' => ['value' => $u->id]]])];
        }
        if (filled($u->phone)) {
            $samePhone = (int) User::query()->where('phone', $u->phone)->whereKeyNot($u->id)->count();
            if ($samePhone > 0) {
                $attention[] = ['warn', 'Same phone as '.$samePhone.' other '.str('account')->plural($samePhone), 'Possibly a duplicate — Account → Merge.',
                    AppUserResource::getUrl('index', ['tableSearch' => $u->phone])];
            }
        }
        $tokens = $u->deviceTokens()->pluck('token')->filter()->all();
        if ($tokens !== []) {
            $sameDevice = (int) DeviceToken::query()->whereIn('token', $tokens)->where('user_id', '!=', $u->id)->distinct()->count('user_id');
            if ($sameDevice > 0) {
                $attention[] = ['warn', 'Phone handset shared with '.$sameDevice.' other '.str('account')->plural($sameDevice), null, null];
            }
        }

        return ['columns' => [['Money', $money], ['Play', $play]], 'attention' => $attention];
    }
}
