/**
 * Haraan Partner, the Android app's shell on the web (phones + the iPhone Home Screen app).
 *
 * Draws the app's chrome over the partner console on a phone: the white header, the
 * floating blue bottom bar, the navigation drawer, and Home itself in place of the
 * dashboard. Every screen reads the same /api/partner/* endpoints the Android app reads
 * (PartnerApi.kt), with the same rules for what to show, so the two can't disagree.
 *
 * Ported from: HaraanBottomBar.kt, HaraanNavIcons.kt, ui/drawer/HaraanNavigationDrawer.kt,
 * PartnerApp.kt (HomeTab, HomeTop, TodayStatus, DeskActions, TimelineRow…),
 * ui/home/DayGridCard.kt, ui/home/PaymentsCard.kt, HomeInsightsCards.kt, CustomersScreen.kt.
 *
 * Config: window.HaraanPartnerApp (App\Support\PartnerAppShell). Desktop never sees any of
 * this — public/css/partner/app-shell.css only turns it on below the phone breakpoint, and
 * the script does no work at all on a wide screen.
 */
(function () {
    'use strict';

    var cfg = window.HaraanPartnerApp;
    if (!cfg || window.__hrnAppShell) return;
    window.__hrnAppShell = true;

    var root = document.documentElement;
    // The fast app (/partner/app): one page, screens switched in place, no console under
    // it. It is always the phone layout, even opened on a laptop (app-spa.css frames it).
    var SPA = !!cfg.spa;
    var SPA_ROOT = cfg.spaUrl ? (function () { try { return new URL(cfg.spaUrl, location.origin).pathname.replace(/\/+$/, ''); } catch (e) { return '/partner/app'; } })() : '/partner/app';
    var PHONE = SPA ? { matches: true, addEventListener: function () {} } : window.matchMedia('(max-width: 767px)');

    /* ================================================================ utils === */

    // The brand typeface (the website's), under the launch splash so nothing shifts in view.
    (function () {
        var l = document.createElement('link');
        l.rel = 'stylesheet';
        l.href = 'https://fonts.bunny.net/css?family=plus-jakarta-sans:400,500,600,700,800&display=swap';
        document.head.appendChild(l);
    })();

    function esc(s) {
        return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
            return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
        });
    }

    /** Indian grouping: 670800 → "6,70,800". */
    function inr(v) {
        var n = Math.round(Number(v) || 0);
        var neg = n < 0;
        var s = String(Math.abs(n));
        if (s.length > 3) {
            var last3 = s.slice(-3);
            var rest = s.slice(0, -3).replace(/\B(?=(\d{2})+(?!\d))/g, ',');
            s = rest + ',' + last3;
        }
        return (neg ? '-' : '') + s;
    }
    function rupees(v) { return '₹' + inr(v); }
    function hrs(v) {
        var r = Math.round((Number(v) || 0) * 10) / 10;
        return r === Math.floor(r) ? String(r) : String(r);
    }
    function hoursLabel(v) { var h = hrs(v); return h + (h === '1' ? ' hr' : ' hrs'); }
    function plural(n, word) { return n === 1 ? '1 ' + word : n + ' ' + word + 's'; }

    function initials(name) {
        var p = String(name || '').trim().split(/\s+/).filter(Boolean);
        if (!p.length) return '•';
        if (p.length === 1) return p[0].slice(0, 2).toUpperCase();
        return (p[0][0] + p[1][0]).toUpperCase();
    }

    /** "6:00 AM" / "Every day · 6:00 AM" → minutes after midnight (slotStartMinutes). */
    function slotStart(raw) {
        var m = /(\d{1,2})(?::(\d{2}))?\s*([AaPp][Mm])?/.exec(raw || '');
        if (!m) return Infinity;
        var h = parseInt(m[1], 10);
        var min = m[2] ? parseInt(m[2], 10) : 0;
        var ap = (m[3] || '').toLowerCase();
        if (ap === 'am' && h === 12) h = 0;
        if (ap === 'pm' && h !== 12) h += 12;
        return h >= 0 && h <= 23 && min >= 0 && min <= 59 ? h * 60 + min : Infinity;
    }

    /** 1080 → "6 PM", 1110 → "6:30 PM". */
    function clock(m) {
        var mm = ((m % 1440) + 1440) % 1440;
        var h = Math.floor(mm / 60);
        var min = mm % 60;
        var h12 = h % 12 === 0 ? 12 : h % 12;
        return (min === 0 ? String(h12) : h12 + ':' + (min < 10 ? '0' : '') + min) + (h < 12 ? ' AM' : ' PM');
    }
    function shortTime(t) { return String(t || '').replace(':00', '').trim(); }

    /*
     * Haptics, the app's Haptics object on the web. Android Chrome has navigator.vibrate.
     * iOS Safari has no vibration API, but since iOS 18 flipping an
     * <input type="checkbox" switch> from a tap plays the system's own tick, so a hidden
     * switch is flipped from inside the tap. Called outside a tap, iOS stays silent.
     */
    var IOS = /iP(hone|ad|od)/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
    var BUZZ = { tick: [8], confirm: [12, 50, 18], reject: [28, 40, 28], money: [12, 60, 22] };
    var TICKS = { tick: 1, confirm: 2, reject: 3, money: 2 };
    var switchEl = null;
    function iosTick() {
        if (!switchEl) {
            switchEl = document.createElement('label');
            switchEl.className = 'ha-haptic';
            switchEl.setAttribute('aria-hidden', 'true');
            switchEl.innerHTML = '<input type="checkbox" switch tabindex="-1">';
            document.body.appendChild(switchEl);
        }
        try { switchEl.click(); } catch (e) { /* none */ }
    }
    function haptic(kind) {
        if (!BUZZ[kind]) kind = 'tick';
        // Before the first tap on the page the browser refuses (and logs it): stay quiet.
        if (navigator.userActivation && !navigator.userActivation.hasBeenActive) return;
        if (!IOS) {
            if (navigator.vibrate) { try { navigator.vibrate(BUZZ[kind]); } catch (e) { /* not in a gesture */ } }
            return;
        }
        iosTick();
        for (var i = 1; i < TICKS[kind]; i++) setTimeout(iosTick, i * 110);
    }

    /*
     * Courts drawn from above, by sport: the same hand as the app's CourtsDay.kt
     * (markings, mownBands, hatch, players, upright). Home's board and the walk-in sheet's
     * court map both draw with it, so a court looks the same wherever it appears.
     */
    var clipN = 0;
    var COURT = {
        kind: function (sports) {
            var s = (sports || []).join(' ').toLowerCase();
            if (/badminton|tennis|pickle|squash|table|volley/.test(s)) return 'racket';
            if (/football|futsal|soccer/.test(s)) return 'football';
            if (/cricket/.test(s)) return 'cricket';
            return 'plain';
        },
        grass: function (kind) { return kind === 'football' || kind === 'cricket'; },
        /** Lines by sport inside r = [x, y, w, h], turned upright when the lane is wider than tall. */
        markings: function (r, kind, c, sw) {
            var x = r[0], y = r[1], w = r[2], hh = r[3];
            if (w > hh) {
                var cx0 = x + w / 2, cy0 = y + hh / 2;
                return '<g transform="rotate(90 ' + f(cx0) + ' ' + f(cy0) + ')">' + COURT.markings([cx0 - hh / 2, cy0 - w / 2, hh, w], kind, c, sw) + '</g>';
            }
            sw = sw || 1;
            var cx = x + w / 2, cy = y + hh / 2;
            var g = '<g fill="none" stroke="' + c + '" stroke-width="' + sw + '">';
            if (kind === 'racket') {
                var svc = hh * 0.18;
                g += rect(x, y, w, hh) + line(x, cy, x + w, cy, sw * 1.8) + line(x, cy - svc, x + w, cy - svc) + line(x, cy + svc, x + w, cy + svc)
                    + line(cx, y, cx, cy - svc) + line(cx, cy + svc, cx, y + hh);
            } else if (kind === 'football') {
                var bw = w * 0.5, bh = hh * 0.14;
                g += rect(x, y, w, hh) + line(x, cy, x + w, cy) + '<circle cx="' + f(cx) + '" cy="' + f(cy) + '" r="' + f(Math.min(w * 0.22, hh * 0.16)) + '"/>'
                    + rect(cx - bw / 2, y, bw, bh) + rect(cx - bw / 2, y + hh - bh, bw, bh);
            } else if (kind === 'cricket') {
                var stw = Math.max(w * 0.34, 4), st = [cx - stw / 2, y + hh * 0.1, stw, hh * 0.8], cr = hh * 0.1;
                g += rect(st[0], st[1], st[2], st[3]) + line(st[0] - 2, st[1] + cr, st[0] + stw + 2, st[1] + cr) + line(st[0] - 2, st[1] + st[3] - cr, st[0] + stw + 2, st[1] + st[3] - cr);
            } else {
                g += rect(x, y, w, hh) + line(x, cy, x + w, cy);
            }
            return g + '</g>';
        },
        /** Two players, one each side of the net, and the ball between them (players()). */
        players: function (r, kind, cls, fill) {
            var x = r[0], y = r[1], w = r[2], hh = r[3];
            if (w > hh) { var cx0 = x + w / 2, cy0 = y + hh / 2; return '<g transform="rotate(90 ' + f(cx0) + ' ' + f(cy0) + ')">' + COURT.players([cx0 - hh / 2, cy0 - w / 2, hh, w], kind, cls, fill) + '</g>'; }
            var hr = Math.max(2, Math.min(3.4, w * 0.11));
            var cx = x + w / 2;
            var a = [cx - w * 0.14, y + hh * 0.27], b = [cx + w * 0.14, y + hh - hh * 0.27];
            var out = '<g class="' + (cls || '') + '">';
            [a, b].forEach(function (p) {
                out += '<circle cx="' + f(p[0]) + '" cy="' + f(p[1] + hr * 0.5) + '" r="' + f(hr * 1.25) + '" fill="rgba(0,0,0,.2)"/>';
                if (fill) out += '<circle cx="' + f(p[0]) + '" cy="' + f(p[1]) + '" r="' + f(hr * 1.3) + '" fill="#fff"/>';
                out += '<circle cx="' + f(p[0]) + '" cy="' + f(p[1]) + '" r="' + f(hr) + '" fill="' + (fill || '#fff') + '"/>';
            });
            if (kind !== 'plain' && !fill) out += '<circle class="ha-ball" cx="' + f(cx) + '" cy="' + f(y + hh / 2 - hh * 0.06) + '" r="' + f(hr * 0.55) + '" fill="#FFD166"/>';
            return out + '</g>';
        },
        /**
         * One court lane: turf (grass gets mown bands), its state's fill, its lines.
         * state: open | booked | held | closed. o.players draws the two on court.
         */
        lane: function (r, kind, state, o) {
            o = o || {};
            var x = r[0], y = r[1], w = r[2], hh = r[3], rad = o.radius == null ? 7 : o.radius;
            var id = 'hac' + (++clipN);
            var grass = COURT.grass(kind);
            var out = '<clipPath id="' + id + '"><rect x="' + f(x) + '" y="' + f(y) + '" width="' + f(w) + '" height="' + f(hh) + '" rx="' + rad + '"/></clipPath><g clip-path="url(#' + id + ')">';
            var turf = state === 'closed' ? '#E6EAF0' : grass ? '#E3F4E8' : '#E8F0FB';
            out += '<rect x="' + f(x) + '" y="' + f(y) + '" width="' + f(w) + '" height="' + f(hh) + '" fill="' + turf + '"/>';
            if (grass && state !== 'closed') {
                var across = w > hh;
                for (var bnd = 0; bnd < 6; bnd += 2) {
                    out += across ? '<rect x="' + f(x + bnd * w / 6) + '" y="' + f(y) + '" width="' + f(w / 6) + '" height="' + f(hh) + '" fill="#D6EEDD"/>'
                        : '<rect x="' + f(x) + '" y="' + f(y + bnd * hh / 6) + '" width="' + f(w) + '" height="' + f(hh / 6) + '" fill="#D6EEDD"/>';
                }
            }
            var fillCls = o.paint ? ' class="ha-paint"' : '';
            if (state === 'booked') {
                out += '<g' + fillCls + '><rect x="' + f(x) + '" y="' + f(y) + '" width="' + f(w) + '" height="' + f(hh) + '" fill="url(#ha-court-blue)"/></g>';
            } else if (state === 'held') {
                var ht = '';
                for (var hx = x - hh; hx < x + w; hx += 5) ht += line(hx, y + hh, hx + hh, y, 1.4);
                out += '<g' + fillCls + '><rect x="' + f(x) + '" y="' + f(y) + '" width="' + f(w) + '" height="' + f(hh) + '" fill="#FFF1DB"/><g stroke="rgba(217,119,6,.4)">' + ht + '</g></g>';
            }
            var lines = state === 'booked' ? 'rgba(255,255,255,.35)' : state === 'held' ? 'rgba(217,119,6,.33)' : state === 'closed' ? '#CBD2DC' : grass ? '#9FD1AE' : '#A9BFE6';
            var inset = o.inset == null ? 4 : o.inset;
            out += COURT.markings([x + inset, y + inset, w - inset * 2, hh - inset * 2], kind, lines, 1);
            if (state === 'booked' && o.players !== false) out += COURT.players([x + inset, y + inset, w - inset * 2, hh - inset * 2], kind, o.bob ? 'ha-bob' : '');
            return out + '</g>';
        },
        /** The blue a court in play is filled with, declared once per <svg>. */
        defs: '<defs><linearGradient id="ha-court-blue" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#4A80FF"/><stop offset="1" stop-color="#1E40AF"/></linearGradient></defs>',
    };
    function f(n) { return (Math.round(n * 10) / 10).toString(); }
    function rect(x, y, w, hh) { return '<rect x="' + f(x) + '" y="' + f(y) + '" width="' + f(w) + '" height="' + f(hh) + '"/>'; }
    function line(x1, y1, x2, y2, sw) { return '<line x1="' + f(x1) + '" y1="' + f(y1) + '" x2="' + f(x2) + '" y2="' + f(y2) + '"' + (sw ? ' stroke-width="' + sw + '"' : '') + '/>'; }
    function minutesNow() { var d = new Date(); return d.getHours() * 60 + d.getMinutes(); }
    function ymd(d) {
        var m = d.getMonth() + 1, day = d.getDate();
        return d.getFullYear() + '-' + (m < 10 ? '0' : '') + m + '-' + (day < 10 ? '0' : '') + day;
    }

    function store(key, value) {
        try {
            if (value === undefined) return window.localStorage.getItem(key);
            window.localStorage.setItem(key, value);
        } catch (e) { /* storage blocked: nothing here depends on it */ }
        return null;
    }

    function h(html) {
        var t = document.createElement('template');
        t.innerHTML = html.trim();
        return t.content.firstElementChild;
    }

    /* ================================================================== api === */

    var token = cfg.token;
    var refreshing = null;

    function refreshToken() {
        if (!refreshing) {
            refreshing = fetch(cfg.tokenUrl, {
                method: 'POST',
                credentials: 'same-origin',
                headers: { 'Accept': 'application/json', 'X-CSRF-TOKEN': cfg.csrf, 'X-Requested-With': 'XMLHttpRequest' },
            }).then(function (r) {
                if (!r.ok) throw new Error('token ' + r.status);
                return r.json();
            }).then(function (j) {
                token = j.token;
                return token;
            }).finally(function () { refreshing = null; });
        }
        return refreshing;
    }

    /*
     * The fast app remembers what it loaded, the way the Android app keeps a screen's data
     * in memory: going back to a screen within CACHE_MS draws it at once instead of from a
     * skeleton. Any write clears it all, so nothing stale survives a change; Home's own
     * refresh asks for fresh data ({fresh: true}).
     */
    var CACHE_MS = 60000;
    var cache = {};

    /** GET /api/partner/<path>, scoped to the console's selected branch like the app's branchParam. */
    function api(path, params, retried) {
        var q = [];
        params = params || {};
        if (params.branch !== false && cfg.branch) q.push('venue_id=' + encodeURIComponent(cfg.branch));
        Object.keys(params).forEach(function (k) {
            if (k !== 'branch' && k !== 'fresh' && params[k] != null) q.push(k + '=' + encodeURIComponent(params[k]));
        });
        var url = '/api/partner/' + path + (q.length ? (path.indexOf('?') >= 0 ? '&' : '?') + q.join('&') : '');
        if (SPA && !params.fresh && !retried) {
            var hit = cache[url];
            if (hit && Date.now() - hit.t < CACHE_MS) return Promise.resolve(JSON.parse(hit.v));
        }
        return fetch(url, {
            headers: { 'Accept': 'application/json', 'Authorization': 'Bearer ' + token },
            credentials: 'omit',
        }).then(function (r) {
            if (r.status === 401 && !retried) {
                return refreshToken().then(function () { return api(path, params, true); });
            }
            if (!r.ok) throw new Error(path + ' ' + r.status);
            return r.text().then(function (t) {
                if (SPA) cache[url] = { t: Date.now(), v: t };
                return JSON.parse(t);
            });
        });
    }

    /**
     * POST/DELETE to /api/partner/<path> with a JSON body. Resolves to the parsed body;
     * a refusal rejects with an Error whose .status and .body carry the server's answer
     * (409 on check-in is an answer about the ticket, not a failure).
     */
    function apiSend(method, path, body, retried) {
        cache = {};
        return fetch('/api/partner/' + path, {
            method: method,
            headers: { 'Accept': 'application/json', 'Content-Type': 'application/json', 'Authorization': 'Bearer ' + token },
            credentials: 'omit',
            body: body == null ? undefined : JSON.stringify(body),
        }).then(function (r) {
            if (r.status === 401 && !retried) {
                return refreshToken().then(function () { return apiSend(method, path, body, true); });
            }
            return r.text().then(function (t) {
                var j = null;
                try { j = t ? JSON.parse(t) : null; } catch (e) { /* not JSON */ }
                if (!r.ok) {
                    var err = new Error((j && (j.message || j.error)) || ('Something went wrong (' + r.status + ')'));
                    err.status = r.status;
                    err.body = j;
                    throw err;
                }
                return j;
            });
        });
    }

    function soft(p) { return p.then(function (v) { return v; }, function () { return null; }); }

    /* ================================================================ icons === */

    /** One glyph from [d, strokeWidth|'fill', alpha] parts on the app's 24-unit grid. */
    function glyph(parts, cls) {
        var body = parts.map(function (p) {
            var alpha = p[2] == null ? 1 : p[2];
            if (p[1] === 'fill') return '<path d="' + p[0] + '" fill="currentColor" fill-opacity="' + alpha + '"/>';
            return '<path d="' + p[0] + '" fill="none" stroke="currentColor" stroke-width="' + p[1] + '" stroke-opacity="' + alpha + '" stroke-linecap="round" stroke-linejoin="round"/>';
        }).join('');
        return '<svg viewBox="0 0 24 24" aria-hidden="true" class="' + (cls || '') + '">' + body + '</svg>';
    }

    // HaraanNavIcons.kt: each tab twice on the same skeleton (1.7 resting, 2.05 + fill selected).
    var HOUSE = 'M3.7 10.3 L12 3.9 L20.3 10.3 V18.5 A2 2 0 0 1 18.3 20.5 H5.7 A2 2 0 0 1 3.7 18.5 Z';
    var DOOR = 'M10 20.5 V16.4 A2 2 0 0 1 14 16.4 V20.5';
    var RECEIPT = 'M5.6 3.8 H18.4 V19.2 L15.9 17.7 L13.4 19.2 L10.9 17.7 L8.4 19.2 L5.6 17.7 Z';
    var RECEIPT_LINES = 'M8.6 8.6 H15.4 M8.6 12.4 H13.4';
    var WALLET = 'M4.2 8.4 H18.6 A1.8 1.8 0 0 1 20.4 10.2 V18.2 A1.8 1.8 0 0 1 18.6 20 H5.4 A1.8 1.8 0 0 1 3.6 18.2 V9 Z';
    var WALLET_FLAP = 'M4.2 8.4 L15 4.4 A1.4 1.4 0 0 1 16.9 5.7 V8.4';
    var WALLET_CLASP = 'M15.6 12.4 H20.4 V16 H15.6 A1.8 1.8 0 0 1 15.6 12.4 Z';
    var PIN = 'M12 21.1 C12 21.1 19 15.3 19 10.6 A7 7 0 1 0 5 10.6 C5 15.3 12 21.1 12 21.1 Z';
    var PIN_EYE = 'M9.6 10.6 A2.4 2.4 0 1 1 14.4 10.6 A2.4 2.4 0 1 1 9.6 10.6 Z';
    var CAL_BODY = 'M5.6 6.6 H18.4 A2 2 0 0 1 20.4 8.6 V18.4 A2 2 0 0 1 18.4 20.4 H5.6 A2 2 0 0 1 3.6 18.4 V8.6 A2 2 0 0 1 5.6 6.6 Z';
    var CAL_RAIL = 'M3.6 11.2 H20.4';
    var CAL_HANGERS = 'M8.2 3.6 V7.5 M15.8 3.6 V7.5';
    var CAL_TODAY = 'M7.4 14 H9.8 A0.9 0.9 0 0 1 10.7 14.9 V16.7 A0.9 0.9 0 0 1 9.8 17.6 H7.4 A0.9 0.9 0 0 1 6.5 16.7 V14.9 A0.9 0.9 0 0 1 7.4 14 Z';
    var CORNERS = 'M3.6 8.8 V6.2 A2.6 2.6 0 0 1 6.2 3.6 H8.8 M15.2 3.6 H17.8 A2.6 2.6 0 0 1 20.4 6.2 V8.8 M20.4 15.2 V17.8 A2.6 2.6 0 0 1 17.8 20.4 H15.2 M8.8 20.4 H6.2 A2.6 2.6 0 0 1 3.6 17.8 V15.2';
    var BEAM = 'M5.3 12 H18.7';
    var BEAM_SOLID = 'M6.2 11.1 H17.8 A0.9 0.9 0 0 1 17.8 12.9 H6.2 A0.9 0.9 0 0 1 6.2 11.1 Z';
    var FLAG = 'M7.2 3.6 V20.4 M7.2 4.8 H18.2 L14.8 8.5 L18.2 12.2 H7.2';
    var PENNANT = 'M7.2 4.8 H18.2 L14.8 8.5 L18.2 12.2 H7.2 Z';

    var NAV = {
        home: { out: [[HOUSE, 1.7], [DOOR, 1.7]], on: [[HOUSE, 2.05], [DOOR + ' Z', 'fill']] },
        sales: { out: [[RECEIPT, 1.7], [RECEIPT_LINES, 1.7]], on: [[RECEIPT, 'fill', 0.15], [RECEIPT, 2.05], [RECEIPT_LINES, 1.7]] },
        payments: { out: [[WALLET, 1.7], [WALLET_FLAP, 1.7], [WALLET_CLASP, 1.7]], on: [[WALLET, 'fill', 0.15], [WALLET, 2.05], [WALLET_FLAP, 2.05], [WALLET_CLASP, 'fill']] },
        venues: { out: [[PIN, 1.7], [PIN_EYE, 1.7]], on: [[PIN, 2.05], [PIN_EYE, 'fill']] },
        events: { out: [[CAL_BODY, 1.7], [CAL_RAIL, 1.7], [CAL_HANGERS, 1.7], [CAL_TODAY, 1.7]], on: [[CAL_BODY, 2.05], [CAL_RAIL, 2.05], [CAL_HANGERS, 2.05], [CAL_TODAY, 'fill']] },
        scan: { out: [[CORNERS, 1.7], [BEAM, 1.7]], on: [[CORNERS, 2.05], [BEAM_SOLID, 'fill']] },
        matches: { out: [[FLAG, 1.7]], on: [[PENNANT, 'fill', 0.28], [FLAG, 2.05]] },
    };

    // ui/icons/HaraanIcons.kt: the drawer's set (1.7 primary, 1.4 secondary).
    var DRAWER = {
        home: [['M3 10.5 L12 3.5 L21 10.5 M5.5 9.5 V19.5 A1.5 1.5 0 0 0 7 21 H17 A1.5 1.5 0 0 0 18.5 19.5 V9.5', 1.7], ['M9.5 21 V16 A2.5 2.5 0 0 1 14.5 16 V21', 1.7], ['M7.5 10.5 H16.5', 1.4, 0.5]],
        venues: [['M12 21.5 C12 21.5 19 15.5 19 10.5 A7 7 0 1 0 5 10.5 C5 15.5 12 21.5 12 21.5 Z', 1.7], ['M9.5 10.5 A2.5 2.5 0 1 0 14.5 10.5 A2.5 2.5 0 1 0 9.5 10.5 Z', 1.7]],
        matches: [['M6.5 3.5 V20.5', 1.7], ['M6.5 4.5 H18.5 L14.5 8.5 L18.5 12.5 H6.5 Z', 1.7], ['M6.5 4.5 H18.5 L14.5 8.5 L18.5 12.5 H6.5 Z', 'fill', 0.22], ['M6.5 17 A3.5 3.5 0 0 1 10 20.5', 1.4, 0.6], ['M4 20.5 H11', 1.7]],
        events: [['M5 5.5 H19 A1.5 1.5 0 0 1 20.5 7 V19.5 A1.5 1.5 0 0 1 19 21 H5 A1.5 1.5 0 0 1 3.5 19.5 V7 A1.5 1.5 0 0 1 5 5.5 Z', 1.7], ['M7.5 3 V6.5 M16.5 3 V6.5', 1.7], ['M3.5 10 H20.5', 1.7], ['M7.5 13.5 H11 M14 13.5 H16.5 M7.5 17 H11 M14 17 H15.5', 1.4, 0.55]],
        sales: [['M5.5 3.5 H18.5 V19.2 L16.3 17.8 L14.1 19.2 L12 17.8 L9.9 19.2 L7.7 17.8 L5.5 19.2 Z', 1.7], ['M8.5 7.5 H15.5 M8.5 11 H13.5 M8.5 14.5 H11.5', 1.4, 0.6]],
        payments: [[WALLET, 1.7], [WALLET_FLAP, 1.7], [WALLET_CLASP, 1.7]],
        scan: [['M3.5 8.5 V5.5 A2 2 0 0 1 5.5 3.5 H8.5 M15.5 3.5 H18.5 A2 2 0 0 1 20.5 5.5 V8.5 M20.5 15.5 V18.5 A2 2 0 0 1 18.5 20.5 H15.5 M8.5 20.5 H5.5 A2 2 0 0 1 3.5 18.5 V15.5', 1.7], ['M4.5 12 H19.5', 1.7], ['M6 11.2 H18 A0.8 0.8 0 0 1 18 12.8 H6 A0.8 0.8 0 0 1 6 11.2 Z', 'fill', 0.25]],
        operations: [['M3.5 4.5 V19.5 A1 1 0 0 0 4.5 20.5 H20.5', 1.7], ['M6 15.5 L10 11.5 L14 14.5 L19.5 8', 1.7], ['M16.5 8 H19.5 V11', 1.7]],
        settlement: [['M3.5 8.5 H20.5 A1.5 1.5 0 0 1 22 10 V18.5 A1.5 1.5 0 0 1 20.5 20 H3.5 A1.5 1.5 0 0 1 2 18.5 V10 A1.5 1.5 0 0 1 3.5 8.5 Z', 1.7], ['M7 5 H17 L18.5 8.5 H5.5 Z', 1.7], ['M2 14.5 H22', 1.7], ['M10.5 17 H13.5', 1.4]],
        pricing: [['M3.5 4.5 H20.5 V19.5 H3.5 Z', 1.7], ['M12 4.5 V19.5', 1.7], ['M9.5 12 A2.5 2.5 0 1 0 14.5 12 A2.5 2.5 0 1 0 9.5 12 Z', 1.4], ['M3.5 8.5 H6.5 V15.5 H3.5 M20.5 8.5 H17.5 V15.5 H20.5', 1.4, 0.5]],
        standing: [['M4 7 H15 A1.5 1.5 0 0 1 16.5 8.5 V18 A1.5 1.5 0 0 1 15 19.5 H4 A1.5 1.5 0 0 1 2.5 18 V8.5 A1.5 1.5 0 0 1 4 7 Z', 1.7], ['M2.5 11 H16.5', 1.4], ['M6.5 15.5 L8.5 17.5 L13 13', 1.7], ['M18 4.5 C20 6 21.5 8.5 21.5 11.5 C21.5 14 20.3 16.2 18.5 17.5', 1.7], ['M16.5 3 H19.5 V6', 1.7]],
        packages: [['M3.5 8.5 H18.5 A1.5 1.5 0 0 1 20 10 V19 A1.5 1.5 0 0 1 18.5 20.5 H3.5 A1.5 1.5 0 0 1 2 19 V10 A1.5 1.5 0 0 1 3.5 8.5 Z', 1.7], ['M2 12.5 H20', 1.4, 0.5], ['M5.5 16.5 H9', 1.7], ['M6 5.5 H19.5 A1.5 1.5 0 0 1 21 7 V15.5', 1.4, 0.6]],
        academy: [['M12 3 A9 9 0 1 0 21 12 A9 9 0 1 0 12 3 Z', 1.7], ['M12 6.5 A5.5 5.5 0 1 0 17.5 12 A5.5 5.5 0 1 0 12 6.5 Z', 1.4, 0.6], ['M12 10.5 A1.5 1.5 0 1 0 13.5 12 A1.5 1.5 0 1 0 12 10.5 Z', 1.7], ['M12 10.5 A1.5 1.5 0 1 0 13.5 12 A1.5 1.5 0 1 0 12 10.5 Z', 'fill']],
        customers: [['M9 5 A3 3 0 1 0 9 11 A3 3 0 1 0 9 5 Z', 1.7], ['M3 20.5 C3 16.8 5.7 14 9 14 C12.3 14 15 16.8 15 20.5', 1.7], ['M16 6.5 A2.3 2.3 0 1 0 16 11.1', 1.4, 0.7], ['M15.5 14.5 C17.5 15.1 19.5 16.8 20 20.5', 1.4, 0.7]],
        staff: [['M5.5 6.5 H18.5 A1.5 1.5 0 0 1 20 8 V20 A1.5 1.5 0 0 1 18.5 21.5 H5.5 A1.5 1.5 0 0 1 4 20 V8 A1.5 1.5 0 0 1 5.5 6.5 Z', 1.7], ['M10 6.5 V4 A1.5 1.5 0 0 1 11.5 2.5 H12.5 A1.5 1.5 0 0 1 14 4 V6.5', 1.7], ['M12 11.5 A2 2 0 1 0 12 7.5 A2 2 0 1 0 12 11.5 Z', 1.4], ['M8 18 C8 15.8 9.8 14.5 12 14.5 C14.2 14.5 16 15.8 16 18', 1.4]],
        payouts: [['M2.5 9 L12 3.5 L21.5 9', 1.7], ['M3.5 9.5 H20.5', 1.7], ['M2.5 19.5 H21.5', 1.7], ['M6 10.5 V18.5 M10 10.5 V18.5 M14 10.5 V18.5 M18 10.5 V18.5', 1.7]],
        reports: [['M5 3.5 H15 L19.5 8 V20 A1.5 1.5 0 0 1 18 21.5 H5 A1.5 1.5 0 0 1 3.5 20 V5 A1.5 1.5 0 0 1 5 3.5 Z', 1.7], ['M15 3.5 V8 H19.5', 1.7], ['M7.5 12 H15.5 M7.5 15.5 H13.5 M7.5 18.5 H10.5', 1.4, 0.6]],
        // A star with a speech tail: what players said.
        reviews: [['M12 3.2 L14.4 8.1 L19.8 8.9 L15.9 12.7 L16.8 18.1 L12 15.5 L7.2 18.1 L8.1 12.7 L4.2 8.9 L9.6 8.1 Z', 1.7], ['M12 3.2 L14.4 8.1 L19.8 8.9 L15.9 12.7 L16.8 18.1 L12 15.5 L7.2 18.1 L8.1 12.7 L4.2 8.9 L9.6 8.1 Z', 'fill', 0.2], ['M5 21 H19', 1.4, 0.5]],
        settings: [['M3.5 8 H20.5', 1.7], ['M7 5.5 H10.5 V10.5 H7 Z', 1.7], ['M7 5.5 H10.5 V10.5 H7 Z', 'fill', 0.35], ['M3.5 16 H20.5', 1.7], ['M13.5 13.5 H17 V18.5 H13.5 Z', 1.7], ['M13.5 13.5 H17 V18.5 H13.5 Z', 'fill', 0.35]],
        support: [['M4 12 A8 8 0 0 1 20 12', 1.7], ['M3 11 H5 A1.5 1.5 0 0 1 6.5 12.5 V15.5 A1.5 1.5 0 0 1 5 17 H3 A1.5 1.5 0 0 1 1.5 15.5 V12.5 A1.5 1.5 0 0 1 3 11 Z', 1.7], ['M19 11 H21 A1.5 1.5 0 0 1 22.5 12.5 V15.5 A1.5 1.5 0 0 1 21 17 H19 A1.5 1.5 0 0 1 17.5 15.5 V12.5 A1.5 1.5 0 0 1 19 11 Z', 1.7], ['M19 16 V18 A3 3 0 0 1 16 21 H12.5', 1.7], ['M10.5 20 H12.5 V22 H10.5 Z', 1.7]],
        signout: [['M10 4 H5 A1.5 1.5 0 0 0 3.5 5.5 V18.5 A1.5 1.5 0 0 0 5 20 H10', 1.7], ['M13.5 8 L18.5 12 L13.5 16 M8 12 H18', 1.7]],
        check: [['M4.5 12.5 L9.5 17.5 L19.5 6.5', 1.7]],
        outlet: [['M12 21 C12 21 18.5 15.5 18.5 10.5 A6.5 6.5 0 1 0 5.5 10.5 C5.5 15.5 12 21 12 21 Z', 1.7], ['M10 10.5 A2 2 0 1 0 14 10.5 A2 2 0 1 0 10 10.5 Z', 1.4]],
    };

    // ui/home/DoorGlyphs.kt
    var DOORS = {
        walkin: [['M9.2 11.2 A3.4 3.4 0 1 0 9.2 4.4 A3.4 3.4 0 1 0 9.2 11.2 Z', 1.8], ['M3.2 20 C3.6 16.4 6 14.4 9.2 14.4 C11.1 14.4 12.7 15.1 13.8 16.3', 1.8], ['M18.2 13.2 V19.6 M15 16.4 H21.4', 1.9], ['M9.2 11.2 A3.4 3.4 0 1 0 9.2 4.4 A3.4 3.4 0 1 0 9.2 11.2 Z', 'fill', 0.16]],
        reports: [['M6.4 3.4 H14.4 L19 8 V19.2 A1.6 1.6 0 0 1 17.4 20.8 H6.4 A1.6 1.6 0 0 1 4.8 19.2 V5 A1.6 1.6 0 0 1 6.4 3.4 Z', 1.8], ['M14.2 3.6 V8.2 H18.8', 1.5, 0.55], ['M8.6 17 V14.6 M11.9 17 V12.2 M15.2 17 V10.2', 1.9]],
        settlement: [['M3.6 9 L12 3.8 L20.4 9 Z', 1.8], ['M3.6 9 L12 3.8 L20.4 9 Z', 'fill', 0.16], ['M6.6 11.6 V17 M12 11.6 V17 M17.4 11.6 V17', 1.8], ['M3.6 20.2 H20.4', 1.9], ['M5 17.8 H19', 1.4, 0.55]],
        scan: DRAWER.scan,
        help: DRAWER.support,
    };

    // Material glyphs the app uses for small marks (24-unit paths).
    var MAT = {
        menu: 'M3 18h18v-2H3v2zm0-5h18v-2H3v2zm0-7v2h18V6H3z',
        bell: 'M12 22c1.1 0 2-.9 2-2h-4c0 1.1.89 2 2 2zm6-6v-5c0-3.07-1.64-5.64-4.5-6.32V4c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C7.63 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2z',
        chevron: 'M10 6 8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z',
        chevronLeft: 'M15.41 7.41 14 6l-6 6 6 6 1.41-1.41L10.83 12z',
        lock: 'M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z',
        check: 'M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-2 15-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z',
        trophy: 'M19 5h-2V3H7v2H5c-1.1 0-2 .9-2 2v1c0 2.55 1.92 4.63 4.39 4.94.63 1.5 1.98 2.63 3.61 2.96V19H7v2h10v-2h-4v-3.1c1.63-.33 2.98-1.46 3.61-2.96C19.08 12.63 21 10.55 21 8V7c0-1.1-.9-2-2-2zM5 8V7h2v3.82C5.84 10.4 5 9.3 5 8zm14 0c0 1.3-.84 2.4-2 2.82V7h2v1z',
        groups: 'M12 12.75c1.63 0 3.07.39 4.24.9 1.08.48 1.76 1.56 1.76 2.73V18H6v-1.61c0-1.18.68-2.26 1.76-2.73 1.17-.52 2.61-.91 4.24-.91zM4 13c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm1.13 1.1c-.37-.06-.74-.1-1.13-.1-.99 0-1.93.21-2.78.58A2.01 2.01 0 0 0 0 16.43V18h4.5v-1.61c0-.83.23-1.61.63-2.29zM20 13c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm4 3.43c0-.81-.48-1.53-1.22-1.85A6.95 6.95 0 0 0 20 14c-.39 0-.76.04-1.13.1.4.68.63 1.46.63 2.29V18H24v-1.57zM12 6c1.66 0 3 1.34 3 3s-1.34 3-3 3-3-1.34-3-3 1.34-3 3-3z',
        bars: 'M5 9.2h3V19H5zM10.6 5h2.8v14h-2.8zm5.6 8H19v6h-2.8z',
        hub: 'M8.4 18.2c.38.5.6 1.12.6 1.8 0 1.66-1.34 3-3 3s-3-1.34-3-3 1.34-3 3-3c.44 0 .85.09 1.23.26l1.41-1.77a4.99 4.99 0 0 1-.94-5.76L6 9.6c-.45.25-.97.4-1.5.4C2.84 10 1.5 8.66 1.5 7s1.34-3 3-3 3 1.34 3 3c0 .36-.07.7-.18 1.02l1.73 1.03a4.97 4.97 0 0 1 3.74-1.94V5.39C11.06 4.95 10 3.88 10 2.5c0-1.66 1.34-3 3-3s3 1.34 3 3c0 1.38-1.06 2.45-2.25 2.89v2.72a4.97 4.97 0 0 1 3.74 1.94l1.73-1.03A3 3 0 0 1 19.5 7c0-1.66 1.34-3 3-3s3 1.34 3 3-1.34 3-3 3c-.53 0-1.05-.15-1.5-.4l-1.76 1.04a4.99 4.99 0 0 1-.94 5.76l1.41 1.77c.38-.17.79-.26 1.23-.26 1.66 0 3 1.34 3 3s-1.34 3-3 3-3-1.34-3-3c0-.68.22-1.3.6-1.8l-1.42-1.78a4.96 4.96 0 0 1-5.36 0z',
        trend: 'M16 6l2.29 2.29-4.88 4.88-4-4L2 16.59 3.41 18l6-6 4 4 6.3-6.29L22 12V6z',
        grid: 'M3 3v8h8V3H3zm6 6H5V5h4v4zm-6 4v8h8v-8H3zm6 6H5v-4h4v4zm4-16v8h8V3h-8zm6 6h-4V5h4v4zm-6 4v8h8v-8h-8zm6 6h-4v-4h4v4z',
        today: 'M19 3h-1V1h-2v2H8V1H6v2H5c-1.11 0-1.99.9-1.99 2L3 19a2 2 0 0 0 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 16H5V8h14v11zM7 10h5v5H7z',
        phone: 'M6.62 10.79c1.44 2.83 3.76 5.14 6.59 6.59l2.2-2.2c.27-.27.67-.36 1.02-.24 1.12.37 2.33.57 3.57.57.55 0 1 .45 1 1V20c0 .55-.45 1-1 1-9.39 0-17-7.61-17-17 0-.55.45-1 1-1h3.5c.55 0 1 .45 1 1 0 1.25.2 2.45.57 3.57.11.35.03.74-.25 1.02l-2.2 2.2z',
        share: 'M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11A2.99 2.99 0 0 0 21 5c0-1.66-1.34-3-3-3s-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81A2.99 2.99 0 0 0 3 12a2.99 2.99 0 0 0 5.04 2.19l7.12 4.16c-.05.21-.08.43-.08.65 0 1.61 1.31 2.92 2.92 2.92s2.92-1.31 2.92-2.92-1.31-2.92-2.92-2.92z',
    };
    MAT.search = 'M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z';
    MAT.rupee = 'M13.66 7c-.56-1.18-1.76-2-3.16-2H6V3h12v2h-3.26c.48.58.84 1.26 1.05 2H18v2h-2.02c-.25 2.8-2.61 5-5.48 5h-.73l6.73 7h-2.77L7 14v-2h3.5c1.76 0 3.22-1.3 3.46-3H6V7h7.66z';
    function mat(name, cls) { return '<svg viewBox="0 0 24 24" aria-hidden="true" class="' + (cls || '') + '"><path fill="currentColor" d="' + MAT[name] + '"/></svg>'; }

    /* ============================================================== context === */

    var LANE = { EVENT: 'event', VENUE: 'venue', CAFE: 'cafe', BOTH: 'both' };

    function laneOf(type) {
        switch (String(type || '').toLowerCase()) {
            case 'event': case 'host': case 'organiser': case 'organizer': return LANE.EVENT;
            case 'venue': return LANE.VENUE;
            case 'cafe': case 'café': return LANE.CAFE;
            default: return LANE.BOTH;
        }
    }

    var ctx = null;
    var ctxKey = 'ha-app-ctx:' + cfg.name;

    function can(perm) {
        if (!ctx) return false;
        var p = (ctx.user && ctx.user.permissions) || [];
        return ctx.user && ctx.user.altitude === 'owner' ? true : p.indexOf(perm) >= 0;
    }
    function isDesk() { return !!(ctx && ctx.user && ctx.user.altitude === 'desk'); }
    function lane() { return laneOf(ctx && ctx.business && ctx.business.type); }
    function courtsLane() { var l = lane(); return l === LANE.VENUE || l === LANE.CAFE || l === LANE.BOTH; }

    function loadContext() {
        try {
            var cached = JSON.parse(window.sessionStorage.getItem(ctxKey) || 'null');
            if (cached) ctx = cached;
        } catch (e) { /* none */ }
        return api('context', { branch: false }).then(function (c) {
            ctx = c;
            try { window.sessionStorage.setItem(ctxKey, JSON.stringify(c)); } catch (e) { /* none */ }
            return c;
        }, function () { return ctx; });
    }

    /* ========================================================== destinations === */

    var u = cfg.urls || {};

    /** The bar, built like PartnerApp's `tabs`: lane decides the set, permissions trim it. */
    function tabs() {
        var l = lane();
        var t = ['home'];
        if (l !== LANE.VENUE) t.push('events');
        if (l !== LANE.EVENT) t.push('venues');
        t.push('sales');
        if ((l === LANE.VENUE || l === LANE.CAFE) && can('reports')) t.push('payments');
        t.push('scan');
        return t.filter(function (k) { return !!urlOf(k); });
    }

    /** The drawer's Navigation list: the bar plus what didn't fit (Matches, combined lane's Payments). */
    function navTabs() {
        var l = lane();
        var t = tabs().slice();
        if (l === LANE.VENUE || l === LANE.BOTH) {
            var at = t.indexOf('venues');
            if (at >= 0 && urlOf('matches')) t.splice(at + 1, 0, 'matches');
            if (l === LANE.BOTH && can('reports') && urlOf('payments') && t.indexOf('payments') < 0) {
                t.splice(t.indexOf('sales') + 1, 0, 'payments');
            }
        }
        return t;
    }

    function labelFor(tab) {
        var l = lane();
        if (tab === 'sales' && (l === LANE.VENUE || l === LANE.CAFE)) return 'Bookings';
        if (tab === 'venues' && l === LANE.CAFE) return 'Outlets';
        return { home: 'Home', events: 'Events', venues: 'Venues', matches: 'Matches', sales: 'Sales', payments: 'Payments', scan: 'Scan' }[tab] || tab;
    }

    /** A venue's Bookings tab is its day desk; an event host's is ticket sales. */
    function urlOf(tab) {
        if (tab === 'sales') {
            var l = lane();
            return (l === LANE.VENUE || l === LANE.CAFE) ? (u.bookings || u.sales) : (u.sales || u.bookings);
        }
        return u[tab] || null;
    }

    function path(url) { try { return new URL(url, location.origin).pathname.replace(/\/+$/, ''); } catch (e) { return ''; } }

    /** Which tab the current page belongs to: the longest matching URL wins. */
    function currentTab() {
        var here = location.pathname.replace(/\/+$/, '');
        var best = null, bestLen = -1;
        navTabs().forEach(function (k) {
            var p = path(urlOf(k));
            if (!p) return;
            var hit = k === 'home' ? here === p : (here === p || here.indexOf(p + '/') === 0);
            if (hit && p.length > bestLen) { best = k; bestLen = p.length; }
        });
        return best;
    }

    function isHome() { return path(u.home) === location.pathname.replace(/\/+$/, ''); }

    /** The fast app's own path for a URL, or null when the URL is somewhere else. */
    function spaPath(url) {
        var p = path(url);
        return p && (p === SPA_ROOT || p.indexOf(SPA_ROOT + '/') === 0) ? p : null;
    }

    function go(url) {
        if (!url) return;
        var into = cfg.spaUrl || SPA ? spaPath(url) : null;
        if (SPA) {
            if (into) navigate(into);
            else location.href = url;
            return;
        }
        // A console page linking into the fast app leaves the console for good.
        if (into) { location.href = url; return; }
        if (window.Livewire && typeof window.Livewire.navigate === 'function') window.Livewire.navigate(url);
        else location.href = url;
    }

    /*
     * In the fast app a screen change is a history entry and a redraw, never a page load.
     * Going into a drawer tool slides it in; Back slides it out; tabs cross-fade.
     */
    var depth = 0;
    function isToolPath(p) {
        var keys = Object.keys(screens);
        for (var i = 0; i < keys.length; i++) {
            if (screens[keys[i]].tool && path(urlOf(keys[i])) === p) return true;
        }
        return false;
    }
    function navigate(p, replace) {
        var here = location.pathname.replace(/\/+$/, '');
        if (p === here) { closeDrawer(); return; }
        var dir = isToolPath(p) ? 'push' : 'tab';
        try { history.replaceState(Object.assign({}, history.state, { ha: 1, d: depth, y: window.scrollY }), ''); } catch (e) { /* none */ }
        if (!replace && dir === 'push') depth++;
        history[replace ? 'replaceState' : 'pushState']({ ha: 1, d: depth, y: 0 }, '', p);
        swap(dir, 0);
    }
    function swap(dir, y) {
        closeDrawer();
        var draw = function () { mount(); window.scrollTo(0, y || 0); };
        var reduced = window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches;
        if (document.startViewTransition && !reduced) {
            if (dir !== 'tab') root.classList.add('ha-vt-' + dir);
            var t = document.startViewTransition(draw);
            var done = function () { root.classList.remove('ha-vt-push', 'ha-vt-pop'); };
            // A transition the browser skips (a second tap mid-slide) still draws the
            // screen; only its promises reject, and that isn't an error.
            t.finished.then(done, done);
            if (t.ready) t.ready.catch(function () {});
            if (t.updateCallbackDone) t.updateCallbackDone.catch(function () {});
            return;
        }
        draw();
        var main = document.querySelector('.fi-main');
        if (!main || reduced) return;
        main.classList.remove('ha-enter', 'ha-enter-push', 'ha-enter-pop');
        void main.offsetWidth;
        main.classList.add(dir === 'push' ? 'ha-enter-push' : dir === 'pop' ? 'ha-enter-pop' : 'ha-enter');
    }
    function back() {
        if (SPA && history.state && history.state.ha && history.state.d > 0) { history.back(); return; }
        if (SPA) { depth = 0; history.replaceState({ ha: 1, d: 0, y: 0 }, '', path(u.home)); swap('pop', 0); return; }
        var ref = document.referrer;
        if (ref && ref.indexOf(location.origin + '/partner') === 0 && history.length > 1) history.back();
        else go(u.home);
    }
    if (SPA) {
        window.addEventListener('popstate', function (e) {
            var st = e.state || {};
            var d = st.d || 0;
            var dir = d < depth ? 'pop' : 'tab';
            depth = d;
            swap(dir, st.y || 0);
        });
        // Every in-app link (drawer rows, Home's doors, screens' links) changes screen in place.
        document.addEventListener('click', function (e) {
            if (e.defaultPrevented || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
            var a = e.target.closest && e.target.closest('a[href]');
            if (!a || (a.target && a.target !== '_self') || a.hasAttribute('download')) return;
            var p = spaPath(a.getAttribute('href'));
            if (!p) return;
            e.preventDefault();
            navigate(p);
        });
        document.addEventListener('submit', function (e) {
            if (e.target && e.target.classList && e.target.classList.contains('ha-dout')) forgetHome();
        }, true);
    }

    /* =========================================================== bottom bar === */

    /**
     * The floating bar, built once and kept for the whole visit. It hangs off <html>, not
     * <body>, because a Livewire page swap replaces <body>; living outside it, the bar is
     * never torn down mid-move. One white thumb slides between tabs (the app's sliding
     * pill), and the icons glide to their new places with it (FLIP), so a tab change is a
     * single continuous motion rather than one pill fading out while another fades in.
     */
    var navBar = null;

    function renderNav() {
        // Livewire's Back/Forward restores a page snapshot that carries a dead copy of
        // this bar (no listeners, stale selection). Only the live one may stay.
        Array.prototype.forEach.call(document.querySelectorAll('#ha-nav'), function (n) { if (n !== navBar) n.remove(); });
        var bar = navBar;
        var keys = tabs();
        var sig = keys.join(',');
        if (!bar) {
            bar = navBar = h('<nav id="ha-nav" class="ha-nav" aria-label="Main"><div class="ha-nav-cap" role="tablist"></div></nav>');
        }
        if (bar.parentNode !== document.documentElement) document.documentElement.appendChild(bar);
        var cap = bar.firstElementChild;
        if (cap.getAttribute('data-sig') !== sig) {
            cap.setAttribute('data-sig', sig);
            cap.innerHTML = '<span class="ha-nav-thumb" aria-hidden="true"></span>' + keys.map(function (k) {
                var icon = NAV[k];
                return '<a href="' + esc(urlOf(k)) + '" role="tab" aria-selected="false" data-tab="' + k + '" class="ha-nav-slot" aria-label="' + esc(labelFor(k)) + '">'
                    + '<span class="ha-nav-in"><span class="ha-nav-glyph">' + glyph(icon.out, 'g-out') + glyph(icon.on, 'g-on') + '</span>'
                    + '<span class="ha-nav-word">' + esc(labelFor(k)) + '</span></span></a>';
            }).join('');
            if (!cap.__wired) cap.addEventListener('click', function (e) {
                var a = e.target.closest('.ha-nav-slot');
                if (!a) return;
                e.preventDefault();
                if (a.classList.contains('is-on')) return;
                haptic('tick');
                // The thumb starts moving on the tap; the page follows underneath it.
                // Until that page has arrived, the bar keeps pointing at the tab that was
                // tapped; a redraw from the page being left must not drag the thumb back.
                cap.__pending = { key: a.getAttribute('data-tab'), until: Date.now() + 10000 };
                selectTab(cap, cap.__pending.key, true);
                go(a.getAttribute('href'));
            });
            cap.__wired = true;
            cap.removeAttribute('data-on');
        }
        var want = currentTab();
        var p = cap.__pending;
        if (p) {
            if (want === p.key || Date.now() > p.until) cap.__pending = null;
            else return;
        }
        selectTab(cap, want, !!cap.getAttribute('data-on'));
    }

    function slotLeft(slot, cap) { return slot.querySelector('.ha-nav-in').getBoundingClientRect().left - cap.getBoundingClientRect().left; }

    function selectTab(cap, key, animate) {
        var slots = Array.prototype.slice.call(cap.querySelectorAll('.ha-nav-slot'));
        var thumb = cap.querySelector('.ha-nav-thumb');
        if (cap.getAttribute('data-on') === key && thumb.style.width) return;
        var reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
        animate = animate && !reduce && cap.offsetWidth > 0;

        // First: where every icon sits now.
        var first = animate ? slots.map(function (s) { return slotLeft(s, cap); }) : null;

        // The layout jumps straight to the new shape...
        slots.forEach(function (s) {
            var on = s.getAttribute('data-tab') === key;
            s.classList.toggle('is-on', on);
            s.setAttribute('aria-selected', on);
            if (on) s.removeAttribute('aria-label'); else s.setAttribute('aria-label', s.textContent.trim());
        });
        cap.setAttribute('data-on', key);
        var target = slots.filter(function (s) { return s.getAttribute('data-tab') === key; })[0];

        // ...the thumb travels there...
        cap.classList.toggle('is-still', !animate);
        if (target) {
            thumb.style.width = target.offsetWidth + 'px';
            thumb.style.transform = 'translateX(' + target.offsetLeft + 'px)';
            thumb.style.opacity = '1';
        } else {
            thumb.style.opacity = '0';
        }
        if (!animate) { void cap.offsetWidth; cap.classList.remove('is-still'); return; }

        // ...and each icon is played back from where it was (FLIP), on the thumb's curve.
        slots.forEach(function (s, i) {
            var inner = s.querySelector('.ha-nav-in');
            var dx = first[i] - slotLeft(s, cap);
            inner.style.transition = 'none';
            inner.style.transform = dx ? 'translateX(' + dx + 'px)' : '';
        });
        void cap.offsetWidth;
        slots.forEach(function (s) {
            var inner = s.querySelector('.ha-nav-in');
            inner.style.transition = '';
            inner.style.transform = '';
        });
    }

    /* =============================================================== header === */

    function bellHtml() {
        return '<a class="ha-hbtn ha-bell" href="' + esc(urlOf('sales') || u.notifications || '#') + '" aria-label="New bookings">'
            + '<svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M6 9.5a6 6 0 0 1 12 0c0 5 2 6.5 2 7.5H4c0-1 2-2.5 2-7.5z"/><path d="M10 20a2.2 2.2 0 0 0 4 0"/></svg></a>';
    }

    /** The white bar on every tab but Home (Home carries its own top, like the app). */
    /**
     * The header every tab carries: menu, the venue and where it is, then the bell.
     */
    function headerHtml() {
        var v = focusVenue();
        var name = (v && v.name) || cfg.name || 'Haraan Partner';
        var where = v && (v.branch || v.location);
        var role = altitudeLabel() === 'Owner' ? (courtsLane() ? 'Venue owner' : 'Owner') : altitudeLabel();
        return '<button type="button" class="ha-hbtn" data-drawer aria-label="Menu">' + mat('menu') + '</button>'
            + '<button type="button" class="ha-acct" data-drawer aria-label="Menu">'
            + '<span class="ha-acct-tx"><b>' + esc(name) + '</b><small>' + esc(where || role) + '</small></span></button>'
            + bellHtml();
    }

    /** The white bar on every tab but Home (Home carries its own, like the app). */
    function renderAppBar() {
        var bar = document.getElementById('ha-appbar');
        if (!bar) {
            bar = h('<header id="ha-appbar" class="ha-appbar ha-glassbar"></header>');
            document.body.insertBefore(bar, document.body.firstChild);
        }
        bar.innerHTML = headerHtml();
    }

    var venuesCache = null;
    function focusVenue() {
        if (!venuesCache || !venuesCache.length) return null;
        return venuesCache.filter(function (x) { return x.id === cfg.branch; })[0] || venuesCache[0];
    }

    /* =============================================================== drawer === */

    function altitudeLabel() {
        var a = ctx && ctx.user && ctx.user.altitude;
        return a === 'desk' ? 'Desk' : a === 'manager' ? 'Manager' : 'Owner';
    }

    function drawerRow(icon, label, opts) {
        opts = opts || {};
        var tag = opts.href ? 'a' : 'button';
        return '<' + tag + (opts.href ? ' href="' + esc(opts.href) + '"' : ' type="' + (opts.submit ? 'submit' : 'button') + '"')
            + ' class="ha-drow' + (opts.selected ? ' is-on' : '') + (opts.danger ? ' is-danger' : '') + '"'
            + (opts.name ? ' name="' + opts.name + '" value="' + esc(opts.value) + '"' : '') + '>'
            + '<span class="ha-drow-rail"></span>'
            + '<span class="ha-drow-ic">' + glyph(DRAWER[icon] || DRAWER.home) + '</span>'
            + '<span class="ha-drow-label">' + esc(label) + '</span>'
            + (opts.trailing ? '<span class="ha-drow-trail">' + glyph(DRAWER.check) + '</span>' : '')
            + '</' + tag + '>';
    }

    function section(title, first) {
        return '<div class="ha-dsec' + (first ? ' is-first' : '') + '"><span>' + esc(title) + '</span><i></i></div>';
    }

    function renderDrawer() {
        var wrap = document.getElementById('ha-drawer');
        if (!wrap) {
            wrap = h('<div id="ha-drawer" class="ha-drawer" aria-hidden="true"><div class="ha-scrim" data-close></div><aside class="ha-sheet" role="dialog" aria-label="Menu"></aside></div>');
            document.body.appendChild(wrap);
            wrap.addEventListener('click', function (e) {
                if (e.target.closest('[data-close]')) closeDrawer();
                else if (e.target.closest('a.ha-drow')) closeDrawer();
            });
        }
        var b = (ctx && ctx.business) || {};
        var name = b.name || cfg.name || 'Partner';
        var sub = b.type_label || (isDesk() ? 'Desk Console' : 'Sports Arena');
        var branches = (ctx && ctx.branches) || [];
        var active = branches.filter(function (x) { return x.id === cfg.branch; })[0];
        var l = lane();
        var sel = currentTab();

        var tools = [];
        if (l === LANE.VENUE || l === LANE.BOTH) tools.push(['operations', 'Operations']);
        if (l === LANE.VENUE || l === LANE.CAFE) tools.push(['settlement', 'Cash settlement']);
        if (l === LANE.VENUE || l === LANE.BOTH) tools.push(['standing', 'Standing slots']);
        if ((l === LANE.VENUE || l === LANE.BOTH) && can('pricing')) tools.push(['pricing', 'Pricing and courts']);
        tools.push(['customers', 'Customers']);
        if (can('pricing')) tools.push(['packages', 'Packages']);
        if (can('pricing')) tools.push(['academy', 'Academy']);
        if (!isDesk()) tools.push(['staff', 'Staff']);
        if (can('reports')) tools.push(['payouts', 'Payouts']);
        if (can('reports')) tools.push(['reports', 'Reports']);
        if ((l === LANE.VENUE || l === LANE.BOTH) && can('reports')) tools.push(['reviews', 'Reviews']);
        tools = tools.filter(function (t) { return !!u[t[0]]; });

        // Who is signed in, as plain text. The tabs already sit along the bottom edge, so
        // the menu only lists what they don't reach.
        var onBar = tabs();
        var rest = navTabs().filter(function (k) { return onBar.indexOf(k) < 0; });
        var html = '<div class="ha-dhead"><span class="ha-mono">' + esc(name.trim().charAt(0).toUpperCase()) + '</span>'
            + '<span class="ha-dname"><b>' + esc(name) + '</b><small>' + esc([altitudeLabel(), active ? (active.branch || active.name) : sub].filter(Boolean).join(' · ')) + '</small></span></div>'
            + '<div class="ha-dbody">' + (rest.length || tools.length ? section('Manage', true) : '')
            + rest.map(function (k) { return drawerRow(k, labelFor(k), { href: urlOf(k), selected: k === sel }); }).join('');

        if (tools.length) {
            html += tools.map(function (t) { return drawerRow(t[0], t[1], { href: u[t[0]] }); }).join('');
        }

        if (branches.length > 1 && cfg.branchUrl) {
            html += section('Outlets') + '<form method="POST" action="' + esc(cfg.branchUrl) + '"><input type="hidden" name="_token" value="' + esc(cfg.csrf) + '">'
                + drawerRow('outlet', 'All Outlets', { submit: true, name: 'venue_id', value: '', selected: cfg.branch == null, trailing: cfg.branch == null })
                + branches.map(function (br) {
                    var on = cfg.branch === br.id;
                    return drawerRow('outlet', br.branch || br.name, { submit: true, name: 'venue_id', value: br.id, selected: on, trailing: on });
                }).join('') + '</form>';
        }

        html += '</div><div class="ha-dfoot">'
            + (u.settings ? drawerRow('settings', 'Settings', { href: u.settings }) : '')
            + (u.support ? drawerRow('support', 'Help and support', { href: u.support }) : '')
            + (cfg.logout ? '<form method="POST" action="' + esc(cfg.logout) + '" class="ha-dout"><input type="hidden" name="_token" value="' + esc(cfg.csrf) + '">'
                + drawerRow('signout', 'Sign out', { submit: true, danger: true }) + '</form>' : '')
            + '</div>';
        wrap.querySelector('.ha-sheet').innerHTML = html;
    }

    function openDrawer() {
        var d = document.getElementById('ha-drawer');
        if (!d) return;
        renderDrawer();
        d.classList.add('is-open');
        d.setAttribute('aria-hidden', 'false');
        root.classList.add('ha-drawer-open');
    }
    function closeDrawer() {
        var d = document.getElementById('ha-drawer');
        if (!d) return;
        d.classList.remove('is-open');
        d.setAttribute('aria-hidden', 'true');
        root.classList.remove('ha-drawer-open');
    }

    document.addEventListener('click', function (e) {
        if (e.target.closest('[data-drawer]')) { e.preventDefault(); openDrawer(); }
    });
    document.addEventListener('keydown', function (e) { if (e.key === 'Escape') { closeDrawer(); closeSheet(); } });

    /* ================================================================= home === */

    var home = { data: null, insights: null, loading: false, timer: null, state: {} };

    /** One hour of the day, court by court (courtHours in PartnerApp.kt). */
    /**
     * The day hour by hour, court by court. Every hour lists the venue's courts in the
     * same order, a court that can't be sold then (another sport's hour, blocked) as
     * 'none', so a court's bookings always sit on its own row of the board.
     */
    function courtHours(grid) {
        if (!grid || !grid.slots) return [];
        var cols = grid.courts || [];
        var short = shortCourtNames(cols);
        return grid.slots.map(function (s) {
            var raw = s.time || s.label;
            var all = s.courts || [];
            var cells, courts, states;
            if (all.length && cols.length) {
                cells = cols.map(function (col) { return all.filter(function (c) { return c.court_id === col.id; })[0] || null; });
                courts = cols.map(function (col, i) {
                    return { name: col.name, short: short[i], kind: COURT.kind(col.sports && col.sports.length ? col.sports : s.sports) };
                });
                states = cells.map(function (c) { return !c || !c.allowed || c.block ? 'none' : c.is_booked ? 'booked' : c.is_held ? 'held' : 'open'; });
            } else {
                var cap = Math.max(1, s.capacity || 0);
                cells = [];
                courts = [];
                states = [];
                for (var i = 0; i < cap; i++) { cells.push(null); courts.push({ name: 'Court ' + (i + 1), short: String(i + 1), kind: COURT.kind(s.sports) }); states.push(i < Math.min(s.booked || 0, cap) ? 'booked' : 'open'); }
            }
            var priced = cells.filter(function (c, i) { return c && states[i] !== 'none'; });
            return {
                time: String(raw || '').trim(),
                start: slotStart(raw),
                cells: states,
                price: priced.length ? Math.min.apply(null, priced.map(function (c) { return c.price; })) : s.price,
                courts: courts,
                cellPrices: cells.map(function (c) { return c ? c.price : s.price; }),
                bookings: cells.map(function (c) {
                    var b = c && (c.bookings || [])[0];
                    if (!b) return null;
                    var ch = String(b.channel || '').toLowerCase();
                    return { id: b.id, customer: b.customer || 'Guest', phone: b.phone, amount: b.amount || 0, paid: b.amount_paid || 0, status: b.payment_status || '', walkIn: ch === 'offline' || ch === 'walk-in' || ch === 'desk' };
                }),
                total: states.filter(function (x) { return x !== 'none'; }).length,
                free: states.filter(function (x) { return x === 'open'; }).length,
            };
        }).filter(function (hh) { return hh.total > 0; });
    }

    /** "Court A", "Court B" → "A", "B" for the board's narrow label column; else the names. */
    function shortCourtNames(cols) {
        var names = cols.map(function (c) { return String(c.name || '').trim(); });
        var first = names[0] ? names[0].split(/\s+/)[0] : '';
        var shared = names.length > 1 && first && names.every(function (n) { var p = n.split(/\s+/); return p.length > 1 && p[0].toLowerCase() === first.toLowerCase(); });
        return names.map(function (n) { return shared ? n.split(/\s+/).slice(1).join(' ') : n; });
    }

    function slotLength(hours) {
        var starts = (hours || []).map(function (x) { return x.start; }).filter(isFinite)
            .filter(function (v, i, a) { return a.indexOf(v) === i; }).sort(function (a, b) { return a - b; });
        var gaps = [];
        for (var i = 1; i < starts.length; i++) if (starts[i] - starts[i - 1] > 0) gaps.push(starts[i] - starts[i - 1]);
        return gaps.length ? Math.min(60, Math.max(30, Math.min.apply(null, gaps))) : 60;
    }

    /** Court-hours still ahead / already played today, off the clock (courtHoursByClock). */
    function hoursByClock(hours) {
        var len = slotLength(hours);
        var now = minutesNow();
        var played = 0, total = 0;
        hours.forEach(function (x) { total += x.total; if (isFinite(x.start) && now >= x.start + len) played += x.total; });
        return [total - played, played];
    }

    function homeHost() {
        var host = document.getElementById('ha-home');
        if (!host) {
            var main = document.querySelector('.fi-main') || document.querySelector('main');
            if (!main) return null;
            host = h('<div id="ha-home" class="ha-home" aria-live="polite"></div>');
            main.insertBefore(host, main.firstChild);
        }
        return host;
    }

    function loadHome(quiet) {
        if (home.loading) return;
        var host = homeHost();
        if (!host) return;
        home.loading = true;
        if (!quiet && !home.data) host.innerHTML = skeleton();

        Promise.all([soft(api('venues', { branch: false })), soft(loadContext())]).then(function (first) {
            var venues = first[0] && first[0].data ? first[0].data : (first[0] || []);
            venuesCache = venues;
            var focus = venues.filter(function (v) { return v.id === cfg.branch; })[0] || venues[0] || null;
            var cl = courtsLane();
            var today = new Date();
            var tomorrow = new Date(Date.now() + 86400000);
            var f = !!quiet;
            return Promise.all([
                api('overview', { fresh: f }),
                api('today', { fresh: f }),
                focus && cl ? soft(api('venues/' + focus.id + '/day', { branch: false, date: ymd(today), fresh: f })) : null,
                can('reports') ? soft(api('payouts', { branch: false, fresh: f })) : null,
                cl ? soft(api('bookings', { fresh: f })) : null,
                focus && cl ? soft(api('venues/' + focus.id + '/day', { branch: false, date: ymd(tomorrow), fresh: f })) : null,
                cl ? soft(api('insights', { fresh: f })) : null,
            ]).then(function (r) {
                home.data = {
                    venues: venues, focus: focus, overview: r[0], day: r[1].data || r[1], grid: r[2],
                    payouts: r[3], recent: r[4] ? (r[4].data || r[4]) : null, tomorrowGrid: r[5],
                    insights: r[6] ? (r[6].data || r[6]) : null,
                };
                home.insights = home.data.insights;
                rememberHome();
                renderHome();
                renderAppBar();
                renderCompact();
            });
        }).catch(function () {
            if (!home.data) {
                host.innerHTML = '<div class="ha-fail"><b>Couldn’t load Home</b><span>Check your connection and try again.</span>'
                    + '<button type="button" class="ha-cta" data-retry>Try again</button></div>';
                host.querySelector('[data-retry]').addEventListener('click', function () { loadHome(); });
            }
        }).finally(function () { home.loading = false; });
    }

    /*
     * The fast app keeps the last Home it drew on this phone, so opening it again shows
     * that Home straight away and then quietly brings it up to date, as the app does.
     * Per partner and per outlet; dropped after 12 hours and on sign-out.
     */
    var HOME_KEY = 'haHome:' + (cfg.name || '') + ':' + (cfg.branch == null ? 'all' : cfg.branch);
    function rememberHome() {
        if (!SPA || !home.data) return;
        try { window.localStorage.setItem(HOME_KEY, JSON.stringify({ t: Date.now(), d: home.data })); } catch (e) { /* full or blocked */ }
    }
    function recallHome() {
        if (!SPA || home.data) return;
        try {
            var saved = JSON.parse(window.localStorage.getItem(HOME_KEY) || 'null');
            if (saved && Date.now() - saved.t < 12 * 3600 * 1000) { home.data = saved.d; home.insights = saved.d.insights; venuesCache = saved.d.venues; }
        } catch (e) { /* none */ }
    }
    function forgetHome() {
        try {
            Object.keys(window.localStorage).forEach(function (k) { if (k.indexOf('haHome:') === 0) window.localStorage.removeItem(k); });
        } catch (e) { /* none */ }
    }

    function skeleton() {
        return '<section class="ha-top"><div class="ha-topbody ha-skel is-hero"><i style="width:36%"></i><i class="s1" style="width:58%"></i><b></b></div></section><div class="ha-skel"><b class="s2"></b><b class="s3"></b></div>';
    }

    var riseOrder = 0;
    function rise(html) { var o = riseOrder++; return html.replace(/^<(\w+)/, '<$1 style="--rise:' + Math.min(o, 12) + '"'); }

    function renderHome() {
        var host = homeHost();
        var d = home.data;
        if (!host || !d) return;
        riseOrder = 0;
        if (!window.__haHomeDrawn) { window.__haHomeDrawn = true; try { performance.mark('ha-home-drawn'); } catch (e) { /* none */ } }
        var day = d.day;
        var o = d.overview;
        var cl = courtsLane();
        var settingUp = cl && !(day.setup ? day.setup.has_slots : (day.capacity && day.capacity.total > 0));
        var todayHours = d.grid ? courtHours(d.grid) : [];
        var tomorrowHours = d.tomorrowGrid ? courtHours(d.tomorrowGrid) : [];
        var len = slotLength(todayHours.length ? todayHours : tomorrowHours);
        var ins = home.insights && home.insights.enabled && !settingUp ? home.insights : null;

        var out = '';
        // ---- The day
        out += '<section class="ha-top" style="--rise:0"><div class="ha-topbody">'
            + (settingUp ? setupCard(d) : dayHero(d, todayHours, tomorrowHours, len))
            + '</div></section>';
        if (!settingUp) out += rise(heroActions(d, todayHours, len));

        if (day.closed && day.closed.length) {
            var names = day.closed.map(function (c) { return c.name || c; });
            out += rise('<div class="ha-closed"><i></i><span>' + esc(names.join(' · ')) + (names.length === 1 ? ' is closed today' : ' are closed today') + '</span></div>');
        }

        // ---- Who is coming
        if (!settingUp && day.next && day.next.length) {
            out += rise(sectionHead('Up next', 'All bookings', urlOf('sales')));
            out += rise('<div class="ha-timeline">' + day.next.map(timelineRow).join('') + '</div>');
        }
        if (day.chase && day.chase.count > 0 && day.chase.amount > 0) {
            out += rise('<a class="ha-chase" href="' + esc(urlOf('sales')) + '"><span>' + plural(day.chase.count, 'unpaid booking') + '</span><b>' + rupees(day.chase.amount) + '</b>' + mat('chevron') + '</a>');
        }

        // ---- Desk doors
        out += rise(doorsCard(d, settingUp));

        // ---- Payments
        if (d.recent) out += rise(paymentsCard(d));

        // ---- Insights
        if (ins) out += insightsHtml(ins);

        host.innerHTML = out;
        wireHome(host);
        wireBoard(host);
        placeHours(host);
        tickBoard();
        countUps(host);
        placeSegs(host);
        // Widths change when the typeface lands: set the switches again.
        if (document.fonts && document.fonts.status === 'loading') document.fonts.ready.then(function () { placeSegs(host); placeHours(host); });
        // Home has real numbers on screen: the launch splash can go (PartnerSplash.php).
        document.dispatchEvent(new Event('ha:ready'));
        // A payment that arrived since the last draw lands with the app's money buzz.
        if (home.payFresh && document.visibilityState === 'visible') haptic('money');
        home.payFresh = 0;
    }

    function sectionHead(title, action, href) {
        return '<div class="ha-shead"><b>' + esc(title) + '</b>'
            + (action && href ? '<a href="' + esc(href) + '">' + esc(action) + mat('chevron') + '</a>' : '') + '</div>';
    }

    /* ---- TodayStatus -------------------------------------------------------- */

    /* ---- The day: money on top, one bar per hour under it ------------------- */

    var WEEKDAY = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];

    /** How today stands against the same day last week. Only said when both figures count the same thing. */
    function versusLastWeek(d, total, over) {
        var days = d.insights && d.insights.week ? d.insights.week.days || [] : [];
        var t = days.filter(function (x) { return x.today; })[0];
        if (!t || !(t.last_revenue > 0) || Math.round(t.revenue) !== Math.round(total)) return '';
        var name = 'last ' + WEEKDAY[new Date().getDay()];
        var diff = Math.round(total - t.last_revenue);
        if (diff === 0) return 'Same as ' + name;
        if (diff > 0) return rupees(diff) + ' more than ' + name;
        // A day still running is not "less" yet: give the mark to reach.
        return over ? rupees(-diff) + ' less than ' + name : rupees(t.last_revenue) + ' came in ' + name;
    }

    function dayHero(d, todayHours, tomorrowHours, len) {
        var day = d.day;
        var cap = day.capacity || {};
        var money = day.money || {};
        var total = money.expected || 0;
        var clockH = todayHours.length ? hoursByClock(todayHours) : null;
        var over = (cap.total || 0) > 0 && (clockH ? clockH[0] : Math.max(0, cap.total - (cap.done || 0))) === 0;
        var showTomorrow = tomorrowHours.length > 0 && (over || !todayHours.length);
        var hours = showTomorrow ? tomorrowHours : todayHours;
        var now = showTomorrow ? null : minutesNow();
        var ahead = hours.filter(function (x) { return !(now != null && isFinite(x.start) && now >= x.start + len); });
        var open = ahead.reduce(function (t, x) { return t + x.free; }, 0);
        var worth = hours.length ? Math.round(sellableAhead(hours, now == null ? -1 : now, len)) : 0;

        var figure = total > 0 ? '<b class="ha-hero-fig" data-count="' + total + '">' + rupees(total) + '</b>'
            : '<b class="ha-hero-fig is-words">' + (!(cap.total > 0) ? 'Closed today' : over ? 'No bookings today' : 'No bookings yet') + '</b>';
        var note = total > 0 ? versusLastWeek(d, total, over) : '';
        if (!note && !showTomorrow && open > 0 && worth > 0) note = rupees(worth) + ' of slots still open';

        var key = [];
        if (total > 0) {
            key.push('<span><i class="k-paid"></i>' + rupees(money.collected || 0) + ' received</span>');
            if (money.due > 0) key.push('<a href="' + esc(urlOf('sales')) + '"><i class="k-due"></i>' + rupees(money.due) + ' to collect</a>');
        }
        if (open > 0 && !showTomorrow) key.push('<span><i class="k-open"></i>' + plural(open, 'slot') + ' open</span>');

        var venue = d.venues && d.venues.length > 1 && !cfg.branch && d.focus ? ' at ' + d.focus.name : '';
        return '<div class="ha-hero ha-board"><p class="ha-hero-day">' + (total > 0 ? 'Booked today, ' : 'Today, ') + WEEKDAY[new Date().getDay()] + '</p>' + figure
            + '<p class="ha-hero-note">' + esc(note) + '</p>'
            + (hours.length ? '<div class="ha-hc-top' + (showTomorrow || venue ? '' : ' is-blank') + '"><span class="ha-bd-key">' + (showTomorrow ? 'Tomorrow, ' + plural(open, 'slot') + ' open' : esc(venue.trim())) + '</span><span class="ha-bd-read" hidden></span></div>' + hourChart(hours, now, len, showTomorrow) : '')
            + (key.length ? '<div class="ha-hero-key">' + key.join('') + '</div>' : '') + '</div>';
    }

    /**
     * One bar per hour, stacked by court. Height is what the hour sells for; the fill says
     * what became of it: white paid, yellow to collect, outline still open.
     */
    function hourChart(hours, now, len, tomorrow) {
        // A long day drops the empty hours already gone, so what's left to sell gets the room.
        if (now != null && hours.length > 17) {
            var from = hours.findIndex(function (x) {
                return !isFinite(x.start) || x.start + len > now - len || x.cells.some(function (c) { return c === 'booked' || c === 'held'; });
            });
            hours = hours.slice(Math.max(0, Math.min(from < 0 ? hours.length : from, hours.length - 12)));
        }
        function past(x) { return now != null && isFinite(x.start) && now >= x.start + len; }
        function price(x, i) { return Number(x.cellPrices[i] != null ? x.cellPrices[i] : x.price) || 1; }
        var courts = hours.reduce(function (m, x) { return x.courts.length > m.length ? x.courts : m; }, []);
        var top = hours.reduce(function (m, x) {
            return Math.max(m, x.cells.reduce(function (t, c, i) { return t + (c === 'none' ? 0 : price(x, i)); }, 0));
        }, 1);
        var nowCol = -1;
        hours.forEach(function (x, i) { if (nowCol < 0 && now != null && isFinite(x.start) && now >= x.start && now < x.start + len) nowCol = i; });

        var cols = hours.map(function (x, c) {
            var gone = past(x);
            var part = { paid: 0, due: 0, held: 0, open: 0 };
            x.cells.forEach(function (st, i) {
                if (st === 'none' || (gone && st !== 'booked')) return;
                var bk = x.bookings[i];
                part[st === 'booked' ? (bk && bk.amount - bk.paid > 0 ? 'due' : 'paid') : st] += price(x, i);
            });
            var segs = ['open', 'held', 'due', 'paid'].map(function (k) {
                return part[k] > 0 ? '<i class="is-' + k + '" style="height:' + (part[k] / top * 100).toFixed(1) + '%"></i>' : '';
            }).join('');
            var can = x.cells.some(function (st, i) { return (st === 'booked' && x.bookings[i]) || (st === 'open' && !gone); });
            return '<button type="button" class="ha-hc-col' + (gone ? ' is-past' : '') + (c === nowCol ? ' is-now' : '') + '" data-col="' + c + '" data-hour="' + c + '"' + (can ? '' : ' disabled')
                + ' aria-label="' + esc(readout(x, courts, gone)) + '">' + (c === nowCol ? '<em>Now</em>' : '') + (segs || '<i class="is-none"></i>') + '</button>';
        }).join('');

        // Clock hours under the bar where each begins.
        var step = hours.length <= 8 ? 1 : hours.length <= 12 ? 2 : hours.length <= 17 ? 3 : 4;
        var marks = hours.map(function (x, i) {
            return isFinite(x.start) && x.start % 60 === 0 && (x.start / 60) % step === 0 ? '<span style="--c:' + i + '">' + esc(shortTime(x.time)) + '</span>' : '';
        }).join('');

        home.state.gridHours = hours;
        home.state.gridCourts = courts;
        home.state.gridLen = len;
        home.state.gridLive = now != null;
        home.state.gridDate = ymd(tomorrow ? new Date(Date.now() + 86400000) : new Date());

        return '<div class="ha-hc" data-scrub style="--n:' + hours.length + '"><div class="ha-hc-cols">' + cols + '</div>'
            + (nowCol >= 0 ? '<i class="ha-bd-line" style="--c:' + nowCol + '" hidden></i>' : '') + '</div>'
            + '<div class="ha-bd-hours" style="--n:' + hours.length + '">' + marks + '</div>';
    }

    /** A bar was tapped: straight to its one court, or a short list when several courts share the hour. */
    function hourTap(c) {
        var x = (home.state.gridHours || [])[c];
        if (!x) return;
        var gone = home.state.gridLive && isFinite(x.start) && minutesNow() >= x.start + (home.state.gridLen || 60);
        var picks = [];
        x.cells.forEach(function (st, i) { if ((st === 'booked' && x.bookings[i]) || (st === 'open' && !gone)) picks.push(i); });
        if (!picks.length) return;
        if (picks.length === 1) { cellTap(picks[0] + ':' + c); return; }
        haptic('tick');
        var sheet = h('<div id="ha-sheet" class="ha-bsheet"><div class="ha-scrim" data-x></div><div class="ha-bsheet-in" role="dialog" aria-label="' + esc(shortTime(x.time)) + '">'
            + '<i class="ha-grab"></i><h3>' + esc(shortTime(x.time)) + '</h3><div class="ha-hs">' + picks.map(function (i) {
                var bk = x.bookings[i];
                var booked = x.cells[i] === 'booked';
                var owed = booked ? Math.max(0, bk.amount - bk.paid) : 0;
                return '<button type="button" data-pick="' + i + ':' + c + '"><span><b>' + esc(booked ? bk.customer : 'Open') + '</b><small>' + esc((home.state.gridCourts[i] || {}).name || 'Court ' + (i + 1)) + '</small></span>'
                    + '<span class="ha-hs-r"><b>' + rupees(booked ? bk.amount : x.cellPrices[i] != null ? x.cellPrices[i] : x.price) + '</b><small class="' + (owed > 0 ? 'is-due' : '') + '">' + (booked ? (owed > 0 ? 'Not paid' : 'Paid') : 'Tap to book') + '</small></span></button>';
            }).join('') + '</div></div></div>');
        document.body.appendChild(sheet);
        requestAnimationFrame(function () { sheet.classList.add('is-open'); });
        sheet.addEventListener('click', function (e) {
            var p = e.target.closest('[data-pick]');
            if (p) { sheet.remove(); cellTap(p.getAttribute('data-pick')); return; }
            if (e.target.closest('[data-x]')) closeSheet();
        });
    }

    /** "7 PM, 9 PM to 11 PM": today's open hours in words a player can read. */
    function openTimes(hours, now, len) {
        var runs = [];
        hours.forEach(function (x) {
            if (!isFinite(x.start) || now >= x.start || !x.free) return;
            var last = runs[runs.length - 1];
            if (last && last[1] === x.start) last[1] = x.start + len; else runs.push([x.start, x.start + len]);
        });
        return runs.map(function (r) { return r[1] - r[0] <= len ? clock(r[0]) : clock(r[0]) + ' to ' + clock(r[1]); }).join(', ');
    }

    function heroActions(d, todayHours, len) {
        if (!d.focus || !courtsLane()) return '';
        var times = openTimes(todayHours, minutesNow(), len);
        var text = 'Book a court at ' + d.focus.name + ' on Haraan' + (times ? '. Open today: ' + times : '') + '\n' + cfg.shareBase + '/' + d.focus.id;
        return '<div class="ha-acts">'
            + (urlOf('sales') ? '<a class="ha-act is-main" href="' + esc(urlOf('sales')) + '" data-walkin><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg>Walk-in</a>' : '')
            + '<button type="button" class="ha-act" data-share="' + esc(text) + '"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 15V4M8 7.500 12 3.500l4 4M5 12v6.500A1.500 1.500 0 0 0 6.500 20h11a1.500 1.500 0 0 0 1.500-1.500V12"/></svg>' + (times ? 'Share slots' : 'Share link') + '</button></div>';
    }

    function setupCard(d) {
        var listed = d.venues && d.venues.length > 0;
        var done = (listed ? 1 : 0) + (d.overview.sales && d.overview.sales.bookings_total > 0 ? 1 : 0);
        var title = !listed ? 'Your venue isn’t on Haraan yet' : (d.focus ? d.focus.name : 'Your venue') + ' isn’t bookable yet';
        var body = !listed ? 'Haraan lists venues for their owners. Message us and we’ll put yours on the app.'
            : 'Publish your time slots and players can book your courts straight away.';
        var href = listed ? (u.venues || u.bookings) : u.support;
        return '<div class="ha-setup"><small>Set up · ' + done + ' of 3 done</small><h2>' + esc(title) + '</h2><p>' + esc(body) + '</p>'
            + (href ? '<a class="ha-setup-cta" href="' + esc(href) + '">' + (listed ? 'Add time slots' : 'Message Haraan') + '</a>' : '') + '</div>';
    }

    /* ---- DayGridCard --------------------------------------------------------- */

    /** Rupees still sellable today: each open court-hour that hasn't started (sellableAhead). */
    function sellableAhead(hours, now, len) {
        return hours.filter(function (x) { return !(isFinite(x.start) && now >= x.start + len); }).reduce(function (t, x) {
            return t + x.cells.reduce(function (a, c, i) { return a + (c === 'open' ? (x.cellPrices[i] != null ? x.cellPrices[i] : x.price) : 0); }, 0);
        }, 0);
    }

    /** "7 PM   VADI · HR   padi · open ₹400": what's under the finger while it slides. */
    function readout(x, courts, past) {
        return [shortTime(x.time)].concat(x.cells.map(function (c, i) {
            if (c === 'none') return null;
            var name = (courts[i] || {}).name || 'Court ' + (i + 1);
            var price = x.cellPrices[i] != null ? x.cellPrices[i] : x.price;
            if (c === 'booked') return name + ' · ' + (x.bookings[i] ? String(x.bookings[i].customer).split(' ')[0] : 'booked');
            if (c === 'held') return name + ' · being paid';
            return past ? name + ' · went unsold' : name + ' · open ' + rupees(price);
        }).filter(Boolean)).join('   ');
    }

    /** Hour labels that would crowd the one before them are dropped, after layout (HourLabels). */
    function placeHours(host) {
        host.querySelectorAll('.ha-bd-hours').forEach(function (row) {
            var lastRight = -Infinity;
            var box = row.getBoundingClientRect();
            row.querySelectorAll('span').forEach(function (sp) {
                sp.hidden = false;
                var r = sp.getBoundingClientRect();
                var left = Math.max(0, Math.min(box.width - r.width, r.left - box.left));
                sp.style.setProperty('--x', left.toFixed(1) + 'px');
                sp.classList.add('is-placed');
                if (left < lastRight + 6) sp.hidden = true;
                else lastRight = left + r.width;
            });
        });
    }

    /** Slide along the board to read it hour by hour, with a tick per hour. */
    function wireBoard(host) {
        var board = host.querySelector('[data-scrub]');
        if (!board) return;
        var card = board.closest('.ha-board');
        var read = card.querySelector('.ha-bd-read');
        var key = card.querySelector('.ha-bd-key');
        var x0 = null, y0 = null, col = null, scrubbing = false;
        function colAt(clientX) {
            var hours = home.state.gridHours || [];
            if (!hours.length) return null;
            var cells = board.querySelector('.ha-hc-cols');
            var r = cells.getBoundingClientRect();
            var cw = (r.width - 3 * (hours.length - 1)) / hours.length;
            return Math.max(0, Math.min(hours.length - 1, Math.floor((clientX - r.left) / (cw + 3))));
        }
        function show(c) {
            if (c === col) return;
            col = c;
            haptic('tick');
            board.querySelectorAll('.ha-hc-col.is-lift').forEach(function (b) { b.classList.remove('is-lift'); });
            board.querySelectorAll('.ha-hc-col[data-col="' + c + '"]').forEach(function (b) { b.classList.add('is-lift'); });
            var hrs = home.state.gridHours, x = hrs[c];
            var gone = home.state.gridLive && isFinite(x.start) && minutesNow() >= x.start + (home.state.gridLen || 60);
            read.textContent = readout(x, home.state.gridCourts || [], gone);
            read.hidden = false; key.hidden = true;
        }
        function end() {
            if (scrubbing) {
                board.querySelectorAll('.ha-hc-col.is-lift').forEach(function (b) { b.classList.remove('is-lift'); });
                read.hidden = true; key.hidden = false;
                // The tap that ends a slide must not also open the cell under it.
                board.addEventListener('click', function stop(e) { e.stopPropagation(); e.preventDefault(); }, { capture: true, once: true });
                setTimeout(function () { board.dispatchEvent(new Event('ha-noop')); }, 0);
            }
            x0 = null; col = null; scrubbing = false;
        }
        board.addEventListener('pointerdown', function (e) { x0 = e.clientX; y0 = e.clientY; scrubbing = false; col = null; });
        board.addEventListener('pointermove', function (e) {
            if (x0 == null) return;
            if (!scrubbing) {
                if (Math.abs(e.clientX - x0) < 8 || Math.abs(e.clientX - x0) < Math.abs(e.clientY - y0)) return;
                scrubbing = true;
                try { board.setPointerCapture(e.pointerId); } catch (err) { /* none */ }
            }
            show(colAt(e.clientX));
        });
        board.addEventListener('pointerup', end);
        board.addEventListener('pointercancel', end);
    }

    /** The board's clock and now-line move with the minute while Home sits open. */
    var boardTimer = null;
    function tickBoard() {
        clearInterval(boardTimer);
        boardTimer = setInterval(function () {
            var card = document.querySelector('#ha-home .ha-board');
            if (!card || !home.state.gridLive || document.visibilityState !== 'visible') return;
            var now = minutesNow();
            var hours = home.state.gridHours || [], len = home.state.gridLen || 60;
            var col = -1;
            hours.forEach(function (x, i) { if (col < 0 && isFinite(x.start) && now >= x.start && now < x.start + len) col = i; });
            var lineEl = card.querySelector('.ha-bd-line');
            var was = lineEl ? +lineEl.style.getPropertyValue('--c') : -1;
            // A new hour changes what's past and what's on court: draw Home again.
            if (col !== was) { renderHome(); return; }
                    }, 30000);
    }

    /* ---- Desk doors ---------------------------------------------------------- */

    function whatsappMark() {
        return '<svg viewBox="0 0 30 30" class="ha-wa" aria-hidden="true"><path d="M15 2.4a12.6 12.6 0 1 1 0 25.2 12.6 12.6 0 0 1 0-25.2zM7.2 22.8 2.1 28.2l8.5-1.4z" fill="#A3ADBB"/>'
            + '<g transform="translate(8.2 8.2) scale(.567)"><path fill="#fff" d="' + MAT.phone + '"/></g></svg>';
    }

    function doorsCard(d, withWalkIn) {
        var doors = [];
        var cl = courtsLane();
        if (withWalkIn && d.focus && cl && urlOf('sales')) doors.push(['walkin', 'Walk-in', urlOf('sales')]);
        if (can('reports') && u.reports) doors.push(['reports', 'Reports', u.reports]);
        if (d.focus && cl) doors.push(['wa', 'WhatsApp', null]);
        if (can('reports') && u.payouts) doors.push(['settlement', 'Settlement', u.payouts]);
        if (doors.length < 2 && urlOf('scan')) doors.push(['scan', 'Scan', urlOf('scan')]);
        if (doors.length < 2 && u.support) doors.push(['help', 'Help', u.support]);
        if (!doors.length) return '';
        return '<div class="ha-doors"><div class="ha-doors-row">' + doors.map(function (x) {
            if (x[0] === 'wa') {
                return '<button type="button" class="ha-door is-locked" data-locked="WhatsApp bookings are coming in the next update.">'
                    + '<span class="ha-door-tile">' + whatsappMark() + '<span class="ha-door-lock">' + mat('lock') + '</span></span><b>WhatsApp</b></button>';
            }
            return '<a class="ha-door" href="' + esc(x[2]) + '"><span class="ha-door-tile">' + glyph(DOORS[x[0]]) + '</span><b>' + esc(x[1]) + '</b></a>';
        }).join('') + '</div><div class="ha-doors-note" hidden>' + mat('lock') + '<span></span></div></div>';
    }

    /* ---- Payments ------------------------------------------------------------ */

    var MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
    var WAYS = { upi: ['UPI', '#2563EB'], online: ['Haraan', '#60A5FA'], cash: ['Cash', '#F59E0B'], card: ['Card', '#1E3A8A'] };

    function paymentEntries(list) {
        var now = new Date();
        var yest = new Date(Date.now() - 86400000);
        function same(a, b) { return a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate(); }
        return (list || []).filter(function (b) {
            var s = String(b.status || '').toLowerCase();
            return b.amount > 0 && !(s.indexOf('cancel') === 0 || s === 'expired' || s === 'refunded');
        }).map(function (b) {
            var at = b.created_at ? new Date(b.created_at) : null;
            if (!at || isNaN(at)) return null;
            var label = same(at, now) ? at.toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' }).toUpperCase()
                : same(at, yest) ? 'Yesterday' : at.getDate() + ' ' + MONTHS[at.getMonth()];
            var m = String(b.payment_method || '').toLowerCase();
            var paid = Number(b.amount_paid) || 0;
            var way = m === 'cash' ? 'cash' : (m === 'upi' || m === 'upi_qr') ? 'upi' : m === 'card' ? 'card' : m === '' ? (paid > 0 ? 'online' : null) : 'online';
            return { name: b.customer || 'Guest', amount: Number(b.amount) || 0, paid: paid, way: way, walkIn: String(b.channel || '').toLowerCase() === 'offline', when: label, today: same(at, now), at: at.getTime() };
        }).filter(Boolean).sort(function (a, b) { return b.at - a.at; });
    }

    /**
     * The drawn object a payment row carries: how the money actually came in. A note for
     * cash, the UPI mark on a phone, a card, a Haraan ticket — or an empty coin when
     * nothing has been paid yet. 40-unit art, 1.6 strokes, the method's own colour.
     */
    function payToken(way) {
        var c = way ? WAYS[way][1] : '#D97706';
        var o = '<svg viewBox="0 0 40 40" aria-hidden="true">';
        if (way === 'cash') {
            return o + '<rect x="9" y="9.5" width="24" height="14" rx="2" transform="rotate(-9 21 16.5)" fill="#FEF3C7" stroke="#D97706" stroke-width="1.4" stroke-opacity=".55"/>'
                + '<rect x="6.5" y="14.5" width="27" height="15.5" rx="2.2" fill="#FFFBEB" stroke="#D97706" stroke-width="1.6"/>'
                + '<circle cx="20" cy="22.2" r="4.1" fill="none" stroke="#D97706" stroke-width="1.5"/>'
                + '<path d="M18.4 20.4h3.3M18.4 22h3.3M19.2 20.4c1.9 0 1.9 3.1 0 3.1l2.3 2" fill="none" stroke="#B45309" stroke-width="1.1" stroke-linecap="round" stroke-linejoin="round"/>'
                + '<path d="M9.6 17.6v1.6M30.4 25.4v1.6" stroke="#D97706" stroke-width="1.5" stroke-linecap="round"/></svg>';
        }
        if (way === 'upi') {
            return o + '<rect x="12" y="5.5" width="16" height="29" rx="3.4" fill="#fff" stroke="' + c + '" stroke-width="1.6"/>'
                + '<path d="M17.6 8.6h4.8" stroke="' + c + '" stroke-width="1.4" stroke-linecap="round" stroke-opacity=".5"/>'
                + '<path d="M15.6 15.4 20 20l-4.4 4.6z" fill="' + c + '" fill-opacity=".45"/><path d="M19.2 15.4 23.6 20l-4.4 4.6z" fill="' + c + '"/>'
                + '<path d="M16.5 29.6h7" stroke="' + c + '" stroke-width="1.4" stroke-linecap="round" stroke-opacity=".5"/></svg>';
        }
        if (way === 'card') {
            return o + '<rect x="5.5" y="10" width="29" height="20" rx="3" fill="#EEF2FF" stroke="' + c + '" stroke-width="1.6"/>'
                + '<path d="M5.5 15.4h29" stroke="' + c + '" stroke-width="2.4"/>'
                + '<rect x="9" y="19.4" width="6" height="4.4" rx="1" fill="none" stroke="' + c + '" stroke-width="1.3"/>'
                + '<path d="M19 25.6h6.5M27.5 25.6h3" stroke="' + c + '" stroke-width="1.5" stroke-linecap="round"/></svg>';
        }
        if (way === 'online') {
            return o + '<path d="M7 12.5h26v4.2a3.3 3.3 0 0 0 0 6.6v4.2H7v-4.2a3.3 3.3 0 0 0 0-6.6z" fill="#EFF6FF" stroke="#2563EB" stroke-width="1.6" stroke-linejoin="round"/>'
                + '<path d="M25.5 13.2v13.6" stroke="#2563EB" stroke-width="1.3" stroke-dasharray="1.6 2" stroke-opacity=".6"/>'
                + '<path d="M12.2 17v6M17.4 17v6M12.2 20h5.2" stroke="#2563EB" stroke-width="1.8" stroke-linecap="round"/></svg>';
        }
        return o + '<circle cx="20" cy="20" r="11" fill="none" stroke="' + c + '" stroke-width="1.6" stroke-dasharray="3 2.6"/>'
            + '<path d="M20 15v5.4l3.4 2" fill="none" stroke="' + c + '" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>';
    }

    /* ---- Later today ------------------------------------------------------- */

    function timelineRow(b) {
        return '<div class="ha-tl"><span class="ha-tl-time' + (b.running ? ' is-now' : '') + '">' + esc(shortTime(b.time) || '—') + '</span>'
            + '<span class="ha-tl-main"><b>' + esc(b.customer || 'Guest') + '</b>'
            + '<small>' + esc([b.running ? 'On court' : null, b.court || b.venue, b.walk_in ? 'Walk-in' : null].filter(Boolean).join(' · ')) + '</small></span>'
            + '<span class="ha-tl-amt"><b>' + rupees(b.amount) + '</b>' + (b.paid ? '<small>Paid</small>' : '<small class="is-due">Unpaid</small>') + '</span></div>';
    }

    /* ---- Insights ---------------------------------------------------------- */

    /* ---- Under the day: each section gives one answer, then the drawing that shows it ---- */

    // Blue is money that came through Haraan, ink is money taken at the counter.
    var WAY_TONE = { online: '#1550F0', upi: '#8FAEFB', card: '#5B677A', cash: '#0B1220' };

    function section(cls, title, right, body) {
        return '<section class="ha-card hs ' + cls + '"><div class="hs-head"><h3>' + esc(title) + '</h3>' + (right || '') + '</div>' + body + '</section>';
    }

    /** "₹850", "₹4.4k", "₹1.2L": short enough to sit on a bar. */
    function rupeesShort(v) {
        v = Math.round(Number(v) || 0);
        function cut(n) { return String(Math.round(n * 10) / 10); }
        return v >= 100000 ? '₹' + cut(v / 100000) + 'L' : v >= 10000 ? '₹' + Math.round(v / 1000) + 'k' : v >= 1000 ? '₹' + cut(v / 1000) + 'k' : '₹' + v;
    }

    function payKey(e) { return String(e.at) + ':' + e.paid + ':' + e.name.length; }

    function paymentsCard(d) {
        var entries = paymentEntries(d.recent);
        entries.forEach(function (e) { e.key = payKey(e); });
        var todays = entries.filter(function (e) { return e.today && e.paid > 0; });
        var received = todays.reduce(function (s, e) { return s + e.paid; }, 0);
        var byWay = {};
        todays.forEach(function (e) { if (e.way) byWay[e.way] = (byWay[e.way] || 0) + e.paid; });
        var ways = ['online', 'upi', 'card', 'cash'].filter(function (w) { return byWay[w] > 0; });
        var toBank = d.payouts && d.payouts.balance ? (d.payouts.balance.in_flight || 0) + (d.payouts.balance.available || 0) : 0;

        // What's new since the last time this card was drawn: those land with a drop.
        var seen = home.paySeen;
        var fresh = {};
        if (seen) todays.forEach(function (e) { if (!seen[e.key]) fresh[e.key] = true; });
        home.paySeen = {};
        todays.forEach(function (e) { home.paySeen[e.key] = true; });
        home.payFresh = Object.keys(fresh).length;

        var body = received > 0
            ? '<b class="hs-fig-pay hs-fig" data-count="' + received + '">' + rupees(received) + '</b>'
                + '<div class="hs-split">' + ways.map(function (w) { return '<i style="flex:' + byWay[w] + ';background:' + WAY_TONE[w] + '"></i>'; }).join('') + '</div>'
                + '<div class="hs-ways">' + ways.map(function (w) {
                    return '<span><small><i style="background:' + WAY_TONE[w] + '"></i>' + WAYS[w][0] + '</small><b>' + rupees(byWay[w]) + '</b></span>';
                }).join('') + '</div>'
            : '<b class="hs-say">Nothing received yet today</b>';

        // Only money that has arrived: what's still owed has its own row above.
        var rows = entries.filter(function (e) { return e.paid > 0; }).slice(0, 4);
        if (rows.length) {
            body += (received > 0 ? '' : '<p class="hs-note">Your last payments</p>') + '<div class="hs-rows">' + rows.map(function (e) {
                var owed = Math.max(0, e.amount - e.paid);
                return '<div class="hs-pay' + (fresh[e.key] ? ' is-new' : '') + '"><time' + (e.today ? ' class="is-today"' : '') + '>' + esc(e.when) + '</time><span><b>' + esc(e.name) + '</b><small>'
                    + esc((e.way === 'online' ? 'Haraan' : e.way ? WAYS[e.way][0] : 'Paid') + (e.walkIn ? ', walk-in' : '')) + '</small></span>'
                    + '<span class="hs-r"><b>' + rupees(e.paid) + '</b>' + (owed > 0 ? '<small class="is-due">' + rupees(owed) + ' left</small>' : '') + '</span></div>';
            }).join('') + '</div>';
        }
        if (toBank > 0 && can('reports') && u.payouts) {
            body += '<a class="hs-bank" href="' + esc(u.payouts) + '"><span>On its way to your bank</span><b>' + rupees(toBank) + '</b>' + mat('chevron') + '</a>';
        }
        return section('hs-paid', 'Received today', urlOf('sales') ? '<a href="' + esc(urlOf('sales')) + '">View all' + mat('chevron') + '</a>' : '', body);
    }

    function insightsHtml(ins) {
        var out = rise(weekCard(ins));
        if (ins.heatmap && ins.heatmap.hours && ins.heatmap.hours.length) out += rise(busyCard(ins.heatmap));
        out += rise(channelCard(ins));
        if (ins.customers) out += rise(customersCard(ins.customers, home.state.custMonthly !== false));
        if (ins.growth && ins.growth.points && ins.growth.points.length >= 2) out += rise(growthCard(ins.growth, ins.milestones));
        return out;
    }

    /* ---- The week ----------------------------------------------------------- */

    var LONG_DAY = { Mon: 'Monday', Tue: 'Tuesday', Wed: 'Wednesday', Thu: 'Thursday', Fri: 'Friday', Sat: 'Saturday', Sun: 'Sunday' };

    function weekCard(ins) {
        var s = home.state;
        var w = ins.week;
        var hoursMode = !!s.hoursMode;
        var days = w.days || [];
        if (s.weekStart !== w.start) { s.weekStart = w.start; 
            // Today, or in a week gone by the day that earned most.
            s.selDay = days.findIndex(function (x) { return x.today; });
            if (s.selDay < 0) s.selDay = days.reduce(function (m, x, i) { return (x.revenue || 0) > (days[m].revenue || 0) ? i : m; }, 0);
        }
        var tot = w.totals || {};
        var val = function (d) { return (hoursMode ? d.booked_hours : d.revenue) || 0; };
        var lst = function (d) { return (hoursMode ? d.last_booked_hours : d.last_revenue) || 0; };
        var say = hoursMode ? hoursLabel : rupees;
        var top = days.reduce(function (m, d) { return Math.max(m, val(d), lst(d)); }, 0) || 1;

        // Like against like: a week still running is measured to the same day last week.
        var running = days.some(function (d) { return d.future; });
        var done = days.filter(function (d) { return !d.future; });
        var a = done.reduce(function (t, d) { return t + val(d); }, 0), b = done.reduce(function (t, d) { return t + lst(d); }, 0);
        var diff = Math.round((a - b) * 10) / 10;
        var vs = w.next ? 'the week before' : 'last week';
        var ahead = Math.round(days.filter(function (d) { return d.future; }).reduce(function (t, d) { return t + val(d); }, 0) * 10) / 10;
        var note = [];
        if (a > 0 || b > 0) note.push('<span class="' + (diff > 0 ? 'is-good' : '') + '">' + (diff === 0 ? 'Level with ' + vs + (running ? ' so far' : '')
            : say(Math.abs(diff)) + (diff > 0 ? ' more than ' : ' less than ') + vs + (running ? ' by this day' : '')) + '</span>');
        if (ahead > 0) note.push(say(ahead) + ' of this is booked ahead');
        note = note.join('<br>') || (w.next ? 'No bookings that week' : 'No bookings this week yet');

        // Each day is a full column: last week pale behind, this week solid in front, so no day looks blank.
        var bars = days.map(function (d, i) {
            var v = val(d), l = lst(d);
            return '<button type="button" class="hs-day' + (d.today ? ' is-today' : '') + (i === s.selDay ? ' is-sel' : '') + '" data-day="' + i + '" aria-pressed="' + (i === s.selDay) + '" aria-label="' + esc(d.label + ' ' + d.day + ': ' + say(v) + ', ' + vs + ' ' + say(l)) + '">'
                + '<span class="hs-day-col"><span>' + (l > 0 ? '<u style="height:' + Math.max(3, l / top * 100).toFixed(1) + '%"></u>' : '')
                + (v > 0 ? '<i style="height:' + Math.max(3, v / top * 100).toFixed(1) + '%"><em>' + (hoursMode ? hrs(v) : rupeesShort(v)) + '</em></i>' : '') + '</span></span>'
                + '<b>' + esc(d.label) + '</b><small>' + d.day + '</small></button>';
        }).join('');
        var p = days[s.selDay];
        var line = !p ? '' : '<div class="hs-pick"><span><b>' + esc(LONG_DAY[p.label] || p.label) + (p.today ? ', today' : '') + '</b><small>' + hoursLabel(p.booked_hours || 0) + ' booked' + (p.future ? ' so far' : '') + '</small></span>'
            + '<span><b>' + rupees(p.revenue || 0) + '</b><small>' + rupees(p.last_revenue || 0) + ' ' + vs + '</small></span></div>';

        return section('ha-week' + (s.weekLoading ? ' is-loading' : ''), w.label || 'This week',
            '<span class="hs-arrows"><button type="button" data-week="' + esc(w.prev || '') + '" aria-label="Previous week"' + (w.prev ? '' : ' disabled') + '>' + mat('chevronLeft') + '</button>'
            + '<button type="button" data-week="' + esc(w.next || '') + '" aria-label="Next week"' + (w.next ? '' : ' disabled') + '>' + mat('chevron') + '</button></span>',
            '<div class="hs-lead"><b class="hs-fig-week hs-fig"' + (hoursMode ? '' : ' data-count="' + tot.revenue + '"') + '>' + (hoursMode ? hoursLabel(tot.booked_hours) : rupees(tot.revenue)) + '</b>'
            + seg('mode', [['money', '₹'], ['hours', 'Hours']], hoursMode ? 'hours' : 'money') + '</div>'
            + '<p class="hs-note">' + note + '</p>'
            + '<div class="hs-days' + (days.some(function (d) { return val(d) > 0 || lst(d) > 0; }) ? '' : ' is-empty') + '">' + bars + '</div>'
            + '<p class="hs-key"><i></i>' + (w.next ? 'That week' : 'This week') + '<u></u>' + (w.next ? 'Week before' : 'Last week') + '</p>' + line);
    }

    /* ---- Busy hours --------------------------------------------------------- */

    /** One day at a time, one bar an hour, all against the week's fullest hour. */
    function busyCard(heat) {
        var s = home.state;
        var rows = heat.rows || [];
        var today = (new Date().getDay() + 6) % 7;
        var day = s.busyDay == null ? today : s.busyDay;
        var row = rows[day] || { label: '', fill: [] };
        var name = function (i) { return LONG_DAY[rows[i].label] || rows[i].label; };
        var pct = function (f) { return Math.round(f * 100) + '%'; };
        var first = -1, last = -1, week = null;
        rows.forEach(function (r, ri) {
            (r.fill || []).forEach(function (f, h) {
                if (f == null) return;
                if (first < 0 || h < first) first = h;
                if (h > last) last = h;
                if (!week || f > week.f) week = { day: ri, h: h, f: f };
            });
        });
        if (first < 0) return '';
        var peak = -1;
        row.fill.forEach(function (f, h) { if (f > 0 && (peak < 0 || f > row.fill[peak])) peak = h; });
        var pick = s.heatPick != null && row.fill[s.heatPick] != null ? s.heatPick : peak;
        var over = 'over the last ' + heat.weeks + ' weeks';
        var say = s.heatPick != null && pick >= 0 ? name(day) + ' ' + heat.hours[pick] + ' is ' + pct(row.fill[pick]) + ' full'
            : peak >= 0 ? name(day) + 's are busiest at ' + heat.hours[peak] : name(day) + 's are still open';
        var note = s.heatPick != null && pick >= 0 ? 'Usually, ' + over : peak >= 0 ? pct(row.fill[peak]) + ' full then, ' + over : 'No bookings on ' + name(day) + 's ' + over;

        var html = '<b class="hs-say">' + esc(say) + '</b><p class="hs-note">' + esc(note) + '</p>'
            + '<div class="hs-weekdays">' + rows.map(function (r, i) {
                return '<button type="button" data-busy="' + i + '" class="' + (i === day ? 'is-on' : '') + (i === today ? ' is-today' : '') + '" aria-pressed="' + (i === day) + '" aria-label="' + esc(name(i)) + '">' + esc(String(r.label).slice(0, 3)) + '</button>';
            }).join('') + '</div><div class="hs-hours">';
        var every = last - first > 11 ? 4 : 3;
        for (var h = first; h <= last; h++) {
            var f = row.fill[h];
            var mark = (h - first) % every === 0 && last - h >= 1 ? '<small' + (last - h === 1 ? ' class="is-end"' : '') + '>' + esc(heat.hours[h]) + '</small>' : '';
            html += f == null ? '<span>' + mark + '</span>'
                : '<button type="button" data-heat="' + h + '" class="' + (h === pick ? 'is-pick' : '') + '" aria-label="' + esc(name(day) + ' ' + heat.hours[h] + ', ' + pct(f) + ' full') + '"><u><i style="height:' + (week.f > 0 ? Math.max(3, f / week.f * 100) : 3).toFixed(1) + '%"></i></u>' + mark + '</button>';
        }
        html += '</div>';

        var facts = [];
        if (week.f > 0) facts.push('<div class="hs-row"><span><b>' + esc(name(week.day) + ' ' + heat.hours[week.h]) + '</b><small>Busiest hour of the week</small></span><span><b>' + pct(week.f) + ' full</b></span></div>');
        if (heat.ready) (heat.quiet || []).forEach(function (q) {
            facts.push('<div class="hs-row"><span><b>' + esc(q.days + ', ' + q.hours) + '</b><small>Mostly empty, ' + q.fill + '% full</small></span>'
                + (can('pricing') && u.pricing ? '<a href="' + esc(u.pricing) + '">Lower price' + mat('chevron') + '</a>' : '') + '</div>');
        });
        return section('ha-heat', 'Busy hours', '', html + (facts.length ? '<div class="hs-list">' + facts.join('') + '</div>' : ''));
    }

    /* ---- Where bookings come from ------------------------------------------- */

    function channelCard(ins) {
        var s = home.state;
        var current = !ins.week.next;
        var todayMode = current && !!s.chToday;
        var ch = ins.channels || {};
        var split = (todayMode ? ch.today : ch.week) || {};
        var parts = [['Walk-in', split.walk_in, 'is-desk'], ['Haraan app', split.app, 'is-app'], ['WhatsApp', split.whatsapp, 'is-app']].map(function (p) {
            return { name: p[0], amount: (p[1] || {}).amount || 0, count: (p[1] || {}).count || 0, tone: p[2] };
        }).filter(function (p) { return p.count > 0 || p.amount > 0; }).sort(function (a, b) { return b.amount - a.amount; });
        var total = parts.reduce(function (t, p) { return t + p.amount; }, 0);
        var top = parts.length ? parts[0].amount || 1 : 1;
        var lead = parts[0];
        var say = !lead ? 'No bookings yet' : total <= 0 ? plural(lead.count, 'booking')
            : (parts.length === 1 ? 'All ' + (lead.name === 'Walk-in' ? 'walk-ins' : lead.name)
                : (lead.name === 'Walk-in' ? 'Walk-ins' : lead.name) + ' ' + Math.round(lead.amount / total * 100) + '%');
        var bars = !lead ? '' : '<div class="hs-bars">' + parts.map(function (p) {
            return '<div class="' + p.tone + '"><span><b>' + p.name + '</b><small>' + plural(p.count, 'booking') + '</small><b>' + rupees(p.amount) + '</b></span><i style="width:' + Math.max(2, p.amount / top * 100).toFixed(1) + '%"></i></div>';
        }).join('') + '</div>';
        return section('ha-ch', 'Where bookings come from', '', '<div class="hs-lead"><b class="hs-say">' + say + '</b>'
            + (current ? seg('ch', [['today', 'Today'], ['week', 'Week']], todayMode ? 'today' : 'week') : '') + '</div>' + bars + haraanRow(ins.haraan || {}));
    }

    function haraanRow(hb) {
        var all = hb.all_time || { count: 0, amount: 0 }, tm = hb.this_month || { amount: 0 };
        return '<div class="hs-list"><div class="hs-row">' + (!all.count
            ? '<span><b>Your first online booking is next</b><small>Share your link so players can find you</small></span>'
            : '<span><b>Haraan has brought you</b><small>' + plural(all.count, 'booking') + (hb.players > 0 ? ' from ' + plural(hb.players, 'player') : '') + '</small></span>'
                + '<span><b>' + rupees(all.amount) + '</b>' + (tm.amount > 0 ? '<small>' + rupees(tm.amount) + ' this month</small>' : '') + '</span>') + '</div></div>';
    }

    /* ---- Customers: how many came back --------------------------------------- */

    function customersCard(c, monthly) {
        var p = (monthly ? c.month : c.week) || {};
        var fresh = p.new || 0, back = p.returning || 0;
        var total = fresh + back;
        var last = p.last || { new: 0, returning: 0 };
        var lastLbl = monthly ? 'last month' : 'last week';
        var span = String(p.label || (monthly ? 'This month' : 'This week')).toLowerCase();
        var say = total === 0 ? 'Nobody yet' : back === 0 ? 'All new' : fresh === 0 ? 'All came back' : Math.round(back / total * 100) + '% came back';
        var share = total === 0 ? '' : '<div class="hs-split">' + (back ? '<i class="is-back" style="flex:' + back + '"></i>' : '') + (fresh ? '<i class="is-new" style="flex:' + fresh + '"></i>' : '') + '</div>';
        function col(label, tone, n, before) {
            return '<span><small><i class="' + tone + '"></i>' + label + '</small><b>' + n + '</b><small>' + (before || 0) + ' ' + lastLbl + '</small></span>';
        }
        return section('ha-cust', 'Your customers', u.customers ? '<a href="' + esc(u.customers) + '">See all' + mat('chevron') + '</a>' : '',
            '<div class="hs-lead"><b class="hs-say">' + say + '</b>' + seg('cust', [['week', 'Week'], ['month', 'Month']], monthly ? 'month' : 'week') + '</div>'
            + '<p class="hs-note">' + (total === 1 ? '1 person' : total + ' people') + ' ' + esc(span) + '</p>' + share
            + '<div class="hs-ways' + (share ? '' : ' is-alone') + '">' + col('Came back', 'is-back', back, last.returning) + col('First time', 'is-new', fresh, last.new) + '</div>');
    }

    /* ---- Since the first game ------------------------------------------------ */

    function growthCard(g, m) {
        var s = home.state;
        m = m || (home.insights && home.insights.milestones);
        var bookingsMode = !!s.growthBookings;
        var values = [0].concat(g.points.map(function (p) { return bookingsMode ? p.bookings : p.revenue; }));
        var top = Math.max.apply(null, values) || 1;
        var W = 320, H = 130, pad = 6;
        var pts = values.map(function (v, i) { return [W * i / (values.length - 1), pad + (H - pad) * (1 - v / top)]; });
        var line = pts.map(function (p, i) { return (i ? 'L' : 'M') + p[0].toFixed(1) + ' ' + p[1].toFixed(1); }).join(' ');
        var end = pts[pts.length - 1];
        s.growthPts = pts;

        // What the newest month or week added on its own.
        var n = values.length, added = values[n - 1] - values[n - 2], newestPt = g.points[g.points.length - 1];
        var fact = (bookingsMode ? plural(added, 'booking') : rupees(added)) + ' of this ' + (g.unit === 'month' ? 'in ' : 'since ') + newestPt.label;

        var goal = '';
        if (m) {
            var newest = (m.reached || []).reduce(function (x, r) { return Math.max(x, r.count); }, 0);
            var key = 'ha-milestone:' + (cfg.branch || 'all');
            var seen = parseInt(store(key) || '-1', 10);
            store(key, String(newest));
            var hit = seen >= 0 && seen < newest ? (m.reached || []).filter(function (r) { return r.count === newest; })[0] : null;
            if (m.next) goal = '<div class="hs-goal"><span><b>' + (hit ? esc(hit.label) + ' reached' : plural(m.total, 'booking')) + '</b><small>' + m.next.remaining + ' more to reach ' + m.next.count + '</small></span>'
                + '<div><i style="width:' + Math.max(3, Math.min(100, m.total / m.next.count * 100)).toFixed(1) + '%"></i></div></div>';
        }
        return section('ha-growth', (bookingsMode ? 'Bookings' : 'Earned') + (g.since ? ' since ' + g.since : ' so far'), '',
            '<div class="hs-lead"><b class="hs-fig">' + (bookingsMode ? plural(g.bookings, 'booking') : rupees(g.revenue)) + '</b>'
            + seg('growth', [['money', '₹'], ['bookings', 'Bookings']], bookingsMode ? 'bookings' : 'money') + '</div>'
            + '<p class="hs-note hs-gr-read">' + esc(fact) + '</p>'
            + '<div class="hs-gr"><svg viewBox="0 0 ' + W + ' ' + H + '" preserveAspectRatio="none" aria-hidden="true">'
            + '<path d="' + line + ' L' + W + ' ' + H + ' L0 ' + H + ' Z" fill="#E4ECFE"/>'
            + '<path d="' + line + '" fill="none" stroke="#1550F0" stroke-width="3" stroke-linecap="round" stroke-linejoin="round" vector-effect="non-scaling-stroke"/>'
            + '<line class="hs-gr-cursor" x1="0" x2="0" y1="0" y2="' + H + '" stroke="#0B1220" vector-effect="non-scaling-stroke" visibility="hidden"/></svg>'
            + '<i style="left:' + (end[0] / W * 100) + '%;top:' + (end[1] / H * 100) + '%"></i><i class="hs-gr-pick" hidden></i></div>'
            + '<div class="hs-gr-axis"><small>Start</small>' + (g.points.length <= 6 ? g.points.map(function (p) { return '<small>' + esc(p.label) + '</small>'; }).join('') : '<small>Now</small>') + '</div>' + goal);
    }

    function seg(name, options, on) {
        return '<span class="ha-seg" data-seg="' + name + '"><i class="ha-seg-thumb" aria-hidden="true"></i>' + options.map(function (o) {
            return '<button type="button" data-v="' + o[0] + '" class="' + (String(o[0]) === String(on) ? 'is-on' : '') + '">' + esc(o[1]) + '</button>';
        }).join('') + '</span>';
    }

    /* ---- Through Haraan ----------------------------------------------------- */

    /* ---- Your customers ----------------------------------------------------- */

    /* ---- Where bookings come from ------------------------------------------- */

    /* ---- in-place card swaps (a toggle redraws its own card, not the page) ---- */

    /** Each segmented control's dark thumb sits under its selected option. */
    function placeSegs(root) {
        root.querySelectorAll('.ha-seg').forEach(function (sg) {
            var on = sg.querySelector('button.is-on'), t = sg.querySelector('.ha-seg-thumb');
            if (!on || !t) return;
            t.style.left = on.offsetLeft + 'px';
            t.style.width = on.offsetWidth + 'px';
        });
    }

    function swapCard(sel, html) {
        var host = homeHost();
        var old = host && host.querySelector(sel);
        if (!old || !html) { renderHome(); return; }
        var thumbs = Array.prototype.map.call(old.querySelectorAll('.ha-seg'), function (sg) {
            var t = sg.querySelector('.ha-seg-thumb');
            return t ? { name: sg.getAttribute('data-seg'), left: t.offsetLeft, width: t.offsetWidth } : null;
        }).filter(Boolean);
        var el = h(html);
        if (old.getAttribute('style')) el.setAttribute('style', old.getAttribute('style'));
        el.classList.add('is-swapped');
        old.parentNode.replaceChild(el, old);
        placeSegs(el);
        // A redrawn chart needs its gestures again.
        if (sel === '.ha-growth') wireGrowth(host);
        if (sel === '.ha-week') wireWeekSwipe(host);
        // The thumb is played back from where it stood, so it slides rather than jumps.
        thumbs.forEach(function (o) {
            var t = el.querySelector('.ha-seg[data-seg="' + o.name + '"] .ha-seg-thumb');
            if (!t) return;
            var left = t.style.left, width = t.style.width;
            t.style.transition = 'none';
            t.style.left = o.left + 'px';
            t.style.width = o.width + 'px';
            void t.offsetWidth;
            t.style.transition = '';
            t.style.left = left;
            t.style.width = width;
        });
        countUps(el);
    }

    /* ---- interactions ------------------------------------------------------ */

    function share(text, whatsapp) {
        if (!text) return;
        if (whatsapp && /iPhone|iPad|Android/.test(navigator.userAgent)) {
            location.href = 'https://wa.me/?text=' + encodeURIComponent(text);
            return;
        }
        if (navigator.share) { navigator.share({ text: text }).catch(function () {}); return; }
        window.open('https://wa.me/?text=' + encodeURIComponent(text), '_blank', 'noopener');
    }

    function wireHome(host) {
        host.onclick = function (e) {
            var t = e.target;
            var b;
            if ((b = t.closest('[data-share]'))) { share(b.getAttribute('data-share'), b.hasAttribute('data-wa')); return; }
            if ((b = t.closest('[data-locked]'))) {
                var note = host.querySelector('.ha-doors-note');
                note.querySelector('span').textContent = b.getAttribute('data-locked');
                note.hidden = false;
                b.classList.remove('is-shake'); void b.offsetWidth; b.classList.add('is-shake');
                clearTimeout(home.noteTimer);
                home.noteTimer = setTimeout(function () { note.hidden = true; }, 2600);
                return;
            }
            if ((b = t.closest('[data-hour]'))) { hourTap(+b.getAttribute('data-hour')); return; }
            if ((b = t.closest('.ha-seg button'))) {
                var name = b.parentNode.getAttribute('data-seg');
                var v = b.getAttribute('data-v');
                if (b.classList.contains('is-on')) return;
                haptic('tick');
                var ins = home.insights;
                // Only the toggled card redraws: the page stays put and its thumb slides.
                if (name === 'cust') { home.state.custMonthly = v === 'month'; swapCard('.ha-cust', ins && ins.customers ? customersCard(ins.customers, home.state.custMonthly) : null); }
                if (name === 'mode') { home.state.hoursMode = v === 'hours'; swapCard('.ha-week', ins ? weekCard(ins) : null); }
                if (name === 'ch') { home.state.chToday = v === 'today'; swapCard('.ha-ch', ins ? channelCard(ins) : null); }
                if (name === 'growth') { home.state.growthBookings = v === 'bookings'; swapCard('.ha-growth', ins && ins.growth ? growthCard(ins.growth) : null); }
                return;
            }
            if ((b = t.closest('[data-day]'))) {
                home.state.selDay = +b.getAttribute('data-day');
                haptic('tick');
                swapCard('.ha-week', home.insights ? weekCard(home.insights) : null);
                return;
            }
            if ((b = t.closest('[data-week]'))) {
                var week = b.getAttribute('data-week');
                if (!week || home.state.weekLoading) return;
                home.state.weekLoading = true;
                renderHome();
                api('insights', { week: week }).then(function (r) { home.insights = r.data || r; }).catch(function () {}).finally(function () {
                    home.state.weekLoading = false;
                    renderHome();
                });
                return;
            }
            if ((b = t.closest('[data-heat]'))) {
                var hr = +b.getAttribute('data-heat');
                home.state.heatPick = home.state.heatPick === hr ? null : hr;
                haptic('tick');
                swapCard('.ha-heat', home.insights ? busyCard(home.insights.heatmap) : null);
                return;
            }
            if ((b = t.closest('[data-busy]'))) {
                home.state.busyDay = +b.getAttribute('data-busy');
                home.state.heatPick = null;
                haptic('tick');
                swapCard('.ha-heat', home.insights ? busyCard(home.insights.heatmap) : null);
            }
        };
        wireGrowth(host);
        wireWeekSwipe(host);
    }

    function wireGrowth(host) {
        var chart = host.querySelector('.hs-gr');
        var g = home.insights && home.insights.growth;
        if (!chart || !g) return;
        var read = host.querySelector('.hs-gr-read');
        var cursor = chart.querySelector('.hs-gr-cursor');
        var pickDot = chart.querySelector('.hs-gr-pick');
        var pts = home.state.growthPts;
        function at(clientX) {
            var r = chart.getBoundingClientRect();
            var i = Math.round(((clientX - r.left) / r.width) * (pts.length - 1));
            i = Math.max(0, Math.min(pts.length - 1, i));
            var p = pts[i];
            cursor.setAttribute('x1', p[0]); cursor.setAttribute('x2', p[0]); cursor.setAttribute('visibility', 'visible');
            pickDot.hidden = false;
            pickDot.style.left = (p[0] / 320 * 100) + '%';
            pickDot.style.top = (p[1] / 130 * 100) + '%';
            var pt = g.points[i - 1];
            read.classList.add('is-on');
            read.textContent = pt ? (g.unit === 'month' ? 'By end of ' : 'By week of ') + pt.label + ' · ' + rupees(pt.revenue) + ' · ' + plural(pt.bookings, 'booking') : 'Before your first game';
        }
        var dragging = false;
        chart.addEventListener('pointerdown', function (e) { dragging = true; at(e.clientX); });
        chart.addEventListener('pointermove', function (e) { if (dragging || e.pointerType === 'mouse') at(e.clientX); });
        window.addEventListener('pointerup', function () { dragging = false; });
    }

    function wireWeekSwipe(host) {
        var bars = host.querySelector('.hs-days');
        if (!bars) return;
        var x0 = null;
        bars.addEventListener('touchstart', function (e) { x0 = e.touches[0].clientX; }, { passive: true });
        bars.addEventListener('touchend', function (e) {
            if (x0 == null) return;
            var dx = e.changedTouches[0].clientX - x0;
            x0 = null;
            if (Math.abs(dx) < 60) return;
            var w = home.insights.week;
            var target = dx < 0 ? w.next : w.prev;
            var btn = target && host.querySelector('[data-week="' + target + '"]');
            if (btn) btn.click();
        });
    }

    /** Numbers count up from where they last stood, like rememberMoneyMotion. */
    function countUps(host) {
        host.querySelectorAll('[data-count]').forEach(function (el) {
            var to = parseFloat(el.getAttribute('data-count'));
            if (!isFinite(to) || to <= 0) return;
            var key = 'ha-mm:' + el.closest('[class]').className.split(' ')[0] + ':' + (cfg.branch || 'all');
            var from = parseFloat(store(key) || '0');
            store(key, String(to));
            // First sight shows the figure itself: money never reads ₹0 on its way up.
            if (!(from > 0) || from === to || window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
            var t0 = null;
            function step(t) {
                if (!t0) t0 = t;
                var k = Math.min(1, (t - t0) / 900);
                var e = 1 - Math.pow(1 - k, 3);
                el.textContent = rupees(from + (to - from) * e);
                if (k < 1 && !el.__landed) requestAnimationFrame(step);
            }
            requestAnimationFrame(step);
            // Frames can stall (a throttled or backgrounded page): the real figure always lands.
            setTimeout(function () { el.__landed = true; el.textContent = rupees(to); }, 1000);
        });
    }

    /* ---- the counter sheet (a booked block tapped) -------------------------- */

    function closeSheet() {
        var s = document.getElementById('ha-sheet');
        if (s) { s.classList.remove('is-open'); setTimeout(function () { if (s.parentNode) s.parentNode.removeChild(s); }, 220); }
    }

    function cellTap(rc) {
        var p = rc.split(':').map(Number);
        var hour = (home.state.gridHours || [])[p[1]];
        if (!hour) return;
        var bk = hour.bookings[p[0]];
        var court = (home.state.gridCourts[p[0]] || {}).name || null;
        haptic('tick');
        if (hour.cells[p[0]] !== 'booked' || !bk) {
            // The desk opens the walk-in sheet on this court and hour.
            try { sessionStorage.setItem('haDeskOpen', JSON.stringify({ date: home.state.gridDate || ymd(new Date()), time: hour.time, court: court })); } catch (e) { /* none */ }
            go(urlOf('sales'));
            return;
        }
        var digits = String(bk.phone || '').replace(/\D/g, '');
        var local = digits.length > 10 ? digits.slice(-10) : digits;
        var pretty = local.length === 10 ? '+91 ' + local.slice(0, 5) + ' ' + local.slice(5) : (bk.phone || '');
        var owed = Math.max(0, bk.amount - bk.paid);
        var sheet = h('<div id="ha-sheet" class="ha-bsheet"><div class="ha-scrim" data-x></div><div class="ha-bsheet-in" role="dialog" aria-label="Booking">'
            + '<i class="ha-grab"></i><h3>' + esc(bk.customer) + '</h3><p class="ha-muted">' + esc([court, hour.time, bk.walkIn ? 'Walk-in' : 'Online'].filter(Boolean).join(' · ')) + '</p>'
            + '<div class="ha-bs-money"><span><b>' + rupees(bk.amount) + '</b><small class="' + (owed > 0 ? 'is-due' : 'is-in') + '">'
            + (owed <= 0 ? 'Paid in full' : bk.paid > 0 ? rupees(bk.paid) + ' paid · ' + rupees(owed) + ' to collect' : 'Not paid yet') + '</small></span>'
            + (pretty ? '<em>' + esc(pretty) + '</em>' : '') + '</div>'
            + (local.length === 10 ? '<div class="ha-bs-acts"><a class="ha-cta" href="tel:+91' + local + '">' + mat('phone') + 'Call</a><a class="ha-ghost" href="https://wa.me/91' + local + '" target="_blank" rel="noopener">WhatsApp</a></div>' : '')
            + '<a class="ha-bs-link" href="' + esc(urlOf('sales')) + '">Open in Bookings</a></div></div>');
        document.body.appendChild(sheet);
        requestAnimationFrame(function () { sheet.classList.add('is-open'); });
        sheet.addEventListener('click', function (e) { if (e.target.closest('[data-x]') || e.target.closest('.ha-bs-link')) closeSheet(); });
    }

    /* ---- compact bar ------------------------------------------------------- */

    /* The phone's status bar wears the header's colour: blue over the day, white elsewhere. */
    var tint = document.querySelector('meta[name="theme-color"]');
    function paintTint() {
        var c = root.classList.contains('ha-home-on') && !root.classList.contains('ha-collapsed') ? '#1550F0' : '#ffffff';
        if (tint && tint.content !== c) tint.content = c;
        paintStrip(c);
    }

    /*
     * An iPhone Home Screen app ignores theme-color. It copies the colour of the fixed bar it
     * finds 4px below the top of the page, and looks again only when such a bar appears or
     * goes, not when one changes colour. So a thin bar in the header's own colour is put in
     * afresh whenever the colour changes or the splash or drawer uncovers the top, and once
     * more after the screen change has settled. It must stay a plain colour, over 10px tall.
     */
    var STRIP = navigator.standalone === true;
    var strip = null, stripKey = '', stripTimer = 0;
    function putStrip(c) {
        if (strip) strip.remove();
        strip = c ? h('<div class="ha-strip" aria-hidden="true"></div>') : null;
        if (!strip) return;
        strip.style.backgroundColor = c;
        document.documentElement.appendChild(strip);
    }
    function paintStrip(c) {
        if (!STRIP) return;
        // The scanner's camera fills the screen: no bar over it.
        if (!root.classList.contains('ha-app') || root.classList.contains('ha-full')) c = '';
        var key = c + root.classList.contains('ha-splash-on') + root.classList.contains('ha-drawer-open');
        if (key === stripKey) return;
        stripKey = key;
        putStrip(c);
        clearTimeout(stripTimer);
        stripTimer = setTimeout(function () { putStrip(c); }, 700);
    }
    new MutationObserver(paintTint).observe(root, { attributes: true, attributeFilter: ['class'] });

    function renderCompact() {
        var bar = document.getElementById('ha-compact');
        if (!bar) {
            bar = h('<div id="ha-compact" class="ha-compact ha-glassbar"></div>');
            document.body.appendChild(bar);
        }
        bar.innerHTML = headerHtml();
    }

    window.addEventListener('scroll', function () {
        if (!root.classList.contains('ha-home-on')) return;
        var top = document.querySelector('#ha-home > .ha-top');
        root.classList.toggle('ha-collapsed', window.scrollY > (top ? top.offsetHeight - 70 : 8));
    }, { passive: true });

    /* ============================================================== screens === */

    /**
     * The other tabs (Venues, Payments, Matches, Scan) live in app-screens.js and register
     * here. A tab's screen draws over its console page on a phone, the way Home does.
     */
    var screens = {};
    var active = null; // { key, path, screen }

    function sheet(html, cls) {
        var s = h('<div class="ha-bsheet ' + (cls || '') + '"><div class="ha-scrim" data-x></div><div class="ha-bsheet-in" role="dialog"><i class="ha-grab"></i>' + html + '</div></div>');
        document.body.appendChild(s);
        requestAnimationFrame(function () { s.classList.add('is-open'); });
        s.close = function () {
            s.classList.remove('is-open');
            setTimeout(function () { if (s.parentNode) s.parentNode.removeChild(s); if (s.onclose) s.onclose(); }, 220);
        };
        s.addEventListener('click', function (e) { if (e.target.closest('[data-x]')) s.close(); });
        return s;
    }

    function toast(text) {
        var t = h('<div class="ha-toast" role="status"></div>');
        t.textContent = text;
        document.body.appendChild(t);
        requestAnimationFrame(function () { t.classList.add('is-in'); });
        setTimeout(function () { t.classList.remove('is-in'); setTimeout(function () { t.remove(); }, 250); }, 2400);
    }

    function loadScript(src) {
        return new Promise(function (resolve, reject) {
            var s = document.querySelector('script[src="' + src + '"]');
            if (s && s.dataset.ready) return resolve();
            if (!s) { s = document.createElement('script'); s.src = src; s.async = true; document.head.appendChild(s); }
            s.addEventListener('load', function () { s.dataset.ready = '1'; resolve(); });
            s.addEventListener('error', reject);
        });
    }

    /** The white header a drawer tool carries in the app: back, title, optional actions. */
    function toolHeader(title, actions) {
        return '<header class="ha-toolbar"><button type="button" class="ha-ibtn" data-back aria-label="Back"><svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z"/></svg></button>'
            + '<b>' + esc(title) + '</b><span class="ha-grow"></span>' + (actions || '') + '</header>';
    }

    document.addEventListener('click', function (e) {
        if (!e.target.closest('.ha-toolbar [data-back]')) return;
        e.preventDefault();
        back();
    });

    window.HaApp = {
        cfg: cfg, u: u, api: api, apiSend: apiSend, soft: soft, esc: esc, inr: inr, rupees: rupees, hrs: hrs,
        plural: plural, initials: initials, slotStart: slotStart, clock: clock, shortTime: shortTime,
        minutesNow: minutesNow, ymd: ymd, store: store, h: h, glyph: glyph, mat: mat, MAT: MAT, DRAWER: DRAWER,
        can: can, isDesk: isDesk, lane: lane, courtsLane: courtsLane, urlOf: urlOf, go: go, share: share,
        sheet: sheet, toast: toast, loadScript: loadScript, months: MONTHS, toolHeader: toolHeader, payToken: payToken,
        haptic: haptic, court: COURT, back: back,
        token: function () { return token; }, refresh: refreshToken,
        register: function (key, screen) { screens[key] = screen; },
    };

    function leaveScreen() {
        if (!active) return;
        try { if (active.screen.leave) active.screen.leave(); } catch (e) { /* screen gone */ }
        active = null;
        root.classList.remove('ha-screen-on', 'ha-full', 'ha-tool');
    }

    function screenHost() {
        var host = document.getElementById('ha-screen');
        if (SPA && host && !active) { host.remove(); host = null; }
        if (!host) {
            var main = document.querySelector('.fi-main') || document.querySelector('main');
            if (!main) return null;
            host = h('<div id="ha-screen" class="ha-screen"></div>');
            main.insertBefore(host, main.firstChild);
        }
        return host;
    }

    /** The tab whose own page this is — exactly, so a venue's edit page keeps the console. */
    function screenKey() {
        var here = location.pathname.replace(/\/+$/, '');
        var keys = Object.keys(screens);
        for (var i = 0; i < keys.length; i++) {
            var url = urlOf(keys[i]);
            if (url && path(url) === here) return keys[i];
        }
        return null;
    }

    function mountScreen() {
        var key = screenKey();
        var here = location.pathname;
        if (active && (active.key !== key || active.path !== here || !document.getElementById('ha-screen'))) leaveScreen();
        if (!key) return false;
        var screen = screens[key];
        root.classList.add('ha-screen-on');
        root.classList.toggle('ha-full', !!screen.full);
        root.classList.toggle('ha-tool', !!screen.tool);
        var host = screenHost();
        if (!host) return false;
        if (!active) {
            active = { key: key, path: here, screen: screen };
            screen.enter(host);
        }
        return true;
    }

    /* ================================================================ mount === */

    function mount() {
        if (!PHONE.matches) {
            leaveScreen();
            root.classList.remove('ha-app', 'ha-home-on');
            var wide = document.querySelector('.fi-main');
            if (wide) { wide.style.removeProperty('padding'); wide.style.removeProperty('max-width'); }
            return;
        }
        root.classList.add('ha-app');
        var onHome = isHome();
        root.classList.toggle('ha-home-on', onHome);
        var onScreen = !onHome && mountScreen();
        if (!onScreen) leaveScreen();
        // Home and the tab screens run edge to edge like the app. The theme pads .fi-main
        // with a layered !important rule, which no stylesheet can outrank — only the
        // element's own style.
        var main = document.querySelector('.fi-main');
        if (main) {
            if (onHome || onScreen) { main.style.setProperty('padding', '0', 'important'); main.style.setProperty('max-width', 'none', 'important'); }
            else { main.style.removeProperty('padding'); main.style.removeProperty('max-width'); }
        }
        renderNav();
        renderAppBar();
        renderDrawer();
        if (!venuesCache) {
            soft(api('venues', { branch: false })).then(function (r) {
                if (!r) return;
                venuesCache = r.data || r;
                renderAppBar();
                if (root.classList.contains('ha-home-on')) renderCompact();
            });
        }
        if (onHome) {
            renderCompact();
            // The fast app draws what it already has (in memory, or remembered from the
            // last visit) straight away; the load below then brings it up to date.
            if (home.data && (SPA || document.getElementById('ha-home'))) { homeHost(); renderHome(); }
            loadHome(!!home.data);
        } else {
            // Any other page is drawn as soon as it mounts; Home waits for its data.
            document.dispatchEvent(new Event('ha:ready'));
        }
    }

    function start() {
        if (SPA) {
            recallHome();
            try { history.replaceState(Object.assign({ ha: 1, d: 0, y: 0 }, history.state), ''); } catch (e) { /* none */ }
        }
        loadContext().then(function () { mount(); });
        mount();
        // Home keeps itself fresh while it's on screen, the way the app's poll does.
        setInterval(function () {
            if (document.visibilityState === 'visible' && root.classList.contains('ha-home-on')) loadHome(true);
        }, 60000);
        document.addEventListener('visibilitychange', function () {
            if (document.visibilityState === 'visible' && root.classList.contains('ha-home-on')) loadHome(true);
        });
        if ('serviceWorker' in navigator) {
            navigator.serviceWorker.addEventListener('message', function (e) {
                if (e.data && e.data.source === 'hrn-push' && root.classList.contains('ha-home-on')) loadHome(true);
            });
        }
        if (PHONE.addEventListener) PHONE.addEventListener('change', mount);
        window.addEventListener('resize', function () {
            var cap = document.querySelector('#ha-nav .ha-nav-cap');
            if (cap) { cap.removeAttribute('data-on'); selectTab(cap, currentTab(), false); }
        });
    }

    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
    else start();

    // Filament's SPA navigation swaps <body>: put the shell back on every page.
    document.addEventListener('livewire:navigated', function () { closeDrawer(); mount(); });
    // Leaving the page (or SPA-navigating away) stops whatever the screen holds open — the camera.
    document.addEventListener('livewire:navigate', leaveScreen);
    window.addEventListener('pagehide', leaveScreen);
})();
