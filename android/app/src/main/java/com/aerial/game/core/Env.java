package com.aerial.game.core;

import java.util.ArrayList;
import java.util.Arrays;

import static com.aerial.game.core.U.*;

/**
 * Environment: sky, day/night cycle, weather, parallax layers and scenery.
 * Purely visual — it never touches game mechanics.
 */
public final class Env {
    public static final float BASEY = 404.48f; // ground line in world units

    // weather channels
    public static final int CLOUD = 0, RAIN = 1, SNOW = 2, WIND = 3, STORM = 4, FOG = 5;
    public static final int CALM = 0, WINDY = 1, RAINY = 2, STORMY = 3, SNOWY = 4, MIST = 5;
    private static final float[][] WEATHER = {
        {0.12f, 0, 0, 0.08f, 0, 0},       // calm
        {0.35f, 0, 0, 1, 0, 0},           // windy
        {0.78f, 0.65f, 0, 0.3f, 0, 0.3f}, // rain
        {1, 1, 0, 0.75f, 1, 0.35f},       // storm
        {0.6f, 0, 0.85f, 0.22f, 0, 0.3f}, // snow
        {0.42f, 0, 0, 0.05f, 0, 0.9f},    // mist
    };
    /** weighted transitions: NEXT[from] = {to, weight, to, weight, ...} */
    private static final int[][] NEXT = {
        {WINDY, 3, RAINY, 3, SNOWY, 2, MIST, 2},
        {CALM, 2, RAINY, 3, STORMY, 2, SNOWY, 2},
        {STORMY, 4, CALM, 3, WINDY, 1, MIST, 2},
        {RAINY, 4, WINDY, 2, CALM, 2},
        {CALM, 3, WINDY, 2, MIST, 2, RAINY, 1},
        {CALM, 3, RAINY, 2, SNOWY, 2},
    };

    /** a palette: sky colours, ambient light and lighting strength */
    public static final class Pal {
        public float[] top, mid, hor, amb, mtn, glow, sun;
        public float stars, light, lightRaw;
        Pal(String top, String mid, String hor, String amb, String mtn, String glow, String sun, float stars, float light) {
            this.top = hex(top); this.mid = hex(mid); this.hor = hex(hor); this.amb = hex(amb); this.mtn = hex(mtn);
            this.glow = hex(glow); this.sun = hex(sun); this.stars = stars; this.light = light;
        }
        Pal() {}
    }
    private static final Pal NIGHT = new Pal("#05061a", "#11133c", "#2a2660", "#5a62ae", "#0a0b25", "#9fb4ff", "#fff3d6", 1, 0.12f);
    private static final Pal DAWN1 = new Pal("#191c4e", "#583c88", "#e2788a", "#b089b6", "#261a43", "#ffb0a0", "#ffa070", 0.35f, 0.42f);
    private static final Pal DAWN2 = new Pal("#3a58a8", "#c3789f", "#ffd39c", "#efc4b4", "#3a2d58", "#ffd9a6", "#ffe0b0", 0, 0.75f);
    private static final Pal DAY = new Pal("#2c6ad0", "#6aaeee", "#cdeaff", "#ffffff", "#2b4769", "#fff4d6", "#fffbe8", 0, 1);
    private static final Pal DUSK1 = new Pal("#3a3a8c", "#cf6f8c", "#ffb06c", "#f2b090", "#3a2348", "#ffc080", "#ffb060", 0, 0.75f);
    private static final Pal DUSK2 = new Pal("#1b1a52", "#69397a", "#e8685a", "#ae789a", "#231537", "#ff9070", "#ff7050", 0.3f, 0.42f);
    private static final float[] PAL_T = {0, 0.2f, 0.255f, 0.3f, 0.37f, 0.63f, 0.7f, 0.75f, 0.81f, 1};
    private static final Pal[] PAL_V = {NIGHT, NIGHT, DAWN1, DAWN2, DAY, DAY, DUSK1, DUSK2, NIGHT, NIGHT};

    private static Pal paletteAt(float t) {
        int i = 0;
        while (i < PAL_T.length - 2 && PAL_T[i + 1] <= t) i++;
        Pal a = PAL_V[i], b = PAL_V[i + 1];
        float span = PAL_T[i + 1] - PAL_T[i];
        float f = smoothstep((t - PAL_T[i]) / (span == 0 ? 1 : span));
        Pal o = new Pal();
        o.top = mix(a.top, b.top, f); o.mid = mix(a.mid, b.mid, f); o.hor = mix(a.hor, b.hor, f); o.amb = mix(a.amb, b.amb, f);
        o.mtn = mix(a.mtn, b.mtn, f); o.glow = mix(a.glow, b.glow, f); o.sun = mix(a.sun, b.sun, f);
        o.stars = lerp(a.stars, b.stars, f); o.light = lerp(a.light, b.light, f);
        return o;
    }

    // ---------------------------------------------------------------- parallax layer definitions
    private static final class Layer {
        float f, fog, period; int seed; boolean summit; float snow = -1;
        float base, amp;
        float[][] waves; // {freq, amp, ridged(0/1), phase}
        float[][] peaks; // {u, h, w}
        float[] treeGap, treeH, treeW;
        int P; float[] h; int[][] trees; // {x, h, hw, tier}
        byte[] mat; Pix img; String matKey; float[] sig;
    }
    private static Layer layerDef(float f, float fog, float period, int seed, float base, float amp, float[][] waves, float snow,
                                  float[] gap, float[] th, float[] tw) {
        Layer L = new Layer();
        L.f = f; L.fog = fog; L.period = period; L.seed = seed; L.base = base; L.amp = amp; L.snow = snow;
        L.treeGap = gap; L.treeH = th; L.treeW = tw;
        Rng rng = new Rng(seed);
        if (waves == null) {
            L.summit = true;
            L.peaks = new float[][]{{0.3f, 0.8f, 0.075f}, {0.355f, 0.64f, 0.05f}, {0.235f, 0.56f, 0.06f}, {0.76f, 0.52f, 0.085f}, {0.82f, 0.42f, 0.05f}, {0.55f, 0.3f, 0.09f}};
            waves = new float[][]{{17, 1, 1}, {41, 0.5f, 1}, {83, 0.25f, 0}};
        }
        L.waves = new float[waves.length][];
        for (int i = 0; i < waves.length; i++) L.waves[i] = new float[]{waves[i][0], waves[i][1], waves[i][2], rng.next() * TAU};
        return L;
    }
    private float layerHeight(Layer L, float u) {
        if (L.summit) {
            float h = 0.08f;
            for (float[] p : L.peaks) {
                float d = abs(u - p[0]); d = Math.min(d, 1 - d);
                if (d < p[2]) h = Math.max(h, p[1] * pow(1 - d / p[2], 1.25f));
            }
            float n = 0;
            for (float[] w : L.waves) { float s = sin(u * TAU * w[0] + w[3]); n += w[1] * (w[2] > 0 ? 1 - abs(s) : s); }
            return h + n * 0.025f * (0.4f + h);
        }
        float h = 0, tot = 0;
        for (float[] w : L.waves) { float s = sin(u * TAU * w[0] + w[3]); h += w[1] * (w[2] > 0 ? (1 - abs(s)) * 2 - 1 : s); tot += w[1]; }
        return L.base + (h / tot) * L.amp;
    }

    public static final float[][] CRYSTAL_COLS = {hex("#ff7ad9"), hex("#7ef3ff"), hex("#ffd36e"), hex("#b28bff")};

    public interface Listener { void onThunder(float dist); }

    // ---------------------------------------------------------------- state
    public float cycle = 210, t = rand(0.27f, 0.33f), time = 0;
    public final float[] w = WEATHER[CALM].clone(), wt = WEATHER[CALM].clone();
    public int wType = CALM;
    private float wTimer = rand(24, 34);
    public float windDir = -1, gust = 0;
    private float gustTarget = 0, gustT = 0;
    public float snowCover = 0, flash = 0;
    private float rainMem = 0, rainbow = 0, aurora = 0, boltT = rand(2, 5);
    public Listener listener;
    public float scroll = 0;
    private float lastScroll = 0;
    public Pal pal;
    public boolean lowFx;

    public int pw, ph, gy;
    public float k;
    public int capW, bodyW, capH, groundOff;
    private final Layer[] layers;
    private int layerIdx = 0; private float layerTimer = 0, cloudTimer = 0; private int groundSnowLvl = -1;
    private float[] cloudSig;

