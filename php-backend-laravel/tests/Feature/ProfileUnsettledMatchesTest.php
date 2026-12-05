<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/** A match the player has played shows on their profile before its XP settles. */
final class ProfileUnsettledMatchesTest extends TestCase
{
    use RefreshDatabase;

    public function test_a_finished_match_awaiting_verification_is_listed_as_xp_pending(): void
    {
        User::create([
            'name' => 'Reddy', 'email' => 'reddy@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => 'HRN00064', 'is_guest' => false,
        ]);
        $base = [
            'home' => 'RB', 'away' => 'BB', 'home_score' => 0, 'away_score' => 0, 'sport' => 'cricket',
            'away_squad' => [['id' => 'HRN00099', 'name' => 'Other']],
        ];
        $played = LiveMatch::create($base + [
            'title' => 'Played', 'status' => 'RB won by 1 wicket', 'completed_at' => now(),
            'home_squad' => [['id' => 'HRN00064', 'name' => 'Reddy']],
        ]);
        LiveMatch::create($base + [   // abandoned: not a game anyone played
            'title' => 'Abandoned', 'status' => 'Abandoned', 'completed_at' => now(),
            'home_squad' => [['id' => 'HRN00064', 'name' => 'Reddy']],
        ]);
        LiveMatch::create($base + [   // somebody else's game
            'title' => 'Not mine', 'status' => 'BB won', 'completed_at' => now(),
            'home_squad' => [['id' => 'HRN000640', 'name' => 'Lookalike']],
        ]);

        $recent = $this->getJson('/api/players/HRN00064')->assertOk()->json('recent_matches');

        self::assertCount(1, $recent);
        self::assertSame($played->id, $recent[0]['match_id']);
        self::assertTrue($recent[0]['xp_pending']);
        self::assertSame(0, $recent[0]['xp']);
    }
}
