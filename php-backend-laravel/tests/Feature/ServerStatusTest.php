<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Filament\Pages\ServerStatus;
use App\Models\AdminAction;
use App\Models\DeviceToken;
use App\Models\MessageLog;
use App\Models\Notification;
use App\Models\User;
use App\Services\Fcm\FcmClient;
use App\Services\Ops\AlertWhatsApp;
use App\Services\Ops\ErrorDigest;
use App\Services\Ops\HostReport;
use App\Services\Ops\OpsState;
use App\Services\Ops\ScheduleLog;
use App\Services\Ops\ServerAlerts;
use App\Services\Ops\ServerHealth;
use Filament\Facades\Filament;
use Illuminate\Console\Scheduling\Schedule;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\File;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Facades\Schema;
use Livewire\Livewire;
use Tests\TestCase;

/** /control → Server status: the checks, "Back up now", and the alerts. */
class ServerStatusTest extends TestCase
{
    use RefreshDatabase;

    private const NUMBER = '+919876500001';

    private string $dir;

    private string $waStatus = 'delivered';

    protected function setUp(): void
    {
        parent::setUp();
        $this->dir = sys_get_temp_dir() . '/haraan-ops-' . uniqid();
        File::makeDirectory($this->dir . '/requests', 0755, true);
        config([
            'services.ops.dir' => $this->dir, 'services.ops.state' => $this->dir . '/state', 'services.ops.log' => $this->dir . '/app.log',
            'services.whatsapp.enabled' => true, 'services.whatsapp.driver' => 'msg91',
            'services.whatsapp.msg91.auth_key' => 'k', 'services.whatsapp.msg91.integrated_number' => '919000000000',
        ]);
        cache()->put('fcm.access_token', 'token', 3600);
        File::put($this->dir . '/fcm.json', (string) json_encode(['client_email' => 'a@b.c', 'private_key' => 'x', 'project_id' => 'p']));
        config(['services.fcm.credentials' => $this->dir . '/fcm.json']);
        \Illuminate\Support\Sleep::fake();
        Http::fake(['*/report/logs/wa*' => fn () => Http::response(['data' => [['requestId' => 'r1', 'status' => $this->waStatus, 'failureReason' => '131049: not delivered']]]), 'fcm.googleapis.com/*' => Http::response(['name' => 'ok']), '*' => Http::response(['type' => 'success', 'request_id' => 'r1', 'status' => 'success'])]);
        Filament::setCurrentPanel(Filament::getPanel('control'));
        $this->travelTo(now('Asia/Kolkata')->setTime(12, 0));
    }

    protected function tearDown(): void
    {
        File::deleteDirectory($this->dir);
        parent::tearDown();
    }

    private function user(string $role, ?string $phone = null): User
    {
        return User::create(['name' => 'U' . uniqid(), 'email' => uniqid() . '@haraan.test', 'password' => bcrypt('Password123!'),
            'role' => $role, 'status' => 'ACTIVE', 'phone' => $phone, 'is_guest' => false]);
    }

    private function report(array $change = []): void
    {
        File::put($this->dir . '/report.json', (string) json_encode(array_replace_recursive([
            'at' => now()->timestamp,
            'services' => ['nginx' => ['state' => 'active', 'since' => 1, 'memory' => 1], 'haraan-queue@1' => ['state' => 'active'], 'haraan-queue@2' => ['state' => 'active'], 'php8.5-fpm' => ['state' => 'active']],
            'backup' => ['mounted' => true, 'count' => 3, 'disk_total' => 100, 'disk_free' => 90, 'latest' => ['at' => now()->subHours(9)->timestamp, 'db_bytes' => 5000, 'files_bytes' => 9000], 'previous_bytes' => 14000],
            'restart' => ['needed' => false, 'packages' => []], 'certificate_expires' => now()->addDays(60)->timestamp,
            'bans' => ['now' => 0, 'total' => 0], 'updates' => ['total' => 0, 'security' => 0],
        ], $change)));
    }

    private function alertsOn(): User
    {
        $u = $this->user('PARTNER', self::NUMBER);
        DeviceToken::query()->create(['user_id' => $u->id, 'token' => 'phone-1', 'platform' => 'android', 'last_seen_at' => now()]);
        AlertWhatsApp::row()->update(['status' => 'approved']);
        ServerAlerts::save(true, ['98765 00001']);

        return $u;
    }

