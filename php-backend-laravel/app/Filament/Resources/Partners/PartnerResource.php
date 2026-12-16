<?php

namespace App\Filament\Resources\Partners;

use App\Filament\Resources\Partners\Pages\CreatePartner;
use App\Filament\Resources\Partners\Pages\EditPartner;
use App\Filament\Resources\Partners\Pages\ListPartners;
use App\Filament\Resources\Partners\Pages\ViewPartner;
use App\Filament\Resources\Partners\RelationManagers\EventsRelationManager;
use App\Filament\Resources\Partners\RelationManagers\VenuesRelationManager;
use App\Filament\Resources\Users\UserResource;
use App\Filament\Support\AvatarColumn;
use App\Models\PartnerManager;
use App\Models\User;
use App\Support\ContactPrefill;
use App\Support\PartnerAccountResolver;
use BackedEnum;
use Filament\Actions\EditAction;
use Filament\Actions\ViewAction;
use Filament\Forms\Components\FileUpload;
use Filament\Forms\Components\Select;
use Filament\Forms\Components\TextInput;
use Filament\Forms\Components\Toggle;
use Filament\Infolists\Components\TextEntry;
use Filament\Resources\Resource;
use Filament\Schemas\Components\Section;
use Filament\Schemas\Components\Utilities\Get;
use Filament\Schemas\Schema;
use Filament\Tables\Columns\TextColumn;
use Filament\Tables\Filters\SelectFilter;
use Filament\Tables\Table;
use Illuminate\Database\Eloquent\Builder;

class PartnerResource extends Resource
{
    // Filament 4.12+: page access follows this resource's own can*() rules (see the trait).
    use \App\Filament\Concerns\ResourceRulesDecidePageAccess;

    protected static ?string $model = User::class;

    protected static string|BackedEnum|null $navigationIcon = 'heroicon-o-building-storefront';

    protected static string|\UnitEnum|null $navigationGroup = 'People';

    protected static ?int $navigationSort = 2;

    protected static ?string $modelLabel = 'partner';

    protected static ?string $recordTitleAttribute = 'name';

    /**
     * This resource is entirely super-admin-only. Gate every ability on isSuperAdmin so
     * edit/create/delete don't fall through to the granular UserPolicy (Shield's
     * Update:User etc.), which a legacy-role super-admin doesn't hold → 403.
     */
    private static function allowed(): bool
    {
        return auth()->user()?->isSuperAdmin() ?? false;
    }

    public static function canAccess(): bool
    {
        return static::allowed();
    }

    public static function canViewAny(): bool
    {
        return static::allowed();
    }

    public static function canCreate(): bool
    {
        return static::allowed();
    }

    public static function canView(mixed $record): bool
    {
        return static::allowed();
    }

    public static function canEdit(mixed $record): bool
    {
        return static::allowed();
    }

    /**
     * Never. `events.partner_id` cascades on delete, so deleting a partner deleted every
     * event they ran and, through it, the bookings and payments. Close the account
     * instead (Account → Suspend → Permanently), which keeps the books whole.
     */
    public static function canDelete(mixed $record): bool
    {
        return false;
    }

    public static function canDeleteAny(): bool
    {
        return false;
    }

    /** Partners are users with the PARTNER role. */
    public static function getEloquentQuery(): Builder
    {
        return parent::getEloquentQuery()->where('role', 'PARTNER');
    }

