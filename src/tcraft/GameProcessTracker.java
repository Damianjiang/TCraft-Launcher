package tcraft;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

// Finds the Minecraft java process left running when the launcher was closed.
// ProcessHandle is a JDK 9+ API, so this behaves the same on Windows, Linux and macOS.
final class GameProcessTracker {

    static final String TAG_PREFIX = "-Dtcl.game.id=";

    private static final String LEGACY_ANCHOR = "-Dminecraft.launcher.version=";
    private static final String TAG = norm(TAG_PREFIX);
    private static final String ANCHOR = norm(LEGACY_ANCHOR);
    // Windows JDK 17 returns an empty commandLine (JDK-8263139), so the pid file
    // also stores the launch time as a second, platform-independent proof.
    private static final long START_TOLERANCE_MS = 60_000;

    private GameProcessTracker() {
    }

    // One JVM property per launch; enough to recognize our process without guessing.
    static String newTag() {
        return TAG_PREFIX + UUID.randomUUID();
    }

    private static Path pidFile(Path run) {
        return run.resolve("TCL").resolve(".game-pid");
    }

    static void remember(Path run, long pid) {
        try {
            Path p = pidFile(run);
            Files.createDirectories(p.getParent());
            Files.writeString(p, pid + "\t" + System.currentTimeMillis(), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    static void forget(Path run) {
        try {
            Files.deleteIfExists(pidFile(run));
        } catch (Exception ignored) {
        }
    }

    private static final class Record {
        final long pid;
        final long start;

        Record(long pid, long start) {
            this.pid = pid;
            this.start = start;
        }
    }

    // Prefer the recorded pid; fall back to one read-only process scan.
    static ProcessHandle detect(Path run, Path game) {
        String dir = norm(game.toAbsolutePath().normalize().toString());
        Record rec = readRecord(run);
        if (rec != null && rec.pid > 0) {
            try {
                Optional<ProcessHandle> known = ProcessHandle.of(rec.pid);
                if (known.isPresent() && startMatches(known.get(), rec.start)) return known.get();
            } catch (Throwable ignored) {
            }
        }
        long self = ProcessHandle.current().pid();
        long start = rec == null ? -1 : rec.start;
        try (Stream<ProcessHandle> all = ProcessHandle.allProcesses()) {
            return all.filter(GameProcessTracker::isJava)
                    .filter(h -> h.pid() != self)
                    .filter(h -> scanMatches(h, start, dir, rec != null))
                    .min(Comparator.comparingLong(ProcessHandle::pid))
                    .orElse(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    // The pid file is written by us, so a matching start time is enough there.
    // Pids can be reused; a mismatched time is a hard reject.
    private static boolean startMatches(ProcessHandle h, long start) {
        if (h == null || !h.isAlive() || !isJava(h)) return false;
        if (start <= 0) return commandLineMatches(h, null);
        try {
            Optional<java.time.Instant> at = h.info().startInstant();
            if (at.isPresent()) {
                return Math.abs(at.get().toEpochMilli() - start) <= START_TOLERANCE_MS;
            }
        } catch (Throwable ignored) {
        }
        return commandLineMatches(h, null);
    }

    // On a full scan, trust only a readable command line with our tag and game dir.
    // Windows returns no command line (JDK-8263139), so there the recorded launch
    // time is used, and only when we have our own pid file to back it up.
    private static boolean scanMatches(ProcessHandle h, long start, String gameDir, boolean haveRecord) {
        try {
            Optional<String> line = h.info().commandLine();
            if (line.isPresent()) return commandLineMatches(h, gameDir);
        } catch (Throwable ignored) {
            return false;
        }
        return haveRecord && start > 0 && startMatches(h, start);
    }

    private static boolean commandLineMatches(ProcessHandle h, String gameDir) {
        try {
            Optional<String> line = h.info().commandLine();
            if (line.isEmpty()) return false;
            String s = norm(line.get());
            return (s.contains(TAG) || s.contains(ANCHOR))
                    && (gameDir == null || gameDir.isEmpty() || s.contains(gameDir));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isJava(ProcessHandle h) {
        try {
            Optional<String> c = h.info().command();
            if (c.isEmpty()) return false;
            String path = norm(c.get());
            int i = path.lastIndexOf('/');
            String name = i < 0 ? path : path.substring(i + 1);
            return name.startsWith("java");
        } catch (Throwable t) {
            return false;
        }
    }

    private static Record readRecord(Path run) {
        try {
            String text = Files.readString(pidFile(run), StandardCharsets.UTF_8).trim();
            if (text.isEmpty() || text.length() > 64) return null;
            String[] parts = text.split("\\s+");
            long pid = Long.parseLong(parts[0]);
            long start = parts.length > 1 ? Long.parseLong(parts[1]) : -1;
            return pid > 0 ? new Record(pid, start) : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String norm(String s) {
        return s.replace('\\', '/').toLowerCase(Locale.ROOT);
    }
}
