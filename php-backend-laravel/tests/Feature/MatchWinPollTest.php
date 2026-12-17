<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\User;
use App\Support\JwtService;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/** "Who will win?" on the Live tab: one pick per account, until the match ends. */
class MatchWinPollTest extends TestCase
{
    use RefreshDatabase;

    private function user(string $pid): User
    {
        return User::create([
            'name' => 'P '.$pid, 'email' => strtolower($pid).'@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => $pid, 'is_guest' => false,
        ]);
    }

    private function auth(User $u): array
    {
        return ['Authorization' => 'Bearer '.JwtService::issueForUser($u, (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me')))];
    }

    private function match(User $creator): LiveMatch
    {
        return LiveMatch::create([
            'title' => 'A v B', 'home' => 'ANT', 'away' => 'BEE', 'home_full' => 'Ants', 'away_full' => 'Bees',
            'home_score' => 0, 'away_score' => 0, 'status' => 'Live', 'sport' => 'cricket',
            'competition' => '5 overs', 'user_id' => $creator->id,
        ]);
    }

    public function test_one_vote_each_and_the_split_counts_them(): void
    {
        $a = $this->user('HRNW1');
        $b = $this->user('HRNW2');
        $m = $this->match($a);

        $this->postJson("/api/live-matches/{$m->id}/win-vote", ['side' => 'home'], $this->auth($a))
            ->assertOk()->assertJsonPath('winPoll.home', 1)->assertJsonPath('winPoll.mine', 'home');
        // A second pick is ignored: the first one stands.
        $this->postJson("/api/live-matches/{$m->id}/win-vote", ['side' => 'away'], $this->auth($a))
            ->assertOk()->assertJsonPath('winPoll.home', 1)->assertJsonPath('winPoll.away', 0)->assertJsonPath('winPoll.mine', 'home');
        $this->postJson("/api/live-matches/{$m->id}/win-vote", ['side' => 'away'], $this->auth($b))
            ->assertOk()->assertJsonPath('winPoll.total', 2);

        $poll = $this->getJson("/api/live-matches/{$m->id}", $this->auth($b))->assertOk()->json('winPoll');
        $this->assertSame(['open' => true, 'canVote' => true, 'home' => 1, 'away' => 1, 'total' => 2, 'mine' => 'away'], $poll);
    }

    public function test_guests_bad_sides_and_finished_matches_are_refused(): void
    {
        $a = $this->user('HRNW3');
        $m = $this->match($a);

        $this->postJson("/api/live-matches/{$m->id}/win-vote", ['side' => 'home'])->assertStatus(401);
        $this->postJson("/api/live-matches/{$m->id}/win-vote", ['side' => 'draw'], $this->auth($a))->assertStatus(422);

        $m->update(['status' => 'Completed']);
        $this->postJson("/api/live-matches/{$m->id}/win-vote", ['side' => 'home'], $this->auth($a))->assertStatus(422);
        $this->assertFalse($this->getJson("/api/live-matches/{$m->id}")->json('winPoll.open'));

        // An abandoned match is over too.
        $n = $this->match($a);
        $n->update(['status' => 'Abandoned']);
        $this->assertFalse($this->getJson("/api/live-matches/{$n->id}")->json('winPoll.open'));
    }
}
