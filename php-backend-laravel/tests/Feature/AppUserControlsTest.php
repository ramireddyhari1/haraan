<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Filament\Resources\AppUsers\Pages\EditAppUser;
use App\Filament\Resources\AppUsers\Pages\ListAppUsers;
use App\Filament\Resources\AppUsers\Pages\ViewAppUser;
use App\Models\AdminAction;
use App\Models\FeedRestriction;
use App\Models\MatchXpLedger;
use App\Models\MemberPlan;
use App\Models\Notification as InboxNotice;
use App\Models\PlayerReport;
use App\Models\User;
use App\Models\XpAdjustment;
use App\Services\AccountMerger;
use App\Services\PlayerXpLedgerService;
use App\Services\UserDataExport;
use Filament\Actions\Testing\TestAction;
use Filament\Facades\Filament;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Artisan;
use Illuminate\Support\Facades\Queue;
use Livewire\Livewire;
use Tests\TestCase;

/** /control → Users: the operator controls added 2026-12-16. */
class AppUserControlsTest extends TestCase
{
    use RefreshDatabase;

    private User $admin;

    protected function setUp(): void
    {
        parent::setUp();
        Queue::fake();
        Filament::setCurrentPanel(Filament::getPanel('control'));
        $this->admin = User::create([
            'name' => 'Root', 'email' => 'root@haraan.test', 'password' => bcrypt('Password123!'),
            'role' => 'ADMIN', 'status' => 'ACTIVE',
        ]);
        $this->actingAs($this->admin);
    }

    private function player(array $attrs = []): User
    {
        static $n = 0;
        $n++;

        return User::create(array_merge([
            'name' => "Player {$n}", 'email' => "p{$n}@example.com", 'password' => bcrypt('Password123!'),
            'role' => 'USER', 'status' => 'ACTIVE', 'phone' => '+91900000000'.$n,
        ], $attrs));
    }

    public function test_pages_render(): void
    {
        $u = $this->player(['batting_style' => 'Right-hand bat (old)']);

        Livewire::test(ListAppUsers::class)->assertOk()->assertCanSeeTableRecords([$u]);
        Livewire::test(\App\Filament\Resources\AppUsers\Widgets\AppUsersHeadlineWidget::class)->assertOk()->assertSee('never opened the app');
        Livewire::test(ViewAppUser::class, ['record' => $u->getKey()])->assertOk();
        Livewire::test(\App\Filament\Resources\AppUsers\Widgets\UserSummaryWidget::class, ['record' => $u])->assertOk()
            ->assertSee('Needs attention')->assertSee('Nothing open.')->assertDontSee('Same phone as');
        Livewire::test(EditAppUser::class, ['record' => $u->getKey()])->assertOk()
            ->assertSee('Right-hand bat (old) (current)');
    }

    public function test_timed_suspension_tells_the_player_why_and_lifts_itself(): void
    {
        $u = $this->player();
        $tv = (int) $u->token_version;

        Livewire::test(ViewAppUser::class, ['record' => $u->getKey()])
            ->callAction(TestAction::make('suspend'), ['length' => '3', 'reason' => 'Abusive messages'])
            ->assertHasNoActionErrors();

        $u->refresh();
        $this->assertSame('SUSPENDED', $u->status);
        $this->assertSame('Abusive messages', $u->suspension_reason);
        $this->assertTrue($u->suspended_until->between(now()->addDays(3)->subMinute(), now()->addDays(3)->addMinute()));
        $this->assertGreaterThan($tv, (int) $u->token_version);
        $this->assertStringContainsString('Reason: Abusive messages.', $u->suspensionMessage());
        $this->assertStringContainsString('It ends on', $u->suspensionMessage());
        $this->assertTrue(AdminAction::where('action', 'user.suspended')->where('subject_id', $u->id)->exists());

        $this->travel(4)->days();
        Artisan::call('users:lift-suspensions');
        $u->refresh();
        $this->assertSame('ACTIVE', $u->status);
        $this->assertNull($u->suspension_reason);
        $this->assertNull($u->suspended_until);
    }

    public function test_permanent_ban_is_not_lifted_by_the_job(): void
    {
        $u = $this->player();
        Livewire::test(ViewAppUser::class, ['record' => $u->getKey()])
            ->callAction(TestAction::make('suspend'), ['length' => 'ban', 'reason' => 'Fraud'])
            ->assertHasNoActionErrors();
        $this->travel(400)->days();
        Artisan::call('users:lift-suspensions');
        $this->assertSame('BANNED', $u->refresh()->status);
        $this->assertStringContainsString('banned', $u->suspensionMessage());
    }

    public function test_xp_adjustment_survives_the_next_settlement(): void
    {
        $u = $this->player();
        $pid = (string) $u->refresh()->player_id;
        MatchXpLedger::create(['player_id' => $pid, 'match_id' => 1, 'xp' => 100, 'is_ranked' => true, 'season_month' => now()->format('Y-m')]);
        PlayerXpLedgerService::reaggregatePlayerXp($pid);
        $this->assertSame(100, (int) $u->refresh()->ranked_xp);

        Livewire::test(ViewAppUser::class, ['record' => $u->getKey()])
            ->callAction(TestAction::make('adjustXp'), ['pool' => 'ranked', 'amount' => '-30', 'reason' => 'Fake match'])
            ->assertHasNoActionErrors();
        $this->assertSame(70, (int) $u->refresh()->ranked_xp);

        // A later settlement re-adds from the ledger — the correction must still apply.
        PlayerXpLedgerService::reaggregatePlayerXp($pid);
        $this->assertSame(70, (int) $u->refresh()->ranked_xp);

        // Never below zero.
        XpAdjustment::create(['user_id' => $u->id, 'player_id' => $pid, 'pool' => 'ranked', 'amount' => -1000, 'reason' => 'x']);
        PlayerXpLedgerService::reaggregatePlayerXp($pid);
        $this->assertSame(0, (int) $u->refresh()->ranked_xp);
    }

