package com.aerial.game.core;

import java.util.ArrayList;
import java.util.HashMap;

import static com.aerial.game.core.U.*;

/**
 * The hero: a small luminous pixel spirit with a flowing scarf. Procedural skeleton with endlessly
 * varied acrobatics. Purely cosmetic: the physics body is a fixed circle handled in {@link Game}.
 */
public final class Hero {
    // ---------------------------------------------------------------- poses
    static final int TB = 0, HD = 1, ANS = 2, ANE = 3, AFS = 4, AFE = 5, LNH = 6, LNK = 7, LFH = 8, LFK = 9, SX = 10, SY = 11, EAR = 12;
    static final int NK = 13, NJ = 10; // pose keys, joints (first 10 keys)

    static float[] mk(float... kv) { // pairs (index, value) over the default pose
        float[] p = {0.1f, -0.05f, 0.35f, 0.5f, -0.25f, 0.6f, 0.2f, 0.4f, -0.15f, 0.6f, 1, 1, 0};
        for (int i = 0; i < kv.length; i += 2) p[(int) kv[i]] = kv[i + 1];
        return p;
    }
    static float[] mixPose(float[] a, float[] b, float t, float[] out) {
        for (int i = 0; i < NK; i++) out[i] = a[i] + (b[i] - a[i]) * t;
        return out;
    }
    static float[] mirror(float[] p) {
        float t;
        t = p[ANS]; p[ANS] = p[AFS]; p[AFS] = t; t = p[ANE]; p[ANE] = p[AFE]; p[AFE] = t;
        t = p[LNH]; p[LNH] = p[LFH]; p[LFH] = t; t = p[LNK]; p[LNK] = p[LFK]; p[LFK] = t;
        return p;
    }
    static float[] jitter(float[] p, float a) {
        float[] o = p.clone();
        for (int k = 0; k < NJ; k++) o[k] += rand(-a, a) * (k == TB || k == HD ? 0.5f : 1);
        o[LNK] = Math.max(-0.1f, o[LNK]); o[LFK] = Math.max(-0.1f, o[LFK]); o[ANE] = Math.max(-0.3f, o[ANE]); o[AFE] = Math.max(-0.3f, o[AFE]);
        return o;
    }
    static float[] variant(String name, float amt, Boolean mir) {
        float[] p = jitter(PO.get(name), amt);
        return (mir == null ? chance(0.4f) : mir) ? mirror(p) : p;
    }
    static float[] randJit(float a) { float[] j = new float[NJ]; for (int k = 0; k < NJ; k++) j[k] = rand(-a, a); return j; }

    // angles: shoulder from "hanging down", + swings forward; elbow bends forward;
    // hip from "hanging down", + kicks forward; knee bends backward. tb = torso lean (+ forward).
    static final HashMap<String, float[]> PO = new HashMap<>();
    static {
        PO.put("neutral", mk());
        PO.put("float", mk(TB, 0.05f, HD, -0.1f, ANS, 0.9f, ANE, 0.6f, AFS, -0.7f, AFE, 0.5f, LNH, 0.25f, LNK, 0.6f, LFH, -0.2f, LFK, 0.8f));
        PO.put("glide", mk(TB, 0.25f, HD, -0.2f, ANS, -0.9f, ANE, 0.25f, AFS, -1.15f, AFE, 0.3f, LNH, -0.25f, LNK, 0.5f, LFH, -0.05f, LFK, 0.9f, EAR, 0.4f));
        PO.put("crouch", mk(TB, 0.4f, HD, 0.25f, ANS, -0.9f, ANE, 0.7f, AFS, -1.1f, AFE, 0.6f, LNH, 1.4f, LNK, 2.1f, LFH, 1.1f, LFK, 2.0f, SY, 0.9f));
        PO.put("tuck", mk(TB, 0.6f, HD, 0.5f, ANS, 1.3f, ANE, 2.0f, AFS, 1.1f, AFE, 2.1f, LNH, 2.3f, LNK, 2.6f, LFH, 2.1f, LFK, 2.6f, SY, 0.95f, EAR, -0.3f));
        PO.put("stretch", mk(TB, 0, HD, -0.15f, ANS, 2.95f, ANE, 0.05f, AFS, 2.75f, AFE, 0.1f, LNH, -0.1f, LNK, 0.05f, LFH, -0.22f, LFK, 0.15f, SY, 1.07f, EAR, 0.6f));
        PO.put("arch", mk(TB, -0.45f, HD, -0.6f, ANS, -2.6f, ANE, 0.25f, AFS, -2.35f, AFE, 0.3f, LNH, -0.6f, LNK, 1.0f, LFH, -0.35f, LFK, 1.3f, EAR, 0.7f));
        PO.put("star", mk(TB, 0, HD, -0.1f, ANS, 2.2f, ANE, 0.1f, AFS, -2.2f, AFE, 0.1f, LNH, 0.75f, LNK, 0.1f, LFH, -0.75f, LFK, 0.1f, EAR, 0.5f));
        PO.put("pike", mk(TB, 1.0f, HD, 0.35f, ANS, 2.4f, ANE, 0.1f, AFS, 2.3f, AFE, 0.15f, LNH, 2.6f, LNK, 0.02f, LFH, 2.5f, LFK, 0.06f));
        PO.put("split", mk(TB, 0.1f, HD, -0.25f, ANS, 2.6f, ANE, 0.2f, AFS, -1.0f, AFE, 0.3f, LNH, 1.55f, LNK, 0, LFH, -1.4f, LFK, 0.05f, EAR, 0.5f));
        PO.put("wingUp", mk(TB, 0.05f, HD, -0.25f, ANS, 3.0f, ANE, 0.35f, AFS, 2.75f, AFE, 0.45f, LNH, 0.1f, LNK, 0.7f, LFH, -0.2f, LFK, 0.9f));
        PO.put("wingDown", mk(TB, 0.2f, HD, 0.0f, ANS, -0.75f, ANE, 0.2f, AFS, -0.95f, AFE, 0.25f, LNH, -0.3f, LNK, 0.4f, LFH, -0.45f, LFK, 0.6f, SY, 1.04f, EAR, 0.6f));
        PO.put("kick", mk(TB, -0.1f, HD, -0.1f, ANS, -1.2f, ANE, 0.3f, AFS, 1.8f, AFE, 0.4f, LNH, 1.9f, LNK, 0, LFH, -0.4f, LFK, 1.4f));
        PO.put("dive", mk(TB, 0, HD, -0.1f, ANS, 3.0f, ANE, 0.05f, AFS, 2.85f, AFE, 0.05f, LNH, -0.1f, LNK, 0.1f, LFH, 0.08f, LFK, 0.15f, EAR, 0.8f));
        PO.put("skydive", mk(TB, -0.3f, HD, -0.6f, ANS, -1.5f, ANE, -0.3f, AFS, -1.3f, AFE, -0.3f, LNH, -0.5f, LNK, 1.6f, LFH, -0.3f, LFK, 1.5f, EAR, 0.6f));
        PO.put("pencil", mk(TB, 0, HD, 0, ANS, 0.05f, ANE, 0.05f, AFS, -0.05f, AFE, 0.05f, LNH, 0.02f, LNK, 0.02f, LFH, -0.02f, LFK, 0.04f, SY, 1.04f));
        PO.put("relax", mk(TB, 0.15f, HD, 0.25f, ANS, -2.7f, ANE, 2.0f, AFS, -2.5f, AFE, 2.1f, LNH, 0.9f, LNK, 1.2f, LFH, 0.3f, LFK, 0.9f));
        PO.put("stag", mk(TB, 0.05f, HD, -0.3f, ANS, 2.8f, ANE, 0.2f, AFS, -0.8f, AFE, 0.3f, LNH, 1.4f, LNK, 1.6f, LFH, -1.2f, LFK, 0.2f, EAR, 0.5f));
        PO.put("ring", mk(TB, -0.35f, HD, -0.55f, ANS, 2.9f, ANE, 0.3f, AFS, -2.8f, AFE, 1.5f, LNH, 0.3f, LNK, 0.4f, LFH, -0.9f, LFK, 2.4f, EAR, 0.7f));
        PO.put("scale", mk(TB, 0.6f, HD, -0.45f, ANS, 1.6f, ANE, 0.1f, AFS, -1.3f, AFE, 0.2f, LNH, 0.1f, LNK, 0.05f, LFH, -1.6f, LFK, 0.05f, EAR, 0.4f));
        PO.put("sit", mk(TB, -0.1f, HD, 0.0f, ANS, 0.6f, ANE, 0.8f, AFS, 0.3f, AFE, 0.9f, LNH, 1.6f, LNK, 1.6f, LFH, 1.5f, LFK, 1.7f));
        PO.put("cheer", mk(TB, -0.05f, HD, -0.4f, ANS, 3.0f, ANE, 0.2f, AFS, 2.6f, AFE, 0.3f, LNH, 0.9f, LNK, 1.9f, LFH, 0.3f, LFK, 1.4f, EAR, 0.6f));
        PO.put("reach", mk(TB, 0.0f, HD, -0.3f, ANS, 3.05f, ANE, 0.0f, AFS, -0.3f, AFE, 0.2f, LNH, -0.2f, LNK, 0.3f, LFH, 0.5f, LFK, 1.5f));
        PO.put("frog", mk(TB, 0.3f, HD, -0.1f, ANS, 1.0f, ANE, 1.8f, AFS, 0.8f, AFE, 1.9f, LNH, 1.2f, LNK, 2.4f, LFH, 1.0f, LFK, 2.4f));
        PO.put("swimA", mk(TB, 0.3f, HD, -0.2f, ANS, 2.6f, ANE, 0.1f, AFS, -0.7f, AFE, 0.2f, LNH, 0.2f, LNK, 0.4f, LFH, -0.3f, LFK, 0.8f));
        PO.put("swimB", mk(TB, 0.3f, HD, -0.2f, ANS, -0.7f, ANE, 0.2f, AFS, 2.6f, AFE, 0.1f, LNH, -0.3f, LNK, 0.8f, LFH, 0.2f, LFK, 0.4f));
        PO.put("hug", mk(TB, 0.25f, HD, 0.3f, ANS, 1.2f, ANE, 2.4f, AFS, 1.0f, AFE, 2.4f, LNH, 0.4f, LNK, 0.8f, LFH, 0.6f, LFK, 1.0f, EAR, -0.3f));
        PO.put("bow", mk(TB, 1.15f, HD, 0.3f, ANS, -1.5f, ANE, 0.1f, AFS, -1.7f, AFE, 0.1f, LNH, 0.0f, LNK, 0.05f, LFH, -0.1f, LFK, 0.1f));
        PO.put("lunge", mk(TB, 0.2f, HD, -0.2f, ANS, -0.8f, ANE, 0.5f, AFS, 1.5f, AFE, 0.8f, LNH, 1.2f, LNK, 1.0f, LFH, -0.7f, LFK, 0.6f));
        PO.put("curl", mk(TB, 0.9f, HD, 0.7f, ANS, 0.3f, ANE, 2.0f, AFS, 0.1f, AFE, 2.1f, LNH, 2.0f, LNK, 2.4f, LFH, 1.8f, LFK, 2.5f, EAR, -0.5f));
        PO.put("spread", mk(TB, 0.05f, HD, -0.15f, ANS, 1.6f, ANE, 0.2f, AFS, -1.6f, AFE, 0.2f, LNH, 0.5f, LNK, 0.6f, LFH, -0.5f, LFK, 0.6f, EAR, 0.4f));
        PO.put("heroic", mk(TB, -0.2f, HD, -0.3f, ANS, 2.6f, ANE, 0.0f, AFS, -0.9f, AFE, 0.6f, LNH, 0.6f, LNK, 1.4f, LFH, -0.3f, LFK, 0.7f, EAR, 0.7f));
        PO.put("dancer", mk(TB, 0.0f, HD, -0.25f, ANS, 2.4f, ANE, 1.4f, AFS, 1.2f, AFE, 1.2f, LNH, 0.2f, LNK, 1.8f, LFH, 0.0f, LFK, 0.1f));
        PO.put("run1", mk(TB, 0.25f, HD, -0.1f, ANS, -1.0f, ANE, 1.2f, AFS, 1.2f, AFE, 1.4f, LNH, 1.3f, LNK, 1.2f, LFH, -0.6f, LFK, 1.6f));
        PO.put("run2", mk(TB, 0.25f, HD, -0.1f, ANS, 1.2f, ANE, 1.4f, AFS, -1.0f, AFE, 1.2f, LNH, -0.6f, LNK, 1.6f, LFH, 1.3f, LFK, 1.2f));
        PO.put("superman", mk(TB, 0.0f, HD, -0.35f, ANS, 2.9f, ANE, 0.0f, AFS, 1.0f, AFE, 1.6f, LNH, -0.2f, LNK, 0.4f, LFH, 0.1f, LFK, 0.2f, EAR, 0.9f));
        PO.put("pikeOpen", mk(TB, 0.8f, HD, 0.0f, ANS, 1.8f, ANE, 0.1f, AFS, -1.8f, AFE, 0.1f, LNH, 2.2f, LNK, 0.05f, LFH, 1.6f, LFK, 0.1f));
        PO.put("noodle", mk(TB, 0.2f, HD, 0.4f, ANS, 0.8f, ANE, 1.2f, AFS, -1.2f, AFE, 1.0f, LNH, 0.8f, LNK, 1.4f, LFH, -0.4f, LFK, 1.1f, EAR, -0.6f));
        PO.put("splat", mk(TB, 0.0f, HD, 0.1f, ANS, 1.7f, ANE, 0.3f, AFS, -1.7f, AFE, 0.3f, LNH, 0.6f, LNK, 0.3f, LFH, -0.6f, LFK, 0.3f, EAR, -0.6f));
    }
    /** falls with intent (used while being chased) */
    static final String[] P_FALL_URGENT = {"glide", "dive", "skydive", "superman", "spread", "reach", "run1", "swimA", "star", "heroic", "scale", "wingDown"};
    static final java.util.HashSet<String> RELAXED = new java.util.HashSet<>(java.util.Arrays.asList("backfloat", "sitfall", "leaf", "pencil", "tumble"));
    static final String[] P_LAUNCH = {"crouch", "stretch", "arch", "wingUp", "tuck", "frog", "cheer", "crouch", "reach", "lunge", "swimA", "heroic"};
    static final String[] P_MID = {"tuck", "pike", "star", "split", "stag", "ring", "scale", "arch", "stretch", "pencil", "kick", "frog", "hug", "curl", "spread", "pikeOpen", "dancer", "cheer", "superman", "bow", "sit", "run1", "run2", "wingDown", "lunge"};
    static final String[] P_END = {"stretch", "star", "glide", "arch", "spread", "cheer", "reach", "dancer", "scale", "superman", "float", "heroic", "wingDown", "stag"};
    static final String[] P_FALL = {"glide", "dive", "star", "skydive", "pencil", "relax", "spread", "float", "superman", "sit", "hug", "noodle", "scale", "reach", "curl", "frog", "heroic", "splat", "wingDown", "stag", "run1", "swimA"};
    static final String[] P_IDLE = {"float", "spread", "star", "dancer", "sit", "relax", "cheer", "heroic", "glide", "frog"};
    static final String[] P_SPIN_MID = {"tuck", "pike", "curl", "hug", "pikeOpen", "star", "pencil"};

