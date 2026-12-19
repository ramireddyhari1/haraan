<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\User;
use App\Services\WeeklySpotlight;
use App\Support\JwtService;
use Carbon\Carbon;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * The Home feed's Weekly Spotlight: last full week's best performance in the viewer's area,
 * read from the real per-match stats.
 */
final class WeeklySpotlightTest extends TestCase
{
    use RefreshDatabase;

    private int $n = 0;

    protected function setUp(): void
    {
        parent::setUp();
        Cache::flush();
        // Thursday 17 Dec 2026, 12:00 IST: "last week" is Mon 7 – Sun 13 Dec.
        Carbon::setTestNow(Carbon::parse('2026-12-17 06:30:00', 'UTC'));
    }

    protected function tearDown(): void
    {
        Carbon::setTestNow();
        parent::tearDown();
    }

    private function player(string $name, array $extra = []): User
    {
        $this->n++;

        return User::create(array_merge([
            'name' => $name, 'email' => "p{$this->n}@haraan.test", 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => "HRNT{$this->n}", 'is_guest' => false,
            'district' => 'YSR Kadapa', 'state' => 'Andhra Pradesh', 'avatar' => "avatars/p{$this->n}.jpg",
        ], $extra));
    }

    private function match(string $completedUtc, array $extra = []): LiveMatch
    {
        return LiveMatch::create(array_merge([
            'title' => 'Vontimitta v Seethapuram', 'home' => 'VON', 'away' => 'SEE',
            'home_full' => 'Vontimitta', 'away_full' => 'Seethapuram', 'home_score' => 90, 'away_score' => 80,
            'status' => 'Vontimitta won by 10 runs', 'sport' => 'cricket', 'competition' => '8 Over Match',
            'district' => 'YSR Kadapa', 'state' => 'Andhra Pradesh', 'locality' => 'Siddhavattam',
            'user_id' => User::query()->value('id'), 'completed_at' => Carbon::parse($completedUtc, 'UTC'),
        ], $extra));
    }

    private function stat(LiveMatch $m, User $u, int $runs, int $balls, int $wkts = 0, string $overs = '0.0', int $conceded = 0, array $bat = []): void
    {
        DB::table('player_match_stats')->insert([
            'match_id' => $m->id, 'player_id' => $u->player_id, 'player_key' => $u->player_id, 'user_id' => $u->id,
            'player_name' => $u->name, 'runs' => $runs, 'balls' => $balls, 'wickets' => $wkts,
            'overs_bowled' => $overs, 'runs_conceded' => $conceded, 'sport' => 'cricket', 'side' => 'home',
            'played' => true, 'result' => 'win',
            'stats' => json_encode(['batting' => array_merge(['runs' => $runs, 'balls' => $balls, 'outs' => 0, 'fours' => 2, 'sixes' => 7], $bat)]),
            'created_at' => now(), 'updated_at' => now(),
        ]);
    }

    public function test_last_weeks_best_in_the_district(): void
    {
        $sai = $this->player('Sai Kumar Reddy');
        $ram = $this->player('V Rambabu');
        $far = $this->player('Far Away', ['district' => 'Guntur']);

        $week = $this->match('2026-12-13 10:00:00');
        $this->stat($week, $sai, 89, 23);
        $this->stat($week, $ram, 40, 20);
        // This week's bigger score doesn't count until next Monday.
        $this->stat($this->match('2026-12-16 10:00:00'), $ram, 120, 40);
        // Neither does a bigger score in another district.
        $this->stat($this->match('2026-12-12 10:00:00', ['district' => 'Guntur']), $far, 150, 50);

        $cards = WeeklySpotlight::for($sai, null, null);
        self::assertCount(2, $cards);
        $card = $cards[0];

        self::assertSame([1, 2], [$card['rank'], $card['of']]);
        self::assertSame('7–13 Dec', $card['week_label']);
        self::assertSame('YSR Kadapa', $card['area']);
        self::assertSame('bat', $card['kind']);
        self::assertSame('89*', $card['figure']);
        self::assertSame('(23)', $card['figure_sub']);
        self::assertSame('7 sixes · 2 fours · SR 387', $card['detail']);
        self::assertSame("Sai Kumar's 89* off 23 was the knock of the week", $card['headline']);
        self::assertSame(['Sai Kumar', 'Reddy'], [$card['player']['first'], $card['player']['last']]);
        self::assertSame('avatars/p1.jpg', $card['player']['photo']);
        self::assertSame('Vontimitta vs Seethapuram', $card['match']['title']);
        self::assertSame('13 Dec', $card['match']['date']);

        // Everyone else gets their own post: their best of the week, the opponent named.
        self::assertSame('40*', $cards[1]['figure']);
        self::assertSame('V Rambabu made 40* off 20 against Seethapuram', $cards[1]['headline']);
    }

