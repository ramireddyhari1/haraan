<?php

declare(strict_types=1);

namespace App\Support\Membership;

/**
 * The member entitlement keys code enforces.
 *
 * Keys and TYPES live here because a gate in a controller is written against them; the
 * VALUES (who gets what, how many) live in member_plan_entitlements and are edited in
 * /control. Adding a key means adding it here, to the catalogue migration, and to the
 * one place that enforces it — never a plan-code comparison at the call site.
 */
final class MemberFeature
{
    /** On/off. */
    public const TYPE_BOOLEAN = 'boolean';

    /** A ceiling counted live from the feature's own table (e.g. tournaments running now). */
    public const TYPE_LIMIT = 'limit';

    /** A ceiling that resets each calendar month, counted in member_usage_counters. */
    public const TYPE_QUOTA = 'quota';

    public const ADS_HIDDEN = 'ads.hidden';

    /**
     * Hides only the ActionBoard banner under the plan banner. Separate from [ADS_HIDDEN] so a
     * plan can be ad-free everywhere else and still carry this one sponsor/Google banner.
     */
    public const ADS_ACTIONBOARD_BANNER_HIDDEN = 'ads.actionboard_banner_hidden';

    /**
     * Hides only the ad posts between the Home feed's posts. Separate from [ADS_HIDDEN] so the
     * feed can carry ads for everyone who isn't on the top plan: guests, Free and Pro see them,
     * Hero does not.
     */
    public const ADS_HOME_FEED_HIDDEN = 'ads.home_feed_hidden';

    /**
     * How many phones and browsers may be signed in at once. Counted live from member_devices
     * and enforced by MemberDevices in the auth middleware; anything below 1 reads as 1.
     */
    public const ACCOUNT_DEVICES = 'account.devices';

    public const AI_CAREER_READ = 'ai.career_read';

    public const AI_DELIVERY_REVIEW = 'ai.delivery_review';

    public const TOURNAMENTS_ACTIVE_HOSTED = 'tournaments.active_hosted';

    public const MATCHES_CAMERA_ANGLES = 'matches.camera_angles';

    /** Opening the "watching now" chip to see who is in the room. Enforced by LiveMatchController. */
    public const MATCHES_SEE_VIEWERS = 'matches.see_viewers';

    /** The scorer is asked where each four and six went (wagon wheel). Follows the match creator's plan. */
    public const MATCHES_SHOT_PLOTTING = 'matches.shot_plotting';

    /** The scorer is asked which shot each four and six was (cover drive, pull…). Follows the match creator's plan. */
    public const MATCHES_SHOT_TYPES = 'matches.shot_types';

    /**
     * Going on air from the scorer: a live voice everyone on the match detail screen can hear.
     * Follows the SCORER's own plan. Listening is free and never gated. Enforced by
     * MatchCommentary::start().
     */
    public const MATCHES_LIVE_COMMENTARY = 'matches.live_commentary';

    /**
     * Stream a match to your own YouTube channel from the phone (Hero at launch). Watching the
     * stream is free for everyone. Checked by YouTubeLive::start().
     */
    public const MATCHES_YOUTUBE_LIVE = 'matches.youtube_live';

    public const PROFILE_MEMBER_BADGE = 'profile.member_badge';

    /**
     * The Pro / Hero home-screen icon. Nothing on the server to guard — the app reads these from
     * the member's own entitlements (AppIcons.kt) and hands the default icon back when they lapse.
     */
    public const APP_ICON_PRO = 'app.icon_pro';

    public const APP_ICON_HERO = 'app.icon_hero';

    /**
     * Track a clip: a filmed delivery picked from the phone, run through the match camera's ball
     * tracking. It runs on the phone, so the app reads this from the member's own entitlements
     * (ClipTrackingAccess.kt); nothing on the server to guard.
     */
    public const TRACKING_CLIP_UPLOAD = 'tracking.clip_upload';

    /**
     * Bowling sessions: a named practice session filmed with the LBW camera, no match needed,
     * each ball's tracked video kept on that phone under the session's name. Runs on the phone,
     * so the app reads this from the member's own entitlements (BowlingSessionAccess); nothing
     * on the server to guard.
     */
    public const TRACKING_BOWLING_SESSIONS = 'tracking.bowling_sessions';

    public const SUPPORT_PRIORITY = 'support.priority';

    /**
     * Advanced match insights, per sport. The limit is how many sports the member unlocks:
     * a number means they choose that many (member_sport_selections), unlimited means every
     * sport, 0/off means none. Enforced by SportInsightsAccess before any insight is built.
     */
    public const INSIGHTS_ADVANCED_SPORTS = 'insights.advanced_sports';

    /**
     * The Insights tab on a player profile (form, scoring, dismissals, economy, fielding),
     * for the VIEWER: without it the tab draws the real figures blurred under a lock.
     * Sent as `insights_lock` on /api/players/{id}; the figures themselves are public.
     */
    public const INSIGHTS_PLAYER = 'insights.player';

    /** Hours before a ticket tier's sales_start a member may buy it. Enforced by MemberBookingPerks. */
    public const EVENTS_EARLY_ACCESS = 'events.early_access';

    /** Days beyond a venue's booking window a member may book. Enforced by VenueBookingWindow. */
    public const VENUES_PRIORITY_BOOKING = 'venues.priority_booking_days';

