<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/** How many photos a found venue has on Google. Null = found before this was counted. */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('venue_candidates', function (Blueprint $table): void {
            $table->unsignedSmallInteger('photo_count')->nullable();
        });
    }

    public function down(): void
    {
        Schema::table('venue_candidates', function (Blueprint $table): void {
            $table->dropColumn('photo_count');
        });
    }
};
