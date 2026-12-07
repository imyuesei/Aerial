package com.aerial.game.core;

/**
 * Full-resolution output surface. The pixel-art world is rendered in software into {@link Pix}
 * buffers; the display only scales those up and adds the soft light effects and UI on top.
 */
public interface Display {
    int width();
    int height();
    void clear(int rgb);
    /** draws a pixel buffer scaled with nearest-neighbour sampling (crisp pixels) */
    void pix(Pix p, float x, float y, float w, float h, boolean additive);
    void rect(float x, float y, float w, float h, int rgb, float alpha, boolean additive);
    /** additive soft radial light: full colour at the centre, 45% at a quarter radius, 0 at the edge */
    void glow(int rgb, float cx, float cy, float r, float alpha);
    /** additive light ray: triangle from (sx,sy) fading out radially over len */
    void ray(float sx, float sy, float x1, float y1, float x2, float y2, int rgb, float alpha, float len);
    /** darkened edges over the given area */
    void vignette(float x, float y, float w, float h);
    void clip(float x, float y, float w, float h);
    void unclip();
}
