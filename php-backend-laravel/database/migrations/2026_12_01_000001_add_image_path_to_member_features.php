<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * A real picture per member benefit — a photo or an app screenshot of the feature — uploaded in
 * /control → Finance → Member features. Shown beside the benefit in the app's membership poster,
 * banners and plan screen; a benefit without one keeps its line icon.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('member_features', function (Blueprint $table) {
            $table->string('image_path')->nullable()->after('unit');
        });
    }

    public function down(): void
    {
        Schema::table('member_features', function (Blueprint $table) {
            $table->dropColumn('image_path');
        });
    }
};
