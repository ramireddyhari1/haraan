<?php

namespace App\Filament\Resources\StoreProducts;

use App\Filament\Resources\StoreProducts\Pages\CreateStoreProduct;
use App\Filament\Resources\StoreProducts\Pages\EditStoreProduct;
use App\Filament\Resources\StoreProducts\Pages\ListStoreProducts;
use App\Filament\Resources\StoreProducts\Schemas\StoreProductForm;
use App\Filament\Resources\StoreProducts\Tables\StoreProductsTable;
use App\Models\StoreProduct;
use BackedEnum;
use Filament\Resources\Resource;
use Filament\Schemas\Schema;
use Filament\Tables\Table;

/**
 * The app's Store tab: products that open on Amazon with Haraan's Associates tag.
 * Order, on/off, sport and category here are exactly what the app shows.
 */
class StoreProductResource extends Resource
{
    protected static ?string $model = StoreProduct::class;

    protected static string|BackedEnum|null $navigationIcon = 'heroicon-o-shopping-bag';

    protected static string|\UnitEnum|null $navigationGroup = 'App Content';

    protected static ?int $navigationSort = 3;

    protected static ?string $navigationLabel = 'Store Products';

    protected static ?string $modelLabel = 'store product';

    protected static ?string $recordTitleAttribute = 'title';

    public static function canAccess(): bool
    {
        return auth()->user()?->canManage('marketing') ?? false;
    }

    /**
     * Fold the transient `image_url` field into the `image` column. An uploaded file wins;
     * otherwise the pasted URL is used. One of them is required.
     */
    public static function foldImageUrl(array $data): array
    {
        $url = trim((string) ($data['image_url'] ?? ''));
        unset($data['image_url']);

        if (empty($data['image']) && $url !== '') {
            $data['image'] = $url;
        }

        if (empty($data['image'])) {
            throw \Illuminate\Validation\ValidationException::withMessages([
                'data.image_url' => 'Add a product image — paste the Amazon image link or upload a file.',
            ]);
        }

        return $data;
    }

    /** A remote image shows in the URL field (FileUpload only understands disk paths). */
    public static function splitImageUrlForEdit(array $data): array
    {
        if (! empty($data['image']) && str_starts_with((string) $data['image'], 'http')) {
            $data['image_url'] = $data['image'];
            $data['image'] = null;
        }

        return $data;
    }

    public static function form(Schema $schema): Schema
    {
        return StoreProductForm::configure($schema);
    }

    public static function table(Table $table): Table
    {
        return StoreProductsTable::configure($table);
    }

    public static function getPages(): array
    {
        return [
            'index' => ListStoreProducts::route('/'),
            'create' => CreateStoreProduct::route('/create'),
            'edit' => EditStoreProduct::route('/{record}/edit'),
        ];
    }
}
