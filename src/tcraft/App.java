package tcraft;

import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class App extends Application {

    private MainWindow window;

    public static void main(String[] args) {
        Boot.main(args); // 走 Boot JavaFX 起不来还能提示
    }

    @Override
    public void start(Stage stage) {
        // startup failures after Application.launch must stay inside JavaFX so the error dialog can show
        try {
            startApp(stage);
        } catch (Throwable t) {
            showFatal(t);
        }
    }

    private void startApp(Stage stage) {
        Log.startSession();
        long tPhase = System.nanoTime();

        try {
            // 全局异常 FX 线程弹窗 后台只记日志
            Thread.setDefaultUncaughtExceptionHandler((thread, throwable) ->
                    Errors.uncaught(thread, throwable, false));
            Thread.currentThread().setUncaughtExceptionHandler((thread, throwable) ->
                    Errors.uncaught(thread, throwable, true));
            Theme.init();
            Theme.applyComponentOpacity();
            applyInitialTheme();
            // Data 就绪后重建带代理的客户端
            Data.get().applyProxy();
            Data.get().log("数据目录：" + Resources.home());
            if (Boolean.getBoolean("tcl.time")) {
                Data.get().log("阶段：主题与语言 " + (System.nanoTime() - tPhase) / 1_000_000 + " ms");
            }
            Thread cleanup = new Thread(EasyTier::killLeftovers, "TCL-Cleanup");
            cleanup.setDaemon(true);
            cleanup.start();
        } catch (Throwable t) {
            showFatal(t);
            return;
        }

        try {
            window = new MainWindow(stage);
            if (Boolean.getBoolean("tcl.time")) {
                Data.get().log("阶段：界面构建 " + (System.nanoTime() - tPhase) / 1_000_000 + " ms");
            }
            // 首帧优先 重活留到空闲
            window.prepareIntro();
            stage.show();
            window.recoverRunningGame();
            if (Boolean.getBoolean("tcl.time")) {
                Data.get().log("阶段：显示 " + (System.nanoTime() - tPhase) / 1_000_000 + " ms");
            }
            stage.setAlwaysOnTop(false);
            window.playIntroWhenReady();
            // sample frames after the intro and degrade only on sustained drops
            Jank.setEnabled(Data.get().getBool("SystemJankGuard", true));
            PauseTransition legalPrompt = new PauseTransition(Duration.millis(900));
            legalPrompt.setOnFinished(e -> Legal.ensureAccepted(window));
            legalPrompt.play();
            Plugins.get().attach(window);
            // 通知旧进程收掉启动窗
            try {
                Files.writeString(Resources.logDir().resolve(".window-ready"), "1");
            } catch (Exception ignored) {
            }
            if (!Data.get().getBool("SystemDebugMode", false)) {
                // 关重定向流才能删 java-error.log
                try {
                    System.out.close();
                    System.err.close();
                } catch (Exception ignored) {
                }
            }
            Resources.cleanupNoiseLogs();
            long ms = (System.nanoTime() - Boot.STARTED_AT) / 1_000_000L;
            Data.get().log("启动完成，用时 " + ms + " ms");
        } catch (Throwable t) {
            showFatal(t);
            return;
        }
        stage.setAlwaysOnTop(false);
        javafx.application.Platform.runLater(() -> {
            stage.setAlwaysOnTop(false);
            stage.toFront();
        });
        PauseTransition top = new PauseTransition(Duration.millis(1500));
        top.setOnFinished(e -> stage.setAlwaysOnTop(false));
        top.play();

        // One serial timeline: a single heavy task per second, starting after the intro
        // and the first-screen layout settle. Five overlapping PauseTransitions used to
        // fire inside the first 3 s, stacking disk scans, network requests and a full
        // page rebuild on the FX thread -- that was the startup stutter.
        Timeline idleTasks = new Timeline(
                new KeyFrame(Duration.millis(4200), e -> {
                    Plugins.get().loadAll();
                    window.onPluginsChanged();
                    Plugins.get().fire("app.start", java.util.Map.of("version", Build.VERSION));
                }),
                new KeyFrame(Duration.millis(5200), e -> Data.get().refreshVersions(false, () -> {
                    if (window != null && "launch".equals(window.currentKey) && !window.hasOpenModal()) {
                        window.refreshRight();
                    }
                })),
                new KeyFrame(Duration.millis(6200), e -> Http.warmup(
                        "https://api.modrinth.com/v2/tag/game_version",
                        "https://cdn.modrinth.com/",
                        "https://api.curseforge.com/v1/mods/search",
                        "https://launchercontent.mojang.com/v2/news.json",
                        "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")),
                new KeyFrame(Duration.millis(7200), e -> {
                    // No startup index warm-up: ZhEngine.loadIfNeeded() builds the Chinese
                    // search index on first use, so idle memory stays tiny.
                    Thread javaScan = new Thread(() -> {
                        try {
                            Data.get().scanJavaRuntimes();
                        } catch (Exception ex) {
                            Data.get().log("Java 扫描失败：" + Log.describe(ex));
                        }
                    }, "TCL-Java-Scan");
                    javaScan.setDaemon(true);
                    javaScan.start();
                    int globalRenderer = Data.get().getInt("LaunchAdvanceRenderer", 0);
                    int instanceRenderer = Data.get().getInstanceInt("Renderer", RendererSettings.FOLLOW);
                    int renderer = RendererSettings.effective(globalRenderer, instanceRenderer);
                    if (RendererSettings.applies(renderer)) {
                        final int prefetch = renderer;
                        Thread mesa = new Thread(() -> {
                            try {
                                Mesa.ensure(prefetch);
                            } catch (Exception ignored) {
                            }
                        }, "TCL-Mesa-Prefetch");
                        mesa.setDaemon(true);
                        mesa.start();
                    }
                }),
                new KeyFrame(Duration.millis(8200), e -> Threads.start("TCL-Report-Prune", () -> {
                    try {
                        Log.pruneReports();
                    } catch (Throwable ignored) {
                    }
                })));
        idleTasks.play();
        if (Boolean.getBoolean("tcl.time")) {
            Data.get().log("startup phase: idle timeline armed");
        }

        Updates.checkOnStartup(window);
        startStartupInstance();

        // One idle trim once the startup animation and first-screen caches settle
        PauseTransition memoryTrim = new PauseTransition(Duration.seconds(10));
        memoryTrim.setOnFinished(e -> Memory.trimIdle());
        memoryTrim.play();

        if (Boolean.getBoolean("tcl.time")) {
            PauseTransition frameReport = new PauseTransition(Duration.seconds(12));
            frameReport.setOnFinished(e -> Data.get().log("帧率采样：" + Jank.report()));
            frameReport.play();
        }
    }

    private void applyInitialTheme() {
        // 先定主题色 首帧不出默认蓝
        Theme.prepareStartupAccent(java.nio.file.Paths.get(Data.get().gameDir, "TCL", "Pictures"));
    }

    private void startStartupInstance() {
        String name = null;
        List<String> args = getParameters().getRaw();
        for (int i = 0; i < args.size(); i++) {
            String a = args.get(i);
            if (a.equalsIgnoreCase("--launch-instance") && i + 1 < args.size()) {
                name = args.get(i + 1);
                break;
            }
            if (a.toLowerCase(java.util.Locale.ROOT).startsWith("--launch-instance=")) {
                name = a.substring(a.indexOf('=') + 1);
                break;
            }
        }
        if (name == null || name.trim().isEmpty()) return;
        final String wanted = name.trim();
        PauseTransition wait = new PauseTransition(Duration.millis(1200));
        wait.setOnFinished(e -> {
            Data.Instance target = null;
            for (Data.Instance ins : Data.get().instances) {
                if (ins.name != null && ins.name.equalsIgnoreCase(wanted)) {
                    target = ins;
                    break;
                }
            }
            if (target == null) {
                window.toast(Lang.t("快捷方式启动失败"), Lang.tf("未找到实例「%s」", wanted), 2);
                return;
            }
            final Data.Instance chosen = target;
            // usableJava 等 5s 仅后台
            Threads.start("TCL-QuickLaunch", () -> {
                boolean ok = Data.usableJava(Data.get().javaPath);
                Platform.runLater(() -> {
                    if (!ok) {
                        window.toast(Lang.t("需要先设置 Java"), Lang.t("请在 设置 → Java 中选择运行时后再启动。"), 2);
                        return;
                    }
                    Data data = Data.get();
                    data.selectedInstance = data.instances.indexOf(chosen);
                    data.save();
                    window.openPage("launch", false);
                    PauseTransition delay = new PauseTransition(Duration.millis(900));
                    delay.setOnFinished(x -> {
                        try {
                            window.launchGame();
                        } catch (Exception ex) {
                            Errors.error(Lang.t("快捷方式自动启动失败"), ex);
                        }
                    });
                    delay.play();
                });
            });
        });
        wait.play();
    }

    private void showFatal(Throwable t) {
        Path crash = Boot.writeCrash(t);

        String root = String.valueOf(t);
        StringBuilder detail = new StringBuilder();
        StackTraceElement[] st = t.getStackTrace();
        for (int i = 0; i < Math.min(6, st.length); i++) detail.append("    ").append(st[i]).append('\n');
        Throwable cause = t.getCause();
        if (cause != null) {
            detail.append("  由 ").append(cause).append('\n');
            StackTraceElement[] cs = cause.getStackTrace();
            for (int i = 0; i < Math.min(4, cs.length); i++) detail.append("    ").append(cs[i]).append('\n');
        }

        Stage fail = new Stage(StageStyle.DECORATED);
        fail.setTitle(Lang.t("TCraft Launcher 启动失败"));

        Label title = new Label(Lang.t("启动器没能进入主界面"));
        title.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: #1f2430;");

        Label msg = new Label(root);
        msg.setWrapText(true);
        msg.setStyle("-fx-font-size: 12px; -fx-text-fill: #d24a4a;");

        Label stack = new Label(detail.toString().trim());
        stack.setWrapText(true);
        stack.setStyle("-fx-font-size: 11px; -fx-text-fill: #5b6472; -fx-font-family: Consolas, monospace;");

        Label where = new Label(crash == null ? Lang.t("崩溃日志写入失败")
                : Lang.t("完整堆栈已写入：\n") + crash);
        where.setWrapText(true);
        where.setStyle("-fx-font-size: 11px; -fx-text-fill: #5b6472;");

        Label warn = Ui.label("勿发截图，导出错误报告后发到 TCL 群（1131373915）。", 12, Theme.text);
        warn.setWrapText(true);
        warn.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #ce2111;");

        String report = "TCraft Launcher 启动失败\n" + root + "\n\n" + detail
                + (crash == null ? "" : "\n日志：" + crash);
        Button copy = new Button(Lang.t("导出错误报告"));
        Button openDir = new Button(Lang.t("打开日志文件夹"));
        Button close = new Button(Lang.t("关闭"));
        copy.setOnAction(e -> {
            try {
                String stamp = java.time.LocalDateTime.now()
                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
                java.nio.file.Path dir = crash != null && crash.getParent() != null
                        ? crash.getParent()
                        : java.nio.file.Paths.get(System.getProperty("java.io.tmpdir"));
                java.nio.file.Files.createDirectories(dir);
                Log.pruneReports();
                Log.pruneOldFiles(dir,
                        n -> n.startsWith("TCraft-启动失败-") && n.endsWith(".log"),
                        5, 4L * 1024 * 1024);
                java.nio.file.Path file = dir.resolve("TCraft-启动失败-" + stamp + ".log");
                java.nio.file.Files.writeString(file, "\uFEFF" + Redact.apply(report),
                        java.nio.charset.StandardCharsets.UTF_8);
                Shell.openFolder(dir.toString());
                copy.setText(Lang.t("已导出：") + file.getFileName());
            } catch (Exception ex) {
                copy.setText(Lang.t("导出失败"));
            }
        });
        String crashPath = crash == null || crash.getParent() == null ? null : crash.getParent().toString();
        openDir.setOnAction(e -> {
            if (crashPath != null) {
                try {
                    Shell.openFolder(crashPath);
                } catch (Exception ignored) {
                }
            }
        });
        close.setOnAction(e -> {
            fail.close();
            Platform.exit();
        });
        HBox buttons = new HBox(10, copy, openDir, close);
        buttons.setAlignment(Pos.CENTER_RIGHT);

        VBox box = new VBox(10, title, msg, stack, where, warn, buttons);
        box.setPadding(new javafx.geometry.Insets(18, 20, 16, 20));
        box.setStyle("-fx-background-color: #ffffff;");
        Scene scene = new Scene(box, 560, 420);
        fail.setScene(scene);
        fail.setOnCloseRequest(e -> Platform.exit());
        fail.centerOnScreen();
        fail.show();
        fail.toFront();
    }

    @Override
    public void stop() {
        // 退出前同步保存 防最后一次改动丢失
        try {
            Data.get().flushSave();
            Data.get().shutdown();
        } catch (Throwable ignored) {
        }
        // 退出前回收联机子进程、常驻启动前命令与静态线程池
        EasyTier.stop();
        GameLauncher.reclaimPreCommands();
        PageInstanceSetup.shutdownPools();
        PageAccountManager.shutdownPools();
    }
}
