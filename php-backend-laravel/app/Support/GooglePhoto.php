<?php

declare(strict_types=1);

namespace App\Support;

/**
 * Google account pictures come as lh3.googleusercontent.com links ending in a size, by
 * default "=s96-c": a 96px square that turns to mush on a profile header or a player card.
 * Google serves the same picture at any size, so we keep a sharper one.
 */
final class GooglePhoto
{
    /** The size we store: sharp on a big avatar and a card, still light in a list. */
    public const STORED_PX = 400;

    public static function sized(?string $url, int $px = self::STORED_PX): ?string
    {
        $url = trim((string) $url);
        if ($url === '' || ! preg_match('#^https?://[^/]*googleusercontent\.com/#i', $url)) {
            return $url === '' ? null : $url;
        }
        // "...=s96-c" (or "=s96") at the end → "=s{px}-c"; no size at all → add one.
        if (preg_match('#=s\d+(-c)?$#', $url) === 1) {
            return (string) preg_replace('#=s\d+(-c)?$#', '=s'.$px.'-c', $url);
        }

        return str_contains(basename((string) parse_url($url, PHP_URL_PATH)), '=') ? $url : $url.'=s'.$px.'-c';
    }
}
