package tcraft;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class GameLauncher {

    private GameLauncher() {
    }

    // resident precommand processes are reclaimed on app exit
    private static final java.util.List<Process> preCommandProcesses =
            java.util.Collections.synchronizedList(new java.util.ArrayList<>());

    public static void reclaimPreCommands() {
        synchronized (preCommandProcesses) {
            preCommandProcesses.removeIf(p -> !p.isAlive());
            for (Process p : preCommandProcesses) killTree(p);
            preCommandProcesses.clear();
        }
    }

    private static long physicalMemoryMb() {
        try {
            com.sun.management.OperatingSystemMXBean os =
                    (com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean();
            long total = os.getTotalMemorySize();
            if (total > 0) return Math.max(2048, Math.min(131072, total / 1024 / 1024));
        } catch (Throwable ignored) {
        }
        return 8192;
    }

    public static class MissingFile {
        public final String url;
        public final Path target;
        public final long size;
        public final String desc;
        public final String sha1;

        MissingFile(String url, Path target, long size, String desc) {
            this(url, target, size, desc, "");
        }

        MissingFile(String url, Path target, long size, String desc, String sha1) {
            this.url = url;
            this.target = target;
            this.size = size;
            this.desc = desc;
            this.sha1 = sha1 == null ? "" : sha1;
        }
    }

    // Version ids from JSON are untrusted input
    private static Path safeVersionDir(Path game, String id) {
        if (id == null || id.isBlank()) return null;
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (c < 32 || c == 127) return null;
        }
        if (id.contains("\\") || id.contains("/") || id.contains("..") || id.contains(":")) return null;
        Path versions = game.resolve("versions").toAbsolutePath().normalize();
        Path dir = versions.resolve(id).normalize();
        return dir.startsWith(versions) && !dir.equals(versions) ? dir : null;
    }

    private static Path safeAssetIndex(Path game, String id) {
        if (id == null || id.isBlank()) return null;
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (c < 32 || c == 127) return null;
        }
        if (id.contains("\\") || id.contains("/") || id.contains("..") || id.contains(":")) return null;
        Path indexes = game.resolve("assets").resolve("indexes").toAbsolutePath().normalize();
        Path file = indexes.resolve(id + ".json").normalize();
        return file.startsWith(indexes) && !file.equals(indexes) ? file : null;
    }

    private static List<Map<String, Object>> readChain(Path game, String version) throws Exception {
        List<Map<String, Object>> chain = new ArrayList<>();
        String current = version;
        java.util.Set<String> visited = new java.util.HashSet<>();
        while (current != null && !current.isEmpty()) {
            // Version ids are joined into paths; reject separators and ..
            if (current.contains("\\") || current.contains("/") || current.contains("..") || current.contains(":")) {
                throw new Exception(Lang.t("版本 ID 含非法字符：") + current);
            }
            for (int i = 0; i < current.length(); i++) {
                char c = current.charAt(i);
                if (c < 32 || c == 127) throw new Exception(Lang.t("版本 ID 含非法字符：") + current);
            }
            if (!visited.add(current) || visited.size() > 16) {
                throw new Exception(Lang.t("版本继承链存在循环或过深：") + current);
            }
            Path p = game.resolve("versions").resolve(current).resolve(current + ".json");
            if (!Files.isRegularFile(p)) break;
            String text;
            try (java.io.InputStream in = Files.newInputStream(p)) {
                text = new String(Io.read(in, 10L * 1024 * 1024), StandardCharsets.UTF_8);
            }
            Map<String, Object> json = Json.obj(Json.parse(text));
            chain.add(0, json);
            current = Json.str(json, "inheritsFrom", "");
        }
        return chain;
    }

    // Guess the Java major version when javaVersion is absent
    static int guessJava(String version) {
        String v = version == null ? "" : version.toLowerCase(java.util.Locale.ROOT).trim();
        try {
            if (v.startsWith("1.")) {
                String[] p = v.split("[^0-9]+");
                int minor = p.length > 1 ? Integer.parseInt(p[1]) : 0;
                if (minor <= 16) return 8;
                if (minor == 20) {
                    int patch = p.length > 2 ? Integer.parseInt(p[2]) : 0;
                    return patch >= 5 ? 21 : 17;
                }
                return minor >= 21 ? 21 : 17;
            }
            String[] p = v.split("[^0-9]+");
            int major = p.length > 0 && !p[0].isEmpty() ? Integer.parseInt(p[0]) : 0;
            if (major >= 24) return 25;
        } catch (Exception ignored) {
        }
        return 17;
    }

    // Read the Java major version from the version JSON; 0 when absent
    public static int requiredJava(Data.Instance instance) throws Exception {
        List<Map<String, Object>> chain = readChain(gameDirOf(instance), resolveLaunchVersion(instance));
        int required = 0;
        for (Map<String, Object> j : chain) {
            required = Math.max(required, (int) Json.parseNum(
                    Json.str(Json.obj(j.get("javaVersion")), "majorVersion", "0"), 0));
        }
        return required;
    }

    // Runtime component names: 8=legacy 17=gamma 21=delta 25=epsilon
    static String componentFor(int required) {
        if (required <= 8) return "jre-legacy";
        if (required <= 17) return "java-runtime-gamma";
        if (required <= 21) return "java-runtime-delta";
        return "java-runtime-epsilon";
    }

    private static String findJava(int required, boolean exactOnly) {
        List<Data.JavaRuntime> list = Data.get().scanJavaRuntimes();
        String exact = "";
        String nearest = "";
        int nearestMajor = Integer.MAX_VALUE;
        for (Data.JavaRuntime rt : list) {
            if (!Data.javaIs64(rt.path())) continue;
            if (rt.major() == required && exact.isEmpty()) exact = rt.path();
            if (rt.major() >= required && rt.major() < nearestMajor) {
                nearest = rt.path();
                nearestMajor = rt.major();
            }
        }
        if (!exact.isEmpty()) return exact;
        if (exactOnly || required <= 8) return "";
        return nearest;
    }

    // Prefer the instance Java, then exact major, then newer, then download
    public static String resolveJava(Data.Instance instance, java.util.function.Consumer<String> status,
                                     java.util.function.BooleanSupplier cancelled,
                                     java.util.function.DoubleConsumer progress) throws Exception {
        Data data = Data.get();
        int required = requiredJava(instance);
        if (required <= 0) required = guessJava(resolveLaunchVersion(instance));

        String explicit = data.getInstance("Java", "");
        if (explicit != null && !explicit.isBlank() && !"@auto".equals(explicit)) {
            try {
                int m = Files.isRegularFile(Paths.get(explicit)) ? Data.javaMajor(explicit) : 0;
                if (m >= required && Data.javaIs64(explicit)) return explicit;
                if (m > 0 && status != null) {
                    status.accept(Lang.tf("实例指定的 Java %d 低于版本要求 %d，自动更换", m, required));
                }
            } catch (Exception e) {
                data.log("实例指定的 Java 探测失败，改为自动选择：" + Log.describe(e));
            }
        }

        String found = findJava(required, true);
        if (found.isEmpty()) found = findJava(required, false);
        if (!found.isEmpty()) return found;

        String component = componentFor(required);
        if (status != null) status.accept(Lang.tf("未找到 Java %d，正在自动下载", required));
        Path exe = JavaInstaller.install(component, status, cancelled, progress);
        int major = Data.javaMajor(exe.toString());
        if (major > 0 && major < required) {
            throw new Exception(Lang.tf("下载的 Java %d 仍低于版本要求的 %d", major, required));
        }
        data.invalidateJavaScan();
        return exe.toString();
    }

    private static Path gameDirOf(Data.Instance instance) {
        return Isolation.base(instance);
    }

    public static Path runDirOf(Data.Instance instance) {
        return Isolation.run(instance);
    }

    private static final java.util.regex.Pattern SHA1_40 =
            java.util.regex.Pattern.compile("[0-9a-fA-F]{40}");

    private static boolean safeVersionId(String id) {
        if (id == null || id.isBlank() || id.length() > 128) return false;
        if (id.equals(".") || id.contains("\\") || id.contains("/") || id.contains("..") || id.contains(":")) return false;
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (c < 32 || c == 127) return false;
        }
        return true;
    }

    private static String loaderLabel(String raw) {
        String text = raw == null ? "" : raw.trim().toLowerCase(java.util.Locale.ROOT);
        if (text.isEmpty() || "原版".equals(raw.trim()) || "vanilla".equals(text)) return "";
        if (text.contains("neoforge") || text.contains("neo-forge")) return "NeoForge";
        if (text.contains("cleanroom")) return "Cleanroom";
        if (text.contains("legacyfabric") || text.contains("legacy-fabric")) return "LegacyFabric";
        if (text.contains("fabric")) return "Fabric";
        if (text.contains("quilt")) return "Quilt";
        if (text.contains("forge")) return "Forge";
        if (text.contains("optifine")) return "OptiFine";
        if (text.contains("liteloader")) return "LiteLoader";
        return "";
    }

    private static boolean loaderMatches(String detected, String wanted) {
        if (wanted == null || wanted.isEmpty()) return true;
        if (wanted.equals(detected)) return true;
        return "LegacyFabric".equals(wanted) && "Fabric".equals(detected);
    }

    // Find a loader version folder that inherits the base version and matches the wanted loader
    private static String findLoaderVersion(Path game, String baseVersion, String wanted, String loaderVersion) {
        Path versions = game.resolve("versions");
        if (!Files.isDirectory(versions)) return "";
        String best = "";
        int bestScore = -1;
        long bestTime = -1;
        try (var stream = Files.list(versions)) {
            for (Path dir : (Iterable<Path>) stream::iterator) {
                if (!Files.isDirectory(dir)) continue;
                String name = dir.getFileName().toString();
                if (name.equals(baseVersion) || !safeVersionId(name)) continue;
                Path json = dir.resolve(name + ".json");
                if (!Files.isRegularFile(json)) continue;
                if (!loaderMatches(InstanceMeta.detectLoader(dir), wanted)) continue;
                boolean inheritsBase = false;
                List<Map<String, Object>> chain;
                try {
                    chain = readChain(game, name);
                } catch (Exception e) {
                    continue;
                }
                for (Map<String, Object> j : chain) {
                    if (baseVersion.equals(Json.str(j, "id", ""))) {
                        inheritsBase = true;
                        break;
                    }
                }
                if (!inheritsBase) continue;
                int score = 0;
                String lv = loaderVersion == null ? "" : loaderVersion.trim();
                if (!lv.isEmpty() && (name.contains(lv) || Files.readString(json, StandardCharsets.UTF_8).contains(lv))) {
                    score += 2;
                }
                String lower = name.toLowerCase(java.util.Locale.ROOT);
                if (lower.startsWith("fabric-loader-") || lower.startsWith("legacy-fabric-loader-")
                        || lower.startsWith("quilt-loader-") || lower.contains("-forge") || lower.contains("neoforge")
                        || lower.contains("optifine")) {
                    score++;
                }
                long modified = Files.getLastModifiedTime(json).toMillis();
                if (score > bestScore || (score == bestScore && modified > bestTime)) {
                    best = name;
                    bestScore = score;
                    bestTime = modified;
                }
            }
        } catch (Exception e) {
            Data.get().log("查找加载器版本失败：" + Log.describe(e));
        }
        return best;
    }

    // Resolve the version folder to launch; repairs stale configs that keep the vanilla id for a loader instance
    public static String resolveLaunchVersion(Data.Instance instance) {
        if (instance == null) return "";
        String version = instance.version == null ? "" : instance.version.trim();
        if (!safeVersionId(version)) return version;
        Path game = gameDirOf(instance);
        String wanted = loaderLabel(InstanceMeta.loader(instance));
        Path json = game.resolve("versions").resolve(version).resolve(version + ".json");
        if (Files.isRegularFile(json)) {
            if (!wanted.isEmpty() && !loaderMatches(InstanceMeta.detectLoader(game.resolve("versions").resolve(version)), wanted)) {
                String fixed = findLoaderVersion(game, version, wanted, instance.loaderVersion);
                if (!fixed.isEmpty() && !fixed.equals(version)) {
                    Data.get().log("实例 " + instance.name + " 的版本从 " + version + " 修正为 " + fixed);
                    instance.version = fixed;
                    Data.get().save();
                    return fixed;
                }
            }
            return version;
        }
        if (!wanted.isEmpty()) {
            String fixed = findLoaderVersion(game, version, wanted, instance.loaderVersion);
            if (!fixed.isEmpty()) {
                Data.get().log("实例 " + instance.name + " 的版本目录缺失，改用 " + fixed);
                instance.version = fixed;
                Data.get().save();
                return fixed;
            }
        }
        return version;
    }

    // Version ids referenced by inheritsFrom whose JSON is missing on disk
    private static List<String> missingChainIds(Path game, String version) {
        List<String> missing = new ArrayList<>();
        String current = version;
        java.util.Set<String> seen = new java.util.HashSet<>();
        while (current != null && !current.isEmpty() && seen.add(current) && seen.size() <= 16) {
            if (!safeVersionId(current)) break;
            Path p = game.resolve("versions").resolve(current).resolve(current + ".json");
            if (!Files.isRegularFile(p)) {
                missing.add(current);
                break;
            }
            try {
                Map<String, Object> json = Json.obj(Json.parse(readTextLimited(p, 10L * 1024 * 1024)));
                current = Json.str(json, "inheritsFrom", "");
            } catch (Exception e) {
                break;
            }
        }
        return missing;
    }

    private static String readTextLimited(Path file, long max) throws Exception {
        try (java.io.InputStream in = Files.newInputStream(file)) {
            String text = new String(Io.read(in, max), StandardCharsets.UTF_8);
            return text.startsWith("\uFEFF") ? text.substring(1) : text;
        }
    }

    private static Map<String, Object> versionManifestEntry(String id) {
        String official = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
        String mirror = Downloader.bmcl() + "/mc/game/version_manifest_v2.json";
        int src = Data.get().getInt("SystemVersionSource", 0);
        // Parse per source so a broken mirror response falls back to the official manifest
        List<String> urls = src == 0 ? List.of(mirror, official)
                : src == 2 ? List.of(official) : List.of(official, mirror);
        for (String url : urls) {
            try {
                String text = Downloader.getText(url);
                for (Object o : Json.arr(Json.obj(Json.parse(text)).get("versions"))) {
                    Map<String, Object> v = Json.obj(o);
                    if (id.equals(Json.str(v, "id", ""))) return v;
                }
            } catch (Exception e) {
                Data.get().log("获取版本清单失败：" + Log.describe(e));
            }
        }
        return null;
    }

    private static void queueIfBroken(Map<Path, MissingFile> out, Path target, String url,
                                      String sha1, long size, boolean deep, String desc) {
        if (target == null || url == null || url.isEmpty()) return;
        if (!needsDownload(target, sha1, size, deep)) return;
        out.putIfAbsent(target.toAbsolutePath().normalize(),
                new MissingFile(url, target, size, desc, sha1));
    }

    private static boolean needsDownload(Path file, String sha1, long size, boolean deep) {
        try {
            if (!Files.isRegularFile(file)) return true;
            long actual = Files.size(file);
            if (actual <= 0) return true;
            if (size > 0 && actual != size) return true;
            if (!deep) return false;
            if (sha1 != null && SHA1_40.matcher(sha1).matches()
                    && !sha1Of(file).equalsIgnoreCase(sha1)) {
                return true;
            }
            String name = file.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
            if (name.endsWith(".jar") || name.endsWith(".zip") || name.endsWith(".litemod")) {
                try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file.toFile())) {
                    zip.size();
                } catch (Exception e) {
                    return true;
                }
            }
            return false;
        } catch (Exception e) {
            return true;
        }
    }

    public static List<MissingFile> scanMissing(Data.Instance instance) throws Exception {
        return scanMissing(instance, false);
    }

    // Collect every missing or damaged file needed to launch: parent version JSONs, libraries,
    // natives, client jar, asset index and asset objects
    public static List<MissingFile> scanMissing(Data.Instance instance, boolean deep) throws Exception {
        Path game = gameDirOf(instance);
        Map<Path, MissingFile> out = new java.util.LinkedHashMap<>();
        String version = resolveLaunchVersion(instance);
        List<Map<String, Object>> chain = readChain(game, version);
        if (chain.isEmpty()) throw new Exception(Lang.t("版本 JSON 无效或不存在：") + version);
        for (String missingId : missingChainIds(game, version)) {
            Map<String, Object> entry = versionManifestEntry(missingId);
            if (entry == null) continue;
            Path dir = safeVersionDir(game, missingId);
            if (dir == null) continue;
            Path json = dir.resolve(missingId + ".json");
            out.putIfAbsent(json.toAbsolutePath().normalize(), new MissingFile(
                    Json.str(entry, "url", ""), json,
                    (long) Json.parseNum(Json.str(entry, "size", "0"), 0),
                    Lang.t("版本描述 ") + missingId + ".json", Json.str(entry, "sha1", "")));
        }
        List<String> allLibNames = new ArrayList<>();
        for (Map<String, Object> j : chain) {
            for (Object o : Json.arr(j.get("libraries"))) {
                allLibNames.add(Json.str(Json.obj(o), "name", ""));
            }
        }
        Map<String, Map<String, Object>> libs = new java.util.LinkedHashMap<>();
        for (Map<String, Object> j : chain) {
            for (Object o : Json.arr(j.get("libraries"))) {
                Map<String, Object> lib = Json.obj(o);
                String libName = Json.str(lib, "name", "");
                if (!libName.isEmpty()) libs.put(libName, lib);
            }
        }
        for (Map<String, Object> lib : libs.values()) {
            if (!rulesAllow(lib)) continue;
            String libName = Json.str(lib, "name", "");
            if (libName.contains(":natives-") && !nativeArtifactMatches(libName, allLibNames)) continue;
            Map<String, Object> downloads = Json.obj(lib.get("downloads"));
            Map<String, Object> artifact = Json.obj(downloads.get("artifact"));
            String base = Json.str(lib, "url", "");
            if (!base.isEmpty() && !base.endsWith("/")) base += "/";
            String path = Json.str(artifact, "path", "");
            String url = Json.str(artifact, "url", "");
            String sha1 = Json.str(artifact, "sha1", "");
            long size = (long) Json.parseNum(Json.str(artifact, "size", "0"), 0);
            if (path.isEmpty() && !libName.isEmpty()) path = nameToPath(libName);
            if (url.isEmpty() && !base.isEmpty() && !path.isEmpty()) url = base + path;
            if (sha1.isEmpty()) sha1 = Json.str(lib, "sha1", "");
            if (size <= 0) size = (long) Json.parseNum(Json.str(lib, "size", "0"), 0);
            if (!path.isEmpty() && !url.isEmpty()) {
                Path libFile = Downloader.libraryPath(game, path);
                queueIfBroken(out, libFile, url, sha1, size, deep, Lang.t("依赖库 ") + path);
            }
            // Legacy natives jars are extracted into java.library.path
            Map<String, Object> nativesMap = Json.obj(lib.get("natives"));
            if (!nativesMap.isEmpty()) {
                String classifier = Json.str(nativesMap, osName(), "")
                        .replace("${arch}", is64Bit() ? "64" : "32");
                if (!classifier.isEmpty()) {
                    Map<String, Object> nat = Json.obj(Json.obj(downloads.get("classifiers")).get(classifier));
                    String rel = Json.str(nat, "path", "");
                    if (rel.isEmpty() && !libName.isEmpty()) rel = nameToPath(libName + ":" + classifier);
                    String nurl = Json.str(nat, "url", "");
                    if (nurl.isEmpty() && !base.isEmpty() && !rel.isEmpty()) nurl = base + rel;
                    if (!rel.isEmpty() && !nurl.isEmpty()) {
                        Path nativeFile = Downloader.libraryPath(game, rel);
                        queueIfBroken(out, nativeFile, nurl, Json.str(nat, "sha1", ""),
                                (long) Json.parseNum(Json.str(nat, "size", "0"), 0), deep,
                                Lang.t("依赖库 ") + rel);
                    }
                }
            }
        }
        boolean clientOk = false;
        MissingFile clientMissing = null;
        for (int i = chain.size() - 1; i >= 0; i--) {
            Map<String, Object> j = chain.get(i);
            String id = Json.str(j, "id", "");
            Path dir = safeVersionDir(game, id);
            if (dir == null) continue;
            Path jar = dir.resolve(id + ".jar");
            Map<String, Object> client = Json.obj(Json.obj(j.get("downloads")).get("client"));
            String url = Json.str(client, "url", "");
            String sha1 = Json.str(client, "sha1", "");
            long size = (long) Json.parseNum(Json.str(client, "size", "0"), 0);
            if (Files.isRegularFile(jar) && !needsDownload(jar, sha1, size, deep)) {
                clientOk = true;
                break;
            }
            if (!url.isEmpty()) {
                clientMissing = new MissingFile(url, jar, size, Lang.t("客户端 ") + id + ".jar", sha1);
                break;
            }
        }
        if (!clientOk && clientMissing != null) {
            out.putIfAbsent(clientMissing.target.toAbsolutePath().normalize(), clientMissing);
        }
        String assetId = "";
        String assetUrl = "";
        String assetSha1 = "";
        long assetSize = 0;
        for (int i = chain.size() - 1; i >= 0; i--) {
            Map<String, Object> assetIndex = Json.obj(chain.get(i).get("assetIndex"));
            String id = Json.str(assetIndex, "id", "");
            if (id.isEmpty()) continue;
            assetId = id;
            assetUrl = Json.str(assetIndex, "url", "");
            assetSha1 = Json.str(assetIndex, "sha1", "");
            assetSize = (long) Json.parseNum(Json.str(assetIndex, "size", "0"), 0);
            break;
        }
        Path indexPath = safeAssetIndex(game, assetId);
        if (indexPath != null && !assetUrl.isEmpty()) {
            queueIfBroken(out, indexPath, assetUrl, assetSha1, assetSize, deep,
                    Lang.t("资源索引 ") + assetId + ".json");
        }
        // Asset objects are only enumerable once the index exists; the next pass covers a fresh index
        if (indexPath != null && Files.isRegularFile(indexPath)
                && !out.containsKey(indexPath.toAbsolutePath().normalize())) {
            try {
                Map<String, Object> index = Json.obj(Json.parse(readTextLimited(indexPath, 10L * 1024 * 1024)));
                for (Map.Entry<String, Object> e : Json.obj(index.get("objects")).entrySet()) {
                    Map<String, Object> obj = Json.obj(e.getValue());
                    String hash = Json.str(obj, "hash", "");
                    if (!SHA1_40.matcher(hash).matches()) continue;
                    long size = (long) Json.parseNum(Json.str(obj, "size", "0"), 0);
                    Path target = game.resolve("assets").resolve("objects")
                            .resolve(hash.substring(0, 2)).resolve(hash);
                    String url = "https://resources.download.minecraft.net/"
                            + hash.substring(0, 2) + "/" + hash;
                    queueIfBroken(out, target, url, hash, size, deep, Lang.t("资源 ") + e.getKey());
                }
            } catch (Exception e) {
                Data.get().log("解析资源索引失败：" + Log.describe(e));
                if (!assetUrl.isEmpty()) {
                    out.put(indexPath.toAbsolutePath().normalize(), new MissingFile(
                            assetUrl, indexPath, assetSize, Lang.t("资源索引 ") + assetId + ".json", assetSha1));
                }
            }
        }
        return new ArrayList<>(out.values());
    }

    public static void downloadMissing(List<MissingFile> files, java.util.function.DoubleConsumer progress)
            throws Exception {
        downloadMissing(files, progress, () -> false);
    }

    public static void downloadMissing(List<MissingFile> files, java.util.function.DoubleConsumer progress,
                                       java.util.function.BooleanSupplier cancelled) throws Exception {
        if (files.isEmpty()) return;
        int threads = Math.max(1, Math.min(8, files.size()));
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, "TCL-MissingFile");
            t.setDaemon(true);
            return t;
        });
        java.util.concurrent.atomic.AtomicInteger done = new java.util.concurrent.atomic.AtomicInteger();
        List<java.util.concurrent.Future<?>> futures = new ArrayList<>();
        Exception first = null;
        try {
            for (MissingFile f : files) {
                futures.add(pool.submit(() -> {
                    if (cancelled.getAsBoolean()) throw new java.util.concurrent.CancellationException(Lang.t("已取消"));
                    if (f.url == null || f.url.isEmpty()) throw new java.io.IOException(Lang.t("缺少下载地址：") + f.desc);
                    try {
                        // Queued files failed existence, size or hash checks, so drop the stale copy first
                        Files.deleteIfExists(f.target);
                    } catch (Exception e) {
                        throw new java.io.IOException(Lang.t("无法清理损坏文件：") + f.desc, e);
                    }
                    Downloader.downloadFileTo(null, f.url, f.target, f.desc, f.sha1);
                    long actual = Files.isRegularFile(f.target) ? Files.size(f.target) : -1;
                    boolean badSize = actual <= 0 || (f.size > 0 && actual != f.size);
                    boolean badHash = !f.sha1.isEmpty() && SHA1_40.matcher(f.sha1).matches()
                            && (actual <= 0 || !sha1Of(f.target).equalsIgnoreCase(f.sha1));
                    if (badSize || badHash) {
                        Files.deleteIfExists(f.target);
                        throw new java.io.IOException(Lang.t("文件校验失败：") + f.desc);
                    }
                    int n = done.incrementAndGet();
                    if (progress != null) progress.accept(n / (double) files.size());
                    return null;
                }));
            }
            boolean canceled = false;
            for (java.util.concurrent.Future<?> future : futures) {
                if (!canceled && cancelled.getAsBoolean()) {
                    canceled = true;
                    pool.shutdownNow();
                }
                try {
                    future.get();
                } catch (java.util.concurrent.ExecutionException e) {
                    if (!canceled && cancelled.getAsBoolean()) {
                        canceled = true;
                        pool.shutdownNow();
                    }
                    if (first == null) {
                        // Keep cancellation as its own exception type
                        first = canceled
                                ? new java.util.concurrent.CancellationException("已取消")
                                : e.getCause() instanceof Exception ex ? ex : new Exception(e.getCause());
                    }
                } catch (java.util.concurrent.CancellationException e) {
                    if (first == null) first = e;
                }
            }
        } finally {
            pool.shutdownNow();
        }
        if (first != null) throw first;
    }

    private static Path launchMarker(Path run) {
        return run.resolve("TCL").resolve(".launching");
    }

    // A leftover marker means the previous game run did not exit cleanly
    public static boolean isAbnormalLastLaunch(Data.Instance instance) {
        try {
            return Files.isRegularFile(launchMarker(runDirOf(instance)));
        } catch (Exception e) {
            return false;
        }
    }

    public static void clearLaunchMarker(Data.Instance instance) {
        try {
            Files.deleteIfExists(launchMarker(runDirOf(instance)));
        } catch (Exception ignored) {
        }
    }

    private static void markLaunching(Path run) {
        try {
            Path marker = launchMarker(run);
            Files.createDirectories(marker.getParent());
            Files.writeString(marker, String.valueOf(System.currentTimeMillis()), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    public static Process launch(Data.Instance instance) throws Exception {
        return launch(instance, null);
    }

    public static Process launch(Data.Instance instance, String serverIp) throws Exception {
        return launch(instance, serverIp, resolveJava(instance, null, null, null));
    }

    // options.txt on 1.12 and older uses ANSI
    static java.nio.charset.Charset optionsCharset(Path options) {
        try {
            // Normal options.txt is a few KB; skip oversized files
            if (Files.size(options) > 4L * 1024 * 1024) return java.nio.charset.StandardCharsets.UTF_8;
            byte[] raw = Files.readAllBytes(options);
            try {
                java.nio.charset.StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                        .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                        .decode(java.nio.ByteBuffer.wrap(raw));
                return java.nio.charset.StandardCharsets.UTF_8;
            } catch (java.nio.charset.CharacterCodingException e) {
                // Match the legacy JVM native.encoding
                try {
                    return java.nio.charset.Charset.forName(System.getProperty("native.encoding",
                            System.getProperty("sun.jnu.encoding", "UTF-8")));
                } catch (Exception e2) {
                    return java.nio.charset.Charset.defaultCharset();
                }
            }
        } catch (Exception e) {
            return java.nio.charset.StandardCharsets.UTF_8;
        }
    }

    public static Process launch(Data.Instance instance, String serverIp, String resolvedJava) throws Exception {
        return launch(instance, serverIp, resolvedJava, null, null);
    }

    public static Process launch(Data.Instance instance, String serverIp, String resolvedJava,
                                 BooleanSupplier cancelled, Consumer<Process> onProcess) throws Exception {
        return launch(instance, serverIp, resolvedJava, cancelled, onProcess, null);
    }

    public static Process launch(Data.Instance instance, String serverIp, String resolvedJava,
                                 BooleanSupplier cancelled, Consumer<Process> onProcess,
                                 Consumer<String> onLog) throws Exception {
        BooleanSupplier stop = cancelled == null ? () -> false : cancelled;
        if (stop.getAsBoolean()) throw cancelException();
        Data data = Data.get();
        String javaExe = resolvedJava;
        if (javaExe == null || javaExe.isEmpty() || !Files.isRegularFile(Paths.get(javaExe))) {
            throw new Exception(Lang.t("未找到可用的 Java，自动下载 Java 也没有成功"));
        }
        boolean showConsole = data.getInstanceBool("Console", false)
                || data.getBool("LaunchAdvanceNoJavaw", false);
        if (showConsole && javaExe.toLowerCase(java.util.Locale.ROOT).endsWith("javaw.exe")) {
            Path console = Paths.get(javaExe.substring(0, javaExe.length() - 9) + "java.exe");
            if (Files.isRegularFile(console)) javaExe = console.toString();
        } else if (!showConsole && javaExe.toLowerCase(java.util.Locale.ROOT).endsWith("java.exe")) {
            Path w = Paths.get(javaExe.substring(0, javaExe.length() - 8) + "javaw.exe");
            if (Files.isRegularFile(w)) javaExe = w.toString();
        }
        if (data.getBool("LaunchHighPerformanceGpu", false)) {
            Shell.setHighPerformanceGpu(javaExe);
        }
        Path game = gameDirOf(instance);
        Path run = runDirOf(instance);
        try {
            Files.createDirectories(run);
        } catch (Exception e) {
            throw new Exception(Lang.t("无法创建游戏目录：") + run, e);
        }
        Path versions = game.resolve("versions").normalize();
        String launchVersion = resolveLaunchVersion(instance);
        Path versionDir = versions.resolve(launchVersion == null ? "" : launchVersion).normalize();
        if (versionDir.equals(versions) || !versionDir.startsWith(versions)) {
            throw new Exception(Lang.t("版本目录不合法"));
        }
        Path jsonPath = versionDir.resolve(launchVersion + ".json");
        if (!Files.isRegularFile(jsonPath)) {
            throw new Exception(Lang.t("未找到版本文件：") + jsonPath);
        }
        List<String> missingParents = missingChainIds(game, launchVersion);
        if (!missingParents.isEmpty()) {
            throw new Exception(Lang.t("缺少继承版本文件：") + String.join(Lang.t("、"), missingParents));
        }
        List<Map<String, Object>> chain = readChain(game, launchVersion);
        if (chain.isEmpty()) throw new Exception(Lang.t("版本 JSON 无效"));
        // Handle first-launch language only once the version chain is readable.
        GameLanguage.applyOnFirstLaunch(run, launchVersion);

        Map<String, Object> merged = new LinkedHashMap<>();
        for (Map<String, Object> j : chain) merged.putAll(j);

        int requiredJava = 0;
        for (Map<String, Object> j : chain) {
            requiredJava = Math.max(requiredJava,
                    (int) Json.parseNum(Json.str(Json.obj(j.get("javaVersion")), "majorVersion", "0"), 0));
        }
        if (requiredJava > 0) {
            int currentJava = Data.javaMajor(javaExe);
            if (currentJava > 0 && currentJava < requiredJava) {
                // Give a clear pointer to instance settings instead of only two numbers.
                throw new Exception(Lang.tf("需要 Java %d，当前 Java %d",
                        requiredJava, currentJava));
            }
        }

        Map<String, Map<String, Object>> libs = new LinkedHashMap<>();
        for (Map<String, Object> j : chain) {
            for (Object o : Json.arr(j.get("libraries"))) {
                Map<String, Object> lib = Json.obj(o);
                if (!rulesAllow(lib)) continue;
                libs.put(Json.str(lib, "name", String.valueOf(libs.size())), lib);
            }
        }
        List<String> libNames = new ArrayList<>(libs.keySet());
        List<Path> classpath = new ArrayList<>();
        Path nativesDir = versionDir.resolve("natives");
        Files.createDirectories(nativesDir);
        List<String> missingLibs = new ArrayList<>();
        List<Path> legacyNatives = new ArrayList<>();
        for (Map<String, Object> lib : libs.values()) {
            String libName = Json.str(lib, "name", "");
            Map<String, Object> downloads = Json.obj(lib.get("downloads"));
            Map<String, Object> artifact = Json.obj(downloads.get("artifact"));
            String path = Json.str(artifact, "path", "");
            String artifactUrl = Json.str(artifact, "url", "");
            boolean nativeArtifact = libName.contains(":natives-");
            if (nativeArtifact && !nativeArtifactMatches(libName, libNames)) continue;
            Map<String, Object> nativesMap = Json.obj(lib.get("natives"));
            if (path.isEmpty() && nativesMap.isEmpty()) path = nameToPath(libName);
            if (!path.isEmpty()) {
                Path jar = Downloader.libraryPath(game, path);
                if (jar != null && Files.isRegularFile(jar)) {
                    classpath.add(jar);
                } else if (!artifactUrl.isEmpty() || !Json.str(lib, "url", "").isEmpty()) {
                    missingLibs.add(path);
                }
            }
            // Legacy natives are extracted into java.library.path
            if (!nativesMap.isEmpty()) {
                String classifier = Json.str(nativesMap, osName(), "")
                        .replace("${arch}", is64Bit() ? "64" : "32");
                if (!classifier.isEmpty()) {
                    Map<String, Object> classifiers = Json.obj(downloads.get("classifiers"));
                    Map<String, Object> nat = Json.obj(classifiers.get(classifier));
                    String rel = Json.str(nat, "path", "");
                    Path jar = Downloader.libraryPath(game, rel);
                    if (jar != null && Files.isRegularFile(jar)) legacyNatives.add(jar);
                    else if (jar != null && !Json.str(nat, "url", "").isEmpty()) missingLibs.add(rel);
                }
            }
        }
        if (!missingLibs.isEmpty()) {
            throw new Exception(Lang.t("缺少 ") + missingLibs.size()
                    + Lang.t(" 个依赖库（请检查网络后重新启动，启动器会自动补全）：")
                    + String.join(Lang.t("、"), missingLibs.subList(0, Math.min(3, missingLibs.size()))));
        }

        Path clientJar = null;
        for (int i = chain.size() - 1; i >= 0; i--) {
            String id = Json.str(chain.get(i), "id", "");
            Path jar = game.resolve("versions").resolve(id).resolve(id + ".jar");
            if (Files.isRegularFile(jar)) {
                clientJar = jar;
                break;
            }
        }
        if (clientJar == null) {
            // Copied instances may keep the original jar name inside the renamed version folder
            try (var list = Files.list(versionDir)) {
                clientJar = list.filter(Files::isRegularFile)
                        .filter(p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".jar"))
                        .sorted().findFirst().orElse(null);
            } catch (Exception ignored) {
            }
        }
        if (clientJar == null) throw new Exception(Lang.t("未找到客户端 jar，请先下载该版本"));
        classpath.add(clientJar);

        String mainClass = Json.str(merged, "mainClass", "");
        if (mainClass.isEmpty()) throw new Exception(Lang.t("版本 JSON 缺少主类"));
        String assetIndex = Json.str(Json.obj(merged.get("assetIndex")), "id", "legacy");
        String assetsDir = prepareAssetsRoot(game, assetIndex).toAbsolutePath().toString();
        String classpathStr = String.join(File.pathSeparator, classpath.stream().map(Path::toString).toList());
        // User jars or folders are prepended to the classpath
        String classpathHead = data.getInstance("ClasspathHead",
                data.get("LaunchAdvanceClasspathHead", ""));
        if (classpathHead != null && !classpathHead.isBlank()) {
            classpathStr = classpathHead.trim() + File.pathSeparator + classpathStr;
        }

        Data.Account account = data.account();
        if (account != null && "msa".equals(account.userType)) {
            // refresh token single-use; serialize per account so skin refresh cannot rotate it
            synchronized (account) {
                boolean overdue = account.expiresAt == 0 || System.currentTimeMillis() > account.expiresAt;
                boolean valid = true;
                if (overdue) {
                    try {
                        valid = MsAuth.validate(account.accessToken);
                    } catch (java.io.IOException net) {
                        // Network failure is not proof the token is invalid; keep it
                        data.log("无法验证微软登录状态，将沿用现有令牌：" + Log.describe(net));
                    } catch (Exception e) {
                        // A failed validation is not a valid token
                        valid = false;
                    }
                }
                if (!valid) {
                    try {
                        MsAuth.Result r = MsAuth.refresh(account.refreshToken, rotated -> {
                            account.refreshToken = rotated;
                            data.save();
                        });
                        account.accessToken = r.accessToken;
                        if (!r.refreshToken.isEmpty()) account.refreshToken = r.refreshToken;
                        account.expiresAt = r.expiresAt;
                        data.save();
                    } catch (Exception e) {
                        throw new Exception(Lang.t("微软登录已失效：") + e.getMessage(), e);
                    }
                }
            }
        }
        if (account != null && "legacy".equals(account.userType)
                && account.server != null && !account.server.isEmpty()) {
            try {
                Yggdrasil.ensureFresh(account);
            } catch (Yggdrasil.AuthException e) {
                throw new Exception(Lang.t("外置登录已失效：") + e.getMessage() + Lang.t("。请在「账户」里重新登录。"), e);
            } catch (java.io.IOException e) {
                throw new Exception(Lang.t("连接认证服务器失败：") + e.getMessage() + Lang.t("，请检查网络或代理设置。"), e);
            }
        }
        String username = account == null || account.name == null || account.name.isBlank()
                ? "Player" : account.name;
        String uuid = account == null || account.uuid == null || account.uuid.isEmpty()
                ? Data.offlineUuid(username) : account.uuid;
        uuid = uuid.replace("-", "");
        String accessToken = account != null && account.accessToken != null
                && !account.accessToken.isEmpty() ? account.accessToken : "0";
        String userType = account != null && account.userType != null && !account.userType.isEmpty()
                ? account.userType : (account != null && account.online ? "msa" : "legacy");
        boolean externalAuth = account != null && "legacy".equals(userType)
                && account.server != null && !account.server.isEmpty();
        String gameUserType = externalAuth ? "msa" : userType;
        if (account != null && "nide".equals(userType)
                && account.server != null && !account.server.isEmpty()) {
            gameUserType = "mojang";
        }
        int insRam = data.getInstanceInt("Ram", 0);
        int ramType = data.getInstanceInt("RamType", data.getInt("LaunchRamType", 0));
        int ram = Math.max(512, insRam > 0 ? insRam : data.getInt("LaunchRam", 4096));
        ram = Math.min(131072, ram);
        if (ramType == 0) {
            long totalMb = physicalMemoryMb();
            ram = (int) Math.max(2048, Math.min(8192, totalMb / 4));
            String loader = InstanceMeta.loader(instance);
            if (loader != null && !loader.isEmpty() && !"原版".equals(loader)) {
                ram = Math.min(12288, ram + 512);
            }
            ram = (int) (Math.round(ram / 512.0) * 512);
        }
        int initialRam = data.getInstanceInt("RamInitial", data.getInt("LaunchRamInitial", 0));
        initialRam = Math.max(0, Math.min(ram, initialRam));

        int winType = data.getInstanceInt("WindowType", -1);
        if (winType < 0) winType = data.getInt("LaunchWindowType", 1);
        int winW = (int) Json.parseNum(data.getInstance("WindowWidth",
                data.get("LaunchWindowWidth", "854")), 854);
        int winH = (int) Json.parseNum(data.getInstance("WindowHeight",
                data.get("LaunchWindowHeight", "480")), 480);
        boolean fullscreen = winType == 0;
        if (winType == 2) {
            winW = (int) Json.parseNum(data.get("Window.Width", "854"), 854);
            winH = (int) Json.parseNum(data.get("Window.Height", "600"), 600);
        } else if (winType == 4) {
            try {
                javafx.geometry.Rectangle2D bounds = javafx.stage.Screen.getPrimary().getVisualBounds();
                winW = (int) bounds.getWidth();
                winH = (int) bounds.getHeight();
            } catch (Throwable ignored) {
                winW = 1920;
                winH = 1080;
            }
        }
        winW = Math.max(320, Math.min(16384, winW));
        winH = Math.max(240, Math.min(16384, winH));
        boolean customResolution = (winType == 2 || winType == 3 || winType == 4)
                && winW > 0 && winH > 0;

        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("auth_player_name", username);
        vars.put("version_name", launchVersion);
        vars.put("game_directory", run.toAbsolutePath().toString());
        vars.put("assets_root", assetsDir);
        vars.put("game_assets", assetsDir);
        vars.put("assets_index_name", assetIndex);
        vars.put("auth_uuid", uuid);
        vars.put("auth_access_token", accessToken);
        vars.put("auth_session", "token:" + accessToken + ":" + uuid);
        vars.put("user_type", gameUserType);
        vars.put("version_type", "release");
        vars.put("user_properties", "{}");
        vars.put("clientid", "");
        vars.put("auth_xuid", "");
        vars.put("natives_directory", nativesDir.toAbsolutePath().toString());
        vars.put("launcher_name", "TCraftLauncher");
        vars.put("launcher_version", Build.VERSION);
        vars.put("classpath", classpathStr);
        vars.put("classpath_separator", File.pathSeparator);
        vars.put("library_directory", game.resolve("libraries").toAbsolutePath().toString());
        vars.put("resolution_width", String.valueOf(Math.max(1, winW)));
        vars.put("resolution_height", String.valueOf(Math.max(1, winH)));
        vars.put("quickPlayPath", run.resolve("TCL").resolve("quickplay.log").toAbsolutePath().toString());
        vars.put("quickPlaySingleplayer", "");
        vars.put("quickPlayMultiplayer", "");
        vars.put("quickPlayRealms", "");

        Map<String, Boolean> features = new java.util.HashMap<>();
        features.put("is_demo_user", false);
        features.put("has_custom_resolution", customResolution);
        features.put("has_quick_plays_support", false);
        features.put("is_quick_play_singleplayer", false);
        features.put("is_quick_play_multiplayer", false);
        features.put("is_quick_play_realms", false);

        boolean lockMemory = data.getBool("LaunchAdvanceLockMemory", false);
        int xms = lockMemory ? ram : (initialRam > 0 ? Math.min(initialRam, ram) : Math.max(256, ram / 4));
        List<String> cmd = new ArrayList<>();
        cmd.add(javaExe);
        // LWJGL3 needs the macOS main thread; LWJGL2's AWT path conflicts
        if ("osx".equals(osName()) && needsFirstThread(libs)) cmd.add("-XstartOnFirstThread");
        // Global default plus instance override; attach the agent only on supported renderers.
        // Download and validation happen in the visible launch stage and in background prefetch.
        // Never download 52MB synchronously while building the command.
        int globalRenderer = data.getInt("LaunchAdvanceRenderer", 0);
        int instanceRenderer = data.getInstanceInt("Renderer", RendererSettings.FOLLOW);
        int renderer = RendererSettings.effective(globalRenderer, instanceRenderer);
        if (RendererSettings.applies(renderer)) {
            Path agent = Mesa.path();
            String agentPath = agent.toAbsolutePath().toString();
            // A '=' in the path truncates the -javaagent argument, so skip it.
            // If the jar was removed after the check, fall back instead of pointing -javaagent at a missing file.
            if (agentPath.indexOf('=') >= 0) {
                data.log("渲染器组件路径含 '='，已跳过加载器：" + agentPath);
            } else if (!Mesa.ready(renderer)) {
                data.log("渲染器组件尚未就绪，已回退默认渲染器：" + agentPath);
            } else if (!java.nio.file.Files.isRegularFile(agent)) {
                data.log("渲染器组件在启动前已不可用，已回退默认渲染器：" + agentPath);
            } else {
                cmd.add("-javaagent:" + agentPath + "=" + RendererSettings.driver(renderer));
            }
        }
        cmd.add("-Xmx" + ram + "M");
        cmd.add("-Xms" + xms + "M");
        // Pre-touch the heap
        if (lockMemory) cmd.add("-XX:+AlwaysPreTouch");
        cmd.add("-Dfile.encoding=UTF-8");
        int javaMajor = Data.javaMajor(javaExe);
        int gcMode = data.getInstanceInt("GC", -1);
        if (gcMode < 0) gcMode = data.getInt("LaunchAdvanceGC", 4);
        switch (gcMode) {
            case 0 -> {
                if (javaMajor >= 15) cmd.add("-XX:+UseZGC");
                else cmd.add("-XX:+UseG1GC");
            }
            case 1 -> {
                // ZGenerational is deprecated on Java 24+
                if (javaMajor >= 23) {
                    cmd.add("-XX:+UseZGC");
                } else if (javaMajor >= 21) {
                    cmd.add("-XX:+UseZGC");
                    cmd.add("-XX:+ZGenerational");
                } else {
                    cmd.add("-XX:+UseG1GC");
                }
            }
            case 2 -> cmd.add("-XX:+UseG1GC");
            case 3 -> {   }
            default -> {
                cmd.add("-XX:+UseG1GC");
                cmd.add("-XX:+UnlockExperimentalVMOptions");
                cmd.add("-XX:G1NewSizePercent=20");
                cmd.add("-XX:G1ReservePercent=20");
                cmd.add("-XX:MaxGCPauseMillis=50");
                cmd.add("-XX:G1HeapRegionSize=32M");
            }
        }
        // 0 IPv4 first, 1 Java default, 2 IPv6 first
        switch (data.getInt("LaunchIpStack", 1)) {
            case 0 -> cmd.add("-Djava.net.preferIPv4Stack=true");
            case 2 -> {
                cmd.add("-Djava.net.preferIPv6Addresses=true");
                cmd.add("-Djava.net.preferIPv6Stack=true");
            }
            default -> { }
        }
        if (data.getBool("SystemHttpProxyForGame", false)) {
            cmd.addAll(data.proxyJvmArgs());
        }
        String brand = data.getInstance("Info", data.get("LaunchCustomInfo", "TCL"));
        if (brand == null || brand.isBlank()) brand = "TCraftLauncher";
        cmd.add("-Dminecraft.launcher.brand=" + subst(brand, vars));
        cmd.add("-Dminecraft.launcher.version=" + Build.VERSION);
        // Unique tag per launch so a restart recovers only this game's process.
        cmd.add(GameProcessTracker.newTag());

        if (account != null && "nide".equals(account.userType) && account.server != null && !account.server.isEmpty()) {
            Path nideJar = game.resolve("TCL").resolve("nide8auth.jar");
            ensureNideAgentJar(nideJar, account.server);
            cmd.add("-javaagent:" + nideJar.toAbsolutePath() + "=" + account.server);
        } else if (account != null && "legacy".equals(account.userType)
                && account.server != null && !account.server.isEmpty()) {
            Path authJar = game.resolve("TCL").resolve("authlib-injector.jar");
            ensureAuthlibInjectorJar(authJar);
            cmd.add("-Dauthlibinjector.side=client"); // Same argument order as nide8auth
            cmd.add("-javaagent:" + authJar.toAbsolutePath() + "=" + account.server);
        }
        String customTitle = data.getInstance("WindowTitle",
                data.get("InstanceWindowTitle", data.get("LaunchWindowTitle", "")));
        if (!customTitle.isEmpty()) cmd.add("-Dminecraft.window.title=" + subst(customTitle, vars));

        List<Object> jvmArgs = new ArrayList<>();
        for (Map<String, Object> j : chain) {
            Object arguments = j.get("arguments");
            if (arguments instanceof Map<?, ?> argsMap) {
                jvmArgs.addAll(Json.arr(Json.obj(argsMap).get("jvm")));
            }
        }
        // Point java.library.path at the natives folder
        Path javaNativeFolder = nativesDir;
        for (Object o : jvmArgs) {
            String value = o instanceof String s ? s : null;
            if (value == null && o instanceof Map<?, ?> m && Json.obj(m).get("value") instanceof String s2) value = s2;
            if (value == null || !value.startsWith("-Djava.library.path=")) continue;
            String p = value.substring("-Djava.library.path=".length()).replace("${natives_directory}", "");
            if (p.startsWith("/") || p.startsWith("\\")) {
                Path candidate = nativesDir.resolve(p.substring(1)).normalize();
                if (candidate.startsWith(nativesDir)) javaNativeFolder = candidate;
            }
            break;
        }
        if (!legacyNatives.isEmpty()) {
            cleanDir(javaNativeFolder);
            for (Path jar : legacyNatives) extractNatives(jar, javaNativeFolder);
        } else {
            Files.createDirectories(javaNativeFolder);
        }
        if (jvmArgs.isEmpty()) {
            cmd.add("-Djava.library.path=" + javaNativeFolder.toAbsolutePath());
            cmd.add("-cp");
            cmd.add(classpathStr);
        } else {
            List<String> resolvedJvm = safeJvmArgs(resolveArgs(jvmArgs, vars, features));
            resolvedJvm.add("-cp");
            resolvedJvm.add(classpathStr);
            resolvedJvm.add("-Djava.library.path=" + javaNativeFolder.toAbsolutePath());
            for (String arg : resolvedJvm) cmd.add(arg);
        }
        String extraJvm = data.getInstance("JvmArgs", data.get("InstanceJvmArgs", data.get("LaunchJvmArgs", "")));
        if (!extraJvm.isEmpty()) {
            for (String a : Shell.splitArgs(extraJvm)) cmd.add(subst(a, vars));
        }
        cmd.add(mainClass);

        String legacy = Json.str(merged, "minecraftArguments", "");
        List<Object> gameArgs = new ArrayList<>();
        for (Map<String, Object> j : chain) {
            List<Object> ga = Json.arr(Json.obj(j.get("arguments")).get("game"));
            gameArgs.addAll(ga);
        }
        if (!legacy.isEmpty()) {
            if (customResolution) {
                cmd.add("--width");
                cmd.add(String.valueOf(winW));
                cmd.add("--height");
                cmd.add(String.valueOf(winH));
            }
            for (String a : Shell.splitArgs(legacy)) cmd.add(subst(a, vars));
        } else {
            cmd.addAll(resolveArgs(gameArgs, vars, features));
        }
        if (fullscreen) cmd.add("--fullscreen");
        String extraGame = data.getInstance("GameArgs", data.get("LaunchGameArgs", ""));
        if (!extraGame.isEmpty()) {
            for (String a : Shell.splitArgs(extraGame)) cmd.add(subst(a, vars));
        }
        if (serverIp != null && !serverIp.trim().isEmpty()) {
            // IPv6 parsing lives in Servers.splitAddress
            String[] hp = Servers.splitAddress(serverIp);
            String host = hp[0];
            String port = hp[1].matches("\\d+") ? hp[1] : "";
            if (!port.isEmpty()) {
                try {
                    long p = Long.parseLong(port);
                    if (p <= 0 || p > 65535) port = "";
                } catch (NumberFormatException ignored) {
                    port = "";
                }
            }
            cmd.add("--server");
            cmd.add(host);
            if (!port.isEmpty()) {
                cmd.add("--port");
                cmd.add(port);
            }
            data.launchLog("直连服务器：" + serverIp);
        }

        String pre = data.getInstance("PreCommand", data.get("LaunchPreCommand", ""));
        if (!pre.isEmpty()) {
            Process preProcess = null;
            try {
                boolean win = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("windows");
                String shell = win ? "cmd.exe" : "/bin/sh";
                String arg = win ? "/c" : "-c";
                preProcess = new ProcessBuilder(shell, arg, pre).directory(run.toFile())
                        .redirectErrorStream(true).start();
                preCommandProcesses.add(preProcess);
                // Drain output to keep the pipe from blocking
                final Process drain = preProcess;
                Thread consumer = new Thread(() -> {
                    try (BufferedReader br = new BufferedReader(
                            new InputStreamReader(drain.getInputStream(), StandardCharsets.UTF_8))) {
                        while (br.readLine() != null) {
                        }
                    } catch (Exception ignored) {
                    }
                }, "TCL-PreCommand");
                consumer.setDaemon(true);
                consumer.start();
                if (data.getInstanceBool("PreCommandWait", data.getBool("LaunchPreCommandWait", true))) {
                    long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.MINUTES.toNanos(5);
                    while (preProcess.isAlive()) {
                        if (stop.getAsBoolean()) {
                            killTree(preProcess);
                            throw cancelException();
                        }
                        long remain = deadline - System.nanoTime();
                        if (remain <= 0) {
                            killTree(preProcess);
                            data.launchLog("启动前命令超过 5 分钟未结束，已强制结束：" + pre);
                            break;
                        }
                        try {
                            preProcess.waitFor(Math.min(200,
                                    java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(remain)),
                                    java.util.concurrent.TimeUnit.MILLISECONDS);
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                            killTree(preProcess);
                            throw cancelException();
                        }
                    }
                }
                // non-wait mode keeps the resident process; it stays registered for exit reclaim
                data.launchLog("已执行启动前命令：" + pre);
            } catch (java.util.concurrent.CancellationException cancelError) {
                if (preProcess != null && preProcess.isAlive()) killTree(preProcess);
                preCommandProcesses.remove(preProcess);
                throw cancelError;
            } catch (Exception e) {
                if (preProcess != null && preProcess.isAlive()) killTree(preProcess);
                preCommandProcesses.remove(preProcess);
                data.launchLog("启动前命令执行失败：" + e.getMessage());
            }
        }
        if (stop.getAsBoolean()) throw cancelException();

        boolean optimizeRam = data.getInstanceBool("OptimizeRam", data.getBool("LaunchOptimizeRam", true));
        if (optimizeRam) {
            // soft GC only when heap pressure is high; no fixed sleep on the launch path
            Memory.trim();
        }
        if (stop.getAsBoolean()) throw cancelException();
        markLaunching(run);
        ProcessBuilder builder = new ProcessBuilder(cmd);
        builder.directory(run.toFile());
        builder.redirectErrorStream(true);
        Process process = builder.start();
        // Remember the PID for direct lookup after restart; the tag is still checked in the command line.
        GameProcessTracker.remember(run, process.pid());
        try {
            if (onProcess != null) onProcess.accept(process);
        } catch (RuntimeException callbackError) {
            killTree(process);
            GameProcessTracker.forget(run);
            throw callbackError;
        }
        if (stop.getAsBoolean()) {
            killTree(process);
            GameProcessTracker.forget(run);
            throw cancelException();
        }
        data.launchLog("游戏目录：" + run);
        data.launchLog("已启动游戏进程，PID " + process.pid());
        data.log("启动游戏：" + launchVersion + "（PID " + process.pid() + "）");
        Thread reader = new Thread(() -> {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    data.launchLog(line);
                    if (onLog != null) {
                        try {
                            onLog.accept(line);
                        } catch (Exception ignored) {
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }, "TCL-GameLog");
        reader.setDaemon(true);
        reader.start();
        return process;
    }

    public static boolean waitForWindow(Process process, BooleanSupplier ready, BooleanSupplier cancelled) {
        if (process == null) return false;
        BooleanSupplier stop = cancelled == null ? () -> false : cancelled;
        BooleanSupplier logReady = ready == null ? () -> false : ready;
        long lastWindowCheck = System.nanoTime();
        while (process.isAlive()) {
            if (stop.getAsBoolean()) return false;
            if (logReady.getAsBoolean()) return true;
            long now = System.nanoTime();
            if (now - lastWindowCheck >= java.util.concurrent.TimeUnit.SECONDS.toNanos(1)) {
                lastWindowCheck = now;
                if (hasWindow(process.pid())) return true;
            }
            try {
                Thread.sleep(300);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    private static boolean hasWindow(long pid) {
        if (Shell.windows()) return windowsHasWindow(pid);
        if (Shell.mac()) return macHasWindow(pid);
        if (Shell.linux()) return linuxHasWindow(pid);
        return false;
    }

    private static boolean windowsHasWindow(long pid) {
        Process task = null;
        try {
            task = new ProcessBuilder("tasklist", "/FI", "PID eq " + pid,
                    "/FO", "CSV", "/NH", "/V").redirectErrorStream(true).start();
            if (!task.waitFor(1, java.util.concurrent.TimeUnit.SECONDS)) {
                task.destroyForcibly();
                return false;
            }
            String line;
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(task.getInputStream(), StandardCharsets.UTF_8))) {
                line = br.readLine();
            }
            if (line == null || !line.contains(",")) return false;
            String title = lastCsvField(line);
            return !title.isEmpty() && !"N/A".equalsIgnoreCase(title) && !"无".equals(title)
                    && !"暂缺".equals(title) && !"不可用".equals(title);
        } catch (Exception ignored) {
            return false;
        } finally {
            if (task != null && task.isAlive()) task.destroyForcibly();
        }
    }

    private static boolean macHasWindow(long pid) {
        String script = "tell application \"System Events\" to count windows of (first process whose unix id is "
                + pid + ")";
        String out = readCommand(new String[]{"/usr/bin/osascript", "-e", script}, 3000);
        try {
            return Integer.parseInt(out.trim()) > 0;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean linuxHasWindow(long pid) {
        String display = System.getenv("DISPLAY");
        if (display == null || display.isBlank()) return false;
        String xdo = readCommand(new String[]{"xdotool", "search", "--onlyvisible", "--pid",
                Long.toString(pid)}, 2500);
        for (String line : xdo.split("\n")) {
            if (line.trim().matches("[0-9]+")) return true;
        }
        String wm = readCommand(new String[]{"wmctrl", "-lp"}, 3000);
        String id = Long.toString(pid);
        for (String line : wm.split("\n")) {
            String[] cols = line.trim().split("\\s+");
            if (cols.length >= 3 && cols[2].equals(id)) return true;
        }
        return false;
    }

    private static String readCommand(String[] command, long timeoutMillis) {
        Process process = null;
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
            if (!process.waitFor(timeoutMillis, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                return "";
            }
            StringBuilder out = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (out.length() < 8192) out.append(line).append('\n');
                }
            }
            return out.toString().trim();
        } catch (Exception ignored) {
            return "";
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
        }
    }

    private static String lastCsvField(String line) {
        int end = line.lastIndexOf('"');
        if (end > 0) {
            int start = line.lastIndexOf('"', end - 1);
            if (start >= 0) return line.substring(start + 1, end).trim();
        }
        int comma = line.lastIndexOf(',');
        return comma >= 0 ? line.substring(comma + 1).replace("\"", "").trim() : "";
    }

    private static java.util.concurrent.CancellationException cancelException() {
        return new java.util.concurrent.CancellationException(Lang.t("已取消"));
    }

    private static void killTree(Process process) {
        if (process == null) return;
        try {
            process.descendants().forEach(handle -> {
                if (handle.isAlive()) handle.destroyForcibly();
            });
        } catch (Exception ignored) {
        }
        if (process.isAlive()) process.destroyForcibly();
    }

    static boolean rulesAllow(Map<String, Object> item) {
        return rulesAllow(item, java.util.Collections.emptyMap());
    }

    private static boolean rulesAllow(Map<String, Object> item, Map<String, Boolean> features) {
        List<Object> rules = Json.arr(item.get("rules"));
        if (rules.isEmpty()) return true;
        boolean allow = false;
        for (Object o : rules) {
            Map<String, Object> rule = Json.obj(o);
            Map<String, Object> os = Json.obj(rule.get("os"));
            String name = Json.str(os, "name", "");
            String arch = Json.str(os, "arch", "");
            boolean match = (name.isEmpty() || name.equals(osName()))
                    && (arch.isEmpty() || arch.equals(osArch()));
            Map<String, Object> ruleFeatures = Json.obj(rule.get("features"));
            if (match && !ruleFeatures.isEmpty()) {
                for (Map.Entry<String, Object> fe : ruleFeatures.entrySet()) {
                    boolean want = Boolean.parseBoolean(String.valueOf(fe.getValue()));
                    boolean actual = Boolean.TRUE.equals(features.get(fe.getKey()));
                    if (want != actual) {
                        match = false;
                        break;
                    }
                }
            }
            if (match) allow = "allow".equals(Json.str(rule, "action", "allow"));
        }
        return allow;
    }

    private static String osName() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        if (os.contains("windows")) return "windows";
        if (os.contains("mac") || os.contains("darwin")) return "osx";
        if (os.contains("linux")) return "linux";
        return "";
    }

    private static String osArch() {
        String a = System.getProperty("os.arch", "").toLowerCase(java.util.Locale.ROOT);
        if (a.contains("aarch64") || a.contains("arm64")) return "arm64";
        if (a.contains("64")) return "x86_64";
        return "x86";
    }

    private static boolean is64Bit() {
        return !"x86".equals(osArch());
    }

    private static boolean needsFirstThread(Map<String, Map<String, Object>> libs) {
        boolean lwjgl2 = false;
        boolean lwjgl3 = false;
        for (String name : libs.keySet()) {
            if (name.startsWith("org.lwjgl.lwjgl:")) lwjgl2 = true;
            else if (name.startsWith("org.lwjgl:")) lwjgl3 = true;
        }
        return !lwjgl2 || lwjgl3;
    }

    private static List<String> resolveArgs(List<Object> list, Map<String, String> vars,
                                            Map<String, Boolean> features) {
        List<String> out = new ArrayList<>();
        for (Object o : list) {
            if (o instanceof String s) {
                out.add(subst(s, vars));
            } else if (o instanceof Map<?, ?> map) {
                Map<String, Object> arg = Json.obj(map);
                if (!rulesAllow(arg, features)) continue;
                Object value = arg.get("value");
                if (value instanceof String s) out.add(subst(s, vars));
                else if (value instanceof List<?> values) {
                    for (Object v : values) if (v != null) out.add(subst(String.valueOf(v), vars));
                }
            }
        }
        return out;
    }

    static boolean nativeArtifactMatches(String libName, List<String> allNames) {
        int i = libName.indexOf(":natives-");
        if (i < 0) return true;
        String tail = libName.substring(i + ":natives-".length()).toLowerCase(java.util.Locale.ROOT);
        boolean arm = osArch().equals("arm64");
        boolean variantArm = tail.endsWith("-arm64") || tail.endsWith("arm64");
        boolean winOs = osName().equals("windows");
        boolean macOs = osName().equals("osx");
        boolean linOs = osName().equals("linux");
        boolean winVariant = tail.startsWith("windows");
        boolean macVariant = tail.startsWith("macos") || tail.startsWith("osx");
        boolean linVariant = tail.startsWith("linux");
        if (!((winOs && winVariant) || (macOs && macVariant) || (linOs && linVariant))) return false;
        if (arm) {
            // Exclude other variants when an arm64 build exists
            String key = libName.substring(0, i);
            if (!variantArm) {
                for (String other : allNames) {
                    if (!other.startsWith(key + ":")) continue;
                    String ot = other.substring(other.indexOf(":natives-") + ":natives-".length())
                            .toLowerCase(java.util.Locale.ROOT);
                    if (ot.endsWith("-arm64") || ot.endsWith("arm64")) return false;
                }
            }
        } else if (variantArm) {
            return false;
        }
        return true;
    }

    private static void cleanDir(Path dir) {
        try {
            Files.createDirectories(dir);
            try (var stream = Files.list(dir)) {
                for (Path p : (Iterable<Path>) stream::iterator) {
                    Files.deleteIfExists(p);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static final java.util.regex.Pattern ASSET_HASH_40 =
            java.util.regex.Pattern.compile("[0-9a-f]{40}");

    private static Path prepareAssetsRoot(Path game, String assetId) {
        Path assets = game.resolve("assets");
        // assetId comes from version JSON and is joined into paths; reject separators and dots
        if (assetId == null || !assetId.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,127}")) {
            Data.get().log("资源索引 id 不合法，已忽略：" + assetId);
            return assets;
        }
        Path indexFile = assets.resolve("indexes").resolve(assetId + ".json");
        if (!Files.isRegularFile(indexFile)) return assets;
        try {
            String text;
            try (java.io.InputStream in = Files.newInputStream(indexFile)) {
                text = new String(Io.read(in, 10L * 1024 * 1024), StandardCharsets.UTF_8);
            }
            Map<String, Object> index = Json.obj(Json.parse(text));
            boolean virtual = Json.bool(index, "virtual", false);
            boolean mapToResources = Json.bool(index, "map_to_resources", false);
            if (!virtual && !mapToResources) return assets;
            Path target = mapToResources ? game.resolve("resources") : assets.resolve("virtual").resolve(assetId);
            Path targetNorm = target.normalize();
            Map<String, Object> objects = Json.obj(index, "objects");
            for (Map.Entry<String, Object> e : objects.entrySet()) {
                Map<String, Object> obj = Json.obj(e.getValue());
                String hash = Json.str(obj, "hash", "");
                if (!ASSET_HASH_40.matcher(hash).matches()) {
                    Data.get().log("资源索引条目哈希不合法，已跳过：" + e.getKey());
                    continue;
                }
                Path source = assets.resolve("objects").resolve(hash.substring(0, 2)).resolve(hash);
                Path dest = targetNorm.resolve(e.getKey()).normalize();
                if (!dest.startsWith(targetNorm)) {
                    Data.get().log("资源索引条目路径越界，已跳过：" + e.getKey());
                    continue;
                }
                if (!Files.isRegularFile(source) || Files.isRegularFile(dest)) continue;
                Files.createDirectories(dest.getParent());
                Files.copy(source, dest);
            }
            return target;
        } catch (Exception e) {
            return assets;
        }
    }

    private static String subst(String s, Map<String, String> vars) {
        String out = s;
        for (Map.Entry<String, String> e : vars.entrySet()) {
            out = out.replace("${" + e.getKey() + "}", e.getValue());
        }
        return out;
    }

    private static String nameToPath(String name) {
        if (name == null || name.isEmpty()) return "";
        String[] parts = name.split(":");
        if (parts.length < 3) return name.replace(':', '/');
        String group = parts[0].replace('.', '/');
        String artifact = parts[1];
        String version = parts[2];
        String classifier = parts.length > 3 ? "-" + parts[3] : "";
        return group + "/" + artifact + "/" + version + "/" + artifact + "-" + version + classifier + ".jar";
    }

    // JVM args from version JSON are untrusted; allow only normal launch options
    private static List<String> safeJvmArgs(List<String> args) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            if (arg == null || arg.isEmpty()) continue;
            String lower = arg.toLowerCase(java.util.Locale.ROOT);
            if (lower.equals("-cp") || lower.equals("-classpath") || lower.equals("--class-path")) {
                i++;
                continue;
            }
            if (lower.equals("--module-path") || lower.equals("--upgrade-module-path")
                    || lower.equals("--patch-module")) {
                i++;
                continue;
            }
            if (lower.startsWith("-cp=") || lower.startsWith("-classpath=")
                    || lower.startsWith("--class-path=")) {
                continue;
            }
            if (lower.equals("-jar") || lower.startsWith("-javaagent:") || lower.startsWith("-agentlib:")
                    || lower.startsWith("-agentpath:") || lower.startsWith("-xrunjdwp")
                    || lower.startsWith("-xbootclasspath") || lower.startsWith("-xx:onerror")
                    || lower.startsWith("-xx:onoutofmemoryerror")
                    || lower.startsWith("--module-path") || lower.startsWith("--upgrade-module-path")
                    || lower.startsWith("--patch-module")
                    || lower.startsWith("-xx:heapdumppath") || lower.startsWith("-xx:errorfile")
                    || lower.startsWith("-xx:sharedarchivefile") || lower.startsWith("-xx:archiveclassesat")
                    || lower.startsWith("-xx:startflightrecording") || lower.startsWith("-xx:+unlockdiagnostic")
                    || lower.startsWith("-djava.library.path=") || lower.startsWith("-djava.system.class.loader=")
                    || lower.startsWith("-djava.security.manager") || lower.startsWith("-djava.endorsed.dirs=")
                    || lower.startsWith("-djava.ext.dirs=") || lower.startsWith("-djava.class.path=")
                    || lower.startsWith("-dsun.boot.class.path=")
                    || lower.startsWith("-djava.security.properties=")
                    || lower.startsWith("-djava.security.policy=")
                    || unsafeSystemProperty(lower)) {
                continue;
            }
            out.add(arg);
        }
        return out;
    }

    // Version JSON must not redirect proxies, trust stores, logging or user paths
    private static boolean unsafeSystemProperty(String lower) {
        if (!lower.startsWith("-d")) return false;
        String key = lower.substring(2);
        for (String prefix : new String[]{
                "java.security.", "javax.net.ssl.", "http.proxy", "https.proxy", "socksproxy",
                "java.home", "user.home", "user.dir", "java.io.tmpdir", "java.util.logging.config",
                "log4j.configuration", "log4j2.configuration", "logging.config", "jmxremote",
                "com.sun.management.", "sun.boot.class.path"}) {
            if (key.startsWith(prefix)) return true;
        }
        return false;
    }

    private static void extractNatives(Path jar, Path dir) throws Exception {
        Path base = dir.toAbsolutePath().normalize();
        Files.createDirectories(base);
        long total = 0;
        int count = 0;
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(jar))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++count > 4096) throw new Exception(Lang.t("natives 压缩包条目过多"));
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                if (name.contains("/") || name.contains("\\")) continue;
                if (!name.endsWith(".dll") && !name.endsWith(".so") && !name.endsWith(".dylib")
                        && !name.endsWith(".jnilib")) continue;
                Path out = base.resolve(name).normalize();
                if (!out.startsWith(base)) throw new Exception(Lang.t("natives 压缩包含非法路径：") + name);
                try (java.io.OutputStream os = Files.newOutputStream(out,
                        java.nio.file.StandardOpenOption.CREATE,
                        java.nio.file.StandardOpenOption.TRUNCATE_EXISTING)) {
                    total += Io.copy(zip, os, 256L * 1024 * 1024 - total);
                }
            }
        }
    }

    private static void ensureNideAgentJar(Path jar, String serverCode) throws Exception {
        String jarHash = "";
        try {
            String text = Downloader.getText(Yggdrasil.MC_USER_AUTH + serverCode);
            jarHash = Json.str(Json.obj(Json.parse(text)), "jarHash", "")
                    .toLowerCase(java.util.Locale.ROOT);
        } catch (Exception e) {
            if (Files.isRegularFile(jar)) {
                Data.get().log("获取统一通行证下载信息失败，使用本地 jar：" + Log.describe(e));
                return;
            }
            throw new Exception(Lang.t("获取统一通行证下载信息失败：") + e.getMessage());
        }
        // Without a checksum only use the local cache, never fetch unverified code
        if (jarHash.isEmpty()) {
            if (Files.isRegularFile(jar)) return;
            throw new Exception(Lang.t("统一通行证缺少校验值"));
        }
        if (Files.isRegularFile(jar) && sha1Of(jar).equalsIgnoreCase(jarHash)) return;
        try {
            Modrinth.downloadUrl(null, Yggdrasil.MC_USER_LOGIN + "index/jar", jar, jarHash);
        } catch (Exception e) {
            if (Files.isRegularFile(jar)) {
                Data.get().log("统一通行证 jar 下载失败，使用本地旧版本：" + Log.describe(e));
                return;
            }
            throw new Exception(Lang.t("下载统一通行证运行时失败：") + e.getMessage());
        }
    }

    private static void ensureAuthlibInjectorJar(Path jar) throws Exception {
        String text;
        try {
            text = Downloader.getText(
                    "https://bmclapi2.bangbang93.com/mirrors/authlib-injector/artifact/latest.json",
                    "https://authlib-injector.yushi.moe/artifact/latest.json");
        } catch (Exception e) {
            if (Files.isRegularFile(jar)) return;
            throw e;
        }
        // Newer metadata keeps artifact fields at top level with checksums.sha256;
        // older responses nest them under `artifact` and may only provide SHA-1
        Map<String, Object> root = Json.obj(Json.parse(text));
        Map<String, Object> artifact = root.get("artifact") instanceof Map
                ? Json.obj(root.get("artifact"))
                : root;
        Map<String, Object> checksums = artifact.get("checksums") instanceof Map
                ? Json.obj(artifact.get("checksums"))
                : Map.of();
        String sha256 = Json.str(checksums, "sha256", "").toLowerCase(java.util.Locale.ROOT);
        String sha1 = Json.str(checksums, "sha1", "").toLowerCase(java.util.Locale.ROOT);
        String expected = !sha256.isEmpty() ? sha256 : sha1;
        String url = Json.str(artifact, "download_url", Json.str(artifact, "downloadUrl", ""));
        if (expected.isEmpty()) {
            if (Files.isRegularFile(jar)) return;
            throw new Exception(Lang.t("authlib-injector 缺少校验值"));
        }
        if (Files.isRegularFile(jar) && (expected.length() == 64
                ? sha256Of(jar).equals(expected)
                : sha1Of(jar).equals(expected))) {
            return;
        }
        if (url.isEmpty()) {
            if (Files.isRegularFile(jar)) return;
            throw new Exception(Lang.t("获取 authlib-injector 下载地址失败"));
        }
        try {
            Modrinth.downloadUrl(null, url, jar, expected);
        } catch (Exception mirrorError) {
            String official = url.replace(
                    "https://bmclapi2.bangbang93.com/mirrors/authlib-injector",
                    "https://authlib-injector.yushi.moe");
            if (official.equals(url)) throw mirrorError;
            // BMCL authlib occasionally drops; fall back to official
            Files.deleteIfExists(jar);
            Files.deleteIfExists(jar.resolveSibling(jar.getFileName() + ".part"));
            Modrinth.downloadUrl(null, official, jar, expected);
        }
    }

    static String sha1Of(Path file) throws Exception {
        return digestOf(file, "SHA-1");
    }

    static String sha256Of(Path file) throws Exception {
        return digestOf(file, "SHA-256");
    }

    private static String digestOf(Path file, String algorithm) throws Exception {
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance(algorithm);
        try (java.io.InputStream in = Files.newInputStream(file)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) digest.update(buf, 0, n);
        }
        return java.util.HexFormat.of().formatHex(digest.digest());
    }
}
