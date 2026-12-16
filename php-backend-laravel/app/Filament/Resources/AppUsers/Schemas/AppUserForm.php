<?php

declare(strict_types=1);

namespace App\Filament\Resources\AppUsers\Schemas;

use App\Filament\Resources\Users\Schemas\UserForm;
use App\Models\User;
use Filament\Forms\Components\DatePicker;
use Filament\Forms\Components\Select;
use Filament\Forms\Components\TextInput;
use Filament\Forms\Components\Toggle;
use Filament\Schemas\Components\Section;
use Filament\Schemas\Components\Text;
use Filament\Schemas\Schema;
use Illuminate\Support\HtmlString;

/**
 * Editing a player — not a staff member. The staff form it replaces led with "Staff
 * account", organisation and email-verified fields, and showed every player field as a
 * bare text box, so a typo in "Right-hand" made a value the app had never heard of.
 *
 * Choices here are the app's own lists (ProfileSetupScreen.kt). A value the player
 * already has that is not on the list stays selectable, so opening a record never blanks it.
 *
 * Not editable here, on purpose:
 *  - status: suspending needs a reason the player is shown — use Account → Suspend.
 *  - XP, trust and career totals: they are re-added from matches every time one settles,
 *    so an edit here would vanish. Use Player → Adjust XP.
 */
final class AppUserForm
{
    private const GENDERS = ['Male', 'Female', 'Other'];

    private const ROLES = ['Batsman', 'Bowler', 'All-rounder', 'Wicket-keeper'];

    private const BATTING = ['Right-hand', 'Left-hand'];

    private const BOWLING = [
        'Right-arm fast', 'Right-arm medium', 'Right-arm off-spin', 'Right-arm leg-spin',
        'Left-arm fast', 'Left-arm medium', 'Left-arm orthodox', 'Left-arm chinaman', "Doesn't bowl",
    ];

