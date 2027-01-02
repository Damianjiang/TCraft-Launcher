package tcraft;

import tcraft.api.LauncherEvents;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Map;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class PageInstanceSetup implements Page {

    private static final long PACK_JSON_MAX = 10L * 1024 * 1024;
    private static final long JIJ_EXPORT_ENTRY_MAX = 256L * 1024 * 1024;
    private static final long JIJ_EXPORT_TOTAL_MAX = 2L * 1024 * 1024 * 1024;

    private final MainWindow win;
    private final Data data = Data.get();
    volatile int rightBuildGen;

    private java.nio.file.Path instanceRoot() {
        Data.Instance ins = data.instance();
        if (ins == null) return java.nio.file.Paths.get(data.gameDir);
        return Isolation.run(ins);
    }

    private java.nio.file.Path baseRoot() {
        Data.Instance ins = data.instance();
        return ins == null ? java.nio.file.Paths.get(data.gameDir) : Isolation.base(ins);
    }

    public PageInstanceSetup(MainWindow win) {
        this.win = win;
    }

    @Override
    public double leftWidth() {
        return 210;
    }

    @Override
    public String sectionKey() {
        String sec = normSection(data.instanceSection);
        return "modsdisabled".equals(sec) ? "mods" : sec;
    }

    int buildGen() {
        return rightBuildGen;
    }

    void refreshPage() {
        win.refreshRight();
    }

    void updateFiles(List<Path> files, List<ResourceVersion> versions) {
        List<UpdateItem> items = new ArrayList<>();
        for (int i = 0; i < files.size() && i < versions.size(); i++) {
            if (files.get(i) != null && versions.get(i) != null) {
                items.add(new UpdateItem(files.get(i), versions.get(i)));
            }
        }
        applyAllUpdates(items);
    }

    private static boolean isSavesSection(String key) {
        return "savesinfo".equals(key) || "savesdatapack".equals(key);
    }

    @Override
    public boolean handleBack() {
        String sec = normSection(data.instanceSection);
        if ("savesdatapack".equals(sec)) {
            data.instanceSection = "savesinfo";
            win.reloadPage();
            return true;
        }
        if ("savesinfo".equals(sec)) {
            data.instanceSection = "saves";
            win.reloadPage();
            return true;
        }
        return false;
    }

    private static String normSection(String key) {
        if (key == null || key.isEmpty()) return "overview";
        return switch (key) {
            case "upgrade" -> "install";
            case "shaders" -> "shaderpacks";
            default -> key;
        };
    }

    @Override
    public Node left() {
        if (isSavesSection(normSection(data.instanceSection))) return savesLeft();
        VBox panel = new VBox(0);
        panel.setPadding(new Insets(14, 12, 10, 12));
        panel.setMaxWidth(Double.MAX_VALUE);
        panel.setMaxHeight(Double.MAX_VALUE);
        Data.Instance ins = data.instance();
        if (ins != null) {
            Label head = Ui.bold(ins.name, 14, Theme.text);
            head.setWrapText(true);
            head.setPadding(new Insets(2, 2, 8, 2));
            panel.getChildren().add(head);
        }
        VBox leftList = new VBox(0);
        leftList.getChildren().add(sectionLabel("游戏本体"));
        leftList.getChildren().addAll(
                nav("概览", "grid-2x2", "overview", false),
                nav("设置", "settings", "settings", false),
                nav("修改", "wrench", "install", true),
                nav("导出", "package", "export", true),
                nav("备份还原", "archive", "backups", false));
        leftList.getChildren().add(sectionLabel("游戏资源"));
        leftList.getChildren().addAll(
                nav("存档", "globe", "saves", true),
                nav("截图", "image", "screenshots", true),
                nav("模组", "puzzle", "mods", true),
                nav("资源包", "layers", "resourcepacks", true),
                nav("光影包", "sun", "shaderpacks", true),
                nav("投影原理图", "file-box", "schematics", true),
                nav("服务器", "server", "server", true));
        ScrollPane scroll = Ui.scroll(leftList);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        panel.getChildren().add(scroll);
        return panel;
    }

    private Node savesLeft() {
        VBox panel = new VBox(0);
        panel.setPadding(new Insets(14, 12, 10, 12));
        panel.setMaxWidth(Double.MAX_VALUE);
        panel.setMaxHeight(Double.MAX_VALUE);
        VBox leftList = new VBox(0);
        leftList.getChildren().addAll(
                nav("存档信息", "info", "savesinfo", false),
                nav("数据包", "archive", "savesdatapack", false));
        leftList.getChildren().add(sectionLabel("快捷操作"));
        leftList.getChildren().add(clickable("打开文件夹", "folder-open", () -> {
            Path dir = instanceRoot().resolve("saves");
            try {
                Files.createDirectories(dir);
            } catch (Exception ignored) {
            }
            Shell.openFolder(dir.toString());
        }));
        ScrollPane scroll = Ui.scroll(leftList);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        panel.getChildren().add(scroll);
        return panel;
    }

    private Label sectionLabel(String text) {
        Label lab = Ui.label(text, 12, Theme.text);
        lab.setOpacity(0.55);
        VBox.setMargin(lab, new Insets(10, 5, 4, 13));
        return lab;
    }

    private Node nav(String title, String icon, String key, boolean refresh) {
        Ui.ListItem item = new Ui.ListItem(Theme.icon(icon, 17, Theme.text), title, null, 34);
        item.setUserData(key);
        item.setSelected(key.equals(normSection(data.instanceSection)));
        item.setOnMouseClicked(e -> {
            if (key.equals(normSection(data.instanceSection))) return;
            boolean leftChanges = isSavesSection(key) != isSavesSection(data.instanceSection);
            data.instanceSection = key;
            if (leftChanges) win.reloadPage();
            else win.refreshRight(true);
        });
        if ("settings".equals(key)) {
            StackPane reset = Ui.iconButton("rotate-ccw", 22, 13, "初始化本页设置", this::resetSettings);
            reset.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, e -> e.consume());
            item.addAction(reset);
        }
        if (refresh) {
            StackPane reload = Ui.iconButton("refresh-cw", 22, 13, "刷新", () -> win.refreshRightWithLoading());
            reload.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, e -> e.consume());
            item.addAction(reload);
        }
        return item;
    }

    private Node clickable(String title, String icon, Runnable action) {
        Ui.ListItem item = new Ui.ListItem(Theme.icon(icon, 17, Theme.text), title, null, 34);
        item.setOnMouseClicked(e -> action.run());
        return item;
    }

    private void resetSettings() {
        Data.Instance ins = data.instance();
        if (ins != null) {
            ins.isolation = Isolation.FOLLOW;
            data.save();
        }
        data.setInstance("Ram", 4096);
        data.setInstance("RamType", 0);
        data.setInstance("RamInitial", 0);
        data.setInstance("JvmArgs", "");
        data.setInstance("GameArgs", "");
        data.setInstance("WindowTitle", "");
        data.setInstance("Info", "");
        data.setInstance("ServerEnter", "");
        data.setInstance("LoginRequire", 0);
        data.setInstance("Java", "");
        data.setInstance("Renderer", -1);
        data.setInstance("PreCommand", "");
        data.setInstance("PreCommandWait", true);
        data.setInstance("Console", false);
        data.setInstance("DisableModUpdate", false);
        data.setInstance("GC", -1);
        data.setInstance("ClasspathHead", "");
        data.setInstance("WindowType", -1);
        data.setInstance("WindowWidth", "854");
        data.setInstance("WindowHeight", "480");
        data.save();
        win.refreshRight();
        win.toast("已重置", "版本设置已恢复默认", 1);
    }

    @Override
    public Node right() {
        final int gen = ++rightBuildGen;
        String sec = normSection(data.instanceSection);
        boolean modable = data.instance() != null && hasModLoader(data.instance());
        if ("mods".equals(sec) && !modable) sec = "modsdisabled";
        data.instanceSection = "modsdisabled".equals(sec) ? "mods" : sec;
        switch (sec) {
            case "mods", "resourcepacks", "shaderpacks", "schematics" -> {
                return compPage(sec, gen);
            }
            case "savesdatapack" -> {
                return savesDatapackPage(gen);
            }
            case "backups" -> {
                return buildBackupsPage(gen);
            }
            default -> {
            }
        }
        ScrollPane scroll = Ui.scroll(new StackPane());
        VBox page = new VBox();
        page.setPadding(new Insets(22, 28, 30, 28));
        page.setFillWidth(true);
        page.setMaxWidth(Double.MAX_VALUE);
        scroll.setContent(page);
        switch (sec) {
            case "install" -> buildUpgrade(page, gen);
            case "diagnostics" -> buildDiagnostics(page);
            case "options" -> buildOptions(page);
            case "history" -> buildHistory(page);
            case "settings" -> buildSettings(page);
            case "modsdisabled" -> buildModDisabled(page);
            case "updates" -> buildUpdates(page);
            case "saves" -> buildSavesNew(page, gen);
            case "savesinfo" -> buildSaveInfoNew(page, gen);
            case "screenshots" -> buildScreenshotsNew(page, gen);
            case "server" -> buildServerNew(page);
            case "jarinjar" -> buildJarInJar(page);
            case "complist" -> buildCompManifest(page);
            case "export" -> buildExport(page);
            default -> buildOverviewNew(page);
        }
        return scroll;
    }

    private Node compPage(String sec, int gen) {
        String kind = switch (sec) {
            case "resourcepacks" -> "resourcepacks";
            case "shaderpacks" -> "shaderpacks";
            case "schematics" -> "schematics";
            default -> "mods";
        };
        Path root = instanceRoot().resolve(kind);
        PageCompManager mgr = new PageCompManager(win, this, gen, kind, root);
        Node node = mgr.node();
        Ui.dropFiles(node, mgr::acceptDrop);
        return node;
    }

    private Node savesDatapackPage(int gen) {
        Path save = saveDirOfCurrent();
        if (save == null) {
            VBox page = new VBox();
            page.setPadding(new Insets(25, 10, 25, 10));
            Ui.Card card = Ui.card(null);
            card.setMaxWidth(Region.USE_PREF_SIZE);
            card.setContentPadding(new Insets(0));
            Label text = Ui.label("请先在存档信息中选择一个存档。", 13, Theme.gray2);
            text.setWrapText(true);
            StackPane btn = Ui.button("查看存档列表", Ui.BTN_THEME, () -> {
                data.instanceSection = "saves";
                win.reloadPage();
            });
            VBox box = new VBox(14, text, btn);
            box.setPadding(new Insets(18, 20, 14, 20));
            box.setAlignment(Pos.CENTER);
            card.add(box);
            page.getChildren().add(card);
            return Ui.scroll(page);
        }
        PageCompManager mgr = new PageCompManager(win, this, gen, "datapacks", save.resolve("datapacks"));
        Node node = mgr.node();
        Ui.dropFiles(node, mgr::acceptDrop);
        return node;
    }

    private Path saveDirOfCurrent() {
        String cur = data.savesCurrent;
        if (cur == null || cur.isEmpty()) return null;
        try {
            Path p = Paths.get(cur).toAbsolutePath().normalize();
            Path saves = instanceRoot().resolve("saves").toAbsolutePath().normalize();
            if (!p.startsWith(saves) || !Files.isDirectory(p)) return null;
            return p;
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public void onHide() {
        rightBuildGen++;
    }

    private void header(VBox page, String title, String subtitle) {
        Ui.pageHeader(page, title, subtitle, 20);
    }

    private Ui.Card addCard(VBox page, String title) {
        Ui.Card card = Ui.card(title);
        card.setSpacing(2);
        VBox.setMargin(card, new Insets(0, 0, 16, 0));
        page.getChildren().add(card);
        return card;
    }

    private void buildUpgrade(VBox page, int gen) {
        Data.Instance ins = data.instance();
        if (ins == null) {
            page.getChildren().add(Ui.hint("当前没有选中的实例。", 1));
            return;
        }
        header(page, "修改", "一键升级游戏版本与加载器版本，保留模组、配置与存档。");
        String mc = InstanceMeta.gameVersion(ins);
        if (mc == null || mc.trim().isEmpty()) mc = ins.version == null ? "" : ins.version.trim();
        final String curMc = mc;
        final String loader = InstanceUpgrade.currentLoader(ins);
        final String loaderVer = InstanceUpgrade.currentLoaderVersion(ins, loader);
        final String curTitle = InstanceUpgrade.display(curMc, loader, loaderVer);
        final boolean isolated = Isolation.on(ins);
        final boolean busy = InstanceUpgrade.isRunning(ins);
        final boolean vanilla = Data.Instance.VANILLA.equals(loader);

        Ui.Card info = addCard(page, "实例信息");
        info.add(row("游戏版本", curMc.isEmpty() ? "未知版本" : curMc),
                row("加载器", vanilla ? "原版" : loader + (loaderVer.isEmpty() ? "" : " " + loaderVer)),
                row("版本隔离", Isolation.describe(ins)),
                row("游戏目录", instanceRoot().toString()));

        String prevVersion = InstanceUpgrade.prevVersion(ins);
        if (!prevVersion.isEmpty()) {
            Ui.Card record = addCard(page, "升级记录");
            String prevTitle = InstanceUpgrade.prevTitle(ins);
            Label line = Ui.label((prevTitle.isEmpty() ? prevVersion : prevTitle) + "  →  " + curTitle, 13.5, Theme.text);
            line.setWrapText(true);
            record.add(line);
            String backup = InstanceUpgrade.backupPath(ins);
            if (!backup.isEmpty()) {
                Label saved = Ui.label(Lang.t("已保存到 ") + backup, 12, Theme.gray2);
                saved.setWrapText(true);
                record.add(saved);
            }
            StackPane rollback = Ui.button("回退到旧版本", Ui.BTN_NORMAL, () -> {
                String target = prevTitle.isEmpty() ? prevVersion : prevTitle;
                Dialogs.confirm(win, "回退到旧版本",
                        Lang.tf("确定要回退到 %s 吗？当前版本目录会保留，新版本里的进度不会带回旧版本。", target),
                        () -> InstanceUpgrade.rollback(win, ins), true);
            });
            rollback.setMaxWidth(Region.USE_PREF_SIZE);
            record.add(rollback);
        }

        if (!InstanceUpgrade.supports(loader)) {
            page.getChildren().add(Ui.hint("当前加载器暂不支持一键升级，仅支持原版、Fabric、LegacyFabric、Forge、NeoForge、LiteLoader 与 OptiFine。", 2));
            return;
        }

        // Only releases newer than or equal to the current game version are offered as targets
        List<Data.McVersion> all = new ArrayList<>(data.versions);
        int curIndex = -1;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id.equals(curMc)) {
                curIndex = i;
                break;
            }
        }
        List<Data.McVersion> releases = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            if (curIndex >= 0 && i > curIndex) break;
            Data.McVersion v = all.get(i);
            if ("正式版".equals(v.group())) releases.add(v);
        }
        if (releases.isEmpty()) {
            Ui.Card wait = addCard(page, "升级到");
            Label waitLabel = Ui.label("正在获取 Minecraft 版本列表", 12.5, Theme.gray2);
            waitLabel.setWrapText(true);
            wait.add(waitLabel);
            data.refreshVersions(false, () -> javafx.application.Platform.runLater(() -> {
                if (gen != rightBuildGen) return;
                if (!"instanceSetup".equals(win.currentKey) || !"install".equals(normSection(data.instanceSection))) return;
                if (data.instance() != ins) return;
                if (data.versionsOf("正式版").isEmpty()) {
                    waitLabel.setText(Lang.t("获取版本列表失败：") + Lang.t("网络错误"));
                    return;
                }
                win.refreshRight(false);
            }));
            return;
        }

        Ui.Card target = addCard(page, "升级到");
        String[] mcIds = new String[releases.size()];
        for (int i = 0; i < mcIds.length; i++) mcIds[i] = releases.get(i).id;
        ComboBox<String> mcCombo = Ui.combo(mcIds, 0);
        mcCombo.setPrefWidth(200);
        mcCombo.setMaxWidth(240);
        mcCombo.setDisable(busy);
        final ComboBox<String> lvCombo = Ui.combo(new String[0], 0);
        lvCombo.setPrefWidth(200);
        lvCombo.setMaxWidth(240);
        Label lvStatus = Ui.label("", 12, Theme.gray2);
        lvStatus.setWrapText(true);
        final Runnable[] fetchLoaders = new Runnable[1];
        StackPane lvRetry = Ui.button("重试", Ui.BTN_NORMAL, () -> {
            if (fetchLoaders[0] != null) fetchLoaders[0].run();
        });
        lvRetry.setMinHeight(28);
        lvRetry.setMaxHeight(28);
        HBox lvStatusRow = new HBox(8, lvStatus, lvRetry);
        lvStatusRow.setAlignment(Pos.CENTER_LEFT);
        lvStatusRow.setVisible(false);
        lvStatusRow.setManaged(false);
        Label preview = Ui.bold("", 14.5, Theme.accentText());
        preview.setWrapText(true);
        Label note = Ui.label("", 12, Theme.gray2);
        note.setWrapText(true);

        VBox targetBox = new VBox(8);
        targetBox.getChildren().add(Ui.settingRow("游戏版本", mcCombo));
        targetBox.getChildren().add(Ui.settingRow("加载器", Ui.label(vanilla ? "原版" : loader, 13, Theme.text)));
        if (!vanilla) {
            targetBox.getChildren().add(Ui.settingRow("加载器版本", lvCombo));
            targetBox.getChildren().add(lvStatusRow);
        }
        targetBox.getChildren().addAll(preview, note);
        target.add(targetBox);

        Ui.Card options = addCard(page, "高级选项");
        Ui.Check backupBox = Ui.checkBox("升级前自动备份旧版本", false);
        backupBox.setSelected(isolated && data.getBool("UpgradeAutoBackup", true));
        backupBox.setDisable(!isolated || busy);
        backupBox.setOnAction(() -> data.set("UpgradeAutoBackup", backupBox.isSelected()));
        options.add(backupBox);
        if (!isolated) {
            Label isoNote = Ui.label("未开启版本隔离：Mod 与存档在公共目录，升级不会改动它们，旧版本目录会保留。", 12, Theme.gray2);
            isoNote.setWrapText(true);
            options.add(isoNote);
        }
        Label tip = Ui.label("旧版本目录会保留，升级后可随时回退。", 12, Theme.gray2);
        tip.setWrapText(true);
        options.add(tip);
        Label modTip = Ui.label("升级后旧 Mod 可能无法在新版本运行，可在 Mod 管理里检查更新。", 12, Theme.gray2);
        modTip.setWrapText(true);
        options.add(modTip);

        final int[] fetchSeq = {0};
        final boolean[] lvLoading = {false};
        final Runnable[] updateState = new Runnable[1];
        final Runnable[] startAction = new Runnable[1];
        FlowPane actions = Ui.buttonRow(10);
        StackPane startBtn = Ui.button("开始升级", Ui.BTN_HIGHLIGHT, () -> {
            if (startAction[0] != null) startAction[0].run();
        });
        actions.getChildren().add(startBtn);
        VBox.setMargin(actions, new Insets(0, 0, 14, 0));
        page.getChildren().add(actions);

        updateState[0] = () -> {
            if (gen != rightBuildGen) return;
            String selMc = mcCombo.getValue();
            String selLv = vanilla ? "" : lvCombo.getValue();
            boolean ready = selMc != null && !selMc.isEmpty()
                    && (vanilla || (selLv != null && !selLv.isEmpty() && !lvLoading[0]));
            boolean running = busy || InstanceUpgrade.isRunning(ins);
            mcCombo.setDisable(running);
            if (!vanilla) lvCombo.setDisable(running || lvLoading[0]);
            backupBox.setDisable(!isolated || running);
            if (!ready) {
                preview.setText("");
                note.setText(running ? Lang.t("进行中") : "");
                startBtn.setDisable(true);
                startBtn.setOpacity(0.55);
                return;
            }
            preview.setText(curTitle + "  →  " + InstanceUpgrade.display(selMc, loader, selLv));
            boolean same = selMc.equals(curMc) && (vanilla || selLv.equals(loaderVer));
            boolean allow = !same && !running;
            startBtn.setDisable(!allow);
            startBtn.setOpacity(allow ? 1 : 0.55);
            note.setText(running ? Lang.t("进行中") : same ? Lang.t("已是最新版本") : "");
        };

        fetchLoaders[0] = () -> {
            if (gen != rightBuildGen) return;
            if (vanilla) {
                updateState[0].run();
                return;
            }
            String selMc = mcCombo.getValue();
            if (selMc == null || selMc.isEmpty()) return;
            final int my = ++fetchSeq[0];
            lvLoading[0] = true;
            lvCombo.getItems().clear();
            lvStatus.setText(Lang.tf("正在获取 %s 版本列表", loader));
            lvStatusRow.setVisible(true);
            lvStatusRow.setManaged(true);
            lvRetry.setVisible(false);
            lvRetry.setManaged(false);
            updateState[0].run();
            Threads.start("TCL-Upgrade-Loaders", () -> {
                List<String> got = null;
                String err = "";
                try {
                    got = new ArrayList<>(Loaders.versions(loader, selMc));
                } catch (Exception ex) {
                    err = ex.getMessage() == null ? Lang.t("网络错误") : ex.getMessage();
                }
                final List<String> list = got;
                final String fail = err;
                javafx.application.Platform.runLater(() -> {
                    if (my != fetchSeq[0] || gen != rightBuildGen) return;
                    lvLoading[0] = false;
                    if (list == null) {
                        lvStatus.setText(Lang.t("获取版本列表失败：") + fail);
                        lvStatusRow.setVisible(true);
                        lvStatusRow.setManaged(true);
                        lvRetry.setVisible(true);
                        lvRetry.setManaged(true);
                        updateState[0].run();
                        return;
                    }
                    lvStatusRow.setVisible(false);
                    lvStatusRow.setManaged(false);
                    lvCombo.getItems().setAll(list);
                    if (!list.isEmpty()) lvCombo.getSelectionModel().select(0);
                    updateState[0].run();
                });
            });
        };

        startAction[0] = () -> {
            if (gen != rightBuildGen) return;
            String selMc = mcCombo.getValue();
            String selLv = vanilla ? "" : lvCombo.getValue();
            if (selMc == null || selMc.isEmpty() || lvLoading[0]) return;
            if (!vanilla && (selLv == null || selLv.isEmpty())) return;
            String group = "正式版";
            for (Data.McVersion v : releases) {
                if (v.id.equals(selMc)) {
                    group = v.group();
                    break;
                }
            }
            boolean doBackup = isolated && backupBox.isSelected();
            StringBuilder msg = new StringBuilder();
            msg.append(Lang.t("当前版本")).append("：").append(curTitle).append("\n");
            msg.append(Lang.t("目标：")).append(InstanceUpgrade.display(selMc, loader, selLv)).append("\n\n");
            msg.append(Lang.t("会迁移 Mod、配置、存档、资源包、光影与服务器列表，旧版本目录会保留。")).append("\n");
            if (doBackup) msg.append(Lang.t("升级前会自动备份旧版本到 TCL/Backups。")).append("\n");
            msg.append(Lang.t("升级后旧 Mod 可能无法在新版本运行，可在 Mod 管理里检查更新。")).append("\n\n");
            msg.append(Lang.t("确定要继续吗？"));
            final String fMc = selMc;
            final String fGroup = group;
            final String fLv = selLv;
            final boolean fBackup = doBackup;
            Dialogs.confirm(win, "开始升级", msg.toString(), () ->
                    InstanceUpgrade.start(win, ins, fMc, fGroup, loader, fLv, fBackup), false);
        };

        mcCombo.setOnAction(e -> fetchLoaders[0].run());
        if (!vanilla) lvCombo.setOnAction(e -> updateState[0].run());
        updateState[0].run();
        if (!vanilla) fetchLoaders[0].run();
    }

    private Node row(String k, String v) {
        HBox row = new HBox(12);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMaxWidth(Double.MAX_VALUE);
        row.setMinHeight(34);
        Label key = Ui.label(k, 12.5, Theme.gray2);
        key.setMinWidth(110);
        Label value = Ui.label(v == null ? "" : v, 12.5, Theme.text);
        value.setWrapText(true);
        row.getChildren().addAll(key, value);
        return row;
    }

    private static final int DIAG_MAX_LINES = 4000;
    private static final long DIAG_MAX_BYTES = 8L * 1024 * 1024;
    private final java.util.List<String> diagSourceNames = new ArrayList<>();
    private final java.util.List<Path> diagSourcePaths = new ArrayList<>();
    private final java.util.List<String[]> diagAll = new ArrayList<>();
    private final java.util.List<String[]> diagDisplay = new ArrayList<>();
    private ComboBox<String> diagSourceCombo;
    private Label diagStatus;
    private Label diagPath;
    private javafx.scene.control.ListView<String[]> diagList;
    private Ui.Check diagChkError;
    private Ui.Check diagChkWarn;
    private Ui.Check diagChkInfo;
    private Ui.Check diagChkDebug;
    private TextField diagSearch;
    private int diagLoadGen;

    private void buildDiagnostics(VBox page) {
        header(page, "诊断", "查看游戏日志、崩溃报告与启动器日志，定位启动失败的原因。");
        diagAll.clear();
        diagDisplay.clear();
        diagSourceNames.clear();
        diagSourcePaths.clear();
        Path latest = instanceRoot().resolve("logs").resolve("latest.log");
        if (Files.isRegularFile(latest)) diagAddSource("游戏最新日志（latest.log）", latest);
        Path crashDir = instanceRoot().resolve("crash-reports");
        if (Files.isDirectory(crashDir)) {
            try (java.util.stream.Stream<Path> st = Files.list(crashDir)) {
                st.filter(Files::isRegularFile)
                        .sorted(java.util.Comparator.comparingLong((Path p) -> p.toFile().lastModified()).reversed())
                        .limit(12)
                        .forEach(p -> diagAddSource(Lang.tf("崩溃报告 · %s", p.getFileName()), p));
            } catch (Exception e) {
                data.log("读取崩溃报告列表失败：" + Log.describe(e));
            }
        }
        Path launcherLog = Resources.logDir().resolve("launcher.log");
        if (Files.isRegularFile(launcherLog)) diagAddSource("启动器运行日志（当前）", launcherLog);
        Path errorLog = Resources.errorLogFile();
        if (Files.isRegularFile(errorLog)) diagAddSource("启动器错误日志（当前）", errorLog);

        FlowPane controls = new FlowPane(10, 8);
        controls.setAlignment(Pos.CENTER_LEFT);
        diagSourceCombo = Ui.combo(diagSourceNames.toArray(new String[0]), 0);
        diagSourceCombo.setPrefWidth(300);
        diagSourceCombo.setOnAction(e -> diagLoadCurrent(page));
        controls.getChildren().add(diagSourceCombo);
        controls.getChildren().add(Ui.button("刷新", Ui.BTN_NORMAL, () -> {
            win.refreshRight();
            win.toast("日志已刷新。", "", 1);
        }));
        diagChkError = Ui.checkBox("错误", true);
        diagChkWarn = Ui.checkBox("警告", true);
        diagChkInfo = Ui.checkBox("信息", true);
        diagChkDebug = Ui.checkBox("调试", true);
        for (Ui.Check c : new Ui.Check[]{diagChkError, diagChkWarn, diagChkInfo, diagChkDebug}) {
            c.setOnAction(() -> diagApplyFilter());
            controls.getChildren().add(c);
        }
        page.getChildren().add(controls);
        VBox.setMargin(controls, new Insets(0, 0, 10, 0));

        HBox searchRow = new HBox(10);
        searchRow.setAlignment(Pos.CENTER_LEFT);
        diagSearch = Ui.field("搜索日志关键字");
        javafx.animation.PauseTransition diagSearchDebounce =
                new javafx.animation.PauseTransition(javafx.util.Duration.millis(200));
        diagSearchDebounce.setOnFinished(e -> diagApplyFilter());
        diagSearch.textProperty().addListener((o, a, b) -> diagSearchDebounce.playFromStart());
        HBox.setHgrow(diagSearch, Priority.ALWAYS);
        searchRow.getChildren().addAll(diagSearch,
                Ui.button("复制", Ui.BTN_NORMAL, this::diagCopy),
                Ui.button("导出", Ui.BTN_NORMAL, this::diagExport),
                Ui.button("崩溃分析", Ui.BTN_NORMAL, this::diagAnalyze));
        page.getChildren().add(searchRow);
        VBox.setMargin(searchRow, new Insets(0, 0, 10, 0));

        diagList = new javafx.scene.control.ListView<>();
        diagList.setFixedCellSize(17);
        diagList.setPrefHeight(360);
        diagList.setStyle("-fx-background-color: transparent; -fx-font-family: 'Consolas'; -fx-font-size: 12;");
        diagList.setCellFactory(v -> new javafx.scene.control.ListCell<>() {
            private final Label lab = new Label();

            {
                lab.setWrapText(false);
                lab.setMaxWidth(Double.MAX_VALUE);
                setContentDisplay(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY);
            }

            @Override
            protected void updateItem(String[] item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                lab.setText(item[0]);
                int level = Integer.parseInt(item[1]);
                lab.setTextFill(switch (level) {
                    case 0 -> Color.web("#c62828");
                    case 1 -> Color.web("#b26a00");
                    case 3 -> Color.web("#8c8c8c");
                    default -> Color.web("#3a3a3a");
                });
                setGraphic(lab);
            }
        });
        Ui.Card listCard = addCard(page, "日志内容");
        listCard.setContentPadding(new Insets(4, 8, 8, 8));
        listCard.add(diagList);

        diagStatus = Ui.label("没有可用的日志来源。", 12, Theme.gray2);
        diagPath = Ui.label("", 11.5, Theme.gray3);
        page.getChildren().addAll(diagStatus, diagPath);
        diagLoadCurrent(page);
    }

    private void diagAddSource(String name, Path path) {
        diagSourceNames.add(name);
        diagSourcePaths.add(path);
    }

    private void diagLoadCurrent(VBox page) {
        diagAll.clear();
        diagDisplay.clear();
        int index = diagSourceCombo == null ? -1 : diagSourceCombo.getSelectionModel().getSelectedIndex();
        if (index < 0 || index >= diagSourcePaths.size()) {
            diagStatus.setText(Lang.t("没有可用的日志来源。"));
            diagPath.setText("");
            diagApplyFilter();
            return;
        }
        Path target = diagSourcePaths.get(index);
        diagPath.setText(target.toString());
        diagStatus.setText(Lang.t("正在读取…"));
        // Generation guard keeps stale results from overwriting
        final int gen = ++diagLoadGen;
        Thread t = new Thread(() -> {
            java.util.List<String[]> result = new ArrayList<>();
            String failed = null;
            try {
                if (Files.isRegularFile(target)) {
                    try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(target.toFile(), "r")) {
                        long length = Files.size(target);
                        if (length > DIAG_MAX_BYTES) raf.seek(length - DIAG_MAX_BYTES);
                        java.util.List<String> raw = new ArrayList<>();
                        String line;
                        try (java.io.BufferedReader reader = new java.io.BufferedReader(
                                new java.io.InputStreamReader(new java.io.FileInputStream(raf.getFD()), StandardCharsets.UTF_8))) {
                            while ((line = reader.readLine()) != null) {
                                raw.add(line);
                                if (raw.size() > DIAG_MAX_LINES * 2) raw.subList(0, raw.size() - DIAG_MAX_LINES).clear();
                            }
                        }
                        int start = Math.max(0, raw.size() - DIAG_MAX_LINES);
                        for (int i = start; i < raw.size(); i++) {
                            result.add(new String[]{raw.get(i), String.valueOf(diagLevel(raw.get(i)))});
                        }
                    }
                }
            } catch (Exception e) {
                failed = e.getMessage();
            }
            java.util.List<String[]> fResult = result;
            String fFailed = failed;
            javafx.application.Platform.runLater(() -> {
                if (gen != diagLoadGen) return;
                diagAll.clear();
                for (String[] l : fResult) diagAll.add(l);
                if (fFailed != null) diagStatus.setText(Lang.t("读取失败：") + fFailed);
                diagApplyFilter();
                if (fFailed == null && diagList != null) diagList.scrollTo(diagDisplay.size() - 1);
            });
        }, "TCL-DiagRead");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.start();
    }

    private static int diagLevel(String line) {
        if (line.contains("/FATAL]") || line.contains("/ERROR]") || line.contains("[ERROR]")
                || line.startsWith("Caused by:")) return 0;
        if (line.contains("/WARN]") || line.contains("[WARN]")) return 1;
        if (line.contains("/DEBUG]") || line.contains("/TRACE]")) return 3;
        return 2;
    }

    private void diagApplyFilter() {
        if (diagList == null) return;
        diagDisplay.clear();
        String keyword = diagSearch == null || diagSearch.getText() == null ? "" : diagSearch.getText().trim().toLowerCase(java.util.Locale.ROOT);
        for (String[] item : diagAll) {
            int level = Integer.parseInt(item[1]);
            if (level == 0 && !diagChkError.isSelected()) continue;
            if (level == 1 && !diagChkWarn.isSelected()) continue;
            if (level == 2 && !diagChkInfo.isSelected()) continue;
            if (level == 3 && !diagChkDebug.isSelected()) continue;
            if (!keyword.isEmpty() && !item[0].toLowerCase(java.util.Locale.ROOT).contains(keyword)) continue;
            diagDisplay.add(item);
        }
        diagList.getItems().setAll(diagDisplay);
        boolean empty = diagDisplay.isEmpty();
        diagStatus.setText(diagAll.isEmpty() ? Lang.t("这个来源还没有内容。")
                : (empty ? Lang.t("没有匹配当前筛选的日志。")
                : Lang.tf("共 %d 行，显示 %d 行", diagAll.size(), diagDisplay.size())));
    }

    private void diagCopy() {
        if (diagDisplay.isEmpty()) {
            win.toast("没有可复制的日志。", "", 3);
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (String[] item : diagDisplay) sb.append(Redact.apply(item[0])).append(System.lineSeparator());
        javafx.scene.input.ClipboardContent c = new javafx.scene.input.ClipboardContent();
        c.putString(sb.toString());
        javafx.scene.input.Clipboard.getSystemClipboard().setContent(c);
        win.toast(Lang.tf("已复制 %d 行日志。", diagDisplay.size()), "", 1);
    }

    private void diagExport() {
        if (diagAll.isEmpty()) {
            win.toast("没有可导出的日志。", "", 3);
            return;
        }
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        chooser.setTitle(Lang.t("导出日志"));
        String stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        chooser.setInitialFileName("diagnostics-" + stamp + ".log");
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter(Lang.t("日志文件"), "*.log"));
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter(Lang.t("文本文件"), "*.txt"));
        java.io.File file = chooser.showSaveDialog(win.stage);
        if (file == null) return;
        try {
            StringBuilder sb = new StringBuilder();
            for (String[] item : diagAll) sb.append(Redact.apply(diagDesensitize(item[0]))).append(System.lineSeparator());
            Files.writeString(file.toPath(), sb.toString(), StandardCharsets.UTF_8);
            win.toast("日志已导出（已脱敏）。", "", 1);
            openFolder(file.getParent().toString());
        } catch (Exception e) {
            win.toast(Lang.t("导出失败：") + e.getMessage(), "", 3);
        }
    }

    private String diagDesensitize(String line) {
        try {
            String root = instanceRoot().toString();
            line = line.replace(root, "<GAME>").replace(root + "\\", "<GAME>\\");
            line = line.replace(System.getProperty("user.home"), "<HOME>");
            line = line.replaceAll("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}", "<UUID>");
        } catch (Exception ignored) {
        }
        return line;
    }

    private void diagAnalyze() {
        if (diagAll.isEmpty()) {
            win.toast("请先加载一份日志。", "", 3);
            return;
        }
        java.util.List<String> lines = new java.util.ArrayList<>();
        for (String[] item : diagAll) lines.add(item[0]);
        showCrashReport(CrashAnalyzer.analyze(lines));
    }

    static void showCrashReport(MainWindow win, CrashAnalyzer.Result result) {
        String text = CrashAnalyzer.describe(result);
        boolean bad = result != null && result.found();
        VBox card = Dialogs.msgCard("崩溃分析");
        Label body = Ui.label(text, 13, bad ? Theme.redDark : Theme.text);
        body.setWrapText(true);
        VBox.setMargin(body, new Insets(13, 0, 17, 0));
        card.getChildren().add(body);
        var actions = Ui.buttonRow(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getChildren().add(Ui.button("关闭", Ui.BTN_NORMAL, win::closeModal));
        card.getChildren().add(actions);
        win.showModal(card);
    }

    private void showCrashReport(CrashAnalyzer.Result result) {
        String text = CrashAnalyzer.describe(result);
        boolean bad = result != null && result.found();
        VBox card = Dialogs.msgCard("崩溃分析");
        Label body = Ui.label(text, 13, bad ? Theme.redDark : Theme.text);
        body.setWrapText(true);
        VBox.setMargin(body, new Insets(13, 0, 17, 0));
        VBox uploadHost = new VBox(8);
        uploadHost.setVisible(false);
        uploadHost.setManaged(false);
        var actions = Ui.buttonRow(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getChildren().addAll(
                LogShare.uploadButton(win, this::diagUploadText,
                        () -> "TCraft-诊断日志-" + java.time.LocalDateTime.now()
                                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".log",
                        uploadHost),
                Ui.button("关闭", Ui.BTN_NORMAL, win::closeModal));
        card.getChildren().addAll(body, actions, uploadHost);
        win.showModal(card);
    }

    private String diagUploadText() {
        StringBuilder sb = new StringBuilder();
        for (String[] item : diagAll) {
            sb.append(Redact.apply(diagDesensitize(item[0]))).append('\n');
        }
        return sb.toString();
    }

    private static final String[] OPT_GROUPS = {"画面", "声音", "操作", "聊天与语言"};

    private static final Object[][] OPT_DEFS = {
            {"renderDistance", "渲染距离", "画面", 1, 2, 32, false, null},
            {"simulationDistance", "模拟距离", "画面", 1, 5, 32, false, null},
            {"graphics", "画质", "画面", 2, 0, 0, false, new String[]{"fast", "fancy", "fabulous"}},
            {"guiScale", "界面缩放（0 = 自动）", "画面", 1, 0, 4, false, null},
            {"maxFps", "最大帧率", "画面", 1, 10, 260, false, null},
            {"fov", "视野", "画面", 1, 30, 110, false, null},
            {"gamma", "亮度", "画面", 1, 0, 100, true, null},
            {"particles", "粒子效果", "画面", 2, 0, 0, false, new String[]{"all", "decreased", "minimal"}},
            {"soundCategory_master", "主音量", "声音", 1, 0, 100, true, null},
            {"soundCategory_music", "音乐", "声音", 1, 0, 100, true, null},
            {"soundCategory_blocks", "方块", "声音", 1, 0, 100, true, null},
            {"soundCategory_hostile", "敌对生物", "声音", 1, 0, 100, true, null},
            {"soundCategory_players", "玩家", "声音", 1, 0, 100, true, null},
            {"mouseSensitivity", "鼠标灵敏度", "操作", 1, 0, 200, true, null},
            {"invertYMouse", "反转鼠标 Y 轴", "操作", 0, 0, 0, false, null},
            {"autoJump", "自动跳跃", "操作", 0, 0, 0, false, null},
            {"toggleCrouch", "切换潜行", "操作", 0, 0, 0, false, null},
            {"toggleSprint", "切换疾跑", "操作", 0, 0, 0, false, null},
            {"chatVisibility", "聊天可见性", "聊天与语言", 2, 0, 0, false,
                    new String[]{"full", "system", "commands", "hidden"}},
            {"chatOpacity", "聊天不透明度", "聊天与语言", 1, 0, 100, true, null},
            {"chatScale", "聊天缩放", "聊天与语言", 1, 0, 100, true, null},
            {"lang", "游戏语言", "聊天与语言", 2, 0, 0, false,
                    new String[]{"zh_cn", "zh_tw", "en_us", "ja_jp", "ko_kr", "ru_ru", "de_de", "fr_fr", "es_es"}},
    };

    private final java.util.LinkedHashMap<String, String> optionValues = new java.util.LinkedHashMap<>();
    private boolean optionDirty = false;

    private void buildOptions(VBox page) {
        header(page, "游戏选项", "直接改 options.txt / 保存后下次启动生效～");
        optionValues.clear();
        optionDirty = false;
        Path options = instanceRoot().resolve("options.txt");
        if (!Files.isRegularFile(options)) {
            Ui.Card notice = addCard(page, "提示");
            notice.add(Ui.label("还没 options.txt～ 先启动一次游戏 让它生成再回来改", 13, Theme.gray2));
            return;
        }
        try {
            if (Files.size(options) > 4L * 1024 * 1024) {
                Ui.Card notice = addCard(page, "提示");
                notice.add(Ui.label("options.txt 超过 4MB，已跳过读取。", 13, Theme.gray2));
                return;
            }
            java.nio.charset.Charset cs = GameLauncher.optionsCharset(options);
            for (String line : Files.readAllLines(options, cs)) {
                int idx = line.indexOf(':');
                if (idx <= 0) continue;
                optionValues.put(line.substring(0, idx), line.substring(idx + 1));
            }
        } catch (Exception e) {
            Ui.Card notice = addCard(page, "读取失败");
            notice.add(Ui.label(Lang.tf("读取 options.txt 失败：%s", e.getMessage()), 13, Theme.gray2));
            return;
        }

        for (String groupName : OPT_GROUPS) {
            java.util.List<Object[]> groupDefs = new ArrayList<>();
            for (Object[] def : OPT_DEFS) {
                if (groupName.equals(def[2]) && optionValues.containsKey((String) def[0])) groupDefs.add(def);
            }
            if (groupDefs.isEmpty()) continue;
            Ui.Card card = addCard(page, groupName);
            for (Object[] def : groupDefs) card.add(buildOptionRow(def));
        }
        if (page.getChildren().isEmpty() || page.getChildren().size() <= 1) {
            Ui.Card notice = addCard(page, "提示");
            notice.add(Ui.label("options.txt 无可编辑项，可在游戏内修改。", 13, Theme.gray2));
        }

        var actions = Ui.buttonRow(10);
        actions.getChildren().addAll(
                Ui.button("保存修改", Ui.BTN_HIGHLIGHT, () -> saveOptions(options)),
                Ui.button("重新载入", Ui.BTN_NORMAL, () -> {
                    if (optionDirty) {
                        Dialogs.confirm(win, "重新载入", "有未保存的修改，重新载入会丢弃它们。是否继续？", () -> {
                            win.refreshRight();
                            win.toast("已重新载入", "", 1);
                        }, true);
                        return;
                    }
                    win.refreshRight();
                    win.toast("已重新载入", "", 1);
                }),
                Ui.button("存为预设", Ui.BTN_NORMAL, this::saveOptionPreset),
                Ui.button("套用预设", Ui.BTN_NORMAL, this::applyOptionPreset),
                Ui.button("打开游戏选项文件夹", Ui.BTN_NORMAL, () -> openFolder(instanceRoot().toString())));
        page.getChildren().add(actions);
    }

    private HBox buildOptionRow(Object[] def) {
        String key = (String) def[0];
        String title = (String) def[1];
        int kind = (int) def[3];
        int min = (int) def[4];
        int max = (int) def[5];
        boolean percent = (boolean) def[6];
        String[] choices = (String[]) def[7];
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(12, 0, 0, 0));
        Label lab = Ui.label(title, 13, Theme.text);
        lab.setMinWidth(190);
        row.getChildren().add(lab);
        switch (kind) {
            case 0 -> {
                Ui.Check cb = Ui.checkBox("", "true".equalsIgnoreCase(optionValues.get(key)));
                cb.setOnAction(() -> {
                    optionValues.put(key, cb.isSelected() ? "true" : "false");
                    optionDirty = true;
                });
                row.getChildren().add(cb);
            }
            case 1 -> {
                Ui.SliderBar slider = Ui.sliderBar(0, Math.max(max - min, 1), toSlider(min, max, percent, optionValues.get(key)));
                Label valText = Ui.label(displayValue(min, percent, slider.getValue()), 13, Theme.accentText());
                valText.setMinWidth(90);
                valText.setAlignment(Pos.CENTER_RIGHT);
                slider.setOnChanged(v -> {
                    optionValues.put(key, fromSlider(min, percent, (int) v));
                    valText.setText(displayValue(min, percent, v));
                    optionDirty = true;
                });
                slider.setPrefWidth(220);
                HBox.setMargin(slider, new Insets(0, 16, 0, 0));
                row.getChildren().addAll(slider, valText);
            }
            default -> {
                int idx = java.util.Arrays.asList(choices).indexOf(optionValues.get(key));
                ComboBox<String> combo = Ui.combo(choices, idx);
                combo.setPrefWidth(200);
                combo.setPrefHeight(32);
                combo.setOnAction(e -> {
                    String sel = combo.getSelectionModel().getSelectedItem();
                    if (sel == null) return;
                    optionValues.put(key, sel);
                    optionDirty = true;
                });
                row.getChildren().add(combo);
            }
        }
        return row;
    }

    private static int toSlider(int min, int max, boolean percent, String raw) {
        double num;
        try {
            num = Double.parseDouble(raw.trim());
        } catch (Exception e) {
            return 0;
        }
        double scaled = percent ? num * 100 : num;
        return Math.max(0, Math.min(max - min, (int) Math.round(scaled) - min));
    }

    private static String fromSlider(int min, boolean percent, int sliderValue) {
        int actual = sliderValue + min;
        if (percent) return String.format(java.util.Locale.ROOT, "%.4f", actual / 100.0).replaceAll("0+$", "").replaceAll("\\.$", "");
        return String.valueOf(actual);
    }

    private static String displayValue(int min, boolean percent, double sliderValue) {
        int v = (int) Math.round(sliderValue) + min;
        return percent ? v + "%" : String.valueOf(v);
    }

    private void saveOptions(Path options) {
        if (!Files.isRegularFile(options)) {
            win.toast("没有可保存的 options.txt。", "", 3);
            return;
        }
        if (!optionDirty) {
            win.toast("没有修改需要保存。", "", 0);
            return;
        }
        try {
            StringBuilder sb = new StringBuilder();
            for (java.util.Map.Entry<String, String> e : optionValues.entrySet()) {
                sb.append(e.getKey()).append(':').append(e.getValue()).append(System.lineSeparator());
            }
            Files.writeString(options, sb.toString(), GameLauncher.optionsCharset(options));
            optionDirty = false;
            win.toast("游戏选项已保存，下次启动生效。", "", 1);
        } catch (Exception e) {
            win.toast(Lang.t("保存失败：") + e.getMessage(), "", 3);
        }
    }

    private Path optionPresetDir() {
        Path dir = Resources.home().resolve("option-presets");
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {
        }
        return dir;
    }

    private void saveOptionPreset() {
        Dialogs.input(win, "存为选项预设", "存下这张表的选项 之后能套别的实例～", "", name -> {
            if (name == null || name.trim().isEmpty()) return;
            String n = name.trim();
            if (n.matches(".*[\\\\/:*?\"<>|].*") || n.startsWith(".")) {
                win.toast("预设名称不合法", "名称不能包含 \\/:*?\"<>| 或以点开头。", 3);
                return;
            }
            try {
                StringBuilder sb = new StringBuilder("{");
                boolean first = true;
                for (Object[] def : OPT_DEFS) {
                    String k = (String) def[0];
                    String v = optionValues.get(k);
                    if (v == null) continue;
                    if (!first) sb.append(",");
                    first = false;
                    sb.append(Json.quote(k)).append(":").append(Json.quote(v));
                }
                sb.append("}");
                Files.writeString(optionPresetDir().resolve(n + ".json"), sb.toString(), StandardCharsets.UTF_8);
                win.toast(Lang.t("预设已保存：") + n, "", 1);
            } catch (Exception e) {
                win.toast("保存选项预设失败", e.getMessage(), 3);
            }
        });
    }

    private void applyOptionPreset() {
        java.util.List<Path> presets = new ArrayList<>();
        try (java.util.stream.Stream<Path> st = Files.list(optionPresetDir())) {
            st.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().forEach(presets::add);
        } catch (Exception e) {
            data.log("读取选项预设列表失败：" + Log.describe(e));
        }
        if (presets.isEmpty()) {
            win.toast("还没有任何预设。", "先在选项页调好一套，再点「存为预设」。", 3);
            return;
        }
        VBox card = Dialogs.msgCard("选项预设");
        VBox rows = new VBox(2);
        rows.setPadding(new Insets(15, 0, 6, 0));
        for (Path preset : presets) {
            Ui.ListItem applyRow = new Ui.ListItem(Theme.icon("sliders-horizontal", 15, Theme.text),
                    preset.getFileName().toString().replace(".json", ""), null, 40);
            applyRow.setOnMouseClicked(e -> {
                try {
                    String presetText;
                    try (java.io.InputStream in = Files.newInputStream(preset)) {
                        presetText = new String(Io.read(in, 1024L * 1024), StandardCharsets.UTF_8);
                    }
                    java.util.Map<String, Object> m = Json.obj(Json.parse(presetText));
                    int applied = 0;
                    for (Object[] def : OPT_DEFS) {
                        String k = (String) def[0];
                        String v = Json.str(m, k, null);
                        if (v != null && optionValues.containsKey(k)) {
                            optionValues.put(k, v);
                            applied++;
                        }
                    }
                    optionDirty = true;
                    win.closeModal();
                    win.refreshRight();
                    win.toast(Lang.t("已套用预设「") + preset.getFileName().toString().replace(".json", "") + Lang.t("」"),
                            Lang.t("共 ") + applied + Lang.t("项。记得点「保存修改」写入 options.txt。"), 1);
                } catch (Exception ex) {
                    win.toast("套用预设失败", ex.getMessage(), 3);
                }
            });
            rows.getChildren().add(applyRow);
            Ui.ListItem deleteRow = new Ui.ListItem(Theme.icon("trash-2", 15, Theme.red),
                    Lang.tf("删除预设 · %s", preset.getFileName().toString().replace(".json", "")), null, 40);
            deleteRow.setOnMouseClicked(e -> {
                try {
                    Files.deleteIfExists(preset);
                    win.closeModal();
                    win.toast("预设已删除", "", 1);
                } catch (Exception ex) {
                    win.toast("删除失败", ex.getMessage(), 3);
                }
            });
            rows.getChildren().add(deleteRow);
        }
        card.getChildren().add(rows);
        var actions = Ui.buttonRow(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setPadding(new Insets(6, 7, 0, 7));
        actions.getChildren().add(Ui.button("关闭", Ui.BTN_NORMAL, win::closeModal));
        card.getChildren().add(actions);
        win.showModal(card);
    }

    private void buildHistory(VBox page) {
        header(page, "历史", "最近的启动记录。");
        Ui.Card card = addCard(page, "启动记录");
        List<String> lines = new ArrayList<>();
        for (String l : data.log) {
            if (l.contains("启动") || l.contains("游戏") || l.contains("安装")) lines.add(l);
        }
        if (lines.isEmpty()) {
            card.add(Ui.label("还没有启动记录。", 12.5, Theme.gray2));
        } else {
            int from = Math.max(0, lines.size() - 30);
            for (int i = lines.size() - 1; i >= from; i--) {
                card.add(new Ui.ListItem(Theme.icon("history", 15, Theme.gray2), lines.get(i), null, 34));
            }
        }
        var actions = Ui.buttonRow(10);
        actions.getChildren().addAll(
                Ui.button("打开日志页", Ui.BTN_NORMAL, () -> win.openSetup("log")),
                Ui.button("清空记录", Ui.BTN_RED, () -> {
                    data.log.removeIf(l -> l.contains("启动") || l.contains("游戏") || l.contains("安装"));
                    win.refreshRight();
                    win.toast("已清空", "启动记录已清除", 1);
                }));
        page.getChildren().add(actions);
    }

    private void buildSettings(VBox page) {
        header(page, "设置", "仅作用于当前实例的启动选项，每个实例各自保存。");
        buildBasicSettings(page);
        buildJavaSettings(page);
        buildRendererCard(page);
        var actions = Ui.buttonRow(10);
        actions.getChildren().addAll(
                Ui.button("重置本页设置", Ui.BTN_NORMAL, this::resetSettings),
                Ui.button("打开版本文件", Ui.BTN_NORMAL, () -> openFolder(baseRoot().resolve("versions").toString())));
        page.getChildren().add(actions);
    }

    // Instance renderer card overrides the global preset for this instance only.
    private void buildRendererCard(VBox page) {
        Ui.Card card = addCard(page, "渲染器");
        card.header.getChildren().add(0, Theme.icon("gpu", 15, Theme.accent));
        int global = RendererSettings.valid(data.getInt("LaunchAdvanceRenderer", 0));
        int stored = data.getInstanceInt("Renderer", RendererSettings.FOLLOW);
        final int[] inst = {RendererSettings.validInstance(stored)};
        if (stored != inst[0]) data.setInstance("Renderer", inst[0]);
        ComboBox<String> combo = Ui.combo(RendererSettings.instanceItems(global),
                RendererSettings.instanceIndex(inst[0]));
        combo.setPrefWidth(320);
        // Same shrink/grow behavior as Ui.comboRow; never push row content out of the card.
        combo.setMinWidth(0);
        combo.setMaxWidth(Double.MAX_VALUE);
        card.add(Ui.settingRow("实例渲染器", combo));
        Label effective = Ui.label(RendererSettings.effectiveLabel(global, inst[0]), 12, Theme.gray2);
        effective.setWrapText(true);
        effective.setMinWidth(0);
        effective.setMaxWidth(Double.MAX_VALUE);
        card.add(effective);
        Label desc = Ui.label(RendererSettings.description(
                RendererSettings.effective(global, inst[0])), 12, Theme.gray3);
        desc.setWrapText(true);
        desc.setMinWidth(0);
        desc.setMaxWidth(Double.MAX_VALUE);
        card.add(desc);
        String hint = RendererSettings.platformHint();
        if (!hint.isEmpty()) card.add(Ui.hint(hint, 1));
        if (!RendererSettings.platformAvailable()) combo.setDisable(true);
        combo.setOnAction(e -> {
            int index = combo.getSelectionModel().getSelectedIndex();
            if (index < 0) return;
            int value = RendererSettings.instanceValue(index);
            if (value == inst[0]) return;
            int chosen = RendererSettings.effective(global, value);
            // Following global is always allowed; only explicit values are checked against the platform.
            if (value != RendererSettings.FOLLOW && !RendererSettings.supported(chosen)) {
                combo.getSelectionModel().select(RendererSettings.instanceIndex(inst[0]));
                win.toast("渲染器不可用", "当前系统不支持，已保持原设置。", 2);
                return;
            }
            inst[0] = value;
            data.setInstance("Renderer", value);
            effective.setText(RendererSettings.effectiveLabel(global, value));
            desc.setText(RendererSettings.description(chosen));
            if (RendererSettings.applies(chosen)) {
                Threads.start("TCL-Mesa", () -> {
                    try {
                        Mesa.ensure(chosen);
                        javafx.application.Platform.runLater(() ->
                                win.toast("渲染器组件已就绪", "下次启动游戏时生效", 1));
                    } catch (Exception ex) {
                        javafx.application.Platform.runLater(() ->
                                win.toast("渲染器组件下载失败", String.valueOf(ex.getMessage()), 2));
                    }
                });
            }
            String detail = RendererSettings.item(chosen)
                    + (RendererSettings.supported(chosen) ? ""
                            : Lang.t("（当前系统不支持，将使用默认渲染器）"));
            win.toast("渲染器已设置", detail, 1);
        });
        card.add(Ui.hint("能单独选 / 「跟随全局」用默认值～", 0));
    }

    private void buildBasicSettings(VBox page) {
        Data.Instance current = data.instance();
        Ui.Card basic = addCard(page, "基础设置");
        Label isolationHint = Ui.label(current == null ? "" : Isolation.describe(current), 11.5, Theme.gray3);
        isolationHint.setWrapText(true);
        isolationHint.setMaxWidth(430);
        ComboBox<String> isolation = Ui.combo(new String[]{"使用全局设置", "隔离（独立 mods、saves）", "不隔离"},
                current == null ? 0 : Math.max(0, Math.min(2, current.isolation)));
        isolation.setPrefWidth(280);
        isolation.setOnAction(e -> {
            if (current == null) return;
            current.isolation = isolation.getSelectionModel().getSelectedIndex();
            data.save();
            isolationHint.setText(Isolation.describe(current));
            win.toast("版本隔离", Isolation.describe(current), 1);
        });
        basic.add(Ui.settingRow("版本隔离", isolation));
        basic.add(isolationHint);

        TextField title = Ui.field("默认");
        title.setText(data.getInstance("WindowTitle", ""));
        title.textProperty().addListener((o, a, b) -> data.setInstance("WindowTitle", b));
        basic.add(Ui.settingRow("游戏窗口标题", title));

        TextField info = Ui.field("TCL");
        info.setText(data.getInstance("Info", ""));
        info.textProperty().addListener((o, a, b) -> data.setInstance("Info", b));
        basic.add(Ui.settingRow("自定义信息", info));

        TextField serverEnter = Ui.field("留空则不自动进入服务器");
        serverEnter.setText(data.getInstance("ServerEnter", ""));
        serverEnter.textProperty().addListener((o, a, b) -> data.setInstance("ServerEnter", b));
        basic.add(Ui.settingRow("自动进入服务器", serverEnter));

        ComboBox<String> loginRequire = Ui.combo(new String[]{"不要求", "必须正版登录", "必须第三方登录",
                        "不允许离线登录"},
                Math.max(0, Math.min(3, data.getInstanceInt("LoginRequire", 0))));
        loginRequire.setPrefWidth(240);
        loginRequire.setOnAction(e -> data.setInstance("LoginRequire",
                loginRequire.getSelectionModel().getSelectedIndex()));
        basic.add(Ui.settingRow("登录要求", loginRequire));

        int ramType = data.getInstanceInt("RamType", 0);
        Ui.RadioBox autoRam = Ui.radioBox("自动配置", ramType == 0);
        Ui.RadioBox customRam = Ui.radioBox("自定义", ramType == 1);
        HBox ramRadios = new HBox(20, autoRam, customRam);
        int ram = data.getInstanceInt("Ram", 4096);
        Ui.SliderBar ramBar = Ui.sliderBar(512, physicalRamMb(), ram);
        ramBar.setPrefWidth(250);
        Label ramVal = Ui.label(ramType == 0 ? Lang.t("自动") : ram + " MB", 12, Theme.text);
        ramBar.setOnChanged(b -> {
            int v = (int) (Math.round(b / 512.0) * 512);
            ramVal.setText(v + " MB");
            data.setInstance("Ram", v);
        });
        HBox ramBox = new HBox(10, ramBar, ramVal);
        ramBox.setAlignment(Pos.CENTER_LEFT);
        basic.add(ramRadios);
        basic.add(Ui.settingRow("内存分配", ramBox));
        Runnable syncRam = () -> {
            boolean on = customRam.isSelected();
            ramBar.setDisable(!on);
            ramVal.setOpacity(on ? 1 : 0.55);
            int v = (int) (Math.round(ramBar.getValue() / 512.0) * 512);
            ramVal.setText(on ? v + " MB" : Lang.t("自动"));
        };
        syncRam.run();
        autoRam.setOnAction(() -> {
            customRam.setSelected(false);
            data.setInstance("RamType", 0);
            syncRam.run();
        });
        customRam.setOnAction(() -> {
            autoRam.setSelected(false);
            data.setInstance("RamType", 1);
            syncRam.run();
        });
        Ui.Check ramOptimize = Ui.checkBox("启动前进行内存优化", false);
        ramOptimize.setSelected(data.getInstanceBool("OptimizeRam", true));
        ramOptimize.setOnAction(() -> data.setInstance("OptimizeRam", ramOptimize.isSelected()));
        basic.add(ramOptimize);

        int initialRam = data.getInstanceInt("RamInitial", data.getInt("LaunchRamInitial", 0));
        if (initialRam > ram) initialRam = 0;
        Ui.SliderBar initialBar = Ui.sliderBar(0, Math.max(512, ram), Math.min(Math.max(512, ram), initialRam));
        initialBar.setPrefWidth(250);
        Label initialVal = Ui.label(initialRam <= 0 ? Lang.t("自动") : initialRam + " MB", 12, Theme.text);
        initialBar.setOnChanged(b -> {
            int v = (int) (Math.round(b / 512.0) * 512);
            initialVal.setText(v <= 0 ? Lang.t("自动") : v + " MB");
            data.setInstance("RamInitial", v);
        });
        HBox initialBox = new HBox(10, initialBar, initialVal);
        initialBox.setAlignment(Pos.CENTER_LEFT);
        basic.add(Ui.settingRow("初始内存", initialBox));

        int winType = data.getInstanceInt("WindowType", -1);
        ComboBox<String> winCombo = Ui.combo(new String[]{"跟随全局设置", "全屏", "默认", "自定义尺寸", "最大化"},
                Math.max(0, Math.min(4, winType + 1)));
        winCombo.setPrefWidth(240);
        TextField winW = Ui.field("854");
        TextField winH = Ui.field("480");
        winW.setPrefWidth(70);
        winH.setPrefWidth(70);
        winW.setText(data.getInstance("WindowWidth", "854"));
        winH.setText(data.getInstance("WindowHeight", "480"));
        HBox sizeRow = new HBox(6, winW, Ui.label(" × ", 15, Theme.text), winH);
        sizeRow.setAlignment(Pos.CENTER_LEFT);
        Runnable syncSize = () -> {
            boolean show = winCombo.getSelectionModel().getSelectedIndex() == 3;
            sizeRow.setVisible(show);
            sizeRow.setManaged(show);
        };
        syncSize.run();
        winCombo.setOnAction(e -> {
            int idx = winCombo.getSelectionModel().getSelectedIndex();
            data.setInstance("WindowType", idx - 1);
            syncSize.run();
        });
        winW.textProperty().addListener((o, a, b) -> data.setInstance("WindowWidth", b));
        winH.textProperty().addListener((o, a, b) -> data.setInstance("WindowHeight", b));
        basic.add(Ui.settingRow("窗口大小", winCombo));
        basic.add(sizeRow);
    }

    private void buildJavaSettings(VBox page) {
        Ui.Card java = addCard(page, "Java 与高级");
        // Runtime status row: state dot, requirement text, one-click install and download progress.
        final JavaCompat.Check compat = JavaCompat.check(data.instance());
        javafx.scene.layout.StackPane dot = new javafx.scene.layout.StackPane();
        dot.setMinSize(7, 7);
        dot.setPrefSize(7, 7);
        dot.setMaxSize(7, 7);
        dot.setBackground(Ui.fill(compat.state() == JavaCompat.State.OK ? Theme.green : Theme.redDark, 3.5));
        Label compatText = Ui.label(compat.detail(), 12,
                compat.state() == JavaCompat.State.OK ? Theme.green : Theme.redDark);
        compatText.setWrapText(true);
        compatText.setMinWidth(0);
        compatText.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(compatText, Priority.ALWAYS);
        final double installProgress = JavaCompat.installProgress(compat.component());
        Node compatAction;
        if (installProgress >= 0) {
            String stage = JavaCompat.installStage(compat.component());
            Label progress = Ui.label(Lang.tf("正在安装 Java %d（%d%%）", compat.required(),
                    (int) Math.round(installProgress * 100))
                    + (stage.isEmpty() ? "" : " · " + stage), 11.5, Theme.accent);
            progress.setWrapText(true);
            progress.setMinWidth(0);
            compatAction = progress;
        } else {
            compatAction = Ui.button(Lang.tf("安装 Java %d", compat.required()), Ui.BTN_HIGHLIGHT,
                    () -> JavaInstaller.startInstallAsync(win, compat.component()));
        }
        HBox compatRow = new HBox(8, dot, compatText, compatAction);
        compatRow.setAlignment(Pos.CENTER_LEFT);
        compatRow.setMinWidth(0);
        compatRow.setMaxWidth(Double.MAX_VALUE);
        java.add(compatRow);
        java.add(Ui.hint("启动前检查 Java 是否匹配。", 0));
        java.util.List<Data.JavaRuntime> runtimes;
        if (data.hasJavaScanCache()) {
            runtimes = data.scanJavaRuntimes();
        } else {
            runtimes = new ArrayList<>();
            Threads.start("TCL-JavaScan", () -> {
                data.scanJavaRuntimes();
                javafx.application.Platform.runLater(() -> {
                    if (win.currentKey == null || !win.currentKey.equals("instanceSetup")) return;
                    if (!"settings".equals(data.instanceSection)) return;
                    win.refreshRight();
                });
            });
        }
        java.util.List<String> javaOpts = new ArrayList<>();
        java.util.List<String> javaPaths = new ArrayList<>();
        String followLabel = Lang.tf("跟随全局设置（%s）", data.javaPath.isEmpty() ? Lang.t("未找到 Java")
                : Paths.get(data.javaPath).getFileName());
        javaOpts.add(followLabel);
        javaPaths.add("");
        javaOpts.add("自动选择（按版本要求）");
        javaPaths.add("@auto");
        String insJava = data.getInstance("Java", "");
        int javaSel = 0;
        if ("@auto".equals(insJava)) javaSel = 1;
        for (Data.JavaRuntime rt : runtimes) {
            javaOpts.add("Java " + rt.major() + " · " + rt.path());
            javaPaths.add(rt.path());
            if (rt.path().equals(insJava)) javaSel = javaOpts.size() - 1;
        }
        // A manual path outside the scan cache is still used by resolveJava; show it
        // so the dropdown does not display "follow global" while injecting another Java.
        if (!insJava.isEmpty() && !"@auto".equals(insJava) && !javaPaths.contains(insJava)) {
            javaOpts.add(Lang.t("自定义 Java") + " · " + insJava);
            javaPaths.add(insJava);
            javaSel = javaOpts.size() - 1;
        }
        ComboBox<String> javaCombo = Ui.combo(javaOpts.toArray(new String[0]), javaSel);
        javaCombo.setPrefWidth(340);
        javaCombo.setOnAction(e -> {
            int i = javaCombo.getSelectionModel().getSelectedIndex();
            if (i < 0 || i >= javaPaths.size()) return;
            data.setInstance("Java", javaPaths.get(i));
            String toastTitle = i == 0 ? "已跟随全局 Java" : i == 1 ? "已使用自动 Java" : "已指定实例 Java";
            String detail = i == 0 ? data.javaPath : i == 1 ? "按版本要求选择" : javaPaths.get(i);
            win.toast(toastTitle, detail, 1);
        });
        java.add(Ui.settingRow("Java 运行时", javaCombo));

        TextField jvm = Ui.field("留空则使用全局设置");
        jvm.setText(data.getInstance("JvmArgs", ""));
        jvm.textProperty().addListener((o, a, b) -> data.setInstance("JvmArgs", b));
        java.add(Ui.settingRow("JVM 参数", jvm));

        TextField gameArgs = Ui.field("留空则使用全局设置");
        gameArgs.setText(data.getInstance("GameArgs", ""));
        gameArgs.textProperty().addListener((o, a, b) -> data.setInstance("GameArgs", b));
        java.add(Ui.settingRow("游戏参数", gameArgs));

        TextField pre = Ui.field("留空则不执行");
        pre.setText(data.getInstance("PreCommand", ""));
        pre.textProperty().addListener((o, a, b) -> data.setInstance("PreCommand", b));
        java.add(Ui.settingRow("启动前执行命令", pre));
        Ui.Check preWait = Ui.checkBox("等待命令执行完成后再继续启动", false);
        preWait.setSelected(data.getInstanceBool("PreCommandWait", true));
        preWait.setOnAction(() -> data.setInstance("PreCommandWait", preWait.isSelected()));
        java.add(preWait);

        ComboBox<String> gc = Ui.combo(new String[]{"跟随全局设置", "尽量使用 ZGC", "尽量使用分代 ZGC",
                "标准 G1GC", "不指定（可自定义）", "调优 G1GC"},
                Math.max(0, Math.min(5, data.getInstanceInt("GC", -1) + 1)));
        gc.setPrefWidth(240);
        gc.setOnAction(e -> data.setInstance("GC", gc.getSelectionModel().getSelectedIndex() - 1));
        java.add(Ui.settingRow("内存管理", gc));

        TextField classpathHead = Ui.field("留空则使用全局设置");
        classpathHead.setText(data.getInstance("ClasspathHead", ""));
        classpathHead.textProperty().addListener((o, a, b) -> data.setInstance("ClasspathHead", b));
        java.add(Ui.settingRow("类路径头部", classpathHead));

        if (Shell.windows()) {
            Ui.Check console = Ui.checkBox("显示控制台窗口（java.exe，占用一个命令行窗口）", false);
            console.setSelected(data.getInstanceBool("Console", false));
            console.setOnAction(() -> data.setInstance("Console", console.isSelected()));
            java.add(console);
        }

        Ui.Check disableModUpdate = Ui.checkBox("禁止更新 Mod", false);
        disableModUpdate.setSelected(data.getInstanceBool("DisableModUpdate", false));
        disableModUpdate.setOnAction(() -> data.setInstance("DisableModUpdate", disableModUpdate.isSelected()));
        java.add(disableModUpdate);

        buildGameLanguageCard(page);
        buildDetectedJavaCard(page, compat);
    }

    // Per-instance game language; follows the launcher language by default, first launch only.
    private void buildGameLanguageCard(VBox page) {
        Ui.Card card = addCard(page, Lang.t("游戏语言"));
        java.util.List<String> items = new ArrayList<>();
        java.util.List<String> values = new ArrayList<>();
        items.add(Lang.tf("跟随启动器语言（%s）", GameLanguage.launcherCode()));
        values.add(GameLanguage.FOLLOW);
        items.add(Lang.t("不自动切换"));
        values.add(GameLanguage.OFF);
        for (String[] choice : GameLanguage.CHOICES) {
            items.add(choice[1] + " (" + choice[0] + ")");
            values.add(choice[0]);
        }
        String current = data.getInstance("GameLanguage", GameLanguage.FOLLOW);
        // known() accepts more codes than the dropdown lists (imports or old data may carry pt_br, lzh).
        // Show them so the dropdown cannot claim "follow launcher language" while injecting another one.
        if (!values.contains(current) && GameLanguage.known(current)) {
            items.add(current);
            values.add(current);
        }
        int selected = values.indexOf(current);
        if (selected < 0) {
            // Invalid values (import or manual edit) fall back to follow without keeping a stale state.
            current = GameLanguage.FOLLOW;
            data.setInstance("GameLanguage", current);
            selected = 0;
        }
        ComboBox<String> combo = Ui.combo(items.toArray(new String[0]), selected);
        combo.setPrefWidth(300);
        combo.setOnAction(e -> {
            int i = combo.getSelectionModel().getSelectedIndex();
            if (i < 0 || i >= values.size()) return;
            data.setInstance("GameLanguage", values.get(i));
            win.toast("游戏语言已设置", items.get(i), 1);
        });
        card.add(Ui.settingRow(Lang.t("首次启动语言"), combo));
        card.add(Ui.hint("只写首次启动那次 / 之后不动～", 0));
    }

    // Java version card: list local runtimes and whether each fits the instance.
    private void buildDetectedJavaCard(VBox page, JavaCompat.Check compat) {
        Ui.Card card = addCard(page, Lang.t("已检测 Java"));
        java.util.List<Data.JavaRuntime> runtimes = JavaCompat.runtimes();
        if (runtimes.isEmpty()) {
            Ui.Loading load = new Ui.Loading(200, 84, Lang.t("正在扫描本机 Java…"));
            load.start();
            card.add(load);
            return;
        }
        int shown = Math.min(20, runtimes.size());
        for (int i = 0; i < shown; i++) {
            Data.JavaRuntime rt = runtimes.get(i);
            boolean ok = rt.major() >= compat.required();
            Label name = Ui.label("Java " + rt.major() + " · " + rt.path(), 12, Theme.text);
            name.setWrapText(true);
            name.setMinWidth(0);
            name.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(name, Priority.ALWAYS);
            Label state = Ui.label(ok ? Lang.t("满足要求") : Lang.t("低于要求"), 11.5,
                    ok ? Theme.green : Theme.redDark);
            state.setMinWidth(0);
            String path = rt.path();
            FlowPane buttons = Ui.buttonRow(8,
                    Ui.button(Lang.t("设为实例 Java"), Ui.BTN_NORMAL, () -> {
                        data.setInstance("Java", path);
                        win.toast("已指定实例 Java", path, 1);
                        win.refreshRight();
                    }));
            HBox line = new HBox(8, name, state, buttons);
            line.setAlignment(Pos.CENTER_LEFT);
            line.setMinWidth(0);
            line.setMaxWidth(Double.MAX_VALUE);
            card.add(line);
        }
        if (runtimes.size() > shown) {
            card.add(Ui.hint(Lang.tf("另有 %d 个 Java 未显示。", runtimes.size() - shown), 0));
        }
    }

    private static long physicalRamMb() {
        try {
            com.sun.management.OperatingSystemMXBean os =
                    (com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean();
            long total = os.getTotalMemorySize() / (1024 * 1024);
            return total > 0 ? total : 4096;
        } catch (Throwable t) {
            return 4096;
        }
    }

    private static final java.util.concurrent.atomic.AtomicBoolean UPDATING =
            new java.util.concurrent.atomic.AtomicBoolean();
    private static final java.util.concurrent.atomic.AtomicBoolean EXPORTING =
            new java.util.concurrent.atomic.AtomicBoolean();

    private static final class UpdateItem {
        final Path file;
        final ResourceVersion latest;
        boolean selected = true;

        UpdateItem(Path file, ResourceVersion latest) {
            this.file = file;
            this.latest = latest;
        }

        String display() {
            return ResourceVersion.stripExtension(file.getFileName().toString());
        }
    }

    private void buildUpdates(VBox page) {
        header(page, "更新", "检查 Mod、资源包与光影的可用新版本");
        javafx.scene.Node note = Ui.hint("更新检查走 Modrinth / CurseForge 资源自己换～", 0);
        VBox.setMargin(note, new Insets(0, 0, 10, 0));
        page.getChildren().add(note);
        Label status = Ui.label("尚未检查。更新前请备份实例。", 11.5, Theme.gray2);
        var actions = Ui.buttonRow(10);
        actions.setAlignment(Pos.CENTER_LEFT);
        VBox rows = new VBox(1);
        List<UpdateItem> found = new ArrayList<>();
        StackPane allBtn = Ui.button("更新选中", Ui.BTN_NORMAL, () -> {
            List<UpdateItem> chosen = found.stream().filter(i -> i.selected).toList();
            if (chosen.isEmpty()) return;
            Dialogs.confirm(win, "更新选中",
                    Lang.tf("将更新 %d 项内容，旧文件移入回收站，更新前请备份实例。继续？", chosen.size()),
                    () -> applyAllUpdates(new ArrayList<>(chosen)), true);
        });
        allBtn.setDisable(true);
        Runnable choiceChanged = () -> {
            long n = found.stream().filter(i -> i.selected).count();
            allBtn.setDisable(n == 0);
            if (n > 0) status.setText(Lang.tf("已选 %d 项更新", n));
        };
        StackPane[] checkRef = new StackPane[1];
        Runnable[] checkRun = new Runnable[1];
        Ui.Check beta = Ui.checkBox("包含测试版", false);
        beta.setSelected(data.getBool("UiUpdateBeta", false));
        beta.setOnAction(() -> {
            data.set("UiUpdateBeta", beta.isSelected());
            checkRun[0].run();
        });
        StackPane checkBtn = Ui.button("检查更新", Ui.BTN_THEME, () -> checkRun[0].run());
        checkRef[0] = checkBtn;
        checkRun[0] = () -> {
            checkRef[0].setDisable(true);
            allBtn.setDisable(true);
            beta.setDisable(true);
            status.setText(Lang.t("正在检查"));
            rows.getChildren().clear();
            found.clear();
            Threads.start("TCL-UpdateCheck", () -> {
                UpdateScan scan;
                try {
                    scan = findUpdates(beta.isSelected());
                } catch (Throwable e) {
                    scan = new UpdateScan();
                    scan.failed = 1;
                }
                UpdateScan finalScan = scan;
                javafx.application.Platform.runLater(() -> {
                    found.addAll(finalScan.items);
                    renderUpdateRows(rows, found, choiceChanged);
                    checkRef[0].setDisable(false);
                    beta.setDisable(false);
                    allBtn.setDisable(found.isEmpty());
                    if (found.isEmpty()) {
                        status.setText(finalScan.failed > 0
                                ? Lang.tf("%d 个文件检查失败，请检查网络", finalScan.failed)
                                : finalScan.beta > 0
                                ? Lang.tf("有 %d 项测试版更新", finalScan.beta)
                                : "全部已是最新");
                    } else {
                        status.setText(Lang.tf("发现 %d 项更新", found.size()));
                    }
                });
            });
        };
        actions.getChildren().addAll(checkBtn, allBtn, beta, status);
        page.getChildren().add(actions);
        VBox.setMargin(page.getChildren().get(page.getChildren().size() - 1), new Insets(0, 0, 12, 0));
        Ui.Card card = addCard(page, "可更新内容");
        if (rows.getChildren().isEmpty()) {
            rows.getChildren().add(Ui.label("点检查更新后，这里会列出可升级的 Mod 资源包和光影。", 12.5, Theme.gray2));
        }
        card.add(rows);
    }

    private UpdateScan findUpdates(boolean includeBeta) {
        UpdateScan out = new UpdateScan();
        Data.Instance ins = data.instance();
        String version = ins == null ? "" : InstanceMeta.gameVersion(ins);
        String loader = ins == null ? "" : InstanceMeta.loader(ins).toLowerCase(java.util.Locale.ROOT);
        if ("legacyfabric".equals(loader)) loader = "fabric";
        List<Path> files = new ArrayList<>();
        // Capture the root once; the user may switch instances while the scan runs
        Path root = instanceRoot();
        files.addAll(listFiles(root.resolve("mods"), ".jar"));
        files.addAll(listFiles(root.resolve("resourcepacks"), ".zip"));
        files.addAll(listFiles(root.resolve("shaderpacks"), ".zip"));
        int limit = Math.min(files.size(), 120);
        for (int i = 0; i < limit; i++) {
            Path file = files.get(i);
            boolean isMod = "mods".equals(file.getParent().getFileName().toString());
            try {
                String hash = GameLauncher.sha1Of(file);
                String[] hit = Modrinth.checkUpdateBySha1(hash);
                if (hit == null) continue;
                List<Object> versions = Modrinth.projectVersions(hit[0]);
                ResourceVersion pick = null;
                boolean betaHit = false;
                for (Object o : versions) {
                    ResourceVersion rv = ResourceVersion.fromModrinthJson(Json.obj(o), "mod");
                    if (rv.downloadUrls.isEmpty()) continue;
                    if (rv.hash != null && rv.hash.equalsIgnoreCase(hash)) break;
                    if (!rv.gameVersions.isEmpty() && !version.isEmpty() && !rv.gameVersions.contains(version)) continue;
                    if (isMod && !rv.loaders.isEmpty() && !loader.isEmpty() && !"原版".equals(loader)) {
                        boolean match = false;
                        for (String l : rv.loaders) {
                            if (l.equalsIgnoreCase(loader)) {
                                match = true;
                                break;
                            }
                        }
                        if (!match) continue;
                    }
                    if (!includeBeta && rv.releaseType != 0) {
                        betaHit = true;
                        continue;
                    }
                    pick = rv;
                    break;
                }
                if (pick != null) out.items.add(new UpdateItem(file, pick));
                else if (betaHit) out.beta++;
            } catch (Exception ignored) {
                out.failed++;
            }
        }
        return out;
    }

    private static final class UpdateScan {
        final List<UpdateItem> items = new ArrayList<>();
        int failed;
        int beta;
    }

    private void renderUpdateRows(VBox rows, List<UpdateItem> items, Runnable onChange) {
        rows.getChildren().clear();
        for (UpdateItem item : items) {
            String info = item.latest.title(false) + " · " + item.latest.infoLine();
            Ui.ListItem row = new Ui.ListItem(Theme.icon("refresh-cw", 16, Theme.text),
                    item.file.getFileName().toString(), info, 44);
            Ui.Check pick = Ui.checkBox("", item.selected);
            pick.setOnAction(() -> {
                item.selected = pick.isSelected();
                row.setSelected(pick.isSelected());
                onChange.run();
            });
            StackPane host = new StackPane(pick);
            host.setMaxWidth(Region.USE_PREF_SIZE);
            HBox.setMargin(host, new Insets(0, 6, 0, 4));
            row.getChildren().add(host);
            row.setSelected(item.selected);
            row.addAction(Ui.listAction("download", 26, 15, "更新",
                    () -> applyModUpdate(item.file, item.latest)));
            rows.getChildren().add(row);
        }
    }

    private static void remapPackOptions(Path dir, String oldName, String newName) {
        String folder = dir.getFileName().toString();
        if (!"resourcepacks".equals(folder) && !"shaderpacks".equals(folder)) return;
        if (oldName.equals(newName)) return;
        Path options = dir.getParent().resolve("options.txt");
        if (!Files.isRegularFile(options)) return;
        try {
            if (Files.size(options) > 4L * 1024 * 1024) return;
            java.nio.charset.Charset cs = GameLauncher.optionsCharset(options);
            List<String> lines = Files.readAllLines(options, cs);
            boolean changed = false;
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                if ("resourcepacks".equals(folder) && line.startsWith("resourcePacks:")) {
                    String updated = line
                            .replace("\"file/" + oldName + "\"", "\"file/" + newName + "\"")
                            .replace("\"" + oldName + "\"", "\"" + newName + "\"")
                            .replaceAll("(?<=[\\[,])" + java.util.regex.Pattern.quote(oldName) + "(?=[,\\]])",
                                    java.util.regex.Matcher.quoteReplacement(newName));
                    if (!updated.equals(line)) {
                        lines.set(i, updated);
                        changed = true;
                    }
                } else if ("shaderpacks".equals(folder) && line.startsWith("shaderPack:")) {
                    String value = line.substring("shaderPack:".length()).trim();
                    boolean quoted = value.startsWith("\"") && value.endsWith("\"") && value.length() >= 2;
                    String bare = quoted ? value.substring(1, value.length() - 1) : value;
                    if (bare.equals(oldName)) {
                        lines.set(i, "shaderPack:" + (quoted ? "\"" + newName + "\"" : newName));
                        changed = true;
                    }
                }
            }
            if (changed) Files.write(options, lines, cs);
        } catch (Exception ignored) {
        }
    }

    private void applyAllUpdates(List<UpdateItem> items) {
        if (items.isEmpty()) return;
        if (!UPDATING.compareAndSet(false, true)) {
            win.toast("已有更新任务", "请等待当前任务结束", 2);
            return;
        }
        Tasks.Task task = new Tasks.Task(items.size() == 1 ? Lang.tf("更新 %s", items.get(0).display()) : "批量更新");
        for (UpdateItem item : items) task.subs.add(new Tasks.SubTask(item.file.getFileName().toString()));
        Tasks.INSTANCE.add(task);
        win.toast(items.size() == 1 ? "开始更新" : "开始批量更新",
                Lang.tf("%d 项内容", items.size()), 0);
        Threads.start("TCL-BatchUpdate", () -> {
            try {
                int done = 0;
                int failed = 0;
                for (int i = 0; i < items.size(); i++) {
                    if (task.canceled) break;
                    UpdateItem item = items.get(i);
                    Tasks.SubTask sub = task.subs.get(i);
                    sub.state = Tasks.State.RUNNING;
                    task.stage = "下载 " + (item.latest.fileName == null ? item.display() : item.latest.fileName);
                    Path source = item.file.toAbsolutePath().normalize();
                    Path dir = source.getParent();
                    if (dir == null) {
                        failed++;
                        sub.state = Tasks.State.FAILED;
                        continue;
                    }
                    String newName = item.latest.fileName == null ? "" : item.latest.fileName.replace("~", "-");
                    Path target = newName.isEmpty() ? source : dir.resolve(newName).normalize();
                    boolean existed = Files.exists(target);
                    try {
                        if (newName.isEmpty()) throw new java.io.IOException(Lang.t("更新文件名无效"));
                        if (!target.startsWith(dir)) throw new java.io.IOException(Lang.t("文件名包含非法路径"));
                        if (existed && !target.equals(source)) {
                            throw new java.io.IOException(Lang.t("目标文件已存在：") + target.getFileName());
                        }
                        Modrinth.downloadUrl(task, item.latest.downloadUrls.get(0), target, item.latest.hash);
                        remapPackOptions(dir, source.getFileName().toString(), target.getFileName().toString());
                        sub.state = Tasks.State.DONE;
                        sub.progress = 1;
                        // Fetch writes a .part file and only replaces the target on success
                        if (!target.equals(source) && Files.exists(source)) {
                            Shell.deleteToRecycleBin(source.toString());
                        }
                        done++;
                        task.progress = (i + 1) / (double) items.size();
                    } catch (Exception e) {
                        failed++;
                        sub.state = Tasks.State.FAILED;
                        if (!existed) {
                            try {
                                Files.deleteIfExists(target);
                            } catch (Exception ignored) {
                            }
                        }
                    }
                }
                task.progress = 1;
                task.stage = Lang.tf("完成 %d 项", done);
Tasks.finish(task, task.canceled ? Tasks.State.CANCELED : failed == 0 ? Tasks.State.DONE : Tasks.State.FAILED);
                if (failed > 0) task.error = Lang.tf("%d 项更新失败", failed);
                int fDone = done;
                int fFailed = failed;
                javafx.application.Platform.runLater(() -> {
                    win.refreshRight();
                    if (task.canceled) {
                        win.toast("已取消更新", Lang.tf("完成 %d 项", fDone), 2);
                        return;
                    }
                    win.toast(fFailed == 0 ? "更新完成" : "部分更新失败",
                            Lang.tf("成功 %d 项，失败 %d 项", fDone, fFailed), fFailed == 0 ? 1 : 2);
                });
            } catch (Throwable e) {
                task.subs.forEach(sub -> {
                    if (sub.state == Tasks.State.RUNNING) sub.state = Tasks.State.FAILED;
                });
Tasks.finish(task, task.canceled ? Tasks.State.CANCELED : Tasks.State.FAILED);
                task.error = e.getMessage() == null ? "更新失败" : e.getMessage();
                javafx.application.Platform.runLater(() ->
                        win.toast(task.canceled ? "已取消更新" : "更新失败", task.error, 3));
            } finally {
                UPDATING.set(false);
            }
        });
    }

    private static final long MOD_META_MAX = 2L * 1024 * 1024;

    private void applyModUpdate(Path oldMod, ResourceVersion latest) {
        applyAllUpdates(List.of(new UpdateItem(oldMod, latest)));
    }

    private List<Path> listDir(Path dir, java.util.function.Predicate<Path> filter) {
        List<Path> out = new ArrayList<>();
        try {
            if (Files.isDirectory(dir)) {
                try (var stream = Files.list(dir)) {
                    stream.filter(filter).limit(10000).forEach(out::add);
                }
            }
        } catch (Exception e) {
            data.log("读取目录列表失败：" + dir + " " + Log.describe(e));
        }
        out.sort(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT)));
        return out;
    }

    private void deleteSave(Path save) {
        final String deletedPath = save.toAbsolutePath().normalize().toString();
        Dialogs.confirm(win, "删除存档", Lang.tf("确定要删除存档 %s 吗？\n该世界将永久丢失，无法恢复。", save.getFileName()), () -> {
            Threads.start("TCL-SaveDelete", () -> {
                String error = null;
                Exception ex = Io.deleteTreeChecked(save);
                if (ex != null) error = ex.getMessage();
                final String fError = error;
                javafx.application.Platform.runLater(() -> {
                    if (fError != null) {
                        win.toast("删除失败", fError, 3);
                    } else {
                        if (deletedPath.equals(data.savesCurrent)) {
                            data.savesCurrent = "";
                            data.savesCurrentTitle = "";
                        }
                        win.toast("已删除存档", save.getFileName().toString(), 1);
                        if ("instanceSetup".equals(win.currentKey)) win.refreshRight();
                    }
                });
            });
        }, true);
    }

    private List<Path> listFiles(Path dir, String... suffixes) {
        return listDir(dir, p -> {
            if (!Files.isRegularFile(p)) return false;
            String n = p.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
            for (String s : suffixes) if (n.endsWith(s)) return true;
            return false;
        });
    }

    private HBox infoRow(String name, String value) {
        Label key = Ui.label(name, 12, Theme.gray2);
        key.setMinWidth(88);
        key.setPrefWidth(88);
        Label text = Ui.label(value, 12.5, Theme.text);
        text.setWrapText(true);
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox row = new HBox(10, key, text);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private void copyScreenshotToClipboard(Path shot) {
        String name = shot.getFileName().toString();
        Threads.start("TCL-Shot-Copy", () -> {
            javafx.scene.image.Image img;
            try {
                img = new javafx.scene.image.Image(shot.toUri().toString(), 0, 0, true, true, false);
            } catch (Exception e) {
                javafx.application.Platform.runLater(() -> win.toast("无法复制截图", name, 3));
                return;
            }
            if (img.isError() || img.getWidth() <= 0 || img.getHeight() <= 0) {
                javafx.application.Platform.runLater(() -> win.toast("无法复制截图", name, 3));
                return;
            }
            javafx.application.Platform.runLater(() -> copyImageToClipboard(img, name));
        });
    }

    private void copyImageToClipboard(Image img, String name) {
        javafx.scene.input.ClipboardContent cc = new javafx.scene.input.ClipboardContent();
        cc.putImage(img);
        javafx.scene.input.Clipboard.getSystemClipboard().setContent(cc);
        win.toast("已复制图片", name, 1);
    }

    private static final java.util.LinkedHashMap<String, javafx.scene.image.Image> SCREENSHOT_CACHE =
            new java.util.LinkedHashMap<>(32, 0.75f, true);
    private static final int SCREENSHOT_CACHE_LIMIT = Resources.lowMemory() ? 16 : 32;

    private static javafx.scene.image.Image cachedScreenshot(Path p) throws java.io.IOException {
        String key = p.toAbsolutePath() + "|" + Files.getLastModifiedTime(p).toMillis();
        synchronized (SCREENSHOT_CACHE) {
            javafx.scene.image.Image hit = SCREENSHOT_CACHE.get(key);
            if (hit != null) return hit;
        }
        javafx.scene.image.Image img = new javafx.scene.image.Image(p.toUri().toString(), 170, 96, false, true, true);
        synchronized (SCREENSHOT_CACHE) {
            while (SCREENSHOT_CACHE.size() >= SCREENSHOT_CACHE_LIMIT) {
                SCREENSHOT_CACHE.remove(SCREENSHOT_CACHE.keySet().iterator().next());
            }
            SCREENSHOT_CACHE.put(key, img);
        }
        return img;
    }

    private final java.util.List<Servers.Entry> serverList = new ArrayList<>();
    // Block writes when servers.dat fails to read; an empty list must not overwrite the file.
    private boolean serverListSafe = true;

    private void saveServers() {
        if (!serverListSafe) {
            win.toast("保存服务器列表失败", "读取服务器列表失败，已阻止写入", 3);
            return;
        }
        try {
            Servers.listWrite(instanceRoot(), serverList);
        } catch (Exception e) {
            win.toast("保存服务器列表失败", e.getMessage(), 3);
        }
    }

    private void addServerDialog() {
        Dialogs.input(win, "添加服务器", "请输入服务器名称：", "新的服务器", name -> {
            if (name == null || name.trim().isEmpty()) return;
            Dialogs.input(win, "添加服务器", "请输入服务器地址（IP 或 域名，可带端口）：", "", ip -> {
                if (ip == null || ip.trim().isEmpty()) return;
                Servers.Entry e = new Servers.Entry();
                e.name = name.trim();
                e.ip = ip.trim();
                serverList.add(e);
                saveServers();
                win.refreshRight();
                win.toast("服务器已添加！", "", 1);
            });
        });
    }

    private void editServerDialog(Servers.Entry entry, Runnable refresh) {
        Dialogs.input(win, "编辑服务器", "请输入服务器名称：", entry.name, name -> {
            if (name == null || name.trim().isEmpty()) return;
            Dialogs.input(win, "编辑服务器", "请输入服务器地址（IP 或 域名，可带端口）：", entry.ip, ip -> {
                if (ip == null || ip.trim().isEmpty()) return;
                entry.name = name.trim();
                entry.ip = ip.trim();
                saveServers();
                refresh.run();
                win.toast("服务器信息已更新！", "", 1);
            });
        });
    }

    private void launchToServer(Servers.Entry entry) {
        if (entry.ip == null || entry.ip.trim().isEmpty()) {
            win.toast("这个服务器没有填写地址。", "", 3);
            return;
        }
        win.launchGame(entry.ip.trim());
    }

    static void shutdownPools() {
        SAVE_PATCH_POOL.shutdown();
    }

    private javafx.scene.image.Image decodeIcon(String icon) {
        if (icon == null || icon.isEmpty()) return null;
        try {
            String base64 = icon;
            int comma = base64.indexOf(',');
            if (comma >= 0) base64 = base64.substring(comma + 1);
            byte[] buffer = Base64Safe.decode(base64);
            javafx.scene.image.Image img = new javafx.scene.image.Image(
                    new java.io.ByteArrayInputStream(buffer));
            if (img.isError()) return null;
            return img;
        } catch (Exception e) {
            return null;
        }
    }

    private void buildCompManifest(VBox page) {
        header(page, "整合包清单", "显示实例目录中整合包的组件清单，绿色表示文件已存在。");
        Path packPath = null;
        for (String candidate : new String[]{"原始整合包.mrpack", "原始整合包.zip"}) {
            Path p = instanceRoot().resolve(candidate);
            if (Files.isRegularFile(p)) {
                packPath = p;
                break;
            }
        }
        if (packPath == null) {
            try (var stream = Files.list(instanceRoot())) {
                packPath = stream.filter(p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".mrpack"))
                        .findFirst().orElse(null);
            } catch (Exception ignored) {
            }
        }
        if (packPath == null || !Files.isRegularFile(packPath)) {
            Ui.Card card = addCard(page, "清单");
            card.add(Ui.label("实例目录无 .mrpack，放入原包可查看清单。", 12.5, Theme.gray2));
            card.add(Ui.button("打开实例文件夹", Ui.BTN_NORMAL, () -> openFolder(instanceRoot().toString())));
            return;
        }
        final Path scanPack = packPath;
        Threads.start("TCL-CompScan", () -> {
            java.util.Map<String, byte[]> entries = new java.util.LinkedHashMap<>();
            String error = null;
            try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(Files.newInputStream(scanPack))) {
                java.util.zip.ZipEntry e;
                while ((e = zip.getNextEntry()) != null) {
                    if (e.isDirectory()) continue;
                    String entryName = e.getName().replace('\\', '/');
                    if (entryName.equals("modrinth.index.json") || entryName.equals("manifest.json")) {
                        entries.put(entryName, Io.read(zip, PACK_JSON_MAX));
                    }
                    if (entries.size() == 2) break;
                }
            } catch (Exception ex) {
                error = ex.getMessage();
            }
            final byte[] modrinthBytes = entries.get("modrinth.index.json");
            final byte[] curseBytes = entries.get("manifest.json");
            final String fError = error;
            javafx.application.Platform.runLater(() -> {
                if (fError != null) {
                    Ui.Card card = addCard(page, "读取失败");
                    card.add(Ui.label(Lang.tf("读取失败：%s", fError), 13, Theme.gray2));
                    return;
                }
                if (scanPack.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".mrpack")) {
                    buildCompManifestModrinth(page, scanPack, modrinthBytes);
                } else {
                    buildCompManifestCurseForge(page, scanPack, curseBytes);
                }
            });
        });
    }

    private void buildCompManifestModrinth(VBox page, Path packPath, byte[] indexBytes) {
        if (indexBytes == null) {
            Ui.Card card = addCard(page, "提示");
            card.add(Ui.label("整合包内缺少 modrinth.index.json。", 13, Theme.gray2));
            return;
        }
        java.util.Map<String, Object> json = Json.obj(Json.parse(new String(indexBytes, StandardCharsets.UTF_8)));
        String name = Json.str(json, "name", packPath.getFileName().toString());
        String versionId = Json.str(json, "versionId", "");
        java.util.Map<String, Object> deps = Json.obj(json.get("dependencies"));
        String mc = Json.str(deps, "minecraft", "");
        StringBuilder loader = new StringBuilder();
        for (String k : deps.keySet()) {
            if (!k.equals("minecraft")) loader.append(" ").append(k).append(" ").append(Json.str(deps, k, ""));
        }
        Ui.Card head = addCard(page, name);
        head.add(Ui.label(Lang.t("Modrinth 整合包 · 版本 ") + versionId + " · Minecraft " + mc + loader, 13, Theme.gray2));
        List<Object> files = Json.arr(json.get("files"));
        Ui.Card list = addCard(page, Lang.tf("共 %d 个文件，颜色深表示已存在：", files.size()));
        for (Object o : files) {
            java.util.Map<String, Object> item = Json.obj(o);
            String relativePath = Json.str(item, "path", "");
            if (relativePath.isEmpty()) continue;
            long size = (long) Json.num(item, "fileSize", 0);
            List<Object> downloads = Json.arr(item.get("downloads"));
            String url = downloads.isEmpty() ? null : String.valueOf(downloads.get(0));
            compManifestRow(list, relativePath, size, url);
        }
    }

    private void buildCompManifestCurseForge(VBox page, Path packPath, byte[] manifestBytes) {
        if (manifestBytes == null) {
            Ui.Card card = addCard(page, "提示");
            card.add(Ui.label("整合包内缺少 manifest.json。", 13, Theme.gray2));
            return;
        }
        java.util.Map<String, Object> json = Json.obj(Json.parse(new String(manifestBytes, StandardCharsets.UTF_8)));
        String name = Json.str(json, "name", packPath.getFileName().toString());
        java.util.Map<String, Object> mc = Json.obj(json.get("minecraft"));
        Ui.Card head = addCard(page, name);
        head.add(Ui.label(Lang.t("CurseForge 整合包 · 版本 ") + Json.str(json, "version", "")
                + Lang.t(" · 作者 ") + Json.str(json, "author", "")
                + " · Minecraft " + Json.str(mc, "version", ""), 13, Theme.gray2));
        List<Object> files = Json.arr(json.get("files"));
        Ui.Card list = addCard(page, Lang.tf("共 %d 个文件（CurseForge 仅记录项目与文件 ID）：", files.size()));
        for (Object o : files) {
            java.util.Map<String, Object> item = Json.obj(o);
            String row = "project " + Json.str(item, "projectID", "") + " / file " + Json.str(item, "fileID", "");
            compManifestRow(list, row, 0, null);
        }
    }

    private void compManifestRow(Ui.Card list, String relativePath, long size, String url) {
        Path root = instanceRoot().toAbsolutePath().normalize();
        Path target = root.resolve(relativePath.replace('/', java.io.File.separatorChar)).normalize();
        if (!target.startsWith(root)) {
            Ui.ListItem bad = new Ui.ListItem(Theme.icon("file-x", 15, Theme.gray4),
                    relativePath, null, 40);
            bad.title.setTextFill(Theme.gray4);
            bad.info.setText(Lang.t("路径不合法"));
            bad.info.setVisible(true);
            bad.info.setManaged(true);
            list.add(bad);
            return;
        }
        boolean exists = Files.isRegularFile(target);
        Ui.ListItem row = new Ui.ListItem(Theme.icon(exists ? "file-check" : "file-x", 15,
                exists ? Theme.text : Theme.gray4), relativePath, null, 40);
        row.title.setTextFill(exists ? Theme.text : Theme.gray4);
        String info = (size > 0 ? (size / 1024) + " KB · " : "") + (exists ? Lang.t("已存在") : Lang.t("缺失"));
        row.info.setText(info);
        row.info.setVisible(true);
        row.info.setManaged(true);
        if (!exists && url != null && !url.isEmpty()) {
            StackPane download = Ui.button("下载", Ui.BTN_NORMAL, () -> compManifestDownload(url, target));
            row.addAction(download);
        }
        list.add(row);
    }

    private void compManifestDownload(String url, Path target) {
        compManifestDownload(url, target, false);
    }

    private void compManifestDownload(String url, Path target, boolean confirmed) {
        if (!confirmed) {
            String lower = url.toLowerCase(java.util.Locale.ROOT);
            if (!lower.startsWith("https://")) {
                Dialogs.confirm(win, "不安全的下载地址",
                        // Keys are whole sentences; concatenated fragments miss the table
                        Lang.t(lower.startsWith("http://")
                                ? "下载地址为 http，内容可能被篡改。\n\n仍要下载？"
                                : "下载地址非 https，内容可能被篡改。\n\n仍要下载？"),
                        () -> compManifestDownload(url, target, true));
                return;
            }
        }
        Tasks.Task task = new Tasks.Task("下载整合包资源 " + target.getFileName());
        task.subs.add(new Tasks.SubTask("下载文件"));
        Tasks.INSTANCE.add(task);
        win.toast("开始下载", target.getFileName().toString(), 0);
        Threads.start("TCL-CompDownload", () -> {
            try {
                Files.createDirectories(target.getParent());
                Downloader.downloadFileTo(p -> task.progress = p, url, target, target.getFileName().toString());
                task.subs.get(0).state = Tasks.State.DONE;
Tasks.finish(task, Tasks.State.DONE);
                task.progress = 1;
                javafx.application.Platform.runLater(() -> {
                    win.toast(Lang.t("下载完成：") + target.getFileName(), "", 1);
                    win.openSetup("complist");
                });
            } catch (Exception e) {
                task.subs.get(0).state = Tasks.State.FAILED;
                task.error = e.getMessage() == null ? "下载失败" : e.getMessage();
Tasks.finish(task, task.canceled ? Tasks.State.CANCELED : Tasks.State.FAILED);
                javafx.application.Platform.runLater(() ->
                        win.toast(Lang.t("下载失败：") + target.getFileName(), e.getMessage(), 3));
            } finally {
            }
        });
    }

    private ComboBox<String> jijCombo;
    private Label jijTip;
    private VBox jijList;
    private StackPane jijExportAll;
    private Path jijCurrentMod;

    private void buildJarInJar(VBox page) {
        header(page, "嵌套依赖", "查看 Mod 内嵌的 Jar-in-Jar 依赖，可单独导出。");
        Path mods = instanceRoot().resolve("mods");
        List<Path> modJars = new ArrayList<>();
        if (Files.isDirectory(mods)) {
            try (var stream = Files.list(mods)) {
                stream.filter(p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".jar"))
                        .limit(10000).forEach(modJars::add);
                modJars.sort(java.util.Comparator.comparing(p -> p.getFileName().toString()));
            } catch (Exception ignored) {
            }
        }
        var actions = Ui.buttonRow(10);
        actions.getChildren().add(Ui.button("刷新", Ui.BTN_NORMAL, () -> win.openSetup("jarinjar")));
        page.getChildren().add(actions);
        VBox.setMargin(actions, new Insets(0, 0, 10, 0));
        if (modJars.isEmpty()) {
            Ui.Card card = addCard(page, "提示");
            card.add(Ui.label("mods 空的～ Jar-in-Jar 在 META-INF/jars/", 12.5, Theme.gray2));
            return;
        }
        Ui.Card picker = addCard(page, "选择 Mod");
        String[] modNames = new String[modJars.size()];
        for (int i = 0; i < modJars.size(); i++) modNames[i] = modJars.get(i).getFileName().toString();
        // Ui.combo selects item 0 before the listener is attached.
        jijCombo = Ui.combo(modNames, 0);
        jijCombo.setPrefWidth(340);
        jijCombo.setOnAction(e -> {
            int idx = jijCombo.getSelectionModel().getSelectedIndex();
            jijCurrentMod = idx >= 0 && idx < modJars.size() ? modJars.get(idx) : null;
            jijLoadJars();
        });
        picker.add(jijCombo);
        jijTip = Ui.label("请选择一个 Mod。", 12.5, Theme.gray2);
        page.getChildren().add(jijTip);
        jijList = new VBox(8);
        page.getChildren().add(jijList);
        jijExportAll = Ui.button("导出全部内嵌依赖", Ui.BTN_HIGHLIGHT, this::jijExportAll);
        jijExportAll.setVisible(false);
        page.getChildren().add(jijExportAll);
        jijCurrentMod = modJars.get(0);
        jijLoadJars();
    }

    private void jijLoadJars() {
        jijList.getChildren().clear();
        jijExportAll.setVisible(false);
        if (jijCurrentMod == null || !Files.isRegularFile(jijCurrentMod)) {
            jijTip.setText(Lang.t("请选择一个 Mod。"));
            return;
        }
        Path modPath = jijCurrentMod;
        jijTip.setText(Lang.t("正在读取…"));
        Threads.start("TCL-JarInJar", () -> {
            List<String[]> jars = new ArrayList<>();
            String error = null;
            try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(Files.newInputStream(modPath))) {
                java.util.zip.ZipEntry e;
                int scanned = 0;
                while ((e = zip.getNextEntry()) != null) {
                    if (++scanned > 4096) throw new java.io.IOException("Mod 内条目过多");
                    String n = e.getName();
                    if (!n.startsWith("META-INF/jars/") || !n.endsWith(".jar")) continue;
                    String[] info = jijReadNestedInfo(zip);
                    jars.add(new String[]{n, String.valueOf(e.getSize()), info[0], info[1]});
                }
            } catch (Exception ex) {
                error = ex.getMessage();
            }
            List<String[]> fJars = jars;
            String fError = error;
            javafx.application.Platform.runLater(() -> jijApplyJars(modPath, fError, fJars));
        });
    }

    // Read fabric.mod.json from nested jars via the parent stream without loading whole jars or closing the parent
    private static String[] jijReadNestedInfo(java.io.InputStream raw) {
        java.io.InputStream nonClosing = new java.io.FilterInputStream(raw) {
            @Override
            public void close() {
            }
        };
        try (java.util.zip.ZipInputStream nested = new java.util.zip.ZipInputStream(nonClosing)) {
            java.util.zip.ZipEntry e;
            int scanned = 0;
            while ((e = nested.getNextEntry()) != null) {
                if (++scanned > 4096) break;
                if (!e.getName().equals("fabric.mod.json")) continue;
                if (e.getSize() > MOD_META_MAX) return new String[]{"", ""};
                java.util.Map<String, Object> json = Json.obj(Json.parse(
                        new String(Io.read(nested, MOD_META_MAX), StandardCharsets.UTF_8)));
                String name = Json.str(json, "name", "");
                if (name.isEmpty()) name = Json.str(json, "id", "");
                return new String[]{name, Json.str(json, "version", "")};
            }
        } catch (Exception ignored) {
        }
        return new String[]{"", ""};
    }

    private void jijApplyJars(Path modPath, String error, List<String[]> jars) {
        // Compare the entry to reject stale results
        if (modPath != jijCurrentMod) return;
        if (error != null) {
            jijTip.setText(Lang.t("读取失败：") + error);
            return;
        }
        if (jars.isEmpty()) {
            jijTip.setText(Lang.t("该 Mod 不包含内嵌依赖（Jar-in-Jar）。"));
            return;
        }
        jijTip.setText(Lang.tf("共找到 %d 个内嵌依赖：", jars.size()));
        for (String[] jar : jars) {
            String entryName = jar[0];
            long size;
            try {
                size = Long.parseLong(jar[1]);
            } catch (Exception e) {
                size = 0;
            }
            String display = jar[2].isEmpty() ? entryName.substring(entryName.lastIndexOf('/') + 1) : jar[2];
            String sub = entryName.substring(entryName.lastIndexOf('/') + 1) + " · " + (size / 1024) + " KB"
                    + (jar[3].isEmpty() ? "" : " · v" + jar[3]);
            Ui.Card card = Ui.card(null);
            HBox layout = new HBox(10);
            layout.setPadding(new Insets(10, 15, 10, 15));
            layout.setAlignment(Pos.CENTER_LEFT);
            VBox text = new VBox(3);
            Label t = Ui.semi(display, 13, Theme.text);
            t.setMaxWidth(Double.MAX_VALUE);
            Label info = Ui.label(sub, 11, Theme.gray2);
            info.setOpacity(0.65);
            text.getChildren().addAll(t, info);
            HBox.setHgrow(text, Priority.ALWAYS);
            layout.getChildren().addAll(text,
                    Ui.button("导出", Ui.BTN_NORMAL, () -> jijExportEntry(modPath, entryName)));
            card.add(layout);
            jijList.getChildren().add(card);
        }
        jijExportAll.setVisible(true);
    }

    private static Path jijTarget(Path folder, String entryName) throws java.io.IOException {
        Path base = folder.toAbsolutePath().normalize();
        String leaf = entryName.substring(entryName.lastIndexOf('/') + 1).replace('\\', '/');
        Path target = base.resolve(leaf).normalize();
        if (leaf.isEmpty() || !target.startsWith(base) || target.equals(base)) {
            throw new java.io.IOException("内嵌依赖文件名不合法");
        }
        Files.createDirectories(base);
        return target;
    }

    private void jijExportEntry(Path modPath, String entryName) {
        Threads.start("TCL-JiJ-Export", () -> {
            String error = null;
            Path folder = null;
            boolean found = false;
            long total = 0;
            try {
                folder = jijExportFolder(modPath);
                try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(Files.newInputStream(modPath))) {
                    java.util.zip.ZipEntry e;
                    while ((e = zip.getNextEntry()) != null) {
                        if (!e.getName().equals(entryName)) continue;
                        found = true;
                        if (e.getSize() > JIJ_EXPORT_ENTRY_MAX) throw new java.io.IOException("内嵌依赖过大");
                        Path target = jijTarget(folder, entryName);
                        try (java.io.OutputStream out = Files.newOutputStream(target,
                                java.nio.file.StandardOpenOption.CREATE_NEW)) {
                            total += Io.copy(zip, out, JIJ_EXPORT_TOTAL_MAX - total);
                        }
                        break;
                    }
                }
            } catch (Exception ex) {
                error = ex.getMessage();
            }
            final Path fFolder = folder;
            final boolean fFound = found;
            final String fError = error;
            javafx.application.Platform.runLater(() -> {
                if (fError != null) {
                    win.toast("导出内嵌依赖失败", fError, 3);
                    return;
                }
                if (!fFound) {
                    win.toast("导出失败：条目已不存在。", "", 3);
                    return;
                }
                win.toast(Lang.t("已导出：") + entryName.substring(entryName.lastIndexOf('/') + 1), "", 1);
                openFolder(fFolder.toString());
            });
        });
    }

    private void jijExportAll() {
        if (jijCurrentMod == null) return;
        final Path modPath = jijCurrentMod;
        Threads.start("TCL-JiJ-ExportAll", () -> {
            String error = null;
            Path folder = null;
            int count = 0;
            long total = 0;
            try {
                folder = jijExportFolder(modPath);
                try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(Files.newInputStream(modPath))) {
                    java.util.zip.ZipEntry e;
                    int scanned = 0;
                    while ((e = zip.getNextEntry()) != null) {
                        if (++scanned > 4096) throw new java.io.IOException("Mod 内条目过多");
                        if (!e.getName().startsWith("META-INF/jars/") || !e.getName().endsWith(".jar")) continue;
                        if (e.getSize() > JIJ_EXPORT_ENTRY_MAX) throw new java.io.IOException("内嵌依赖过大");
                        Path target = jijTarget(folder, e.getName());
                        try (java.io.OutputStream out = Files.newOutputStream(target,
                                java.nio.file.StandardOpenOption.CREATE_NEW)) {
                            total += Io.copy(zip, out, JIJ_EXPORT_TOTAL_MAX - total);
                        }
                        count++;
                    }
                }
            } catch (Exception ex) {
                error = ex.getMessage();
            }
            final Path fFolder = folder;
            final int fCount = count;
            final String fError = error;
            javafx.application.Platform.runLater(() -> {
                if (fError != null) {
                    win.toast("导出全部内嵌依赖失败", fError, 3);
                    return;
                }
                win.toast(Lang.tf("已导出 %d 个内嵌依赖！", fCount), "", 1);
                openFolder(fFolder.toString());
            });
        });
    }

    private Path jijExportFolder(Path modPath) throws Exception {
        Path folder = modPath.getParent().resolve("JiJ导出")
                .resolve(modPath.getFileName().toString().replaceAll("\\.jar$", ""));
        Files.createDirectories(folder);
        return folder;
    }

    private static String safeCopyName(String raw) {
        String value = raw == null ? "实例" : raw.trim();
        for (char c : "\\/:*?\"<>|".toCharArray()) value = value.replace(c, '_');
        StringBuilder clean = new StringBuilder(value.length());
        for (char c : value.toCharArray()) clean.append(c < 32 || c == 127 ? '_' : c);
        value = clean.toString().trim();
        if (value.isEmpty() || value.equals(".") || value.equals("..")) return "实例";
        if (value.length() > 48) value = value.substring(0, 48);
        while (value.endsWith(".") || value.endsWith(" ")) value = value.substring(0, value.length() - 1);
        String upper = value.toUpperCase(java.util.Locale.ROOT);
        if (value.isEmpty() || upper.matches("CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]")) return "实例";
        return value;
    }

    private void copyInstance() {
        Data.Instance ins = data.instance();
        if (ins == null) return;
        String stem = safeCopyName(ins.name);
        String name = stem + "-副本";
        int n = 2;
        while (true) {
            boolean exists = false;
            for (Data.Instance i : data.instances) if (i.name.equals(name)) exists = true;
            if (!exists) break;
            name = stem + "-副本" + (n++);
        }
        final String copyName = name;
        Path base = baseRoot();
        Path versions = base.resolve("versions").normalize();
        Path srcRoot = versions.resolve(ins.version == null ? "" : ins.version).normalize();
        if (srcRoot.equals(versions) || !srcRoot.startsWith(versions)) {
            win.toast("复制失败", Lang.t("版本目录不合法。"), 3);
            return;
        }
        Path newFolder = versions.resolve(copyName).normalize();
        if (!newFolder.startsWith(versions) || newFolder.equals(versions)) {
            win.toast("复制失败", Lang.t("名称不合法。"), 3);
            return;
        }
        boolean isolated = Isolation.on(ins);
        if (!Files.isDirectory(srcRoot)) {
            win.toast("复制失败", Lang.t("版本目录不存在：") + srcRoot, 3);
            return;
        }
        if (Files.isSymbolicLink(srcRoot)) {
            win.toast("复制失败", "版本目录是符号链接。", 3);
            return;
        }
        if (Files.isSymbolicLink(newFolder) || Files.exists(newFolder)) {
            win.toast("复制失败", Lang.t("已存在同名版本目录：") + copyName, 3);
            return;
        }
        Tasks.Task task = new Tasks.Task("复制实例 · " + ins.name);
        task.subs.add(new Tasks.SubTask("复制文件"));
        Tasks.INSTANCE.add(task);
        win.toast("正在复制实例", name, 0);
        Threads.start("TCL-InstanceCopy", () -> {
            boolean created = false;
            try {
                Files.createDirectories(newFolder);
                created = true;
                long totalFiles;
                try (var stream = Files.walk(srcRoot)) {
                    totalFiles = stream.filter(p -> !Files.isSymbolicLink(p)).filter(Files::isRegularFile).count();
                }
                task.remainingFiles = (int) Math.min(Integer.MAX_VALUE, totalFiles);
                long copied = 0;
                try (var stream = Files.walk(srcRoot)) {
                    var it = stream.filter(p -> !Files.isSymbolicLink(p)).filter(Files::isRegularFile).iterator();
                    while (it.hasNext()) {
                        Path f = it.next();
                        if (task.canceled) throw new Exception(Lang.t("已取消"));
                        Path dest = newFolder.resolve(srcRoot.relativize(f).toString());
                        Files.createDirectories(dest.getParent());
                        Files.copy(f, dest, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        copied++;
                        task.progress = totalFiles > 0 ? copied / (double) totalFiles : 1;
                        task.stage = "正在复制 " + copied + " / " + totalFiles;
                    }
                }
                PageInstance.rewriteVersionJson(newFolder, ins.version, copyName);
                javafx.application.Platform.runLater(() -> {
                    Data.Instance copy = new Data.Instance(copyName, copyName, InstanceMeta.loader(ins), ins.loaderVersion,
                            ins.description, ins.icon, System.currentTimeMillis(), false, base.toString(),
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
Tasks.finish(task, Tasks.State.DONE);
                    task.progress = 1;
                    task.stage = "复制完成";
                    win.toast("已复制实例", copy.name, 1);
                    win.openPage("instance", true);
                });
            } catch (Exception e) {
                if (created) Io.deleteTree(newFolder);
Tasks.finish(task, task.canceled ? Tasks.State.CANCELED : Tasks.State.FAILED);
                task.stage = e.getMessage() == null ? "复制失败" : e.getMessage();
                javafx.application.Platform.runLater(() -> win.toast("复制失败", task.stage, 3));
            }
        });
    }

    private record ExportOptions(String name, String version, String author, String description,
                                 boolean modrinth, boolean includeLauncher, boolean includeCustom,
                                 boolean dontCheckHosted) {
    }

    private static final String[] EXPORT_EXCLUDES = {
            "!*.log", "!*.dat_old", "!*.old", "!*.BakaCoreInfo", "!log4j2.xml",
            "!.DS_Store", "!*.DS_Store", "!desktop.ini", "!Thumbs.db", "!._*"};

    private String exportConfiguredName = "";
    private String exportConfiguredVersion = "";
    private String exportConfiguredAuthor = "";
    private String exportConfiguredDescription = "";
    private String exportConfiguredPackPath = null;
    private TextField exportNameField;
    private TextField exportVersionField;
    private TextField exportAuthorField;
    private TextField exportDescriptionField;
    private ExportFileTree exportTree;
    private String exportTreeKey = "";
    private java.util.Set<String> exportSelection = null;
    private boolean exportModrinth = false;

    private String defaultExportAuthor() {
        Data.Account account = data.account();
        if (account != null && account.name != null && !account.name.isBlank()) {
            return account.name.trim();
        }
        return Lang.t("TCraftLauncher 开发组");
    }

    private void buildExport(VBox page) {
        Data.Instance ins = data.instance();
        if (ins == null) return;
        String defaultAuthor = defaultExportAuthor();
        if (exportConfiguredAuthor == null || exportConfiguredAuthor.isBlank()) {
            exportConfiguredAuthor = defaultAuthor;
        }
        header(page, "导出", "把当前实例打包成整合包，可选择要包含的文件与文件夹。");
        Path game = instanceRoot();
        String treeKey = game.toAbsolutePath().normalize().toString();
        if (!treeKey.equals(exportTreeKey)) {
            exportTreeKey = treeKey;
            exportSelection = null;
        }

        TextField name = Ui.field("");
        name.setPromptText(ins.name);
        name.setMaxWidth(280);
        name.setText(exportConfiguredName);
        TextField version = Ui.field("");
        version.setPromptText("1.0.0");
        version.setMaxWidth(280);
        version.setText(exportConfiguredVersion);
        TextField author = Ui.field("");
        author.setPromptText(defaultAuthor);
        author.setMaxWidth(280);
        author.setText(exportConfiguredAuthor);
        TextField description = Ui.field("");
        description.setMaxWidth(420);
        description.setText(exportConfiguredDescription);
        exportNameField = name;
        exportVersionField = version;
        exportAuthorField = author;
        exportDescriptionField = description;
        name.textProperty().addListener((o, a, b) -> exportConfiguredName = b == null ? "" : b);
        version.textProperty().addListener((o, a, b) -> exportConfiguredVersion = b == null ? "" : b);
        author.textProperty().addListener((o, a, b) -> exportConfiguredAuthor = b == null ? "" : b);
        description.textProperty().addListener((o, a, b) -> exportConfiguredDescription = b == null ? "" : b);
        Ui.Card meta = addCard(page, "整合包信息");
        meta.add(Ui.settingRow("名称", name), Ui.settingRow("作者", author),
                Ui.settingRow("版本号", version), Ui.settingRow("整合包描述", description));

        Ui.Card fmt = addCard(page, "导出格式");
        Ui.Check modrinth = Ui.checkBox("导出为 Modrinth 格式（.mrpack，大文件联网引用）", exportModrinth);
        modrinth.setOnAction(() -> exportModrinth = modrinth.isSelected());
        fmt.add(modrinth);
        Label modrinthHint = Ui.label("未勾选时导出通用整合包（.zip）：内含清单文件，保留游戏版本与加载器信息，可被其他启动器导入。",
                12, Theme.gray2);
        modrinthHint.setWrapText(true);
        fmt.add(modrinthHint);

        Ui.Card options = addCard(page, "导出内容列表");
        if (exportRulesOverride != null) {
            exportTree = null;
            options.add(Ui.label(Lang.tf("导出内容列表：从配置文件中读取（%d 行）。", exportRulesOverride.size()),
                    12.5, Theme.gray2));
        } else {
            ExportFileTree[] treeHolder = new ExportFileTree[1];
            treeHolder[0] = new ExportFileTree(game, ins.version, exportSelection, () -> {
                if (treeHolder[0] != null) exportSelection = treeHolder[0].selectedFiles();
            });
            exportTree = treeHolder[0];
            options.add(exportTree.node());
        }

        Ui.Card adv = addCard(page, "高级选项");
        Ui.Check includeLauncher = Ui.checkBox("携带启动器（打包启动脚本与资源文件）", exportIncludeLauncher);
        adv.add(includeLauncher);
        Ui.Check includeCustom = Ui.checkBox("携带启动器个性化（背景图片/视频/音乐等）", exportIncludeLauncherCustom);
        includeCustom.setOnAction(() -> exportIncludeLauncherCustom = includeCustom.isSelected());
        adv.add(includeCustom);
        // Launcher files only apply to the zip format, and personalization requires the launcher bundle
        Runnable syncLauncher = () -> {
            boolean mr = exportModrinth;
            includeLauncher.setDisable(mr);
            includeLauncher.setOpacity(mr ? 0.55 : 1);
            boolean customOn = !mr && exportIncludeLauncher;
            includeCustom.setDisable(!customOn);
            includeCustom.setOpacity(customOn ? 1 : 0.55);
        };
        modrinth.setOnAction(() -> {
            exportModrinth = modrinth.isSelected();
            syncLauncher.run();
        });
        includeLauncher.setOnAction(() -> {
            exportIncludeLauncher = includeLauncher.isSelected();
            syncLauncher.run();
        });
        syncLauncher.run();
        Ui.Check dontCheck = Ui.checkBox("直接打包资源文件（不联网查托管 / 二次分发可能违规）", exportDontCheckHosted);
        dontCheck.setOnAction(() -> exportDontCheckHosted = dontCheck.isSelected());
        adv.add(dontCheck);
        HBox configActions = new HBox(10);
        configActions.getChildren().addAll(
                Ui.button("导出配置", Ui.BTN_NORMAL, this::exportExportConfig),
                Ui.button("导入配置", Ui.BTN_NORMAL, this::importExportConfig),
                Ui.button("取消配置覆盖", Ui.BTN_NORMAL, this::cancelExportOverride));
        ((StackPane) configActions.getChildren().get(2)).setDisable(exportRulesOverride == null);
        adv.add(configActions);

        var actions = Ui.buttonRow(10);
        actions.getChildren().addAll(
                Ui.button("开始导出", Ui.BTN_HIGHLIGHT, () -> startExport(name, version)),
                Ui.button("打开实例目录", Ui.BTN_NORMAL, () -> openFolder(game.toString())));
        page.getChildren().add(actions);
    }

    private boolean hasModLoader(Data.Instance ins) {
        if (ins == null) return false;
        String loader = InstanceMeta.loader(ins);
        if ("Forge".equals(loader) || "NeoForge".equals(loader) || "Fabric".equals(loader)
                || "Quilt".equals(loader) || "LegacyFabric".equals(loader)) {
            return true;
        }
        String v = versionJsonBase(ins).toLowerCase(java.util.Locale.ROOT);
        String raw = ins.version == null ? "" : ins.version.toLowerCase(java.util.Locale.ROOT);
        if (raw.contains("-forge") || raw.contains("-fabric") || raw.contains("fabric-loader-")
                || raw.contains("-neoforge") || raw.contains("-quilt") || raw.contains("quilt-loader-")
                || v.contains("-forge") || v.contains("fabric-loader-") || v.contains("-neoforge")
                || v.contains("quilt-loader-")) {
            return true;
        }
        Path mods = Isolation.run(ins).resolve("mods");
        if (!Files.isDirectory(mods)) return false;
        try (var stream = Files.list(mods)) {
            return stream.anyMatch(Files::isRegularFile);
        } catch (Exception ignored) {
            return false;
        }
    }

    private static String globToRegex(String pattern) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '\\' && i + 1 < pattern.length()) {
                sb.append(java.util.regex.Pattern.quote(String.valueOf(pattern.charAt(++i))));
                continue;
            }
            switch (c) {
                case '*' -> sb.append(".*");
                case '?' -> sb.append('.');
                case '.', '(', ')', '[', ']', '{', '}', '+', '^', '$', '|', '\\' -> sb.append('\\').append(c);
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String globEscape(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c == '*' || c == '?' || c == '[' || c == ']' || c == '\\') sb.append('\\');
            sb.append(c);
        }
        return sb.toString();
    }

    private static boolean matchesRules(java.util.List<String> rules, String relativePath) {
        boolean keep = false;
        String lower = relativePath.toLowerCase(java.util.Locale.ROOT);
        for (String rule : rules) {
            String r = rule.trim().toLowerCase(java.util.Locale.ROOT);
            if (r.isEmpty() || r.startsWith("#")) continue;
            boolean revert = r.startsWith("!");
            if (revert) r = r.substring(1);
            // Folder rules match by prefix
            String pattern = r.endsWith("/") ? globToRegex(r) + ".*" : globToRegex(r);
            if (lower.matches(pattern)) keep = !revert;
        }
        return keep;
    }

    private void startExport(TextField nameField, TextField versionField) {
        startExport(nameField, versionField, exportRulesOverride != null ? exportRulesOverride : null, false);
    }

    private void startExport(TextField nameField, TextField versionField, java.util.List<String> ruleOverride, boolean startExportBypass) {
        Data.Instance ins = data.instance();
        if (ins == null) return;
        String packName = nameField.getText() == null || nameField.getText().trim().isEmpty()
                ? (nameField.getPromptText() == null ? ins.name : nameField.getPromptText()) : nameField.getText().trim();
        String packVersion = versionField.getText() == null || versionField.getText().trim().isEmpty()
                ? "1.0.0" : versionField.getText().trim();
        String packAuthor = exportAuthorField == null || exportAuthorField.getText() == null
                || exportAuthorField.getText().trim().isEmpty()
                ? defaultExportAuthor() : exportAuthorField.getText().trim();
        String packDescription = exportDescriptionField == null || exportDescriptionField.getText() == null
                ? "" : exportDescriptionField.getText().trim();
        Path game = instanceRoot();

        final boolean ruleMode = ruleOverride != null;
        final java.util.List<String> effRules = buildExportRules(ruleOverride);
        final java.util.Set<String> pickedFiles = ruleMode ? null
                : (exportTree != null ? exportTree.selectedFiles() : new java.util.LinkedHashSet<>());
        if (!ruleMode && (pickedFiles == null || pickedFiles.isEmpty())
                && !(exportIncludeLauncher && !exportModrinth)) {
            win.toast("请选择要导出的内容", "在文件列表中勾选至少一个文件或文件夹。", 2);
            return;
        }

        java.io.File target = chooseExportTarget(nameField, versionField, packName, packVersion,
                ruleOverride, startExportBypass);
        if (target == null) return;

        if (!EXPORTING.compareAndSet(false, true)) {
            win.toast("已有导出任务", "请等待当前导出结束", 2);
            return;
        }
        // Snapshot every option on the FX thread so later clicks cannot change an export in progress
        boolean snapModrinth = exportModrinth;
        boolean snapIncludeLauncher = exportIncludeLauncher && !snapModrinth;
        boolean snapIncludeCustom = exportIncludeLauncherCustom && snapIncludeLauncher;
        ExportOptions opt = new ExportOptions(packName, packVersion, packAuthor, packDescription,
                snapModrinth, snapIncludeLauncher, snapIncludeCustom, exportDontCheckHosted);

        Tasks.Task task = new Tasks.Task("导出整合包：" + packName);
        task.subs.add(new Tasks.SubTask("复制导出内容"));
        task.subs.add(new Tasks.SubTask("联网查询文件信息"));
        task.subs.add(new Tasks.SubTask("生成压缩包"));
        Tasks.INSTANCE.add(task);
        win.toast("开始导出", packName, 0);

        final java.io.File fTarget = target;
        task.pendingText = "打开所在文件夹";
        Path targetParent = fTarget.toPath().toAbsolutePath().getParent();
        task.pendingAction = () -> {
            if (targetParent != null) Shell.openFolder(targetParent.toString());
        };
        Threads.start("TCL-Export", () -> {
            Path cache = null;
            final Path partialZip = fTarget.toPath().resolveSibling(fTarget.getName() + "."
                    + java.util.UUID.randomUUID().toString().substring(0, 8) + ".part");
            try {
                cache = Files.createTempDirectory("tcl-export-");
                Path overrides = cache.resolve("modpack").resolve("overrides");
                Files.createDirectories(overrides);
                boolean lookupHosted = opt.modrinth() && !opt.dontCheckHosted();
                java.util.List<Path> hostedCandidates = copyExportPayload(game, overrides, effRules, pickedFiles, task, lookupHosted);

                java.util.Map<Path, String> downloadUrls;
                if (lookupHosted) {
                    downloadUrls = resolveHostedDownloads(hostedCandidates, task);
                } else {
                    task.subs.get(1).state = Tasks.State.DONE;
                    downloadUrls = new java.util.LinkedHashMap<>();
                    if (opt.dontCheckHosted()) {
                        data.launchLog("导出：已选择直接打包资源文件，跳过联网托管查询");
                    }
                }

                Path payloadRoot = cache.resolve("modpack");
                if (!opt.modrinth()) copyExtraFiles(payloadRoot);
                if (opt.includeLauncher()) packLauncherFiles(payloadRoot);
                if (opt.includeCustom()) packLauncherCustom(payloadRoot);

                task.subs.get(2).state = Tasks.State.RUNNING;
                writeExportManifest(cache, overrides, downloadUrls, ins, opt);

                Path packRoot = cache.resolve("modpack");
                writeExportArchive(packRoot, partialZip, fTarget.toPath(), task);
                task.subs.get(2).state = Tasks.State.DONE;
                Plugins.emit(LauncherEvents.INSTANCE_EXPORT,
                        "name", ins.name == null ? "" : ins.name,
                        "version", ins.version == null ? "" : ins.version,
                        "path", fTarget.getAbsolutePath(),
                        "format", opt.modrinth() ? "mrpack" : "zip");
Tasks.finish(task, Tasks.State.DONE);
                task.progress = 1;
                javafx.application.Platform.runLater(() -> {
                    win.toast("导出完成", fTarget.getName(), 1);
                    if (targetParent != null) Shell.openFolder(targetParent.toString());
                });
            } catch (Throwable e) {
                try { Files.deleteIfExists(partialZip); } catch (Exception ignored) {
                    // A temp delete failure must not affect the generated archive
                }
                task.subs.forEach(sub -> {
                    if (sub.state == Tasks.State.RUNNING) sub.state = Tasks.State.FAILED;
                });
                task.error = e.getMessage() == null ? "未知错误" : e.getMessage();
Tasks.finish(task, task.canceled ? Tasks.State.CANCELED : Tasks.State.FAILED);
                javafx.application.Platform.runLater(() ->
                        win.toast(task.canceled ? "导出已取消" : "导出失败", task.error, 3));
            } finally {
                EXPORTING.set(false);
                if (cache != null) Io.deleteTree(cache);
            }
        });
    }

    private void writeExportManifest(Path cache, Path overrides, java.util.Map<Path, String> downloadUrls,
                                     Data.Instance ins, ExportOptions opt) throws Exception {
        String mc = vanillaName(ins);
        if (mc == null || mc.isBlank()) throw new java.io.IOException(Lang.t("无法获取游戏版本信息，导出已中止"));
        String loaderName = InstanceUpgrade.currentLoader(ins);
        String loaderVer = InstanceUpgrade.currentLoaderVersion(ins, loaderName);
        if (loaderVer == null) loaderVer = "";
        loaderVer = loaderVer.trim();
        if (loaderVer.isEmpty()) {
            String parsed = parseLoaderVersion(ins.version);
            if (parsed == null) parsed = parseLoaderVersion(versionJsonBase(ins));
            if (parsed != null) loaderVer = parsed.trim();
        }
        if (!mc.isEmpty() && loaderVer.startsWith(mc + "-")) loaderVer = loaderVer.substring(mc.length() + 1);
        if (opt.modrinth()) {
            StringBuilder filesJson = new StringBuilder("[");
            boolean first = true;
            for (Map.Entry<Path, String> e : downloadUrls.entrySet()) {
                Path file = e.getKey();
                if (!first) filesJson.append(",");
                first = false;
                String relative = overrides.relativize(file).toString().replace('\\', '/');
                String lowerRel = relative.toLowerCase(java.util.Locale.ROOT);
                boolean optional = lowerRel.endsWith(".disabled") || lowerRel.endsWith(".old");
                String env = optional
                        ? "{\"client\":\"optional\",\"server\":\"optional\"}"
                        : "{\"client\":\"required\",\"server\":\"required\"}";
                filesJson.append("{\"path\":").append(Json.quote(relative))
                        .append(",\"hashes\":{\"sha1\":").append(Json.quote(sha1Hex(file)))
                        .append(",\"sha512\":").append(Json.quote(sha512Hex(file)))
                        .append("},\"env\":").append(env).append(",\"downloads\":[")
                        .append(Json.quote(e.getValue()))
                        .append("],\"fileSize\":").append(Files.size(file)).append("}");
                Files.deleteIfExists(file);
            }
            filesJson.append("]");
            StringBuilder deps = new StringBuilder("{\"minecraft\":").append(Json.quote(mc));
            if (!loaderVer.isEmpty()) {
                if ("Forge".equals(loaderName)) deps.append(",\"forge\":").append(Json.quote(loaderVer));
                else if ("NeoForge".equals(loaderName)) deps.append(",\"neoforge\":").append(Json.quote(loaderVer));
                else if ("Quilt".equals(loaderName)) deps.append(",\"quilt-loader\":").append(Json.quote(loaderVer));
                else if ("Fabric".equals(loaderName)) deps.append(",\"fabric-loader\":").append(Json.quote(loaderVer));
            }
            deps.append("}");
            StringBuilder index = new StringBuilder("{\"game\":\"minecraft\",\"formatVersion\":1,\"versionId\":")
                    .append(Json.quote(opt.version()))
                    .append(",\"name\":").append(Json.quote(opt.name()));
            if (!opt.description().isEmpty()) {
                index.append(",\"summary\":").append(Json.quote(opt.description()));
            }
            index.append(",\"files\":").append(filesJson)
                    .append(",\"dependencies\":").append(deps)
                    .append("}");
            Files.writeString(cache.resolve("modpack").resolve("modrinth.index.json"), index.toString(), StandardCharsets.UTF_8);
        } else {
            writeMcbbsManifest(cache.resolve("modpack"), mc, loaderName, loaderVer, opt);
        }
    }

    private void writeMcbbsManifest(Path packRoot, String mc, String loaderName, String loaderVer, ExportOptions opt)
            throws java.io.IOException {
        String author = opt.author().isEmpty() ? Lang.t("TCraftLauncher 开发组") : opt.author();
        String addonId = switch (loaderName == null ? "" : loaderName) {
            case "Forge" -> "forge";
            case "NeoForge" -> "neoforge";
            case "Fabric" -> "fabric";
            case "LegacyFabric" -> "legacyfabric";
            case "LiteLoader" -> "liteloader";
            case "Quilt" -> "quilt";
            default -> "";
        };
        StringBuilder addons = new StringBuilder("[{\"id\":\"game\",\"version\":").append(Json.quote(mc)).append("}");
        if (!addonId.isEmpty() && !loaderVer.isEmpty()) {
            addons.append(",{\"id\":").append(Json.quote(addonId))
                    .append(",\"version\":").append(Json.quote(loaderVer)).append("}");
        }
        addons.append("]");
        StringBuilder meta = new StringBuilder();
        meta.append("{\n");
        meta.append("  \"manifestType\": \"minecraftModpack\",\n");
        meta.append("  \"manifestVersion\": 2,\n");
        meta.append("  \"name\": ").append(Json.quote(opt.name())).append(",\n");
        meta.append("  \"version\": ").append(Json.quote(opt.version())).append(",\n");
        meta.append("  \"author\": ").append(Json.quote(author)).append(",\n");
        meta.append("  \"description\": ").append(Json.quote(opt.description())).append(",\n");
        meta.append("  \"url\": \"\",\n");
        meta.append("  \"forceUpdate\": false,\n");
        meta.append("  \"origin\": [],\n");
        meta.append("  \"addons\": ").append(addons).append(",\n");
        meta.append("  \"libraries\": [],\n");
        meta.append("  \"files\": [],\n");
        meta.append("  \"settings\": {\"install_mods\": true, \"install_resourcepack\": true},\n");
        meta.append("  \"launchInfo\": {\"minMemory\": 0, \"supportJava\": [], \"launchArgument\": [], \"javaArgument\": []}\n");
        meta.append("}");
        Files.writeString(packRoot.resolve("mcbbs.packmeta"), meta.toString(), StandardCharsets.UTF_8);
        // Second manifest for launchers that import the classic manifest layout
        String curseId = switch (loaderName == null ? "" : loaderName) {
            case "Forge" -> "forge-";
            case "NeoForge" -> "neoforge-";
            case "Fabric" -> "fabric-";
            default -> "";
        };
        StringBuilder modLoaders = new StringBuilder();
        if (!curseId.isEmpty() && !loaderVer.isEmpty()) {
            modLoaders.append("[{\"id\":").append(Json.quote(curseId + loaderVer)).append(",\"primary\":true}]");
        } else {
            modLoaders.append("[]");
        }
        StringBuilder curse = new StringBuilder();
        curse.append("{\"manifestType\":\"minecraftModpack\",\"manifestVersion\":1")
                .append(",\"name\":").append(Json.quote(opt.name()))
                .append(",\"version\":").append(Json.quote(opt.version()))
                .append(",\"author\":").append(Json.quote(author))
                .append(",\"overrides\":\"overrides\"")
                .append(",\"minecraft\":{\"version\":").append(Json.quote(mc))
                .append(",\"modLoaders\":").append(modLoaders).append("}")
                .append(",\"files\":[]}");
        Files.writeString(packRoot.resolve("manifest.json"), curse.toString(), StandardCharsets.UTF_8);
    }

    private java.util.Map<Path, String> resolveHostedDownloads(java.util.List<Path> hostedCandidates,
                                                               Tasks.Task task) throws Exception {
        task.subs.get(1).state = Tasks.State.RUNNING;
        java.util.Map<Path, String> downloadUrls = new java.util.LinkedHashMap<>();
        if (!hostedCandidates.isEmpty()) {
            try {
                java.util.Map<String, Path> byHash = new java.util.LinkedHashMap<>();
                for (Path file : hostedCandidates) byHash.put(sha1Hex(file), file);
                java.util.List<String> hashes = new ArrayList<>(byHash.keySet());
                for (int from = 0; from < hashes.size(); from += 200) {
                    int to = Math.min(hashes.size(), from + 200);
                    StringBuilder batch = new StringBuilder("[");
                    for (int i = from; i < to; i++) {
                        if (i > from) batch.append(",");
                        batch.append("\"").append(hashes.get(i)).append("\"");
                    }
                    batch.append("]");
                    String body = "{\"hashes\": " + batch + ", \"algorithm\": \"sha1\"}";
                    java.util.Map<String, Object> root = Json.obj(Json.parse(Modrinth.post(
                            "https://api.modrinth.com/v2/version_files", body)));
                    for (int i = from; i < to; i++) {
                        String hash = hashes.get(i);
                        Map<String, Object> hit = Json.obj(root.get(hash));
                        if (hit.isEmpty()) continue;
                        String confirmed = Json.str(Json.obj(hit.get("hashes")), "sha1", "");
                        if (!confirmed.equalsIgnoreCase(hash)) continue;
                        List<Object> files = Json.arr(hit.get("files"));
                        if (files.isEmpty()) continue;
                        String url = Json.str(Json.obj(files.get(0)), "url", "");
                        if (!url.isEmpty()) downloadUrls.put(byHash.get(hash), url);
                    }
                }
            } catch (Exception e) {
                // release waiters on cancel as well
                final Exception fe = e;
                final boolean[] proceed = {false};
                CountDownLatch latch = new CountDownLatch(1);
                javafx.application.Platform.runLater(() -> {
                    Dialogs.confirm(win, "部分文件信息获取失败",
                            Lang.tf("联网获取部分文件信息失败（%s），是否继续导出？\n\n"
                                    + "若继续，无法获取信息的文件将被直接打包。由于二次分发可能违反使用协议，请尽量不要公开发布导出的整合包！",
                                    fe.getMessage()),
                            () -> {
                                proceed[0] = true;
                                latch.countDown();
                            },
                            false, latch::countDown);
                });
                boolean confirmed;
                try {
                    confirmed = latch.await(30, java.util.concurrent.TimeUnit.SECONDS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    confirmed = false;
                }
                // timeout or dismiss aborts the export instead of parking the worker thread
                if (!confirmed) javafx.application.Platform.runLater(win::closeModal);
                if (!proceed[0]) throw new Exception("导出已取消");
            }
        }
        task.subs.get(1).state = Tasks.State.DONE;
        return downloadUrls;
    }

    private java.util.List<Path> copyExportPayload(Path game, Path overrides, java.util.List<String> effRules,
                                                  java.util.Set<String> pickedFiles, Tasks.Task task,
                                                  boolean collectHosted) throws java.io.IOException {
        task.subs.get(0).state = Tasks.State.RUNNING;
        java.util.List<Path> hostedCandidates = new ArrayList<>();
        final int[] copied = {0};
        final int[] failedCopies = {0};
        try (var walk = Files.walk(game, 20)) {
            // Skip symlinks so an export cannot copy content from outside the instance
            walk.filter(p -> Files.isRegularFile(p, java.nio.file.LinkOption.NOFOLLOW_LINKS)).forEach(file -> {
                if (task.canceled) throw new java.io.UncheckedIOException(new java.io.IOException("导出已取消"));
                String relative = game.relativize(file).toString().replace('\\', '/');
                for (String skip : new String[]{"assets/", "versions/", "libraries/",
                        "structureCacheV1/", ".fabric/", ".git/", "avatar-cache/", "cosmetic-cache/"}) {
                    if (relative.startsWith(skip)) return;
                }
                if (pickedFiles != null) {
                    if (!pickedFiles.contains(relative)) return;
                } else if (!matchesRules(effRules, relative)) return;
                try {
                    Path dest = overrides.resolve(relative);
                    Files.createDirectories(dest.getParent());
                    Files.copy(file, dest, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    copied[0]++;
                    task.remainingFiles = copied[0];
                    String lower = relative.toLowerCase(java.util.Locale.ROOT);
                    boolean hostedFolder = lower.contains("mods") || lower.contains("packs")
                            || lower.contains("openloader") || lower.contains("resource");
                    if (collectHosted && hostedFolder
                            && (lower.endsWith(".zip") || lower.endsWith(".rar") || lower.endsWith(".jar")
                            || lower.endsWith(".disabled") || lower.endsWith(".old"))) {
                        hostedCandidates.add(dest);
                    }
                } catch (Exception ex) {
                    failedCopies[0]++;
                    data.log("导出时复制失败：" + relative + " " + Log.describe(ex));
                }
            });
        }
        if (failedCopies[0] > 0) {
            throw new java.io.IOException(Lang.tf("有 %d 个文件复制失败，导出已中止", failedCopies[0]));
        }
        task.subs.get(0).state = Tasks.State.DONE;
        return hostedCandidates;
    }

    private void writeExportArchive(Path packRoot, Path partialZip, Path target, Tasks.Task task) throws java.io.IOException {
        java.util.concurrent.atomic.AtomicInteger zipFailures = new java.util.concurrent.atomic.AtomicInteger();
        task.threads = 1;
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(partialZip))) {
            try (var walk = Files.walk(packRoot)) {
                // Keep symlinked content out of the exported archive
                walk.filter(p -> Files.isRegularFile(p, java.nio.file.LinkOption.NOFOLLOW_LINKS)).forEach(file -> {
                    try {
                        String entryName = packRoot.relativize(file).toString().replace('\\', '/');
                        zip.putNextEntry(new ZipEntry(entryName));
                        Files.copy(file, zip);
                        zip.closeEntry();
                    } catch (Exception ex) {
                        zipFailures.incrementAndGet();
                        data.log("打包文件失败：" + file + " " + Log.describe(ex));
                    }
                });
            }
        }
        if (zipFailures.get() > 0) {
            Files.deleteIfExists(partialZip);
            throw new java.io.IOException(Lang.tf("有 %d 个文件打包失败，导出已中止", zipFailures.get()));
        }
        Io.moveAtomic(partialZip, target);
    }

    private java.util.List<String> buildExportRules(java.util.List<String> ruleOverride) {
        if (ruleOverride != null) return new ArrayList<>(ruleOverride);
        return currentExportRules();
    }

    private java.io.File chooseExportTarget(TextField nameField, TextField versionField, String packName,
                                           String packVersion, java.util.List<String> ruleOverride,
                                           boolean startExportBypass) {
        java.io.File target = null;
        if (!startExportBypass && exportConfiguredPackPath != null
                && !exportConfiguredPackPath.endsWith("/") && !exportConfiguredPackPath.endsWith("\\")) {
            try {
                Path parent = Paths.get(exportConfiguredPackPath).getParent();
                if (parent != null) Files.createDirectories(parent);
                target = Paths.get(exportConfiguredPackPath).toFile();
            } catch (Exception ex) {
                String msg = Lang.t("指定的路径：") + exportConfiguredPackPath + "\n\n" + ex.getMessage();
                Dialogs.confirm(win, "无法使用配置文件中指定的导出路径", msg + Lang.t("\n\n仍要手动选择导出位置吗？"),
                        () -> startExport(nameField, versionField, ruleOverride, true));
                return null;
            }
        }
        if (target != null) return target;
        FileChooser chooser = new FileChooser();
        chooser.setTitle(Lang.t("选择导出位置"));
        StringBuilder safeName = new StringBuilder();
        for (char c : (packName + " " + packVersion).toCharArray()) {
            safeName.append("\\/:*?\"<>|".indexOf(c) >= 0 || c < 32 || c == 127 ? '_' : c);
        }
        String wantExt = exportModrinth ? ".mrpack" : ".zip";
        chooser.setInitialFileName(safeName.toString().trim() + wantExt);
        if (exportModrinth) {
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(Lang.t("Modrinth 整合包文件"), "*.mrpack"));
        }
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(Lang.t("压缩文件"), "*.zip"));
        java.io.File picked = chooser.showSaveDialog(win.stage);
        if (picked == null) return null;
        String fileName = picked.getName();
        String lower = fileName.toLowerCase(java.util.Locale.ROOT);
        if (exportModrinth && lower.endsWith(".zip")) {
            fileName = fileName.substring(0, fileName.length() - 4) + ".mrpack";
        } else if (!exportModrinth && lower.endsWith(".mrpack")) {
            fileName = fileName.substring(0, fileName.length() - 6) + ".zip";
        } else if (!lower.endsWith(wantExt)) {
            fileName = fileName + wantExt;
        }
        if (!fileName.equals(picked.getName())) {
            picked = new java.io.File(picked.getParentFile(), fileName);
        }
        return picked;
    }

    private static String vanillaName(Data.Instance ins) {
        String v = versionJsonBase(ins);
        String lower = v.toLowerCase(java.util.Locale.ROOT);
        // Loader IDs put the game version last, such as fabric-loader-x-1.20.1
        if (lower.startsWith("fabric-loader-") || lower.startsWith("legacy-fabric-loader-")
                || lower.startsWith("quilt-loader-")) {
            int dash = v.lastIndexOf('-');
            if (dash > 0 && dash + 1 < v.length()) return v.substring(dash + 1);
        }
        for (String sfx : new String[]{"-forge", "-fabric", "-neoforge", "-quilt"}) {
            int i = lower.indexOf(sfx);
            if (i > 0) return v.substring(0, i);
        }
        return v;
    }

    private static String parseLoaderVersion(String version) {
        String v = version == null ? "" : version.trim();
        String lower = v.toLowerCase(java.util.Locale.ROOT);
        String prefix = lower.startsWith("legacy-fabric-loader-") ? "legacy-fabric-loader-"
                : lower.startsWith("fabric-loader-") ? "fabric-loader-"
                : lower.startsWith("quilt-loader-") ? "quilt-loader-" : "";
        if (!prefix.isEmpty()) {
            String rest = v.substring(prefix.length());
            int dash = rest.lastIndexOf('-');
            return dash > 0 ? rest.substring(0, dash) : rest;
        }
        for (String sfx : new String[]{"-forge-", "-fabric-", "-neoforge-", "-quilt-"}) {
            int i = lower.indexOf(sfx);
            if (i > 0) return v.substring(i + sfx.length());
        }
        return null;
    }

    // Follow inheritsFrom so modpack instances report their real game/loader IDs
    private static String versionJsonBase(Data.Instance ins) {
        return InstanceMeta.gameVersion(ins);
    }

    private static String sha1Hex(Path file) throws Exception {
        java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-1");
        try (var in = Files.newInputStream(file)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        return java.util.HexFormat.of().formatHex(md.digest());
    }

    private static String sha512Hex(Path file) throws Exception {
        java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-512");
        try (var in = Files.newInputStream(file)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        return java.util.HexFormat.of().formatHex(md.digest());
    }

    private Node buildBackupsPage(int gen) {
        Data.Instance ins = data.instance();
        if (ins == null) {
            VBox page = new VBox();
            page.setPadding(new Insets(22, 28, 30, 28));
            page.getChildren().add(Ui.hint("当前没有选中的实例。", 1));
            return Ui.scroll(page);
        }
        return new BackupManagerView(win, ins, this, gen).node();
    }

    private void openFolder(String path) {
        Shell.openFolder(path);
    }

    private java.util.List<String> exportRulesOverride = null;
    private java.util.List<String> exportExtraFiles = null;
    private boolean exportIncludeLauncher = false;
    private boolean exportIncludeLauncherCustom = false;
    private boolean exportDontCheckHosted = false;

    private void exportExportConfig() {
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        chooser.setTitle(Lang.t("选择文件位置"));
        chooser.setInitialFileName("export_config.txt");
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter(Lang.t("整合包导出配置"), "*.txt"));
        java.io.File file = chooser.showSaveDialog(win.stage);
        if (file == null) return;
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("Name:").append(exportNameField == null ? "" : exportNameField.getText()).append(System.lineSeparator());
            sb.append("Author:").append(exportAuthorField == null ? "" : exportAuthorField.getText()).append(System.lineSeparator());
            sb.append("Version:").append(exportVersionField == null ? "" : exportVersionField.getText()).append(System.lineSeparator());
            sb.append("Description:").append(exportDescriptionField == null ? "" : exportDescriptionField.getText()).append(System.lineSeparator());
            sb.append(System.lineSeparator());
            sb.append("# 是否打包启动器本体，以便没有启动器的玩家安装整合包。").append(System.lineSeparator());
            sb.append("IncludeLauncher:").append(exportIncludeLauncher).append(System.lineSeparator());
            sb.append(System.lineSeparator());
            sb.append("# 是否打包启动器个性化内容，例如背景图片、视频与音乐。").append(System.lineSeparator());
            sb.append("IncludeLauncherCustom:").append(exportIncludeLauncherCustom).append(System.lineSeparator());
            sb.append(System.lineSeparator());
            sb.append("# 是否将 Mod、资源包、光影包的文件直接放入整合包中，这样在导入时就无需联网下载它们。").append(System.lineSeparator());
            sb.append("# 建议仅在无法稳定连接 CurseForge 或 Modrinth 时才考虑启用。").append(System.lineSeparator());
            sb.append("# 二次分发可能违反使用协议，请尽量不要公开发布包含资源文件的整合包！").append(System.lineSeparator());
            sb.append("DontCheckHostedAssets:").append(exportDontCheckHosted).append(System.lineSeparator());
            sb.append(System.lineSeparator());
            sb.append("# 若资源未在 Modrinth 上托管，则将其原始文件直接放入整合包中。").append(System.lineSeparator());
            sb.append("# 此选项与 DontCheckHostedAssets 冲突。").append(System.lineSeparator());
            sb.append("ModrinthUploadMode:").append(exportModrinth).append(System.lineSeparator());
            sb.append(System.lineSeparator());
            sb.append("# 导出的文件的存放位置。若设置了此项，导出时直接放到此路径，不再弹窗选择。").append(System.lineSeparator());
            sb.append("# 若携带启动器应以 .zip 结尾；否则应以 .mrpack 结尾。").append(System.lineSeparator());
            sb.append("PackPath:").append(exportConfiguredPackPath == null ? "" : exportConfiguredPackPath).append(System.lineSeparator());
            sb.append(System.lineSeparator());
            String sep = "==============================================================";
            sb.append(sep).append(System.lineSeparator());
            for (String r : exportRulesOverride != null ? exportRulesOverride : currentExportRules()) {
                sb.append(r).append(System.lineSeparator());
            }
            sb.append(sep).append(System.lineSeparator());
            sb.append(System.lineSeparator());
            sb.append("# 如果想将额外的文件自动放到压缩包根目录中，可以将它们的路径写在下方。").append(System.lineSeparator());
            sb.append("# 必须是完整路径。每行中，若以 / 结尾则代表是文件夹，不以 / 结尾则代表是文件。").append(System.lineSeparator());
            if (exportExtraFiles != null) {
                for (String f : exportExtraFiles) sb.append(f).append(System.lineSeparator());
            }
            Files.writeString(file.toPath(), sb.toString(), StandardCharsets.UTF_8);
            win.toast(Lang.t("已保存配置文件：") + file.getName(), "", 1);
            openFolder(file.getParent().toString());
        } catch (Exception e) {
            win.toast("保存配置失败", e.getMessage(), 3);
        }
    }

    private void importExportConfig() {
        javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
        chooser.setTitle(Lang.t("选择配置文件"));
        chooser.setInitialFileName("export_config.txt");
        chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter(Lang.t("整合包导出配置"), "*.txt"));
        java.io.File file = chooser.showOpenDialog(win.stage);
        if (file == null) return;
        try {
            String text;
            try (java.io.InputStream in = Files.newInputStream(file.toPath())) {
                text = new String(Io.read(in, 2L * 1024 * 1024), StandardCharsets.UTF_8);
            }
            String sep = "==============================================================";
            String[] segments = text.split(sep);
            java.util.Map<String, String> ini = new java.util.LinkedHashMap<>();
            for (String rawLine : segments[0].split("\r?\n")) {
                String line = rawLine.trim();
                if (line.isEmpty() || line.startsWith("#") || line.startsWith("=")) continue;
                int idx = line.indexOf(':');
                if (idx > 0) ini.put(line.substring(0, idx), line.substring(idx + 1));
            }
            exportIncludeLauncher = Boolean.parseBoolean(ini.getOrDefault("IncludeLauncher", "true"));
            exportIncludeLauncherCustom = Boolean.parseBoolean(ini.getOrDefault("IncludeLauncherCustom", "true"));
            exportDontCheckHosted = Boolean.parseBoolean(ini.getOrDefault("DontCheckHostedAssets", "false"));
            if (!exportDontCheckHosted) {
                exportModrinth = Boolean.parseBoolean(ini.getOrDefault("ModrinthUploadMode", "false"));
            }
            exportConfiguredName = ini.getOrDefault("Name", "");
            exportConfiguredVersion = ini.getOrDefault("Version", "");
            exportConfiguredAuthor = ini.getOrDefault("Author", "");
            exportConfiguredDescription = ini.getOrDefault("Description", "");
            final String packPath = ini.getOrDefault("PackPath", "").trim();
            if (exportNameField != null) {
                exportNameField.setText(exportConfiguredName);
                exportVersionField.setText(exportConfiguredVersion);
                exportAuthorField.setText(exportConfiguredAuthor);
                exportDescriptionField.setText(exportConfiguredDescription);
            }
            java.util.List<String> rules = new ArrayList<>();
            for (String line : segments.length > 1 ? segments[1].split("\r?\n") : new String[0]) rules.add(line);
            final java.util.List<String> extraFiles = new ArrayList<>();
            if (segments.length > 2) {
                for (String line : segments[2].split("\r?\n")) extraFiles.add(line);
            }
            // External input takes effect only after confirmation
            StringBuilder warn = new StringBuilder();
            if (!packPath.isEmpty()) {
                warn.append(Lang.t("· 导出位置被固定为：")).append(packPath).append('\n');
            }
            int realExtras = 0;
            for (String line : extraFiles) {
                String p = line.trim();
                if (p.isEmpty() || p.startsWith("#") || p.startsWith("=")) continue;
                if (realExtras < 5) warn.append(Lang.t("· 会打包本地文件：")).append(p).append('\n');
                realExtras++;
            }
            if (realExtras > 5) warn.append(Lang.tf("· 以及另外 %d 个本地路径\n", realExtras - 5));
            final Runnable apply = () -> {
                exportConfiguredPackPath = packPath.isEmpty() ? null : packPath;
                exportRulesOverride = rules;
                exportExtraFiles = extraFiles.isEmpty() ? null : extraFiles;
                win.toast(Lang.t("已读取配置文件：") + file.getName(),
                        "导出内容列表已按配置文件固定，点「取消配置覆盖」恢复勾选。", 1);
                win.refreshRight();
            };
            if (warn.length() == 0) {
                apply.run();
            } else {
                Dialogs.confirm(win, "配置文件会改动本机内容", warn.toString()
                                + Lang.t("\n这些设置来自外部文件，确认按此配置导出吗？"),
                        apply);
            }
        } catch (Exception e) {
            win.toast("读取配置失败", e.getMessage(), 3);
        }
    }

    private void cancelExportOverride() {
        exportRulesOverride = null;
        exportExtraFiles = null;
        win.refreshRight();
        win.toast("已恢复手动勾选。", "", 1);
    }

    private java.util.List<String> currentExportRules() {
        java.util.List<String> rules = new ArrayList<>();
        rules.add("");
        rules.add("# 修改下方的规则以控制需要导出的内容。");
        rules.add("# 以 ! 开头以反选。可以使用 *、? 通配符。靠后的行覆盖靠前的。");
        rules.add("");
        if (exportTree != null) {
            for (String path : exportTree.selectedRulePaths()) rules.add(globEscape(path));
            for (String path : exportTree.hiddenPaths()) rules.add("!" + globEscape(path));
        }
        for (String ex : EXPORT_EXCLUDES) rules.add(ex);
        return rules;
    }

    private void packLauncherFiles(Path payloadRoot) throws Exception {
        Path base = Resources.appDir();
        // Release packages use versioned names; also copy a short name for double-clicking
        Path script = Resources.launchTarget();
        Path self = Resources.jar();
        if (script != null && Files.isRegularFile(script)) {
            String lower = script.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
            String target = lower.endsWith(".exe") ? "TCraftLauncher.exe"
                    : lower.endsWith(".bat") ? "TCraftLauncher.bat"
                    : lower.endsWith(".command") ? "TCraftLauncher.command"
                    : "TCraftLauncher.sh";
            Path dst = payloadRoot.resolve(target);
            Files.copy(script, dst, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            if (!Shell.windows()) dst.toFile().setExecutable(true);
            if (lower.endsWith(".bat")) {
                // Batch shells only forward to the jar; copying one alone misses the runtime payload
                Path jar = Resources.jar();
                if (jar != null && Files.isRegularFile(jar) && !jar.equals(script)
                        && jar.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".jar")) {
                    Files.copy(jar, payloadRoot.resolve("TCraftLauncher.jar"),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            } else if (self != null && Files.isRegularFile(self) && !self.equals(script)
                    && self.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".jar")) {
                // Put a jar next to thin shells so exported packs keep a runnable payload
                Files.copy(self, payloadRoot.resolve("TCraftLauncher.jar"),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } else if (self != null && Files.isRegularFile(self)) {
            String name = self.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
            String target = name.endsWith(".exe") ? "TCraftLauncher.exe" : "TCraftLauncher.jar";
            Files.copy(self, payloadRoot.resolve(target), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        Path res = base.resolve("res");
        if (Files.isDirectory(res)) Io.copyDirectory(res, payloadRoot.resolve("res"));
        String readme = "TCraft Launcher JavaFX 版整合包附带的启动器文件说明" + System.lineSeparator()
                + System.lineSeparator()
                + "本压缩包已包含启动器程序、启动脚本与资源文件。" + System.lineSeparator()
                + "运行需要 Java 17 或更高版本；首次启动会自动下载 JavaFX 运行库。" + System.lineSeparator()
                + "zip 不保存可执行位：Linux/macOS 下若 .sh 或 .command 无法直接运行，请用 sh 运行对应脚本（TCraftLauncher.sh / TCraftLauncher.command）。" + System.lineSeparator()
                + System.lineSeparator()
                + "游戏文件在 overrides / Modrinth 先导入 .mrpack～" + System.lineSeparator();
        Files.writeString(payloadRoot.resolve("启动器文件说明.txt"), readme, StandardCharsets.UTF_8);
    }

    private void packLauncherCustom(Path payloadRoot) throws Exception {
        Path gameTcl = Paths.get(data.gameDir, "TCL");
        if (!Files.isDirectory(gameTcl)) return;
        for (String sub : new String[]{"Pictures", "Videos", "Musics", "Music", "Help"}) {
            Path src = gameTcl.resolve(sub);
            if (Files.isDirectory(src)) Io.copyDirectory(src, payloadRoot.resolve("TCL").resolve(sub));
        }
        // local Setup.ini holds instance settings and secrets, never repackaged
        for (String f : new String[]{"Logo.png", "hints.txt"}) {
            Path src = gameTcl.resolve(f);
            if (Files.isRegularFile(src)) {
                Files.copy(src, payloadRoot.resolve("TCL").resolve(f), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private void copyExtraFiles(Path payloadRoot) {
        if (exportExtraFiles == null) return;
        for (String line : exportExtraFiles) {
            String p = line.trim();
            if (p.isEmpty() || p.startsWith("#") || p.startsWith("=")) continue;
            try {
                boolean isFolder = p.endsWith("/") || p.endsWith("\\");
                Path src = Paths.get(p);
                if (!Files.exists(src)) {
                    javafx.application.Platform.runLater(() ->
                            win.toast(Lang.t("未找到配置文件中指定的单个文件：") + p, "", 3));
                    continue;
                }
                if (isFolder) {
                    Io.copyDirectory(src, payloadRoot.resolve(src.getFileName().toString()));
                } else {
                    Files.copy(src, payloadRoot.resolve(src.getFileName().toString()),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (Exception e) {
                javafx.application.Platform.runLater(() ->
                        win.toast(Lang.t("复制追加内容失败：") + p, e.getMessage(), 3));
            }
        }
    }

    private String fmtTime(long ms) {
        if (ms <= 0) return Lang.t("未知");
        return DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm")
                .format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()));
    }

    private void buildOverviewNew(VBox page) {
        Data.Instance ins = data.instance();
        if (ins == null) {
            page.getChildren().add(Ui.hint("当前没有选中的实例。", 1));
            return;
        }
        page.setPadding(new Insets(25, 10, 10, 10));

        Ui.Card head = Ui.card(null);
        head.setContentPadding(new Insets(14, 18, 14, 18));
        HBox hero = new HBox(14);
        hero.setAlignment(Pos.CENTER_LEFT);
        StackPane iconBox = new StackPane(Ui.image(InstanceMeta.icon(ins), 48, 48, true));
        iconBox.setMinSize(48, 48);
        VBox texts = new VBox(3);
        Label name = Ui.bold(ins.name, 20, Theme.text);
        String loader = InstanceMeta.loader(ins);
        String subText = ins.version == null ? "" : ins.version;
        if (loader != null && !loader.isEmpty() && !Data.Instance.VANILLA.equals(loader)) {
            if (!subText.isEmpty()) subText += "  ·  ";
            subText += loader
                    + (ins.loaderVersion == null || ins.loaderVersion.isEmpty() ? "" : " " + ins.loaderVersion);
        }
        Label sub = Ui.label(subText, 12.5, Theme.gray2);
        texts.getChildren().addAll(name, sub);
        Region sp = Ui.spacer();
        HBox.setHgrow(sp, Priority.ALWAYS);
        StackPane launch = Ui.button("启动游戏", Ui.BTN_THEME, () -> {
            int index = PageInstance.indexOfInstance(data, ins);
            if (index < 0) {
                win.toast("实例列表已更新", "请返回实例页重新选择。", 2);
                return;
            }
            data.selectInstance(index);
            data.save();
            win.launchGame();
        });
        launch.setMinWidth(120);
        hero.getChildren().addAll(iconBox, texts, sp, launch);
        head.add(hero);
        VBox.setMargin(head, new Insets(15, 0, 15, 0));
        page.getChildren().add(head);

        Ui.Card info = Ui.card("实例信息");
        VBox rows = new VBox(6);
        rows.setPadding(new Insets(4, 10, 4, 10));
        String loaderName = InstanceMeta.loader(ins);
        rows.getChildren().addAll(
                infoRow("游戏版本", ins.version == null ? "" : ins.version),
                infoRow("加载器", loaderName == null || loaderName.isEmpty() || Data.Instance.VANILLA.equals(loaderName)
                        ? Lang.t("原版") : loaderName
                        + (ins.loaderVersion == null || ins.loaderVersion.isEmpty() ? "" : " " + ins.loaderVersion)),
                infoRow("上次游玩", ins.lastPlayed <= 0 ? Lang.t("从未启动") : fmtTime(ins.lastPlayed)),
                infoRow("游戏目录", instanceRoot().toString()),
                infoRow("Java 路径", data.javaPath.isEmpty() ? Lang.t("未找到") : data.javaPath));
        info.add(rows);
        VBox.setMargin(info, new Insets(0, 0, 15, 0));
        page.getChildren().add(info);

        Ui.Card pers = Ui.card("个性化");
        FlowPane pbtns = new FlowPane(14, 8);
        pbtns.setPadding(new Insets(8, 10, 4, 10));
        StackPane favBtn = Ui.button(ins.favorite ? "取消收藏" : "加入收藏夹", Ui.BTN_NORMAL);
        favBtn.setOnMouseClicked(e -> {
            ins.favorite = !ins.favorite;
            data.save();
            Plugins.emit(LauncherEvents.INSTANCE_FAVORITE,
                    "name", ins.name == null ? "" : ins.name,
                    "favorite", ins.favorite);
            if (!favBtn.getChildren().isEmpty() && favBtn.getChildren().get(0) instanceof Label lab) {
                lab.setText(Lang.t(ins.favorite ? "取消收藏" : "加入收藏夹"));
            }
        });
        pbtns.getChildren().addAll(
                Ui.button("重命名", Ui.BTN_NORMAL, () -> Dialogs.input(win, "重命名实例", "新的实例名称", ins.name, v -> {
                    if (v == null || v.isEmpty()) return;
                    String oldName = ins.name;
                    ins.name = v;
                    data.save();
                    Plugins.emit(LauncherEvents.INSTANCE_RENAME,
                            "name", v,
                            "oldName", oldName == null ? "" : oldName);
                    win.reloadPage();
                    win.toast("已重命名", v, 1);
                })),
                Ui.button("编辑描述", Ui.BTN_NORMAL, () -> Dialogs.input(win, "编辑描述", "实例描述",
                        ins.description == null ? "" : ins.description, v -> {
                            ins.description = v == null ? "" : v;
                            data.save();
                            win.reloadPage();
                            win.toast("已保存", "", 1);
                        })),
                favBtn);
        pers.add(pbtns);
        VBox.setMargin(pers, new Insets(0, 0, 15, 0));
        page.getChildren().add(pers);

        Ui.Card shortcuts = Ui.card("快捷方式");
        FlowPane sbtns = new FlowPane(14, 8);
        sbtns.setPadding(new Insets(8, 10, 4, 10));
        sbtns.getChildren().addAll(
                Ui.button("实例文件夹", Ui.BTN_NORMAL, () -> openFolder(instanceRoot().toString())),
                Ui.button("存档文件夹", Ui.BTN_NORMAL, () -> openInstanceSub("saves")),
                Ui.button("模组文件夹", Ui.BTN_NORMAL, () -> openInstanceSub("mods")));
        shortcuts.add(sbtns);
        VBox.setMargin(shortcuts, new Insets(0, 0, 15, 0));
        page.getChildren().add(shortcuts);

        Ui.Card manage = Ui.card("管理");
        FlowPane mbtns = new FlowPane(14, 8);
        mbtns.setPadding(new Insets(8, 10, 4, 10));
        mbtns.getChildren().addAll(
                Ui.button("复制实例", Ui.BTN_NORMAL, this::copyInstance),
                Ui.button("备份与恢复", Ui.BTN_NORMAL, () -> {
                    data.instanceSection = "backups";
                    win.refreshRight(true);
                }),
                Ui.button("导出", Ui.BTN_NORMAL, () -> {
                    data.instanceSection = "export";
                    win.refreshRight(true);
                }),
                Ui.button("诊断", Ui.BTN_NORMAL, () -> {
                    data.instanceSection = "diagnostics";
                    win.refreshRight(true);
                }),
                Ui.button("删除实例", Ui.BTN_RED, () -> {
                    java.nio.file.Path dir = Isolation.deletableDir(ins);
                    boolean shared = PageInstance.versionDirShared(ins, dir);
                    java.nio.file.Path runDir = Isolation.run(ins).toAbsolutePath().normalize();
                    boolean runShared = PageInstance.runDirShared(ins, runDir);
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
                            Lang.tf("确定要删除实例「%s」吗？%s", ins.name, extra),
                            () -> {
                                int removed = data.instances.indexOf(ins);
                                if (removed < 0) return;
                                data.instances.remove(removed);
                                if (removed < data.selectedInstance) data.selectedInstance--;
                                else if (data.selectedInstance >= data.instances.size()) {
                                    data.selectInstance(Math.max(0, data.instances.size() - 1));
                                }
                                data.save();
                                Plugins.emit(LauncherEvents.INSTANCE_DELETE,
                                        "name", ins.name == null ? "" : ins.name,
                                        "version", ins.version == null ? "" : ins.version,
                                        "folder", dir == null ? "" : dir.toString());
                                if (!runShared || (dir != null && !shared)) Threads.start("TCL-Instance-Delete", () -> {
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
                                win.openPage("instance", true);
                                win.toast("实例已删除", shared
                                        ? (runShared
                                        ? Lang.t("版本目录仍被其他实例使用，未删除磁盘文件，备份已保留")
                                        : Lang.t("版本目录仍被其他实例使用，未删除磁盘文件，已清理本实例备份"))
                                        : ins.name, 1);
                            }, true);
                }));
        manage.add(mbtns);
        VBox.setMargin(manage, new Insets(0, 0, 25, 0));
        page.getChildren().add(manage);
    }

    private void buildModDisabled(VBox page) {
        page.setPadding(new Insets(25, 10, 25, 10));
        Ui.Card card = Ui.card(null);
        card.setMaxWidth(Region.USE_PREF_SIZE);
        card.setContentPadding(new Insets(0));
        VBox box = new VBox(0);
        box.setPadding(new Insets(17, 20, 14, 20));
        Label title = Ui.label("该实例不可使用模组", 19, Theme.accentText());
        Region line = new Region();
        line.setMinHeight(2);
        line.setMaxHeight(2);
        line.setBackground(Ui.fill(Theme.accentText(), 0));
        Label desc = Ui.label(Lang.t("你需要先安装 Forge、Fabric 等模组加载器才能使用模组，请在下载页面安装这些实例。\n如果你已经安装过了模组加载器，那么你很可能选择了错误的实例，请点击实例选择按钮切换实例。"), 12.5, Theme.gray1);
        desc.setWrapText(true);
        desc.setMaxWidth(520);
        desc.setPadding(new Insets(12, 8, 0, 8));
        FlowPane btns = new FlowPane(10, 8);
        btns.setAlignment(Pos.CENTER);
        btns.setPadding(new Insets(18, 10, 6, 10));
        btns.getChildren().addAll(
                Ui.button("转到下载页面", Ui.BTN_THEME, () -> win.openPage("download", true)),
                Ui.button("实例选择", Ui.BTN_NORMAL, () -> win.openPage("instance", true)));
        box.getChildren().addAll(title, line, desc, btns);
        card.add(box);
        StackPane center = new StackPane(card);
        center.setMinHeight(360);
        center.setAlignment(Pos.CENTER);
        page.getChildren().add(center);
    }

    private static final class SaveItem {
        Path dir;
        String title = "";
        long created;
        long modified;
        Image icon;
    }

    private void openInstanceSub(String name) {
        Path dir = instanceRoot().resolve(name);
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {
        }
        openFolder(dir.toString());
    }

    private Node saveSortButton(int[] sortMode, Runnable refresh) {
        String[] names = {Lang.t("文件名"), Lang.t("创建时间"), Lang.t("修改时间")};
        int idx = Math.max(0, Math.min(names.length - 1, sortMode[0]));
        HBox[] holder = new HBox[1];
        holder[0] = Ui.iconTextButton("arrow-up-down", Lang.tf("排序：%s", names[idx]), false, () -> {
            Ui.MenuRow[] rs = new Ui.MenuRow[names.length];
            for (int i = 0; i < names.length; i++) {
                final int pick = i;
                rs[i] = Ui.MenuRow.of(names[i], null, () -> {
                    sortMode[0] = pick;
                    refresh.run();
                });
            }
            Ui.menuCard(holder[0], rs);
        });
        return holder[0];
    }

    private void openSaveDetails(Path dir) {
        data.savesCurrent = dir.toAbsolutePath().normalize().toString();
        data.savesCurrentTitle = saveDisplayName(dir);
        data.instanceSection = "savesinfo";
        win.reloadPage();
    }

    private static String saveDisplayName(Path dir) {
        String fallback = dir.getFileName() == null ? "" : dir.getFileName().toString();
        try {
            Path file = dir.resolve("level.dat");
            if (!Files.isRegularFile(file) || Files.size(file) > 4L * 1024 * 1024) return fallback;
            Map<String, Object> level = LevelDat.data(LevelDat.read(file));
            String name = LevelDat.text(level, "LevelName", fallback);
            if (name != null && !name.trim().isEmpty()) return name;
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private void buildSavesNew(VBox page, int gen) {
        page.setPadding(new Insets(25, 10, 10, 10));
        Path savesDir = instanceRoot().resolve("saves");
        Ui.SearchBox search = Ui.searchBox(Lang.t("搜索存档"));
        VBox.setMargin(search, new Insets(0, 0, 15, 0));
        page.getChildren().add(search);

        Ui.Card quick = Ui.card("快捷操作");
        HBox qrow = new HBox(20);
        qrow.setPadding(new Insets(10, 10, 4, 10));
        qrow.getChildren().addAll(
                Ui.button("打开文件夹", Ui.BTN_THEME, () -> {
                    try {
                        Files.createDirectories(savesDir);
                    } catch (Exception ignored) {
                    }
                    Shell.openFolder(savesDir.toString());
                }),
                Ui.button("下载新存档", Ui.BTN_NORMAL, () -> {
                    data.downloadCategory = "世界";
                    win.openPage("download", true);
                }),
                Ui.button("粘贴存档", Ui.BTN_NORMAL, () -> pasteSaves(savesDir)));
        quick.add(qrow);
        VBox.setMargin(quick, new Insets(0, 0, 15, 0));
        page.getChildren().add(quick);

        Ui.Card listCard = Ui.card("存档列表");
        listCard.setMinHeight(55);
        VBox.setMargin(listCard, new Insets(0, 0, 15, 0));
        page.getChildren().add(listCard);

        StackPane sortHost = new StackPane();
        HBox top = new HBox();
        top.setAlignment(Pos.CENTER_RIGHT);
        Region grow = Ui.spacer();
        HBox.setHgrow(grow, Priority.ALWAYS);
        top.getChildren().addAll(grow, sortHost);
        VBox rows = new VBox();
        rows.setPadding(new Insets(6, 8, 4, 8));
        listCard.add(top, rows);
        Ui.Loading savesLoading = new Ui.Loading(220, 96, Lang.t("正在读取存档"));
        StackPane savesLoadingBox = new StackPane(savesLoading);
        savesLoadingBox.setMinHeight(160);
        rows.getChildren().setAll(savesLoadingBox);
        savesLoading.start();

        final List<SaveItem> all = new ArrayList<>();
        final int[] sortMode = {0};
        final String[] keyword = {""};
        final boolean[] ready = {false};
        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            if (!ready[0]) return;
            List<SaveItem> list = new ArrayList<>();
            String kw = keyword[0].trim().toLowerCase(java.util.Locale.ROOT);
            for (SaveItem s : all) {
                if (kw.isEmpty() || s.title.toLowerCase(java.util.Locale.ROOT).contains(kw)) list.add(s);
            }
            Comparator<SaveItem> cmp = switch (sortMode[0]) {
                case 1 -> (a, b) -> Long.compare(b.created, a.created);
                case 2 -> (a, b) -> Long.compare(b.modified, a.modified);
                default -> (a, b) -> a.title.compareToIgnoreCase(b.title);
            };
            list.sort(cmp);
            rows.getChildren().clear();
            if (list.isEmpty()) {
                rows.getChildren().add(Ui.label(all.isEmpty()
                        ? Lang.t("还没存档～ 游戏里建个世界 这儿就有了") : Lang.t("没有匹配的存档"), 12.5, Theme.gray2));
                return;
            }
            for (SaveItem s : list) rows.getChildren().add(saveRow(s));
        };
        final Runnable[] refreshRef = new Runnable[1];
        final Runnable refresh = () -> {
            sortHost.getChildren().setAll(saveSortButton(sortMode, refreshRef[0]));
            rebuild[0].run();
        };
        refreshRef[0] = refresh;
        refresh.run();
        search.textProperty().addListener((o, a, b) -> {
            keyword[0] = b == null ? "" : b;
            rebuild[0].run();
        });

        Threads.start("TCL-Saves-Scan", () -> {
            List<SaveItem> scanned = new ArrayList<>();
            try {
                Files.createDirectories(savesDir);
                try (var stream = Files.list(savesDir)) {
                    var it = stream.filter(Files::isDirectory).limit(5000).iterator();
                    while (it.hasNext()) {
                        Path p = it.next();
                        SaveItem s = new SaveItem();
                        s.dir = p;
                        s.title = p.getFileName().toString();
                        try {
                            s.created = Files.readAttributes(p, java.nio.file.attribute.BasicFileAttributes.class)
                                    .creationTime().toMillis();
                        } catch (Exception ignored) {
                        }
                        try {
                            s.modified = Files.getLastModifiedTime(p).toMillis();
                        } catch (Exception ignored) {
                        }
                        Path icon = p.resolve("icon.png");
                        try {
                            if (Files.isRegularFile(icon) && Files.size(icon) <= 1024 * 1024) {
                                s.icon = Images.thumbnail(Files.readAllBytes(icon), 256 * 1024, 64);
                            }
                        } catch (Exception ignored) {
                        }
                        scanned.add(s);
                    }
                }
            } catch (Throwable e) {
                data.log("读取存档列表失败：" + Log.describe(e));
            }
            javafx.application.Platform.runLater(() -> {
                savesLoading.stop();
                if (gen != rightBuildGen) return;
                all.clear();
                all.addAll(scanned);
                ready[0] = true;
                listCard.titleLabel().setText(Lang.tf("存档列表 (%d)", all.size()));
                refresh.run();
            });
        });
    }

    private Node saveRow(SaveItem s) {
        HBox row = new HBox(8);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMinHeight(44);
        row.setPrefHeight(44);
        row.setMaxHeight(44);
        row.setPadding(new Insets(0, 4, 0, 4));
        row.setCursor(javafx.scene.Cursor.HAND);
        row.setBackground(Ui.fill(Color.TRANSPARENT, 4));
        StackPane icon = new StackPane();
        icon.setMinSize(34, 34);
        icon.setPrefSize(34, 34);
        icon.setMaxSize(34, 34);
        if (s.icon != null) {
            ImageView view = new ImageView(s.icon);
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
            icon.getChildren().add(Theme.icon("map", 20, Theme.gray3));
        }
        icon.setMouseTransparent(true);
        VBox texts = new VBox(1);
        texts.setMinWidth(0);
        texts.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(texts, Priority.ALWAYS);
        Label title = Ui.label(s.title, 14, Theme.text);
        title.setTextOverrun(OverrunStyle.ELLIPSIS);
        title.setMinWidth(0);
        title.setMaxWidth(Double.MAX_VALUE);
        Label info = Ui.label(Lang.tf("创建于 %s · 修改于 %s", fmtTime(s.created), fmtTime(s.modified)), 12, Theme.gray4);
        info.setTextOverrun(OverrunStyle.ELLIPSIS);
        info.setMinWidth(0);
        info.setMaxWidth(Double.MAX_VALUE);
        texts.getChildren().addAll(title, info);
        HBox actions = new HBox(0);
        actions.setVisible(false);
        actions.setManaged(false);
        actions.getChildren().addAll(
                Ui.listAction("folder-open", 25, 14, Lang.t("打开存档文件夹"), () -> Shell.openFolder(s.dir.toString())),
                Ui.listAction("trash-2", 25, 14, Lang.t("删除存档"), () -> deleteSave(s.dir)),
                Ui.listAction("copy", 25, 14, Lang.t("复制"), () -> {
                    javafx.scene.input.ClipboardContent cc = new javafx.scene.input.ClipboardContent();
                    cc.putString(s.dir.toString());
                    javafx.scene.input.Clipboard.getSystemClipboard().setContent(cc);
                    win.toast(Lang.t("已复制"), s.title, 1);
                }),
                Ui.listAction("info", 25, 14, Lang.t("详情"), () -> openSaveDetails(s.dir)));
        row.getChildren().addAll(icon, texts, actions);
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
            if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) openSaveDetails(s.dir);
        });
        return row;
    }

    private void pasteSaves(Path savesDir) {
        List<File> files = javafx.scene.input.Clipboard.getSystemClipboard().getFiles();
        if (files == null || files.isEmpty()) {
            win.toast(Lang.t("剪贴板里没有文件"), "", 2);
            return;
        }
        Threads.start("TCL-Save-Paste", () -> {
            int copied = 0;
            try {
                Files.createDirectories(savesDir);
            } catch (Exception ignored) {
            }
            for (File f : files) {
                Path src = f.toPath();
                if (!Files.isDirectory(src)) continue;
                Path dest = savesDir.resolve(src.getFileName().toString()).normalize();
                if (!dest.startsWith(savesDir.normalize()) || Files.exists(dest)) continue;
                try {
                    Io.copyDirectory(src, dest);
                    copied++;
                } catch (Exception ignored) {
                }
            }
            final int n = copied;
            javafx.application.Platform.runLater(() -> {
                win.toast(n > 0 ? Lang.t("粘贴完成") : Lang.t("没有可粘贴的存档"), "", n > 0 ? 1 : 2);
                if (n > 0 && "instanceSetup".equals(win.currentKey)) win.refreshRight();
            });
        });
    }

    private void buildSaveInfoNew(VBox page, int gen) {
        page.setPadding(new Insets(25, 10, 10, 10));
        Path save = saveDirOfCurrent();
        if (save == null) {
            Ui.Card card = Ui.card(null);
            card.setMaxWidth(Region.USE_PREF_SIZE);
            card.setContentPadding(new Insets(0));
            VBox box = new VBox(12);
            box.setPadding(new Insets(18, 20, 14, 20));
            box.setAlignment(Pos.CENTER);
            box.getChildren().addAll(Ui.label("请先在存档列表中选择一个存档。", 13, Theme.gray2),
                    Ui.button("查看存档列表", Ui.BTN_THEME, () -> {
                        data.instanceSection = "saves";
                        win.reloadPage();
                    }));
            card.add(box);
            StackPane center = new StackPane(card);
            center.setMinHeight(320);
            center.setAlignment(Pos.CENTER);
            page.getChildren().add(center);
            return;
        }
        Ui.Loading saveInfoLoading = new Ui.Loading(220, 96, Lang.t("正在读取存档信息"));
        StackPane saveInfoBox = new StackPane(saveInfoLoading);
        saveInfoBox.setMinHeight(220);
        page.getChildren().add(saveInfoBox);
        saveInfoLoading.start();
        Threads.start("TCL-SaveInfo", () -> {
            Map<String, Object> lvl = null;
            Map<String, Object> pl = null;
            SaveInfo info = null;
            String err = null;
            try {
                lvl = LevelDat.data(LevelDat.read(save.resolve("level.dat")));
                pl = loadSavePlayer(save, lvl);
                Map<String, Object> extraGen = extraWorldGen(save, lvl);
                long playTicks = resolvePlayTicks(save, lvl);
                info = new SaveInfo(save, lvl, extraGen, playTicks);
            } catch (Throwable e) {
                err = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            final SaveInfo finfo = info;
            final Map<String, Object> fplayer = pl;
            final String fErr = err;
            javafx.application.Platform.runLater(() -> {
                saveInfoLoading.stop();
                if (gen != rightBuildGen) return;
                page.getChildren().clear();
                buildSaveInfoContent(page, save, finfo, fplayer, fErr);
            });
        });
    }

    private static Map<String, Object> loadSavePlayer(Path save, Map<String, Object> level) {
        Path root = save.toAbsolutePath().normalize();
        for (String rel : new String[]{"players/data", "playerdata"}) {
            try {
                Path newest = newestPlayerFile(root, rel);
                if (newest == null) continue;
                Map<String, Object> data = LevelDat.data(LevelDat.read(newest));
                if (data != null && !data.isEmpty()) return data;
            } catch (Throwable ignored) {
            }
        }
        try {
            if (level != null && level.get("Player") instanceof Map<?, ?> pm) {
                Map<String, Object> out = new java.util.LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : pm.entrySet()) {
                    if (entry.getKey() instanceof String key) out.put(key, entry.getValue());
                }
                if (!out.isEmpty()) return out;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Path newestPlayerFile(Path root, String rel) throws Exception {
        Path dir = root.resolve(rel).normalize();
        if (!dir.startsWith(root) || !Files.isDirectory(dir)) return null;
        Path newest = null;
        long newestTime = -1;
        try (java.util.stream.Stream<Path> st = Files.list(dir)) {
            var it = st.filter(Files::isRegularFile)
                    .filter(f -> f.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".dat"))
                    .limit(256).iterator();
            while (it.hasNext()) {
                Path f = it.next();
                long t = fileTime(f);
                if (t > newestTime) {
                    newestTime = t;
                    newest = f;
                }
            }
        }
        return newest;
    }

    private static final class SaveInfo {
        final boolean hasAllow;
        final boolean hasDifficulty;
        final boolean hasLock;
        final boolean hasHardcore;
        final boolean hasGameType;
        final boolean hasGenerate;
        final boolean hasName;
        final int modeId;
        final int diffId;
        final int allow;
        final int genFeatures;
        final boolean hardcore;
        final boolean locked;
        final String levelName;
        final String verName;
        final long verId;
        final Long seed;
        final long playTicks;
        final long lastPlayed;
        final int[] spawn;

        SaveInfo(Path save, Map<String, Object> level, Map<String, Object> extraGen, long playTicks) {
            Map<?, ?> difficultySettings = level.get("difficulty_settings") instanceof Map<?, ?> ds ? ds : null;
            Map<?, ?> worldGen = level.get("WorldGenSettings") instanceof Map<?, ?> wg ? wg : null;
            Map<?, ?> genSource = worldGen;
            if (extraGen != null && (genSource == null
                    || (!genSource.containsKey("seed") && !genSource.containsKey("generate_features")))) {
                genSource = extraGen;
            }
            hasAllow = level.containsKey("allowCommands");
            hasDifficulty = level.containsKey("Difficulty")
                    || (difficultySettings != null && difficultySettings.containsKey("difficulty"));
            hasLock = level.containsKey("DifficultyLocked")
                    || (difficultySettings != null && difficultySettings.containsKey("locked"));
            hasHardcore = level.containsKey("hardcore")
                    || (difficultySettings != null && difficultySettings.containsKey("hardcore"));
            hasGameType = level.containsKey("GameType");
            hasGenerate = level.containsKey("MapFeatures")
                    || (worldGen != null && worldGen.containsKey("generate_features"));
            hasName = level.containsKey("LevelName");
            modeId = (int) LevelDat.number(level, "GameType", 0);
            hardcore = difficultySettings != null && difficultySettings.containsKey("hardcore")
                    ? mapNumber(difficultySettings, "hardcore", 0) == 1
                    : LevelDat.number(level, "hardcore", 0) == 1;
            diffId = hardcore ? 3 : difficultyOf(level, difficultySettings);
            locked = difficultySettings != null && difficultySettings.containsKey("locked")
                    ? mapNumber(difficultySettings, "locked", 0) == 1
                    : LevelDat.number(level, "DifficultyLocked", 0) == 1;
            allow = (int) LevelDat.number(level, "allowCommands", 0);
            levelName = LevelDat.text(level, "LevelName", save.getFileName().toString());
            String versionName = "";
            if (level.get("Version") instanceof Map<?, ?> vm && vm.get("Name") != null) {
                versionName = String.valueOf(vm.get("Name"));
            }
            verName = versionName;
            verId = versionIdOf(level);
            seed = seedOf(level, genSource);
            genFeatures = genFeaturesOf(level, genSource);
            this.playTicks = playTicks;
            lastPlayed = LevelDat.number(level, "LastPlayed", 0);
            spawn = spawnOf(level);
        }

        boolean anyUnsupported() {
            return !hasAllow || !hasDifficulty || !hasLock || !hasHardcore || !hasGameType || !hasGenerate || !hasName;
        }
    }

    private static long versionIdOf(Map<String, Object> level) {
        if (level.get("Version") instanceof Map<?, ?> vm && vm.get("Id") instanceof Number n) {
            long id = n.longValue();
            if (id > 0) return id;
        }
        return LevelDat.number(level, "DataVersion", 0);
    }

    private static Long seedOf(Map<String, Object> level, Map<?, ?> worldGen) {
        if (worldGen != null && worldGen.get("seed") instanceof Number n) return n.longValue();
        if (level.get("RandomSeed") instanceof Number n) return n.longValue();
        return null;
    }

    private static int genFeaturesOf(Map<String, Object> level, Map<?, ?> worldGen) {
        if (worldGen != null && worldGen.get("generate_features") instanceof Number n) return n.intValue();
        if (level.get("MapFeatures") instanceof Number n) return n.intValue();
        return -1;
    }

    private void buildSaveInfoContent(VBox page, Path save, SaveInfo info,
                                      Map<String, Object> player, String error) {
        if (info == null) {
            Ui.Card detail = Ui.card(Lang.t("详细信息"));
            VBox rows = new VBox(6);
            rows.setPadding(new Insets(4, 10, 4, 10));
            rows.getChildren().add(Ui.label(Lang.t("读取 level.dat 失败：") + (error == null ? "" : error), 12.5, Theme.red));
            detail.add(rows);
            page.getChildren().add(detail);
            return;
        }
        if (info.anyUnsupported()) page.getChildren().add(Ui.hint(Lang.t("部分设置在该存档中不可用。"), 1));
        page.getChildren().add(buildSaveDetailCard(save, info));
        page.getChildren().add(buildSaveSettingsCard(save, info));
        Ui.Card playerCard = buildSavePlayerCard(player);
        if (playerCard != null) page.getChildren().add(playerCard);
    }

    private static Map<String, Object> extraWorldGen(Path save, Map<String, Object> level) {
        if (level == null) return null;
        if (level.get("WorldGenSettings") instanceof Map<?, ?> wg
                && (wg.containsKey("seed") || wg.containsKey("generate_features"))) return null;
        Path root = save.toAbsolutePath().normalize();
        for (String rel : new String[]{"data/minecraft/world_gen_settings.dat", "data/world_gen_settings.dat"}) {
            Path file = root.resolve(rel).normalize();
            if (!file.startsWith(root) || !Files.isRegularFile(file)) continue;
            try {
                Map<String, Object> data = LevelDat.data(LevelDat.read(file));
                if (data.containsKey("seed") || data.containsKey("generate_features")) return data;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static long resolvePlayTicks(Path save, Map<String, Object> level) {
        if (level != null && level.get("PlayTime") instanceof Number n) return n.longValue();
        Path root = save.toAbsolutePath().normalize();
        List<Path> candidates = new ArrayList<>();
        for (String rel : new String[]{"players/stats", "stats"}) {
            Path statsDir = root.resolve(rel).normalize();
            if (!statsDir.startsWith(root) || !Files.isDirectory(statsDir)) continue;
            try (java.util.stream.Stream<Path> st = Files.list(statsDir)) {
                st.filter(Files::isRegularFile)
                        .filter(f -> f.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".json"))
                        .limit(64).forEach(candidates::add);
            } catch (Exception ignored) {
            }
        }
        if (candidates.isEmpty()) return -1;
        candidates.sort((a, b) -> Long.compare(fileTime(b), fileTime(a)));
        for (int i = 0; i < candidates.size() && i < 8; i++) {
            Path file = candidates.get(i);
            try {
                if (Files.size(file) > 4L * 1024 * 1024) continue;
                String text = Files.readString(file, StandardCharsets.UTF_8);
                if (text.startsWith("\uFEFF")) text = text.substring(1);
                Map<String, Object> custom = Json.obj(Json.obj(Json.obj(Json.parse(text), "stats"), "minecraft:custom"));
                Object ticks = custom.get("minecraft:play_time");
                if (ticks instanceof Number n) return n.longValue();
                Object minutes = custom.get("stat.playOneMinute");
                if (minutes instanceof Number n) return n.longValue() * 1200L;
            } catch (Throwable ignored) {
            }
        }
        return -1;
    }

    private static long fileTime(Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis();
        } catch (Exception e) {
            return -1;
        }
    }

    private Ui.Card buildSaveDetailCard(Path save, SaveInfo info) {
        Ui.Card detail = Ui.card(Lang.t("详细信息"));
        VBox rows = new VBox(6);
        rows.setPadding(new Insets(4, 10, 4, 10));
        String versionText = (info.verName.isEmpty() ? Lang.t("未知") : info.verName)
                + (info.verId > 0 ? " (" + info.verId + ")" : "");
        rows.getChildren().addAll(
                infoRow(Lang.t("游戏版本"), versionText),
                infoRow(Lang.t("世界名称"), info.levelName),
                seedInfoRow(info.verName, info.seed),
                infoRow(Lang.t("游戏模式"), gameModeName(info.modeId)),
                infoRow(Lang.t("极限模式"), info.hardcore ? Lang.t("是") : Lang.t("否")),
                infoRow(Lang.t("难度"), difficultyName(info.diffId)),
                infoRow(Lang.t("锁定难度"), info.locked ? Lang.t("是") : Lang.t("否")),
                infoRow(Lang.t("允许作弊"), info.allow == 1 ? Lang.t("是") : Lang.t("否")),
                infoRow(Lang.t("生成建筑"), info.genFeatures < 0 ? Lang.t("未知")
                        : (info.genFeatures == 1 ? Lang.t("是") : Lang.t("否"))),
                infoRow(Lang.t("游玩时间"), formatPlayTime(info.playTicks)),
                infoRow(Lang.t("上次游玩"), info.lastPlayed > 0 ? fmtTime(info.lastPlayed) : Lang.t("未知")),
                infoRow(Lang.t("出生点"), info.spawn == null ? Lang.t("未知")
                        : info.spawn[0] + ", " + info.spawn[1] + ", " + info.spawn[2]),
                infoRow(Lang.t("路径"), save.toString()));
        detail.add(rows);
        VBox.setMargin(detail, new Insets(0, 0, 15, 0));
        return detail;
    }

    private Ui.Card buildSaveSettingsCard(Path save, SaveInfo info) {
        Ui.Card settings = Ui.card(Lang.t("存档设置"));
        VBox box = new VBox(10);
        box.setPadding(new Insets(4, 10, 6, 10));
        box.getChildren().add(Ui.hint(Lang.t("修改存档设置前请先备份存档。"), 0));

        TextField nameField = Ui.field("");
        nameField.setText(info.levelName);
        nameField.setPrefWidth(200);
        nameField.setMaxWidth(200);
        nameField.setDisable(!info.hasName);
        StackPane saveName = Ui.button(Lang.t("保存"), Ui.BTN_NORMAL, () -> submitSaveName(save, info, nameField));
        saveName.setDisable(!info.hasName);
        HBox nameRow = new HBox(8, nameField, saveName);
        nameRow.setAlignment(Pos.CENTER_LEFT);
        box.getChildren().add(Ui.settingRow(Lang.t("世界名称"), nameRow));

        ComboBox<String> modeBox = Ui.combo(new String[]{Lang.t("生存"), Lang.t("创造"), Lang.t("冒险"), Lang.t("旁观")},
                Math.max(0, Math.min(3, info.modeId)));
        modeBox.setPrefWidth(120);
        modeBox.setDisable(!info.hasGameType);
        modeBox.setOnAction(e -> {
            int picked = modeBox.getSelectionModel().getSelectedIndex();
            if (picked < 0) return;
            LevelDat.SaveSettings req = new LevelDat.SaveSettings();
            req.gameType = picked;
            req.playerGameType = picked;
            patchSaveLevel(save, req);
        });
        box.getChildren().add(Ui.settingRow(Lang.t("游戏模式"), modeBox,
                Lang.t("同时修改默认模式和当前玩家的模式。")));

        ComboBox<String> allowBox = Ui.combo(new String[]{Lang.t("不允许"), Lang.t("允许")}, info.allow == 1 ? 1 : 0);
        allowBox.setPrefWidth(120);
        allowBox.setDisable(!info.hasAllow);
        allowBox.setOnAction(e -> {
            int picked = allowBox.getSelectionModel().getSelectedIndex();
            if (picked < 0) return;
            LevelDat.SaveSettings req = new LevelDat.SaveSettings();
            req.allowCommands = picked;
            patchSaveLevel(save, req);
        });
        box.getChildren().add(Ui.settingRow(Lang.t("允许命令"), allowBox));

        ComboBox<String> diffBox = Ui.combo(new String[]{Lang.t("和平"), Lang.t("简单"), Lang.t("普通"), Lang.t("困难")},
                Math.max(0, Math.min(3, info.diffId)));
        diffBox.setPrefWidth(120);
        diffBox.setDisable(!info.hasDifficulty || info.hardcore);
        diffBox.setOnAction(e -> {
            int picked = diffBox.getSelectionModel().getSelectedIndex();
            if (picked < 0) return;
            LevelDat.SaveSettings req = new LevelDat.SaveSettings();
            req.difficulty = picked;
            patchSaveLevel(save, req);
        });
        box.getChildren().add(Ui.settingRow(Lang.t("难度"), diffBox));

        if (!info.hardcore) {
            Ui.Check lock = Ui.checkBox(Lang.t("锁定难度"), info.locked);
            lock.setDisable(!info.hasLock || !info.hasDifficulty);
            lock.setOnAction(() -> {
                LevelDat.SaveSettings req = new LevelDat.SaveSettings();
                req.difficultyLocked = lock.isSelected() ? 1 : 0;
                patchSaveLevel(save, req);
            });
            box.getChildren().add(lock);
        }

        Ui.Check hardcoreBox = Ui.checkBox(Lang.t("极限模式"), info.hardcore);
        hardcoreBox.setDisable(!info.hasHardcore);
        Ui.tooltip(hardcoreBox, "启用极限模式会把难度设为困难。");
        hardcoreBox.setOnAction(() -> {
            boolean on = hardcoreBox.isSelected();
            LevelDat.SaveSettings req = new LevelDat.SaveSettings();
            req.hardcore = on ? 1 : 0;
            if (on && info.hasDifficulty) req.difficulty = 3;
            patchSaveLevel(save, req);
        });
        box.getChildren().add(hardcoreBox);

        Ui.Check features = Ui.checkBox(Lang.t("生成建筑"), info.genFeatures == 1);
        features.setDisable(!info.hasGenerate);
        features.setOnAction(() -> {
            LevelDat.SaveSettings req = new LevelDat.SaveSettings();
            req.generateFeatures = features.isSelected() ? 1 : 0;
            patchSaveLevel(save, req);
        });
        box.getChildren().add(features);

        settings.add(box);
        return settings;
    }

    private void submitSaveName(Path save, SaveInfo info, TextField nameField) {
        String nv = nameField.getText() == null ? "" : nameField.getText().trim();
        if (nv.isEmpty()) {
            win.toast(Lang.t("修改失败"), Lang.t("名称不能为空。"), 2);
            return;
        }
        if (nv.codePointCount(0, nv.length()) > 64) {
            win.toast(Lang.t("修改失败"), Lang.t("名称不能超过 64 个字符。"), 2);
            return;
        }
        if (nv.equals(info.levelName)) return;
        LevelDat.SaveSettings req = new LevelDat.SaveSettings();
        req.levelName = nv;
        patchSaveLevel(save, req);
    }

    private Ui.Card buildSavePlayerCard(Map<String, Object> player) {
        if (player == null || player.isEmpty()) return null;
        List<Node> pr = new ArrayList<>();
        if (player.containsKey("playerGameType")) {
            pr.add(infoRow(Lang.t("游戏模式"), gameModeName((int) LevelDat.number(player, "playerGameType", 0))));
        }
        if (player.get("Health") instanceof Number n) {
            pr.add(infoRow(Lang.t("生命值"), String.format(java.util.Locale.ROOT, "%.1f / 20", n.doubleValue())));
        }
        if (player.get("foodLevel") instanceof Number n) {
            pr.add(infoRow(Lang.t("饥饿值"), Math.max(0, n.intValue()) + " / 20"));
        }
        if (player.get("foodSaturationLevel") instanceof Number n) {
            pr.add(infoRow(Lang.t("饱和度"), String.format(java.util.Locale.ROOT, "%.1f", n.doubleValue())));
        }
        if (player.get("XpLevel") instanceof Number n) {
            pr.add(infoRow(Lang.t("经验等级"), String.valueOf(n.intValue())));
        }
        String pos = posText(player.get("Pos"));
        if (!pos.isEmpty()) pr.add(infoRow(Lang.t("位置"), pos));
        int[] bed = spawnOf(player);
        if (bed != null) {
            Object dim = player.get("SpawnDimension");
            if (dim == null && player.get("respawn") instanceof Map<?, ?> rs) dim = rs.get("dimension");
            String dimText = dim == null ? "" : " · " + dim;
            pr.add(infoRow(Lang.t("床 / 重生锚位置"), bed[0] + ", " + bed[1] + ", " + bed[2] + dimText));
        }
        String death = deathText(player.get("LastDeathLocation"));
        if (!death.isEmpty()) pr.add(infoRow(Lang.t("上次死亡位置"), death));
        if (pr.isEmpty()) return null;
        Ui.Card pc = Ui.card(Lang.t("玩家信息"));
        VBox pb = new VBox(6);
        pb.setPadding(new Insets(4, 10, 4, 10));
        pb.getChildren().addAll(pr);
        pc.add(pb);
        VBox.setMargin(pc, new Insets(15, 0, 0, 0));
        return pc;
    }

    private static int[] spawnOf(Map<String, Object> data) {
        if (data == null) return null;
        if (data.get("SpawnX") instanceof Number && data.get("SpawnY") instanceof Number
                && data.get("SpawnZ") instanceof Number) {
            return new int[]{(int) LevelDat.number(data, "SpawnX", 0),
                    (int) LevelDat.number(data, "SpawnY", 0), (int) LevelDat.number(data, "SpawnZ", 0)};
        }
        Object spawnObj = data.get("spawn");
        if (!(spawnObj instanceof Map<?, ?>)) spawnObj = data.get("respawn");
        if (spawnObj instanceof Map<?, ?> spawn) {
            Object pos = spawn.get("pos");
            if (pos instanceof int[] arr && arr.length >= 3) return new int[]{arr[0], arr[1], arr[2]};
            if (pos instanceof List<?> list && list.size() >= 3
                    && list.get(0) instanceof Number && list.get(1) instanceof Number
                    && list.get(2) instanceof Number) {
                return new int[]{(int) Math.round(((Number) list.get(0)).doubleValue()),
                        (int) Math.round(((Number) list.get(1)).doubleValue()),
                        (int) Math.round(((Number) list.get(2)).doubleValue())};
            }
        }
        return null;
    }

    private static String coordText(double x, double y, double z) {
        return Math.round(x) + ", " + Math.round(y) + ", " + Math.round(z);
    }

    private static String posText(Object raw) {
        if (!(raw instanceof List<?> list) || list.size() < 3) return "";
        if (!(list.get(0) instanceof Number) || !(list.get(1) instanceof Number)
                || !(list.get(2) instanceof Number)) return "";
        return coordText(((Number) list.get(0)).doubleValue(), ((Number) list.get(1)).doubleValue(),
                ((Number) list.get(2)).doubleValue());
    }

    private static String deathText(Object raw) {
        if (!(raw instanceof Map<?, ?> map)) return "";
        String coords = "";
        Object pos = map.get("pos");
        if (pos instanceof int[] arr && arr.length >= 3) {
            coords = arr[0] + ", " + arr[1] + ", " + arr[2];
        } else if (pos instanceof List<?> list && list.size() >= 3) {
            if (list.get(0) instanceof Number && list.get(1) instanceof Number && list.get(2) instanceof Number) {
                coords = coordText(((Number) list.get(0)).doubleValue(), ((Number) list.get(1)).doubleValue(),
                        ((Number) list.get(2)).doubleValue());
            }
        }
        Object dim = map.get("dimension");
        if (coords.isEmpty()) return "";
        return dim == null ? coords : coords + " · " + dim;
    }

    private static String gameModeName(int id) {
        return switch (id) {
            case 1 -> Lang.t("创造");
            case 2 -> Lang.t("冒险");
            case 3 -> Lang.t("旁观");
            case 0 -> Lang.t("生存");
            default -> Lang.t("未知");
        };
    }

    private static String difficultyName(int id) {
        return switch (id) {
            case 0 -> Lang.t("和平");
            case 1 -> Lang.t("简单");
            case 2 -> Lang.t("普通");
            default -> Lang.t("困难");
        };
    }

    private static String formatPlayTime(long ticks) {
        if (ticks < 0) return Lang.t("未知");
        long seconds = ticks / 20;
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long mins = (seconds % 3600) / 60;
        long secs = seconds % 60;
        if (days > 0) return Lang.tf("%d 天 %d 小时", days, hours);
        if (hours > 0) return Lang.tf("%d 小时 %d 分钟", hours, mins);
        if (mins > 0) return Lang.tf("%d 分钟", mins);
        return Lang.tf("%d 秒", secs);
    }

    private HBox seedInfoRow(String version, Long seed) {
        Label key = Ui.label(Lang.t("种子"), 12, Theme.gray2);
        key.setMinWidth(88);
        key.setPrefWidth(88);
        Label text = Ui.label(seed == null ? Lang.t("未知") : String.valueOf(seed), 12.5, Theme.text);
        text.setWrapText(true);
        HBox.setHgrow(text, Priority.ALWAYS);
        StackPane copy = Ui.iconButton("copy", 24, 13, "复制种子", () -> {
            if (seed == null) return;
            javafx.scene.input.ClipboardContent cc = new javafx.scene.input.ClipboardContent();
            cc.putString(String.valueOf(seed));
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(cc);
            win.toast(Lang.t("已复制"), String.valueOf(seed), 1);
        });
        StackPane map = Ui.iconButton("map", 24, 13, "种子地图", () -> {
            if (seed != null) openSeedMap(version, seed);
        });
        if (seed == null) {
            copy.setDisable(true);
            map.setDisable(true);
        }
        HBox row = new HBox(6, key, text, copy, map);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private void openSeedMap(String version, long seed) {
        String ver = version == null ? "" : version.trim();
        boolean letters = false;
        for (int i = 0; i < ver.length(); i++) {
            if (Character.isLetter(ver.charAt(i))) {
                letters = true;
                break;
            }
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d+)\\.(\\d+)").matcher(ver);
        if (ver.isEmpty() || letters || !m.find()) {
            win.toast(Lang.t("种子地图"), Lang.t(ver.isEmpty()
                    ? "未知版本无法打开种子地图。" : "预览版或快照存档暂不支持打开种子地图。"), 2);
            return;
        }
        String used = ver.startsWith("1.21") ? ver.replace('.', '_') : m.group(1) + "_" + m.group(2);
        String url = "https://www.chunkbase.com/apps/seed-map#seed=" + seed
                + "&platform=java_" + used + "&dimension=overworld";
        try {
            Shell.openUrl(url);
        } catch (Exception e) {
            win.toast(Lang.t("打开链接失败"), e.getMessage() == null ? "" : e.getMessage(), 2);
        }
    }

    private static int difficultyOf(Map<String, Object> level, Map<?, ?> settings) {
        if (settings != null && settings.get("difficulty") != null) {
            String name = String.valueOf(settings.get("difficulty")).toLowerCase(java.util.Locale.ROOT);
            return switch (name) {
                case "peaceful" -> 0;
                case "easy" -> 1;
                case "hard" -> 3;
                default -> 2;
            };
        }
        return (int) LevelDat.number(level, "Difficulty", 2);
    }

    private static long mapNumber(Map<?, ?> map, Object key, long def) {
        Object value = map == null ? null : map.get(key);
        return value instanceof Number n ? n.longValue() : def;
    }

    private static final java.util.concurrent.ExecutorService SAVE_PATCH_POOL =
            Threads.idlePool(1, "TCL-SaveInfo-Patch");

    private void patchSaveLevel(Path save, LevelDat.SaveSettings changes) {
        if (changes == null) return;
        SAVE_PATCH_POOL.submit(() -> {
            String error = null;
            try {
                LevelDat.patchSaveSettings(save.resolve("level.dat"), changes);
                if (changes.playerGameType != null) {
                    LevelDat.patchPlayerGameTypes(save, changes.playerGameType);
                }
            } catch (Exception e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            final String fError = error;
            javafx.application.Platform.runLater(() -> {
                if (fError != null) {
                    win.toast(Lang.t("修改失败"), fError, 3);
                } else {
                    if (changes.levelName != null
                            && save.toAbsolutePath().normalize().toString().equals(data.savesCurrent)) {
                        data.savesCurrentTitle = changes.levelName;
                    }
                    win.toast(Lang.t("修改成功"), "", 1);
                }
                if ("instanceSetup".equals(win.currentKey)) win.refreshRight();
            });
        });
    }

    private void buildScreenshotsNew(VBox page, int gen) {
        page.setPadding(new Insets(10, 25, 10, 25));
        Path dir = instanceRoot().resolve("screenshots");
        Ui.Card quick = Ui.card("快捷操作");
        HBox qrow = new HBox(20);
        qrow.setPadding(new Insets(10, 10, 4, 10));
        qrow.getChildren().add(Ui.button("打开文件夹", Ui.BTN_THEME, () -> openInstanceSub("screenshots")));
        quick.add(qrow);
        VBox.setMargin(quick, new Insets(15, 0, 15, 0));
        page.getChildren().add(quick);

        FlowPane wall = new FlowPane(14, 14);
        wall.setPadding(new Insets(4, 8, 20, 8));
        wall.setAlignment(Pos.TOP_CENTER);
        wall.setPrefWrapLength(760);
        page.getChildren().add(wall);
        Ui.Loading shotsLoading = new Ui.Loading(220, 96, Lang.t("正在读取截图"));
        StackPane shotsLoadingBox = new StackPane(shotsLoading);
        shotsLoadingBox.setMinHeight(180);
        page.getChildren().add(shotsLoadingBox);
        shotsLoading.start();

        Threads.start("TCL-Shots-Scan", () -> {
            List<Path> shots = listFiles(dir, ".png", ".jpg", ".jpeg");
            shots.sort(Comparator.comparingLong((Path p) -> {
                try {
                    return Files.getLastModifiedTime(p).toMillis();
                } catch (Exception e) {
                    return 0L;
                }
            }).reversed());
            javafx.application.Platform.runLater(() -> {
                shotsLoading.stop();
                if (gen != rightBuildGen) return;
                shotsLoadingBox.setVisible(false);
                shotsLoadingBox.setManaged(false);
                if (shots.isEmpty()) {
                    Ui.Card card = Ui.card(null);
                    card.setMaxWidth(Region.USE_PREF_SIZE);
                    card.setContentPadding(new Insets(0));
                    VBox box = new VBox(0);
                    box.setPadding(new Insets(17, 20, 14, 20));
                    Label title = Ui.label(Lang.t("还没有截图"), 19, Theme.accentText());
                    Region line = new Region();
                    line.setMinHeight(2);
                    line.setMaxHeight(2);
                    line.setBackground(Ui.fill(Theme.accentText(), 0));
                    Label desc = Ui.label(Lang.t("游戏里按 F2 截图后会出现在这里。"), 12.5, Theme.gray1);
                    desc.setPadding(new Insets(10, 8, 0, 8));
                    StackPane btn = Ui.button(Lang.t("打开文件夹"), Ui.BTN_THEME, () -> openInstanceSub("screenshots"));
                    VBox.setMargin(btn, new Insets(14, 0, 4, 0));
                    box.getChildren().addAll(title, line, desc, btn);
                    card.add(box);
                    StackPane center = new StackPane(card);
                    center.setMinHeight(300);
                    center.setAlignment(Pos.CENTER);
                    page.getChildren().add(center);
                    return;
                }
                int limit = Math.min(shots.size(), 120);
                for (int i = 0; i < limit; i++) wall.getChildren().add(screenshotCard(shots.get(i)));
            });
        });
    }

    private Node screenshotCard(Path shot) {
        VBox card = new VBox(0);
        card.setPrefWidth(200);
        card.setBackground(Ui.glassFill(10));
        card.setBorder(Ui.glassBorder(10));
        card.setPadding(new Insets(9, 9, 6, 9));
        try {
            ImageView view = new ImageView(cachedScreenshot(shot));
            view.setFitWidth(182);
            view.setFitHeight(102);
            view.setPreserveRatio(true);
            view.setSmooth(true);
            StackPane imageBox = new StackPane(view);
            imageBox.setMinSize(182, 102);
            imageBox.setPrefSize(182, 102);
            imageBox.setMaxSize(182, 102);
            Rectangle clip = new Rectangle(182, 102);
            clip.setArcWidth(8);
            clip.setArcHeight(8);
            imageBox.setClip(clip);
            imageBox.setCursor(javafx.scene.Cursor.HAND);
            imageBox.setOnMouseClicked(e -> showScreenshotPreview(shot));
            card.getChildren().add(imageBox);
        } catch (Exception e) {
            Label fail = Ui.label(shot.getFileName().toString(), 11, Theme.gray3);
            fail.setWrapText(true);
            card.getChildren().add(fail);
        }
        HBox btns = new HBox(4);
        btns.setAlignment(Pos.CENTER);
        btns.setPadding(new Insets(5, 0, 0, 0));
        btns.getChildren().addAll(
                Ui.listAction("folder-open", 25, 14, Lang.t("打开"), () -> Shell.openFolder(shot.toString())),
                Ui.listAction("trash-2", 25, 14, Lang.t("删除"), () -> {
                    Dialogs.confirm(win, Lang.t("删除截图"), Lang.tf("确定要删除 %s 吗？", shot.getFileName()), () -> {
                        Threads.start("TCL-Shot-Delete", () -> {
                            boolean ok = Shell.deleteToRecycleBin(shot.toString());
                            if (!ok) {
                                try {
                                    Files.deleteIfExists(shot);
                                    ok = true;
                                } catch (Exception ignored) {
                                }
                            }
                            final boolean done = ok;
                            javafx.application.Platform.runLater(() -> {
                                if (done) win.toast(Lang.t("已删除"), shot.getFileName().toString(), 1);
                                else win.toast(Lang.t("删除失败"), shot.getFileName().toString(), 3);
                                if ("instanceSetup".equals(win.currentKey)) win.refreshRight();
                            });
                        });
                    }, true);
                }),
                Ui.listAction("copy", 25, 14, Lang.t("复制"), () -> copyScreenshotToClipboard(shot)));
        card.getChildren().add(btns);
        return card;
    }

    private void showScreenshotPreview(Path shot) {
        String name = shot.getFileName().toString();
        Threads.start("TCL-Shot-Preview", () -> {
            javafx.scene.image.Image img = null;
            try {
                img = new javafx.scene.image.Image(shot.toUri().toString(), 1920, 1440, true, true, false);
            } catch (Exception ignored) {
            }
            final javafx.scene.image.Image loaded = img;
            javafx.application.Platform.runLater(() -> {
                if (loaded == null || loaded.isError() || loaded.getWidth() <= 0 || loaded.getHeight() <= 0) {
                    win.toast(Lang.t("无法打开截图"), name, 3);
                    return;
                }
                javafx.geometry.Rectangle2D bounds = javafx.stage.Screen.getPrimary().getVisualBounds();
                double maxW = Math.max(240, Math.min(960, bounds.getWidth() * 0.72));
                double maxH = Math.max(180, Math.min(680, bounds.getHeight() * 0.68));
                double scale = Math.min(1, Math.min(maxW / loaded.getWidth(), maxH / loaded.getHeight()));
                ImageView view = new ImageView(loaded);
                view.setFitWidth(loaded.getWidth() * scale);
                view.setFitHeight(loaded.getHeight() * scale);
                view.setPreserveRatio(true);
                view.setSmooth(true);
                StackPane frame = new StackPane(view);
                frame.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
                VBox card = Dialogs.msgCard(name);
                VBox body = new VBox(12);
                body.setPadding(new Insets(15, 7, 6, 7));
                body.getChildren().add(frame);
                FlowPane actions = Ui.buttonRow(12);
                actions.setAlignment(Pos.CENTER_RIGHT);
                actions.getChildren().addAll(
                        Ui.button("复制图片", Ui.BTN_THEME, () -> copyScreenshotToClipboard(shot)),
                        Ui.button("关闭", Ui.BTN_NORMAL, win::closeModal));
                VBox.setMargin(actions, new Insets(4, 7, 0, 7));
                card.getChildren().addAll(body, actions);
                win.showModal(card);
            });
        });
    }

    private void buildServerNew(VBox page) {
        page.setPadding(new Insets(25, 25, 15, 25));
        try {
            List<Servers.Entry> read = Servers.listRead(instanceRoot());
            serverList.clear();
            serverList.addAll(read);
            serverListSafe = true;
        } catch (Exception e) {
            serverListSafe = false;
            win.toast("读取服务器列表失败", e.getMessage(), 3);
        }
        final List<Runnable> pingJobs = new ArrayList<>();
        Runnable doPingAll = () -> {
            for (Runnable job : pingJobs) job.run();
        };
        Ui.Card manage = Ui.card(null);
        manage.setContentPadding(new Insets(0));
        FlowPane bar = new FlowPane(15, 0);
        bar.setPadding(new Insets(8, 12, 9, 12));
        HBox refreshAll = Ui.iconTextButton("refresh-cw", Lang.t("刷新全部"), true, doPingAll);
        HBox addBtn = Ui.iconTextButton("plus", Lang.t("添加服务器"), false, this::addServerDialog);
        bar.getChildren().addAll(refreshAll, addBtn);
        manage.add(bar);
        VBox.setMargin(manage, new Insets(0, 0, 15, 0));
        page.getChildren().add(manage);

        if (serverList.isEmpty()) {
            Ui.Card card = Ui.card(null);
            card.setMaxWidth(Region.USE_PREF_SIZE);
            card.setContentPadding(new Insets(0));
            VBox box = new VBox(0);
            box.setPadding(new Insets(17, 20, 14, 20));
            Label title = Ui.label("还没有服务器", 19, Theme.accentText());
            Region line = new Region();
            line.setMinHeight(2);
            line.setMaxHeight(2);
            line.setBackground(Ui.fill(Theme.accentText(), 0));
            Label desc = Ui.label("在游戏中添加的多人服务器会显示在这里。", 12.5, Theme.gray1);
            desc.setPadding(new Insets(10, 8, 0, 8));
            FlowPane btns = new FlowPane(10, 8);
            btns.setAlignment(Pos.CENTER);
            btns.setPadding(new Insets(18, 10, 6, 10));
            btns.getChildren().addAll(
                    Ui.button("刷新列表", Ui.BTN_THEME, () -> win.refreshRightWithLoading()),
                    Ui.button("添加服务器", Ui.BTN_NORMAL, this::addServerDialog));
            box.getChildren().addAll(title, line, desc, btns);
            card.add(box);
            StackPane center = new StackPane(card);
            center.setMinHeight(320);
            center.setAlignment(Pos.CENTER);
            page.getChildren().add(center);
            return;
        }
        Ui.Card listCard = Ui.card("找到的服务器");
        VBox rows = new VBox();
        rows.setPadding(new Insets(4, 8, 8, 8));
        listCard.add(rows);
        page.getChildren().add(listCard);
        for (Servers.Entry entry : serverList) {
            rows.getChildren().add(serverRow(entry, pingJobs));
        }
        doPingAll.run();
    }

    private Node serverRow(Servers.Entry entry, List<Runnable> pingJobs) {
        HBox row = new HBox(8);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMinHeight(44);
        row.setPrefHeight(44);
        row.setMaxHeight(48);
        row.setPadding(new Insets(2, 4, 2, 4));
        row.setBackground(Ui.fill(Color.TRANSPARENT, 4));
        StackPane icon = new StackPane();
        icon.setMinSize(34, 34);
        icon.setPrefSize(34, 34);
        icon.setMaxSize(34, 34);
        Image img = decodeIcon(entry.icon);
        if (img != null) {
            ImageView view = new ImageView(img);
            view.setFitWidth(34);
            view.setFitHeight(34);
            view.setPreserveRatio(true);
            Rectangle clip = new Rectangle(34, 34);
            clip.setArcWidth(12);
            clip.setArcHeight(12);
            view.setClip(clip);
            icon.getChildren().add(view);
        } else {
            icon.getChildren().add(Theme.icon("server", 20, Theme.gray3));
        }
        icon.setMouseTransparent(true);
        VBox texts = new VBox(1);
        texts.setMinWidth(0);
        texts.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(texts, Priority.ALWAYS);
        Label name = Ui.label(entry.name == null || entry.name.isEmpty() ? Lang.t("未命名服务器") : entry.name, 14, Theme.text);
        name.setTextOverrun(OverrunStyle.ELLIPSIS);
        name.setMinWidth(0);
        name.setMaxWidth(Double.MAX_VALUE);
        Label status = Ui.label("", 12, Theme.gray3);
        status.setTextOverrun(OverrunStyle.ELLIPSIS);
        status.setMinWidth(0);
        status.setMaxWidth(Double.MAX_VALUE);
        texts.getChildren().addAll(name, status);
        Label motd = Ui.label("", 12, Theme.gray4);
        motd.setWrapText(true);
        motd.setMaxWidth(300);
        motd.setMinWidth(60);
        HBox buttons = new HBox(4);
        buttons.setAlignment(Pos.CENTER_RIGHT);
        StackPane playBtn = Ui.listAction("play", 25, 14, Lang.t("进入"), () -> launchToServer(entry));
        StackPane menuBtn = Ui.listAction("settings", 25, 14, Lang.t("更多操作"), null);
        buttons.getChildren().addAll(playBtn, menuBtn);
        row.getChildren().addAll(icon, texts, motd, buttons);
        Runnable job = () -> {
            status.setText(Lang.t("查询中……"));
            status.setTextFill(Theme.gray3);
            Threads.start("TCL-Ping-One", () -> {
                Servers.PingResult r = Servers.ping(entry.ip, 3000);
                javafx.application.Platform.runLater(() -> {
                    if (status.getScene() == null) return;
                    if (r.online) {
                        status.setText(Lang.t("在线") + "  " + r.players + "/" + r.maxPlayers + " · " + r.latency + "ms");
                        status.setTextFill(Theme.green);
                        if (r.motd != null && !r.motd.isEmpty()) motd.setText(r.motd);
                    } else {
                        status.setText(Lang.t("离线"));
                        status.setTextFill(Theme.gray3);
                    }
                });
            });
        };
        pingJobs.add(job);
        menuBtn.setOnMouseClicked(e -> showServerMenu(menuBtn, entry, job));
        return row;
    }

    private void showServerMenu(Node anchor, Servers.Entry entry, Runnable job) {
        Ui.menuCard(anchor,
                Ui.MenuRow.of(Lang.t("刷新"), "refresh-cw", job),
                Ui.MenuRow.of(Lang.t("复制服务器地址"), "copy", () -> {
                    javafx.scene.input.ClipboardContent cc = new javafx.scene.input.ClipboardContent();
                    cc.putString(entry.ip == null ? "" : entry.ip);
                    javafx.scene.input.Clipboard.getSystemClipboard().setContent(cc);
                    win.toast(Lang.t("已复制服务器地址！"), "", 1);
                }),
                Ui.MenuRow.of(Lang.t("编辑"), "pencil", () -> editServerDialog(entry, () -> win.refreshRight())),
                Ui.MenuRow.of(Lang.t("移除"), "trash-2", () -> Dialogs.confirm(win, Lang.t("删除服务器"),
                        Lang.tf("确定要删除服务器“%s”吗？", entry.name), () -> {
                            serverList.remove(entry);
                            saveServers();
                            win.refreshRight();
                            win.toast(Lang.t("服务器已删除！"), "", 1);
                        }, true)));
    }
}
