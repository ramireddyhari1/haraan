<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/** Face photos waiting for the team to make the player's avatar by hand (/control → Player avatars). */
return new class extends Migration
{
    public function up(): void
    {
        if (Schema::hasTable('avatar_requests')) {
            return;
        }
        Schema::create('avatar_requests', function (Blueprint $table): void {
            $table->id();
            $table->foreignId('user_id')->constrained()->cascadeOnDelete();
            $table->string('status', 12)->default('waiting');
            // On the PRIVATE disk; null once the photo has gone or moved to users.face_photo.
            $table->string('face_photo')->nullable();
            $table->string('mime', 40)->default('image/jpeg');
            $table->string('problem', 300)->nullable();
            $table->unsignedBigInteger('handled_by')->nullable();
            $table->timestamp('handled_at')->nullable();
            $table->timestamp('reminded_at')->nullable();
            $table->timestamps();
            $table->index(['status', 'created_at']);
            $table->index(['user_id', 'status']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('avatar_requests');
    }
};
