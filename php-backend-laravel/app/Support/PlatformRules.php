<?php

declare(strict_types=1);

namespace App\Support;

use App\Models\AppSetting;

/**
 * Every business rule an admin may change without a deploy: booking holds, waitlist offers,
 * creation limits, match proximity, the XP economy, OTP policy, messaging switches, AI switches,
 * fees, commission, tax — and the emergency operational switches.
 *
 * Edited in /control → Platform → Platform rules (and → Operations for the `ops`/`app` keys).
 * Stored in app_settings under the `platform_rules` group, which AppSetting caches as a single
 * snapshot, busts on write, and broadcasts as a `config` change so clients refetch /api/config.
 *
 * A key nobody has saved reads its DEFAULT, which is always what the code did before the rule
 * existed — deploying this changes no behaviour until an admin changes a value.
 *
 * NOT for secrets. Payment keys, API tokens, database and mail credentials stay in .env and are
 * never read from or written to this table. {@see self::assertNotSecret()} refuses any key that
 * looks like one, so a future rule can't smuggle a credential into /control.
 */
final class PlatformRules
{
    public const GROUP = 'platform_rules';

    public const TYPE_INT = 'int';

    public const TYPE_FLOAT = 'float';

    public const TYPE_BOOL = 'bool';

    public const TYPE_TEXT = 'text';

    public const TYPE_SELECT = 'select';

    /**
     * Sections, in display order. `workspace` is the User::canManage() key allowed to edit it;
     * `admin` means super-admin only.
     *
     * @var array<string, array{label: string, description: string, workspace: string}>
     */
    public const SECTIONS = [
        'ops' => ['label' => 'Emergency switches', 'description' => 'Stop parts of the platform at once. Every switch is enforced on the server, for the app and the website.', 'workspace' => 'admin'],
        'app' => ['label' => 'Haraan app updates', 'description' => 'The update sheet in the Haraan Android app. Phones that installed from Google Play update through Play; phones that installed the APK from haraan.app download it inside the app.', 'workspace' => 'admin'],
        'partner_app' => ['label' => 'Partner app updates', 'description' => 'The update sheet in the Haraan Partner Android app. It downloads the APK below inside the app and hands it to Android to install. Publish the new APK at the link first, then raise the latest version.', 'workspace' => 'admin'],
        'fees' => ['label' => 'Fees, commission & tax', 'description' => 'Platform defaults. An event set to “Platform default” uses these; an event with its own value keeps it.', 'workspace' => 'finance'],
        'invoicing' => ['label' => 'Partner invoices & tax deductions', 'description' => 'What every partner settlement deducts (commission GST, TDS under 194-O, GST TCS) and the Haraan details printed on the settlement statement, commission tax invoice and TDS certificate partners download. A change applies to settlements created after it; documents already issued keep the details they were issued with.', 'workspace' => 'finance'],
        'payouts' => ['label' => 'Settlement accounts', 'description' => 'Who may change where a partner’s money is sent. Haraan finance and the partner’s Haraan manager can always change it in /control → Finance → Settlement accounts; this decides what the venue owner can do from the Partner app and the partner console. Desk staff can never change it.', 'workspace' => 'finance'],
        'bookings' => ['label' => 'Bookings & holds', 'description' => 'How long unpaid orders hold stock, and how much one order may buy.', 'workspace' => 'admin'],
        'venue_discovery' => ['label' => 'Venue discovery', 'description' => 'Finding sports venues that are not on Haraan yet. Haraan searches Google for the cities and phrases below, checks each place against Playo’s public venue list, and puts what it finds in Venues → Discovery for a person to approve. An approved place gets a website page with booking off, where players can ask to book and the owner can claim it.', 'workspace' => 'gamehub'],
        'venue_photos' => ['label' => 'Venue photos', 'description' => 'The checks a new venue photo must pass before it can be uploaded in /control, and the warning venue owners see on the Become-a-partner form. Photos already on a venue are never re-checked.', 'workspace' => 'admin'],
        'waitlist' => ['label' => 'Waitlist', 'description' => 'What happens when a waitlisted slot frees up.', 'workspace' => 'admin'],
        'creation' => ['label' => 'Tournaments & matches', 'description' => 'Creation limits and how “near you” is measured.', 'workspace' => 'admin'],
        'commentary' => ['label' => 'Live commentary', 'description' => 'The scorer talks into the mic on the scoring screen and everyone on the match detail screen can listen, from a speaker icon in the header. Going on air needs a plan with “Live commentary” (Hero by default, set in Membership → Plans); listening is free. Who is on air right now, and the Take off air button, are in /control → GameHub → Live commentary.', 'workspace' => 'gamehub'],
        'youtube' => ['label' => 'YouTube Live', 'description' => 'Scorers stream their match to their own YouTube channel, straight from the phone. The video goes phone → YouTube and never passes through Haraan’s server; Haraan only creates and ends the broadcast and shows the video on the match page. Each go-live costs about 150 units of the YouTube API’s daily allowance (10,000 a day unless Google raised it), and ending one about 50.', 'workspace' => 'gamehub'],
        'text_commentary' => ['label' => 'Ball-by-ball text commentary', 'description' => 'The written line under every ball in the match Commentary tab, on the app and the website. Pre-written lines are picked from the lists below and filled with the names from that ball: {batter}, {bowler}, {fielder} (the catcher or the fielder in a run out), {team} (the batting side) and {runs}. One line per row; each ball picks one at random and keeps it. A line that needs a name the scorer didn’t record (say, no fielder) is skipped for that ball. Leave a list empty to use Haraan’s built-in lines.', 'workspace' => 'gamehub'],
        'chat' => ['label' => 'ActionBoard chat', 'description' => 'Player-to-player messages in the ActionBoard Chat tab: how much of a conversation loads at once, the live inbox, sharing matches, venues and players as cards, photos, group size, and phone notifications for new messages.', 'workspace' => 'gamehub'],
        'home_feed' => ['label' => 'ActionBoard Home feed', 'description' => 'The photo feed behind the ActionBoard Home button, on the app and the website: who may post and comment, how posts are ordered, and when reports take a post down by themselves. Individual posts, reports and restrictions are in /control → ActionBoard Home.', 'workspace' => 'gamehub'],
        'player_cards' => ['label' => 'Players to follow', 'description' => 'The row of player cards (photo, name, runs and wickets, Follow) on the ActionBoard Live tab and the Home feed in the app. Order: pinned players; then people the viewer may know (their phone contacts, people who follow them, people followed by those they follow); then popular players; then newcomers; then everyone else by the order you pick. Players with a photo always come before players without one. With the fresh mix on, every refresh shows a different set. Players who opted out of discovery never show.', 'workspace' => 'gamehub'],
        'saved_teams' => ['label' => 'Saved teams', 'description' => 'In Create Match → Teams & squads a player saves a side once (name, icon, players) and anyone can find it by name and drop the whole team in with one tap. Using a team copies its players into that match, so a one-off change never edits the saved team. Only the player who made a team can change or delete it. Every team can be seen, edited or hidden in /control → GameHub → Saved teams.', 'workspace' => 'gamehub'],
        'player_avatar' => ['label' => 'Player avatar (AI)', 'description' => 'Every player has two pictures: the AI avatar, made once from a front-face photo when they set up their profile, and their profile photo, which they change whenever they like. On the profile the avatar shows first; swiping left shows the photo. The avatar is made by the team in People → Player avatars, or by Gemini on Google Cloud. To let one player make theirs again, open them in People → App users and press “Ask for a new avatar photo”.', 'workspace' => 'gamehub'],
        'player_profile' => ['label' => 'Player profile — career', 'description' => 'The career layer of a player profile in the app: the career path card (earned tags and the next milestones), the Trophies tab (match awards: best batter, best bowler, top scorer…), the Badges tab (milestone ladders — the badges themselves are edited in Rewards → Badges) and the profile views count. Every tag below is a rule over the player’s real figures; it shows with the figures that earned it.', 'workspace' => 'gamehub'],
        'pulse_web' => ['label' => 'Pulse page on desktop', 'description' => 'The sections under the venue grid on haraan.app/gamehub on a computer or tablet. Every section reads real venues, matches, posts and players; a section with nothing real to show hides itself. Phones keep the app-style page.', 'workspace' => 'gamehub'],
        'ball_tracking_web' => ['label' => 'Ball tracking page', 'description' => 'The public page at haraan.app/ball-tracking that tells people (and Google) about Haraan ball tracking: the words in search results, the heading, what it does, how to use it and the questions. Saved changes show on the page at once; Google picks them up the next time it crawls.', 'workspace' => 'marketing'],
        'xp' => ['label' => 'XP & trust', 'description' => 'The ActionBoard ranking economy. A change applies the next time a match’s XP is awarded; XP already on the ledger is not rewritten.', 'workspace' => 'admin'],
        'otp' => ['label' => 'Sign-in codes', 'description' => 'One-time codes sent by SMS, WhatsApp and email.', 'workspace' => 'admin'],
        'whatsapp_bot' => ['label' => 'WhatsApp booking bot', 'description' => 'Customers who message Haraan’s WhatsApp number can find a venue near them and book a court in the chat. Staff replying in a venue’s WhatsApp Desk pauses the bot for that customer.', 'workspace' => 'admin'],
        'partner_web_app' => ['label' => 'Partner app downloads & iPhone web app', 'description' => 'The “Get the Partner app” footer on the partner sign-in page, and the iPhone web app: venue owners on an iPhone add the partner console to their Home Screen and use it like an app, with booking alerts. Android partners use the Android app.', 'workspace' => 'admin'],
        'partner_onboarding' => ['label' => 'Partner applications form', 'description' => 'The public “Become a partner” form at /become-a-partner where venue owners, academies, cafés and event hosts apply. Applications land in /control → People → Partner applications.', 'workspace' => 'admin'],
        'partner_insights' => ['label' => 'Partner Home insights', 'description' => 'The charts on a venue partner’s Home: where bookings come from, the week’s bars, busy hours and tomorrow’s open slots.', 'workspace' => 'admin'],
        'messaging' => ['label' => 'Automated messaging', 'description' => 'Journeys (reminders, review requests) sent by WhatsApp.', 'workspace' => 'marketing'],
        'ai' => ['label' => 'AI features', 'description' => 'Turn individual AI features off, or cap how many AI calls the platform makes a day.', 'workspace' => 'admin'],
        'network_ads' => ['label' => 'ActionBoard ads — Google AdMob & AdSense', 'description' => 'Google ads in the ActionBoard: AdMob in the Android app, AdSense on the website. A Haraan sponsor booked in /control → Ads for the same spot always shows first; Google fills the spot only when none is running. Members whose plan has no ads never see either.', 'workspace' => 'marketing'],
        'match_tags' => ['label' => 'Match tags (MVP tab)', 'description' => 'Fun one-match tags like “Thirty Club!” or “Net Ripper!” shown under Badges unlocked on a finished cricket match’s MVP tab. Worked out from each player’s figures in that match, every match. Box cricket and normal grounds have their own sets; the tags themselves (names, rules, art) are edited in Rewards → Match tags.', 'workspace' => 'gamehub'],
        'fan_vote' => ['label' => 'Fan vote — Player of the match', 'description' => 'On a finished match’s MVP tab in the app, the people watching pick their own Player of the match; the result shows next to the official pick. One vote per signed-in account per match, changeable while voting is open. Players can’t vote for themselves.', 'workspace' => 'gamehub'],
        'award_likes' => ['label' => 'Likes on MVP award cards', 'description' => 'On a finished match’s MVP tab in the app, a heart on each award card (Player of the match, Best batter, Best bowler, Lone Warrior) with its like count. Any signed-in viewer can like every card once; tapping again takes the like back. Players can’t like their own card.', 'workspace' => 'gamehub'],
        'win_poll' => ['label' => 'Who will win? (Live tab)', 'description' => 'On a match’s Live tab in the app, viewers pick which team will win. One pick per signed-in account per match, taken until the match ends and not changeable. The split shows after you vote, and to everyone once the match is over.', 'workspace' => 'gamehub'],
        'social_alerts' => ['label' => 'Player alerts (follows, congratulations, likes, leaderboard)', 'description' => 'The Alerts tab in the app tells a player when someone follows them, congratulates them on an award, likes or comments on their photo, or passes them on the leaderboard — with that person’s face and a tap that opens them. Each alert also reaches the phone, except congratulations, which already arrive as a chat message.', 'workspace' => 'gamehub'],
        'match_alerts' => ['label' => 'Match alerts for players', 'description' => 'Tells the registered players in a match when it starts soon, when it starts, when they reach a milestone, and how it ended with their XP and leaderboard place. In the Alerts tab and on the phone. Each of those is sent once, and only to players in the match. Also here: the weekly invite to players who stopped playing.', 'workspace' => 'gamehub'],
        'rewards' => ['label' => 'Post-match rewards', 'description' => 'Limits, unlock rules, rewarded ads and notifications for ActionBoard rewards. Programs and rules are in /control → Rewards. Rewards never change competitive XP or leaderboards.', 'workspace' => 'marketing'],
    ];

    private const FEE_TYPES = ['none' => 'No fee', 'flat' => 'Flat ₹ amount', 'percent' => 'Percentage of ticket subtotal'];

    private const TAX_TYPES = ['none' => 'No tax', 'flat' => 'Flat ₹ amount', 'percent' => 'Percentage of ticket subtotal (after discount)'];

    private const VENUE_TAX_TYPES = ['none' => 'No tax', 'flat' => 'Flat ₹ amount per order', 'percent' => 'Percentage of slot subtotal (after discount)'];

    private const PAYERS = ['customer' => 'Customer pays (added to the order)', 'host' => 'Host pays (deducted from payout)'];

