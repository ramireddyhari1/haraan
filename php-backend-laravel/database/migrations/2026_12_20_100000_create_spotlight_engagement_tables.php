<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Likes, comments and shares on the Home feed's Weekly Spotlight posts. A spotlight post is
 * not a stored row (it is worked out from last week's scorecards), so each is addressed by
 * its key: "<week start>:<player id>", the same player featured the same week.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::create('spotlight_likes', function (Blueprint $table): void {
            $table->id();
            $table->string('spotlight_key', 64);
            $table->foreignId('user_id')->constrained()->cascadeOnDelete();
            $table->timestamps();
            $table->unique(['spotlight_key', 'user_id']);
        });

        Schema::create('spotlight_comments', function (Blueprint $table): void {
            $table->id();
            $table->string('spotlight_key', 64)->index();
            $table->foreignId('user_id')->constrained()->cascadeOnDelete();
            $table->text('body');
            $table->timestamp('hidden_at')->nullable();
            $table->timestamps();
        });

        Schema::create('spotlight_shares', function (Blueprint $table): void {
            $table->id();
            $table->string('spotlight_key', 64)->index();
            $table->foreignId('user_id')->nullable()->constrained()->nullOnDelete();
            $table->timestamps();
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('spotlight_shares');
        Schema::dropIfExists('spotlight_comments');
        Schema::dropIfExists('spotlight_likes');
    }
};