    public static function form(Schema $schema): Schema
    {
        return $schema->components([
            FileUpload::make('avatar')
                ->label('Profile picture')
                ->avatar()
                ->image()
                ->acceptedFileTypes(['image/jpeg', 'image/png', 'image/webp'])
                ->maxSize(5120)
                ->imageEditor()
                ->disk('public')
                ->directory('avatars/partners')
                ->helperText('Optional. Square photo works best.')
                ->columnSpanFull(),
            TextInput::make('name')->required(),
            // An email that already exists is usually NOT a mistake here — venue owners
            // and event hosts are typically Haraan members long before they list anything.
            // Only block what is genuinely unresolvable (an existing partner, an internal
            // staff login, or re-pointing an edit at somebody else's row); everything else
            // upgrades that member in place. See PartnerAccountResolver + CreatePartner.
            TextInput::make('email')
                ->email()
                ->required()
                ->live(onBlur: true)
                ->rule(static fn (?User $record): \Closure => static function (string $attribute, mixed $value, \Closure $fail) use ($record): void {
                    $existing = PartnerAccountResolver::findByEmail(is_string($value) ? $value : null);

                    if (! $existing || ($record && $existing->is($record))) {
                        return;
                    }

                    if ($record) {
                        // Editing: there is nothing to merge into, so this is a real clash.
                        $fail('That email already belongs to another Haraan account.');

                        return;
                    }

                    if ($reason = PartnerAccountResolver::blockReason($existing)) {
                        $fail($reason);
                    }
                })
                ->helperText(static function (?string $state, string $operation): ?string {
                    if ($operation !== 'create') {
                        return null;
                    }

                    $existing = PartnerAccountResolver::findByEmail($state);

                    if (! $existing || PartnerAccountResolver::blockReason($existing)) {
                        return null;
                    }

                    return 'Already a Haraan member (' . PartnerAccountResolver::describe($existing)
                        . '). Saving upgrades that account to a partner — their bookings and history carry over, '
                        . 'and from then on they sign in at /partner/login instead of /login.';
                }),
            TextInput::make('phone'),
            TextInput::make('password')
                ->password()
                ->revealable()
                // Editing never shows this: a silent "set their password" field is an
                // account takeover with no record. Use Account → Reset password instead.
                ->visible(fn (string $operation): bool => $operation === 'create')
                // Only a brand-new account needs a password typed here. Upgrading an
                // existing member must default to keeping the password they already
                // chose — silently replacing it would lock them out of their own account.
                ->required(static fn (string $operation, Get $get): bool => $operation === 'create'
                    && ! PartnerAccountResolver::isUpgrade((string) $get('email')))
                ->dehydrated(fn (?string $state): bool => filled($state))
                ->helperText(static function (string $operation, Get $get): string {
                    if ($operation === 'create' && PartnerAccountResolver::isUpgrade((string) $get('email'))) {
                        return 'Leave blank to keep the password this member already signs in with. '
                            . 'Typing one here replaces it.';
                    }

                    return 'Password for the partner to sign in.';
                }),
            Select::make('partner_type')
                // The single dimension: it picks the console AND the capability
                // preset. A café was uncreatable before this option existed.
                ->label('Partner type')
                ->options(\App\Support\PartnerLane::TYPE_LABELS)
                ->default('venue')
                ->helperText('Decides which console they sign in to. Sports venues and cafés both take bookings; cafés also host events.')
                ->native(false),
            // User::setStatusAttribute upper-cases on save, so stored rows read ACTIVE /
            // SUSPENDED. Loading that raw into these lower-case options made every partner
            // edit fail validation on a status the admin never touched.
            Select::make('status')
                // Only when creating. Afterwards use Account → Suspend, which asks for a
                // reason the partner is shown and can end by itself.
                ->visible(fn (string $operation): bool => $operation === 'create')
                ->options(['active' => 'Active', 'suspended' => 'Suspended'])
                ->default('active')
                ->afterStateHydrated(fn (Select $component, ?string $state) => $component->state(strtolower(trim((string) $state)) ?: 'active'))
                ->native(false),
            self::managerSection(),
        ]);
    }