    /**
     * The registry. `default` is either a literal or ['config' => path, 'fallback' => literal].
     *
     * @var array<string, array<string, mixed>>
     */
    private const RULES = [
        // ── Emergency ───────────────────────────────────────────────────────────────
        'ops.maintenance_mode' => ['section' => 'ops', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Maintenance mode', 'help' => 'The app and website show the message below and refuse requests. /control, /partner and payment webhooks keep working.', 'danger' => true],
        'ops.maintenance_title' => ['section' => 'ops', 'type' => self::TYPE_TEXT, 'default' => 'We’re making Haraan better', 'max' => 80, 'label' => 'Maintenance heading', 'help' => 'The big line on the maintenance screen, on the website and in the app.'],
        'ops.maintenance_message' => ['section' => 'ops', 'type' => self::TYPE_TEXT, 'default' => 'Haraan is down for scheduled maintenance. We’ll be back shortly.', 'max' => 200, 'label' => 'Maintenance message', 'help' => ''],
        'ops.pause_all_bookings' => ['section' => 'ops', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Pause all bookings', 'help' => 'No new event tickets or venue slots, on the app or the website. Orders already paying can still finish.', 'danger' => true],
        'ops.pause_event_bookings' => ['section' => 'ops', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Pause event ticket sales', 'help' => 'Events only.', 'danger' => true],
        'ops.pause_venue_bookings' => ['section' => 'ops', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Pause Pulse (venue) bookings', 'help' => 'Online slot bookings only. The partner desk can still record walk-ins.', 'danger' => true],
        'ops.pause_message' => ['section' => 'ops', 'type' => self::TYPE_TEXT, 'default' => 'Bookings are paused for a short while. Please try again soon.', 'max' => 200, 'label' => 'Message when bookings are paused', 'help' => ''],
        'ops.pause_match_creation' => ['section' => 'ops', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Pause new matches', 'help' => 'Nobody can create a match. Matches in progress keep scoring.', 'danger' => true],
        'ops.pause_tournament_creation' => ['section' => 'ops', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Pause new tournaments', 'help' => 'Nobody can create a tournament. Running tournaments are unaffected.', 'danger' => true],
        'ops.payments_disabled' => ['section' => 'ops', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Stop taking payments', 'help' => 'No new Razorpay payment starts (tickets, slots, memberships). Payments already started still confirm. Free orders still go through.', 'danger' => true],
        'ops.ai_disabled' => ['section' => 'ops', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Turn off all AI', 'help' => 'Every AI feature stops calling its provider at once and falls back to its non-AI behaviour.', 'danger' => true],
        'ops.rewards_disabled' => ['section' => 'ops', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Stop all post-match rewards', 'help' => 'No new rewards are granted, unlocked or claimed. Rewards already claimed stay with their owners.', 'danger' => true],
        'ops.network_ads_disabled' => ['section' => 'ops', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Stop Google ads in the ActionBoard', 'help' => 'Every AdMob and AdSense spot in the app and on the website goes empty at once. Haraan’s own sponsors keep showing.', 'danger' => true],
        'ops.rewarded_ads_disabled' =>['section' => 'ops', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Stop rewarded ads', 'help' => 'No new “watch to unlock” videos start. Verifications Google already sent are still honoured.', 'danger' => true],

        // ── App version ─────────────────────────────────────────────────────────────
        'app.min_version' => ['section' => 'app', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 20, 'pattern' => '/^(\d+(\.\d+){0,3})?$/', 'label' => 'Minimum Android version', 'help' => 'e.g. 1.0.38. Older apps are blocked with an update screen. Leave empty to allow every version. Only builds that report their version can be blocked.'],
        'app.latest_version' => ['section' => 'app', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 20, 'pattern' => '/^(\d+(\.\d+){0,3})?$/', 'label' => 'Latest Android version', 'help' => 'Apps older than this are asked (not forced) to update.'],
        'app.force_update' => ['section' => 'app', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Force everyone below the latest version to update', 'help' => 'Treats the latest version as the minimum.', 'danger' => true],
        'app.update_message' => ['section' => 'app', 'type' => self::TYPE_TEXT, 'default' => 'A new version of Haraan is available. Update to keep booking and scoring.', 'max' => 200, 'label' => 'Update message', 'help' => ''],
        'app.play_force_update' => ['section' => 'app', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Play installs: every new Play release is required', 'help' => 'The app asks Google Play itself on every open. When Play has a newer version, Play’s full-screen update starts and the old version cannot be used until it is installed — no version to type here. Works from app 1.0.85; older Play installs still need the force switch above.'],
        'app.update_url' => ['section' => 'app', 'type' => self::TYPE_TEXT, 'default' => 'https://play.google.com/store/apps/details?id=com.haraan.app', 'max' => 255, 'pattern' => '#^https://#', 'label' => 'Google Play link', 'help' => 'Opened by phones that installed from Play when an in-app update is not possible. Must be https.'],
        'app.apk_url' => ['section' => 'app', 'type' => self::TYPE_TEXT, 'default' => 'https://haraan.app/haraan.apk', 'max' => 255, 'pattern' => '#^https://#', 'label' => 'APK download link', 'help' => 'For phones that installed the APK, not Play. The app downloads this file and Android installs it over the old one. It must be signed with the same key, or Android refuses it.'],
        'app.whats_new' => ['section' => 'app', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => '', 'max' => 600, 'label' => 'What’s new', 'help' => 'One change per line, shown as a short list on the update sheet. Empty hides the list.'],
        'app.remind_hours' => ['section' => 'app', 'type' => self::TYPE_INT, 'default' => 0, 'min' => 0, 'max' => 720, 'label' => 'Ask again after “Later” (hours)', 'help' => '0 = ask again every time the app is opened. Only for optional updates; a required update cannot be put off. Apps older than 1.0.77 treat 0 as 1 hour.'],
        'app.web_prompt_enabled' => ['section' => 'app', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Website: ask signed-in people to get the app', 'help' => 'A small card drops from the top of the website for people who are logged in. Not shown on iPhones, at checkout, or on tickets.'],
        'app.web_prompt_title' => ['section' => 'app', 'type' => self::TYPE_TEXT, 'default' => 'Get the Haraan app', 'max' => 40, 'label' => 'Website card: heading', 'help' => ''],
        'app.web_prompt_text' => ['section' => 'app', 'type' => self::TYPE_TEXT, 'default' => 'Live score alerts, your tickets and turf bookings in one place.', 'max' => 90, 'label' => 'Website card: line under the heading', 'help' => ''],
        'app.web_prompt_days' => ['section' => 'app', 'type' => self::TYPE_INT, 'default' => 7, 'min' => 1, 'max' => 90, 'label' => 'Website card: show again after closing (days)', 'help' => 'Someone who taps the button is not asked again for 90 days.'],

        // ── Partner app version ─────────────────────────────────────────────────────
        'partner_app.min_version' => ['section' => 'partner_app', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 20, 'pattern' => '/^(\d+(\.\d+){0,3})?$/', 'label' => 'Minimum partner app version', 'help' => 'e.g. 1.4. Older partner apps show a full-screen update and the partner API refuses them. Empty allows every version. Builds before the updater (1.3 and older) cannot show it.'],
        'partner_app.latest_version' => ['section' => 'partner_app', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 20, 'pattern' => '/^(\d+(\.\d+){0,3})?$/', 'label' => 'Latest partner app version', 'help' => 'The version of the APK at the link below. Older apps are offered the update. Empty offers nothing.'],
        'partner_app.force_update' => ['section' => 'partner_app', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Force every partner below the latest version to update', 'help' => 'Treats the latest version as the minimum.', 'danger' => true],
        'partner_app.update_message' => ['section' => 'partner_app', 'type' => self::TYPE_TEXT, 'default' => 'A new version of the Partner app is ready.', 'max' => 200, 'label' => 'Update message', 'help' => ''],
        'partner_app.apk_url' => ['section' => 'partner_app', 'type' => self::TYPE_TEXT, 'default' => 'https://haraan.app/partner.apk', 'max' => 255, 'pattern' => '#^https://#', 'label' => 'APK download link', 'help' => 'Must be https and signed with the same key as the installed app.'],
        'partner_app.whats_new' => ['section' => 'partner_app', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => '', 'max' => 600, 'label' => 'What’s new', 'help' => 'One change per line. Empty hides the list.'],
        'partner_app.remind_hours' => ['section' => 'partner_app', 'type' => self::TYPE_INT, 'default' => 12, 'min' => 0, 'max' => 720, 'label' => 'Ask again after “Later” (hours)', 'help' => '0 = ask again every time the app is opened. Only for optional updates.'],

        // ── Fees, commission & tax ──────────────────────────────────────────────────
        'fees.event_platform_fee_type' => ['section' => 'fees', 'type' => self::TYPE_SELECT, 'options' => self::FEE_TYPES, 'default' => 'none', 'label' => 'Event platform fee', 'help' => ''],
        'fees.event_platform_fee_value' => ['section' => 'fees', 'type' => self::TYPE_FLOAT, 'default' => 0.0, 'min' => 0, 'max' => 100000, 'label' => 'Event platform fee: amount or %', 'help' => ''],
        'fees.event_platform_fee_payer' => ['section' => 'fees', 'type' => self::TYPE_SELECT, 'options' => self::PAYERS, 'default' => 'customer', 'label' => 'Event platform fee: who pays', 'help' => ''],
        'fees.event_gateway_fee_type' => ['section' => 'fees', 'type' => self::TYPE_SELECT, 'options' => self::FEE_TYPES, 'default' => 'none', 'label' => 'Event payment gateway fee', 'help' => ''],
        'fees.event_gateway_fee_value' => ['section' => 'fees', 'type' => self::TYPE_FLOAT, 'default' => 0.0, 'min' => 0, 'max' => 100000, 'label' => 'Event gateway fee: amount or %', 'help' => ''],
        'fees.event_gateway_fee_payer' => ['section' => 'fees', 'type' => self::TYPE_SELECT, 'options' => self::PAYERS, 'default' => 'customer', 'label' => 'Event gateway fee: who pays', 'help' => ''],
        'fees.event_tax_type' => ['section' => 'fees', 'type' => self::TYPE_SELECT, 'options' => self::TAX_TYPES, 'default' => 'none', 'label' => 'Event tax', 'help' => 'Always paid by the customer.'],
        'fees.event_tax_value' => ['section' => 'fees', 'type' => self::TYPE_FLOAT, 'default' => 0.0, 'min' => 0, 'max' => 100000, 'label' => 'Event tax: amount or %', 'help' => ''],
        'fees.event_tax_label' => ['section' => 'fees', 'type' => self::TYPE_TEXT, 'default' => 'GST', 'max' => 30, 'label' => 'Tax name on the bill', 'help' => 'Used for every event, including ones with their own tax rate.'],
        'fees.venue_commission_percent' => ['section' => 'fees', 'type' => self::TYPE_FLOAT, 'default' => 0.0, 'min' => 0, 'max' => 50, 'label' => 'Pulse commission (%)', 'help' => 'Haraan’s share of each venue booking paid online, deducted from the venue’s payout. Walk-ins at the desk are never charged.'],
        'fees.venue_tax_type' => ['section' => 'fees', 'type' => self::TYPE_SELECT, 'options' => self::VENUE_TAX_TYPES, 'default' => 'none', 'label' => 'Pulse (venue) tax', 'help' => 'Added to court bookings paid online, on the app and the website. Haraan collects it and it is NOT paid out to the venue. Walk-ins at the desk are never taxed here. Apps older than the release that shows it will still charge it, but won’t list it before payment.'],
        'fees.venue_tax_value' => ['section' => 'fees', 'type' => self::TYPE_FLOAT, 'default' => 0.0, 'min' => 0, 'max' => 100000, 'label' => 'Pulse tax: amount or %', 'help' => 'e.g. 18 for 18% GST.'],
        'fees.venue_tax_label' => ['section' => 'fees', 'type' => self::TYPE_TEXT, 'default' => 'GST', 'max' => 30, 'label' => 'Pulse tax name on the bill', 'help' => ''],

        // ── Settlement accounts ────────────────────────────────────────────────────
        'payouts.partner_change_mode' => ['section' => 'payouts', 'type' => self::TYPE_SELECT, 'options' => ['approve' => 'Partner asks, Haraan finance approves', 'direct' => 'Partner changes it directly', 'haraan_only' => 'Only Haraan can change it'], 'default' => 'approve', 'label' => 'When a venue owner changes their bank or UPI', 'help' => 'Asks: a change to a verified account waits in Settlement accounts for Approve or Turn down; settlements keep going to the verified account until then. Directly: the change replaces it at once and settlements wait until finance verifies it again. Only Haraan: owners see the account but cannot change it.'],

        // ── Partner invoices & tax deductions ───────────────────────────────────────
        'invoicing.enabled' => ['section' => 'invoicing', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Partners can download invoices', 'help' => 'Off: the Invoices list is hidden in the partner app and console, and document links stop working. Deductions on new settlements still apply.'],
        'invoicing.legal_name' => ['section' => 'invoicing', 'type' => self::TYPE_TEXT, 'default' => 'Haraan', 'max' => 120, 'label' => 'Haraan legal name', 'help' => 'The registered business name, printed as the issuer on every document.'],
        'invoicing.gstin' => ['section' => 'invoicing', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 15, 'pattern' => '/^\d{2}[A-Z]{5}\d{4}[A-Z][A-Z\d]Z[A-Z\d]$/', 'label' => 'Haraan GSTIN', 'help' => '15 characters, e.g. 37ABCDE1234F1Z5. Empty: the commission document is titled “Commission invoice” instead of “Tax invoice”, and no commission GST is charged.'],
        'invoicing.pan' => ['section' => 'invoicing', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 10, 'pattern' => '/^[A-Z]{5}\d{4}[A-Z]$/', 'label' => 'Haraan PAN', 'help' => 'Printed on the TDS certificate as the deductor’s PAN.'],
        'invoicing.tan' => ['section' => 'invoicing', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 10, 'pattern' => '/^[A-Z]{4}\d{5}[A-Z]$/', 'label' => 'Haraan TAN', 'help' => 'Tax deduction account number, printed on the TDS certificate.'],
        'invoicing.address' => ['section' => 'invoicing', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => '', 'max' => 300, 'label' => 'Registered address', 'help' => 'Printed under the legal name.'],
        'invoicing.state_code' => ['section' => 'invoicing', 'type' => self::TYPE_SELECT, 'options' => \App\Support\GstStates::OPTIONS, 'default' => '37', 'label' => 'Haraan’s GST state', 'help' => 'A partner in the same state is charged CGST + SGST on commission; any other state, IGST.'],
        'invoicing.invoice_prefix' => ['section' => 'invoicing', 'type' => self::TYPE_TEXT, 'default' => 'HRN', 'max' => 8, 'pattern' => '/^[A-Z0-9]{1,8}$/', 'label' => 'Invoice number prefix', 'help' => 'Invoice numbers read PREFIX/26-27/00001 and restart each financial year.'],
        'invoicing.sac_code' => ['section' => 'invoicing', 'type' => self::TYPE_TEXT, 'default' => '998599', 'max' => 8, 'pattern' => '/^\d{4,8}$/', 'label' => 'SAC code for commission', 'help' => 'Printed against the commission line on the tax invoice.'],
        'invoicing.commission_gst_percent' => ['section' => 'invoicing', 'type' => self::TYPE_FLOAT, 'default' => 18.0, 'min' => 0, 'max' => 28, 'label' => 'GST on commission (%)', 'help' => 'Charged on Haraan’s settlement commission and deducted from the payout. Only charged while a Haraan GSTIN is set.'],
        'invoicing.tds_percent' => ['section' => 'invoicing', 'type' => self::TYPE_FLOAT, 'default' => 0.1, 'min' => 0, 'max' => 20, 'label' => 'TDS under section 194-O (%)', 'help' => 'Deducted from the gross settlement amount for partners with a PAN on file. 0 turns TDS off.'],
        'invoicing.tds_no_pan_percent' => ['section' => 'invoicing', 'type' => self::TYPE_FLOAT, 'default' => 5.0, 'min' => 0, 'max' => 20, 'label' => 'TDS when the partner has no PAN (%)', 'help' => 'Higher rate for partners who haven’t given a PAN. Applies only while TDS is on.'],
        'invoicing.tcs_percent' => ['section' => 'invoicing', 'type' => self::TYPE_FLOAT, 'default' => 0.0, 'min' => 0, 'max' => 5, 'label' => 'GST TCS under section 52 (%)', 'help' => 'Collected from the gross settlement amount, only for partners with a GSTIN. 0 turns it off.'],
        'invoicing.footer_note' => ['section' => 'invoicing', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => 'This is a computer-generated document and needs no signature.', 'max' => 400, 'label' => 'Footer note on documents', 'help' => ''],

        // ── Bookings & holds ────────────────────────────────────────────────────────
        'bookings.event_hold_minutes' => ['section' => 'bookings', 'type' => self::TYPE_INT, 'default' => 15, 'min' => 10, 'max' => 60, 'label' => 'Unpaid ticket hold (minutes)', 'help' => 'Seats in an unpaid order are held this long, then go back on sale. Keep it longer than a UPI payment takes.'],
        'bookings.whatsapp_hold_minutes' => ['section' => 'bookings', 'type' => self::TYPE_INT, 'default' => 5, 'min' => 1, 'max' => 60, 'label' => 'WhatsApp reservation hold (minutes)', 'help' => 'A slot offered in a WhatsApp chat is held this long for the customer to pay.'],
        'bookings.desk_qr_minutes' => ['section' => 'bookings', 'type' => self::TYPE_INT, 'default' => 5, 'min' => 1, 'max' => 30, 'label' => 'Desk UPI QR / payment link timer (minutes)', 'help' => 'How long the partner desk shows a walk-in’s payment QR before it expires. The desk can make a fresh one, take cash instead, or cancel.'],
        'bookings.business_timezone' => ['section' => 'bookings', 'type' => self::TYPE_SELECT, 'options' => ['Asia/Kolkata' => 'India (IST, UTC+5:30)', 'Asia/Dubai' => 'Gulf (GST, UTC+4)', 'Asia/Singapore' => 'Singapore (SGT, UTC+8)', 'Europe/London' => 'UK (GMT/BST)', 'UTC' => 'UTC'], 'default' => 'Asia/Kolkata', 'label' => 'Business day time zone', 'help' => 'Decides when “today” starts for venue desks, partner Home and day totals, and when a booking counts as on court. Stored times are unaffected.'],
        'bookings.default_max_per_tier' => ['section' => 'bookings', 'type' => self::TYPE_INT, 'default' => 25, 'min' => 1, 'max' => 500, 'label' => 'Most tickets of one type per order', 'help' => 'For ticket types without bulk-booking limits of their own.'],
        'bookings.max_tickets_per_order' => ['section' => 'bookings', 'type' => self::TYPE_INT, 'default' => 0, 'min' => 0, 'max' => 5000, 'label' => 'Most tickets in one order', 'help' => 'Across every ticket type. 0 = no platform limit.'],

        // ── Waitlist ────────────────────────────────────────────────────────────────
        'waitlist.offer_window_minutes' => ['section' => 'waitlist', 'type' => self::TYPE_INT, 'default' => 90, 'min' => 5, 'max' => 1440, 'label' => 'Time to claim an offered slot (minutes)', 'help' => ''],
        'waitlist.offers_per_slot' => ['section' => 'waitlist', 'type' => self::TYPE_INT, 'default' => 3, 'min' => 1, 'max' => 50, 'label' => 'People offered each freed slot', 'help' => 'The first to book it gets it.'],

        // ── Tournaments & matches ───────────────────────────────────────────────────
        'creation.tournaments_per_day' => ['section' => 'creation', 'type' => self::TYPE_INT, 'default' => 10, 'min' => 1, 'max' => 500, 'label' => 'Tournaments one player may create per day', 'help' => 'Anti-spam. Member plans separately limit how many run at once.'],
        'creation.proximity_near_km' => ['section' => 'creation', 'type' => self::TYPE_FLOAT, 'default' => 5.0, 'min' => 0.5, 'max' => 100, 'label' => '“Near you” radius (km)', 'help' => 'Matches this close rank first.'],
        'creation.proximity_district_km' => ['section' => 'creation', 'type' => self::TYPE_FLOAT, 'default' => 40.0, 'min' => 1, 'max' => 500, 'label' => '“Your district” radius (km)', 'help' => ''],
        'creation.proximity_region_km' => ['section' => 'creation', 'type' => self::TYPE_FLOAT, 'default' => 150.0, 'min' => 5, 'max' => 2000, 'label' => '“Your region” radius (km)', 'help' => 'Beyond this a match is “far”.'],
        'creation.camera_video_quality' => ['section' => 'creation', 'type' => self::TYPE_SELECT, 'options' => ['1080p60' => '1080p at 60 fps (recommended)', '1080p30' => '1080p at 30 fps', '720p60' => '720p at 60 fps (smaller uploads)', 'highest' => 'Highest this phone can film'], 'default' => '1080p60', 'label' => 'Match camera video quality', 'help' => '60 fps catches twice as many ball positions as 30, for tracking and frame-by-frame review. A phone that cannot film 60 fps drops to 30 by itself. Highest: each phone films at its fastest frame rate (up to 60), then its biggest size at that rate (up to 4K), kept under the 50 MB clip limit. Applies between balls, never in the middle of one.'],
        'creation.stale_live_close' => ['section' => 'creation', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Auto-close abandoned live matches', 'help' => 'A match still marked live with nothing scored for the hours below is marked “Abandoned”. It leaves the Live tab and never counts as finished: no stats, rankings or rewards.'],
        'creation.stale_live_hours' => ['section' => 'creation', 'type' => self::TYPE_INT, 'default' => 24, 'min' => 2, 'max' => 336, 'label' => 'Hours with no scoring before a live match is abandoned', 'help' => 'Checked every hour. Any scoring or edit resets the clock.'],
        'creation.camera_clip_keep_hours' => ['section' => 'creation', 'type' => self::TYPE_INT, 'default' => 24, 'min' => 0, 'max' => 168, 'label' => 'Keep clips on the match camera phone (hours)', 'help' => 'After a clip reaches the scorer, the camera phone keeps it in its own gallery this long, then deletes it. 0 = delete as soon as it is sent. Clips still waiting to upload are never deleted by this.'],
        'creation.camera_save_tracking_videos' => ['section' => 'creation', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Save ball-tracking videos on the match camera phone', 'help' => 'On: after each tracked ball the camera phone saves a video to its Gallery (Movies/Haraan Ball Tracking) — the delivery with the ball path drawn on it, then the 3D replay — so the ball can be checked after the match. These copies stay until the phone owner deletes them.'],
        'creation.camera_booking_gate' => ['section' => 'creation', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Second-screen cameras need a plan or a booked slot', 'help' => 'On: a scorer can add match cameras (with live ball tracking) when their plan includes "Camera angles per match", or during a venue slot they booked: a 6–7 PM booking works 6:00–7:00, then the cameras pause. Off: plan limits only, any time.'],
        'creation.camera_booking_angles' => ['section' => 'creation', 'type' => self::TYPE_INT, 'default' => 1, 'min' => 1, 'max' => 2, 'label' => 'Cameras a booked slot unlocks', 'help' => 'For players whose plan has none. A plan that allows more keeps its own number.'],
        'creation.camera_booking_grace_minutes' => ['section' => 'creation', 'type' => self::TYPE_INT, 'default' => 0, 'min' => 0, 'max' => 60, 'label' => 'Grace around a booked slot for cameras (minutes)', 'help' => 'Added before the slot starts and after it ends. 0 = exactly the booked time.'],

        // ── YouTube Live ────────────────────────────────────────────────────────────
        'youtube.enabled' => ['section' => 'youtube', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'YouTube Live is on', 'help' => 'Off: nobody can connect a channel or go live, and live videos stop showing on match pages. Streams already running keep going on YouTube until the scorer stops them.'],
        'youtube.private_matches' => ['section' => 'youtube', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Allow streaming private matches', 'help' => 'A private match always streams as an unlisted YouTube video: only people with the link (or the match code) can find it.'],
        'youtube.default_privacy' => ['section' => 'youtube', 'type' => self::TYPE_SELECT, 'options' => ['public' => 'Public', 'unlisted' => 'Unlisted'], 'default' => 'public', 'label' => 'Video privacy for public matches', 'help' => 'Private matches are always unlisted, whatever this says.'],
        'youtube.daily_quota' => ['section' => 'youtube', 'type' => self::TYPE_INT, 'default' => 10000, 'min' => 500, 'max' => 1000000, 'label' => 'YouTube API units a day', 'help' => 'What Google allows the Haraan project each day (Cloud Console → YouTube Data API v3 → Quotas). New streams are refused politely when fewer than 300 units are left. Resets at midnight Pacific time.'],
        'youtube.stale_minutes' => ['section' => 'youtube', 'type' => self::TYPE_INT, 'default' => 3, 'min' => 1, 'max' => 30, 'label' => 'End a stream when the phone goes quiet (minutes)', 'help' => 'The streaming phone checks in every 20 seconds. If it stops for this long (battery died, app killed) the stream is ended on YouTube and taken off the match page.'],

        // ── Live commentary ─────────────────────────────────────────────────────────
        'commentary.enabled' => ['section' => 'commentary', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Live commentary is on', 'help' => 'Off: nobody can go on air, anyone on air now is taken off within seconds, and the speaker icon disappears from every match.'],
        'commentary.private_matches' => ['section' => 'commentary', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Allow commentary on private matches', 'help' => 'Only people with the match code can open a private match, so only they hear it.'],
        'commentary.max_minutes' => ['section' => 'commentary', 'type' => self::TYPE_INT, 'default' => 240, 'min' => 5, 'max' => 720, 'label' => 'Longest time on air (minutes)', 'help' => 'The commentator is taken off air after this long. They can go on air again straight away.'],
        'commentary.max_listeners' => ['section' => 'commentary', 'type' => self::TYPE_INT, 'default' => 500, 'min' => 5, 'max' => 10000, 'label' => 'Most listeners on one match', 'help' => 'Once full, the next person who taps the speaker is told it is full. Each listener uses about 32 kbps of the server’s bandwidth.'],
        'commentary.silence_minutes' => ['section' => 'commentary', 'type' => self::TYPE_INT, 'default' => 5, 'min' => 0, 'max' => 60, 'label' => 'Go off air after silence (minutes)', 'help' => 'If the mic hears nothing for this long, the commentator goes off air, so a phone left in a pocket doesn’t broadcast. 0 = never.'],
        'commentary.reports_to_end' => ['section' => 'commentary', 'type' => self::TYPE_INT, 'default' => 5, 'min' => 0, 'max' => 100, 'label' => 'Reports that take a commentator off air', 'help' => 'Different listeners reporting the same broadcast. 0 = never automatically; a moderator decides.'],
        'text_commentary.dot' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['dot'], 'max' => 4000, 'label' => 'Dot ball', 'help' => ''],
        'text_commentary.single' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['single'], 'max' => 4000, 'label' => 'Single', 'help' => ''],
        'text_commentary.runs' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['runs'], 'max' => 4000, 'label' => '2, 3 or 5 runs', 'help' => ''],
        'text_commentary.four' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['four'], 'max' => 4000, 'label' => 'Four', 'help' => ''],
        'text_commentary.six' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['six'], 'max' => 4000, 'label' => 'Six', 'help' => ''],
        'text_commentary.wide' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['wide'], 'max' => 4000, 'label' => 'Wide', 'help' => ''],
        'text_commentary.noball' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['noball'], 'max' => 4000, 'label' => 'No ball', 'help' => ''],
        'text_commentary.noball_runs' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['noball_runs'], 'max' => 4000, 'label' => 'No ball hit for runs', 'help' => ''],
        'text_commentary.byes' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['byes'], 'max' => 4000, 'label' => 'Byes', 'help' => ''],
        'text_commentary.legbyes' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['legbyes'], 'max' => 4000, 'label' => 'Leg byes', 'help' => ''],
        'text_commentary.bowled' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['bowled'], 'max' => 4000, 'label' => 'Wicket: bowled', 'help' => ''],
        'text_commentary.caught' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['caught'], 'max' => 4000, 'label' => 'Wicket: caught', 'help' => ''],
        'text_commentary.caught_bowled' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['caught_bowled'], 'max' => 4000, 'label' => 'Wicket: caught & bowled', 'help' => ''],
        'text_commentary.lbw' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['lbw'], 'max' => 4000, 'label' => 'Wicket: LBW', 'help' => ''],
        'text_commentary.runout' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['runout'], 'max' => 4000, 'label' => 'Wicket: run out', 'help' => ''],
        'text_commentary.stumped' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['stumped'], 'max' => 4000, 'label' => 'Wicket: stumped', 'help' => ''],
        'text_commentary.other_out' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['other_out'], 'max' => 4000, 'label' => 'Wicket: any other way', 'help' => ''],
        'text_commentary.retired_hurt' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['retired_hurt'], 'max' => 4000, 'label' => 'Retired hurt (not out)', 'help' => ''],
        'text_commentary.retired_out' => ['section' => 'text_commentary', 'type' => self::TYPE_TEXT, 'multiline' => true, 'rows' => 6, 'default' => \App\Services\TemplateCommentary::DEFAULTS['retired_out'], 'max' => 4000, 'label' => 'Retired out', 'help' => ''],

        // ── XP & trust ──────────────────────────────────────────────────────────────
        'xp.base_casual' => ['section' => 'xp', 'type' => self::TYPE_INT, 'default' => 25, 'min' => 0, 'max' => 1000, 'label' => 'Base XP: casual match', 'help' => ''],
        'xp.base_league' => ['section' => 'xp', 'type' => self::TYPE_INT, 'default' => 60, 'min' => 0, 'max' => 1000, 'label' => 'Base XP: league match', 'help' => ''],
        'xp.base_tournament' => ['section' => 'xp', 'type' => self::TYPE_INT, 'default' => 100, 'min' => 0, 'max' => 1000, 'label' => 'Base XP: tournament match', 'help' => ''],
        'xp.trust_low' => ['section' => 'xp', 'type' => self::TYPE_FLOAT, 'default' => 0.25, 'min' => 0, 'max' => 3, 'label' => 'XP multiplier: low-trust match', 'help' => ''],
        'xp.trust_medium' => ['section' => 'xp', 'type' => self::TYPE_FLOAT, 'default' => 0.75, 'min' => 0, 'max' => 3, 'label' => 'XP multiplier: medium-trust match', 'help' => ''],
        'xp.trust_high' => ['section' => 'xp', 'type' => self::TYPE_FLOAT, 'default' => 1.0, 'min' => 0, 'max' => 3, 'label' => 'XP multiplier: high-trust match', 'help' => ''],
        'xp.trust_verified' => ['section' => 'xp', 'type' => self::TYPE_FLOAT, 'default' => 1.25, 'min' => 0, 'max' => 3, 'label' => 'XP multiplier: verified match', 'help' => ''],
        'xp.repeat_2' => ['section' => 'xp', 'type' => self::TYPE_FLOAT, 'default' => 0.8, 'min' => 0, 'max' => 1, 'label' => 'Same opponents, 2nd match this month', 'help' => 'Share of XP kept. Stops farming one friend.'],
        'xp.repeat_3' => ['section' => 'xp', 'type' => self::TYPE_FLOAT, 'default' => 0.5, 'min' => 0, 'max' => 1, 'label' => 'Same opponents, 3rd match', 'help' => ''],
        'xp.repeat_4' => ['section' => 'xp', 'type' => self::TYPE_FLOAT, 'default' => 0.25, 'min' => 0, 'max' => 1, 'label' => 'Same opponents, 4th match and later', 'help' => ''],
        'xp.win_bonus_percent' => ['section' => 'xp', 'type' => self::TYPE_FLOAT, 'default' => 15.0, 'min' => 0, 'max' => 200, 'label' => 'Win bonus (% of base)', 'help' => 'Only on medium trust or better.'],
        'xp.mom_bonus_percent' => ['section' => 'xp', 'type' => self::TYPE_FLOAT, 'default' => 10.0, 'min' => 0, 'max' => 200, 'label' => 'Player of the match bonus (% of base)', 'help' => ''],
        'xp.bat_per_run' => ['section' => 'xp', 'type' => self::TYPE_FLOAT, 'default' => 1.0, 'min' => 0, 'max' => 20, 'label' => 'Batting XP per run (cricket)', 'help' => 'Batting XP, scaled by the trust and same-opponent multipliers like all XP. Adds to the total and ranks the Bat board.'],
        'xp.bowl_per_wicket' => ['section' => 'xp', 'type' => self::TYPE_FLOAT, 'default' => 20.0, 'min' => 0, 'max' => 200, 'label' => 'Bowling XP per wicket (cricket)', 'help' => 'Bowling XP, scaled like all XP. Adds to the total and ranks the Ball board.'],
        'xp.win_xp' => ['section' => 'xp', 'type' => self::TYPE_FLOAT, 'default' => 10.0, 'min' => 0, 'max' => 500, 'label' => 'Win XP (every winning player)', 'help' => 'Given at every trust level, scaled like all XP. Separate from the confirmed-match win bonus above.'],
        'xp.ranked_min_players_per_side' => ['section' => 'xp', 'type' => self::TYPE_INT, 'default' => 2, 'min' => 1, 'max' => 11, 'label' => 'Registered players per side for a ranked match', 'help' => ''],
        'xp.min_seconds_per_over' => ['section' => 'xp', 'type' => self::TYPE_FLOAT, 'default' => 25.0, 'min' => 0, 'max' => 600, 'label' => 'Slowest a ranked over may have been scored (seconds)', 'help' => 'A match scored faster than this per over was not played — it was tapped out — so it never reaches the District, State and India boards. Measured from the match being created to its last ball, over the overs actually bowled; a match that took longer is always fine. Real matches on Haraan run 40–115 seconds an over. The player is told nothing: the match keeps its XP and its scorecard. 0 turns the check off.'],
        'xp.min_balls_ranked' => ['section' => 'xp', 'type' => self::TYPE_INT, 'default' => 0, 'min' => 0, 'max' => 120, 'label' => 'Balls a ranked match must last', 'help' => 'A three-ball “match” counts on the boards today. Set this to the fewest balls a real game can be (12 = two overs) to keep those off them. 0 turns the check off.'],
        'xp.rank_low_trust' => ['section' => 'xp', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Unconfirmed matches count on the boards', 'help' => 'On: a finished match with enough registered players reaches the District, State and India boards even if nobody confirms it, at the low-trust XP multiplier. Off: only matches both captains confirm (or an organiser or venue verifies) count.'],
        'xp.verification_window_hours' => ['section' => 'xp', 'type' => self::TYPE_INT, 'default' => 72, 'min' => 1, 'max' => 720, 'label' => 'Hours to confirm a finished match', 'help' => 'Unconfirmed matches then drop to low trust.'],
        'xp.trust_recovery_per_match' => ['section' => 'xp', 'type' => self::TYPE_INT, 'default' => 1, 'min' => 0, 'max' => 50, 'label' => 'Trust regained per clean ranked match', 'help' => ''],
        'xp.min_trust_ranked_tournament' => ['section' => 'xp', 'type' => self::TYPE_INT, 'default' => 60, 'min' => 0, 'max' => 100, 'label' => 'Trust needed to create ranked tournaments', 'help' => 'Trust scores run 0–100.'],
        'xp.min_trust_organize' => ['section' => 'xp', 'type' => self::TYPE_INT, 'default' => 70, 'min' => 0, 'max' => 100, 'label' => 'Trust needed to organise', 'help' => ''],
        'xp.min_trust_verify' => ['section' => 'xp', 'type' => self::TYPE_INT, 'default' => 70, 'min' => 0, 'max' => 100, 'label' => 'Trust needed to verify matches', 'help' => ''],
        'xp.penalty_match_dispute' => ['section' => 'xp', 'type' => self::TYPE_INT, 'default' => 10, 'min' => 0, 'max' => 100, 'label' => 'Trust penalty: match dispute', 'help' => ''],
        'xp.penalty_verification_rejection' => ['section' => 'xp', 'type' => self::TYPE_INT, 'default' => 15, 'min' => 0, 'max' => 100, 'label' => 'Trust penalty: verification rejected', 'help' => ''],
        'xp.penalty_fake_tournament' => ['section' => 'xp', 'type' => self::TYPE_INT, 'default' => 25, 'min' => 0, 'max' => 100, 'label' => 'Trust penalty: fake tournament', 'help' => ''],
        'xp.penalty_repeated_abuse' => ['section' => 'xp', 'type' => self::TYPE_INT, 'default' => 50, 'min' => 0, 'max' => 100, 'label' => 'Trust penalty: repeated abuse', 'help' => ''],

        // ── Sign-in codes ───────────────────────────────────────────────────────────
        'otp.ttl_seconds' => ['section' => 'otp', 'type' => self::TYPE_INT, 'default' => 300, 'min' => 60, 'max' => 1800, 'label' => 'Code valid for (seconds)', 'help' => ''],
        'otp.max_attempts' => ['section' => 'otp', 'type' => self::TYPE_INT, 'default' => 5, 'min' => 1, 'max' => 20, 'label' => 'Wrong tries before a code is burned', 'help' => ''],
        'otp.one_tap_enabled' => ['section' => 'otp', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'One-tap “Continue as” on the app sign-in screen', 'help' => 'A phone that was signed in remembers the account. After signing out, the sign-in screen shows its name and photo, and one tap signs back in with no code. Works only on that same phone, and stops working after “Sign out everywhere”, a password change or a suspension. Off: everyone signs in with a code again.'],
        'otp.one_tap_days' => ['section' => 'otp', 'type' => self::TYPE_INT, 'default' => 90, 'min' => 1, 'max' => 365, 'label' => 'One-tap sign-in lasts (days)', 'help' => 'Counted from the last time the account signed in on that phone. After this the phone forgets the account and it signs in with a code.'],

        // ── Automated messaging ─────────────────────────────────────────────────────
        'messaging.journeys_enabled' => ['section' => 'messaging', 'type' => self::TYPE_BOOL, 'default' => ['config' => 'messaging.journeys.enabled', 'fallback' => false], 'label' => 'Send journey messages', 'help' => 'Master switch. Off queues messages but delivers none.', 'danger' => true],
        'messaging.quiet_start_hour' => ['section' => 'messaging', 'type' => self::TYPE_INT, 'default' => ['config' => 'messaging.journeys.quiet_hours.start', 'fallback' => 21], 'min' => 0, 'max' => 23, 'label' => 'Quiet hours start (0–23, local time)', 'help' => 'Nothing is sent between start and end; it waits until morning.'],
        'messaging.quiet_end_hour' => ['section' => 'messaging', 'type' => self::TYPE_INT, 'default' => ['config' => 'messaging.journeys.quiet_hours.end', 'fallback' => 8], 'min' => 0, 'max' => 23, 'label' => 'Quiet hours end (0–23, local time)', 'help' => ''],
        'messaging.max_attempts' => ['section' => 'messaging', 'type' => self::TYPE_INT, 'default' => ['config' => 'messaging.journeys.max_attempts', 'fallback' => 3], 'min' => 1, 'max' => 10, 'label' => 'Delivery attempts per message', 'help' => ''],
        'messaging.review_delay_hours' => ['section' => 'messaging', 'type' => self::TYPE_INT, 'default' => ['config' => 'messaging.journeys.review_delay_hours', 'fallback' => 3], 'min' => 0, 'max' => 168, 'label' => 'Review request after the booking ends (hours)', 'help' => ''],
        'messaging.horizon_days' => ['section' => 'messaging', 'type' => self::TYPE_INT, 'default' => ['config' => 'messaging.journeys.horizon_days', 'fallback' => 7], 'min' => 1, 'max' => 60, 'label' => 'Schedule messages this many days ahead', 'help' => ''],

        // ── AI ──────────────────────────────────────────────────────────────────────
        'ai.career_read' => ['section' => 'ai', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'AI career read', 'help' => 'Player profile analysis.'],
        'ai.delivery_review' => ['section' => 'ai', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'AI delivery review', 'help' => 'Video review of a ball (the most expensive feature).'],
        'ai.match_commentary' => ['section' => 'ai', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'AI innings headlines & reads', 'help' => 'The written lines in the match Insights tab. Ball-by-ball commentary never uses AI.'],
        'ai.match_insights' => ['section' => 'ai', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'AI match insights narrative', 'help' => 'The numbers still show; only the written summary stops.'],
        'ai.event_copy' => ['section' => 'ai', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'AI event description writer', 'help' => 'In the create-event wizard.'],
        'ai.partner_support' => ['section' => 'ai', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'AI partner support assistant', 'help' => ''],
        // ── ActionBoard ads (Google AdMob in the app, AdSense on the website) ─────────
        'network_ads.app_enabled' => ['section' => 'network_ads', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Show AdMob ads in the app', 'help' => 'Master switch for every AdMob spot below.'],
        'network_ads.app_feed_enabled' => ['section' => 'network_ads', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'App: ads between matches', 'help' => 'Live, Finished and Open-near-me lists.'],
        'network_ads.admob_feed_unit_id' => ['section' => 'network_ads', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 80, 'pattern' => '#^ca-app-pub-\\d+/\\d+$#', 'label' => 'AdMob NATIVE ad unit ID — match lists', 'help' => 'Create a “Native advanced” unit in AdMob. e.g. ca-app-pub-1234567890123456/1234567890. Empty = no ads in the lists.'],
        'network_ads.app_feed_every' => ['section' => 'network_ads', 'type' => self::TYPE_INT, 'default' => 5, 'min' => 2, 'max' => 50, 'label' => 'App: one ad after every N matches', 'help' => 'A list shorter than this shows no ad.'],
        'network_ads.app_home_feed_enabled' => ['section' => 'network_ads', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'App: ad posts in the Home feed', 'help' => 'A sponsored post drawn like a normal post in the ActionBoard Home feed. A Haraan sponsor in Marketing → Ads (placement “Home feed — sponsored post”) shows first.'],
        'network_ads.admob_home_feed_unit_id' => ['section' => 'network_ads', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 80, 'pattern' => '#^ca-app-pub-\d+/\d+$#', 'label' => 'AdMob NATIVE ad unit ID — Home feed', 'help' => 'Create a “Native advanced” unit in AdMob. Empty = no Google ad posts in the Home feed.'],
        'network_ads.app_home_feed_every' => ['section' => 'network_ads', 'type' => self::TYPE_INT, 'default' => 4, 'min' => 2, 'max' => 50, 'label' => 'App: one ad post after every N posts', 'help' => 'A feed shorter than this shows no ad post.'],
        'network_ads.app_match_enabled' => ['section' => 'network_ads', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'App: ad on the match screen', 'help' => 'Below the live board / summary, where the match sponsor goes. Never on the scoring keypad.'],
        'network_ads.admob_match_unit_id' => ['section' => 'network_ads', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 80, 'pattern' => '#^ca-app-pub-\\d+/\\d+$#', 'label' => 'AdMob BANNER ad unit ID — match screen', 'help' => 'Create a “Banner” unit in AdMob. Empty = no ad on the match screen.'],
        'network_ads.app_pulse_enabled' => ['section' => 'network_ads', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'App: banner on Pulse', 'help' => 'The banner strip above the sport filters on the Pulse tab. A Haraan banner in Marketing → Ads (placement “Pulse — banner strip”) shows first.'],
        'network_ads.admob_pulse_unit_id' => ['section' => 'network_ads', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 80, 'pattern' => '#^ca-app-pub-\d+/\d+$#', 'label' => 'AdMob BANNER ad unit ID — Pulse', 'help' => 'Create a “Banner” unit in AdMob. Empty = no Google ad on Pulse.'],
        'network_ads.app_actionboard_enabled' => ['section' => 'network_ads', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'App: banner at the top of the ActionBoard', 'help' => 'Under the plan banner on the Live tab. Shown to every plan except those with “No ActionBoard banner ad” in Membership plans (it ignores “No ads”). A Haraan banner in Marketing → Ads (placement “ActionBoard — top banner”) shows first.'],
        'network_ads.admob_actionboard_unit_id' => ['section' => 'network_ads', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 80, 'pattern' => '#^ca-app-pub-\d+/\d+$#', 'label' => 'AdMob BANNER ad unit ID — ActionBoard top', 'help' => 'Create a “Banner” unit in AdMob. Empty = no Google ad there.'],
        'network_ads.app_actionboard_poster_enabled' => ['section' => 'network_ads', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'App: full-screen ad on opening the ActionBoard', 'help' => 'Shown after the membership poster (or on its own when that is not due), same look: Dismiss at the top, a button that runs down as a timer. Same plan rule as the top banner — hidden for plans with “No ActionBoard banner ad” (Hero). A Haraan poster in Marketing → Ads (placement “ActionBoard — full-screen poster”) shows first.'],
        'network_ads.admob_actionboard_poster_unit_id' => ['section' => 'network_ads', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 80, 'pattern' => '#^ca-app-pub-\d+/\d+$#', 'label' => 'AdMob NATIVE ad unit ID — ActionBoard full-screen', 'help' => 'Create a “Native advanced” unit in AdMob. Empty = no Google full-screen ad.'],
        'network_ads.actionboard_poster_every_hours' => ['section' => 'network_ads', 'type' => self::TYPE_INT, 'default' => 6, 'min' => 0, 'max' => 168, 'label' => 'Full-screen ad: at most once every N hours', 'help' => 'Per phone. 0 = every time the ActionBoard opens (right after the membership poster); 24 = once a day.'],
        'network_ads.actionboard_poster_seconds' => ['section' => 'network_ads', 'type' => self::TYPE_INT, 'default' => 6, 'min' => 3, 'max' => 30, 'label' => 'Full-screen ad: closes itself after N seconds', 'help' => 'The ad has no Dismiss button — it closes on its own (or with Back) when the button’s timer runs out.'],
        'network_ads.web_enabled' => ['section' => 'network_ads', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Show AdSense ads on the website', 'help' => 'Master switch for every AdSense spot below. Turn on only after Google has approved haraan.app.'],
        'network_ads.adsense_client' => ['section' => 'network_ads', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 40, 'pattern' => '#^ca-pub-\\d{10,20}$#', 'label' => 'AdSense publisher ID', 'help' => 'e.g. ca-pub-1234567890123456. Also writes haraan.app/ads.txt for you.'],
        'network_ads.web_feed_enabled' => ['section' => 'network_ads', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Website: ad under the match lists', 'help' => 'Live and Finished tabs.'],
        'network_ads.adsense_feed_slot' => ['section' => 'network_ads', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 20, 'pattern' => '#^\\d{6,16}$#', 'label' => 'AdSense ad unit (slot) ID — match lists', 'help' => 'The data-ad-slot number of a “Display” unit, e.g. 1234567890.'],
        'network_ads.web_match_enabled' => ['section' => 'network_ads', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Website: ad on match pages', 'help' => 'Below the match content on every tab.'],
        'network_ads.adsense_match_slot' => ['section' => 'network_ads', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 20, 'pattern' => '#^\\d{6,16}$#', 'label' => 'AdSense ad unit (slot) ID — match pages', 'help' => 'The data-ad-slot number of a “Display” unit.'],
        'network_ads.ads_txt_extra' => ['section' => 'network_ads', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => '', 'max' => 2000, 'label' => 'Extra ads.txt / app-ads.txt lines', 'help' => 'Added under the Google line, e.g. for Meta Audience Network once you add it through AdMob mediation. One line each.'],

        'rewards.enabled' =>['section' => 'rewards', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Post-match rewards on', 'help' => 'Badges, weekly streaks, Bonus XP and every live program.'],
        'rewards.min_trust_to_unlock' => ['section' => 'rewards', 'type' => self::TYPE_SELECT, 'options' => ['medium' => 'Medium — both captains confirmed', 'high' => 'High — organiser verified', 'verified' => 'Verified — Haraan venue booking'], 'default' => 'medium', 'label' => 'Result trust needed to unlock money-value rewards', 'help' => 'Coupons, sponsor codes and membership trials stay locked until the result reaches this level. A match that settles lower loses them.'],
        'rewards.private_matches' => ['section' => 'rewards', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Reward private matches', 'help' => 'Private matches never earn competitive XP. Off = no rewards either.'],
        'rewards.max_grants_per_match' => ['section' => 'rewards', 'type' => self::TYPE_INT, 'default' => 6, 'min' => 1, 'max' => 50, 'label' => 'Most rewards one player gets from one match', 'help' => 'Badges and streaks are not counted.'],
        'rewards.daily_grant_cap' => ['section' => 'rewards', 'type' => self::TYPE_INT, 'default' => 20, 'min' => 1, 'max' => 500, 'label' => 'Most rewards one player gets per day', 'help' => 'Across every match. Stops farming.'],
        'rewards.grant_expiry_days' => ['section' => 'rewards', 'type' => self::TYPE_INT, 'default' => 30, 'min' => 1, 'max' => 365, 'label' => 'Days a reward waits to be claimed', 'help' => 'For rules without their own expiry.'],
        'rewards.streak_bonus_xp' => ['section' => 'rewards', 'type' => self::TYPE_INT, 'default' => 10, 'min' => 0, 'max' => 1000, 'label' => 'Bonus XP for keeping a weekly streak', 'help' => 'Given once a week when a match extends a streak to 2+ weeks. 0 = none.'],
        'rewards.celebration_enabled' => ['section' => 'rewards', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Play the celebration animation', 'help' => 'Off shows the rewards straight away.'],
        'rewards.celebration_animation_url' => ['section' => 'rewards', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 255, 'pattern' => '#^https://#', 'label' => 'Celebration animation (Lottie JSON URL)', 'help' => 'https only. Empty = the built-in animation.'],
        'rewards.rewarded_ads_enabled' => ['section' => 'rewards', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Offer “watch a video to unlock”', 'help' => 'Needs the AdMob ad unit below. Never shown to members whose plan has no ads.'],
        'rewards.admob_ad_unit_id' => ['section' => 'rewards', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 80, 'pattern' => '#^ca-app-pub-\\d+/\\d+$#', 'label' => 'AdMob rewarded ad unit ID', 'help' => 'e.g. ca-app-pub-1234567890123456/1234567890. Not a secret — it ships inside the app.'],
        'rewards.ad_daily_cap' => ['section' => 'rewards', 'type' => self::TYPE_INT, 'default' => 5, 'min' => 1, 'max' => 50, 'label' => 'Rewarded videos one player may watch per day', 'help' => ''],
        'rewards.ad_session_minutes' => ['section' => 'rewards', 'type' => self::TYPE_INT, 'default' => 30, 'min' => 5, 'max' => 240, 'label' => 'Minutes a started video has to be verified', 'help' => ''],
        'rewards.expiry_warning_hours' => ['section' => 'rewards', 'type' => self::TYPE_INT, 'default' => 48, 'min' => 1, 'max' => 720, 'label' => 'Warn before a reward expires (hours)', 'help' => ''],
        'rewards.notify_match' => ['section' => 'rewards', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Notify players when a match gives them rewards', 'help' => 'Every registered player in the match, not only the scorer.'],
        'rewards.notify_unlocked' => ['section' => 'rewards', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Notify when locked rewards unlock', 'help' => ''],
        'rewards.notify_badges' => ['section' => 'rewards', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Notify new badges', 'help' => ''],
        'rewards.notify_streak' => ['section' => 'rewards', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Notify weekly streak milestones', 'help' => ''],
        'rewards.notify_expiring' => ['section' => 'rewards', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Remind before rewards expire', 'help' => ''],
        'rewards.copy_match_title' => ['section' => 'rewards', 'type' => self::TYPE_TEXT, 'default' => 'Your match rewards are in', 'max' => 80, 'label' => 'Notification title: match rewards', 'help' => ''],
        'rewards.copy_unlocked_title' => ['section' => 'rewards', 'type' => self::TYPE_TEXT, 'default' => 'Rewards unlocked', 'max' => 80, 'label' => 'Notification title: rewards unlocked', 'help' => ''],
        'rewards.copy_badge_title' => ['section' => 'rewards', 'type' => self::TYPE_TEXT, 'default' => 'New badge unlocked', 'max' => 80, 'label' => 'Notification title: new badge', 'help' => ''],
        'rewards.copy_streak_title' => ['section' => 'rewards', 'type' => self::TYPE_TEXT, 'default' => 'Weekly streak going strong', 'max' => 80, 'label' => 'Notification title: streak', 'help' => ''],
        'rewards.copy_expiring_title' => ['section' => 'rewards', 'type' => self::TYPE_TEXT, 'default' => 'A reward is about to expire', 'max' => 80, 'label' => 'Notification title: expiring reward', 'help' => ''],

        // ── Location targeting (docs/location-rewards-design.md) ────────────────────
        // Off by default: with this off, a program's zones are ignored and every program fires
        // exactly where it does today.
        'rewards.geo_enabled' => ['section' => 'rewards', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Target rewards by location', 'help' => 'Let a program be limited to zones drawn in /control → Rewards → Zones. Off = every program reaches every match, as today.'],
        'rewards.geo_require_coordinates' => ['section' => 'rewards', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Only reward matches with a real location fix', 'help' => 'On, a match carrying only place names never satisfies a zone. Off lets older and private matches match an area zone by name.'],
        'rewards.geo_max_zone_radius_km' => ['section' => 'rewards', 'type' => self::TYPE_FLOAT, 'default' => 50.0, 'min' => 0.1, 'max' => 2000, 'label' => 'Largest radius a zone may use (km)', 'help' => 'Stops a “local” zone quietly being drawn around half the country.'],
        'rewards.geo_default_radius_km' => ['section' => 'rewards', 'type' => self::TYPE_FLOAT, 'default' => 5.0, 'min' => 0.1, 'max' => 2000, 'label' => 'Radius a new zone starts with (km)', 'help' => ''],
        'rewards.geo_tighter_zone_wins' => ['section' => 'rewards', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'A tighter zone beats a wider one', 'help' => 'Within the same priority, a 3 km offer is tried before a national one. Affects order only, never who is eligible.'],
        'rewards.geo_min_trust_for_zone_money' => ['section' => 'rewards', 'type' => self::TYPE_SELECT, 'options' => ['medium' => 'Medium — both captains confirmed', 'high' => 'High — organiser verified', 'verified' => 'Verified — Haraan venue booking'], 'default' => 'high', 'label' => 'Result trust needed to unlock a location-targeted money reward', 'help' => 'Applies on top of the normal unlock level, for coupons, sponsor codes and trials won from a zone-targeted program. A spoofed location is worth nothing until the result is this trusted.'],
        'rewards.geo_ground_grants_per_day' => ['section' => 'rewards', 'type' => self::TYPE_INT, 'default' => 25, 'min' => 1, 'max' => 5000, 'label' => 'Most location-targeted rewards from one ground per day', 'help' => 'Across every player. Stops one group playing all weekend at one turf from draining a sponsor’s city budget.'],

        // ── Partner Home insights ───────────────────────────────────────────────────
        'partner_web_app.fast_app' => ['section' => 'partner_web_app', 'type' => self::TYPE_BOOL, 'default' => false, 'label' => 'Fast phone app (iPhone web app)', 'help' => 'On: partners on a phone, and the iPhone Home Screen app, open /partner/app: one page that switches screens instantly and remembers what it loaded, like the Android app. Off: the phone keeps the console with the app look on top. Desktop is never affected. Turn off to roll back instantly.'],
        'partner_web_app.install_prompt' => ['section' => 'partner_web_app', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show the “Add to Home Screen” guide', 'help' => 'Partners who open the console in an iPhone browser are shown how to install it. Off: no guide; partners can still add it themselves.'],
        'partner_web_app.install_reshow_days' => ['section' => 'partner_web_app', 'type' => self::TYPE_INT, 'default' => 7, 'min' => 1, 'max' => 90, 'label' => 'Ask again after (days)', 'help' => 'When a partner closes the guide, it stays hidden on that phone this long.'],
        'partner_web_app.push_enabled' => ['section' => 'partner_web_app', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Booking alerts in the web app', 'help' => 'New-booking and cancellation notifications to partners who turned alerts on in the installed web app (iPhone) or a desktop browser. Off: no web alerts are sent and the “Turn on alerts” prompt is hidden. The Android app is not affected.'],
        'partner_web_app.push_prompt' => ['section' => 'partner_web_app', 'type' => self::TYPE_TEXT, 'default' => 'Get a notification on this phone the moment a court is booked or cancelled.', 'max' => 160, 'label' => '“Turn on alerts” prompt text', 'help' => 'Shown above the Turn on button.'],
        'partner_web_app.download_footer' => ['section' => 'partner_web_app', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show “Get the Partner app” on the sign-in page', 'help' => 'The footer under the partner sign-in form: a scan-to-phone QR code on computers, and an install button on phones (Android download, or the iPhone Home Screen steps).'],
        'partner_web_app.download_title' => ['section' => 'partner_web_app', 'type' => self::TYPE_TEXT, 'default' => 'Run your venue from your phone', 'max' => 60, 'label' => 'App footer heading', 'help' => ''],
        'partner_web_app.download_sub' => ['section' => 'partner_web_app', 'type' => self::TYPE_TEXT, 'default' => 'A ping the moment a court is booked, today’s courts at a glance, and walk-ins billed at the desk.', 'max' => 140, 'label' => 'App footer line', 'help' => 'One sentence under the heading.'],
        'partner_web_app.android_url' => ['section' => 'partner_web_app', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 255, 'pattern' => '#^https://#', 'label' => 'Partner Android app link', 'help' => 'Play Store page or a hosted .apk, must be https. Empty: the Android button is hidden and only the iPhone option shows.'],
        'partner_web_app.android_note' => ['section' => 'partner_web_app', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 40, 'label' => 'Android button small print', 'help' => 'e.g. “Version 1.4 · 18 MB”. Empty: none shown.'],
        'partner_onboarding.enabled' => ['section' => 'partner_onboarding', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Accept new applications', 'help' => 'Off: the form shows the message below instead, and nothing can be submitted.'],
        'partner_onboarding.closed_message' => ['section' => 'partner_onboarding', 'type' => self::TYPE_TEXT, 'default' => 'We’re not taking new partners this week. Write to partners@haraan.app and we’ll get back to you.', 'max' => 200, 'label' => 'Message when applications are off', 'help' => ''],
        'partner_onboarding.headline' => ['section' => 'partner_onboarding', 'type' => self::TYPE_TEXT, 'default' => 'Put your courts on Haraan', 'max' => 60, 'label' => 'Form headline', 'help' => ''],
        'partner_onboarding.subline' => ['section' => 'partner_onboarding', 'type' => self::TYPE_TEXT, 'default' => 'Answer the same questions we ask when we list a venue — name, location, courts and prices, hours, photos. A person from Haraan calls you back and puts it live with you.', 'max' => 200, 'label' => 'Line under the headline', 'help' => ''],
        'partner_onboarding.sports' => ['section' => 'partner_onboarding', 'type' => self::TYPE_TEXT, 'default' => 'Cricket, Football, Badminton, Pickleball, Basketball, Tennis, Volleyball', 'max' => 400, 'pattern' => '/^\s*[^,]+(\s*,\s*[^,]+)*\s*$/', 'label' => 'Sports applicants can pick', 'help' => 'Comma separated, in the order shown. Applicants can also type their own. Keep the names the same as the venue sport picker so the draft venue gets the right icons.'],
        'partner_onboarding.callback_hours' => ['section' => 'partner_onboarding', 'type' => self::TYPE_INT, 'default' => 24, 'min' => 1, 'max' => 168, 'label' => 'We call back within (hours)', 'help' => 'Promised on the form and on the thank-you screen. Keep it to a number the team actually meets.'],
        'partner_onboarding.success_title' => ['section' => 'partner_onboarding', 'type' => self::TYPE_TEXT, 'default' => 'Application received', 'max' => 60, 'label' => 'Thank-you heading', 'help' => ''],
        'partner_onboarding.success_body' => ['section' => 'partner_onboarding', 'type' => self::TYPE_TEXT, 'default' => 'Keep your phone close. We’ll call from a Haraan number to walk through your listing, pricing and payouts.', 'max' => 240, 'label' => 'Thank-you line', 'help' => ''],
        'partner_onboarding.ask_payouts' => ['section' => 'partner_onboarding', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Ask for bank and UPI details', 'help' => 'Adds a Payouts step. Owners can still choose to share them on the call. Off: the step is skipped. Details go to the partner’s settlement account (unverified) when you create the partner.'],
        'partner_onboarding.banks' => ['section' => 'partner_onboarding', 'type' => self::TYPE_TEXT, 'default' => 'State Bank of India, HDFC Bank, ICICI Bank, Axis Bank, Kotak Mahindra Bank, Punjab National Bank, Bank of Baroda, Canara Bank, Union Bank of India, Indian Bank, Indian Overseas Bank, Bank of India, Central Bank of India, Bank of Maharashtra, UCO Bank, Punjab & Sind Bank, IDBI Bank, Yes Bank, IndusInd Bank, Federal Bank, IDFC FIRST Bank, Bandhan Bank, RBL Bank, AU Small Finance Bank, Karnataka Bank, South Indian Bank, Karur Vysya Bank, City Union Bank, Tamilnad Mercantile Bank, DBS Bank India, Andhra Pradesh Grameena Vikas Bank, Saptagiri Grameena Bank', 'max' => 1500, 'pattern' => '/^\s*[^,]+(\s*,\s*[^,]+)*\s*$/', 'label' => 'Banks applicants can pick', 'help' => 'Comma separated, in the order shown. Owners can also type a bank that is not listed.'],
        'partner_onboarding.whatsapp_confirm' => ['section' => 'partner_onboarding', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Send a WhatsApp confirmation', 'help' => 'Applicants get their reference number on WhatsApp, on the number they chose for updates. Uses the “Partner application received” template — it only sends once WhatsApp has approved it (Platform → Templates).'],
        'partner_onboarding.login_link' => ['section' => 'partner_onboarding', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show “Apply to become a partner” on the partner sign-in page', 'help' => 'A link under the sign-in form for owners who don’t have an account yet.'],
        // ── Venue discovery ─────────────────────────────────────────────────────────
        'venue_discovery.state' => ['section' => 'venue_discovery', 'type' => self::TYPE_TEXT, 'default' => 'Andhra Pradesh', 'max' => 60, 'label' => 'Main state', 'help' => 'Only places Google puts in this state are kept for the cities below.'],
        'venue_discovery.cities' => ['section' => 'venue_discovery', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => 'Visakhapatnam, Vijayawada, Guntur, Tirupati, Nellore, Rajahmundry, Kakinada, Kurnool, Kadapa, Anantapur, Eluru, Ongole', 'max' => 2000, 'pattern' => '/^\s*[^,]+(\s*,\s*[^,]+)*\s*$/', 'label' => 'Cities in the main state', 'help' => 'Comma separated. Each one is offered in Venues → Discovery → Find venues.'],
        'venue_discovery.more_states' => ['section' => 'venue_discovery', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => "Telangana: Hyderabad, Warangal, Karimnagar, Khammam, Nizamabad, Mahbubnagar, Nalgonda, Siddipet\nKarnataka: Bengaluru, Mysuru, Mangaluru, Hubballi, Belagavi, Davanagere, Shivamogga, Tumakuru\nTamil Nadu: Chennai, Coimbatore, Madurai, Tiruchirappalli, Salem, Tiruppur, Erode, Vellore, Hosur, Tirunelveli\nKerala: Kochi, Thiruvananthapuram, Kozhikode, Thrissur, Kollam, Kannur, Palakkad, Kottayam", 'max' => 3000, 'label' => 'More states', 'help' => 'One state per line: State: city, city, city. Each state gets its own page (haraan.app/venues/telangana) and its cities are offered in Find venues.'],
        'venue_discovery.areas' => ['section' => 'venue_discovery', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => "Hyderabad: Kukatpally, Madhapur, Gachibowli, Manikonda, Miyapur, Kondapur, Nizampet, Jubilee Hills, Serilingampally, Amberpet, Sainikpuri, Nagole, Alwal, Kompally, Attapur, Tolichowki, Banjara Hills, Secunderabad, Meerpet, Vanasthalipuram, Gandipet, Uppal, Bachupally, Shamshabad\nBengaluru: Koramangala, HSR Layout, Indiranagar, Whitefield, Marathahalli, Bellandur, Sarjapur Road, Electronic City, JP Nagar, Jayanagar, BTM Layout, Bannerghatta Road, Kanakapura Road, Rajarajeshwari Nagar, Nagarbhavi, Vijayanagar, Rajajinagar, Malleshwaram, Yeshwanthpur, Yelahanka, Hebbal, RT Nagar, Horamavu, KR Puram, Mahadevapura, Varthur, Banashankari, Thanisandra\nChennai: T Nagar, Anna Nagar, Adyar, Velachery, Medavakkam, Madipakkam, Mylapore, Guindy, Sholinganallur, Valasaravakkam, Porur, Thoraipakkam, Pallikaranai, Nungambakkam, Kilpauk, Ambattur, Avadi, Perungudi, Chromepet, Selaiyur, Tambaram, Perambur, Mogappair, Injambakkam\nKochi: Kakkanad, Kalamassery, Edappally, Thrippunithura, Kaloor, Fort Kochi, Kadavanthra, Vyttila, Aluva, Palarivattom", 'max' => 3000, 'label' => 'Big cities: also search area by area', 'help' => 'One city per line: City: area, area. Google stops at 60 places a search, so one search cannot cover a big city. Each area costs the phrases below × the pages above.'],
        'venue_discovery.area_terms' => ['section' => 'venue_discovery', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => "Cricket | box cricket\nFootball | football turf\nBadminton | badminton court\nPickleball | pickleball court\n | sports arena", 'max' => 1000, 'label' => 'What to search for in each area', 'help' => 'One search per line: Sport | phrase, as above.'],
        'venue_discovery.google_only_photos' => ['section' => 'venue_discovery', 'type' => self::TYPE_INT, 'default' => 5, 'min' => 0, 'max' => 10, 'label' => 'Cities Playo does not cover: photos needed', 'help' => 'Where Playo has no venues to check against, a venue is listed from Google alone if it has at least this many photos, a sport in its name and a phone number. 0 leaves those cities in the review list.'],
        'venue_discovery.min_photos' => ['section' => 'venue_discovery', 'type' => self::TYPE_INT, 'default' => 1, 'min' => 0, 'max' => 10, 'label' => 'Photos a venue needs before it can be listed', 'help' => 'Counted on its Google listing. A venue with fewer stays in the review list. 0 lists venues without photos. Venues found before this was counted are not blocked.'],
        'venue_discovery.terms' => ['section' => 'venue_discovery', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => "Cricket | box cricket\nCricket | cricket turf\nCricket | cricket nets\nFootball | football turf\nFootball | futsal\nBadminton | badminton court\nPickleball | pickleball court\nTennis | tennis court\nBasketball | basketball court\nVolleyball | volleyball court\n | sports arena\n | sports complex", 'max' => 2000, 'label' => 'What to search for', 'help' => 'One search per line: Sport | phrase. The city is added for you (“box cricket in Guntur”). Leave the sport empty for a general phrase. Each line is one paid Google search per page, per city.'],
        'venue_discovery.pages' => ['section' => 'venue_discovery', 'type' => self::TYPE_INT, 'default' => 2, 'min' => 1, 'max' => 3, 'label' => 'Result pages per search', 'help' => 'Google returns 20 places a page, 3 pages at most. More pages finds more venues and costs more searches.'],
        'venue_discovery.crosscheck_playo' => ['section' => 'venue_discovery', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Check each place against Playo', 'help' => 'Reads Playo’s public sitemap and city page once a day and marks the places that are also listed there. Only the yes/no and the link are kept — none of Playo’s text or photos.'],
        'venue_discovery.public_pages' => ['section' => 'venue_discovery', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show listed venues on the website', 'help' => 'On: an approved place has its own page and appears under the bookable venues on its city page, marked “Not on Haraan yet”. Off: listed venues are hidden everywhere and their links return Not found.'],
        'venue_discovery.google_photos' => ['section' => 'venue_discovery', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show the venue’s Google photos on listed pages', 'help' => 'Up to 6 photos from the venue’s own Google Maps listing, each with the photographer’s name as Google requires. They are shown from Google and refreshed every 30 days, not copied into Haraan — when the owner joins, their own photos replace them. Each photo is one paid Google request a month.'],
        'venue_discovery.requests_enabled' => ['section' => 'venue_discovery', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Let players ask to book a listed venue', 'help' => 'The “Ask to book here” form on a listed venue’s page. The count shows in Venues → Discovery → Requests.'],
        'venue_discovery.index_pages' => ['section' => 'venue_discovery', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Let Google index listed venue pages', 'help' => 'Only pages with an address, a map pin and a sport are offered to Google; the rest stay out of search until someone fills them in. Off: no listed venue page is indexed.'],
        'venue_discovery.city_limit' => ['section' => 'venue_discovery', 'type' => self::TYPE_INT, 'default' => 200, 'min' => 6, 'max' => 300, 'label' => 'Most listed venues on a city page', 'help' => ''],
        // ── Venue photos ────────────────────────────────────────────────────────────
        'venue_photos.check_uploads' => ['section' => 'venue_photos', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Check new venue photos', 'help' => 'On: /control refuses a venue photo that is too small or taller than it is wide, and says why. Off: any JPG, PNG or WebP is accepted.'],
        'venue_photos.min_width' => ['section' => 'venue_photos', 'type' => self::TYPE_INT, 'default' => 1200, 'min' => 400, 'max' => 4000, 'label' => 'Smallest photo width (px)', 'help' => 'Photos are shown up to about 1600 px wide on phones and desktops, so narrower ones look soft. Photos sent through WhatsApp arrive at 1280 px or less.'],
        'venue_photos.min_height' => ['section' => 'venue_photos', 'type' => self::TYPE_INT, 'default' => 600, 'min' => 300, 'max' => 3000, 'label' => 'Smallest photo height (px)', 'help' => 'The venue hero is cropped to fill a wide frame, so a short, letterbox-shaped photo gets stretched.'],
        'venue_photos.require_landscape' => ['section' => 'venue_photos', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Photos must be landscape', 'help' => 'Venue photos are shown wide. A portrait photo or poster is cropped to a thin middle slice. The admin can still crop one wide in the upload editor.'],
        'venue_photos.partner_warning' => ['section' => 'venue_photos', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Warn venue owners on the Become-a-partner form', 'help' => 'Marks a photo that fails the checks above and asks for a better one. The owner can still send it, so an application is never lost over a photo.'],

        'partner_insights.enabled' => ['section' => 'partner_insights', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show insights on partner Home', 'help' => 'Off: the partner app hides the This week, Busy hours and Tomorrow cards.'],
        'partner_insights.heatmap_weeks' => ['section' => 'partner_insights', 'type' => self::TYPE_INT, 'default' => 4, 'min' => 1, 'max' => 12, 'label' => 'Busy-hours window (weeks)', 'help' => 'How many past weeks the busy-hours grid averages over.'],
        'partner_insights.quiet_fill_percent' => ['section' => 'partner_insights', 'type' => self::TYPE_INT, 'default' => 25, 'min' => 1, 'max' => 90, 'label' => 'Quiet hour below (% full)', 'help' => 'An hour booked less than this share of the time is called quiet, and the partner is offered an off-peak price for it.'],
        'partner_insights.min_bookings' => ['section' => 'partner_insights', 'type' => self::TYPE_INT, 'default' => 5, 'min' => 1, 'max' => 500, 'label' => 'Bookings needed before naming quiet hours', 'help' => 'Below this many court-hours booked in the window, a new venue is not told that every hour is quiet.'],
        'partner_insights.share_message' => ['section' => 'partner_insights', 'type' => self::TYPE_TEXT, 'default' => 'Courts open tomorrow at {venue}: {times}. Book on Haraan: {link}', 'max' => 300, 'label' => 'Tomorrow’s open-slots share message', 'help' => 'Sent from the partner’s phone when they tap Share on WhatsApp. {venue}, {times} and {link} are filled in.'],
        'partner_insights.milestones' => ['section' => 'partner_insights', 'type' => self::TYPE_TEXT, 'default' => '1,10,25,50,100,250,500,1000,2500,5000,10000', 'max' => 200, 'pattern' => '/^\s*\d+(\s*,\s*\d+)*\s*$/', 'label' => 'Booking milestones', 'help' => 'Booking counts a venue is congratulated on, comma separated, smallest first. The next one shows as a progress bar on partner Home.'],

        // ── WhatsApp booking bot ────────────────────────────────────────────────────
        'whatsapp_bot.enabled' => ['section' => 'whatsapp_bot', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Booking bot on', 'help' => 'Off: messages still reach venue desks, but nobody is walked through a booking.', 'danger' => true],
        'whatsapp_bot.radius_km' => ['section' => 'whatsapp_bot', 'type' => self::TYPE_INT, 'default' => 25, 'min' => 1, 'max' => 200, 'label' => 'Search radius (km)', 'help' => 'Venues farther than this from the shared location are not offered. The nearest 10 are listed.'],
        'whatsapp_bot.hold_minutes' => ['section' => 'whatsapp_bot', 'type' => self::TYPE_INT, 'default' => 10, 'min' => 3, 'max' => 60, 'label' => 'Court hold while the customer pays (minutes)', 'help' => 'Keep it longer than a UPI payment takes.'],
        'whatsapp_bot.pause_hours' => ['section' => 'whatsapp_bot', 'type' => self::TYPE_INT, 'default' => 2, 'min' => 0, 'max' => 72, 'label' => 'Pause after staff reply (hours)', 'help' => 'When venue staff reply in the WhatsApp Desk, the bot stays quiet for that customer this long. The customer can type “menu” to bring it back.'],
        'whatsapp_bot.session_minutes' => ['section' => 'whatsapp_bot', 'type' => self::TYPE_INT, 'default' => 30, 'min' => 5, 'max' => 1440, 'label' => 'Forget an unfinished booking after (minutes)', 'help' => 'A customer who comes back later starts again from the location step.'],
        'whatsapp_bot.greeting' => ['section' => 'whatsapp_bot', 'type' => self::TYPE_TEXT, 'default' => 'Hi! Book a court near you on Haraan. Share your location and we’ll show the venues closest to you.', 'max' => 500, 'label' => 'Greeting (asks for the location)', 'help' => ''],
        'whatsapp_bot.no_venues' => ['section' => 'whatsapp_bot', 'type' => self::TYPE_TEXT, 'default' => 'We don’t have a venue on Haraan near that location yet. Try sharing a different location.', 'max' => 300, 'label' => 'When no venue is near', 'help' => ''],
        'whatsapp_bot.handoff' => ['section' => 'whatsapp_bot', 'type' => self::TYPE_TEXT, 'default' => 'Sure — someone from the venue will reply here. Type “menu” any time to book again.', 'max' => 300, 'label' => 'When the customer asks for a person', 'help' => ''],

        'ai.daily_call_budget' => ['section' => 'ai', 'type' => self::TYPE_INT, 'default' => 0, 'min' => 0, 'max' => 1000000, 'label' => 'Most AI calls per day, whole platform', 'help' => '0 = no cap. Once reached, AI features fall back until midnight (IST).'],

        // ── ActionBoard Home feed ───────────────────────────────────────────────────
        'home_feed.enabled' => ['section' => 'home_feed', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Home feed is on', 'help' => 'Off: the feed shows the message below instead of posts. Profiles keep their own Posts grid.'],
        'home_feed.off_message' => ['section' => 'home_feed', 'type' => self::TYPE_TEXT, 'default' => 'The Home feed is taking a short break. Check back soon.', 'max' => 200, 'label' => 'Message while the feed is off', 'help' => ''],
        'home_feed.posting_enabled' => ['section' => 'home_feed', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Players can create posts', 'help' => 'Off: nobody can post. Existing posts stay up.'],
        'home_feed.comments_enabled' => ['section' => 'home_feed', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Players can comment', 'help' => 'Off: no new comments. Existing comments stay readable.'],
        'home_feed.stories_enabled' => ['section' => 'home_feed', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show the stories strip', 'help' => 'The row of round player bubbles above the posts.'],
        'home_feed.ordering' => ['section' => 'home_feed', 'type' => self::TYPE_SELECT, 'options' => ['newest' => 'Newest first', 'popular' => 'Popular recently (likes and comments, fading with age)'], 'default' => 'newest', 'label' => 'Order of posts', 'help' => 'Pinned posts always come first, then featured posts are lifted.'],
        'home_feed.window_days' => ['section' => 'home_feed', 'type' => self::TYPE_INT, 'default' => 0, 'min' => 0, 'max' => 3650, 'label' => 'Only posts from the last N days', 'help' => '0 = no age limit. Pinned posts show whatever their age.'],
        'home_feed.page_size' => ['section' => 'home_feed', 'type' => self::TYPE_INT, 'default' => 100, 'min' => 10, 'max' => 200, 'label' => 'Posts per feed load', 'help' => ''],
        'home_feed.max_per_author' => ['section' => 'home_feed', 'type' => self::TYPE_INT, 'default' => 0, 'min' => 0, 'max' => 100, 'label' => 'Most posts from one player per feed load', 'help' => '0 = no cap. Stops one very active account filling the feed.'],
        'home_feed.max_pinned' => ['section' => 'home_feed', 'type' => self::TYPE_INT, 'default' => 3, 'min' => 0, 'max' => 10, 'label' => 'Most pinned posts at the top', 'help' => 'The newest pins win when more are pinned.'],
        'home_feed.auto_hide_reports' => ['section' => 'home_feed', 'type' => self::TYPE_INT, 'default' => 5, 'min' => 0, 'max' => 1000, 'label' => 'Hide a post automatically after this many reports', 'help' => 'Counts different players. The post waits in Reported posts for a moderator. 0 = never hide automatically. Featured and pinned posts are never auto-hidden.'],
        'home_feed.daily_post_limit' => ['section' => 'home_feed', 'type' => self::TYPE_INT, 'default' => 0, 'min' => 0, 'max' => 500, 'label' => 'Most posts one player may create a day', 'help' => '0 = no limit.'],
        'home_feed.min_account_age_hours' => ['section' => 'home_feed', 'type' => self::TYPE_INT, 'default' => 0, 'min' => 0, 'max' => 8760, 'label' => 'New accounts wait this many hours before posting or commenting', 'help' => '0 = no wait. Slows down throwaway spam accounts.'],
        'home_feed.max_images' => ['section' => 'home_feed', 'type' => self::TYPE_INT, 'default' => 10, 'min' => 1, 'max' => 10, 'label' => 'Most photos in one post', 'help' => ''],
        'home_feed.blocked_words' => ['section' => 'home_feed', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => '', 'max' => 2000, 'label' => 'Blocked words', 'help' => 'One word or phrase per line, or separated by commas. A caption or comment containing one is refused. Not case-sensitive.'],
        'player_cards.live_enabled' => ['section' => 'player_cards', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show on the Live tab', 'help' => 'Above the live matches.'],
        'player_cards.home_enabled' => ['section' => 'player_cards', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show on the Home feed', 'help' => 'Under the stories strip.'],
        'player_cards.title' => ['section' => 'player_cards', 'type' => self::TYPE_TEXT, 'default' => 'Players to follow', 'max' => 40, 'label' => 'Row heading', 'help' => ''],
        'player_cards.count' => ['section' => 'player_cards', 'type' => self::TYPE_INT, 'default' => 10, 'min' => 3, 'max' => 30, 'label' => 'Most cards in the row', 'help' => ''],
        'player_cards.order' => ['section' => 'player_cards', 'type' => self::TYPE_SELECT, 'options' => ['runs' => 'Most runs', 'wickets' => 'Most wickets', 'all_round' => 'Runs + wickets (a wicket counts as 20 runs)', 'xp' => 'Ranked XP', 'matches' => 'Most matches'], 'default' => 'all_round', 'label' => 'Order of cards', 'help' => 'Orders the players the viewer has no link to (after pinned, people they may know and popular players).'],
        'player_cards.photo_only' => ['section' => 'player_cards', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Only players with a profile photo', 'help' => 'A card is mostly the photo; without one it is an initial on a plain tile. Pinned players show either way.'],
        'player_cards.min_matches' => ['section' => 'player_cards', 'type' => self::TYPE_INT, 'default' => 1, 'min' => 0, 'max' => 500, 'label' => 'Strangers: played at least this many matches', 'help' => '0 = anyone. Only for players the viewer has no link to — contacts, mutuals and popular players show either way, and so do pinned ones.'],
        'player_cards.mix' => ['section' => 'player_cards', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show a fresh mix on every refresh', 'help' => 'Each load picks a different handful from each group (people they may know, popular, newcomers, others), so pulling to refresh brings new faces. Off = always the same top players.'],
        'player_cards.new_days' => ['section' => 'player_cards', 'type' => self::TYPE_INT, 'default' => 14, 'min' => 0, 'max' => 365, 'label' => 'Newcomers: joined in the last this many days', 'help' => 'New players get a spot right after popular players, even before their first match. 0 = no newcomer spot.'],
        'player_cards.popular_min_followers' => ['section' => 'player_cards', 'type' => self::TYPE_INT, 'default' => 3, 'min' => 0, 'max' => 100000, 'label' => 'Popular = at least this many followers', 'help' => 'Popular players come right after the people the viewer may know. 0 = skip the popular group.'],
        'player_cards.hide_followed' => ['section' => 'player_cards', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Hide players the viewer already follows', 'help' => 'Pinned players show either way.'],
        'player_cards.pinned' => ['section' => 'player_cards', 'type' => self::TYPE_TEXT, 'default' => '', 'max' => 500, 'label' => 'Pinned players', 'help' => 'Player IDs (HRN…) or @handles, separated by commas, in the order they should appear first.'],
        'saved_teams.enabled' => ['section' => 'saved_teams', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Players can save and reuse teams', 'help' => 'Off: Create Match shows no team search and no Save team button. Teams already saved are kept.'],
        'saved_teams.max_per_player' => ['section' => 'saved_teams', 'type' => self::TYPE_INT, 'default' => 30, 'min' => 1, 'max' => 500, 'label' => 'Teams one player may keep', 'help' => 'Counts the teams they made. Teams they only play in do not count.'],
        'saved_teams.max_players' => ['section' => 'saved_teams', 'type' => self::TYPE_INT, 'default' => 30, 'min' => 2, 'max' => 60, 'label' => 'Most players in one saved team', 'help' => 'A squad bigger than the match needs is fine: the creator picks who plays.'],
        'player_avatar.made_by' => ['section' => 'player_avatar', 'type' => self::TYPE_SELECT, 'options' => ['hand' => 'Our team, by hand — no AI image cost', 'ai' => 'Haraan AI, by itself — about Rs 12 per picture'], 'default' => 'hand', 'label' => 'Who makes the avatar', 'help' => 'By hand: the player’s photo waits in /control → Player avatars with the prompt; you upload the finished picture and the player is notified. AI: it is made in a minute or two with the image model below.'],
        'player_avatar.enabled' => ['section' => 'player_avatar', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Make avatars', 'help' => 'Off: no new avatars are made and profile setup does not ask for a face photo. Avatars already made still show.'],
        'player_avatar.required' => ['section' => 'player_avatar', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Face photo required in profile setup', 'help' => 'New players cannot finish their profile without a front-face photo. Players who already have a profile are asked on their own profile instead.'],
        'player_avatar.one_time' => ['section' => 'player_avatar', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Avatar can be made only once', 'help' => 'Off: players can make a new avatar any time (each one is a paid AI call).'],
        'player_avatar.face_check' => ['section' => 'player_avatar', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Check the photo is one clear front face', 'help' => 'Turns away group photos, sunglasses, side-on faces, drawings and dark photos with a line saying why.'],
        'player_avatar.logo_on_kit' => ['section' => 'player_avatar', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Haraan H on the shirt', 'help' => 'The real H mark is sent with the photo and placed on the chest.'],
        'player_avatar.model' => ['section' => 'player_avatar', 'type' => self::TYPE_TEXT, 'default' => 'gemini-3-pro-image', 'max' => 80, 'label' => 'Image model', 'help' => 'A Gemini image model name. gemini-3-pro-image keeps the face closest to the real player (costs more, made once per player); gemini-3.1-flash-image is cheaper but drifts more.'],
        'player_avatar.kit_colour' => ['section' => 'player_avatar', 'type' => self::TYPE_TEXT, 'default' => 'bright royal blue', 'max' => 60, 'label' => 'Shirt colour', 'help' => 'Fills {kit} in the prompt.'],
        'player_avatar.background' => ['section' => 'player_avatar', 'type' => self::TYPE_TEXT, 'default' => 'deep navy blue (#0D2B4A)', 'max' => 60, 'label' => 'Background', 'help' => 'Fills {background} in the prompt. Keep it the same colour as the profile header band so the avatar sits on it like a cut-out.'],
        'player_avatar.prompt' => ['section' => 'player_avatar', 'type' => self::TYPE_TEXT, 'default' => 'Repaint the person in this photo as a cricket-app player avatar: a stylised DIGITAL PAINTING of their head and shoulders, like the player portraits in cricket score apps. Style: clean semi-realistic digital art, clearly illustrated, not a photo - smooth painted skin with soft airbrushed shading, simple soft highlights, crisp clean outlines. Every part is repainted, face included; no photo texture, pores or noise may remain. LIKENESS COMES FIRST: it must be the SAME person, recognisable at once by anyone who knows them. Copy the face from the photo feature by feature - the exact face shape and WIDTH (a broad or round face stays broad), cheeks, jaw and chin, skin tone, eye shape, eyebrows, nose, lips, ears, hairline and hairstyle, and age. Keep their facial hair exactly as it is: a moustache with stubble stays a moustache with stubble - never add, fill in, trim or shape a beard. Keep their own expression from the photo; if they are not smiling, at most a slight closed-mouth smile, never a toothy grin. Do not lighten or darken the skin, slim the face, make them younger, beautify them or turn them into someone else. Facing the camera, centred, head and the top of the shoulders, the shoulders reaching the bottom edge. Clothes: a {sport} team polo jersey in {kit} with a near-black contrasting collar. Background: perfectly plain flat {background}, no gradient, shadow or texture. No 3D render, no cartoon, emoji or chibi look, no frame, no text, no watermark.', 'max' => 2000, 'multiline' => true, 'label' => 'Prompt', 'help' => '{kit}, {background} and {sport} are filled in. Keep “the SAME person… keep their exact face” in it — that is what makes the avatar look like the player. The style part (digital painting, outlines, collar) is what makes it look like a cricket-app portrait rather than a photo.'],
        'player_avatar.logo_prompt' => ['section' => 'player_avatar', 'type' => self::TYPE_TEXT, 'default' => 'The second image is the Haraan logo, a letter H. Print it SMALL (about one twelfth of the picture’s width) in white on the jersey’s upper chest, just below the collar on the right-hand side of the picture (the player’s left chest), flat on the fabric. Copy its shape exactly; add no other logo or text.', 'max' => 600, 'multiline' => true, 'label' => 'Logo instruction', 'help' => 'Added to the prompt when “Haraan H on the shirt” is on.'],
        'player_profile.career_path_enabled' => ['section' => 'player_profile', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show the career path card', 'help' => 'Under the profile actions: earned tags and the next milestones with progress.'],
        'player_profile.tags_enabled' => ['section' => 'player_profile', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Earned tags', 'help' => 'Labels like Hard hitter or Goal scorer, worked out from the player’s figures with the rules below.'],
        'player_profile.tags_max' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 6, 'min' => 1, 'max' => 12, 'label' => 'Most tags shown', 'help' => 'The profile shows the first two; a + pill opens the rest.'],
        'player_profile.next_goals' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 3, 'min' => 1, 'max' => 6, 'label' => 'Next milestones shown', 'help' => 'The locked badges the player is closest to (from Rewards → Badges).'],
        'player_profile.trophies_enabled' => ['section' => 'player_profile', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Trophies tab', 'help' => 'Match awards on the profile. Decided from each finished match’s scorecard; a tie gives the award to everyone tied.'],
        'player_profile.trophies_match_window' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 300, 'min' => 10, 'max' => 2000, 'label' => 'Trophies: matches looked at', 'help' => 'The player’s most recent finished matches checked for awards.'],
        'player_profile.trophy_min_runs' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 10, 'min' => 1, 'max' => 200, 'label' => 'Best batter: at least this many runs', 'help' => 'Below it, top score of the match earns no trophy.'],
        'player_profile.trophy_min_wickets' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 1, 'min' => 1, 'max' => 10, 'label' => 'Best bowler: at least this many wickets', 'help' => ''],
        'player_profile.badges_enabled' => ['section' => 'player_profile', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Badges tab', 'help' => 'Milestone ladders per sport. Badges, thresholds and names are in Rewards → Badges.'],
        'player_profile.views_enabled' => ['section' => 'player_profile', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Count profile views', 'help' => 'One view per person per profile per day; the owner looking at their own profile never counts.'],
        'player_profile.views_public' => ['section' => 'player_profile', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show the views count to other players', 'help' => 'Off: only the profile’s owner sees how many people viewed it.'],
        'player_profile.tags_min_matches' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 50, 'min' => 1, 'max' => 1000, 'label' => 'Tags unlock after this many matches', 'help' => 'No style tag shows in a sport until the player has played this many matches in it. Before that the profile owner sees how many are left.'],
        // Cricket batting — runs and strike rate.
        'player_profile.tag_hard_hitter_strike_rate' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 150, 'min' => 50, 'max' => 400, 'label' => 'Hard hitter: strike rate at least', 'help' => ''],
        'player_profile.tag_hard_hitter_min_balls' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 250, 'min' => 6, 'max' => 5000, 'label' => 'Hard hitter: over at least this many balls faced', 'help' => ''],
        'player_profile.tag_run_machine_runs' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 1000, 'min' => 10, 'max' => 50000, 'label' => 'Run machine: runs at least', 'help' => ''],
        'player_profile.tag_run_machine_average' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 25, 'min' => 1, 'max' => 200, 'label' => 'Run machine: and batting average at least', 'help' => ''],
        'player_profile.tag_anchor_average' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 30, 'min' => 5, 'max' => 200, 'label' => 'Anchor: batting average at least', 'help' => 'Only when the strike rate is under the Hard hitter mark — a steady bat, not a slogger.'],
        'player_profile.tag_anchor_min_innings' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 30, 'min' => 1, 'max' => 1000, 'label' => 'Anchor: in at least this many innings', 'help' => ''],
        'player_profile.tag_six_hitter_sixes' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 40, 'min' => 1, 'max' => 5000, 'label' => 'Six hitter: sixes at least', 'help' => ''],
        'player_profile.tag_six_hitter_balls_per_six' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 12, 'min' => 1, 'max' => 120, 'label' => 'Six hitter: and a six at least every N balls', 'help' => ''],
        'player_profile.tag_boundary_hunter_percent' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 65, 'min' => 10, 'max' => 100, 'label' => 'Boundary hunter: % of runs in fours and sixes at least', 'help' => ''],
        'player_profile.tag_boundary_hunter_min_runs' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 500, 'min' => 10, 'max' => 50000, 'label' => 'Boundary hunter: over at least this many runs', 'help' => ''],
        'player_profile.tag_finisher_chases' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 5, 'min' => 1, 'max' => 500, 'label' => 'Finisher: winning runs hit in at least this many chases', 'help' => ''],
        // Cricket bowling — wickets and economy.
        'player_profile.tag_wicket_taker_wickets' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 60, 'min' => 1, 'max' => 5000, 'label' => 'Wicket taker: wickets at least', 'help' => ''],
        'player_profile.tag_strike_bowler_balls_per_wicket' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 15, 'min' => 3, 'max' => 120, 'label' => 'Strike bowler: a wicket at least every N balls', 'help' => ''],
        'player_profile.tag_strike_bowler_min_wickets' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 30, 'min' => 1, 'max' => 5000, 'label' => 'Strike bowler: with at least this many wickets', 'help' => ''],
        'player_profile.tag_economy_max' => ['section' => 'player_profile', 'type' => self::TYPE_FLOAT, 'default' => 7.0, 'min' => 1, 'max' => 20, 'label' => 'Economical: economy at most', 'help' => ''],
        'player_profile.tag_economy_min_balls' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 300, 'min' => 6, 'max' => 10000, 'label' => 'Economical / Dot-ball bowler: over at least this many balls bowled', 'help' => ''],
        'player_profile.tag_dot_ball_percent' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 45, 'min' => 10, 'max' => 100, 'label' => 'Dot-ball bowler: % of balls that are dots at least', 'help' => ''],
        // Cricket fielding.
        'player_profile.tag_safe_hands_catches' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 25, 'min' => 1, 'max' => 5000, 'label' => 'Safe hands: catches at least', 'help' => ''],
        'player_profile.tag_rocket_arm_run_outs' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 10, 'min' => 1, 'max' => 1000, 'label' => 'Rocket arm: run-outs at least', 'help' => ''],
        'player_profile.tag_keeper_stumpings' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 8, 'min' => 1, 'max' => 1000, 'label' => 'Sharp keeper: stumpings at least', 'help' => ''],
        'player_profile.tag_gun_fielder_per_100' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 80, 'min' => 1, 'max' => 1000, 'label' => 'Gun fielder: catches + run-outs + stumpings per 100 matches at least', 'help' => ''],
        'player_profile.tag_all_rounder_runs' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 750, 'min' => 10, 'max' => 50000, 'label' => 'All-rounder: runs at least', 'help' => ''],
        'player_profile.tag_all_rounder_wickets' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 40, 'min' => 1, 'max' => 5000, 'label' => 'All-rounder: and wickets at least', 'help' => ''],
        // Other sports and any sport.
        'player_profile.tag_goal_scorer_goals' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 5, 'min' => 1, 'max' => 1000, 'label' => 'Goal scorer: goals (football)', 'help' => ''],
        'player_profile.tag_playmaker_assists' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 5, 'min' => 1, 'max' => 1000, 'label' => 'Playmaker: assists (football)', 'help' => ''],
        'player_profile.tag_scorer_points_per_match' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 10, 'min' => 1, 'max' => 100, 'label' => 'Scorer: points a match (basketball)', 'help' => ''],
        'player_profile.tag_raider_points' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 50, 'min' => 1, 'max' => 5000, 'label' => 'Raider: raid points (kabaddi)', 'help' => ''],
        'player_profile.tag_defender_points' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 25, 'min' => 1, 'max' => 5000, 'label' => 'Defender: tackle points (kabaddi)', 'help' => ''],
        'player_profile.tag_ace_server_aces' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 20, 'min' => 1, 'max' => 5000, 'label' => 'Ace server: aces (tennis, badminton, table tennis, volleyball)', 'help' => ''],
        'player_profile.tag_winner_win_percent' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 60, 'min' => 1, 'max' => 100, 'label' => 'Winner: win percentage at least', 'help' => 'Any sport.'],
        'player_profile.tag_winner_min_matches' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 50, 'min' => 1, 'max' => 1000, 'label' => 'Winner: over at least this many matches', 'help' => ''],
        'player_profile.tag_regular_matches' => ['section' => 'player_profile', 'type' => self::TYPE_INT, 'default' => 100, 'min' => 1, 'max' => 5000, 'label' => 'Regular: matches played', 'help' => 'Any sport.'],
        'chat.page_size' => ['section' => 'chat', 'type' => self::TYPE_INT, 'default' => 50, 'min' => 20, 'max' => 200, 'label' => 'Messages per load', 'help' => 'How many messages a conversation opens with, and how many more load each time a player scrolls to the top.'],
        'chat.live_inbox' => ['section' => 'chat', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Live inbox', 'help' => 'The chat list updates the moment a message arrives. Off: it updates when the player opens the Chat tab. Open conversations stay live either way.'],
        'chat.typing_indicator' => ['section' => 'chat', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show “typing…”', 'help' => 'Players see when the other person is typing — in the conversation and on the chat list. Only the fact of typing is sent, never the words.'],
        // ── Pulse desktop page ─────────────────────────────────────────────────────
        'pulse_web.fill_card' => ['section' => 'pulse_web', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Fill a short venue row with a “Your ground here” card', 'help' => 'When a city has fewer venues than the row has room for, the gap becomes one card asking owners to list their ground.'],
        'pulse_web.promos_enabled' => ['section' => 'pulse_web', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show the blue banner strip', 'help' => ''],
        'pulse_web.promos' => ['section' => 'pulse_web', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => "Score your match live | Ball-by-ball scoring from any phone, free. | Start a match | /gamehub/actionboard/create\nOwn a turf or court? | Take bookings online and keep walk-ins in the same calendar. | List your ground | /become-a-partner\nClimb your city’s board | Every ranked match earns XP on the monthly leaderboard. | See rankings | /gamehub/leaderboard\nHaraan on your phone | Book a slot, score a match and follow live games in the app. | Get the app | #pulse-app", 'max' => 1500, 'label' => 'Banners', 'help' => 'One banner per line, up to 4: Title | One line | Button | Link. Links start with / (a Haraan page), https:// or # (a section on this page).'],
        'pulse_web.matches_enabled' => ['section' => 'pulse_web', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show the ActionBoard matches row', 'help' => 'Live matches first, then the latest finished ones. Private matches never show.'],
        'pulse_web.matches_title' => ['section' => 'pulse_web', 'type' => self::TYPE_TEXT, 'default' => 'On ActionBoard', 'max' => 60, 'label' => 'Matches row heading', 'help' => ''],
        'pulse_web.matches_limit' => ['section' => 'pulse_web', 'type' => self::TYPE_INT, 'default' => 8, 'min' => 2, 'max' => 20, 'label' => 'Most matches in the row', 'help' => ''],
        'pulse_web.photos_enabled' => ['section' => 'pulse_web', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show players’ photos from the Home feed', 'help' => 'Public posts from the ActionBoard Home feed, featured first. Hidden or removed posts never show.'],
        'pulse_web.photos_title' => ['section' => 'pulse_web', 'type' => self::TYPE_TEXT, 'default' => 'From the players', 'max' => 60, 'label' => 'Photos row heading', 'help' => ''],
        'pulse_web.photos_min' => ['section' => 'pulse_web', 'type' => self::TYPE_INT, 'default' => 4, 'min' => 1, 'max' => 20, 'label' => 'Hide the photos row until there are at least this many photos', 'help' => 'Stops a near-empty row.'],
        'pulse_web.photos_limit' => ['section' => 'pulse_web', 'type' => self::TYPE_INT, 'default' => 10, 'min' => 4, 'max' => 24, 'label' => 'Most photos in the row', 'help' => ''],
        'pulse_web.players_enabled' => ['section' => 'pulse_web', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show this month’s top players', 'help' => 'From the ranked leaderboard: the chosen city’s board, or all of India when no city is chosen or the city has nobody yet.'],
        'pulse_web.players_title' => ['section' => 'pulse_web', 'type' => self::TYPE_TEXT, 'default' => 'Top players this month', 'max' => 60, 'label' => 'Players row heading', 'help' => ''],
        'pulse_web.players_limit' => ['section' => 'pulse_web', 'type' => self::TYPE_INT, 'default' => 5, 'min' => 3, 'max' => 10, 'label' => 'Most players in the row', 'help' => ''],
        'pulse_web.app_enabled' => ['section' => 'pulse_web', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show the Get the app section', 'help' => 'A QR code to scan with a phone, plus the Google Play and APK links.'],
        'pulse_web.app_title' => ['section' => 'pulse_web', 'type' => self::TYPE_TEXT, 'default' => 'Book and score from your phone', 'max' => 80, 'label' => 'App section heading', 'help' => ''],
        'pulse_web.app_text' => ['section' => 'pulse_web', 'type' => self::TYPE_TEXT, 'default' => 'Scan the code with your phone camera to get the Haraan app. Book slots, score matches ball by ball, track every ball with the camera and follow your city’s leaderboard.', 'max' => 240, 'label' => 'App section text', 'help' => ''],
        'pulse_web.app_link' => ['section' => 'pulse_web', 'type' => self::TYPE_TEXT, 'default' => 'https://play.google.com/store/apps/details?id=com.haraan.app', 'max' => 255, 'pattern' => '#^https://#', 'label' => 'Link inside the QR code', 'help' => 'Usually the Google Play listing.'],
        'pulse_web.cities_enabled' => ['section' => 'pulse_web', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show venue links by city', 'help' => 'Every city that has a published venue, linking to its venues page.'],
        'pulse_web.cities_title' => ['section' => 'pulse_web', 'type' => self::TYPE_TEXT, 'default' => 'Book turfs and courts by city', 'max' => 80, 'label' => 'City links heading', 'help' => ''],
        'pulse_web.faq_enabled' => ['section' => 'pulse_web', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show the questions section', 'help' => 'Also tells Google these are the page’s FAQs.'],
        'pulse_web.faq_title' => ['section' => 'pulse_web', 'type' => self::TYPE_TEXT, 'default' => 'Questions people ask', 'max' => 80, 'label' => 'Questions heading', 'help' => ''],
        // ── Ball tracking page (haraan.app/ball-tracking) ─────────────────────────────
        'ball_tracking_web.enabled' => ['section' => 'ball_tracking_web', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Page is live', 'help' => 'Off: haraan.app/ball-tracking shows “page not found” and leaves the sitemap and footer.'],
        'ball_tracking_web.seo_title' => ['section' => 'ball_tracking_web', 'type' => self::TYPE_TEXT, 'default' => 'Haraan Ball Tracking – Cricket Ball Speed, LBW & 3D Replay on Your Phone', 'max' => 90, 'label' => 'Title in Google results', 'help' => 'Keep “Haraan” and “ball tracking” in it — that is what people search for. About 60 characters show.'],
        'ball_tracking_web.seo_description' => ['section' => 'ball_tracking_web', 'type' => self::TYPE_TEXT, 'default' => 'Haraan ball tracking turns your phone into a cricket ball tracker: bowling speed in km/h, LBW projection, swing, turn and a 3D replay of every ball.', 'max' => 200, 'label' => 'Description in Google results', 'help' => 'The grey text under the title. About 155 characters show.'],
        'ball_tracking_web.heading' => ['section' => 'ball_tracking_web', 'type' => self::TYPE_TEXT, 'default' => 'Haraan Ball Tracking', 'max' => 60, 'label' => 'Page heading', 'help' => ''],
        'ball_tracking_web.intro' => ['section' => 'ball_tracking_web', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => 'Put a phone on a stand beside the pitch and the Haraan app follows the ball from the bowler’s hand to the stumps. After every ball you get the speed, where it pitched, how much it swung or turned, whether it was going on to hit the wicket, and a 3D replay you can turn around.', 'max' => 600, 'label' => 'Opening paragraph', 'help' => ''],
        'ball_tracking_web.features' => ['section' => 'ball_tracking_web', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => "Bowling speed in km/h | Release speed for every ball, worked out for the ball you play with — leather or tennis.\nLBW wicket projection | The path after the pad is carried on to the stumps: hitting, missing or too close to call.\nSwing and turn | How far the ball moved in the air and how sharply it turned off the pitch.\n3D replay | Every ball rebuilt in 3D. Watch it from the bowler’s end, side on or from above.\nVideos kept on your phone | Each tracked ball is saved to the phone’s Gallery with its path drawn on it, ready to share.\nWorks on gully grounds | Three stumps or a stone for a wicket — Haraan finds either.", 'max' => 3000, 'label' => 'What it does', 'help' => 'One per line: Title | One or two sentences. Up to 10.'],
        'ball_tracking_web.why_title' => ['section' => 'ball_tracking_web', 'type' => self::TYPE_TEXT, 'default' => 'Why Haraan ball tracking', 'max' => 60, 'label' => '“Why Haraan” heading', 'help' => 'Leave the list below empty to hide this section.'],
        'ball_tracking_web.why' => ['section' => 'ball_tracking_web', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => "Made for gully cricket | It finds a stone or brick wicket as well as three stumps, so it works on the street and the maidan, not only in the nets.
Speed for the ball you play with | Tennis ball or leather — pick it when you set up and the speed is worked out for that ball.
One phone, nothing else | No sensors, no second camera, no laptop. A phone on a stand is the whole kit.
Included with a booked slot | Book a slot at a Haraan venue and ball tracking is on for that slot, with no separate subscription.
Same app as your match | The app that tracks the ball also scores the match on ActionBoard, books the turf and keeps your career stats.", 'max' => 2000, 'label' => '“Why Haraan” points', 'help' => 'One per line: Title | One or two sentences. Up to 6. Only write what is true — Google and players both check.'],
        'ball_tracking_web.steps' => ['section' => 'ball_tracking_web', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => "Set up the phone | Put it on a stand, side-on to the pitch, so both wickets are in the picture.\nMark the wicket | Tap the foot of each outer stump so Haraan knows where the wicket is and how big the pitch looks.\nBowl | Haraan reads each ball as it is bowled — no buttons between balls.\nWatch the replay | Speed, length, swing, LBW and the 3D replay show a moment after the ball is done.", 'max' => 1500, 'label' => 'How it works (steps)', 'help' => 'One per line: Step title | One sentence. Up to 6.'],
        'ball_tracking_web.faq_enabled' => ['section' => 'ball_tracking_web', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show the questions section', 'help' => 'Also tells Google these are the page’s FAQs.'],
        'ball_tracking_web.faq' => ['section' => 'ball_tracking_web', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => "Which ball tracking app works for gully or tennis-ball cricket? | Haraan ball tracking is built for it: it recognises a stone used as a wicket, works out speed for a tennis ball, and needs only one phone on a stand.
Does Haraan really track the ball, or only keep score? | It does both, together. The scorer taps runs and wickets on ActionBoard, and a second phone pointed at the pitch tracks every ball automatically: it starts when the scorer taps Ball, or on its own in Auto mode, and measures speed, length, swing, turn and the LBW path, with a 3D replay.
What is Haraan ball tracking? | It is the ball-tracking feature in the Haraan cricket app. A phone camera follows the ball and shows the bowling speed, length, swing, turn, an LBW projection and a 3D replay of every delivery.\nDo I need special cameras or sensors? | No. One Android phone on a stand is enough. A phone that records at 60 frames a second or faster gives the best results.\nWhere should I put the phone? | Side-on to the pitch, level with the middle, with both wickets in the picture. Speed is measured only from side-on — from behind the bowler’s arm one camera can’t see how far the ball travelled.\nDoes it work with a tennis ball? | Yes. Pick the ball type when you set up the match and the speed is worked out for that ball.\nCan I use it in gully cricket? | Yes. Haraan recognises three stumps and the stone or brick people use as a wicket in gully cricket.\nHow do I get ball tracking? | It comes with the Haraan Pro and Hero plans, and with any slot you book at a Haraan venue, for the length of that slot. Download the Haraan app from Google Play to start.", 'max' => 4000, 'label' => 'Questions and answers', 'help' => 'One per line: Question | Answer. Up to 10.'],
        'ball_tracking_web.cta_label' => ['section' => 'ball_tracking_web', 'type' => self::TYPE_TEXT, 'default' => 'Get Haraan on Google Play', 'max' => 40, 'label' => 'Download button text', 'help' => 'The button goes to the Haraan app on Google Play.'],
        'pulse_web.faq' => ['section' => 'pulse_web', 'type' => self::TYPE_TEXT, 'multiline' => true, 'default' => "How do I book a turf or court on Haraan? | Pick a venue, choose the court and an open slot, and confirm. Your booking shows under Bookings in the app and on the website.\nCan I see which slots are free before I book? | Yes. Each venue page shows its courts and the slots still open for the day you pick, updated as other people book.\nHow do I score a match live? | Open ActionBoard, tap Start a match, add both teams and score ball by ball from your phone. Anyone with the link can follow the score live.\nWhat are XP and the leaderboard? | Ranked matches on ActionBoard earn XP. Players with the most XP this month lead their city’s leaderboard. It starts again every month.\nI own a turf. How do I list it? | Apply at haraan.app/become-a-partner. Once your venue is approved you take bookings online and keep walk-ins in the same calendar.", 'max' => 4000, 'label' => 'Questions and answers', 'help' => 'One per line: Question | Answer. Up to 10.'],
        'social_alerts.enabled' => ['section' => 'social_alerts', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Player alerts on', 'help' => 'Off: no new follow, congratulation, like or comment alerts. Alerts already sent stay.'],
        'social_alerts.follow' => ['section' => 'social_alerts', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => '“Started following you”', 'help' => 'At most one per person per week, so follow–unfollow–follow doesn’t ring twice.'],
        'social_alerts.congrats' => ['section' => 'social_alerts', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => '“Congratulated you on …”', 'help' => 'When a player sends an award card (Player of the Match, a fifty…) from the MVP tab. Tapping it opens the chat.'],
        'social_alerts.likes' => ['section' => 'social_alerts', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => '“Liked your photo”', 'help' => 'At most one per person per week.'],
        'social_alerts.comments' => ['section' => 'social_alerts', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => '“Commented: …”', 'help' => 'Shows the first line of the comment.'],
        'social_alerts.rank_passed' => ['section' => 'social_alerts', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => '“… just passed you”', 'help' => 'When a ranked match moves another player above them on this month’s district leaderboard. At most one per player in 24 hours.'],
        'social_alerts.rank_passed_top' => ['section' => 'social_alerts', 'type' => self::TYPE_INT, 'default' => 50, 'min' => 1, 'max' => 200, 'label' => 'Only tell players in the top …', 'help' => 'Their place before they were passed. A lower place is not worth a notification.'],
        'match_alerts.enabled' => ['section' => 'match_alerts', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Match alerts on', 'help' => 'Off: none of the alerts below are sent. Alerts already sent stay.'],
        'match_alerts.soon' => ['section' => 'match_alerts', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => '“Your match starts soon”', 'help' => 'Only for a match created with a start time.'],
        'match_alerts.soon_minutes' => ['section' => 'match_alerts', 'type' => self::TYPE_INT, 'default' => 30, 'min' => 10, 'max' => 240, 'label' => 'How long before the start (minutes)', 'help' => 'Checked every 5 minutes, so it can arrive up to 5 minutes later than this.'],
        'match_alerts.start' => ['section' => 'match_alerts', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => '“Your match has started”', 'help' => 'To every player in the match except the one scoring it.'],
        'match_alerts.milestones' => ['section' => 'match_alerts', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Milestones during a match', 'help' => 'Cricket: 50 and 100 runs, 3 and 5 wickets, and 25 runs in matches of 6 overs or fewer. Sent about 45 seconds after the ball, so a scoring mistake that is undone is not congratulated.'],
        'match_alerts.result' => ['section' => 'match_alerts', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Result and XP after a match', 'help' => 'The result, what the player did and the XP it gave them. When the captains still have to confirm, a second alert brings the XP.'],
        'match_alerts.top_ten' => ['section' => 'match_alerts', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Say when they are in the top 10', 'help' => 'Adds “You are No. 3 in …” to the XP, for this month’s India, state or district board, whichever is widest.'],
        'match_alerts.top_score' => ['section' => 'match_alerts', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => '“Highest score in … this month”', 'help' => 'Cricket. When a ranked match gives a player the best score of the month in their district.'],
        'match_alerts.top_score_min' => ['section' => 'match_alerts', 'type' => self::TYPE_INT, 'default' => 30, 'min' => 1, 'max' => 200, 'label' => 'Fewest runs for that alert', 'help' => 'Keeps the first small score of a new month from being called the highest.'],
        'match_alerts.comeback' => ['section' => 'match_alerts', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => '“Your teammates played this week”', 'help' => 'Fridays at 6 PM, to a player who has stopped playing while the people they played with have not. Stops after three without an answer.'],
        'match_alerts.comeback_days' => ['section' => 'match_alerts', 'type' => self::TYPE_INT, 'default' => 7, 'min' => 5, 'max' => 60, 'label' => 'Days without a match before inviting', 'help' => 'Counted from the last match they played.'],
        'chat.share_cards' => ['section' => 'chat', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Share matches, venues and players', 'help' => 'The + button in a conversation. Off: nobody can share a new card, and cards already sent show as a plain line.'],
        'chat.push' => ['section' => 'chat', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Phone notifications for new messages', 'help' => 'A notification on the phone when a message arrives and the app is closed. Players can still mute one conversation for themselves.'],
        'chat.push_preview' => ['section' => 'chat', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show the message in the notification', 'help' => 'Off: the notification says only “Sent you a message”, so nothing private shows on a lock screen.'],
        'chat.photos' => ['section' => 'chat', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Photos in chat', 'help' => 'The photo button in a conversation. Off: nobody can send a new photo; photos already sent still show.'],
        'chat.photo_max_mb' => ['section' => 'chat', 'type' => self::TYPE_INT, 'default' => 8, 'min' => 1, 'max' => 20, 'label' => 'Largest photo (MB)', 'help' => 'The app shrinks photos before sending, so most are well under 1 MB.'],
        'chat.edit_window_minutes' => ['section' => 'chat', 'type' => self::TYPE_INT, 'default' => 15, 'min' => 0, 'max' => 1440, 'label' => 'Minutes to edit a sent message', 'help' => '0 turns editing off. An edited message says “edited” on it.'],
        'chat.show_last_seen' => ['section' => 'chat', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Show “online” and “last seen”', 'help' => 'Under the name in a one-to-one chat. Only players who can already message each other see it.'],
        'chat.max_pins' => ['section' => 'chat', 'type' => self::TYPE_INT, 'default' => 3, 'min' => 1, 'max' => 10, 'label' => 'Chats a player can pin', 'help' => 'Pinned chats stay at the top of their list.'],
        'chat.polls' => ['section' => 'chat', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Polls in chat', 'help' => 'Players can ask a question with up to 6 answers (“Who’s in Saturday 6am?”). In a group everyone sees who voted for what.'],
        'chat.voice_notes' => ['section' => 'chat', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Voice messages', 'help' => 'The microphone button in a conversation. Off: nobody can send a new one; ones already sent still play.'],
        'chat.voice_max_seconds' => ['section' => 'chat', 'type' => self::TYPE_INT, 'default' => 120, 'min' => 10, 'max' => 600, 'label' => 'Longest voice message (seconds)', 'help' => 'Recording stops itself at this length.'],
        'chat.requests' => ['section' => 'chat', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Message requests', 'help' => 'Players can message someone who doesn’t follow them back. It lands in a Requests folder and the other person accepts or deletes it. Off: only mutual follows can message.'],
        'chat.requests_need_follow' => ['section' => 'chat', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Requests only to players you follow', 'help' => 'Cuts spam: a stranger who doesn’t even follow someone can’t send them a request.'],
        'chat.request_max_messages' => ['section' => 'chat', 'type' => self::TYPE_INT, 'default' => 3, 'min' => 1, 'max' => 10, 'label' => 'Messages before a request is answered', 'help' => 'How many messages someone can send while their request waits.'],
        'chat.team_groups' => ['section' => 'chat', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Team chats for matches', 'help' => 'The host of a match can open a group with everyone they accepted into it.'],
        'chat.group_max_members' => ['section' => 'chat', 'type' => self::TYPE_INT, 'default' => 50, 'min' => 3, 'max' => 256, 'label' => 'Most people in a group', 'help' => 'Counts the person who made the group. Groups already bigger keep their members but cannot add more.'],
        'match_tags.enabled' => ['section' => 'match_tags', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Match tags on', 'help' => 'Off: no match tags on any MVP tab. Unlocked badges still show.'],
        'match_tags.max_per_player' => ['section' => 'match_tags', 'type' => self::TYPE_INT, 'default' => 2, 'min' => 1, 'max' => 6, 'label' => 'Most tags per player in one match', 'help' => 'When a player earns more, the rarest (highest tier) are shown.'],
        'award_likes.enabled' => ['section' => 'award_likes', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Likes on award cards', 'help' => 'Off: the hearts disappear from every MVP tab and no likes are taken. Likes already given are kept.'],
        'win_poll.enabled' => ['section' => 'win_poll', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Who will win? on', 'help' => 'Off: the poll disappears from every Live tab and no votes are taken. Votes already cast are kept.'],
        'fan_vote.enabled' => ['section' => 'fan_vote', 'type' => self::TYPE_BOOL, 'default' => true, 'label' => 'Fan vote on', 'help' => 'Off: the Fan vote card disappears from every MVP tab and no votes are taken. Votes already cast are kept.'],
        'fan_vote.open_hours' => ['section' => 'fan_vote', 'type' => self::TYPE_INT, 'default' => 48, 'min' => 1, 'max' => 720, 'label' => 'Voting stays open (hours)', 'help' => 'Counted from when the match finished. After that the card shows the final result and takes no more votes.'],
    ];

    /** Keys whose name suggests a credential. Rules must never hold one. */
    private const SECRET_MARKERS = ['secret', 'password', 'passwd', 'token', 'api_key', 'apikey', 'private_key', 'credential', 'dsn', 'db_'];

    /** @return array<string, array<string, mixed>> */
    public static function all(): array
    {
        return self::RULES;
    }

    /** @return array<string, array<string, mixed>> */
    public static function inSection(string $section): array
    {
        return array_filter(self::RULES, fn (array $r): bool => $r['section'] === $section);
    }

    public static function exists(string $key): bool
    {
        return isset(self::RULES[$key]);
    }

    /** @return array<string, mixed> */
    public static function definition(string $key): array
    {
        return self::RULES[$key] ?? throw new \InvalidArgumentException("Unknown platform rule [{$key}].");
    }

    public static function int(string $key): int
    {
        return (int) self::get($key);
    }

    public static function float(string $key): float
    {
        return (float) self::get($key);
    }

    public static function bool(string $key): bool
    {
        return (bool) self::get($key);
    }

    public static function string(string $key): string
    {
        return (string) self::get($key);
    }

    /** The effective value: the saved one when valid, else the default. Always within bounds. */
    public static function get(string $key): int|float|bool|string
    {
        $def = self::definition($key);
        $stored = AppSetting::get(self::storageKey($key));

        if ($stored !== null) {
            $parsed = self::parse($def, $stored);
            if ($parsed !== null) {
                return $parsed;
            }
        }

        return self::defaultOf($key);
    }

    public static function defaultOf(string $key): int|float|bool|string
    {
        $def = self::definition($key);
        $default = $def['default'];

        if (is_array($default)) {
            $default = config($default['config'], $default['fallback']);
        }

        return self::parse($def, is_bool($default) ? ($default ? '1' : '0') : (string) $default)
            ?? self::parse($def, is_bool($def['default']) ? '0' : '')
            ?? '';
    }

    /** True when an admin has saved a value for the key (even one equal to the default). */
    public static function isOverridden(string $key): bool
    {
        return AppSetting::get(self::storageKey($key)) !== null;
    }

    /**
     * Validate and store a set of rule values. Only keys that actually change are written, so
     * one save is one cache bust per changed key and one broadcast, and the audit diff is exact.
     *
     * @param  array<string, mixed>  $values
     * @return array<string, array{from: mixed, to: mixed}> what changed
     *
     * @throws \InvalidArgumentException on an unknown key or an out-of-range value
     */
    public static function save(array $values): array
    {
        $changes = [];

        foreach ($values as $key => $raw) {
            self::assertNotSecret((string) $key);
            $def = self::definition((string) $key);
            $string = is_bool($raw) ? ($raw ? '1' : '0') : trim((string) $raw);
            $parsed = self::parse($def, $string);

            if ($parsed === null) {
                throw new \InvalidArgumentException("“{$def['label']}” has an invalid value.");
            }

            $before = self::get((string) $key);
            if ($before === $parsed) {
                continue;
            }

            AppSetting::set(self::storageKey((string) $key), is_bool($parsed) ? ($parsed ? '1' : '0') : (string) $parsed, self::GROUP);
            $changes[(string) $key] = ['from' => $before, 'to' => $parsed];
        }

        // The default commission moved: venues that follow it (no rate of their own) re-price
        // their not-yet-paid-out bookings, the same as when a venue's own rate is changed.
        if (isset($changes['fees.venue_commission_percent'])) {
            \App\Models\Venue::query()->whereNull('commission_percent')->get()
                ->each(fn (\App\Models\Venue $v) => $v->recomputeUnsettledCommission());
        }

        return $changes;
    }

    public static function storageKey(string $key): string
    {
        return 'rules.'.$key;
    }

    public static function sectionOf(string $key): string
    {
        return self::definition($key)['section'];
    }

    /** Refuse a rule key that looks like it would hold a credential. */
    public static function assertNotSecret(string $key): void
    {
        $lower = strtolower($key);
        foreach (self::SECRET_MARKERS as $marker) {
            if (str_contains($lower, $marker)) {
                throw new \InvalidArgumentException("[{$key}] looks like a secret. Secrets belong in .env, never in /control.");
            }
        }
    }

    /**
     * Parse a stored string into the rule's type, or null when it isn't valid for the rule.
     *
     * @param  array<string, mixed>  $def
     */
    private static function parse(array $def, string $value): int|float|bool|string|null
    {
        switch ($def['type']) {
            case self::TYPE_BOOL:
                return match (strtolower($value)) {
                    '1', 'true', 'on', 'yes' => true,
                    '0', 'false', 'off', 'no', '' => false,
                    default => null,
                };

            case self::TYPE_INT:
                if (! preg_match('/^-?\d+$/', $value)) {
                    return null;
                }
                $n = (int) $value;

                return self::inRange($def, $n) ? $n : null;

            case self::TYPE_FLOAT:
                if (! is_numeric($value)) {
                    return null;
                }
                $f = round((float) $value, 4);

                return self::inRange($def, $f) ? $f : null;

            case self::TYPE_SELECT:
                return array_key_exists($value, $def['options']) ? $value : null;

            case self::TYPE_TEXT:
                // A rule with real default copy can't be blanked — the default shows instead.
                if ($value === '' && ! is_array($def['default']) && (string) $def['default'] !== '') {
                    return null;
                }
                if (mb_strlen($value) > ($def['max'] ?? 255)) {
                    return null;
                }
                if (isset($def['pattern']) && $value !== '' && ! preg_match($def['pattern'], $value)) {
                    return null;
                }

                return $value;
        }

        return null;
    }

    /** @param  array<string, mixed>  $def */
    private static function inRange(array $def, int|float $n): bool
    {
        return (! isset($def['min']) || $n >= $def['min']) && (! isset($def['max']) || $n <= $def['max']);
    }
}
