<?php

declare(strict_types=1);

namespace App\Support\Membership;

use App\Models\AppSetting;

/**
 * Every tunable membership number and piece of copy, editable by an admin in /control
 * (Finance → Membership settings). A value saved there wins; the config/env value is only the
 * fallback for a key nobody has set, so a fresh deploy behaves exactly as configured.
 *
 * Stored in app_settings under the `membership` group, which AppSetting caches as one snapshot.
 */
final class MembershipSettings
{
    public const GROUP = 'membership';

    /**
     * Numeric settings: [config path, fallback, min, max, label, help].
     *
     * @var array<string, array{0: string, 1: int, 2: int, 3: int, 4: string, 5: string}>
     */
    public const NUMBERS = [
        'checkout_ttl_minutes' => ['membership.checkout_ttl_minutes', 30, 5, 240, 'Checkout expires after (minutes)', 'An unpaid checkout is abandoned after this long.'],
        'grace_hours' => ['membership.grace_hours', 48, 0, 336, 'Renewal grace period (hours)', 'How long a plan keeps working past its period end while a renewal is being confirmed.'],
        'total_count_month' => ['membership.total_count.month', 120, 1, 600, 'Monthly: billing cycles per subscription', 'Razorpay completes the subscription after this many charges; the member then subscribes again.'],
        'total_count_quarter' => ['membership.total_count.quarter', 40, 1, 200, '3 months: billing cycles per subscription', ''],
        'total_count_half_year' => ['membership.total_count.half_year', 20, 1, 100, '6 months: billing cycles per subscription', ''],
        'total_count_year' => ['membership.total_count.year', 10, 1, 50, 'Yearly: billing cycles per subscription', ''],
        'early_access_max_hours' => ['membership.early_access_max_hours', 72, 0, 720, 'Early ticket access: most hours allowed', 'Caps any plan’s early-access hours, including a plan set to unlimited.'],
        'priority_booking_max_days' => ['membership.priority_booking_max_days', 30, 0, 365, 'Priority venue booking: most extra days allowed', 'Caps any plan’s extra booking days, including a plan set to unlimited.'],
        'venue_booking_window_days' => ['venues.booking_window_days', 60, 1, 365, 'Default venue booking window (days ahead)', 'For venues that haven’t set their own window. Members’ priority days are added on top.'],
        'insight_sport_cooldown_days' => ['membership.insight_sport_cooldown_days', 7, 0, 90, 'Advanced insights: days before a chosen sport can be swapped', '0 turns the cooldown off.'],
        'promo_snooze_days' => ['membership.promo_snooze_days', 3, 1, 60, 'Actionboard banner: hide for (days) after it is closed', 'Someone who closes the banner does not see it again for this long.'],
        'interstitial_every_days' => ['membership.interstitial_every_days', 1, 0, 30, 'Full-screen poster: show at most once every (days)', 'Per person. 0 = every time they open the Actionboard; 1 = the first time each day.'],
        'interstitial_seconds' => ['membership.interstitial_seconds', 8, 0, 30, 'Full-screen poster: closes itself after (seconds)', 'The button fills up as a timer. 0 = stays until they tap.'],
        'device_idle_days' => ['membership.device_idle_days', 30, 1, 365, 'Free a device slot after (days unused)', 'A phone or browser nobody has opened for this long stops counting toward the limit and has to sign in again.'],
    ];

    /**
     * Copy settings: [fallback, max length, label, help].
     *
     * @var array<string, array{0: string, 1: int, 2: string, 3: string}>
     */
    public const TEXTS = [
        'web_headline' => ['Membership', 60, 'Website page headline', 'The title on haraan.app/membership.'],
        'web_lede' => ['Pro and Hero, across Events, Pulse and Actionboard.', 160, 'Website page intro', 'One line under the headline.'],
        'app_store_note' => ['Plans can’t be bought in the app.', 160, 'App note when in-app checkout is off', 'Shown on the app’s Membership screen instead of a buy button.'],
        'promo_title' => ['Go further with :plans', 60, 'Actionboard banner (free plan): headline', ':plans becomes the plans on sale, e.g. “Go further with Pro or Hero”; :plan is just the first one.'],
        'promo_body' => ['AI delivery reviews, advanced insights and no ads.', 120, 'Actionboard banner (free plan): line under the headline', 'Keep it to what the plans really include.'],
        'promo_cta' => ['Get :plan', 20, 'Actionboard banner (free plan): button', 'Opens the Membership screen. :plan becomes the plan shown first, e.g. “Get Hero”.'],
        'upgrade_title' => ['Upgrade to :plan', 60, 'Upgrade banner (paid plan): headline', ':plan becomes the next plan up, e.g. “Upgrade to Hero”.'],
        'upgrade_body' => ['Everything in :current, plus', 80, 'Upgrade banner: line above the extra benefits', ':current becomes the member’s plan. The extra benefits are listed under it automatically.'],
        'upgrade_cta' => ['Upgrade to :plan', 24, 'Upgrade banner: button', 'Opens the Membership screen.'],
        'device_limit_title' => ['You’re signed in on too many devices', 80, 'Device limit screen: headline', 'Shown on a phone or browser that signs in past the plan’s limit.'],
        'device_limit_body' => ['Your plan lets you stay signed in on :limit at a time. Sign out of one to keep going here.', 200, 'Device limit screen: message', ':limit becomes “1 device” or “3 devices”.'],
    ];

