package tcraft;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

// Single-instance backup and restore; caches, logs and credentials stay out of archives.
// Restore overwrites archived files only, so an archive without servers.dat keeps the current server list.
public final class InstanceBackup {

    public static final String MARKER = "tcl-instance-backup.json";
    private static final String MARKER_TYPE = "tcl-instance-backup";
    private static final int MAX_ENTRIES = 300_000;
    private static final long MAX_TOTAL = 8L * 1024 * 1024 * 1024;
    private static final long MAX_FILE = 4L * 1024 * 1024 * 1024;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private InstanceBackup() {
    }

    public interface Progress {
        void accept(int done, int total, String label);
    }

    public static final class WriteResult {
        public final int files;
        public final boolean servers;

        public WriteResult(int files, boolean servers) {
            this.files = files;
            this.servers = servers;
        }
    }

    public static final class Inspect {
        public final boolean valid;
        public final boolean marker;
        public final int files;
        public final long bytes;
        public final boolean servers;
        public final String instance;
        public final String version;
        public final String time;

        public Inspect(boolean valid, boolean marker, int files, long bytes, boolean servers,
                       String instance, String version, String time) {
            this.valid = valid;
            this.marker = marker;
            this.files = files;
            this.bytes = bytes;
            this.servers = servers;
            this.instance = instance;
            this.version = version;
            this.time = time;
        }
    }

    public static final class RestoreResult {
        public final int files;
        public final boolean servers;

        public RestoreResult(int files, boolean servers) {
            this.files = files;
            this.servers = servers;
        }
    }

    // Excludes caches, logs, backup artifacts, temp files and token files.
    public static boolean skipRel(String rel) {
        if (rel == null || rel.isEmpty()) return true;
        String lower = rel.replace('\\', '/').toLowerCase(Locale.ROOT);
        while (lower.startsWith("/")) lower = lower.substring(1);
        String first = lower.contains("/") ? lower.substring(0, lower.indexOf('/')) : lower;
        if (first.equals("backups") || first.equals("cache") || first.equals("logs")
                || first.equals("crash-reports")) return true;
        if (lower.equals("tcl/backups") || lower.startsWith("tcl/backups/")) return true;
        if (lower.equals(".tcl/config.properties")) return true;
        // The archive marker owns this name; skipping it avoids duplicate entries on restore.
        if (lower.equals(MARKER.toLowerCase(Locale.ROOT))) return true;
        return lower.endsWith(".part") || lower.endsWith(".tmp")
                || lower.endsWith(".import.tmp") || lower.endsWith(".old") || lower.endsWith(".bak");
    }

