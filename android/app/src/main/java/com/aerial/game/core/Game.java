package com.aerial.game.core;

import java.util.ArrayList;

import static com.aerial.game.core.U.*;

/**
 * Core loop and mechanics. Mechanics follow the classic open-source flap-game model (FlapPyBird):
 * fixed 30 Hz simulation, gravity +1 px/tick, flap sets vy = -9, terminal velocity 10, pipes
 * scroll 4 px/tick, gap 100 px on a 512 px-tall world. Rendering is interpolated / predicted so
 * it runs smoothly at any refresh rate, and a tap is applied the instant it arrives.
 * Platform independent: the Android shell feeds it frames, touches and a {@link Display}.
 */
public final class Game {
    public static final float STEP = 1 / 30f;
    static final float PIPE_W = 52, BODY_W = 46, CAP_H = 24, GAP = 100, SPACING = 148;
    static final float PIPE_V = 4, GRAV = 1, FLAP_V = -9, MAX_V = 10, R = 11.5f;
    static final float R_BRUSH = R + 6; // outer 'balance' zone: touching it only makes the hero wobble (visual)
    static final float BASEY = Env.BASEY;
    public static final int TITLE = 0, READY = 1, PLAY = 2, DEAD = 3;

    /** persistent settings */
    public interface Store {
        int getInt(String key, int def);
        void putInt(String key, int v);
    }

    public final Env env = new Env();
    public final Hero hero = new Hero();
    /** the Shadow that chases the hero (visual only) */
    public final Chaser chaser = new Chaser();
    private float glanceCD = 3;
    public final Sound sfx;
    private final Store store;

    // layout (display pixels)
    private int DW, DH, pw, ph, ps, VX, VW;
    private float k, D, WW, PX = 57, density = 1;
    private final Pix pc = new Pix(1, 1), fg = new Pix(1, 1), fx = new Pix(1, 1), hc = new Pix(1, 1), ha = new Pix(1, 1);

    // state
    private static final class Pipe { float x, gap, seed; boolean scored, brushed; }
    public int mode = TITLE;
    private float y = 244, py = 244, vy = 0;
    private boolean flapped, flapQ;
    private final ArrayList<Pipe> pipes = new ArrayList<>();
    private int score = 0, best, brushCD = 0;
    private boolean newBest;
    private int scrollTicks = 0;
    private float acc = 0, alpha = 0, time = 0, scroll = 0;
    private boolean landed;
    private float panelT = 0, shake = 0, white = 0, pop = 0, fade = 1, ryOff = 0;
    public boolean paused = false;
    private boolean menuOpen = false;
    private float[] uiSound, uiScore;
    private final ArrayList<float[]> uiRows = new ArrayList<>(); // {x, y, w, h, channel}

    public Game(Store store, int sampleRate) {
        this.store = store;
        sfx = new Sound(sampleRate);
        best = store.getInt("best", 0);
        sfx.chMusic = store.getInt("music", 1) != 0;
        sfx.chScore = store.getInt("score", 1) != 0;
        sfx.chAmbient = store.getInt("ambient", 1) != 0;
        sfx.volume = clampi(store.getInt("volume", Sound.DEFAULT_VOL), 1, Sound.MAX_VOL);
        env.listener = dist -> { sfx.thunder(dist); if (dist < 0.35f) shake = Math.max(shake, 0.35f); };
    }

    /** dw x dh display pixels; density = display pixels per dp (minimum touch target sizes) */
    public void resize(int dw, int dh, float density) {
        if (dw == DW && dh == DH) return;
        this.density = density;
        DW = dw; DH = dh;
        // portrait play area (9:16 at most); full width on phones
        VW = Math.min(DW, Math.round(DH * 9 / 16f));
        VX = (DW - VW) / 2;
        ps = Math.max(1, Math.round(DH / 256f));
        ph = (int) Math.ceil(DH / (float) ps); pw = (int) Math.ceil(VW / (float) ps);
        k = ph / 512f; D = k * ps; WW = pw / k;
        PX = clamp(WW * 0.36f, 90, 320); // room behind the hero for the chase
        pc.resize(pw, ph); fx.resize(pw, ph); hc.resize(pw, ph); ha.resize(pw, ph);
        fg.resize(pw + 1, ph); // +1: room for the sub-pixel shift
        env.resize(pw, ph, k);
    }

