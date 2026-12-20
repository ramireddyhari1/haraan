// Match centre + umpire scenes. A port of the app's UmpireSignal.kt (same poses, colours
// and proportions) and the LiveScoreCard hero from CrexUI.kt.

// ------------------------------------------------------------- umpire --
const U = {
  Skin: '#F4A169', SkinShade: '#E2874F', Hair: '#1E2A44', Shirt: '#F8F9FB', ShirtShade: '#DADFE6',
  ShirtLine: '#C3CAD4', Hat: '#F8F9FB', HatShade: '#D6DCE3', HatBand: '#1E3A5F',
};
const REST = { lU: 100, lF: 92, rU: 80, rF: 88 };
const POSES = {
  STAND: REST, LEG_BYE: REST,
  FOUR: { ...REST, lU: 84, lF: 2 },
  SIX: { lU: -114, lF: -100, rU: -66, rF: -80 },
  OUT: { ...REST, rU: -60, rF: -86 },
  BYE: { ...REST, rU: -62, rF: -90 },
  WIDE: { lU: 178, lF: 182, rU: 2, rF: -2 },
  NO_BALL: { ...REST, rU: 4, rF: 0 },
};
const CAPTION = { FOUR: 'FOUR', SIX: 'SIX', OUT: 'OUT', WIDE: 'WIDE', NO_BALL: 'NO BALL', BYE: 'BYE', LEG_BYE: 'LEG BYE' };
function callOf(b) {
  b = b.toUpperCase();
  if (b.includes('WD')) return 'WIDE';
  if (b.includes('NB')) return 'NO_BALL';
  if (b.includes('LB')) return 'LEG_BYE';
  if (b.startsWith('W')) return 'OUT';
  if (b.endsWith('B')) return 'BYE';
  if (b === '4') return 'FOUR';
  if (b === '6') return 'SIX';
  return 'STAND';
}
const spring = k => k <= 0 ? 0 : 1 - Math.exp(-6 * k) * Math.cos(8 * k);

// Pose, rise and finger for a signal [s] seconds after the umpire starts to come up.
function umpireState(call, s) {
  const target = POSES[call];
  const rise = 1 - spring(s / .4);
  const ka = spring((s - .3) / .35);
  const pose = {};
  for (const k in REST) pose[k] = lerp(REST[k], target[k], ka);
  const s1 = s - .65;
  let finger = 0, lift = 0;
  if (call === 'FOUR' && s1 > 0 && s1 < 1.38) pose.lF += -20 * Math.sin(s1 / .46 * Math.PI * 2);
  if (call === 'SIX' && s1 > 0 && s1 < 1) lift = Math.sin(Math.PI * ((s1 / .5) % 1));
  if (call === 'OUT') finger = E.inOut(clamp(s1 / .26));
  return { rise, pose, finger, lift };
}

function cap(c, a, b, w, col) {
  c.strokeStyle = col; c.lineWidth = w; c.lineCap = 'round';
  c.beginPath(); c.moveTo(a.x, a.y); c.lineTo(b.x, b.y); c.stroke();
}
const V = (x, y) => ({ x, y });
const dirOf = deg => { const r = deg * Math.PI / 180, d = V(Math.cos(r), Math.sin(r)); return [d, V(-d.y, d.x)]; };
function rrect(c, x, y, w, h, r) { c.beginPath(); c.roundRect(x, y, w, h, r); }

