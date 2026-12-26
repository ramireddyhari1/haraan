<?php

declare(strict_types=1);

namespace App\Services\VenueDiscovery;

use App\Support\PlatformRules;

/** The `venue_discovery` rules from /control, parsed once into the shapes the services use. */
final class DiscoverySettings
{
    /** Every city searched, in every state. @return list<string> */
    public static function cities(): array
    {
        return array_values(array_unique(array_merge(...array_values(self::states()) ?: [[]])));
    }

    /**
     * State name => its cities, the main state first.
     *
     * @return array<string, list<string>>
     */
    public static function states(): array
    {
        $states = [];
        $main = trim(PlatformRules::string('venue_discovery.state'));
        $states[$main] = self::names(PlatformRules::string('venue_discovery.cities'));
        foreach (self::lines('venue_discovery.more_states') as $state => $cities) {
            $states[$state] = array_values(array_unique(array_merge($states[$state] ?? [], $cities)));
        }

        return $states;
    }

    /** The state a city is searched in; the main one for a city nobody configured. */
    public static function stateOf(string $city): string
    {
        return self::configuredStateOf($city) ?? trim(PlatformRules::string('venue_discovery.state'));
    }

    /** The state a configured city belongs to, or null when the city isn't configured. */
    public static function configuredStateOf(string $city): ?string
    {
        foreach (self::states() as $state => $cities) {
            foreach ($cities as $c) {
                if ($state !== '' && strcasecmp($c, trim($city)) === 0) {
                    return $state;
                }
            }
        }

        return null;
    }

    /** Areas of a big city that get their own searches. @return list<string> */
    public static function areas(string $city): array
    {
        foreach (self::lines('venue_discovery.areas') as $name => $areas) {
            if (strcasecmp($name, trim($city)) === 0) {
                return $areas;
            }
        }

        return [];
    }

    /** The name we file a city's venues under, from any spelling: "bangalore" => "Bengaluru". */
    public static function cityNamed(string $spelling): ?string
    {
        $slug = \Illuminate\Support\Str::slug($spelling);
        foreach (self::states() as $cities) {
            foreach ($cities as $city) {
                if ($slug !== '' && in_array($slug, array_merge([\Illuminate\Support\Str::slug($city)], PlayoDirectory::slugsFor($city)), true)) {
                    return $city;
                }
            }
        }

        return null;
    }

    /** Photos a venue needs in a city Playo has nothing for; 0 keeps such cities out. */
    public static function googleOnlyPhotos(): int
    {
        return max(0, PlatformRules::int('venue_discovery.google_only_photos'));
    }

    public static function minPhotos(): int
    {
        return max(0, PlatformRules::int('venue_discovery.min_photos'));
    }

    /** The most Google searches one city can take. */
    public static function searchesFor(string $city): int
    {
        return (count(self::terms()) + count(self::areas($city)) * count(self::areaTerms())) * self::pages();
    }

    /** "Name: a, b" lines as name => [a, b]. @return array<string, list<string>> */
    private static function lines(string $rule): array
    {
        $out = [];
        foreach (preg_split('/\R/', PlatformRules::string($rule)) ?: [] as $line) {
            [$name, $list] = array_pad(explode(':', $line, 2), 2, '');
            if (trim($name) !== '' && self::names($list) !== []) {
                $out[trim($name)] = self::names($list);
            }
        }

        return $out;
    }

    /** @return list<string> */
    private static function names(string $commaSeparated): array
    {
        return array_values(array_unique(array_filter(array_map('trim', explode(',', $commaSeparated)))));
    }

    /**
     * Search lines as [sport|null, phrase].
     *
     * @return list<array{sport:?string, phrase:string}>
     */
    public static function terms(): array
    {
        return self::parseTerms(PlatformRules::string('venue_discovery.terms'));
    }

    /** The shorter list used for each area of a big city. @return list<array{sport:?string, phrase:string}> */
    public static function areaTerms(): array
    {
        return self::parseTerms(PlatformRules::string('venue_discovery.area_terms'));
    }

    /** @return list<array{sport:?string, phrase:string}> */
    private static function parseTerms(string $text): array
    {
        $terms = [];
        foreach (preg_split('/\R/', $text) ?: [] as $line) {
            if (trim($line) === '') {
                continue;
            }
            $parts = array_map('trim', explode('|', $line, 2));
            $phrase = $parts[1] ?? $parts[0];
            $sport = isset($parts[1]) && $parts[0] !== '' ? ucfirst(strtolower($parts[0])) : null;
            if ($phrase !== '') {
                $terms[] = ['sport' => $sport, 'phrase' => $phrase];
            }
        }

        return $terms;
    }

    public static function pages(): int
    {
        return max(1, min(3, PlatformRules::int('venue_discovery.pages')));
    }

    public static function publicPages(): bool
    {
        return PlatformRules::bool('venue_discovery.public_pages');
    }
}
