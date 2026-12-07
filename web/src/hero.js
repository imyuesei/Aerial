'use strict';
// =====================================================================
//  HERO: a small luminous spirit with a flowing scarf.
//  Procedural skeleton + random acrobatic moves. Purely cosmetic:
//  the physics body is a fixed circle handled in game.js.
// =====================================================================
const POSE_KEYS = ['tb', 'hd', 'aNs', 'aNe', 'aFs', 'aFe', 'lNh', 'lNk', 'lFh', 'lFk', 'sx', 'sy', 'ear'];
function mkPose(o) {
  return Object.assign({ tb: 0.1, hd: -0.05, aNs: 0.35, aNe: 0.5, aFs: -0.25, aFe: 0.6, lNh: 0.2, lNk: 0.4, lFh: -0.15, lFk: 0.6, sx: 1, sy: 1, ear: 0 }, o || {});
}
function mixPose(a, b, t, out) { out = out || {}; for (const k of POSE_KEYS) out[k] = a[k] + (b[k] - a[k]) * t; return out; }

// angles: shoulder (s) from "hanging down", + swings forward; elbow (e) bends forward;
// hip (h) from "hanging down", + kicks forward; knee (k) bends backward. tb = torso lean (+ forward).
const PO = {
  neutral: mkPose(),
  float: mkPose({ tb: 0.05, hd: -0.1, aNs: 0.9, aNe: 0.6, aFs: -0.7, aFe: 0.5, lNh: 0.25, lNk: 0.6, lFh: -0.2, lFk: 0.8 }),
  glide: mkPose({ tb: 0.25, hd: -0.2, aNs: -0.9, aNe: 0.25, aFs: -1.15, aFe: 0.3, lNh: -0.25, lNk: 0.5, lFh: -0.05, lFk: 0.9, ear: 0.4 }),
  crouch: mkPose({ tb: 0.4, hd: 0.25, aNs: -0.9, aNe: 0.7, aFs: -1.1, aFe: 0.6, lNh: 1.4, lNk: 2.1, lFh: 1.1, lFk: 2.0, sy: 0.9 }),
  tuck: mkPose({ tb: 0.6, hd: 0.5, aNs: 1.3, aNe: 2.0, aFs: 1.1, aFe: 2.1, lNh: 2.3, lNk: 2.6, lFh: 2.1, lFk: 2.6, sy: 0.95, ear: -0.3 }),
  stretch: mkPose({ tb: 0, hd: -0.15, aNs: 2.95, aNe: 0.05, aFs: 2.75, aFe: 0.1, lNh: -0.1, lNk: 0.05, lFh: -0.22, lFk: 0.15, sy: 1.07, ear: 0.6 }),
  arch: mkPose({ tb: -0.45, hd: -0.6, aNs: -2.6, aNe: 0.25, aFs: -2.35, aFe: 0.3, lNh: -0.6, lNk: 1.0, lFh: -0.35, lFk: 1.3, ear: 0.7 }),
  star: mkPose({ tb: 0, hd: -0.1, aNs: 2.2, aNe: 0.1, aFs: -2.2, aFe: 0.1, lNh: 0.75, lNk: 0.1, lFh: -0.75, lFk: 0.1, ear: 0.5 }),
  pike: mkPose({ tb: 1.0, hd: 0.35, aNs: 2.4, aNe: 0.1, aFs: 2.3, aFe: 0.15, lNh: 2.6, lNk: 0.02, lFh: 2.5, lFk: 0.06 }),
  split: mkPose({ tb: 0.1, hd: -0.25, aNs: 2.6, aNe: 0.2, aFs: -1.0, aFe: 0.3, lNh: 1.55, lNk: 0, lFh: -1.4, lFk: 0.05, ear: 0.5 }),
  wingUp: mkPose({ tb: 0.05, hd: -0.25, aNs: 3.0, aNe: 0.35, aFs: 2.75, aFe: 0.45, lNh: 0.1, lNk: 0.7, lFh: -0.2, lFk: 0.9 }),
  wingDown: mkPose({ tb: 0.2, hd: 0.0, aNs: -0.75, aNe: 0.2, aFs: -0.95, aFe: 0.25, lNh: -0.3, lNk: 0.4, lFh: -0.45, lFk: 0.6, sy: 1.04, ear: 0.6 }),
  kick: mkPose({ tb: -0.1, hd: -0.1, aNs: -1.2, aNe: 0.3, aFs: 1.8, aFe: 0.4, lNh: 1.9, lNk: 0, lFh: -0.4, lFk: 1.4 }),
  dive: mkPose({ tb: 0, hd: -0.1, aNs: 3.0, aNe: 0.05, aFs: 2.85, aFe: 0.05, lNh: -0.1, lNk: 0.1, lFh: 0.08, lFk: 0.15, ear: 0.8 }),
  skydive: mkPose({ tb: -0.3, hd: -0.6, aNs: -1.5, aNe: -1.0, aFs: -1.3, aFe: -1.1, lNh: -0.5, lNk: 1.6, lFh: -0.3, lFk: 1.5, ear: 0.6 }),
  pencil: mkPose({ tb: 0, hd: 0, aNs: 0.05, aNe: 0.05, aFs: -0.05, aFe: 0.05, lNh: 0.02, lNk: 0.02, lFh: -0.02, lFk: 0.04, sy: 1.04 }),
  relax: mkPose({ tb: 0.15, hd: 0.25, aNs: -2.7, aNe: 2.0, aFs: -2.5, aFe: 2.1, lNh: 0.9, lNk: 1.2, lFh: 0.3, lFk: 0.9 }),
};

