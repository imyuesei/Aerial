package com.aerial.game;

import android.content.Context;
import android.graphics.Canvas;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowInsets;

import com.aerial.game.core.Game;

import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The game surface. A dedicated render thread, paced by Choreographer (vsync), runs the update and
 * draws into a hardware-accelerated canvas. Touches are delivered unbuffered (as soon as the panel
 * reports them, not batched to the next frame) and applied at the start of the very next frame.
 */
final class GameView extends SurfaceView implements SurfaceHolder.Callback, Choreographer.FrameCallback {
    final Game game;
    private final AndroidDisplay display = new AndroidDisplay();
    private final ConcurrentLinkedQueue<float[]> touches = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<Runnable> tasks = new ConcurrentLinkedQueue<>();
    private HandlerThread thread;
    private Handler handler;
    private volatile SurfaceHolder holder;
    private volatile boolean resumed, hasSurface, frameScheduled;
    private volatile int surfW, surfH;
    private long lastFrame;

    GameView(Context ctx, Game game) {
        super(ctx);
        this.game = game;
        getHolder().addCallback(this);
        setFocusable(true);
        setKeepScreenOn(true);
    }

    // ------------------------------------------------------------------ lifecycle
    void onResume() {
        resumed = true;
        if (thread == null) {
            thread = new HandlerThread("aerial-render", Process.THREAD_PRIORITY_DISPLAY);
            thread.start();
            handler = new Handler(thread.getLooper());
        }
        schedule();
    }
    void onPause() {
        resumed = false;
        runOnGame(game::onHide);
    }
    void onDestroy() {
        resumed = false;
        if (thread != null) {
            handler.post(display::release);
            thread.quitSafely();
            thread = null;
        }
    }
    /** run something on the game thread before the next frame */
    void runOnGame(Runnable r) { tasks.add(r); }

    private void schedule() {
        if (handler == null || frameScheduled || !resumed || !hasSurface) return;
        frameScheduled = true;
        handler.post(() -> { lastFrame = 0; Choreographer.getInstance().postFrameCallback(this); });
    }

    @Override public void surfaceCreated(SurfaceHolder h) { holder = h; }
    @Override public void surfaceChanged(SurfaceHolder h, int format, int width, int height) {
        holder = h; surfW = width; surfH = height; hasSurface = true;
        schedule();
    }
    @Override public void surfaceDestroyed(SurfaceHolder h) {
        hasSurface = false;
        // wait until the render thread has let go of the surface
        Handler hd = handler;
        if (hd != null) {
            final Object lock = new Object();
            synchronized (lock) {
                hd.post(() -> { synchronized (lock) { lock.notify(); } });
                try { lock.wait(300); } catch (InterruptedException ignored) { }
            }
        }
    }

    // ------------------------------------------------------------------ frame
    @Override public void doFrame(long frameTimeNanos) {
        if (!resumed || !hasSurface) { frameScheduled = false; return; }
        Choreographer.getInstance().postFrameCallback(this);
        float dt = lastFrame == 0 ? 1 / 60f : (frameTimeNanos - lastFrame) / 1e9f;
        lastFrame = frameTimeNanos;
        dt = Math.max(0, Math.min(0.05f, dt));
        Runnable r;
        while ((r = tasks.poll()) != null) r.run();
        int w = surfW, h = surfH;
        game.resize(w, h, getResources().getDisplayMetrics().density);
        // input first: a tap changes this very frame
        float[] t;
        while ((t = touches.poll()) != null) game.touch(t[0], t[1]);
        game.update(dt);
        SurfaceHolder sh = holder;
        Canvas c = null;
        try {
            c = Build.VERSION.SDK_INT >= 26 ? sh.lockHardwareCanvas() : sh.lockCanvas();
            if (c == null) return;
            display.begin(c, w, h);
            game.render(display);
        } catch (IllegalStateException | IllegalArgumentException e) {
            c = null; // surface went away mid-frame
        } finally {
            if (c != null) try { sh.unlockCanvasAndPost(c); } catch (IllegalStateException ignored) { }
        }
    }

    // ------------------------------------------------------------------ input
    @Override public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_POINTER_DOWN) {
            if (a == MotionEvent.ACTION_DOWN && Build.VERSION.SDK_INT >= 30) requestUnbufferedDispatch(e);
            int i = e.getActionIndex();
            touches.add(new float[]{e.getX(i), e.getY(i)});
        }
        return true;
    }

    @Override public WindowInsets onApplyWindowInsets(WindowInsets in) {
        int top = in.getSystemWindowInsetTop();
        if (Build.VERSION.SDK_INT >= 28 && in.getDisplayCutout() != null) top = Math.max(top, in.getDisplayCutout().getSafeInsetTop());
        final float inset = top;
        runOnGame(() -> game.topInset = inset);
        return super.onApplyWindowInsets(in);
    }
}
