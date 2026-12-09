package com.aerial.game.core;

import static com.aerial.game.core.U.*;

/**
 * Everything is synthesized live: generative music follows the time of day, ambience follows the
 * weather, every acrobatic move gets its own whoosh. The public methods may be called from any
 * thread; the work happens on the audio thread inside {@link Synth}.
 */
public final class Sound implements Synth.Ticker {
    private static float mtof(float n) { return (float) (440 * Math.pow(2, (n - 69) / 12.0)); }
    private static final class Mood { final int[][] chords; final int[] scale; final float dens; Mood(int[][] c, int[] s, float d) { chords = c; scale = s; dens = d; } }
    private static final Mood DAWN = new Mood(new int[][]{{55, 59, 62, 66}, {48, 55, 62, 64}, {52, 55, 59, 62}, {50, 55, 57, 62}}, new int[]{67, 69, 71, 74, 76}, 0.32f);
    private static final Mood DAY = new Mood(new int[][]{{50, 57, 62, 66}, {45, 52, 57, 61}, {47, 54, 59, 62}, {43, 50, 55, 59}}, new int[]{74, 76, 78, 81, 83}, 0.36f);
    private static final Mood DUSK = new Mood(new int[][]{{41, 48, 53, 57, 64}, {40, 47, 52, 55, 62}, {38, 45, 50, 53, 60}, {36, 43, 48, 52, 59}}, new int[]{72, 74, 76, 79, 81}, 0.3f);
    private static final Mood NIGHT = new Mood(new int[][]{{33, 45, 48, 52, 59}, {29, 41, 45, 48, 55}, {26, 38, 45, 48, 53}, {28, 40, 43, 47, 50}}, new int[]{69, 72, 74, 76, 79}, 0.22f);

    public final Synth S;
    /** user toggles: music / score sounds / ambient (environment + jumps + impacts) */
    public volatile boolean chMusic = true, chScore = true, chAmbient = true;
    /** in-game volume, 1..MAX_VOL in 3 dB steps (MAX_VOL is the previous full level) */
    public static final int MAX_VOL = 10, DEFAULT_VOL = 3;
    public volatile int volume = DEFAULT_VOL;
    private static float volGain(int v) { return v <= 0 ? 0 : OUT_LEVEL * (float) Math.pow(10, (v - MAX_VOL) * 3 / 20.0); }

    // ---- latest world state, written by the game thread, read by the audio thread
    private final float[] w = new float[6];
    private volatile float envT, light, lightRaw, gust, vy;
    private volatile boolean playing;

    // ---- audio-thread state
    private Synth.Gain master, musicBus, musicEn, ambBus, ambEn, sfxBus, scoreBus, crickets;
    private Synth.Biquad musicFilter, ambFilter;
    private Synth.Gain trim;
    private Synth.Node verb;
    private float[] white, pink, brown;
    private Loop wind, whistle, rain, rainLow, fallWind;
    private Synth.Gain[] pads = new Synth.Gain[0];
    private Synth.Osc[][] padOsc = new Synth.Osc[0][];
    private Mood mood = DAY;
    private int step = 0, chord = 0, lastNote = 0;
    private double nextNote = 0, lastStumble = -9;
    private float birdT = 2, owlT = 15, dropAcc = 0, chimeT = 4, t = 0, ctlAcc = 0;
    private final float vol = 2.2f;
    static final float OUT_LEVEL = 0.2f;
    private boolean muted;

    private static final class Loop { Synth.Biquad f; Synth.Gain g; }

    public Sound(int sampleRate) {
        S = new Synth(sampleRate);
        S.ticker = this;
        S.post(this::init);
    }

