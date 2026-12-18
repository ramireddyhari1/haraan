<x-filament-panels::page>
    <style>
        .sc-board{display:flex;flex-wrap:wrap;gap:24px;align-items:baseline;border:1px solid #e2e8f0;border-radius:12px;background:#fff;padding:16px 20px}
        .sc-team{font-size:13px;color:#64748b;font-weight:600;letter-spacing:.02em}
        .sc-big{font-size:26px;font-weight:700;color:#0f172a;font-variant-numeric:tabular-nums;line-height:1.1}
        .sc-sub{font-size:12.5px;color:#64748b}
        .sc-inn{border:1px solid #e2e8f0;border-radius:12px;background:#fff;overflow:hidden}
        .sc-inn + .sc-inn{margin-top:16px}
        .sc-ih{display:flex;justify-content:space-between;gap:12px;padding:12px 16px;border-bottom:1px solid #e2e8f0;background:#f8fafc}
        .sc-ih b{font-size:14px;color:#0f172a}
        .sc-t{width:100%;border-collapse:collapse;font-size:13.5px}
        .sc-t th{font-size:11px;letter-spacing:.06em;text-transform:uppercase;color:#64748b;text-align:left;padding:8px 12px;font-weight:600}
        .sc-t td{padding:6px 12px;border-top:1px solid #f1f5f9;color:#0f172a;vertical-align:middle}
        .sc-t td.num{font-variant-numeric:tabular-nums;white-space:nowrap;color:#334155}
        .sc-t tr.meta td{color:#64748b;background:#fcfcfd}
        .sc-t tr.off td{color:#94a3b8;text-decoration:line-through}
        .sc-t tr.off td.acts{text-decoration:none}
        .sc-chip{display:inline-block;min-width:26px;text-align:center;border-radius:6px;padding:1px 6px;font-weight:600;font-size:12.5px;background:#f1f5f9;color:#0f172a}
        .sc-chip.w{background:#fee2e2;color:#b91c1c}
        .sc-chip.b{background:#dbeafe;color:#1d4ed8}
        .sc-chip.x{background:#fef3c7;color:#92400e}
        .sc-tag{font-size:11px;color:#1d4ed8;margin-left:6px}
        .sc-t td.acts{white-space:nowrap;text-align:right;width:1%}
        .sc-acts{display:flex;gap:4px;justify-content:flex-end;align-items:center}
        .sc-empty{padding:28px 16px;text-align:center;color:#64748b;font-size:14px}
        .dark .sc-board,.dark .sc-inn{background:transparent;border-color:rgba(255,255,255,.1)}
        .dark .sc-ih{background:rgba(255,255,255,.03);border-bottom-color:rgba(255,255,255,.1)}
        .dark .sc-big,.dark .sc-ih b,.dark .sc-t td{color:#e2e8f0}
        .dark .sc-t td{border-top-color:rgba(255,255,255,.06)}
        .dark .sc-t tr.meta td{background:transparent;color:#94a3b8}
        .dark .sc-chip{background:rgba(255,255,255,.08);color:#e2e8f0}
        @media (max-width: 760px){.sc-hide-sm{display:none}}
    </style>

    @php
        $m = $this->match();
    @endphp

    <div class="sc-board">
        <div>
            <div class="sc-team">{{ $m->home_full ?: ($m->home ?: 'Team 1') }}</div>
            <div class="sc-big">{{ (int) $m->home_score }}</div>
        </div>
        <div>
            <div class="sc-team">{{ $m->away_full ?: ($m->away ?: 'Team 2') }}</div>
            <div class="sc-big">{{ (int) $m->away_score }}</div>
        </div>
        <div>
            <div class="sc-team">Now</div>
            <div class="sc-sub">
                @if ($this->isCricket() && $m->score_text){{ $m->score_text }} · {{ $m->overs }} ov · @endif
                {{ \App\Filament\Resources\LiveMatches\LiveMatchResource::stateOf($m)['label'] }}
            </div>
        </div>
    </div>

    @if ($this->isCricket())
        @forelse ($this->innings() as $inn)
            <div class="sc-inn">
                <div class="sc-ih">
                    <b>Innings {{ $inn['innings'] }} · {{ $inn['batting'] }}</b>
                    <span class="sc-sub">{{ $inn['score'] }} · {{ $inn['balls'] }} ov</span>
                </div>
                <table class="sc-t">
                    <thead>
                        <tr>
                            <th>Ball</th>
                            <th>What happened</th>
                            <th class="sc-hide-sm">Facing</th>
                            <th class="sc-hide-sm">Bowling</th>
                            <th>Score</th>
                            <th></th>
                        </tr>
                    </thead>
                    <tbody>
                        @foreach ($inn['rows'] as $r)
                            <tr wire:key="ball-{{ $r['id'] }}" @class(['meta' => ! $r['is_delivery']])>
                                <td class="num">{{ $r['ball'] ?? '' }}</td>
                                <td>
                                    @if ($r['is_delivery'])
                                        @php
                                            $runsVal = (int) ($r['payload']['value'] ?? 0);
                                            $chip = match ($r['type']) { 'wicket' => 'w', 'runs' => in_array($runsVal, [4, 6], true) ? 'b' : '', default => 'x' };
                                            $chipText = match ($r['type']) { 'runs' => (string) $runsVal, 'wicket' => 'W', 'wide' => 'WD', 'noball' => 'NB', 'bye' => 'B', 'legbye' => 'LB', default => '' };
                                        @endphp
                                        <span class="sc-chip {{ $chip }}">{{ $chipText }}</span>
                                    @endif
                                    {{ $r['label'] }}
                                    @if ($r['by_admin'])<span class="sc-tag">edited by Haraan</span>@endif
                                </td>
                                <td class="sc-hide-sm">{{ $r['striker'] }}</td>
                                <td class="sc-hide-sm">{{ $r['bowler'] }}</td>
                                <td class="num">{{ $r['score_after'] }}</td>
                                <td class="acts"><div class="sc-acts">
                                    @if ($r['type'] !== 'start')
                                        {{ ($this->addBallAction)(['before' => $r['id']]) }}
                                    @endif
                                    @if ($r['is_delivery'])
                                        {{ ($this->editBallAction)(['id' => $r['id']]) }}
                                    @endif
                                    {{ ($this->removeBallAction)(['id' => $r['id']]) }}
                                </div></td>
                            </tr>
                        @endforeach
                    </tbody>
                </table>
            </div>
        @empty
            <div class="sc-inn"><div class="sc-empty">
                No balls in the log yet — the scorer's toss and openers start it.
                @unless ($this->hasLog()) Use "Set the score by hand" for a match never scored in the app. @endunless
            </div></div>
        @endforelse
    @else
        <div class="sc-inn">
            <div class="sc-ih">
                <b>Event log · {{ ucfirst(str_replace('_', ' ', (string) $m->sport)) }}</b>
                <span class="sc-sub">Crossed-out events don't count</span>
            </div>
            @php
                $events = $this->events();
            @endphp
            @if ($events->isEmpty())
                <div class="sc-empty">Nothing recorded yet.</div>
            @else
                <table class="sc-t">
                    <thead>
                        <tr><th>#</th><th>What happened</th><th>For</th><th class="sc-hide-sm">When</th><th>Score</th><th></th></tr>
                    </thead>
                    <tbody>
                        @foreach ($events as $e)
                            <tr wire:key="ev-{{ $e->id }}" @class(['off' => $e->isUndone()])>
                                <td class="num">{{ $e->sequence }}</td>
                                <td>
                                    {{ $e->headline() }}@if ($e->detail && $e->kind === 'point') <span class="sc-sub">· {{ str_replace('_', ' ', $e->detail) }}</span>@endif
                                    @if ($e->note === 'Added by Haraan')<span class="sc-tag">added by Haraan</span>@endif
                                </td>
                                <td>{{ $e->side === 'away' ? ($m->away ?: 'Team 2') : ($e->side === 'home' ? ($m->home ?: 'Team 1') : '') }}</td>
                                <td class="sc-hide-sm sc-sub">{{ $e->minute !== null ? $e->minute."'" : '' }} {{ $e->created_at ? \App\Support\BusinessClock::local($e->created_at)->format('g:i A') : '' }}</td>
                                <td class="num">@if (! $e->isUndone() && $e->home_score !== null){{ $e->home_score }}–{{ $e->away_score }}@endif</td>
                                <td class="acts"><div class="sc-acts">
                                    @if ($e->isUndone())
                                        {{ ($this->restoreEventAction)(['id' => $e->id]) }}
                                    @else
                                        {{ ($this->addEventAction)(['after' => $e->sequence]) }}
                                        {{ ($this->removeEventAction)(['id' => $e->id]) }}
                                    @endif
                                </div></td>
                            </tr>
                        @endforeach
                    </tbody>
                </table>
            @endif
        </div>
    @endif
</x-filament-panels::page>
