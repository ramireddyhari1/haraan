@extends('site.layout')

@section('content')
@php
    // Career calculations
    $runs = $player->career_runs ?? 0;
    $balls = $player->career_balls ?? 0;
    $matches = $player->career_matches ?? 0;
    $wickets = $player->career_wickets ?? 0;
    $runsConceded = $player->career_runs_conceded ?? 0;

    $oversParts = explode('.', $player->career_overs_bowled ?? '0.0');
    $completedOvers = isset($oversParts[0]) ? (int)$oversParts[0] : 0;
    $ballsBowled = isset($oversParts[1]) ? (int)$oversParts[1] : 0;
    $totalBallsBowled = ($completedOvers * 6) + $ballsBowled;

    $battingSR = $balls > 0 ? number_format(($runs / $balls) * 100, 1) : '0.0';
    $battingAvg = $matches > 0 ? number_format($runs / $matches, 1) : '0.0';
    $bowlingEcon = $totalBallsBowled > 0 ? number_format(($runsConceded / $totalBallsBowled) * 6, 2) : '0.00';

    // Honesty guards — this profile must never invent data it doesn't have. A
    // user with no cricket history was shown fake ranks (#2 / #12 / #248) and a
    // fake "Kadapa, Andhra Pradesh" location, which even contradicted the real
    // zeros above (rank #2 with 0 matches). Show only what's actually set.
    $locBits = array_filter([
        filled($player->district) ? trim($player->district) . ' District' : null,
        filled($player->state) ? trim($player->state) : null,
    ]);
    $locationLine = implode(', ', $locBits);
    $hasAnyRank = filled($player->rank_district) || filled($player->rank_state) || filled($player->rank_country);

    // Recent form scores
    // Last five finished cricket matches this player batted in — real rows, rebuilt from the
    // ball log (the old table held invented runs and is cleared by the 2026-09-16 migration).
    $recentStats = \App\Models\PlayerMatchStat::query()
        ->join('live_matches', 'live_matches.id', '=', 'player_match_stats.match_id')
        ->whereNotNull('live_matches.completed_at')
        ->where('player_match_stats.player_id', $player->player_id)
        ->where('player_match_stats.sport', 'cricket')
        ->where('player_match_stats.balls', '>', 0)
        ->orderByDesc('live_matches.completed_at')
        ->limit(5)
        ->get(['player_match_stats.runs', 'player_match_stats.balls']);

    // Calculate dynamic SVG performance chart coordinates (Oldest to Newest)
    $inningsRuns = [];
    foreach ($recentStats as $st) {
        $inningsRuns[] = $st->runs ?? 0;
    }
    // Pad to 5 values if player has played fewer matches
    while (count($inningsRuns) < 5) {
        array_unshift($inningsRuns, 0);
    }
    $inningsRuns = array_reverse($inningsRuns); // Show oldest to newest
    
    $width = 460;
    $height = 130;
    $padding = 20;
    $maxVal = max(max($inningsRuns), 50); // Scale up to at least 50 runs
    $points = [];
    $areaPoints = [];
    
    // First point for closed area path
    $areaPoints[] = "$padding," . ($height - $padding);
    
    for ($i = 0; $i < 5; $i++) {
        $x = $padding + ($i * ($width - 2 * $padding) / 4);
        $y = $height - $padding - (($inningsRuns[$i] / $maxVal) * ($height - 2 * $padding));
        $points[] = "$x,$y";
        $areaPoints[] = "$x,$y";
    }
    $areaPoints[] = ($width - $padding) . "," . ($height - $padding);
    
    $pointsString = implode(' ', $points);
    $areaPointsString = implode(' ', $areaPoints);

    // Has this player actually done anything yet? A brand-new profile that is
    // nothing but zeros reads as an unfinished template ("looks AI-built"), so
    // the page branches on this and shows an intentional new-player state
    // instead of a wall of 0 / 0.0 / — cells.
    $hasPlayed = $matches > 0 || $runs > 0 || $wickets > 0 || $recentStats->count() > 0;

    $nameParts = preg_split('/\s+/', trim($player->name)) ?: [];
    $firstName = $nameParts[0] ?? $player->name;

    // Self-contained monogram avatar when there's no uploaded photo — an initials
    // chip on a name-derived colour reads far more premium (and never breaks)
    // compared to a generic external clip-art silhouette.
    $firstInit = mb_strtoupper(mb_substr($nameParts[0] ?? '', 0, 1));
    $lastInit  = count($nameParts) > 1 ? mb_strtoupper(mb_substr((string) end($nameParts), 0, 1)) : '';
    $initials  = ($firstInit . $lastInit) ?: '?';
    $monoPalette = ['#00A85A', '#2563EB', '#7C3AED', '#DB2777', '#EA580C', '#0891B2'];
    $monoColor = $monoPalette[abs(crc32($player->name)) % count($monoPalette)];
    $avatarUrl = \App\Support\MediaUrl::resolve($player->avatar);

    // Only the spec cells that are actually filled — we hide the empties rather
    // than print a column of em-dashes.
    $specs = array_filter([
        'Batting Style' => $player->batting_style ?? $player->playing_style ?? null,
        'Bowling Style' => $player->bowling_style ?? null,
        'Primary Role'  => $player->player_role ?? null,
        'Overs Bowled'  => $hasPlayed ? (($player->career_overs_bowled ?? '0.0') . ' ov') : null,
    ], fn ($v) => filled($v));
@endphp

