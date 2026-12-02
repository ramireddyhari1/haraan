<?php

namespace App\Filament\Resources\StoreProducts\Pages;

use App\Filament\Resources\StoreProducts\StoreProductResource;
use App\Models\AppSetting;
use App\Models\StoreProduct;
use App\Services\Store\AmazonCreatorsApi;
use Filament\Forms\Components\Select;
use Illuminate\Support\Facades\Artisan;
use Filament\Actions\Action;
use Filament\Actions\CreateAction;
use Filament\Forms\Components\TextInput;
use Filament\Notifications\Notification;
use Filament\Resources\Pages\ListRecords;
use Illuminate\Support\Facades\Cache;

class ListStoreProducts extends ListRecords
{
    protected static string $resource = StoreProductResource::class;

    public function getSubheading(): ?string
    {
        $prices = AmazonCreatorsApi::configured()
            ? 'Live prices: on, refreshed hourly from Amazon.'
            : 'Live prices: off until Amazon API keys are added (Amazon grants API access after qualifying sales).';

        return 'Buy opens Amazon tagged ' . StoreProduct::amazonTag() . '. ' . $prices;
    }

    protected function getHeaderActions(): array
    {
        return [
            // The Associates ID every Buy link carries.
            Action::make('amazonTag')
                ->label('Amazon tag')
                ->icon('heroicon-o-tag')
                ->color('gray')
                ->fillForm(fn (): array => ['tag' => StoreProduct::amazonTag()])
                ->schema([
                    TextInput::make('tag')
                        ->label('Amazon Associates ID')
                        ->required()
                        ->maxLength(40)
                        ->regex('/^[A-Za-z0-9-]+$/')
                        ->helperText('Added to every Amazon Buy link as ?tag=… so purchases are credited to Haraan.'),
                ])
                ->action(function (array $data): void {
                    AppSetting::set(StoreProduct::TAG_SETTING, trim($data['tag']), 'store');
                    Cache::forget(StoreProduct::API_CACHE_KEY);
                    Notification::make()->success()->title('Amazon tag saved')->send();
                }),
            // Creators API credentials (Associates Central → Tools → Creators API).
            Action::make('amazonApiKeys')
                ->label('Amazon API keys')
                ->icon('heroicon-o-key')
                ->color('gray')
                ->fillForm(fn (): array => [
                    'client_id' => AmazonCreatorsApi::clientId(),
                    'version' => AmazonCreatorsApi::version(),
                ])
                ->schema([
                    TextInput::make('client_id')
                        ->label('Credential ID (client id)')
                        ->required()
                        ->maxLength(200),
                    TextInput::make('client_secret')
                        ->label('Credential secret')
                        ->password()
                        ->revealable()
                        ->maxLength(500)
                        ->helperText(fn (): string => AmazonCreatorsApi::clientSecret() !== ''
                            ? 'A secret is saved. Leave blank to keep it.'
                            : 'Paste the secret shown when you created the credential.'),
                    Select::make('version')
                        ->label('Credential version')
                        ->options(AmazonCreatorsApi::VERSIONS)
                        ->default('3.2')
                        ->native(false)
                        ->helperText('Amazon.in accounts get version 3.2 (EU).'),
                ])
                ->action(function (array $data): void {
                    AmazonCreatorsApi::saveCredentials($data['client_id'], $data['client_secret'] ?? null, $data['version']);
                    Notification::make()->success()->title('Amazon API keys saved')
                        ->body('Use "Sync prices now" to check them.')->send();
                }),
            Action::make('syncPrices')
                ->label('Sync prices now')
                ->icon('heroicon-o-arrow-path')
                ->color('gray')
                ->visible(fn (): bool => AmazonCreatorsApi::configured())
                ->action(function (): void {
                    $code = Artisan::call('store:sync-prices');
                    $out = trim(Artisan::output());
                    $n = Notification::make()->title($code === 0 ? 'Prices synced' : 'Price sync failed')->body($out ?: null);
                    ($code === 0 ? $n->success() : $n->danger())->send();
                }),
            CreateAction::make(),
        ];
    }
}
