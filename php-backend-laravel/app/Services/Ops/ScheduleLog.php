<?php

declare(strict_types=1);

namespace App\Services\Ops;

use Cron\CronExpression;
use Illuminate\Console\Events\ScheduledTaskFailed;
use Illuminate\Console\Events\ScheduledTaskFinished;
use Illuminate\Console\Scheduling\Event as Task;
use Illuminate\Console\Scheduling\Schedule;
use Illuminate\Support\Carbon;
use Illuminate\Support\Facades\Event;
use Throwable;

/**
 * When each scheduled job last ran, and whether it worked. Kept in a small file rather than
 * the database or Redis, so it can still be read when one of those is what broke.
 */
final class ScheduleLog
{
    /** A run this late counts as missed: long jobs and a busy minute are not. */
    private const GRACE_MINUTES = 10;

    public static function listen(): void
    {
        Event::listen(ScheduledTaskFinished::class, fn (ScheduledTaskFinished $e) => app(self::class)->finished($e->task, (float) $e->runtime));
        Event::listen(ScheduledTaskFailed::class, fn (ScheduledTaskFailed $e) => app(self::class)->failed($e->task, $e->exception));
    }

    public function finished(Task $task, float $seconds): void
    {
        $this->write($task, function (array $row) use ($task, $seconds): array {
            $row = ['at' => now()->timestamp, 'seconds' => round($seconds, 2)] + $row;

            // A bad exit code is followed by ScheduledTaskFailed, which counts it.
            return ($task->exitCode ?? 0) === 0 ? ['fails' => 0, 'error' => null] + $row : $row;
        });
    }

    public function failed(Task $task, Throwable $e): void
    {
        $this->write($task, fn (array $row): array => [
            'at' => now()->timestamp,
            'fails' => (int) ($row['fails'] ?? 0) + 1,
            'error' => ErrorDigest::clean($e->getMessage()),
        ] + $row);
    }

    /** Called where the schedule is loaded (console): forget jobs that no longer exist. */
    public function sync(Schedule $schedule): void
    {
        $this->edit(function (array $rows) use ($schedule): array {
            $keep = [];
            foreach ($schedule->events() as $task) {
                $name = self::name($task);
                $keep[$name] = ['cron' => $task->expression, 'tz' => (string) ($task->timezone ?: config('app.timezone'))]
                    + ($rows[$name] ?? ['since' => now()->timestamp]);
            }

            return $keep;
        });
    }

    /** @return list<array{name: string, at: ?Carbon, seconds: ?float, fails: int, error: ?string, late: bool}> */
    public function tasks(): array
    {
        $out = [];
        foreach ($this->read() as $name => $row) {
            $out[] = [
                'name' => (string) $name,
                'at' => isset($row['at']) ? Carbon::createFromTimestamp((int) $row['at']) : null,
                'seconds' => isset($row['seconds']) ? (float) $row['seconds'] : null,
                'fails' => (int) ($row['fails'] ?? 0),
                'error' => $row['error'] ?? null,
                'late' => $this->late($row),
            ];
        }
        usort($out, fn (array $a, array $b): int => [$b['fails'] > 0, $b['late'], $a['name']] <=> [$a['fails'] > 0, $a['late'], $b['name']]);

        return $out;
    }

    public function lastRunAt(): ?Carbon
    {
        $at = max([0, ...array_map(fn (array $r): int => (int) ($r['at'] ?? 0), array_values($this->read()))]);

        return $at > 0 ? Carbon::createFromTimestamp($at) : null;
    }

    /** @param array<string,mixed> $row */
    private function late(array $row): bool
    {
        $last = (int) ($row['at'] ?? $row['since'] ?? 0);
        if ($last === 0) {
            return false;
        }
        try {
            // The first run due after the last one we saw. If that is well past, it was missed.
            $due = (new CronExpression((string) ($row['cron'] ?? '')))->getNextRunDate(Carbon::createFromTimestamp($last), 0, false, (string) ($row['tz'] ?? 'UTC'))->getTimestamp();
        } catch (Throwable) {
            return false;
        }

        return now()->timestamp - $due > self::GRACE_MINUTES * 60;
    }

    private static function name(Task $task): string
    {
        if (filled($task->description)) {
            return (string) $task->description;
        }

        return trim((string) preg_replace('/^.*?[\'"]?artisan[\'"]?\s+/', '', (string) $task->command)) ?: 'unnamed job';
    }

    private function write(Task $task, callable $change): void
    {
        try {
            $this->edit(function (array $rows) use ($task, $change): array {
                $name = self::name($task);
                $rows[$name] = $change($rows[$name] ?? []);

                return $rows;
            });
        } catch (Throwable) {
            // Bookkeeping must never break the job it is about.
        }
    }

    private static function file(): string
    {
        return OpsState::path('schedule.json');
    }

    /** @return array<string,array<string,mixed>> */
    private function read(): array
    {
        return OpsState::read(self::file());
    }

    private function edit(callable $change): void
    {
        OpsState::edit(self::file(), $change);
    }
}
