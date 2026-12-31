package io.github.liuran001.mmliquidglass;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ReleaseVersion {
    private static final Pattern RELEASE = Pattern.compile("v?([0-9]{1,9})\\.([0-9]{1,9})\\.([0-9]{1,9})");
    private static final Pattern INSTALLED = Pattern.compile("v?([0-9]{1,9})\\.([0-9]{1,9})\\.([0-9]{1,9})(?:-([A-Za-z0-9._-]+))?");

    private ReleaseVersion() {}

    static boolean valid(String tag) {
        return tag != null && RELEASE.matcher(tag.trim()).matches();
    }

    static boolean newer(String tag, String current) {
        if (tag == null || current == null) return false;
        Matcher latest = RELEASE.matcher(tag.trim());
        Matcher installed = INSTALLED.matcher(current.trim());
        if (!latest.matches() || !installed.matches()) return false;
        for (int i = 1; i <= 3; i++) {
            int delta = Integer.parseInt(latest.group(i)) - Integer.parseInt(installed.group(i));
            if (delta != 0) return delta > 0;
        }
        // Same major.minor.patch: formal release is newer than any beta/prerelease build.
        String suffix = installed.group(4);
        return suffix != null && !suffix.isEmpty();
    }
}