    // ------------------------------------------------------------------ mechanics
    private float newGapY() { return rand(0, BASEY * 0.6f - GAP) + BASEY * 0.2f; }
    private void addPipe(float x) { Pipe p = new Pipe(); p.x = x; p.gap = newGapY(); p.seed = rand() * 1000; pipes.add(p); }
    private void ensurePipes() {
        if (pipes.isEmpty()) addPipe(Math.max(WW + 20, PX + 420));
        while (pipes.get(pipes.size() - 1).x < WW + 60) addPipe(pipes.get(pipes.size() - 1).x + SPACING);
    }
    private static boolean circleRect(float cx, float cy, float r, float x, float y, float w, float h) {
        float nx = clamp(cx, x, x + w), ny = clamp(cy, y, y + h);
        float dx = cx - nx, dy = cy - ny;
        return dx * dx + dy * dy < r * r;
    }
    private float[][] rects(Pipe p) {
        float off = (PIPE_W - BODY_W) / 2, top = p.gap, bot = p.gap + GAP;
        return new float[][]{{p.x + off, -1e4f, BODY_W, top - CAP_H + 1e4f}, {p.x, top - CAP_H, PIPE_W, CAP_H}, {p.x, bot, PIPE_W, CAP_H}, {p.x + off, bot + CAP_H, BODY_W, 1e4f}};
    }
    /** 0 none, 1 ground, 2 pipe */
    private int crashed() {
        if (y + R >= BASEY - 1) return 1;
        for (Pipe p : pipes) {
            if (p.x > PX + R + 2 || p.x + PIPE_W < PX - R - 2) continue;
            for (float[] r : rects(p)) if (circleRect(PX, y, R, r[0], r[1], r[2], r[3])) return 2;
        }
        return 0;
    }
    /** outer-zone contact: {x, y, nx, ny, ground} with the normal pointing from obstacle to hero, or null */
    private float[] brushContact() {
        if (y + R_BRUSH >= BASEY) return new float[]{PX, BASEY, 0, -1, 1};
        for (Pipe p : pipes) {
            if (p.brushed || p.x > PX + R_BRUSH + 2 || p.x + PIPE_W < PX - R_BRUSH - 2) continue;
            for (float[] r : rects(p)) {
                float nx = clamp(PX, r[0], r[0] + r[2]), ny = clamp(y, r[1], r[1] + r[3]);
                float dx = PX - nx, dy = y - ny, d = hypot(dx, dy);
                if (d < R_BRUSH) { p.brushed = true; return new float[]{nx, ny, d > 0 ? dx / d : -1, d > 0 ? dy / d : 0, 0}; }
            }
        }
        return null;
    }
    private void tick() {
        if (mode == TITLE || mode == READY) { scrollTicks++; return; }
        if (mode == PLAY) {
            scrollTicks++;
            if (flapQ) {
                flapQ = false;
                if (y > -48) { vy = FLAP_V; flapped = true; sfx.flap(hero.flap()); }
            }
            int c = crashed();
            if (c != 0) { die(c == 1); return; }
            if (brushCD > 0) brushCD--;
            else {
                float[] b = brushContact();
                if (b != null) {
                    boolean ground = b[4] > 0;
                    String t = hero.stumble(b[2], b[3], b[0], b[1], ground);
                    if (t != null) { sfx.stumble(t, ground); shake = Math.max(shake, 0.22f); chaser.heroStumbled(); }
                    brushCD = ground ? 30 : 12;
                }
            }
            for (Pipe p : pipes) if (!p.scored && p.x + PIPE_W / 2 <= PX) { p.scored = true; score++; pop = 1; sfx.score(score); chaser.heroScored(); }
            if (vy < MAX_V && !flapped) vy += GRAV;
            flapped = false;
            py = y;
            y += Math.min(vy, BASEY - (y + R));
            for (Pipe p : pipes) p.x -= PIPE_V;
            if (!pipes.isEmpty() && pipes.get(0).x < -PIPE_W - 10) pipes.remove(0);
            ensurePipes();
            return;
        }
        // dead: fall to the ground
        py = y;
        if (y + R < BASEY) {
            if (vy < 15) vy += 2;
            y += Math.min(vy, BASEY - (y + R));
        } else if (!landed) { landed = true; panelT = 0; hero.land(); sfx.land(); shake = Math.max(shake, 0.4f); }
    }
    private void die(boolean ground) {
        mode = DEAD;
        py = y;
        landed = ground;
        panelT = 0; shake = 1; white = 1;
        hero.die(); if (landed) hero.land();
        sfx.hit();
        if (score > best) { best = score; newBest = true; store.putInt("best", best); } else newBest = false;
    }
    private void startGame() {
        menuOpen = false; setPaused(false);
        mode = PLAY; vy = 0; score = 0; pipes.clear(); newBest = false; brushCD = 0;
        ensurePipes();
        sfx.start();
    }
    private void toReady() {
        mode = READY; y = py = 244; ryOff = 0; vy = 0; pipes.clear(); landed = false;
        hero.reset(); chaser.reset();
    }
    // A tap is applied the instant it arrives instead of waiting for the next 30 Hz tick: the tick
    // runs early and its time is borrowed from the accumulator, so the simulation still advances
    // exactly 30 ticks per second and the physics stay identical.
    private void flapNow() {
        float before = mode == PLAY ? heroRenderY() : y;
        flapQ = true;
        tick();
        acc = Math.max(acc - STEP, -STEP);
        alpha = acc / STEP;
        // blend away the tiny positional step over a few ms: the direction change is instant but the sprite never pops
        if (mode == PLAY) ryOff = clamp(ryOff + before - heroRenderY(), -24, 24);
    }
    private void press() {
        if (mode == TITLE || mode == READY) { startGame(); acc = 0; flapNow(); }
        else if (mode == PLAY) flapNow();
        else if (mode == DEAD && landed && panelT > 0.7f) toReady();
    }

