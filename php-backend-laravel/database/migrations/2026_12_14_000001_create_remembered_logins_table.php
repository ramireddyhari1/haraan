<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * One-tap "Continue as …" on the app sign-in screen. A phone that signed in keeps a
 * random key; the server keeps only its SHA-256. The key works from that phone only
 * (install id), dies with every "sign out everywhere" (token_version), and is replaced
 * each time it is used.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::create('remembered_logins', function (Blueprint $table): void {
            $table->id();
            $table->foreignId('user_id')->constrained()->cascadeOnDelete();
            $table->char('token_hash', 64)->unique();
            $table->string('install_id', 80);
            $table->unsignedInteger('token_version')->default(0);
            $table->timestamp('expires_at');
            $table->timestamp('last_used_at')->nullable();
            $table->timestamps();

            $table->index(['user_id', 'install_id']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('remembered_logins');
    }
};