    /** Rewards that normally unlock with a rewarded video unlock without one. Enforced by RewardEngine. */
    public const REWARDS_AD_UNLOCK_SKIP = 'rewards.ad_unlock_skip';

    /** Access to reward programs marked members-only. Enforced by RewardEngine. */
    public const REWARDS_MEMBER_PROGRAMS = 'rewards.member_programs';

    /** Most sponsored rewards one player can win from one match. Enforced by RewardEngine. */
    public const REWARDS_OFFERS_PER_MATCH = 'rewards.offers_per_match';

    /** Extra Bonus XP, in percent. Bonus XP only — never competitive XP. Enforced by BonusXp. */
    public const REWARDS_BONUS_XP_BOOST = 'rewards.bonus_xp_boost';

    /** @var array<string, array{type: string, label: string}> */
    private const REGISTRY = [
        self::ADS_HIDDEN => ['type' => self::TYPE_BOOLEAN, 'label' => 'No ads'],
        self::ADS_ACTIONBOARD_BANNER_HIDDEN => ['type' => self::TYPE_BOOLEAN, 'label' => 'No ActionBoard banner ad'],
        self::ADS_HOME_FEED_HIDDEN => ['type' => self::TYPE_BOOLEAN, 'label' => 'No Home feed ad posts'],
        self::ACCOUNT_DEVICES => ['type' => self::TYPE_LIMIT, 'label' => 'Signed-in devices'],
        self::AI_CAREER_READ => ['type' => self::TYPE_BOOLEAN, 'label' => 'AI career read'],
        self::AI_DELIVERY_REVIEW => ['type' => self::TYPE_QUOTA, 'label' => 'AI delivery reviews'],
        self::TOURNAMENTS_ACTIVE_HOSTED => ['type' => self::TYPE_LIMIT, 'label' => 'Tournaments you host'],
        self::MATCHES_CAMERA_ANGLES => ['type' => self::TYPE_LIMIT, 'label' => 'Camera angles per match'],
        self::MATCHES_SEE_VIEWERS => ['type' => self::TYPE_BOOLEAN, 'label' => "See who's watching"],
        self::MATCHES_SHOT_PLOTTING => ['type' => self::TYPE_BOOLEAN, 'label' => 'Shot plotting'],
        self::MATCHES_SHOT_TYPES => ['type' => self::TYPE_BOOLEAN, 'label' => 'Shot types'],
        self::MATCHES_LIVE_COMMENTARY => ['type' => self::TYPE_BOOLEAN, 'label' => 'Live commentary'],
        self::MATCHES_YOUTUBE_LIVE => ['type' => self::TYPE_BOOLEAN, 'label' => 'YouTube Live'],
        self::PROFILE_MEMBER_BADGE => ['type' => self::TYPE_BOOLEAN, 'label' => 'Member badge'],
        self::APP_ICON_PRO => ['type' => self::TYPE_BOOLEAN, 'label' => 'Pro app icon'],
        self::APP_ICON_HERO => ['type' => self::TYPE_BOOLEAN, 'label' => 'Hero app icon'],
        self::TRACKING_CLIP_UPLOAD => ['type' => self::TYPE_BOOLEAN, 'label' => 'Track a clip'],
        self::TRACKING_BOWLING_SESSIONS => ['type' => self::TYPE_BOOLEAN, 'label' => 'Bowling sessions'],
        self::SUPPORT_PRIORITY => ['type' => self::TYPE_BOOLEAN, 'label' => 'Priority support'],
        self::INSIGHTS_ADVANCED_SPORTS => ['type' => self::TYPE_LIMIT, 'label' => 'Advanced insights'],
        self::INSIGHTS_PLAYER => ['type' => self::TYPE_BOOLEAN, 'label' => 'Player insights'],
        self::EVENTS_EARLY_ACCESS => ['type' => self::TYPE_LIMIT, 'label' => 'Early ticket access'],
        self::VENUES_PRIORITY_BOOKING => ['type' => self::TYPE_LIMIT, 'label' => 'Priority venue booking'],
        self::REWARDS_AD_UNLOCK_SKIP => ['type' => self::TYPE_BOOLEAN, 'label' => 'Unlock rewards without ads'],
        self::REWARDS_MEMBER_PROGRAMS => ['type' => self::TYPE_BOOLEAN, 'label' => 'Member-only rewards'],
        self::REWARDS_OFFERS_PER_MATCH => ['type' => self::TYPE_LIMIT, 'label' => 'Partner offers per match'],
        self::REWARDS_BONUS_XP_BOOST => ['type' => self::TYPE_LIMIT, 'label' => 'Bonus XP boost'],
    ];

    /** @return list<string> */
    public static function keys(): array
    {
        return array_keys(self::REGISTRY);
    }

    public static function exists(string $key): bool
    {
        return isset(self::REGISTRY[$key]);
    }

    public static function type(string $key): string
    {
        return self::REGISTRY[$key]['type'] ?? throw new \InvalidArgumentException("Unknown member feature [{$key}].");
    }

    public static function label(string $key): string
    {
        return self::REGISTRY[$key]['label'] ?? $key;
    }

    public static function isBoolean(string $key): bool
    {
        return self::type($key) === self::TYPE_BOOLEAN;
    }
}
