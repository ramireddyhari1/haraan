<?php

declare(strict_types=1);

namespace App\Support;

use App\Models\AppSetting;

/**
 * /control → Platform → Launch splash: which cinematic film the Haraan app plays on a cold
 * start, and the one line under each. Stored in the `splash` group of app_settings and sent
 * in GET /api/config → "splash". The app saves it and uses it from the NEXT launch (the
 * splash plays before any network call can finish), so a change shows one launch later.
 *
 * Films: ball (ActionBoard — the replay cricket ball under a floodlight), ticket (Events —
 * a gold-foil ticket on a stage), turf (Pulse — a night pitch under its towers).
 */
final class LaunchSplash
{
    public const GROUP = 'splash';

    public const FILMS = [
        'ball' => 'ActionBoard — cricket ball under a floodlight',
        'ticket' => 'Events — gold ticket on a stage',
        'turf' => 'Pulse — turf under floodlights',
    ];

    public const MODES = [
        'rotate' => 'Take turns (one film per launch)',
        'ball' => 'Always ActionBoard (ball)',
        'ticket' => 'Always Events (ticket)',
        'turf' => 'Always Pulse (turf)',
        'off' => 'Off — open straight into the app',
    ];

    public const DEFAULT_LINES = [
        'ball' => 'PLAY  ·  WATCH  ·  GO OUT',
        'ticket' => 'GET IN  ·  GO OUT  ·  LIVE IT',
        'turf' => 'FIND  ·  BOOK  ·  PLAY',
    ];

    public const LINE_MAX = 40;

    /** Current settings, with defaults filled in and anything invalid dropped. */
    public static function settings(): array
    {
        $raw = AppSetting::group(self::GROUP);

        $mode = $raw['splash_mode'] ?? 'rotate';
        if (! array_key_exists($mode, self::MODES)) {
            $mode = 'rotate';
        }

        $films = array_values(array_filter(
            array_map('trim', explode(',', (string) ($raw['splash_films'] ?? implode(',', array_keys(self::FILMS))))),
            fn (string $f): bool => array_key_exists($f, self::FILMS),
        ));
        if ($films === []) {
            $films = array_keys(self::FILMS);
        }

        $lines = [];
        foreach (self::DEFAULT_LINES as $film => $default) {
            $line = trim((string) ($raw["splash_line_{$film}"] ?? ''));
            $lines[$film] = $line === '' ? $default : mb_substr($line, 0, self::LINE_MAX);
        }

        return ['mode' => $mode, 'films' => $films, 'lines' => $lines];
    }

    /** The /api/config payload. */
    public static function appConfig(): array
    {
        return self::settings();
    }

    /** Saves the /control form. Unknown modes/films are dropped; blank lines go back to the default. */
    public static function save(string $mode, array $films, array $lines): void
    {
        $mode = array_key_exists($mode, self::MODES) ? $mode : 'rotate';
        $films = array_values(array_intersect(array_keys(self::FILMS), $films));

        AppSetting::set('splash_mode', $mode, self::GROUP);
        AppSetting::set('splash_films', implode(',', $films === [] ? array_keys(self::FILMS) : $films), self::GROUP);
        foreach (array_keys(self::DEFAULT_LINES) as $film) {
            $line = trim((string) ($lines[$film] ?? ''));
            AppSetting::set("splash_line_{$film}", $line === '' ? null : mb_substr($line, 0, self::LINE_MAX), self::GROUP);
        }
    }
}