    private Pix milky, pillarBody, pillarCap, groundTile, fogBase, fogCv;
    private Pix[] cloudSprites;
    private final float[][][] cloudShapes; // per shape: circles {cx, cy, r}
    private final int[][] cloudSize;       // {w, h}
    private final float[][] stars;         // {x, y, b, tw, ph, big, color}
    private final float[][] clouds;        // {x, y, s, depth, sp, a, vis}
    private final float[][] fireflies;     // {x, y, ph, sp, r}
    private static final float[][] AURORA = new float[64][4];
    private int[] skyRows; private int skyN = 0;

    // particles: plain float arrays, reused
    private final ArrayList<float[]> rain = new ArrayList<>(), snow = new ArrayList<>(), leaves = new ArrayList<>(),
        streaks = new ArrayList<>(), splashes = new ArrayList<>(), birds = new ArrayList<>(), shoot = new ArrayList<>();
    private final ArrayList<float[][]> birdMembers = new ArrayList<>();
    private final ArrayList<Bolt> bolts = new ArrayList<>();
    private static final class Bolt { float[][] pts; ArrayList<float[][]> branches = new ArrayList<>(); float age; boolean near, on = true, triple; }

    /** crystals recorded while drawing pillars: {x, y, h, up(0/1), colorIndex} */
    public float[][] crystals = new float[64][5];
    public int crystalN = 0;
    public float crystalOx = 0;

    static {
        float[][] st = {{0, 160, 90, 255, 0}, {0.45f, 140, 110, 255, 0.55f}, {0.85f, 90, 255, 180, 0.95f}, {1, 120, 255, 200, 0}};
        for (int i = 0; i < 64; i++) {
            float u = (i + 0.5f) / 64;
            int s = 0; while (s < st.length - 2 && st[s + 1][0] <= u) s++;
            float f = (u - st[s][0]) / (st[s + 1][0] - st[s][0]);
            for (int c = 0; c < 4; c++) AURORA[i][c] = lerp(st[s][c + 1], st[s + 1][c + 1], f);
        }
    }

    public Env() {
        layers = new Layer[]{
            layerDef(0.015f, 0.8f, 3000, 11, 0, 0, null, 0.5f, null, null, null),
            layerDef(0.05f, 0.6f, 2600, 23, 0.42f, 0.17f, new float[][]{{2, 1, 1}, {5, 0.55f, 1}, {11, 0.22f, 0}, {23, 0.1f, 0}}, 0.5f, null, null, null),
            layerDef(0.12f, 0.42f, 2400, 37, 0.26f, 0.12f, new float[][]{{3, 1, 0}, {7, 0.6f, 1}, {15, 0.25f, 0}, {37, 0.08f, 0}}, 0.33f, null, null, null),
            layerDef(0.24f, 0.28f, 2400, 51, 0.13f, 0.06f, new float[][]{{2, 1, 0}, {6, 0.5f, 0}, {13, 0.2f, 0}}, -1, new float[]{3, 7}, new float[]{0.05f, 0.1f}, new float[]{0.55f, 0.85f}),
            layerDef(0.46f, 0.16f, 2400, 67, 0.05f, 0.035f, new float[][]{{3, 1, 0}, {9, 0.4f, 0}}, -1, new float[]{2, 6}, new float[]{0.08f, 0.17f}, new float[]{0.5f, 0.75f}),
        };
        float[][] starCols = {{255, 255, 255}, {200, 220, 255}, {255, 230, 210}};
        stars = new float[170][];
        for (int i = 0; i < stars.length; i++) {
            float[] c = pick(starCols);
            stars[i] = new float[]{rand(), pow(rand(), 1.4f) * 0.8f, rand(0.3f, 1), rand(1, 4), rand(0, TAU), chance(0.07f) ? 1 : 0, rgb(c)};
        }
        Rng rng = new Rng(99);
        cloudShapes = new float[10][][];
        cloudSize = new int[10][];
        for (int i = 0; i < 10; i++) {
            int cw = 34 + (int) (rng.next() * 60), ch = 12 + (int) (rng.next() * 12);
            int n = 4 + (int) (rng.next() * 5);
            float[][] circ = new float[n][];
            for (int j = 0; j < n; j++) {
                float cx = cw * (0.15f + 0.7f * (j / (float) (n - 1))) + (rng.next() - 0.5f) * 6;
                float r = ch * (0.35f + rng.next() * 0.45f) * (1 - abs(j / (float) (n - 1) - 0.5f) * 0.7f);
                circ[j] = new float[]{cx, ch - r * 0.9f - 1, r};
            }
            // size the sprite to the circles' real extent (plus a pixel of margin) so no puff gets clipped
            float x0 = 1e9f, y0 = 1e9f, x1 = -1e9f, y1 = -1e9f;
            for (float[] q : circ) { x0 = Math.min(x0, q[0] - q[2]); x1 = Math.max(x1, q[0] + q[2]); y0 = Math.min(y0, q[1] - q[2]); y1 = Math.max(y1, q[1] + q[2]); }
            float sx = 1 - (float) Math.floor(x0), sy = 1 - (float) Math.floor(y0);
            for (float[] q : circ) { q[0] += sx; q[1] += sy; }
            cloudShapes[i] = circ; cloudSize[i] = new int[]{(int) Math.ceil(x1 + sx) + 1, (int) Math.ceil(y1 + sy) + 1};
        }
        clouds = new float[18][];
        for (int i = 0; i < 18; i++) clouds[i] = new float[]{rand(-0.2f, 1.2f), rand(0.04f, 0.42f), i % 10, i % 3 == 0 ? 0 : 1, rand(0.6f, 1.4f), 0, i};
        fireflies = new float[26][];
        for (int i = 0; i < 26; i++) fireflies[i] = new float[]{rand(), rand(0.55f, 0.97f), rand(0, TAU), rand(0.3f, 1), rand(0.6f, 1.2f)};
        pal = computePalette();
    }

    // ---------------------------------------------------------------- size-dependent caches
    public void resize(int pw, int ph, float k) {
        this.pw = pw; this.ph = ph; this.k = k;
        gy = round(BASEY * k);
        for (Layer L : layers) {
            L.P = Math.max(pw + 2, round(L.period * k));
            L.h = new float[L.P];
            for (int x = 0; x < L.P; x++) L.h[x] = layerHeight(L, x / (float) L.P) * gy;
            ArrayList<int[]> trees = new ArrayList<>();
            if (L.treeGap != null) {
                Rng rng = new Rng(L.seed * 7);
                float x = 0;
                while (x < L.P) {
                    float th = (L.treeH[0] + rng.next() * (L.treeH[1] - L.treeH[0])) * gy;
                    int hh = Math.max(4, round(th));
                    int hw = Math.max(2, round(th * (L.treeW[0] + rng.next() * (L.treeW[1] - L.treeW[0])) * 0.5f));
                    int tier = 3 + (int) (rng.next() * 3);
                    rng.next();
                    trees.add(new int[]{(int) Math.floor(x), hh, hw, tier});
                    x += L.treeGap[0] + rng.next() * (L.treeGap[1] - L.treeGap[0]) * (1 + rng.next() * 2) * Math.max(1, gy / 200f);
                }
            }
            L.trees = trees.toArray(new int[0][]);
            L.mat = null; L.img = new Pix(L.P, gy + 4); L.matKey = null; L.sig = null;
            renderLayer(L);
        }
        // milky way
        milky = new Pix(pw, gy);
        Rng rng = new Rng(5);
        for (int i = 0; i < pw * 3; i++) {
            float u = rng.next();
            float x = u * pw, cy = gy * (0.62f - u * 0.5f) + (rng.next() - 0.5f) * gy * 0.22f * (0.4f + rng.next());
            int col = rgb(200 + (int) (rng.next() * 55), 190 + (int) (rng.next() * 50), 255);
            milky.set((int) x, (int) cy, col, rng.next() * 0.5f);
        }
        for (int i = 0; i < 40; i++) {
            float u = rng.next(), x = u * pw, cy = gy * (0.62f - u * 0.5f) + (rng.next() - 0.5f) * gy * 0.1f;
            float r = 6 + rng.next() * 18;
            milky.radial(x, cy, r, 0xaa96ff, 0.06f + rng.next() * 0.06f);
        }
        // fog strip
        fogBase = new Pix(256, 48); fogCv = new Pix(256, 48);
        Rng frng = new Rng(17);
        for (int i = 0; i < 60; i++) {
            float x = frng.next() * 256, y = 14 + frng.next() * 22, r = 8 + frng.next() * 20;
            for (int ox = -256; ox <= 256; ox += 256) fogBase.radial(x + ox, y, r, 0xffffff, 0.32f);
        }
        cloudSprites = new Pix[cloudShapes.length];
        for (int i = 0; i < cloudShapes.length; i++) cloudSprites[i] = new Pix(cloudSize[i][0], cloudSize[i][1]);
        renderClouds();
        renderFog();
        buildPillarSprites();
        groundSnowLvl = -1;
        buildGroundTile();
        skyRows = new int[ph]; skyN = 0;
    }

