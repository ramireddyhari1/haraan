{{-- "Get the Haraan app": a small card that drops from the top for people who are signed in.
     On a phone the button opens Google Play; on a computer there is a code to scan. Words, on/off
     and how often: /control → App updates (app.web_prompt_*). Never on an iPhone (there is no
     iPhone app), and never over the one-time "tell us about you" card. --}}
@auth
@if(\App\Support\PlatformRules::bool('app.web_prompt_enabled'))
@php $getAppLink = \App\Support\PlatformRules::string('app.update_url'); @endphp
<aside class="getapp" id="getApp" aria-label="Get the app" data-days="{{ \App\Support\PlatformRules::int('app.web_prompt_days') }}">
    <div class="getapp__row">
        <img class="getapp__icon" src="{{ asset('images/haraan-app-icon.png') }}" alt="" width="52" height="52">
        <div>
            <strong>{{ \App\Support\PlatformRules::string('app.web_prompt_title') }}</strong>
            <p>{{ \App\Support\PlatformRules::string('app.web_prompt_text') }}</p>
        </div>
    </div>
    <a class="getapp__go" href="{{ $getAppLink }}" target="_blank" rel="noopener" data-getapp-go>Download the app</a>
    <div class="getapp__scan">
        <div class="getapp__qr" data-link="{{ $getAppLink }}"></div>
        <div>Scan with your phone’s camera to install it from Google Play.<br><a href="{{ $getAppLink }}" target="_blank" rel="noopener" data-getapp-go>Open Google Play</a></div>
    </div>
    <button type="button" class="getapp__x" aria-label="Close"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18"/></svg></button>
</aside>
<script>
(function () {
    var box = document.getElementById('getApp'), KEY = 'haraanGetApp', DAY = 864e5;
    var ua = navigator.userAgent;
    // iPhone and iPad (which calls itself a Mac) can't install it.
    var apple = /iPhone|iPad|iPod/.test(ua) || (/Macintosh/.test(ua) && navigator.maxTouchPoints > 1);
    var until = 0;
    try { until = +localStorage.getItem(KEY) || 0; } catch (e) { return; } // can't remember a "no" → don't ask
    if (!box || apple || Date.now() < until || document.getElementById('demoPrompt')) return;
    function rest(days) {
        try { localStorage.setItem(KEY, String(Date.now() + days * DAY)); } catch (e) { /* ignore */ }
        box.classList.remove('is-in');
    }
    function show() { box.classList.add('is-in'); }
    // On a computer the card carries a code to scan, so it waits for the code to be drawn.
    function start() {
        var slot = box.querySelector('.getapp__qr');
        if (!window.matchMedia('(min-width: 1025px)').matches) return show();
        function draw() {
            if (window.QRCode) {
                new window.QRCode(slot, { text: slot.dataset.link, width: 208, height: 208, colorDark: '#0F172A', colorLight: '#ffffff', correctLevel: window.QRCode.CorrectLevel.M });
                slot.removeAttribute('title');
            }
            show();
        }
        if (window.QRCode) return draw();
        var s = document.createElement('script'); s.src = @json(asset('js/qrcode.min.js')); s.onload = draw; s.onerror = show; document.head.appendChild(s);
    }
    box.querySelector('.getapp__x').addEventListener('click', function () { rest(+box.dataset.days || 7); });
    box.querySelectorAll('[data-getapp-go]').forEach(function (a) { a.addEventListener('click', function () { rest(90); }); });
    document.addEventListener('keydown', function (e) { if (e.key === 'Escape' && box.classList.contains('is-in')) rest(+box.dataset.days || 7); });
    setTimeout(start, 1500);
})();
</script>
@endif
@endauth