// ---- rising moves (one is picked at random on every flap)
const MOVES = [
  { n: 'frontflip', w: 3, dur: 0.62, spin: 1, keys: [[0, 'crouch'], [0.18, 'tuck'], [0.72, 'tuck'], [1, 'stretch']], snd: 'flip' },
  { n: 'backflip', w: 3, dur: 0.66, spin: -1, keys: [[0, 'arch'], [0.22, 'tuck'], [0.74, 'tuck'], [1, 'arch']], snd: 'flip' },
  { n: 'double', w: 1.5, dur: 0.82, spin: 2, keys: [[0, 'crouch'], [0.12, 'tuck'], [0.86, 'tuck'], [1, 'star']], snd: 'flip', chime: true },
  { n: 'layout', w: 2, dur: 0.72, spin: -1, keys: [[0, 'stretch'], [0.5, 'pencil'], [1, 'arch']], snd: 'flip' },
  { n: 'pikeflip', w: 2, dur: 0.7, spin: 1, keys: [[0, 'stretch'], [0.25, 'pike'], [0.75, 'pike'], [1, 'glide']], snd: 'flip' },
  { n: 'corkscrew', w: 2, dur: 0.78, spin: 0, rotOff: -0.45, sx: (p) => Math.cos(p * TAU * 2), keys: [[0, 'stretch'], [0.3, 'pencil'], [0.8, 'pencil'], [1, 'star']], snd: 'twist', twists: 2 },
  { n: 'barrel', w: 2, dur: 0.7, spin: 0, rotOff: 0.5, sx: (p) => Math.cos(p * TAU), keys: [[0, 'neutral'], [0.2, 'stretch'], [0.8, 'stretch'], [1, 'glide']], snd: 'twist', twists: 1 },
  { n: 'wing', w: 2.5, dur: 0.5, spin: 0, rotOff: -0.15, keys: [[0, 'wingUp'], [0.4, 'wingDown'], [1, 'glide']], snd: 'wing' },
  { n: 'wing2', w: 1.5, dur: 0.75, spin: 0, rotOff: -0.2, keys: [[0, 'wingUp'], [0.25, 'wingDown'], [0.5, 'wingUp'], [0.75, 'wingDown'], [1, 'glide']], snd: 'wing', twists: 2 },
  { n: 'split', w: 2, dur: 0.62, spin: 0, rotOff: -0.2, keys: [[0, 'crouch'], [0.25, 'split'], [0.75, 'split'], [1, 'neutral']], snd: 'swoop' },
  { n: 'aerial', w: 2, dur: 0.7, spin: 1, keys: [[0, 'star'], [0.5, 'star'], [1, 'star']], snd: 'flip' },
  { n: 'spinkick', w: 2, dur: 0.66, spin: -1, sx: (p) => Math.cos(clamp((p - 0.3) / 0.4, 0, 1) * TAU), keys: [[0, 'crouch'], [0.3, 'kick'], [0.7, 'kick'], [1, 'neutral']], snd: 'flip', twists: 1 },
  { n: 'arabian', w: 1.5, dur: 0.75, spin: 1, sx: (p) => Math.cos(clamp(p / 0.6, 0, 1) * TAU), keys: [[0, 'stretch'], [0.2, 'tuck'], [0.8, 'tuck'], [1, 'stretch']], snd: 'flip', twists: 1, chime: true },
  { n: 'swan', w: 1.5, dur: 0.85, spin: 0, rotOff: -0.35, keys: [[0, 'arch'], [0.5, 'arch'], [1, 'glide']], snd: 'swoop' },
  { n: 'scissor', w: 1.5, dur: 0.6, spin: 0, rotOff: 0.2, keys: [[0, 'neutral'], [1, 'neutral']], snd: 'swoop',
    fn: (p, o) => { const s = Math.sin(p * TAU * 2); o.lNh = 1.0 + s * 0.9; o.lFh = 1.0 - s * 0.9; o.lNk = 0.3 + Math.max(0, -s); o.lFk = 0.3 + Math.max(0, s); o.aNs = 1 + p * TAU * 1.5; o.aFs = o.aNs + Math.PI; o.aNe = 0.2; o.aFe = 0.2; } },
  { n: 'twistlayout', w: 1.5, dur: 0.78, spin: -1, sx: (p) => Math.cos(p * TAU), keys: [[0, 'stretch'], [0.5, 'pencil'], [1, 'arch']], snd: 'flip', twists: 1 },
  { n: 'triple', w: 0.5, dur: 0.95, spin: 3, keys: [[0, 'crouch'], [0.1, 'tuck'], [0.88, 'tuck'], [1, 'star']], snd: 'flip', chime: true },
  { n: 'rocket', w: 1.5, dur: 0.55, spin: 0, rotOff: 0.35, keys: [[0, 'crouch'], [0.25, 'stretch'], [1, 'stretch']], snd: 'swoop' },
  { n: 'handspring', w: 1.5, dur: 0.72, spin: 1, keys: [[0, 'stretch'], [0.4, 'pike'], [0.7, 'arch'], [1, 'neutral']], snd: 'flip' },
];

