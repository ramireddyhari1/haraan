<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Support\Facades\DB;

/**
 * The AI ball tracker in the Android app (release builds from 2026-12-19). On for everyone;
 * it is a kill switch: off here, or a rollout below 100%, and the app tracks the ball the old
 * way (motion only) within seconds, no app release. A missing flag counts as on.
 */
return new class extends Migration
{
    private const KEY = 'ai_ball_tracking';

    public function up(): void
    {
        if (DB::table('feature_flags')->where('key', self::KEY)->exists()) {
            return;
        }

        DB::table('feature_flags')->insert([
            'key' => self::KEY,
            'name' => 'AI ball tracking',
            'description' => 'The trained ball detector in the Android tracker (clips and live camera). Off = motion-only tracking, as before the AI.',
            'enabled' => true,
            'rollout_percentage' => 100,
            'created_at' => now(),
            'updated_at' => now(),
        ]);
    }

    public function down(): void
    {
        DB::table('feature_flags')->where('key', self::KEY)->delete();
    }
};
