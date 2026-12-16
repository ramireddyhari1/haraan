<?php

namespace App\Filament\Resources\Users\Tables;

use App\Filament\Support\AvatarColumn;
use App\Models\User;
use App\Support\ContactPrefill;
use Filament\Actions\EditAction;
use Filament\Actions\ViewAction;
use Filament\Tables\Columns\TextColumn;
use Filament\Tables\Columns\ToggleColumn;
use Filament\Tables\Filters\SelectFilter;
use Filament\Tables\Table;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Support\Carbon;

/**
 * The people list, rebuilt for operators rather than as a raw column dump. A tight
 * default set (who they are, whether they're active, where, their role) with the
 * player-stat detail tucked behind the column toggle, plus filters that make the
 * activity data actionable — find everyone online now, or everyone who has lapsed.
 */
class UsersTable
{
    public static function configure(Table $table): Table
    {
        return $table
            ->defaultSort('created_at', 'desc')
            ->columns([
                AvatarColumn::make(
                    'avatar',
                    nameFor: fn (User $r): string => (string) ($r->name ?: 'Unnamed'),
                    avatarFor: fn (User $r): ?string => $r->avatar,
                ),
                TextColumn::make('name')
                    ->weight('bold')
                    // Show a REAL contact line: the placeholder `<phone>@whatsapp.local`
                    // address that phone-signup users carry isn't shown — their phone is.
                    ->description(fn (User $r): ?string => self::contactLine($r))
                    ->placeholder('Unnamed')
                    ->searchable(['name', 'email', 'phone']),

                TextColumn::make('presence')
                    ->label('Activity')
                    ->state(fn (User $r): string => self::presenceLabel($r->last_seen_at))
                    ->color(fn (User $r): string => self::presenceColor($r->last_seen_at)),

                TextColumn::make('last_seen_at')
                    ->label('Last seen')
                    ->since()
                    ->placeholder('Never')
                    ->sortable()
                    ->tooltip(fn (User $r): ?string => $r->last_seen_at?->format('d M Y, H:i')),

                TextColumn::make('district')
                    ->placeholder('—')
                    ->searchable()
                    ->sortable(),

                TextColumn::make('role')
                    ->badge()
                    ->formatStateUsing(fn (?string $state): string => $state ? ucfirst(strtolower($state)) : '—')
                    // Roles are a privilege, not an alarm — a calm scale, no red. Red
                    // stays reserved for genuinely bad account states (below).
                    ->color(fn (?string $state): string => match (strtolower((string) $state)) {
                        'admin', 'coadmin' => 'info',
                        'partner' => 'warning',
                        default => 'gray',
                    }),

                // Plain words, red only when the account is blocked — a green "Active" pill on
                // every row is noise. A timed suspension says when it ends.
                TextColumn::make('status')
                    ->label('Account')
                    ->formatStateUsing(fn (?string $state, User $r): string => match (strtoupper((string) $state)) {
                        '', 'ACTIVE' => 'Active',
                        'SUSPENDED' => 'Suspended'.($r->suspended_until ? ' · until '.$r->suspended_until->format('j M') : ''),
                        'BANNED' => 'Banned',
                        'DELETED' => $r->merged_into_id ? 'Merged' : 'Erased',
                        default => ucfirst(strtolower((string) $state)),
                    })
                    ->color(fn (?string $state): ?string => in_array(strtoupper((string) $state), ['SUSPENDED', 'BANNED', 'BLOCKED'], true) ? 'danger'
                        : (strtoupper((string) $state) === 'DELETED' ? 'gray' : null))
                    ->weight(fn (?string $state): ?string => in_array(strtoupper((string) $state), ['SUSPENDED', 'BANNED'], true) ? 'semibold' : null),

                TextColumn::make('created_at')
                    ->label('Joined')
                    ->date('d M Y')
                    ->sortable(),

                // --- Detail, hidden by default (toggle on when needed) ---
                TextColumn::make('phone')
                    ->searchable()
                    ->toggleable(isToggledHiddenByDefault: true),
                TextColumn::make('state')
                    ->placeholder('—')
                    ->toggleable(isToggledHiddenByDefault: true),
                TextColumn::make('primary_sport')
                    ->label('Sport')
                    ->badge()
                    ->color('info')
                    ->placeholder('—')
                    ->toggleable(isToggledHiddenByDefault: true),
                TextColumn::make('player_id')
                    ->label('Player ID')
                    ->placeholder('—')
                    ->toggleable(isToggledHiddenByDefault: true),
                TextColumn::make('ranked_xp')
                    ->label('Ranked XP')
                    ->numeric()
                    ->sortable()
                    ->toggleable(isToggledHiddenByDefault: true),
                TextColumn::make('trust_score')
                    ->numeric()
                    ->sortable()
                    ->toggleable(isToggledHiddenByDefault: true),
                TextColumn::make('lifetime_spend')
                    ->label('Lifetime spend')
                    ->money('INR')
                    ->sortable()
                    ->toggleable(isToggledHiddenByDefault: true),
                TextColumn::make('bookings_count')
                    ->label('Bookings placed')
                    ->numeric()
                    ->sortable()
                    ->toggleable(isToggledHiddenByDefault: true),
                // The blue tick, grantable straight from the list — verifying someone is a
                // one-flip decision an operator makes while looking at the row, not a
                // reason to open an edit form. Visible by default so it can be audited at
                // a glance ("who did we verify?").
                ToggleColumn::make('is_verified')
                    ->label('Verified')
                    ->sortable(),
            ])
            ->filters([
                SelectFilter::make('cohort')
                    ->label('Group')
                    ->options([
                        'vip_spenders'     => 'Spent ₹5,000 or more',
                        'frequent_bookers' => '5 or more bookings',
                        'gamehub_athletes' => 'Regular players (3+ matches or 500+ XP)',
                        'subscribers'      => 'Members (paid or given)',
                        'verified'         => 'Blue tick',
                        'at_risk'          => 'Booked before, gone 30+ days',
                        'reported'         => 'Reported by other players',
                        'open_reports'     => 'Open reports about them',
                        'flagged_risk'     => 'Low trust (under 70) or blocked',
                        'new_signups'      => 'Joined in the last 7 days',
                    ])
                    ->query(function (Builder $query, array $data): Builder {
                        return match ($data['value'] ?? null) {
                            'vip_spenders'     => $query->where('lifetime_spend', '>=', 5000),
                            'frequent_bookers' => $query->where('bookings_count', '>=', 5),
                            'gamehub_athletes' => $query->where(fn (Builder $sub) => $sub->where('matches_played_count', '>=', 3)->orWhere('ranked_xp', '>=', 500)),
                            'subscribers'      => $query->whereHas('memberSubscriptions', fn (Builder $sub) => $sub->whereIn('status', ['active', 'authenticated'])),
                            'verified'         => $query->where('is_verified', true),
                            'at_risk'          => $query->where('bookings_count', '>', 0)->where(fn (Builder $sub) => $sub->whereNull('last_seen_at')->orWhere('last_seen_at', '<', now()->subDays(30))),
                            'reported'         => $query->whereHas('receivedPlayerReports'),
                            'open_reports'     => $query->whereHas('receivedPlayerReports', fn (Builder $sub) => $sub->where('status', 'open')),
                            'flagged_risk'     => $query->where(fn (Builder $sub) => $sub->where('trust_score', '<', 70)->orWhereIn('status', ['SUSPENDED', 'BANNED'])),
                            'new_signups'      => $query->where('created_at', '>=', now()->subDays(7)),
                            default            => $query,
                        };
                    }),

                // Drill-in for the "New this week" KPI tile above the table.
                SelectFilter::make('joined')
                    ->label('Joined')
                    ->options([
                        'today' => 'Today',
                        'week'  => 'This week',
                        'month' => 'This month',
                    ])
                    ->query(function (Builder $query, array $data): Builder {
                        $now = now();

                        return match ($data['value'] ?? null) {
                            'today' => $query->where('created_at', '>=', $now->copy()->startOfDay()),
                            'week'  => $query->where('created_at', '>=', $now->copy()->subDays(6)->startOfDay()),
                            'month' => $query->where('created_at', '>=', $now->copy()->subDays(29)->startOfDay()),
                            default => $query,
                        };
                    }),

                SelectFilter::make('status')
                    ->label('Status')
                    ->options([
                        'ACTIVE'    => 'Active',
                        'SUSPENDED' => 'Suspended',
                        'BANNED'    => 'Banned',
                    ])
                    ->query(fn (Builder $query, array $data): Builder => filled($data['value'] ?? null)
                        ? $query->where('status', strtoupper($data['value']))
                        : $query),

                SelectFilter::make('activity')
                    ->label('Activity')
                    ->options([
                        'online'   => 'Online now (5 min)',
                        'today'    => 'Active today',
                        'week'     => 'Active this week',
                        'lapsed14' => 'Lapsed · 14+ days',
                        'lapsed30' => 'Lapsed · 30+ days',
                        'never'    => 'Never active',
                    ])
                    ->query(function (Builder $query, array $data): Builder {
                        $now = now();

                        return match ($data['value'] ?? null) {
                            'online'   => $query->where('last_seen_at', '>=', $now->copy()->subMinutes(5)),
                            'today'    => $query->where('last_seen_at', '>=', $now->copy()->subDay()),
                            'week'     => $query->where('last_seen_at', '>=', $now->copy()->subDays(7)),
                            'lapsed14' => $query->whereNotNull('last_seen_at')->where('last_seen_at', '<', $now->copy()->subDays(14)),
                            'lapsed30' => $query->whereNotNull('last_seen_at')->where('last_seen_at', '<', $now->copy()->subDays(30)),
                            'never'    => $query->whereNull('last_seen_at'),
                            default    => $query,
                        };
                    }),

                SelectFilter::make('role')
                    ->options([
                        'USER'    => 'User',
                        'PARTNER' => 'Partner',
                        'COADMIN' => 'Co-admin',
                        'ADMIN'   => 'Admin',
                    ])
                    ->query(fn (Builder $query, array $data): Builder => filled($data['value'] ?? null)
                        ? $query->where('role', strtoupper($data['value']))
                        : $query),
            ])
            ->recordActions([
                ViewAction::make(),
                EditAction::make(),
            ]);
            // No bulk delete, deliberately. `bookings.user_id` cascades on delete (and
            // fourteen other tables cascade off `users`), so a bulk delete here would
            // silently destroy the financial records of everyone selected. Removing an
            // account goes through AccountEraser, one person at a time, with a reason —
            // see EditAppUser::getHeaderActions().
    }

    /**
     * A clean contact sub-line for the name cell: the real email when there is
     * one, otherwise the phone. Never the `<phone>@whatsapp.local` placeholder.
     */
    private static function contactLine(User $r): ?string
    {
        if (ContactPrefill::isRealEmail($r->email)) {
            return $r->email;
        }

        $phone = trim((string) $r->phone);

        return $phone !== '' ? $phone : null;
    }

    private static function presenceLabel(?Carbon $seen): string
    {
        // Never seen is not "Away": they have never opened the app.
        if ($seen === null) {
            return 'Never opened';
        }
        if ($seen->gt(now()->subMinutes(5))) {
            return 'Online';
        }
        if ($seen->gt(now()->subDay())) {
            return 'Today';
        }
        if ($seen->gt(now()->subDays(7))) {
            return 'This week';
        }

        return 'Away';
    }

    private static function presenceColor(?Carbon $seen): string
    {
        // Only "online" earns a colour; the rest read as plain grey text.
        return self::presenceLabel($seen) === 'Online' ? 'success' : 'gray';
    }
}
