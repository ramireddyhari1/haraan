// Events and Pulse screens for trio.html, redrawn from the app's Compose layouts:
// EventListCard (poster 0.9, date, title, venue, price), TicketPassScreen ("Your pass",
// ENTRY PASS band, QR), VenueListCard, and the booking sheet (BookSheetHead, date strip,
// CourtCard, DayPartControl, SlotTileCard, TicketStub, Checkout key).
// Each draws in an SW x SH box at the origin; lt = seconds into its chapter.

function srng(seed) { let s = seed >>> 0; return () => { s = (s * 1664525 + 1013904223) >>> 0; return s / 4294967296; }; }
const BK = { blue: '#2563EB', tint: '#F5F8FF', ink: '#0F172A', ink2: '#334155', muted: '#64748B', faint: '#94A3B8', line: '#E2E8F0', page: '#F4F7FB', chip: '#F1F5F9', amber: '#B45309' };

function pinGlyph(x, y, s, col) {
  ctx.save(); ctx.translate(x, y); ctx.scale(s, s); ctx.fillStyle = col;
  ctx.beginPath(); ctx.arc(0, -8, 9, Math.PI, 0); ctx.lineTo(0, 10); ctx.closePath(); ctx.fill();
  ctx.fillStyle = '#fff'; ctx.beginPath(); ctx.arc(0, -8, 3.4, 0, 7); ctx.fill(); ctx.restore();
}
function starGlyph(x, y, r, col) {
  ctx.save(); ctx.fillStyle = col; ctx.beginPath();
  for (let i = 0; i < 10; i++) { const a = -Math.PI / 2 + i * Math.PI / 5, rad = i % 2 ? r * .45 : r; ctx.lineTo(x + Math.cos(a) * rad, y + Math.sin(a) * rad); }
  ctx.fill(); ctx.restore();
}
function boltGlyph(x, y, s, col) {
  ctx.save(); ctx.translate(x, y); ctx.scale(s, s); ctx.fillStyle = col; ctx.beginPath();
  ctx.moveTo(2, -10); ctx.lineTo(-6, 2); ctx.lineTo(0, 2); ctx.lineTo(-2, 10); ctx.lineTo(6, -2); ctx.lineTo(0, -2); ctx.closePath(); ctx.fill(); ctx.restore();
}
// CourtDrawing: outline, halfway line, centre circle, two creases.
function courtGlyph(x, y, w, h, col, lw = 3) {
  ctx.save(); ctx.strokeStyle = col; ctx.lineWidth = lw; ctx.lineCap = 'round';
  rr(x, y, w, h, 5); ctx.stroke();
  ctx.beginPath(); ctx.moveTo(x, y + h / 2); ctx.lineTo(x + w, y + h / 2); ctx.stroke();
  ctx.beginPath(); ctx.arc(x + w / 2, y + h / 2, w * .2, 0, 7); ctx.stroke();
  ctx.globalAlpha *= .6; ctx.beginPath();
  ctx.moveTo(x + w * .3, y + h * .16); ctx.lineTo(x + w * .7, y + h * .16); ctx.moveTo(x + w * .3, y + h * .84); ctx.lineTo(x + w * .7, y + h * .84); ctx.stroke();
  ctx.restore();
}

