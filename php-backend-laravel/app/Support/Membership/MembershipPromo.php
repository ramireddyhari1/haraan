<?php

declare(strict_types=1);

namespace App\Support\Membership;

use App\Models\MemberPlan;
use App\Models\User;
use App\Services\Membership\MemberEntitlements;
use App\Services\Membership\MembershipPresenter;

/**
 * The membership banner at the top of the app's Actionboard, as /api/config sends it.
 * Set up in /control → Finance → Membership settings → Actionboard banner.
 *
 *  - Free plan  → `join`: the plan the admin picked (Pro by default), at its monthly price.
 *  - Paid plan  → `upgrade`: the next plan up (Pro → Hero), with exactly the benefits it adds
 *                 over the member's plan, compared line by line from the catalogue.
 *  - Top plan   → nothing.
 *
 * Null — and the app draws nothing — whenever the matching switch is off or the plan on offer has
 * no price on sale. A free-plan account that is ad-free anyway (an override) gets no join banner.
 */
final class MembershipPromo
{
    /** @return array<string, mixed>|null */
    public static function appConfig(?User $viewer): ?array
    {
        $entitlements = app(MemberEntitlements::class);
        $current = $entitlements->for($viewer)->plan;

        $catalogue = collect(app(MembershipPresenter::class)->catalogue($viewer)['plans']);
        $plans = $catalogue->filter(fn (array $p) => $p['prices'] !== []);

        if ($current->rank <= 0) {
            if (! MembershipSettings::promoEnabled() || $entitlements->allows($viewer, MemberFeature::ADS_HIDDEN)) {
                return null;
            }
            // Every paid plan on sale, the admin's pick first.
            $paid = $plans->filter(fn (array $p) => $p['rank'] > 0)
                ->sortBy(fn (array $p) => [$p['code'] === MembershipSettings::promoPlanCode() ? 0 : 1, $p['rank']])
                ->values();
            if ($paid->isEmpty()) {
                return null;
            }

            // What the lead plan adds over the free plan, so the offer can be stated in its own
            // figures ("AI delivery reviews · Unlimited"), not just a slogan.
            $free = $catalogue->firstWhere('code', $current->code);
            $gains = self::extras($paid->first()['features'], $free['features'] ?? []);

            return self::shape('join', $paid->first(), null, $gains, [
                'title' => MembershipSettings::text('promo_title'),
                'body' => MembershipSettings::text('promo_body'),
                'cta' => MembershipSettings::text('promo_cta'),
            ], $paid->all());
        }

        if (! MembershipSettings::upgradeEnabled()) {
            return null;
        }
        // The next plan up that is actually on sale.
        $target = $plans->filter(fn (array $p) => $p['rank'] > $current->rank)->sortBy('rank')->first();
        if ($target === null) {
            return null;
        }
        $mine = $catalogue->firstWhere('code', $current->code);
        $extras = self::extras($target['features'], $mine['features'] ?? []);
        if ($extras === []) {
            return null; // nothing to sell them
        }

        return self::shape('upgrade', $target, $current, $extras, [
            'title' => MembershipSettings::text('upgrade_title'),
            'body' => MembershipSettings::text('upgrade_body'),
            'cta' => MembershipSettings::text('upgrade_cta'),
        ]);
    }

    /**
     * What [$target] gives that [$mine] doesn't: features [$mine] lacks, and higher limits
     * (a bigger number, or unlimited where [$mine] has a number). Server order is kept.
     *
     * @param  list<array<string, mixed>>  $target
     * @param  list<array<string, mixed>>  $mine
     * @return list<array<string, mixed>>
     */
    public static function extras(array $target, array $mine): array
    {
        $have = collect($mine)->keyBy('key');
        $out = [];
        foreach ($target as $f) {
            if (! $f['enabled']) {
                continue;
            }
            $m = $have->get($f['key']);
            $better = $m === null || ! $m['enabled']
                || ($f['unlimited'] && ! $m['unlimited'])
                || (! $f['unlimited'] && ! $m['unlimited'] && $f['limit'] !== null && $m['limit'] !== null && $f['limit'] > $m['limit']);
            if ($better) {
                $out[] = [
                    'key' => $f['key'], 'name' => $f['name'], 'type' => $f['type'], 'unit' => $f['unit'],
                    'image_url' => $f['image_url'] ?? null,
                    'enabled' => true, 'limit' => $f['limit'], 'unlimited' => $f['unlimited'],
                ];
            }
        }

        return $out;
    }

    /**
     * @param  array<string, mixed>  $target
     * @param  list<array<string, mixed>>  $extras
     * @param  array{title: string, body: string, cta: string}  $copy
     * @param  list<array<string, mixed>>|null  $choices  every plan offered (join); just the target otherwise
     * @return array<string, mixed>
     */
    private static function shape(string $kind, array $target, ?MemberPlan $current, array $extras, array $copy, ?array $choices = null): array
    {
        // Lead with the monthly price: the smallest amount someone can actually pay.
        $monthly = fn (array $plan): array => collect($plan['prices'])->firstWhere('interval', 'month') ?? $plan['prices'][0];
        $price = $monthly($target);
        $choices ??= [$target];
        $names = collect($choices)->pluck('name');
        $plansText = $names->count() > 1 ? $names->slice(0, -1)->implode(', ').' or '.$names->last() : (string) $names->first();
        $fill = fn (string $s): string => str_replace([':plans', ':plan', ':current'], [$plansText, $target['name'], $current?->name ?? ''], $s);

        return [
            'kind' => $kind,
            'plan_code' => $target['code'],
            'plan_name' => $target['name'],
            'current_plan_name' => $current?->name,
            'title' => $fill($copy['title']),
            'body' => $fill($copy['body']),
            'cta' => $fill($copy['cta']),
            'price_paise' => (int) $price['amount_paise'],
            'interval' => $price['interval'],
            'extras' => $extras,
            'plans' => collect($choices)->map(fn (array $p) => [
                'code' => $p['code'],
                'name' => $p['name'],
                'price_paise' => (int) $monthly($p)['amount_paise'],
                'interval' => $monthly($p)['interval'],
            ])->values()->all(),
            'snooze_days' => MembershipSettings::int('promo_snooze_days'),
            // The full-screen poster on opening the Actionboard. No uploaded poster → the app
            // draws its own from the plan cards.
            'poster_url' => MembershipSettings::posterUrl($kind === 'upgrade' ? 'upgrade_poster' : 'promo_poster'),
            'interstitial' => MembershipSettings::interstitialEnabled() ? [
                'every_days' => MembershipSettings::int('interstitial_every_days'),
                'auto_close_seconds' => MembershipSettings::int('interstitial_seconds'),
            ] : null,
        ];
    }

    /**
     * Paid plans an admin can advertise, for the /control picker.
     *
     * @return array<string, string>
     */
    public static function planOptions(): array
    {
        return MemberPlan::query()->where('is_active', true)->where('rank', '>', 0)->orderBy('rank')->pluck('name', 'code')->all();
    }
}
