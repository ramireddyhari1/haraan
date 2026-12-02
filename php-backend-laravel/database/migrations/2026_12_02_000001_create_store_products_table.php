<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * The app's Store tab: curated sports products that open on Amazon (tagged with the
 * store.amazon_tag Associates ID) when tapped. Managed in /control → App Content → Store.
 * No price column on purpose — Amazon Associates forbids showing prices that don't come
 * live from its Product Advertising API.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::create('store_products', function (Blueprint $table) {
            $table->id();
            $table->string('title');
            $table->string('brand')->nullable();
            // Absolute URL or a path on the public disk.
            $table->string('image', 1024);
            // The product page link as pasted (Amazon /dp/ link); the API adds the tag.
            $table->string('product_url', 1024);
            $table->string('source', 20)->default('amazon');
            // Sport key as the app uses it (cricket, football, badminton…) or "any".
            $table->string('sport', 30)->default('any');
            // Store category key (bats, balls, shoes, jerseys, protection, rackets, training, bags).
            $table->string('category', 30);
            // Short optional tag on the card, e.g. "Bestseller".
            $table->string('badge', 40)->nullable();
            $table->boolean('is_active')->default(true);
            $table->integer('sort_order')->default(0);
            $table->timestamps();

            $table->index(['is_active', 'sort_order']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('store_products');
    }
};
