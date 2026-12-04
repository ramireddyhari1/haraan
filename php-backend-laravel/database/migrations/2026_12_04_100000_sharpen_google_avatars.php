<?php

declare(strict_types=1);

use App\Support\GooglePhoto;
use Illuminate\Database\Migrations\Migration;
use Illuminate\Support\Facades\DB;

/**
 * Google sign-in pictures were stored at Google's default 96px ("=s96-c"), which is blurry
 * on a profile header, a player card or full screen. Re-point them at a 400px copy of the
 * same picture. Uploaded photos (/storage/...) are untouched.
 */
return new class extends Migration
{
    public function up(): void
    {
        DB::table('users')
            ->where('avatar', 'like', '%googleusercontent.com/%')
            ->select('id', 'avatar')
            ->orderBy('id')
            ->each(function ($row): void {
                $sharp = GooglePhoto::sized($row->avatar);
                if ($sharp !== null && $sharp !== $row->avatar) {
                    DB::table('users')->where('id', $row->id)->update(['avatar' => $sharp]);
                }
            });
    }

    public function down(): void
    {
        // Nothing to undo: the 400px link is the same picture.
    }
};
