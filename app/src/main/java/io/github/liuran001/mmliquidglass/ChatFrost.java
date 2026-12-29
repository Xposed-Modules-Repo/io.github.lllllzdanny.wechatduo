package io.github.liuran001.mmliquidglass;

/**
 * Pure geometry and opacity model for WeChat's chat-toolbar frost.
 *
 * <p>The toolbar itself is fully frosted. Immediately below it the same blur
 * fades linearly to clear, so the transition has no horizontal cut line.
 */
final class ChatFrost {
    /** Height of the falloff below the toolbar, in dp. */
    static final float BAND_DP = 48f;
    /** Opacity of the translucent backing over the toolbar itself. */
    static final float HEADER_TINT_ALPHA = 0.74f;

    /** Veil keyframes: fully frosted at the toolbar, clear at the band end. */
    static final float[] VEIL_STOPS = {0f, 0.34f, 0.72f, 1f};
    static final float[] VEIL_ALPHAS = {0.62f, 0.34f, 0.11f, 0f};

    private ChatFrost() {
    }

    /** The recorded strip has a fixed pad; never let the fade run past it. */
    static int bandPx(float bandDp, float density, int padPx) {
        if (bandDp <= 0f || density <= 0f || padPx <= 0) return 0;
        return Math.max(0, Math.min(padPx, Math.round(bandDp * density)));
    }

    /** Blur opacity at {@code yFraction}, from 1 (full) to 0 (untouched). */
    static float strengthAt(float yFraction) {
        return 1f - clamp01(yFraction);
    }

    /** Backing tint opacity at {@code yFraction}; matches the blur falloff. */
    static float veilAlphaAt(float yFraction) {
        float t = clamp01(yFraction);
        for (int i = 1; i < VEIL_STOPS.length; i++) {
            if (t <= VEIL_STOPS[i]) {
                float span = VEIL_STOPS[i] - VEIL_STOPS[i - 1];
                float f = (t - VEIL_STOPS[i - 1]) / span;
                return VEIL_ALPHAS[i - 1] + (VEIL_ALPHAS[i] - VEIL_ALPHAS[i - 1]) * f;
            }
        }
        return VEIL_ALPHAS[VEIL_ALPHAS.length - 1];
    }

    static int argb(int rgb, float alpha) {
        int a = Math.round(clamp01(alpha) * 255f);
        return (a << 24) | (rgb & 0xffffff);
    }

    private static float clamp01(float value) {
        return value < 0f ? 0f : (value > 1f ? 1f : value);
    }
}
