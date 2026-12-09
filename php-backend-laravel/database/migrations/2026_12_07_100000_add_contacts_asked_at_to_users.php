<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * When the player answered the "see when your contacts are playing" ask (Allow or Not now).
 * Kept on the account, not the phone, so an app update, reinstall or new phone never asks
 * the same player again.
 */
return new class extends Migration
{
    public function up(): void
    {
        if (! Schema::hasColumn('users', 'contacts_asked_at')) {
            Schema::table('users', function (Blueprint $table) {
                $table->timestamp('contacts_asked_at')->nullable();
            });
        }
    }

    public function down(): void
    {
        if (Schema::hasColumn('users', 'contacts_asked_at')) {
            Schema::table('users', function (Blueprint $table) {
                $table->dropColumn('contacts_asked_at');
            });
        }
    }
};
