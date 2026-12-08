{{--
    One ranked-XP board — the podium, the list under it, and the empty line when the
    scope has nobody yet. A port of MainScreen.kt's LeaderboardPodium +
    LeaderboardListGroup, down to the avatar rules: a player with a cut-out portrait
    stands bare (no circle, like a team sheet), one with only the AI avatar gets it
    inside the ringed circle, and everyone else keeps their initials.

    Rendered both inside the page and on its own by actionBoardBoardJson(), which the
    sport chips call to re-rank the board — so it must not lean on anything the page
    defines. Needs: $rows (collection), $scopeKey ('district'|'state'), $location.
--}}
@php
    $rows = collect($rows ?? []);
    $scopeKey = $scopeKey ?? 'district';
    $location = $location ?? null;

    $abMedals = $abMedals ?? [
        1 => ['grad' => 'linear-gradient(180deg,#F7D774,#D9A520)', 'rim' => '#E3B428', 'ink' => '#6A4B06'],
        2 => ['grad' => 'linear-gradient(180deg,#E6E8EE,#B9BDC9)', 'rim' => '#C3C7D2', 'ink' => '#4A4F5C'],
        3 => ['grad' => 'linear-gradient(180deg,#E8B182,#C07B46)', 'rim' => '#CE8E58', 'ink' => '#5C3517'],
    ];

    // Port of playerColor — stable identity hue per name (JVM String.hashCode).
    $abColor = $abColor ?? function (string $name): string {
        $palette = ['#2563EB', '#6D28D9', '#0D9488', '#15803D', '#B45309', '#334155', '#0E7490', '#7C2D12'];
        $h = 0;
        foreach (preg_split('//u', $name, -1, PREG_SPLIT_NO_EMPTY) as $ch) {
            $h = (int) ((($h * 31) + mb_ord($ch)) % 4294967296);
            if ($h > 2147483647) $h -= 4294967296;
        }
        return $palette[abs($h) % count($palette)];
    };

    $abInitials = $abInitials ?? function (string $name): string {
        $parts = preg_split('/\s+/u', trim($name), -1, PREG_SPLIT_NO_EMPTY);
        return mb_strtoupper(implode('', array_map(fn ($p) => mb_substr($p, 0, 1), array_slice($parts, 0, 2))));
    };

    // The board shows the AI player avatar, never the profile photo — same rule as the
    // app's CrexLeaderboardSection, which maps row.playerAvatar / playerAvatarCut only.
    $abFace = function (array $p): array {
        return [
            'cut' => \App\Support\MediaUrl::resolve($p['player_avatar_cut'] ?? null),
            'photo' => \App\Support\MediaUrl::resolve($p['player_avatar'] ?? null),
        ];
    };

    $abHref = fn (array $p): string => ! empty($p['player_id']) ? '/player/' . $p['player_id'] : '#';

    $top3 = $rows->filter(fn ($r) => ($r['rank'] ?? 99) <= 3)->sortBy('rank')->values();
    $rest = $rows->filter(fn ($r) => ($r['rank'] ?? 0) > 3)->sortBy('rank')->values();
    // Same headings as the app: "All states" / "All districts · <state>", with the bat
    // and ball boards saying what they rank ("Top batters · All states").
    $boardKind = $boardKind ?? 'xp';
    $place = $scopeKey === 'state'
        ? 'All states'
        : ($location ? 'All districts · ' . $location : 'All districts');
    $boardTitle = match ($boardKind) {
        'batting' => 'Top batters · ' . $place,
        'bowling' => 'Top bowlers · ' . $place,
        default => $place,
    };

    // The headline number is whatever the board is ranked BY: total XP on the XP board,
    // the month's runs on the bat board, its wickets on the ball board. The XP those
    // earned moves under it, so the big number always explains the order.
    $abHeadLabel = function (array $p) use ($boardKind): string {
        $n = fn (string $k): int => (int) ($p[$k] ?? 0);

        return match ($boardKind) {
            'batting' => $n('runs') === 1 ? 'Run' : 'Runs',
            'bowling' => $n('wickets') === 1 ? 'Wkt' : 'Wkts',
            default => 'XP',
        };
    };
    $abHead = function (array $p) use ($boardKind): int {
        return (int) match ($boardKind) {
            'batting' => $p['runs'] ?? 0,
            'bowling' => $p['wickets'] ?? 0,
            default => $p['xp'] ?? 0,
        };
    };
    $abSub = function (array $p) use ($boardKind): string {
        $n = fn (string $k): int => (int) ($p[$k] ?? 0);

        // A bowler is read by what he gave away, so the economy leads — it is also what
        // separates two bowlers level on wickets.
        $econ = $p['economy'] ?? null;

        return match ($boardKind) {
            'batting' => $n('balls') . ' balls · ' . $n('xp') . ' Bat XP',
            // A bowler is read by his wickets and what they cost per over — the runs
            // conceded on their own say nothing without the overs, so they are left off
            // (user, 2026-12-09). No recorded overs leaves nothing to rate him by, so
            // that line falls back to the XP those wickets earned.
            'bowling' => $econ !== null
                ? number_format((float) $econ, 2) . ' econ'
                : $n('xp') . ' Ball XP',
            default => $n('matches') > 0 ? $n('matches') . ' matches' : 'XP',
        };
    };
