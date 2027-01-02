package tcraft;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

// Shared backup list: instance mode manages one instance; all mode scans every backup.
final class BackupManagerView {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String[] SORT_KEYS = {
            "时间 新→旧", "时间 旧→新", "名称 A→Z", "名称 Z→A",
            "大小 大→小", "大小 小→大", "文件数 多→少"
    };

    private final MainWindow win;
    private final Data data = Data.get();
    private final Data.Instance fixedIns;
    private final PageInstanceSetup host;
    private final int gen;
    private final boolean allMode;

    private final StackPane rootPane = new StackPane();
    private final VBox page = new VBox();
    private final ScrollPane scroll;
    private final VBox listRows = new VBox();
    private final StackPane stateHolder = new StackPane();
    private Ui.Loading loadingView;
    private final FlowPane manageBar = new FlowPane(15, 10);
    private final HBox filterBar = new HBox(2);
    private final StackPane sortHolder = new StackPane();
    private final StackPane selectBar = new StackPane();
    private final Label selectLabel = Ui.label("", 12.5, Theme.text);
    private final HBox selectButtons = new HBox(10);
    private HBox refreshBtn;
    private HBox selectAllBtn;

    private final Map<String, InstanceBackups.Item> items = new LinkedHashMap<>();
    private final List<InstanceBackups.Item> visible = new ArrayList<>();
    private final Set<String> selected = new LinkedHashSet<>();
    private final Map<String, Region> bars = new HashMap<>();
    private String search = "";
    private int filter;
    private int sort;
    private int requestId;
    private boolean busy;
    private boolean loadedOnce;
    private boolean selectShown;
    private javafx.animation.Timeline selectAnim;

