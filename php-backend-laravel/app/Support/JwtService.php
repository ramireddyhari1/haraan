<?php

declare(strict_types=1);

namespace App\Support;

use App\Models\MemberDevice;
use App\Models\User;
use App\Services\Membership\MemberDevices;

final class JwtService
{
    /**
     * The ONLY way a login path should mint a session token.
     *
     * Every token must carry `tv` (the user's token_version) or the auth middleware
     * cannot tell a live session from a revoked one. Six separate login controllers
     * built their payloads by hand; a seventh that forgot the claim would silently
     * mint tokens that survive every logout. Issuing through here makes that
     * impossible to get wrong.
     */
    public static function issueForUser(User $user, string $secret, int $ttlSeconds = 604800, ?MemberDevice $device = null): string
    {
        // A suspended account must not be able to sign back in. Refusing here rather than
        // in each of the six login controllers means a seventh cannot forget it — the same
        // reason the `tv` claim lives here.
        if (! $user->isAccountActive()) {
            throw new \App\Exceptions\AccountSuspendedException($user->suspensionMessage());
        }

        // A sign-in from the member app is a device: it takes (or queues for) one of the plan's
        // device slots, and the token names that device as `sid` so the middleware can sign it
        // out or hold it at the chooser. Partner-app and console tokens carry no sid.
        $request = app()->bound('request') ? app('request') : null;
        if ($device === null && MemberDevices::isMemberAppRequest($request)) {
            $device = app(MemberDevices::class)->enrollApp($user, $request, $ttlSeconds);
        }

        $payload = [
            'sub' => $user->id,
            'email' => $user->email,
            'phone' => $user->phone,
            'role' => $user->role,
            'tv' => (int) ($user->token_version ?? 0),
        ];
        if ($device !== null) {
            $payload['sid'] = $device->public_id;
        }

        return self::issue($payload, $secret, $ttlSeconds);
    }

    /**
     * Invalidate every token this user holds, on every device, by moving the version
     * their live tokens were stamped with. Returns the new version.
     */
    public static function revokeAllFor(User $user): int
    {
        $next = (int) ($user->token_version ?? 0) + 1;
        $user->forceFill(['token_version' => $next])->save();

        return $next;
    }

    /**
     * True when this decoded payload still matches the user's current version.
     *
     * Tokens minted before this column existed carry no `tv`. They are accepted while
     * the user is still at version 0 — otherwise deploying this would sign out every
     * existing session at once — and stop being accepted the moment that user logs out
     * of anything, which is exactly when we want them gone.
     */
    public static function versionMatches(array $payload, User $user): bool
    {
        $current = (int) ($user->token_version ?? 0);
        $claimed = array_key_exists('tv', $payload) ? (int) $payload['tv'] : 0;

        return $claimed === $current;
    }

    /**
     * A signing secret too weak to trust: missing, the old 'change_me' default, or short.
     * Signing refuses it and checking treats every token as invalid, so a server that
     * lost JWT_SECRET fails closed (nobody signed in) instead of open (anyone can forge).
     */
    public static function weakSecret(string $secret): bool
    {
        return strlen($secret) < 16 || in_array(strtolower($secret), ['change_me', 'changeme', 'secret', 'jwt_secret'], true);
    }

    public static function issue(array $payload, string $secret, int $ttlSeconds = 604800): string
    {
        if (self::weakSecret($secret)) {
            throw new \RuntimeException('JWT_SECRET is missing or too weak; refusing to sign tokens.');
        }

        $header = ['alg' => 'HS256', 'typ' => 'JWT'];
        $now = time();

        $payload['iat'] = $now;
        $payload['exp'] = $now + $ttlSeconds;

        $headerEncoded = self::base64UrlEncode((string) json_encode($header, JSON_UNESCAPED_SLASHES));
        $payloadEncoded = self::base64UrlEncode((string) json_encode($payload, JSON_UNESCAPED_SLASHES));

        $signature = hash_hmac('sha256', $headerEncoded.'.'.$payloadEncoded, $secret, true);
        $signatureEncoded = self::base64UrlEncode($signature);

        return $headerEncoded.'.'.$payloadEncoded.'.'.$signatureEncoded;
    }

    public static function decode(string $jwt, string $secret): ?array
    {
        if (self::weakSecret($secret)) {
            return null;
        }

        $parts = explode('.', $jwt);
        if (count($parts) !== 3) {
            return null;
        }

        [$headerEncoded, $payloadEncoded, $signatureEncoded] = $parts;
        $signature = self::base64UrlDecode($signatureEncoded);
        if ($signature === null) {
            return null;
        }

        $expected = hash_hmac('sha256', $headerEncoded.'.'.$payloadEncoded, $secret, true);
        if (!hash_equals($expected, $signature)) {
            return null;
        }

        $payloadJson = self::base64UrlDecode($payloadEncoded);
        if ($payloadJson === null) {
            return null;
        }

        $payload = json_decode($payloadJson, true);
        if (!is_array($payload)) {
            return null;
        }

        // Every token we sign carries `exp`; one without it would never expire.
        if (! isset($payload['exp']) || ! is_numeric($payload['exp']) || time() >= (int) $payload['exp']) {
            return null;
        }

        return $payload;
    }

    private static function base64UrlEncode(string $input): string
    {
        return rtrim(strtr(base64_encode($input), '+/', '-_'), '=');
    }

    private static function base64UrlDecode(string $input): ?string
    {
        $remainder = strlen($input) % 4;
        if ($remainder > 0) {
            $input .= str_repeat('=', 4 - $remainder);
        }

        $decoded = base64_decode(strtr($input, '-_', '+/'), true);
        return $decoded === false ? null : $decoded;
    }
}
