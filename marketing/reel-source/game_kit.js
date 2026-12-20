// Kit for game.html, copied from trio.html (helpers, UI kit, 3D phone, lifts).
const W = 1080, H = 1920, DURATION = 30, FPS = 30;
const cv = document.getElementById('c');
// `let`: the phone's screen is drawn by the same functions into an offscreen texture.
let ctx = cv.getContext('2d');
const BLUE = '#2563EB', BLUE_L = '#4D8BFF', BLUE_D = '#0A2A93', INK = '#0B1220', MUTE = '#64748B',
      RED = '#EF4444', GREEN = '#16A34A', NAVY = '#060D22', LINE = '#E2E8F0', SOFT = '#F1F5F9';

const clamp = (v, a = 0, b = 1) => Math.max(a, Math.min(b, v));
const p = (t, a, b) => clamp((t - a) / (b - a));
const lerp = (a, b, k) => a + (b - a) * k;
const E = {
  out: k => 1 - Math.pow(1 - k, 3),
  out5: k => 1 - Math.pow(1 - k, 5),
  inOut: k => k < .5 ? 4 * k * k * k : 1 - Math.pow(-2 * k + 2, 3) / 2,
  back: k => { const c1 = 1.9, c3 = c1 + 1; return 1 + c3 * Math.pow(k - 1, 3) + c1 * Math.pow(k - 1, 2); },
};
const font = (w, s) => `${w} ${s}px PJS`;
function rr(x, y, w, h, r) { ctx.beginPath(); ctx.roundRect(x, y, w, h, r); }
function text(s, x, y, size, weight, color, align = 'left', track = 0) {
  ctx.font = font(weight, size); ctx.fillStyle = color; ctx.textAlign = align; ctx.textBaseline = 'alphabetic';
  ctx.letterSpacing = track + 'px'; ctx.fillText(s, x, y); ctx.letterSpacing = '0px';
}
function tw(s, size, weight, track = 0) { ctx.font = font(weight, size); ctx.letterSpacing = track + 'px'; const w = ctx.measureText(s).width; ctx.letterSpacing = '0px'; return w; }
function reveal(s, x, y, size, weight, color, k, align = 'left', track = 0) {
  if (k <= 0) return;
  const e = E.out5(k);
  ctx.save(); ctx.beginPath(); ctx.rect(-W, y - size * 1.05, 3 * W, size * 1.4); ctx.clip();
  ctx.globalAlpha *= clamp(k * 3);
  text(s, x, y + (1 - e) * size * 1.25, size, weight, color, align, track);
  ctx.restore();
}
function shadowed(fn, blur = 50, oy = 18, a = .10) { ctx.save(); ctx.shadowColor = `rgba(15,23,42,${a})`; ctx.shadowBlur = blur; ctx.shadowOffsetY = oy; fn(); ctx.restore(); }
function hMark(cx, cy, hh, color, pieces = null) {
  const hw = hh * 0.8706;
  ctx.save(); ctx.fillStyle = color;
  window.H_PATH.forEach((loop, li) => {
    const o = pieces ? pieces[li] : { dx: 0, dy: 0, r: 0 };
    ctx.save(); ctx.translate(cx + o.dx, cy + o.dy); ctx.rotate(o.r);
    ctx.beginPath();
    loop.forEach((q, i) => { const X = -hw / 2 + q[0] * hh, Y = -hh / 2 + q[1] * hh; i ? ctx.lineTo(X, Y) : ctx.moveTo(X, Y); });
    ctx.closePath(); ctx.fill(); ctx.restore();
  });
  ctx.restore();
}
function brackets(x, y, w, h, len, color, lw = 4) {
  ctx.save(); ctx.strokeStyle = color; ctx.lineWidth = lw; ctx.lineCap = 'round'; ctx.beginPath();
  ctx.moveTo(x, y + len); ctx.lineTo(x, y); ctx.lineTo(x + len, y);
  ctx.moveTo(x + w - len, y); ctx.lineTo(x + w, y); ctx.lineTo(x + w, y + len);
  ctx.moveTo(x + w, y + h - len); ctx.lineTo(x + w, y + h); ctx.lineTo(x + w - len, y + h);
  ctx.moveTo(x + len, y + h); ctx.lineTo(x, y + h); ctx.lineTo(x, y + h - len); ctx.stroke(); ctx.restore();
}
function tick(cx, cy, r) {
  ctx.save(); ctx.fillStyle = BLUE; ctx.beginPath();
  for (let i = 0; i < 16; i++) { const a = i / 16 * Math.PI * 2, rad = i % 2 ? r * .86 : r; ctx.lineTo(cx + Math.cos(a) * rad, cy + Math.sin(a) * rad); }
  ctx.fill(); ctx.strokeStyle = '#fff'; ctx.lineWidth = r * .26; ctx.lineCap = 'round'; ctx.lineJoin = 'round';
  ctx.beginPath(); ctx.moveTo(cx - r * .4, cy + r * .02); ctx.lineTo(cx - r * .1, cy + r * .32); ctx.lineTo(cx + r * .42, cy - r * .3); ctx.stroke(); ctx.restore();
}
// heading() is what match.js expects; the film draws its own titles.
function heading() {}

