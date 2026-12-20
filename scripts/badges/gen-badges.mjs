// Haraan cricket badge art: one SVG per (tier, icon), drawn as a faceted metal emblem —
// an 8-point star with light/dark facets, crossed bats, gems, a cricket-ball medallion with
// an embossed icon, a ribbon with a gem plaque, and a crown or gem on top for the high tiers.
//
//   node scripts/badges/gen-badges.mjs preview      → out/preview.html (every tier)
//   node scripts/badges/gen-badges.mjs svgs         → out/svg/<tier>_<icon>.svg
//
// render-badges.ps1 / the README next to this file turn the SVGs into the app's WebP files.

import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = dirname(fileURLToPath(import.meta.url));
const C = { x: 120, y: 116 };
const rad = (d) => (d * Math.PI) / 180;
const P = (r, a) => [C.x + r * Math.cos(rad(a)), C.y + r * Math.sin(rad(a))];
const f = (n) => Math.round(n * 100) / 100;
const pts = (...ps) => ps.map(([x, y]) => `${f(x)},${f(y)}`).join(' ');

const hex = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16));
const toHex = (c) => '#' + c.map((v) => Math.max(0, Math.min(255, Math.round(v))).toString(16).padStart(2, '0')).join('');
const mix = (a, b, t) => toHex(hex(a).map((v, i) => v + (hex(b)[i] - v) * t));
// A metal ramp: 0 = deepest shadow, 1 = specular white-hot.
const metal = (m, t) => (t < 0.5 ? mix(m.dark, m.mid, t * 2) : t < 0.85 ? mix(m.mid, m.light, (t - 0.5) / 0.35) : mix(m.light, '#ffffff', (t - 0.85) / 0.3));

const LIGHT = -125; // light from the top left
const shade = (normal) => 0.5 + 0.5 * Math.cos(rad(normal - LIGHT));

export const TIERS = {
  bronze: {
    metal: { dark: '#3d1c0a', mid: '#9c5427', light: '#f6b77f' },
    face: ['#9a4d22', '#3a1707'], seam: '#f3d2b0',
    gem: ['#ffe0a0', '#e8901f', '#7a3d05'], ribbon: ['#9c5427', '#4a210b'], top: null, rays: false,
  },
  silver: {
    metal: { dark: '#2e3644', mid: '#8e99a8', light: '#f2f6fb' },
    face: ['#33598f', '#0b1830'], seam: '#dfe8f5',
    gem: ['#b8dcff', '#3277e0', '#0b2b6a'], ribbon: ['#3c66ad', '#162b55'], top: null, rays: false,
  },
  gold: {
    metal: { dark: '#4a2c00', mid: '#c28a0e', light: '#ffd965' },
    face: ['#c4232e', '#3a0408'], seam: '#ffe9c4',
    gem: ['#ff9a9a', '#d61f2c', '#55040c'], ribbon: ['#c8343e', '#560a12'], top: 'gem', rays: false,
  },
  platinum: {
    metal: { dark: '#36424f', mid: '#b3c2d1', light: '#ffffff' },
    face: ['#1680c2', '#03223c'], seam: '#e4f6ff',
    gem: ['#eafcff', '#6fd0f2', '#135f8a'], ribbon: ['#1d7fc0', '#08375b'], top: 'crown', rays: false,
  },
  legend: {
    metal: { dark: '#4a2a00', mid: '#cf9612', light: '#ffdf70' },
    face: ['#8f3ff2', '#1b0640'], seam: '#f6e6ff',
    gem: ['#ffc2f2', '#c436dc', '#45076a'], ribbon: ['#8d4ef2', '#33107a'], top: 'crown', rays: true,
  },
};

