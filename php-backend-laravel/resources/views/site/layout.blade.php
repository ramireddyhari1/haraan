<!doctype html>
<html lang="en">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width,initial-scale=1">
    <meta name="csrf-token" content="{{ csrf_token() }}">
    @php
        // "Page name | Haraan", but never "Haraan | Haraan" — several pages already
        // carry the brand in the title they pass (e.g. host profiles).
        $pageTitle = trim((string) ($title ?? 'Haraan'));
        $fullTitle = ($pageTitle === '' || str_contains($pageTitle, 'Haraan'))
            ? ($pageTitle ?: 'Haraan')
            : $pageTitle . ' | Haraan';
    @endphp
    <title>{{ $fullTitle }}</title>
    <meta name="theme-color" content="#ffffff">
    @include('site.partials.seo', ['title' => $fullTitle])
    @if($adsenseAccount = \App\Support\NetworkAds::adsenseAccount())
        <meta name="google-adsense-account" content="{{ $adsenseAccount }}">
    @endif
    @stack('head')
    {{-- Favicon: the white Haraan "H" on the #2563EB launcher blue, so the tab,
         the Google result and the phone home screen all show the same mark.
         The ?v= busts the older white-tile icons browsers and Google cached.
         48 and 192 are there because Google's favicon crawler wants a square
         that's a multiple of 48px; a filled tile also stays legible at 16px. --}}
    <link rel="icon" href="{{ asset('favicon.ico') }}?v=3" sizes="any">
    <link rel="icon" type="image/png" sizes="192x192" href="{{ asset('favicon-192.png') }}?v=3">
    <link rel="icon" type="image/png" sizes="48x48" href="{{ asset('favicon-48.png') }}?v=3">
    <link rel="icon" type="image/png" sizes="32x32" href="{{ asset('favicon-32.png') }}?v=3">
    <link rel="icon" type="image/png" sizes="16x16" href="{{ asset('favicon-16.png') }}?v=3">
    <link rel="apple-touch-icon" href="{{ asset('apple-touch-icon.png') }}?v=3">
    <link rel="manifest" href="{{ asset('site.webmanifest') }}?v=3">
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
    {{-- Category tiles on the events feed load their icons from here. --}}
    <link rel="preconnect" href="https://cdn-icons-png.flaticon.com">
    <link href="https://fonts.googleapis.com/css2?family=Bebas+Neue&family=Plus+Jakarta+Sans:ital,wght@0,300..800;1,300..800&family=Poppins:wght@800;900&family=Inter:wght@300..800&display=swap" rel="stylesheet">
    @php
        // Cache-bust assets by file mtime: browsers can cache them, but a new
        // deploy (changed file) yields a new URL. Beats ?v=time() which never caches.
        //
        // clearstatcache() is load-bearing in dev: `php artisan serve` is one
        // long-lived process and PHP caches stat results, so without this the mtime
        // goes stale, ?v= stops changing, and edits silently don't reach the browser
        // — which reads exactly like a CSS specificity bug. Costs one stat per asset.
        $assetVer = function (string $p): string {
            $abs = public_path($p);
            clearstatcache(true, $abs);

            return asset($p) . '?v=' . (is_file($abs) ? filemtime($abs) : '1');
        };
    @endphp
    <link rel="stylesheet" href="{{ $assetVer('css/site.css') }}">
    <link rel="stylesheet" href="{{ $assetVer('css/site-theme-overrides.css') }}">
    <link rel="stylesheet" href="{{ $assetVer('css/site-mobile-overrides.css') }}" media="(max-width:1024px)">
    <link rel="stylesheet" href="{{ $assetVer('css/site-lanes.css') }}">
    <style>
        /* NB: the desktop mobile-UI-hide safety rules live in site.css
           (@media min-width:1025px) — not duplicated here. */

        /* Brand lockup is phone-only. */
        @media (min-width: 721px) {
            .mband { display: none !important; }
        }

        /* Shared responsive footer on screens ≥721px */
        @media (min-width: 721px) {
            .mfoot {
                display: block !important;
                position: relative;
                margin-top: 56px;
                background:
                    radial-gradient(120% 78% at 0% 0%, rgba(37, 99, 235, .18) 0%, transparent 55%),
                    radial-gradient(120% 78% at 100% 0%, rgba(59, 130, 246, .14) 0%, transparent 55%),
                    #0B1220;
                color: #E7ECF4;
                border-radius: 28px 28px 0 0;
                padding: 44px 32px calc(30px + env(safe-area-inset-bottom, 0px));
                font-family: 'Plus Jakarta Sans', 'Inter', system-ui, sans-serif;
                overflow: hidden;
            }
            .mfoot .mfoot__inner {
                max-width: 1140px;
                margin: 0 auto;
            }
            .mfoot .mfoot__accent {
                position: absolute; top: 0; left: 0; right: 0; height: 3px;
                background: linear-gradient(90deg, #2563EB 0%, #60A5FA 100%);
            }
            .mfoot .mfoot__cta {
                display: flex;
                flex-direction: row;
                align-items: center;
                justify-content: space-between;
                gap: 20px;
                background: rgba(255, 255, 255, .05);
                border: 1px solid rgba(255, 255, 255, .10);
                border-radius: 18px;
                padding: 20px 24px;
                margin-bottom: 28px;
            }
            .mfoot .mfoot__cta-copy strong {
                display: block; font-size: 17px; font-weight: 800; color: #fff; margin-bottom: 4px;
            }
            .mfoot .mfoot__cta-copy p {
                margin: 0; font-size: 13.5px; color: rgba(231, 236, 244, .7);
            }
            .mfoot .mfoot__cta-actions {
                display: flex;
                align-items: center;
                gap: 14px;
                flex-shrink: 0;
            }
            .mfoot .mfoot__play {
                display: inline-flex; align-items: center; gap: 11px;
                background: #000; border: 1px solid rgba(255, 255, 255, .2);
                border-radius: 12px; padding: 9px 18px 9px 14px;
                text-decoration: none; color: #fff;
            }
            .mfoot .mfoot__play svg { width: 22px; height: 22px; flex-shrink: 0; }
            .mfoot .mfoot__play small { display: block; font-size: 9px; font-weight: 700; letter-spacing: .12em; text-transform: uppercase; color: #AEB6C4; }
            .mfoot .mfoot__play b { display: block; font-size: 14.5px; font-weight: 700; line-height: 1.2; }
            .mfoot .mfoot__cols {
                display: grid;
                grid-template-columns: repeat(4, 1fr);
                gap: 28px 20px;
                margin: 28px 0;
            }
            .mfoot .mfoot__col {
                display: flex; flex-direction: column; gap: 11px;
            }
            .mfoot .mfoot__col h4 {
                margin: 0 0 4px; font-size: 11px; font-weight: 800;
                letter-spacing: .1em; text-transform: uppercase; color: rgba(231, 236, 244, .45);
            }
            .mfoot .mfoot__col a {
                font-size: 13.5px; font-weight: 600; color: rgba(231, 236, 244, .85);
                text-decoration: none; transition: color .15s ease;
            }
            .mfoot .mfoot__col a:hover { color: #60A5FA; }
            .mfoot .mfoot__base {
                display: flex; flex-direction: row; align-items: center; justify-content: space-between;
                border-top: 1px solid rgba(255, 255, 255, .10); padding-top: 22px;
            }
            .mfoot .mfoot__brand { display: flex; align-items: center; gap: 12px; }
            .mfoot .mfoot__brand img { height: 18px; width: auto; filter: brightness(0) invert(1); opacity: .95; }
            .mfoot .mfoot__tag { font-size: 10px; font-weight: 800; letter-spacing: .1em; text-transform: uppercase; color: rgba(231, 236, 244, .5); }
            .mfoot .mfoot__meta { display: flex; align-items: center; gap: 16px; }
            .mfoot .mfoot__meta small { font-size: 11px; color: rgba(231, 236, 244, .5); }
            .mfoot .mfoot__made { font-size: 11px; font-weight: 700; color: rgba(231, 236, 244, .65); }
        }

        @media (max-width: 720px) {
            .mfoot .mfoot__cols {
                grid-template-columns: repeat(2, minmax(0, 1fr)) !important;
            }
        }

        /* Light footer, the same idea as the Pulse header band: a white panel
           with one fine blue edge following its rounded top corners and a soft
           blue-tinted lift off the page. Overrides both the phone styles
           (site-mobile-overrides.css) and the desktop block above; `footer.mfoot`
           outranks their `.mfoot …` selectors without !important. */
        footer.mfoot {
            background: #FFFFFF;
            color: #0F172A;
            border: 1.5px solid #2563EB;
            border-bottom: 0;
            box-shadow: 0 -10px 26px -16px rgba(37, 99, 235, .45);
        }
        footer.mfoot .mfoot__accent { display: none; }
        footer.mfoot .mfoot__cta {
            background: #F5F8FE;
            border: 1px solid #DCE6F8;
            box-shadow: 0 1px 0 #fff inset;
        }
        footer.mfoot .mfoot__cta-copy strong { color: #0F172A; }
        footer.mfoot .mfoot__cta-copy p { color: #64748B; }
        /* The Google Play badge stays black — it's Google's badge, not our button. */
        footer.mfoot .mfoot__play { border-color: #000; box-shadow: 0 2px 6px -2px rgba(15, 23, 42, .35); }
        footer.mfoot .mfoot__col h4 { color: #94A3B8; }
        footer.mfoot .mfoot__col a { color: #334155; }
        footer.mfoot .mfoot__col a:hover { color: #2563EB; }
        footer.mfoot .mfoot__base { border-top-color: #E6ECF5; }
        footer.mfoot .mfoot__brand img { filter: none; opacity: 1; }
        footer.mfoot .mfoot__tag { color: #94A3B8; }
        footer.mfoot .mfoot__meta small { color: #94A3B8; }
        footer.mfoot .mfoot__made { color: #64748B; }

        /* "Made with love in Andhra Pradesh" — a quiet watermark on the page itself,
           just above the footer, not inside it. Big type in a faint ink, so it reads
           as a signature in the background; only the heart carries colour. */
        .mwmark {
            box-sizing: border-box; max-width: 1140px; margin: 0 auto; padding: 48px 20px 0;
            font-family: 'Plus Jakarta Sans', 'Inter', system-ui, sans-serif;
            font-size: clamp(38px, 10.5vw, 96px); font-weight: 800; line-height: .98;
            letter-spacing: -.045em; color: rgba(15, 23, 42, .11);
            user-select: none; pointer-events: none;
        }
        .mwmark span { display: block; }
        .mwmark svg { display: inline-block; width: .82em; height: .82em; margin: 0 .04em; vertical-align: -.1em; }
        .mwmark svg path { fill: #E11D48; opacity: .78; }
        @media (min-width: 721px) {
            .mwmark { padding: 72px 32px 0; }
            .mwmark + footer.mfoot { margin-top: 28px; }
        }

        /* Focused checkout: the booking review + payment pages hide the whole site
           header (greeting, search, section tabs) so nothing competes with the order.
           These pages carry their own "Back to event" link for navigation. */
        body.booking-page .topbar { display: none !important; }

        /* Event-section header accent, applied only on /events pages.
           NB: the location-pill label is intentionally left neutral — it is a
           secondary control and should not compete with search / the nav. */
        .topbar.topbar--events .brand__text strong,
        .topbar.topbar--events .topnav__link,
        .topbar.topbar--events .topnav__link.is-active,
        .topbar.topbar--events .topnav__link:hover {
            color: #0d6efd !important;
        }

        .topbar.topbar--events .topnav__link.is-active::after,
        .topbar.topbar--events .topnav__link:hover::after {
            background: #0d6efd !important;
        }

        .topbar.topbar--events .btn--solid {
            background: #0d6efd !important;
            border-color: #0d6efd !important;
            box-shadow: 0 10px 20px rgba(13, 110, 253, 0.12) !important;
        }

        /* Pulse section header accent, applied only on /gamehub pages.
           Location-pill label left neutral (see note above). */
        .topbar.topbar--gamehub .brand__text strong,
        .topbar.topbar--gamehub .topnav__link,
        .topbar.topbar--gamehub .topnav__link.is-active,
        .topbar.topbar--gamehub .topnav__link:hover {
            color: #1D4ED8 !important;
        }

        .topbar.topbar--gamehub .topnav__link.is-active::after,
        .topbar.topbar--gamehub .topnav__link:hover::after {
            background: #2563EB !important;
        }

        /* Pulse CTAs take the DEEP blue — same brand family as Events, but the
           button itself is visibly the other lane. */
        .topbar.topbar--gamehub .btn--solid {
            background: #1E3A8A !important;
            border-color: #1E3A8A !important;
            box-shadow: 0 10px 20px rgba(30, 58, 138, 0.18) !important;
        }

        .topbar.topbar--gamehub .btn--solid:hover {
            background: #172554 !important;
            border-color: #172554 !important;
        }

        /* ── Brand splash loader (BookMyShow-style) ───────────────────────────
           Critical, inlined so it paints on the first frame — before site.css.
           Full-screen wash tuned to the logo's own #FEFEFE plate so the wordmark
           has no visible box; a light streak sweeps through the letters, a slim
           EventsBlue bar runs beneath. Shown once per browser session. */
        .hloader {
            position: fixed;
            inset: 0;
            z-index: 3000;
            display: grid;
            place-items: center;
            background: radial-gradient(120% 120% at 50% 42%, #ffffff 0%, #fdfefe 34%, #eef2f7 100%);
            opacity: 1;
            transition: opacity 0.55s ease, visibility 0.55s ease;
        }
        .hloader.is-done { opacity: 0; visibility: hidden; pointer-events: none; }
        .hloader.is-instant { display: none !important; }
        .hloader__stage {
            display: flex;
            flex-direction: column;
            align-items: center;
            gap: 22px;
            transform: translateY(-2%);
        }
        /* Color-fill wordmark: the logo IS the progress bar. A faint grey "ghost"
           copy of the wordmark sits under a blue copy that fills in left→right,
           holds, then fades back — both painted through the logo's alpha as a mask,
           so only the letterforms are ever coloured. */
        .hloader__mark {
            position: relative;
            width: clamp(190px, 44vw, 320px);
            aspect-ratio: 1680 / 445; /* haraan-logo.png intrinsic ratio */
            animation: hl-pop 0.6s cubic-bezier(0.16, 1, 0.3, 1) both;
        }
        .hloader__ghost,
        .hloader__fill {
            position: absolute;
            inset: 0;
            -webkit-mask: var(--logo) center / contain no-repeat;
                    mask: var(--logo) center / contain no-repeat;
        }
        .hloader__ghost { background: #dbe3ef; }
        .hloader__fill {
            background: linear-gradient(90deg, #60a5fa 0%, #3b82f6 46%, #2563EB 100%);
            clip-path: inset(0 100% 0 0);
            will-change: clip-path, opacity;
            animation: hl-fill 1.7s cubic-bezier(0.62, 0.02, 0.34, 1) infinite;
        }
        /* Meaning line under the mark: a thin track whose blue segment fills in
           lockstep with the wordmark, reinforcing the "loading" read. */
        .hloader__meter {
            position: relative;
            width: clamp(120px, 26vw, 190px);
            height: 3px;
            border-radius: 99px;
            background: rgba(37, 99, 235, 0.14);
            overflow: hidden;
        }
        .hloader__meter::after {
            content: "";
            position: absolute;
            inset: 0;
            border-radius: 99px;
            background: linear-gradient(90deg, #3b82f6, #2563EB);
            transform-origin: left center;
            transform: scaleX(0);
            animation: hl-meter 1.7s cubic-bezier(0.62, 0.02, 0.34, 1) infinite;
        }
        @keyframes hl-pop { 0% { opacity: 0; transform: scale(0.9); } 100% { opacity: 1; transform: scale(1); } }
        @keyframes hl-fill {
            0%   { clip-path: inset(0 100% 0 0); opacity: 1; }
            52%  { clip-path: inset(0 0 0 0);    opacity: 1; }
            74%  { clip-path: inset(0 0 0 0);    opacity: 1; }
            92%  { clip-path: inset(0 0 0 0);    opacity: 0; }
            100% { clip-path: inset(0 100% 0 0); opacity: 0; }
        }
        @keyframes hl-meter {
            0%   { transform: scaleX(0);    opacity: 1; }
            52%  { transform: scaleX(1);    opacity: 1; }
            74%  { transform: scaleX(1);    opacity: 1; }
            92%  { transform: scaleX(1);    opacity: 0; }
            100% { transform: scaleX(0);    opacity: 0; }
        }
        @media (prefers-reduced-motion: reduce) {
            .hloader__mark { animation: hl-pop 0.01s both; }
            .hloader__fill { animation: none; clip-path: inset(0 0 0 0); }
            .hloader__meter::after { animation: none; transform: scaleX(1); }
        }
    </style>
</head>
<body class="@yield('body_class') {{ request()->is('gamehub*') ? 'aurora-hub' : '' }}">
    {{-- Brand splash loader — a premium first-open moment (BookMyShow-style).
         Shown once per browser session; later in-session navigations skip it so
         it never nags. Styles are inlined in <head> so it covers the first paint. --}}
    <div id="haraanLoader" class="hloader" role="status" aria-live="polite" aria-label="Loading Haraan">
        <div class="hloader__stage">
            <div class="hloader__mark" style="--logo:url('{{ $assetVer('images/haraan-logo-960.png') }}')" aria-hidden="true">
                <span class="hloader__ghost"></span>
                <span class="hloader__fill"></span>
            </div>
            <div class="hloader__meter" aria-hidden="true"></div>
        </div>
    </div>
    <script>
        (function () {
            var el = document.getElementById('haraanLoader');
            if (!el) return;
            // Once per session: repeat navigations within the session skip the splash.
            if (sessionStorage.getItem('haraanSplashShown')) { el.classList.add('is-instant'); return; }
            sessionStorage.setItem('haraanSplashShown', '1');
            var start = Date.now(), MIN = 650, done = false;
            function hide() {
                if (done) return; done = true;
                var wait = Math.max(0, MIN - (Date.now() - start)); // let the animation breathe
                setTimeout(function () {
                    el.classList.add('is-done');
                    setTimeout(function () { if (el.parentNode) el.parentNode.removeChild(el); }, 600);
                }, wait);
            }
            window.addEventListener('load', hide);
            setTimeout(hide, 4000); // safety: never trap the page behind the splash
        })();
    </script>
    <noscript><style>.hloader{display:none !important;}</style></noscript>
    @php
        // The phone header wears its lane's colour, like the app: Events sky blue, Pulse
        // green, Store black. Pages outside the three lanes sit on the Events blue.
        $lane = match (true) {
            request()->is('/', 'events*') => 'events',
            request()->is('gamehub*') => 'pulse',
            request()->is('store') => 'store',
            default => '',
        };
        $laneBand = $lane === '' ? 'events' : $lane;
        // Account pages have their own back header and no lanes; Pulse home draws its own.
        $showLanes = ! request()->is('profile', 'bookings', 'account/*', 'legal/*', 'support', 'notifications');
    @endphp
    <header class="topbar topbar--band-{{ $laneBand }} {{ request()->is('events*') || request()->is('/') ? 'topbar--events' : '' }} {{ request()->is('gamehub*') ? 'topbar--gamehub' : '' }}">
        <div class="topbar__inner container">
            <a href="/" class="brand">
                <img src="{{ asset('images/haraan-logo-960.png') }}" alt="Haraan" class="brand__img">
            </a>

            {{-- Mobile header lockup (the app's GreetingHeader). Hidden ≥1025px, where the
                 brand + location pill + nav row takes over. Pulse renders its own copy on
                 the green hero and hides this whole topbar — see site/partials/app-greet. --}}
            @include('site.partials.app-greet', ['onDark' => $laneBand !== 'events'])

            <a class="location-pill" href="#" id="locationToggle" data-location-toggle>
                <span class="location-pill__pin">
                    {{-- Inline SVG so the pin inherits the section accent (body.mode-*
                         already tints this) instead of the lord-icon's hardcoded black. --}}
                    <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                        <path d="M21 10c0 7-9 13-9 13s-9-6-9-13a9 9 0 0 1 18 0z"></path>
                        <circle cx="12" cy="10" r="3"></circle>
                    </svg>
                </span>
                <span class="location-pill__label">
                    <strong>{{ $selectedCity ?? 'All India' }}</strong>
                    <small>{{ $selectedCity ? 'India' : 'Choose city' }}</small>
                </span>
            </a>

            <form action="/search" method="GET" class="topbar__search" role="search">
                <span class="search-icon">
                    {{-- Inline SVG (was a lord-icon with hardcoded black) so it inherits
                         the section accent — blue on Events, green on Pulse — and drops
                         the cdn.lordicon.com dependency. --}}
                    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                        <circle cx="11" cy="11" r="7"></circle>
                        <line x1="21" y1="21" x2="16.65" y2="16.65"></line>
                    </svg>
                </span>
                <input
                    type="text"
                    name="q"
                    class="topbar__search-input"
                    placeholder="Search events, venues, sports..."
                    autocomplete="off"
                    role="combobox"
                    aria-autocomplete="list"
                    aria-expanded="false"
                    aria-controls="searchSuggest"
                >
                {{-- Phone-only rotating hint: "Search for 'Gaurav Gupta Live'". Names come
                     from what is actually on sale (AppServiceProvider::searchHints), so the
                     hint doubles as a teaser. With none, the plain placeholder stays. --}}
                @if(!empty($headerSearchHints))
                    <span class="topbar__hint" aria-hidden="true" data-search-hints='@json($headerSearchHints)'>
                        <span class="topbar__hint-lead">Search for</span>
                        <span class="topbar__hint-roll"><span class="topbar__hint-word">‘{{ $headerSearchHints[0] }}’</span></span>
                    </span>
                @endif
                <div class="search-suggest" id="searchSuggest" role="listbox" hidden></div>
            </form>

            <nav class="topnav" aria-label="Primary">
                <a href="/events" class="topnav__link {{ request()->is('/') || request()->is('events*') ? 'is-active' : '' }}">Events</a>
                <a href="/gamehub" class="topnav__link {{ request()->is('gamehub*') && !request()->is('gamehub/leaderboard*') ? 'is-active' : '' }}">Pulse</a>
                <a href="/store" class="topnav__link {{ request()->is('store') ? 'is-active' : '' }}">Store</a>
            </nav>

            <div class="topbar__actions">
                @if(auth()->check())
                    @php
                        $user = auth()->user();
                        $avatar = $user->avatar ?? null;
                        // normalize avatar URL
                        if (!empty($avatar) && !preg_match('/^(http|https):\/\//', $avatar) && strpos($avatar, '/') !== 0) {
                            $avatar = asset('storage/' . ltrim($avatar, '/'));
                        }
                    @endphp

                    {{-- Desktop reach into the same two inbox lanes the mobile lockup
                         exposes — without these the pages are URL-only up here. --}}
                    <a href="{{ route('site.support') }}" class="topbar__util"
                       aria-label="Support chat{{ ($headerSupportUnread ?? 0) > 0 ? ' — ' . $headerSupportUnread . ' unread' : '' }}">
                        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M21 11.5a8.38 8.38 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.38 8.38 0 0 1-3.8-.9L3 21l1.9-5.7a8.38 8.38 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.38 8.38 0 0 1 3.8-.9h.5a8.48 8.48 0 0 1 8 8v.5z"></path></svg>
                        @if(($headerSupportUnread ?? 0) > 0)<span class="topbar__util-dot" aria-hidden="true"></span>@endif
                    </a>
                    <a href="{{ route('site.notifications') }}" class="topbar__util"
                       aria-label="Notifications{{ ($headerBellUnread ?? 0) > 0 ? ' — ' . $headerBellUnread . ' unread' : '' }}">
                        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9"></path><path d="M13.73 21a2 2 0 0 1-3.46 0"></path></svg>
                        @if(($headerBellUnread ?? 0) > 0)<span class="topbar__util-dot" aria-hidden="true"></span>@endif
                    </a>
                @endif
                @if(auth()->check())
                    <a href="/profile" class="topbar__account-link" title="{{ $user->name ?? 'Account' }}">
                        @if(!empty($avatar))
                            <img src="{{ $avatar }}" alt="Profile" class="topbar__account" />
                        @else
                            {{-- No uploaded photo: inline user glyph that inherits the section
                                 accent, instead of the black flaticon PNG. Real avatars above
                                 stay as photos. --}}
                            <span class="topbar__account topbar__account--placeholder" aria-label="Account">
                                <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                                    <circle cx="12" cy="8" r="4"></circle>
                                    <path d="M4 21c0-4.5 3.6-7.5 8-7.5s8 3 8 7.5"></path>
                                </svg>
                            </span>
                        @endif
                    </a>
                @else
                    <a href="#" class="btn btn--solid" id="loginBtn">Login</a>
                @endif
                <!-- ERP portal link intentionally hidden from public header -->
            </div>
        </div>
    </header>

    @if($showLanes)
        <div class="lanes-band lanes-band--{{ $laneBand }} {{ request()->is('gamehub') ? 'lanes-band--tablet' : '' }}">@include('site.partials.lane-tabs', ['lane' => $lane])</div>
    @endif

    {{-- Account pages are their own place, not a stop on the feed: the app gives them
         a PageHeader (back + title) instead of the greeting/search/tabs, so the phone
         does too. Desktop keeps the topbar — it's the only nav a wide screen has, and
         CSS decides which of the two shows (see .pagebar). --}}
    @if(request()->is('profile', 'bookings', 'account/*', 'legal/*', 'support', 'notifications'))
        <header class="pagebar">
            <button type="button" class="pagebar__back" aria-label="Back" data-back>
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><line x1="19" y1="12" x2="5" y2="12"></line><polyline points="12 19 5 12 12 5"></polyline></svg>
            </button>
            <h1 class="pagebar__title">{{ $title ?? 'Account' }}</h1>
        </header>
    @endif

    <main class="{{ request()->is('gamehub/actionboard/match/*') ? '' : 'container' }}" role="main">
        @yield('content')
    </main>

    {{-- Shared footer: app download + links + brand base.
         Shown across all public pages, omitted on private back-offices (ERP/Admin/Partner),
         bearer ticket passes, and focused checkout pages. --}}
    @php
        $hideFooter = request()->is(
            'erp*', 'admin*', 'control*', 'partner*',
            't/*', 'events/*/book', 'pay',
            'gamehub/actionboard/*/control'
        );
    @endphp
    @unless($hideFooter)
    @php
        $footIsHub = request()->is('gamehub*');
        $footHead  = $footIsHub ? 'Play on the go' : 'Take Haraan with you';
        $footBlurb = $footIsHub
            ? 'Follow live scores, track your stats, and climb the leaderboards from anywhere.'
            : 'Book faster, discover events near you, and keep your tickets in your pocket.';
        $footTag   = $footIsHub ? 'Play. Compete. Climb.' : 'Discover. Book. Play.';
    @endphp
    <div class="mwmark" role="note" aria-label="Made with love in Andhra Pradesh">
        <span>Made with <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 21.2c-.3 0-.6-.1-.8-.3C5.4 15.9 2 12.7 2 8.6 2 5.6 4.3 3.3 7.2 3.3c1.9 0 3.6 1 4.8 2.6 1.2-1.6 2.9-2.6 4.8-2.6 2.9 0 5.2 2.3 5.2 5.3 0 4.1-3.4 7.3-9.2 12.3-.2.2-.5.3-.8.3z"/></svg></span>
        <span>in Andhra Pradesh</span>
    </div>
    <footer class="mfoot" role="contentinfo">
        <span class="mfoot__accent" aria-hidden="true"></span>
        <div class="mfoot__inner">
            <div class="mfoot__cta">
                <div class="mfoot__cta-copy">
                    <strong>{{ $footHead }}</strong>
                    <p>{{ $footBlurb }}</p>
                </div>
                <div class="mfoot__cta-actions">
                    <a class="mfoot__play" href="https://play.google.com/store/apps/details?id=com.haraan.app" target="_blank" rel="noopener" aria-label="Get the Haraan app on Google Play">
                        <svg viewBox="0 0 24 24" aria-hidden="true">
                            <path fill="#00E3A5" d="M4.1 1.9 14.6 12 4.1 22.1c-.4-.2-.7-.7-.7-1.3V3.2c0-.6.3-1.1.7-1.3z"/>
                            <path fill="#3DDCFF" d="M17.7 9.1 5.6 2l9 8.7z"/>
                            <path fill="#FFC933" d="m14.6 12 3.1-2.9 3 1.7c1 .6 1 1.9 0 2.4l-3 1.7z"/>
                            <path fill="#FF5C6C" d="m14.6 12-9 10 12.1-7.1z"/>
                        </svg>
                        <span><small>GET IT ON</small><b>Google Play</b></span>
                    </a>
                </div>
            </div>

            <div class="mfoot__cols">
                <nav class="mfoot__col" aria-label="Explore">
                    <h4>Explore</h4>
                    <a href="/events">Events</a>
                    <a href="/gamehub">Pulse Venues</a>
                    <a href="/gamehub/actionboard">ActionBoard</a>
                    <a href="/gamehub/leaderboard">Leaderboard</a>
                </nav>
                <nav class="mfoot__col" aria-label="Sports & Turfs">
                    <h4>Play & Score</h4>
                    <a href="{{ url('/gamehub?sport=Cricket') }}">Cricket Turfs</a>
                    <a href="{{ url('/gamehub?sport=Badminton') }}">Badminton Courts</a>
                    <a href="{{ url('/gamehub?sport=Football') }}">Football Grounds</a>
                    <a href="{{ url('/gamehub/actionboard') }}">Live Matches</a>
                    @if(\App\Support\PlatformRules::bool('ball_tracking_web.enabled'))
                        <a href="{{ url('/ball-tracking') }}">Ball Tracking</a>
                    @endif
                </nav>
                <nav class="mfoot__col" aria-label="Your account">
                    <h4>Your Account</h4>
                    <a href="/profile">My Profile</a>
                    <a href="/bookings">My Bookings</a>
                    <a href="/notifications">Notifications</a>
                    <a href="/support">Help & Support</a>
                </nav>
                <nav class="mfoot__col" aria-label="Help and legal">
                    <h4>Company & Legal</h4>
                    <a href="{{ route('site.legal', 'terms') }}">Terms of Service</a>
                    <a href="{{ route('site.legal', 'privacy') }}">Privacy Policy</a>
                    <a href="/partner/login">Partner Portal</a>
                </nav>
            </div>

            <div class="mfoot__base">
                <div class="mfoot__brand">
                    <img src="{{ asset('images/haraan-logo-960.png') }}" alt="Haraan">
                    <span class="mfoot__tag">{{ $footTag }}</span>
                </div>
                <div class="mfoot__meta">
                    <small>© {{ date('Y') }} Haraan. All rights reserved.</small>
                    <span class="mfoot__made">Made in India</span>
                </div>
            </div>
        </div>
    </footer>
    @endunless

    <!-- Premium Login Modal -->
    {{-- The floating login modal is hidden on the /login page itself — that page renders the
         same design inline, and two copies would collide on the shared element ids. --}}
    @unless(request()->routeIs('site.login'))
    <style>
        .auth-modal .pw-form .auth-field { margin-bottom: 13px; text-align: left; }
        .auth-modal .pw-form .auth-field label { display: block; font-size: 12px; font-weight: 700; color: #475569; margin-bottom: 6px; letter-spacing: .01em; }
        .auth-modal .pw-form .auth-input { width: 100%; box-sizing: border-box; height: 46px; padding: 0 14px; font-size: 15px; color: #0F172A; background: #F8FAFC; border: 1.5px solid #E2E8F0; border-radius: 12px; transition: border-color .15s, box-shadow .15s, background .15s; }
        .auth-modal .pw-form .auth-input::placeholder { color: #94A3B8; }
        .auth-modal .pw-form .auth-input:focus { outline: none; background: #fff; border-color: #2563EB; box-shadow: 0 0 0 3px rgba(37,99,235,.14); }
        .auth-modal .pw-form .pw-meta { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin: -2px 0 14px; }
        .auth-modal .pw-form .pw-meta a { font-size: 12.5px; font-weight: 600; color: #2563EB; text-decoration: none; }
        .auth-modal .pw-form .pw-meta a:hover { text-decoration: underline; }
        .auth-modal .pw-form .pw-switch { color: #0F172A; }
        .auth-modal .pw-form .auth-row { display: flex; gap: 10px; }
        /* `hidden` must beat the flex display above, or Age/Gender leak into login mode. */
        .auth-modal .pw-form .auth-row[hidden] { display: none; }
        .auth-modal .pw-form .auth-row .auth-field { flex: 1; margin-bottom: 13px; }
        .auth-modal .pw-form select.auth-input { appearance: none; -webkit-appearance: none; background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='12' height='12' viewBox='0 0 24 24' fill='none' stroke='%2394A3B8' stroke-width='2.5' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpolyline points='6 9 12 15 18 9'%3E%3C/polyline%3E%3C/svg%3E"); background-repeat: no-repeat; background-position: right 13px center; padding-right: 34px; }
    </style>
    <div id="loginModal" class="auth-modal" aria-hidden="true"@if($errors->any() || session('error')) data-open-on-error="1"@endif>
        <div class="auth-modal__backdrop" id="loginBackdrop"></div>
        <div class="auth-modal__card" role="dialog" aria-modal="true" aria-label="Login to Haraan">
            <button class="auth-modal__close" id="closeLogin" aria-label="Close login">
                <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><line x1="18" y1="6" x2="6" y2="18"></line><line x1="6" y1="6" x2="18" y2="18"></line></svg>
            </button>
            
            <div class="auth-modal__header">
                <div class="auth-modal__logo">
                    <img src="{{ asset('images/haraan-logo-blue.png') }}" alt="Haraan">
                    <span class="auth-modal__tag">Login</span>
                </div>
            </div>

            <div class="auth-modal__body">
                @if(session('whatsapp_phone'))
                    <h3>Verify OTP</h3>
                    <p class="subtitle">Enter the 6-digit code sent to your WhatsApp.</p>
                    
                    @if(session('success'))
                        <div class="auth-alert auth-alert--ok" role="status">{{ session('success') }}</div>
                    @endif

                    @if(session('error'))
                        <div class="auth-alert" role="alert">{{ session('error') }}</div>
                    @endif

                    <form method="post" action="{{ route('whatsapp.verify.submit') }}" class="phone-form">
                        @csrf
                        <div class="field" style="margin-bottom: 15px;">
                            <input
                                type="text"
                                name="otp"
                                class="otp-input"
                                placeholder="123456"
                                required
                                maxlength="6"
                                inputmode="numeric"
                                autocomplete="one-time-code"
                            >
                        </div>
                        <button type="submit" class="btn btn--solid btn--full btn--large">Verify & Login</button>
                    </form>

                    <div class="auth-modal__footer" style="margin-top: 15px; text-align: center;">
                        <p><a href="{{ route('whatsapp.cancel') }}">Change Phone Number</a></p>
                    </div>
                    
                    <script>
                        document.addEventListener('DOMContentLoaded', () => {
                            setTimeout(() => {
                                const loginBtn = document.getElementById('loginBtn');
                                if(loginBtn) { loginBtn.click(); }
                            }, 50);
                        });
                    </script>
                @else
                    <style>
                        .auth-modal__choices { display: flex; flex-direction: column; gap: 12px; }
                        .auth-modal__choices[hidden] { display: none; } /* flex above would otherwise defeat [hidden] */
                        .auth-modal .auth-google__btn { width: 100%; display: flex; justify-content: center; min-height: 50px; }
                        .auth-modal .auth-google__error { color: #B91C1C; font-size: 12.5px; font-weight: 600; text-align: center; margin: 2px 0 0; }
                        .auth-modal__opt { position: relative; width: 100%; height: 50px; border: 1.5px solid #E2E7F0; border-radius: 12px; background: #fff; cursor: pointer; font-family: 'Plus Jakarta Sans', sans-serif; font-size: 15px; font-weight: 700; color: #1F2937; display: flex; align-items: center; justify-content: center; transition: border-color .15s, background .15s; }
                        .auth-modal__opt:hover { border-color: #C7D0DE; background: #F9FAFC; }
                        .auth-modal__opt svg { position: absolute; left: 16px; width: 20px; height: 20px; }
                        .auth-modal__panel[hidden] { display: none; }
                        .auth-modal__back { display: inline-flex; align-items: center; gap: 6px; background: none; border: 0; padding: 0; margin: 0 0 16px; cursor: pointer; color: #64748B; font-size: 13px; font-weight: 600; }
                        .auth-modal__back:hover { color: #2563EB; }
                        .auth-modal__back svg { width: 15px; height: 15px; }
                    </style>
                    <h3>Get started</h3>
                    <p class="subtitle">One account for both lanes — tickets and play.</p>

                    @if(session('error'))
                        <div class="auth-alert" role="alert">{{ session('error') }}</div>
                    @endif
                    @if($errors->any())
                        <div class="auth-alert" role="alert">{{ $errors->first() }}</div>
                    @endif

                    {{-- BookMyShow-style: uniform choices; the chosen method reveals its
                         panel. Google renders into .auth-google__btn (site.js). --}}
                    <div class="auth-modal__choices" data-mlgn-choices>
                        @if(config('services.google.client_id'))
                            <div class="auth-google"><div class="auth-google__btn"></div></div>
                            <p class="auth-google__error" role="alert" hidden></p>
                        @endif
                        @if(config('services.firebase.api_key'))
                            <button type="button" class="auth-modal__opt" data-mlgn-open="phone">
                                <svg viewBox="0 0 24 24" fill="none" stroke="#2563EB" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72c.13.96.36 1.9.7 2.81a2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45c.9.34 1.85.57 2.81.7A2 2 0 0 1 22 16.92z"/></svg>
                                Continue with phone
                            </button>
                        @endif
                        <button type="button" class="auth-modal__opt" data-mlgn-open="email">
                            <svg viewBox="0 0 24 24" fill="none" stroke="#64748B" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="2" y="4" width="20" height="16" rx="2"/><path d="m22 7-10 6L2 7"/></svg>
                            Continue with Email
                        </button>
                    </div>

                    @if(config('services.firebase.api_key'))
                        <div class="auth-modal__panel" data-mlgn-panel="phone" hidden>
                            <button type="button" class="auth-modal__back" data-mlgn-back>
                                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="m15 18-6-6 6-6"/></svg>
                                All sign-in options
                            </button>
                            @include('site.partials.auth-phone')
                        </div>
                    @endif

                    <div class="auth-modal__panel" data-mlgn-panel="email" hidden>
                        <button type="button" class="auth-modal__back" data-mlgn-back>
                            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="m15 18-6-6 6-6"/></svg>
                            All sign-in options
                        </button>
                        <form class="pw-form" id="mAuthForm" method="POST" action="{{ route('site.password.login') }}" data-mode="login">
                        @csrf
                        <div class="auth-field auth-field--signup" id="mNameField" hidden>
                            <label for="mAuthName">Name</label>
                            <input type="text" name="name" id="mAuthName" class="auth-input" placeholder="Your name" autocomplete="name" maxlength="60" disabled>
                        </div>
                        <div class="auth-row auth-field--signup" hidden>
                            <div class="auth-field">
                                <label for="mAuthAge">Age</label>
                                <input type="number" name="age" id="mAuthAge" class="auth-input" placeholder="Age" min="5" max="120" inputmode="numeric" disabled>
                            </div>
                            <div class="auth-field">
                                <label for="mAuthGender">Gender</label>
                                <select name="gender" id="mAuthGender" class="auth-input" disabled>
                                    <option value="">Select</option>
                                    <option value="Male">Male</option>
                                    <option value="Female">Female</option>
                                    <option value="Other">Other</option>
                                </select>
                            </div>
                        </div>
                        <div class="auth-field">
                            <label for="mAuthEmail">Email</label>
                            <input type="email" name="email" id="mAuthEmail" class="auth-input" placeholder="you@example.com" value="{{ old('email') }}" required autocomplete="email" autocapitalize="off" spellcheck="false">
                        </div>
                        <div class="auth-field">
                            <label for="mAuthPassword">Password</label>
                            <input type="password" name="password" id="mAuthPassword" class="auth-input" placeholder="Your password" required autocomplete="current-password" minlength="6">
                        </div>
                        <div class="pw-meta">
                            <a href="#" id="mSignupToggle" class="pw-switch">Create new account</a>
                            <a href="{{ route('site.password.request') }}" class="pw-forgot-link" id="mForgotLink">Forgot password?</a>
                        </div>
                        <button type="submit" class="btn btn--solid btn--full btn--large" id="mAuthSubmit">Continue</button>
                        </form>
                    </div>

                    <script>
                        (function () {
                            var body = document.querySelector('.auth-modal__body');
                            if (!body) return;
                            var choices = body.querySelector('[data-mlgn-choices]');
                            var panels = body.querySelectorAll('[data-mlgn-panel]');

                            function open(name) {
                                if (choices) choices.hidden = true;
                                panels.forEach(function (p) { p.hidden = p.getAttribute('data-mlgn-panel') !== name; });
                                var active = body.querySelector('[data-mlgn-panel="' + name + '"]');
                                var f = active && active.querySelector('input, select');
                                if (f) setTimeout(function () { f.focus(); }, 30);
                            }
                            function back() {
                                panels.forEach(function (p) { p.hidden = true; });
                                if (choices) choices.hidden = false;
                            }
                            body.querySelectorAll('[data-mlgn-open]').forEach(function (b) { b.addEventListener('click', function () { open(b.getAttribute('data-mlgn-open')); }); });
                            body.querySelectorAll('[data-mlgn-back]').forEach(function (b) { b.addEventListener('click', back); });

                            // Email panel: toggle between "log in" and "sign up" (extra fields).
                            var form = document.getElementById('mAuthForm');
                            if (form) {
                                var toggle = document.getElementById('mSignupToggle');
                                var nameInput = document.getElementById('mAuthName');
                                var pwInput = document.getElementById('mAuthPassword');
                                var submit = document.getElementById('mAuthSubmit');
                                var forgot = document.getElementById('mForgotLink');

                                function setMode(signup) {
                                    form.dataset.mode = signup ? 'signup' : 'login';
                                    // Disabled inputs are NOT submitted, so login mode stays clean.
                                    form.querySelectorAll('.auth-field--signup').forEach(function (el) { el.hidden = !signup; });
                                    form.querySelectorAll('.auth-field--signup input, .auth-field--signup select').forEach(function (inp) { inp.disabled = !signup; });
                                    nameInput.required = signup;
                                    submit.textContent = signup ? 'Create account' : 'Continue';
                                    toggle.textContent = signup ? 'Have an account? Log in' : 'Create new account';
                                    if (forgot) forgot.hidden = signup;
                                    pwInput.setAttribute('autocomplete', signup ? 'new-password' : 'current-password');
                                    if (signup) nameInput.focus();
                                }
                                toggle.addEventListener('click', function (e) { e.preventDefault(); setMode(form.dataset.mode !== 'signup'); });
                            }

                            // A server-side validation error means email was tried — reveal that panel.
                            @if($errors->any() && old('email'))
                                open('email');
                            @endif
                        })();
                    </script>

                    <div class="auth-modal__footer">
                        <p>By continuing, you agree to our <a href="{{ route('site.legal', 'terms') }}">Terms of Service</a> and <a href="{{ route('site.legal', 'privacy') }}">Privacy Policy</a></p>
                    </div>
                @endif
            </div>
        </div>
    </div>
    @endunless

    {{-- One-time "tell us about you" prompt: age + gender for logged-in users who
         are missing both. Google can't supply these, so we ask once — the data
         feeds the per-event Audience analytics. Only fills blanks; never overwrites. --}}
    @auth
        @if(blank(auth()->user()->age) && blank(auth()->user()->gender) && ! session('demographics_prompt_dismissed'))
        <style>
            .demo-prompt { display: none; position: fixed; inset: 0; z-index: 1200; place-items: center; padding: 18px; }
            .demo-prompt__backdrop { position: absolute; inset: 0; background: rgba(15,23,42,.55); backdrop-filter: blur(2px); }
            .demo-prompt__card { position: relative; width: 100%; max-width: 360px; background: #fff; border-radius: 20px; padding: 24px 22px; box-shadow: 0 24px 60px rgba(15,23,42,.28); }
            .demo-prompt__card h3 { margin: 0 0 6px; font-size: 19px; font-weight: 800; color: #0F172A; letter-spacing: -.02em; }
            .demo-prompt__card p { margin: 0 0 16px; font-size: 13px; color: #64748B; line-height: 1.5; }
            .demo-prompt__close { position: absolute; top: 12px; right: 12px; width: 30px; height: 30px; border: 0; background: #F1F5F9; border-radius: 50%; color: #64748B; cursor: pointer; font-size: 16px; line-height: 1; }
            .demo-row { display: flex; gap: 10px; }
            .demo-row .demo-field { flex: 1; margin-bottom: 14px; text-align: left; }
            .demo-field label { display: block; font-size: 12px; font-weight: 700; color: #475569; margin-bottom: 6px; }
            .demo-field input, .demo-field select { width: 100%; box-sizing: border-box; height: 46px; padding: 0 14px; font-size: 15px; color: #0F172A; background: #F8FAFC; border: 1.5px solid #E2E8F0; border-radius: 12px; }
            .demo-field select { appearance: none; -webkit-appearance: none; background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='12' height='12' viewBox='0 0 24 24' fill='none' stroke='%2394A3B8' stroke-width='2.5' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpolyline points='6 9 12 15 18 9'%3E%3C/polyline%3E%3C/svg%3E"); background-repeat: no-repeat; background-position: right 13px center; padding-right: 34px; }
            .demo-field input:focus, .demo-field select:focus { outline: none; background: #fff; border-color: #2563EB; box-shadow: 0 0 0 3px rgba(37,99,235,.14); }
            .demo-skip { display: block; width: 100%; margin: 10px 0 0; padding: 6px; border: 0; background: none; color: #94A3B8; font-size: 12.5px; font-weight: 600; cursor: pointer; }
            .demo-skip:hover { color: #64748B; text-decoration: underline; }
        </style>
        <div id="demoPrompt" class="demo-prompt" aria-hidden="true">
            <div class="demo-prompt__backdrop" id="demoBackdrop"></div>
            <div class="demo-prompt__card" role="dialog" aria-modal="true" aria-label="Tell us a bit about you">
                <button type="button" class="demo-prompt__close" id="demoClose" aria-label="Close">&times;</button>
                <h3>Tell us a bit about you</h3>
                <p>It helps organisers plan better events for you. Takes 5 seconds.</p>
                <form method="POST" action="{{ route('site.account.demographics') }}">
                    @csrf
                    {{-- Phone OTP sign-ups have no name yet (created as the placeholder
                         "Member"), so ask for it here. Google users already have a real
                         name, so they don't see this field — just age + gender as before. --}}
                    @if(blank(auth()->user()->name) || auth()->user()->name === 'Member')
                        <div class="demo-field" style="margin-bottom: 14px; text-align: left;">
                            <label for="dpName">Name</label>
                            <input type="text" name="name" id="dpName" maxlength="60" placeholder="Your full name" autocomplete="name" required>
                        </div>
                    @endif
                    <div class="demo-row">
                        <div class="demo-field">
                            <label for="dpAge">Age</label>
                            <input type="number" name="age" id="dpAge" min="5" max="120" inputmode="numeric" placeholder="Age">
                        </div>
                        <div class="demo-field">
                            <label for="dpGender">Gender</label>
                            <select name="gender" id="dpGender">
                                <option value="">Select</option>
                                <option value="Male">Male</option>
                                <option value="Female">Female</option>
                                <option value="Other">Other</option>
                            </select>
                        </div>
                    </div>
                    <button type="submit" class="btn btn--solid btn--full btn--large">Save</button>
                    <button type="submit" name="skip" value="1" class="demo-skip" formnovalidate>Skip for now</button>
                </form>
            </div>
        </div>
        <script>
            (function () {
                var p = document.getElementById('demoPrompt');
                if (!p) return;
                // Auto-open once per browser session; navigations within the session won't nag.
                if (!sessionStorage.getItem('demoPromptShown')) {
                    sessionStorage.setItem('demoPromptShown', '1');
                    setTimeout(function () { p.setAttribute('aria-hidden', 'false'); p.style.display = 'grid'; }, 700);
                }
                function hide() { p.setAttribute('aria-hidden', 'true'); p.style.display = 'none'; }
                document.getElementById('demoClose')?.addEventListener('click', hide);
                document.getElementById('demoBackdrop')?.addEventListener('click', hide);
            })();
        </script>
        @endif
    @endauth

    @unless($hideFooter)
        @include('site.partials.app-prompt')
    @endunless

    <!-- Location selector — bottom sheet -->
    <div id="locationModal" class="location-modal" aria-hidden="true">
        <div class="location-modal__backdrop" id="locationBackdrop"></div>
        <div class="location-sheet" role="dialog" aria-modal="true" aria-labelledby="locationTitle">
            <span class="location-sheet__grab" aria-hidden="true"></span>

            <header class="location-sheet__head">
                <div class="location-sheet__heading">
                    <h3 id="locationTitle" class="location-sheet__title">Choose your city</h3>
                    <p class="location-sheet__sub" id="locationCurrent">Set where you want to play &amp; attend</p>
                </div>
                <button id="closeLocation" class="location-sheet__close" aria-label="Close">
                    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" aria-hidden="true"><line x1="18" y1="6" x2="6" y2="18"></line><line x1="6" y1="6" x2="18" y2="18"></line></svg>
                </button>
            </header>

            <div class="location-sheet__body" id="locationBody">
                <label class="loc-search">
                    <svg class="loc-search__icon" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="11" cy="11" r="7"></circle><line x1="21" y1="21" x2="16.65" y2="16.65"></line></svg>
                    <input type="search" id="locationSearch" placeholder="Search a city, area or place" autocomplete="off" spellcheck="false">
                </label>

                <button id="useCurrent" class="loc-current">
                    <span class="loc-current__icon" aria-hidden="true">
                        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polygon points="3 11 22 2 13 21 11 13 3 11"></polygon></svg>
                    </span>
                    <span class="loc-current__text">
                        <span class="loc-current__title">Use my current location</span>
                        <span class="loc-current__sub">Find events &amp; venues near you</span>
                    </span>
                    <svg class="loc-current__chev" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="9 18 15 12 9 6"></polyline></svg>
                </button>

                <section class="loc-group" id="locRecentWrap" hidden>
                    <h4 class="loc-group__label">Recent</h4>
                    <div id="locRecent" class="loc-chips" role="list"></div>
                </section>

                <section class="loc-group" id="locPopularWrap">
                    <h4 class="loc-group__label">Popular cities</h4>
                    <div id="popularCities" class="loc-chips" role="list"></div>
                </section>

                <section class="loc-group loc-group--list">
                    <h4 class="loc-group__label" id="locAllLabel">All cities</h4>
                    <div id="allCities" class="loc-rows" role="list"></div>
                    {{-- Google Places suggestions while searching — any area, town or
                         landmark, not just the curated city list. --}}
                    <div id="locPlacesWrap" class="loc-places" hidden>
                        <h4 class="loc-group__label">Places</h4>
                        <div id="locPlaces" class="loc-rows" role="list"></div>
                        <p class="loc-places__credit">Powered by Google</p>
                    </div>
                    <div id="locEmpty" class="loc-empty" hidden>
                        <span class="loc-empty__icon" aria-hidden="true">
                            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M21 10c0 7-9 13-9 13s-9-6-9-13a9 9 0 0 1 18 0z"></path><circle cx="12" cy="10" r="3"></circle></svg>
                        </span>
                        <p class="loc-empty__title">No matching city</p>
                        <p class="loc-empty__sub">Check the spelling, or pick one from the list.</p>
                    </div>
                </section>
            </div>
        </div>
    </div>

    {{-- Real-time content updates (Reverb). No-op unless BROADCAST_CONNECTION=reverb. --}}
    @php($reverb = config('broadcasting.connections.reverb'))
    <script>
        window.HaraanRealtime = {
            enabled: {{ config('broadcasting.default') === 'reverb' ? 'true' : 'false' }},
            key: @json($reverb['key'] ?? null),
            host: @json($reverb['options']['host'] ?? null),
            port: {{ (int) ($reverb['options']['port'] ?? 443) }},
            scheme: @json($reverb['options']['scheme'] ?? 'https'),
        };
    </script>
    @if(config('broadcasting.default') === 'reverb')
        {{-- defer: off the critical path, and deferred scripts still run in order,
             so realtime.js always finds Pusher loaded. --}}
        <script src="https://js.pusher.com/8.2/pusher.min.js" defer></script>
        <script src="{{ $assetVer('js/realtime.js') }}" defer></script>
    @endif

    {{-- "Continue with Google" (Google Identity Services). Loaded only when an OAuth
         client is configured. GIS renders its own button into every .auth-google__btn
         slot and hands us an ID token, which we post to the session-login route. --}}
    @if(config('services.google.client_id') && !auth()->check())
        <script>
            window.HaraanGoogleAuth = {
                clientId: @json(config('services.google.client_id')),
                postUrl: @json(route('google.web.login')),
            };
        </script>
        <script src="https://accounts.google.com/gsi/client" async defer></script>
    @endif

    {{-- Phone sign-in (Firebase SMS OTP). Loaded only when a web API key is configured
         and the visitor is signed out. The compat SDK is loaded before our init script
         (not async) so `firebase` is ready; firebase-phone-auth.js also polls to be safe. --}}
    @if(config('services.firebase.api_key') && !auth()->check())
        <script>
            window.HaraanFirebase = {
                apiKey: @json(config('services.firebase.api_key')),
                authDomain: @json(config('services.firebase.auth_domain')),
                projectId: @json(config('services.firebase.project_id')),
                appId: @json(config('services.firebase.app_id')),
            };
        </script>
        {{-- ~250 KB of SDK that only the sign-in sheet needs — deferred so it no
             longer blocks the page; defer keeps the three in order. --}}
        <script src="https://www.gstatic.com/firebasejs/10.12.5/firebase-app-compat.js" defer></script>
        <script src="https://www.gstatic.com/firebasejs/10.12.5/firebase-auth-compat.js" defer></script>
        <script src="{{ $assetVer('js/firebase-phone-auth.js') }}" defer></script>
    @endif

    <script>
        window.HaraanGoogleMapsKey = @json(config('services.google_maps.key'));
    </script>
    <script src="{{ $assetVer('js/site.js') }}"></script>
    <script src="{{ $assetVer('js/for-you-motion.js') }}" defer></script>
    @if(session('show_login'))
        <script>
            document.addEventListener('DOMContentLoaded', () => {
                setTimeout(() => {
                    const loginBtn = document.getElementById('loginBtn');
                    if(loginBtn) { loginBtn.click(); }
                }, 100);
            });
        </script>
    @endif
</body>
</html>
