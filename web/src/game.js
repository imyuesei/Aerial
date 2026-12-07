'use strict';
// =====================================================================
//  AERIAL — core loop & mechanics.
//  Mechanics follow the classic open-source flap-game model (FlapPyBird):
//  fixed 30 Hz simulation, gravity +1 px/tick, flap sets vy = -9,
//  terminal velocity 10, pipes scroll 4 px/tick, gap 100 px on a
//  512 px-tall world. Rendering is interpolated for smooth 60+ fps.
// =====================================================================
const STEP = 1 / 30;
const PIPE_W = 52, BODY_W = 46, CAP_H = 24, GAP = 100, SPACING = 148;
const PIPE_V = 4, GRAV = 1, FLAP_V = -9, MAX_V = 10, R = 11.5;
const R_BRUSH = R + 6; // outer 'balance' zone: touching it only makes the hero wobble (visual)

const cv = document.getElementById('game');
const ctx = cv.getContext('2d', { alpha: false });
const pc = makeCanvas(1, 1), pctx = pc.getContext('2d');
const fg = makeCanvas(1, 1), fgx = fg.getContext('2d');
const mask = makeCanvas(1, 1), mx = mask.getContext('2d');
const fx = makeCanvas(1, 1), fxx = fx.getContext('2d');
// hero layers (normal + additive light) kept apart from the scrolling scenery so the scenery can be
// placed with sub-pixel precision on screen while everything stays pixel art
const hc = makeCanvas(1, 1), hcx = hc.getContext('2d');
const ha = makeCanvas(1, 1), hax = ha.getContext('2d');

const env = new Env();
const hero = new Hero();
const sfx = new Sound();

let DW, DH, pw, ph, ps, k, D, WW, PX = 57, VX = 0, VW = 1;
const blurCv = makeCanvas(1, 1), blurCtx = blurCv.getContext('2d');
let vignette = null;
// performance: render resolution cap (display canvas height) chosen per device, lowered
// automatically if frames run long. Pixel art is upscaled, so a lower cap costs little visually.
const QUALITY = [1100, 900, 720];
let qLevel = 0;
const vigCv = makeCanvas(1, 1);

function loadBest() { try { return +localStorage.getItem('aerial_best') || 0; } catch (e) { return 0; } }
function saveBest(v) { try { localStorage.setItem('aerial_best', String(v)); } catch (e) { /* ignore */ } }

const S = {
  mode: 'title', y: 244, py: 244, vy: 0, flapped: false, flapQ: false,
  pipes: [], score: 0, best: loadBest(), newBest: false,
  scrollTicks: 0, acc: 0, alpha: 0, time: 0,
  landed: false, panelT: 0, shake: 0, white: 0, pop: 0, fade: 1,
  caption: { text: '', t: 99 }, lastPhase: '', muted: false, help: true,
  paused: false, menuOpen: false, ryOff: 0, ui: { sound: null, rows: [], score: null },
};

function resize() {
  const cw = window.innerWidth, ch = window.innerHeight;
  const dpr = Math.max(0.5, Math.min(window.devicePixelRatio || 1, 2, QUALITY[qLevel] / ch));
  cv.width = Math.round(cw * dpr); cv.height = Math.round(ch * dpr);
  cv.style.width = cw + 'px'; cv.style.height = ch + 'px';
  DW = cv.width; DH = cv.height;
  // portrait play area (9:16) like the phone original; full width on narrow screens
  VW = Math.min(DW, Math.round(DH * 9 / 16));
  VX = Math.floor((DW - VW) / 2);
  ps = Math.max(1, Math.round(DH / 256));
  ph = Math.ceil(DH / ps); pw = Math.ceil(VW / ps);
  k = ph / 512; D = k * ps; WW = pw / k;
  PX = clamp(WW * 0.2, 50, 250);
  blurCv.width = Math.max(4, Math.round(pw / 6)); blurCv.height = Math.max(4, Math.round(ph / 6));
  for (const c of [pc, fx, hc, ha]) { c.width = pw; c.height = ph; }
  for (const c of [fg, mask]) { c.width = pw + 1; c.height = ph; } // +1: room for the sub-pixel shift
  env.resize(pw, ph, k);
  // vignette pre-rendered once at low res (a full-screen gradient fill per frame is costly on phones)
  vigCv.width = Math.max(8, Math.round(VW / 4)); vigCv.height = Math.max(8, Math.round(DH / 4));
  const vg = vigCv.getContext('2d'), vw = vigCv.width, vh = vigCv.height;
  vignette = vg.createRadialGradient(vw / 2, vh / 2, Math.min(vw, vh) * 0.35, vw / 2, vh / 2, Math.hypot(vw, vh) * 0.62);
  vignette.addColorStop(0, 'rgba(8,4,24,0)'); vignette.addColorStop(1, 'rgba(8,4,24,0.55)');
  vg.clearRect(0, 0, vw, vh); vg.fillStyle = vignette; vg.fillRect(0, 0, vw, vh);
  env.lowFx = qLevel >= 2;
}
window.addEventListener('resize', resize);
resize();

