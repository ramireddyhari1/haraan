<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * "Play again" on the result screen: GET /api/matches/{id}/rematch hands back the same
 * sides, squads (with captains), format and tier, so the app can create the match again.
 */
class RematchTest extends TestCase
{
    use RefreshDatabase;

    private function player(string $email, string $pid): User
    {
        return User::create([
            'name' => 'P '.$pid, 'email' => $email,
            'password' => Hash::make('secret123'), 'role' => 'user', 'status' => 'active',
            'player_id' => $pid, 'is_guest' => false,
            'state' => 'Andhra Pradesh', 'district' => 'YSR Kadapa',
            'primary_sport' => 'Cricket',
            'sport_attributes' => ['role' => 'All-rounder', 'batting' => 'Right', 'bowling' => 'Right-arm medium'],
        ]);
    }

    private function auth(User $u): array
    {
        $t = \App\Support\JwtService::issue(['sub' => $u->id], (string) config('app.jwt_secret', env('JWT_SECRET', 'change_me')));

        return ['Authorization' => 'Bearer '.$t];
    }

    private function createMatch(User $u, array $extra = []): string
    {
        $r = $this->withHeaders($this->auth($u))->postJson('/api/matches', array_merge([
            'matchType' => 'league',
            'playersPerSide' => 3,
            'teamA' => 'Current Team',
            'teamB' => 'Seethapuram',
            'teamAEmblem' => 'action3',
            'teamBEmblem' => 'action1',
            'squadA' => [['name' => 'Ravi', 'isCaptain' => true], ['name' => 'Kiran'], ['name' => 'Sai']],
            'squadB' => [['name' => 'Mani'], ['name' => 'Siva', 'isViceCaptain' => true], ['name' => 'Raju']],
            'venue' => 'Siddhavattam',
            'locality' => 'Siddhavattam',
            'latitude' => 14.42,
            'longitude' => 78.22,
            'sport' => 'cricket',
            'overs' => 6,
            'ball' => 'tape',
            'format' => ['kind' => 'cricket', 'overs' => 6, 'ball' => 'tape', 'ground' => 'mud'],
        ], $extra));
        $r->assertSuccessful();

        return (string) (LiveMatch::query()->latest('id')->value('id'));
    }

    public function test_rematch_returns_sides_squads_captains_format_and_tier(): void
    {
        $owner = $this->player('a@haraan.test', 'HRNA1');
        $id = $this->createMatch($owner);

        $r = $this->withHeaders($this->auth($owner))->getJson("/api/matches/{$id}/rematch")->assertOk();

        $r->assertJsonPath('data.teamA', 'Current Team')
            ->assertJsonPath('data.teamB', 'Seethapuram')
            ->assertJsonPath('data.teamAEmblem', 'action3')
            ->assertJsonPath('data.matchType', 'league')
            ->assertJsonPath('data.format.overs', 6)
            ->assertJsonPath('data.format.ball', 'tape')
            ->assertJsonPath('data.squadA.0.name', 'Ravi')
            ->assertJsonPath('data.squadA.0.isCaptain', true)
            ->assertJsonPath('data.squadB.1.isViceCaptain', true);
        $this->assertArrayNotHasKey('isCaptain', $r->json('data.squadA.1'));
    }

    public function test_private_match_is_offered_only_to_its_creator(): void
    {
        $owner = $this->player('a@haraan.test', 'HRNA1');
        $other = $this->player('b@haraan.test', 'HRNB2');
        $id = $this->createMatch($owner, ['isPrivate' => true]);

        $this->withHeaders($this->auth($other))->getJson("/api/matches/{$id}/rematch")->assertNotFound();
        $this->withHeaders($this->auth($owner))->getJson("/api/matches/{$id}/rematch")->assertOk();
    }

    public function test_needs_sign_in(): void
    {
        $this->getJson('/api/matches/1/rematch')->assertUnauthorized();
    }
}