    BackupManagerView(MainWindow win, Data.Instance fixedIns, PageInstanceSetup host, int gen) {
        this.win = win;
        this.fixedIns = fixedIns;
        this.host = host;
        this.gen = gen;
        this.allMode = fixedIns == null;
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

    Node node() {
        return rootPane;
    }

    private boolean alive() {
        if (allMode) return "setup".equals(win.currentKey) && "backups".equals(data.setupSection);
        if (host != null && gen != host.buildGen()) return false;
        return fixedIns != null && data.instances.contains(fixedIns);
    }

    private void buildShell() {
        Ui.SearchBox box = Ui.searchBox("搜索备份：名称 / 备注 / 实例 / 版本");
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
        if (!allMode) {
            manageBar.getChildren().addAll(
                    manageButton("plus", Lang.t("新建备份"), true, this::askCreate),
                    manageButton("folder-open", Lang.t("打开文件夹"), false, this::openManagedFolder));
        }
        refreshBtn = manageButton("refresh-cw", Lang.t("刷新"), false, this::reload);
        selectAllBtn = manageButton("list", Lang.t("全选"), false, this::toggleSelectAll);
        manageBar.getChildren().addAll(refreshBtn, selectAllBtn);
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
        page.getChildren().add(list);

        stateHolder.setAlignment(Pos.CENTER);
        stateHolder.setPickOnBounds(false);
        stateHolder.setVisible(false);
        stateHolder.setManaged(false);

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

    private HBox manageButton(String icon, String text, boolean highlight, Runnable action) {
        HBox btn = Ui.iconTextButton(icon, text, highlight, action);
        btn.setMinWidth(110);
        btn.setMinHeight(34);
        btn.setPrefHeight(34);
        btn.setMaxHeight(34);
        btn.setPadding(new Insets(0, 13, 0, 13));
        btn.setBackground(Ui.fill(Theme.halfWhite, 6));
        btn.setBorder(Ui.border(highlight ? Theme.accentDark : Theme.gray3, 6, 1));
        btn.setAlignment(Pos.CENTER);
        return btn;
    }

    private void updateManageButtons() {
        if (refreshBtn != null) refreshBtn.setDisable(busy);
        if (selectAllBtn != null) selectAllBtn.setDisable(busy || visible.isEmpty());
    }

    private void showLoadingState() {
        stopLoadingView();
        loadingView = new Ui.Loading(220, 96, Lang.t("正在加载"));
        stateHolder.getChildren().setAll(loadingView);
        loadingView.start();
        stateHolder.setVisible(true);
        stateHolder.setManaged(true);
        scroll.setVisible(false);
        hideSelectBarNow();
        updateManageButtons();
    }

    private void stopLoadingView() {
        if (loadingView != null) {
            loadingView.stop();
            loadingView = null;
        }
    }

    private void showEmptyState() {
        hideStateHolder();
        visible.clear();
        selected.clear();
        bars.clear();
        hideSelectBarNow();
        stateHolder.setVisible(true);
        stateHolder.setManaged(true);
        scroll.setVisible(false);

        Ui.Card card = Ui.card(null);
        card.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        card.setContentPadding(new Insets(0));
        VBox box = new VBox(0);
        box.setPadding(new Insets(16, 22, 14, 22));
        box.setPrefWidth(404);
        box.setMaxWidth(404);
        Label title = Ui.label(allMode ? "还没有任何实例备份。" : "还没有备份", 18, Theme.accentText());
        title.setWrapText(true);
        title.setMaxWidth(Double.MAX_VALUE);
        title.setMinWidth(0);
        Region line = new Region();
        line.setMinHeight(2);
        line.setMaxHeight(2);
        line.setBackground(Ui.fill(Theme.accentText(), 0));
        Label desc = Ui.label(allMode
                        ? "在实例的「备份还原」页面创建备份后会显示在这里。"
                        : "点击上方「新建备份」备份当前版本文件夹。",
                12.5, Theme.gray1);
        desc.setWrapText(true);
        desc.setPadding(new Insets(9, 0, 0, 0));
        desc.setMaxWidth(Double.MAX_VALUE);
        desc.setMinWidth(0);
        FlowPane btns = new FlowPane(10, 8);
        btns.setAlignment(Pos.CENTER);
        btns.setPadding(new Insets(15, 0, 4, 0));
        if (!allMode) {
            btns.getChildren().addAll(
                    Ui.button(Lang.t("新建备份"), Ui.BTN_THEME, this::askCreate),
                    Ui.button(Lang.t("打开文件夹"), Ui.BTN_NORMAL, this::openManagedFolder));
        } else {
            btns.getChildren().add(Ui.button(Lang.t("刷新"), Ui.BTN_NORMAL, this::reload));
        }
        box.getChildren().addAll(title, line, desc, btns);
        card.add(box);
        stateHolder.getChildren().setAll(card);
        updateManageButtons();
    }

    private void hideStateHolder() {
        stopLoadingView();
        stateHolder.getChildren().clear();
        stateHolder.setVisible(false);
        stateHolder.setManaged(false);
    }

    private void reload() {
        final int token = ++requestId;
        busy = true;
        showLoadingState();
        Threads.start("TCL-Backups-Scan", () -> {
            List<InstanceBackups.Item> list;
            try {
                list = allMode ? InstanceBackups.scanAll() : InstanceBackups.listForInstance(fixedIns);
            } catch (Throwable e) {
                if (e instanceof Exception ex) data.log("扫描备份失败：" + Log.describe(ex));
                list = new ArrayList<>();
            }
            final List<InstanceBackups.Item> result = list;
            Platform.runLater(() -> {
                if (token != requestId || !alive()) return;
                busy = false;
                items.clear();
                for (InstanceBackups.Item item : result) {
                    if (item != null && item.zip != null) items.put(item.key(), item);
                }
                selected.retainAll(items.keySet());
                loadedOnce = true;
                refreshAll();
            });
        });
    }

    private List<InstanceBackups.Item> searchScope() {
        String kw = search.trim().toLowerCase(Locale.ROOT);
        List<InstanceBackups.Item> out = new ArrayList<>();
        if (kw.isEmpty()) {
            out.addAll(items.values());
            return out;
        }
        for (InstanceBackups.Item item : items.values()) {
            String hay = ((item.name == null ? "" : item.name) + " "
                    + (item.remark == null ? "" : item.remark) + " "
                    + (item.instance == null ? "" : item.instance) + " "
                    + (item.version == null ? "" : item.version) + " "
                    + item.zip.getFileName()).toLowerCase(Locale.ROOT);
            if (hay.contains(kw)) out.add(item);
        }
        return out;
    }

    private void rebuildVisible() {
        List<InstanceBackups.Item> scope = searchScope();
        List<InstanceBackups.Item> list = new ArrayList<>();
        for (InstanceBackups.Item item : scope) {
            boolean keep = switch (filter) {
                case 1 -> item.valid;
                case 2 -> !item.valid;
                default -> true;
            };
            if (keep) list.add(item);
        }
        final int mode = sort;
        list.sort((a, b) -> {
            int c;
            switch (mode) {
                case 1 -> c = Long.compare(a.createdAt, b.createdAt);
                case 2 -> c = a.name.compareToIgnoreCase(b.name);
                case 3 -> c = b.name.compareToIgnoreCase(a.name);
                case 4 -> c = Long.compare(b.size, a.size);
                case 5 -> c = Long.compare(a.size, b.size);
                case 6 -> c = Integer.compare(b.files, a.files);
                default -> c = Long.compare(b.createdAt, a.createdAt);
            }
            if (c == 0) c = a.name.compareToIgnoreCase(b.name);
            if (c == 0) c = a.key().compareToIgnoreCase(b.key());
            return c;
        });
        visible.clear();
        visible.addAll(list);
        Set<String> keys = new HashSet<>();
        for (InstanceBackups.Item item : list) keys.add(item.key());
        selected.retainAll(keys);
    }

    private void refreshAll() {
        if (items.isEmpty()) {
            showEmptyState();
            return;
        }
        hideStateHolder();
        scroll.setVisible(true);
        rebuildVisible();
        renderFilters();
        renderSort();
        renderList();
        updateSelectionUi();
        updateManageButtons();
    }

    private void renderFilters() {
        filterBar.getChildren().clear();
        List<InstanceBackups.Item> scope = searchScope();
        int all = scope.size();
        int valid = 0;
        int invalid = 0;
        for (InstanceBackups.Item item : scope) {
            if (item.valid) valid++;
            else invalid++;
        }
        boolean searching = !search.trim().isEmpty();
        filterBar.getChildren().add(pill(0, searching ? Lang.t("搜索结果") : Lang.tf("全部 (%d)", all)));
        if (filter == 1 || (valid > 0 && valid < all)) {
            filterBar.getChildren().add(pill(1, Lang.tf("有效 (%d)", valid)));
        }
        if (filter == 2 || invalid > 0) {
            filterBar.getChildren().add(pill(2, Lang.tf("无效 (%d)", invalid)));
        }
    }

    private Node pill(int index, String text) {
        Label lab = Ui.label(text, 12.5, filter == index ? Theme.accentDark : Theme.text);
        lab.setPadding(new Insets(4, 11, 4, 11));
        lab.setCursor(Cursor.HAND);
        lab.setBackground(Ui.fill(filter == index ? Theme.accentPale2 : Color.TRANSPARENT, 13));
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

    private static String sortKey(int mode) {
        return mode >= 0 && mode < SORT_KEYS.length ? SORT_KEYS[mode] : SORT_KEYS[0];
    }

    private void renderSort() {
        sortHolder.getChildren().clear();
        HBox[] holder = new HBox[1];
        holder[0] = Ui.iconTextButton("arrow-up-down", Lang.tf("排序：%s", Lang.t(sortKey(sort))), false,
                () -> showSortMenu(holder[0]));
        sortHolder.getChildren().add(holder[0]);
    }

    private void showSortMenu(HBox anchor) {
        Ui.MenuRow[] rows = new Ui.MenuRow[SORT_KEYS.length];
        for (int i = 0; i < SORT_KEYS.length; i++) {
            final int index = i;
            rows[i] = Ui.MenuRow.of(Lang.t(SORT_KEYS[i]), null, () -> {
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
        for (InstanceBackups.Item item : visible) listRows.getChildren().add(buildRow(item));
        if (visible.isEmpty() && !items.isEmpty()) {
            Label none = Ui.label(Lang.t("没有匹配的备份"), 12.5, Theme.gray2);
            none.setPadding(new Insets(8, 10, 10, 10));
            listRows.getChildren().add(none);
        }
    }

    private Node buildRow(InstanceBackups.Item item) {
        String key = item.key();
        HBox row = new HBox(7);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMinHeight(44);
        row.setPrefHeight(44);
        row.setMaxHeight(44);
        row.setPadding(new Insets(0, 4, 0, 0));
        row.setCursor(Cursor.HAND);
        row.setBackground(Ui.fill(Color.TRANSPARENT, 4));

        Region bar = new Region();
        bar.setMinWidth(5);
        bar.setPrefWidth(5);
        bar.setMaxWidth(5);
        bar.setMinHeight(32);
        bar.setPrefHeight(32);
        bar.setMaxHeight(32);
        bar.setBackground(Ui.fill(Theme.accent, 2));
        bar.setVisible(selected.contains(key));
        bar.setMouseTransparent(true);
        bars.put(key, bar);

        StackPane iconBox = new StackPane(Theme.icon("archive", 20, Theme.gray3));
        iconBox.setMinSize(34, 34);
        iconBox.setPrefSize(34, 34);
        iconBox.setMaxSize(34, 34);
        if (!item.valid) {
            Node badge = Theme.icon("triangle-alert", 13, Theme.red);
            StackPane badgeBox = new StackPane(badge);
            badgeBox.setMaxSize(16, 16);
            StackPane.setAlignment(badgeBox, Pos.BOTTOM_RIGHT);
            badgeBox.setTranslateX(3);
            badgeBox.setTranslateY(3);
            iconBox.getChildren().add(badgeBox);
        }
        iconBox.setMouseTransparent(true);
        row.getChildren().addAll(bar, iconBox);

        VBox texts = new VBox(1);
        texts.setMinWidth(0);
        texts.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(texts, Priority.ALWAYS);

        HBox titleRow = new HBox(4);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        titleRow.setMinWidth(0);
        Label name = Ui.label("", 14, item.valid ? Theme.text : Theme.gray4);
        name.setText(item.name == null ? "" : item.name);
        name.setTextOverrun(OverrunStyle.ELLIPSIS);
        name.setMinWidth(0);
        titleRow.getChildren().add(name);
        if (item.version != null && !item.version.isEmpty()) {
            Label sub = Ui.label("", 12, Theme.gray2);
            sub.setText("| " + item.version);
            sub.setOpacity(0.55);
            sub.setMinWidth(0);
            titleRow.getChildren().add(sub);
        }
        Region gap = Ui.spacer();
        HBox.setHgrow(gap, Priority.ALWAYS);
        titleRow.getChildren().add(gap);

        HBox infoRow = new HBox(6);
        infoRow.setAlignment(Pos.CENTER_LEFT);
        infoRow.setMinWidth(0);
        String inst = "";
        if (item.valid && allMode) {
            Data.Instance target = InstanceBackups.findInstance(item);
            if (target != null && target.name != null) inst = target.name;
        }
        if (inst.trim().isEmpty() && fixedIns != null && fixedIns.name != null) inst = fixedIns.name;
        if (inst.trim().isEmpty() && item.instance != null) inst = item.instance;
        String tagText = inst.trim().isEmpty()
                ? Lang.t(item.valid ? "备份" : "无效备份")
                : inst.trim();
        Label tag = Ui.label("", 10.5, Theme.accentDark);
        tag.setText(tagText);
        tag.setPadding(new Insets(0, 6, 0, 6));
        tag.setBackground(Ui.fill(Theme.accentPale3, 4));
        tag.setMinWidth(0);
        tag.setMaxWidth(180);
        tag.setTextOverrun(OverrunStyle.ELLIPSIS);
        infoRow.getChildren().add(tag);
        String meta = fmtTime(item.createdAt) + ": " + InstanceUpgrade.human(item.size)
                + " · " + Lang.tf("%d 个文件", item.files);
        String remarkText = item.remark == null || item.remark.isEmpty() ? Lang.t("无备注") : item.remark;
        String infoText = (item.valid ? "" : Lang.t("无效备份") + ": ") + meta + " · " + remarkText;
        Label info = Ui.label("", 12, Theme.gray4);
        info.setText(infoText);
        info.setTextOverrun(OverrunStyle.ELLIPSIS);
        info.setMinWidth(0);
        HBox.setHgrow(info, Priority.ALWAYS);
        infoRow.getChildren().add(info);
        texts.getChildren().addAll(titleRow, infoRow);

        HBox actions = new HBox(0);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setVisible(false);
        actions.setManaged(false);
        StackPane restore = Ui.listAction("rotate-ccw", 25, 14, Lang.t("还原到备份"), () -> askRestore(item));
        if (!item.valid) restore.setDisable(true);
        actions.getChildren().addAll(
                restore,
                Ui.listAction("pencil", 25, 14, Lang.t("编辑备份"), () -> askEdit(item)),
                Ui.listAction("folder-open", 25, 14, Lang.t("打开所在文件夹"), () -> openFolder(item)),
                Ui.listAction("trash-2", 25, 14, Lang.t("删除备份"), () -> askDelete(item)));

        row.getChildren().addAll(texts, actions);
        row.setOnMouseEntered(e -> {
            row.setBackground(Ui.fill(Theme.listHoverBg, 4));
            actions.setVisible(true);
            actions.setManaged(true);
        });
        row.setOnMouseExited(e -> {
            row.setBackground(Ui.fill(Color.TRANSPARENT, 4));
            actions.setVisible(false);
            actions.setManaged(false);
        });
        row.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.SECONDARY) {
                showMenu(row, item, e.getScreenX(), e.getScreenY());
                e.consume();
            } else if (e.getButton() == MouseButton.PRIMARY) {
                toggleSelected(item);
            }
        });
        return row;
    }

    private void showMenu(Node anchor, InstanceBackups.Item item, double screenX, double screenY) {
        List<Ui.MenuRow> menu = new ArrayList<>();
        menu.add(Ui.MenuRow.of(Lang.t("还原到备份"), "rotate-ccw", () -> askRestore(item)));
        menu.add(Ui.MenuRow.of(Lang.t("编辑备份"), "pencil", () -> askEdit(item)));
        menu.add(Ui.MenuRow.of(Lang.t("打开所在文件夹"), "folder-open", () -> openFolder(item)));
        menu.add(Ui.MenuRow.of(Lang.t("复制路径"), "copy", () -> copyPath(item)));
        menu.add(Ui.MenuRow.separator());
        if (selected.contains(item.key()) && selected.size() > 1) {
            menu.add(Ui.MenuRow.of(Lang.tf("删除所选的 %d 个备份", selected.size()), "trash-2",
                    this::askDeleteSelected));
        } else {
            menu.add(Ui.MenuRow.of(Lang.t("删除备份"), "trash-2", () -> askDelete(item)));
        }
        Ui.menuCardAt(anchor, screenX, screenY, menu.toArray(new Ui.MenuRow[0]));
    }

    private void toggleSelectAll() {
        if (busy || visible.isEmpty()) return;
        boolean all = true;
        for (InstanceBackups.Item item : visible) {
            if (!selected.contains(item.key())) {
                all = false;
                break;
            }
        }
        if (all) {
            selected.clear();
        } else {
            for (InstanceBackups.Item item : visible) selected.add(item.key());
        }
        for (Map.Entry<String, Region> e : bars.entrySet()) {
            e.getValue().setVisible(selected.contains(e.getKey()));
        }
        updateSelectionUi();
    }

    private void toggleSelected(InstanceBackups.Item item) {
        String key = item.key();
        if (!selected.add(key)) selected.remove(key);
        Region bar = bars.get(key);
        if (bar != null) bar.setVisible(selected.contains(key));
        updateSelectionUi();
    }

    private void clearSelection() {
        selected.clear();
        for (Region bar : bars.values()) bar.setVisible(false);
        updateSelectionUi();
    }

    private void updateSelectionUi() {
        updateManageButtons();
        boolean show = !selected.isEmpty();
        setSelectBarShown(show);
        if (!show) return;
        selectLabel.setText(Lang.tf("已选择 %d 个备份", selected.size()));
        selectButtons.getChildren().setAll(
                Ui.button(Lang.t("删除"), Ui.BTN_RED, this::askDeleteSelected),
                Ui.button(Lang.t("取消"), Ui.BTN_NORMAL, this::clearSelection));
    }

    private void setSelectBarShown(boolean show) {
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

    private static String fmtTime(long millis) {
        if (millis <= 0) return Lang.t("未知");
        return TIME_FMT.format(LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault()));
    }

    private void openManagedFolder() {
        if (fixedIns == null) return;
        Path dir = InstanceBackups.managedDir(fixedIns);
        try {
            Files.createDirectories(dir);
            if (!Shell.openFolder(dir.toString())) {
                win.toast(Lang.t("无法打开文件夹"), dir.toString(), 3);
            }
        } catch (Exception e) {
            win.toast(Lang.t("无法打开文件夹"), e.getMessage() == null ? "" : e.getMessage(), 3);
        }
    }

    private void openFolder(InstanceBackups.Item item) {
        if (item == null || item.zip == null) return;
        Path dir = item.zip.getParent();
        if (dir == null || !Files.isDirectory(dir)) {
            win.toast(Lang.t("无法打开文件夹"), dir == null ? "" : dir.toString(), 3);
            return;
        }
        if (!Shell.openFolder(dir.toString())) {
            win.toast(Lang.t("无法打开文件夹"), dir.toString(), 3);
        }
    }

    private void copyPath(InstanceBackups.Item item) {
        if (item == null || item.zip == null) return;
        ClipboardContent cc = new ClipboardContent();
        cc.putString(item.zip.toString());
        Clipboard.getSystemClipboard().setContent(cc);
        win.toast(Lang.t("已复制"), item.zip.getFileName().toString(), 1);
    }

    private boolean blockedByGame() {
        if (win.isGameRunning() || win.isLaunching()) {
            win.toast(Lang.t("请先退出游戏"), Lang.t("游戏正在运行，请先关闭游戏后再备份或还原。"), 2);
            return true;
        }
        return false;
    }

    private void askCreate() {
        if (fixedIns == null || !data.instances.contains(fixedIns)) {
            win.toast(Lang.t("实例列表已更新"), Lang.t("请重新选择实例。"), 2);
            return;
        }
        if (blockedByGame()) return;
        String defName = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        Dialogs.backupInfo(win, "新建备份", defName, "", (name, remark) -> startCreate(fixedIns, name, remark));
    }

    private void startCreate(Data.Instance ins, String name, String remark) {
        if (blockedByGame()) return;
        Tasks.Task task = new Tasks.Task("备份实例 · " + (ins.name == null ? "" : ins.name));
        task.subs.add(new Tasks.SubTask("写入压缩包"));
        Tasks.INSTANCE.add(task);
        SideProgressPanel panel = win.openSidePanel("正在备份实例", ins.name, task::cancel);
        if (panel == null) {
            Tasks.INSTANCE.list.remove(task);
            win.toast(Lang.t("请稍后"), Lang.t("已有备份、还原或启动操作正在进行，请稍后再试。"), 2);
            return;
        }
        panel.update(Lang.t("正在收集文件"), 0, 0, 0);
        Threads.start("TCL-Backup-Create", () -> {
            try {
                InstanceBackups.Item created = InstanceBackups.create(ins, name, remark, task, panel::update);
Tasks.finish(task, Tasks.State.DONE);
                task.progress = 1;
                task.stage = Lang.t("备份完成");
                if (!task.subs.isEmpty()) task.subs.get(0).state = Tasks.State.DONE;
                String msg = created.servers ? Lang.tf("共 %d 个文件，含服务器列表。", created.files)
                        : Lang.tf("共 %d 个文件。", created.files);
                Platform.runLater(() -> {
                    win.toast(Lang.t("备份完成"), msg, 1);
                    panel.finish(Lang.t("备份完成"), true, this::afterChange);
                });
            } catch (Throwable e) {
                boolean canceled = task.canceled;
Tasks.finish(task, canceled ? Tasks.State.CANCELED : Tasks.State.FAILED);
                if (!task.subs.isEmpty()) {
                    task.subs.get(0).state = canceled ? Tasks.State.CANCELED : Tasks.State.FAILED;
                }
                String msg = e.getMessage() == null ? Lang.t("备份失败") : e.getMessage();
                task.stage = canceled ? Lang.t("已取消") : msg;
                if (!canceled) task.error = msg;
                Platform.runLater(() -> {
                    win.toast(canceled ? Lang.t("已取消") : Lang.t("备份失败"), canceled ? "" : msg, canceled ? 2 : 3);
                    panel.finish(canceled ? Lang.t("已取消") : msg, false, this::afterChange);
                });
            }
        });
    }

    private void askRestore(InstanceBackups.Item item) {
        if (item == null) return;
        if (!item.valid) {
            win.toast(Lang.t("还原失败"), Lang.t("无效的备份文件。"), 3);
            return;
        }
        Data.Instance target = fixedIns != null ? fixedIns : InstanceBackups.findInstance(item);
        if (target == null || !data.instances.contains(target)) {
            win.toast(Lang.t("还原失败"), Lang.t("找不到对应的实例，无法还原。"), 3);
            return;
        }
        if (blockedByGame()) return;
        String msg = Lang.tf("确定要把「%s」还原到实例「%s」吗？", item.name, target.name)
                + "\n" + Lang.t("还原会覆盖同名文件，其余文件保留。")
                + "\n" + Lang.t("还原前会另存 servers.dat。");
        Dialogs.confirm(win, Lang.t("还原到备份"), msg, () -> startRestore(item, target), true);
    }

    private void startRestore(InstanceBackups.Item item, Data.Instance target) {
        if (blockedByGame()) return;
        Path game = Isolation.run(target).toAbsolutePath().normalize();
        String targetName = target.name == null ? "" : target.name;
        Tasks.Task task = new Tasks.Task("还原实例 · " + targetName);
        task.subs.add(new Tasks.SubTask("解压备份"));
        Tasks.INSTANCE.add(task);
        SideProgressPanel panel = win.openSidePanel("正在还原实例", item.name, task::cancel);
        if (panel == null) {
            Tasks.INSTANCE.list.remove(task);
            win.toast(Lang.t("请稍后"), Lang.t("已有备份、还原或启动操作正在进行，请稍后再试。"), 2);
            return;
        }
        panel.update(Lang.t("正在解压备份"), 0, 0, 0);
        Threads.start("TCL-Backup-Restore", () -> {
            try {
                InstanceBackups.RestoreOutcome out = InstanceBackups.restoreItem(item, game, task, panel::update);
                task.progress = 1;
                if (!task.subs.isEmpty()) task.subs.get(0).state = out.serversOk ? Tasks.State.DONE : Tasks.State.FAILED;
                String title;
                String body;
                int type;
                if (!out.serversOk) {
                    title = Lang.t("服务器列表还原失败");
                    body = out.hadRollback ? Lang.t("已回滚 servers.dat，其余已还原。")
                            : Lang.t("已移除无法读取的 servers.dat，实例其它文件已还原。");
                    type = 3;
Tasks.finish(task, Tasks.State.FAILED);
                    task.stage = title;
                    task.error = body;
                } else if (out.result.servers) {
                    title = Lang.t("还原完成");
                    body = Lang.tf("共 %d 个文件 · 服务器列表已还原 %d 项", out.result.files, out.serverCount);
                    type = 1;
Tasks.finish(task, Tasks.State.DONE);
                    task.stage = Lang.t("还原完成");
                } else {
                    title = Lang.t("还原完成");
                    body = Lang.tf("共 %d 个文件 · 服务器列表留着", out.result.files);
                    type = 1;
Tasks.finish(task, Tasks.State.DONE);
                    task.stage = Lang.t("还原完成");
                }
                final String fTitle = title;
                final String fBody = body;
                final int fType = type;
                final boolean success = out.serversOk;
                Platform.runLater(() -> {
                    win.toast(fTitle, fBody, fType);
                    panel.finish(fTitle, success, this::afterChange);
                });
            } catch (Throwable e) {
                boolean canceled = task.canceled;
Tasks.finish(task, canceled ? Tasks.State.CANCELED : Tasks.State.FAILED);
                if (!task.subs.isEmpty()) {
                    task.subs.get(0).state = canceled ? Tasks.State.CANCELED : Tasks.State.FAILED;
                }
                String msg = e.getMessage() == null ? Lang.t("还原失败") : e.getMessage();
                task.stage = canceled ? Lang.t("已取消") : msg;
                if (!canceled) task.error = msg;
                Platform.runLater(() -> {
                    win.toast(canceled ? Lang.t("已取消") : Lang.t("还原失败"), canceled ? "" : msg, canceled ? 2 : 3);
                    panel.finish(canceled ? Lang.t("已取消") : msg, false, this::afterChange);
                });
            }
        });
    }

    private void askEdit(InstanceBackups.Item item) {
        if (item == null) return;
        Dialogs.backupInfo(win, "编辑备份", item.name, item.remark, (name, remark) -> {
            try {
                InstanceBackups.updateInfo(item, name, remark);
                win.toast(Lang.t("已保存"), name, 1);
                if (loadedOnce) refreshAll();
            } catch (Exception e) {
                win.toast(Lang.t("修改失败"), e.getMessage() == null ? "" : e.getMessage(), 3);
            }
        });
    }

    private void askDelete(InstanceBackups.Item item) {
        if (item == null) return;
        String msg = Lang.tf("确定要删除备份「%s」吗？", item.name) + "\n" + Lang.t("删除后无法恢复。");
        Dialogs.confirm(win, Lang.t("删除备份"), msg, () -> deleteItems(List.of(item)), true);
    }

    private void askDeleteSelected() {
        List<InstanceBackups.Item> targets = new ArrayList<>();
        for (String key : selected) {
            InstanceBackups.Item item = items.get(key);
            if (item != null) targets.add(item);
        }
        if (targets.isEmpty()) return;
        String msg = Lang.tf("确定要删除所选的 %d 个备份吗？", targets.size()) + "\n" + Lang.t("删除后无法恢复。");
        Dialogs.confirm(win, Lang.t("删除备份"), msg, () -> deleteItems(targets), true);
    }

    private void deleteItems(List<InstanceBackups.Item> targets) {
        Threads.start("TCL-Backups-Delete", () -> {
            int deleted = 0;
            String firstError = null;
            for (InstanceBackups.Item item : targets) {
                try {
                    if (InstanceBackups.deleteItem(item)) deleted++;
                } catch (Exception e) {
                    if (firstError == null) firstError = e.getMessage() == null ? e.toString() : e.getMessage();
                    data.log("删除备份失败：" + Log.describe(e));
                }
            }
            final int n = deleted;
            final String err = firstError;
            Platform.runLater(() -> {
                if (err != null) win.toast(Lang.t("删除失败"), err, 3);
                else win.toast(Lang.t("备份已删除"), Lang.tf("已删除 %d 个备份", n), 1);
                reload();
            });
        });
    }

    private void afterChange() {
        if (fixedIns != null) {
            if (host != null && gen == host.buildGen() && "instanceSetup".equals(win.currentKey)) {
                win.refreshRight();
            }
        } else {
            reload();
        }
    }
}
