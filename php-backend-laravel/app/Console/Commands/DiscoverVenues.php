<?php

declare(strict_types=1);

namespace App\Console\Commands;

use App\Services\VenueDiscovery\DiscoverySettings;
use App\Services\VenueDiscovery\VenueDiscovery;
use Illuminate\Console\Command;
use Throwable;

/**
 * Finds sports venues on Google for the cities in /control → Venue discovery and files
 * them for review in Venues → Discovery. Nothing goes on the website until approved.
 *
 *   php artisan venues:discover --city=Vijayawada
 *   php artisan venues:discover --all
 *   php artisan venues:discover --city=Guntur --check-only
 *   php artisan venues:discover --city=Hyderabad --list-ready --dry-run
 */
class DiscoverVenues extends Command
{
    protected $signature = 'venues:discover
        {--city=* : City to search (repeatable)}
        {--all : Every city in the discovery settings}
        {--check-only : Skip Google; only re-run the Playo check}
        {--no-check : Skip the Playo check}
        {--confirm : Prove the Playo matches by their map pins, and read their sports}
        {--list-ready : List the found venues that are also on Playo and have photos, a phone, a pin and a sport}
        {--google-too : With --list-ready, also list strong Google venues in a city where Playo has only a few}
        {--skip=* : With --list-ready, candidate ids to leave in the review queue}
        {--dry-run : With --list-ready, only show them}
        {--fill-hours : Only fill opening hours from Google for listed venues that have none}';

    protected $description = 'Find sports venues on Google, cross-check them with Playo, and queue them for review';

    public function handle(VenueDiscovery $discovery): int
    {
        if ($this->option('fill-hours')) {
            $filled = 0;
            $venues = \App\Models\Venue::listed()->whereNull('hours_json')->get();
            foreach ($venues as $venue) {
                $filled += $discovery->fillHours($venue) ? 1 : 0;
            }
            $this->info("Opening hours filled for {$filled} of {$venues->count()} listed venues (the rest have none on Google).");

            return self::SUCCESS;
        }

        $cities = $this->option('all') ? DiscoverySettings::cities() : array_filter(array_map('trim', (array) $this->option('city')));
        if ($cities === []) {
            $this->error('Name a city with --city=… or pass --all.');

            return self::FAILURE;
        }

        if ($this->option('confirm')) {
            foreach ($cities as $city) {
                $c = $discovery->confirmMatches($city);
                $this->info("{$city}: {$c['confirmed']} confirmed by map pin, {$c['dropped']} were a different place, {$c['unread']} could not be read.");
            }

            return self::SUCCESS;
        }

        if ($this->option('list-ready')) {
            foreach ($cities as $city) {
                $ready = $discovery->readyToList($city, (bool) $this->option('google-too'))->whereNotIn('id', array_map('intval', (array) $this->option('skip')));
                foreach ($ready as $candidate) {
                    $this->option('dry-run')
                        ? $this->line("{$candidate->id}\t{$candidate->name}\t{$candidate->area}\t" . implode(', ', (array) $candidate->sports) . "\t{$candidate->photo_count}\t{$candidate->crosscheck_name}")
                        : $candidate->approve();
                }
                $this->info("{$city}: {$ready->count()} " . ($this->option('dry-run') ? 'ready to list.' : 'listed.'));
            }

            return self::SUCCESS;
        }

        $failed = false;
        foreach ($cities as $city) {
            try {
                if (! $this->option('check-only')) {
                    $s = $discovery->harvest($city);
                    $this->info("{$city}: {$s['searches']} Google searches, {$s['seen']} places seen — {$s['added']} new, {$s['updated']} already queued, {$s['duplicates']} already on Haraan, {$s['skipped']} not a venue.");
                }
                if (! $this->option('no-check') && VenueDiscovery::crossCheckEnabled()) {
                    $c = $discovery->crossCheck($city);
                    $this->line($c['playo'] === 0
                        ? "{$city}: Playo lists nothing here (or could not be read) — left unchecked."
                        : "{$city}: {$c['matched']} of {$c['checked']} also on Playo ({$c['playo']} Playo listings read).");
                }
            } catch (Throwable $e) {
                $failed = true;
                $this->error("{$city}: " . $e->getMessage());
            }
        }

        return $failed ? self::FAILURE : self::SUCCESS;
    }
}
