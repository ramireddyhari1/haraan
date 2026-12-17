<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Filament\Resources\LiveMatches\Pages\ListLiveMatches;
use App\Filament\Resources\LiveMatches\Pages\ViewLiveMatch;
use App\Filament\Resources\LiveMatches\RelationManagers\JoinRequestsRelationManager;
use App\Models\AdminAction;
use App\Models\LiveMatch;
use App\Models\MatchJoinRequest;
use App\Models\MatchXpLedger;
use App\Models\User;
use App\Services\PlayerXpLedgerService;
use Filament\Actions\Testing\TestAction;
use Filament\Facades\Filament;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Livewire\Livewire;
use Tests\TestCase;

/** /control → Game Hub → Matches: full controls (2026-12-17). */
class MatchControlsTest extends TestCase
{
    use RefreshDatabase;

    private User $admin;

    private User $creator;

    protected function setUp(): void
    {
        parent::setUp();
        Filament::setCurrentPanel(Filament::getPanel('control'));
        $mk = fn (array $a): User => User::create($a + ['password' => bcrypt('Password123!'), 'status' => 'ACTIVE']);
        $this->admin = $mk(['name' => 'Root', 'email' => 'root@haraan.test', 'role' => 'ADMIN']);
        $this->creator = $mk(['name' => 'Sai Kiran', 'email' => 'sai@example.com', 'role' => 'USER', 'player_id' => 'HRN00004']);
        $this->actingAs($this->admin);
    }

    private function match(array $a = []): LiveMatch
    {
        return LiveMatch::create($a + [
            'home' => 'Power', 'away' => 'Vontimitta', 'sport' => 'cricket', 'status' => 'Live',
            'user_id' => $this->creator->id, 'district' => 'Kadapa', 'competition' => '6 Over Match',
            'home_squad' => [['id' => 'HRN00004', 'name' => 'Sai Kiran', 'isCaptain' => true]],
            'away_squad' => [['id' => null, 'name' => 'Guest Ravi']],
        ]);
    }

    private function xpRow(LiveMatch $m, int $xp = 40): void
    {
        MatchXpLedger::create(['player_id' => 'HRN00004', 'match_id' => $m->id, 'xp' => $xp, 'base_xp' => 20,
            'trust_level' => 'low', 'trust_multiplier' => 1, 'diversity_multiplier' => 1, 'is_ranked' => false,
            'won' => true, 'mom' => false, 'season_month' => now()->format('Y-m'), 'awarded_at' => now(), 'sport' => 'cricket']);
    }

    public function test_finished_counts_cricket_result_lines_and_rows_read_like_a_scorecard(): void
    {
        $won = $this->match(['status' => 'Power won by 2 wickets', 'completed_at' => now()]);
        $live = $this->match(['home' => 'RCB', 'away' => 'CSK']);
        $this->match(['home' => 'A', 'away' => 'B', 'status' => 'Abandoned']);

        Livewire::test(ListLiveMatches::class)->assertOk()
            ->assertSee('finished')->assertSee('abandoned')
            ->assertSee('Power vs Vontimitta')->assertSee('Power won by 2 wickets')
            ->assertCanSeeTableRecords([$won, $live]);

        Livewire::withQueryParams(['tab' => 'finished'])->test(ListLiveMatches::class)
            ->assertCanSeeTableRecords([$won])->assertCanNotSeeTableRecords([$live]);
    }

    public function test_a_match_left_live_shows_as_stuck(): void
    {
        $stuck = $this->match();
        LiveMatch::whereKey($stuck->id)->update(['updated_at' => now()->subHours(8)]);

        Livewire::withQueryParams(['tab' => 'stuck'])->test(ListLiveMatches::class)
            ->assertCanSeeTableRecords([$stuck])->assertSee('no scoring for');
    }

    public function test_match_page_shows_squads_and_finish_works(): void
    {
        $m = $this->match();

        Livewire::test(ViewLiveMatch::class, ['record' => $m->getKey()])->assertOk()
            ->assertSee('Sai Kiran')->assertSee('Guest Ravi')->assertSee('captain')
            ->callAction(TestAction::make('finishMatch'), ['outcome' => 'custom', 'line' => 'Power won by 12 runs'])
            ->assertHasNoActionErrors();

        $m->refresh();
        $this->assertNotNull($m->completed_at);
        $this->assertSame('Power won by 12 runs', $m->status);
        $this->assertTrue(AdminAction::where('action', 'match.finished')->where('subject_id', $m->id)->exists());
    }

    public function test_abandon_then_reopen(): void
    {
        $m = $this->match();
        $page = Livewire::test(ViewLiveMatch::class, ['record' => $m->getKey()]);

        $page->callAction(TestAction::make('abandon'))->assertHasNoActionErrors();
        $this->assertTrue($m->refresh()->isAbandoned());

        $page->callAction(TestAction::make('reopen'))->assertHasNoActionErrors();
        $this->assertSame('Live', $m->refresh()->status);
        $this->assertNull($m->completed_at);
    }