function hand(c, wr, deg, open, finger, thumbSide, unit) {
  c.save(); c.translate(wr.x, wr.y); c.rotate((deg + 90) * Math.PI / 180); c.translate(-wr.x, -wr.y);
  const palmW = unit * 1.25, palmH = unit * 1.05, palmTop = wr.y - palmH * .95;
  if (open) {
    const fw = unit * .27, gaps = [-.36, -.12, .12, .36], lens = [.62, .78, .74, .58];
    gaps.forEach((g, i) => { const x = wr.x + g * palmW; cap(c, V(x, palmTop + unit * .2), V(x + g * unit * .25, palmTop - unit * lens[i]), fw, U.Skin); });
    cap(c, V(wr.x + thumbSide * palmW * .35, wr.y - palmH * .35), V(wr.x + thumbSide * palmW * .85, wr.y - palmH * .85), unit * .3, U.Skin);
    rrect(c, wr.x - palmW / 2, palmTop, palmW, palmH, unit * .35); c.fillStyle = U.Skin; c.fill();
    cap(c, V(wr.x - palmW * .32, palmTop + unit * .2), V(wr.x + palmW * .32, palmTop + unit * .2), unit * .07, U.SkinShade);
  } else {
    rrect(c, wr.x - palmW / 2, wr.y - palmH * .9, palmW, palmH * .95, unit * .45); c.fillStyle = U.Skin; c.fill();
    cap(c, V(wr.x - palmW * .3, wr.y - palmH * .55), V(wr.x + palmW * .3, wr.y - palmH * .55), unit * .07, U.SkinShade);
    if (finger > 0) { const x = wr.x - palmW * .22; cap(c, V(x, wr.y - palmH * .8), V(x, wr.y - palmH * .8 - unit * 1.1 * finger), unit * .3, U.Skin); }
  }
  c.restore();
}

