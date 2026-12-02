<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Filament\Resources\StoreProducts\Pages\CreateStoreProduct;
use App\Filament\Resources\StoreProducts\Pages\ListStoreProducts;
use App\Models\StoreProduct;
use App\Models\User;
use Filament\Facades\Filament;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Livewire\Livewire;
use Tests\TestCase;

/** /control → App Content → Store Products. */
class StoreProductsControlTest extends TestCase
{
    use RefreshDatabase;

    protected function setUp(): void
    {
        parent::setUp();
        $admin = User::create(['name' => 'Admin', 'email' => 'admin@h.test', 'password' => bcrypt('x'), 'role' => 'ADMIN', 'status' => 'active']);
        $this->actingAs($admin);
        Filament::setCurrentPanel(Filament::getPanel('control'));
    }

    public function test_the_list_opens_and_names_the_tag(): void
    {
        StoreProduct::create([
            'title' => 'SG Bat', 'image' => 'https://m.media-amazon.com/images/I/a.jpg',
            'product_url' => 'https://www.amazon.in/dp/B081VFK52B', 'category' => 'bats',
        ]);

        Livewire::test(ListStoreProducts::class)
            ->assertOk()
            ->assertSee('SG Bat')
            ->assertSee('haraan-21');
    }

    public function test_a_product_is_created_from_a_pasted_image_link(): void
    {
        Livewire::test(CreateStoreProduct::class)
            ->fillForm([
                'title' => 'Nivia Storm Football',
                'brand' => 'Nivia',
                'product_url' => 'https://www.amazon.in/dp/B00ICCYF0E',
                'category' => 'balls',
                'sport' => 'football',
                'image_url' => 'https://m.media-amazon.com/images/I/61RpRYFb2wL._SL600_.jpg',
                'is_active' => true,
                'sort_order' => 5,
            ])
            ->call('create')
            ->assertHasNoFormErrors();

        $p = StoreProduct::sole();
        $this->assertSame('https://m.media-amazon.com/images/I/61RpRYFb2wL._SL600_.jpg', $p->image);
        $this->assertSame('https://www.amazon.in/dp/B00ICCYF0E?tag=haraan-21', $p->buyUrl());
    }
}
