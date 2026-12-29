package io.github.liuran001.mmliquidglass;

import android.graphics.ColorFilter;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.util.SparseArray;

/** Recolours the native tab strip while preserving its alpha and antialiasing. */
final class TabColors {
    private static final SparseArray<ColorFilter> CACHE = new SparseArray<>(4);

    private TabColors() {
    }

    static ColorFilter tint(int color) {
        ColorFilter filter = CACHE.get(color);
        if (filter == null) {
            filter = new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN);
            CACHE.put(color, filter);
        }
        return filter;
    }
}
