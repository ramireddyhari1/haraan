<?php

declare(strict_types=1);

namespace App\Console\Commands;

use App\Services\Ops\AlertWhatsApp;
use App\Services\Ops\ScheduleLog;
use App\Services\Ops\ServerAlerts;
use App\Services\Ops\ServerHealth;
use Illuminate\Console\Command;
use Illuminate\Console\Scheduling\Schedule;
use Throwable;

/**
 * Run every minute by its own line in /etc/cron.d/haraan-ops, not by the app's schedule: it
 * has to notice when that schedule, the queue or Redis is what stopped.
 */
final class WatchServer extends Command
{
    protected $signature = 'ops:watch';

    protected $description = 'Check the server and alert the chosen phones when something breaks';

    public function handle(ScheduleLog $log, Schedule $schedule): int
    {
        $log->sync($schedule);

        // Checked while the real settings are in place, so a dead Redis is reported as one…
        $rows = app(ServerHealth::class)->all();
        try {
            cache()->get('ops:probe');
        } catch (Throwable) {
            // …and then the alert itself goes out without it.
            config(['cache.default' => 'array', 'queue.default' => 'sync', 'broadcasting.default' => 'null']);
        }

        if (now()->minute % 10 === 0) {
            rescue(fn () => app(AlertWhatsApp::class)->checkApproval(), report: false);
        }

        $result = app(ServerAlerts::class)->run($rows);
        $this->line('checked ' . count($rows) . ', new ' . count($result['new']) . ', over ' . count($result['over']));

        return self::SUCCESS;
    }
}