    public float lightDir() {
        if (t > 0.2f && t < 0.8f) return t < 0.5f ? -1 : 1;
        float u = (t + 0.5f) % 1;
        return u < 0.5f ? -1 : 1;
    }

    // Layer geometry is rasterized once into a material map; re-lighting for the time of day is
    // then a cheap per-pixel palette lookup instead of re-drawing the shapes.
    private void buildLayerMat(Layer L) {
        int P = L.P, Hh = gy + 4;
        float[] H = L.h;
        float ld = lightDir();
        if (L.mat == null || L.mat.length != P * Hh) L.mat = new byte[P * Hh];
        byte[] mat = L.mat;
        Arrays.fill(mat, (byte) 0);
        for (int x = 0; x < P; x++) { int top = round(gy - H[x]); col(mat, P, Hh, x, top, Hh - top, 1); }
        for (int x = 0; x < P; x++) {
            float s = H[(x + 2) % P] - H[(x - 2 + P) % P];
            int top = round(gy - H[x]);
            float depth = Math.min(H[x] * 0.5f, 3 + abs(s) * 6);
            if (s * -ld > 0.25f) col(mat, P, Hh, x, top, round(depth), 3);
            else if (s * -ld < -0.25f) col(mat, P, Hh, x, top + 1, round(H[x] * 0.9f), 2);
        }
        if (L.snow >= 0) {
            float snowLine = L.snow * gy * (1 - snowCover * 0.35f);
            for (int x = 0; x < P; x++) {
                if (H[x] > snowLine) {
                    int top = round(gy - H[x]);
                    float jag = 2 + hash(x * 0.37 + L.seed) * 3;
                    int d = round(Math.min((H[x] - snowLine) * 0.7f + jag, H[x]));
                    float s = H[(x + 2) % P] - H[(x - 2 + P) % P];
                    col(mat, P, Hh, x, top, d, s * -ld > -0.1f ? 5 : 4);
                }
            }
        }
        for (int[] t : L.trees) {
            int bx = t[0], th = t[1], hw = t[2], tierN = t[3];
            int by = round(gy - H[bx % P]) + 2, top = by - th;
            int tierLen = Math.max(2, th / tierN);
            for (int r = 0; r < th; r++) {
                float rel = r / (float) th, tier = (r % tierLen) / (float) tierLen;
                int half = round((rel * 0.7f + tier * 0.45f) * hw);
                int y = top + r;
                if (snowCover > 0.15f && tier < 0.34f && hash(bx + r) < snowCover) { row(mat, P, Hh, bx - half, y, half * 2 + 1, 8); continue; }
                row(mat, P, Hh, bx - half, y, half * 2 + 1, 6);
                if (half > 0) row(mat, P, Hh, ld < 0 ? bx - half : bx + half, y, 1, 7);
            }
            col(mat, P, Hh, bx, by - 1, 3, 6);
        }
    }
    private static void col(byte[] mat, int P, int Hh, int x, int y0, int h, int m) {
        if (x < 0 || x >= P) return;
        int a = Math.max(0, y0), b = Math.min(Hh, y0 + h);
        for (int y = a; y < b; y++) mat[y * P + x] = (byte) m;
    }
    private static void row(byte[] mat, int P, int Hh, int x0, int y, int w, int m) {
        if (y < 0 || y >= Hh) return;
        int a = Math.max(0, x0), b = Math.min(P, x0 + w);
        for (int x = a; x < b; x++) mat[y * P + x] = (byte) m;
    }

    private void renderLayer(Layer L) {
        int P = L.P, Hh = gy + 4;
        String key = lightDir() + "|" + round(snowCover * 24);
        if (!key.equals(L.matKey) || L.mat == null) { buildLayerMat(L); L.matKey = key; }
        float fog = clamp(L.fog + w[FOG] * 0.3f * (1 - L.fog), 0, 0.95f);
        float[] base = mix(pal.mtn, pal.hor, fog);
        float[] lit = mix(base, pal.glow, 0.18f * pal.light + 0.06f);
        float[] shade = mix(base, pal.mtn, 0.22f * (1 - fog));
        float[] snowLit = mix(mul(c(244, 248, 255), pal.amb), pal.hor, fog * 0.65f);
        float[] snowShade = mix(snowLit, base, 0.35f);
        float[] tc = mix(base, pal.mtn, 0.35f);
        float[] tl = mix(tc, pal.glow, 0.12f * pal.light + 0.04f);
        float[][] mats = {null, base, shade, lit, snowShade, snowLit, tc, tl, snowLit};
        int bands = 5;
        int[] y0s = new int[bands]; float[] as = new float[bands];
        for (int i = 0; i < bands; i++) { y0s[i] = round(gy - (gy * 0.32f) * (1 - i / (float) bands)); as[i] = (0.03f + 0.035f * i) * (0.4f + fog); }
        int[] lut = new int[9];
        int[] px = L.img.p;
        byte[] mat = L.mat;
        int lastBand = -2;
        for (int y = 0; y < Hh; y++) {
            int nb = -1; for (int i = 0; i < bands; i++) if (y >= y0s[i]) nb = i;
            if (nb != lastBand) {
                lastBand = nb;
                for (int m = 1; m < 9; m++) {
                    float[] cc = mats[m];
                    for (int i = 0; i <= nb; i++) cc = mix(cc, pal.hor, as[i]);
                    lut[m] = 0xff000000 | rgb(cc);
                }
            }
            int o = y * P;
            for (int x = 0; x < P; x++) { int m = mat[o + x]; px[o + x] = m != 0 ? lut[m] : 0; }
        }
        L.img.touch();
    }

    private void renderClouds() {
        float c = w[CLOUD];
        float[] gray = mix(c(60, 64, 82), c(170, 176, 190), pal.light);
        float[] lit = mix(mul(c(255, 255, 255), pal.amb), pal.glow, 0.3f);
        lit = mix(lit, gray, c * 0.6f);
        float[] mid = mix(lit, pal.mid, 0.3f);
        float[] shade = mix(mix(lit, pal.top, 0.5f), gray, c * 0.4f);
        int[] cl = {0xff000000 | rgb(lit), 0xff000000 | rgb(mid), 0xff000000 | rgb(shade)};
        for (int i = 0; i < cloudShapes.length; i++) {
            Pix s = cloudSprites[i];
            float[][] circ = cloudShapes[i];
            for (int y = 0; y < s.h; y++) for (int x = 0; x < s.w; x++) {
                int v = 0;
                if (inside(circ, x + 0.5f, y + 0.5f)) {
                    v = cl[1];
                    if (!inside(circ, x + 0.5f, y - 1.5f)) v = cl[0];
                    else if (!inside(circ, x + 0.5f, y + 3.5f) || y > s.h - 4) v = cl[2];
                }
                s.p[y * s.w + x] = v;
            }
            s.touch();
        }
    }
    private static boolean inside(float[][] circ, float x, float y) {
        for (float[] q : circ) { float dx = x - q[0], dy = y - q[1]; if (dx * dx + dy * dy <= q[2] * q[2]) return true; }
        return false;
    }
    private void renderFog() {
        System.arraycopy(fogBase.p, 0, fogCv.p, 0, fogBase.p.length);
        fogCv.tintOpaque(rgb(mix(pal.hor, mul(c(230, 235, 245), pal.amb), 0.4f)));
        fogCv.touch();
    }

