package tcraft;

import javafx.animation.RotateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.util.Duration;

import javafx.animation.Timeline;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Interpolator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class PageDownload implements Page {

    private final MainWindow win;
    private final Data data = Data.get();

    public PageDownload(MainWindow win) {
        this.win = win;
    }

    @Override
    public double leftWidth() {
        return Lang.mode == 1 ? 190 : 160;
    }

    @Override
    public String sectionKey() {
        return data.downloadCategory;
    }

    @Override
    public Node left() {
        VBox panel = new VBox(0);
        panel.setPadding(new Insets(14, 12, 10, 12));
        panel.setMaxWidth(Double.MAX_VALUE);
        panel.setMaxHeight(Double.MAX_VALUE);
        panel.getChildren().add(category("原版游戏", "box", "原版游戏"));
        Label group = Ui.label("社区资源", 12, Theme.text);
        group.setOpacity(0.6);
        VBox.setMargin(group, new Insets(16, 5, 4, 2));
        panel.getChildren().add(group);
        panel.getChildren().add(category("Mod", "puzzle", "Mod"));
        panel.getChildren().add(category("整合包", "package", "整合包"));
        panel.getChildren().add(category("数据包", "file-box", "数据包"));
        panel.getChildren().add(category("资源包", "image", "资源包"));
        panel.getChildren().add(category("光影包", "sun", "光影包"));
        panel.getChildren().add(category("世界", "earth", "世界"));
        panel.getChildren().add(category("收藏夹", "heart", "收藏夹"));
        return panel;
    }

    private Node category(String title, String icon, String key) {
        Ui.ListItem item = new Ui.ListItem(Theme.icon(icon, 17, Theme.text), title, null, 34);
        item.setUserData(key);
        item.setSelected(key.equals(data.downloadCategory));
        StackPane refresh = Ui.iconButton("refresh-cw", 22, 13, "刷新", () -> {
            data.downloadCategory = key;
            win.toast("正在刷新", title, 0);
            if ("原版游戏".equals(key)) {
                data.refreshVersions(true, () -> {
                    if ("download".equals(win.currentKey) && key.equals(data.downloadCategory)) {
                        win.refreshRight(false);
                    }
                });
            }
            clearResourceCache(key);
            win.refreshRight(false);
        });
        refresh.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> e.consume());
        refresh.addEventFilter(MouseEvent.MOUSE_CLICKED, e -> {
            if (Performance.lowEnd()) return;
            RotateTransition rt = new RotateTransition(Duration.millis(520), refresh);
            rt.setByAngle(360);
            rt.play();
        });
        item.addAction(refresh);
        item.setOnMouseClicked(e -> {
            if (key.equals(data.downloadCategory)) return;
            data.downloadCategory = key;
            win.refreshRight(false);
        });
        VBox.setMargin(item, new Insets(0, 0, 1, 0));
        return item;
    }

    @Override
    public String subViewTitle() {
        if (!inSelectPage) return null;
        return selectVersion == null ? Lang.t("版本选择") : selectVersion.id;
    }

    @Override
    public Node right() {
        ScrollPane scroll = Ui.scroll(new StackPane());
        contentScroll = scroll;
        scroll.setPadding(new Insets(0));
        VBox page = new VBox();
        page.setPadding(new Insets(22, 25, 24, 25));
        page.setFillWidth(true);
        page.setMaxWidth(Double.MAX_VALUE);
        scroll.setContent(page);
        buildContent(page);
        javafx.application.Platform.runLater(this::promptVersionErrorIfAny);
        if (ZhEngine.chineseUi()) {
            if (!ZhEngine.installed()) {
                javafx.application.Platform.runLater(() -> ZhEngineInstaller.promptIfMissing(win));
            } else if (data.getBool("AutoCheckZhEngine", true)) {
                javafx.application.Platform.runLater(() -> ZhEngineInstaller.checkSilently(win));
            }
        }
        ensureStartLayer();
        StackPane root = new StackPane(scroll, startLayer);
        root.setMaxWidth(Double.MAX_VALUE);
        root.setMaxHeight(Double.MAX_VALUE);
        startLayer.setPickOnBounds(false);
        StackPane.setAlignment(startLayer, Pos.BOTTOM_CENTER);
        StackPane.setMargin(startLayer, new Insets(0, 0, 20, 0));
        showStartButton(inSelectPage && "原版游戏".equals(data.downloadCategory));
        return root;
    }

    // The bar has to exist before the select page is opened, otherwise the first
    // version click creates a node that is not in the scene and nothing shows.
    private void ensureStartLayer() {
        if (startLayer != null) return;
        startButton = Ui.extraTextButton("download", "开始下载", this::startInstallFromSelect);
        startButton.setVisible(false);
        startLayer = new StackPane(startButton);
        startLayer.setAlignment(Pos.BOTTOM_CENTER);
        startLayer.setPadding(new Insets(0, 0, 20, 0));
        startLayer.setVisible(false);
    }

    private void buildContent(VBox page) {
        page.getChildren().clear();
        switch (data.downloadCategory) {
            case "原版游戏" -> buildVanilla(page);
            case "世界" -> buildResources(page, "世界");
            case "收藏夹" -> buildFavorites(page);
            default -> buildResources(page, data.downloadCategory);
        }
    }

    private VBox vanillaBox;
    private VBox selectBox;
    private StackPane pagesOverlap;
    private volatile Data.McVersion selectVersion;
    private TextField selectNameField;
    private StackPane selectIcon;
    private Label renameHint;
    private StackPane restoreBtn;
    private boolean inSelectPage;
    private boolean nameEdited;
    private boolean settingName;
    private VBox hintBox;
    private final java.util.List<LoaderCard> loaderCardList = new java.util.ArrayList<>();
    private final Map<String, String> sel = new java.util.HashMap<>();
    private final Map<String, Integer> versionPages = new java.util.HashMap<>();
    private StackPane startLayer;
    private StackPane startButton;
    private ScrollPane contentScroll;
    private boolean installing;
    private final java.util.Set<String> installerTasks = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static class LoaderCard {
        String key;
        String title;
        String blockImg;
        String loaderKey;
        boolean installerOnly;
        Ui.Card card;
        Node statusIcon;
        Label statusLabel;
        StackPane clearBtn;
        StackPane resetBtn;
        VBox list;
        String error; // Error text; null means OK
        boolean failed;
        java.util.List<String> versions;
        boolean fetched;
        int requestSeq;
        int pageNo;
    }

    private void buildVanilla(VBox page) {
        vanillaBox = new VBox(0);
        vanillaBox.setMaxWidth(Double.MAX_VALUE);
        Ui.LoadCard versionLoad = null;
        if (data.versions.isEmpty()) {
            versionLoad = new Ui.LoadCard("正在获取 Minecraft 版本列表", "连接 Mojang…");
            StackPane box = new StackPane(versionLoad);
            box.setAlignment(Pos.TOP_CENTER);
            box.setPadding(new Insets(30, 0, 0, 0));
            box.setPickOnBounds(false);
            vanillaBox.getChildren().add(box);
        }
        final Ui.LoadCard loadRef = versionLoad;
        final long revBefore = data.versionRevision();
        data.refreshVersions(false, () -> {
            if (win.currentPageNode() != this) return;
            if (inSelectPage) return;
            // Rebuild only when the list really changed, so a failed retry cannot loop
            if (data.versionRevision() != revBefore) {
                if ("download".equals(win.currentKey) && "原版游戏".equals(data.downloadCategory)) {
                    win.refreshRight();
                }
                return;
            }
            promptVersionErrorIfAny();
        }, p -> {
            if (loadRef == null) return;
            javafx.application.Platform.runLater(() -> {
                loadRef.setProgress(p);
                loadRef.setStage(Lang.t(p >= 1 ? "解析版本列表…" : "下载版本清单…"));
            });
        });
        Data.McVersion release = data.firstOf("release");
        Data.McVersion snapshot = data.firstOf("snapshot");
        if (data.versions.isEmpty()) {
            page.getChildren().add(vanillaBox);
            return;
        }
        if (data.isFallbackVersions()) {
            vanillaBox.getChildren().add(Ui.hint(
                    Lang.t("官方清单拉取失败，显示离线数据。")
                            + Lang.t("联网后点「刷新」即可获取真实清单。"), 2));
        }
        Ui.Card latest = Ui.card("最新版本");
        latest.setSpacing(0);
        latest.setContentPadding(new Insets(4, 12, 10, 12));
        if (release != null) {
            Data.McVersion copy = new Data.McVersion(release.id, release.type, release.time);
            copy.lore = data.isFallbackVersions() ? Lang.t("离线兜底数据 · ") + release.time
                    : Lang.t("最新正式版，发布于 ") + release.time;
            latest.add(versionRow(copy, true));
        }
        if (snapshot != null) {
            Data.McVersion copy = new Data.McVersion(snapshot.id, snapshot.type, snapshot.time);
            copy.lore = data.isFallbackVersions() ? Lang.t("离线兜底数据 · ") + snapshot.time
                    : Lang.t("最新预览版，发布于 ") + snapshot.time;
            latest.add(versionRow(copy, true));
        }
        VBox.setMargin(latest, new Insets(0, 0, 15, 0));
        vanillaBox.getChildren().add(latest);

        for (String group : new String[]{"正式版", "预览版", "远古版", "愚人节版"}) {
            List<Data.McVersion> list = data.versionsOf(group);
            if (list.isEmpty()) continue;
            Ui.Card card = Ui.card(group);
            card.setContentPadding(new Insets(0, 12, 10, 12));
            VBox rows = new VBox(0);
            card.add(rows);
            card.setLazyContent(() -> renderVanillaGroup(rows, group, list));
            card.setCollapsed(true);
            VBox.setMargin(card, new Insets(0, 0, 15, 0));
            vanillaBox.getChildren().add(card);
        }

        selectBox = new VBox(0);
        selectBox.setMaxWidth(Double.MAX_VALUE);
        selectBox.setVisible(false);
        selectBox.setManaged(false);
        pagesOverlap = new StackPane(vanillaBox, selectBox);
        pagesOverlap.setPickOnBounds(false);
        StackPane.setAlignment(vanillaBox, Pos.TOP_LEFT);
        StackPane.setAlignment(selectBox, Pos.TOP_LEFT);
        pagesOverlap.setMaxWidth(Double.MAX_VALUE);
        page.getChildren().add(pagesOverlap);
        // A rebuild must not drop the user back to the list with the selection
        // still remembered, so the select page is restored here.
        if (inSelectPage && selectVersion != null) {
            ensureSelectPage();
            vanillaBox.setVisible(false);
            vanillaBox.setManaged(false);
            selectBox.setVisible(true);
            selectBox.setManaged(true);
            selectBox.setOpacity(1);
            selectBox.setTranslateX(0);
            updateStartButton();
        }
    }

    private void renderVanillaGroup(VBox rows, String group, List<Data.McVersion> list) {
        rows.getChildren().clear();
        final int pageSize = 12;
        int pages = Math.max(1, (list.size() + pageSize - 1) / pageSize);
        int page = Math.max(0, Math.min(versionPages.getOrDefault(group, 0), pages - 1));
        versionPages.put(group, page);
        int from = page * pageSize;
        int to = Math.min(from + pageSize, list.size());
        for (int i = from; i < to; i++) rows.getChildren().add(versionRow(list.get(i), false));
        if (pages > 1) {
            rows.getChildren().add(Ui.pager(page, pages, list.size(), p -> {
                versionPages.put(group, p);
                renderVanillaGroup(rows, group, list);
            }));
        }
    }


    private void ensureSelectPage() {
        if (selectNameField == null) buildSelectPage();
    }

    private void buildSelectPage() {
        selectBox.getChildren().clear();

        StackPane nameCard = new StackPane();
        nameCard.setBackground(Ui.fill(Theme.cardBg, 14));
        nameCard.setPadding(new Insets(12, 12, 10, 12));
        nameCard.setMaxWidth(Double.MAX_VALUE);

        selectIcon = new StackPane();
        selectIcon.setMinSize(30, 30);
        selectIcon.setPrefSize(30, 30);
        selectIcon.setMaxSize(30, 30);
        selectIcon.getChildren().add(Ui.image("Grass.png", 30, 30, true));

        selectNameField = new TextField();
        selectNameField.setPromptText(Lang.t("实例名称（必填）"));
        selectNameField.setFont(Theme.font(15));
        selectNameField.setStyle("-fx-background-color: transparent;"
                + "-fx-font-size: 15; -fx-font-weight: bold; -fx-padding: 2 4 2 4;"
                + "-fx-focus-color: transparent; -fx-faint-focus-color: transparent;");
        renameHint = Ui.label("", 11, Theme.gray2);
        renameHint.setVisible(false);
        restoreBtn = Ui.iconButton("rotate-ccw", 20, 11, "撤销更改（恢复默认名称）", () -> {
            if (selectVersion != null) setName(getSelectName());
        });
        restoreBtn.setVisible(false);
        HBox renameRow = new HBox(4, renameHint, restoreBtn);
        renameRow.setAlignment(Pos.CENTER_LEFT);
        VBox nameCol = new VBox(2, selectNameField, renameRow);
        HBox.setHgrow(nameCol, Priority.ALWAYS);
        HBox nameRow = new HBox(10, selectIcon, nameCol);
        nameRow.setAlignment(Pos.CENTER_LEFT);
        nameCard.getChildren().add(nameRow);

        hintBox = new VBox(8);
        hintBox.setVisible(false);
        hintBox.setManaged(false);

        loaderCardList.add(makeLoaderCard(Loaders.FORGE, "Forge", "Anvil.png", Loaders.FORGE, false));
        loaderCardList.add(makeLoaderCard(Loaders.NEOFORGE, "NeoForge", "NeoForge.png", Loaders.NEOFORGE, false));
        loaderCardList.add(makeLoaderCard(Loaders.FABRIC, "Fabric", "Fabric.png", Loaders.FABRIC, false));
        loaderCardList.add(makeLoaderCard(Loaders.LEGACYFABRIC, "LegacyFabric", "Fabric.png", Loaders.LEGACYFABRIC, false));
        loaderCardList.add(makeLoaderCard(Loaders.CLEANROOM, "Cleanroom（仅支持 1.12.2，点击下载安装器）", "Anvil.png", Loaders.CLEANROOM, true));
        loaderCardList.add(makeLoaderCard(Loaders.LABYMOD, "LabyMod（点击下载安装器）", "Egg.png", Loaders.LABYMOD, true));
        loaderCardList.add(makeLoaderCard(Loaders.FABRICAPI, "Fabric API", "Fabric.png", Loaders.FABRICAPI, false));
        loaderCardList.add(makeLoaderCard(Loaders.OPTIFINE, "OptiFine", "GrassPath.png", Loaders.OPTIFINE, false));
        loaderCardList.add(makeLoaderCard(Loaders.OPTIFABRIC, "OptiFabric", "OptiFabric.png", Loaders.OPTIFABRIC, false));
        loaderCardList.add(makeLoaderCard(Loaders.LITELOADER, "LiteLoader", "Egg.png", Loaders.LITELOADER, false));

        ensureStartLayer();

        selectNameField.setOnAction(e -> {
            if (inSelectPage && startButton != null && !startButton.isDisabled()) startInstallFromSelect();
        });
        selectNameField.textProperty().addListener((o, a, b) -> {
            if (!settingName) nameEdited = true;
            refreshRenameHint();
            updateStartButton();
        });

        VBox selectContent = new VBox(10);
        selectContent.getChildren().add(nameCard);
        selectContent.getChildren().add(hintBox);
        for (LoaderCard lc : loaderCardList) selectContent.getChildren().add(lc.card);
        selectContent.setPadding(new Insets(2, 2, 0, 2));
        selectBox.getChildren().add(selectContent);

        refreshAll();
    }

    private LoaderCard makeLoaderCard(String key, String title, String blockImg, String loaderKey, boolean installerOnly) {
        LoaderCard lc = new LoaderCard();
        lc.key = key;
        lc.title = title;
        lc.blockImg = blockImg;
        lc.loaderKey = loaderKey;
        lc.installerOnly = installerOnly;

        Ui.Card card = Ui.card(title);
        lc.card = card;
        card.setSpacing(0);
        card.setCollapsible(true);
        card.setCollapsed(true);
        card.header.setPadding(new Insets(0, 15, 0, 20));
        card.header.setMinHeight(40);
        card.header.setPrefHeight(40);
        card.header.setMaxHeight(40);
        Label t = card.titleLabel();
        // Title column is 112 wide; long titles are not truncated
        t.setMinWidth(112);
        t.setMaxWidth(Region.USE_PREF_SIZE);
        lc.statusIcon = Ui.image(blockImg, 18, 18, true);
        lc.statusIcon.setVisible(false);
        lc.statusLabel = Ui.label("可以添加", 11.5, Theme.gray4);
        javafx.scene.control.Tooltip statusTip = new javafx.scene.control.Tooltip();
        statusTip.textProperty().bind(lc.statusLabel.textProperty());
        javafx.scene.control.Tooltip.install(lc.statusLabel, statusTip);
        lc.clearBtn = Ui.iconButton("x", 22, 11, "清除选择", () -> clearCard(lc));
        lc.clearBtn.setVisible(false);
        lc.resetBtn = Ui.iconButton("rotate-ccw", 22, 12, "重置", () -> resetCard(lc));
        lc.resetBtn.setVisible(false);
        card.header.getChildren().add(1, lc.statusIcon);
        card.header.getChildren().add(2, lc.statusLabel);
        card.header.getChildren().add(4, lc.clearBtn);
        card.header.getChildren().add(5, lc.resetBtn);
        lc.resetBtn.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> e.consume());

        lc.list = new VBox(2);
        card.setContentPadding(new Insets(0, 12, 10, 12));
        card.add(lc.list);
        card.setLazyContent(() -> loadCardList(lc));
        return lc;
    }

    private void loadCardList(LoaderCard lc) {
        if (lc.versions != null) {
            rebuildList(lc);
            return;
        }
        lc.list.getChildren().setAll(loaderLoading(lc));
        prefetchOne(lc);
    }

    private Node loaderLoading(LoaderCard lc) {
        Ui.LoadCard card = new Ui.LoadCard(Lang.tf("正在获取 %s 版本列表", Lang.t(lc.title)), Lang.t("拉取版本清单…"));
        StackPane box = new StackPane(card);
        box.setPadding(new Insets(8, 0, 8, 0));
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private void prefetchOne(LoaderCard lc) {
        if (lc.fetched) return;
        lc.fetched = true;
        final int seq = ++lc.requestSeq;
        String mc = selectVersion == null ? "" : selectVersion.id;
        Thread t = new Thread(() -> {
            try {
                java.util.List<String> v = Loaders.versions(lc.loaderKey, mc);
                javafx.application.Platform.runLater(() -> {
                    // Drop stale results after a version change or a newer request
                    String now = selectVersion == null ? "" : selectVersion.id;
                    if (seq != lc.requestSeq || !now.equals(mc)) return;
                    lc.versions = v;
                    lc.error = null;
                    lc.failed = false;
                    lc.fetched = true;
                    if (autoSelect(lc)) { refreshAll(); }
                    rebuildList(lc);
                    refreshAll();
                });
            } catch (Throwable e) {
                // Errors must also clear the loading state, or the card stays empty forever
                javafx.application.Platform.runLater(() -> {
                    String now = selectVersion == null ? "" : selectVersion.id;
                    if (seq != lc.requestSeq || !now.equals(mc)) return;
                    lc.versions = null; // Retry on next expand
                    lc.failed = true;
                    lc.error = e.getMessage() == null ? Lang.t("获取失败") : Lang.t(e.getMessage());
                    lc.fetched = false;
                    lc.list.getChildren().setAll(loaderError(lc));
                    refreshAll();
                });
            }
        }, "TCL-Loader-" + lc.key);
        t.setDaemon(true);
        t.start();
    }

    private void rebuildList(LoaderCard lc) {
        if (lc.list == null) return;
        lc.pageNo = 0;
        renderLoaderPage(lc);
    }

    private void renderLoaderPage(LoaderCard lc) {
        if (lc.list == null) return;
        lc.list.getChildren().clear();
        if (lc.versions == null) {
            lc.list.getChildren().add(loaderLoading(lc));
            return;
        }
        if (lc.versions.isEmpty()) {
            if (lc.error != null) {
                lc.list.getChildren().add(loaderError(lc));
            } else {
                lc.list.getChildren().add(Ui.hint(Lang.t("该 Minecraft 版本没有可用的 ") + Lang.t(lc.title), 1));
            }
            return;
        }
        final int pageSize = 10;
        int pages = Math.max(1, (lc.versions.size() + pageSize - 1) / pageSize);
        lc.pageNo = Math.max(0, Math.min(lc.pageNo, pages - 1));
        int from = lc.pageNo * pageSize;
        int to = Math.min(from + pageSize, lc.versions.size());
        for (int i = from; i < to; i++) {
            String v = lc.versions.get(i);
            String info = lc.installerOnly ? installerRowInfo(lc, v) : null;
            addVersionRow(lc, v, info, lc.list);
        }
        if (pages > 1) {
            lc.list.getChildren().add(Ui.pager(lc.pageNo, pages, lc.versions.size(), page -> {
                lc.pageNo = page;
                renderLoaderPage(lc);
            }));
        }
    }

    private String installerRowInfo(LoaderCard lc, String version) {
        if (Loaders.LABYMOD.equals(lc.loaderKey)) {
            return "snapshot".equals(version) ? "快照版（安装器）" : "正式版（安装器）";
        }
        return "GitHub Releases（安装器）";
    }

    private void addVersionRow(LoaderCard lc, String version, String info, VBox target) {
        boolean installerOnly = lc.installerOnly;
        Ui.ListItem row = new Ui.ListItem(Ui.image(lc.blockImg, 22, 22, true), version, info, 40);
        String chosen = sel.getOrDefault(lc.key, "");
        row.setSelected(version.equals(chosen));
        row.setOnMouseClicked(e -> {
            if (installerOnly) {
                downloadInstaller(lc, version);
            } else {
                String cur = sel.getOrDefault(lc.key, "");
                if (cur.equals(version)) clearCard(lc);
                else selectVersionFor(lc, version);
            }
        });
        target.getChildren().add(row);
    }

    private void selectVersionFor(LoaderCard lc, String version) {
        // Only one game loader can be installed; keep optional Fabric add-ons in sync
        if (isPrimaryLoader(lc.key)) {
            for (LoaderCard other : loaderCardList) {
                if (!other.key.equals(lc.key) && isPrimaryLoader(other.key)) sel.remove(other.key);
            }
            if (!Loaders.FABRIC.equals(lc.key)) {
                sel.remove(Loaders.FABRICAPI);
                sel.remove(Loaders.OPTIFABRIC);
            }
        }
        if (Loaders.OPTIFABRIC.equals(lc.key)
                && (sel.getOrDefault(Loaders.FABRIC, "").isEmpty()
                || sel.getOrDefault(Loaders.OPTIFINE, "").isEmpty())) {
            return;
        }
        sel.put(lc.key, version);
        if (lc.card != null) lc.card.setCollapsed(true);
        refreshAll();
    }

    private static boolean isPrimaryLoader(String key) {
        return Loaders.FORGE.equals(key) || Loaders.NEOFORGE.equals(key) || Loaders.FABRIC.equals(key)
                || Loaders.LEGACYFABRIC.equals(key) || Loaders.LITELOADER.equals(key);
    }

    // One-click reset beside a resource list failure hint.
    private Node resourceError(String detail, Runnable retry) {
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_LEFT);
        Label lab = Ui.label(detail, 12.5, Theme.gray2);
        lab.setWrapText(true);
        // HBox grows children only within maxWidth; without this, long hints push out the button.
        lab.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(lab, Priority.ALWAYS);
        row.getChildren().addAll(lab, Ui.button("重置", Ui.BTN_NORMAL, retry));
        return row;
    }

    // Retry path: invalidate in-flight requests and clear caches for this list.
    private void resetCard(LoaderCard lc) {
        String mc = selectVersion == null ? "" : selectVersion.id;
        lc.requestSeq++;
        Loaders.clearCache(lc.loaderKey, mc);
        if (Loaders.FABRICAPI.equals(lc.loaderKey)) Modrinth.clearVersionCache("fabric-api");
        if (Loaders.OPTIFABRIC.equals(lc.loaderKey)) CurseForge.clearFilesCache(322385);
        lc.versions = null;
        lc.error = null;
        lc.failed = false;
        lc.fetched = false;
        lc.pageNo = 0;
        if (lc.list != null) lc.list.getChildren().setAll(loaderLoading(lc));
        refreshAll();
        prefetchOne(lc);
    }

    private Node loaderError(LoaderCard lc) {
        HBox hint = Ui.hint(Lang.t(lc.title) + Lang.t(" 版本列表获取失败：") + Lang.t(lc.error), 2);
        // Ui.hint's Label has hgrow=ALWAYS; freeing maxWidth lets long errors wrap instead of hiding buttons.
        for (Node n : hint.getChildren()) {
            if (n instanceof Label l) l.setMaxWidth(Double.MAX_VALUE);
        }
        StackPane reset = Ui.button("重置", Ui.BTN_NORMAL, () -> resetCard(lc));
        reset.setMinHeight(24);
        reset.setMaxHeight(24);
        hint.getChildren().add(reset);
        return hint;
    }

    private void clearCard(LoaderCard lc) {
        sel.remove(lc.key);
        if (Loaders.FABRIC.equals(lc.key)) {
            sel.remove(Loaders.FABRICAPI);
            sel.remove(Loaders.OPTIFABRIC);
        } else if (Loaders.OPTIFINE.equals(lc.key)) {
            sel.remove(Loaders.OPTIFABRIC);
        }
        if (lc.card != null) lc.card.setCollapsed(true);
        refreshAll();
    }

    private boolean autoSelect(LoaderCard lc) {
        if (!Loaders.FABRICAPI.equals(lc.key) && !Loaders.OPTIFABRIC.equals(lc.key)) return false;
        if (lc.versions == null || lc.versions.isEmpty()) return false;
        boolean already = sel.containsKey(lc.key);
        if (already) return false;
        boolean pick = Loaders.FABRICAPI.equals(lc.key)
                ? !sel.getOrDefault(Loaders.FABRIC, "").isEmpty()
                : !sel.getOrDefault(Loaders.FABRIC, "").isEmpty() && !sel.getOrDefault(Loaders.OPTIFINE, "").isEmpty();
        if (!pick) return false;
        if (Loaders.OPTIFABRIC.equals(lc.key) && dropOf(selectVersion.id) >= 140 && dropOf(selectVersion.id) <= 150) return false;
        sel.put(lc.key, lc.versions.get(0));
        return true;
    }

    private void refreshAll() {
        String mc = selectVersion == null ? "" : selectVersion.id;
        int drop = dropOf(mc);
        for (LoaderCard lc : loaderCardList) {
            boolean vis = visibilityOf(lc, mc, drop);
            lc.card.setVisible(vis);
            lc.card.setManaged(vis);
            if (!vis) continue;
            String chosen = sel.getOrDefault(lc.key, "");
            if (lc.installerOnly) {
                collapse(lc.statusIcon, false);
                collapse(lc.statusLabel, false);
                collapse(lc.clearBtn, false);
                collapse(lc.resetBtn, false);
                continue;
            }
            if (!chosen.isEmpty()) {
                collapse(lc.statusIcon, true);
                lc.statusLabel.setText(chosen);
                lc.statusLabel.setTextFill(Theme.gray1);
                collapse(lc.clearBtn, true);
            } else {
                collapse(lc.statusIcon, false);
                String status = (lc.error != null) ? Lang.t(lc.error) : "可以添加";
                lc.statusLabel.setText(status);
                lc.statusLabel.setTextFill(lc.failed ? Theme.red : Theme.gray4);
                collapse(lc.clearBtn, false);
            }
            collapse(lc.resetBtn, lc.failed);
        }
        refreshHints();
        autoName();
        updateStartButton();
        refreshSelectIcon();
    }

    private void refreshSelectIcon() {
        if (selectIcon == null) return;
        String img;
        if (!sel.getOrDefault(Loaders.FABRIC, "").isEmpty()) img = "Fabric.png";
        else if (!sel.getOrDefault(Loaders.FORGE, "").isEmpty()) img = "Anvil.png";
        else if (!sel.getOrDefault(Loaders.NEOFORGE, "").isEmpty()) img = "NeoForge.png";
        else if (!sel.getOrDefault(Loaders.LITELOADER, "").isEmpty()) img = "Egg.png";
        else if (!sel.getOrDefault(Loaders.OPTIFINE, "").isEmpty()) img = "GrassPath.png";
        else img = selectVersion != null ? selectVersion.icon() : "Grass.png";
        selectIcon.getChildren().setAll(Ui.image(img, 30, 30, true));
    }

    private boolean visibilityOf(LoaderCard lc, String mc, int drop) {
        switch (lc.key) {
            case Loaders.FORGE: return isStandard(mc);
            case Loaders.NEOFORGE: return gte(mc, "1.20.1");
            case Loaders.FABRIC: return drop > 130;
            case Loaders.LITELOADER: return !mc.isEmpty() && drop < 130;
            case Loaders.LEGACYFABRIC:
                // Collapse only when no version is available
                return !(lc.versions != null && lc.versions.isEmpty() && lc.error == null);
            case Loaders.FABRICAPI: return !sel.getOrDefault(Loaders.FABRIC, "").isEmpty();
            case Loaders.OPTIFABRIC:
                return !sel.getOrDefault(Loaders.FABRIC, "").isEmpty()
                        && !sel.getOrDefault(Loaders.OPTIFINE, "").isEmpty();
            default: return true;
        }
    }

    private String getSelectName() {
        if (selectVersion == null) return "";
        String name = selectVersion.id;
        String fabric = sel.getOrDefault(Loaders.FABRIC, "");
        String forge = sel.getOrDefault(Loaders.FORGE, "");
        String neoforge = sel.getOrDefault(Loaders.NEOFORGE, "");
        String lite = sel.getOrDefault(Loaders.LITELOADER, "");
        String optiFine = sel.getOrDefault(Loaders.OPTIFINE, "");
        if (!fabric.isEmpty()) name += "-Fabric " + fabric.split("\\+")[0];
        if (!forge.isEmpty()) name += "-Forge_" + forge;
        if (!neoforge.isEmpty()) name += "-NeoForge_" + neoforge.split("\\+")[0];
        if (!lite.isEmpty()) name += "-LiteLoader";
        if (!optiFine.isEmpty()) name += "-OptiFine_" + optiFine.replace(" ", "_");
        return name;
    }

    private void autoName() {
        if (nameEdited || selectVersion == null || selectNameField == null) {
            refreshRenameHint();
            return;
        }
        String composed = getSelectName();
        if (!composed.equals(selectNameField.getText())) setName(composed);
        else refreshRenameHint();
    }

    private void setName(String text) {
        settingName = true;
        try {
            selectNameField.setText(text);
        } finally {
            settingName = false;
        }
        nameEdited = false;
        refreshRenameHint();
        updateStartButton();
    }

    private void refreshRenameHint() {
        if (renameHint == null || selectVersion == null) return;
        String cur = selectNameField.getText() == null ? "" : selectNameField.getText();
        boolean show = nameEdited && !cur.isEmpty();
        renameHint.setText(show ? Lang.t("原名称：") + getSelectName() : "");
        renameHint.setVisible(show);
        restoreBtn.setVisible(show);
    }

    private static void collapse(Node n, boolean on) {
        if (n == null) return;
        n.setVisible(on);
        n.setManaged(on);
    }

    private void updateStartButton() {
        if (startButton == null) return;
        boolean valid = selectNameField != null
                && selectNameField.getText() != null && !selectNameField.getText().trim().isEmpty();
        startButton.setDisable(!valid);
        startButton.setOpacity(valid ? 1 : 0.55);
    }

    private void refreshHints() {
        if (hintBox == null) return;
        hintBox.getChildren().clear();
        String fabric = sel.getOrDefault(Loaders.FABRIC, "");
        String optiFine = sel.getOrDefault(Loaders.OPTIFINE, "");
        String optiFabric = sel.getOrDefault(Loaders.OPTIFABRIC, "");
        int drop = dropOf(selectVersion == null ? "" : selectVersion.id);
        if (!fabric.isEmpty() && !optiFine.isEmpty() && optiFabric.isEmpty()) {
            if (drop >= 140 && drop <= 150) {
                hintBox.getChildren().add(Ui.hint("装完需另装 OptiFabric Origins。", 1));
            } else {
                hintBox.getChildren().add(Ui.hint("必须安装 OptiFabric 才能正常使用 OptiFine！", 2));
            }
        }
        if (drop >= 160 && !optiFine.isEmpty()
                && (!sel.getOrDefault(Loaders.FORGE, "").isEmpty() || !fabric.isEmpty())) {
            hintBox.getChildren().add(Ui.hint("OptiFine 与一部分 Mod 的兼容性不佳，请谨慎安装。", 1));
        }
        boolean show = !hintBox.getChildren().isEmpty();
        hintBox.setVisible(show);
        hintBox.setManaged(show);
    }

    private int dropOf(String id) {
        if (id == null || id.isEmpty()) return 0;
        String s = id.toLowerCase(java.util.Locale.ROOT);
        try {
            if (s.startsWith("1.")) {
                String rest = s.substring(2);
                int dot = rest.indexOf('.');
                String minor = dot >= 0 ? rest.substring(0, dot) : rest;
                int m = parseLeadInt(minor);
                return m * 10;
            }
            String[] p = s.split("[^0-9.]");
            for (String seg : p) {
                if (!seg.isEmpty()) {
                    int major = parseLeadInt(seg);
                    if (major >= 26) return major * 10;
                    break;
                }
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    private static int parseLeadInt(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c >= '0' && c <= '9') sb.append(c); else break;
        }
        return sb.length() == 0 ? 0 : Integer.parseInt(sb.toString());
    }

    private boolean isStandard(String id) {
        if (id == null) return false;
        if (id.matches("1\\.\\d.*")) return true;
        if (id.matches("[2-9]\\d\\..*")) return dropOf(id) >= 260;
        return false;
    }

    private boolean gte(String id, String other) {
        return dropOf(id) >= dropOf(other);
    }

    private void minecraftSelected(Data.McVersion v) {
        if (inSelectPage) return;
        ensureSelectPage();
        selectVersion = v;
        selectIcon.getChildren().setAll(Ui.image(v.icon(), 30, 30, true));
        setName(v.id);
        javafx.application.Platform.runLater(() -> {
            selectNameField.deselect();
            if (selectNameField.getText() != null) selectNameField.positionCaret(selectNameField.getText().length());
        });
        renameHint.setVisible(false);
        restoreBtn.setVisible(false);
        sel.clear();
        for (LoaderCard lc : loaderCardList) {
            lc.versions = null;
            lc.error = "获取中……";
            lc.failed = false;
            lc.fetched = false;
        }
        refreshAll();
        enterSelectPage();
        // Fetch loader lists only when expanded to keep the heap low
    }

    private void enterSelectPage() {
        if (inSelectPage) return;
        inSelectPage = true;
        win.syncSubView();
        vanillaBox.setVisible(true);
        vanillaBox.setManaged(true);
        selectBox.setVisible(true);
        selectBox.setManaged(true);
        vanillaBox.setOpacity(1);
        vanillaBox.setTranslateX(0);
        selectBox.setOpacity(0);
        selectBox.setTranslateX(40);
        if (contentScroll != null) contentScroll.setVvalue(0);
        // Same beats as the desktop reference: old page fades out in 70ms and
        // slides away in 90ms, new page fades in from 100ms and settles in 160ms.
        Timeline t = new Timeline(
                new KeyFrame(Duration.millis(10),
                        new KeyValue(vanillaBox.opacityProperty(), 1),
                        new KeyValue(vanillaBox.translateXProperty(), 0),
                        new KeyValue(selectBox.opacityProperty(), 0),
                        new KeyValue(selectBox.translateXProperty(), 40)),
                new KeyFrame(Duration.millis(80),
                        new KeyValue(vanillaBox.opacityProperty(), 0, Interpolator.LINEAR)),
                new KeyFrame(Duration.millis(100),
                        new KeyValue(vanillaBox.translateXProperty(), -50, Ui.fluentOut(5)),
                        new KeyValue(selectBox.opacityProperty(), 0),
                        new KeyValue(selectBox.translateXProperty(), 40)),
                new KeyFrame(Duration.millis(170),
                        new KeyValue(selectBox.opacityProperty(), 1, Interpolator.LINEAR)),
                new KeyFrame(Duration.millis(260),
                        new KeyValue(selectBox.translateXProperty(), 0, Ui.fluentOut(5))));
        t.setOnFinished(e -> {
            vanillaBox.setVisible(false);
            vanillaBox.setManaged(false);
        });
        t.play();
        showStartButton(true);
    }

    void exitSelectPage() {
        if (!inSelectPage) return;
        inSelectPage = false;
        win.syncSubView();
        sel.clear();
        refreshAll();
        vanillaBox.setVisible(true);
        vanillaBox.setManaged(true);
        vanillaBox.setOpacity(0);
        vanillaBox.setTranslateX(-50);
        selectBox.setOpacity(1);
        selectBox.setTranslateX(0);
        if (contentScroll != null) contentScroll.setVvalue(0);
        Timeline t = new Timeline(
                new KeyFrame(Duration.millis(10),
                        new KeyValue(selectBox.opacityProperty(), 1),
                        new KeyValue(selectBox.translateXProperty(), 0),
                        new KeyValue(vanillaBox.opacityProperty(), 0),
                        new KeyValue(vanillaBox.translateXProperty(), -50)),
                new KeyFrame(Duration.millis(80),
                        new KeyValue(selectBox.opacityProperty(), 0, Interpolator.LINEAR)),
                new KeyFrame(Duration.millis(100),
                        new KeyValue(selectBox.translateXProperty(), 50, Ui.fluentOut(5)),
                        new KeyValue(vanillaBox.opacityProperty(), 0),
                        new KeyValue(vanillaBox.translateXProperty(), -50)),
                new KeyFrame(Duration.millis(170),
                        new KeyValue(vanillaBox.opacityProperty(), 1, Interpolator.LINEAR)),
                new KeyFrame(Duration.millis(260),
                        new KeyValue(vanillaBox.translateXProperty(), 0, Ui.fluentOut(5))));
        t.setOnFinished(e -> {
            selectBox.setVisible(false);
            selectBox.setManaged(false);
        });
        t.play();
        showStartButton(false);
    }

    private void startInstallFromSelect() {
        if (selectVersion == null || installing) return;
        String name = selectNameField.getText() == null ? "" : selectNameField.getText().trim();
        if (name.isEmpty()) {
            win.toast("实例名称不能为空", "", 2);
            return;
        }
        String nameError = Modpacks.instanceNameError(name);
        if (!nameError.isEmpty()) {
            win.toast("实例名称不可用", nameError, 2);
            return;
        }
        Inst inst = buildInst(name);
        Runnable begin = () -> {
            // guard against double click starting two install tasks
            if (installing) return;
            installing = true;
            Downloader.startInstall(win, inst, () -> installing = false);
            exitSelectPage();
        };
        int isolation = data.getInt("LaunchIsolation", 4);
        if (inst.hasLoader() && isolation == 0) {
            Dialogs.confirm(win, "版本隔离提示",
                    "没开隔离 多版本共用 mods 会崩～\n去 设置 → 启动 开一下",
                    begin);
            return;
        }
        begin.run();
    }

    private Inst buildInst(String name) {
        Inst inst = new Inst();
        inst.name = name;
        inst.vanillaId = selectVersion.id;
        inst.vanillaIcon = selectVersion.icon();
        inst.forge = sel.getOrDefault(Loaders.FORGE, "");
        inst.neoforge = sel.getOrDefault(Loaders.NEOFORGE, "");
        inst.fabric = sel.getOrDefault(Loaders.FABRIC, "");
        inst.legacyFabric = sel.getOrDefault(Loaders.LEGACYFABRIC, "");
        inst.liteLoader = sel.getOrDefault(Loaders.LITELOADER, "");
        inst.optiFine = sel.getOrDefault(Loaders.OPTIFINE, "");
        inst.fabricApi = sel.getOrDefault(Loaders.FABRICAPI, "");
        inst.optiFabric = sel.getOrDefault(Loaders.OPTIFABRIC, "");
        return inst;
    }

    private void downloadInstaller(LoaderCard lc, String version) {
        String url = Loaders.installerUrl(lc.loaderKey, version);
        if (url.isEmpty()) {
            win.toast("无法下载", Lang.tf("未找到 %s 的安装器地址", lc.title), 3);
            return;
        }
        String name = Loaders.installerName(lc.loaderKey, version);
        if (name.isEmpty()) name = lc.key.replaceAll("[^A-Za-z0-9._-]", "_") + "-" + version + ".jar";
        name = name.replaceAll("[\\\\/:*?\"<>|]", "_");
        if (name.isEmpty() || name.equals(".") || name.equals("..")) name = "installer.jar";
        java.nio.file.Path target = java.nio.file.Paths.get(data.gameDir, "TCL", "installers", name);
        String taskKey = target.toAbsolutePath().normalize().toString();
        if (!installerTasks.add(taskKey)) {
            win.toast("正在下载安装器", Lang.t(lc.title) + " · " + version, 0);
            return;
        }
        win.toast("正在下载安装器", Lang.t(lc.title) + " · " + version, 0);
        Thread t = new Thread(() -> {
            try {
                Downloader.downloadFileTo(null, url, target, lc.title + Lang.t(" 安装器"));
                javafx.application.Platform.runLater(() ->
                        win.toast("安装器已下载", Lang.t("已保存到 ") + target.getFileName(), 1));
            } catch (Exception e) {
                javafx.application.Platform.runLater(() ->
                        win.toast("下载失败", e.getMessage() == null ? "网络错误" : e.getMessage(), 3));
            } finally {
                installerTasks.remove(taskKey);
            }
        }, "TCL-Installer-" + lc.key);
        t.setDaemon(true);
        t.start();
    }

    private void showStartButton(boolean show) {
        if (startLayer == null || startButton == null) return;
        startLayer.setVisible(show);
        startButton.setVisible(show);
        startButton.setMouseTransparent(!show);
        if (!show) {
            Timeline out = new Timeline(new KeyFrame(Duration.millis(60),
                    new KeyValue(startButton.opacityProperty(), 0, Interpolator.LINEAR),
                    new KeyValue(startButton.scaleXProperty(), 0.9, Interpolator.LINEAR),
                    new KeyValue(startButton.scaleYProperty(), 0.9, Interpolator.LINEAR)));
            out.setOnFinished(e -> {
                if (!startLayer.isVisible()) startButton.setVisible(false);
            });
            out.play();
            return;
        }
        startButton.setOpacity(0);
        startButton.setScaleX(0.55);
        startButton.setScaleY(0.55);
        startButton.setTranslateY(26);
        Timeline t = new Timeline(
                new KeyFrame(Duration.millis(50),
                        new KeyValue(startButton.opacityProperty(), 0, Interpolator.LINEAR)),
                new KeyFrame(Duration.millis(130),
                        new KeyValue(startButton.opacityProperty(), 1, Interpolator.LINEAR)),
                new KeyFrame(Duration.millis(210),
                        new KeyValue(startButton.translateYProperty(), 0, Ui.fluentOut(5))),
                new KeyFrame(Duration.millis(330),
                        new KeyValue(startButton.scaleXProperty(), 1, Ui.EASE_OUT_BACK),
                        new KeyValue(startButton.scaleYProperty(), 1, Ui.EASE_OUT_BACK)));
        t.play();
    }

    private Node versionRow(Data.McVersion v, boolean pinned) {
        Node icon = Ui.image(v.icon(), 30, 30, true);
        String info = v.lore != null ? v.lore : v.time;
        Ui.ListItem row = new Ui.ListItem(icon, v.id, info, pinned ? 44 : 42);
        StackPane download = Ui.iconButton("download", 28, 15, "选择并配置安装", () -> minecraftSelected(v));
        download.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> e.consume());
        row.addAction(download);
        row.setOnMouseClicked(e -> minecraftSelected(v));
        return row;
    }

    private static final int RESOURCE_PAGE_SIZE = 40;
    private static final String[] RECOMMENDED_VERSIONS = {"26.4.1", "26.3", "26.2", "26.1",
            "1.21.11", "1.21.8", "1.21.5", "1.21.4", "1.21.1", "1.20.6", "1.20.4", "1.20.1",
            "1.19.4", "1.19.2", "1.18.2", "1.17.1", "1.16.5", "1.15.2", "1.14.4",
            "1.12.2", "1.10.2", "1.8.9", "1.7.10"};
    private static final String[][] MOD_TAGS = {
            {"全部", "", ""}, {"世界元素", "406", "worldgen"}, {"生物群系", "407", ""},
            {"维度", "410", ""}, {"矿物与资源", "408", ""}, {"天然结构", "409", ""},
            {"科技", "412", "technology"}, {"管道与物流", "415", ""}, {"自动化", "4843", ""},
            {"能源", "417", ""}, {"红石", "4558", ""}, {"食物与烹饪", "436", "food"},
            {"农业", "416", ""}, {"游戏机制", "", "game-mechanics"}, {"运输", "414", "transportation"},
            {"仓储", "420", ""}, {"魔法", "419", "magic"}, {"冒险", "422", "adventure"},
            {"装饰", "424", "decoration"}, {"生物", "411", "mobs"}, {"实用", "5191", "utility"},
            {"装备与工具", "434", "equipment"}, {"创造模式", "9026", ""}, {"性能优化", "6814", "optimization"},
            {"信息显示", "423", ""}, {"服务器", "435", "social"}, {"支持库", "421", "library"},
    };

    private Node resourceLoadingHost;

    private int resourcePage = 0;
    private javafx.animation.PauseTransition searchDebounce;

    // Filters stay in memory so returning from a download or detail view keeps the player's selection
    private static final class ResourceFilterState {
        String query = "";
        int source = -1;
        final List<String> versions = new ArrayList<>();
        final List<String> loaders = new ArrayList<>();
        final List<String> tags = new ArrayList<>();
        int page = 0;
    }

    private static final Map<String, ResourceFilterState> RESOURCE_FILTERS =
            new java.util.concurrent.ConcurrentHashMap<>();

    private void buildResources(VBox page, String category) {
        final String projectType = projectTypeOf(category);
        final int classId = classIdOf(category);
        final boolean isMod = category.equals("Mod");
        final ResourceFilterState saved = RESOURCE_FILTERS.computeIfAbsent(category,
                k -> new ResourceFilterState());
        resourcePage = Math.max(0, saved.page);

        TextField search = Ui.field(Lang.tf("搜索 %s", Lang.t(category)));
        search.setMaxWidth(Double.MAX_VALUE);
        search.setMinWidth(0);
        if (saved.query != null && !saved.query.isEmpty()) search.setText(saved.query);
        Label nameLabel = Ui.label("名称", 13, Theme.text);
        Label srcLabel = Ui.label("来源", 13, Theme.text);
        ComboBox<String> sourceCombo;
        if ("世界".equals(category)) {
            sourceCombo = Ui.combo(new String[]{"CurseForge"}, 0);
        } else {
            int sourceIndex = saved.source >= 0
                    ? Math.max(0, Math.min(2, saved.source))
                    : Math.max(0, Math.min(2, Data.get().getInt("ToolDownloadMod", 0)));
            sourceCombo = Ui.combo(new String[]{"全部", "CurseForge", "Modrinth"}, sourceIndex);
        }
        sourceCombo.setMaxWidth(Double.MAX_VALUE);

        Label verLabel = Ui.label("版本", 13, Theme.text);
        java.util.List<String> versionItems = new java.util.ArrayList<>();
        Data.Instance cur = data.instance();
        if (cur != null) {
            String vanilla = cur.version;
            for (String sfx : new String[]{"-forge", "-fabric", "-neoforge", "-quilt", "-optifine"}) {
                int i = vanilla.toLowerCase(java.util.Locale.ROOT).indexOf(sfx);
                if (i > 0) vanilla = vanilla.substring(0, i);
            }
            if (!vanilla.isEmpty()) versionItems.add(vanilla);
        }
        for (String v : RECOMMENDED_VERSIONS) {
            if (!versionItems.contains(v)) versionItems.add(v);
        }
        for (Data.McVersion mv : data.versionsOf("正式版")) {
            if (mv.id != null && !mv.id.isEmpty() && !versionItems.contains(mv.id)) versionItems.add(mv.id);
        }
        final Runnable[] trigger = new Runnable[1];
        Runnable notifyChange = () -> {
            if (trigger[0] != null) trigger[0].run();
        };
        Ui.MultiSelect versionSelect = new Ui.MultiSelect(versionItems.toArray(new String[0]), notifyChange);
        Ui.MultiSelect loaderSelect = new Ui.MultiSelect(
                new String[]{"Forge", "NeoForge", "Fabric", "LiteLoader", "Quilt"}, notifyChange);
        Label loaderLabel = Ui.label("加载器", 13, Theme.text);
        Label tagLabel = Ui.label("类型", 13, Theme.text);
        String[] tagOptions = tagNames(category);
        Ui.MultiSelect tagSelect = new Ui.MultiSelect(tagOptions, notifyChange);
        versionSelect.setSelected(saved.versions);
        loaderSelect.setSelected(saved.loaders);
        tagSelect.setSelected(saved.tags);
        for (Ui.MultiSelect select : new Ui.MultiSelect[]{versionSelect, loaderSelect, tagSelect}) {
            select.setPrefWidth(66);
            select.setMinWidth(60);
            select.setMaxWidth(66);
        }
        sourceCombo.setPrefWidth(116);
        sourceCombo.setMinWidth(96);
        sourceCombo.setMaxWidth(116);
        sourceCombo.getStyleClass().add("filter-center-combo");
        for (Label l : new Label[]{nameLabel, srcLabel, verLabel, loaderLabel, tagLabel}) {
            l.setMinWidth(Region.USE_PREF_SIZE);
        }
        HBox searchRow = new HBox(8, nameLabel, search, srcLabel, sourceCombo);
        searchRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(search, Priority.ALWAYS);
        FlowPane filters = new FlowPane(6, 9);
        filters.setAlignment(Pos.CENTER_LEFT);
        filters.setMaxWidth(Double.MAX_VALUE);
        filters.getChildren().add(filterGroup(verLabel, versionSelect));
        if (isMod) {
            filters.getChildren().add(filterGroup(loaderLabel, loaderSelect));
            if (tagOptions.length > 0) filters.getChildren().add(filterGroup(tagLabel, tagSelect));
        }
        VBox filterBox = new VBox(9, searchRow, filters);
        filterBox.setMaxWidth(Double.MAX_VALUE);

        final Label status = Ui.label("", 12, Theme.gray2);
        status.setVisible(false);
        status.setManaged(false);
        Ui.LoadCard firstLoad = new Ui.LoadCard(Lang.tf("正在加载 %s 列表", Lang.t(category)), "请求资源列表…");
        StackPane firstLoadBox = new StackPane(firstLoad);
        firstLoadBox.setPadding(new Insets(8, 0, 12, 0));
        firstLoadBox.setAlignment(Pos.CENTER_LEFT);
        resourceLoadingHost = firstLoadBox;
        page.getChildren().addAll(resourceLoadingHost, status);

        Ui.Card card = Ui.card(Lang.tf("%s 资源", Lang.t(category)));
        card.setSpacing(0);
        card.setContentPadding(new Insets(4, 12, 10, 12));
        final VBox rows = new VBox(0);
        card.add(rows);
        page.getChildren().add(card);

        HBox pager = new HBox(10);
        pager.setAlignment(Pos.CENTER);
        StackPane prev = Ui.iconButton("chevron-left", 28, 16, "上一页", null);
        Label pageLab = Ui.label("1", 15, Theme.accent);
        StackPane next = Ui.iconButton("chevron-right", 28, 16, "下一页", null);
        pager.getChildren().addAll(prev, pageLab, next);
        Ui.Card pageCard = Ui.card(null);
        pageCard.setContentPadding(new Insets(7, 12, 7, 12));
        pageCard.add(pager);
        pageCard.setMaxWidth(Region.USE_PREF_SIZE);
        HBox pagerRow = new HBox(pageCard);
        pagerRow.setAlignment(Pos.CENTER);
        page.getChildren().add(pagerRow);
        VBox.setMargin(pagerRow, new Insets(15, 0, 12, 0));

        final Runnable[] fetchRef = new Runnable[1];
        final boolean[] ready = {false};
        Runnable persistFilters = () -> {
            saved.query = search.getText() == null ? "" : search.getText();
            saved.source = sourceCombo.getSelectionModel().getSelectedIndex();
            saved.versions.clear();
            saved.versions.addAll(versionSelect.selected());
            saved.loaders.clear();
            saved.loaders.addAll(loaderSelect.selected());
            saved.tags.clear();
            saved.tags.addAll(tagSelect.selected());
            saved.page = resourcePage;
        };
        Runnable searchAction = () -> {
            if (searchDebounce != null) searchDebounce.stop();
            resourcePage = 0;
            persistFilters.run();
            if (fetchRef[0] != null) fetchRef[0].run();
        };
        trigger[0] = searchAction;
        sourceCombo.setOnAction(e -> {
            // Attach only one handler per ComboBox
            Data.get().set("ToolDownloadMod", sourceCombo.getSelectionModel().getSelectedIndex());
            searchAction.run();
        });
        search.setOnAction(e -> {
            if (searchDebounce != null) searchDebounce.stop();
            searchAction.run();
        });
        searchDebounce = new javafx.animation.PauseTransition(Duration.millis(650));
        searchDebounce.setOnFinished(e -> searchAction.run());
        search.textProperty().addListener((o, a, b) -> {
            if (!ready[0]) return;
            saved.query = b == null ? "" : b;
            saved.page = 0;
            resourcePage = 0;
            searchDebounce.stop();
            searchDebounce.playFromStart();
        });

        prev.setOnMouseClicked(e -> {
            if (resourcePage > 0) {
                resourcePage--;
                persistFilters.run();
                fetchRef[0].run();
            }
        });
        next.setOnMouseClicked(e -> {
            resourcePage++;
            persistFilters.run();
            fetchRef[0].run();
        });

        fetchRef[0] = () -> fetchResources(search.getText(), category, projectType, classId,
                sourceCombo, versionSelect, loaderSelect, tagSelect, status, rows, pageLab, prev, next, saved);
        var actions = Ui.buttonRow(10);
        StackPane searchBtn = Ui.button("搜索", Ui.BTN_HIGHLIGHT, searchAction);
        StackPane resetBtn = Ui.button("重置条件", Ui.BTN_NORMAL, () -> {
            ready[0] = false;
            search.setText("");
            ready[0] = true;
            versionSelect.clear();
            loaderSelect.clear();
            tagSelect.clear();
            saved.query = "";
            saved.versions.clear();
            saved.loaders.clear();
            saved.tags.clear();
            saved.page = 0;
            sourceCombo.getSelectionModel().select(0);
            searchAction.run();
        });
        searchBtn.setMinWidth(140);
        resetBtn.setMinWidth(140);
        actions.getChildren().addAll(searchBtn, resetBtn);
        if ("整合包".equals(category)) {
            actions.getChildren().add(
                    Ui.button("安装已有整合包", Ui.BTN_NORMAL, () -> PageInstance.importModpack(win)));
        }
        Ui.Card searchCard = Ui.card(Lang.tf("搜索 %s", Lang.t(category)));
        searchCard.setContentPadding(new Insets(2, 15, 12, 15));
        VBox searchBody = new VBox(10, filterBox, actions);
        searchBody.setMaxWidth(Double.MAX_VALUE);
        searchCard.add(searchBody);
        page.getChildren().add(0, searchCard);
        VBox.setMargin(searchCard, new Insets(0, 0, 12, 0));
        javafx.application.Platform.runLater(() -> {
            ready[0] = true;
            if (!"download".equals(win.currentKey) || !category.equals(data.downloadCategory)) return;
            fetchRef[0].run();
        });
        if (ZhEngine.chineseUi() && !ZhEngine.installed()) {
            javafx.application.Platform.runLater(() -> ZhEngineInstaller.promptIfMissing(win));
        }
    }

    private static HBox filterGroup(Label label, javafx.scene.Node control) {
        HBox group = new HBox(3, label, control);
        group.setAlignment(Pos.CENTER_LEFT);
        label.setMinWidth(Region.USE_PREF_SIZE);
        return group;
    }

    private String[] tagNames(String category) {
        if (!category.equals("Mod")) return new String[0];
        String[] names = new String[MOD_TAGS.length - 1];
        for (int i = 1; i < MOD_TAGS.length; i++) names[i - 1] = MOD_TAGS[i][0];
        return names;
    }

    private int classIdOf(String category) {
        return switch (category) {
            case "整合包" -> CurseForge.CLASS_MODPACK;
            case "数据包" -> CurseForge.CLASS_DATAPACK;
            case "资源包" -> CurseForge.CLASS_RESOURCEPACK;
            case "光影包" -> CurseForge.CLASS_SHADER;
            case "世界" -> CurseForge.CLASS_WORLD;
            default -> CurseForge.CLASS_MOD;
        };
    }

    // Only the latest request may update the UI
    private int resourceRequestGen;
    // Show cached results when switching categories to avoid refetching and blank cards
    private static final java.util.Map<String, java.util.List<Resource>> RESOURCE_CACHE =
            java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, java.util.List<Resource>> eldest) {
                    return size() > 24;
                }
            });
    // Run resource searches serially so stale requests exit and cannot exhaust the HTTP pool
    private static final java.util.concurrent.ExecutorService RESOURCE_EXECUTOR =
            Threads.idlePool(1, "TCL-Resource-Search");
    private static final java.util.concurrent.atomic.AtomicInteger RESOURCE_SEQ =
            new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.Semaphore RESOURCE_NET =
            new java.util.concurrent.Semaphore(2);
    private static volatile long CURSEFORGE_RETRY_AT;
    private static volatile Thread RESOURCE_ACTIVE;
    private volatile Thread pageWorker;

    // Version manifest failures show a dialog with retry and download source settings actions
    private void promptVersionErrorIfAny() {
        if (win.currentPageNode() != this) return;
        if (!"download".equals(win.currentKey) || !"原版游戏".equals(data.downloadCategory)) return;
        String error = data.consumeVersionLoadError();
        if (error.isEmpty()) return;
        boolean fallback = data.isFallbackVersions();
        boolean mirror = data.versionErrorFromMirror();
        String title;
        StringBuilder message = new StringBuilder();
        if (fallback) {
            title = Lang.t("版本清单获取失败");
            message.append(Lang.t("版本清单获取失败，显示离线数据。"));
        } else if (mirror) {
            title = Lang.t("镜像源异常");
            message.append(Lang.t("镜像源获取版本清单失败，已自动改用官方源。"));
        } else {
            title = Lang.t("版本清单获取失败");
            message.append(Lang.t("版本清单获取失败，仍在使用上次获取的版本列表。"));
        }
        message.append("\n").append(Lang.t("可点击「刷新」重试，或前往「设置 → 系统 → 下载 → 版本列表源」切换下载源。"));
        if (!error.isEmpty()) message.append("\n").append(Lang.t("错误信息：")).append(error);
        Dialogs.versionSourceError(win, title, message.toString(),
                () -> {
                    win.toast("正在刷新", "原版游戏", 0);
                    data.refreshVersions(true, () -> {
                        if (win.currentPageNode() != this) return;
                        if (!"download".equals(win.currentKey) || !"原版游戏".equals(data.downloadCategory)) return;
                        if (data.isFallbackVersions()) {
                            promptVersionErrorIfAny();
                        } else {
                            win.refreshRight(false);
                        }
                    });
                },
                () -> win.openSetup("system"));
    }

    @Override
    public void onHide() {
        resourceRequestGen++;
        if (searchDebounce != null) searchDebounce.stop();
        Thread w = pageWorker;
        if (w != null) w.interrupt();
    }

    private static final java.util.Map<String, Boolean> CF_HAS_MORE =
            java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, Boolean> eldest) {
                    return size() > 64;
                }
            });

    static void clearResourceCache(String category) {
        synchronized (RESOURCE_CACHE) {
            RESOURCE_CACHE.keySet().removeIf(k -> k.startsWith(category + "|"));
        }
        synchronized (CF_HAS_MORE) {
            CF_HAS_MORE.keySet().removeIf(k -> k.startsWith(category + "|"));
        }
    }

    static void clearAllResourceCache() {
        synchronized (RESOURCE_CACHE) {
            RESOURCE_CACHE.clear();
        }
    }

    private static java.util.List<Resource> cacheGet(String key) {
        java.util.List<Resource> list = RESOURCE_CACHE.get(key);
        return list == null ? null : new java.util.ArrayList<>(list);
    }

    private static void cachePut(String key, java.util.List<Resource> list) {
        if (list == null || list.isEmpty()) return;
        RESOURCE_CACHE.put(key, new java.util.ArrayList<>(list));
    }

    private static String cacheKey(String category, String query, String source, int page,
                                   String version, String loader, String tag) {
        return category + "|" + query + "|" + source + "|" + page + "|" + version + "|" + loader + "|" + tag;
    }

    private void fetchResources(String q, String category, String projectType, int classId,
                                ComboBox<String> sourceCombo, Ui.MultiSelect versionSelect,
                                Ui.MultiSelect loaderSelect, Ui.MultiSelect tagSelect,
                                Label status, VBox rows, Label pageLab, StackPane prev, StackPane next,
                                ResourceFilterState saved) {
        String sourceValue = sourceCombo.getValue();
        final String source = sourceValue == null || sourceValue.isBlank() ? "全部" : sourceValue;
        final String query = q == null ? "" : q.trim();
        final java.util.List<String> versions = filterVersions(versionSelect.selected());
        final java.util.List<String> loaderIds = filterLoaders(loaderSelect.selected());
        final java.util.List<String> selectedTags = tagSelect.selected();
        final java.util.List<String> mrCategories = new java.util.ArrayList<>();
        final java.util.List<Integer> cfCategoryList = new java.util.ArrayList<>();
        if (category.equals("Mod")) {
            for (String name : selectedTags) {
                for (int i = 1; i < MOD_TAGS.length; i++) {
                    if (!MOD_TAGS[i][0].equals(name)) continue;
                    if (!MOD_TAGS[i][2].isEmpty() && !mrCategories.contains(MOD_TAGS[i][2])) {
                        mrCategories.add(MOD_TAGS[i][2]);
                    }
                    if (!MOD_TAGS[i][1].isEmpty()) {
                        try {
                            int id = Integer.parseInt(MOD_TAGS[i][1]);
                            if (!cfCategoryList.contains(id)) cfCategoryList.add(id);
                        } catch (Exception ignored) {
                        }
                    }
                    break;
                }
            }
        }
        final java.util.Set<Integer> cfCategoryIds = new java.util.HashSet<>(cfCategoryList);
        final java.util.Set<Integer> cfLoaders = new java.util.HashSet<>();
        for (String l : loaderIds) {
            int type = switch (l) {
                case "forge" -> 1;
                case "liteloader" -> 3;
                case "fabric" -> 4;
                case "quilt" -> 5;
                case "neoforge" -> 6;
                default -> -1;
            };
            if (type > 0) cfLoaders.add(type);
        }
        int offset = resourcePage * RESOURCE_PAGE_SIZE;
        boolean wantMr = !source.equals("CurseForge");
        boolean wantCf = !source.equals("Modrinth")
                && (source.equals("CurseForge") || System.currentTimeMillis() >= CURSEFORGE_RETRY_AT);
        final String cacheId = cacheKey(category, query + "|" + projectType + "|" + classId,
                source, resourcePage, String.join(",", versions),
                String.join(",", loaderIds), String.join(",", selectedTags));
        final java.util.List<Resource> cached = cacheGet(cacheId);
        final boolean cacheHit = cached != null && !cached.isEmpty();
        final boolean cfServerFilter = versions.size() <= 1 && cfLoaders.size() <= 1
                && cfCategoryIds.size() <= 1;
        final boolean cfMulti = wantCf && !cfServerFilter;
        final java.util.concurrent.atomic.AtomicInteger cfRaw =
                new java.util.concurrent.atomic.AtomicInteger();
        final boolean slowWorld = "世界".equals(category) && CurseForge.apiKey().isEmpty();
        if (slowWorld && !cacheHit) status.setText(Lang.t("正在从 CurseForge 加载世界资源…"));
        if (!"download".equals(win.currentKey) || !category.equals(data.downloadCategory)) {
            return;
        }
        // List retry: clear category cache, lift the CurseForge cooldown and restart from page one.
        Runnable retryFetch = () -> {
            clearResourceCache(category);
            CURSEFORGE_RETRY_AT = 0L;
            resourcePage = 0;
            saved.page = 0;
            fetchResources(q, category, projectType, classId, sourceCombo, versionSelect,
                    loaderSelect, tagSelect, status, rows, pageLab, prev, next, saved);
        };
        if (resourceLoadingHost != null && resourceLoadingHost.getParent() instanceof javafx.scene.layout.Pane host) {
            host.getChildren().remove(resourceLoadingHost);
        }
        final int gen = ++resourceRequestGen;
        Ui.LoadCard searchLoad = new Ui.LoadCard(
                cacheHit ? Lang.t("正在恢复列表")
                        : (resourcePage == 0 ? Lang.t("正在搜索") : Lang.tf("正在加载第 %d 页", resourcePage + 1)),
                source.equals("全部") ? "Modrinth · CurseForge" : source);
        rows.getChildren().setAll(searchLoad);
        final javafx.animation.PauseTransition[] watch = new javafx.animation.PauseTransition[1];
        watch[0] = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(8));
        watch[0].setOnFinished(e -> {
            if (gen != resourceRequestGen) return;
            if (rows.getChildren().size() == 1 && rows.getChildren().get(0) == searchLoad) {
                status.setVisible(true);
                status.setManaged(true);
                status.setText(Lang.t("请求超时，请检查网络后重试。"));
                rows.getChildren().setAll(resourceError(Lang.t("暂时没有拿到资源列表"), retryFetch));
                prev.setDisable(resourcePage <= 0);
                next.setDisable(true);
            }
        });
        watch[0].play();
        javafx.application.Platform.runLater(() -> searchLoad.setStage(
                source.equals("全部") ? Lang.t("并发请求 Modrinth 与 CurseForge…")
                        : Lang.t("请求 ") + source + "…"));
        // Disable paging while a request is running
        prev.setDisable(true);
        next.setDisable(true);
        final int requestSeq = RESOURCE_SEQ.incrementAndGet();
        Thread previous = RESOURCE_ACTIVE;
        if (previous != null) previous.interrupt();
        RESOURCE_EXECUTOR.execute(() -> {
            if (requestSeq != RESOURCE_SEQ.get()) return;
            pageWorker = Thread.currentThread();
            RESOURCE_ACTIVE = pageWorker;
            try {
            final ZhEngine.Plan plan = ZhEngine.plan(query, projectType);
            final boolean needsEngine = plan == null && ZhEngine.chineseUi()
                    && !ZhEngine.installed() && ZhEngine.hasHan(query);
            // Without the Chinese engine, Chinese queries return nothing; show popular items and prompt to download it
            final String apiQuery = plan == null ? (needsEngine ? "" : query) : plan.englishQuery;
            List<Resource> list = java.util.Collections.synchronizedList(new ArrayList<>());
            if (cacheHit) list.addAll(cached);
            String[] err = new String[2];
            java.util.concurrent.CountDownLatch latch =
                    new java.util.concurrent.CountDownLatch(cacheHit ? 0 : (wantMr ? 1 : 0) + (wantCf ? 1 : 0));
            java.util.concurrent.CountDownLatch first =
                    new java.util.concurrent.CountDownLatch(cacheHit ? 0 : 1);
            java.util.concurrent.atomic.AtomicBoolean mrDone = new java.util.concurrent.atomic.AtomicBoolean(cacheHit);
            java.util.concurrent.atomic.AtomicBoolean cfDone = new java.util.concurrent.atomic.AtomicBoolean(cacheHit);

            if (!cacheHit && wantMr) {
                Http.pool().execute(() -> {
                    boolean permit = false;
                    try {
                        if (requestSeq != RESOURCE_SEQ.get()) return;
                        permit = RESOURCE_NET.tryAcquire(6, java.util.concurrent.TimeUnit.SECONDS);
                        if (!permit) {
                            err[0] = "请求超时";
                            return;
                        }
                        List<String> vFilter = versions.isEmpty() ? null : versions;
                        List<String> lFilter = loaderIds.isEmpty() ? null : loaderIds;
                        List<Resource> got = new ArrayList<>();
                        boolean canPin = plan != null && offset == 0
                                && lFilter == null && vFilter == null && mrCategories.isEmpty();
                        if (canPin) {
                            try {
                                java.util.LinkedHashSet<String> slugs = new java.util.LinkedHashSet<>();
                                for (ZhEngine.Project p : plan.direct) {
                                    if (p.slug != null && !p.slug.isEmpty()) slugs.add(p.slug);
                                }
                                if (!slugs.isEmpty()) {
                                    java.util.Map<String, java.util.Map<String, Object>> bySlug =
                                            new java.util.HashMap<>();
                                    for (Object o : Modrinth.projectsInfo(new ArrayList<>(slugs))) {
                                        java.util.Map<String, Object> m = Json.obj(o);
                                        bySlug.put(Json.str(m, "slug", ""), m);
                                    }
                                    for (ZhEngine.Project p : plan.direct) {
                                        java.util.Map<String, Object> m = bySlug.get(p.slug);
                                        if (m != null) got.add(mrProject(m, p));
                                    }
                                }
                            } catch (Exception e) {
                                data.log("读取推荐项目信息失败：" + Log.describe(e));
                            }
                        }
                        for (Object h : Modrinth.search(apiQuery, projectType, RESOURCE_PAGE_SIZE, vFilter, lFilter,
                                mrCategories, offset, apiQuery.isEmpty() ? "downloads" : "relevance")) {
                            got.add(mrResource(h, projectType));
                        }
                        list.addAll(got);
                    } catch (Exception e) {
                        err[0] = e.getMessage() == null ? "网络错误" : e.getMessage();
                    } finally {
                        if (permit) RESOURCE_NET.release();
                        mrDone.set(true);
                        first.countDown();
                        latch.countDown();
                    }
                });
            }
            if (!cacheHit && wantCf) {
                Http.pool().execute(() -> {
                    boolean permit = false;
                    try {
                        if (requestSeq != RESOURCE_SEQ.get()) return;
                        permit = RESOURCE_NET.tryAcquire(6, java.util.concurrent.TimeUnit.SECONDS);
                        if (!permit) {
                            err[1] = "请求超时";
                            return;
                        }
                        List<Resource> got = new ArrayList<>();
                        String gameVersion = versions.size() == 1 ? versions.get(0) : "";
                        int cfLoader = cfLoaders.size() == 1 ? cfLoaders.iterator().next() : -1;
                        int cfCategory = cfCategoryIds.size() == 1 ? cfCategoryIds.iterator().next() : 0;
                        int rawCount = 0;
                        for (CurseForge.Project p : CurseForge.search(apiQuery, classId, RESOURCE_PAGE_SIZE,
                                cfServerFilter ? cfCategory : 0, offset,
                                cfServerFilter ? gameVersion : "", cfServerFilter ? cfLoader : -1)) {
                            rawCount++;
                            if (!cfServerFilter && !CurseForge.matchesFilters(p, versions, cfLoaders, cfCategoryIds)) {
                                continue;
                            }
                            Resource r = new Resource();
                            r.name = p.name;
                            r.slug = p.slug;
                            r.icon = p.icon;
                            r.desc = p.summary;
                            r.projectType = projectType;
                            r.platform = "curseforge";
                            r.website = p.website;
                            r.cfId = p.id;
                            r.downloads = (int) Math.min(Integer.MAX_VALUE, p.downloads);
                            got.add(r);
                        }
                        cfRaw.set(rawCount);
                        list.addAll(got);
                    } catch (Exception e) {
                        err[1] = e.getMessage() == null ? "网络错误" : e.getMessage();
                        CURSEFORGE_RETRY_AT = System.currentTimeMillis() + 30_000L;
                    } finally {
                        if (permit) RESOURCE_NET.release();
                        cfDone.set(true);
                        first.countDown();
                        latch.countDown();
                    }
                });
            }
            try {
                // Give the second source a short merge window after the first returns
                // The Worlds category only has CurseForge and mirror cold starts take about 20 s, so allow a longer wait
                if (!first.await(slowWorld ? 24 : 8, java.util.concurrent.TimeUnit.SECONDS)) {
                    latch.await(4, java.util.concurrent.TimeUnit.SECONDS);
                } else if (list.isEmpty()) {
                    latch.await(6, java.util.concurrent.TimeUnit.SECONDS);
                } else {
                    latch.await(500, java.util.concurrent.TimeUnit.MILLISECONDS);
                }
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
            if (!cacheHit && wantMr && !mrDone.get()) err[0] = "请求超时";
            if (!cacheHit && wantCf && !cfDone.get()) err[1] = "请求超时";
            final String[] viewErrors = new String[]{null, null};
            final int[] renderedCount = {-1};
            final String[] renderedErrors = new String[]{null, null};
            Runnable render = () -> {
                String mrError = viewErrors[0];
                String cfError = viewErrors[1];
                int rawSize;
                synchronized (list) {
                    rawSize = list.size();
                }
                if (rawSize == renderedCount[0]
                        && java.util.Objects.equals(mrError, renderedErrors[0])
                        && java.util.Objects.equals(cfError, renderedErrors[1])) {
                    return;
                }
                renderedCount[0] = rawSize;
                renderedErrors[0] = mrError;
                renderedErrors[1] = cfError;
                List<Resource> merged;
                synchronized (list) {
                    merged = new ArrayList<>(list);
                }
                merged.sort((a, b) -> {
                    int sa = plan == null ? 0 : plan.score(a.slug, a.name);
                    int sb = plan == null ? 0 : plan.score(b.slug, b.name);
                    if (sa != sb) return Integer.compare(sb, sa);
                    return Long.compare(b.downloads, a.downloads);
                });
                List<Resource> unique = new ArrayList<>(merged.size());
                java.util.Set<String> seen = new java.util.HashSet<>();
                for (Resource r : merged) {
                    String key = r.platform + ":" + (r.platform.equals("curseforge")
                            ? String.valueOf(r.cfId) : (r.pid.isEmpty() ? r.slug : r.pid));
                    if (seen.add(key)) unique.add(r);
                }
                final List<Resource> fList = unique;
                if (ZhEngine.chineseUi() && ZhEngine.installed()) {
                    for (Resource r : fList) {
                        String zh = plan != null ? plan.displayName(r.slug, r.name)
                                : ZhEngine.zhName(r.slug, r.name);
                        if (!zh.isEmpty()) r.zhName = zh;
                    }
                }
                String fError = mrError != null ? mrError : cfError;
                boolean cfMore = cacheHit ? Boolean.TRUE.equals(CF_HAS_MORE.get(cacheId))
                        : cfRaw.get() >= RESOURCE_PAGE_SIZE;
                if (!cacheHit && cfMulti) CF_HAS_MORE.put(cacheId, cfMore);
                boolean hasMore = rawSize >= RESOURCE_PAGE_SIZE || cfMore;
                final List<Resource> fUnique = unique;
                if (!cacheHit) cachePut(cacheId, fUnique);
                javafx.application.Platform.runLater(() -> {
                    if (watch[0] != null) watch[0].stop();
                    if (gen != resourceRequestGen
                            || !"download".equals(win.currentKey)
                            || !category.equals(data.downloadCategory)) return;
                    if (fList.isEmpty()) {
                        // Fallback for fError lookups
                        status.setText(needsEngine ? Lang.t("中文搜索需要中文引擎")
                                : slowWorld && fError != null
                                ? Lang.t("CurseForge 公共镜像超时，可在设置 → 网络填写 API Key 后重试。")
                                : fError == null
                                ? Lang.t(resourcePage == 0 ? "该分类暂无资源" : "没有更多结果")
                                : Lang.tf("无法获取%s列表：", Lang.t(category)) + Lang.t(fError));
                        String empty = needsEngine ? Lang.t("请先下载中文引擎，或改用英文关键词。")
                                : slowWorld && fError != null ? Lang.t("公共镜像较慢，请重试或配置 API Key。")
                                : fError != null ? Lang.t(fError)
                                : plan != null ? Lang.t("中文引擎未找到匹配，试试英文名或换个说法。")
                                : Lang.t("换个关键词或放宽筛选试试。");
                        if (cfMore && fError == null && !needsEngine) {
                            status.setText(Lang.t("这一页没有符合筛选的结果，可以翻到下一页。"));
                            empty = Lang.t("这一页没有符合筛选的结果，可以翻到下一页。");
                        }
                        rows.getChildren().setAll(fError != null
                                ? resourceError(empty, retryFetch)
                                : Ui.label(empty, 12.5, Theme.gray2));
                        prev.setDisable(resourcePage <= 0);
                        next.setDisable(!hasMore);
                        pageLab.setText(String.valueOf(resourcePage + 1));
                        return;
                    }
                    status.setText(needsEngine
                            ? Lang.t("中文引擎未安装，已显示热门内容。")
                            : (query.isEmpty()
                            ? Lang.tf("%s · 按下载量", Lang.t(category))
                            : "「" + query + "」" + (plan == null ? "" : " · " + Lang.t("中文引擎")))
                            + Lang.tf(" · 第 %d 页（%d）", resourcePage + 1, fList.size()));
                    List<Node> rowNodes = new ArrayList<>(fList.size());
                    for (Resource r : fList) rowNodes.add(resourceRow(r));
                    rows.getChildren().setAll(rowNodes);
                    prev.setDisable(resourcePage <= 0);
                    next.setDisable(!hasMore);
                    pageLab.setText(String.valueOf(resourcePage + 1));
                });
            };
            viewErrors[0] = err[0];
            viewErrors[1] = err[1];
            render.run();
            if (latch.getCount() > 0) {
                try {
                    latch.await(8, java.util.concurrent.TimeUnit.SECONDS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                }
                if (!cacheHit && wantMr && !mrDone.get()) viewErrors[0] = "请求超时";
                if (!cacheHit && wantCf && !cfDone.get()) viewErrors[1] = "请求超时";
                render.run();
            }
            } finally {
                if (pageWorker == Thread.currentThread()) pageWorker = null;
                if (RESOURCE_ACTIVE == Thread.currentThread()) RESOURCE_ACTIVE = null;
            }
        });
    }

    private Resource mrProject(java.util.Map<String, Object> m, ZhEngine.Project p) {
        Resource r = new Resource();
        r.pid = Json.str(m, "id", "");
        r.slug = Json.str(m, "slug", p.slug);
        r.name = Json.str(m, "title", p.en);
        r.icon = Json.str(m, "icon_url", "");
        r.desc = Json.str(m, "description", "");
        r.downloads = (int) Json.num(m, "downloads", 0);
        r.projectType = Json.str(m, "project_type", p.type);
        r.platform = "modrinth";
        r.zhName = p.zh;
        for (Object c : Json.arr(m.get("categories"))) {
            String cat = String.valueOf(c).toLowerCase(java.util.Locale.ROOT);
            if ((cat.equals("fabric") || cat.equals("forge") || cat.equals("quilt") || cat.equals("neoforge"))
                    && !r.loaders.contains(cat)) {
                r.loaders.add(cat);
            }
        }
        return r;
    }

    private Resource mrResource(Object h, String projectType) {
        java.util.Map<String, Object> m = Json.obj(h);
        Resource r = new Resource();
        r.pid = Json.str(m, "project_id", "");
        r.name = Json.str(m, "title", Json.str(m, "slug", "?"));
        r.slug = Json.str(m, "slug", "");
        r.icon = Json.str(m, "icon_url", "");
        r.desc = Json.str(m, "short_description", Json.str(m, "description", ""));
        r.downloads = (int) Json.num(m, "downloads", 0);
        r.projectType = projectType;
        for (Object c : Json.arr(m.get("categories"))) {
            String cat = String.valueOf(c).toLowerCase(java.util.Locale.ROOT);
            if ((cat.equals("fabric") || cat.equals("forge") || cat.equals("quilt") || cat.equals("neoforge"))
                    && !r.loaders.contains(cat)) {
                r.loaders.add(cat);
            }
        }
        return r;
    }

    private static String displayName(Resource r) {
        if (!ZhEngine.installed() || r.zhName == null || r.zhName.isEmpty()) return r.name;
        return r.zhName;
    }

    private static java.util.List<String> filterVersions(java.util.List<String> raw) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String v : raw) {
            if (v == null) continue;
            String s = v.trim();
            if (!s.isEmpty() && (s.contains(".") || s.contains("w")) && !out.contains(s)) out.add(s);
        }
        return out;
    }

    private static java.util.List<String> filterLoaders(java.util.List<String> raw) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String v : raw) {
            if (v == null || v.isBlank()) continue;
            String s = v.toLowerCase(java.util.Locale.ROOT);
            if (!out.contains(s)) out.add(s);
        }
        return out;
    }

    private Node resourceRow(Resource r) {
        Node icon = iconNode(r, 30);
        String title = displayName(r);
        String sourceLabel = "curseforge".equals(r.platform) ? "CurseForge" : "Modrinth";
        String rawSub = r.desc.isEmpty() ? Lang.tf("下载量 %s", r.downloads) : r.desc;
        String prefix = title.equals(r.name) ? "" : r.name + " · ";
        Ui.ListItem row = new Ui.ListItem(icon, title, prefix + rawSub + " · " + sourceLabel, 46);
        row.setOnMouseClicked(e -> openDetail(r, r.platform));
        if (!"world".equals(r.projectType) && !r.desc.isEmpty()
                && DescTranslate.enabled() && DescTranslate.needs(r.desc)) {
            String id = "curseforge".equals(r.platform) ? String.valueOf(r.cfId)
                    : (r.pid.isEmpty() ? r.slug : r.pid);
            DescTranslate.translate(r.platform, id, translated -> {
                if (translated.isEmpty()) return;
                row.info.setText(prefix + translated + " · " + sourceLabel);
                row.info.setVisible(true);
                row.info.setManaged(true);
                Ui.rawTooltip(row, translated + "\n" + r.desc);
            });
        }
        return row;
    }

    private void openDetail(Resource r, String platform) {
        ResourceInfo info = new ResourceInfo();
        info.platform = platform;
        info.projectId = platform.equals("curseforge")
                ? String.valueOf(r.cfId)
                : (r.pid.isEmpty() ? r.slug : r.pid);
        info.slug = r.slug;
        info.name = displayName(r);
        info.desc = r.desc;
        info.icon = r.icon;
        info.website = r.website;
        info.downloads = r.downloads;
        info.projectType = r.projectType;
        info.resourceType = r.projectType;
        info.loaders.addAll(r.loaders);
        Data.Instance ins = data.instance();
        if (ins != null) {
            info.targetVersion = InstanceMeta.gameVersion(ins);
            String loaderKey = InstanceMeta.loader(ins).toLowerCase(java.util.Locale.ROOT);
            if (loaderKey.equals("forge") || loaderKey.equals("fabric")
                    || loaderKey.equals("quilt") || loaderKey.equals("neoforge")) {
                info.targetLoader = loaderKey;
            }
        }
        win.openResourceDetail(info);
    }

    private Node iconNode(Resource r, int size) {
        String url = r.icon == null ? "" : r.icon.trim();
        if (!url.startsWith("http")) {
            return Ui.image(url.isEmpty() ? "NoIcon.png" : url, size, size, true);
        }
        return RemoteImages.imageNode(url, size, 6);
    }

    private void buildFavorites(VBox page) {
        if (data.favorites.isEmpty()) {
            Ui.Card card = Ui.card("资源收藏夹");
            VBox box = new VBox(10);
            box.setAlignment(Pos.CENTER);
            box.setPadding(new Insets(46, 20, 46, 20));
            box.getChildren().addAll(
                    Theme.icon("heart", 38, Theme.gray4),
                    Ui.bold("收藏夹是空的", 18, Theme.text),
                    Ui.label("在资源详情页点击收藏，之后就能在这里快速找到。", 12.5, Theme.gray2));
            card.add(box);
            page.getChildren().add(card);
            return;
        }
        Ui.Card card = Ui.card(Lang.t("资源收藏夹 · ") + data.favorites.size());
        card.setSpacing(0);
        card.setContentPadding(new Insets(4, 12, 10, 12));
        for (Data.Favorite f : new ArrayList<>(data.favorites)) card.add(favoriteRow(f));
        page.getChildren().add(card);
    }

    private Node favoriteRow(Data.Favorite f) {
        Resource r = new Resource();
        r.name = f.name.isEmpty() ? f.slug : f.name;
        r.desc = (ResourceInfo.typeLabel(f.type) + (f.desc.isEmpty() ? "" : " · " + f.desc));
        r.icon = f.icon;
        r.slug = f.slug;
        r.projectType = f.type;
        r.website = f.website;
        Node icon = iconNode(r, 34);
        Ui.ListItem row = new Ui.ListItem(icon, r.name, r.desc, 48);
        StackPane detail = Ui.iconButton("info", 28, 14, "详情", () -> {
            ResourceInfo info = new ResourceInfo();
            info.platform = f.platform == null || f.platform.isEmpty()
                    ? (f.website != null && f.website.contains("curseforge") ? "curseforge" : "modrinth")
                    : f.platform;
            info.projectId = f.projectId == null || f.projectId.isEmpty() ? f.slug : f.projectId;
            info.slug = f.slug;
            info.name = f.name;
            info.desc = f.desc;
            info.icon = f.icon;
            info.website = f.website;
            info.projectType = f.type;
            info.resourceType = f.type;
            win.openResourceDetail(info);
        });
        detail.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> e.consume());
        StackPane open = Ui.iconButton("external-link", 28, 14, "打开网页", () -> {
            if (f.website != null && !f.website.isEmpty()) openUrl(f.website);
            else win.toast("没有网页地址", f.name, 2);
        });
        open.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> e.consume());
        StackPane remove = Ui.iconButton("trash-2", 28, 14, "取消收藏", () -> {
            data.favorites.remove(f);
            data.save();
            win.toast("已取消收藏", r.name, 1);
            win.refreshRight();
        });
        remove.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> e.consume());
        row.addAction(detail);
        row.addAction(open);
        row.addAction(remove);
        return row;
    }

    private void openUrl(String url) {
        if (url == null || url.isEmpty()) {
            win.toast("没有网页地址", "该资源未提供链接", 2);
            return;
        }
        try {
            Shell.openUrl(url);
        } catch (Exception e) {
            win.toast("无法打开网页", url, 2);
        }
    }

    private static class Resource {
        String name, desc, icon;
        String zhName = "";
        String pid = "";
        String slug = "";
        String website = "";
        String projectType = "mod";
        String platform = "modrinth";
        java.util.List<String> loaders = new ArrayList<>();
        long cfId;
        int downloads;

        Resource() {
        }

    }

    private String projectTypeOf(String category) {
        return switch (category) {
            case "整合包" -> "modpack";
            case "数据包" -> "datapack";
            case "资源包" -> "resourcepack";
            case "光影包" -> "shader";
            case "世界" -> "world";
            default -> "mod";
        };
    }
}