    // ---------------------------------------------------------------- functional pieces
    interface F1 { float f(float p); }
    interface PoseFn { void f(float p, float[] o); }
    interface FallFn { float f(float t, float vy, float[] o, Hero h); }
    /** overlay applied on top of any pose; p is NaN when there is no move progress */
    interface OvFn { void f(float t, float[] o, float s, float p); }
    static final class Overlay { final String n; final OvFn fn; Overlay(String n, OvFn fn) { this.n = n; this.fn = fn; } }

    static final F1[] SPIN_EASE = {
        p -> easeOut3(p), p -> easeInOut(p), p -> smoothstep(p), p -> easeOut3(clamp((p - 0.2f) / 0.8f, 0, 1)), p -> 1 - pow(1 - p, 1.6f),
    };

    /** a rising move (hand-authored template or generated instance) */
    public static final class Move {
        public String n, snd = "swoop";
        public float spin, dur, rotOff, w;
        public int twists;
        public boolean chime, gen, mirSpin;
        float[] keyT; Object[] keyP; // pose names (templates) or float[] (instances)
        F1 sx, spinEase; PoseFn fn;
        Overlay[] overlays = new Overlay[0];
        Move copy() {
            Move m = new Move();
            m.n = n; m.snd = snd; m.spin = spin; m.dur = dur; m.rotOff = rotOff; m.w = w; m.twists = twists; m.chime = chime;
            m.gen = gen; m.mirSpin = mirSpin; m.keyT = keyT; m.keyP = keyP; m.sx = sx; m.spinEase = spinEase; m.fn = fn; m.overlays = overlays;
            return m;
        }
    }
    private static Move mv(String n, float w, float dur, float spin, float rotOff, F1 sx, String snd, int twists, boolean chime, Object... keys) {
        Move m = new Move();
        m.n = n; m.w = w; m.dur = dur; m.spin = spin; m.rotOff = rotOff; m.sx = sx; m.snd = snd; m.twists = twists; m.chime = chime;
        m.keyT = new float[keys.length / 2]; m.keyP = new Object[keys.length / 2];
        for (int i = 0; i < keys.length; i += 2) { m.keyT[i / 2] = ((Number) keys[i]).floatValue(); m.keyP[i / 2] = keys[i + 1]; }
        return m;
    }
    static final Move[] MOVES;
    static {
        Move scissor = mv("scissor", 1.5f, 0.6f, 0, 0.2f, null, "swoop", 0, false, 0, "neutral", 1, "neutral");
        scissor.fn = (p, o) -> {
            float s = sin(p * TAU * 2);
            o[LNH] = 1.0f + s * 0.9f; o[LFH] = 1.0f - s * 0.9f; o[LNK] = 0.3f + Math.max(0, -s); o[LFK] = 0.3f + Math.max(0, s);
            o[ANS] = 1 + p * TAU * 1.5f; o[AFS] = o[ANS] + PI; o[ANE] = 0.2f; o[AFE] = 0.2f;
        };
        MOVES = new Move[]{
            mv("frontflip", 3, 0.62f, 1, 0, null, "flip", 0, false, 0, "crouch", 0.18f, "tuck", 0.72f, "tuck", 1, "stretch"),
            mv("backflip", 3, 0.66f, -1, 0, null, "flip", 0, false, 0, "arch", 0.22f, "tuck", 0.74f, "tuck", 1, "arch"),
            mv("double", 1.5f, 0.82f, 2, 0, null, "flip", 0, true, 0, "crouch", 0.12f, "tuck", 0.86f, "tuck", 1, "star"),
            mv("layout", 2, 0.72f, -1, 0, null, "flip", 0, false, 0, "stretch", 0.5f, "pencil", 1, "arch"),
            mv("pikeflip", 2, 0.7f, 1, 0, null, "flip", 0, false, 0, "stretch", 0.25f, "pike", 0.75f, "pike", 1, "glide"),
            mv("corkscrew", 2, 0.78f, 0, -0.45f, p -> cos(p * TAU * 2), "twist", 2, false, 0, "stretch", 0.3f, "pencil", 0.8f, "pencil", 1, "star"),
            mv("barrel", 2, 0.7f, 0, 0.5f, p -> cos(p * TAU), "twist", 1, false, 0, "neutral", 0.2f, "stretch", 0.8f, "stretch", 1, "glide"),
            mv("wing", 2.5f, 0.5f, 0, -0.15f, null, "wing", 0, false, 0, "wingUp", 0.4f, "wingDown", 1, "glide"),
            mv("wing2", 1.5f, 0.75f, 0, -0.2f, null, "wing", 2, false, 0, "wingUp", 0.25f, "wingDown", 0.5f, "wingUp", 0.75f, "wingDown", 1, "glide"),
            mv("split", 2, 0.62f, 0, -0.2f, null, "swoop", 0, false, 0, "crouch", 0.25f, "split", 0.75f, "split", 1, "neutral"),
            mv("aerial", 2, 0.7f, 1, 0, null, "flip", 0, false, 0, "star", 0.5f, "star", 1, "star"),
            mv("spinkick", 2, 0.66f, -1, 0, p -> cos(clamp((p - 0.3f) / 0.4f, 0, 1) * TAU), "flip", 1, false, 0, "crouch", 0.3f, "kick", 0.7f, "kick", 1, "neutral"),
            mv("arabian", 1.5f, 0.75f, 1, 0, p -> cos(clamp(p / 0.6f, 0, 1) * TAU), "flip", 1, true, 0, "stretch", 0.2f, "tuck", 0.8f, "tuck", 1, "stretch"),
            mv("swan", 1.5f, 0.85f, 0, -0.35f, null, "swoop", 0, false, 0, "arch", 0.5f, "arch", 1, "glide"),
            scissor,
            mv("twistlayout", 1.5f, 0.78f, -1, 0, p -> cos(p * TAU), "flip", 1, false, 0, "stretch", 0.5f, "pencil", 1, "arch"),
            mv("triple", 0.5f, 0.95f, 3, 0, null, "flip", 0, true, 0, "crouch", 0.1f, "tuck", 0.88f, "tuck", 1, "star"),
            mv("rocket", 1.5f, 0.55f, 0, 0.35f, null, "swoop", 0, false, 0, "crouch", 0.25f, "stretch", 1, "stretch"),
            mv("handspring", 1.5f, 0.72f, 1, 0, null, "flip", 0, false, 0, "stretch", 0.4f, "pike", 0.7f, "arch", 1, "neutral"),
            mv("airrun", 1.5f, 0.7f, 0, 0.25f, null, "swoop", 0, false, 0, "run1", 0.25f, "run2", 0.5f, "run1", 0.75f, "run2", 1, "glide"),
            mv("swim", 1.2f, 0.75f, 0, 0.5f, null, "wing", 0, false, 0, "swimA", 0.33f, "swimB", 0.66f, "swimA", 1, "superman"),
            mv("ringleap", 1.2f, 0.7f, -0.5f, 0, null, "swoop", 0, false, 0, "crouch", 0.35f, "ring", 0.7f, "ring", 1, "arch"),
            mv("halfdive", 1.2f, 0.65f, 0.5f, 0, null, "flip", 0, false, 0, "stretch", 0.3f, "pike", 1, "dive"),
        };
    }

