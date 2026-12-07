package com.aerial.game.core;

import java.util.Arrays;

/**
 * Software pixel buffer for the low-resolution pixel-art world (straight-alpha ARGB ints).
 * Everything at art resolution is drawn here with exact pixels, then the display scales it up.
 */
public final class Pix {
    public int w, h;
    public int[] p;
    /** bumps whenever the contents change, so the display knows when to re-upload */
    public int version;

    public Pix(int w, int h) { resize(w, h); }

    public void resize(int w, int h) {
        this.w = Math.max(1, w); this.h = Math.max(1, h);
        p = new int[this.w * this.h];
        version++;
    }

    public void clear() { Arrays.fill(p, 0); version++; }
    public void touch() { version++; }

    // ------------------------------------------------------------ blending primitives
    private static int over(int d, int sr, int sg, int sb, int sa) {
        if (sa >= 255) return 0xff000000 | (sr << 16) | (sg << 8) | sb;
        if (sa <= 0) return d;
        int da = d >>> 24;
        if (da == 0) return (sa << 24) | (sr << 16) | (sg << 8) | sb;
        int dr = (d >> 16) & 255, dg = (d >> 8) & 255, db = d & 255;
        if (da == 255) {
            int ia = 255 - sa;
            return 0xff000000 | (((sr * sa + dr * ia) / 255) << 16) | (((sg * sa + dg * ia) / 255) << 8) | ((sb * sa + db * ia) / 255);
        }
        int oa = sa + da * (255 - sa) / 255;
        int k = da * (255 - sa) / 255;
        int r = (sr * sa + dr * k) / oa, g = (sg * sa + dg * k) / oa, b = (sb * sa + db * k) / oa;
        return (oa << 24) | (r << 16) | (g << 8) | b;
    }
    /** additive ("lighter"): sums premultiplied colour */
    private static int add(int d, int sr, int sg, int sb, int sa) {
        if (sa <= 0) return d;
        int da = d >>> 24;
        int dr = (d >> 16) & 255, dg = (d >> 8) & 255, db = d & 255;
        int pr = sr * sa / 255 + dr * da / 255, pg = sg * sa / 255 + dg * da / 255, pb = sb * sa / 255 + db * da / 255;
        int oa = Math.min(255, sa + da);
        if (oa == 0) return 0;
        int r = Math.min(255, pr * 255 / oa), g = Math.min(255, pg * 255 / oa), b = Math.min(255, pb * 255 / oa);
        return (oa << 24) | (r << 16) | (g << 8) | b;
    }

