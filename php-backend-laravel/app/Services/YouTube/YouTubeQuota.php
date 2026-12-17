<?php

declare(strict_types=1);

namespace App\Services\YouTube;

use App\Support\PlatformRules;
use Illuminate\Support\Carbon;
use Illuminate\Support\Facades\DB;

/**
 * The YouTube Data API's daily allowance, counted on our side.
 *
 * Google meters the whole Cloud project (10,000 units a day by default) and resets at midnight
 * Pacific time. Running out mid-match would leave a scorer unable to END a broadcast, so new
 * broadcasts are refused while there is still room for the ones already running to finish.
 */
final class YouTubeQuota
{
    /** Kept back for ending running broadcasts and channel checks. */
    public const RESERVE = 300;

    /** What starting one broadcast costs: insert broadcast + insert stream + bind. */
    public const START_COST = 150;

    public static function day(): string
    {
        return Carbon::now('America/Los_Angeles')->toDateString();
    }

    public static function spend(int $units): void
    {
        if ($units <= 0) {
            return;
        }
        $day = self::day();
        $now = now();
        DB::table('youtube_quota_days')->insertOrIgnore(['day' => $day, 'units' => 0, 'created_at' => $now, 'updated_at' => $now]);
        DB::table('youtube_quota_days')->where('day', $day)->update([
            'units' => DB::raw('units + '.(int) $units),
            'updated_at' => $now,
        ]);
    }

    public static function used(): int
    {
        return (int) (DB::table('youtube_quota_days')->where('day', self::day())->value('units') ?? 0);
    }

    public static function remaining(): int
    {
        return max(0, PlatformRules::int('youtube.daily_quota') - self::used());
    }

    /** Room for one more broadcast, leaving the reserve untouched. */
    public static function canStartBroadcast(): bool
    {
        return self::remaining() >= self::START_COST + self::RESERVE;
    }
}
