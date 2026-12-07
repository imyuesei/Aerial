'use strict';
// ---------- small math / color helpers ----------
const TAU = Math.PI * 2;
const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
const lerp = (a, b, t) => a + (b - a) * t;
const smoothstep = (t) => { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); };
const rand = (a = 0, b = 1) => a + Math.random() * (b - a);
const randi = (a, b) => Math.floor(a + Math.random() * (b - a + 1));
const pick = (a) => a[Math.floor(Math.random() * a.length)];
const chance = (p) => Math.random() < p;
const damp = (rate, dt) => 1 - Math.exp(-rate * dt);

function hexc(h) {
  h = h.replace('#', '');
  return [parseInt(h.substr(0, 2), 16), parseInt(h.substr(2, 2), 16), parseInt(h.substr(4, 2), 16)];
}
function mixc(a, b, t) { return [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t]; }
function mulc(a, b) { return [a[0] * b[0] / 255, a[1] * b[1] / 255, a[2] * b[2] / 255]; }
function scalec(a, s) { return [a[0] * s, a[1] * s, a[2] * s]; }
// colour strings are memoized: building a new string for every fill every frame creates
// megabytes of garbage per second, and the resulting GC pauses show up as stutter on phones
const CSS_CACHE = [];
function css(c, a) {
  const r = clamp(c[0] | 0, 0, 255), g = clamp(c[1] | 0, 0, 255), b = clamp(c[2] | 0, 0, 255);
  const ai = a === undefined ? 256 : clamp(Math.round(a * 255), 0, 255);
  const m = CSS_CACHE[ai] || (CSS_CACHE[ai] = new Map());
  const key = (r << 16) | (g << 8) | b;
  let str = m.get(key);
  if (str === undefined) {
    if (m.size > 4096) m.clear();
    str = ai === 256 ? `rgb(${r},${g},${b})` : `rgba(${r},${g},${b},${(ai / 255).toFixed(3)})`;
    m.set(key, str);
  }
  return str;
}
const ease = {
  inOut: (t) => (t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2),
  out3: (t) => 1 - Math.pow(1 - t, 3),
  in2: (t) => t * t,
  inOutSine: (t) => -(Math.cos(Math.PI * t) - 1) / 2,
};
function wrapAngle(a) { a = (a + Math.PI) % TAU; if (a < 0) a += TAU; return a - Math.PI; }
function hash(n) { const s = Math.sin(n * 127.1 + 311.7) * 43758.5453; return s - Math.floor(s); }
function mulberry32(a) {
  return function () {
    a |= 0; a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}
function makeCanvas(w, h) { const c = document.createElement('canvas'); c.width = Math.max(1, w | 0); c.height = Math.max(1, h | 0); return c; }
// crisp pixel disc (no anti-aliasing)
function pixelDisc(ctx, cx, cy, r) {
  cx = Math.round(cx); cy = Math.round(cy); r = Math.max(0, Math.round(r));
  for (let dy = -r; dy <= r; dy++) {
    const w = Math.floor(Math.sqrt(r * r - dy * dy + r * 0.8));
    ctx.fillRect(cx - w, cy + dy, w * 2 + 1, 1);
  }
}
function weightedPick(obj) {
  let tot = 0, k;
  for (k in obj) tot += obj[k];
  let r = Math.random() * tot;
  for (k in obj) { r -= obj[k]; if (r <= 0) return k; }
  return k;
}
