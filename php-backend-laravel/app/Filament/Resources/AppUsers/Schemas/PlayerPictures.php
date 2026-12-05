<?php

declare(strict_types=1);

namespace App\Filament\Resources\AppUsers\Schemas;

use App\Models\User;
use App\Support\MediaUrl;
use Illuminate\Support\HtmlString;

/**
 * A player's two pictures, side by side, for /control: the AI avatar (made once from a
 * front-face photo) and the profile photo they change themselves. Read-only — the avatar
 * is changed with "Update avatar" / "Let them remake avatar" on the user's page.
 */
final class PlayerPictures
{
    public static function html(?User $user): HtmlString
    {
        if ($user === null) {
            return new HtmlString('');
        }

        $tile = static function (string $label, ?string $path, string $bg, string $empty, ?string $note = null): string {
            $url = filled($path) ? MediaUrl::resolve((string) $path) : null;
            $pic = $url
                ? '<a href="' . e($url) . '" target="_blank" rel="noopener" title="Open full size">'
                    . '<img src="' . e($url) . '" alt="' . e($label) . '" style="width:148px;height:148px;object-fit:cover;border-radius:14px;background:' . $bg . ';display:block"></a>'
                : '<div style="width:148px;height:148px;border-radius:14px;background:#f1f5f9;border:1px dashed #cbd5e1;display:flex;align-items:center;justify-content:center;text-align:center;padding:10px;color:#94a3b8;font-size:12px">' . e($empty) . '</div>';

            return '<div style="display:flex;flex-direction:column;gap:6px">'
                . '<span style="font-size:11px;font-weight:700;letter-spacing:.06em;text-transform:uppercase;color:#64748b">' . e($label) . '</span>'
                . $pic
                . ($note ? '<span style="font-size:12px;color:#94a3b8">' . e($note) . '</span>' : '')
                . '</div>';
        };

        $made = $user->player_avatar_at ? 'Made ' . $user->player_avatar_at->timezone('Asia/Kolkata')->format('j M Y, g:i A') : null;

        return new HtmlString(
            '<div style="display:flex;gap:20px;flex-wrap:wrap;align-items:flex-start">'
            . $tile('AI avatar', $user->player_avatar, '#0D2B4A', 'No avatar yet', $made)
            . $tile('Profile photo', $user->avatar, '#e2e8f0', 'No profile photo')
            . '</div>'
        );
    }
}
