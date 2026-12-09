package com.aerial.game.core;

import static com.aerial.game.core.Hero.*;
import static com.aerial.game.core.U.*;

/**
 * The Shadow: a dark twin that hunts the hero. Purely visual (it never touches the mechanics).
 * It does not copy the hero's moves: it flies with its own clawing, reaching gait, keeps a
 * distance that tightens over time and when the hero stumbles, and every so often coils and
 * lunges, swipes or corkscrews. When the hero crashes it closes in and looms over them.
 */
public final class Chaser {
    final Hero body = new Hero(true);

    private static final int LURK = 0, HUNT = 1, COIL = 2, LUNGE = 3, SWIPE = 4, CORK = 5, DART = 6, CATCH = 7;
    private int act = LURK;
    private float actT = 0, actDur = 1, nextAct = 2.5f;
    private float x = -40, y = 244, vy = 0, yLag = 244, time = 0;
    private float dist = 40, dashOff = 0, dartOff = 0, dartDir = 1;
    private float pressure = 0.15f, phase = 0, spinDir = 1;
    private boolean placed = false;
    /** 0..1: how close it is now */
    public float closeness = 0;
    /** set for one frame when it lunges (the hero flinches, a whoosh plays) */
    public boolean lunged = false;

    private final float[] pose = new float[NK];
    // its own vocabulary of poses (none of these are the hero's fall/trick poses)
    private static final float[] HUNT_P = mk(TB, 0.15f, HD, -0.45f, ANS, 2.7f, ANE, 0.4f, AFS, 2.3f, AFE, 0.6f, LNH, -0.25f, LNK, 0.5f, LFH, -0.05f, LFK, 0.9f, EAR, 0.9f);
    private static final float[] COIL_P = mk(TB, 0.55f, HD, -0.6f, ANS, -0.9f, ANE, 1.1f, AFS, -1.1f, AFE, 1.2f, LNH, 1.5f, LNK, 2.1f, LFH, 1.2f, LFK, 2.2f, SY, 0.9f, EAR, -0.7f);
    private static final float[] LUNGE_P = mk(TB, 0.0f, HD, -0.25f, ANS, 3.05f, ANE, 0.0f, AFS, 2.9f, AFE, 0.1f, LNH, -0.3f, LNK, 0.05f, LFH, -0.15f, LFK, 0.15f, SY, 1.1f, EAR, 1.0f);
    private static final float[] STALK_P = mk(TB, 0.7f, HD, -0.9f, ANS, 0.5f, ANE, 1.0f, AFS, 0.2f, AFE, 1.2f, LNH, 0.9f, LNK, 1.7f, LFH, 0.5f, LFK, 1.9f, SY, 0.96f, EAR, 0.2f);
    private static final float[] LOOM_P = mk(TB, -0.15f, HD, 0.55f, ANS, 2.9f, ANE, 1.3f, AFS, 2.5f, AFE, 1.5f, LNH, 0.35f, LNK, 0.9f, LFH, 0.1f, LFK, 1.2f, SY, 1.04f, EAR, 0.8f);

    private void start(int a, float dur) { act = a; actT = 0; actDur = dur; }

    public void reset() { // back to the start: retreat into the gloom
        start(LURK, 1); pressure = 0.15f; nextAct = rand(1.5f, 3); body.reset();
    }

    /** the hero brushed something: the shadow pounces */
    public void heroStumbled() {
        pressure = Math.min(1.2f, pressure + 0.35f);
        if (act == HUNT || act == DART || act == CORK) start(COIL, 0.18f);
    }
    /** a pillar passed: the hero gains a little ground */
    public void heroScored() { pressure = Math.max(0, pressure - 0.05f); }

    public float x() { return x; }