// ---------------------------------------------------------------- posters --
// Drawn poster art (no photos): each event gets its own little scene.
const EVENTS = [
  { date: 'SAT, 8 NOV', title: 'Neon Nights Live', venue: 'Lakeside Arena', price: '₹799', fast: true },
  { date: 'FRI, 7 NOV', title: 'Stand-up Night', venue: 'The Comedy Loft', price: '₹399' },
  { date: 'SUN, 9 NOV', title: 'Monsoon Indie Fest', venue: 'Courtyard Stage', price: '₹599' },
  { date: 'SUN, 16 NOV', title: 'Match Night Screening', venue: 'Prism Lounge', price: '₹299' },
];
function poster(x, y, w, h, kind, t) {
  ctx.save(); rr(x, y, w, h, 22); ctx.clip();
  const g = ctx.createLinearGradient(x, y, x + w * .4, y + h);
  const cols = [['#2E1065', '#DB2777'], ['#F59E0B', '#9A3412'], ['#0F766E', '#082F49'], ['#166534', '#052E16']][kind];
  g.addColorStop(0, cols[0]); g.addColorStop(1, cols[1]); ctx.fillStyle = g; ctx.fillRect(x, y, w, h);
  const cx = x + w / 2;
  if (kind === 0) {          // stage beams over a crowd of raised hands
    for (let i = 0; i < 5; i++) {
      const a = -Math.PI / 2 + (i - 2) * .32 + Math.sin(t * 1.6 + i) * .12;
      const bg = ctx.createLinearGradient(cx, y + h * .1, cx + Math.cos(a) * h, y + h * .1 - Math.sin(a) * -h);
      bg.addColorStop(0, 'rgba(255,220,255,.55)'); bg.addColorStop(1, 'rgba(255,220,255,0)');
      ctx.fillStyle = bg; ctx.beginPath(); ctx.moveTo(cx, y + h * .08);
      ctx.lineTo(cx + Math.cos(a + .07) * h * 1.2, y + h * .08 - Math.sin(a + .07) * h * 1.2); ctx.lineTo(cx + Math.cos(a - .07) * h * 1.2, y + h * .08 - Math.sin(a - .07) * h * 1.2); ctx.fill();
    }
    ctx.fillStyle = '#12051F';
    for (let i = 0; i < 9; i++) { const hx = x + (i + .5) * w / 9, hy = y + h * .86 + (i % 2) * 10; ctx.beginPath(); ctx.arc(hx, hy, w * .055, 0, 7); ctx.fill(); ctx.fillRect(hx - w * .055, hy, w * .11, h * .2);
      if (i % 3 === 1) { ctx.strokeStyle = '#12051F'; ctx.lineWidth = w * .022; ctx.lineCap = 'round'; ctx.beginPath(); ctx.moveTo(hx + w * .04, hy); ctx.lineTo(hx + w * .07, hy - h * .14 + Math.sin(t * 5 + i) * 6); ctx.stroke(); } }
    text('NEON', x + w * .08, y + h * .2, w * .15, 800, '#fff', 'left', 2); text('NIGHTS', x + w * .08, y + h * .2 + w * .14, w * .15, 800, '#FBCFE8', 'left', 2);
  } else if (kind === 1) {   // a mic under a spotlight
    const sg = ctx.createRadialGradient(cx, y + h * .55, 5, cx, y + h * .55, w * .55); sg.addColorStop(0, 'rgba(255,250,230,.6)'); sg.addColorStop(1, 'rgba(255,250,230,0)');
    ctx.fillStyle = sg; ctx.fillRect(x, y, w, h);
    ctx.strokeStyle = '#1C1008'; ctx.lineWidth = w * .03; ctx.lineCap = 'round'; ctx.beginPath(); ctx.moveTo(cx, y + h * .5); ctx.lineTo(cx, y + h * .92); ctx.moveTo(cx - w * .14, y + h * .92); ctx.lineTo(cx + w * .14, y + h * .92); ctx.stroke();
    ctx.fillStyle = '#1C1008'; rr(cx - w * .07, y + h * .3, w * .14, h * .22, w * .07); ctx.fill();
    ctx.strokeStyle = 'rgba(255,255,255,.35)'; ctx.lineWidth = 2; for (let j = 0; j < 4; j++) { ctx.beginPath(); ctx.moveTo(cx - w * .05, y + h * .34 + j * h * .035); ctx.lineTo(cx + w * .05, y + h * .34 + j * h * .035); ctx.stroke(); }
    text('STAND-UP', x + w * .08, y + h * .17, w * .12, 800, '#1C1008', 'left', 2);
  } else if (kind === 2) {   // rain over rolling waves
    ctx.strokeStyle = 'rgba(153,246,228,.5)'; ctx.lineWidth = 3;
    for (let j = 0; j < 6; j++) { ctx.beginPath(); for (let i = 0; i <= 30; i++) { const xx = x + i / 30 * w, yy = y + h * (.5 + j * .08) + Math.sin(i * .5 + j + t * 2) * 8; i ? ctx.lineTo(xx, yy) : ctx.moveTo(xx, yy); } ctx.stroke(); }
    const r = srng(4); ctx.strokeStyle = 'rgba(255,255,255,.4)'; ctx.lineWidth = 2;
    for (let i = 0; i < 26; i++) { const rx = x + r() * w, ry = y + ((r() * h * .5 + t * 160) % (h * .5)); ctx.beginPath(); ctx.moveTo(rx, ry); ctx.lineTo(rx - 4, ry + 14); ctx.stroke(); }
    text('MONSOON', x + w * .08, y + h * .18, w * .13, 800, '#fff', 'left', 2);
  } else {                   // floodlights and a big screen
    ctx.fillStyle = 'rgba(255,255,255,.9)'; rr(x + w * .18, y + h * .34, w * .64, h * .3, 8); ctx.fill();
    ctx.fillStyle = '#16A34A'; rr(x + w * .21, y + h * .37, w * .58, h * .24, 4); ctx.fill();
    ctx.strokeStyle = 'rgba(255,255,255,.7)'; ctx.lineWidth = 2; ctx.beginPath(); ctx.arc(cx, y + h * .49, w * .07, 0, 7); ctx.moveTo(cx, y + h * .37); ctx.lineTo(cx, y + h * .61); ctx.stroke();
    for (const fx of [x + w * .1, x + w * .9]) { ctx.fillStyle = '#052E16'; ctx.fillRect(fx - 3, y + h * .2, 6, h * .8); const lg = ctx.createRadialGradient(fx, y + h * .2, 2, fx, y + h * .2, w * .3); lg.addColorStop(0, 'rgba(255,255,220,.8)'); lg.addColorStop(1, 'rgba(255,255,220,0)'); ctx.fillStyle = lg; ctx.fillRect(x, y, w, h); }
    text('MATCH NIGHT', x + w * .08, y + h * .17, w * .1, 800, '#fff', 'left', 2);
  }
  ctx.restore();
}

