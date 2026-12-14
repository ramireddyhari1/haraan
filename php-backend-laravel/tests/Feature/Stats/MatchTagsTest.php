<?php

declare(strict_types=1);

namespace Tests\Feature\Stats;

use App\Models\LiveMatch;
use App\Models\MatchTag;
use App\Services\Stats\MatchTags;
use App\Support\PlatformRules;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Tests\TestCase;

/**
 * Match tags: fun one-match labels on the MVP tab, from each player's figures, with separate
 * sets for box cricket and normal grounds — all edited in /control.
 */
final class MatchTagsTest extends TestCase
{
    use RefreshDatabase;

    private function match(string $ground, bool $finished = true): LiveMatch
    {
        $m = LiveMatch::create([
            'title' => 'Derby', 'home' => 'KK', 'away' => 'NS', 'home_score' => 0, 'away_score' => 0,
            'status' => $finished ? 'KK won by 4 runs' : 'Live', 'sport' => 'cricket',
            'sport_state' => ['format' => ['overs' => 6, 'ground' => $ground]],
        ]);
        if ($finished) {
            $m->completed_at = now();
            $m->save();
        }

        return $m;
    }

    private function row(string $name, array $f): array
    {
        return $f + ['name' => $name, 'playerId' => '', 'photo' => '', 'runs' => 0, 'ballsFaced' => 0, 'fours' => 0,
            'sixes' => 0, 'out' => true, 'wickets' => 0, 'ballsBowled' => 0, 'runsConceded' => 0, 'maidens' => 0];
    }

    public function test_normal_ground_uses_the_normal_set(): void
    {
        $tags = MatchTags::forMatch($this->match('turf'), [
            $this->row('Ravi', ['runs' => 34, 'ballsFaced' => 28]),
            $this->row('Sai', ['runs' => 22, 'ballsFaced' => 14, 'sixes' => 3]),
        ]);

        $this->assertSame(['Thirty Club!'], array_column($tags, 'label'));
        $this->assertSame('Ravi', $tags[0]['name']);
        $this->assertSame('tag_thirty_club', $tags[0]['key']);
    }

    public function test_box_cricket_uses_the_box_set(): void
    {
        $tags = MatchTags::forMatch($this->match('box'), [
            $this->row('Sai', ['runs' => 22, 'ballsFaced' => 14, 'sixes' => 3]),
        ]);

        $labels = array_column($tags, 'label');
        $this->assertContains('Box Buster!', $labels);
        $this->assertContains('Net Ripper!', $labels);
        $this->assertNotContains('Thirty Club!', $labels);
    }

    public function test_cap_keeps_the_highest_tiers(): void
    {
        // 60 off 25 with 5 sixes and 7 fours, not out: Fifty Fiesta (gold), Rapid Fire (gold),
        // Sixer Storm (silver), Boundary Bonanza (silver) — the cap of 2 keeps the two golds.
        $tags = MatchTags::forMatch($this->match('turf'), [
            $this->row('Ravi', ['runs' => 60, 'ballsFaced' => 25, 'sixes' => 5, 'fours' => 7, 'out' => false]),
        ]);

        $this->assertCount(2, $tags);
        $this->assertEqualsCanonicalizing(['Fifty Fiesta!', 'Rapid Fire!'], array_column($tags, 'label'));
    }

    public function test_admin_controls_take_effect(): void
    {
        $match = $this->match('turf');
        $rows = [$this->row('Ravi', ['runs' => 34, 'ballsFaced' => 28])];

        MatchTag::where('key', 'thirty_club')->update(['name' => 'Dirty Thirty!']);
        $this->assertSame('Dirty Thirty!', MatchTags::forMatch($match, $rows)[0]['label']);

        MatchTag::where('key', 'thirty_club')->update(['is_active' => false]);
        $this->assertSame([], MatchTags::forMatch($match, $rows));

        MatchTag::where('key', 'thirty_club')->update(['is_active' => true]);
        PlatformRules::save(['match_tags.enabled' => false]);
        $this->assertSame([], MatchTags::forMatch($match, $rows));
    }

    public function test_economy_rule_needs_balls_bowled_and_live_matches_get_nothing(): void
    {
        $this->assertSame([], MatchTags::forMatch($this->match('turf'), [$this->row('Ravi', ['runs' => 2, 'ballsFaced' => 3])]));
        $this->assertSame([], MatchTags::forMatch($this->match('turf', false), [$this->row('Ravi', ['runs' => 40, 'ballsFaced' => 20])]));
    }
}