// ------------------------------------------------------------------ mechanics
function newGapY() { return rand(0, BASEY * 0.6 - GAP) + BASEY * 0.2; }
function addPipe(x) { S.pipes.push({ x, px: x, gap: newGapY(), scored: false, seed: Math.random() * 1000 }); }
function ensurePipes() {
  if (!S.pipes.length) addPipe(Math.max(WW + 20, PX + 420));
  while (S.pipes[S.pipes.length - 1].x < WW + 60) addPipe(S.pipes[S.pipes.length - 1].x + SPACING);
}
function circleRect(cx, cy, r, x, y, w, h) {
  const nx = clamp(cx, x, x + w), ny = clamp(cy, y, y + h);
  const dx = cx - nx, dy = cy - ny;
  return dx * dx + dy * dy < r * r;
}
function crashed() {
  if (S.y + R >= BASEY - 1) return 'ground';
  const off = (PIPE_W - BODY_W) / 2;
  for (const p of S.pipes) {
    if (p.x > PX + R + 2 || p.x + PIPE_W < PX - R - 2) continue;
    const top = p.gap, bot = p.gap + GAP;
    if (circleRect(PX, S.y, R, p.x + off, -1e4, BODY_W, top - CAP_H + 1e4) ||
        circleRect(PX, S.y, R, p.x, top - CAP_H, PIPE_W, CAP_H) ||
        circleRect(PX, S.y, R, p.x, bot, PIPE_W, CAP_H) ||
        circleRect(PX, S.y, R, p.x + off, bot + CAP_H, BODY_W, 1e4)) return 'pipe';
  }
  return null;
}
// outer-zone contact: returns contact point + normal (pointing from obstacle to hero), or null
function brushContact() {
  if (S.y + R_BRUSH >= BASEY) return { x: PX, y: BASEY, nx: 0, ny: -1, ground: true };
  const off = (PIPE_W - BODY_W) / 2;
  for (const p of S.pipes) {
    if (p.brushed || p.x > PX + R_BRUSH + 2 || p.x + PIPE_W < PX - R_BRUSH - 2) continue;
    const top = p.gap, bot = p.gap + GAP;
    const rects = [[p.x + off, -1e4, BODY_W, top - CAP_H + 1e4], [p.x, top - CAP_H, PIPE_W, CAP_H], [p.x, bot, PIPE_W, CAP_H], [p.x + off, bot + CAP_H, BODY_W, 1e4]];
    for (const [x, y, w, h] of rects) {
      const nx = clamp(PX, x, x + w), ny = clamp(S.y, y, y + h);
      const dx = PX - nx, dy = S.y - ny, d = Math.hypot(dx, dy);
      if (d < R_BRUSH) { p.brushed = true; return { x: nx, y: ny, nx: d ? dx / d : -1, ny: d ? dy / d : 0, ground: false }; }
    }
  }
  return null;
}
function tick() {
  if (S.mode === 'title' || S.mode === 'ready') { S.scrollTicks++; return; }
  if (S.mode === 'play') {
    S.scrollTicks++;
    if (S.flapQ) {
      S.flapQ = false;
      if (S.y > -48) { S.vy = FLAP_V; S.flapped = true; const m = hero.flap(); sfx.flap(m); }
    }
    const c = crashed();
    if (c) { die(c); return; }
    if (S.brushCD > 0) S.brushCD--;
    else {
      const b = brushContact();
      if (b) { const t = hero.stumble(b.nx, b.ny, b.x, b.y, b.ground); if (t) { sfx.stumble(t, b.ground); S.shake = Math.max(S.shake, 0.22); } S.brushCD = b.ground ? 30 : 12; }
    }
    for (const p of S.pipes) {
      if (!p.scored && p.x + PIPE_W / 2 <= PX) { p.scored = true; S.score++; S.pop = 1; sfx.score(S.score); }
    }
    if (S.vy < MAX_V && !S.flapped) S.vy += GRAV;
    S.flapped = false;
    S.py = S.y;
    S.y += Math.min(S.vy, BASEY - (S.y + R));
    for (const p of S.pipes) { p.px = p.x; p.x -= PIPE_V; }
    if (S.pipes.length && S.pipes[0].x < -PIPE_W - 10) S.pipes.shift();
    ensurePipes();
    return;
  }
  if (S.mode === 'dead') {
    S.py = S.y;
    if (S.y + R < BASEY) {
      if (S.vy < 15) S.vy += 2;
      S.y += Math.min(S.vy, BASEY - (S.y + R));
    } else if (!S.landed) { S.landed = true; S.panelT = 0; hero.land(); sfx.land(); S.shake = Math.max(S.shake, 0.4); }
  }
}
function die(cause) {
  S.mode = 'dead';
  for (const p of S.pipes) p.px = p.x;
  S.py = S.y;
  S.landed = cause === 'ground';
  S.panelT = 0; S.shake = 1; S.white = 1;
  hero.die(); if (S.landed) hero.land();
  sfx.hit();
  if (S.score > S.best) { S.best = S.score; S.newBest = true; saveBest(S.best); } else S.newBest = false;
}
function startGame() {
  S.menuOpen = false; S.paused = false;
  S.mode = 'play'; S.vy = 0; S.score = 0; S.pipes = []; S.newBest = false; S.help = false; S.brushCD = 0;
  ensurePipes();
  sfx.start();
}
function toReady() {
  S.mode = 'ready'; S.y = S.py = 244; S.ryOff = 0; S.vy = 0; S.pipes = []; S.landed = false;
  hero.reset();
}
// Input is applied the instant the touch arrives instead of waiting for the next 30 Hz tick.
// The tick runs early and its time is borrowed from the accumulator (acc goes negative), so the
// simulation still advances exactly 30 ticks per second and the physics stay identical.
function flapNow() {
  const before = S.mode === 'play' ? heroRenderY() : S.y;
  S.flapQ = true;
  tick();
  S.acc = Math.max(S.acc - STEP, -STEP);
  S.alpha = S.acc / STEP;
  // the tick lands mid-frame; blend away the tiny positional step over a few ms so the
  // direction change is instant but the sprite never pops
  if (S.mode === 'play') S.ryOff = clamp(S.ryOff + before - heroRenderY(), -24, 24);
}
function press() {
  sfx.init();
  if (S.mode === 'title' || S.mode === 'ready') { startGame(); S.acc = 0; flapNow(); }
  else if (S.mode === 'play') flapNow();
  else if (S.mode === 'dead' && S.landed && S.panelT > 0.7) toReady();
}

