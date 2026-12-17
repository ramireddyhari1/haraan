<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Likes on the MVP tab's award cards (Player of the match, Best batter, Best bowler, Lone
 * Warrior). A viewer can like as many players as they want, one like each; liking again
 * takes it back. Separate from match_fan_votes, which is one pick per viewer.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::create('match_award_likes', function (Blueprint $table): void {
            $table->id();
            $table->foreignId('match_id')->constrained('live_matches')->cascadeOnDelete();
            $table->foreignId('user_id')->constrained()->cascadeOnDelete();
            // Who was liked, as the match card names them; player_id when linked.
            $table->string('player_name', 120);
            $table->string('player_id', 32)->nullable();
            $table->timestamps();

            $table->unique(['match_id', 'user_id', 'player_name']);
            $table->index(['match_id', 'player_name']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('match_award_likes');
    }
};
