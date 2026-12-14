package tcraft;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.util.Duration;
import tcraft.api.CommandContext;
import tcraft.api.PageView;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

// api 2 declarative portable plugin runtime: validation, template render and actions
public final class Portable {

    public static final int PORTABLE_API = 2;

    static final long ZIP_MAX_BYTES = 2_097_152L;
    static final long UNPACK_MAX_BYTES = 2_097_152L;
    static final int MAX_ENTRIES = 256;
    static final long PAGE_JSON_MAX = 65_536L;
    static final long IMAGE_MAX = 524_288L;
    static final int STRING_MAX = 2000;
    static final int WIDGETS_PER_PAGE = 200;
    static final int MAX_DEPTH = 5;
    static final long STORE_MAX_BYTES = 65_536L;
    static final int HTTP_CONNECT_TIMEOUT = 8;
    static final int HTTP_READ_TIMEOUT = 15;
    static final long HTTP_BODY_MAX = 512L * 1024;
    static final int HTTP_MAX_REDIRECTS = 3;
    static final int MAX_PAGES = 8;
    static final int MAX_COMMANDS = 16;
    static final int MAX_LIST_ITEMS = 50;

    private static final Set<String> PERMISSIONS = new HashSet<>(Arrays.asList(
            "network", "storage", "clipboard", "openlink", "toast"));
    private static final Set<String> WIDGET_TYPES = new HashSet<>(Arrays.asList(
            "heading", "text", "card", "stats", "list", "buttons", "image", "input", "divider", "space"));
    private static final Set<String> ACTION_TYPES = new HashSet<>(Arrays.asList(
            "toast", "copy", "open", "goto", "refresh", "store.set", "store.clear", "http"));
    private static final Set<String> ALLOWED_EXTS = new HashSet<>(Arrays.asList(
            "json", "png", "jpg", "jpeg", "webp", "gif", "txt"));
    private static final Set<String> IMAGE_EXTS = new HashSet<>(Arrays.asList(
            "png", "jpg", "jpeg", "webp", "gif"));
    private static final Set<String> EXECUTABLE_EXTS = new HashSet<>(Arrays.asList(
            "jar", "class", "exe", "dll", "so", "bat", "sh", "cmd", "apk", "dex"));
    private static final Pattern ID_PATTERN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{1,63}");
    private static final Pattern PAGE_ID_PATTERN = Pattern.compile("[a-z0-9][a-z0-9._-]{0,31}");
    private static final Pattern CMD_NAME_PATTERN = Pattern.compile("[a-z0-9][a-z0-9._-]{0,63}");
    private static final Pattern INPUT_ID_PATTERN = Pattern.compile("[a-z0-9_]{1,32}");
    private static final Pattern TEMPLATE = Pattern.compile("\\{\\{([^}]+)\\}\\}");

    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(java.time.Duration.ofSeconds(HTTP_CONNECT_TIMEOUT))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private Portable() {
    }

    // manifest page reference parsed from plugin.json
    public static final class PageRef {
        public String id;
        public Object title;
        public String file;
    }

    // manifest command reference parsed from plugin.json
    public static final class CommandRef {
        public String name;
        public Object description;
        public Map<String, Object> action;
    }

    // validated package: manifest plus normalized package files
    public static final class PackageData {
        public final Plugins.Manifest manifest;
        public final Map<String, byte[]> files;

        PackageData(Plugins.Manifest manifest, Map<String, byte[]> files) {
            this.manifest = manifest;
            this.files = files;
        }
    }

    // per-plugin runtime state; timers are stopped on detach
    static final class Runtime {
        final Plugins.LoadedPlugin lp;
        final Map<String, PageRuntime> pages = new LinkedHashMap<>();
        Properties store;

        Runtime(Plugins.LoadedPlugin lp) {
            this.lp = lp;
            this.store = loadStore(lp.manifest.id);
        }
    }

    // per-page runtime state: source payload, input values and refresh timer
    static final class PageRuntime {
        String pageId = "";
        String sourceUrl = "";
        int refreshSec;
        Object sourceData;
        String body = "";
        boolean sourceError;
        final Map<String, String> inputs = new LinkedHashMap<>();
        Timeline timer;
        VBox root;
    }

    // public static validation entry usable without JavaFX startup
    public static PackageData validatePackage(Path zip) throws IOException {
        Map<String, byte[]> files = readZipFiles(zip);
        Plugins.Manifest m = parseManifest(files);
        validateManifest(m, files);
        return new PackageData(m, files);
    }

