<?php

declare(strict_types=1);

namespace App\Filament\Resources\AppUsers;

use App\Filament\Concerns\ScopesToOrganization;
use App\Filament\Resources\AppUsers\Actions\UserActions;
use App\Filament\Resources\AppUsers\Pages\EditAppUser;
use App\Filament\Resources\AppUsers\Pages\ListAppUsers;
use App\Filament\Resources\AppUsers\Pages\ViewAppUser;
use App\Filament\Resources\AppUsers\RelationManagers\ActivityTimelineRelationManager;
use App\Filament\Resources\AppUsers\RelationManagers\BookingsRelationManager;
use App\Filament\Resources\AppUsers\RelationManagers\DevicesRelationManager;
use App\Filament\Resources\AppUsers\RelationManagers\GameHubActivityRelationManager;
use App\Filament\Resources\AppUsers\RelationManagers\PaymentsRelationManager;
use App\Filament\Resources\AppUsers\RelationManagers\RewardGrantsRelationManager;
use App\Filament\Resources\AppUsers\RelationManagers\SupportThreadsRelationManager;
use App\Filament\Resources\AppUsers\RelationManagers\UserNotesRelationManager;
use App\Filament\Resources\AppUsers\Schemas\UserInfolist;
use App\Filament\Resources\Users\Tables\UsersTable;
use App\Models\User;
use BackedEnum;
use Filament\Resources\Resource;
use Filament\Schemas\Schema;
use Filament\Tables\Table;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Database\Eloquent\Model;

/**
 * App end-users — the people who use the Haraan app/site (players, ticket
 * buyers). Split out from the internal Staff list so operators manage the two
 * populations separately. Read-and-manage only: users self-register, so there's
 * no admin create; edit is for status/support, delete is super-admin only.
 */
class AppUserResource extends Resource
{
    // Filament 4.12+: page access follows this resource's own can*() rules (see the trait).
    use \App\Filament\Concerns\ResourceRulesDecidePageAccess;

    // Layer the "regular user" role filter on top of org scoping.
    use ScopesToOrganization {
        getEloquentQuery as protected scopedOrgQuery;
    }

    /**
     * Roles that are NOT app users: internal staff, partners (and their desk staff), and HR
     * employees — each has its own list. EMPLOYEE was missing, so the workforce showed up
     * here as players.
     */
    public const NON_USER_ROLES = ['ADMIN', 'COADMIN', 'OPS', 'FINANCE', 'MARKETING', 'PARTNER', 'EMPLOYEE'];

    protected static ?string $model = User::class;

    protected static string|BackedEnum|null $navigationIcon = 'heroicon-o-users';

    protected static string|\UnitEnum|null $navigationGroup = 'People';

    protected static ?int $navigationSort = 1;

    protected static ?string $navigationLabel = 'Users';

    protected static ?string $modelLabel = 'user';

    protected static ?string $recordTitleAttribute = 'name';

    /** Everyone who isn't internal staff or a partner — treats a null role as a user. */
    public static function getEloquentQuery(): Builder
    {
        // SQL `NOT IN` is never true for NULL, so a user with no role vanished from every list.
        return static::scopedOrgQuery()
            ->where(fn (Builder $q): Builder => $q->whereNull('role')->orWhereNotIn('role', self::NON_USER_ROLES));
    }

    /** Super-admins and Operations manage the people lists. */
    private static function canManagePeople(): bool
    {
        $user = auth()->user();

        return $user !== null && ($user->isSuperAdmin() || $user->hasRoleEither(['OPS']));
    }

    public static function canAccess(): bool
    {
        return static::canManagePeople();
    }

    public static function canViewAny(): bool
    {
        return static::canManagePeople();
    }

    public static function canCreate(): bool
    {
        return false; // app users self-register
    }

    public static function canView(Model $record): bool
    {
        return static::canManagePeople();
    }

    public static function canEdit(Model $record): bool
    {
        return static::canManagePeople();
    }

    /** Deleting a real user account is destructive — super-admins only. */
    public static function canDelete(Model $record): bool
    {
        return auth()->user()?->isSuperAdmin() ?? false;
    }

    public static function getGloballySearchableAttributes(): array
    {
        return ['name', 'email', 'phone', 'district'];
    }

    public static function form(Schema $schema): Schema
    {
        return \App\Filament\Resources\AppUsers\Schemas\AppUserForm::configure($schema);
    }

    public static function infolist(Schema $schema): Schema
    {
        return UserInfolist::configure($schema);
    }

    public static function table(Table $table): Table
    {
        // The shared people table, with the app-user controls on top: a ⋯ menu on each row
        // and a bulk bar when rows are ticked. Staff keep the plain table.
        $table = UsersTable::configure($table);
        // Every row here is an app user, so a "User" role pill on each one says nothing.
        $table->getColumn('role')?->hidden();

        return $table
            ->recordActions([
                \Filament\Actions\ViewAction::make()->label('Open')->color('gray'),
                \Filament\Actions\ActionGroup::make([
                    \Filament\Actions\ActionGroup::make([
                        UserActions::message(),
                        UserActions::whatsapp(),
                    ])->dropdown(false),
                    \Filament\Actions\ActionGroup::make([
                        UserActions::toggleVerified(),
                        UserActions::adjustXp(),
                        UserActions::limitFeed(),
                    ])->dropdown(false),
                    \Filament\Actions\ActionGroup::make([
                        UserActions::signOut(),
                        UserActions::suspend(),
                        UserActions::reactivate(),
                        \Filament\Actions\EditAction::make()->label('Edit details'),
                    ])->dropdown(false),
                ])->tooltip('More')->color('gray'),
            ])
            ->toolbarActions([
                \Filament\Actions\BulkActionGroup::make(UserActions::bulk())->label('With selected'),
            ]);
    }

    public static function getRelations(): array
    {
        return [
            BookingsRelationManager::class,
            PaymentsRelationManager::class,
            GameHubActivityRelationManager::class,
            UserNotesRelationManager::class,
            SupportThreadsRelationManager::class,
            RewardGrantsRelationManager::class,
            ActivityTimelineRelationManager::class,
            \App\Filament\Resources\AppUsers\RelationManagers\SignedInDevicesRelationManager::class,
            DevicesRelationManager::class,
        ];
    }

    public static function getPages(): array
    {
        return [
            'index' => ListAppUsers::route('/'),
            'view' => ViewAppUser::route('/{record}'),
            'edit' => EditAppUser::route('/{record}/edit'),
        ];
    }
}
