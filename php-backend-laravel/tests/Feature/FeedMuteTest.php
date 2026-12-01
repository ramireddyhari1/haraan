<?php

namespace Tests\Feature;

use App\Models\PlayerPost;
use App\Models\User;
use App\Support\JwtService;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * The bell on another player's profile: "stop seeing their posts". Private to the viewer,
 * removes that player's posts from the viewer's Home feed only, and changes nothing else.
 */
class FeedMuteTest extends TestCase
{
    use RefreshDatabase;

    private function player(string $username): User
    {
        return User::create([
            'name' => ucfirst($username), 'email' => $username.'@haraan.test',
            'password' => Hash::make('secret123'), 'role' => 'user', 'status' => 'active',
            'username' => $username, 'player_id' => 'HRN'.strtoupper(substr(md5($username), 0, 7)),
            'is_guest' => false,
        ]);
    }

    private function auth(User $u): static
    {
        return $this->withHeader('Authorization', 'Bearer '.JwtService::issueForUser(
            $u, (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me')),
        ));
    }

    private function makePost(User $author): PlayerPost
    {
        return PlayerPost::create([
            'user_id' => $author->id, 'image_path' => '/storage/posts/'.uniqid().'.jpg', 'caption' => 'Nets',
        ]);
    }

    /** @return list<int> */
    private function feedIds(User $viewer): array
    {
        return array_column($this->auth($viewer)->getJson('/api/posts/feed')->assertOk()->json('posts'), 'id');
    }

    public function test_muting_removes_their_posts_from_my_feed_only(): void
    {
        $me = $this->player('reddy');
        $them = $this->player('jagan');
        $other = $this->player('arsha');
        $theirPost = $this->makePost($them);
        $otherPost = $this->makePost($other);

        $this->auth($me)->postJson("/api/players/{$them->player_id}/feed-mute", ['muted' => true])
            ->assertOk()->assertJson(['feed_muted' => true]);

        $this->assertNotContains($theirPost->id, $this->feedIds($me));
        $this->assertContains($otherPost->id, $this->feedIds($me));
        // Someone else's feed is untouched.
        $this->assertContains($theirPost->id, $this->feedIds($other));
    }

    public function test_unmute_brings_them_back_and_is_idempotent(): void
    {
        $me = $this->player('reddy');
        $them = $this->player('jagan');
        $p = $this->makePost($them);

        $this->auth($me)->postJson("/api/players/{$them->player_id}/feed-mute", ['muted' => true])->assertOk();
        $this->auth($me)->postJson("/api/players/{$them->player_id}/feed-mute", ['muted' => true])->assertOk();
        $this->auth($me)->postJson("/api/players/{$them->player_id}/feed-mute", ['muted' => false])
            ->assertOk()->assertJson(['feed_muted' => false]);

        $this->assertContains($p->id, $this->feedIds($me));
    }

    public function test_profile_reports_my_mute_and_hides_it_from_them(): void
    {
        $me = $this->player('reddy');
        $them = $this->player('jagan');
        $this->auth($me)->postJson("/api/players/{$them->player_id}/feed-mute", ['muted' => true])->assertOk();

        $this->assertTrue($this->auth($me)->getJson("/api/players/{$them->player_id}")->assertOk()->json('social.feed_muted'));
        // Looking back at me, they see nothing about it.
        $this->assertFalse($this->auth($them)->getJson("/api/players/{$me->player_id}")->assertOk()->json('social.feed_muted'));
        // Own profile has nothing to mute.
        $this->assertNull($this->auth($me)->getJson('/api/players/me')->assertOk()->json('social.feed_muted'));
    }

    public function test_cannot_mute_yourself_and_guests_are_refused(): void
    {
        $me = $this->player('reddy');
        $this->auth($me)->postJson("/api/players/{$me->player_id}/feed-mute", ['muted' => true])->assertStatus(422);
        $this->flushHeaders()->postJson("/api/players/{$me->player_id}/feed-mute", ['muted' => true])->assertStatus(401);
    }
}
