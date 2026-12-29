package io.github.liuran001.mmliquidglass;

// Run with a desktop JDK. No Android framework or host APK is required.
public final class CompatibilityTest {
    private static void checkMorph(int rate, boolean enteringVoice) {
        ComposerMorph motion = new ComposerMorph();
        motion.reset(!enteringVoice);
        motion.target(enteringVoice);
        int frames = 0, crossings = 0, toggleCrossings = 0;
        boolean toggleJoined = false;
        boolean detached = !enteringVoice;
        float lift = 0f, recoil = 0f;
        boolean active;
        do {
            active = motion.advance(1f / rate);
            assert ++frames <= rate;
            assert motion.iconOpacity() >= 0 && motion.iconOpacity() <= 1;
            assert motion.contraction() >= -.03f && motion.contraction() < 1.05f;
            lift = Math.max(lift, motion.liftDp());
            recoil = Math.min(recoil, motion.liftDp());
            float gap = 53f * motion.contraction() - motion.rightPullDp()
                    - 24f * (1f + motion.emojiScale());
            boolean split = !ComposerMorph.connected(gap, motion.neckDp());
            float leftGap = 5f - motion.leftPullDp() - 24f * (motion.toggleScale() - 1f);
            boolean joined = ComposerMorph.connected(leftGap, motion.toggleNeckDp());
            if (joined != toggleJoined) toggleCrossings++;
            toggleJoined = joined;
            if (enteringVoice && frames <= .09f * rate) {
                assert motion.liftDp() > 0 && motion.leftPullDp() > 0;
                assert motion.rightPullDp() > 0 && motion.contraction() == 0;
            }
            if (split != detached) crossings++;
            detached = split;
        } while (active);
        assert detached == enteringVoice && crossings == 1;
        assert toggleCrossings == 2 && !toggleJoined;
        assert motion.rightPullDp() == 0f && motion.leftPullDp() == 0f;
        assert lift > 8f && recoil < -.7f;
        assert motion.iconOpacity() == 1f && motion.iconOffsetDp() == 0f;
        assert motion.liftDp() == 0f && motion.neckDp() == 0f;
        assert motion.contraction() == (enteringVoice ? 1f : 0f);
    }

    private static void checkChatFrost() {
        assert ChatFrost.bandPx(ChatFrost.BAND_DP, 3f, 174) == 144;
        assert ChatFrost.bandPx(ChatFrost.BAND_DP, 2.75f, 180) == 132;
        assert ChatFrost.bandPx(ChatFrost.BAND_DP, 4f, 80) == 80;
        assert ChatFrost.bandPx(0f, 3f, 174) == 0;
        assert ChatFrost.bandPx(-10f, 3f, 174) == 0;
        assert ChatFrost.strengthAt(0f) == 1f;
        assert ChatFrost.strengthAt(1f) == 0f;
        for (int i = 1; i <= 100; i++) {
            assert Math.abs(ChatFrost.strengthAt(i / 100f) - (1f - i / 100f)) < .00001f;
        }
        assert Math.abs(ChatFrost.veilAlphaAt(0f) - ChatFrost.VEIL_ALPHAS[0]) < .00001f;
        assert Math.abs(ChatFrost.veilAlphaAt(.34f) - .34f) < .00001f;
        assert ChatFrost.veilAlphaAt(1f) == 0f;
        assert ChatFrost.argb(0xededed, .62f) == 0x9eededed;
    }

    private static void checkBarDrag() {
        float width = 1000f, pad = 20f, inset = 8f, indicator = 236f;
        int count = 4;
        // Tab slots: 28..264, 264..500, 500..736, 736..972.
        assert Math.abs(BarDragMath.centerForValue(0, width, pad, pad, inset, indicator, count) - 146f) < .001f;
        assert Math.abs(BarDragMath.centerForValue(1, width, pad, pad, inset, indicator, count) - 382f) < .001f;
        assert Math.abs(BarDragMath.centerForValue(2, width, pad, pad, inset, indicator, count) - 618f) < .001f;
        assert Math.abs(BarDragMath.centerForValue(3, width, pad, pad, inset, indicator, count) - 854f) < .001f;
        for (float value : new float[]{0f, .25f, 1f, 1.5f, 2f, 2.75f, 3f}) {
            float centre = BarDragMath.centerForValue(value, width, pad, pad, inset, indicator, count);
            assert Math.abs(BarDragMath.valueForTouch(centre, width, pad, pad, inset, indicator, count) - value) < .001f;
        }
        assert BarDragMath.valueForTouch(-100, width, pad, pad, inset, indicator, count) == 0f;
        assert BarDragMath.valueForTouch(2000, width, pad, pad, inset, indicator, count) == 3f;
        assert BarDragMath.valueForTouch(500, width, pad, pad, inset, indicator, 1) == 0f;

        assert BarDragMath.majorityIndex(146f, indicator, width, pad, pad, inset, count, 3) == 0;
        assert BarDragMath.majorityIndex(382f, indicator, width, pad, pad, inset, count, 3) == 1;
        // Exactly on a tab boundary the slider is split 50/50, so keep the current page.
        assert BarDragMath.majorityIndex(264f, indicator, width, pad, pad, inset, count, 1) == 1;
        assert BarDragMath.majorityIndex(500f, indicator, width, pad, pad, inset, count, 2) == 2;
        // A single pixel across the boundary gives the new page a strict majority.
        assert BarDragMath.majorityIndex(500.5f, indicator, width, pad, pad, inset, count, 1) == 2;
        assert BarDragMath.majorityIndex(499.5f, indicator, width, pad, pad, inset, count, 2) == 1;
        assert Math.abs(BarDragMath.overlapFraction(382f, indicator, 264f, 236f) - 1f) < .001f;
        assert Math.abs(BarDragMath.overlapFraction(500f, indicator, 264f, 236f) - .5f) < .001f;
        assert BarDragMath.overlapFraction(382f, indicator, 736f, 236f) == 0f;
    }