export const ICONS = {
  bat: 'M14.5 3.5l6 6L10 20H7v-3zM7 17l-3.5 3.5',
  ball: 'M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18zM8 5c2 4.5 2 9.5 0 14M16 5c-2 4.5-2 9.5 0 14',
  stumps: 'M7 7v13M12 7v13M17 7v13M6 4.5h5M13 4.5h5',
  flame: 'M12 3c1 4 5 5 5 10a5 5 0 0 1-10 0c0-3 2-4 2-6c1 1 2 2 2 3c1-2 1-4 1-7z',
  bolt: 'M13 2L5 14h6l-1 8l8-12h-6z',
  target: 'M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18zM12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8zM12 11.5v1',
  crown: 'M3 8l4.5 4L12 5l4.5 7L21 8l-2 11H5z',
  gloves: 'M12 2.5a4 4 0 1 0 0 8a4 4 0 1 0 0-8zM3 11.5c1 4.5 4.5 8 9 8s8-3.5 9-8M7.5 13.5l1 2M16.5 13.5l-1 2',
  launch: 'M5 19L19 5M9 5h10v10',
  star: 'M12 3l2.7 5.6l6.1.9l-4.4 4.3l1 6.1L12 17l-5.4 2.9l1-6.1L3.2 9.5l6.1-.9z',
  trophy: 'M7 4h10v5a5 5 0 0 1-10 0zM7 6H4v1a3 3 0 0 0 3 3M17 6h3v1a3 3 0 0 1-3 3M12 14v4M8 21h8',
  clock: 'M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18zM12 7v5l3 3',
};

/**
 * The medallion's centrepiece: solid, sculpted metal objects (not line icons), shaded as
 * cylinders, domes and bevelled facets so they read as cast metal under the same light.
 * Local coordinates, centred on 0,0, about 64 across.
 */
