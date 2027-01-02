package tcraft;

import tcraft.api.LauncherEvents;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipOutputStream;

// Managed per-instance backups stored in <instance dir>/tcl/backups/managed.
// Metadata sidecars hold editable names and remarks without rewriting archives.
public final class InstanceBackups {

    private static final String META_TYPE = "tcl-instance-backup-meta";
    private static final DateTimeFormatter ID_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final int MAX_REMARK = 500;

    public interface UiProgress {
        void update(String stage, double progress, int done, int total);
    }

    public static final class Item {
        public Path zip;
        public Path meta;
        public Path base;
        public Path target;
        public String name = "";
        public String remark = "";
        public String instance = "";
        public String version = "";
        public long createdAt;
        public long size;
        public int files;
        public boolean servers;
        public boolean valid = true;

        public String key() {
            return zip == null ? "" : zip.toAbsolutePath().normalize().toString();
        }
    }

    public static final class RestoreOutcome {
        public final InstanceBackup.RestoreResult result;
        public final boolean serversOk;
        public final boolean hadRollback;
        public final int serverCount;

        public RestoreOutcome(InstanceBackup.RestoreResult result, boolean serversOk, boolean hadRollback,
                              int serverCount) {
            this.result = result;
            this.serversOk = serversOk;
            this.hadRollback = hadRollback;
            this.serverCount = serverCount;
        }
    }

    private InstanceBackups() {
    }

    public static Path managedDir(Path runDir) {
        return runDir.toAbsolutePath().normalize().resolve("tcl").resolve("backups").resolve("managed");
    }

    public static Path managedDir(Data.Instance ins) {
        return managedDir(Isolation.run(ins));
    }

    public static String validateInfo(String name, String remark) {
        String n = name == null ? "" : name.trim();
        if (n.isEmpty()) return Lang.t("名称不能为空。");
        if (n.codePointCount(0, n.length()) > 64) return Lang.t("名称不能超过 64 个字符。");
        String r = remark == null ? "" : remark.trim();
        if (r.codePointCount(0, r.length()) > MAX_REMARK) return Lang.tf("备注不能超过 %d 个字符。", MAX_REMARK);
        return "";
    }

    public static List<Item> listForInstance(Data.Instance ins) {
        List<Item> out = new ArrayList<>();
        if (ins == null) return out;
        Path run = Isolation.run(ins).toAbsolutePath().normalize();
        collectManaged(out, run, run);
        sortItems(out);
        return out;
    }

    public static List<Item> scanAll() {
        Data data = Data.get();
        Map<String, Path> bases = new LinkedHashMap<>();
        addBase(bases, data.gameDir);
        for (Data.FolderItem folder : data.folders) addBase(bases, folder.path);
        for (Data.Instance ins : data.instances) {
            try {
                addBase(bases, Isolation.base(ins).toString());
            } catch (Exception ignored) {
            }
        }
        List<Item> out = new ArrayList<>();
        Map<String, Boolean> seen = new LinkedHashMap<>();
        for (Path base : bases.values()) {
            collectManaged(out, base, base, seen);
            collectFlat(out, base, null, base.resolve("TCL").resolve("Backups"), seen);
            collectFlat(out, base, null, base.resolve("tcl").resolve("backups"), seen);
            Path versions = base.resolve("versions");
            if (!Files.isDirectory(versions) || Files.isSymbolicLink(versions)) continue;
            try (var stream = Files.list(versions)) {
                var it = stream.limit(2000).iterator();
                while (it.hasNext()) {
                    Path versionDir = it.next();
                    if (!Files.isDirectory(versionDir) || Files.isSymbolicLink(versionDir)) continue;
                    if (!Files.isDirectory(versionDir.resolve("tcl").resolve("backups"))) continue;
                    collectManaged(out, base, versionDir, seen);
                    collectFlat(out, base, null, versionDir.resolve("tcl").resolve("backups"), seen);
                }
            } catch (Exception ignored) {
            }
        }
        sortItems(out);
        return out;
    }

    private static void addBase(Map<String, Path> bases, String raw) {
        if (raw == null || raw.isBlank()) return;
        try {
            Path p = Paths.get(raw).toAbsolutePath().normalize();
            bases.putIfAbsent(pathKey(p), p);
        } catch (Exception ignored) {
        }
    }

