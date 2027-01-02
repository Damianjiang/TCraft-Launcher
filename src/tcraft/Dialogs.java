package tcraft;

import tcraft.api.LauncherEvents;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;

import java.util.List;
import java.util.Map;

public final class Dialogs {

    private Dialogs() {
    }

    public static void confirm(MainWindow win, String title, String message, Runnable onOk) {
        confirm(win, title, message, onOk, false);
    }

    public static void confirm(MainWindow win, String title, String message, Runnable onOk, boolean warn) {
        confirm(win, title, message, onOk, warn, null);
    }

    // A non-null onCancel disables closing via the mask
    public static void confirm(MainWindow win, String title, String message, Runnable onOk,
                               boolean warn, Runnable onCancel) {
        VBox card = textCard(title, message, warn);
        FlowPane actions = Ui.buttonRow(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        Runnable ok = onCancel == null
                ? () -> {
                    win.closeModal();
                    onOk.run();
                }
                : () -> {
                    // Clear the hook first so the close is not treated as cancel
                    win.setModalCloseHook(null);
                    onOk.run();
                    win.closeModal();
                };
        actions.getChildren().addAll(
                Ui.button("确定", warn ? Ui.BTN_RED : Ui.BTN_HIGHLIGHT, ok),
                Ui.button("取消", Ui.BTN_NORMAL, () -> {
                    win.setModalCloseHook(null);
                    win.closeModal();
                    if (onCancel != null) onCancel.run();
                }));
        card.getChildren().add(actions);
        win.showModal(card, onCancel == null, warn ? Theme.warnMask : null);
        // Release waiters when this dialog is replaced
        if (onCancel != null) win.setModalCloseHook(onCancel);
    }

    // TCL permission request card; null result means the dialog was replaced or dismissed externally.
    static void permission(MainWindow win, String pluginName, String pluginVersion, String pluginId,
                           String permissionLabel, String permissionDescription,
                           java.util.function.Consumer<Boolean> result) {
        VBox card = msgCard(Lang.t("权限请求"));
        VBox body = new VBox(10);
        body.setPadding(new Insets(15, 7, 0, 7));
        body.setMinWidth(0);
        Label ask = Ui.label(Lang.tf("插件「%s」请求使用以下权限：", pluginName), 13.5, Theme.text);
        ask.setWrapText(true);
        ask.setMinWidth(0);
        ask.setMaxWidth(Double.MAX_VALUE);
        Label meta = Ui.label(Lang.t("标识：") + pluginId + "  ·  " + Lang.t("版本：") + pluginVersion, 11.5, Theme.gray3);
        meta.setWrapText(true);
        meta.setMinWidth(0);
        meta.setMaxWidth(Double.MAX_VALUE);
        VBox info = new VBox(4);
        info.setPadding(new Insets(10, 12, 10, 12));
        info.setBackground(Ui.fill(Theme.brush7, 5));
        info.setMinWidth(0);
        Label name = Ui.semi(permissionLabel, 15, Theme.accentText());
        Label desc = Ui.label(permissionDescription, 12.5, Theme.gray2);
        desc.setWrapText(true);
        desc.setMinWidth(0);
        desc.setMaxWidth(Double.MAX_VALUE);
        info.getChildren().addAll(name, desc);
        Label note = Ui.label(Lang.t("授权后该插件可使用对应功能；可在插件详情中撤销。"), 11.5, Theme.gray3);
        note.setWrapText(true);
        note.setMinWidth(0);
        note.setMaxWidth(Double.MAX_VALUE);
        body.getChildren().addAll(ask, meta, info, note);
        card.getChildren().add(body);
        java.util.concurrent.atomic.AtomicBoolean done = new java.util.concurrent.atomic.AtomicBoolean();
        Runnable allow = () -> {
            win.setModalCloseHook(null);
            if (done.compareAndSet(false, true)) {
                win.closeModal();
                result.accept(Boolean.TRUE);
            }
        };
        Runnable deny = () -> {
            win.setModalCloseHook(null);
            if (done.compareAndSet(false, true)) {
                win.closeModal();
                result.accept(Boolean.FALSE);
            }
        };
        FlowPane actions = Ui.buttonRow(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setPadding(new Insets(6, 7, 0, 7));
        actions.getChildren().addAll(
                Ui.button(Lang.t("拒绝"), Ui.BTN_NORMAL, deny),
                Ui.button(Lang.t("允许"), Ui.BTN_HIGHLIGHT, allow));
        card.getChildren().add(actions);
        win.showModal(card, false);
        win.setModalCloseHook(() -> {
            if (done.compareAndSet(false, true)) result.accept(null);
        });
    }

    private static VBox textCard(String title, String message, boolean warn) {
        VBox card = new VBox(0);
        card.setPadding(new Insets(22, 22, 23, 22));
        card.setPrefWidth(400);
        card.setMinWidth(0);
        card.setBackground(Ui.fill(Theme.dialogBg, 7));
        card.setEffect(Theme.shadow(22, 4, 0.32, Theme.text));
        Label t = Ui.semi(title, 23, warn ? Theme.red : Theme.accentText());
        t.setPadding(new Insets(0, 70, 9, 7));
        t.setWrapText(true);
        t.setMinWidth(0);
        t.setMaxWidth(Double.MAX_VALUE);
        t.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
        Region line = Ui.line(warn ? Theme.red : Theme.accentText(), 2);
        line.setMaxWidth(Double.MAX_VALUE);
        Label body = Ui.label(message, 15, Theme.text);
        body.setWrapText(true);
        body.setMaxWidth(Double.MAX_VALUE);
        body.setMinWidth(0);
        body.setPadding(new Insets(0, 15, 0, 7));
        VBox.setMargin(body, new Insets(13, 0, 17, 0));
        card.getChildren().addAll(t, line, body);
        return card;
    }

    public static void message(MainWindow win, String title, String message) {
        message(win, title, message, false, "确定");
    }

    public static void message(MainWindow win, String title, String message, boolean warn, String okText) {
        message(win, title, message, warn, okText, true);
    }

    public static void messageForced(MainWindow win, String title, String message) {
        message(win, title, message, false, "确定", false);
    }

    private static void message(MainWindow win, String title, String message,
                                boolean warn, String okText, boolean dismissable) {
        VBox card = textCard(title, message, warn);
        FlowPane actions = Ui.buttonRow(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getChildren().add(Ui.button(okText == null || okText.isEmpty() ? "确定" : okText,
                warn ? Ui.BTN_RED : Ui.BTN_HIGHLIGHT, win::closeModal));
        card.getChildren().add(actions);
        win.showModal(card, dismissable, warn ? Theme.warnMask : null);
    }

    // Version manifest failure dialog: retry, open download source settings, or dismiss
    public static void versionSourceError(MainWindow win, String title, String message,
                                          Runnable onRefresh, Runnable onSettings) {
        VBox card = msgCard(title);
        Label t = (Label) card.getChildren().get(0);
        t.setTextFill(Theme.red);
        Region line = (Region) card.getChildren().get(1);
        line.setBackground(Ui.fill(Theme.red, 0));
        VBox body = new VBox(10);
        body.setPadding(new Insets(15, 7, 10, 7));
        Label text = Ui.label(message, 13.5, Theme.text);
        text.setWrapText(true);
        text.setMaxWidth(Double.MAX_VALUE);
        text.setMinWidth(0);
        body.getChildren().add(text);
        card.getChildren().add(body);
        FlowPane actions = Ui.buttonRow(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setPadding(new Insets(6, 7, 0, 7));
        StackPane settings = Ui.button("前往设置", Ui.BTN_THEME, () -> {
            win.closeModal();
            if (onSettings != null) onSettings.run();
        });
        StackPane refresh = Ui.button("刷新", Ui.BTN_HIGHLIGHT, () -> {
            win.closeModal();
            if (onRefresh != null) onRefresh.run();
        });
        actions.getChildren().addAll(Ui.button("取消", Ui.BTN_NORMAL, win::closeModal), settings, refresh);
        card.getChildren().add(actions);
        win.showModal(card, true, Theme.warnMask);
    }

    public static void input(MainWindow win, String title, String hint, String defaultValue,
                             java.util.function.Consumer<String> onOk) {
        VBox card = msgCard(title);
        VBox body = new VBox(9);
        body.setPadding(new Insets(15, 0, 4, 0));
        String tip = hint == null ? "" : hint.trim();
        if (!tip.isEmpty()) {
            Label desc = Ui.label(tip, 12.5, Theme.gray2);
            desc.setWrapText(true);
            desc.setMaxWidth(Double.MAX_VALUE);
            desc.setMinWidth(0);
            body.getChildren().add(desc);
        }
        TextField field = Ui.field("");
        field.setMaxWidth(Double.MAX_VALUE);
        field.setText(defaultValue == null ? "" : defaultValue);
        body.getChildren().add(field);
        Runnable submit = () -> {
            String value = field.getText();
            win.closeModal();
            onOk.accept(value == null || value.trim().isEmpty() ? null : value.trim());
        };
        FlowPane actions = Ui.buttonRow(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getChildren().addAll(
                Ui.button("确定", Ui.BTN_HIGHLIGHT, submit),
                Ui.button("取消", Ui.BTN_NORMAL, win::closeModal));
        VBox.setMargin(actions, new Insets(15, 0, 0, 0));
        card.getChildren().addAll(body, actions);
        field.setOnAction(e -> submit.run());
        win.showModal(card);
        Platform.runLater(() -> {
            if (field.getScene() == null) return;
            field.requestFocus();
            field.selectAll();
        });
    }

    public static void backupInfo(MainWindow win, String title, String name, String remark,
                                  java.util.function.BiConsumer<String, String> onOk) {
        VBox card = msgCard(title);
        VBox body = new VBox(9);
        body.setPadding(new Insets(15, 7, 4, 7));
        body.setMinWidth(0);
        TextField nameField = Ui.field("请输入备份名称");
        nameField.setMaxWidth(Double.MAX_VALUE);
        nameField.setText(name == null ? "" : name);
        Label remarkHint = Ui.label("备注", 12.5, Theme.gray2);
        VBox.setMargin(remarkHint, new Insets(6, 0, 0, 0));
        TextField remarkField = Ui.field("可选，之后也能修改");
        remarkField.setMaxWidth(Double.MAX_VALUE);
        remarkField.setText(remark == null ? "" : remark);
        Label error = Ui.label("", 12, Theme.red);
        error.setWrapText(true);
        error.setMinWidth(0);
        error.setMaxWidth(Double.MAX_VALUE);
        error.setVisible(false);
        error.setManaged(false);
        body.getChildren().addAll(Ui.label("备份名称", 12.5, Theme.gray2), nameField,
                remarkHint, remarkField, error);
        Runnable submit = () -> {
            String n = nameField.getText() == null ? "" : nameField.getText().trim();
            String r = remarkField.getText() == null ? "" : remarkField.getText().trim();
            String err = InstanceBackups.validateInfo(n, r);
            if (!err.isEmpty()) {
                error.setText(err);
                error.setVisible(true);
                error.setManaged(true);
                return;
            }
            win.closeModal();
            if (onOk != null) onOk.accept(n, r);
        };
        FlowPane actions = Ui.buttonRow(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getChildren().addAll(
                Ui.button("确定", Ui.BTN_HIGHLIGHT, submit),
                Ui.button("取消", Ui.BTN_NORMAL, win::closeModal));
        VBox.setMargin(actions, new Insets(15, 0, 0, 0));
        card.getChildren().addAll(body, actions);
        nameField.setOnAction(e -> submit.run());
        remarkField.setOnAction(e -> submit.run());
        win.showModal(card);
        Platform.runLater(() -> {
            if (nameField.getScene() == null) return;
            nameField.requestFocus();
            nameField.selectAll();
        });
    }

    public static void accountManager(MainWindow win) {
        win.openPage("account", true);
    }

    public static VBox msgCard(String title) {
        VBox card = new VBox(0);
        card.setPadding(new Insets(22, 22, 18, 22));
        boolean en = Lang.mode == 1;
        card.setPrefWidth(en ? 480 : 410);
        card.setMinWidth(0);
        card.setBackground(Ui.fill(Theme.dialogBg, 7));
        card.setEffect(Theme.shadow(20, 4, 0.8, Theme.text));
        Label t = Ui.semi(title, 23, Theme.accentText());
        t.setPadding(new Insets(0, 70, 9, 7));
        t.setWrapText(true);
        t.setMinWidth(0);
        t.setMaxWidth(Double.MAX_VALUE);
        t.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
        Region line = Ui.line(Theme.accentDark, 2);
        line.setMaxWidth(Double.MAX_VALUE);
        card.getChildren().addAll(t, line);
        return card;
    }

    public static void addAccount(MainWindow win, int initialMode) {
        VBox card = msgCard("添加账户");

        VBox rows = new VBox(2);
        rows.setPadding(new Insets(15, 0, 6, 0));
        String[][] items = {
                {"badge-check", "微软账号", "使用微软账号登录，支持正版皮肤与跨设备同步"},
                {"user", "离线账号", "无需正版账号，输入玩家名即可直接游玩"},
                {"globe", "LittleSkin / 第三方 Yggdrasil", "使用 LittleSkin 账号登录并加载其皮肤，第三方 Yggdrasil 外置登录"},
                {"key-round", "统一通行证", "使用服务器码登录第三方服务器"},
        };
        for (int i = 0; i < items.length; i++) {
            final int target = i;
            Node icon = Theme.icon(items[i][0], 17, Theme.text);
            Ui.ListItem row = new Ui.ListItem(icon, items[i][1], items[i][2], 46);
            row.setOnMouseClicked(e -> {
                if (target == 0) msLoginCard(win);
                else if (target == 1) offlineCard(win);
                else if (target == 2) yggdrasilCard(win);
                else nideCard(win);
            });
            rows.getChildren().add(row);
        }
        card.getChildren().add(rows);
        FlowPane actions = Ui.buttonRow(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setPadding(new Insets(6, 7, 0, 7));
        actions.getChildren().add(Ui.button("取消", Ui.BTN_NORMAL, win::closeModal));
        card.getChildren().add(actions);
        win.showModal(card);
    }

    public static void offlineCard(MainWindow win) {
        VBox card = msgCard("添加离线模式账户");
        VBox form = new VBox(0);
        form.setPadding(new Insets(15, 7, 0, 7));
        HBox nameRow = new HBox(15);
        nameRow.setAlignment(Pos.CENTER_LEFT);
        nameRow.getChildren().addAll(Ui.label("用户名", 14, Theme.text),
                Ui.field("建议使用英文字符、数字以及下划线命名，且长度不超过 16 个字符"));
        TextField name = (TextField) nameRow.getChildren().get(1);
        name.setPrefHeight(32);
        name.setTextFormatter(new javafx.scene.control.TextFormatter<String>(
                change -> change.getControlNewText().length() <= 60 ? change : null));
        HBox.setHgrow(name, Priority.ALWAYS);
        VBox.setMargin(nameRow, new Insets(0, 0, 12, 0));
        Label purchase = Ui.label("购买 Minecraft", 14, Theme.accentText());
        purchase.setCursor(javafx.scene.Cursor.HAND);
        purchase.setOnMouseClicked(e -> {
            try {
                Shell.openUrl("https://www.minecraft.net/zh-hans/store/minecraft-java-bedrock-edition-pc");
            } catch (Exception ex) {
                win.toast("打开链接失败", ex.getMessage() == null ? "未知错误" : ex.getMessage(), 2);
            }
        });
        VBox.setMargin(purchase, new Insets(0, 0, 12, 2));
        Label error = Ui.label("", 13, Theme.red);
        StackPane loginBtn = Ui.button("登录", Ui.BTN_HIGHLIGHT, () -> {
            String n = (name.getText() == null ? "" : name.getText().replace("¨", "").trim());
            Runnable doAdd = () -> {
                Data d = Data.get();
                d.accounts.add(new Data.Account(n, Data.offlineUuid(n), "Steve.png", false));
                d.selectedAccount = d.accounts.size() - 1;
                d.save();
                Plugins.emit(LauncherEvents.ACCOUNT_LOGIN_SUCCESS,
                        "name", n, "uuid", Data.offlineUuid(n), "type", "offline", "online", false);
                Plugins.emit(LauncherEvents.ACCOUNT_ADD,
                        "name", n, "uuid", Data.offlineUuid(n), "type", "offline", "online", false);
                Plugins.emit(LauncherEvents.ACCOUNT_SELECT,
                        "name", n, "uuid", Data.offlineUuid(n), "type", "offline", "index", d.selectedAccount);
                win.refreshAccountBadge();
                win.closeModal();
                win.openPage(win.currentKey, false);
                win.toast("已添加账户", n, 1);
            };
            if (!isValidMcName(n)) {
                confirm(win, "警告", Lang.t("离线模式账户用户名建议仅使用英文字符、数字以及下划线，")
                        + Lang.t("且长度不超过 16 个字符。确定要继续吗？"), doAdd);
                return;
            }
            doAdd.run();
        });
        loginBtn.setDisable(true);
        name.textProperty().addListener((o, a, b) -> {
            boolean ok = b != null && !b.trim().isEmpty();
            loginBtn.setDisable(!ok);
            error.setText(ok ? "" : Lang.t("必填项"));
        });
        FlowPane actions = Ui.buttonRow(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getChildren().addAll(error, Ui.spacer(), loginBtn, Ui.button("取消", Ui.BTN_NORMAL, win::closeModal));
        form.getChildren().addAll(nameRow, purchase, actions);
        card.getChildren().add(form);
        win.showModal(card);
    }

    public static void select(MainWindow win, String title, String[] options,
                              String btn1, String btn2, boolean isWarn,
                              java.util.function.IntConsumer onOk) {
        VBox card = msgCard(title);
        Label t = (Label) card.getChildren().get(0);
        t.setTextFill(isWarn ? Theme.red : Theme.accentText());
        Region line = (Region) card.getChildren().get(1);
        line.setBackground(Ui.fill(isWarn ? Theme.red : Theme.accentText(), 0));
        VBox rows = new VBox(2);
        rows.setPadding(new Insets(15, 0, 6, 0));
        final int[] selected = {-1};
        final StackPane[] okBtn = new StackPane[1];
        for (int i = 0; i < options.length; i++) {
            Ui.RadioBox rb = Ui.radioBox(options[i], false);
            final int idx = i;
            rb.setOnAction(() -> {
                selected[0] = idx;
                okBtn[0].setDisable(false);
            });
            rows.getChildren().add(rb);
        }
        card.getChildren().add(rows);
        FlowPane actions = Ui.buttonRow(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setPadding(new Insets(6, 7, 0, 7));
        StackPane ok = Ui.button(btn1, isWarn ? Ui.BTN_RED : Ui.BTN_HIGHLIGHT, () -> {
            if (selected[0] < 0) return;
            win.closeModal();
            onOk.accept(selected[0]);
        });
        ok.setDisable(true);
        okBtn[0] = ok;
        actions.getChildren().add(ok);
        if (btn2 != null && !btn2.isEmpty()) actions.getChildren().add(Ui.button(btn2, Ui.BTN_NORMAL, win::closeModal));
        card.getChildren().add(actions);
        win.showModal(card, true, isWarn ? Theme.warnMask : null);
    }

    private static boolean isValidMcName(String n) {
        if (n == null || n.isEmpty() || n.length() > 16) return false;
        for (char c : n.toCharArray()) {
            if (c == '_') continue;
            if (c >= 128 || !Character.isLetterOrDigit(c)) return false;
        }
        return true;
    }

    public static void msLoginCard(MainWindow win) {
        if (!MsAuth.available()) {
            VBox card = msgCard("登录微软账号");
            VBox form = new VBox(10);
            form.setPadding(new Insets(15, 7, 0, 7));
            form.getChildren().add(Ui.hint(
                    "此版本不含微软登录凭据，正版登录需自行构建并注入 client id（见 README）", 0));
            FlowPane actions = Ui.buttonRow(12);
            actions.setAlignment(Pos.CENTER_RIGHT);
            actions.getChildren().add(Ui.button("知道了", Ui.BTN_NORMAL, win::closeModal));
            form.getChildren().add(actions);
            card.getChildren().add(form);
            win.showModal(card);
            return;
        }
        VBox card = msgCard("登录微软账号");
        final Data d = Data.get();
        VBox form = new VBox(10);
        form.setPadding(new Insets(15, 7, 0, 7));
        double wrapWidth = Lang.mode == 1 ? 430 : 360;

        Label hint = Ui.wrap(Ui.label(Lang.t("用浏览器打开微软设备登录页，输入下面的代码完成微软账号登录，")
                + Lang.t("授权后启动器会自动继续。"), 13, Theme.gray2), wrapWidth);
        hint.setLineSpacing(3);

        Label code = Ui.bold("获取中…", 24, Theme.accentText());
        Label copyHint = Ui.label("点击复制代码", 12, Theme.gray2);
        copyHint.setOpacity(0.7);
        VBox codeBox = new VBox(2, code, copyHint);
        codeBox.setAlignment(Pos.CENTER_LEFT);
        codeBox.setPadding(new Insets(10, 16, 10, 16));
        codeBox.setBackground(Ui.fill(Theme.fieldBg, 6));
        codeBox.setBorder(Ui.border(Theme.accentPale2, 6, 1));
        codeBox.setCursor(javafx.scene.Cursor.HAND);

        Label status = Ui.wrap(Ui.label("正在获取登录代码…", 12, Theme.gray2), wrapWidth);
        Label error = Ui.wrap(Ui.label("", 12, Theme.red), wrapWidth);
        error.setVisible(false);
        error.setManaged(false);

        final String[] verification = {"https://www.microsoft.com/link"};
        final String[] userCode = {""};
        codeBox.setOnMouseClicked(e -> {
            if (userCode[0].isEmpty()) return;
            ClipboardContent c = new ClipboardContent();
            c.putString(userCode[0]);
            Clipboard.getSystemClipboard().setContent(c);
            win.toast("已复制登录代码", userCode[0], 1);
        });

        StackPane open = Ui.button("打开登录页", Ui.BTN_THEME, () -> {
            String url = verification[0];
            if ("https://www.microsoft.com/link".equals(url) && !userCode[0].isEmpty()) {
                url += "?otc=" + userCode[0];
            }
            MsAuth.openBrowser(url);
        });
        open.setDisable(true);
        StackPane retry = Ui.button("重新获取", Ui.BTN_NORMAL, null);
        retry.setDisable(true);
        FlowPane actions = Ui.buttonRow(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getChildren().addAll(
                Ui.button("取消", Ui.BTN_NORMAL, win::closeModal), retry, open);

        form.getChildren().addAll(hint, codeBox, status, error, actions);
        card.getChildren().add(form);
        win.showModal(card);

        final java.util.concurrent.atomic.AtomicBoolean cancelled =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        final Thread[] worker = {null};
        Runnable start = () -> {
            cancelled.set(false);
            if (worker[0] != null) worker[0].interrupt();
            Plugins.emit(LauncherEvents.ACCOUNT_LOGIN_START,
                    "type", "msa", "account", "", "server", "microsoft");
            code.setText(Lang.t("获取中…"));
            status.setText(Lang.t("正在获取登录代码…"));
            error.setVisible(false);
            error.setManaged(false);
            userCode[0] = "";
            retry.setDisable(true);
            open.setDisable(true);
            Thread t = new Thread(() -> {
                try {
                    MsAuth.DeviceCode dc = MsAuth.requestDeviceCode();
                    javafx.application.Platform.runLater(() -> {
                        if (cancelled.get()) return;
                        verification[0] = dc.verificationUri;
                        userCode[0] = dc.userCode;
                        code.setText(dc.userCode);
                        open.setDisable(false);
                        status.setText(Lang.tf("等待浏览器授权，每 %d 秒自动检查一次…", dc.interval));
                    });
                    MsAuth.Result r = MsAuth.login(dc, cancelled::get, text ->
                            javafx.application.Platform.runLater(() -> {
                                if (!cancelled.get()) status.setText(Lang.t(text));
                            }));
                    String skin = MsAuth.saveSkin(r);
                    javafx.application.Platform.runLater(() -> {
                        if (!cancelled.get()) applyMsAccount(win, d, r, skin);
                    });
                } catch (MsAuth.CancelledException ignored) {
                } catch (Exception ex) {
                    if (cancelled.get()) return;
                    javafx.application.Platform.runLater(() -> {
                        status.setText(Lang.t("登录失败"));
                        code.setText(Lang.t("获取失败"));
                        String msg = ex.getMessage() == null ? "未知错误" : ex.getMessage();
                        Plugins.emit(LauncherEvents.ACCOUNT_LOGIN_FAILED,
                                "type", "msa", "account", "", "reason", msg);
                        error.setText(Lang.t(msg));
                        error.setVisible(true);
                        error.setManaged(true);
                        retry.setDisable(false);
                        open.setDisable(true);
                    });
                    d.log("微软登录失败：" + Log.describe(ex));
                }
            }, "TCL-MSA");
            t.setDaemon(true);
            worker[0] = t;
            t.start();
        };
        retry.setOnMouseClicked(e -> start.run());
        win.setModalCloseHook(() -> {
            cancelled.set(true);
            if (worker[0] != null) worker[0].interrupt();
        });
        start.run();
    }

    private static void applyMsAccount(MainWindow win, Data d, MsAuth.Result r, String skin) {
        String name = r.name.isEmpty() ? "Player" : r.name;
        String key = normUuid(r.uuid);
        Data.Account target = null;
        for (Data.Account a : d.accounts) {
            if ((!key.isEmpty() && key.equals(normUuid(a.uuid))) || a.name.equalsIgnoreCase(name)) {
                target = a;
                break;
            }
        }
        boolean added = target == null;
        if (target == null) {
            target = new Data.Account(name, r.uuid, skin.isEmpty() ? "Steve.png" : skin, true);
            d.accounts.add(target);
        }
        target.name = name;
        if (!r.uuid.isEmpty()) target.uuid = r.uuid;
        target.accessToken = r.accessToken;
        if (!r.refreshToken.isEmpty()) target.refreshToken = r.refreshToken;
        target.expiresAt = r.expiresAt;
        target.userType = "msa";
        target.online = true;
        if (!skin.isEmpty()) target.skin = skin;
        d.selectedAccount = d.accounts.indexOf(target);
        d.save();
        Plugins.emit(LauncherEvents.ACCOUNT_LOGIN_SUCCESS,
                "name", name, "uuid", target.uuid == null ? "" : target.uuid,
                "type", "msa", "online", true, "server", "microsoft", "added", added);
        if (added) {
            Plugins.emit(LauncherEvents.ACCOUNT_ADD,
                    "name", name, "uuid", target.uuid == null ? "" : target.uuid,
                    "type", "msa", "online", true);
        }
        Plugins.emit(LauncherEvents.ACCOUNT_SELECT,
                "name", name, "uuid", target.uuid == null ? "" : target.uuid,
                "type", "msa", "index", d.selectedAccount);
        win.refreshAccountBadge();
        win.closeModal();
        // Official login does not unlock themes
        win.openPage(win.currentKey, false);
        win.toast("登录成功", name, 1);
    }

    private static String normUuid(String uuid) {
        return uuid == null ? "" : uuid.replace("-", "").toLowerCase(java.util.Locale.ROOT);
    }

    public static void yggdrasilCard(MainWindow win) {
        yggdrasilCard(win, null);
    }

    public static void yggdrasilCard(MainWindow win, String presetServer) {
        yggdrasilCard(win, presetServer, "");
    }

    private static void yggdrasilCard(MainWindow win, String presetServer, String presetLoginName) {
        VBox card = msgCard("登录第三方账户");
        final Data d = Data.get();
        VBox form = new VBox(10);
        form.setPadding(new Insets(15, 7, 0, 7));
        form.getChildren().add(Ui.hint("使用皮肤站账号（邮箱）和密码登录，登录后会列出该账号下的全部角色与皮肤，可选择一个添加。", 0));
        Label serverLabel = Ui.label("皮肤站 API 地址", 12, Theme.gray2);
        TextField server = Ui.field("认证服务器，例如 https://littleskin.cn/api/yggdrasil");
        server.setText(presetServer == null || presetServer.isBlank()
                ? "https://littleskin.cn/api/yggdrasil" : presetServer);
        server.setPrefHeight(32);
        HBox serverRow = new HBox(8);
        serverRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(server, Priority.ALWAYS);
        StackPane platformBtn = Ui.button("打开平台", Ui.BTN_NORMAL, () -> openPlatform(win, server.getText()));
        platformBtn.setMinWidth(78);
        platformBtn.setPrefWidth(78);
        platformBtn.setPrefHeight(32);
        platformBtn.setMinHeight(32);
        platformBtn.setMaxHeight(32);
        serverRow.getChildren().addAll(server, platformBtn);
        Label accountLabel = Ui.label("皮肤站账号", 12, Theme.gray2);
        TextField email = Ui.field("邮箱 / 账号");
        email.setText(presetLoginName == null ? "" : presetLoginName);
        email.setPrefHeight(32);
        Label passwordLabel = Ui.label("密码", 12, Theme.gray2);
        PasswordField password = Ui.password("");
        password.setPrefHeight(32);
        VBox serverGroup = new VBox(4, serverLabel, serverRow);
        VBox accountGroup = new VBox(4, accountLabel, email);
        VBox passwordGroup = new VBox(4, passwordLabel, password);
        final StackPane[] lRef = new StackPane[1];
        final java.util.concurrent.atomic.AtomicBoolean cancelled = new java.util.concurrent.atomic.AtomicBoolean();
        Runnable submitAction = () -> {
            String srv = (server.getText() == null ? "" : server.getText().trim());
            String usr = (email.getText() == null ? "" : email.getText().trim());
            String pwd = password.getText() == null ? "" : password.getText();
            if (srv.isEmpty() || usr.isEmpty() || pwd.isEmpty()) {
                win.toast("请完整填写", "服务器地址、账号与密码不能为空。", 2);
                return;
            }
            if (lRef[0] == null || lRef[0].isDisabled()) return;
            lRef[0].setDisable(true);
            Plugins.emit(LauncherEvents.ACCOUNT_LOGIN_START,
                    "type", "legacy", "account", usr, "server", srv);
            Thread worker = new Thread(() -> {
                try {
                    if (cancelled.get()) return;
                    Yggdrasil.Server auth = Yggdrasil.locate(srv);
                    Yggdrasil.Session session = Yggdrasil.authenticate(auth, usr, pwd,
                            java.util.UUID.randomUUID().toString());
                    if (cancelled.get()) return;
                    Yggdrasil.Profile profile = session.selected;
                    if (profile == null) {
                        if (session.available.isEmpty()) {
                            throw new Yggdrasil.AuthException(0, "这个账号还没有游戏角色，请先在皮肤站创建角色");
                        }
                        profile = session.available.size() == 1
                                ? session.available.get(0) : chooseProfile(win, auth, session.available, cancelled::get);
                        if (profile == null) {
                            javafx.application.Platform.runLater(() -> {
                                if (!cancelled.get() && lRef[0] != null) lRef[0].setDisable(false);
                            });
                            return;
                        }
                        Yggdrasil.Session picked = Yggdrasil.refresh(auth, session.accessToken,
                                session.clientToken, profile);
                        session = picked;
                        if (picked.selected != null) profile = picked.selected;
                    }
                    String uuid = formatUuid(profile.id);
                    final String fname = profile.name;
                    final String fuuid = uuid.isEmpty() ? Data.offlineUuid(profile.name) : uuid;
                    final String ftoken = session.accessToken;
                    final String fclient = session.clientToken;
                    final String fserver = auth.apiRoot;
                    final String fsite = auth.display();
                    final String fskin = fetchYggdrasilSkin(auth, profile);
                    javafx.application.Platform.runLater(() -> {
                        if (cancelled.get()) return;
                        Data.Account existing = null;
                        for (Data.Account b : d.accounts) {
                            if (!"legacy".equals(b.userType) || !sameServer(b.server, fserver)) continue;
                            String oldUuid = normUuid(b.uuid);
                            String newUuid = normUuid(fuuid);
                            if ((!oldUuid.isEmpty() && !newUuid.isEmpty()
                                    && oldUuid.equalsIgnoreCase(newUuid))
                                    || (oldUuid.isEmpty() && newUuid.isEmpty()
                                    && b.name.equalsIgnoreCase(fname))) {
                                existing = b;
                                break;
                            }
                        }
                        Data.Account target;
                        boolean added = existing == null;
                        if (existing != null) {
                            // re-adding a role updates it instead of duplicating the row
                            target = existing;
                            target.name = fname;
                            target.uuid = fuuid;
                            target.accessToken = ftoken;
                            target.clientToken = fclient;
                            target.userType = "legacy";
                            target.server = fserver;
                            target.loginName = usr;
                            target.online = true;
                            if (!"Steve.png".equals(fskin) || target.skin == null
                                    || target.skin.isBlank()) {
                                target.skin = fskin;
                            }
                            d.selectedAccount = d.accounts.indexOf(target);
                        } else {
                            target = new Data.Account(fname, fuuid, fskin, true);
                            target.accessToken = ftoken;
                            target.clientToken = fclient;
                            target.userType = "legacy";
                            target.server = fserver;
                            target.loginName = usr;
                            d.accounts.add(target);
                            d.selectedAccount = d.accounts.size() - 1;
                        }
                        d.save();
                        Plugins.emit(LauncherEvents.ACCOUNT_LOGIN_SUCCESS,
                                "name", fname, "uuid", target.uuid == null ? "" : target.uuid,
                                "type", "legacy", "online", true, "server", fserver, "added", added);
                        if (added) {
                            Plugins.emit(LauncherEvents.ACCOUNT_ADD,
                                    "name", fname, "uuid", target.uuid == null ? "" : target.uuid,
                                    "type", "legacy", "online", true);
                        }
                        Plugins.emit(LauncherEvents.ACCOUNT_SELECT,
                                "name", fname, "uuid", target.uuid == null ? "" : target.uuid,
                                "type", "legacy", "index", d.selectedAccount);
                        win.refreshAccountBadge();
                        win.closeModal();
                        win.openPage(win.currentKey, false);
                        win.toast(Lang.tf("已添加 %s", fsite), fname, 1);
                    });
                } catch (Yggdrasil.AuthException e) {
                    javafx.application.Platform.runLater(() -> {
                        if (cancelled.get()) return;
                        Plugins.emit(LauncherEvents.ACCOUNT_LOGIN_FAILED,
                                "type", "legacy", "account", usr,
                                "reason", e.getMessage() == null ? "" : e.getMessage());
                        win.toast("登录失败", e.getMessage(), 3);
                        if (lRef[0] != null) lRef[0].setDisable(false);
                    });
                } catch (Exception e) {
                    javafx.application.Platform.runLater(() -> {
                        if (!cancelled.get()) {
                            Plugins.emit(LauncherEvents.ACCOUNT_LOGIN_FAILED,
                                    "type", "legacy", "account", usr,
                                    "reason", e.getMessage() == null ? e.toString() : e.getMessage());
                            if (lRef[0] != null) lRef[0].setDisable(false);
                        }
                    });
                    if (!cancelled.get()) Errors.error("第三方 Yggdrasil 登录失败", e);
                }
            }, "TCL-Ygg");
            worker.setDaemon(true);
            worker.start();
        };
        StackPane login = Ui.button("登录并查看角色", Ui.BTN_HIGHLIGHT, submitAction);
        lRef[0] = login;
        server.setOnAction(e -> submitAction.run());
        email.setOnAction(e -> submitAction.run());
        password.setOnAction(e -> submitAction.run());
        card.addEventFilter(javafx.scene.input.DragEvent.DRAG_OVER, AuthlibInjectorDnD.dragOverHandler());
        card.addEventFilter(javafx.scene.input.DragEvent.DRAG_DROPPED, AuthlibInjectorDnD.dragDroppedHandler(url -> {
            server.setText(url);
            if (!email.getText().isBlank() && !password.getText().isEmpty()) {
                submitAction.run();
            } else {
                email.requestFocus();
            }
        }));
        FlowPane actions = Ui.buttonRow(8);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getChildren().addAll(Ui.button("取消", Ui.BTN_NORMAL, win::closeModal), login);
        form.getChildren().addAll(serverGroup, accountGroup, passwordGroup, actions);
        card.getChildren().add(form);
        win.showModal(card);
        win.setModalCloseHook(() -> cancelled.set(true));
    }

    private static Yggdrasil.Profile chooseProfile(MainWindow win, Yggdrasil.Server server,
                                                     java.util.List<Yggdrasil.Profile> list,
                                                     java.util.function.BooleanSupplier cancelled)
            throws InterruptedException {
        if (list == null || list.isEmpty()) return null;
        java.util.concurrent.atomic.AtomicReference<Yggdrasil.Profile> picked =
                new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicBoolean closed = new java.util.concurrent.atomic.AtomicBoolean(false);
        final Skin3D[] previewRef = {null};
        final Runnable[] stopPoolRef = {null};
        javafx.application.Platform.runLater(() -> {
            if (cancelled.getAsBoolean()) {
                latch.countDown();
                return;
            }
            VBox card = msgCard("选择角色");
            card.setPrefWidth(580);
            card.setMinWidth(0);
            VBox body = new VBox(10);
            body.setPadding(new Insets(15, 7, 0, 7));
            body.setMinWidth(0);
            Label hint = Ui.label("这个账号有多个角色，选一个用来启动游戏。", 12.5, Theme.gray2);
            hint.setWrapText(true);
            hint.setMinWidth(0);
            hint.setMaxWidth(Double.MAX_VALUE);

            VBox listBox = new VBox(2);
            listBox.setMinWidth(0);
            listBox.setMaxWidth(Double.MAX_VALUE);
            ScrollPane scroll = Ui.scroll(listBox);
            scroll.setPrefViewportWidth(300);
            scroll.setPrefViewportHeight(240);
            scroll.setMinWidth(0);
            scroll.setMinHeight(240);
            scroll.setPrefHeight(240);
            scroll.setMaxHeight(240);

            Skin3D preview = new Skin3D(164, 204);
            previewRef[0] = preview;
            StackPane previewBox = new StackPane(preview);
            previewBox.setAlignment(Pos.CENTER);
            previewBox.setPrefSize(176, 216);
            previewBox.setMinSize(176, 216);
            previewBox.setMaxSize(176, 216);
            previewBox.setBackground(Ui.fill(Theme.brush7, 5));
            Label previewName = Ui.semi("", 14, Theme.text);
            previewName.setMaxWidth(Double.MAX_VALUE);
            previewName.setAlignment(Pos.CENTER);
            previewName.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
            VBox right = new VBox(6, previewBox, previewName);
            right.setAlignment(Pos.TOP_CENTER);
            right.setMinWidth(176);
            right.setPrefWidth(176);
            right.setMaxWidth(176);

            HBox side = new HBox(14);
            side.setAlignment(Pos.TOP_LEFT);
            side.setMinWidth(0);
            HBox.setHgrow(scroll, Priority.ALWAYS);
            side.getChildren().addAll(scroll, right);

            int count = list.size();
            Ui.ListItem[] rows = new Ui.ListItem[count];
            StackPane[] heads = new StackPane[count];
            String[] skinRefs = new String[count];
            for (int i = 0; i < count; i++) {
                Yggdrasil.Profile p = list.get(i);
                StackPane head = new StackPane();
                head.setPrefSize(32, 32);
                head.setMinSize(32, 32);
                head.setMaxSize(32, 32);
                head.setBackground(Ui.fill(Theme.fieldBg, 4));
                javafx.scene.image.Image fallback = profileFallbackImage(p);
                if (fallback != null) head.getChildren().add(Theme.headImage(fallback, 32));
                heads[i] = head;
                Ui.ListItem row = new Ui.ListItem(head, p.name, null, 44);
                rows[i] = row;
                listBox.getChildren().add(row);
            }

            final int[] current = {0};
            final StackPane[] confirmRef = {null};
            final java.util.concurrent.ExecutorService[] poolRef = {null};
            Runnable stopPool = () -> {
                java.util.concurrent.ExecutorService p = poolRef[0];
                poolRef[0] = null;
                if (p != null) p.shutdownNow();
            };
            stopPoolRef[0] = stopPool;
            java.util.function.IntConsumer select = idx -> {
                if (idx < 0 || idx >= count) return;
                current[0] = idx;
                for (int i = 0; i < count; i++) rows[i].setSelected(i == idx);
                String ref = skinRefs[idx];
                if (ref != null && !ref.isBlank()) {
                    preview.setSkinFile(ref);
                } else {
                    javafx.scene.image.Image fallback = profileFallbackImage(list.get(idx));
                    if (fallback != null) preview.setSkin(fallback);
                }
                previewName.setText(list.get(idx).name);
                if (confirmRef[0] != null) confirmRef[0].setDisable(false);
            };
            for (int i = 0; i < count; i++) {
                final int idx = i;
                rows[i].setOnMouseClicked(e -> {
                    if (!closed.get()) select.accept(idx);
                });
            }
            StackPane cancel = Ui.button("取消", Ui.BTN_NORMAL, () -> {
                win.closeModal();
                latch.countDown();
            });
            StackPane confirm = Ui.button("确定", Ui.BTN_HIGHLIGHT, () -> {
                int idx = current[0];
                if (idx < 0 || idx >= count) return;
                picked.set(list.get(idx));
                closed.set(true);
                preview.dispose();
                stopPool.run();
                win.closeModal();
                latch.countDown();
            });
            confirmRef[0] = confirm;
            select.accept(0);
            FlowPane actions = Ui.buttonRow(10, cancel, confirm);
            actions.setAlignment(Pos.CENTER_RIGHT);
            body.getChildren().addAll(hint, side, actions);
            card.getChildren().add(body);
            // Do not trigger login cancel when replacing the login dialog
            win.setModalCloseHook(null);
            win.showModal(card);
            // Closing via mask or ESC also releases waiters
            win.setModalCloseHook(() -> {
                closed.set(true);
                preview.dispose();
                stopPool.run();
                latch.countDown();
            });
            java.util.concurrent.ExecutorService pool = Threads.idlePool(3, "TCL-ProfileSkin");
            poolRef[0] = pool;
            for (int i = 0; i < count; i++) {
                final int idx = i;
                final Yggdrasil.Profile p = list.get(i);
                pool.execute(() -> {
                    if (closed.get()) return;
                    String ref;
                    try {
                        ref = Skins.fetchThirdParty(server, p, p.name);
                    } catch (Exception e) {
                        return;
                    }
                    if (ref == null || ref.isBlank() || closed.get()) return;
                    final String skinRef = ref;
                    javafx.application.Platform.runLater(() -> {
                        if (closed.get()) return;
                        skinRefs[idx] = skinRef;
                        javafx.scene.image.Image img = Theme.loadImage(skinRef);
                        if (img != null && !img.isError()) {
                            heads[idx].getChildren().setAll(Theme.headImage(img, 32));
                        }
                        if (current[0] == idx) preview.setSkinFile(skinRef);
                    });
                });
            }
        });
        latch.await(120, java.util.concurrent.TimeUnit.SECONDS);
        if (picked.get() == null && !cancelled.getAsBoolean()) {
            javafx.application.Platform.runLater(() -> {
                closed.set(true);
                if (previewRef[0] != null) previewRef[0].dispose();
                if (stopPoolRef[0] != null) stopPoolRef[0].run();
                win.setModalCloseHook(null);
                if (win.hasOpenModal()) win.closeModal();
            });
        }
        return picked.get();
    }

    private static javafx.scene.image.Image profileFallbackImage(Yggdrasil.Profile p) {
        String gender = defaultGender(formatUuid(p.id));
        javafx.scene.image.Image img = Theme.loadImage(gender + ".png");
        if (img == null || img.isError()) img = Theme.loadImage("Steve.png");
        return img;
    }

    public static void nideCard(MainWindow win) {
        VBox card = msgCard("登录统一通行证");
        final Data d = Data.get();
        VBox form = new VBox(8);
        form.setPadding(new Insets(15, 7, 0, 7));
        TextField code = Ui.field("服务器码（联系服务器管理员获取）");
        code.setText(d.get("CacheNideServer", ""));
        code.setPrefHeight(32);
        TextField email = Ui.field("用户名");
        email.setPrefHeight(32);
        PasswordField password = Ui.password("密码");
        password.setPrefHeight(32);
        Label link = Ui.label("注册账号", 12, Theme.accentText());
        link.setCursor(javafx.scene.Cursor.HAND);
        link.setOnMouseClicked(e -> {
            boolean hasName = email.getText() != null && !email.getText().trim().isEmpty();
            if (!hasName) {
                String c = normalizeNideCode(code.getText());
                if (c.isEmpty()) {
                    win.toast("需要服务器码", "注册页地址由服务器码决定，请先填写服务器码（向服务器管理员索取）。", 3);
                    return;
                }
                Shell.openUrl(Yggdrasil.MC_USER_LOGIN + c + "/register");
            } else {
                Shell.openUrl(Yggdrasil.MC_USER_LOGIN + "account/login");
            }
        });
        HBox linkRow = new HBox();
        linkRow.setAlignment(Pos.CENTER_LEFT);
        linkRow.getChildren().addAll(Ui.label("没有账号？", 12, Theme.gray2), link);
        final StackPane[] lRef = new StackPane[1];
        final java.util.concurrent.atomic.AtomicBoolean cancelled = new java.util.concurrent.atomic.AtomicBoolean();
        StackPane login = Ui.button("登录并添加", Ui.BTN_HIGHLIGHT, () -> {
            String c = normalizeNideCode(code.getText());
            String usr = (email.getText() == null ? "" : email.getText().trim());
            String pwd = password.getText() == null ? "" : password.getText();
            if (c.isEmpty() || usr.isEmpty() || pwd.isEmpty()) {
                win.toast("请完整填写", "服务器码、用户名与密码均不能为空。", 2);
                return;
            }
            lRef[0].setDisable(true);
            Plugins.emit(LauncherEvents.ACCOUNT_LOGIN_START,
                    "type", "nide", "account", usr, "server", c);
            Thread worker = new Thread(() -> {
                try {
                    if (cancelled.get()) return;
                    Yggdrasil.Server auth = new Yggdrasil.Server(
                            Yggdrasil.MC_USER_AUTH + c + "/", "统一通行证");
                    Yggdrasil.Session session = Yggdrasil.authenticate(auth, usr, pwd,
                            java.util.UUID.randomUUID().toString());
                    Yggdrasil.Profile profile = session.selected;
                    if (profile == null && !session.available.isEmpty()) {
                        profile = session.available.get(0);
                        session = Yggdrasil.refresh(auth, session.accessToken, session.clientToken, profile);
                        if (session.selected != null) profile = session.selected;
                    }
                    if (profile == null) throw new Yggdrasil.AuthException(0, "这个账号还没有游戏角色，请先创建角色");
                    final String fname = profile.name;
                    String uuid = formatUuid(profile.id);
                    final String fuuid = uuid.isEmpty() ? Data.offlineUuid(fname) : uuid;
                    final String ftoken = session.accessToken;
                    final String fclient = session.clientToken;
                    final String fskin = fetchYggdrasilSkin(auth, profile);
                    javafx.application.Platform.runLater(() -> {
                        if (cancelled.get()) return;
                        Data.Account a = new Data.Account(fname, fuuid, fskin, true);
                        a.accessToken = ftoken;
                        a.clientToken = fclient;
                        a.userType = "nide";
                        a.server = c;
                        a.loginName = usr;
                        d.accounts.add(a);
                        d.selectedAccount = d.accounts.size() - 1;
                        // Keep the server code to build the registration link
                        if (!c.isEmpty()) d.set("CacheNideServer", c);
                        d.save();
                        Plugins.emit(LauncherEvents.ACCOUNT_LOGIN_SUCCESS,
                                "name", fname, "uuid", fuuid, "type", "nide", "online", true,
                                "server", c, "added", true);
                        Plugins.emit(LauncherEvents.ACCOUNT_ADD,
                                "name", fname, "uuid", fuuid, "type", "nide", "online", true);
                        Plugins.emit(LauncherEvents.ACCOUNT_SELECT,
                                "name", fname, "uuid", fuuid, "type", "nide",
                                "index", d.selectedAccount);
                        win.refreshAccountBadge();
                        win.closeModal();
                        win.openPage(win.currentKey, false);
                        win.toast("已添加统一通行证账户", fname, 1);
                    });
                } catch (Yggdrasil.AuthException e) {
                    javafx.application.Platform.runLater(() -> {
                        if (cancelled.get()) return;
                        Plugins.emit(LauncherEvents.ACCOUNT_LOGIN_FAILED,
                                "type", "nide", "account", usr,
                                "reason", e.getMessage() == null ? "" : e.getMessage());
                        win.toast("登录失败", e.getMessage(), 3);
                        if (lRef[0] != null) lRef[0].setDisable(false);
                    });
                } catch (Exception e) {
                    javafx.application.Platform.runLater(() -> {
                        if (!cancelled.get()) {
                            Plugins.emit(LauncherEvents.ACCOUNT_LOGIN_FAILED,
                                    "type", "nide", "account", usr,
                                    "reason", e.getMessage() == null ? e.toString() : e.getMessage());
                            if (lRef[0] != null) lRef[0].setDisable(false);
                        }
                    });
                    if (!cancelled.get()) Errors.error("统一通行证登录失败", e);
                }
            }, "TCL-Nide-Login");
            worker.setDaemon(true);
            worker.start();
        });
        lRef[0] = login;
        FlowPane actions = Ui.buttonRow(8);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getChildren().addAll(Ui.button("取消", Ui.BTN_NORMAL, win::closeModal), login);
        form.getChildren().addAll(code, email, password, linkRow, actions);
        card.getChildren().add(form);
        win.showModal(card);
        win.setModalCloseHook(() -> cancelled.set(true));
    }

    private static String normalizeNideCode(String raw) {
        String s = raw == null ? "" : raw.trim();
        if (s.isEmpty()) return "";
        int scheme = s.indexOf("://");
        if (scheme >= 0) {
            int slash = s.indexOf('/', scheme + 3);
            s = slash < 0 ? "" : s.substring(slash + 1);
        }
        int hostSlash = s.indexOf('/');
        if (hostSlash > 0 && s.substring(0, hostSlash).contains(":")) s = s.substring(hostSlash + 1);
        while (s.startsWith("/")) s = s.substring(1);
        int cut = s.indexOf('/');
        if (cut >= 0) s = s.substring(0, cut);
        int q = s.indexOf('?');
        if (q >= 0) s = s.substring(0, q);
        return s.trim().replaceAll("[^A-Za-z0-9._-]", "");
    }

    private static Node headPreview(String skinName) {
        javafx.scene.image.Image img = Theme.loadImage(skinName + ".png");
        return img == null ? Theme.icon("user", 17, Theme.text) : Theme.headImage(img, 20);
    }

    public static void skinPicker(MainWindow win, Data.Account account) {
        new SkinEditor(win, account).show();
    }

    private static final class SkinEditor {
        static final String[] TITLES = {"默认", "Steve", "Alex", "正版玩家皮肤", "本地皮肤图片文件", "LittleSkin 皮肤站", "自定义皮肤站"};
        static final String[] INFOS = {
                "根据玩家名自动选择默认皮肤", "经典 Steve 皮肤", "细手臂 Alex 皮肤",
                "输入一个正版 ID，套用它当前使用的皮肤", "从电脑中选择一张 64×32 或 64×64 的皮肤图片",
                "输入 LittleSkin 上的角色名，直接拉取该角色皮肤", "填写 Blessing Skin 等站点的 CSL 地址与角色名"};

        final MainWindow win;
        final Data.Account account;
        // Microsoft accounts can upload skins to Mojang; third-party Yggdrasil skins stay site-managed.
        final boolean msAccount;
        final boolean readOnly;
        final int[] type = {0};
        final String[] skinRes;
        final int[] ticket = {0};
        final boolean[] slim;
        final byte[][] pendingLocal = {null};
        final Skin3D viewer;
        final Ui.ListItem[] items = new Ui.ListItem[TITLES.length];
        Ui.Check slimCheck;
        StackPane cancelBtn;
        StackPane confirmBtn;
        boolean uploading;
        boolean closed;

        SkinEditor(MainWindow win, Data.Account account) {
            this.win = win;
            this.account = account;
            this.msAccount = account.online && "msa".equals(account.userType);
            this.readOnly = account.online && !msAccount;
            this.skinRes = new String[]{account.skin == null ? "" : account.skin};
            boolean s = "Alex".equals(defaultGender(account.uuid));
            try (java.io.InputStream in = Theme.imageStream(this.skinRes[0])) {
                if (in != null) s = Skins.detectSlim(Io.read(in, Skins.MAX_PNG_BYTES));
            } catch (Exception ignored) {
            }
            this.slim = new boolean[]{s};
            this.viewer = new Skin3D(196, 240);
        }

        void show() {
            VBox card = msgCard(Lang.t(readOnly ? "查看皮肤" : "编辑皮肤") + " - " + account.name);
            card.setPrefWidth(580);
            card.setMinWidth(0);
            VBox body = new VBox(10);
            body.setPadding(new Insets(15, 7, 0, 7));
            body.setMinWidth(0);

            if (!skinRes[0].isEmpty()) viewer.setSkinFile(skinRes[0]);
            if (!viewer.hasSkin()) {
                javafx.scene.image.Image defImg = builtinImage(defaultGender(account.uuid) + ".png");
                if (defImg != null) viewer.setSkin(defImg);
                if (!viewer.hasSkin()) {
                    javafx.scene.image.Image steveImg = builtinImage("Steve.png");
                    if (steveImg != null) viewer.setSkin(steveImg);
                }
            }
            StackPane previewBack = new StackPane(viewer);
            previewBack.setAlignment(Pos.CENTER);
            previewBack.setPrefSize(216, 240);
            previewBack.setMinSize(216, 240);
            previewBack.setMaxSize(216, 240);
            previewBack.setBackground(Ui.fill(Theme.brush7, 5));

            StackPane zoomLayer = new StackPane();
            zoomLayer.setPickOnBounds(false);
            zoomLayer.setPadding(new Insets(6));
            HBox zoomBar = new HBox(6);
            zoomBar.setAlignment(Pos.CENTER_LEFT);
            zoomBar.setPickOnBounds(false);
            zoomBar.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
            StackPane.setAlignment(zoomBar, Pos.BOTTOM_LEFT);
            zoomBar.getChildren().addAll(
                    Ui.iconButton("plus", 26, 14, "放大", () -> viewer.zoomBy(0.2)),
                    Ui.iconButton("minus", 26, 14, "缩小", () -> viewer.zoomBy(-0.2)));
            if (!readOnly) {
                zoomBar.getChildren().add(
                        Ui.iconButton("image", 26, 14, "选择本地皮肤图片", this::pickLocalSkin));
            }
            final StackPane[] rotateBtns = new StackPane[2];
            rotateBtns[0] = Ui.iconButton("pause", 26, 14, "暂停动画", () -> {
                viewer.setAutoRunning(false);
                rotateBtns[0].setVisible(false);
                rotateBtns[0].setManaged(false);
                rotateBtns[1].setVisible(true);
                rotateBtns[1].setManaged(true);
            });
            rotateBtns[1] = Ui.iconButton("play", 26, 14, "播放动画", () -> {
                viewer.setAutoRunning(true);
                rotateBtns[1].setVisible(false);
                rotateBtns[1].setManaged(false);
                rotateBtns[0].setVisible(true);
                rotateBtns[0].setManaged(true);
            });
            rotateBtns[1].setVisible(false);
            rotateBtns[1].setManaged(false);
            StackPane rotateHost = new StackPane(rotateBtns[0], rotateBtns[1]);
            rotateHost.setPickOnBounds(false);
            rotateHost.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
            StackPane.setAlignment(rotateHost, Pos.BOTTOM_RIGHT);
            zoomLayer.getChildren().addAll(zoomBar, rotateHost);
            previewBack.getChildren().add(zoomLayer);

            Node[] srcIcon = {
                    headPreview(defaultGender(account.uuid)), headPreview("Steve"), headPreview("Alex"),
                    Theme.icon("globe", 17, Theme.text), Theme.icon("image", 17, Theme.text),
                    Theme.icon("cloud-download", 17, Theme.text), Theme.icon("server", 17, Theme.text)};
            VBox list = new VBox(0);
            list.setMinWidth(0);
            list.setMaxWidth(Double.MAX_VALUE);
            for (int i = 0; i < items.length; i++) {
                final int t = i;
                items[i] = new Ui.ListItem(srcIcon[t], TITLES[t], INFOS[t], 36);
                items[i].setOnMouseClicked(e -> select(t));
                list.getChildren().add(items[i]);
            }
            ScrollPane srcScroll = Ui.scroll(list);
            srcScroll.setPrefViewportHeight(272);
            srcScroll.setMinHeight(0);
            srcScroll.setMaxHeight(Double.MAX_VALUE);
            VBox.setVgrow(srcScroll, Priority.ALWAYS);
            VBox right = new VBox(8);
            right.setMinWidth(0);
            right.setMaxWidth(Double.MAX_VALUE);
            right.getChildren().add(srcScroll);

            HBox side = new HBox(12);
            side.setAlignment(Pos.TOP_LEFT);
            side.setMinWidth(0);
            side.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(previewBack, Priority.NEVER);
            HBox.setHgrow(right, Priority.ALWAYS);
            side.getChildren().addAll(previewBack, right);
            String hintKey = readOnly ? "拖动模型可旋转查看；第三方皮肤站账户请到皮肤站网页更换皮肤。"
                    : msAccount ? "拖动模型可旋转查看；选好来源后点「确定」上传到正版账户。"
                    : "拖动模型可旋转查看，选好来源后点「确定」生效。";
            Label hint = Ui.label(hintKey, 13, Theme.gray2);
            hint.setWrapText(true);
            hint.setMinWidth(0);
            hint.setMaxWidth(Double.MAX_VALUE);
            FlowPane bottom = new FlowPane(12, 8);
            bottom.setAlignment(Pos.CENTER_RIGHT);
            bottom.setMinWidth(0);
            bottom.setMaxWidth(Double.MAX_VALUE);
            hint.prefWidthProperty().bind(Bindings.createDoubleBinding(
                    () -> Math.max(140, Math.min(360, bottom.getWidth() * 0.55)), bottom.widthProperty()));
            bottom.getChildren().add(hint);
            if (msAccount) {
                slimCheck = Ui.checkBox("细手臂（Alex）", slim[0]);
                slimCheck.setOnAction(() -> slim[0] = slimCheck.isSelected());
                bottom.getChildren().add(slimCheck);
            }
            if (readOnly) {
                if ("legacy".equals(account.userType)) {
                    bottom.getChildren().add(Ui.button("打开平台", Ui.BTN_THEME,
                            () -> openPlatform(win, account.server)));
                }
                bottom.getChildren().add(Ui.button("关闭", Ui.BTN_NORMAL, this::close));
            } else {
                cancelBtn = Ui.button("取消", Ui.BTN_NORMAL, this::close);
                confirmBtn = Ui.button("确定", Ui.BTN_HIGHLIGHT, this::confirm);
                bottom.getChildren().addAll(cancelBtn, confirmBtn);
            }

            body.getChildren().addAll(side, bottom);
            card.getChildren().add(body);

            type[0] = sourceOf(account);
            refreshSelection();

            win.showModal(card);
            win.setModalCloseHook(() -> {
                closed = true;
                ticket[0]++;
                viewer.dispose();
            });
        }

        void close() {
            if (uploading) return;
            closed = true;
            ticket[0]++;
            viewer.dispose();
            win.closeModal();
        }

        void refreshSelection() {
            for (int i = 0; i < items.length; i++) items[i].setSelected(i == type[0]);
        }

        void select(int t) {
            if (uploading || closed) return;
            if (readOnly) {
                if (t >= 0 && t <= 2) {
                    applyBuiltinSource(t);
                    return;
                }
                refreshSelection();
                win.toast("当前账户的皮肤由皮肤站管理",
                        t == 4 ? "本地图片皮肤可直接用于离线账户或上传到微软正版账户；当前账户请到皮肤站网页更换。"
                                : "可点击下方「打开平台」前往皮肤站网页获取或更换皮肤。", 2);
                return;
            }
            switch (t) {
                case 0, 1, 2 -> applyBuiltinSource(t);
                case 4 -> pickLocalSkin();
                case 3, 5, 6 -> openFetchDialog(t);
                default -> {
                }
            }
        }

        // Load bundled skins from classpath directly so a local skins/Steve.png cannot shadow them.
        private static javafx.scene.image.Image builtinImage(String fileName) {
            try (java.io.InputStream in = Theme.resStream("images/" + fileName)) {
                if (in == null) return null;
                javafx.scene.image.Image img = new javafx.scene.image.Image(in);
                return img.isError() ? null : img;
            } catch (Exception e) {
                return null;
            }
        }

        void applyBuiltinSource(int t) {
            String which = switch (t) {
                case 1 -> "Steve";
                case 2 -> "Alex";
                default -> defaultGender(account.uuid);
            };
            javafx.scene.image.Image img = builtinImage(which + ".png");
            if (img == null) {
                win.toast("皮肤预览加载失败", TITLES[t], 3);
                refreshSelection();
                return;
            }
            viewer.setSkin(img);
            if (!viewer.hasSkin()) {
                win.toast("皮肤预览加载失败", TITLES[t], 3);
                refreshSelection();
                return;
            }
            pendingLocal[0] = null;
            skinRes[0] = which + ".png";
            type[0] = t;
            slim[0] = "Alex".equals(which);
            if (slimCheck != null) slimCheck.setSelected(slim[0]);
            refreshSelection();
        }

        // Uses JavaFX native system FileChooser; decodes off FX and writes to disk only on confirm.
        void pickLocalSkin() {
            if (uploading || closed || readOnly) return;
            refreshSelection();
            java.io.File file;
            try {
                file = FileDialogs.choosePng(win, "选择皮肤图片");
            } catch (Exception ex) {
                Data.get().log("打开皮肤文件选择器失败：" + Log.describe(ex));
                win.toast("无法打开文件选择窗口", reasonOf(ex), 3);
                refreshSelection();
                return;
            }
            if (file == null) {
                refreshSelection();
                return;
            }
            final java.io.File chosen = file;
            final int my = ++ticket[0];
            Thread worker = new Thread(() -> {
                Skins.Decoded decoded = null;
                String error = null;
                try {
                    java.nio.file.Path src = chosen.toPath();
                    if (!java.nio.file.Files.isRegularFile(src)) throw new java.io.IOException(Lang.t("皮肤文件不存在"));
                    if (java.nio.file.Files.size(src) > Skins.MAX_PNG_BYTES) {
                        throw new java.io.IOException(Lang.t("皮肤文件过大"));
                    }
                    decoded = Skins.decode(java.nio.file.Files.readAllBytes(src), msAccount);
                } catch (Exception ex) {
                    error = reasonOf(ex);
                    Data.get().log("导入本地皮肤失败：" + Log.describe(ex));
                }
                final Skins.Decoded result = decoded;
                final String failure = error;
                javafx.application.Platform.runLater(() -> {
                    if (closed || my != ticket[0]) return;
                    if (result == null) {
                        refreshSelection();
                        win.toast("导入本地皮肤失败", failure == null ? Lang.t("未知错误") : failure, 3);
                        return;
                    }
                    viewer.setSkin(result.image);
                    pendingLocal[0] = result.png;
                    type[0] = 4;
                    slim[0] = result.slim;
                    if (slimCheck != null) slimCheck.setSelected(slim[0]);
                    refreshSelection();
                    win.toast("已载入本地皮肤", msAccount ? "点「确定」上传后生效。" : "点「确定」后生效。", 1);
                });
            }, "TCL-SkinImport");
            worker.setDaemon(true);
            worker.start();
        }

        static String reasonOf(Throwable ex) {
            String m = ex.getMessage();
            return m == null || m.isBlank() ? Lang.t("未知错误") : m;
        }

        private java.io.InputStream openSkinStream() throws Exception {
            java.io.InputStream in = skinRes[0].startsWith("Skins/")
                    ? Theme.imageStream(skinRes[0]) : Theme.resStream("images/" + skinRes[0]);
            return in != null ? in : Theme.imageStream(skinRes[0]);
        }

        private byte[] readSkinBytes() throws Exception {
            try (java.io.InputStream in = openSkinStream()) {
                if (in == null) throw new java.io.IOException(Lang.t("找不到皮肤文件。"));
                return Io.read(in, Skins.MAX_PNG_BYTES);
            }
        }

        void confirm() {
            if (uploading || closed) return;
            if (pendingLocal[0] == null && skinRes[0].isEmpty()) {
                win.toast("还没有可用的皮肤预览", "先选择一个来源并获取成功后，再点「确定」。", 2);
                return;
            }
            if (!msAccount) {
                try {
                    String target = pendingLocal[0] != null
                            ? Skins.writeValidated(account.name, pendingLocal[0]) : skinRes[0];
                    account.skin = target;
                    Data.get().save();
                    close();
                    win.refreshAccountBadge();
                    win.openPage(win.currentKey, false);
                    win.toast("皮肤已更换", account.name, 1);
                } catch (Exception ex) {
                    Data.get().log("保存皮肤失败：" + Log.describe(ex));
                    win.toast("保存失败", reasonOf(ex), 3);
                }
                return;
            }
            uploadToMojang();
        }

        void uploadToMojang() {
            uploading = true;
            if (cancelBtn != null) cancelBtn.setDisable(true);
            if (slimCheck != null) slimCheck.setDisable(true);
            for (Ui.ListItem it : items) it.setDisable(true);
            final Label confirmLabel = confirmBtn == null ? null
                    : (Label) confirmBtn.getChildren().get(0);
            final String oldLabel = confirmLabel == null ? "" : confirmLabel.getText();
            if (confirmBtn != null) confirmBtn.setDisable(true);
            if (confirmLabel != null) confirmLabel.setText(Lang.t("上传中…"));
            final boolean variantSlim = slim[0];
            final byte[] localBytes = pendingLocal[0];
            Thread worker = new Thread(() -> {
                String result = null;
                String error = null;
                try {
                    byte[] png = localBytes != null ? localBytes : readSkinBytes();
                    Skins.validatePng(png, true);
                    result = MsAuth.uploadSkin(account, png, variantSlim);
                } catch (Exception ex) {
                    error = reasonOf(ex);
                    Data.get().log("更换正版皮肤失败：" + Log.describe(ex));
                }
                final String uploaded = result;
                final String reason = error;
                javafx.application.Platform.runLater(() -> {
                    if (uploaded != null) {
                        // Persist even if the dialog was replaced by another window during upload.
                        account.skin = uploaded;
                        Data.get().save();
                    }
                    if (closed) {
                        if (uploaded != null) win.refreshAccountBadge();
                        return;
                    }
                    if (uploaded != null) {
                        closed = true;
                        ticket[0]++;
                        viewer.dispose();
                        win.closeModal();
                        win.refreshAccountBadge();
                        win.openPage(win.currentKey, false);
                        win.toast("正版皮肤已更换", account.name, 1);
                    } else {
                        uploading = false;
                        if (cancelBtn != null) cancelBtn.setDisable(false);
                        if (confirmBtn != null) confirmBtn.setDisable(false);
                        if (slimCheck != null) slimCheck.setDisable(false);
                        for (Ui.ListItem it : items) it.setDisable(false);
                        if (confirmLabel != null) confirmLabel.setText(oldLabel);
                        win.toast("皮肤更换失败", reason == null ? Lang.t("未知错误") : reason, 3);
                    }
                });
            }, "TCL-SkinUpload");
            worker.setDaemon(true);
            worker.start();
        }

        void openFetchDialog(int t) {
            VBox card = msgCard(Lang.t(TITLES[t]));
            card.setPrefWidth(420);
            card.setMinWidth(0);
            Label info = Ui.label(INFOS[t], 12.5, Theme.gray2);
            info.setWrapText(true);
            info.setMinWidth(0);
            info.setMaxWidth(Double.MAX_VALUE);
            TextField nameField = Ui.field("玩家名 / 角色名");
            nameField.setMaxWidth(Double.MAX_VALUE);
            TextField apiField = Ui.field("皮肤站地址，例如 https://littleskin.cn/csl");
            apiField.setMaxWidth(Double.MAX_VALUE);

            final boolean[] busy = {false};
            StackPane cancel = Ui.button("取消", Ui.BTN_NORMAL, () -> {
                if (!busy[0]) win.closeSubModal();
            });
            StackPane fetch = Ui.button("获取皮肤", Ui.BTN_THEME, null);
            Label fetchLabel = (Label) fetch.getChildren().get(0);
            FlowPane actions = Ui.buttonRow(10);
            actions.setAlignment(Pos.CENTER_RIGHT);
            actions.getChildren().addAll(cancel, fetch);

            VBox form = new VBox(12);
            form.setPadding(new Insets(15, 7, 0, 7));
            form.setMinWidth(0);
            form.setMaxWidth(Double.MAX_VALUE);
            form.getChildren().addAll(info, nameField);
            if (t == 6) form.getChildren().add(apiField);
            form.getChildren().add(actions);
            card.getChildren().add(form);

            final Runnable[] settle = new Runnable[1];
            settle[0] = () -> {
                busy[0] = false;
                fetch.setDisable(false);
                cancel.setDisable(false);
                fetchLabel.setText(Lang.t("获取皮肤"));
                win.setSubModalDismissable(true);
            };
            fetch.setOnMouseClicked(e -> {
                if (busy[0]) return;
                String who = nameField.getText() == null ? "" : nameField.getText().trim();
                if (who.isEmpty()) {
                    win.toast("缺少玩家名", "请先填写玩家名。", 2);
                    return;
                }
                String api = apiField.getText() == null ? "" : apiField.getText().trim();
                if (t == 6 && api.isEmpty()) {
                    win.toast("缺少皮肤站地址", "填 Blessing Skin 那类站点的 CSL 地址～", 2);
                    return;
                }
                busy[0] = true;
                fetch.setDisable(true);
                cancel.setDisable(true);
                fetchLabel.setText(Lang.t("获取中…"));
                win.setSubModalDismissable(false);
                int my = ++ticket[0];
                Thread worker = new Thread(() -> {
                    String target;
                    try {
                        target = t == 3 ? fetchMojangSkin(who, account.name)
                                : fetchCslSkin(t == 5 ? "https://littleskin.cn" : api, who, account.name);
                    } catch (Exception e2) {
                        Data.get().log("获取皮肤失败：" + Log.describe(e2));
                        javafx.application.Platform.runLater(() -> {
                            if (closed || my != ticket[0]) return;
                            settle[0].run();
                            win.toast("获取皮肤失败", reasonOf(e2), 3);
                        });
                        return;
                    }
                    Skins.Decoded decoded = null;
                    String decodeErr = null;
                    try (java.io.InputStream in = Theme.imageStream(target)) {
                        if (in == null) throw new java.io.IOException(Lang.t("找不到皮肤文件。"));
                        decoded = Skins.decode(Io.read(in, Skins.MAX_PNG_BYTES), false);
                    } catch (Exception ex) {
                        decodeErr = reasonOf(ex);
                    }
                    final Skins.Decoded result = decoded;
                    final String decodeFailure = decodeErr;
                    javafx.application.Platform.runLater(() -> {
                        if (closed || my != ticket[0]) return;
                        if (result == null) {
                            settle[0].run();
                            win.toast("获取皮肤失败", decodeFailure != null ? decodeFailure
                                    : Lang.t("皮肤预览加载失败，未更改当前皮肤"), 3);
                            return;
                        }
                        viewer.setSkin(result.image);
                        skinRes[0] = target;
                        pendingLocal[0] = null;
                        type[0] = t;
                        slim[0] = result.slim;
                        if (slimCheck != null) slimCheck.setSelected(slim[0]);
                        refreshSelection();
                        settle[0].run();
                        win.closeSubModal();
                        win.toast("已获取皮肤", who, 1);
                    });
                }, "TCL-SkinFetch");
                worker.setDaemon(true);
                worker.start();
            });
            win.showSubModal(card, true);
            Platform.runLater(nameField::requestFocus);
        }
    }

    public static void platformAccounts(MainWindow win, Data.Account source) {
        if (source == null) return;
        VBox card = msgCard("账户平台");
        card.setPrefWidth(490);
        card.setMinWidth(0);

        VBox body = new VBox(8);
        body.setPadding(new Insets(15, 7, 0, 7));
        String platform = platformLabel(source.server);
        Label hint = Ui.label(Lang.tf("当前平台：%s · 点一下就切账户",
                platform), 13, Theme.gray2);
        hint.setWrapText(true);
        hint.setMaxWidth(Double.MAX_VALUE);
        hint.setMinWidth(0);
        Label more = Ui.label("同一皮肤站账号可添加多个角色，重复登录并选择其他角色添加后，在列表中点击即可切换。", 12.5, Theme.gray2);
        more.setWrapText(true);
        more.setMaxWidth(Double.MAX_VALUE);
        more.setMinWidth(0);

        VBox list = new VBox(2);
        list.setMinWidth(0);
        list.setMaxWidth(Double.MAX_VALUE);
        Data d = Data.get();
        java.util.Map<String, java.util.List<Data.Account>> groups = new java.util.LinkedHashMap<>();
        for (Data.Account a : d.accounts) {
            if (!"legacy".equals(a.userType) || !a.online) continue;
            String key = normalizeServer(a.server);
            if (key.isEmpty()) continue;
            groups.computeIfAbsent(key, ignored -> new java.util.ArrayList<>()).add(a);
        }
        int count = 0;
        for (java.util.Map.Entry<String, java.util.List<Data.Account>> group : groups.entrySet()) {
            List<Data.Account> accounts = group.getValue();
            if (accounts.isEmpty()) continue;
            Label header = Ui.semi(platformLabel(group.getKey()), 12, Theme.accentText());
            header.setPadding(new Insets(count == 0 ? 0 : 8, 0, 2, 2));
            list.getChildren().add(header);
            for (Data.Account a : accounts) {
                int index = d.accounts.indexOf(a);
                String subtitle = a.loginName == null || a.loginName.isBlank()
                        ? formatUuid(a.uuid) : a.loginName;
                Ui.ListItem row = new Ui.ListItem(Ui.avatar(a, 26), a.name, subtitle, 44);
                row.setSelected(index == d.selectedAccount);
                row.setOnMouseClicked(e -> switchPlatformAccount(win, a));
                list.getChildren().add(row);
                count++;
            }
        }
        if (count == 0) {
            list.getChildren().add(Ui.label(Lang.t("这个平台下还没有已添加的账户。"), 13, Theme.text));
        }

        ScrollPane scroll = Ui.scroll(list);
        scroll.setPrefViewportHeight(Math.min(220, Math.max(60, count * 46 + groups.size() * 20)));

        StackPane open = Ui.button("打开平台", Ui.BTN_THEME, () -> openPlatform(win, source.server));
        StackPane add = Ui.button("添加其他角色", Ui.BTN_NORMAL, () -> {
            win.closeModal();
            yggdrasilCard(win, source.server, source.loginName);
        });
        FlowPane actions = Ui.buttonRow(10);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getChildren().addAll(open, add,
                Ui.button("关闭", Ui.BTN_NORMAL, win::closeModal));

        body.getChildren().addAll(hint, more, scroll, actions);
        card.getChildren().add(body);
        win.showModal(card);
    }

    private static void switchPlatformAccount(MainWindow win, Data.Account account) {
        Data d = Data.get();
        int index = d.accounts.indexOf(account);
        if (index < 0) return;
        d.selectedAccount = index;
        d.save();
        Plugins.emit(LauncherEvents.ACCOUNT_SELECT,
                "name", account.name == null ? "" : account.name,
                "uuid", account.uuid == null ? "" : account.uuid,
                "type", account.userType == null ? "offline" : account.userType,
                "index", index);
        win.closeModal();
        win.refreshAccountBadge();
        win.openPage(win.currentKey, false);
        win.toast("已切换启动账户", account.name, 1);
    }

    private static String normalizeServer(String value) {
        String s = value == null ? "" : value.trim();
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    private static boolean sameServer(String left, String right) {
        return normalizeServer(left).equalsIgnoreCase(normalizeServer(right));
    }

    static String platformLabel(String value) {
        String url = platformUrl(value);
        try {
            String host = java.net.URI.create(url).getHost();
            if (host != null && host.toLowerCase(java.util.Locale.ROOT).contains("littleskin.cn")) {
                return "LittleSkin";
            }
            return host == null ? value : host;
        } catch (Exception e) {
            return value == null ? "" : value;
        }
    }

    private static String platformUrl(String value) {
        String raw = value == null ? "" : value.trim();
        if (raw.isEmpty()) raw = "https://littleskin.cn/api/yggdrasil";
        if (!raw.contains("://")) raw = "https://" + raw;
        int query = raw.indexOf('?');
        if (query >= 0) raw = raw.substring(0, query);
        int cut = raw.toLowerCase(java.util.Locale.ROOT).lastIndexOf("/api/yggdrasil");
        if (cut > 0) raw = raw.substring(0, cut);
        while (raw.endsWith("/")) raw = raw.substring(0, raw.length() - 1);
        try {
            String host = java.net.URI.create(raw).getHost();
            if (host != null && host.toLowerCase(java.util.Locale.ROOT).contains("littleskin.cn")) {
                return raw + "/user?lang=zh_CN";
            }
        } catch (Exception ignored) {
        }
        return raw;
    }

    private static void openPlatform(MainWindow win, String value) {
        String url = platformUrl(value);
        try {
            if (!Shell.openUrl(url)) win.toast("无法打开平台", url, 2);
        } catch (Exception e) {
            win.toast("无法打开平台", url, 2);
        }
    }

    private static int sourceOf(Data.Account account) {
        String s = account.skin == null ? "" : account.skin;
        if (s.startsWith("Skins/")) return 4;
        if (s.startsWith("Steve")) return 1;
        if (s.startsWith("Alex")) return 2;
        return 0;
    }

    private static String fetchMojangSkin(String nameOrUuid, String accountName) throws Exception {
        String id = nameOrUuid.trim();
        String uuid;
        // parseInt overflows; validate 32-char UUIDs with a regex
        if (id.matches("[0-9a-fA-F]{32}")) {
            // Locale.ROOT: in Turkish "I".toLowerCase() becomes "ı" and breaks UUIDs
            uuid = id.toLowerCase(java.util.Locale.ROOT);
        } else {
            uuid = mojangUuidFromName(id);
        }
        String profile = httpGetString("https://sessionserver.mojang.com/session/minecraft/profile/" + uuid);
        String skinUrl = parseMojangSkinUrl(profile);
        if (skinUrl.isEmpty()) throw new Exception(Lang.t("没取到皮肤地址，该玩家可能用的是默认皮肤"));
        if (skinUrl.contains("http://")) skinUrl = skinUrl.replace("http://", "https://");
        return Skins.download(accountName, skinUrl);
    }

    private static String mojangUuidFromName(String name) throws Exception {
        String j;
        try {
            j = httpGetString("https://api.mojang.com/users/profiles/minecraft/"
                    + java.net.URLEncoder.encode(name, "UTF-8"));
        } catch (Exception e) {
            // Missing players return 204 and Http throws
            throw new Exception(Lang.t("查不到这个正版玩家：") + name + Lang.t("（ID 不存在或网络不通）"));
        }
        String id = Json.str(Json.obj(Json.parse(j)), "id", "");
        if (id.isEmpty()) throw new Exception(Lang.t("查不到这个正版玩家：") + name);
        return id;
    }

    private static String parseMojangSkinUrl(String profileJson) {
        try {
            List<Object> props = Json.arr(Json.parse(profileJson), "properties");
            for (Object o : props) {
                Map<String, Object> p = Json.obj(o);
                if (!"textures".equals(Json.str(p, "name", ""))) continue;
                String b64 = Json.str(p, "value", "");
                if (b64.isEmpty()) continue;
                String decoded = new String(Base64Safe.decode(b64),
                        java.nio.charset.StandardCharsets.UTF_8);
                Map<String, Object> tx = Json.obj(Json.obj(Json.parse(decoded), "textures"));
                String url = Json.str(Json.obj(tx, "SKIN"), "url", "");
                if (url.isEmpty()) url = Json.str(Json.obj(tx, "skin"), "url", "");
                if (!url.isEmpty()) return url;
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private static String fetchCslSkin(String base, String who, String accountName) throws Exception {
        String site = base == null ? "" : base.trim();
        if (site.isEmpty()) site = "https://littleskin.cn";
        if (!site.startsWith("http://") && !site.startsWith("https://")) site = "https://" + site;
        while (site.endsWith("/")) site = site.substring(0, site.length() - 1);
        String cslBase = site.toLowerCase(java.util.Locale.ROOT).endsWith("/csl") ? site : site + "/csl";
        String body = httpGetString(cslBase + "/" + java.net.URLEncoder.encode(who, "UTF-8") + ".json");
        Map<String, Object> json = Json.obj(Json.parse(body));
        if (Json.str(json, "username", "").isEmpty()) {
            throw new Exception(Lang.t("皮肤站上没有这个角色：") + who);
        }
        Map<String, Object> textures = Json.obj(json, "textures");
        if (textures.isEmpty()) textures = Json.obj(json, "skins");
        String hash = Json.str(textures, "slim", "");
        if (hash.isEmpty()) hash = Json.str(textures, "default", "");
        String url = "";
        for (String key : new String[]{"SKIN", "skin"}) {
            Map<String, Object> node = Json.obj(textures, key);
            if (node.isEmpty()) continue;
            url = Json.str(node, "url", "");
            if (!url.isEmpty()) break;
        }
        if (url.isEmpty()) {
            Object raw = json.get("skin");
            if (raw instanceof String str) url = str;
            else if (raw != null) url = Json.str(Json.obj(raw), "url", "");
        }
        if (url.isEmpty() && !hash.isEmpty()) url = cslBase + "/textures/" + hash;
        if (url.isEmpty()) throw new Exception(Lang.t("皮肤站返回里没有皮肤地址，这个角色可能还没上传皮肤"));
        return Skins.download(accountName, url);
    }

    private static String fetchYggdrasilSkin(Yggdrasil.Server server, Yggdrasil.Profile profile) {
        if (server == null || profile == null) return "Steve.png";
        try {
            return Skins.fetchThirdParty(server, profile, profile.name);
        } catch (Exception e) {
            Data.get().log("获取 Yggdrasil 皮肤失败：" + Log.describe(e));
        }
        return "Steve.png";
    }

    private static byte[] httpGetBytes(String url) throws Exception {
        // Shared pool retries 5xx automatically
        return Http.getBytes(url);
    }

    private static String httpGetString(String url) throws Exception {
        return new String(httpGetBytes(url), java.nio.charset.StandardCharsets.UTF_8);
    }

    private static String defaultGender(String uuidWithDash) {
        String u = uuidWithDash == null ? "" : uuidWithDash.replace("-", "");
        if (u.length() != 32) return "Steve";
        try {
            int a = Integer.parseInt(u.substring(7, 8), 16);
            int b = Integer.parseInt(u.substring(15, 16), 16);
            int c = Integer.parseInt(u.substring(23, 24), 16);
            int d = Integer.parseInt(u.substring(31, 32), 16);
            return ((a ^ b ^ c ^ d) % 2) == 1 ? "Alex" : "Steve";
        } catch (Exception e) {
            return "Steve";
        }
    }

    private static String formatUuid(String u) {
        String s = (u == null ? "" : u.replace("-", ""));
        if (s.length() != 32) return u == null ? "" : u;
        return s.substring(0, 8) + "-" + s.substring(8, 12) + "-" + s.substring(12, 16)
                + "-" + s.substring(16, 20) + "-" + s.substring(20);
    }

    public static void colorTag(MainWindow win, Data.Instance ins, Runnable onChanged) {
        win.showModal(buildColorCard(win, ins, onChanged), true);
    }

    static VBox buildColorCard(MainWindow win, Data.Instance ins, Runnable onChanged) {
        VBox card = msgCard("颜色标签");
        card.setPrefWidth(430);
        card.setMinWidth(0);

        VBox body = new VBox(12);
        body.setPadding(new Insets(14, 7, 0, 7));

        Label hint = Ui.label("给这个实例选一个颜色标记，列表里会显示一根竖条。", 13, Theme.gray2);
        hint.setWrapText(true);
        hint.setMaxWidth(Double.MAX_VALUE);
        hint.setMinWidth(0);

        FlowPane wrap = new FlowPane(10, 10);
        wrap.setPrefWrapLength(370);
        String current = ins == null ? "" : InstanceMeta.colorTag(ins);
        for (String[] preset : InstanceMeta.COLOR_TAGS) {
            StackPane dot = new StackPane();
            dot.setPrefSize(34, 34);
            dot.setMinSize(34, 34);
            dot.setMaxSize(34, 34);
            dot.setBackground(Ui.fill(colorOf(preset[1]), 17));
            dot.setCursor(javafx.scene.Cursor.HAND);
            if (!current.isEmpty() && current.equalsIgnoreCase(preset[1])) {
                Region ring = new Region();
                ring.setPrefSize(16, 16);
                ring.setMinSize(16, 16);
                ring.setMaxSize(16, 16);
                ring.setBackground(Ui.fill(Color.WHITE, 8));
                ring.setMouseTransparent(true);
                dot.getChildren().add(ring);
            }
            Ui.tooltip(dot, preset[0]);
            dot.setOnMouseClicked(e -> {
                if (win != null) win.closeModal();
                InstanceMeta.setColorTag(ins, preset[1]);
                if (onChanged != null) onChanged.run();
                if (win != null) win.toast("已设置颜色标签", preset[0], 1);
            });
            wrap.getChildren().add(dot);
        }
        body.getChildren().addAll(hint, wrap);

        FlowPane actions = Ui.buttonRow(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setPadding(new Insets(16, 7, 0, 7));
        actions.getChildren().addAll(
                Ui.button("清除标签", Ui.BTN_NORMAL, () -> {
                    if (win != null) win.closeModal();
                    InstanceMeta.setColorTag(ins, "");
                    if (onChanged != null) onChanged.run();
                    if (win != null) win.toast("已清除颜色标签", ins.name, 1);
                }),
                Ui.button("取消", Ui.BTN_HIGHLIGHT, () -> {
                    if (win != null) win.closeModal();
                }));

        card.getChildren().addAll(body, actions);
        return card;
    }

    private static javafx.scene.paint.Color colorOf(String hex) {
        try {
            return javafx.scene.paint.Color.web(hex);
        } catch (Exception e) {
            return Theme.gray3;
        }
    }
}
