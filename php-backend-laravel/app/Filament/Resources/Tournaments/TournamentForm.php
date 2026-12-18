<?php

declare(strict_types=1);

namespace App\Filament\Resources\Tournaments;

use App\Models\LiveMatch;
use App\Models\Tournament;
use App\Models\User;
use App\Services\Tournaments\TournamentDetails;
use Filament\Forms\Components\CheckboxList;
use Filament\Forms\Components\DatePicker;
use Filament\Forms\Components\FileUpload;
use Filament\Forms\Components\Select;
use Filament\Forms\Components\TextInput;
use Filament\Forms\Components\Textarea;
use Filament\Schemas\Components\Grid;
use Filament\Schemas\Components\Section;
use Filament\Schemas\Components\Utilities\Get;
use Filament\Schemas\Schema;
use Illuminate\Validation\ValidationException;

/**
 * Haraan's create / edit form for a tournament — every field the app's wizard has, for all
 * eight sports. Each sport's format fields carry the sport in their name (format_football,
 * fr_tennis_best_of…) so two sports never share a field; toInput() turns the form back into
 * the app's request shape and TournamentDetails validates it exactly as the app's create does.
 */
final class TournamentForm
{
    public static function configure(Schema $schema): Schema
    {
        return $schema->components([
            Section::make('Host and basics')
                ->description('The host runs the tournament in the app: teams, fixtures and scoring. Pick the player who will.')
                ->columns(2)
                ->schema([
                    Select::make('user_id')->label('Host player')->required()->searchable()
                        ->getSearchResultsUsing(fn (string $search): array => self::players($search))
                        ->getOptionLabelUsing(fn ($value): ?string => self::playerLabel(User::find($value)))
                        ->visibleOn('create'),
                    Select::make('sport')->label('Sport')->required()->live()
                        ->options(collect(Tournament::sportKeys())->mapWithKeys(fn ($s) => [$s => Tournament::sportLabel($s)])->all())
                        ->disabled(fn (?Tournament $record): bool => $record !== null && LiveMatch::where('tournament_id', $record->id)->exists())
                        ->helperText(fn (?Tournament $record): ?string => $record !== null && LiveMatch::where('tournament_id', $record->id)->exists()
                            ? 'Fixed: games are already drawn in this sport.' : null),
                    TextInput::make('name')->required()->minLength(3)->maxLength(120)->columnSpanFull(),
                    Select::make('category')->required()->options(Tournament::CATEGORIES)->live()->default('open'),
                    TextInput::make('category_other')->label('Category name')->maxLength(60)
                        ->visible(fn (Get $get): bool => $get('category') === 'other')->required(fn (Get $get): bool => $get('category') === 'other'),
                    Select::make('age_group')->label('Age group')->required()->options(Tournament::AGE_GROUPS)->default('open'),
                    Select::make('gender')->label('Who plays')->options(Tournament::GENDERS)
                        ->visible(fn (Get $get): bool => self::isTeam($get('sport')))->required(fn (Get $get): bool => self::isTeam($get('sport'))),
                    Textarea::make('description')->rows(3)->maxLength(2000)->columnSpanFull(),
                    FileUpload::make('banner_path')->label('Banner')->image()->disk('public')->directory('tournaments/banners')
                        ->maxSize(6144)->acceptedFileTypes(['image/jpeg', 'image/png', 'image/webp']),
                    FileUpload::make('logo_path')->label('Logo')->image()->disk('public')->directory('tournaments/logos')
                        ->maxSize(2048)->acceptedFileTypes(['image/jpeg', 'image/png', 'image/webp']),
                ]),

            Section::make('When and where')
                ->columns(2)
                ->schema([
                    DatePicker::make('start_date')->label('Starts')->required()->native(false)->displayFormat('j M Y'),
                    DatePicker::make('end_date')->label('Ends')->required()->native(false)->displayFormat('j M Y')
                        ->afterOrEqual('start_date')->helperText('At most 180 days after the start.'),
                    TextInput::make('city')->required()->minLength(2)->maxLength(100),
                    TextInput::make('venue')->label('Ground / venue')->maxLength(150),
                    TextInput::make('district')->maxLength(100),
                    TextInput::make('state')->maxLength(100),
                ]),

            Section::make('Format')
                ->description('A preset\'s numbers are fixed by Haraan, exactly as in the app. Choose Custom to set your own.')
                ->visible(fn (Get $get): bool => filled($get('sport')))
                ->schema(fn (): array => array_merge([self::cricketFormat()], array_map(
                    fn (string $s): Grid => self::sportFormat($s),
                    array_values(array_filter(Tournament::sportKeys(), fn ($s) => $s !== 'cricket')),
                ), [
                    TextInput::make('format_name')->label('Custom format name')->maxLength(60)
                        ->visible(fn (Get $get): bool => self::formatOf($get) === 'custom')
                        ->required(fn (Get $get): bool => self::formatOf($get) === 'custom'),
                ])),

            Section::make('Structure, entry and organiser')
                ->columns(2)
                ->schema([
                    Select::make('structure')->required()->options(Tournament::STRUCTURES)->default('league'),
                    TextInput::make('teams_count')->label('Teams expected')->numeric()->minValue(2)->maxValue(128),
                    TextInput::make('entry_fee')->label('Entry fee (₹)')->numeric()->minValue(0)->maxValue(1000000),
                    TextInput::make('prize_pool')->label('Prizes')->maxLength(120),
                    TextInput::make('organizer_name')->label('Organiser name')->required()->minLength(2)->maxLength(100),
                    TextInput::make('organizer_phone')->label('Organiser mobile')->required()->tel()->maxLength(20),
                ]),
        ]);
    }

