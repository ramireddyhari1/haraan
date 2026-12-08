@extends('site.actionboard-match-layout')
@section('match_content')
@include('site.partials.match-helpers')
@php
    // The app's Live tab (LiveTab.kt), card for card: chase tracker, the live action card
    // (crease + bowler + this over), the over-by-over log, then the win-chance bar.
    $d = $detail;
    $isLive = (bool) ($d['isLive'] ?? false);
    $cards = is_array($d['inningsCards'] ?? null) ? $d['inningsCards'] : [];

    $striker = trim((string) ($d['striker'] ?? ''));
    $nonStriker = trim((string) ($d['nonStriker'] ?? ''));
    $strikerRB = hrn_parse_rb($d['strikerStats'] ?? '');
    $nonStrikerRB = hrn_parse_rb($d['nonStrikerStats'] ?? '');
    $bowler = trim((string) ($d['bowler'] ?? ''));
    $bowlerStats = trim((string) ($d['bowlerStats'] ?? ''));
    $thisOver = is_array($d['thisOver'] ?? null) ? $d['thisOver'] : [];
    $recentOvers = is_array($d['recentOvers'] ?? null) ? $d['recentOvers'] : [];
    $overLog = is_array($d['overLog'] ?? null) ? $d['overLog'] : [];
    $partnership = $d['partnership'] ?? null;

    // Squad lookup, so the crease can show a face and open a profile — the app's
    // liveAvatarFor(): exact name first, then a prefix match either way, since the
    // scorer stores a short name where the squad holds the full one.
    $squad = array_merge(
        is_array($d['homeSquad'] ?? null) ? $d['homeSquad'] : [],
        is_array($d['awaySquad'] ?? null) ? $d['awaySquad'] : [],
    );
    $findPlayer = function (?string $name) use ($squad): ?array {
        $key = trim(rtrim(trim((string) $name), '*'));
        if ($key === '') return null;
        $exact = null; $loose = null;
        foreach ($squad as $m) {
            if (! is_array($m)) continue;
            $n = trim((string) ($m['name'] ?? ''));
            if ($n === '') continue;
            if (mb_strtolower($n) === mb_strtolower($key)) { $exact = $m; break; }
            if ($loose === null && (stripos($n, $key) === 0 || stripos($key, $n) === 0)) $loose = $m;
        }
        return $exact ?? $loose;
    };
    // The background-free cut-out sits on the white card; the full avatar only if that is missing.
    $avatarOf = function (?array $m): string {
        if ($m === null) return '';
        $cut = trim((string) ($m['player_avatar_cut'] ?? ''));
        return $cut !== '' ? $cut : trim((string) ($m['player_avatar'] ?? ''));
    };
    $profileOf = function (?array $m): ?string {
        if ($m === null) return null;
        $id = trim((string) ($m['id'] ?? ''));
        if ($id === '' || strtolower($id) === 'null' || filter_var($m['is_guest'] ?? false, FILTER_VALIDATE_BOOLEAN)) return null;
        return route('site.player.profile', ['player_id' => $id]);
    };

    // Chase tracker — once a 2nd innings is underway, show target, both tracks and the rates.
    $showChase = $isLive && count($cards) >= 2;
    $chaseData = null;
    if ($showChase) {
        $first = $cards[0]; $chase = end($cards);
        $target = (int) ($first['runs'] ?? 0) + 1;
        $maxOvers = 20;
        if (preg_match('/(\d+)/', (string) ($d['formatLabel'] ?? ''), $mm) && (int) $mm[1] > 0) $maxOvers = (int) $mm[1];
        $ov = explode('.', (string) ($chase['overs'] ?? '0.0'));
        $ballsBowled = ((int) ($ov[0] ?? 0)) * 6 + ((int) ($ov[1] ?? 0));
        $totalBalls = $maxOvers * 6;
        $ballsLeft = max($totalBalls - $ballsBowled, 0);
        $need = max($target - (int) ($chase['runs'] ?? 0), 0);
        $crr = $ballsBowled > 0 ? (int) ($chase['runs'] ?? 0) * 6 / $ballsBowled : 0.0;
        $rrr = $ballsLeft > 0 ? $need * 6 / $ballsLeft : null;
        // True from the two rates alone: scoring faster than they need to, or not.
        $ahead = $rrr !== null && $ballsBowled > 0 && $crr >= $rrr;
        $chaseData = compact('chase', 'target', 'ballsBowled', 'totalBalls', 'ballsLeft', 'need', 'crr', 'rrr', 'ahead');
    }

    // Win chance — only when it's not the flat 50/50 default.
    $pct = (int) round(((float) ($d['winProbTeam1'] ?? 0.5)) * 100);
    $showWin = $isLive && $pct !== 50 && count($cards) >= 1;

    $last3 = array_slice($recentOvers, -3);
