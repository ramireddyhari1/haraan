@php
    /** @var list<array{key:string,label:string,count:?int}> $views */
@endphp
<header class="stx-head">
    <div class="stx-head__top">
        <h1 class="stx-head__title">Support inbox</h1>
        @if (! empty($actions))<x-filament::actions :actions="$actions" />@endif
    </div>
    <nav class="stx-views" aria-label="Views">
        @foreach ($views as $v)
            <button type="button" wire:click="$set('activeTab', '{{ $v['key'] }}')"
                @class(['stx-view', 'is-active' => $active === $v['key'], 'is-alert' => $v['key'] === 'waiting' && ($v['count'] ?? 0) > 0])>
                @if ($v['count'] !== null)<span class="stx-view__n">{{ number_format($v['count']) }}</span>@endif
                {{ $v['label'] }}
            </button>
        @endforeach
    </nav>
</header>

<style>
    /* Filament's tab strip rendered as a stacked box mid-page; the views line above replaces it. */
    .fi-resource-list-records-page .fi-sc-tabs { display:none; }
    .stx-head__top { display:flex; align-items:center; justify-content:space-between; gap:12px; }
    .stx-views { display:flex; flex-wrap:wrap; gap:4px 0; margin-top:10px; }
    .stx-view { display:inline-flex; align-items:baseline; gap:6px; padding:2px 16px; font-size:13px; color:#475569; border-left:1px solid #e2e8f0; background:none; cursor:pointer; }
    .stx-view:first-child { padding-left:0; border-left:0; }
    .stx-view__n { font-size:19px; font-weight:650; color:#0f172a; font-variant-numeric:tabular-nums; }
    .stx-view.is-alert .stx-view__n { color:#b91c1c; }
    .stx-view.is-active { color:#0f172a; font-weight:600; text-decoration:underline; text-underline-offset:6px; text-decoration-thickness:2px; }
    .stx-view:hover { color:#0f172a; }
    .dark .stx-view { color:#94a3b8; border-left-color:rgba(255,255,255,.1); }
    .dark .stx-view__n, .dark .stx-view.is-active { color:#f1f5f9; }
    /* Last-message preview cell */
    .stx-msg { display:flex; flex-direction:column; gap:1px; min-width:280px; max-width:520px; white-space:normal; }
    .stx-msg__topic { font-size:.72rem; color:var(--gray-500); }
    .stx-msg__text { font-size:.85rem; color:var(--gray-600); }
    .stx-msg.is-unread .stx-msg__text { color:var(--gray-950); font-weight:500; }
    .stx-msg__who { color:var(--gray-400); }
    .dark .stx-msg__text { color:var(--gray-300); }
    .dark .stx-msg.is-unread .stx-msg__text { color:#fff; }
    /* Support inbox — scoped to this page via .stx-* classes. */
    .stx-head { display:flex; flex-direction:column; gap:0; padding:4px 2px 2px; }
    .stx-head__title { font-size:1.6rem; line-height:1.2; font-weight:700; letter-spacing:-.02em; color:var(--gray-950); }
    .stx-head__sub { margin-top:6px; font-size:.875rem; color:var(--gray-500); }
    .stx-head__sub strong { color:var(--gray-900); font-weight:600; }
    .stx-head__sub span { margin:0 4px; color:var(--gray-300); }
    .dark .stx-head__title, .dark .stx-head__sub strong { color:#fff; }
    .dark .stx-head__sub { color:var(--gray-400); }

    /* Table chrome: lighter header, tighter rows, hairline separators. */
    .stx-table .fi-ta-header-cell { background:transparent; font-size:.7rem; letter-spacing:.06em; color:var(--gray-400); padding-top:10px; padding-bottom:10px; }
    .stx-table .fi-ta-row { transition:background-color .12s ease; }
    .stx-table .fi-ta-row:hover { background:color-mix(in oklab, var(--primary-500) 4%, transparent); }
    .stx-table .fi-ta-cell { padding-top:12px; padding-bottom:12px; }

    .stx-topic { font-size:.8rem; color:var(--gray-600); }
    .dark .stx-topic { color:var(--gray-300); }

    @media (max-width: 640px) {
        .stx-msg { min-width:0; }
    }
</style>
