<?php

declare(strict_types=1);

namespace App\Support;

use App\Models\User;
use App\Services\Membership\MemberEntitlements;
use App\Support\Membership\MemberFeature;

/**
 * Google ads in the ActionBoard — AdMob in the app, AdSense on the website — resolved from the
 * `network_ads` section of /control → Marketing → Ad networks.
 *
 * A spot is served only when every switch on its path is on and its unit ID is filled in:
 * the emergency stop, the surface's master switch, the spot's own switch. A member whose plan
 * hides ads gets nothing, exactly like the house ads in /api/ads. Haraan's own sponsors
 * (App\Models\Ad) are decided by the clients and pages first; these only fill an empty spot.
 */
final class NetworkAds
{
    /** Google's ads.txt certification authority ID — the same for every publisher. */
    private const GOOGLE_TAG_ID = 'f08c47fec0942fa0';

    /** The ActionBoard top banner follows its own plan switch, not "No ads". */
    public static function actionBoardBannerHiddenFor(?User $viewer): bool
    {
        return PlatformRules::bool('ops.network_ads_disabled')
            || app(MemberEntitlements::class)->allows($viewer, MemberFeature::ADS_ACTIONBOARD_BANNER_HIDDEN);
    }

    /** Ad posts in the Home feed follow their own plan switch, not "No ads": only Hero loses them. */
    public static function homeFeedHiddenFor(?User $viewer): bool
    {
        return PlatformRules::bool('ops.network_ads_disabled')
            || app(MemberEntitlements::class)->allows($viewer, MemberFeature::ADS_HOME_FEED_HIDDEN);
    }

    public static function hiddenFor(?User $viewer): bool
    {
        return PlatformRules::bool('ops.network_ads_disabled')
            || app(MemberEntitlements::class)->allows($viewer, MemberFeature::ADS_HIDDEN);
    }

    /**
     * The `ads` block of GET /api/config. A spot the app should not fill is null, so an older
     * or newer app can never show an ad the console didn't switch on.
     *
     * @return array{feed: array{unit_id: string, every: int}|null, home_feed: array{unit_id: string, every: int}|null, match: array{unit_id: string}|null, pulse: array{unit_id: string}|null, actionboard: array{unit_id: string}|null, actionboard_poster: array{unit_id: string, every_hours: int, seconds: int}|null}
     */
    public static function appConfig(?User $viewer): array
    {
        $appOn = PlatformRules::bool('network_ads.app_enabled');
        $actionBoardUnit = PlatformRules::string('network_ads.admob_actionboard_unit_id');
        // Decided on its own: a plan with "No ads" (Pro) still gets this one banner unless
        // its "No ActionBoard banner ad" switch is on (Hero).
        $actionBoard = $appOn && $actionBoardUnit !== ''
            && PlatformRules::bool('network_ads.app_actionboard_enabled')
            && ! self::actionBoardBannerHiddenFor($viewer)
            ? ['unit_id' => $actionBoardUnit]
            : null;
        $posterUnit = PlatformRules::string('network_ads.admob_actionboard_poster_unit_id');
        $poster = $appOn && $posterUnit !== ''
            && PlatformRules::bool('network_ads.app_actionboard_poster_enabled')
            && ! self::actionBoardBannerHiddenFor($viewer)
            ? [
                'unit_id' => $posterUnit,
                'every_hours' => PlatformRules::int('network_ads.actionboard_poster_every_hours'),
                'seconds' => PlatformRules::int('network_ads.actionboard_poster_seconds'),
            ]
            : null;

        $homeFeedUnit = PlatformRules::string('network_ads.admob_home_feed_unit_id');
        // Guests, Free and Pro all get feed ad posts; only a plan with "No Home feed ad posts"
        // (Hero) loses them, so this is decided outside the "No ads" stop below.
        $homeFeed = $appOn && $homeFeedUnit !== ''
            && PlatformRules::bool('network_ads.app_home_feed_enabled')
            && ! self::homeFeedHiddenFor($viewer)
            ? ['unit_id' => $homeFeedUnit, 'every' => PlatformRules::int('network_ads.app_home_feed_every')]
            : null;

        $off = ['feed' => null, 'home_feed' => $homeFeed, 'match' => null, 'pulse' => null, 'actionboard' => $actionBoard, 'actionboard_poster' => $poster];
        if (self::hiddenFor($viewer) || ! $appOn) {
            return $off;
        }

        $feedUnit = PlatformRules::string('network_ads.admob_feed_unit_id');
        $matchUnit = PlatformRules::string('network_ads.admob_match_unit_id');
        $pulseUnit = PlatformRules::string('network_ads.admob_pulse_unit_id');

        return [
            'feed' => PlatformRules::bool('network_ads.app_feed_enabled') && $feedUnit !== ''
                ? ['unit_id' => $feedUnit, 'every' => PlatformRules::int('network_ads.app_feed_every')]
                : null,
            'home_feed' => $homeFeed,
            'match' => PlatformRules::bool('network_ads.app_match_enabled') && $matchUnit !== ''
                ? ['unit_id' => $matchUnit]
                : null,
            'pulse' => PlatformRules::bool('network_ads.app_pulse_enabled') && $pulseUnit !== ''
                ? ['unit_id' => $pulseUnit]
                : null,
            'actionboard' => $actionBoard,
            'actionboard_poster' => $poster,
        ];
    }

