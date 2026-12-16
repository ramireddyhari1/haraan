<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Filament\Resources\Partners\PartnerResource;
use App\Filament\Resources\Partners\Pages\EditPartner;
use App\Filament\Resources\Partners\Pages\ListPartners;
use App\Filament\Resources\Partners\Pages\ViewPartner;
use App\Filament\Resources\Partners\Widgets\PartnerSummaryWidget;
use App\Filament\Resources\Partners\Widgets\PartnersHeadlineWidget;
use App\Models\PartnerManager;
use App\Models\PartnerUpdate;
use App\Models\User;
use App\Support\PartnerUpdates;
use Filament\Actions\Testing\TestAction;
use Filament\Facades\Filament;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Queue;
use Livewire\Livewire;
use Tests\TestCase;

/** /control → Partners: the operator controls added 2026-12-16. */
class PartnerControlsTest extends TestCase
{
    use RefreshDatabase;

    private User $admin;

    protected function setUp(): void
    {
        parent::setUp();
        Queue::fake();
        PartnerUpdates::$sideEffects = false;
        Filament::setCurrentPanel(Filament::getPanel('control'));
        $this->admin = User::create([
            'name' => 'Root', 'email' => 'root@haraan.test', 'password' => bcrypt('Password123!'),
            'role' => 'ADMIN', 'status' => 'ACTIVE',
        ]);
        $this->actingAs($this->admin);
    }

    protected function tearDown(): void
    {
        PartnerUpdates::$sideEffects = true;
        parent::tearDown();
    }

    private function partner(array $attrs = []): User
    {
        static $n = 0;
        $n++;

        return User::create(array_merge([
            'name' => "Turf {$n}", 'email' => "turf{$n}@example.com", 'password' => bcrypt('Password123!'),
            'role' => 'PARTNER', 'partner_type' => 'venue', 'status' => 'ACTIVE', 'phone' => '+91910000000'.$n,
        ], $attrs));
    }

    public function test_pages_render_with_plain_summary(): void
    {
        $p = $this->partner();
        Livewire::test(ListPartners::class)->assertOk()->assertCanSeeTableRecords([$p]);
        Livewire::test(PartnersHeadlineWidget::class)->assertOk()->assertSee('with nothing listed')->assertSee('without a payout account');
        Livewire::test(ViewPartner::class, ['record' => $p->getKey()])->assertOk();
        Livewire::test(PartnerSummaryWidget::class, ['record' => $p])->assertOk()
            ->assertSee('Owed now')->assertSee('Has nothing listed')->assertSee('No payout account');
        Livewire::test(EditPartner::class, ['record' => $p->getKey()])->assertOk()
            ->assertFormFieldIsHidden('password')->assertFormFieldIsHidden('status');
    }

    public function test_partners_can_never_be_hard_deleted(): void
    {
        $p = $this->partner();
        $this->assertFalse(PartnerResource::canDelete($p));
        Livewire::test(EditPartner::class, ['record' => $p->getKey()])->assertActionDoesNotExist('delete');
    }

    public function test_message_lands_in_partner_updates_and_two_stay_two(): void
    {
        $p = $this->partner();
        $page = Livewire::test(ViewPartner::class, ['record' => $p->getKey()]);
        $page->callAction(TestAction::make('messagePartner'), ['title' => 'Payout delayed', 'body' => 'Bank holiday', 'screen' => 'payouts'])->assertHasNoActionErrors();
        $page->callAction(TestAction::make('messagePartner'), ['title' => 'Back to normal', 'body' => 'Paid today', 'screen' => 'payouts'])->assertHasNoActionErrors();
        $this->assertSame(2, PartnerUpdate::where('partner_id', $p->id)->where('kind', 'message')->count());
    }

    public function test_suspend_assign_manager_and_desk_sign_out(): void
    {
        $p = $this->partner();
        $desk = $this->partner(['parent_partner_id' => $p->id, 'name' => 'Desk']);
        $deskTv = (int) $desk->token_version;
        $ops = User::create(['name' => 'Asha Ops', 'email' => 'asha@haraan.test', 'password' => bcrypt('Password123!'), 'role' => 'OPS', 'status' => 'ACTIVE']);

        $page = Livewire::test(ViewPartner::class, ['record' => $p->getKey()]);
        $page->callAction(TestAction::make('assignManager'), ['manager_id' => $ops->id])->assertHasNoActionErrors();
        $this->assertSame($ops->id, (int) PartnerManager::where('partner_id', $p->id)->value('manager_id'));

        $page->callAction(TestAction::make('signOutDesk'))->assertHasNoActionErrors();
        $this->assertGreaterThan($deskTv, (int) $desk->refresh()->token_version);

        $page->callAction(TestAction::make('suspend'), ['length' => 'ban', 'reason' => 'Fake venue'])->assertHasNoActionErrors();
        $this->assertSame('BANNED', $p->refresh()->status);
        $this->assertSame('Fake venue', $p->suspension_reason);
    }

    public function test_setup_filter_and_bulk_manager(): void
    {
        $a = $this->partner();
        $b = $this->partner();
        $ops = User::create(['name' => 'Ravi Ops', 'email' => 'ravi@haraan.test', 'password' => bcrypt('Password123!'), 'role' => 'OPS', 'status' => 'ACTIVE']);

        Livewire::test(ListPartners::class)
            ->filterTable('setup', 'no_manager')->assertCanSeeTableRecords([$a, $b])
            ->callTableBulkAction('bulkManager', [$a, $b], ['manager_id' => $ops->id])
            ->assertHasNoTableBulkActionErrors();
        $this->assertSame(2, PartnerManager::where('manager_id', $ops->id)->count());

        Livewire::test(ListPartners::class)->filterTable('setup', 'no_manager')->assertCanNotSeeTableRecords([$a, $b]);
    }
}
