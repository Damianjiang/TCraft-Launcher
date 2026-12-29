package tcraft;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Launcher update channel: stable or beta, plus release tag classification.
public final class UpdateChannel {

    public static final int STABLE = 0;
    public static final int BETA = 1;
    private static final String KEY = "SystemUpdateChannel";
    private static final Pattern PRE_RELEASE =
            Pattern.compile("(^|[._-])(rc|dev|beta|alpha|snapshot|preview)([._-]|\\d|$)");

    private UpdateChannel() {
    }

    public static int current() {
        return Data.get().getInt(KEY, STABLE) == BETA ? BETA : STABLE;
    }

    public static boolean beta() {
        return current() == BETA;
    }

    public static void set(int value) {
        Data.get().set(KEY, value == BETA ? BETA : STABLE);
    }

    public static String[] names() {
        return new String[]{"正式版", "测试版"};
    }

    // Stable accepts stable only; beta accepts both so the newest build wins.
    public static boolean allows(boolean snapshot) {
        return beta() || !snapshot;
    }

    // Desktop branch: Android releases use a -android tag suffix.
    public static boolean desktop(String tag) {
        String t = tag == null ? "" : tag.trim().toLowerCase(Locale.ROOT);
        return !t.isEmpty() && !t.endsWith("-android");
    }

    // Read the release marker and the tag itself; either can mark a beta build.
    public static boolean snapshot(String tag, boolean prerelease) {
        if (prerelease) return true;
        String t = (tag == null ? "" : tag).toLowerCase(Locale.ROOT);
        return PRE_RELEASE.matcher(t).find();
    }

    public static boolean allows(String tag, boolean prerelease) {
        return desktop(tag) && allows(snapshot(tag, prerelease));
    }

    // Pick the newest desktop tag allowed by the current channel, or null.
    public static String pick(List<String> tags, List<Boolean> prereleases) {
        String best = null;
        int n = Math.min(tags.size(), prereleases.size());
        for (int i = 0; i < n; i++) {
            String tag = tags.get(i);
            boolean pre = Boolean.TRUE.equals(prereleases.get(i));
            if (!isComparable(tag) || !allows(tag, pre)) continue;
            if (best == null || compare(tag, best) > 0) best = tag;
        }
        return best;
    }

    // Strip a leading v/V for display and asset names.
    public static String clean(String version) {
        String value = normalize(version);
        return value.isEmpty() ? String.valueOf(version) : value;
    }

    public static boolean isComparable(String version) {
        return normalize(version).matches("\\d+(\\.\\d+)*([._+-].*)?");
    }

    public static int compare(String latest, String current) {
        String[] left = normalize(latest).split("[._+\\-\\s]+");
        String[] right = normalize(current).split("[._+\\-\\s]+");
        int count = Math.max(left.length, right.length);
        for (int i = 0; i < count; i++) {
            int a = numberAt(left, i);
            int b = numberAt(right, i);
            if (a != b) return Integer.compare(a, b);
        }
        return 0;
    }

    private static String normalize(String version) {
        if (version == null) return "";
        String value = version.trim();
        if (value.startsWith("v") || value.startsWith("V")) value = value.substring(1);
        return value.trim();
    }

    private static int numberAt(String[] parts, int index) {
        if (index >= parts.length) return 0;
        Matcher matcher = Pattern.compile("^\\d+").matcher(parts[index]);
        if (!matcher.find()) return 0;
        try {
            return Integer.parseInt(matcher.group());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
}
