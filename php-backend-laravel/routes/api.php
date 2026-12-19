<?php

declare(strict_types=1);

use App\Http\Controllers\Api\AccountController;
use App\Http\Controllers\Api\AppContentController;
use App\Http\Controllers\Api\AuthController;
use App\Http\Controllers\Api\BookingsController;
use App\Http\Controllers\Api\ConfigController;
use App\Http\Controllers\Api\DirectMessageController;
use App\Http\Controllers\Api\DistrictsController;
use App\Http\Controllers\Api\EmailAuthController;
use App\Http\Controllers\Api\EventsController;
use App\Http\Controllers\Api\FirebasePhoneAuthController;
use App\Http\Controllers\Api\GoogleAuthController;
use App\Http\Controllers\Api\HostController;
use App\Http\Controllers\Api\I18nController;
use App\Http\Controllers\Api\LeaderboardsController;
use App\Http\Controllers\Api\LegalController;
use App\Http\Controllers\Api\LiveMatchController;
use App\Http\Controllers\Api\MatchDeviceController;
use App\Http\Controllers\Api\MatchesController;
use App\Http\Controllers\Api\MatchJoinController;
use App\Http\Controllers\Api\MemberRazorpayWebhookController;
use App\Http\Controllers\Api\MembershipController;
use App\Http\Controllers\Api\MetaWebhookController;
use App\Http\Controllers\Api\Msg91WebhookController;
use App\Http\Controllers\Api\NotificationsController;
use App\Http\Controllers\Api\OwnerOperationsController;
use App\Http\Controllers\Api\PartnerController;
use App\Http\Controllers\Api\PhoneOtpController;
use App\Http\Controllers\Api\PlayersController;
use App\Http\Controllers\Api\PricingMatrixController;
use App\Http\Controllers\Api\PrivacyController;
use App\Http\Controllers\Api\RazorpayController;
use App\Http\Controllers\Api\RazorpayWebhookController;
use App\Http\Controllers\Api\RewardsController;
use App\Http\Controllers\Api\SectionThemeController;
use App\Http\Controllers\Api\ShiftController;
use App\Http\Controllers\Api\StandingContractController;
use App\Http\Controllers\Api\SupportController;
use App\Http\Controllers\Api\TournamentsController;
use App\Http\Controllers\Api\TranslationController;
use App\Http\Controllers\Api\UsersController;
use App\Http\Controllers\Api\VenuesController;
use App\Http\Controllers\Api\WhatsAppAuthController;
use App\Http\Controllers\Api\WhatsAppDeskController;
use App\Http\Controllers\Api\WorkforceIntelligenceController;
use App\Http\Controllers\Api\WorkforceSyncController;
use App\Models\Ad;
use App\Services\Hrms\WorkforceHealthService;
use Illuminate\Support\Facades\Route;
use Illuminate\Support\Facades\Storage;

/*
|--------------------------------------------------------------------------
| API Routes
|--------------------------------------------------------------------------
|
| RESTful JSON API for the Haraan platform.
| All routes are automatically prefixed with /api by Laravel.
|
*/

Route::get('/health', static fn () => response()->json([
    'status' => 'success',
    'message' => 'Haraan Laravel API is running',
    'timestamp' => now()->toIso8601String(),
]));

// Remote config / feature flags — anonymous-safe; resolved per viewer when logged in.
Route::middleware('auth.jwt.optional')->get('/config', [ConfigController::class, 'index']);
// In-app update sheet for the Haraan and Partner Android apps (/control → App updates).
Route::get('/app/update', [\App\Http\Controllers\Api\AppUpdateController::class, 'show'])->middleware('throttle:60,1');

// On-the-fly UI translation (Google Cloud Translation proxy; server-side key + cache).
Route::middleware('throttle:120,1')->post('/translate', [TranslationController::class, 'translate']);

// Open matches near the viewer looking for players (browse public; requesting needs auth).
Route::middleware('auth.jwt.optional')->get('/matches/open', [MatchJoinController::class, 'open']);

// Localization bundles — public; app overlays these on its built-in strings.
Route::get('/i18n', [I18nController::class, 'index']);
Route::get('/i18n/{locale}', [I18nController::class, 'show']);

// -------------------------------------------------------------------------
//  Authentication
// -------------------------------------------------------------------------

Route::prefix('auth')->group(function (): void {
    Route::post('/register', [AuthController::class, 'register'])->middleware('throttle:auth');
    Route::post('/login', [AuthController::class, 'login'])->middleware('throttle:auth');
    // Email + password for the Android app — same semantics as the website's
    // /auth/password (unknown email signs up), but returns a JWT.
    Route::post('/password', [AuthController::class, 'passwordLogin'])->middleware('throttle:auth');
    // Now behind auth.jwt: logout REVOKES the caller's sessions, so it has to know who
    // is calling. A already-invalid token gets a 401, which is the honest answer —
    // there is nothing left to revoke.
    Route::middleware('auth.jwt')->post('/logout', [AuthController::class, 'logout']);
    Route::middleware('auth.jwt')->get('/me', [AuthController::class, 'me']);
    // One-tap "Continue as …" on the app sign-in screen (QuickLoginController explains the safety).
    Route::middleware(['auth.jwt', 'throttle:20,1'])->post('/quick-login/remember', [\App\Http\Controllers\Api\QuickLoginController::class, 'remember']);
    Route::post('/quick-login', [\App\Http\Controllers\Api\QuickLoginController::class, 'login'])->middleware('throttle:auth');
    Route::post('/quick-login/check', [\App\Http\Controllers\Api\QuickLoginController::class, 'check'])->middleware('throttle:30,1');
    Route::post('/quick-login/forget', [\App\Http\Controllers\Api\QuickLoginController::class, 'forget'])->middleware('throttle:30,1');
});

Route::prefix('auth/whatsapp')->controller(WhatsAppAuthController::class)->group(function (): void {
    Route::post('/request', 'requestOtp')->middleware('throttle:otp');
    Route::post('/verify', 'verifyOtp')->middleware('throttle:auth');
});

Route::prefix('auth/email')->controller(EmailAuthController::class)->group(function (): void {
    Route::post('/request', 'requestOtp')->middleware('throttle:otp');
    Route::post('/verify', 'verifyOtp')->middleware('throttle:auth');
    Route::post('/complete', 'completeProfile'); // new user: name + date of birth after verify
});

// "Continue with Google" — the app posts a Google ID token; we verify it and log in.
Route::post('/auth/google', [GoogleAuthController::class, 'login'])->middleware('throttle:auth');

// "Continue with phone" — WhatsApp (MSG91) first. `start` answers {channel} and the
// app drives whichever it names; `verify` checks the code locally and returns a JWT.
// Token-based twin of the website's /auth/whatsapp-otp/*. NOT the older
// /api/auth/whatsapp/* — that one keys accounts differently; see PhoneOtpController.
Route::prefix('auth/phone-otp')->controller(PhoneOtpController::class)->group(function (): void {
    Route::post('/start', 'start')->middleware('throttle:otp');
    Route::post('/verify', 'verify')->middleware('throttle:auth');
});

// The SMS fallback beneath it — the app posts a Firebase phone-auth ID token; we verify
// it and log in (creating the account on first sign-in). Token-based twin of the
// website's session-based /auth/firebase-phone.
Route::post('/auth/firebase-phone', [FirebasePhoneAuthController::class, 'login'])->middleware('throttle:auth');

// -------------------------------------------------------------------------
//  Users (admin-only)
// -------------------------------------------------------------------------

// auth.admin is load-bearing: auth.jwt alone admits every signed-in member, and these
// routes read and rewrite other people's accounts (including role and password).
Route::middleware(['auth.jwt', 'auth.admin', 'throttle:60,1'])->prefix('users')->group(function (): void {
    Route::get('/', [UsersController::class, 'index']);
    Route::get('/partners', [UsersController::class, 'partners']);
    Route::post('/partners', [UsersController::class, 'createPartner']);
    Route::get('/{id}', [UsersController::class, 'show']);
    Route::put('/{id}', [UsersController::class, 'update']);
    Route::patch('/{id}/role', [UsersController::class, 'updateRole']);
    Route::patch('/{id}/status', [UsersController::class, 'updateStatus']);
});

// -------------------------------------------------------------------------
//  Events
// -------------------------------------------------------------------------

Route::prefix('events')->group(function (): void {
    // Optional JWT: a member's early-access perk changes which ticket tiers read as on sale.
    Route::get('/', [EventsController::class, 'index'])->middleware('auth.jwt.optional');
    Route::get('/search', [EventsController::class, 'index'])->middleware('auth.jwt.optional');
    Route::get('/categories', [EventsController::class, 'categories']);
    // optional JWT so a signed-in viewer's open is attributed (user + city) for Views analytics.
    Route::get('/{id}', [EventsController::class, 'show'])->middleware('auth.jwt.optional');

    Route::middleware('auth.jwt')->group(function (): void {
        Route::post('/', [EventsController::class, 'store']);
        Route::put('/{id}', [EventsController::class, 'update']);
    });
});

