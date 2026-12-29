package io.github.liuran001.mmliquidglass;

import android.graphics.*;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Animation;

// Only record the strip behind the toolbar. Never draw its parent or the toolbar itself.
@android.annotation.TargetApi(31)
final class ScrollEdge {
    private final View bar, wallpaper;
    private final View decor;
    private final View localHost;
    private View statusHost;
    private View clippedStatusBar;
    private final Rect emptyClip = new Rect();
    private final Rect currentClip = new Rect();
    private boolean moving;
    private final float[] translation = new float[2];
    private final android.graphics.drawable.Drawable status = new android.graphics.drawable.Drawable() {
        @Override public void draw(Canvas canvas) {
            if (statusHost == null || !canvas.isHardwareAccelerated() || failed || !raw.hasDisplayList()) return;
            if (localHost != null) {
                // A local overlay shares its host's transform. Keep painting
                // the recorded strip until the glass is detached.
                if (bar.getParent() != localHost || bar.getVisibility() != View.VISIBLE) return;
                int save = canvas.save();
                canvas.translate(bar.getX() - localHost.getScrollX(), bar.getY() - localHost.getScrollY());
                paintStatus(canvas);
                canvas.restoreToCount(save);
                return;
            }
            if (!bar.isShown()) return;
            // SwipeBackLayout advances its scroll after pre-draw. Sample the
            // toolbar again here to avoid showing the previous frame's offset.
            bar.getLocationInWindow(pos);
            if (moving && !readTranslation()) return;
            int save = canvas.save();
            if (moving) canvas.translate(translation[0], translation[1]);
            if (statusHost != decor) {
                statusHost.getLocationInWindow(origin);
                canvas.translate(-origin[0], -origin[1]);
            }
            canvas.translate(pos[0], pos[1]);
            paintStatus(canvas);
            canvas.restoreToCount(save);
        }
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public void setAlpha(int alpha) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    };
    private final ViewGroup messages;
    private final int[] origin = new int[2], pos = new int[2];
    private final RenderNode raw = new RenderNode("chat top strip");
    private final RenderNode[] blur = new RenderNode[3];
    private final Paint fadeMask = new Paint(), fadeVeil = new Paint(), headerVeil = new Paint();
    private final Shader[] progressiveRamps = new Shader[3];
    private Shader fadeRamp;
    private final android.graphics.drawable.Drawable fade = new android.graphics.drawable.Drawable() {
        @Override public void draw(Canvas canvas) {
            if (below <= 0 || statusHost == null || !canvas.isHardwareAccelerated()
                    || failed || !raw.hasDisplayList()) return;
            if (localHost != null) {
                if (bar.getParent() != localHost || bar.getVisibility() != View.VISIBLE) return;
                int save = canvas.save();
                canvas.translate(bar.getX() - localHost.getScrollX(),
                        bar.getY() - localHost.getScrollY() + bar.getHeight());
                paintFade(canvas);
                canvas.restoreToCount(save);
                return;
            }
            if (!bar.isShown()) return;
            bar.getLocationInWindow(pos);
            if (moving && !readTranslation()) return;
            int save = canvas.save();
            if (moving) canvas.translate(translation[0], translation[1]);
            if (statusHost != decor) {
                statusHost.getLocationInWindow(origin);
                canvas.translate(-origin[0], -origin[1]);
            }
            canvas.translate(pos[0], pos[1] + bar.getHeight());
            paintFade(canvas);
            canvas.restoreToCount(save);
        }
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public void setAlpha(int alpha) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    };
    private int width, height, previousY, previousChild, statusHeight;
    private int fadeLeft, fadeTop, fadeRight, fadeBottom;
    private int below;
    private boolean dirty = true, fadeDirty = true, failed, lastDark;
    final int pad;

    ScrollEdge(View bar, View wallpaper, ViewGroup messages, float dp) {
        this(bar, wallpaper, messages, dp, 0f, null);
    }

    // Optional local host for toolbars that live inside a transformed container.
    ScrollEdge(View bar, View wallpaper, ViewGroup messages, float dp, View localHost) {
        this(bar, wallpaper, messages, dp, 0f, localHost);
    }

    /**
     * WeChat chat pages add a frosted band under the toolbar. The header is
     * frosted by {@link #paintFrost}; the band below it fades from fully
     * frosted at the toolbar edge to untouched content over {@code belowDp}.
     */
    ScrollEdge(View bar, View wallpaper, ViewGroup messages, float dp, float belowDp, View localHost) {
        this.bar = bar;
        decor = bar.getRootView();
        this.localHost = localHost;
        this.wallpaper = wallpaper;
        this.messages = messages;
        pad = Math.round(58 * dp);
        below = ChatFrost.bandPx(belowDp, dp, pad);
        fadeMask.setBlendMode(BlendMode.DST_IN);

        float[] radii = {4f, 9f, 16f};
        for (int i = 0; i < blur.length; i++) {
            float radius = radii[i] * dp;
            blur[i] = new RenderNode("chat edge " + i);
            blur[i].setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
        }
    }

