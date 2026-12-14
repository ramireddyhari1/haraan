<?php

declare(strict_types=1);

namespace App\Filament\Resources\Rewards;

use App\Filament\Resources\Rewards\Pages\ManageMatchTags;
use App\Models\BadgeDefinition;
use App\Models\MatchTag;
use BackedEnum;
use Filament\Actions\EditAction;
use Filament\Forms\Components\Repeater;
use Filament\Forms\Components\Select;
use Filament\Forms\Components\TextInput;
use Filament\Forms\Components\Toggle;
use Filament\Resources\Resource;
use Filament\Schemas\Schema;
use Filament\Tables\Columns\IconColumn;
use Filament\Tables\Columns\TextColumn;
use Filament\Tables\Table;

/**
 * Rewards → Match tags. The fun one-match tags ("Thirty Club!", "Net Ripper!") on a finished
 * cricket match's MVP tab, under Badges unlocked. Worked out from the scorecard every match, so
 * nothing is stored per player: renaming a tag or changing a rule changes every match at once.
 * Box cricket and normal grounds have separate sets. The on/off switch and the per-player cap
 * are in Settings → Match tags.
 */
class MatchTagResource extends Resource
{
    protected static ?string $model = MatchTag::class;

    protected static string|BackedEnum|null $navigationIcon = 'heroicon-o-tag';

    protected static string|\UnitEnum|null $navigationGroup = 'Rewards';

    protected static ?string $navigationLabel = 'Match tags';

    protected static ?string $modelLabel = 'match tag';

    protected static ?int $navigationSort = 6;

    public static function canAccess(): bool
    {
        return auth()->user()?->canManage('marketing') ?? false;
    }

    public static function form(Schema $schema): Schema
    {
        return $schema->components([
            TextInput::make('key')->required()->maxLength(40)->alphaDash()->unique(ignoreRecord: true)
                ->disabledOn('edit')->helperText('Permanent — congratulations sent for this tag point at it.'),
            TextInput::make('name')->required()->maxLength(60)->helperText('What players see, e.g. “Thirty Club!”.'),
            TextInput::make('description')->maxLength(160)->helperText('One line under the tag when it is opened.'),
            Select::make('ground')->options(MatchTag::GROUNDS)->required()->default('normal')->native(false)
                ->helperText('Box cricket = matches created with the Box/indoor ground.'),
            Select::make('icon')->label('Medal art')->options(MatchTag::ICONS)->required()->default('feat_star')->native(false),
            Select::make('tier')->label('Medal colour')->options(BadgeDefinition::TIERS)->required()->default('bronze')->native(false)
                ->helperText('Also the order: when a player earns more tags than are shown, the highest tier wins.'),
            Repeater::make('rules')
                ->label('Earned when ALL of these hold for the player in the match')
                ->schema([
                    Select::make('metric')->options(MatchTag::METRICS)->required()->native(false),
                    Select::make('op')->options(['>=' => 'at least', '<=' => 'at most', '=' => 'exactly'])->required()->default('>=')->native(false),
                    TextInput::make('value')->numeric()->required(),
                ])
                ->columns(3)->minItems(1)->maxItems(5)->defaultItems(1)->columnSpanFull(),
            Toggle::make('is_active')->label('Active')->default(true),
            TextInput::make('sort')->numeric()->default(100),
        ]);
    }

    public static function table(Table $table): Table
    {
        return $table
            ->defaultSort('sort')
            ->reorderable('sort')
            ->columns([
                TextColumn::make('name')->weight('bold')->description(fn (MatchTag $r): string => (string) $r->description),
                TextColumn::make('ground')->badge()->formatStateUsing(fn (string $state): string => MatchTag::GROUNDS[$state] ?? $state)
                    ->color(fn (string $state): string => $state === 'box' ? 'warning' : ($state === 'any' ? 'gray' : 'info')),
                TextColumn::make('rules')->label('Rules')->state(fn (MatchTag $r): string => collect($r->rules ?: [])
                    ->map(fn (array $x): string => (MatchTag::METRICS[$x['metric'] ?? ''] ?? ($x['metric'] ?? '?')).' '.($x['op'] ?? '>=').' '.($x['value'] ?? ''))
                    ->implode(' · ')),
                TextColumn::make('tier')->badge()->color(fn (string $state): string => match ($state) {
                    'legend' => 'danger', 'platinum' => 'success', 'gold' => 'warning', 'silver' => 'gray', default => 'info'
                }),
                IconColumn::make('is_active')->label('Active')->boolean(),
            ])
            ->filters([
                \Filament\Tables\Filters\SelectFilter::make('ground')->options(MatchTag::GROUNDS),
            ])
            ->recordActions([EditAction::make()]);
    }

    public static function getPages(): array
    {
        return ['index' => ManageMatchTags::route('/')];
    }
}
