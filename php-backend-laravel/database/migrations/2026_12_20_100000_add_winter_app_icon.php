<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Support\Facades\DB;

/**
 * The WINTER seasonal launcher icon (the Haraan wordmark on blue with snow drifts), baked into
 * the Android app as the `.LauncherWinter` alias. Added given to nobody: an admin hands it out,
 * and sets its season, from /control → Finance → App icons. App builds without the alias ignore
 * the key, so turning it on early does no harm.
 */
return new class extends Migration
{
    public function up(): void
    {
        if (DB::table('app_icon_slots')->where('key', 'winter')->exists()) {
            return;
        }
        $now = now();
        DB::table('app_icon_slots')->insert([
            'key' => 'winter', 'name' => 'Winter', 'is_active' => true,
            'sort' => (int) DB::table('app_icon_slots')->max('sort') + 1,
            'created_at' => $now, 'updated_at' => $now,
        ]);
    }

    public function down(): void
    {
        DB::table('app_icon_plan_rules')->where('slot_key', 'winter')->delete();
        DB::table('app_icon_slots')->where('key', 'winter')->delete();
    }
};