function drawFlatUmpire(c, w, fh, pose, fingerUp) {
  const cx = w / 2, shoulderHalf = w * .30, neckHalf = w * .055, neckBaseY = fh * .56, shoulderY = fh * .60, waistHalf = w * .25;
  c.fillStyle = U.SkinShade; c.fillRect(cx - neckHalf, fh * .46, neckHalf * 2, neckBaseY - fh * .46 + fh * .04);
  const body = inset => {
    c.beginPath();
    c.moveTo(cx - neckHalf * 1.4, neckBaseY);
    c.quadraticCurveTo(cx - shoulderHalf * .6, neckBaseY + fh * .005, cx - shoulderHalf + w * .05 + inset, shoulderY);
    c.lineTo(cx - shoulderHalf + w * .04 + inset, shoulderY + fh * .30);
    c.lineTo(cx - waistHalf + inset, fh * 1.1);
    c.lineTo(cx + waistHalf - inset, fh * 1.1);
    c.lineTo(cx + shoulderHalf - w * .04 - inset, shoulderY + fh * .30);
    c.lineTo(cx + shoulderHalf - w * .05 - inset, shoulderY);
    c.quadraticCurveTo(cx + shoulderHalf * .6, neckBaseY + fh * .005, cx + neckHalf * 1.4, neckBaseY);
    c.closePath();
  };
  body(0); c.fillStyle = U.ShirtShade; c.fill();
  body(w * .045); c.fillStyle = U.Shirt; c.fill();

  const upperLen = w * .20, foreLen = w * .24, armW = w * .10, sleeveR = w * .085, unit = w * .07;
  const jL = V(cx - shoulderHalf + sleeveR, shoulderY + fh * .05), jR = V(cx + shoulderHalf - sleeveR, shoulderY + fh * .05);
  const skin = (j, uD, fD, finger, thumbSide) => {
    const [u] = dirOf(uD), [f] = dirOf(fD);
    const el = V(j.x + u.x * upperLen, j.y + u.y * upperLen), wr = V(el.x + f.x * foreLen, el.y + f.y * foreLen);
    cap(c, j, el, armW, U.Skin); cap(c, el, wr, armW * .88, U.Skin);
    hand(c, wr, fD, u.y < .4 && finger === 0, finger, thumbSide, unit);
  };
  const sleeve = (j, uD, shadeSide) => {
    const [u, n] = dirOf(uD), hem = V(j.x + u.x * upperLen * .55, j.y + u.y * upperLen * .55), hemHalf = sleeveR * 1.02;
    const shape = (h0, h1, shift) => {
      const s = V(n.x * shift, n.y * shift);
      c.beginPath();
      c.moveTo(j.x + n.x * h0 + s.x, j.y + n.y * h0 + s.y); c.lineTo(hem.x + n.x * h1 + s.x, hem.y + n.y * h1 + s.y);
      c.lineTo(hem.x - n.x * h1 + s.x, hem.y - n.y * h1 + s.y); c.lineTo(j.x - n.x * h0 + s.x, j.y - n.y * h0 + s.y); c.closePath();
    };
    c.fillStyle = U.Shirt; c.beginPath(); c.arc(j.x, j.y, sleeveR, 0, 7); c.fill();
    shape(sleeveR, hemHalf, 0); c.fillStyle = U.ShirtShade; c.fill();
    shape(sleeveR * .72, hemHalf * .72, -shadeSide * sleeveR * .28); c.fillStyle = U.Shirt; c.fill();
  };
  skin(jL, pose.lU, pose.lF, 0, 1); skin(jR, pose.rU, pose.rF, fingerUp, -1);
  sleeve(jL, pose.lU, 1); sleeve(jR, pose.rU, -1);

  const collarY = neckBaseY - fh * .005;
  c.fillStyle = U.SkinShade; c.beginPath(); c.moveTo(cx - neckHalf * 1.1, collarY); c.lineTo(cx, collarY + fh * .07); c.lineTo(cx + neckHalf * 1.1, collarY); c.closePath(); c.fill();
  const pT = collarY + fh * .065;
  c.fillStyle = U.ShirtLine; c.fillRect(cx - w * .028, pT, w * .056, fh * .17);
  c.fillStyle = U.Shirt; c.fillRect(cx - w * .022, pT, w * .044, fh * .165);
  c.fillStyle = U.ShirtLine;
  for (const yy of [.05, .12]) { c.beginPath(); c.arc(cx, pT + fh * yy, w * .011, 0, 7); c.fill(); }
  const collar = side => {
    const path = dy => { c.beginPath(); c.moveTo(cx + side * neckHalf * 1.25, collarY - fh * .015 + dy); c.lineTo(cx + side * w * .135, collarY + fh * .03 + dy); c.lineTo(cx + side * w * .03, collarY + fh * .085 + dy); c.lineTo(cx + side * neckHalf * .55, collarY + fh * .01 + dy); c.closePath(); };
    path(fh * .012); c.fillStyle = U.ShirtShade; c.fill(); path(0); c.fillStyle = U.Shirt; c.fill();
  };
  collar(-1); collar(1);
  // brand H on the chest
  const logoH = fh * .085, hw = logoH * .8706, ox = cx + w * .10, oy = shoulderY + fh * .085;
  c.fillStyle = BLUE; c.beginPath();
  for (const loop of window.H_PATH) { loop.forEach((q, i) => { const X = ox + q[0] * logoH, Y = oy + q[1] * logoH; i ? c.lineTo(X, Y) : c.moveTo(X, Y); }); c.closePath(); }
  c.fill();

  const faceW = w * .21, faceTop = fh * .24, faceH = fh * .26;
  rrect(c, cx - faceW * .62, faceTop, faceW * 1.24, faceH * .62, faceW * .3); c.fillStyle = U.Hair; c.fill();
  c.fillStyle = U.Skin;
  for (const ex of [cx - faceW / 2 - w * .03, cx + faceW / 2 - w * .03]) { c.beginPath(); c.ellipse(ex + w * .03, faceTop + faceH * .53, w * .03, faceH * .13, 0, 0, 7); c.fill(); }
  c.beginPath(); c.roundRect(cx - faceW / 2, faceTop + faceH * .08, faceW, faceH * .92, [faceW * .5]); c.fill();

  const brimY = faceTop + faceH * .16, brimHalf = w * .31;
  const brim = dy => { c.beginPath(); c.moveTo(cx - brimHalf, brimY + fh * .02 + dy); c.quadraticCurveTo(cx, brimY - fh * .05 + dy, cx + brimHalf, brimY + fh * .02 + dy); c.quadraticCurveTo(cx, brimY + fh * .055 + dy, cx - brimHalf, brimY + fh * .02 + dy); c.closePath(); };
  brim(fh * .016); c.fillStyle = U.HatShade; c.fill(); brim(0); c.fillStyle = U.Hat; c.fill();
  const cB = brimY - fh * .005, cT = brimY - fh * .15, hB = w * .14, hT = w * .115;
  const crown = () => { c.beginPath(); c.moveTo(cx - hB, cB); c.lineTo(cx - hT, cT + fh * .03); c.quadraticCurveTo(cx - hT, cT, cx - hT + w * .03, cT); c.lineTo(cx + hT - w * .03, cT); c.quadraticCurveTo(cx + hT, cT, cx + hT, cT + fh * .03); c.lineTo(cx + hB, cB); c.closePath(); };
  crown(); c.fillStyle = U.Hat; c.fill();
  c.save(); c.beginPath(); c.rect(cx + hT * .45, 0, w, fh); c.clip(); crown(); c.fillStyle = U.HatShade; c.fill(); c.restore();
  const bt = cB - fh * .045;
  c.fillStyle = U.HatBand; c.beginPath(); c.moveTo(cx - hB, cB); c.lineTo(cx - hB + w * .008, bt); c.lineTo(cx + hB - w * .008, bt); c.lineTo(cx + hB, cB); c.closePath(); c.fill();
}

