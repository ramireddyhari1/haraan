<?php

declare(strict_types=1);

namespace App\Services\Ops;

use App\Services\PlayerAvatarMaker;
use Illuminate\Support\Carbon;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Queue;
use Illuminate\Support\Facades\Schema;
use Illuminate\Support\Str;

/**
 * Every check behind /control → Server status and the phone alerts ({@see ServerAlerts}).
 *
 * What PHP can see itself (CPU, database, Redis…) is probed here. What only root can see
 * (backups, the certificate, services, pending restarts) comes from the host report the
 * server writes each minute, see {@see HostReport}. Every probe degrades instead of throwing:
 * the dev box is Windows and has no host report at all.
 */
final class ServerHealth
{
    private const QUEUE_BACKLOG = 200;

    private const IST = 'Asia/Kolkata';

    /** Units the server reports, by name before any "@": what they are in plain words, icon, and brand. */
    private const WORKERS = [
        'nginx' => ['Web server', 'line:globe', null],
        'php-fpm' => ['App and website code', 'brand:php', 'php'],
        'redis-server' => ['Redis service', 'brand:redis', 'redis'],
        'haraan-queue' => ['Notifications and background jobs', 'line:bell', null],
        'haraan-reverb' => ['Live scores and chat', 'line:activity', null],
        'livekit' => ['Live match video', 'line:video', null],
        'haraan-queue-avatars' => ['AI avatar workers', 'line:layers', null],
        'fail2ban' => ['Login attack blocker', 'line:shield', null],
    ];

    public function __construct(
        private readonly HostReport $host,
        private readonly ScheduleLog $schedule,
        private readonly ErrorDigest $errors,
    ) {}

    /** @return list<array<string,mixed>> */
    public function meters(): array
    {
        return [
            $this->cpuMeter() + ['key' => 'cpu', 'delay' => 5],
            $this->memoryMeter() + ['key' => 'memory', 'delay' => 5],
            $this->diskMeter() + ['key' => 'disk', 'alert' => true],
        ];
    }

    /** @return list<array<string,mixed>> */
    public function services(): array
    {
        return [
            $this->databaseRow(),
            $this->cacheRow(),
            $this->redisRow(),
            $this->queueRow(),
            $this->whatsappRow(),
            $this->laravelRow(),
            $this->phpRow(),
        ];
    }

    /**
     * Everything the alerts watch.
     *
     * @return list<array<string,mixed>>
     */
    public function all(): array
    {
        return [
            ...$this->meters(), ...$this->services(), ...$this->workers(),
            ...$this->failingTasks(), ...$this->backups(), ...$this->security(), $this->errorRow(),
        ];
    }

    /** The programs that must be running, and the scheduler. @return list<array<string,mixed>> */
    public function workers(): array
    {
        $rows = [];
        if (! $this->host->present()) {
            $rows[] = $this->row('Server report', 'line:server', null, 'Only the live server reports its programs, backups and updates', null, 'idle', 'Not on this computer');
        } elseif ($this->host->stale()) {
            $rows[] = $this->row('Server report', 'line:server', null, 'Last report ' . $this->ago($this->host->at()) . '. Programs, backups and updates can’t be checked until it is back', null, 'down', 'Stopped');
        } else {
            $units = [];
            foreach ((array) $this->host->get('services') as $unit => $info) {
                $name = preg_replace(['/@.*$/', '/^php[\d.]+-fpm$/'], ['', 'php-fpm'], (string) $unit);
                $units[$name][] = (array) $info;
            }
            foreach (self::WORKERS as $unit => [$label, $icon, $brand]) {
                if (isset($units[$unit])) {
                    $rows[] = $this->workerRow($unit, $label, $icon, $brand, $units[$unit]);
                }
            }
        }

        $beat = $this->schedule->lastRunAt();
        if ($beat !== null) {
            $dead = $beat->lt(now()->subMinutes(5));
            $rows[] = $this->row('Scheduled jobs', 'line:clock', null, count($this->schedule->tasks()) . ' jobs · last one ran ' . $this->ago($beat), null, $dead ? 'down' : 'ok', $dead ? 'Stopped' : null);
        }

        return $rows;
    }