    public static void main(String[] args) {
        checkChatFrost();
        checkBarDrag();
        for (int rate : new int[]{60, 90, 120, 144}) {
            checkMorph(rate, true);
            checkMorph(rate, false);
        }
        assert WeChatPreferences.priority(true, "展示「可按住 转文字」") == 3;
        assert WeChatPreferences.priority(true, new StringBuilder("提示「可按住 转文字」")) == 3;
        assert WeChatPreferences.priority(true, "使用独立的发送按钮") == 2;
        assert WeChatPreferences.priority(true, "使用听筒播放语音消息") == 1;
        assert WeChatPreferences.priority(false, "支持横屏模式") == 1;
        assert WeChatPreferences.priority(false, "使用独立的发送按钮") == 0;
        assert WeChatPreferences.priority(true, "支持横屏模式") == 0;
        assert WeChatPreferences.priority(true, null) == 0;

        assert !SwipeGeometry.horizontal(-8, 1, 8);
        assert !SwipeGeometry.horizontal(-40, 38, 8);
        assert SwipeGeometry.horizontal(-50, 12, 8);
        assert SwipeGeometry.horizontal(50, 12, 8);
        assert SwipeGeometry.reveal(-10, 200) == 0;
        assert SwipeGeometry.reveal(101, 200) == 101;
        assert SwipeGeometry.reveal(600, 200) > 200 && SwipeGeometry.reveal(600, 200) < 236;
        assert !SwipeGeometry.open(55, 200, 0, false);
        assert SwipeGeometry.open(55, 200, -750, false);
        assert SwipeGeometry.open(100, 200, 0, false);
        assert !SwipeGeometry.open(100, 200, 0, true);
        assert !SwipeGeometry.open(173, 200, 700, true);
        assert SwipeGeometry.action(-1, 200) == -1;
        assert SwipeGeometry.action(55, 200) == 2;
        assert SwipeGeometry.action(56, 200) == 1;
        assert SwipeGeometry.action(121, 200) == 0;

        // WeChat 3220 consumes the positive bottom gap before lifting the list.
        for (int frame = 0; frame <= 300; frame++) {
            int travel = Math.min(frame, 300 - frame);
            for (int extra : new int[]{202, 0, 316, 202}) {
                for (int gap : new int[]{0, 788, 1088}) {
                    int space = ChatViewportGeometry.bottomSpace(gap + extra, extra);
                    assert Math.max(0, travel - space) == Math.max(0, travel - gap);
                }
            }
        }
        assert ChatViewportGeometry.bottomSpace(0, 202) == 0;
        assert ChatViewportGeometry.bottomSpace(-30, 202) == -30;
        assert ChatViewportGeometry.bottomSpace(90, 202) == 0;

        assert TabTint.parse("  #16a3ff ") == 0xff16a3ff;
        assert TabTint.parse("000000") == TabTint.BLACK;
        assert TabTint.parse("ffffff") == 0xffffffff;
        assert TabTint.label(0xff00000a).equals("#00000A");
        for (String bad : new String[]{"", "#123", "##123456", "ab-123", "0x000000", "12345678", "zzz123"}) {
            assert TabTint.parse(bad) == TabTint.ORIGINAL;
        }
        assert TabTint.resolve(TabTint.ORIGINAL, true) == TabTint.ORIGINAL;
        assert TabTint.resolve(1, true) == TabTint.BLACK;
        assert TabTint.resolve(0xff1677ff, true) == 0xff1677ff;
        assert TabTint.nightInk(TabTint.BLACK) == 0xffffffff;
        assert TabTint.nightInk(TabTint.ORIGINAL) == 0xffffffff;
        assert TabTint.nightInk(0xffffeeaa) == 0xffffeeaa;
        assert TabTint.blend(0xff66758c, 0xff121212, 0) == 0xff66758c;
        assert TabTint.blend(0xff66758c, 0xff121212, 1) == 0xff121212;
        assert TabTint.blend(TabTint.BLACK, 0xffffffff, .5f) == 0xff808080;
        assert (TabTint.nightInk(0xff000077) & 255) > 0x77;
        assert !DiagnosticEvent.OFF.failure && !DiagnosticEvent.ATTACHED.failure;
        assert DiagnosticEvent.MISSING.failure && DiagnosticEvent.COLOR_ERROR.failure;
        assert DiagnosticEvent.CHAT_LAYOUT.failure && DiagnosticEvent.INSTALL.failure;
        assert ReleaseVersion.newer("v0.2.10", "0.2.9");
        assert ReleaseVersion.newer("v1.0.0", "0.99.999");
        assert !ReleaseVersion.newer("v0.2.4", "0.2.4");
        assert !ReleaseVersion.newer("v0.2.4", "0.3.0");
        assert !ReleaseVersion.newer("v2.0.0-beta", "1.0.0");
        assert !ReleaseVersion.newer(null, "1.0.0");
        System.out.println("Compatibility tests passed");
    }
}
