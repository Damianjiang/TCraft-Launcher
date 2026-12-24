package tcraft;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class PageTaskHistory implements Page {
    private final MainWindow win;
    private final VBox rows = new VBox(0);
    private final Label countLabel;
    private final Set<Tasks.Task> picked = new LinkedHashSet<>();
    private final int[] pageNo = {0};
    private final int[] pageSize = {Data.get().getInt("UiPageSizeTaskHistory", 10)};
    private final Runnable[] render = new Runnable[1];

    public PageTaskHistory(MainWindow win) {
        this.win = win;
        this.countLabel = Ui.label("", 11.5, Theme.gray2);
    }

    @Override
    public Node right() {
        VBox page = new VBox(10);
        page.setPadding(new Insets(22, 25, 12, 25));
        page.setMaxWidth(Double.MAX_VALUE);
        page.setMaxHeight(Double.MAX_VALUE);

        VBox titles = Ui.pageHead(Lang.t("任务管理"), Lang.t("查看历史任务，可多选删除或全部清除。"));
        HBox.setHgrow(titles, Priority.ALWAYS);
        HBox head = new HBox(12, titles,
                Ui.button(Lang.t("返回任务进度"), Ui.BTN_NORMAL, () -> win.openPage("tasks", true)));
        head.setAlignment(Pos.CENTER_LEFT);
        VBox.setMargin(head, new Insets(0, 0, 20, 0));

        Ui.Card card = Ui.card(Lang.t("历史任务"));
        ComboBox<String> sizeBox = Ui.pageSizeBox(pageSize[0]);
        HBox sizeRow = new HBox(6, Ui.label(Lang.t("每页"), 11.5, Theme.gray2), sizeBox,
                Ui.spacer(), countLabel);
        sizeRow.setAlignment(Pos.CENTER_LEFT);
        HBox actions = new HBox(8,
                Ui.button(Lang.t("删除所选"), Ui.BTN_RED, this::deleteSelected),
                Ui.button(Lang.t("全部删除"), Ui.BTN_NORMAL, this::deleteAll));
        card.add(sizeRow, actions, rows);

        VBox body = new VBox(12, card);
        body.setMaxWidth(Double.MAX_VALUE);
        ScrollPane scroll = Ui.scroll(body);
        scroll.setFitToWidth(true);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        page.getChildren().addAll(head, scroll);

        sizeBox.setOnAction(e -> {
            pageSize[0] = Integer.parseInt(sizeBox.getValue());
            Data.get().set("UiPageSizeTaskHistory", pageSize[0]);
            pageNo[0] = 0;
            render[0].run();
        });
        render[0] = this::render;
        render[0].run();
        return page;
    }

    private void render() {
        picked.removeIf(t -> !Tasks.INSTANCE.list.contains(t));
        List<Tasks.Task> history = new ArrayList<>();
        for (Tasks.Task t : Tasks.INSTANCE.list) {
            if (t.state != Tasks.State.RUNNING) history.add(t);
        }
        history.sort((a, b) -> Long.compare(b.created, a.created));
        int pages = Math.max(1, (history.size() + pageSize[0] - 1) / pageSize[0]);
        pageNo[0] = Math.min(pageNo[0], pages - 1);
        int from = pageNo[0] * pageSize[0];
        int to = Math.min(from + pageSize[0], history.size());
        rows.getChildren().clear();
        SimpleDateFormat fmt = new SimpleDateFormat("MM/dd HH:mm", Locale.ROOT);
        for (int i = from; i < to; i++) {
            Tasks.Task task = history.get(i);
            String info = fmt.format(new Date(task.created)) + " · " + stateText(task.state) + " · " + task.stage;
            Ui.ListItem row = new Ui.ListItem(Theme.icon("layout-list", 16, Theme.text),
                    task.title, info, 44);
            Ui.Check pick = Ui.checkBox("", picked.contains(task));
            pick.setOnAction(() -> {
                if (pick.isSelected()) picked.add(task);
                else picked.remove(task);
                row.setSelected(pick.isSelected());
                updateCount();
            });
            StackPane host = new StackPane(pick);
            host.setMaxWidth(Region.USE_PREF_SIZE);
            HBox.setMargin(host, new Insets(0, 6, 0, 4));
            host.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, e -> e.consume());
            row.getChildren().add(host);
            row.setSelected(picked.contains(task));
            row.setOnMouseClicked(e -> {
                pick.setSelected(!pick.isSelected());
                if (pick.isSelected()) picked.add(task);
                else picked.remove(task);
                row.setSelected(pick.isSelected());
                updateCount();
            });
            rows.getChildren().add(row);
        }
        if (history.isEmpty()) rows.getChildren().add(Ui.hint(Lang.t("暂无历史任务。"), 0));
        if (pages > 1) {
            rows.getChildren().add(Ui.pager(pageNo[0], pages, history.size(), p -> {
                pageNo[0] = p;
                render[0].run();
            }));
        }
        updateCount();
    }

    private void updateCount() {
        countLabel.setText(Lang.tf("已选 %d 项", picked.size()));
    }

    private void deleteSelected() {
        if (picked.isEmpty()) {
            win.toast(Lang.t("未选择任务"), Lang.t("请先勾选要删除的任务"), 3);
            return;
        }
        int count = picked.size();
        Dialogs.confirm(win, Lang.t("删除历史任务"),
                Lang.tf("确定删除所选的 %d 个历史任务吗？此操作不可撤销。", count), () -> {
                    Tasks.INSTANCE.removeFinished(picked);
                    picked.clear();
                    render[0].run();
                    win.toast(Lang.t("已删除所选任务"), Lang.tf("共 %d 个", count));
                }, true);
    }

    private void deleteAll() {
        List<Tasks.Task> all = new ArrayList<>();
        for (Tasks.Task t : Tasks.INSTANCE.list) {
            if (t.state != Tasks.State.RUNNING) all.add(t);
        }
        if (all.isEmpty()) {
            win.toast(Lang.t("暂无历史任务"), Lang.t("没有需要清除的记录"));
            return;
        }
        int count = all.size();
        Dialogs.confirm(win, Lang.t("清除历史任务"),
                Lang.t("确定清除全部历史任务吗？此操作不可撤销。"), () -> {
                    Tasks.INSTANCE.removeFinished(all);
                    picked.clear();
                    pageNo[0] = 0;
                    render[0].run();
                    win.toast(Lang.t("历史任务已清空"), Lang.tf("共清除 %d 个", count));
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