    /** @param list<array<string,mixed>> $units */
    private function workerRow(string $unit, string $label, string $icon, ?string $brand, array $units): array
    {
        $total = count($units);
        $up = count(array_filter($units, fn (array $u): bool => ($u['state'] ?? '') === 'active'));
        $memory = (int) array_sum(array_map(fn (array $u): int => (int) ($u['memory'] ?? 0), $units));
        $since = max(array_map(fn (array $u): int => (int) ($u['since'] ?? 0), $units));

        $detail = $total > 1 ? "{$up} of {$total} running" : ($up ? 'Running' : 'Not running');
        if ($up > 0 && $since > 0) {
            $detail .= ' · started ' . $this->ago(Carbon::createFromTimestamp($since));
        }
        $status = $up === $total ? 'ok' : ($up === 0 ? 'down' : 'warn');
        // Avatars are made by hand: these may be stopped on purpose.
        if ($unit === 'haraan-queue-avatars' && $this->avatarsByHand()) {
            $detail .= ' · not needed while avatars are made by hand';
            $status = $status === 'ok' ? 'ok' : 'idle';
        }

        return $this->row($label, $icon, $brand, $detail, $memory > 0 ? $this->bytes($memory) : null, $status, $status === 'warn' ? ($total - $up) . ' stopped' : null, true);
    }

    private function avatarsByHand(): bool
    {
        try {
            return app(PlayerAvatarMaker::class)->byHand();
        } catch (\Throwable) {
            return false; // Redis or the database is down; its own row says so
        }
    }

    /** Every scheduled job with its last run. @return list<array<string,mixed>> */
    public function tasks(): array
    {
        return array_map(function (array $t): array {
            [$status, $note] = match (true) {
                $t['fails'] > 0 => ['warn', $t['fails'] === 1 ? 'Failed once' : "Failed {$t['fails']} times"],
                $t['late'] => ['warn', 'Missed a run'],
                $t['at'] === null => ['idle', 'Not run yet'],
                default => ['ok', 'OK'],
            };

            return [
                'name' => Str::ucfirst(str_replace([':', '-', '_'], [': ', ' ', ' '], $t['name'])),
                'detail' => $t['at'] ? $this->ago($t['at']) . ($t['seconds'] !== null ? ' · took ' . ($t['seconds'] < 1 ? 'under 1 s' : round($t['seconds']) . ' s') : '') : '',
                'error' => $t['fails'] > 0 ? $t['error'] : null,
                'status' => $status, 'note' => $note, 'fails' => $t['fails'], 'key' => 'task-' . Str::slug($t['name']),
            ];
        }, $this->schedule->tasks());
    }

    /** Jobs that failed twice in a row: one bad run is usually nothing. */
    private function failingTasks(): array
    {
        return array_map(fn (array $t): array => [
            ...$this->row('Scheduled job: ' . $t['name'], 'line:clock', null, (string) $t['error'], null, $t['fails'] >= 2 ? 'warn' : 'ok', $t['fails'] >= 2 ? $t['note'] : null, true),
            'key' => $t['key'],
        ], $this->tasks());
    }

    /** @return list<array<string,mixed>> */
    public function backups(): array
    {
        if (! $this->host->fresh()) {
            return [];
        }
        $b = (array) $this->host->get('backup');
        $offsite = $this->row('Copy outside this server', 'line:globe', null, 'Backups are only on a second disk in the same computer', null, 'idle', 'Not set up');
        if (! ($b['mounted'] ?? false)) {
            return [$this->row('Backup disk', 'line:hard-drive', null, 'The backup disk isn’t connected, so backups can’t be saved', null, 'down', 'Not connected'), $offsite];
        }

        $latest = (array) ($b['latest'] ?? []);
        $at = isset($latest['at']) ? Carbon::createFromTimestamp((int) $latest['at']) : null;
        $size = (int) ($latest['db_bytes'] ?? 0) + (int) ($latest['files_bytes'] ?? 0);
        $before = (int) ($b['previous_bytes'] ?? 0);
        $run = (array) ($b['last_run'] ?? []);
        [$status, $note] = match (true) {
            $this->host->backupRunning() => ['ok', 'Running now'],
            (int) ($run['exit'] ?? 0) !== 0 => ['down', 'Last one failed'],
            $at === null => ['down', 'None found'],
            $at->lt(now()->subHours(26)) => ['down', 'Missed'],
            empty($latest['db_bytes']) || empty($latest['files_bytes']) => ['down', 'Incomplete'],
            $before > 0 && $size < $before / 2 => ['warn', 'Much smaller'],
            default => ['ok', null],
        };
        $detail = $at === null ? 'No backup on the disk'
            : $this->when($at) . ' · database ' . $this->bytes((int) ($latest['db_bytes'] ?? 0)) . ' · files ' . $this->bytes((int) ($latest['files_bytes'] ?? 0)) . ' · ' . (int) ($b['count'] ?? 0) . ' days kept';
        if ($status === 'down' && filled($run['error'] ?? null)) {
            $detail .= ' · ' . Str::limit((string) $run['error'], 140);
        }

        $total = (int) ($b['disk_total'] ?? 0);
        $free = (int) ($b['disk_free'] ?? 0);
        $used = $total > 0 ? (int) round(($total - $free) / $total * 100) : 0;

        return [
            $this->row('Last backup', 'line:archive', null, $detail, $size > 0 ? $this->bytes($size) : null, $status, $note, true),
            $this->row('Backup disk', 'line:hard-drive', null, $this->bytes($free) . ' free of ' . $this->bytes($total), "{$used}%", $used >= 90 ? 'warn' : 'ok', $used >= 90 ? 'Almost full' : null, true),
            $offsite,
        ];
    }