// ---- falling styles (picked at random when a move ends)
const FALLS = [
  { n: 'dive', w: 3, fn(t, vy, o) { const d = smoothstep((vy - 40) / 260); mixPose(PO.glide, PO.dive, d, o); return lerp(0.1, 2.1, d); } },
  { n: 'glide', w: 3, fn(t, vy, o) { mixPose(PO.glide, PO.glide, 0, o); o.aNs += Math.sin(t * 9) * 0.12; o.aFs += Math.sin(t * 9 + 0.6) * 0.12; return clamp(vy / 300, -0.4, 1) * 1.2 - 0.1; } },
  { n: 'starfish', w: 2, fn(t, vy, o) { mixPose(PO.star, PO.star, 0, o); o.aNs += Math.sin(t * 11) * 0.25; o.aFs -= Math.sin(t * 11) * 0.25; o.lNh += Math.sin(t * 7) * 0.15; return Math.sin(t * 2) * 0.15; } },
  { n: 'tumble', w: 2, cont: true, fn(t, vy, o, h) { mixPose(PO.neutral, PO.tuck, 0.5 + 0.5 * Math.sin(t * 4), o); return h.fallRot0 + h.fallDir * t * 3.2; } },
  { n: 'flail', w: 1.5, fn(t, vy, o) { mixPose(PO.neutral, PO.neutral, 0, o); o.aNs = t * 14; o.aFs = t * 14 + Math.PI; o.aNe = 0.3; o.aFe = 0.3; o.lNh = 0.6 + Math.sin(t * 14) * 0.8; o.lFh = 0.6 - Math.sin(t * 14) * 0.8; o.lNk = 1 + Math.sin(t * 14 + 1); o.lFk = 1 - Math.sin(t * 14 + 1) * 0.8; o.hd = -0.3; return Math.sin(t * 5) * 0.2 + 0.2; } },
  { n: 'ball', w: 1.5, cont: true, fn(t, vy, o, h) { mixPose(PO.tuck, PO.tuck, 0, o); return h.fallRot0 + h.fallDir * t * 6; } },
  { n: 'skydive', w: 2, fn(t, vy, o) { mixPose(PO.skydive, PO.skydive, 0, o); o.aNs += Math.sin(t * 6) * 0.15; o.lNk += Math.sin(t * 5) * 0.2; return 1.45 + Math.sin(t * 3) * 0.12; } },
  { n: 'pencil', w: 1, fn(t, vy, o) { mixPose(PO.pencil, PO.pencil, 0, o); return Math.sin(t * 1.7) * 0.12; } },
  { n: 'leaf', w: 2, fn(t, vy, o) { mixPose(PO.star, PO.float, 0.5, o); const s = Math.sin(t * 3.2); o.aNs += s * 0.4; o.aFs += s * 0.4; return s * 0.7; } },
  { n: 'backfloat', w: 1.5, fn(t, vy, o) { mixPose(PO.relax, PO.relax, 0, o); o.lNh += Math.sin(t * 2) * 0.2; return -1.35 + Math.sin(t * 2) * 0.1; } },
  { n: 'spiral', w: 1.2, fn(t, vy, o) { const d = smoothstep((vy - 40) / 260); mixPose(PO.pencil, PO.dive, d, o); o.sx = Math.cos(t * 5); return 0.4 + d * 1.4; } },
];

function weighted(list, avoid) {
  let tot = 0;
  for (const m of list) if (!avoid.includes(m.n)) tot += m.w;
  let r = Math.random() * tot;
  for (const m of list) { if (avoid.includes(m.n)) continue; r -= m.w; if (r <= 0) return m; }
  return list[0];
}

// ---- pixel sprite materials: [base, highlight, shade]
const MAT = {
  1: [hexc('#e6f6ff'), hexc('#ffffff'), hexc('#a6d3f0')], // body
  2: [hexc('#8fbde3'), hexc('#a9d0ee'), hexc('#6893c4')], // far limbs
  3: [hexc('#ff4f6d'), hexc('#ff9a8c'), hexc('#c42a57')], // scarf
  4: [hexc('#c8ecff'), hexc('#f2fbff'), hexc('#95c7ea')], // near limbs
  5: [hexc('#1a2348'), hexc('#1a2348'), hexc('#1a2348')], // eye
  6: [hexc('#7fe8ff'), hexc('#b8f6ff'), hexc('#58c8f0')], // ear tips
  7: [hexc('#eef9ff'), hexc('#ffffff'), hexc('#b4dbf4')], // head
};
const SEAM = hexc('#5d74b8');
const OUTLINE = hexc('#1c1f4e');
const SPR = 72, SC = 36; // sprite canvas size / centre (in art pixels)

