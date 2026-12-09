<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * The sides entered in a tournament: a name, a crest, and a squad.
 *
 * Until now a tournament knew only how many teams to expect (`tournaments.teams_count`), so a
 * host could announce a tournament but never say who is in it. A team is its own row because
 * it is edited long after the tournament is created — squads land as sides confirm.
 *
 * `members` carries the SAME shape as `saved_teams.members` (id, name, isCaptain,
 * isViceCaptain, isBench), so a squad saved in Create Match can be loaded here unchanged, and
 * one reader works for both. Every member must be a real Haraan account: the host's choice,
 * so tournament games can carry stats and XP to real profiles.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::create('tournament_teams', function (Blueprint $table) {
            $table->id();
            $table->foreignId('tournament_id')->constrained()->cascadeOnDelete();
            $table->string('name', 60);
            // Lower-cased, single-spaced: two sides in one tournament can't share a name.
            $table->string('name_key', 60);
            $table->string('logo_path')->nullable();
            // Squad as one document, in the order the host arranged it.
            $table->json('members');
            $table->unsignedSmallInteger('sort')->default(0);
            $table->foreignId('created_by')->nullable()->constrained('users')->nullOnDelete();
            $table->timestamps();

            $table->unique(['tournament_id', 'name_key']);
            $table->index(['tournament_id', 'sort']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('tournament_teams');
    }
};
