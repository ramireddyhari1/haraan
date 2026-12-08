@extends('site.actionboard-match-layout')
@section('match_content')
@include('site.partials.match-helpers')
@php
    // The app's Squads tab (SquadsTab.kt): one team sheet, both sides on it — home down
    // the left, away down the right, mirrored, so the two XIs read against each other.
    // Members arrive on the detail payload already carrying a photo and blue tick for
    // every entry linked to a real account; guests carry neither, which is the norm here.
    $d = $detail;
    $flag = function (array $m, string ...$keys): bool {
        foreach ($keys as $k) {
            if (filter_var($m[$k] ?? false, FILTER_VALIDATE_BOOLEAN)) return true;
        }
        return false;
    };
    $member = function ($m) use ($flag): ?array {
        // A squad entry is either {id,name,…} or, on older matches, a bare name.
        if (! is_array($m)) {
            $name = trim((string) $m);
            return $name === '' || strtolower($name) === 'null' ? null : ['name' => $name, 'id' => '', 'opens' => false];
        }
        $name = trim((string) ($m['name'] ?? ''));
        if ($name === '') return null;
        $id = trim((string) ($m['id'] ?? ($m['player_id'] ?? '')));
        if (strtolower($id) === 'null') $id = '';
        $username = trim((string) ($m['username'] ?? ''));
        return [
            'name' => $name,
            'id' => $id,
            // Only a real account has a profile to open; a free-hand name is a guest.
            'opens' => $id !== '' && ! $flag($m, 'is_guest', 'isGuest'),
            'photo' => trim((string) ($m['photo'] ?? ($m['avatar'] ?? ''))),
            'verified' => $flag($m, 'is_verified', 'isVerified'),
            'captain' => $flag($m, 'is_captain', 'isCaptain'),
            'vice' => $flag($m, 'is_vice_captain', 'isViceCaptain'),
            'username' => $username !== '' ? $username : null,
        ];
    };
    // Captain first, then vice-captain, then the order the team was picked in.
    $order = function ($raw) use ($member) {
        $list = array_values(array_filter(array_map($member, is_array($raw) ? $raw : [])));
        usort($list, fn ($a, $b) => (($a['captain'] ?? false) ? 0 : (($a['vice'] ?? false) ? 1 : 2))
            <=> (($b['captain'] ?? false) ? 0 : (($b['vice'] ?? false) ? 1 : 2)));
        return $list;
    };
    $home = $order($d['homeSquad'] ?? []);
    $away = $order($d['awaySquad'] ?? []);
    $rows = max(count($home), count($away));
    $t1 = trim((string) ($d['team1Full'] ?? '')) ?: (string) ($d['team1'] ?? '');
    $t2 = trim((string) ($d['team2Full'] ?? '')) ?: (string) ($d['team2'] ?? '');
    $initials = function (string $name): string {
        $parts = preg_split('/\s+/u', trim($name), -1, PREG_SPLIT_NO_EMPTY) ?: [];
        $ini = mb_strtoupper(implode('', array_map(fn ($w) => mb_substr($w, 0, 1), array_slice($parts, 0, 2))));
        return $ini !== '' ? $ini : '?';
    };
@endphp