// ------------------------------------------------------------ app UI kit --
const SW = 556, SH = 1196;      // phone screen in px
function card(x, y, w, h, r = 28, fill = '#fff') { shadowed(() => { rr(x, y, w, h, r); ctx.fillStyle = fill; ctx.fill(); }, 24, 8, .07); }
function chip(x, y, label, on, size = 24) {
  const w = tw(label, size, 700) + 40;
  rr(x, y, w, size + 28, (size + 28) / 2); ctx.fillStyle = on ? BLUE : '#fff'; ctx.fill();
  if (!on) { ctx.strokeStyle = LINE; ctx.lineWidth = 2; ctx.stroke(); }
  text(label, x + 20, y + size + 7, size, 700, on ? '#fff' : INK);
  return w;
}
function button(x, y, w, h, label, press = 0) {
  const s = 1 - press * .04;
  ctx.save(); ctx.translate(x + w / 2, y + h / 2); ctx.scale(s, s);
  rr(-w / 2, -h / 2, w, h, 26); ctx.fillStyle = BLUE; ctx.fill();
  text(label, 0, 11, 30, 700, '#fff', 'center'); ctx.restore();
}
// A finger tap: a soft dot that lands, then a ring that spreads.
function tap(x, y, t0, lt) {
  const k = (lt - t0) / .5;
  if (k < -.25 || k > 1) return;
  ctx.save();
  if (k < .35) { ctx.globalAlpha *= .9 * (1 - Math.abs(k) * 2); ctx.fillStyle = 'rgba(37,99,235,.35)'; ctx.beginPath(); ctx.arc(x, y, 34, 0, 7); ctx.fill(); }
  if (k > 0) { ctx.globalAlpha = 1 - k; ctx.strokeStyle = BLUE; ctx.lineWidth = 4; ctx.beginPath(); ctx.arc(x, y, 30 + k * 60, 0, 7); ctx.stroke(); }
  ctx.restore();
}
const press = (t0, lt) => clamp(1 - Math.abs(lt - t0 - .08) / .12);
function appBar(title, right) {
  text(title, 32, 150, 40, 800, INK);
  if (right) right();
}
function statusBar() {
  text('9:41', 44, 52, 26, 700, INK);
  rr(SW / 2 - 70, 16, 140, 42, 21); ctx.fillStyle = '#000'; ctx.fill();
  ctx.fillStyle = INK; rr(SW - 92, 32, 44, 20, 6); ctx.fill(); rr(SW - 46, 38, 4, 8, 2); ctx.fill();
}
function sportGlyph(cx, cy, r, i) { // simple drawn balls, no emoji
  ctx.save(); ctx.lineWidth = 3; ctx.strokeStyle = BLUE;
  ctx.beginPath(); ctx.arc(cx, cy, r, 0, 7); ctx.stroke();
  ctx.beginPath();
  if (i === 0) { ctx.arc(cx - r * 1.3, cy, r, -.6, .6); ctx.moveTo(cx + r * .3 + r, cy); ctx.arc(cx + r * 1.3, cy, r, Math.PI - .6, Math.PI + .6); }
  else { ctx.moveTo(cx - r, cy); ctx.lineTo(cx + r, cy); ctx.moveTo(cx, cy - r); ctx.lineTo(cx, cy + r); }
  ctx.stroke(); ctx.restore();
}

