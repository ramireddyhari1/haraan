<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Filament\Resources\PartnerStaff\Pages\CreatePartnerStaff;
use App\Filament\Resources\PartnerStaff\Pages\EditPartnerStaff;
use App\Filament\Resources\PartnerStaff\Pages\ListPartnerStaff;
use App\Filament\Resources\PartnerStaff\PartnerStaffResource;
use App\Filament\Resources\PartnerStaff\Widgets\PartnerStaffHeadlineWidget;
use App\Models\AdminAction;
use App\Models\ShiftSession;
use App\Models\User;
use App\Models\Venue;
use App\Support\JwtService;
use Filament\Actions\Testing\TestAction;
use Filament\Facades\Filament;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Queue;
use Livewire\Livewire;
use Tests\TestCase;

/** /control → Partner staff (2026-12-16): every partner's staff for super admins; console unchanged. */
class PartnerStaffControlsTest extends TestCase
{
    use RefreshDatabase;

    private User $admin;

    private User $owner;

    private User $otherOwner;

    private User $desk;

    private User $otherDesk;

    protected function setUp(): void
    {
        parent::setUp();
        Queue::fake();
        $mk = fn (array $a): User => User::create($a + ['password' => bcrypt('Password123!'), 'status' => 'ACTIVE']);
        $this->admin = $mk(['name' => 'Root', 'email' => 'root@haraan.test', 'role' => 'ADMIN']);
        $this->owner = $mk(['name' => 'Green Turf', 'email' => 'green@example.com', 'role' => 'PARTNER', 'partner_type' => 'venue']);
        $this->otherOwner = $mk(['name' => 'Blue Events', 'email' => 'blue@example.com', 'role' => 'PARTNER', 'partner_type' => 'event']);
        $this->desk = $mk(['name' => 'Desk Ravi', 'email' => 'ravi@example.com', 'role' => 'PARTNER', 'partner_type' => 'venue',
            'parent_partner_id' => $this->owner->id, 'staff_permissions' => ['bookings', 'checkin']]);
        $this->otherDesk = $mk(['name' => 'Gate Anu', 'email' => 'anu@example.com', 'role' => 'PARTNER', 'partner_type' => 'event',
            'parent_partner_id' => $this->otherOwner->id, 'staff_permissions' => ['checkin']]);
    }

    private function onControl(): void
    {
        Filament::setCurrentPanel(Filament::getPanel('control'));
        $this->actingAs($this->admin);
    }

    public function test_control_lists_every_partners_staff_and_never_deletes(): void
    {
        $this->onControl();
        $this->assertTrue(PartnerStaffResource::canAccess());
        $this->assertFalse(PartnerStaffResource::canDelete($this->desk));

        Livewire::test(ListPartnerStaff::class)->assertOk()
            ->assertCanSeeTableRecords([$this->desk, $this->otherDesk])
            ->assertCanNotSeeTableRecords([$this->owner, $this->otherOwner])
            ->filterTable('parent_partner_id', $this->owner->id)
            ->assertCanSeeTableRecords([$this->desk])->assertCanNotSeeTableRecords([$this->otherDesk]);

        Livewire::test(PartnerStaffHeadlineWidget::class)->assertOk()->assertSee('staff logins')->assertSee('never signed in');
        Livewire::test(EditPartnerStaff::class, ['record' => $this->desk->getKey()])->assertOk()
            ->assertActionDoesNotExist('delete');
    }

    public function test_control_is_super_admin_only(): void
    {
        Filament::setCurrentPanel(Filament::getPanel('control'));
        $ops = User::create(['name' => 'Ops', 'email' => 'ops@haraan.test', 'password' => bcrypt('Password123!'), 'role' => 'OPS', 'status' => 'ACTIVE']);
        $this->actingAs($ops);
        $this->assertFalse(PartnerStaffResource::canAccess());
    }

    public function test_change_role_suspend_and_sign_out_are_logged(): void
    {
        $this->onControl();
        $tv = (int) $this->desk->token_version;

        Livewire::test(ListPartnerStaff::class)
            ->callAction(TestAction::make('changeRole')->table($this->desk), ['preset' => 'gate', 'permissions' => ['checkin']])
            ->assertHasNoActionErrors()
            ->callAction(TestAction::make('signOutEverywhere')->table($this->desk))
            ->callAction(TestAction::make('suspend')->table($this->desk), ['length' => '3', 'reason' => 'Lost the tablet'])
            ->assertHasNoActionErrors();

        $this->desk->refresh();
        $this->assertSame(['checkin'], $this->desk->staff_permissions);
        $this->assertSame('SUSPENDED', $this->desk->status);
        $this->assertGreaterThan($tv, (int) $this->desk->token_version);
        $this->assertTrue(AdminAction::where('action', 'partner_staff.permissions_changed')->where('subject_id', $this->desk->id)->exists());
    }