    /**
     * The Haraan employee who looks after this partner. Shown as a card on top of the
     * partner's Venues screen in the app and on the web. Clearing the employee hides it.
     */
    private static function managerSection(): Section
    {
        return Section::make('Haraan manager')
            ->description('The Haraan employee this partner talks to. Shown on top of their Venues screen in the partner app and web.')
            ->icon('heroicon-o-user-circle')
            ->relationship('partnerManager')
            ->columns(['default' => 1, 'md' => 2])
            ->columnSpanFull()
            ->schema([
                Select::make('manager_id')
                    ->label('Employee')
                    ->options(fn (): array => User::query()
                        ->whereIn(\Illuminate\Support\Facades\DB::raw('upper(role)'), UserResource::STAFF_ROLES)
                        ->orderBy('name')
                        ->pluck('name', 'id')
                        ->all())
                    ->searchable()
                    ->placeholder('Nobody assigned')
                    ->helperText('Name and photo come from their staff profile. Leave empty to show plain Haraan support.'),
                TextInput::make('title')
                    ->label('Card title')
                    ->placeholder(PartnerManager::DEFAULT_TITLE)
                    ->maxLength(60),
                TextInput::make('phone')
                    ->label('Number to show')
                    ->tel()
                    ->maxLength(20)
                    ->helperText('Used for Call and WhatsApp. Leave empty to use the support WhatsApp from Branding.'),
                TextInput::make('hours')
                    ->label('Available')
                    ->placeholder('Mon–Sat · 9 AM – 8 PM')
                    ->maxLength(60),
                TextInput::make('intro')
                    ->label('Short note')
                    ->placeholder('Pricing, slots, payouts — message me anytime.')
                    ->maxLength(160)
                    ->columnSpanFull(),
                Toggle::make('show_call')->label('Show Call')->default(true),
                Toggle::make('show_whatsapp')->label('Show WhatsApp')->default(true),
                Toggle::make('show_chat')->label('Show Chat (Haraan support inbox)')->default(true),
                Toggle::make('is_visible')->label('Show the card to the partner')->default(true),
            ]);
    }

    /**
     * The identity card on the overview page. Sits below the KPI header widgets
     * (revenue / listings) and the revenue chart, both rendered by ViewPartner.
     */
    public static function infolist(Schema $schema): Schema
    {
        return $schema->components([
            Section::make('Details')
                ->columnSpanFull()
                ->columns(['default' => 1, 'sm' => 2, 'lg' => 4])
                ->schema([
                    TextEntry::make('partner_type')
                        ->label('Type')
                        ->formatStateUsing(fn (?string $state): string => \App\Support\PartnerLane::typeLabel(strtolower((string) $state))),
                    TextEntry::make('phone')->label('Phone')->copyable()->placeholder('—'),
                    TextEntry::make('email')
                        ->label('Email')
                        ->state(fn (User $record): string => ContactPrefill::isRealEmail($record->email) ? (string) $record->email : 'None')
                        ->copyable(fn (User $record): bool => ContactPrefill::isRealEmail($record->email)),
                    TextEntry::make('account_state')
                        ->label('Account')
                        ->state(function (User $record): string {
                            if ($record->isAccountActive()) {
                                return 'Active';
                            }

                            return (strtoupper((string) $record->status) === 'BANNED' ? 'Closed' : 'Suspended')
                                .($record->suspended_until ? ' until '.$record->suspended_until->format('j M Y') : '');
                        })
                        ->color(fn (User $record): ?string => $record->isAccountActive() ? null : 'danger'),
                    TextEntry::make('parentPartner.name')
                        ->label('Desk staff of')
                        ->visible(fn (User $record): bool => $record->parent_partner_id !== null),
                    TextEntry::make('partnerManager.manager.name')->label('Haraan manager')->placeholder('Nobody'),
                    TextEntry::make('payout')
                        ->label('Payout account')
                        ->visible(fn (User $record): bool => $record->parent_partner_id === null)
                        ->state(fn (User $record): string => $record->payoutAccount === null ? 'None'
                            : $record->payoutAccount->summaryLine().($record->payoutAccount->verified_at ? '' : ' · not verified')),
                    TextEntry::make('created_at')->label('Partner since')->date('j M Y'),
                    TextEntry::make('last_seen_at')
                        ->label('Last opened the console')
                        ->state(fn (User $record): string => $record->last_seen_at
                            ? $record->last_seen_at->diffForHumans().' · '.$record->last_seen_at->format('j M, g:i A')
                            : 'Never'),
                ]),
        ]);
    }