const offs = {};
// The umpire in a w×h slot, standing on a floor line with his fading reflection.
function umpireSlot(x, y, w, h, st, t) {
  const key = w + 'x' + h;
  if (!offs[key]) { const o = document.createElement('canvas'); o.width = w; o.height = h; offs[key] = o; }
  const o = offs[key], c = o.getContext('2d');
  c.setTransform(1, 0, 0, 1, 0, 0); c.globalCompositeOperation = 'source-over'; c.clearRect(0, 0, w, h);
  const floorY = h * .76, den = w / 100;
  const breath = .5 + .5 * Math.sin(t * Math.PI / 1.8);
  const dy = floorY * .07 + st.rise * floorY * 1.02 + breath * .7 * den - st.lift * 5 * den;
  c.save(); c.beginPath(); c.rect(0, 0, w, floorY); c.clip(); c.translate(0, dy); drawFlatUmpire(c, w, floorY, st.pose, st.finger); c.restore();
  c.save(); c.beginPath(); c.rect(0, floorY, w, h - floorY); c.clip(); c.translate(0, floorY); c.scale(1, -1); c.translate(0, -floorY); c.translate(0, dy); drawFlatUmpire(c, w, floorY, st.pose, st.finger); c.restore();
  c.globalCompositeOperation = 'destination-in';
  const g = c.createLinearGradient(0, 0, 0, h), f = floorY / h;
  g.addColorStop(0, '#000'); g.addColorStop(f, '#000'); g.addColorStop(f + .001, 'rgba(0,0,0,.32)'); g.addColorStop(1, 'rgba(0,0,0,0)');
  c.fillStyle = g; c.fillRect(0, 0, w, h);
  c.globalCompositeOperation = 'source-over';
  c.strokeStyle = 'rgba(15,42,92,.14)'; c.lineWidth = den; c.beginPath(); c.moveTo(w * .08, floorY); c.lineTo(w * .92, floorY); c.stroke();
  ctx.drawImage(o, x, y);
}

// Umpire through a run of deliveries: each new ball he sinks, waits out the card's flash
// on a 4/6/W, then comes up with the signal.
function umpireRun(balls, lt) {
  let i = -1; while (i + 1 < balls.length && balls[i + 1].t <= lt) i++;
  if (i < 0) return { st: { rise: 0, pose: REST, finger: 0, lift: 0 }, call: 'STAND', ball: null };
  const b = balls[i], call = callOf(b.b), held = ['FOUR', 'SIX', 'OUT'].includes(call) && b.hold !== false;
  const up = b.t + (held ? 1.0 : 0) + .2;
  if (lt < b.t + .2 && i > 0) {
    const pv = balls[i - 1], pc = callOf(pv.b), pheld = ['FOUR', 'SIX', 'OUT'].includes(pc) && pv.hold !== false;
    const st = umpireState(pc, b.t - (pv.t + (pheld ? 1 : 0) + .2));
    st.rise = Math.max(st.rise, E.inOut(p(lt, b.t, b.t + .2)));
    return { st, call, ball: b };
  }
  if (lt < up) return { st: { rise: 1, pose: REST, finger: 0, lift: 0 }, call, ball: b };
  return { st: umpireState(call, lt - up), call, ball: b };
}

