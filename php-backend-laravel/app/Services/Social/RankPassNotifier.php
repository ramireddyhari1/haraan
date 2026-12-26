<?php

declare(strict_types=1);

namespace App\Services\Social;

use App\Models\LiveMatch;
use App\Models\Notification;
use App\Models\User;
use App\Services\LeaderboardService;
use App\Support\MediaUrl;
use App\Support\PlatformRules;
use Illuminate\Support\Facades\Log;
use Throwable;

/**
 * "Ravi just passed you. You're now No. 7 in YSR Kadapa this month."
 *
 * The district board is read before and after a match gives its XP. Whoever was ahead of a
 * player of that match and is now behind them is told, whether or not they played in it.
 *
 * At most one of these per player in 24 hours, naming the best-placed player who went past:
 * the same friends play six matches in an evening and trade places after each one.
 *
 * Never throws: an alert is never allowed to break the settlement it rides on.
 */
final class RankPassNotifier
{
    /** notifications.source, ≤ 12 characters. */
    public const KIND = 'rank_pass';

    private const BOARD_SIZE = 200;

    private const QUIET_HOURS = 24;

    public function __construct(private readonly LeaderboardService $boards) {}

    private static function on(): bool
    {
        return PlatformRules::bool('social_alerts.enabled') && PlatformRules::bool('social_alerts.rank_passed');
    }

    /**
     * The boards this match can move: the home districts of its registered players.
     *
     * @return array<string, array<string, array{rank: int, xp: int}>> district => player_id => place
     */
    public function snapshot(LiveMatch $match): array
    {
        if (! self::on() || $match->is_private) {
            return [];
        }
        try {
            $out = [];
            $districts = User::query()->whereIn('player_id', $this->playerIds($match))->where('is_guest', false)
                ->whereNotNull('district')->where('district', '!=', '')->distinct()->pluck('district');
            foreach ($districts as $district) {
                $out[(string) $district] = $this->board((string) $district);
            }

            return $out;
        } catch (Throwable $e) {
            Log::warning('rank alert snapshot failed: '.$e->getMessage(), ['match_id' => $match->id]);

            return [];
        }
    }

    /** @param array<string, array<string, array{rank: int, xp: int}>> $before from {@see snapshot} */
    public function notify(LiveMatch $match, array $before): void
    {
        // Only a ranked match moves the board.
        if ($before === [] || ! $match->is_ranked) {
            return;
        }
        try {
            $players = array_flip($this->playerIds($match));
            $top = PlatformRules::int('social_alerts.rank_passed_top');
            foreach ($before as $district => $was) {
                $now = $this->board((string) $district);
                foreach ($was as $pid => $mine) {
                    $pid = (string) $pid; // an all-digit id comes back from an array key as an int
                    $after = $now[$pid] ?? null;
                    if ($mine['rank'] > $top || $after === null || $after['rank'] <= $mine['rank']) {
                        continue;
                    }
                    $passers = $this->passers($players, $pid, $mine, $after, $was, $now);
                    if ($passers !== []) {
                        $this->tell($pid, $passers, $after['rank'], (string) $district);
                    }
                }
            }
        } catch (Throwable $e) {
            Log::warning('rank alert failed: '.$e->getMessage(), ['match_id' => $match->id]);
        }
    }

    /**
     * Players of this match who were behind (or not on the board) and are now ahead on XP,
     * best placed first. Level on XP is not passing: the board only orders those by name.
     *
     * @return list<string>
     */
    private function passers(array $players, string $pid, array $mine, array $after, array $was, array $now): array
    {
        $out = [];
        foreach ($now as $other => $place) { // in board order
            $other = (string) $other;
            if ($other !== $pid && isset($players[$other]) && $place['xp'] > $after['xp']
                && (! isset($was[$other]) || $was[$other]['rank'] > $mine['rank'])) {
                $out[] = $other;
            }
        }

        return $out;
    }

    /** @param list<string> $passers */
    private function tell(string $playerId, array $passers, int $rank, string $district): void
    {
        $target = User::query()->where('player_id', $playerId)->where('is_guest', false)->first();
        if ($target === null || Notification::query()
            ->where('audience_type', 'user')->where('audience_value', (string) $target->id)
            ->where('source', self::KIND)->where('created_at', '>=', now()->subHours(self::QUIET_HOURS))->exists()) {
            return;
        }

        $actor = null;
        foreach ($passers as $id) {
            $candidate = User::query()->where('player_id', $id)->first();
            if ($candidate !== null && ! User::blockExistsBetween($candidate, $target)) {
                $actor = $candidate;
                break;
            }
        }
        if ($actor === null) {
            return;
        }

        Notification::query()->create([
            'title' => mb_substr(trim((string) ($actor->name ?: $actor->username ?: 'A player')), 0, 90).' just passed you',
            'body' => "You're now No. {$rank} in {$district} this month. Play a match to take your place back.",
            'image_url' => $actor->avatar ? MediaUrl::resolve((string) $actor->avatar) : null,
            'deep_link' => 'haraan://player/'.$actor->player_id,
            'audience_type' => 'user',
            'audience_value' => (string) $target->id,
            'status' => 'sent',
            'source' => self::KIND,
        ]);
    }

    /** @return array<string, array{rank: int, xp: int}> in board order */
    private function board(string $district): array
    {
        $out = [];
        foreach ($this->boards->monthly('district', null, $district, self::BOARD_SIZE) as $row) {
            $out[(string) $row['player_id']] = ['rank' => (int) $row['rank'], 'xp' => (int) $row['xp']];
        }

        return $out;
    }

    /** @return list<string> */
    private function playerIds(LiveMatch $match): array
    {
        $ids = [];
        foreach (array_merge((array) $match->home_squad, (array) $match->away_squad) as $p) {
            $id = is_array($p) ? trim((string) ($p['id'] ?? '')) : '';
            if ($id !== '') {
                $ids[$id] = true;
            }
        }

        return array_map('strval', array_keys($ids));
    }
}
