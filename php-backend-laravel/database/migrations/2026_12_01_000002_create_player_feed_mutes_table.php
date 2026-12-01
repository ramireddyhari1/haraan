<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * "Stop seeing their posts" — one row per (viewer, muted player). Private to the viewer:
 * the muted player is never told, and nothing else about the relationship changes (you
 * still follow them, can still message them, their profile is unchanged).
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::create('player_feed_mutes', function (Blueprint $table): void {
            $table->id();
            $table->foreignId('user_id')->constrained('users')->cascadeOnDelete();
            $table->foreignId('muted_user_id')->constrained('users')->cascadeOnDelete();
            $table->timestamps();
            $table->unique(['user_id', 'muted_user_id']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('player_feed_mutes');
    }
};
