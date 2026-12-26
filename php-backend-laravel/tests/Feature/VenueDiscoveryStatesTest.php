<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\VenueCandidate;
use App\Services\VenueDiscovery\DiscoverySettings;
use App\Services\VenueDiscovery\VenueDiscovery;
use App\Support\CityVenueGuide;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Http;
use Tests\TestCase;

/** Venue discovery across more than one state, and the photos a venue needs to be listed. */
class VenueDiscoveryStatesTest extends TestCase
{
    use RefreshDatabase;

    private function candidate(array $extra = []): VenueCandidate
    {
        static $n = 0;
        $n++;

        return VenueCandidate::query()->create($extra + [
            'place_id' => 'p' . $n, 'name' => 'Smash Arena ' . $n, 'address' => 'Road 1, Hyderabad', 'city' => 'Hyderabad',
            'state' => 'Telangana', 'latitude' => 17.44, 'longitude' => 78.38, 'sports' => ['Badminton'], 'status' => VenueCandidate::STATUS_NEW,
        ]);
    }

    public function test_each_city_belongs_to_its_own_state(): void
    {
        $this->assertSame('Telangana', DiscoverySettings::stateOf('hyderabad'));
        $this->assertSame('Andhra Pradesh', DiscoverySettings::stateOf('Vijayawada'));
        $this->assertNull(DiscoverySettings::configuredStateOf('Mumbai'));
        $this->assertSame(['andhra-pradesh' => 'Andhra Pradesh', 'telangana' => 'Telangana', 'karnataka' => 'Karnataka', 'tamil-nadu' => 'Tamil Nadu', 'kerala' => 'Kerala'], CityVenueGuide::stateHubs());
        $this->assertStringEndsWith('/venues/telangana', CityVenueGuide::stateLink('Hyderabad')['url']);
    }

    protected function setUp(): void
    {
        parent::setUp();
        \Illuminate\Support\Facades\Http::preventStrayRequests();
    }

    public function test_both_state_pages_open_and_show_only_their_own_cities(): void
    {
        foreach (range(1, 3) as $_) {
            $this->candidate()->approve();
        }
        $this->get('/venues/telangana')->assertOk()->assertSee('Hyderabad')->assertSee('Telangana');
        $this->get('/venues/andhra-pradesh')->assertOk()->assertDontSee('/venues/hyderabad"', false);
        $this->get('/venues/hyderabad')->assertOk()->assertSee('/venues/telangana', false);
    }

    public function test_a_venue_without_photos_cannot_be_listed(): void
    {
        $this->assertFalse($this->candidate(['photo_count' => 0])->hasEnoughPhotos());
        $this->assertTrue($this->candidate(['photo_count' => 1])->hasEnoughPhotos());
        $this->assertTrue($this->candidate(['photo_count' => null])->hasEnoughPhotos());
    }

    public function test_a_search_keeps_the_right_state_and_counts_photos(): void
    {
        config(['services.google_maps.server_key' => 'k']);
        $place = fn (string $id, string $name, string $state, int $photos): array => [
            'id' => $id, 'displayName' => ['text' => $name], 'formattedAddress' => 'x', 'location' => ['latitude' => 17.24, 'longitude' => 80.15],
            'types' => ['sports_complex'], 'nationalPhoneNumber' => '1', 'photos' => array_fill(0, $photos, ['name' => 'n']),
            'addressComponents' => [
                ['longText' => $state, 'types' => ['administrative_area_level_1']],
                ['longText' => 'Khammam', 'types' => ['locality']],
            ],
        ];
        Http::fake(['places.googleapis.com/*' => Http::response(['places' => [
            $place('a', 'Kings Box Cricket', 'Telangana', 4), $place('b', 'Royal Turf', 'Andhra Pradesh', 2), $place('c', 'Falcon Turf', 'Telangana', 0),
        ]])]);

        app(VenueDiscovery::class)->harvest('Khammam');

        $this->assertSame(['a' => 4, 'c' => 0], VenueCandidate::query()->orderBy('place_id')->pluck('photo_count', 'place_id')->all());
        Http::assertSent(fn ($r) => str_ends_with((string) $r['textQuery'], 'in Khammam, Telangana'));
    }

    public function test_a_place_near_a_city_in_the_next_state_is_not_moved_there(): void
    {
        foreach (range(1, 3) as $_) {
            $this->candidate(['city' => 'Kurnool', 'state' => 'Andhra Pradesh', 'latitude' => 15.83, 'longitude' => 78.04]);
        }
        $row = $this->candidate(['city' => 'Alampur', 'latitude' => 15.88, 'longitude' => 78.13]);

        app(VenueDiscovery::class)->tidyCities();

        $this->assertSame('Alampur', $row->fresh()->city);
    }

    public function test_kerala_is_found_under_the_name_google_uses(): void
    {
        config(['services.google_maps.server_key' => 'k']);
        Http::fake(['places.googleapis.com/*' => Http::response(['places' => [[
            'id' => 'kl', 'displayName' => ['text' => 'Feather Badminton Club'], 'formattedAddress' => 'x', 'location' => ['latitude' => 8.52, 'longitude' => 76.93],
            'types' => ['sports_complex'], 'nationalPhoneNumber' => '1', 'addressComponents' => [
                ['longText' => 'Keralam', 'types' => ['administrative_area_level_1']], ['longText' => 'Kollam', 'types' => ['locality']],
            ],
        ]]])]);

        app(VenueDiscovery::class)->harvest('Kollam');

        $this->assertSame('Kerala', VenueCandidate::query()->where('place_id', 'kl')->value('state'));
    }

