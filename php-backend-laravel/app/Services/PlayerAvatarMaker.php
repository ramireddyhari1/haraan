<?php

declare(strict_types=1);

namespace App\Services;

use App\Models\User;
use App\Support\PlatformRules;
use Illuminate\Http\UploadedFile;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Facades\Log;
use Illuminate\Support\Facades\Storage;

/**
 * Makes a player's AI avatar from a front-face photo — once.
 *
 * Two Gemini calls:
 *  1. a check that the photo really is one person's face, front on, so a selfie with
 *     sunglasses, a group photo or a picture of a bat never becomes someone's avatar;
 *  2. the image model, told to keep the face exactly and redraw only the framing, kit and
 *     background as a broadcast-style player-card headshot, with the Haraan H on the chest
 *     (the real mark is sent along with the photo).
 *
 * Everything that shapes the result — on/off, model, prompt, kit colour, background — is in
 * /control → Platform rules → Player avatar. The photo it was made from is kept on the
 * private disk (never served) so support can remake it without asking the player again.
 */
class PlayerAvatarMaker
{
    public const DEFAULT_MODEL = 'gemini-3-pro-image';

    private const TIMEOUT_SECONDS = 60;

    public function __construct(private readonly GeminiText $gemini) {}

    public function enabled(): bool
    {
        return PlatformRules::bool('player_avatar.enabled') && $this->gemini->isConfigured();
    }

    /** True once the player has an avatar and /control keeps avatars one-time. */
    public function locked(User $user): bool
    {
        return filled($user->player_avatar) && PlatformRules::bool('player_avatar.one_time');
    }

    /**
     * status: 422 the photo is not one clear face (take another), 409 already made,
     * 503 the AI is off or failed (nothing used up — try later).
     *
     * @return array{ok: bool, status?: int, error?: string, player_avatar?: string}
     */
    public function make(User $user, UploadedFile $photo): array
    {
        return $this->makeFromBytes(
            $user,
            (string) file_get_contents($photo->getRealPath()),
            $photo->getMimeType() ?: 'image/jpeg',
        );
    }

    /**
     * The same, from raw image bytes. $byAdmin is /control's "Update avatar": it skips the
     * one-time lock and the "avatars switched off" switch (an admin fixing one player's
     * picture is not the public feature), but still needs the AI to be configured.
     *
     * @return array{ok: bool, status?: int, error?: string, player_avatar?: string}
     */
    public function makeFromBytes(User $user, string $bytes, string $mime, bool $byAdmin = false): array
    {
        if (! $byAdmin && ! $this->enabled()) {
            return ['ok' => false, 'status' => 503, 'error' => 'Avatars are switched off right now. Please try again later.'];
        }
        if ($byAdmin && ! $this->gemini->isConfigured()) {
            return ['ok' => false, 'status' => 503, 'error' => 'The AI is not set up on this server (no Gemini / Vertex key).'];
        }
        if (! $byAdmin && $this->locked($user)) {
            return ['ok' => false, 'status' => 409, 'error' => 'Your avatar is already made. It can be made only once.'];
        }

        // A full-size phone photo (8–12 MB, 4000px) is far more than the AI needs, and a body
        // that big makes Google refuse the call outright (HTTP 417). Send a 1600px JPEG.
        [$bytes, $mime] = self::shrink($bytes, $mime);

        $problem = $this->faceProblem($bytes, $mime);
        if ($problem !== null) {
            return ['ok' => false, 'status' => 422, 'error' => $problem];
        }

        $image = $this->generate($bytes, $mime, $user);
        if ($image === null) {
            return ['ok' => false, 'status' => 503, 'error' => 'We couldn’t make your avatar just now. Please try again in a minute.'];
        }

        // A random tail: two makes in the same second must never share a file name, or
        // clearing the old file would delete the new one.
        $stamp = now()->format('YmdHis') . '-' . strtolower(\Illuminate\Support\Str::random(6));
        $pid = preg_replace('/[^A-Za-z0-9]/', '', (string) ($user->player_id ?: $user->id));

        $inExt = self::extFor($mime);
        $facePath = "face-photos/{$pid}-{$stamp}.{$inExt}";
        Storage::disk('local')->put($facePath, $bytes);

        $ext = $image['mime'] === 'image/jpeg' ? 'jpg' : 'png';
        $avatarPath = "player-avatars/{$pid}-{$stamp}.{$ext}";
        Storage::disk('public')->put($avatarPath, $image['bytes']);

        // A remake (allowed by /control) replaces the old files rather than piling them up.
        $this->deleteFiles($user);

        $url = '/storage/' . $avatarPath;
        $user->forceFill([
            'player_avatar' => $url,
            'player_avatar_at' => now(),
            'face_photo' => $facePath,
        ])->save();

        // The face photo doubles as the first profile photo, so a new player has both from the
        // start. A player who already chose a profile photo keeps theirs.
        if (blank($user->avatar)) {
            $photoPath = "avatars/{$pid}-{$stamp}.{$inExt}";
            Storage::disk('public')->put($photoPath, $bytes);
            $user->forceFill(['avatar' => '/storage/' . $photoPath])->save();
        }

        return ['ok' => true, 'player_avatar' => $url];
    }

