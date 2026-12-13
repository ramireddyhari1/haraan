<?php

declare(strict_types=1);

namespace Tests\Feature\Control;

use App\Filament\Pages\ActionBoardTourSettings;
use App\Models\AdminAction;
use App\Models\User;
use App\Support\ActionBoardTour;
use Filament\Facades\Filament;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Livewire\Livewire;
use Tests\TestCase;

/** /control → Platform → ActionBoard tour, and what the app gets in /api/config → "actionboard_tour". */
class ActionBoardTourSettingsTest extends TestCase
{
    use RefreshDatabase;

    private function user(string $role): User
    {
        return User::create([
            'name' => $role, 'email' => strtolower($role).'@example.test',
            'password' => 'secret123', 'role' => $role, 'status' => 'active',
        ]);
    }

    public function test_config_has_defaults_before_anyone_saves(): void
    {
        $this->getJson('/api/config')
            ->assertOk()
            ->assertJsonPath('actionboard_tour.enabled', true)
            ->assertJsonPath('actionboard_tour.version', 1)
            ->assertJsonPath('actionboard_tour.button', ActionBoardTour::DEFAULT_BUTTON)
            ->assertJsonPath('actionboard_tour.seconds', ActionBoardTour::DEFAULT_SECONDS)
            ->assertJsonCount(count(ActionBoardTour::STEPS), 'actionboard_tour.steps')
            ->assertJsonPath('actionboard_tour.steps.0.key', 'create')
            ->assertJsonPath('actionboard_tour.steps.0.title', ActionBoardTour::STEPS['create']['title']);
    }

    public function test_admin_saves_and_the_app_gets_it(): void
    {
        Filament::setCurrentPanel(Filament::getPanel('control'));

        $this->actingAs($this->user('FINANCE'));
        $this->assertFalse(ActionBoardTourSettings::canAccess());

        $admin = $this->user('ADMIN');
        $this->actingAs($admin);
        $this->assertTrue(ActionBoardTourSettings::canAccess());

        Livewire::test(ActionBoardTourSettings::class)
            ->assertSuccessful()
            ->assertSee('ActionBoard tour')
            ->set('data.button', 'Got it')
            ->set('data.seconds', 6)
            ->set('data.on_sports', false)
            ->set('data.title_create', 'Make a match here')
            ->set('data.title_search', '')
            ->call('save')
            ->assertHasNoErrors();

        $this->getJson('/api/config')
            ->assertJsonPath('actionboard_tour.button', 'Got it')
            ->assertJsonPath('actionboard_tour.seconds', 6)
            ->assertJsonPath('actionboard_tour.version', 1)
            ->assertJsonCount(count(ActionBoardTour::STEPS) - 1, 'actionboard_tour.steps')
            ->assertJsonPath('actionboard_tour.steps.0.key', 'create')
            ->assertJsonPath('actionboard_tour.steps.0.title', 'Make a match here')
            ->assertJsonPath('actionboard_tour.steps.1.key', 'boards')
            ->assertJsonPath('actionboard_tour.steps.2.title', ActionBoardTour::STEPS['search']['title']);

        $log = AdminAction::query()->where('action', 'actionboard_tour.updated')->firstOrFail();
        $this->assertSame($admin->id, $log->user_id);
    }

    public function test_switch_off_and_show_again(): void
    {
        ActionBoardTour::save(false, null, null, []);
        $this->getJson('/api/config')->assertJsonPath('actionboard_tour.enabled', false);

        ActionBoardTour::save(true, null, null, [], showAgain: true);
        ActionBoardTour::save(true, null, null, [], showAgain: true);
        $this->getJson('/api/config')
            ->assertJsonPath('actionboard_tour.enabled', true)
            ->assertJsonPath('actionboard_tour.version', 3);
    }
}
