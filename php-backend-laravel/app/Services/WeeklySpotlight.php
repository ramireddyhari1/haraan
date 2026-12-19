<?php

declare(strict_types=1);

namespace App\Services;

use App\Models\LiveMatch;
use App\Models\User;
use App\Support\BusinessClock;
use Carbon\Carbon;
use Illuminate\Support\Collection;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\DB;

/**
 * "Haraan Weekly Spotlight": the best single cricket performance from the viewer's area in the
 * last full week (Monday to Sunday, business time zone). Read from player_match_stats, which is
 * rebuilt from the real ball-by-ball log, so every figure on the card happened.
 *
 * The week is fixed until the next Monday, so the pick changes once a week on its own. The
 * area is the signed-in player's district, else matches within RADIUS_KM of the device, else
 * the player's state; with nothing nearby the card is left out rather than borrowed from
 * somewhere the viewer has never played.
 */
final class WeeklySpotlight
{
    private const RADIUS_KM = 40.0;

    /** Points for the pick: a run is one, a wicket twenty — the same weights as split XP. */
    private const WICKET = 20;

    /** How many players the week features, one post each. */
    private const LIMIT = 10;

    public static function for(?User $viewer, ?float $lat, ?float $lng, ?Carbon $now = null): array
    {
        [$from, $to, $weekStart] = self::lastWeek($now);

        $district = trim((string) ($viewer?->district ?? ''));
        $state = trim((string) ($viewer?->state ?? ''));
        $geo = $lat !== null && $lng !== null ? sprintf('%.2f,%.2f', $lat, $lng) : '';
        $key = 'weekly-spotlight:v2:'.$weekStart->toDateString().':'.md5($district.'|'.$geo.'|'.$state);

        return Cache::remember($key, now()->addHours(6), function () use ($from, $to, $weekStart, $district, $state, $lat, $lng): array {
            $matches = self::weekMatches($from, $to);
            if ($matches->isEmpty()) {
                return [];
            }

            $scopes = [];
            if ($district !== '') {
                $scopes[] = [$district, $matches->filter(fn (LiveMatch $m): bool => strcasecmp(trim((string) $m->district), $district) === 0)];
            }
            if ($lat !== null && $lng !== null) {
                $near = $matches->filter(fn (LiveMatch $m): bool => $m->latitude !== null && $m->longitude !== null
                    && self::km($lat, $lng, (float) $m->latitude, (float) $m->longitude) <= self::RADIUS_KM);
                $area = trim((string) ($near->first()?->district ?? ''));
                $scopes[] = [$area !== '' ? $area : 'Near you', $near];
            }
            if ($state !== '') {
                $scopes[] = [$state, $matches->filter(fn (LiveMatch $m): bool => strcasecmp(trim((string) $m->state), $state) === 0)];
            }

            foreach ($scopes as [$area, $pool]) {
                $picks = self::best($pool);
                if ($picks !== []) {
                    $total = count($picks);

                    return array_map(
                        fn (object $s, int $i): array => self::card($s, $pool->firstWhere('id', $s->match_id), $area, $weekStart, $i + 1, $total),
                        $picks, array_keys($picks),
                    );
                }
            }

            return [];
        });
    }

    /** @return array{0: Carbon, 1: Carbon, 2: Carbon} UTC bounds of last Mon–Sun, and that Monday (local). */
    public static function lastWeek(?Carbon $now = null): array
    {
        $local = BusinessClock::local($now ?? now());
        // ISO weekday arithmetic, not startOfWeek(): that follows the locale's first day.
        $thisMonday = $local->copy()->startOfDay()->subDays($local->dayOfWeekIso - 1);
        $weekStart = $thisMonday->copy()->subWeek();

        return [$weekStart->copy()->utc(), $thisMonday->copy()->utc(), $weekStart];
    }

    /** @return Collection<int, LiveMatch> */
    private static function weekMatches(Carbon $from, Carbon $to): Collection
    {
        return LiveMatch::query()
            ->whereNotNull('completed_at')
            ->where('completed_at', '>=', $from)
            ->where('completed_at', '<', $to)
            ->where('is_private', false)
            ->whereNull('hidden_at')
            ->where(fn ($q) => $q->whereNull('sport')->orWhere('sport', '')->orWhere('sport', 'cricket'))
            ->get();
    }

    /**
     * The week's top players, each with their single best performance (registered players with
     * a public profile), best first.
     *
     * @return list<object>
     */
    private static function best(Collection $pool): array
    {
        if ($pool->isEmpty()) {
            return [];
        }

        return DB::table('player_match_stats as s')
            ->join('users as u', 'u.id', '=', 's.user_id')
            ->whereIn('s.match_id', $pool->pluck('id'))
            ->where(fn ($q) => $q->whereNull('s.sport')->orWhere('s.sport', 'cricket'))
            ->where(fn ($q) => $q->whereNull('u.privacy_public_profile')->orWhere('u.privacy_public_profile', true))
            ->whereRaw('(s.runs + ? * s.wickets) > 0', [self::WICKET])
            ->select('s.*', 'u.name as u_name', 'u.player_id as u_player_id', 'u.avatar as u_avatar',
                'u.player_avatar as u_player_avatar', 'u.is_verified as u_verified')
            // Points, then the cheaper effort: fewer balls faced, fewer runs given.
            ->orderByRaw('(s.runs + ? * s.wickets) DESC', [self::WICKET])
            ->orderBy('s.balls')
            ->orderBy('s.runs_conceded')
            ->get()
            // Rows are best-first, so a player's first row is their best of the week.
            ->unique('user_id')
            ->take(self::LIMIT)
            ->values()
            ->all();
    }

