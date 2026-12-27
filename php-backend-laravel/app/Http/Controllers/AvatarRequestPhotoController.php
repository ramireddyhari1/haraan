<?php

declare(strict_types=1);

namespace App\Http\Controllers;

use App\Filament\Pages\PlayerAvatarsPage;
use App\Models\AvatarRequest;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Storage;
use Symfony\Component\HttpFoundation\StreamedResponse;

/**
 * A waiting player's face photo, for the people who make avatars in /control. The file is on
 * the private disk and has no public address; ?download=1 saves it under the Player ID.
 */
final class AvatarRequestPhotoController extends Controller
{
    public function __invoke(Request $request, int $id): StreamedResponse
    {
        abort_unless(PlayerAvatarsPage::canAccess(), 403);

        $row = AvatarRequest::query()->with('user')->findOrFail($id);
        $disk = Storage::disk('local');
        abort_unless(filled($row->face_photo) && $disk->exists((string) $row->face_photo), 404);

        $ext = pathinfo((string) $row->face_photo, PATHINFO_EXTENSION) ?: 'jpg';
        $name = preg_replace('/[^A-Za-z0-9]/', '', (string) ($row->user?->player_id ?: 'player' . $row->user_id)) . "-face.{$ext}";
        $headers = ['Cache-Control' => 'private, no-store', 'X-Content-Type-Options' => 'nosniff'];

        return $request->boolean('download')
            ? $disk->download((string) $row->face_photo, $name, $headers)
            : $disk->response((string) $row->face_photo, $name, $headers);
    }
}
