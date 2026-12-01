<?php

namespace Tests\Feature;

use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use PHPUnit\Framework\Attributes\DataProvider;
use Tests\TestCase;

/**
 * Profile setup must accept every ActionBoard sport as a player's primary sport.
 * Until 2026-12-01 it took four (cricket, football, badminton, basketball), so a
 * volleyball, kabaddi, tennis or table-tennis player could not name their own sport.
 */
class ProfileAllSportsTest extends TestCase
{
    use RefreshDatabase;

    private function player(): User
    {
        return User::create([
            'name' => 'Setup Player', 'email' => 'setup@haraan.test',
            'password' => Hash::make('secret123'), 'role' => 'user', 'status' => 'active',
            'player_id' => 'HRNSETUP1', 'is_guest' => false,
        ]);
    }

    private function token(User $user): string
    {
        return \App\Support\JwtService::issue(
            ['sub' => $user->id],
            (string) config('app.jwt_secret', env('JWT_SECRET', 'change_me')),
        );
    }

    /** @return array<string, array{0: string, 1: array<string, string>}> */
    public static function newSports(): array
    {
        return [
            'volleyball' => ['Volleyball', ['position' => 'Setter', 'hand' => 'Right']],
            'kabaddi' => ['Kabaddi', ['role' => 'Raider']],
            'tennis' => ['Tennis', ['format' => 'Singles', 'hand' => 'Left']],
            'table tennis' => ['Table Tennis', ['grip' => 'Shakehand', 'hand' => 'Right']],
        ];
    }

    /** @param  array<string, string>  $attrs */
    #[DataProvider('newSports')]
    public function test_each_new_sport_saves_with_its_own_details(string $sport, array $attrs): void
    {
        $user = $this->player();

        $this->withHeader('Authorization', 'Bearer '.$this->token($user))
            ->postJson('/api/players/profile', [
                'name' => 'Setup Player', 'state' => 'Andhra Pradesh', 'district' => 'YSR Kadapa',
                'primary_sport' => $sport,
                // A stray cricket key must not be stored on a non-cricket profile.
                'sport_attributes' => $attrs + ['bowling' => 'Right-arm fast'],
            ])
            ->assertOk();

        $user->refresh();
        $this->assertSame($sport, $user->primary_sport);
        $this->assertSame($attrs, $user->sport_attributes);
    }

    #[DataProvider('newSports')]
    public function test_each_new_sport_requires_its_details(string $sport): void
    {
        $user = $this->player();

        $this->withHeader('Authorization', 'Bearer '.$this->token($user))
            ->postJson('/api/players/profile', [
                'name' => 'Setup Player', 'state' => 'Andhra Pradesh', 'district' => 'YSR Kadapa',
                'primary_sport' => $sport,
                'sport_attributes' => [],
            ])
            ->assertStatus(422);
    }

    public function test_table_tennis_profile_reports_the_match_key(): void
    {
        $user = $this->player();
        $user->update(['primary_sport' => 'Table Tennis', 'sport_attributes' => ['grip' => 'Penhold', 'hand' => 'Left']]);

        $res = $this->withHeader('Authorization', 'Bearer '.$this->token($user))
            ->getJson('/api/players/me')
            ->assertOk();

        // Matches key the sport table_tennis; the career book must use the same key or a
        // table-tennis player's own matches never land in their record.
        $this->assertSame('table_tennis', $res->json('career_book.primary'));
        $this->assertSame('table_tennis', $res->json('sport_career.sport'));
    }
}