    private function row(string $status, bool $alert = false): array
    {
        return ['key' => 'nginx', 'name' => 'Web server', 'detail' => 'Not running', 'status' => $status, 'note' => null, 'alert' => $alert];
    }

    private function assertSends(int $n): void
    {
        $this->assertCount($n, Http::recorded(fn ($r): bool => ! str_contains($r->url(), 'report/logs')));
    }

    private function run1(array $row): array
    {
        return app(ServerAlerts::class)->run([$row]);
    }

    private function find(array $rows, string $name): array
    {
        return collect($rows)->firstWhere('name', $name) ?? $this->fail("no row {$name}");
    }

    public function test_the_page_shows_every_section_to_super_admins_only(): void
    {
        $this->report(['restart' => ['needed' => true, 'packages' => ['linux-base']]]);
        $this->actingAs($this->user('PARTNER'))->get('/control/server-status')->assertStatus(403);
        $this->actingAs($this->user('ADMIN'));
        Livewire::test(ServerStatus::class)->assertSee('Last backup')->assertSee('Notifications and background jobs')
            ->assertSee('including the system core')->assertSee('Website certificate')->assertSee('Alerts are off')->assertSee('Recent errors');
    }

    public function test_backups_that_are_missed_failed_or_half_empty_are_flagged(): void
    {
        $backup = function (array $b): array {
            $this->report(['backup' => $b]);

            return $this->find(app(ServerHealth::class)->backups(), 'Last backup');
        };
        $this->assertSame('ok', $backup([])['status']);
        $this->assertSame('Missed', $backup(['latest' => ['at' => now()->subHours(30)->timestamp]])['note']);
        $this->assertSame('Incomplete', $backup(['latest' => ['db_bytes' => 0]])['note']);
        $this->assertSame('Much smaller', $backup(['previous_bytes' => 90000])['note']);
        $this->assertSame('Last one failed', $backup(['last_run' => ['exit' => 1, 'error' => 'disk full']])['note']);
        $this->report(['backup' => ['mounted' => false]]);
        $this->assertSame('down', $this->find(app(ServerHealth::class)->backups(), 'Backup disk')['status']);
    }

    public function test_a_stopped_program_and_a_silent_server_report_are_seen(): void
    {
        $this->report(['services' => ['nginx' => ['state' => 'failed'], 'haraan-queue@2' => ['state' => 'inactive']]]);
        $rows = app(ServerHealth::class)->workers();
        $this->assertSame('down', $this->find($rows, 'Web server')['status']);
        $this->assertSame('warn', $this->find($rows, 'Notifications and background jobs')['status']);
        $this->travel(10)->minutes();
        $this->assertSame('down', $this->find(app(ServerHealth::class)->workers(), 'Server report')['status']);
        $this->assertSame([], app(ServerHealth::class)->backups());
    }

    public function test_back_up_now_leaves_a_request_and_is_logged(): void
    {
        $this->report();
        $this->actingAs($this->user('ADMIN'));
        Livewire::test(ServerStatus::class)->callAction('backup')->assertSee('Running now');
        $this->assertFileExists($this->dir . '/requests/backup');
        $this->assertTrue(app(HostReport::class)->backupRunning());
        $this->assertSame(1, AdminAction::query()->where('action', 'server.backup_requested')->count());
    }

    public function test_one_message_per_problem_then_one_when_it_is_over(): void
    {
        $u = $this->alertsOn();
        $this->assertSame([], $this->run1($this->row('down'))['new'], 'a blip is not told');
        $this->assertSame(['nginx'], $this->run1($this->row('down'))['new']);
        $this->assertSends(2); // one WhatsApp, one push
        Http::assertSent(fn ($r): bool => str_contains($r->body(), 'haraan_server_alert') && str_contains($r->body(), '919876500001') && str_contains($r->body(), 'Web server'));
        $this->run1($this->row('down'));
        $this->assertSends(2);
        $this->run1($this->row('ok'));
        $this->assertSame(['nginx'], $this->run1($this->row('ok'))['over']);
        $this->assertSends(4);
        $this->assertSame(2, Notification::query()->where('audience_value', (string) $u->id)->count());
    }

