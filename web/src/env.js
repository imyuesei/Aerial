'use strict';
// =====================================================================
//  ENVIRONMENT: sky, day/night cycle, weather, parallax layers, scenery
//  Everything here is visual only — it never touches game mechanics.
// =====================================================================
const BASEY = 404.48; // ground line in world units (0.79 * 512, like the classic)

const WEATHER = {
  calm:  { cloud: 0.12, rain: 0, snow: 0, wind: 0.08, storm: 0, fog: 0 },
  windy: { cloud: 0.35, rain: 0, snow: 0, wind: 1, storm: 0, fog: 0 },
  rain:  { cloud: 0.78, rain: 0.65, snow: 0, wind: 0.3, storm: 0, fog: 0.3 },
  storm: { cloud: 1, rain: 1, snow: 0, wind: 0.75, storm: 1, fog: 0.35 },
  snow:  { cloud: 0.6, rain: 0, snow: 0.85, wind: 0.22, storm: 0, fog: 0.3 },
  mist:  { cloud: 0.42, rain: 0, snow: 0, wind: 0.05, storm: 0, fog: 0.9 },
};
const WEATHER_ORDER = ['calm', 'windy', 'rain', 'storm', 'snow', 'mist'];
const NEXT_W = {
  calm: { windy: 3, rain: 3, snow: 2, mist: 2 },
  windy: { calm: 2, rain: 3, storm: 2, snow: 2 },
  rain: { storm: 4, calm: 3, windy: 1, mist: 2 },
  storm: { rain: 4, windy: 2, calm: 2 },
  snow: { calm: 3, windy: 2, mist: 2, rain: 1 },
  mist: { calm: 3, rain: 2, snow: 2 },
};

function PP(o) { const r = {}; for (const k in o) r[k] = typeof o[k] === 'string' ? hexc(o[k]) : o[k]; return r; }
const NIGHT = PP({ top: '#05061a', mid: '#11133c', hor: '#2a2660', amb: '#5a62ae', mtn: '#0a0b25', glow: '#9fb4ff', sun: '#fff3d6', stars: 1, light: 0.12 });
const DAWN1 = PP({ top: '#191c4e', mid: '#583c88', hor: '#e2788a', amb: '#b089b6', mtn: '#261a43', glow: '#ffb0a0', sun: '#ffa070', stars: 0.35, light: 0.42 });
const DAWN2 = PP({ top: '#3a58a8', mid: '#c3789f', hor: '#ffd39c', amb: '#efc4b4', mtn: '#3a2d58', glow: '#ffd9a6', sun: '#ffe0b0', stars: 0, light: 0.75 });
const DAY = PP({ top: '#2c6ad0', mid: '#6aaeee', hor: '#cdeaff', amb: '#ffffff', mtn: '#2b4769', glow: '#fff4d6', sun: '#fffbe8', stars: 0, light: 1 });
const DUSK1 = PP({ top: '#3a3a8c', mid: '#cf6f8c', hor: '#ffb06c', amb: '#f2b090', mtn: '#3a2348', glow: '#ffc080', sun: '#ffb060', stars: 0, light: 0.75 });
const DUSK2 = PP({ top: '#1b1a52', mid: '#69397a', hor: '#e8685a', amb: '#ae789a', mtn: '#231537', glow: '#ff9070', sun: '#ff7050', stars: 0.3, light: 0.42 });
const PAL_KEYS = [[0, NIGHT], [0.2, NIGHT], [0.255, DAWN1], [0.3, DAWN2], [0.37, DAY], [0.63, DAY], [0.7, DUSK1], [0.75, DUSK2], [0.81, NIGHT], [1, NIGHT]];

function paletteAt(t) {
  let i = 0;
  while (i < PAL_KEYS.length - 2 && PAL_KEYS[i + 1][0] <= t) i++;
  const [t0, a] = PAL_KEYS[i], [t1, b] = PAL_KEYS[i + 1];
  const f = smoothstep((t - t0) / (t1 - t0 || 1));
  const o = {};
  for (const k in a) o[k] = Array.isArray(a[k]) ? mixc(a[k], b[k], f) : lerp(a[k], b[k], f);
  return o;
}

const LAYER_DEFS = [
  { id: 'summit', f: 0.015, fog: 0.8, period: 3000, seed: 11, type: 'summit', snow: 0.5 },
  { id: 'far', f: 0.05, fog: 0.6, period: 2600, seed: 23, base: 0.42, amp: 0.17, waves: [[2, 1, 1], [5, 0.55, 1], [11, 0.22, 0], [23, 0.1, 0]], snow: 0.5 },
  { id: 'mid', f: 0.12, fog: 0.42, period: 2400, seed: 37, base: 0.26, amp: 0.12, waves: [[3, 1, 0], [7, 0.6, 1], [15, 0.25, 0], [37, 0.08, 0]], snow: 0.33 },
  { id: 'hills', f: 0.24, fog: 0.28, period: 2400, seed: 51, base: 0.13, amp: 0.06, waves: [[2, 1, 0], [6, 0.5, 0], [13, 0.2, 0]], trees: { gap: [3, 7], h: [0.05, 0.1], w: [0.55, 0.85] } },
  { id: 'forest', f: 0.46, fog: 0.16, period: 2400, seed: 67, base: 0.05, amp: 0.035, waves: [[3, 1, 0], [9, 0.4, 0]], trees: { gap: [2, 6], h: [0.08, 0.17], w: [0.5, 0.75] } },
];

const CRYSTAL_COLS = [hexc('#ff7ad9'), hexc('#7ef3ff'), hexc('#ffd36e'), hexc('#b28bff')];

function sigDiff(a, b) { let m = 0; for (let i = 0; i < a.length; i++) m = Math.max(m, Math.abs(a[i] - b[i])); return m; }
class Env {
  constructor() {
    this.cycle = 210;            // seconds per full day
    this.t = rand(0.27, 0.33);   // start around dawn
    this.time = 0;
    this.w = { ...WEATHER.calm };
    this.wt = { ...WEATHER.calm };
    this.wType = 'calm';
    this.wTimer = rand(24, 34);
    this.windDir = -1;
    this.gust = 0; this.gustTarget = 0; this.gustT = 0;
    this.snowCover = 0; this.rainMem = 0; this.rainbow = 0; this.aurora = 0;
    this.flash = 0; this.bolts = []; this.boltT = rand(2, 5);
    this.onThunder = null;
    this.scroll = 0; this.lastScroll = 0;
    this.layers = LAYER_DEFS.map((d) => this.makeLayer(d));
    this.rain = []; this.snow = []; this.leaves = []; this.streaks = []; this.splashes = [];
    this.stars = [];
    for (let i = 0; i < 170; i++) this.stars.push({ x: Math.random(), y: Math.pow(Math.random(), 1.4) * 0.8, b: rand(0.3, 1), tw: rand(1, 4), ph: rand(0, TAU), big: chance(0.07), c: pick([[255, 255, 255], [200, 220, 255], [255, 230, 210]]) });
    this.cloudShapes = [];
    const rng = mulberry32(99);
    for (let i = 0; i < 10; i++) {
      const w = 34 + Math.floor(rng() * 60), h = 12 + Math.floor(rng() * 12), circles = [];
      const n = 4 + Math.floor(rng() * 5);
      for (let j = 0; j < n; j++) {
        const cx = w * (0.15 + 0.7 * (j / (n - 1))) + (rng() - 0.5) * 6;
        const r = h * (0.35 + rng() * 0.45) * (1 - Math.abs(j / (n - 1) - 0.5) * 0.7);
        circles.push([cx, h - r * 0.9 - 1, r]);
      }
      // size the sprite to the circles' real extent (plus a pixel of margin) so no puff gets clipped
      let x0 = Infinity, y0 = Infinity, x1 = -Infinity, y1 = -Infinity;
      for (const [x, y, r] of circles) { x0 = Math.min(x0, x - r); x1 = Math.max(x1, x + r); y0 = Math.min(y0, y - r); y1 = Math.max(y1, y + r); }
      const sx = 1 - Math.floor(x0), sy = 1 - Math.floor(y0);
      for (const c of circles) { c[0] += sx; c[1] += sy; }
      this.cloudShapes.push({ w: Math.ceil(x1 + sx) + 1, h: Math.ceil(y1 + sy) + 1, circles });
    }
    this.clouds = [];
    for (let i = 0; i < 18; i++) this.clouds.push({ x: rand(-0.2, 1.2), y: rand(0.04, 0.42), s: i % 10, depth: i % 3 === 0 ? 0 : 1, sp: rand(0.6, 1.4), a: 0, vis: i });
    this.birds = []; this.birdT = rand(3, 8);
    this.shoot = []; this.shootT = rand(4, 10);
    this.fireflies = [];
    for (let i = 0; i < 26; i++) this.fireflies.push({ x: Math.random(), y: rand(0.55, 0.97), ph: rand(0, TAU), sp: rand(0.3, 1), r: rand(0.6, 1.2) });
    this.crystals = [];
    this.layerIdx = 0; this.layerTimer = 0; this.cloudTimer = 0; this.groundSnowLvl = -1;
    this.pal = this.computePalette();
    this.pw = 0;
  }

