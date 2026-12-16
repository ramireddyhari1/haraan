<?php

declare(strict_types=1);

namespace App\Filament\Resources\AppUsers\Widgets;

use App\Filament\Resources\AppUsers\AppUserResource;
use App\Models\User;
use Filament\Widgets\Widget;
use Illuminate\Support\Facades\Cache;

/**
 * One line of figures above the user list, each one a link that filters the list to
 * those people. Replaces four boxed KPI tiles with icons, a sparkline and copy like
 * "a welcome nudge candidate". Figures that are zero and not worth a look are left out.
 */
class AppUsersHeadlineWidget extends Widget
{
    use \App\Filament\Concerns\RefreshesOnContentUpdate;

    protected int|string|array $columnSpan = 'full';

    /** One cheap block — no "Loading…" placeholder box first. */
    protected static bool $isLazy = false;

    protected string $view = 'filament.app-users.headline';

    public const CACHE_KEY = 'admin:app_users_headline:v1';

    #[\Livewire\Attributes\On('haraan-content-updated')]
    public function refreshOnContentUpdate(): void
    {
        Cache::forget(self::CACHE_KEY);
    }

    /** @return array<string,mixed> */
    protected function getViewData(): array
    {
        $d = Cache::remember(self::CACHE_KEY, 60, function (): array {
            $people = fn () => User::query()->where(fn ($q) => $q->whereNull('role')
                ->orWhereNotIn('role', AppUserResource::NON_USER_ROLES));
            $now = now();

            return [
                'total' => $people()->count(),
                'online' => $people()->where('last_seen_at', '>=', $now->copy()->subMinutes(5))->count(),
                'week' => $people()->where('last_seen_at', '>=', $now->copy()->subDays(7))->count(),
                'new' => $people()->where('created_at', '>=', $now->copy()->subDays(6)->startOfDay())->count(),
                'never' => $people()->whereNull('last_seen_at')->count(),
                'blocked' => $people()->whereIn('status', ['SUSPENDED', 'BANNED'])->count(),
                'reported' => $people()->whereHas('receivedPlayerReports', fn ($q) => $q->where('status', 'open'))->count(),
            ];
        });

        $url = fn (string $filter, string $value): string => AppUserResource::getUrl('index', [
            'tableFilters' => [$filter => ['value' => $value]],
        ]);

        $items = [
            ['users', $d['total'], AppUserResource::getUrl('index'), false],
            ['online now', $d['online'], $url('activity', 'online'), false],
            ['active this week', $d['week'], $url('activity', 'week'), false],
            ['joined this week', $d['new'], $url('joined', 'week'), false],
            ['never opened the app', $d['never'], $url('activity', 'never'), false],
        ];
        if ($d['blocked'] > 0) {
            $items[] = ['suspended or banned', $d['blocked'], $url('status', 'SUSPENDED'), true];
        }
        if ($d['reported'] > 0) {
            $items[] = ['with open reports', $d['reported'], $url('cohort', 'open_reports'), true];
        }

        return ['items' => $items];
    }
}
