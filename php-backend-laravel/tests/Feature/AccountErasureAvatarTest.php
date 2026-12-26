<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Jobs\MakePlayerAvatar;
use App\Models\User;
use App\Services\AccountEraser;
use App\Services\AccountMerger;
use App\Services\AvatarCutout;
use App\Services\PlayerAvatarMaker;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Facades\Storage;
use Tests\TestCase;

/** Deleting an account takes the AI avatar, every copy of it, and the private face photo with it. */
class AccountErasureAvatarTest extends TestCase
{
    use RefreshDatabase;

    protected function setUp(): void
    {
        parent::setUp();
        Storage::fake('public');
        Storage::fake('local');
        config(['services.gemini.key' => 'test-key', 'services.vertex.credentials' => '']);
    }

    private function player(string $name, bool $withAvatar = true): User
    {
        $user = User::factory()->create(['name' => $name, 'status' => 'active']);
        if (! $withAvatar) {
            return $user;
        }
        Storage::disk('public')->put("player-avatars/{$name}.png", $this->png());
        Storage::disk('public')->put("avatars/{$name}.png", $this->png());
        Storage::disk('local')->put("face-photos/{$name}.jpg", 'face');
        AvatarCutout::make("/storage/player-avatars/{$name}.png");
        $user->forceFill([
            'avatar' => "/storage/avatars/{$name}.png",
            'player_avatar' => "/storage/player-avatars/{$name}.png",
            'player_avatar_at' => now(),
            'face_photo' => "face-photos/{$name}.jpg",
        ])->save();

        return $user;
    }

    private function png(): string
    {
        $im = imagecreatetruecolor(120, 120);
        imagefilledrectangle($im, 30, 40, 90, 119, 0x1D4ED8);
        ob_start();
        imagepng($im);

        return (string) ob_get_clean();
    }

    public function test_erasing_an_account_removes_every_picture_of_them(): void
    {
        $gone = $this->player('gone');
        $this->player('stays');

        app(AccountEraser::class)->erase($gone);

        $left = array_merge(Storage::disk('public')->allFiles(), Storage::disk('local')->allFiles());
        $this->assertSame([], array_values(array_filter($left, fn (string $f): bool => str_contains($f, 'gone'))));
        $gone->refresh();
        $this->assertNull($gone->avatar);
        $this->assertNull($gone->player_avatar);
        $this->assertNull($gone->player_avatar_at);
        $this->assertNull($gone->face_photo);

        // Nobody else's pictures are touched.
        Storage::disk('public')->assertExists(['player-avatars/stays.png', 'player-avatars/stays-cut.png', 'avatars/stays.png']);
        Storage::disk('local')->assertExists('face-photos/stays.jpg');
    }

    public function test_a_merge_hands_the_avatar_and_its_face_photo_to_the_kept_account(): void
    {
        $keep = $this->player('keep', false);
        $duplicate = $this->player('dup');

        app(AccountMerger::class)->merge($duplicate, $keep);

        $keep->refresh();
        $this->assertSame('/storage/player-avatars/dup.png', $keep->player_avatar);
        $this->assertSame('face-photos/dup.jpg', $keep->face_photo);
        Storage::disk('public')->assertExists(['player-avatars/dup.png', 'player-avatars/dup-cut.png']);
        Storage::disk('local')->assertExists('face-photos/dup.jpg');
        $this->assertNull($duplicate->refresh()->player_avatar);
    }

    public function test_an_avatar_still_in_the_queue_is_dropped_when_the_account_goes(): void
    {
        Http::fake();
        $user = $this->player('queued', false);
        Storage::disk('local')->put('avatar-jobs/queued.jpg', 'face');
        app(AccountEraser::class)->erase($user);

        app()->call([new MakePlayerAvatar($user->id, 'avatar-jobs/queued.jpg', 'image/jpeg'), 'handle']);

        Http::assertNothingSent();
        Storage::disk('local')->assertMissing('avatar-jobs/queued.jpg');
        $this->assertNull($user->refresh()->player_avatar);
    }

    public function test_an_avatar_finished_after_the_account_went_is_not_saved(): void
    {
        $user = $this->player('late', false);
        // The account is deleted while the AI is painting.
        Http::fake(function () use ($user) {
            app(AccountEraser::class)->erase(User::findOrFail($user->id));

            return Http::response(['candidates' => [['content' => ['parts' => [
                ['inlineData' => ['mimeType' => 'image/png', 'data' => base64_encode(str_repeat('P', 4000))]],
            ]]]]]);
        });

        $result = app(PlayerAvatarMaker::class)->finish($user, 'face', 'image/jpeg');

        $this->assertFalse($result['ok']);
        $this->assertFalse($result['retry']);
        $this->assertSame([], Storage::disk('public')->allFiles());
        $this->assertSame([], Storage::disk('local')->allFiles());
        $this->assertNull($user->refresh()->player_avatar);
    }
}
