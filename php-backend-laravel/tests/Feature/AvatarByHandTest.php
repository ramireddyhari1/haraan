<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Filament\Pages\PlayerAvatarsPage;
use App\Jobs\MakePlayerAvatar;
use App\Models\AvatarRequest;
use App\Models\Notification;
use App\Models\User;
use App\Services\AccountEraser;
use App\Services\AvatarCutout;
use App\Services\PlayerAvatarMaker;
use App\Support\JwtService;
use Filament\Facades\Filament;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Http\UploadedFile;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Facades\Queue;
use Illuminate\Support\Facades\Storage;
use Livewire\Livewire;
use Tests\TestCase;

/** Avatars made by hand: photo in → waits in /control → finished picture uploaded → player told. */
class AvatarByHandTest extends TestCase
{
    use RefreshDatabase;

    protected function setUp(): void
    {
        parent::setUp();
        Storage::fake('public');
        Storage::fake('local');
        Queue::fake();
        Http::fake(fn () => Http::response(['candidates' => [['content' => ['parts' => [['text' => '{"ok":true,"problem":"none"}']]]]]]));
        config(['services.gemini.key' => 'test-key', 'services.vertex.credentials' => '']);
        Filament::setCurrentPanel(Filament::getPanel('control'));
    }

    private function user(string $name, string $role = 'USER', ?string $pid = null): User
    {
        return User::create(['name' => $name, 'email' => strtolower($name) . '@haraan.test', 'password' => bcrypt('Password123!'),
            'role' => $role, 'status' => 'ACTIVE', 'player_id' => $pid, 'is_guest' => false]);
    }

