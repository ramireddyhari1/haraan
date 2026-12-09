<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * A phone id that survives reinstalling the app (a hash of Android's per-app device id). The
 * install id dies with the install, so a reinstall used to look like a second phone and the
 * player got "signed in on too many devices" on the only phone they own.
 */
return new class extends Migration
{
    public function up(): void
    {
        if (! Schema::hasColumn('member_devices', 'hw_id')) {
            Schema::table('member_devices', function (Blueprint $table) {
                $table->string('hw_id', 80)->nullable();
                $table->index(['user_id', 'hw_id']);
            });
        }
    }

    public function down(): void
    {
        if (Schema::hasColumn('member_devices', 'hw_id')) {
            Schema::table('member_devices', function (Blueprint $table) {
                $table->dropIndex(['user_id', 'hw_id']);
                $table->dropColumn('hw_id');
            });
        }
    }
};