    private static function card(object $s, ?LiveMatch $m, string $area, Carbon $weekStart, int $rank = 1, int $total = 1): array
    {
        $stats = json_decode((string) ($s->stats ?? ''), true) ?: [];
        $bat = $stats['batting'] ?? [];
        $runs = (int) $s->runs;
        $balls = (int) $s->balls;
        $wkts = (int) $s->wickets;
        $conceded = (int) $s->runs_conceded;
        $notOut = $balls > 0 && (int) ($bat['outs'] ?? 1) === 0;
        $sixes = (int) ($bat['sixes'] ?? 0);
        $fours = (int) ($bat['fours'] ?? 0);

        $batPts = $runs;
        $bowlPts = $wkts * self::WICKET;
        $kind = $wkts >= 2 && $runs >= 20 ? 'allround' : ($bowlPts > $batPts ? 'bowl' : 'bat');

        $name = trim((string) ($s->u_name ?: $s->player_name));
        // A name typed all in lower case reads as a typo on a headline: give it capitals.
        if ($name !== '' && $name === mb_strtolower($name)) {
            $name = mb_convert_case($name, MB_CASE_TITLE);
        }
        $parts = preg_split('/\s+/', $name) ?: [$name];
        $last = count($parts) > 1 ? array_pop($parts) : $name;
        $first = count($parts) > 0 && $last !== $name ? implode(' ', $parts) : '';
        // "V Rambabu" is called by his full name; "V" alone would read as a typo.
        $who = mb_strlen($first) > 2 ? $first : $name;

        $batFig = $runs.($notOut ? '*' : '');
        $bowlFig = $wkts.'/'.$conceded;
        $homeName = trim((string) ($m?->home_full ?: $m?->home));
        $awayName = trim((string) ($m?->away_full ?: $m?->away));
        $opponent = $s->side === 'away' ? $homeName : ($s->side === 'home' ? $awayName : '');
        $vs = $opponent !== '' ? " against {$opponent}" : '';
        $top = $rank === 1;
        [$figure, $sub, $detail, $headline] = match ($kind) {
            'bowl' => [$bowlFig, '('.self::overs((string) $s->overs_bowled).')',
                trim(self::econ($s->overs_bowled, $conceded)),
                $top ? "{$who}'s {$wkts} for {$conceded} was the spell of the week" : "{$who} took {$wkts} for {$conceded}{$vs}"],
            'allround' => [$batFig, "({$balls})", "and {$bowlFig} with the ball",
                ($top ? "{$who} did it all: " : "{$who}: ")."{$batFig} off {$balls} and {$wkts} wickets{$vs}"],
            default => [$batFig, "({$balls})",
                implode(' · ', array_filter([$sixes > 0 ? "{$sixes} ".($sixes === 1 ? 'six' : 'sixes') : null,
                    $fours > 0 ? "{$fours} ".($fours === 1 ? 'four' : 'fours') : null,
                    $balls > 0 ? 'SR '.(int) round($runs * 100 / $balls) : null])),
                $top ? "{$who}'s {$batFig} off {$balls} was the knock of the week" : "{$who} made {$batFig} off {$balls}{$vs}"],
        };

        $home = trim((string) ($m?->home_full ?: $m?->home));
        $away = trim((string) ($m?->away_full ?: $m?->away));
        $played = $m?->completed_at ? BusinessClock::local($m->completed_at) : null;
        $weekEnd = $weekStart->copy()->addDays(6);

        return [
            'week_start' => $weekStart->toDateString(),
            'week_label' => $weekStart->month === $weekEnd->month
                ? $weekStart->format('j').'–'.$weekEnd->format('j M')
                : $weekStart->format('j M').' – '.$weekEnd->format('j M'),
            'area' => $area,
            'rank' => $rank,
            'of' => $total,
            'headline' => $headline,
            'kind' => $kind,
            'player' => [
                'player_id' => $s->u_player_id,
                'name' => $name,
                'first' => $first,
                'last' => $last,
                'photo' => $s->u_avatar ?: null,
                'avatar' => $s->u_player_avatar ?: null,
                'verified' => (bool) $s->u_verified,
            ],
            'figure' => $figure,
            'figure_sub' => $sub,
            'detail' => $detail,
            'won' => $s->result === 'win',
            'match' => [
                'id' => $m?->id,
                'title' => $home !== '' && $away !== '' ? "{$home} vs {$away}" : (string) ($m?->title ?? ''),
                'format' => trim((string) ($m?->competition ?? '')),
                'place' => trim((string) ($m?->locality ?: $m?->venue ?: $m?->district ?: '')),
                'date' => $played?->format('j M'),
            ],
        ];
    }

    private static function overs(string $overs): string
    {
        return rtrim(rtrim($overs, '0'), '.') ?: '0';
    }

    private static function econ(string $overs, int $conceded): string
    {
        [$o, $b] = array_pad(array_map('intval', explode('.', $overs)), 2, 0);
        $balls = $o * 6 + $b;

        return $balls > 0 ? 'Econ '.number_format($conceded * 6 / $balls, 2) : '';
    }

    private static function km(float $aLat, float $aLng, float $bLat, float $bLng): float
    {
        $r = 6371.0;
        $dLat = deg2rad($bLat - $aLat);
        $dLng = deg2rad($bLng - $aLng);
        $h = sin($dLat / 2) ** 2 + cos(deg2rad($aLat)) * cos(deg2rad($bLat)) * sin($dLng / 2) ** 2;

        return 2 * $r * asin(min(1.0, sqrt($h)));
    }
}