    /**
     * Progressive frosted backing for the toolbar: starts clear at the bottom
     * of the title area and progressively increases blur radius upward into
     * the status bar, with nothing extending below the buttons.
     */
    void paintFrost(Canvas canvas) {
        if (below <= 0 || height <= 0 || width <= 0 || !raw.hasDisplayList()) return;
        int save = canvas.save();
        try {
            canvas.clipRect(0, 0, width, height);
            canvas.translate(-pad, -pad);
            paintProgressive(canvas, pad, pad, pad + width, pad + height);
            canvas.drawRect(pad, pad, pad + width, pad + height, fadeVeil);
        } finally {
            canvas.restoreToCount(save);
        }
    }

    private void paintProgressive(Canvas c, float left, float top, float right, float bottom) {
        for (int i = 0; i < blur.length; i++) {
            Shader ramp = progressiveRamps[i];
            if (ramp == null) continue;
            int layer = c.saveLayer(left, top, right, bottom, null);
            c.drawRenderNode(blur[i]);
            fadeMask.setShader(ramp);
            c.drawRect(left, top, right, bottom, fadeMask);
            c.restoreToCount(layer);
        }
    }

    // Decor draws its overlay after the children. Only then does the animated
    // ancestor's RenderNode contain this frame's legacy TranslateAnimation.
    // Property translations and scroll are already in getLocationInWindow().
    private boolean readTranslation() {
        translation[0] = translation[1] = 0f;
        for (View v = bar; v != decor && v.getParent() instanceof View; v = (View) v.getParent()) {
            Animation motion = v.getAnimation();
            if (motion == null || !motion.willChangeTransformationMatrix()) continue;
            Matrix matrix = v.getAnimationMatrix();
            if (matrix == null) {
                if (!motion.hasEnded()) return false;
                continue;
            }
            matrix.mapPoints(translation);
        }
        return true;
    }

    private View statusTarget() {
        if (localHost != null) return localHost;
        boolean wasMoving = moving;
        boolean scrollPending = false;
        // Put the strip behind the viewer before its first frame. Android's
        // statusBarBackground can still be fading out after the preview starts.
        View target = decor;
        moving = false;
        for (View v = bar; v != decor && v.getParent() instanceof View; v = (View) v.getParent()) {
            if (v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0f) return null;
            if (v.getClass().getName().equals("com.tencent.mm.ui.tools.TestTimeForChatting")
                    && WeChatLayout.coveredByPreview(v)) target = v;
            Animation motion = v.getAnimation();
            if (motion != null && !motion.hasEnded()) moving = true;
            if (v.isDirty() && v.getClass().getName().endsWith(".SwipeBackLayout")) scrollPending = true;
        }
        // Re-record the overlay on the last frame too, clearing its old offset.
        if (moving || wasMoving || scrollPending) status.invalidateSelf();
        return bar.isShown() ? target : null;
    }

    // The system color view can outlive the switch to the chat overlay by a
    // few frames. Leave its visibility and alpha animation entirely to Android.
    private void updateStatusBarClip(boolean preview) {
        if (clippedStatusBar != null && (!preview || clippedStatusBar.getParent() != decor)) {
            if (clippedStatusBar.getClipBounds(currentClip) && currentClip.equals(emptyClip)) {
                clippedStatusBar.setClipBounds(null);
            }
            clippedStatusBar = null;
        }
        if (!preview || clippedStatusBar != null) return;
        View background = decor.findViewById(android.R.id.statusBarBackground);
        if (background == null || background.getParent() != decor || background.getClipBounds(currentClip)) return;
        background.setClipBounds(emptyClip);
        clippedStatusBar = background;
        LiquidGlassModule.log(android.util.Log.DEBUG, "Preview clipped system bar background");
    }

    private void setStatusHost(View target) {
        if (localHost == null) updateStatusBarClip(target != null && target != decor);
        if (statusHost == target) return;
        if (localHost == null && target != null && target != decor) {
            LiquidGlassModule.log(android.util.Log.DEBUG, "Status strip behind preview");
        } else if (target == decor && statusHost != null) {
            LiquidGlassModule.log(android.util.Log.DEBUG, "Status strip back on window");
        }
        if (statusHost != null) {
            statusHost.getOverlay().remove(status);
            statusHost.getOverlay().remove(fade);
        }
        statusHost = target;
        if (target != null) {
            target.getOverlay().add(status);
        }
    }

