<?php

declare(strict_types=1);

namespace App\Services\Tournaments;

use App\Models\Tournament;
use Illuminate\Support\Carbon;
use Illuminate\Support\Facades\Validator;
use Illuminate\Validation\Rule;
use Illuminate\Validation\ValidationException;

/**
 * What a tournament's details may be, and the columns they become. One truth for the app's
 * create wizard (POST /api/tournaments) and /control's create/edit, so a tournament Haraan
 * makes is exactly as valid as one a player makes — a preset's numbers always come from
 * Tournament::FORMATS / SPORTS, never from the form.
 *
 * Banner and logo files are the caller's: this validates and maps the rest.
 */
final class TournamentDetails
{
    /**
     * Validation rules for a sport. `$admin` lets Haraan file a tournament that already began
     * (a past start date) — a player can't.
     *
     * @param  array<string, mixed>  $input
     * @return array<string, mixed>
     */
    public static function rules(string $sport, array $input, bool $admin = false): array
    {
        $isTeam = Tournament::isTeamSport($sport);
        $spec = Tournament::SPORTS[$sport] ?? null;
        $today = Carbon::today()->toDateString();

        $rules = [
            'name' => ['required', 'string', 'min:3', 'max:120'],
            'category' => ['required', Rule::in(array_keys(Tournament::CATEGORIES))],
            'category_other' => ['nullable', 'required_if:category,other', 'string', 'min:2', 'max:60'],
            'description' => ['nullable', 'string', 'max:2000'],
            'banner' => ['nullable', 'image', 'mimes:jpg,jpeg,png,webp', 'max:6144'], // 6 MB
            'logo' => ['nullable', 'image', 'mimes:jpg,jpeg,png,webp', 'max:2048'],   // 2 MB
            'age_group' => ['required', Rule::in(array_keys(Tournament::AGE_GROUPS))],
            // Racquet sports say who plays through their events, never a single gender.
            'gender' => $isTeam
                ? ['required', Rule::in(array_keys(Tournament::GENDERS))]
                : ['prohibited'],

            'city' => ['required', 'string', 'min:2', 'max:100'],
            'venue' => ['nullable', 'string', 'max:150'],
            'district' => ['nullable', 'string', 'max:100'],
            'state' => ['nullable', 'string', 'max:100'],
            'latitude' => ['nullable', 'numeric', 'between:-90,90'],
            'longitude' => ['nullable', 'numeric', 'between:-180,180'],
            'start_date' => $admin
                ? ['required', 'date_format:Y-m-d']
                : ['required', 'date_format:Y-m-d', 'after_or_equal:'.$today],
            'end_date' => ['required', 'date_format:Y-m-d', 'after_or_equal:start_date'],

            'structure' => ['required', Rule::in(array_keys(Tournament::STRUCTURES))],
            'teams_count' => ['nullable', 'integer', 'between:2,128'],
            'entry_fee' => ['nullable', 'integer', 'between:0,1000000'],
            'prize_pool' => ['nullable', 'string', 'max:120'],

            'organizer_name' => ['required', 'string', 'min:2', 'max:100'],
            'organizer_phone' => ['required', 'string', 'max:20'],
        ];

        if ($sport === 'cricket') {
            return $rules + [
                'match_format' => ['required', Rule::in(array_keys(Tournament::FORMATS))],
                'format_name' => ['nullable', 'required_if:match_format,custom', 'string', 'min:2', 'max:60'],
                'overs_per_innings' => ['nullable', 'required_if:match_format,box,custom', 'integer', 'between:1,90'],
                'match_days' => ['nullable', 'integer', 'between:1,5'],
                'players_per_side' => ['required', 'integer', 'between:4,15'],
                'ball_type' => ['required', Rule::in(Tournament::BALL_TYPES)],
                'surface' => ['required', Rule::in(array_keys(Tournament::PITCH_TYPES))],
            ];
        }

        $isCustom = ($input['match_format'] ?? null) === 'custom';
        $rules += [
            'match_format' => ['required', Rule::in(array_keys($spec['formats']))],
            'format_name' => ['nullable', 'required_if:match_format,custom', 'string', 'min:2', 'max:60'],
            'surface' => isset($spec['surfaces'])
                ? ['required', Rule::in(array_keys($spec['surfaces']))]
                : ['prohibited'],
            'options' => ['nullable', 'array'],
        ];
        if ($isCustom) {
            if ($isTeam) {
                $rules['players_per_side'] = [
                    'required', 'integer', 'between:'.$spec['players'][0].','.$spec['players'][1],
                ];
            }
            $rules['format_rules'] = ['required', 'array'];
            foreach ($spec['rules'] as $key => $rule) {
                $rules['format_rules.'.$key] = match (true) {
                    isset($rule['values']) => ['required', Rule::in(array_keys($rule['values']))],
                    isset($rule['in']) => ['required', 'integer', Rule::in($rule['in'])],
                    default => ['required', 'integer', 'between:'.$rule['min'].','.$rule['max']],
                };
            }
        }
        if (isset($spec['events'])) {
            $rules['events'] = ['required', 'array', 'min:1'];
            $rules['events.*'] = ['distinct', Rule::in(array_keys($spec['events']))];
        }
        foreach ($spec['options'] ?? [] as $key => $option) {
            $rules['options.'.$key] = isset($option['values'])
                ? ['nullable', Rule::in(array_keys($option['values']))]
                : ['nullable', 'integer', 'between:'.$option['min'].','.$option['max']];
        }

        return $rules;
    }

