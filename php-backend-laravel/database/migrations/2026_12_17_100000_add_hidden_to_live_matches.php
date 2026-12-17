<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * /control can hide a match from the app (feed, web, share cards) without deleting
 * its scorecard, stats or XP — the moderation step short of Delete. The players in
 * the match still see it.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('live_matches', function (Blueprint $table): void {
            if (! Schema::hasColumn('live_matches', 'hidden_at')) {
                $table->timestamp('hidden_at')->nullable()->index();
                $table->unsignedBigInteger('hidden_by')->nullable();
                $table->string('hidden_reason', 255)->nullable();
            }
        });
    }

    public function down(): void
    {
        Schema::table('live_matches', function (Blueprint $table): void {
            $table->dropIndex(['hidden_at']);
            $table->dropColumn(['hidden_at', 'hidden_by', 'hidden_reason']);
        });
    }
};
