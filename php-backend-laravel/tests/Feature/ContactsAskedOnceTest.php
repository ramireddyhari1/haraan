<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\User;
use App\Support\JwtService;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/** The contacts ask is answered once per account — an update or a new phone never re-asks. */
class ContactsAskedOnceTest extends TestCase
{
    use RefreshDatabase;

    private function token(User $u): string
    {
        return JwtService::issueForUser($u, (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me')));
    }

    public function test_an_answer_is_remembered_on_the_account(): void
    {
        $u = User::create([
            'name' => 'Sai', 'email' => 'sai@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => 'HRN00778', 'is_guest' => false,
        ]);
        $auth = ['Authorization' => 'Bearer ' . $this->token($u)];

        $this->getJson('/api/players/contacts/asked', $auth)->assertOk()->assertJsonPath('asked', false);
        $this->postJson('/api/players/contacts/asked', [], $auth)->assertOk()->assertJsonPath('asked', true);
        $first = $u->refresh()->contacts_asked_at;
        $this->assertNotNull($first);

        // A second answer (another phone) keeps the first time.
        $this->postJson('/api/players/contacts/asked', [], $auth)->assertOk();
        $this->assertEquals($first, $u->refresh()->contacts_asked_at);
        $this->getJson('/api/players/contacts/asked', $auth)->assertJsonPath('asked', true);
    }

    private function make(string $pid, array $extra = []): User
    {
        return User::create(array_merge([
            'name' => 'P ' . $pid, 'email' => strtolower($pid) . '@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => $pid, 'is_guest' => false,
        ], $extra));
    }

    public function test_the_contact_player_list_follows_the_account_to_any_phone(): void
    {
        $me = $this->make('HRN00801');
        $ravi = $this->make('HRN00802', ['name' => 'Ravi Kumar']);
        $teja = $this->make('HRN00803', ['name' => 'Teja']);
        $auth = ['Authorization' => 'Bearer ' . $this->token($me)];

        // Unknown ids and my own id are dropped; only real players are kept.
        $this->putJson('/api/players/contacts/players', ['player_ids' => ['HRN00802', 'HRN00803', 'HRN00801', 'HRN99999']], $auth)
            ->assertOk()->assertJsonPath('saved', 2);

        // Another phone: same list, with their Haraan names (no saved contact names, no numbers).
        $list = $this->getJson('/api/players/contacts/players', $auth)->assertOk()->json('data');
        $this->assertEqualsCanonicalizing(['HRN00802', 'HRN00803'], array_column($list, 'playerId'));
        $this->assertContains('Ravi Kumar', array_column($list, 'name'));
        $this->assertSame(['id', 'user_id', 'contact_user_id', 'created_at'], array_keys((array) \DB::table('contact_players')->first()));

        // A fresh match replaces the list.
        $this->putJson('/api/players/contacts/players', ['player_ids' => ['HRN00803']], $auth)->assertOk();
        $this->assertSame(['HRN00803'], array_column($this->getJson('/api/players/contacts/players', $auth)->json('data'), 'playerId'));

        // Deleting an account takes its rows with it.
        $teja->delete();
        $this->assertSame([], $this->getJson('/api/players/contacts/players', $auth)->json('data'));
    }

    public function test_signed_out_is_refused(): void
    {
        $this->getJson('/api/players/contacts/asked')->assertStatus(401);
    }
}