    /** a falling style */
    static final class Fall {
        final String n; final float w; final boolean cont, twist; final FallFn fn; Overlay[] overlays = new Overlay[0];
        Fall(String n, float w, boolean cont, boolean twist, FallFn fn) { this.n = n; this.w = w; this.cont = cont; this.twist = twist; this.fn = fn; }
    }
    static final Fall[] FALLS = {
        new Fall("dive", 3, false, false, (t, vy, o, h) -> { float d = smoothstep((vy - 40) / 260); mixPose(PO.get("glide"), PO.get("dive"), d, o); return lerp(0.1f, 2.1f, d); }),
        new Fall("glide", 3, false, false, (t, vy, o, h) -> { System.arraycopy(PO.get("glide"), 0, o, 0, NK); o[ANS] += sin(t * 9) * 0.12f; o[AFS] += sin(t * 9 + 0.6f) * 0.12f; return clamp(vy / 300, -0.4f, 1) * 1.2f - 0.1f; }),
        new Fall("starfish", 2, false, false, (t, vy, o, h) -> { System.arraycopy(PO.get("star"), 0, o, 0, NK); o[ANS] += sin(t * 11) * 0.25f; o[AFS] -= sin(t * 11) * 0.25f; o[LNH] += sin(t * 7) * 0.15f; return sin(t * 2) * 0.15f; }),
        new Fall("tumble", 2, true, false, (t, vy, o, h) -> { mixPose(PO.get("neutral"), PO.get("tuck"), 0.5f + 0.5f * sin(t * 4), o); return h.fallRot0 + h.fallDir * t * 3.2f; }),
        new Fall("flail", 1.5f, false, false, (t, vy, o, h) -> {
            System.arraycopy(PO.get("neutral"), 0, o, 0, NK);
            o[ANS] = t * 14; o[AFS] = t * 14 + PI; o[ANE] = 0.3f; o[AFE] = 0.3f;
            o[LNH] = 0.6f + sin(t * 14) * 0.8f; o[LFH] = 0.6f - sin(t * 14) * 0.8f; o[LNK] = 1 + sin(t * 14 + 1); o[LFK] = 1 - sin(t * 14 + 1) * 0.8f; o[HD] = -0.3f;
            return sin(t * 5) * 0.2f + 0.2f;
        }),
        new Fall("ball", 1.5f, true, false, (t, vy, o, h) -> { System.arraycopy(PO.get("tuck"), 0, o, 0, NK); return h.fallRot0 + h.fallDir * t * 6; }),
        new Fall("skydive", 2, false, false, (t, vy, o, h) -> { System.arraycopy(PO.get("skydive"), 0, o, 0, NK); o[ANS] += sin(t * 6) * 0.15f; o[LNK] += sin(t * 5) * 0.2f; return 1.45f + sin(t * 3) * 0.12f; }),
        new Fall("pencil", 1, false, false, (t, vy, o, h) -> { System.arraycopy(PO.get("pencil"), 0, o, 0, NK); return sin(t * 1.7f) * 0.12f; }),
        new Fall("leaf", 2, false, false, (t, vy, o, h) -> { mixPose(PO.get("star"), PO.get("float"), 0.5f, o); float s = sin(t * 3.2f); o[ANS] += s * 0.4f; o[AFS] += s * 0.4f; return s * 0.7f; }),
        new Fall("backfloat", 1.5f, false, false, (t, vy, o, h) -> { System.arraycopy(PO.get("relax"), 0, o, 0, NK); o[LNH] += sin(t * 2) * 0.2f; return -1.35f + sin(t * 2) * 0.1f; }),
        new Fall("spiral", 1.2f, false, true, (t, vy, o, h) -> { float d = smoothstep((vy - 40) / 260); mixPose(PO.get("pencil"), PO.get("dive"), d, o); o[SX] = cos(t * 5); return 0.4f + d * 1.4f; }),
        new Fall("swimfall", 1.2f, false, false, (t, vy, o, h) -> { mixPose(PO.get("swimA"), PO.get("swimB"), 0.5f + 0.5f * sin(t * 6), o); return 1.2f + sin(t * 3) * 0.15f; }),
        new Fall("sitfall", 1, false, false, (t, vy, o, h) -> { System.arraycopy(PO.get("sit"), 0, o, 0, NK); o[ANS] += sin(t * 4) * 0.4f; return -0.2f + sin(t * 1.5f) * 0.15f; }),
    };

    static float wpick(float... pairs) { // value, weight, value, weight...
        float tot = 0; for (int i = 1; i < pairs.length; i += 2) tot += pairs[i];
        float r = rand() * tot;
        for (int i = 0; i < pairs.length; i += 2) { r -= pairs[i + 1]; if (r <= 0) return pairs[i]; }
        return pairs[0];
    }

    // ---- overlays: layered on top of any move/fall for extra variety
    static Overlay newOverlay(int kind) {
        switch (kind) {
            case 0: { float r = rand(1, 3) * (chance(0.5f) ? 1 : -1); return new Overlay("windmill", (t, o, s, p) -> { o[ANS] += t * TAU * r * s; o[AFS] += t * TAU * r * s + PI * 0.6f; }); }
            case 1: { int f = randi(1, 3); float a = rand(0.6f, 1.1f); return new Overlay("wings", (t, o, s, p) -> { float ww = 0.5f + 0.5f * cos((Float.isNaN(p) ? t : p) * TAU * f); o[ANS] = lerp(o[ANS], lerp(-0.7f, 3.0f, ww), a * s); o[AFS] = lerp(o[AFS], lerp(-0.9f, 2.8f, ww), a * s); }); }
            case 2: { float f = rand(1.5f, 4), a = rand(0.4f, 0.9f); return new Overlay("scissor", (t, o, s, p) -> { float v = sin(t * TAU * f) * a * s; o[LNH] += v; o[LFH] -= v; }); }
            case 3: { float f = rand(2, 4); return new Overlay("bicycle", (t, o, s, p) -> { float a = t * TAU * f; o[LNH] += sin(a) * 0.7f * s; o[LNK] += (0.6f + cos(a) * 0.6f) * s; o[LFH] += sin(a + PI) * 0.7f * s; o[LFK] += (0.6f + cos(a + PI) * 0.6f) * s; }); }
            case 4: { float f = rand(1, 2.5f), a = rand(0.15f, 0.35f); return new Overlay("wave", (t, o, s, p) -> { o[TB] += sin(t * TAU * f) * a * s; o[HD] -= sin(t * TAU * f + 0.8f) * a * s; }); }
            case 5: { float f = rand(3, 8); return new Overlay("flutter", (t, o, s, p) -> { o[ANE] += sin(t * TAU * f) * 0.4f * s; o[AFE] += sin(t * TAU * f + 1) * 0.4f * s; o[EAR] += sin(t * TAU * f * 0.7f) * 0.6f * s; }); }
            case 6: { float f = rand(1.5f, 3); return new Overlay("pulse", (t, o, s, p) -> o[SY] *= 1 + sin(t * TAU * f) * 0.06f * s); }
            case 7: { float f = rand(2, 4), a = rand(0.5f, 1.2f); return new Overlay("swim", (t, o, s, p) -> { o[ANS] += sin(t * TAU * f) * a * s; o[AFS] += sin(t * TAU * f + PI) * a * s; }); }
            case 8: { float f = rand(2, 5); return new Overlay("kicks", (t, o, s, p) -> { float v = Math.max(0, sin(t * TAU * f)); o[LNH] += v * 1.1f * s; o[LNK] -= v * 0.5f * s; }); }
            default: {
                float[] ph = new float[NJ]; for (int i = 0; i < NJ; i++) ph[i] = rand(0, TAU);
                float f = rand(2, 5), a = rand(0.15f, 0.35f);
                return new Overlay("noodle", (t, o, s, p) -> { for (int i = 0; i < NJ; i++) o[i] += sin(t * f * (1 + i * 0.13f) + ph[i]) * a * s; });
            }
        }
    }
    static Overlay[] makeOverlays(int nMax) {
        int n = (int) wpick(0, 3, 1, 4, 2, 2, 3, 0.6f);
        ArrayList<Overlay> out = new ArrayList<>();
        for (int i = 0; i < Math.min(n, nMax); i++) {
            Overlay o = newOverlay(randi(0, 9));
            boolean dup = false; for (Overlay x : out) if (x.n.equals(o.n)) dup = true;
            if (!dup) out.add(o);
        }
        return out.toArray(new Overlay[0]);
    }

    // ---- procedural rising move
    static Move genMove() {
        float spin = wpick(0, 3, 1, 2.4f, -1, 2.4f, 2, 0.9f, -2, 0.8f, 0.5f, 0.6f, -0.5f, 0.6f, 1.5f, 0.35f, 3, 0.15f);
        float twists = wpick(0, 4, 1, 1.6f, 2, 0.6f, 0.5f, 0.5f, 3, 0.12f);
        int nMid = (int) wpick(1, 3, 2, 3, 3, 1);
        boolean mir = chance(0.4f);
        float[] times = new float[nMid];
        for (int i = 0; i < nMid; i++) times[i] = rand(0.15f, 0.85f);
        java.util.Arrays.sort(times);
        Move m = new Move();
        m.keyT = new float[nMid + 2]; m.keyP = new Object[nMid + 2];
        m.keyT[0] = 0; m.keyP[0] = variant(pick(P_LAUNCH), 0.25f, mir);
        for (int i = 0; i < nMid; i++) {
            m.keyT[i + 1] = times[i];
            m.keyP[i + 1] = variant(abs(spin) >= 1 && chance(0.6f) ? pick(P_SPIN_MID) : pick(P_MID), 0.3f, mir);
        }
        m.keyT[nMid + 1] = 1; m.keyP[nMid + 1] = variant(pick(P_END), 0.25f, mir);
        m.dur = clamp(rand(0.5f, 0.82f) + abs(spin) * 0.08f + twists * 0.05f, 0.45f, 1.05f);
        if (twists > 0) {
            float a = rand(0, 0.35f), b = clamp(a + rand(0.4f, 0.75f), 0, 1), dir = chance(0.5f) ? 1 : -1, tw = twists;
            m.sx = p -> cos(clamp((p - a) / (b - a), 0, 1) * TAU * tw * dir);
        }
        m.n = "gen"; m.spin = spin; m.rotOff = chance(0.5f) ? rand(-0.5f, 0.6f) : 0; m.twists = Math.round(twists);
        m.spinEase = pick(SPIN_EASE); m.overlays = makeOverlays(2); m.gen = true;
        m.snd = twists > 0 ? "twist" : (spin != 0 ? "flip" : "swoop");
        m.chime = abs(spin) >= 2 || twists >= 2;
        if (spin == 0 && twists == 0) for (Overlay o : m.overlays) if (o.n.equals("wings")) m.snd = "wing";
        return m;
    }