    private void buildPillarSprites() {
        capW = round(52 * k); bodyW = round(46 * k); capH = round(24 * k);
        int bw = bodyW, H = ph + 64;
        Pix b = new Pix(bw, H);
        float[] stone = hex("#5b5f8f"), stoneL = hex("#8186b8"), stoneD = hex("#3a3d66"), joint = hex("#24264a");
        int moss = hexi("#4f9a64"), mossL = hexi("#86cf72");
        Rng rng = new Rng(3);
        int y = 0, row = 0;
        while (y < H) {
            int bh = 7 + (int) (rng.next() * 6);
            int off = row % 2 == 1 ? (int) (bw * 0.45f) : 0;
            for (int x = 0; x < bw; x++) {
                int edge = x < 2 ? 1 : (x >= bw - 3 ? -1 : 0);
                float[] cc = edge > 0 ? stoneL : (edge < 0 ? stoneD : mix(stone, stoneL, rng.next() < 0.1f ? 0.25f : 0));
                b.rect(x, y, 1, bh, rgb(cc), 1);
            }
            b.rect(0, y + bh - 1, bw, 1, rgb(joint), 1);
            b.rect(2, y, bw - 5, 1, rgb(mix(stone, stoneL, 0.45f)), 1);
            int jx = (off + bw / 2) % bw; b.rect(jx, y, 1, bh - 1, rgb(joint), 1);
            for (int i = 0; i < 3; i++) b.rect(2 + (int) (rng.next() * (bw - 5)), y + 1 + (int) (rng.next() * (bh - 2)), 1 + (int) (rng.next() * 2), 1, rgb(stoneD), 1);
            if (rng.next() < 0.28f) {
                int mx = (int) (rng.next() * (bw - 6)), mw = 3 + (int) (rng.next() * 6);
                b.rect(mx, y, mw, 2 + (int) (rng.next() * 2), moss, 1);
                b.rect(mx + 1, y, mw - 2, 1, mossL, 1);
                for (int j = 0; j < mw; j += 2) if (rng.next() < 0.6f) b.rect(mx + j, y + 2, 1, 1 + (int) (rng.next() * 3), moss, 1);
            }
            y += bh; row++;
        }
        pillarBody = b;
        int cw = capW, ch = capH;
        Pix cp = new Pix(cw, ch);
        cp.rect(0, 0, cw, ch, rgb(stone), 1);
        cp.rect(0, 0, cw, 2, rgb(stoneL), 1); cp.rect(0, 0, 2, ch, rgb(stoneL), 1);
        cp.rect(cw - 3, 0, 3, ch, rgb(stoneD), 1); cp.rect(0, ch - 2, cw, 2, rgb(stoneD), 1);
        cp.rect(0, ch - 1, cw, 1, rgb(joint), 1); cp.rect(0, ch / 2, cw, 1, rgb(joint), 1);
        for (int i = 0; i < 6; i++) cp.rect(3 + (int) (rng.next() * (cw - 7)), 2 + (int) (rng.next() * (ch - 4)), 2, 1, rgb(stoneD), 1);
        int rx = cw / 2 - 2, ry = ch / 4 - 1;
        cp.rect(rx, ry, 5, 1, rgb(joint), 1); cp.rect(rx + 2, ry - 1, 1, 3, rgb(joint), 1); cp.rect(rx + 1, ry + ch / 2, 3, 1, rgb(joint), 1);
        pillarCap = cp;
    }

    private void buildGroundTile() {
        int lvl = round(snowCover * 4);
        if (lvl == groundSnowLvl) return;
        groundSnowLvl = lvl;
        int TW = 96, gh = ph - gy + 8;
        Pix g = new Pix(TW, gh);
        Rng rng = new Rng(8);
        String[] dirt = {"#6b4636", "#573629", "#432820", "#2e1b1c", "#221419"};
        int off = 6, total = gh - off;
        for (int i = 0; i < dirt.length; i++) {
            int y0 = off + (int) Math.floor(total * (i / (float) dirt.length) * 0.9f + (i > 0 ? 4 : 0));
            g.rect(0, y0, TW, gh - y0, hexi(dirt[i]), 1);
        }
        for (int i = 0; i < 70; i++) {
            int x = (int) (rng.next() * TW), y = off + 6 + (int) (rng.next() * (total - 6));
            int cc = rng.next() < 0.5f ? 0x8a7468 : 0x3a2420;
            g.rect(x, y, 1 + (int) (rng.next() * 3), 1, cc, 1);
        }
        for (int i = 0; i < 5; i++) {
            int x = (int) (rng.next() * TW), y = off + 4;
            for (int j = 0; j < 8; j++) { g.rect((x + TW) % TW, y, 1, 1, 0x7d5a44, 1); x += rng.next() < 0.5f ? -1 : 1; y += 1; }
        }
        int grass = 0x4f9a52, grassL = 0x8fd36e, grassD = 0x2f6a43;
        g.rect(0, off, TW, 5, grassD, 1);
        g.rect(0, off, TW, 3, grass, 1);
        g.rect(0, off, TW, 1, grassL, 1);
        for (int x = 0; x < TW; x++) {
            if (rng.next() < 0.45f) { int hh = 1 + (int) (rng.next() * 4); g.rect(x, off - hh, 1, hh, rng.next() < 0.5f ? grass : grassL, 1); }
            if (rng.next() < 0.3f) g.rect(x, off + 5, 1, 1 + (int) (rng.next() * 2), grassD, 1);
        }
        int[] flowers = {0xff8fb8, 0xffe27a, 0xb9a2ff, 0xffffff};
        for (int i = 0; i < 6; i++) g.rect((int) (rng.next() * TW), off - 3, 1, 1, flowers[randi(0, 3)], 1);
        if (lvl > 0) {
            int depth = lvl + 1;
            for (int x = 0; x < TW; x++) {
                int d = depth + (hash(x * 1.7) < 0.3f ? 1 : 0);
                for (int yy = 0; yy < off; yy++) g.p[yy * TW + x] = 0;
                int sy = off - (int) Math.ceil(lvl / 2.0);
                g.rect(x, sy, 1, d, 0xeef4ff, 1);
                g.rect(x, sy + d, 1, 1, 0xb8c4e6, 1);
            }
        }
        groundTile = g; groundOff = off;
    }

    // ---------------------------------------------------------------- weather
    public void setWeather(int type) {
        wType = type;
        System.arraycopy(WEATHER[type], 0, wt, 0, 6);
        wTimer = rand(28, 46);
        if (type == WINDY || type == STORMY) windDir = chance(0.75f) ? -1 : 1;
    }
    private void nextWeather() {
        int[] opts = NEXT[wType];
        int tot = 0; for (int i = 1; i < opts.length; i += 2) tot += opts[i];
        float r = rand() * tot;
        for (int i = 0; i < opts.length; i += 2) { r -= opts[i + 1]; if (r <= 0) { setWeather(opts[i]); return; } }
        setWeather(opts[opts.length - 2]);
    }
    private Pal computePalette() {
        Pal p = paletteAt(t);
        float c = w[CLOUD];
        float[] gray = mix(hex("#272a3c"), hex("#97a0b4"), p.light);
        p.top = mix(p.top, scale(gray, 0.75f), c * 0.72f);
        p.mid = mix(p.mid, gray, c * 0.66f);
        p.hor = mix(p.hor, mix(gray, c(255, 255, 255), 0.12f), c * 0.6f);
        p.mtn = mix(p.mtn, scale(gray, 0.45f), c * 0.3f);
        float[] amb0 = p.amb;
        p.amb = mix(amb0, scale(amb0, 0.72f), c * 0.6f);
        if (w[SNOW] > 0) p.amb = mix(p.amb, c(235, 240, 255), w[SNOW] * 0.15f);
        p.stars = p.stars * (1 - c * 0.95f);
        p.lightRaw = p.light;
        p.light = p.light * (1 - c * 0.35f);
        return p;
    }
    private float[] paletteSig() {
        Pal p = pal;
        return new float[]{p.mtn[0], p.mtn[1], p.mtn[2], p.hor[0], p.hor[1], p.hor[2], p.glow[0], p.glow[1], p.glow[2],
            p.amb[0], p.amb[1], p.amb[2], p.mid[0], p.mid[1], p.mid[2], p.top[0], p.top[1], p.top[2],
            p.light * 255, w[FOG] * 255, w[CLOUD] * 255, snowCover * 255, lightDir() * 1000};
    }
    private static float sigDiff(float[] a, float[] b) { float m = 0; for (int i = 0; i < a.length; i++) m = Math.max(m, abs(a[i] - b[i])); return m; }
    /** ambient multiply colour for the foreground scenery */
    public float[] litColor() {
        float[] a = pal.amb;
        a = mix(a, scale(a, 0.8f), w[RAIN] * 0.4f);
        if (flash > 0) a = mix(a, c(240, 236, 255), clamp(flash, 0, 1) * 0.85f);
        return a;
    }