    private static function cricketFormat(): Grid
    {
        $is = fn (string $sport) => fn (Get $get): bool => $get('sport') === $sport;
        $fmt = fn (string ...$f) => fn (Get $get): bool => $get('sport') === 'cricket' && in_array($get('format_cricket'), $f, true);

        return Grid::make(3)->visible($is('cricket'))->schema([
            Select::make('format_cricket')->label('Format')->live()->required($is('cricket'))
                ->options(collect(Tournament::FORMATS)->map(fn ($f) => $f['label'])->all()),
            TextInput::make('overs_per_innings')->label('Overs per innings')->numeric()->minValue(1)->maxValue(90)
                ->visible($fmt(...Tournament::OVERS_CHOSEN_BY_ORGANISER))->required($fmt(...Tournament::OVERS_CHOSEN_BY_ORGANISER)),
            TextInput::make('match_days')->label('Days per match')->numeric()->minValue(1)->maxValue(5)->visible($fmt('test')),
            TextInput::make('players_per_side')->label('Players a side')->numeric()->minValue(4)->maxValue(15)->default(11)->required($is('cricket')),
            Select::make('ball_type')->label('Ball')->required($is('cricket'))
                ->options(array_combine(Tournament::BALL_TYPES, array_map('ucfirst', Tournament::BALL_TYPES))),
            Select::make('surface_cricket')->label('Pitch')->required($is('cricket'))->options(Tournament::PITCH_TYPES),
        ]);
    }

    private static function sportFormat(string $sport): Grid
    {
        $spec = Tournament::SPORTS[$sport];
        $on = fn (Get $get): bool => $get('sport') === $sport;
        $custom = fn (Get $get): bool => $get('sport') === $sport && $get('format_'.$sport) === 'custom';

        $fields = [
            Select::make('format_'.$sport)->label('Format')->live()->required($on)
                ->options(collect($spec['formats'])->map(fn ($f) => $f['label'])->all()),
        ];
        if ($spec['team']) {
            $fields[] = TextInput::make('players_'.$sport)->label('Players a side')->numeric()
                ->minValue($spec['players'][0])->maxValue($spec['players'][1])->visible($custom)->required($custom);
        }
        foreach ($spec['rules'] as $key => $rule) {
            $name = 'fr_'.$sport.'_'.$key;
            $fields[] = match (true) {
                isset($rule['values']) => Select::make($name)->label($rule['label'])->options($rule['values'])->visible($custom)->required($custom),
                isset($rule['in']) => Select::make($name)->label($rule['label'])->options(array_combine($rule['in'], array_map('strval', $rule['in'])))->visible($custom)->required($custom),
                default => TextInput::make($name)->label($rule['label'])->numeric()->minValue($rule['min'])->maxValue($rule['max'])->visible($custom)->required($custom),
            };
        }
        if (isset($spec['surfaces'])) {
            $fields[] = Select::make('surface_'.$sport)->label('Surface')->options($spec['surfaces'])->required($on);
        }
        foreach ($spec['options'] ?? [] as $key => $option) {
            $name = 'opt_'.$sport.'_'.$key;
            $fields[] = isset($option['values'])
                ? Select::make($name)->label($option['label'])->options($option['values'])->default($option['default'])
                : TextInput::make($name)->label($option['label'].(isset($option['suffix']) ? ' ('.trim($option['suffix']).')' : ''))->numeric()->minValue($option['min'])->maxValue($option['max']);
        }
        if (isset($spec['events'])) {
            $fields[] = CheckboxList::make('events_'.$sport)->label('Events')->options($spec['events'])->columns(2)->required($on)->columnSpanFull();
        }

        return Grid::make(3)->visible($on)->schema($fields);
    }