// ------------------------------------------------------------------ input
window.addEventListener('keydown', (e) => {
  if (e.repeat) return;
  const key = e.key.toLowerCase();
  if (key === 'p' || key === 'escape') { if (S.mode === 'play') setPaused(!S.paused); else S.menuOpen = false; return; }
  if (S.paused) return;
  if (e.code === 'Space' || key === 'arrowup' || key === 'enter') { e.preventDefault(); S.menuOpen = false; press(); return; }
  const wi = '123456'.indexOf(e.key);
  if (wi >= 0) { env.setWeather(WEATHER_ORDER[wi]); return; }
  if (key === 't') { env.t = (env.t + 0.125) % 1; return; }
  if (key === 'm') { S.muted = !S.muted; sfx.setMuted(S.muted); return; }
  if (key === 'h') { S.help = !S.help; return; }
});
const inBox = (b, x, y) => b && x >= b.x && x <= b.x + b.w && y >= b.y && y <= b.y + b.h;
function setPaused(p) {
  if (S.mode !== 'play' && p) return;
  S.paused = p; S.flapQ = false;
  if (p) sfx.suspend(); else { sfx.resume(); last = performance.now(); }
}
cv.addEventListener('pointerdown', (e) => {
  e.preventDefault();
  const r = cv.getBoundingClientRect();
  const x = (e.clientX - r.left) * (cv.width / r.width), y = (e.clientY - r.top) * (cv.height / r.height);
  if (S.mode === 'title' || S.mode === 'ready') {
    if (inBox(S.ui.sound, x, y)) { sfx.init(); S.menuOpen = !S.menuOpen; return; }
    if (S.menuOpen) {
      const row = S.ui.rows.find((b) => inBox(b, x, y));
      if (row) { sfx.init(); sfx.setChannel(row.key, !sfx.ch[row.key]); return; }
      S.menuOpen = false; return; // tap outside closes the menu
    }
  }
  if (S.mode === 'play' && inBox(S.ui.score, x, y)) { setPaused(!S.paused); return; }
  if (S.paused) return;
  press();
});
cv.addEventListener('touchstart', (e) => e.preventDefault(), { passive: false });
// Mobile browsers only allow audio to start on a completed gesture (touchend / pointerup / click),
// not on touch-down, so unlock and resume the audio context on those too.
for (const ev of ['touchend', 'pointerup', 'click', 'keydown']) window.addEventListener(ev, () => { if (!S.paused) sfx.unlock(); }, { passive: true });
document.addEventListener('visibilitychange', () => {
  if (document.hidden) { if (S.mode === 'play') S.paused = true; sfx.suspend(); }
  else { if (!S.paused) sfx.resume(); last = performance.now(); }
});