// ------------------------------------------------------------------ EVENTS --
function scrEvents(lt) {
  const scroll = E.inOut(p(lt, .2, 1.5)) * 70;
  pinGlyph(44, 118, 1.3, BLUE); text('Hyderabad', 64, 124, 26, 800, INK);
  ctx.strokeStyle = INK; ctx.lineWidth = 3; ctx.beginPath(); ctx.moveTo(206, 112); ctx.lineTo(214, 120); ctx.lineTo(222, 112); ctx.stroke();
  ctx.save(); ctx.beginPath(); ctx.rect(0, 150, SW, SH); ctx.clip(); ctx.translate(0, -scroll);
  text('Events', 32, 214, 46, 800, INK);
  let x = 32; ['All', 'Music', 'Comedy', 'Sports', 'Fests'].forEach((n, i) => { x += chip(x, 240, n, i === 0, 22) + 10; });
  const cw = (SW - 64 - 16) / 2, ph = cw / .9;
  EVENTS.forEach((ev, i) => {
    const cx = 32 + (i % 2) * (cw + 16), cy = 330 + Math.floor(i / 2) * (ph + 168);
    const k = E.out(p(lt, .05 + i * .12, .45 + i * .12)); if (k <= 0) return;
    const ps = i === 0 ? 1 - press(1.9, lt) * .05 : 1;
    ctx.save(); ctx.globalAlpha *= k; ctx.translate(cx + cw / 2, cy + ph / 2 + (1 - k) * 40); ctx.scale(ps, ps); ctx.translate(-cx - cw / 2, -cy - ph / 2);
    shadowed(() => { rr(cx, cy, cw, ph, 22); ctx.fillStyle = '#fff'; ctx.fill(); }, 24, 10, .12);
    poster(cx, cy, cw, ph, i, lt);
    if (ev.fast) { rr(cx + 14, cy + 14, 150, 32, 8); ctx.fillStyle = 'rgba(0,0,0,.75)'; ctx.fill(); boltGlyph(cx + 30, cy + 30, .9, '#F6AD55'); text('FILLING FAST', cx + 42, cy + 36, 14, 800, '#fff', 'left', 1); }
    text(ev.date, cx + 4, cy + ph + 30, 17, 800, BLUE, 'left', 1);
    text(ev.title, cx + 4, cy + ph + 62, 24, 800, '#1A202C');
    text(ev.venue, cx + 4, cy + ph + 94, 20, 500, '#4A5568');
    text(ev.price, cx + 4, cy + ph + 128, 24, 800, BLUE); text('onwards', cx + 10 + tw(ev.price, 24, 800), cy + ph + 128, 18, 500, 'rgba(37,99,235,.8)');
    ctx.restore();
  });
  tap(32 + cw / 2, 330 + ph / 2, 1.85, lt + scroll * 0);
  ctx.restore();
}
const TIERS = [{ n: 'Early bird', d: 'First 200 tickets', pr: 499, out: true }, { n: 'General', d: 'Standing, main floor', pr: 799 }, { n: 'Fan pit', d: 'Right at the stage', pr: 1499 }];
function scrTickets(lt) {
  poster(16, 84, SW - 32, 330, 0, lt + 3);
  text(EVENTS[0].date, 32, 462, 19, 800, BLUE, 'left', 1);
  text('Neon Nights Live', 32, 506, 38, 800, INK);
  pinGlyph(42, 546, 1, MUTE); text('Lakeside Arena, Hyderabad', 58, 552, 21, 600, MUTE);
  text('Choose tickets', 32, 624, 28, 800, INK);
  const qty = lt > 1.25 ? 2 : lt > .75 ? 1 : 0;
  TIERS.forEach((tr, i) => {
    const y = 648 + i * 124, on = i === 1 && qty > 0;
    card(16, y, SW - 32, 110, 22, on ? '#F5F8FF' : '#fff');
    if (on) { rr(16, y, SW - 32, 110, 22); ctx.strokeStyle = BLUE; ctx.lineWidth = 3; ctx.stroke(); }
    text(tr.n, 40, y + 46, 26, 800, tr.out ? BK.faint : INK); text(tr.d, 40, y + 80, 19, 500, BK.muted);
    text('₹' + tr.pr.toLocaleString('en-IN'), SW - 200, y + 46, 24, 800, tr.out ? BK.faint : INK, 'right');
    if (tr.out) { rr(SW - 160, y + 34, 116, 44, 22); ctx.fillStyle = BK.chip; ctx.fill(); text('Sold out', SW - 102, y + 63, 18, 800, BK.faint, 'center'); }
    else if (i === 1 && qty > 0) {
      rr(SW - 176, y + 30, 132, 50, 25); ctx.fillStyle = BLUE; ctx.fill();
      text('−', SW - 150, y + 64, 28, 800, '#fff', 'center'); text('+', SW - 70, y + 64, 28, 800, '#fff', 'center');
      const pk = 1 + .25 * Math.exp(-(lt - 1.25) * 9) * (lt > 1.25 ? 1 : 0);
      ctx.save(); ctx.translate(SW - 110, y + 64); ctx.scale(pk, pk); text(String(qty), 0, 0, 26, 800, '#fff', 'center'); ctx.restore();
    } else {
      const ps = i === 1 ? 1 - press(.7, lt) * .08 : 1;
      ctx.save(); ctx.translate(SW - 110, y + 55); ctx.scale(ps, ps);
      rr(-66, -25, 132, 50, 25); ctx.strokeStyle = BLUE; ctx.lineWidth = 3; ctx.stroke(); text('Add', 0, 9, 22, 800, BLUE, 'center'); ctx.restore();
    }
  });
  tap(SW - 110, 648 + 124 + 55, .65, lt); tap(SW - 70, 648 + 124 + 55, 1.15, lt);
  // the dock: what you're paying, and the blue key
  ctx.fillStyle = '#fff'; ctx.fillRect(0, SH - 170, SW, 170); ctx.fillStyle = BK.line; ctx.fillRect(0, SH - 170, SW, 2);
  text(qty ? `${qty} ticket${qty > 1 ? 's' : ''}` : 'No tickets yet', 32, SH - 108, 20, 600, BK.muted);
  text('₹' + (qty * 799).toLocaleString('en-IN'), 32, SH - 66, 34, 800, INK);
  const bp = press(2.25, lt);
  ctx.save(); ctx.translate(SW - 150, SH - 92); ctx.scale(1 - bp * .05, 1 - bp * .05); rr(-120, -42, 240, 84, 26); ctx.fillStyle = BLUE; ctx.fill(); text('Book tickets', 0, 10, 26, 800, '#fff', 'center'); ctx.restore();
  tap(SW - 150, SH - 92, 2.2, lt);
}
// The QR is decorative: finder squares and seeded modules, no data in it.
const QR = (() => { const r = srng(17), n = 25, m = []; for (let i = 0; i < n * n; i++) m.push(r() < .48); return { n, m }; })();
function qrCode(x, y, s) {
  const { n, m } = QR, c = s / n;
  ctx.fillStyle = '#0F172A';
  const finder = (i, j) => (i < 7 && j < 7) || (i < 7 && j >= n - 7) || (i >= n - 7 && j < 7);
  for (let i = 0; i < n; i++) for (let j = 0; j < n; j++) if (!finder(i, j) && m[i * n + j]) ctx.fillRect(x + j * c, y + i * c, c + .5, c + .5);
  for (const [i, j] of [[0, 0], [0, n - 7], [n - 7, 0]]) {
    ctx.fillRect(x + j * c, y + i * c, 7 * c, 7 * c); ctx.fillStyle = '#fff'; ctx.fillRect(x + (j + 1) * c, y + (i + 1) * c, 5 * c, 5 * c);
    ctx.fillStyle = '#0F172A'; ctx.fillRect(x + (j + 2) * c, y + (i + 2) * c, 3 * c, 3 * c);
  }
}
const PASS = { w: SW - 64, h: 880 };
function passCard(x, y, lt) {
  const { w, h } = PASS;
  rr(x, y, w, h, 30); ctx.fillStyle = '#fff'; ctx.fill(); ctx.shadowColor = 'transparent';
  ctx.save(); rr(x, y, w, h, 30); ctx.clip();
  const bg = ctx.createLinearGradient(x, y, x + w, y + 110); bg.addColorStop(0, BLUE_L); bg.addColorStop(1, BLUE_D);
  ctx.fillStyle = bg; ctx.fillRect(x, y, w, 110);
  ctx.restore();
  hMark(x + 50, y + 55, 44, '#fff'); text('ENTRY PASS', x + w - 32, y + 64, 20, 800, '#fff', 'right', 5);
  poster(x + 28, y + 136, 104, 104, 0, lt + 3);
  text('Neon Nights Live', x + 152, y + 182, 28, 800, INK); text('Lakeside Arena', x + 152, y + 218, 20, 500, BK.muted);
  [['DATE', 'Sat, 8 Nov'], ['TIER', 'General'], ['GUESTS', '2 tickets']].forEach(([l, v], i) => {
    const cx = x + 28 + i * (w - 56) / 3; text(l, cx, y + 292, 15, 800, BK.faint, 'left', 2); text(v, cx, y + 328, 22, 800, INK);
  });
  // perforation and the two punched notches
  const py = y + 378; ctx.strokeStyle = '#D5DEEC'; ctx.lineWidth = 3; ctx.setLineDash([10, 9]); ctx.beginPath(); ctx.moveTo(x + 34, py); ctx.lineTo(x + w - 34, py); ctx.stroke(); ctx.setLineDash([]);
  qrCode(x + w / 2 - 150, y + 412, 300);
  text('HRN · 7K4Q · 2M9', x + w / 2, y + 762, 24, 800, INK, 'center', 3);
  text('Brightness boosted · works offline', x + w / 2, y + 800, 18, 500, BK.muted, 'center');
  text('Get directions', x + w / 2, y + 852, 22, 700, BLUE, 'center');
  return py;
}
function scrPass(lt) {
  ctx.fillStyle = '#0B1622'; ctx.fillRect(0, 0, SW, SH);
  text('7:58', 44, 52, 26, 700, '#fff');
  rr(SW / 2 - 70, 16, 140, 42, 21); ctx.fillStyle = '#000'; ctx.fill();
  text('Your pass', 32, 140, 32, 800, '#fff');
  ctx.fillStyle = 'rgba(255,255,255,.12)'; ctx.beginPath(); ctx.arc(SW - 56, 130, 26, 0, 7); ctx.fill();
  ctx.strokeStyle = '#fff'; ctx.lineWidth = 3; ctx.beginPath(); ctx.moveTo(SW - 64, 122); ctx.lineTo(SW - 48, 138); ctx.moveTo(SW - 48, 122); ctx.lineTo(SW - 64, 138); ctx.stroke();
  const k = E.out(p(lt, 0, .45)), gone = liftEnv('PASS', lt);
  if (gone > 0) { rr(32, 190, PASS.w, PASS.h, 30); ctx.strokeStyle = 'rgba(255,255,255,.18)'; ctx.setLineDash([12, 10]); ctx.lineWidth = 3; ctx.stroke(); ctx.setLineDash([]); }
  ctx.save(); ctx.globalAlpha *= k * (1 - gone); ctx.translate(0, (1 - k) * 80); passCard(32, 190, lt); ctx.restore();
}

