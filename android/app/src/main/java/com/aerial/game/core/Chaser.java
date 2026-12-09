package com.aerial.game.core;

import static com.aerial.game.core.Hero.*;
import static com.aerial.game.core.U.*;

/**
 * The Shadow: a dark twin that hunts the hero. Purely visual (it never touches the mechanics).
 * It does not copy the hero's moves: it has its own fluid, predatory flight (clawing strokes that
 * melt into swooping glides, a body wave running head to toe) and its own acrobatics: pounce
 * flips, backflip feints, twisting dives, aerial kicks, barrel rolls and lunges. It presses closer
 * over time and when the hero stumbles, and looms over the hero after a crash.
 */
public final class Chaser {
    final Hero body = new Hero(true);

    private static final int LURK = 0, HUNT = 1, COIL = 2, LUNGE = 3, SWIPE = 4, CORK = 5, DART = 6, CATCH = 7,
            POUNCE = 8, BACKFLIP = 9, TWISTER = 10, AERIAL = 11;
    private int act = LURK;
    private float actT = 0, actDur = 1, nextAct = 2.5f;
    private float x = -40, y = 244, vx = 0, vy = 0, yLag = 244, time = 0;
    private float dist = 62, dashOff = 0, dartOff = 0, dartDir = 1;
    private float pressure = 0.15f, phase = 0, tempo = 9, spinDir = 1;
    private float spin0 = 0; // whole turns already completed by flips
    private float glide = 0, glideT = 0, glideNext = 1.5f;
    private boolean placed = false, flinchSent = false;
    /** 0..1: how close it is now */
    public float closeness = 0;
    /** set for one frame when it strikes (the hero flinches, a whoosh plays) */
    public boolean lunged = false;

    private final float[] pose = new float[NK], tmp = new float[NK];
    // its own vocabulary of poses
    private static final float[] HUNT_P = mk(TB, 0.15f, HD, -0.45f, ANS, 2.2f, ANE, 0.4f, AFS, 2.0f, AFE, 0.6f, LNH, -0.25f, LNK, 0.5f, LFH, -0.05f, LFK, 0.9f, EAR, 0.4f);
    private static final float[] GLIDE_P = mk(TB, 0.3f, HD, -0.35f, ANS, -1.25f, ANE, 0.35f, AFS, -1.45f, AFE, 0.4f, LNH, -0.35f, LNK, 0.25f, LFH, -0.2f, LFK, 0.45f, EAR, 0.9f);
    private static final float[] COIL_P = mk(TB, 0.55f, HD, -0.6f, ANS, -0.9f, ANE, 1.1f, AFS, -1.1f, AFE, 1.2f, LNH, 1.5f, LNK, 2.1f, LFH, 1.2f, LFK, 2.2f, SY, 0.92f, EAR, -0.7f);
    private static final float[] LUNGE_P = mk(TB, 0.0f, HD, -0.25f, ANS, 3.05f, ANE, 0.0f, AFS, 2.9f, AFE, 0.1f, LNH, -0.3f, LNK, 0.05f, LFH, -0.15f, LFK, 0.15f, SY, 1.08f, EAR, 1.0f);
    private static final float[] BALL_P = mk(TB, 0.7f, HD, 0.6f, ANS, 1.0f, ANE, 2.3f, AFS, 0.8f, AFE, 2.4f, LNH, 2.4f, LNK, 2.6f, LFH, 2.2f, LFK, 2.7f, SY, 0.95f, EAR, -0.8f);
    private static final float[] JACK_P = mk(TB, 1.0f, HD, 0.2f, ANS, 2.6f, ANE, 0.1f, AFS, 2.4f, AFE, 0.2f, LNH, 2.5f, LNK, 0.1f, LFH, 2.3f, LFK, 0.2f, EAR, -0.4f);
    private static final float[] BOW_P = mk(TB, -0.5f, HD, -0.7f, ANS, -2.5f, ANE, 0.3f, AFS, -2.2f, AFE, 0.4f, LNH, -0.7f, LNK, 1.1f, LFH, -0.4f, LFK, 1.4f, EAR, 0.9f);
    private static final float[] SWEEP_P = mk(TB, -0.1f, HD, -0.3f, ANS, 0.9f, ANE, 1.8f, AFS, 0.7f, AFE, 1.9f, LNH, 1.9f, LNK, 0.05f, LFH, -1.3f, LFK, 0.3f, EAR, 0.6f);
    private static final float[] RAKE_P = mk(TB, 0.1f, HD, -0.4f, ANS, 2.4f, ANE, 0.9f, AFS, -1.9f, AFE, 1.0f, LNH, 0.6f, LNK, 1.0f, LFH, -0.6f, LFK, 1.1f, EAR, 0.8f);
    private static final float[] STALK_P = mk(TB, 0.7f, HD, -0.9f, ANS, 0.5f, ANE, 1.0f, AFS, 0.2f, AFE, 1.2f, LNH, 0.9f, LNK, 1.7f, LFH, 0.5f, LFK, 1.9f, SY, 0.96f, EAR, 0.2f);
    private static final float[] LOOM_P = mk(TB, -0.15f, HD, 0.55f, ANS, 2.9f, ANE, 1.3f, AFS, 2.5f, AFE, 1.5f, LNH, 0.35f, LNK, 0.9f, LFH, 0.1f, LFK, 1.2f, SY, 1.04f, EAR, 0.8f);

