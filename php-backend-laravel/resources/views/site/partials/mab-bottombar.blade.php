{{--
    The app's bottom bar (HaraanFloatingNav.kt) — the ONE bottom bar, shared by every
    app-parity mobile screen (the board, the Home feed, Chat).

    Usage: @include('site.partials.mab-bottombar', ['active' => 'Matches'])
    `active` is one of Home | Matches | Chat | Alerts | Player.

    Ported as the app draws it (2026-12-04):
      · A floating white capsule (16px in from the sides, 64px tall, fully rounded,
        hairline edge, wide tinted shadow).
      · The selected tab OPENS into a blue-tint pill carrying its glyph and its name;
        every other tab is a glyph alone, no labels. The slot's width is the selection:
        flex-grow springs 1 → 2.6, so as one opens the last one closes.
      · Glyphs are the app's MemberNavIcons — the partner app's hand: outline at
        1.7 at rest, 2.05 + one element filled when selected, on the same skeleton,
        cross-dissolved. Matches is the corner flag, Chat a speech bubble.
      · The Player tab is the account's own face, slate hairline ring at rest, blue
        when here.
    A tap moves the pill at once (before the next page loads), so the bar answers the
    finger the way the app's does.

    Home and Chat are the app's destinations: Home is the social feed, Chat is
    player-to-player messaging.
--}}
@php
    $active = $active ?? '';
    $barMe = auth()->user();
    $barAvatar = $barMe->avatar ?? null;
    if (!empty($barAvatar) && !preg_match('~^https?://~i', $barAvatar) && !str_starts_with($barAvatar, '/')) {
        $barAvatar = asset('storage/' . ltrim($barAvatar, '/'));
    }

    // MemberNavIcons, path for path. [outline svg body, active svg body].
    $s = fn (string $d, string $w) => '<path d="' . $d . '" fill="none" stroke="currentColor" stroke-width="' . $w . '" stroke-linecap="round" stroke-linejoin="round"/>';
    $f = fn (string $d, string $a = '1') => '<path d="' . $d . '" fill="currentColor" fill-opacity="' . $a . '"/>';
    $house = 'M3.7 10.3 L12 3.9 L20.3 10.3 V18.5 A2 2 0 0 1 18.3 20.5 H5.7 A2 2 0 0 1 3.7 18.5 Z';
    $door = 'M10 20.5 V16.4 A2 2 0 0 1 14 16.4 V20.5';
    $flag = 'M7.2 3.6 V20.4 M7.2 4.8 H18.2 L14.8 8.5 L18.2 12.2 H7.2';
    $pennant = 'M7.2 4.8 H18.2 L14.8 8.5 L18.2 12.2 H7.2 Z';
    $bubble = 'M4 6.6 A2.8 2.8 0 0 1 6.8 3.8 H17.2 A2.8 2.8 0 0 1 20 6.6 V13.8 A2.8 2.8 0 0 1 17.2 16.6 H11.2 L7.2 19.9 V16.6 H6.8 A2.8 2.8 0 0 1 4 13.8 Z';
    $lines = 'M8.4 8.6 H15.6 M8.4 11.8 H12.8';
    $bell = 'M6.3 16.6 V11.1 A5.7 5.7 0 0 1 17.7 11.1 V16.6 L19.3 18.3 H4.7 Z';
    $knob = 'M12 3.4 V5.4';
    $clapper = 'M10.1 20.6 A1.9 1.9 0 0 0 13.9 20.6';
    $clapperSolid = 'M10.1 20.4 H13.9 A1.9 1.9 0 0 1 10.1 20.4 Z';
    $head = 'M8.3 8 A3.7 3.7 0 1 1 15.7 8 A3.7 3.7 0 1 1 8.3 8 Z';
    $shoulders = 'M4.6 20.4 V19.4 A4.8 4.8 0 0 1 9.4 14.6 H14.6 A4.8 4.8 0 0 1 19.4 19.4 V20.4';
    $I = '1.7'; $O = '2.05';
    $glyphs = [
        'Home' => [$s($house, $I) . $s($door, $I), $s($house, $O) . $f("$door Z")],
        'Matches' => [$s($flag, $I), $f($pennant, '.28') . $s($flag, $O)],
        'Chat' => [$s($bubble, $I) . $s($lines, $I), $f($bubble, '.15') . $s($bubble, $O) . $s($lines, $I)],
        'Alerts' => [$s($bell, $I) . $s($knob, $I) . $s($clapper, $I), $f($bell, '.15') . $s($bell, $O) . $s($knob, $O) . $f($clapperSolid)],
        'Player' => [$s($head, $I) . $s($shoulders, $I), $f($head) . $s($shoulders, $O)],
    ];
    $authed = auth()->check();
    $tabs = [
        ['Home', route('site.feed'), false],
        ['Matches', route('site.gamehub.actionboard'), false],
        ['Chat', $authed ? route('site.chat') : '#', ! $authed],
        ['Alerts', $authed ? route('site.notifications') : '#', ! $authed],
        ['Player', $authed ? '/profile' : '#', ! $authed],
    ];
@endphp