class Hero {
  constructor() {
    this.cur = mkPose(PO.float);
    this.tgt = mkPose();
    this.bFrom = mkPose(); this.bRotFrom = 0; this.bT = 1; this.bDur = 1;
    this.rot = 0; this.rotVel = 0; this.sxVel = 0;
    this.move = null; this.mp = 0; this.moveRot0 = 0; this.moveSpeed = 1; this.moveSpin = 0;
    this.fall = FALLS[1]; this.fallT = 0; this.fallRot0 = 0; this.fallDir = 1;
    this.recent = [];
    this.time = 0; this.x = 0; this.y = 0; this.J = null; this.scrollNow = 0;
    this.scarf = [];
    for (let i = 0; i < 11; i++) this.scarf.push({ x: 0, y: 0, px: 0, py: 0 });
    this.scarfInit = false;
    this.parts = []; this.rings = []; this.trail = []; this.ghosts = [];
    this.ghostT = 0; this.wantGhost = false;
    this.dead = false; this.deadSpin = 0; this.landed = false;
    this.idleT = 2;
    this.glowCache = {};
    this.spr = makeCanvas(SPR, SPR); this.sctx = this.spr.getContext('2d');
    this.img = this.sctx.createImageData(SPR, SPR);
    this.buf = new Uint8Array(SPR * SPR);
    this.ghostPool = []; for (let i = 0; i < 8; i++) this.ghostPool.push(makeCanvas(SPR, SPR));
    this.ghostIdx = 0;
  }
  reset() {
    this.dead = false; this.landed = false; this.move = null; this.rot = wrapAngle(this.rot);
    this.fall = FALLS[1]; this.trail.length = 0; this.ghosts.length = 0;
    this.beginBlend(0.4);
  }
  beginBlend(dur) {
    for (const k of POSE_KEYS) this.bFrom[k] = this.cur[k];
    this.bRotFrom = this.rot; this.bT = 0; this.bDur = dur;
  }
  startMove(m) {
    this.rot = wrapAngle(this.rot);
    this.beginBlend(0.14);
    this.move = m; this.mp = 0;
    this.moveSpeed = rand(0.88, 1.15);
    this.moveRot0 = this.rot;
    this.moveSpin = m.spin;
    if ((m.n === 'aerial' || m.n === 'twistlayout') && chance(0.4)) this.moveSpin = -m.spin;
    this.recent.push(m.n); if (this.recent.length > 3) this.recent.shift();
  }
  startFall() {
    this.fall = weighted(FALLS, []);
    this.fallT = 0; this.rot = wrapAngle(this.rot); this.fallRot0 = this.rot;
    this.fallDir = chance(0.5) ? -1 : 1;
    this.beginBlend(0.4);
  }
  flap() {
    const m = weighted(MOVES, this.recent);
    this.startMove(m);
    this.rings.push({ wx: this.x + this.scrollNow, y: this.y + 5, r: 2, life: 0, max: 0.32 });
    for (let i = 0; i < 9; i++) {
      const a = Math.PI * 0.5 + rand(-0.9, 0.9);
      this.addPart(this.x + rand(-4, 4), this.y + 7, Math.cos(a) * rand(30, 90), Math.sin(a) * rand(40, 120), rand(0.3, 0.6), chance(0.3) ? 2 : 1, chance(0.5) ? [170, 236, 255] : [255, 255, 255]);
    }
    return m;
  }
  die() {
    this.dead = true; this.move = null;
    this.rot = wrapAngle(this.rot); this.beginBlend(0.2);
    this.deadSpin = (chance(0.5) ? -1 : 1) * rand(9, 14);
    for (let i = 0; i < 40; i++) {
      const a = rand(0, TAU), s = rand(40, 240);
      this.addPart(this.x, this.y, Math.cos(a) * s, Math.sin(a) * s, rand(0.4, 1.1), chance(0.3) ? 2 : 1, pick([[255, 255, 255], [160, 236, 255], [255, 110, 140], [255, 210, 160]]));
    }
    this.rings.push({ wx: this.x + this.scrollNow, y: this.y, r: 3, life: 0, max: 0.5, big: true });
  }
  land() {
    this.landed = true;
    for (let i = 0; i < 14; i++) {
      const a = -Math.PI * 0.5 + rand(-1.2, 1.2);
      this.addPart(this.x, this.y + 9, Math.cos(a) * rand(30, 110), Math.sin(a) * rand(40, 120), rand(0.3, 0.7), 1, [205, 180, 160]);
    }
  }
  addPart(x, y, vx, vy, life, size, col) {
    if (this.parts.length > 360) return;
    this.parts.push({ wx: x + this.scrollNow, y, vx, vy, life: 0, max: life, size, col });
  }