<div class="actionboard-root-theme">
    <!-- Custom Top Navigation Header (Desktop) -->
    <header class="actionboard-desktop-header">
        <div class="actionboard-header-container">
            <a href="{{ route('site.gamehub.actionboard') }}" class="actionboard-logo">
                <span class="logo-pulse"></span>
                ACTIONBOARD
            </a>
            
            <nav class="desktop-menu">
                <a href="{{ route('site.gamehub.actionboard') }}#home" class="menu-link">Home</a>
                <a href="{{ route('site.gamehub.actionboard') }}#live-center" class="menu-link">Live Center</a>
                <a href="{{ route('site.gamehub.actionboard') }}#series-center" class="menu-link">Series</a>
                <a href="{{ route('site.gamehub.actionboard') }}#teams-center" class="menu-link">Teams</a>
                <a href="{{ route('site.gamehub.actionboard') }}#players-center" class="menu-link active">Players</a>
                <a href="{{ route('site.gamehub.actionboard') }}#rankings-center" class="menu-link">Rankings</a>
                <a href="{{ route('site.gamehub.actionboard') }}#news-center" class="menu-link">News</a>
                <a href="{{ route('site.gamehub.actionboard') }}#stats-center" class="menu-link font-accent">Stats Corner</a>
            </nav>
            
            <div class="header-actions">
                <a href="{{ route('site.gamehub') }}" class="action-btn-secondary">Game Hub</a>
                @auth
                    <span class="player-badge">Player ID: #{{ auth()->user()->player_id }}</span>
                    <a href="{{ route('site.gamehub.actionboard.create') }}" class="btn-create-match">Create Match</a>
                @else
                    <button onclick="document.getElementById('loginBtn').click();" class="btn-create-match" style="border:none; cursor:pointer;">Create Match</button>
                @endauth
            </div>
        </div>
    </header>

    <!-- Profile Page Container -->
    <div class="actionboard-profile-main-container">
        <!-- Profile band (same as the app) -->
        @php
            // ── The app's profile band, on the web: same navy, same name split, same sport line.
            $pa = is_array($player->sport_attributes) ? $player->sport_attributes : [];
            $sportKey = strtolower((string) ($player->primary_sport ?: 'cricket'));
            $sportName = ucfirst($sportKey);
            $roleWord = $pa['role'] ?? $player->player_role ?? null;
            $batRaw = trim((string) ($pa['batting'] ?? $player->batting_style ?? $player->playing_style ?? ''));
            $batCode = $batRaw === '' ? null : (str_starts_with(strtolower($batRaw), 'right') ? 'RHB' : (str_starts_with(strtolower($batRaw), 'left') ? 'LHB' : $batRaw));
            $bowlRaw = strtolower(str_replace('-', ' ', trim((string) ($pa['bowling'] ?? $player->bowling_style ?? ''))));
            $bowlCode = null;
            if ($bowlRaw !== '' && ! str_starts_with($bowlRaw, 'doesn') && ! in_array($bowlRaw, ['none', 'no'], true)) {
                $isLeft = str_starts_with($bowlRaw, 'left');
                $side = $isLeft ? 'L' : 'R';
                $bowlCode = match (true) {
                    str_contains($bowlRaw, 'orthodox') => 'SLA',
                    str_contains($bowlRaw, 'chinaman') || str_contains($bowlRaw, 'wrist') => 'SLC',
                    str_contains($bowlRaw, 'off') => $isLeft ? 'SLA' : 'OB',
                    str_contains($bowlRaw, 'leg') => $isLeft ? 'SLC' : 'LB',
                    str_contains($bowlRaw, 'fast') && str_contains($bowlRaw, 'medium') => $side.'FM',
                    str_contains($bowlRaw, 'fast') => $side.'F',
                    str_contains($bowlRaw, 'medium') => $side.'M',
                    default => ucfirst($bowlRaw),
                };
            }
            $ageYrs = null;
            if (filled($player->date_of_birth)) {
                try { $ageYrs = \Carbon\Carbon::parse($player->date_of_birth)->age; } catch (\Throwable) {}
            }
            $bandLine = implode('  ·  ', array_filter([
                $sportName,
                $roleWord,
                $sportKey === 'cricket' ? $batCode : null,
                $sportKey === 'cricket' ? $bowlCode : null,
                $ageYrs ? $ageYrs.' yrs' : null,
            ]));
            $xp = (int) ($player->ranked_xp ?? 0);
            $lvl = 1 + intdiv($xp, 250);
            $tier = $xp >= 5000 ? 'Elite' : ($xp >= 2000 ? 'Pro' : ($xp >= 750 ? 'Rising Player' : ($xp >= 200 ? 'Prospect' : 'Rookie')));
            $bandFirst = count($nameParts) > 1 ? $nameParts[0] : null;
            $bandLast = mb_strtoupper(count($nameParts) > 1 ? implode(' ', array_slice($nameParts, 1)) : ($nameParts[0] ?? $player->name));
            $aiAvatar = \App\Support\MediaUrl::resolve($player->player_avatar ?? null);
            $photoUrl = \App\Support\MediaUrl::resolve($player->avatar);
            $pictures = array_values(array_filter([$aiAvatar, $photoUrl]));
            $profileUrl = url('/player/'.$player->player_id);
            $qrSvg = '';
            try {
                $qrSvg = (new \chillerlan\QRCode\QRCode(new \chillerlan\QRCode\QROptions([
                    'outputType' => 'svg', 'outputBase64' => false, 'addQuietzone' => false,
                    'eccLevel' => \chillerlan\QRCode\Common\EccLevel::H,
                ])))->render($profileUrl);
                $qrSvg = preg_replace('/^<\?xml[^>]*>\s*/', '', $qrSvg);
            } catch (\Throwable) {}
            $headline = $sportKey === 'cricket'
                ? [['Matches', $matches], ['Runs', $runs], ['Wickets', $wickets]]
                : [['Matches', $matches]];
        @endphp

        <section class="pb-card">
            <div class="pb-band">
                <div class="pb-text">
                    @if($bandFirst)<div class="pb-first">{{ $bandFirst }}</div>@endif
                    <h1 class="pb-last">{{ $bandLast }}@if($player->is_verified)<svg class="pb-tick" viewBox="0 0 24 24" aria-label="Verified"><path fill="#5B9BFF" d="M12 1.5l2.6 2 3.3-.3.9 3.2 2.9 1.6-1 3.1 1 3.1-2.9 1.6-.9 3.2-3.3-.3-2.6 2-2.6-2-3.3.3-.9-3.2L2.2 14.2l1-3.1-1-3.1 2.9-1.6.9-3.2 3.3.3z"/><path d="M8 12.3l2.6 2.6L16.2 9.3" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/></svg>@endif</h1>
                    @if($bandLine)<div class="pb-line">{{ $bandLine }}</div>@endif
                    <div class="pb-chips">
                        <span class="pb-lvl">LVL {{ $lvl }}</span>
                        <button type="button" class="pb-share" onclick="document.getElementById('pbShare').showModal()">
                            <svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><circle cx="18" cy="5" r="3"/><circle cx="6" cy="12" r="3"/><circle cx="18" cy="19" r="3"/><line x1="8.6" y1="13.5" x2="15.4" y2="17.5"/><line x1="15.4" y1="6.5" x2="8.6" y2="10.5"/></svg>
                            Share profile
                        </button>
                    </div>
                </div>
                <div class="pb-shot">
                    @if(count($pictures))
                        <div class="pb-pager" id="pbPager">
                            @foreach($pictures as $i => $pic)
                                <img src="{{ $pic }}" alt="{{ $player->name }}{{ $i === 0 && $aiAvatar ? ' — avatar' : '' }}" loading="{{ $i ? 'lazy' : 'eager' }}">
                            @endforeach
                        </div>
                        @if(count($pictures) > 1)
                            <div class="pb-dots" aria-hidden="true">@foreach($pictures as $i => $pic)<i class="{{ $i === 0 ? 'on' : '' }}"></i>@endforeach</div>
                        @endif
                    @else
                        <div class="pb-mono" style="background: {{ $monoColor }}">{{ $initials }}</div>
                    @endif
                </div>
            </div>
            <div class="pb-meta">
                @foreach($headline as [$label, $value])
                    <div class="pb-count"><strong>{{ $value }}</strong><span>{{ $label }}</span></div>
                @endforeach
            </div>
            <div class="pb-sub">
                @if($player->username)<span>{{ '@'.$player->username }}</span>@endif
                @if($locationLine)<span>{{ $locationLine }}</span>@endif
                <span class="pb-id">{{ $player->player_id }}</span>
                @if(filled($player->rank_district))<span class="pb-rank">District #{{ $player->rank_district }}</span>@endif
                @if(filled($player->rank_state))<span class="pb-rank">State #{{ $player->rank_state }}</span>@endif
                @if(filled($player->rank_country))<span class="pb-rank">India #{{ $player->rank_country }}</span>@endif
            </div>
        </section>

        {{-- Share: the same card the app shares — scan the QR or send the link. --}}
        <dialog class="pb-dialog" id="pbShare">
            <div class="pb-dlg-head">
                <strong>Share profile</strong>
                <button type="button" aria-label="Close" onclick="this.closest('dialog').close()">✕</button>
            </div>
            <p class="pb-dlg-sub">Anyone can scan the code or open the link.</p>
            <div class="pb-scard">
                <div class="pb-sband">
                    <div class="pb-stext">
                        <div class="pb-sbrand">Haraan</div>
                        @if($bandFirst)<div class="pb-sfirst">{{ $bandFirst }}</div>@endif
                        <div class="pb-slast">{{ $bandLast }}</div>
                        @if($bandLine)<div class="pb-sline">{{ $bandLine }}</div>@endif
                        <span class="pb-slvl">LVL {{ $lvl }} · {{ $tier }}</span>
                    </div>
                    <div class="pb-sshot">
                        @if(count($pictures))<img src="{{ $pictures[0] }}" alt="">@else<div class="pb-mono" style="background: {{ $monoColor }}">{{ $initials }}</div>@endif
                    </div>
                </div>
                <div class="pb-sstats">
                    @foreach($headline as [$label, $value])
                        <div><strong>{{ $value }}</strong><span>{{ $label }}</span></div>
                    @endforeach
                    <div><strong>{{ filled($player->rank_district) ? '#'.$player->rank_district : '—' }}</strong><span>Rank</span></div>
                </div>
                <div class="pb-sqr">
                    <div class="pb-qrbox">
                        {!! $qrSvg !!}
                        <img class="pb-qrmark" src="{{ asset('images/haraan-mark.png') }}" alt="">
                    </div>
                    <div class="pb-sqrtext">
                        <strong>Scan to see my profile</strong>
                        <span>Matches, stats and trophies on Haraan.</span>
                        @if($player->username)<em>{{ '@'.$player->username }}</em>@endif
                        <small>{{ preg_replace('#^https?://#', '', $profileUrl) }}</small>
                    </div>
                </div>
            </div>
            <div class="pb-dlg-actions">
                <button type="button" class="pb-btn-main" id="pbShareNative">Share</button>
                <div class="pb-dlg-row">
                    <a class="pb-btn" target="_blank" rel="noopener"
                       href="https://wa.me/?text={{ rawurlencode($player->name.' on Haraan — see the profile and stats: '.$profileUrl) }}">WhatsApp</a>
                    <button type="button" class="pb-btn" id="pbCopy">Copy link</button>
                </div>
            </div>
        </dialog>
        <script>
        (function () {
            var url = @json($profileUrl), text = @json($player->name.' on Haraan — see the profile and stats');
            var copy = document.getElementById('pbCopy');
            copy && copy.addEventListener('click', function () {
                navigator.clipboard.writeText(url).then(function () { copy.textContent = 'Link copied'; setTimeout(function () { copy.textContent = 'Copy link'; }, 1800); });
            });
            var nat = document.getElementById('pbShareNative');
            nat && nat.addEventListener('click', function () {
                if (navigator.share) { navigator.share({ title: document.title, text: text, url: url }).catch(function () {}); }
                else { copy && copy.click(); }
            });
            var pager = document.getElementById('pbPager');
            if (pager) {
                var dots = pager.parentElement.querySelectorAll('.pb-dots i');
                pager.addEventListener('scroll', function () {
                    var i = Math.round(pager.scrollLeft / pager.clientWidth);
                    dots.forEach(function (d, k) { d.classList.toggle('on', k === i); });
                }, { passive: true });
                // A desktop mouse can't swipe: a click moves to the next picture.
                pager.addEventListener('click', function () {
                    var n = pager.children.length, i = Math.round(pager.scrollLeft / pager.clientWidth);
                    pager.scrollTo({ left: ((i + 1) % n) * pager.clientWidth, behavior: 'smooth' });
                });
            }
        })();
        </script>


        <!-- Stats details responsive breakdown -->
        @if($hasPlayed)
        <div class="profile-two-column-layout">

            <!-- LEFT MAIN COL: Stats summary & performances -->
            <div class="profile-left-col">

                <!-- Career summaries cards grid -->
                <div class="stats-panel">
                    <h3>Career Stats Summary</h3>

                    <div class="stats-counter-grid">
                        <div class="counter-card">
                            <span class="kicker">Matches</span>
                            <strong>{{ $matches }}</strong>
                        </div>
                        <div class="counter-card highlight-runs">
                            <span class="kicker">Runs Scored</span>
                            <strong>{{ $runs }}</strong>
                        </div>
                        <div class="counter-card highlight-sr">
                            <span class="kicker">Batting SR</span>
                            <strong>{{ $battingSR }}</strong>
                        </div>
                        <div class="counter-card">
                            <span class="kicker">Batting Avg</span>
                            <strong>{{ $battingAvg }}</strong>
                        </div>
                        <div class="counter-card highlight-wkts">
                            <span class="kicker">Wickets</span>
                            <strong>{{ $wickets }}</strong>
                        </div>
                        <div class="counter-card">
                            <span class="kicker">Bowling Economy</span>
                            <strong>{{ $bowlingEcon }}</strong>
                        </div>
                    </div>
                </div>

                <!-- Player specifications table card -->
                @if(count($specs) > 0)
                <div class="stats-panel">
                    <h3>Player Specifications</h3>
                    <div class="specs-grid">
                        @foreach($specs as $label => $val)
                        <div class="spec-cell">
                            <span class="tag">{{ $label }}</span>
                            <strong>{{ $val }}</strong>
                        </div>
                        @endforeach
                    </div>
                </div>
                @endif

                <!-- Recent match performances list -->
                <div class="stats-panel">
                    <h3>Recent Match Performances</h3>
                    
                    @if(count($recentMatches) > 0)
                        <div class="performances-stack">
                            @foreach($recentMatches as $match)
                                <div class="perf-card">
                                    <div class="perf-header">
                                        <span class="comp">{{ $match->competition ?: 'Local Match' }}</span>
                                        <span class="status {{ strtolower($match->status) }}">{{ $match->status }}</span>
                                    </div>
                                    <div class="perf-body">
                                        <div class="teams">
                                            <h4>{{ $match->home }} <span class="vs">vs</span> {{ $match->away }}</h4>
                                            <p>Overs: {{ $match->overs }} | Venue: {{ $match->venue }}</p>
                                        </div>
                                        <div class="score">
                                            <strong>{{ $match->score_text ?? (($match->home_score ?? 0) . '-' . ($match->away_score ?? 0)) }}</strong>
                                            <a href="{{ route('site.gamehub.actionboard.match', ['id' => $match->id]) }}" class="link-match-center">View Match Center →</a>
                                        </div>
                                    </div>
                                </div>
                            @endforeach
                        </div>
                    @else
                        <div class="no-stats-placeholder">
                            <p>No matches registered for this player yet.</p>
                        </div>
                    @endif
                </div>

            </div>

            <!-- RIGHT SIDE COL: Innings charts & Form -->
            <div class="profile-right-col">
                
                <!-- dynamic SVG innings runs trend chart — hidden until the player has
                     real innings, so a 0-match profile doesn't show a flat empty line. -->
                @if($recentStats->count() > 0)
                <div class="stats-panel">
                    <h3>Performance Innings Trend</h3>
                    <p class="chart-desc">Runs scored across last 5 matches</p>
                    
                    <div class="chart-container-box">
                        <svg class="performance-chart-svg" viewBox="0 0 {{ $width }} {{ $height }}">
                            <defs>
                                <linearGradient id="chartGlow" x1="0" y1="0" x2="0" y2="1">
                                    <stop offset="0%" stop-color="#2563EB" stop-opacity="0.3"/>
                                    <stop offset="100%" stop-color="#2563EB" stop-opacity="0.0"/>
                                </linearGradient>
                            </defs>
                            
                            <!-- Grid lines -->
                            <line x1="{{ $padding }}" y1="{{ $padding }}" x2="{{ $width - $padding }}" y2="{{ $padding }}" stroke="rgba(0,0,0,0.05)" stroke-width="1" />
                            <line x1="{{ $padding }}" y1="{{ ($height / 2) }}" x2="{{ $width - $padding }}" y2="{{ ($height / 2) }}" stroke="rgba(0,0,0,0.05)" stroke-width="1" />
                            <line x1="{{ $padding }}" y1="{{ $height - $padding }}" x2="{{ $width - $padding }}" y2="{{ $height - $padding }}" stroke="rgba(0,0,0,0.1)" stroke-width="1" />
                            
                            <!-- Filled Area Path -->
                            <polygon points="{{ $areaPointsString }}" fill="url(#chartGlow)" />
                            
                            <!-- Line Path -->
                            <polyline points="{{ $pointsString }}" fill="none" stroke="#2563EB" stroke-width="2.5" stroke-linecap="round" />
                            
                            <!-- Value marker dots & labels -->
                            @for($i = 0; $i < 5; $i++)
                                @php
                                    $x = $padding + ($i * ($width - 2 * $padding) / 4);
                                    $y = $height - $padding - (($inningsRuns[$i] / $maxVal) * ($height - 2 * $padding));
                                @endphp
                                <circle cx="{{ $x }}" cy="{{ $y }}" r="4" fill="#FFFFFF" stroke="#2563EB" stroke-width="2" />
                                @if($inningsRuns[$i] > 0)
                                    <text x="{{ $x }}" y="{{ $y - 8 }}" fill="#2563EB" font-size="9" font-weight="900" text-anchor="middle">{{ $inningsRuns[$i] }}</text>
                                @endif
                            @endfor
                        </svg>
                        <div class="chart-xaxis">
                            <span>M-5</span>
                            <span>M-4</span>
                            <span>M-3</span>
                            <span>M-2</span>
                            <span>M-1</span>
                        </div>
                    </div>
                </div>
                @endif

                <!-- Form stats checklist (Last 5 Innings) -->
                <div class="stats-panel">
                    <h3>Recent Form (Last 5 Match Details)</h3>
                    
                    @if($recentStats->count() > 0)
                        <div class="form-rows-stack">
                            @foreach($recentStats as $st)
                                <div class="form-row">
                                    <div class="m-meta">
                                        <span class="m-id">Match #{{ $st->match_id }}</span>
                                        <strong>{{ $st->runs }} runs <small>({{ $st->balls }} balls)</small></strong>
                                    </div>
                                    <div class="m-wkts">
                                        @if($st->wickets > 0)
                                            <span class="wkt-pill">{{ $st->wickets }} Wkt</span>
                                        @else
                                            <span class="dot-pill">No Wkts</span>
                                        @endif
                                    </div>
                                </div>
                            @endforeach
                        </div>
                    @else
                        <div class="no-form-placeholder">
                            <p>Recent innings statistics logs appear once a match ends.</p>
                        </div>
                    @endif
                </div>

            </div>

        </div>
        @else
        <!-- New player — no matches yet. One intentional onboarding panel instead
             of a page full of zeros and empty cards. -->
        <div class="profile-single-column">
            <div class="stats-panel rookie-panel">
                <div class="rookie-icon">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M14.5 3.5l6 6"/><path d="M20 5L9 16l-5 3 3-5L18 3z"/><circle cx="6.5" cy="17.5" r="1.3" fill="currentColor" stroke="none"/></svg>
                </div>
                <h2>{{ $firstName }} hasn't stepped onto the field yet</h2>
                <p>Career stats, recent form and the innings trend chart show up right here as soon as {{ $firstName }} plays a match on ActionBoard.</p>
                <div class="rookie-actions">
                    <a href="{{ route('site.gamehub.actionboard') }}" class="rookie-cta">Explore ActionBoard</a>
                    <a href="{{ route('site.gamehub') }}" class="rookie-cta secondary">Game Hub</a>
                </div>
            </div>

            @if(count($specs) > 0)
            <div class="stats-panel">
                <h3>Player Specifications</h3>
                <div class="specs-grid">
                    @foreach($specs as $label => $val)
                    <div class="spec-cell">
                        <span class="tag">{{ $label }}</span>
                        <strong>{{ $val }}</strong>
                    </div>
                    @endforeach
                </div>
            </div>
            @endif
        </div>
        @endif
    </div>
