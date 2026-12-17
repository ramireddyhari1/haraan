<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Support\Facades\DB;

/**
 * YouTube Live is a Hero feature at launch (`matches.youtube_live`): streaming a match to your
 * own channel. Watching is free for everyone, so it has no row. Editable per plan in /control.
 */
return new class extends Migration
{
    private const KEY = 'matches.youtube_live';

    private const PLANS = ['free' => false, 'pro' => false, 'hero' => true];

    public function up(): void
    {
        $now = now();
        if (! DB::table('member_features')->where('key', self::KEY)->exists()) {
            DB::table('member_features')->insert([
                'key' => self::KEY,
                'name' => 'YouTube Live',
                'description' => 'Stream your match live to your own YouTube channel, straight from your phone. Everyone on the match page watches it above the score. Watching is free for everyone.',
                'type' => 'boolean', 'unit' => null, 'sort' => 96, 'is_visible' => true,
                'created_at' => $now, 'updated_at' => $now,
            ]);
        }

        $plans = DB::table('member_plans')->pluck('id', 'code');
        foreach (self::PLANS as $code => $enabled) {
            $planId = $plans[$code] ?? null;
            if ($planId === null) {
                continue;
            }
            $exists = DB::table('member_plan_entitlements')
                ->where('plan_id', $planId)->where('feature_key', self::KEY)->exists();
            if (! $exists) {
                DB::table('member_plan_entitlements')->insert([
                    'plan_id' => $planId, 'feature_key' => self::KEY, 'enabled' => $enabled,
                    'limit_value' => null, 'created_at' => $now, 'updated_at' => $now,
                ]);
            }
        }
    }

    public function down(): void
    {
        DB::table('member_plan_entitlements')->where('feature_key', self::KEY)->delete();
        DB::table('member_entitlement_overrides')->where('feature_key', self::KEY)->delete();
        DB::table('member_features')->where('key', self::KEY)->delete();
    }
};
