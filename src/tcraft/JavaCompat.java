package tcraft;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

public final class JavaCompat {

    public enum State { OK, LOW, MISSING, UNKNOWN }

    public record Check(int required, int actual, String path, State state,
                        String component, String detail) {
    }

    private JavaCompat() {
    }

    static int required(Data.Instance instance) {
        int value = 0;
        try {
            value = GameLauncher.requiredJava(instance);
        } catch (Exception ignored) {
        }
        if (value <= 0) {
            try {
                value = GameLauncher.guessJava(GameLauncher.resolveLaunchVersion(instance));
            } catch (Exception ignored) {
            }
        }
        return value > 0 ? value : 17;
    }

    private static int majorOf(String path, List<Data.JavaRuntime> runtimes) {
        if (path == null || path.isEmpty()) return 0;
        try {
            String normalized = Paths.get(path).toAbsolutePath().normalize().toString();
            for (Data.JavaRuntime rt : runtimes) {
                if (normalized.equals(normalize(rt.path()))) return rt.major();
            }
            return Files.isRegularFile(Paths.get(path)) ? Data.javaMajorFast(path) : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private static String normalize(String path) {
        try {
            return Paths.get(path).toAbsolutePath().normalize().toString();
        } catch (Exception e) {
            return "";
        }
    }

    public static Check check(Data.Instance instance) {
        Data data = Data.get();
        int required = required(instance);
        List<Data.JavaRuntime> runtimes = data.hasJavaScanCache()
                ? data.scanJavaRuntimes() : List.of();
        String explicit = data.getInstance("Java", "");
        String path = "";
        int actual = 0;
        if (explicit != null && !explicit.isBlank() && !"@auto".equals(explicit)) {
            path = explicit;
            actual = majorOf(path, runtimes);
        } else {
            Data.JavaRuntime best = null;
            for (Data.JavaRuntime rt : runtimes) {
                if (!Data.javaIs64(rt.path())) continue;
                if (rt.major() >= required && (best == null || rt.major() < best.major())) best = rt;
            }
            if (best != null) {
                path = best.path();
                actual = best.major();
            } else if (!data.javaPath.isEmpty()) {
                path = data.javaPath;
                actual = majorOf(path, runtimes);
            } else if (!runtimes.isEmpty()) {
                path = runtimes.get(0).path();
                actual = majorOf(path, runtimes);
            }
        }
        State state;
        if (path.isEmpty()) state = State.MISSING;
        else if (actual <= 0) state = State.UNKNOWN;
        else if (actual < required) state = State.LOW;
        else state = State.OK;
        String detail = switch (state) {
            case OK -> Lang.tf("需要 Java %d · 当前 Java %d · 匹配", required, actual);
            case LOW -> Lang.tf("需要 Java %d，当前 Java %d",
                    required, actual);
            case MISSING -> Lang.tf("需要 Java %d · 启动时自动下载", required);
            case UNKNOWN -> Lang.tf("需要 Java %d · Java 版本未知", required);
        };
        return new Check(required, actual, path, state, GameLauncher.componentFor(required), detail);
    }

    public static double installProgress(String component) {
        String title = "下载 " + component;
        for (Tasks.Task t : Tasks.INSTANCE.active()) {
            if (title.equals(t.title)) return Math.max(0, Math.min(1, t.progress));
        }
        return -1;
    }

    public static String installStage(String component) {
        String title = "下载 " + component;
        for (Tasks.Task t : Tasks.INSTANCE.active()) {
            if (title.equals(t.title)) return t.stage == null ? "" : t.stage;
        }
        return "";
    }

    public static List<Data.JavaRuntime> runtimes() {
        Data data = Data.get();
        return data.hasJavaScanCache() ? data.scanJavaRuntimes() : List.of();
    }
}