  // ---------------------------------------------------------------- layers
  makeLayer(d) {
    const L = { ...d, cv: null, ctx: null, P: 0, h: null, trees: [] };
    const rng = mulberry32(d.seed);
    if (d.type === 'summit') {
      L.peaks = [{ u: 0.3, h: 0.8, w: 0.075 }, { u: 0.355, h: 0.64, w: 0.05 }, { u: 0.235, h: 0.56, w: 0.06 }, { u: 0.76, h: 0.52, w: 0.085 }, { u: 0.82, h: 0.42, w: 0.05 }, { u: 0.55, h: 0.3, w: 0.09 }];
      L.waves = [[17, 1, 1], [41, 0.5, 1], [83, 0.25, 0]].map((w) => ({ f: w[0], a: w[1], r: w[2], ph: rng() * TAU }));
    } else {
      L.waves = d.waves.map((w) => ({ f: w[0], a: w[1], r: w[2], ph: rng() * TAU }));
    }
    L.seedRng = rng;
    return L;
  }
  layerHeight(L, u) {
    if (L.type === 'summit') {
      let h = 0.08;
      for (const p of L.peaks) {
        let d = Math.abs(u - p.u); d = Math.min(d, 1 - d);
        if (d < p.w) h = Math.max(h, p.h * Math.pow(1 - d / p.w, 1.25));
      }
      let n = 0;
      for (const w of L.waves) { const s = Math.sin(u * TAU * w.f + w.ph); n += w.a * (w.r ? 1 - Math.abs(s) : s); }
      return h + n * 0.025 * (0.4 + h);
    }
    let h = 0, tot = 0;
    for (const w of L.waves) { const s = Math.sin(u * TAU * w.f + w.ph); h += w.a * (w.r ? (1 - Math.abs(s)) * 2 - 1 : s); tot += w.a; }
    return L.base + (h / tot) * L.amp;
  }

  resize(pw, ph, k) {
    this.pw = pw; this.ph = ph; this.k = k;
    this.gy = Math.round(BASEY * k);
    const gy = this.gy;
    for (const L of this.layers) {
      L.P = Math.max(pw + 2, Math.round(L.period * k));
      L.cv = makeCanvas(L.P, gy + 4); L.ctx = L.cv.getContext('2d'); L.mat = null; L.img = null; L.sig = null;
      L.h = new Float32Array(L.P);
      for (let x = 0; x < L.P; x++) L.h[x] = this.layerHeight(L, x / L.P) * gy;
      L.trees = [];
      if (LAYER_DEFS.find((d) => d.id === L.id).trees) {
        const td = LAYER_DEFS.find((d) => d.id === L.id).trees;
        const rng = mulberry32(L.seed * 7);
        let x = 0;
        while (x < L.P) {
          const th = (td.h[0] + rng() * (td.h[1] - td.h[0])) * gy;
          L.trees.push({ x: Math.floor(x), h: Math.max(4, Math.round(th)), hw: Math.max(2, Math.round(th * (td.w[0] + rng() * (td.w[1] - td.w[0])) * 0.5)), tier: 3 + Math.floor(rng() * 3), sn: rng() });
          x += td.gap[0] + rng() * (td.gap[1] - td.gap[0]) * (1 + rng() * 2) * Math.max(1, gy / 200);
        }
      }
      this.renderLayer(L);
    }
    // milky way
    this.milky = makeCanvas(pw, gy);
    const m = this.milky.getContext('2d');
    const rng = mulberry32(5);
    for (let i = 0; i < pw * 3; i++) {
      const u = rng();
      const x = u * pw, cy = gy * (0.62 - u * 0.5) + (rng() - 0.5) * gy * 0.22 * (0.4 + rng());
      m.fillStyle = `rgba(${200 + rng() * 55 | 0},${190 + rng() * 50 | 0},255,${rng() * 0.5})`;
      m.fillRect(x | 0, cy | 0, 1, 1);
    }
    for (let i = 0; i < 40; i++) {
      const u = rng(), x = u * pw, cy = gy * (0.62 - u * 0.5) + (rng() - 0.5) * gy * 0.1;
      const r = 6 + rng() * 18;
      const g = m.createRadialGradient(x, cy, 0, x, cy, r);
      g.addColorStop(0, `rgba(170,150,255,${0.06 + rng() * 0.06})`); g.addColorStop(1, 'rgba(170,150,255,0)');
      m.fillStyle = g; m.fillRect(x - r, cy - r, r * 2, r * 2);
    }
    // aurora strip sprite
    this.auroraSpr = makeCanvas(1, 64);
    const a = this.auroraSpr.getContext('2d');
    const ag = a.createLinearGradient(0, 0, 0, 64);
    ag.addColorStop(0, 'rgba(160,90,255,0)'); ag.addColorStop(0.45, 'rgba(140,110,255,0.55)'); ag.addColorStop(0.85, 'rgba(90,255,180,0.95)'); ag.addColorStop(1, 'rgba(120,255,200,0)');
    a.fillStyle = ag; a.fillRect(0, 0, 1, 64);
    // fog strip
    this.fogBase = makeCanvas(256, 48); this.fogCv = makeCanvas(256, 48);
    const fc = this.fogBase.getContext('2d');
    const frng = mulberry32(17);
    for (let i = 0; i < 60; i++) {
      const x = frng() * 256, y = 14 + frng() * 22, r = 8 + frng() * 20;
      for (const ox of [-256, 0, 256]) {
        const g = fc.createRadialGradient(x + ox, y, 0, x + ox, y, r);
        g.addColorStop(0, 'rgba(255,255,255,0.32)'); g.addColorStop(1, 'rgba(255,255,255,0)');
        fc.fillStyle = g; fc.fillRect(x + ox - r, y - r, r * 2, r * 2);
      }
    }
    this.cloudSprites = this.cloudShapes.map((s) => makeCanvas(s.w, s.h));
    this.renderClouds();
    this.renderFog();
    // scenery sprites
    this.buildPillarSprites();
    this.groundSnowLvl = -1;
    this.buildGroundTile();
  }

  lightDir() {
    // light comes from the side the sun/moon is on
    const t = this.t;
    if (t > 0.2 && t < 0.8) return t < 0.5 ? -1 : 1;
    const u = (t + 0.5) % 1;
    return u < 0.5 ? -1 : 1;
  }

