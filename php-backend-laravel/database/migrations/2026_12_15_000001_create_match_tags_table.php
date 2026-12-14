<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;

/**
 * Match tags: fun one-match labels ("Thirty Club!", "Net Ripper!") shown under Badges unlocked on
 * a finished cricket match's MVP tab. Unlike badges they are not unlocked once and kept: a tag
 * is worked out from the scorecard every time, so a player earns it in every match they do it.
 *
 * Box cricket and normal grounds have their own sets (`ground`), because 25 runs in a six-over
 * box game is a big knock and an ordinary one on a full ground. Every tag — name, rules, art,
 * on/off — is edited in /control → Rewards → Match tags.
 */
return new class extends Migration
{
    /** [key, ground, name, description, icon, tier, rules] */
    private const SEED = [
        // ── Normal grounds ──
        ['thirty_club', 'normal', 'Thirty Club!', 'Scored 30 to 49 runs', 'feat_bat', 'bronze', [['runs', '>=', 30], ['runs', '<=', 49]]],
        ['fifty_fiesta', 'normal', 'Fifty Fiesta!', 'Scored a fifty', 'feat_bat', 'gold', [['runs', '>=', 50], ['runs', '<=', 99]]],
        ['ton_up', 'normal', 'Ton Up!', 'Scored a hundred', 'feat_crown', 'legend', [['runs', '>=', 100]]],
        ['sixer_storm', 'normal', 'Sixer Storm!', 'Hit 4 or more sixes', 'feat_launch', 'silver', [['sixes', '>=', 4]]],
        ['boundary_bonanza', 'normal', 'Boundary Bonanza!', 'Hit 6 or more fours', 'feat_target', 'silver', [['fours', '>=', 6]]],
        ['rapid_fire', 'normal', 'Rapid Fire!', '25+ runs at a strike rate of 200+', 'feat_bolt', 'gold', [['runs', '>=', 25], ['strike_rate', '>=', 200]]],
        ['anchor_man', 'normal', 'Anchor Man!', 'Faced 30+ balls and stayed not out', 'feat_stumps', 'silver', [['balls', '>=', 30], ['not_out', '>=', 1]]],
        ['triple_trouble', 'normal', 'Triple Trouble!', 'Took 3 or 4 wickets', 'feat_ball', 'silver', [['wickets', '>=', 3], ['wickets', '<=', 4]]],
        ['fab_five', 'normal', 'Fab Five!', 'Took 5 or more wickets', 'feat_ball', 'legend', [['wickets', '>=', 5]]],
        ['penny_pincher', 'normal', 'Penny Pincher!', '2+ overs at 4 an over or less', 'feat_clock', 'silver', [['balls_bowled', '>=', 12], ['economy', '<=', 4]]],
        ['maiden_magic', 'normal', 'Maiden Magic!', 'Bowled a maiden over', 'feat_clock', 'bronze', [['maidens', '>=', 1]]],
        ['double_act', 'normal', 'Double Act!', '20+ runs and 2+ wickets', 'feat_star', 'gold', [['runs', '>=', 20], ['wickets', '>=', 2]]],
        // ── Box cricket ──
        ['box_buster', 'box', 'Box Buster!', 'Scored 20 to 29 runs in box cricket', 'feat_bat', 'bronze', [['runs', '>=', 20], ['runs', '<=', 29]]],
        ['cage_crusher', 'box', 'Cage Crusher!', 'Scored 30+ runs in box cricket', 'feat_crown', 'gold', [['runs', '>=', 30]]],
        ['net_ripper', 'box', 'Net Ripper!', 'Hit 3 or more sixes', 'feat_launch', 'silver', [['sixes', '>=', 3]]],
        ['wall_rattler', 'box', 'Wall Rattler!', 'Hit 4 or more fours', 'feat_target', 'silver', [['fours', '>=', 4]]],
        ['turbo_knock', 'box', 'Turbo Knock!', '15+ runs at a strike rate of 200+', 'feat_bolt', 'gold', [['runs', '>=', 15], ['strike_rate', '>=', 200]]],
        ['box_survivor', 'box', 'Box Survivor!', 'Faced 12+ balls and stayed not out', 'feat_stumps', 'bronze', [['balls', '>=', 12], ['not_out', '>=', 1]]],
        ['double_strike', 'box', 'Double Strike!', 'Took 2 wickets', 'feat_ball', 'bronze', [['wickets', '>=', 2], ['wickets', '<=', 2]]],
        ['box_wrecker', 'box', 'Box Wrecker!', 'Took 3 or more wickets', 'feat_ball', 'gold', [['wickets', '>=', 3]]],
        ['tight_box', 'box', 'Tight Box!', 'An over or more at 6 an over or less', 'feat_clock', 'silver', [['balls_bowled', '>=', 6], ['economy', '<=', 6]]],
        ['dot_ball_hero', 'box', 'Dot Ball Hero!', 'Bowled a maiden over in box cricket', 'feat_clock', 'gold', [['maidens', '>=', 1]]],
        ['box_boss', 'box', 'Box Boss!', '15+ runs and a wicket', 'feat_star', 'gold', [['runs', '>=', 15], ['wickets', '>=', 1]]],
    ];

    public function up(): void
    {
        if (! Schema::hasTable('match_tags')) {
            Schema::create('match_tags', function (Blueprint $table): void {
                $table->id();
                $table->string('key', 40)->unique();
                // box = box/indoor cricket, normal = every other ground, any = both.
                $table->string('ground', 10)->default('normal');
                $table->string('name', 60);
                $table->string('description', 160)->nullable();
                $table->string('icon', 30)->default('feat_star');
                $table->string('tier', 12)->default('bronze');
                // [{metric, op, value}] — every rule must hold.
                $table->json('rules');
                $table->boolean('is_active')->default(true);
                $table->integer('sort')->default(100);
                $table->timestamps();
                $table->index(['ground', 'is_active']);
            });
        }

        $now = now();
        $sort = 10;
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
        Schema::dropIfExists('match_tags');
    }
};