    /**
     * The checks rules can't say: a real Indian mobile and at most 180 days. Returns the
     * normalised phone.
     *
     * @param  array<string, mixed>  $v
     */
    public static function checks(array $v): string
    {
        $phone = self::normalizeIndianMobile((string) $v['organizer_phone']);
        if ($phone === null) {
            throw ValidationException::withMessages([
                'organizer_phone' => 'Enter a valid 10-digit mobile number.',
            ]);
        }

        if (Carbon::parse($v['start_date'])->diffInDays(Carbon::parse($v['end_date'])) > 180) {
            throw ValidationException::withMessages([
                'end_date' => 'A tournament can run for at most 180 days.',
            ]);
        }

        return $phone;
    }

    /**
     * Validate a whole set of details (no files) the way the app's create does, and return
     * the columns. For /control.
     *
     * @param  array<string, mixed>  $input
     * @return array<string, mixed>
     */
    public static function validated(array $input, bool $admin = true): array
    {
        $sport = (string) ($input['sport'] ?? '');
        Validator::make(['sport' => $sport], ['sport' => ['required', Rule::in(Tournament::sportKeys())]])->validate();
        $v = Validator::make($input, self::rules($sport, $input, $admin))->validate();
        $phone = self::checks($v);

        return self::columns($sport, $v, $phone);
    }