    /** @return list<array<string,mixed>> */
    public function security(): array
    {
        if (! $this->host->fresh()) {
            return [];
        }
        $restart = (array) $this->host->get('restart');
        $needed = (bool) ($restart['needed'] ?? false);
        $kernel = collect((array) ($restart['packages'] ?? []))->contains(fn ($p): bool => str_starts_with((string) $p, 'linux-'));
        $rows = [
            $this->row('Server restart', 'line:power', null,
                $needed ? 'Updates' . ($kernel ? ', including the system core,' : '') . ' take effect after a restart' : 'No restart waiting',
                $this->uptime() ? 'up ' . $this->uptime() : null, $needed ? 'warn' : 'ok', $needed ? 'Needed' : 'Not needed'),
        ];

        $updates = $this->host->get('updates');
        if (is_array($updates)) {
            $security = (int) ($updates['security'] ?? 0);
            $rows[] = $this->row('System updates', 'line:download', null, $security > 0 ? "{$security} security updates waiting. They normally install by themselves" : 'Security updates install by themselves; none waiting',
                (int) ($updates['total'] ?? 0) . ' waiting', $security > 0 ? 'warn' : 'ok', $security > 0 ? 'Security waiting' : 'Nothing urgent');
        }

        $expires = (int) $this->host->get('certificate_expires');
        if ($expires > 0) {
            $date = Carbon::createFromTimestamp($expires);
            $days = (int) floor(now()->diffInDays($date, false));
            // It renews itself 30 days before; under 21 means renewing has been failing.
            $rows[] = $this->row('Website certificate', 'line:lock', null, ($days < 0 ? 'Expired ' : 'Valid until ') . $date->timezone(self::IST)->format('j M Y') . ' · renews by itself',
                max(0, $days) . ' days', $days < 3 ? 'down' : ($days < 21 ? 'warn' : 'ok'), $days < 0 ? 'Expired' : ($days < 21 ? 'Not renewing' : null), true);
        }

        $bans = $this->host->get('bans');
        if (is_array($bans)) {
            $rows[] = $this->row('Blocked logins', 'line:shield', null, (int) ($bans['total'] ?? 0) . ' addresses blocked since the blocker last started', (int) ($bans['now'] ?? 0) . ' now', 'ok', 'Watching');
        }

        return $rows;
    }

    /** @return array{groups: list<array<string,mixed>>, errors: int, warnings: int, last_hour: int, readable: bool} */
    public function errors(): array
    {
        return $this->errors->recent();
    }

    private function errorRow(): array
    {
        $e = $this->errors();
        $many = $e['last_hour'] >= ErrorDigest::SPIKE;

        return $this->row('App errors', 'line:triangle-alert', null, "{$e['last_hour']} in the last hour", null, $many ? 'warn' : 'ok', $many ? 'Many errors' : null, true);
    }

    private function ago(?Carbon $at): string
    {
        return $at === null ? 'never' : ($at->gt(now()->subMinute()) ? 'just now' : $at->diffForHumans());
    }

    private function when(Carbon $at): string
    {
        $t = $at->copy()->timezone(self::IST);

        return ($t->isToday() ? 'Today' : ($t->isYesterday() ? 'Yesterday' : $t->format('j M'))) . $t->format(', g:i A');
    }

    // ---------------------------------------------------------------------
    //  Host meters — label, icon, value, unit, detail, pct (0–100|null),
    //  ticks (threshold marks on the bar, in %), status.
    //  status ∈ ok | warn | down | idle
    // ---------------------------------------------------------------------