    static Map<String, byte[]> readZipFiles(Path zip) throws IOException {
        if (!Files.isRegularFile(zip)) throw new IOException(Lang.t("压缩包内没有 plugin.json"));
        long size = Files.size(zip);
        if (size > ZIP_MAX_BYTES) throw new IOException(Lang.t("插件包超过 2MB 上限"));
        Map<String, byte[]> files = new LinkedHashMap<>();
        long unpacked = 0;
        try (ZipFile zf = new ZipFile(zip.toFile())) {
            String prefix = commonPrefix(zf);
            var en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                String name = normalize(e.getName(), prefix);
                if (name.isEmpty()) continue;
                checkEntryName(name);
                if (files.containsKey(name)) throw new IOException(Lang.t("插件包包含不允许的文件类型"));
                byte[] bytes;
                try (InputStream in = zf.getInputStream(e)) {
                    bytes = Io.read(in, UNPACK_MAX_BYTES);
                }
                unpacked += bytes.length;
                if (unpacked > UNPACK_MAX_BYTES) throw new IOException(Lang.t("解压后超过 2MB 上限"));
                files.put(name, bytes);
            }
        }
        if (files.size() > MAX_ENTRIES) throw new IOException(Lang.t("插件包文件过多"));
        if (!files.containsKey("plugin.json")) throw new IOException(Lang.t("压缩包内没有 plugin.json"));
        return files;
    }

    static Map<String, byte[]> readDirFiles(Path dir) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        List<Path> stack = new ArrayList<>();
        stack.add(dir);
        long unpacked = 0;
        while (!stack.isEmpty()) {
            Path cur = stack.remove(stack.size() - 1);
            try (var ds = Files.newDirectoryStream(cur)) {
                for (Path p : ds) {
                    if (Files.isDirectory(p)) {
                        stack.add(p);
                        continue;
                    }
                    String rel = dir.relativize(p).toString().replace('\\', '/');
                    checkEntryName(rel);
                    if (files.containsKey(rel)) throw new IOException(Lang.t("插件包包含不允许的文件类型"));
                    byte[] bytes = Files.readAllBytes(p);
                    unpacked += bytes.length;
                    if (unpacked > UNPACK_MAX_BYTES) throw new IOException(Lang.t("解压后超过 2MB 上限"));
                    files.put(rel, bytes);
                }
            }
        }
        if (files.size() > MAX_ENTRIES) throw new IOException(Lang.t("插件包文件过多"));
        return files;
    }

    static Plugins.Manifest parseManifest(Map<String, byte[]> files) throws IOException {
        byte[] raw = files.get("plugin.json");
        if (raw == null) throw new IOException(Lang.t("压缩包内没有 plugin.json"));
        return parseManifest(new String(raw, StandardCharsets.UTF_8));
    }

    static Plugins.Manifest parseManifest(String text) throws IOException {
        Map<String, Object> root = Json.obj(Json.parse(text));
        Plugins.Manifest m = new Plugins.Manifest();
        m.id = Json.str(root, "id", "").trim();
        m.name = resolve(root.get("name")).trim();
        m.version = Json.str(root, "version", "").trim();
        String author = Json.str(root, "author", "").trim();
        m.author = author.isEmpty() ? "TCraftLauncher 开发组" : author;
        m.description = resolve(root.get("description")).trim();
        m.icon = Json.str(root, "icon", "").trim();
        m.website = Json.str(root, "website", "").trim();
        m.main = Json.str(root, "main", "").trim();
        m.hasMain = root.containsKey("main");
        Object api = root.get("api");
        m.api = api instanceof Number ? ((Number) api).intValue() : 1;
        for (Object o : Json.arr(root.get("permissions"))) {
            String perm = String.valueOf(o).trim();
            if (!perm.isEmpty() && !m.permissions.contains(perm)) m.permissions.add(perm);
        }
        for (Object o : Json.arr(root.get("pages"))) {
            Map<String, Object> p = Json.obj(o);
            PageRef ref = new PageRef();
            ref.id = Json.str(p, "id", "").trim();
            ref.title = p.get("title");
            ref.file = Json.str(p, "file", "").trim();
            m.pages.add(ref);
        }
        for (Object o : Json.arr(root.get("commands"))) {
            Map<String, Object> c = Json.obj(o);
            CommandRef cmd = new CommandRef();
            cmd.name = Json.str(c, "name", "").trim();
            cmd.description = c.get("description");
            cmd.action = Json.obj(c.get("action"));
            m.commands.add(cmd);
        }
        return m;
    }

    static void validateManifest(Plugins.Manifest m, Map<String, byte[]> files) throws IOException {
        if (m.api != PORTABLE_API) throw new IOException(Lang.t("页面格式无效"));
        if (m.hasMain) throw new IOException(Lang.t("页面格式无效"));
        if (m.id.isEmpty() || !ID_PATTERN.matcher(m.id).matches()) {
            throw new IOException(Lang.t("插件 id 只允许字母、数字、点、下划线与短横线，长度 2-64：") + m.id);
        }
        if (resolve(m.name).isEmpty()) throw new IOException(Lang.t("plugin.json 缺少 name"));
        if (m.version.isEmpty()) throw new IOException(Lang.t("plugin.json 缺少 version"));
        for (String perm : m.permissions) {
            if (!PERMISSIONS.contains(perm)) throw new IOException(Lang.t("未声明权限：") + perm);
        }
        if (m.pages.size() < 1 || m.pages.size() > MAX_PAGES) {
            throw new IOException(Lang.t("页面格式无效"));
        }
        if (m.commands.size() > MAX_COMMANDS) throw new IOException(Lang.t("页面格式无效"));
        Set<String> pageIds = new HashSet<>();
        for (PageRef ref : m.pages) {
            if (!PAGE_ID_PATTERN.matcher(ref.id).matches()) throw new IOException(Lang.t("页面格式无效"));
            if (!pageIds.add(ref.id)) throw new IOException(Lang.t("页面格式无效"));
            if (ref.file.isEmpty()) throw new IOException(Lang.t("页面文件缺失"));
            if (files != null) {
                byte[] raw = files.get(ref.file);
                if (raw == null) throw new IOException(Lang.t("页面文件缺失") + "：" + ref.file);
                if (raw.length > PAGE_JSON_MAX) throw new IOException(Lang.t("页面格式无效"));
                Object page;
                try {
                    page = Json.parse(new String(raw, StandardCharsets.UTF_8));
                } catch (Exception e) {
                    throw new IOException(Lang.t("页面格式无效") + "：" + ref.file);
                }
                validatePage(Json.obj(page), files, m.permissions, 1);
            }
        }
        Set<String> cmdNames = new HashSet<>();
        for (CommandRef cmd : m.commands) {
            if (!CMD_NAME_PATTERN.matcher(cmd.name).matches()) throw new IOException(Lang.t("页面格式无效"));
            if (!cmdNames.add(cmd.name)) throw new IOException(Lang.t("页面格式无效"));
            validateAction(cmd.action, m.permissions);
        }
    }

    private static void validatePage(Map<String, Object> page, Map<String, byte[]> files,
                                     List<String> permissions, int depth) throws IOException {
        if (depth > MAX_DEPTH) throw new IOException(Lang.t("页面格式无效"));
        Object source = page.get("source");
        if (source instanceof Map) {
            String url = Json.str(Json.obj(source), "url", "");
            requirePermission(permissions, "network");
            checkHttpUrl(url);
        }
        double refresh = Json.num(page, "refresh", 0);
        if (refresh != 0 && refresh < 60) throw new IOException(Lang.t("页面格式无效"));
        List<Object> widgets = Json.arr(page.get("widgets"));
        if (widgets.isEmpty()) throw new IOException(Lang.t("页面格式无效"));
        if (widgets.size() > WIDGETS_PER_PAGE) throw new IOException(Lang.t("页面格式无效"));
        if (depth == 1 && countWidgets(widgets) > WIDGETS_PER_PAGE) throw new IOException(Lang.t("页面格式无效"));
        for (Object w : widgets) validateWidget(Json.obj(w), files, permissions, depth);
    }

    // cap the whole page, not just a single widget array
    private static int countWidgets(List<Object> widgets) {
        int count = 0;
        for (Object o : widgets) {
            count++;
            count += countWidgets(Json.arr(Json.obj(o).get("widgets")));
        }
        return count;
    }

    private static void validateWidget(Map<String, Object> w, Map<String, byte[]> files,
                                       List<String> permissions, int depth) throws IOException {
        String type = Json.str(w, "type", "");
        if (!WIDGET_TYPES.contains(type)) throw new IOException(Lang.t("不允许的动作：") + type);
        switch (type) {
            case "heading" -> {
                checkString(l10n(w, "text", ""));
                checkString(l10n(w, "subtitle", ""));
            }
            case "text" -> {
                checkString(l10n(w, "text", ""));
                String tone = Json.str(w, "tone", "normal");
                if (!Arrays.asList("normal", "muted", "accent", "danger").contains(tone)) {
                    throw new IOException(Lang.t("页面格式无效"));
                }
                double size = Json.num(w, "size", 13);
                if (size < 11 || size > 24) throw new IOException(Lang.t("页面格式无效"));
            }
            case "card" -> {
                checkString(l10n(w, "title", ""));
                validatePage(w, files, permissions, depth + 1);
            }
            case "stats" -> {
                List<Object> items = Json.arr(w.get("items"));
                if (items.size() > 6) throw new IOException(Lang.t("页面格式无效"));
                for (Object o : items) {
                    Map<String, Object> it = Json.obj(o);
                    checkString(l10n(it, "label", ""));
                    checkString(l10n(it, "value", ""));
                }
            }
            case "list" -> {
                String source = Json.str(w, "source", "");
                if (!source.startsWith("source.")) throw new IOException(Lang.t("页面格式无效"));
                Map<String, Object> item = Json.obj(w.get("item"));
                checkString(l10n(item, "title", ""));
                checkString(l10n(item, "subtitle", ""));
                checkString(l10n(item, "badge", ""));
            }
            case "buttons" -> {
                List<Object> items = Json.arr(w.get("items"));
                for (Object o : items) {
                    Map<String, Object> it = Json.obj(o);
                    checkString(l10n(it, "label", ""));
                    String style = Json.str(it, "style", "normal");
                    if (!Arrays.asList("normal", "primary", "danger").contains(style)) {
                        throw new IOException(Lang.t("页面格式无效"));
                    }
                    validateAction(Json.obj(it.get("action")), permissions);
                }
            }
            case "image" -> {
                String src = Json.str(w, "src", "");
                checkString(src);
                checkImageFile(src, files);
                double height = Json.num(w, "height", 120);
                if (height < 40 || height > 240) throw new IOException(Lang.t("页面格式无效"));
            }
            case "input" -> {
                String id = Json.str(w, "id", "");
                if (!INPUT_ID_PATTERN.matcher(id).matches()) throw new IOException(Lang.t("页面格式无效"));
                checkString(l10n(w, "hint", ""));
                checkString(l10n(w, "initial", ""));
                Map<String, Object> submit = Json.obj(w.get("submit"));
                if (!submit.isEmpty()) validateAction(submit, permissions);
            }
            case "divider" -> {
                // no fields
            }
            case "space" -> {
                double height = Json.num(w, "height", 12);
                if (height < 4 || height > 40) throw new IOException(Lang.t("页面格式无效"));
            }
            default -> throw new IOException(Lang.t("不允许的动作：") + type);
        }
    }

    private static void validateAction(Map<String, Object> action, List<String> permissions) throws IOException {
        String type = Json.str(action, "type", "");
        if (!ACTION_TYPES.contains(type)) throw new IOException(Lang.t("不允许的动作：") + type);
        switch (type) {
            case "toast" -> {
                requirePermission(permissions, "toast");
                checkString(l10n(action, "text", ""));
                checkString(l10n(action, "title", ""));
            }
            case "copy" -> {
                requirePermission(permissions, "clipboard");
                checkString(l10n(action, "text", ""));
            }
            case "open" -> {
                requirePermission(permissions, "openlink");
                checkHttpUrl(Json.str(action, "url", ""));
            }
            case "goto" -> checkString(Json.str(action, "page", ""));
            case "refresh" -> checkString(Json.str(action, "page", ""));
            case "store.set" -> {
                requirePermission(permissions, "storage");
                if (Json.str(action, "key", "").isEmpty()) throw new IOException(Lang.t("页面格式无效"));
                checkString(Json.str(action, "value", ""));
            }
            case "store.clear" -> requirePermission(permissions, "storage");
            case "http" -> {
                requirePermission(permissions, "network");
                checkHttpUrl(Json.str(action, "url", ""));
                String method = Json.str(action, "method", "GET");
                if (!Arrays.asList("GET", "POST").contains(method)) throw new IOException(Lang.t("页面格式无效"));
                if (!Json.str(action, "store", "").isEmpty()) requirePermission(permissions, "storage");
                checkString(Json.str(action, "body", ""));
            }
            default -> throw new IOException(Lang.t("不允许的动作：") + type);
        }
    }

    private static void requirePermission(List<String> permissions, String perm) throws IOException {
        if (!permissions.contains(perm)) throw new IOException(Lang.t("未声明权限：") + perm);
    }

    private static void checkHttpUrl(String url) throws IOException {
        if (url == null || url.isEmpty()) throw new IOException(Lang.t("不允许的地址"));
        try {
            URI uri = URI.create(url);
            String scheme = uri.getScheme();
            if (uri.getUserInfo() != null || uri.getHost() == null || uri.getHost().isBlank()
                    || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
                throw new IOException(Lang.t("不允许的地址"));
            }
        } catch (IllegalArgumentException e) {
            throw new IOException(Lang.t("不允许的地址"));
        }
    }

    private static void checkImageFile(String src, Map<String, byte[]> files) throws IOException {
        String ext = ext(src);
        if (!IMAGE_EXTS.contains(ext)) throw new IOException(Lang.t("插件包包含不允许的文件类型"));
        if (files == null) return;
        byte[] raw = files.get(src);
        if (raw == null) throw new IOException(Lang.t("页面文件缺失") + "：" + src);
        if (raw.length > IMAGE_MAX) throw new IOException(Lang.t("插件包包含不允许的文件类型"));
    }

    private static void checkString(String s) throws IOException {
        if (s != null && s.length() > STRING_MAX) throw new IOException(Lang.t("页面格式无效"));
    }

    private static void checkEntryName(String name) throws IOException {
        if (name.startsWith("/") || name.contains("\\") || name.contains("..")) {
            throw new IOException(Lang.t("插件包包含不允许的文件类型"));
        }
        String ext = ext(name);
        if (EXECUTABLE_EXTS.contains(ext)) throw new IOException(Lang.t("插件包包含不允许的文件类型"));
        if (!ALLOWED_EXTS.contains(ext)) throw new IOException(Lang.t("插件包包含不允许的文件类型"));
    }

    private static String ext(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
    }

    private static String commonPrefix(ZipFile zf) {
        String first = null;
        boolean mixed = false;
        var en = zf.entries();
        while (en.hasMoreElements()) {
            ZipEntry e = en.nextElement();
            String n = e.getName().replace('\\', '/');
            int slash = n.indexOf('/');
            if (slash < 0) return "";
            String top = n.substring(0, slash + 1);
            if (first == null) first = top;
            else if (!first.equals(top)) mixed = true;
        }
        return mixed || first == null ? "" : first;
    }

    private static String normalize(String name, String prefix) {
        String n = name.replace('\\', '/');
        if (!prefix.isEmpty() && n.startsWith(prefix)) n = n.substring(prefix.length());
        return n;
    }

    // ---- runtime registration ----

    static void attach(Plugins.LoadedPlugin lp) {
        Runtime rt = new Runtime(lp);
        lp.portable = rt;
        for (PageRef ref : lp.manifest.pages) {
            String key = lp.manifest.id + ":" + ref.id;
            if (Plugins.get().pageMap().containsKey(key)) continue;
            Plugins.get().pageMap().put(key, new Plugins.PageDef(lp.manifest.id,
                    resolve(ref.title), lp.manifest.icon, pv -> renderPage(lp, ref.id, pv)));
            lp.pageKeys.add(key);
        }
        for (CommandRef cmd : lp.manifest.commands) {
            if (Plugins.get().commandMap().containsKey(cmd.name)) continue;
            Plugins.get().commandMap().put(cmd.name, new Plugins.Cmd(cmd.name,
                    resolve(cmd.description), lp.manifest.id,
                    ctx -> Platform.runLater(() -> runCommand(rt, cmd, ctx.args))));
            lp.commandNames.add(cmd.name);
        }
    }

    static void detach(Plugins.LoadedPlugin lp) {
        Runtime rt = lp.portable;
        if (rt == null) return;
        for (PageRuntime pr : rt.pages.values()) stopTimer(pr);
        lp.portable = null;
    }

    private static void stopTimer(PageRuntime pr) {
        if (pr.timer != null) {
            pr.timer.stop();
            pr.timer = null;
        }
    }

    private static void refreshSource(Runtime rt, PageRuntime pr) {
        if (pr.sourceUrl.isEmpty()) return;
        stopTimer(pr);
        if (pr.refreshSec > 0) {
            Timeline t = new Timeline(new KeyFrame(
                    Duration.seconds(Math.max(60, pr.refreshSec)), e -> fetchSource(rt, pr)));
            t.setCycleCount(Animation.INDEFINITE);
            pr.timer = t;
            t.play();
        }
        fetchSource(rt, pr);
    }

    private static void fetchSource(Runtime rt, PageRuntime pr) {
        String url = pr.sourceUrl;
        Thread th = new Thread(() -> {
            String text;
            try {
                text = httpRequest(url, "GET", "");
            } catch (Exception e) {
                Platform.runLater(() -> {
                    pr.sourceError = true;
                    rebuild(rt, pr);
                });
                return;
            }
            Object parsed = null;
            try {
                parsed = Json.parse(text);
            } catch (Exception ignored) {
            }
            final Object data = parsed;
            Platform.runLater(() -> {
                pr.sourceData = data;
                pr.body = text.length() > 4096 ? text.substring(0, 4096) : text;
                pr.sourceError = false;
                rebuild(rt, pr);
            });
        }, "TCL-Portable-Source");
        th.setDaemon(true);
        th.start();
    }

    static Node renderPage(Plugins.LoadedPlugin lp, String pageId, PageView view) {
        Runtime rt = lp.portable;
        VBox box = new VBox(12);
        box.setMaxWidth(Double.MAX_VALUE);
        PageRuntime pr = rt.pages.computeIfAbsent(pageId, k -> new PageRuntime());
        pr.pageId = pageId;
        pr.root = box;
        box.sceneProperty().addListener((o, old, now) -> {
            if (now == null) stopTimer(pr);
        });
        rebuild(rt, pr);
        if (!pr.sourceUrl.isEmpty()) refreshSource(rt, pr);
        return box;
    }

    private static void rebuild(Runtime rt, PageRuntime pr) {
        pr.root.getChildren().clear();
        PageRef ref = findPage(rt.lp.manifest, pr);
        if (ref == null) return;
        Map<String, Object> page = readPageJson(rt.lp, ref);
        if (page == null) return;
        String title = resolve(page.get("title"));
        if (!title.isEmpty()) {
            Label head = Ui.bold("", 18, Theme.text);
            head.setText(title);
            head.setWrapText(true);
            pr.root.getChildren().add(head);
            String sub = resolve(page.get("subtitle"));
            if (!sub.isEmpty()) {
                Label subLabel = Ui.label("", 12.5, Theme.gray2);
                subLabel.setText(sub);
                subLabel.setWrapText(true);
                pr.root.getChildren().add(subLabel);
            }
        }
        Object source = page.get("source");
        if (source instanceof Map) {
            pr.sourceUrl = Json.str(Json.obj(source), "url", "");
        } else {
            pr.sourceUrl = "";
        }
        pr.refreshSec = (int) Json.num(page, "refresh", 0);
        pr.root.getChildren().addAll(renderWidgets(rt, pr, Json.arr(page.get("widgets")), 1));
        if (pr.sourceError) pr.root.getChildren().add(Ui.hint(Lang.t("网络请求失败"), 2));
    }

    private static PageRef findPage(Plugins.Manifest m, PageRuntime pr) {
        for (PageRef ref : m.pages) {
            if (ref.id.equals(pr.pageId)) return ref;
        }
        return null;
    }

    private static Map<String, Object> readPageJson(Plugins.LoadedPlugin lp, PageRef ref) {
        try {
            Path root = lp.source.toAbsolutePath().normalize();
            Path f = root.resolve(ref.file).normalize();
            if (!f.startsWith(root) || !Files.isRegularFile(f)) return null;
            Object parsed = Json.parse(new String(Files.readAllBytes(f), StandardCharsets.UTF_8));
            Map<String, Object> page = Json.obj(parsed);
            // pages can be edited on disk after install, so re-check actions and permissions
            validatePage(page, null, lp.manifest.permissions, 1);
            return page;
        } catch (Exception e) {
            return null;
        }
    }

    private static List<Node> renderWidgets(Runtime rt, PageRuntime pr, List<Object> widgets, int depth) {
        List<Node> out = new ArrayList<>();
        if (depth > MAX_DEPTH) return out;
        for (Object w : widgets) {
            Map<String, Object> o = Json.obj(w);
            String type = Json.str(o, "type", "");
            switch (type) {
                case "heading" -> out.add(renderHeading(rt, pr, o));
                case "text" -> out.add(renderText(rt, pr, o));
                case "card" -> {
                    Ui.Card card = Ui.card(resolveTemplates(rt, pr, null, l10n(o, "title", "")));
                    card.setSpacing(6);
                    card.add(renderWidgets(rt, pr, Json.arr(o.get("widgets")), depth + 1)
                            .toArray(new Node[0]));
                    out.add(card);
                }
                case "stats" -> out.add(renderStats(rt, pr, o));
                case "list" -> out.add(renderList(rt, pr, o));
                case "buttons" -> out.add(renderButtons(rt, pr, o));
                case "image" -> out.add(renderImage(rt, pr, o));
                case "input" -> out.add(renderInput(rt, pr, o));
                case "divider" -> out.add(Ui.line(Theme.gray6, 1));
                case "space" -> out.add(renderSpace(o));
                default -> {
                    // unknown widget rejected at validation
                }
            }
        }
        return out;
    }

    private static Node renderHeading(Runtime rt, PageRuntime pr, Map<String, Object> o) {
        VBox box = new VBox(3);
        String raw = resolveTemplates(rt, pr, null, l10n(o, "text", ""));
        Label t = Ui.bold("", 16, Theme.text);
        t.setText(raw);
        t.setWrapText(true);
        box.getChildren().add(t);
        String sub = resolveTemplates(rt, pr, null, l10n(o, "subtitle", ""));
        if (!sub.isEmpty()) {
            Label s = Ui.label("", 12, Theme.gray2);
            s.setText(sub);
            s.setWrapText(true);
            box.getChildren().add(s);
        }
        return box;
    }

    private static Node renderText(Runtime rt, PageRuntime pr, Map<String, Object> o) {
        String text = resolveTemplates(rt, pr, null, l10n(o, "text", ""));
        Label l = Ui.label("", 13, toneColor(Json.str(o, "tone", "normal")));
        l.setText(text);
        double size = Json.num(o, "size", 13);
        l.setFont(Theme.font(clamp(size, 11, 24)));
        l.setWrapText(true);
        l.setMaxWidth(Double.MAX_VALUE);
        return l;
    }

    private static Node renderStats(Runtime rt, PageRuntime pr, Map<String, Object> o) {
        VBox box = new VBox(6);
        List<Object> items = Json.arr(o.get("items"));
        for (Object it : items) {
            Map<String, Object> m = Json.obj(it);
            HBox row = new HBox(12);
            String labelText = resolveTemplates(rt, pr, null, l10n(m, "label", ""));
            String valueText = resolveTemplates(rt, pr, null, l10n(m, "value", ""));
            Label label = Ui.label("", 12, Theme.gray2);
            label.setText(labelText);
            Label value = Ui.semi("", 13, Theme.text);
            value.setText(valueText);
            row.getChildren().addAll(label, value);
            box.getChildren().add(row);
        }
        return box;
    }

    private static Node renderList(Runtime rt, PageRuntime pr, Map<String, Object> o) {
        VBox box = new VBox(8);
        String source = Json.str(o, "source", "");
        if (!source.startsWith("source.")) return box;
        Object base = navigate(pr.sourceData, source.substring("source.".length()));
        List<?> items = base instanceof List ? (List<?>) base : List.of();
        Map<String, Object> item = Json.obj(o.get("item"));
        int shown = Math.min(items.size(), MAX_LIST_ITEMS);
        for (int i = 0; i < shown; i++) {
            Object row = items.get(i);
            VBox line = new VBox(2);
            String titleText = resolveTemplates(rt, pr, row, l10n(item, "title", ""));
            Label title = Ui.label("", 12.5, Theme.text);
            title.setText(titleText);
            title.setWrapText(true);
            line.getChildren().add(title);
            String sub = resolveTemplates(rt, pr, row, l10n(item, "subtitle", ""));
            if (!sub.isEmpty()) {
                Label subLabel = Ui.label("", 11.5, Theme.gray2);
                subLabel.setText(sub);
                subLabel.setWrapText(true);
                line.getChildren().add(subLabel);
            }
            String badge = resolveTemplates(rt, pr, row, l10n(item, "badge", ""));
            HBox rowBox = new HBox(10);
            rowBox.setAlignment(Pos.CENTER_LEFT);
            rowBox.getChildren().add(line);
            if (!badge.isEmpty()) {
                Label b = Ui.label("", 11, Theme.accentDark);
                b.setText(badge);
                rowBox.getChildren().add(b);
            }
            box.getChildren().add(rowBox);
        }
        if (shown == 0) {
            String empty = resolveTemplates(rt, pr, null, l10n(o, "empty", ""));
            Label emptyLabel = Ui.label("", 12, Theme.gray2);
            emptyLabel.setText(empty.isEmpty() ? " " : empty);
            box.getChildren().add(emptyLabel);
        }
        return box;
    }

    private static Node renderButtons(Runtime rt, PageRuntime pr, Map<String, Object> o) {
        FlowPane pane = new FlowPane(8, 8);
        for (Object it : Json.arr(o.get("items"))) {
            Map<String, Object> m = Json.obj(it);
            String label = resolveTemplates(rt, pr, null, l10n(m, "label", ""));
            String style = Json.str(m, "style", "normal");
            int type = switch (style) {
                case "primary" -> Ui.BTN_HIGHLIGHT;
                case "danger" -> Ui.BTN_RED;
                default -> Ui.BTN_NORMAL;
            };
            Map<String, Object> action = Json.obj(m.get("action"));
            StackPane button = Ui.button("", type, () -> runAction(rt, pr, action));
            if (button.getChildren().get(0) instanceof Label text) text.setText(label);
            pane.getChildren().add(button);
        }
        return pane;
    }

    private static Node renderImage(Runtime rt, PageRuntime pr, Map<String, Object> o) {
        String src = Json.str(o, "src", "");
        byte[] bytes = readImageBytes(rt.lp, src);
        if (bytes == null) return new Region();
        Image img = RemoteImages.decodeBytes(bytes, 240);
        if (img == null || img.isError()) return new Region();
        ImageView view = new ImageView(img);
        double height = clamp(Json.num(o, "height", 120), 40, 240);
        view.setFitHeight(height);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        return view;
    }

    private static Node renderInput(Runtime rt, PageRuntime pr, Map<String, Object> o) {
        String id = Json.str(o, "id", "");
        TextField field = Ui.field(resolveTemplates(rt, pr, null, l10n(o, "hint", "")));
        String initial = resolveTemplates(rt, pr, null, l10n(o, "initial", ""));
        field.setText(pr.inputs.getOrDefault(id, initial));
        field.textProperty().addListener((obs, old, value) -> pr.inputs.put(id, value));
        HBox box = new HBox(8);
        box.setAlignment(Pos.CENTER_LEFT);
        Map<String, Object> submit = Json.obj(o.get("submit"));
        Runnable onSubmit = () -> {
            pr.inputs.put(id, field.getText());
            runAction(rt, pr, submit);
        };
        box.getChildren().add(field);
        if (!submit.isEmpty()) box.getChildren().add(Ui.button("确定", Ui.BTN_THEME, onSubmit));
        HBox.setHgrow(field, javafx.scene.layout.Priority.ALWAYS);
        return box;
    }

    private static Node renderSpace(Map<String, Object> o) {
        Region r = new Region();
        double height = clamp(Json.num(o, "height", 12), 4, 40);
        r.setMinHeight(height);
        r.setPrefHeight(height);
        return r;
    }

    private static byte[] readImageBytes(Plugins.LoadedPlugin lp, String src) {
        String clean = src.replace('\\', '/').trim();
        if (clean.isEmpty() || clean.startsWith("/") || clean.contains("..")) return null;
        try {
            Path root = lp.source.toAbsolutePath().normalize();
            Path f = root.resolve(clean).normalize();
            if (!f.startsWith(root) || !Files.isRegularFile(f) || Files.size(f) > IMAGE_MAX) return null;
            return Files.readAllBytes(f);
        } catch (Exception e) {
            return null;
        }
    }

    // ---- actions ----

    private static void runCommand(Runtime rt, CommandRef cmd, String args) {
        try {
            runAction(rt, null, cmd.action);
        } catch (Exception e) {
            Plugins.get().log(rt.lp.manifest.id, "命令执行失败 " + cmd.name + "：" + Log.describe(e));
        }
    }

    private static void runAction(Runtime rt, PageRuntime pr, Map<String, Object> action) {
        String type = Json.str(action, "type", "");
        switch (type) {
            case "toast" -> {
                String title = resolveTemplates(rt, pr, null, l10n(action, "title", ""));
                String text = resolveTemplates(rt, pr, null, l10n(action, "text", ""));
                String style = Json.str(action, "style", "info");
                if (title.isEmpty()) title = rt.lp.manifest.name;
                Plugins.get().toast(title, text, "error".equals(style) ? 3 : 1);
            }
            case "copy" -> {
                String text = resolveTemplates(rt, pr, null, l10n(action, "text", ""));
                ClipboardContent content = new ClipboardContent();
                content.putString(text);
                Clipboard.getSystemClipboard().setContent(content);
            }
            case "open" -> Shell.openUrl(resolveTemplates(rt, pr, null, Json.str(action, "url", "")));
            case "goto" -> {
                String page = resolveTemplates(rt, pr, null, Json.str(action, "page", ""));
                PageRef target = null;
                for (PageRef ref : rt.lp.manifest.pages) {
                    if (ref.id.equals(page)) target = ref;
                }
                if (target != null) Plugins.get().openPage(rt.lp.manifest.id + ":" + target.id);
            }
            case "refresh" -> {
                String page = resolveTemplates(rt, pr, null, Json.str(action, "page", ""));
                PageRuntime target = pr;
                if (!page.isEmpty()) {
                    target = null;
                    for (PageRef ref : rt.lp.manifest.pages) {
                        if (ref.id.equals(page)) target = rt.pages.get(ref.id);
                    }
                }
                if (target != null) refreshSource(rt, target);
            }
            case "store.set" -> {
                String key = resolveTemplates(rt, pr, null, Json.str(action, "key", ""));
                String value = resolveTemplates(rt, pr, null, Json.str(action, "value", ""));
                try {
                    storeSet(rt, key, value);
                    rebuild(rt, pr);
                } catch (IOException e) {
                    Plugins.get().toast(Lang.t("插件存储已满"), "", 3);
                }
            }
            case "store.clear" -> {
                String key = resolveTemplates(rt, pr, null, Json.str(action, "key", ""));
                try {
                    storeClear(rt, key);
                    rebuild(rt, pr);
                } catch (IOException e) {
                    Plugins.get().toast(Lang.t("插件存储已满"), "", 3);
                }
            }
            case "http" -> runHttp(rt, pr, action);
            default -> Plugins.get().toast(Lang.t("不允许的动作：") + type, "", 3);
        }
    }

    private static void runHttp(Runtime rt, PageRuntime pr, Map<String, Object> action) {
        String url = resolveTemplates(rt, pr, null, Json.str(action, "url", ""));
        String method = Json.str(action, "method", "GET");
        String body = resolveTemplates(rt, pr, null, Json.str(action, "body", ""));
        String storeKey = resolveTemplates(rt, pr, null, Json.str(action, "store", ""));
        String page = resolveTemplates(rt, pr, null, Json.str(action, "page", ""));
        boolean refresh = Json.bool(action, "refresh", false);
        Thread th = new Thread(() -> {
            String text;
            try {
                text = httpRequest(url, method, body);
            } catch (Exception e) {
                Platform.runLater(() -> Plugins.get().toast(Lang.t("网络请求失败"), Log.describe(e), 2));
                return;
            }
            Platform.runLater(() -> {
                try {
                    if (!storeKey.isEmpty()) storeSet(rt, storeKey, text);
                } catch (IOException e) {
                    Plugins.get().toast(Lang.t("插件存储已满"), "", 3);
                }
                PageRuntime target = pr;
                if (!page.isEmpty()) {
                    target = null;
                    for (PageRef ref : rt.lp.manifest.pages) {
                        if (ref.id.equals(page)) target = rt.pages.get(ref.id);
                    }
                }
                if (refresh && target != null) refreshSource(rt, target);
            });
        }, "TCL-Portable-Http");
        th.setDaemon(true);
        th.start();
    }

    private static String httpRequest(String url, String method, String body)
            throws IOException, InterruptedException {
        checkHttpUrl(url);
        HttpClient client = HTTP_CLIENT;
        String current = url;
        for (int hop = 0; hop <= HTTP_MAX_REDIRECTS; hop++) {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(current))
                    .timeout(java.time.Duration.ofSeconds(HTTP_READ_TIMEOUT))
                    .header("User-Agent", "TCraft-Launcher/" + Build.VERSION);
            if ("POST".equals(method) && !body.isEmpty()) {
                b.POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
            } else {
                b.GET();
            }
            HttpRequest req = b.build();
            HttpResponse<InputStream> resp;
            try {
                resp = client.send(req, HttpResponse.BodyHandlers.ofInputStream());
            } catch (IOException | InterruptedException e) {
                throw new IOException(Lang.t("请求超时"));
            }
            int code = resp.statusCode();
            if (code >= 301 && code <= 308) {
                if (hop == HTTP_MAX_REDIRECTS) throw new IOException(Lang.t("请求超时"));
                String location = resp.headers().firstValue("location").orElse("");
                try {
                    resp.body().close();
                } catch (IOException ignored) {
                }
                current = URI.create(current).resolve(location).toString();
                checkHttpUrl(current);
                continue;
            }
            if (code < 200 || code >= 300) {
                try {
                    resp.body().close();
                } catch (IOException ignored) {
                }
                throw new IOException("HTTP " + code);
            }
            try (InputStream in = resp.body()) {
                return new String(Io.read(in, HTTP_BODY_MAX), StandardCharsets.UTF_8);
            }
        }
        throw new IOException(Lang.t("请求超时"));
    }

    // ---- store ----

    private static Properties loadStore(String id) {
        Properties p = new Properties();
        try {
            Path f = Plugins.get().dataDir(id).resolve("store.properties");
            if (Files.isRegularFile(f)) {
                try (InputStream in = Files.newInputStream(f)) {
                    p.load(in);
                }
            }
        } catch (Exception ignored) {
        }
        return p;
    }

    private static void storeSet(Runtime rt, String key, String value) throws IOException {
        if (key.isEmpty()) return;
        String old = rt.store.getProperty(key);
        rt.store.setProperty(key, value == null ? "" : value);
        try {
            persistStore(rt);
        } catch (IOException e) {
            // keep the previous value when the quota is exceeded
            if (old == null) rt.store.remove(key);
            else rt.store.setProperty(key, old);
            throw e;
        }
    }

    private static void storeClear(Runtime rt, String key) throws IOException {
        Properties before = new Properties();
        before.putAll(rt.store);
        if (key == null || key.isEmpty()) {
            rt.store.clear();
        } else {
            rt.store.remove(key);
        }
        try {
            persistStore(rt);
        } catch (IOException e) {
            rt.store.clear();
            rt.store.putAll(before);
            throw e;
        }
    }

    private static void persistStore(Runtime rt) throws IOException {
        long bytes = 0;
        for (String k : rt.store.stringPropertyNames()) {
            bytes += k.getBytes(StandardCharsets.UTF_8).length;
            bytes += rt.store.getProperty(k, "").getBytes(StandardCharsets.UTF_8).length;
        }
        if (bytes > STORE_MAX_BYTES) throw new IOException(Lang.t("插件存储已满"));
        Path dir = Plugins.get().dataDir(rt.lp.manifest.id);
        try {
            Files.createDirectories(dir);
            Path target = dir.resolve("store.properties");
            Path temp = Files.createTempFile(dir, "store-", ".tmp");
            try {
                try (OutputStream out = Files.newOutputStream(temp)) {
                    rt.store.store(out, rt.lp.manifest.name);
                }
                Io.moveAtomic(temp, target);
            } catch (Exception e) {
                Plugins.get().log(rt.lp.manifest.id, "保存存储失败：" + Log.describe(e));
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (Exception e) {
            Plugins.get().log(rt.lp.manifest.id, "保存存储失败：" + Log.describe(e));
        }
    }

    // ---- templates and text ----

    private static String resolveTemplates(Runtime rt, PageRuntime pr, Object item, String text) {
        if (text == null) return "";
        Matcher m = TEMPLATE.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String key = m.group(1).trim();
            String value = lookup(rt, pr, item, key);
            m.appendReplacement(sb, Matcher.quoteReplacement(value == null ? "" : value));
        }
        m.appendTail(sb);
        String out = sb.toString();
        return out.length() > STRING_MAX ? out.substring(0, STRING_MAX) : out;
    }

    private static String lookup(Runtime rt, PageRuntime pr, Object item, String key) {
        switch (key) {
            case "plugin.name":
                return rt.lp.manifest.name;
            case "plugin.version":
                return rt.lp.manifest.version;
            case "launcher.version":
                return Build.VERSION;
            case "body":
                return pr == null ? "" : pr.body;
            default:
                break;
        }
        if (key.startsWith("store.")) return rt.store.getProperty(key.substring(6), "");
        if (pr != null && key.startsWith("input.")) return pr.inputs.getOrDefault(key.substring(6), "");
        if (key.startsWith("source.")) return stringOf(navigate(pr == null ? null : pr.sourceData, key.substring(7)));
        if (key.startsWith("item.")) return stringOf(navigate(item, key.substring(5)));
        return "";
    }

    private static Object navigate(Object base, String path) {
        if (base == null || path.isEmpty()) return null;
        String[] parts = path.split("\\.");
        Object cur = base;
        for (String part : parts) {
            if (cur instanceof Map) {
                cur = ((Map<?, ?>) cur).get(part);
            } else if (cur instanceof List) {
                int idx;
                try {
                    idx = Integer.parseInt(part);
                } catch (NumberFormatException e) {
                    return null;
                }
                List<?> list = (List<?>) cur;
                cur = idx >= 0 && idx < list.size() ? list.get(idx) : null;
            } else {
                return null;
            }
        }
        return cur;
    }

    private static String stringOf(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    // read a string or tri-lingual object from a json map
    private static String l10n(Map<String, Object> m, String key, String def) {
        Object v = m.get(key);
        if (v == null) return def;
        String s = resolve(v);
        return s.isEmpty() ? def : s;
    }

    // resolve plugin-provided tri-lingual text by Lang.mode; no second Lang.t pass
    static String resolve(Object value) {
        if (value == null) return "";
        if (value instanceof String s) return s;
        Map<String, Object> o = Json.obj(value);
        String fallback = "";
        for (String k : Arrays.asList("zh_CN", "en", "zh_TW")) {
            String v = o.get(k) == null ? "" : String.valueOf(o.get(k));
            if (fallback.isEmpty() && !v.isEmpty()) fallback = v;
        }
        return switch (Lang.mode) {
            case 1 -> o.get("en") == null ? fallback : String.valueOf(o.get("en"));
            case 2 -> o.get("zh_TW") == null ? fallback : String.valueOf(o.get("zh_TW"));
            default -> o.get("zh_CN") == null ? fallback : String.valueOf(o.get("zh_CN"));
        };
    }

    private static javafx.scene.paint.Color toneColor(String tone) {
        return switch (tone) {
            case "muted" -> Theme.gray2;
            case "accent" -> Theme.accent;
            case "danger" -> Theme.red;
            default -> Theme.text;
        };
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
