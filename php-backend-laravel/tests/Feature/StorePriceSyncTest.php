<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\StoreProduct;
use App\Services\Store\AmazonCreatorsApi;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Carbon;
use Illuminate\Support\Facades\Http;
use Tests\TestCase;

/** store:sync-prices — live Amazon prices via the Creators API, never typed in. */
class StorePriceSyncTest extends TestCase
{
    use RefreshDatabase;

    private function product(string $asin, array $priceFields = []): StoreProduct
    {
        $p = StoreProduct::create([
            'title' => "P {$asin}", 'image' => 'https://m.media-amazon.com/images/I/x.jpg',
            'product_url' => "https://www.amazon.in/dp/{$asin}", 'category' => 'bats',
        ]);
        // Prices aren't mass-assignable (only the sync writes them), so set them directly.
        if ($priceFields !== []) {
            $p->forceFill($priceFields)->save();
        }

        return $p;
    }

    public function test_prices_cannot_be_typed_in_through_mass_assignment(): void
    {
        $p = StoreProduct::create([
            'title' => 'X', 'image' => 'https://x/y.jpg', 'product_url' => 'https://www.amazon.in/dp/B00ICCYF0E',
            'category' => 'balls', 'price' => 1,
        ]);
        $this->assertNull($p->fresh()->price);
    }

    private function fakeAmazon(): void
    {
        Http::fake([
            'api.amazon.co.uk/auth/o2/token' => Http::response(['access_token' => 'Atc|test', 'token_type' => 'bearer', 'expires_in' => 3600]),
            'creatorsapi.amazon/catalog/v1/getItems' => Http::response(['itemsResult' => ['items' => [
                // Out of order on purpose — results are matched by asin.
                ['asin' => 'B00ICCYF0E', 'offersV2' => ['listings' => [[
                    'availability' => ['type' => 'IN_STOCK'],
                    'price' => [
                        'money' => ['amount' => 499.0, 'currency' => 'INR', 'displayAmount' => '₹499.00'],
                        'savingBasis' => ['money' => ['amount' => 799.0, 'currency' => 'INR'], 'savingBasisType' => 'LIST_PRICE'],
                        'savings' => ['money' => ['amount' => 300.0], 'percentage' => 38],
                    ],
                ]]]],
                ['asin' => 'B081VFK52B', 'offersV2' => ['listings' => []]],
            ]]]),
        ]);
    }

    public function test_without_keys_the_sync_does_nothing_and_no_price_shows(): void
    {
        Http::fake();
        $this->product('B00ICCYF0E');

        $this->artisan('store:sync-prices')->assertSuccessful();

        Http::assertNothingSent();
        $this->getJson('/api/store/products')->assertJsonPath('products.0.price', null);
    }

    public function test_sync_stores_amazon_prices_and_the_api_shows_them(): void
    {
        AmazonCreatorsApi::saveCredentials('amzn1.client.x', 'secret', '3.2');
        $this->fakeAmazon();
        $football = $this->product('B00ICCYF0E');
        $bat = $this->product('B081VFK52B');
        $gone = $this->product('B0000000ZZ');

        $this->artisan('store:sync-prices')->assertSuccessful();

        Http::assertSent(fn ($req) => str_contains($req->url(), 'getItems')
            && $req->header('x-marketplace')[0] === 'www.amazon.in'
            && $req['partnerTag'] === 'haraan-21'
            && in_array('offersV2.listings.price', $req['resources'], true)
            && $req->header('Authorization')[0] === 'Bearer Atc|test');

        $football->refresh();
        $this->assertSame(499.0, $football->price);
        $this->assertSame(799.0, $football->mrp);
        $this->assertSame(38, $football->savings_pct);
        $this->assertSame('IN_STOCK', $football->availability);

        // No featured offer → out of stock, no price.
        $this->assertSame('OUT_OF_STOCK', $bat->fresh()->availability);
        $this->assertNull($bat->fresh()->price);
        $this->assertSame('Not returned by Amazon', $gone->fresh()->price_error);

        $res = $this->getJson('/api/store/products')->assertOk();
        $row = collect($res->json('products'))->firstWhere('title', 'P B00ICCYF0E');
        $this->assertEquals(499, $row['price']);
        $this->assertEquals(799, $row['mrp']);
        $this->assertSame(38, $row['savingsPct']);
        $this->assertSame('INR', $row['currency']);
        $this->assertNotNull($row['priceCheckedAt']);
    }

    public function test_a_price_older_than_24_hours_is_not_shown(): void
    {
        $this->product('B00ICCYF0E', ['price' => 499, 'price_checked_at' => Carbon::now()->subHours(25)]);
        $this->product('B081VFK52B', ['price' => 999, 'price_checked_at' => Carbon::now()->subHours(23)]);
        $this->getJson('/api/store/products')
            ->assertJsonPath('products.1.price', 999)
            ->assertJsonPath('products.0.price', null)
            ->assertJsonPath('products.0.priceCheckedAt', null);
    }

    public function test_a_failed_call_keeps_the_last_prices(): void
    {
        AmazonCreatorsApi::saveCredentials('amzn1.client.x', 'secret', '3.2');
        Http::fake([
            'api.amazon.co.uk/auth/o2/token' => Http::response(['access_token' => 'Atc|test', 'expires_in' => 3600]),
            'creatorsapi.amazon/*' => Http::response(['errors' => [['code' => 'TooManyRequests']]], 429),
        ]);
        $p = $this->product('B00ICCYF0E', ['price' => 450, 'price_checked_at' => now()->subHour()]);

        $this->artisan('store:sync-prices')->assertFailed();

        $this->assertSame(450.0, $p->fresh()->price);
    }

    public function test_the_secret_is_stored_encrypted(): void
    {
        AmazonCreatorsApi::saveCredentials('id', 'super-secret', '3.2');

        $this->assertStringNotContainsString('super-secret', (string) \App\Models\AppSetting::get(AmazonCreatorsApi::SETTING_CLIENT_SECRET));
        $this->assertSame('super-secret', AmazonCreatorsApi::clientSecret());
    }
}