</div>

<style>
/* -----------------------------------------------------------------------------
   ACTIONBOARD PROFILE OVERRIDES
   ----------------------------------------------------------------------------- */
header.topbar {
    display: none !important;
}
main.container {
    max-width: 100% !important;
    width: 100% !important;
    padding: 0 !important;
    margin: 0 !important;
}

/* Base Styles */
.actionboard-root-theme {
    background-color: #F3F4F6 !important;
    color: #1E293B !important;
    font-family: 'Inter', -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    min-height: 100vh;
    padding-bottom: 24px;
    overflow-x: hidden;
}

/* Desktop Header Navigation (DO NOT CHANGE - REMAINS DARK) */
.actionboard-desktop-header {
    position: sticky;
    top: 0;
    left: 0;
    right: 0;
    background: #0F172A;
    border-bottom: 1px solid rgba(255, 255, 255, 0.05);
    z-index: 1000;
    box-shadow: 0 4px 20px rgba(0, 0, 0, 0.3);
}
.actionboard-header-container {
    max-width: 1280px;
    margin: 0 auto;
    display: flex;
    align-items: center;
    justify-content: space-between;
    height: 64px;
    padding: 0 24px;
}
.actionboard-logo {
    display: flex;
    align-items: center;
    gap: 8px;
    font-size: 20px;
    font-weight: 900;
    letter-spacing: 1px;
    color: #FFFFFF;
    text-decoration: none;
}
.logo-pulse {
    width: 10px;
    height: 10px;
    background: #2563EB;
    border-radius: 50%;
    box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.25);
    animation: livePulseDot 2s infinite ease-in-out;
}
@keyframes livePulseDot {
    0% { transform: scale(0.95); box-shadow: 0 0 0 0 rgba(37, 99, 235, 0.5); }
    70% { transform: scale(1.1); box-shadow: 0 0 0 6px rgba(37, 99, 235, 0); }
    100% { transform: scale(0.95); box-shadow: 0 0 0 0 rgba(37, 99, 235, 0); }
}

