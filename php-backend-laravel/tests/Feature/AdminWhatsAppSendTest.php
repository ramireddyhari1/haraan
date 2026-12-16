<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Filament\Resources\AppUsers\Pages\ViewAppUser;
use App\Filament\Resources\Partners\Pages\ViewPartner;
use App\Models\AdminAction;
use App\Models\MessageConversation;
use App\Models\MessageTemplate;
use App\Models\User;
use App\Services\WhatsAppService;
use App\Support\AdminWhatsApp;
use Filament\Facades\Filament;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Livewire\Livewire;
use Mockery;
use Tests\TestCase;

/** /control "Send WhatsApp" — from Haraan's number, not the admin's own phone (2026-12-16). */
class AdminWhatsAppSendTest extends TestCase
{
    use RefreshDatabase;

    private User $admin;

    private User $partner;

    /** @var array<int, array<int, mixed>> */
    private array $sent = [];

    protected function setUp(): void
    {
        parent::setUp();
        Filament::setCurrentPanel(Filament::getPanel('control'));
        $this->admin = User::create(['name' => 'Root', 'email' => 'root@haraan.test', 'password' => bcrypt('Password123!'), 'role' => 'ADMIN', 'status' => 'ACTIVE']);
        $this->partner = User::create(['name' => 'Ravi Classic', 'email' => 'ravi@example.com', 'phone' => '9876543210', 'password' => bcrypt('Password123!'), 'role' => 'PARTNER', 'status' => 'ACTIVE']);

        $wa = Mockery::mock(WhatsAppService::class);
        $wa->shouldReceive('sendMessage')->andReturnUsing(function (...$a) {
            $this->sent[] = ['text', ...$a];

            return true;
        });
        $wa->shouldReceive('sendTemplate')->andReturnUsing(function (...$a) {
            $this->sent[] = ['template', ...$a];

            return true;
        });
        $this->app->instance(WhatsAppService::class, $wa);
        $this->actingAs($this->admin);
    }

    private function approveTemplate(): void
    {
        MessageTemplate::create([
            'key' => AdminWhatsApp::TEMPLATE_KEY, 'name' => 'Message from the Haraan team', 'channel' => 'whatsapp',
            'category' => 'utility', 'locale' => 'en', 'body' => 'Hi {{1}}, … {{2}} …',
            'provider_template_id' => 'haraan_team_message', 'status' => 'approved', 'is_active' => true,
        ]);
    }

    public function test_inside_the_24h_window_it_goes_as_typed(): void
    {
        MessageConversation::create(['channel' => 'whatsapp', 'recipient' => '+919876543210', 'category' => 'service',
            'opened_at' => now()->subHour(), 'expires_at' => now()->addHours(23), 'message_count' => 1]);

        Livewire::test(ViewPartner::class, ['record' => $this->partner->getKey()])
            ->callAction('whatsapp', ['message' => "Your payout is on the way.\nUTR 12345"])
            ->assertHasNoActionErrors();

        $this->assertSame('text', $this->sent[0][0]);
        $this->assertSame('919876543210', $this->sent[0][1]);
        $this->assertSame("Your payout is on the way.\nUTR 12345", $this->sent[0][2]);
        $this->assertTrue(AdminAction::where('action', 'user.whatsapp_sent')->where('subject_id', $this->partner->id)->exists());
    }

    public function test_outside_the_window_it_uses_the_approved_template(): void
    {
        $this->approveTemplate();
        $player = User::create(['name' => 'Ravi Kumar', 'email' => 'player@example.com', 'phone' => '+91 98765 11111', 'password' => bcrypt('Password123!'), 'role' => 'USER', 'status' => 'ACTIVE']);

        Livewire::test(ViewAppUser::class, ['record' => $player->getKey()])
            ->callAction('whatsapp', ['message' => 'Please call us back.'])
            ->assertHasNoActionErrors();

        $this->assertSame('template', $this->sent[0][0]);
        $this->assertSame('haraan_team_message', $this->sent[0][2]);
        $this->assertSame(['Ravi', 'Please call us back.'], $this->sent[0][3]);
    }

    public function test_blocked_when_no_window_and_template_not_approved(): void
    {
        $this->assertSame(AdminWhatsApp::MODE_BLOCKED, AdminWhatsApp::mode($this->partner));
        $this->assertNull(AdminWhatsApp::send($this->partner, 'hello'));
        $this->assertSame([], $this->sent);
        $this->assertStringContainsString('haraan_team_message', AdminWhatsApp::explain($this->partner));
    }

    public function test_hidden_without_a_phone(): void
    {
        $this->partner->forceFill(['phone' => null])->save();

        Livewire::test(ViewPartner::class, ['record' => $this->partner->getKey()])
            ->assertActionHidden('whatsapp');
    }
}
