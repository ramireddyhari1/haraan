<x-filament-widgets::widget>
    <style>
        .mp{display:grid;grid-template-columns:1fr 1fr 1fr;border:1px solid #e2e8f0;border-radius:12px;background:#fff}
        .mp-col{padding:14px 18px;min-width:0}
        .mp-col + .mp-col{border-left:1px solid #e2e8f0}
        .mp-h{font-size:11px;letter-spacing:.06em;text-transform:uppercase;color:#64748b;margin:0 0 6px;font-weight:600}
        .mp-row{display:flex;justify-content:space-between;gap:10px;padding:7px 0;border-top:1px solid #f1f5f9;font-size:13.5px;color:#0f172a}
        .mp-row:first-of-type{border-top:0}
        .mp-row a{color:inherit;text-decoration:underline;text-decoration-color:#cbd5e1;text-underline-offset:3px}
        .mp-sub{color:#64748b;font-size:12px}
        .mp-num{font-variant-numeric:tabular-nums;color:#334155;white-space:nowrap}
        .mp-hist{display:block;padding:7px 0;border-top:1px solid #f1f5f9;font-size:13.5px;color:#0f172a}
        .mp-hist:first-of-type{border-top:0}
        .mp-none{font-size:13.5px;color:#94a3b8;padding:7px 0}
        .dark .mp{background:transparent;border-color:rgba(255,255,255,.1)}
        .dark .mp-col + .mp-col{border-left-color:rgba(255,255,255,.1)}
        .dark .mp-row,.dark .mp-hist{border-top-color:rgba(255,255,255,.06);color:#e2e8f0}
        .dark .mp-num{color:#cbd5e1}
        @media (max-width: 900px){.mp{grid-template-columns:1fr}.mp-col + .mp-col{border-left:0;border-top:1px solid #e2e8f0}}
    </style>
    <div class="mp">
        @foreach ($sides as $side)
            <div class="mp-col">
                <p class="mp-h">{{ $side['team'] }} · {{ count($side['rows']) }}</p>
                @forelse ($side['rows'] as $p)
                    <div class="mp-row">
                        <span>
                            @if ($p['url'])<a href="{{ $p['url'] }}">{{ $p['name'] }}</a>@else{{ $p['name'] }}@endif
                            @if ($p['role'])<span class="mp-sub"> · {{ $p['role'] }}</span>@endif
                            @if ($p['guest'])<span class="mp-sub"> · guest</span>@endif
                        </span>
                        @if ($p['line'])<span class="mp-num">{{ $p['line'] }}</span>@endif
                    </div>
                @empty
                    <div class="mp-none">No players added.</div>
                @endforelse
            </div>
        @endforeach
        <div class="mp-col">
            <p class="mp-h">What Haraan did</p>
            @forelse ($history as $h)
                <span class="mp-hist">{{ $h['what'] }}<br><span class="mp-sub">{{ $h['who'] }} · {{ $h['when'] }}</span></span>
            @empty
                <div class="mp-none">Nothing yet.</div>
            @endforelse
        </div>
    </div>
</x-filament-widgets::widget>
