package tcraft;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

// Self-update detects the shell header and relaunches; the cross-platform jar gets a header by suffix.
public final class SelfUpdate {

    private static final String WIN_STUB = "res/launcher/win.exe";
    private static final String SH_HEADER = "res/launcher/linux.sh";

    // Restore only the version in the filename.
    private static final Pattern VERSIONED = Pattern.compile(
            "^(TCraftLauncher-)(\\d+(?:\\.\\d+)*)(-win\\.exe|\\.exe|\\.bat|\\.cmd|\\.jar|\\.sh"
                    + "|-linux\\.sh)$",
            Pattern.CASE_INSENSITIVE);

    // actual file that received new build; Boot relaunches it if spawn fails
    static volatile Path installed;

    private SelfUpdate() {
    }

    // Where the updater process lives.
    private static Path currentLocation() throws IOException {
        try {
            return Paths.get(SelfUpdate.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                    .toAbsolutePath();
        } catch (Exception e) {
            throw new IOException("定位自身 jar 失败", e);
        }
    }

    // Body to replace; null means locating it failed.
    public static Path target() {
        try {
            Path self = currentLocation();
            return Files.isRegularFile(self) ? self : null;
        } catch (Exception e) {
            return null;
        }
    }

    // Boot --apply-to copies the jar with the target shell suffix, renames it and starts via java -jar.
    public static void applyUpdate(Path oldFile) throws IOException {
        Path self = currentLocation();
        if (!Files.isRegularFile(self)) throw new IOException("定位自身 jar 失败");
        copyWithHeader(self, oldFile);

        Path target = oldFile;
        Optional<Path> renamed = tryRename(oldFile);
        if (renamed.isPresent()) {
            try {
                // The single-file old process exits slowly; wait for handle release before rename.
                moveWhenFree(oldFile, renamed.get());
                target = renamed.get();
            } catch (IOException e) {
                // Keep the original name when the target name exists.
                Log.info("更新后改名失败 " + Log.describe(e));
            }
        }
        // Only show upgrade done after both copy and rename succeed.
        installed = target;
        UpgradeState.applied();
        startJavaAfterUpdate(target);
    }

    // The body path changed; do not pass the old -Dtcraft.exe to the new process.
    private static void startJavaAfterUpdate(Path file) throws IOException {
        startAny(file);
    }

    // Pick launch by suffix: run exe, hand sh/command to /bin/sh, treat the rest as jar.
    static void startAny(Path file, String... appArgs) throws IOException {
        String name = file.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        if (name.endsWith(".exe")) {
            java.util.List<String> cmd = new java.util.ArrayList<>();
            cmd.add(file.toAbsolutePath().toString());
            for (String arg : appArgs) cmd.add(arg);
            spawn(cmd);
            return;
        }
        if (name.endsWith(".bat") || name.endsWith(".cmd")) {
            if (!Shell.windows()) {
                startJava(file, appArgs);
                return;
            }
            java.util.List<String> cmd = new java.util.ArrayList<>();
            cmd.add("cmd.exe");
            cmd.add("/c");
            cmd.add(file.toAbsolutePath().toString());
            for (String arg : appArgs) cmd.add(arg);
            spawn(cmd);
            return;
        }
        if (name.endsWith(".sh") || name.endsWith(".command")) {
            java.util.List<String> cmd = new java.util.ArrayList<>();
            cmd.add("/bin/sh");
            cmd.add(file.toAbsolutePath().toString());
            for (String arg : appArgs) cmd.add(arg);
            spawn(cmd);
            return;
        }
        startJava(file, appArgs);
    }

    private static Optional<String> suffix(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        if (dot < 0) return Optional.empty();
        return Optional.of(name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT));
    }

    private static Optional<String> headerLocation(String suffix) {
        return switch (suffix) {
            case "exe" -> Optional.of(WIN_STUB);
            case "sh" -> Optional.of(SH_HEADER);
            default -> Optional.empty();
        };
    }

    private static Optional<byte[]> readHeader(ZipFile zip, String suffix) throws IOException {
        Optional<String> location = headerLocation(suffix);
        if (location.isEmpty()) return Optional.empty();
        ZipEntry entry = zip.getEntry(location.get());
        if (entry == null || entry.isDirectory()) return Optional.empty();
        try (InputStream in = zip.getInputStream(entry)) {
            return Optional.of(Io.read(in, 8L * 1024 * 1024));
        }
    }

    // Header length comes only from known shell bytes.
    private static int detectHeaderLength(ZipFile zip, FileChannel channel) throws IOException {
        long size = channel.size();
        int limit = (int) Math.min(size, 8L * 1024 * 1024);
        ByteBuffer buf = ByteBuffer.allocate(limit);
        int read = 0;
        while (read < limit) {
            int n = channel.read(buf, read);
            if (n < 0) break;
            read += n;
        }
        buf.flip();
        for (String suffix : new String[]{"exe", "sh", "command"}) {
            Optional<byte[]> header = readHeader(zip, suffix);
            if (header.isEmpty()) continue;
            buf.rewind();
            boolean match = true;
            for (byte b : header.get()) {
                if (!buf.hasRemaining() || b != buf.get()) {
                    match = false;
                    break;
                }
            }
            if (match) return header.get().length;
        }
        return 0;
    }

