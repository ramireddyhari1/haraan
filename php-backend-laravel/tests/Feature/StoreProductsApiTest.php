<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\AppSetting;
use App\Models\StoreProduct;
use Database\Seeders\StoreProductSeeder;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Tests\TestCase;

/** GET /api/store/products — the app's Store tab, opening Amazon with Haraan's tag. */
class StoreProductsApiTest extends TestCase
{
    use RefreshDatabase;

    public function test_live_products_come_back_in_order_with_the_tagged_amazon_link(): void
    {
        StoreProduct::create([
            'title' => 'Second', 'image' => 'https://m.media-amazon.com/images/I/b.jpg',
            'product_url' => 'https://www.amazon.in/SG-Bat/dp/B081VFK52B/ref=sr_1_1?crid=X&keywords=bat',
            'category' => 'bats', 'sport' => 'cricket', 'sort_order' => 20,
        ]);
        StoreProduct::create([
            'title' => 'First', 'image' => 'https://m.media-amazon.com/images/I/a.jpg',
            'product_url' => 'https://www.amazon.in/dp/B00ICCYF0E', 'category' => 'balls', 'sort_order' => 10,
        ]);
        StoreProduct::create([
            'title' => 'Hidden', 'image' => 'https://x/y.jpg', 'product_url' => 'https://www.amazon.in/dp/B0000000AA',
            'category' => 'bags', 'is_active' => false,
        ]);

        $res = $this->getJson('/api/store/products')->assertOk();

        $res->assertJsonPath('disclosure', 'As an Amazon Associate, Haraan earns from qualifying purchases.');
        $res->assertJsonCount(2, 'products');
        $res->assertJsonPath('products.0.title', 'First');
        $res->assertJsonPath('products.0.buyUrl', 'https://www.amazon.in/dp/B00ICCYF0E?tag=haraan-21');
        // Junk copied from the browser is dropped; the clean /dp/ link carries the tag.
        $res->assertJsonPath('products.1.buyUrl', 'https://www.amazon.in/dp/B081VFK52B?tag=haraan-21');
        $res->assertJsonMissing(['title' => 'Hidden']);
    }

    public function test_the_tag_set_in_control_is_used_and_an_edit_shows_at_once(): void
    {
        $p = StoreProduct::create([
            'title' => 'Ball', 'image' => 'https://x/a.jpg', 'product_url' => 'https://www.amazon.in/dp/B09CV7PW14',
            'category' => 'balls',
        ]);
        $this->getJson('/api/store/products')->assertJsonPath('products.0.buyUrl', 'https://www.amazon.in/dp/B09CV7PW14?tag=haraan-21');

        AppSetting::set(StoreProduct::TAG_SETTING, 'other-21', 'store');
        $p->update(['title' => 'Ball v2']); // a save clears the cached list

        $this->getJson('/api/store/products')
            ->assertJsonPath('products.0.title', 'Ball v2')
            ->assertJsonPath('products.0.buyUrl', 'https://www.amazon.in/dp/B09CV7PW14?tag=other-21');
    }

    public function test_seeder_adds_its_products_once(): void
    {
        $this->seed(StoreProductSeeder::class);
        $this->seed(StoreProductSeeder::class);

        $this->assertSame(21, StoreProduct::count());
        $this->getJson('/api/store/products')->assertJsonCount(21, 'products');
    }
}
