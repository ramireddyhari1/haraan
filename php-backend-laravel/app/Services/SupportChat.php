<?php

declare(strict_types=1);

namespace App\Services;

use App\Events\ContentUpdated;
use App\Models\SupportMessage;
use App\Models\SupportThread;
use App\Models\User;

/**
 * The rules of a user's support conversation, shared by every client.
 *
 * The app talks to {@see \App\Http\Controllers\Api\SupportController} over JWT and
 * the website to {@see \App\Http\Controllers\Web\SupportChatController} over a
 * session — but a thread must behave identically either way (same reopen rule,
 * same unread accounting, same topic-locking), so those rules live here rather
 * than in each controller.
 */
final class SupportChat
{
    /** The user's live (non-closed) thread, or a fresh one. */
    public function threadFor(User $user): SupportThread
    {
        return SupportThread::query()
            ->where('user_id', $user->id)
            ->where('status', '!=', 'closed')
            ->latest('id')
            ->first()
            ?? SupportThread::create([
                'user_id'         => $user->id,
                'status'          => 'open',
                'last_message_at' => now(),
            ]);
    }

    /**
     * Open the thread as the user: their unread badge clears, because they are
     * now looking at the admin's replies.
     */
    public function openForUser(User $user): SupportThread
    {
        $thread = $this->threadFor($user);

        if ($thread->user_unread_count !== 0) {
            $thread->forceFill(['user_unread_count' => 0])->save();
        }

        return $thread;
    }

    /**
     * Post a message from the user, and flag the thread for the team.
     *
     * Creates the thread on first contact. A closed thread is never reopened —
     * {@see threadFor} skips it and the user gets a fresh one — so a resolved
     * conversation stays resolved in the team's queue.
     */
    public function postUserMessage(User $user, string $body, ?int $categoryId = null): SupportThread
    {
        $thread = $this->threadFor($user);

        // The picker only labels a thread that doesn't have a topic yet. Once an
        // admin has (re)classified it, the user's next message can't overwrite
        // that — users guess wrong often, admins correct them.
        if ($thread->category_id === null && $categoryId !== null) {
            $thread->forceFill(['category_id' => $categoryId])->save();
        }

        SupportMessage::create([
            'thread_id'   => $thread->id,
            'sender_type' => 'user',
            'sender_id'   => $user->id,
            'body'        => $body,
        ]);

        $thread->forceFill([
            'status'             => 'open',
            'last_message_at'    => now(),
            'admin_unread_count' => $thread->admin_unread_count + 1,
            'user_unread_count'  => 0,
        ])->save();

        // Nudge any listening admin dashboards to refresh (no payload).
        ContentUpdated::dispatch('support');

        return $thread->fresh();
    }

    /**
     * A Haraan reply from /control. Marks the thread as waiting on the user (or closes
     * it), counts it unread for them, and buzzes their phone — before this, a reply sat
     * unseen until they happened to open the chat again.
     */
    public function replyAsStaff(SupportThread $thread, User $staff, string $body, bool $close = false): SupportMessage
    {
        $message = SupportMessage::create([
            'thread_id'   => $thread->id,
            'sender_type' => 'admin',
            'sender_id'   => $staff->id,
            'body'        => mb_substr(trim($body), 0, 4000),
        ]);

        $thread->forceFill([
            'status'             => $close ? 'closed' : 'pending',
            'last_message_at'    => now(),
            'user_unread_count'  => $thread->user_unread_count + 1,
            'admin_unread_count' => 0,
            // Whoever answers an unowned chat owns it from then on.
            'assigned_to'        => $thread->assigned_to ?? $staff->id,
        ])->save();

        \App\Jobs\SendSupportReplyPush::dispatch((int) $message->id)->afterResponse();
        ContentUpdated::dispatch('support');

        return $message;
    }

    /** Saved replies offered above the composer; edited in /control → Support → Quick replies. */
    public const DEFAULT_QUICK_REPLIES = [
        'Thanks for reaching out! Could you share your booking ID (starts with HRN) so we can look into this?',
        'We\'ve issued your refund — it should reflect in 5–7 business days depending on your bank.',
        'Your ticket QR is under Profile → Tickets. Show it at the venue entrance for check-in.',
        'Sorry for the trouble! Could you tell us which screen you saw this on and share a screenshot?',
        'Glad we could help. Is there anything else you need before we close this out?',
    ];

    /** @return list<string> */
    public static function quickReplies(): array
    {
        $raw = \App\Models\AppSetting::get('support.quick_replies');
        $list = is_string($raw) ? json_decode($raw, true) : null;

        return is_array($list)
            ? array_values(array_filter(array_map(fn ($t): string => trim((string) $t), $list), fn (string $t): bool => $t !== ''))
            : self::DEFAULT_QUICK_REPLIES;
    }

    /** @param list<string> $replies */
    public static function saveQuickReplies(array $replies): void
    {
        $clean = array_values(array_filter(array_map(fn ($t): string => mb_substr(trim((string) $t), 0, 1000), $replies), fn (string $t): bool => $t !== ''));
        \App\Models\AppSetting::set('support.quick_replies', json_encode($clean, JSON_UNESCAPED_UNICODE), 'support');
    }

    /** Unread admin replies waiting for this user, for the header badge. */
    public function unreadFor(User $user): int
    {
        return (int) SupportThread::query()
            ->where('user_id', $user->id)
            ->where('status', '!=', 'closed')
            ->sum('user_unread_count');
    }
}