@endphp

@if($showChase && $chaseData)
    @php
        $c = $chaseData;
    @endphp
    <div class="mdx-card lv-chase">
        {{-- The equation, said the way a commentator says it. --}}
        <p class="lv-eq">
            <b>{{ $c['chase']['battingName'] ?? '' }}</b> need
            <strong>{{ $c['need'] }}</strong> {{ $c['need'] === 1 ? 'run' : 'runs' }} from
            <strong>{{ $c['ballsLeft'] }}</strong> {{ $c['ballsLeft'] === 1 ? 'ball' : 'balls' }}
        </p>
        <div class="lv-track">
            <span class="lv-track-k">Runs</span>
            <span class="lv-rail"><i style="width: {{ $c['target'] > 0 ? min(100, round((int) ($c['chase']['runs'] ?? 0) * 100 / $c['target'])) : 0 }}%; background: var(--blue);"></i></span>
            <span class="lv-track-v"><b>{{ (int) ($c['chase']['runs'] ?? 0) }}</b> / {{ $c['target'] }}</span>
        </div>
        <div class="lv-track">
            <span class="lv-track-k">Balls</span>
            <span class="lv-rail"><i style="width: {{ $c['totalBalls'] > 0 ? min(100, round($c['ballsBowled'] * 100 / $c['totalBalls'])) : 0 }}%; background: #94A3B8;"></i></span>
            <span class="lv-track-v"><b>{{ $c['ballsBowled'] }}</b> / {{ $c['totalBalls'] }}</span>
        </div>
        <div class="mdx-divider"></div>
        <div class="lv-rates">
            <span class="lv-rate"><em>CRR</em><b>{{ number_format($c['crr'], 2) }}</b></span>
            <span class="lv-rate"><em>REQ</em><b>{{ $c['rrr'] !== null ? number_format($c['rrr'], 2) : '—' }}</b></span>
            @if($c['rrr'] !== null && $c['ballsBowled'] > 0)
                <span class="lv-pace {{ $c['ahead'] ? 'is-ahead' : 'is-behind' }}">
                    <i></i>{{ $c['ahead'] ? 'Ahead of the rate' : 'Behind the rate' }}
                </span>
            @endif
        </div>
    </div>
@endif