// ------------------------------------------------------------ the phone --
// The phone is a real object: its face is drawn flat into a texture, then laid onto a
// plane that turns in 3D (strip-sliced perspective), over a stack of metal edge layers
// so it has thickness, with a glass sheen that slides as it turns.
const PW = SW + 44, PH = SH + 44, PADT = 8, TXW = PW + 2 * PADT, TXH = PH + 2 * PADT, DEPTH = 34, FOCAL = 2600;
const faceTex = document.createElement('canvas'); faceTex.width = TXW; faceTex.height = TXH;
const edgeTex = document.createElement('canvas'); edgeTex.width = TXW; edgeTex.height = TXH;
{
  const c = edgeTex.getContext('2d'), g = c.createLinearGradient(0, 0, TXW, 0);
  g.addColorStop(0, '#8C95A6'); g.addColorStop(.12, '#3A4152'); g.addColorStop(.5, '#141925'); g.addColorStop(.88, '#3A4152'); g.addColorStop(1, '#9AA3B4');
  c.beginPath(); c.roundRect(PADT, PADT, PW, PH, 92); c.fillStyle = g; c.fill();
}
function paintFace(screenFn, sheen, sweep = -1) {
  const main = ctx; ctx = faceTex.getContext('2d');
  ctx.setTransform(1, 0, 0, 1, 0, 0); ctx.globalAlpha = 1; ctx.clearRect(0, 0, TXW, TXH);
  ctx.translate(TXW / 2, TXH / 2);
  rr(-PW / 2, -PH / 2, PW, PH, 92); ctx.fillStyle = '#05070C'; ctx.fill();
  const rim = ctx.createLinearGradient(-PW / 2, -PH / 2, PW / 2, PH / 2); rim.addColorStop(0, '#AEB6C4'); rim.addColorStop(.5, '#2A303D'); rim.addColorStop(1, '#8D96A6');
  rr(-PW / 2 + 2, -PH / 2 + 2, PW - 4, PH - 4, 90); ctx.strokeStyle = rim; ctx.lineWidth = 5; ctx.stroke();
  ctx.save(); rr(-SW / 2, -SH / 2, SW, SH, 72); ctx.clip();
  ctx.fillStyle = '#F7F9FC'; ctx.fillRect(-SW / 2, -SH / 2, SW, SH);
  ctx.translate(-SW / 2, -SH / 2); screenFn(); ctx.restore();
  // glass: a broad soft band of light that follows the turn, plus a faint edge glint
  ctx.save(); rr(-SW / 2, -SH / 2, SW, SH, 72); ctx.clip();
  const bx = lerp(-SW * 1.2, SW * 1.2, sheen);
  const sh = ctx.createLinearGradient(bx - 260, -SH / 2, bx + 260, SH / 2);
  sh.addColorStop(0, 'rgba(255,255,255,0)'); sh.addColorStop(.5, 'rgba(255,255,255,.16)'); sh.addColorStop(1, 'rgba(255,255,255,0)');
  ctx.fillStyle = sh; ctx.fillRect(-SW / 2, -SH / 2, SW, SH);
  if (sweep > 0 && sweep < 1) {
    const sx = lerp(-SW * 1.4, SW * 1.4, sweep), a = .28 * Math.sin(Math.PI * sweep);
    const g2 = ctx.createLinearGradient(sx - 120, -SH / 2, sx + 120, SH / 2);
    g2.addColorStop(0, 'rgba(255,255,255,0)'); g2.addColorStop(.5, `rgba(255,255,255,${a})`); g2.addColorStop(1, 'rgba(255,255,255,0)');
    ctx.fillStyle = g2; ctx.fillRect(-SW / 2, -SH / 2, SW, SH);
  }
  ctx.restore();
  ctx = main;
}
// Lay a texture on the turned plane. zl pushes it back along the phone's own axis.
function warp(tex, cx, cy, s, yaw, zl) {
  const N = 110, cs = Math.cos(yaw), sn = Math.sin(yaw);
  const proj = x => { const X = x * cs + zl * sn, Z = -x * sn + zl * cs, k = FOCAL / (FOCAL + Z); return [X * k, k]; };
  let [a, ka] = proj(-TXW * s / 2);
  for (let i = 0; i < N; i++) {
    const [b, kb] = proj(((i + 1) / N - .5) * TXW * s), k = (ka + kb) / 2, h = TXH * s * k;
    ctx.drawImage(tex, i / N * TXW, 0, TXW / N + .5, TXH, cx + a, cy - h / 2, b - a + .8, h);
    a = b; ka = kb;
  }
}
// Screen-space point on the phone's face -> stage point (for things that lift off it).
let PHONE = { cx: W / 2, cy: 1115, s: .9, yaw: 0, roll: 0 };
function onPhone(sx, sy) {
  const { cx, cy, s, yaw, roll } = PHONE;
  const x = (sx - SW / 2) * s, y = (sy - SH / 2) * s;
  const X = x * Math.cos(yaw), Z = -x * Math.sin(yaw), k = FOCAL / (FOCAL + Z);
  const px = X * k, py = y * k;
  return { x: cx + px * Math.cos(roll) - py * Math.sin(roll), y: cy + px * Math.sin(roll) + py * Math.cos(roll), k };
}
function drawPhone(cx, cy, s, roll, yaw, screenFn, sweep = -1) {
  PHONE = { cx, cy, s, yaw, roll };
  paintFace(screenFn, .5 + yaw * 1.6, sweep);
  // the lit screen spills a cool light onto the stage around it
  const sp = ctx.createRadialGradient(cx, cy, 100 * s, cx, cy, 900 * s);
  sp.addColorStop(0, 'rgba(190,212,255,.16)'); sp.addColorStop(1, 'rgba(190,212,255,0)');
  ctx.fillStyle = sp; ctx.fillRect(0, 0, W, H);
  // its reflection in the glossy floor, fading with distance
  const floorY = cy + TXH * s * .5 + 26 * s;
  if (floorY < H) {
    ctx.save(); ctx.translate(0, 2 * floorY); ctx.scale(1, -1); ctx.globalAlpha *= .16;
    ctx.translate(cx, cy); ctx.rotate(-roll); ctx.translate(-cx, -cy);
    warp(faceTex, cx, cy, s, yaw, 0); ctx.restore();
    const fd = ctx.createLinearGradient(0, floorY, 0, floorY + 420);
    fd.addColorStop(0, 'rgba(5,10,26,.2)'); fd.addColorStop(1, 'rgba(5,10,26,1)');
    ctx.fillStyle = fd; ctx.fillRect(0, floorY, W, H - floorY);
  }
  // contact shadow on the stage, then the body's own soft shadow
  ctx.save();
  const sg = ctx.createRadialGradient(cx, cy + TXH * s * .52, 10, cx, cy + TXH * s * .52, TXW * s * .7);
  sg.addColorStop(0, 'rgba(0,0,0,.55)'); sg.addColorStop(1, 'rgba(0,0,0,0)');
  ctx.fillStyle = sg; ctx.beginPath(); ctx.ellipse(cx, cy + TXH * s * .52, TXW * s * .7, 70 * s, 0, 0, 7); ctx.fill();
  ctx.translate(cx, cy); ctx.rotate(roll); ctx.translate(-cx, -cy);
  ctx.shadowColor = 'rgba(0,0,0,.6)'; ctx.shadowBlur = 110; ctx.shadowOffsetY = 60; ctx.shadowOffsetX = -yaw * 300;
  rr(cx - PW * s * .46, cy - PH * s * .46, PW * s * .92, PH * s * .92, 80 * s); ctx.fillStyle = 'rgba(0,0,0,.5)'; ctx.fill();
  ctx.restore();
  ctx.save(); ctx.translate(cx, cy); ctx.rotate(roll); ctx.translate(-cx, -cy);
  for (const f of [1, .8, .6, .4, .2]) warp(edgeTex, cx, cy, s, yaw, DEPTH * s * f);
  warp(faceTex, cx, cy, s, yaw, 0);
  ctx.restore();
}
// Something lifting off the glass toward the camera: it leaves the phone at (sx, sy),
// travels to (tx, ty) growing to `big`, with a shadow that falls further as it rises.
function lift(k, sx, sy, tx, ty, big, tilt, draw) {
  if (k <= 0) return;
  const from = onPhone(sx, sy), e = k;
  // its shadow on the glass: dark and tight as it leaves, softer and further as it rises
  const ce = clamp(e);
  ctx.save(); ctx.filter = `blur(${10 + 26 * ce}px)`; ctx.globalAlpha *= .26 * (1 - .6 * ce);
  ctx.fillStyle = '#0B1220'; ctx.beginPath(); ctx.ellipse(from.x + 30 * ce, from.y + 45 * ce, 100 * PHONE.s * (1 + .4 * ce), 64 * PHONE.s * (1 + .4 * ce), 0, 0, 7); ctx.fill();
  ctx.restore();
  const x = lerp(from.x, tx, e), y = lerp(from.y, ty, e), s = lerp(PHONE.s * from.k, big, e);
  ctx.save(); ctx.translate(x, y); ctx.rotate(tilt * e); ctx.scale(s, s);
  ctx.shadowColor = `rgba(0,0,0,${.25 + .35 * ce})`; ctx.shadowBlur = 20 + 80 * ce; ctx.shadowOffsetY = 10 + 70 * ce; ctx.shadowOffsetX = -20 * ce;
  draw();
  ctx.restore();
}
// A tap you can feel: the whole phone kicks a few pixels and settles.
function shake(lt, taps) {
  let x = 0, y = 0, r = 0;
  for (const [t0, amp] of taps) {
    const d = lt - t0; if (d < 0 || d > .45) continue;
    const e = amp * Math.exp(-d * 12);
    x += e * Math.sin(d * 95) * 7; y += e * Math.cos(d * 80) * 4; r += e * Math.sin(d * 70) * .006;
  }
  return { x, y, r };
}

