package tcraft;

import java.nio.file.Path;
import java.nio.file.Paths;

public final class Isolation {

    public static final int FOLLOW = 0;
    public static final int ON = 1;
    public static final int OFF = 2;

    private Isolation() {
    }

    public static Path base(Data.Instance ins) {
        String folder = ins == null ? "" : ins.folder;
        return Paths.get(folder == null || folder.isEmpty() ? Data.get().gameDir : folder);
    }

    public static Path run(Data.Instance ins) {
        if (ins == null) return Paths.get(Data.get().gameDir);
        Path base = base(ins);
        if (!on(ins)) return base;
        String version = ins.version == null ? "" : ins.version.trim();
        if (version.isEmpty()) return base;
        Path versions = base.resolve("versions").normalize();
        Path run = versions.resolve(version).normalize();
        if (run.equals(versions) || !run.startsWith(versions)) return base;
        return run;
    }

    // Dirs safe to clean on instance delete; only return when isolation actually owns them, never the shared game dir.
    public static Path deletableDir(Data.Instance ins) {
        if (ins == null || !on(ins)) return null;
        Path base = base(ins).toAbsolutePath().normalize();
        Path versions = base.resolve("versions").normalize();
        Path dir = run(ins).toAbsolutePath().normalize();
        if (dir.equals(versions) || !dir.startsWith(versions)) return null;
        String version = ins.version == null ? "" : ins.version.trim();
        if (version.isEmpty()) return null;
        return dir;
    }

    public static boolean on(Data.Instance ins) {
        if (ins == null) return false;
        if (ins.isolation == ON) return true;
        if (ins.isolation == OFF) return false;
        int mode = Data.get().getInt("LaunchIsolation", 4);
        return switch (mode) {
            case 1 -> hasLoader(ins);
            case 2 -> !isRelease(ins.version);
            case 3 -> hasLoader(ins) || !isRelease(ins.version);
            case 0 -> false;
            default -> true;
        };
    }

    private static final java.util.regex.Pattern VANILLA_P =
            java.util.regex.Pattern.compile("\\d+\\.\\d+(\\.\\d+)?");

    public static boolean isRelease(String version) {
        if (version == null || version.isEmpty()) return true;
        String vanilla = vanillaOf(version);
        Data.McVersion direct = null;
        Data.McVersion vanillaMatch = null;
        for (Data.McVersion v : Data.get().versions) {
            if (v.id.equals(version)) {
                direct = v;
                break;
            }
            if (vanillaMatch == null && v.id.equals(vanilla)) vanillaMatch = v;
        }
        if (direct != null) return "正式版".equals(direct.group());
        if (vanillaMatch != null) return "正式版".equals(vanillaMatch.group());
        return VANILLA_P.matcher(vanilla).matches();
    }

    public static String vanillaOf(String version) {
        if (version == null) return "";
        String v = version.trim();
        int dash = v.indexOf('-');
        if (dash > 0 && VANILLA_P.matcher(v.substring(0, dash)).matches()) {
            return v.substring(0, dash);
        }
        return v;
    }

    private static boolean hasLoader(Data.Instance ins) {
        String loader = InstanceMeta.loader(ins);
        return loader != null && !loader.isEmpty() && !"原版".equals(loader);
    }

    public static String describe(Data.Instance ins) {
        if (!on(ins)) return Lang.t("不隔离（多个版本共用 mods、saves）");
        Path run = run(ins);
        Path base = base(ins);
        String rel;
        try {
            rel = base.relativize(run).toString().replace('\\', '/');
        } catch (Exception e) {
            rel = run.toString();
        }
        return Lang.tf("已隔离（%s）", rel);
    }
}
