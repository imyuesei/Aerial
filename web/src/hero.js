'use strict';
// =====================================================================
//  HERO: a small luminous spirit with a flowing scarf.
//  Procedural skeleton + random acrobatic moves. Purely cosmetic:
//  the physics body is a fixed circle handled in game.js.
// =====================================================================
const HS = 1.4; // visual scale of the spirit (cosmetic only; hitbox is fixed)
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

class Hero {
  constructor() {
    this.cur = mkPose(PO.float);
    this.tgt = mkPose();
    this.rot = 0; this.rotVel = 0; this.sxVel = 0;
    this.move = null; this.mp = 0; this.moveRot0 = 0; this.moveSpeed = 1; this.moveSpin = 0;
    this.fall = FALLS[1]; this.fallT = 0; this.fallRot0 = 0; this.fallDir = 1;
    this.recent = [];
    this.time = 0;
    this.x = 0; this.y = 0; this.J = null;
    this.scarf = [];
    for (let i = 0; i < 13; i++) this.scarf.push({ x: 0, y: 0, px: 0, py: 0 });
    this.scarfInit = false;
    this.parts = []; this.rings = []; this.trail = []; this.ghosts = [];
    this.ghostT = 0;
    this.dead = false; this.deadSpin = 0; this.landed = false;
    this.idleT = 2;
    this.glowCache = {};
  }
  reset() {
    this.dead = false; this.landed = false; this.move = null; this.rot = wrapAngle(this.rot);
    this.fall = FALLS[1]; this.trail.length = 0; this.ghosts.length = 0;
  }

  startMove(m) {
    this.move = m; this.mp = 0;
    this.moveSpeed = rand(0.88, 1.15);
    this.rot = wrapAngle(this.rot); this.moveRot0 = this.rot;
    // mirror direction of symmetric moves sometimes for variety
    this.moveSpin = m.spin;
    if ((m.n === 'aerial' || m.n === 'twistlayout') && chance(0.4)) this.moveSpin = -m.spin;
    this.recent.push(m.n); if (this.recent.length > 3) this.recent.shift();
  }
  flap() {
    const m = weighted(MOVES, this.recent);
    this.startMove(m);
    // flap burst: ring + air puff downward
    this.rings.push({ x: this.x, y: this.y + 6, r: 4, life: 0, max: 0.35, wx: this.x + this.scrollNow });
    for (let i = 0; i < 10; i++) {
      const a = Math.PI * 0.5 + rand(-0.9, 0.9);
      this.addPart(this.x + rand(-4, 4), this.y + 8, Math.cos(a) * rand(30, 90), Math.sin(a) * rand(40, 120), rand(0.3, 0.6), rand(0.8, 1.8), chance(0.5) ? [180, 240, 255] : [255, 255, 255]);
    }
    return m;
  }
  die() {
    this.dead = true; this.move = null;
    this.deadSpin = (chance(0.5) ? -1 : 1) * rand(9, 14);
    for (let i = 0; i < 46; i++) {
      const a = rand(0, TAU), s = rand(40, 260);
      this.addPart(this.x, this.y, Math.cos(a) * s, Math.sin(a) * s, rand(0.4, 1.1), rand(1, 2.6), pick([[255, 255, 255], [160, 236, 255], [255, 120, 150], [255, 210, 160]]));
    }
    this.rings.push({ x: this.x, y: this.y, r: 6, life: 0, max: 0.5, big: true, wx: this.x + this.scrollNow });
  }
  land() {
    this.landed = true;
    for (let i = 0; i < 16; i++) {
      const a = -Math.PI * 0.5 + rand(-1.2, 1.2);
      this.addPart(this.x, this.y + 10, Math.cos(a) * rand(30, 110), Math.sin(a) * rand(40, 120), rand(0.3, 0.7), rand(1, 2), [200, 180, 160]);
    }
  }
  addPart(x, y, vx, vy, life, size, col) {
    if (this.parts.length > 420) return;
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
      if (m.sx) tgt.sx = m.sx(p);
      const sp = p < 0.06 ? 0 : ease.out3((p - 0.06) / 0.94);
      rotT = this.moveRot0 * (1 - smoothstep(p * 1.4)) + this.moveSpin * TAU * sp + (m.rotOff || 0) * Math.sin(Math.PI * Math.min(1, p * 1.1));
      cont = true;
      if (this.mp >= 1) {
        this.move = null;
        this.startFall(mode);
      }
    } else {
      if (mode === 'title' || mode === 'ready') {
        // idle hover with occasional flourishes
        mixPose(PO.float, PO.star, 0.3 + 0.2 * Math.sin(this.time * 1.3), tgt);
        tgt.aNs += Math.sin(this.time * 2.2) * 0.35; tgt.aFs += Math.sin(this.time * 2.2 + 1) * 0.35;
        tgt.lNh += Math.sin(this.time * 1.7) * 0.2; tgt.lFh += Math.sin(this.time * 1.7 + 2) * 0.2;
        rotT = Math.sin(this.time * 1.1) * 0.12;
        this.idleT -= dt;
        if (this.idleT <= 0) { this.startMove(weighted(MOVES, this.recent)); this.idleT = rand(1.6, 3.2); this.idleFlip = true; }
      } else {
        this.fallT += dt;
        rotT = this.fall.fn(this.fallT, vy, tgt, this);
        cont = !!this.fall.cont;
        if (!this.fall.sxSet && this.fall.n !== 'spiral') tgt.sx = 1;
      }
    }
    if (!this.move && this.fall && this.fall.n !== 'spiral' && !this.dead) tgt.sx = 1;
    // blend current pose toward target: this is what makes everything fluid
    const kj = damp(this.dead ? 10 : 15, dt), ks = damp(26, dt);
    for (const key of POSE_KEYS) {
      if (key === 'sx') this.cur.sx += (tgt.sx - this.cur.sx) * ks;
      else this.cur[key] += (tgt[key] - this.cur[key]) * kj;
    }
    if (cont) this.rot += (rotT - this.rot) * damp(this.dead ? 30 : 22, dt);
    else this.rot += wrapAngle(rotT - this.rot) * damp(7, dt);
    this.rotVel = (this.rot - prevRot) / Math.max(dt, 1e-4);
    this.sxVel = (this.cur.sx - prevSx) / Math.max(dt, 1e-4);