function solidIcon(u, m, key) {
  const D = m.dark;
  const L = (t) => metal(m, t);
  const o = `stroke="${D}" stroke-width="0.9" stroke-linejoin="round"`;
  const cyl = `url(#${u}cylX)`, cylY = `url(#${u}cylY)`, dome = `url(#${u}dome)`;
  const sphere = (cx, cy, r) => `<circle cx="${cx}" cy="${cy}" r="${r}" fill="${dome}" ${o}/>`;
  const seam = (cx, cy, r) => `<path d="M${cx - r * 0.35} ${cy - r * 0.93} Q${cx - r * 0.75} ${cy} ${cx - r * 0.35} ${cy + r * 0.93}" fill="none" stroke="${D}" stroke-width="${r * 0.12}" stroke-linecap="round" opacity="0.7"/>`
    + `<path d="M${cx + r * 0.35} ${cy - r * 0.93} Q${cx - 0.05 * r} ${cy} ${cx + r * 0.35} ${cy + r * 0.93}" fill="none" stroke="${D}" stroke-width="${r * 0.12}" stroke-linecap="round" opacity="0.7"/>`
    + `<path d="M${cx - r * 0.35} ${cy - r * 0.93} Q${cx - r * 0.75} ${cy} ${cx - r * 0.35} ${cy + r * 0.93}" fill="none" stroke="${L(1)}" stroke-width="${r * 0.07}" stroke-dasharray="${r * 0.08} ${r * 0.12}" transform="translate(${r * 0.07} 0)"/>`
    + `<path d="M${cx + r * 0.35} ${cy - r * 0.93} Q${cx - 0.05 * r} ${cy} ${cx + r * 0.35} ${cy + r * 0.93}" fill="none" stroke="${L(1)}" stroke-width="${r * 0.07}" stroke-dasharray="${r * 0.08} ${r * 0.12}" transform="translate(${r * 0.07} 0)"/>`;
  const bat = `<g transform="rotate(-35)">
    <rect x="-3.2" y="-36" width="6.4" height="22" rx="3" fill="${L(0.25)}" ${o}/>
    ${[-33, -29, -25, -21, -17].map((y) => `<rect x="-3.2" y="${y}" width="6.4" height="1.6" fill="${L(0.7)}" opacity="0.6"/>`).join('')}
    <path d="M-3.2 -15 L-9 -8 L-9 27 Q0 35 9 27 L9 -8 L3.2 -15 Z" fill="${cyl}" ${o}/>
    <path d="M0 -12 L0 30" stroke="${L(1)}" stroke-opacity="0.7" stroke-width="1.4"/>
    <path d="M-9 -8 L9 -8" stroke="${D}" stroke-opacity="0.5" stroke-width="0.8"/></g>`;
  const star5 = (r, rIn) => {
    let g = '';
    for (let k = 0; k < 5; k++) {
      const a = -90 + 72 * k;
      const T = [r * Math.cos(rad(a)), r * Math.sin(rad(a))];
      const l = [rIn * Math.cos(rad(a - 36)), rIn * Math.sin(rad(a - 36))];
      const rr = [rIn * Math.cos(rad(a + 36)), rIn * Math.sin(rad(a + 36))];
      g += `<polygon points="${pts([0, 0], T, l)}" fill="${L(Math.min(1, shade(a - 90) + 0.1))}" ${o}/>`;
      g += `<polygon points="${pts([0, 0], T, rr)}" fill="${L(shade(a + 90) * 0.85)}" ${o}/>`;
    }
    return g;
  };
  const shapes = {
    bat,
    ball: sphere(0, 0, 25) + seam(0, 0, 25),
    stumps: `<ellipse cx="0" cy="29" rx="24" ry="4" fill="#000000" opacity="0.35"/>
      ${[-13, 0, 13].map((x) => `<rect x="${x - 3.4}" y="-18" width="6.8" height="46" rx="3.4" fill="${cyl}" ${o}/>`).join('')}
      <rect x="-15" y="-23" width="13.5" height="4.6" rx="2.3" fill="${cylY}" ${o}/>
      <rect x="1.5" y="-23" width="13.5" height="4.6" rx="2.3" fill="${cylY}" ${o}/>`,
    flame: `<path d="M2 -32 C6 -18 22 -12 20 6 C19 20 10 28 0 28 C-12 28 -21 19 -20 6 C-19 -6 -10 -10 -9 -20 C-4 -15 -2 -10 -1 -6 C3 -14 4 -22 2 -32 Z" fill="url(#${u}vert)" ${o}/>
      <path d="M1 -6 C4 2 11 6 10 14 C9 21 5 24 0 24 C-6 24 -10 20 -10 14 C-10 8 -5 6 -4 0 C-2 3 -1 5 0 7 C2 3 2 0 1 -6 Z" fill="${L(1)}" opacity="0.85"/>`,
    bolt: `<polygon points="6,-32 -18,4 -2,4 -8,32 18,-6 2,-6" fill="${L(0.45)}" ${o}/>
      <polygon points="6,-32 -18,4 -2,4 2,-6" fill="${L(0.95)}"/>
      <polygon points="-2,4 -8,32 2,-6" fill="${L(0.7)}"/>`,
    target: `${sphere(0, 0, 27)}<circle r="19" fill="${L(0.3)}" ${o}/><circle r="16" fill="${dome}" ${o}/><circle r="9" fill="${L(0.3)}" ${o}/><circle r="6.5" fill="${dome}" ${o}/>
      <path d="M22 -22 L2 -2" stroke="${D}" stroke-width="4" stroke-linecap="round"/><path d="M22 -22 L2 -2" stroke="${L(0.95)}" stroke-width="2.2" stroke-linecap="round"/>
      <polygon points="22,-22 30,-24 24,-30" fill="${L(0.8)}" ${o}/>`,
    crown: `<path d="M-26 14 L-29 -14 L-14 -2 L0 -22 L14 -2 L29 -14 L26 14 Z" fill="${L(0.5)}" ${o}/>
      <path d="M-26 14 L-29 -14 L-14 -2 L0 -22 L0 14 Z" fill="${L(0.92)}"/>
      <rect x="-27" y="12" width="54" height="10" rx="2" fill="${cylY}" ${o}/>
      ${sphere(-29, -16, 3.6)}${sphere(0, -25, 4)}${sphere(29, -16, 3.6)}
      <polygon points="0,4 5,10 0,16 -5,10" fill="#ffffff" opacity="0.9"/>`,
    gloves: `<g transform="rotate(-12)">
      ${[[-14, -26, 30], [-5, -31, 35], [4, -30, 34], [13, -24, 28]].map(([x, y, h]) => `<rect x="${x - 4.6}" y="${y}" width="9.2" height="${h}" rx="4.6" fill="${cyl}" ${o}/>`).join('')}
      <path d="M-19 -4 L18 -4 L18 16 C18 24 12 28 0 28 C-12 28 -19 24 -19 16 Z" fill="${cyl}" ${o}/>
      <rect x="-30" y="-10" width="9.5" height="26" rx="4.75" transform="rotate(-38 -25 3)" fill="${cyl}" ${o}/>
      <path d="M-15 6 C-6 10 6 10 15 6" fill="none" stroke="${D}" stroke-opacity="0.5" stroke-width="1.2"/>
      <rect x="-17" y="26" width="34" height="9" rx="2" fill="${cylY}" ${o}/>
      ${[-11, -4, 3, 10].map((x) => `<line x1="${x}" y1="27" x2="${x}" y2="34" stroke="${D}" stroke-opacity="0.4" stroke-width="1"/>`).join('')}
      </g>`,
    launch: `${[[-30, 14, 34], [-27, 22, 26], [-22, 28, 18]].map(([x, y, w]) => `<path d="M${x} ${y} L${x + w} ${y - w * 0.7}" stroke="${L(0.8)}" stroke-width="3.2" stroke-linecap="round" opacity="0.75"/>`).join('')}
      ${sphere(10, -8, 18)}${seam(10, -8, 18)}`,
    star: star5(30, 12.5),
    trophy: `<ellipse cx="0" cy="30" rx="22" ry="3.5" fill="#000000" opacity="0.35"/>
      <path d="M-19 -18 C-31 -18 -31 2 -14 4" fill="none" stroke="${D}" stroke-width="6.5" stroke-linecap="round"/>
      <path d="M19 -18 C31 -18 31 2 14 4" fill="none" stroke="${D}" stroke-width="6.5" stroke-linecap="round"/>
      <path d="M-19 -18 C-31 -18 -31 2 -14 4" fill="none" stroke="${L(0.85)}" stroke-width="4" stroke-linecap="round"/>
      <path d="M19 -18 C31 -18 31 2 14 4" fill="none" stroke="${L(0.6)}" stroke-width="4" stroke-linecap="round"/>
      <path d="M-20 -26 L20 -26 L19 -10 C17 4 8 10 0 10 C-8 10 -17 4 -19 -10 Z" fill="${cyl}" ${o}/>
      <ellipse cx="0" cy="-26" rx="20" ry="4" fill="${L(0.3)}" ${o}/>
      <rect x="-3.5" y="9" width="7" height="10" fill="${cyl}" ${o}/>
      <rect x="-12" y="18" width="24" height="5" rx="1.5" fill="${cyl}" ${o}/>
      <rect x="-16" y="22" width="32" height="7" rx="1.5" fill="${cyl}" ${o}/>`,
    clock: `<rect x="-4" y="-34" width="8" height="7" rx="2" fill="${cyl}" ${o}/>
      <rect x="-9" y="-37" width="18" height="5" rx="2" fill="${cylY}" ${o}/>
      ${sphere(0, 4, 28)}<circle cx="0" cy="4" r="21" fill="${L(0.22)}" ${o}/>
      ${Array.from({ length: 12 }, (_, k) => { const a = k * 30; const [x1, y1] = [17 * Math.cos(rad(a)), 4 + 17 * Math.sin(rad(a))]; const [x2, y2] = [20 * Math.cos(rad(a)), 4 + 20 * Math.sin(rad(a))]; return `<line x1="${f(x1)}" y1="${f(y1)}" x2="${f(x2)}" y2="${f(y2)}" stroke="${L(0.9)}" stroke-width="1.4"/>`; }).join('')}
      <path d="M0 4 L0 -11" stroke="${L(1)}" stroke-width="3" stroke-linecap="round"/><path d="M0 4 L10 11" stroke="${L(0.85)}" stroke-width="3" stroke-linecap="round"/>
      ${sphere(0, 4, 3)}`,
  };
  return shapes[key] || shapes.star;
}

