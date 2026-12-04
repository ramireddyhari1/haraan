{{--
    One match card in the ActionBoard feed (the app's LiveFeedGroup row). Shared by the
    Live and Finished tabs so both wear the same card — and so a fix lands on both.

    Expects: $m (a row from PublicWebController::actionBoard's feed) plus the page's
    $abCode / $abColor / $abYetToBat closures. `data-sport` is what the sport chips
    filter on; it carries the wire key ("table_tennis"), never the pretty label.
--}}
@php
    // Batting side on top (LiveFeedGroup) — top row is always the batting one.
    $swap = ($m['battingTeam'] ?? 1) === 2;
    $t1 = $swap ? $m['team2'] : $m['team1'];  $t2 = $swap ? $m['team1'] : $m['team2'];
    $s1 = $swap ? $m['score2'] : $m['score1']; $s2 = $swap ? $m['score1'] : $m['score2'];
    $o1 = $swap ? $m['overs2'] : $m['overs1']; $o2 = $swap ? $m['overs1'] : $m['overs2'];
    $c1 = $abCode($t1); $c2 = $abCode($t2);
    $icon1 = hrn_team_icon($swap ? ($m['team2Logo'] ?? '') : ($m['team1Logo'] ?? ''), $swap ? ($m['team2Emblem'] ?? '') : ($m['team1Emblem'] ?? ''));
    $icon2 = hrn_team_icon($swap ? ($m['team1Logo'] ?? '') : ($m['team2Logo'] ?? ''), $swap ? ($m['team1Emblem'] ?? '') : ($m['team2Emblem'] ?? ''));
    // "Yet to bat" is cricket's word; a football side on 0 has simply not scored.
    $yet2 = ($m['isCricket'] ?? true) && $abYetToBat($s2, $o2);
    $place = $m['locality'] !== '' ? $m['locality'] : (strcasecmp($m['venue'], 'Custom Match') !== 0 ? $m['venue'] : '');
    $loc = implode(' · ', array_filter([$place, $m['district']]));
    // The app's SportBadge + matchFormatLabel: name the sport on the card, and under it
    // only what the badge doesn't already say ("20 Over Match" → "20 overs"; "Football"
    // under a FOOTBALL badge is dropped).
    $sportKey = strtolower((string) ($m['sport'] ?? 'cricket'));
    $sportName = collect($abSports ?? [])->firstWhere(0, $sportKey)[1] ?? ucfirst(str_replace('_', ' ', $sportKey));
    $comp = trim((string) ($m['competition'] ?? ''));
    $fmt = strcasecmp($comp, $sportName) === 0 ? ''
        : (preg_match('/^(\d+)\s*over/i', $comp, $hit) ? $hit[1] . ' overs' : $comp);
    $isDone = (bool) ($m['isFinished'] ?? false);
    // Play stopped by the scorer (rain…): a still amber PAUSED and their reason, as in the app.
    $pause = $m['isLive'] && is_array($m['paused'] ?? null) ? $m['paused'] : null;
    $statusLine = $pause ? 'PAUSED' : ($m['isLive'] ? 'LIVE' : ($m['status'] !== '' ? $m['status'] : 'Scheduled'));
    $statusTone = $pause ? 'is-paused' : ($m['isLive'] ? 'is-live' : (strcasecmp($statusLine, 'Scheduled') === 0 ? 'is-sched' : ''));

    // The app's FriendsPlayingStrip / peoplePlaying(): who on this card the viewer knows,
    // by follow (the web has no phone book). First names keep it to one line; friends past
    // the three the server named still count toward "+N". Nothing at all when nobody is known.
    $pals = array_values(array_filter((array) ($m['friends'] ?? []), fn ($f) => is_array($f) && trim((string) ($f['name'] ?? '')) !== ''));
    $palLine = '';
    if ($pals !== []) {
        $total = max((int) ($m['friendsCount'] ?? 0), count($pals));
        $first = array_map(fn ($f) => strtok(ltrim(trim((string) $f['name']), '@'), ' ') ?: 'Player', $pals);
        $verb = (! $m['isLive'] && $isDone) ? 'played' : ($total === 1 ? 'is playing' : 'are playing');
        $palLine = match (true) {
            $total === 1 => "{$first[0]} {$verb}",
            $total === 2 && count($first) >= 2 => "{$first[0]} and {$first[1]} {$verb}",
            $total === 2 => "{$first[0]} and 1 friend {$verb}",
            count($first) >= 2 => "{$first[0]}, {$first[1]} +" . ($total - 2) . " {$verb}",
            default => "{$first[0]} +" . ($total - 1) . " {$verb}",
        };
    }
@endphp
<a class="mab__match{{ ($m['isFinished'] ?? false) ? ' is-done' : '' }}" data-sport="{{ $m['sport'] ?? 'cricket' }}" href="{{ route('site.gamehub.actionboard.match', ['id' => $m['id']]) }}">
    @if ($palLine !== '')
        <div class="mab__pals">
            <span class="mab__palfaces" aria-hidden="true">
                @foreach (array_slice($pals, 0, 3) as $f)
                    <span class="mab__palface">{{ mb_strtoupper(mb_substr(ltrim(trim((string) $f['name']), '@'), 0, 1)) }}@if (!empty($f['avatar']))<img src="{{ $f['avatar'] }}" alt="" loading="lazy" onerror="this.remove()">@endif</span>
                @endforeach
            </span>
            <span class="mab__palline">{{ $palLine }}</span>
        </div>
        <div class="mab__hair"></div>
    @endif
    <div class="mab__mctx">
        {{-- Admin-featured: a star, not a section. Visible to everyone. --}}
        @if ($m['isFeatured'] ?? false)
            <span class="mab__star" title="Featured by Haraan" aria-label="Featured">
                <svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 2.6l2.9 5.9 6.5.95-4.7 4.58 1.11 6.47L12 17.45 6.19 20.5 7.3 14.03 2.6 9.45l6.5-.95L12 2.6z"></path></svg>
            </span>
        @endif
        @if ($pause)
            <span class="mab__pbars" aria-hidden="true"><i></i><i></i></span>
            <span class="mab__mpaused">PAUSED</span>
        @elseif ($m['isLive'])
            <span class="mab__beacon"><span></span></span>
            <span class="mab__mlive">LIVE</span>
        @else
            {{-- A finished match's result line lives in the right column; up here it
                 crowded out the format and the place. --}}
            <span class="mab__msched">{{ ($m['isFinished'] ?? false) ? 'RESULT' : strtoupper($m['status'] ?: 'SCHEDULED') }}</span>
        @endif
        {{-- Place + district yield (ellipsis); the measured distance never does — it is
             the one thing on this line that decides whether to walk over. --}}
        @php $km = $m['distanceKm'] ?? null; @endphp
        @if ($loc !== '' || $km !== null)
            <span class="mab__mdot"></span>
            <span class="mab__mwhere">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 21s-7-5.5-7-11a7 7 0 0 1 14 0c0 5.5-7 11-7 11z"></path><circle cx="12" cy="10" r="2.5"></circle></svg>
                @if ($loc !== '')<span class="mab__mloc">{{ $loc }}</span>@endif
                @if ($km !== null)<span class="mab__mkm">{{ $loc !== '' ? ' · ' : '' }}{{ $km < 1 ? 'under 1 km' : number_format($km, 1) . ' km' }}</span>@endif
            </span>
        @else
            <span class="mab__mfill"></span>
        @endif
        @if ($m['isMine'])
            <span class="mab__you">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><circle cx="12" cy="8" r="3.4"></circle><path d="M5.5 20a6.5 6.5 0 0 1 13 0"></path></svg>
                YOU
            </span>
        @endif
    </div>
    <div class="mab__hair"></div>
    <div class="mab__mbody">
        <div class="mab__mteams">
            <div class="mab__trow">
                <span class="mab__tlogo {{ $icon1 !== '' ? 'has-img' : '' }}" style="background: {{ $icon1 !== '' ? '#fff' : $abColor($t1) }}">@if($icon1 !== '')<img src="{{ $icon1 }}" alt="{{ $c1 }}" loading="lazy" onerror="this.replaceWith(document.createTextNode('{{ mb_substr($c1,0,3) }}'))">@else{{ mb_substr($c1, 0, 3) }}@endif</span>
                <span class="mab__tname is-bat">{{ $c1 }}</span>
                <span class="mab__tscore is-bat">{{ $s1 }}@if ($o1 !== '')<small>{{ $o1 }}</small>@endif</span>
            </div>
            <div class="mab__trow">
                <span class="mab__tlogo is-dim {{ $icon2 !== '' ? 'has-img' : '' }}" style="background: {{ $icon2 !== '' ? '#fff' : $abColor($t2) }}">@if($icon2 !== '')<img src="{{ $icon2 }}" alt="{{ $c2 }}" loading="lazy" onerror="this.replaceWith(document.createTextNode('{{ mb_substr($c2,0,3) }}'))">@else{{ mb_substr($c2, 0, 3) }}@endif</span>
                <span class="mab__tname is-dim">{{ $c2 }}</span>
                @if ($yet2)
                    <span class="mab__tyet">Yet to bat</span>
                @else
                    <span class="mab__tscore is-dim">{{ $s2 }}@if ($o2 !== '')<small>{{ $o2 }}</small>@endif</span>
                @endif
            </div>
        </div>
        <div class="mab__vdiv"></div>
        <div class="mab__mstat">
            <span class="mab__msport">{!! $abSportSvg($sportKey) !!}{{ strtoupper($sportName) }}</span>
            <b class="{{ $statusTone }}">{{ $statusLine }}</b>
            @if ($pause)<span class="mab__preason">{{ $pause['reason'] }}</span>@elseif ($fmt !== '')<span>{{ $fmt }}</span>@endif
        </div>
    </div>
</a>