    public static function configure(Schema $schema): Schema
    {
        return $schema->components([
            Section::make('Pictures')
                ->description('Click a picture to open it full size. To change the avatar, use Player → Update avatar on their page.')
                ->visible(fn (?User $record): bool => $record !== null && (filled($record->player_id) || filled($record->player_avatar)))
                ->schema([Text::make(fn (?User $record) => PlayerPictures::html($record))]),

            Section::make('Account')
                ->columns(2)
                ->schema([
                    TextInput::make('name')->required()->maxLength(120)->columnSpanFull(),
                    TextInput::make('username')
                        ->prefix('@')
                        ->maxLength(20)
                        ->helperText('3–20 letters, numbers, dot or underscore. Starts with a letter.')
                        ->formatStateUsing(fn (?string $state): ?string => $state)
                        ->dehydrateStateUsing(fn (?string $state): ?string => ($n = User::normalizeUsername($state)) === '' ? null : $n)
                        ->rule(fn (?User $record) => function (string $attribute, mixed $value, \Closure $fail) use ($record): void {
                            $n = User::normalizeUsername((string) $value);
                            if ($n === '') {
                                return;
                            }
                            if ($why = User::usernameRejection($n)) {
                                $fail($why);
                            } elseif (! User::usernameIsFree($n, $record?->id)) {
                                $fail('That username is already taken.');
                            }
                        }),
                    TextInput::make('phone')->tel()->maxLength(20)->unique(ignoreRecord: true),
                    TextInput::make('email')->label('Email')->email()->required()->unique(ignoreRecord: true)
                        ->helperText('People who signed up by phone have a made-up address here until they add a real one.'),
                ]),

            Section::make('Player')
                ->columnSpanFull()
                ->columns(['default' => 1, 'md' => 4])
                ->schema([
                    Select::make('primary_sport')->label('Main sport')->native(false)
                        ->options(fn (?User $record): array => self::keep(array_keys(User::SPORT_REQUIRED_ATTRS), $record?->primary_sport)),
                    TextInput::make('district')->maxLength(80),
                    TextInput::make('state')->maxLength(80),
                    Select::make('gender')->native(false)
                        ->options(fn (?User $record): array => self::keep(self::GENDERS, $record?->gender)),
                    DatePicker::make('date_of_birth')->label('Date of birth')->native(false)->maxDate(now()->subYears(5)),
                    TextInput::make('height')->maxLength(20)->placeholder('e.g. 5\'9"'),
                    TextInput::make('birth_place')->label('Born in')->maxLength(80),
                    TextInput::make('nationality')->maxLength(60),
                ]),

            Section::make('Cricket')
                ->columnSpanFull()
                ->columns(['default' => 1, 'md' => 4])
                ->visible(fn (?User $record): bool => $record === null || in_array($record->primary_sport, [null, '', 'Cricket'], true)
                    || filled($record->batting_style) || filled($record->bowling_style))
                ->schema([
                    Select::make('player_role')->label('Role')->native(false)
                        ->options(fn (?User $record): array => self::keep(self::ROLES, $record?->player_role)),
                    Select::make('batting_style')->label('Bats')->native(false)
                        ->options(fn (?User $record): array => self::keep(self::BATTING, $record?->batting_style)),
                    Select::make('bowling_style')->label('Bowls')->native(false)
                        ->options(fn (?User $record): array => self::keep(self::BOWLING, $record?->bowling_style)),
                    TextInput::make('playing_style')->label('Playing style')->maxLength(60),
                ]),

            Section::make('Badges')
                ->columns(2)
                ->schema([
                    Toggle::make('is_verified')->label('Blue tick')
                        ->helperText('Shows beside their name everywhere in the app. Nobody can give it to themselves.'),
                    Toggle::make('is_organizer')->label('Can organise tournaments')
                        ->helperText('Lets them create and run tournaments in the app.'),
                ]),

            Section::make('Worked out from matches')
                ->description('These follow from the games they play, so they are not edited here. To correct XP, use Player → Adjust XP on their page.')
                ->collapsed()
                ->schema([Text::make(fn (?User $record): HtmlString => self::figures($record))]),

            Section::make('Access')
                ->description('Leave as "App user" for players. Console roles can only be given by an administrator.')
                ->collapsed()
                ->schema([
                    Select::make('role')
                        ->label('Role')
                        ->options(fn (?User $record): array => UserForm::roleOptions($record))
                        ->rule(fn (?User $record) => \Illuminate\Validation\Rule::in(array_keys(UserForm::roleOptions($record))))
                        ->disabled(fn (?User $record): bool => UserForm::roleIsLocked($record))
                        ->dehydrated(fn (?User $record): bool => ! UserForm::roleIsLocked($record))
                        ->native(false),
                ]),
        ]);
    }

    /**
     * The app's list, plus the record's current value when it's something else.
     *
     * @param  list<string>  $list
     * @return array<string,string>
     */
    private static function keep(array $list, ?string $current): array
    {
        $opts = array_combine($list, $list);
        if (filled($current) && ! isset($opts[$current])) {
            $opts[$current] = $current.' (current)';
        }

        return $opts;
    }

    private static function figures(?User $u): HtmlString
    {
        if ($u === null) {
            return new HtmlString('');
        }
        $rows = [
            'Ranked XP' => number_format((int) $u->ranked_xp),
            'Casual XP' => number_format((int) $u->casual_xp),
            'Trust score' => (string) (int) $u->trust_score,
            'Matches' => number_format((int) $u->career_matches),
            'Runs' => number_format((int) $u->career_runs),
            'Wickets' => number_format((int) $u->career_wickets),
        ];
        $html = '<dl style="display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:10px 24px;margin:0">';
        foreach ($rows as $k => $v) {
            $html .= '<div><dt style="font-size:12px;color:#64748b">'.e($k).'</dt>'
                .'<dd style="margin:0;font-size:15px;font-weight:600;font-variant-numeric:tabular-nums">'.e($v).'</dd></div>';
        }

        return new HtmlString($html.'</dl>');
    }
}
