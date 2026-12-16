<?php

declare(strict_types=1);

namespace App\Filament\Resources\AppUsers\Schemas;

use App\Http\Resources\UserAdminResource;
use App\Models\User;
use App\Support\ContactPrefill;
use Filament\Infolists\Components\TextEntry;
use Filament\Schemas\Components\Section;
use Filament\Schemas\Schema;

class UserInfolist
{
    public static function configure(Schema $schema): Schema
    {
        return $schema->components([
            Section::make('Pinned note')
                ->columnSpanFull()
                ->icon('heroicon-o-bookmark')
                ->visible(fn (User $record): bool => $record->userNotes()->pinned()->exists())
                ->schema([
                    TextEntry::make('pinned_notes')
                        ->hiddenLabel()
                        ->state(fn (User $record): string => $record->userNotes()->pinned()->with('author')->latest('created_at')->get()
                            ->map(fn ($n) => ($n->title ? "{$n->title}: " : '').$n->content.' — '.($n->author?->name ?? 'Staff').', '.$n->created_at->format('j M'))
                            ->implode("\n"))
                        ->wrap(),
                ]),

            Section::make('Pictures')
                ->columnSpanFull()
                ->description('The AI avatar shows first on their profile; swiping shows the profile photo. Click to open full size.')
                ->visible(fn (User $record): bool => filled($record->player_id) || filled($record->player_avatar) || filled($record->avatar))
                ->schema([
                    \Filament\Schemas\Components\Text::make(fn (User $record) => PlayerPictures::html($record)),
                ]),

            Section::make('Details')
                ->columnSpanFull()
                ->columns(['default' => 1, 'sm' => 2, 'lg' => 4])
                ->schema([
                    TextEntry::make('player_id')
                        ->label('Player ID')
                        ->copyable()
                        ->fontFamily('mono')
                        ->formatStateUsing(fn (?string $state, User $record): string => $state ?: User::memberId($record->id)),

                    TextEntry::make('username')
                        ->label('Username')
                        ->formatStateUsing(fn (?string $state): string => $state ? "@{$state}" : '—')
                        ->placeholder('—'),

                    TextEntry::make('phone')
                        ->label('Phone')
                        ->state(function (User $record): string {
                            if (blank($record->phone)) {
                                return '—';
                            }

                            return self::canViewPii($record)
                                ? (string) $record->phone
                                : (UserAdminResource::maskPhone($record->phone) ?? '—');
                        })
                        ->copyable(fn (User $record): bool => self::canViewPii($record) && filled($record->phone)),

                    TextEntry::make('email')
                        ->label('Email')
                        ->state(function (User $record): string {
                            if (! ContactPrefill::isRealEmail($record->email)) {
                                return 'None — signed up by phone';
                            }

                            return self::canViewPii($record)
                                ? (string) $record->email
                                : (UserAdminResource::maskEmail($record->email) ?? '—');
                        })
                        ->copyable(fn (User $record): bool => self::canViewPii($record) && ContactPrefill::isRealEmail($record->email)),

                    TextEntry::make('account_state')
                        ->label('Account')
                        ->state(function (User $record): string {
                            $status = strtoupper((string) $record->status);
                            if ($record->isAccountActive()) {
                                return 'Active';
                            }
                            if ($status === 'DELETED') {
                                return $record->merged_into_id ? 'Merged into #'.$record->merged_into_id : 'Erased';
                            }

                            return ($status === 'BANNED' ? 'Banned' : 'Suspended')
                                .($record->suspended_until ? ' until '.$record->suspended_until->format('j M Y') : '');
                        })
                        ->color(fn (User $record): ?string => $record->isAccountActive() ? null : 'danger'),

                    TextEntry::make('blue_tick')
                        ->label('Blue tick')
                        ->state(fn (User $record): string => $record->is_verified
                            ? 'Yes'.($record->verified_at ? ', since '.$record->verified_at->format('j M Y') : '')
                            : 'No'),

                    TextEntry::make('location')
                        ->label('Lives in')
                        ->state(fn (User $record): string => implode(', ', array_filter([$record->district, $record->state])) ?: '—'),

                    TextEntry::make('born')
                        ->label('Born')
                        ->state(function (User $record): string {
                            $dob = null;
                            if ($record->date_of_birth) {
                                $dob = self::canViewPii($record)
                                    ? $record->date_of_birth->format('j M Y')
                                    : UserAdminResource::maskDate($record->date_of_birth);
                            }

                            return implode(' · ', array_filter([$dob, $record->age ? "{$record->age} yrs" : null, $record->gender])) ?: '—';
                        }),

                    TextEntry::make('created_at')
                        ->label('Joined')
                        ->date('j M Y'),

                    TextEntry::make('last_seen_at')
                        ->label('Last opened the app')
                        ->state(fn (User $record): string => $record->last_seen_at
                            ? $record->last_seen_at->diffForHumans().' · '.$record->last_seen_at->format('j M, g:i A')
                            : 'Never'),

                    TextEntry::make('sign_in')
                        ->label('Sign-in')
                        ->state(fn (User $record): string => implode(' · ', array_filter([
                            $record->deviceTokens()->count().' '.str('phone')->plural($record->deviceTokens()->count()).' with notifications on',
                            ! empty($record->app_authentication_secret) ? 'two-step on' : null,
                        ]))),

                    TextEntry::make('role')
                        ->label('Role')
                        ->visible(fn (User $record): bool => ! in_array(strtoupper((string) $record->role), ['', 'USER'], true))
                        ->formatStateUsing(fn (?string $state): string => ucfirst(strtolower((string) $state))),
                ]),

            Section::make('As a player')
                ->columnSpanFull()
                ->visible(fn (User $record): bool => filled($record->player_id))
                ->columns(['default' => 1, 'sm' => 2, 'lg' => 4])
                ->schema([
                    TextEntry::make('primary_sport')->label('Main sport')->placeholder('—'),

                    TextEntry::make('cricket_style')
                        ->label('Plays as')
                        ->state(fn (User $record): string => implode(' · ', array_filter([$record->player_role, $record->batting_style ? $record->batting_style.' bat' : null, $record->bowling_style])) ?: '—'),

                    TextEntry::make('ranks')
                        ->label('Rank')
                        ->visible(fn (User $record): bool => (bool) ($record->rank_district || $record->rank_state || $record->rank_country))
                        ->state(fn (User $record): string => implode(' · ', array_filter([
                            $record->rank_district ? '#'.$record->rank_district.' in '.($record->district ?: 'district') : null,
                            $record->rank_state ? '#'.$record->rank_state.' in '.($record->state ?: 'state') : null,
                            $record->rank_country ? '#'.$record->rank_country.' in India' : null,
                        ]))),

                    TextEntry::make('career')
                        ->label('Cricket career')
                        ->visible(fn (User $record): bool => (int) $record->career_matches > 0)
                        ->state(fn (User $record): string => number_format((int) $record->career_matches).' matches · '
                            .number_format((int) $record->career_runs).' runs · '
                            .number_format((int) $record->career_wickets).'/'.number_format((int) $record->career_runs_conceded)
                            .' in '.($record->career_overs_bowled ?: '0.0').' ov'),
                ]),
        ]);
    }

    public static function canViewPii(User $target): bool
    {
        $operator = auth()->user();

        return $operator !== null && (
            $operator->isSuperAdmin()
            || (method_exists($operator, 'can') && $operator->can('users.pii.view'))
            || (int) $operator->id === (int) $target->id
        );
    }
}