    // ------------------------------------------------------------------ input (game thread)
    private static boolean inBox(float[] b, float x, float y) { return b != null && x >= b[0] && x <= b[0] + b[2] && y >= b[1] && y <= b[1] + b[3]; }
    public void touch(float x, float y) {
        if (mode == TITLE || mode == READY) {
            if (inBox(uiSound, x, y)) { menuOpen = !menuOpen; return; }
            if (menuOpen) {
                for (float[] r : uiRows) if (inBox(r, x, y)) { toggleChannel((int) r[4]); return; }
                menuOpen = false; return; // tap outside closes the menu
            }
        }
        if (mode == PLAY && inBox(uiScore, x, y)) { setPaused(!paused); return; }
        if (paused) return;
        press();
    }
    private void toggleChannel(int ch) {
        if (ch == 0) { sfx.chMusic = !sfx.chMusic; store.putInt("music", sfx.chMusic ? 1 : 0); }
        else if (ch == 1) { sfx.chScore = !sfx.chScore; store.putInt("score", sfx.chScore ? 1 : 0); }
        else if (ch == 2) { sfx.chAmbient = !sfx.chAmbient; store.putInt("ambient", sfx.chAmbient ? 1 : 0); }
        else if (ch == 3 || ch == 4) { // volume - / +
            int v = clampi(sfx.volume + (ch == 3 ? -1 : 1), 1, Sound.MAX_VOL);
            sfx.volume = v; store.putInt("volume", v);
            sfx.preview();
        }
        else if (ch == 5) return; // the volume row's label: ignore
    }
    public void setPaused(boolean p) {
        if (mode != PLAY && p) return;
        paused = p; flapQ = false;
        sfx.setMuted(p);
    }
    /** back button: pause a running game; returns false if the app should handle it (exit) */
    public boolean back() {
        if (mode == PLAY && !paused) { setPaused(true); return true; }
        if (paused) { setPaused(false); return true; }
        if (menuOpen) { menuOpen = false; return true; }
        return false;
    }
    /** app sent to the background */
    public void onHide() { if (mode == PLAY) setPaused(true); }

