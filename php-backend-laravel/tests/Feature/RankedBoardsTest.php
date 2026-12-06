<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\MatchXpLedger;
use App\Models\User;
use App\Services\MatchVerificationService;
use App\Services\VenueVerificationService;
use App\Support\JwtService;
use App\Support\PlatformRules;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * Finished matches reach the District/State/India boards without anyone confirming
 * (/control → "Unconfirmed matches count on the boards"), and a captain can still
 * confirm a low-trust result afterwards to raise it to medium trust.
 */
final class RankedBoardsTest extends TestCase
{
    use RefreshDatabase;

    private function player(string $pid): User
    {
        return User::create([
            'name' => "P {$pid}", 'email' => strtolower($pid).'@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => $pid, 'is_guest' => false,
            'state' => 'Andhra Pradesh', 'district' => 'YSR Kadapa', 'primary_sport' => 'Football',
            'sport_attributes' => ['position' => 'Midfielder', 'foot' => 'Right'],
        ]);
    }

    private function auth(User $u): array
    {
        return ['Authorization' => 'Bearer '.JwtService::issueForUser($u, (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me')))];
    }

    /** Two registered players a side, no captain → settles at low trust on finish. */
    private function finishedMatch(): LiveMatch
    {
        foreach (['HRNH1', 'HRNH2', 'HRNA1', 'HRNA2'] as $pid) {
            $this->player($pid);
        }
        $m = LiveMatch::create([
            'title' => 'VON vs MAD', 'home' => 'VON', 'away' => 'MAD', 'home_score' => 90, 'away_score' => 60,
            'status' => 'VON won by 30 runs', 'sport' => 'cricket', 'completed_at' => now(), 'result' => 'home',
            'home_squad' => [['id' => 'HRNH1', 'name' => 'H1'], ['id' => 'HRNH2', 'name' => 'H2']],
            'away_squad' => [['id' => 'HRNA1', 'name' => 'A1'], ['id' => 'HRNA2', 'name' => 'A2']],
        ]);
        VenueVerificationService::onMatchCompleted($m);

        return $m->refresh();
    }

    public function test_unconfirmed_match_reaches_the_district_board(): void
    {
        $m = $this->finishedMatch();

        self::assertSame('low', $m->trust_level);
        self::assertTrue((bool) $m->is_ranked);

        $board = $this->getJson('/api/leaderboards/district?location=YSR%20Kadapa')->assertOk()->json('data');
        self::assertCount(4, $board);
    }

    public function test_switching_the_rule_off_keeps_unconfirmed_matches_off_the_boards(): void
    {
        PlatformRules::save(['xp.rank_low_trust' => false]);
        $m = $this->finishedMatch();

        self::assertFalse((bool) $m->is_ranked);
        $this->getJson('/api/leaderboards/district?location=YSR%20Kadapa')->assertOk()->assertJsonCount(0, 'data');
    }

    public function test_both_sides_confirming_a_settled_low_match_raises_it_to_medium(): void
    {
        $m = $this->finishedMatch();
        $lowXp = (int) MatchXpLedger::where('match_id', $m->id)->where('player_id', 'HRNH1')->value('xp');

        $h1 = User::where('player_id', 'HRNH1')->first();
        $a1 = User::where('player_id', 'HRNA1')->first();

        $this->withHeaders($this->auth($h1))->getJson("/api/matches/{$m->id}/rewards")
            ->assertOk()->assertJsonPath('data.competitive_xp.confirm_side', 'home');

        $this->withHeaders($this->auth($h1))->postJson("/api/matches/{$m->id}/confirm", ['side' => 'home'])->assertOk();
        // Signing twice is harmless.
        $this->withHeaders($this->auth($h1))->postJson("/api/matches/{$m->id}/confirm", ['side' => 'home'])->assertOk();
        $this->withHeaders($this->auth($h1))->getJson("/api/matches/{$m->id}/rewards")
            ->assertOk()->assertJsonPath('data.competitive_xp.confirm_side', null);

        $this->withHeaders($this->auth($a1))->postJson("/api/matches/{$m->id}/confirm", ['side' => 'away'])->assertOk();

        $m->refresh();
        self::assertSame('medium', $m->trust_level);
        self::assertTrue((bool) $m->is_ranked);
        $mediumXp = (int) MatchXpLedger::where('match_id', $m->id)->where('player_id', 'HRNH1')->value('xp');
        self::assertGreaterThan($lowXp, $mediumXp);

        // Now confirmed: nothing more to sign.
        $this->withHeaders($this->auth($a1))->postJson("/api/matches/{$m->id}/confirm", ['side' => 'away'])->assertStatus(409);
    }

    public function test_rerank_command_lifts_past_matches_and_keeps_their_month(): void
    {
        PlatformRules::save(['xp.rank_low_trust' => false]);
        $m = $this->finishedMatch();
        MatchXpLedger::where('match_id', $m->id)->update(['season_month' => '2026-11', 'awarded_at' => '2026-11-20 10:00:00']);
        self::assertFalse((bool) $m->is_ranked);

        PlatformRules::save(['xp.rank_low_trust' => true]);
        $this->artisan('actionboard:rerank')->assertSuccessful();

        self::assertTrue((bool) $m->refresh()->is_ranked);
        self::assertSame(4, MatchXpLedger::where('match_id', $m->id)->where('is_ranked', true)->where('season_month', '2026-11')->count());
        self::assertFalse(MatchVerificationService::rerank($m)); // idempotent
    }
}
