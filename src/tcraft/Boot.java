package tcraft;

import java.io.File;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;

public final class Boot {

    private static final String FX = "javafx.application.Application";
    static final long STARTED_AT = System.nanoTime();
    private static FileChannel instanceLockChannel;
    private static FileLock instanceLock;

    private Boot() {
    }

    public static void main(String[] args) {
        // Prefer IPv4; unreachable IPv6 on public mirrors can stall for tens of seconds.
        if (System.getProperty("java.net.preferIPv4Stack") == null) {
            System.setProperty("java.net.preferIPv4Stack", "true");
        }
        // Wait for the closing old instance to release the data dir and lock; cross-platform.
        args = waitForPrevious(args);
        // The updater replaces files first, then starts the new version.
        if (args.length == 2 && args[0].equals("--apply-to")) {
            Path oldFile = Paths.get(args[1]);
            try {
                SelfUpdate.applyUpdate(oldFile);
            } catch (Throwable t) {
                // javaw has no stderr; log failures to disk and leave a marker.
                System.err.println("[TCL] 应用更新失败：" + t);
                try {
                    Log.error("应用更新失败：" + t);
                    Log.error(Log.describe(t));
                    // keep failure report even if update/ is missing
                    Path marker = Resources.home().resolve("update").resolve("last-apply-error.txt");
                    Files.createDirectories(marker.getParent());
                    Files.writeString(marker, String.valueOf(t));
                } catch (Throwable ignored) {
                }
                try {
                    // On failure keep the jar and roll back; after rename use the file actually installed.
                    Path installed = SelfUpdate.installed;
                    SelfUpdate.startAny(installed != null ? installed : oldFile);
                } catch (Throwable ignored) {
                }
                System.exit(1);
            }
            System.exit(0);
            return;
        }
        // Land the imported data first, then start with the imported config.
        if (args.length == 2 && args[0].equals("--apply-data-import")) {
            if (!applyDataImport(Paths.get(args[1]))) {
                dataImportFail();
                return;
            }
            args = new String[0];
        }
        // Some single-file shells drop args; a marker file hands over the import restart.
        if (args.length == 0) {
            Path pending = Resources.home().toAbsolutePath().normalize()
                    .resolveSibling(Resources.home().getFileName() + ".import-pending");
            if (Files.isRegularFile(pending)) {
                boolean hasSource = false;
                boolean applied = false;
                try {
                    java.util.List<String> lines = Files.readAllLines(pending,
                            java.nio.charset.StandardCharsets.UTF_8);
                    if (lines.size() >= 2 && !lines.get(1).isBlank()) {
                        hasSource = true;
                        waitForPid(parsePid(lines.get(0)), 20_000);
                        // data must not be touched while old process holds the lock
                        if (!acquireInstanceLock()) {
                            System.err.println("[TCL] old instance still running, retry import later");
                            return;
                        }
                        Path source = Paths.get(lines.get(1).trim());
                        if (!Files.isDirectory(source)) {
                            // previous import finished but marker could not be removed
                            hasSource = false;
                        } else {
                            applied = applyDataImport(source);
                        }
                    }
                } catch (Throwable t) {
                    System.err.println("[TCL] 读取导入标记失败：" + t);
                }
                try {
                    Files.deleteIfExists(pending);
                } catch (Throwable ignored) {
                    // If deletion fails, retry on next startup.
                }
                if (hasSource && !applied) {
                    dataImportFail();
                    return;
                }
            }
        }
        // Language is set before any UI.
        applySystemProperties();
        if (Runtime.version().feature() < 17) {
            fail(Lang.t("TCraft Launcher 需要 Java 17 或更高版本。\n\n")
                    + Lang.t("当前 Java：") + System.getProperty("java.version") + "\n"
                    + Lang.t("请安装 64 位 Java 17 后重新运行。"), null);
            return;
        }
        // Prepare JavaFX first so bootstrap does not cause an extra double relaunch.
        if (!hasFx()) {
            try {
                Resources.bootstrap(args);
            } catch (Throwable t) {
                fail(Lang.t("JavaFX 运行库准备失败：\n\n") + t.getMessage()
                        + Lang.t("\n\n请检查网络后重试，或删除 ")
                        + Resources.home().resolve("dependencies") + Lang.t(" 再运行。"), t);
                return;
            }
            if (!hasFx()) {
                fail(Lang.t("找不到 JavaFX 运行时。\n\n")
                        + Lang.t("首次启动要联网下 ~10MB JavaFX～\n")
                        + Lang.t("请检查网络后重试，或删除 ")
                        + Resources.home().resolve("dependencies") + Lang.t(" 再运行。"), null);
                return;
            }
        }
        if (relaunchTuned(args)) {
            System.exit(0);
            return;
        }
        if (!acquireInstanceLock()) {
            System.err.println("[TCL] 已有实例在运行，本次启动退出");
            String notice = Lang.t("启动器已在运行，请切换到已打开的窗口。");
            if (!showDialog("TCraft Launcher", notice, Lang.t("确定"), null)) {
                System.err.println("[TCL] " + notice);
            }
            return;
        }
        cleanupLegacyCache();
        try {
            Resources.bootstrap(args);
        } catch (Throwable t) {
            fail(Lang.t("JavaFX 运行库准备失败：\n\n") + t.getMessage()
                    + Lang.t("\n\n请检查网络后重试，或删除 ")
                    + Resources.home().resolve("dependencies") + Lang.t(" 再运行。"), t);
            return;
        }
        if (!hasFx()) {
            fail(Lang.t("找不到 JavaFX 运行时。\n\n")
                    + Lang.t("首次启动要联网下 ~10MB JavaFX～\n")
                    + Lang.t("请检查网络后重试，或删除 ")
                    + Resources.home().resolve("dependencies") + Lang.t(" 再运行。"), null);
            return;
        }
        try {
            javafx.application.Application.launch(App.class, args);
        } catch (Throwable t) {
            fail(Lang.t("TCraft Launcher 无法启动：\n\n") + t, t);
        }
    }