    public function test_message_moderation_and_membership_actions(): void
    {
        $u = $this->player();
        $reporter = $this->player();
        PlayerReport::create(['reporter_id' => $reporter->id, 'reported_id' => $u->id, 'reason' => 'spam', 'status' => 'open']);
        $plan = MemberPlan::query()->where('is_default', false)->where('is_active', true)->first()
            ?? MemberPlan::create(['code' => 'pro', 'name' => 'Pro', 'rank' => 1, 'is_default' => false, 'is_active' => true, 'sort' => 1]);

        $page = Livewire::test(ViewAppUser::class, ['record' => $u->getKey()]);
        $page->callAction(TestAction::make('message'), ['title' => 'Hello', 'body' => 'Your refund is done'])->assertHasNoActionErrors();
        $this->assertTrue(InboxNotice::where('audience_type', 'user')->where('audience_value', (string) $u->id)->where('title', 'Hello')->exists());

        $page->callAction(TestAction::make('closeReports'), ['outcome' => 'dismissed'])->assertHasNoActionErrors();
        $this->assertSame('dismissed', PlayerReport::first()->status);

        $page->callAction(TestAction::make('limitFeed'), ['types' => [FeedRestriction::NO_POSTING], 'days' => '7', 'reason' => 'Spam'])->assertHasNoActionErrors();
        $this->assertTrue(FeedRestriction::has($u->id, FeedRestriction::NO_POSTING));

        $page->callAction(TestAction::make('grantMembership'), ['plan_id' => $plan->id, 'days' => '30', 'note' => 'Tournament winner'])->assertHasNoActionErrors();
        $this->assertSame($plan->name, \App\Filament\Resources\AppUsers\Actions\UserActions::membership($u)?->plan?->name);
    }

    public function test_bulk_suspend_skips_self(): void
    {
        $a = $this->player();
        $b = $this->player();
        Livewire::test(ListAppUsers::class)
            ->callTableBulkAction('bulkSuspend', [$a, $b], ['length' => '1', 'reason' => 'Spam ring'])
            ->assertHasNoTableBulkActionErrors();
        $this->assertSame('SUSPENDED', $a->refresh()->status);
        $this->assertSame('SUSPENDED', $b->refresh()->status);
        $this->assertSame('ACTIVE', $this->admin->refresh()->status);
    }

    public function test_merge_moves_data_and_erases_the_duplicate(): void
    {
        $keep = $this->player(['phone' => null, 'district' => null]);
        $dup = $this->player(['district' => 'Kadapa', 'username' => 'dupehandle']);
        $other = $this->player();
        $dupPid = (string) $dup->refresh()->player_id;
        MatchXpLedger::create(['player_id' => $dupPid, 'match_id' => 7, 'xp' => 40, 'is_ranked' => true, 'season_month' => now()->format('Y-m')]);
        PlayerReport::create(['reporter_id' => $dup->id, 'reported_id' => $other->id, 'reason' => 'spam']);
        // Would become "keep reports keep" — must stay behind.
        PlayerReport::create(['reporter_id' => $dup->id, 'reported_id' => $keep->id, 'reason' => 'spam']);

        $preview = app(AccountMerger::class)->preview($dup, $keep);
        $this->assertSame(1, $preview['player_reports.reporter_id'] ?? null);

        $phone = $dup->phone;
        $result = app(AccountMerger::class)->merge($dup, $keep);

        $keep->refresh();
        $dup->refresh();
        $this->assertSame(1, PlayerReport::where('reporter_id', $keep->id)->where('reported_id', $other->id)->count());
        $this->assertSame(0, PlayerReport::where('reporter_id', $keep->id)->where('reported_id', $keep->id)->count());
        $this->assertSame(40, (int) $keep->ranked_xp);
        $this->assertSame('Kadapa', $keep->district);
        $this->assertSame($phone, $keep->phone);
        $this->assertSame('dupehandle', $keep->username);
        $this->assertSame('DELETED', strtoupper((string) $dup->status));
        $this->assertSame($keep->id, (int) $dup->merged_into_id);
        $this->assertContains('phone', $result['filled']);
    }

    public function test_export_leaves_out_secrets(): void
    {
        $u = $this->player();
        $data = app(UserDataExport::class)->build($u);
        $this->assertSame($u->email, $data['account']['email']);
        $this->assertArrayNotHasKey('password', $data['account']);
        $this->assertArrayNotHasKey('remember_token', $data['account']);
    }

    public function test_ops_cannot_merge_export_or_grant_membership(): void
    {
        $ops = User::create(['name' => 'Ops', 'email' => 'ops@haraan.test', 'password' => bcrypt('Password123!'), 'role' => 'OPS', 'status' => 'ACTIVE']);
        $this->actingAs($ops);
        $u = $this->player();
        Livewire::test(ViewAppUser::class, ['record' => $u->getKey()])
            ->assertActionVisible(TestAction::make('suspend'))
            ->assertActionHidden(TestAction::make('mergeDuplicate'))
            ->assertActionHidden(TestAction::make('exportData'))
            ->assertActionHidden(TestAction::make('grantMembership'));
    }
}