// Host (organiser) follow — Phase 2. The host object itself rides on each event.
// YouTube Live: the player's own channel, connected once from the app.
Route::middleware('auth.jwt')->prefix('youtube')->controller(\App\Http\Controllers\Api\YouTubeLiveController::class)->group(function (): void {
    Route::get('/', 'show');
    Route::post('/connect', 'connect')->middleware('throttle:10,1');
    Route::post('/check', 'check')->middleware('throttle:10,1');
    Route::delete('/', 'disconnect');
});

Route::middleware('auth.jwt')->post('/host/{slug}/follow', [HostController::class, 'follow']);

// -------------------------------------------------------------------------
//  Venues (public, read-only) — feeds GameHub browse + venue detail screens.
//  Content managed in the Filament "Haraan Control" admin (/control/venues).
// -------------------------------------------------------------------------

// Listed venues (owner not on Haraan yet): shown in the app's Pulse, never bookable.
// Their own endpoint so apps already in the field never mistake one for a bookable venue.
Route::prefix('venues/listed')->controller(\App\Http\Controllers\Api\ListedVenuesController::class)->group(function (): void {
    Route::get('/', 'index');
    Route::get('/{id}', 'show')->whereNumber('id');
    Route::post('/{id}/interest', 'interest')->whereNumber('id')->middleware(['auth.jwt.optional', 'throttle:8,1']);
});

Route::prefix('venues')->controller(VenuesController::class)->group(function (): void {
    Route::get('/', 'index');
    Route::get('/{id}', 'show')->whereNumber('id');
    // Real per-slot bookability for a day (bookings + holds + blocks), polled by the venue page.
    // Optional JWT: a member's priority-booking perk extends how far ahead they can see and book.
    Route::get('/{id}/availability', 'availability')->whereNumber('id')->middleware('auth.jwt.optional');
    // RATE VENUE on the app's venue page — one review per player per venue (re-rating edits it).
    Route::post('/{id}/reviews', 'storeReview')->whereNumber('id')->middleware(['auth.jwt', 'throttle:10,1']);
});

// Home feed content (ads + For You / Trending), managed in Filament admin.
// Optional auth: a member whose plan includes ads.hidden gets an empty list.
Route::middleware('auth.jwt.optional')->get('/ads', [AppContentController::class, 'ads']);
// Impression / click beacons — de-duplicated per viewer in AdTracker, throttled per IP here.
Route::middleware(['auth.jwt.optional', 'throttle:240,1'])->group(function (): void {
    Route::post('/ads/{id}/impression', [AppContentController::class, 'trackImpression'])->whereNumber('id');
    Route::post('/ads/{id}/click', [AppContentController::class, 'trackClick'])->whereNumber('id');
});
Route::get('/home/feed', [AppContentController::class, 'feed']);
// Admin-curated home composition (ordered typed blocks); anonymous-safe, viewer-resolved.
Route::middleware('auth.jwt.optional')->get('/home/layout', [AppContentController::class, 'layout']);

// Campaign skins (header colours + decoration + validity window) for the Events and Pulse lanes.
// Public: every viewer sees the same campaign, so there is nothing to resolve per user.
Route::get('/section-themes', [SectionThemeController::class, 'index']);

// Login screen posters — public, no auth needed, used by the Android app on launch.
Route::get('/login-posters', static function () {
    // Every login screen polls this; a poster save clears the cache (Ad::booted).
    $posters = \Illuminate\Support\Facades\Cache::remember(Ad::LOGIN_POSTERS_CACHE_KEY, 60, static function (): array {
        $posters = Ad::where('placement', 'login_poster')
            ->where('is_active', true)
            ->orderBy('sort_order')
            ->orderBy('id')
            ->get(['id', 'title', 'subtitle', 'image', 'cta_url', 'sort_order']);

        // The app loads `image` straight into Coil as a URL. Filament's FileUpload stores a
        // *relative* path on the public disk (e.g. "login-posters/x.jpg"), while the older Blade
        // admin stored an absolute URL — resolve either to an absolute URL so both render.
        $posters->each(function (Ad $poster): void {
            if ($poster->image && ! str_starts_with($poster->image, 'http')) {
                $poster->image = Storage::disk('public')->url($poster->image);
            }
        });

        return $posters->toArray();
    });

    return response()->json($posters);
});

// Store tab products (Amazon affiliate links) — public, managed in /control → App Content → Store.
Route::get('/store/products', [\App\Http\Controllers\Api\StoreProductController::class, 'index']);

// -------------------------------------------------------------------------
//  Legal copy (Terms & Conditions, Privacy Policy), admin-editable in /control.
//  Public on purpose: the terms must be readable before you have an account.
// -------------------------------------------------------------------------
Route::get('/legal/{slug}', [LegalController::class, 'show']);

// -------------------------------------------------------------------------
//  The signed-in user's own privacy controls (Account → Privacy in the app).
// -------------------------------------------------------------------------
Route::middleware('auth.jwt')->prefix('account')->controller(PrivacyController::class)->group(function (): void {
    Route::get('/privacy', 'show');
    Route::put('/privacy', 'update');
});

// -------------------------------------------------------------------------
//  Signed-in devices (Account → Signed-in devices, and the device-limit chooser).
//  Reachable by a device held at the chooser — see MemberDevices::exemptFromLimit.
// -------------------------------------------------------------------------
Route::middleware(['auth.jwt', 'throttle:30,1'])->prefix('account/devices')
    ->controller(\App\Http\Controllers\Api\MemberDevicesController::class)->group(function (): void {
        Route::get('/', 'index');
        Route::post('/enroll', 'enroll');
        Route::delete('/{id}', 'destroy');
    });

// -------------------------------------------------------------------------
//  Account deletion, in-app half (Account → Privacy → Delete account).
//  Google Play requires an in-app deletion path AND a public web URL; the web
//  twin is Web\AccountDeletionController at /account/delete. Throttled because
//  it is irreversible and there is no reason to call it twice.
// -------------------------------------------------------------------------
Route::middleware(['auth.jwt', 'throttle:6,60'])
    ->delete('/account', [AccountController::class, 'destroy']);

// -------------------------------------------------------------------------
//  In-app support chat — user <-> admin. Backed by SupportController; the
//  admin side lives in the Filament "Support" resource. Requires a signed-in
//  user (JWT); the app opens the thread and polls it while the chat is open.
// -------------------------------------------------------------------------
Route::middleware('auth.jwt')->prefix('support')->controller(SupportController::class)->group(function (): void {
    Route::get('/categories', 'categories');
    Route::get('/thread', 'thread');
    Route::post('/messages', 'send');
});

// -------------------------------------------------------------------------
//  Bell inbox — broadcast notifications from the admin/Haraan team. The admin
//  side lives in the Filament "Notifications" resource; open apps refetch live
//  via the Reverb `notifications` signal, closed apps get FCM (Phase 2).
// -------------------------------------------------------------------------
Route::middleware('auth.jwt')->controller(NotificationsController::class)->group(function (): void {
    Route::get('/notifications', 'index');
    Route::post('/notifications/read', 'markRead');
    Route::post('/devices/register', 'registerDevice');
});

// -------------------------------------------------------------------------
//  Live match detail (public, read-only) — feeds the app's Match Details screen
// -------------------------------------------------------------------------

// Optional auth: guests see FEATURED matches; signed-in users also see their
// own district's LOCAL matches; admins see all. ?scope=local|featured|all.
// Private-match share-code lookup — public, the code itself is the grant.
// Declared before the {id} route so "code" isn't captured as an id.
Route::get('/live-matches/code/{code}', [LiveMatchController::class, 'showByCode']);

