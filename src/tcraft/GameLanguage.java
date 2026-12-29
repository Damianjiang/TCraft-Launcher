package tcraft;

import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;
import java.util.stream.Stream;

// Writes the initial game language once; later launches never overwrite options.txt.
// Honors version-specific language tag rules and the DisableAutoGameOptions switch.
public final class GameLanguage {

    public static final String FOLLOW = "follow";
    public static final String OFF = "off";
    private static final String MARKER_DIR = "TCL";
    private static final String MARKER = ".game-language-done";

    // Matches the game-language options in PageInstanceSetup, plus a few extra codes.
    public static final String[][] CHOICES = {
            {"zh_cn", "简体中文"}, {"zh_tw", "繁體中文"}, {"en_us", "English"},
            {"ja_jp", "日本語"}, {"ko_kr", "한국어"}, {"ru_ru", "Русский"},
            {"de_de", "Deutsch"}, {"fr_fr", "Français"}, {"es_es", "Español"}
    };

    private static final java.util.regex.Pattern CODE =
            java.util.regex.Pattern.compile("[a-z]{2,3}_[a-z]{2}|lzh");
    // Extracts 1.x[.y] from version folder names that may carry loader prefixes or suffixes.
    // Only at the start or after a separator: b1.7.3 / a1.2.0 are Beta/Alpha builds with no language option.
    private static final java.util.regex.Pattern MC_VERSION =
            java.util.regex.Pattern.compile("(?:^|[^0-9A-Za-z])1\\.(\\d+)(?:\\.(\\d+))?");
    private static final java.util.regex.Pattern MODERN_VERSION =
            java.util.regex.Pattern.compile("^\\d{2,}\\.\\d+(?:\\.\\d+)?.*");
    // 13w16a..13w23b snapshots have no external language assets.
    private static final java.util.regex.Pattern BAD_SNAPSHOT =
            java.util.regex.Pattern.compile("13w(1[6-9]|2[0-3])[ab]?");

    private GameLanguage() {
    }

    // Maps the launcher UI language to a Minecraft language code.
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

    // Empty means no automatic language switch.
    static String effectiveCode() {
        Data data = Data.get();
        String value = data.getInstance("GameLanguage", FOLLOW);
        if (value == null || value.isEmpty()) value = FOLLOW;
        if (OFF.equals(value)) return "";
        if (!FOLLOW.equals(value)) return known(value) ? value : "";
        // Respect the legacy switch that disabled automatic game language.
        if (data.getBool("DisableAutoGameOptions", false)
                || !data.getBool("ToolHelpChinese", true)) return "";
        return launcherCode();
    }

    // Empty means this version cannot be set automatically.
    // Version folder names may carry loader prefixes or suffixes, so the MC version must be extracted.
    // Unrecognized ids are skipped: a wrong-case tag before 1.11 falls back to English or throws.
    static String codeForVersion(String code, String version) {
        if (!known(code)) return "";
        String v = version == null ? "" : version.trim().toLowerCase(Locale.ROOT);
        if (v.isEmpty()) return "";
        if (BAD_SNAPSHOT.matcher(v).find()) return "";
        java.util.regex.Matcher m = MC_VERSION.matcher(v);
        if (m.find()) {
            int minor = safeInt(m.group(1));
            int patch = m.group(2) == null ? 0 : safeInt(m.group(2));
            // Pre-1.4.2 has no language option.
            if (minor < 4 || (minor == 4 && patch < 2)) return "";
            // Lower-case tags only from 1.11; older versions need an upper-case region.
            return minor < 11 ? upperRegion(code) : code;
        }
        // Future non-1.x versions follow modern rules; unrecognized ids are skipped.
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

    // True when options.txt exists or the launcher has written its marker.
    static boolean initialized(Path run) {
        if (run == null) return true;
        return Files.isRegularFile(run.resolve("options.txt"), LinkOption.NOFOLLOW_LINKS)
                || Files.isRegularFile(run.resolve(MARKER_DIR).resolve(MARKER), LinkOption.NOFOLLOW_LINKS);
    }

    // An options.txt within two levels of config/ also blocks generation, avoiding mod config overwrites.
    private static boolean configHasOptions(Path run) {
        Path config = run.resolve("config");
        if (!Files.isDirectory(config)) return false;
        try (Stream<Path> walk = Files.walk(config, 2, FileVisitOption.FOLLOW_LINKS)) {
            return walk.anyMatch(p -> "options.txt".equalsIgnoreCase(
                    p.getFileName() == null ? "" : p.getFileName().toString()));
        } catch (Exception e) {
            // FOLLOW_LINKS directory cycles throw UncheckedIOException; treat a failed scan as no match.
            return false;
        }
    }

    // Called by GameLauncher.launch before startup with the actual version folder name.
    // Returns the written language code, or empty when nothing was written.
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
            // One line only; the game fills in the rest after startup. Existing files stay untouched.
            // Pure ASCII with explicit UTF-8 and a fixed \n keeps bytes identical on all three platforms.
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