    // Normal starts come from the native shell; relaunch once with a low-footprint heap.
    private static boolean relaunchTuned(String[] args) {
        if (Boolean.getBoolean("tcl.jvmTuned")) return false;
        Path app = Resources.jar();
        if (app == null) return false;
        try {
            java.util.List<String> cmd = Resources.directLaunchCommand(app, args);
            ProcessBuilder pb = new ProcessBuilder(cmd);
            try {
                pb.directory(Resources.home().toFile());
            } catch (Throwable ignored) {
                // Start by absolute path even when the working dir is unusable.
            }
            // Closed stdin pipe gives immediate EOF on every OS without inheriting a NULL parent handle.
            pb.redirectInput(ProcessBuilder.Redirect.PIPE);
            pb.redirectErrorStream(true);
            try {
                Path log = Resources.logDir().resolve("launch.log");
                Files.createDirectories(log.getParent());
                pb.redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
            } catch (Throwable ignored) {
                pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            }
            pb.start().getOutputStream().close();
            return true;
        } catch (Throwable t) {
            System.err.println("[TCL] JVM 参数重启失败：" + t);
            return false;
        }
    }

    // --wait-pid waits for the old process to release the lock; start anyway on timeout.
    private static String[] waitForPrevious(String[] args) {
        long pid = -1;
        java.util.List<String> rest = new java.util.ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--wait-pid") && i + 1 < args.length) {
                pid = parsePid(args[++i]);
            } else {
                rest.add(args[i]);
            }
        }
        waitForPid(pid, 20_000);
        return rest.toArray(new String[0]);
    }

    private static long parsePid(String text) {
        try {
            return Long.parseLong(text.trim());
        } catch (Throwable ignored) {
            return -1;
        }
    }

    // The old process may still be closing; wait up to timeout ms.
    private static void waitForPid(long pid, long timeoutMillis) {
        if (pid <= 0) return;
        try {
            java.util.Optional<ProcessHandle> old = ProcessHandle.of(pid);
            if (old.isPresent() && old.get().isAlive()) {
                old.get().onExit().get(timeoutMillis, java.util.concurrent.TimeUnit.MILLISECONDS);
            }
        } catch (Throwable ignored) {
            // Continue on timeout or when the process cannot be queried.
        }
    }

    private static boolean acquireInstanceLock() {
        if (instanceLock != null && instanceLock.isValid()) return true;
        // stub mutex unreliable; file lock keeps single instance
        Path lockFile = Resources.home().resolve("launcher.lock");
        try {
            // The lock file may be a symlink; never follow it to lock an outside file.
            if (Files.isSymbolicLink(lockFile)) Files.deleteIfExists(lockFile);
        } catch (Exception ignored) {
        }
        // Old process exit can exceed 2s; allow 10s for an import restart.
        for (int attempt = 0; attempt < 100; attempt++) {
            FileChannel ch;
            try {
                ch = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                        java.nio.file.LinkOption.NOFOLLOW_LINKS);
            } catch (Exception e) {
                // Directory is not writable: do not block startup (single-instance protection is inactive)
                System.err.println("[TCL] 实例锁文件不可用，单实例保护未生效，存在并发写入风险：" + e);
                try {
                    Log.error("实例锁文件不可用，单实例保护未生效：" + Log.describe(e));
                } catch (Throwable ignored) {
                }
                return true;
            }
            try {
                FileLock lock = ch.tryLock();
                if (lock != null) {
                    instanceLockChannel = ch;
                    instanceLock = lock;
                    return true;
                }
                ch.close();
            } catch (OverlappingFileLockException e) {
                closeQuietly(ch);
                return false;
            } catch (Exception e) {
                // A held lock means another instance is running.
                closeQuietly(ch);
                return false;
            }
            try {
                // Give the old process a moment to exit.
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    private static void closeQuietly(FileChannel ch) {
        try {
            ch.close();
        } catch (Exception ignored) {
        }
    }

    private static void cleanupLegacyCache() {
        Path cache = Resources.home().resolve("TCraftLauncher.jar");
        if (!Files.exists(cache)) return;
        for (int attempt = 0; attempt < 20; attempt++) {
            try {
                Files.deleteIfExists(cache);
                return;
            } catch (Throwable ignored) {
                // The old process may still hold the jar; delete later.
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    static void releaseInstanceLock() {
        try {
            if (instanceLock != null) instanceLock.release();
        } catch (Exception ignored) {
        }
        try {
            if (instanceLockChannel != null) instanceLockChannel.close();
        } catch (Exception ignored) {
        }
        instanceLock = null;
        instanceLockChannel = null;
    }

    private static void applySystemProperties() {
        try {
            java.util.Properties p = new java.util.Properties();
            Path cfg = Resources.home().resolve("config.properties");
            if (Files.isRegularFile(cfg)) {
                try (java.io.InputStream in = Files.newInputStream(cfg)) {
                    p.load(in);
                }
            }
            int fps = parseInt(p.getProperty("UiMaxFps", "0"));
            if (fps > 0) {
                System.setProperty("javafx.animation.pulse", String.valueOf(fps));
                System.setProperty("prism.targetvblank", String.valueOf(fps));
            }
            boolean lowMemory = lowMemoryMode(p.getProperty("SystemLowMemoryMode", "auto"));
            System.setProperty("tcl.lowMemory", Boolean.toString(lowMemory));
            boolean disableGpu = "true".equalsIgnoreCase(
                    p.getProperty("SystemDisableHardwareAcceleration", "false"));
            System.setProperty("tcl.disableHardwareAcceleration", Boolean.toString(disableGpu));
            if (disableGpu) {
                // low-memory mode only limits heap; GPU pipeline disabled elsewhere
                System.setProperty("prism.order", "sw");
                System.setProperty("prism.forceGPU", "false");
                System.setProperty("prism.vsync", "false");
            }
            if ("true".equalsIgnoreCase(p.getProperty("SystemDebugMode", "false"))) {
                System.setProperty("prism.verbose", "true");
            }
            // Read language before Data.get: 0 zh / 1 en / 2 zh-TW / 3 system.
            Lang.setMode(parseInt(p.getProperty("SystemLanguage", "0")));
        } catch (Throwable ignored) {
            // Start with defaults on a broken config.
        }
    }

    private static int parseInt(String raw) {
        try {
            return Integer.parseInt(raw == null ? "" : raw.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static boolean lowMemoryMode(String raw) {
        String mode = raw == null ? "auto" : raw.trim().toLowerCase(java.util.Locale.ROOT);
        if (mode.equals("on") || mode.equals("true") || mode.equals("1")) return true;
        if (mode.equals("off") || mode.equals("false") || mode.equals("0")) return false;
        long total = totalMemory();
        // auto heap limits only on low-memory machines; rendering stays platform default
        return total > 0 && total <= 8L * 1024 * 1024 * 1024;
    }

    private static long totalMemory() {
        try {
            Object bean = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
            if (bean instanceof com.sun.management.OperatingSystemMXBean os) {
                return os.getTotalMemorySize();
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    // JavaFX dialog helper; BootDialog is only loaded once JavaFX is available.
    private static boolean showDialog(String title, String text, String primary, String secondary) {
        if (!hasFx()) return false;
        return BootDialog.show(title, text, primary, secondary);
    }

    private static boolean hasFx() {
        try {
            Class.forName(FX, false, Boot.class.getClassLoader());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean applyDataImport(Path staging) {
        Path stage = staging.toAbsolutePath().normalize();
        Path base = Resources.home().toAbsolutePath().normalize();
        Path payload = stage.resolve("data").normalize();
        try {
            // Accept only temp dirs made by DataBackup as import sources.
            Path parent = base.getParent();
            if (parent == null || stage.getParent() == null || !stage.getParent().equals(parent)) {
                throw new IOException("导入临时目录不在启动器数据目录旁");
            }
            String prefix = "." + base.getFileName() + "-import-";
            if (!stage.getFileName().toString().startsWith(prefix)) {
                throw new IOException("导入临时目录名称不正确");
            }
            if (Files.isSymbolicLink(stage) || Files.isSymbolicLink(base)
                    || Files.isSymbolicLink(payload)) {
                throw new IOException("数据导入路径不能是符号链接");
            }
            if (!Files.isDirectory(payload)) throw new IOException("导入临时目录不完整");
            String marker = Files.readString(stage.resolve("import.json"), java.nio.charset.StandardCharsets.UTF_8);
            java.util.Map<String, Object> root = Json.obj(Json.parse(marker));
            if (!"tcraft-backup-import".equals(Json.str(root, "type", ""))) {
                throw new IOException("导入标记类型不正确");
            }
            // Old window exit and lock release take time; single-file shells hold handles in .tcl.
            // So snapshot old data and overwrite per file instead of renaming the whole dir; same on all platforms.
            Thread.sleep(1200);
            Path backup = base.resolveSibling(base.getFileName() + ".pre-import-"
                    + System.currentTimeMillis());
            if (Files.exists(base)) {
                snapshotDir(base, backup);
                Path oldConfig = base.resolve("config.properties");
                if (Files.isRegularFile(oldConfig)
                        && !Files.isRegularFile(backup.resolve("config.properties"))) {
                    throw new IOException("旧配置备份失败，已中止导入以免覆盖原数据");
                }
            }
            int failed = copyOver(payload, base);
            Path config = base.resolve("config.properties");
            Path sourceConfig = payload.resolve("config.properties");
            if (!Files.isRegularFile(config) || Files.size(config) <= 0) {
                throw new IOException("导入后缺少 config.properties，"
                        + failed + " 个文件被占用或写入失败");
            }
            if (failed > 0 || Files.mismatch(sourceConfig, config) != -1) {
                throw new IOException("导入未完整写入，"
                        + failed + " 个文件被占用或写入失败，旧数据保留在 " + backup.getFileName());
            }
            Io.deleteTree(stage);
            return true;
        } catch (Throwable t) {
            System.err.println("[TCL] 应用数据导入失败：" + t);
            try {
                Log.error("应用数据导入失败：" + Log.describe(t));
            } catch (Throwable ignored) {
            }
            return false;
        }
    }

    private static void dataImportFail() {
        String text = "导入失败～ 旧数据已快照 查下磁盘权限和空间";
        System.err.println("[TCL] " + text);
        if (!showDialog("TCraft Launcher", text, Lang.t("确定"), null)) {
            try {
                Log.error(text);
            } catch (Throwable ignored) {
            }
        }
        System.exit(1);
    }

    // Snapshot old data to .tcl.pre-import-* before import; skip runtimes and game dirs to avoid copying GBs.
    private static final java.util.Set<String> SNAPSHOT_SKIP = java.util.Set.of(
            "cache", "log", "logs", "update", "dependencies", "java", "EasyTier",
            "assets", "libraries", "versions", "mods", "saves", "resourcepacks",
            "shaderpacks", "crash-reports", "screenshots", "replay_recordings", "backups", "backup");

    private static void snapshotDir(Path base, Path backup) {
        try {
            Files.walkFileTree(base, new java.nio.file.SimpleFileVisitor<Path>() {
                @Override
                public java.nio.file.FileVisitResult preVisitDirectory(Path dir,
                        java.nio.file.attribute.BasicFileAttributes attrs) {
                    if (dir.equals(base)) return java.nio.file.FileVisitResult.CONTINUE;
                    String first = base.relativize(dir).getName(0).toString();
                    return SNAPSHOT_SKIP.contains(first)
                            ? java.nio.file.FileVisitResult.SKIP_SUBTREE
                            : java.nio.file.FileVisitResult.CONTINUE;
                }

                @Override
                public java.nio.file.FileVisitResult visitFile(Path file,
                        java.nio.file.attribute.BasicFileAttributes attrs) {
                    try {
                        Path out = backup.resolve(base.relativize(file));
                        Files.createDirectories(out.getParent());
                        Files.copy(file, out, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    } catch (Throwable ignored) {
                        // Skip locked files; the snapshot is only a fallback.
                    }
                    return java.nio.file.FileVisitResult.CONTINUE;
                }

                @Override
                public java.nio.file.FileVisitResult visitFileFailed(Path file, IOException e) {
                    return java.nio.file.FileVisitResult.CONTINUE;
                }
            });
        } catch (Throwable ignored) {
            // A failed snapshot does not block the import.
        }
    }

    // Overwrite the data dir file by file from the backup; return the failure count.
    private static int copyOver(Path payload, Path base) throws IOException {
        int[] failed = {0};
        Files.walkFileTree(payload, new java.nio.file.SimpleFileVisitor<Path>() {
            @Override
            public java.nio.file.FileVisitResult preVisitDirectory(Path dir,
                    java.nio.file.attribute.BasicFileAttributes attrs) {
                if (attrs.isSymbolicLink()) return java.nio.file.FileVisitResult.SKIP_SUBTREE;
                try {
                    Files.createDirectories(base.resolve(payload.relativize(dir)));
                } catch (Throwable ignored) {
                    failed[0]++;
                }
                return java.nio.file.FileVisitResult.CONTINUE;
            }

            @Override
            public java.nio.file.FileVisitResult visitFile(Path file,
                    java.nio.file.attribute.BasicFileAttributes attrs) {
                if (attrs.isSymbolicLink()) return java.nio.file.FileVisitResult.CONTINUE;
                try {
                    Path out = base.resolve(payload.relativize(file));
                    Files.createDirectories(out.getParent());
                    Files.copy(file, out, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                } catch (Throwable ignored) {
                    failed[0]++;
                }
                return java.nio.file.FileVisitResult.CONTINUE;
            }
        });
        return failed[0];
    }

    private static void fail(String text, Throwable t) {
        Path crash = t == null ? null : writeCrash(t);
        String full = text + (crash == null ? "" : Lang.t("\n\n详细堆栈已写入：\n") + crash)
                + Lang.t("\n\n勿发截图，导出错误报告后发到 TCL 群（1131373915）。");
        System.err.println(full);
        try {
            Log.error(full);
        } catch (Throwable ignored) {
        }
        // Terminal actions use the exit wording
        boolean export = showDialog(Lang.t("TCraft Launcher 启动失败"), full,
                Lang.t("导出错误报告"), Lang.t("退出程序"));
        if (export) exportReport(full, t);
        System.exit(1);
    }

    private static void exportReport(String text, Throwable t) {
        try {
            Log.pruneReports();
            Path dir = Resources.home().resolve("feedback");
            Files.createDirectories(dir);
            String stamp = java.time.LocalDateTime.now()
                    .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            Path file = dir.resolve("TCraft-错误报告-" + stamp + ".log");
            StringBuilder sb = new StringBuilder();
            sb.append("TCraft Launcher ").append(Build.VERSION)
                    .append("（").append(Build.EDITION).append("）错误报告\n");
            sb.append("时间：").append(java.time.LocalDateTime.now().withNano(0)).append('\n');
            sb.append("\n===== 报错 =====\n").append(text).append('\n');
            if (t != null) {
                java.io.StringWriter sw = new java.io.StringWriter();
                t.printStackTrace(new java.io.PrintWriter(sw));
                sb.append("\n===== 完整堆栈 =====\n").append(sw).append('\n');
            }
            sb.append("\n===== 诊断信息 =====\n")
                    .append("系统：").append(System.getProperty("os.name")).append(' ')
                    .append(System.getProperty("os.version")).append(' ')
                    .append(System.getProperty("os.arch")).append('\n')
                    .append("Java：").append(System.getProperty("java.version")).append(" (")
                    .append(System.getProperty("java.vendor")).append(")\n")
                    .append("工作目录：").append(System.getProperty("user.dir")).append('\n')
                    .append("配置目录：").append(Resources.home()).append('\n');
            sb.append("\n===== 完整日志 =====\n");
            String dump = Log.exportAll();
            sb.append(dump.isEmpty() ? "（暂无日志）\n" : dump);
            // UTF-8 BOM keeps Notepad/QQ from garbling text.
            Files.writeString(file, "\uFEFF" + Redact.apply(sb.toString()), java.nio.charset.StandardCharsets.UTF_8);
            try {
                Shell.openFolder(dir.toString());
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }
    }

    // Logs can be tens of MB; keep only the tail.
    static Path writeCrash(Throwable t) {
        return Log.crash(t);
    }
}