    boolean changed() {
        if (failed) return false;
        bar.getLocationInWindow(origin);
        int yInset = Math.min(pad, Math.max(0, localHost == null ? origin[1] : bar.getTop()));
        int x = localHost == null ? origin[0] : bar.getLeft();
        int y = localHost == null ? origin[1] : bar.getTop();
        Rect bounds = status.getBounds();
        if (bounds.left != x || bounds.top != y - yInset || bounds.right != x + bar.getWidth()
                || bounds.bottom != y) {
            status.setBounds(x, y - yInset, x + bar.getWidth(), y);
            status.invalidateSelf();
        }
        setStatusHost(yInset > 0 && bar.getWidth() > 0 ? statusTarget() : null);
        if (below > 0) {
            int left = localHost == null ? origin[0] : bar.getLeft();
            int top = localHost == null ? origin[1] + bar.getHeight() : bar.getTop() + bar.getHeight();
            if (localHost == null && statusHost != null && statusHost != decor) {
                statusHost.getLocationInWindow(pos);
                left -= pos[0];
                top -= pos[1];
            }
            int right = left + bar.getWidth(), bottom = top + below;
            if (fadeLeft != left || fadeTop != top || fadeRight != right || fadeBottom != bottom) {
                fadeLeft = left;
                fadeTop = top;
                fadeRight = right;
                fadeBottom = bottom;
                fade.setBounds(left, top, right, bottom);
                fade.invalidateSelf();
            }
        }
        if (statusHeight != yInset) dirty = true;
        if (bar.getWidth() != width || bar.getHeight() != height || (wallpaper != null && wallpaper.isDirty())) dirty = true;
        if (messages != null) {
            View first = messages.getChildAt(0);
            if (first != null) first.getLocationInWindow(pos);
            int firstY = first == null ? 0 : pos[1];
            int id = System.identityHashCode(first);
            if (previousY != firstY || previousChild != id || messages.isDirty()) dirty = true;
            previousY = firstY;
            previousChild = id;
        }
        if (dirty) status.invalidateSelf();
        if (dirty) fadeDirty = true;
        if (fadeDirty && below > 0) {
            fade.invalidateSelf();
            fadeDirty = false;
        }
        return dirty;
    }

    RenderNode draw(Canvas c, boolean dark) {
        if (failed || bar.getWidth() == 0 || bar.getHeight() == 0) return null;
        int save = c.save();
        try {
            boolean retained = localHost != null && !bar.isShown() && raw.hasDisplayList();
            if (!retained && (dirty || lastDark != dark || !raw.hasDisplayList())) record(dark);
            c.clipRect(0,0,width,height);
            c.translate(-pad, -pad);
            c.drawRenderNode(raw);
            return raw;
        } catch (RuntimeException e) {
            failed = true;
            LiquidGlassModule.logErr("chat top blur unavailable",e);
            return null;
        } finally {
            c.restoreToCount(save);
        }
    }

    void detach() {
        setStatusHost(null);
    }

    private void paintStatus(Canvas c) {
        if (statusHeight <= 0 || !raw.hasDisplayList()) return;
        int save = c.save();
        try {
            c.clipRect(0, -statusHeight, width, 0);
            c.translate(-pad, -pad);
            c.drawRenderNode(raw);
            // Use the exact same progressive blur and backing veil as the
            // toolbar so status bar and title bar form one seamless gradient.
            if (below > 0) {
                paintProgressive(c, pad, pad - statusHeight, pad + width, pad);
            } else {
                int layer = c.saveLayer(pad, pad - statusHeight, pad + width, pad, null);
                c.drawRenderNode(blur[blur.length - 1]);
                c.restoreToCount(layer);
            }
            c.drawRect(pad, pad - statusHeight, pad + width, pad, below > 0 ? fadeVeil : headerVeil);
        } finally {
            c.restoreToCount(save);
        }
    }

    /** Fade from the fully frosted toolbar edge down to untouched content. */
    private void paintFade(Canvas c) {
        if (below <= 0 || width <= 0 || height <= 0) return;
        int save = c.save();
        try {
            c.clipRect(0, 0, width, below);
            c.translate(-pad, -(pad + height));
            int top = pad + height, bottom = top + below;
            int layer = c.saveLayer(pad, top, pad + width, bottom, null);
            c.drawRenderNode(blur[blur.length - 1]);
            fadeMask.setShader(fadeRamp);
            c.drawRect(pad, top, pad + width, bottom, fadeMask);
            c.restoreToCount(layer);
            c.drawRect(pad, top, pad + width, bottom, fadeVeil);
        } finally {
            c.restoreToCount(save);
        }
    }

