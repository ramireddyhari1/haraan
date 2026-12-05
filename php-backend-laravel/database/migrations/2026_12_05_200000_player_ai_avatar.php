<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * A player has two pictures:
 *  - avatar         — the profile photo, which they change whenever they like (unchanged).
 *  - player_avatar  — the player-card portrait Haraan's AI makes once from a front-face photo.
 *    It is set once; only /control can let a player make it again.
 * face_photo keeps the photo it was made from on the PRIVATE disk, so support can remake it
 * without asking the player again. It is never served.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('users', function (Blueprint $table): void {
            if (! Schema::hasColumn('users', 'player_avatar')) {
                $table->string('player_avatar')->nullable();
            }
            if (! Schema::hasColumn('users', 'player_avatar_at')) {
                $table->timestamp('player_avatar_at')->nullable();
            }
            if (! Schema::hasColumn('users', 'face_photo')) {
                $table->string('face_photo')->nullable();
            }
        });
    }

    public function down(): void
    {
        Schema::table('users', function (Blueprint $table): void {
            foreach (['player_avatar', 'player_avatar_at', 'face_photo'] as $col) {
                if (Schema::hasColumn('users', $col)) {
                    $table->dropColumn($col);
                }
            }
        });
    }
};
