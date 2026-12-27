<?php

declare(strict_types=1);

namespace App\Services\Ops;

/** Small JSON files under storage/app/private/ops, changed under a lock. */
final class OpsState
{
    public static function path(string $name): string
    {
        return rtrim((string) config('services.ops.state', storage_path('app/private/ops')), '/') . '/' . $name;
    }

    /** @return array<string,mixed> */
    public static function read(string $file): array
    {
        $json = @is_readable($file) ? json_decode((string) @file_get_contents($file), true) : null;

        return is_array($json) ? $json : [];
    }

    /** @param callable(array<string,mixed>): array<string,mixed> $change */
    public static function edit(string $file, callable $change): void
    {
        if (! is_dir(dirname($file))) {
            @mkdir(dirname($file), 0770, true);
        }
        $h = fopen($file, 'c+');
        if ($h === false) {
            throw new \RuntimeException("Can't open {$file}");
        }
        try {
            flock($h, LOCK_EX);
            $now = json_decode((string) stream_get_contents($h), true);
            $json = json_encode($change(is_array($now) ? $now : []), JSON_UNESCAPED_UNICODE | JSON_INVALID_UTF8_SUBSTITUTE);
            rewind($h);
            ftruncate($h, 0);
            fwrite($h, (string) $json);
            fflush($h);
        } finally {
            flock($h, LOCK_UN);
            fclose($h);
        }
    }
}
