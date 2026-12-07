package com.aerial.game;

import android.graphics.Bitmap;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.LightingColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;

import com.aerial.game.core.Display;
import com.aerial.game.core.Pix;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * {@link Display} on a hardware-accelerated Canvas. Pixel buffers are uploaded to bitmaps only when
 * they changed and drawn with nearest-neighbour scaling; lights use the GPU's additive blending.
 */
final class AndroidDisplay implements Display {
    private Canvas c;
    private int w, h;
    private final Paint pixPaint = new Paint(), addPix = new Paint(), fill = new Paint(), addFill = new Paint(), glowPaint = new Paint(), rayPaint = new Paint();
    private final Rect src = new Rect();
    private final RectF dst = new RectF();
    private final Path path = new Path();
    private final HashMap<Pix, Bitmap> bitmaps = new HashMap<>();
    private final HashMap<Pix, Integer> versions = new HashMap<>();
    private final Paint vigPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Bitmap glowBmp;
    private Bitmap vigBmp;
    private int vigW, vigH;
    /** colour filters for the white glow sprite, one per colour (bounded) */
    private final LinkedHashMap<Integer, LightingColorFilter> filters = new LinkedHashMap<Integer, LightingColorFilter>(32, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Integer, LightingColorFilter> e) { return size() > 64; }
    };

    AndroidDisplay() {
        pixPaint.setFilterBitmap(false); pixPaint.setAntiAlias(false); pixPaint.setDither(false);
        addPix.setFilterBitmap(false); additive(addPix);
        fill.setStyle(Paint.Style.FILL); fill.setAntiAlias(false);
        addFill.setStyle(Paint.Style.FILL); additive(addFill);
        glowPaint.setFilterBitmap(true); additive(glowPaint);
        rayPaint.setStyle(Paint.Style.FILL); rayPaint.setAntiAlias(true); additive(rayPaint);
        // radial light profile: 1 at the centre, 0.45 at a quarter of the radius, 0 at the edge
        int n = 128;
        int[] px = new int[n * n];
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            double d = Math.hypot(x + 0.5 - n / 2.0, y + 0.5 - n / 2.0) / (n / 2.0);
            double f = d >= 1 ? 0 : d < 0.25 ? 1 - d / 0.25 * 0.55 : 0.45 * (1 - (d - 0.25) / 0.75);
            px[y * n + x] = ((int) Math.round(f * 255) << 24) | 0xffffff;
        }
        glowBmp = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888);
    }
    private static void additive(Paint p) {
        if (Build.VERSION.SDK_INT >= 29) p.setBlendMode(BlendMode.PLUS);
        else p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
    }

    void begin(Canvas canvas, int width, int height) { c = canvas; w = width; h = height; }

    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public void clear(int rgb) { c.drawColor(0xff000000 | rgb); }

    private Bitmap upload(Pix p) {
        Bitmap b = bitmaps.get(p);
        if (b == null || b.getWidth() != p.w || b.getHeight() != p.h) {
            if (b != null) b.recycle();
            b = Bitmap.createBitmap(p.w, p.h, Bitmap.Config.ARGB_8888);
            bitmaps.put(p, b);
            versions.remove(p);
        }
        Integer v = versions.get(p);
        if (v == null || v != p.version) {
            b.setPixels(p.p, 0, p.w, 0, 0, p.w, p.h); // straight (unpremultiplied) ARGB, as Pix stores it
            versions.put(p, p.version);
        }
        return b;
    }

    @Override public void pix(Pix p, float x, float y, float pw, float ph, boolean add) {
        Bitmap b = upload(p);
        src.set(0, 0, p.w, p.h);
        dst.set(x, y, x + pw, y + ph);
        c.drawBitmap(b, src, dst, add ? addPix : pixPaint);
    }

    @Override public void rect(float x, float y, float rw, float rh, int rgb, float a, boolean add) {
        if (a <= 0.002f) return;
        Paint p = add ? addFill : fill;
        p.setColor((Math.min(255, Math.round(a * 255)) << 24) | (rgb & 0xffffff));
        c.drawRect(x, y, x + rw, y + rh, p);
    }

    @Override public void glow(int rgb, float cx, float cy, float r, float a) {
        if (a <= 0.002f || r <= 0) return;
        Integer key = rgb & 0xffffff;
        LightingColorFilter f = filters.get(key);
        if (f == null) { f = new LightingColorFilter(key, 0); filters.put(key, f); }
        glowPaint.setColorFilter(f);
        glowPaint.setAlpha(Math.min(255, Math.round(a * 255)));
        src.set(0, 0, glowBmp.getWidth(), glowBmp.getHeight());
        dst.set(cx - r, cy - r, cx + r, cy + r);
        c.drawBitmap(glowBmp, src, dst, glowPaint);
    }

    @Override public void ray(float sx, float sy, float x1, float y1, float x2, float y2, int rgb, float a, float len) {
        if (a <= 0.002f) return;
        int col = (Math.min(255, Math.round(a * 255)) << 24) | (rgb & 0xffffff);
        rayPaint.setShader(new RadialGradient(sx, sy, len, col, rgb & 0xffffff, Shader.TileMode.CLAMP));
        path.rewind();
        path.moveTo(sx, sy); path.lineTo(x1, y1); path.lineTo(x2, y2); path.close();
        c.drawPath(path, rayPaint);
        rayPaint.setShader(null);
    }

    @Override public void vignette(float x, float y, float vw, float vh) {
        int bw = Math.max(8, Math.round(vw / 4)), bh = Math.max(8, Math.round(vh / 4));
        if (vigBmp == null || bw != vigW || bh != vigH) {
            vigW = bw; vigH = bh;
            if (vigBmp != null) vigBmp.recycle();
            vigBmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas vc = new Canvas(vigBmp);
            Paint p = new Paint();
            p.setShader(new RadialGradient(bw / 2f, bh / 2f, (float) Math.hypot(bw, bh) * 0.62f,
                    new int[]{0x00080418, 0x00080418, 0x8c080418}, new float[]{0, Math.min(bw, bh) * 0.35f / ((float) Math.hypot(bw, bh) * 0.62f), 1}, Shader.TileMode.CLAMP));
            vc.drawRect(0, 0, bw, bh, p);
        }
        src.set(0, 0, vigW, vigH);
        dst.set(x, y, x + vw, y + vh);
        c.drawBitmap(vigBmp, src, dst, vigPaint);
    }

    @Override public void clip(float x, float y, float cw, float ch) { c.save(); c.clipRect(x, y, x + cw, y + ch); }
    @Override public void unclip() { c.restore(); }

    void release() {
        for (Bitmap b : bitmaps.values()) b.recycle();
        bitmaps.clear(); versions.clear();
    }
}
