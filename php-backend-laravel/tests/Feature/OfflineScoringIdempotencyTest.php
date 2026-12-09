<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\User;
use App\Support\JwtService;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * Offline scoring: the phone queues each action under its own id and resends until a send
 * is acknowledged. A resent ball, wicket or undo must land exactly once.
 */
final class OfflineScoringIdempotencyTest extends TestCase
{
    use RefreshDatabase;

    /** @return array{0: LiveMatch, 1: callable} */
    private function liveMatch(): array
    {
        $creator = User::create([
            'name' => 'Scorer', 'email' => 'scorer@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => 'HRNS1', 'is_guest' => false,
            'state' => 'Andhra Pradesh', 'district' => 'YSR Kadapa', 'primary_sport' => 'Cricket',
            'sport_attributes' => ['role' => 'Batter', 'batting' => 'Right', 'bowling' => 'Right-arm medium'],
        ]);
        $m = LiveMatch::create([
            'title' => 'A v B', 'home' => 'ANT', 'away' => 'BEE', 'home_full' => 'Ants', 'away_full' => 'Bees',
            'home_score' => 0, 'away_score' => 0, 'status' => 'Scheduled', 'sport' => 'cricket',
            'competition' => '5 overs', 'user_id' => $creator->id,
            'home_squad' => [['id' => null, 'name' => 'Asha'], ['id' => null, 'name' => 'Arun'], ['id' => null, 'name' => 'Anil']],
            'away_squad' => [['id' => null, 'name' => 'Bala'], ['id' => null, 'name' => 'Bhanu']],
        ]);
        $token = JwtService::issueForUser($creator, (string) (config('app.jwt_secret') ?: env('JWT_SECRET', 'change_me')));
        $act = fn (array $body) => $this->withHeaders(['Authorization' => 'Bearer '.$token])
            ->postJson("/api/matches/{$m->id}/score-action", $body);

        return [$m, $act];
    }

    private function logged(LiveMatch $m): int
    {
        return DB::table('match_actions')->where('match_id', $m->id)->count();
    }

    public function test_a_resent_action_lands_once(): void
    {
        [$m, $act] = $this->liveMatch();
        $act(['type' => 'start', 'client_id' => 'start-0001', 'innings' => 1, 'batting_team' => 1,
            'striker_id' => 'Asha', 'non_striker_id' => 'Arun', 'bowler_id' => 'Bala'])->assertSuccessful();
        $act(['type' => 'start', 'client_id' => 'start-0001', 'innings' => 1, 'batting_team' => 1,
            'striker_id' => 'Asha', 'non_striker_id' => 'Arun', 'bowler_id' => 'Bala'])
            ->assertOk()->assertJsonPath('duplicate', true);

        $four = ['type' => 'runs', 'value' => 4, 'client_id' => 'ball-0001'];
        $act($four)->assertSuccessful();
        $act($four)->assertOk()->assertJsonPath('duplicate', true);
        $act($four)->assertOk()->assertJsonPath('duplicate', true);

        $wicket = ['type' => 'wicket', 'dismissal' => 'bowled', 'new_batsman_id' => 'Anil', 'client_id' => 'ball-0002'];
        $act($wicket)->assertSuccessful();
        $act($wicket)->assertOk()->assertJsonPath('duplicate', true);

        $m->refresh();
        self::assertSame(3, $this->logged($m), 'start, four, wicket — each once');
        self::assertSame('0.2', (string) $m->overs);
        self::assertSame(4, (int) $m->home_score);
    }

    public function test_a_resent_undo_takes_back_one_action_only(): void
    {
        [$m, $act] = $this->liveMatch();
        $act(['type' => 'start', 'client_id' => 'start-0001', 'innings' => 1, 'batting_team' => 1,
            'striker_id' => 'Asha', 'non_striker_id' => 'Arun', 'bowler_id' => 'Bala'])->assertSuccessful();
        $act(['type' => 'runs', 'value' => 1, 'client_id' => 'ball-0001'])->assertSuccessful();
        $act(['type' => 'runs', 'value' => 6, 'client_id' => 'ball-0002'])->assertSuccessful();

        $undo = ['type' => 'undo', 'undo_of' => 'ball-0002', 'client_id' => 'undo-0001'];
        $act($undo)->assertSuccessful();
        $act($undo)->assertOk()->assertJsonPath('duplicate', true);

        $m->refresh();
        self::assertSame(2, $this->logged($m), 'only the six came off');
        self::assertSame('0.1', (string) $m->overs);
        self::assertSame(1, (int) $m->home_score);
    }

    public function test_actions_without_an_id_still_work_as_before(): void
    {
        [$m, $act] = $this->liveMatch();
        $act(['type' => 'start', 'innings' => 1, 'batting_team' => 1,
            'striker_id' => 'Asha', 'non_striker_id' => 'Arun', 'bowler_id' => 'Bala'])->assertSuccessful();
        $act(['type' => 'runs', 'value' => 2])->assertSuccessful();
        $act(['type' => 'runs', 'value' => 2])->assertSuccessful();
        self::assertSame(3, $this->logged($m), 'two separate twos, not a duplicate');
        $act(['type' => 'undo'])->assertSuccessful();
        self::assertSame(2, $this->logged($m));
    }
}