@endphp

@if ($top3->isNotEmpty())
    {{-- Podium — 2nd | 1st | 3rd on metallic pedestals. --}}
    <div class="mab__podium">
        <div class="mab__phead">
            <div>
                <b>{{ $boardTitle }}</b>
                <span class="mab__pfresh"><i></i>Updated just now</span>
            </div>
            <span class="mab__pcount">{{ $rows->count() }} ranked {{ $rows->count() === 1 ? 'player' : 'players' }}</span>
        </div>
        <div class="mab__phair"></div>
        <div class="mab__pslots">
            @foreach ([2, 1, 3] as $rk)
                @php $p = $top3->firstWhere('rank', $rk); @endphp
                @if ($p === null)
                    <div class="mab__pslot"></div>
                @else
                    @php
                        $medal = $abMedals[$rk];
                        $isFirst = $rk === 1;
                        $face = $abFace($p);
                    @endphp
                    <a class="mab__pslot" href="{{ $abHref($p) }}">
                        <span class="mab__pcrown">
                            @if ($isFirst)
                                <svg viewBox="0 0 28 16" fill="#F3CB57"><path d="M0 16 1.7 6.7 7.6 9.6 14 .6l6.4 9 5.9-2.9L28 16z"></path></svg>
                            @endif
                        </span>
                        <span class="mab__pav {{ $isFirst ? 'is-first' : '' }} {{ $face['cut'] ? 'is-cut' : '' }}"
                              style="background: {{ $abColor($p['name']) }}; border-color: {{ $medal['rim'] }}">
                            @if ($face['cut'])
                                <img src="{{ $face['cut'] }}" alt="{{ $p['name'] }}" loading="lazy">
                            @elseif ($face['photo'])
                                <img src="{{ $face['photo'] }}" alt="{{ $p['name'] }}" loading="lazy">
                            @else
                                {{ $abInitials($p['name']) }}
                            @endif
                            <span class="mab__pcoin" style="background: {{ $medal['grad'] }}; color: {{ $medal['ink'] }}">{{ $rk }}</span>
                        </span>
                        <span class="mab__pname {{ $isFirst ? 'is-first' : '' }}">{{ $p['name'] }}</span>
                        <span class="mab__pxp {{ $isFirst ? 'is-first' : '' }}" data-count="{{ $abHead($p) }}">{{ $abHead($p) }}</span>
                        <span class="mab__psub">{{ $abSub($p) }}</span>
                        <span class="mab__pped {{ $isFirst ? 'is-first' : '' }}" style="background: {{ $medal['grad'] }}"><i style="color: {{ $medal['ink'] }}">{{ $rk }}</i></span>
                    </a>
                @endif
            @endforeach
        </div>
    </div>
@endif

@if ($rest->isNotEmpty())
    <div class="mab__list">
        @foreach ($rest as $ri => $p)
            @if ($ri > 0)<div class="mab__gdiv"></div>@endif
            @php $face = $abFace($p); @endphp
            <a class="mab__lrow" href="{{ $abHref($p) }}">
                <span class="mab__lrank">{{ $p['rank'] }}</span>
                <span class="mab__lav {{ $face['cut'] ? 'is-cut' : '' }}" style="background: {{ $abColor($p['name']) }}">
                    @if ($face['cut'])
                        <img src="{{ $face['cut'] }}" alt="{{ $p['name'] }}" loading="lazy">
                    @elseif ($face['photo'])
                        <img src="{{ $face['photo'] }}" alt="{{ $p['name'] }}" loading="lazy">
                    @else
                        {{ $abInitials($p['name']) }}
                    @endif
                </span>
                <span class="mab__lwho">
                    <b>{{ $p['name'] }}</b>
                    <span>{{ $scopeKey === 'state' ? ($p['state'] ?? '') : ($p['district'] ?? '') }}</span>
                </span>
                @if ($boardKind !== 'xp')
                    <span class="mab__lsub">{{ $abSub($p) }}</span>
                @endif
                <span class="mab__lxp"><b>{{ $abHead($p) }}</b><span>{{ $abHeadLabel($p) }}</span></span>
            </a>
        @endforeach
    </div>
@endif

@if ($rows->isEmpty())
    @php
        // Naming the sport matters here (same reasoning as the app's CrexTabEmpty):
        // "no ranked players in Andhra Pradesh" reads as a dead state when it only
        // means nobody has played ranked KABADDI there yet.
        $emptyWhere = $scopeKey === 'state' ? 'India' : ($location ?: 'your state');
        $emptyWho = match ($boardKind) {
            'batting' => 'batters',
            'bowling' => 'bowlers',
            default => trim((string) ($sportLabel ?? '')) . ' players',
        };
        $emptyLine = trim(preg_replace('/\s+/', ' ', 'No ranked ' . $emptyWho . ' in ' . $emptyWhere . ' yet'));
    @endphp
    <div class="mab__empty">{{ $emptyLine }}</div>
@endif