    /**
     * /control's "Update avatar" with "use as it is": a finished headshot (made elsewhere, or
     * touched up by hand) becomes the avatar directly — no AI call, no face check.
     */
    public function setAsIs(User $user, string $bytes, string $mime): string
    {
        $pid = preg_replace('/[^A-Za-z0-9]/', '', (string) ($user->player_id ?: $user->id));
        $path = "player-avatars/{$pid}-" . now()->format('YmdHis') . '-' . strtolower(\Illuminate\Support\Str::random(6)) . '.' . self::extFor($mime);
        Storage::disk('public')->put($path, $bytes);
        $this->deleteFiles($user);

        $url = '/storage/' . $path;
        $user->forceFill(['player_avatar' => $url, 'player_avatar_at' => now(), 'face_photo' => null])->save();

        return $url;
    }

    /**
     * Down to 1600px on the long side as a JPEG, upright (phone photos are often stored
     * sideways with an EXIF flag). Small images, and anything GD cannot read, pass through.
     *
     * @return array{0: string, 1: string}
     */
    private static function shrink(string $bytes, string $mime): array
    {
        $max = 1600;
        if (! function_exists('imagecreatefromstring')) {
            return [$bytes, $mime];
        }
        $size = @getimagesizefromstring($bytes);
        if (! $size) {
            return [$bytes, $mime];
        }
        [$w, $h] = $size;
        $orientation = 1;
        if (function_exists('exif_read_data') && str_contains(strtolower($mime), 'jpeg')) {
            $exif = @exif_read_data('data://image/jpeg;base64,' . base64_encode($bytes));
            $orientation = (int) ($exif['Orientation'] ?? 1);
        }
        if (max($w, $h) <= $max && strlen($bytes) <= 1_500_000 && $orientation === 1) {
            return [$bytes, $mime];
        }
        // A 12-megapixel photo decodes to ~60 MB in GD; the default 128M is too tight.
        @ini_set('memory_limit', '512M');
        $src = @imagecreatefromstring($bytes);
        if ($src === false) {
            return [$bytes, $mime];
        }
        $src = match ($orientation) {
            3 => imagerotate($src, 180, 0),
            6 => imagerotate($src, -90, 0),
            8 => imagerotate($src, 90, 0),
            default => $src,
        };
        $w = imagesx($src);
        $h = imagesy($src);
        $scale = min(1, $max / max($w, $h));
        $nw = max(1, (int) round($w * $scale));
        $nh = max(1, (int) round($h * $scale));
        $dst = imagecreatetruecolor($nw, $nh);
        imagefill($dst, 0, 0, imagecolorallocate($dst, 255, 255, 255));
        imagecopyresampled($dst, $src, 0, 0, 0, 0, $nw, $nh, $w, $h);
        ob_start();
        imagejpeg($dst, null, 88);
        $out = (string) ob_get_clean();

        return $out !== '' ? [$out, 'image/jpeg'] : [$bytes, $mime];
    }

    private static function extFor(string $mime): string
    {
        return match (strtolower($mime)) {
            'image/png' => 'png',
            'image/webp' => 'webp',
            default => 'jpg',
        };
    }

    /** /control's "Let them make it again": clears the avatar so the next upload makes a new one. */
    public function reset(User $user): void
    {
        $this->deleteFiles($user);
        $user->forceFill(['player_avatar' => null, 'player_avatar_at' => null, 'face_photo' => null])->save();
    }

    private function deleteFiles(User $user): void
    {
        $old = (string) $user->player_avatar;
        if (str_starts_with($old, '/storage/player-avatars/')) {
            Storage::disk('public')->delete(substr($old, strlen('/storage/')));
        }
        if (filled($user->face_photo)) {
            Storage::disk('local')->delete((string) $user->face_photo);
        }
    }

