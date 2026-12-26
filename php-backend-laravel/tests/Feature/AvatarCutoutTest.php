<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Services\AvatarCutout;
use Illuminate\Support\Facades\Storage;
use Tests\TestCase;

/** The background-free copy of an AI avatar: background gone, the player (and dark parts inside them) kept. */
class AvatarCutoutTest extends TestCase
{
    public function test_the_flat_background_goes_and_the_player_stays(): void
    {
        Storage::fake('public');
        // Navy background, a blue "shirt" block with a near-black "collar" inside it.
        $im = imagecreatetruecolor(200, 200);
        imagefill($im, 0, 0, imagecolorallocate($im, 0x0D, 0x2B, 0x4A));
        imagefilledrectangle($im, 50, 80, 150, 199, imagecolorallocate($im, 0x1D, 0x4E, 0xD8));
        imagefilledrectangle($im, 90, 80, 110, 110, imagecolorallocate($im, 0x10, 0x14, 0x1C));
        ob_start();
        imagepng($im);
        Storage::disk('public')->put('player-avatars/HRN1-x.png', (string) ob_get_clean());

        $this->assertSame('', AvatarCutout::existing('/storage/player-avatars/HRN1-x.png'));
        $url = AvatarCutout::make('/storage/player-avatars/HRN1-x.png');
        $this->assertSame('/storage/player-avatars/HRN1-x-cut.png', $url);
        // Screens get the WebP copy, with the background still transparent.
        $copy = AvatarCutout::existing('/storage/player-avatars/HRN1-x.png');
        $this->assertSame('/storage/variants/player-avatars/HRN1-x-cut.png-200w.webp', $copy);
        $webp = imagecreatefromstring(Storage::disk('public')->get(substr($copy, 9)));
        $this->assertSame(127, (imagecolorat($webp, 5, 5) >> 24) & 0x7F);
        $this->assertSame('/storage/variants/player-avatars/HRN1-x.png-200w.webp', AvatarCutout::sized('/storage/player-avatars/HRN1-x.png', 480));

        $cut = imagecreatefromstring(Storage::disk('public')->get('player-avatars/HRN1-x-cut.png'));
        $alpha = fn (int $x, int $y): int => (imagecolorat($cut, $x, $y) >> 24) & 0x7F;
        $this->assertSame(127, $alpha(5, 5));      // background: transparent
        $this->assertSame(0, $alpha(70, 150));     // shirt: kept
        $this->assertSame(0, $alpha(100, 95));     // dark collar inside the outline: kept

        AvatarCutout::delete('/storage/player-avatars/HRN1-x.png');
        $this->assertSame('', AvatarCutout::existing('/storage/player-avatars/HRN1-x.png'));
        $this->assertSame([], Storage::disk('public')->allFiles('variants'));
        // No copy on disk: the original, so a picture never goes missing.
        $this->assertSame('/storage/player-avatars/HRN1-x.png', AvatarCutout::sized('/storage/player-avatars/HRN1-x.png', 480));
        $this->assertSame('', AvatarCutout::urlFor('https://example.com/a.png'));
    }
}