    // ── Form ⇄ the app's request shape ──────────────────────────────────────

    /** @return array<string, mixed> */
    public static function toInput(array $d): array
    {
        $sport = (string) ($d['sport'] ?? '');
        $in = array_intersect_key($d, array_flip([
            'sport', 'name', 'category', 'category_other', 'description', 'age_group', 'gender', 'city', 'venue',
            'district', 'state', 'start_date', 'end_date', 'structure', 'teams_count', 'entry_fee', 'prize_pool',
            'organizer_name', 'organizer_phone', 'format_name',
        ]));
        foreach (['start_date', 'end_date'] as $k) {
            if (! empty($in[$k])) {
                $in[$k] = substr((string) $in[$k], 0, 10);
            }
        }
        if (! Tournament::isTeamSport($sport)) {
            unset($in['gender']);
        }
        if ($sport === 'cricket') {
            return $in + array_filter([
                'match_format' => $d['format_cricket'] ?? null,
                'overs_per_innings' => $d['overs_per_innings'] ?? null,
                'match_days' => $d['match_days'] ?? null,
                'players_per_side' => $d['players_per_side'] ?? null,
                'ball_type' => $d['ball_type'] ?? null,
                'surface' => $d['surface_cricket'] ?? null,
            ], fn ($v) => $v !== null && $v !== '');
        }
        $spec = Tournament::SPORTS[$sport] ?? null;
        if ($spec === null) {
            return $in;
        }
        $in['match_format'] = $d['format_'.$sport] ?? null;
        if (($in['match_format'] ?? null) === 'custom') {
            if ($spec['team']) {
                $in['players_per_side'] = $d['players_'.$sport] ?? null;
            }
            foreach (array_keys($spec['rules']) as $key) {
                $in['format_rules'][$key] = $d['fr_'.$sport.'_'.$key] ?? null;
            }
        }
        if (isset($spec['surfaces'])) {
            $in['surface'] = $d['surface_'.$sport] ?? null;
        }
        foreach (array_keys($spec['options'] ?? []) as $key) {
            $v = $d['opt_'.$sport.'_'.$key] ?? null;
            if ($v !== null && $v !== '') {
                $in['options'][$key] = $v;
            }
        }
        if (isset($spec['events'])) {
            $in['events'] = array_values((array) ($d['events_'.$sport] ?? []));
        }

        return $in;
    }