    public function test_hidden_match_leaves_the_app_but_its_players_still_see_it(): void
    {
        $m = $this->match();
        $stranger = User::create(['name' => 'X', 'email' => 'x@example.com', 'password' => bcrypt('x12345678'), 'role' => 'USER']);

        Livewire::test(ViewLiveMatch::class, ['record' => $m->getKey()])
            ->callAction(TestAction::make('hide'), ['reason' => 'Abusive team names'])->assertHasNoActionErrors();

        $m->refresh();
        $this->assertNotNull($m->hidden_at);
        $this->assertFalse(LiveMatch::visibleTo($stranger)->whereKey($m->id)->exists());
        $this->assertFalse($m->isVisibleTo($stranger));
        $this->assertTrue($m->isVisibleTo($this->creator));

        Livewire::test(ViewLiveMatch::class, ['record' => $m->getKey()])
            ->callAction(TestAction::make('unhide'))->assertHasNoActionErrors();
        $this->assertTrue(LiveMatch::visibleTo($stranger)->whereKey($m->id)->exists());
    }

    public function test_remove_xp_sticks_until_given_back(): void
    {
        $m = $this->match(['status' => 'Completed', 'completed_at' => now(), 'verification_status' => 'settled', 'trust_level' => 'low']);
        $this->xpRow($m);

        Livewire::test(ViewLiveMatch::class, ['record' => $m->getKey()])
            ->callAction(TestAction::make('removeXp'), ['reason' => 'Fake match'])->assertHasNoActionErrors();

        $m->refresh();
        $this->assertSame('voided', $m->verification_status);
        $this->assertSame(0, MatchXpLedger::where('match_id', $m->id)->count());

        PlayerXpLedgerService::award($m); // e.g. a later re-settle
        $this->assertSame(0, MatchXpLedger::where('match_id', $m->id)->count(), 'Removed XP must not come back by itself.');

        Livewire::test(ViewLiveMatch::class, ['record' => $m->getKey()])
            ->callAction(TestAction::make('restoreXp'))->assertHasNoActionErrors();
        $this->assertSame('settled', $m->refresh()->verification_status);
    }

    public function test_make_private_takes_xp_back(): void
    {
        $m = $this->match(['status' => 'Completed', 'completed_at' => now(), 'verification_status' => 'settled']);
        $this->xpRow($m);

        Livewire::test(ViewLiveMatch::class, ['record' => $m->getKey()])
            ->callAction(TestAction::make('togglePrivate'))->assertHasNoActionErrors();

        $m->refresh();
        $this->assertTrue($m->is_private);
        $this->assertNotNull($m->join_code);
        $this->assertSame(0, MatchXpLedger::where('match_id', $m->id)->count());
    }

    public function test_edit_names_and_give_to_another_scorer(): void
    {
        $m = $this->match();
        $other = User::create(['name' => 'Teja', 'email' => 'teja@example.com', 'password' => bcrypt('x12345678'), 'role' => 'USER']);
        $page = Livewire::test(ViewLiveMatch::class, ['record' => $m->getKey()]);

        $page->callAction(TestAction::make('editMatch'), ['home' => 'Power XI', 'away' => 'Vontimitta'])->assertHasNoActionErrors();
        $this->assertSame('Power XI', $m->refresh()->home);
        $log = AdminAction::where('action', 'match.edited')->where('subject_id', $m->id)->first();
        $this->assertSame('Power', $log->meta['changes']['home']['from']);

        $page->callAction(TestAction::make('transferOwner'), ['user_id' => $other->id])->assertHasNoActionErrors();
        $this->assertSame($other->id, (int) $m->refresh()->user_id);
    }

    public function test_admin_can_let_a_player_join(): void
    {
        $m = $this->match(['status' => 'Scheduled', 'open_to_join' => true, 'slots_needed' => 1]);
        $p = User::create(['name' => 'Ravi', 'email' => 'ravi@example.com', 'password' => bcrypt('x12345678'), 'role' => 'USER', 'player_id' => 'HRN00099']);
        $req = MatchJoinRequest::create(['match_id' => $m->id, 'requester_id' => $p->id, 'status' => MatchJoinRequest::PENDING]);

        Livewire::test(JoinRequestsRelationManager::class, ['ownerRecord' => $m, 'pageClass' => ViewLiveMatch::class])
            ->callTableAction('accept', $req, ['side' => 'away'])->assertHasNoTableActionErrors();

        $m->refresh();
        $this->assertSame(MatchJoinRequest::ACCEPTED, $req->refresh()->status);
        $this->assertContains('HRN00099', collect($m->away_squad)->pluck('id')->all());
        $this->assertFalse($m->open_to_join, 'Last slot taken, so it stops taking players.');
    }

    public function test_delete_needs_a_reason_and_is_logged(): void
    {
        $m = $this->match();
        $this->xpRow($m);

        Livewire::test(ViewLiveMatch::class, ['record' => $m->getKey()])
            ->callAction(TestAction::make('deleteMatch'), ['reason' => ''])->assertHasActionErrors(['reason']);

        Livewire::test(ViewLiveMatch::class, ['record' => $m->getKey()])
            ->callAction(TestAction::make('deleteMatch'), ['reason' => 'Test match'])->assertHasNoActionErrors();

        $this->assertNull(LiveMatch::find($m->id));
        $this->assertSame(0, MatchXpLedger::where('match_id', $m->id)->count());
        $this->assertSame('Test match', AdminAction::where('action', 'match.deleted')->first()->meta['reason']);
    }

    public function test_bulk_abandon_skips_finished(): void
    {
        $live = $this->match();
        $done = $this->match(['status' => 'Completed', 'completed_at' => now()]);

        Livewire::test(ListLiveMatches::class)
            ->callTableBulkAction('bulkAbandon', [$live, $done])->assertHasNoTableBulkActionErrors();

        $this->assertTrue($live->refresh()->isAbandoned());
        $this->assertSame('Completed', $done->refresh()->status);
    }
}