/** One faceted star: each point is two triangles meeting on a ridge, shaded by the light. */
function star(u, m, { count, R, r, rr, offset, dim }) {
  let defs = '';
  let out = '';
  for (let k = 0; k < count; k++) {
    const a = offset + (360 / count) * k;
    const half = 180 / count;
    const T = P(R, a), L = P(r, a - half), Rt = P(r, a + half), M = P(rr, a);
    [[L, a - 90], [Rt, a + 90]].forEach(([B, normal], side) => {
      const s = Math.max(0.05, Math.min(1, shade(normal) * dim));
      const id = `${u}s${R}_${k}_${side}`;
      defs += `<linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="${f(T[0])}" y1="${f(T[1])}" x2="${f(M[0])}" y2="${f(M[1])}">`
        + `<stop offset="0" stop-color="${metal(m, Math.min(1.05, s + 0.12))}"/><stop offset="0.6" stop-color="${metal(m, s)}"/><stop offset="1" stop-color="${metal(m, s * 0.55)}"/></linearGradient>`;
      out += `<polygon points="${pts(M, T, B)}" fill="url(#${id})" stroke="${m.dark}" stroke-width="0.8" stroke-linejoin="round"/>`;
    });
    out += `<line x1="${f(M[0])}" y1="${f(M[1])}" x2="${f(T[0])}" y2="${f(T[1])}" stroke="#ffffff" stroke-opacity="${dim > 0.9 ? 0.45 : 0.25}" stroke-width="0.9"/>`;
  }
  return { defs, out };
}

