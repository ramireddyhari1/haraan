<?php

declare(strict_types=1);

namespace Tests\Feature\PlatformControl;

use App\Filament\Concerns\EditsPlatformRules;
use App\Filament\Pages\CommentaryRulesPage;
use App\Filament\Pages\PlatformRulesPage;
use App\Models\AdminAction;
use App\Models\AppSetting;
use App\Models\Hrms\Department;
use App\Models\Hrms\Designation;
use App\Models\Hrms\EmployeeAttendance;
use App\Models\Hrms\EmployeeProfile;
use App\Models\User;
use App\Services\Hrms\PayrollCalculationService;
use App\Services\Stats\MatchWinPoll;
use App\Services\YouTube\YouTubeLive;
use App\Support\JwtService;
use App\Support\PlatformRules;
use Filament\Facades\Filament;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Livewire\Livewire;
use ReflectionClass;
use Symfony\Component\Finder\Finder;
use Tests\TestCase;

/**
 * Admin control audit 2026-12-20. Guards the gaps that audit found:
 *  - rule sections that the product read but no /control page could edit (youtube, saved_teams,
 *    partner_onboarding, match_tags, fan_vote, award_likes, win_poll);
 *  - staff payroll rates that were env-only in one engine and hardcoded in the other.
 */
class ControlCoverageAuditTest extends TestCase
{
    use RefreshDatabase;

    /** Every registry section must be editable on at least one /control page. */
    public function test_every_rule_section_has_a_page_that_edits_it(): void
    {
        $owned = [];
        foreach ((new Finder)->files()->in(app_path('Filament'))->name('*.php') as $file) {
            $class = 'App\\'.str_replace(['/', '.php'], ['\\', ''], substr($file->getRealPath(), strlen(app_path()) + 1));
            $class = str_replace('\\\\', '\\', str_replace(DIRECTORY_SEPARATOR, '\\', $class));
            if (! class_exists($class)) {
                continue;
            }
            $ref = new ReflectionClass($class);
            if ($ref->isAbstract() || ! in_array(EditsPlatformRules::class, $this->traitsOf($ref), true)) {
                continue;
            }
            $method = $ref->getMethod('ruleSections');
            $method->setAccessible(true);
            foreach ($method->invoke($ref->newInstanceWithoutConstructor()) as $section) {
                $owned[$section][] = $ref->getShortName();
            }
        }

        $orphans = array_values(array_diff(array_keys(PlatformRules::SECTIONS), array_keys($owned)));
        $this->assertSame([], $orphans, 'Rule sections with no /control page: '.implode(', ', $orphans));
    }

    public function test_orphaned_sections_now_save_from_their_pages_and_take_effect(): void
    {
        $this->signIn();

        $this->get('/control/platform-rules')->assertOk()
            ->assertSee('Saved teams')->assertSee('Who will win?')->assertSee('Partner applications form')
            ->assertSee('Fan vote')->assertSee('Staff payroll');
        $this->get('/control/game-hub/live-commentary-rules')->assertOk()->assertSee('YouTube Live');

        Livewire::test(PlatformRulesPage::class)
            ->set('data.win_poll__enabled', false)
            ->set('data.saved_teams__enabled', false)
            ->set('data.partner_onboarding__enabled', false)
            ->set('data.partner_onboarding__closed_message', 'Back in January')
            ->set('data.match_tags__max_per_player', 3)
            ->call('save')
            ->assertHasNoErrors();

        // Written to the database (not just the form)…
        $this->assertSame('0', AppSetting::query()->where('key', 'rules.win_poll.enabled')->value('value'));
        $this->assertSame('3', AppSetting::query()->where('key', 'rules.match_tags.max_per_player')->value('value'));
        $this->assertTrue(AdminAction::query()->where('action', 'platform_rules.updated')->exists());

        Livewire::test(CommentaryRulesPage::class)
            ->set('data.youtube__enabled', false)
            ->set('data.youtube__daily_quota', 5000)
            ->call('save')
            ->assertHasNoErrors();
        $this->assertFalse(PlatformRules::bool('youtube.enabled'));
        $this->assertSame(5000, PlatformRules::int('youtube.daily_quota'));
        $this->assertFalse(YouTubeLive::available());

        // …and the product obeys.
        // (The app-API call below signs in as a player, so admin page calls come first.)
        $this->assertFalse(MatchWinPoll::enabled());
        $player = User::create([
            'name' => 'P', 'email' => 'p@haraan.test', 'password' => Hash::make('secret123'),
            'role' => 'user', 'status' => 'active', 'username' => 'p1', 'player_id' => 'HRN1', 'is_guest' => false,
        ]);
        $this->withHeader('Authorization', 'Bearer '.JwtService::issueForUser($player, (string) config('app.jwt_secret')))
            ->getJson('/api/teams')->assertOk()->assertJson(['enabled' => false, 'teams' => []]);
        $this->get('/become-a-partner')->assertOk()->assertSee('Back in January');

    }

