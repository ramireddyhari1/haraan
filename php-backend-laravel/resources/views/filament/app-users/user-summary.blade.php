<x-filament-widgets::widget>
    <style>
        .us-sum{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));border:1px solid #e2e8f0;border-radius:12px;background:#fff}
        .us-col{padding:14px 18px}
        .us-col + .us-col{border-left:1px solid #e2e8f0}
        .us-h{font-size:11px;letter-spacing:.06em;text-transform:uppercase;color:#64748b;margin:0 0 6px;font-weight:600}
        .us-row{display:flex;justify-content:space-between;gap:12px;padding:7px 0;border-top:1px solid #f1f5f9;font-size:13.5px}
        .us-row:first-of-type{border-top:0}
        .us-k{color:#475569}
        .us-v{text-align:right;color:#0f172a;font-weight:600;font-variant-numeric:tabular-nums}
        .us-sub{display:block;font-weight:400;font-size:12px;color:#64748b}
        .us-att{padding:7px 0 7px 10px;border-top:1px solid #f1f5f9;font-size:13.5px;color:#0f172a}
        .us-att:first-of-type{border-top:0}
        .us-att a{color:inherit;text-decoration:underline;text-decoration-color:#cbd5e1;text-underline-offset:3px}
        .us-att--danger{color:#b91c1c;font-weight:600}
        .us-att--warn::before{content:"";display:inline-block;width:6px;height:6px;border-radius:50%;background:#d97706;margin:0 8px 2px -10px}
        .us-none{font-size:13.5px;color:#94a3b8;padding:7px 0}
        .dark .us-sum{background:transparent;border-color:rgba(255,255,255,.1)}
        .dark .us-col + .us-col{border-left-color:rgba(255,255,255,.1)}
        .dark .us-row,.dark .us-att{border-top-color:rgba(255,255,255,.06)}
        .dark .us-v,.dark .us-att{color:#e2e8f0}
        .dark .us-k{color:#94a3b8}
        .dark .us-att--danger{color:#f87171}
        @media (max-width: 900px){.us-sum{grid-template-columns:1fr}.us-col + .us-col{border-left:0;border-top:1px solid #e2e8f0}}
    </style>

    <div class="us-sum">
        <div class="us-col">
            <p class="us-h">Money</p>
            @foreach ($money as [$k, $v, $sub])
                <div class="us-row"><span class="us-k">{{ $k }}</span><span class="us-v">{{ $v }}@if($sub)<span class="us-sub">{{ $sub }}</span>@endif</span></div>
            @endforeach
        </div>

        <div class="us-col">
            <p class="us-h">Play</p>
            @foreach ($play as [$k, $v, $sub])
                <div class="us-row"><span class="us-k">{{ $k }}</span><span class="us-v">{{ $v }}@if($sub)<span class="us-sub">{{ $sub }}</span>@endif</span></div>
            @endforeach
        </div>

        <div class="us-col">
            <p class="us-h">Needs attention</p>
            @forelse ($attention as [$tone, $line, $detail, $url])
                <div class="us-att us-att--{{ $tone }}">
                    @if ($url)<a href="{{ $url }}">{{ $line }}</a>@else{{ $line }}@endif
                    @if ($detail)<span class="us-sub">{{ $detail }}</span>@endif
                </div>
            @empty
                <div class="us-none">Nothing open.</div>
            @endforelse
        </div>
    </div>
</x-filament-widgets::widget>