Route::middleware('auth.jwt.optional')->group(function (): void {
    Route::get('/live-matches', [LiveMatchController::class, 'index']);
    Route::get('/live-matches/{id}', [LiveMatchController::class, 'show'])->whereNumber('id');

    // AI-assisted match analysis. Optional auth like the detail it belongs to — the
    // figures are public, and the written read is about the match, not the reader.
    Route::get('/live-matches/{id}/insights', [LiveMatchController::class, 'insights'])->whereNumber('id');
    Route::get('/live-matches/{id}/player-stats', [LiveMatchController::class, 'playerStats'])->whereNumber('id');

    // Live presence — the eye + count on the match detail header. Optional auth so guests
    // are counted too (keyed by the app's install id, never a raw IP). The code variant
    // covers private matches, whose viewers only ever hold the share code.
    // The limit is per IP for guests, so it has to clear a whole ground's worth of phones
    // on one Wi-Fi beating every 20s (3/min each) — 120/min leaves room for ~40 of them.
    Route::middleware('throttle:120,1')->group(function (): void {
        Route::post('/live-matches/{id}/watching', [LiveMatchController::class, 'watching'])->whereNumber('id');
        Route::post('/live-matches/code/{code}/watching', [LiveMatchController::class, 'watchingByCode']);
        // Who is in the room — verified accounts only; the controller enforces it.
        Route::get('/live-matches/{id}/viewers', [LiveMatchController::class, 'viewers'])->whereNumber('id');
        Route::get('/live-matches/code/{code}/viewers', [LiveMatchController::class, 'viewersByCode']);
    });

    // Live commentary, listener side: a listen-only pass for the speaker icon, and reporting a
    // broadcast. Free: no plan needed to listen. Per IP, so a ground on one Wi-Fi fits.
    Route::middleware('throttle:60,1')->group(function (): void {
        Route::post('/live-matches/{id}/commentary/listen', [\App\Http\Controllers\Api\MatchCommentaryController::class, 'listen'])->whereNumber('id');
        Route::post('/live-matches/code/{code}/commentary/listen', [\App\Http\Controllers\Api\MatchCommentaryController::class, 'listenByCode']);
        Route::post('/live-matches/commentary/{session}/report', [\App\Http\Controllers\Api\MatchCommentaryController::class, 'report'])->whereNumber('session');
    });

    // The web match page's ball-in-play heartbeat, polled every 3s while live. Per IP, so
    // it has to clear a whole ground on one Wi-Fi: 20/min each leaves room for ~30 phones.
    Route::get('/live-matches/{id}/pulse', [LiveMatchController::class, 'pulse'])
        ->whereNumber('id')->middleware('throttle:600,1');
});

// Fan vote for Player of the match (MVP tab). Signed-in accounts only, one vote per match.
Route::middleware(['auth.jwt', 'throttle:20,1'])->post('/live-matches/{id}/fan-vote', [LiveMatchController::class, 'fanVote'])->whereNumber('id');
Route::middleware(['auth.jwt', 'throttle:60,1'])->post('/live-matches/{id}/award-like', [LiveMatchController::class, 'awardLike'])->whereNumber('id');
Route::middleware(['auth.jwt', 'throttle:30,1'])->post('/live-matches/{id}/win-vote', [LiveMatchController::class, 'winVote'])->whereNumber('id');

// -------------------------------------------------------------------------
//  ActionBoard Matches
// -------------------------------------------------------------------------

// Saved teams: build a side once, anyone finds it by name in Create Match and uses it.
Route::middleware('auth.jwt')->prefix('teams')->group(function (): void {
    Route::get('/', [\App\Http\Controllers\Api\SavedTeamsController::class, 'index'])->middleware('throttle:120,1');
    Route::post('/', [\App\Http\Controllers\Api\SavedTeamsController::class, 'store'])->middleware('throttle:30,1');
    Route::post('/{id}', [\App\Http\Controllers\Api\SavedTeamsController::class, 'update'])->whereNumber('id')->middleware('throttle:30,1');
    Route::delete('/{id}', [\App\Http\Controllers\Api\SavedTeamsController::class, 'destroy'])->whereNumber('id');
    Route::post('/{id}/used', [\App\Http\Controllers\Api\SavedTeamsController::class, 'used'])->whereNumber('id')->middleware('throttle:60,1');
});

Route::middleware('auth.jwt')->prefix('players')->group(function (): void {
    Route::get('/me', [PlayersController::class, 'me']);
    // Pin up to three earned badges to the top of the profile.
    Route::put('/me/badges/showcase', [PlayersController::class, 'setBadgeShowcase'])->middleware('throttle:30,1');
    Route::post('/profile', [PlayersController::class, 'saveProfile']);
    // Inline name + bio edit (profile Edit button), lighter than the full /profile save.
    Route::post('/profile/basics', [PlayersController::class, 'updateBasics']);
    Route::post('/avatar', [PlayersController::class, 'uploadAvatar']); // profile photo
    // AI avatar from a front-face photo — two Gemini calls, so tightly throttled.
    Route::post('/player-avatar', [PlayersController::class, 'makePlayerAvatar'])->middleware('throttle:5,10');
    Route::get('/player-avatar', [PlayersController::class, 'playerAvatarStatus'])->middleware('throttle:60,1');
    Route::get('/lookup', [PlayersController::class, 'lookup']);
    // Squad building: find a teammate by handle or name instead of their Player ID.
    // NB: '/find', not '/search' — `api/players/search` is already taken by the public
    // website endpoint (PublicWebController@searchPlayers, registered earlier in this
    // file), which has a different shape and no auth. Registering a second /search here
    // silently loses: Laravel matches the first route, so this controller never ran.
    Route::get('/find', [PlayersController::class, 'search']);
    Route::get('/username-available', [PlayersController::class, 'usernameAvailable']);
    // Which of my (hashed) contacts play on Haraan — for "your contacts are playing" on
    // ActionBoard cards. Tight limit: it answers "is this number on Haraan", so it must not
    // become a way to sweep the phone-number space.
    Route::post('/contacts/match', [\App\Http\Controllers\Api\ContactsController::class, 'match'])
        ->middleware('throttle:10,60');
    // The contacts ask is answered once per ACCOUNT (not per install).
    Route::get('/contacts/asked', [\App\Http\Controllers\Api\ContactsController::class, 'asked'])->middleware('throttle:30,1');
    Route::post('/contacts/asked', [\App\Http\Controllers\Api\ContactsController::class, 'markAsked'])->middleware('throttle:30,1');
    // The account's contact PLAYERS (player ids only — no numbers, no saved names), so any
    // phone the player signs in on shows the same "your contacts are playing".
    Route::get('/contacts/players', [\App\Http\Controllers\Api\ContactsController::class, 'players'])->middleware('throttle:30,1');
    Route::put('/contacts/players', [\App\Http\Controllers\Api\ContactsController::class, 'savePlayers'])->middleware('throttle:10,60');

    // Photo posts (profile grid). Literal '/posts' registered here, before the catch-all
    // {player}/* routes below, so it is never read as a {player} segment.
    Route::post('/posts', [PlayersController::class, 'storePost']);
    Route::post('/posts/{id}/caption', [PlayersController::class, 'updatePost'])->whereNumber('id');
    Route::delete('/posts/{id}', [PlayersController::class, 'destroyPost'])->whereNumber('id');
    // POST twin, same reason /{player}/unfollow has one: Android's HttpURLConnection has
    // no dependable DELETE path, so the app calls this instead of the verb above.
    Route::post('/posts/{id}/delete', [PlayersController::class, 'destroyPost'])->whereNumber('id');

    // ❤ on the Home feed. Three segments, so never read as a {player} by the catch-all below.
    Route::post('/posts/{id}/like', [PlayersController::class, 'likePost'])->whereNumber('id');
    Route::delete('/posts/{id}/like', [PlayersController::class, 'unlikePost'])->whereNumber('id');
    // POST twin — Android's HttpURLConnection has no dependable DELETE path.
    Route::post('/posts/{id}/unlike', [PlayersController::class, 'unlikePost'])->whereNumber('id');

    // Comments + saves (bookmarks) on a post.
    Route::post('/posts/{id}/comments', [PlayersController::class, 'addComment'])->whereNumber('id');
    Route::post('/posts/{id}/save', [PlayersController::class, 'savePost'])->whereNumber('id');
    // Report a post (or one comment under it, with comment_id) → /control → ActionBoard Home.
    Route::post('/posts/{id}/report', [PlayersController::class, 'reportPost'])->whereNumber('id')->middleware('throttle:30,60');
    Route::delete('/posts/{id}/save', [PlayersController::class, 'unsavePost'])->whereNumber('id');
    // POST twin for unsave — HttpURLConnection has no dependable DELETE path.
    Route::post('/posts/{id}/unsave', [PlayersController::class, 'unsavePost'])->whereNumber('id');

    // Social graph. {player} accepts an HRN id or an @handle (see resolvePlayer),
    // so a deep link from a shared profile works without the client translating.
    // Registered inside this literal-prefixed group so they never collide with the
    // catch-all `players/{playerId}` below — the same trap that made
    // `api/players/search` unreachable.
    Route::post('/{player}/follow', [PlayersController::class, 'follow']);
    Route::delete('/{player}/follow', [PlayersController::class, 'unfollow']);
    // POST twin: Android's HttpURLConnection has no usable DELETE-with-body path,
    // and the consumer app speaks the same dialect as the partner check-in route.
    Route::post('/{player}/unfollow', [PlayersController::class, 'unfollow']);
    Route::get('/{player}/followers', [PlayersController::class, 'followers']);
    Route::get('/{player}/following', [PlayersController::class, 'following']);

    // Safety actions. Same POST-twin dialect as unfollow, for the same reason.
    Route::post('/{player}/block', [PlayersController::class, 'block']);
    Route::delete('/{player}/block', [PlayersController::class, 'unblock']);
    Route::post('/{player}/unblock', [PlayersController::class, 'unblock']);
    Route::post('/{player}/report', [PlayersController::class, 'report']);
    // "Stop seeing their posts" — private Home-feed mute, `{ muted: bool }`.
    Route::post('/{player}/feed-mute', [PlayersController::class, 'feedMute']);
});

