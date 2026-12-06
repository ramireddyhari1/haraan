<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Saved teams: a side's name, icon and players, built once and reused for every match.
 * Any player can find a team by name and drop it into Create Match; only the player who
 * made it (or /control) changes it. Using a team copies its players into that match, so a
 * one-off change for one game never edits the saved team.
 *
 * members: [{id, name, isGuest, isCaptain, isViceCaptain}] — id is the Player ID (HRN…) of a
 * registered player, '' for a guest. member_keys is "|HRN00001|HRN00002|" so "teams I play
 * in" is one LIKE instead of a JSON scan.
 */
return new class extends Migration
{
    public function up(): void
    {
        if (Schema::hasTable('saved_teams')) {
            return;
        }
        Schema::create('saved_teams', function (Blueprint $table): void {
            $table->id();
            $table->string('name', 60);
            $table->string('name_key', 60)->index();
            $table->string('sport', 30)->default('cricket')->index();
            $table->unsignedSmallInteger('emblem')->default(0);
            $table->json('members');
            $table->text('member_keys')->nullable();
            $table->foreignId('created_by')->nullable()->constrained('users')->nullOnDelete();
            $table->boolean('is_hidden')->default(false);
            $table->unsignedInteger('times_used')->default(0);
            $table->timestamp('last_used_at')->nullable();
            $table->timestamps();
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('saved_teams');
    }
};