    // ================================================================ graph
    private void init() {
        Synth C = S;
        double now = C.time;
        C.persistent = true;
        white = noise(0, 3); pink = noise(1, 4); brown = noise(2, 4);
        // Phone speakers reproduce almost nothing below ~250 Hz, so the mix gets a speaker EQ
        // (cut sub-bass, lift body and presence), loudness, and a limiter so nothing clips.
        master = C.gain(muted ? 0 : vol);
        Synth.Biquad hp = C.filter(Synth.HP, 130, 0.7f);
        Synth.Biquad body = C.peak(600, 0.9f, 3), pres = C.peak(2600, 0.8f, 5);
        Synth.Comp comp = C.comp(-22, 30, 4, 0.01f, 0.25f, true);
        Synth.Gain makeup = C.gain(1.35f);
        Synth.Comp lim = C.comp(-3, 0, 20, 0.001f, 0.12f, false);
        master.to(hp).to(body).to(pres).to(comp).to(makeup).to(lim);
        // overall output level: the mix above is loud and dense, so trim it well below full scale so
        // even the lowest phone volume step is comfortable (about -14 dB)
        trim = C.gain(volGain(volume));
        lim.to(trim);
        C.out = trim;
        // reverb
        verb = C.reverb(0.78f, 0.3f, 0.45f);
        verb.to(C.gain(0.55f)).to(master);
        // buses
        musicBus = C.gain(0.5f);
        musicFilter = C.filter(Synth.LP, 9000, 1);
        musicEn = C.gain(chMusic ? 1 : 0);
        musicBus.to(musicFilter).to(musicEn).to(master); send(musicEn, 0.6f);
        ambBus = C.gain(1);
        ambFilter = C.filter(Synth.LP, 18000, 1);
        ambEn = C.gain(chAmbient ? 1 : 0);
        ambBus.to(ambFilter).to(ambEn).to(master); send(ambEn, 0.22f);
        sfxBus = C.gain(chAmbient ? 0.9f : 0); sfxBus.to(master); send(sfxBus, 0.3f);
        scoreBus = C.gain(chScore ? 1 : 0); scoreBus.to(master); send(scoreBus, 0.3f);
        // ambience loops
        wind = loop(pink, Synth.BP, 420, 0.8f, ambBus, null);
        whistle = loop(white, Synth.BP, 1300, 9, ambBus, null);
        rain = loop(white, Synth.HP, 1100, 0.5f, ambBus, C.filter(Synth.LP, 7500, 1));
        rainLow = loop(brown, Synth.LP, 520, 0.6f, ambBus, null);
        fallWind = loop(pink, Synth.BP, 700, 1.4f, sfxBus, null);
        // crickets: carrier gated by two LFOs
        Synth.Osc car = C.osc(Synth.SIN, 4300);
        Synth.Gain g1 = C.gain(0.5f), g2 = C.gain(0.5f);
        C.osc(Synth.SIN, 32).to(C.gain(0.5f)).to(g1.gain);
        C.osc(Synth.SQR, 1.6f).to(C.gain(0.5f)).to(g2.gain);
        crickets = C.gain(0);
        car.to(g1).to(g2).to(crickets).to(ambBus);
        C.persistent = false;
        nextNote = now + 0.1;
    }
    private void send(Synth.Node n, float amt) { n.to(S.gain(amt)).to(verb); }
    private float[] noise(int type, float sec) {
        int len = (int) (S.sr * sec);
        float[] d = new float[len];
        java.util.Random r = new java.util.Random();
        float b0 = 0, b1 = 0, b2 = 0, b3 = 0, b4 = 0, b5 = 0, b6 = 0, last = 0;
        for (int i = 0; i < len; i++) {
            float wv = r.nextFloat() * 2 - 1;
            if (type == 0) d[i] = wv;
            else if (type == 1) {
                b0 = 0.99886f * b0 + wv * 0.0555179f; b1 = 0.99332f * b1 + wv * 0.0750759f; b2 = 0.969f * b2 + wv * 0.153852f;
                b3 = 0.8665f * b3 + wv * 0.3104856f; b4 = 0.55f * b4 + wv * 0.5329522f; b5 = -0.7616f * b5 - wv * 0.016898f;
                d[i] = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + wv * 0.5362f) * 0.11f; b6 = wv * 0.115926f;
            } else { last = (last + 0.02f * wv) / 1.02f; d[i] = last * 3.5f; }
        }
        return d;
    }
    private Loop loop(float[] buf, int type, float f, float q, Synth.Node bus, Synth.Biquad extra) {
        Loop l = new Loop();
        Synth.Buf src = S.buf(buf, 1, rand() * 2, true, rand()); // random offsets decorrelate the loops
        l.f = S.filter(type, f, q);
        l.g = S.gain(0);
        src.to(l.f);
        if (extra != null) l.f.to(extra).to(l.g); else l.f.to(l.g);
        l.g.to(bus);
        return l;
    }
    private void set(Synth.Param p, float v, float tau) { p.target(v, S.time, tau); }
    private void set(Synth.Param p, float v) { set(p, v, 0.4f); }
    private Synth.Buf shot(float[] buf, double t, float dur, float rate) {
        double len = buf.length / (double) S.sr;
        Synth.Buf b = S.buf(buf, rate, rand() * Math.max(0, len - dur * rate - 0.1), false, 0);
        b.at(t).until(t + dur + 0.05);
        return b;
    }
    private Synth.Node panner(float v) { Synth.Pan p = S.pan(v); return p; }
    private static void env(Synth.Param g, double t, float atk, float peak, float end) { g.setAt(0.0001f, t); g.expTo(peak, t + atk); g.expTo(0.0001f, t + end); }

    // ================================================================ musical voices
    private void pluck(double t, float f, float v, Synth.Node bus) {
        Synth.Osc o1 = (Synth.Osc) S.osc(Synth.TRI, f).at(t).until(t + 1.8), o2 = (Synth.Osc) S.osc(Synth.SIN, f * 2.001f).at(t).until(t + 1.8);
        Synth.Biquad lp = S.filter(Synth.LP, 4200, 1);
        lp.freq.setAt(4200, t); lp.freq.expTo(700, t + 1.2);
        Synth.Gain g = S.gain(1); env(g.gain, t, 0.006f, v, 1.7f);
        o1.to(lp); o2.to(S.gain(0.3f)).to(lp);
        lp.to(g).to(bus != null ? bus : musicBus);
    }
    private void bell(double t, float f, float v, Synth.Node bus, float decay) {
        Synth.Gain g = S.gain(1); env(g.gain, t, 0.004f, v, decay);
        g.to(bus != null ? bus : musicBus);
        float[][] parts = {{1, 1}, {2.76f, 0.45f}, {5.4f, 0.22f}, {8.93f, 0.1f}};
        for (float[] p : parts) {
            if (f * p[0] > 16000) continue;
            S.osc(Synth.SIN, f * p[0]).at(t).until(t + decay + 0.1).to(S.gain(p[1])).to(g);
        }
    }
    private void soft(double t, float f, float v) {
        Synth.Gain g = S.gain(1); env(g.gain, t, 0.05f, v, 2.6f);
        S.osc(Synth.SIN, f).at(t).until(t + 2.7).to(g);
        S.osc(Synth.TRI, f, 4).at(t).until(t + 2.7).to(S.gain(0.35f)).to(g);
        g.to(musicBus);
    }
    private void pad(int[] ch, double t, float light) {
        for (int i = 0; i < pads.length; i++) {
            pads[i].gain.cancel(t); pads[i].gain.target(0, t, 1.4f);
            for (Synth.Osc o : padOsc[i]) o.until(t + 7);
        }
        pads = new Synth.Gain[ch.length]; padOsc = new Synth.Osc[ch.length][];
        for (int i = 0; i < ch.length; i++) {
            int n = ch[i];
            Synth.Gain g = S.gain(0); g.gain.target(0.018f, t, 1.2f);
            Synth.Biquad lp = S.filter(Synth.LP, 450 + light * 1000 + 700, 0.6f);
            int nn = n < 48 ? n + 12 : n; // lift bass notes an octave into what a phone speaker can play
            Synth.Osc a = S.osc(Synth.SAW, mtof(nn), -7), b = S.osc(Synth.SAW, mtof(nn), 7);
            a.at(t); b.at(t);
            a.to(lp); b.to(lp);
            lp.to(g).to(musicBus);
            pads[i] = g; padOsc[i] = new Synth.Osc[]{a, b};
        }
    }
    private Mood moodFor(float t) {
        if (t < 0.22f || t >= 0.8f) return NIGHT;
        if (t < 0.34f) return DAWN;
        if (t < 0.67f) return DAY;
        return DUSK;
    }
    private void playStep(double tt) {
        if (step % 32 == 0) {
            mood = moodFor(envT);
            chord = (chord + 1) % mood.chords.length;
            pad(mood.chords[chord], tt, light);
            int root = mood.chords[chord][0]; // soft bass root
            soft(tt, mtof(root < 40 ? root + 12 : root), 0.05f);
        }
        Mood M = mood;
        float dens = M.dens * (1 - w[Env.RAIN] * 0.35f) * (1 - w[Env.STORM] * 0.6f);
        if (step % 2 == 1) dens *= 0.5f;
        if (rand() < dens) {
            int idx;
            do { idx = randi(0, M.scale.length - 1); } while (idx == lastNote && rand() < 0.7f);
            lastNote = idx;
            int n = M.scale[idx] + (rand() < 0.25f ? 12 : 0) - (M == NIGHT ? 12 : 0);
            float v = rand(0.05f, 0.1f);
            if (w[Env.SNOW] > 0.4f) bell(tt, mtof(n + 12), v * 0.45f, null, 3);
            else if (M == NIGHT || w[Env.RAIN] > 0.5f) soft(tt, mtof(n), v * 0.9f);
            else pluck(tt, mtof(n), v, null);
            if (M != NIGHT && rand() < 0.08f) for (int i = 1; i < 4; i++) pluck(tt + i * 0.09, mtof(M.scale[(idx + i) % 5] + 12), v * 0.5f, null);
        }
        step++;
    }

    // ================================================================ per-frame ambience
    /** game thread: hand over the current world state */
    public void update(Env env, boolean playing, float vy) {
        System.arraycopy(env.w, 0, w, 0, 6);
        envT = env.t; light = env.pal.light; lightRaw = env.pal.lightRaw; gust = env.gust;
        this.playing = playing; this.vy = vy;
    }

    @Override public void tick(double now, double bdt) {
        if (master == null) return;
        // music scheduler (look-ahead, sample-accurate)
        double stepDur = 60 / 76.0 / 2;
        if (nextNote < now) nextNote = now + 0.05;
        while (nextNote < now + 0.25) { playStep(nextNote); nextNote += stepDur; }
        ctlAcc += bdt;
        if (ctlAcc < 1 / 60f) return; // ambience control rate: 60 Hz
        float dt = ctlAcc; ctlAcc = 0;
        t += dt;
        float day = lightRaw, night = 1 - day, g = gust;
        set(wind.g.gain, 0.035f + w[Env.WIND] * 0.3f + w[Env.STORM] * 0.08f + g * 0.16f + w[Env.SNOW] * 0.04f);
        set(wind.f.freq, 260 + w[Env.WIND] * 480 + g * 900 + sin(t * 0.3f) * 80, 0.6f);
        set(whistle.g.gain, clamp((w[Env.WIND] - 0.45f) * 2, 0, 1) * 0.028f * (0.3f + g));
        set(whistle.f.freq, 900 + g * 1500 + sin(t * 0.7f) * 200, 0.5f);
        set(rain.g.gain, w[Env.RAIN] * 0.2f);
        set(rainLow.g.gain, w[Env.RAIN] * 0.15f + w[Env.STORM] * 0.12f);
        set(crickets.gain, pow(clamp(night * 1.3f - 0.3f, 0, 1), 2) * (1 - w[Env.RAIN]) * (1 - w[Env.SNOW]) * (1 - w[Env.WIND] * 0.7f) * 0.014f);
        set(ambFilter.freq, 18000 - w[Env.SNOW] * 15000 - w[Env.FOG] * 6000, 1);
        boolean pl = playing;
        float fall = pl ? clamp((vy - 90) / 220, 0, 1) : 0;
        set(fallWind.g.gain, fall * 0.1f + (pl ? 0.015f : 0), 0.15f);
        set(fallWind.f.freq, 500 + fall * 900, 0.2f);
        set(musicBus.gain, 0.5f * (1 - w[Env.STORM] * 0.35f), 1);
        set(musicEn.gain, chMusic ? 1 : 0, 0.08f);
        set(scoreBus.gain, chScore ? 1 : 0, 0.03f);
        set(ambEn.gain, chAmbient ? 1 : 0, 0.08f);
        set(sfxBus.gain, chAmbient ? 0.9f : 0, 0.03f);
        set(trim.gain, volGain(volume), 0.03f);
        // critters
        if (day > 0.6f && w[Env.RAIN] < 0.2f && w[Env.SNOW] < 0.3f && w[Env.STORM] < 0.1f) {
            birdT -= dt * (1 - w[Env.WIND] * 0.6f);
            if (birdT <= 0) { chirp(); birdT = rand(1.2f, 5); }
        }
        if (night > 0.75f && w[Env.RAIN] < 0.2f) {
            owlT -= dt;
            if (owlT <= 0) { owl(); owlT = rand(14, 30); }
        }
        dropAcc += dt * w[Env.RAIN] * 28;
        while (dropAcc > 1) { dropAcc--; drop(); }
        if (w[Env.WIND] > 0.55f) {
            chimeT -= dt * g * 2;
            if (chimeT <= 0) { windChimes(); chimeT = rand(3, 8); }
        }
    }
    private void chirp() {
        double t = S.time + rand(0, 0.2f);
        Synth.Node pan = panner(rand(-0.8f, 0.8f)); pan.to(ambBus);
        int n = randi(2, 5); float base = rand(2600, 4200);
        for (int i = 0; i < n; i++) {
            double st = t + i * rand(0.07f, 0.14f);
            Synth.Osc o = S.osc(Synth.SIN, base);
            o.freq.setAt(base, st); o.freq.expTo(base * rand(1.2f, 1.6f), st + 0.03); o.freq.expTo(base * rand(0.7f, 0.9f), st + 0.07);
            Synth.Gain gg = S.gain(1); env(gg.gain, st, 0.01f, 0.03f, 0.08f);
            o.at(st).until(st + 0.1); o.to(gg).to(pan);
        }
    }
    private void owl() {
        double t = S.time;
        Synth.Node pan = panner(rand(-0.7f, 0.7f)); pan.to(ambBus);
        float[][] hoots = {{0, 0.35f}, {0.5f, 0.25f}, {0.8f, 0.6f}};
        for (float[] h : hoots) {
            double st = t + h[0]; float len = h[1];
            Synth.Osc o = S.osc(Synth.SIN, 390);
            o.freq.setAt(390, st); o.freq.linTo(350, st + len);
            Synth.Gain gg = S.gain(1); env(gg.gain, st, 0.06f, 0.03f, len);
            o.at(st).until(st + len + 0.05); o.to(gg).to(pan);
        }
    }
    private void drop() {
        double t = S.time + rand(0, 0.05f);
        float f = rand(1400, 4200);
        Synth.Osc o = S.osc(Synth.SIN, f);
        o.freq.setAt(f, t); o.freq.expTo(f * 0.6f, t + 0.03);
        Synth.Gain gg = S.gain(1); env(gg.gain, t, 0.002f, rand(0.006f, 0.02f), 0.04f);
        o.at(t).until(t + 0.05); o.to(gg).to(panner(rand(-1, 1))).to(ambBus);
    }
    private void windChimes() {
        double t = S.time;
        int n = randi(2, 5);
        for (int i = 0; i < n; i++) bell(t + i * rand(0.1f, 0.3f), mtof(pick(box(mood.scale)) + 12), 0.025f, ambBus, 2.5f);
    }
    private static Integer[] box(int[] a) { Integer[] o = new Integer[a.length]; for (int i = 0; i < a.length; i++) o[i] = a[i]; return o; }

    // ================================================================ events (any thread)
    public void thunder(float dist) { S.post(() -> doThunder(dist)); }
    public void flap(Hero.Move m) {
        final float dur = m.dur, spin = m.spin; final int tw = m.twists; final String snd = m.snd; final boolean chime = m.chime;
        S.post(() -> doFlap(dur, spin, tw, snd, chime));
    }
    public void score(int n) { S.post(() -> doScore(n)); }
    public void stumble(String type, boolean ground) { S.post(() -> doStumble(type, ground)); }
    public void hit() { S.post(this::doHit); }
    /** the Shadow lunges: a low, dark rush of air */
    public void lunge() { S.post(this::doLunge); }
    public void land() { S.post(this::doLand); }
    public void start() { S.post(this::doStart); }
    /** short chime straight to the output so the volume can be judged while setting it */
    public void preview() {
        S.post(() -> {
            if (master == null) return;
            double t = S.time + 0.03;
            for (int i = 0; i < 2; i++) bell(t + i * 0.09, mtof(mood.scale[(i * 2) % 5] + 12), 0.07f, master, 1.2f);
        });
    }
    public void setMuted(boolean m) { S.post(() -> { muted = m; if (master != null) set(master.gain, m ? 0 : vol, 0.05f); }); }

    private void doThunder(float dist) {
        if (master == null) return;
        double t0 = S.time + 0.12 + dist * 2.6;
        if (dist < 0.35f) { // crack
            Synth.Gain g = S.gain(1); env(g.gain, t0, 0.005f, 0.5f, 0.5f);
            shot(white, t0, 0.6f, 1).to(S.filter(Synth.HP, 1200, 1)).to(g).to(sfxBus);
        }
        Synth.Biquad lp = S.filter(Synth.LP, 170 + (1 - dist) * 380, 1);
        Synth.Gain g = S.gain(1);
        float peak = (1 - dist * 0.55f) * 0.95f;
        g.gain.setAt(0.0001f, t0); g.gain.expTo(peak, t0 + 0.08 + dist * 0.4);
        double tt = t0 + 0.35;
        for (int i = 0; i < 5; i++) { g.gain.target(peak * rand(0.3f, 0.9f), tt, 0.12f); tt += rand(0.25f, 0.6f); }
        g.gain.target(0.0001f, tt, 0.9f);
        shot(brown, t0, 3.8f, rand(0.6f, 0.95f)).to(lp).to(g).to(sfxBus);
    }
    private void doLunge() {
        if (master == null) return;
        double t = S.time;
        Synth.Biquad bp = S.filter(Synth.BP, 300, 1.2f);
        bp.freq.setAt(220, t); bp.freq.expTo(650, t + 0.22); bp.freq.expTo(180, t + 0.45);
        Synth.Gain g = S.gain(1); env(g.gain, t, 0.06f, 0.22f, 0.4f);
        shot(white, t, 0.5f, 1).to(bp).to(g).to(panner(-0.35f)).to(sfxBus);
        Synth.Osc o = S.osc(Synth.SIN, 90);
        o.freq.setAt(90, t); o.freq.expTo(48, t + 0.3);
        Synth.Gain og = S.gain(1); env(og.gain, t, 0.03f, 0.1f, 0.3f);
        o.at(t).until(t + 0.35); o.to(og).to(sfxBus);
    }
    private void doFlap(float mdur, float spin, int twists, String kind, boolean chime) {
        if (master == null) return;
        double t = S.time;
        float dur = clamp(mdur * 0.72f, 0.22f, 0.7f);
        Synth.Node pan = panner(rand(-0.25f, 0.25f)); pan.to(sfxBus);
        // airy whoosh
        boolean wing = kind.equals("wing"), twist = kind.equals("twist");
        Synth.Biquad bp = S.filter(Synth.BP, 1000, wing ? 0.9f : 1.6f);
        float f0 = wing ? 500 : twist ? 1800 : 700, f1 = wing ? 1500 : twist ? 600 : 2200;
        bp.freq.setAt(f0 * rand(0.85f, 1.15f), t); bp.freq.expTo(f1 * rand(0.85f, 1.15f), t + dur);
        Synth.Gain g = S.gain(1); env(g.gain, t, 0.025f, 0.42f, dur);
        shot(white, t, dur + 0.05f, 1).to(bp).to(g);
        // spins / twists pulse the whoosh ("whum-whum")
        float pulses = abs(spin) + twists;
        if (pulses > 0) {
            Synth.Gain am = S.gain(0.55f);
            S.osc(Synth.SIN, pulses / (mdur * 0.9f)).at(t).until(t + dur + 0.05).to(S.gain(0.45f)).to(am.gain);
            g.to(am).to(pan);
        } else g.to(pan);
        // body "whump" of the push
        Synth.Osc o = S.osc(Synth.SIN, 170);
        o.freq.setAt(170, t); o.freq.expTo(65, t + 0.12);
        Synth.Gain og = S.gain(1); env(og.gain, t, 0.01f, 0.18f, 0.16f);
        o.at(t).until(t + 0.18); o.to(og).to(sfxBus);
        // cloth flutter
        Synth.Gain fg = S.gain(1);
        fg.gain.setAt(0.0001f, t); fg.gain.expTo(0.05f, t + 0.02);
        for (int i = 1; i < 6; i++) fg.gain.setAt(i % 2 == 1 ? 0.015f : 0.05f, t + i * 0.035);
        fg.gain.expTo(0.0001f, t + 0.24);
        shot(pink, t, 0.25f, 1).to(S.filter(Synth.BP, 3200, 2)).to(fg).to(pan);
        // magical sparkle on fancier moves
        if (chime || rand() < 0.3f) {
            int st = randi(0, 2);
            for (int i = 0; i < 4; i++) bell(t + 0.05 + i * 0.055, mtof(mood.scale[(st + i) % 5] + 12), 0.022f, sfxBus, 0.9f);
        }
    }
    private void doScore(int n) {
        if (master == null) return;
        double t = S.time;
        Mood M = mood;
        float duck = t - lastStumble < 0.45 ? 0.35f : 1;
        bell(t, mtof(M.scale[n % 5] + 12), 0.07f * duck, scoreBus, 1.6f);
        bell(t + 0.08, mtof(M.scale[(n + 2) % 5] + 24), 0.05f * duck, scoreBus, 1.8f);
        if (n % 10 == 0 && n > 0) for (int i = 0; i < 5; i++) bell(t + 0.18 + i * 0.07, mtof(M.scale[i] + 24), 0.04f, scoreBus, 2);
    }
    /** brushing an obstacle: impact, a tiny "oof", gritty scrape and a wobbly "whoa" whoosh */
    private void doStumble(String type, boolean ground) {
        if (master == null) return;
        double t = S.time;
        lastStumble = t;
        Synth.Node pan = panner(rand(-0.3f, 0.3f)); pan.to(sfxBus);
        // impact: body thud + sharp crack
        float tf = ground ? rand(110, 150) : rand(150, 210);
        Synth.Osc th = S.osc(Synth.SIN, tf);
        th.freq.setAt(tf, t); th.freq.expTo(tf * 0.35f, t + 0.16);
        Synth.Gain thg = S.gain(1); env(thg.gain, t, 0.004f, 0.65f, 0.22f);
        th.at(t).until(t + 0.25); th.to(thg).to(sfxBus);
        Synth.Gain ckg = S.gain(1); env(ckg.gain, t, 0.002f, 0.5f, 0.06f);
        shot(white, t, 0.08f, 1).to(S.filter(Synth.HP, ground ? 900 : 2200, 1)).to(ckg).to(pan);
        // voiced "oof!" (two formants on a buzzy source)
        float p0 = rand(260, 380);
        Synth.Osc v = S.osc(Synth.SAW, p0);
        v.freq.setAt(p0, t + 0.02); v.freq.expTo(p0 * rand(0.55f, 0.75f), t + 0.2);
        Synth.Gain vg = S.gain(1); env(vg.gain, t + 0.02, 0.02f, 0.18f, 0.2f);
        v.at(t + 0.02).until(t + 0.25); v.to(vg);
        vg.to(S.filter(Synth.BP, rand(600, 800), 6)).to(pan);
        vg.to(S.filter(Synth.BP, rand(1100, 1400), 8)).to(S.gain(0.6f)).to(pan);
        // scrape
        Synth.Biquad bp = S.filter(Synth.BP, 1000, rand(2, 5));
        bp.freq.setAt(ground ? rand(300, 600) : rand(1400, 2600), t); bp.freq.expTo(ground ? 200 : rand(600, 1000), t + 0.2);
        Synth.Gain g = S.gain(1);
        g.gain.setAt(0.0001f, t); g.gain.expTo(ground ? 0.45f : 0.4f, t + 0.008);
        for (int i = 1; i < 6; i++) g.gain.setAt(rand(0.05f, 0.2f), t + i * rand(0.02f, 0.04f)); // grit
        g.gain.expTo(0.0001f, t + 0.26);
        shot(ground ? brown : white, t, 0.3f, 1).to(bp).to(g).to(pan);
        // pebbles / chips
        int nc = randi(2, 5);
        for (int i = 0; i < nc; i++) {
            double st = t + rand(0.03f, 0.3f); float f = ground ? rand(300, 700) : rand(1800, 4200);
            Synth.Osc o = S.osc(Synth.SIN, f);
            o.freq.setAt(f, st); o.freq.expTo(f * 0.7f, st + 0.04);
            Synth.Gain og = S.gain(1); env(og.gain, st, 0.002f, 0.06f, 0.06f);
            o.at(st).until(st + 0.08); o.to(og).to(pan);
        }
        // wobbling "whoa" air
        Synth.Biquad wbp = S.filter(Synth.BP, 700, 3);
        float f0 = rand(500, 900);
        wbp.freq.setAt(f0, t);
        for (int i = 1; i < 7; i++) wbp.freq.linTo(f0 * (i % 2 == 1 ? rand(1.4f, 2) : rand(0.6f, 0.9f)), t + i * 0.09);
        Synth.Gain wg = S.gain(1); env(wg.gain, t, 0.05f, 0.14f, 0.65f);
        shot(pink, t, 0.7f, 1).to(wbp).to(wg).to(pan);
        if ("dazed".equals(type) || rand() < 0.25f) // little cartoon "tweet" of dizziness
            for (int i = 0; i < 3; i++) bell(t + 0.12 + i * 0.09, mtof(mood.scale[(4 - i) % 5] + 24), 0.02f, sfxBus, 0.5f);
    }
    private void doHit() {
        if (master == null) return;
        double t = S.time;
        Synth.Osc o = S.osc(Synth.SIN, 150);
        o.freq.setAt(150, t); o.freq.expTo(32, t + 0.45);
        Synth.Gain og = S.gain(1); env(og.gain, t, 0.01f, 0.8f, 0.55f);
        o.at(t).until(t + 0.6); o.to(og).to(sfxBus);
        Synth.Biquad lp = S.filter(Synth.LP, 2400, 1);
        lp.freq.setAt(2400, t); lp.freq.expTo(300, t + 0.3);
        Synth.Gain g = S.gain(1); env(g.gain, t, 0.005f, 0.55f, 0.35f);
        shot(white, t, 0.4f, 1).to(lp).to(g).to(sfxBus);
        for (int i = 0; i < 7; i++) bell(t + rand(0, 0.25f), rand(2500, 6000), 0.025f, sfxBus, 0.7f); // crystalline shatter
        // muffle the music, then let it breathe back
        musicFilter.freq.cancel(t);
        musicFilter.freq.target(320, t, 0.04f);
        musicFilter.freq.target(9000, t + 1.6, 0.9f);
    }
    private void doLand() {
        if (master == null) return;
        double t = S.time;
        Synth.Gain g = S.gain(1); env(g.gain, t, 0.01f, 0.6f, 0.25f);
        shot(brown, t, 0.3f, 1).to(S.filter(Synth.LP, 500, 1)).to(g).to(sfxBus);
    }
    private void doStart() {
        if (master == null) return;
        double t = S.time;
        Synth.Biquad bp = S.filter(Synth.BP, 300, 1);
        bp.freq.setAt(300, t); bp.freq.expTo(2500, t + 0.6);
        Synth.Gain g = S.gain(1); env(g.gain, t, 0.3f, 0.25f, 0.75f);
        shot(pink, t, 0.8f, 1).to(bp).to(g).to(sfxBus);
        for (int i = 0; i < 3; i++) bell(t + 0.1 + i * 0.08, mtof(mood.scale[i * 2 % 5] + 12), 0.04f, sfxBus, 1.5f);
    }
}
