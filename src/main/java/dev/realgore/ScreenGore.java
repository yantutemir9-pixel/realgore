package dev.realgore;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** Blood on the screen + the little body panel showing our own bruises, cuts and blood-soaked clothes. */
public final class ScreenGore {
    private static final Random R = new Random();

    private static final class Blob {
        float x, y;          // 0..1 of the screen
        float r;             // radius in "270px-high" units
        int life, max;
        float drip, dripMax; // drip length in the same units
        int color;
    }

    private static final List<Blob> BLOBS = new ArrayList<>();
    private static float flash;
    private static int flashColor = 0xA00000;

    private static final int[] REDS = {0xB00000, 0x8E0A0A, 0x6B0000, 0xA00D0D};

    private ScreenGore() {}

    public static void clear() {
        BLOBS.clear();
        flash = 0f;
    }

    public static void healBruises() {
        flash = 0f;
    }

    /** Called every tick while we are under water: the screen blood washes off fast. */
    public static void wash() {
        for (Blob b : BLOBS) b.life -= 14;
    }

    public static void onLocalHit(float dmg, boolean bleeds, boolean bruised, boolean fatal) {
        if (!GoreConfig.screenBlood) return;
        flash = Math.min(1f, flash + dmg / 12f + 0.22f);
        flashColor = bleeds ? 0xA00000 : 0x3A1F5A;
        if (bleeds) {
            int n = Mth.clamp(1 + (int) (dmg / 3f), 1, 6) + (fatal ? 8 : 0);
            for (int i = 0; i < n; i++) {
                addBlob(0.08f + R.nextFloat() * 0.84f, 0.08f + R.nextFloat() * 0.84f, 10 + R.nextFloat() * 22f, 900 + R.nextInt(600));
            }
        }
    }

    /** Spatter that lands on our face when we cut someone up close. */
    public static void spatter(int n, boolean underwater) {
        if (!GoreConfig.screenBlood || underwater) return;
        n = Mth.clamp(Math.round(n * GoreConfig.bloodAmount), 0, 10);
        for (int i = 0; i < n; i++) {
            addBlob(0.1f + R.nextFloat() * 0.8f, 0.05f + R.nextFloat() * 0.6f, 5 + R.nextFloat() * 10f, 500 + R.nextInt(500));
        }
    }

    private static void addBlob(float x, float y, float r, int life) {
        if (BLOBS.size() >= 28) BLOBS.remove(0);
        Blob b = new Blob();
        b.x = x;
        b.y = y;
        b.r = r;
        b.life = life;
        b.max = life;
        b.dripMax = r * (1.5f + R.nextFloat() * 4f);
        b.color = REDS[R.nextInt(REDS.length)];
        BLOBS.add(b);
    }

    public static void tick() {
        if (flash > 0f) flash = Math.max(0f, flash - 0.02f);
        Iterator<Blob> it = BLOBS.iterator();
        while (it.hasNext()) {
            Blob b = it.next();
            if (--b.life <= 0) {
                it.remove();
                continue;
            }
            b.drip += (b.dripMax - b.drip) * 0.015f;
            b.y += 0.00006f;
        }
    }

    // ------------------------------------------------------------------ drawing

    private static void disc(GuiGraphics g, int cx, int cy, int r, int argb) {
        int n = Mth.clamp(r / 3, 3, 10);
        int sh = Math.max(1, Math.round(r / (float) n)) + 1;
        for (int i = -n; i <= n; i++) {
            float t = i / (float) n;
            int hw = Math.round(r * (float) Math.sqrt(Math.max(0f, 1f - t * t)));
            int y = cy + Math.round(t * r);
            g.fill(cx - hw, y, cx + hw, y + sh, argb);
        }
    }

