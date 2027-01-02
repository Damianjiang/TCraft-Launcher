package tcraft;

import tcraft.api.LauncherEvents;

import javafx.application.Platform;

import java.io.BufferedOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipOutputStream;

// In-place game and loader upgrade: install the target version, back up the old folder, migrate content, switch atomically.
public final class InstanceUpgrade {

    private static final String K_PREV_VERSION = "UpgradePrevVersion";
    private static final String K_PREV_LOADER = "UpgradePrevLoader";
    private static final String K_PREV_LOADER_VERSION = "UpgradePrevLoaderVersion";
    private static final String K_PREV_DESC = "UpgradePrevDescription";
    private static final String K_PREV_ICON = "UpgradePrevIcon";
    private static final String K_PREV_TITLE = "UpgradePrevTitle";
    private static final String K_PREV_NAME = "UpgradePrevName";
    private static final String K_NEW_NAME = "UpgradeNewName";
    private static final String K_BACKUP = "UpgradeBackup";
    private static final String K_AT = "UpgradeAt";

    private static final String QUILT = "Quilt";

    private static final long SPACE_MARGIN = 128L * 1024 * 1024;
    private static final Set<String> RUNNING = ConcurrentHashMap.newKeySet();
    private static final Object RUN_LOCK = new Object();

    private InstanceUpgrade() {
    }

    private static final class Job {
        final MainWindow win;
        final Data data = Data.get();
        final Data.Instance instance;
        final String name;
        final Path base;
        final Path versions;
        final boolean isolated;
        final boolean vanilla;
        final String oldVersion;
        final String oldMc;
        final String oldTitle;
        final String oldLoader;
        final String oldLoaderVersion;
        final String oldDescription;
        final String oldIcon;
        final String targetMc;
        final String targetGroup;
        final String loader;
        final String storedLoaderVersion;
        final boolean backup;
        final String key;
        final Tasks.Task task;

        Job(MainWindow win, Data.Instance ins, Path base, boolean isolated, String oldVersion, String oldMc,
            String oldTitle, String oldLoader, String oldLoaderVersion, String oldDescription, String oldIcon,
            String targetMc, String targetGroup, String loader, String storedLoaderVersion,
            boolean backup, String key, Tasks.Task task) {
            this.win = win;
            this.instance = ins;
            this.name = ins.name == null ? "" : ins.name;
            this.base = base;
            this.versions = base.resolve("versions").normalize();
            this.isolated = isolated;
            this.vanilla = Data.Instance.VANILLA.equals(loader);
            this.oldVersion = oldVersion;
            this.oldMc = oldMc == null ? "" : oldMc;
            this.oldTitle = oldTitle;
            this.oldLoader = oldLoader;
            this.oldLoaderVersion = oldLoaderVersion;
            this.oldDescription = oldDescription == null ? "" : oldDescription;
            this.oldIcon = oldIcon == null ? "" : oldIcon;
            this.targetMc = targetMc;
            this.targetGroup = targetGroup;
            this.loader = loader;
            this.storedLoaderVersion = storedLoaderVersion;
            this.backup = backup;
            this.key = key;
            this.task = task;
        }
    }

    static String canonicalLoader(String raw) {
        String text = raw == null ? "" : raw.trim();
        if (text.isEmpty()) return "";
        String lower = text.toLowerCase(Locale.ROOT);
        if (Data.Instance.VANILLA.equals(text) || lower.equals("vanilla")) return Data.Instance.VANILLA;
        if (lower.contains("neoforge") || lower.contains("neo-forge")) return Loaders.NEOFORGE;
        if (lower.contains("cleanroom")) return Loaders.CLEANROOM;
        if (lower.contains("legacyfabric") || lower.contains("legacy-fabric")) return Loaders.LEGACYFABRIC;
        if (lower.contains("fabric")) return Loaders.FABRIC;
        if (lower.contains("quilt")) return QUILT;
        if (lower.contains("forge")) return Loaders.FORGE;
        if (lower.contains("optifine")) return Loaders.OPTIFINE;
        if (lower.contains("liteloader")) return Loaders.LITELOADER;
        if (lower.contains("labymod")) return Loaders.LABYMOD;
        return text;
    }

    static String currentLoader(Data.Instance ins) {
        if (ins == null) return Data.Instance.VANILLA;
        String id = ins.version == null ? "" : ins.version.trim().toLowerCase(Locale.ROOT);
        if (id.startsWith("legacy-fabric-loader-")) return Loaders.LEGACYFABRIC;
        String own = canonicalLoader(ins.loader);
        if (!own.isEmpty() && !Data.Instance.VANILLA.equals(own)) return own;
        String detected = canonicalLoader(InstanceMeta.loader(ins));
        if (!detected.isEmpty()) return detected;
        return Data.Instance.VANILLA;
    }

    public static boolean supports(String loader) {
        String l = canonicalLoader(loader);
        return Data.Instance.VANILLA.equals(l) || Loaders.FORGE.equals(l) || Loaders.NEOFORGE.equals(l)
                || Loaders.FABRIC.equals(l) || Loaders.LEGACYFABRIC.equals(l)
                || Loaders.LITELOADER.equals(l) || Loaders.OPTIFINE.equals(l);
    }

    static String loaderVersionFromId(String id, String loader) {
        if (id == null || id.isEmpty()) return "";
        String s = id.trim();
        if (Loaders.FABRIC.equals(loader) && s.startsWith("fabric-loader-")) {
            String rest = s.substring("fabric-loader-".length());
            int cut = rest.lastIndexOf('-');
            return cut > 0 ? rest.substring(0, cut) : "";
        }
        if (Loaders.LEGACYFABRIC.equals(loader) && s.startsWith("legacy-fabric-loader-")) {
            String rest = s.substring("legacy-fabric-loader-".length());
            int cut = rest.lastIndexOf('-');
            return cut > 0 ? rest.substring(0, cut) : "";
        }
        if (Loaders.FORGE.equals(loader)) {
            int i = s.indexOf("-forge-");
            if (i >= 0) return s.substring(i + "-forge-".length());
        }
        if (Loaders.NEOFORGE.equals(loader) && s.startsWith("neoforge-")) {
            return s.substring("neoforge-".length());
        }
        if (Loaders.LITELOADER.equals(loader)) {
            int i = s.indexOf("-LiteLoader");
            if (i > 0) return s.substring(0, i);
        }
        return "";
    }

