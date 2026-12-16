@php
    /**
     * Who is asking, beside the chat: account state, plan, contact, their last few
     * bookings (most questions are about one), anything pinned about them, and their
     * other conversations. Plain ruled rows — red only for a blocked account.
     *
     * @var \App\Models\SupportThread|null $thread
     */
    $thread = $getRecord();
    $u = $thread?->user;
    $name = (string) ($u?->name ?: 'User');
    $src = \App\Support\MediaUrl::resolve($u?->avatar);
    $src = ($src !== null && $src !== '') ? $src : \App\Filament\Support\AvatarColumn::initials($name);
    $email = ($u && \App\Support\ContactPrefill::isRealEmail($u->email)) ? $u->email : null;

    $plan = null;
    if ($u !== null) {
        try {
            $plan = app(\App\Services\Membership\MemberEntitlements::class)->activeSubscription($u)?->plan?->name;
        } catch (\Throwable) {
            $plan = null;
        }
    }

    $blocked = $u !== null && ! $u->isAccountActive();
    $account = match (true) {
        $u === null => 'Account gone',
        ! $blocked => 'Active',
        strtoupper((string) $u->status) === 'BANNED' => 'Closed',
        strtoupper((string) $u->status) === 'DELETED' => 'Erased',
        default => 'Suspended'.($u->suspended_until ? ' until '.$u->suspended_until->format('j M') : ''),
    };

    $bookings = $u === null ? collect() : \App\Models\Booking::query()
        ->with(['event:id,title', 'venue:id,name'])
        ->where('user_id', $u->id)
        ->latest('id')->limit(3)->get();
    $bookingTotal = $u === null ? 0 : \App\Models\Booking::query()->where('user_id', $u->id)->count();

    $pinned = $u === null ? null : \App\Models\UserNote::query()->where('user_id', $u->id)->where('is_pinned', true)->latest('id')->first();
    $openReports = $u === null ? 0 : \App\Models\PlayerReport::query()->where('reported_id', $u->id)->where('status', 'open')->count();
    $otherChats = $u === null ? 0 : \App\Models\SupportThread::query()->where('user_id', $u->id)->whereKeyNot($thread->id)->count();

    $profileUrl = null;
    if ($u !== null && \App\Filament\Resources\AppUsers\AppUserResource::canView($u)) {
        try {
            $profileUrl = \App\Filament\Resources\AppUsers\AppUserResource::getUrl('view', ['record' => $u]);
        } catch (\Throwable) {
            $profileUrl = null;
        }
    }
    $bookingsUrl = $u ? route('filament.control.events.resources.bookings.index', ['tableFilters' => ['user_id' => ['value' => $u->id]]]) : null;
    $chatsUrl = $u ? route('filament.control.resources.support-threads.index', ['tableFilters' => ['user_id' => ['value' => $u->id]]]) : null;
    $inr = fn ($v): string => '₹'.number_format((float) $v);
@endphp
<div class="stc-user">
    <div class="stc-user__top">
        <img src="{{ $src }}" alt="" class="stc-user__av">
        <div>
            <div class="stc-user__name">{{ $name }}</div>
            @if ($u?->created_at)
                <div class="stc-user__since">On Haraan since {{ $u->created_at->format('M Y') }}</div>
            @endif
        </div>
    </div>

    <dl class="stc-user__rows">
        <div class="stc-user__row"><dt>Account</dt><dd @class(['stc-red' => $blocked])>{{ $account }}</dd></div>
        @if ($blocked && $u?->suspension_reason)
            <div class="stc-user__row"><dt>Why</dt><dd>{{ $u->suspension_reason }}</dd></div>
        @endif
        <div class="stc-user__row"><dt>Plan</dt><dd>{{ $plan ?? 'Free' }}</dd></div>
        @if ($u?->phone)
            <div class="stc-user__row"><dt>Phone</dt><dd>{{ $u->phone }}</dd></div>
        @endif
        @if ($email)
            <div class="stc-user__row"><dt>Email</dt><dd>{{ $email }}</dd></div>
        @endif
        @if ($openReports > 0)
            <div class="stc-user__row"><dt>Reports about them</dt><dd class="stc-red">{{ $openReports }} open</dd></div>
        @endif
    </dl>

    @if ($pinned)
        <div class="stc-note">
            <p class="stc-sub">Pinned note</p>
            <p class="stc-note__title">{{ $pinned->title }}</p>
            <p class="stc-note__body">{{ \Illuminate\Support\Str::limit((string) $pinned->content, 220) }}</p>
        </div>
    @endif

    <div>
        <p class="stc-sub">Bookings @if ($bookingTotal > 0)<span>{{ $bookingTotal }}</span>@endif</p>
        @forelse ($bookings as $b)
            <div class="stc-bk">
                <div class="stc-bk__what">{{ $b->event?->title ?? $b->venue?->name ?? 'Booking' }}</div>
                <div class="stc-bk__meta">
                    #{{ $b->id }}@if ($b->ticket_code) · {{ $b->ticket_code }}@endif
                    · {{ ucfirst(strtolower(str_replace('_', ' ', (string) $b->status))) }}
                    · {{ $inr($b->total_amount) }}
                    · {{ $b->created_at?->format('j M') }}
                </div>
            </div>
        @empty
            <p class="stc-none">No bookings.</p>
        @endforelse
    </div>

    <div class="stc-links">
        @if ($profileUrl)<a href="{{ $profileUrl }}">Profile</a>@endif
        @if ($bookingTotal > 0 && $bookingsUrl)<a href="{{ $bookingsUrl }}">All bookings</a>@endif
        @if ($otherChats > 0 && $chatsUrl)<a href="{{ $chatsUrl }}">{{ $otherChats }} other {{ \Illuminate\Support\Str::plural('conversation', $otherChats) }}</a>@endif
    </div>
</div>
<style>
    .stc-red { color:var(--danger-600) !important; }
    .stc-sub { display:flex; gap:6px; font-size:.72rem; font-weight:600; letter-spacing:.04em; text-transform:uppercase; color:var(--gray-500); margin-bottom:6px; }
    .stc-sub span { color:var(--gray-400); font-weight:500; }
    .stc-note { border-top:1px solid var(--gray-100); padding-top:12px; }
    .stc-note__title { font-size:.84rem; font-weight:600; color:var(--gray-900); }
    .stc-note__body { font-size:.82rem; color:var(--gray-600); margin-top:2px; white-space:pre-line; }
    .stc-bk { padding:7px 0; border-top:1px solid var(--gray-100); }
    .stc-bk__what { font-size:.84rem; color:var(--gray-900); overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
    .stc-bk__meta { font-size:.76rem; color:var(--gray-500); margin-top:1px; }
    .stc-none { font-size:.82rem; color:var(--gray-400); }
    .stc-links { display:flex; flex-wrap:wrap; gap:4px 14px; font-size:.82rem; border-top:1px solid var(--gray-100); padding-top:12px; }
    .stc-links a { color:var(--primary-600); }
    .stc-links a:hover { text-decoration:underline; text-underline-offset:3px; }
    .dark .stc-note__title, .dark .stc-bk__what { color:#fff; }
    .dark .stc-note, .dark .stc-bk, .dark .stc-links { border-color:rgba(255,255,255,.08); }
</style>
