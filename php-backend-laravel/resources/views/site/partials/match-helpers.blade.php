@php
/*
 | Shared PHP helpers for the web ActionBoard match-detail pages. Ported from the
 | app (CrexUI.teamShortCode / sanitizeScore, ball colouring, stat maths) so the web
 | tabs render identically. Guarded with function_exists so the partial can be
 | @included by both the layout and each tab view without redeclaration errors.
 */

if (!function_exists('hrn_team_code')) {
    /** Compact hero code from a raw team name (mirrors CrexUI.teamShortCode). */
    function hrn_team_code(string $raw): string
    {
        $name = trim($raw);
        if ($name === '') return '?';
        if (mb_strlen($name) <= 4 && $name === mb_strtoupper($name)) return $name;

        $words = preg_split('/[\s\-_]+/', $name, -1, PREG_SPLIT_NO_EMPTY) ?: [];
        if (count($words) >= 2) {
            return mb_strtoupper(implode('', array_map(fn ($w) => mb_substr($w, 0, 1), array_slice($words, 0, 4))));
        }
        $w = strtolower(preg_replace('/[^a-z0-9]/i', '', $words[0] ?? ''));
        $suffixes = ['palle','palli','pally','halli','nagaram','nagar','puram','palem','valasa','cherla','konda','gudem','peta','pet','wada','vada','giri','puri','pur','bad'];
        foreach ($suffixes as $suf) {
            if (strlen($w) > strlen($suf) + 1 && str_ends_with($w, $suf)) {
                $stem = substr($w, 0, -strlen($suf));
                return mb_substr(mb_strtoupper($stem[0] . $suf[0]), 0, 3);
            }
        }
        return mb_strtoupper(mb_substr($w, 0, 3));
    }
}

if (!function_exists('hrn_sanitize_score')) {
    /** Clamp wickets to 0..10 so a bad row can't render "504/30". */
    function hrn_sanitize_score(string $raw): string
    {
        $slash = strpos($raw, '/');
        if ($slash === false) return $raw;
        $runs = trim(substr($raw, 0, $slash));
        $rest = trim(substr($raw, $slash + 1));
        if (!preg_match('/^(\d+)(.*)$/', $rest, $m)) return $raw;
        $wkts = min((int) $m[1], 10);
        return "{$runs}/{$wkts}{$m[2]}";
    }
}

if (!function_exists('hrn_ball_kind')) {
    /** Colour bucket for a ball chip: six | four | wicket | extra | dot | run. */
    function hrn_ball_kind($ball): string
    {
        $b = strtoupper(trim((string) $ball));
        return match (true) {
            $b === '6' => 'six',
            $b === '4' => 'four',
            $b === 'W' => 'wicket',
            // Extras with runs too: "WD+1", "NB+4", "2B", "2LB".
            in_array($b, ['WD','NB','B','BYE','LB'], true)
                || preg_match('/^(WD|NB)\+\d+$|^\d+(B|LB)$/', $b) === 1 => 'extra',
            $b === '0' || $b === '•' || $b === '' => 'dot',
            default => 'run',
        };
    }
}

if (!function_exists('hrn_initial')) {
    function hrn_initial(?string $name): string
    {
        $n = trim((string) $name);
        return $n === '' ? '?' : mb_strtoupper(mb_substr($n, 0, 1));
    }
}

if (!function_exists('hrn_sr')) {
    function hrn_sr(int $runs, int $balls): string
    {
        return $balls > 0 ? number_format($runs / $balls * 100, 1) : '0.0';
    }
}

if (!function_exists('hrn_econ')) {
    function hrn_econ(int $runs, int $balls): string
    {
        return $balls > 0 ? number_format($runs / $balls * 6, 2) : '0.00';
    }
}

if (!function_exists('hrn_overs_from_balls')) {
    function hrn_overs_from_balls(int $balls): string
    {
        return intdiv($balls, 6) . '.' . ($balls % 6);
    }
}

if (!function_exists('hrn_team_icon')) {
    /** Resolve a team's crest image URL: an uploaded logo (http or storage path) wins;
     *  otherwise a default emblem key (action1..4) maps to the bundled web image. Returns
     *  '' when there's nothing — callers fall back to a coloured monogram. */
    function hrn_team_icon(?string $logo, ?string $emblem = ''): string
    {
        $logo = trim((string) $logo);
        if ($logo !== '' && strtolower($logo) !== 'null') {
            if (str_starts_with($logo, 'http://') || str_starts_with($logo, 'https://')) return $logo;
            return \Illuminate\Support\Facades\URL::to($logo);
        }
        $key = strtolower(trim((string) $emblem));
        if (preg_match('/^action[1-4]$/', $key)) {
            return asset('images/emblems/' . $key . '.jpg');
        }
        return '';
    }
}

