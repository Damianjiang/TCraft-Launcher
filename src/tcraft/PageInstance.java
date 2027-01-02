package tcraft;

import tcraft.api.LauncherEvents;

import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class PageInstance implements Page {

    private final MainWindow win;
    private final Data data = Data.get();
    private final boolean selectMode;
    private boolean gridView;
    private String query = "";
    private PauseTransition searchDebounce;
    private int sortMode = 0;
    private String collectionFilter = "";
    private int pageNo = 0;
    private HBox collectionChips;
    private ScrollPane collectionBar;

    public PageInstance(MainWindow win) {
        this(win, false);
    }

    public PageInstance(MainWindow win, boolean selectMode) {
        this.win = win;
        this.selectMode = selectMode;
        this.gridView = data.getBool("UiInstanceGridView", false);
        this.sortMode = Math.max(0, Math.min(3, data.getInt("UiInstanceSort", 0)));
    }

    @Override
    public double leftWidth() {
        return 300;
    }

    @Override
    public Node left() {
        return buildFolderPanel(win);
    }

    @Override
    public Node right() {
        VBox page = new VBox();
        page.setFillWidth(true);
        page.setMaxWidth(Double.MAX_VALUE);
        page.setMaxHeight(Double.MAX_VALUE);

        Ui.SearchBox search = Ui.searchBox("搜索实例");
        search.textProperty().addListener((o, a, b) -> {
            query = b == null ? "" : b.toLowerCase(java.util.Locale.ROOT);
            pageNo = 0;
            if (searchDebounce == null) {
                searchDebounce = new PauseTransition(Duration.millis(180));
                searchDebounce.setOnFinished(e -> refreshList());
            }
            searchDebounce.playFromStart();
        });
        ComboBox<String> sort = Ui.combo(new String[]{"最近游玩", "名称 A→Z", "版本 新→旧", "安装时间"}, sortMode);
        double sortWidth = Lang.mode == 1 ? 175 : 116;
        sort.setPrefWidth(sortWidth);
        sort.setMinWidth(sortWidth);
        sort.setPrefHeight(30);
        sort.setOnAction(e -> {
            sortMode = Math.max(0, sort.getSelectionModel().getSelectedIndex());
            data.set("UiInstanceSort", sortMode);
            pageNo = 0;
            refreshList();
        });

        HBox toolIcons = new HBox(0);
        toolIcons.setAlignment(Pos.CENTER);
        toolIcons.setPadding(new Insets(2));
        toolIcons.setBackground(Ui.fill(Theme.cardBg, 18));
        toolIcons.getChildren().addAll(
                Ui.iconButton("grid-2x2", 30, 14, "切换为网格视图", () -> {
                    gridView = !gridView;
                    data.set("UiInstanceGridView", gridView);
                    pageNo = 0;
                    refreshList();
                }),
                Ui.iconButton("refresh-cw", 30, 14, "刷新实例列表", () -> win.refreshRightWithLoading()),
                Ui.iconButton("download", 30, 14, "下载新版本", () -> win.openPage("download", true)),
                Ui.iconButton("package", 30, 14, "导入整合包", () -> importModpack(win)),
                Ui.iconButton("folder-open", 30, 14, "打开游戏目录", () -> openFolder(data.gameDir))
        );

        HBox toolbar = new HBox(10);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setMaxWidth(Double.MAX_VALUE);
        toolbar.setPadding(new Insets(14, 25, 4, 25));
        HBox.setHgrow(search, Priority.ALWAYS);
        // Min width fits the prompt, icon and clear button even when the font scales up.
        search.setMinWidth(160);
        search.setPrefWidth(260);
        boolean narrow = win.stage.getWidth() < 760;
        javafx.scene.layout.Region toolbarRoot = toolbar;
        if (narrow) {
            toolbar.getChildren().addAll(search, sort);
            HBox toolsRow = new HBox(8, toolIcons);
            toolsRow.setAlignment(Pos.CENTER_LEFT);
            toolsRow.setPadding(new Insets(0, 25, 2, 25));
            VBox toolbarBox = new VBox(2, toolbar, toolsRow);
            toolbarBox.setMaxWidth(Double.MAX_VALUE);
            toolbarRoot = toolbarBox;
        } else {
            toolbar.getChildren().addAll(search, sort, toolIcons);
        }

        collectionChips = new HBox(6);
        collectionChips.setAlignment(Pos.CENTER_LEFT);
        collectionChips.setPadding(new Insets(2, 0, 2, 0));
        collectionBar = Ui.scroll(collectionChips);
        collectionBar.setFitToHeight(true);
        collectionBar.setVbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
        collectionBar.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.AS_NEEDED);
        collectionBar.setMinHeight(36);
        collectionBar.setPrefHeight(36);
        collectionBar.setMaxHeight(36);
        collectionBar.setVisible(false);
        collectionBar.setManaged(false);
        VBox.setMargin(collectionBar, new Insets(0, 25, 0, 25));

        ScrollPane scroll = Ui.scroll(new StackPane());
        scroll.setVbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.AS_NEEDED);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        VBox.setMargin(scroll, new Insets(4, 25, 14, 25));

        page.getChildren().addAll(toolbarRoot, collectionBar, scroll);
        this.refreshRunner = () -> {
            refreshCollectionBar();
            StackPane back = new StackPane();
            back.setBackground(Ui.fill(Theme.cardBg, 8));
            back.setMaxWidth(Double.MAX_VALUE);
            back.getChildren().add(buildList());
            scroll.setContent(back);
        };
        refreshRunner.run();
        return page;
    }

    private Runnable refreshRunner;

    @Override
    public void onHide() {
        if (searchDebounce != null) searchDebounce.stop();
    }

    private void refreshList() {
        pageNo = 0;
        renderList();
    }

    private void renderList() {
        if (refreshRunner != null) refreshRunner.run();
    }

    private void refreshCollectionBar() {
        if (collectionBar == null || collectionChips == null) return;
        List<String> all = InstanceMeta.CollectionsStore.listAll();
        if (!collectionFilter.isEmpty() && !all.contains(collectionFilter)) collectionFilter = "";
        collectionChips.getChildren().clear();
        if (all.isEmpty()) {
            collectionBar.setVisible(false);
            collectionBar.setManaged(false);
            return;
        }
        collectionBar.setVisible(true);
        collectionBar.setManaged(true);
        collectionChips.getChildren().add(collectionChip("全部", ""));
        for (String one : all) collectionChips.getChildren().add(collectionChip(one, one));
    }

    private Node collectionChip(String text, String value) {
        boolean selected = collectionFilter.equals(value);
        Label lab = Ui.label(text, 12.5, selected ? Color.WHITE : Theme.text);
        lab.setMaxWidth(160);
        StackPane chip = new StackPane(lab);
        chip.setPadding(new Insets(4, 13, 5, 13));
        chip.setBackground(Ui.fill(selected ? Theme.accent : Theme.cardBg, 13));
        chip.setCursor(Cursor.HAND);
        if (selected) chip.setEffect(Theme.shadow(8, 1, 0.18, Theme.text));
        chip.setOnMouseClicked(e -> {
            if (collectionFilter.equals(value)) return;
            collectionFilter = value;
            pageNo = 0;
            refreshList();
        });
        if (!value.isEmpty()) {
            Ui.tooltip(chip, value + Lang.t("（右键可重命名或删除）"));
            chip.setOnContextMenuRequested(e -> {
                Ui.menuCard(chip,
                        Ui.MenuRow.of("重命名合集…", "pencil", () -> renameCollection(value)),
                        Ui.MenuRow.of("删除合集", "trash-2", () -> deleteCollection(value)));
                e.consume();
            });
        } else {
            Ui.tooltip(chip, "显示全部实例");
        }
        return chip;
    }

    private void renameCollection(String oldName) {
        Dialogs.input(win, "重命名合集", "所有实例上的这个标签会一起改。", oldName, name -> {
            if (name == null || name.equals(oldName)) return;
            String error = InstanceMeta.CollectionsStore.validateName(name, oldName);
            if (!error.isEmpty()) {
                win.toast("重命名失败", error, 2);
                return;
            }
            InstanceMeta.CollectionsStore.rename(oldName, name);
            if (oldName.equals(collectionFilter)) collectionFilter = name;
            refreshList();
            win.toast("合集已重命名", name, 1);
        });
    }

    private void deleteCollection(String name) {
        Dialogs.confirm(win, "删除合集",
                Lang.tf("确定要删除合集「%s」吗？\n只会删掉这个标签，实例本身与其文件不受影响。", name),
                () -> {
                    InstanceMeta.CollectionsStore.delete(name);
                    if (name.equals(collectionFilter)) collectionFilter = "";
                    refreshList();
                    win.toast("合集已删除", name, 1);
                }, true);
    }

    private void rebuild() {
        win.openPage(win.currentKey, false);
    }

    private Node buildList() {
        VBox all = new VBox(1);
        all.setMaxWidth(Double.MAX_VALUE);
        all.setPadding(new Insets(4, 6, 8, 6));
        List<Data.Instance> visible = filtered();
        if (visible.isEmpty()) {
            VBox empty = new VBox(10);
            empty.setAlignment(Pos.CENTER);
            empty.setMaxWidth(Double.MAX_VALUE);
            empty.setPadding(new Insets(60, 20, 60, 20));
            boolean folderEmpty = data.instances.stream()
                    .noneMatch(i -> belongsTo(i.folder, data.gameDir));
            Label title = Ui.bold(folderEmpty ? "无可用版本" : "没有匹配的实例", 19, Theme.accent);
            Label sub = Ui.label(folderEmpty
                    ? "未找到游戏版本，先下载或「添加文件夹」。"
                    : "换个关键词试试吧。", 12.5, Theme.gray2);
            sub.setWrapText(true);
            sub.setMaxWidth(420);
            empty.getChildren().addAll(title, sub);
            if (folderEmpty) {
                empty.getChildren().add(Ui.button("下载游戏", Ui.BTN_HIGHLIGHT, () -> win.openPage("download", true)));
            }
            all.getChildren().add(empty);
            return all;
        }
        final int pageSize = gridView ? 12 : 20;
        int pages = Math.max(1, (visible.size() + pageSize - 1) / pageSize);
        pageNo = Math.max(0, Math.min(pageNo, pages - 1));
        int from = pageNo * pageSize;
        int to = Math.min(from + pageSize, visible.size());
        List<Data.Instance> pageItems = visible.subList(from, to);
        if (gridView) {
            FlowPane flow = new FlowPane(10, 10);
            flow.setPadding(new Insets(8));
            for (Data.Instance ins : pageItems) flow.getChildren().add(instanceCard(ins));
            all.getChildren().add(flow);
        } else {
            List<Data.Instance> fav = new ArrayList<>();
            List<Data.Instance> modded = new ArrayList<>();
            List<Data.Instance> normal = new ArrayList<>();
            for (Data.Instance ins : pageItems) {
                String loader = InstanceMeta.loader(ins);
                if (ins.favorite) fav.add(ins);
                else if (loader != null && !"原版".equals(loader) && !loader.isEmpty()) modded.add(ins);
                else normal.add(ins);
            }
            addGroup(all, "收藏夹", fav);
            addGroup(all, "可安装 Mod", modded);
            addGroup(all, "未分类", normal);
        }
        if (pages > 1) {
            Node pager = Ui.pager(pageNo, pages, visible.size(), page -> {
                pageNo = page;
                renderList();
            });
            VBox.setMargin(pager, new Insets(8, 6, 4, 6));
            all.getChildren().add(pager);
        }
        return all;
    }

    private void addGroup(VBox parent, String name, List<Data.Instance> list) {
        if (list.isEmpty()) return;
        Label header = Ui.bold(Lang.t(name) + " · " + list.size(), 12, Theme.gray2);
        VBox.setMargin(header, new Insets(7, 8, 3, 8));
        parent.getChildren().add(header);
        for (Data.Instance ins : list) parent.getChildren().add(instanceRow(ins));
    }

    private static boolean belongsTo(String folder, String gameDir) {
        if (folder == null || folder.isEmpty() || gameDir == null || gameDir.isEmpty()) return true;
        try {
            java.nio.file.Path f = java.nio.file.Paths.get(folder).toAbsolutePath().normalize();
            java.nio.file.Path g = java.nio.file.Paths.get(gameDir).toAbsolutePath().normalize();
            if (f.equals(g)) return true;
            if (!f.startsWith(g)) return false;
            String rel = g.relativize(f).toString().replace('\\', '/').toLowerCase(java.util.Locale.ROOT);
            return rel.startsWith("tcl/instances/") || rel.equals("tcl/instances");
        } catch (Exception e) {
            return false;
        }
    }

    private List<Data.Instance> filtered() {
        List<Data.Instance> list = new ArrayList<>();
        for (Data.Instance ins : data.instances) {
            if (!belongsTo(ins.folder, data.gameDir)) continue;
            if (query.isEmpty() || ins.name.toLowerCase(java.util.Locale.ROOT).contains(query)) {
                if (collectionFilter.isEmpty() || InstanceMeta.collections(ins).contains(collectionFilter)) {
                    list.add(ins);
                }
            }
        }
        switch (sortMode) {
            case 1 -> list.sort(Comparator.comparing(a -> a.name.toLowerCase(java.util.Locale.ROOT)));
            case 2 -> list.sort((a, b) -> ResourceVersion.compareVersion(b.version, a.version));
            case 3 -> list.sort((a, b) -> Long.compare(addedAtOf(b), addedAtOf(a)));
            default -> list.sort((a, b) -> Long.compare(b.lastPlayed, a.lastPlayed));
        }
        return list;
    }

    // Old configs lack addedAt; fall back to lastPlayed
    private static long addedAtOf(Data.Instance ins) {
        return ins.addedAt > 0 ? ins.addedAt : ins.lastPlayed;
    }

    private Node instanceRow(Data.Instance ins) {
        Node icon = Ui.image(InstanceMeta.icon(ins), 30, 30, true);
        Ui.ListItem item = new Ui.ListItem(icon, ins.name, ins.subtitle(), 46);
        StackPane more = Ui.iconButton("more-vertical", 26, 15, "更多", null);
        more.setOnMouseClicked(e -> {
            showInstanceMenu(more, ins);
            e.consume();
        });
        HBox.setMargin(more, new Insets(0, 4, 0, 0));
        item.addAction(more);
        item.setOnMouseClicked(e -> chooseInstance(ins));
        if (data.instances.indexOf(ins) == data.selectedInstance) item.setSelected(true);
        String tag = InstanceMeta.colorTag(ins);
        if (tag.isEmpty()) return item;
        javafx.scene.shape.Rectangle bar = new javafx.scene.shape.Rectangle(4, 28);
        bar.setArcWidth(4);
        bar.setArcHeight(4);
        bar.setFill(colorOf(tag));
        bar.setMouseTransparent(true);
        HBox host = new HBox(4, bar, item);
        host.setAlignment(Pos.CENTER_LEFT);
        HBox.setMargin(bar, new Insets(0, 0, 0, 2));
        HBox.setHgrow(item, Priority.ALWAYS);
        item.setMaxWidth(Double.MAX_VALUE);
        return host;
    }

    private static Color colorOf(String hex) {
        try {
            return Color.web(hex);
        } catch (Exception e) {
            return Theme.gray3;
        }
    }

    private Node instanceCard(Data.Instance ins) {
        VBox card = new VBox(0);
        card.setPadding(Insets.EMPTY);
        card.setPrefSize(180, 108);
        card.setBackground(Ui.fill(Theme.cardBg, 9));
        card.setBorder(Ui.border(Theme.accentPale, 9, 1));
        card.setCursor(Cursor.HAND);
        VBox inner = new VBox(5);
        inner.setPadding(new Insets(12));
        StackPane iconBox = new StackPane(Ui.image(InstanceMeta.icon(ins), 38, 38, true));
        iconBox.setAlignment(Pos.CENTER_LEFT);
        Label name = Ui.bold(ins.name, 13, Theme.text);
        Label sub = Ui.label(ins.subtitle(), 11, Theme.gray2);
        sub.setWrapText(true);
        sub.setMaxWidth(156);
        inner.getChildren().addAll(iconBox, name, sub);
        String tag = InstanceMeta.colorTag(ins);
        if (!tag.isEmpty()) {
            Region bar = new Region();
            bar.setMinHeight(4);
            bar.setPrefHeight(4);
            bar.setMaxHeight(4);
            bar.setMaxWidth(Double.MAX_VALUE);
            bar.setMouseTransparent(true);
            bar.setBackground(new Background(new BackgroundFill(colorOf(tag),
                    new CornerRadii(9, 9, 0, 0, false), Insets.EMPTY)));
            card.getChildren().add(bar);
        }
        card.getChildren().add(inner);
        card.setOnMouseClicked(e -> chooseInstance(ins));
        card.setOnMouseEntered(e -> card.setBackground(Ui.fill(Theme.rowHoverBg(), 9)));
        card.setOnMouseExited(e -> card.setBackground(Ui.fill(Theme.cardBg, 9)));
        return card;
    }

    // Resolve a stale row to the same instance by name and folder instead of silently picking index 0
    static int indexOfInstance(Data data, Data.Instance ins) {
        int idx = data.instances.indexOf(ins);
        if (idx >= 0 || ins == null) return idx;
        for (int i = 0; i < data.instances.size(); i++) {
            Data.Instance other = data.instances.get(i);
            if (other.name == null || !other.name.equals(ins.name)) continue;
            String left = ins.folder == null || ins.folder.isEmpty() ? data.gameDir : ins.folder;
            String right = other.folder == null || other.folder.isEmpty() ? data.gameDir : other.folder;
            if (Data.samePath(left, right)) return i;
        }
        return -1;
    }

    private void chooseInstance(Data.Instance ins) {
        int index = indexOfInstance(data, ins);
        if (index < 0) {
            win.toast("实例列表已更新", "请重新选择实例。", 2);
            refreshList();
            return;
        }
        data.selectInstance(index);
        data.save();
        if (selectMode) {
            win.toast("版本选择", Lang.t("已选择 ") + ins.name, 1);
            win.openPage("launch", true);
        } else if (data.getBool("UiHiddenFunctionInstanceModify", false)) {
            win.launchGame();
        } else {
            data.instanceSection = "overview";
            win.openInstanceSetup();
        }
    }

    private void showInstanceMenu(Node anchor, Data.Instance ins) {
        Ui.menuCard(anchor, instanceRows(anchor, ins).toArray(new Ui.MenuRow[0]));
    }

    // Rebuild in place on return
    private List<Ui.MenuRow> instanceRows(Node anchor, Data.Instance ins) {
        List<Ui.MenuRow> rows = new ArrayList<>();
        rows.add(Ui.MenuRow.of("启动游戏", "play", () -> {
            int index = indexOfInstance(data, ins);
            if (index < 0) {
                win.toast("实例列表已更新", "请重新选择实例。", 2);
                return;
            }
            data.selectInstance(index);
            data.save();
            win.launchGame();
        }));
        rows.add(Ui.MenuRow.separator());
        if (!data.getBool("UiHiddenFunctionInstanceModify", false)) {
            rows.add(Ui.MenuRow.of("实例设置", "settings", () -> {
                int index = indexOfInstance(data, ins);
                if (index < 0) {
                    win.toast("实例列表已更新", "请重新选择实例。", 2);
                    return;
                }
                data.selectInstance(index);
                data.instanceSection = "overview";
                data.save();
                win.openInstanceSetup();
            }));
        }
        rows.add(Ui.MenuRow.of("升级游戏与加载器", "arrow-up", () -> {
            int index = indexOfInstance(data, ins);
            if (index < 0) {
                win.toast("实例列表已更新", "请重新选择实例。", 2);
                return;
            }
            data.selectInstance(index);
            data.instanceSection = "upgrade";
            data.save();
            win.openInstanceSetup();
        }));
        rows.add(Ui.MenuRow.of("重命名", "pencil", () -> renameInstance(ins)));
        rows.add(Ui.MenuRow.of("复制实例", "copy", () -> duplicateInstance(ins)));
        rows.add(Ui.MenuRow.of("备份为压缩包", "archive", () -> backupInstance(ins)));
        rows.add(Ui.MenuRow.of("导出整合包", "package", () -> exportInstance(ins)));
        rows.add(Ui.MenuRow.of("更换图标", "image", () -> changeIcon(ins)));
        rows.add(Ui.MenuRow.of("颜色标签", "palette", () -> Dialogs.colorTag(win, ins, this::refreshList)));
        rows.add(Ui.MenuRow.submenu("加入合集", "layers", () -> showCollectionMenu(Ui.activeMenu(), anchor, ins)));
        rows.add(Ui.MenuRow.of("打开实例文件夹", "folder-open", () -> openFolder(Isolation.run(ins).toString())));
        rows.add(Ui.MenuRow.of("创建桌面快捷方式", "external-link", () -> createInstanceShortcut(ins)));
        rows.add(Ui.MenuRow.of(ins.favorite ? "取消收藏" : "加入收藏夹", "heart", () -> {
            ins.favorite = !ins.favorite;
            data.save();
            Plugins.emit(LauncherEvents.INSTANCE_FAVORITE,
                    "name", ins.name == null ? "" : ins.name,
                    "favorite", ins.favorite);
            refreshList();
        }));
        rows.add(Ui.MenuRow.separator());
        rows.add(Ui.MenuRow.of("删除", "trash-2", () -> {
            java.nio.file.Path dir = Isolation.deletableDir(ins);
            boolean shared = versionDirShared(ins, dir);
            java.nio.file.Path runDir = Isolation.run(ins).toAbsolutePath().normalize();
            boolean runShared = runDirShared(ins, runDir);
            String extra;
            if (dir != null) {
                if (shared) {
                    extra = runShared
                            ? Lang.t("\n该版本目录仍被其他实例使用，只删除实例配置，不删除磁盘文件，备份保留。")
                            : Lang.t("\n该版本目录仍被其他实例作为依赖使用，只删除实例配置和本实例的备份，不删除磁盘文件。");
                } else {
                    extra = Lang.tf("\n同时删除磁盘目录（不可恢复）：\n%s", dir)
                            + Lang.t("\n该实例的备份也会一并删除。");
                }
            } else {
                extra = Lang.t("\n当前未开启版本隔离，共享游戏目录不会被删除。")
                        + (runShared ? Lang.t("\n该实例与其它实例共用目录，备份会保留。")
                        : Lang.t("\n该实例的备份也会一并删除。"));
            }
            Dialogs.confirm(win, "删除实例",
                    Lang.tf("确定要删除实例「%s」吗？%s", ins.name, extra), () -> {
                        int removed = data.instances.indexOf(ins);
                        if (removed < 0) return;
                        data.instances.remove(removed);
                        if (removed < data.selectedInstance) data.selectedInstance--;
                        else if (removed == data.selectedInstance && data.selectedInstance >= data.instances.size()) {
                            data.selectInstance(Math.max(0, data.instances.size() - 1));
                        }
                        data.save();
                        Plugins.emit(LauncherEvents.INSTANCE_DELETE,
                                "name", ins.name == null ? "" : ins.name,
                                "version", ins.version == null ? "" : ins.version,
                                "folder", dir == null ? "" : dir.toString());
                        if (!runShared || (dir != null && !shared)) {
                            Threads.start("TCL-Instance-Delete", () -> {
                                Exception err = null;
                                if (!runShared) {
                                    try {
                                        InstanceBackups.deleteManaged(runDir);
                                    } catch (Exception e) {
                                        err = e;
                                    }
                                }
                                if (dir != null && !shared) {
                                    Exception de = Io.deleteTreeChecked(dir);
                                    if (de != null && err == null) err = de;
                                }
                                if (err != null) {
                                    final String fail = err.getMessage() == null ? err.toString() : err.getMessage();
                                    javafx.application.Platform.runLater(() -> win.toast(
                                            "目录清理失败", fail, 2));
                                }
                            });
                        }
                        rebuild();
                        win.toast("实例已删除", shared
                                ? (runShared
                                ? Lang.t("版本目录仍被其他实例使用，未删除磁盘文件，备份已保留")
                                : Lang.t("版本目录仍被其他实例使用，未删除磁盘文件，已清理本实例备份"))
                                : ins.name, 1);
                    }, true);
        }));
        return rows;
    }

    static boolean runDirShared(Data.Instance ins, java.nio.file.Path runDir) {
        if (ins == null || runDir == null) return false;
        for (Data.Instance other : Data.get().instances) {
            if (other == ins) continue;
            try {
                if (Data.samePath(Isolation.run(other), runDir)) return true;
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    // Another instance in the same game folder still uses this version or inherits it; keep its files
    static boolean versionDirShared(Data.Instance ins, java.nio.file.Path dir) {
        if (dir == null || ins.version == null) return false;
        java.nio.file.Path base = Isolation.base(ins).toAbsolutePath().normalize();
        for (Data.Instance other : Data.get().instances) {
            if (other == ins) continue;
            if (!Data.samePath(base, Isolation.base(other))) continue;
            if (versionReferences(other, ins.version)) return true;
        }
        return false;
    }

    // Follow inheritsFrom because a loader version can depend on a vanilla version directory
    private static boolean versionReferences(Data.Instance ins, String target) {
        String current = ins.version == null ? "" : ins.version.trim();
        java.nio.file.Path versions = Isolation.base(ins).toAbsolutePath().normalize().resolve("versions");
        for (int depth = 0; depth < 12; depth++) {
            if (current.isEmpty()) return false;
            if (current.equals(target)) return true;
            if (current.startsWith(target + "-")) return true;
            if (current.contains("/") || current.contains("\\") || current.contains("..")) return false;
            java.nio.file.Path json = versions.resolve(current).resolve(current + ".json").normalize();
            if (!json.startsWith(versions)) return true;
            if (!java.nio.file.Files.isRegularFile(json)) return true;
            try {
                var root = Json.obj(Json.parse(java.nio.file.Files.readString(
                        json, java.nio.charset.StandardCharsets.UTF_8)));
                String parent = Json.str(root, "inheritsFrom", "").trim();
                if (parent.isEmpty() || parent.equals(current)) return false;
                current = parent;
            } catch (Exception e) {
                return true;
            }
        }
        return false;
    }

    private void showCollectionMenu(javafx.stage.Popup popup, Node anchor, Data.Instance ins) {
        VBox content = new VBox(0);
        List<String> all = InstanceMeta.CollectionsStore.listAll();
        List<String> owned = InstanceMeta.collections(ins);
        if (all.isEmpty()) {
            Label empty = Ui.label("还没有合集，先新建一个吧。", 12, Theme.gray2);
            empty.setWrapText(true);
            empty.setMaxWidth(190);
            VBox.setMargin(empty, new Insets(6, 10, 8, 10));
            content.getChildren().add(empty);
        }
        for (String name : all) {
            Ui.Check check = Ui.checkBox(name, owned.contains(name));
            VBox.setMargin(check, new Insets(6, 12, 6, 12));
            check.setOnAction(() -> {
                if (check.isSelected()) InstanceMeta.addTo(ins, name);
                else InstanceMeta.removeFrom(ins, name);
                refreshList();
            });
            content.getChildren().add(check);
        }
        Ui.ListItem create = new Ui.ListItem(Theme.icon("circle-plus", 16, Theme.text), "新建合集…", null, 34);
        create.setOnMouseClicked(e -> {
            Ui.closeMenuCard(popup);
            Dialogs.input(win, "新建合集", "实例会加入这个新合集。", "", name -> {
                if (name == null) return;
                String error = InstanceMeta.CollectionsStore.validateName(name, "");
                if (!error.isEmpty()) {
                    win.toast("新建失败", error, 2);
                    return;
                }
                InstanceMeta.CollectionsStore.ensure(name);
                InstanceMeta.addTo(ins, name);
                refreshList();
                win.toast("已加入合集", name, 1);
            });
        });
        content.getChildren().add(create);
        Region sep = new Region();
        sep.setMinHeight(1);
        sep.setMaxHeight(1);
        sep.setBackground(Ui.fill(Theme.gray6, 0));
        VBox.setMargin(sep, new Insets(5, 8, 5, 8));
        content.getChildren().add(sep);
        content.getChildren().add(backRow(popup, anchor, ins));
        Ui.swapMenuCard(popup, content, 210);
    }

    // Swap back to the top-level menu in the same card
    private Ui.ListItem backRow(javafx.stage.Popup popup, Node anchor, Data.Instance ins) {
        Ui.ListItem back = new Ui.ListItem(Theme.icon("arrow-left", 16, Theme.text), "返回", null, 34);
        back.setOnMouseClicked(e -> Ui.swapMenuCard(popup,
                Ui.menuRows(instanceRows(anchor, ins).toArray(new Ui.MenuRow[0])), 210));
        return back;
    }

    private void renameInstance(Data.Instance ins) {
        Dialogs.input(win, "重命名实例", "新的实例名称", ins.name, name -> {
            String n = name == null ? "" : name.trim();
            if (n.isEmpty()) return;
            String error = validateInstanceName(n, ins.folder);
            if (!error.isEmpty()) {
                win.toast("无法重命名", error, 2);
                return;
            }
            for (Data.Instance other : data.instances) {
                if (other != ins && n.equalsIgnoreCase(other.name)) {
                    win.toast("名称重复", "已经有同名实例了。", 2);
                    return;
                }
            }
            String oldName = ins.name;
            ins.name = n;
            data.save();
            Plugins.emit(LauncherEvents.INSTANCE_RENAME,
                    "name", n,
                    "oldName", oldName == null ? "" : oldName);
            rebuild();
            win.toast("已重命名", n, 1);
        });
    }

    private void changeIcon(Data.Instance ins) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(Lang.t("选择实例图标"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(Lang.t("PNG 图片"), "*.png"));
        File file = chooser.showOpenDialog(win.stage);
        if (file == null) return;
        try {
            if (java.nio.file.Files.size(file.toPath()) > 8L * 1024 * 1024) {
                win.toast("无法设置图标", "图片不能超过 8MB。", 2);
                return;
            }
            String safe = ins.name == null || ins.name.isEmpty() ? "instance" : ins.name;
            for (char c : "\\/:*?\"<>|".toCharArray()) safe = safe.replace(String.valueOf(c), "_");
            java.nio.file.Path dir = Theme.iconDir();
            java.nio.file.Files.createDirectories(dir);
            java.nio.file.Path target = dir.resolve(safe + ".png");
            java.nio.file.Files.copy(file.toPath(), target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            ins.icon = "Icons/" + safe + ".png";
            data.save();
            rebuild();
            win.toast("图标已更换", ins.name, 1);
        } catch (Exception e) {
            Errors.error("更换图标失败", e);
        }
    }

    private void duplicateInstance(Data.Instance ins) {
        String defaultName = ins.name + "-副本";
        Dialogs.input(win, "复制实例", "新实例会复制版本文件，非隔离实例仍共用 Mod 与存档。", defaultName, name -> {
            if (name == null) return;
            String error = validateInstanceName(name, ins.folder);
            if (!error.isEmpty()) {
                win.toast("无法复制实例", error, 2);
                return;
            }
            java.nio.file.Path base = java.nio.file.Paths.get(
                    ins.folder != null && !ins.folder.isEmpty() ? ins.folder : data.gameDir);
            java.nio.file.Path versions = base.resolve("versions").normalize();
            java.nio.file.Path src = versions.resolve(ins.version == null ? "" : ins.version).normalize();
            if (src.equals(versions) || !src.startsWith(versions)) {
                win.toast("无法复制实例", "版本目录不合法。", 2);
                return;
            }
            java.nio.file.Path dest = versions.resolve(name).normalize();
            if (!dest.startsWith(versions) || dest.equals(versions)) {
                win.toast("无法复制实例", "名称不合法。", 2);
                return;
            }
            final String targetFolder = base.toString();
            final boolean isolated = Isolation.on(ins);
            win.toast("正在复制实例", ins.name + " → " + name, 0);
            Thread worker = new Thread(() -> {
                boolean created = false;
                try {
                    if (java.nio.file.Files.exists(dest)) {
                        throw new java.nio.file.FileAlreadyExistsException(dest.toString());
                    }
                    created = true;
                    Io.copyDirectory(src, dest);
                    rewriteVersionJson(dest, ins.version, name);
                    javafx.application.Platform.runLater(() -> {
                        Data.Instance copy = new Data.Instance(name, name, InstanceMeta.loader(ins), ins.loaderVersion,
                                ins.description, ins.icon, System.currentTimeMillis(), false, targetFolder,
                                isolated ? Isolation.ON : Isolation.OFF);
                        copy.addedAt = System.currentTimeMillis();
                        data.instances.add(copy);
                        data.selectInstance(data.instances.size() - 1);
                        data.save();
                        Plugins.emit(LauncherEvents.INSTANCE_CREATE,
                                "name", copy.name == null ? "" : copy.name,
                                "version", copy.version == null ? "" : copy.version,
                                "loader", copy.loader == null ? "" : copy.loader,
                                "loaderVersion", copy.loaderVersion == null ? "" : copy.loaderVersion,
                                "folder", copy.folder == null ? "" : copy.folder,
                                "source", ins.name == null ? "" : ins.name,
                                "action", "copy");
                        data.log("[TCL] 已复制实例：" + src + " → " + dest);
                        rebuild();
                        win.toast("实例已复制为", name, 1);
                    });
                } catch (Exception e) {
                    if (created) Io.deleteTree(dest);
                    javafx.application.Platform.runLater(() -> Errors.error("复制实例失败", e));
                }
            }, "TCL-InstanceDuplicate");
            worker.setDaemon(true);
            worker.start();
        });
    }

    static void rewriteVersionJson(java.nio.file.Path dir, String oldId, String newId) throws Exception {
        if (oldId == null || newId == null || oldId.isEmpty() || newId.isEmpty()
                || oldId.contains("..") || newId.contains("..")
                || oldId.indexOf('/') >= 0 || oldId.indexOf('\\') >= 0 || oldId.indexOf(':') >= 0
                || newId.indexOf('/') >= 0 || newId.indexOf('\\') >= 0 || newId.indexOf(':') >= 0) {
            throw new IllegalArgumentException(Lang.t("非法版本 ID"));
        }
        java.nio.file.Path oldJson = dir.resolve(oldId + ".json");
        if (!java.nio.file.Files.isRegularFile(oldJson)) {
            try (var list = java.nio.file.Files.list(dir)) {
                List<java.nio.file.Path> candidates = list
                        .filter(p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".json"))
                        .limit(2)
                        .toList();
                if (candidates.size() != 1) {
                    throw new java.io.IOException(Lang.t("无法确定版本 JSON，复制实例已中止"));
                }
                oldJson = candidates.get(0);
            }
        }
        String text;
        try (java.io.InputStream in = java.nio.file.Files.newInputStream(oldJson)) {
            text = new String(Io.read(in, 10L * 1024 * 1024), java.nio.charset.StandardCharsets.UTF_8);
        }
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(\"id\"\\s*:\\s*)\"(?:\\\\.|[^\"\\\\])*\"").matcher(text);
        if (!m.find()) {
            throw new java.io.IOException(Lang.t("版本 JSON 缺少 id，复制实例已中止"));
        }
        String updated = m.replaceFirst("$1" + java.util.regex.Matcher.quoteReplacement(Json.quote(newId)));
        java.nio.file.Path newJson = dir.resolve(newId + ".json");
        java.nio.file.Files.writeString(newJson, updated, java.nio.charset.StandardCharsets.UTF_8);
        if (!oldJson.equals(newJson)) java.nio.file.Files.delete(oldJson);
        // The client jar name follows the version id; rename it so the copy can still launch
        java.nio.file.Path oldJar = dir.resolve(oldId + ".jar");
        java.nio.file.Path newJar = dir.resolve(newId + ".jar");
        if (java.nio.file.Files.isRegularFile(oldJar) && !oldJar.equals(newJar)
                && !java.nio.file.Files.exists(newJar)) {
            java.nio.file.Files.move(oldJar, newJar);
        }
    }

    private String validateInstanceName(String name, String folder) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) return Lang.t("名称不能为空。");
        if (trimmed.length() > 64) return Lang.t("名称不能超过 64 个字符。");
        for (char c : "\\/:*?\"<>|".toCharArray()) {
            if (trimmed.indexOf(c) >= 0) return Lang.tf("名称不能包含字符：%s", c);
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c < 32 || c == 127) return Lang.t("名称不能包含控制字符。");
        }
        if (trimmed.equals(".") || trimmed.equals("..")) return Lang.t("名称不合法。");
        if (trimmed.endsWith(".") || trimmed.endsWith(" ")) return Lang.t("名称不能以点或空格结尾。");
        String upper = trimmed.toUpperCase(java.util.Locale.ROOT);
        if (upper.matches("CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]")) return Lang.t("名称是系统保留名。");
        String base = folder != null && !folder.isEmpty() ? folder : data.gameDir;
        if (java.nio.file.Files.exists(java.nio.file.Paths.get(base, "versions", trimmed))) {
            return Lang.t("已存在同名实例。");
        }
        for (Data.Instance other : data.instances) {
            if (trimmed.equalsIgnoreCase(other.name)) return Lang.t("已存在同名实例。");
        }
        return "";
    }

    private void exportInstance(Data.Instance ins) {
        data.selectInstance(data.instances.indexOf(ins));
        data.instanceSection = "export";
        data.save();
        win.openInstanceSetup();
    }

    private void createInstanceShortcut(Data.Instance ins) {
        // PowerShell waits for the process; keep it off the FX thread
        Threads.start("TCL-Shortcut", () -> {
            try {
                String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
                boolean windows = os.contains("windows");
                boolean mac = os.contains("mac") || os.contains("darwin");
                java.nio.file.Path script = Resources.launchTarget();
                // Bare jar fallback uses the current Java on Windows, Linux and macOS
                java.nio.file.Path jar = script == null ? Resources.jar() : null;
                if (script == null && jar == null) {
                    throw new Exception(Lang.t("找不到启动器程序，请使用完整版。"));
                }
                java.nio.file.Path appDir = script != null && script.getParent() != null ? script.getParent()
                        : jar != null && jar.getParent() != null ? jar.getParent() : Theme.root();
                String javaExe = java.nio.file.Paths.get(System.getProperty("java.home"), "bin",
                        windows ? "javaw.exe" : "java").toString();
                if (!windows && script != null) script.toFile().setExecutable(true);
                java.nio.file.Path desktop = Shell.desktopDir();
                java.nio.file.Files.createDirectories(desktop);
                String baseName = "启动 " + safeFileName(ins.name);
                java.nio.file.Path link;
                if (windows) {
                    link = uniquePath(desktop, baseName, ".lnk");
                    java.nio.file.Path icon = Resources.iconFile("icon.ico");
                    String target = script != null ? script.toString() : javaExe;
                    String arguments = script != null
                            ? "--launch-instance \"" + q(ins.name) + "\""
                            : "-jar \"" + q(jar.toString()) + "\" --launch-instance \"" + q(ins.name) + "\"";
                    String ps = "[Console]::OutputEncoding=[Text.Encoding]::UTF8;"
                            + "$s=(New-Object -ComObject WScript.Shell).CreateShortcut('" + q(link.toString()) + "');"
                            + "$s.TargetPath='" + q(target) + "';"
                            + "$s.Arguments='" + q(arguments) + "';"
                            + "$s.WorkingDirectory='" + q(appDir.toString()) + "';"
                            + (icon == null ? "" : "$s.IconLocation='" + q(icon.toString()) + "';")
                            + "$s.Description='启动 " + q(ins.name) + " - TCraft Launcher';"
                            + "$s.WindowStyle=1;$s.Save()";
                    ProcessBuilder pb = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive",
                            "-Command", ps);
                    pb.redirectErrorStream(true);
                    Process p = pb.start();
                    try (java.io.InputStream in = p.getInputStream()) {
                        // Wait for exit before reading output to avoid hanging
                        if (!p.waitFor(30, java.util.concurrent.TimeUnit.SECONDS)) {
                            p.destroyForcibly();
                            throw new Exception(Lang.t("WScript.Shell 创建快捷方式超时"));
                        }
                        String output = new String(Io.read(in, 64L * 1024),
                                java.nio.charset.StandardCharsets.UTF_8);
                        if (p.exitValue() != 0 || !java.nio.file.Files.isRegularFile(link)) {
                            throw new Exception(Lang.t("WScript.Shell 未能生成快捷方式：")
                                    + (output.isBlank() ? Lang.t("无输出") : output.trim()));
                        }
                    }
                } else if (mac) {
                    link = uniquePath(desktop, baseName, ".command");
                    // Run the script through sh so a lost executable bit does not break it
                    String run = script != null
                            ? "/bin/sh " + shellQuote(script.toAbsolutePath().toString())
                            : shellQuote(javaExe) + " -jar " + shellQuote(jar.toAbsolutePath().toString());
                    java.nio.file.Files.writeString(link,
                            "#!/bin/sh\ncd " + shellQuote(appDir.toString())
                                    + "\nexec " + run
                                    + " --launch-instance " + shellQuote(ins.name) + "\n",
                            java.nio.charset.StandardCharsets.UTF_8);
                    link.toFile().setExecutable(true);
                } else {
                    link = uniquePath(desktop, baseName, ".desktop");
                    java.nio.file.Path icon = Resources.iconFile("icon-256.png");
                    String run = script != null
                            ? "/bin/sh " + desktopQuote(script.toString())
                            : desktopQuote(javaExe) + " -jar " + desktopQuote(jar.toString());
                    String entry = "[Desktop Entry]\nType=Application\nName=" + desktopText(baseName) + "\n"
                            + "Exec=" + run + " --launch-instance "
                            + desktopQuote(ins.name) + "\n"
                            + "Path=" + desktopText(appDir.toString()) + "\n"
                            + (icon == null ? "" : "Icon=" + desktopText(icon.toString()) + "\n")
                            + "Terminal=false\nCategories=Game;\n";
                    java.nio.file.Files.writeString(link, entry, java.nio.charset.StandardCharsets.UTF_8);
                    link.toFile().setExecutable(true);
                    // GNOME 42+ needs the trusted metadata flag
                    try {
                        Process gio = new ProcessBuilder("gio", "set", link.toString(),
                                "metadata::trusted", "true").redirectErrorStream(true)
                                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
                        if (!gio.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) gio.destroyForcibly();
                    } catch (Exception ignored) {
                    }
                }
                javafx.application.Platform.runLater(() -> win.toast("快捷方式已创建", link.toString(), 1));
            } catch (Exception e) {
                javafx.application.Platform.runLater(() -> Errors.error("创建实例快捷方式失败", e));
            }
        });
    }

    private static String safeFileName(String name) {
        String result = name == null ? "" : name.trim();
        for (char c : "\\/:*?\"<>|".toCharArray()) result = result.replace(c, '_');
        StringBuilder clean = new StringBuilder(result.length());
        for (char c : result.toCharArray()) clean.append(c < 32 || c == 127 ? '_' : c);
        result = clean.toString();
        return result.isEmpty() ? "实例" : result;
    }

    private static java.nio.file.Path uniquePath(java.nio.file.Path dir, String base, String ext) {
        java.nio.file.Path candidate = dir.resolve(base + ext);
        int index = 2;
        // NOFOLLOW counts dangling symlinks as existing so nothing is written outside
        while (java.nio.file.Files.exists(candidate, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                && index <= 999) {
            candidate = dir.resolve(base + " (" + index + ")" + ext);
            index++;
        }
        if (java.nio.file.Files.exists(candidate, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            candidate = dir.resolve(base + " (" + System.nanoTime() + ")" + ext);
        }
        return candidate;
    }

    private static String q(String s) {
        return s == null ? "" : s.replace("'", "''").replace("\r", " ").replace("\n", " ");
    }

    private static String shellQuote(String s) {
        return "'" + (s == null ? "" : s.replace("'", "'\\''")) + "'";
    }

    private static String desktopQuote(String s) {
        String value = s == null ? "" : s;
        value = value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("`", "\\`").replace("$", "\\$")
                .replace("%", "%%")
                .replace("\r", " ").replace("\n", " ");
        return "\"" + value + "\"";
    }

    private static String desktopText(String s) {
        return s == null ? "" : s.replace("\r", " ").replace("\n", " ");
    }

    private void backupInstance(Data.Instance ins) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(Lang.t("备份为压缩包"));
        chooser.setInitialFileName(ins.name + "-备份-"
                + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
                + ".zip");
        // Filter description shown in the OS dialog
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(Lang.t("压缩包"), "*.zip"));
        File out = chooser.showSaveDialog(win.stage);
        if (out == null) return;
        // With version isolation, back up this instance directory, not the whole game directory.
        java.nio.file.Path src = Isolation.run(ins);
        if (!java.nio.file.Files.isDirectory(src)) {
            win.toast("备份失败", Lang.t("实例目录不存在：") + src, 2);
            return;
        }
        final java.nio.file.Path outPath = out.toPath().toAbsolutePath().normalize();
        win.toast("开始备份", ins.name + " → " + out.getName(), 1);
        Thread worker = new Thread(() -> {
            java.nio.file.Path partZip = null;
            try {
                // Unique temp file so two backups cannot delete each other's partial output.
                partZip = java.nio.file.Files.createTempFile(outPath.getParent(),
                        outPath.getFileName() + ".", ".part");
                try (java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(
                        new java.io.BufferedOutputStream(java.nio.file.Files.newOutputStream(partZip)))) {
                    zos.setLevel(1);
                    // Same full-backup scope as backup and restore; root files like servers.dat are included.
                    java.util.List<java.nio.file.Path> files = InstanceBackup.collect(src, outPath, partZip);
                    InstanceBackup.WriteResult res = InstanceBackup.writeEntries(zos, src, files,
                            ins.name, ins.version == null ? "" : ins.version, null, null);
                    Io.moveAtomic(partZip, outPath);
                    partZip = null;
                    javafx.application.Platform.runLater(() -> win.toast("备份完成",
                            res.servers ? Lang.tf("共 %d 个文件，含服务器列表。", res.files)
                                    : Lang.tf("共 %d 个文件。", res.files), 1));
                }
            } catch (Exception e) {
                javafx.application.Platform.runLater(() -> Errors.error("备份实例失败", e));
            } finally {
                if (partZip != null) {
                    try {
                        java.nio.file.Files.deleteIfExists(partZip);
                    } catch (Exception ignored) {
                        // A temp delete failure must not abort the main flow
                    }
                }
            }
        }, "TCL-Backup");
        worker.setDaemon(true);
        worker.start();
    }

    public static Node buildFolderPanel(MainWindow win) {
        Data data = Data.get();
        VBox panel = new VBox(0);
        panel.setPadding(new Insets(14, 12, 10, 12));
        panel.setMaxWidth(Double.MAX_VALUE);
        panel.setMaxHeight(Double.MAX_VALUE);

        Label folderHead = Ui.label("文件夹列表", 12, Theme.gray2);
        folderHead.setOpacity(0.85);
        VBox.setMargin(folderHead, new Insets(0, 0, 8, 2));
        panel.getChildren().add(folderHead);

        for (Data.FolderItem folder : data.folders) {
            boolean current = folder.path.equals(data.gameDir);
            Ui.ListItem item = new Ui.ListItem(
                    Theme.icon(current ? "folder-open" : "folder", 18, current ? Theme.accent : Theme.text),
                    folder.name, folder.path, 40);
            item.setSelected(current);
            Ui.tooltip(item, folder.path);
            item.setOnMouseClicked(e -> {
                if (!folder.path.equals(data.gameDir)) {
                    data.gameDir = folder.path;
                    data.save();
                    win.openPage(win.currentKey, false);
                    win.toast("已切换文件夹", folder.path, 1);
                }
            });
            VBox.setMargin(item, new Insets(0, 0, 2, 0));
            panel.getChildren().add(item);
        }

        Label addHead = Ui.label("添加或导入", 12, Theme.gray2);
        addHead.setOpacity(0.85);
        VBox.setMargin(addHead, new Insets(18, 0, 6, 2));
        panel.getChildren().add(addHead);

        Ui.ListItem addFolder = new Ui.ListItem(Theme.icon("folder-plus", 17, Theme.text), "添加游戏目录", "导入现有的 .minecraft", 38);
        Ui.tooltip(addFolder, "将一个已有的 Minecraft 文件夹添加到列表，也可以直接把文件夹拖进窗口");
        addFolder.setOnMouseClicked(e -> {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle(Lang.t("选择 .minecraft 文件夹"));
            File file = chooser.showDialog(win.stage);
            if (file != null) addGameFolder(win, file.toPath());
        });
        Ui.ListItem importPack = new Ui.ListItem(Theme.icon("package-plus", 17, Theme.text), "导入整合包", "支持 .zip / .mrpack，可直接拖入窗口", 38);
        Ui.tooltip(importPack, "在当前选择的 Minecraft 文件夹下安装整合包");
        importPack.setOnMouseClicked(e -> importModpack(win));
        panel.getChildren().addAll(addFolder, importPack);

        Label note = Ui.label(Lang.t("游戏目录") + "\n" + data.gameDir, 10.5, Theme.gray3);
        note.setWrapText(true);
        note.setMaxWidth(240);
        VBox.setMargin(note, new Insets(14, 2, 8, 2));
        panel.getChildren().add(note);
        ScrollPane scroll = Ui.scroll(panel);
        scroll.setFitToWidth(true);
        return scroll;
    }

    private static String scanVersions(Data data, java.nio.file.Path gameDir) {
        java.nio.file.Path versions = gameDir.resolve("versions");
        if (!java.nio.file.Files.isDirectory(versions)) return "";
        String folderKey = gameDir.toAbsolutePath().normalize().toString();
        try (var stream = java.nio.file.Files.list(versions)) {
            stream.limit(10000).filter(java.nio.file.Files::isDirectory).forEach(dir -> {
                String name = dir.getFileName().toString();
                if (!java.nio.file.Files.isRegularFile(dir.resolve(name + ".json"))) return;
                boolean exists = false;
                for (Data.Instance i : data.instances) {
                    String folder = i.folder == null || i.folder.isEmpty() ? "" : java.nio.file.Paths.get(i.folder)
                            .toAbsolutePath().normalize().toString();
                    if (Data.samePath(folder, folderKey) && (i.name.equals(name) || name.equals(i.version))) exists = true;
                }
                if (exists) return;
                String lower = name.toLowerCase(java.util.Locale.ROOT);
                String loader = InstanceMeta.detectLoader(dir);
                if (loader.isEmpty()) {
                    loader = lower.contains("fabric") ? "Fabric"
                            : lower.contains("neoforge") ? "NeoForge"
                            : lower.contains("forge") ? "Forge"
                            : lower.contains("optifine") ? "OptiFine" : "原版";
                }
                Data.Instance imported = new Data.Instance(name, name, loader, "",
                        "已导入的版本", "Grass.png", System.currentTimeMillis(), false, folderKey);
                imported.icon = InstanceMeta.icon(imported);
                imported.addedAt = System.currentTimeMillis();
                data.instances.add(imported);
                Plugins.emit(LauncherEvents.INSTANCE_CREATE,
                        "name", imported.name == null ? "" : imported.name,
                        "version", imported.version == null ? "" : imported.version,
                        "loader", imported.loader == null ? "" : imported.loader,
                        "loaderVersion", imported.loaderVersion == null ? "" : imported.loaderVersion,
                        "folder", imported.folder == null ? "" : imported.folder,
                        "action", "import");
            });
        } catch (Exception e) {
            return e.getMessage() == null ? e.toString() : e.getMessage();
        }
        return "";
    }

    static void importModpack(MainWindow win) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(Lang.t("选择整合包"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(Lang.t("Minecraft 整合包"), "*.zip", "*.mrpack"));
        File file = chooser.showOpenDialog(win.stage);
        if (file == null) return;
        importModpack(win, file.toPath());
    }

    static void importModpack(MainWindow win, java.nio.file.Path packPath) {
        File file = packPath.toFile();
        win.toast("正在预读整合包", file.getName(), 0);
        Thread thread = new Thread(() -> {
            Modpacks.PackInfo info;
            try {
                info = Modpacks.readInfo(packPath);
            } catch (Throwable t) {
                // Deep nesting can throw StackOverflowError
                javafx.application.Platform.runLater(() ->
                        Dialogs.confirm(win, "预读整合包失败",
                                Lang.tf("读取整合包时出错：%s", t.getMessage() == null ? t.toString() : t.getMessage()),
                                () -> {
                                }));
                return;
            }
            javafx.application.Platform.runLater(() -> {
                if (!info.valid) {
                    // Error prefix changes with language; empty means unrecognized
                    boolean broken = info.readError != null && !info.readError.isEmpty()
                            && !info.readError.equals(Modpacks.unrecognizedError());
                    Dialogs.confirm(win, broken ? "整合包读取失败" : "无法识别整合包",
                            broken ? info.readError
                                    : "压缩包里没整合包～\n支持 Modrinth / CurseForge / MCBBS / 手工包",
                            () -> {
                            });
                    return;
                }
                StringBuilder sb = new StringBuilder();
                sb.append(Lang.t("类型：")).append(Lang.t(info.typeName)).append("\n");
                sb.append(Lang.t("名称：")).append(info.name).append("\n");
                sb.append(Lang.t("游戏版本："))
                .append(info.mcVersion.isEmpty() ? Lang.t("未知版本") : info.mcVersion).append("\n");
                sb.append(Lang.t("加载器：")).append(info.loader.isEmpty() ? Lang.t("无") : info.loader + " " + info.loaderVersion);
                if (!info.unsupportedLoaders.isEmpty()) {
                    Dialogs.confirm(win, "暂不支持的加载器",
                            Lang.t("该整合包使用了 TCL 不支持的加载器：") + String.join(Lang.t("、"), info.unsupportedLoaders)
                                    + Lang.t("\n无法完成安装。"), () -> {
                            });
                    return;
                }
                sb.append(Lang.t("\n\n是否开始安装？"));
                Dialogs.confirm(win, "导入整合包", sb.toString(), () ->
                        Dialogs.input(win, "输入版本名称", "", info.name, name -> {
                            if (name == null) return;
                            Modpacks.installLocal(win, packPath, info, name);
                        }));
            });
        }, "TCL-Modpack-Preview");
        thread.setDaemon(true);
        thread.start();
    }

    static void addGameFolder(MainWindow win, java.nio.file.Path dragged) {
        Data data = Data.get();
        java.nio.file.Path target = resolveGameDir(dragged);
        if (target == null) {
            win.toast("无法识别游戏目录", "选带 .minecraft / versions / mods+saves 的文件夹～", 2);
            return;
        }
        String path = target.toAbsolutePath().normalize().toString();
        Data.FolderItem existing = null;
        for (Data.FolderItem folder : data.folders) {
            String known = java.nio.file.Paths.get(folder.path).toAbsolutePath().normalize().toString();
            if (Data.samePath(known, path)) {
                existing = folder;
                break;
            }
        }
        if (existing == null) {
            String name = target.getFileName() == null ? "游戏目录" : target.getFileName().toString();
            data.folders.add(new Data.FolderItem(name, path));
        }
        data.gameDir = path;
        String scanError = scanVersions(data, target);
        data.save();
        win.openPage(win.currentKey, false);
        if (scanError.isEmpty()) {
            win.toast(existing == null ? "已添加游戏目录" : "已切换游戏目录", path, 1);
        } else {
            win.toast(Lang.tf("版本扫描失败：%s", scanError), path, 2);
        }
    }

    private static java.nio.file.Path resolveGameDir(java.nio.file.Path path) {
        if (path == null || !java.nio.file.Files.isDirectory(path)) return null;
        if (java.nio.file.Files.isDirectory(path.resolve("versions"))) return path;
        java.nio.file.Path nested = path.resolve(".minecraft");
        if (java.nio.file.Files.isDirectory(nested.resolve("versions"))) return nested;
        String name = path.getFileName() == null ? "" : path.getFileName().toString();
        if (".minecraft".equalsIgnoreCase(name)) return path;
        if (java.nio.file.Files.isRegularFile(path.resolve("options.txt"))
                || java.nio.file.Files.isRegularFile(path.resolve("launcher_profiles.json"))
                || java.nio.file.Files.isDirectory(path.resolve("mods"))
                || java.nio.file.Files.isDirectory(path.resolve("saves"))) {
            return path;
        }
        return null;
    }

    private static void openFolder(String path) {
        Shell.openFolder(path);
    }
}