    private static void collectManaged(List<Item> out, Path base, Path runDir) {
        collectManaged(out, base, runDir, null);
    }

    private static void collectManaged(List<Item> out, Path base, Path runDir, Map<String, Boolean> seen) {
        Path dir = managedDir(runDir);
        if (!Files.isDirectory(dir) || Files.isSymbolicLink(dir)) return;
        try (var stream = Files.list(dir)) {
            var it = stream.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip"))
                    .limit(5000).iterator();
            while (it.hasNext()) {
                Path zip = it.next();
                String key = pathKey(zip);
                if (seen != null && seen.put(key, Boolean.TRUE) != null) continue;
                Item item = readItem(zip, base, runDir, true);
                if (item != null) out.add(item);
            }
        } catch (Exception ignored) {
        }
    }

    private static void collectFlat(List<Item> out, Path base, Path target, Path dir, Map<String, Boolean> seen) {
        if (!Files.isDirectory(dir) || Files.isSymbolicLink(dir)) return;
        try (var stream = Files.list(dir)) {
            var it = stream.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip"))
                    .limit(5000).iterator();
            while (it.hasNext()) {
                Path zip = it.next();
                String key = pathKey(zip);
                if (seen.put(key, Boolean.TRUE) != null) continue;
                Item item = readItem(zip, base, target, false);
                if (item != null) out.add(item);
            }
        } catch (Exception ignored) {
        }
    }

    private static String pathKey(Path path) {
        try {
            String s = path.toAbsolutePath().normalize().toString();
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            return os.contains("windows") ? s.toLowerCase(Locale.ROOT) : s;
        } catch (Exception e) {
            return path.toString();
        }
    }

    private static void sortItems(List<Item> items) {
        items.sort(Comparator.comparingLong((Item it) -> it.createdAt).reversed()
                .thenComparing(it -> it.name == null ? "" : it.name, String.CASE_INSENSITIVE_ORDER));
    }

    private static Item readItem(Path zip, Path base, Path fallbackTarget, boolean managed) {
        Item it = new Item();
        it.zip = zip.toAbsolutePath().normalize();
        it.base = base == null ? null : base.toAbsolutePath().normalize();
        it.target = fallbackTarget == null ? null : fallbackTarget.toAbsolutePath().normalize();
        it.meta = metaPath(it.zip);
        String fileStem = stemName(it.zip);
        it.name = fileStem;
        try {
            it.size = Files.size(it.zip);
            it.createdAt = Files.getLastModifiedTime(it.zip).toMillis();
        } catch (Exception e) {
            return null;
        }
        boolean metaOk = readMeta(it);
        if (metaOk && InstanceBackup.readable(it.zip)) {
            if (fallbackTarget != null) it.target = fallbackTarget.toAbsolutePath().normalize();
            if (it.files < 0) it.files = 0;
            if (it.name == null || it.name.isBlank()) it.name = fileStem;
            it.valid = true;
            return it;
        }
        InstanceBackup.Inspect insp;
        try {
            insp = InstanceBackup.inspect(it.zip);
        } catch (Exception e) {
            if (!managed) return null;
            it.valid = false;
            return it;
        }
        if (!insp.valid) {
            if (!managed) return null;
            it.valid = false;
            return it;
        }
        if (fallbackTarget != null) it.target = fallbackTarget.toAbsolutePath().normalize();
        it.files = insp.files;
        it.servers = insp.servers;
        if (it.instance == null || it.instance.isBlank()) {
            it.instance = insp.instance == null ? "" : insp.instance;
        }
        if (it.version == null || it.version.isBlank()) {
            it.version = insp.version == null ? "" : insp.version;
        }
        if (it.createdAt <= 0 && insp.time != null && !insp.time.isEmpty()) {
            long parsed = parseStamp(insp.time);
            if (parsed > 0) it.createdAt = parsed;
        }
        if (it.name == null || it.name.isBlank()) it.name = fileStem;
        it.valid = true;
        return it;
    }

