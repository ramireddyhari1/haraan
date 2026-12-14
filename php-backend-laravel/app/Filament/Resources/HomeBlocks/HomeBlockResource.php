<?php

declare(strict_types=1);

namespace App\Filament\Resources\HomeBlocks;

use App\Filament\Forms\OrganizationSelect;
use App\Filament\Resources\HomeBlocks\Pages\CreateHomeBlock;
use App\Filament\Resources\HomeBlocks\Pages\EditHomeBlock;
use App\Filament\Resources\HomeBlocks\Pages\ListHomeBlocks;
use App\Models\FeatureFlag;
use App\Models\HomeBlock;
use BackedEnum;
use Filament\Forms\Components\DateTimePicker;
use Filament\Forms\Components\ColorPicker;
use Filament\Forms\Components\FileUpload;
use Filament\Forms\Components\KeyValue;
use Filament\Forms\Components\Repeater;
use Filament\Forms\Components\Select;
use Filament\Forms\Components\TextInput;
use Filament\Resources\Resource;
use Filament\Schemas\Schema;
use Filament\Tables\Columns\IconColumn;
use Filament\Tables\Columns\TextColumn;
use Filament\Tables\Columns\ToggleColumn;
use Filament\Tables\Table;

class HomeBlockResource extends Resource
{
    protected static ?string $model = HomeBlock::class;

    protected static string|BackedEnum|null $navigationIcon = 'heroicon-o-rectangle-stack';

    // Grouped with Login Posters under the top-level "App Content" section — both control
    // what the app renders. Moved out of the Marketing cluster.
    protected static string|\UnitEnum|null $navigationGroup = 'App Content';

    protected static ?int $navigationSort = 2;

    protected static ?string $recordTitleAttribute = 'title';

    protected static ?string $navigationLabel = 'Home layout';

    public static function canAccess(): bool
    {
        return auth()->user()?->canManage('marketing') ?? false;
    }

    public static function form(Schema $schema): Schema
    {
        return $schema->components([
            Select::make('type')
                ->options(HomeBlock::TYPES)
                ->required()
                ->native(false)
                ->live()
                ->helperText('Which widget the app renders for this block.'),
            TextInput::make('title')
                ->helperText('Optional section header shown in the app.'),
            KeyValue::make('config')
                ->keyLabel('Param')->valueLabel('Value')
                ->helperText('Type-specific params, e.g. section=for_you, placement=home.')
                ->visible(fn ($get): bool => ! in_array($get('type'), HomeBlock::TILE_TYPES, true))
                ->columnSpanFull(),
            // Tile panel / promo cards: everything the player sees is edited here.
            ColorPicker::make('config.color')
                ->label('Panel colour')
                ->helperText('Tile panel background. Empty = Pulse green.')
                ->visible(fn ($get): bool => $get('type') === 'tile_group'),
            FileUpload::make('config.hero_image')
                ->label('Panel photo')
                ->image()->directory('home-blocks')
                ->helperText('Big photo in the panel\'s first square. Empty = a drawn line illustration.')
                ->visible(fn ($get): bool => $get('type') === 'tile_group'),
            TextInput::make('config.hero_text')
                ->label('Text on the panel photo')
                ->maxLength(40)
                ->visible(fn ($get): bool => $get('type') === 'tile_group'),
            Repeater::make('config.items')
                ->label(fn ($get): string => $get('type') === 'tile_group' ? 'Tiles (first three show)' : 'Cards')
                ->schema([
                    TextInput::make('title')->required()->maxLength(60),
                    TextInput::make('subtitle')->label('Line under the title')->maxLength(80),
                    TextInput::make('cta')->label('Button text')->maxLength(30)
                        ->helperText('Cards only: the strip along the bottom.'),
                    FileUpload::make('image')->image()->directory('home-blocks')
                        ->helperText('Cards only. Empty = a drawn line illustration.'),
                    Select::make('action')->label('Opens')->options(HomeBlock::TILE_ACTIONS)->required()->native(false)->live(),
                    TextInput::make('url')->label('Link')->url()
                        ->visible(fn ($get): bool => $get('action') === 'url')
                        ->required(fn ($get): bool => $get('action') === 'url'),
                ])
                ->columns(2)
                ->reorderable()
                ->collapsible()
                ->itemLabel(fn (array $state): ?string => $state['title'] ?? null)
                ->visible(fn ($get): bool => in_array($get('type'), HomeBlock::TILE_TYPES, true))
                ->columnSpanFull(),
            Select::make('feature_flag_key')
                ->label('Gate behind feature flag')
                ->options(fn (): array => FeatureFlag::orderBy('key')->pluck('key', 'key')->all())
                ->searchable()
                ->placeholder('Always show')
                ->helperText('If set, the block only appears when this flag is on for the viewer.'),
            Select::make('organization_ids')
                ->label('Target organizations')
                ->multiple()
                ->options(fn (): array => OrganizationSelect::options())
                ->searchable()
                ->helperText('Leave empty for all districts.'),
            // India time in, UTC stored — HomeBlock's schedule scope compares with now().
            DateTimePicker::make('starts_at')->timezone(\App\Support\BusinessClock::zone())->seconds(false)->helperText('Optional — when the block appears (India time).'),
            DateTimePicker::make('ends_at')->timezone(\App\Support\BusinessClock::zone())->seconds(false)->helperText('Optional — when the block disappears (India time).'),
        ]);
    }

    public static function table(Table $table): Table
    {
        return $table
            ->reorderable('sort_order')
            ->defaultSort('sort_order')
            ->columns([
                TextColumn::make('type')
                    ->badge()
                    ->formatStateUsing(fn (string $state): string => HomeBlock::TYPES[$state] ?? $state),
                TextColumn::make('title')->placeholder('—'),
                ToggleColumn::make('is_active'),
                TextColumn::make('feature_flag_key')->label('Flag')->placeholder('—'),
                IconColumn::make('organization_ids')
                    ->label('Targeted')
                    ->state(fn (HomeBlock $r): bool => ! empty($r->organization_ids))
                    ->boolean(),
                TextColumn::make('starts_at')->dateTime(null, \App\Support\BusinessClock::zone())->placeholder('—')->toggleable(),
                TextColumn::make('ends_at')->dateTime(null, \App\Support\BusinessClock::zone())->placeholder('—')->toggleable(),
            ]);
    }

    public static function getPages(): array
    {
        return [
            'index' => ListHomeBlocks::route('/'),
            'create' => CreateHomeBlock::route('/create'),
            'edit' => EditHomeBlock::route('/{record}/edit'),
        ];
    }
}