if (!function_exists('hrn_mono_color')) {
    /** Deterministic vivid colour from a name — so monogram avatars/crests read as a
     *  real, varied roster instead of a wall of identical grey placeholder circles. */
    function hrn_mono_color(?string $name): string
    {
        $palette = ['#2563EB','#16A34A','#7C3AED','#DB2777','#EA580C','#0891B2','#D97706','#0D9488','#4F46E5','#BE123C'];
        $key = mb_strtolower(trim((string) $name));
        return $palette[abs(crc32($key)) % count($palette)];
    }
}

if (!function_exists('hrn_parse_rb')) {
    /** "34 (19)" -> ['runs' => 34, 'balls' => 19]. */
    function hrn_parse_rb(?string $s): array
    {
        if (preg_match('/(\d+)\s*\((\d+)\)/', (string) $s, $m)) {
            return ['runs' => (int) $m[1], 'balls' => (int) $m[2]];
        }
        return ['runs' => 0, 'balls' => 0];
    }
}

if (!function_exists('hrn_clean_player_name')) {
    /** The scorer's form of a name, stripped: "Sai kumarreddy*", "Ravi (c)", "K C.". */
    function hrn_clean_player_name(?string $s): string
    {
        $n = trim((string) $s);
        foreach (['(c)', '(wk)', '(vc)'] as $suffix) {
            if (str_ends_with(strtolower($n), $suffix)) {
                $n = substr($n, 0, -strlen($suffix));
            }
        }

        // trim()'s charlist is bytes (it would cut a UTF-8 dagger in half), so both marks go through str_replace.
        return trim(str_replace(['†', '*'], '', $n));
    }
}

if (!function_exists('hrn_squad_member')) {
    /**
     * The registered squad member a shown name (or a line's playerId) belongs to — a port
     * of the app's PlayerLink.memberFor. A guest, a typo or a name two players share stays
     * plain text: opening the wrong person is worse than opening nobody.
     */
    function hrn_squad_member(array $squad, ?string $shown, ?string $playerId = null): ?array
    {
        $registered = [];
        foreach ($squad as $m) {
            if (! is_array($m)) continue;
            $id = trim((string) ($m['id'] ?? ''));
            if ($id === '' || strtolower($id) === 'null') continue;
            if (filter_var($m['is_guest'] ?? false, FILTER_VALIDATE_BOOLEAN)) continue;
            if (trim((string) ($m['name'] ?? '')) === '') continue;
            $registered[] = $m;
        }
        if ($registered === []) return null;

        // The feed names the player outright — no guessing needed.
        $pid = trim((string) $playerId);
        if ($pid !== '' && strtolower($pid) !== 'null') {
            foreach ($registered as $m) {
                if (strcasecmp(trim((string) $m['id']), $pid) === 0) return $m;
            }
        }

        $key = hrn_clean_player_name($shown);
        if ($key === '') return null;
        // Exactly one, or none: an ambiguous name must not open a profile.
        $one = function (array $list): ?array {
            $byId = [];
            foreach ($list as $m) $byId[trim((string) $m['id'])] = $m;
            return count($byId) === 1 ? reset($byId) : null;
        };

        $exact = array_filter($registered, fn ($m) => strcasecmp(hrn_clean_player_name($m['name']), $key) === 0);
        if ($hit = $one($exact)) return $hit;

        foreach ($registered as $m) {
            $u = ltrim(trim((string) ($m['username'] ?? '')), '@');
            if ($u !== '' && strcasecmp($u, ltrim($key, '@')) === 0) return $m;
        }

        // Crease form: "Sandeep V." for "Sandeep Varma".
        $parts = preg_split('/\s+/u', $key, -1, PREG_SPLIT_NO_EMPTY) ?: [];
        if (count($parts) === 2 && mb_strlen(rtrim($parts[1], '.')) === 1) {
            $first = $parts[0]; $initial = rtrim($parts[1], '.');
            $short = array_filter($registered, function ($m) use ($first, $initial) {
                $mp = preg_split('/\s+/u', hrn_clean_player_name($m['name']), -1, PREG_SPLIT_NO_EMPTY) ?: [];
                return count($mp) >= 2 && strcasecmp($mp[0], $first) === 0 && stripos($mp[1], $initial) === 0;
            });
            if ($hit = $one($short)) return $hit;
        }

        // A shortened or extended form of exactly one player's name.
        return $one(array_filter($registered, function ($m) use ($key) {
            $n = hrn_clean_player_name($m['name']);
            return stripos($n, $key) === 0 || stripos($key, $n) === 0;
        }));
    }
}

if (!function_exists('hrn_player_url')) {
    /** Their profile page, or null when the name resolved to nobody. */
    function hrn_player_url(array $squad, ?string $shown, ?string $playerId = null): ?string
    {
        $m = hrn_squad_member($squad, $shown, $playerId);

        return $m === null ? null : route('site.player.profile', ['player_id' => trim((string) $m['id'])]);
    }
}
@endphp