// ---------------------------------------------------------------- lifts --
// When something lifts off the glass, its place on the screen empties: one object, not two.
const LIFT = { PASS: [.7, 1.2, 2.35, 2.85], BOOKED: [.9, 1.3, 2.0, 2.4], SCORE: [.7, 1.05, 1.25, 1.5], LIVE: [1.3, 1.75, 3.35, 3.75], TOLD: [1.75, 2.1, 2.6, 2.95],
               CAMERAS: [1.45, 1.8, 2.55, 2.9], AWARDS: [.5, 1.0, 2.5, 2.95], FRIENDS: [.8, 1.2, 2.5, 2.9] };
// springs in (overshoots a touch and settles), eases out
const spring01 = x => x <= 0 ? 0 : 1 - Math.exp(-5.5 * x) * Math.cos(7 * x);
function liftSpring(word, lt) { const a = LIFT[word]; return a ? spring01((lt - a[0]) / (a[1] - a[0])) * (1 - E.inOut(p(lt, a[2], a[3]))) : 0; }
function liftEnv(word, lt) { return clamp(liftSpring(word, lt)); }
function reveal2(s, x, y, size, weight, color, kin, kout, align = 'left', track = 0) {
  if (kin <= 0 || kout >= 1) return;
  const off = (1 - E.out5(kin)) * size * 1.25 - E.inOut(kout) * size * 1.25;
  ctx.save(); ctx.beginPath(); ctx.rect(-W, y - size * 1.05, 3 * W, size * 1.4); ctx.clip();
  ctx.globalAlpha *= clamp(kin * 3) * (1 - kout * kout);
  text(s, x, y + off, size, weight, color, align, track); ctx.restore();
}