    private function cpuMeter(): array
    {
        $load = function_exists('sys_getloadavg') ? sys_getloadavg() : false;
        if ($load === false) {
            return $this->meter('CPU load', 'line:cpu', '—', '', 'Load average is not reported on this OS', null, 'idle');
        }

        $cores = $this->cpuCount();
        $perCore = $cores ? $load[0] / $cores : $load[0];
        $pct = (int) min(100, round($perCore * 100));
        // Load per core > 1.0 means saturated.
        $status = $perCore >= 1.5 ? 'down' : ($perCore >= 0.9 ? 'warn' : 'ok');
        $detail = sprintf('load %.2f · %.2f · %.2f', $load[0], $load[1], $load[2])
            . ($cores ? " · {$cores} cores" : '');

        return $this->meter('CPU load', 'line:cpu', (string) $pct, '%', $detail, $pct, $status, [90]);
    }

    /** System RAM from /proc/meminfo. Uses MemAvailable, so page cache isn't counted as "used". */
    private function memoryMeter(): array
    {
        $info = @is_readable('/proc/meminfo') ? (string) @file_get_contents('/proc/meminfo') : '';
        preg_match('/^MemTotal:\s+(\d+)/m', $info, $t);
        preg_match('/^MemAvailable:\s+(\d+)/m', $info, $a);
        if (! $t || ! $a || (int) $t[1] <= 0) {
            return $this->meter('Memory', 'line:memory-stick', '—', '', 'System memory is not readable on this OS', null, 'idle');
        }

        $total = (int) $t[1] * 1024;
        $used = max(0, $total - (int) $a[1] * 1024);
        $pct = (int) round($used / $total * 100);
        $status = $pct >= 90 ? 'down' : ($pct >= 80 ? 'warn' : 'ok');

        $detail = $this->bytes($used) . ' of ' . $this->bytes($total);
        preg_match('/^SwapTotal:\s+(\d+)/m', $info, $st);
        preg_match('/^SwapFree:\s+(\d+)/m', $info, $sf);
        if ($st && $sf && (int) $st[1] > 0) {
            $detail .= ' · swap ' . $this->bytes(((int) $st[1] - (int) $sf[1]) * 1024) . ' used';
        }

        return $this->meter('Memory', 'line:memory-stick', (string) $pct, '%', $detail, $pct, $status, [80, 90]);
    }

    private function diskMeter(): array
    {
        $free = @disk_free_space(base_path());
        $total = @disk_total_space(base_path());
        if ($free === false || $total === false || $total <= 0) {
            return $this->meter('Disk', 'line:hard-drive', '—', '', 'Disk size is not readable here', null, 'idle');
        }

        $pct = (int) round((($total - $free) / $total) * 100);
        $status = $pct >= 90 ? 'down' : ($pct >= 80 ? 'warn' : 'ok');

        return $this->meter('Disk', 'line:hard-drive', (string) $pct, '%', $this->bytes((int) $free) . ' free of ' . $this->bytes((int) $total), $pct, $status, [80, 90]);
    }

    // ---------------------------------------------------------------------
    //  Service rows — name, icon, brand (colour key), detail, metric, status, note.
    // ---------------------------------------------------------------------

    private function databaseRow(): array
    {
        $driver = (string) config('database.connections.' . config('database.default') . '.driver', 'database');
        $brand = in_array($driver, ['mysql', 'mariadb'], true) ? 'mysql' : ($driver === 'sqlite' ? 'sqlite' : null);
        $icon = $brand ? "brand:{$brand}" : 'line:database';
        $label = ['sqlite' => 'SQLite', 'mysql' => 'MySQL', 'mariadb' => 'MariaDB', 'pgsql' => 'PostgreSQL'][$driver] ?? ucfirst($driver);

        try {
            $start = microtime(true);
            DB::connection()->select('select 1');
            $ms = (int) round((microtime(true) - $start) * 1000);

            $detail = $label;
            if ($driver === 'sqlite') {
                $path = DB::connection()->getConfig('database');
                if (is_string($path) && is_file($path)) {
                    $detail .= ' · ' . $this->bytes((int) filesize($path));
                }
                try {
                    $jm = strtoupper((string) (DB::connection()->select('PRAGMA journal_mode')[0]->journal_mode ?? ''));
                    if ($jm !== '') {
                        $detail .= " · {$jm} journal";
                    }
                } catch (\Throwable) {
                    // pragma unavailable — ignore
                }
            }

            return $this->row('Database', $icon, $brand, $detail, "{$ms} ms", $ms > 500 ? 'warn' : 'ok', $ms > 500 ? 'Slow' : null);
        } catch (\Throwable $e) {
            return $this->row('Database', $icon, $brand, $label . ' · ' . $this->short($e), null, 'down');
        }
    }