    static String currentLoaderVersion(Data.Instance ins, String loader) {
        if (ins == null || Data.Instance.VANILLA.equals(loader) || loader == null || loader.isEmpty()) return "";
        String stored = ins.loaderVersion == null ? "" : ins.loaderVersion.trim();
        if (!stored.isEmpty()) return stored;
        Path dir = InstanceMeta.versionDir(ins);
        Path versions = dir.getParent();
        if (versions == null) return "";
        String id = ins.version == null ? "" : ins.version.trim();
        for (int depth = 0; depth < 12 && !id.isEmpty(); depth++) {
            if (!isSafeId(id)) break;
            String fromId = loaderVersionFromId(id, loader);
            if (!fromId.isEmpty()) return fromId;
            Path json = safeDir(versions, id);
            if (json == null) break;
            json = json.resolve(id + ".json");
            if (!Files.isRegularFile(json)) break;
            try {
                var root = Json.obj(Json.parse(Files.readString(json, StandardCharsets.UTF_8)));
                String parent = Json.str(root, "inheritsFrom", "").trim();
                if (parent.isEmpty() || parent.equals(id)) break;
                id = parent;
            } catch (Exception e) {
                break;
            }
        }
        return "";
    }

    static String display(String mc, String loader, String lv) {
        String m = mc == null ? "" : mc.trim();
        String l = canonicalLoader(loader);
        if (l.isEmpty() || Data.Instance.VANILLA.equals(l)) return m;
        String v = lv == null ? "" : lv.trim();
        if (Loaders.LITELOADER.equals(l) && v.equals(m)) v = "";
        return v.isEmpty() ? m + " · " + l : m + " · " + l + " " + v;
    }

    static String expectedVersionId(String loader, String mc, String lv) {
        String l = canonicalLoader(loader);
        if (Data.Instance.VANILLA.equals(l) || Loaders.OPTIFINE.equals(l)) return mc;
        if (Loaders.FABRIC.equals(l)) return isSafeId(lv) ? "fabric-loader-" + lv + "-" + mc : "";
        if (Loaders.LEGACYFABRIC.equals(l)) return isSafeId(lv) ? "legacy-fabric-loader-" + lv + "-" + mc : "";
        if (Loaders.FORGE.equals(l)) return isSafeId(lv) ? mc + "-forge-" + lv : "";
        if (Loaders.NEOFORGE.equals(l)) return isSafeId(lv) ? "neoforge-" + lv : "";
        if (Loaders.LITELOADER.equals(l)) return mc + "-LiteLoader";
        return "";
    }

    static boolean isRunning(Data.Instance ins) {
        return ins != null && RUNNING.contains(identity(ins));
    }

    public static String prevVersion(Data.Instance ins) {
        return ins == null ? "" : InstanceMeta.read(ins, K_PREV_VERSION);
    }

    public static String prevTitle(Data.Instance ins) {
        return ins == null ? "" : InstanceMeta.read(ins, K_PREV_TITLE);
    }

    public static String backupPath(Data.Instance ins) {
        return ins == null ? "" : InstanceMeta.read(ins, K_BACKUP);
    }

    private static String identity(Data.Instance ins) {
        return Isolation.base(ins).toAbsolutePath().normalize() + "|" + (ins.name == null ? "" : ins.name);
    }

    public static void start(MainWindow win, Data.Instance ins, String targetMc, String targetGroup,
                             String loader, String loaderVersion, boolean backup) {
        Data data = Data.get();
        if (ins == null || !data.instances.contains(ins)) {
            win.toast("实例列表已更新", "请重新选择实例。", 2);
            return;
        }
        if (win.isGameRunning()) {
            win.toast("请先退出游戏", "游戏正在运行，请先关闭游戏再升级。", 2);
            return;
        }
        String canonical = canonicalLoader(loader);
        String mc = targetMc == null ? "" : targetMc.trim();
        if (!supports(canonical) || !isSafeId(mc)) {
            win.toast("安装失败", "当前加载器暂不支持一键升级，仅支持原版、Fabric、LegacyFabric、Forge、NeoForge、LiteLoader 与 OptiFine。", 3);
            return;
        }
        boolean vanilla = Data.Instance.VANILLA.equals(canonical);
        String targetLv = loaderVersion == null ? "" : loaderVersion.trim();
        if (!vanilla && !isSafeId(targetLv)) {
            win.toast("安装失败", Lang.t("加载器版本不合法：") + targetLv, 3);
            return;
        }
        String oldVersion = ins.version == null ? "" : ins.version.trim();
        String oldLoader = currentLoader(ins);
        String oldLv = currentLoaderVersion(ins, oldLoader);
        String oldMc = InstanceMeta.gameVersion(ins);
        if (oldMc == null || oldMc.trim().isEmpty()) oldMc = oldVersion;
        String oldTitle = display(oldMc, oldLoader, oldLv);
        if (mc.equals(oldMc) && canonical.equals(oldLoader) && (vanilla || targetLv.equals(oldLv))) {
            win.toast("已是最新版本", oldTitle, 1);
            return;
        }
        Path base = Isolation.base(ins).toAbsolutePath().normalize();
        Path versions = base.resolve("versions").normalize();
        Path oldDir = safeDir(versions, oldVersion);
        if (oldDir == null || !Files.isDirectory(oldDir)) {
            win.toast("安装失败", Lang.t("版本目录不存在：") + (oldDir == null ? oldVersion : oldDir), 3);
            return;
        }
        boolean isolated = Isolation.on(ins);
        String key = identity(ins);
        if (!RUNNING.add(key)) {
            win.toast("已有更新任务", "请等待当前任务结束", 2);
            return;
        }
        try {
            String storedLv = vanilla ? "" : targetLv;
            String group = targetGroup == null || targetGroup.isEmpty() ? "正式版" : targetGroup;
            Tasks.Task task = new Tasks.Task("升级实例 · " + (ins.name == null ? "" : ins.name));
            task.stage = "准备中";
            task.subs.add(new Tasks.SubTask("获取版本信息"));
            task.subs.add(new Tasks.SubTask("下载客户端"));
            task.subs.add(new Tasks.SubTask("下载依赖库"));
            task.subs.add(new Tasks.SubTask("下载资源索引"));
            task.subs.add(new Tasks.SubTask("下载资源文件"));
            if (!vanilla) task.subs.add(new Tasks.SubTask("安装 " + Lang.t(canonical)));
            task.subs.add(new Tasks.SubTask("备份实例"));
            task.subs.add(new Tasks.SubTask("迁移实例数据"));
            task.subs.add(new Tasks.SubTask("写入版本信息"));
            Tasks.INSTANCE.add(task);
            Job job = new Job(win, ins, base, isolated, oldVersion, oldMc, oldTitle, oldLoader, oldLv,
                    ins.description, ins.icon, mc, group, canonical, storedLv, backup, key, task);
            win.toast("开始升级", oldTitle + " → " + display(mc, canonical, storedLv), 0);
            win.openPage("tasks", true);
            Threads.start("TCL-InstanceUpgrade", () -> run(job));
        } catch (Throwable e) {
            RUNNING.remove(key);
            win.toast("安装失败", e.getMessage() == null ? "未知错误" : e.getMessage(), 3);
        }
    }