    public function test_a_message_whatsapp_drops_is_not_called_sent(): void
    {
        $this->alertsOn();
        $this->waStatus = 'failed';
        $sent = app(ServerAlerts::class)->test();
        $this->assertSame([0, 1], [$sent['whatsapp'], $sent['push']]);
        $this->assertStringContainsString('131049', (string) $sent['problem']);
        $this->assertSame('failed', MessageLog::query()->latest('id')->value('status'));
        DeviceToken::query()->delete();
        $this->run1($this->row('down'));
        $this->run1($this->row('down'));
        $this->assertSame(['nginx'], $this->run1($this->row('down'))['new'], 'nobody got it, so it keeps trying');
    }

    public function test_the_alert_template_turns_on_only_when_approved_as_utility(): void
    {
        $category = 'MARKETING';
        Http::swap(new \Illuminate\Http\Client\Factory);
        Http::fake(function () use (&$category) {
            return Http::response(['data' => [['name' => AlertWhatsApp::NAME, 'category' => $category, 'languages' => [['language' => 'en', 'status' => 'APPROVED']]]]]);
        });
        $this->assertNull(AlertWhatsApp::template());
        app(AlertWhatsApp::class)->checkApproval();
        $this->assertNull(AlertWhatsApp::template());
        $category = 'UTILITY';
        app(AlertWhatsApp::class)->checkApproval();
        $this->assertSame('haraan_server_alert', AlertWhatsApp::template()['name']);
    }

    public function test_a_daily_reminder_while_it_stays_broken(): void
    {
        $this->alertsOn();
        $this->run1($this->row('down'));
        $this->run1($this->row('down'));
        $this->travel(25)->hours();
        cache()->put('fcm.access_token', 'token', 3600);
        $this->run1($this->row('down'));
        $this->assertSends(4);
    }

    public function test_warnings_wait_for_morning_but_outages_do_not(): void
    {
        $this->alertsOn();
        $this->travelTo(now('Asia/Kolkata')->setTime(23, 30));
        $this->run1($this->row('warn', true));
        $this->assertSame([], $this->run1($this->row('warn', true))['new']);
        $this->travelTo(now('Asia/Kolkata')->addDay()->setTime(7, 5));
        $this->assertSame(['nginx'], $this->run1($this->row('warn', true))['new']);
        $this->travelTo(now('Asia/Kolkata')->setTime(23, 30));
        $other = ['key' => 'x'] + $this->row('down');
        $this->run1($other);
        $this->assertSame(['x'], $this->run1($other)['new']);
    }

    public function test_it_tries_again_when_nothing_could_be_sent(): void
    {
        $this->alertsOn();
        Http::swap(new \Illuminate\Http\Client\Factory);
        Http::fake(['*' => Http::response([], 500)]);
        $this->run1($this->row('down'));
        $this->assertSame(['nginx'], $this->run1($this->row('down'))['new']);
        $this->assertSame(['nginx'], $this->run1($this->row('down'))['new']);
        $this->assertSame(0, Notification::query()->count());
    }

    public function test_a_broken_database_is_still_reported(): void
    {
        $this->alertsOn();
        $this->run1($this->row('down'));
        cache()->forget('app_settings.all');
        Schema::rename('app_settings', 'app_settings_gone');
        Schema::rename('device_tokens', 'device_tokens_gone');
        try {
            $this->run1($this->row('down'));
            Http::assertSent(fn ($r): bool => str_contains($r->url(), 'fcm.googleapis.com'));
        } finally {
            Schema::rename('app_settings_gone', 'app_settings');
            Schema::rename('device_tokens_gone', 'device_tokens');
        }
    }

    public function test_alert_numbers_are_saved_from_the_page(): void
    {
        $this->actingAs($this->user('ADMIN'));
        Livewire::test(ServerStatus::class)->callAction('alerts', ['enabled' => true, 'numbers' => ['9876500001']])->assertHasNoActionErrors()->assertDontSee('Alerts are off');
        $this->assertSame(['enabled' => true, 'numbers' => [self::NUMBER]], ServerAlerts::settings());
        Livewire::test(ServerStatus::class)->callAction('alerts', ['enabled' => true, 'numbers' => ['hello']])->assertHasActionErrors();
        Livewire::test(ServerStatus::class)->callAction('alerts', ['enabled' => true, 'numbers' => []])->assertHasActionErrors();
    }

