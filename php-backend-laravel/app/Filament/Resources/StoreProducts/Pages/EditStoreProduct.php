<?php

namespace App\Filament\Resources\StoreProducts\Pages;

use App\Filament\Resources\StoreProducts\StoreProductResource;
use Filament\Actions\DeleteAction;
use Filament\Resources\Pages\EditRecord;

class EditStoreProduct extends EditRecord
{
    protected static string $resource = StoreProductResource::class;

    protected function getHeaderActions(): array
    {
        return [
            DeleteAction::make(),
        ];
    }

    protected function mutateFormDataBeforeFill(array $data): array
    {
        return StoreProductResource::splitImageUrlForEdit($data);
    }

    protected function mutateFormDataBeforeSave(array $data): array
    {
        return StoreProductResource::foldImageUrl($data);
    }

    protected function getRedirectUrl(): string
    {
        return $this->getResource()::getUrl('index');
    }
}