    private static void run(Job job) {
        try {
            synchronized (RUN_LOCK) {
                runLocked(job);
            }
        } catch (Throwable e) {
            fail(job, e, null);
        } finally {
            RUNNING.remove(job.key);
        }
    }

    private static void runLocked(Job job) {
        Tasks.Task task = job.task;
        Data data = job.data;
        Set<String> before = null;
        List<Path> created = new ArrayList<>();
        String expectedId = expectedVersionId(job.loader, job.targetMc, job.storedLoaderVersion);
        try {
            Path oldDir = safeDir(job.versions, job.oldVersion);
            if (oldDir == null || !Files.isDirectory(oldDir)) {
                throw new IOException(Lang.t("版本目录不存在：") + job.oldVersion);
            }
            before = listNames(job.versions);
            int postBackup = job.vanilla ? 5 : 6;
            int postMigrate = postBackup + 1;
            int postSwitch = postMigrate + 1;

            // Collect the files to migrate and verify free space before downloading anything
            List<Path> migrationFiles = new ArrayList<>();
            long migrationBytes = 0;
            if (job.isolated) {
                migrationBytes = collectMigration(oldDir, job.oldVersion, migrationFiles);
                long usable = usableSpace(job.versions);
                long need = migrationBytes * (job.backup ? 2 : 1) + SPACE_MARGIN;
                if (usable > 0 && usable < need) {
                    throw new IOException(Lang.tf("磁盘可用空间不足：需要约 %s，当前可用 %s。",
                            human(migrationBytes), human(usable)));
                }
            }

            // Install the target version unless an identical loader version is already present
            boolean reused = targetInstalled(job.versions, expectedId, job.loader);
            String installedId;
            task.progress = 0.01;
            if (reused) {
                installedId = expectedId;
                for (int i = 0; i < postBackup && i < task.subs.size(); i++) task.subs.get(i).state = Tasks.State.DONE;
                task.stage = "安装完成";
            } else {
                Data.McVersion version = new Data.McVersion(job.targetMc, groupType(job.targetGroup), "");
                boolean optiFine = Loaders.OPTIFINE.equals(job.loader);
                String installLoader = optiFine ? Data.Instance.VANILLA : job.loader;
                String installLv = job.vanilla || optiFine ? null : job.storedLoaderVersion;
                installedId = Downloader.install(task, version, installLoader, data, job.win, job.base,
                        installLv, null);
                if (task.canceled) throw new IOException(Lang.t("已取消"));
                if (!isSafeId(installedId)) throw new IOException(Lang.t("生成的版本 ID 不合法：") + installedId);
            }
            task.threads = 0;
            task.remainingFiles = 0;
            task.speed = "";
            task.progress = 0.9;

            // OptiFine has no version JSON of its own; the vanilla folder is prepared and its installer jar is cached
            if (Loaders.OPTIFINE.equals(job.loader)) {
                if (task.subs.size() > 5) task.subs.get(5).state = Tasks.State.RUNNING;
                task.stage = "安装 OptiFine";
                Downloader.downloadOptiFineJar(task, job.targetMc, job.base, job.storedLoaderVersion);
                if (task.subs.size() > 5) task.subs.get(5).state = Tasks.State.DONE;
                task.threads = 0;
                task.remainingFiles = 0;
                task.speed = "";
                task.progress = 0.9;
            }
            if (task.canceled) throw new IOException(Lang.t("已取消"));
            verifyInstalled(job.versions, installedId, job.loader);
            Path installedDir = safeDir(job.versions, installedId);
            if (installedDir == null) throw new IOException(Lang.t("版本 JSON 无效或不存在：") + installedId);

            // A folder created by this upgrade can be replaced in place; a shared pre-existing folder gets a private clone
            boolean preExisting = before.contains(installedId);
            String newId;
            Path newDir;
            if (!preExisting) {
                newId = installedId;
                newDir = installedDir;
            } else {
                newId = uniqueVersionId(job.versions, installedId);
                newDir = job.versions.resolve(newId).normalize();
                Files.createDirectories(newDir);
                created.add(newDir);
                cloneVersion(installedDir, installedId, newDir, newId);
            }
            for (String name : listNames(job.versions)) {
                if (before.contains(name) || name.equals(job.oldVersion)) continue;
                if (!targetRelated(name, job, installedId, expectedId)) continue;
                Path dir = safeDir(job.versions, name);
                if (dir != null && !created.contains(dir) && !referencedByInstance(data, job.base, name)) {
                    created.add(dir);
                }
            }

            // Back up the old folder before any data is touched
            Tasks.SubTask backupSub = task.subs.get(postBackup);
            backupSub.state = Tasks.State.RUNNING;
            task.progress = 0.9;
            Path backupZip = null;
            if (job.backup && job.isolated) backupZip = writeBackup(job, oldDir);
            backupSub.state = Tasks.State.DONE;

            // Copy instance content into the new version folder; the old folder stays untouched
            Tasks.SubTask migrateSub = task.subs.get(postMigrate);
            migrateSub.state = Tasks.State.RUNNING;
            if (job.isolated) {
                if (migrationFiles.isEmpty() && migrationBytes == 0) {
                    migrationBytes = collectMigration(oldDir, job.oldVersion, migrationFiles);
                }
                long usableAfter = usableSpace(newDir);
                long needAfter = migrationBytes + 64L * 1024 * 1024;
                if (usableAfter > 0 && usableAfter < needAfter) {
                    throw new IOException(Lang.tf("磁盘可用空间不足：需要约 %s，当前可用 %s。",
                            human(migrationBytes), human(usableAfter)));
                }
                copyMigration(oldDir, newDir, migrationFiles, migrationBytes, task);
            }
            migrateSub.state = Tasks.State.DONE;
            task.remainingFiles = 0;
            task.threads = 0;
            task.progress = 0.99;

            // Switch the instance record on the FX thread only after every file is in place
            Tasks.SubTask switchSub = task.subs.get(postSwitch);
            switchSub.state = Tasks.State.RUNNING;
            task.stage = "写入版本信息";
            String newIcon = rewriteIcon(job, oldDir, newDir);
            final String finalNewId = newId;
            final Path finalBackup = backupZip;
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<String> fxError = new AtomicReference<>();
            Platform.runLater(() -> {
                String prevVer = job.instance.version;
                String prevName = job.instance.name;
                String prevLoader = job.instance.loader;
                String prevLv = job.instance.loaderVersion;
                String prevDesc = job.instance.description;
                String prevIcon = job.instance.icon;
                boolean committed = false;
                try {
                    if (task.canceled) throw new IOException(Lang.t("已取消"));
                    if (!data.instances.contains(job.instance)) throw new IOException(Lang.t("请重新选择实例。"));
                    String curBase = Isolation.base(job.instance).toAbsolutePath().normalize().toString();
                    if (!Data.samePath(curBase, job.base.toString())
                            || !Objects.equals(job.instance.version, job.oldVersion)) {
                        throw new IOException(Lang.t("请重新选择实例。"));
                    }
                    String nextName = upgradedName(prevName, job, finalNewId);
                    boolean renamed = nextName != null && !nextName.equals(prevName);
                    job.instance.version = finalNewId;
                    job.instance.loader = job.loader;
                    job.instance.loaderVersion = job.storedLoaderVersion;
                    job.instance.icon = newIcon;
                    if (renamed) job.instance.name = nextName;
                    InstanceMeta.write(job.instance, K_PREV_VERSION, job.oldVersion);
                    InstanceMeta.write(job.instance, K_PREV_LOADER, job.oldLoader);
                    InstanceMeta.write(job.instance, K_PREV_LOADER_VERSION, job.oldLoaderVersion);
                    InstanceMeta.write(job.instance, K_PREV_DESC, job.oldDescription);
                    InstanceMeta.write(job.instance, K_PREV_ICON, job.oldIcon);
                    InstanceMeta.write(job.instance, K_PREV_TITLE, job.oldTitle);
                    InstanceMeta.write(job.instance, K_PREV_NAME, renamed ? (prevName == null ? "" : prevName) : "");
                    InstanceMeta.write(job.instance, K_NEW_NAME, renamed ? nextName : "");
                    InstanceMeta.write(job.instance, K_BACKUP, finalBackup == null ? "" : finalBackup.toString());
                    InstanceMeta.write(job.instance, K_AT, String.valueOf(System.currentTimeMillis()));
                    data.save();
                    committed = true;
                    try {
                        String newTitle = display(job.targetMc, job.loader, job.storedLoaderVersion);
                        data.log("实例升级完成：" + job.name + " → " + newTitle
                                + (finalBackup == null ? "" : "；旧版本备份：" + finalBackup));
                        String pageKey = job.win.currentKey;
                        if ("instance".equals(pageKey) || "launch".equals(pageKey)) {
                            job.win.openPage(pageKey, false);
                        } else if ("instanceSetup".equals(pageKey)) {
                            job.win.refreshRight(false);
                        }
                    } catch (Throwable ignored) {
                    }
                } catch (Throwable t) {
                    if (!committed) {
                        job.instance.version = prevVer;
                        job.instance.name = prevName;
                        job.instance.loader = prevLoader;
                        job.instance.loaderVersion = prevLv;
                        job.instance.description = prevDesc;
                        job.instance.icon = prevIcon;
                        fxError.set(t.getMessage() == null ? t.toString() : t.getMessage());
                    }
                } finally {
                    latch.countDown();
                }
            });
            // Wait until the FX switch finishes so cleanup never runs while the switch is still queued
            while (true) {
                try {
                    latch.await();
                    break;
                } catch (InterruptedException ignored) {
                }
            }
            if (fxError.get() != null) throw new IOException(fxError.get());
            switchSub.state = Tasks.State.DONE;

Tasks.finish(task, Tasks.State.DONE);
            task.progress = 1;
            task.stage = "升级完成";
            task.threads = 0;
            task.remainingFiles = 0;
            task.speed = "";
            Plugins.emit(LauncherEvents.INSTANCE_UPGRADE,
                    "name", job.name == null ? "" : job.name,
                    "fromVersion", job.oldVersion == null ? "" : job.oldVersion,
                    "toVersion", job.targetMc == null ? "" : job.targetMc,
                    "loader", job.loader == null ? "" : job.loader,
                    "loaderVersion", job.storedLoaderVersion == null ? "" : job.storedLoaderVersion,
                    "folder", job.base == null ? "" : job.base.toString());
            String finalTitle = display(job.targetMc, job.loader, job.storedLoaderVersion);
            Platform.runLater(() -> {
                String shownName = job.instance.name == null ? job.name : job.instance.name;
                String line = shownName.equals(finalTitle) ? finalTitle : shownName + " · " + finalTitle;
                job.win.toast("升级完成", line, 1);
            });
        } catch (Throwable e) {
            fail(job, e, new Cleanup(job, before, created, expectedId));
        }
    }