.desktop-menu {
    display: flex;
    gap: 20px;
}
.menu-link {
    color: #94A3B8;
    text-decoration: none;
    font-size: 14px;
    font-weight: 700;
    padding: 8px 12px;
    border-radius: 6px;
    transition: all 0.2s ease;
}
.menu-link:hover, .menu-link.active {
    color: #FFFFFF;
    background: rgba(255, 255, 255, 0.05);
}
.menu-link.font-accent {
    color: #2563EB;
}

.header-actions {
    display: flex;
    align-items: center;
    gap: 12px;
}
.action-btn-secondary {
    background: rgba(255, 255, 255, 0.06);
    color: #FFFFFF;
    border: 1px solid rgba(255, 255, 255, 0.1);
    padding: 8px 16px;
    border-radius: 8px;
    font-size: 13px;
    font-weight: 700;
    text-decoration: none;
    transition: all 0.2s ease;
}
.action-btn-secondary:hover {
    background: rgba(255, 255, 255, 0.12);
}
.btn-create-match {
    background: linear-gradient(135deg, #2563EB 0%, #3B82F6 100%);
    color: #000000;
    font-weight: 800;
    padding: 9px 18px;
    border-radius: 8px;
    font-size: 13px;
    text-decoration: none;
    box-shadow: 0 4px 12px rgba(37, 99, 235, 0.2);
    transition: all 0.25s ease;
}
.btn-create-match:hover {
    transform: translateY(-1.5px);
    box-shadow: 0 6px 16px rgba(37, 99, 235, 0.35);
}
.player-badge {
    background: rgba(37, 99, 235, 0.08);
    border: 1px solid rgba(37, 99, 235, 0.18);
    color: #2563EB;
    padding: 6px 12px;
    border-radius: 20px;
    font-size: 12px;
    font-weight: 700;
}

/* Main Profile Layout wrapper */
.actionboard-profile-main-container {
    max-width: 960px;
    margin: 24px auto;
    padding: 0 24px;
    display: flex;
    flex-direction: column;
    gap: 24px;
}

/* Player Hero Section details */
.player-hero-card {
    background: #FFFFFF;
    border: 1px solid #E2E8F0;
    border-radius: 12px;
    padding: 24px;
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 24px;
    box-shadow: 0 4px 6px -1px rgba(0,0,0,0.05), 0 2px 4px -1px rgba(0,0,0,0.03);
}
.hero-left-col {
    display: flex;
    align-items: center;
    gap: 24px;
}
.avatar-holder {
    position: relative;
    width: 100px;
    height: 100px;
    border-radius: 50%;
    background: #F1F5F9;
    border: 3px solid #FFFFFF;
    overflow: hidden;
    box-shadow: 0 4px 12px rgba(0,0,0,0.1);
}
.avatar-holder img {
    width: 100%;
    height: 100%;
    object-fit: cover;
}
.avatar-monogram {
    width: 100%;
    height: 100%;
    display: flex;
    align-items: center;
    justify-content: center;
    color: #FFFFFF;
    font-size: 38px;
    font-weight: 900;
    letter-spacing: 1px;
    line-height: 1;
}
.verified-badge-star {
    position: absolute;
    bottom: 0;
    right: 0;
    width: 22px;
    height: 22px;
    border-radius: 50%;
    background: #3B82F6;
    border: 2px solid #FFFFFF;
    color: #FFFFFF;
    font-size: 10px;
    font-weight: bold;
    display: flex;
    align-items: center;
    justify-content: center;
}

.player-vital-meta {
    display: flex;
    flex-direction: column;
    gap: 6px;
}
.title-row {
    display: flex;
    align-items: center;
    gap: 12px;
    flex-wrap: wrap;
}
.title-row h1 {
    font-size: 24px;
    font-weight: 900;
    color: #0F172A;
    margin: 0;
}
.role-pill {
    background: rgba(37, 99, 235, 0.08);
    border: 1px solid rgba(37, 99, 235, 0.25);
    color: #2563EB;
    font-size: 10px;
    font-weight: 800;
    padding: 3px 8px;
    border-radius: 6px;
    text-transform: uppercase;
}
.new-player-pill {
    background: rgba(37, 99, 235, 0.08);
    border: 1px solid rgba(37, 99, 235, 0.25);
    color: #2563EB;
    font-size: 10px;
    font-weight: 800;
    padding: 3px 8px;
    border-radius: 6px;
    text-transform: uppercase;
}
.hero-tagline {
    font-size: 12px;
    color: #64748B;
    margin: 4px 0 0;
}
.id-str {
    font-size: 12px;
    color: #64748B;
    margin: 0;
}
.id-str strong {
    color: #0F172A;
}

.rank-badges-row {
    display: flex;
    gap: 12px;
    margin-top: 8px;
}
.rank-badge {
    background: #F8FAFC;
    border: 1px solid #E2E8F0;
    border-radius: 8px;
    padding: 6px 12px;
    display: flex;
    flex-direction: column;
}
.rank-badge .sub {
    font-size: 8px;
    font-weight: 800;
    color: #64748B;
    text-transform: uppercase;
}
.rank-badge .val {
    font-size: 14px;
    font-weight: 900;
}
.val-emerald { color: #2563EB; }
.val-blue { color: #2563EB; }
.val-amber { color: #D97706; }

.hero-right-col {
    display: flex;
    flex-direction: column;
    gap: 8px;
}
.btn-share {
    background: none;
    border: 1px solid #E2E8F0;
    color: #0F172A;
    font-weight: 700;
    padding: 8px 20px;
    border-radius: 6px;
    cursor: pointer;
    font-size: 12px;
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 6px;
    transition: all 0.2s ease;
}
.btn-share:hover {
    background: #F8FAFC;
}

/* Two-column splits below hero */
.profile-two-column-layout {
    display: grid;
    grid-template-columns: 1.2fr 1fr;
    gap: 24px;
}
.profile-left-col, .profile-right-col {
    display: flex;
    flex-direction: column;
    gap: 24px;
}

.stats-panel {
    background: #FFFFFF;
    border: 1px solid #E2E8F0;
    border-radius: 12px;
    padding: 20px;
    box-shadow: 0 4px 6px -1px rgba(0,0,0,0.05);
}
.stats-panel h3 {
    font-size: 14px;
    font-weight: 900;
    text-transform: uppercase;
    color: #0F172A;
    margin: 0 0 16px;
    letter-spacing: 0.5px;
    border-left: 3px solid #2563EB;
    padding-left: 8px;
}

.stats-counter-grid {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(120px, 1fr));
    gap: 12px;
}
.counter-card {
    background: #F8FAFC;
    border: 1px solid #E2E8F0;
    border-radius: 8px;
    padding: 12px;
    text-align: center;
}
.counter-card .kicker {
    display: block;
    font-size: 10px;
    font-weight: 800;
    color: #64748B;
    text-transform: uppercase;
    margin-bottom: 6px;
}
.counter-card strong {
    font-size: 20px;
    font-weight: 900;
    color: #0F172A;
}
.counter-card.highlight-runs strong { color: #2563EB; }
.counter-card.highlight-sr strong { color: #2563EB; }
.counter-card.highlight-wkts strong { color: #FF4D6D; }

.specs-grid {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 16px;
}
.spec-cell {
    display: flex;
    flex-direction: column;
}
.spec-cell .tag {
    font-size: 10px;
    font-weight: 800;
    color: #64748B;
    text-transform: uppercase;
    margin-bottom: 4px;
}
.spec-cell strong {
    font-size: 13px;
    color: #0F172A;
    font-weight: 750;
}

.performances-stack {
    display: flex;
    flex-direction: column;
    gap: 12px;
}
.perf-card {
    background: #FFFFFF;
    border: 1px solid #E2E8F0;
    border-radius: 8px;
    padding: 14px;
    box-shadow: 0 1px 3px rgba(0,0,0,0.02);
}
.perf-header {
    display: flex;
    justify-content: space-between;
    font-size: 10px;
    font-weight: 800;
    text-transform: uppercase;
    margin-bottom: 6px;
}
.perf-header .comp { color: #64748B; }
.perf-header .status.live { color: #2563EB; }
.perf-header .status.scheduled { color: #2563EB; }
.perf-header .status { color: #64748B; }

.perf-body {
    display: flex;
    justify-content: space-between;
    align-items: center;
}
.perf-body .teams h4 {
    font-size: 14px;
    font-weight: 800;
    color: #0F172A;
    margin: 0 0 4px;
}
.perf-body .teams .vs {
    color: #94A3B8;
}
.perf-body .teams p {
    font-size: 11px;
    color: #64748B;
    margin: 0;
}
.perf-body .score {
    text-align: right;
    display: flex;
    flex-direction: column;
    align-items: flex-end;
}
.perf-body .score strong {
    font-size: 14px;
    font-weight: 900;
    color: #2563EB;
}
.link-match-center {
    font-size: 11px;
    font-weight: 700;
    color: #2563EB;
    text-decoration: none;
    margin-top: 4px;
}

/* SVG Chart Container details */
.chart-desc {
    font-size: 11px;
    color: #64748B;
    margin: -8px 0 16px 0;
}
.chart-container-box {
    background: #FFFFFF;
    border: 1px solid #E2E8F0;
    border-radius: 8px;
    padding: 16px;
}
.performance-chart-svg {
    width: 100%;
    height: auto;
    overflow: visible;
}
.chart-xaxis {
    display: flex;
    justify-content: space-between;
    padding: 8px 10px 0 10px;
    font-size: 10px;
    color: #64748B;
    font-weight: 700;
}

.form-rows-stack {
    display: flex;
    flex-direction: column;
    gap: 10px;
}
.form-row {
    display: flex;
    justify-content: space-between;
    align-items: center;
    border-bottom: 1px solid #F1F5F9;
    padding-bottom: 8px;
}
.form-row .m-meta {
    display: flex;
    flex-direction: column;
}
.form-row .m-meta .m-id {
    font-size: 9px;
    color: #64748B;
    font-weight: 700;
}
.form-row .m-meta strong {
    font-size: 12px;
    color: #0F172A;
}
.form-row .m-meta strong small {
    color: #64748B;
    font-weight: 500;
}
.wkt-pill {
    background: rgba(255, 77, 109, 0.08);
    border: 1px solid rgba(255, 77, 109, 0.18);
    color: #FF4D6D;
    font-size: 10px;
    font-weight: 800;
    padding: 3px 8px;
    border-radius: 20px;
}
.dot-pill {
    font-size: 11px;
    color: #64748B;
}

.no-stats-placeholder, .no-form-placeholder {
    text-align: center;
    padding: 24px;
    border: 1px dashed #E2E8F0;
    border-radius: 8px;
    color: #64748B;
    font-size: 12px;
}

/* New-player onboarding state (shown instead of a wall of zeros) */
.profile-single-column {
    display: flex;
    flex-direction: column;
    gap: 24px;
}
.rookie-panel {
    text-align: center;
    padding: 44px 24px;
}
.rookie-icon {
    width: 64px;
    height: 64px;
    margin: 0 auto 18px;
    border-radius: 50%;
    background: rgba(37, 99, 235, 0.09);
    color: #2563EB;
    display: flex;
    align-items: center;
    justify-content: center;
}
.rookie-icon svg {
    width: 30px;
    height: 30px;
}
.rookie-panel h2 {
    font-size: 18px;
    font-weight: 900;
    color: #0F172A;
    margin: 0 0 8px;
}
.rookie-panel p {
    font-size: 13px;
    color: #64748B;
    line-height: 1.55;
    max-width: 440px;
    margin: 0 auto 22px;
}
.rookie-actions {
    display: flex;
    gap: 12px;
    justify-content: center;
    flex-wrap: wrap;
}
.rookie-cta {
    background: linear-gradient(135deg, #2563EB 0%, #3B82F6 100%);
    color: #000000;
    font-weight: 800;
    font-size: 13px;
    padding: 10px 22px;
    border-radius: 8px;
    text-decoration: none;
    box-shadow: 0 4px 12px rgba(37, 99, 235, 0.2);
    transition: all 0.2s ease;
}
.rookie-cta:hover {
    transform: translateY(-1.5px);
    box-shadow: 0 6px 16px rgba(37, 99, 235, 0.35);
}
.rookie-cta.secondary {
    background: #F8FAFC;
    color: #0F172A;
    border: 1px solid #E2E8F0;
    box-shadow: none;
}
.rookie-cta.secondary:hover {
    background: #F1F5F9;
}

/* -----------------------------------------------------------------------------
   RESPONSIVE LAYOUT SCALING FOR PROFILE
   ----------------------------------------------------------------------------- */
@media (max-width: 1024px) {
    .actionboard-desktop-header {
        display: none !important;
    }
    .actionboard-profile-main-container {
        padding: 0 16px;
        margin: 16px auto;
    }
}

@media (max-width: 768px) {
    .player-hero-card {
        flex-direction: column;
        align-items: center;
        text-align: center;
    }
    .hero-left-col {
        flex-direction: column;
        align-items: center;
    }
    .title-row {
        justify-content: center;
    }
    .rank-badges-row {
        justify-content: center;
    }
    .hero-right-col {
        flex-direction: row;
        width: 100%;
        justify-content: center;
    }
    .profile-two-column-layout {
        grid-template-columns: 1fr;
    }
}
/* ── Profile band (matches the app's ProfileBand) ─────────────────────────── */
.pb-card { background:#fff; border-radius:22px; overflow:hidden; box-shadow:0 1px 2px rgba(15,23,42,.06), 0 8px 24px rgba(15,23,42,.06); margin-bottom:24px; }
.pb-band { background:#0D2B4A; color:#fff; display:flex; align-items:flex-end; gap:20px; padding:28px 28px 0; min-height:210px; }
.pb-text { flex:1; min-width:0; padding-bottom:26px; }
.pb-first { font-size:20px; font-weight:500; opacity:.95; line-height:1.2; }
.pb-last { font-size:36px; font-weight:800; letter-spacing:-.5px; line-height:1.08; margin:2px 0 0; color:#fff; display:flex; align-items:center; gap:10px; flex-wrap:wrap; }
.pb-tick { width:26px; height:26px; flex:none; }
.pb-line { margin-top:10px; font-size:15px; color:rgba(255,255,255,.8); }
.pb-chips { margin-top:16px; display:flex; gap:10px; align-items:center; flex-wrap:wrap; }
.pb-lvl { border:1.5px solid rgba(255,255,255,.75); border-radius:999px; padding:5px 14px; font-size:13px; font-weight:700; }
.pb-share { display:inline-flex; align-items:center; gap:7px; background:rgba(255,255,255,.14); color:#fff; border:0; border-radius:999px; padding:7px 15px; font-family:inherit; font-size:13px; font-weight:600; cursor:pointer; }
.pb-share:hover { background:rgba(255,255,255,.22); }
.pb-shot { position:relative; width:180px; height:208px; flex:none; border-radius:18px 18px 0 0; overflow:hidden; background:rgba(255,255,255,.06); }
.pb-pager { display:flex; width:100%; height:100%; overflow-x:auto; scroll-snap-type:x mandatory; scrollbar-width:none; cursor:pointer; }
.pb-pager::-webkit-scrollbar { display:none; }
.pb-pager img { flex:0 0 100%; width:100%; height:100%; object-fit:cover; object-position:top center; scroll-snap-align:start; }
.pb-dots { position:absolute; left:50%; bottom:10px; transform:translateX(-50%); display:flex; gap:5px; background:rgba(13,43,74,.55); padding:4px 7px; border-radius:999px; }
.pb-dots i { width:6px; height:6px; border-radius:50%; background:rgba(255,255,255,.45); }
.pb-dots i.on { background:#fff; }
.pb-mono { width:100%; height:100%; display:flex; align-items:center; justify-content:center; color:#fff; font-size:64px; font-weight:700; }
.pb-meta { display:flex; justify-content:space-around; padding:18px 12px 6px; }
.pb-count { text-align:center; }
.pb-count strong { display:block; font-size:26px; font-weight:800; color:#0F172A; }
.pb-count span { font-size:12px; font-weight:600; letter-spacing:.06em; text-transform:uppercase; color:#64748B; }
.pb-sub { display:flex; flex-wrap:wrap; gap:8px 16px; align-items:center; padding:10px 28px 22px; font-size:14px; color:#475569; }
.pb-id { color:#94A3B8; }
.pb-rank { border:1px solid #CBD5E1; border-radius:999px; padding:3px 11px; color:#0F172A; font-weight:600; }
@media (max-width:640px) {
  .pb-card { border-radius:0; margin-left:-16px; margin-right:-16px; }
  .pb-band { padding:20px 16px 0; gap:12px; min-height:170px; }
  .pb-first { font-size:16px; } .pb-last { font-size:26px; } .pb-line { font-size:13px; }
  .pb-shot { width:124px; height:146px; }
  .pb-sub { padding:10px 16px 18px; }
}
/* ── Share dialog: the app's share card ─────────────────────────────────── */
.pb-dialog { border:0; border-radius:22px; padding:20px; width:min(440px, calc(100vw - 24px)); box-shadow:0 24px 64px rgba(15,23,42,.3); }
.pb-dialog::backdrop { background:rgba(15,23,42,.55); }
.pb-dlg-head { display:flex; justify-content:space-between; align-items:center; }
.pb-dlg-head strong { font-size:19px; color:#0F172A; }
.pb-dlg-head button { border:0; background:#F1F5F9; width:34px; height:34px; border-radius:50%; cursor:pointer; font-size:15px; color:#334155; }
.pb-dlg-sub { margin:4px 0 14px; font-size:13px; color:#64748B; }
.pb-scard { background:#0D2B4A; border-radius:20px; overflow:hidden; color:#fff; }
.pb-sband { display:flex; align-items:flex-end; gap:12px; padding:16px 14px 0 18px; }
.pb-stext { flex:1; min-width:0; padding-bottom:14px; }
.pb-sbrand { font-weight:800; font-size:13px; letter-spacing:.02em; opacity:.95; margin-bottom:10px; }
.pb-sfirst { font-size:14px; }
.pb-slast { font-size:21px; font-weight:800; line-height:1.1; }
.pb-sline { font-size:11.5px; opacity:.78; margin-top:4px; }
.pb-slvl { display:inline-block; margin-top:8px; border:1px solid rgba(255,255,255,.7); border-radius:999px; padding:2px 9px; font-size:10.5px; font-weight:700; }
.pb-sshot { width:96px; height:112px; border-radius:12px 12px 0 0; overflow:hidden; background:rgba(255,255,255,.06); flex:none; }
.pb-sshot img { width:100%; height:100%; object-fit:cover; object-position:top center; }
.pb-sshot .pb-mono { font-size:40px; }
.pb-sstats { display:flex; justify-content:space-evenly; background:rgba(255,255,255,.07); padding:11px 6px; }
.pb-sstats div { text-align:center; }
.pb-sstats strong { display:block; font-size:18px; font-weight:800; }
.pb-sstats span { font-size:9.5px; font-weight:600; letter-spacing:.06em; text-transform:uppercase; opacity:.7; }
.pb-sqr { display:flex; gap:14px; align-items:center; padding:14px; }
.pb-qrbox { position:relative; width:118px; height:118px; flex:none; background:#fff; border-radius:12px; padding:8px; }
.pb-qrbox svg { width:100%; height:100%; display:block; }
.pb-qrmark { position:absolute; left:50%; top:50%; width:26px; height:26px; transform:translate(-50%,-50%); background:#fff; border-radius:6px; padding:3px; object-fit:contain; }
.pb-sqrtext { min-width:0; display:flex; flex-direction:column; gap:3px; }
.pb-sqrtext strong { font-size:14.5px; }
.pb-sqrtext span { font-size:11.5px; opacity:.72; }
.pb-sqrtext em { font-style:normal; font-size:12.5px; font-weight:600; margin-top:6px; }
.pb-sqrtext small { font-size:10.5px; opacity:.6; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.pb-dlg-actions { margin-top:14px; display:flex; flex-direction:column; gap:10px; }
.pb-btn-main { border:0; border-radius:13px; padding:14px; background:#2563EB; color:#fff; font-family:inherit; font-size:15px; font-weight:700; cursor:pointer; }
.pb-dlg-row { display:flex; gap:10px; }
.pb-btn { flex:1; text-align:center; border:1px solid #D5DCE5; border-radius:13px; padding:12px; background:#fff; color:#0F172A; font-family:inherit; font-size:14px; font-weight:700; cursor:pointer; text-decoration:none; }
</style>
