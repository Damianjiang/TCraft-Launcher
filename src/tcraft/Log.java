package tcraft;

import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;

// Async log: callers enqueue, a daemon thread writes.
public final class Log {

    private static final int QUEUE_CAPACITY = 4096;
    private static final long MAX_FILE_BYTES = 2L * 1024 * 1024;
    private static final int KEEP_ROTATIONS = 4;
    private static final long EXPORT_LIMIT = 32L * 1024 * 1024;
    // mainWriter/errorWriter rotate at MAX_FILE_BYTES with KEEP_ROTATIONS archives:
    // launcher.log group <= 10 MB, errors.log group <= 10 MB, launch/crash <= ~3 MB.
    // Timestamped export copies have no rotation, so cap them by count AND total bytes.
    private static final int KEEP_STARTUP_REPORTS = 5;
    private static final long MAX_STARTUP_REPORT_BYTES = 4L * 1024 * 1024;
    private static final int KEEP_FEEDBACK_REPORTS = 8;
    private static final long MAX_FEEDBACK_REPORT_BYTES = 8L * 1024 * 1024;
    private static final int KEEP_INSTALLER_LOGS = 8;
    private static final long MAX_INSTALLER_LOG_BYTES = 16L * 1024 * 1024;

    private static final Object LOCK = new Object();
    private static final ArrayBlockingQueue<String[]> QUEUE = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
    private static final AtomicLong DROPPED = new AtomicLong();
    private static final AtomicBoolean SESSION = new AtomicBoolean();
    private static volatile boolean started;
    private static volatile boolean stopping;
    private static BufferedWriter mainWriter;
    private static BufferedWriter errWriter;
    private static long mainBytes;
    private static long errorBytes;

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(Log::flushAndClose, "TCL-Log-Flush"));
    }

    private Log() {
    }

    public static void info(String line) {
        if (line != null) enqueue(Redact.apply(line), false);
    }

    public static void error(String text) {
        if (text != null) enqueue(Redact.apply(text), true);
    }

    // Logs and errors share the environment block.
    public static String environment() {
        StringBuilder sb = new StringBuilder();
        sb.append("软件：TCraft Launcher ").append(Build.VERSION)
                .append("（").append(Build.EDITION).append("）\n");
        sb.append("系统：").append(System.getProperty("os.name", ""))
                .append(' ').append(System.getProperty("os.version", ""))
                .append(" (").append(System.getProperty("os.arch", "")).append(")\n");
        sb.append("Java：").append(System.getProperty("java.version", ""))
                .append(" (").append(System.getProperty("java.vendor", "")).append(")\n");
        sb.append("目录：").append(Resources.home());
        return sb.toString();
    }

    public static void startSession() {
        if (!SESSION.compareAndSet(false, true)) return;
        try {
            // Archive launch.log past 1MB.
            rotateIfBig(Resources.logDir().resolve("launch.log"), 1024 * 1024, "launch");
            // One-off legacy cleanup: reading and rewriting the whole 2 MB log before the
            // first frame made every start slower as the log grew. New sessions never add
            // duplicate environment blocks, so a marker makes this a single event.
            compactLegacyLogsOnce();
            // Report pruning runs on the idle startup timeline, not on the FX thread here.
        } catch (Throwable ignored) {
        }
        String header = "===== 启动 " + LocalDateTime.now().withNano(0) + " =====";
        try {
            Path file = Resources.logDir().resolve("launcher.log");
            // Write the environment block once per new log; later starts do not pile it up.
            if (!Files.isRegularFile(file) || Files.size(file) == 0) {
                header += "\n" + environment();
            }
        } catch (Throwable ignored) {
        }
        info(header);
    }

    private static void compactLegacyLogsOnce() {
        try {
            Path marker = Resources.logDir().resolve(".log-compacted");
            if (Files.isRegularFile(marker)) return;
            long started = Boolean.getBoolean("tcl.time") ? System.nanoTime() : 0;
            compactLegacyLogs();
            try {
                Files.writeString(marker, "1", StandardCharsets.UTF_8);
            } catch (Throwable ignored) {
            }
            if (started != 0) {
                info("startup phase: log compaction " + (System.nanoTime() - started) / 1_000_000 + " ms");
            }
        } catch (Throwable ignored) {
        }
    }

    // Clean duplicate environment blocks written by older versions.
    private static void compactLegacyLogs() {
        compactEnvironment("errors.log", true);
        compactEnvironment("launcher.log", false);
        compactEnvironment("crash.txt", false);
    }

    private static void compactEnvironment(String name, boolean removeAll) {
        try {
            Path file = Resources.logDir().resolve(name);
            if (!Files.isRegularFile(file) || Files.size(file) == 0) return;
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            List<String> out = new ArrayList<>(lines.size());
            boolean seen = false;
            boolean keepBlock = false;
            for (String line : lines) {
                boolean env = line.startsWith("软件：") || line.startsWith("系统：")
                        || line.startsWith("Java：") || line.startsWith("目录：");
                if (env) {
                    if (removeAll) continue;
                    if (!seen) {
                        seen = true;
                        keepBlock = true;
                    }
                    if (keepBlock) out.add(line);
                    continue;
                }
                keepBlock = false;
                out.add(line);
            }
            if (out.size() != lines.size()) {
                Files.write(file, out, StandardCharsets.UTF_8);
            }
        } catch (Throwable ignored) {
        }
    }

    // Exception text: class name + message + first frame.
    public static String describe(Throwable t) {
        if (t == null) return "无异常对象";
        StringBuilder sb = new StringBuilder();
        Throwable cur = t;
        for (int depth = 0; cur != null && depth < 4; depth++) {
            if (depth > 0) sb.append(" ← ");
            sb.append(cur.getClass().getName()).append(": ");
            String m = cur.getMessage();
            sb.append(m == null || m.isBlank() ? "(无消息)" : m.replace('\r', ' ').replace('\n', ' '));
            cur = cur.getCause() == cur ? null : cur.getCause();
        }
        StackTraceElement[] st = t.getStackTrace();
        if (st.length > 0) sb.append(" @ ").append(st[0]);
        return sb.toString();
    }

    public static Path crash(Throwable t) {
        if (t == null) return null;
        try {
            Path dir = Resources.logDir();
            Path file = dir.resolve("crash.txt");
            rotateIfBig(file, 512 * 1024, "crash");
            boolean fresh = !Files.isRegularFile(file) || Files.size(file) == 0;
            java.io.StringWriter sw = new java.io.StringWriter();
            t.printStackTrace(new java.io.PrintWriter(sw));
            String entry = "===== " + LocalDateTime.now().withNano(0) + " =====\n"
                    + (fresh ? environment() + "\n" : "") + sw;
            Files.writeString(file, Redact.apply(entry), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            return file;
        } catch (Throwable ignored) {
            return null;
        }
    }

    // Full runtime log, sorted by time.
    public static String exportCurrent() {
        return readGroup("launcher.log", EXPORT_LIMIT);
    }

    public static String exportErrors() {
        return readGroup("errors.log", EXPORT_LIMIT);
    }

    public static String exportAll() {
        StringBuilder sb = new StringBuilder();
        long totalBytes = 0;
        for (Path p : allLogFiles()) {
            if (totalBytes >= EXPORT_LIMIT) break;
            String body;
            try {
                if (Files.size(p) > EXPORT_LIMIT - totalBytes) continue;
                body = Files.readString(p, StandardCharsets.UTF_8);
            } catch (Throwable t) {
                continue;
            }
            int bodyBytes = body.getBytes(StandardCharsets.UTF_8).length;
            if (totalBytes + bodyBytes > EXPORT_LIMIT) {
                sb.append("\n… 日志总量超过 ").append(EXPORT_LIMIT / 1024 / 1024)
                        .append(" MB，其余部分已省略\n");
                break;
            }
            sb.append("===== ").append(p.getFileName()).append(" =====\n").append(body).append('\n');
            totalBytes += bodyBytes;
        }
        return sb.toString();
    }

    public static int cleanup() {
        // Stop the writer thread alongside the handles so it does not idle-poll after cleanup
        stopping = true;
        synchronized (LOCK) {
            closeMain();
            closeError();
        }
        int count = 0;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(Resources.logDir(), p -> {
            String n = p.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
            return n.startsWith("launcher") || n.startsWith("errors")
                    || n.startsWith("launch") || n.startsWith("bootstrap")
                    || n.equals("crash.txt") || n.startsWith("crash.")
                    || n.startsWith("tcraft-");
        })) {
            for (Path p : ds) {
                try {
                    if (Files.isRegularFile(p)) {
                        Files.deleteIfExists(p);
                        count++;
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        // Reports live in a separate feedback/ folder; keep the most recent ones recoverable
        count += pruneReports();
        return count;
    }

    // Keep the newest regular files within maxBytes; never follow symlinks.
    public static int pruneOldFiles(Path dir, Predicate<String> match, int keep, long maxBytes) {
        if (dir == null || keep < 0) return 0;
        int removed = 0;
        try {
            if (!Files.isDirectory(dir)) return 0;
            List<Path> files = new ArrayList<>();
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
                for (Path p : ds) {
                    String name = p.getFileName().toString();
                    if (match != null && !match.test(name)) continue;
                    if (Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)) files.add(p);
                }
            }
            // Newest first; name as a deterministic tie-break when timestamps are equal
            files.sort(Comparator.comparingLong(Log::modifiedMillis).reversed()
                    .thenComparing(p -> p.getFileName().toString()));
            long bytes = 0;
            for (int i = 0; i < files.size(); i++) {
                Path p = files.get(i);
                long size;
                try {
                    size = Files.size(p);
                } catch (Throwable ignored) {
                    size = 0;
                }
                if (i >= keep || bytes + size > maxBytes) {
                    try {
                        if (Files.deleteIfExists(p)) removed++;
                    } catch (Throwable ignored) {
                    }
                } else {
                    bytes += size;
                }
            }
        } catch (Throwable ignored) {
        }
        return removed;
    }

    private static long modifiedMillis(Path p) {
        try {
            return Files.getLastModifiedTime(p, LinkOption.NOFOLLOW_LINKS).toMillis();
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    // Cap timestamped startup-failure exports (log/) and feedback reports (feedback/).
    public static int pruneReports() {
        int removed = pruneOldFiles(Resources.logDir(),
                n -> n.startsWith("TCraft-启动失败-") && n.endsWith(".log"),
                KEEP_STARTUP_REPORTS, MAX_STARTUP_REPORT_BYTES);
        Path feedback = Resources.home().resolve("feedback");
        removed += pruneOldFiles(feedback,
                n -> n.startsWith("TCraft-错误报告-") && n.endsWith(".log"),
                KEEP_FEEDBACK_REPORTS, MAX_FEEDBACK_REPORT_BYTES);
        return removed;
    }

    // Installer stdout logs are <loader>-<mc>.log in TCL/installers; same-file reruns truncate.
    public static int pruneInstallerLogs(Path dir) {
        return pruneOldFiles(dir, name -> {
            String n = name.toLowerCase(java.util.Locale.ROOT);
            return n.endsWith(".log") && n.indexOf('-') > 0 && !n.startsWith("tcraft");
        }, KEEP_INSTALLER_LOGS, MAX_INSTALLER_LOG_BYTES);
    }

    public static void flushNow() {
        synchronized (LOCK) {
            writePending();
            flushWriters();
        }
    }

    private static void enqueue(String text, boolean isError) {
        ensureStarted();
        // Cap one log line so huge response bodies in exceptions are not written.
        String line = text;
        if (line.length() > 8192) line = line.substring(0, 8192) + "…";
        if (!QUEUE.offer(new String[]{line, isError ? "1" : "0"})) DROPPED.incrementAndGet();
    }

    private static void ensureStarted() {
        if (started) return;
        synchronized (LOCK) {
            if (started) return;
            started = true;
            Thread t = new Thread(Log::loop, "TCL-Logger");
            t.setDaemon(true);
            t.start();
        }
    }

    private static void loop() {
        List<String[]> batch = new ArrayList<>(256);
        int writeErrors = 0;
        while (!stopping) {
            try {
                String[] first = QUEUE.poll(700, TimeUnit.MILLISECONDS);
                if (first == null) {
                    synchronized (LOCK) {
                        flushWriters();
                    }
                    continue;
                }
                batch.add(first);
                QUEUE.drainTo(batch, 255);
                synchronized (LOCK) {
                    for (String[] e : batch) writeLocked(e[0], "1".equals(e[1]));
                    flushWriters();
                }
                batch.clear();
                if (writeErrors > 0) {
                    synchronized (LOCK) {
                        writeLocked("[" + LocalDateTime.now().withNano(0)
                                + "] [日志] 此前 " + writeErrors + " 次写盘失败已恢复", false);
                        flushWriters();
                    }
                }
                writeErrors = 0;
                long drop = DROPPED.getAndSet(0);
                if (drop > 0) {
                    synchronized (LOCK) {
                        writeLocked("[" + LocalDateTime.now().withNano(0)
                                + "] [日志] 写盘跟不上，丢弃 " + drop + " 条", false);
                        flushWriters();
                    }
                }
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            } catch (Throwable t) {
                writeErrors++;
                System.err.println("[TCL] 日志线程写入异常（第 " + writeErrors + " 次）：" + describe(t));
                // Repeated unrecoverable failures exit the loop; the shutdown hook drains what remains
                if (writeErrors >= 5) break;
            }
        }
        boolean shutdownRequested = stopping;
        flushAndClose();
        // Abnormal exit: reopen on the next enqueue instead of dropping logs for the rest of the session
        if (!shutdownRequested) {
            stopping = false;
            started = false;
        }
    }

    private static void writePending() {
        List<String[]> rest = new ArrayList<>();
        QUEUE.drainTo(rest);
        for (String[] e : rest) writeLocked(e[0], "1".equals(e[1]));
    }

    private static void writeLocked(String text, boolean isError) {
        try {
            BufferedWriter w = main();
            if (w != null) {
                w.write(text);
                w.newLine();
                mainBytes += text.length() + 1;
                if (mainBytes > MAX_FILE_BYTES) {
                    closeMain();
                    main();
                }
            }
            if (isError) {
                BufferedWriter ew = errorWriter();
                if (ew != null) {
                    ew.write(text);
                    ew.newLine();
                    errorBytes += text.length() + 1;
                    if (errorBytes > MAX_FILE_BYTES) {
                        closeError();
                        errorWriter();
                    }
                }
            }
        } catch (Throwable t) {
            // Record the root cause before dropping the writers; stderr survives when log files are unusable
            System.err.println("[TCL] 日志写盘失败：" + describe(t));
            closeMain();
            closeError();
        }
    }

    private static BufferedWriter main() {
        if (mainWriter == null) {
            try {
                Path file = Resources.logDir().resolve("launcher.log");
                rotate("launcher.log");
                mainWriter = Files.newBufferedWriter(file, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                mainBytes = Files.size(file);
            } catch (Throwable t) {
                mainWriter = null;
            }
        }
        return mainWriter;
    }

    private static BufferedWriter errorWriter() {
        if (errWriter == null) {
            try {
                Path file = Resources.logDir().resolve("errors.log");
                rotate("errors.log");
                errWriter = Files.newBufferedWriter(file, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                errorBytes = Files.size(file);
            } catch (Throwable t) {
                errWriter = null;
            }
        }
        return errWriter;
    }

    private static void rotate(String base) {
        try {
            Path dir = Resources.logDir();
            Path file = dir.resolve(base);
            if (!Files.isRegularFile(file) || Files.size(file) <= MAX_FILE_BYTES) return;
            String stem = base.endsWith(".log") ? base.substring(0, base.length() - 4) : base;
            Files.deleteIfExists(dir.resolve(stem + "." + KEEP_ROTATIONS + ".log"));
            for (int i = KEEP_ROTATIONS - 1; i >= 1; i--) {
                Path from = dir.resolve(stem + "." + i + ".log");
                Path to = dir.resolve(stem + "." + (i + 1) + ".log");
                if (Files.isRegularFile(from)) Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
            }
            Files.move(file, dir.resolve(stem + ".1.log"), StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable ignored) {
        }
    }

    private static void rotateIfBig(Path file, long limit, String stem) {
        try {
            if (!Files.isRegularFile(file) || Files.size(file) <= limit) return;
            Files.move(file, file.resolveSibling(stem + ".1.txt"), StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable ignored) {
        }
    }

    private static String readGroup(String base, long limit) {
        StringBuilder sb = new StringBuilder();
        long totalBytes = 0;
        try {
            Path dir = Resources.logDir();
            String stem = base.endsWith(".log") ? base.substring(0, base.length() - 4) : base;
            List<Path> files = new ArrayList<>();
            for (int i = KEEP_ROTATIONS; i >= 1; i--) files.add(dir.resolve(stem + "." + i + ".log"));
            files.add(dir.resolve(base));
            for (Path p : files) {
                if (!Files.isRegularFile(p)) continue;
                if (Files.size(p) > limit - totalBytes) {
                    sb.append("\n… 日志超过 ").append(limit / 1024 / 1024).append(" MB，其余部分已省略\n");
                    break;
                }
                String body = Files.readString(p, StandardCharsets.UTF_8);
                int bodyBytes = body.getBytes(StandardCharsets.UTF_8).length;
                if (totalBytes + bodyBytes > limit) {
                    sb.append("\n… 日志超过 ").append(limit / 1024 / 1024).append(" MB，其余部分已省略\n");
                    break;
                }
                sb.append(body);
                totalBytes += bodyBytes;
            }
        } catch (Throwable ignored) {
        }
        return sb.toString();
    }

    private static List<Path> allLogFiles() {
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(Resources.logDir())) {
            for (Path p : ds) {
                String n = p.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
                // Exported reports already embed the full log; reading them back would nest dumps
                if (n.startsWith("tcraft-")) continue;
                if (Files.isRegularFile(p) && (n.endsWith(".log") || n.endsWith(".txt"))) files.add(p);
            }
        } catch (Throwable ignored) {
        }
        files.sort(Comparator.comparingLong(p -> {
            try {
                return Files.getLastModifiedTime(p).toMillis();
            } catch (Throwable t) {
                return 0L;
            }
        }));
        return files;
    }

    private static void flushWriters() {
        try {
            if (mainWriter != null) mainWriter.flush();
        } catch (Throwable ignored) {
        }
        try {
            if (errWriter != null) errWriter.flush();
        } catch (Throwable ignored) {
        }
    }

    private static void flushAndClose() {
        stopping = true;
        synchronized (LOCK) {
            writePending();
            flushWriters();
            closeMain();
            closeError();
        }
    }

    private static void closeMain() {
        try {
            if (mainWriter != null) mainWriter.close();
        } catch (Throwable ignored) {
        }
        mainWriter = null;
    }

    private static void closeError() {
        try {
            if (errWriter != null) errWriter.close();
        } catch (Throwable ignored) {
        }
        errWriter = null;
    }
}
