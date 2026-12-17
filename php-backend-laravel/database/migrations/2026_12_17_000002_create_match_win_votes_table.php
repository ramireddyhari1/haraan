<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * "Who will win?" on the Live tab: each signed-in viewer picks one side, once, before the
 * match ends. side is 'home' (team 1) or 'away' (team 2).
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::create('match_win_votes', function (Blueprint $table): void {
            $table->id();
            $table->foreignId('match_id')->constrained('live_matches')->cascadeOnDelete();
            $table->foreignId('user_id')->constrained()->cascadeOnDelete();
            $table->string('side', 8);
            $table->timestamps();

            $table->unique(['match_id', 'user_id']);
            $table->index(['match_id', 'side']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('match_win_votes');
    }
};