// ------------------------------------------------------------------- PULSE --
// Court art for the venue photos: drawn from above, under lights.
function courtArt(x, y, w, h, kind, t) {
  ctx.save(); rr(x, y, w, h, 22); ctx.clip();
  if (kind === 0) {          // an indoor badminton hall, two wooden courts
    const g = ctx.createLinearGradient(x, y, x, y + h); g.addColorStop(0, '#1E3A5F'); g.addColorStop(1, '#0B1E35'); ctx.fillStyle = g; ctx.fillRect(x, y, w, h);
    for (let c = 0; c < 2; c++) {
      const cx = x + w * (.08 + c * .48), cw = w * .4, cy = y + h * .14, ch = h * .72;
      ctx.fillStyle = '#B7793F'; ctx.fillRect(cx, cy, cw, ch);
      ctx.strokeStyle = 'rgba(0,0,0,.12)'; ctx.lineWidth = 1; for (let i = 1; i < 10; i++) { ctx.beginPath(); ctx.moveTo(cx + i * cw / 10, cy); ctx.lineTo(cx + i * cw / 10, cy + ch); ctx.stroke(); }
      ctx.strokeStyle = '#fff'; ctx.lineWidth = 2.5; ctx.strokeRect(cx + 6, cy + 6, cw - 12, ch - 12);
      ctx.beginPath(); ctx.moveTo(cx + 6, cy + ch / 2); ctx.lineTo(cx + cw - 6, cy + ch / 2); ctx.moveTo(cx + cw / 2, cy + 6); ctx.lineTo(cx + cw / 2, cy + ch * .38); ctx.moveTo(cx + cw / 2, cy + ch * .62); ctx.lineTo(cx + cw / 2, cy + ch - 6);
      ctx.moveTo(cx + 6, cy + ch * .38); ctx.lineTo(cx + cw - 6, cy + ch * .38); ctx.moveTo(cx + 6, cy + ch * .62); ctx.lineTo(cx + cw - 6, cy + ch * .62); ctx.stroke();
      ctx.strokeStyle = '#111'; ctx.lineWidth = 4; ctx.beginPath(); ctx.moveTo(cx - 4, cy + ch / 2); ctx.lineTo(cx + cw + 4, cy + ch / 2); ctx.stroke();
    }
    for (let i = 0; i < 3; i++) { const lx = x + w * (.2 + i * .3), lg = ctx.createRadialGradient(lx, y + h * .5, 4, lx, y + h * .5, w * .35); lg.addColorStop(0, 'rgba(255,248,230,.28)'); lg.addColorStop(1, 'rgba(255,248,230,0)'); ctx.fillStyle = lg; ctx.fillRect(x, y, w, h); }
  } else {                   // a floodlit 5-a-side turf, mowing stripes
    for (let i = 0; i < 10; i++) { ctx.fillStyle = i % 2 ? '#2F8F3E' : '#38A04A'; ctx.fillRect(x + i * w / 10, y, w / 10 + 1, h); }
    ctx.strokeStyle = 'rgba(255,255,255,.85)'; ctx.lineWidth = 3; ctx.strokeRect(x + w * .06, y + h * .1, w * .88, h * .8);
    ctx.beginPath(); ctx.moveTo(x + w / 2, y + h * .1); ctx.lineTo(x + w / 2, y + h * .9); ctx.stroke(); ctx.beginPath(); ctx.arc(x + w / 2, y + h / 2, h * .16, 0, 7); ctx.stroke();
    ctx.strokeRect(x + w * .06, y + h * .32, w * .1, h * .36); ctx.strokeRect(x + w * .84, y + h * .32, w * .1, h * .36);
    for (const [lx, ly] of [[x, y], [x + w, y], [x, y + h], [x + w, y + h]]) { const lg = ctx.createRadialGradient(lx, ly, 4, lx, ly, w * .5); lg.addColorStop(0, 'rgba(255,255,230,.35)'); lg.addColorStop(1, 'rgba(255,255,230,0)'); ctx.fillStyle = lg; ctx.fillRect(x, y, w, h); }
    // a ball rolling across
    const bx = x + w * (.3 + .4 * ((t * .3) % 1)), by = y + h * (.55 + .1 * Math.sin(t * 2));
    ctx.fillStyle = '#fff'; ctx.beginPath(); ctx.arc(bx, by, 7, 0, 7); ctx.fill();
  }
  ctx.restore();
}
const VENUES = [
  { name: 'Smash Arena', price: 600, tag: 'Wooden courts · AC hall', place: 'Madhapur · 1.2 km', rating: '4.7', left: '3 slots tonight', art: 0 },
  { name: 'Kickoff Turf', price: 1200, tag: '5-a-side · floodlit', place: 'Kondapur · 3.4 km', rating: '4.5', left: '2 slots tonight', art: 1 },
];
function scrPulse(lt) {
  text('Pulse', 32, 150, 46, 800, INK);
  pinGlyph(42, 190, 1, BLUE); text('Madhapur, Hyderabad', 58, 196, 21, 700, BK.muted);
  rr(16, 222, SW - 32, 68, 34); ctx.fillStyle = '#fff'; ctx.fill(); ctx.strokeStyle = BK.line; ctx.lineWidth = 2; ctx.stroke();
  ctx.strokeStyle = BK.faint; ctx.lineWidth = 3; ctx.beginPath(); ctx.arc(52, 254, 11, 0, 7); ctx.moveTo(60, 262); ctx.lineTo(68, 270); ctx.stroke();
  text('Search courts, turfs, nets', 84, 264, 21, 500, BK.faint);
  let x = 16; ['Cricket', 'Football', 'Badminton', 'Pickleball'].forEach((n, i) => { x += chip(x, 310, n, i === 2, 21) + 10; });
  const scroll = E.inOut(p(lt, .3, 1.6)) * 40;
  ctx.save(); ctx.beginPath(); ctx.rect(0, 380, SW, SH - 380); ctx.clip(); ctx.translate(0, -scroll);
  VENUES.forEach((v, i) => {
    const y = 396 + i * 520, k = E.out(p(lt, .05 + i * .15, .5 + i * .15)); if (k <= 0) return;
    ctx.save(); ctx.globalAlpha *= k; ctx.translate(0, (1 - k) * 50);
    card(16, y, SW - 32, 500, 26);
    courtArt(16, y, SW - 32, 290, v.art, lt);
    rr(32, y + 16, tw(v.left, 17, 800) + 30, 34, 17); ctx.fillStyle = 'rgba(22,163,74,.92)'; ctx.fill(); text(v.left, 47, y + 39, 17, 800, '#fff');
    rr(SW - 112, y + 16, 80, 34, 17); ctx.fillStyle = 'rgba(255,255,255,.95)'; ctx.fill(); starGlyph(SW - 90, y + 33, 9, '#F59E0B'); text(v.rating, SW - 76, y + 40, 18, 800, INK);
    text(v.name, 36, y + 340, 30, 800, INK);
    const pw = tw('/hr', 18, 500); text('/hr', SW - 36, y + 340, 18, 500, BK.faint, 'right'); text('₹' + v.price.toLocaleString('en-IN'), SW - 40 - pw, y + 340, 28, 800, INK, 'right');
    text(v.tag, 36, y + 378, 20, 500, BK.muted);
    pinGlyph(44, y + 442, .9, BK.muted); text(v.place, 60, y + 448, 20, 600, BK.muted);
    const bp = i === 0 ? press(2.3, lt) : 0;
    ctx.save(); ctx.translate(SW - 112, y + 440); ctx.scale(1 - bp * .07, 1 - bp * .07); rr(-80, -28, 160, 56, 28); ctx.fillStyle = BLUE; ctx.fill(); text('Book Slot', 0, 8, 21, 800, '#fff', 'center'); ctx.restore();
    ctx.restore();
  });
  tap(SW - 112, 396 + 440, 2.25, lt);
  ctx.restore();
}
// the booking sheet: date strip, courts, part of day, slot tiles, the stub and Checkout
const SLOT = { y: 744, w: (SW - 32 - 24) / 3, h: 96 };
const TILES = [['5:00', 'booked'], ['6:00', 'open'], ['7:00', 'open'], ['8:00', 'open'], ['9:00', 'peak'], ['10:00', 'open']];
const tileRect = i => ({ x: 16 + (i % 3) * (SLOT.w + 12), y: SLOT.y + Math.floor(i / 3) * (SLOT.h + 12), w: SLOT.w, h: SLOT.h });
function slotTile(i, lt) {
  const r = tileRect(i), [clock, kind0] = TILES[i];
  // 8:00 goes while you watch: someone else took it (the board is live)
  const flip = i === 3 ? p(lt, .85, 1.15) : 0, kind = i === 3 && flip > .5 ? 'booked' : kind0;
  const picked = i === 2 && lt > 1.62, taken = kind === 'booked';
  const sy = i === 3 && flip > 0 && flip < 1 ? Math.abs(Math.cos(flip * Math.PI)) : 1;
  const ps = i === 2 ? 1 - press(1.6, lt) * .07 : 1;
  ctx.save(); ctx.translate(r.x + r.w / 2, r.y + r.h / 2); ctx.scale(ps, sy * ps); ctx.translate(-r.x - r.w / 2, -r.y - r.h / 2);
  if (picked) shadowed(() => { rr(r.x, r.y, r.w, r.h, 20); ctx.fillStyle = BLUE; ctx.fill(); }, 22, 8, .3);
  rr(r.x, r.y, r.w, r.h, 20); ctx.fillStyle = picked ? BLUE : taken ? '#F6F8FB' : '#fff'; ctx.fill();
  if (taken) { ctx.setLineDash([8, 6]); ctx.strokeStyle = '#D5DDE8'; ctx.lineWidth = 2; ctx.stroke(); ctx.setLineDash([]); }
  else if (!picked) { ctx.strokeStyle = '#DFE5EE'; ctx.lineWidth = 2; ctx.stroke(); }
  const cw = tw(clock, 30, 800), aw = tw('PM', 16, 800), x0 = r.x + r.w / 2 - (cw + aw + 5) / 2, sub = taken ? 'Booked' : kind === 'peak' ? '₹800' : null;
  const ty = r.y + (sub ? 46 : 58);
  text(clock, x0, ty, 30, 800, picked ? '#fff' : taken ? '#A3AFC0' : BK.ink);
  if (taken) { ctx.fillStyle = '#A3AFC0'; ctx.fillRect(x0, ty - 10, cw, 2.5); }
  text('PM', x0 + cw + 5, ty - 2, 16, 800, picked ? 'rgba(255,255,255,.8)' : BK.faint);
  if (sub) text(sub, r.x + r.w / 2, r.y + 78, 19, 700, kind === 'peak' && !taken ? BK.amber : BK.faint, 'center');
  if (picked) { ctx.fillStyle = '#fff'; ctx.beginPath(); ctx.arc(r.x + r.w - 6, r.y + 6, 15, 0, 7); ctx.fill(); ctx.strokeStyle = BLUE; ctx.lineWidth = 3.5; ctx.lineCap = 'round'; ctx.beginPath(); ctx.moveTo(r.x + r.w - 13, r.y + 6); ctx.lineTo(r.x + r.w - 8, r.y + 11); ctx.lineTo(r.x + r.w + 1, r.y); ctx.stroke(); }
  ctx.restore();
}
function ticketStub(x, y, w, filled, lt) {
  const h = 128, edge = filled ? '#CFDCF3' : '#E1E8F4';
  if (filled) shadowed(() => { rr(x, y, w, h, 24); ctx.fillStyle = '#fff'; ctx.fill(); }, 20, 6, .14);
  rr(x, y, w, h, 24); ctx.fillStyle = filled ? '#fff' : '#F7F9FD'; ctx.fill(); ctx.strokeStyle = edge; ctx.lineWidth = 2; ctx.stroke();
  const px = x + 118; ctx.strokeStyle = '#D5DEEC'; ctx.lineWidth = 2.5; ctx.setLineDash([9, 8]); ctx.beginPath(); ctx.moveTo(px, y + 14); ctx.lineTo(px, y + h - 14); ctx.stroke(); ctx.setLineDash([]);
  for (const ny of [y, y + h]) { ctx.fillStyle = '#fff'; ctx.beginPath(); ctx.arc(px, ny, 12, 0, 7); ctx.fill(); ctx.strokeStyle = edge; ctx.lineWidth = 2; ctx.stroke(); }
  text('TUE', x + 59, y + 40, 16, 800, filled ? BLUE : BK.muted, 'center', 2); text('4', x + 59, y + 84, 40, 800, BK.ink, 'center'); text('NOV', x + 59, y + 110, 16, 800, BK.muted, 'center', 2);
  text('BADMINTON · COURT 1', px + 24, y + 42, 17, 800, filled ? BLUE : BK.faint, 'left', 2);
  if (filled) {
    const pop = 1 + .12 * Math.exp(-Math.max(0, lt) * 8);
    ctx.save(); ctx.translate(px + 24, y + 86); ctx.scale(pop, pop); text('7:00 – 8:00', 0, 0, 36, 800, BK.ink); text('PM', tw('7:00 – 8:00', 36, 800) + 8, -4, 18, 800, BK.muted); ctx.restore();
    text('1 hr · ₹600', px + 24, y + 114, 19, 600, BK.muted);
  } else text('Tap an open time above', px + 24, y + 86, 24, 700, BK.faint);
  ctx.save(); ctx.translate(x + w - 52, y + 56); ctx.rotate(-.07); courtGlyph(-18, -26, 36, 52, filled ? BLUE : '#CBD5E1', 2.5); ctx.restore();
  text('COURT 1', x + w - 52, y + 112, 14, 800, filled ? BLUE : '#CBD5E1', 'center', 1);
}
function scrSlots(lt) {
  courtArt(0, 0, SW, 300, 0, lt);
  ctx.fillStyle = 'rgba(11,18,32,.45)'; ctx.fillRect(0, 0, SW, 300);
  const up = E.out(p(lt, 0, .45)), sy = 230 + (1 - up) * 500;
  ctx.save(); ctx.translate(0, sy - 230);
  rr(0, 230, SW, SH, 36); ctx.fillStyle = '#fff'; ctx.fill();
  rr(SW / 2 - 35, 244, 70, 8, 4); ctx.fillStyle = '#DDE3EC'; ctx.fill();
  text('Book a slot', 28, 306, 32, 800, BK.ink); text('Smash Arena · Badminton', 28, 340, 21, 500, BK.muted);
  ctx.fillStyle = BK.chip; ctx.beginPath(); ctx.arc(SW - 52, 312, 28, 0, 7); ctx.fill();
  ctx.strokeStyle = '#475569'; ctx.lineWidth = 3; ctx.beginPath(); ctx.moveTo(SW - 60, 304); ctx.lineTo(SW - 44, 320); ctx.moveTo(SW - 44, 304); ctx.lineTo(SW - 60, 320); ctx.stroke();
  text('Tuesday, 4 Nov', 28, 398, 24, 800, BK.ink);
  rr(SW - 176, 370, 150, 44, 22); ctx.strokeStyle = '#DBE3EE'; ctx.lineWidth = 2; ctx.stroke(); text('Pick a date', SW - 101, 399, 18, 800, BLUE, 'center');
  ['TUE 4', 'WED 5', 'THU 6', 'FRI 7', 'SAT 8'].forEach((d, i) => {
    const [dn, num] = d.split(' '), x = 16 + i * 106, on = i === 0;
    rr(x, 428, 96, 98, 22); ctx.fillStyle = on ? BLUE : '#fff'; ctx.fill(); if (!on) { ctx.strokeStyle = BK.line; ctx.lineWidth = 2; ctx.stroke(); }
    text(dn, x + 48, 464, 16, 800, on ? 'rgba(255,255,255,.85)' : BK.muted, 'center', 2); text(num, x + 48, 506, 32, 800, on ? '#fff' : BK.ink, 'center');
  });
  text('COURTS', 28, 566, 16, 800, BK.muted, 'left', 3);
  [['Court 1', '₹600', null, true], ['Court 2', '₹600', 'peak ₹800', false]].forEach(([n, rt, pk, on], i) => {
    const x = 16 + i * 266, w = 254;
    if (on) shadowed(() => { rr(x, 582, w, 100, 24); ctx.fillStyle = BK.tint; ctx.fill(); }, 18, 6, .18);
    rr(x, 582, w, 100, 24); ctx.fillStyle = on ? BK.tint : '#fff'; ctx.fill(); ctx.strokeStyle = on ? BLUE : '#E1E7EF'; ctx.lineWidth = 2; ctx.stroke();
    rr(x + 14, 596, 56, 72, 14); ctx.fillStyle = on ? BLUE : '#F1F5FA'; ctx.fill(); courtGlyph(x + 26, 608, 32, 48, on ? '#fff' : BK.faint, 2.4);
    text(n, x + 86, 626, 24, 800, BK.ink); text(rt, x + 86, 656, 20, 700, BK.ink2); text('/hr', x + 86 + tw(rt, 20, 700), 656, 20, 500, BK.faint);
    if (pk) text(pk, x + 86, 678, 16, 800, BK.amber);
    if (on) { ctx.fillStyle = BLUE; ctx.beginPath(); ctx.arc(x + w - 4, 586, 15, 0, 7); ctx.fill(); ctx.strokeStyle = '#fff'; ctx.lineWidth = 3; ctx.lineCap = 'round'; ctx.beginPath(); ctx.moveTo(x + w - 11, 586); ctx.lineTo(x + w - 6, 591); ctx.lineTo(x + w + 3, 581); ctx.stroke(); }
  });
  ctx.restore();
  ctx.save(); ctx.translate(0, sy - 230);
  // slot grid (two rows) under a small label line
  text('EVENING', 28, SLOT.y - 18, 16, 800, BK.muted, 'left', 3);
  text('4 open', SW - 28, SLOT.y - 18, 16, 800, '#16A34A', 'right', 1);
  TILES.forEach((_, i) => slotTile(i, lt));
  const r2 = tileRect(2); tap(r2.x + r2.w / 2, r2.y + r2.h / 2, 1.55, lt);
  // "just booked" note when 8:00 goes
  const nk = p(lt, 1.1, 1.3) * (1 - p(lt, 2.2, 2.4));
  if (nk > 0) { const r3 = tileRect(3); ctx.save(); ctx.globalAlpha *= nk; rr(r3.x + 10, r3.y - 42, 170, 36, 18); ctx.fillStyle = BK.ink; ctx.fill(); text('Just booked', r3.x + 95, r3.y - 18, 16, 800, '#fff', 'center', 1); ctx.restore(); }
  ticketStub(16, 972, SW - 32, lt > 1.62, lt - 1.62);
  const bp = press(2.9, lt), on = lt > 1.62;
  ctx.save(); ctx.translate(SW / 2, 1150); ctx.scale(1 - bp * .05, 1 - bp * .05);
  rr(-(SW - 32) / 2, -38, SW - 32, 76, 24); ctx.fillStyle = on ? BLUE : '#C7D2FE'; ctx.fill();
  text('Checkout', 0, 9, 26, 800, '#fff', 'center');
  ctx.strokeStyle = '#fff'; ctx.lineWidth = 3.5; ctx.lineCap = 'round'; ctx.beginPath(); ctx.moveTo(SW / 2 - 70, 0); ctx.lineTo(SW / 2 - 46, 0); ctx.moveTo(SW / 2 - 56, -10); ctx.lineTo(SW / 2 - 46, 0); ctx.lineTo(SW / 2 - 56, 10); ctx.stroke();
  ctx.restore();
  tap(SW / 2, 1150, 2.85, lt);
  ctx.restore();
}
function scrBooked(lt) {
  ctx.fillStyle = '#fff'; ctx.fillRect(0, 70, SW, SH);
  const cx = SW / 2, cy = 290, ck = p(lt, .05, .45), tk = p(lt, .35, .65);
  const ring = p(lt, .4, 1.1);
  if (ring > 0 && ring < 1) { ctx.save(); ctx.globalAlpha = 1 - ring; ctx.strokeStyle = BLUE_L; ctx.lineWidth = 6; ctx.beginPath(); ctx.arc(cx, cy, 80 + ring * 120, 0, 7); ctx.stroke(); ctx.restore(); }
  const s = spring01(p(lt, .05, .6) * 1.2);
  ctx.save(); ctx.translate(cx, cy); ctx.scale(clamp(s, 0, 1.2), clamp(s, 0, 1.2));
  ctx.fillStyle = BLUE; ctx.beginPath(); ctx.arc(0, 0, 76, 0, 7); ctx.fill();
  ctx.strokeStyle = '#fff'; ctx.lineWidth = 12; ctx.lineCap = 'round'; ctx.lineJoin = 'round'; ctx.beginPath();
  const pts = [[-30, 2], [-8, 24], [32, -20]]; ctx.moveTo(...pts[0]);
  if (tk > 0) { const a = clamp(tk * 2), b = clamp(tk * 2 - 1); ctx.lineTo(lerp(pts[0][0], pts[1][0], a), lerp(pts[0][1], pts[1][1], a)); if (b > 0) ctx.lineTo(lerp(pts[1][0], pts[2][0], b), lerp(pts[1][1], pts[2][1], b)); }
  ctx.stroke(); ctx.restore();
  reveal2('Slot booked', cx, 450, 42, 800, BK.ink, p(lt, .4, .9), 0, 'center');
  reveal2('Smash Arena · Court 1', cx, 494, 22, 600, BK.muted, p(lt, .5, 1.0), 0, 'center');
  const gone = liftEnv('BOOKED', lt);
  if (gone > 0) { rr(16, 540, SW - 32, 128, 24); ctx.strokeStyle = '#CFDCF3'; ctx.setLineDash([10, 8]); ctx.lineWidth = 2; ctx.stroke(); ctx.setLineDash([]); }
  ctx.save(); ctx.globalAlpha *= (1 - gone) * E.out(p(lt, .3, .7)); ticketStub(16, 540, SW - 32, true, 9); ctx.restore();
  card(16, 700, SW - 32, 170, 24);
  [['Court 1 · 1 hr', '₹600'], ['Paid with UPI', '₹600']].forEach(([a, b], i) => { text(a, 40, 760 + i * 70, 22, i ? 800 : 600, i ? BK.ink : BK.muted); text(b, SW - 40, 760 + i * 70, 22, 800, BK.ink, 'right'); });
  ctx.fillStyle = BK.line; ctx.fillRect(40, 790, SW - 80, 2);
  rr(16, SH - 160, SW - 32, 84, 26); ctx.fillStyle = BLUE; ctx.fill(); text('Get directions', SW / 2, SH - 108, 26, 800, '#fff', 'center');
}
