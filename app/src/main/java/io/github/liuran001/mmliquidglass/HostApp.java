package io.github.liuran001.mmliquidglass;

/** WeChat is the only supported host. */
final class HostApp {
    static final String PKG = "com.tencent.mm";
    static final String LAUNCHER_ACTIVITY = "com.tencent.mm.ui.LauncherUI";
    static final HostApp WECHAT = new HostApp();

    final String pkg = PKG;
    final String launcherActivity = LAUNCHER_ACTIVITY;
    final String[] tabViewClasses = {"com.tencent.mm.ui.LauncherUIBottomTabView"};
    final String[] tabSwitchMethods = {"setTo"};
    final String currentIndexMethod = "getCurIdx";
    final String[] hiddenSiblings = new String[0];
    final String[] iconClassSuffixes = {"TabIconView"};
    final String uiPrefix = "com.tencent.mm.ui.";

    private HostApp() {
    }

    static HostApp forProcess(String processName) {
        return PKG.equals(processName) ? WECHAT : null;
    }

    static HostApp forPackage(String packageName) {
        return PKG.equals(packageName) ? WECHAT : null;
    }

    boolean isTabViewClass(String name) {
        for (String candidate : tabViewClasses) {
            if (candidate.equals(name)) return true;
        }
        return false;
    }

    boolean isHiddenSibling(String name) {
        for (String candidate : hiddenSiblings) {
            if (candidate.equals(name)) return true;
        }
        return false;
    }

    boolean isTabIconClass(String name) {
        for (String suffix : iconClassSuffixes) {
            if (name.endsWith(suffix)) return true;
        }
        return false;
    }

    @Override
    public String toString() {
        return pkg;
    }
}