    /** @return array<string, mixed> */
    public static function fromRecord(Tournament $t): array
    {
        $s = (string) $t->sport;
        $d = $t->only([
            'user_id', 'sport', 'name', 'category', 'category_other', 'description', 'age_group', 'gender', 'city', 'venue',
            'district', 'state', 'structure', 'teams_count', 'entry_fee', 'prize_pool', 'organizer_name', 'organizer_phone',
            'format_name', 'overs_per_innings', 'match_days', 'players_per_side', 'ball_type',
        ]);
        $d['start_date'] = $t->start_date?->toDateString();
        $d['end_date'] = $t->end_date?->toDateString();
        $d['banner_path'] = self::storedPath($t->banner_path);
        $d['logo_path'] = self::storedPath($t->logo_path);
        if ($s === 'cricket') {
            $d['format_cricket'] = $t->match_format;
            $d['surface_cricket'] = $t->surface;

            return $d;
        }
        $d['format_'.$s] = $t->match_format;
        $d['players_'.$s] = $t->players_per_side;
        foreach ((array) $t->format_rules as $k => $v) {
            $d['fr_'.$s.'_'.$k] = $v;
        }
        $d['surface_'.$s] = $t->surface;
        foreach ((array) $t->options as $k => $v) {
            $d['opt_'.$s.'_'.$k] = $v;
        }
        $d['events_'.$s] = (array) $t->events;

        return $d;
    }

    /**
     * Validate as the app does (but a past start date is fine for Haraan) and return the
     * columns to save. A refusal names the form's own field so it shows beside it.
     *
     * @return array<string, mixed>
     */
    public static function columns(array $data, ?Tournament $record = null): array
    {
        $input = self::toInput($data);
        try {
            $cols = TournamentDetails::validated($input, admin: true);
        } catch (ValidationException $e) {
            $sport = (string) ($input['sport'] ?? '');
            $msgs = [];
            foreach ($e->errors() as $key => $list) {
                $msgs['data.'.self::fieldFor($sport, (string) $key)] = $list;
            }
            throw ValidationException::withMessages($msgs);
        }
        if ($record !== null && $cols['sport'] !== $record->sport && LiveMatch::where('tournament_id', $record->id)->exists()) {
            throw ValidationException::withMessages(['data.sport' => 'Games are already drawn in '.Tournament::sportLabel($record->sport).'.']);
        }
        foreach (['banner_path', 'logo_path'] as $img) {
            $path = $data[$img] ?? null;
            $cols[$img] = is_string($path) && $path !== '' ? '/storage/'.ltrim(preg_replace('#^/?storage/#', '', $path) ?? $path, '/') : null;
        }

        return $cols;
    }

    private static function fieldFor(string $sport, string $key): string
    {
        $cricket = $sport === 'cricket';

        return match (true) {
            $key === 'match_format' => 'format_'.($cricket ? 'cricket' : $sport),
            $key === 'surface' => 'surface_'.($cricket ? 'cricket' : $sport),
            $key === 'players_per_side' && ! $cricket => 'players_'.$sport,
            $key === 'events' || str_starts_with($key, 'events.') => 'events_'.$sport,
            str_starts_with($key, 'format_rules.') => 'fr_'.$sport.'_'.substr($key, 13),
            str_starts_with($key, 'options.') => 'opt_'.$sport.'_'.substr($key, 8),
            default => $key,
        };
    }

    /** "/storage/tournaments/x.jpg" → "tournaments/x.jpg", the path FileUpload keeps on the public disk. */
    private static function storedPath(?string $path): ?string
    {
        return $path ? ltrim((string) preg_replace('#^/?storage/#', '', $path), '/') : null;
    }

    private static function formatOf(Get $get): ?string
    {
        $s = (string) $get('sport');

        return $s === '' ? null : $get('format_'.$s);
    }

    private static function isTeam(?string $sport): bool
    {
        return $sport !== null && $sport !== '' && Tournament::isTeamSport($sport);
    }

    /** @return array<int, string> */
    public static function players(string $search): array
    {
        return User::query()
            ->whereRaw("upper(coalesce(role, 'USER')) in ('USER','PLAYER','MEMBER')")
            ->where(fn ($q) => $q->where('name', 'like', "%{$search}%")
                ->orWhere('player_id', 'like', "%{$search}%")
                ->orWhere('phone', 'like', "%{$search}%")
                ->orWhere('email', 'like', "%{$search}%")
                ->orWhere('username', 'like', "%{$search}%"))
            ->limit(20)->get()
            ->mapWithKeys(fn (User $u): array => [$u->id => self::playerLabel($u)])->all();
    }

    public static function playerLabel(?User $u): ?string
    {
        return $u === null ? null : $u->name.($u->player_id ? ' · '.$u->player_id : '').($u->phone ? ' · '.$u->phone : '');
    }
}
