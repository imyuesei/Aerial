package com.aerial.game.core;

import java.util.ArrayList;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Tiny real-time synthesis graph, modelled on the parts of Web Audio the game uses: oscillators,
 * looping/one-shot noise buffers, biquads, gains with sample-accurate automation, stereo panning,
 * an algorithmic reverb and compressors. Everything runs on the audio thread: other threads only
 * post Runnables with {@link #post}. Short-lived voices remove themselves when they finish.
 */
public final class Synth {
    public static final int MAXB = 256;
    public final int sr;
    public final double dt;
    /** engine time in seconds of the first sample of the block being rendered */
    public double time;
    long block;
    private final ConcurrentLinkedQueue<Runnable> queue = new ConcurrentLinkedQueue<>();
    /** nodes created while this is set never get garbage-collected (buses, ambience loops) */
    boolean persistent;
    Node out;
    /** called once per block on the audio thread before rendering */
    public interface Ticker { void tick(double now, double dt); }
    Ticker ticker;

    public Synth(int sr) { this.sr = sr; this.dt = 1.0 / sr; }

    public void post(Runnable r) { queue.add(r); }

    /** renders interleaved stereo float samples */
    public void render(float[] dst, int frames) {
        int off = 0;
        while (frames > 0) {
            int n = Math.min(MAXB, frames);
            Runnable r;
            while ((r = queue.poll()) != null) r.run();
            if (ticker != null) ticker.tick(time, n * dt);
            if (out != null) {
                cur = n;
                out.pull(this);
                float[] L = out.L, R = out.mono ? out.L : out.R;
                for (int i = 0; i < n; i++) {
                    float l = L[i], rr = R[i];
                    dst[off++] = soft(l);
                    dst[off++] = soft(rr);
                }
            } else for (int i = 0; i < n * 2; i++) dst[off++] = 0;
            time += n * dt;
            block++;
            frames -= n;
        }
    }
    int cur; // frames in the current block
    /** transparent below 0.85, then a smooth knee that never reaches full scale */
    private static float soft(float x) {
        float a = Math.abs(x);
        if (a <= 0.85f) return x;
        float y = 0.85f + 0.14f * (float) Math.tanh((a - 0.85f) / 0.14f);
        return x < 0 ? -y : y;
    }

    // ================================================================ automation
    public final class Param {
        public float value;
        private final ArrayList<double[]> ev = new ArrayList<>(4); // {type, time, value, tau}
        private double prevT; private float prevV;
        private boolean tgt; private float tgtV, tgtK;
        private ArrayList<Node> mods;
        final float[] buf = new float[MAXB];
        boolean constant = true;
        static final int SET = 0, LIN = 1, EXP = 2, TGT = 3;

        Param(float v) { value = v; prevV = v; }
        /** immediate value (like assigning AudioParam.value with nothing scheduled) */
        public void set(float v) { value = v; prevV = v; prevT = time; tgt = false; ev.clear(); }
        private void add(int type, double t, float v, double tau) {
            int i = ev.size();
            while (i > 0 && ev.get(i - 1)[1] > t) i--;
            ev.add(i, new double[]{type, t, v, tau});
        }
        public void setAt(float v, double t) { add(SET, t, v, 0); }
        public void linTo(float v, double t) { add(LIN, t, v, 0); }
        public void expTo(float v, double t) { add(EXP, t, v, 0); }
        public void target(float v, double t, double tau) { add(TGT, t, v, tau); }
        public void cancel(double t) {
            for (int i = ev.size() - 1; i >= 0; i--) if (ev.get(i)[1] >= t) ev.remove(i);
            prevT = time; prevV = value; tgt = false;
        }
        void mod(Node n) { if (mods == null) mods = new ArrayList<>(1); mods.add(n); }

        void process(int n) {
            if (ev.isEmpty() && !tgt) {
                constant = true;
                float v = value;
                for (int i = 0; i < n; i++) buf[i] = v;
            } else {
                constant = false;
                double t = time;
                for (int i = 0; i < n; i++, t += dt) buf[i] = step(t);
            }
            if (mods != null) {
                for (int m = mods.size() - 1; m >= 0; m--) {
                    Node src = mods.get(m);
                    src.pull(Synth.this);
                    float[] s = src.L;
                    for (int i = 0; i < n; i++) buf[i] += s[i];
                    if (src.done) mods.remove(m);
                }
                constant = false;
            }
        }
        private float step(double t) {
            while (!ev.isEmpty()) {
                double[] e = ev.get(0);
                int type = (int) e[0];
                if (type == LIN || type == EXP) {
                    if (t >= e[1]) { value = (float) e[2]; prevT = e[1]; prevV = value; tgt = false; ev.remove(0); continue; }
                    double span = e[1] - prevT, f = span <= 0 ? 1 : (t - prevT) / span;
                    float v1 = (float) e[2];
                    if (type == EXP && prevV * v1 > 0) value = (float) (prevV * Math.pow(v1 / prevV, f));
                    else value = (float) (prevV + (v1 - prevV) * f);
                    return value;
                }
                if (t < e[1]) break;
                if (type == SET) { value = (float) e[2]; tgt = false; }
                else { tgt = true; tgtV = (float) e[2]; tgtK = (float) (1 - Math.exp(-dt / Math.max(1e-5, e[3]))); }
                prevT = e[1]; prevV = value;
                ev.remove(0);
            }
            if (tgt) {
                value += (tgtV - value) * tgtK;
                if (Math.abs(tgtV - value) < 1e-7f && ev.isEmpty()) { value = tgtV; tgt = false; }
            }
            prevT = t; prevV = value;
            return value;
        }
    }

    // ================================================================ nodes
    public abstract class Node {
        final float[] L = new float[MAXB], R = new float[MAXB];
        final ArrayList<Node> in = new ArrayList<>(2);
        long stamp = -1;
        final boolean keep = persistent;
        boolean done, mono = true;

        public Node to(Node dst) { dst.in.add(this); return dst; }
        public void to(Param p) { p.mod(this); }
        final void pull(Synth s) { if (stamp == block) return; stamp = block; render(cur); }
        abstract void render(int n);

        /** sums inputs into L/R, dropping finished ones; marks this node done when nothing feeds it */
        boolean gather(int n) {
            boolean m = true;
            int cnt = 0;
            for (int k = in.size() - 1; k >= 0; k--) {
                Node s = in.get(k);
                s.pull(Synth.this);
                if (cnt == 0) {
                    System.arraycopy(s.L, 0, L, 0, n);
                    System.arraycopy(s.mono ? s.L : s.R, 0, R, 0, n);
                } else {
                    float[] sl = s.L, srr = s.mono ? s.L : s.R;
                    for (int i = 0; i < n; i++) { L[i] += sl[i]; R[i] += srr[i]; }
                }
                m &= s.mono;
                cnt++;
                if (s.done) in.remove(k);
            }
            if (cnt == 0) { for (int i = 0; i < n; i++) { L[i] = 0; R[i] = 0; } }
            mono = m;
            if (in.isEmpty() && !keep) done = true;
            return cnt > 0;
        }
    }

    /** timed source base: silent before start, finished after stop */
    abstract class Source extends Node {
        double start = 0, stop = Double.MAX_VALUE;
        public Source at(double t) { start = t; return this; }
        public Source until(double t) { stop = t; return this; }
        void render(int n) {
            double t = time;
            int i0 = 0, i1 = n;
            if (t + n * dt <= start) { zero(n); return; }
            if (t < start) i0 = (int) Math.ceil((start - t) * sr);
            if (t + n * dt > stop) i1 = Math.max(0, (int) Math.ceil((stop - t) * sr));
            for (int i = 0; i < Math.min(i0, n); i++) L[i] = 0;
            for (int i = Math.max(i1, i0); i < n; i++) L[i] = 0;
            if (i1 > i0) gen(i0, i1, n);
            if (t + n * dt >= stop && !keep) done = true;
        }
        void zero(int n) { for (int i = 0; i < n; i++) L[i] = 0; }
        abstract void gen(int i0, int i1, int n);
    }

    private static final int TAB = 4096;
    private static final float[] SINE = new float[TAB + 1];
    static { for (int i = 0; i <= TAB; i++) SINE[i] = (float) Math.sin(i * 2 * Math.PI / TAB); }
    public static final int SIN = 0, TRI = 1, SAW = 2, SQR = 3;

    public final class Osc extends Source {
        public final Param freq;
        final int type; final float detune;
        double ph;
        Osc(int type, float f, float detuneCents) { this.type = type; freq = new Param(f); detune = (float) Math.pow(2, detuneCents / 1200.0); }
        void gen(int i0, int i1, int n) {
            freq.process(n);
            float[] fb = freq.buf;
            for (int i = i0; i < i1; i++) {
                double inc = fb[i] * detune * dt;
                double p = ph;
                float v;
                switch (type) {
                    case SIN: { double x = p * TAB; int k = (int) x; float fr = (float) (x - k); v = SINE[k] + (SINE[k + 1] - SINE[k]) * fr; break; }
                    case TRI: v = (float) (p < 0.5 ? 4 * p - 1 : 3 - 4 * p); break;
                    case SAW: v = (float) (2 * p - 1 - blep(p, inc)); break;
                    default: { v = (float) ((p < 0.5 ? 1 : -1) + blep(p, inc) - blep((p + 0.5) % 1.0, inc)); break; }
                }
                L[i] = v;
                ph = p + inc;
                if (ph >= 1) ph -= Math.floor(ph);
            }
        }
    }
    private static double blep(double t, double d) {
        if (d <= 0) return 0;
        if (t < d) { t /= d; return t + t - t * t - 1; }
        if (t > 1 - d) { t = (t - 1) / d; return t * t + t + t + 1; }
        return 0;
    }

    public final class Buf extends Source {
        final float[] data; final float rate; final boolean loop; final int loopStart;
        double pos;
        Buf(float[] data, float rate, double offsetSec, boolean loop, double loopStartSec) {
            this.data = data; this.rate = rate; this.loop = loop;
            pos = Math.max(0, offsetSec * sr); loopStart = (int) Math.min(data.length - 2, loopStartSec * sr);
            if (pos >= data.length) pos = 0;
        }
        void gen(int i0, int i1, int n) {
            int len = data.length;
            for (int i = i0; i < i1; i++) {
                int k = (int) pos;
                if (k >= len - 1) {
                    if (loop) { pos = loopStart + (pos - (len - 1)); k = (int) pos; }
                    else { L[i] = 0; continue; }
                }
                float fr = (float) (pos - k);
                L[i] = data[k] + (data[k + 1] - data[k]) * fr;
                pos += rate;
            }
        }
    }

    public final class Gain extends Node {
        public final Param gain;
        Gain(float g) { gain = new Param(g); }
        void render(int n) {
            gather(n);
            gain.process(n);
            float[] g = gain.buf;
            if (gain.constant) {
                float v = g[0];
                if (v != 1) { for (int i = 0; i < n; i++) L[i] *= v; if (!mono) for (int i = 0; i < n; i++) R[i] *= v; }
            } else {
                for (int i = 0; i < n; i++) L[i] *= g[i];
                if (!mono) for (int i = 0; i < n; i++) R[i] *= g[i];
            }
        }
    }

    public static final int LP = 0, HP = 1, BP = 2, PEAK = 3;
    public final class Biquad extends Node {
        public final Param freq, q, gainDb;
        final int type;
        private float b0, b1, b2, a1, a2, lf = -1, lq = -1, lg = -1e9f;
        private float x1, x2, y1, y2, xr1, xr2, yr1, yr2;
        Biquad(int type, float f, float Q) { this.type = type; freq = new Param(f); q = new Param(Q); gainDb = new Param(0); }
        private void coef(float f, float Q, float g) {
            lf = f; lq = Q; lg = g;
            double w0 = 2 * Math.PI * Math.max(10, Math.min(f, sr * 0.49)) / sr, cs = Math.cos(w0), sn = Math.sin(w0);
            double B0, B1, B2, A0, A1, A2;
            switch (type) {
                case LP: case HP: { // Web Audio: Q of low/high-pass is a resonance in dB
                    double alpha = sn / (2 * Math.pow(10, Q / 20.0));
                    if (type == LP) { B0 = (1 - cs) / 2; B1 = 1 - cs; B2 = B0; }
                    else { B0 = (1 + cs) / 2; B1 = -(1 + cs); B2 = B0; }
                    A0 = 1 + alpha; A1 = -2 * cs; A2 = 1 - alpha; break;
                }
                case BP: {
                    double alpha = sn / (2 * Math.max(1e-4, Q));
                    B0 = alpha; B1 = 0; B2 = -alpha; A0 = 1 + alpha; A1 = -2 * cs; A2 = 1 - alpha; break;
                }
                default: {
                    double A = Math.pow(10, g / 40.0), alpha = sn / (2 * Math.max(1e-4, Q));
                    B0 = 1 + alpha * A; B1 = -2 * cs; B2 = 1 - alpha * A; A0 = 1 + alpha / A; A1 = -2 * cs; A2 = 1 - alpha / A;
                }
            }
            b0 = (float) (B0 / A0); b1 = (float) (B1 / A0); b2 = (float) (B2 / A0); a1 = (float) (A1 / A0); a2 = (float) (A2 / A0);
        }
        void render(int n) {
            gather(n);
            freq.process(n); q.process(n); gainDb.process(n);
            float[] fb = freq.buf, qb = q.buf, gb = gainDb.buf;
            for (int i = 0; i < n; i++) {
                if ((i & 7) == 0) {
                    float f = fb[i], Q = qb[i], g = gb[i];
                    if (Math.abs(f - lf) > lf * 0.002f || Q != lq || g != lg) coef(f, Q, g);
                }
                float x = L[i], y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
                x2 = x1; x1 = x; y2 = y1; y1 = y; L[i] = y;
                if (!mono) {
                    float xr = R[i], yr = b0 * xr + b1 * xr1 + b2 * xr2 - a1 * yr1 - a2 * yr2;
                    xr2 = xr1; xr1 = xr; yr2 = yr1; yr1 = yr; R[i] = yr;
                }
            }
            if (Math.abs(y1) < 1e-20f) y1 = 0; if (Math.abs(y2) < 1e-20f) y2 = 0; // denormals
            if (Math.abs(yr1) < 1e-20f) yr1 = 0; if (Math.abs(yr2) < 1e-20f) yr2 = 0;
        }
    }

    /** equal-power panner for mono input */
    public final class Pan extends Node {
        final float gl, gr;
        Pan(float pan) { double x = (Math.max(-1, Math.min(1, pan)) + 1) / 2; gl = (float) Math.cos(x * Math.PI / 2); gr = (float) Math.sin(x * Math.PI / 2); }
        void render(int n) {
            gather(n);
            if (mono) for (int i = 0; i < n; i++) { float v = L[i]; L[i] = v * gl; R[i] = v * gr; }
            else for (int i = 0; i < n; i++) { L[i] *= gl; R[i] *= gr; }
            mono = false;
        }
    }

    /** Freeverb-style stereo reverb (stands in for a long noise-impulse convolution) */
    public final class Reverb extends Node {
        private final float[][] comb = new float[16][], ap = new float[8][];
        private final int[] ci = new int[16], ai = new int[8];
        private final float[] cf = new float[16];
        private final float fb, damp, gain;
        Reverb(float room, float damp, float gain) {
            int[] ct = {1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617}, at = {556, 441, 341, 225};
            double k = sr / 44100.0;
            for (int c = 0; c < 2; c++) {
                for (int i = 0; i < 8; i++) comb[c * 8 + i] = new float[(int) ((ct[i] + c * 23) * k)];
                for (int i = 0; i < 4; i++) ap[c * 4 + i] = new float[(int) ((at[i] + c * 23) * k)];
            }
            fb = 0.28f * room + 0.7f; this.damp = damp; this.gain = gain;
        }
        void render(int n) {
            gather(n);
            float[] Rin = mono ? L : R;
            for (int i = 0; i < n; i++) {
                float x = (L[i] + Rin[i]) * 0.015f;
                float ol = 0, or = 0;
                for (int c = 0; c < 2; c++) {
                    float acc = 0;
                    for (int j = 0; j < 8; j++) {
                        int idx = c * 8 + j;
                        float[] b = comb[idx];
                        int p = ci[idx];
                        float o = b[p];
                        cf[idx] = o * (1 - damp) + cf[idx] * damp;
                        b[p] = x + cf[idx] * fb;
                        ci[idx] = p + 1 == b.length ? 0 : p + 1;
                        acc += o;
                    }
                    for (int j = 0; j < 4; j++) {
                        int idx = c * 4 + j;
                        float[] b = ap[idx];
                        int p = ai[idx];
                        float bo = b[p];
                        b[p] = acc + bo * 0.5f;
                        acc = bo - acc;
                        ai[idx] = p + 1 == b.length ? 0 : p + 1;
                    }
                    if (c == 0) ol = acc; else or = acc;
                }
                L[i] = ol * gain; R[i] = or * gain;
            }
            for (int j = 0; j < 16; j++) if (Math.abs(cf[j]) < 1e-20f) cf[j] = 0;
            mono = false;
        }
    }

    /** Web-Audio-like dynamics compressor (soft knee, automatic makeup gain) */
    public final class Comp extends Node {
        final float thr, knee, ratio, att, rel, makeupDb;
        float env = 0;
        Comp(float thr, float knee, float ratio, float attack, float release, boolean autoMakeup) {
            this.thr = thr; this.knee = knee; this.ratio = ratio;
            att = (float) Math.exp(-1.0 / (attack * sr)); rel = (float) Math.exp(-1.0 / (release * sr));
            makeupDb = autoMakeup ? -0.6f * curve(0) : 0;
        }
        /** gain change in dB for an input level in dB */
        float curve(float x) {
            float d = x - thr;
            if (2 * d < -knee) return 0;
            if (knee > 0 && 2 * Math.abs(d) <= knee) { float a = d + knee / 2; return (1 / ratio - 1) * a * a / (2 * knee); }
            return thr + d / ratio - x;
        }
        void render(int n) {
            gather(n);
            float[] Rr = mono ? L : R;
            for (int i = 0; i < n; i++) {
                float a = Math.max(Math.abs(L[i]), Math.abs(Rr[i]));
                float gr = a < 1e-6f ? 0 : curve((float) (20 * Math.log10(a)));
                env = gr < env ? att * env + (1 - att) * gr : rel * env + (1 - rel) * gr;
                float g = (float) Math.pow(10, (env + makeupDb) / 20);
                L[i] *= g;
                if (!mono) R[i] *= g;
            }
        }
    }

    // ---------------------------------------------------------------- factories
    public Osc osc(int type, float f) { return new Osc(type, f, 0); }
    public Osc osc(int type, float f, float detune) { return new Osc(type, f, detune); }
    public Gain gain(float g) { return new Gain(g); }
    public Biquad filter(int type, float f, float q) { return new Biquad(type, f, q); }
    public Biquad peak(float f, float q, float db) { Biquad b = new Biquad(PEAK, f, q); b.gainDb.set(db); return b; }
    public Pan pan(float p) { return new Pan(p); }
    public Buf buf(float[] d, float rate, double offset, boolean loop, double loopStart) { return new Buf(d, rate, offset, loop, loopStart); }
    public Reverb reverb(float room, float damp, float gain) { return new Reverb(room, damp, gain); }
    public Comp comp(float thr, float knee, float ratio, float attack, float release, boolean autoMakeup) { return new Comp(thr, knee, ratio, attack, release, autoMakeup); }
}
