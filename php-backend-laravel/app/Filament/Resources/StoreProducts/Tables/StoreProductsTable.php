<?php

namespace App\Filament\Resources\StoreProducts\Tables;

use App\Models\StoreProduct;
use Filament\Actions\Action;
use Filament\Actions\BulkActionGroup;
use Filament\Actions\DeleteBulkAction;
use Filament\Actions\EditAction;
use Filament\Tables\Columns\IconColumn;
use Filament\Tables\Columns\ImageColumn;
use Filament\Tables\Columns\TextColumn;
use Filament\Tables\Filters\SelectFilter;
use Filament\Tables\Table;

class StoreProductsTable
{
    public static function configure(Table $table): Table
    {
        return $table
            ->columns([
                ImageColumn::make('image')
                    ->label('')
                    ->getStateUsing(fn (StoreProduct $r) => $r->imageUrl())
                    ->height(56)
                    ->width(56),
                TextColumn::make('title')
                    ->weight('bold')
                    ->description(fn (StoreProduct $r) => $r->brand)
                    ->wrap()
                    ->searchable(),
                TextColumn::make('category')
                    ->formatStateUsing(fn (string $state) => StoreProduct::CATEGORIES[$state] ?? $state)
                    ->badge(),
                TextColumn::make('sport')
                    ->formatStateUsing(fn (string $state) => StoreProduct::SPORTS[$state] ?? $state)
                    ->color('gray'),
                TextColumn::make('price')
                    ->label('Amazon price')
                    ->formatStateUsing(fn ($state, StoreProduct $record) => $record->price === null ? null
                        : '₹' . number_format($record->price) . ($record->mrp ? ' (MRP ₹' . number_format($record->mrp) . ')' : ''))
                    ->description(fn (StoreProduct $record) => $record->price_error
                        ?? ($record->price_checked_at ? 'Checked ' . $record->price_checked_at->diffForHumans() . ($record->hasFreshPrice() ? '' : ' — too old, hidden') : null))
                    ->placeholder('Not synced'),
                TextColumn::make('badge')->placeholder('—')->toggleable(),
                IconColumn::make('is_active')->label('Live')->boolean(),
                TextColumn::make('sort_order')->label('Order')->numeric()->sortable(),
            ])
            ->filters([
                SelectFilter::make('category')->options(StoreProduct::CATEGORIES),
                SelectFilter::make('sport')->options(StoreProduct::SPORTS),
            ])
            ->defaultSort('sort_order')
            ->reorderable('sort_order')
            ->recordActions([
                // Opens exactly what a buyer gets — the tagged Amazon link.
                Action::make('open')
                    ->label('Open')
                    ->icon('heroicon-o-arrow-top-right-on-square')
                    ->color('gray')
                    ->url(fn (StoreProduct $r) => $r->buyUrl())
                    ->openUrlInNewTab(),
                EditAction::make(),
            ])
            ->toolbarActions([
                BulkActionGroup::make([
                    DeleteBulkAction::make(),
                ]),
            ])
            ->emptyStateHeading('No store products yet')
            ->emptyStateDescription('Add one and it appears in the app\'s Store tab, opening on Amazon with Haraan\'s tag.');
    }
}
