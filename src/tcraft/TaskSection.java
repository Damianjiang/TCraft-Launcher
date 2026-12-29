package tcraft;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Set;

// Task management is a section of the More page, not a subpage.
// Mirrors the mobile layout: totals, active queue with cancel actions, and history with paging.
final class TaskSection {

    private static final int PAGE_SIZE = 10;
    private static final SimpleDateFormat STAMP = new SimpleDateFormat("MM-dd HH:mm", Locale.ROOT);

    private final MainWindow win;
    private final Label overallValue;
    private final Label speedValue;
    private final VBox queueRows = new VBox(8);
    private final VBox historyRows = new VBox(0);
    private final HBox pagerHost = new HBox();
    private StackPane multiBtn;
    private StackPane delSelectedBtn;
    private final Set<Tasks.Task> picked = new LinkedHashSet<>();
    private final Map<Tasks.Task, Ui.Check> picks = new HashMap<>();
    private Label selectedLabel;
    private final boolean[] multiMode = {false};
    private final int[] pageNo = {0};
    private String lastQueueSig = "";
    private String lastHistorySig = "";

    private TaskSection(MainWindow win, VBox page) {
        this.win = win;

        Ui.pageHeader(page, "任务管理", "查看与管理历史任务。", 20);

        Ui.Card stats = Ui.card("任务统计");
        overallValue = Ui.bold("0%", 20, Theme.text);
        speedValue = Ui.bold("0 B/s", 20, Theme.text);
        HBox row = new HBox(14, statCell("总进度", overallValue), statCell("总速度", speedValue));
        row.setMaxWidth(Double.MAX_VALUE);
        stats.add(row);
        page.getChildren().add(stats);
        cardGap(stats);

        Ui.Card queue = Ui.card("任务队列");
        queueRows.setMinWidth(0);
        queueRows.setMaxWidth(Double.MAX_VALUE);
        queue.add(queueRows);
        page.getChildren().add(queue);
        cardGap(queue);

        Ui.Card history = Ui.card("历史任务");
        multiBtn = Ui.button("多选", Ui.BTN_NORMAL, () -> {
            multiMode[0] = !multiMode[0];
            if (!multiMode[0]) picked.clear();
            setButtonText(multiBtn, multiMode[0] ? "完成" : "多选");
            delSelectedBtn.setVisible(multiMode[0]);
            delSelectedBtn.setManaged(multiMode[0]);
            renderHistory();
        });
        delSelectedBtn = Ui.button("删除所选", Ui.BTN_RED, this::deleteSelected);
        delSelectedBtn.setVisible(false);
        delSelectedBtn.setManaged(false);
        FlowPane actions = Ui.buttonRow(6, multiBtn, delSelectedBtn,
                Ui.button("全部删除", Ui.BTN_NORMAL, this::deleteAll));
        actions.setAlignment(Pos.CENTER_LEFT);
        historyRows.setMinWidth(0);
        historyRows.setMaxWidth(Double.MAX_VALUE);
        pagerHost.setMinWidth(0);
        pagerHost.setMaxWidth(Double.MAX_VALUE);
        history.add(actions, historyRows, pagerHost);
        page.getChildren().add(history);

        refresh();
        Timeline timer = new Timeline(new KeyFrame(Duration.millis(320), e -> {
            if (Ui.isDisplayed(page)) refresh();
        }));
        timer.setCycleCount(Timeline.INDEFINITE);
        // Keep the 320ms pulse stopped whenever the section is collapsed, hidden or off-scene.
        Ui.watchDisplayed(page, () -> {
            boolean run = Ui.isDisplayed(page);
            boolean running = timer.getStatus() == javafx.animation.Animation.Status.RUNNING;
            if (run && !running) timer.play();
            else if (!run && running) timer.stop();
        });
    }

    static TaskSection build(MainWindow win, VBox page) {
        return new TaskSection(win, page);
    }

    private static void cardGap(Ui.Card card) {
        VBox.setMargin(card, new Insets(0, 0, 10, 0));
    }