// hooks for the Android wrapper (app sent to background / brought back)
window.appPause = () => { if (S.mode === 'play') S.paused = true; sfx.suspend(); };
window.appResume = () => { if (!S.paused) sfx.resume(); last = performance.now(); };
// the review keys only make sense with a keyboard
S.help = !!(window.matchMedia && window.matchMedia('(any-pointer: fine)').matches);
env.onThunder = (dist) => { sfx.thunder(dist); if (dist < 0.35) S.shake = Math.max(S.shake, 0.35); };
env.onWeather = (type) => setCaption(type);
function setCaption(type) { S.caption.text = phaseName(env.t) + '  -  ' + WEATHER_NAMES[type || env.wType]; S.caption.t = 0; }

// ------------------------------------------------------------------ frame
// Where to draw the hero between ticks. During play we draw where the next tick will put it
// (the physics are deterministic until the next tap, and a tap ticks immediately), so what you
// see is the live state rather than one tick in the past.
function heroRenderY() {
  const a = S.alpha;
  if (S.mode === 'play') {
    if (a < 0) return lerp(S.py, S.y, 1 + a);
    const vNext = S.vy < MAX_V ? S.vy + GRAV : S.vy;
    return S.y + Math.min(vNext, BASEY - (S.y + R)) * a;
  }
  return lerp(S.py, S.y, clamp(a, 0, 1));
}
function update(dt) {
  S.time += dt;
  S.acc += dt;
  let guard = 0;
  while (S.acc >= STEP && guard++ < 8) { tick(); S.acc -= STEP; }
  if (guard >= 8) S.acc = 0;
  S.alpha = S.acc / STEP;
  if (S.mode === 'title' || S.mode === 'ready') {
    S.y = S.py = 244 + Math.sin(S.time * 3.2) * 8;
  }
  const moving = S.mode !== 'dead';
  const scroll = (S.scrollTicks + (moving ? S.alpha : 0)) * PIPE_V;
  S.scroll = scroll;
  env.update(dt, scroll);
  S.ryOff *= Math.exp(-dt * 30);
  const ry = heroRenderY() + S.ryOff;
  hero.update(dt, PX, ry, S.vy * 30, env, scroll, S.mode);
  sfx.update(dt, env, { mode: S.mode, vy: S.vy * 30 });
  S.shake *= Math.exp(-dt * 7); S.white *= Math.exp(-dt * 6); S.pop *= Math.exp(-dt * 8);
  if (S.landed) S.panelT += dt;
  S.caption.t += dt;
  const ph_ = phaseName(env.t);
  if (ph_ !== S.lastPhase) { if (S.lastPhase) setCaption(); S.lastPhase = ph_; }
  if (S.mode !== 'title') S.fade = Math.max(0, S.fade - dt * 2.5); else S.fade = Math.min(1, S.fade + dt * 2);
}