    /** mode as in Hero (0 title, 1 ready, 2 play, 3 dead) */
    public void update(float dt, float hx, float hy, Env env, float scroll, int mode, boolean heroLanded) {
        time += dt; actT += dt; lunged = false;
        float p = Math.min(1, actT / actDur);
        float minX = 17;

        // --- where it wants to be
        float tx, ty;
        if (mode == 3) {
            if (act != CATCH) start(CATCH, 1);
            tx = hx - 17; ty = (heroLanded ? hy - 22 : hy - 14) + sin(time * 2.4f) * 2;
            dist += (hx - tx - dist) * damp(4, dt);
        } else if (mode == 2) {
            pressure = Math.min(1.2f, pressure + dt * 0.05f);
            float want = lerp(38, 24, clamp(pressure, 0, 1)) + sin(time * 0.8f) * 3;
            dist += (want - dist) * damp(1.2f, dt);
            if (act == LURK) start(HUNT, 1);
            tx = hx - dist + dashOff; ty = yLag + dartOff + sin(time * 2.3f) * 3;
        } else {
            if (act != LURK) start(LURK, 1);
            dist += (40 - dist) * damp(2, dt);
            tx = hx - dist + sin(time * 0.7f) * 3; ty = hy + 6 + sin(time * 1.3f) * 6;
        }
        yLag += (hy - yLag) * damp(6, dt); // follows the hero's line a beat late, never step for step
        closeness = clamp((38 - dist + dashOff * 0.5f) / 14, 0, 1);

        // --- actions while hunting
        if (mode == 2) {
            if (act == HUNT) {
                nextAct -= dt;
                if (nextAct <= 0) {
                    float r = rand() * (3 + (closeness > 0.35f ? 2 : 0) + 1.2f + 1.5f);
                    if ((r -= 3) < 0) start(COIL, 0.26f);
                    else if (closeness > 0.35f && (r -= 2) < 0) start(SWIPE, 0.5f);
                    else if ((r -= 1.2f) < 0) { start(CORK, 0.7f); spinDir = chance(0.5f) ? 1 : -1; }
                    else { start(DART, 0.65f); dartDir = hy < 200 ? 1 : (hy > 330 ? -1 : (chance(0.5f) ? 1 : -1)); }
                    nextAct = rand(1.4f, 3.2f) * (1 - 0.35f * closeness);
                }
            } else if (act != CATCH && p >= 1) {
                if (act == COIL) { start(LUNGE, 0.38f); lunged = true; body.fxBoost = 1; }
                else start(HUNT, 1);
            }
        }
        // dash offset: back up on the coil, surge on the lunge, ease back while hunting
        float dashT = act == COIL ? -5 : act == LUNGE ? 11 * (1 - smoothstep((p - 0.55f) / 0.45f)) + 2 : act == SWIPE ? 6 * sin(PI * p) : act == CORK ? 4 * sin(PI * p) : 0;
        dashOff += (dashT - dashOff) * damp(act == LUNGE && p < 0.5f ? 16 : 6, dt);
        float dartT = act == DART ? dartDir * 16 * sin(PI * p) : 0;
        dartOff += (dartT - dartOff) * damp(7, dt);

        // --- move (spring), never off the left edge or into the ground
        if (!placed) { x = tx - 30; y = ty; placed = true; }
        x += (Math.max(minX, tx) - x) * damp(mode == 3 ? 3 : 7, dt);
        vy += ((ty - y) * 70 - vy * 12) * dt;
        y += vy * dt;
        if (mode == 2) { float lim = 30 + 10 * abs(sin(time * 0.6f)); y = clamp(y, hy - lim, hy + lim); } // never lose the hero
        y = Math.min(y, Env.BASEY - 16);

        // --- pose
        float aim = (float) Math.atan2(hy - y, Math.max(12, hx - x));
        float rotT;
        float tempo = 9 + 6 * closeness;
        phase += dt * tempo;
        float s = sin(phase), c = cos(phase);
        switch (act) {
            case LURK: { // hunched, swaying, arms hanging: watching
                System.arraycopy(STALK_P, 0, pose, 0, NK);
                float br = sin(time * 1.6f);
                pose[TB] += br * 0.06f; pose[ANS] += sin(time * 1.1f) * 0.15f; pose[AFS] += sin(time * 1.1f + 1) * 0.15f;
                pose[HD] += (sin(time * 0.5f) > 0.85f ? 0.35f : 0) + br * 0.05f; // a twitch of the head
                pose[LNH] += sin(time * 1.3f) * 0.12f;
                rotT = 0.35f + aim * 0.3f + br * 0.04f;
                break;
            }
            case COIL: {
                mixPose(HUNT_P, COIL_P, easeOut3(p), pose);
                pose[HD] += sin(time * 40) * 0.04f;
                rotT = lerp(1.0f, 0.55f, easeOut3(p)) + aim * 0.5f;
                break;
            }
            case LUNGE: {
                mixPose(COIL_P, LUNGE_P, smoothstep(p * 3), pose);
                if (p > 0.6f) mixPose(pose, HUNT_P, smoothstep((p - 0.6f) / 0.4f), pose);
                pose[ANE] += s * 0.1f;
                rotT = 1.45f + aim * 0.8f;
                break;
            }
            case SWIPE: { // a raking strike with the near arm
                huntPose(s, c);
                float sw = easeInOut(p);
                pose[ANS] = lerp(3.7f, 0.7f, sw); pose[ANE] = 0.2f + sin(PI * p) * 0.6f;
                pose[AFS] = lerp(1.6f, 2.8f, sw); pose[TB] += sin(PI * p) * 0.3f;
                rotT = 1.0f + aim * 0.7f + sin(PI * p) * 0.25f;
                break;
            }
            case CORK: { // a fast barrel roll to close the gap
                huntPose(s, c);
                mixPose(pose, LUNGE_P, sin(PI * p) * 0.7f, pose);
                pose[SX] = cos(easeInOut(p) * TAU * spinDir);
                rotT = 1.25f + aim * 0.7f;
                break;
            }
            case CATCH: { // closes in and looms over the fallen hero, claws up
                System.arraycopy(LOOM_P, 0, pose, 0, NK);
                pose[ANS] += sin(time * 3) * 0.12f; pose[AFS] += sin(time * 3 + 0.8f) * 0.12f;
                pose[ANE] += sin(time * 5) * 0.1f; pose[LNH] += sin(time * 2) * 0.1f;
                rotT = 0.15f + sin(time * 1.5f) * 0.05f;
                break;
            }
            default: { // HUNT and DART: the clawing, reaching chase gait
                huntPose(s, c);
                rotT = 0.85f + aim * 0.6f + clamp(vy / 300, -0.3f, 0.3f);
                if (act == DART) { float d = sin(PI * p); rotT += dartDir * 0.35f * d; pose[EAR] -= 0.5f * d; }
            }
        }
        body.drive(dt, x, y, pose, rotT, false, env, scroll, mode);
    }