    public function test_a_city_playo_does_not_cover_lists_only_strong_google_venues(): void
    {
        $base = ['city' => 'Mysuru', 'state' => 'Karnataka', 'phone' => '1', 'photo_count' => 6, 'crosscheck_status' => VenueCandidate::CHECK_UNCHECKED];
        $good = $this->candidate(['name' => 'Falcon Badminton Arena'] + $base);
        $this->candidate(['name' => 'Eagle Badminton Arena', 'photo_count' => 4] + $base);
        $this->candidate(['name' => 'Kite Badminton Arena', 'phone' => null] + $base);
        $this->candidate(['name' => 'Sparrow Sports Arena'] + $base);
        $this->candidate(['name' => 'Government College Cricket Ground'] + $base);

        $this->assertSame([$good->id], app(VenueDiscovery::class)->readyToList('Mysuru')->pluck('id')->all());

        $onPlayo = $this->candidate(['name' => 'Zeal Sports Arena', 'crosscheck_status' => VenueCandidate::CHECK_MATCHED, 'crosscheck_source' => 'playo-pin', 'crosscheck_url' => 'u', 'crosscheck_name' => 'Zeal Sports Arena'] + $base);
        $this->assertSame([$onPlayo->id], app(VenueDiscovery::class)->readyToList('Mysuru')->pluck('id')->all());
        $this->assertSame([$good->id, $onPlayo->id], app(VenueDiscovery::class)->readyToList('Mysuru', true)->pluck('id')->all());
    }

    public function test_a_renamed_city_opens_under_both_names(): void
    {
        $this->candidate(['name' => 'Falcon Turf', 'city' => 'Bengaluru', 'state' => 'Karnataka'])->approve();
        foreach (['bengaluru', 'bangalore'] as $slug) {
            $this->get('/venues/' . $slug)->assertOk()->assertSee('Falcon Turf')->assertSee('/venues/bengaluru"', false);
        }
    }

    public function test_names_are_cleaned_for_the_page(): void
    {
        $this->assertSame('NEX Arena', VenueDiscovery::cleanName('NEX ARENA నెక్స్'));
        $this->assertSame("Titan's Turf", VenueDiscovery::cleanName("TITAN'S TURF"));
        $this->assertSame('KLV Badminton', VenueDiscovery::cleanName('KLV BADMINTON!!'));
    }

    public function test_a_match_is_proved_by_the_pin_and_brings_the_sports(): void
    {
        Http::fake([
            'playo.co/sitemaps/*' => Http::response('<urlset><url><loc>https://playo.co/venues/Uppal/gamepoint-uppal-hyderabad</loc></url><url><loc>https://playo.co/venues/Nizampet/gamepoint-nizampet-hyderabad</loc></url></urlset>'),
            'playo.co/venues/Uppal/*' => Http::response($this->playoPage(17.40, 78.56, ['Badminton', 'Snooker'])),
            'playo.co/venues/Nizampet/*' => Http::response($this->playoPage(17.51, 78.38, ['Box Cricket', 'Badminton'])),
        ]);
        $all = ['crosscheck_status' => VenueCandidate::CHECK_MATCHED, 'crosscheck_url' => 'https://playo.co/venues/Uppal/gamepoint-uppal-hyderabad',
            'crosscheck_name' => 'Gamepoint', 'phone' => '1', 'photo_count' => 5, 'sports' => []];
        $right = $this->candidate(['name' => 'Gamepoint Nizampet', 'latitude' => 17.511, 'longitude' => 78.381] + $all);
        $far = $this->candidate(['name' => 'Gamepoint Kukatpally', 'latitude' => 17.20, 'longitude' => 78.10] + $all);
        $noPhotos = $this->candidate(['name' => 'Gamepoint Uppal', 'latitude' => 17.40, 'longitude' => 78.56, 'photo_count' => 0] + $all);

        $stats = app(VenueDiscovery::class)->confirmMatches('Hyderabad');

        $this->assertSame(['confirmed' => 2, 'dropped' => 1, 'unread' => 0], $stats);
        $this->assertStringContainsString('nizampet', (string) $right->fresh()->crosscheck_url);
        $this->assertEqualsCanonicalizing(['Cricket', 'Badminton'], $right->fresh()->sports);
        $this->assertSame(VenueCandidate::CHECK_UNMATCHED, $far->fresh()->crosscheck_status);
        $this->assertSame([$right->id], app(VenueDiscovery::class)->readyToList('Hyderabad')->pluck('id')->all(), 'no photos, no page');
        $this->assertNotNull($noPhotos->fresh());
    }

    /** @param list<string> $sports */
    private function playoPage(float $lat, float $lng, array $sports): string
    {
        return '<script id="__NEXT_DATA__" type="application/json">' . json_encode(['props' => ['pageProps' => ['venueDetails' => ['venueInfo' => [
            'lat' => $lat, 'lng' => $lng, 'sportNames' => $sports,
        ]]]]]) . '</script>';
    }
}