    private static final class Cleanup {
        final Job job;
        final Set<String> before;
        final List<Path> created;
        final String expectedId;

        Cleanup(Job job, Set<String> before, List<Path> created, String expectedId) {
            this.job = job;
            this.before = before;
            this.created = created;
            this.expectedId = expectedId;
        }
    }

    private static void fail(Job job, Throwable e, Cleanup cleanup) {
        Tasks.Task task = job.task;
        boolean canceled = task.canceled;
        boolean first = true;
        for (Tasks.SubTask sub : task.subs) {
            if (sub.state != Tasks.State.RUNNING) continue;
            if (canceled || !first) sub.state = Tasks.State.CANCELED;
            else sub.state = Tasks.State.FAILED;
            first = false;
        }
Tasks.finish(task, canceled ? Tasks.State.CANCELED : Tasks.State.FAILED);
        task.speed = "";
        task.threads = 0;
        task.remainingFiles = 0;
        String msg = e.getMessage() == null ? Lang.t("未知错误") : e.getMessage();
        task.stage = canceled ? Lang.t("已取消") : msg;
        if (!canceled) task.error = msg;
        job.data.log("实例升级" + (canceled ? "已取消" : "失败") + "：" + job.name + "：" + Log.describe(e));
        if (cleanup != null) cleanupCreated(cleanup);
        Platform.runLater(() -> job.win.toast(canceled ? "已取消" : "安装失败",
                canceled ? job.name : job.name + " · " + msg, canceled ? 2 : 3));
    }

