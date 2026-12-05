<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Support\Facades\DB;

/**
 * "No ActionBoard banner ad" — a plan switch for the one banner at the top of the ActionBoard.
 * It is separate from "No ads" so Pro can stay ad-free everywhere else and still carry this
 * banner. Launch values: on for Hero only. Editable per plan in /control → Membership plans.
 */
return new class extends Migration
{
    private const KEY = 'ads.actionboard_banner_hidden';

    public function up(): void
    {
        $now = now();

        if (! DB::table('member_features')->where('key', self::KEY)->exists()) {
            DB::table('member_features')->insert([
                'key' => self::KEY,
                'name' => 'No ActionBoard banner ad',
                'description' => 'Hides the sponsor / Google banner at the top of the ActionBoard.',
                'type' => 'boolean',
                'unit' => null,
                'sort' => 11,
                'is_visible' => true,
                'created_at' => $now,
                'updated_at' => $now,
            ]);
        }

        $launch = ['free' => false, 'pro' => false, 'hero' => true];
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