    // ------------------------------------------------------------ drawing
    public void set(int x, int y, int rgb, float a) {
        if (x < 0 || y < 0 || x >= w || y >= h) return;
        int i = y * w + x;
        p[i] = over(p[i], (rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, a8(a));
    }
    private static int a8(float a) { return a >= 1 ? 255 : (a <= 0 ? 0 : (int) (a * 255 + 0.5f)); }

    public void rect(int x, int y, int rw, int rh, int rgb, float a) { rect(x, y, rw, rh, rgb, a, false); }

    public void rect(int x, int y, int rw, int rh, int rgb, float a, boolean additive) {
        int x0 = Math.max(0, x), y0 = Math.max(0, y), x1 = Math.min(w, x + rw), y1 = Math.min(h, y + rh);
        if (x0 >= x1 || y0 >= y1) return;
        int sa = a8(a);
        if (sa == 0) return;
        int sr = (rgb >> 16) & 255, sg = (rgb >> 8) & 255, sb = rgb & 255;
        if (!additive && sa == 255) {
            int v = 0xff000000 | (rgb & 0xffffff);
            for (int yy = y0; yy < y1; yy++) Arrays.fill(p, yy * w + x0, yy * w + x1, v);
            return;
        }
        for (int yy = y0; yy < y1; yy++) {
            int o = yy * w;
            for (int xx = x0; xx < x1; xx++) p[o + xx] = additive ? add(p[o + xx], sr, sg, sb, sa) : over(p[o + xx], sr, sg, sb, sa);
        }
    }
    public void rect(float x, float y, float rw, float rh, int rgb, float a) { rect(U.round(x), U.round(y), U.round(rw), U.round(rh), rgb, a, false); }

    /** crisp pixel disc (same shape as the web version) */
    public void disc(float cxf, float cyf, float rf, int rgb, float a, boolean additive) {
        int cx = U.round(cxf), cy = U.round(cyf), r = Math.max(0, U.round(rf));
        for (int dy = -r; dy <= r; dy++) {
            int ww = (int) Math.floor(Math.sqrt(r * r - dy * dy + r * 0.8));
            rect(cx - ww, cy + dy, ww * 2 + 1, 1, rgb, a, additive);
        }
    }

    /** copies another buffer onto this one (source-over or additive) with global alpha */
    public void blit(Pix s, int dx, int dy, float alpha, boolean additive) {
        blit(s, 0, 0, s.w, s.h, dx, dy, alpha, additive);
    }
    public void blit(Pix s, int dx, int dy) { blit(s, 0, 0, s.w, s.h, dx, dy, 1, false); }

    public void blit(Pix s, int sx, int sy, int sw, int sh, int dx, int dy, float alpha, boolean additive) {
        int ga = a8(alpha);
        if (ga == 0) return;
        // clip against source
        if (sx < 0) { dx -= sx; sw += sx; sx = 0; }
        if (sy < 0) { dy -= sy; sh += sy; sy = 0; }
        sw = Math.min(sw, s.w - sx); sh = Math.min(sh, s.h - sy);
        // clip against destination
        if (dx < 0) { sx -= dx; sw += dx; dx = 0; }
        if (dy < 0) { sy -= dy; sh += dy; dy = 0; }
        sw = Math.min(sw, w - dx); sh = Math.min(sh, h - dy);
        if (sw <= 0 || sh <= 0) return;
        int[] sp = s.p;
        for (int yy = 0; yy < sh; yy++) {
            int so = (sy + yy) * s.w + sx, doff = (dy + yy) * w + dx;
            for (int xx = 0; xx < sw; xx++) {
                int c = sp[so + xx];
                int ca = c >>> 24;
                if (ca == 0) continue;
                int sa = ga == 255 ? ca : ca * ga / 255;
                int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
                p[doff + xx] = additive ? add(p[doff + xx], r, g, b, sa) : over(p[doff + xx], r, g, b, sa);
            }
        }
    }

    /** nearest-neighbour scaled copy (source-over) */
    public void blitScaled(Pix s, int dx, int dy, int dw, int dh, float alpha) {
        if (dw <= 0 || dh <= 0) return;
        int ga = a8(alpha);
        if (ga == 0) return;
        int x0 = Math.max(0, dx), y0 = Math.max(0, dy), x1 = Math.min(w, dx + dw), y1 = Math.min(h, dy + dh);
        for (int yy = y0; yy < y1; yy++) {
            int sy = (yy - dy) * s.h / dh;
            int so = sy * s.w, doff = yy * w;
            for (int xx = x0; xx < x1; xx++) {
                int c = s.p[so + (xx - dx) * s.w / dw];
                int ca = c >>> 24;
                if (ca == 0) continue;
                int sa = ga == 255 ? ca : ca * ga / 255;
                p[doff + xx] = over(p[doff + xx], (c >> 16) & 255, (c >> 8) & 255, c & 255, sa);
            }
        }
    }

    /** multiplies the colour of every non-transparent pixel (ambient lighting of the scenery) */
    public void multiplyOpaque(float[] col) {
        int mr = U.clampi((int) col[0], 0, 255), mg = U.clampi((int) col[1], 0, 255), mb = U.clampi((int) col[2], 0, 255);
        for (int i = 0; i < p.length; i++) {
            int c = p[i];
            if ((c >>> 24) == 0) continue;
            p[i] = (c & 0xff000000) | ((((c >> 16) & 255) * mr / 255) << 16) | ((((c >> 8) & 255) * mg / 255) << 8) | ((c & 255) * mb / 255);
        }
    }

    /** replaces the colour of every non-transparent pixel, keeping alpha (canvas "source-in" fill) */
    public void tintOpaque(int rgb) {
        for (int i = 0; i < p.length; i++) { int c = p[i]; if ((c >>> 24) != 0) p[i] = (c & 0xff000000) | (rgb & 0xffffff); }
    }

    /** straight line, one pixel wide */
    public void line(float x0, float y0, float x1, float y1, int rgb, float a, boolean additive) {
        int n = Math.max(1, (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0))));
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n;
            rect(U.round(x0 + (x1 - x0) * t), U.round(y0 + (y1 - y0) * t), 1, 1, rgb, a, additive);
        }
    }

    /** soft radial blob (used when pre-rendering milky way and fog sprites) */
    public void radial(float cx, float cy, float r, int rgb, float a0) {
        int x0 = (int) Math.floor(cx - r), x1 = (int) Math.ceil(cx + r), y0 = (int) Math.floor(cy - r), y1 = (int) Math.ceil(cy + r);
        int sr = (rgb >> 16) & 255, sg = (rgb >> 8) & 255, sb = rgb & 255;
        for (int y = Math.max(0, y0); y < Math.min(h, y1); y++) for (int x = Math.max(0, x0); x < Math.min(w, x1); x++) {
            float d = (float) Math.hypot(x + 0.5 - cx, y + 0.5 - cy) / r;
            if (d >= 1) continue;
            int i = y * w + x;
            p[i] = over(p[i], sr, sg, sb, a8(a0 * (1 - d)));
        }
    }
}