  // ------------------------------------------------------------ update
  update(dt, x, y, vy, env, scroll, mode) {
    this.time += dt; this.x = x; this.y = y; this.scrollNow = scroll;
    const prevRot = this.rot, prevSx = this.cur.sx;
    const tgt = this.tgt;
    let rotT = 0, cont = false;

    if (this.dead) {
      mixPose(PO.relax, PO.star, 0.5 + 0.5 * Math.sin(this.time * 7), tgt);
      tgt.hd = 0.6; tgt.ear = -0.4;
      if (this.landed) { this.deadSpin *= Math.exp(-dt * 6); mixPose(PO.relax, PO.relax, 0, tgt); }
      this.rot += this.deadSpin * dt;
      rotT = this.rot; cont = true;
    } else if (this.move) {
      const m = this.move;
      this.mp += (dt / m.dur) * this.moveSpeed;
      const p = Math.min(1, this.mp);
      const ks = m.keys;
      let i = 0;
      while (i < ks.length - 2 && ks[i + 1][0] <= p) i++;
      const f = ease.inOutSine(clamp((p - ks[i][0]) / (ks[i + 1][0] - ks[i][0] || 1), 0, 1));
      mixPose(PO[ks[i][1]], PO[ks[i + 1][1]], f, tgt);
      if (m.fn) m.fn(p, tgt);
      tgt.sx = m.sx ? m.sx(p) : 1;
      const sp = p < 0.06 ? 0 : ease.inOut((p - 0.06) / 0.94);
      rotT = this.moveRot0 * (1 - smoothstep(p * 1.4)) + this.moveSpin * TAU * sp + (m.rotOff || 0) * Math.sin(Math.PI * Math.min(1, p * 1.1));
      cont = true;
      if (this.mp >= 1) {
        this.move = null;
        if (mode === 'play') this.startFall(); else this.beginBlend(0.45);
      }
    } else if (mode === 'title' || mode === 'ready') {
      mixPose(PO.float, PO.star, 0.3 + 0.2 * Math.sin(this.time * 1.3), tgt);
      tgt.aNs += Math.sin(this.time * 2.2) * 0.35; tgt.aFs += Math.sin(this.time * 2.2 + 1) * 0.35;
      tgt.lNh += Math.sin(this.time * 1.7) * 0.2; tgt.lFh += Math.sin(this.time * 1.7 + 2) * 0.2;
      tgt.sx = 1;
      rotT = Math.sin(this.time * 1.1) * 0.12;
      this.idleT -= dt;
      if (this.idleT <= 0) { this.startMove(weighted(MOVES, this.recent)); this.idleT = rand(1.8, 3.4); }
    } else {
      this.fallT += dt;
      tgt.sx = 1;
      rotT = this.fall.fn(this.fallT, vy, tgt, this);
      if (this.fall.n !== 'spiral') tgt.sx = 1;
      cont = !!this.fall.cont;
    }
    // shoulders can windmill: keep them within half a turn of the target so nothing unwinds
    for (const key of ['aNs', 'aFs']) this.bFrom[key] = tgt[key] + wrapAngle(this.bFrom[key] - tgt[key]);
    // eased cross-fade from the pose we had when the action changed
    if (this.bT < this.bDur) {
      this.bT += dt;
      const e = ease.inOutSine(Math.min(1, this.bT / this.bDur));
      mixPose(this.bFrom, tgt, e, tgt);
      rotT = cont ? lerp(this.bRotFrom, rotT, e) : this.bRotFrom + wrapAngle(rotT - this.bRotFrom) * e;
    }
    for (const key of ['aNs', 'aFs']) this.cur[key] = tgt[key] + wrapAngle(this.cur[key] - tgt[key]);
    const kj = damp(this.dead ? 12 : 18, dt), ks = damp(24, dt);
    for (const key of POSE_KEYS) this.cur[key] += (tgt[key] - this.cur[key]) * (key === 'sx' ? ks : kj);
    if (cont) this.rot += (rotT - this.rot) * damp(this.dead ? 30 : 20, dt);
    else this.rot += wrapAngle(rotT - this.rot) * damp(10, dt);
    this.rotVel = (this.rot - prevRot) / Math.max(dt, 1e-4);
    this.sxVel = (this.cur.sx - prevSx) / Math.max(dt, 1e-4);

    this.J = this.computeJoints(this.cur, this.rot, x, y);
    this.updateScarf(dt, env, mode);
    this.updateFx(dt, env, mode);
  }