{{-- Live action card: who is in, who is bowling, how this over has gone. --}}
<div class="mdx-card">
    <div class="mdx-bat-head">
        <span class="h-name">BATTING</span>
        <span class="mdx-col-rb">R (B)</span>
        <span class="mdx-col-sr">SR</span>
    </div>

    @foreach([['name' => $striker, 'rb' => $strikerRB, 'on' => true], ['name' => $nonStriker, 'rb' => $nonStrikerRB, 'on' => false]] as $bat)
        @continue($bat['name'] === '')
        @php
            $m = $findPlayer($bat['name']);
        @endphp
        @php
            $href = $profileOf($m);
        @endphp
        <a class="mdx-bat-line lv-bat" @if($href) href="{{ $href }}" @endif>
            <span class="b-name">
                @php
                    $av = $avatarOf($m);
                @endphp
                @if($av !== '')
                    <img class="lv-face" src="{{ $av }}" alt="" loading="lazy">
                @else
                    @include('site.partials.live-avatar')
                @endif
                <span class="mdx-bat-name {{ $bat['on'] ? 'striker' : '' }}">{{ $bat['name'] }}{{ $bat['on'] ? '*' : '' }}</span>
            </span>
            <span class="mdx-bat-rb">{{ $bat['rb']['runs'] }} ({{ $bat['rb']['balls'] }})</span>
            <span class="mdx-bat-sr">{{ hrn_sr($bat['rb']['runs'], $bat['rb']['balls']) }}</span>
        </a>
    @endforeach

    @if($partnership && ((int)($partnership['runs']??0) > 0 || (int)($partnership['balls']??0) > 0))
        <div class="mdx-row" style="margin-top:7px;">
            <span class="mdx-muted" style="font-size:11px;font-weight:600;">Partnership</span>
            <span style="font-size:13px;font-weight:700;">{{ (int)$partnership['runs'] }} ({{ (int)$partnership['balls'] }})</span>
        </div>
    @endif

    @if($striker !== '' || $bowler !== '')<div class="mdx-divider"></div>@endif

    @if($bowler !== '')
        @php
            $bm = $findPlayer($bowler);
        @endphp
        @php
            $bhref = $profileOf($bm);
        @endphp
        <a class="mdx-row lv-bowl" @if($bhref) href="{{ $bhref }}" @endif>
            <span class="lv-bowl-l">
                @php
                    $bav = $avatarOf($bm);
                @endphp
                @if($bav !== '')
                    <img class="lv-face" src="{{ $bav }}" alt="" loading="lazy">
                @else
                    @include('site.partials.live-avatar')
                @endif
                <span class="mdx-sec-title">BOWLER</span>
            </span>
            <span style="font-size:13px;"><b style="font-weight:700;">{{ $bowler }}</b>@if($bowlerStats!=='')<span class="mdx-muted">&nbsp; {{ $bowlerStats }}</span>@endif</span>
        </a>
    @endif

    @if(count($thisOver) > 0)
        <div class="mdx-divider"></div>
        <div class="mdx-row">
            <span class="mdx-sec-title">THIS OVER</span>
            <span style="display:flex;gap:6px;flex-wrap:wrap;justify-content:flex-end;">
                @foreach($thisOver as $ball)
                    <span class="mdx-chip {{ hrn_ball_kind($ball) }} {{ mb_strlen(trim((string) $ball)) > 2 ? 'wide' : '' }}">{{ strtoupper($ball) === 'W' ? 'W' : $ball }}</span>
                @endforeach
            </span>
        </div>
    @endif
</div>

