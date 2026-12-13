<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Fan vote on the MVP tab: the people watching pick their own Player of the match, shown
 * next to the official pick. One vote per signed-in account per match; changing your mind
 * while voting is open rewrites the same row.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::create('match_fan_votes', function (Blueprint $table): void {
            $table->id();
            $table->foreignId('match_id')->constrained('live_matches')->cascadeOnDelete();
            $table->foreignId('user_id')->constrained()->cascadeOnDelete();
            // Who they voted for, as the match card names them; player_id when linked.
            $table->string('player_name', 120);
            $table->string('player_id', 32)->nullable();
            $table->timestamps();

            $table->unique(['match_id', 'user_id']);
            $table->index(['match_id', 'player_name']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('match_fan_votes');
    }
};