/** A bat pointing down (handle up), faceted along the blade's spine. */
function bat(u, m, angle) {
  const l = metal(m, 0.82), d = metal(m, 0.38), h = metal(m, 0.6);
  return `<g transform="translate(${C.x} ${C.y}) rotate(${angle})">
  <rect x="-3.6" y="-96" width="7.2" height="44" rx="3" fill="${h}" stroke="${m.dark}" stroke-width="0.9"/>
  ${[-90, -82, -74, -66].map((y) => `<rect x="-3.6" y="${y}" width="7.2" height="2.2" fill="${m.dark}" opacity="0.55"/>`).join('')}
  <path d="M-3.6 -54 L-11 -44 L-11 84 Q0 96 11 84 L11 -44 L3.6 -54 Z" fill="${d}" stroke="${m.dark}" stroke-width="0.9" stroke-linejoin="round"/>
  <path d="M-3.6 -54 L-11 -44 L-11 84 Q-5.5 90 0 91 L0 -54 Z" fill="${l}"/>
  <path d="M-9 -40 L-9 80" stroke="#ffffff" stroke-opacity="0.55" stroke-width="1.2"/>
</g>`;
}

/** A kite-cut gem with four facets and a glint, pointing outward at `angle`. */
function gem(g, at, angle, scale = 1) {
  const [x, y] = at;
  return `<g transform="translate(${f(x)} ${f(y)}) rotate(${f(angle - 90)}) scale(${scale})">
  <polygon points="0,-9 -7,0 0,2" fill="${g[0]}"/><polygon points="0,-9 7,0 0,2" fill="${mix(g[1], g[0], 0.35)}"/>
  <polygon points="-7,0 0,17 0,2" fill="${g[1]}"/><polygon points="7,0 0,17 0,2" fill="${g[2]}"/>
  <polygon points="0,-9 -7,0 0,17 7,0" fill="none" stroke="${mix(g[2], '#000000', 0.4)}" stroke-width="0.9" stroke-linejoin="round"/>
  <polygon points="-1.5,-5 -4.5,-0.5 -1,0.5" fill="#ffffff" opacity="0.85"/>
</g>`;
}

