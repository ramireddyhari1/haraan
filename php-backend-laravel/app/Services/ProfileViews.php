<?php

declare(strict_types=1);

namespace App\Services;

use App\Models\User;
use App\Support\PlatformRules;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;

/**
 * "264 views" on a profile. One view per viewer per profile per day — reopening a profile,
 * pulling to refresh or the owner looking at their own page never counts — so the number
 * means people, not page loads.
 */
final class ProfileViews
{
    public function record(User $profile, ?User $viewer, Request $request): void
    {
        if (! PlatformRules::bool('player_profile.views_enabled')) {
            return;
        }
        if ($viewer !== null && (int) $viewer->id === (int) $profile->id) {
            return;
        }

        $key = $viewer !== null
            ? 'u:'.$viewer->id
            : 'a:'.substr(hash('sha256', $request->ip().'|'.(string) $request->userAgent()), 0, 40);

        try {
            $inserted = DB::table('profile_views')->insertOrIgnore([
                'viewed_user_id' => $profile->id,
                'viewer_key' => $key,
                'day' => now()->toDateString(),
                'created_at' => now(),
            ]);
            if ($inserted > 0) {
                DB::table('users')->where('id', $profile->id)->increment('profile_views');
            }
        } catch (\Throwable $e) {
            // A view count must never cost the viewer the profile.
            report($e);
        }
    }

    /** The count the profile shows, or null when the admin has hidden it. */
    public function countFor(User $profile, bool $isOwner): ?int
    {
        if (! PlatformRules::bool('player_profile.views_enabled')) {
            return null;
        }
        if (! $isOwner && ! PlatformRules::bool('player_profile.views_public')) {
            return null;
        }

        return (int) ($profile->profile_views ?? 0);
    }
}
