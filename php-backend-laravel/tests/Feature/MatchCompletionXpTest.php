<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Models\LiveMatch;
use App\Models\MatchXpLedger;
use App\Models\User;
use App\Services\MatchCompletion;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * Finishing a match writes one XP ledger row per registered player, however many times the
 * completion runs and even when a gully "common player" is listed in both squads (matches
 * 135 and 139 on prod, 2026-12-17, failed on the (player_id, match_id) unique index).
 */
final class MatchCompletionXpTest extends TestCase
{
    use RefreshDatabase;

    private function player(string $pid): User
    {
        return User::create([
            'name' => "P {$pid}", 'email' => strtolower($pid).'@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'player_id' => $pid, 'is_guest' => false,
            'state' => 'Andhra Pradesh', 'district' => 'YSR Kadapa', 'player_role' => 'All-rounder',
        ]);
    }

    /** @param list<array{id: ?string, name: string}> $home @param list<array{id: ?string, name: string}> $away */
    private function finishedMatch(array $home, array $away): LiveMatch
    {
        return LiveMatch::create([
            'title' => 'VON vs MAD', 'home' => 'VON', 'away' => 'MAD', 'home_score' => 10, 'away_score' => 0,
            'status' => 'VON won by 10 runs', 'completed_at' => now(), 'sport' => 'cricket',
            'home_squad' => $home, 'away_squad' => $away,
        ]);
    }

    private function complete(LiveMatch $m): void
    {
        app(MatchCompletion::class)->followThrough((int) $m->id, true);
    }

    /** @return array<string, int> player_id => rows */
    private function rowsPerPlayer(LiveMatch $m): array
    {
        return MatchXpLedger::where('match_id', $m->id)->get()
            ->countBy(fn (MatchXpLedger $r): string => (string) $r->player_id)->all();
    }

    public function test_finishing_a_match_twice_keeps_one_row_per_player_and_the_same_totals(): void
    {
        foreach (['HRNH1', 'HRNH2', 'HRNA1'] as $pid) {
            $this->player($pid);
        }
        $m = $this->finishedMatch(
            [['id' => 'HRNH1', 'name' => 'H1'], ['id' => 'HRNH2', 'name' => 'H2'], ['id' => null, 'name' => 'Guest']],
            [['id' => 'HRNA1', 'name' => 'A1']],
        );

        $this->complete($m);
        $firstRows = $this->rowsPerPlayer($m);
        $firstTotals = User::orderBy('player_id')->get(['player_id', 'ranked_xp', 'casual_xp'])->toArray();
        $firstSum = (int) MatchXpLedger::where('match_id', $m->id)->sum('xp');

        $this->complete($m);

        self::assertSame(['HRNA1' => 1, 'HRNH1' => 1, 'HRNH2' => 1], collect($firstRows)->sortKeys()->all());
        self::assertSame($firstRows, $this->rowsPerPlayer($m));
        self::assertSame($firstSum, (int) MatchXpLedger::where('match_id', $m->id)->sum('xp'));
        self::assertGreaterThan(0, $firstSum);
        self::assertSame($firstTotals, User::orderBy('player_id')->get(['player_id', 'ranked_xp', 'casual_xp'])->toArray());
    }

    public function test_a_player_in_both_squads_is_credited_once_for_the_home_side(): void
    {
        foreach (['HRNC1', 'HRNH1', 'HRNA1'] as $pid) {
            $this->player($pid);
        }
        $m = $this->finishedMatch(
            [['id' => 'HRNC1', 'name' => 'Common'], ['id' => 'HRNH1', 'name' => 'H1']],
            [['id' => 'HRNC1', 'name' => 'Common'], ['id' => 'HRNA1', 'name' => 'A1']],
        );

        $this->complete($m);
        $this->complete($m);

        self::assertSame(
            ['HRNA1' => 1, 'HRNC1' => 1, 'HRNH1' => 1],
            collect($this->rowsPerPlayer($m))->sortKeys()->all(),
        );
        // Credited with the home side: the same win XP as the other home player.
        $common = MatchXpLedger::where('match_id', $m->id)->where('player_id', 'HRNC1')->firstOrFail();
        $home = MatchXpLedger::where('match_id', $m->id)->where('player_id', 'HRNH1')->firstOrFail();
        self::assertSame($home->win_xp, $common->win_xp);
        // The player's total is exactly what the one row says.
        $u = User::where('player_id', 'HRNC1')->firstOrFail();
        self::assertSame((int) $common->xp, (int) $u->ranked_xp + (int) $u->casual_xp);
    }
}