function ribbon(u, t) {
  const [r0, r1] = t.ribbon;
  const m = t.metal;
  return `<defs><linearGradient id="${u}rib" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${mix(r0, '#ffffff', 0.25)}"/><stop offset="0.35" stop-color="${r0}"/><stop offset="1" stop-color="${r1}"/></linearGradient>
<linearGradient id="${u}plq" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="${metal(m, 0.95)}"/><stop offset="0.5" stop-color="${metal(m, 0.55)}"/><stop offset="1" stop-color="${metal(m, 0.25)}"/></linearGradient></defs>
<path d="M44 174 L12 180 L24 193 L12 206 L46 200 Z" fill="${mix(r1, '#000000', 0.25)}" stroke="${mix(r1, '#000000', 0.5)}" stroke-width="0.8"/>
<path d="M196 174 L228 180 L216 193 L228 206 L194 200 Z" fill="${mix(r1, '#000000', 0.25)}" stroke="${mix(r1, '#000000', 0.5)}" stroke-width="0.8"/>
<path d="M44 174 L54 168 L54 192 L46 200 Z" fill="${mix(r1, '#000000', 0.45)}"/>
<path d="M196 174 L186 168 L186 192 L194 200 Z" fill="${mix(r1, '#000000', 0.45)}"/>
<path d="M50 166 Q120 186 190 166 L190 192 Q120 212 50 192 Z" fill="url(#${u}rib)" stroke="${mix(r1, '#000000', 0.45)}" stroke-width="1"/>
<path d="M52 170.5 Q120 190.5 188 170.5" fill="none" stroke="${metal(m, 0.85)}" stroke-width="1.4"/>
<path d="M52 187.5 Q120 207.5 188 187.5" fill="none" stroke="${metal(m, 0.55)}" stroke-width="1.4"/>
<path d="M56 173 Q120 192 184 173" fill="none" stroke="#ffffff" stroke-opacity="0.25" stroke-width="2.5"/>
<rect x="101" y="173" width="38" height="31" rx="3" fill="url(#${u}plq)" stroke="${m.dark}" stroke-width="1"/>
<rect x="106" y="178" width="28" height="21" rx="1.5" fill="${mix(t.gem[2], '#000000', 0.3)}"/>
<polygon points="106,178 134,178 128,183 112,183" fill="${t.gem[0]}"/>
<polygon points="106,178 112,183 112,194 106,199" fill="${t.gem[1]}"/>
<polygon points="134,178 128,183 128,194 134,199" fill="${t.gem[2]}"/>
<polygon points="106,199 112,194 128,194 134,199" fill="${mix(t.gem[2], '#000000', 0.25)}"/>
<rect x="112" y="183" width="16" height="11" fill="${t.gem[1]}"/>
<polygon points="113,184 119,184 114,189" fill="#ffffff" opacity="0.8"/>`;
}

function crown(m, g) {
  return `<g transform="translate(120 33)">
  <path d="M-19 9 L-22 -9 L-11 0 L0 -15 L11 0 L22 -9 L19 9 Z" fill="${metal(m, 0.7)}" stroke="${m.dark}" stroke-width="1" stroke-linejoin="round"/>
  <path d="M-19 9 L-22 -9 L-11 0 L0 -15 L0 9 Z" fill="${metal(m, 0.9)}" opacity="0.8"/>
  <rect x="-20" y="6" width="40" height="7" rx="1.5" fill="${metal(m, 0.5)}" stroke="${m.dark}" stroke-width="1"/>
  <circle cx="-22" cy="-10" r="2.4" fill="${metal(m, 0.95)}" stroke="${m.dark}" stroke-width="0.6"/>
  <circle cx="0" cy="-16" r="2.6" fill="${metal(m, 0.95)}" stroke="${m.dark}" stroke-width="0.6"/>
  <circle cx="22" cy="-10" r="2.4" fill="${metal(m, 0.95)}" stroke="${m.dark}" stroke-width="0.6"/>
  <polygon points="0,-6 4,0 0,6 -4,0" fill="${g[1]}" stroke="${g[2]}" stroke-width="0.6"/>
  <polygon points="0,-6 -4,0 0,0" fill="${g[0]}"/>
</g>`;
}