// -------------------------------------------------------------------------
//  Direct messages between players. Separate from /support, which is the
//  player <-> admin desk and cannot represent two players talking.
//  Gated on mutual follow inside DirectMessageService.
// -------------------------------------------------------------------------
Route::middleware('auth.jwt')->prefix('dm')->group(function (): void {
    Route::get('/', [DirectMessageController::class, 'index']);
    // Mutual follows — the honest contents of a "start chat / add to group" picker.
    Route::get('/eligible', [DirectMessageController::class, 'eligible']);
    // Group creation. Registered before /{id}/* so "group" is never read as an id.
    Route::post('/group', [DirectMessageController::class, 'group']);
    // Sharing a match / venue / player into a chat: the picker's list, and one card refreshed.
    Route::get('/share/search', [DirectMessageController::class, 'shareSearch']);
    Route::get('/share/card', [DirectMessageController::class, 'shareCard']);
    Route::post('/with/{playerId}', [DirectMessageController::class, 'with']);
    Route::get('/{id}/messages', [DirectMessageController::class, 'messages'])->whereNumber('id');
    Route::post('/{id}/messages', [DirectMessageController::class, 'send'])->whereNumber('id');
    // "Typing…" — a signal with no content, throttled server-side.
    Route::post('/{id}/typing', [DirectMessageController::class, 'typing'])->whereNumber('id');
    // Unsend your own message — the long-press action. Sender-only, enforced in the service.
    Route::delete('/{id}/messages/{message}', [DirectMessageController::class, 'unsend'])->whereNumber('id')->whereNumber('message');
    // React to a message — the emoji row on long press. Same emoji again clears it.
    Route::post('/{id}/messages/{message}/reaction', [DirectMessageController::class, 'react'])->whereNumber('id')->whereNumber('message');
    // Forward a message into another of your conversations.
    Route::post('/messages/{message}/forward', [DirectMessageController::class, 'forward'])->whereNumber('message');
    Route::post('/{id}/leave', [DirectMessageController::class, 'leave'])->whereNumber('id');
    // A photo message (multipart). Throttled harder than text: each one is a stored file.
    Route::post('/{id}/photo', [DirectMessageController::class, 'photo'])->whereNumber('id')->middleware('throttle:30,1');
    // Mute this thread for yourself — {hours: 8 | 168 | -1 forever | 0 unmute}.
    Route::post('/{id}/mute', [DirectMessageController::class, 'mute'])->whereNumber('id');
    // The info screen: members, admin, your mute.
    Route::get('/{id}/info', [DirectMessageController::class, 'info'])->whereNumber('id');
    // Group management. POST, not PATCH: the app's HttpURLConnection can't send PATCH.
    Route::post('/{id}/rename', [DirectMessageController::class, 'rename'])->whereNumber('id');
    Route::post('/{id}/members', [DirectMessageController::class, 'addMembers'])->whereNumber('id');
    Route::delete('/{id}/members/{playerId}', [DirectMessageController::class, 'removeMember'])->whereNumber('id');
    Route::post('/{id}/avatar', [DirectMessageController::class, 'avatar'])->whereNumber('id')->middleware('throttle:10,1');
    // Tier 2: this person's list (pin / archive / delete chat), edits and in-thread search.
    Route::post('/{id}/pin', [DirectMessageController::class, 'pin'])->whereNumber('id');
    Route::post('/{id}/archive', [DirectMessageController::class, 'archive'])->whereNumber('id');
    Route::post('/{id}/clear', [DirectMessageController::class, 'clear'])->whereNumber('id');
    Route::post('/{id}/messages/{message}/edit', [DirectMessageController::class, 'edit'])->whereNumber('id')->whereNumber('message');
    Route::get('/{id}/search', [DirectMessageController::class, 'search'])->whereNumber('id')->middleware('throttle:60,1');
    // Tier 3: message requests, voice notes, polls, team chats.
    Route::post('/{id}/request/accept', [DirectMessageController::class, 'acceptRequest'])->whereNumber('id');
    Route::post('/{id}/request/decline', [DirectMessageController::class, 'declineRequest'])->whereNumber('id');
    Route::post('/{id}/voice', [DirectMessageController::class, 'voice'])->whereNumber('id')->middleware('throttle:30,1');
    Route::post('/{id}/poll', [DirectMessageController::class, 'poll'])->whereNumber('id')->middleware('throttle:20,1');
    Route::post('/{id}/polls/{poll}/vote', [DirectMessageController::class, 'vote'])->whereNumber('id')->whereNumber('poll');
    Route::post('/match/{matchId}/team', [DirectMessageController::class, 'teamGroup'])->whereNumber('matchId');
});

// Public (read-only): view any player's ActionBoard profile by Player ID (HRN…).
// Registered after the literal /players/* routes above so it never shadows them.
//
// OPTIONAL auth, not none: a guest must still be able to open a shared profile, but a
// signed-in viewer needs `auth_user` populated or `social.is_following` is always false
// and the Follow button opens in the wrong state for everyone you already follow.
// Pairing a second phone to a match. No account required and none assumed — whoever is
// holding the camera phone may never have signed up. The pairing token is short-lived
// and single-use; the session token it mints is what the device uses afterwards, and
// the scorer can revoke it at any time.
Route::get('match-devices/{token}/preview', [MatchDeviceController::class, 'preview']);
Route::post('match-devices/claim', [MatchDeviceController::class, 'claim']);
Route::post('match-devices/heartbeat', [MatchDeviceController::class, 'heartbeat']);
// The camera's ~1s "is a ball being bowled" check. Per IP: a camera on ground Wi-Fi
// shares it with every phone there, so the limit is generous; the call is a cache read.
Route::post('match-devices/cue', [MatchDeviceController::class, 'cue'])->middleware('throttle:600,1');
Route::post('match-devices/clips', [MatchDeviceController::class, 'uploadClip']);

// "Players to follow" cards on the ActionBoard Live tab and Home feed. Literal segment
// registered BEFORE the players/{playerId} catch-all, which would otherwise read it as an id.
Route::middleware('auth.jwt.optional')->get('players/spotlight', [PlayersController::class, 'spotlight']);
// Same row, with the player ids the app matched in the viewer's phone book in the body (never
// the URL, so they stay out of access logs). Nothing is stored.
Route::middleware(['auth.jwt.optional', 'throttle:30,1'])->post('players/spotlight', [PlayersController::class, 'spotlight']);

Route::middleware('auth.jwt.optional')->get('players/{playerId}', [PlayersController::class, 'show']);

// Posts are public — a guest opening a shared profile sees the grid, same as the profile
// itself. OPTIONAL auth, not none: the owner viewing their own grid needs `auth_user` set
// or every cell comes back mine=false and the delete affordance disappears.
// Two segments, so it can never shadow (or be shadowed by) the literal /players/* routes
// or the single-segment players/{playerId} above.
Route::middleware('auth.jwt.optional')->get('players/{player}/posts', [PlayersController::class, 'posts']);

// Tournaments a player hosts — the profile's Tournaments tab. OPTIONAL auth so the host's
// own request comes back with `mine` set.
Route::middleware('auth.jwt.optional')->get('players/{player}/tournaments', [PlayersController::class, 'tournaments']);
// The profile's Trophies (match awards) and Badges (milestone ladders) tabs. Public, like the
// rest of a profile; two-segment paths, so the players/{playerId} catch-all can't swallow them.
Route::get('players/{player}/trophies', [PlayersController::class, 'trophies']);
Route::get('players/{player}/badges', [PlayersController::class, 'badges']);
Route::get('players/{player}/milestones', [PlayersController::class, 'milestones']);

// Player-hosted tournaments, every sport. Creating one is a ranked action (complete profile +
// trust gate in the controller); reading one is public.
Route::middleware(['auth.jwt', 'actionboard.profile'])
    ->post('tournaments', [TournamentsController::class, 'store']);
Route::middleware('auth.jwt.optional')
    ->get('tournaments/{id}', [TournamentsController::class, 'show'])
    ->whereNumber('id');
