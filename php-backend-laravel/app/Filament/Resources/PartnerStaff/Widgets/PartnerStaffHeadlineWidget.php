<?php

declare(strict_types=1);

namespace App\Filament\Resources\PartnerStaff\Widgets;

use App\Filament\Resources\PartnerStaff\PartnerStaffResource;
use App\Models\User;
use Filament\Widgets\Widget;
use Illuminate\Database\Eloquent\Builder;

/** One line of linked figures above /control → Partner staff. */
class PartnerStaffHeadlineWidget extends Widget
{
    protected int|string|array $columnSpan = 'full';

    protected static bool $isLazy = false;

    protected string $view = 'filament.headline-figures';

    /** @return array<string,mixed> */
    protected function getViewData(): array
    {
        $staff = fn (): Builder => User::query()->whereNotNull('parent_partner_id')->currentTeam();
        $url = fn (string $value): string => PartnerStaffResource::getUrl('index', ['tableFilters' => ['state' => ['value' => $value]]]);

        $total = $staff()->count();
        $partners = $staff()->distinct()->count('parent_partner_id');
        $items = [[(string) str('staff login')->plural($total), $total, PartnerStaffResource::getUrl('index'), false]];
        if ($partners > 0) {
            $items[] = ['across '.str('partner')->plural($partners), $partners, \App\Filament\Resources\Partners\PartnerResource::getUrl('index'), false];
        }
        $never = $staff()->whereNull('last_seen_at')->count();
        if ($never > 0) {
            $items[] = ['never signed in', $never, $url('never'), true];
        }
        $blocked = $staff()->whereRaw('upper(status) in (?, ?)', ['SUSPENDED', 'BANNED'])->count();
        if ($blocked > 0) {
            $items[] = ['suspended or closed', $blocked, $url('blocked'), true];
        }

        return ['items' => $items];
    }
}