    public function test_errors_are_grouped_and_private_details_removed(): void
    {
        $t = now()->utc()->subMinutes(5)->format('Y-m-d H:i:s');
        File::put($this->dir . '/app.log', implode("\n", [
            '[' . now()->subDays(3)->format('Y-m-d H:i:s') . '] production.ERROR: too old',
            "[$t] production.ERROR: SQLSTATE[HY000]: General error: 5 database is locked (Connection: sqlite, SQL: update users set phone = 9876543210) {\"exception\":\"x\"}",
            '#0 /var/www/haraan/app/X.php(1)',
            "[$t] production.ERROR: SQLSTATE[HY000]: General error: 6 database is locked (Connection: sqlite, SQL: other)",
            "[$t] production.WARNING: no mail to someone@example.com or +91 98765 43210",
        ]));
        $e = app(ErrorDigest::class)->recent();
        $this->assertSame([2, 1, 2], [$e['errors'], $e['warnings'], $e['last_hour']]);
        $this->assertSame(2, $e['groups'][0]['count']);
        $this->assertSame('The database was busy and a save was refused', $e['groups'][0]['plain']);
        $this->assertDoesNotMatchRegularExpression('/98765|someone@|SQL:/', (string) json_encode($e));
    }

    public function test_two_writers_take_turns_instead_of_failing(): void
    {
        $file = $this->dir . '/two.sqlite';
        touch($file);
        config(['database.connections.two' => ['database' => $file, 'url' => null] + config('database.connections.sqlite')]);
        $db = \Illuminate\Support\Facades\DB::connection('two');
        $db->statement('create table t (n int)');
        $db->insert('insert into t values (1)');
        $other = new \PDO('sqlite:' . $file);
        $other->setAttribute(\PDO::ATTR_ERRMODE, \PDO::ERRMODE_SILENT);
        $other->exec('PRAGMA busy_timeout=50');

        $db->transaction(function () use ($db, $other): void {
            $db->select('select * from t');
            $this->assertFalse($other->exec('update t set n = 2'), 'the other writer waits');
            $db->update('update t set n = 3');
        });
        $this->assertSame(1, $other->exec('update t set n = 4'));
        unset($other);
        \Illuminate\Support\Facades\DB::purge('two');
    }

    public function test_scheduled_jobs_remember_failures_and_missed_runs(): void
    {
        $log = app(ScheduleLog::class);
        $schedule = new Schedule;
        $task = $schedule->command('demo:run')->everyMinute();
        $log->sync($schedule);
        $log->finished($task, 1.2);
        $this->assertFalse($log->tasks()[0]['late']);
        $log->failed($task, new \RuntimeException('boom'));
        $log->failed($task, new \RuntimeException('boom'));
        $this->assertSame([2, 'boom', 'demo:run'], [$log->tasks()[0]['fails'], $log->tasks()[0]['error'], $log->tasks()[0]['name']]);
        $bad = collect(app(ServerHealth::class)->all())->firstWhere('key', 'task-demorun');
        $this->assertSame(['warn', true], [$bad['status'], $bad['alert']]);
        $log->finished($task, 1.0);
        $this->assertSame(0, $log->tasks()[0]['fails']);
        $this->travel(30)->minutes();
        $this->assertTrue($log->tasks()[0]['late']);
        $this->assertSame('down', $this->find(app(ServerHealth::class)->workers(), 'Scheduled jobs')['status']);
    }

    public function test_the_watcher_runs(): void
    {
        $this->report();
        $this->alertsOn();
        $this->artisan('ops:watch')->assertSuccessful();
        $this->assertNotSame([], OpsState::read($this->dir . '/state/schedule.json'));
        // The disk is whatever this computer's is.
        $this->assertSame([], array_diff_key(OpsState::read($this->dir . '/state/alerts.json'), ['disk' => 1]));
    }
}
