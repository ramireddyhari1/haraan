<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Support\Facades\DB;

/**
 * Fielding match tags: catches, stumpings and run-outs, now that the scorecard counts who took
 * them (when the scorer named the fielder). Separate box and normal sets, like the rest; all
 * editable in /control → Rewards → Match tags.
 */
return new class extends Migration
{
    /** [key, ground, name, description, icon, tier, rules] */
    private const SEED = [
        ['safe_hands', 'normal', 'Safe Hands!', 'Took 2 catches', 'feat_gloves', 'silver', [['catches', '>=', 2], ['catches', '<=', 2]]],
        ['catch_machine', 'normal', 'Catch Machine!', 'Took 3 or more catches', 'feat_gloves', 'gold', [['catches', '>=', 3]]],
        ['glove_work', 'normal', 'Glove Work!', 'Made a stumping', 'feat_gloves', 'silver', [['stumpings', '>=', 1]]],
        ['direct_hit', 'normal', 'Direct Hit!', 'Ran a batter out', 'feat_target', 'bronze', [['run_outs', '>=', 1]]],
        ['sticky_fingers', 'box', 'Sticky Fingers!', 'Took 2 catches in box cricket', 'feat_gloves', 'silver', [['catches', '>=', 2], ['catches', '<=', 2]]],
        ['catch_cage', 'box', 'Catch Cage!', 'Took 3 or more catches in box cricket', 'feat_gloves', 'gold', [['catches', '>=', 3]]],
        ['quick_gloves', 'box', 'Quick Gloves!', 'Made a stumping in box cricket', 'feat_gloves', 'silver', [['stumpings', '>=', 1]]],
        ['runout_raider', 'box', 'Run-out Raider!', 'Ran a batter out in box cricket', 'feat_target', 'bronze', [['run_outs', '>=', 1]]],
    ];

    public function up(): void
    {
        $now = now();
        $sort = (int) DB::table('match_tags')->max('sort') + 10;
        foreach (self::SEED as [$key, $ground, $name, $description, $icon, $tier, $rules]) {
            if (DB::table('match_tags')->where('key', $key)->exists()) {
                continue;
            }
            DB::table('match_tags')->insert([
                'key' => $key, 'ground' => $ground, 'name' => $name, 'description' => $description,
                'icon' => $icon, 'tier' => $tier,
                'rules' => json_encode(array_map(fn (array $r) => ['metric' => $r[0], 'op' => $r[1], 'value' => $r[2]], $rules)),
                'is_active' => true, 'sort' => $sort, 'created_at' => $now, 'updated_at' => $now,
            ]);
            $sort += 10;
        }
    }

    public function down(): void
    {
        DB::table('match_tags')->whereIn('key', array_column(self::SEED, 0))->delete();
    }
};
