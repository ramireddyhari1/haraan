<?php

declare(strict_types=1);

namespace App\Services;

use App\Support\VenuePhoto;
use Illuminate\Support\Facades\Log;
use Illuminate\Support\Facades\Storage;

/**
 * The AI avatar without its background: a transparent PNG beside the avatar file
 * (`…/HRN00179-….png` → `…/HRN00179-…-cut.png`), for screens that sit the player on white.
 *
 * The avatar is made on a perfectly flat background colour, so the background is removed by
 * flood-filling that colour in from the edges — only what is connected to the border goes,
 * so a dark collar or black hair inside the outline is never touched. Pixels close to the
 * colour fade out over a short band, which keeps the outline soft instead of jagged.
 */
final class AvatarCutout
{
    private const NEAR = 30.0;   // this close to the background: fully transparent

    private const FAR = 62.0;    // this far: fully kept (in between: faded)

    /** `/storage/player-avatars/x.png` → `/storage/player-avatars/x-cut.png`; '' for anything else. */
    public static function urlFor(?string $avatarUrl): string
    {
        $u = (string) $avatarUrl;
        if (! str_starts_with($u, '/storage/player-avatars/')) {
            return '';
        }

        return preg_replace('/\.(png|jpe?g|webp)$/i', '', $u) . '-cut.png';
    }

    /**
     * The copy the app and site get: about 40 KB against the PNG's 1 MB, and no visible
     * difference. Not 480: the board's first place is 112dp, about 400px on a sharp phone.
     */
    public const DISPLAY_WIDTH = 960;

    /** The cut-out's URL when its file exists, else ''. A WebP copy no wider than $max when there is one. */
    public static function existing(?string $avatarUrl, int $max = self::DISPLAY_WIDTH): string
    {
        $cut = self::urlFor($avatarUrl);

        return $cut !== '' && Storage::disk('public')->exists(substr($cut, strlen('/storage/'))) ? self::sized($cut, $max) : '';
    }

    /** The WebP copy of an avatar file no wider than $max, or the URL unchanged when it has none. */
    public static function sized(?string $url, int $max = self::DISPLAY_WIDTH): string
    {
        $url = (string) $url;
        if (! str_starts_with($url, '/storage/player-avatars/')) {
            return $url;
        }
        $pick = null;
        foreach (VenuePhoto::variantsOf($url) as $width => $path) {
            if ($width <= $max) {
                $pick = $path;
            }
        }

        return $pick !== null ? '/storage/' . $pick : $url;
    }

    /** Makes the WebP copies of the avatar and its cut-out. Returns how many were written. */
    public static function makeCopies(?string $avatarUrl, bool $force = false): int
    {
        $cut = self::urlFor($avatarUrl);

        return $cut === '' ? 0 : VenuePhoto::generate((string) $avatarUrl, $force) + VenuePhoto::generate($cut, $force);
    }

    /** Makes (or remakes) the cut-out for this avatar. Returns its URL, or '' when it could not. */
    public static function make(?string $avatarUrl): string
    {
        $cut = self::urlFor($avatarUrl);
        if ($cut === '' || ! function_exists('imagecreatefromstring')) {
            return '';
        }
        $disk = Storage::disk('public');
        $src = substr((string) $avatarUrl, strlen('/storage/'));
        if (! $disk->exists($src)) {
            return '';
        }

        // First, so the avatar itself is light even when its background cannot be removed.
        VenuePhoto::generate((string) $avatarUrl, true);

        try {
            @ini_set('memory_limit', '512M');
            $png = self::render((string) $disk->get($src));
            if ($png === null) {
                return '';
            }
            $disk->put(substr($cut, strlen('/storage/')), $png);
            VenuePhoto::generate($cut, true);

            return $cut;
        } catch (\Throwable $e) {
            Log::warning('avatar cutout failed: ' . $e->getMessage(), ['avatar' => $avatarUrl]);

            return '';
        }
    }