    private function cacheRow(): array
    {
        $store = (string) config('cache.default');
        $isRedis = $store === 'redis';

        try {
            $start = microtime(true);
            Cache::put('server_status:probe', '1', 5);
            $ok = Cache::get('server_status:probe') === '1';
            $ms = (int) round((microtime(true) - $start) * 1000);

            return $this->row('Cache', $isRedis ? 'brand:redis' : 'line:layers', $isRedis ? 'redis' : null,
                ucfirst($store) . ' store · write and read back', "{$ms} ms", $ok ? 'ok' : 'warn', $ok ? null : 'Not writable');
        } catch (\Throwable $e) {
            return $this->row('Cache', $isRedis ? 'brand:redis' : 'line:layers', $isRedis ? 'redis' : null,
                ucfirst($store) . ' store · ' . $this->short($e), null, 'down');
        }
    }

    private function redisRow(): array
    {
        $usesRedis = in_array('redis', [config('cache.default'), config('session.driver'), config('queue.default')], true);

        if (! $usesRedis && ! extension_loaded('redis') && ! class_exists(\Predis\Client::class)) {
            return $this->row('Redis', 'brand:redis', 'redis', 'Not used — cache, sessions and queue run without it', null, 'idle');
        }

        try {
            $start = microtime(true);
            $pong = app('redis')->connection()->ping();
            $ms = (int) round((microtime(true) - $start) * 1000);
            $ok = $pong === true || (is_string($pong) && str_contains($pong, 'PONG'));

            return $this->row('Redis', 'brand:redis', 'redis', $ok ? 'PING answered PONG' : 'No PONG reply', "{$ms} ms", $ok ? 'ok' : 'warn');
        } catch (\Throwable $e) {
            // Configured to use redis but can't reach it = real problem; otherwise informational.
            return $this->row('Redis', 'brand:redis', 'redis', $this->short($e), null, $usesRedis ? 'down' : 'idle');
        }
    }

    private function queueRow(): array
    {
        $conn = (string) config('queue.default');
        $failed = 0;
        $pending = null;

        try {
            if (Schema::hasTable('failed_jobs')) {
                $failed = (int) DB::table('failed_jobs')->count();
            }
            if ($conn !== 'sync') {
                $pending = Queue::size('default') + Queue::size('avatars');
            }
        } catch (\Throwable) {
            // tables missing — leave as defaults
        }

        $detail = ucfirst($conn) . ' driver' . ($conn === 'sync' ? ' · jobs run inline' : '');

        return $this->row(
            'Queue',
            'line:list-ordered',
            null,
            $detail,
            $pending !== null ? "{$pending} waiting" : null,
            $failed > 0 || $pending > self::QUEUE_BACKLOG ? 'warn' : 'ok',
            $failed > 0 ? "{$failed} failed" : ($pending > self::QUEUE_BACKLOG ? 'Backed up' : null),
            true,
        );
    }

    private function whatsappRow(): array
    {
        // WhatsApp goes through Meta's Cloud API — report config health rather than pinging a local service.
        $configured = app(\App\Services\WhatsAppService::class)->isConfigured();
        $enabled = filter_var(config('services.whatsapp.enabled', false), FILTER_VALIDATE_BOOLEAN);
        $from = (string) config('services.whatsapp.phone_number_id');

        if ($configured && $enabled) {
            return $this->row('WhatsApp', 'brand:whatsapp', 'whatsapp', 'Meta Cloud API' . ($from ? ' · number id ' . $from : ''), null, 'ok', 'Sending');
        }
        if ($configured) {
            return $this->row('WhatsApp', 'brand:whatsapp', 'whatsapp', 'Meta Cloud API · credentials set, META_WHATSAPP_ENABLED is off', null, 'warn', 'Switched off');
        }

        return $this->row('WhatsApp', 'brand:whatsapp', 'whatsapp', 'Set META_WHATSAPP_PHONE_NUMBER_ID and the access token', null, 'idle', 'Not set up');
    }

