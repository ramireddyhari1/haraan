<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * The scorer's phone names every action it records (a UUID made on the phone) so an action
 * queued while offline can be sent again and again until one send is acknowledged, and
 * still land once. Null for actions from older apps, which are never resent.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('match_actions', function (Blueprint $table): void {
            $table->string('client_id', 64)->nullable()->after('action_type');
            $table->unique(['match_id', 'client_id'], 'match_actions_match_client_unique');
        });
    }

    public function down(): void
    {
        Schema::table('match_actions', function (Blueprint $table): void {
            $table->dropUnique('match_actions_match_client_unique');
            $table->dropColumn('client_id');
        });
    }
};
