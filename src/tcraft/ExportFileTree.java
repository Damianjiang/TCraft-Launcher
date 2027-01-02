package tcraft;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class ExportFileTree {

    private static final int MAX_NODES = 6000;
    private static final int MAX_DEPTH = 12;
    private static final List<String> HIDDEN = List.of(
            "usernamecache.json", "usercache.json",
            "launcher_profiles.json", "launcher.pack.lzma",
            "launcher_accounts.json", "launcher_cef_log.txt", "launcher_log.txt",
            "launcher_msa_credentials.bin", "launcher_settings.json", "launcher_ui_state.json",
            "realms_persistence.json", "webcache2", "treatment_tags.json",
            "clientId.txt",
            "backup", "pack.json", "launcher.jar", "cache", "modpack.cfg",
            "log4j2.xml", "instance-game-settings.json",
            "manifest.json", "minecraftinstance.json", ".curseclient", "modrinth.index.json",
            ".fabric", ".mixin.out", ".optifine",
            "jars", "logs", "versions", "assets", "libraries", "crash-reports", "NVIDIA", "AMD",
            "screenshots", "natives", "native", "$native", "$natives", "server-resource-packs",
            "command_history.txt", "downloads", "essential", "asm", "backups", "TCNodeTracker",
            "CustomDISkins", "data", "CustomSkinLoader/caches", "debug", ".replay_cache",
            "replay_recordings", "replay_videos", "irisUpdateInfo.json", "modernfix",
            "modtranslations", "journeymap/data", "mods/.connector",
            ".git", ".tcl", "tcl", "TCL", "structureCacheV1", "avatar-cache", "cosmetic-cache");
    private static final List<String> SUGGESTED_OFF = List.of(
            "fonts", "saves", "servers.dat", "options.txt", "blueprints",
            "optionsof.txt", "journeymap", "schematics", "optionsshaders.txt", "mods/VoxelMods");
    private static final Map<String, String> COMMENTS = Map.ofEntries(
            Map.entry("saves/", "存档"),
            Map.entry("mods/", "Mod"),
            Map.entry("config/", "Mod 设置"),
            Map.entry("resourcepacks/", "资源包"),
            Map.entry("shaderpacks/", "光影包"),
            Map.entry("servers.dat", "服务器列表"),
            Map.entry("options.txt", "游戏本体设置"),
            Map.entry("optionsof.txt", "OptiFine 设置"),
            Map.entry("optionsshaders.txt", "OptiFine 设置"));

    private final Path root;
    private final String versionHint;
    private final Runnable onChange;
    private final Item rootItem;
    private final List<String> hiddenPaths = new ArrayList<>();
    private final VBox view = new VBox(8);
    private final VBox rowsBox = new VBox(1);
    private final Label summary = Ui.label("", 12, Theme.gray2);
    private int nodeCount;
    private boolean truncated;

    ExportFileTree(Path instanceRoot, String versionHint, Set<String> savedSelection, Runnable onChange) {
        this.root = instanceRoot.toAbsolutePath().normalize();
        this.versionHint = versionHint == null ? "" : versionHint;
        this.onChange = onChange;
        this.rootItem = new Item(null, "", "", true, this.root);
        rootItem.expanded = true;
        scan(rootItem, 0);
        computeLeafTotal(rootItem);
        if (savedSelection != null) applySelection(rootItem, savedSelection);
        else applyDefaults(rootItem);
        buildUi();
    }

    Node node() {
        return view;
    }

    Set<String> selectedFiles() {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (Item child : rootItem.children) collectFiles(child, out);
        return out;
    }

    List<String> selectedRulePaths() {
        List<String> out = new ArrayList<>();
        for (Item child : rootItem.children) collectRulePaths(child, out);
        return out;
    }

    List<String> hiddenPaths() {
        return new ArrayList<>(hiddenPaths);
    }

    private void buildUi() {
        HBox tools = new HBox(8);
        tools.setAlignment(Pos.CENTER_LEFT);
        tools.getChildren().addAll(
                Ui.button("全选", Ui.BTN_NORMAL, () -> {
                    setSubtree(rootItem, true);
                    refreshRows();
                    changed();
                }),
                Ui.button("取消全选", Ui.BTN_NORMAL, () -> {
                    setSubtree(rootItem, false);
                    refreshRows();
                    changed();
                }),
                Ui.button("还原为默认", Ui.BTN_NORMAL, () -> {
                    applyDefaults(rootItem);
                    refreshRows();
                    changed();
                }));
        Region gap = Ui.spacer();
        HBox.setHgrow(gap, Priority.ALWAYS);
        tools.getChildren().addAll(gap, summary);

        Label hint = Ui.label("选中你想加到整合包中的文件或文件夹", 12, Theme.gray2);
        hint.setWrapText(true);
        view.getChildren().addAll(tools, hint);
        if (truncated) {
            Label warn = Ui.label(Lang.tf("目录项过多，仅显示前 %d 项。", MAX_NODES), 11.5, Theme.gray2);
            warn.setWrapText(true);
            view.getChildren().add(warn);
        }

        rowsBox.setFillWidth(true);
        rowsBox.setMaxWidth(Double.MAX_VALUE);
        view.setFillWidth(true);
        view.setMaxWidth(Double.MAX_VALUE);
        if (rootItem.children.isEmpty()) {
            Label none = Ui.label("没有可导出的文件", 12.5, Theme.gray2);
            none.setPadding(new Insets(8, 4, 8, 4));
            view.getChildren().add(none);
        } else {
            view.getChildren().add(rowsBox);
            rebuildRows();
        }
        updateSummary();
    }

    private void scan(Item parent, int depth) {
        if (depth >= MAX_DEPTH) {
            truncated = true;
            return;
        }
        List<Path> entries = new ArrayList<>();
        try (var stream = Files.list(parent.path)) {
            stream.forEach(entries::add);
        } catch (Exception ignored) {
            return;
        }
        List<Path> dirs = new ArrayList<>();
        List<Path> files = new ArrayList<>();
        for (Path p : entries) {
            try {
                if (Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) dirs.add(p);
                else files.add(p);
            } catch (Exception ignored) {
            }
        }
        Comparator<Path> byName = Comparator.comparing(p -> p.getFileName().toString(),
                String.CASE_INSENSITIVE_ORDER);
        dirs.sort(byName);
        files.sort(byName);
        entries.clear();
        entries.addAll(dirs);
        entries.addAll(files);
        for (Path path : entries) {
            if (nodeCount >= MAX_NODES) {
                truncated = true;
                break;
            }
            if (Files.isSymbolicLink(path)) continue;
            String name = path.getFileName().toString();
            boolean dir;
            try {
                dir = Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS);
            } catch (Exception e) {
                continue;
            }
            String rel = parent.rel.isEmpty() ? name : parent.rel + "/" + name;
            if (isHidden(rel, name, dir)) {
                if (dir || !genericHiddenFile(name)) hiddenPaths.add(dir ? rel + "/" : rel);
                continue;
            }
            nodeCount++;
            Item item = new Item(parent, name, rel, dir, path);
            if (dir) {
                scan(item, depth + 1);
                if (item.children.isEmpty()) continue;
            } else {
                item.defaultSelected = !suggestedOff(rel, false);
                try {
                    item.size = Files.size(path);
                } catch (Exception ignored) {
                }
            }
            parent.children.add(item);
        }
    }

    private boolean isHidden(String rel, String name, boolean dir) {
        String lower = rel.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".log") || lower.endsWith(".dat_old") || lower.endsWith(".old")
                || lower.endsWith(".bakacoreinfo")) return true;
        if (!dir) {
            if (name.equals(".DS_Store") || name.equals("desktop.ini") || name.equals("Thumbs.db")
                    || name.startsWith("._")) return true;
            if (!versionHint.isEmpty()) {
                int dot = name.lastIndexOf('.');
                String stem = dot > 0 ? name.substring(0, dot) : name;
                if (stem.equals(versionHint)) return true;
            }
        }
        String pathKey = dir ? rel + "/" : rel;
        for (String entry : HIDDEN) {
            if (dir) {
                if (pathKey.startsWith(entry + "/")) return true;
            } else if (pathKey.equals(entry)) {
                return true;
            }
        }
        return false;
    }

    private static boolean genericHiddenFile(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".log") || lower.endsWith(".dat_old") || lower.endsWith(".old")
                || lower.endsWith(".bakacoreinfo") || name.equals("log4j2.xml");
    }

    private static boolean suggestedOff(String rel, boolean dir) {
        String key = dir ? rel + "/" : rel;
        for (String entry : SUGGESTED_OFF) {
            if (dir) {
                if (key.startsWith(entry + "/")) return true;
            } else if (key.equals(entry)) {
                return true;
            }
        }
        return false;
    }

    private void computeLeafTotal(Item item) {
        if (!item.dir) {
            item.leafTotal = 1;
            return;
        }
        int total = 0;
        for (Item child : item.children) {
            computeLeafTotal(child);
            total += child.leafTotal;
        }
        item.leafTotal = total;
    }

    private void applyDefaults(Item item) {
        if (!item.dir) {
            item.selected = item.defaultSelected;
            item.indeterminate = false;
            return;
        }
        for (Item child : item.children) applyDefaults(child);
        recompute(item);
    }

    private void applySelection(Item item, Set<String> selected) {
        if (!item.dir) {
            item.selected = selected.contains(item.rel);
            item.indeterminate = false;
            return;
        }
        for (Item child : item.children) applySelection(child, selected);
        recompute(item);
    }

    private void recompute(Item item) {
        if (!item.dir) return;
        int selected = 0;
        for (Item child : item.children) {
            selected += child.dir ? selectedLeafCount(child) : (child.selected ? 1 : 0);
        }
        item.selected = item.leafTotal > 0 && selected == item.leafTotal;
        item.indeterminate = selected > 0 && selected < item.leafTotal;
    }

    private int selectedLeafCount(Item item) {
        if (!item.dir) return item.selected ? 1 : 0;
        int total = 0;
        for (Item child : item.children) total += selectedLeafCount(child);
        return total;
    }

    private void setSubtree(Item item, boolean selected) {
        if (!item.dir) {
            item.selected = selected;
            item.indeterminate = false;
            return;
        }
        for (Item child : item.children) setSubtree(child, selected);
        item.selected = selected;
        item.indeterminate = false;
    }

    private void toggle(Item item) {
        boolean target = item.dir ? (item.indeterminate || !item.selected) : !item.selected;
        setSubtree(item, target);
        Item parent = item.parent;
        while (parent != null) {
            recompute(parent);
            parent = parent.parent;
        }
        refreshRows();
        changed();
    }

    private void refreshRows() {
        for (Node node : rowsBox.getChildren()) {
            if (node instanceof HBox row && row.getProperties().get("exportItem") instanceof Item item) {
                updateVisual(item);
                updateIcon(item);
            }
        }
    }

    private void rebuildRows() {
        List<Node> rows = new ArrayList<>();
        for (Item child : rootItem.children) addVisible(child, rows);
        rowsBox.getChildren().setAll(rows);
    }

    private void addVisible(Item item, List<Node> rows) {
        rows.add(rowFor(item));
        if (item.dir && item.expanded) {
            for (Item child : item.children) addVisible(child, rows);
        }
    }

    private HBox rowFor(Item item) {
        if (item.row != null) return item.row;
        HBox row = new HBox(5);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMinHeight(28);
        row.setPrefHeight(28);
        row.setMaxHeight(28);
        row.setPadding(new Insets(0, 8, 0, 6 + depthOf(item) * 16));
        row.setBackground(Ui.fill(Color.TRANSPARENT, 4));
        row.setCursor(Cursor.HAND);
        row.getProperties().put("exportItem", item);

        if (item.dir) {
            StackPane arrow = new StackPane();
            arrow.setMinSize(18, 18);
            arrow.setPrefSize(18, 18);
            arrow.setMaxSize(18, 18);
            arrow.setCursor(Cursor.HAND);
            arrow.setOnMouseClicked(e -> {
                item.expanded = !item.expanded;
                e.consume();
                updateIcon(item);
                rebuildRows();
            });
            item.arrowBox = arrow;
            row.getChildren().add(arrow);
        } else {
            Region pad = new Region();
            pad.setMinSize(18, 18);
            pad.setPrefSize(18, 18);
            pad.setMaxSize(18, 18);
            pad.setMouseTransparent(true);
            row.getChildren().add(pad);
        }

        StackPane box = new StackPane();
        box.setMinSize(18, 18);
        box.setPrefSize(18, 18);
        box.setMaxSize(18, 18);
        box.setMouseTransparent(true);
        SVGPath check = new SVGPath();
        check.setContent("M0,6L1.5,4.5 4.5,7.5 10.5,1.5 12,3 4.5,10.5 0,6z");
        check.setFill(Theme.accentText());
        check.setMouseTransparent(true);
        Region minus = new Region();
        minus.setMinSize(10, 2);
        minus.setPrefSize(10, 2);
        minus.setMaxSize(10, 2);
        minus.setBackground(Ui.fill(Theme.accentText(), 1));
        minus.setMouseTransparent(true);
        box.getChildren().addAll(check, minus);
        item.box = box;
        item.check = check;
        item.minus = minus;
        row.getChildren().add(box);

        StackPane iconBox = new StackPane();
        iconBox.setMinSize(18, 18);
        iconBox.setPrefSize(18, 18);
        iconBox.setMaxSize(18, 18);
        iconBox.setMouseTransparent(true);
        item.iconBox = iconBox;
        row.getChildren().add(iconBox);

        Label name = Ui.label("", 12.5, Theme.text);
        name.setText(item.name);
        name.setTextOverrun(OverrunStyle.ELLIPSIS);
        name.setMinWidth(0);
        HBox.setHgrow(name, Priority.ALWAYS);
        row.getChildren().add(name);

        String commentKey = COMMENTS.get(item.rel + (item.dir ? "/" : ""));
        if (commentKey != null) {
            Label comment = Ui.label(commentKey, 11, Theme.gray3);
            comment.setMinWidth(0);
            comment.setMaxWidth(150);
            comment.setTextOverrun(OverrunStyle.ELLIPSIS);
            comment.setOpacity(0.85);
            row.getChildren().add(comment);
        }
        if (!item.dir) {
            Label size = Ui.label("", 11, Theme.gray3);
            size.setText(InstanceUpgrade.human(item.size));
            size.setMinWidth(58);
            size.setAlignment(Pos.CENTER_RIGHT);
            row.getChildren().add(size);
        }

        row.setOnMouseEntered(e -> row.setBackground(Ui.fill(Theme.listHoverBg, 4)));
        row.setOnMouseExited(e -> row.setBackground(Ui.fill(Color.TRANSPARENT, 4)));
        row.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) toggle(item);
            e.consume();
        });
        item.row = row;
        updateIcon(item);
        updateVisual(item);
        return row;
    }

    private void updateIcon(Item item) {
        if (item.arrowBox != null) {
            item.arrowBox.getChildren().setAll(
                    Theme.icon(item.expanded ? "chevron-down" : "chevron-right", 13, Theme.gray3));
        }
        if (item.iconBox != null) {
            item.iconBox.getChildren().setAll(
                    Theme.icon(item.dir ? (item.expanded ? "folder-open" : "folder") : "file-box", 15, Theme.gray3));
        }
    }

    private void updateVisual(Item item) {
        if (item.box == null) return;
        boolean on = item.selected || item.indeterminate;
        item.box.setBackground(Ui.fill(Theme.halfWhite, 3));
        item.box.setBorder(Ui.border(on ? Theme.accentText() : Theme.text, 3, 1.1));
        item.check.setVisible(item.selected);
        item.minus.setVisible(item.indeterminate);
    }

    private int depthOf(Item item) {
        int depth = 0;
        Item p = item.parent;
        while (p != null && p.parent != null) {
            depth++;
            p = p.parent;
        }
        return depth;
    }

    private void collectFiles(Item item, Set<String> out) {
        if (!item.dir) {
            if (item.selected) out.add(item.rel);
            return;
        }
        for (Item child : item.children) collectFiles(child, out);
    }

    private void collectRulePaths(Item item, List<String> out) {
        if (!item.dir) {
            if (item.selected) out.add(item.rel);
            return;
        }
        if (item.selected) {
            out.add(item.rel + "/");
            return;
        }
        if (item.indeterminate) {
            for (Item child : item.children) collectRulePaths(child, out);
        }
    }

    private void changed() {
        updateSummary();
        if (onChange != null) onChange.run();
    }

    private void updateSummary() {
        summary.setText(Lang.tf("已选择 %d 个文件", selectedFiles().size()));
    }

    private static final class Item {
        final Item parent;
        final String name;
        final String rel;
        final boolean dir;
        final Path path;
        final List<Item> children = new ArrayList<>();
        long size;
        int leafTotal;
        boolean defaultSelected;
        boolean selected;
        boolean indeterminate;
        boolean expanded;
        HBox row;
        StackPane box;
        SVGPath check;
        Region minus;
        StackPane arrowBox;
        StackPane iconBox;

        Item(Item parent, String name, String rel, boolean dir, Path path) {
            this.parent = parent;
            this.name = name;
            this.rel = rel;
            this.dir = dir;
            this.path = path;
        }
    }
}
