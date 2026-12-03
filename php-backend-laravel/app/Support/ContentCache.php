<?php

declare(strict_types=1);

namespace App\Support;

use Closure;
use Illuminate\Support\Facades\Cache;
use Throwable;

/**
 * Short-lived caches for the screens every phone polls (/api/config, /api/events), so
 * a few hundred open apps don't each rebuild the same answer.
 *
 * Each content domain ("config", "events", …) has a generation number. Every cached
 * value's key carries it, and a save in that domain bumps it (BroadcastsContentChanges
 * does this before it tells the apps to refetch), so an edit in /control is never
 * served stale — the refetch it triggers misses the cache and rebuilds. The TTL only
 * bounds staleness for changes that don't go through a model save (a booking taking
 * the last seat, an event passing its end time).
 */
final class ContentCache
{
    /** @template T  @param Closure(): T $build  @return T */
    public static function remember(string $domain, string $key, int $seconds, Closure $build): mixed
    {
        try {
            return Cache::remember(self::key($domain, $key), $seconds, $build);
        } catch (Throwable) {
            return $build(); // cache store down: serve uncached rather than fail the screen
        }
    }

    /** Drop everything cached for [$domain] (its next read rebuilds). */
    public static function bump(string $domain): void
    {
        try {
            Cache::increment(self::generationKey($domain));
        } catch (Throwable) {
            // Best-effort, like the broadcast it precedes; the TTL still bounds staleness.
        }
    }

    private static function key(string $domain, string $key): string
    {
        return "content:{$domain}:".(int) Cache::get(self::generationKey($domain), 0).":{$key}";
    }

    private static function generationKey(string $domain): string
    {
        return "content-gen:{$domain}";
    }
}
