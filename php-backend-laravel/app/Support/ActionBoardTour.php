<?php

declare(strict_types=1);

namespace App\Support;

use App\Models\AppSetting;

/**
 * /control → Platform → ActionBoard tour: the one-time spotlight walkthrough a player gets on
 * first opening the ActionBoard after installing the app. Stored in the `actionboard_tour`
 * group of app_settings (keys prefixed `abtour_`: app_settings keys are global) and sent in GET /api/config → "actionboard_tour".
 *
 * The steps play by themselves and loop; it keeps coming back on every ActionBoard visit until
 * the player taps "Okay, Got It!". The app then keeps the version it showed; raising `version` ("Show it again on every phone")
 * brings the tour back once for everyone. Without a server answer the app runs its built-in
 * copy, which matches the defaults here.
 */
final class ActionBoardTour
{
    public const GROUP = 'actionboard_tour';

    /** Step keys the app knows how to light, in the default order, with the built-in words. */
    public const STEPS = [
        'create' => ['label' => 'Create match button', 'title' => 'Start your own match here and score it ball by ball'],
        'boards' => ['label' => 'Board strip (Live / Finished / Scheduled / District / State)', 'title' => 'Live matches, results and the district rankings, all up here'],
        'sports' => ['label' => 'Sport filter chips', 'title' => 'Pick a sport to see only its matches'],
        'search' => ['label' => 'Search players field', 'title' => 'Find players near you and follow them'],
        'nav' => ['label' => 'Bottom bar (Home, Chat, Alerts, Player)', 'title' => 'Your feed, chats, alerts and profile are down here'],
    ];

    public const DEFAULT_BUTTON = 'Okay, Got It!';

    /** Seconds each step stays up before the tour moves on by itself (it loops until the tap). */
    public const DEFAULT_SECONDS = 3;

    public const SECONDS_MIN = 2;

    public const SECONDS_MAX = 15;

    public const TITLE_MAX = 80;

    public const BUTTON_MAX = 24;

    /** Current settings, defaults filled in. */
    public static function settings(): array
    {
        $raw = AppSetting::group(self::GROUP);

        $steps = [];
        foreach (self::STEPS as $key => $def) {
            $title = trim((string) ($raw["abtour_step_{$key}_title"] ?? ''));
            $steps[] = [
                'key' => $key,
                'on' => ($raw["abtour_step_{$key}_on"] ?? '1') !== '0',
                'title' => $title === '' ? $def['title'] : mb_substr($title, 0, self::TITLE_MAX),
            ];
        }

        $button = trim((string) ($raw['abtour_button'] ?? ''));

        return [
            'enabled' => ($raw['abtour_enabled'] ?? '1') !== '0',
            'version' => max(1, (int) ($raw['abtour_version'] ?? 1)),
            'button' => $button === '' ? self::DEFAULT_BUTTON : mb_substr($button, 0, self::BUTTON_MAX),
            'seconds' => self::seconds($raw['abtour_seconds'] ?? null),
            'steps' => $steps,
        ];
    }

    /** The /api/config payload: only the steps that are switched on, in order. */
    public static function appConfig(): array
    {
        $s = self::settings();

        return [
            'enabled' => $s['enabled'],
            'version' => $s['version'],
            'button' => $s['button'],
            'seconds' => $s['seconds'],
            'steps' => array_values(array_map(
                fn (array $step): array => ['key' => $step['key'], 'title' => $step['title']],
                array_filter($s['steps'], fn (array $step): bool => $step['on']),
            )),
        ];
    }

    /**
     * Saves the /control form. Blank words go back to the default. [$showAgain] raises the
     * version so every phone shows the tour once more.
     *
     * @param  array<string, array{on?: bool, title?: ?string}>  $steps
     */
    public static function save(bool $enabled, ?string $button, int|float|string|null $seconds, array $steps, bool $showAgain = false): void
    {
        AppSetting::set('abtour_enabled', $enabled ? '1' : '0', self::GROUP);
        AppSetting::set('abtour_button', self::clean($button, self::BUTTON_MAX), self::GROUP);
        AppSetting::set('abtour_seconds', (string) self::seconds($seconds), self::GROUP);
        foreach (array_keys(self::STEPS) as $key) {
            AppSetting::set("abtour_step_{$key}_on", ($steps[$key]['on'] ?? true) ? '1' : '0', self::GROUP);
            AppSetting::set("abtour_step_{$key}_title", self::clean($steps[$key]['title'] ?? null, self::TITLE_MAX), self::GROUP);
        }
        if ($showAgain) {
            AppSetting::set('abtour_version', (string) (self::settings()['version'] + 1), self::GROUP);
        }
    }

    private static function seconds(int|float|string|null $value): int
    {
        $n = (int) ($value ?? 0);

        return $n <= 0 ? self::DEFAULT_SECONDS : max(self::SECONDS_MIN, min(self::SECONDS_MAX, $n));
    }

    private static function clean(?string $value, int $max): ?string
    {
        $value = trim((string) $value);

        return $value === '' ? null : mb_substr($value, 0, $max);
    }
}
