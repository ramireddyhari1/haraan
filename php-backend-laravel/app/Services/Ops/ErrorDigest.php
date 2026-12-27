<?php

declare(strict_types=1);

namespace App\Services\Ops;

use Illuminate\Support\Carbon;
use Illuminate\Support\Str;

/** The app's log for the last day: the same error counted once, in plain words where we know it. */
final class ErrorDigest
{
    /** This many errors in one hour is worth an alert. */
    public const SPIKE = 20;

    private const TAIL_BYTES = 3_000_000;

    private const SHOWN = 12;

    /** What a known message means. First match wins. */
    private const PLAIN = [
        '/database is locked/i' => 'The database was busy and a save was refused',
        '/no such (table|column)/i' => 'The app asked for data the database doesn’t have, usually a missed update step',
        '/disk is full|No space left/i' => 'The disk is full',
        '/^Scheduled command .* failed/i' => 'A scheduled job failed once. It runs again by itself',
        '/cURL error 28|timed out|timeout/i' => 'An outside service took too long to answer',
        '/cURL error (6|7|60)\b|Could not resolve host|Connection refused/i' => 'Another service couldn’t be reached',
        '/paid but not yet confirmed/i' => 'A payment was confirmed late (handled)',
        '/FCM/i' => 'A phone notification couldn’t be sent',
        '/WhatsApp|MSG91/i' => 'A WhatsApp message had a problem',
        '/avatar/i' => 'A player avatar had a problem',
        '/Failed to open stream|No such file/i' => 'A file was missing, usually for a moment during an update',
        '/Allowed memory size/i' => 'A request used too much memory',
    ];

    /** @return array{groups: list<array<string,mixed>>, errors: int, warnings: int, last_hour: int, readable: bool} */
    public function recent(): array
    {
        $out = ['groups' => [], 'errors' => 0, 'warnings' => 0, 'last_hour' => 0, 'readable' => false];
        $file = (string) config('services.ops.log', storage_path('logs/laravel.log'));
        $h = @fopen($file, 'rb');
        if ($h === false) {
            return $out;
        }
        $out['readable'] = true;
        fseek($h, max(0, (int) filesize($file) - self::TAIL_BYTES));
        $day = now()->subDay();
        $hour = now()->subHour();
        $groups = [];
        while (($line = fgets($h)) !== false) {
            if (preg_match('/^\[(\d{4}-\d\d-\d\d[ T]\d\d:\d\d:\d\d)[^\]]*\] \w+\.(ERROR|CRITICAL|ALERT|EMERGENCY|WARNING): (.*)$/', $line, $m) !== 1) {
                continue;
            }
            $at = Carbon::parse($m[1], config('app.timezone'));
            if ($at->lt($day)) {
                continue;
            }
            $warning = $m[2] === 'WARNING';
            $out[$warning ? 'warnings' : 'errors']++;
            if (! $warning && $at->gte($hour)) {
                $out['last_hour']++;
            }
            $text = self::clean((string) preg_replace('/ \{".*$/', '', $m[3]));
            $key = ($warning ? 'w' : 'e') . preg_replace('/[\d#…]+/u', '#', $text);
            $groups[$key] = [
                'plain' => self::plain($m[3], $warning),
                'text' => $text,
                'warning' => $warning,
                'count' => ($groups[$key]['count'] ?? 0) + 1,
                'at' => $at,
            ];
        }
        fclose($h);

        usort($groups, fn (array $a, array $b): int => [$a['warning'], -$a['count'], -$a['at']->timestamp] <=> [$b['warning'], -$b['count'], -$b['at']->timestamp]);
        $out['groups'] = array_map(function (array $g): array {
            $g['when'] = $g['at']->diffForHumans();
            unset($g['at']);

            return $g;
        }, array_slice($groups, 0, self::SHOWN));

        return $out;
    }

    private static function plain(string $message, bool $warning): string
    {
        foreach (self::PLAIN as $pattern => $words) {
            if (preg_match($pattern, $message) === 1) {
                return $words;
            }
        }

        return $warning ? 'Something didn’t go as planned' : 'Something in the app failed';
    }

    /** Short, and without personal details or keys: SQL values, emails, phone numbers, long tokens. */
    public static function clean(string $text): string
    {
        $text = (string) preg_replace([
            '/\((Connection|SQL): .*$/s',
            '/ \(see https:\/\/curl\.se[^)]*\)/',
            '#(https?://[^/\s\])]+)/[^\s\])]*#',
            '/[\w.+-]+@[\w-]+\.[\w.-]+/',
            '/\+?\d[\d ]{8,}\d/',
            '/\b(?=\w*\d)[A-Za-z0-9_\-]{20,}\b/',
            '/([?&](?:key|token|secret|password)=)[^&\s]+/i',
            '#/var/www/haraan/#',
            '/\s+/',
        ], ['', '', '$1', '[email]', '[number]', '[hidden]', '$1[hidden]', '', ' '], $text);

        return Str::limit(trim($text), 180);
    }
}
