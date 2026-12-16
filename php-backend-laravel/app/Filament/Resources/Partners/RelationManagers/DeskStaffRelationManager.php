<?php

declare(strict_types=1);

namespace App\Filament\Resources\Partners\RelationManagers;

use App\Filament\Resources\AppUsers\Actions\UserActions;
use App\Models\User;
use Filament\Actions\ActionGroup;
use Filament\Resources\RelationManagers\RelationManager;
use Filament\Tables\Columns\TextColumn;
use Filament\Tables\Table;
use Illuminate\Database\Eloquent\Model;

/** The desk-staff logins under a partner, with sign-out and suspend on each. */
class DeskStaffRelationManager extends RelationManager
{
    protected static string $relationship = 'deskStaff';

    protected static ?string $title = 'Desk staff';

    public static function canViewForRecord(Model $ownerRecord, string $pageClass): bool
    {
        return $ownerRecord instanceof User && $ownerRecord->parent_partner_id === null;
    }

    public function table(Table $table): Table
    {
        return $table
            ->recordTitleAttribute('name')
            ->columns([
                TextColumn::make('name')->weight('semibold')
                    ->description(fn (User $r): ?string => $r->phone ?: (\App\Support\ContactPrefill::isRealEmail($r->email) ? $r->email : null)),
                TextColumn::make('last_seen_at')->label('Last opened')->since()->placeholder('Never'),
                TextColumn::make('status')->label('Account')
                    ->formatStateUsing(fn (?string $state): string => $state && strtoupper($state) !== 'ACTIVE' ? ucfirst(strtolower($state)) : 'Active')
                    ->color(fn (?string $state): ?string => $state && strtoupper($state) !== 'ACTIVE' ? 'danger' : null),
                TextColumn::make('created_at')->label('Added')->date('j M Y'),
            ])
            ->emptyStateHeading('No desk staff')
            ->emptyStateDescription('The partner adds desk staff from their own app.')
            ->recordActions([
                ActionGroup::make([
                    UserActions::signOut(),
                    UserActions::suspend(),
                    UserActions::reactivate(),
                ])->tooltip('More')->color('gray'),
            ]);
    }
}