    // ---------------------------------------------------------------- update
    public void update(float dt, float scrollNow) {
        time += dt;
        t = (t + dt / cycle) % 1;
        float dScroll = scrollNow - lastScroll; lastScroll = scrollNow; scroll = scrollNow;
        wTimer -= dt;
        if (wTimer <= 0) nextWeather();
        float wr = damp(1 / 6f, dt);
        for (int i = 0; i < 6; i++) w[i] += (wt[i] - w[i]) * wr;
        gustT -= dt;
        if (gustT <= 0) { gustTarget = rand() * w[WIND]; gustT = rand(1.2f, 4); }
        gust += (gustTarget - gust) * damp(1.2f, dt);
        if (w[SNOW] > 0.3f) snowCover = Math.min(1, snowCover + dt * 0.025f * w[SNOW]);
        else snowCover = Math.max(0, snowCover - dt * (0.008f + w[RAIN] * 0.03f));
        if (w[RAIN] > 0.45f) rainMem = 1; else rainMem = Math.max(0, rainMem - dt / 45);
        pal = computePalette();
        float rbT = (w[RAIN] < 0.15f && rainMem > 0.25f && pal.lightRaw > 0.6f && w[CLOUD] < 0.55f) ? 1 : 0;
        rainbow += (rbT - rainbow) * damp(0.25f, dt);
        float auT = (pal.lightRaw < 0.3f && w[CLOUD] < 0.7f && w[RAIN] < 0.15f) ? 1 : 0;
        aurora += (auT - aurora) * damp(0.2f, dt);
        // lightning
        if (w[STORM] > 0.35f) {
            boltT -= dt * w[STORM];
            if (boltT <= 0) { makeBolt(); boltT = rand(2.2f, 7); }
        }
        float fl = 0;
        for (int i = bolts.size() - 1; i >= 0; i--) {
            Bolt b = bolts.get(i); b.age += dt;
            float a = b.age;
            b.on = a < 0.07f || (a > 0.11f && a < 0.17f) || (a > 0.24f && a < 0.33f && b.triple);
            if (b.on) fl = Math.max(fl, b.near ? 1 : 0.5f);
            if (a > 0.45f) bolts.remove(i);
        }
        flash = Math.max(fl, flash * exp(-dt * 9));
        // re-light cached layers only when the light has visibly moved; one job per frame
        layerTimer -= dt;
        if (layerTimer <= 0) {
            layerTimer = 0.1f;
            float[] sig = paletteSig();
            for (int n = 0; n < layers.length; n++) {
                Layer L = layers[layerIdx++ % layers.length];
                if (L.sig == null || sigDiff(L.sig, sig) > 2.5f) { renderLayer(L); L.sig = sig; break; }
            }
        }
        cloudTimer -= dt;
        if (cloudTimer <= 0) {
            cloudTimer = 0.5f;
            float[] sig = paletteSig();
            if (cloudSig == null || sigDiff(cloudSig, sig) > 3) { renderClouds(); renderFog(); cloudSig = sig; }
            buildGroundTile();
        }
        float sPx = dScroll * k;
        float wx = windDir * w[WIND];
        // rain: {x, y, vx, vy, len, f, front, floor}
        int rainN = round(w[RAIN] * 420 * (pw / 260f));
        while (rain.size() < rainN) rain.add(newDrop(new float[8], true));
        while (rain.size() > rainN) rain.remove(rain.size() - 1);
        for (float[] d : rain) {
            d[0] += (d[2] + wx * 140 * d[5]) * dt - sPx * d[5];
            d[1] += d[3] * dt;
            if (d[1] > d[7]) {
                if (d[6] > 0 || chance(0.5f)) splashes.add(new float[]{d[0], d[7], 0, d[6]});
                newDrop(d, false);
            }
            if (d[0] < -20) d[0] += pw + 40; else if (d[0] > pw + 20) d[0] -= pw + 40;
        }
        for (int i = splashes.size() - 1; i >= 0; i--) { float[] s = splashes.get(i); s[2] += dt; if (s[2] > 0.18f) splashes.remove(i); }
        while (splashes.size() > 300) splashes.remove(0);
        // snow: {x, y, vy, f, front, size, ph, ws, floor}
        int snowN = round(w[SNOW] * 320 * (pw / 260f));
        while (snow.size() < snowN) snow.add(newFlake(new float[9], true));
        while (snow.size() > snowN) snow.remove(snow.size() - 1);
        for (float[] f : snow) {
            f[0] += (wx * 70 * f[3] + sin(time * f[7] + f[6]) * 9 * f[3]) * dt - sPx * f[3] * 0.8f;
            f[1] += f[2] * dt;
            if (f[1] > f[8]) newFlake(f, false);
            if (f[0] < -10) f[0] += pw + 20; else if (f[0] > pw + 10) f[0] -= pw + 20;
        }
        // leaves: {x, y, f, front, rot, spin, ph, color}
        int leafN = round(clamp((w[WIND] - 0.45f) * 2, 0, 1) * 40);
        while (leaves.size() < leafN) leaves.add(newLeaf(new float[8], true));
        while (leaves.size() > leafN) leaves.remove(leaves.size() - 1);
        for (float[] l : leaves) {
            l[0] += (wx * (150 + gust * 140) * l[2]) * dt - sPx * l[2] + sin(time * 3 + l[6]) * 0.3f;
            l[1] += (18 + sin(time * 2.3f + l[6]) * 30) * dt;
            l[4] += dt * l[5];
            if (l[1] > gy + 10 || l[0] < -20 || l[0] > pw + 20) newLeaf(l, false);
        }
        // wind streaks: {x, y, len, sp, life, front}
        int stN = round(clamp(w[WIND] - 0.3f, 0, 1) * 30 + gust * 10);
        while (streaks.size() < stN) streaks.add(newStreak(new float[6], true));
        while (streaks.size() > stN) streaks.remove(streaks.size() - 1);
        for (float[] s : streaks) {
            s[0] += (windDir * s[3] * (0.8f + gust)) * dt - sPx * 0.6f;
            s[4] -= dt;
            if (s[4] <= 0 || s[0] < -s[2] - 10 || s[0] > pw + s[2] + 10) newStreak(s, false);
        }
        // clouds: {x, y, s, depth, sp, a, vis}
        int visN = 4 + round(w[CLOUD] * 14);
        for (float[] cl : clouds) {
            float f = cl[3] > 0 ? 0.09f : 0.03f;
            cl[0] += (-sPx * f + windDir * (3 + w[WIND] * 26) * cl[4] * dt * (cl[3] > 0 ? 1 : 0.5f)) / pw;
            float sw = cloudSize[(int) cl[2]][0] / (float) pw;
            if (cl[0] < -sw - 0.05f) { cl[0] = 1.05f + rand() * 0.2f; cl[1] = rand(0.04f, 0.42f); }
            if (cl[0] > 1.3f) cl[0] = -sw - 0.04f;
            float target = cl[6] < visN ? 1 : 0;
            cl[5] += (target - cl[5]) * damp(0.4f, dt);
        }
        // birds: {x, y, vx, f}
        if (pal.lightRaw > 0.55f && w[RAIN] < 0.15f && w[STORM] < 0.1f && w[SNOW] < 0.4f) {
            birdT -= dt;
            if (birdT <= 0) {
                int n = randi(3, 7); float dir = chance(0.5f) ? -1 : 1, y = rand(0.15f, 0.45f) * gy;
                float[][] members = new float[n][];
                for (int i = 0; i < n; i++) members[i] = new float[]{i * rand(5, 8) * dir, abs(i - n / 2f) * rand(2, 4) - 4, rand(0, TAU)};
                birds.add(new float[]{dir < 0 ? pw + 20 : -40, y, dir * rand(12, 22), rand(0.1f, 0.3f)});
                birdMembers.add(members);
                birdT = rand(6, 16);
            }
        }
        for (int i = birds.size() - 1; i >= 0; i--) {
            float[] b = birds.get(i);
            b[0] += b[2] * dt - sPx * b[3]; b[1] += sin(time + i) * 3 * dt;
            if (b[0] < -80 || b[0] > pw + 80) { birds.remove(i); birdMembers.remove(i); }
        }
        // shooting stars: {x, y, vx, vy, life, max}
        if (pal.stars > 0.5f) {
            shootT -= dt;
            if (shootT <= 0) {
                shoot.add(new float[]{rand(0.2f, 1.1f) * pw, rand(0.02f, 0.3f) * gy, -rand(120, 220), rand(30, 70), 0, rand(0.5f, 1)});
                shootT = rand(2.5f, 9);
                if (chance(0.25f)) shootT = 0.3f;
            }
        }
        for (int i = shoot.size() - 1; i >= 0; i--) {
            float[] s = shoot.get(i); s[4] += dt; s[0] += s[2] * dt; s[1] += s[3] * dt;
            if (s[4] > s[5]) shoot.remove(i);
        }
    }
    private float birdT = rand(3, 8), shootT = rand(4, 10);

