package tcraft;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.Map;
import java.util.function.Supplier;

public final class LogShare {

    private static final String API = "https://api.logshare.cn/v1/log";
    private static final int MAX_CHARS = 5_000_000;

    public record Result(String id, String url, boolean deduplicated, int fileCount) {
    }

    private LogShare() {
    }

    public static Result upload(String content, String fileName) throws Exception {
        String text = content == null ? "" : content;
        if (text.isBlank()) throw new java.io.IOException(Lang.t("没有可上传的日志。"));
        if (text.length() > MAX_CHARS) {
            text = text.substring(0, MAX_CHARS) + "\n… 内容过大，其余部分已截断\n";
        }
        String name = fileName == null || fileName.isBlank() ? "TCraft.log" : fileName;
        String body = "{\"files\":[{\"name\":" + Json.quote(name) + ",\"content\":" + Json.quote(text)
                + "}],\"source\":" + Json.quote("tcraft/" + Build.VERSION) + "}";
        String response = Http.postOnce(API, body, Map.of("Accept", "application/json"), 45);
        Map<String, Object> root = Json.obj(Json.parse(response));
        if (!Json.bool(root, "success", false)) {
            throw new java.io.IOException(Json.str(root, "error", Json.str(root, "message", Lang.t("上传失败"))));
        }
        String url = Json.str(root, "url", "");
        if (url.isEmpty()) throw new java.io.IOException(Lang.t("服务端未返回日志链接"));
        return new Result(Json.str(root, "id", ""), url, Json.bool(root, "deduplicated", false),
                (int) Json.num(root, "fileCount", 1));
    }

    public static StackPane uploadButton(MainWindow win, Supplier<String> text, Supplier<String> fileName, VBox host) {
        StackPane button = Ui.button("上传日志", Ui.BTN_HIGHLIGHT, null);
        button.setOnMouseClicked(e -> startUpload(win, button, text, fileName, host));
        return button;
    }

    private static void startUpload(MainWindow win, StackPane button, Supplier<String> text,
                                    Supplier<String> fileName, VBox host) {
        if (button.isDisabled()) return;
        button.setDisable(true);
        setButtonText(button, Lang.t("正在上传…"));
        host.getChildren().setAll(Ui.label("正在上传日志到 LogShare.CN…", 12.5, Theme.gray2));
        reveal(host);
        Thread worker = new Thread(() -> {
            Result result = null;
            String error = null;
            try {
                result = upload(text.get(), fileName.get());
            } catch (Throwable t) {
                error = t.getMessage() == null ? "网络错误" : t.getMessage();
            }
            Result fResult = result;
            String fError = error;
            Platform.runLater(() -> {
                button.setDisable(false);
                setButtonText(button, Lang.t("重新上传"));
                if (fResult != null) showResult(win, host, fResult);
                else showError(win, host, fError);
            });
        }, "TCL-LogShare-Upload");
        worker.setDaemon(true);
        worker.start();
    }

    private static void showResult(MainWindow win, VBox host, Result result) {
        Label title = Ui.label(result.deduplicated()
                ? "相同日志已存在，已复用之前的链接：" : "上传成功，日志链接（至少保留 7 天）：", 12.5, Theme.text);
        TextField link = Ui.field("");
        link.setEditable(false);
        link.setText(result.url());
        link.setMaxWidth(Double.MAX_VALUE);
        link.setOnMouseClicked(e -> link.selectAll());
        boolean copied = copyToClipboard(result.url());
        Label tip = Ui.label(copied ? "链接已自动复制到剪贴板" : "", 11.5, Theme.gray2);
        FlowPane row = Ui.buttonRow(10);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getChildren().addAll(
                Ui.button("复制链接", Ui.BTN_THEME, () -> {
                    if (copyToClipboard(result.url())) win.toast("已复制日志链接", result.url(), 1);
                    else win.toast("复制失败", "请手动选中链接复制", 3);
                }),
                Ui.button("打开日志页面", Ui.BTN_NORMAL, () -> {
                    try {
                        Shell.openUrl(result.url());
                    } catch (Exception e) {
                        win.toast("无法打开网页", result.url(), 2);
                    }
                }));
        host.getChildren().setAll(title, link, row, tip);
        reveal(host);
        if (win != null) win.toast("日志已上传", copied ? "链接已复制到剪贴板" : result.url(), 1);
    }

    private static void showError(MainWindow win, VBox host, String error) {
        Label fail = Ui.label(Lang.t("上传失败：") + error + "\n" + Lang.t("请检查网络后重试，或改用复制、导出日志。"), 12.5, Theme.red);
        fail.setWrapText(true);
        host.getChildren().setAll(fail);
        reveal(host);
        if (win != null) win.toast("上传失败", error, 3);
    }

    private static boolean copyToClipboard(String text) {
        try {
            ClipboardContent cc = new ClipboardContent();
            cc.putString(text);
            Clipboard.getSystemClipboard().setContent(cc);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void reveal(VBox host) {
        host.setVisible(true);
        host.setManaged(true);
    }

    private static void setButtonText(StackPane button, String text) {
        for (Node n : button.getChildren()) {
            if (n instanceof Label label) {
                label.setText(text);
                break;
            }
        }
    }
}
