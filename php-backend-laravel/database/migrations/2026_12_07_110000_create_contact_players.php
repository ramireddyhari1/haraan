<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Which Haraan players are in an account's phone contacts — so the same "your contacts are
 * playing" shows on any phone the player signs in on. ONLY the pair of accounts is kept:
 * never a phone number, a hash, or the name the player saved for the contact.
 */
return new class extends Migration
{
    public function up(): void
    {
        if (Schema::hasTable('contact_players')) {
            return;
        }
        Schema::create('contact_players', function (Blueprint $table) {
            $table->id();
            $table->foreignId('user_id')->constrained('users')->cascadeOnDelete();
            $table->foreignId('contact_user_id')->constrained('users')->cascadeOnDelete();
            $table->timestamp('created_at')->nullable();
            $table->unique(['user_id', 'contact_user_id']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('contact_players');
    }
};
