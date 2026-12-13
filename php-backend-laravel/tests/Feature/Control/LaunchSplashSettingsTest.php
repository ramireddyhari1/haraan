<?php

declare(strict_types=1);

namespace Tests\Feature\Control;

use App\Filament\Pages\LaunchSplashSettings;
use App\Models\AdminAction;
use App\Models\User;
use App\Support\LaunchSplash;
use Filament\Facades\Filament;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Livewire\Livewire;
use Tests\TestCase;

/** /control → Platform → Launch splash, and what the app gets in /api/config → "splash". */
class LaunchSplashSettingsTest extends TestCase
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
            ->assertJsonPath('splash.mode', 'rotate')
            ->assertJsonPath('splash.films', ['ball', 'ticket', 'turf'])
            ->assertJsonPath('splash.lines.ball', LaunchSplash::DEFAULT_LINES['ball'])
            ->assertJsonPath('splash.lines.turf', LaunchSplash::DEFAULT_LINES['turf']);
    }

    public function test_admin_saves_and_the_app_gets_it(): void
    {
        Filament::setCurrentPanel(Filament::getPanel('control'));

        $this->actingAs($this->user('FINANCE'));
        $this->assertFalse(LaunchSplashSettings::canAccess());

        $admin = $this->user('ADMIN');
        $this->actingAs($admin);
        $this->assertTrue(LaunchSplashSettings::canAccess());

        Livewire::test(LaunchSplashSettings::class)
            ->assertSuccessful()
            ->assertSee('Launch splash')
            ->set('data.mode', 'rotate')
            ->set('data.films', ['ticket', 'turf'])
            ->set('data.line_ticket', 'TONIGHT  ·  YOU ARE IN')
            ->set('data.line_ball', '')
            ->call('save')
            ->assertHasNoErrors();

        $this->getJson('/api/config')
            ->assertJsonPath('splash.mode', 'rotate')
            ->assertJsonPath('splash.films', ['ticket', 'turf'])
            ->assertJsonPath('splash.lines.ticket', 'TONIGHT  ·  YOU ARE IN')
            ->assertJsonPath('splash.lines.ball', LaunchSplash::DEFAULT_LINES['ball']);

        $log = AdminAction::query()->where('action', 'splash.updated')->firstOrFail();
        $this->assertSame($admin->id, $log->user_id);
    }

    public function test_fixed_film_and_off(): void
    {
        LaunchSplash::save('turf', ['ball'], []);
        $this->getJson('/api/config')->assertJsonPath('splash.mode', 'turf');

        LaunchSplash::save('off', [], []);
        $this->getJson('/api/config')
            ->assertJsonPath('splash.mode', 'off')
            ->assertJsonPath('splash.films', ['ball', 'ticket', 'turf']);
    }

    public function test_junk_is_dropped(): void
    {
        LaunchSplash::save('fireworks', ['ball', 'rocket'], ['turf' => str_repeat('X', 90)]);

        $s = LaunchSplash::settings();
        $this->assertSame('rotate', $s['mode']);
        $this->assertSame(['ball'], $s['films']);
        $this->assertSame(LaunchSplash::LINE_MAX, mb_strlen($s['lines']['turf']));
    }

    public function test_all_three_film(): void
    {
        LaunchSplash::save('trio', ['ball', 'trio'], ['trio' => 'ONE APP  ·  EVERY GAME']);

        $this->getJson('/api/config')
            ->assertJsonPath('splash.mode', 'trio')
            ->assertJsonPath('splash.films', ['ball', 'trio'])
            ->assertJsonPath('splash.lines.trio', 'ONE APP  ·  EVERY GAME');

        // Not in the default rotation: it is picked on purpose.
        LaunchSplash::save('rotate', [], []);
        $this->assertSame(['ball', 'ticket', 'turf'], LaunchSplash::settings()['films']);
        $this->assertSame(LaunchSplash::DEFAULT_LINES['trio'], LaunchSplash::settings()['lines']['trio']);
    }
}
