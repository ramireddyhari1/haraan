<?php

declare(strict_types=1);

namespace App\Services;

use App\Models\AvatarRequest;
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
 * Since 2026-12-27 the second call is off by default: the team makes each avatar by hand from
 * the checked photo ({@see AvatarRequests}). Platform rules → "Who makes the avatar" switches
 * back to the AI.
 *
 * Everything that shapes the result — on/off, model, prompt, kit colour, background — is in
 * /control → Platform rules → Player avatar. The photo it was made from is kept on the
 * private disk (never served) so support can remake it without asking the player again.
 */
class PlayerAvatarMaker
{
    public const DEFAULT_MODEL = 'gemini-3-pro-image';

    /**
     * The image call runs in a queue job, not a web request, so it can wait for Google well
     * past nginx's 60 s. The pro image model takes 20–35 s on a quiet day and far longer when
     * busy — at 60 s most of an evening's avatars (2026-12-06) timed out with nothing back.
     */
    private const TIMEOUT_SECONDS = 120;

    /** The queue the avatar jobs run on — its own workers, so a slow AI never holds pushes. */
    public const QUEUE = 'avatars';

    /** A job still "making" after this long has died with its worker: let the player retry. */
    private const STALE_AFTER_SECONDS = 900;

    /** What the player reads when Google will not paint this photo at all. */
    public const BLOCKED_ERROR = 'Haraan couldn’t turn this photo into an avatar. Try another clear, front-facing photo of yourself.';

    public function __construct(private readonly GeminiText $gemini) {}

    public function enabled(): bool
    {
        return PlatformRules::bool('player_avatar.enabled') && ($this->byHand() || $this->gemini->isConfigured());
    }

    /**
     * True when the team makes avatars by hand (/control → Player avatars) instead of the paid
     * image model. The photo is still checked; it then waits in {@see AvatarRequests}.
     */
    public function byHand(): bool
    {
        return PlatformRules::string('player_avatar.made_by') !== 'ai';
    }

    /** The photo is in and the avatar hasn't arrived yet, so the app must not ask for another. */
    public function waiting(User $user): bool
    {
        return AvatarRequest::waitingFor($user) !== null;
    }

    /** What the player reads once their photo is accepted. */
    public function acceptedMessage(): string
    {
        return $this->byHand()
            ? 'Photo uploaded. Your avatar will arrive soon — we’ll send you a notification.'
            : 'Your avatar is being made. It will show on your profile in a minute or two.';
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
        $ready = $this->prepare($user, $bytes, $mime, $byAdmin);
        if (! $ready['ok']) {
            return $ready;
        }

        return $this->finish($user, $ready['bytes'], $ready['mime']);
    }

    /**
     * The quick half, in the request: the rules, the shrink, the face check and the crop. A few
     * seconds. Returns the photo the image model should get.
     *
     * @return array{ok: bool, status?: int, error?: string, bytes?: string, mime?: string, photo?: string, photo_mime?: string}
     */
    private function prepare(User $user, string $bytes, string $mime, bool $byAdmin): array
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
        // (Both AI calls also switch off Guzzle's "Expect: 100-continue", which it adds to
        // bodies over 1 MB and which Google answers with 417.)
        // The upright full-resolution photo is kept for the crop below; the check sees 1600px.
        [$full, $fullMime] = self::shrink($bytes, $mime, 4096);
        [$bytes, $mime] = self::shrink($full, $fullMime);

        [$problem, $box] = $this->faceCheck($bytes, $mime);
        if ($problem !== null) {
            return ['ok' => false, 'status' => 422, 'error' => $problem];
        }

        // The checked photo, before the crop: it becomes the first profile photo.
        [$photo, $photoMime] = [$bytes, $mime];

        // A face that is a small part of a wide photo leaves the AI too few pixels of the
        // face to copy, so it invents one. Hand it the head and shoulders, cut from the
        // full-resolution photo.
        if ($box !== null) {
            $crop = self::cropToFace($full, $box);
            if ($crop !== null) {
                [$bytes, $mime] = self::shrink($crop, 'image/jpeg');
            }
        }

