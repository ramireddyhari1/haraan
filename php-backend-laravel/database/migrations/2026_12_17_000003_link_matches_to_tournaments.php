<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * A tournament's fixtures are ordinary matches that know which tournament, which two of its
 * entered teams, and which stage they belong to. Nothing else about a match changes: the host
 * starts a fixture with the same toss and scorer as any other match, and the points table is
 * read from the results of the matches carrying this link.
 *
 * Plain columns, no foreign keys: SQLite can't add a constraint to an existing table without
 * rebuilding it, and live_matches is the busiest table there is. The tournament code checks
 * the links itself.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('live_matches', function (Blueprint $table) {
            $table->unsignedBigInteger('tournament_id')->nullable();
            $table->unsignedBigInteger('tournament_home_team_id')->nullable();
            $table->unsignedBigInteger('tournament_away_team_id')->nullable();
            // league | round | quarter_final | semi_final | eliminator | qualifier | final
            $table->string('tournament_stage', 20)->nullable();
            // Running order inside the tournament: "Match 7".
            $table->unsignedSmallInteger('tournament_match_no')->nullable();
            $table->index(['tournament_id', 'tournament_match_no'], 'live_matches_tournament_idx');
        });

        Schema::table('tournament_teams', function (Blueprint $table) {
            // One of the app's built-in team crests ("action3"), the same key a match stores.
            $table->string('emblem', 20)->nullable();
        });
    }

    public function down(): void
    {
        Schema::table('live_matches', function (Blueprint $table) {
            $table->dropIndex('live_matches_tournament_idx');
            $table->dropColumn([
                'tournament_id', 'tournament_home_team_id', 'tournament_away_team_id',
                'tournament_stage', 'tournament_match_no',
            ]);
        });
        Schema::table('tournament_teams', function (Blueprint $table) {
            $table->dropColumn('emblem');
        });
    }
};
