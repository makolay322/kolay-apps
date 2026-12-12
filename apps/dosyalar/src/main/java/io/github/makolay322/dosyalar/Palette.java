package io.github.makolay322.dosyalar;

import android.content.Context;

/** View adapter for core:ui colors and the browser category tones. */
public final class Palette {
    public final boolean dark;
    /** Kağıt atlas sets headings in the system serif (ui-kit --font-head: Georgia) instead of Sora. */
    public final boolean serifHeads;
    public final int bg, surface, surface2, ink, muted, line, primary, onPrimary, primarySoft, onPrimarySoft, danger,
        ok, okSoft, warn, warnSoft, dangerSoft, track, thumb, scrim, ripple;
    /** Inverse surface (snackbars) and its text. */
    public final int inverse, onInverse;
    /** Video player: the page behind the picture and the controls/text drawn over it (the same in both themes). */
    public final int video, onVideo;
    /** Named category tones: the home groups and the file types use these so the same thing always has the same color. */
    public final Tone blue, violet, green, amber, rose, sky, teal, red;
    private final Tone[] cycle;
    private final int[] softBg, softFg;

    Palette(ViewColors colors) {
        dark = colors.dark;
        serifHeads = false;
        bg = colors.bg; surface = colors.surface; surface2 = colors.surface2;
        ink = colors.ink; muted = colors.muted; line = colors.line;
        primary = colors.primary; onPrimary = colors.onPrimary;
        primarySoft = colors.primarySoft; onPrimarySoft = colors.onPrimarySoft;
        ok = colors.ok; warn = colors.warn; danger = colors.danger;
        okSoft = mix(surface, ok, .15f); warnSoft = mix(surface, warn, .15f);
        dangerSoft = mix(surface, danger, .15f); track = line; thumb = ink;
        scrim = 0x99000000;
        ripple = dark ? 0x22FFFFFF : (primary & 0x00FFFFFF) | 0x1E000000;
        inverse = dark ? ink : mix(ink, 0xFF000000, 0.1f);
        onInverse = dark ? bg : surface;
        video = 0xFF000000; onVideo = 0xFFFFFFFF;
        blue = new Tone(surface, dark ? 0xFF9CC2F2 : 0xFF27538F);
        violet = new Tone(surface, primary);
        green = new Tone(surface, ok);
        amber = new Tone(surface, warn);
        rose = new Tone(surface, dark ? 0xFFF7A0A6 : 0xFF912C38);
        sky = new Tone(surface, dark ? 0xFF83D2DC : 0xFF12616E);
        teal = new Tone(surface, dark ? 0xFF8FD3B5 : 0xFF1F6149);
        red = new Tone(surface, danger);
        cycle = new Tone[]{blue, violet, green, amber, rose, sky, teal};
        softBg = new int[cycle.length]; softFg = new int[cycle.length];
        for (int i = 0; i < cycle.length; i++) { softBg[i] = cycle[i].soft; softFg[i] = cycle[i].onSoft; }
    }

    public static final class Tone {
        public final int soft, onSoft;
        Tone(int surface, int ink) {
            soft = mix(surface, ink, .12f);
            onSoft = ink;
        }
    }

    /** The i-th tone of the cycle (neighbouring indexes differ in hue). */
    public Tone tone(int i) { return cycle[Math.floorMod(i, cycle.length)]; }

    /** Background of the i-th tonal tile (icon boxes in lists); cycles through close variants of the accent. */
    public int softBg(int i) { return softBg[Math.floorMod(i, softBg.length)]; }
    /** Icon/text color matching {@link #softBg(int)}. */
    public int softFg(int i) { return softFg[Math.floorMod(i, softFg.length)]; }

    static Palette dark(Context c) { return new Palette(ViewColors.dark(c)); }

    /** Linear blend of two opaque colors, t = 0 → a, 1 → b. */
    public static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
}