    /**
     * One AdSense unit for a website spot (`feed` or `match`), or null when it must stay empty.
     *
     * @return array{client: string, slot: string}|null
     */
    public static function webSlot(string $spot, ?User $viewer): ?array
    {
        if (! in_array($spot, ['feed', 'match'], true)
            || self::hiddenFor($viewer)
            || ! PlatformRules::bool('network_ads.web_enabled')
            || ! PlatformRules::bool("network_ads.web_{$spot}_enabled")) {
            return null;
        }

        $client = PlatformRules::string('network_ads.adsense_client');
        $slot = PlatformRules::string("network_ads.adsense_{$spot}_slot");

        return $client !== '' && $slot !== '' ? ['client' => $client, 'slot' => $slot] : null;
    }

    /**
     * The AdSense publisher ID ("ca-pub-…") the website declares in its
     * <meta name="google-adsense-account"> tag, so Google can verify haraan.app while the
     * account is under review — before any ad spot is switched on. Taken from the console's
     * "AdSense publisher ID"; while that is empty, from the Google line already in the extra
     * ads.txt lines. Null when neither names a publisher.
     */
    public static function adsenseAccount(): ?string
    {
        $client = PlatformRules::string('network_ads.adsense_client');
        if (preg_match('#^ca-pub-\d{10,20}$#', $client)) {
            return $client;
        }
        if (preg_match('#^\s*google\.com\s*,\s*(pub-\d{10,20})\s*,#mi', PlatformRules::string('network_ads.ads_txt_extra'), $m)) {
            return 'ca-'.$m[1];
        }

        return null;
    }

    /**
     * ads.txt (AdSense, on the website) and app-ads.txt (AdMob, on the developer website listed
     * in Play). Written from the IDs in the console so the two can't drift apart; the extra
     * lines carry mediation partners such as Meta.
     */
    public static function adsTxt(bool $forApps): string
    {
        $publishers = [];
        if ($forApps) {
            foreach (['network_ads.admob_feed_unit_id', 'network_ads.admob_home_feed_unit_id', 'network_ads.admob_match_unit_id', 'network_ads.admob_pulse_unit_id', 'network_ads.admob_actionboard_unit_id', 'network_ads.admob_actionboard_poster_unit_id', 'rewards.admob_ad_unit_id'] as $key) {
                if (preg_match('#^ca-app-(pub-\d+)/#', PlatformRules::string($key), $m)) {
                    $publishers[] = $m[1];
                }
            }
        } elseif (preg_match('#^ca-(pub-\d+)$#', PlatformRules::string('network_ads.adsense_client'), $m)) {
            $publishers[] = $m[1];
        }

        $lines = array_map(
            fn (string $pub): string => 'google.com, '.$pub.', DIRECT, '.self::GOOGLE_TAG_ID,
            array_values(array_unique($publishers)),
        );
        foreach (preg_split('/\R/', PlatformRules::string('network_ads.ads_txt_extra')) ?: [] as $line) {
            $line = trim($line);
            if ($line !== '') {
                $lines[] = $line;
            }
        }

        // An extra line that repeats a derived one (the Google line pasted in before the IDs
        // were set) is printed once: crawlers flag duplicate records.
        $lines = array_values(array_unique(array_map(
            fn (string $line): string => preg_replace('/\s*,\s*/', ', ', $line),
            $lines,
        )));

        return $lines === [] ? "# No ad networks configured yet.\n" : implode("\n", $lines)."\n";
    }
}