    public static List<Path> collect(Path game, Path target, Path part) throws IOException {
        Path root = game.toAbsolutePath().normalize();
        Path absTarget = target == null ? null : target.toAbsolutePath().normalize();
        Path absPart = part == null ? null : part.toAbsolutePath().normalize();
        List<Path> out = new ArrayList<>();
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                if (dir.equals(root)) return FileVisitResult.CONTINUE;
                String rel = root.relativize(dir).toString().replace('\\', '/');
                return skipRel(rel) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (!attrs.isRegularFile() || Files.isSymbolicLink(file)) return FileVisitResult.CONTINUE;
                Path abs = file.toAbsolutePath().normalize();
                if (abs.equals(absTarget) || abs.equals(absPart)) return FileVisitResult.CONTINUE;
                String rel = root.relativize(file).toString().replace('\\', '/');
                if (!skipRel(rel)) out.add(file);
                return FileVisitResult.CONTINUE;
            }
        });
        if (out.size() > MAX_ENTRIES) throw new IOException(Lang.t("备份条目过多"));
        // An on-disk server list must be included; missing it fails the backup instead of reporting success.
        if (Files.isRegularFile(root.resolve("servers.dat"), java.nio.file.LinkOption.NOFOLLOW_LINKS)
                && !containsServers(out, root)) {
            throw new IOException(Lang.t("服务器列表未被备份，已中止"));
        }
        return out;
    }

    private static boolean containsServers(List<Path> files, Path root) {
        for (Path p : files) {
            if (root.relativize(p).toString().replace('\\', '/').equalsIgnoreCase("servers.dat")) return true;
        }
        return false;
    }

    public static String markerText(String instanceName, String version, int files, boolean servers) {
        return "{\"type\":\"" + MARKER_TYPE + "\","
                + "\"instance\":\"" + esc(instanceName == null ? "" : instanceName) + "\","
                + "\"version\":\"" + esc(version == null ? "" : version) + "\","
                + "\"time\":\"" + LocalDateTime.now().format(STAMP) + "\","
                + "\"files\":" + files + ","
                + "\"servers\":" + servers + "}";
    }

    private static String esc(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' || c == '"') sb.append('\\').append(c);
            else if (c == '\n') sb.append("\\n");
            else if (c == '\r') sb.append("\\r");
            else if (c == '\t') sb.append("\\t");
            else if (c < 0x20) sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
            else sb.append(c);
        }
        return sb.toString();
    }

    // End only at an unescaped quote; undo esc() escaping since instance names may contain quotes or backslashes.
    private static String markerField(String text, String key) {
        String needle = "\"" + key + "\":\"";
        int i = text.indexOf(needle);
        if (i < 0) return "";
        StringBuilder sb = new StringBuilder();
        for (int p = i + needle.length(); p < text.length(); p++) {
            char c = text.charAt(p);
            if (c == '"') break;
            if (c != '\\' || p + 1 >= text.length()) {
                sb.append(c);
                continue;
            }
            char n = text.charAt(++p);
            if (n == 'n') sb.append('\n');
            else if (n == 'r') sb.append('\r');
            else if (n == 't') sb.append('\t');
            else if (n == 'u' && p + 4 < text.length()) {
                try {
                    sb.append((char) Integer.parseInt(text.substring(p + 1, p + 5), 16));
                    p += 4;
                } catch (NumberFormatException ignored) {
                    sb.append(n);
                }
            } else sb.append(n);
        }
        return sb.toString();
    }

    private static void putText(ZipOutputStream zos, String name, String text) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(text.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    // Write the marker first, then all instance files.
    // Cap by actual written bytes (Files.copy does not limit reads) and abort on any failure,
    // so a reported success never hides a truncated archive.
    public static WriteResult writeEntries(ZipOutputStream zip, Path game, List<Path> files,
                                           String instanceName, String version,
                                           Progress progress, BooleanSupplier canceled) throws IOException {
        Path root = game.toAbsolutePath().normalize();
        boolean expectServers = containsServers(files, root);
        putText(zip, MARKER, markerText(instanceName, version, files.size(), expectServers));
        int done = 0;
        boolean serversWritten = false;
        long totalBytes = 0;
        int count = files.size();
        byte[] buf = new byte[64 * 1024];
        if (progress != null) progress.accept(0, count, "");
        for (Path file : files) {
            if (canceled != null && canceled.getAsBoolean()) throw new IOException(Lang.t("已取消"));
            String rel = root.relativize(file).toString().replace('\\', '/');
            try {
                long size = Files.size(file);
                if (size > MAX_FILE) throw new IOException(Lang.t("单个文件过大：") + rel);
                if (totalBytes > MAX_TOTAL - size) throw new IOException(Lang.t("备份体积过大"));
                ZipEntry entry = new ZipEntry(rel);
                entry.setTime(Files.getLastModifiedTime(file).toMillis());
                zip.putNextEntry(entry);
                try (InputStream in = Files.newInputStream(file)) {
                    totalBytes += Io.copy(in, zip, MAX_TOTAL - totalBytes, buf);
                } catch (IOException e) {
                    try { zip.closeEntry(); } catch (Exception ignored) { }
                    throw e;
                }
                zip.closeEntry();
                done++;
                if (rel.equalsIgnoreCase("servers.dat")) serversWritten = true;
            } catch (Exception e) {
                Data.get().log("备份失败文件：" + rel + " " + Log.describe(e));
                // Restore the stream to no-current-entry when putNextEntry throws, then let the caller delete the partial file.
                try { zip.closeEntry(); } catch (Exception ignored) { }
                throw new IOException(Lang.t("备份失败，文件无法完整写入：") + rel
                        + (e.getMessage() == null ? "" : "（" + e.getMessage() + "）"), e);
            }
            if (progress != null && (done == 1 || done % 25 == 0 || done == count)) {
                progress.accept(done, count, rel);
            }
        }
        if (expectServers && !serversWritten) {
            throw new IOException(Lang.t("服务器列表未被备份，已中止"));
        }
        return new WriteResult(done, serversWritten);
    }

    // Quick validity check for managed archives that carry metadata sidecars.
    static boolean readable(Path zip) {
        try (ZipFile zf = new ZipFile(zip.toFile())) {
            ZipEntry marker = zf.getEntry(MARKER);
            if (marker == null || marker.isDirectory()) return false;
            byte[] buf = new byte[1024];
            int total = 0;
            try (InputStream in = zf.getInputStream(marker)) {
                int n;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > 64 * 1024) return false;
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // Marker is optional for old whitelist backups; server list presence follows actual entries.
    public static Inspect inspect(Path zip) throws IOException {
        try (ZipFile zf = new ZipFile(zip.toFile())) {
            boolean marker = false;
            boolean servers = false;
            boolean looks = false;
            String instance = "";
            String version = "";
            String time = "";
            int files = 0;
            long bytes = 0;
            int entries = 0;
            for (Enumeration<? extends ZipEntry> it = zf.entries(); it.hasMoreElements(); ) {
                ZipEntry e = it.nextElement();
                if (++entries > MAX_ENTRIES) throw new IOException(Lang.t("备份条目过多"));
                String name = e.getName().replace('\\', '/');
                if (name.equals(MARKER)) {
                    marker = true;
                    if (e.getSize() >= 0 && e.getSize() <= 64 * 1024) {
                        try (InputStream in = zf.getInputStream(e)) {
                            String text = new String(Io.read(in, 64 * 1024), StandardCharsets.UTF_8);
                            instance = markerField(text, "instance");
                            version = markerField(text, "version");
                            time = markerField(text, "time");
                        }
                    }
                    continue;
                }
                if (e.isDirectory()) continue;
                files++;
                bytes += Math.max(0, e.getSize());
                if (bytes > MAX_TOTAL) throw new IOException(Lang.t("备份体积过大"));
                String lower = name.toLowerCase(Locale.ROOT);
                if (lower.equals("servers.dat")) servers = true;
                if (looksLikeInstance(lower)) looks = true;
            }
            return new Inspect(marker || looks, marker, files, bytes, servers, instance, version, time);
        }
    }

    private static final boolean WINDOWS = java.io.File.separatorChar == '\\';

    private static boolean badPath(String name) {
        if (name.contains("\0") || (WINDOWS && name.contains(":"))) return true;
        for (String seg : name.split("/")) {
            if (seg.equals("..") || seg.equals(".")) return true;
        }
        return false;
    }

    private static boolean looksLikeInstance(String lower) {
        return lower.equals("servers.dat") || lower.equals("options.txt")
                || lower.equals("optionsof.txt") || lower.equals("optionsshaders.txt")
                || lower.equals("usercache.json") || lower.equals("launcher_profiles.json")
                || lower.startsWith("mods/") || lower.startsWith("config/")
                || lower.startsWith("saves/") || lower.startsWith("resourcepacks/")
                || lower.startsWith("shaderpacks/") || lower.startsWith("screenshots/");
    }

    // Restore overwrites same-named files only; no other instance file is deleted.
    // An old backup without servers.dat therefore keeps the current server list.
    public static RestoreResult restore(Path zip, Path game, Progress progress, BooleanSupplier canceled)
            throws IOException {
        Path root = game.toAbsolutePath().normalize();
        Files.createDirectories(root);
        int written = 0;
        boolean servers = false;
        long totalBytes = 0;
        int entries = 0;
        byte[] buf = new byte[64 * 1024];
        try (ZipFile zf = new ZipFile(zip.toFile())) {
            // ZipFile.size() counts directory entries and the marker; used only as a progress denominator.
            int total = zf.size();
            if (progress != null) progress.accept(0, total, "");
            for (Enumeration<? extends ZipEntry> it = zf.entries(); it.hasMoreElements(); ) {
                ZipEntry e = it.nextElement();
                if (canceled != null && canceled.getAsBoolean()) throw new IOException(Lang.t("已取消"));
                if (++entries > MAX_ENTRIES) throw new IOException(Lang.t("备份条目过多"));
                String name = e.getName().replace('\\', '/');
                if (name.equals(MARKER)) continue;
                if (name.isEmpty() || name.startsWith("/") || badPath(name)) {
                    throw new IOException(Lang.t("备份中包含非法路径：") + name);
                }
                if (e.isDirectory()) {
                    Path dir = root.resolve(name).normalize();
                    if (!dir.startsWith(root)) throw new IOException(Lang.t("备份中包含非法路径：") + name);
                    Files.createDirectories(dir);
                    continue;
                }
                Path out = root.resolve(name).normalize();
                if (!out.startsWith(root)) throw new IOException(Lang.t("备份中包含非法路径：") + name);
                long declared = e.getSize();
                if (declared > MAX_FILE) throw new IOException(Lang.t("单个文件过大：") + name);
                Files.createDirectories(out.getParent());
                // Unique temp file then atomic replace; ZipEntry.getSize() is only declared,
                // so cap by actual written bytes (zip bomb) and never leave a half-written target on failure.
                Path tmp = Files.createTempFile(out.getParent(), "tcl-restore-", ".part");
                try (InputStream in = zf.getInputStream(e);
                     java.io.OutputStream os = Files.newOutputStream(tmp)) {
                    long n = Io.copy(in, os, MAX_TOTAL - totalBytes, buf);
                    totalBytes += n;
                    if (totalBytes > MAX_TOTAL) throw new IOException(Lang.t("备份解压后体积过大"));
                } catch (Exception ex) {
                    Files.deleteIfExists(tmp);
                    throw ex;
                }
                try {
                    Io.moveAtomic(tmp, out);
                } finally {
                    Files.deleteIfExists(tmp);
                }
                written++;
                if (name.equalsIgnoreCase("servers.dat")) servers = true;
                if (progress != null && (written == 1 || written % 25 == 0)) {
                    progress.accept(written, total, name);
                }
            }
        }
        return new RestoreResult(written, servers);
    }

    public static String stamp() {
        return LocalDateTime.now().format(STAMP);
    }
}