    private static void cleanupCreated(Cleanup cleanup) {
        Job job = cleanup.job;
        List<Path> all = new ArrayList<>(cleanup.created);
        if (cleanup.before != null) {
            for (String name : listNames(job.versions)) {
                if (cleanup.before.contains(name) || name.equals(job.oldVersion)) continue;
                if (!targetRelated(name, job, "", cleanup.expectedId)) continue;
                Path dir = safeDir(job.versions, name);
                if (dir != null && !all.contains(dir)) all.add(dir);
            }
        }
        for (Path dir : all) {
            if (dir == null || !dir.startsWith(job.versions)) continue;
            Path fileName = dir.getFileName();
            String name = fileName == null ? "" : fileName.toString();
            if (name.isEmpty() || name.equals(job.oldVersion) || job.versions.equals(dir)) continue;
            if (referencedByInstance(job.data, job.base, name)) continue;
            Io.deleteTree(dir);
        }
    }

    private static boolean targetRelated(String name, Job job, String installedId, String expectedId) {
        if (name.equals(job.targetMc)) return true;
        if (installedId != null && !installedId.isEmpty() && name.equals(installedId)) return true;
        if (expectedId != null && !expectedId.isEmpty() && name.equals(expectedId)) return true;
        if (Loaders.FORGE.equals(job.loader)) return name.startsWith(job.targetMc + "-forge");
        if (Loaders.NEOFORGE.equals(job.loader)) return name.startsWith("neoforge-");
        if (Loaders.FABRIC.equals(job.loader)) return name.startsWith("fabric-loader-");
        if (Loaders.LEGACYFABRIC.equals(job.loader)) return name.startsWith("legacy-fabric-loader-");
        if (Loaders.LITELOADER.equals(job.loader)) return name.equals(job.targetMc + "-LiteLoader");
        return false;
    }

    private static String groupType(String group) {
        if (group == null) return "release";
        return switch (group) {
            case "预览版" -> "snapshot";
            case "愚人节版" -> "special";
            case "远古版" -> "old";
            default -> "release";
        };
    }