    private float[] newDrop(float[] d, boolean init) {
        boolean front = chance(0.35f);
        float f = front ? rand(1, 1.3f) : rand(0.4f, 0.8f);
        d[0] = rand(-20, pw + 20); d[1] = init ? rand(-20, gy) : rand(-40, -5);
        d[2] = -20 * f; d[3] = (front ? 470 : 300) * rand(0.9f, 1.15f); d[4] = front ? randi(5, 8) : randi(3, 5);
        d[5] = f; d[6] = front ? 1 : 0; d[7] = front ? gy + rand(0, ph - gy) : gy * rand(0.85f, 1);
        return d;
    }
    private float[] newFlake(float[] s, boolean init) {
        boolean front = chance(0.3f);
        float f = front ? rand(1, 1.4f) : rand(0.3f, 0.8f);
        s[0] = rand(-10, pw + 10); s[1] = init ? rand(-10, ph) : rand(-20, -2); s[2] = (front ? 34 : 18) * rand(0.7f, 1.3f);
        s[3] = f; s[4] = front ? 1 : 0; s[5] = front ? (chance(0.5f) ? 2 : 1) : 1; s[6] = rand(0, TAU); s[7] = rand(0.8f, 2);
        s[8] = front ? ph + 4 : gy * rand(0.8f, 1.02f);
        return s;
    }
    private static final int[] LEAF_COLS = {0xe88040, 0xf6be4c, 0xb4d660, 0xde5454};
    private float[] newLeaf(float[] l, boolean init) {
        boolean front = chance(0.4f);
        l[0] = init ? rand(0, pw) : (windDir < 0 ? pw + rand(2, 20) : rand(-20, -2)); l[1] = rand(-10, gy * 0.9f);
        l[2] = front ? rand(1, 1.3f) : rand(0.5f, 0.8f); l[3] = front ? 1 : 0; l[4] = rand(0, TAU); l[5] = rand(-8, 8);
        l[6] = rand(0, TAU); l[7] = LEAF_COLS[randi(0, 3)];
        return l;
    }
    private float[] newStreak(float[] s, boolean init) {
        s[0] = init ? rand(0, pw) : (windDir < 0 ? pw + rand(0, 40) : rand(-60, -10)); s[1] = rand(0.05f, 1) * gy;
        s[2] = randi(8, 26); s[3] = rand(220, 380); s[4] = rand(0.4f, 1.4f); s[5] = chance(0.5f) ? 1 : 0;
        return s;
    }
    private void makeBolt() {
        boolean near = chance(0.4f);
        float x0 = rand(0.1f, 0.9f) * pw, yEnd = near ? gy : gy * rand(0.45f, 0.8f);
        ArrayList<float[]> pts = new ArrayList<>();
        pts.add(new float[]{x0, -2});
        float x = x0, y = -2;
        while (y < yEnd) { y += rand(4, 10); x += rand(-7, 7); pts.add(new float[]{x, Math.min(y, yEnd)}); }
        Bolt b = new Bolt();
        b.pts = pts.toArray(new float[0][]);
        int nb = randi(1, 4);
        for (int i = 0; i < nb; i++) {
            int si = randi(2, Math.max(2, b.pts.length - 3));
            if (si >= b.pts.length) continue;
            float[] s = b.pts[si];
            int n = randi(3, 7);
            float[][] br = new float[n + 1][];
            br[0] = new float[]{s[0], s[1]};
            float bx = s[0], by = s[1], dir = chance(0.5f) ? -1 : 1;
            for (int j = 1; j <= n; j++) { by += rand(3, 8); bx += dir * rand(2, 8); br[j] = new float[]{bx, by}; }
            b.branches.add(br);
        }
        b.near = near; b.triple = chance(0.5f);
        bolts.add(b);
        if (listener != null) listener.onThunder(near ? rand(0.05f, 0.3f) : rand(0.45f, 1));
    }

    // ---------------------------------------------------------------- drawing (pixel buffers)
    public float[] sunPos() {
        float u = (t - 0.2f) / 0.6f;
        return new float[]{u, pw * (0.06f + 0.88f * u), gy * (0.98f - 0.82f * sin(PI * clamp(u, 0, 1)))};
    }
    public float[] moonPos() {
        float u = (((t + 0.5f) % 1) - 0.2f) / 0.6f;
        return new float[]{u, pw * (0.06f + 0.88f * u), gy * (0.98f - 0.78f * sin(PI * clamp(u, 0, 1)))};
    }

