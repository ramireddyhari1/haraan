<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;

/**
 * Cricket feat badges — earned for what a player did IN ONE MATCH (a fifty, a hat-trick, the
 * winning runs), each a ladder that ranks up the more often they do it:
 * once Bronze, 3 times Silver, 10 Gold, 25 Platinum. The rarest feats (Century, Hat-trick,
 * Five-for) are Legend from the first time.
 *
 * Also users.badge_showcase: the up-to-3 badges a player pins to the top of their profile.
 *
 * Existing players' feats count from their real scorebooks only after `php artisan
 * stats:rebuild` replays the finished matches (it backs up first); until then the ladders
 * fill from the next match each player finishes.
 */
return new class extends Migration
{
    /** [metric, key prefix, name, description, icon, legend?] */
    private const FEATS = [
        ['feat_fifty', 'cr_fifty', 'Half-Century', '50+ runs in one innings', 'feat_bat', false],
        ['feat_century', 'cr_century', 'Century', '100+ runs in one innings', 'feat_crown', true],
        ['feat_quickfire', 'cr_quickfire', 'Quickfire', '30+ runs at a strike rate of 200+', 'feat_bolt', false],
        ['feat_six_machine', 'cr_six_machine', 'Six Machine', '5+ sixes in one innings', 'feat_launch', false],
        ['feat_boundary_rush', 'cr_boundary_rush', 'Boundary Rush', '4 boundaries in one over', 'feat_target', false],
        ['feat_hattrick', 'cr_hattrick', 'Hat-trick', '3 wickets in 3 balls', 'feat_stumps', true],
        ['feat_five_for', 'cr_five_for', 'Five-for', '5 wickets in one match', 'feat_ball', true],
        ['feat_three_for', 'cr_three_for', 'Three-for', '3 wickets in one match', 'feat_ball', false],
        ['feat_maiden', 'cr_maiden', 'Maiden Master', 'Bowl a maiden over', 'feat_clock', false],
        ['feat_tight_spell', 'cr_tight_spell', 'Tight Spell', '2+ overs at 4 an over or less', 'feat_target', false],
        ['feat_safe_hands', 'cr_safe_hands', 'Safe Hands', '3 catches in one match', 'feat_gloves', false],
        ['feat_all_rounder', 'cr_all_rounder', 'All-rounder', '25+ runs and 2+ wickets in one match', 'feat_star', false],
        ['feat_finisher', 'cr_finisher', 'Finisher', 'Hit the winning runs in a chase', 'feat_flame', false],
    ];

    private const RUNGS = [[1, 'bronze'], [3, 'silver'], [10, 'gold'], [25, 'platinum']];

    public function up(): void
    {
        if (! Schema::hasColumn('users', 'badge_showcase')) {
            Schema::table('users', function (Blueprint $table): void {
                $table->json('badge_showcase')->nullable();
            });
        }

        $now = now();
        $sort = 600;
        $rows = [];
        foreach (self::FEATS as [$metric, $prefix, $name, $description, $icon, $legend]) {
            $rungs = $legend ? [[1, 'legend']] : self::RUNGS;
            foreach ($rungs as [$n, $tier]) {
                $rows[] = [
                    'key' => $prefix.'_'.$n,
                    'name' => $n === 1 ? $name : $name.' ×'.$n,
                    'description' => $n === 1 ? $description : $description.' · '.$n.' times',
                    'icon' => $icon, 'tier' => $tier, 'metric' => $metric, 'sport' => 'cricket',
                    'threshold' => $n, 'sort' => $sort++,
                ];
            }
        }
        foreach ($rows as $r) {
            if (DB::table('badge_definitions')->where('key', $r['key'])->exists()) {
                continue;
            }
            DB::table('badge_definitions')->insert($r + [
                'show_progress' => true, 'bonus_xp' => 0, 'is_active' => true,
                'created_at' => $now, 'updated_at' => $now,
            ]);
        }
    }

    public function down(): void
    {
        $keys = [];
        foreach (self::FEATS as [, $prefix, , , , $legend]) {
            foreach ($legend ? [[1]] : self::RUNGS as [$n]) {
                $keys[] = $prefix.'_'.$n;
            }
        }
        DB::table('player_badges')->whereIn('badge_key', $keys)->delete();
        DB::table('badge_definitions')->whereIn('key', $keys)->delete();
        if (Schema::hasColumn('users', 'badge_showcase')) {
            Schema::table('users', fn (Blueprint $t) => $t->dropColumn('badge_showcase'));
        }
    }
};