    /**
     * Whether the avatar stands on one flat colour, which is what the cut-out needs: every
     * point along the top edge and down both sides of the upper half close to their average.
     */
    public static function hasFlatBackground(?string $avatarUrl): bool
    {
        $path = substr((string) $avatarUrl, strlen('/storage/'));
        $im = self::urlFor($avatarUrl) === '' ? false : @imagecreatefromstring((string) Storage::disk('public')->get($path));
        if ($im === false) {
            return false;
        }
        if (! imageistruecolor($im)) {
            imagepalettetotruecolor($im);
        }
        $w = imagesx($im);
        $h = imagesy($im);
        $points = [];
        for ($i = 0; $i <= 10; $i++) {
            $points[] = imagecolorat($im, 2 + (int) (($w - 5) * $i / 10), 2);
            $points[] = imagecolorat($im, 2, 2 + (int) ($h / 2 * $i / 10));
            $points[] = imagecolorat($im, $w - 3, 2 + (int) ($h / 2 * $i / 10));
        }
        $rgb = array_map(static fn (int $c): array => [($c >> 16) & 255, ($c >> 8) & 255, $c & 255], $points);
        $avg = array_map(static fn (int $k): float => array_sum(array_column($rgb, $k)) / count($rgb), [0, 1, 2]);
        foreach ($rgb as $p) {
            if (sqrt(($p[0] - $avg[0]) ** 2 + ($p[1] - $avg[1]) ** 2 + ($p[2] - $avg[2]) ** 2) > self::NEAR) {
                return false;
            }
        }

        return true;
    }

    public static function delete(?string $avatarUrl): void
    {
        $cut = self::urlFor($avatarUrl);
        if ($cut !== '') {
            VenuePhoto::forget((string) $avatarUrl);
            VenuePhoto::forget($cut);
            Storage::disk('public')->delete(substr($cut, strlen('/storage/')));
        }
    }

    private static function render(string $bytes): ?string
    {
        $im = @imagecreatefromstring($bytes);
        if ($im === false) {
            return null;
        }
        if (! imageistruecolor($im)) {
            imagepalettetotruecolor($im);
        }
        $w = imagesx($im);
        $h = imagesy($im);

        // The background colour: the average of points down both sides of the upper half,
        // where there is only background in a head-and-shoulders portrait.
        $bg = [0.0, 0.0, 0.0];
        $points = [[2, 2], [$w - 3, 2], [2, intdiv($h, 3)], [$w - 3, intdiv($h, 3)]];
        foreach ($points as [$x, $y]) {
            $c = imagecolorat($im, $x, $y);
            $bg[0] += (($c >> 16) & 255) / count($points);
            $bg[1] += (($c >> 8) & 255) / count($points);
            $bg[2] += ($c & 255) / count($points);
        }

        $n = $w * $h;
        $alpha = array_fill(0, $n, 255);
        $seen = array_fill(0, $n, false);
        $stack = [];
        for ($x = 0; $x < $w; $x++) {
            $stack[] = $x;
            $stack[] = ($h - 1) * $w + $x;
        }
        for ($y = 0; $y < $h; $y++) {
            $stack[] = $y * $w;
            $stack[] = $y * $w + $w - 1;
        }

        while ($stack !== []) {
            $i = array_pop($stack);
            if ($seen[$i]) {
                continue;
            }
            $seen[$i] = true;
            $x = $i % $w;
            $y = intdiv($i, $w);
            $c = imagecolorat($im, $x, $y);
            $d = sqrt(((($c >> 16) & 255) - $bg[0]) ** 2 + ((($c >> 8) & 255) - $bg[1]) ** 2 + (($c & 255) - $bg[2]) ** 2);
            if ($d >= self::FAR) {
                continue;
            }
            $alpha[$i] = $d <= self::NEAR ? 0 : (int) round(255 * ($d - self::NEAR) / (self::FAR - self::NEAR));
            if ($d > self::NEAR) {
                continue; // an edge pixel: faded, but the fill does not travel through it
            }
            if ($x > 0 && ! $seen[$i - 1]) {
                $stack[] = $i - 1;
            }
            if ($x < $w - 1 && ! $seen[$i + 1]) {
                $stack[] = $i + 1;
            }
            if ($y > 0 && ! $seen[$i - $w]) {
                $stack[] = $i - $w;
            }
            if ($y < $h - 1 && ! $seen[$i + $w]) {
                $stack[] = $i + $w;
            }
        }

        $out = imagecreatetruecolor($w, $h);
        imagealphablending($out, false);
        imagesavealpha($out, true);
        for ($y = 0; $y < $h; $y++) {
            for ($x = 0; $x < $w; $x++) {
                $a = $alpha[$y * $w + $x];
                $c = imagecolorat($im, $x, $y);
                imagesetpixel($out, $x, $y, ($c & 0xFFFFFF) | ((127 - intdiv($a * 127, 255)) << 24));
            }
        }
        ob_start();
        imagepng($out, null, 6);

        return (string) ob_get_clean() ?: null;
    }
}
