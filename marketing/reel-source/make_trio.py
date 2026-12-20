"""Builds trio.html (Events + Pulse + ActionBoard explainer) from brand.html's engine.

    python make_trio.py

brand.html keeps the 3D phone, stage, lifts and the ActionBoard screens; this swaps in the
chapters, the pillar-tinted stage, the open and the end card. Screens live in trio_screens.js.
"""
import os

HERE = os.path.dirname(os.path.abspath(__file__))
s = open(os.path.join(HERE, 'brand.html'), encoding='utf-8').read()


def rep(a, b):
    global s
    assert s.count(a) == 1, (a[:70], s.count(a))
    s = s.replace(a, b)


def between(start, end, new):
    global s
    a = s.index(start); b = s.index(end, a)
    s = s[:a] + new + s[b:]


rep("DURATION = 60, FPS = 30;", "DURATION = 38, FPS = 30;")
rep("// ActionBoard brand film: 60s, 1080x1920. The H assembles, then fifteen chapters play on a\n"
    "// phone over a navy stage, then the H locks again for \"Coming soon\".",
    "// Haraan explainer: 38s, 1080x1920. One app, three ways to play: Events, Pulse, ActionBoard.\n"
    "// Built on the brand film's 3D phone; each pillar tints the stage its own colour.")
# the Events/Pulse screens need the kit above them, and the chapters below need the screens
i = s.index("// ------------------------------------------------- tracking (full screen) --")
s = s[:i] + '</script>\n<script src="trio_screens.js"></script>\n<script>\n' + s[i:]

between("const T_CH = 6.5;", "const T_END = acc;", '''const T_CH = 4.6;
// The three pillars: name, stage colour (top of gradient, moving light), kicker ink.
const PILLARS = [
  { word: 'EVENTS', top: [27, 10, 54], light: [168, 85, 247], kick: '#D8B4FE' },
  { word: 'PULSE', top: [3, 30, 52], light: [14, 165, 233], kick: '#7DD3FC' },
  { word: 'ACTIONBOARD', top: [7, 19, 49], light: [37, 99, 235], kick: '#7FA8FF' },
];
const CHAPTERS = [
  { d: 3, pillar: 0, word: 'EVENTS', title: 'Find tonight\\u2019s plan.', sub: 'Concerts, comedy and match nights near you.', scr: scrEvents },
  { d: 3, pillar: 0, word: 'TICKETS', title: 'Pick your tickets.', sub: 'Choose a tier. Book in a tap.', scr: scrTickets },
  { d: 3, pillar: 0, word: 'PASS', title: 'Walk right in.', sub: 'Your entry pass works offline.', scr: scrPass },
  { d: 3, pillar: 1, word: 'PULSE', title: 'Find a court nearby.', sub: 'Turfs, courts and nets, real prices.', scr: scrPulse },
  { d: 3.5, pillar: 1, word: 'SLOTS', title: 'Pick an open slot.', sub: 'Live availability. No phone calls.', scr: scrSlots },
  { d: 2.5, pillar: 1, word: 'BOOKED', title: 'Booked.', sub: 'Your court, held and paid.', scr: scrBooked },
  { d: 3, pillar: 2, word: 'SCORE', title: 'Score every ball.', sub: 'One tap. Fielder and all.', scr: scrScore },
  { d: 4, pillar: 2, word: 'LIVE', title: 'Everyone watches live.', sub: 'The umpire signals every call.', scr: scrLive },
  { d: 3, pillar: 2, word: 'RANKS', title: 'Climb the ranks.', sub: 'Your city. Your friends. This week.', scr: scrRank },
];
let acc = T_CH; CHAPTERS.forEach(c => { c.t = acc; acc += c.d; });
PILLARS.forEach((pl, j) => { const cs = CHAPTERS.filter(c => c.pillar === j); pl.t = cs[0].t; pl.d = cs.reduce((a, c) => a + c.d, 0); });
// Taps (chapter time, strength) the phone answers with a small kick.
const TAPS = {
  EVENTS: [[1.85, 1.1]], TICKETS: [[.65, .8], [1.15, .8], [2.2, 1.3]], PULSE: [[2.25, 1.1]], SLOTS: [[1.55, 1.2], [2.85, 1.1]],
  BOOKED: [[.15, 1.6]], SCORE: [[.62, 1.3], [1.52, 1.7], [2.0, .6], [2.5, .6]], LIVE: [[.35, 1.0], [2.3, 1.3]], RANKS: [[1.0, .5]],
};
''')
rep("const LIFT = { SCORE:", "const LIFT = { PASS: [.7, 1.2, 2.35, 2.85], BOOKED: [.9, 1.3, 2.0, 2.4], SCORE:")

