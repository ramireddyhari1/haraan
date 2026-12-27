<?php

declare(strict_types=1);

namespace App\Services\Ops;

use Illuminate\Support\Carbon;

/**
 * What only root can see on the live server: services, backups, certificate, updates.
 *
 * scripts/server/haraan-host-probe runs as root every minute and writes report.json here. The
 * website only reads it. The one thing the website may ask for is a backup, by leaving an
 * empty file in requests/; the root script decides what that does. No sudo is involved.
 */
final class HostReport
{
    private const STALE_MINUTES = 5;

    /** @var array<string,mixed>|null */
    private ?array $data = null;

    private static function dir(): string
    {
        return rtrim((string) config('services.ops.dir', '/var/lib/haraan'), '/');
    }

    /** @return array<string,mixed> */
    private function data(): array
    {
        if ($this->data === null) {
            $file = self::dir() . '/report.json';
            $json = @is_readable($file) ? json_decode((string) @file_get_contents($file), true) : null;
            $this->data = is_array($json) ? $json : [];
        }

        return $this->data;
    }

    public function present(): bool
    {
        return $this->data() !== [];
    }

    public function at(): ?Carbon
    {
        return isset($this->data()['at']) ? Carbon::createFromTimestamp((int) $this->data()['at']) : null;
    }

    public function stale(): bool
    {
        return $this->present() && ($this->at()?->lt(now()->subMinutes(self::STALE_MINUTES)) ?? true);
    }

    public function fresh(): bool
    {
        return $this->present() && ! $this->stale();
    }

    public function get(string $key): mixed
    {
        return $this->data()[$key] ?? null;
    }

    public function backupRunning(): bool
    {
        return (bool) ($this->data()['backup']['running'] ?? false) || $this->backupRequested();
    }

    private function backupRequested(): bool
    {
        return @is_file(self::dir() . '/requests/backup');
    }

    /** Asks the server for a backup now; it starts within a minute. False when it can't be asked. */
    public function requestBackup(): bool
    {
        $dir = self::dir() . '/requests';

        return $this->fresh() && @is_dir($dir) && @is_writable($dir) && @touch($dir . '/backup');
    }
}
