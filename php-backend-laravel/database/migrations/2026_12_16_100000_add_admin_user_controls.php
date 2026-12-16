<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * What /control → Users needs to manage a player properly:
 *
 *  - a suspension that carries a reason the player is told, and an end date after which
 *    it lifts by itself (users:lift-suspensions). A permanent ban has no end date.
 *  - hand-made XP corrections. XP totals are re-added from match_xp_ledger every time a
 *    match settles, so writing users.ranked_xp directly is undone by the next match.
 *    Corrections live in their own ledger and are added in the same re-add.
 *  - where a merged duplicate account went.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('users', function (Blueprint $table): void {
            if (! Schema::hasColumn('users', 'suspension_reason')) {
                $table->string('suspension_reason', 300)->nullable();
            }
            if (! Schema::hasColumn('users', 'suspended_at')) {
                $table->timestamp('suspended_at')->nullable();
            }
            if (! Schema::hasColumn('users', 'suspended_until')) {
                $table->timestamp('suspended_until')->nullable()->index();
            }
            if (! Schema::hasColumn('users', 'merged_into_id')) {
                $table->unsignedBigInteger('merged_into_id')->nullable();
            }
        });

        if (! Schema::hasTable('xp_adjustments')) {
            Schema::create('xp_adjustments', function (Blueprint $table): void {
                $table->id();
                $table->foreignId('user_id')->constrained('users')->cascadeOnDelete();
                // users.player_id at the time — the XP ledger is keyed by it.
                $table->string('player_id')->index();
                // 'ranked' or 'casual'
                $table->string('pool', 10);
                // Signed: a negative amount takes XP away.
                $table->integer('amount');
                $table->string('reason', 300);
                $table->foreignId('created_by')->nullable()->constrained('users')->nullOnDelete();
                $table->timestamps();
            });
        }
    }

    public function down(): void
    {
        Schema::dropIfExists('xp_adjustments');

        Schema::table('users', function (Blueprint $table): void {
            foreach (['suspension_reason', 'suspended_at', 'suspended_until', 'merged_into_id'] as $col) {
                if (Schema::hasColumn('users', $col)) {
                    if ($col === 'suspended_until') {
                        $table->dropIndex(['suspended_until']);
                    }
                    $table->dropColumn($col);
                }
            }
        });
    }
};
