<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * "Players to follow" order: people the viewer may know (contacts, follows you, mutuals),
 * then popular players, then faces, and a blank tile only as the last resort.
 */
class PlayerSpotlightOrderTest extends TestCase
{
    use RefreshDatabase;

    private const PHOTO = 'https://cdn.example.com/face.jpg';

    protected function setUp(): void
    {
        parent::setUp();
        // As on prod: the row may fall back to blank tiles.
        // Fixed order for the order tests; mixing and newcomers have their own tests below.
        \App\Support\PlatformRules::save([
            'player_cards.photo_only' => false,
            'player_cards.mix' => false,
            'player_cards.new_days' => 0,
        ]);
    }

    public function test_a_newcomer_gets_a_spot_before_their_first_match(): void
    {
        \App\Support\PlatformRules::save(['player_cards.new_days' => 14]);
        $me = $this->player('me');
        $this->player('veteran', ['avatar' => self::PHOTO, 'career_matches' => 40, 'created_at' => now()->subYear()]);
        $this->player('rookie', ['avatar' => self::PHOTO, 'career_matches' => 0]);   // would fail min_matches

        $this->assertSame(['rookie', 'veteran'], array_map('strtolower', $this->row($me)));
    }

    public function test_a_mixed_row_changes_between_loads_but_keeps_faces_first(): void
    {
        \App\Support\PlatformRules::save(['player_cards.mix' => true, 'player_cards.count' => 3]);
        $me = $this->player('me');
        foreach (range(1, 12) as $i) {
            $this->player("face$i", ['avatar' => self::PHOTO, 'career_matches' => 5, 'created_at' => now()->subYear()]);
        }
        $this->player('blank', ['career_matches' => 5, 'created_at' => now()->subYear()]);

        $seen = [];
        foreach (range(1, 8) as $_) {
            $row = $this->row($me);
            $this->assertCount(3, $row);
            $this->assertNotContains('blank', array_map('strtolower', $row), 'Faces fill the row before any blank tile.');
            $seen = array_unique(array_merge($seen, $row));
        }
        $this->assertGreaterThan(3, count($seen), 'Refreshing should bring different players.');
    }

    private function player(string $username, array $overrides = []): User
    {
        return User::create(array_merge([
            'name' => ucfirst($username),
            'email' => $username.'@haraan.test',
            'password' => Hash::make('secret123'),
            'role' => 'user',
            'status' => 'active',
            'username' => $username,
            'player_id' => 'HRN'.strtoupper(substr(md5($username), 0, 7)),
            'is_guest' => false,
            'ranked_xp' => 100,
            'career_matches' => 0,
        ], $overrides));
    }

    private function token(User $user): string
    {
        return \App\Support\JwtService::issue(
            ['sub' => $user->id],
            (string) config('app.jwt_secret', env('JWT_SECRET', 'change_me')),
        );
    }

    /** @return list<string> usernames in row order */
    private function row(User $me, array $contacts = []): array
    {
        $res = $this->withHeader('Authorization', 'Bearer '.$this->token($me))
            ->postJson('/api/players/spotlight', ['contacts' => $contacts])
            ->assertOk();

        return collect($res->json('players'))->map(fn (array $p) => $p['username'] ?? $p['name'])->all();
    }

    public function test_faces_first_then_blank_tiles_each_in_known_popular_stranger_order(): void
    {
        $me = $this->player('me');
        $contact = $this->player('contact');                       // in my phone book, no photo, no matches
        $fan = $this->player('fan', ['avatar' => self::PHOTO]);    // follows me, has a face
        $friend = $this->player('friend');                         // I follow them (hidden)
        $mutual = $this->player('mutual');                         // my friend follows them
        $star = $this->player('star', ['avatar' => self::PHOTO]);  // 3 followers
        $face = $this->player('face', ['avatar' => self::PHOTO, 'career_matches' => 5]);
        $blank = $this->player('blank', ['career_matches' => 5]);
        $this->player('ghost');                                    // no link, no photo, no matches → not shown

        $fan->follow($me);
        $me->follow($friend);
        $friend->follow($mutual);
        foreach ([$face, $blank, $fan] as $f) {
            $f->follow($star);
        }

        $row = $this->row($me, [$contact->player_id]);

        // Faces: known (fan), popular (star), stranger (face). Then blank tiles: known
        // (contact before mutual — a contact is closer), then the stranger.
        $this->assertSame(['fan', 'star', 'face', 'contact', 'mutual', 'blank'], array_map('strtolower', $row));
    }

    public function test_a_face_beats_a_blank_tile_among_strangers_even_with_fewer_matches(): void
    {
        $me = $this->player('me');
        $this->player('blank', ['career_matches' => 50, 'ranked_xp' => 900]);
        $this->player('face', ['avatar' => self::PHOTO, 'career_matches' => 2]);

        $this->assertSame(['face', 'blank'], array_map('strtolower', $this->row($me)));
    }

    public function test_guests_still_get_a_row_and_get_works(): void
    {
        $this->player('face', ['avatar' => self::PHOTO, 'career_matches' => 2]);

        $this->getJson('/api/players/spotlight')->assertOk()->assertJsonPath('players.0.reason', 'photo');
    }
}