    public Chaser() { body.soft = 0.55f; } // loose, flowing limbs

    private void start(int a, float dur, float blend) {
        // fold finished flips into whole turns so angles never grow without bound
        if (abs(spin0) >= TAU - 1e-3f) { float t = Math.round(spin0 / TAU) * TAU; spin0 -= t; body.shiftRot(-t); }
        act = a; actT = 0; actDur = dur; flinchSent = false;
        body.beginBlend(blend);
    }

    public void reset() { // back to the start: retreat into the gloom
        start(LURK, 1, 0.6f); pressure = 0.15f; nextAct = rand(1.2f, 2.2f); body.reset();
    }

    /** the hero brushed something: the shadow pounces (it never stumbles itself) */
    public void heroStumbled() {
        pressure = Math.min(1.2f, pressure + 0.35f);
        if (act == HUNT || act == DART) { if (chance(0.5f)) start(COIL, 0.18f, 0.1f); else { flipTurns = 1; start(POUNCE, 0.75f, 0.1f); } }
    }
    /** a pillar passed: the hero gains a little ground */
    public void heroScored() { pressure = Math.max(0, pressure - 0.05f); }

    public float x() { return x; }

    private float strike(float p, float at) { // signal the hero once, when the blow lands
        if (!flinchSent && p >= at) { flinchSent = true; lunged = true; body.fxBoost = 1; }
        return p;
    }

