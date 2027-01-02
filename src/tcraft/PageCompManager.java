package tcraft;

import tcraft.api.LauncherEvents;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.animation.Transition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.io.BufferedWriter;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

// Resource management page for mods, resource packs, shader packs, schematics and datapacks.
final class PageCompManager {

    private static final long META_MAX = 2L * 1024 * 1024;

    private static final Pattern FABRIC_NAME = Pattern.compile("\"name\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final Pattern FABRIC_VERSION = Pattern.compile("\"version\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final Pattern FABRIC_ID = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern FABRIC_DESC = Pattern.compile("\"description\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final Pattern FABRIC_AUTHORS = Pattern.compile("\"authors\"\\s*:\\s*\\[(.*?)]", Pattern.DOTALL);
    private static final Pattern QUOTED = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final Pattern TOML_DISPLAY = Pattern.compile("(?m)^\\s*displayName\\s*=\\s*\"([^\"]*)\"");
    private static final Pattern TOML_MODID = Pattern.compile("(?m)^\\s*modId\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern TOML_VERSION = Pattern.compile("(?m)^\\s*version\\s*=\\s*\"([^\"]*)\"");
    private static final Pattern TOML_AUTHORS = Pattern.compile("(?m)^\\s*authors\\s*=\\s*\"([^\"]*)\"");
    private static final Pattern TOML_DESC = Pattern.compile("(?m)^\\s*description\\s*=\\s*(?:'''([\\s\\S]*?)'''|\"([^\"]*)\")");
    private static final Pattern PACK_DESC = Pattern.compile("\"description\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final Pattern PACK_DESC_TEXT = Pattern.compile("\"description\"\\s*:\\s*\\{[^{}]*\"text\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");

    private static final Map<String, ResourceVersion> UPDATE_CACHE = new ConcurrentHashMap<>();
    private static final Set<String> UPDATE_CHECKED = ConcurrentHashMap.newKeySet();

    private final MainWindow win;
    private final PageInstanceSetup host;
    private final int gen;
    private final String kind;
    private final Path root;
    private final String itemLabel;

    private Path folder;
    private String search = "";
    private int filter;
    private int sort = 1;
    private boolean busy;
    private boolean loadedOnce;
    private boolean selectShown;
    private javafx.animation.Timeline selectAnim;
    private final Set<String> selected = new LinkedHashSet<>();
    private List<Entry> entries = new ArrayList<>();
    private List<Entry> visible = new ArrayList<>();
    private final Map<String, Region> bars = new HashMap<>();

    private final StackPane rootPane = new StackPane();
    private final VBox page = new VBox();
    private final ScrollPane scroll;
    private final VBox contentHolder = new VBox();
    private final StackPane stateHolder = new StackPane();
    private Ui.Loading loadingView;
    private final FlowPane manageBar = new FlowPane(15, 10);
    private final HBox filterBar = new HBox(2);
    private final StackPane sortHolder = new StackPane();
    private final VBox listRows = new VBox();
    private final StackPane selectBar = new StackPane();
    private final Label selectLabel = Ui.label("", 12.5, Theme.text);
    private final HBox selectButtons = new HBox(10);

    static final class Entry {
        Path path;
        String fileName = "";
        boolean folder;
        boolean disabled;
        boolean error;
        long size;
        long created;
        String name = "";
        String version = "";
        String description = "";
        String authors = "";
        String modId = "";
        String loader = "";
        int nested;
        Image icon;
        ResourceVersion update;
        String key() {
            return path.toAbsolutePath().toString();
        }
    }

    PageCompManager(MainWindow win, PageInstanceSetup host, int gen, String kind, Path root) {
        this.win = win;
        this.host = host;
        this.gen = gen;
        this.kind = kind;
        this.root = root.toAbsolutePath().normalize();
        this.itemLabel = switch (kind) {
            case "resourcepacks" -> Lang.t("资源包");
            case "shaderpacks" -> Lang.t("光影包");
            case "schematics" -> Lang.t("投影原理图");
            case "datapacks" -> Lang.t("数据包");
            default -> Lang.t("模组");
        };
        page.setPadding(new Insets(25, 25, 25, 25));
        page.setFillWidth(true);
        page.setMaxWidth(Double.MAX_VALUE);
        scroll = Ui.scroll(page);
        scroll.setFitToWidth(true);
        buildShell();
        rootPane.getChildren().addAll(scroll, stateHolder, selectBar);
        rootPane.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        selectBar.setVisible(false);
        reload();
    }

    private void showLoadingState() {
        stopLoadingView();
        stateHolder.setVisible(true);
        stateHolder.setManaged(true);
        loadingView = new Ui.Loading(220, 96, Lang.tf("正在加载 %s 列表", itemLabel));
        stateHolder.getChildren().setAll(loadingView);
        loadingView.start();
        scroll.setVisible(false);
    }

    private void stopLoadingView() {
        if (loadingView != null) {
            loadingView.stop();
            loadingView = null;
        }
    }

    Node node() {
        return rootPane;
    }

    private boolean alive() {
        return gen == host.buildGen();
    }

    private Path currentDir() {
        return folder != null ? folder : root;
    }

