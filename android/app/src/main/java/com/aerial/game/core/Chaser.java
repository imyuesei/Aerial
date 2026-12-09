package com.aerial.game.core;

import static com.aerial.game.core.Hero.*;
import static com.aerial.game.core.U.*;

/**
 * The Shadow: a dark twin that hunts the hero. Purely visual (it never touches the mechanics).
 * It flies the hero's exact path a moment behind (it reaches each point where the hero was, as the
 * world scrolls), and where the hero flapped it flaps too, but always with an acrobatic move of its
 * own choosing from the same large repertoire. It never stumbles: when the hero stumbles it lunges.
 * Every pillar passed without a stumble makes it fall further behind; five in a row and it drops
 * out of sight. One stumble brings it straight back to its starting spot with a lunge.
 * After a crash it closes in and looms over the hero.
 */
public final class Chaser {
    final Hero body = new Hero(true);

    private static final int FLY = 0, LUNGE = 1, CATCH = 2;
    private static final float SCROLL_V = Game.PIPE_V * 30; // world units per second
    private int act = FLY;
    private float actT = 0, time = 0;
    private static final float BASE_DIST = 48; // its starting spot behind the hero
    private static final int STREAK_GONE = 5;
    private float x = -60, y = 244, dist = BASE_DIST, dashOff = 0;
    private int streak = 0;          // pillars passed in a row without a stumble
    private boolean clean = true;    // no stumble since the last pillar
    private boolean placed = false;
    /** set for one frame when it lunges (a whoosh plays) */
    public boolean lunged = false;

    // the hero's recent path {time, y} and flap times, replayed `delay` seconds later
    private static final int HN = 256;
    private final float[] hT = new float[HN], hY = new float[HN];
    private int hHead = 0, hCount = 0;
    private final float[] flaps = new float[32];
    private int fHead = 0, fCount = 0;

    private final float[] pose = new float[NK];
    private static final float[] COIL_P = mk(TB, 0.55f, HD, -0.6f, ANS, -0.9f, ANE, 1.1f, AFS, -1.1f, AFE, 1.2f, LNH, 1.5f, LNK, 2.1f, LFH, 1.2f, LFK, 2.2f, SY, 0.92f, EAR, -0.7f);
    private static final float[] LUNGE_P = mk(TB, 0.0f, HD, -0.25f, ANS, 3.05f, ANE, 0.0f, AFS, 2.9f, AFE, 0.1f, LNH, -0.3f, LNK, 0.05f, LFH, -0.15f, LFK, 0.15f, SY, 1.08f, EAR, 1.0f);
    private static final float[] LOOM_P = mk(TB, -0.15f, HD, 0.55f, ANS, 2.9f, ANE, 1.3f, AFS, 2.5f, AFE, 1.5f, LNH, 0.35f, LNK, 0.9f, LFH, 0.1f, LFK, 1.2f, SY, 1.04f, EAR, 0.8f);

    public void reset() { // back to the start
        act = FLY; fCount = 0; streak = 0; clean = true;
        body.reset();
    }

    /** the hero flapped: the Shadow will flap at the same spot on the path */
    public void heroFlapped() {
        flaps[(fHead + fCount) % flaps.length] = time;
        if (fCount < flaps.length) fCount++; else fHead = (fHead + 1) % flaps.length;
    }
    /** the hero brushed something: the Shadow never stumbles; it comes straight back with a lunge */
    public void heroStumbled() {
        streak = 0; clean = false;
        dist = Math.min(dist, BASE_DIST); // straight back to its spot: the spring makes it a dash
        if (act == FLY) { act = LUNGE; actT = 0; lunged = true; body.fxBoost = 1; body.beginBlend(0.08f); }
    }
    /** a pillar passed: a clean one leaves the Shadow further behind */
    public void heroScored() {
        if (clean) streak = Math.min(STREAK_GONE, streak + 1);
        clean = true;
    }

    public float x() { return x; }

    private float pathY(float t) {
        if (hCount == 0) return y;
        int newest = (hHead + hCount - 1) % HN;
        if (t >= hT[newest]) return hY[newest];
        for (int i = hCount - 1; i > 0; i--) {
            int b = (hHead + i) % HN, a = (hHead + i - 1) % HN;
            if (hT[a] <= t) { float f = (t - hT[a]) / Math.max(1e-5f, hT[b] - hT[a]); return lerp(hY[a], hY[b], f); }
        }
        return hY[hHead];
    }