    /** mode as in Hero (0 title, 1 ready, 2 play, 3 dead) */
    public void update(float dt, float hx, float hy, Env env, float scroll, int mode, boolean heroLanded) {
        time += dt; actT += dt; lunged = false;
        float p = Math.min(1, actT / actDur);
        float minX = 17;

        // --- where it wants to be
        float tx, ty;
        if (mode == 3) {
            if (act != CATCH) start(CATCH, 1, 0.35f);
            tx = hx - 18; ty = (heroLanded ? hy - 22 : hy - 14) + sin(time * 2.4f) * 2;
            dist += (hx - tx - dist) * damp(4, dt);
        } else if (mode == 2) {
            pressure = Math.min(1.2f, pressure + dt * 0.05f);
            float want = lerp(66, 40, clamp(pressure, 0, 1)) + sin(time * 0.8f) * 4 + sin(time * 0.31f) * 3;
            dist += (want - dist) * damp(1.2f, dt);
            if (act == LURK) { start(HUNT, 1, 0.5f); nextAct = rand(0.8f, 1.6f); }
            tx = hx - dist + dashOff; ty = yLag + dartOff + sin(time * 2.3f) * 4 + sin(time * 0.9f) * 3;
        } else {
            if (act != LURK) start(LURK, 1, 0.6f);
            dist += (62 - dist) * damp(2, dt);
            tx = hx - dist + sin(time * 0.7f) * 4; ty = hy + 6 + sin(time * 1.3f) * 7;
        }
        yLag += (hy - yLag) * damp(5, dt); // follows the hero's line a beat late, never step for step
        closeness = clamp((66 - dist + dashOff * 0.5f) / 26, 0, 1);

        // --- actions while hunting
        if (mode == 2) {
            if (act == HUNT) {
                nextAct -= dt;
                if (nextAct <= 0) { pickAction(hy); nextAct = rand(0.9f, 2.2f) * (1 - 0.3f * closeness); }
            } else if (act != CATCH && p >= 1) {
                if (act == COIL) { start(LUNGE, 0.4f, 0.06f); lunged = true; body.fxBoost = 1; }
                else {
                    if (act == POUNCE || act == AERIAL || act == TWISTER) spin0 += flipTurns() * TAU;
                    else if (act == BACKFLIP) spin0 -= TAU;
                    start(HUNT, 1, 0.3f);
                }
            }
        }
        // dash: lunges and flips surge forward, feints drop back
        float dashT;
        switch (act) {
            case COIL: dashT = -7; break;
            case LUNGE: dashT = 18 * (1 - smoothstep((p - 0.5f) / 0.5f)) + 2; break;
            case SWIPE: dashT = 9 * sin(PI * p); break;
            case CORK: dashT = 7 * sin(PI * p); break;
            case POUNCE: dashT = p < 0.3f ? -6 * sin(PI * p / 0.3f) : 17 * sin(PI * (p - 0.3f) / 0.7f); break;
            case BACKFLIP: dashT = -10 * sin(PI * p) + (p > 0.7f ? 12 * sin(PI * (p - 0.7f) / 0.3f) : 0); break;
            case TWISTER: dashT = 9 * sin(PI * p); break;
            case AERIAL: dashT = 12 * sin(PI * p); break;
            default: dashT = 0;
        }
        dashOff += (dashT - dashOff) * damp(9, dt);
        float dartT = act == DART ? dartDir * 18 * sin(PI * p) : act == TWISTER ? dartDir * 14 * sin(PI * p)
                : act == BACKFLIP ? -12 * sin(PI * p) : act == POUNCE ? -6 * sin(PI * Math.min(1, p * 1.6f)) : 0;
        dartOff += (dartT - dartOff) * damp(7, dt);

        // --- move on springs (a touch of overshoot: it flows, it doesn't snap)
        if (!placed) { x = tx - 40; y = ty; placed = true; }
        vx += ((Math.max(minX, tx) - x) * (mode == 3 ? 18 : 45) - vx * (mode == 3 ? 7 : 9)) * dt;
        x += vx * dt;
        vy += ((ty - y) * 55 - vy * 10) * dt;
        y += vy * dt;
        if (mode == 2) { float lim = 38 + 12 * abs(sin(time * 0.6f)); y = clamp(y, hy - lim, hy + lim); } // never lose the hero
        if (y > Env.BASEY - 16) { y = Env.BASEY - 16; vy = Math.min(vy, 0); }
        x = Math.max(x, minX - 6);

        // --- pose
        float aim = (float) Math.atan2(hy - y, Math.max(16, hx - x));
        float bank = clamp(vy / 260, -0.35f, 0.35f) + clamp(vx / 300, -0.2f, 0.25f);
        float tempoT = 7.5f + 6 * closeness + (act == HUNT ? 0 : 2);
        tempo += (tempoT - tempo) * damp(2, dt);
        phase += dt * tempo;
        float base = 0.8f + aim * 0.55f + bank; // the travelling lean
        float rotT;
        switch (act) {
            case LURK: { // hunched, swaying, arms hanging: watching
                System.arraycopy(STALK_P, 0, pose, 0, NK);
                float br = sin(time * 1.6f);
                pose[TB] += br * 0.08f; pose[ANS] += sin(time * 1.1f) * 0.2f; pose[AFS] += sin(time * 1.1f + 1) * 0.2f;
                pose[HD] += smoothstep((sin(time * 0.5f) - 0.7f) / 0.2f) * 0.4f + br * 0.06f; // the head cocks, listening
                pose[LNH] += sin(time * 1.3f) * 0.15f; pose[LFH] += sin(time * 1.3f + 0.7f) * 0.15f;
                pose[EAR] += sin(time * 0.9f) * 0.2f;
                rotT = 0.35f + aim * 0.3f + br * 0.05f + spin0;
                break;
            }
            case COIL: {
                mixPose(HUNT_P, COIL_P, easeOut3(p), pose);
                pose[HD] += sin(time * 40) * 0.04f;
                rotT = lerp(base, 0.5f + aim * 0.4f, easeOut3(p)) + spin0;
                break;
            }
            case LUNGE: {
                mixPose(COIL_P, LUNGE_P, smoothstep(p * 3), pose);
                if (p > 0.6f) mixPose(pose, HUNT_P, smoothstep((p - 0.6f) / 0.4f), pose);
                rotT = 1.4f + aim * 0.8f + spin0;
                break;
            }
            case SWIPE: { // a raking strike with the near arm
                gait(); strike(p, 0.45f);
                float sw = easeInOut(p);
                pose[ANS] = lerp(3.7f, 0.7f, sw); pose[ANE] = 0.2f + sin(PI * p) * 0.6f;
                pose[AFS] = lerp(1.6f, 2.8f, sw); pose[TB] += sin(PI * p) * 0.3f;
                rotT = base + 0.2f + sin(PI * p) * 0.3f + spin0;
                break;
            }
            case CORK: { // barrel roll to close the gap
                gait();
                mixPose(pose, LUNGE_P, sin(PI * p) * 0.7f, pose);
                pose[SX] = cos(easeInOut(p) * TAU * spinDir);
                rotT = base + 0.35f + spin0;
                break;
            }
            case POUNCE: { // gather, forward somersault, open into a claw strike
                strike(p, 0.78f);
                float f = smoothstep((p - 0.12f) / 0.62f);
                if (p < 0.2f) mixPose(HUNT_P, BALL_P, smoothstep(p / 0.2f), pose);
                else if (p < 0.7f) { System.arraycopy(BALL_P, 0, pose, 0, NK); pose[ANE] += sin(phase) * 0.1f; }
                else mixPose(BALL_P, LUNGE_P, smoothstep((p - 0.7f) / 0.18f), pose);
                if (p > 0.88f) mixPose(pose, HUNT_P, smoothstep((p - 0.88f) / 0.12f), pose);
                rotT = base + spin0 + TAU * f + sin(PI * p) * 0.2f;
                break;
            }
            case BACKFLIP: { // feint: drop back with a backflip, snap out of it forward
                if (p < 0.2f) mixPose(HUNT_P, BOW_P, smoothstep(p / 0.2f), pose);
                else if (p < 0.65f) mixPose(BOW_P, JACK_P, smoothstep((p - 0.2f) / 0.3f), pose);
                else mixPose(JACK_P, LUNGE_P, smoothstep((p - 0.65f) / 0.2f), pose);
                if (p > 0.85f) mixPose(pose, HUNT_P, smoothstep((p - 0.85f) / 0.15f), pose);
                rotT = base + spin0 - TAU * smoothstep((p - 0.1f) / 0.65f);
                break;
            }
            case TWISTER: { // twisting dive: a full flip with two twists, stretched like a blade
                strike(p, 0.85f);
                mixPose(HUNT_P, LUNGE_P, smoothstep(p / 0.25f) * (1 - smoothstep((p - 0.8f) / 0.2f)), pose);
                pose[ANS] = lerp(pose[ANS], 0.3f, sin(PI * p) * 0.6f); pose[AFS] = lerp(pose[AFS], 0.1f, sin(PI * p) * 0.6f);
                pose[SX] = cos(easeInOut(clamp((p - 0.1f) / 0.8f, 0, 1)) * TAU * 2 * spinDir);
                rotT = base + spin0 + TAU * flipTurns() * easeInOut(clamp((p - 0.05f) / 0.85f, 0, 1));
                break;
            }
            case AERIAL: { // side flip with a sweeping kick, arms raking
                strike(p, 0.6f);
                float f = smoothstep(p / 0.25f) * (1 - smoothstep((p - 0.75f) / 0.25f));
                mixPose(HUNT_P, chanceSweep ? SWEEP_P : RAKE_P, f, pose);
                pose[LNH] += sin(PI * p) * 0.5f;
                rotT = base + spin0 + TAU * flipTurns() * easeInOut(clamp((p - 0.08f) / 0.8f, 0, 1));
                break;
            }
            case CATCH: { // closes in and looms over the fallen hero, claws up
                System.arraycopy(LOOM_P, 0, pose, 0, NK);
                pose[ANS] += sin(time * 3) * 0.15f; pose[AFS] += sin(time * 3 + 0.8f) * 0.15f;
                pose[ANE] += sin(time * 5) * 0.12f; pose[LNH] += sin(time * 2) * 0.12f; pose[LFH] += sin(time * 2 + 1) * 0.12f;
                pose[EAR] += sin(time * 1.7f) * 0.15f;
                rotT = 0.15f + sin(time * 1.5f) * 0.06f + spin0;
                break;
            }
            default: { // HUNT and DART: the chase gait
                gait();
                rotT = base + spin0;
                if (act == DART) { float d = sin(PI * p); rotT += dartDir * 0.4f * d; pose[EAR] += 0.4f * d; pose[TB] += 0.2f * d; }
            }
        }
        // glide/claw rhythm changes on its own clock
        glideT += dt;
        if (glideT > glideNext) { glideT = 0; glideNext = rand(0.8f, 2.2f); glideTarget = glideTarget > 0.5f ? 0 : (chance(0.7f) ? 1 : 0.5f); }
        glide += (glideTarget - glide) * damp(2.2f, dt);
        body.drive(dt, x, y, pose, rotT, true, env, scroll, mode);
    }
    private float glideTarget = 0;
    private boolean chanceSweep = true;
    private float flipTurns = 1;
    private float flipTurns() { return flipTurns; }