{{-- Over by over: every over of the innings, newest first — the app's OverLogRow. --}}
@if(count($overLog) > 0)
    <h2 class="lv-h">Recent overs</h2>
    @foreach($overLog as $o)
        @php
            $ob = $findPlayer($o['bowler'] ?? '');
        @endphp
        @php
            $ohref = $profileOf($ob);
        @endphp
        {{-- The over belongs to its bowler: tapping it opens theirs. --}}
        <a class="lv-over" @if($ohref) href="{{ $ohref }}" @endif>
            <span class="lv-over-no">
                <b>Ov {{ (int) ($o['over'] ?? 0) }}</b>
                @if(trim((string) ($o['score'] ?? '')) !== '')<em>{{ $o['score'] }}</em>@endif
            </span>
            <span class="lv-over-mid">
                @php
                    $who = trim((string) ($o['bowler'] ?? ''));
                @endphp
                @php
                    $bats = is_array($o['batters'] ?? null) ? array_filter(array_map('trim', $o['batters'])) : [];
                @endphp
                @if($who !== '' || $bats)
                    <em class="lv-over-who">@if($who !== '')<b>{{ $who }}</b>@if($bats) to @endif @endif{{ implode(', ', $bats) }}</em>
                @endif
                <span class="lv-over-balls">
                    @foreach((is_array($o['balls'] ?? null) ? $o['balls'] : []) as $b)
                        <i class="lv-ob {{ hrn_ball_kind($b) }}">{{ strtoupper(trim((string) $b)) === '0' ? '•' : $b }}</i>
                    @endforeach
                </span>
            </span>
            <span class="lv-over-runs"><b>{{ (int) ($o['runs'] ?? 0) }}</b><em>Runs</em></span>
        </a>
    @endforeach
@elseif(count($last3) > 0)
    <div class="mdx-card">
        <div class="mdx-sec-title">RECENT OVERS</div>
        @foreach(array_reverse($last3) as $ov)
            <div class="lv-ro">
                <span class="lv-ro-no"><em>OVER</em><b>{{ $ov['label'] ?? '—' }}</b></span>
                <span class="lv-ro-balls">
                    @forelse((is_array($ov['balls'] ?? null) ? $ov['balls'] : []) as $b)
                        <i class="mdx-chip {{ hrn_ball_kind($b) }}">{{ strtoupper(trim((string) $b)) === '0' ? '•' : $b }}</i>
                    @empty
                        <span class="mdx-muted">—</span>
                    @endforelse
                </span>
                <span class="lv-ro-runs"><b>{{ (int) ($ov['runs'] ?? 0) }}</b><em>{{ (int) ($ov['runs'] ?? 0) === 1 ? 'run' : 'runs' }}</em></span>
            </div>
        @endforeach
    </div>
@endif

@if($showWin)
    @php
        $winner = $pct >= 50 ? ($d['team1'] ?? '') : ($d['team2'] ?? '');
        $shown = $pct >= 50 ? $pct : 100 - $pct;
    @endphp
    <div class="mdx-card">
        <div class="mdx-row" style="align-items:flex-end;">
            <div><span style="color:var(--blue);font-weight:900;font-size:18px;">{{ $shown }}%</span> <span style="font-weight:700;font-size:14px;">{{ $winner }} Win Chance</span></div>
            <span class="mdx-muted" style="font-size:11px;">After {{ $d['overs'] ?? '' }} ov</span>
        </div>
        <div class="mdx-winbar"><i style="width: {{ max($pct, 100 - $pct) }}%;"></i></div>
    </div>
@endif

@if($striker === '' && count($thisOver) === 0 && count($recentOvers) === 0 && count($overLog) === 0)
    <div class="mdx-card"><div class="mdx-empty">Live figures appear here once scoring starts.</div></div>
@endif

<style>
/* The AI player avatar, big and cut out on the white card: no ring, no circle, no
   background — exactly how LiveTab.kt's LiveAvatar draws it. */
.lv-face { width: 46px; height: 46px; flex: 0 0 auto; object-fit: contain; display: block; }
.lv-bat, .lv-bowl, .lv-over { color: inherit; text-decoration: none; }
.lv-bat { margin-top: 7px; }
.lv-bowl-l { display: flex; align-items: center; gap: 10px; min-width: 0; }
.mdx-chip.wide { width: auto; min-width: 24px; border-radius: 12px; padding: 0 6px; font-size: 10px; }

/* Chase tracker */
.lv-eq { margin: 0 0 12px; font-size: 14.5px; color: var(--ink2); }
.lv-eq b { color: var(--ink); font-weight: 800; }
.lv-eq strong { color: var(--ink); font-weight: 900; font-size: 19px; font-variant-numeric: tabular-nums; }
.lv-track { display: flex; align-items: center; gap: 10px; margin-bottom: 9px; }
.lv-track-k { width: 38px; flex: 0 0 auto; font-size: 11px; font-weight: 600; color: var(--muted); }
.lv-rail { flex: 1; height: 6px; border-radius: 3px; background: #E2E8F0; overflow: hidden; }
.lv-rail i { display: block; height: 100%; border-radius: 3px; }
.lv-track-v { min-width: 52px; text-align: right; font-size: 12px; color: var(--muted); font-variant-numeric: tabular-nums; }
.lv-track-v b { color: var(--ink); font-weight: 700; }
.lv-rates { display: flex; align-items: center; gap: 18px; }
.lv-rate em { font-style: normal; font-size: 10px; font-weight: 700; letter-spacing: .6px; color: var(--muted); margin-right: 5px; }
.lv-rate b { font-size: 14px; font-weight: 700; font-variant-numeric: tabular-nums; }
.lv-pace { margin-left: auto; display: inline-flex; align-items: center; gap: 6px; font-size: 12px; font-weight: 600; }
.lv-pace i { width: 7px; height: 7px; border-radius: 50%; background: currentColor; }
.lv-pace.is-ahead { color: var(--green); } .lv-pace.is-behind { color: var(--red); }

/* Over by over */
.lv-h { margin: 14px 0 8px; font-size: 15px; font-weight: 800; color: var(--ink); }
.lv-over { display: flex; align-items: stretch; background: var(--surface); border: 1px solid var(--border); border-radius: 14px; overflow: hidden; margin-bottom: 8px; }
.lv-over-no { width: 70px; flex: 0 0 auto; padding: 11px 0 11px 12px; display: flex; flex-direction: column; justify-content: center; }
.lv-over-no b { font-size: 14px; font-weight: 700; }
.lv-over-no em { font-style: normal; font-size: 12px; color: var(--muted); font-weight: 500; margin-top: 2px; }
.lv-over-mid { flex: 1; min-width: 0; padding: 11px 8px; display: flex; flex-direction: column; justify-content: center; }
.lv-over-who { font-style: normal; font-size: 12px; color: var(--muted); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; margin-bottom: 7px; }
.lv-over-who b { color: var(--ink); font-weight: 600; }
.lv-over-balls { display: flex; gap: 5px; overflow-x: auto; scrollbar-width: none; }
.lv-over-balls::-webkit-scrollbar { display: none; }
/* A ball in the over list: soft tints — red wicket, amber four, green six, grey extras. */
.lv-ob { font-style: normal; min-width: 26px; height: 26px; flex: 0 0 auto; border-radius: 8px; display: inline-flex; align-items: center; justify-content: center; padding: 0 6px; font-size: 12px; font-weight: 700; background: #F1F3F6; color: var(--ink); }
.lv-ob.wicket { background: #FDE8E8; color: #DC2626; }
.lv-ob.six { background: #DCFCE7; color: #15803D; }
.lv-ob.four { background: #FEF3C7; color: #B45309; }
.lv-ob.extra { background: #EEF1F5; color: #475569; font-size: 10px; }
.lv-ob.dot { background: #F5F6F8; color: #9AA3AF; font-size: 15px; }
/* The players' jersey blue (the AI avatars), deepening downwards. */
.lv-over-runs { width: 60px; flex: 0 0 auto; background: linear-gradient(#1E6AD0, #1452A6); color: #fff; display: flex; flex-direction: column; align-items: center; justify-content: center; }
.lv-over-runs b { font-size: 18px; font-weight: 700; }
.lv-over-runs em { font-style: normal; font-size: 11px; opacity: .8; }

/* Recent-overs fallback (no over log yet) */
.lv-ro { display: flex; align-items: center; gap: 10px; padding: 9px 0; border-top: 1px solid var(--border); }
.lv-ro:first-of-type { border-top: 0; }
.lv-ro-no { width: 44px; flex: 0 0 auto; display: flex; flex-direction: column; }
.lv-ro-no em { font-style: normal; font-size: 9px; font-weight: 700; letter-spacing: .6px; color: var(--muted); }
.lv-ro-no b { font-size: 16px; font-weight: 800; }
.lv-ro-balls { flex: 1; display: flex; gap: 5px; overflow-x: auto; scrollbar-width: none; }
.lv-ro-balls::-webkit-scrollbar { display: none; }
.lv-ro-runs { text-align: right; display: flex; flex-direction: column; }
.lv-ro-runs b { font-size: 18px; font-weight: 800; }
.lv-ro-runs em { font-style: normal; font-size: 10px; color: var(--muted); }
</style>
@endsection