  // Layer geometry is rasterized once into a material map (which colour each pixel takes);
  // re-lighting for the time of day is then a cheap per-pixel palette lookup + one upload,
  // instead of re-drawing thousands of tiny rects (which caused frame hitches on phones).
  buildLayerMat(L) {
    const gy = this.gy, P = L.P, H = L.h, Hh = gy + 4, ld = this.lightDir();
    const mat = L.mat && L.mat.length === P * Hh ? L.mat : new Uint8Array(P * Hh);
    mat.fill(0);
    const col = (x, y0, h, m) => {
      if (x < 0 || x >= P) return;
      const a = Math.max(0, y0), b = Math.min(Hh, y0 + h);
      for (let y = a; y < b; y++) mat[y * P + x] = m;
    };
    const row = (x0, y, w, m) => {
      if (y < 0 || y >= Hh) return;
      const a = Math.max(0, x0), b = Math.min(P, x0 + w), o = y * P;
      for (let x = a; x < b; x++) mat[o + x] = m;
    };
    for (let x = 0; x < P; x++) { const top = Math.round(gy - H[x]); col(x, top, Hh - top, 1); }
    for (let x = 0; x < P; x++) {
      const s = H[(x + 2) % P] - H[(x - 2 + P) % P];
      const top = Math.round(gy - H[x]);
      const depth = Math.min(H[x] * 0.5, 3 + Math.abs(s) * 6);
      if (s * -ld > 0.25) col(x, top, Math.round(depth), 3);
      else if (s * -ld < -0.25) col(x, top + 1, Math.round(H[x] * 0.9), 2);
    }
    if (L.snow !== undefined) {
      const snowLine = L.snow * gy * (1 - this.snowCover * 0.35);
      for (let x = 0; x < P; x++) {
        if (H[x] > snowLine) {
          const top = Math.round(gy - H[x]);
          const jag = 2 + hash(x * 0.37 + L.seed) * 3;
          const d = Math.round(Math.min((H[x] - snowLine) * 0.7 + jag, H[x]));
          const s = H[(x + 2) % P] - H[(x - 2 + P) % P];
          col(x, top, d, s * -ld > -0.1 ? 5 : 4);
        }
      }
    }
    if (L.trees.length) {
      const sc = this.snowCover;
      for (const t of L.trees) {
        const bx = t.x, by = Math.round(gy - H[t.x % P]) + 2;
        const top = by - t.h;
        const tierLen = Math.max(2, Math.floor(t.h / t.tier));
        for (let r = 0; r < t.h; r++) {
          const rel = r / t.h, tier = (r % tierLen) / tierLen;
          const half = Math.round((rel * 0.7 + tier * 0.45) * t.hw);
          const y = top + r;
          if (sc > 0.15 && tier < 0.34 && hash(t.x + r) < sc) { row(bx - half, y, half * 2 + 1, 8); continue; }
          row(bx - half, y, half * 2 + 1, 6);
          if (half > 0) row(ld < 0 ? bx - half : bx + half, y, 1, 7);
        }
        col(bx, by - 1, 3, 6);
      }
    }
    L.mat = mat;
  }

  renderLayer(L) {
    const gy = this.gy, P = L.P, pal = this.pal, w = this.w, Hh = gy + 4;
    const key = this.lightDir() + '|' + Math.round(this.snowCover * 24);
    if (L.matKey !== key || !L.mat) { this.buildLayerMat(L); L.matKey = key; }
    const fog = clamp(L.fog + w.fog * 0.3 * (1 - L.fog), 0, 0.95);
    const base = mixc(pal.mtn, pal.hor, fog);
    const lit = mixc(base, pal.glow, 0.18 * pal.light + 0.06);
    const shade = mixc(base, pal.mtn, 0.22 * (1 - fog));
    const snowLit = mixc(mulc([244, 248, 255], pal.amb), pal.hor, fog * 0.65);
    const snowShade = mixc(snowLit, base, 0.35);
    const tc = mixc(base, pal.mtn, 0.35);
    const tl = mixc(tc, pal.glow, 0.12 * pal.light + 0.04);
    const mats = [null, base, shade, lit, snowShade, snowLit, tc, tl, snowLit];
    // banded atmospheric haze toward the base (same bands as before, applied per row)
    const bands = 5, y0s = [], as = [];
    for (let i = 0; i < bands; i++) { y0s.push(Math.round(gy - (gy * 0.32) * (1 - i / bands))); as.push((0.03 + 0.035 * i) * (0.4 + fog)); }
    if (!L.img || L.img.width !== P || L.img.height !== Hh) { L.img = L.ctx.createImageData(P, Hh); L.u32 = new Uint32Array(L.img.data.buffer); }
    const u32 = L.u32, mat = L.mat, lut = new Uint32Array(9);
    let lastBand = -2;
    for (let y = 0; y < Hh; y++) {
      let nb = -1; for (let i = 0; i < bands; i++) if (y >= y0s[i]) nb = i;
      if (nb !== lastBand) {
        lastBand = nb;
        for (let m = 1; m < 9; m++) {
          let c = mats[m];
          for (let i = 0; i <= nb; i++) c = mixc(c, pal.hor, as[i]);
          lut[m] = (255 << 24) | (clamp(c[2] | 0, 0, 255) << 16) | (clamp(c[1] | 0, 0, 255) << 8) | clamp(c[0] | 0, 0, 255);
        }
      }
      const o = y * P;
      for (let x = 0; x < P; x++) { const m = mat[o + x]; u32[o + x] = m ? lut[m] : 0; }
    }
    L.ctx.putImageData(L.img, 0, 0);
  }