    private void pickAction(float hy) {
        boolean close = closeness > 0.3f;
        float[] w = {2.2f, close ? 1.5f : 0.3f, 1, 1, 2, 1.2f, 1.3f, 1.5f}; // lunge, swipe, roll, dart, pounce, backflip, twister, aerial
        float tot = 0; for (float v : w) tot += v;
        float r = rand() * tot; int i = 0;
        while (i < w.length - 1 && (r -= w[i]) > 0) i++;
        spinDir = chance(0.5f) ? 1 : -1;
        dartDir = hy < 200 ? 1 : (hy > 330 ? -1 : (chance(0.5f) ? 1 : -1));
        switch (i) {
            case 0: start(COIL, 0.26f, 0.15f); break;
            case 1: start(SWIPE, 0.5f, 0.12f); break;
            case 2: start(CORK, 0.7f, 0.15f); break;
            case 3: start(DART, 0.7f, 0.2f); break;
            case 4: flipTurns = 1; start(POUNCE, rand(0.7f, 0.85f), 0.12f); break;
            case 5: start(BACKFLIP, rand(0.8f, 0.95f), 0.12f); break;
            case 6: flipTurns = chance(0.6f) ? 1 : 0; start(TWISTER, rand(0.85f, 1.0f), 0.15f); break;
            default: flipTurns = chance(0.25f) ? 2 : 1; chanceSweep = chance(0.5f); start(AERIAL, 0.7f + 0.25f * (flipTurns - 1), 0.12f);
        }
    }