    /** arms claw forward one after the other, legs flutter-kick behind, ears pinned back */
    private void huntPose(float s, float c) {
        System.arraycopy(HUNT_P, 0, pose, 0, NK);
        float u = 0.55f + 0.25f * closeness;
        pose[ANS] = 2.15f + s * 1.0f * u; pose[ANE] = 0.3f + Math.max(0, c) * 1.0f;
        pose[AFS] = 2.15f - s * 1.0f * u; pose[AFE] = 0.3f + Math.max(0, -c) * 1.0f;
        pose[LNH] = -0.15f + sin(phase * 1.3f) * 0.45f; pose[LFH] = -0.05f - sin(phase * 1.3f) * 0.45f;
        pose[LNK] = 0.5f + Math.max(0, cos(phase * 1.3f)) * 0.7f; pose[LFK] = 0.6f + Math.max(0, -cos(phase * 1.3f)) * 0.7f;
        pose[TB] += c * 0.05f; pose[HD] += s * 0.04f;
        pose[EAR] = 0.35f + s * 0.12f;
    }

    public void drawPixel(Pix px, Pix add, float k, float scroll, Env env) { body.drawPixel(px, add, k, scroll, env); }
    public void drawBloom(Display d, float D, float ox, float oy, Env env) { body.drawBloom(d, D, ox, oy, env); }
}