  renderClouds() {
    const pal = this.pal, c = this.w.cloud;
    const gray = mixc([60, 64, 82], [170, 176, 190], pal.light);
    let lit = mixc(mulc([255, 255, 255], pal.amb), pal.glow, 0.3);
    lit = mixc(lit, gray, c * 0.6);
    const mid = mixc(lit, pal.mid, 0.3);
    const shade = mixc(mixc(lit, pal.top, 0.5), gray, c * 0.4);
    const cl = [lit, mid, shade].map((v) => [v[0] | 0, v[1] | 0, v[2] | 0]);
    this.cloudShapes.forEach((s, i) => {
      const cv = this.cloudSprites[i], ctx = cv.getContext('2d');
      const W = cv.width, H = cv.height;
      const img = ctx.createImageData(W, H), d = img.data;
      const inside = (x, y) => { for (const q of s.circles) { const dx = x - q[0], dy = y - q[1]; if (dx * dx + dy * dy <= q[2] * q[2]) return true; } return false; };
      for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
        if (!inside(x + 0.5, y + 0.5)) continue;
        let col = cl[1];
        if (!inside(x + 0.5, y - 1.5)) col = cl[0];
        else if (!inside(x + 0.5, y + 3.5) || y > H - 4) col = cl[2];
        const o = (y * W + x) * 4;
        d[o] = col[0]; d[o + 1] = col[1]; d[o + 2] = col[2]; d[o + 3] = 255;
      }
      ctx.putImageData(img, 0, 0);
    });
  }
  renderFog() {
    const ctx = this.fogCv.getContext('2d');
    ctx.clearRect(0, 0, 256, 48);
    ctx.globalCompositeOperation = 'source-over';
    ctx.drawImage(this.fogBase, 0, 0);
    ctx.globalCompositeOperation = 'source-in';
    ctx.fillStyle = css(mixc(this.pal.hor, mulc([230, 235, 245], this.pal.amb), 0.4));
    ctx.fillRect(0, 0, 256, 48);
    ctx.globalCompositeOperation = 'source-over';
  }

  // ---------------------------------------------------------------- scenery sprites
  buildPillarSprites() {
    const k = this.k;
    this.capW = Math.round(52 * k); this.bodyW = Math.round(46 * k); this.capH = Math.round(24 * k);
    const bw = this.bodyW, H = this.ph + 64;
    const body = makeCanvas(bw, H), b = body.getContext('2d');
    const stone = hexc('#5b5f8f'), stoneL = hexc('#8186b8'), stoneD = hexc('#3a3d66'), joint = hexc('#24264a');
    const moss = hexc('#4f9a64'), mossL = hexc('#86cf72');
    const rng = mulberry32(3);
    let y = 0, row = 0;
    while (y < H) {
      const bh = 7 + Math.floor(rng() * 6);
      const off = row % 2 ? Math.floor(bw * 0.45) : 0;
      // block fill with subtle variance
      for (let x = 0; x < bw; x++) {
        const edge = x < 2 ? 1 : x >= bw - 3 ? -1 : 0;
        b.fillStyle = css(edge > 0 ? stoneL : edge < 0 ? stoneD : mixc(stone, stoneL, rng() < 0.1 ? 0.25 : 0));
        b.fillRect(x, y, 1, bh);
      }
      b.fillStyle = css(joint); b.fillRect(0, y + bh - 1, bw, 1);
      b.fillStyle = css(mixc(stone, stoneL, 0.45)); b.fillRect(2, y, bw - 5, 1);
      const jx = (off + Math.floor(bw * 0.5)) % bw; b.fillStyle = css(joint); b.fillRect(jx, y, 1, bh - 1);
      // cracks / speckles
      for (let i = 0; i < 3; i++) { b.fillStyle = css(stoneD); b.fillRect(2 + Math.floor(rng() * (bw - 5)), y + 1 + Math.floor(rng() * (bh - 2)), 1 + Math.floor(rng() * 2), 1); }
      if (rng() < 0.28) { // moss patch
        const mx = Math.floor(rng() * (bw - 6)), mw = 3 + Math.floor(rng() * 6);
        b.fillStyle = css(moss); b.fillRect(mx, y, mw, 2 + Math.floor(rng() * 2));
        b.fillStyle = css(mossL); b.fillRect(mx + 1, y, mw - 2, 1);
        for (let j = 0; j < mw; j += 2) if (rng() < 0.6) { b.fillStyle = css(moss); b.fillRect(mx + j, y + 2, 1, 1 + Math.floor(rng() * 3)); }
      }
      y += bh; row++;
    }
    this.pillarBody = body;
    const cw = this.capW, ch = this.capH;
    const cap = makeCanvas(cw, ch), c = cap.getContext('2d');
    c.fillStyle = css(stone); c.fillRect(0, 0, cw, ch);
    c.fillStyle = css(stoneL); c.fillRect(0, 0, cw, 2); c.fillRect(0, 0, 2, ch);
    c.fillStyle = css(stoneD); c.fillRect(cw - 3, 0, 3, ch); c.fillRect(0, ch - 2, cw, 2);
    c.fillStyle = css(joint); c.fillRect(0, ch - 1, cw, 1); c.fillRect(0, Math.floor(ch / 2), cw, 1);
    for (let i = 0; i < 6; i++) { c.fillStyle = css(stoneD); c.fillRect(3 + Math.floor(rng() * (cw - 7)), 2 + Math.floor(rng() * (ch - 4)), 2, 1); }
    // carved rune
    c.fillStyle = css(joint);
    const rx = Math.floor(cw / 2) - 2, ry = Math.floor(ch / 4) - 1;
    c.fillRect(rx, ry, 5, 1); c.fillRect(rx + 2, ry - 1, 1, 3); c.fillRect(rx + 1, ry + Math.floor(ch / 2), 3, 1);
    this.pillarCap = cap;
  }
  buildGroundTile() {
    const lvl = Math.round(this.snowCover * 4);
    if (lvl === this.groundSnowLvl) return;
    this.groundSnowLvl = lvl;
    const TW = 96, gh = this.ph - this.gy + 8;
    const cv = makeCanvas(TW, gh), g = cv.getContext('2d');
    const rng = mulberry32(8);
    const dirt = [hexc('#6b4636'), hexc('#573629'), hexc('#432820'), hexc('#2e1b1c'), hexc('#221419')];
    const off = 6; // rows above ground line (tufts)
    const total = gh - off;
    for (let i = 0; i < dirt.length; i++) {
      const y0 = off + Math.floor(total * (i / dirt.length) * 0.9 + (i ? 4 : 0));
      g.fillStyle = css(dirt[i]); g.fillRect(0, y0, TW, gh - y0);
    }
    for (let i = 0; i < 70; i++) { // stones & speckles
      const x = Math.floor(rng() * TW), y = off + 6 + Math.floor(rng() * (total - 6));
      g.fillStyle = css(rng() < 0.5 ? hexc('#8a7468') : hexc('#3a2420'));
      g.fillRect(x, y, 1 + Math.floor(rng() * 3), 1);
    }
    for (let i = 0; i < 5; i++) { // roots
      let x = Math.floor(rng() * TW), y = off + 4;
      g.fillStyle = css(hexc('#7d5a44'));
      for (let j = 0; j < 8; j++) { g.fillRect((x + TW) % TW, y, 1, 1); x += rng() < 0.5 ? -1 : 1; y += 1; }
    }
    const grass = hexc('#4f9a52'), grassL = hexc('#8fd36e'), grassD = hexc('#2f6a43');
    g.fillStyle = css(grassD); g.fillRect(0, off, TW, 5);
    g.fillStyle = css(grass); g.fillRect(0, off, TW, 3);
    g.fillStyle = css(grassL); g.fillRect(0, off, TW, 1);
    for (let x = 0; x < TW; x++) { // tufts & drips
      if (rng() < 0.45) { const h = 1 + Math.floor(rng() * 4); g.fillStyle = css(rng() < 0.5 ? grass : grassL); g.fillRect(x, off - h, 1, h); }
      if (rng() < 0.3) { g.fillStyle = css(grassD); g.fillRect(x, off + 5, 1, 1 + Math.floor(rng() * 2)); }
    }
    for (let i = 0; i < 6; i++) { // little flowers
      const x = Math.floor(rng() * TW);
      g.fillStyle = pick(['#ff8fb8', '#ffe27a', '#b9a2ff', '#ffffff']);
      g.fillRect(x, off - 3, 1, 1);
    }
    if (lvl > 0) {
      const sw = hexc('#eef4ff'), ss = hexc('#b8c4e6');
      const depth = lvl + 1;
      for (let x = 0; x < TW; x++) {
        const d = depth + (hash(x * 1.7) < 0.3 ? 1 : 0);
        g.clearRect(x, 0, 1, off);
        g.fillStyle = css(sw); g.fillRect(x, off - Math.ceil(lvl / 2), 1, d);
        g.fillStyle = css(ss); g.fillRect(x, off - Math.ceil(lvl / 2) + d, 1, 1);
      }
    }
    this.groundTile = cv; this.groundOff = off;
  }

  // ---------------------------------------------------------------- weather control
  setWeather(type) {
    if (!WEATHER[type]) return;
    this.wType = type;
    Object.assign(this.wt, WEATHER[type]);
    this.wTimer = rand(28, 46);
    if (type === 'windy' || type === 'storm') this.windDir = chance(0.75) ? -1 : 1;
  }
  nextWeather() { this.setWeather(weightedPick(NEXT_W[this.wType])); }

  computePalette() {
    const base = paletteAt(this.t), w = this.w, c = w.cloud;
    const gray = mixc(hexc('#272a3c'), hexc('#97a0b4'), base.light);
    const p = base;
    p.top = mixc(base.top, scalec(gray, 0.75), c * 0.72);
    p.mid = mixc(base.mid, gray, c * 0.66);
    p.hor = mixc(base.hor, mixc(gray, [255, 255, 255], 0.12), c * 0.6);
    p.mtn = mixc(base.mtn, scalec(gray, 0.45), c * 0.3);
    p.amb = mixc(base.amb, scalec(base.amb, 0.72), c * 0.6);
    if (w.snow > 0) p.amb = mixc(p.amb, [235, 240, 255], w.snow * 0.15);
    p.stars = base.stars * (1 - c * 0.95);
    p.lightRaw = base.light;
    p.light = base.light * (1 - c * 0.35);
    return p;
  }
  // compact numeric fingerprint of everything the cached layers depend on
  paletteSig() {
    const p = this.pal, w = this.w;
    return [p.mtn[0], p.mtn[1], p.mtn[2], p.hor[0], p.hor[1], p.hor[2], p.glow[0], p.glow[1], p.glow[2],
      p.amb[0], p.amb[1], p.amb[2], p.mid[0], p.mid[1], p.mid[2], p.top[0], p.top[1], p.top[2],
      p.light * 255, w.fog * 255, w.cloud * 255, this.snowCover * 255, this.lightDir() * 1000];
  }
  litColor() { // ambient multiply for foreground
    let a = this.pal.amb;
    a = mixc(a, scalec(a, 0.8), this.w.rain * 0.4);
    if (this.flash > 0) a = mixc(a, [240, 236, 255], clamp(this.flash, 0, 1) * 0.85);
    return a;
  }

  // ---------------------------------------------------------------- update
  update(dt, scroll) {
    this.time += dt;
    this.t = (this.t + dt / this.cycle) % 1;
    const dScroll = scroll - this.lastScroll; this.lastScroll = scroll; this.scroll = scroll;
    const k = this.k, pw = this.pw, gy = this.gy, ph = this.ph;
    this.wTimer -= dt;
    if (this.wTimer <= 0) this.nextWeather();
    const wr = damp(1 / 6, dt);
    for (const key in this.w) this.w[key] += (this.wt[key] - this.w[key]) * wr;
    const w = this.w;
    this.gustT -= dt;
    if (this.gustT <= 0) { this.gustTarget = Math.random() * w.wind; this.gustT = rand(1.2, 4); }
    this.gust += (this.gustTarget - this.gust) * damp(1.2, dt);
    // accumulations
    if (w.snow > 0.3) this.snowCover = Math.min(1, this.snowCover + dt * 0.025 * w.snow);
    else this.snowCover = Math.max(0, this.snowCover - dt * (0.008 + w.rain * 0.03));
    if (w.rain > 0.45) this.rainMem = 1; else this.rainMem = Math.max(0, this.rainMem - dt / 45);
    this.pal = this.computePalette();
    const pal = this.pal;
    const rbT = (w.rain < 0.15 && this.rainMem > 0.25 && pal.lightRaw > 0.6 && w.cloud < 0.55) ? 1 : 0;
    this.rainbow += (rbT - this.rainbow) * damp(0.25, dt);
    const auT = (pal.lightRaw < 0.3 && w.cloud < 0.7 && w.rain < 0.15) ? 1 : 0;
    this.aurora += (auT - this.aurora) * damp(0.2, dt);
    // lightning
    if (w.storm > 0.35) {
      this.boltT -= dt * w.storm;
      if (this.boltT <= 0) { this.makeBolt(); this.boltT = rand(2.2, 7); }
    }
    let fl = 0;
    for (let i = this.bolts.length - 1; i >= 0; i--) {
      const b = this.bolts[i]; b.age += dt;
      const a = b.age;
      const on = a < 0.07 || (a > 0.11 && a < 0.17) || (a > 0.24 && a < 0.33 && b.triple);
      b.on = on;
      if (on) fl = Math.max(fl, b.near ? 1 : 0.5);
      if (a > 0.45) this.bolts.splice(i, 1);
    }
    this.flash = Math.max(fl, this.flash * Math.exp(-dt * 9));
    // palette-dependent caches
    // Re-render a cached layer only when the light/weather has visibly moved since it was last drawn,
    // and at most one cache job per frame, so there are no periodic CPU spikes (hitches).
    this.layerTimer -= dt;
    if (this.layerTimer <= 0) {
      this.layerTimer = 0.1;
      const sig = this.paletteSig();
      for (let n = 0; n < this.layers.length; n++) {
        const L = this.layers[this.layerIdx++ % this.layers.length];
        if (!L.sig || sigDiff(L.sig, sig) > 2.5) { this.renderLayer(L); L.sig = sig; break; }
      }
    }
    this.cloudTimer -= dt;
    if (this.cloudTimer <= 0) {
      this.cloudTimer = 0.5;
      const sig = this.paletteSig();
      if (!this.cloudSig || sigDiff(this.cloudSig, sig) > 3) { this.renderClouds(); this.renderFog(); this.cloudSig = sig; }
      this.buildGroundTile();
    }

    const sPx = dScroll * k; // px moved this frame
    // ---- rain
    const rainN = Math.round(w.rain * 420 * (pw / 260));
    while (this.rain.length < rainN) this.rain.push(this.newDrop(true));
    if (this.rain.length > rainN) this.rain.length = rainN;
    const wx = this.windDir * w.wind;
    for (const d of this.rain) {
      d.x += (d.vx + wx * 140 * d.f) * dt - sPx * d.f;
      d.y += d.vy * dt;
      if (d.y > d.floor) {
        if (d.front || chance(0.5)) this.splashes.push({ x: d.x, y: d.floor, t: 0, front: d.front });
        Object.assign(d, this.newDrop(false));
      }
      if (d.x < -20) d.x += pw + 40; else if (d.x > pw + 20) d.x -= pw + 40;
    }
    for (let i = this.splashes.length - 1; i >= 0; i--) { this.splashes[i].t += dt; if (this.splashes[i].t > 0.18) this.splashes.splice(i, 1); }
    if (this.splashes.length > 300) this.splashes.splice(0, this.splashes.length - 300);
    // ---- snow
    const snowN = Math.round(w.snow * 320 * (pw / 260));
    while (this.snow.length < snowN) this.snow.push(this.newFlake(true));
    if (this.snow.length > snowN) this.snow.length = snowN;
    for (const f of this.snow) {
      f.x += (wx * 70 * f.f + Math.sin(this.time * f.ws + f.ph) * 9 * f.f) * dt - sPx * f.f * 0.8;
      f.y += f.vy * dt;
      if (f.y > f.floor) Object.assign(f, this.newFlake(false));
      if (f.x < -10) f.x += pw + 20; else if (f.x > pw + 10) f.x -= pw + 20;
    }
    // ---- leaves (windy)
    const leafN = Math.round(clamp((w.wind - 0.45) * 2, 0, 1) * 40);
    while (this.leaves.length < leafN) this.leaves.push(this.newLeaf(true));
    if (this.leaves.length > leafN) this.leaves.length = leafN;
    for (const l of this.leaves) {
      l.x += (wx * (150 + this.gust * 140) * l.f) * dt - sPx * l.f + Math.sin(this.time * 3 + l.ph) * 0.3;
      l.y += (18 + Math.sin(this.time * 2.3 + l.ph) * 30) * dt;
      l.rot += dt * l.spin;
      if (l.y > gy + 10 || l.x < -20 || l.x > pw + 20) Object.assign(l, this.newLeaf(false));
    }
    // ---- wind streaks
    const stN = Math.round(clamp(w.wind - 0.3, 0, 1) * 30 + this.gust * 10);
    while (this.streaks.length < stN) this.streaks.push(this.newStreak(true));
    if (this.streaks.length > stN) this.streaks.length = stN;
    for (const s of this.streaks) {
      s.x += (this.windDir * s.sp * (0.8 + this.gust)) * dt - sPx * 0.6;
      s.life -= dt;
      if (s.life <= 0 || s.x < -s.len - 10 || s.x > pw + s.len + 10) Object.assign(s, this.newStreak(false));
    }
    // ---- clouds
    const visN = 4 + Math.round(w.cloud * 14);
    for (const c of this.clouds) {
      const f = c.depth ? 0.09 : 0.03;
      c.x += (-sPx * f + this.windDir * (3 + w.wind * 26) * c.sp * dt * (c.depth ? 1 : 0.5)) / pw;
      const sw = this.cloudShapes[c.s].w / pw;
      if (c.x < -sw - 0.05) { c.x = 1.05 + Math.random() * 0.2; c.y = rand(0.04, 0.42); }
      if (c.x > 1.3) c.x = -sw - 0.04;
      const target = c.vis < visN ? 1 : 0;
      c.a += (target - c.a) * damp(0.4, dt);
    }
    // ---- birds (day, calm)
    if (pal.lightRaw > 0.55 && w.rain < 0.15 && w.storm < 0.1 && w.snow < 0.4) {
      this.birdT -= dt;
      if (this.birdT <= 0) {
        const n = randi(3, 7), dir = chance(0.5) ? -1 : 1, y = rand(0.15, 0.45) * gy;
        const members = [];
        for (let i = 0; i < n; i++) members.push({ ox: -i * rand(5, 8) * dir * -1, oy: Math.abs(i - n / 2) * rand(2, 4) - 4, ph: rand(0, TAU) });
        this.birds.push({ x: dir < 0 ? pw + 20 : -40, y, vx: dir * rand(12, 22), members, f: rand(0.1, 0.3) });
        this.birdT = rand(6, 16);
      }
    }
    for (let i = this.birds.length - 1; i >= 0; i--) {
      const b = this.birds[i];
      b.x += b.vx * dt - sPx * b.f; b.y += Math.sin(this.time + i) * 3 * dt;
      if (b.x < -80 || b.x > pw + 80) this.birds.splice(i, 1);
    }
    // ---- shooting stars
    if (pal.stars > 0.5) {
      this.shootT -= dt;
      if (this.shootT <= 0) {
        this.shoot.push({ x: rand(0.2, 1.1) * pw, y: rand(0.02, 0.3) * gy, vx: -rand(120, 220), vy: rand(30, 70), life: 0, max: rand(0.5, 1) });
        this.shootT = rand(2.5, 9);
        if (chance(0.25)) this.shootT = 0.3; // occasional shower
      }
    }
    for (let i = this.shoot.length - 1; i >= 0; i--) {
      const s = this.shoot[i]; s.life += dt; s.x += s.vx * dt; s.y += s.vy * dt;
      if (s.life > s.max) this.shoot.splice(i, 1);
    }
  }
  newDrop(init) {
    const front = chance(0.35);
    const f = front ? rand(1, 1.3) : rand(0.4, 0.8);
    return {
      x: rand(-20, this.pw + 20), y: init ? rand(-20, this.gy) : rand(-40, -5),
      vx: -20 * f, vy: (front ? 470 : 300) * rand(0.9, 1.15), len: front ? randi(5, 8) : randi(3, 5), f, front,
      floor: front ? this.gy + rand(0, this.ph - this.gy) : this.gy * rand(0.85, 1.0),
    };
  }
  newFlake(init) {
    const front = chance(0.3);
    const f = front ? rand(1, 1.4) : rand(0.3, 0.8);
    return { x: rand(-10, this.pw + 10), y: init ? rand(-10, this.ph) : rand(-20, -2), vy: (front ? 34 : 18) * rand(0.7, 1.3), f, front, size: front ? (chance(0.5) ? 2 : 1) : 1, ph: rand(0, TAU), ws: rand(0.8, 2), floor: front ? this.ph + 4 : this.gy * rand(0.8, 1.02) };
  }
  newLeaf(init) {
    const front = chance(0.4);
    return { x: init ? rand(0, this.pw) : (this.windDir < 0 ? this.pw + rand(2, 20) : rand(-20, -2)), y: rand(-10, this.gy * 0.9), f: front ? rand(1, 1.3) : rand(0.5, 0.8), front, rot: rand(0, TAU), spin: rand(-8, 8), ph: rand(0, TAU), c: pick([[232, 128, 64], [246, 190, 76], [180, 214, 96], [222, 84, 84]]) };
  }
  newStreak(init) {
    return { x: init ? rand(0, this.pw) : (this.windDir < 0 ? this.pw + rand(0, 40) : rand(-60, -10)), y: rand(0.05, 1) * this.gy, len: randi(8, 26), sp: rand(220, 380), life: rand(0.4, 1.4), front: chance(0.5) };
  }
  makeBolt() {
    const near = chance(0.4);
    const pw = this.pw, gy = this.gy;
    const x0 = rand(0.1, 0.9) * pw;
    const yEnd = near ? gy : gy * rand(0.45, 0.8);
    const pts = [[x0, -2]];
    let x = x0, y = -2;
    while (y < yEnd) { y += rand(4, 10); x += rand(-7, 7); pts.push([x, Math.min(y, yEnd)]); }
    const branches = [];
    for (let i = 0; i < randi(1, 4); i++) {
      const s = pts[randi(2, Math.max(2, pts.length - 3))];
      if (!s) continue;
      const br = [[s[0], s[1]]];
      let bx = s[0], by = s[1]; const dir = chance(0.5) ? -1 : 1;
      for (let j = 0; j < randi(3, 7); j++) { by += rand(3, 8); bx += dir * rand(2, 8); br.push([bx, by]); }
      branches.push(br);
    }
    this.bolts.push({ pts, branches, age: 0, near, on: true, triple: chance(0.5) });
    if (this.onThunder) this.onThunder(near ? rand(0.05, 0.3) : rand(0.45, 1));
  }

  // ---------------------------------------------------------------- drawing (pixel canvas)
  sunPos() {
    const u = (this.t - 0.2) / 0.6;
    return { u, x: this.pw * (0.06 + 0.88 * u), y: this.gy * (0.98 - 0.82 * Math.sin(Math.PI * clamp(u, 0, 1))) };
  }
  moonPos() {
    const u = (((this.t + 0.5) % 1) - 0.2) / 0.6;
    return { u, x: this.pw * (0.06 + 0.88 * u), y: this.gy * (0.98 - 0.78 * Math.sin(Math.PI * clamp(u, 0, 1))) };
  }
  drawBack(ctx) {
    const pw = this.pw, ph = this.ph, gy = this.gy, pal = this.pal, w = this.w, T = this.time;
    // banded sky, cached in a 1-px-wide strip (the palette drifts slowly) and stretched across
    if (!this.skyCv || this.skyCv.height !== ph) { this.skyCv = makeCanvas(1, ph); this.skyN = 0; }
    if ((this.skyN = (this.skyN || 0) - 1) <= 0) {
      this.skyN = 6;
      const sc = this.skyCv.getContext('2d'), bands = 28;
      for (let i = 0; i < bands; i++) {
        const f = i / (bands - 1);
        const c = f < 0.55 ? mixc(pal.top, pal.mid, f / 0.55) : mixc(pal.mid, pal.hor, (f - 0.55) / 0.45);
        const y0 = Math.floor((gy * i) / bands), y1 = Math.floor((gy * (i + 1)) / bands);
        sc.fillStyle = css(c); sc.fillRect(0, y0, 1, y1 - y0 + 1);
      }
      sc.fillStyle = css(pal.hor); sc.fillRect(0, gy, 1, ph - gy);
    }
    ctx.imageSmoothingEnabled = false;
    ctx.drawImage(this.skyCv, 0, 0, pw, ph);
    // stars & milky way
    if (pal.stars > 0.01) {
      ctx.globalAlpha = pal.stars * 0.75; ctx.drawImage(this.milky, 0, 0); ctx.globalAlpha = 1;
      for (const s of this.stars) {
        const a = pal.stars * s.b * (0.55 + 0.45 * Math.sin(T * s.tw + s.ph));
        if (a < 0.03) continue;
        ctx.globalAlpha = a; ctx.fillStyle = s.cs || (s.cs = css(s.c));
        const x = Math.round(((s.x - this.scroll * 0.00002) % 1 + 1) % 1 * pw), y = Math.round(s.y * gy);
        ctx.fillRect(x, y, 1, 1);
        if (s.big && a > 0.5) { ctx.globalAlpha = a * 0.5; ctx.fillRect(x - 1, y, 3, 1); ctx.fillRect(x, y - 1, 1, 3); }
      }
      ctx.globalAlpha = 1;
      for (const s of this.shoot) {
        const a = Math.sin((s.life / s.max) * Math.PI) * pal.stars;
        for (let i = 0; i < 14; i++) {
          ctx.globalAlpha = a * (1 - i / 14); ctx.fillStyle = '#fff';
          ctx.fillRect(Math.round(s.x - (s.vx * i) / 60), Math.round(s.y - (s.vy * i) / 60), 1, 1);
        }
      }
      ctx.globalAlpha = 1;
    }
    // aurora
    if (this.aurora > 0.02) {
      ctx.globalCompositeOperation = 'lighter';
      for (let r = 0; r < 2; r++) {
        for (let x = 0; x < pw; x++) {
          const y = gy * (0.12 + r * 0.1) + Math.sin(x * 0.021 + T * 0.4 + r * 2) * 10 + Math.sin(x * 0.006 - T * 0.15 + r) * 22;
          const len = 26 + Math.sin(x * 0.05 + T * 0.9 + r) * 12 + Math.sin(x * 0.13 - T * 1.7) * 5;
          const a = this.aurora * (0.25 + 0.2 * Math.sin(x * 0.03 - T * 1.3 + r * 3)) * (r ? 0.7 : 1);
          if (a <= 0.01) continue;
          ctx.globalAlpha = a; ctx.drawImage(this.auroraSpr, x, Math.round(y), 1, Math.round(len));
        }
      }
      ctx.globalAlpha = 1; ctx.globalCompositeOperation = 'source-over';
    }
    // sun & moon
    const sun = this.sunPos();
    if (sun.u > -0.05 && sun.u < 1.05) {
      const vis = 1 - w.cloud * 0.75;
      ctx.fillStyle = css(pal.glow);
      const R = Math.max(4, Math.round(9 * this.k * 2));
      const rings = [[4.2, 0.05], [3, 0.08], [2.1, 0.12], [1.5, 0.2]];
      for (const [m, a] of rings) { ctx.globalAlpha = a * vis; pixelDisc(ctx, sun.x, sun.y, R * m); }
      ctx.globalAlpha = vis; ctx.fillStyle = css(pal.sun); pixelDisc(ctx, sun.x, sun.y, R);
      ctx.fillStyle = css(mixc(pal.sun, [255, 255, 255], 0.6)); pixelDisc(ctx, sun.x - R * 0.25, sun.y - R * 0.25, R * 0.55);
      ctx.globalAlpha = 1;
    }
    const moon = this.moonPos();
    if (moon.u > -0.05 && moon.u < 1.05) {
      const vis = 1 - w.cloud * 0.8;
      const R = Math.max(3, Math.round(7 * this.k * 2));
      ctx.fillStyle = '#b8c6ff';
      for (const [m, a] of [[3.2, 0.04], [2.2, 0.07], [1.5, 0.12]]) { ctx.globalAlpha = a * vis; pixelDisc(ctx, moon.x, moon.y, R * m); }
      ctx.globalAlpha = vis; ctx.fillStyle = '#eef0ff'; pixelDisc(ctx, moon.x, moon.y, R);
      ctx.fillStyle = '#c4c9ec';
      ctx.fillRect(Math.round(moon.x - R * 0.4), Math.round(moon.y - R * 0.2), 2, 2);
      ctx.fillRect(Math.round(moon.x + R * 0.2), Math.round(moon.y + R * 0.3), 3, 2);
      ctx.fillRect(Math.round(moon.x + R * 0.1), Math.round(moon.y - R * 0.5), 1, 1);
      ctx.globalAlpha = 1;
    }
    // far clouds
    this.drawClouds(ctx, 0);
    // layers: summit, far
    this.drawLayer(ctx, this.layers[0]);
    // rainbow
    if (this.rainbow > 0.02) {
      const cols = ['#ff4d6d', '#ff9f43', '#ffe66d', '#7bed9f', '#70a1ff', '#a77bff'];
      const cx = pw * 0.62, cy = gy * 1.15, R0 = gy * 0.95;
      ctx.lineWidth = 2;
      cols.forEach((c, i) => {
        ctx.strokeStyle = c; ctx.globalAlpha = this.rainbow * 0.22;
        ctx.beginPath(); ctx.arc(cx, cy, R0 - i * 2, Math.PI * 1.05, Math.PI * 1.95); ctx.stroke();
      });
      ctx.globalAlpha = 1;
    }
    this.drawLayer(ctx, this.layers[1]);
    this.drawClouds(ctx, 1);
    // distant lightning bolts go behind mid mountains
    this.drawBolts(ctx, false);
    this.drawLayer(ctx, this.layers[2]);
    // bird flocks
    if (this.birds.length) {
      ctx.fillStyle = css(mixc(pal.mtn, pal.hor, 0.35));
      for (const b of this.birds) for (const m of b.members) {
        const x = Math.round(b.x + m.ox), y = Math.round(b.y + m.oy);
        const up = Math.sin(T * 9 + m.ph) > 0;
        ctx.fillRect(x, y, 1, 1);
        if (up) { ctx.fillRect(x - 1, y - 1, 1, 1); ctx.fillRect(x + 1, y - 1, 1, 1); }
        else { ctx.fillRect(x - 1, y, 1, 1); ctx.fillRect(x + 1, y, 1, 1); }
      }
    }
    this.drawLayer(ctx, this.layers[3]);
    // mid fog band
    this.drawFog(ctx, 0);
    this.drawLayer(ctx, this.layers[4]);
    this.drawFog(ctx, 1);
    // back rain / snow
    this.drawRain(ctx, false);
    this.drawSnow(ctx, false);
    this.drawLeaves(ctx, false);
    this.drawStreaks(ctx, false);
    this.drawBolts(ctx, true);
    // overcast darkening at the top
    if (w.cloud > 0.4) {
      const g = ctx.createLinearGradient(0, 0, 0, gy * 0.7);
      const dc = mixc(pal.top, [10, 10, 20], 0.4);
      g.addColorStop(0, css(dc, (w.cloud - 0.4) * 0.9)); g.addColorStop(1, css(dc, 0));
      ctx.fillStyle = g; ctx.fillRect(0, 0, pw, gy);
    }
    if (this.flash > 0.01) { ctx.fillStyle = `rgba(214,210,255,${this.flash * 0.38})`; ctx.fillRect(0, 0, pw, ph); }
  }
  drawLayer(ctx, L) {
    const off = Math.round((((this.scroll * L.f * this.k) % L.P) + L.P) % L.P);
    ctx.drawImage(L.cv, -off, 0);
    if (L.P - off < this.pw) ctx.drawImage(L.cv, L.P - off, 0);
  }
  drawClouds(ctx, depth) {
    const pw = this.pw, gy = this.gy;
    for (const c of this.clouds) {
      if (c.depth !== depth || c.a < 0.02) continue;
      ctx.globalAlpha = c.a * (depth ? 0.95 : 0.7);
      ctx.drawImage(this.cloudSprites[c.s], Math.round(c.x * pw), Math.round(c.y * gy));
    }
    ctx.globalAlpha = 1;
  }
  drawFog(ctx, band) {
    const amt = this.w.fog * 0.9 + this.w.rain * 0.25 + this.w.snow * 0.2;
    if (amt < 0.02) return;
    const sp = band ? 0.32 : 0.16;
    const off = Math.round(((this.scroll * sp * this.k + this.time * (6 + this.w.wind * 30) * (band ? 1.4 : 1)) % 256 + 256) % 256);
    const y = this.gy - (band ? 30 : 52) * this.k * 2;
    ctx.globalAlpha = clamp(amt, 0, 1) * (band ? 0.85 : 0.7);
    for (let x = -off; x < this.pw; x += 256) ctx.drawImage(this.fogCv, x, Math.round(y), 256, Math.round(48 * this.k * 2.2));
    ctx.globalAlpha = 1;
  }
  drawBolts(ctx, near) {
    for (const b of this.bolts) {
      if (b.near !== near || !b.on) continue;
      ctx.fillStyle = near ? '#ffffff' : '#d9d6ff';
      const line = (pts, wdt) => {
        for (let i = 1; i < pts.length; i++) {
          const [x0, y0] = pts[i - 1], [x1, y1] = pts[i];
          const n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)) | 0;
          for (let j = 0; j <= n; j++) { const t = n ? j / n : 0; ctx.fillRect(Math.round(lerp(x0, x1, t)), Math.round(lerp(y0, y1, t)), wdt, 1); }
        }
      };
      ctx.globalAlpha = 0.35; ctx.fillStyle = '#b9b0ff'; line(b.pts, 3);
      ctx.globalAlpha = 1; ctx.fillStyle = near ? '#ffffff' : '#e6e3ff'; line(b.pts, near ? 2 : 1);
      ctx.globalAlpha = 0.8; for (const br of b.branches) line(br, 1);
      ctx.globalAlpha = 1;
    }
  }
  drawRain(ctx, front) {
    if (!this.rain.length) return;
    const pal = this.pal;
    const col = mixc(mixc([170, 190, 230], pal.hor, 0.35), [255, 255, 255], this.flash * 0.6);
    const p = new Path2D();
    for (const d of this.rain) {
      if (d.front !== front) continue;
      const sl = (d.vx + this.windDir * this.w.wind * 140 * d.f) / d.vy;
      const x = d.x, y = Math.round(d.y);
      for (let i = 0; i < d.len; i++) p.rect(Math.round(x - sl * i), y - i, 1, 1);
    }
    ctx.fillStyle = css(col, front ? 0.75 : 0.45); ctx.fill(p);
    // splashes
    ctx.fillStyle = css(col, 0.7);
    for (const s of this.splashes) {
      if (s.front !== front) continue;
      const r = Math.round(1 + s.t * 14), y = Math.round(s.y - Math.sin((s.t / 0.18) * Math.PI) * 2);
      ctx.fillRect(Math.round(s.x - r), y, 1, 1); ctx.fillRect(Math.round(s.x + r), y, 1, 1);
      if (s.t < 0.08) ctx.fillRect(Math.round(s.x), Math.round(s.y - 1), 1, 1);
    }
  }
  drawSnow(ctx, front) {
    if (!this.snow.length) return;
    const c = mixc([255, 255, 255], this.pal.amb, 0.25);
    ctx.fillStyle = css(c, front ? 0.95 : 0.7);
    for (const f of this.snow) {
      if (f.front !== front) continue;
      ctx.fillRect(Math.round(f.x), Math.round(f.y), f.size, f.size);
    }
  }
  drawLeaves(ctx, front) {
    for (const l of this.leaves) {
      if (l.front !== front) continue;
      ctx.fillStyle = css(mulc(l.c, this.litColor()));
      const s = Math.sin(l.rot);
      if (Math.abs(s) > 0.5) ctx.fillRect(Math.round(l.x), Math.round(l.y), 2, 1);
      else ctx.fillRect(Math.round(l.x), Math.round(l.y), 1, 2);
    }
  }
  drawStreaks(ctx, front) {
    if (!this.streaks.length) return;
    const c = mixc(this.pal.hor, [255, 255, 255], 0.5);
    for (const s of this.streaks) {
      if (s.front !== front) continue;
      ctx.fillStyle = css(c, clamp(s.life, 0, 1) * (front ? 0.35 : 0.22));
      ctx.fillRect(Math.round(s.x), Math.round(s.y + Math.sin(s.x * 0.05) * 2), s.len, 1);
    }
  }
  // foreground pixel overlay (in front of the hero)
  drawFront(ctx) {
    this.drawRain(ctx, true);
    this.drawSnow(ctx, true);
    this.drawLeaves(ctx, true);
    this.drawStreaks(ctx, true);
  }

  // ---------------------------------------------------------------- scenery (drawn into fg canvas, unlit)
  drawPillar(ctx, x, gapTop, gapBot, seed) {
    // x, gapTop, gapBot in pixels. Upper pillar ends at gapTop, lower starts at gapBot.
    const cw = this.capW, bw = this.bodyW, ch = this.capH, gy = this.gy;
    const bx = x + Math.round((cw - bw) / 2);
    const so = Math.floor(hash(seed) * 40);
    const upH = gapTop - ch;
    if (upH > 0) ctx.drawImage(this.pillarBody, 0, so + 20, bw, upH, bx, 0, bw, upH);
    ctx.drawImage(this.pillarCap, x, gapTop - ch);
    ctx.drawImage(this.pillarCap, x, gapBot);
    const lowH = gy - (gapBot + ch) + 2;
    if (lowH > 0) ctx.drawImage(this.pillarBody, 0, so, bw, lowH, bx, gapBot + ch, bw, lowH);
    // moss on lower cap top
    const moss = '#4f9a64', mossL = '#86cf72';
    for (let i = 0; i < cw; i++) {
      const h = hash(seed * 3.1 + i * 0.73);
      if (h < 0.75) { ctx.fillStyle = h < 0.3 ? mossL : moss; ctx.fillRect(x + i, gapBot - (h < 0.2 ? 2 : 1), 1, h < 0.2 ? 3 : 2); }
    }
    // snow on lower cap
    if (this.snowCover > 0.05) {
      const d = Math.round(this.snowCover * 3) + 1;
      ctx.fillStyle = '#eef4ff';
      for (let i = -1; i <= cw; i++) { const dd = d + (hash(seed + i) < 0.3 ? 1 : 0); ctx.fillRect(x + i, gapBot - dd, 1, dd); }
      ctx.fillStyle = '#c8d3f0'; ctx.fillRect(x - 1, gapBot, cw + 2, 1);
    }
    // hanging vines under upper cap
    const nv = 2 + Math.floor(hash(seed * 1.3) * 3);
    for (let v = 0; v < nv; v++) {
      const vx = x + 2 + Math.floor(hash(seed * 5.7 + v) * (cw - 4));
      const len = 4 + Math.floor(hash(seed * 2.9 + v) * 12 * this.k * 2);
      for (let j = 0; j < len; j++) {
        const sway = Math.round(Math.sin(this.time * 1.8 + v + j * 0.25 + seed) * (j / len) * (1.2 + this.w.wind * 2.5) + this.windDir * this.w.wind * (j / len) * 2);
        ctx.fillStyle = j % 3 === 0 ? mossL : moss;
        ctx.fillRect(vx + sway, gapTop + j, 1, 1);
      }
    }
    // crystals (emissive: recorded and drawn after lighting)
    const col = CRYSTAL_COLS[Math.floor(hash(seed * 9.1) * CRYSTAL_COLS.length)];
    const nc = 2 + Math.floor(hash(seed * 4.4) * 2);
    for (let c = 0; c < nc; c++) {
      const cx = x + 3 + Math.floor(hash(seed * 7.7 + c) * (cw - 6));
      const h = 3 + Math.floor(hash(seed * 6.1 + c) * 5 * this.k * 2);
      this.crystals.push({ x: cx, y: gapBot - 1, h, up: true, col });
    }
    if (hash(seed * 8.3) < 0.6) {
      const cx = x + 3 + Math.floor(hash(seed * 3.3) * (cw - 6));
      this.crystals.push({ x: cx, y: gapTop, h: 3 + Math.floor(hash(seed * 2.2) * 4), up: false, col });
    }
  }
  drawGround(ctx, ipx) {
    const TW = this.groundTile.width;
    const base = ipx !== undefined ? ipx : Math.round(this.scroll * this.k);
    const off = ((base % TW) + TW) % TW;
    const y = this.gy - this.groundOff;
    for (let x = -off; x < this.pw + 1; x += TW) ctx.drawImage(this.groundTile, x, y);
    // wet sheen when raining
    if (this.w.rain > 0.2) {
      ctx.fillStyle = `rgba(160,190,255,${this.w.rain * 0.25})`;
      ctx.fillRect(0, this.gy + 4, this.pw + 1, 1);
    }
  }
  drawEmissive(ctx) {
    const pulse = 0.75 + 0.25 * Math.sin(this.time * 3);
    for (const c of this.crystals) {
      const lightC = mixc(c.col, [255, 255, 255], 0.55);
      for (let i = 0; i < c.h; i++) {
        const w = i < c.h * 0.35 ? 0 : 1;
        const yy = c.up ? c.y - i : c.y + i;
        ctx.fillStyle = css(c.col);
        ctx.fillRect(c.x - w, yy, 1 + w * 2, 1);
        ctx.fillStyle = css(lightC, pulse);
        ctx.fillRect(c.x, yy, 1, 1);
      }
    }
  }
  // additive glows at display resolution
  drawGlows(dctx, ps, ox, oy, glowSprite) {
    const pal = this.pal, night = 1 - pal.light;
    dctx.globalCompositeOperation = 'lighter';
    // crystal glows
    const pulse = 0.8 + 0.2 * Math.sin(this.time * 3);
    for (const c of this.crystals) {
      const r = (10 + c.h * 2.4) * ps;
      dctx.globalAlpha = (0.18 + night * 0.4) * pulse;
      const cx = c.x * ps + ox + (this.crystalOx || 0), cy = (c.up ? c.y - c.h / 2 : c.y + c.h / 2) * ps + oy;
      dctx.drawImage(glowSprite(c.col), cx - r, cy - r, r * 2, r * 2);
    }
    // god rays at low sun
    const sun = this.sunPos();
    const rayAmt = clamp(1 - Math.abs(pal.lightRaw - 0.6) / 0.35, 0, 1) * (1 - this.w.cloud) * (sun.u > 0 && sun.u < 1 ? 1 : 0);
    if (rayAmt > 0.02 && !this.lowFx) {
      const sx = sun.x * ps + ox, sy = sun.y * ps + oy;
      const len = this.ph * ps * 1.4;
      for (let i = 0; i < 7; i++) {
        const a = Math.PI * 0.5 + (i - 3) * 0.22 + Math.sin(this.time * 0.2 + i) * 0.05 + (sun.u < 0.5 ? -0.5 : 0.5);
        const wid = 0.05 + 0.03 * Math.sin(this.time * 0.5 + i * 2);
        const g = dctx.createRadialGradient(sx, sy, 0, sx, sy, len);
        g.addColorStop(0, css(pal.glow, 0.16 * rayAmt)); g.addColorStop(1, css(pal.glow, 0));
        dctx.fillStyle = g;
        dctx.beginPath(); dctx.moveTo(sx, sy);
        dctx.lineTo(sx + Math.cos(a - wid) * len, sy + Math.sin(a - wid) * len);
        dctx.lineTo(sx + Math.cos(a + wid) * len, sy + Math.sin(a + wid) * len);
        dctx.closePath(); dctx.fill();
      }
    }
    // fireflies
    const ff = clamp((0.55 - pal.lightRaw) * 2.5, 0, 1) * (1 - this.w.rain) * (1 - this.w.snow) * (1 - this.w.wind * 0.6);
    if (ff > 0.02) {
      const spr = glowSprite([200, 255, 140]);
      for (const f of this.fireflies) {
        const x = ((f.x * this.pw - this.scroll * this.k * 0.5 + Math.sin(this.time * f.sp + f.ph) * 14) % this.pw + this.pw) % this.pw;
        const y = f.y * this.gy + Math.sin(this.time * f.sp * 1.7 + f.ph * 2) * 8;
        const blink = Math.max(0, Math.sin(this.time * f.sp * 2.2 + f.ph));
        dctx.globalAlpha = ff * blink;
        const r = 6 * ps * f.r;
        dctx.drawImage(spr, x * ps + ox - r, y * ps + oy - r, r * 2, r * 2);
        dctx.fillStyle = '#f4ffd0';
        dctx.fillRect(Math.round(x) * ps + ox, Math.round(y) * ps + oy, ps, ps);
      }
    }
    dctx.globalAlpha = 1;
    dctx.globalCompositeOperation = 'source-over';
  }
}
