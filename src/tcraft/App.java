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
    private Splash splash;
    private volatile Throwable initFailure;
    private long tPhase;

    public static void main(String[] args) {
        Boot.main(args); // Run through Boot so JavaFX launch failures can still show a prompt
    }

    // init() runs on the launcher thread before start(); it must not create a Scene or Stage.
    @Override
    public void init() {
        try {
            prepareStartup();
        } catch (Throwable t) {
            initFailure = t;
        }
    }

    private void prepareStartup() {
        Log.startSession();
        tPhase = System.nanoTime();
        // Global errors show an FX dialog; background threads only log.
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) ->
                Errors.uncaught(thread, throwable, false));
        Thread.currentThread().setUncaughtExceptionHandler((thread, throwable) ->
                Errors.uncaught(thread, throwable, true));
        // Load config/data and the language table in parallel with FX toolkit and splash startup.
        Threads.start("TCL-Data-Warm", () -> {
            Lang.t("");
            Data.get();
        });
    }

    private void prepareRuntime() {
        // Font loading runs on the FX thread after toolkit startup.
        Theme.init();
        Theme.applyComponentOpacity();
        applyInitialTheme();
        // Rebuild the proxy-aware client once Data is ready.
        Data.get().applyProxy();
        Data.get().log("数据目录：" + Resources.home());
        InstanceUpgrade.repairLegacy();
        if (Boolean.getBoolean("tcl.time")) {
            Data.get().log("阶段：主题与语言 " + (System.nanoTime() - tPhase) / 1_000_000 + " ms");
        }
        Thread cleanup = new Thread(EasyTier::killLeftovers, "TCL-Cleanup");
        cleanup.setDaemon(true);
        cleanup.start();
    }

    @Override
    public void start(Stage stage) {
        // Startup failures after Application.launch must stay inside JavaFX so the error dialog can show.
        if (initFailure != null) {
            showFatal(initFailure);
            return;
        }
        try {
            splash = new Splash(stage);
        } catch (Throwable t) {
            splash = null;
        }
        if (splash == null) {
            launchAfterSplash();
            return;
        }
        final boolean[] started = {false};
        Runnable go = () -> {
            if (started[0]) return;
            started[0] = true;
            launchAfterSplash();
        };
        // Wait for the splash window to be shown and painted before the build blocks the FX thread.
        javafx.animation.AnimationTimer wait = new javafx.animation.AnimationTimer() {
            private int frames;

            @Override
            public void handle(long now) {
                if (++frames < 2) return;
                stop();
                go.run();
            }
        };
        // Without onShown (headless or failed show) the fallback still starts the window.
        PauseTransition fallback = new PauseTransition(Duration.millis(1500));
        fallback.setOnFinished(e -> go.run());
        stage.setOnShown(e -> {
            wait.start();
        });
        try {
            splash.show();
        } catch (Throwable t) {
            splash = null;
            go.run();
            return;
        }
        fallback.play();
    }

    private void launchAfterSplash() {
        try {
            prepareRuntime();
            startApp();
        } catch (Throwable t) {
            showFatal(t);
        }
    }

    private void startApp() {
        Stage mainStage = new Stage();
        try {
            window = new MainWindow(mainStage);
            if (Boolean.getBoolean("tcl.time")) {
                Data.get().log("阶段：界面构建 " + (System.nanoTime() - tPhase) / 1_000_000 + " ms");
            }
            // Build the hidden window fully before the splash leaves; reveal shows it with the intro.
            window.prepareIntro();
            // Look up leftover MC java processes once; the red close button returns on normal refresh.
            window.recoverRunningGame();
            mainStage.setAlwaysOnTop(false);
            // Sample frames after the intro and degrade only on sustained drops.
            Jank.setEnabled(Data.get().getBool("SystemJankGuard", true));
            // Keep heavy background work off the entrance animation.
            PauseTransition legalPrompt = new PauseTransition(Duration.millis(900));
            legalPrompt.setOnFinished(e -> Legal.ensureAccepted(window));
            legalPrompt.play();
            Plugins.get().attach(window);
            // Startup cleanup waits until the intro has settled; the first frame stays clean.
            final long startupMs = (System.nanoTime() - Boot.STARTED_AT) / 1_000_000L;
            PauseTransition introIdle = new PauseTransition(Duration.millis(500));
            introIdle.setOnFinished(e -> {
                if (!Data.get().getBool("SystemDebugMode", false)) {
                    // Redirect Java stdout/stderr without closing OS fds 1/2 (closing them risks fd reuse).
                    try {
                        java.io.PrintStream quiet = new java.io.PrintStream(java.io.OutputStream.nullOutputStream());
                        System.setOut(quiet);
                        System.setErr(quiet);
                    } catch (Exception ignored) {
                    }
                }
                // One cleanup after redirecting output covers noise logs.
                Resources.cleanupNoiseLogs();
                Data.get().log("启动完成，用时 " + startupMs + " ms");
            });
            Splash current = splash;
            Runnable reveal = () -> {
                if (splash == current) splash = null;
                window.revealMain();
                if (Boolean.getBoolean("tcl.time")) {
                    Data.get().log("阶段：显示 " + (System.nanoTime() - tPhase) / 1_000_000 + " ms");
                }
                try {
                    Files.writeString(Resources.logDir().resolve(".window-ready"), "1");
                } catch (Exception ignored) {
                }
                introIdle.play();
                Updates.checkOnStartup(window);
                startStartupInstance();
            };
            if (current != null) current.fadeOut(reveal);
            else reveal.run();
        } catch (Throwable t) {
            showFatal(t);
            return;
        }
        mainStage.setAlwaysOnTop(false);
        javafx.application.Platform.runLater(() -> {
            mainStage.setAlwaysOnTop(false);
            mainStage.toFront();
        });
        PauseTransition top = new PauseTransition(Duration.millis(1500));
        top.setOnFinished(e -> mainStage.setAlwaysOnTop(false));
        top.play();

        // Run post-startup tasks serially on one timeline so disk and network work do not overlap.
        Timeline idleTasks = new Timeline(
                new KeyFrame(Duration.millis(4200), e -> {
                    Plugins.get().loadAll();
                    window.onPluginsChanged();
                    Plugins.emit(tcraft.api.LauncherEvents.APP_START,
                            "version", Build.VERSION,
                            "standard", tcraft.api.Protocol.VERSION,
                            "platform", tcraft.api.Protocol.PLATFORM_DESKTOP);
                }),
                new KeyFrame(Duration.millis(5200), e -> {
                    final long revBefore = Data.get().versionRevision();
                    Data.get().refreshVersions(false, () -> {
                        // Rebuild launch right pane only if version list actually changed and no modal is open.
                        if (window != null && Data.get().versionRevision() != revBefore
                                && "launch".equals(window.currentKey) && !window.hasOpenModal()) {
                            window.refreshRight();
                        }
                    });
                }),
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
        // Set the accent before the first frame to avoid default blue.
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
            // usableJava waits up to 5s, background only.
            Threads.start("TCL-QuickLaunch", () -> {
                boolean ok = Data.usableJava(Data.get().javaPath);
                Platform.runLater(() -> {
                    if (!ok) {
                        window.toast(Lang.t("需要先设置 Java"), Lang.t("请在 设置 → Java 中选择运行时后再启动。"), 2);
                        return;
                    }
                    Data data = Data.get();
                    data.selectInstance(data.instances.indexOf(chosen));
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
        Splash s = splash;
        splash = null;
        if (s != null) s.abort();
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
        // Save synchronously on exit so the last edit is kept.
        try {
            Data.get().flushSave();
            Data.get().shutdown();
        } catch (Throwable ignored) {
        }
        // On exit, reapnetwork child processes, pre-launch commands and static pools.
        EasyTier.stop();
        GameLauncher.reclaimPreCommands();
        PageInstanceSetup.shutdownPools();
        PageAccountManager.shutdownPools();
    }
}