    private function laravelRow(): array
    {
        $debug = (bool) config('app.debug');
        $env = (string) app()->environment();
        // Debug on in production leaks stack traces to visitors — flag it.
        $risky = $debug && $env === 'production';

        return $this->row('Laravel', 'brand:laravel', 'laravel', $env . ' · debug ' . ($debug ? 'on' : 'off'),
            'v' . app()->version(), $risky ? 'warn' : 'ok', $risky ? 'Debug is on' : null);
    }

    private function phpRow(): array
    {
        $opcacheOn = false;
        if (function_exists('opcache_get_status')) {
            try {
                $s = @opcache_get_status(false);
                $opcacheOn = is_array($s) && ($s['opcache_enabled'] ?? false);
            } catch (\Throwable) {
                // ignore
            }
        }

        $limitRaw = (string) ini_get('memory_limit');
        $limit = $this->parseBytes($limitRaw) > 0 ? $limitRaw : 'no limit';
        $detail = PHP_SAPI . ' · OPcache ' . ($opcacheOn ? 'on' : 'off')
            . ' · this request ' . $this->bytes(memory_get_peak_usage(true)) . ' / ' . $limit;

        return $this->row('PHP', 'brand:php', 'php', $detail, 'v' . PHP_VERSION, 'ok');
    }

    /** "3d 4h" from /proc/uptime; null where the OS doesn't expose it. */
    public function uptime(): ?string
    {
        $raw = @is_readable('/proc/uptime') ? (string) @file_get_contents('/proc/uptime') : '';
        $secs = (int) (float) strtok($raw, ' ');
        if ($secs <= 0) {
            return null;
        }
        $d = intdiv($secs, 86400);
        $h = intdiv($secs % 86400, 3600);
        $m = intdiv($secs % 3600, 60);

        return $d > 0 ? "{$d}d {$h}h" : ($h > 0 ? "{$h}h {$m}m" : "{$m}m");
    }

    // ---------------------------------------------------------------------
    //  Helpers
    // ---------------------------------------------------------------------

    /**
     * @param  int[]  $ticks  Threshold marks drawn on the bar, in percent.
     * @return array<string,mixed>
     */
    private function meter(string $label, string $icon, string $value, string $unit, string $detail, ?int $pct, string $status, array $ticks = []): array
    {
        return compact('label', 'icon', 'value', 'unit', 'detail', 'pct', 'status', 'ticks') + ['name' => $label, 'note' => match ($status) {
            'down' => $label === 'CPU load' ? 'Overloaded' : 'Almost full',
            'warn' => $label === 'CPU load' ? 'Busy' : 'Filling up',
            default => null,
        }];
    }

    /**
     * @param  bool  $alert  A `warn` here is worth a push. `down` always is.
     * @param  string|null  $note  Overrides the default status word (e.g. "3 failed").
     * @return array<string,mixed>
     */
    private function row(string $name, string $icon, ?string $brand, string $detail, ?string $metric, string $status, ?string $note = null, bool $alert = false): array
    {
        return compact('name', 'icon', 'brand', 'detail', 'metric', 'status', 'note', 'alert') + ['key' => Str::slug($name)];
    }

    private function cpuCount(): ?int
    {
        if (is_file('/proc/cpuinfo')) {
            $n = preg_match_all('/^processor\s*:/m', (string) @file_get_contents('/proc/cpuinfo'));
            if ($n > 0) {
                return $n;
            }
        }
        $env = (int) getenv('NUMBER_OF_PROCESSORS'); // Windows

        return $env > 0 ? $env : null;
    }

    /** Parse a php.ini shorthand size (e.g. "128M", "1G", "-1") into bytes; ≤0 means unlimited. */
    private function parseBytes(string $val): int
    {
        $val = trim($val);
        if ($val === '' || $val === '-1') {
            return -1;
        }
        $num = (int) $val;

        return match (strtolower(substr($val, -1))) {
            'g' => $num * 1024 * 1024 * 1024,
            'm' => $num * 1024 * 1024,
            'k' => $num * 1024,
            default => $num,
        };
    }

    private function bytes(int $bytes): string
    {
        $units = ['B', 'KB', 'MB', 'GB', 'TB'];
        $i = 0;
        $n = (float) $bytes;
        while ($n >= 1024 && $i < count($units) - 1) {
            $n /= 1024;
            $i++;
        }

        return ($n >= 10 || $i === 0 ? number_format($n) : number_format($n, 1)) . ' ' . $units[$i];
    }

    private function short(\Throwable $e): string
    {
        $msg = trim($e->getMessage());

        return mb_strlen($msg) > 90 ? mb_substr($msg, 0, 87) . '…' : $msg;
    }
}