    public static void render(GuiGraphics g, DeltaTracker dt) {
        if (!GoreConfig.enabled) return;
        int w = g.guiWidth();
        int h = g.guiHeight();

        if (GoreConfig.screenBlood) {
            if (flash > 0.01f) vignette(g, w, h, flashColor, flash);
            for (Blob b : BLOBS) {
                float life = b.life / (float) b.max;
                int a8 = (int) (Math.min(1f, life * 3f) * 0.82f * 255f);
                if (a8 <= 0) continue;
                int cx = (int) (b.x * w);
                int cy = (int) (b.y * h);
                int r = (int) (b.r * h / 270f) + 2;
                int rgb = b.color & 0xFFFFFF;
                int col = (a8 << 24) | rgb;
                int dl = (int) (b.drip * h / 270f);
                if (dl > 0) {
                    int dw = Math.max(2, r / 3);
                    g.fill(cx - dw / 2, cy, cx + dw / 2 + 1, cy + dl, col);
                    disc(g, cx, cy + dl, dw / 2 + 1, col);
                }
                disc(g, cx, cy, r, col);
                disc(g, cx, cy, Math.max(1, r * 2 / 3), (a8 << 24) | darker(rgb));
            }
        }

        if (GoreConfig.bodyPanel) panel(g, h);
    }

    private static int darker(int rgb) {
        int r = ((rgb >> 16) & 0xFF) * 3 / 4;
        int gg = ((rgb >> 8) & 0xFF) * 3 / 4;
        int b = (rgb & 0xFF) * 3 / 4;
        return (r << 16) | (gg << 8) | b;
    }

    private static void vignette(GuiGraphics g, int w, int h, int color, float a) {
        int rgb = color & 0xFFFFFF;
        int e = (int) (h * 0.22f);
        int top = ((int) (255 * a * 0.6f)) << 24 | rgb;
        g.fillGradient(0, 0, w, e, top, rgb);
        g.fillGradient(0, h - e, w, h, rgb, top);
        int steps = 14;
        int sw = Math.max(2, (int) (w * 0.12f / steps));
        for (int i = 0; i < steps; i++) {
            float t = 1f - i / (float) steps;
            int al = (int) (255 * a * 0.55f * t * t);
            if (al <= 0) continue;
            int col = (al << 24) | rgb;
            g.fill(i * sw, 0, (i + 1) * sw, h, col);
            g.fill(w - (i + 1) * sw, 0, w - i * sw, h, col);
        }
    }

    // body panel: x, y, w, h of each region (our own LEFT side is drawn on the viewer's right)
    private static final int[][] RECT = {
            {7, 0, 10, 10},   // HEAD
            {5, 11, 14, 19},  // TORSO
            {19, 11, 5, 18},  // LEFT_ARM
            {0, 11, 5, 18},   // RIGHT_ARM
            {12, 31, 7, 18},  // LEFT_LEG
            {5, 31, 7, 18}    // RIGHT_LEG
    };

    private static void panel(GuiGraphics g, int h) {
        EntityGore gs = GoreManager.localState();
        if (gs == null) return;
        boolean any = !gs.wounds.isEmpty() || gs.clothBlood > 0.02f || gs.weaponBlood > 0.05f;
        if (!any) return;
        int x0 = 8;
        int y0 = h - 78;
        Region[] regions = Region.values();
        for (int i = 0; i < regions.length; i++) {
            int[] r = RECT[i];
            int x = x0 + r[0];
            int y = y0 + r[1];
            g.fill(x, y, x + r[2], y + r[3], 0x77404040);
            float bru = gs.sev(regions[i], false);
            float cut = gs.sev(regions[i], true);
            if (bru > 0f) {
                int a = Mth.clamp((int) (70 + bru * 110), 0, 220);
                g.fill(x, y, x + r[2], y + r[3], (a << 24) | 0x7A3FB0);
            }
            if (cut > 0f) {
                int a = Mth.clamp((int) (90 + cut * 110), 0, 230);
                g.fill(x, y, x + r[2], y + r[3], (a << 24) | 0xB00000);
            }
        }
        // blood-soaked clothes bar, blood on the weapon bar
        g.fill(x0, y0 + 51, x0 + 24, y0 + 54, 0x66000000);
        g.fill(x0, y0 + 51, x0 + (int) (24 * Mth.clamp(gs.clothBlood, 0f, 1f)), y0 + 54, 0xCC9A0000);
        if (gs.weaponBlood > 0.02f) {
            g.fill(x0, y0 + 56, x0 + 24, y0 + 58, 0x66000000);
            g.fill(x0, y0 + 56, x0 + (int) (24 * Mth.clamp(gs.weaponBlood, 0f, 1f)), y0 + 58, 0xCCFF3030);
        }
    }
}
