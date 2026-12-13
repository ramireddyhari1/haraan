<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Http\Resources\UserResource;
use App\Models\RememberedLogin;
use App\Models\User;
use App\Support\JwtService;
use App\Support\PlatformRules;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Str;

/**
 * One-tap "Continue as …" on the app sign-in screen — the Zomato / iPhone style return
 * to an account this phone was signed in to, with no code or password.
 *
 * Why it is safe enough to skip the code:
 *  - The key is minted only for a phone that already proved who it is (a live session).
 *  - It works only from the same app install (X-Device-Id), so a copied key is useless
 *    elsewhere.
 *  - Every "sign out everywhere" (password change, suspension, admin revoke, account
 *    deletion) moves token_version and kills it.
 *  - It is single-use: each sign-in returns a fresh key and burns the old one.
 *  - /control → Platform rules → Sign-in codes can switch it off and set how long it lasts.
 */
final class QuickLoginController extends Controller
{
    public static function enabled(): bool
    {
        return PlatformRules::bool('otp.one_tap_enabled');
    }

    /** Signed in: give this phone a key to come back with. Replaces its previous key for this account. */
    public function remember(Request $request): JsonResponse
    {
        $user = $request->attributes->get('auth_user');
        if (! $user instanceof User) {
            return response()->json(['error' => 'Unauthorized'], 401);
        }
        if (! self::enabled()) {
            return response()->json(['enabled' => false]);
        }
        $install = $this->installId($request);
        if ($install === null) {
            return response()->json(['enabled' => false, 'error' => 'This phone did not say who it is.'], 422);
        }

        return response()->json(['enabled' => true] + $this->mint($user, $install));
    }

    /** Signed out: trade a key for a session. */
    public function login(Request $request): JsonResponse
    {
        if (! self::enabled()) {
            return response()->json(['error' => 'one_tap_off', 'message' => 'Sign in with your phone number, email or Google.'], 403);
        }
        $data = $request->validate(['quick_token' => ['required', 'string', 'max:200']]);
        $row = $this->liveRow((string) $data['quick_token'], $this->installId($request));
        if ($row === null) {
            return response()->json(['error' => 'expired', 'message' => 'Please sign in again to continue.'], 401);
        }

        /** @var User $user */
        $user = $row->user;
        // Burn before issuing: a key is good for exactly one sign-in.
        $row->delete();

        // Throws AccountSuspendedException (rendered as 403) for a suspended account.
        $token = JwtService::issueForUser($user, (string) config('app.jwt_secret'));

        return response()->json([
            'message' => 'Welcome back!',
            'token' => $token,
            'user' => new UserResource($user),
        ] + $this->mint($user, (string) $row->install_id));
    }

    /**
     * Which of these keys still work from this phone — so the sign-in screen never offers a
     * "Continue as" that would only fail. Reads nothing back but yes/no.
     */
    public function check(Request $request): JsonResponse
    {
        $data = $request->validate([
            'quick_tokens' => ['present', 'array', 'max:10'],
            'quick_tokens.*' => ['string', 'max:200'],
        ]);
        if (! self::enabled()) {
            return response()->json(['enabled' => false, 'valid' => array_map(fn () => false, $data['quick_tokens'])]);
        }
        $install = $this->installId($request);

        return response()->json([
            'enabled' => true,
            'valid' => array_map(fn ($t) => $this->liveRow((string) $t, $install) !== null, array_values($data['quick_tokens'])),
        ]);
    }

    /** "Remove from this phone" on the sign-in screen. Always succeeds. */
    public function forget(Request $request): JsonResponse
    {
        $data = $request->validate(['quick_token' => ['required', 'string', 'max:200']]);
        RememberedLogin::query()->where('token_hash', RememberedLogin::hash((string) $data['quick_token']))->delete();

        return response()->json(['forgotten' => true]);
    }

    /** @return array{quick_token: string, quick_expires_at: string} */
    private function mint(User $user, string $install): array
    {
        RememberedLogin::query()->where('user_id', $user->id)->where('install_id', $install)->delete();

        $plain = 'qt_'.Str::random(64);
        $days = max(1, PlatformRules::int('otp.one_tap_days'));
        $row = RememberedLogin::query()->create([
            'user_id' => $user->id,
            'token_hash' => RememberedLogin::hash($plain),
            'install_id' => $install,
            'token_version' => (int) ($user->token_version ?? 0),
            'expires_at' => now()->addDays($days),
        ]);

        return ['quick_token' => $plain, 'quick_expires_at' => $row->expires_at->toIso8601String()];
    }

    /** The key's row when it may still sign in from this install; dead rows are deleted on sight. */
    private function liveRow(string $plain, ?string $install): ?RememberedLogin
    {
        $row = RememberedLogin::query()->with('user')->where('token_hash', RememberedLogin::hash($plain))->first();
        if ($row === null) {
            return null;
        }
        $user = $row->user;
        $dead = $user === null
            || $row->expires_at->isPast()
            || (int) ($user->token_version ?? 0) !== (int) $row->token_version
            || ! $user->isAccountActive();
        if ($dead) {
            $row->delete();

            return null;
        }
        // Wrong phone: refuse, but leave the key for its own phone.
        if ($install === null || ! hash_equals($row->install_id, $install)) {
            return null;
        }

        return $row;
    }

    private function installId(Request $request): ?string
    {
        $id = trim((string) $request->header('X-Device-Id'));

        return ($id === '' || strlen($id) > 80) ? null : $id;
    }
}