    /** the travelling motion: clawing strokes that melt into swooping glides, a wave running down the body */
    private void gait() {
        float s = sin(phase), c = cos(phase);
        float u = 0.6f + 0.3f * closeness;
        System.arraycopy(HUNT_P, 0, pose, 0, NK);
        pose[ANS] = 2.1f + s * 1.05f * u; pose[ANE] = 0.35f + (1 + c) * 0.45f;
        pose[AFS] = 2.1f - s * 1.05f * u; pose[AFE] = 0.35f + (1 - c) * 0.45f;
        float lp = phase - 1.1f; // legs follow the arms a beat later
        pose[LNH] = -0.2f + sin(lp * 1.0f) * 0.5f; pose[LFH] = -0.05f - sin(lp * 1.0f) * 0.5f;
        pose[LNK] = 0.55f + (1 + cos(lp)) * 0.35f; pose[LFK] = 0.65f + (1 - cos(lp)) * 0.35f;
        // body wave: torso leads, head counters, ears trail
        float wv = sin(phase * 0.5f);
        pose[TB] += wv * 0.12f; pose[HD] -= wv * 0.1f; pose[EAR] += sin(phase * 0.5f - 1.2f) * 0.25f;
        // swoop: arms sweep back into a glide, legs stream together
        if (glide > 0.01f) {
            float gw = sin(time * 3.1f);
            mixPose(pose, GLIDE_P, glide, tmp);
            System.arraycopy(tmp, 0, pose, 0, NK);
            pose[ANS] += gw * 0.15f * glide; pose[AFS] += gw * 0.15f * glide; pose[LNH] += sin(time * 4) * 0.12f * glide;
        }
    }

    public void drawPixel(Pix px, Pix add, float k, float scroll, Env env) { body.drawPixel(px, add, k, scroll, env); }
    public void drawBloom(Display d, float D, float ox, float oy, Env env) { body.drawBloom(d, D, ox, oy, env); }
}
