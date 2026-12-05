<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Filament\Resources\AppUsers\Pages\EditAppUser;
use App\Filament\Resources\AppUsers\Pages\ViewAppUser;
use App\Models\User;
use Filament\Facades\Filament;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Livewire\Livewire;
use Tests\TestCase;

/** /control shows a player's AI avatar (and profile photo) on their edit and view pages. */
class ControlPlayerPicturesTest extends TestCase
{
    use RefreshDatabase;

    public function test_edit_and_view_pages_show_the_ai_avatar(): void
    {
        Filament::setCurrentPanel(Filament::getPanel('control'));
        $admin = User::create(['name' => 'Admin', 'email' => 'admin@haraan.test', 'password' => bcrypt('Password123!'), 'role' => 'ADMIN', 'status' => 'ACTIVE']);
        $player = User::create([
            'name' => 'Muni', 'email' => 'muni@example.com', 'password' => bcrypt('Password123!'),
            'role' => 'USER', 'status' => 'ACTIVE', 'player_id' => 'HRN00179',
        ]);
        $player->forceFill(['player_avatar' => '/storage/player-avatars/HRN00179-x.png', 'player_avatar_at' => now()])->save();

        $this->actingAs($admin);
        foreach ([EditAppUser::class, ViewAppUser::class] as $page) {
            Livewire::test($page, ['record' => $player->getRouteKey()])
                ->assertOk()
                ->assertSee('AI avatar')
                ->assertSee('player-avatars/HRN00179-x.png');
        }
    }

    public function test_a_player_without_an_avatar_says_so(): void
    {
        Filament::setCurrentPanel(Filament::getPanel('control'));
        $admin = User::create(['name' => 'Admin', 'email' => 'admin@haraan.test', 'password' => bcrypt('Password123!'), 'role' => 'ADMIN', 'status' => 'ACTIVE']);
        $player = User::create([
            'name' => 'New', 'email' => 'new@example.com', 'password' => bcrypt('Password123!'),
            'role' => 'USER', 'status' => 'ACTIVE', 'player_id' => 'HRN00999',
        ]);

        $this->actingAs($admin);
        Livewire::test(EditAppUser::class, ['record' => $player->getRouteKey()])->assertOk()->assertSee('No avatar yet');
    }
}
