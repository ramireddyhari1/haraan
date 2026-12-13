<?php

declare(strict_types=1);

namespace Tests\Feature\Auth;

use App\Models\RememberedLogin;
use App\Models\User;
use App\Services\Membership\MemberDevices;
use App\Services\Membership\MemberEntitlements;
use App\Support\JwtService;
use App\Support\PlatformRules;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Str;
use Tests\TestCase;

/** One-tap "Continue as …" on the app sign-in screen. */
class QuickLoginTest extends TestCase
{
    use RefreshDatabase;

    private function user(): User
    {
        $s = Str::lower(Str::random(8));

        return User::create([
            'name' => 'Hari '.$s, 'email' => "qt-{$s}@haraan.test", 'password' => bcrypt('secret'),
            'role' => 'USER', 'status' => 'active',
        ]);
    }

    private function phone(string $install): array
    {
        return [MemberDevices::CLIENT_HEADER => MemberDevices::CLIENT_ANDROID, 'X-Device-Id' => $install, 'X-Device-Name' => 'Test', 'X-App-Version' => '9.9.9'];
    }

    private function signIn(User $user, string $install): string
    {
        $t = (string) $this->withHeaders($this->phone($install))
            ->postJson('/api/auth/password', ['email' => $user->email, 'password' => 'secret'])->assertOk()->json('token');
        $this->flushHeaders();
        MemberEntitlements::flush();

        return $t;
    }

    private function remember(string $jwt, string $install): string
    {
        $qt = (string) $this->withHeaders($this->phone($install) + ['Authorization' => 'Bearer '.$jwt])
            ->postJson('/api/auth/quick-login/remember')->assertOk()->assertJsonPath('enabled', true)->json('quick_token');
        $this->flushHeaders();

        return $qt;
    }

    private function quick(string $qt, string $install)
    {
        $r = $this->withHeaders($this->phone($install))->postJson('/api/auth/quick-login', ['quick_token' => $qt]);
        $this->flushHeaders();
        MemberEntitlements::flush();

        return $r;
    }

    public function test_signed_out_phone_signs_back_in_with_one_tap_and_key_rotates(): void
    {
        $user = $this->user();
        $jwt = $this->signIn($user, 'install-a');
        $qt = $this->remember($jwt, 'install-a');
        $this->assertSame(1, RememberedLogin::count());
        $this->assertFalse(RememberedLogin::where('token_hash', $qt)->exists(), 'only the hash is stored');

        // Sign out (device scope) keeps the key.
        $this->withHeaders(['Authorization' => 'Bearer '.$jwt])->postJson('/api/auth/logout')->assertOk();
        $this->flushHeaders();

        $r = $this->quick($qt, 'install-a')->assertOk()->assertJsonPath('user.email', $user->email);
        $fresh = (string) $r->json('quick_token');
        $this->assertNotSame($qt, $fresh);
        $this->withHeaders(['Authorization' => 'Bearer '.$r->json('token')])->getJson('/api/auth/me')->assertOk();
        $this->flushHeaders();

        // Single use: the old key is burned, the new one works.
        $this->quick($qt, 'install-a')->assertStatus(401);
        $this->quick($fresh, 'install-a')->assertOk();
    }

    public function test_key_only_works_on_its_own_phone(): void
    {
        $user = $this->user();
        $qt = $this->remember($this->signIn($user, 'install-a'), 'install-a');

        $this->quick($qt, 'install-b')->assertStatus(401);
        $this->postJson('/api/auth/quick-login', ['quick_token' => $qt])->assertStatus(401);
        // Still good on the right phone.
        $this->quick($qt, 'install-a')->assertOk();
    }

    public function test_sign_out_everywhere_kills_the_key(): void
    {
        $user = $this->user();
        $qt = $this->remember($this->signIn($user, 'install-a'), 'install-a');

        JwtService::revokeAllFor($user->fresh());

        $this->withHeaders($this->phone('install-a'))->postJson('/api/auth/quick-login/check', ['quick_tokens' => [$qt]])
            ->assertOk()->assertJsonPath('valid.0', false);
        $this->flushHeaders();
        $this->quick($qt, 'install-a')->assertStatus(401);
        $this->assertSame(0, RememberedLogin::count());
    }

    public function test_suspended_or_expired_key_is_refused(): void
    {
        $user = $this->user();
        $qt = $this->remember($this->signIn($user, 'install-a'), 'install-a');
        $user->forceFill(['status' => 'suspended'])->save();
        $this->quick($qt, 'install-a')->assertStatus(401);

        $u2 = $this->user();
        $qt2 = $this->remember($this->signIn($u2, 'install-c'), 'install-c');
        RememberedLogin::query()->update(['expires_at' => now()->subMinute()]);
        $this->quick($qt2, 'install-c')->assertStatus(401);
    }

    public function test_admin_switch_turns_it_off(): void
    {
        $user = $this->user();
        $qt = $this->remember($this->signIn($user, 'install-a'), 'install-a');

        PlatformRules::save(['otp.one_tap_enabled' => false]);

        $this->withHeaders($this->phone('install-a'))->postJson('/api/auth/quick-login/check', ['quick_tokens' => [$qt]])
            ->assertOk()->assertJsonPath('enabled', false);
        $this->flushHeaders();
        $this->quick($qt, 'install-a')->assertStatus(403)->assertJsonPath('error', 'one_tap_off');
    }

    public function test_forget_removes_the_key(): void
    {
        $user = $this->user();
        $qt = $this->remember($this->signIn($user, 'install-a'), 'install-a');
        $this->postJson('/api/auth/quick-login/forget', ['quick_token' => $qt])->assertOk();
        $this->assertSame(0, RememberedLogin::count());
        $this->quick($qt, 'install-a')->assertStatus(401);
    }
}