    // ------------------------------------------------------------------ frame
    // Where to draw the hero between ticks. During play we draw where the next tick will put it
    // (the physics are deterministic until the next tap, and a tap ticks immediately), so what you
    // see is the live state rather than one tick in the past.
    private float heroRenderY() {
        float a = alpha;
        if (mode == PLAY) {
            if (a < 0) return lerp(py, y, 1 + a);
            float vNext = vy < MAX_V ? vy + GRAV : vy;
            return y + Math.min(vNext, BASEY - (y + R)) * a;
        }
        return lerp(py, y, clamp(a, 0, 1));
    }

    public void update(float dt) {
        if (paused) { sfx.update(env, false, 0); return; }
        time += dt;
        acc += dt;
        int guard = 0;
        while (acc >= STEP && guard++ < 8) { tick(); acc -= STEP; }
        if (guard >= 8) acc = 0;
        alpha = acc / STEP;
        if (mode == TITLE || mode == READY) y = py = 244 + sin(time * 3.2f) * 8;
        boolean moving = mode != DEAD;
        scroll = (scrollTicks + (moving ? alpha : 0)) * PIPE_V;
        env.update(dt, scroll);
        ryOff *= exp(-dt * 30);
        float ry = heroRenderY() + ryOff;
        hero.threat = mode == PLAY ? 0.15f + 0.85f * chaser.closeness : 0;
        hero.update(dt, PX, ry, vy * 30, env, scroll, mode);
        chaser.update(dt, PX, ry, env, scroll, mode, landed);
        // the hero keeps an eye on the Shadow: looks back now and then, and flinches when it lunges
        if (chaser.lunged) { hero.glance(true); sfx.lunge(); }
        else if (mode != DEAD && (glanceCD -= dt) <= 0) {
            hero.glance(false);
            glanceCD = mode == PLAY ? rand(2.2f, 4.5f) * (1 - 0.4f * chaser.closeness) : rand(3, 6);
        }
        sfx.update(env, mode == PLAY, vy * 30);
        shake *= exp(-dt * 7); white *= exp(-dt * 6); pop *= exp(-dt * 8);
        if (landed) panelT += dt;
        if (mode != TITLE) fade = Math.max(0, fade - dt * 2.5f); else fade = Math.min(1, fade + dt * 2);
    }

