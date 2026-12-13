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
 * a ticket security-printed on white: guilloche rosette, blue H seal), turf (Pulse — a
 * night pitch under its towers), and trio (all three: one line of light draws a cricket
 * ball, flows into a ticket, then a pitch, and becomes the H).
 * App builds older than trio ignore it: as the mode they fall back to taking turns, and
 * in the rotation they skip it.
 */
final class LaunchSplash
{
    public const GROUP = 'splash';

    public const FILMS = [
        'ball' => 'ActionBoard — cricket ball under a floodlight',
        'ticket' => 'Events — ticket printed on white',
        'turf' => 'Pulse — turf under floodlights',
        'trio' => 'All three — one line of light draws a ball, a ticket, a pitch, then the H',
    ];

    /** What takes turns until /control says otherwise. */
    public const DEFAULT_FILMS = ['ball', 'ticket', 'turf'];

    public const MODES = [
        'rotate' => 'Take turns (one film per launch)',
        'ball' => 'Always ActionBoard (ball)',
        'ticket' => 'Always Events (ticket)',
        'turf' => 'Always Pulse (turf)',
        'trio' => 'Always all three in one film',
        'off' => 'Off — open straight into the app',
    ];

    public const DEFAULT_LINES = [
        'ball' => 'PLAY  ·  WATCH  ·  GO OUT',
        'ticket' => 'GET IN  ·  GO OUT  ·  LIVE IT',
        'turf' => 'FIND  ·  BOOK  ·  PLAY',
        'trio' => 'PLAY  ·  BOOK  ·  GET IN',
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
            array_map('trim', explode(',', (string) ($raw['splash_films'] ?? implode(',', self::DEFAULT_FILMS)))),
            fn (string $f): bool => array_key_exists($f, self::FILMS),
        ));
        if ($films === []) {
            $films = self::DEFAULT_FILMS;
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
        AppSetting::set('splash_films', implode(',', $films === [] ? self::DEFAULT_FILMS : $films), self::GROUP);
        foreach (array_keys(self::DEFAULT_LINES) as $film) {
            $line = trim((string) ($lines[$film] ?? ''));
            AppSetting::set("splash_line_{$film}", $line === '' ? null : mb_substr($line, 0, self::LINE_MAX), self::GROUP);
        }
    }
}