    /**
     * Validated details → tournament columns (everything but user_id and the two images).
     *
     * @param  array<string, mixed>  $v
     * @return array<string, mixed>
     */
    public static function columns(string $sport, array $v, string $phone, ?string $fallbackDistrict = null, ?string $fallbackState = null): array
    {
        $isTeam = Tournament::isTeamSport($sport);
        $format = $v['match_format'];
        $formatColumns = $sport === 'cricket'
            ? self::cricketFormat($format, $v)
            : self::sportFormat(Tournament::SPORTS[$sport], $format, $v, $isTeam);

        // A cricket tournament has no rules/events/options; another sport no cricket columns.
        $blank = $sport === 'cricket'
            ? ['format_rules' => null, 'events' => null, 'options' => null]
            : ['overs_per_innings' => null, 'balls_per_innings' => null, 'innings_per_side' => null, 'match_days' => null, 'ball_type' => null];

        return $formatColumns + $blank + [
            'sport' => $sport,
            'name' => trim($v['name']),
            'category' => $v['category'],
            'category_other' => $v['category'] === 'other' ? trim((string) $v['category_other']) : null,
            'description' => isset($v['description']) ? (trim($v['description']) ?: null) : null,
            'gender' => $isTeam ? $v['gender'] : null,
            'age_group' => $v['age_group'],
            'city' => trim($v['city']),
            'venue' => isset($v['venue']) ? (trim($v['venue']) ?: null) : null,
            'district' => $v['district'] ?? $fallbackDistrict,
            'state' => $v['state'] ?? $fallbackState,
            'latitude' => $v['latitude'] ?? null,
            'longitude' => $v['longitude'] ?? null,
            'start_date' => $v['start_date'],
            'end_date' => $v['end_date'],
            'match_format' => $format,
            'format_name' => $format === 'custom' ? trim((string) $v['format_name']) : null,
            'surface' => $v['surface'] ?? null,
            'structure' => $v['structure'],
            'teams_count' => $v['teams_count'] ?? null,
            'entry_fee' => $v['entry_fee'] ?? null,
            'prize_pool' => isset($v['prize_pool']) ? (trim($v['prize_pool']) ?: null) : null,
            'organizer_name' => trim($v['organizer_name']),
            'organizer_phone' => $phone,
        ];
    }

    /**
     * Cricket's format columns. Fixed formats carry their own overs; box and custom take the
     * organiser's (required by validation).
     *
     * @param  array<string, mixed>  $v
     * @return array<string, mixed>
     */
    private static function cricketFormat(string $format, array $v): array
    {
        $spec = Tournament::FORMATS[$format];

        return [
            'overs_per_innings' => in_array($format, Tournament::OVERS_CHOSEN_BY_ORGANISER, true)
                ? (int) $v['overs_per_innings']
                : $spec['overs'],
            'balls_per_innings' => $spec['balls'],
            'innings_per_side' => $spec['innings'],
            'match_days' => $format === 'test' ? (int) ($v['match_days'] ?? 2) : null,
            'players_per_side' => (int) $v['players_per_side'],
            'ball_type' => $v['ball_type'],
        ];
    }

    /**
     * Any other sport: a preset's rules and players come from the table (whatever the client
     * sent); a custom format's from the validated input. Options fall back to their defaults.
     *
     * @param  array<string, mixed>  $spec
     * @param  array<string, mixed>  $v
     * @return array<string, mixed>
     */
    private static function sportFormat(array $spec, string $format, array $v, bool $isTeam): array
    {
        if ($format === 'custom') {
            $formatRules = [];
            foreach ($spec['rules'] as $key => $rule) {
                $value = $v['format_rules'][$key];
                $formatRules[$key] = isset($rule['values']) ? (string) $value : (int) $value;
            }
            $players = $isTeam ? (int) $v['players_per_side'] : null;
        } else {
            $formatRules = $spec['formats'][$format]['rules'];
            $players = $isTeam ? $spec['formats'][$format]['players'] : null;
        }

        $options = [];
        foreach ($spec['options'] ?? [] as $key => $option) {
            $value = $v['options'][$key] ?? $option['default'];
            $options[$key] = $value === null ? null : (isset($option['values']) ? (string) $value : (int) $value);
        }

        return [
            'format_rules' => $formatRules,
            'events' => isset($spec['events']) ? array_values(array_unique($v['events'])) : null,
            'options' => $options === [] ? null : $options,
            'players_per_side' => $players,
        ];
    }

    /** "+91 98765 43210" / "098765-43210" / "9876543210" → "9876543210"; anything else → null. */
    public static function normalizeIndianMobile(string $raw): ?string
    {
        $digits = preg_replace('/\D+/', '', $raw) ?? '';
        if (strlen($digits) === 12 && str_starts_with($digits, '91')) {
            $digits = substr($digits, 2);
        } elseif (strlen($digits) === 11 && str_starts_with($digits, '0')) {
            $digits = substr($digits, 1);
        }

        return preg_match('/^[6-9]\d{9}$/', $digits) === 1 ? $digits : null;
    }
}