    public void render(Display d) {
        float a = alpha;
        // --- pixel-art world
        // Pillars and ground are rasterized at whole art pixels (crisp pixel art) and the remaining
        // fraction of a pixel is applied when the layer is placed on screen, so they glide evenly.
        float fs = scroll * k; int fi = (int) Math.floor(fs); float ff = fs - fi;
        env.crystalN = 0;
        env.drawBack(pc);
        fg.clear();
        for (Pipe p : pipes) {
            float x = mode == PLAY ? p.x - PIPE_V * a : p.x;
            int xp = round(x * k + ff);
            if (xp > pw + 4 || xp + env.capW < -4) continue;
            env.drawPillar(fg, xp, round(p.gap * k), round((p.gap + GAP) * k), p.seed);
        }
        env.drawGround(fg, fi);
        fg.multiplyOpaque(env.litColor()); // ambient lighting of the scenery
        env.drawEmissive(fg);
        fg.touch();
        hc.clear(); ha.clear();
        chaser.drawPixel(hc, ha, k, scroll, env);
        hero.drawPixel(hc, ha, k, scroll, env);
        fx.clear();
        env.drawFront(fx);
        // --- display
        float sh = shake * 6 * ps;
        float ox = VX + round(rand(-sh, sh)), oy = round(rand(-sh, sh));
        d.clear(0x05061a);
        d.clip(VX, 0, VW, DH);
        float W = pw * ps, H = ph * ps;
        d.pix(pc, ox, oy, W, H, false);
        d.pix(fg, ox - ff * ps, oy, (pw + 1) * ps, H, false);
        d.pix(ha, ox, oy, W, H, true);
        d.pix(hc, ox, oy, W, H, false);
        env.crystalOx = -ff * ps;
        env.drawGlows(d, ps, ox, oy);
        chaser.drawBloom(d, D, ox, oy, env);
        hero.drawBloom(d, D, ox, oy, env);
        d.pix(fx, ox, oy, W, H, false);
        // --- post
        d.vignette(VX, 0, VW, DH);
        if (env.w[Env.STORM] > 0.05f) d.rect(0, 0, DW, DH, 0x060614, env.w[Env.STORM] * 0.18f, false);
        if (white > 0.01f) d.rect(0, 0, DW, DH, 0xfff0fa, white * 0.7f, false);
        drawUI(d);
        d.unclip();
        if (VW < DW) { d.rect(VX - 2, 0, 2, DH, 0xaadcff, 0.18f, false); d.rect(VX + VW, 0, 2, DH, 0xaadcff, 0.18f, false); }
    }

    // largest integer text scale <= desired that keeps `str` within maxW pixels
    private static float fit(String str, float desired, float maxW) { return Math.max(1, Math.min(Math.round(desired), (float) Math.floor(maxW / (str.length() * 6)))); }
    private static void text(Display d, String s, float x, float y, float sc, int rgb) { Font.draw(d, s, x, y, sc, rgb, 0); }
    private static void box(Display d, float x, float y, float w, float h, float s, int rgb, float a) {
        d.rect(x, y, w, s, rgb, a, false); d.rect(x, y + h - s, w, s, rgb, a, false); d.rect(x, y, s, h, rgb, a, false); d.rect(x + w - s, y, s, h, rgb, a, false);
    }

