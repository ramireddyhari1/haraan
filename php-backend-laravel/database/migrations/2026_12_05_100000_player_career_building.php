<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;

/**
 * The player profile's career layer:
 *  - badge_definitions.sport — a badge can belong to one sport (a footballer's goal ladder is
 *    never shown to a cricketer); null keeps the old all-sports meaning.
 *  - the milestone ladders for all 8 sports, seeded once and edited in /control → Rewards → Badges.
 *  - profile_views — one row per viewer per profile per day, so the count can't be pumped by
 *    reopening a profile; users.profile_views is the running total the profile reads.
 */
return new class extends Migration
{
    /**
     * [sport, metric, key prefix, name pattern, icon, thresholds].
     * Tiers follow position on the ladder: first rungs bronze, middle silver, top gold.
     */
    private const LADDERS = [
        ['cricket', 'runs', 'runs', '%s runs', 'SportsCricket', [100, 250, 500, 1000, 2500, 5000]],
        ['cricket', 'wickets', 'wkts', '%s wickets', 'SportsCricket', [10, 25, 100, 250]],
        ['cricket', 'sixes', 'sixes', '%s sixes', 'Whatshot', [10, 25, 50, 100]],
        ['cricket', 'fifties', 'fifties', '%s fifties', 'Star', [5, 10, 25]],
        ['cricket', 'hundreds', 'hundreds', '%s hundreds', 'WorkspacePremium', [3, 5, 10]],
        ['cricket', 'catches', 'catches', '%s catches', 'Shield', [5, 10, 25, 50]],
        ['football', 'goals', 'goals', '%s goals', 'SportsSoccer', [1, 10, 25, 50, 100]],
        ['football', 'assists', 'assists', '%s assists', 'SportsSoccer', [5, 10, 25, 50]],
        ['basketball', 'points', 'bb_points', '%s points', 'SportsBasketball', [50, 250, 500, 1000, 2500]],
        ['kabaddi', 'raid_points', 'raid_points', '%s raid points', 'SportsKabaddi', [25, 100, 250, 500]],
        ['kabaddi', 'tackle_points', 'tackle_points', '%s tackle points', 'Shield', [10, 50, 100, 250]],
        ['badminton', 'points_won', 'bd_points', '%s points won', 'SportsTennis', [50, 250, 500, 1000]],
        ['tennis', 'aces', 'tn_aces', '%s aces', 'SportsTennis', [10, 50, 100, 250]],
        ['table_tennis', 'points_won', 'tt_points', '%s points won', 'SportsTennis', [50, 250, 500, 1000]],
        ['volleyball', 'points_won', 'vb_points', '%s points won', 'SportsVolleyball', [25, 100, 250, 500]],
    ];

    private const SPORTS = ['cricket', 'football', 'badminton', 'volleyball', 'basketball', 'kabaddi', 'tennis', 'table_tennis'];

    public function up(): void
    {
        if (! Schema::hasColumn('badge_definitions', 'sport')) {
            Schema::table('badge_definitions', function (Blueprint $table): void {
                $table->string('sport', 20)->nullable()->after('metric');
            });
        }

        if (! Schema::hasTable('profile_views')) {
            Schema::create('profile_views', function (Blueprint $table): void {
                $table->id();
                $table->foreignId('viewed_user_id')->constrained('users')->cascadeOnDelete();
                // A signed-in viewer's user id, or a hash of a signed-out viewer's address.
                $table->string('viewer_key', 64);
                $table->date('day');
                $table->timestamp('created_at')->nullable();
                $table->unique(['viewed_user_id', 'viewer_key', 'day']);
            });
        }

        if (! Schema::hasColumn('users', 'profile_views')) {
            Schema::table('users', function (Blueprint $table): void {
                $table->unsignedInteger('profile_views')->default(0);
            });
        }

        // The original badges that only a cricketer can earn are cricket's — a footballer's
        // badge page shouldn't list "Half Century" as something to work towards.
        DB::table('badge_definitions')->whereNull('sport')
            ->whereIn('metric', ['high_score', 'career_wickets'])->update(['sport' => 'cricket']);

        $this->seedLadders();
    }

    private function seedLadders(): void
    {
        $now = now();
        $rows = [];
        $sort = 200;

        // The original all-sports badges stay the first rungs ("First Match", "10 Matches",
        // "First Win"); these ladders carry on from there in each sport, so nothing repeats.
        foreach (self::SPORTS as $sport) {
            foreach ([5, 25, 50, 100, 250] as $i => $n) {
                $rows[] = [$sport.'_matches_'.$n, $n.' matches', 'Shield', self::tier($i, 5), 'sport_matches', $sport, $n, $sort++];
            }
            foreach ([5, 10, 25, 50] as $i => $n) {
                $rows[] = [$sport.'_wins_'.$n, $n.' wins', 'EmojiEvents', self::tier($i, 4), 'sport_wins', $sport, $n, $sort++];
            }
        }

        foreach (self::LADDERS as [$sport, $metric, $prefix, $pattern, $icon, $steps]) {
            foreach ($steps as $i => $n) {
                $name = $n === 1 && $metric === 'goals' ? 'First goal' : sprintf($pattern, number_format($n));
                $rows[] = [$prefix.'_'.$n, $name, $icon, self::tier($i, count($steps)), $metric, $sport, $n, $sort++];
            }
        }

        foreach ($rows as [$key, $name, $icon, $tier, $metric, $sport, $threshold, $order]) {
            if (DB::table('badge_definitions')->where('key', $key)->exists()) {
                continue;
            }
            DB::table('badge_definitions')->insert([
                'key' => $key, 'name' => $name, 'icon' => $icon, 'tier' => $tier, 'metric' => $metric,
                'sport' => $sport, 'threshold' => $threshold, 'show_progress' => true, 'bonus_xp' => 0,
                'is_active' => true, 'sort' => $order, 'created_at' => $now, 'updated_at' => $now,
            ]);
        }
    }

    private static function tier(int $index, int $count): string
    {
        if ($count <= 2) {
            return $index === 0 ? 'bronze' : 'gold';
        }
        $third = $count / 3;

        return $index < $third ? 'bronze' : ($index < 2 * $third ? 'silver' : 'gold');
    }

    public function down(): void
    {
        DB::table('badge_definitions')->where('sort', '>=', 200)->whereNotNull('sport')->delete();
        Schema::dropIfExists('profile_views');
        if (Schema::hasColumn('users', 'profile_views')) {
            Schema::table('users', fn (Blueprint $t) => $t->dropColumn('profile_views'));
        }
        if (Schema::hasColumn('badge_definitions', 'sport')) {
            Schema::table('badge_definitions', fn (Blueprint $t) => $t->dropColumn('sport'));
        }
    }
};
