'use strict';
// =====================================================================
//  SOUND: everything is synthesized live with the Web Audio API.
//  Generative music follows the time of day; ambience follows weather;
//  every acrobatic move gets its own whoosh.
// =====================================================================
const mtof = (n) => 440 * Math.pow(2, (n - 69) / 12);
const MOODS = {
  dawn: { chords: [[55, 59, 62, 66], [48, 55, 62, 64], [52, 55, 59, 62], [50, 55, 57, 62]], scale: [67, 69, 71, 74, 76], dens: 0.32 },
  day: { chords: [[50, 57, 62, 66], [45, 52, 57, 61], [47, 54, 59, 62], [43, 50, 55, 59]], scale: [74, 76, 78, 81, 83], dens: 0.36 },
  dusk: { chords: [[41, 48, 53, 57, 64], [40, 47, 52, 55, 62], [38, 45, 50, 53, 60], [36, 43, 48, 52, 59]], scale: [72, 74, 76, 79, 81], dens: 0.3 },
  night: { chords: [[33, 45, 48, 52, 59], [29, 41, 45, 48, 55], [26, 38, 45, 48, 53], [28, 40, 43, 47, 50]], scale: [69, 72, 74, 76, 79], dens: 0.22 },
};

class Sound {
  constructor() {
    this.C = null; this.muted = false; this.step = 0; this.chord = 0; this.nextNote = 0;
    this.pads = []; this.mood = 'day'; this.lastNote = 0;
    this.birdT = 2; this.owlT = 15; this.dropAcc = 0; this.chimeT = 4; this.t = 0;
    this.lastStumble = -9;
    this.ch = { music: true, score: true, ambient: true };
    try { Object.assign(this.ch, JSON.parse(localStorage.getItem('aerial_sound') || '{}')); } catch (e) { /* ignore */ }
  }
  // user toggles: music / score sounds / ambient (environment + jumps + impacts)
  setChannel(key, on) {
    this.ch[key] = on;
    try { localStorage.setItem('aerial_sound', JSON.stringify(this.ch)); } catch (e) { /* ignore */ }
    this.applyChannels();
  }
  applyChannels() {
    if (!this.C) return;
    const t = this.C.currentTime;
    this.musicEn.gain.setTargetAtTime(this.ch.music ? 1 : 0, t, 0.08);
    this.scoreBus.gain.setTargetAtTime(this.ch.score ? 1 : 0, t, 0.03);
    this.ambEn.gain.setTargetAtTime(this.ch.ambient ? 1 : 0, t, 0.08);
    this.sfxBus.gain.setTargetAtTime(this.ch.ambient ? 0.9 : 0, t, 0.03);
  }
  init() {
    if (this.C) { if (this.C.state !== 'running') this.C.resume(); return; }
    const AC = window.AudioContext || window.webkitAudioContext;
    if (!AC) return;
    let C;
    try { C = new AC({ latencyHint: 'interactive' }); } catch (e) { C = new AC(); }
    this.C = C;
    // Phone speakers reproduce almost nothing below ~250 Hz and are much quieter than laptop
    // speakers, so on touch devices the mix gets a speaker EQ (cut sub-bass, lift presence)
    // and more loudness, with a limiter so nothing clips.
    this.mobile = /Android|iPhone|iPad|iPod|Mobile/i.test(navigator.userAgent) || navigator.maxTouchPoints > 1 || !!(window.matchMedia && window.matchMedia('(pointer: coarse)').matches);
    this.vol = this.mobile ? 2.2 : 0.9;
    this.master = C.createGain(); this.master.gain.value = this.muted ? 0 : this.vol;
    let comp = C.createDynamicsCompressor();
    comp.threshold.value = this.mobile ? -22 : -16; comp.ratio.value = this.mobile ? 4 : 3.5; comp.attack.value = 0.01; comp.release.value = 0.25;
    let head = this.master;
    if (this.mobile) {
      const hp = C.createBiquadFilter(); hp.type = 'highpass'; hp.frequency.value = 130; hp.Q.value = 0.7;
      const pres = C.createBiquadFilter(); pres.type = 'peaking'; pres.frequency.value = 2600; pres.Q.value = 0.8; pres.gain.value = 5;
      const body = C.createBiquadFilter(); body.type = 'peaking'; body.frequency.value = 600; body.Q.value = 0.9; body.gain.value = 3;
      head.connect(hp); hp.connect(body); body.connect(pres); head = pres;
    }
    head.connect(comp);
    let out = comp;
    if (this.mobile) {
      const makeup = C.createGain(); makeup.gain.value = 1.35;
      const lim = C.createDynamicsCompressor();
      lim.threshold.value = -4; lim.knee.value = 0; lim.ratio.value = 20; lim.attack.value = 0.002; lim.release.value = 0.12;
      comp.connect(makeup); makeup.connect(lim); out = lim;
    }
    out.connect(C.destination);
    comp = out;
    this.analyser = C.createAnalyser(); this.analyser.fftSize = 1024; comp.connect(this.analyser); // signal meter for diagnostics
    // reverb
    this.verb = C.createConvolver(); this.verb.buffer = this.impulse(2.6, 2.8);
    const vOut = C.createGain(); vOut.gain.value = 0.55; this.verb.connect(vOut); vOut.connect(this.master);
    // noise buffers
    this.white = this.noise('white', 3); this.pink = this.noise('pink', 4); this.brown = this.noise('brown', 4);
    // buses
    this.musicBus = C.createGain(); this.musicBus.gain.value = 0.5;
    this.musicFilter = C.createBiquadFilter(); this.musicFilter.type = 'lowpass'; this.musicFilter.frequency.value = 9000;
    this.musicEn = C.createGain();
    this.musicBus.connect(this.musicFilter); this.musicFilter.connect(this.musicEn); this.musicEn.connect(this.master); this.send(this.musicEn, 0.6);
    this.ambBus = C.createGain(); this.ambBus.gain.value = 1;
    this.ambFilter = C.createBiquadFilter(); this.ambFilter.type = 'lowpass'; this.ambFilter.frequency.value = 18000;
    this.ambEn = C.createGain();
    this.ambBus.connect(this.ambFilter); this.ambFilter.connect(this.ambEn); this.ambEn.connect(this.master); this.send(this.ambEn, 0.22);
    this.sfxBus = C.createGain(); this.sfxBus.gain.value = 0.9; this.sfxBus.connect(this.master); this.send(this.sfxBus, 0.3);
    this.scoreBus = C.createGain(); this.scoreBus.connect(this.master); this.send(this.scoreBus, 0.3);
    // ambience loops
    this.wind = this.loop(this.pink, 'bandpass', 420, 0.8, this.ambBus);
    this.whistle = this.loop(this.white, 'bandpass', 1300, 9, this.ambBus);
    this.rain = this.loop(this.white, 'highpass', 1100, 0.5, this.ambBus);
    const rlp = C.createBiquadFilter(); rlp.type = 'lowpass'; rlp.frequency.value = 7500;
    this.rain.f.disconnect(); this.rain.f.connect(rlp); rlp.connect(this.rain.g);
    this.rainLow = this.loop(this.brown, 'lowpass', 520, 0.6, this.ambBus);
    this.fallWind = this.loop(this.pink, 'bandpass', 700, 1.4, this.sfxBus);
    // crickets: carrier gated by two LFOs
    const car = C.createOscillator(); car.frequency.value = 4300;
    const g1 = C.createGain(); g1.gain.value = 0.5;
    const l1 = C.createOscillator(); l1.frequency.value = 32; const l1g = C.createGain(); l1g.gain.value = 0.5; l1.connect(l1g); l1g.connect(g1.gain);
    const g2 = C.createGain(); g2.gain.value = 0.5;
    const l2 = C.createOscillator(); l2.type = 'square'; l2.frequency.value = 1.6; const l2g = C.createGain(); l2g.gain.value = 0.5; l2.connect(l2g); l2g.connect(g2.gain);
    this.crickets = C.createGain(); this.crickets.gain.value = 0;
    car.connect(g1); g1.connect(g2); g2.connect(this.crickets); this.crickets.connect(this.ambBus);
    car.start(); l1.start(); l2.start();
    this.nextNote = C.currentTime + 0.1;
    this.applyChannels();
  }
  setMuted(m) { this.muted = m; if (this.C) this.master.gain.setTargetAtTime(m ? 0 : this.vol, this.C.currentTime, 0.05); }
  send(node, amt) { const g = this.C.createGain(); g.gain.value = amt; node.connect(g); g.connect(this.verb); return g; }
  impulse(sec, decay) {
    const C = this.C, len = Math.floor(C.sampleRate * sec), b = C.createBuffer(2, len, C.sampleRate);
    for (let ch = 0; ch < 2; ch++) { const d = b.getChannelData(ch); for (let i = 0; i < len; i++) d[i] = (Math.random() * 2 - 1) * Math.pow(1 - i / len, decay); }
    return b;
  }
  noise(type, sec) {
    const C = this.C, len = Math.floor(C.sampleRate * sec), b = C.createBuffer(1, len, C.sampleRate), d = b.getChannelData(0);
    let b0 = 0, b1 = 0, b2 = 0, b3 = 0, b4 = 0, b5 = 0, b6 = 0, last = 0;
    for (let i = 0; i < len; i++) {
      const w = Math.random() * 2 - 1;
      if (type === 'white') d[i] = w;
      else if (type === 'pink') {
        b0 = 0.99886 * b0 + w * 0.0555179; b1 = 0.99332 * b1 + w * 0.0750759; b2 = 0.969 * b2 + w * 0.153852;
        b3 = 0.8665 * b3 + w * 0.3104856; b4 = 0.55 * b4 + w * 0.5329522; b5 = -0.7616 * b5 - w * 0.016898;
        d[i] = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362) * 0.11; b6 = w * 0.115926;
      } else { last = (last + 0.02 * w) / 1.02; d[i] = last * 3.5; }
    }
    return b;
  }
  loop(buf, type, f, Q, bus) {
    const C = this.C, src = C.createBufferSource(); src.buffer = buf; src.loop = true;
    src.loopStart = Math.random(); // decorrelate
    const filt = C.createBiquadFilter(); filt.type = type; filt.frequency.value = f; filt.Q.value = Q;
    const g = C.createGain(); g.gain.value = 0;
    src.connect(filt); filt.connect(g); g.connect(bus); src.start(0, Math.random() * 2);
    return { src, f: filt, g };
  }
  set(param, v, tau = 0.4) { param.setTargetAtTime(v, this.C.currentTime, tau); }
  oneShotNoise(buf, t, dur, rate = 1) {
    const s = this.C.createBufferSource(); s.buffer = buf; s.playbackRate.value = rate;
    s.start(t, Math.random() * (buf.duration - dur - 0.1)); s.stop(t + dur + 0.05);
    return s;
  }
  panner(v) { const C = this.C; if (C.createStereoPanner) { const p = C.createStereoPanner(); p.pan.value = v; return p; } return C.createGain(); }

  // ------------------------------------------------------------ musical voices
  pluck(t, f, v, bus) {
    const C = this.C, o1 = C.createOscillator(), o2 = C.createOscillator(), lp = C.createBiquadFilter(), g = C.createGain();
    o1.type = 'triangle'; o1.frequency.value = f; o2.type = 'sine'; o2.frequency.value = f * 2.001;
    lp.type = 'lowpass'; lp.frequency.setValueAtTime(4200, t); lp.frequency.exponentialRampToValueAtTime(700, t + 1.2);
    g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(v, t + 0.006); g.gain.exponentialRampToValueAtTime(0.0001, t + 1.7);
    const g2 = C.createGain(); g2.gain.value = 0.3;
    o1.connect(lp); o2.connect(g2); g2.connect(lp); lp.connect(g); g.connect(bus || this.musicBus);
    o1.start(t); o2.start(t); o1.stop(t + 1.8); o2.stop(t + 1.8);
  }
  bell(t, f, v, bus, decay = 3) {
    const C = this.C, g = C.createGain();
    g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(v, t + 0.004); g.gain.exponentialRampToValueAtTime(0.0001, t + decay);
    g.connect(bus || this.musicBus);
    [[1, 1], [2.76, 0.45], [5.4, 0.22], [8.93, 0.1]].forEach(([m, a]) => {
      if (f * m > 16000) return;
      const o = C.createOscillator(), og = C.createGain(); o.frequency.value = f * m; og.gain.value = a;
      o.connect(og); og.connect(g); o.start(t); o.stop(t + decay + 0.1);
    });
  }
  soft(t, f, v) {
    const C = this.C, o = C.createOscillator(), o2 = C.createOscillator(), g = C.createGain();
    o.type = 'sine'; o.frequency.value = f; o2.type = 'triangle'; o2.frequency.value = f; o2.detune.value = 4;
    g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(v, t + 0.05); g.gain.exponentialRampToValueAtTime(0.0001, t + 2.6);
    const g2 = C.createGain(); g2.gain.value = 0.35;
    o.connect(g); o2.connect(g2); g2.connect(g); g.connect(this.musicBus);
    o.start(t); o2.start(t); o.stop(t + 2.7); o2.stop(t + 2.7);
  }
  pad(chord, t, light) {
    const C = this.C;
    for (const p of this.pads) { p.g.gain.cancelScheduledValues(t); p.g.gain.setTargetAtTime(0, t, 1.4); p.oscs.forEach((o) => o.stop(t + 7)); }
    this.pads = [];
    for (const n of chord) {
      const g = C.createGain(); g.gain.value = 0; g.gain.setTargetAtTime(0.018, t, 1.2);
      const lp = C.createBiquadFilter(); lp.type = 'lowpass'; lp.frequency.value = 450 + light * 1000 + (this.mobile ? 700 : 0); lp.Q.value = 0.6;
      // on phones, lift bass notes an octave into the range the speaker can actually play
      const nn = this.mobile && n < 48 ? n + 12 : n;
      const oscs = [-7, 7].map((dt) => { const o = C.createOscillator(); o.type = 'sawtooth'; o.frequency.value = mtof(nn); o.detune.value = dt; o.connect(lp); o.start(t); return o; });
      lp.connect(g); g.connect(this.musicBus);
      this.pads.push({ g, oscs });
    }
  }
  moodFor(env) {
    const t = env.t;
    if (t < 0.22 || t >= 0.8) return 'night';
    if (t < 0.34) return 'dawn';
    if (t < 0.67) return 'day';
    return 'dusk';
  }
  playStep(t, env) {
    const w = env.w;
    if (this.step % 32 === 0) {
      this.mood = this.moodFor(env);
      const M = MOODS[this.mood];
      this.chord = (this.chord + 1) % M.chords.length;
      this.pad(M.chords[this.chord], t, env.pal.light);
      // soft bass root
      const root = M.chords[this.chord][0];
      this.soft(t, mtof(root < 40 ? root + 12 : root), 0.05);
    }
    const M = MOODS[this.mood];
    let dens = M.dens * (1 - w.rain * 0.35) * (1 - w.storm * 0.6);
    if (this.step % 2 === 1) dens *= 0.5;
    if (Math.random() < dens) {
      let idx;
      do { idx = Math.floor(Math.random() * M.scale.length); } while (idx === this.lastNote && Math.random() < 0.7);
      this.lastNote = idx;
      const n = M.scale[idx] + (Math.random() < 0.25 ? 12 : 0) - (this.mood === 'night' ? 12 : 0);
      const v = rand(0.05, 0.1);
      if (w.snow > 0.4) this.bell(t, mtof(n + 12), v * 0.45);
      else if (this.mood === 'night' || w.rain > 0.5) this.soft(t, mtof(n), v * 0.9);
      else this.pluck(t, mtof(n), v);
      // little run now and then during the day
      if (this.mood !== 'night' && Math.random() < 0.08) for (let i = 1; i < 4; i++) this.pluck(t + i * 0.09, mtof(M.scale[(idx + i) % 5] + 12), v * 0.5);
    }
    this.step++;
  }

  // ------------------------------------------------------------ per-frame ambience
  update(dt, env, game) {
    if (!this.C || this.C.state !== 'running') return;
    this.t += dt;
    const C = this.C, now = C.currentTime, w = env.w, day = env.pal.lightRaw, night = 1 - day;
    // music scheduler
    const stepDur = 60 / 76 / 2;
    if (this.nextNote < now) this.nextNote = now + 0.05;
    while (this.nextNote < now + 0.25) { this.playStep(this.nextNote, env); this.nextNote += stepDur; }
    // ambience levels
    this.set(this.wind.g.gain, 0.035 + w.wind * 0.3 + w.storm * 0.08 + env.gust * 0.16 + w.snow * 0.04);
    this.set(this.wind.f.frequency, 260 + w.wind * 480 + env.gust * 900 + Math.sin(this.t * 0.3) * 80, 0.6);
    this.set(this.whistle.g.gain, clamp((w.wind - 0.45) * 2, 0, 1) * 0.028 * (0.3 + env.gust));
    this.set(this.whistle.f.frequency, 900 + env.gust * 1500 + Math.sin(this.t * 0.7) * 200, 0.5);
    this.set(this.rain.g.gain, w.rain * 0.2);
    this.set(this.rainLow.g.gain, w.rain * 0.15 + w.storm * 0.12);
    this.set(this.crickets.gain, Math.pow(clamp(night * 1.3 - 0.3, 0, 1), 2) * (1 - w.rain) * (1 - w.snow) * (1 - w.wind * 0.7) * 0.014);
    this.set(this.ambFilter.frequency, 18000 - w.snow * 15000 - w.fog * 6000, 1);
    const playing = game.mode === 'play';
    const fall = playing ? clamp((game.vy - 90) / 220, 0, 1) : 0;
    this.set(this.fallWind.g.gain, fall * 0.1 + (playing ? 0.015 : 0), 0.15);
    this.set(this.fallWind.f.frequency, 500 + fall * 900, 0.2);
    this.set(this.musicBus.gain, 0.5 * (1 - w.storm * 0.35), 1);
    // critters
    if (day > 0.6 && w.rain < 0.2 && w.snow < 0.3 && w.storm < 0.1) {
      this.birdT -= dt * (1 - w.wind * 0.6);
      if (this.birdT <= 0) { this.chirp(); this.birdT = rand(1.2, 5); }
    }
    if (night > 0.75 && w.rain < 0.2) {
      this.owlT -= dt;
      if (this.owlT <= 0) { this.owl(); this.owlT = rand(14, 30); }
    }
    this.dropAcc += dt * w.rain * 28;
    while (this.dropAcc > 1) { this.dropAcc--; this.drop(); }
    if (w.wind > 0.55) {
      this.chimeT -= dt * env.gust * 2;
      if (this.chimeT <= 0) { this.windChimes(); this.chimeT = rand(3, 8); }
    }
  }
  chirp() {
    const C = this.C, t = C.currentTime + rand(0, 0.2);
    const pan = this.panner(rand(-0.8, 0.8)); pan.connect(this.ambBus);
    const n = randi(2, 5), base = rand(2600, 4200);
    for (let i = 0; i < n; i++) {
      const o = C.createOscillator(), g = C.createGain(), st = t + i * rand(0.07, 0.14);
      o.frequency.setValueAtTime(base, st); o.frequency.exponentialRampToValueAtTime(base * rand(1.2, 1.6), st + 0.03); o.frequency.exponentialRampToValueAtTime(base * rand(0.7, 0.9), st + 0.07);
      g.gain.setValueAtTime(0.0001, st); g.gain.exponentialRampToValueAtTime(0.03, st + 0.01); g.gain.exponentialRampToValueAtTime(0.0001, st + 0.08);
      o.connect(g); g.connect(pan); o.start(st); o.stop(st + 0.1);
    }
  }
  owl() {
    const C = this.C, t = C.currentTime;
    const pan = this.panner(rand(-0.7, 0.7)); pan.connect(this.ambBus);
    [[0, 0.35], [0.5, 0.25], [0.8, 0.6]].forEach(([d, len]) => {
      const o = C.createOscillator(), g = C.createGain(), st = t + d;
      o.frequency.setValueAtTime(390, st); o.frequency.linearRampToValueAtTime(350, st + len);
      g.gain.setValueAtTime(0.0001, st); g.gain.exponentialRampToValueAtTime(0.03, st + 0.06); g.gain.exponentialRampToValueAtTime(0.0001, st + len);
      o.connect(g); g.connect(pan); o.start(st); o.stop(st + len + 0.05);
    });
  }
  drop() {
    const C = this.C, t = C.currentTime + rand(0, 0.05), o = C.createOscillator(), g = C.createGain();
    const f = rand(1400, 4200);
    o.frequency.setValueAtTime(f, t); o.frequency.exponentialRampToValueAtTime(f * 0.6, t + 0.03);
    g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(rand(0.006, 0.02), t + 0.002); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.04);
    const pan = this.panner(rand(-1, 1));
    o.connect(g); g.connect(pan); pan.connect(this.ambBus); o.start(t); o.stop(t + 0.05);
  }
  windChimes() {
    const t = this.C.currentTime, M = MOODS[this.mood];
    for (let i = 0; i < randi(2, 5); i++) this.bell(t + i * rand(0.1, 0.3), mtof(pick(M.scale) + 12), 0.025, this.ambBus, 2.5);
  }
  thunder(dist) {
    if (!this.C) return;
    const C = this.C, t0 = C.currentTime + 0.12 + dist * 2.6;
    if (dist < 0.35) { // crack
      const s = this.oneShotNoise(this.white, t0, 0.6), hp = C.createBiquadFilter(), g = C.createGain();
      hp.type = 'highpass'; hp.frequency.value = 1200;
      g.gain.setValueAtTime(0.0001, t0); g.gain.exponentialRampToValueAtTime(0.5, t0 + 0.005); g.gain.exponentialRampToValueAtTime(0.0001, t0 + 0.5);
      s.connect(hp); hp.connect(g); g.connect(this.sfxBus);
    }
    const s = this.oneShotNoise(this.brown, t0, 3.8, rand(0.6, 0.95)), lp = C.createBiquadFilter(), g = C.createGain();
    lp.type = 'lowpass'; lp.frequency.value = 170 + (1 - dist) * 380;
    const peak = (1 - dist * 0.55) * 0.95;
    g.gain.setValueAtTime(0.0001, t0); g.gain.exponentialRampToValueAtTime(peak, t0 + 0.08 + dist * 0.4);
    let tt = t0 + 0.35;
    for (let i = 0; i < 5; i++) { g.gain.setTargetAtTime(peak * rand(0.3, 0.9), tt, 0.12); tt += rand(0.25, 0.6); }
    g.gain.setTargetAtTime(0.0001, tt, 0.9);
    s.connect(lp); lp.connect(g); g.connect(this.sfxBus);
  }

  // ------------------------------------------------------------ gameplay sfx
  flap(m) {
    if (!this.C) return;
    const C = this.C, t = C.currentTime;
    const dur = clamp(m.dur * 0.72, 0.22, 0.7);
    const kind = m.snd;
    const pan = this.panner(rand(-0.25, 0.25)); pan.connect(this.sfxBus);
    // airy whoosh
    const src = this.oneShotNoise(this.white, t, dur + 0.05), bp = C.createBiquadFilter(), g = C.createGain();
    bp.type = 'bandpass'; bp.Q.value = kind === 'wing' ? 0.9 : 1.6;
    const f0 = kind === 'wing' ? 500 : kind === 'twist' ? 1800 : 700, f1 = kind === 'wing' ? 1500 : kind === 'twist' ? 600 : 2200;
    bp.frequency.setValueAtTime(f0 * rand(0.85, 1.15), t); bp.frequency.exponentialRampToValueAtTime(f1 * rand(0.85, 1.15), t + dur);
    g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(0.42, t + 0.025); g.gain.exponentialRampToValueAtTime(0.0001, t + dur);
    src.connect(bp); bp.connect(g);
    // spins / twists pulse the whoosh ("whum-whum")
    const pulses = Math.abs(m.spin || 0) + (m.twists || 0);
    if (pulses > 0) {
      const am = C.createGain(); am.gain.value = 0.55;
      const lfo = C.createOscillator(); lfo.frequency.value = pulses / (m.dur * 0.9);
      const depth = C.createGain(); depth.gain.value = 0.45; lfo.connect(depth); depth.connect(am.gain);
      lfo.start(t); lfo.stop(t + dur + 0.05);
      g.connect(am); am.connect(pan);
    } else g.connect(pan);
    // body "whump" of the push
    const o = C.createOscillator(), og = C.createGain();
    o.frequency.setValueAtTime(170, t); o.frequency.exponentialRampToValueAtTime(65, t + 0.12);
    og.gain.setValueAtTime(0.0001, t); og.gain.exponentialRampToValueAtTime(0.18, t + 0.01); og.gain.exponentialRampToValueAtTime(0.0001, t + 0.16);
    o.connect(og); og.connect(this.sfxBus); o.start(t); o.stop(t + 0.18);
    // cloth flutter
    const fl = this.oneShotNoise(this.pink, t, 0.25), fg = C.createGain(), fbp = C.createBiquadFilter();
    fbp.type = 'bandpass'; fbp.frequency.value = 3200; fbp.Q.value = 2;
    fg.gain.setValueAtTime(0.0001, t); fg.gain.exponentialRampToValueAtTime(0.05, t + 0.02);
    for (let i = 1; i < 6; i++) fg.gain.setValueAtTime(i % 2 ? 0.015 : 0.05, t + i * 0.035);
    fg.gain.exponentialRampToValueAtTime(0.0001, t + 0.24);
    fl.connect(fbp); fbp.connect(fg); fg.connect(pan);
    // magical sparkle on fancier moves
    if (m.chime || Math.random() < 0.3) {
      const M = MOODS[this.mood], start = randi(0, 2);
      for (let i = 0; i < 4; i++) this.bell(t + 0.05 + i * 0.055, mtof(M.scale[(start + i) % 5] + 12), 0.022, this.sfxBus, 0.9);
    }
  }
  score(n) {
    if (!this.C) return;
    const t = this.C.currentTime, M = MOODS[this.mood];
    const duck = t - this.lastStumble < 0.45 ? 0.35 : 1;
    const a = M.scale[n % 5] + 12, b = M.scale[(n + 2) % 5] + 24;
    this.bell(t, mtof(a), 0.07 * duck, this.scoreBus, 1.6);
    this.bell(t + 0.08, mtof(b), 0.05 * duck, this.scoreBus, 1.8);
    if (n % 10 === 0 && n > 0) for (let i = 0; i < 5; i++) this.bell(t + 0.18 + i * 0.07, mtof(M.scale[i] + 24), 0.04, this.scoreBus, 2);
  }
  // brushing an obstacle: gritty scrape + a wobbly "whoa" whoosh, varied every time
  stumble(type, ground) {
    if (!this.C) return;
    const C = this.C, t = C.currentTime;
    this.lastStumble = t;
    const pan = this.panner(rand(-0.3, 0.3)); pan.connect(this.sfxBus);
    // IMPACT: body thud + sharp crack
    const th = C.createOscillator(), thg = C.createGain(), tf = ground ? rand(110, 150) : rand(150, 210);
    th.frequency.setValueAtTime(tf, t); th.frequency.exponentialRampToValueAtTime(tf * 0.35, t + 0.16);
    thg.gain.setValueAtTime(0.0001, t); thg.gain.exponentialRampToValueAtTime(0.65, t + 0.004); thg.gain.exponentialRampToValueAtTime(0.0001, t + 0.22);
    th.connect(thg); thg.connect(this.sfxBus); th.start(t); th.stop(t + 0.25);
    const ck = this.oneShotNoise(this.white, t, 0.08), ckf = C.createBiquadFilter(), ckg = C.createGain();
    ckf.type = 'highpass'; ckf.frequency.value = ground ? 900 : 2200;
    ckg.gain.setValueAtTime(0.0001, t); ckg.gain.exponentialRampToValueAtTime(0.5, t + 0.002); ckg.gain.exponentialRampToValueAtTime(0.0001, t + 0.06);
    ck.connect(ckf); ckf.connect(ckg); ckg.connect(pan);
    // a tiny voiced "oof!" (two formants on a buzzy source), pitch varies
    const v = C.createOscillator(), vg = C.createGain(), p0 = rand(260, 380);
    v.type = 'sawtooth'; v.frequency.setValueAtTime(p0, t + 0.02); v.frequency.exponentialRampToValueAtTime(p0 * rand(0.55, 0.75), t + 0.2);
    vg.gain.setValueAtTime(0.0001, t + 0.02); vg.gain.exponentialRampToValueAtTime(0.18, t + 0.04); vg.gain.exponentialRampToValueAtTime(0.0001, t + 0.22);
    v.connect(vg);
    for (const [ff, q, a] of [[rand(600, 800), 6, 1], [rand(1100, 1400), 8, 0.6]]) {
      const bf = C.createBiquadFilter(), bg = C.createGain(); bf.type = 'bandpass'; bf.frequency.value = ff; bf.Q.value = q; bg.gain.value = a;
      vg.connect(bf); bf.connect(bg); bg.connect(pan);
    }
    v.start(t + 0.02); v.stop(t + 0.25);
    const sc = this.oneShotNoise(ground ? this.brown : this.white, t, 0.3), bp = C.createBiquadFilter(), g = C.createGain();
    bp.type = 'bandpass'; bp.Q.value = rand(2, 5);
    bp.frequency.setValueAtTime(ground ? rand(300, 600) : rand(1400, 2600), t); bp.frequency.exponentialRampToValueAtTime(ground ? 200 : rand(600, 1000), t + 0.2);
    g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(ground ? 0.45 : 0.4, t + 0.008);
    for (let i = 1; i < 6; i++) g.gain.setValueAtTime(rand(0.05, 0.2), t + i * rand(0.02, 0.04)); // grit
    g.gain.exponentialRampToValueAtTime(0.0001, t + 0.26);
    sc.connect(bp); bp.connect(g); g.connect(pan);
    // pebbles / chips
    for (let i = 0; i < randi(2, 5); i++) {
      const o = C.createOscillator(), og = C.createGain(), st = t + rand(0.03, 0.3), f = ground ? rand(300, 700) : rand(1800, 4200);
      o.frequency.setValueAtTime(f, st); o.frequency.exponentialRampToValueAtTime(f * 0.7, st + 0.04);
      og.gain.setValueAtTime(0.0001, st); og.gain.exponentialRampToValueAtTime(0.06, st + 0.002); og.gain.exponentialRampToValueAtTime(0.0001, st + 0.06);
      o.connect(og); og.connect(pan); o.start(st); o.stop(st + 0.08);
    }
    // wobbling "whoa" air
    const w = this.oneShotNoise(this.pink, t, 0.7), wbp = C.createBiquadFilter(), wg = C.createGain();
    wbp.type = 'bandpass'; wbp.Q.value = 3;
    const f0 = rand(500, 900);
    wbp.frequency.setValueAtTime(f0, t);
    for (let i = 1; i < 7; i++) wbp.frequency.linearRampToValueAtTime(f0 * (i % 2 ? rand(1.4, 2) : rand(0.6, 0.9)), t + i * 0.09);
    wg.gain.setValueAtTime(0.0001, t); wg.gain.exponentialRampToValueAtTime(0.14, t + 0.05); wg.gain.exponentialRampToValueAtTime(0.0001, t + 0.65);
    w.connect(wbp); wbp.connect(wg); wg.connect(pan);
    if (type === 'dazed' || Math.random() < 0.25) { // little cartoon "tweet" of dizziness
      const M = MOODS[this.mood];
      for (let i = 0; i < 3; i++) this.bell(t + 0.12 + i * 0.09, mtof(M.scale[(4 - i) % 5] + 24), 0.02, this.sfxBus, 0.5);
    }
  }
  hit() {
    if (!this.C) return;
    const C = this.C, t = C.currentTime;
    const o = C.createOscillator(), og = C.createGain();
    o.frequency.setValueAtTime(150, t); o.frequency.exponentialRampToValueAtTime(32, t + 0.45);
    og.gain.setValueAtTime(0.0001, t); og.gain.exponentialRampToValueAtTime(0.8, t + 0.01); og.gain.exponentialRampToValueAtTime(0.0001, t + 0.55);
    o.connect(og); og.connect(this.sfxBus); o.start(t); o.stop(t + 0.6);
    const s = this.oneShotNoise(this.white, t, 0.4), lp = C.createBiquadFilter(), g = C.createGain();
    lp.type = 'lowpass'; lp.frequency.setValueAtTime(2400, t); lp.frequency.exponentialRampToValueAtTime(300, t + 0.3);
    g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(0.55, t + 0.005); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.35);
    s.connect(lp); lp.connect(g); g.connect(this.sfxBus);
    // crystalline shatter
    for (let i = 0; i < 7; i++) this.bell(t + rand(0, 0.25), rand(2500, 6000), 0.025, this.sfxBus, 0.7);
    // muffle the music, then let it breathe back
    this.musicFilter.frequency.cancelScheduledValues(t);
    this.musicFilter.frequency.setTargetAtTime(320, t, 0.04);
    this.musicFilter.frequency.setTargetAtTime(9000, t + 1.6, 0.9);
  }
  land() {
    if (!this.C) return;
    const C = this.C, t = C.currentTime;
    const s = this.oneShotNoise(this.brown, t, 0.3), lp = C.createBiquadFilter(), g = C.createGain();
    lp.type = 'lowpass'; lp.frequency.value = 500;
    g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(0.6, t + 0.01); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.25);
    s.connect(lp); lp.connect(g); g.connect(this.sfxBus);
  }
  start() {
    if (!this.C) return;
    const C = this.C, t = C.currentTime, M = MOODS[this.mood];
    const s = this.oneShotNoise(this.pink, t, 0.8), bp = C.createBiquadFilter(), g = C.createGain();
    bp.type = 'bandpass'; bp.Q.value = 1; bp.frequency.setValueAtTime(300, t); bp.frequency.exponentialRampToValueAtTime(2500, t + 0.6);
    g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(0.25, t + 0.3); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.75);
    s.connect(bp); bp.connect(g); g.connect(this.sfxBus);
    for (let i = 0; i < 3; i++) this.bell(t + 0.1 + i * 0.08, mtof(M.scale[i * 2 % 5] + 12), 0.04, this.sfxBus, 1.5);
  }
  // called on completed gestures: creates/resumes the context and plays a silent sample,
  // which is what actually unlocks audio output on mobile browsers and Android WebView
  unlock() {
    this.init();
    const C = this.C;
    if (!C) return;
    if (C.state !== 'running') C.resume();
    if (!this.unlocked) {
      this.unlocked = true;
      const b = C.createBuffer(1, 1, C.sampleRate), s = C.createBufferSource();
      s.buffer = b; s.connect(C.destination); s.start(0);
    }
  }
  suspend() { if (this.C && this.C.state === 'running') this.C.suspend(); }
  resume() { if (this.C && this.C.state === 'suspended') this.C.resume(); }
}