        return ['ok' => true, 'bytes' => $bytes, 'mime' => $mime, 'photo' => $photo, 'photo_mime' => $photoMime];
    }

    /**
     * The player's request: check the photo now (a few seconds), then make the avatar in the
     * background on the "avatars" queue and push them when it is ready. The web request never
     * waits on the image model — when ten players set up at once, ten 30–60 s AI calls used to
     * hold ten of the sixteen PHP workers and time out at nginx's 60 s.
     *
     * status: 202 making (also when one is already being made), 422 / 409 / 503 as make().
     *
     * @return array{ok: bool, status: int, error?: string}
     */
    public function queue(User $user, UploadedFile $photo): array
    {
        if ($this->status($user)['status'] === 'making') {
            return ['ok' => true, 'status' => 202];
        }

        $ready = $this->prepare(
            $user,
            (string) file_get_contents($photo->getRealPath()),
            $photo->getMimeType() ?: 'image/jpeg',
            false,
        );
        if (! $ready['ok']) {
            return ['ok' => false, 'status' => $ready['status'] ?? 422, 'error' => $ready['error'] ?? 'Could not use that photo.'];
        }

        $pid = self::pid($user);
        $stamp = now()->format('YmdHis') . '-' . strtolower(\Illuminate\Support\Str::random(6));

        // The face photo doubles as the first profile photo — set now, so a new player has a
        // picture straight away instead of after the AI. A chosen profile photo is kept.
        if (blank($user->avatar)) {
            $photoPath = "avatars/{$pid}-{$stamp}." . self::extFor($ready['photo_mime']);
            Storage::disk('public')->put($photoPath, $ready['photo']);
            $user->forceFill(['avatar' => '/storage/' . $photoPath])->save();
        }

        if ($this->byHand()) {
            $facePath = "face-photos/{$pid}-{$stamp}." . self::extFor($ready['mime']);
            Storage::disk('local')->put($facePath, $ready['bytes']);
            $this->setStatus($user, null);
            app(AvatarRequests::class)->open($user, $facePath, $ready['mime']);

            return ['ok' => true, 'status' => 202];
        }

        $jobPath = "avatar-jobs/{$pid}-{$stamp}." . self::extFor($ready['mime']);
        Storage::disk('local')->put($jobPath, $ready['bytes']);

        $this->setStatus($user, 'making');
        \App\Jobs\MakePlayerAvatar::dispatch($user->id, $jobPath, $ready['mime'])->onQueue(self::QUEUE);

        return ['ok' => true, 'status' => 202];
    }

    /**
     * Where this player's avatar stands: making | ready | failed | none, with the error to
     * show for a failure.
     *
     * @return array{status: string, error?: string}
     */
    public function status(User $user): array
    {
        if ($this->waiting($user)) {
            return ['status' => 'making'];
        }
        $s = \Illuminate\Support\Facades\Cache::get(self::statusKey($user));
        if (is_array($s) && ($s['status'] ?? '') === 'making') {
            if (now()->timestamp - (int) ($s['at'] ?? 0) < self::STALE_AFTER_SECONDS) {
                return ['status' => 'making'];
            }
            $s = ['status' => 'failed', 'error' => 'We couldn’t make your avatar just now. Please try again.'];
        }
        if (filled($user->player_avatar)) {
            return ['status' => 'ready'];
        }
        if (is_array($s) && ($s['status'] ?? '') === 'failed') {
            return ['status' => 'failed', 'error' => (string) ($s['error'] ?? '')];
        }
        $last = AvatarRequest::query()->where('user_id', $user->id)->latest('id')->first();
        if ($last?->status === AvatarRequest::REJECTED) {
            return ['status' => 'failed', 'error' => (string) $last->problem];
        }

        return ['status' => 'none'];
    }

    /** making / failed, or null to clear (made). */
    public function setStatus(User $user, ?string $status, string $error = ''): void
    {
        $key = self::statusKey($user);
        if ($status === null) {
            \Illuminate\Support\Facades\Cache::forget($key);

            return;
        }
        \Illuminate\Support\Facades\Cache::put($key, ['status' => $status, 'error' => $error, 'at' => now()->timestamp], 3600);
    }

    private static function statusKey(User $user): string
    {
        return 'player-avatar-status:' . $user->id;
    }

    private static function pid(User $user): string
    {
        return (string) preg_replace('/[^A-Za-z0-9]/', '', (string) ($user->player_id ?: $user->id));
    }

    /**
     * The slow half — the image model and the files. Runs in the queue job (and inline for
     * /control's admin make). The checked, cropped photo goes in.
     *
     * @return array{ok: bool, status?: int, error?: string, player_avatar?: string}
     */
    public function finish(User $user, string $bytes, string $mime): array
    {
        $image = $this->generate($bytes, $mime, $user);
        if (isset($image['blocked'])) {
            // Google refused this photo itself (safety filter, unreadable image). Trying the
            // same photo again only makes the player wait minutes for the same answer.
            return ['ok' => false, 'status' => 422, 'retry' => false, 'error' => self::BLOCKED_ERROR];
        }
        if (! isset($image['bytes'])) {
            return ['ok' => false, 'status' => 503, 'retry' => true, 'error' => 'We couldn’t make your avatar just now. Please try again in a minute.'];
        }

        // The account may have been deleted while the AI was painting: keep nothing of theirs.
        if (strtolower((string) User::query()->whereKey($user->id)->value('status')) === 'deleted') {
            return ['ok' => false, 'status' => 410, 'retry' => false, 'error' => 'This account has been deleted.'];
        }

        // A random tail: two makes in the same second must never share a file name, or
        // clearing the old file would delete the new one.
        $stamp = now()->format('YmdHis') . '-' . strtolower(\Illuminate\Support\Str::random(6));
        $pid = self::pid($user);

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
        // The same picture without its background, for screens that sit it on white.
        AvatarCutout::make($url);

        // The face photo doubles as the first profile photo, so a new player has both from the
        // start. A player who already chose a profile photo keeps theirs.
        if (blank($user->avatar)) {
            $photoPath = "avatars/{$pid}-{$stamp}.{$inExt}";
            Storage::disk('public')->put($photoPath, $bytes);
            $user->forceFill(['avatar' => '/storage/' . $photoPath])->save();
        }
        app(AvatarRequests::class)->settle($user);

        return ['ok' => true, 'player_avatar' => $url];
    }

    /**
     * /control's "Update avatar" with "use as it is": a finished headshot (made elsewhere, or
     * touched up by hand) becomes the avatar directly — no AI call, no face check. Also how
     * /control → Player avatars finishes a waiting photo: the player is told it arrived.
     */
    public function setAsIs(User $user, string $bytes, string $mime): string
    {
        [$bytes, $mime] = self::squareHeadshot($bytes, $mime);
        $photo = AvatarRequest::waitingFor($user)?->face_photo;
        $pid = self::pid($user);
        $path = "player-avatars/{$pid}-" . now()->format('YmdHis') . '-' . strtolower(\Illuminate\Support\Str::random(6)) . '.' . self::extFor($mime);
        Storage::disk('public')->put($path, $bytes);
        $this->deleteFiles($user);

        $url = '/storage/' . $path;
        $user->forceFill(['player_avatar' => $url, 'player_avatar_at' => now(), 'face_photo' => $photo])->save();
        AvatarCutout::make($url);
        app(AvatarRequests::class)->settle($user, photoKept: $photo !== null);

        return $url;
    }

    /**
     * A finished picture in the shape every avatar has: square, no wider than 1024px, on a
     * solid background. A tall picture keeps its top (the head); a wide one its middle. A
     * picture that already fits is kept byte for byte.
     *
     * @return array{0: string, 1: string}
     */
    private static function squareHeadshot(string $bytes, string $mime): array
    {
        @ini_set('memory_limit', '512M');
        $src = @imagecreatefromstring($bytes);
        if ($src === false) {
            return [$bytes, $mime];
        }
        if (! imageistruecolor($src)) {
            imagepalettetotruecolor($src);
        }
        $w = imagesx($src);
        $h = imagesy($src);
        $side = min($w, $h);
        $seeThrough = ((imagecolorat($src, 0, 0) >> 24) & 127) > 0 || ((imagecolorat($src, $w - 1, 0) >> 24) & 127) > 0;
        if ($w === $h && $side <= 1024 && ! $seeThrough) {
            return [$bytes, $mime];
        }

        // A transparent picture goes on the background colour the prompt asks for.
        $hex = preg_match('/#([0-9a-f]{6})/i', PlatformRules::string('player_avatar.background'), $m) === 1 ? hexdec($m[1]) : 0x0D2B4A;
        $size = min($side, 1024);
        $dst = imagecreatetruecolor($size, $size);
        imagefill($dst, 0, 0, (int) $hex);
        imagecopyresampled($dst, $src, 0, 0, intdiv($w - $side, 2), 0, $size, $size, $side, $side);
        $jpeg = strtolower($mime) === 'image/jpeg';
        ob_start();
        $jpeg ? imagejpeg($dst, null, 95) : imagepng($dst, null, 6);
        $out = (string) ob_get_clean();

        return $out !== '' ? [$out, $jpeg ? 'image/jpeg' : 'image/png'] : [$bytes, $mime];
    }

    /** The full instruction for the image model — or for a person to paste into one. */
    public function promptFor(User $user): string
    {
        $prompt = strtr(PlatformRules::string('player_avatar.prompt'), [
            '{kit}' => PlatformRules::string('player_avatar.kit_colour') ?: 'deep blue',
            '{background}' => PlatformRules::string('player_avatar.background') ?: 'deep navy blue (#0D2B4A)',
            '{sport}' => strtolower((string) ($user->primary_sport ?: 'cricket')),
        ]);

        return $this->withLogo() ? $prompt . ' ' . PlatformRules::string('player_avatar.logo_prompt') : $prompt;
    }

    /** Whether the Haraan H goes with the photo as the second picture. */
    public function withLogo(): bool
    {
        return PlatformRules::bool('player_avatar.logo_on_kit') && is_readable(public_path('images/haraan-mark.png'));
    }

    /**
     * Down to 1600px on the long side as a JPEG, upright (phone photos are often stored
     * sideways with an EXIF flag). Small images, and anything GD cannot read, pass through.
     *
     * @return array{0: string, 1: string}
     */
    public static function shrink(string $bytes, string $mime, int $max = 1600): array
    {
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
        if (max($w, $h) <= $max && ($max > 1600 || strlen($bytes) <= 1_500_000) && $orientation === 1) {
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

    /** Removes the avatar's files and the face photo from disk; the columns are the caller's to clear. */
    public function deleteFiles(User $user): void
    {
        $old = (string) $user->player_avatar;
        if (str_starts_with($old, '/storage/player-avatars/')) {
            Storage::disk('public')->delete(substr($old, strlen('/storage/')));
            AvatarCutout::delete($old);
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
    /**
     * @return array{0: ?string, 1: ?array{0: float, 1: float, 2: float, 3: float}} the problem
     *         sentence (null = fine) and the face box [ymin, xmin, ymax, xmax] in 0–1 (null = unknown)
     */
    private function faceCheck(string $bytes, string $mime): array
    {
        if (! PlatformRules::bool('player_avatar.face_check')) {
            return [null, null];
        }

        $model = (string) (config('services.gemini.model') ?: 'gemini-3.6-flash');
        [$url, $headers] = $this->gemini->endpointFor($model);
        if ($url === null) {
            return [null, null];
        }

        $ask = 'Check this photo for a profile avatar. Answer with JSON only: '
            . '{"ok": true|false, "problem": "none"|"no_face"|"many_faces"|"not_front"|"covered"|"not_a_photo"|"too_dark", "box": [ymin, xmin, ymax, xmax]}. '
            . 'box is the face (hairline to chin, ear to ear) as integers 0-1000 of the image height and width. '
            . 'ok is true only when it is a real photograph of exactly one person, whose whole face is '
            . 'clearly visible and facing the camera (not side-on), not covered by sunglasses, a mask, a '
            . 'helmet or a hand, and bright enough to see the face.';

        try {
            $res = Http::timeout(25)->withOptions(['expect' => false])->withHeaders($headers)->post($url, [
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

                return [null, null];
            }
            $text = (string) data_get($res->json(), 'candidates.0.content.parts.0.text', '');
            $verdict = json_decode(trim($text, " \n\r\t`json"), true);
        } catch (\Throwable $e) {
            Log::warning('avatar face check failed: ' . $e->getMessage());

            return [null, null];
        }

        if (! is_array($verdict)) {
            return [null, null];
        }

        $box = null;
        $b = $verdict['box'] ?? null;
        if (is_array($b) && count($b) === 4 && array_filter($b, 'is_numeric') === $b) {
            [$y0, $x0, $y1, $x1] = array_map(fn ($v) => max(0.0, min(1.0, (float) $v / 1000)), array_values($b));
            if ($y1 - $y0 > 0.02 && $x1 - $x0 > 0.02) {
                $box = [$y0, $x0, $y1, $x1];
            }
        }

        if (($verdict['ok'] ?? null) === true) {
            return [null, $box];
        }

        return [
            AvatarRequest::PROBLEMS[(string) ($verdict['problem'] ?? '')][1]
                ?? AvatarRequest::PROBLEMS['no_face'][1],
            null,
        ];
    }

    /**
     * Head and shoulders around the face box, as a square JPEG. Null when the face already
     * fills most of the photo (nothing to gain) or GD cannot read it.
     *
     * @param  array{0: float, 1: float, 2: float, 3: float}  $box  [ymin, xmin, ymax, xmax] in 0–1
     */
    private static function cropToFace(string $bytes, array $box): ?string
    {
        @ini_set('memory_limit', '512M');
        $src = @imagecreatefromstring($bytes);
        if ($src === false) {
            return null;
        }
        $w = imagesx($src);
        $h = imagesy($src);
        [$y0, $x0, $y1, $x1] = $box;
        $fw = ($x1 - $x0) * $w;
        $fh = ($y1 - $y0) * $h;
        $side = (int) round(max($fw * 2.6, $fh * 2.4));
        if ($side >= min($w, $h) * 0.9) {
            return null;
        }
        $cx = ($x0 + $x1) / 2 * $w;
        $left = (int) round(min(max(0, $cx - $side / 2), $w - $side));
        // A little more room below the chin than above the hair: shoulders, not sky.
        $top = (int) round(min(max(0, $y0 * $h - $fh * 0.55), $h - $side));
        $dst = imagecreatetruecolor($side, $side);
        imagecopy($dst, $src, 0, 0, $left, $top, $side, $side);
        ob_start();
        imagejpeg($dst, null, 92);

        return (string) ob_get_clean() ?: null;
    }

    /**
     * The image call. bytes+mime when it worked; ['blocked' => reason] when Google refused this
     * photo for good (a retry gets the same answer); [] for anything worth another try —
     * timeouts, 429 throttling, 5xx.
     *
     * @return array{bytes?: string, mime?: string, blocked?: string}
     */
    private function generate(string $bytes, string $mime, User $user): array
    {
        $model = trim(PlatformRules::string('player_avatar.model')) ?: self::DEFAULT_MODEL;
        [$url, $headers] = $this->gemini->endpointFor($model);
        if ($url === null) {
            return [];
        }

        $parts = [['inlineData' => ['mimeType' => $mime, 'data' => base64_encode($bytes)]]];

        // The Haraan H on the chest. The model is handed the real mark rather than asked to
        // draw "an H logo", which it would invent.
        if ($this->withLogo()) {
            $parts[] = ['inlineData' => ['mimeType' => 'image/png', 'data' => base64_encode((string) file_get_contents(public_path('images/haraan-mark.png')))]];
        }
        $parts[] = ['text' => $this->promptFor($user)];

        try {
            $res = Http::timeout(self::TIMEOUT_SECONDS)->withOptions(['expect' => false])->withHeaders($headers)->post($url, [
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

                // 400 = Google can't use this request/photo; 429/5xx/408 are passing trouble.
                return $res->status() === 400 ? ['blocked' => 'http 400'] : [];
            }
            $json = $res->json();
            foreach ((array) data_get($json, 'candidates.0.content.parts', []) as $part) {
                $data = data_get($part, 'inlineData.data');
                if (is_string($data) && $data !== '') {
                    $out = base64_decode($data, true);
                    if ($out !== false && strlen($out) > 1000) {
                        return ['bytes' => $out, 'mime' => (string) data_get($part, 'inlineData.mimeType', 'image/png')];
                    }
                }
            }
            $why = (string) (data_get($json, 'promptFeedback.blockReason') ?: data_get($json, 'candidates.0.finishReason', ''));
            Log::warning('avatar image: no image in the reply', ['reason' => $why]);
            if (preg_match('/SAFETY|PROHIBITED|BLOCKLIST|SPII/i', $why) === 1) {
                return ['blocked' => $why];
            }
        } catch (\Throwable $e) {
            Log::warning('avatar image failed: ' . $e->getMessage());
        }

        return [];
    }
}