    private static Path metaPath(Path zip) {
        String fileName = zip.getFileName().toString();
        String stem = fileName.toLowerCase(Locale.ROOT).endsWith(".zip")
                ? fileName.substring(0, fileName.length() - 4) : fileName;
        return zip.resolveSibling(stem + ".json");
    }

    private static String stemName(Path zip) {
        String fileName = zip.getFileName().toString();
        return fileName.toLowerCase(Locale.ROOT).endsWith(".zip")
                ? fileName.substring(0, fileName.length() - 4) : fileName;
    }

    private static long parseStamp(String text) {
        try {
            return LocalDateTime.parse(text.trim(), ID_STAMP)
                    .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        } catch (Exception e) {
            return -1;
        }
    }

    private static boolean readMeta(Item it) {
        if (it.meta == null || !Files.isRegularFile(it.meta)) return false;
        try {
            if (Files.size(it.meta) > 256L * 1024) return false;
            Map<String, Object> obj = Json.obj(Json.parse(Files.readString(it.meta, StandardCharsets.UTF_8)));
            if (!META_TYPE.equals(Json.str(obj, "type", ""))) return false;
            String name = Json.str(obj, "name", it.name);
            String remark = Json.str(obj, "remark", "");
            long createdAt = (long) Json.num(obj, "createdAt", it.createdAt);
            int files = (int) Json.num(obj, "files", it.files);
            boolean servers = Json.bool(obj, "servers", it.servers);
            String instance = Json.str(obj, "instance", it.instance);
            String version = Json.str(obj, "version", it.version);
            it.name = name;
            it.remark = remark;
            it.createdAt = createdAt;
            it.files = files;
            it.servers = servers;
            it.instance = instance;
            it.version = version;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void writeMeta(Item it) throws IOException {
        if (it.meta == null) it.meta = metaPath(it.zip);
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"type\": ").append(Json.quote(META_TYPE)).append(",\n");
        sb.append("  \"name\": ").append(Json.quote(it.name == null ? "" : it.name)).append(",\n");
        sb.append("  \"remark\": ").append(Json.quote(it.remark == null ? "" : it.remark)).append(",\n");
        sb.append("  \"createdAt\": ").append(it.createdAt).append(",\n");
        sb.append("  \"instance\": ").append(Json.quote(it.instance == null ? "" : it.instance)).append(",\n");
        sb.append("  \"version\": ").append(Json.quote(it.version == null ? "" : it.version)).append(",\n");
        sb.append("  \"target\": ").append(Json.quote(it.target == null ? "" : it.target.toString())).append(",\n");
        sb.append("  \"files\": ").append(Math.max(0, it.files)).append(",\n");
        sb.append("  \"servers\": ").append(it.servers).append("\n");
        sb.append("}\n");
        Path parent = it.meta.getParent();
        if (parent != null) Files.createDirectories(parent);
        Path tmp = Files.createTempFile(parent, "backup-meta-", ".tmp");
        try {
            Files.writeString(tmp, sb.toString(), StandardCharsets.UTF_8);
            Io.moveAtomic(tmp, it.meta);
        } finally {
            try {
                Files.deleteIfExists(tmp);
            } catch (Exception ignored) {
            }
        }
    }

    private static String uniqueId(Path dir) throws IOException {
        String base = LocalDateTime.now().format(ID_STAMP);
        String id = base;
        int n = 2;
        while (n < 10000) {
            boolean taken = Files.exists(dir.resolve(id + ".zip"), LinkOption.NOFOLLOW_LINKS)
                    || Files.exists(dir.resolve(id + ".json"), LinkOption.NOFOLLOW_LINKS);
            if (!taken) return id;
            id = base + "-" + n++;
        }
        throw new IOException(Lang.t("备份名称重复，请稍后再试。"));
    }

    public static Item create(Data.Instance ins, String name, String remark, Tasks.Task task, UiProgress ui)
            throws IOException {
        if (ins == null) throw new IOException(Lang.t("请先选择实例。"));
        String error = validateInfo(name, remark);
        if (!error.isEmpty()) throw new IOException(error);
        String trimmedName = name.trim();
        String trimmedRemark = remark == null ? "" : remark.trim();
        Path run = Isolation.run(ins).toAbsolutePath().normalize();
        if (!Files.isDirectory(run)) throw new IOException(Lang.t("实例目录不存在：") + run);
        Path dir = managedDir(run);
        Files.createDirectories(dir);
        String id = uniqueId(dir);
        Path target = dir.resolve(id + ".zip");
        Path part = Files.createTempFile(dir, "backup-", ".part");
        boolean done = false;
        try {
            if (task != null && task.canceled) throw new IOException(Lang.t("已取消"));
            if (ui != null) ui.update(Lang.t("正在收集文件"), 0, 0, 0);
            if (task != null) {
                task.progress = 0;
                task.stage = Lang.t("正在收集文件");
            }
            List<Path> files = InstanceBackup.collect(run, target, part);
            if (task != null && task.canceled) throw new IOException(Lang.t("已取消"));
            int total = files.size();
            if (task != null) task.remainingFiles = total;
            InstanceBackup.WriteResult res;
            long[] lastUi = {0};
            try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(
                    Files.newOutputStream(part), 64 * 1024))) {
                zip.setLevel(1);
                res = InstanceBackup.writeEntries(zip, run, files, ins.name,
                        ins.version == null ? "" : ins.version,
                        (doneFiles, all, label) -> {
                            String stage = Lang.tf("正在备份 %d / %d", doneFiles, all);
                            double progress = all <= 0 ? 1 : Math.min(0.99, doneFiles / (double) all);
                            if (task != null) {
                                task.progress = progress;
                                task.stage = stage;
                                task.remainingFiles = Math.max(0, all - doneFiles);
                            }
                            if (ui != null) {
                                long now = System.currentTimeMillis();
                                if (doneFiles >= all || now - lastUi[0] >= 80) {
                                    lastUi[0] = now;
                                    ui.update(stage, progress, doneFiles, all);
                                }
                            }
                        }, () -> task != null && task.canceled);
            }
            Io.moveAtomic(part, target);
            Item item = new Item();
            item.zip = target;
            item.meta = metaPath(target);
            item.base = Isolation.base(ins).toAbsolutePath().normalize();
            item.target = run;
            item.name = trimmedName;
            item.remark = trimmedRemark;
            item.createdAt = System.currentTimeMillis();
            item.size = Files.size(target);
            item.files = res.files;
            item.servers = res.servers;
            item.instance = ins.name == null ? "" : ins.name;
            item.version = ins.version == null ? "" : ins.version;
            item.valid = true;
            writeMeta(item);
            done = true;
            Plugins.emit(LauncherEvents.BACKUP_CREATE,
                    "instance", item.instance == null ? "" : item.instance,
                    "name", item.name == null ? "" : item.name,
                    "id", target.getFileName().toString(),
                    "path", target.toString(),
                    "files", item.files,
                    "servers", item.servers,
                    "remark", item.remark == null ? "" : item.remark);
            return item;
        } finally {
            if (!done) {
                try {
                    Files.deleteIfExists(target);
                } catch (Exception ignored) {
                }
            }
            try {
                Files.deleteIfExists(part);
            } catch (Exception ignored) {
            }
        }
    }

    public static RestoreOutcome restoreItem(Item item, Path game, Tasks.Task task, UiProgress ui) throws IOException {
        if (item == null || item.zip == null || !Files.isRegularFile(item.zip)) {
            throw new IOException(Lang.t("找不到备份文件。"));
        }
        Path root = game.toAbsolutePath().normalize();
        Files.createDirectories(root);
        Path currentServers = root.resolve("servers.dat");
        Path rollback = null;
        if (Files.isRegularFile(currentServers)) {
            try {
                rollback = Files.createTempFile("tcl-servers-", ".dat");
                Files.copy(currentServers, rollback, StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception e) {
                if (rollback != null) {
                    try {
                        Files.deleteIfExists(rollback);
                    } catch (Exception ignored) {
                    }
                }
                if (e instanceof IOException io) throw io;
                throw new IOException(e.getMessage() == null ? e.toString() : e.getMessage(), e);
            }
        }
        try {
            if (ui != null) ui.update(Lang.t("正在解压备份"), 0, 0, 0);
            if (task != null) {
                task.progress = 0;
                task.stage = Lang.t("正在解压备份");
            }
            long[] lastUi = {0};
            InstanceBackup.RestoreResult res = InstanceBackup.restore(item.zip, root,
                    (done, total, label) -> {
                        String stage = Lang.tf("正在还原 %d / %d", done, total);
                        double progress = total <= 0 ? 1 : Math.min(1, done / (double) total);
                        if (task != null) {
                            task.progress = progress;
                            task.stage = stage;
                        }
                        if (ui != null) {
                            long now = System.currentTimeMillis();
                            if (total <= 0 || done >= total || now - lastUi[0] >= 80) {
                                lastUi[0] = now;
                                ui.update(stage, progress, done, total);
                            }
                        }
                    }, () -> task != null && task.canceled);
            if (ui != null) {
                ui.update(Lang.tf("正在还原 %d / %d", res.files, res.files), 1, res.files, res.files);
            }
            boolean serversOk = true;
            int serverCount = 0;
            if (res.servers) {
                try {
                    serverCount = Servers.listRead(root).size();
                } catch (Exception e) {
                    serversOk = false;
                    if (rollback != null) {
                        Files.copy(rollback, currentServers, StandardCopyOption.REPLACE_EXISTING);
                    } else {
                        Files.deleteIfExists(currentServers);
                    }
                }
            }
            RestoreOutcome outcome = new RestoreOutcome(res, serversOk, rollback != null, serverCount);
            Plugins.emit(LauncherEvents.BACKUP_RESTORE,
                    "instance", item.instance == null ? "" : item.instance,
                    "name", item.name == null ? "" : item.name,
                    "id", item.zip.getFileName().toString(),
                    "files", res.files,
                    "servers", res.servers,
                    "serversOk", serversOk,
                    "serverCount", serverCount);
            return outcome;
        } finally {
            if (rollback != null) {
                try {
                    Files.deleteIfExists(rollback);
                } catch (Exception ignored) {
                }
            }
        }
    }

    public static boolean updateInfo(Item item, String name, String remark) throws IOException {
        if (item == null || item.zip == null || !Files.isRegularFile(item.zip)) {
            throw new IOException(Lang.t("找不到备份文件。"));
        }
        String error = validateInfo(name, remark);
        if (!error.isEmpty()) throw new IOException(error);
        item.name = name.trim();
        item.remark = remark == null ? "" : remark.trim();
        writeMeta(item);
        Plugins.emit(LauncherEvents.BACKUP_UPDATE,
                "instance", item.instance == null ? "" : item.instance,
                "name", item.name,
                "id", item.zip.getFileName().toString(),
                "remark", item.remark == null ? "" : item.remark);
        return true;
    }

    public static boolean deleteItem(Item item) throws IOException {
        if (item == null || item.zip == null) return false;
        Path zip = item.zip.toAbsolutePath().normalize();
        if (!zip.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")) return false;
        boolean existed = Files.exists(zip, LinkOption.NOFOLLOW_LINKS);
        Files.deleteIfExists(zip);
        Path meta = item.meta != null ? item.meta : metaPath(zip);
        Files.deleteIfExists(meta);
        if (existed) {
            Plugins.emit(LauncherEvents.BACKUP_DELETE,
                    "instance", item.instance == null ? "" : item.instance,
                    "name", item.name == null ? "" : item.name,
                    "id", zip.getFileName().toString(),
                    "path", zip.toString());
        }
        return existed;
    }

    public static void deleteManaged(Path runDir) throws IOException {
        if (runDir == null) return;
        Path dir = managedDir(runDir);
        if (Files.exists(dir, LinkOption.NOFOLLOW_LINKS)) Io.deleteTreeOrThrow(dir);
    }

    public static Data.Instance findInstance(Item item) {
        if (item == null) return null;
        Data data = Data.get();
        if (item.target != null) {
            for (Data.Instance ins : data.instances) {
                try {
                    if (Data.samePath(Isolation.run(ins), item.target)) return ins;
                } catch (Exception ignored) {
                }
            }
        }
        for (Data.Instance ins : data.instances) {
            try {
                if (item.base != null && !Data.samePath(Isolation.base(ins), item.base)) continue;
                if (!item.instance.isEmpty() && ins.name != null && ins.name.equals(item.instance)) return ins;
            } catch (Exception ignored) {
            }
        }
        return null;
    }
}