    private function send(User $u, bool $async = true)
    {
        return $this->withHeader('Authorization', 'Bearer ' . JwtService::issueForUser($u, (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me'))))
            ->post('/api/players/player-avatar', array_filter(['photo' => UploadedFile::fake()->image('face.jpg', 600, 800), 'async' => $async ? '1' : null]), ['Accept' => 'application/json']);
    }

    /** @return list<string> titles of the notices this player got, oldest first */
    private function notices(User $u): array
    {
        return Notification::query()->where('audience_type', 'user')->where('audience_value', (string) $u->id)->orderBy('id')->pluck('title')->all();
    }

    private function picture(int $w, int $h, bool $transparent = false): UploadedFile
    {
        $im = imagecreatetruecolor($w, $h);
        imagesavealpha($im, true);
        imagealphablending($im, false);
        imagefill($im, 0, 0, imagecolorallocatealpha($im, 13, 43, 74, $transparent ? 127 : 0));
        imagefilledellipse($im, intdiv($w, 2), intdiv($h, 2), intdiv($w, 3), intdiv($h, 3), imagecolorallocate($im, 200, 150, 120));
        ob_start();
        imagepng($im);

        return UploadedFile::fake()->createWithContent('avatar.png', (string) ob_get_clean());
    }

    public function test_a_photo_waits_for_the_team_with_no_image_call_and_the_player_is_told(): void
    {
        $u = $this->user('Sai', pid: 'HRN1');
        $this->send($u)->assertStatus(202)
            ->assertJsonPath('message', 'Photo uploaded. Your avatar will arrive soon — we’ll send you a notification.')
            ->assertJsonPath('avatar_setup.can_make', false)
            ->assertJsonPath('avatar_setup.waiting', true);
        // A second photo while one waits changes nothing.
        $this->send($u)->assertStatus(202);

        Queue::assertNotPushed(MakePlayerAvatar::class);
        Http::assertNotSent(fn ($r) => str_contains($r->url(), '-image'));
        $this->assertSame(1, AvatarRequest::query()->count());
        Storage::disk('local')->assertExists(AvatarRequest::query()->first()->face_photo);
        $this->assertCount(1, Storage::disk('local')->allFiles('face-photos'));
        $this->assertSame(['Photo received'], $this->notices($u));
        $this->assertSame('making', app(PlayerAvatarMaker::class)->status($u)['status']);
    }

    public function test_an_older_app_gets_a_sentence_and_its_photo_is_queued(): void
    {
        $u = $this->user('Old', pid: 'HRN2');
        $this->send($u, async: false)->assertStatus(503)->assertJsonPath('error', app(PlayerAvatarMaker::class)->acceptedMessage());
        $this->assertSame(1, AvatarRequest::query()->count());
    }

    public function test_uploading_the_picture_finishes_it_and_tells_the_player(): void
    {
        $u = $this->user('Sai', pid: 'HRN1');
        $this->send($u);
        $row = AvatarRequest::query()->firstOrFail();
        $face = $row->face_photo;
        $admin = $this->user('Admin', 'ADMIN');
        $this->actingAs($admin);

        Livewire::test(PlayerAvatarsPage::class)->assertOk()->assertSee('Sai')->assertSee('LIKENESS COMES FIRST')->assertSee('in bright royal blue')
            ->callAction('uploadAvatar', ['picture' => $this->picture(1200, 1500)], ['request' => $row->id])
            ->assertHasNoActionErrors()
            ->assertSee('No photos waiting')
            ->call('setTab', 'finished')->assertSee('Avatar sent by Admin');

        $u->refresh();
        [$w, $h] = getimagesizefromstring(Storage::disk('public')->get(substr($u->player_avatar, 9)));
        $this->assertSame([1024, 1024], [$w, $h]);
        $this->assertNotSame('', AvatarCutout::existing($u->player_avatar));
        // The photo is kept privately so it can be remade.
        $this->assertSame($face, $u->face_photo);
        Storage::disk('local')->assertExists($face);
        $this->assertSame(AvatarRequest::DONE, $row->refresh()->status);
        $this->assertSame($admin->id, $row->handled_by);
        $this->assertSame(['Photo received', 'You got your avatar'], $this->notices($u));
        $this->assertSame('ready', app(PlayerAvatarMaker::class)->status($u)['status']);
    }

    public function test_a_see_through_picture_goes_on_the_background_colour(): void
    {
        $u = $this->user('Sai', pid: 'HRN1');
        app(PlayerAvatarMaker::class)->setAsIs($u, (string) $this->picture(800, 800, true)->get(), 'image/png');
        $im = imagecreatefromstring(Storage::disk('public')->get(substr($u->player_avatar, 9)));
        $this->assertSame(0x0D2B4A, imagecolorat($im, 3, 3));
        $this->assertTrue(AvatarCutout::hasFlatBackground($u->player_avatar));
        $this->assertSame([], $this->notices($u), 'nothing was waiting, so nothing to announce');
    }

    public function test_a_tiny_picture_is_refused(): void
    {
        $u = $this->user('Sai', pid: 'HRN1');
        $this->send($u);
        $row = AvatarRequest::query()->firstOrFail();
        $this->actingAs($this->user('Admin', 'ADMIN'));
        Livewire::test(PlayerAvatarsPage::class)->callAction('uploadAvatar', ['picture' => $this->picture(200, 200)], ['request' => $row->id])
            ->assertNotified('That picture is too small');
        $this->assertSame(AvatarRequest::WAITING, $row->refresh()->status);
        $this->assertNull($u->refresh()->player_avatar);
    }

    public function test_asking_for_another_photo_deletes_it_and_lets_them_send_again(): void
    {
        $u = $this->user('Sai', pid: 'HRN1');
        $this->send($u);
        $row = AvatarRequest::query()->firstOrFail();
        $face = $row->face_photo;
        $this->actingAs($this->user('Admin', 'ADMIN'));
        Livewire::test(PlayerAvatarsPage::class)->callAction('askAgain', ['problem' => 'covered'], ['request' => $row->id])->assertHasNoActionErrors();

        Storage::disk('local')->assertMissing($face);
        $this->assertSame(['Photo received', 'Your avatar needs a new photo'], $this->notices($u));
        $status = app(PlayerAvatarMaker::class)->status($u);
        $this->assertSame('failed', $status['status']);
        $this->assertStringContainsString('sunglasses', $status['error']);
        $this->send($u)->assertStatus(202);
        $this->assertSame(2, AvatarRequest::query()->count());
    }

    public function test_the_team_can_write_its_own_message_swap_the_photo_remove_junk_and_remind(): void
    {
        $u = $this->user('Sai', pid: 'HRN1');
        $this->send($u);
        $row = AvatarRequest::query()->firstOrFail();
        $first = $row->face_photo;
        $this->actingAs($admin = $this->user('Admin', 'ADMIN'));
        $page = Livewire::test(PlayerAvatarsPage::class);

        $page->callAction('swapPhoto', ['picture' => $this->picture(700, 700)], ['request' => $row->id])->assertHasNoActionErrors();
        $this->assertNotSame($first, $row->refresh()->face_photo);
        Storage::disk('local')->assertMissing($first);
        $second = $row->face_photo;
        $page->callAction('useProfilePhoto', arguments: ['request' => $row->id])->assertNotified('Photo replaced');
        $this->assertNotSame($second, $row->refresh()->face_photo);
        $this->assertCount(1, Storage::disk('local')->allFiles('face-photos'));

        $page->callAction('askAgain', ['problem' => 'other'], ['request' => $row->id])->assertHasActionErrors(['message']);
        Livewire::test(PlayerAvatarsPage::class)->callAction('askAgain', ['problem' => 'other', 'message' => 'Stand near a window.'], ['request' => $row->id])->assertHasNoActionErrors();
        $this->assertStringContainsString('Stand near a window.', Notification::query()->latest('id')->first()->body);

        Livewire::test(PlayerAvatarsPage::class)->call('setTab', 'finished')->assertSee('Remind them')->call('remind', $row->id)->call('remind', $row->id);
        $this->assertSame(['Photo received', 'Your avatar needs a new photo', 'We still need your photo'], $this->notices($u));

        // A junk photo goes quietly, and the player may still send another.
        $this->send($u);
        $junk = AvatarRequest::waitingFor($u);
        $this->actingAs($admin); // the API call above signed the player in
        Livewire::test(PlayerAvatarsPage::class)->callAction('remove', arguments: ['request' => $junk->id]);
        $this->assertSame(AvatarRequest::REMOVED, $junk->refresh()->status);
        $this->assertSame([], Storage::disk('local')->allFiles('face-photos'));
        $this->assertSame('Photo received', collect($this->notices($u))->last());
        $this->assertFalse(app(PlayerAvatarMaker::class)->waiting($u));
    }

    public function test_asking_a_player_with_an_avatar_for_a_new_photo(): void
    {
        $u = $this->user('Sai', pid: 'HRN1');
        app(PlayerAvatarMaker::class)->setAsIs($u, (string) $this->picture(800, 800)->get(), 'image/png');
        $this->actingAs($this->user('Admin', 'ADMIN'));
        Livewire::test(\App\Filament\Resources\AppUsers\Pages\ViewAppUser::class, ['record' => $u->getRouteKey()])
            ->callAction('remakeAvatar', ['problem' => 'no_face'])->assertHasNoActionErrors();

        $this->assertNull($u->refresh()->player_avatar);
        $this->assertSame(['Your avatar needs a new photo'], $this->notices($u));
        $this->withHeader('Authorization', 'Bearer ' . JwtService::issueForUser($u, (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me'))))
            ->getJson('/api/players/player-avatar')->assertJsonPath('avatar_setup.can_make', true)
            ->assertJsonPath('avatar_setup.problem', AvatarRequest::PROBLEMS['no_face'][1]);
    }

    public function test_only_the_team_sees_the_photos(): void
    {
        $u = $this->user('Sai', pid: 'HRN1');
        $this->send($u);
        $url = route('control.avatar-request.photo', AvatarRequest::query()->first()->id);

        $this->actingAs($u)->get($url)->assertForbidden();
        $this->actingAs($this->user('Boss', 'PARTNER'))->get($url)->assertForbidden();
        $this->actingAs($this->user('Admin', 'ADMIN'))->get($url . '?download=1')->assertOk()->assertDownload('HRN1-face.jpg');
        auth()->logout();
        $this->assertNotSame(200, $this->get($url)->status());
    }

    public function test_deleting_the_account_deletes_the_waiting_photo(): void
    {
        $u = $this->user('Sai', pid: 'HRN1');
        $this->send($u);
        app(AccountEraser::class)->erase($u);
        $this->assertSame(0, AvatarRequest::query()->count());
        $this->assertSame([], Storage::disk('local')->allFiles('face-photos'));
    }
}
