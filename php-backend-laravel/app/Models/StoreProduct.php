<?php

namespace App\Models;

use Illuminate\Database\Eloquent\Builder;
use Illuminate\Database\Eloquent\Model;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\Storage;

/**
 * A product in the app's Store tab. Tapping Buy opens the product on Amazon with Haraan's
 * Associates tag ({@see self::amazonTag()}), so qualifying purchases earn a commission.
 *
 * @property int $id
 * @property string $title
 * @property string|null $brand
 * @property string $image
 * @property string $product_url
 * @property string $source
 * @property string $sport
 * @property string $category
 * @property string|null $badge
 * @property bool $is_active
 * @property int $sort_order
 */
class StoreProduct extends Model
{
    public const API_CACHE_KEY = 'api.store.products';

    public const TAG_SETTING = 'store.amazon_tag';

    public const DEFAULT_TAG = 'haraan-21';

    /** Category keys → labels. The app keys its tiles on these. */
    public const CATEGORIES = [
        'bats' => 'Bats',
        'balls' => 'Balls',
        'shoes' => 'Shoes',
        'jerseys' => 'Jerseys & kits',
        'protection' => 'Protection',
        'rackets' => 'Rackets',
        'training' => 'Training',
        'bags' => 'Bags',
    ];

    /** Sport keys (same as the app's sport filter) → labels. */
    public const SPORTS = [
        'any' => 'Any sport',
        'cricket' => 'Cricket',
        'football' => 'Football',
        'badminton' => 'Badminton',
        'tennis' => 'Tennis',
        'table_tennis' => 'Table tennis',
        'basketball' => 'Basketball',
        'volleyball' => 'Volleyball',
        'kabaddi' => 'Kabaddi',
        'fitness' => 'Fitness',
    ];

    protected $fillable = [
        'title', 'brand', 'image', 'product_url', 'source', 'sport', 'category', 'badge', 'is_active', 'sort_order',
    ];

    protected $casts = [
        'is_active' => 'boolean',
        'sort_order' => 'integer',
        'price' => 'float',
        'mrp' => 'float',
        'savings_pct' => 'integer',
        'price_checked_at' => 'datetime',
    ];

    /** Amazon's rule: a shown price must be under 24 hours old. Older ones are withheld. */
    public const PRICE_MAX_AGE_HOURS = 24;

    protected static function booted(): void
    {
        // The app reads a cached list; any edit in /control must show up at once.
        static::saved(fn () => Cache::forget(self::API_CACHE_KEY));
        static::deleted(fn () => Cache::forget(self::API_CACHE_KEY));
    }

    public function scopeLive(Builder $q): Builder
    {
        return $q->where('is_active', true)->orderBy('sort_order')->orderBy('id');
    }

    /** The Associates ID every Amazon Buy link carries, editable in /control. */
    public static function amazonTag(): string
    {
        $tag = trim((string) AppSetting::get(self::TAG_SETTING, self::DEFAULT_TAG));

        return $tag !== '' ? $tag : self::DEFAULT_TAG;
    }

    /** The Amazon product ID (ASIN) in the link, or null when there isn't one. */
    public function asin(): ?string
    {
        return preg_match('~/(?:dp|gp/product)/([A-Z0-9]{10})~i', (string) $this->product_url, $m)
            ? strtoupper($m[1])
            : null;
    }

    /** True when the stored price came from Amazon recently enough to show. */
    public function hasFreshPrice(): bool
    {
        return $this->price !== null
            && $this->price_checked_at !== null
            && $this->price_checked_at->gt(now()->subHours(self::PRICE_MAX_AGE_HOURS));
    }

    public function imageUrl(): string
    {
        return str_starts_with($this->image, 'http')
            ? $this->image
            : Storage::disk('public')->url($this->image);
    }

    /**
     * The link Buy opens. Amazon links are normalised to the clean /dp/<ASIN> form (dropping
     * tracking junk copied from the browser) and carry Haraan's tag; anything else is
     * returned as pasted.
     */
    public function buyUrl(?string $tag = null): string
    {
        $url = trim($this->product_url);
        $host = strtolower((string) parse_url($url, PHP_URL_HOST));

        if (! str_contains($host, 'amazon.')) {
            return $url;
        }

        $tag ??= self::amazonTag();

        if (preg_match('~/(?:dp|gp/product)/([A-Z0-9]{10})~i', $url, $m)) {
            return 'https://' . $host . '/dp/' . strtoupper($m[1]) . '?tag=' . rawurlencode($tag);
        }

        // No ASIN found: keep the link, swap in our tag.
        $parts = parse_url($url);
        parse_str($parts['query'] ?? '', $query);
        $query['tag'] = $tag;

        return ($parts['scheme'] ?? 'https') . '://' . $host . ($parts['path'] ?? '/') . '?' . http_build_query($query);
    }

    /** @return array<string, mixed> */
    public function toApi(string $tag): array
    {
        $fresh = $this->hasFreshPrice();

        return [
            'id' => $this->id,
            'title' => $this->title,
            'brand' => $this->brand,
            'image' => $this->imageUrl(),
            'sport' => $this->sport,
            'category' => $this->category,
            'badge' => $this->badge,
            'source' => $this->source,
            'buyUrl' => $this->buyUrl($tag),
            // Live Amazon price (Creators API), only while fresh; null = "See price on Amazon".
            'price' => $fresh ? $this->price : null,
            'mrp' => $fresh ? $this->mrp : null,
            'savingsPct' => $fresh ? $this->savings_pct : null,
            'currency' => $fresh ? ($this->currency ?: 'INR') : null,
            'availability' => $fresh ? $this->availability : null,
            'priceCheckedAt' => $fresh ? $this->price_checked_at->toIso8601String() : null,
        ];
    }
}