    private void drawUI(Display d) {
        float u = ps; // one art pixel
        float cx = VX + VW / 2f;
        boolean blink = sin(time * 4) > -0.3f;
        if (fade > 0.01f) { // title
            float s = Math.max(2, fit("AERIAL", DH / 70f, VW * 0.8f));
            float ty = DH * 0.18f + sin(time * 1.5f) * u * 2;
            Font.halo(d, "AERIAL", cx, ty, s, s * 0.8f, 0x7fd8ff, fade * 0.35f);
            Font.draw(d, "AERIAL", cx, ty, s, 0xf4fbff, 0, true, fade);
            String msg = "TAP TO FLY";
            if (blink) Font.draw(d, msg, cx, DH * 0.72f, fit(msg, s / 3, VW * 0.9f), 0xffffff, 0, true, fade);
        }
        if (mode == READY && blink) text(d, "TAP TO FLY", cx, DH * 0.7f, fit("TAP TO FLY", DH / 210f, VW * 0.9f), 0xffffff);
        // score
        if (mode == PLAY || mode == DEAD) {
            float s = Math.max(2, Math.round(Math.min(DH / 90f, VW / 40f) * (1 + pop * 0.25f)));
            float y0 = DH * 0.07f - pop * u * 3;
            String sc = String.valueOf(score);
            Font.halo(d, sc, round(cx), round(y0), s, Math.max(1, Math.round(s * 0.6f)), 0x8fe9ff, 0.18f + pop * 0.4f);
            text(d, sc, round(cx), round(y0), s, 0xffffff);
            float bw = Math.max(Font.width(sc, s) + s * 8, 72 * density), bh = Math.max(s * 13, 60 * density);
            uiScore = new float[]{cx - bw / 2, Math.max(0, y0 + s * 3.5f - bh / 2), bw, bh};
            if (mode == PLAY && !paused) { // tiny pause hint under the score
                float hs = Math.max(1, Math.round(s / 4));
                d.rect(cx - hs * 3, y0 + s * 9, hs * 2, hs * 5, 0xffffff, 0.35f, false);
                d.rect(cx + hs, y0 + s * 9, hs * 2, hs * 5, 0xffffff, 0.35f, false);
            }
        } else uiScore = null;
        // game over panel, laid out on an 80 x 62 unit grid
        if (mode == DEAD && landed) {
            float t = clamp(panelT / 0.4f, 0, 1), e = easeOut3(t);
            float s = Math.max(1, (float) Math.floor(Math.min(Math.min(VW * 0.88f / 80, DH * 0.55f / 62), DH / 120f)));
            float w = s * 80, h = s * 62;
            float x = round(cx - w / 2), y0 = round(DH * 0.22f + (1 - e) * DH * 0.1f);
            d.rect(x, y0, w, h, 0x100a28, 0.74f * e, false);
            box(d, x, y0, w, h, s, 0xa0dcff, 0.6f * e);
            Font.draw(d, "FALLEN", cx, y0 + s * 5, s * 2, 0xffd7e6, 0, true, e);
            if (newBest && sin(time * 8) > -0.2f) Font.draw(d, "NEW BEST", cx, y0 + s * 24, s, 0xffe27a, 0, true, e);
            Font.draw(d, "SCORE", cx - s * 20, y0 + s * 35, s, 0xa9c8ff, 0, true, e);
            Font.draw(d, String.valueOf(score), cx - s * 20, y0 + s * 45, s * 2, 0xffffff, 0, true, e);
            Font.draw(d, "BEST", cx + s * 20, y0 + s * 35, s, 0xa9c8ff, 0, true, e);
            Font.draw(d, String.valueOf(best), cx + s * 20, y0 + s * 45, s * 2, newBest ? 0xffe27a : 0xffffff, 0, true, e);
            String again = "TAP TO FLY AGAIN";
            if (panelT > 0.7f && blink) text(d, again, cx, y0 + h + s * 6, fit(again, s, VW * 0.9f), 0xffffff);
        }
        if (mode == TITLE || mode == READY) drawSoundMenu(d); else { uiSound = null; uiRows.clear(); }
        if (paused) {
            d.rect(VX, 0, VW, DH, 0x08041a, 0.55f, false);
            float s = fit("PAUSED", DH / 90f, VW * 0.7f);
            text(d, "PAUSED", cx, DH * 0.4f, s, 0xffffff);
            String m = "TAP THE SCORE TO RESUME";
            text(d, m, cx, DH * 0.4f + s * 12, fit(m, s / 3, VW * 0.9f), 0xbfe6ff);
        }
    }

