<x-filament-widgets::widget>
    <style>
        .uh{display:flex;flex-wrap:wrap;align-items:baseline;gap:4px 0;padding:2px 0 4px}
        .uh a{display:inline-flex;align-items:baseline;gap:6px;padding:2px 18px;color:#475569;font-size:13px;text-decoration:none;border-left:1px solid #e2e8f0}
        .uh a:first-child{padding-left:0;border-left:0}
        .uh a:hover .uh-n{text-decoration:underline;text-underline-offset:4px}
        .uh-n{font-size:20px;font-weight:650;color:#0f172a;font-variant-numeric:tabular-nums;letter-spacing:-.01em}
        .uh a.uh--alert .uh-n{color:#b91c1c}
        .dark .uh a{color:#94a3b8;border-left-color:rgba(255,255,255,.1)}
        .dark .uh-n{color:#f1f5f9}
        .dark .uh a.uh--alert .uh-n{color:#f87171}
    </style>
    <nav class="uh" aria-label="User figures">
        @foreach ($items as [$label, $n, $href, $alert])
            <a href="{{ $href }}" @class(['uh--alert' => $alert])><span class="uh-n">{{ number_format($n) }}</span>{{ $label }}</a>
        @endforeach
    </nav>
</x-filament-widgets::widget>