  // chibi proportions (world units): big head, short limbs, ~27 tall
  computeJoints(P, rot, x, y) {
    const polar = (a, l) => [Math.sin(a) * l, -Math.cos(a) * l];
    const add = (p, q) => [p[0] + q[0], p[1] + q[1]];
    const tb = P.tb;
    const hip = polar(tb, -3.6), neck = polar(tb, 3.6);
    const head = add(neck, polar(tb + P.hd, 4.6));
    const sh = add(neck, polar(tb, -0.8));
    const dn = tb + Math.PI;
    const elN = add(sh, polar(dn - P.aNs, 4.2)), haN = add(elN, polar(dn - P.aNs - P.aNe, 3.8));
    const elF = add(sh, polar(dn - P.aFs, 4.2)), haF = add(elF, polar(dn - P.aFs - P.aFe, 3.8));
    const knN = add(hip, polar(dn - P.lNh, 4.6)), ftN = add(knN, polar(dn - P.lNh + P.lNk, 4.4));
    const knF = add(hip, polar(dn - P.lFh, 4.6)), ftF = add(knF, polar(dn - P.lFh + P.lFk, 4.4));
    const ha = tb + P.hd;
    const earSway = Math.sin(this.time * 6) * 0.05 - clamp(this.rotVel * 0.01, -0.3, 0.3) + P.ear * 0.25;
    const ear1b = add(head, polar(ha - 0.45, 3.4)), ear1t = add(head, polar(ha - 1.2 - earSway, 10.5));
    const ear2b = add(head, polar(ha - 0.85, 3.2)), ear2t = add(head, polar(ha - 1.55 - earSway * 1.3, 9));
    const eye = add(head, polar(ha + 1.35, 2.5));
    const mid = [(hip[0] + neck[0]) / 2, (hip[1] + neck[1]) / 2];
    const pts = { hip, neck, head, sh, elN, haN, elF, haF, knN, ftN, knF, ftF, ear1b, ear1t, ear2b, ear2t, eye, mid };
    const c = Math.cos(rot), s = Math.sin(rot), sx = P.sx, sy = P.sy;
    const out = {};
    for (const k in pts) {
      const lx = pts[k][0] * sx, ly = pts[k][1] * sy;
      out[k] = [x + lx * c - ly * s, y + lx * s + ly * c];
    }
    out.sx = sx; out.rot = rot; out.tb = tb;
    return out;
  }

  updateScarf(dt, env, mode) {
    const J = this.J, sc = this.scarf, L = 2.7;
    const anchor = J.neck;
    if (!this.scarfInit) {
      sc.forEach((p, i) => { p.x = p.px = anchor[0] - i * L; p.y = p.py = anchor[1]; });
      this.scarfInit = true;
    }
    const moving = mode === 'dead' ? 0.2 : 1;
    const step = Math.min(dt, 1 / 30);
    const wind = env.w.wind * env.windDir;
    for (let i = 1; i < sc.length; i++) {
      const p = sc[i];
      const vx = (p.x - p.px) * 0.93, vy = (p.y - p.py) * 0.93;
      p.px = p.x; p.py = p.y;
      const ax = -900 * moving + wind * 650 + Math.sin(this.time * 9 + i * 0.7) * 240 * (1 + env.gust);
      const ay = 240 + Math.cos(this.time * 7 + i * 0.9) * 240;
      p.x += vx + ax * step * step; p.y += vy + ay * step * step;
    }
    sc[0].x = anchor[0]; sc[0].y = anchor[1];
    for (let it = 0; it < 4; it++) {
      for (let i = 1; i < sc.length; i++) {
        const a = sc[i - 1], b = sc[i];
        const dx = b.x - a.x, dy = b.y - a.y, d = Math.hypot(dx, dy) || 1e-4;
        const diff = (d - L) / d;
        if (i === 1) { b.x -= dx * diff; b.y -= dy * diff; }
        else { a.x += dx * diff * 0.5; a.y += dy * diff * 0.5; b.x -= dx * diff * 0.5; b.y -= dy * diff * 0.5; }
      }
      sc[0].x = anchor[0]; sc[0].y = anchor[1];
    }
  }

  updateFx(dt, env, mode) {
    const J = this.J, scroll = this.scrollNow;
    if (this.move || (this.dead && !this.landed)) {
      for (const k of ['haN', 'haF', 'ftN', 'ftF']) {
        if (Math.random() < dt * 22) this.addPart(J[k][0], J[k][1], rand(-20, 20), rand(-20, 20), rand(0.3, 0.6), 1, pick([[190, 245, 255], [255, 255, 255], [255, 190, 230]]));
      }
    }
    if (Math.random() < dt * 5) this.addPart(J.mid[0] + rand(-7, 7), J.mid[1] + rand(-7, 7), rand(-10, 10), rand(-25, -5), rand(0.6, 1.2), 1, [170, 230, 255]);
    for (let i = this.parts.length - 1; i >= 0; i--) {
      const p = this.parts[i];
      p.life += dt;
      if (p.life >= p.max) { this.parts.splice(i, 1); continue; }
      p.wx += p.vx * dt; p.y += p.vy * dt;
      p.vx *= Math.exp(-dt * 2.5); p.vy *= Math.exp(-dt * 2.5); p.vy += 20 * dt;
    }
    for (let i = this.rings.length - 1; i >= 0; i--) { const r = this.rings[i]; r.life += dt; if (r.life > r.max) this.rings.splice(i, 1); }
    this.trail.push({ wx: J.mid[0] + scroll, y: J.mid[1], t: this.time });
    while (this.trail.length && this.time - this.trail[0].t > 0.5) this.trail.shift();
    this.ghostT -= dt;
    if ((Math.abs(this.rotVel) > 7 || Math.abs(this.sxVel) > 5) && this.ghostT <= 0 && !this.dead) { this.wantGhost = true; this.ghostT = 0.035; }
    for (let i = this.ghosts.length - 1; i >= 0; i--) { this.ghosts[i].life += dt; if (this.ghosts[i].life > 0.2) this.ghosts.splice(i, 1); }
  }

