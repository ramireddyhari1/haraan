<?php

declare(strict_types=1);

namespace Tests\Feature\Stats;

use App\Models\LiveMatch;
use App\Models\MatchTag;
use App\Services\Stats\MatchTags;
use App\Support\PlatformRules;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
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

    public function test_catch_tags_per_ground_including_a_fielder_who_did_not_bat_or_bowl(): void
    {
        $cards = [['fielding' => [
            ['name' => 'Kiran', 'catches' => 3, 'stumpings' => 0, 'runOuts' => 0],
            ['name' => 'Ravi', 'catches' => 2, 'stumpings' => 1, 'runOuts' => 0],
        ]]];
        $mvp = [$this->row('Ravi', ['runs' => 4, 'ballsFaced' => 5, 'catches' => 2, 'stumpings' => 1])];

        $normal = MatchTags::forMatch($this->match('turf'), $mvp, $cards);
        $byName = fn (array $tags, string $n) => array_column(array_filter($tags, fn ($t) => $t['name'] === $n), 'label');
        $this->assertSame(['Catch Machine!'], $byName($normal, 'Kiran'));
        $this->assertEqualsCanonicalizing(['Safe Hands!', 'Glove Work!'], $byName($normal, 'Ravi'));

        $box = MatchTags::forMatch($this->match('box'), $mvp, $cards);
        $this->assertSame(['Catch Cage!'], $byName($box, 'Kiran'));
    }

    public function test_the_scorecard_credits_the_fielder_and_the_api_shows_catch_tags(): void
    {
        $creator = User::create([
            'name' => 'Scorer', 'email' => 'scorer'.uniqid().'@haraan.test', 'password' => bcrypt('secret123'),
            'role' => 'user', 'status' => 'active', 'is_guest' => false,
        ]);
        $m = LiveMatch::create([
            'title' => 'Ants vs Bees', 'home' => 'ANT', 'away' => 'BEE', 'home_score' => 0, 'away_score' => 0,
            'status' => 'BEE won by 5 runs', 'sport' => 'cricket', 'user_id' => $creator->id,
            'sport_state' => ['format' => ['overs' => 2, 'ground' => 'turf']],
            'home_squad' => [['id' => 'A1', 'name' => 'Asha'], ['id' => 'A2', 'name' => 'Arun'], ['id' => 'A3', 'name' => 'Anil'], ['id' => 'A4', 'name' => 'Ajay'], ['id' => 'A5', 'name' => 'Amar']],
            'away_squad' => [['id' => 'B1', 'name' => 'Bala'], ['id' => 'B2', 'name' => 'Bhanu'], ['id' => 'B3', 'name' => 'Bindu']],
        ]);
        $log = [
            ['start', ['batting_team' => 1, 'striker_id' => 'A1', 'non_striker_id' => 'A2', 'bowler_id' => 'B1']],
            ['wicket', ['dismissal' => 'caught', 'fielder_id' => 'B2', 'new_batsman_id' => 'A3']],
            ['wicket', ['dismissal' => 'caught', 'fielder_id' => 'B2', 'new_batsman_id' => 'A4']],
            ['wicket', ['dismissal' => 'caught', 'fielder_id' => 'B2', 'new_batsman_id' => 'A5']],
            ['wicket', ['dismissal' => 'runout', 'fielder_id' => 'B3']],
        ];
        foreach ($log as [$type, $payload]) {
            DB::table('match_actions')->insert([
                'match_id' => $m->id, 'action_type' => $type, 'payload' => json_encode($payload),
                'created_by' => $creator->id, 'created_at' => now(), 'updated_at' => now(),
            ]);
        }
        $m->completed_at = now();
        $m->save();

        $d = $this->getJson("/api/live-matches/{$m->id}")->assertOk()->json();
        $d = $d['data'] ?? $d;
        $fielding = collect($d['inningsCards'][0]['fielding'])->keyBy('name');
        $this->assertSame(3, $fielding['Bhanu']['catches']);
        $this->assertSame(1, $fielding['Bindu']['runOuts']);

        $tags = collect($d['badgesUnlocked'])->filter(fn ($b) => str_starts_with($b['key'], 'tag_'));
        $this->assertTrue($tags->contains(fn ($b) => $b['name'] === 'Bhanu' && $b['label'] === 'Catch Machine!'));
        $this->assertTrue($tags->contains(fn ($b) => $b['name'] === 'Bindu' && $b['label'] === 'Direct Hit!'));
    }

    public function test_economy_rule_needs_balls_bowled_and_live_matches_get_nothing(): void
    {
        $this->assertSame([], MatchTags::forMatch($this->match('turf'), [$this->row('Ravi', ['runs' => 2, 'ballsFaced' => 3])]));
        $this->assertSame([], MatchTags::forMatch($this->match('turf', false), [$this->row('Ravi', ['runs' => 40, 'ballsFaced' => 20])]));
    }

    public function test_api_sends_the_ground_label_live_and_finished(): void
    {
        $box = $this->match('box', finished: false);
        $this->getJson("/api/live-matches/{$box->id}")->assertOk()->assertJsonPath('groundLabel', 'Box cricket');
        $mat = $this->match('matting');
        $this->getJson("/api/live-matches/{$mat->id}")->assertOk()->assertJsonPath('groundLabel', 'Matting pitch');
        $none = $this->match('');
        $this->getJson("/api/live-matches/{$none->id}")->assertOk()->assertJsonPath('groundLabel', '');
    }

    public function test_playing_role_comes_from_the_profile(): void
    {
        $u = new \App\Models\User();
        $u->forceFill(['primary_sport' => 'Cricket', 'sport_attributes' => ['role' => 'Batsman', 'batting' => 'Right-hand', 'bowling' => "Doesn't bowl"]]);
        $this->assertSame('Batter · RH bat', \App\Http\Controllers\Api\LiveMatchController::playingRole($u, 'cricket'));
        $u->forceFill(['sport_attributes' => ['role' => 'All-rounder', 'batting' => 'Left-hand', 'bowling' => 'Right-arm off-spin']]);
        $this->assertSame('All-rounder · Right-arm off-spin', \App\Http\Controllers\Api\LiveMatchController::playingRole($u, 'cricket'));
        $u->forceFill(['sport_attributes' => ['role' => 'Bowler', 'batting' => 'Right-hand', 'bowling' => "Doesn't bowl"]]);
        $this->assertSame('Bowler · RH bat', \App\Http\Controllers\Api\LiveMatchController::playingRole($u, 'cricket'));
        // A cricketer in a football match has no football position set: nothing shown.
        $this->assertSame('', \App\Http\Controllers\Api\LiveMatchController::playingRole($u, 'football'));
        $f = new \App\Models\User();
        $f->forceFill(['primary_sport' => 'Football', 'sport_attributes' => ['position' => 'Midfielder', 'foot' => 'Right']]);
        $this->assertSame('Midfielder', \App\Http\Controllers\Api\LiveMatchController::playingRole($f, 'football'));
        $this->assertSame('', \App\Http\Controllers\Api\LiveMatchController::playingRole($f, 'cricket'));
    }
}