function glowSprite(col) { return hero.glow(col); }

function render() {
  const scroll = S.scroll, a = S.alpha;
  // --- pixel-art world
  // Smooth scrolling: pillars and ground are rasterized at whole art pixels (crisp pixel art), and the
  // remaining fraction of a pixel is applied when the layer is placed on screen at full resolution,
  // so they glide evenly every frame instead of stepping in uneven 1-2 art-pixel jumps.
  const fs = scroll * k, fi = Math.floor(fs), ff = fs - fi;
  env.crystals.length = 0;
  env.drawBack(pctx);
  fgx.clearRect(0, 0, pw + 1, ph);
  for (const p of S.pipes) {
    const x = S.mode === 'play' ? p.x - PIPE_V * a : p.x;
    const xp = Math.round(x * k + ff);
    if (xp > pw + 4 || xp + env.capW < -4) continue;
    env.drawPillar(fgx, xp, Math.round(p.gap * k), Math.round((p.gap + GAP) * k), p.seed);
  }
  env.drawGround(fgx, fi);
  // lighting: multiply by ambient color, masked to opaque scenery pixels
  mx.clearRect(0, 0, pw + 1, ph); mx.drawImage(fg, 0, 0);
  fgx.globalCompositeOperation = 'multiply'; fgx.fillStyle = css(env.litColor()); fgx.fillRect(0, 0, pw + 1, ph);
  fgx.globalCompositeOperation = 'destination-in'; fgx.drawImage(mask, 0, 0);
  fgx.globalCompositeOperation = 'source-over';
  env.drawEmissive(fgx);
  if (VW < DW) { blurCtx.imageSmoothingEnabled = true; blurCtx.drawImage(pc, 0, 0, blurCv.width, blurCv.height); blurCtx.drawImage(fg, 0, 0, blurCv.width, blurCv.height); }
  hcx.clearRect(0, 0, pw, ph); hax.clearRect(0, 0, pw, ph);
  hero.drawPixel(hcx, k, scroll, env, hax);
  // --- display
  const sh = S.shake * 6 * ps;
  const ox = VX + Math.round(rand(-sh, sh)), oy = Math.round(rand(-sh, sh));
  ctx.setTransform(1, 0, 0, 1, 0, 0);
  ctx.fillStyle = '#05061a'; ctx.fillRect(0, 0, DW, DH);
  if (VW < DW) {
    // side panels: a soft, dim echo of the live scene
    ctx.imageSmoothingEnabled = true;
    const sw = DW, shh = sw * blurCv.height / blurCv.width;
    ctx.drawImage(blurCv, 0, (DH - shh) / 2, sw, shh);
    ctx.fillStyle = 'rgba(6,4,22,0.62)'; ctx.fillRect(0, 0, DW, DH);
  }
  ctx.save();
  ctx.beginPath(); ctx.rect(VX, 0, VW, DH); ctx.clip();
  ctx.imageSmoothingEnabled = false;
  ctx.drawImage(pc, ox, oy, pw * ps, ph * ps);
  const fgOx = ox - ff * ps;
  ctx.drawImage(fg, fgOx, oy, (pw + 1) * ps, ph * ps);
  ctx.globalCompositeOperation = 'lighter'; ctx.drawImage(ha, ox, oy, pw * ps, ph * ps);
  ctx.globalCompositeOperation = 'source-over'; ctx.drawImage(hc, ox, oy, pw * ps, ph * ps);
  env.crystalOx = -ff * ps;
  env.drawGlows(ctx, ps, ox, oy, glowSprite);
  hero.drawBloom(ctx, D, ox, oy, env);
  fxx.clearRect(0, 0, pw, ph);
  env.drawFront(fxx);
  ctx.imageSmoothingEnabled = false;
  ctx.drawImage(fx, ox, oy, pw * ps, ph * ps);
  // --- post
  ctx.imageSmoothingEnabled = true; ctx.drawImage(vigCv, VX, 0, VW, DH);
  if (env.w.storm > 0.05) { ctx.fillStyle = `rgba(6,6,20,${env.w.storm * 0.18})`; ctx.fillRect(0, 0, DW, DH); }
  if (S.white > 0.01) { ctx.fillStyle = `rgba(255,240,250,${S.white * 0.7})`; ctx.fillRect(0, 0, DW, DH); }
  drawUI();
  ctx.restore();
  if (VW < DW) { ctx.fillStyle = 'rgba(170,220,255,0.18)'; ctx.fillRect(VX - 2, 0, 2, DH); ctx.fillRect(VX + VW, 0, 2, DH); }
}