    // ---- procedural fall style
    static Fall genFall() { return genFall(P_FALL); }
    static Fall genFall(String[] pool) {
        boolean mir = chance(0.4f);
        float[] A = variant(pick(pool), 0.3f, mir), B = variant(pick(pool), 0.3f, mir);
        float freq = rand(0.4f, 2.5f), mixAmp = rand();
        boolean diveBias = chance(0.4f);
        int mode = (int) wpick(0, 3, 1, 1.4f, 2, 2, 3, 1.4f, 4, 0.6f, 5, 1.2f); // follow, spin, sway, fixed, accel, wobble
        float gain = rand(0.6f, 2.4f), off = rand(-0.5f, 0.7f), amp = rand(0.15f, 0.8f), sf = rand(0.8f, 3.5f), rate = rand(1.5f, 6.5f) * (chance(0.5f) ? 1 : -1);
        int fk = (int) wpick(0, 2, 1, 1, 2, 1, 3, 0.5f);
        float fixed = fk == 0 ? rand(-0.4f, 0.4f) : fk == 1 ? rand(1.2f, 1.7f) : fk == 2 ? rand(-1.6f, -1.1f) : rand(2.2f, 3.0f);
        float twist = chance(0.12f) ? rand(2, 6) : 0;
        float[] tmp = new float[NK];
        float[] dive = PO.get("dive");
        Fall f = new Fall("gen", 1, mode == 1 || mode == 4, twist > 0, (t, vy, o, h) -> {
            mixPose(A, B, mixAmp * (0.5f + 0.5f * sin(t * TAU * freq * 0.5f)), o);
            if (diveBias) { float d = smoothstep((vy - 60) / 240) * 0.7f; mixPose(o, dive, d, tmp); System.arraycopy(tmp, 0, o, 0, NK); }
            if (twist > 0) o[SX] = cos(t * twist);
            float v = clamp(vy / 300, -0.5f, 1);
            switch (mode) {
                case 0: return v * gain + off;
                case 1: return h.fallRot0 + rate * t;
                case 2: return off + sin(t * sf) * amp;
                case 3: return fixed + sin(t * 2) * 0.06f;
                case 4: return h.fallRot0 + sign(rate) * t * t * abs(rate) * 0.8f;
                default: return off + sin(t * sf) * amp * (0.6f + 0.4f * sin(t * sf * 2.7f)) + v * 0.5f;
            }
        });
        f.overlays = makeOverlays(2);
        return f;
    }

    // ---- stumble ("losing balance") styles; each instance gets random parameters
    interface StumFn { float f(float p, float t, float[] o, Stum s, float[] q); }
    interface Mk { float[] mk(); }
    static final class StumType {
        final String n; final float w; final boolean dizzy; final Mk mk; final StumFn fn;
        StumType(String n, float w, boolean dizzy, Mk mk, StumFn fn) { this.n = n; this.w = w; this.dizzy = dizzy; this.mk = mk; this.fn = fn; }
    }
    static final class Stum { StumType type; float[] q; float t, dur, side, ny, rot0, flash, kick; }
    private static float ez(float[] q, int i, float p) { return SPIN_EASE[(int) q[i]].f(p); }
    static final StumType[] STUMBLES = {
        new StumType("knock", 2, false, () -> new float[]{rand(1.4f, 2.4f), rand(7, 12)}, (p, t, o, s, q) -> {
            mixPose(PO.get("spread"), PO.get("noodle"), 0.5f, o);
            o[HD] += -s.ny * 1.2f * exp(-p * 4); o[TB] -= s.ny * 0.5f * exp(-p * 3); o[EAR] = -0.8f;
            return q[0] * s.side * exp(-p * 3) * sin(p * q[1]);
        }),
        new StumType("spinout", 1.5f, false, () -> new float[]{rand(1, 2), randi(0, 4)}, (p, t, o, s, q) -> {
            mixPose(PO.get("noodle"), PO.get("splat"), 0.5f + 0.5f * sin(t * 9), o);
            return q[0] * TAU * s.side * ez(q, 1, p);
        }),
        new StumType("trip", 2, false, () -> new float[]{rand(1.3f, 2.2f)}, (p, t, o, s, q) -> {
            mixPose(PO.get("run1"), PO.get("splat"), sin(PI * p), o);
            o[ANS] = -t * 16; o[AFS] = -t * 16 + 2; o[LNH] += 1.0f * sin(PI * p);
            return q[0] * sin(PI * p) * (s.ny > 0.3f ? 1 : -1);
        }),
        new StumType("flail", 2, false, () -> new float[]{rand(14, 22), rand(10, 16), rand(0.45f, 0.8f)}, (p, t, o, s, q) -> {
            mixPose(PO.get("neutral"), PO.get("spread"), 0.5f, o);
            o[ANS] = t * q[0]; o[AFS] = t * q[0] + PI; o[LNH] = 0.6f + sin(t * q[1]) * 0.9f; o[LFH] = 0.6f - sin(t * q[1]) * 0.9f;
            o[LNK] = 1 + sin(t * q[1] + 1); o[HD] = -0.4f; o[EAR] = sin(t * 20) * 0.8f;
            return sin(t * 8) * q[2] * s.side;
        }),
        new StumType("wobble", 2, false, () -> new float[]{rand(1.0f, 1.6f), rand(9, 15)}, (p, t, o, s, q) -> {
            mixPose(PO.get("spread"), PO.get("star"), 0.5f + 0.5f * sin(t * 11), o);
            o[ANS] += sin(t * 13) * 0.5f; o[AFS] -= sin(t * 13) * 0.5f;
            return q[0] * s.side * exp(-p * 2.5f) * sin(p * q[1]);
        }),
        new StumType("flinch", 1.5f, false, () -> new float[]{rand(0.7f, 1.2f)}, (p, t, o, s, q) -> {
            float c = exp(-pow((p - 0.25f) / 0.2f, 2));
            mixPose(PO.get("spread"), PO.get("curl"), c, o); o[EAR] = -0.8f * c;
            return q[0] * s.side * c;
        }),
        new StumType("twistout", 1.2f, false, () -> new float[]{randi(1, 3), rand(0.4f, 0.8f)}, (p, t, o, s, q) -> {
            mixPose(PO.get("noodle"), PO.get("star"), 0.5f + 0.5f * sin(t * 7), o);
            o[SX] = cos(easeOut3(p) * TAU * q[0]);
            return sin(t * 9) * q[1];
        }),
        new StumType("dazed", 1.5f, true, () -> new float[]{rand(3, 5), rand(0.5f, 0.9f)}, (p, t, o, s, q) -> {
            mixPose(PO.get("relax"), PO.get("noodle"), 0.5f, o);
            o[HD] = sin(t * q[0]) * 0.7f; o[EAR] = -0.9f; o[ANS] = -0.2f + sin(t * q[0]) * 0.3f; o[AFS] = -0.4f - sin(t * q[0]) * 0.3f;
            return sin(t * q[0] * 0.8f) * q[1] + 0.2f;
        }),
        new StumType("scramble", 1.5f, false, () -> new float[]{rand(10, 15)}, (p, t, o, s, q) -> {
            mixPose(PO.get("run1"), PO.get("run2"), 0.5f + 0.5f * sin(t * q[0]), o);
            o[ANS] = sin(t * q[0]) * 2.4f; o[AFS] = -sin(t * q[0]) * 2.4f; o[HD] = -0.5f;
            return 0.35f + sin(t * 6) * 0.25f;
        }),
        new StumType("roll", 1.5f, false, () -> new float[]{randi(0, 4)}, (p, t, o, s, q) -> {
            mixPose(PO.get("tuck"), PO.get("spread"), smoothstep((p - 0.45f) / 0.5f), o);
            return TAU * s.side * ez(q, 0, p);
        }),
    };

    // ---- pixel sprite materials: [base, highlight, shade]
    private static final float[][][] MAT = {
        null,
        {hex("#e6f6ff"), hex("#ffffff"), hex("#a6d3f0")}, // body
        {hex("#8fbde3"), hex("#a9d0ee"), hex("#6893c4")}, // far limbs
        {hex("#ff4f6d"), hex("#ff9a8c"), hex("#c42a57")}, // scarf
        {hex("#c8ecff"), hex("#f2fbff"), hex("#95c7ea")}, // near limbs
        {hex("#1a2348"), hex("#1a2348"), hex("#1a2348")}, // eye
        {hex("#7fe8ff"), hex("#b8f6ff"), hex("#58c8f0")}, // ear tips
        {hex("#eef9ff"), hex("#ffffff"), hex("#b4dbf4")}, // head
    };
    // the Shadow: same build, ink-dark with a red eye (no scarf)
    private static final float[][][] SHADOW_MAT = {
        null,
        {hex("#363a62"), hex("#5a5f9a"), hex("#22254a")}, // body
        {hex("#1e2040"), hex("#2e3160"), hex("#14152e")}, // far limbs
        {hex("#1c1e36"), hex("#2a2d4a"), hex("#12132a")}, // (unused: no scarf)
        {hex("#2c3056"), hex("#464b84"), hex("#1c1e3c")}, // near limbs
        {hex("#ff2a3a"), hex("#ff6a5a"), hex("#ff2a3a")}, // eye
        {hex("#8a1c3a"), hex("#c02a4a"), hex("#5a1028")}, // ear tips
        {hex("#3a3e68"), hex("#6064a4"), hex("#262a50")}, // head
    };
    private static final int SEAM = 0x5d74b8, OUTLINE = 0x1c1f4e;
    private static final int SHADOW_SEAM = 0x121326, SHADOW_OUTLINE = 0x3a0c1c;
    static final int SPR = 72, SC = 36;

    // ---------------------------------------------------------------- state
    final float[] cur = PO.get("float").clone(), tgt = mk(), bFrom = mk();
    float bRotFrom = 0, bT = 1, bDur = 1;
    float rot = 0, rotVel = 0, sxVel = 0;
    Move move; float mp, moveRot0, moveSpeed = 1, moveSpin;
    Fall fall = FALLS[1]; float fallT, fallRot0, fallDir = 1, fallDur = 1; float[] fallJit; Overlay[] fallOv = new Overlay[0];
    private float[] idleA, idleB; private float idleF, idleSw, idleDur, idleT0, idleT = 2; private Overlay[] idleOv;
    Stum stum; float shake; final float[] shakePh = new float[NJ]; float dizzy;
    private float[] deadA, deadB, landP; private float deadF, landRot; private Overlay[] deadOv;
    private final ArrayList<String> recent = new ArrayList<>();
    float time, x, y, scrollNow;
    /** joint positions in world units, plus mid/head/neck shortcuts */
    final HashMap<String, float[]> J = new HashMap<>();
    float jSx = 1, jRot = 0;
    boolean hasJ = false;
    private final float[][] scarf = new float[8][4]; // x, y, px, py
    private boolean scarfInit = false, scarfShift = false;
    private float scarfAcc = 0; private final float[] scarfAnchor = new float[2];
    // particles: {wx, y, vx, vy, life, max, size, color}
    private final ArrayList<float[]> parts = new ArrayList<>();
    private final ArrayList<float[]> rings = new ArrayList<>(); // {wx, y, r, life, max, big}
    private final ArrayList<float[]> trail = new ArrayList<>(); // {wx, y, t}
    private final ArrayList<Object[]> ghosts = new ArrayList<>(); // {Pix, float[]{wx, y, life}}
    private float ghostT = 0; private boolean wantGhost = false;
    boolean dead = false, landed = false; private float deadSpin = 0;
    public final Pix spr = new Pix(SPR, SPR);
    private final byte[] buf = new byte[SPR * SPR];
    private final Pix[] ghostPool = new Pix[8]; private int ghostIdx = 0;

