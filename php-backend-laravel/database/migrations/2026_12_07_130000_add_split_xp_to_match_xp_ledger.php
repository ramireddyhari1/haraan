<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * The XP a player earned in one match, split by what earned it: runs (bat_xp), wickets
 * (bowl_xp) and the result (win_xp). `xp` stays the total (play XP + all three), so every
 * existing reader keeps working; the bat/ball boards rank by the split columns.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('match_xp_ledger', function (Blueprint $table): void {
            $table->integer('bat_xp')->default(0)->after('xp');
            $table->integer('bowl_xp')->default(0)->after('bat_xp');
            $table->integer('win_xp')->default(0)->after('bowl_xp');
            $table->integer('runs')->default(0)->after('win_xp');
            $table->integer('wickets')->default(0)->after('runs');
        });
    }

    public function down(): void
    {
        Schema::table('match_xp_ledger', function (Blueprint $table): void {
            $table->dropColumn(['bat_xp', 'bowl_xp', 'win_xp', 'runs', 'wickets']);
        });
    }
};
