<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Http\Controllers\Api\LiveMatchController;
use App\Models\LiveMatch;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/** The "Recent overs" list: every over, newest first, with bowler, batters who faced, and the score at its end. */
final class MatchOverLogTest extends TestCase
{
    use RefreshDatabase;

    public function test_each_over_names_its_bowler_and_batters_and_ends_on_the_running_score(): void
    {
        $creator = User::create([
            'name' => 'Scorer', 'email' => 'scorer@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => 'HRNS0', 'is_guest' => false,
        ]);
        $m = LiveMatch::create([
            'title' => 'Ants vs Bees', 'home' => 'ANT', 'away' => 'BEE', 'home_full' => 'Ants', 'away_full' => 'Bees',
            'home_score' => 0, 'away_score' => 0, 'status' => 'Live', 'sport' => 'cricket', 'user_id' => $creator->id,
            'home_squad' => [['id' => 'A1', 'name' => 'Asha'], ['id' => 'A2', 'name' => 'Arun'], ['id' => 'A3', 'name' => 'Anil']],
            'away_squad' => [['id' => 'B1', 'name' => 'Bala'], ['id' => 'B2', 'name' => 'Bhim']],
        ]);

        $log = [
            ['start', ['batting_team' => 1, 'striker_id' => 'A1', 'non_striker_id' => 'A2', 'bowler_id' => 'B1']],
            ['runs', ['value' => 4]],
            ['runs', ['value' => 1]],      // strike to Arun
            ['wide', ['value' => 1]],
            ['runs', ['value' => 0]],
            ['wicket', ['dismissal' => 'bowled', 'new_batsman_id' => 'A3']],
            ['runs', ['value' => 0]],
            ['runs', ['value' => 6]],      // over 1: 12 runs, 12-1
            ['change_bowler', ['bowler_id' => 'B2']],
            ['runs', ['value' => 1]],      // over 2 so far: 1 run, 13-1
        ];
        foreach ($log as [$type, $payload]) {
            DB::table('match_actions')->insert([
                'match_id' => $m->id, 'action_type' => $type, 'payload' => json_encode($payload),
                'created_by' => $creator->id, 'created_at' => now(), 'updated_at' => now(),
            ]);
        }

        $payload = app(LiveMatchController::class)->detailPayload($m);
        $overs = $payload['overLog'];

        // What the scorecard's player sheet reads: who faced and bowled each ball, and the
        // batter's share of its runs, agreeing with the card beside it.
        $balls = array_filter($payload['commentary'], fn ($e) => $e['kind'] === 'ball');
        $asha = array_filter($balls, fn ($e) => $e['striker'] === 'Asha' && $e['label'] !== 'wd');
        $card = collect($payload['inningsCards'][0]['batters'])->firstWhere('name', 'Asha');
        self::assertSame($card['runs'], array_sum(array_column($asha, 'batRuns')));
        self::assertCount($card['balls'], $asha);
        self::assertSame(0, array_sum(array_column(array_filter($balls, fn ($e) => $e['label'] === 'wd'), 'batRuns')));

        self::assertCount(2, $overs);
        self::assertSame(2, $overs[0]['over'], 'newest first');
        self::assertSame('Bhim', $overs[0]['bowler']);
        self::assertSame(['1'], $overs[0]['balls']);
        self::assertSame('13-1', $overs[0]['score']);

        self::assertSame(1, $overs[1]['over']);
        self::assertSame('Bala', $overs[1]['bowler']);
        self::assertSame(['Asha', 'Arun', 'Anil'], $overs[1]['batters']);
        self::assertSame(['4', '1', 'WD', '0', 'W', '0', '6'], $overs[1]['balls']);
        self::assertSame(12, $overs[1]['runs']);
        self::assertSame('12-1', $overs[1]['score']);
    }
}