    /** true for the dark chaser: no scarf, no light, red eye, smoke instead of sparkles */
    final boolean shadow;
    private final float[][][] mat;
    /** how close the chaser is, 0..1 (set by the game): makes the hero's falls more urgent */
    public float threat = 0;
    // a quick look back over the shoulder at the chaser
    private float glanceT = 9, glanceDur = 0.6f; private boolean glanceAlarm; float alarmT = 9;
    private boolean airRun = false;

    /** joint follow speed multiplier (<1 = looser, more fluid limbs) */
    float soft = 1;
    /** move the accumulated rotation by whole turns without visibly changing it */
    void shiftRot(float d) { rot += d; bRotFrom += d; }

    public Hero() { this(false); }
    public Hero(boolean shadow) {
        this.shadow = shadow;
        mat = shadow ? SHADOW_MAT : MAT;
        for (int i = 0; i < NJ; i++) shakePh[i] = rand(0, TAU);
        for (int i = 0; i < ghostPool.length; i++) ghostPool[i] = new Pix(SPR, SPR);
        newIdle();
    }

    public void reset() {
        scarfShift = true; // the hero teleports back to the start height: carry the scarf along
        parts.clear(); rings.clear();
        dead = false; landed = false; move = null; stum = null; shake = 0; dizzy = 0; glanceT = 9; alarmT = 9;
        rot = wrapAngle(rot);
        fall = FALLS[1]; trail.clear(); ghosts.clear();
        newIdle();
        beginBlend(0.5f);
    }
    void beginBlend(float dur) { System.arraycopy(cur, 0, bFrom, 0, NK); bRotFrom = rot; bT = 0; bDur = dur; }

    private Move weightedMove() {
        float tot = 0; for (Move m : MOVES) if (!recent.contains(m.n)) tot += m.w;
        float r = rand() * tot;
        for (Move m : MOVES) { if (recent.contains(m.n)) continue; r -= m.w; if (r <= 0) return m; }
        return MOVES[0];
    }
    private Fall weightedFall(String avoid) {
        float tot = 0; for (Fall f : FALLS) if (!f.n.equals(avoid)) tot += f.w;
        float r = rand() * tot;
        for (Fall f : FALLS) { if (f.n.equals(avoid)) continue; r -= f.w; if (r <= 0) return f; }
        return FALLS[0];
    }
    private StumType weightedStumble(String avoid) {
        float tot = 0; for (StumType s : STUMBLES) if (!s.n.equals(avoid)) tot += s.w;
        float r = rand() * tot;
        for (StumType s : STUMBLES) { if (s.n.equals(avoid)) continue; r -= s.w; if (r <= 0) return s; }
        return STUMBLES[0];
    }

    /** a fresh, randomised instance of a move (hand-authored or generated) */
    public Move pickMove() {
        if (chance(0.55f)) return genMove();
        Move base = weightedMove();
        recent.add(base.n); if (recent.size() > 4) recent.remove(0);
        boolean mir = chance(0.4f);
        float spin = base.spin;
        if (chance(0.15f) && abs(spin) == 1) spin *= 2;
        else if (chance(0.2f) && spin == 0 && base.sx == null) spin = chance(0.5f) ? 1 : -1;
        Move m = base.copy();
        m.spin = spin;
        m.keyP = new Object[base.keyP.length];
        for (int i = 0; i < base.keyP.length; i++) m.keyP[i] = variant((String) base.keyP[i], 0.2f, mir);
        m.rotOff = base.rotOff + rand(-0.2f, 0.2f);
        m.dur = base.dur * (spin != base.spin ? 1.2f : 1);
        m.spinEase = chance(0.5f) ? SPIN_EASE[1] : pick(SPIN_EASE);
        m.overlays = chance(0.45f) ? makeOverlays(1) : new Overlay[0];
        m.mirSpin = (base.n.equals("aerial") || base.n.equals("twistlayout")) && chance(0.4f);
        return m;
    }
    void startMove(Move m) {
        rot = wrapAngle(rot);
        beginBlend(0.14f);
        stum = null;
        move = m; mp = 0;
        moveSpeed = rand(0.86f, 1.18f) * (1 + 0.25f * threat);
        moveRot0 = rot;
        moveSpin = m.mirSpin ? -m.spin : m.spin;
    }
    void startFall() {
        boolean urgent = threat > 0.15f;
        if (chance(0.6f)) { fall = genFall(urgent ? P_FALL_URGENT : P_FALL); fallJit = null; fallOv = fall.overlays; }
        else {
            fall = weightedFall(fall.n);
            if (urgent) for (int i = 0; i < 4 && RELAXED.contains(fall.n); i++) fall = weightedFall(fall.n);
            fallJit = randJit(0.25f); fallOv = chance(0.5f) ? makeOverlays(1) : new Overlay[0];
        }
        airRun = urgent && chance(0.35f + 0.4f * threat);
        fallT = 0; rot = wrapAngle(rot); fallRot0 = rot;
        fallDir = chance(0.5f) ? -1 : 1;
        fallDur = rand(0.6f, 1.5f);
        beginBlend(0.42f);
    }
    private void newIdle() {
        boolean mir = chance(0.4f);
        idleA = variant(pick(P_IDLE), 0.25f, mir); idleB = variant(pick(P_IDLE), 0.25f, mir);
        idleF = rand(0.6f, 1.6f); idleSw = rand(0.06f, 0.2f); idleOv = makeOverlays(1); idleDur = rand(2.5f, 5); idleT0 = 0;
    }

    private static final float[] RING_BLUE = {170, 236, 255};
    /** tap: start a new acrobatic move (or a scramble while off balance). Returns the move for its sound. */
    public Move flap() {
        Move m;
        if (stum != null) {
            stum.kick = 1; shake = Math.max(shake, 0.55f);
            m = new Move(); m.n = "scramble"; m.dur = 0.45f; m.snd = "swoop";
        } else {
            m = pickMove();
            startMove(m);
        }
        rings.add(new float[]{x + scrollNow, y + 5, 2, 0, 0.32f, 0});
        for (int i = 0; i < 9; i++) {
            float a = PI * 0.5f + rand(-0.9f, 0.9f);
            addPart(x + rand(-4, 4), y + 7, cos(a) * rand(30, 90), sin(a) * rand(40, 120), rand(0.3f, 0.6f), chance(0.3f) ? 2 : 1, chance(0.5f) ? 0xaaecff : 0xffffff);
        }
        return m;
    }
    /** brushed an obstacle: lose balance for a moment (visual only). Returns the style name or null. */
    public String stumble(float nx, float ny, float cx, float cy, boolean ground) {
        if (dead) return null;
        StumType type = weightedStumble(stum != null ? stum.type.n : "");
        float side = ny > 0.3f ? -1 : (ny < -0.3f ? 1 : -1);
        if (chance(0.25f)) side = -side;
        rot = wrapAngle(rot);
        move = null;
        Stum s = new Stum();
        s.type = type; s.q = type.mk.mk(); s.t = 0; s.dur = rand(1.0f, 1.4f); s.side = side; s.ny = ny; s.rot0 = rot; s.flash = 1;
        stum = s;
        beginBlend(0.1f);
        shake = rand(0.85f, 1.2f);
        if (type.dizzy || chance(0.25f)) dizzy = rand(1, 1.6f);
        int[] cols = ground ? new int[]{0x78543c, 0x5aa050, 0xa08264} : new int[]{0x9698c4, 0x686a96, 0xc8c8e6};
        int n = randi(7, 13);
        for (int i = 0; i < n; i++) {
            float a = (float) Math.atan2(ny, nx) + rand(-1, 1), sp = rand(30, 140);
            addPart(cx, cy, cos(a) * sp, sin(a) * sp, rand(0.3f, 0.7f), chance(0.3f) ? 2 : 1, cols[randi(0, 2)]);
        }
        for (int i = 0; i < 4; i++) addPart(cx, cy, rand(-60, 60), rand(-60, 60), rand(0.15f, 0.3f), 1, 0xfff0be);
        return type.n;
    }
    public void die() {
        dead = true; move = null; stum = null;
        rot = wrapAngle(rot); beginBlend(0.15f);
        boolean mir = chance(0.5f);
        deadA = variant(pick(new String[]{"noodle", "splat", "relax", "star", "curl", "spread"}), 0.3f, mir);
        deadB = variant(pick(new String[]{"noodle", "splat", "relax", "star", "hug", "frog"}), 0.3f, mir);
        deadF = rand(4, 10); deadOv = makeOverlays(2);
        deadSpin = (chance(0.5f) ? -1 : 1) * rand(6, 16);
        shake = 1;
        int[] cols = {0xffffff, 0xa0ecff, 0xff6e8c, 0xffd2a0};
        for (int i = 0; i < 40; i++) {
            float a = rand(0, TAU), s = rand(40, 240);
            addPart(x, y, cos(a) * s, sin(a) * s, rand(0.4f, 1.1f), chance(0.3f) ? 2 : 1, cols[randi(0, 3)]);
        }
        rings.add(new float[]{x + scrollNow, y, 3, 0, 0.5f, 1});
    }
    public void land() {
        landed = true;
        int st = (int) wpick(0, 2, 1, 2, 2, 1.5f, 3, 1.5f, 4, 1.2f, 5, 1, 6, 1);
        String[] names = {"splat", "splat", "relax", "curl", "sit", "noodle", "hug"};
        float[] rots = {PI / 2, -PI / 2, -PI / 2, rand(-0.5f, 0.5f) + PI / 2, 0.1f, PI * 0.55f, -PI * 0.45f};
        landP = variant(names[st], 0.25f, null); landRot = rots[st];
        rot = wrapAngle(rot);
        beginBlend(0.35f);
        for (int i = 0; i < 14; i++) {
            float a = -PI * 0.5f + rand(-1.2f, 1.2f);
            addPart(x, y + 9, cos(a) * rand(30, 110), sin(a) * rand(40, 120), rand(0.3f, 0.7f), 1, 0xcdb4a0);
        }
    }
    private void addPart(float px, float py, float vx, float vy, float life, int size, int col) {
        if (parts.size() > 360) return;
        parts.add(new float[]{px + scrollNow, py, vx, vy, 0, life, size, col});
    }

