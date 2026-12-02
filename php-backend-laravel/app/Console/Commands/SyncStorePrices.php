<?php

namespace App\Console\Commands;

use App\Models\StoreProduct;
use App\Services\Store\AmazonCreatorsApi;
use Illuminate\Console\Command;
use Illuminate\Support\Facades\Cache;

/**
 * Refreshes Store prices from Amazon's Creators API. Scheduled hourly; does nothing until
 * API keys are saved in /control (Amazon grants API access only after qualifying sales).
 */
class SyncStorePrices extends Command
{
    protected $signature = 'store:sync-prices';

    protected $description = 'Refresh Store product prices from Amazon (Creators API)';

    public function handle(AmazonCreatorsApi $api): int
    {
        if (! AmazonCreatorsApi::configured()) {
            $this->info('No Amazon API keys saved — prices stay off ("See price on Amazon").');

            return self::SUCCESS;
        }

        $products = StoreProduct::query()->where('is_active', true)->where('source', 'amazon')->get();
        $byAsin = $products->filter(fn (StoreProduct $p) => $p->asin() !== null)->groupBy(fn (StoreProduct $p) => $p->asin());

        if ($byAsin->isEmpty()) {
            $this->info('No Amazon products to price.');

            return self::SUCCESS;
        }

        try {
            $offers = $api->offers($byAsin->keys()->all(), StoreProduct::amazonTag());
        } catch (\Throwable $e) {
            // Keep the last good prices; they age out of the app after 24 hours on their own.
            $this->error($e->getMessage());
            report($e);

            return self::FAILURE;
        }

        $now = now();
        $priced = 0;
        foreach ($byAsin as $asin => $group) {
            foreach ($group as $p) {
                $o = $offers[$asin] ?? null;
                if ($o === null) {
                    $p->forceFill(['price_error' => 'Not returned by Amazon'])->saveQuietly();
                    continue;
                }
                $p->forceFill([
                    'price' => $o['price'],
                    'mrp' => ($o['mrp'] !== null && $o['price'] !== null && $o['mrp'] > $o['price']) ? $o['mrp'] : null,
                    'savings_pct' => $o['savings_pct'],
                    'currency' => $o['currency'],
                    'availability' => $o['availability'],
                    'price_checked_at' => $now,
                    'price_error' => null,
                ])->saveQuietly();
                $priced++;
            }
        }

        Cache::forget(StoreProduct::API_CACHE_KEY);
        $this->info("Priced {$priced} of {$products->count()} products.");

        return self::SUCCESS;
    }
}