    /** Whether the membership banner shows at the top of the app's Actionboard. On by default. */
    public const PROMO_ENABLED_KEY = 'promo_enabled';

    /** Which plan the Actionboard banner advertises (a plan code). */
    public const PROMO_PLAN_KEY = 'promo_plan';

    public static function promoEnabled(): bool
    {
        $stored = AppSetting::get(self::storageKey(self::PROMO_ENABLED_KEY));

        return $stored === null || $stored === '' ? true : $stored === '1';
    }

    /** Whether the full-screen poster shows when someone opens the Actionboard. On by default. */
    public const INTERSTITIAL_ENABLED_KEY = 'interstitial_enabled';

    /** Uploaded posters (paths on the public disk): one for free users, one for the upgrade offer. */
    public const POSTER_KEYS = ['promo_poster', 'upgrade_poster'];

    public static function interstitialEnabled(): bool
    {
        $stored = AppSetting::get(self::storageKey(self::INTERSTITIAL_ENABLED_KEY));

        return $stored === null || $stored === '' ? true : $stored === '1';
    }

    public static function posterPath(string $key): ?string
    {
        $stored = trim((string) AppSetting::get(self::storageKey($key)));

        return $stored !== '' ? $stored : null;
    }

    public static function posterUrl(string $key): ?string
    {
        $path = self::posterPath($key);

        return $path !== null ? \Illuminate\Support\Facades\Storage::disk('public')->url($path) : null;
    }

    /** Whether paid members see the upgrade banner (e.g. Pro → Hero). On by default. */
    public const UPGRADE_ENABLED_KEY = 'upgrade_enabled';

    public static function upgradeEnabled(): bool
    {
        $stored = AppSetting::get(self::storageKey(self::UPGRADE_ENABLED_KEY));

        return $stored === null || $stored === '' ? true : $stored === '1';
    }

    public static function promoPlanCode(): string
    {
        $stored = trim((string) AppSetting::get(self::storageKey(self::PROMO_PLAN_KEY)));

        return $stored !== '' ? $stored : 'hero';
    }

    /** Feature flag (Platform → Feature flags) that lets the app sell plans itself. Off by default. */
    public const IN_APP_CHECKOUT_FLAG = 'membership_in_app_checkout';

    /** Whether the per-plan device limit is enforced. Devices are recorded either way. */
    public const DEVICE_LIMITS_KEY = 'device_limits_enabled';

    public static function deviceLimitsEnforced(): bool
    {
        $stored = AppSetting::get(self::storageKey(self::DEVICE_LIMITS_KEY));

        return $stored === null || $stored === '' ? (bool) config('membership.device_limits_enabled', true) : $stored === '1';
    }

    public static function int(string $key): int
    {
        [$path, $fallback, $min, $max] = self::NUMBERS[$key] ?? throw new \InvalidArgumentException("Unknown membership setting [{$key}].");

        $stored = AppSetting::get(self::storageKey($key));
        $value = $stored !== null && $stored !== '' && is_numeric($stored) ? (int) $stored : (int) config($path, $fallback);

        return max($min, min($max, $value));
    }

    public static function text(string $key): string
    {
        [$fallback] = self::TEXTS[$key] ?? throw new \InvalidArgumentException("Unknown membership setting [{$key}].");
        $stored = trim((string) AppSetting::get(self::storageKey($key)));

        return $stored !== '' ? $stored : $fallback;
    }

    /** Billing cycles for a price interval. */
    public static function totalCount(string $interval): int
    {
        return isset(self::NUMBERS['total_count_'.$interval]) ? self::int('total_count_'.$interval) : 12;
    }

    public static function storageKey(string $key): string
    {
        return self::GROUP.'.'.$key;
    }
}