    private static Node statCell(String title, Label value) {
        VBox box = new VBox(7, Ui.label(title, 12, Theme.accent), value);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setMinWidth(0);
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private static void setButtonText(StackPane btn, String text) {
        if (btn.getChildren().get(0) instanceof Label lab) lab.setText(Lang.t(text));
    }

    private void refresh() {
        double overall = Tasks.INSTANCE.overall();
        overallValue.setText(String.format(Locale.ROOT, "%d%%", Math.round(overall * 100)));
        speedValue.setText(Tasks.INSTANCE.hasActive() ? Downloader.speed(NetSpeed.current()) : "0 B/s");
        String qs = queueSig();
        if (!qs.equals(lastQueueSig)) {
            lastQueueSig = qs;
            rebuildQueue();
        }
        String hs = historySig();
        if (!hs.equals(lastHistorySig)) {
            lastHistorySig = hs;
            renderHistory();
        }
    }

    private String queueSig() {
        StringBuilder sb = new StringBuilder();
        for (Tasks.Task t : Tasks.INSTANCE.active()) {
            sb.append(t.title).append(':').append(t.state).append(':')
                    .append(Math.round(t.progress * 100)).append(':').append(t.stage).append(':')
                    .append(t.speed).append(':').append(t.threads).append(':')
                    .append(t.remainingFiles).append('|');
        }
        return sb.toString();
    }

    private String historySig() {
        StringBuilder sb = new StringBuilder();
        for (Tasks.Task t : history()) {
            sb.append(t.title).append(':').append(t.state).append(':').append(t.stage).append('|');
        }
        return sb.append(multiMode[0]).append(':').append(picked.size()).append(':').append(pageNo[0]).toString();
    }

    private List<Tasks.Task> history() {
        List<Tasks.Task> out = new ArrayList<>();
        for (Tasks.Task t : Tasks.INSTANCE.list) if (t.state != Tasks.State.RUNNING) out.add(t);
        out.sort((a, b) -> Long.compare(b.created, a.created));
        return out;
    }

    private void rebuildQueue() {
        queueRows.getChildren().clear();
        List<Tasks.Task> active = Tasks.INSTANCE.active();
        if (active.isEmpty()) {
            queueRows.getChildren().add(Ui.label("暂无安装任务。", 12, Theme.gray2));
            return;
        }
        for (int i = 0; i < active.size(); i++) {
            Tasks.Task t = active.get(i);
            VBox info = new VBox(2,
                    Ui.bold(PageTasks.taskText(t.title), 12.5, Theme.text),
                    Ui.label(PageTasks.taskText(t.stage) + "（"
                            + Math.round(Math.max(0, Math.min(1, t.progress)) * 100) + "%）", 11, Theme.gray2));
            info.setMinWidth(0);
            HBox.setHgrow(info, Priority.ALWAYS);
            HBox row = new HBox(8, info, Ui.button("取消", Ui.BTN_NORMAL, t::cancel));
            row.setAlignment(Pos.CENTER_LEFT);
            row.setMinWidth(0);
            row.setMaxWidth(Double.MAX_VALUE);
            queueRows.getChildren().add(row);
            if (t.state == Tasks.State.RUNNING) queueRows.getChildren().add(progressRow(t));
            if (i != active.size() - 1) queueRows.getChildren().add(divider());
        }
        // Show this button only while tasks are active.
        StackPane cancelAll = Ui.button(Tasks.INSTANCE.hasActive() ? "取消全部任务" : "清空排队",
                Ui.BTN_NORMAL, () -> {
                    for (Tasks.Task t : Tasks.INSTANCE.active()) t.cancel();
                });
        FlowPane flow = Ui.buttonRow(6, cancelAll);
        flow.setAlignment(Pos.CENTER_LEFT);
        queueRows.getChildren().add(flow);
    }

    private Node progressRow(Tasks.Task t) {
        Rectangle track = new Rectangle();
        track.setHeight(6);
        track.setFill(Theme.dark ? Color.web("#ffffff", 0.10) : Color.web("#343d4a", 0.10));
        track.widthProperty().bind(queueRows.widthProperty().subtract(16));
        Rectangle bar = new Rectangle();
        bar.setHeight(6);
        bar.setFill(Theme.accent);
        bar.widthProperty().bind(track.widthProperty()
                .multiply(Math.max(0, Math.min(1, t.progress))));
        StackPane box = new StackPane(track, bar);
        StackPane.setAlignment(bar, Pos.CENTER_LEFT);
        String detail = t.speed.isEmpty() ? "准备下载" : t.speed;
        if (t.remainingFiles > 0) detail += " · " + Lang.tf("剩余 %d 个文件", t.remainingFiles);
        HBox line = new HBox(8, Ui.label(detail, 10.5, Theme.gray3), Ui.spacer(),
                Ui.label(t.speed, 10.5, Theme.gray3));
        line.setAlignment(Pos.CENTER_LEFT);
        line.setMinWidth(0);
        return new VBox(5, box, line);
    }

    private Node divider() {
        Region r = new Region();
        r.setPrefHeight(1);
        r.setMinHeight(1);
        r.setMaxHeight(1);
        r.setMaxWidth(Double.MAX_VALUE);
        r.setBackground(Ui.fill(Theme.dark ? Color.web("#ffffff", 0.12) : Color.web("#000000", 0.12), 0));
        VBox.setMargin(r, new Insets(4, 0, 4, 0));
        return r;
    }

    private void renderHistory() {
        picked.removeIf(t -> !Tasks.INSTANCE.list.contains(t));
        List<Tasks.Task> all = history();
        int pages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        pageNo[0] = Math.min(pageNo[0], pages - 1);
        int from = pageNo[0] * PAGE_SIZE;
        int to = Math.min(from + PAGE_SIZE, all.size());
        historyRows.getChildren().clear();
        pagerHost.getChildren().clear();
        picks.clear();
        selectedLabel = null;
        if (all.isEmpty()) {
            historyRows.getChildren().add(Ui.label("暂无历史任务。", 12, Theme.gray2));
            return;
        }
        for (int i = from; i < to; i++) {
            Tasks.Task t = all.get(i);
            String info = STAMP.format(new Date(t.created)) + " · "
                    + (t.error == null || t.error.isEmpty() ? PageTasks.taskText(t.stage) : t.error);
            Ui.ListItem row = new Ui.ListItem(Theme.icon("layout-list", 16, Theme.text),
                    PageTasks.taskText(t.title), info, 42);
            row.setSelected(multiMode[0] && picked.contains(t));
            if (multiMode[0]) {
                Ui.Check pick = Ui.checkBox("", picked.contains(t));
                picks.put(t, pick);
                pick.setOnAction(() -> toggle(t, pick.isSelected(), row));
                StackPane host = new StackPane(pick);
                host.setMaxWidth(Region.USE_PREF_SIZE);
                host.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, e -> e.consume());
                row.addAction(host);
            }
            row.setOnMouseClicked(e -> {
                if (!multiMode[0]) return;
                toggle(t, !picked.contains(t), row);
            });
            Label tag = Ui.label(stateText(t.state), 11,
                    t.state == Tasks.State.DONE ? Theme.green : Theme.gray3);
            row.addAction(tag);
            historyRows.getChildren().add(row);
        }
        HBox pager = Ui.pager(pageNo[0], pages, all.size(), p -> {
            pageNo[0] = p;
            renderHistory();
        });
        pager.setAlignment(Pos.CENTER_LEFT);
        selectedLabel = Ui.label(Lang.tf("已选 %d 项", picked.size()), 10, Theme.gray2);
        pager.getChildren().add(0, selectedLabel);
        pager.setMaxWidth(Double.MAX_VALUE);
        pagerHost.getChildren().add(pager);
    }