@once
<style>
/* ── Floating bottom bar (HaraanFloatingNav) ───────────────────────────── */
.mab__nav {
    position: fixed; left: 16px; right: 16px; bottom: calc(10px + env(safe-area-inset-bottom, 0px)); z-index: 70;
    height: 64px; padding: 6px; box-sizing: border-box;
    background: #fff; border-radius: 32px; border: 1px solid #E6EAF0;
    box-shadow: 0 12px 28px -6px rgba(15, 27, 51, .18), 0 2px 8px rgba(15, 27, 51, .06);
    display: flex; align-items: stretch; gap: 2px;
}
.mab__navi {
    position: relative; flex: 1 1 0; min-width: 0;
    display: flex; align-items: center; justify-content: center;
    text-decoration: none; color: #677285; font-family: inherit;
    -webkit-tap-highlight-color: transparent; cursor: pointer;
    /* Slightly under-damped, like the app's spring(0.72, 380): the open slot
       overshoots its width a touch and settles. */
    transition: flex-grow .42s cubic-bezier(.3, 1.35, .5, 1), transform .16s cubic-bezier(.3, 1.4, .5, 1);
}
.mab__navi.is-on { flex-grow: 2.6; color: #2563EB; }
.mab__navi:active { transform: scale(.9); }
/* The pill — scales and fades with the slot so it travels with the width. */
.mab__navi::before {
    content: ""; position: absolute; inset: 0; border-radius: 26px;
    background: rgba(37, 99, 235, .10);
    opacity: 0; transform: scale(.82);
    transition: opacity .3s ease, transform .42s cubic-bezier(.3, 1.35, .5, 1);
}
.mab__navi.is-on::before { opacity: 1; transform: scale(1); }
.mab__navin { position: relative; display: inline-flex; align-items: center; padding: 0 10px; min-width: 0; }
.mab__navg { position: relative; width: 24px; height: 24px; flex: 0 0 auto; }
.mab__navg svg { position: absolute; inset: .5px; width: 23px; height: 23px; transition: opacity .3s ease, transform .42s cubic-bezier(.3, 1.35, .5, 1); }
.mab__navg .is-a { opacity: 0; transform: scale(.9); }
.mab__navi.is-on .mab__navg .is-o { opacity: 0; }
.mab__navi.is-on .mab__navg .is-a { opacity: 1; transform: scale(1); }
/* The word takes no room while closed and only shows once the slot has opened,
   so it never squeezes or wraps mid-flight. */
.mab__navl {
    max-width: 0; margin-left: 0; overflow: hidden; white-space: nowrap; opacity: 0;
    font-size: 13.5px; font-weight: 700; letter-spacing: -.1px; line-height: 1;
    transform: translateX(-6px);
    transition: max-width .42s cubic-bezier(.3, 1.2, .5, 1), margin-left .42s ease, opacity .2s ease, transform .42s ease;
}
.mab__navi.is-on .mab__navl {
    max-width: 90px; margin-left: 7px; opacity: 1; transform: none;
    transition: max-width .42s cubic-bezier(.3, 1.2, .5, 1), margin-left .42s ease, opacity .24s ease .14s, transform .42s ease;
}
@media (hover: hover) {
    .mab__navi:not(.is-on):hover { color: #2563EB; }
}
@media (prefers-reduced-motion: reduce) {
    .mab__navi, .mab__navi::before, .mab__navg svg, .mab__navl { transition: none !important; }
}

/* Player slot — the account's own face. Hairline ring at rest, blue when here. */
.mab__ava {
    position: absolute; inset: 0; border-radius: 50%; box-sizing: border-box;
    border: 1px solid #E6EAF0; padding: 1px; background: #fff;
    transition: border-color .3s ease, padding .3s ease, border-width .3s ease;
}
.mab__navi.is-on .mab__ava { border: 1.8px solid #2563EB; padding: 2px; }
.mab__ava img { display: block; width: 100%; height: 100%; object-fit: cover; border-radius: 50%; }
</style>
@endonce

<nav class="mab__nav" aria-label="Main">
    @foreach ($tabs as [$label, $href, $needsLogin])
        @php $on = $active === $label; $useFace = $label === 'Player' && !empty($barAvatar); @endphp
        <a class="mab__navi{{ $on ? ' is-on' : '' }}" href="{{ $href }}" aria-label="{{ $label === 'Player' && ! $authed ? 'Log in' : $label }}"
           @if ($needsLogin) data-login-open @endif @if ($on) aria-current="page" @endif>
            <span class="mab__navin">
                <span class="mab__navg">
                    {{-- The glyph is always drawn; a face, when there is one, lies over it,
                         and a broken photo removes itself to show the glyph again. --}}
                    <svg class="is-o" viewBox="0 0 24 24" aria-hidden="true">{!! $glyphs[$label][0] !!}</svg>
                    <svg class="is-a" viewBox="0 0 24 24" aria-hidden="true">{!! $glyphs[$label][1] !!}</svg>
                    @if ($useFace)
                        <span class="mab__ava"><img src="{{ $barAvatar }}" alt="" loading="lazy" onerror="this.parentNode.remove()"></span>
                    @endif
                </span>
                <span class="mab__navl" aria-hidden="true">{{ $label }}</span>
            </span>
        </a>
    @endforeach
</nav>
@once
<script>
// Move the pill the instant a tab is tapped, so the bar glides while the next page
// loads (the app's bar answers before the screen changes). Login-gated tabs open the
// sheet instead and leave the selection where it is.
document.addEventListener('click', function (e) {
    var a = e.target.closest && e.target.closest('.mab__navi');
    if (!a || a.hasAttribute('data-login-open') || e.metaKey || e.ctrlKey || e.shiftKey) return;
    var nav = a.parentNode;
    nav.querySelectorAll('.mab__navi.is-on').forEach(function (x) { x.classList.remove('is-on'); });
    a.classList.add('is-on');
});
</script>
@endonce