    public function test_a_spell_can_win_and_private_profiles_are_skipped(): void
    {
        $bowler = $this->player('Muniprathap');
        $hidden = $this->player('Quiet One', ['privacy_public_profile' => false]);
        $bat = $this->player('Anil Kumar');

        $m = $this->match('2026-12-10 10:00:00');
        $this->stat($m, $hidden, 200, 60);
        $this->stat($m, $bowler, 4, 6, 4, '3.0', 12);   // 4 + 80 points
        $this->stat($m, $bat, 70, 30);

        $cards = WeeklySpotlight::for($bowler, null, null);
        self::assertCount(2, $cards);   // the private profile's 200 is left out
        $card = $cards[0];
        self::assertSame('bowl', $card['kind']);
        self::assertSame('4/12', $card['figure']);
        self::assertSame('(3)', $card['figure_sub']);
        self::assertSame('Econ 4.00', $card['detail']);
        self::assertSame('Muniprathap', $card['player']['last']);
        self::assertSame('Anil made 70* off 30 against Seethapuram', $cards[1]['headline']);
    }

    public function test_guests_by_gps_and_nothing_nearby_is_null(): void
    {
        $sai = $this->player('Sai Kumar Reddy');
        $m = $this->match('2026-12-13 10:00:00', ['latitude' => 14.30, 'longitude' => 78.80]);
        $this->stat($m, $sai, 60, 30);

        $res = $this->getJson('/api/actionboard/weekly-spotlight?lat=14.35&lng=78.85')->assertOk();
        self::assertCount(1, $res->json('items'));
        $json = $res->json('data');
        self::assertSame('60*', $json['figure']);
        self::assertSame('YSR Kadapa', $json['area']);

        self::assertNull($this->getJson('/api/actionboard/weekly-spotlight?lat=28.6&lng=77.2')->assertOk()->json('data'));
        self::assertSame([], $this->getJson('/api/actionboard/weekly-spotlight?lat=28.6&lng=77.2')->json('items'));
        self::assertNull($this->getJson('/api/actionboard/weekly-spotlight')->assertOk()->json('data'));
    }

    public function test_like_comment_and_share_a_spotlight_post(): void
    {
        $sai = $this->player('Sai Kumar Reddy');
        $fan = $this->player('Fan One', ['district' => 'YSR Kadapa']);
        $this->stat($this->match('2026-12-13 10:00:00'), $sai, 60, 30);
        $auth = ['Authorization' => 'Bearer '.JwtService::issueForUser($fan, (string) config('app.jwt_secret', 'test-secret'))];

        $item = $this->getJson('/api/actionboard/weekly-spotlight', $auth)->assertOk()->json('items.0');
        $key = $item['key'];
        self::assertSame('2026-12-07:'.$sai->player_id, $key);
        self::assertSame([0, false, 0, 0], [$item['like_count'], $item['liked'], $item['comment_count'], $item['share_count']]);

        $base = "/api/actionboard/weekly-spotlight/{$key}";
        $this->postJson("$base/like")->assertStatus(401);
        $this->postJson("$base/like", [], $auth)->assertOk()->assertJson(['liked' => true, 'like_count' => 1]);
        $this->postJson("$base/like", [], $auth)->assertOk()->assertJson(['like_count' => 1]);   // idempotent
        $this->postJson("$base/comments", ['body' => 'What a knock'], $auth)->assertCreated()
            ->assertJson(['body' => 'What a knock', 'comment_count' => 1, 'author' => ['name' => 'Fan One']]);
        $this->postJson("$base/share")->assertOk()->assertJson(['share_count' => 1]);
        $this->getJson("$base/comments")->assertOk()->assertJsonCount(1, 'results');
        $this->postJson('/api/actionboard/weekly-spotlight/nonsense/like', [], $auth)->assertNotFound();

        $item = $this->getJson('/api/actionboard/weekly-spotlight', $auth)->json('items.0');
        self::assertSame([1, true, 1, 1], [$item['like_count'], $item['liked'], $item['comment_count'], $item['share_count']]);

        $this->postJson("$base/unlike", [], $auth)->assertOk()->assertJson(['liked' => false, 'like_count' => 0]);
    }
}