    this.J = this.computeJoints(this.cur, this.rot, x, y);
    this.updateScarf(dt, env, mode);
    this.updateFx(dt, env, mode);
  }
  startFall(mode) {
    this.fall = weighted(FALLS, []);
    this.fallT = 0; this.fallRot0 = wrapAngle(this.rot); this.rot = this.fallRot0;
    this.fallDir = chance(0.5) ? -1 : 1;
  }

  computeJoints(P, rot, x, y) {
    const polar = (a, l) => [Math.sin(a) * l, -Math.cos(a) * l];
    const add = (p, q) => [p[0] + q[0], p[1] + q[1]];
    const tb = P.tb;
    const hip = polar(tb, -5.5), neck = polar(tb, 5.5);
    const head = add(neck, polar(tb + P.hd, 6.4));
    const sh = add(neck, polar(tb, -1.4));
    const dn = tb + Math.PI;
    const elN = add(sh, polar(dn - P.aNs, 6.5)), haN = add(elN, polar(dn - P.aNs - P.aNe, 6));
    const elF = add(sh, polar(dn - P.aFs, 6.5)), haF = add(elF, polar(dn - P.aFs - P.aFe, 6));
    const knN = add(hip, polar(dn - P.lNh, 7.5)), ftN = add(knN, polar(dn - P.lNh + P.lNk, 7.5));
    const knF = add(hip, polar(dn - P.lFh, 7.5)), ftF = add(knF, polar(dn - P.lFh + P.lFk, 7.5));
    const ha = tb + P.hd;
    const earSway = Math.sin(this.time * 6) * 0.05 - clamp(this.rotVel * 0.01, -0.3, 0.3) + P.ear * 0.25;
    const ear1b = add(head, polar(ha - 0.5, 4.2)), ear1t = add(head, polar(ha - 1.25 - earSway, 15));
    const ear2b = add(head, polar(ha - 0.85, 3.8)), ear2t = add(head, polar(ha - 1.6 - earSway * 1.3, 13));
    const eye = add(head, polar(ha + 1.45, 2.9));
    const mid = [(hip[0] + neck[0]) / 2, (hip[1] + neck[1]) / 2];
    const pts = { hip, neck, head, sh, elN, haN, elF, haF, knN, ftN, knF, ftF, ear1b, ear1t, ear2b, ear2t, eye, mid };
    const c = Math.cos(rot), s = Math.sin(rot), sx = P.sx, sy = P.sy;
    const out = {};
    for (const k in pts) {
      const lx = pts[k][0] * sx * HS, ly = pts[k][1] * sy * HS;
      out[k] = [x + lx * c - ly * s, y + lx * s + ly * c];
    }
    out.sx = sx; out.rot = rot;
    return out;
  }

  updateScarf(dt, env, mode) {
    const J = this.J, sc = this.scarf, L = 3.3 * HS;
    const anchor = J.neck;
    if (!this.scarfInit) {
      sc.forEach((p, i) => { p.x = p.px = anchor[0] - i * L; p.y = p.py = anchor[1]; });
      this.scarfInit = true;
    }
    const moving = mode === 'play' || mode === 'title' || mode === 'ready' ? 1 : 0.2;
    const step = Math.min(dt, 1 / 30);
    const wind = env.w.wind * env.windDir;
    for (let i = 1; i < sc.length; i++) {
      const p = sc[i];
      const vx = (p.x - p.px) * 0.93, vy = (p.y - p.py) * 0.93;
      p.px = p.x; p.py = p.y;
      const ax = -1000 * moving + wind * 700 + Math.sin(this.time * 9 + i * 0.7) * 260 * (1 + env.gust);
      const ay = 260 + Math.cos(this.time * 7 + i * 0.9) * 260;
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
    // sparkles from hands and feet while performing
    if (this.move || (this.dead && !this.landed)) {
      for (const k of ['haN', 'haF', 'ftN', 'ftF']) {
        if (Math.random() < dt * 34) {
          this.addPart(J[k][0], J[k][1], rand(-20, 20), rand(-20, 20), rand(0.35, 0.7), rand(0.7, 1.5), pick([[190, 245, 255], [255, 255, 255], [255, 190, 230]]));
        }
      }
    }
    // ambient motes around the spirit
    if (Math.random() < dt * 8) this.addPart(J.mid[0] + rand(-8, 8), J.mid[1] + rand(-8, 8), rand(-10, 10), rand(-25, -5), rand(0.6, 1.2), rand(0.5, 1), [170, 230, 255]);
    for (let i = this.parts.length - 1; i >= 0; i--) {
      const p = this.parts[i];
      p.life += dt;
      if (p.life >= p.max) { this.parts.splice(i, 1); continue; }
      p.wx += p.vx * dt; p.y += p.vy * dt;
      p.vx *= Math.exp(-dt * 2.5); p.vy *= Math.exp(-dt * 2.5); p.vy += 20 * dt;
    }
    for (let i = this.rings.length - 1; i >= 0; i--) {
      const r = this.rings[i]; r.life += dt;
      if (r.life > r.max) this.rings.splice(i, 1);
    }
    // light trail (world-anchored, so it draws the flight arc)
    this.trail.push({ wx: J.mid[0] + scroll, y: J.mid[1], t: this.time });
    while (this.trail.length && this.time - this.trail[0].t > 0.55) this.trail.shift();
    // afterimages on fast spins/twists
    this.ghostT -= dt;
    const fast = Math.abs(this.rotVel) > 7 || Math.abs(this.sxVel) > 5;
    if (fast && this.ghostT <= 0 && !this.dead) {
      const g = {}; for (const k in J) g[k] = Array.isArray(J[k]) ? [J[k][0] + scroll, J[k][1]] : J[k];
      this.ghosts.push({ J: g, life: 0 });
      this.ghostT = 0.028;
    }
    for (let i = this.ghosts.length - 1; i >= 0; i--) { this.ghosts[i].life += dt; if (this.ghosts[i].life > 0.22) this.ghosts.splice(i, 1); }
  }

  // ------------------------------------------------------------ drawing (display canvas)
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

  draw(ctx, D, ox, oy, scroll, env) {
    if (!this.J) return;
    const J = this.J;
    const night = 1 - env.pal.light;
    const X = (wx) => (wx - scroll) * D + ox, Y = (y) => y * D + oy;
    const P = (p) => [p[0] * D + ox, p[1] * D + oy];
    ctx.save();
    ctx.lineCap = 'round'; ctx.lineJoin = 'round';
    ctx.globalCompositeOperation = 'lighter';
    // trail
    const tr = this.trail;
    if (tr.length > 2) {
      for (let i = 1; i < tr.length; i++) {
        const f = i / tr.length;
        ctx.strokeStyle = css(mixc([140, 120, 255], [150, 240, 255], f), f * (0.35 + night * 0.25));
        ctx.lineWidth = Math.max(1, f * 7 * D);
        ctx.beginPath(); ctx.moveTo(X(tr[i - 1].wx), Y(tr[i - 1].y)); ctx.lineTo(X(tr[i].wx), Y(tr[i].y)); ctx.stroke();
      }
    }
    // afterimages
    for (const g of this.ghosts) {
      const a = (1 - g.life / 0.22) * 0.35;
      this.drawFigure(ctx, g.J, D, (p) => [X(p[0]), Y(p[1])], a, true);
    }
    // body glow
    const gc = P(J.mid), gr = HS * (30 + night * 14 + Math.sin(this.time * 3) * 2) * D;
    ctx.globalAlpha = 0.28 + night * 0.32 + env.flash * 0.2;
    ctx.drawImage(this.glow([120, 220, 255]), gc[0] - gr, gc[1] - gr, gr * 2, gr * 2);
    ctx.globalAlpha = 1;
    // rings
    for (const r of this.rings) {
      const f = r.life / r.max;
      ctx.strokeStyle = css(r.big ? [255, 220, 240] : [180, 240, 255], (1 - f) * 0.7);
      ctx.lineWidth = (r.big ? 3 : 2) * D * (1 - f) + 0.5;
      ctx.beginPath(); ctx.arc(X(r.wx), Y(r.y), (r.r + f * (r.big ? 70 : 26)) * D, 0, TAU); ctx.stroke();
    }
    // particles
    for (const p of this.parts) {
      const f = p.life / p.max, a = (1 - f) * (f < 0.1 ? f * 10 : 1);
      const s = p.size * D * (1 - f * 0.5);
      const px = X(p.wx), py = Y(p.y);
      ctx.globalAlpha = a * 0.5;
      ctx.drawImage(this.glow(p.col), px - s * 4, py - s * 4, s * 8, s * 8);
      ctx.globalAlpha = a; ctx.fillStyle = css(p.col);
      ctx.fillRect(px - s / 2, py - s / 2, s, s);
    }
    ctx.globalAlpha = 1;
    ctx.globalCompositeOperation = 'source-over';
    // scarf (behind body)
    this.drawScarf(ctx, D, ox, oy, env);
    // the spirit
    this.drawFigure(ctx, J, D, P, 1, false, env);
    ctx.restore();
  }

  drawScarf(ctx, D, ox, oy, env) {
    const sc = this.scarf, n = sc.length;
    const left = [], right = [];
    for (let i = 0; i < n; i++) {
      const a = sc[Math.max(0, i - 1)], b = sc[Math.min(n - 1, i + 1)];
      let dx = b.x - a.x, dy = b.y - a.y; const d = Math.hypot(dx, dy) || 1; dx /= d; dy /= d;
      const w = HS * lerp(2.4, 0.5, i / (n - 1)) * (1 + Math.sin(this.time * 10 - i * 0.8) * 0.12);
      left.push([(sc[i].x - dy * w) * D + ox, (sc[i].y + dx * w) * D + oy]);
      right.push([(sc[i].x + dy * w) * D + ox, (sc[i].y - dx * w) * D + oy]);
    }
    const tint = mixc([255, 255, 255], env.pal.amb, 0.35);
    ctx.fillStyle = css(mulc([255, 78, 112], tint));
    ctx.beginPath(); ctx.moveTo(left[0][0], left[0][1]);
    for (let i = 1; i < n; i++) ctx.lineTo(left[i][0], left[i][1]);
    for (let i = n - 1; i >= 0; i--) ctx.lineTo(right[i][0], right[i][1]);
    ctx.closePath(); ctx.fill();
    ctx.strokeStyle = css(mulc([255, 176, 160], tint)); ctx.lineWidth = Math.max(1, 0.9 * D);
    ctx.beginPath(); ctx.moveTo(right[0][0], right[0][1]);
    for (let i = 1; i < n - 2; i++) ctx.lineTo(right[i][0], right[i][1]);
    ctx.stroke();
    // knot at the neck
    const nk = [sc[0].x * D + ox, sc[0].y * D + oy];
    ctx.fillStyle = css(mulc([255, 96, 128], tint));
    ctx.beginPath(); ctx.arc(nk[0], nk[1], 2.6 * HS * D, 0, TAU); ctx.fill();
  }

  drawFigure(ctx, J, D, P, alpha, ghost, env) {
    const line = (a, b, w, col) => { const p = P(a), q = P(b); ctx.strokeStyle = col; ctx.lineWidth = w * D * HS; ctx.beginPath(); ctx.moveTo(p[0], p[1]); ctx.lineTo(q[0], q[1]); ctx.stroke(); };
    const limb = (a, b, c, w1, w2, col) => { line(a, b, w1, col); line(b, c, w2, col); };
    const dot = (p, r, col) => { const q = P(p); ctx.fillStyle = col; ctx.beginPath(); ctx.arc(q[0], q[1], r * D * HS, 0, TAU); ctx.fill(); };
    const ear = (b, t, col) => {
      const p = P(b), q = P(t);
      const dx = q[0] - p[0], dy = q[1] - p[1], len = Math.hypot(dx, dy) || 1;
      const nx = -dy / len, ny = dx / len, w = 2.6 * D * HS;
      ctx.fillStyle = col; ctx.beginPath();
      ctx.moveTo(p[0] + nx * w, p[1] + ny * w);
      ctx.quadraticCurveTo(p[0] + dx * 0.5 + nx * w * 1.3, p[1] + dy * 0.5 + ny * w * 1.3, q[0], q[1]);
      ctx.quadraticCurveTo(p[0] + dx * 0.5 - nx * w * 0.6, p[1] + dy * 0.5 - ny * w * 0.6, p[0] - nx * w, p[1] - ny * w);
      ctx.fill();
    };
    let core, far, tip;
    if (ghost) {
      ctx.globalCompositeOperation = 'lighter';
      core = far = tip = `rgba(140,220,255,${alpha})`;
    } else {
      const fl = env ? env.flash : 0;
      core = css(mixc([232, 248, 255], [255, 255, 255], fl));
      far = css(mixc([150, 196, 230], [210, 225, 255], fl));
      tip = '#8fe9ff';
    }
    // far limbs
    limb(J.sh, J.elF, J.haF, 2.9, 2.4, far);
    limb(J.hip, J.knF, J.ftF, 3.3, 2.7, far);
    ear(J.ear2b, J.ear2t, far);
    // torso
    line(J.hip, J.mid, 6.2, core);
    line(J.mid, J.neck, 7.2, core);
    // near leg
    limb(J.hip, J.knN, J.ftN, 3.5, 2.9, core);
    // head + ears
    ear(J.ear1b, J.ear1t, core);
    if (!ghost) {
      const a = P(J.ear1t), b = P(J.ear1b);
      ctx.strokeStyle = tip; ctx.lineWidth = 1.4 * D * HS;
      ctx.beginPath(); ctx.moveTo(a[0], a[1]); ctx.lineTo(lerp(a[0], b[0], 0.3), lerp(a[1], b[1], 0.3)); ctx.stroke();
    }
    dot(J.head, 6.3, core);
    if (!ghost) {
      // eye (only when facing the camera side)
      if (Math.abs(J.sx) > 0.25) {
        const e = P(J.eye);
        ctx.fillStyle = '#1a2348';
        ctx.beginPath(); ctx.ellipse(e[0], e[1], 1.3 * HS * D * Math.abs(J.sx), 2.0 * HS * D, J.rot, 0, TAU); ctx.fill();
        ctx.fillStyle = '#9ff0ff'; ctx.fillRect(e[0] - 0.3 * D, e[1] - 1.1 * D, Math.max(1, 0.7 * D), Math.max(1, 0.7 * D));
      }
    }
    // near arm on top
    limb(J.sh, J.elN, J.haN, 3.0, 2.5, core);
    dot(J.haN, 1.5, core);
    if (ghost) ctx.globalCompositeOperation = 'source-over';
  }
}
