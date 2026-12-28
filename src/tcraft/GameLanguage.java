package tcraft;

import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;
import java.util.stream.Stream;

public final class GameLanguage {

    public static final String FOLLOW = "follow";
    public static final String OFF = "off";
    private static final String MARKER_DIR = "TCL";
    private static final String MARKER = ".game-language-done";

    public static final String[][] CHOICES = {
            {"zh_cn", "简体中文"}, {"zh_tw", "繁體中文"}, {"en_us", "English"},
            {"ja_jp", "日本語"}, {"ko_kr", "한국어"}, {"ru_ru", "Русский"},
            {"de_de", "Deutsch"}, {"fr_fr", "Français"}, {"es_es", "Español"}
    };

    private static final java.util.regex.Pattern CODE =
            java.util.regex.Pattern.compile("[a-z]{2,3}_[a-z]{2}|lzh");
    private static final java.util.regex.Pattern MC_VERSION =
            java.util.regex.Pattern.compile("(?:^|[^0-9A-Za-z])1\\.(\\d+)(?:\\.(\\d+))?");
    private static final java.util.regex.Pattern MODERN_VERSION =
            java.util.regex.Pattern.compile("^\\d{2,}\\.\\d+(?:\\.\\d+)?.*");
    private static final java.util.regex.Pattern BAD_SNAPSHOT =
            java.util.regex.Pattern.compile("13w(1[6-9]|2[0-3])[ab]?");

    private GameLanguage() {
    }

    public static String launcherCode() {
        return switch (Lang.mode) {
            case 1 -> "en_us";
            case 2 -> "zh_tw";
            default -> "zh_cn";
        };
    }

    static boolean known(String code) {
        return code != null && CODE.matcher(code).matches();
    }

    static String effectiveCode() {
        Data data = Data.get();
        String value = data.getInstance("GameLanguage", FOLLOW);
        if (value == null || value.isEmpty()) value = FOLLOW;
        if (OFF.equals(value)) return "";
        if (!FOLLOW.equals(value)) return known(value) ? value : "";
        if (data.getBool("DisableAutoGameOptions", false)
                || !data.getBool("ToolHelpChinese", true)) return "";
        return launcherCode();
    }

    static String codeForVersion(String code, String version) {
        if (!known(code)) return "";
        String v = version == null ? "" : version.trim().toLowerCase(Locale.ROOT);
        if (v.isEmpty()) return "";
        if (BAD_SNAPSHOT.matcher(v).find()) return "";
        java.util.regex.Matcher m = MC_VERSION.matcher(v);
        if (m.find()) {
            int minor = safeInt(m.group(1));
            int patch = m.group(2) == null ? 0 : safeInt(m.group(2));
            if (minor < 4 || (minor == 4 && patch < 2)) return "";
            return minor < 11 ? upperRegion(code) : code;
        }
        return MODERN_VERSION.matcher(v).matches() ? code : "";
    }

    private static String upperRegion(String code) {
        int i = code.indexOf('_');
        if (i < 0 || i + 1 >= code.length()) return code;
        return code.substring(0, i + 1)
                + code.substring(i + 1).toUpperCase(Locale.ROOT);
    }

    private static int safeInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    static boolean initialized(Path run) {
        if (run == null) return true;
        return Files.isRegularFile(run.resolve("options.txt"), LinkOption.NOFOLLOW_LINKS)
                || Files.isRegularFile(run.resolve(MARKER_DIR).resolve(MARKER), LinkOption.NOFOLLOW_LINKS);
    }

    private static boolean configHasOptions(Path run) {
        Path config = run.resolve("config");
        if (!Files.isDirectory(config)) return false;
        try (Stream<Path> walk = Files.walk(config, 2, FileVisitOption.FOLLOW_LINKS)) {
            return walk.anyMatch(p -> "options.txt".equalsIgnoreCase(
                    p.getFileName() == null ? "" : p.getFileName().toString()));
        } catch (Exception e) {
            return false;
        }
    }

    static String applyOnFirstLaunch(Path run, String launchVersion) {
        if (run == null || initialized(run)) return "";
        String code = effectiveCode();
        Path marker = run.resolve(MARKER_DIR).resolve(MARKER);
        if (code.isEmpty() || configHasOptions(run)) {
            mark(run, marker);
            return "";
        }
        String lang = codeForVersion(code, launchVersion);
        if (lang.isEmpty()) {
            mark(run, marker);
            return "";
        }
        Path options = run.resolve("options.txt");
        try {
            Files.createDirectories(run);
            if (!Files.exists(options, LinkOption.NOFOLLOW_LINKS)) {
                Files.writeString(options, "lang:" + lang + "\n", StandardCharsets.UTF_8,
                        java.nio.file.StandardOpenOption.CREATE_NEW);
                Data.get().log(Lang.tf("游戏语言已设为 %s（仅首次启动）", lang));
            }
            mark(run, marker);
            return lang;
        } catch (Exception e) {
            Data.get().log("自动生成 options.txt 失败：" + Log.describe(e));
            mark(run, marker);
            return "";
        }
    }

    private static void mark(Path run, Path marker) {
        try {
            Files.createDirectories(marker.getParent());
            Files.writeString(marker, "1", StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }
}