// Running a tournament (host only, checked in the controller): teams, fixtures.
Route::middleware(['auth.jwt', 'throttle:60,1'])->prefix('tournaments/{id}')->whereNumber('id')->group(function () {
    Route::post('teams', [\App\Http\Controllers\Api\TournamentBoardController::class, 'addTeam']);
    Route::delete('teams/{team}', [\App\Http\Controllers\Api\TournamentBoardController::class, 'removeTeam'])->whereNumber('team');
    Route::post('fixtures/generate', [\App\Http\Controllers\Api\TournamentBoardController::class, 'generate']);
    Route::post('fixtures/next-round', [\App\Http\Controllers\Api\TournamentBoardController::class, 'nextRound']);
    Route::post('fixtures', [\App\Http\Controllers\Api\TournamentBoardController::class, 'addFixture']);
    Route::delete('fixtures/{match}', [\App\Http\Controllers\Api\TournamentBoardController::class, 'removeFixture'])->whereNumber('match');
});

// The Instagram-style Home feed: recent posts from public accounts + a stories strip.
// OPTIONAL auth so a guest can browse; a signed-in viewer gets `liked`/`mine` populated.
// Literal 'posts/feed' — two segments, registered after the /players/* group, so it never
// collides with players/{playerId} or players/{player}/posts.
Route::middleware('auth.jwt.optional')->get('posts/feed', [PlayersController::class, 'feed']);
// Haraan Weekly Spotlight: last week's best nearby performance, for the Home feed.
Route::middleware('auth.jwt.optional')->get('actionboard/weekly-spotlight', [\App\Http\Controllers\Api\WeeklySpotlightController::class, 'show']);
// Likes, comments and shares on a spotlight post, addressed by "<week start>:<player id>".
Route::middleware('auth.jwt')->post('actionboard/weekly-spotlight/{key}/like', [\App\Http\Controllers\Api\WeeklySpotlightController::class, 'like']);
Route::middleware('auth.jwt')->post('actionboard/weekly-spotlight/{key}/unlike', [\App\Http\Controllers\Api\WeeklySpotlightController::class, 'unlike']);
Route::middleware('auth.jwt.optional')->get('actionboard/weekly-spotlight/{key}/comments', [\App\Http\Controllers\Api\WeeklySpotlightController::class, 'comments']);
Route::middleware(['auth.jwt', 'throttle:30,1'])->post('actionboard/weekly-spotlight/{key}/comments', [\App\Http\Controllers\Api\WeeklySpotlightController::class, 'addComment']);
Route::middleware(['auth.jwt.optional', 'throttle:60,1'])->post('actionboard/weekly-spotlight/{key}/share', [\App\Http\Controllers\Api\WeeklySpotlightController::class, 'share']);

// A post's comment thread (public, read-only). Optional auth. Two segments after `posts`.
Route::middleware('auth.jwt.optional')->get('posts/{id}/comments', [PlayersController::class, 'comments'])->whereNumber('id');

// The ground a match is played at, and what has happened there before. Declared OUTSIDE
// the ranked-actions group on purpose: that group carries auth.jwt AND the
// actionboard.profile gate, and a ground's record is not private to the people standing
// on it — the Insights tab is readable by anyone watching the match, signed in or not.
Route::middleware('auth.jwt.optional')->get('matches/{id}/ground', [MatchesController::class, 'ground'])->whereNumber('id');

// Cricket IQ: one player's innings in this match, read back to them. Public alongside the
// rest of the Insights tab.
Route::middleware('auth.jwt.optional')->get('matches/{id}/iq', [MatchesController::class, 'iq'])->whereNumber('id');

// A player's last five innings with bat and ball. Public: the Insights tab is readable
// by anyone watching, and a player's recent scores are not private to them.
Route::get('players/{playerId}/form', [PlayersController::class, 'form']);

// Ranked actions require a complete ActionBoard profile (auth.jwt + gate).
Route::middleware(['auth.jwt', 'actionboard.profile'])->prefix('matches')->group(function (): void {
    Route::post('/', [MatchesController::class, 'store']);
    // The creator's not-yet-started matches (future kick-offs + skipped-toss ones),
    // for the app's Scheduled tab. Literal segment, so never read as a {id}.
    Route::get('/scheduled', [MatchesController::class, 'scheduled']);
    // "Play again": a played match's sides, squads and format, to create it again.
    Route::get('/{id}/rematch', [MatchesController::class, 'rematch'])->whereNumber('id');

    // Join-a-match: request to join an open match, and the owner's request inbox.
    Route::get('/join-requests', [MatchJoinController::class, 'incoming']);
    Route::post('/join-requests/{id}/respond', [MatchJoinController::class, 'respond'])->whereNumber('id');
    // Join a PRIVATE match to play, by its share code (the code is the invitation).
    Route::get('/join-by-code/{code}', [MatchJoinController::class, 'codePreview'])->middleware('throttle:30,1');
    Route::post('/join-by-code', [MatchJoinController::class, 'joinByCode'])->middleware('throttle:15,1');
    Route::post('/{id}/join', [MatchJoinController::class, 'requestJoin'])->whereNumber('id');
    Route::delete('/{id}/join', [MatchJoinController::class, 'cancelJoin'])->whereNumber('id');
    Route::post('/{id}/team-logo', [MatchesController::class, 'uploadTeamLogo']); // custom team crest
    Route::post('/{id}/complete', [MatchesController::class, 'complete']);
    Route::post('/{id}/confirm', [MatchesController::class, 'confirm']);   // captain confirm → Medium
    Route::post('/{id}/verify', [MatchesController::class, 'verify']);     // organizer/venue → High/Verified
    Route::post('/{id}/dispute', [MatchesController::class, 'dispute']);   // reputation penalty
    Route::post('/{id}/score-action', [MatchesController::class, 'scoreAction']);

    // Live commentary, scorer side: go on air (Hero), keep the broadcast alive, stop it.
    Route::post('/{id}/commentary', [\App\Http\Controllers\Api\MatchCommentaryController::class, 'start'])->whereNumber('id');
    Route::post('/{id}/commentary/{session}/heartbeat', [\App\Http\Controllers\Api\MatchCommentaryController::class, 'heartbeat'])->whereNumber(['id', 'session']);
    Route::delete('/{id}/commentary/{session}', [\App\Http\Controllers\Api\MatchCommentaryController::class, 'stop'])->whereNumber(['id', 'session']);

    // YouTube Live, streamer side: create the broadcast on the scorer's own channel, keep it
    // alive, end it. The video goes phone → YouTube; see YouTubeLiveController.
    Route::post('/{id}/stream', [\App\Http\Controllers\Api\YouTubeLiveController::class, 'start'])->whereNumber('id')->middleware('throttle:10,1');
    Route::post('/{id}/stream/{stream}/heartbeat', [\App\Http\Controllers\Api\YouTubeLiveController::class, 'heartbeat'])->whereNumber(['id', 'stream']);
    Route::delete('/{id}/stream/{stream}', [\App\Http\Controllers\Api\YouTubeLiveController::class, 'stop'])->whereNumber(['id', 'stream']);

    // Multi-device match sessions: the scorer opens a pairing for a role, lists what is
    // attached, and can cut any of it loose. Creator-only — see MatchDeviceController.
    Route::post('/{id}/devices', [MatchDeviceController::class, 'store']);
    Route::get('/{id}/devices', [MatchDeviceController::class, 'index']);
    Route::delete('/{id}/devices/{deviceId}', [MatchDeviceController::class, 'destroy']);
    Route::get('/{id}/clips', [MatchDeviceController::class, 'clips']);
    // On demand, never per ball: a review costs a video model call, and only an appealed
    // delivery is worth one. Scorer-only, like the clips themselves.
    Route::post('/{id}/clips/{clipId}/review', [MatchDeviceController::class, 'reviewClip']);
    // Polled while the queued review runs. One row read, no model call.
    Route::get('/{id}/clips/{clipId}/review', [MatchDeviceController::class, 'reviewStatus']);

    // Football / badminton scoring. Deliberately separate from /score-action:
    // cricket keeps its per-ball pipeline, and recordEvent refuses cricket, so a
    // cricket score can never be moved by two competing mechanisms.
    // The client posts WHAT HAPPENED; the server derives the scoreline.
    Route::post('/{id}/events', [MatchesController::class, 'recordEvent']);
    Route::post('/{id}/events/undo', [MatchesController::class, 'undoEvent']);
    Route::get('/{id}/events/undone', [MatchesController::class, 'undoneEvents'])->whereNumber('id');
    Route::post('/{id}/events/{eventId}/restore', [MatchesController::class, 'restoreEvent'])->whereNumber('id')->whereNumber('eventId');
    // Match-stat tallies (shots, corners, fouls…) — inc/dec by one. Never scoring.
    Route::post('/{id}/stat', [MatchesController::class, 'adjustStat']);
    Route::post('/{id}/sport-state', [MatchesController::class, 'updateSportState']);
});