    // temp copy + swap; interrupted copy must not leave a truncated launcher
    static void copyWithHeader(Path from, Path to) throws IOException {
        Path tmp = to.resolveSibling(to.getFileName() + ".tcl-new");
        try {
            writeWithHeader(from, tmp, to);
            replaceWithRetry(tmp, to);
        } finally {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
            }
        }
    }

    private static void writeWithHeader(Path from, Path outFile, Path target) throws IOException {
        try (FileChannel in = FileChannel.open(from, StandardOpenOption.READ);
             ZipFile zip = new ZipFile(from.toFile())) {
            Optional<String> suffix = suffix(target);
            byte[] header = new byte[0];
            if (suffix.isPresent() && headerLocation(suffix.get()).isPresent()) {
                Optional<byte[]> found = readHeader(zip, suffix.get());
                // A missing header must not truncate the body; error out.
                if (found.isEmpty()) {
                    throw new IOException("更新包缺少 " + headerLocation(suffix.get()).orElse(""));
                }
                header = found.get();
            }
            try (FileChannel out = FileChannel.open(outFile, StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING,
                    java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                if (header.length > 0) {
                    ByteBuffer hb = ByteBuffer.wrap(header);
                    while (hb.hasRemaining()) out.write(hb);
                }
                // transferTo can return early on some filesystems; never assume one call writes everything.
                long pos = detectHeaderLength(zip, in);
                in.position(pos);
                ByteBuffer buf = ByteBuffer.allocate(64 * 1024);
                while (in.read(buf) >= 0) {
                    buf.flip();
                    while (buf.hasRemaining()) out.write(buf);
                    buf.clear();
                }
            }
            // keep the shell script executable after an update on unix hosts
            if ("sh".equals(suffix.orElse(""))
                    && !System.getProperty("os.name", "")
                    .toLowerCase(java.util.Locale.ROOT).contains("windows")) {
                outFile.toFile().setExecutable(true);
            }
        }
    }

    // windows locks the running image; retry until the old process exits
    private static void replaceWithRetry(Path from, Path to) throws IOException {
        IOException last = null;
        for (int attempt = 0; attempt < 40; attempt++) {
            try {
                Io.moveAtomic(from, to);
                return;
            } catch (IOException e) {
                last = e;
                try {
                    Thread.sleep(150);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw last;
                }
            }
        }
        throw last;
    }

    private static Optional<Path> tryRename(Path file) {
        Matcher m = VERSIONED.matcher(file.getFileName().toString());
        if (!m.find()) return Optional.empty();
        String next = m.group(1) + Build.VERSION + m.group(3);
        if (next.equals(file.getFileName().toString())) return Optional.empty();
        return Optional.of(file.resolveSibling(next));
    }

    private static void moveWhenFree(Path from, Path to) throws IOException {
        IOException last = null;
        for (int attempt = 0; attempt < 30; attempt++) {
            try {
                Files.move(from, to);
                return;
            } catch (IOException e) {
                last = e;
                try {
                    Thread.sleep(100);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw last;
                }
            }
        }
        throw last;
    }

    // Copy -D/-X flags, then java -jar the target.
    static void startJava(Path file, String... appArgs) throws IOException {
        spawn(buildCommand(file, appArgs));
    }

    // Cross-platform restart: shells find their embedded jar; only a plain jar uses java -jar.
    static void restartSelf() throws IOException {
        Path self = launchTarget();
        String name = self.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        java.util.List<String> cmd = new java.util.ArrayList<>();
        if (name.endsWith(".exe")) {
            // Windows single-file: run the shell; the import marker hands over args.
            cmd.add(self.toAbsolutePath().toString());
        } else if (name.endsWith(".bat") || name.endsWith(".cmd")) {
            if (!Shell.windows()) return;
            cmd.add("cmd.exe");
            cmd.add("/c");
            cmd.add(self.toAbsolutePath().toString());
        } else if (name.endsWith(".sh") || name.endsWith(".command")) {
            // run the script header through sh so it works without the executable bit
            cmd.add("/bin/sh");
            cmd.add(self.toAbsolutePath().toString());
        } else {
            spawn(buildCommand(self));
            return;
        }
        spawn(cmd);
    }

    // Prefer the current shell path, fall back to the jar body.
    private static Path launchTarget() throws IOException {
        String self = System.getProperty("tcraft.exe", "");
        if (!self.isEmpty()) {
            Path path = Paths.get(self);
            if (Files.isRegularFile(path)) return path;
        }
        Path target = target();
        if (target != null) return target;
        throw new IOException("无法定位启动器本体");
    }

    // Keep the checked-exception signature: callers catch IOException/InterruptedException.
    // Removing it makes those catches unreachable; suppress only the ecj unusedThrown style warning.
    @SuppressWarnings("unused")
    static java.util.List<String> buildCommand(Path file, String... appArgs) throws IOException {
        java.util.List<String> cmd = new java.util.ArrayList<>();
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        String exe = os.contains("windows") ? "javaw.exe" : "java";
        cmd.add(Paths.get(System.getProperty("java.home"), "bin", exe).toString());
        try {
            for (String arg : java.lang.management.ManagementFactory.getRuntimeMXBean().getInputArguments()) {
                if ((arg.startsWith("-D") || arg.startsWith("-X"))
                        && !arg.startsWith("-Dtcl.webpRetry=")) cmd.add(arg);
            }
        } catch (Throwable ignored) {
            // Fall back to own properties when ManagementFactory is unavailable.
            for (java.util.Map.Entry<Object, Object> entry : System.getProperties().entrySet()) {
                if (entry.getKey() instanceof String key && key.startsWith("tcraft.")) {
                    cmd.add("-D" + key + "=" + entry.getValue());
                }
            }
        }
        cmd.add("-jar");
        cmd.add(file.toAbsolutePath().toString());
        for (String arg : appArgs) cmd.add(arg);
        return cmd;
    }

    static Process spawn(java.util.List<String> cmd) throws IOException {
        // Use the current working dir, not the target file parent.
        return new ProcessBuilder(cmd)
                .directory(Paths.get("").toAbsolutePath().toFile())
                .inheritIO()
                .start();
    }
}
