package com.aerial.game.core;

import java.util.Random;

/** Small math, random and colour helpers shared by the whole game (no Android dependencies). */
public final class U {
    private U() {}

    public static final float PI = (float) Math.PI, TAU = PI * 2;
    private static final Random R = new Random();

    public static float clamp(float v, float a, float b) { return v < a ? a : (v > b ? b : v); }
    public static int clampi(int v, int a, int b) { return v < a ? a : (v > b ? b : v); }
    public static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    public static float smoothstep(float t) { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    public static float rand() { return R.nextFloat(); }
    public static float rand(float a, float b) { return a + R.nextFloat() * (b - a); }
    public static int randi(int a, int b) { return a + R.nextInt(b - a + 1); }
    public static boolean chance(float p) { return R.nextFloat() < p; }
    public static float damp(float rate, float dt) { return 1 - (float) Math.exp(-rate * dt); }
    public static <T> T pick(T[] a) { return a[R.nextInt(a.length)]; }
    public static float sin(float x) { return (float) Math.sin(x); }
    public static float cos(float x) { return (float) Math.cos(x); }
    public static float abs(float x) { return Math.abs(x); }
    public static float sqrt(float x) { return (float) Math.sqrt(x); }
    public static float pow(float a, float b) { return (float) Math.pow(a, b); }
    public static float exp(float x) { return (float) Math.exp(x); }
    public static float hypot(float a, float b) { return (float) Math.sqrt(a * a + b * b); }
    public static int round(float x) { return (int) Math.floor(x + 0.5f); }
    public static int floor(float x) { return (int) Math.floor(x); }
    public static int ceil(float x) { return (int) Math.ceil(x); }
    public static float sign(float x) { return x > 0 ? 1 : (x < 0 ? -1 : 0); }
    public static float max(float a, float b) { return a > b ? a : b; }
    public static float min(float a, float b) { return a < b ? a : b; }

    public static float wrapAngle(float a) {
        a = (a + PI) % TAU;
        if (a < 0) a += TAU;
        return a - PI;
    }
    /** deterministic pseudo-random value in [0,1) for a number (same formula as the web version) */
    public static float hash(double n) {
        double s = Math.sin(n * 127.1 + 311.7) * 43758.5453;
        return (float) (s - Math.floor(s));
    }

    /** seeded generator (mulberry32) for repeatable scenery */
    public static final class Rng {
        private int a;
        public Rng(int seed) { a = seed; }
        public float next() {
            a = a + 0x6d2b79f5;
            int t = (a ^ (a >>> 15)) * (1 | a);
            t = (t + ((t ^ (t >>> 7)) * (61 | t))) ^ t;
            return ((t ^ (t >>> 14)) & 0xffffffffL) / 4294967296f;
        }
    }

    // ---- easing
    public static float easeInOut(float t) { return t < 0.5f ? 2 * t * t : 1 - (float) Math.pow(-2 * t + 2, 2) / 2; }
    public static float easeOut3(float t) { return 1 - (float) Math.pow(1 - t, 3); }
    public static float easeIn2(float t) { return t * t; }
    public static float easeInOutSine(float t) { return -((float) Math.cos(PI * t) - 1) / 2; }

    // ---- colours: float[3] rgb in 0..255, packed ints are 0xRRGGBB
    public static float[] c(float r, float g, float b) { return new float[]{r, g, b}; }
    public static float[] hex(String h) {
        int v = Integer.parseInt(h.replace("#", ""), 16);
        return new float[]{(v >> 16) & 255, (v >> 8) & 255, v & 255};
    }
    public static float[] mix(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }
    public static float[] mul(float[] a, float[] b) { return new float[]{a[0] * b[0] / 255, a[1] * b[1] / 255, a[2] * b[2] / 255}; }
    public static float[] scale(float[] a, float s) { return new float[]{a[0] * s, a[1] * s, a[2] * s}; }
    public static int rgb(float[] c) {
        return (clampi((int) c[0], 0, 255) << 16) | (clampi((int) c[1], 0, 255) << 8) | clampi((int) c[2], 0, 255);
    }
    public static int rgb(int r, int g, int b) { return (clampi(r, 0, 255) << 16) | (clampi(g, 0, 255) << 8) | clampi(b, 0, 255); }
    public static int hexi(String h) { return Integer.parseInt(h.replace("#", ""), 16); }
}