// ------------------------------------------------------ match centre --
const HERO_INK = '#0F2A5C', HAIR = '#CFDDF6';
const MBALLS = [{ t: .8, b: '1' }, { t: 1.3, b: '4' }, { t: 3.9, b: '6' }];
const ballInk = b => b === '4' ? BLUE : b === '6' ? '#15803D' : b.startsWith('W') ? '#D62828' : (b === '•' || b === '0') ? '#94A3B8' : '#0F172A';
const FLASH = { FOUR: '37,99,235', SIX: '21,128,61', OUT: '214,40,40' };

function crestC(x, y, r, code) {
  ctx.fillStyle = '#fff'; ctx.beginPath(); ctx.arc(x, y, r, 0, 7); ctx.fill();
  ctx.strokeStyle = '#CBD5E1'; ctx.lineWidth = 3; ctx.stroke();
  text(code, x, y + r * .3, r * .78, 800, BLUE, 'center');
}
function ribbon(x, y, w, h, band, r, word, col, phase) {
  ctx.save();
  ctx.beginPath(); ctx.roundRect(x, y, w, h, r); ctx.roundRect(x + band, y + band, w - 2 * band, h - 2 * band, r - band); ctx.clip('evenodd');
  const row = (ox, oy, len, ang, dir) => {
    ctx.save(); ctx.translate(ox, oy); ctx.rotate(ang);
    ctx.font = font(800, 20); if ('letterSpacing' in ctx) ctx.letterSpacing = '4px';
    const ww = ctx.measureText(word).width + 90;
    let s = -((phase * dir * 180) % ww + ww) % ww - ww;
    for (; s < len + ww; s += ww) {
      ctx.fillStyle = col; ctx.textAlign = 'left'; ctx.fillText(word, s, 7);
      hMark(s + ww - 45, 0, 20, col);
    }
    if ('letterSpacing' in ctx) ctx.letterSpacing = '0px';
    ctx.restore();
  };
  row(x, y + band / 2, w, 0, 1);
  row(x + w, y + h - band / 2, w, Math.PI, 1);
  row(x + w - band / 2, y, h, Math.PI / 2, 1);
  row(x + band / 2, y + h, h, -Math.PI / 2, 1);
  ctx.restore();
}