<div class="sq-wrap">
    @if($rows === 0)
        <div class="sq-empty">Squads aren't added for this match yet.</div>
    @else
        <div class="sq-sheet">
            <div class="sq-head">
                <div class="sq-team">
                    <b>{{ mb_strtoupper($t1) }}</b>
                    <span>{{ count($home) }} player{{ count($home) === 1 ? '' : 's' }}</span>
                </div>
                <div class="sq-team is-end">
                    <b>{{ mb_strtoupper($t2) }}</b>
                    <span>{{ count($away) }} player{{ count($away) === 1 ? '' : 's' }}</span>
                </div>
            </div>
            @for($i = 0; $i < $rows; $i++)
                <div class="sq-row">
                    @foreach([['m' => $home[$i] ?? null, 'end' => false], ['m' => $away[$i] ?? null, 'end' => true]] as $side)
                        @php($m = $side['m'])
                        <div class="sq-cell {{ $side['end'] ? 'is-end' : '' }}">
                            @if($m)
                                @php($tag = $m['captain'] ? 'C' : ($m['vice'] ? 'VC' : null))
                                @php($sub = ! $m['opens'] ? 'Guest' : ($m['username'] ? '@'.$m['username'] : $m['id']))
                                <a class="sq-p {{ $m['opens'] ? '' : 'is-flat' }}"
                                    @if($m['opens']) href="{{ route('site.player.profile', ['player_id' => $m['id']]) }}" @endif>
                                    <span class="sq-face">
                                        @if(($m['photo'] ?? '') !== '')
                                            <img src="{{ $m['photo'] }}" alt="" loading="lazy">
                                        @else
                                            {{ $initials($m['name']) }}
                                        @endif
                                    </span>
                                    <span class="sq-body">
                                        <span class="sq-name-line">
                                            @if($side['end'] && $tag)<i class="sq-tag">{{ $tag }}</i>@endif
                                            <b>{{ $m['name'] }}</b>
                                            @if($m['verified'])
                                                <svg class="sq-tick" viewBox="0 0 24 24" aria-label="Verified"><circle cx="12" cy="12" r="12"/><path d="M6.7 12.5 L10.6 16.1 L17.5 8.6"/></svg>
                                            @endif
                                            @if(! $side['end'] && $tag)<i class="sq-tag">{{ $tag }}</i>@endif
                                        </span>
                                        <span class="sq-sub {{ $m['opens'] ? '' : 'is-muted' }}">{{ $sub }}</span>
                                    </span>
                                </a>
                            @endif
                        </div>
                    @endforeach
                </div>
            @endfor
        </div>
        <p class="sq-note">Tap a player to open their profile.</p>
    @endif
</div>

<style>
.sq-wrap { padding: 12px 12px 72px; }
.sq-empty { text-align: center; color: var(--muted); font-size: 13px; padding: 44px 12px; }
.sq-sheet { background: var(--surface); border: 1px solid var(--border); border-radius: 16px; overflow: hidden; }
.sq-head { display: flex; gap: 12px; padding: 10px 13px; background: rgba(37,99,235,.06); }
.sq-team { flex: 1; min-width: 0; display: flex; flex-direction: column; }
.sq-team.is-end { align-items: flex-end; text-align: right; }
.sq-team b { font-size: 12px; font-weight: 800; letter-spacing: .6px; color: var(--ink); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 100%; }
.sq-team span { font-size: 11px; font-weight: 500; color: var(--muted); }
.sq-row { display: flex; align-items: stretch; border-top: 1px solid var(--border); }
.sq-row:first-of-type { border-top: 0; }
.sq-cell { flex: 1 1 50%; min-width: 0; display: flex; }
.sq-cell.is-end { border-left: 1px solid var(--border); justify-content: flex-end; }
.sq-p { flex: 1; min-width: 0; display: flex; align-items: center; gap: 8px; padding: 9px 10px; text-decoration: none; color: inherit; }
.sq-cell.is-end .sq-p { flex-direction: row-reverse; }
.sq-p:active { background: rgba(15,23,42,.04); }
.sq-p.is-flat:active { background: none; }
.sq-face { width: 34px; height: 34px; flex: 0 0 auto; border-radius: 50%; overflow: hidden; background: #E9EEF7; color: #3B4A63; font-size: 12px; font-weight: 800; display: inline-flex; align-items: center; justify-content: center; }
.sq-face img { width: 100%; height: 100%; object-fit: cover; }
.sq-body { min-width: 0; display: flex; flex-direction: column; }
.sq-cell.is-end .sq-body { align-items: flex-end; text-align: right; }
.sq-name-line { display: flex; align-items: center; gap: 3px; min-width: 0; }
.sq-name-line b { font-size: 13px; font-weight: 600; color: var(--ink); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.sq-tick { width: 12px; height: 12px; flex: 0 0 auto; }
.sq-tick circle { fill: #1D9BF0; }
.sq-tick path { fill: none; stroke: #fff; stroke-width: 2.9; stroke-linecap: round; stroke-linejoin: round; }
.sq-tag { font-style: normal; flex: 0 0 auto; font-size: 9px; font-weight: 800; color: var(--blue); background: rgba(37,99,235,.12); border-radius: 5px; padding: 1px 5px; }
.sq-sub { font-size: 11px; color: var(--blue); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 100%; }
.sq-sub.is-muted { color: var(--muted); }
.sq-note { margin: 10px 4px 0; font-size: 11px; color: var(--muted); }
</style>
@endsection
