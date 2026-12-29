package io.github.liuran001.mmliquidglass;

/**
 * Geometry for the finger-following WeChat tab slider.
 *
 * <p>All coordinates are in the glass host's local space. The slider spans the
 * same width as one native tab and can move between the inner edges of the
 * pill. The selected page is the tab containing more than half of the slider
 * at release time; an exact 50/50 split keeps the current page.
 */
final class BarDragMath {
    private BarDragMath() {
    }

    static float clamp(float value, float min, float max) {
        return value < min ? min : (value > max ? max : value);
    }

    private static float trackWidth(float hostWidth, float padLeft, float padRight,
                                    float inset, float indicatorWidth) {
        return hostWidth - padLeft - padRight - inset * 2f - indicatorWidth;
    }

    private static float firstCenter(float padLeft, float inset, float indicatorWidth) {
        return padLeft + inset + indicatorWidth * 0.5f;
    }

    /** Pixel centre of the slider for a tab-unit value in {@code 0..count-1}. */
    static float centerForValue(float value, float hostWidth, float padLeft, float padRight,
                                float inset, float indicatorWidth, int count) {
        float start = firstCenter(padLeft, inset, indicatorWidth);
        float fraction = count <= 1 ? 0f : clamp(value / (count - 1), 0f, 1f);
        return start + fraction * Math.max(0f, trackWidth(hostWidth, padLeft, padRight, inset, indicatorWidth));
    }

    /** Slider value that places its centre under {@code touchX}. */
    static float valueForTouch(float touchX, float hostWidth, float padLeft, float padRight,
                               float inset, float indicatorWidth, int count) {
        if (count <= 1) return 0f;
        float track = trackWidth(hostWidth, padLeft, padRight, inset, indicatorWidth);
        if (track <= 0f) return 0f;
        float fraction = clamp((touchX - firstCenter(padLeft, inset, indicatorWidth)) / track, 0f, 1f);
        return fraction * (count - 1);
    }

    /** Fraction of the slider rectangle overlapping a native tab rectangle. */
    static float overlapFraction(float center, float width, float tabLeft, float tabWidth) {
        if (width <= 0f) return 0f;
        float left = Math.max(center - width * 0.5f, tabLeft);
        float right = Math.min(center + width * 0.5f, tabLeft + tabWidth);
        return Math.max(0f, right - left) / width;
    }

    /**
     * Tab that owns more than half of the slider. When no tab has a strict
     * majority (for example the slider is exactly straddling a boundary), the
     * current page is retained.
     */
    static int majorityIndex(float center, float width, float hostWidth, float padLeft,
                             float padRight, float inset, int count, int fallback) {
        if (count <= 1) return 0;
        float trackLeft = padLeft + inset;
        float trackRight = hostWidth - padRight - inset;
        float tabWidth = (trackRight - trackLeft) / count;
        if (tabWidth <= 0f || width <= 0f) return fallback;
        float bestOverlap = 0f;
        int best = -1;
        boolean tie = false;
        float left = center - width * 0.5f;
        float right = center + width * 0.5f;
        for (int i = 0; i < count; i++) {
            float tabLeft = trackLeft + i * tabWidth;
            float overlap = Math.max(0f, Math.min(right, tabLeft + tabWidth) - Math.max(left, tabLeft));
            if (overlap > bestOverlap + 0.001f) {
                bestOverlap = overlap;
                best = i;
                tie = false;
            } else if (overlap > 0f && Math.abs(overlap - bestOverlap) <= 0.001f) {
                tie = true;
            }
        }
        if (best < 0 || tie || bestOverlap <= width * 0.5f + 0.001f) return fallback;
        return best;
    }
}