    private void record(boolean dark) {
        boolean resize = width != bar.getWidth() || height != bar.getHeight();
        width = bar.getWidth();
        height = bar.getHeight();
        bar.getLocationInWindow(origin);
        int status = Math.max(0, Math.min(pad, localHost == null ? origin[1] : bar.getTop()));
        resize |= status != statusHeight;
        statusHeight = status;
        int w = width + 2*pad, h = height + 2*pad;
        raw.setPosition(0,0,w,h);
        RecordingCanvas c = raw.beginRecording(w,h);
        try {
            if (localHost == null) c.drawColor(dark ? 0xff111111 : 0xffededed);
            c.translate(pad,pad);
            if (wallpaper != null && wallpaper.isShown()) drawAtPosition(c,wallpaper);
            // Draw the unfiltered backdrop under the title and both button lenses.
            if (messages != null && messages.isShown()) {
                for (int i = 0; i < messages.getChildCount(); i++) {
                    View child = messages.getChildAt(i);
                    if (child.getVisibility() == View.VISIBLE && child.getAlpha() > 0 && !containsBar(child)) {
                        drawAtPosition(c, child);
                    }
                }
            }
        } finally {
            raw.endRecording();
        }
        if (resize) {
            for (int i = 0; i < blur.length; i++) {
                blur[i].setPosition(0,0,w,h);
                RecordingCanvas b = blur[i].beginRecording(w,h);
                try { b.drawRenderNode(raw); } finally { blur[i].endRecording(); }
            }
            if (below > 0) {
                float top = pad - statusHeight;
                float bottom = pad + height;
                float span = Math.max(1f, bottom - top);
                // Three overlapping progressive blur bands (2.5dp -> 6dp -> 11dp)
                // that fade smoothly to 0 at y=height (bottom of toolbar), so
                // blur grows gradually from the bottom of the title upward
                // with zero frost below the buttons and zero cut line.
                float[] endFractions = {1.0f, 0.82f, 0.60f};
                int steps = 12;
                for (int b = 0; b < blur.length; b++) {
                    float[] stops = new float[steps];
                    int[] colors = new int[steps];
                    float endF = endFractions[b];
                    for (int i = 0; i < steps; i++) {
                        float pos = i / (float) (steps - 1);
                        stops[i] = pos;
                        float t = Math.min(1f, pos / endF);
                        float alpha = pos >= endF ? 0f : 0.5f * (1f + (float) Math.cos(Math.PI * t));
                        colors[i] = (Math.round(alpha * 255f) << 24) | 0x00ffffff;
                    }
                    progressiveRamps[b] = new LinearGradient(0, top, 0, top + span,
                            colors, stops, Shader.TileMode.CLAMP);
                }
                fadeRamp = progressiveRamps[0];
            }
        }
        if (resize || lastDark != dark) {
            lastDark = dark;
            int base = dark ? 0x111111 : 0xededed;
            headerVeil.setShader(new LinearGradient(0, pad, 0, pad + height,
                    ChatFrost.argb(base, ChatFrost.HEADER_TINT_ALPHA),
                    ChatFrost.argb(base, ChatFrost.HEADER_TINT_ALPHA),
                    Shader.TileMode.CLAMP));
            if (below > 0) {
                float top = pad - statusHeight;
                float bottom = pad + height;
                float span = Math.max(1f, bottom - top);
                int steps = 12;
                float[] veilStops = new float[steps];
                int[] colors = new int[steps];
                for (int i = 0; i < steps; i++) {
                    float pos = i / (float) (steps - 1);
                    veilStops[i] = pos;
                    float alpha = ChatFrost.HEADER_TINT_ALPHA * 0.5f * (1f + (float) Math.cos(Math.PI * pos));
                    colors[i] = ChatFrost.argb(base, alpha);
                }
                fadeVeil.setShader(new LinearGradient(0, top, 0, top + span,
                        colors, veilStops, Shader.TileMode.CLAMP));
            }
        }
        dirty = false;
        fadeDirty = false;
        if (statusHost != null) this.status.invalidateSelf();
        if (below > 0 && statusHost != null) fade.invalidateSelf();
    }

    private boolean containsBar(View candidate) {
        if (candidate == bar) return true;
        for (android.view.ViewParent p = bar.getParent(); p instanceof View; p = p.getParent()) {
            if (p == candidate) return true;
        }
        return false;
    }

    private void drawAtPosition(Canvas c, View source) {
        source.getLocationInWindow(pos);
        int y = pos[1] - origin[1];

        if (y >= height + pad || y + source.getHeight() <= -pad) return;
        int save = c.save();
        c.translate(pos[0]-origin[0],y);
        source.draw(c);
        c.restoreToCount(save);
    }
}
