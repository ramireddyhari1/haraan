<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Support\Facades\DB;

/**
 * "No Home feed ad posts" — a plan switch for the sponsored posts between the Home feed's
 * posts. Separate from "No ads" so the feed can carry them for everyone who isn't on the top
 * plan: signed-out visitors, Free and Pro see them, Hero does not. Launch values: on for Hero
 * only. Editable per plan in /control → Membership plans.
 */
return new class extends Migration
{
    private const KEY = 'ads.home_feed_hidden';

    public function up(): void
    {
        $now = now();

        if (! DB::table('member_features')->where('key', self::KEY)->exists()) {
            DB::table('member_features')->insert([
                'key' => self::KEY,
                'name' => 'No Home feed ad posts',
                'description' => 'Hides the sponsor / Google ad posts between the posts in the ActionBoard Home feed.',
                'type' => 'boolean',
                'unit' => null,
                'sort' => 12,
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