# the stage takes each pillar's colours
rep("  const g = ctx.createLinearGradient(0, 0, 0, H); g.addColorStop(0, '#071331'); g.addColorStop(1, NAVY);",
    "  const tn = tint(t), top = `rgb(${tn.top.map(Math.round).join(',')})`, li = tn.light.map(Math.round).join(',');\n"
    "  const g = ctx.createLinearGradient(0, 0, 0, H); g.addColorStop(0, top); g.addColorStop(1, NAVY);")
rep("gl.addColorStop(0, 'rgba(37,99,235,.38)'); gl.addColorStop(1, 'rgba(37,99,235,0)');",
    "gl.addColorStop(0, `rgba(${li},.38)`); gl.addColorStop(1, `rgba(${li},0)`);")
rep("function stage(t) {", '''// the stage blends from one pillar's colours to the next across each change
function tint(t) {
  let w = 0; PILLARS.forEach((pl, j) => { if (j) w += E.inOut(p(t, pl.t - .45, pl.t + .35)); });
  const a = PILLARS[Math.floor(w)], b = PILLARS[Math.min(2, Math.floor(w) + 1)], k = w - Math.floor(w);
  return { top: a.top.map((v, i) => lerp(v, b.top[i], k)), light: a.light.map((v, i) => lerp(v, b.light[i], k)) };
}
function stage(t) {''')

# the kicker names the pillar and stays put across its chapters
rep("reveal2(`${String(i + 1).padStart(2, '0')}  —  ${two ? 'REPLAY' : c.word}`, 84, 236, 28, 700, '#7FA8FF', p(l, .05, .5), p(lt, end - .44, end - .14), 'left', 6);",
    "{ const pl = PILLARS[c.pillar], first = CHAPTERS[i - 1]?.pillar !== c.pillar, last = CHAPTERS[i + 1]?.pillar !== c.pillar;\n"
    "    reveal2(`${String(c.pillar + 1).padStart(2, '0')}  —  ${pl.word}`, 84, 236, 28, 700, pl.kick, first ? p(l, .05, .5) : 1, last ? p(lt, end - .44, end - .14) : 0, 'left', 6); }")

# no full-screen chapter in this one
rep('''    const tr = CHAPTERS.find(ch => ch.full);
    const rise = E.out(p(t, 5.4, 6.6));
    const dive = E.inOut(p(t, tr.t - .1, tr.t + .5)), back = E.out(p(t, tr.t + tr.d - .4, tr.t + tr.d + .3));
    const zoom = dive * (1 - back);''', '''    const rise = E.out(p(t, T_CH - 1.1, T_CH + .1));
    const zoom = 0;''')
rep("    bigWord(c.word, lt, c.d);", "    { const pl = PILLARS[c.pillar]; bigWord(pl.word, t - pl.t, pl.d); }")
# a new pillar swings the phone round from the far side
rep("const y0 = i > 0 ? yawOf(i - 1) : .5, y1 = yawOf(i);",
    "const y0 = i > 0 ? (CHAPTERS[i - 1].pillar !== c.pillar ? -yawOf(i) * 5.5 : yawOf(i - 1)) : .5, y1 = yawOf(i);")

rep('''  const c = CHAPTERS[i];
  if (c.word === 'CREATE') {''', '''  const c = CHAPTERS[i];
  if (c.word === 'PASS') {            // the entry pass comes up off the glass, ready to scan
    const k = liftSpring(c.word, lt);
    lift(k, 32 + PASS.w / 2, 190 + PASS.h / 2, W / 2 + 60, 1080, 1.12, -.06, () => passCard(-PASS.w / 2, -PASS.h / 2, lt));
  }
  if (c.word === 'BOOKED') {          // the slot's stub, lifted
    const k = liftSpring(c.word, lt);
    lift(k, SW / 2, 604, W / 2 + 40, 1020, 1.6, -.05, () => ticketStub(-(SW - 32) / 2, -64, SW - 32, true, 9));
  }
  if (c.word === 'CREATE') {''')

