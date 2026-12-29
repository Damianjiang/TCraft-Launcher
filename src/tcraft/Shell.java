package tcraft;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class Shell {

    private Shell() {
    }

    // Split on whitespace, keeping spaces inside quotes.
    public static List<String> splitArgs(String text) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        StringBuilder cur = new StringBuilder();
        char quote = 0;
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == '\\' && quote == '"' && i + 1 < text.length()
                        && (text.charAt(i + 1) == '"' || text.charAt(i + 1) == '\\')) {
                    cur.append(text.charAt(++i));
                } else if (c == quote) {
                    quote = 0;
                } else {
                    cur.append(c);
                }
            } else if (c == '"' || c == '\'') {
                quote = c;
                quoted = true;
            } else if (Character.isWhitespace(c)) {
                if (quoted || cur.length() > 0) {
                    out.add(cur.toString());
                    cur.setLength(0);
                    quoted = false;
                }
            } else {
                cur.append(c);
            }
        }
        if (quoted || cur.length() > 0) out.add(cur.toString());
        return out;
    }

    private static boolean isMac() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        return os.contains("mac") || os.contains("darwin");
    }

    public static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("windows");
    }

    public static boolean mac() {
        return isMac();
    }

    public static boolean linux() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        return os.contains("linux") || os.contains("nix") || os.contains("nux") || os.contains("aix")
                || os.contains("freebsd") || os.contains("openbsd") || os.contains("netbsd");
    }

    public static java.nio.file.Path desktopDir() {
        String home = System.getProperty("user.home", "");
        if (windows()) {
            // OneDrive or enterprise policy may redirect the desktop.
            for (String env : new String[]{"OneDrive", "OneDriveCommercial"}) {
                String value = System.getenv(env);
                if (value == null || value.isBlank()) continue;
                java.nio.file.Path p = java.nio.file.Paths.get(value, "Desktop");
                if (java.nio.file.Files.isDirectory(p)) return p;
            }
            java.nio.file.Path plain = java.nio.file.Paths.get(home, "Desktop");
            if (java.nio.file.Files.isDirectory(plain)) return plain;
            java.nio.file.Path localized = java.nio.file.Paths.get(home, "桌面");
            if (java.nio.file.Files.isDirectory(localized)) return localized;
        }
        if (linux()) {
            try {
                String cfgHome = System.getenv("XDG_CONFIG_HOME");
                java.nio.file.Path cfg = cfgHome != null && !cfgHome.isBlank()
                        ? java.nio.file.Paths.get(cfgHome, "user-dirs.dirs")
                        : java.nio.file.Paths.get(home, ".config", "user-dirs.dirs");
                if (java.nio.file.Files.isRegularFile(cfg)
                        && java.nio.file.Files.size(cfg) <= 1024L * 1024) {
                    for (String line : java.nio.file.Files.readAllLines(cfg)) {
                        if (!line.startsWith("XDG_DESKTOP_DIR=")) continue;
                        String value = line.substring("XDG_DESKTOP_DIR=".length()).replace("\"", "").trim();
                        value = value.replace("${HOME}", home).replace("$HOME", home);
                        if (!value.isEmpty()) {
                            java.nio.file.Path p = java.nio.file.Paths.get(value);
                            return p.isAbsolute() ? p : java.nio.file.Paths.get(home, value);
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return java.nio.file.Paths.get(home, "Desktop");
    }

    public static void setProcessPriority(long pid, int level) {
        if (pid <= 0 || level == 1) return;
        try {
            if (windows()) {
                String cls = switch (level) {
                    case 0 -> "AboveNormal";
                    case 2 -> "BelowNormal";
                    case 3 -> "High";
                    case 4 -> "RealTime";
                    default -> null;
                };
                if (cls == null) return;
                // wmic is gone; use PowerShell.
                runHidden(30, "powershell", "-NoProfile", "-NonInteractive", "-Command",
                        "(Get-Process -Id " + pid + " -ErrorAction Stop).PriorityClass='" + cls + "'");
                return;
            }
            // Lower renice values mean higher priority.
            int nice = switch (level) {
                case 0 -> -5;
                case 2 -> 10;
                case 3 -> -10;
                case 4 -> -15;
                default -> 0;
            };
            if (nice == 0) return;
            runHidden("renice", "-n", String.valueOf(nice), "-p", String.valueOf(pid));
        } catch (Exception ignored) {
        }
    }

    private static final java.util.Set<String> GPU_APPLIED = java.util.Collections.newSetFromMap(
            new java.util.concurrent.ConcurrentHashMap<>());

    // Make a given java prefer the discrete GPU; Windows only, once per path.
    public static void setHighPerformanceGpu(String javaPath) {
        if (!windows() || javaPath == null || javaPath.isBlank()) return;
        String path;
        try {
            path = new File(javaPath).getAbsolutePath();
        } catch (Exception e) {
            return;
        }
        String key = path.toLowerCase(java.util.Locale.ROOT);
        if (!GPU_APPLIED.add(key)) return;
        try {
            int code = runHidden(3, "reg", "add", "HKCU\\Software\\Microsoft\\DirectX\\UserGpuPreferences",
                    "/v", path, "/t", "REG_SZ", "/d", "GpuPreference=2;", "/f");
            if (code != 0) throw new java.io.IOException("reg 退出状态 " + code);
        } catch (Exception e) {
            GPU_APPLIED.remove(key);
        }
    }

    private static int runHidden(long timeoutSeconds, String... cmd) throws java.io.IOException {
        Process p;
        try {
            p = new ProcessBuilder(cmd).redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        } catch (java.io.IOException e) {
            Data.get().log("命令启动失败：" + cmd[0] + "（" + Log.describe(e) + "）");
            throw e;
        }
        try {
            if (!p.waitFor(timeoutSeconds, java.util.concurrent.TimeUnit.SECONDS)) {
                p.descendants().forEach(ProcessHandle::destroyForcibly);
                p.destroyForcibly();
                Data.get().log("命令超时已强制结束：" + cmd[0] + "（" + timeoutSeconds + " 秒）");
                return -1;
            }
            int code = p.exitValue();
            if (code != 0) Data.get().log("命令退出状态 " + code + "：" + cmd[0]);
            return code;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            p.destroyForcibly();
            return -1;
        }
    }

    private static void runHidden(String... cmd) throws java.io.IOException {
        runHidden(10, cmd);
    }

    // On Linux/macOS, open needs the exit code, not just a started process.
    private static boolean openExternally(String... cmd) {
        try {
            Process p = new ProcessBuilder(cmd)
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (fxThread()) {
                // A browser or file manager may stay open; the FX thread must not wait.
                if (p.waitFor(200, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                    return p.exitValue() == 0;
                }
                Threads.start("TCL-Open-Check", () -> {
                    try {
                        p.waitFor(2, java.util.concurrent.TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
                return true;
            }
            if (!p.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)) {
                // Some open calls hang until the browser exits; launching is success, do not block the caller.
                return true;
            }
            return p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean fxThread() {
        try {
            return javafx.application.Platform.isFxApplicationThread();
        } catch (Throwable t) {
            return false;
        }
    }

    // Allow web schemes only; keep file:/javascript:/custom handlers out of the system opener.
    private static boolean webUrl(String url) {
        try {
            java.net.URI uri = java.net.URI.create(url.trim());
            String scheme = uri.getScheme();
            if (scheme == null) return false;
            scheme = scheme.toLowerCase(java.util.Locale.ROOT);
            return ("http".equals(scheme) || "https".equals(scheme))
                    && uri.getHost() != null && !uri.getHost().isBlank();
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean openUrl(String url) {
        if (url == null || url.isBlank() || !webUrl(url)) return false;
        if (isMac()) return openExternally("open", url);
        if (linux()) {
            return openExternally("xdg-open", url) || openExternally("gio", "open", url);
        }
        if (!windows()) return false;
        return openExternally("rundll32", "url.dll,FileProtocolHandler", url);
    }

    public static boolean openFolder(String path) {
        return openFile(path);
    }

    public static boolean openFile(String path) {
        if (path == null || path.isBlank()) return false;
        File f = new File(path);
        if (isMac()) return openExternally("open", f.getAbsolutePath());
        if (linux()) {
            return openExternally("xdg-open", f.getAbsolutePath())
                    || openExternally("gio", "open", f.getAbsolutePath());
        }
        if (!windows()) return false;
        try {
            // Avoid cmd.exe so &|^ cannot act as separators
            if (f.isDirectory()) {
                new ProcessBuilder("explorer.exe", f.getAbsolutePath()).redirectErrorStream(true)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
                return true;
            }
            return openExternally("rundll32.exe", "url.dll,FileProtocolHandler", f.getAbsolutePath());
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean deleteToRecycleBin(String path) {
        if (path == null || path.isBlank()) return false;
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        if (os.contains("mac") || os.contains("darwin")) {
            try {
                String script = "tell application \"Finder\" to delete POSIX file \""
                        + path.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
                Process p = new ProcessBuilder("osascript", "-e", script)
                        .redirectErrorStream(true)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
                if (!p.waitFor(30, java.util.concurrent.TimeUnit.SECONDS)) {
                    p.destroyForcibly();
                    return false;
                }
                return p.exitValue() == 0;
            } catch (Exception e) {
                return false;
            }
        }
        if (!os.contains("windows")) {
            // A gio failure is final; never fall back to permanent delete.
            try {
                Process p = new ProcessBuilder("gio", "trash", path)
                        .redirectErrorStream(true)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
                if (!p.waitFor(20, java.util.concurrent.TimeUnit.SECONDS)) {
                    p.destroyForcibly();
                    return false;
                }
                return p.exitValue() == 0;
            } catch (Exception e) {
                return false;
            }
        }
        try {
            String target = path.replace("'", "''");
            boolean dir = new File(path).isDirectory();
            String api = dir
                    ? "[Microsoft.VisualBasic.FileIO.FileSystem]::DeleteDirectory('" + target + "','OnlyErrorDialogs','SendToRecycleBin')"
                    : "[Microsoft.VisualBasic.FileIO.FileSystem]::DeleteFile('" + target + "','OnlyErrorDialogs','SendToRecycleBin')";
            Process p = new ProcessBuilder("powershell", "-NoProfile", "-Command",
                    "Add-Type -AssemblyName Microsoft.VisualBasic; " + api)
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (!p.waitFor(30, java.util.concurrent.TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }
}
