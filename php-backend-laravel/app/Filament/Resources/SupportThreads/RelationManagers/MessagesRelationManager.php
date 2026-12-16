<?php

namespace App\Filament\Resources\SupportThreads\RelationManagers;

use App\Events\ContentUpdated;
use Filament\Resources\RelationManagers\RelationManager;
use Filament\Tables\Columns\TextColumn;
use Filament\Tables\Table;

class MessagesRelationManager extends RelationManager
{
    protected static string $relationship = 'messages';

    protected static ?string $title = 'Conversation';

    /**
     * Saved responses agents can drop into a reply, then tweak before sending.
     * Keeps tone consistent and cuts typing for the common asks.
     */
    /** Messages show as soon as the page opens, not after a "Loading…" box. */
    protected static bool $isLazy = false;

    public string $replyBody = '';

    public function sendReply(): void
    {
        $this->reply(close: false);
    }

    /** Send the reply and close the conversation in one step. */
    public function sendAndClose(): void
    {
        $this->reply(close: true);
    }

    private function reply(bool $close): void
    {
        $body = trim($this->replyBody);
        if ($body === '' || ! auth()->user() instanceof \App\Models\User) {
            return;
        }

        $thread = $this->getOwnerRecord();
        app(\App\Services\SupportChat::class)->replyAsStaff($thread, auth()->user(), $body, $close);
        if ($close) {
            \App\Models\AdminAction::log('support.closed', ['with_message' => true], $thread);
        }

        $this->replyBody = '';
        $this->dispatch('support-reply-sent');
    }

    public function table(Table $table): Table
    {
        return $table
            ->recordTitleAttribute('body')
            // Near-live: pull new user messages while an agent has the chat open.
            ->poll('5s')
            ->defaultSort('id', 'asc')
            ->modifyQueryUsing(fn ($query) => $query->with('sender'))
            ->paginated(false)
            // Drawn as a chat: bubbles, day separators, and an inline composer.
            ->content(fn () => view('filament.resources.support-threads.messages', [
                'thread' => $this->getOwnerRecord()->loadMissing('user'),
            ]))
            ->contentFooter(fn () => view('filament.resources.support-threads.composer', [
                'quickReplies' => \App\Services\SupportChat::quickReplies(),
            ]))
            ->columns([
                TextColumn::make('body')->label('Message'),
            ])
            ->recordActions([]);
    }
}
