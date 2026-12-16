@php
    /** @var \App\Models\SupportThread $t */
    $t = $getRecord();
    $m = $t->latestMessage;
    $mine = $m?->sender_type === 'admin';
    $text = $m ? \Illuminate\Support\Str::limit(preg_replace('/\s+/', ' ', (string) $m->body), 110) : 'No messages';
@endphp
<div @class(['stx-msg', 'is-unread' => $t->admin_unread_count > 0])>
    @if ($t->category)<span class="stx-msg__topic">{{ $t->category->label }}</span>@endif
    <span class="stx-msg__text">@if ($mine)<span class="stx-msg__who">Haraan:</span> @endif{{ $text }}</span>
</div>
