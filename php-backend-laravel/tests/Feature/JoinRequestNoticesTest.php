<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\MatchJoinRequest;
use App\Models\User;
use App\Support\JwtService;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/** The bell's join-request rows: answerable while open, and honest about how they ended. */
final class JoinRequestNoticesTest extends TestCase
{
    use RefreshDatabase;

    private function player(string $name, string $pid): User
    {
        return User::create([
            'name' => $name, 'email' => strtolower($pid).'@haraan.test',
            'password' => Hash::make('secret-password'), 'role' => 'USER', 'status' => 'ACTIVE',
            'is_guest' => false, 'player_id' => $pid, 'state' => 'Andhra Pradesh',
            'district' => 'YSR Kadapa', 'primary_sport' => 'Football', 'sport_attributes' => ['position' => 'Forward', 'foot' => 'Right'],
        ]);
    }

    private function auth(User $user): array
    {
        $secret = (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me'));

        return ['Authorization' => 'Bearer '.JwtService::issueForUser($user->fresh(), $secret)];
    }

    private function openMatch(User $owner, array $attrs = []): LiveMatch
    {
        return LiveMatch::create(array_merge([
            'title' => 'Friendly', 'home' => 'Lions', 'away' => 'Bulls', 'home_score' => 0, 'away_score' => 0,
            'status' => 'Scheduled', 'sport' => 'cricket', 'user_id' => $owner->id, 'is_private' => false,
            'open_to_join' => true, 'slots_needed' => 3, 'scheduled_at' => now()->addDay(),
            'home_squad' => [['id' => null, 'name' => 'Ravi']], 'away_squad' => [],
        ], $attrs));
    }

    private function ask(User $who, LiveMatch $m): void
    {
        $this->postJson("/api/matches/{$m->id}/join", [], $this->auth($who))->assertCreated();
    }

    /** @return array<string, mixed>|null */
    private function joinRow(User $owner): ?array
    {
        $rows = $this->getJson('/api/notifications', $this->auth($owner))->assertOk()->json('notifications');

        return collect($rows)->firstWhere('title', 'New join request')['join'] ?? null;
    }

    public function test_an_open_request_can_be_accepted_from_the_bell(): void
    {
        $owner = $this->player('Owner', 'HRN001');
        $sai = $this->player('Sai', 'HRN002');
        $m = $this->openMatch($owner);
        $this->ask($sai, $m);

        $row = $this->joinRow($owner);
        $this->assertSame('pending', $row['state']);

        $this->postJson("/api/matches/join-requests/{$row['id']}/respond", ['action' => 'accept'], $this->auth($owner))->assertOk();

        $row = $this->joinRow($owner);
        $this->assertSame('accepted', $row['state']);
        $this->assertSame('Bulls', $row['team']);
    }

    public function test_declined_and_withdrawn_requests_say_so(): void
    {
        $owner = $this->player('Owner', 'HRN001');
        $sai = $this->player('Sai', 'HRN002');
        $m = $this->openMatch($owner);
        $this->ask($sai, $m);
        MatchJoinRequest::query()->update(['status' => 'declined']);
        $this->assertSame('declined', $this->joinRow($owner)['state']);
        MatchJoinRequest::query()->update(['status' => 'cancelled']);
        $this->assertSame('cancelled', $this->joinRow($owner)['state']);
    }

    public function test_a_finished_match_ends_its_requests_and_refuses_an_accept(): void
    {
        $owner = $this->player('Owner', 'HRN001');
        $m = $this->openMatch($owner);
        $this->ask($this->player('Sai', 'HRN002'), $m);
        $m->update(['status' => 'Lions won by 4 runs']);

        $row = $this->joinRow($owner);
        $this->assertSame('ended', $row['state']);
        $this->postJson("/api/matches/join-requests/{$row['id']}/respond", ['action' => 'accept'], $this->auth($owner))->assertStatus(422);
        $this->assertSame([], $m->fresh()->away_squad);
    }

    public function test_a_match_nobody_started_lets_its_requests_lapse(): void
    {
        $owner = $this->player('Owner', 'HRN001');
        $m = $this->openMatch($owner);
        $this->ask($this->player('Sai', 'HRN002'), $m);
        $m->update(['scheduled_at' => now()->subHours(3)]);
        $this->assertSame('pending', $this->joinRow($owner)['state']);
        $m->update(['scheduled_at' => now()->subDays(3)]);
        $this->assertSame('closed', $this->joinRow($owner)['state']);
    }

    public function test_a_deleted_match_leaves_a_closed_notice(): void
    {
        $owner = $this->player('Owner', 'HRN001');
        $m = $this->openMatch($owner);
        $this->ask($this->player('Sai', 'HRN002'), $m);
        MatchJoinRequest::query()->delete();
        $m->delete();
        $this->assertSame('closed', $this->joinRow($owner)['state']);
    }

    public function test_a_notice_with_no_request_behind_it_offers_nothing(): void
    {
        $owner = $this->player('Owner', 'HRN001');
        foreach (['Test User wants to join', "Your request to join Lions vs Bulls wasn't accepted this time."] as $body) {
            \App\Models\Notification::create(['title' => 'Join request update', 'body' => $body, 'audience_type' => 'user',
                'audience_value' => (string) $owner->id, 'status' => 'sent', 'deep_link' => 'haraan://matches/scheduled']);
        }
        $joins = collect($this->getJson('/api/notifications', $this->auth($owner))->json('notifications'))->pluck('join.state', 'body');
        $this->assertSame('closed', $joins['Test User wants to join']);
        $this->assertNull($joins["Your request to join Lions vs Bulls wasn't accepted this time."]);
    }

    public function test_two_players_asking_for_one_match_are_kept_apart(): void
    {
        $owner = $this->player('Owner', 'HRN001');
        $sai = $this->player('Sai', 'HRN002');
        $m = $this->openMatch($owner);
        $this->ask($sai, $m);
        $this->ask($this->player('Ram', 'HRN003'), $m);
        MatchJoinRequest::query()->where('requester_id', $sai->id)->update(['status' => 'declined']);

        $states = collect($this->getJson('/api/notifications', $this->auth($owner))->json('notifications'))
            ->mapWithKeys(fn ($n) => [strtok($n['body'], ' ') => $n['join']['state']])->all();
        $this->assertEquals(['Sai' => 'declined', 'Ram' => 'pending'], $states);
    }
}