// largest integer text scale <= desired that keeps `str` within maxW pixels
function fit(str, desired, maxW) { return Math.max(1, Math.min(Math.round(desired), Math.floor(maxW / (String(str).length * 6)))); }

function drawUI() {
  const u = ps; // one art pixel
  const cx = VX + VW / 2;
  // title
  if (S.fade > 0.01) {
    const s = Math.max(2, fit('AERIAL', DH / 70, VW * 0.8));
    const ty = DH * 0.18 + Math.sin(S.time * 1.5) * u * 2;
    ctx.globalCompositeOperation = 'lighter';
    ctx.globalAlpha = S.fade * 0.35;
    for (const [dx, dy] of [[-1, 0], [1, 0], [0, -1], [0, 1]]) drawText(ctx, 'AERIAL', cx + dx * s * 0.8, ty + dy * s * 0.8, s, '#7fd8ff', 'center', null);
    ctx.globalCompositeOperation = 'source-over';
    ctx.globalAlpha = S.fade;
    drawText(ctx, 'AERIAL', cx, ty, s, '#f4fbff', 'center', 'rgba(40,20,80,0.6)');
    const msg = 'TAP  OR  SPACE  TO  FLY';
    if (Math.sin(S.time * 4) > -0.3) drawText(ctx, msg, cx, DH * 0.72, fit(msg, s / 3, VW * 0.9), '#ffffff');
    ctx.globalAlpha = 1;
  }
  if (S.mode === 'ready' && Math.sin(S.time * 4) > -0.3) drawText(ctx, 'TAP  TO  FLY', cx, DH * 0.7, fit('TAP  TO  FLY', DH / 210, VW * 0.9), '#ffffff');
  // score
  if (S.mode === 'play' || S.mode === 'dead') {
    const s = Math.max(2, Math.round(Math.min(DH / 90, VW / 40) * (1 + S.pop * 0.25)));
    const y = DH * 0.07 - S.pop * u * 3;
    ctx.globalCompositeOperation = 'lighter'; ctx.globalAlpha = 0.18 + S.pop * 0.4;
    const go = Math.max(1, Math.round(s * 0.6));
    for (const [dx, dy] of [[-1, 0], [1, 0], [0, -1], [0, 1]]) drawText(ctx, S.score, Math.round(cx) + dx * go, Math.round(y) + dy * go, s, '#8fe9ff', 'center', null);
    ctx.globalCompositeOperation = 'source-over'; ctx.globalAlpha = 1;
    drawText(ctx, S.score, Math.round(cx), Math.round(y), s, '#ffffff');
    const dpr = cv.width / cv.getBoundingClientRect().width || 1;
    const bw = Math.max(textWidth(S.score, s) + s * 8, 72 * dpr), bh = Math.max(s * 13, 60 * dpr);
    S.ui.score = { x: cx - bw / 2, y: Math.max(0, y + s * 3.5 - bh / 2), w: bw, h: bh };
    if (S.mode === 'play' && !S.paused) { // tiny pause hint under the score
      const hs = Math.max(1, Math.round(s / 4));
      ctx.globalAlpha = 0.35; ctx.fillStyle = '#ffffff';
      ctx.fillRect(cx - hs * 3, y + s * 9, hs * 2, hs * 5); ctx.fillRect(cx + hs, y + s * 9, hs * 2, hs * 5);
      ctx.globalAlpha = 1;
    }
  } else S.ui.score = null;
  // game over panel, laid out on an 80 x 62 unit grid
  if (S.mode === 'dead' && S.landed) {
    const t = clamp(S.panelT / 0.4, 0, 1), e = ease.out3(t);
    const s = Math.max(1, Math.floor(Math.min(VW * 0.88 / 80, DH * 0.55 / 62, DH / 120)));
    const w = s * 80, h = s * 62;
    const x = Math.round(cx - w / 2), y = Math.round(DH * 0.22 + (1 - e) * DH * 0.1);
    ctx.globalAlpha = e;
    ctx.fillStyle = 'rgba(16,10,40,0.74)';
    ctx.fillRect(x, y, w, h);
    ctx.fillStyle = 'rgba(160,220,255,0.6)';
    ctx.fillRect(x, y, w, s); ctx.fillRect(x, y + h - s, w, s); ctx.fillRect(x, y, s, h); ctx.fillRect(x + w - s, y, s, h);
    drawText(ctx, 'FALLEN', cx, y + s * 5, s * 2, '#ffd7e6');
    if (S.newBest && Math.sin(S.time * 8) > -0.2) drawText(ctx, 'NEW BEST', cx, y + s * 24, s, '#ffe27a');
    drawText(ctx, 'SCORE', cx - s * 20, y + s * 35, s, '#a9c8ff');
    drawText(ctx, S.score, cx - s * 20, y + s * 45, s * 2, '#ffffff');
    drawText(ctx, 'BEST', cx + s * 20, y + s * 35, s, '#a9c8ff');
    drawText(ctx, S.best, cx + s * 20, y + s * 45, s * 2, S.newBest ? '#ffe27a' : '#ffffff');
    const again = 'TAP TO FLY AGAIN';
    if (S.panelT > 0.7 && Math.sin(S.time * 4) > -0.3) drawText(ctx, again, cx, y + h + s * 6, fit(again, s, VW * 0.9), '#ffffff');
    ctx.globalAlpha = 1;
  }
  // review/debug help (bottom)
  if (S.help && (S.mode === 'title' || S.mode === 'ready')) {
    const msg = '1-6 WEATHER  T TIME  M MUTE  H HIDE';
    const s = fit(msg, DH / 320, VW * 0.9);
    ctx.globalAlpha = 0.6;
    drawText(ctx, msg, cx, DH - s * 14, s, '#e8f0ff');
    ctx.globalAlpha = 1;
  }
  if (S.mode === 'title' || S.mode === 'ready') drawSoundMenu(); else S.ui.sound = null;
  if (S.paused) {
    ctx.fillStyle = 'rgba(8,4,26,0.55)'; ctx.fillRect(VX, 0, VW, DH);
    const s = fit('PAUSED', DH / 90, VW * 0.7);
    drawText(ctx, 'PAUSED', cx, DH * 0.4, s, '#ffffff');
    const m = 'TAP THE SCORE TO RESUME';
    drawText(ctx, m, cx, DH * 0.4 + s * 12, fit(m, s / 3, VW * 0.9), '#bfe6ff');
  }
  if (S.muted) { const s = Math.max(1, Math.round(DH / 300)); drawText(ctx, 'MUTED', VX + VW - s * 6, s * 6, s, '#ffb0c0', 'right'); }
}