    public function test_control_creates_staff_for_the_chosen_partner(): void
    {
        $this->onControl();
        Livewire::test(CreatePartnerStaff::class)
            ->fillForm([
                'parent_partner_id' => $this->owner->id,
                'name' => 'New Desk',
                'email' => 'newdesk@example.com',
                'access_preset' => 'box_office',
                'staff_permissions' => ['bookings', 'checkin'],
                'send_invite' => false,
                'password' => 'Secret123!',
            ])
            ->call('create')
            ->assertHasNoFormErrors();

        $made = User::where('email', 'newdesk@example.com')->firstOrFail();
        $this->assertSame($this->owner->id, (int) $made->parent_partner_id);
        $this->assertSame('venue', $made->partner_type);
        $this->assertSame('PARTNER', $made->role);
    }

    public function test_partner_console_still_sees_only_its_own_team(): void
    {
        Filament::setCurrentPanel(Filament::getPanel('partner'));
        $this->actingAs($this->owner);
        $this->assertTrue(PartnerStaffResource::canAccess());
        $this->assertFalse(PartnerStaffResource::canDelete($this->desk));

        Livewire::test(ListPartnerStaff::class)->assertOk()
            ->assertCanSeeTableRecords([$this->desk])
            ->assertCanNotSeeTableRecords([$this->otherDesk]);
    }

    /** A shift this person worked, to prove removing them keeps it. */
    private function shiftFor(User $staff): ShiftSession
    {
        $venue = Venue::create(['name' => 'Green Arena', 'location' => 'Gachibowli', 'city' => 'Hyderabad', 'price' => 1000,
            'status' => 'published', 'is_active' => true, 'is_bookable' => true, 'partner_id' => $staff->parent_partner_id]);

        return ShiftSession::create(['venue_id' => $venue->id, 'user_id' => $staff->id, 'opened_by' => $staff->id,
            'opened_at' => now()->subHours(3), 'opening_float' => 1000, 'closed_at' => now()->subHour(), 'closed_by' => $staff->id,
            'counted_cash' => 2400, 'variance' => 0]);
    }

    public function test_app_remove_closes_the_login_and_keeps_shift_history(): void
    {
        $shift = $this->shiftFor($this->desk);
        $tv = (int) $this->desk->token_version;
        $token = JwtService::issueForUser($this->owner, (string) config('app.jwt_secret', env('JWT_SECRET', 'change_me')));

        $this->withHeader('Authorization', 'Bearer '.$token)
            ->deleteJson('/api/partner/staff/'.$this->desk->id)->assertOk();

        $this->desk->refresh();
        $this->assertSame('DELETED', $this->desk->status);
        $this->assertFalse($this->desk->isAccountActive());
        $this->assertGreaterThan($tv, (int) $this->desk->token_version);
        $this->assertSame([], $this->desk->staff_permissions);
        $this->assertSame('Desk Ravi', $this->desk->name);
        $this->assertStringEndsWith('@removed.haraan.app', $this->desk->email);
        $this->assertNotNull(ShiftSession::find($shift->id), 'the shift must survive');

        // Gone from the team list, and the same email can be added again.
        $list = $this->withHeader('Authorization', 'Bearer '.$token)->getJson('/api/partner/staff')->assertOk()->json('data');
        $this->assertNotContains($this->desk->id, array_column($list, 'id'));
        $this->withHeader('Authorization', 'Bearer '.$token)
            ->postJson('/api/partner/staff', ['name' => 'Ravi again', 'email' => 'ravi@example.com', 'password' => 'Secret123!', 'permissions' => ['checkin']])
            ->assertSuccessful();
    }

    public function test_console_remove_keeps_shift_history_and_hides_them(): void
    {
        Filament::setCurrentPanel(Filament::getPanel('partner'));
        $this->actingAs($this->owner);
        $shift = $this->shiftFor($this->desk);

        Livewire::test(ListPartnerStaff::class)
            ->callAction(TestAction::make('removeFromTeam')->table($this->desk))
            ->assertHasNoActionErrors();

        $this->assertSame('DELETED', $this->desk->refresh()->status);
        $this->assertNotNull(ShiftSession::find($shift->id));
        Livewire::test(ListPartnerStaff::class)->assertCanNotSeeTableRecords([$this->desk]);
        $this->assertSame(0, $this->owner->deskStaff()->count());

        // /control still finds them, marked as removed.
        $this->onControl();
        Livewire::test(ListPartnerStaff::class)->filterTable('state', 'removed')
            ->assertCanSeeTableRecords([$this->desk])->assertSee('Removed by partner');
    }
}
