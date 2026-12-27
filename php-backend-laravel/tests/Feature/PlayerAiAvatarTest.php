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
use Illuminate\Support\Facades\Queue;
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
        Queue::fake();
        config(['services.gemini.key' => 'test-key', 'services.vertex.credentials' => '']);
        // By hand is the default; this file is about the AI. By hand: AvatarByHandTest.
        PlatformRules::save(['player_avatar.made_by' => 'ai']);
    }

    /** Runs the avatar jobs the requests queued, as the "avatars" worker would. */
    private function work(): void
    {
        foreach (Queue::pushed(\App\Jobs\MakePlayerAvatar::class) as $job) {
            app()->call([$job, 'handle']);
        }
        // Each queued job runs once.
        Queue::fake();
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

    /** The current app: photo checked in the request, avatar made on the queue. */
    private function upload(User $u, bool $async = true)
    {
        $res = $this->withHeader('Authorization', 'Bearer ' . $this->token($u))
            ->post('/api/players/player-avatar', array_filter([
                'photo' => UploadedFile::fake()->image('face.jpg', 600, 800),
                'async' => $async ? '1' : null,
            ]), ['Accept' => 'application/json']);
        $this->work();

        return $res;
    }

    public function test_a_face_photo_makes_the_avatar_and_becomes_the_first_profile_photo(): void
    {
        $this->fakeGemini();
        $u = $this->player();

        $this->upload($u)->assertStatus(202)->assertJsonPath('status', 'making');
        $res = $this->withHeader('Authorization', 'Bearer ' . $this->token($u))
            ->getJson('/api/players/player-avatar')->assertOk()->assertJsonPath('status', 'ready');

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

        $this->upload($u)->assertStatus(202);

        $this->assertSame('/storage/avatars/mine.jpg', $u->refresh()->avatar);
    }

    public function test_the_avatar_is_one_time_until_control_resets_it(): void
    {
        $this->fakeGemini();
        $u = $this->player();
        $this->upload($u)->assertStatus(202);
        $first = $u->refresh()->player_avatar;

        $this->upload($u)->assertStatus(409)->assertJsonPath('error', 'Your avatar is already made. It can be made only once.');
        $this->assertSame($first, $u->refresh()->player_avatar);

        app(PlayerAvatarMaker::class)->reset($u);
        $this->assertNull($u->refresh()->player_avatar);
        Storage::disk('public')->assertMissing(substr($first, strlen('/storage/')));

        $this->upload($u)->assertStatus(202);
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

        $this->withHeader('Authorization', 'Bearer ' . $this->token($u))
            ->post('/api/players/player-avatar', ['photo' => UploadedFile::fake()->image('face.jpg', 600, 800), 'async' => '1'], ['Accept' => 'application/json'])
            ->assertStatus(202);
        $job = Queue::pushed(\App\Jobs\MakePlayerAvatar::class)->first();
        try {
            app()->call([$job, 'handle']);
            $this->fail('a failed image call must hand the job back for a retry');
        } catch (\RuntimeException) {
        }
        // Still "making" between tries; the last failure tells the player to try again.
        $this->assertSame('making', app(PlayerAvatarMaker::class)->status($u)['status']);
        $job->failed(new \RuntimeException('down'));
        $this->withHeader('Authorization', 'Bearer ' . $this->token($u))
            ->getJson('/api/players/player-avatar')->assertJsonPath('status', 'failed');

        $this->assertNull($u->refresh()->player_avatar);
        $this->assertTrue(app(PlayerAvatarMaker::class)->enabled());
        $this->assertFalse(app(PlayerAvatarMaker::class)->locked($u));
    }

    public function test_a_photo_google_refuses_fails_at_once_with_a_try_another_photo_message(): void
    {
        Http::fake(function (HttpRequest $req) {
            if (str_contains($req->url(), '-image:')) {
                return Http::response(['candidates' => [['finishReason' => 'IMAGE_SAFETY', 'content' => ['parts' => []]]]]);
            }

            return Http::response(['candidates' => [['content' => ['parts' => [['text' => '{"ok":true,"problem":"none"}']]]]]]);
        });
        $u = $this->player();

        $this->withHeader('Authorization', 'Bearer ' . $this->token($u))
            ->post('/api/players/player-avatar', ['photo' => UploadedFile::fake()->image('face.jpg', 600, 800), 'async' => '1'], ['Accept' => 'application/json'])
            ->assertStatus(202);
        $job = Queue::pushed(\App\Jobs\MakePlayerAvatar::class)->first();

        // No exception: a refused photo is not handed back for two more pointless tries.
        app()->call([$job, 'handle']);
        $job->failed(new \RuntimeException(PlayerAvatarMaker::BLOCKED_ERROR));

        $this->withHeader('Authorization', 'Bearer ' . $this->token($u))
            ->getJson('/api/players/player-avatar')
            ->assertJsonPath('status', 'failed')
            ->assertJsonPath('error', PlayerAvatarMaker::BLOCKED_ERROR);
        Http::assertSentCount(2); // the face check + one image call
        $this->assertNull($u->refresh()->player_avatar);
    }

    public function test_a_throttled_image_call_is_retried(): void
    {
        Http::fake(function (HttpRequest $req) {
            if (str_contains($req->url(), '-image:')) {
                return Http::response(['error' => ['status' => 'RESOURCE_EXHAUSTED']], 429);
            }

            return Http::response(['candidates' => [['content' => ['parts' => [['text' => '{"ok":true,"problem":"none"}']]]]]]);
        });
        $u = $this->player();
        $this->withHeader('Authorization', 'Bearer ' . $this->token($u))
            ->post('/api/players/player-avatar', ['photo' => UploadedFile::fake()->image('face.jpg', 600, 800), 'async' => '1'], ['Accept' => 'application/json'])
            ->assertStatus(202);

        $this->expectException(\RuntimeException::class);
        app()->call([Queue::pushed(\App\Jobs\MakePlayerAvatar::class)->first(), 'handle']);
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
        $this->assertSame(['enabled' => false, 'required' => false, 'can_make' => false, 'waiting' => false, 'problem' => null], $setup);
    }

    public function test_control_can_remake_past_the_one_time_lock_or_set_a_picture_as_it_is(): void
    {
        $this->fakeGemini();
        $u = $this->player();
        $this->upload($u)->assertStatus(202);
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

    public function test_the_request_only_checks_the_photo_and_queues_the_ai_on_its_own_queue(): void
    {
        $this->fakeGemini();
        $u = $this->player();

        $this->withHeader('Authorization', 'Bearer ' . $this->token($u))
            ->post('/api/players/player-avatar', ['photo' => UploadedFile::fake()->image('face.jpg', 600, 800), 'async' => '1'], ['Accept' => 'application/json'])
            ->assertStatus(202)
            // A new player has a profile photo straight away, before the AI.
            ->assertJsonPath('avatar', fn ($a) => str_starts_with((string) $a, '/storage/avatars/'));

        Http::assertNotSent(fn (HttpRequest $r) => str_contains($r->url(), '-image:'));
        Queue::assertPushedOn('avatars', \App\Jobs\MakePlayerAvatar::class);

        // A second tap while it is being made queues nothing more.
        $this->withHeader('Authorization', 'Bearer ' . $this->token($u))
            ->post('/api/players/player-avatar', ['photo' => UploadedFile::fake()->image('face.jpg', 600, 800), 'async' => '1'], ['Accept' => 'application/json'])
            ->assertStatus(202);
        Queue::assertPushed(\App\Jobs\MakePlayerAvatar::class, 1);
    }

    public function test_the_player_is_pushed_when_the_avatar_is_ready_and_when_it_is_not(): void
    {
        $this->fakeGemini();
        $credentials = tempnam(sys_get_temp_dir(), 'fcm');
        file_put_contents($credentials, json_encode(['client_email' => 'a@b.test', 'private_key' => 'unused', 'project_id' => 'p']));
        config(['services.fcm.credentials' => $credentials]);
        \Illuminate\Support\Facades\Cache::put('fcm.access_token', 'test-access', 600);
        $u = $this->player();
        \App\Models\DeviceToken::create(['user_id' => $u->id, 'token' => 'phone-1', 'platform' => 'android', 'last_seen_at' => now()]);

        $this->withHeader('Authorization', 'Bearer ' . $this->token($u))
            ->post('/api/players/player-avatar', ['photo' => UploadedFile::fake()->image('face.jpg', 600, 800), 'async' => '1'], ['Accept' => 'application/json'])
            ->assertStatus(202);
        $job = Queue::pushed(\App\Jobs\MakePlayerAvatar::class)->first();
        $this->work();
        $job->failed(new \RuntimeException('timeout'));
        @unlink($credentials);

        $pushed = fn (string $type, string $title) => fn (HttpRequest $r): bool => str_contains($r->url(), 'fcm.googleapis.com')
            && $r['message']['token'] === 'phone-1'
            && $r['message']['data']['type'] === $type
            && $r['message']['data']['title'] === $title
            && $r['message']['data']['body'] !== '';
        Http::assertSent($pushed('player_avatar', 'Your player avatar is ready'));
        Http::assertSent($pushed('player_avatar_failed', 'Your avatar wasn’t made'));
    }

    public function test_an_older_app_is_told_the_avatar_is_on_its_way(): void
    {
        $this->fakeGemini();
        $u = $this->player();

        $this->upload($u, async: false)->assertStatus(503)
            ->assertJsonPath('error', 'Your avatar is being made. It will show on your profile in a minute or two.');
        $this->assertNotNull($u->refresh()->player_avatar);
    }

    public function test_a_big_camera_photo_is_taken_and_stored_small(): void
    {
        $u = $this->player();
        // ~5 MB of camera original: over the old 4 MB cap.
        $big = UploadedFile::fake()->image('cam.jpg', 4000, 3000)->size(5200);

        $res = $this->withHeader('Authorization', 'Bearer ' . $this->token($u))
            ->post('/api/players/avatar', ['avatar' => $big], ['Accept' => 'application/json'])
            ->assertOk();

        $stored = (string) Storage::disk('public')->get(substr((string) $res->json('url'), strlen('/storage/')));
        [$w, $h] = getimagesizefromstring($stored);
        $this->assertSame(1080, max($w, $h));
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
