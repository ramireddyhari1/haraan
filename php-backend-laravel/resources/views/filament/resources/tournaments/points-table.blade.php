<x-filament-widgets::widget>
    @if ($show)
        <style>
            .pt{border:1px solid #e2e8f0;border-radius:12px;background:#fff;overflow:hidden}
            .pt-h{font-size:11px;letter-spacing:.06em;text-transform:uppercase;color:#64748b;font-weight:600;padding:12px 16px 4px}
            .pt table{width:100%;border-collapse:collapse;font-size:13.5px}
            .pt th{font-size:11px;letter-spacing:.06em;text-transform:uppercase;color:#64748b;text-align:right;padding:6px 12px;font-weight:600}
            .pt th:nth-child(-n+2),.pt td:nth-child(-n+2){text-align:left}
            .pt td{padding:7px 12px;border-top:1px solid #f1f5f9;color:#0f172a;text-align:right;font-variant-numeric:tabular-nums}
            .pt td.pts{font-weight:700}
            .pt .form span{display:inline-block;width:18px;text-align:center;border-radius:4px;font-size:11px;font-weight:700;margin-left:2px}
            .pt .W{background:#dcfce7;color:#166534}.pt .L{background:#fee2e2;color:#991b1b}.pt .T,.pt .N{background:#f1f5f9;color:#475569}
            .dark .pt{background:transparent;border-color:rgba(255,255,255,.1)}
            .dark .pt td{border-top-color:rgba(255,255,255,.06);color:#e2e8f0}
        </style>
        <div class="pt">
            <p class="pt-h">Points table</p>
            <table>
                <thead><tr><th>#</th><th>Team</th><th>P</th><th>W</th><th>L</th><th>T</th><th>NR</th><th>Pts</th><th>NRR</th><th>Form</th></tr></thead>
                <tbody>
                    @foreach ($rows as $i => $r)
                        <tr>
                            <td>{{ $i + 1 }}</td>
                            <td>{{ $r['name'] }}</td>
                            <td>{{ $r['played'] }}</td>
                            <td>{{ $r['won'] }}</td>
                            <td>{{ $r['lost'] }}</td>
                            <td>{{ $r['tied'] }}</td>
                            <td>{{ $r['no_result'] }}</td>
                            <td class="pts">{{ $r['points'] }}</td>
                            <td>{{ $r['nrr'] ?? '-' }}</td>
                            <td class="form">
                                @foreach (array_slice((array) ($r['form'] ?? []), -5) as $f)
                                    <span class="{{ strtoupper(substr((string) $f, 0, 1)) }}">{{ strtoupper(substr((string) $f, 0, 1)) }}</span>
                                @endforeach
                            </td>
                        </tr>
                    @endforeach
                </tbody>
            </table>
        </div>
    @endif
</x-filament-widgets::widget>