const ICON_SPK = ['00010000', '00110100', '11110010', '11110010', '11110010', '00110100', '00010000'];
const ICON_OFF = ['00010000', '00110000', '11110101', '11110010', '11110101', '00110000', '00010000'];
function drawIcon(rows, x, y, s, col) {
  ctx.fillStyle = col;
  rows.forEach((r, j) => { for (let i = 0; i < r.length; i++) if (r[i] === '1') ctx.fillRect(x + i * s, y + j * s, s, s); });
}
function drawSoundMenu() {
  const dpr = cv.width / cv.getBoundingClientRect().width || 1;
  const s = Math.max(1, Math.min(Math.round(DH / 300), Math.floor(VW / 140)));
  const minH = Math.round(44 * dpr);
  const bh = Math.max(s * 13, minH), pad = s * 4;
  const bx = VX + s * 5, by = s * 5;
  const allOff = !sfx.ch.music && !sfx.ch.score && !sfx.ch.ambient;
  const label = 'SOUND';
  const bw = pad * 2 + s * 9 + textWidth(label, s) + s * 10;
  S.ui.sound = { x: bx, y: by, w: bw, h: bh };
  ctx.fillStyle = S.menuOpen ? 'rgba(30,22,70,0.85)' : 'rgba(16,10,40,0.6)'; ctx.fillRect(bx, by, bw, bh);
  ctx.fillStyle = 'rgba(160,220,255,0.55)';
  ctx.fillRect(bx, by, bw, s); ctx.fillRect(bx, by + bh - s, bw, s); ctx.fillRect(bx, by, s, bh); ctx.fillRect(bx + bw - s, by, s, bh);
  const ty = by + Math.round((bh - 7 * s) / 2);
  drawIcon(allOff ? ICON_OFF : ICON_SPK, bx + pad, ty, s, '#ffffff');
  drawText(ctx, label, bx + pad + s * 10, ty, s, '#ffffff', 'left');
  // dropdown arrow
  const ax = bx + bw - pad - s * 5, ay = ty + s * (S.menuOpen ? 4 : 2);
  ctx.fillStyle = '#bfe6ff';
  for (let i = 0; i < 3; i++) ctx.fillRect(ax + i * s, S.menuOpen ? ay - i * s : ay + i * s, (5 - i * 2) * s, s);
  S.ui.rows = [];
  if (!S.menuOpen) return;
  const opts = [['music', 'MUSIC'], ['score', 'SCORE SOUNDS'], ['ambient', 'AMBIENT + JUMPS']];
  const rw = Math.max(bw, pad * 2 + s * 11 + textWidth('AMBIENT + JUMPS', s) + s * 8 + textWidth('OFF', s));
  let y = by + bh + s;
  ctx.fillStyle = 'rgba(16,10,40,0.85)'; ctx.fillRect(bx, y, rw, bh * opts.length + s * 2);
  ctx.fillStyle = 'rgba(160,220,255,0.4)'; ctx.fillRect(bx, y, rw, s); ctx.fillRect(bx, y + bh * opts.length + s, rw, s);
  y += s;
  for (const [key, name] of opts) {
    const on = sfx.ch[key];
    const yy = y + Math.round((bh - 7 * s) / 2);
    // checkbox
    ctx.fillStyle = '#bfe6ff';
    const cxb = bx + pad;
    ctx.fillRect(cxb, yy, s * 7, s); ctx.fillRect(cxb, yy + s * 6, s * 7, s); ctx.fillRect(cxb, yy, s, s * 7); ctx.fillRect(cxb + s * 6, yy, s, s * 7);
    if (on) { ctx.fillStyle = '#8fffc0'; ctx.fillRect(cxb + s * 2, yy + s * 2, s * 3, s * 3); }
    drawText(ctx, name, cxb + s * 11, yy, s, on ? '#ffffff' : '#8890b8', 'left');
    drawText(ctx, on ? 'ON' : 'OFF', bx + rw - pad, yy, s, on ? '#8fffc0' : '#ff9fb0', 'right');
    S.ui.rows.push({ x: bx, y, w: rw, h: bh, key });
    y += bh;
  }
}

