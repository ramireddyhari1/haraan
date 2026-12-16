<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Filament\Resources\SupportThreads\Pages\EditSupportThread;
use App\Filament\Resources\SupportThreads\Pages\ListSupportThreads;
use App\Filament\Resources\SupportThreads\RelationManagers\MessagesRelationManager;
use App\Jobs\SendSupportReplyPush;
use App\Models\AdminAction;
use App\Models\SupportThread;
use App\Models\User;
use App\Models\UserNote;
use App\Services\SupportChat;
use Filament\Actions\Testing\TestAction;
use Filament\Facades\Filament;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Bus;
use Livewire\Livewire;
use Tests\TestCase;

/** /control → Support inbox (2026-12-16). */
class SupportInboxControlsTest extends TestCase
{
    use RefreshDatabase;

    private User $admin;

    private User $ops;

    private User $player;

    private SupportThread $thread;

    protected function setUp(): void
    {
        parent::setUp();
        Bus::fake([SendSupportReplyPush::class]);
        Filament::setCurrentPanel(Filament::getPanel('control'));
        $mk = fn (array $a): User => User::create($a + ['password' => bcrypt('Password123!'), 'status' => 'ACTIVE']);
        $this->admin = $mk(['name' => 'Root', 'email' => 'root@haraan.test', 'role' => 'ADMIN']);
        $this->ops = $mk(['name' => 'Asha Ops', 'email' => 'asha@haraan.test', 'role' => 'OPS']);
        $this->player = $mk(['name' => 'Sai Kiran', 'email' => 'sai@example.com', 'role' => 'USER']);
        $this->thread = app(SupportChat::class)->postUserMessage($this->player, 'My ticket never came for HRN-1042');
        $this->actingAs($this->admin);
    }

    public function test_inbox_opens_on_needs_reply_and_shows_what_they_said(): void
    {
        $quiet = app(SupportChat::class)->postUserMessage(
            User::create(['name' => 'Teja', 'email' => 'teja@example.com', 'password' => bcrypt('x12345678'), 'role' => 'USER']),
            'How do I change my username?',
        );
        $quiet->forceFill(['admin_unread_count' => 0, 'status' => 'pending'])->save();

        Livewire::test(ListSupportThreads::class)->assertOk()
            ->assertSee('need a reply')
            ->assertSee('My ticket never came for HRN-1042')
            ->assertCanSeeTableRecords([$this->thread])
            ->assertCanNotSeeTableRecords([$quiet]);

        Livewire::withQueryParams(['tab' => 'all'])->test(ListSupportThreads::class)
            ->assertCanSeeTableRecords([$this->thread, $quiet]);
        Livewire::withQueryParams(['tab' => 'mine'])->test(ListSupportThreads::class)->assertOk();

        // A chat someone opened but never wrote in stays out of the inbox.
        $empty = app(SupportChat::class)->openForUser(
            User::create(['name' => 'Quiet', 'email' => 'quiet@example.com', 'password' => bcrypt('x12345678'), 'role' => 'USER']),
        );
        Livewire::withQueryParams(['tab' => 'all'])->test(ListSupportThreads::class)
            ->assertCanNotSeeTableRecords([$empty]);
    }

    public function test_reply_pushes_to_their_phone_and_takes_ownership(): void
    {
        Livewire::test(MessagesRelationManager::class, ['ownerRecord' => $this->thread, 'pageClass' => EditSupportThread::class])
            ->set('replyBody', 'Sent it again — check Profile → Tickets.')
            ->call('sendReply');

        $this->thread->refresh();
        $this->assertSame('pending', $this->thread->status);
        $this->assertSame(1, (int) $this->thread->user_unread_count);
        $this->assertSame(0, (int) $this->thread->admin_unread_count);
        $this->assertSame($this->admin->id, (int) $this->thread->assigned_to);
        Bus::assertDispatched(SendSupportReplyPush::class);
    }

    public function test_send_and_close(): void
    {
        Livewire::test(MessagesRelationManager::class, ['ownerRecord' => $this->thread, 'pageClass' => EditSupportThread::class])
            ->set('replyBody', 'All sorted, closing this.')
            ->call('sendAndClose');

        $this->assertSame('closed', $this->thread->refresh()->status);
        $this->assertTrue(AdminAction::where('action', 'support.closed')->where('subject_id', $this->thread->id)->exists());
    }

    public function test_assign_close_with_message_note_and_unanswered(): void
    {
        Livewire::test(ListSupportThreads::class)
            ->callAction(TestAction::make('assignTo')->table($this->thread), ['assigned_to' => $this->ops->id])
            ->assertHasNoActionErrors();
        $this->assertSame($this->ops->id, (int) $this->thread->refresh()->assigned_to);

        $page = Livewire::test(EditSupportThread::class, ['record' => $this->thread->getKey()])->assertOk()
            ->assertSee('HRN-1042');
        $page->callAction(TestAction::make('addNote'), ['title' => 'Refund pending', 'content' => 'Promised a refund on 16 Dec', 'is_pinned' => true])
            ->assertHasNoActionErrors();
        $this->assertTrue(UserNote::where('user_id', $this->player->id)->where('is_pinned', true)->exists());

        $page->callAction(TestAction::make('markUnanswered'))->assertHasNoActionErrors();
        $this->assertSame(1, (int) $this->thread->refresh()->admin_unread_count);

        $page->callAction(TestAction::make('close'), ['message' => 'Closing — reply here any time.'])->assertHasNoActionErrors();
        $this->assertSame('closed', $this->thread->refresh()->status);
        $this->assertSame('admin', $this->thread->messages()->reorder('id', 'desc')->value('sender_type'));
        Bus::assertDispatched(SendSupportReplyPush::class);
    }

    public function test_side_form_saves_without_a_button(): void
    {
        Livewire::test(EditSupportThread::class, ['record' => $this->thread->getKey()])
            ->set('data.assigned_to', (string) $this->ops->id)
            ->set('data.status', 'pending');

        $this->thread->refresh();
        $this->assertSame($this->ops->id, (int) $this->thread->assigned_to);
        $this->assertSame('pending', $this->thread->status);
    }

    public function test_quick_replies_are_editable(): void
    {
        Livewire::test(ListSupportThreads::class)
            ->callAction('editQuickReplies', ['replies' => [['text' => 'Hi! Share your booking ID please.'], ['text' => 'Refund is on its way.']]])
            ->assertHasNoActionErrors();

        $this->assertSame(['Hi! Share your booking ID please.', 'Refund is on its way.'], SupportChat::quickReplies());
    }

    public function test_bulk_close_and_mark_read(): void
    {
        Livewire::test(ListSupportThreads::class)
            ->callTableBulkAction('bulkMarkRead', [$this->thread])
            ->assertHasNoTableBulkActionErrors();
        $this->assertSame(0, (int) $this->thread->refresh()->admin_unread_count);

        Livewire::withQueryParams(['tab' => 'all'])->test(ListSupportThreads::class)
            ->callTableBulkAction('bulkClose', [$this->thread])
            ->assertHasNoTableBulkActionErrors();
        $this->assertSame('closed', $this->thread->refresh()->status);
    }
}