    private void toggle(Tasks.Task t, boolean on, Ui.ListItem row) {
        if (on) picked.add(t);
        else picked.remove(t);
        row.setSelected(on);
        Ui.Check pick = picks.get(t);
        if (pick != null && pick.isSelected() != on) pick.setSelected(on);
        if (selectedLabel != null) selectedLabel.setText(Lang.tf("已选 %d 项", picked.size()));
        // Do not rebuild the node tree here; the next 320ms refresh handles signature changes.
    }

    private void deleteSelected() {
        if (picked.isEmpty()) {
            win.toast("未选择任务", "请先勾选要删除的任务", 3);
            return;
        }
        int count = picked.size();
        Dialogs.confirm(win, "删除历史任务",
                Lang.tf("删除所选 %d 项？不可撤销。", count), () -> {
                    Tasks.INSTANCE.removeFinished(picked);
                    picked.clear();
                    multiMode[0] = false;
                    setButtonText(multiBtn, "多选");
                    delSelectedBtn.setVisible(false);
                    delSelectedBtn.setManaged(false);
                    renderHistory();
                    win.toast("已删除所选任务", Lang.tf("共 %d 个", count));
                }, true);
    }

    private void deleteAll() {
        List<Tasks.Task> all = history();
        if (all.isEmpty()) {
            win.toast("暂无历史任务", "没有需要清除的记录");
            return;
        }
        int count = all.size();
        Dialogs.confirm(win, "清除历史任务",
                "确定清除全部历史任务吗？此操作不可撤销。", () -> {
                    Tasks.INSTANCE.removeFinished(all);
                    picked.clear();
                    multiMode[0] = false;
                    setButtonText(multiBtn, "多选");
                    delSelectedBtn.setVisible(false);
                    delSelectedBtn.setManaged(false);
                    pageNo[0] = 0;
                    renderHistory();
                    win.toast("历史任务已清空", Lang.tf("共清除 %d 个", count));
                }, true);
    }

    private String stateText(Tasks.State state) {
        return switch (state) {
            case DONE -> Lang.t("已完成");
            case FAILED -> Lang.t("失败");
            case CANCELED -> Lang.t("已取消");
            default -> Lang.t("进行中");
        };
    }
}
