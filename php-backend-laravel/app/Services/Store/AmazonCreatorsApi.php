<?php

namespace App\Services\Store;

use App\Models\AppSetting;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\Crypt;
use Illuminate\Support\Facades\Http;
use RuntimeException;

/**
 * Amazon Creators API client (the successor to PA-API 5.0, which Amazon shut off in May 2026).
 *
 * Credentials are created in Associates Central once the account is approved for API access
 * (Amazon requires qualifying sales first) and entered in /control → Store Products →
 * "Amazon API keys". India (www.amazon.in) is served by version 3.2 (EU) credentials.
 * Docs: https://affiliate-program.amazon.com/creatorsapi/docs/en-us/get-started/using-curl
 */
class AmazonCreatorsApi
{
    public const SETTING_CLIENT_ID = 'store.creators_client_id';

    public const SETTING_CLIENT_SECRET = 'store.creators_client_secret'; // encrypted

    public const SETTING_VERSION = 'store.creators_version';

    public const MARKETPLACE = 'www.amazon.in';

    private const ENDPOINT = 'https://creatorsapi.amazon/catalog/v1/getItems';

    /** Token URL per credential version (the version follows the account's home region). */
    private const TOKEN_URLS = [
        '3.1' => 'https://api.amazon.com/auth/o2/token',
        '3.2' => 'https://api.amazon.co.uk/auth/o2/token',
        '3.3' => 'https://api.amazon.co.jp/auth/o2/token',
    ];

    public const VERSIONS = [
        '3.2' => '3.2 — EU region (India)',
        '3.1' => '3.1 — North America',
        '3.3' => '3.3 — Far East',
    ];

    private const TOKEN_CACHE_KEY = 'store.creators_token';

    public static function configured(): bool
    {
        return self::clientId() !== '' && self::clientSecret() !== '';
    }

    public static function clientId(): string
    {
        return trim((string) AppSetting::get(self::SETTING_CLIENT_ID, ''));
    }

    public static function clientSecret(): string
    {
        $stored = (string) AppSetting::get(self::SETTING_CLIENT_SECRET, '');
        if ($stored === '') {
            return '';
        }
        try {
            return Crypt::decryptString($stored);
        } catch (\Throwable) {
            return '';
        }
    }

    public static function version(): string
    {
        $v = (string) AppSetting::get(self::SETTING_VERSION, '3.2');

        return isset(self::TOKEN_URLS[$v]) ? $v : '3.2';
    }

    /** Save credentials from /control. A blank secret keeps the stored one. */
    public static function saveCredentials(string $clientId, ?string $clientSecret, string $version): void
    {
        AppSetting::set(self::SETTING_CLIENT_ID, trim($clientId), 'store');
        if ($clientSecret !== null && trim($clientSecret) !== '') {
            AppSetting::set(self::SETTING_CLIENT_SECRET, Crypt::encryptString(trim($clientSecret)), 'store');
        }
        AppSetting::set(self::SETTING_VERSION, isset(self::TOKEN_URLS[$version]) ? $version : '3.2', 'store');
        Cache::forget(self::TOKEN_CACHE_KEY);
    }

    private function token(): string
    {
        $cached = Cache::get(self::TOKEN_CACHE_KEY);
        if (is_string($cached) && $cached !== '') {
            return $cached;
        }

        $res = Http::timeout(15)->acceptJson()->asJson()->post(self::TOKEN_URLS[self::version()], [
            'grant_type' => 'client_credentials',
            'client_id' => self::clientId(),
            'client_secret' => self::clientSecret(),
            'scope' => 'creatorsapi::default',
        ]);

        $token = (string) $res->json('access_token', '');
        if (! $res->successful() || $token === '') {
            throw new RuntimeException('Amazon token request failed (HTTP ' . $res->status() . '): ' . mb_substr($res->body(), 0, 200));
        }

        // Tokens last ~1 hour; renew a few minutes early.
        Cache::put(self::TOKEN_CACHE_KEY, $token, max(60, (int) $res->json('expires_in', 3600) - 300));

        return $token;
    }

    /**
     * Current offer for each ASIN, keyed by ASIN:
     * ['price' => float|null, 'mrp' => float|null, 'savings_pct' => int|null,
     *  'currency' => string|null, 'availability' => string|null]
     * ASINs Amazon didn't return are absent. Max 10 per call (batched here).
     *
     * @param  list<string>  $asins
     * @return array<string, array<string, mixed>>
     */
    public function offers(array $asins, string $partnerTag): array
    {
        $out = [];

        foreach (array_chunk(array_values(array_unique($asins)), 10) as $batch) {
            $res = Http::timeout(20)
                ->withToken($this->token())
                ->withHeaders(['x-marketplace' => self::MARKETPLACE])
                ->acceptJson()
                ->asJson()
                ->post(self::ENDPOINT, [
                    'itemIds' => $batch,
                    'itemIdType' => 'ASIN',
                    'marketplace' => self::MARKETPLACE,
                    'partnerTag' => $partnerTag,
                    'currencyOfPreference' => 'INR',
                    'condition' => 'New',
                    'resources' => ['offersV2.listings.price', 'offersV2.listings.availability'],
                ]);

            if ($res->status() === 401) {
                Cache::forget(self::TOKEN_CACHE_KEY);
            }
            if (! $res->successful()) {
                throw new RuntimeException('Amazon getItems failed (HTTP ' . $res->status() . '): ' . mb_substr($res->body(), 0, 200));
            }

            // Results can come back in any order — match on asin.
            foreach ((array) $res->json('itemsResult.items', []) as $item) {
                $asin = strtoupper((string) ($item['asin'] ?? ''));
                if ($asin === '') {
                    continue;
                }
                $listing = $item['offersV2']['listings'][0] ?? null;
                $price = $listing['price'] ?? [];
                $out[$asin] = [
                    'price' => isset($price['money']['amount']) ? (float) $price['money']['amount'] : null,
                    'mrp' => isset($price['savingBasis']['money']['amount']) ? (float) $price['savingBasis']['money']['amount'] : null,
                    'savings_pct' => isset($price['savings']['percentage']) ? (int) $price['savings']['percentage'] : null,
                    'currency' => $price['money']['currency'] ?? null,
                    // No featured offer = Amazon shows it out of stock.
                    'availability' => $listing === null ? 'OUT_OF_STOCK' : ($listing['availability']['type'] ?? null),
                ];
            }
        }

        return $out;
    }
}