function sMatch(lt) {
  heading(lt, '01  —  MATCH CENTRE', 'Every ball, live.', 'The match page, like on TV.');
  const kin = E.out(p(lt, .25, .85));
  ctx.save(); ctx.translate(0, (1 - kin) * 120); ctx.globalAlpha *= kin;

  // which ball we are on
  let n = 0; while (n < MBALLS.length && MBALLS[n].t <= lt) n++;
  const last = n ? MBALLS[n - 1] : null, call = last ? callOf(last.b) : 'STAND';
  let runs = 142, wk = 4, rollFrom = 142;
  for (let i = 0; i < n; i++) { rollFrom = runs; runs += parseInt(MBALLS[i].b) || 0; }
  const shownRuns = last ? Math.round(lerp(rollFrom, runs, E.inOut(p(lt, last.t, last.t + .55)))) : runs;
  const balls = 96 + n, need = 175 - runs;

  // flash: two quick blinks then a fade, as LiveScoreCard does
  let pulse = 0;
  if (last && FLASH[call]) {
    const d = lt - last.t;
    pulse = d < .08 ? d / .08 : d < .25 ? lerp(1, .3, (d - .08) / .17) : d < .35 ? lerp(.3, 1, (d - .25) / .1) : d < 1 ? lerp(1, 0, E.inOut((d - .35) / .65)) : 0;
  }

  const X = 56, Y = 600, Wd = W - 112, Hd = 880, band = 40, R = 52;
  shadowed(() => { rr(X, Y, Wd, Hd, R); ctx.fillStyle = '#fff'; ctx.fill(); }, 60, 24, .10);
  ctx.strokeStyle = '#E2E8F0'; ctx.lineWidth = 2; rr(X, Y, Wd, Hd, R); ctx.stroke();
  const word = pulse > 0 || (last && FLASH[call]) ? CAPTION[call] === 'OUT' ? 'WICKET' : CAPTION[call] : 'HARAAN  LIVE';
  const wcol = call === 'SIX' && last ? '#16A34A' : call === 'FOUR' && last ? BLUE : call === 'OUT' && last ? '#D62828' : 'rgba(100,116,139,.55)';
  ribbon(X, Y, Wd, Hd, band, R, word, wcol, lt);

  // the hero: pale blue wash, pops 2% on a flash
  const hx = X + band, hy = Y + band, hw = Wd - 2 * band, hh = Hd - 2 * band, s = 1 + pulse * .02;
  ctx.save(); ctx.translate(hx + hw / 2, hy + hh / 2); ctx.scale(s, s); ctx.translate(-(hx + hw / 2), -(hy + hh / 2));
  const g = ctx.createLinearGradient(hx, hy, hx + hw, hy + hh); g.addColorStop(0, '#F3F7FF'); g.addColorStop(1, '#E2ECFE');
  rr(hx, hy, hw, hh, R - band); ctx.fillStyle = g; ctx.fill();
  ctx.strokeStyle = HAIR; ctx.lineWidth = 2; ctx.stroke();

  const px = hx + 44;
  text('T20  ·  2ND INNINGS', px, hy + 66, 22, 700, 'rgba(15,42,92,.72)', 'left', 3);
  text('Toss: WAR chose to bowl', hx + hw - 44, hy + 66, 24, 500, 'rgba(15,42,92,.72)', 'right');

  crestC(px + 30, hy + 140, 30, 'STR');
  text('STR', px + 76, hy + 152, 34, 700, HERO_INK, 'left', 1);
  text('·  batting', px + 160, hy + 150, 26, 500, 'rgba(15,42,92,.6)');
  text(String(shownRuns), px, hy + 300, 140, 800, HERO_INK, 'left', -4);
  ctx.font = font(800, 140); if ('letterSpacing' in ctx) ctx.letterSpacing = '-4px';
  const rw = ctx.measureText(String(shownRuns)).width; if ('letterSpacing' in ctx) ctx.letterSpacing = '0px';
  text('/' + wk, px + rw + 6, hy + 286, 56, 800, 'rgba(15,42,92,.55)');
  text(`(${Math.floor(balls / 6)}.${balls % 6})`, px + rw + 90, hy + 280, 32, 600, 'rgba(15,42,92,.75)');
  const crr = (runs / (balls / 6)).toFixed(2);
  ctx.font = font(600, 24);
  text('CRR', px, hy + 350, 24, 600, 'rgba(15,42,92,.62)', 'left', 1);
  text(crr, px + 62, hy + 350, 24, 700, HERO_INK);
  text('NEED', px + 160, hy + 350, 24, 600, 'rgba(15,42,92,.62)', 'left', 1);
  text(`${need} off ${120 - balls}`, px + 238, hy + 350, 24, 700, HERO_INK);

  // umpire for the last ball, caption under him
  const ux = hx + hw - 30 - 320, uy = hy + 50;
  const st = umpireRun(MBALLS, lt);
  umpireSlot(Math.round(ux), Math.round(uy), 320, 360, st.st, lt);
  const cpt = !last ? 'LAST BALL' : CAPTION[call] || (last.b === '1' ? '1 RUN' : last.b + ' RUNS');
  text(cpt, ux + 160, uy + 350, 34, 800, HERO_INK, 'center', 5);

  ctx.fillStyle = 'rgba(15,42,92,.16)'; ctx.fillRect(px, hy + 420, hw - 88, 2);
  crestC(px + 20, hy + 482, 20, 'W');
  text('WAR', px + 54, hy + 492, 28, 600, 'rgba(15,42,92,.82)', 'left', 1);
  text('174/8 (20)', hx + hw - 44, hy + 492, 28, 600, 'rgba(15,42,92,.85)', 'right');

  text('THIS OVER', px, hy + 586, 20, 700, 'rgba(15,42,92,.6)', 'left', 3);
  const over = ['•', '2', ...MBALLS.slice(0, n).map(b => b.b)];
  for (let i = 0; i < 6; i++) {
    const bx = px + 210 + i * 76, by = hy + 579, b = over[i];
    if (!b) { ctx.strokeStyle = 'rgba(15,42,92,.28)'; ctx.lineWidth = 2; ctx.beginPath(); ctx.arc(bx, by, 28, 0, 7); ctx.stroke(); continue; }
    const pop = i >= 2 ? E.back(p(lt, MBALLS[i - 2].t, MBALLS[i - 2].t + .3)) : 1;
    const ink = ballInk(b), bd = b === '4' || b === '6' || b.startsWith('W');
    ctx.save(); ctx.translate(bx, by); ctx.scale(pop, pop);
    ctx.fillStyle = '#fff'; ctx.beginPath(); ctx.arc(0, 0, 28, 0, 7); ctx.fill();
    ctx.strokeStyle = bd ? ink : HAIR; ctx.lineWidth = bd ? 4 : 2; ctx.stroke();
    text(b, 0, 10, 28, 700, ink, 'center');
    ctx.restore();
  }
  // batters
  ctx.fillStyle = 'rgba(15,42,92,.16)'; ctx.fillRect(px, hy + 650, hw - 88, 2);
  const sr = n >= 2 ? 48 + (n >= 3 ? 10 : 4) : 48;
  text(`Arjun R*   ${sr} (${29 + n})`, px, hy + 714, 28, 700, HERO_INK);
  text('Rahul K   22 (17)', hx + hw - 44, hy + 714, 28, 500, 'rgba(15,42,92,.7)', 'right');
  if (pulse > 0) { rr(hx, hy, hw, hh, R - band); ctx.fillStyle = `rgba(${FLASH[call]},${pulse * .42})`; ctx.fill(); }
  ctx.restore();

  // the page's tabs under the hero
  const tabs = ['Live', 'Scorecard', 'Insights', 'MVP'];
  let tx = 84;
  tabs.forEach((tb, i) => {
    ctx.font = font(700, 30); const tw = ctx.measureText(tb).width;
    text(tb, tx, Y + Hd + 74, 30, 700, i === 0 ? BLUE : MUTE);
    if (i === 0) { rr(tx, Y + Hd + 92, tw, 6, 3); ctx.fillStyle = BLUE; ctx.fill(); }
    tx += tw + 60;
  });
  ctx.restore();
}

