<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * The Info tab's history block: each side's form, the head to head and the last-ten
 * comparison, read from finished public cricket matches between the same team names.
 */
final class MatchInfoMatchupTest extends TestCase
{
    use RefreshDatabase;

    private User $creator;

    protected function setUp(): void
    {
        parent::setUp();
        $this->creator = User::create([
            'name' => 'Scorer', 'email' => 'scorer@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => 'HRNS1', 'is_guest' => false,
        ]);
    }

    private function finished(string $home, string $away, int $hs, int $as, string $status, int $daysAgo, array $extra = []): LiveMatch
    {
        return LiveMatch::create(array_merge([
            'title' => "$home v $away", 'home' => strtoupper(substr($home, 0, 3)), 'away' => strtoupper(substr($away, 0, 3)),
            'home_full' => $home, 'away_full' => $away, 'home_score' => $hs, 'away_score' => $as,
            'status' => $status, 'sport' => 'cricket', 'competition' => '8 Over Match',
            'user_id' => $this->creator->id, 'completed_at' => now()->subDays($daysAgo),
        ], $extra));
    }

    public function test_form_head_to_head_and_comparison(): void
    {
        // Ants v Bees twice (Ants won both), Ants beat Cats, Bees lost to Dogs.
        $this->finished('Ants', 'Bees', 120, 90, 'Ants won by 30 runs', 5);
        $this->finished('Bees', 'Ants', 80, 81, 'Ants won by 5 wickets', 4);
        $this->finished('ants', 'Cats', 60, 100, 'Cats won by 40 runs', 3);   // name case differs
        $this->finished('Dogs', 'Bees', 70, 140, 'Bees won by 70 runs', 2);
        // Ended before Cats batted: their 0 is no score, so it stays out of their low.
        $this->finished('Cats', 'Emus', 0, 30, 'Emus won · ended early', 2);
        // Private and hidden matches never count.
        $this->finished('Ants', 'Bees', 10, 200, 'Bees won by 190 runs', 1, ['is_private' => true]);

        $now = LiveMatch::create([
            'title' => 'Ants v Bees', 'home' => 'ANT', 'away' => 'BEE', 'home_full' => 'Ants', 'away_full' => 'Bees',
            'home_score' => 0, 'away_score' => 0, 'status' => 'Live', 'sport' => 'cricket',
            'competition' => '8 Over Match', 'user_id' => $this->creator->id,
        ]);

        $m = $this->getJson("/api/live-matches/{$now->id}")->assertOk()->json('matchup');

        self::assertSame(['L', 'W', 'W'], array_column($m['teams'][0]['form'], 'r'));
        self::assertSame(['W', 'L', 'L'], array_column($m['teams'][1]['form'], 'r'));
        self::assertSame(2, $m['h2h']['played']);
        self::assertSame([2, 0], $m['h2h']['wins']);
        self::assertCount(2, $m['h2h']['matches']);
        self::assertSame(['played' => 3, 'winPct' => 67, 'avg' => 87, 'high' => 120, 'low' => 60], $m['teams'][0]['compare']);
        self::assertSame(140, $m['teams'][1]['compare']['high']);

        $cats = LiveMatch::create([
            'title' => 'Cats v Ants', 'home' => 'CAT', 'away' => 'ANT', 'home_full' => 'Cats', 'away_full' => 'Ants',
            'home_score' => 0, 'away_score' => 0, 'status' => 'Live', 'sport' => 'cricket', 'user_id' => $this->creator->id,
        ]);
        $c = $this->getJson("/api/live-matches/{$cats->id}")->assertOk()->json('matchup.teams.0.compare');
        self::assertSame(2, $c['played']);
        self::assertSame(100, $c['low']);
        self::assertSame(['L', 'W'], array_column($this->getJson("/api/live-matches/{$cats->id}")->json('matchup.teams.0.form'), 'r'));

        $this->finished('Emus', 'Cats', 40, 0, 'No result', 1);
        self::assertSame('-', $this->getJson("/api/live-matches/{$cats->id}")->json('matchup.teams.0.form.0.r'));
    }

    public function test_no_history_is_null(): void
    {
        $now = LiveMatch::create([
            'title' => 'X v Y', 'home' => 'XX', 'away' => 'YY', 'home_full' => 'Xs', 'away_full' => 'Ys',
            'home_score' => 0, 'away_score' => 0, 'status' => 'Live', 'sport' => 'cricket',
            'user_id' => $this->creator->id,
        ]);
        $this->getJson("/api/live-matches/{$now->id}")->assertOk()->assertJsonPath('matchup', null);
    }
}