    public void drawBack(Pix px) {
        float T = time;
        // banded sky, recomputed every few frames (the palette drifts slowly)
        if (--skyN <= 0) {
            skyN = 6;
            int bands = 28;
            for (int i = 0; i < bands; i++) {
                float f = i / (float) (bands - 1);
                float[] cc = f < 0.55f ? mix(pal.top, pal.mid, f / 0.55f) : mix(pal.mid, pal.hor, (f - 0.55f) / 0.45f);
                int y0 = (gy * i) / bands, y1 = (gy * (i + 1)) / bands;
                int v = 0xff000000 | rgb(cc);
                for (int y = y0; y <= y1 && y < ph; y++) skyRows[y] = v;
            }
            int hv = 0xff000000 | rgb(pal.hor);
            for (int y = gy; y < ph; y++) skyRows[y] = hv;
        }
        for (int y = 0; y < ph; y++) Arrays.fill(px.p, y * pw, y * pw + pw, skyRows[y]);
        // stars & milky way
        if (pal.stars > 0.01f) {
            px.blit(milky, 0, 0, pal.stars * 0.75f, false);
            for (float[] s : stars) {
                float a = pal.stars * s[2] * (0.55f + 0.45f * sin(T * s[3] + s[4]));
                if (a < 0.03f) continue;
                int x = round(((s[0] - scroll * 0.00002f) % 1 + 1) % 1 * pw), y = round(s[1] * gy);
                int col = (int) s[6];
                px.set(x, y, col, a);
                if (s[5] > 0 && a > 0.5f) { px.rect(x - 1, y, 3, 1, col, a * 0.5f); px.rect(x, y - 1, 1, 3, col, a * 0.5f); }
            }
            for (float[] s : shoot) {
                float a = sin((s[4] / s[5]) * PI) * pal.stars;
                for (int i = 0; i < 14; i++) px.set(round(s[0] - (s[2] * i) / 60), round(s[1] - (s[3] * i) / 60), 0xffffff, a * (1 - i / 14f));
            }
        }
        // aurora
        if (aurora > 0.02f) {
            for (int r = 0; r < 2; r++) {
                for (int x = 0; x < pw; x++) {
                    float y = gy * (0.12f + r * 0.1f) + sin(x * 0.021f + T * 0.4f + r * 2) * 10 + sin(x * 0.006f - T * 0.15f + r) * 22;
                    float len = 26 + sin(x * 0.05f + T * 0.9f + r) * 12 + sin(x * 0.13f - T * 1.7f) * 5;
                    float a = aurora * (0.25f + 0.2f * sin(x * 0.03f - T * 1.3f + r * 3)) * (r > 0 ? 0.7f : 1);
                    if (a <= 0.01f) continue;
                    int y0 = round(y), n = round(len);
                    for (int j = 0; j < n; j++) {
                        float[] g = AURORA[Math.min(63, j * 64 / Math.max(1, n))];
                        px.rect(x, y0 + j, 1, 1, rgb((int) g[0], (int) g[1], (int) g[2]), a * g[3], true);
                    }
                }
            }
        }
        // sun & moon
        float[] sun = sunPos();
        if (sun[0] > -0.05f && sun[0] < 1.05f) {
            float vis = 1 - w[CLOUD] * 0.75f;
            int R = Math.max(4, round(9 * k * 2));
            int gc = rgb(pal.glow);
            float[][] rings = {{4.2f, 0.05f}, {3, 0.08f}, {2.1f, 0.12f}, {1.5f, 0.2f}};
            for (float[] rg : rings) px.disc(sun[1], sun[2], R * rg[0], gc, rg[1] * vis, false);
            px.disc(sun[1], sun[2], R, rgb(pal.sun), vis, false);
            px.disc(sun[1] - R * 0.25f, sun[2] - R * 0.25f, R * 0.55f, rgb(mix(pal.sun, c(255, 255, 255), 0.6f)), vis, false);
        }
        float[] moon = moonPos();
        if (moon[0] > -0.05f && moon[0] < 1.05f) {
            float vis = 1 - w[CLOUD] * 0.8f;
            int R = Math.max(3, round(7 * k * 2));
            float[][] rings = {{3.2f, 0.04f}, {2.2f, 0.07f}, {1.5f, 0.12f}};
            for (float[] rg : rings) px.disc(moon[1], moon[2], R * rg[0], 0xb8c6ff, rg[1] * vis, false);
            px.disc(moon[1], moon[2], R, 0xeef0ff, vis, false);
            px.rect(round(moon[1] - R * 0.4f), round(moon[2] - R * 0.2f), 2, 2, 0xc4c9ec, vis, false);
            px.rect(round(moon[1] + R * 0.2f), round(moon[2] + R * 0.3f), 3, 2, 0xc4c9ec, vis, false);
            px.rect(round(moon[1] + R * 0.1f), round(moon[2] - R * 0.5f), 1, 1, 0xc4c9ec, vis, false);
        }
        drawClouds(px, 0);
        drawLayer(px, layers[0]);
        if (rainbow > 0.02f) drawRainbow(px);
        drawLayer(px, layers[1]);
        drawClouds(px, 1);
        drawBolts(px, false);
        drawLayer(px, layers[2]);
        if (!birds.isEmpty()) {
            int bc = rgb(mix(pal.mtn, pal.hor, 0.35f));
            for (int i = 0; i < birds.size(); i++) {
                float[] b = birds.get(i);
                for (float[] m : birdMembers.get(i)) {
                    int x = round(b[0] + m[0]), y = round(b[1] + m[1]);
                    boolean up = sin(T * 9 + m[2]) > 0;
                    px.set(x, y, bc, 1);
                    if (up) { px.set(x - 1, y - 1, bc, 1); px.set(x + 1, y - 1, bc, 1); }
                    else { px.set(x - 1, y, bc, 1); px.set(x + 1, y, bc, 1); }
                }
            }
        }
        drawLayer(px, layers[3]);
        drawFog(px, 0);
        drawLayer(px, layers[4]);
        drawFog(px, 1);
        drawRain(px, false);
        drawSnow(px, false);
        drawLeaves(px, false);
        drawStreaks(px, false);
        drawBolts(px, true);
        if (w[CLOUD] > 0.4f) { // overcast darkening at the top
            int dc = rgb(mix(pal.top, c(10, 10, 20), 0.4f));
            float a0 = (w[CLOUD] - 0.4f) * 0.9f;
            int yEnd = round(gy * 0.7f);
            for (int y = 0; y < yEnd; y++) px.rect(0, y, pw, 1, dc, a0 * (1 - y / (float) yEnd), false);
        }
        if (flash > 0.01f) px.rect(0, 0, pw, ph, 0xd6d2ff, flash * 0.38f, false);
        px.touch();
    }
    private void drawRainbow(Pix px) {
        int[] cols = {0xff4d6d, 0xff9f43, 0xffe66d, 0x7bed9f, 0x70a1ff, 0xa77bff};
        float cx = pw * 0.62f, cy = gy * 1.15f, R0 = gy * 0.95f;
        int x0 = Math.max(0, (int) (cx - R0 - 2)), x1 = Math.min(pw, (int) (cx + R0 + 2));
        int y0 = Math.max(0, (int) (cy - R0 - 2)), y1 = Math.min(gy, (int) cy);
        float aMin = PI * 1.05f, aMax = PI * 1.95f;
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
            float dx = x + 0.5f - cx, dy = y + 0.5f - cy, d = sqrt(dx * dx + dy * dy);
            int i = (int) Math.floor((R0 + 1 - d) / 2);
            if (i < 0 || i > 5) continue;
            float ang = (float) Math.atan2(dy, dx); if (ang < 0) ang += TAU;
            if (ang < aMin || ang > aMax) continue;
            px.set(x, y, cols[i], rainbow * 0.22f);
        }
    }
    private void drawLayer(Pix px, Layer L) {
        int off = round((((scroll * L.f * k) % L.P) + L.P) % L.P);
        px.blit(L.img, -off, 0);
        if (L.P - off < pw) px.blit(L.img, L.P - off, 0);
    }
    private void drawClouds(Pix px, int depth) {
        for (float[] cl : clouds) {
            if (cl[3] != depth || cl[5] < 0.02f) continue;
            px.blit(cloudSprites[(int) cl[2]], round(cl[0] * pw), round(cl[1] * gy), cl[5] * (depth > 0 ? 0.95f : 0.7f), false);
        }
    }
    private void drawFog(Pix px, int band) {
        float amt = w[FOG] * 0.9f + w[RAIN] * 0.25f + w[SNOW] * 0.2f;
        if (amt < 0.02f) return;
        float sp = band > 0 ? 0.32f : 0.16f;
        int off = round(((scroll * sp * k + time * (6 + w[WIND] * 30) * (band > 0 ? 1.4f : 1)) % 256 + 256) % 256);
        float y = gy - (band > 0 ? 30 : 52) * k * 2;
        float a = clamp(amt, 0, 1) * (band > 0 ? 0.85f : 0.7f);
        int hh = round(48 * k * 2.2f);
        for (int x = -off; x < pw; x += 256) px.blitScaled(fogCv, x, round(y), 256, hh, a);
    }
    private void drawBolts(Pix px, boolean near) {
        for (Bolt b : bolts) {
            if (b.near != near || !b.on) continue;
            boltLine(px, b.pts, 3, 0xb9b0ff, 0.35f);
            boltLine(px, b.pts, near ? 2 : 1, near ? 0xffffff : 0xe6e3ff, 1);
            for (float[][] br : b.branches) boltLine(px, br, 1, near ? 0xffffff : 0xe6e3ff, 0.8f);
        }
    }
    private static void boltLine(Pix px, float[][] pts, int wdt, int col, float a) {
        for (int i = 1; i < pts.length; i++) {
            float x0 = pts[i - 1][0], y0 = pts[i - 1][1], x1 = pts[i][0], y1 = pts[i][1];
            int n = (int) Math.max(abs(x1 - x0), abs(y1 - y0));
            for (int j = 0; j <= n; j++) { float tt = n > 0 ? j / (float) n : 0; px.rect(round(lerp(x0, x1, tt)), round(lerp(y0, y1, tt)), wdt, 1, col, a, false); }
        }
    }
    private void drawRain(Pix px, boolean front) {
        if (rain.isEmpty()) return;
        int col = rgb(mix(mix(c(170, 190, 230), pal.hor, 0.35f), c(255, 255, 255), flash * 0.6f));
        float a = front ? 0.75f : 0.45f;
        float ff = front ? 1 : 0;
        for (float[] d : rain) {
            if (d[6] != ff) continue;
            float sl = (d[2] + windDir * w[WIND] * 140 * d[5]) / d[3];
            int y = round(d[1]), len = (int) d[4];
            for (int i = 0; i < len; i++) px.set(round(d[0] - sl * i), y - i, col, a);
        }
        for (float[] s : splashes) {
            if (s[3] != ff) continue;
            int r = round(1 + s[2] * 14), y = round(s[1] - sin((s[2] / 0.18f) * PI) * 2);
            px.set(round(s[0] - r), y, col, 0.7f); px.set(round(s[0] + r), y, col, 0.7f);
            if (s[2] < 0.08f) px.set(round(s[0]), round(s[1] - 1), col, 0.7f);
        }
    }
    private void drawSnow(Pix px, boolean front) {
        if (snow.isEmpty()) return;
        int col = rgb(mix(c(255, 255, 255), pal.amb, 0.25f));
        float a = front ? 0.95f : 0.7f, ff = front ? 1 : 0;
        for (float[] f : snow) {
            if (f[4] != ff) continue;
            int s = (int) f[5];
            px.rect(round(f[0]), round(f[1]), s, s, col, a, false);
        }
    }
    private void drawLeaves(Pix px, boolean front) {
        if (leaves.isEmpty()) return;
        float[] lc = litColor();
        float ff = front ? 1 : 0;
        for (float[] l : leaves) {
            if (l[3] != ff) continue;
            int cc = (int) l[7];
            int col = rgb(mul(c((cc >> 16) & 255, (cc >> 8) & 255, cc & 255), lc));
            if (abs(sin(l[4])) > 0.5f) px.rect(round(l[0]), round(l[1]), 2, 1, col, 1, false);
            else px.rect(round(l[0]), round(l[1]), 1, 2, col, 1, false);
        }
    }
    private void drawStreaks(Pix px, boolean front) {
        if (streaks.isEmpty()) return;
        int col = rgb(mix(pal.hor, c(255, 255, 255), 0.5f));
        float ff = front ? 1 : 0;
        for (float[] s : streaks) {
            if (s[5] != ff) continue;
            px.rect(round(s[0]), round(s[1] + sin(s[0] * 0.05f) * 2), (int) s[2], 1, col, clamp(s[4], 0, 1) * (front ? 0.35f : 0.22f), false);
        }
    }
    /** weather particles in front of the hero */
    public void drawFront(Pix px) {
        drawRain(px, true);
        drawSnow(px, true);
        drawLeaves(px, true);
        drawStreaks(px, true);
        px.touch();
    }

    // ---------------------------------------------------------------- scenery (foreground, unlit)
    public void drawPillar(Pix px, int x, int gapTop, int gapBot, float seed) {
        int cw = capW, bw = bodyW, ch = capH;
        int bx = x + round((cw - bw) / 2f);
        int so = (int) Math.floor(hash(seed) * 40);
        int upH = gapTop - ch;
        if (upH > 0) px.blit(pillarBody, 0, so + 20, bw, upH, bx, 0, 1, false);
        px.blit(pillarCap, x, gapTop - ch);
        px.blit(pillarCap, x, gapBot);
        int lowH = gy - (gapBot + ch) + 2;
        if (lowH > 0) px.blit(pillarBody, 0, so, bw, lowH, bx, gapBot + ch, 1, false);
        int moss = 0x4f9a64, mossL = 0x86cf72;
        for (int i = 0; i < cw; i++) {
            float h = hash(seed * 3.1 + i * 0.73);
            if (h < 0.75f) px.rect(x + i, gapBot - (h < 0.2f ? 2 : 1), 1, h < 0.2f ? 3 : 2, h < 0.3f ? mossL : moss, 1);
        }
        if (snowCover > 0.05f) {
            int d = round(snowCover * 3) + 1;
            for (int i = -1; i <= cw; i++) { int dd = d + (hash(seed + i) < 0.3f ? 1 : 0); px.rect(x + i, gapBot - dd, 1, dd, 0xeef4ff, 1); }
            px.rect(x - 1, gapBot, cw + 2, 1, 0xc8d3f0, 1);
        }
        int nv = 2 + (int) Math.floor(hash(seed * 1.3) * 3);
        for (int v = 0; v < nv; v++) {
            int vx = x + 2 + (int) Math.floor(hash(seed * 5.7 + v) * (cw - 4));
            int len = 4 + (int) Math.floor(hash(seed * 2.9 + v) * 12 * k * 2);
            for (int j = 0; j < len; j++) {
                int sway = round(sin(time * 1.8f + v + j * 0.25f + seed) * (j / (float) len) * (1.2f + w[WIND] * 2.5f) + windDir * w[WIND] * (j / (float) len) * 2);
                px.rect(vx + sway, gapTop + j, 1, 1, j % 3 == 0 ? mossL : moss, 1);
            }
        }
        int colIdx = (int) Math.floor(hash(seed * 9.1) * CRYSTAL_COLS.length);
        int nc = 2 + (int) Math.floor(hash(seed * 4.4) * 2);
        for (int c = 0; c < nc; c++) {
            int cx = x + 3 + (int) Math.floor(hash(seed * 7.7 + c) * (cw - 6));
            int h = 3 + (int) Math.floor(hash(seed * 6.1 + c) * 5 * k * 2);
            addCrystal(cx, gapBot - 1, h, true, colIdx);
        }
        if (hash(seed * 8.3) < 0.6f) {
            int cx = x + 3 + (int) Math.floor(hash(seed * 3.3) * (cw - 6));
            addCrystal(cx, gapTop, 3 + (int) Math.floor(hash(seed * 2.2) * 4), false, colIdx);
        }
    }
    private void addCrystal(float x, float y, float h, boolean up, int col) {
        if (crystalN == crystals.length) crystals = Arrays.copyOf(crystals, crystalN * 2);
        if (crystals[crystalN] == null) crystals[crystalN] = new float[5];
        float[] c = crystals[crystalN++];
        c[0] = x; c[1] = y; c[2] = h; c[3] = up ? 1 : 0; c[4] = col;
    }
    public void drawGround(Pix px, int ipx) {
        int TW = groundTile.w;
        int off = ((ipx % TW) + TW) % TW;
        int y = gy - groundOff;
        for (int x = -off; x < px.w; x += TW) px.blit(groundTile, x, y);
        if (w[RAIN] > 0.2f) px.rect(0, gy + 4, px.w, 1, 0xa0beff, w[RAIN] * 0.25f, false);
    }
    public void drawEmissive(Pix px) {
        float pulse = 0.75f + 0.25f * sin(time * 3);
        for (int n = 0; n < crystalN; n++) {
            float[] c = crystals[n];
            float[] col = CRYSTAL_COLS[(int) c[4]];
            int cc = rgb(col), lc = rgb(mix(col, c(255, 255, 255), 0.55f));
            int x = (int) c[0], h = (int) c[2];
            for (int i = 0; i < h; i++) {
                int ww = i < h * 0.35f ? 0 : 1;
                int yy = (int) (c[3] > 0 ? c[1] - i : c[1] + i);
                px.rect(x - ww, yy, 1 + ww * 2, 1, cc, 1, false);
                px.rect(x, yy, 1, 1, lc, pulse, false);
            }
        }
    }

    // ---------------------------------------------------------------- soft light at display resolution
    public void drawGlows(Display d, float ps, float ox, float oy) {
        float night = 1 - pal.light;
        float pulse = 0.8f + 0.2f * sin(time * 3);
        for (int n = 0; n < crystalN; n++) {
            float[] c = crystals[n];
            float r = (10 + c[2] * 2.4f) * ps;
            float cx = c[0] * ps + ox + crystalOx, cy = (c[3] > 0 ? c[1] - c[2] / 2 : c[1] + c[2] / 2) * ps + oy;
            d.glow(rgb(CRYSTAL_COLS[(int) c[4]]), cx, cy, r, (0.18f + night * 0.4f) * pulse);
        }
        float[] sun = sunPos();
        float rayAmt = clamp(1 - abs(pal.lightRaw - 0.6f) / 0.35f, 0, 1) * (1 - w[CLOUD]) * (sun[0] > 0 && sun[0] < 1 ? 1 : 0);
        if (rayAmt > 0.02f && !lowFx) {
            float sx = sun[1] * ps + ox, sy = sun[2] * ps + oy, len = ph * ps * 1.4f;
            int gc = rgb(pal.glow);
            for (int i = 0; i < 7; i++) {
                float a = PI * 0.5f + (i - 3) * 0.22f + sin(time * 0.2f + i) * 0.05f + (sun[0] < 0.5f ? -0.5f : 0.5f);
                float wid = 0.05f + 0.03f * sin(time * 0.5f + i * 2);
                d.ray(sx, sy, sx + cos(a - wid) * len, sy + sin(a - wid) * len, sx + cos(a + wid) * len, sy + sin(a + wid) * len, gc, 0.16f * rayAmt, len);
            }
        }
        float ff = clamp((0.55f - pal.lightRaw) * 2.5f, 0, 1) * (1 - w[RAIN]) * (1 - w[SNOW]) * (1 - w[WIND] * 0.6f);
        if (ff > 0.02f) {
            for (float[] f : fireflies) {
                float x = ((f[0] * pw - scroll * k * 0.5f + sin(time * f[3] + f[2]) * 14) % pw + pw) % pw;
                float y = f[1] * gy + sin(time * f[3] * 1.7f + f[2] * 2) * 8;
                float blink = Math.max(0, sin(time * f[3] * 2.2f + f[2]));
                if (blink <= 0) continue;
                float r = 6 * ps * f[4];
                d.glow(0xc8ff8c, x * ps + ox, y * ps + oy, r, ff * blink);
                d.rect(round(x) * ps + ox, round(y) * ps + oy, ps, ps, 0xf4ffd0, ff * blink, true);
            }
        }
    }
}