  // ------------------------------------------------------------ pixel rasterizer
  rasterize(k, env) {
    const buf = this.buf; buf.fill(0);
    const J = this.J;
    const ox = Math.floor(this.x * k), oy = Math.floor(this.y * k);
    const fx = this.x * k - ox, fy = this.y * k - oy;
    const L = (p) => [(p[0] - this.x) * k + SC + fx, (p[1] - this.y) * k + SC + fy];
    const set = (x, y, m) => { x |= 0; y |= 0; if (x >= 0 && y >= 0 && x < SPR && y < SPR) buf[y * SPR + x] = m; };
    const stamp = (cx, cy, w, m) => { const x0 = Math.floor(cx - w / 2 + 0.5), y0 = Math.floor(cy - w / 2 + 0.5); for (let j = 0; j < w; j++) for (let i = 0; i < w; i++) set(x0 + i, y0 + j, m); };
    const line = (a, b, w0, w1, m) => {
      const p = L(a), q = L(b), n = Math.max(1, Math.ceil(Math.max(Math.abs(q[0] - p[0]), Math.abs(q[1] - p[1])) * 1.5));
      for (let i = 0; i <= n; i++) { const t = i / n; stamp(lerp(p[0], q[0], t), lerp(p[1], q[1], t), Math.round(lerp(w0, w1, t)), m); }
    };
    const blob = (c, rx, ry, ang, m) => { // filled ellipse, axis along `ang`
      const p = L(c), r = Math.max(rx, ry) + 1, ca = Math.cos(ang), sa = Math.sin(ang);
      for (let y = Math.floor(p[1] - r); y <= p[1] + r; y++) for (let x = Math.floor(p[0] - r); x <= p[0] + r; x++) {
        const dx = x + 0.5 - p[0], dy = y + 0.5 - p[1];
        const u = dx * ca + dy * sa, v = -dx * sa + dy * ca;
        if ((u * u) / (rx * rx) + (v * v) / (ry * ry) <= 1) set(x, y, m);
      }
    };
    // scarf (behind everything)
    const sc = this.scarf;
    for (let i = 1; i < sc.length; i++) line([sc[i - 1].x, sc[i - 1].y], [sc[i].x, sc[i].y], i < 6 ? 2 : 1, i < 6 ? 2 : 1, 3);
    // far limbs
    line(J.sh, J.elF, 2, 2, 2); line(J.elF, J.haF, 2, 1, 2);
    line(J.hip, J.knF, 2, 2, 2); line(J.knF, J.ftF, 2, 2, 2);
    line(J.ear2b, J.ear2t, 2, 1, 2); { const t = L(J.ear2t); set(t[0], t[1], 6); }
    // body: soft chunky torso
    const axis = Math.atan2(J.neck[1] - J.hip[1], J.neck[0] - J.hip[0]);
    blob(J.mid, 4.6 * k * Math.max(0.6, Math.abs(J.sy || 1)), 3.3 * k * Math.max(0.55, Math.abs(J.sx)), axis, 1);
    // near leg
    line(J.hip, J.knN, 2, 2, 4); line(J.knN, J.ftN, 2, 2, 4);
    // ears and head
    const em = [lerp(J.ear1b[0], J.ear1t[0], 0.55), lerp(J.ear1b[1], J.ear1t[1], 0.55)];
    line(J.ear1b, em, 2, 2, 7); line(em, J.ear1t, 2, 1, 6);
    blob(J.head, 5.3 * k * Math.max(0.75, Math.abs(J.sx)), 5.3 * k, J.rot, 7);
    // eye: only when we are facing the viewer
    if (Math.abs(J.sx) > 0.3) { const e = L(J.eye); set(e[0], e[1], 5); set(e[0], e[1] + 1, 5); }
    // near arm on top
    line(J.sh, J.elN, 2, 2, 4); line(J.elN, J.haN, 2, 1, 4);
    // ---- colourize: outline + top-light shading
    const d = this.img.data;
    const tint = mixc([255, 255, 255], env.pal.amb, 0.3);
    const fl = env.flash;
    const pal = {};
    for (const m in MAT) pal[m] = MAT[m].map((c) => (m === '3' ? mulc(c, tint) : mixc(c, [255, 255, 255], fl * 0.5)));
    for (let y = 0; y < SPR; y++) for (let x = 0; x < SPR; x++) {
      const i = y * SPR + x, o = i * 4, m = buf[i];
      if (m) {
        const up = y > 0 ? buf[i - SPR] : 0, dn = y < SPR - 1 ? buf[i + SPR] : 0;
        let c = up === 0 ? pal[m][1] : dn === 0 ? pal[m][2] : pal[m][0];
        if (m === 4 || m === 7) { // seam where near limbs / head overlap the body
          const lf = x > 0 ? buf[i - 1] : 0, rt = x < SPR - 1 ? buf[i + 1] : 0;
          if (up === 1 || dn === 1 || lf === 1 || rt === 1 || (m === 4 && (up === 7 || dn === 7 || lf === 7 || rt === 7))) c = SEAM;
        }
        d[o] = c[0]; d[o + 1] = c[1]; d[o + 2] = c[2]; d[o + 3] = 255;
      } else {
        const n = (x > 0 && buf[i - 1]) || (x < SPR - 1 && buf[i + 1]) || (y > 0 && buf[i - SPR]) || (y < SPR - 1 && buf[i + SPR]);
        if (n) { d[o] = OUTLINE[0]; d[o + 1] = OUTLINE[1]; d[o + 2] = OUTLINE[2]; d[o + 3] = 235; }
        else d[o + 3] = 0;
      }
    }
    this.sctx.putImageData(this.img, 0, 0);
    return [ox - SC, oy - SC];
  }