// Timeline read — signed in, but not creator-gated: anyone who can see the match
// can see how it unfolded.
// Visibility-checked in the controller: a private match's event log is readable only by
// its creator, a registered squad member, or someone holding the share code (?code=).
Route::middleware('auth.jwt.optional')->get('/matches/{id}/events', [MatchesController::class, 'events'])->whereNumber('id');

// -------------------------------------------------------------------------
//  Leaderboards (public, read-only)
// -------------------------------------------------------------------------

Route::prefix('leaderboards')->group(function (): void {
    Route::get('/all-time', [LeaderboardsController::class, 'allTime']);
    Route::get('/{scope}', [LeaderboardsController::class, 'monthly']); // india|state|district
});

// -------------------------------------------------------------------------
//  District Home — local community snapshot (optional auth → defaults to the
//  viewer's own district).
// -------------------------------------------------------------------------

Route::middleware('auth.jwt.optional')->get('/districts/summary', [DistrictsController::class, 'summary']);

// -------------------------------------------------------------------------
//  Payments (Razorpay Standard Checkout) — LOCAL DEMO ONLY
//  Real checkout never uses these: bookings, event tickets and desk registration
//  create their Razorpay orders server-side from a priced booking (BookingsController,
//  EventBookingController), so the amount can't be chosen by the client. These two
//  accept a free-form amount from an unauthenticated caller and exist only for the
//  local /pay demo page, so they are registered in the local environment and nowhere
//  else — on production they 404, exactly like /pay.
// -------------------------------------------------------------------------

if (app()->environment('local')) {
    Route::middleware('throttle:payments')->group(function (): void {
        Route::post('/create-order', [RazorpayController::class, 'createOrder']);
        Route::post('/verify-payment', [RazorpayController::class, 'verifyPayment']);
    });
}

// -------------------------------------------------------------------------
//  Bookings
// -------------------------------------------------------------------------

Route::middleware('auth.jwt')->prefix('bookings')->group(function (): void {
    Route::get('/', [BookingsController::class, 'index']);
    Route::post('/venue', [BookingsController::class, 'storeVenue']);
    Route::post('/validate-coupon', [BookingsController::class, 'validateCoupon']);
    Route::post('/quote', [BookingsController::class, 'quote']);
    // Payment: reserve (store) → confirm after checkout, status check, or release an abandoned hold.
    Route::post('/confirm', [BookingsController::class, 'confirm']);
    Route::post('/status', [BookingsController::class, 'status']);
    Route::post('/release', [BookingsController::class, 'release']);
    Route::post('/upi-qr', [BookingsController::class, 'upiQr'])->middleware('throttle:20,1');
    Route::post('/upi-qr/status', [BookingsController::class, 'upiQrStatus'])->middleware('throttle:60,1');
    Route::get('/{id}', [BookingsController::class, 'show']);
    Route::post('/', [BookingsController::class, 'store']);
    Route::patch('/{id}/cancel', [BookingsController::class, 'cancel']);
    Route::post('/{id}/cancel', [BookingsController::class, 'cancel']);
    Route::post('/{id}/reschedule', [BookingsController::class, 'reschedule']);
});

// -------------------------------------------------------------------------
//  Partner API — dashboard/read endpoints for the partner mobile app.
//  Scoped to the signed-in partner (auth.jwt + auth.partner). Ticket check-in
//  reuses the host-gated /api/bookings/resolve + check-in routes above.
// -------------------------------------------------------------------------

Route::middleware(['auth.jwt', 'auth.partner'])
    ->prefix('partner')
    ->controller(PartnerController::class)
    ->group(function (): void {
        // The shell: business, capabilities, the branches this caller may act on,
        // and their altitude. Every client calls this first.
        Route::get('/context', 'context');
        Route::get('/overview', 'overview');
        Route::get('/today', 'today');
        Route::get('/insights', 'insights');
        // What players said: average, 5→1 spread, latest live reviews.
        Route::get('/reviews', 'reviews');
        Route::get('/insights/customers', 'insightCustomers');
        Route::get('/events', 'events');
        Route::get('/events/{id}', 'showEvent')->whereNumber('id');
        Route::get('/events/{id}/analytics', 'eventAnalytics')->whereNumber('id');
        Route::get('/manager', 'manager');
        Route::get('/venues', 'venues');
        Route::get('/venues/{id}', 'showVenue')->whereNumber('id');
        Route::get('/venues/{id}/analytics', 'venueAnalytics')->whereNumber('id');
        Route::get('/venues/{id}/day', 'venueDay')->whereNumber('id');
        Route::get('/venues/{id}/slots', 'venueSlots')->whereNumber('id');
        Route::get('/venues/{id}/courts', 'venueCourts')->whereNumber('id');
        Route::get('/venues/{id}/hours', 'venueHours')->whereNumber('id');
        Route::get('/bookings', 'bookings');
        // Games on this partner's courts: booking-linked, plus public matches
        // whose GPS lands on the venue. Read-only.
        Route::get('/matches', 'matches');

        // --- Write actions gated by staff capability (owners hold all) ---
        Route::middleware('partner.can:pricing')->group(function (): void {
            Route::post('/venues/{id}/slots/generate', 'generateSlots')->whereNumber('id');
            Route::post('/venues/{id}/hours', 'saveVenueHours')->whereNumber('id');
            Route::post('/venues/{id}/slots', 'saveSlot')->whereNumber('id');
            Route::post('/venues/{id}/slots/{slotId}', 'saveSlot')->whereNumber('id')->whereNumber('slotId');
            Route::delete('/venues/{id}/slots/{slotId}', 'deleteSlot')->whereNumber('id')->whereNumber('slotId');
            Route::post('/venues/{id}/courts/{courtId}', 'saveCourt')->whereNumber('id')->whereNumber('courtId');
            Route::post('/academy', 'saveBatch');
            Route::post('/academy/{id}', 'saveBatch')->whereNumber('id');
            Route::post('/packages', 'savePackage');
            Route::post('/packages/{id}', 'savePackage')->whereNumber('id');
        });
        Route::middleware('partner.can:bookings')->group(function (): void {
            Route::post('/venues/{id}/bookings', 'storeOfflineBooking')->whereNumber('id');
            Route::post('/venues/{id}/block', 'blockDate')->whereNumber('id');
            Route::delete('/venues/{id}/block', 'unblockDate')->whereNumber('id');
            Route::post('/venues/{id}/court-blocks', 'blockCourt')->whereNumber('id');
            Route::delete('/venues/{id}/court-blocks/{blockId}', 'unblockCourt')->whereNumber('id')->whereNumber('blockId');
            Route::patch('/bookings/{id}/cancel', 'cancelBooking')->whereNumber('id');
            Route::post('/bookings/{id}/cancel', 'cancelBooking')->whereNumber('id'); // app (no PATCH)
            Route::post('/bookings/{id}/payment-status', 'paymentStatus')->whereNumber('id');
            Route::post('/bookings/{id}/payment-request', 'paymentRequest')->whereNumber('id');
            Route::post('/bookings/{id}/collect', 'collectAtDesk')->whereNumber('id');
        });
        // Academy + packages are desk work: the front desk marks attendance, takes
        // fees, sells passes and looks a customer's pass up. Defining a batch or an
        // offer (prices) stays under 'pricing' above. Finance can still read.
        Route::middleware('partner.can:bookings|reports')->group(function (): void {
            Route::get('/academy', 'academy');
            Route::get('/academy/{id}/roster', 'batchRoster')->whereNumber('id');
            Route::get('/academy/enrollments/{id}', 'enrollmentDetail')->whereNumber('id');
            Route::get('/packages', 'packages');
            Route::get('/packages/holder', 'packageHolder');
            Route::get('/packages/holders/{id}', 'packageHolderDetail')->whereNumber('id');
        });
        Route::middleware('partner.can:bookings')->group(function (): void {
            Route::post('/academy/{id}/enroll', 'enrollStudent')->whereNumber('id');
            Route::post('/academy/attendance', 'markAttendance');
            Route::post('/academy/{id}/attendance/all', 'markAllAttendance')->whereNumber('id');
            Route::post('/academy/enrollments/{id}/fee', 'collectBatchFee')->whereNumber('id');
            Route::post('/academy/enrollments/{id}/remove', 'removeStudent')->whereNumber('id');
            Route::post('/packages/{id}/sell', 'sellPackage')->whereNumber('id');
        });
        Route::middleware('partner.can:checkin')->post('/check-in', 'checkInByCode');
        Route::middleware('partner.can:reports')->group(function (): void {
            Route::get('/reports/bookings', 'bookingsReport');
            // Settlement is money-sensitive: same 'reports' gate as Earnings, and
            // the destination itself is only ever returned masked.
            Route::get('/customers', 'customers');
            Route::get('/payouts', 'payouts');
            Route::post('/payouts/account', 'savePayoutAccount');
            Route::delete('/payouts/account/pending', 'cancelPayoutChange');
        });

        // Invoices: settlement statement, commission tax invoice, TDS/TCS certificate, Form 16A.
        Route::middleware('partner.can:reports')
            ->controller(\App\Http\Controllers\PartnerInvoicesController::class)
            ->group(function (): void {
                Route::get('/invoices', 'index');
                Route::get('/invoices/quarter/{fy}/{q}', 'apiQuarter')->where('fy', '\d{4}-\d{2}')->whereNumber('q');
                Route::get('/invoices/form16a/{id}', 'apiForm16a')->whereNumber('id');
                Route::get('/invoices/{id}/{doc}', 'apiDocument')->whereNumber('id')->whereIn('doc', \App\Services\PartnerDocuments::BATCH_DOCS);
                Route::post('/tax-profile', 'saveTaxProfile');
            });

        // --- Staff management (owner-only; desk persons never hold 'staff') ---
        Route::middleware('partner.can:staff')->group(function (): void {
            Route::get('/staff', 'staff');
            Route::post('/staff', 'createStaff');
            Route::post('/staff/{id}', 'updateStaff')->whereNumber('id');
            Route::delete('/staff/{id}', 'deleteStaff')->whereNumber('id');
            Route::post('/staff/{id}/suspend', 'suspendStaff')->whereNumber('id');
            Route::post('/staff/{id}/invite', 'inviteStaff')->whereNumber('id');
        });
    });

