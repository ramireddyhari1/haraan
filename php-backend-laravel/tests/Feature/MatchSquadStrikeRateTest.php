<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\PlayerCareerBatting;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/** The scorecard's "Yet to bat" grid: each squad member's career strike rate. */
final class MatchSquadStrikeRateTest extends TestCase
{
    use RefreshDatabase;

    public function test_squad_members_carry_their_career_strike_rate(): void
    {
        foreach (['HRNA1' => 'Asha', 'HRNA2' => 'Bala'] as $pid => $name) {
            User::create([
                'name' => $name, 'email' => strtolower($name).'@haraan.test', 'password' => Hash::make('secret123'),
                'role' => 'user', 'status' => 'active', 'player_id' => $pid, 'is_guest' => false,
            ]);
        }
        PlayerCareerBatting::create([
            'player_id' => 'HRNA1', 'player_name' => 'Asha', 'innings' => 3, 'runs' => 50, 'balls' => 40,
            'fours' => 4, 'sixes' => 1, 'outs' => 2, 'high_score' => 30, 'thirties' => 1, 'fifties' => 0, 'hundreds' => 0,
        ]);
        // A career kept against an id whose account is not a full one still counts.
        PlayerCareerBatting::create([
            'player_id' => 'B1', 'player_name' => 'Chitra', 'innings' => 1, 'runs' => 15, 'balls' => 10,
            'fours' => 1, 'sixes' => 0, 'outs' => 1, 'high_score' => 15, 'thirties' => 0, 'fifties' => 0, 'hundreds' => 0,
        ]);
        $squad = [['id' => 'HRNA1', 'name' => 'Asha'], ['id' => 'HRNA2', 'name' => 'Bala'], ['id' => null, 'name' => 'Guest'], ['id' => 'B1', 'name' => 'Chitra']];
        $make = fn (string $sport) => LiveMatch::create([
            'title' => 'Ants v Bees', 'home' => 'ANT', 'away' => 'BEE', 'home_full' => 'Ants', 'away_full' => 'Bees',
            'home_score' => 0, 'away_score' => 0, 'status' => 'Live', 'sport' => $sport,
            'competition' => '8 Over Match', 'user_id' => User::first()->id, 'home_squad' => $squad,
        ]);

        $home = $this->getJson('/api/live-matches/'.$make('cricket')->id)->assertOk()->json('homeSquad');
        $this->assertEquals(125.0, $home[0]['bat_sr']);
        $this->assertNull($home[1]['bat_sr'], 'no career yet');
        $this->assertNull($home[2]['bat_sr'], 'guest');
        $this->assertEquals(150.0, $home[3]['bat_sr'], 'career without a full account');

        $home = $this->getJson('/api/live-matches/'.$make('football')->id)->assertOk()->json('homeSquad');
        $this->assertNull($home[0]['bat_sr'], 'a cricket figure on a football match');
    }
}
