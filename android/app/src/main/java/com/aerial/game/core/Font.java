package com.aerial.game.core;

/** 5x7 pixel font drawn with rectangles, crisp at any integer scale. */
public final class Font {
    private Font() {}
    private static final String CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789:.-!/ +'";
    private static final String[] ROWS = {
        "01110,10001,10001,11111,10001,10001,10001", "11110,10001,10001,11110,10001,10001,11110",
        "01110,10001,10000,10000,10000,10001,01110", "11110,10001,10001,10001,10001,10001,11110",
        "11111,10000,10000,11110,10000,10000,11111", "11111,10000,10000,11110,10000,10000,10000",
        "01110,10001,10000,10111,10001,10001,01111", "10001,10001,10001,11111,10001,10001,10001",
        "01110,00100,00100,00100,00100,00100,01110", "00111,00010,00010,00010,00010,10010,01100",
        "10001,10010,10100,11000,10100,10010,10001", "10000,10000,10000,10000,10000,10000,11111",
        "10001,11011,10101,10101,10001,10001,10001", "10001,10001,11001,10101,10011,10001,10001",
        "01110,10001,10001,10001,10001,10001,01110", "11110,10001,10001,11110,10000,10000,10000",
        "01110,10001,10001,10001,10101,10010,01101", "11110,10001,10001,11110,10100,10010,10001",
        "01111,10000,10000,01110,00001,00001,11110", "11111,00100,00100,00100,00100,00100,00100",
        "10001,10001,10001,10001,10001,10001,01110", "10001,10001,10001,10001,10001,01010,00100",
        "10001,10001,10001,10101,10101,10101,01010", "10001,10001,01010,00100,01010,10001,10001",
        "10001,10001,01010,00100,00100,00100,00100", "11111,00001,00010,00100,01000,10000,11111",
        "01110,10001,10011,10101,11001,10001,01110", "00100,01100,00100,00100,00100,00100,01110",
        "01110,10001,00001,00010,00100,01000,11111", "11111,00010,00100,00010,00001,10001,01110",
        "00010,00110,01010,10010,11111,00010,00010", "11111,10000,11110,00001,00001,10001,01110",
        "00110,01000,10000,11110,10001,10001,01110", "11111,00001,00010,00100,01000,01000,01000",
        "01110,10001,10001,01110,10001,10001,01110", "01110,10001,10001,01111,00001,00010,01100",
        "00000,00100,00100,00000,00100,00100,00000", "00000,00000,00000,00000,00000,01100,01100",
        "00000,00000,00000,01110,00000,00000,00000", "00100,00100,00100,00100,00100,00000,00100",
        "00001,00010,00010,00100,01000,01000,10000", "00000,00000,00000,00000,00000,00000,00000",
        "00000,00100,00100,11111,00100,00100,00000", "00100,00100,01000,00000,00000,00000,00000",
    };
    /** per glyph: 7 rows of 5-bit masks (bit 4 = leftmost column) */
    private static final int[][] G = new int[128][];
    static {
        for (int i = 0; i < CHARS.length(); i++) {
            String[] r = ROWS[i].split(",");
            int[] g = new int[7];
            for (int y = 0; y < 7; y++) g[y] = Integer.parseInt(r[y], 2);
            G[CHARS.charAt(i)] = g;
        }
    }
    public static final int SHADOW = 0x0a061e;

    public static float width(String s, float sc) { return s.length() * 6 * sc - sc; }

    private static void glyphs(Display d, String s, float x, float y, float sc, int rgb, float a, boolean add) {
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            int[] g = ch < 128 && G[ch] != null ? G[ch] : G[' '];
            for (int r = 0; r < 7; r++) {
                int m = g[r];
                if (m == 0) continue;
                // merge horizontal runs into one rect
                int c = 0;
                while (c < 5) {
                    if ((m & (16 >> c)) != 0) {
                        int c0 = c;
                        while (c < 5 && (m & (16 >> c)) != 0) c++;
                        d.rect(x + (i * 6 + c0) * sc, y + r * sc, (c - c0) * sc, sc, rgb, a, add);
                    } else c++;
                }
            }
        }
    }

    /** align: -1 left, 0 center, 1 right. Returns the text width. */
    public static float draw(Display d, String s, float x, float y, float sc, int rgb, int align, boolean shadow, float alpha) {
        s = s.toUpperCase();
        sc = Math.max(1, U.round(sc));
        float w = width(s, sc);
        float cx = align == 0 ? x - w / 2 : (align > 0 ? x - w : x);
        cx = U.round(cx); y = U.round(y);
        if (shadow) glyphs(d, s, cx + sc, y + sc, sc, SHADOW, 0.55f * alpha, false);
        glyphs(d, s, cx, y, sc, rgb, alpha, false);
        return w;
    }
    /** soft halo: the text drawn additively, offset one step in each of the four directions */
    public static void halo(Display d, String s, float x, float y, float sc, float off, int rgb, float alpha) {
        s = s.toUpperCase();
        sc = Math.max(1, U.round(sc));
        float w = width(s, sc), cx = x - w / 2;
        float[][] dirs = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (float[] o : dirs) glyphs(d, s, U.round(cx + o[0] * off), U.round(y + o[1] * off), sc, rgb, alpha, true);
    }
    public static float draw(Display d, String s, float x, float y, float sc, int rgb, int align) {
        return draw(d, s, x, y, sc, rgb, align, true, 1);
    }
}