Route::middleware(['auth.jwt', 'auth.partner'])
    ->prefix('partner')
    ->controller(ShiftController::class)
    ->group(function (): void {
        Route::get('/venues/{id}/shift/current', 'current')->whereNumber('id');
        Route::post('/venues/{id}/shift/open', 'open')->whereNumber('id');
        Route::post('/venues/{id}/shift/drop', 'drop')->whereNumber('id');
        Route::post('/venues/{id}/shift/close', 'close')->whereNumber('id');
        Route::get('/venues/{id}/shifts', 'history')->whereNumber('id');
        Route::get('/venues/{id}/shifts/{shiftId}', 'show')->whereNumber('id')->whereNumber('shiftId');
    });

Route::middleware(['auth.jwt', 'auth.partner'])
    ->prefix('partner')
    ->controller(StandingContractController::class)
    ->group(function (): void {
        Route::get('/venues/{id}/standing-contracts/dashboard', 'dashboard')->whereNumber('id');
        Route::get('/venues/{id}/standing-contracts', 'index')->whereNumber('id');
        Route::post('/venues/{id}/standing-contracts/check-conflicts', 'checkConflicts')->whereNumber('id')->middleware('partner.can:bookings');
        Route::post('/venues/{id}/standing-contracts', 'store')->whereNumber('id')->middleware('partner.can:bookings');
        Route::get('/venues/{id}/standing-contracts/{contractId}', 'show')->whereNumber('id')->whereNumber('contractId');
        Route::post('/venues/{id}/standing-contracts/{contractId}/skip-date', 'skipDate')->whereNumber('id')->whereNumber('contractId')->middleware('partner.can:bookings');
        Route::post('/venues/{id}/standing-contracts/{contractId}/pause', 'pause')->whereNumber('id')->whereNumber('contractId')->middleware('partner.can:bookings');
        Route::post('/venues/{id}/standing-contracts/{contractId}/resume', 'resume')->whereNumber('id')->whereNumber('contractId')->middleware('partner.can:bookings');
        Route::post('/venues/{id}/standing-contracts/{contractId}/terminate', 'terminate')->whereNumber('id')->whereNumber('contractId')->middleware('partner.can:bookings');
        Route::post('/venues/{id}/standing-contracts/{contractId}/transfer-court', 'transferCourt')->whereNumber('id')->whereNumber('contractId')->middleware('partner.can:bookings');
        Route::post('/venues/{id}/standing-contracts/{contractId}/attendance', 'attendance')->whereNumber('id')->whereNumber('contractId')->middleware('partner.can:bookings');
        Route::post('/venues/{id}/standing-contracts/{contractId}/payment', 'payment')->whereNumber('id')->whereNumber('contractId')->middleware('partner.can:bookings');
    });

Route::middleware(['auth.jwt', 'auth.partner'])
    ->prefix('partner')
    ->controller(PricingMatrixController::class)
    ->group(function (): void {
        Route::get('/venues/{id}/pricing/dashboard', 'dashboard')->whereNumber('id');
        Route::get('/venues/{id}/pricing/matrix', 'matrix')->whereNumber('id');
        Route::get('/venues/{id}/pricing/rules', 'rules')->whereNumber('id');
        Route::post('/venues/{id}/pricing/rules', 'storeRule')->whereNumber('id')->middleware('partner.can:pricing');
        Route::put('/venues/{id}/pricing/rules/{ruleId}', 'updateRule')->whereNumber('id')->whereNumber('ruleId')->middleware('partner.can:pricing');
        Route::post('/venues/{id}/pricing/rules/{ruleId}/toggle', 'toggleRule')->whereNumber('id')->whereNumber('ruleId')->middleware('partner.can:pricing');
        Route::delete('/venues/{id}/pricing/rules/{ruleId}', 'destroyRule')->whereNumber('id')->whereNumber('ruleId')->middleware('partner.can:pricing');
        Route::get('/venues/{id}/pricing/hierarchy', 'hierarchy')->whereNumber('id');
        Route::post('/venues/{id}/pricing/hierarchy/split', 'splitCourt')->whereNumber('id')->middleware('partner.can:pricing');
        Route::post('/venues/{id}/pricing/hierarchy/merge', 'mergeCourts')->whereNumber('id')->middleware('partner.can:pricing');
        Route::get('/venues/{id}/pricing/recommendations', 'recommendations')->whereNumber('id');
        Route::post('/venues/{id}/pricing/recommendations/apply', 'applyRecommendation')->whereNumber('id')->middleware('partner.can:pricing');
    });

Route::middleware(['auth.jwt', 'auth.partner'])
    ->prefix('partner')
    ->controller(WhatsAppDeskController::class)
    ->group(function (): void {
        Route::get('/venues/{id}/whatsapp/dashboard', 'dashboard')->whereNumber('id')->middleware('partner.can:bookings');
        Route::get('/venues/{id}/whatsapp/conversations', 'index')->whereNumber('id')->middleware('partner.can:bookings');
        Route::get('/venues/{id}/whatsapp/conversations/{convId}', 'show')->whereNumber('id')->whereNumber('convId')->middleware('partner.can:bookings');
        Route::post('/venues/{id}/whatsapp/conversations/{convId}/messages', 'sendMessage')->whereNumber('id')->whereNumber('convId')->middleware('partner.can:bookings');
        Route::post('/venues/{id}/whatsapp/conversations/{convId}/extract-intent', 'extractIntent')->whereNumber('id')->whereNumber('convId')->middleware('partner.can:bookings');
        Route::post('/venues/{id}/whatsapp/conversations/{convId}/hold-slot', 'holdSlot')->whereNumber('id')->whereNumber('convId')->middleware('partner.can:bookings');
        Route::post('/venues/{id}/whatsapp/conversations/{convId}/release-hold', 'releaseHold')->whereNumber('id')->whereNumber('convId')->middleware('partner.can:bookings');
        Route::post('/venues/{id}/whatsapp/conversations/{convId}/send-payment-link', 'sendPaymentLink')->whereNumber('id')->whereNumber('convId')->middleware('partner.can:bookings');
        Route::post('/venues/{id}/whatsapp/conversations/{convId}/payment-status', 'paymentStatus')->whereNumber('id')->whereNumber('convId')->middleware('partner.can:bookings');
        Route::post('/venues/{id}/whatsapp/conversations/{convId}/mark-paid', 'markPaid')->whereNumber('id')->whereNumber('convId')->middleware('partner.can:bookings');
        Route::post('/venues/{id}/whatsapp/conversations/{convId}/notes', 'addNote')->whereNumber('id')->whereNumber('convId')->middleware('partner.can:bookings');
        Route::post('/venues/{id}/whatsapp/conversations/{convId}/assign', 'assignStaff')->whereNumber('id')->whereNumber('convId')->middleware('partner.can:bookings');
        Route::get('/venues/{id}/whatsapp/quick-replies', 'quickReplies')->whereNumber('id')->middleware('partner.can:bookings');
        Route::get('/venues/{id}/whatsapp/availability', 'availability')->whereNumber('id')->middleware('partner.can:bookings');
    });

