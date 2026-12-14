<?php

declare(strict_types=1);

namespace App\Services\Stats;

use App\Models\LiveMatch;
use App\Models\MatchTag;
use App\Models\User;
use App\Services\AvatarCutout;
use App\Support\MediaUrl;
use App\Support\PlatformRules;

/**
 * The fun one-match tags for a finished cricket match, worked out from each player's figures
 * on the MVP ranking. Box cricket matches use the box set, every other ground the normal set
 * (a tag marked "any" is in both). Shaped like a match badge so the app's Badges unlocked row,
 * celebration and share card draw them with no change.
 */
final class MatchTags
{
    /**
     * @param  array<int, array<string, mixed>>  $mvp  rows from the match's MVP ranking
     * @return array<int, array<string, string>>
     */
    public static function forMatch(LiveMatch $match, array $mvp): array
    {
        if ($match->completed_at === null || $mvp === [] || ! PlatformRules::bool('match_tags.enabled')) {
            return [];
        }
        if (strtolower((string) ($match->sport ?: 'cricket')) !== 'cricket') {
            return [];
        }

        $ground = self::isBox($match) ? 'box' : 'normal';
        $tags = MatchTag::query()
            ->where('is_active', true)
            ->whereIn('ground', [$ground, 'any'])
            ->orderBy('sort')
            ->get();
        if ($tags->isEmpty()) {
            return [];
        }

        $perPlayer = max(1, PlatformRules::int('match_tags.max_per_player'));
        $tierRank = ['legend' => 5, 'platinum' => 4, 'gold' => 3, 'silver' => 2, 'bronze' => 1];

        // The AI avatar and its cut-out for linked players, in one query.
        $ids = array_values(array_filter(array_map(fn (array $r) => (string) ($r['playerId'] ?? ''), $mvp)));
        $users = $ids === [] ? collect() : User::query()->whereIn('player_id', $ids)
            ->get(['player_id', 'avatar', 'player_avatar'])->keyBy('player_id');

        $out = [];
        foreach ($mvp as $row) {
            $figures = self::figures($row);
            $earned = $tags->filter(fn (MatchTag $t) => self::earns($t, $figures))
                ->sortByDesc(fn (MatchTag $t) => [$tierRank[strtolower((string) $t->tier)] ?? 0, -$t->sort])
                ->take($perPlayer);
            if ($earned->isEmpty()) {
                continue;
            }
            $pid = (string) ($row['playerId'] ?? '');
            $u = $pid !== '' ? $users->get($pid) : null;
            $av = (string) ($u?->player_avatar ?? '');
            $cut = $av !== '' ? AvatarCutout::existing($av) : '';
            foreach ($earned as $t) {
                $out[] = [
                    'playerId' => $pid,
                    'name' => (string) ($row['name'] ?? ''),
                    'photo' => (string) ($row['photo'] ?? '') ?: (string) (MediaUrl::resolve($u?->avatar) ?? ''),
                    'avatar' => (string) (MediaUrl::resolve($av) ?? ''),
                    'avatarCut' => (string) (MediaUrl::resolve($cut) ?? ''),
                    'key' => 'tag_'.$t->key,
                    'label' => (string) $t->name,
                    'description' => (string) ($t->description ?? ''),
                    'icon' => (string) $t->icon,
                    'tier' => strtolower((string) $t->tier),
                ];
            }
        }

        usort($out, fn (array $a, array $b) => ($tierRank[$b['tier']] ?? 0) <=> ($tierRank[$a['tier']] ?? 0));

        return $out;
    }

    /** Box/indoor cricket: the ground picked when the match was created. */
    public static function isBox(LiveMatch $match): bool
    {
        $state = is_array($match->sport_state) ? $match->sport_state : [];

        return strtolower((string) ($state['format']['ground'] ?? '')) === 'box';
    }

    /** @return array<string, float> */
    private static function figures(array $r): array
    {
        $runs = (int) ($r['runs'] ?? 0);
        $balls = (int) ($r['ballsFaced'] ?? 0);
        $bb = (int) ($r['ballsBowled'] ?? 0);
        $rc = (int) ($r['runsConceded'] ?? 0);

        return [
            'runs' => $runs, 'balls' => $balls,
            'fours' => (int) ($r['fours'] ?? 0), 'sixes' => (int) ($r['sixes'] ?? 0),
            'boundaries' => (int) ($r['fours'] ?? 0) + (int) ($r['sixes'] ?? 0),
            // A batter who never faced a ball has no strike rate; one who never bowled no economy.
            'strike_rate' => $balls > 0 ? $runs * 100 / $balls : -1,
            'not_out' => $balls > 0 && ! (bool) ($r['out'] ?? true) ? 1 : 0,
            'wickets' => (int) ($r['wickets'] ?? 0), 'balls_bowled' => $bb, 'runs_conceded' => $rc,
            'economy' => $bb > 0 ? $rc * 6 / $bb : -1,
            'maidens' => (int) ($r['maidens'] ?? 0),
        ];
    }

    /** Every rule holds. A rule on strike rate or economy never holds for someone with no balls. */
    public static function earns(MatchTag $t, array $f): bool
    {
        $rules = is_array($t->rules) ? $t->rules : [];
        if ($rules === []) {
            return false;
        }
        foreach ($rules as $rule) {
            $metric = (string) ($rule['metric'] ?? '');
            if (! array_key_exists($metric, $f)) {
                return false;
            }
            $v = $f[$metric];
            if (in_array($metric, ['strike_rate', 'economy'], true) && $v < 0) {
                return false;
            }
            $want = (float) ($rule['value'] ?? 0);
            $ok = match ((string) ($rule['op'] ?? '>=')) {
                '<=' => $v <= $want,
                '=' => abs($v - $want) < 0.0001,
                default => $v >= $want,
            };
            if (! $ok) {
                return false;
            }
        }

        return true;
    }
}