    private void buildShell() {
        Ui.SearchBox box = Ui.searchBox(Lang.t("搜索资源：名称 / 描述 / 标签"));
        VBox.setMargin(box, new Insets(0, 0, 15, 0));
        box.textProperty().addListener((o, a, b) -> {
            search = b == null ? "" : b;
            if (loadedOnce) {
                rebuildVisible();
                renderFilters();
                renderList();
                updateSelectionUi();
            }
        });
        page.getChildren().add(box);

        Ui.Card manage = Ui.card(null);
        manage.setContentPadding(new Insets(8, 0, 8, 0));
        manageBar.setPadding(new Insets(0, 15, 0, 15));
        manage.add(manageBar);
        VBox.setMargin(manage, new Insets(0, 0, 15, 0));
        page.getChildren().add(manage);

        Ui.Card list = Ui.card(null);
        list.setContentPadding(new Insets(13, 15, 20, 15));
        list.setMinHeight(55);
        HBox top = new HBox(8);
        top.setAlignment(Pos.CENTER_LEFT);
        filterBar.setAlignment(Pos.CENTER_LEFT);
        Region grow = Ui.spacer();
        HBox.setHgrow(grow, Priority.ALWAYS);
        sortHolder.setMaxWidth(Region.USE_PREF_SIZE);
        top.getChildren().addAll(filterBar, grow, sortHolder);
        VBox.setMargin(top, new Insets(0, 0, 10, 0));
        list.add(top, listRows);
        contentHolder.getChildren().add(list);
        page.getChildren().add(contentHolder);

        stateHolder.setAlignment(Pos.CENTER);
        stateHolder.setPickOnBounds(false);

        StackPane.setAlignment(selectBar, Pos.BOTTOM_CENTER);
        selectBar.setAlignment(Pos.BOTTOM_CENTER);
        selectBar.setPickOnBounds(false);
        selectBar.setMaxHeight(Region.USE_PREF_SIZE);
        HBox bar = new HBox(12);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(10, 16, 10, 16));
        bar.setBackground(Ui.glassFill(12));
        bar.setBorder(Ui.glassBorder(12));
        bar.setEffect(Theme.shadow(20, 4, 0.28, Theme.text));
        selectLabel.setMinWidth(120);
        selectButtons.setAlignment(Pos.CENTER_LEFT);
        bar.getChildren().addAll(selectLabel, selectButtons);
        selectBar.getChildren().add(bar);
        StackPane.setMargin(bar, new Insets(0, 12, 14, 12));
    }

    private void reload() {
        if (busy) return;
        busy = true;
        selected.clear();
        hideSelectBarNow();
        showLoadingState();
        Path dir = currentDir();
        Threads.start("TCL-Comp-Scan", () -> {
            List<Entry> scanned;
            try {
                scanned = scan(dir);
            } catch (Throwable t) {
                scanned = new ArrayList<>();
            }
            final List<Entry> list = scanned;
            javafx.application.Platform.runLater(() -> {
                busy = false;
                if (!alive()) return;
                entries = list;
                Set<String> aliveKeys = new HashSet<>();
                for (Entry e : entries) aliveKeys.add(e.key());
                selected.retainAll(aliveKeys);
                applyCachedUpdates();
                loadedOnce = true;
                refreshAll();
                startUpdateChecks();
            });
        });
    }

    private void applyCachedUpdates() {
        for (Entry e : entries) {
            if (e.folder || e.disabled || e.error) continue;
            String key = cacheKey(e.path);
            if (UPDATE_CHECKED.contains(key)) e.update = UPDATE_CACHE.get(key);
        }
    }

    private List<Entry> scan(Path dir) {
        List<Entry> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) return out;
        try (var stream = Files.list(dir)) {
            var it = stream.limit(8000).iterator();
            while (it.hasNext()) {
                Path p = it.next();
                String fn = p.getFileName().toString();
                if (fn.startsWith(".")) continue;
                boolean isDir = Files.isDirectory(p);
                String base = fn;
                boolean dis = false;
                if (fn.toLowerCase(Locale.ROOT).endsWith(".disabled")) {
                    dis = true;
                    base = fn.substring(0, fn.length() - 9);
                } else if (fn.toLowerCase(Locale.ROOT).endsWith(".old")) {
                    dis = true;
                    base = fn.substring(0, fn.length() - 4);
                }
                if (!isDir && !acceptFile(base)) continue;
                Entry e = new Entry();
                e.path = p.toAbsolutePath().normalize();
                e.fileName = fn;
                e.folder = isDir;
                e.disabled = dis;
                try {
                    e.created = Files.readAttributes(p, java.nio.file.attribute.BasicFileAttributes.class)
                            .creationTime().toMillis();
                } catch (Exception ignored) {
                }
                try {
                    e.size = isDir ? 0 : Files.size(p);
                } catch (Exception ignored) {
                }
                try {
                    fillMeta(e, base);
                } catch (Exception ex) {
                    e.error = true;
                    e.name = stripExt(base);
                }
                out.add(e);
            }
        } catch (Exception ex) {
            Data.get().log("读取资源目录失败：" + Log.describe(ex));
        }
        return out;
    }

    private boolean acceptFile(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return switch (kind) {
            case "resourcepacks", "shaderpacks" -> lower.endsWith(".zip");
            case "schematics" -> lower.endsWith(".litematic") || lower.endsWith(".schem")
                    || lower.endsWith(".schematic") || lower.endsWith(".nbt");
            case "datapacks" -> lower.endsWith(".zip");
            default -> lower.endsWith(".jar") || lower.endsWith(".litemod");
        };
    }

    private static String stripExt(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private void fillMeta(Entry e, String base) {
        if (e.folder) {
            e.name = e.fileName;
            e.icon = PackIcons.load(e.path);
            return;
        }
        e.name = stripExt(base);
        e.icon = "mods".equals(kind) ? ModIcons.load(e.path) : PackIcons.load(e.path);
        if ("mods".equals(kind)) {
            readModMeta(e);
        } else if ("resourcepacks".equals(kind) || "shaderpacks".equals(kind) || "datapacks".equals(kind)) {
            readPackMeta(e);
        }
    }

    private static String zipText(ZipFile zip, String name) {
        try {
            ZipEntry entry = zip.getEntry(name);
            if (entry == null || entry.isDirectory()) return "";
            long size = entry.getSize();
            if (size > META_MAX) return "";
            try (InputStream in = zip.getInputStream(entry)) {
                return new String(Io.read(in, META_MAX), StandardCharsets.UTF_8);
            }
        } catch (Exception ignored) {
            return "";
        }
    }

    private void readModMeta(Entry e) {
        try (ZipFile zip = new ZipFile(e.path.toFile())) {
            String fabric = zipText(zip, "fabric.mod.json");
            if (fabric.isEmpty()) fabric = zipText(zip, "quilt.mod.json");
            if (!fabric.isEmpty()) {
                Matcher m = FABRIC_NAME.matcher(fabric);
                String name = "";
                if (m.find()) name = unescape(m.group(1));
                Matcher id = FABRIC_ID.matcher(fabric);
                Matcher ver = FABRIC_VERSION.matcher(fabric);
                Matcher desc = FABRIC_DESC.matcher(fabric);
                if (!name.isEmpty()) e.name = name;
                if (ver.find()) e.version = cleanup(unescape(ver.group(1)));
                if (id.find()) e.modId = id.group(1);
                if (desc.find()) e.description = cleanup(unescape(desc.group(1)));
                Matcher authors = FABRIC_AUTHORS.matcher(fabric);
                if (authors.find()) {
                    List<String> names = new ArrayList<>();
                    Matcher q = QUOTED.matcher(authors.group(1));
                    while (q.find()) names.add(unescape(q.group(1)));
                    if (!names.isEmpty()) e.authors = String.join(", ", names);
                }
                e.loader = fabric.contains("quilt_loader") ? "Quilt" : "Fabric";
            } else {
                String forge = zipText(zip, "META-INF/neoforge.mods.toml");
                String loaderName = "NeoForge";
                if (forge.isEmpty()) {
                    forge = zipText(zip, "META-INF/mods.toml");
                    loaderName = "Forge";
                }
                if (!forge.isEmpty()) {
                    Matcher dn = TOML_DISPLAY.matcher(forge);
                    if (dn.find() && !dn.group(1).isEmpty()) e.name = dn.group(1);
                    Matcher id = TOML_MODID.matcher(forge);
                    if (id.find()) e.modId = id.group(1);
                    Matcher ver = TOML_VERSION.matcher(forge);
                    if (ver.find()) e.version = cleanup(ver.group(1).replace("${file.jarVersion}", ""));
                    Matcher au = TOML_AUTHORS.matcher(forge);
                    if (au.find()) e.authors = au.group(1);
                    Matcher de = TOML_DESC.matcher(forge);
                    if (de.find()) e.description = cleanup(de.group(1) != null ? de.group(1) : de.group(2));
                    e.loader = loaderName;
                } else {
                    String old = zipText(zip, "mcmod.info");
                    boolean lite = false;
                    if (old.isEmpty()) {
                        old = zipText(zip, "litemod.json");
                        lite = !old.isEmpty();
                    }
                    if (!old.isEmpty()) {
                        Matcher m = FABRIC_NAME.matcher(old);
                        if (m.find()) e.name = unescape(m.group(1));
                        Matcher ver = FABRIC_VERSION.matcher(old);
                        if (ver.find()) e.version = cleanup(unescape(ver.group(1)));
                        Matcher desc = FABRIC_DESC.matcher(old);
                        if (desc.find()) e.description = cleanup(unescape(desc.group(1)));
                        e.loader = lite ? "LiteLoader" : "Forge";
                    }
                }
            }
            if (e.version.contains(" ")) e.version = e.version.substring(0, e.version.indexOf(' '));
            e.nested = countNestedJars(zip);
        } catch (Exception ex) {
            e.error = true;
        }
    }

    private static int countNestedJars(ZipFile zip) {
        int count = 0;
        try {
            var entries = zip.entries();
            int seen = 0;
            while (entries.hasMoreElements() && seen++ < 4000) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String name = entry.getName().toLowerCase(Locale.ROOT);
                if ((name.startsWith("meta-inf/jars/") || name.startsWith("meta-inf/jarjar/"))
                        && name.endsWith(".jar")) count++;
            }
        } catch (Exception ignored) {
        }
        return count;
    }

    private void readPackMeta(Entry e) {
        try (ZipFile zip = new ZipFile(e.path.toFile())) {
            String mcmeta = zipText(zip, "pack.mcmeta");
            if (mcmeta.isEmpty()) mcmeta = zipText(zip, "shaders/pack.mcmeta");
            if (mcmeta.isEmpty()) return;
            Matcher m = PACK_DESC.matcher(mcmeta);
            if (m.find()) {
                e.description = cleanup(unescape(m.group(1)));
            } else {
                Matcher t = PACK_DESC_TEXT.matcher(mcmeta);
                if (t.find()) e.description = cleanup(unescape(t.group(1)));
            }
        } catch (Exception ex) {
            e.error = true;
        }
    }

    private static String cleanup(String s) {
        String v = s.replace("\\n", " ").replace('\n', ' ').replace('\r', ' ').trim();
        if (v.length() > 300) v = v.substring(0, 300) + "…";
        return v;
    }

    private static String unescape(String s) {
        return s.replace("\\\"", "\"").replace("\\\\", "\\");
    }

    private boolean isDuplicate(Entry e, Map<String, Integer> idCount) {
        if (e.modId == null || e.modId.isEmpty()) return false;
        Integer n = idCount.get(e.modId.toLowerCase(Locale.ROOT));
        return n != null && n > 1;
    }

    private Map<String, Integer> idCounts(List<Entry> scope) {
        Map<String, Integer> counts = new HashMap<>();
        for (Entry e : scope) {
            if (e.modId == null || e.modId.isEmpty()) continue;
            String k = e.modId.toLowerCase(Locale.ROOT);
            counts.merge(k, 1, Integer::sum);
        }
        return counts;
    }

    private List<Entry> searchScope() {
        String kw = search.trim().toLowerCase(Locale.ROOT);
        if (kw.isEmpty()) return new ArrayList<>(entries);
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries) {
            String hay = (e.name + " " + e.fileName + " " + e.version + " " + e.modId + " "
                    + e.loader + " " + e.description + " " + e.authors).toLowerCase(Locale.ROOT);
            if (hay.contains(kw)) out.add(e);
        }
        return out;
    }

    private void rebuildVisible() {
        List<Entry> scope = searchScope();
        Map<String, Integer> counts = idCounts(scope);
        List<Entry> list = new ArrayList<>();
        for (Entry e : scope) {
            boolean keep = switch (filter) {
                case 1 -> !e.disabled && !e.error;
                case 2 -> e.disabled;
                case 3 -> e.update != null;
                case 4 -> e.error;
                case 5 -> isDuplicate(e, counts);
                default -> true;
            };
            if (keep) list.add(e);
        }
        final int mode = sort;
        list.sort((a, b) -> {
            if (a.folder != b.folder) return a.folder ? -1 : 1;
            int byName = a.name.compareToIgnoreCase(b.name);
            if (a.folder && b.folder) return byName;
            return switch (mode) {
                case 0 -> a.fileName.compareToIgnoreCase(b.fileName);
                case 3 -> a.created == b.created ? byName : Long.compare(b.created, a.created);
                case 4 -> a.size == b.size ? byName : Long.compare(b.size, a.size);
                default -> byName;
            };
        });
        visible = list;
        Set<String> keys = new HashSet<>();
        for (Entry e : list) keys.add(e.key());
        selected.retainAll(keys);
    }

    private void refreshAll() {
        rebuildVisible();
        rebuildManage();
        renderFilters();
        renderSort();
        renderList();
        updateEmptyState();
        updateSelectionUi();
    }

    private void rebuildManage() {
        manageBar.getChildren().clear();
        Node back = manageButton("arrow-left", Lang.t("返回上级"), false, () -> {
            if (folder == null) return;
            Path parent = folder.getParent();
            folder = parent != null && parent.startsWith(root) && !parent.equals(root) ? parent : null;
            reload();
        });
        back.setVisible(folder != null);
        back.setManaged(folder != null);
        manageBar.getChildren().addAll(
                back,
                manageButton("folder-open", Lang.t("打开文件夹"), true, this::openCurrentFolder),
                manageButton("download", Lang.t("从文件安装"), false, this::installFromFiles),
                manageButton("cloud-download", Lang.t("下载新资源"), false, this::downloadNew),
                manageButton("list", Lang.t("全选"), false, this::toggleSelectAll),
                manageButton("save", Lang.t("导出信息"), false, this::exportInfo));
    }

    private Node manageButton(String icon, String text, boolean highlight, Runnable action) {
        HBox btn = Ui.iconTextButton(icon, text, highlight, action);
        btn.setMinWidth(110);
        btn.setMinHeight(34);
        btn.setPrefHeight(34);
        btn.setMaxHeight(34);
        btn.setPadding(new Insets(0, 13, 0, 13));
        btn.setBackground(Ui.fill(highlight ? Theme.halfWhite : Theme.halfWhite, 6));
        btn.setBorder(Ui.border(highlight ? Theme.accentDark : Theme.gray3, 6, 1));
        btn.setAlignment(Pos.CENTER);
        return btn;
    }

    private void openCurrentFolder() {
        try {
            Files.createDirectories(currentDir());
            Shell.openFolder(currentDir().toString());
        } catch (Exception e) {
            win.toast(Lang.t("无法打开文件夹"), String.valueOf(e.getMessage()), 3);
        }
    }

    private void downloadNew() {
        Data.get().downloadCategory = switch (kind) {
            case "resourcepacks" -> "资源包";
            case "shaderpacks" -> "光影包";
            case "datapacks" -> "数据包";
            default -> "Mod";
        };
        win.openPage("download", true);
    }

    private void toggleSelectAll() {
        boolean all = !visible.isEmpty();
        for (Entry e : visible) if (!selected.contains(e.key())) { all = false; break; }
        if (all) selected.clear();
        else for (Entry e : visible) selected.add(e.key());
        for (Entry e : visible) {
            Region b = bars.get(e.key());
            if (b != null) animateBar(b, selected.contains(e.key()));
        }
        updateSelectionUi();
    }

    private static void setBarHeight(Region bar, double height) {
        double h = Math.max(0, height);
        bar.setMinHeight(h);
        bar.setPrefHeight(h);
        bar.setMaxHeight(h);
    }

    private void animateBar(Region bar, boolean on) {
        javafx.animation.Animation oldH = (javafx.animation.Animation) bar.getProperties().get("selBarH");
        if (oldH != null) oldH.stop();
        javafx.animation.Animation oldOp = (javafx.animation.Animation) bar.getProperties().get("selBarOp");
        if (oldOp != null) oldOp.stop();
        final double target = on ? 32 : 0;
        if (bar.getScene() == null || Data.get().getInt("UiAnimSpeed", 100) <= 0 || Performance.lowEnd()) {
            setBarHeight(bar, target);
            bar.setOpacity(on ? 1 : 0);
            return;
        }
        final double from = Math.max(0, bar.getMinHeight());
        Transition grow = new Transition() {
            {
                setCycleDuration(Duration.millis(Math.max(1, Ui.aniMs(on ? 300 : 120))));
            }

            @Override
            protected void interpolate(double f) {
                double v = on
                        ? from + (target - from) * (0.4 * Ui.easeOutP(2, Math.min(1, f * 1.5))
                        + 0.6 * Ui.easeBackP(2, f))
                        : from + (target - from) * f * f;
                setBarHeight(bar, v);
            }
        };
        bar.getProperties().put("selBarH", grow);
        grow.play();
        Timeline fade = new Timeline();
        if (on) {
            fade.getKeyFrames().addAll(
                    new KeyFrame(Duration.ZERO, new KeyValue(bar.opacityProperty(), bar.getOpacity())),
                    new KeyFrame(Duration.millis(Math.max(1, Ui.aniMs(30))),
                            new KeyValue(bar.opacityProperty(), 1, Interpolator.LINEAR)));
        } else {
            fade.getKeyFrames().addAll(
                    new KeyFrame(Duration.ZERO, new KeyValue(bar.opacityProperty(), bar.getOpacity())),
                    new KeyFrame(Duration.millis(Math.max(1, Ui.aniMs(40))),
                            new KeyValue(bar.opacityProperty(), bar.getOpacity())),
                    new KeyFrame(Duration.millis(Math.max(1, Ui.aniMs(110))),
                            new KeyValue(bar.opacityProperty(), 0, Interpolator.LINEAR)));
        }
        bar.getProperties().put("selBarOp", fade);
        fade.play();
    }

    private void renderFilters() {
        filterBar.getChildren().clear();
        List<Entry> scope = searchScope();
        Map<String, Integer> counts = idCounts(scope);
        int all = scope.size(), enabled = 0, disabled = 0, updatable = 0, error = 0, dup = 0;
        for (Entry e : scope) {
            if (e.disabled) disabled++;
            else if (e.error) error++;
            else enabled++;
            if (e.update != null) updatable++;
            if (isDuplicate(e, counts)) dup++;
        }
        boolean searching = !search.trim().isEmpty();
        filterBar.getChildren().add(pill(0, searching ? Lang.t("搜索结果") : Lang.tf("全部 (%d)", all)));
        if (filter == 1 || (enabled > 0 && enabled < all)) filterBar.getChildren().add(pill(1, Lang.tf("启用 (%d)", enabled)));
        if (filter == 2 || disabled > 0) filterBar.getChildren().add(pill(2, Lang.tf("禁用 (%d)", disabled)));
        if (filter == 3 || updatable > 0) filterBar.getChildren().add(pill(3, Lang.tf("可更新 (%d)", updatable)));
        if (filter == 4 || error > 0) filterBar.getChildren().add(pill(4, Lang.tf("错误 (%d)", error)));
        if (filter == 5 || dup > 0) filterBar.getChildren().add(pill(5, Lang.tf("重复 (%d)", dup)));
    }

    private Node pill(int index, String text) {
        Label lab = Ui.label(text, 12.5, filter == index ? Theme.accentDark : Theme.text);
        lab.setPadding(new Insets(4, 11, 4, 11));
        lab.setCursor(Cursor.HAND);
        lab.setBackground(Ui.fill(filter == index ? Theme.accentPale2 : javafx.scene.paint.Color.TRANSPARENT, 13));
        lab.setOnMouseClicked(e -> {
            if (filter == index) return;
            filter = index;
            rebuildVisible();
            renderFilters();
            renderList();
            updateSelectionUi();
        });
        return lab;
    }

    private String sortName() {
        return switch (sort) {
            case 0 -> Lang.t("文件名");
            case 2 -> Lang.t("标签数量");
            case 3 -> Lang.t("加入时间");
            case 4 -> Lang.t("文件大小");
            default -> Lang.t("资源名称");
        };
    }

    private void renderSort() {
        sortHolder.getChildren().clear();
        HBox[] holder = new HBox[1];
        holder[0] = Ui.iconTextButton("arrow-up-down", Lang.tf("排序：%s", sortName()), false,
                () -> showSortMenu(holder[0]));
        sortHolder.getChildren().add(holder[0]);
    }

    private void showSortMenu(HBox anchor) {
        String[] names = {Lang.t("文件名"), Lang.t("资源名称"), Lang.t("标签数量"), Lang.t("加入时间"), Lang.t("文件大小")};
        Ui.MenuRow[] rows = new Ui.MenuRow[names.length];
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            rows[i] = Ui.MenuRow.of(names[i], null, () -> {
                sort = index;
                rebuildVisible();
                renderSort();
                renderList();
                updateSelectionUi();
            });
        }
        Ui.menuCard(anchor, rows);
    }

    private void renderList() {
        listRows.getChildren().clear();
        bars.clear();
        for (Entry e : visible) listRows.getChildren().add(buildRow(e));
        if (visible.isEmpty() && !entries.isEmpty()) {
            Label none = Ui.label(Lang.t("没有匹配的资源"), 12.5, Theme.gray2);
            none.setPadding(new Insets(8, 10, 10, 10));
            listRows.getChildren().add(none);
        }
    }

    private static String displayBase(Entry e) {
        String base = e.fileName;
        String lower = base.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".disabled")) base = base.substring(0, base.length() - 9);
        else if (lower.endsWith(".old")) base = base.substring(0, base.length() - 4);
        if (e.folder) return base;
        return stripExt(base);
    }

    private String kindIcon() {
        return switch (kind) {
            case "resourcepacks" -> "layers";
            case "shaderpacks" -> "sun";
            case "schematics" -> "file-box";
            case "datapacks" -> "archive";
            default -> "puzzle";
        };
    }

    private Node buildRow(Entry e) {
        HBox row = new HBox(7);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMinHeight(44);
        row.setPrefHeight(44);
        row.setMaxHeight(44);
        row.setPadding(new Insets(0, 4, 0, 0));
        row.setCursor(Cursor.HAND);
        row.setBackground(Ui.fill(javafx.scene.paint.Color.TRANSPARENT, 4));

        Region bar = new Region();
        bar.setMinWidth(5);
        bar.setPrefWidth(5);
        bar.setMaxWidth(5);
        boolean barOn = selected.contains(e.key());
        setBarHeight(bar, barOn ? 32 : 0);
        bar.setBackground(Ui.fill(Theme.accent, 2));
        bar.setOpacity(barOn ? 1 : 0);
        bar.setMouseTransparent(true);
        bars.put(e.key(), bar);

        StackPane icon = new StackPane();
        icon.setMinSize(34, 34);
        icon.setPrefSize(34, 34);
        icon.setMaxSize(34, 34);
        if (e.icon != null) {
            ImageView view = new ImageView(e.icon);
            view.setFitWidth(34);
            view.setFitHeight(34);
            view.setPreserveRatio(true);
            view.setSmooth(true);
            Rectangle clip = new Rectangle(34, 34);
            clip.setArcWidth(12);
            clip.setArcHeight(12);
            view.setClip(clip);
            icon.getChildren().add(view);
        } else {
            icon.getChildren().add(Theme.icon(e.folder ? "folder" : kindIcon(), 20, Theme.gray3));
        }
        if (e.disabled || e.error) {
            Node badge = Theme.icon(e.error ? "triangle-alert" : "circle-minus", 13, e.error ? Theme.red : Theme.gray3);
            StackPane badgeBox = new StackPane(badge);
            badgeBox.setMaxSize(16, 16);
            StackPane.setAlignment(badgeBox, Pos.BOTTOM_RIGHT);
            badgeBox.setTranslateX(3);
            badgeBox.setTranslateY(3);
            icon.getChildren().add(badgeBox);
        }
        icon.setMouseTransparent(true);
        row.getChildren().addAll(bar, icon);

        VBox texts = new VBox(1);
        texts.setMinWidth(0);
        texts.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(texts, Priority.ALWAYS);

        HBox titleRow = new HBox(4);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        titleRow.setMinWidth(0);
        Label title = Ui.label(e.name, 14, e.disabled ? Theme.gray4 : Theme.text);
        title.setTextOverrun(OverrunStyle.ELLIPSIS);
        title.setMinWidth(0);
        titleRow.getChildren().add(title);
        if (!e.version.isEmpty()) {
            Label sub = Ui.label("| " + e.version, 12, Theme.gray2);
            sub.setOpacity(0.55);
            sub.setMinWidth(0);
            titleRow.getChildren().add(sub);
        }
        if (e.update != null) {
            StackPane up = Ui.iconButton("upload", 21, 13, Lang.t("点击以更新。"), () -> confirmUpdate(e));
            up.setOpacity(0.55);
            up.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, javafx.scene.input.MouseEvent::consume);
            titleRow.getChildren().add(up);
        }
        Region gap = Ui.spacer();
        HBox.setHgrow(gap, Priority.ALWAYS);
        titleRow.getChildren().add(gap);

        HBox infoRow = new HBox(6);
        infoRow.setAlignment(Pos.CENTER_LEFT);
        infoRow.setMinWidth(0);
        String tagText = e.folder ? Lang.t("文件夹") : e.loader;
        if (!tagText.isEmpty()) {
            Label tag = Ui.label(tagText, 10.5, Theme.accentDark);
            tag.setPadding(new Insets(0, 6, 0, 6));
            tag.setBackground(Ui.fill(Theme.accentPale3, 4));
            tag.setMinWidth(Region.USE_PREF_SIZE);
            infoRow.getChildren().add(tag);
        }
        String infoText = displayBase(e);
        if (!e.description.isEmpty()) infoText += ": " + e.description;
        else if (e.error) infoText += ": " + Lang.t("存在错误，无法获取信息");
        Label info = Ui.label(infoText, 12, Theme.gray4);
        info.setTextOverrun(OverrunStyle.ELLIPSIS);
        info.setMinWidth(0);
        HBox.setHgrow(info, Priority.ALWAYS);
        infoRow.getChildren().add(info);
        texts.getChildren().addAll(titleRow, infoRow);

        HBox actions = new HBox(0);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setVisible(false);
        actions.setManaged(false);
        actions.getChildren().addAll(
                Ui.listAction("info", 25, 14, Lang.t("详情"), () -> showInfo(e)),
                Ui.listAction("folder-open", 25, 14, Lang.t("打开文件位置"), () -> openLocation(e)));
        if ("mods".equals(kind) && !e.folder && !e.error) {
            actions.getChildren().add(Ui.listAction(e.disabled ? "circle-check" : "circle-minus", 25, 14,
                    e.disabled ? Lang.t("启用") : Lang.t("禁用"), () -> toggleEntry(e)));
        }
        actions.getChildren().add(Ui.listAction("trash-2", 25, 14, Lang.t("删除"), () -> deleteEntries(List.of(e))));

        row.getChildren().addAll(texts, actions);

        row.setOnMouseEntered(ev -> {
            row.setBackground(Ui.fill(Theme.listHoverBg, 4));
            actions.setVisible(true);
            actions.setManaged(true);
        });
        row.setOnMouseExited(ev -> {
            row.setBackground(Ui.fill(javafx.scene.paint.Color.TRANSPARENT, 4));
            actions.setVisible(false);
            actions.setManaged(false);
        });
        row.setOnMouseClicked(ev -> {
            if (ev.getButton() == MouseButton.SECONDARY) {
                ev.consume();
                showInfo(e);
                return;
            }
            if (ev.getButton() != MouseButton.PRIMARY) return;
            Object last = row.getProperties().get("lastClick");
            long now = System.nanoTime();
            if (e.folder && last instanceof Long t && now - t <= 300_000_000L) {
                row.getProperties().put("lastClick", 0L);
                folder = e.path;
                reload();
                return;
            }
            row.getProperties().put("lastClick", now);
            boolean on;
            if (selected.contains(e.key())) {
                selected.remove(e.key());
                on = false;
            } else {
                selected.add(e.key());
                on = true;
            }
            Region b = bars.get(e.key());
            if (b != null) animateBar(b, on);
            updateSelectionUi();
        });
        return row;
    }

    private void updateEmptyState() {
        boolean empty = entries.isEmpty();
        scroll.setVisible(!empty);
        contentHolder.setVisible(!empty);
        stopLoadingView();
        stateHolder.getChildren().clear();
        if (!empty) {
            stateHolder.setVisible(false);
            stateHolder.setManaged(false);
            return;
        }
        stateHolder.setVisible(true);
        stateHolder.setManaged(true);
        Ui.Card card = Ui.card(null);
        card.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        card.setContentPadding(new Insets(0));
        VBox box = new VBox(0);
        box.setPadding(new Insets(16, 22, 14, 22));
        box.setPrefWidth(404);
        box.setMaxWidth(404);
        boolean inFolder = folder != null;
        String titleText = inFolder ? Lang.t("该文件夹为空") : Lang.t("尚未安装资源");
        if ("datapacks".equals(kind) && !inFolder) titleText = Lang.t("还没数据包～ 丢进存档的 datapacks 就行");
        Label title = Ui.label(titleText, 18, Theme.accentText());
        title.setWrapText(true);
        title.setMaxWidth(Double.MAX_VALUE);
        title.setMinWidth(0);
        Region line = new Region();
        line.setMinHeight(2);
        line.setMaxHeight(2);
        line.setBackground(Ui.fill(Theme.accentText(), 0));
        Label desc = Ui.label(inFolder
                        ? Lang.t("你可以从已经下载好的文件安装资源")
                        : Lang.t("你可以下载新的资源，也可以从已经下载好的文件安装资源。"),
                12.5, Theme.gray1);
        desc.setWrapText(true);
        desc.setPadding(new Insets(9, 0, 0, 0));
        desc.setMaxWidth(Double.MAX_VALUE);
        desc.setMinWidth(0);
        FlowPane btns = new FlowPane(10, 8);
        btns.setAlignment(Pos.CENTER);
        btns.setPadding(new Insets(15, 0, 4, 0));
        if (inFolder) btns.getChildren().add(Ui.button(Lang.t("返回上级"), Ui.BTN_NORMAL, () -> {
            Path parent = folder == null ? null : folder.getParent();
            folder = parent != null && parent.startsWith(root) && !parent.equals(root) ? parent : null;
            reload();
        }));
        btns.getChildren().addAll(
                Ui.button(Lang.t("从文件安装"), Ui.BTN_THEME, this::installFromFiles),
                Ui.button(Lang.t("打开文件夹"), Ui.BTN_NORMAL, this::openCurrentFolder));
        box.getChildren().addAll(title, line, desc, btns);
        card.add(box);
        stateHolder.getChildren().add(card);
    }

    private void updateSelectionUi() {
        boolean show = !selected.isEmpty();
        showSelectBar(show);
        if (!show) return;
        selectLabel.setText(Lang.tf("已选择 %d 个文件", selected.size()));
        selectButtons.getChildren().clear();
        List<Entry> chosen = new ArrayList<>();
        for (Entry e : entries) if (selected.contains(e.key())) chosen.add(e);
        boolean anyUpdate = chosen.stream().anyMatch(e -> e.update != null);
        boolean anyEnabled = chosen.stream().anyMatch(e -> !e.folder && !e.disabled && !e.error);
        boolean anyDisabled = chosen.stream().anyMatch(e -> e.disabled);

        StackPane upd = Ui.button(Lang.t("更新"), Ui.BTN_NORMAL, () -> {
            List<Entry> list = new ArrayList<>();
            for (Entry e : chosen) if (e.update != null) list.add(e);
            if (list.isEmpty()) return;
            Dialogs.confirm(win, Lang.t("更新确认"),
                    Lang.tf("是否要更新 %s？", list.size() == 1 ? list.get(0).name : String.valueOf(list.size())),
                    () -> applyUpdates(list), false);
        });
        upd.setDisable(!anyUpdate);
        selectButtons.getChildren().add(upd);
        if ("mods".equals(kind)) {
            StackPane en = Ui.button(Lang.t("启用"), Ui.BTN_NORMAL, () -> setEnabled(chosen, true));
            en.setDisable(!anyDisabled);
            StackPane dis = Ui.button(Lang.t("禁用"), Ui.BTN_NORMAL, () -> setEnabled(chosen, false));
            dis.setDisable(!anyEnabled);
            selectButtons.getChildren().addAll(en, dis);
        }
        selectButtons.getChildren().addAll(
                Ui.button(Lang.t("删除"), Ui.BTN_RED, () -> deleteEntries(chosen)),
                Ui.button(Lang.t("取消"), Ui.BTN_NORMAL, () -> {
                    selected.clear();
                    for (Region b : bars.values()) b.setVisible(false);
                    updateSelectionUi();
                }));
    }

    private void showSelectBar(boolean show) {
        if (show == selectShown) return;
        selectShown = show;
        if (selectAnim != null) selectAnim.stop();
        if (show) {
            if (!selectBar.isVisible() || selectBar.getOpacity() < 0.05) {
                selectBar.setOpacity(0);
                selectBar.setTranslateY(24);
            }
            selectBar.setVisible(true);
            selectAnim = Ui.animateSelectBar(selectBar, true);
            if (selectAnim == null) {
                selectBar.setOpacity(1);
                selectBar.setTranslateY(0);
            }
        } else {
            selectAnim = Ui.animateSelectBar(selectBar, false);
            if (selectAnim == null) {
                selectBar.setVisible(false);
                selectBar.setOpacity(1);
                selectBar.setTranslateY(0);
            } else {
                selectAnim.setOnFinished(e -> {
                    if (!selectShown) {
                        selectBar.setVisible(false);
                        selectBar.setOpacity(1);
                        selectBar.setTranslateY(0);
                    }
                });
            }
        }
    }

    private void hideSelectBarNow() {
        selectShown = false;
        if (selectAnim != null) {
            selectAnim.stop();
            selectAnim = null;
        }
        selectBar.setVisible(false);
        selectBar.setOpacity(1);
        selectBar.setTranslateY(0);
    }

    private void applyUpdates(List<Entry> list) {
        List<Path> files = new ArrayList<>();
        List<ResourceVersion> versions = new ArrayList<>();
        for (Entry e : list) {
            files.add(e.path);
            versions.add(e.update);
        }
        selected.clear();
        for (Region b : bars.values()) b.setVisible(false);
        updateSelectionUi();
        host.updateFiles(files, versions);
    }

    private void confirmUpdate(Entry e) {
        if (e.update == null) return;
        String message = Lang.tf("是否要更新 %s？", e.name) + "\n\n"
                + Lang.tf("当前版本：%s", e.fileName) + "\n"
                + Lang.tf("最新版本：%s", e.update.fileName == null ? e.update.version : e.update.fileName);
        Dialogs.confirm(win, Lang.t("更新确认"), message, () -> applyUpdates(List.of(e)), false);
    }

    private void toggleEntry(Entry e) {
        if (busy) return;
        Path target = toggledPath(e);
        if (target == null) return;
        try {
            if (Files.exists(target)) {
                Dialogs.message(win, Lang.t("存在文件冲突"),
                        Lang.tf("存在启用与禁用两份：\n - %s\n - %s\n\n内容不同，请删除或重命名其一。",
                                target.getFileName(), e.fileName));
                return;
            }
            Files.move(e.path, target);
            emitContentChange("toggle", e.fileName, 1, e.disabled);
            win.toast(e.disabled ? Lang.t("已启用：") : Lang.t("已禁用："), target.getFileName().toString(), 1);
            reload();
        } catch (Exception ex) {
            win.toast(Lang.t("操作失败"), String.valueOf(ex.getMessage()), 3);
        }
    }

    private void setEnabled(List<Entry> list, boolean enable) {
        if (busy) return;
        int changed = 0;
        for (Entry e : list) {
            if (e.folder || e.error) continue;
            if (enable == !e.disabled) continue;
            Path target = toggledPath(e);
            if (target == null) continue;
            if (Files.exists(target)) {
                win.toast(Lang.t("存在文件冲突"), target.getFileName().toString(), 2);
                continue;
            }
            try {
                Files.move(e.path, target);
                changed++;
            } catch (Exception ex) {
                win.toast(Lang.t("操作失败"), String.valueOf(ex.getMessage()), 3);
            }
        }
        if (changed > 0) {
            emitContentChange(enable ? "enable" : "disable", "", changed, enable);
            selected.clear();
            reload();
        }
    }

    private void emitContentChange(String action, String file, int count, boolean enabled) {
        Data.Instance ins = Data.get().instance();
        Plugins.emit(LauncherEvents.INSTANCE_CONTENT_CHANGE,
                "instance", ins == null || ins.name == null ? "" : ins.name,
                "kind", kind == null ? "" : kind,
                "action", action == null ? "" : action,
                "file", file == null ? "" : file,
                "count", count,
                "enabled", enabled);
    }

    private Path toggledPath(Entry e) {
        String fn = e.fileName;
        String lower = fn.toLowerCase(Locale.ROOT);
        if (e.disabled) {
            if (lower.endsWith(".disabled")) return e.path.resolveSibling(fn.substring(0, fn.length() - 9));
            if (lower.endsWith(".old")) return e.path.resolveSibling(fn.substring(0, fn.length() - 4));
            return null;
        }
        return e.path.resolveSibling(fn + ".disabled");
    }

    private void deleteEntries(List<Entry> targets) {
        if (targets.isEmpty() || busy) return;
        String name = targets.size() == 1 ? targets.get(0).name : String.valueOf(targets.size());
        Dialogs.confirm(win, Lang.t("删除"), Lang.tf("确定要删除 %s 吗？", name), () -> {
            Threads.start("TCL-Comp-Delete", () -> {
                int failed = 0;
                for (Entry e : targets) {
                    boolean ok = Shell.deleteToRecycleBin(e.path.toString());
                    if (!ok) {
                        try {
                            if (e.folder) {
                                if (Io.deleteTreeChecked(e.path) != null) failed++;
                            } else if (!Files.deleteIfExists(e.path)) {
                                failed++;
                            }
                        } catch (Exception ex) {
                            failed++;
                        }
                    }
                }
                int fFailed = failed;
                javafx.application.Platform.runLater(() -> {
                    selected.clear();
                    if (fFailed > 0) win.toast(Lang.t("删除失败"), Lang.tf("%d 项未能删除", fFailed), 3);
                    else win.toast(Lang.t("已删除"), name, 1);
                    int removedCount = targets.size() - fFailed;
                    if (removedCount > 0) emitContentChange("delete", "", removedCount, false);
                    if (alive()) host.refreshPage();
                });
            });
        }, true);
    }

    private void openLocation(Entry e) {
        Shell.openFolder(e.folder ? e.path.toString() : String.valueOf(e.path.getParent()));
    }

    private void showInfo(Entry e) {
        VBox card = new VBox(6);
        card.setPadding(new Insets(18, 20, 14, 20));
        card.setPrefWidth(470);
        card.setBackground(Ui.fill(Theme.dialogBg, 12));
        card.setEffect(Theme.shadow(22, 4, 0.32, Theme.text));
        Label title = Ui.bold(e.name, 17, Theme.accentText());
        title.setWrapText(true);
        Label body = Ui.label(buildInfoText(e), 12.5, Theme.gray1);
        body.setWrapText(true);
        body.setMaxWidth(430);
        FlowPane actions = Ui.buttonRow(10);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getChildren().add(Ui.button(Lang.t("返回"), Ui.BTN_THEME, () -> {
            win.setModalCloseHook(null);
            win.closeModal();
        }));
        card.getChildren().addAll(title, body, actions);
        win.showModal(card, true);
    }

    private String buildInfoText(Entry e) {
        List<String> lines = new ArrayList<>();
        if (e.folder) {
            lines.add(Lang.tf("路径：%s", e.path));
            return String.join("\n", lines);
        }
        if (!e.authors.isEmpty()) lines.add(Lang.tf("作者：%s", e.authors));
        if (!e.loader.isEmpty()) lines.add(Lang.tf("加载器：%s", e.loader));
        lines.add(Lang.tf("文件：%s（%s）", e.fileName, sizeText(e.size)));
        if (!e.version.isEmpty()) lines.add(Lang.tf("版本：%s", e.version));
        if (!e.description.isEmpty()) lines.add(e.description);
        if (!e.modId.isEmpty()) lines.add(Lang.tf("模组 ID：%s", e.modId));
        if (e.nested > 0) lines.add(Lang.tf("内嵌 Jar-in-Jar：%d 个", e.nested));
        if (e.update != null) lines.add(Lang.t("发现更新") + "：" + (e.update.fileName == null ? e.update.version : e.update.fileName));
        if (lines.isEmpty()) lines.add(e.name);
        return String.join("\n", lines);
    }

    private static String sizeText(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024L * 1024) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024));
    }

    private void installFromFiles() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(switch (kind) {
            case "resourcepacks" -> Lang.t("选择要安装的资源包");
            case "shaderpacks" -> Lang.t("选择要安装的光影包");
            case "schematics" -> Lang.t("选择要安装的投影原理图");
            case "datapacks" -> Lang.t("选择要安装的数据包");
            default -> Lang.t("选择要安装的模组");
        });
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(itemLabel, switch (kind) {
            case "resourcepacks", "shaderpacks", "datapacks" -> new String[]{"*.zip"};
            case "schematics" -> new String[]{"*.litematic", "*.schem", "*.schematic", "*.nbt"};
            default -> new String[]{"*.jar", "*.litemod", "*.disabled", "*.old"};
        }));
        List<File> files = chooser.showOpenMultipleDialog(win.stage);
        if (files == null || files.isEmpty()) return;
        List<Path> paths = new ArrayList<>();
        for (File f : files) paths.add(f.toPath());
        install(paths);
    }

    private void install(List<Path> files) {
        Path dir = currentDir();
        try {
            Files.createDirectories(dir);
        } catch (Exception e) {
            win.toast(Lang.t("无法打开文件夹"), String.valueOf(e.getMessage()), 3);
            return;
        }
        Threads.start("TCL-Comp-Install", () -> {
            int installed = 0;
            String lastFailed = null;
            for (Path file : files) {
                String fn = file.getFileName().toString();
                String lower = fn.toLowerCase(Locale.ROOT);
                boolean ok = switch (kind) {
                    case "resourcepacks", "shaderpacks", "datapacks" -> lower.endsWith(".zip");
                    case "schematics" -> lower.endsWith(".litematic") || lower.endsWith(".schem")
                            || lower.endsWith(".schematic") || lower.endsWith(".nbt");
                    default -> lower.endsWith(".jar") || lower.endsWith(".litemod")
                            || lower.endsWith(".disabled") || lower.endsWith(".old");
                };
                if (!ok) {
                    lastFailed = Lang.tf("不支持的文件格式：%s", fn);
                    continue;
                }
                String name = fn;
                if ("mods".equals(kind)) {
                    if (lower.endsWith(".disabled")) name = fn.substring(0, fn.length() - 9);
                    else if (lower.endsWith(".old")) name = fn.substring(0, fn.length() - 4);
                    if (!name.contains(".")) name += ".jar";
                }
                Path target = dir.resolve(name).normalize();
                if (!target.startsWith(dir)) continue;
                try {
                    Files.copy(file, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    installed++;
                } catch (Exception ex) {
                    lastFailed = ex.getMessage();
                }
            }
            final int done = installed;
            final String fail = lastFailed;
            javafx.application.Platform.runLater(() -> {
                if (done > 0) win.toast(Lang.tf("已安装 %d 个%s！", done, itemLabel), "", 1);
                else if (fail != null) win.toast(Lang.t("安装失败"), fail, 3);
                if (alive()) host.refreshPage();
            });
        });
    }

    private void exportInfo() {
        String[] options = {Lang.t("TXT 格式"), Lang.t("CSV 格式")};
        Dialogs.select(win, Lang.t("导出信息"), options, Lang.t("确定"), Lang.t("取消"), false, idx -> {
            boolean csv = idx == 1;
            FileChooser chooser = new FileChooser();
            chooser.setTitle(Lang.t("选择保存位置"));
            chooser.setInitialFileName(csv ? "resource.csv" : "resource.txt");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(csv ? "CSV 文件(*.csv)" : "文本文件(*.txt)",
                    csv ? "*.csv" : "*.txt"));
            File file = chooser.showSaveDialog(win.stage);
            if (file == null) return;
            final List<Entry> snapshot = new ArrayList<>(entries);
            Threads.start("TCL-Comp-Export", () -> {
                try (BufferedWriter writer = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
                    if (csv) {
                        writer.write("文件名,资源名称,资源版本,Mod ID,文件大小（字节）,文件路径");
                        writer.newLine();
                    }
                    for (Entry e : snapshot) {
                        if (csv) {
                            writer.write(String.join(",",
                                    csvEscape(e.fileName), csvEscape(e.name), csvEscape(e.version),
                                    csvEscape(e.modId), String.valueOf(e.size), csvEscape(e.path.toString())));
                        } else {
                            writer.write(e.fileName);
                        }
                        writer.newLine();
                    }
                    javafx.application.Platform.runLater(() -> {
                        win.toast(Lang.t("已导出："), file.getName(), 1);
                        Shell.openFolder(String.valueOf(file.toPath().getParent()));
                    });
                } catch (Exception ex) {
                    javafx.application.Platform.runLater(() -> win.toast(Lang.t("导出失败"), String.valueOf(ex.getMessage()), 3));
                }
            });
        });
    }

    private static String csvEscape(String s) {
        if (s == null) return "";
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    private void startUpdateChecks() {
        if ("schematics".equals(kind) || "datapacks".equals(kind)) return;
        Data.Instance ins = Data.get().instance();
        String mc = ins == null ? "" : InstanceMeta.gameVersion(ins);
        String loader = ins == null ? "" : InstanceMeta.loader(ins).toLowerCase(Locale.ROOT);
        if ("legacyfabric".equals(loader)) loader = "fabric";
        final String fMc = mc, fLoader = loader;
        List<Entry> todo = new ArrayList<>();
        for (Entry e : entries) {
            if (e.folder || e.disabled || e.error) continue;
            String key = cacheKey(e.path);
            if (!UPDATE_CHECKED.contains(key) && todo.size() < 60) todo.add(e);
        }
        if (todo.isEmpty()) return;
        Threads.start("TCL-Comp-UpdateScan", () -> {
            for (Entry e : todo) {
                if (!alive()) return;
                String key = cacheKey(e.path);
                try {
                    String hash = GameLauncher.sha1Of(e.path);
                    String[] hit = Modrinth.checkUpdateBySha1(hash);
                    ResourceVersion pick = null;
                    if (hit != null) {
                        List<Object> versions = Modrinth.projectVersions(hit[0]);
                        for (Object o : versions) {
                            ResourceVersion rv = ResourceVersion.fromModrinthJson(Json.obj(o), "mod");
                            if (rv.downloadUrls.isEmpty()) continue;
                            if (rv.hash != null && rv.hash.equalsIgnoreCase(hash)) break;
                            if (!rv.gameVersions.isEmpty() && !fMc.isEmpty() && !rv.gameVersions.contains(fMc)) continue;
                            if ("mods".equals(kind) && !rv.loaders.isEmpty() && !fLoader.isEmpty() && !"原版".equals(fLoader)) {
                                boolean match = false;
                                for (String l : rv.loaders) if (l.equalsIgnoreCase(fLoader)) { match = true; break; }
                                if (!match) continue;
                            }
                            if (rv.releaseType != 0) continue;
                            pick = rv;
                            break;
                        }
                    }
                    UPDATE_CHECKED.add(key);
                    if (pick != null) UPDATE_CACHE.put(key, pick);
                    ResourceVersion found = pick;
                    if (found != null) {
                        javafx.application.Platform.runLater(() -> {
                            if (!alive()) return;
                            e.update = found;
                            if (filter == 3) rebuildVisible();
                            renderFilters();
                            renderList();
                            updateSelectionUi();
                        });
                    }
                } catch (Exception ignored) {
                    UPDATE_CHECKED.add(key);
                }
            }
        });
    }

    private static String cacheKey(Path path) {
        try {
            return path.toAbsolutePath() + "|" + Files.getLastModifiedTime(path).toMillis() + "|" + Files.size(path);
        } catch (Exception e) {
            return path.toAbsolutePath().toString();
        }
    }

    boolean acceptDrop(List<Path> files) {
        List<Path> accepted = new ArrayList<>();
        for (Path p : files) {
            String lower = p.getFileName().toString().toLowerCase(Locale.ROOT);
            boolean ok = switch (kind) {
                case "resourcepacks", "shaderpacks", "datapacks" -> lower.endsWith(".zip");
                case "schematics" -> lower.endsWith(".litematic") || lower.endsWith(".schem")
                        || lower.endsWith(".schematic") || lower.endsWith(".nbt");
                default -> lower.endsWith(".jar") || lower.endsWith(".litemod")
                        || lower.endsWith(".disabled") || lower.endsWith(".old");
            };
            if (ok) accepted.add(p);
        }
        if (accepted.isEmpty()) return false;
        install(accepted);
        return true;
    }
}