    private static Path writeBackup(Job job, Path sourceDir) throws IOException {
        Path dir = job.base.resolve("TCL").resolve("Backups");
        Files.createDirectories(dir);
        String stem = safeName(job.name) + "-升级前-" + InstanceBackup.stamp();
        Path target = dir.resolve(stem + ".zip");
        int n = 2;
        while (Files.exists(target, LinkOption.NOFOLLOW_LINKS) && n < 1000) {
            target = dir.resolve(stem + "-" + (n++) + ".zip");
        }
        Path part = Files.createTempFile(dir, "upgrade-", ".part");
        boolean ok = false;
        try {
            List<Path> files = InstanceBackup.collect(sourceDir, target, part);
            Tasks.Task task = job.task;
            task.remainingFiles = files.size();
            try (ZipOutputStream zip = new ZipOutputStream(
                    new BufferedOutputStream(new FileOutputStream(part.toFile()), 64 * 1024))) {
                zip.setLevel(1);
                InstanceBackup.writeEntries(zip, sourceDir, files, job.name, job.oldVersion,
                        (done, total, label) -> {
                            task.stage = "正在备份 " + done + " / " + total;
                            task.progress = 0.90 + 0.04 * (total <= 0 ? 1 : done / (double) total);
                            task.remainingFiles = Math.max(0, total - done);
                        }, () -> task.canceled);
            }
            Io.moveAtomic(part, target);
            ok = true;
            return target;
        } finally {
            job.task.remainingFiles = 0;
            if (!ok) {
                try {
                    Files.deleteIfExists(part);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static long collectMigration(Path root, String oldVersion, List<Path> out) throws IOException {
        Path base = root.toAbsolutePath().normalize();
        long[] bytes = {0};
        Files.walkFileTree(base, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                if (dir.equals(base)) return FileVisitResult.CONTINUE;
                if (Files.isSymbolicLink(dir)) return FileVisitResult.SKIP_SUBTREE;
                String rel = base.relativize(dir).toString().replace('\\', '/').toLowerCase(Locale.ROOT);
                if (rel.equals("natives") || rel.equals("logs") || rel.equals("crash-reports")
                        || rel.equals("tcl/backups") || rel.startsWith("tcl/backups/")) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (!attrs.isRegularFile() || Files.isSymbolicLink(file)) return FileVisitResult.CONTINUE;
                String rel = base.relativize(file).toString().replace('\\', '/');
                if (skipMigration(rel, oldVersion)) return FileVisitResult.CONTINUE;
                out.add(file);
                try {
                    bytes[0] += Files.size(file);
                } catch (Exception ignored) {
                }
                return FileVisitResult.CONTINUE;
            }
        });
        return bytes[0];
    }

    private static boolean skipMigration(String rel, String oldVersion) {
        String lower = rel.toLowerCase(Locale.ROOT);
        int slash = lower.indexOf('/');
        String top = slash >= 0 ? lower.substring(0, slash) : lower;
        if (slash < 0 && oldVersion != null && !oldVersion.isEmpty()) {
            String id = oldVersion.toLowerCase(Locale.ROOT);
            if (top.equals(id + ".json") || top.equals(id + ".jar")) return true;
            if (top.startsWith(id + "-") && (top.endsWith(".jar") || top.endsWith(".json"))) return true;
        }
        if (lower.equals(".tcl/config.properties") || lower.equals("tcl/.game-pid")
                || lower.equals("tcl/.launching")) return true;
        return lower.endsWith(".part") || lower.endsWith(".tmp") || lower.endsWith(".import.tmp")
                || lower.endsWith(".old") || lower.endsWith(".bak");
    }

    private static void copyMigration(Path oldDir, Path newDir, List<Path> files, long totalBytes,
                                      Tasks.Task task) throws IOException {
        int total = files.size();
        int done = 0;
        long doneBytes = 0;
        Path srcRoot = oldDir.toAbsolutePath().normalize();
        Path dstRoot = newDir.toAbsolutePath().normalize();
        for (Path src : files) {
            if (task.canceled) throw new IOException(Lang.t("已取消"));
            String rel = srcRoot.relativize(src).toString();
            Path dst = dstRoot.resolve(rel).normalize();
            if (!dst.startsWith(dstRoot) || dst.equals(dstRoot)) {
                throw new IOException(Lang.t("路径不合法"));
            }
            try {
                Path parent = dst.getParent();
                if (parent != null) Files.createDirectories(parent);
                long size = Files.size(src);
                Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
                if (Files.size(dst) != size) throw new IOException(Lang.t("文件不完整"));
                doneBytes += size;
            } catch (Exception e) {
                throw new IOException(Lang.t("复制失败") + "：" + rel, e);
            }
            done++;
            if (done == 1 || done % 4 == 0 || done == total) {
                task.stage = "迁移实例数据 " + done + " / " + total;
                double ratio = totalBytes <= 0 ? 1 : Math.min(1.0, doneBytes / (double) totalBytes);
                task.progress = 0.94 + 0.05 * ratio;
                task.remainingFiles = Math.max(0, total - done);
            }
        }
    }

    private static void cloneVersion(Path sourceDir, String sourceId, Path targetDir, String targetId) throws Exception {
        Path json = sourceDir.resolve(sourceId + ".json");
        if (!Files.isRegularFile(json)) throw new IOException(Lang.t("版本 JSON 无效或不存在：") + sourceId);
        Files.copy(json, targetDir.resolve(sourceId + ".json"), StandardCopyOption.REPLACE_EXISTING);
        Path jar = sourceDir.resolve(sourceId + ".jar");
        if (Files.isRegularFile(jar)) {
            Files.copy(jar, targetDir.resolve(sourceId + ".jar"), StandardCopyOption.REPLACE_EXISTING);
        }
        PageInstance.rewriteVersionJson(targetDir, sourceId, targetId);
    }

    private static void verifyInstalled(Path versions, String id, String loader) throws IOException {
        Path dir = safeDir(versions, id);
        if (dir == null || !Files.isDirectory(dir) || !Files.isRegularFile(dir.resolve(id + ".json"))) {
            throw new IOException(Lang.t("版本 JSON 无效或不存在：") + id);
        }
        if (Data.Instance.VANILLA.equals(loader) || Loaders.OPTIFINE.equals(loader)) return;
        String detected = canonicalLoader(InstanceMeta.detectLoader(dir));
        boolean ok = loader.equals(detected)
                || (Loaders.LEGACYFABRIC.equals(loader) && Loaders.FABRIC.equals(detected));
        if (!ok) ok = jsonHasLoaderHint(dir.resolve(id + ".json"), loader);
        if (!ok) throw new IOException(Lang.t("版本文件不完整，重新下载该版本。"));
    }

    private static boolean targetInstalled(Path versions, String expectedId, String loader) {
        if (expectedId == null || expectedId.isEmpty() || !isSafeId(expectedId)) return false;
        Path dir = safeDir(versions, expectedId);
        if (dir == null || !Files.isDirectory(dir)) return false;
        Path json = dir.resolve(expectedId + ".json");
        if (!Files.isRegularFile(json)) return false;
        String detected = canonicalLoader(InstanceMeta.detectLoader(dir));
        if (Data.Instance.VANILLA.equals(loader) || Loaders.OPTIFINE.equals(loader)) {
            return Data.Instance.VANILLA.equals(detected) || detected.isEmpty();
        }
        if (loader.equals(detected)) return true;
        if (Loaders.LEGACYFABRIC.equals(loader) && Loaders.FABRIC.equals(detected)) return true;
        return Data.Instance.VANILLA.equals(detected) && jsonHasLoaderHint(json, loader);
    }

    private static boolean jsonHasLoaderHint(Path json, String loader) {
        try {
            if (Files.size(json) > 16L * 1024 * 1024) return false;
            String text = new String(Files.readAllBytes(json), StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
            return switch (loader) {
                case Loaders.FORGE -> text.contains("net.minecraftforge:forge") || text.contains("-forge-");
                case Loaders.NEOFORGE -> text.contains("net.neoforged:neoforge") || text.contains("neoforge-");
                case Loaders.FABRIC, Loaders.LEGACYFABRIC -> text.contains("fabric-loader");
                case Loaders.LITELOADER -> text.contains("liteloader");
                default -> false;
            };
        } catch (Exception e) {
            return false;
        }
    }

    private static String uniqueVersionId(Path versions, String baseId) {
        for (int i = 2; i < 1000; i++) {
            String candidate = baseId + "-" + i;
            if (!isSafeId(candidate)) break;
            Path dir = versions.resolve(candidate).normalize();
            if (!dir.startsWith(versions) || Files.exists(dir, LinkOption.NOFOLLOW_LINKS)) continue;
            if (referencedByInstance(Data.get(), versions.getParent(), candidate)) continue;
            return candidate;
        }
        return baseId + "-" + System.currentTimeMillis();
    }

    // Follow the new version only when the name was the untouched default derived from the old version
    private static String upgradedName(String curName, Job job, String newId) {
        String cur = curName == null ? "" : curName.trim();
        String oldVer = job.oldVersion == null ? "" : job.oldVersion.trim();
        String oldMc = job.oldMc == null ? "" : job.oldMc.trim();
        String oldTitle = job.oldTitle == null ? "" : job.oldTitle.trim();
        boolean auto = !cur.isEmpty()
                && (cur.equalsIgnoreCase(oldVer) || cur.equalsIgnoreCase(oldMc) || cur.equalsIgnoreCase(oldTitle));
        if (!auto) return curName;
        List<String> candidates = new ArrayList<>();
        if (job.vanilla) addCandidate(candidates, job.targetMc);
        addCandidate(candidates, newId);
        addCandidate(candidates, job.targetMc);
        String base = Isolation.base(job.instance).toAbsolutePath().normalize().toString();
        return pickName(job.instance, curName, candidates, base);
    }

    private static String legacyName(String curMc, String versionId, String curName, Data.Instance self, String base) {
        List<String> candidates = new ArrayList<>();
        addCandidate(candidates, curMc);
        addCandidate(candidates, versionId);
        return pickName(self, curName, candidates, base);
    }

    private static void addCandidate(List<String> candidates, String value) {
        String v = value == null ? "" : value.trim();
        if (!v.isEmpty() && !candidates.contains(v)) candidates.add(v);
    }

    private static String pickName(Data.Instance self, String curName, List<String> candidates, String base) {
        String cur = curName == null ? "" : curName.trim();
        for (String candidate : candidates) {
            if (!candidate.equalsIgnoreCase(cur) && !nameTaken(self, candidate, base)) return candidate;
        }
        String head = candidates.isEmpty() ? cur : candidates.get(0);
        for (int i = 2; i < 1000; i++) {
            String candidate = head + " (" + i + ")";
            if (!nameTaken(self, candidate, base)) return candidate;
        }
        return curName;
    }

    private static boolean nameTaken(Data.Instance self, String name, String base) {
        for (Data.Instance other : Data.get().instances) {
            if (other == null || other == self || other.name == null) continue;
            if (!other.name.trim().equalsIgnoreCase(name)) continue;
            try {
                String otherBase = Isolation.base(other).toAbsolutePath().normalize().toString();
                if (Data.samePath(otherBase, base)) return true;
            } catch (Throwable ignored) {
                return true;
            }
        }
        return false;
    }

    private static boolean generatedDescription(String mc, String desc) {
        String text = desc == null ? "" : desc.trim();
        String id = mc == null ? "" : mc.trim();
        if (id.isEmpty() || text.isEmpty()) return false;
        String installed = Lang.t("，已安装 ");
        for (String group : new String[]{"正式版", "预览版", "愚人节版", "远古版"}) {
            for (String name : new String[]{group, Lang.t(group)}) {
                String head = name + " " + id;
                if (text.equals(head) || text.startsWith(head + installed) || text.startsWith(head + "，已安装 ")) {
                    return true;
                }
            }
        }
        return false;
    }

    // Older builds overwrote the remark and left the default name on the old version; restore both once.
    public static void repairLegacy() {
        Data data = Data.get();
        boolean changed = false;
        for (Data.Instance ins : new ArrayList<>(data.instances)) {
            try {
                if (ins == null) continue;
                String prevVer = InstanceMeta.read(ins, K_PREV_VERSION);
                if (prevVer.isEmpty()) continue;
                String prevName = InstanceMeta.read(ins, K_PREV_NAME);
                String newName = InstanceMeta.read(ins, K_NEW_NAME);
                if (!prevName.isEmpty() || !newName.isEmpty()) continue;
                String prevDesc = InstanceMeta.read(ins, K_PREV_DESC);
                String prevTitle = InstanceMeta.read(ins, K_PREV_TITLE);
                String curMc = InstanceMeta.gameVersion(ins);
                String curDesc = ins.description == null ? "" : ins.description.trim();
                if (!prevDesc.equals(curDesc) && generatedDescription(curMc, curDesc)) {
                    ins.description = prevDesc;
                    changed = true;
                }
                String cur = ins.name == null ? "" : ins.name.trim();
                boolean auto = !cur.isEmpty()
                        && (cur.equalsIgnoreCase(prevVer) || cur.equalsIgnoreCase(prevTitle));
                if (auto) {
                    String base = Isolation.base(ins).toAbsolutePath().normalize().toString();
                    String next = legacyName(curMc, ins.version, cur, ins, base);
                    if (!next.isEmpty() && !next.equalsIgnoreCase(cur)) {
                        InstanceMeta.write(ins, K_PREV_NAME, cur);
                        InstanceMeta.write(ins, K_NEW_NAME, next);
                        ins.name = next;
                        changed = true;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (changed) {
            try {
                data.save();
                data.log("已恢复升级前的实例备注与名称");
            } catch (Throwable ignored) {
            }
        }
    }

    private static String rewriteIcon(Job job, Path oldDir, Path newDir) {
        String icon = job.oldIcon == null ? "" : job.oldIcon;
        if (icon.isEmpty() || oldDir == null) return icon;
        try {
            if (!Paths.get(icon).isAbsolute()) return icon;
            Path iconPath = Paths.get(icon).toAbsolutePath().normalize();
            Path oldRoot = oldDir.toAbsolutePath().normalize();
            Path newRoot = newDir.toAbsolutePath().normalize();
            if (!iconPath.startsWith(oldRoot) || oldRoot.equals(newRoot)) return icon;
            Path moved = newRoot.resolve(oldRoot.relativize(iconPath)).normalize();
            if (moved.startsWith(newRoot) && Files.isRegularFile(moved)) return moved.toString();
        } catch (Exception ignored) {
        }
        return icon;
    }

    private static boolean referencedByInstance(Data data, Path base, String versionId) {
        if (versionId == null || versionId.isEmpty()) return false;
        for (Data.Instance ins : data.instances) {
            if (!Data.samePath(Isolation.base(ins), base)) continue;
            String current = ins.version == null ? "" : ins.version.trim();
            Path versions = base.toAbsolutePath().normalize().resolve("versions");
            for (int depth = 0; depth < 12; depth++) {
                if (current.isEmpty()) break;
                if (current.equals(versionId)) return true;
                if (current.startsWith(versionId + "-")) return true;
                if (!isSafeId(current)) break;
                Path json = versions.resolve(current).resolve(current + ".json").normalize();
                if (!json.startsWith(versions) || !Files.isRegularFile(json)) break;
                try {
                    var root = Json.obj(Json.parse(Files.readString(json, StandardCharsets.UTF_8)));
                    String parent = Json.str(root, "inheritsFrom", "").trim();
                    if (parent.isEmpty() || parent.equals(current)) break;
                    current = parent;
                } catch (Exception e) {
                    break;
                }
            }
        }
        return false;
    }

    private static Set<String> listNames(Path dir) {
        Set<String> out = new HashSet<>();
        if (!Files.isDirectory(dir)) return out;
        try (var stream = Files.list(dir)) {
            stream.forEach(p -> {
                Path name = p.getFileName();
                if (name != null) out.add(name.toString());
            });
        } catch (Exception ignored) {
        }
        return out;
    }

    private static long usableSpace(Path path) {
        try {
            Path probe = path;
            while (probe != null && !Files.exists(probe, LinkOption.NOFOLLOW_LINKS)) probe = probe.getParent();
            return probe == null ? 0 : Files.getFileStore(probe).getUsableSpace();
        } catch (Exception e) {
            return 0;
        }
    }

    static String human(long bytes) {
        double v = Math.max(0, bytes);
        String[] units = {"B", "KB", "MB", "GB", "TB"};
        int i = 0;
        while (v >= 1024 && i < units.length - 1) {
            v /= 1024;
            i++;
        }
        return (i == 0 ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.1f", v)) + " " + units[i];
    }

    static boolean isSafeId(String id) {
        if (id == null || id.isBlank() || id.length() > 120) return false;
        if (id.equals(".") || id.equals("..") || id.contains("/") || id.contains("\\")
                || id.contains(":") || id.contains("..")) return false;
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (c < 32 || c == 127) return false;
        }
        return true;
    }

    private static Path safeDir(Path versions, String id) {
        if (!isSafeId(id)) return null;
        Path dir = versions.resolve(id).normalize();
        return dir.startsWith(versions) && !dir.equals(versions) ? dir : null;
    }

    private static String safeName(String raw) {
        String result = raw == null ? "" : raw.trim();
        for (char c : "\\/:*?\"<>|".toCharArray()) result = result.replace(c, '_');
        StringBuilder clean = new StringBuilder(result.length());
        for (char c : result.toCharArray()) clean.append(c < 32 || c == 127 ? '_' : c);
        result = clean.toString();
        return result.isEmpty() ? "实例" : result;
    }

    public static void rollback(MainWindow win, Data.Instance ins) {
        Data data = Data.get();
        if (ins == null || !data.instances.contains(ins)) {
            win.toast("实例列表已更新", "请重新选择实例。", 2);
            return;
        }
        if (RUNNING.contains(identity(ins))) {
            win.toast("已有更新任务", "请等待当前任务结束", 2);
            return;
        }
        if (win.isGameRunning()) {
            win.toast("请先退出游戏", "游戏正在运行，请先关闭游戏再升级。", 2);
            return;
        }
        String prevVersion = prevVersion(ins);
        if (prevVersion.isEmpty()) return;
        Path versions = Isolation.base(ins).toAbsolutePath().normalize().resolve("versions").normalize();
        Path prevDir = safeDir(versions, prevVersion);
        if (prevDir == null || !Files.isDirectory(prevDir) || !Files.isRegularFile(prevDir.resolve(prevVersion + ".json"))) {
            win.toast("还原失败", Lang.t("版本目录不存在：") + prevVersion, 3);
            return;
        }
        String title = prevTitle(ins);
        String prevLoader = InstanceMeta.read(ins, K_PREV_LOADER);
        String prevLv = InstanceMeta.read(ins, K_PREV_LOADER_VERSION);
        String prevDesc = InstanceMeta.read(ins, K_PREV_DESC);
        String prevIcon = InstanceMeta.read(ins, K_PREV_ICON);
        String prevName = InstanceMeta.read(ins, K_PREV_NAME);
        String newName = InstanceMeta.read(ins, K_NEW_NAME);
        for (String k : new String[]{K_PREV_VERSION, K_PREV_LOADER, K_PREV_LOADER_VERSION, K_PREV_DESC,
                K_PREV_ICON, K_PREV_TITLE, K_PREV_NAME, K_NEW_NAME, K_BACKUP, K_AT}) {
            InstanceMeta.write(ins, k, "");
        }
        ins.version = prevVersion;
        ins.loader = prevLoader.isEmpty() ? Data.Instance.VANILLA : prevLoader;
        ins.loaderVersion = prevLv;
        ins.description = prevDesc;
        ins.icon = prevIcon;
        if (!prevName.isEmpty() && newName.equals(ins.name == null ? "" : ins.name)) ins.name = prevName;
        data.save();
        data.log("实例已回退：" + ins.name + " → " + prevVersion);
        win.toast("已还原", Lang.t("已切换为 ") + (title.isEmpty() ? prevVersion : title), 1);
        String pageKey = win.currentKey;
        if ("instance".equals(pageKey) || "launch".equals(pageKey)) {
            win.openPage(pageKey, false);
        } else if ("instanceSetup".equals(pageKey)) {
            win.refreshRight(true);
        }
    }
}