    // ---------------------------------------------------------------- update
    /** mode: 0 title, 1 ready, 2 play, 3 dead */
    public void update(float dt, float x, float y, float vy, Env env, float scroll, int mode) {
        time += dt; this.x = x; this.y = y; scrollNow = scroll;
        float prevRot = rot, prevSx = cur[SX];
        float rotT; boolean cont;
        boolean playing = mode == 2;
        if (dead) {
            if (landed) {
                System.arraycopy(landP, 0, tgt, 0, NK);
                tgt[HD] += sin(time * 1.3f) * 0.04f; tgt[EAR] = -0.6f;
                rotT = landRot; cont = false;
            } else {
                mixPose(deadA, deadB, 0.5f + 0.5f * sin(time * deadF), tgt);
                for (Overlay ov : deadOv) ov.fn.f(time, tgt, 1, Float.NaN);
                tgt[SX] = 1;
                rot += deadSpin * dt;
                rotT = rot; cont = true;
            }
        } else if (stum != null) {
            Stum s = stum;
            s.t += dt;
            float p = Math.min(1, s.t / s.dur);
            s.flash *= exp(-dt * 9);
            tgt[SX] = 1;
            rotT = s.rot0 + s.type.fn.f(p, s.t, tgt, s, s.q);
            if (s.kick > 0.01f) { // flapping while off balance
                float a = s.t * 26;
                tgt[LNH] += sin(a) * 0.9f * s.kick; tgt[LFH] -= sin(a) * 0.9f * s.kick;
                tgt[ANS] += sin(a * 0.8f) * 1.4f * s.kick; tgt[AFS] -= sin(a * 0.8f) * 1.4f * s.kick;
                rotT -= 0.35f * s.kick * s.side;
                s.kick *= exp(-dt * 4);
            }
            cont = true;
            if (p >= 1) { stum = null; if (playing) startFall(); else beginBlend(0.4f); }
        } else if (move != null) {
            Move m = move;
            mp += (dt / m.dur) * moveSpeed;
            float p = Math.min(1, mp);
            float[] kt = m.keyT;
            int i = 0;
            while (i < kt.length - 2 && kt[i + 1] <= p) i++;
            float span = kt[i + 1] - kt[i];
            float f = easeInOutSine(clamp((p - kt[i]) / (span == 0 ? 1 : span), 0, 1));
            mixPose((float[]) m.keyP[i], (float[]) m.keyP[i + 1], f, tgt);
            if (m.fn != null) m.fn.f(p, tgt);
            tgt[SX] = m.sx != null ? m.sx.f(p) : 1;
            float st = sin(PI * p);
            for (Overlay ov : m.overlays) ov.fn.f(p * m.dur, tgt, st, p);
            float sp = p < 0.05f ? 0 : (m.spinEase != null ? m.spinEase.f((p - 0.05f) / 0.95f) : easeInOut((p - 0.05f) / 0.95f));
            rotT = moveRot0 * (1 - smoothstep(p * 1.4f)) + moveSpin * TAU * sp + m.rotOff * sin(PI * Math.min(1, p * 1.1f));
            cont = true;
            if (mp >= 1) { move = null; if (playing) startFall(); else beginBlend(0.45f); }
        } else if (mode == 0 || mode == 1) {
            idleT0 += dt;
            mixPose(idleA, idleB, 0.5f + 0.5f * sin(time * idleF), tgt);
            for (Overlay ov : idleOv) ov.fn.f(time, tgt, 0.6f, Float.NaN);
            tgt[SX] = 1;
            rotT = sin(time * 1.1f) * idleSw; cont = false;
            if (idleT0 > idleDur) { newIdle(); beginBlend(0.8f); }
            idleT -= dt;
            if (idleT <= 0) { startMove(pickMove()); idleT = rand(1.8f, 3.4f); }
        } else {
            fallT += dt;
            tgt[SX] = 1;
            rotT = fall.fn.f(fallT, vy, tgt, this);
            if (!fall.twist) tgt[SX] = 1;
            float st = smoothstep(fallT / 0.35f);
            if (fallJit != null) for (int k = 0; k < NJ; k++) tgt[k] += fallJit[k] * st;
            for (Overlay ov : fallOv) ov.fn.f(fallT, tgt, st, Float.NaN);
            if (threat > 0) { // pressing on: lean into it, and sometimes run on air
                tgt[TB] += 0.2f * threat * st; tgt[EAR] += 0.3f * threat;
                if (!fall.cont) rotT += 0.22f * threat * st;
                if (airRun) {
                    float u = st * smoothstep((threat - 0.3f) / 0.4f), a = time * (12 + 5 * threat);
                    tgt[LNH] = lerp(tgt[LNH], 0.5f + sin(a) * 0.9f, u); tgt[LFH] = lerp(tgt[LFH], 0.5f - sin(a) * 0.9f, u);
                    tgt[LNK] = lerp(tgt[LNK], 1.1f - cos(a) * 0.5f, u); tgt[LFK] = lerp(tgt[LFK], 1.1f + cos(a) * 0.5f, u);
                    tgt[ANS] = lerp(tgt[ANS], -sin(a) * 1.3f, u * 0.8f); tgt[AFS] = lerp(tgt[AFS], sin(a) * 1.3f, u * 0.8f);
                    tgt[ANE] = lerp(tgt[ANE], 1.3f, u * 0.8f); tgt[AFE] = lerp(tgt[AFE], 1.3f, u * 0.8f);
                }
            }
            cont = fall.cont;
            if (fallT > fallDur) startFall(); // long falls keep changing style
        }
        // a glance back at the chaser: turn to face it for a moment
        glanceT += dt; alarmT += dt;
        if (glanceT < glanceDur && !dead && stum == null) {
            float p = glanceT / glanceDur;
            float b = smoothstep(p / 0.25f) * (1 - smoothstep((p - 0.6f) / 0.4f));
            if (move == null) {
                tgt[SX] = lerp(tgt[SX], -1, b);
                if (!cont) rotT *= 1 - b * 0.7f;
                tgt[HD] += 0.25f * b; tgt[TB] -= 0.15f * b;
            } else tgt[HD] -= 0.3f * b; // mid-trick: just a flick of the head
            tgt[EAR] = lerp(tgt[EAR], glanceAlarm ? -0.9f : -0.3f, b);
            if (glanceAlarm) { tgt[ANS] = lerp(tgt[ANS], 1.2f, b * 0.6f); tgt[AFS] = lerp(tgt[AFS], 1.0f, b * 0.6f); tgt[LNH] = lerp(tgt[LNH], 1.2f, b * 0.5f); }
        }
        finish(dt, rotT, cont, prevRot, prevSx, env, mode);
    }

    /** the Shadow's own flap: a fresh acrobatic move of its own choosing, with a puff of smoke */
    public void shadowFlap() {
        startMove(pickMove());
        fxBoost = Math.max(fxBoost, 0.35f);
    }

    /** look back at the chaser; `alarm` adds a flinch */
    public void glance(boolean alarm) {
        if (dead || stum != null || glanceT < glanceDur + 0.3f) return;
        glanceT = 0; glanceDur = alarm ? rand(0.5f, 0.65f) : rand(0.55f, 0.8f); glanceAlarm = alarm;
        if (alarm) shake = Math.max(shake, 0.3f);
    }

    /** the chaser: drive the rig straight from a target pose computed elsewhere */
    public void drive(float dt, float x, float y, float[] pose, float rotT, boolean cont, Env env, float scroll, int mode) {
        time += dt; this.x = x; this.y = y; scrollNow = scroll;
        float prevRot = rot, prevSx = cur[SX];
        System.arraycopy(pose, 0, tgt, 0, NK);
        finish(dt, rotT, cont, prevRot, prevSx, env, mode);
    }

    private void finish(float dt, float rotT, boolean cont, float prevRot, float prevSx, Env env, int mode) {
        // losing-balance tremor layered over anything (decays; survives a flap)
        if (shake > 0.01f) {
            float a = shake * 0.55f;
            for (int i = 0; i < NJ; i++) tgt[i] += sin(time * (17 + i * 3.1f) + shakePh[i]) * a;
            tgt[EAR] += sin(time * 23) * shake;
            rotT += sin(time * 19) * shake * 0.18f;
            shake *= exp(-dt * 2.2f);
        }
        dizzy = Math.max(0, dizzy - dt);
        // shoulders can windmill: keep them within half a turn of the target so nothing unwinds
        bFrom[ANS] = tgt[ANS] + wrapAngle(bFrom[ANS] - tgt[ANS]); bFrom[AFS] = tgt[AFS] + wrapAngle(bFrom[AFS] - tgt[AFS]);
        if (bT < bDur) { // eased cross-fade from the pose we had when the action changed
            bT += dt;
            float e = easeInOutSine(Math.min(1, bT / bDur));
            mixPose(bFrom, tgt, e, tgt);
            rotT = cont ? lerp(bRotFrom, rotT, e) : bRotFrom + wrapAngle(rotT - bRotFrom) * e;
        }
        cur[ANS] = tgt[ANS] + wrapAngle(cur[ANS] - tgt[ANS]); cur[AFS] = tgt[AFS] + wrapAngle(cur[AFS] - tgt[AFS]);
        float kj = damp((dead ? 12 : 18) * soft, dt), ks = damp(24 * soft, dt);
        for (int i = 0; i < NK; i++) cur[i] += (tgt[i] - cur[i]) * (i == SX ? ks : kj);
        if (cont) rot += (rotT - rot) * damp((dead ? 30 : 20) * soft, dt);
        else rot += wrapAngle(rotT - rot) * damp(10, dt);
        rotVel = (rot - prevRot) / Math.max(dt, 1e-4f);
        sxVel = (cur[SX] - prevSx) / Math.max(dt, 1e-4f);

        computeJoints(cur, rot, x, y);
        if (!shadow) updateScarf(dt, env, mode);
        updateFx(dt);
    }

    private static final String[] JN = {"hip", "neck", "head", "sh", "elN", "haN", "elF", "haF", "knN", "ftN", "knF", "ftF", "ear1b", "ear1t", "ear2b", "ear2t", "eye", "mid"};
    private final float[][] lp = new float[JN.length][2];
    private void polar(float[] base, float a, float l, float[] out) { out[0] = base[0] + sin(a) * l; out[1] = base[1] - cos(a) * l; }

    // chibi proportions (world units): big head, short limbs, ~27 tall
    private void computeJoints(float[] P, float rot, float x, float y) {
        float[] O = {0, 0};
        float tb = P[TB];
        float[] hip = lp[0], neck = lp[1], head = lp[2], sh = lp[3];
        polar(O, tb, -3.6f, hip); polar(O, tb, 3.6f, neck);
        polar(neck, tb + P[HD], 4.6f, head);
        polar(neck, tb, -0.8f, sh);
        float dn = tb + PI;
        polar(sh, dn - P[ANS], 4.2f, lp[4]); polar(lp[4], dn - P[ANS] - P[ANE], 3.8f, lp[5]);
        polar(sh, dn - P[AFS], 4.2f, lp[6]); polar(lp[6], dn - P[AFS] - P[AFE], 3.8f, lp[7]);
        polar(hip, dn - P[LNH], 4.6f, lp[8]); polar(lp[8], dn - P[LNH] + P[LNK], 4.4f, lp[9]);
        polar(hip, dn - P[LFH], 4.6f, lp[10]); polar(lp[10], dn - P[LFH] + P[LFK], 4.4f, lp[11]);
        float ha = tb + P[HD];
        float earSway = sin(time * 6) * 0.05f - clamp(rotVel * 0.01f, -0.3f, 0.3f) + P[EAR] * 0.25f;
        polar(head, ha - 0.45f, 3.4f, lp[12]); polar(head, ha - 1.2f - earSway, 10.5f, lp[13]);
        polar(head, ha - 0.85f, 3.2f, lp[14]); polar(head, ha - 1.55f - earSway * 1.3f, 9, lp[15]);
        polar(head, ha + 1.35f, 2.5f, lp[16]);
        lp[17][0] = (hip[0] + neck[0]) / 2; lp[17][1] = (hip[1] + neck[1]) / 2;
        float c = cos(rot), s = sin(rot), sx = P[SX], sy = P[SY];
        for (int i = 0; i < JN.length; i++) {
            float lx = lp[i][0] * sx, ly = lp[i][1] * sy;
            float[] o = J.get(JN[i]);
            if (o == null) { o = new float[2]; J.put(JN[i], o); }
            o[0] = x + lx * c - ly * s; o[1] = y + lx * s + ly * c;
        }
        jSx = sx; jRot = rot; hasJ = true;
    }
    public float[] mid() { return J.get("mid"); }