    public static function table(Table $table): Table
    {
        $settlement = app(\App\Services\PartnerSettlement::class);

        return $table
            ->modifyQueryUsing(fn (Builder $query): Builder => $query
                ->with(['parentPartner:id,name', 'payoutAccount'])
                ->withCount(['venues', 'events']))
            ->columns([
                AvatarColumn::make(
                    'avatar',
                    nameFor: fn (User $r): string => (string) ($r->name ?: 'Partner'),
                    avatarFor: fn (User $r): ?string => $r->avatar,
                ),
                TextColumn::make('name')
                    ->weight('bold')
                    ->description(fn (User $r): ?string => $r->parent_partner_id
                        ? 'Desk staff of ' . ($r->parentPartner?->name ?? 'a partner')
                        : (ContactPrefill::isRealEmail($r->email) ? $r->email : (trim((string) $r->phone) ?: null)))
                    ->searchable(['name', 'email', 'phone']),
                TextColumn::make('phone')->placeholder('—')->toggleable(isToggledHiddenByDefault: true),
                TextColumn::make('partner_type')
                    ->label('Type')
                    ->formatStateUsing(fn (?string $state): string => \App\Support\PartnerLane::typeLabel($state))
                    ->placeholder('—'),
                // What they actually run — a partner with nothing listed can't earn.
                TextColumn::make('runs')
                    ->label('Runs')
                    ->state(fn (User $r): string => $r->parent_partner_id ? '—' : (collect([
                        $r->venues_count ? $r->venues_count . ' ' . str('venue')->plural($r->venues_count) : null,
                        $r->events_count ? $r->events_count . ' ' . str('event')->plural($r->events_count) : null,
                    ])->filter()->join(' · ') ?: 'Nothing listed yet'))
                    ->color(fn (User $r): string => ! $r->parent_partner_id && ! $r->venues_count && ! $r->events_count ? 'warning' : 'gray'),
                // Balance from PartnerSettlement (the payout batch maths), and whether it can be paid.
                TextColumn::make('owed')
                    ->label('Owed')
                    ->state(fn (User $r): string => $r->parent_partner_id ? '—' : \App\Services\PartnerSettlement::inr($settlement->available($r->id)))
                    ->description(fn (User $r): ?string => match (true) {
                        (bool) $r->parent_partner_id => null,
                        $r->payoutAccount === null => 'no payout account',
                        $r->payoutAccount->verified_at === null => 'account not verified',
                        default => 'payable · ' . strtoupper((string) $r->payoutAccount->method),
                    })
                    ->alignRight(),
                TextColumn::make('partnerManager.manager.name')
                    ->label('Haraan manager')
                    ->placeholder('—')
                    ->toggleable(),
                // Status casing is mixed in the DB (ACTIVE / active): it compared to lowercase
                // only, so every active partner showed red.
                // Plain words, red only when blocked — a green pill on every row is noise.
                TextColumn::make('status')
                    ->label('Account')
                    ->formatStateUsing(fn (?string $state, User $r): string => match (strtoupper((string) $state)) {
                        '', 'ACTIVE' => 'Active',
                        'SUSPENDED' => 'Suspended'.($r->suspended_until ? ' · until '.$r->suspended_until->format('j M') : ''),
                        'BANNED' => 'Closed',
                        default => ucfirst(strtolower((string) $state)),
                    })
                    ->color(fn (?string $state): ?string => in_array(strtoupper((string) $state), ['', 'ACTIVE'], true) ? null : 'danger'),
                TextColumn::make('created_at')->label('Joined')->date('j M Y')->sortable(),
            ])
            ->defaultSort('created_at', 'desc')
            ->filters([
                // Desk staff share the PARTNER role. Owners are the default view; their team
                // is one switch away, since /control has no other list of them.
                SelectFilter::make('account')
                    ->label('Accounts')
                    ->options(['owners' => 'Partners (owners)', 'staff' => 'Desk staff'])
                    ->default('owners')
                    ->query(fn (Builder $query, array $data): Builder => match ($data['value'] ?? null) {
                        'owners' => $query->whereNull('parent_partner_id'),
                        'staff' => $query->whereNotNull('parent_partner_id'),
                        default => $query,
                    }),
                SelectFilter::make('partner_type')
                    ->options(\App\Support\PartnerLane::TYPE_LABELS),
                // Gaps that stop a partner earning or being looked after.
                SelectFilter::make('setup')
                    ->label('Needs setting up')
                    ->options([
                        'nothing_listed' => 'Nothing listed',
                        'no_payout' => 'No payout account',
                        'unverified' => 'Payout account not verified',
                        'no_manager' => 'No Haraan manager',
                    ])
                    ->query(fn (Builder $query, array $data): Builder => match ($data['value'] ?? null) {
                        'nothing_listed' => $query->whereDoesntHave('venues')->whereDoesntHave('events'),
                        'no_payout' => $query->whereDoesntHave('payoutAccount'),
                        'unverified' => $query->whereHas('payoutAccount', fn (Builder $q) => $q->whereNull('verified_at')),
                        'no_manager' => $query->whereDoesntHave('partnerManager', fn (Builder $q) => $q->whereNotNull('manager_id')),
                        default => $query,
                    }),
                SelectFilter::make('status')
                    ->options(['active' => 'Active', 'suspended' => 'Suspended', 'banned' => 'Closed'])
                    ->query(fn (Builder $query, array $data): Builder => filled($data['value'] ?? null)
                        ? $query->whereRaw('lower(status) = ?', [$data['value']])
                        : $query),
            ])
            ->recordActions([
                ViewAction::make()->label('Open')->color('gray'),
                \Filament\Actions\ActionGroup::make([
                    \Filament\Actions\ActionGroup::make([
                        Actions\PartnerActions::message(),
                        \App\Filament\Resources\AppUsers\Actions\UserActions::whatsapp(),
                    ])->dropdown(false),
                    \Filament\Actions\ActionGroup::make([
                        Actions\PartnerActions::assignManager(),
                        \App\Filament\Resources\AppUsers\Actions\UserActions::signOut(),
                    ])->dropdown(false),
                    \Filament\Actions\ActionGroup::make([
                        \App\Filament\Resources\AppUsers\Actions\UserActions::suspend(),
                        \App\Filament\Resources\AppUsers\Actions\UserActions::reactivate(),
                        EditAction::make()->label('Edit details'),
                    ])->dropdown(false),
                ])->tooltip('More')->color('gray'),
            ])
            ->toolbarActions([
                \Filament\Actions\BulkActionGroup::make(Actions\PartnerActions::bulk())->label('With selected'),
            ]);
    }

    public static function getRelations(): array
    {
        return [
            VenuesRelationManager::class,
            EventsRelationManager::class,
            RelationManagers\DeskStaffRelationManager::class,
            \App\Filament\Resources\AppUsers\RelationManagers\UserNotesRelationManager::class,
            \App\Filament\Resources\AppUsers\RelationManagers\ActivityTimelineRelationManager::class,
        ];
    }

    public static function getPages(): array
    {
        return [
            'index' => ListPartners::route('/'),
            'create' => CreatePartner::route('/create'),
            'view' => ViewPartner::route('/{record}'),
            'edit' => EditPartner::route('/{record}/edit'),
        ];
    }
}