Route::middleware(['auth.jwt', 'auth.partner'])
    ->prefix('partner')
    ->controller(OwnerOperationsController::class)
    ->group(function (): void {
        Route::get('/venues/{id}/operations/overview', 'overview')->whereNumber('id')->middleware('partner.can:reports');
        Route::get('/venues/{id}/operations/revenue', 'revenue')->whereNumber('id')->middleware('partner.can:reports');
        Route::get('/venues/{id}/operations/occupancy', 'occupancy')->whereNumber('id')->middleware('partner.can:reports');
        Route::get('/venues/{id}/operations/staff', 'staff')->whereNumber('id')->middleware('partner.can:reports');
        Route::get('/venues/{id}/operations/funnel', 'funnel')->whereNumber('id')->middleware('partner.can:reports');
        Route::get('/venues/{id}/operations/alerts', 'alerts')->whereNumber('id')->middleware('partner.can:reports');
        Route::post('/venues/{id}/operations/alerts/{alertId}/resolve', 'resolveAlert')->whereNumber('id')->whereNumber('alertId')->middleware('partner.can:reports');
        Route::get('/venues/{id}/operations/suggestions', 'suggestions')->whereNumber('id')->middleware('partner.can:reports');
        Route::post('/venues/{id}/operations/suggestions/{suggestionId}/apply', 'applySuggestion')->whereNumber('id')->whereNumber('suggestionId')->middleware('partner.can:reports');
        Route::post('/venues/{id}/operations/suggestions/{suggestionId}/dismiss', 'dismissSuggestion')->whereNumber('id')->whereNumber('suggestionId')->middleware('partner.can:reports');
    });

// ─────────────────────────────────────────────────────────────────────────────
//  Member plans (Free / Pro / Hero) — see docs/member-subscriptions-design.md.
//  Separate from partner billing end to end: own tables, service, webhook and secret.
// ─────────────────────────────────────────────────────────────────────────────
// Post-match rewards (docs/post-match-rewards-design.md). Every grant route is scoped to the
// caller — another player's reward id is a 404. Bonus XP here never touches competitive XP.
Route::middleware(['auth.jwt', 'throttle:60,1'])->group(function (): void {
    Route::get('/matches/{id}/rewards', [RewardsController::class, 'forMatch'])->whereNumber('id');
    Route::post('/matches/{id}/rewards/seen', [RewardsController::class, 'seen'])->whereNumber('id');
    Route::prefix('rewards')->controller(RewardsController::class)->group(function (): void {
        Route::get('/', 'index');
        Route::get('/summary', 'summary');
        Route::get('/ad-sessions/{nonce}', 'adStatus')->where('nonce', '[A-Za-z0-9]{20,64}');
        Route::get('/{id}', 'show')->whereNumber('id');
        Route::post('/{id}/claim', 'claim')->whereNumber('id')->middleware('throttle:20,1');
        Route::post('/{id}/ad-session', 'startAd')->whereNumber('id')->middleware('throttle:20,1');
    });
});

// AdMob rewarded-ad server-side verification. Unauthenticated by necessity: Google calls it.
// Trusted only through Google's ECDSA signature (see AdMobVerifier) — no shared secret.
Route::middleware('throttle:120,1')->get('/webhooks/admob/rewarded', [RewardsController::class, 'admobCallback']);

Route::middleware('auth.jwt.optional')->get('/membership/plans', [MembershipController::class, 'plans']);
Route::middleware('auth.jwt.optional')->get('/membership/app-icons', [MembershipController::class, 'appIcons']);

Route::middleware('auth.jwt')->prefix('membership')->controller(MembershipController::class)->group(function (): void {
    Route::get('/', 'show');
    Route::get('/payments', 'payments');
    Route::post('/abandon', 'abandon');
    // Sports chosen for advanced insights (plans with a fixed number of sports).
    Route::get('/insight-sports', 'insightSports');
    Route::put('/insight-sports', 'saveInsightSports')->middleware('throttle:20,1');
    Route::middleware('throttle:payments')->group(function (): void {
        Route::post('/subscribe', 'subscribe');
        Route::post('/verify', 'verify');
        Route::post('/cancel', 'cancel');
    });
});

// Member subscription webhook. Unauthenticated by necessity; the HMAC signature (member
// secret, distinct from the partner webhook's) is the authentication and it fails closed.
Route::post('/webhooks/razorpay/members', [MemberRazorpayWebhookController::class, 'handle'])
    ->middleware('throttle:60,1')
    ->name('webhooks.razorpay.members');

// Razorpay billing webhook — subscription lifecycle and prepaid credit grants.
// Unauthenticated by necessity; the HMAC signature check in the controller is
// the authentication, and it fails closed.
Route::post('/webhooks/razorpay', [RazorpayWebhookController::class, 'handle'])
    ->middleware('throttle:60,1')
    ->name('webhooks.razorpay');

// Meta / Instagram webhook. GET is the one-time subscription handshake; POST
// carries message events, signed with the app secret. Both fail closed.
// One callback URL for the whole Meta app: Instagram DMs arrive as
// entry[].messaging[], WhatsApp Cloud as entry[].changes[] — same signature.
Route::get('/webhooks/meta', [MetaWebhookController::class, 'verify'])
    ->name('webhooks.meta.verify');
Route::post('/webhooks/meta', [MetaWebhookController::class, 'handle'])
    ->middleware('throttle:240,1')
    ->name('webhooks.meta');

// Alias kept so a callback already pointed here doesn't break.
Route::get('/webhooks/meta/instagram', [MetaWebhookController::class, 'verify']);
Route::post('/webhooks/meta/instagram', [MetaWebhookController::class, 'handle'])
    ->middleware('throttle:240,1');

// MSG91 inbound WhatsApp, when MSG91 is the BSP instead of Meta. Same destination
// (InboundMessages), different envelope. MSG91 signs nothing, so a shared secret in
// a request header is the authentication — configured in the panel under the
// number's Action menu → Webhook — and it fails closed.
Route::post('/webhooks/msg91/whatsapp', [Msg91WebhookController::class, 'handle'])
    ->middleware('throttle:240,1')
    ->name('webhooks.msg91.whatsapp');

// GET is a reachability check only — it carries no data and does nothing. It
// exists because a provider validating the URL (or a human pasting it into a
// browser) otherwise gets a 405, which reads as a broken endpoint.
Route::get('/webhooks/msg91/whatsapp', [Msg91WebhookController::class, 'ping'])
    ->middleware('throttle:60,1')
    ->name('webhooks.msg91.whatsapp.ping');

// -------------------------------------------------------------------------
//  Workforce Operating System — Edge Ingestion, Intelligence & Health
// -------------------------------------------------------------------------

Route::prefix('v1/workforce')->middleware('auth.jwt')->group(function (): void {
    // Health & System Monitoring
    Route::get('/health', function (WorkforceHealthService $service) {
        return response()->json($service->checkHealth());
    })->middleware('throttle:60,1');

    // Edge Ingestion & Sync (Phase 3)
    Route::post('/punch', [WorkforceSyncController::class, 'punch'])
        ->middleware('throttle:120,1');
    Route::post('/sync-batch', [WorkforceSyncController::class, 'syncBatch'])
        ->middleware('throttle:120,1');

    // Workforce Intelligence, Predictive Labor & Statutory Payroll (Phase 4)
    Route::post('/roster/auto-schedule', [WorkforceIntelligenceController::class, 'autoSchedule'])
        ->middleware('throttle:60,1');
    Route::get('/labor/forecast', [WorkforceIntelligenceController::class, 'forecastLabor'])
        ->middleware('throttle:60,1');
    Route::post('/payroll/generate-batch', [WorkforceIntelligenceController::class, 'generatePayrollBatch'])
        ->middleware('throttle:60,1');
    Route::post('/payroll/lock-batch', [WorkforceIntelligenceController::class, 'lockPayrollBatch'])
        ->middleware('throttle:60,1');
    Route::get('/payroll/compliance-export', [WorkforceIntelligenceController::class, 'complianceExport'])
        ->middleware('throttle:60,1');
});

// What Haraan changed on the partner's account: feed, read marks, private live channel.
Route::middleware(['auth.jwt', 'auth.partner'])
    ->prefix('partner')
    ->controller(\App\Http\Controllers\Api\PartnerUpdatesController::class)
    ->group(function (): void {
        Route::get('/updates', 'index');
        Route::post('/updates/seen', 'seen');
        Route::post('/realtime/auth', 'auth')->middleware('throttle:30,1');
    });