    // The scarf is a verlet rope, advanced in fixed 1/60 s sub-steps so it behaves the same at any frame rate.
    private void updateScarf(float dt, Env env, int mode) {
        float[] anchor = J.get("neck");
        float L = 2.7f;
        if (!scarfInit) {
            for (int i = 0; i < scarf.length; i++) { float[] p = scarf[i]; p[0] = p[2] = anchor[0] - i * L; p[1] = p[3] = anchor[1]; }
            scarfInit = true; scarfAcc = 0; scarfAnchor[0] = anchor[0]; scarfAnchor[1] = anchor[1];
        }
        if (scarfShift) {
            scarfShift = false;
            float dx = anchor[0] - scarf[0][0], dy = anchor[1] - scarf[0][1];
            for (float[] p : scarf) { p[0] += dx; p[2] += dx; p[1] += dy; p[3] += dy; }
            scarfAnchor[0] = anchor[0]; scarfAnchor[1] = anchor[1];
        }
        float SS = 1 / 60f;
        scarfAcc = Math.min(scarfAcc + dt, SS * 6);
        int n = (int) Math.floor(scarfAcc / SS);
        float ax0 = scarfAnchor[0], ay0 = scarfAnchor[1];
        for (int s = 1; s <= n; s++) {
            float f = s / (float) n;
            scarfStep(SS, ax0 + (anchor[0] - ax0) * f, ay0 + (anchor[1] - ay0) * f, env, mode, time - (n - s) * SS);
        }
        if (n > 0) { scarfAcc -= n * SS; scarfAnchor[0] = anchor[0]; scarfAnchor[1] = anchor[1]; }
        scarf[0][0] = anchor[0]; scarf[0][1] = anchor[1];
    }
    private void scarfConstrain(int iters) {
        float L = 2.7f;
        for (int it = 0; it < iters; it++) {
            for (int i = 1; i < scarf.length; i++) {
                float[] a = scarf[i - 1], b = scarf[i];
                float dx = b[0] - a[0], dy = b[1] - a[1], d = hypot(dx, dy);
                if (d == 0) d = 1e-4f;
                float diff = (d - L) / d;
                if (i == 1) { b[0] -= dx * diff; b[1] -= dy * diff; }
                else { a[0] += dx * diff * 0.5f; a[1] += dy * diff * 0.5f; b[0] -= dx * diff * 0.5f; b[1] -= dy * diff * 0.5f; }
            }
        }
    }
    private void scarfStep(float step, float axp, float ayp, Env env, int mode, float t) {
        float moving = mode == 3 ? 0.2f : 1;
        float wind = env.w[Env.WIND] * env.windDir;
        for (int i = 1; i < scarf.length; i++) {
            float[] p = scarf[i];
            float vx = (p[0] - p[2]) * 0.93f, vy = (p[1] - p[3]) * 0.93f;
            p[2] = p[0]; p[3] = p[1];
            float ax = -900 * moving + wind * 650 + sin(t * 9 + i * 0.7f) * 240 * (1 + env.gust);
            float ay = 240 + cos(t * 7 + i * 0.9f) * 240;
            p[0] += vx + ax * step * step; p[1] += vy + ay * step * step;
        }
        scarf[0][0] = axp; scarf[0][1] = ayp;
        scarfConstrain(4);
        scarf[0][0] = axp; scarf[0][1] = ayp;
    }

    private static final int[] SPARK = {0xbef5ff, 0xffffff, 0xffbee6};
    private static final String[] LIMB_ENDS = {"haN", "haF", "ftN", "ftF"};
    private static final int[] SMOKE = {0x1a1030, 0x241838, 0x2e1028, 0x140c22};
    private void updateFx(float dt) {
        if (shadow) { shadowFx(dt); return; }
        if (move != null || stum != null || (dead && !landed)) {
            for (String k : LIMB_ENDS) {
                float[] j = J.get(k);
                if (rand() < dt * 22) addPart(j[0], j[1], rand(-20, 20), rand(-20, 20), rand(0.3f, 0.6f), 1, SPARK[randi(0, 2)]);
            }
        }
        float[] m = J.get("mid");
        if (rand() < dt * 5) addPart(m[0] + rand(-7, 7), m[1] + rand(-7, 7), rand(-10, 10), rand(-25, -5), rand(0.6f, 1.2f), 1, 0xaae6ff);
        for (int i = parts.size() - 1; i >= 0; i--) {
            float[] p = parts.get(i);
            p[4] += dt;
            if (p[4] >= p[5]) { parts.remove(i); continue; }
            p[0] += p[2] * dt; p[1] += p[3] * dt;
            float d = exp(-dt * 2.5f);
            p[2] *= d; p[3] *= d; p[3] += 20 * dt;
        }
        for (int i = rings.size() - 1; i >= 0; i--) { float[] r = rings.get(i); r[3] += dt; if (r[3] > r[4]) rings.remove(i); }
        trail.add(new float[]{m[0] + scrollNow, m[1], time});
        while (!trail.isEmpty() && time - trail.get(0)[2] > 0.5f) trail.remove(0);
        ghostT -= dt;
        if ((abs(rotVel) > 7 || abs(sxVel) > 5) && ghostT <= 0 && !dead) { wantGhost = true; ghostT = 0.035f; }
        for (int i = ghosts.size() - 1; i >= 0; i--) { float[] g = (float[]) ghosts.get(i)[1]; g[2] += dt; if (g[2] > 0.2f) ghosts.remove(i); }
    }

    /** the chaser leaves dark smoke behind instead of sparkles; faster = more smoke */
    private void shadowFx(float dt) {
        float[] m = J.get("mid");
        float sp = Math.min(1, abs(rotVel) / 10 + abs(sxVel) / 6);
        float rate = 14 + sp * 30 + fxBoost * 40;
        if (rand() < dt * rate) addPart(m[0] + rand(-5, 5), m[1] + rand(-6, 6), rand(-70, -25), rand(-12, 12), rand(0.35f, 0.8f), chance(0.4f) ? 2 : 1, SMOKE[randi(0, 3)]);
        for (String k : LIMB_ENDS) {
            float[] j = J.get(k);
            if (rand() < dt * (5 + fxBoost * 20)) addPart(j[0], j[1], rand(-40, -10), rand(-10, 10), rand(0.25f, 0.5f), 1, SMOKE[randi(0, 3)]);
        }
        fxBoost *= exp(-dt * 3);
        for (int i = parts.size() - 1; i >= 0; i--) {
            float[] p = parts.get(i);
            p[4] += dt;
            if (p[4] >= p[5]) { parts.remove(i); continue; }
            p[0] += p[2] * dt; p[1] += p[3] * dt;
            float d = exp(-dt * 2); p[2] *= d; p[3] *= d; p[3] -= 6 * dt; // smoke drifts up a little
        }
        trail.add(new float[]{m[0] + scrollNow, m[1], time});
        while (!trail.isEmpty() && time - trail.get(0)[2] > 0.35f) trail.remove(0);
        ghostT -= dt;
        if ((abs(rotVel) > 6 || abs(sxVel) > 5 || fxBoost > 0.5f) && ghostT <= 0) { wantGhost = true; ghostT = 0.04f; }
        for (int i = ghosts.size() - 1; i >= 0; i--) { float[] g = (float[]) ghosts.get(i)[1]; g[2] += dt; if (g[2] > 0.25f) ghosts.remove(i); }
    }
    /** burst of smoke + afterimages (the chaser lunges) */
    float fxBoost = 0;

    // ---------------------------------------------------------------- pixel rasterizer
    private float rk, rfx, rfy;
    private float lx(float[] p) { return (p[0] - x) * rk + SC + rfx; }
    private float ly(float[] p) { return (p[1] - y) * rk + SC + rfy; }
    private void set(float fx, float fy, int m) { int px = (int) fx, py = (int) fy; if (px >= 0 && py >= 0 && px < SPR && py < SPR) buf[py * SPR + px] = (byte) m; }
    private void stamp(float cx, float cy, int w, int m) {
        int x0 = (int) Math.floor(cx - w / 2f + 0.5f), y0 = (int) Math.floor(cy - w / 2f + 0.5f);
        for (int j = 0; j < w; j++) for (int i = 0; i < w; i++) set(x0 + i, y0 + j, m);
    }
    private void line(float[] a, float[] b, int w0, int w1, int m) {
        float px = lx(a), py = ly(a), qx = lx(b), qy = ly(b);
        int n = Math.max(1, (int) Math.ceil(Math.max(abs(qx - px), abs(qy - py)) * 1.5f));
        for (int i = 0; i <= n; i++) { float t = i / (float) n; stamp(lerp(px, qx, t), lerp(py, qy, t), round(lerp(w0, w1, t)), m); }
    }
    private void blob(float[] c, float rx, float ry, float ang, int m) {
        float px = lx(c), py = ly(c), r = Math.max(rx, ry) + 1, ca = cos(ang), sa = sin(ang);
        for (int yy = (int) Math.floor(py - r); yy <= py + r; yy++) for (int xx = (int) Math.floor(px - r); xx <= px + r; xx++) {
            float dx = xx + 0.5f - px, dy = yy + 0.5f - py;
            float u = dx * ca + dy * sa, v = -dx * sa + dy * ca;
            if ((u * u) / (rx * rx) + (v * v) / (ry * ry) <= 1) set(xx, yy, m);
        }
    }
    /** draws the hero into the 72x72 sprite; returns the top-left position on the pixel grid */
    private final int[] sprPos = new int[2];
    private final int[][] palC = new int[8][3];
    private int[] rasterize(float k, Env env) {
        java.util.Arrays.fill(buf, (byte) 0);
        int ox = (int) Math.floor(x * k), oy = (int) Math.floor(y * k);
        rk = k; rfx = x * k - ox; rfy = y * k - oy;
        if (!shadow) for (int i = 1; i < scarf.length; i++) {
            int wdt = i < 5 ? 2 : 1;
            line(new float[]{scarf[i - 1][0], scarf[i - 1][1]}, new float[]{scarf[i][0], scarf[i][1]}, wdt, wdt, 3);
        }
        line(J.get("sh"), J.get("elF"), 2, 2, 2); line(J.get("elF"), J.get("haF"), 2, 1, 2);
        line(J.get("hip"), J.get("knF"), 2, 2, 2); line(J.get("knF"), J.get("ftF"), 2, 2, 2);
        line(J.get("ear2b"), J.get("ear2t"), 2, 1, 2); set(lx(J.get("ear2t")), ly(J.get("ear2t")), 6);
        float[] neck = J.get("neck"), hip = J.get("hip");
        float axis = (float) Math.atan2(neck[1] - hip[1], neck[0] - hip[0]);
        blob(J.get("mid"), 4.6f * k * Math.max(0.6f, 1), 3.3f * k * Math.max(0.55f, abs(jSx)), axis, 1);
        line(hip, J.get("knN"), 2, 2, 4); line(J.get("knN"), J.get("ftN"), 2, 2, 4);
        float[] e1b = J.get("ear1b"), e1t = J.get("ear1t");
        float[] em = {lerp(e1b[0], e1t[0], 0.55f), lerp(e1b[1], e1t[1], 0.55f)};
        line(e1b, em, 2, 2, 7); line(em, e1t, 2, 1, 6);
        blob(J.get("head"), 5.3f * k * Math.max(0.75f, abs(jSx)), 5.3f * k, jRot, 7);
        if (abs(jSx) > 0.3f) {
            float[] e = J.get("eye"); set(lx(e), ly(e), 5); set(lx(e), ly(e) + 1, 5);
            if (shadow) { float f = jSx > 0 ? 1 : -1; set(lx(e) - f, ly(e), 5); } // a narrowed, glaring eye
        }
        line(J.get("sh"), J.get("elN"), 2, 2, 4); line(J.get("elN"), J.get("haN"), 2, 1, 4);
        // colourize: outline + top-light shading
        float[] tint = mix(c(255, 255, 255), env.pal.amb, 0.3f);
        float fl = Math.max(env.flash, stum != null ? stum.flash * 1.6f : 0);
        int[][] pal = new int[8][];
        for (int m = 1; m < 8; m++) {
            pal[m] = new int[3];
            for (int s = 0; s < 3; s++) pal[m][s] = 0xff000000 | rgb(shadow ? (m == 5 ? mat[m][s] : mix(mat[m][s], c(120, 110, 175), Math.max(env.flash * 0.5f, (1 - env.pal.light) * (s == 1 ? 0.45f : 0.28f))))
                    : m == 3 ? mul(mat[m][s], tint) : mix(mat[m][s], c(255, 255, 255), fl * 0.5f));
        }
        // at night the Shadow's outline becomes a glowing red rim so it never melts into the dark sky
        int seam = 0xff000000 | (shadow ? SHADOW_SEAM : SEAM);
        int outline = shadow ? (235 << 24) | rgb(mix(hex("#3a0c1c"), hex("#d42a4c"), clamp((1 - env.pal.light) * 1.3f, 0, 1))) : (235 << 24) | OUTLINE;
        int[] d = spr.p;
        for (int yy = 0; yy < SPR; yy++) for (int xx = 0; xx < SPR; xx++) {
            int i = yy * SPR + xx, m = buf[i];
            if (m != 0) {
                int up = yy > 0 ? buf[i - SPR] : 0, dn = yy < SPR - 1 ? buf[i + SPR] : 0;
                int cc = up == 0 ? pal[m][1] : (dn == 0 ? pal[m][2] : pal[m][0]);
                if (m == 4 || m == 7) { // seam where near limbs / head overlap the body
                    int lf = xx > 0 ? buf[i - 1] : 0, rt = xx < SPR - 1 ? buf[i + 1] : 0;
                    if (up == 1 || dn == 1 || lf == 1 || rt == 1 || (m == 4 && (up == 7 || dn == 7 || lf == 7 || rt == 7))) cc = seam;
                }
                d[i] = cc;
            } else {
                boolean n = (xx > 0 && buf[i - 1] != 0) || (xx < SPR - 1 && buf[i + 1] != 0) || (yy > 0 && buf[i - SPR] != 0) || (yy < SPR - 1 && buf[i + SPR] != 0);
                d[i] = n ? outline : 0;
            }
        }
        spr.touch();
        sprPos[0] = ox - SC; sprPos[1] = oy - SC;
        return sprPos;
    }