    /** mode as in Hero (0 title, 1 ready, 2 play, 3 dead) */
    public void update(float dt, float hx, float hy, Env env, float scroll, int mode, boolean heroLanded) {
        time += dt; actT += dt; lunged = false;
        // record the hero's path
        hT[(hHead + hCount) % HN] = time; hY[(hHead + hCount) % HN] = hy;
        if (hCount < HN) hCount++; else hHead = (hHead + 1) % HN;

        // how far behind: each clean pillar drops it back a step; at five it is out of the frame
        if (mode != 3) {
            int st = mode == 2 ? streak : 0;
            float want = st >= STREAK_GONE ? hx + 45 : lerp(BASE_DIST, hx + 8, st / (float) STREAK_GONE);
            want += sin(time * 0.6f) * 3;
            dist += (want - dist) * damp(st == 0 ? 3 : 1.4f, dt);
        }

        // it is where the hero was `delay` seconds ago
        float delay = dist / SCROLL_V, tp = time - delay;
        float py = pathY(tp), vyPath = (pathY(tp) - pathY(tp - 0.05f)) / 0.05f;
        // where the hero flapped, it flaps too: with its own move
        boolean flapNow = false;
        while (fCount > 0 && flaps[fHead] <= tp) { fHead = (fHead + 1) % flaps.length; fCount--; flapNow = true; }

        float tx, ty;
        if (mode == 3) {
            if (act != CATCH) { act = CATCH; actT = 0; body.beginBlend(0.4f); }
            tx = hx - 18; ty = (heroLanded ? hy - 22 : hy - 14) + sin(time * 2.4f) * 2;
        } else {
            if (act == CATCH) act = FLY;
            float p = actT / 0.6f;
            if (act == LUNGE && p >= 1) { act = FLY; body.beginBlend(0.25f); }
            float dashT = act == LUNGE ? (p < 0.2f ? -5 : 20 * (1 - smoothstep((p - 0.45f) / 0.55f))) : 0;
            dashOff += (dashT - dashOff) * damp(act == LUNGE ? 14 : 6, dt);
            tx = hx - dist + dashOff;
            ty = act == LUNGE ? lerp(py, hy, 0.6f * sin(PI * Math.min(1, p))) : py; // a lunge cuts straight at the hero
        }
        if (!placed) { x = tx - 40; y = ty; placed = true; }
        x += (tx - x) * damp(mode == 3 ? 3 : 10, dt);
        y += (ty - y) * damp(mode == 3 ? 4 : 20, dt);
        y = Math.min(y, Env.BASEY - 16);

        if (act == FLY) {
            if (flapNow && mode == 2) body.shadowFlap();
            body.update(dt, x, y, vyPath, env, scroll, mode == 3 ? 2 : mode);
        } else if (act == LUNGE) {
            float p = Math.min(1, actT / 0.6f);
            if (p < 0.2f) mixPose(LUNGE_P, COIL_P, smoothstep(p / 0.2f), pose);
            else mixPose(COIL_P, LUNGE_P, smoothstep((p - 0.2f) / 0.15f), pose);
            float aim = (float) Math.atan2(hy - y, Math.max(16, hx - x));
            float rotT = p < 0.2f ? 0.5f + aim * 0.4f : 1.4f + aim * 0.8f;
            body.drive(dt, x, y, pose, rotT, false, env, scroll, mode);
        } else { // CATCH: looms over the fallen hero, claws up
            System.arraycopy(LOOM_P, 0, pose, 0, NK);
            pose[ANS] += sin(time * 3) * 0.15f; pose[AFS] += sin(time * 3 + 0.8f) * 0.15f;
            pose[ANE] += sin(time * 5) * 0.12f; pose[LNH] += sin(time * 2) * 0.12f; pose[LFH] += sin(time * 2 + 1) * 0.12f;
            body.drive(dt, x, y, pose, 0.15f + sin(time * 1.5f) * 0.06f, false, env, scroll, mode);
        }
    }

    public void drawPixel(Pix px, Pix add, float k, float scroll, Env env) { body.drawPixel(px, add, k, scroll, env); }
    public void drawBloom(Display d, float D, float ox, float oy, Env env) { body.drawBloom(d, D, ox, oy, env); }
}