  // draw into the pixel-art canvas (same grid as the world)
  drawPixel(ctx, k, scroll, env) {
    if (!this.J) return;
    const night = 1 - env.pal.light;
    const X = (wx) => Math.round((wx - scroll) * k), Y = (y) => Math.round(y * k);
    const [sx, sy] = this.rasterize(k, env);
    ctx.save();
    ctx.globalCompositeOperation = 'lighter';
    // banded halo, like the sun and moon
    const c = this.J.mid, hx = c[0] * k, hy = c[1] * k;
    ctx.fillStyle = '#7fd4ff';
    for (const [r, a] of [[11, 0.05], [8, 0.07], [5.5, 0.1]]) { ctx.globalAlpha = a * (0.6 + night * 0.8); pixelDisc(ctx, hx, hy, r); }
    // light trail
    const tr = this.trail;
    for (let i = 1; i < tr.length; i++) {
      const f = i / tr.length;
      ctx.globalAlpha = f * (0.45 + night * 0.3);
      ctx.fillStyle = css(mixc([150, 120, 255], [150, 240, 255], f));
      const a = tr[i - 1], b = tr[i];
      const x0 = (a.wx - scroll) * k, y0 = a.y * k, x1 = (b.wx - scroll) * k, y1 = b.y * k;
      const n = Math.max(1, Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0))));
      for (let j = 0; j < n; j++) { const t = j / n; ctx.fillRect(Math.round(lerp(x0, x1, t)), Math.round(lerp(y0, y1, t)), 1, f > 0.7 ? 2 : 1); }
    }
    // afterimages
    for (const g of this.ghosts) {
      ctx.globalAlpha = (1 - g.life / 0.2) * 0.32;
      ctx.drawImage(g.cv, Math.round(g.wx - scroll * k), g.y);
    }
    // rings
    ctx.fillStyle = '#bff0ff';
    for (const r of this.rings) {
      const f = r.life / r.max, rad = (r.r + f * (r.big ? 60 : 22)) * k;
      ctx.globalAlpha = (1 - f) * 0.8;
      const n = Math.max(8, Math.ceil(rad * 7)), cx = X(r.wx), cy = Y(r.y);
      for (let i = 0; i < n; i++) { const a = (i / n) * TAU; ctx.fillRect(Math.round(cx + Math.cos(a) * rad), Math.round(cy + Math.sin(a) * rad), 1, 1); }
    }
    // particles
    for (const p of this.parts) {
      const f = p.life / p.max;
      ctx.globalAlpha = (1 - f) * (f < 0.1 ? f * 10 : 1);
      ctx.fillStyle = css(p.col);
      ctx.fillRect(X(p.wx), Y(p.y), p.size, p.size);
    }
    ctx.restore();
    // the sprite itself
    ctx.drawImage(this.spr, sx, sy);
    if (this.wantGhost) {
      this.wantGhost = false;
      const cv = this.ghostPool[this.ghostIdx++ % this.ghostPool.length], g = cv.getContext('2d');
      g.clearRect(0, 0, SPR, SPR); g.drawImage(this.spr, 0, 0);
      g.globalCompositeOperation = 'source-in'; g.fillStyle = '#8fdcff'; g.fillRect(0, 0, SPR, SPR); g.globalCompositeOperation = 'source-over';
      this.ghosts.push({ cv, wx: sx + scroll * k, y: sy, life: 0 });
    }
  }

  glow(col) {
    const key = col.join(',');
    if (!this.glowCache[key]) {
      const c = makeCanvas(64, 64), g = c.getContext('2d');
      const gr = g.createRadialGradient(32, 32, 0, 32, 32, 32);
      gr.addColorStop(0, css(col, 1)); gr.addColorStop(0.25, css(col, 0.45)); gr.addColorStop(1, css(col, 0));
      g.fillStyle = gr; g.fillRect(0, 0, 64, 64);
      this.glowCache[key] = c;
    }
    return this.glowCache[key];
  }
  // soft light bloom at display resolution (lighting only, no shapes)
  drawBloom(ctx, D, ox, oy, env) {
    if (!this.J) return;
    const night = 1 - env.pal.light;
    const c = this.J.mid, r = (24 + night * 10 + Math.sin(this.time * 3) * 1.5) * D;
    ctx.save();
    ctx.globalCompositeOperation = 'lighter';
    ctx.globalAlpha = 0.16 + night * 0.24 + env.flash * 0.15;
    ctx.drawImage(this.glow([120, 220, 255]), c[0] * D + ox - r, c[1] * D + oy - r, r * 2, r * 2);
    ctx.restore();
  }
}