    /** Deploying changes nothing: until saved, every HR rule reads its env value (or legal default). */
    public function test_hr_rules_default_to_the_environment_values(): void
    {
        $this->assertSame(12.0, PlatformRules::float('hr_payroll.pf_employee_percent'));
        $this->assertSame(0.75, PlatformRules::float('hr_payroll.esi_employee_percent'));
        $this->assertSame(3.25, PlatformRules::float('hr_payroll.esi_employer_percent'));
        $this->assertSame(21000.0, PlatformRules::float('hr_payroll.esi_wage_ceiling'));
        $this->assertSame(5.0, PlatformRules::float('hr_payroll.tds_percent'));
        $this->assertSame(24, PlatformRules::int('hr_approvals.sla_escalation_hours'));

        config(['workforce.statutory.pf_employee_rate' => 0.10]);
        $this->assertSame(10.0, PlatformRules::float('hr_payroll.pf_employee_percent'));
    }

    public function test_payroll_rates_saved_in_control_change_the_next_payroll_run(): void
    {
        $this->signIn();
        $employee = $this->employee(50000.0);
        $month = '2026-08';
        for ($d = 1; $d <= 31; $d++) {
            $day = sprintf('2026-08-%02d', $d);
            EmployeeAttendance::create([
                'employee_profile_id' => $employee->id, 'date' => $day,
                'clock_in_at' => "{$day} 09:00:00", 'clock_out_at' => "{$day} 18:00:00", 'status' => 'present',
            ]);
        }

        $before = app(PayrollCalculationService::class)->calculate($employee, $month);
        $this->assertEquals(3000.00, (float) $before->pf_deduction);   // 12% of ₹25,000 basic
        $this->assertEquals(200.00, (float) $before->professional_tax);
        $this->assertEquals(2500.00, (float) $before->tds_deduction);  // 5% of ₹50,000

        Livewire::test(PlatformRulesPage::class)
            ->set('data.hr_payroll__pf_employee_percent', 10)
            ->set('data.hr_payroll__pt_amount', 150)
            ->set('data.hr_payroll__tds_percent', 2)
            ->call('save')
            ->assertHasNoErrors();

        $after = app(PayrollCalculationService::class)->calculate($employee->fresh(), $month);
        $this->assertEquals(2500.00, (float) $after->pf_deduction);
        $this->assertEquals(150.00, (float) $after->professional_tax);
        $this->assertEquals(1000.00, (float) $after->tds_deduction);
    }

    public function test_an_out_of_range_rate_is_refused(): void
    {
        $this->signIn();
        Livewire::test(PlatformRulesPage::class)
            ->set('data.hr_payroll__pf_employee_percent', 95)
            ->call('save')
            ->assertHasErrors();
        $this->assertSame(12.0, PlatformRules::float('hr_payroll.pf_employee_percent'));
    }

    private function employee(float $salary): EmployeeProfile
    {
        $dept = Department::create(['name' => 'Finance', 'code' => 'FIN']);
        $desig = Designation::create(['name' => 'Accountant', 'code' => 'ACC', 'department_id' => $dept->id]);
        $user = User::factory()->create(['role' => 'EMPLOYEE']);

        return EmployeeProfile::create([
            'user_id' => $user->id, 'employee_code' => 'EMP-AUD-001', 'department_id' => $dept->id,
            'designation_id' => $desig->id, 'joining_date' => '2025-01-01', 'employment_type' => 'FULL_TIME',
            'employment_status' => 'ACTIVE', 'base_salary' => $salary,
        ]);
    }

    /** @return list<string> */
    private function traitsOf(ReflectionClass $ref): array
    {
        $traits = [];
        do {
            $traits = array_merge($traits, array_keys($ref->getTraits()));
        } while ($ref = $ref->getParentClass());

        return $traits;
    }

    private function signIn(): User
    {
        $admin = User::create(['name' => 'Admin', 'email' => 'a@haraan.test', 'password' => bcrypt('secret123'), 'role' => 'ADMIN', 'status' => 'active']);
        $this->actingAs($admin);
        Filament::setCurrentPanel(Filament::getPanel('control'));

        return $admin;
    }
}
