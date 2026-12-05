<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\User;
use App\Services\PlayerAvatarMaker;
use App\Support\JwtService;
use App\Support\PlatformRules;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Http\Client\Request as HttpRequest;
use Illuminate\Http\UploadedFile;
use Illuminate\Support\Facades\Hash;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Facades\Storage;
use Tests\TestCase;

/**
 * The AI avatar: a front-face photo in, a player-card portrait out — once. The profile photo
 * stays the player's to change; the avatar is locked until /control lets them remake it.
 */
class PlayerAiAvatarTest extends TestCase
{
    use RefreshDatabase;

    protected function setUp(): void
    {
        parent::setUp();
        Storage::fake('public');
        Storage::fake('local');
        config(['services.gemini.key' => 'test-key', 'services.vertex.credentials' => '']);
    }

    private function player(array $overrides = []): User
    {
        return User::create(array_merge([
            'name' => 'Sai',
            'email' => 'sai@haraan.test',
            'password' => Hash::make('secret123'),
            'role' => 'user',
            'status' => 'active',
            'username' => 'sai',
            'player_id' => 'HRN00777',
            'is_guest' => false,
        ], $overrides));
    }

    private function token(User $u): string
    {
        return JwtService::issueForUser($u, (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me')));
    }

    /** Face check says $verdict; the image model returns a PNG. */
    private function fakeGemini(array $verdict = ['ok' => true, 'problem' => 'none']): void
    {
        $png = base64_encode(str_repeat('P', 4000));
        Http::fake(function (HttpRequest $req) use ($verdict, $png) {
            if (str_contains($req->url(), 'flash-image') || str_contains($req->url(), '-image:')) {
                return Http::response(['candidates' => [['content' => ['parts' => [
                    ['inlineData' => ['mimeType' => 'image/png', 'data' => $png]],
                ]]]]]);
            }

            return Http::response(['candidates' => [['content' => ['parts' => [
                ['text' => json_encode($verdict)],
            ]]]]]);
        });
    }

    private function upload(User $u)
    {
        return $this->withHeader('Authorization', 'Bearer ' . $this->token($u))
            ->post('/api/players/player-avatar', ['photo' => UploadedFile::fake()->image('face.jpg', 600, 800)], ['Accept' => 'application/json']);
    }

    public function test_a_face_photo_makes_the_avatar_and_becomes_the_first_profile_photo(): void
    {
        $this->fakeGemini();
        $u = $this->player();

        $res = $this->upload($u)->assertOk();

        $u->refresh();
        $this->assertStringStartsWith('/storage/player-avatars/HRN00777-', (string) $u->player_avatar);
        $this->assertSame($u->player_avatar, $res->json('player_avatar'));
        Storage::disk('public')->assertExists(substr($u->player_avatar, strlen('/storage/')));
        // The photo it was made from is kept privately, never on the public disk.
        Storage::disk('local')->assertExists((string) $u->face_photo);
        // No profile photo before → the face photo becomes it.
        $this->assertStringStartsWith('/storage/avatars/', (string) $u->avatar);
        $this->assertFalse($res->json('avatar_setup.can_make'));

        // The Haraan H travels with the photo to the image model.
        Http::assertSent(fn (HttpRequest $r) => str_contains($r->url(), '-image:')
            && count(data_get($r->data(), 'contents.0.parts')) === 3
            && str_contains((string) data_get($r->data(), 'contents.0.parts.2.text'), 'Haraan logo'));
    }

    public function test_an_existing_profile_photo_is_kept(): void
    {
        $this->fakeGemini();
        $u = $this->player(['avatar' => '/storage/avatars/mine.jpg']);

        $this->upload($u)->assertOk();

        $this->assertSame('/storage/avatars/mine.jpg', $u->refresh()->avatar);
    }

    public function test_the_avatar_is_one_time_until_control_resets_it(): void
    {
        $this->fakeGemini();
        $u = $this->player();
        $this->upload($u)->assertOk();
        $first = $u->refresh()->player_avatar;

        $this->upload($u)->assertStatus(409)->assertJsonPath('error', 'Your avatar is already made. It can be made only once.');
        $this->assertSame($first, $u->refresh()->player_avatar);

        app(PlayerAvatarMaker::class)->reset($u);
        $this->assertNull($u->refresh()->player_avatar);
        Storage::disk('public')->assertMissing(substr($first, strlen('/storage/')));

        $this->upload($u)->assertOk();
        $this->assertNotNull($u->refresh()->player_avatar);
    }

    public function test_a_photo_that_is_not_one_clear_face_is_turned_away_with_the_reason(): void
    {
        $this->fakeGemini(['ok' => false, 'problem' => 'covered']);
        $u = $this->player();

        $this->upload($u)->assertStatus(422)
            ->assertJsonPath('error', 'Your face is covered. Take off sunglasses, mask or cap and try again.');

        $this->assertNull($u->refresh()->player_avatar);
        Http::assertNotSent(fn (HttpRequest $r) => str_contains($r->url(), '-image:'));
    }

    public function test_a_failed_ai_call_does_not_use_up_the_one_time_avatar(): void
    {
        Http::fake(fn () => Http::response('down', 500));
        $u = $this->player();

        $this->upload($u)->assertStatus(503);

        $this->assertNull($u->refresh()->player_avatar);
        $this->assertTrue(app(PlayerAvatarMaker::class)->enabled());
        $this->assertFalse(app(PlayerAvatarMaker::class)->locked($u));
    }

    public function test_the_profile_carries_both_pictures_and_the_setup_rules(): void
    {
        $u = $this->player(['avatar' => '/storage/avatars/mine.jpg']);
        $u->forceFill(['player_avatar' => '/storage/player-avatars/x.png'])->save();

        $res = $this->withHeader('Authorization', 'Bearer ' . $this->token($u))->getJson('/api/players/me')->assertOk();

        $this->assertSame('/storage/player-avatars/x.png', $res->json('player_avatar') ?? $res->json('profile.player_avatar'));

        PlatformRules::save(['player_avatar.enabled' => false]);
        $res = $this->withHeader('Authorization', 'Bearer ' . $this->token($u))->getJson('/api/players/me')->assertOk();
        $setup = $res->json('avatar_setup') ?? $res->json('profile.avatar_setup');
        $this->assertSame(['enabled' => false, 'required' => false, 'can_make' => false], $setup);
    }

    public function test_control_can_remake_past_the_one_time_lock_or_set_a_picture_as_it_is(): void
    {
        $this->fakeGemini();
        $u = $this->player();
        $this->upload($u)->assertOk();
        $first = $u->refresh()->player_avatar;

        $maker = app(PlayerAvatarMaker::class);
        $img = UploadedFile::fake()->image('f.jpg', 400, 500);
        $jpeg = (string) file_get_contents($img->getRealPath());

        // The player is locked out; the admin is not.
        $this->assertTrue($maker->locked($u));
        $res = $maker->makeFromBytes($u, $jpeg, 'image/jpeg', byAdmin: true);
        $this->assertTrue($res['ok']);
        $second = $u->refresh()->player_avatar;
        $this->assertNotSame($first, $second);
        Storage::disk('public')->assertMissing(substr($first, strlen('/storage/')));

        // A finished picture, no AI.
        Http::fake(fn () => Http::response('should not be called', 500));
        $url = $maker->setAsIs($u, $jpeg, 'image/jpeg');
        $this->assertSame($url, $u->refresh()->player_avatar);
        $this->assertStringEndsWith('.jpg', $url);
        Storage::disk('public')->assertExists(substr($url, strlen('/storage/')));
        Storage::disk('public')->assertMissing(substr($second, strlen('/storage/')));
        Http::assertNothingSent();
    }

    public function test_the_update_avatar_button_is_on_the_control_user_page(): void
    {
        \Filament\Facades\Filament::setCurrentPanel(\Filament\Facades\Filament::getPanel('control'));
        $this->actingAs(User::create([
            'name' => 'Admin', 'email' => 'admin@haraan.test', 'password' => bcrypt('secret123'),
            'role' => 'ADMIN', 'status' => 'active',
        ]));
        $u = $this->player();

        \Livewire\Livewire::test(\App\Filament\Resources\AppUsers\Pages\ViewAppUser::class, ['record' => $u->getKey()])
            ->assertActionVisible('updateAvatar')
            ->mountAction('updateAvatar')
            ->assertActionMounted('updateAvatar');
    }
}