let last = performance.now();
// Frame pacing: measure the screen's refresh interval, then render every frame on 60/90 Hz
// screens and every other frame on 120/144 Hz screens, so frames are evenly spaced (no judder).
let perfAcc = 0, perfN = 0, perfSlow = 0, perfT = 0;
let rafPrev = 0, rafIntervals = [], frameDiv = 1, frameCount = 0, refreshMs = 16.7;
function frame(now) {
  requestAnimationFrame(frame);
  if (rafPrev) {
    const iv = now - rafPrev;
    if (rafIntervals.length < 90 && iv > 4 && iv < 40) {
      rafIntervals.push(iv);
      if (rafIntervals.length === 90) {
        const sorted = rafIntervals.slice().sort((x, y) => x - y);
        refreshMs = sorted[45];
        frameDiv = refreshMs < 9.5 ? 2 : 1;
      }
    }
  }
  rafPrev = now;
  if (++frameCount % frameDiv) return;
  const raw = now - last;
  const dt = Math.min(0.05, Math.max(0, raw / 1000));
  last = now;
  const t0 = performance.now();
  if (!S.paused) update(dt);
  render();
  // adaptive quality: if the work per frame or the frame interval stays long, step resolution down
  perfAcc += performance.now() - t0; perfN++;
  const budget = refreshMs * frameDiv;
  if (raw > budget * 1.45 && raw < 200) perfSlow++;
  perfT += raw;
  if (perfT > 2500) {
    const busy = perfAcc / perfN, slowFrac = perfSlow / perfN;
    if (qLevel < QUALITY.length - 1 && (busy > budget * 0.7 || slowFrac > 0.2) && !document.hidden) { qLevel++; resize(); }
    perfAcc = perfN = perfSlow = perfT = 0;
  }
}
setCaption('calm');
S.lastPhase = phaseName(env.t);
requestAnimationFrame(frame);
