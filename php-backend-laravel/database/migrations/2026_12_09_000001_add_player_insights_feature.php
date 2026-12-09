<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Support\Facades\DB;

/**
 * "Player insights" — the Insights tab on a player profile. Without it the viewer sees the
 * tab's real cards blurred, each under its own Get plan lock (same as a match's locked
 * Insights). Launch values: off on Free, on for Pro and Hero, matching advanced match
 * insights. Editable per plan in /control → Membership plans.
 */
return new class extends Migration
{
    private const KEY = 'insights.player';

    public function up(): void
    {
        $now = now();

        if (! DB::table('member_features')->where('key', self::KEY)->exists()) {
            DB::table('member_features')->insert([
                'key' => self::KEY,
                'name' => 'Player insights',
                'description' => 'Opens the Insights tab on player profiles: form, how the runs came, dismissals, economy and fielding.',
                'type' => 'boolean',
                'unit' => null,
                'sort' => 13,
                'is_visible' => true,
                'created_at' => $now,
                'updated_at' => $now,
            ]);
        }

        $launch = ['free' => false, 'pro' => true, 'hero' => true];
        foreach (DB::table('member_plans')->get(['id', 'code']) as $plan) {
            $exists = DB::table('member_plan_entitlements')
                ->where('plan_id', $plan->id)->where('feature_key', self::KEY)->exists();
            if ($exists) {
                continue;
            }
            DB::table('member_plan_entitlements')->insert([
                'plan_id' => $plan->id,
                'feature_key' => self::KEY,
                'enabled' => $launch[$plan->code] ?? false,
                'limit_value' => null,
                'created_at' => $now,
                'updated_at' => $now,
            ]);
        }
    }

    public function down(): void
    {
        DB::table('member_plan_entitlements')->where('feature_key', self::KEY)->delete();
        DB::table('member_features')->where('key', self::KEY)->delete();
    }
};