    /**
     * Null when the photo is one clear front-facing face; otherwise the sentence to show the
     * player. A check that cannot run (AI down) lets the photo through — the image call will
     * fail on its own if the service is really out.
     */
    private function faceProblem(string $bytes, string $mime): ?string
    {
        if (! PlatformRules::bool('player_avatar.face_check')) {
            return null;
        }

        $model = (string) (config('services.gemini.model') ?: 'gemini-3.6-flash');
        [$url, $headers] = $this->gemini->endpointFor($model);
        // curl adds "Expect: 100-continue" to big bodies; Google answers that with 417.
        $headers['Expect'] = '';
        if ($url === null) {
            return null;
        }

        $ask = 'Check this photo for a profile avatar. Answer with JSON only: '
            . '{"ok": true|false, "problem": "none"|"no_face"|"many_faces"|"not_front"|"covered"|"not_a_photo"|"too_dark"}. '
            . 'ok is true only when it is a real photograph of exactly one person, whose whole face is '
            . 'clearly visible and facing the camera (not side-on), not covered by sunglasses, a mask, a '
            . 'helmet or a hand, and bright enough to see the face.';

        try {
            $res = Http::timeout(25)->withHeaders($headers)->post($url, [
                'contents' => [[
                    'role' => 'user',
                    'parts' => [
                        ['inlineData' => ['mimeType' => $mime, 'data' => base64_encode($bytes)]],
                        ['text' => $ask],
                    ],
                ]],
                'generationConfig' => [
                    'temperature' => 0,
                    'maxOutputTokens' => 200,
                    'responseMimeType' => 'application/json',
                    'thinkingConfig' => ['thinkingBudget' => 0],
                ],
            ]);
            if (! $res->successful()) {
                Log::warning('avatar face check: HTTP ' . $res->status());

                return null;
            }
            $text = (string) data_get($res->json(), 'candidates.0.content.parts.0.text', '');
            $verdict = json_decode(trim($text, " \n\r\t`json"), true);
        } catch (\Throwable $e) {
            Log::warning('avatar face check failed: ' . $e->getMessage());

            return null;
        }

        if (! is_array($verdict) || ($verdict['ok'] ?? null) === true) {
            return null;
        }

        return match ((string) ($verdict['problem'] ?? '')) {
            'many_faces' => 'More than one person is in this photo. Use a photo of just you.',
            'not_front' => 'Face the camera straight on, like a passport photo.',
            'covered' => 'Your face is covered. Take off sunglasses, mask or cap and try again.',
            'not_a_photo' => 'Use a real photo of yourself, not a drawing or a screenshot.',
            'too_dark' => 'The photo is too dark. Try again in good light.',
            default => 'We couldn’t see a face. Use a clear front-facing photo of yourself.',
        };
    }

    /** @return array{bytes: string, mime: string}|null */
    private function generate(string $bytes, string $mime, User $user): ?array
    {
        $model = trim(PlatformRules::string('player_avatar.model')) ?: self::DEFAULT_MODEL;
        [$url, $headers] = $this->gemini->endpointFor($model);
        // curl adds "Expect: 100-continue" to big bodies; Google answers that with 417.
        $headers['Expect'] = '';
        if ($url === null) {
            return null;
        }

        $prompt = strtr(PlatformRules::string('player_avatar.prompt'), [
            '{kit}' => PlatformRules::string('player_avatar.kit_colour') ?: 'deep blue',
            '{background}' => PlatformRules::string('player_avatar.background') ?: 'deep navy blue (#0D2B4A)',
            '{sport}' => strtolower((string) ($user->primary_sport ?: 'cricket')),
        ]);

        $parts = [['inlineData' => ['mimeType' => $mime, 'data' => base64_encode($bytes)]]];

        // The Haraan H on the chest. The model is handed the real mark rather than asked to
        // draw "an H logo", which it would invent.
        $logo = public_path('images/haraan-mark.png');
        if (PlatformRules::bool('player_avatar.logo_on_kit') && is_readable($logo)) {
            $parts[] = ['inlineData' => ['mimeType' => 'image/png', 'data' => base64_encode((string) file_get_contents($logo))]];
            $prompt .= ' ' . PlatformRules::string('player_avatar.logo_prompt');
        }
        $parts[] = ['text' => $prompt];

        try {
            $res = Http::timeout(self::TIMEOUT_SECONDS)->withHeaders($headers)->post($url, [
                'contents' => [[
                    'role' => 'user',
                    'parts' => $parts,
                ]],
                'generationConfig' => [
                    'responseModalities' => ['IMAGE'],
                    'imageConfig' => ['aspectRatio' => '1:1'],
                ],
            ]);
            if (! $res->successful()) {
                Log::warning('avatar image: HTTP ' . $res->status(), ['body' => mb_substr((string) $res->body(), 0, 300)]);

                return null;
            }
            foreach ((array) data_get($res->json(), 'candidates.0.content.parts', []) as $part) {
                $data = data_get($part, 'inlineData.data');
                if (is_string($data) && $data !== '') {
                    $out = base64_decode($data, true);
                    if ($out !== false && strlen($out) > 1000) {
                        return ['bytes' => $out, 'mime' => (string) data_get($part, 'inlineData.mimeType', 'image/png')];
                    }
                }
            }
            Log::warning('avatar image: no image in the reply');
        } catch (\Throwable $e) {
            Log::warning('avatar image failed: ' . $e->getMessage());
        }

        return null;
    }
}
