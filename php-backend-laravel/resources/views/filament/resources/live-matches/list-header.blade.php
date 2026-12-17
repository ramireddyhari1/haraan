@php
    /** @var list<array{key:string,label:string,count:?int,alert:bool}> $views */
@endphp
<header class="mvx-head">
    <h1 class="mvx-title">Matches</h1>
    <nav class="mvx-views" aria-label="Views">
        @foreach ($views as $v)
            <button type="button" wire:click="$set('activeTab', '{{ $v['key'] }}')"
                @class(['mvx-view', 'is-active' => $active === $v['key'], 'is-alert' => $v['alert'] && ($v['count'] ?? 0) > 0])>
                @if ($v['count'] !== null)<span class="mvx-n">{{ number_format($v['count']) }}</span>@endif
                {{ $v['label'] }}
            </button>
        @endforeach
    </nav>
</header>
<style>
    .fi-resource-list-records-page .fi-sc-tabs { display:none; }
    .mvx-head { padding:4px 2px 2px; }
    .mvx-title { font-size:1.6rem; line-height:1.2; font-weight:700; letter-spacing:-.02em; color:var(--gray-950); }
    .mvx-views { display:flex; flex-wrap:wrap; gap:6px 0; margin-top:10px; }
    .mvx-view { display:inline-flex; align-items:baseline; gap:6px; padding:2px 16px; font-size:13px; color:#475569; border-left:1px solid #e2e8f0; background:none; cursor:pointer; }
    .mvx-view:first-child { padding-left:0; border-left:0; }
    .mvx-n { font-size:19px; font-weight:650; color:#0f172a; font-variant-numeric:tabular-nums; }
    .mvx-view.is-alert .mvx-n { color:#b91c1c; }
    .mvx-view.is-active { color:#0f172a; font-weight:600; text-decoration:underline; text-underline-offset:6px; text-decoration-thickness:2px; }
    .mvx-view:hover { color:#0f172a; }
    .dark .mvx-title, .dark .mvx-n, .dark .mvx-view.is-active { color:#f1f5f9; }
    .dark .mvx-view { color:#94a3b8; border-left-color:rgba(255,255,255,.1); }
    .mvx-state-stuck { color:#b91c1c; font-weight:600; }
</style>
