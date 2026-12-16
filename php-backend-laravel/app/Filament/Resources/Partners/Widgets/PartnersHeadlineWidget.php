<?php

declare(strict_types=1);

namespace App\Filament\Resources\Partners\Widgets;

use App\Filament\Resources\Partners\PartnerResource;
use App\Models\User;
use App\Support\PartnerLane;
use Filament\Widgets\Widget;
use Illuminate\Database\Eloquent\Builder;

/**
 * One line of linked figures above the partner list (owners only, not desk staff),
 * replacing three boxed tiles. Setup gaps — nothing listed, no payout account, no
 * manager — appear only when there are some, in red, as links to those partners.
 */
class PartnersHeadlineWidget extends Widget
{
    use \App\Filament\Concerns\RefreshesOnContentUpdate;

    protected int|string|array $columnSpan = 'full';

    protected static bool $isLazy = false;

    protected string $view = 'filament.headline-figures';

    /** @return array<string,mixed> */
    protected function getViewData(): array
    {
        $owners = fn (): Builder => User::query()->where('role', 'PARTNER')->whereNull('parent_partner_id');
        $url = fn (string $filter, string $value): string => PartnerResource::getUrl('index', [
            'tableFilters' => [$filter => ['value' => $value]],
        ]);

        $total = $owners()->count();
        $items = [[(string) str('partner')->plural($total), $total, PartnerResource::getUrl('index'), false]];
        foreach (PartnerLane::TYPE_LABELS as $type => $label) {
            $n = $owners()->whereRaw('lower(partner_type) = ?', [$type])->count();
            if ($n > 0) {
                $items[] = [(string) str(strtolower($label))->plural($n), $n, $url('partner_type', $type), false];
            }
        }

        $gaps = [
            'nothing_listed' => ['with nothing listed', $owners()->whereDoesntHave('venues')->whereDoesntHave('events')->count()],
            'no_payout' => ['without a payout account', $owners()->whereDoesntHave('payoutAccount')->count()],
            'unverified' => ['payout account not verified', $owners()->whereHas('payoutAccount', fn ($q) => $q->whereNull('verified_at'))->count()],
            'no_manager' => ['without a Haraan manager', $owners()->whereDoesntHave('partnerManager', fn ($q) => $q->whereNotNull('manager_id'))->count()],
        ];
        foreach ($gaps as $key => [$label, $n]) {
            if ($n > 0) {
                $items[] = [$label, $n, $url('setup', $key), true];
            }
        }
        $blocked = $owners()->whereRaw('upper(status) in (?, ?)', ['SUSPENDED', 'BANNED'])->count();
        if ($blocked > 0) {
            $items[] = ['suspended or closed', $blocked, $url('status', 'suspended'), true];
        }

        return ['items' => $items];
    }
}