    private static final int[] TRAIL_A = {150, 120, 255}, TRAIL_B = {150, 240, 255};
    /** draws the hero into its pixel layers: `add` receives light effects (additive), `px` the sprite */
    public void drawPixel(Pix px, Pix add, float k, float scroll, Env env) {
        if (!hasJ) return;
        if (shadow) { drawShadow(px, add, k, scroll, env); return; }
        float night = 1 - env.pal.light;
        int[] sp = rasterize(k, env);
        int sx = sp[0], sy = sp[1];
        float[] c = J.get("mid");
        float hx = c[0] * k, hy = c[1] * k;
        float[][] halo = {{11, 0.05f}, {8, 0.07f}, {5.5f, 0.1f}};
        for (float[] h : halo) add.disc(hx, hy, h[0], 0x7fd4ff, h[1] * (0.6f + night * 0.8f), true);
        // light trail
        for (int i = 1; i < trail.size(); i++) {
            float f = i / (float) trail.size();
            float a = f * (0.45f + night * 0.3f);
            int col = rgb((int) lerp(TRAIL_A[0], TRAIL_B[0], f), (int) lerp(TRAIL_A[1], TRAIL_B[1], f), (int) lerp(TRAIL_A[2], TRAIL_B[2], f));
            float[] ta = trail.get(i - 1), tb = trail.get(i);
            float x0 = (ta[0] - scroll) * k, y0 = ta[1] * k, x1 = (tb[0] - scroll) * k, y1 = tb[1] * k;
            int n = Math.max(1, (int) Math.ceil(Math.max(abs(x1 - x0), abs(y1 - y0))));
            for (int j = 0; j < n; j++) { float t = j / (float) n; add.rect(round(lerp(x0, x1, t)), round(lerp(y0, y1, t)), 1, f > 0.7f ? 2 : 1, col, a, true); }
        }
        // afterimages
        for (Object[] g : ghosts) {
            float[] gd = (float[]) g[1];
            add.blit((Pix) g[0], round(gd[0] - scroll * k), (int) gd[1], (1 - gd[2] / 0.2f) * 0.32f, true);
        }
        // rings
        for (float[] r : rings) {
            float f = r[3] / r[4], rad = (r[2] + f * (r[5] > 0 ? 60 : 22)) * k;
            float a = (1 - f) * 0.8f;
            int n = Math.max(8, (int) Math.ceil(rad * 7));
            int cx = round((r[0] - scroll) * k), cy = round(r[1] * k);
            for (int i = 0; i < n; i++) { float an = (i / (float) n) * TAU; add.rect(round(cx + cos(an) * rad), round(cy + sin(an) * rad), 1, 1, 0xbff0ff, a, true); }
        }
        // particles
        for (float[] p : parts) {
            float f = p[4] / p[5];
            float a = (1 - f) * (f < 0.1f ? f * 10 : 1);
            int s = (int) p[6];
            add.rect(round((p[0] - scroll) * k), round(p[1] * k), s, s, (int) p[7], a, true);
        }
        add.touch();
        // the sprite itself
        px.blit(spr, sx, sy);
        // "!" pops above the head when balance is lost
        float[] h = J.get("head");
        float at = stum != null ? stum.t : alarmT;
        if (at < 0.5f) {
            int bounce = round(sin(Math.min(1, at / 0.12f) * PI) * 2);
            int ex = round(h[0] * k) + 4, ey = round((h[1] - 12) * k) - bounce;
            px.rect(ex - 1, ey - 1, 3, 7, OUTLINE, 1);
            px.rect(ex, ey, 1, 3, 0xffe27a, 1); px.rect(ex, ey + 4, 1, 1, 0xffe27a, 1);
        }
        // dizzy stars orbiting the head
        if (dizzy > 0) {
            float a0 = time * 7, al = Math.min(1, dizzy * 2);
            for (int i = 0; i < 3; i++) {
                float a = a0 + (i * TAU) / 3;
                int dx = round(h[0] * k + cos(a) * 5), dy = round((h[1] - 7) * k + sin(a) * 1.6f);
                int col = i == 1 ? 0xffffff : 0xffe27a;
                px.rect(dx, dy, 1, 1, col, al);
                if (sin(time * 14 + i * 2) > 0) { px.rect(dx - 1, dy, 3, 1, col, al); px.rect(dx, dy - 1, 1, 3, col, al); }
            }
        }
        px.touch();
        if (wantGhost) {
            wantGhost = false;
            Pix g = ghostPool[ghostIdx++ % ghostPool.length];
            System.arraycopy(spr.p, 0, g.p, 0, spr.p.length);
            g.tintOpaque(0x8fdcff); g.touch();
            ghosts.add(new Object[]{g, new float[]{sx + scroll * k, sy, 0}});
        }
    }

    private void drawShadow(Pix px, Pix add, float k, float scroll, Env env) {
        int[] sp = rasterize(k, env);
        int sx = sp[0], sy = sp[1];
        float night = 1 - env.pal.light;
        { // a dim red aura, mostly at night
            float[] c = J.get("mid");
            float a = 0.03f + night * 0.09f + sin(time * 2.2f) * 0.01f;
            add.disc(c[0] * k, c[1] * k, 12, 0xb01838, a, true); add.disc(c[0] * k, c[1] * k, 8, 0xc02040, a * 1.2f, true);
            add.touch();
        }
        // smoke wake (drawn over the world, under the body)
        for (int i = 1; i < trail.size(); i++) {
            float f = i / (float) trail.size();
            float[] ta = trail.get(i - 1), tb = trail.get(i);
            float x0 = (ta[0] - scroll) * k, y0 = ta[1] * k, x1 = (tb[0] - scroll) * k, y1 = tb[1] * k;
            int n = Math.max(1, (int) Math.ceil(Math.max(abs(x1 - x0), abs(y1 - y0))));
            for (int j = 0; j < n; j++) { float t = j / (float) n; px.rect(round(lerp(x0, x1, t)), round(lerp(y0, y1, t)) - 1, 1, f > 0.6f ? 3 : 2, 0x1a1030, f * 0.45f); }
        }
        for (float[] p : parts) {
            float f = p[4] / p[5];
            float a = (1 - f) * (f < 0.15f ? f / 0.15f : 1) * 0.75f;
            int s = (int) p[6] + (f > 0.5f ? 1 : 0);
            px.rect(round((p[0] - scroll) * k), round(p[1] * k), s, s, (int) p[7], a);
        }
        for (Object[] g : ghosts) {
            float[] gd = (float[]) g[1];
            px.blit((Pix) g[0], round(gd[0] - scroll * k), (int) gd[1], (1 - gd[2] / 0.25f) * 0.4f, false);
        }
        px.blit(spr, sx, sy);
        px.touch();
        // the eye burns: a tiny additive glint
        if (abs(jSx) > 0.3f) {
            float[] e = J.get("eye");
            add.disc(e[0] * k, e[1] * k + 0.5f, 2.2f, 0xff2a3a, 0.35f + 0.1f * sin(time * 9), true);
            add.touch();
        }
        if (wantGhost) {
            wantGhost = false;
            Pix g = ghostPool[ghostIdx++ % ghostPool.length];
            System.arraycopy(spr.p, 0, g.p, 0, spr.p.length);
            g.tintOpaque(0x4a1028); g.touch();
            ghosts.add(new Object[]{g, new float[]{sx + scroll * k, sy, 0}});
        }
    }

    /** soft light bloom at display resolution (lighting only) */
    public void drawBloom(Display d, float D, float ox, float oy, Env env) {
        if (!hasJ) return;
        float night = 1 - env.pal.light;
        if (shadow) {
            if (abs(jSx) < 0.3f) return;
            float[] e = J.get("eye");
            d.glow(0xff2030, e[0] * D + ox, e[1] * D + oy, (5 + sin(time * 9) * 0.6f) * D, 0.22f + night * 0.3f);
            float[] c = J.get("mid");
            d.glow(0xa01838, c[0] * D + ox, c[1] * D + oy, 18 * D, 0.03f + night * 0.10f);
            return;
        }
        float[] c = J.get("mid");
        float r = (24 + night * 10 + sin(time * 3) * 1.5f) * D;
        d.glow(0x78dcff, c[0] * D + ox, c[1] * D + oy, r, 0.16f + night * 0.24f + env.flash * 0.15f);
    }
}