export function badgeSvg(tierKey, iconKey, u = 'h') {
  const t = TIERS[tierKey];
  const m = t.metal;
  const back = star(u, m, { count: 8, R: 96, r: 58, rr: 26, offset: -67.5, dim: 0.72 });
  const main = star(u, m, { count: 8, R: 113, r: 66, rr: 30, offset: -90, dim: 1 });
  const icon = ICONS[iconKey] || ICONS.star;
  const gems = [-67.5, -22.5, 22.5, 67.5, 112.5, 157.5, 202.5, 247.5]
    .filter((a) => a !== 67.5 && a !== 112.5) // the ribbon covers the two at the bottom
    .map((a) => gem(t.gem, P(73, a), a, 1.35)).join('');

  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 240 240" width="240" height="240">
<defs>
${back.defs}${main.defs}
<radialGradient id="${u}face" cx="0.38" cy="0.3" r="0.8"><stop offset="0" stop-color="${mix(t.face[0], '#ffffff', 0.18)}"/><stop offset="0.45" stop-color="${t.face[0]}"/><stop offset="1" stop-color="${t.face[1]}"/></radialGradient>
<linearGradient id="${u}ring" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="${metal(m, 1)}"/><stop offset="0.45" stop-color="${metal(m, 0.62)}"/><stop offset="1" stop-color="${metal(m, 0.18)}"/></linearGradient>
<linearGradient id="${u}groove" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="${metal(m, 0.2)}"/><stop offset="1" stop-color="${metal(m, 0.9)}"/></linearGradient>
<linearGradient id="${u}icon" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="${metal(m, 1)}"/><stop offset="0.5" stop-color="${metal(m, 0.7)}"/><stop offset="1" stop-color="${metal(m, 0.42)}"/></linearGradient>
<radialGradient id="${u}ray" gradientUnits="userSpaceOnUse" cx="${C.x}" cy="${C.y}" r="120"><stop offset="0.35" stop-color="#fff4c2" stop-opacity="0.9"/><stop offset="1" stop-color="#fff4c2" stop-opacity="0"/></radialGradient>
<linearGradient id="${u}cylX" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="${metal(m, 0.2)}"/><stop offset="0.28" stop-color="${metal(m, 1)}"/><stop offset="0.55" stop-color="${metal(m, 0.68)}"/><stop offset="1" stop-color="${metal(m, 0.16)}"/></linearGradient>
<linearGradient id="${u}cylY" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${metal(m, 0.3)}"/><stop offset="0.3" stop-color="${metal(m, 1)}"/><stop offset="0.6" stop-color="${metal(m, 0.65)}"/><stop offset="1" stop-color="${metal(m, 0.15)}"/></linearGradient>
<linearGradient id="${u}vert" x1="0" y1="0" x2="0.4" y2="1"><stop offset="0" stop-color="${metal(m, 1)}"/><stop offset="0.5" stop-color="${metal(m, 0.65)}"/><stop offset="1" stop-color="${metal(m, 0.2)}"/></linearGradient>
<radialGradient id="${u}dome" cx="0.36" cy="0.3" r="0.78"><stop offset="0" stop-color="${metal(m, 1.08)}"/><stop offset="0.35" stop-color="${metal(m, 0.8)}"/><stop offset="0.8" stop-color="${metal(m, 0.35)}"/><stop offset="1" stop-color="${metal(m, 0.15)}"/></radialGradient>
<radialGradient id="${u}glow" cx="0.5" cy="0.5" r="0.5"><stop offset="0" stop-color="${t.gem[1]}" stop-opacity="0.7"/><stop offset="1" stop-color="${t.gem[1]}" stop-opacity="0"/></radialGradient>
<filter id="${u}bevel" x="-10%" y="-10%" width="120%" height="120%">
  <feGaussianBlur in="SourceAlpha" stdDeviation="1.6" result="b"/>
  <feSpecularLighting in="b" surfaceScale="2.5" specularConstant="0.9" specularExponent="22" lighting-color="#ffffff" result="s"><feDistantLight azimuth="225" elevation="40"/></feSpecularLighting>
  <feComposite in="s" in2="SourceAlpha" operator="in" result="s2"/>
  <feComposite in="SourceGraphic" in2="s2" operator="arithmetic" k1="0" k2="1" k3="0.55" k4="0"/>
</filter>
<filter id="${u}emboss" x="-30%" y="-30%" width="160%" height="160%">
  <feGaussianBlur in="SourceAlpha" stdDeviation="0.9" result="b"/>
  <feSpecularLighting in="b" surfaceScale="3" specularConstant="1.2" specularExponent="16" lighting-color="#ffffff" result="s"><feDistantLight azimuth="225" elevation="45"/></feSpecularLighting>
  <feComposite in="s" in2="SourceAlpha" operator="in" result="s2"/>
  <feComposite in="SourceGraphic" in2="s2" operator="arithmetic" k1="0" k2="1" k3="0.9" k4="0" result="lit"/>
  <feDropShadow dx="1.2" dy="2" stdDeviation="1.1" flood-color="#000000" flood-opacity="0.65"/>
</filter>
<filter id="${u}shadow" x="-20%" y="-20%" width="140%" height="140%"><feDropShadow dx="0" dy="3" stdDeviation="3" flood-color="#000000" flood-opacity="0.55"/></filter>
</defs>
${t.rays ? `<circle cx="${C.x}" cy="${C.y}" r="118" fill="url(#${u}glow)"/>
<g>${Array.from({ length: 24 }, (_, k) => { const a = k * 15 + 7.5; return `<polygon points="${pts([C.x, C.y], P(120, a - 1.6), P(120, a + 1.6))}" fill="url(#${u}ray)"/>`; }).join('')}</g>` : ''}
<g filter="url(#${u}shadow)">
<g filter="url(#${u}bevel)">${back.out}${main.out}</g>
${bat(u, m, 180 + 38)}${bat(u, m, 180 - 38)}
${gems}
<circle cx="${C.x}" cy="${C.y}" r="55" fill="url(#${u}ring)" stroke="${m.dark}" stroke-width="1"/>
<circle cx="${C.x}" cy="${C.y}" r="49.5" fill="url(#${u}groove)"/>
<circle cx="${C.x}" cy="${C.y}" r="47" fill="url(#${u}face)"/>
<circle cx="${C.x}" cy="${C.y}" r="41" fill="none" stroke="${mix(t.face[1], '#000000', 0.2)}" stroke-opacity="0.6" stroke-width="5"/>
<circle cx="${C.x}" cy="${C.y}" r="41" fill="none" stroke="${t.seam}" stroke-opacity="0.85" stroke-width="2.6" stroke-dasharray="1.1 3.2"/>
<g filter="url(#${u}emboss)"><g transform="translate(${C.x} ${C.y}) scale(1.24)">${solidIcon(u, m, iconKey)}</g></g>
<ellipse cx="${C.x - 10}" cy="${C.y - 24}" rx="26" ry="12" fill="#ffffff" opacity="0.13" transform="rotate(-20 ${C.x - 10} ${C.y - 24})"/>
${t.top === 'crown' ? crown(m, t.gem) : t.top === 'gem' ? gem(t.gem, [120, 40], -90, 1.25) : ''}
${ribbon(u, t)}
</g>
</svg>`;
}

const mode = process.argv[2] || 'preview';
const out = join(HERE, 'out');
if (mode === 'preview') {
  mkdirSync(out, { recursive: true });
  const cells = [['bronze', 'bat'], ['silver', 'ball'], ['gold', 'bolt'], ['platinum', 'flame'], ['legend', 'stumps']]
    .map(([t, i], n) => `<div>${badgeSvg(t, i, 'p' + n)}</div>`).join('');
  writeFileSync(join(out, 'preview.html'), `<!doctype html><html><body style="margin:0;background:#07090f;display:flex;gap:16px;padding:20px">${cells}</body></html>`);
} else if (mode === 'svgs') {
  mkdirSync(join(out, 'svg'), { recursive: true });
  for (const t of Object.keys(TIERS)) for (const i of Object.keys(ICONS)) writeFileSync(join(out, 'svg', `${t}_${i}.svg`), badgeSvg(t, i));
}

// Every tier × icon on one transparent sheet, 256 px a cell, for export-badges.py to cut up.
if (mode === 'sheet') {
  mkdirSync(out, { recursive: true });
  const tiers = Object.keys(TIERS), icons = Object.keys(ICONS);
  let cells = '';
  tiers.forEach((t, row) => icons.forEach((i, col) => {
    cells += `<div style="position:absolute;left:${col * 256}px;top:${row * 256}px;width:256px;height:256px">${badgeSvg(t, i, `x${row}_${col}`).replace('width="240" height="240"', 'width="256" height="256"')}</div>`;
  }));
  writeFileSync(join(out, 'sheet.html'), `<!doctype html><html><body style="margin:0;background:transparent">${cells}</body></html>`);
  writeFileSync(join(out, 'sheet.json'), JSON.stringify({ tiers, icons, cell: 256 }));
}
