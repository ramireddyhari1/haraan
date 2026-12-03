<?php

declare(strict_types=1);

namespace App\Models\Concerns;

use App\Support\ContentCache;

/**
 * For models that feed a cached polled screen without broadcasting on their own
 * (ticket tiers on event cards, membership plans in the config banner): a save or
 * delete drops that screen's cache. The model sets `protected string $contentCacheDomain`.
 */
trait BumpsContentCache
{
    public static function bootBumpsContentCache(): void
    {
        $bump = static fn ($model) => ContentCache::bump($model->contentCacheDomain);
        static::saved($bump);
        static::deleted($bump);
    }
}
