<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Live Amazon prices for Store products, filled ONLY by store:sync-prices from Amazon's
 * Creators API (OffersV2) — never typed in, which Amazon's Associates rules forbid.
 * The API serves a price only while price_checked_at is under 24 hours old.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('store_products', function (Blueprint $table) {
            $table->decimal('price', 10, 2)->nullable()->after('badge');
            $table->decimal('mrp', 10, 2)->nullable()->after('price');
            $table->unsignedTinyInteger('savings_pct')->nullable()->after('mrp');
            $table->string('currency', 3)->nullable()->after('savings_pct');
            // OffersV2 availability.type: IN_STOCK, OUT_OF_STOCK, IN_STOCK_SCARCE…
            $table->string('availability', 30)->nullable()->after('currency');
            $table->timestamp('price_checked_at')->nullable()->after('availability');
            $table->string('price_error', 255)->nullable()->after('price_checked_at');
        });
    }

    public function down(): void
    {
        Schema::table('store_products', function (Blueprint $table) {
            $table->dropColumn(['price', 'mrp', 'savings_pct', 'currency', 'availability', 'price_checked_at', 'price_error']);
        });
    }
};