between("function sOpen(t) {", "function sEnd(t) {", '''function sOpen(t) {
  if (t > T_CH + .3) return;
  ctx.save(); ctx.globalAlpha = 1 - p(t, 3.3, 3.8);
  const k = p(t, .15, 1.3);
  ctx.save(); ctx.globalAlpha *= clamp(k * 3); assembled(W / 2, 620, 250, k, '#fff'); ctx.restore();
  const flash = p(t, 1.25, 1.7);
  if (flash > 0 && flash < 1) { const g = ctx.createRadialGradient(W / 2, 620, 10, W / 2, 620, 700); g.addColorStop(0, `rgba(127,168,255,${.5 * (1 - flash)})`); g.addColorStop(1, 'rgba(127,168,255,0)'); ctx.fillStyle = g; ctx.fillRect(0, 0, W, H); }
  reveal('One app.', W / 2, 1000, 128, 800, '#fff', p(t, 1.35, 1.95), 'center');
  reveal('Three ways to play.', W / 2, 1110, 72, 800, 'rgba(255,255,255,.7)', p(t, 1.65, 2.25), 'center');
  // the three pillars pop in as chips, each in its own colour
  const names = ['Events', 'Pulse', 'ActionBoard'];
  const ws = names.map(n => tw(n, 40, 800) + 64), tot = ws.reduce((a, b) => a + b, 0) + 2 * 20;
  let x = W / 2 - tot / 2;
  names.forEach((n, j) => {
    const sk = spring01(p(t, 2.25 + j * .2, 2.75 + j * .2) * 1.2);
    if (sk > 0) {
      ctx.save(); ctx.translate(x + ws[j] / 2, 1262); ctx.scale(sk, sk);
      rr(-ws[j] / 2, -42, ws[j], 84, 42); ctx.fillStyle = `rgb(${PILLARS[j].light.join(',')})`; ctx.fill();
      text(n, 0, 14, 40, 800, '#fff', 'center'); ctx.restore();
    }
    x += ws[j] + 20;
  });
  ctx.restore();
}
''')

between("function sEnd(t) {", "function renderFrame(t) {", '''function sEnd(t) {
  const lt = t - T_END; if (lt < 0) return;
  const up = E.inOut(p(lt, 0, .6));
  if (up > 0) {
    const g = ctx.createLinearGradient(0, 0, W, H); g.addColorStop(0, BLUE_L); g.addColorStop(.5, BLUE); g.addColorStop(1, BLUE_D);
    ctx.save(); ctx.beginPath(); ctx.arc(W / 2, 1040, Math.hypot(W, H) * up, 0, 7); ctx.clip(); ctx.fillStyle = g; ctx.fillRect(0, 0, W, H);
    const sk = (lt * .45) % 1.4, sw = ctx.createLinearGradient(W * (sk - .4), 0, W * (sk + .1), H);
    sw.addColorStop(0, 'rgba(255,255,255,0)'); sw.addColorStop(.5, 'rgba(255,255,255,.10)'); sw.addColorStop(1, 'rgba(255,255,255,0)'); ctx.fillStyle = sw; ctx.fillRect(0, 0, W, H);
    ctx.restore();
  }
  const k = p(lt, .2, .55);
  ctx.save(); ctx.globalAlpha = clamp(k * 3); assembled(W / 2, 600, 190, k, '#fff'); ctx.restore();
  reveal('Haraan', W / 2, 870, 150, 800, '#fff', p(lt, .7, 1.3), 'center');
  // one line per pillar; ActionBoard isn't out yet, so it says so
  [['Events', 'Go out.'], ['Pulse', 'Book a court.'], ['ActionBoard', null]].forEach(([a, b], j) => {
    const rk = p(lt, 1.3 + j * .25, 1.8 + j * .25); if (rk <= 0) return;
    const y = 1030 + j * 96, e = E.out(rk);
    ctx.save(); ctx.globalAlpha = e; ctx.translate((1 - e) * 60, 0);
    const wa = tw(a, 46, 800), wb = b ? tw(b, 38, 600) : 290, x0 = W / 2 - (wa + 28 + wb) / 2 + 17;
    ctx.fillStyle = `rgb(${PILLARS[j].light.map(v => Math.round(lerp(v, 255, .45))).join(',')})`; ctx.beginPath(); ctx.arc(x0 - 34, y - 15, 12, 0, 7); ctx.fill();
    text(a, x0, y, 46, 800, '#fff');
    if (b) text(b, x0 + wa + 28, y, 38, 600, 'rgba(255,255,255,.75)');
    else { rr(x0 + wa + 28, y - 44, 290, 56, 28); ctx.strokeStyle = 'rgba(255,255,255,.7)'; ctx.lineWidth = 2.5; ctx.stroke(); text('COMING SOON', x0 + wa + 173, y - 7, 24, 800, '#fff', 'center', 5); }
    ctx.restore();
  });
  const hk = p(lt, 2.4, 2.9);
  ctx.save(); ctx.globalAlpha = E.out(hk); ctx.translate(0, (1 - E.out(hk)) * 20);
  rr(W / 2 - 330, 1390, 660, 104, 52); ctx.fillStyle = '#fff'; ctx.fill(); text('One app. Three ways to play.', W / 2, 1456, 36, 800, BLUE, 'center'); ctx.restore();
}
''')

open(os.path.join(HERE, 'trio.html'), 'w', encoding='utf-8').write(s)
print('wrote trio.html')