// --------------------------------------------------------- umpire stage --
const UBALLS = [{ t: .2, b: 'W', hold: false }, { t: 1.45, b: 'WD' }, { t: 2.7, b: '6', hold: false }];
function sUmpire(lt) {
  heading(lt, '02  —  UMPIRE CALLS', 'Every call.', 'The umpire signals each ball, like on a ground.');
  const st = umpireRun(UBALLS, lt);
  const w = 620, h = 760, x = (W - w) / 2, y = 600;
  const g = ctx.createRadialGradient(W / 2, y + h * .55, 30, W / 2, y + h * .55, 520);
  g.addColorStop(0, 'rgba(37,99,235,.10)'); g.addColorStop(1, 'rgba(37,99,235,0)');
  ctx.fillStyle = g; ctx.fillRect(0, y - 100, W, h + 200);
  umpireSlot(x, y, w, h, st.st, lt);
  const lbl = st.ball ? CAPTION[st.call] : '';
  const kk = st.ball ? E.back(p(lt, st.ball.t + .5, st.ball.t + .8)) : 0;
  if (kk > 0) {
    ctx.save(); ctx.translate(W / 2, y + h + 20); ctx.scale(kk, kk);
    text(lbl, 0, 0, 96, 800, st.call === 'OUT' ? '#D62828' : st.call === 'SIX' ? '#15803D' : INK, 'center', 8);
    ctx.restore();
  }
  // the signals he knows, current one lit
  const chips = ['FOUR', 'SIX', 'OUT', 'WIDE', 'NO BALL', 'BYE'];
  ctx.font = font(700, 22);
  const widths = chips.map(c => ctx.measureText(c).width + 48 + 2 * 3 * c.length / 2);
  const total = widths.reduce((a, b) => a + b, 0) + 14 * (chips.length - 1);
  let cx = (W - total) / 2;
  chips.forEach((c, i) => {
    const on = lbl === c;
    rr(cx, 1470, widths[i], 58, 29); ctx.fillStyle = on ? BLUE : '#fff'; ctx.fill();
    if (!on) { ctx.strokeStyle = '#E2E8F0'; ctx.lineWidth = 2; ctx.stroke(); }
    text(c, cx + widths[i] / 2, 1507, 22, 700, on ? '#fff' : MUTE, 'center', 2);
    cx += widths[i] + 14;
  });
}