    private static final String[] ICON_SPK = {"00010000", "00110100", "11110010", "11110010", "11110010", "00110100", "00010000"};
    private static final String[] ICON_OFF = {"00010000", "00110000", "11110101", "11110010", "11110101", "00110000", "00010000"};
    private static void icon(Display d, String[] rows, float x, float y, float s, int col) {
        for (int j = 0; j < rows.length; j++) for (int i = 0; i < rows[j].length(); i++) if (rows[j].charAt(i) == '1') d.rect(x + i * s, y + j * s, s, s, col, 1, false);
    }
    private void drawSoundMenu(Display d) {
        float s = Math.max(1, Math.min(Math.round(DH / 300f), (float) Math.floor(VW / 140f)));
        float bh = Math.max(s * 13, Math.round(44 * density)), pad = s * 4;
        float bx = VX + s * 5, by = s * 5 + topInset;
        boolean allOff = !sfx.chMusic && !sfx.chScore && !sfx.chAmbient;
        String label = "SOUND";
        float bw = pad * 2 + s * 9 + Font.width(label, s) + s * 10;
        uiSound = new float[]{bx, by, bw, bh};
        d.rect(bx, by, bw, bh, menuOpen ? 0x1e1646 : 0x100a28, menuOpen ? 0.85f : 0.6f, false);
        box(d, bx, by, bw, bh, s, 0xa0dcff, 0.55f);
        float ty = by + Math.round((bh - 7 * s) / 2);
        icon(d, allOff ? ICON_OFF : ICON_SPK, bx + pad, ty, s, 0xffffff);
        Font.draw(d, label, bx + pad + s * 10, ty, s, 0xffffff, -1);
        float ax = bx + bw - pad - s * 5, ay = ty + s * (menuOpen ? 4 : 2); // dropdown arrow
        for (int i = 0; i < 3; i++) d.rect(ax + i * s, menuOpen ? ay - i * s : ay + i * s, (5 - i * 2) * s, s, 0xbfe6ff, 1, false);
        uiRows.clear();
        if (!menuOpen) return;
        String[] names = {"MUSIC", "SCORE SOUNDS", "AMBIENT + JUMPS"};
        boolean[] on = {sfx.chMusic, sfx.chScore, sfx.chAmbient};
        float rw = Math.max(bw, pad * 2 + s * 11 + Font.width("AMBIENT + JUMPS", s) + s * 8 + Font.width("OFF", s));
        float btn = bh; // square - / + buttons, at least 44dp
        rw = Math.max(rw, pad * 2 + Font.width("VOLUME", s) + s * 6 + btn * 2 + Font.width("10", s) + s * 6);
        int rows = names.length + 1;
        float yy0 = by + bh + s;
        d.rect(bx, yy0, rw, bh * rows + s * 2, 0x100a28, 0.85f, false);
        d.rect(bx, yy0, rw, s, 0xa0dcff, 0.4f, false); d.rect(bx, yy0 + bh * rows + s, rw, s, 0xa0dcff, 0.4f, false);
        float y0 = yy0 + s;
        for (int i = 0; i < names.length; i++) {
            float yy = y0 + Math.round((bh - 7 * s) / 2);
            float cxb = bx + pad;
            box(d, cxb, yy, s * 7, s * 7, s, 0xbfe6ff, 1); // checkbox
            if (on[i]) d.rect(cxb + s * 2, yy + s * 2, s * 3, s * 3, 0x8fffc0, 1, false);
            Font.draw(d, names[i], cxb + s * 11, yy, s, on[i] ? 0xffffff : 0x8890b8, -1);
            Font.draw(d, on[i] ? "ON" : "OFF", bx + rw - pad, yy, s, on[i] ? 0x8fffc0 : 0xff9fb0, 1);
            uiRows.add(new float[]{bx, y0, rw, bh, i});
            y0 += bh;
        }
        // volume: [-] n [+]
        float yy = y0 + Math.round((bh - 7 * s) / 2);
        Font.draw(d, "VOLUME", bx + pad, yy, s, 0xffffff, -1);
        float plusX = bx + rw - pad / 2 - btn, numW = Font.width("10", s) + s * 6, minusX = plusX - numW - btn;
        float inset = Math.max(s * 2, btn * 0.18f);
        int v = sfx.volume;
        box(d, minusX + inset, y0 + inset, btn - inset * 2, btn - inset * 2, s, v > 1 ? 0xbfe6ff : 0x5a6088, 1);
        box(d, plusX + inset, y0 + inset, btn - inset * 2, btn - inset * 2, s, v < Sound.MAX_VOL ? 0xbfe6ff : 0x5a6088, 1);
        Font.draw(d, "-", minusX + btn / 2, yy, s, v > 1 ? 0xffffff : 0x5a6088, 0);
        Font.draw(d, "+", plusX + btn / 2, yy, s, v < Sound.MAX_VOL ? 0xffffff : 0x5a6088, 0);
        Font.draw(d, String.valueOf(v), minusX + btn + numW / 2, yy, s, 0x8fffc0, 0);
        uiRows.add(new float[]{minusX, y0, btn, bh, 3});
        uiRows.add(new float[]{plusX, y0, btn, bh, 4});
        uiRows.add(new float[]{bx, y0, rw, bh, 5});
    }
    /** status bar / cutout height in display pixels, so the menu button stays reachable */
    public float topInset = 0;
}
