<?php

namespace App\Filament\Resources\StoreProducts\Schemas;

use App\Models\StoreProduct;
use Filament\Forms\Components\FileUpload;
use Filament\Forms\Components\Hidden;
use Filament\Forms\Components\Select;
use Filament\Forms\Components\TextInput;
use Filament\Forms\Components\Toggle;
use Filament\Schemas\Components\Section;
use Filament\Schemas\Schema;

class StoreProductForm
{
    public static function configure(Schema $schema): Schema
    {
        return $schema
            ->components([
                Hidden::make('source')->default('amazon'),

                Section::make('Product')
                    ->columns(2)
                    ->schema([
                        TextInput::make('title')
                            ->required()
                            ->maxLength(255)
                            ->columnSpanFull()
                            ->helperText('Short and clear, as it should read on the card.'),
                        TextInput::make('brand')
                            ->maxLength(255),
                        TextInput::make('badge')
                            ->maxLength(40)
                            ->placeholder('e.g. Bestseller')
                            ->helperText('Optional tag on the card.'),
                        TextInput::make('product_url')
                            ->label('Amazon link')
                            ->required()
                            ->url()
                            ->maxLength(1024)
                            ->columnSpanFull()
                            ->placeholder('https://www.amazon.in/dp/B0XXXXXXXX')
                            ->helperText('Paste the product page link. The app opens it with Haraan\'s Associates tag added — you don\'t need to add it.'),
                        Select::make('category')
                            ->options(StoreProduct::CATEGORIES)
                            ->required()
                            ->native(false),
                        Select::make('sport')
                            ->options(StoreProduct::SPORTS)
                            ->default('any')
                            ->required()
                            ->native(false),
                    ]),

                Section::make('Image')
                    ->description('Use the product photo from Amazon (right-click the main image → Copy image address), or upload one. Square images look best.')
                    ->schema([
                        TextInput::make('image_url')
                            ->label('Image link')
                            ->url()
                            ->maxLength(1024)
                            ->placeholder('https://m.media-amazon.com/images/I/….jpg')
                            ->dehydrated(true),
                        FileUpload::make('image')
                            ->label('…or upload an image')
                            ->image()
                            ->acceptedFileTypes(['image/jpeg', 'image/png', 'image/webp'])
                            ->maxSize(8192)
                            ->disk('public')
                            ->directory('store-products')
                            ->visibility('public'),
                    ]),

                Section::make('Visibility')
                    ->columns(2)
                    ->schema([
                        Toggle::make('is_active')
                            ->label('Live')
                            ->default(true)
                            ->helperText('Off = hidden from the app without deleting it.'),
                        TextInput::make('sort_order')
                            ->label('Order')
                            ->numeric()
                            ->default(0)
                            ->helperText('Lower numbers show first.'),
                    ]),
            ]);
    }
}
