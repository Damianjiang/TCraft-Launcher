package tcraft;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.animation.Transition;
import javafx.application.Platform;
import javafx.application.ConditionalFeature;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Popup;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.effect.DropShadow;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.ImagePattern;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.scene.transform.Rotate;
import javafx.stage.Stage;
import tcraft.api.LauncherEvents;
import tcraft.api.Protocol;
import javafx.util.Duration;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

public final class MainWindow {

    private static final double DEFAULT_WINDOW_WIDTH = 850;
    private static final double DEFAULT_WINDOW_HEIGHT = 500;
    private static final double MIN_WINDOW_WIDTH = 760;
    private static final double MIN_WINDOW_HEIGHT = 470;
    private static final double SCREEN_EDGE_MARGIN = 16;

    private final boolean transparentWindow =
            Platform.isSupported(ConditionalFeature.TRANSPARENT_WINDOW);

    public final Stage stage;
    public final Data data = Data.get();
    public final StackPane root;
    public StackPane frame;
    public StackPane titleBar;
    public StackPane body;
    private Region frameShadowPlate;
    private Rectangle frameClip;
    private Rectangle frameOverlayClip;
    public StackPane pageHost;
    public StackPane leftHost;
    public StackPane rightHost;
    public StackPane toastLayer;
    public StackPane launchLayer;
    private StackPane sideLayer;
    private SideProgressPanel sidePanel;
    public ImportPanel importPanel;
    public StackPane modalLayer;
    public StackPane searchLayer;

    private StackPane refreshLoading;
    private Ui.Loading refreshSpinner;
    private PauseTransition refreshLoadingHold;
    private FadeTransition refreshLoadingFade;

    private VBox toastList;
    private javafx.animation.Timeline toastWatchdog;
    private Rectangle bgRect;
    private javafx.scene.media.MediaView vidBack;
    private javafx.scene.media.MediaPlayer vidPlayer;
    private Rectangle cover;
    private Region coverShadow;
    private Pane coverLayer;
    private HBox navBox;
    private HBox titleLeftBox;
    private HBox titleRightBox;
    private HBox badgeBox;
    private final List<NavTab> navTabs = new ArrayList<>();
    private StackPane badgeAvatar;
    private Label badgeName;
    private Node titleLogoNode;
    private StackPane modalHost;
    private boolean modalDismissable = true;
    private Node modalContent;
    private Transition maskFade;
    private Timeline modalExit;
    private Timeline modalEnter;
    private Rotate modalRotate;
    private final List<Timeline> enterAnims = new ArrayList<>();
    private PauseTransition enterSettle;
    private Timeline rightRefreshAnim;
    private int rightRefreshToken;
    // onHide should run once per page
    private Page lastHiddenPage;
    private Runnable modalCloseHook;

    private Page currentPage;
    private Node curLeft, curRight;
    private double pageLeftWidth;
    private double currentLeftWidth;
    private boolean subViewActive;
    public String currentKey = "launch";
    // Returning from sub-pages goes back to the main page that opened them
    private String lastMainKey = "launch";
    public String pendingSetupSection = "launch";
    public ResourceInfo pendingResource = null;
    private int switchToken;
    private boolean closing;
    private PauseTransition backgroundTrimTask;
    private boolean backgroundTrimmed;

    private String lastScreenSignature;
    private double baseOpacity = 1;
    private boolean introPrepared;
    private boolean introRunning;
    private boolean pendingAccentRebuild;
    private int resizeEdge = 0;
    private double pressSceneX, pressSceneY, startW, startH, startX, startY;
    private double dragX, dragY;
    private boolean titleDrag;
    private Image bgPaintImage;
    private int bgPaintSuit = -1;
    private double bgPaintW = -1, bgPaintH = -1;
    private Paint bgPaintCache;
    private GaussianBlur bgBlur;
    private double bgBlurRadius = -1;

    private StackPane extraLayer;
    private VBox extraRight;
    private StackPane btnExtraTask;
    private StackPane btnExtraMusic;
    private Arc musicProgressArc;
    private StackPane btnExtraTop;
    private StackPane btnExtraApril;
    private StackPane btnExtraShutdown;
    private HBox pluginActionBox;
    private VBox pluginFloatBox;
    private Ui.LiquidProgress taskLiquid;
    private volatile Process gameProcess;
    // Game process recovered after launcher restart (handle only, no Process object).
    private volatile ProcessHandle recoveredGame;
    private boolean musicAvailable;
    private ScrollPane currentScroll;
    private ChangeListener<Number> scrollListener;
    // Single-thread scheduler instead of an always-on Timeline so idle frames do not pulse
    private java.util.concurrent.ScheduledExecutorService shellPump;
    private volatile boolean shellPaused;
    private volatile boolean windowFocused = true;
    private volatile boolean fxBusy;
    private volatile long lastBackgroundTrim;
    private PauseTransition focusTrimTask;
    private java.util.concurrent.ScheduledExecutorService wallpaperPump;
    private java.util.concurrent.ScheduledFuture<?> wallpaperTask;

    private boolean suppressPageEnter;

    private Popup langPopup;

    private FadeTransition searchCloseFade;

    private StackPane dropLayer;

    private HBox titleInner;
    private javafx.scene.Node leftGroup;
    private Label titleInnerLabel;

    private int extraShown = -1;
    private int shellTick;
    private boolean revealPending;

    public MainWindow(Stage stage) {
        this.stage = stage;
        long tPhase = System.nanoTime();
        root = new StackPane();
        applyRootFont();
        root.setPadding(new Insets(10));
        root.setAlignment(Pos.CENTER);
        // Dialog content must never push the scene root or resize the window.
        root.setMinSize(0, 0);

        Path pictures = Paths.get(data.gameDir, "TCL", "Pictures");
        Theme.onWallpaperReady = this::onWallpaperReady;
        Threads.start("TCL-Wallpaper-Init", () -> {
            if (Theme.loadCustomWallpaper(pictures)) {
                data.log("已从 " + pictures + " 加载自定义背景");
            } else {
                Theme.resetWallpaper();
            }
        });
        loadThemeFromSettings();
        buildFrame();
        long tFrame = System.nanoTime();
        // MediaPlayer must be created on the FX thread
        Threads.start("TCL-Music-Init", () -> {
            try {
                Music.init(data.gameDir);
            } catch (Throwable ignored) {
            }
            javafx.application.Platform.runLater(() -> {
                musicAvailable = Music.available();
                updateExtras();
                Music.autoStart();
            });
        });
        long tMusic = System.nanoTime();
        double initialW = initialWindowWidth();
        double initialH = initialWindowHeight();
        Scene scene = new Scene(root, initialW, initialH,
                transparentWindow ? Color.TRANSPARENT : Color.web("#1b1f26"));
        if (Theme.css() != null) scene.getStylesheets().add(Theme.css().toExternalForm());
        long tScene = System.nanoTime();
        scene.widthProperty().addListener((o, a, b) -> {
            updatePageWidth();
            if (cover != null) cover.setWidth(currentLeftWidth);
            updateToastWidths();
        });
        Theme.onCssReload(() -> {
            URL u = Theme.css();
            if (u != null) scene.getStylesheets().setAll(u.toExternalForm());
            applyWindowRadius();
            applyBackground();
            refreshTitleBar();
        });
        Theme.onAccentApplied = () -> {
            if (closing || !stage.isShowing()) return;
            // Defer rebuilds while the entry animation runs
            if (introRunning) {
                pendingAccentRebuild = true;
                return;
            }
            rebuildUi();
        };
        stage.initStyle(transparentWindow
                ? javafx.stage.StageStyle.TRANSPARENT
                : javafx.stage.StageStyle.UNDECORATED);
        stage.setScene(scene);
        stage.setTitle("TCraft Launcher");
        Image winIcon = Theme.loadImage("icon-256.png");
        if (winIcon != null && winIcon.isError()) winIcon = null;
        if (winIcon == null) winIcon = Theme.loadImage("Logo.png");
        if (winIcon != null && winIcon.isError()) winIcon = null;
        if (winIcon != null && stage.getIcons().isEmpty()) stage.getIcons().add(winIcon);
        stage.setAlwaysOnTop(false);
        restoreWindowBounds();
        // Re-fit to the real screen after first show so the window never exceeds the usable desktop
        stage.setOnShown(e -> {
            fitWindowToScreen(true);
            Platform.runLater(() -> fitWindowToScreen(true));
            if (revealPending) {
                revealPending = false;
                if (introPrepared) playIntro();
            }
        });
        lastScreenSignature = screenSignature();
        installToastHoverGuard(scene);
        installResize(scene);
        installWindowDrag(scene);
        installDropTarget(scene);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.isShortcutDown() && e.getCode() == KeyCode.K) {
                showGlobalSearch();
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                if (searchLayer != null && searchLayer.isVisible()) closeSearch();
                else if (modalSubCard != null) {
                    if (modalSubDismissable) closeSubModal();
                } else if (modalLayer != null && modalLayer.isVisible() && modalDismissable) closeModal();
            } else if (e.getCode() == KeyCode.ENTER
                    && !(e.getTarget() instanceof javafx.scene.control.TextInputControl)) {
                if (handleLaunchEnter()) e.consume();
            }
        });
        stage.setOnCloseRequest(e -> {
            e.consume();
            requestClose();
        });
        openPage("launch", false);
        long tPage = System.nanoTime();
        startShellTimer();
        bindVideoWindowState();
        installBackgroundTrim();
        Platform.runLater(() -> refreshVideoBackground(false));
        if (Boolean.getBoolean("tcl.time")) {
            data.log("阶段明细：frame " + (tFrame - tPhase) / 1_000_000
                    + " ms，music " + (tMusic - tFrame) / 1_000_000
                    + " ms，scene " + (tScene - tMusic) / 1_000_000
                    + " ms，page " + (tPage - tScene) / 1_000_000
                    + " ms，tail " + (System.nanoTime() - tPage) / 1_000_000 + " ms");
        }

        // Increment SystemCount per launch; every 99 unlocks a hidden theme
        int launches = data.getInt("SystemCount", 0) + 1;
        data.set("SystemCount", launches);
        java.util.List<String> unlockedNow = Theme.applyLaunchUnlocks(launches);
        if (!unlockedNow.isEmpty()) {
            // Toast looks up the whole string; translate concatenated parts first
            String names = String.join(Lang.t("、"), unlockedNow.stream().map(Lang::t).toList());
            data.log("隐藏主题已解锁：" + names + "（累计启动 " + launches + " 次）");
            Platform.runLater(() -> toast("隐藏主题已解锁", names + Lang.t(" —— 可在 设置 → 个性化 中选用。"), 1));
        }
        // Attach the error dialog once the main window is ready
        Errors.attach(this);
    }

    private static double initialWindowWidth() {
        javafx.geometry.Rectangle2D vb = javafx.stage.Screen.getPrimary().getVisualBounds();
        return Math.min(DEFAULT_WINDOW_WIDTH, Math.max(320, vb.getWidth() - SCREEN_EDGE_MARGIN));
    }

    private static double initialWindowHeight() {
        javafx.geometry.Rectangle2D vb = javafx.stage.Screen.getPrimary().getVisualBounds();
        return Math.min(DEFAULT_WINDOW_HEIGHT, Math.max(240, vb.getHeight() - SCREEN_EDGE_MARGIN));
    }

    // Returns width, height, x, y, minWidth, minHeight clamped to the saved screen.
    private static double[] windowBounds(Data data) {
        double px = Double.NaN, py = Double.NaN;
        if (data.getBool("UiRememberWindowPos", false)) {
            px = parseDouble(data.get("Window.X", ""), Double.NaN);
            py = parseDouble(data.get("Window.Y", ""), Double.NaN);
        }
        javafx.geometry.Rectangle2D vb = Double.isNaN(px) || Double.isNaN(py)
                ? javafx.stage.Screen.getPrimary().getVisualBounds()
                : screenFor(px, py);
        double maxW = Math.max(320, vb.getWidth() - SCREEN_EDGE_MARGIN);
        double maxH = Math.max(240, vb.getHeight() - SCREEN_EDGE_MARGIN);
        double minW = Math.min(MIN_WINDOW_WIDTH, maxW);
        double minH = Math.min(MIN_WINDOW_HEIGHT, maxH);
        double defW = Math.min(DEFAULT_WINDOW_WIDTH, maxW);
        double defH = Math.min(DEFAULT_WINDOW_HEIGHT, maxH);
        double w = parseDouble(data.get("Window.Width", ""), defW);
        double h = parseDouble(data.get("Window.Height", ""), defH);
        w = Math.min(Math.max(minW, w), maxW);
        h = Math.min(Math.max(minH, h), maxH);
        double x, y;
        if (!Double.isNaN(px) && !Double.isNaN(py)) {
            x = clamp(px, vb.getMinX(), Math.max(vb.getMinX(), vb.getMaxX() - w));
            y = clamp(py, vb.getMinY(), Math.max(vb.getMinY(), vb.getMaxY() - h));
        } else {
            x = vb.getMinX() + Math.max(0, (vb.getWidth() - w) / 2);
            y = vb.getMinY() + Math.max(0, (vb.getHeight() - h) / 2);
        }
        return new double[]{w, h, x, y, minW, minH};
    }

    private void restoreWindowBounds() {
        double[] b = windowBounds(data);
        double w = b[0], h = b[1];
        stage.setMinWidth(b[4]);
        stage.setMinHeight(b[5]);
        root.setPrefSize(w, h);
        stage.setWidth(w);
        stage.setHeight(h);
        stage.setX(b[2]);
        stage.setY(b[3]);
    }

    private void fitWindowToScreen(boolean forceVisible) {
        if (!stage.isShowing() || stage.isIconified() || stage.isMaximized() || stage.isFullScreen()) return;
        double x = stage.getX(), y = stage.getY(), w = stage.getWidth(), h = stage.getHeight();
        if (w <= 0 || h <= 0) return;
        javafx.geometry.Rectangle2D vb = screenForWindow(x, y, w, h);
        double maxW = Math.max(320, vb.getWidth() - SCREEN_EDGE_MARGIN);
        double maxH = Math.max(240, vb.getHeight() - SCREEN_EDGE_MARGIN);
        double minW = Math.min(MIN_WINDOW_WIDTH, maxW);
        double minH = Math.min(MIN_WINDOW_HEIGHT, maxH);
        if (Math.abs(stage.getMinWidth() - minW) > 1) stage.setMinWidth(minW);
        if (Math.abs(stage.getMinHeight() - minH) > 1) stage.setMinHeight(minH);
        double nw = Math.min(Math.max(w, minW), maxW);
        double nh = Math.min(Math.max(h, minH), maxH);
        boolean resized = Math.abs(nw - w) > 1 || Math.abs(nh - h) > 1;
        if (Math.abs(nw - w) > 1) {
            root.setPrefWidth(nw);
            stage.setWidth(nw);
        }
        if (Math.abs(nh - h) > 1) {
            root.setPrefHeight(nh);
            stage.setHeight(nh);
        }
        double nx = clamp(x, vb.getMinX(), Math.max(vb.getMinX(), vb.getMaxX() - nw));
        double ny = clamp(y, vb.getMinY(), Math.max(vb.getMinY(), vb.getMaxY() - nh));
        boolean moved = Math.abs(nx - x) > 1 || Math.abs(ny - y) > 1;
        if (!forceVisible && !resized && !moved) return;
        if (Math.abs(nx - x) > 1) stage.setX(nx);
        if (Math.abs(ny - y) > 1) stage.setY(ny);
    }

    private static String screenSignature() {
        List<String> parts = new ArrayList<>();
        for (javafx.stage.Screen s : javafx.stage.Screen.getScreens()) {
            javafx.geometry.Rectangle2D b = s.getVisualBounds();
            parts.add((int) b.getMinX() + "," + (int) b.getMinY() + ","
                    + (int) b.getWidth() + "," + (int) b.getHeight());
        }
        java.util.Collections.sort(parts);
        return String.join("|", parts);
    }

    private static javafx.geometry.Rectangle2D screenForWindow(double x, double y, double w, double h) {
        List<javafx.stage.Screen> screens =
                javafx.stage.Screen.getScreensForRectangle(x, y, w, h);
        if (screens.isEmpty()) return javafx.stage.Screen.getPrimary().getVisualBounds();
        javafx.stage.Screen best = screens.get(0);
        double bestArea = -1;
        for (javafx.stage.Screen s : screens) {
            javafx.geometry.Rectangle2D b = s.getVisualBounds();
            double ow = Math.max(0, Math.min(x + w, b.getMaxX()) - Math.max(x, b.getMinX()));
            double oh = Math.max(0, Math.min(y + h, b.getMaxY()) - Math.max(y, b.getMinY()));
            if (ow * oh > bestArea) {
                bestArea = ow * oh;
                best = s;
            }
        }
        return best.getVisualBounds();
    }

    private static double clamp(double v, double min, double max) {
        return v < min ? min : Math.min(v, max);
    }

    private static double parseDouble(String s, double def) {
        try {
            return Double.parseDouble(s);
        } catch (Exception e) {
            return def;
        }
    }

    private void saveWindowBounds() {
        if (stage.isIconified() || stage.isMaximized()) return;
        javafx.geometry.Rectangle2D vb = screenFor(stage.getX() + stage.getWidth() / 2, stage.getY() + 24);
        data.set("Window.Width", Math.min(stage.getWidth(), vb.getWidth() - 8));
        data.set("Window.Height", Math.min(stage.getHeight(), vb.getHeight() - 8));
        if (data.getBool("UiRememberWindowPos", false)) {
            data.set("Window.X", stage.getX());
            data.set("Window.Y", stage.getY());
        }
    }

    private void startShellTimer() {
        shellPump = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "TCL-ShellTick");
            t.setDaemon(true);
            return t;
        });
        shellPump.execute(() -> {
            while (!shellPump.isShutdown()) {
                long period = !windowFocused || shellPaused ? 1500 : (shellBusy() ? 300 : 1000);
                try {
                    Thread.sleep(period);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                if (closing || shellPaused) {
                    if (!closing && System.currentTimeMillis() - lastBackgroundTrim >= 60_000) {
                        lastBackgroundTrim = System.currentTimeMillis();
                        Memory.trimIdle(true);
                    }
                    continue;
                }
                if (!windowFocused) continue;
                try {
                    javafx.application.Platform.runLater(() -> {
                        if (closing || !windowFocused) return;
                        try {
                            updateExtras();
                        } catch (Throwable ignored) {
                        }
                    });
                } catch (Throwable ignored) {
                    // FX toolkit already exited
                }
            }
        });
        stage.iconifiedProperty().addListener((o, a, b) -> syncShellTimer());
        stage.showingProperty().addListener((o, a, b) -> syncShellTimer());
        stage.focusedProperty().addListener((o, a, focused) -> {
            windowFocused = focused;
            if (focused) {
                if (focusTrimTask != null) {
                    focusTrimTask.stop();
                    focusTrimTask = null;
                }
                updateExtras();
            } else {
                scheduleFocusTrim();
            }
        });
    }

    private void syncShellTimer() {
        shellPaused = stage.isIconified() || !stage.isShowing();
    }

    private boolean shellBusy() {
        if (launching || fxBusy || gameAlive()) return true;
        return musicAvailable && !Music.isPaused();
    }

    // Trim once after focus has been lost for a while
    private void scheduleFocusTrim() {
        if (closing || focusTrimTask != null) return;
        focusTrimTask = new PauseTransition(Duration.seconds(15));
        focusTrimTask.setOnFinished(e -> {
            focusTrimTask = null;
            if (closing || stage.isFocused() || stage.isIconified() || !stage.isShowing()) return;
            RemoteImages.trimMemory();
            Memory.trimIdle(true);
        });
        focusTrimTask.play();
    }

    private void installBackgroundTrim() {
        stage.iconifiedProperty().addListener((o, a, iconified) -> {
            if (iconified) scheduleBackgroundTrim();
            else restoreBackgroundPage();
        });
        stage.showingProperty().addListener((o, a, showing) -> {
            if (showing) restoreBackgroundPage();
            else scheduleBackgroundTrim();
        });
    }

    private void scheduleBackgroundTrim() {
        if (closing || (stage.isShowing() && !stage.isIconified())) return;
        if (backgroundTrimTask != null) return;
        backgroundTrimTask = new PauseTransition(Duration.millis(700));
        backgroundTrimTask.setOnFinished(e -> {
            backgroundTrimTask = null;
            trimBackgroundMemory();
        });
        backgroundTrimTask.playFromStart();
    }

    private void restoreBackgroundPage() {
        if (backgroundTrimTask != null) {
            backgroundTrimTask.stop();
            backgroundTrimTask = null;
        }
        if (!backgroundTrimmed) return;
        backgroundTrimmed = false;
        if (currentPage == null && pageHost != null && !closing) {
            openPage(currentKey == null ? "launch" : currentKey, false);
            applyBackground();
        }
    }

    // Minimized or hidden with the game, page trees and image caches are released and rebuilt on restore
    private void trimBackgroundMemory() {
        if (closing || (stage.isShowing() && !stage.isIconified())) return;
        boolean blocked = hasOpenModal()
                || (searchLayer != null && searchLayer.isVisible())
                || (launchLayer != null && launchLayer.isVisible());
        if (!blocked && leftHost != null && rightHost != null && currentPage != null) {
            clearRefreshLoading();
            cancelRightRefresh();
            try {
                hidePage(currentPage);
            } catch (Exception ignored) {
            }
            leftHost.getChildren().clear();
            rightHost.getChildren().clear();
            currentPage = null;
            curLeft = null;
            curRight = null;
            lastHiddenPage = null;
            backgroundTrimmed = true;
            if (bgRect != null) {
                bgRect.setFill(null);
                bgRect.setVisible(false);
            }
            bgPaintImage = null;
            bgPaintCache = null;
        }
        Theme.trimImageCache();
        RemoteImages.trimMemory();
        ModIcons.clearCache();
        PackIcons.clearCache();
        CurseForge.clearCache();
        Modrinth.clearCache();
        Memory.trimIdle(true);
    }

    private void updateExtras() {
        fxBusy = Tasks.INSTANCE.hasActive() || (toastList != null && !toastList.getChildren().isEmpty());
        // Display topology rarely changes, so probe it roughly every 10 s
        if (shellTick++ % 10 == 0) {
            String sig = screenSignature();
            boolean screenChanged = !sig.equals(lastScreenSignature);
            lastScreenSignature = sig;
            fitWindowToScreen(screenChanged);
        }
        if (extraLayer == null) return;
        boolean taskVisible = Tasks.INSTANCE.hasActive() && !"tasks".equals(currentKey);
        if (btnExtraTask != null) {
            setExtraVisible(btnExtraTask, taskVisible);
        }
        if (taskVisible) {
            double p = Tasks.INSTANCE.overall();
            if (taskLiquid != null) taskLiquid.setProgress(p);
        } else if (taskLiquid != null) {
            taskLiquid.pause();
        }
        if (btnExtraMusic != null) setExtraVisible(btnExtraMusic, musicAvailable);
        if (musicProgressArc != null && musicAvailable) {
            double p = Music.progress();
            musicProgressArc.setLength(p < 0 ? 0 : -360 * Math.max(0.02, Math.min(1, p)));
        }
        if (btnExtraShutdown != null) setExtraVisible(btnExtraShutdown, gameAlive());
        // Clear the handle once the recovered process exits; a 10s isAlive poll needs no waiter thread.
        if (shellTick % 10 == 0 && recoveredGame != null && !recoveredGame.isAlive()) {
            recoveredGame = null;
            GameProcessTracker.forget(Isolation.run(data.instance()));
        }
        if (btnExtraTop != null) {
            boolean top = currentScroll != null && currentScroll.getVvalue() > 0.03;
            setExtraVisible(btnExtraTop, top);
        }
        if (btnExtraApril != null) {
            boolean april = PageLaunch.isAprilEnabled() && "launch".equals(currentKey);
            setExtraVisible(btnExtraApril, april);
        }
        int shown = 0;
        for (Node n : extraRight.getChildren()) if (n.isVisible()) shown++;
        // Only adjust margins when the visible count changes
        if (shown != extraShown) {
            extraShown = shown;
            StackPane.setMargin(toastList, new Insets(0, 20, shown > 0 ? 72 : 20, 0));
        }
    }

    public void refreshExtraButtons() {
        musicAvailable = Music.available();
        updateExtras();
    }

    private void setExtraVisible(Node node, boolean visible) {
        if (node.isVisible() == visible) return;
        if (visible) {
            Object pending = node.getProperties().remove("tclExtraHide");
            if (pending instanceof ScaleTransition hide) hide.stop();
            node.setVisible(true);
            node.setManaged(true);
            ScaleTransition st = new ScaleTransition(Duration.millis(Math.max(1, Ui.aniMs(500))), node);
            st.setFromX(node.getScaleX());
            st.setFromY(node.getScaleY());
            st.setToX(1);
            st.setToY(1);
            st.setDelay(Duration.millis(Ui.aniMs(60)));
            st.setInterpolator(Ui.FLOAT_BTN_SHOW_CURVE);
            st.play();
        } else {
            ScaleTransition st = new ScaleTransition(Duration.millis(Math.max(1, Ui.aniMs(100))), node);
            st.setToX(0);
            st.setToY(0);
            st.setInterpolator(Ui.EASE_IN_FLUENT_WEAK);
            node.getProperties().put("tclExtraHide", st);
            st.setOnFinished(e -> {
                // Hide only if this request is still current; newer show requests win
                if (node.getProperties().remove("tclExtraHide", st)) {
                    node.setVisible(false);
                    node.setManaged(false);
                }
            });
            st.play();
        }
    }

    private StackPane extraButton(String icon, String tooltip, Runnable action) {
        StackPane button = new StackPane(Theme.icon(icon, 16, Theme.accentPale3));
        button.setPrefSize(40, 40);
        button.setMinSize(40, 40);
        button.setMaxSize(40, 40);
        button.setBackground(Ui.fill(Theme.accent, 20));
        button.setEffect(Theme.shadow(10, 0, 0.2, Color.BLACK));
        button.setCursor(Cursor.HAND);
        button.setVisible(false);
        button.setManaged(false);
        button.setScaleX(0);
        button.setScaleY(0);
        Ui.tooltip(button, tooltip);
        button.setOnMouseEntered(e -> Ui.animateBg(button, Theme.accent, Theme.accentLight, 100));
        button.setOnMouseExited(e -> Ui.animateBg(button, Theme.accentLight, Theme.accent, 200));
        button.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> {
            double s0 = button.getScaleX();
            javafx.animation.Transition press = new javafx.animation.Transition() {
                { setCycleDuration(javafx.util.Duration.millis(Math.max(1, Ui.aniMs(800)))); }
                @Override protected void interpolate(double f) {
                    double sc = s0 + (0.85 - s0) * Ui.easeOutP(4, f)
                            - 0.05 * Ui.easeOutP(3, Math.min(1, f * 800 / 60));
                    button.setScaleX(sc);
                    button.setScaleY(sc);
                }
            };
            Ui.startExclusive(button, "extraBtnScale", press);
        });
        button.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> {
            javafx.animation.Timeline tl = new javafx.animation.Timeline(new javafx.animation.KeyFrame(
                    javafx.util.Duration.millis(Math.max(1, Ui.aniMs(300))),
                    new javafx.animation.KeyValue(button.scaleXProperty(), 1, Ui.EASE_OUT_BACK_MIDDLE),
                    new javafx.animation.KeyValue(button.scaleYProperty(), 1, Ui.EASE_OUT_BACK_MIDDLE)));
            Ui.startExclusive(button, "extraBtnScale", tl);
        });
        button.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> {
            javafx.animation.Timeline tl = new javafx.animation.Timeline(new javafx.animation.KeyFrame(
                    javafx.util.Duration.millis(Math.max(1, Ui.aniMs(500))),
                    new javafx.animation.KeyValue(button.scaleXProperty(), 1, Ui.EASE_OUT_FLUENT),
                    new javafx.animation.KeyValue(button.scaleYProperty(), 1, Ui.EASE_OUT_FLUENT)));
            Ui.startExclusive(button, "extraBtnScale", tl);
        });
        if (action != null) button.setOnMouseClicked(e -> action.run());
        return button;
    }

    public void startWallpaperRotation() {
        if (wallpaperTask != null) {
            wallpaperTask.cancel(false);
            wallpaperTask = null;
        }
        // 0 off, 1/5/15/30/60 minutes
        int stored = data.getInt("UiBackgroundRotate", 0);
        int[] legacy = {0, 1, 5, 15, 30, 60};
        int minutes = (stored == 0 || stored == 1 || stored == 5 || stored == 15
                || stored == 30 || stored == 60) ? stored : (stored >= 1 && stored <= 5 ? legacy[stored] : 0);
        if (minutes <= 0 || data.getInt("UiBackgroundType", 0) == 1) return;
        Path pictures = Paths.get(data.gameDir, "TCL", "Pictures");
        Threads.start("TCL-Wallpaper-Rotate", () -> {
            long count;
            try (var s = Files.list(pictures)) {
                count = s.filter(Files::isRegularFile).count();
            } catch (Exception e) {
                return;
            }
            if (count < 2) return;
            javafx.application.Platform.runLater(() -> {
                if (closing) return;
                if (wallpaperTask != null) wallpaperTask.cancel(false);
                if (wallpaperPump == null) {
                    wallpaperPump = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
                        Thread t = new Thread(r, "TCL-Wallpaper");
                        t.setDaemon(true);
                        return t;
                    });
                }
                // A scheduler wakeup does not keep the JavaFX pulse timer running like an endless Timeline
                wallpaperTask = wallpaperPump.scheduleWithFixedDelay(() -> {
                    if (closing) return;
                    javafx.application.Platform.runLater(() -> {
                        if (closing) return;
                        if (!Theme.loadCustomWallpaper(pictures)) return;
                        if (data.getBool("UiAutoThemeFromBackground", true) && data.getInt("UiThemePreset", -1) < 0) {
                            Theme.applyWallpaperTheme();
                        }
                        applyBackground();
                    });
                }, minutes, minutes, java.util.concurrent.TimeUnit.MINUTES);
            });
        });
    }

    // swap to the given wallpaper without a restart
    public void applyWallpaperFile(Path file) {
        if (file == null || !Files.isRegularFile(file)) {
            refreshWallpaper(false);
            return;
        }
        stopVideo();
        if (data.getInt("UiBackgroundType", 0) == 1) data.set("UiBackgroundType", 0);
        Theme.setPendingWallpaper(file);
        Path pictures = Paths.get(data.gameDir, "TCL", "Pictures");
        if (!Theme.loadCustomWallpaper(pictures)) {
            refreshWallpaper(true);
            return;
        }
        // decode finishes on a later pulse, onWallpaperReady repaints
        applyBackground();
        startWallpaperRotation();
    }

    public void refreshWallpaper(boolean reset) {
        if (reset) Theme.resetWallpaper();
        else {
            Path pictures = Paths.get(data.gameDir, "TCL", "Pictures");
            if (!Theme.loadCustomWallpaper(pictures)) {
                Theme.resetWallpaper();
                toast("背景图片", "背景文件夹为空，已使用内置壁纸。", 2);
            }
        }
        if (data.getBool("UiAutoThemeFromBackground", true) && data.getInt("UiThemePreset", -1) < 0) {
            Theme.applyWallpaperTheme();
        }
        rebuildUi();
    }

    private static final String[] VIDEO_EXTS = {"mp4", "m4v", "mov"};

    private final List<Path> vidPlaylist = new ArrayList<>();
    private int vidIndex;
    private int vidErrors;
    private javafx.scene.media.Media vidPreload;
    private Path vidPreloadPath;

    public Path videoFolder() {
        return Paths.get(data.gameDir, "TCL", "Videos");
    }

    private boolean videoMode() {
        return data.getInt("UiBackgroundType", 0) == 1;
    }

    public List<Path> scanVideos() {
        return scanVideosIn(videoFolder());
    }

    public static List<Path> scanVideosIn(Path dir) {
        List<Path> files = new ArrayList<>();
        try {
            Files.createDirectories(dir);
            try (var stream = Files.list(dir)) {
                stream.filter(Files::isRegularFile).limit(100).forEach(p -> {
                    String n = p.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
                    for (String ext : VIDEO_EXTS) {
                        if (n.endsWith("." + ext)) {
                            files.add(p);
                            break;
                        }
                    }
                });
            }
        } catch (Exception e) {
            Data.get().log("扫描背景视频文件夹失败：" + Log.describe(e));
        }
        files.sort(java.util.Comparator.comparing(p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT)));
        return files;
    }

    void refreshVideoBackground(boolean showHint) {
        if (!videoMode()) {
            stopVideo();
            if (showHint) toast("背景视频", "当前背景类型为图片，视频已停用。", 2);
            return;
        }
        List<Path> files = scanVideos();
        if (files.isEmpty()) {
            // Video failures fall back to the wallpaper
            stopVideo();
            applyBackground();
            if (showHint) toast("背景视频", Lang.t("TCL/Videos 里没有可用视频，请放入 mp4/m4v/mov。"), 2);
            return;
        }
        stopVideo();
        if (data.getBool("UiVideoRandom", true)) {
            java.util.Collections.shuffle(files, java.util.concurrent.ThreadLocalRandom.current());
        }
        vidPlaylist.clear();
        vidPlaylist.addAll(files);
        vidIndex = 0;
        vidErrors = 0;
        playVideo();
        if (showHint) toast("背景视频已刷新", vidPlaylist.get(0).getFileName().toString(), 1);
    }

    public void updateVideoAudio() {
        if (vidPlayer == null) return;
        vidPlayer.setMute(data.getBool("UiVideoMute", true));
        vidPlayer.setVolume(data.getInt("UiVideoVolume", 500) / 1000.0);
    }

    // Release the player and decoder resources
    void stopVideo() {
        detachVideoView();
        if (vidBack != null) {
            vidBack.setMediaPlayer(null);
            vidBack = null;
        }
        javafx.scene.media.MediaPlayer player = vidPlayer;
        vidPlayer = null;
        if (player != null) {
            try {
                player.stop();
            } catch (Exception ignored) {
            }
            try {
                player.dispose();
            } catch (Exception ignored) {
            }
        }
        releasePreload();
        vidErrors = 0;
        setVideoModeEffects(false);
    }

    // Detach only the view; the player keeps running
    private void detachVideoView() {
        if (vidBack == null) return;
        vidBack.fitWidthProperty().unbind();
        vidBack.fitHeightProperty().unbind();
        if (vidBack.getParent() instanceof Pane parent) parent.getChildren().remove(vidBack);
    }

    private void attachVideoView() {
        if (body == null || vidPlayer == null) return;
        if (vidBack == null) {
            vidBack = new javafx.scene.media.MediaView();
            vidBack.setPreserveRatio(false);
            vidBack.setMouseTransparent(true);
            vidBack.setSmooth(true);
        }
        vidBack.setMediaPlayer(vidPlayer);
        vidBack.setOpacity(data.getInt("UiBackgroundOpacity", 1000) / 1000.0);
        vidBack.fitWidthProperty().unbind();
        vidBack.fitHeightProperty().unbind();
        vidBack.fitWidthProperty().bind(body.widthProperty());
        vidBack.fitHeightProperty().bind(body.heightProperty());
        if (vidBack.getParent() != body) {
            if (vidBack.getParent() instanceof Pane parent) parent.getChildren().remove(vidBack);
            int idx = body.getChildren().indexOf(bgRect);
            body.getChildren().add(idx < 0 ? 0 : idx + 1, vidBack);
        }
        setVideoModeEffects(true);
        Platform.runLater(() -> applyVideoViewport(vidBack));
    }

    // Disable projection while playing
    private void setVideoModeEffects(boolean video) {
        if (frameShadowPlate == null) return;
        frameShadowPlate.setEffect(video ? null : Theme.shadow(22, 6, 0.35, Color.web("#2a3240")));
    }

    private void playVideo() {
        if (vidPlaylist.isEmpty()) return;
        Path file = vidPlaylist.get(Math.floorMod(vidIndex, vidPlaylist.size()));
        String name = file.getFileName().toString();
        javafx.scene.media.MediaPlayer player;
        try {
            player = new javafx.scene.media.MediaPlayer(takePreload(file));
        } catch (Exception e) {
            data.log("背景视频无法播放：" + name + " " + Log.describe(e));
            skipBrokenVideo();
            return;
        }
        player.setMute(data.getBool("UiVideoMute", true));
        player.setVolume(data.getInt("UiVideoVolume", 500) / 1000.0);
        if (vidPlaylist.size() == 1) {
            player.setCycleCount(javafx.scene.media.MediaPlayer.INDEFINITE);
        } else {
            player.setCycleCount(1);
            player.setOnEndOfMedia(() -> Platform.runLater(() -> {
                vidIndex = (vidIndex + 1) % vidPlaylist.size();
                playVideo();
            }));
        }
        player.setOnError(() -> Platform.runLater(() -> {
            data.log("背景视频播放失败：" + name);
            skipBrokenVideo();
        }));
        player.setOnReady(() -> {
            applyVideoViewport(vidBack);
            preloadNext();
        });
        javafx.scene.media.MediaPlayer old = vidPlayer;
        vidPlayer = player;
        if (old != null) {
            try {
                old.stop();
            } catch (Exception ignored) {
            }
            try {
                old.dispose();
            } catch (Exception ignored) {
            }
        }
        attachVideoView();
        boolean background = stage.isShowing() && !stage.isFocused()
                && data.getBool("UiVideoPauseOnBlur", true);
        if (background) player.pause();
        else player.play();
    }

    private void skipBrokenVideo() {
        vidErrors++;
        if (vidErrors >= Math.max(1, vidPlaylist.size())) {
            data.log("所有背景视频都无法播放，已切回图片背景");
            data.set("UiBackgroundType", 0);
            stopVideo();
            applyBackground();
            toast("背景视频无法播放", Lang.t("已切回图片背景，请检查格式（mp4 / m4v / mov）"), 3);
            return;
        }
        vidIndex = (vidIndex + 1) % Math.max(1, vidPlaylist.size());
        playVideo();
    }

    private void preloadNext() {
        if (vidPlaylist.size() < 2) return;
        Path next = vidPlaylist.get(Math.floorMod(vidIndex + 1, vidPlaylist.size()));
        if (next.equals(vidPreloadPath)) return;
        releasePreload();
        try {
            vidPreload = new javafx.scene.media.Media(next.toUri().toString());
            vidPreloadPath = next;
        } catch (Exception ignored) {
        }
    }

    private javafx.scene.media.Media takePreload(Path file) {
        if (vidPreload != null && file.equals(vidPreloadPath)) {
            javafx.scene.media.Media media = vidPreload;
            vidPreload = null;
            vidPreloadPath = null;
            return media;
        }
        releasePreload();
        return new javafx.scene.media.Media(file.toUri().toString());
    }

    private void releasePreload() {
        vidPreload = null;
        vidPreloadPath = null;
    }

    private void applyVideoViewport(javafx.scene.media.MediaView view) {
        if (view == null || view.getMediaPlayer() == null || body == null) return;
        javafx.scene.media.Media media = view.getMediaPlayer().getMedia();
        if (media == null) return;
        double mw = media.getWidth(), mh = media.getHeight();
        double vw = body.getWidth(), vh = body.getHeight();
        if (mw <= 0 || mh <= 0 || vw <= 0 || vh <= 0) return;
        double scale = Math.max(vw / mw, vh / mh);
        double cw = Math.min(mw, vw / scale);
        double ch = Math.min(mh, vh / scale);
        javafx.geometry.Rectangle2D cur = view.getViewport();
        if (cur != null && Math.abs(cur.getWidth() - cw) < 1 && Math.abs(cur.getHeight() - ch) < 1) return;
        view.setViewport(new javafx.geometry.Rectangle2D((mw - cw) / 2, (mh - ch) / 2, cw, ch));
    }

    private void bindVideoWindowState() {
        stage.iconifiedProperty().addListener((o, a, iconified) -> {
            if (vidPlayer == null) return;
            try {
                if (iconified) vidPlayer.pause();
                else vidPlayer.play();
            } catch (Exception ignored) {
                // The media engine may already be gone during shutdown
            }
        });
        stage.showingProperty().addListener((o, a, showing) -> {
            if (vidPlayer == null) return;
            try {
                if (showing) vidPlayer.play();
                else vidPlayer.pause();
            } catch (Exception ignored) {
            }
        });
        stage.focusedProperty().addListener((o, a, focused) -> {
            if (vidPlayer == null) return;
            try {
                if (focused) {
                    if (stage.isShowing() && !stage.isIconified()) vidPlayer.play();
                } else if (data.getBool("UiVideoPauseOnBlur", true)) {
                    vidPlayer.pause();
                }
            } catch (Exception ignored) {
            }
        });
    }

    private boolean stageWasHidden;
    private volatile boolean gameStopRequested;
    private volatile long gameLaunchStartedAt;
    private volatile Data.Instance gameSessionInstance;

    // All launch failures and abnormal exits show the full native log in a crash dialog.
    // Rule matching used to return silently, so JVM fast-exit and early waitForWindow failures
    // skipped the dialog entirely.
    private void reportGameCrash(Data.Instance ins, String stage, int exitCode) {
        Thread t = new Thread(() -> {
            // The log reader is async; give stdout/stderr a moment to drain after exit.
            Threads.sleep(250);
            java.util.List<String> captured = launchNativeLines.snapshot(500);
            String headline = Lang.t("游戏启动失败") + Lang.t("：") + stage
                    + (exitCode >= 0 ? "（" + Lang.t("退出码 ") + exitCode + "）" : "");
            StringBuilder sb = new StringBuilder();
            java.nio.file.Path run = GameLauncher.runDirOf(ins);
            // Crash analysis setting gates the conclusion block only; the native log dialog always shows.
            CrashAnalyzer.Result analysis = null;
            if (data.crashAnalysisEnabled()) {
                analysis = CrashAnalyzer.analyzeInstance(run, 600);
                sb.append("===== ").append(Lang.t("崩溃分析")).append(" =====\n")
                        .append(CrashAnalyzer.describe(analysis)).append('\n');
            }
            CrashAnalyzer.Hit top = analysis == null || analysis.hits().isEmpty() ? null : analysis.hits().get(0);
            String crashReason = top == null ? stage : Lang.t(top.cause());
            String crashAdvice = top == null ? "" : Lang.t(top.advice());
            String crashEvidence = top == null ? "" : top.evidence();
            java.nio.file.Path crashFile = CrashAnalyzer.newestCrashReport(run);
            String nativeText = CrashAnalyzer.nativeReport(run);
            if (!nativeText.isEmpty()) {
                sb.append("===== ").append(Lang.t("游戏原生崩溃日志")).append(" =====\n").append(nativeText);
            }
            if (!captured.isEmpty()) {
                // Raw captured stdout/stderr lines, no timestamps or rewriting.
                sb.append("===== 游戏进程原始输出（启动器捕获）=====\n");
                for (String line : captured) sb.append(line).append('\n');
            }
            if (sb.length() == 0) {
                sb.append(Lang.t("没有匹配到已知的崩溃特征。"))
                        .append('\n').append(Lang.t("这份日志里也没有错误级别的行。"));
            }
            String logTail = String.join("\n", captured);
            if (logTail.length() > 12000) logTail = logTail.substring(logTail.length() - 12000);
            Plugins.emit(LauncherEvents.GAME_CRASH,
                    "instance", ins == null || ins.name == null ? "" : ins.name,
                    "version", ins == null || ins.version == null ? "" : ins.version,
                    "stage", stage == null ? "" : stage,
                    "exitCode", exitCode,
                    "reason", crashReason,
                    "advice", crashAdvice,
                    "evidence", crashEvidence,
                    "crashReport", crashFile == null ? "" : crashFile.toString(),
                    "log", logTail,
                    "message", headline);
            Errors.crash(headline, sb.toString());
        }, "TCL-CrashReport");
        t.setDaemon(true);
        t.start();
    }

    private static int exitCodeOf(Process p) {
        try {
            return p != null && !p.isAlive() ? p.exitValue() : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    // Prefer the in-memory Process; otherwise use the handle recovered after restart.
    private ProcessHandle gameHandle() {
        Process p = gameProcess;
        if (p != null && p.isAlive()) return p.toHandle();
        ProcessHandle h = recoveredGame;
        return h != null && h.isAlive() ? h : null;
    }

    private boolean gameAlive() {
        return gameHandle() != null;
    }

    public boolean isGameRunning() {
        return gameAlive();
    }

    public boolean isLaunching() {
        return launching;
    }

    SideProgressPanel openSidePanel(String title, String subject, Runnable cancelAction) {
        if (launching || sidePanel != null || sideLayer == null) return null;
        SideProgressPanel panel = new SideProgressPanel(this, sideLayer, title, subject, cancelAction);
        sidePanel = panel;
        panel.show();
        return panel;
    }

    void sidePanelClosed(SideProgressPanel panel) {
        if (sidePanel == panel) sidePanel = null;
    }

    // Run once after restart; only tagged MC java processes are considered.
    public void recoverRunningGame() {
        Threads.start("TCL-Game-Detect", () -> {
            try {
                Data.Instance ins = data.instance();
                java.nio.file.Path run = Isolation.run(ins);
                java.nio.file.Path game = Isolation.base(ins);
                ProcessHandle h = GameProcessTracker.detect(run, game);
                if (h == null) {
                    GameProcessTracker.forget(run);
                    return;
                }
                Platform.runLater(() -> {
                    if (closing || gameProcess != null) return;
                    recoveredGame = h;
                    data.log("已找回运行中的 Minecraft 进程，PID " + h.pid());
                });
            } catch (Throwable ignored) {
            }
        });
    }

    public void onGameStarted(Process process) {
        gameProcess = process;
        recoveredGame = null;
        pendingLaunchProcess = null;
        launchWindowReady = true;
        gameStopRequested = false;
        final Data.Instance crashIns = gameSessionInstance != null ? gameSessionInstance : data.instance();
        gameSessionInstance = crashIns;
        if (gameLaunchStartedAt <= 0) gameLaunchStartedAt = System.currentTimeMillis();
        data.log("游戏进程已启动，PID " + process.pid());
        Plugins.emit(LauncherEvents.GAME_STARTED,
                "instance", crashIns == null || crashIns.name == null ? "" : crashIns.name,
                "version", crashIns == null || crashIns.version == null ? "" : crashIns.version,
                "loader", crashIns == null ? "" : InstanceMeta.loader(crashIns),
                "loaderVersion", crashIns == null || crashIns.loaderVersion == null ? "" : crashIns.loaderVersion,
                "folder", crashIns == null ? "" : Isolation.run(crashIns).toString(),
                "pid", process.pid());
        // UiMusicStop/UiMusicStart pause and resume music around the game
        if (data.getBool("UiMusicStop", false)) Music.pauseForGame();
        else if (data.getBool("UiMusicStart", false)) Music.resumeAfterGame();
        final int visibility = data.getInt("LaunchVisibility", 5);
        // Performance mode gates auto-close after launch; on by default under low-memory mode.
        // Unchecking it keeps the launcher open even when visibility is set to close immediately.
        boolean performanceMode = data.getBool("SystemPerformanceMode", Resources.lowMemory());
        final int effectiveVisibility = (!performanceMode && visibility == 0) ? 5 : visibility;
        if (effectiveVisibility != visibility) {
            data.log("性能模式已关闭，启动游戏后保持启动器打开");
        }
        boolean closeOnExit = effectiveVisibility == 2;
        if (effectiveVisibility == 4) {
            stage.setIconified(true);
        } else if (effectiveVisibility == 2 || effectiveVisibility == 3) {
            stageWasHidden = true;
            stage.hide();
        } else if (effectiveVisibility == 0) {
            Platform.runLater(() -> {
                data.log("已根据设置，在启动后关闭启动器");
                Plugins.emit(LauncherEvents.APP_EXIT, "version", Build.VERSION,
                        "standard", Protocol.VERSION, "platform", Protocol.PLATFORM_DESKTOP);
                Platform.exit();
            });
        } else if (effectiveVisibility == 5) {
            data.log("已根据设置，启动后保持启动器打开");
        }
        Thread watcher = new Thread(() -> {
            // PowerShell waits for the process; keep it off the FX thread
            Shell.setProcessPriority(process.pid(), data.getInt("LaunchPriority", 1));
            int code = -1;
            try {
                code = process.waitFor();
            } catch (Exception e) {
                data.log("等待游戏进程结束失败：" + Log.describe(e));
            }
            final int exit = code;
            Platform.runLater(() -> {
                gameProcess = null;
                boolean stoppedByUser = gameStopRequested;
                boolean normalExit = exit == 0 || stoppedByUser;
                Data.Instance session = crashIns != null ? crashIns : gameSessionInstance;
                long durationMs = gameLaunchStartedAt > 0 ? System.currentTimeMillis() - gameLaunchStartedAt : 0L;
                gameLaunchStartedAt = 0;
                gameSessionInstance = null;
                Plugins.emit(LauncherEvents.GAME_EXIT,
                        "instance", session == null || session.name == null ? "" : session.name,
                        "version", session == null || session.version == null ? "" : session.version,
                        "exitCode", exit,
                        "normal", normalExit,
                        "stoppedByUser", stoppedByUser,
                        "durationMs", durationMs);
                if (stageWasHidden) {
                    if (closeOnExit && normalExit) {
                        data.log("已根据设置，在游戏退出后关闭启动器");
                        Plugins.emit(LauncherEvents.APP_EXIT, "version", Build.VERSION,
                                "standard", Protocol.VERSION, "platform", Protocol.PLATFORM_DESKTOP);
                        Platform.exit();
                        return;
                    }
                    stage.show();
                    // show() does not raise the window; call toFront()
                    stage.toFront();
                    stageWasHidden = false;
                }
                if (stage.isIconified() && effectiveVisibility == 4) stage.setIconified(false);
                if (data.getBool("UiMusicStop", false)) Music.resumeAfterGame();
                else if (data.getBool("UiMusicStart", false)) Music.pauseForGame();
                if (normalExit) GameLauncher.clearLaunchMarker(crashIns);
                gameStopRequested = false;
                data.log("游戏进程已退出，返回码 " + exit);
                toast(normalExit ? "游戏已退出" : "游戏异常退出", Lang.t("返回码 ") + exit, normalExit ? 0 : 2);
                if (!normalExit) {
                    // No silent drop on unmatched rules; show exit code and native log together.
                    reportGameCrash(crashIns, Lang.t("游戏进程异常退出"), exit);
                }
            });
        }, "TCL-GameWatcher");
        watcher.setDaemon(true);
        watcher.start();
    }

    private void shutdownGame() {
        ProcessHandle handle = gameHandle();
        if (handle == null) return;
        Dialogs.confirm(this, "关闭 Minecraft", "确定要强制关闭正在运行的 Minecraft 吗？\n未保存的游戏进度可能会丢失。", () -> {
            try {
                Process p = gameProcess;
                if (p != null && p.isAlive()) {
                    gameStopRequested = true;
                    p.destroy();
                } else handle.destroy();
                Data.Instance current = gameSessionInstance != null ? gameSessionInstance : data.instance();
                Plugins.emit(LauncherEvents.GAME_STOP,
                        "instance", current == null || current.name == null ? "" : current.name,
                        "pid", handle.pid());
                recoveredGame = null;
                data.log("已请求关闭 Minecraft 进程");
                toast("已关闭", "运行中的 Minecraft！", 1);
            } catch (Exception e) {
                data.log("关闭游戏进程失败：" + Log.describe(e));
            }
        }, true);
    }

    private void loadThemeFromSettings() {
        int preset = data.getInt("UiThemePreset", -1);
        if (preset == 14) {
            Theme.applyCustomTheme();
        } else if (preset >= 0) {
            Theme.applyPreset(preset);
        } else if (!Theme.applyCachedAccent()) {
            // preset=-1 follows the wallpaper; auto only controls dynamic following
            Theme.applyWallpaperTheme();
        }
    }

    private void buildFrame() {
        frame = new StackPane();
        frame.setMaxWidth(Double.MAX_VALUE);
        frame.setMaxHeight(Double.MAX_VALUE);
        frame.setMinSize(0, 0);
        Region shadowPlate = new Region();
        frameShadowPlate = shadowPlate;
        shadowPlate.setBackground(Ui.fill(windowPlateColor(), windowRadius()));
        shadowPlate.setEffect(Theme.shadow(22, 6, 0.35, Color.web("#2a3240")));
        // A persistent shadow cache costs a full-window surface; let Prism repaint dirty regions
        shadowPlate.setCache(false);
        shadowPlate.setMouseTransparent(true);
        frame.getChildren().add(shadowPlate);
        VBox frameBox = new VBox();
        frameBox.setMinSize(0, 0);
        frameBox.setBackground(null);
        Rectangle clip = new Rectangle();
        frameClip = clip;
        clip.setArcWidth(windowRadius() * 2);
        clip.setArcHeight(windowRadius() * 2);
        frameBox.widthProperty().addListener((o, a, b) -> clip.setWidth(b.doubleValue()));
        frameBox.heightProperty().addListener((o, a, b) -> clip.setHeight(b.doubleValue()));
        frameBox.setClip(clip);
        titleBar = buildTitleBar();
        body = buildBody();
        body.widthProperty().addListener((o, a, b) -> applyVideoViewport(vidBack));
        body.heightProperty().addListener((o, a, b) -> applyVideoViewport(vidBack));
        VBox.setVgrow(body, Priority.ALWAYS);
        frameBox.getChildren().addAll(titleBar, body);

        modalLayer = new StackPane();
        modalLayer.setAlignment(Pos.CENTER);
        modalLayer.setVisible(false);
        modalLayer.setMinSize(0, 0);
        modalLayer.setBackground(Ui.fill(Color.TRANSPARENT, 0));
        modalHost = new StackPane();
        modalHost.setAlignment(Pos.CENTER);
        modalHost.setMinSize(0, 0);
        modalHost.setPickOnBounds(false);
        // Sub-dialog layer above the main modal, matching the nested mobile dialog.
        // It fills and picks events so an input dialog cannot trigger the main dialog
        // or be closed by a mask click on it.
        modalSubLayer = new StackPane();
        modalSubLayer.setAlignment(Pos.CENTER);
        modalSubLayer.setMinSize(0, 0);
        modalSubLayer.setVisible(false);
        modalSubLayer.setBackground(Ui.fill(Color.web("#000000", 0.28), 0));
        modalLayer.getChildren().addAll(modalHost, modalSubLayer);
        // Card layer fills the stack; centering offset sits on the card node's own margin.
        // Container sizing stays unchanged, so the scroll wrap cannot grow past the card.
        titleBar.heightProperty().addListener((o, a, b) -> refitModalCentering());
        modalSubLayer.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
            if (e.getTarget() == modalSubLayer && modalSubDismissable) closeSubModal();
        });
        modalLayer.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
            if (e.getTarget() == modalLayer && modalDismissable) closeModal();
        });
        // block title bar and sidebar during launch
        root.addEventFilter(MouseEvent.MOUSE_PRESSED, this::blockLaunchOutsideClick);
        root.addEventFilter(MouseEvent.MOUSE_RELEASED, this::blockLaunchOutsideClick);
        root.addEventFilter(MouseEvent.MOUSE_CLICKED, this::blockLaunchOutsideClick);

        searchLayer = new StackPane();
        searchLayer.setVisible(false);
        searchLayer.setBackground(Ui.fill(Color.web("#000000", 0.20), 0));

        dropLayer = new StackPane();
        dropLayer.setVisible(false);
        dropLayer.setMouseTransparent(true);
        dropLayer.setBackground(Ui.fill(Color.web("#000000", 0.10), 0));
        VBox dropCard = new VBox(6);
        dropCard.setPadding(new Insets(16, 26, 18, 26));
        dropCard.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        dropCard.setAlignment(Pos.CENTER);
        dropCard.setBackground(Ui.fill(Theme.cardBg, 14));
        dropCard.setBorder(Ui.border(Theme.accent, 14, 2));
        dropCard.setEffect(Theme.shadow(22, 4, 0.24, Theme.text));
        dropCard.getChildren().addAll(
                Ui.bold("松开鼠标开始导入", 16, Theme.text),
                Ui.label("整合包 .zip / .mrpack，或包含 .minecraft 的游戏目录", 12, Theme.gray2));
        dropLayer.getChildren().add(dropCard);

        StackPane overlayLayer = new StackPane(modalLayer, searchLayer, dropLayer);
        overlayLayer.setMinSize(0, 0);
        overlayLayer.setPickOnBounds(false);
        Rectangle overlayClip = new Rectangle();
        frameOverlayClip = overlayClip;
        overlayClip.setArcWidth(windowRadius() * 2);
        overlayClip.setArcHeight(windowRadius() * 2);
        overlayLayer.widthProperty().addListener((o, a, b) -> overlayClip.setWidth(b.doubleValue()));
        overlayLayer.heightProperty().addListener((o, a, b) -> overlayClip.setHeight(b.doubleValue()));
        overlayLayer.setClip(overlayClip);
        frame.getChildren().addAll(frameBox, overlayLayer, toastLayer);
        root.getChildren().add(0, frame);
        applyWindowOpacity();
    }

    private double windowRadius() {
        return Math.max(0, data.getInt("UiWindowRadius", 6));
    }

    // Plate behind the rounded window; shows through the transparent corners
    private static Color windowPlateColor() {
        return Theme.dark ? Color.web("#161b22") : Color.WHITE;
    }

    public void applyWindowRadius() {
        double r = windowRadius();
        if (frameShadowPlate != null) frameShadowPlate.setBackground(Ui.fill(windowPlateColor(), r));
        if (frameClip != null) {
            frameClip.setArcWidth(r * 2);
            frameClip.setArcHeight(r * 2);
        }
        if (frameOverlayClip != null) {
            frameOverlayClip.setArcWidth(r * 2);
            frameOverlayClip.setArcHeight(r * 2);
        }
    }

    public void applyWindowOpacity() {
        baseOpacity = Math.max(0.4, Math.min(1, data.getInt("UiLauncherTransparent", 600) / 1000.0 + 0.4));
        if (!closing && !introRunning) root.setOpacity(baseOpacity);
    }

    public void applyBackground() {
        updateBackgroundFill();
    }

    private void onWallpaperReady() {
        if (data.getBool("UiAutoThemeFromBackground", true) && data.getInt("UiThemePreset", -1) < 0) {
            Theme.applyWallpaperTheme();
        }
        applyBackground();
    }

    private void updateBackgroundFill() {
        if (bgRect == null) return;
        Image img = Theme.wallpaper;
        double w = bgRect.getWidth(), h = bgRect.getHeight();
        int op = data.getInt("UiBackgroundOpacity", 1000);
        int blur = data.getInt("UiBackgroundBlur", 0);
        double alpha = Math.max(0, Math.min(1, op / 1000.0));
        boolean show = img != null && w > 0 && h > 0 && alpha > 0 && vidPlayer == null;
        bgRect.setVisible(show);
        bgRect.setOpacity(alpha);
        double radius = blur * 2.0;
        if (radius > 0) {
            if (bgBlur == null || bgBlurRadius != radius) {
                bgBlur = new GaussianBlur(radius);
                bgBlurRadius = radius;
            }
            bgRect.setEffect(bgBlur);
        } else {
            bgRect.setEffect(null);
        }
        // Blurred edges wash out; overscale and clip the overflow
        double pad = radius * 1.5;
        if (radius > 0 && w > 2 * pad && h > 2 * pad) {
            bgRect.setScaleX((w + 2 * pad) / w);
            bgRect.setScaleY((h + 2 * pad) / h);
        } else {
            bgRect.setScaleX(1);
            bgRect.setScaleY(1);
        }
        bgRect.setFill(show ? backgroundPaint(img, w, h, data.getInt("UiBackgroundSuit", 0)) : null);
        if (cover != null) {
            cover.setFill(show
                    ? (Theme.dark ? Color.web("#0f1318", 168 / 255.0) : Color.web("#ffffff", 150 / 255.0))
                    : (Theme.dark ? Color.web("#151a21") : Color.web("#ffffff", 241 / 255.0)));
        }
        if (vidBack != null) vidBack.setOpacity(alpha);
        applyPanelBackground();
    }

    private Paint backgroundPaint(Image img, double w, double h, int suit) {
        if (img == bgPaintImage && suit == bgPaintSuit && w == bgPaintW && h == bgPaintH
                && bgPaintCache != null) {
            return bgPaintCache;
        }
        Paint paint = computeBackgroundPaint(img, w, h, suit);
        bgPaintImage = img;
        bgPaintSuit = suit;
        bgPaintW = w;
        bgPaintH = h;
        bgPaintCache = paint;
        return paint;
    }

    private Paint computeBackgroundPaint(Image img, double w, double h, int suit) {
        double iw = img.getWidth(), ih = img.getHeight();
        if (iw <= 0 || ih <= 0) return Color.TRANSPARENT;
        if (suit == 0) suit = (iw < w / 2 && ih < h / 2) ? 4 : 2;
        if (suit == 1) {
            return new ImagePattern(img, (w - iw) / 2, (h - ih) / 2, iw, ih, false);
        }
        if (suit == 3) return new ImagePattern(img, 0, 0, w, h, false);
        if (suit == 4) return new ImagePattern(img, 0, 0, iw, ih, false);
        double sc = Math.max(w / iw, h / ih);
        double fw = iw * sc, fh = ih * sc;
        double x = switch (suit) {
            case 5, 7, 9 -> 0;
            case 6, 8, 10 -> w - fw;
            default -> (w - fw) / 2;
        };
        double y = switch (suit) {
            case 5, 6, 11 -> 0;
            case 7, 8, 12 -> h - fh;
            default -> (h - fh) / 2;
        };
        return new ImagePattern(img, x, y, fw, fh, false);
    }

    private void refreshTitleBar() {
        if (titleBar == null) return;
        titleBar.setBackground(new Background(
                new BackgroundFill(titleBarGradient(), CornerRadii.EMPTY, Insets.EMPTY)));
        applyPanelBackground();
    }

    private LinearGradient titleBarGradient() {
        double hue = Theme.accent.getHue(), sat = Theme.accent.getSaturation();
        double topL = 0.54, edgeL = 0.48;
        while (luminance(Theme.hsl(hue, sat * 100, topL * 100)) > 0.2 && topL > 0.26) {
            topL -= 0.02;
            edgeL -= 0.02;
        }
        return new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0, Theme.hsl(hue, sat * 100, edgeL * 100)),
                new Stop(0.5, Theme.hsl(hue, sat * 100, topL * 100)),
                new Stop(1, Theme.hsl(hue, sat * 100, edgeL * 100)));
    }

    private static double luminance(Color c) {
        double r = linear(c.getRed()), g = linear(c.getGreen()), b = linear(c.getBlue());
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double linear(double v) {
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    private Color panelGradAccent;
    private boolean panelGradDark;
    private LinearGradient panelGradCache;

    private void applyPanelBackground() {
        if (body == null) return;
        if (!data.getBool("UiBackgroundColorful", true)) {
            Color solid = Theme.dark ? Color.web("#151a21") : Color.web("#f5f5f5");
            body.setBackground(new Background(new BackgroundFill(solid, CornerRadii.EMPTY, Insets.EMPTY)));
            return;
        }
        // Cache gradients per accent color
        if (panelGradCache == null || panelGradAccent != Theme.accent || panelGradDark != Theme.dark) {
            double hue = Theme.accent.getHue(), sat = Theme.accent.getSaturation() * 0.8;
            panelGradAccent = Theme.accent;
            panelGradDark = Theme.dark;
            double lift = Theme.dark ? 15 : 91;
            panelGradCache = new LinearGradient(0.9, 0, 0.1, 1, true, CycleMethod.NO_CYCLE,
                    new Stop(0, Theme.hsl(hue - 15, sat * 100, lift)),
                    new Stop(0.4, Theme.hsl(hue, sat * 100, Theme.dark ? lift - 3 : lift)),
                    new Stop(1, Theme.hsl(hue + 15, sat * 100, Theme.dark ? lift + 1 : lift)));
        }
        body.setBackground(new Background(new BackgroundFill(
                panelGradCache, CornerRadii.EMPTY, Insets.EMPTY)));
    }

    private StackPane buildTitleBar() {
        StackPane bar = new StackPane();
        bar.setMinWidth(0);
        double barHeight = titleBarHeight();
        bar.setPrefHeight(barHeight);
        bar.setMinHeight(barHeight);
        bar.setMaxHeight(barHeight);
        bar.setBackground(new Background(new BackgroundFill(titleBarGradient(), CornerRadii.EMPTY, Insets.EMPTY)));

        HBox left = new HBox(14);
        left.setMinWidth(0);
        left.setAlignment(Pos.CENTER_LEFT);
        left.setPadding(new Insets(0, 0, 0, 19));
        left.setPickOnBounds(false);
        Node logo = titleLogo();
        badgeAvatar = null;
        badgeName = null;
        badgeBox = buildAccountBadge();
        left.getChildren().addAll(logo, badgeBox);

        navBox = new HBox(10);
        navBox.setMinWidth(0);
        navBox.setAlignment(Pos.CENTER);
        navBox.setPickOnBounds(false);
        navTabs.clear();
        if (!pageHidden("launch")) addNav("启动", "play", "launch");
        if (!pageHidden("instance")) addNav("实例", "box", "instance");
        if (!pageHidden("download")) addNav("下载", "download", "download");
        if (!pageHidden("link")) addNav("联机", "globe", "link");
        if (!pageHidden("other")) addNav("更多", "grid-2x2", "other");

        HBox right = new HBox(4);
        right.setMinWidth(0);
        right.setMaxWidth(Region.USE_PREF_SIZE);
        right.setAlignment(Pos.CENTER_RIGHT);
        right.setPadding(new Insets(0, 12, 0, 0));
        right.setPickOnBounds(false);
        StackPane langBtn = Ui.iconButtonWhite("languages", 28, 17, Lang.t("切换界面语言"), null);
        langBtn.setOnMouseClicked(e -> {
            showLanguageMenu(langBtn);
            e.consume();
        });
        pluginActionBox = new HBox(4);
        pluginActionBox.setAlignment(Pos.CENTER_RIGHT);
        pluginActionBox.setPickOnBounds(false);
        right.getChildren().addAll(
                Ui.iconButtonWhite("search", 28, 16, Lang.t("全局搜索（Ctrl+K）"), this::showGlobalSearch),
                langBtn,
                pluginActionBox,
                Ui.iconButtonWhite("minus", 28, 16, Lang.t("最小化"), () -> stage.setIconified(true)),
                Ui.iconButtonWhite("x", 28, 16, Lang.t("关闭"), this::requestClose)
        );
        refreshPluginActions();

        titleInner = new HBox(7);
        titleInner.setAlignment(Pos.CENTER_LEFT);
        titleInner.setPickOnBounds(false);
        titleInner.setMouseTransparent(true);
        titleInner.setOpacity(0);
        StackPane backBtn = Ui.iconButtonWhite("arrow-left", 28, 17, Lang.t("返回"), this::pageBack);
        titleInnerLabel = Ui.label("", 15, Theme.accentPale3);
        titleInnerLabel.setMinWidth(0);
        titleInnerLabel.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
        titleInnerLabel.setEllipsisString("…");
        titleInner.getChildren().addAll(backBtn, titleInnerLabel);
        titleInner.maxWidthProperty().bind(bar.widthProperty()
                .subtract(right.widthProperty())
                .subtract(52));
        titleInnerLabel.maxWidthProperty().bind(titleInner.maxWidthProperty()
                .subtract(backBtn.widthProperty())
                .subtract(28));

        leftGroup = left;
        titleLeftBox = left;
        titleRightBox = right;
        StackPane.setAlignment(left, Pos.CENTER_LEFT);
        if (data.getBool("UiTitleLeft", false)) {
            StackPane.setAlignment(navBox, Pos.CENTER_LEFT);
            StackPane.setMargin(navBox, new Insets(0, 0, 0, badgeBox.isVisible() ? 156 : 78));
        } else {
            StackPane.setAlignment(navBox, Pos.CENTER);
        }
        StackPane.setAlignment(titleInner, Pos.CENTER_LEFT);
        StackPane.setMargin(titleInner, new Insets(0, 0, 0, 12));
        StackPane.setAlignment(right, Pos.CENTER_RIGHT);
        bar.getChildren().addAll(left, navBox, titleInner, right);
        // Title bar text and tooltips skip applyPage's localize; rebuildUi recreates the bar,
        // so apply the same translation pass here.
        LangFx.localize(bar);
        final boolean[] adaptQueued = {false};
        bar.widthProperty().addListener((o, a, b) -> {
            if (b.doubleValue() <= 0 || adaptQueued[0]) return;
            adaptQueued[0] = true;
            Platform.runLater(() -> {
                adaptQueued[0] = false;
                adaptTitleTabs();
            });
        });

        Platform.runLater(this::adaptTitleTabs);
        return bar;

    }

    private double titleBarHeight() {
        int v = data.getInt("UiTitleBarHeight", 48);
        return Math.max(40, Math.min(64, v));
    }

    private void moveWindowTo(double x, double y) {
        javafx.geometry.Rectangle2D vb = screenFor(x + stage.getWidth() / 2, y + 24);
        double w = stage.getWidth();
        stage.setX(clamp(x, vb.getMinX() - w + 120, vb.getMaxX() - 120));
        stage.setY(clamp(y, vb.getMinY(), Math.max(vb.getMinY(), vb.getMaxY() - 48)));
    }

    private static javafx.geometry.Rectangle2D screenFor(double sx, double sy) {
        for (javafx.stage.Screen s : javafx.stage.Screen.getScreens()) {
            if (s.getVisualBounds().contains(sx, sy)) return s.getVisualBounds();
        }
        return javafx.stage.Screen.getPrimary().getVisualBounds();
    }

    private void adaptTitleTabs() {
        if (navBox == null || titleBar == null) return;
        try {
            double barW = titleBar.getWidth() > 1 ? titleBar.getWidth() : stage.getWidth();
            if (barW <= 1) return;

            // measure at full size before hiding badge name
            boolean badgeVisible = badgeBox != null && badgeBox.isVisible();
            if (badgeVisible && badgeName != null) {
                badgeName.setVisible(true);
                badgeName.setManaged(true);
            }
            navBox.setSpacing(10);
            for (NavTab t : navTabs) {
                t.setIconOnly(false);
                t.setCompact(13, false);
            }

            double fullNatural = navBox.prefWidth(-1);
            double leftUsed = titleLeftBox != null ? titleLeftBox.prefWidth(-1) : 78;
            double rightUsed = titleRightBox != null ? titleRightBox.prefWidth(-1) : 152;
            double available = Math.max(0, barW - leftUsed - rightUsed - 16);

            if (fullNatural <= available) {
                setTitleBadgeNameVisible(badgeVisible, true);
                return;
            }

            // scale font before icon fallback; narrow window should not collapse at once
            double fs = Math.max(9.0, Math.min(13.0, 13.0 * available / Math.max(1.0, fullNatural)));
            applyTitleCompact(fs);
            if (navBox.prefWidth(-1) <= available) {
                setTitleBadgeNameVisible(badgeVisible, true);
                return;
            }

            // 9 px is last text mode; collapse only below it
            if (fs > 9.0) {
                applyTitleCompact(9.0);
                if (navBox.prefWidth(-1) <= available) {
                    setTitleBadgeNameVisible(badgeVisible, true);
                    return;
                }
            }

            setTitleBadgeNameVisible(badgeVisible, false);
            for (NavTab t : navTabs) t.setIconOnly(true);
            navBox.setSpacing(6);
        } catch (Exception ignored) {
        }
    }

    private void applyTitleCompact(double fontSize) {
        boolean tight = fontSize < 13 - 0.4;
        for (NavTab t : navTabs) t.setCompact(fontSize, tight);
        navBox.setSpacing(tight ? Math.max(2, 10 * fontSize / 13) : 10);
    }

    private void setTitleBadgeNameVisible(boolean badgeVisible, boolean nameVisible) {
        if (!badgeVisible || badgeName == null) return;
        badgeName.setVisible(nameVisible);
        badgeName.setManaged(nameVisible);
    }

    private Node titleLogo() {
        int type = data.getInt("UiLogoType", 1);
        if (type == 0) {
            titleLogoNode = null;
            Pane empty = new Pane();
            empty.setPrefSize(0, 21);
            empty.setMinSize(0, 21);
            empty.setMouseTransparent(true);
            return empty;
        }
        if (type == 3) {
            try {
                Path p = Paths.get(data.gameDir, "TCL", "Logo.png");
                if (Files.exists(p)) {
                    ImageView iv = new ImageView(new Image(p.toUri().toString(), 256, 256, true, true));
                    iv.setFitHeight(22);
                    iv.setPreserveRatio(true);
                    iv.setMouseTransparent(true);
                    titleLogoNode = iv;
                    return iv;
                }
            } catch (Exception ignored) {
            }
        }
        String text = type == 2 ? data.get("UiLogoText", "TCL") : "TCL";
        Label lab = new Label(text == null || text.isEmpty() ? "TCL" : text);
        lab.setFont(Theme.font(17));
        lab.setTextFill(Color.WHITE);
        lab.setMouseTransparent(true);
        lab.setAlignment(Pos.CENTER_LEFT);
        titleLogoNode = lab;
        return lab;
    }

    private HBox buildAccountBadge() {
        HBox badge = new HBox(7);
        badge.setAlignment(Pos.CENTER_LEFT);
        badge.setPadding(new Insets(3, 10, 3, 5));
        badge.setMinHeight(26);
        badge.setMaxHeight(26);
        badge.setBackground(Ui.fill(Color.web("#ffffff", 0.18), 13));
        badge.setCursor(Cursor.HAND);
        badgeAvatar = Ui.avatar(data.account(), 18);
        badgeName = Ui.label(data.account() == null ? "未登录" : data.account().name, 12.5, Color.WHITE);
        badgeName.setMinWidth(0);
        badgeName.setMaxWidth(90);
        badgeName.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
        badge.getChildren().addAll(badgeAvatar, badgeName);
        badge.setOnMouseClicked(e -> showAccountDialog());
        badge.setOnMousePressed(e -> e.consume());
        Ui.tooltip(badge, Lang.t("点击进入账户管理页面，可添加或切换账户"));
        badge.setVisible(data.getBool("UiTitleAccountBadge", true));
        badge.setManaged(badge.isVisible());
        return badge;
    }

    // Refresh navigation only to avoid flicker
    public void refreshNav() {
        if (navBox == null) return;
        navBox.getChildren().clear();
        navTabs.clear();
        if (!pageHidden("launch")) addNav("启动", "play", "launch");
        if (!pageHidden("instance")) addNav("实例", "box", "instance");
        if (!pageHidden("download")) addNav("下载", "download", "download");
        if (!pageHidden("link")) addNav("联机", "globe", "link");
        if (!pageHidden("other")) addNav("更多", "grid-2x2", "other");
        adaptTitleTabs();
    }

    public void refreshAfterHide(String key) {
        java.util.List<double[]> scrolls = captureScrolls();
        refreshNav();
        String nav = switch (key) {
            case "UiHiddenLaunch" -> "launch";
            case "UiHiddenInstance" -> "instance";
            case "UiHiddenDownload" -> "download";
            case "UiHiddenLink" -> "link";
            case "UiHiddenOther" -> "other";
            default -> null;
        };
        if (nav != null && currentPage != null && nav.equals(currentKey)) {
            openPage(firstVisiblePage(), false);
        } else {
            refreshRight(false);
            restoreScrolls(scrolls);
        }
    }

    public void refreshAccountBadge() {
        javafx.application.Platform.runLater(() -> adaptTitleTabs());
        if (badgeName == null || badgeAvatar == null) return;
        Data.Account a = data.account();
        badgeName.setText(a == null ? Lang.t("未登录") : a.name);
        StackPane newAvatar = Ui.avatar(a, 18);
        HBox parent = (HBox) badgeName.getParent();
        parent.getChildren().set(0, newAvatar);
        badgeAvatar = newAvatar;
    }

    private void addNav(String text, String icon, String key) {
        NavTab tab = new NavTab(text, icon);
        tab.setUserData(key);
        tab.setOnMouseClicked(e -> {
            openPage(key, true);
            e.consume();
        });
        tab.setOnMousePressed(e -> e.consume());
        navTabs.add(tab);
        navBox.getChildren().add(tab);
    }

    private class NavTab extends HBox {
        private static final Color TRANSPARENT_PILL = Color.web("#eaf2fe", 1 / 255.0);
        private final Node iconNode;
        private final Label label;
        private boolean checked;
        private boolean pressed;
        private Color currentBg = TRANSPARENT_PILL;
        private Color currentFg = Color.WHITE;

        private static final Color HOVER_PILL = Color.web("#eaf2fe", 50 / 255.0);
        private static final Color PRESS_PILL = Color.web("#eaf2fe", 120 / 255.0);

        NavTab(String text, String icon) {
            super(8);
            setAlignment(Pos.CENTER);
            setPadding(new Insets(0, 2, 0, 2));
            setMinHeight(27);
            setMaxHeight(27);
            setCursor(Cursor.HAND);
            setBackground(Ui.fill(TRANSPARENT_PILL, 13.5));
            iconNode = Theme.icon(icon, 16, Color.WHITE);
            label = Ui.label(text, 13, Color.WHITE);
            HBox.setMargin(iconNode, new Insets(0, 0, 0, 10));
            HBox.setMargin(label, new Insets(0, 10, 0, 0));
            getChildren().addAll(iconNode, label);
            Ui.tooltip(this, text);
            addEventHandler(MouseEvent.MOUSE_ENTERED, e -> {
                if (!checked) animateTo(HOVER_PILL, Color.WHITE, 90);
            });
            addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
                pressed = false;
                if (!checked) animateTo(TRANSPARENT_PILL, Color.WHITE, 150);
            });
            addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
                if (!checked) {
                    pressed = true;
                    animateTo(PRESS_PILL, Color.WHITE, 60);
                }
            });
            addEventHandler(MouseEvent.MOUSE_RELEASED, e -> {
                if (pressed && !checked) animateTo(HOVER_PILL, Color.WHITE, 90);
                pressed = false;
            });
        }

        private void animateTo(Color bg, Color fg) {
            animateTo(bg, fg, 120);
        }

        private void animateTo(Color bg, Color fg, int ms) {
            Color fromBg = currentBg;
            Color fromFg = currentFg;
            currentBg = bg;
            currentFg = fg;
            javafx.animation.Transition t = new javafx.animation.Transition() {
                {
                    setCycleDuration(Duration.millis(ms));
                }

                @Override
                protected void interpolate(double f) {
                    setBackground(Ui.fill(fromBg.interpolate(bg, f), 13.5));
                    Color c = fromFg.interpolate(fg, f);
                    label.setTextFill(c);
                    Ui.tint(iconNode, c);
                }
            };
            Ui.startExclusive(this, "navTabAnim", t);
        }

        void setCompact(double fontSize, boolean tight) {
            label.setFont(Theme.font(fontSize));
            setSpacing(tight ? 5 : 8);
            setPadding(new Insets(0, tight ? 1 : 2, 0, tight ? 1 : 2));
            if (label.isVisible()) {
                if (!tight) {
                    HBox.setMargin(iconNode, new Insets(0, 0, 0, 10));
                    HBox.setMargin(label, new Insets(0, 10, 0, 0));
                } else {
                    double f = Math.max(0.6, fontSize / 13.0);
                    double gap = Math.max(3, 8 * f);
                    HBox.setMargin(iconNode, new Insets(0, 0, 0, gap));
                    HBox.setMargin(label, new Insets(0, gap, 0, 0));
                }
            } else {
                HBox.setMargin(iconNode, new Insets(0, 7, 0, 7));
            }
        }

        void setIconOnly(boolean iconOnly) {
            label.setVisible(!iconOnly);
            label.setManaged(!iconOnly);
            HBox.setMargin(iconNode, new Insets(0, iconOnly ? 7 : 0, 0, iconOnly ? 7 : 10));
        }

        void setChecked(boolean value) {
            checked = value;
            Color bg = value ? Color.WHITE : TRANSPARENT_PILL;
            Color fg = value ? Theme.accent : Color.WHITE;
            animateTo(bg, fg);
        }
    }

    private StackPane buildBody() {
        StackPane b = new StackPane();
        b.setMinSize(0, 0);
        b.setAlignment(Pos.TOP_LEFT);
        bgRect = new Rectangle();
        bgRect.setManaged(false);
        bgRect.setMouseTransparent(true);
        bgRect.setX(0);
        bgRect.setY(0);
        bgRect.widthProperty().bind(b.widthProperty());
        bgRect.heightProperty().bind(b.heightProperty());
        b.getChildren().add(bgRect);
        b.widthProperty().addListener((o, a, c) -> updateBackgroundFill());
        b.heightProperty().addListener((o, a, c) -> updateBackgroundFill());

        coverLayer = new Pane();
        coverLayer.setMouseTransparent(true);
        cover = new Rectangle();
        cover.setFill(Theme.sidebarBg);
        cover.setWidth(0);
        cover.heightProperty().bind(b.heightProperty());
        coverShadow = new Region();
        coverShadow.setPrefWidth(5);
        coverShadow.setMaxWidth(5);
        coverShadow.prefHeightProperty().bind(b.heightProperty());
        coverShadow.setBackground(new Background(new BackgroundFill(
                new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                        new Stop(0, Color.web("#000000", 0.05)), new Stop(1, Color.TRANSPARENT)),
                CornerRadii.EMPTY, Insets.EMPTY)));
        coverShadow.setOpacity(0.9);
        coverShadow.layoutXProperty().bind(cover.widthProperty());
        coverLayer.getChildren().addAll(cover, coverShadow);
        b.getChildren().add(coverLayer);

        leftHost = new StackPane();
        leftHost.setAlignment(Pos.TOP_LEFT);
        rightHost = new StackPane();
        rightHost.setAlignment(Pos.TOP_LEFT);
        HBox content = new HBox();
        content.setFillHeight(true);
        content.getChildren().addAll(leftHost, rightHost);
        HBox.setHgrow(rightHost, Priority.ALWAYS);
        pageHost = new StackPane(content);
        pageHost.setAlignment(Pos.TOP_LEFT);
        pageHost.setPickOnBounds(false);
        // Zero the minimum so page swaps cannot grow the window
        content.setMinSize(0, 0);
        pageHost.setMinSize(0, 0);
        rightHost.setMinSize(0, 0);
        root.setMinSize(0, 0);
        b.getChildren().add(pageHost);
        importPanel = new ImportPanel();
        b.getChildren().add(importPanel);

        toastLayer = new StackPane();
        toastLayer.setAlignment(Pos.BOTTOM_RIGHT);
        toastLayer.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        StackPane.setAlignment(toastLayer, Pos.BOTTOM_RIGHT);
        toastLayer.setPickOnBounds(false);
        toastList = new VBox(8);
        toastList.setAlignment(Pos.BOTTOM_RIGHT);
        toastList.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        toastList.setPickOnBounds(false);
        StackPane.setAlignment(toastList, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(toastList, new Insets(0, 20, 20, 0));
        toastLayer.getChildren().add(toastList);

        extraLayer = new StackPane();
        extraLayer.setAlignment(Pos.BOTTOM_RIGHT);
        extraLayer.setPickOnBounds(false);
        extraRight = new VBox(8);
        extraRight.setAlignment(Pos.BOTTOM_RIGHT);
        extraRight.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        extraRight.setPickOnBounds(false);
        StackPane.setAlignment(extraRight, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(extraRight, new Insets(0, 15, 14, 0));
        pluginFloatBox = new VBox(8);
        pluginFloatBox.setAlignment(Pos.BOTTOM_RIGHT);
        pluginFloatBox.setPickOnBounds(false);
        pluginFloatBox.setVisible(false);
        pluginFloatBox.setManaged(false);
        extraRight.getChildren().add(pluginFloatBox);
        btnExtraTask = extraButton("layout-list", "任务管理", () -> openPage("tasks", true));
        // Download progress uses a liquid fill with a sloshing surface
        taskLiquid = new Ui.LiquidProgress(40);
        taskLiquid.setFill(Color.web("#ffffff", 0.34), Color.web("#ffffff", 0.15));
        btnExtraTask.getChildren().add(0, taskLiquid);
        btnExtraMusic = extraButton("music", "背景音乐", Music::toggle);
        musicProgressArc = new Arc(0, 0, 18, 18, 90, 0);
        musicProgressArc.setType(ArcType.OPEN);
        musicProgressArc.setFill(Color.TRANSPARENT);
        musicProgressArc.setStroke(Color.web("#ffd54a", 0.95));
        musicProgressArc.setStrokeWidth(2);
        musicProgressArc.setMouseTransparent(true);
        btnExtraMusic.getChildren().add(musicProgressArc);
        Ui.tooltip(btnExtraMusic, Lang.t("背景音乐（右键下一首）"));
        btnExtraMusic.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.SECONDARY) Music.next();
            else Music.toggle();
            toast("背景音乐", Lang.t(Music.isPaused() ? "已暂停 · " : "正在播放 · ") + Music.currentName(), 0);
        });
        btnExtraTop = extraButton("arrow-up", "返回顶部", () -> {
            if (currentScroll != null) {
                Timeline t = new Timeline(new KeyFrame(Duration.millis(260),
                        new KeyValue(currentScroll.vvalueProperty(), 0, Interpolator.EASE_OUT)));
                t.play();
            }
        });
        btnExtraApril = extraButton("flag", "投降", () -> {
            // April Fools only shows a hint and records the year
            toast("=D", "", 1);
            data.set("AprilYear", java.time.LocalDate.now().getYear());
            updateExtras();
        });
        extraRight.getChildren().addAll(btnExtraTop, btnExtraTask, btnExtraApril, btnExtraMusic);
        extraLayer.getChildren().add(extraRight);
        b.getChildren().add(extraLayer);

        btnExtraShutdown = extraButton("power", "关闭 Minecraft", this::shutdownGame);
        btnExtraShutdown.setBackground(Ui.fill(Color.web("#d24a4a"), 20));
        btnExtraShutdown.setOnMouseEntered(e -> btnExtraShutdown.setBackground(Ui.fill(Color.web("#e85c5c"), 20)));
        btnExtraShutdown.setOnMouseExited(e -> btnExtraShutdown.setBackground(Ui.fill(Color.web("#d24a4a"), 20)));
        StackPane shutdownHost = new StackPane(btnExtraShutdown);
        shutdownHost.setAlignment(Pos.BOTTOM_LEFT);
        shutdownHost.setPickOnBounds(false);
        StackPane.setAlignment(shutdownHost, Pos.BOTTOM_LEFT);
        StackPane.setMargin(shutdownHost, new Insets(0, 0, 14, 15));
        b.getChildren().add(shutdownHost);

        launchLayer = new StackPane();
        launchLayer.setVisible(false);
        launchLayer.setPickOnBounds(false);
        launchLayer.addEventFilter(MouseEvent.MOUSE_PRESSED, this::blockLaunchOutsideClick);
        launchLayer.addEventFilter(MouseEvent.MOUSE_RELEASED, this::blockLaunchOutsideClick);
        launchLayer.addEventFilter(MouseEvent.MOUSE_CLICKED, this::blockLaunchOutsideClick);
        b.getChildren().add(launchLayer);
        sideLayer = new StackPane();
        sideLayer.setVisible(false);
        sideLayer.setPickOnBounds(false);
        sideLayer.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        b.getChildren().add(sideLayer);

        applyPanelBackground();
        applyBackground();
        return b;
    }

    private Page createPage(String key) {
        return switch (key) {
            case "launch" -> new PageLaunch(this);
            case "instance" -> new PageInstance(this);
            case "download" -> new PageDownload(this);
            case "link" -> new PageLink(this);
            case "other" -> new PageOther(this);
            case "setup" -> new PageSetup(this, pendingSetupSection);
            case "versions" -> new PageVersionSelect(this);
            case "instanceSetup" -> new PageInstanceSetup(this);
            case "resourceDetail" -> new PageResourceDetail(this);
            case "tasks" -> new PageTasks(this);
            case "account" -> new PageAccountManager(this);
            default -> new PageLaunch(this);
        };
    }

    public void reloadPage() {
        if (pageHost == null) return;
        String key = currentKey;
        currentKey = "__reload__";
        openPage(key, true);
    }

    // Skip rebuild when the page is no longer current
    public void reloadPageIf(String key) {
        if (pageHost == null || key == null || !key.equals(currentKey)) return;
        reloadPage();
    }

    private void rebuildQuiet() {
        if (pageHost == null || currentPage == null) return;
        String key = currentKey;
        Page page;
        try {
            page = createPage(key);
        } catch (Exception e) {
            Errors.error(Lang.t("重建「") + key + Lang.t("」页面失败"), e);
            return;
        }
        switchToken++;
        commitPage(page, key, key);
        enterPage(currentPage, false);
        applyNav(key);
    }

    public void onPluginsChanged() {
        if (!javafx.application.Platform.isFxApplicationThread()) {
            javafx.application.Platform.runLater(this::onPluginsChanged);
            return;
        }
        refreshPluginActions();
        if ("other".equals(currentKey) || "launch".equals(currentKey)) rebuildQuiet();
    }

    private void refreshPluginActions() {
        if (pluginActionBox != null) {
            pluginActionBox.getChildren().setAll(Plugins.get().titleButtons());
        }
        if (pluginFloatBox != null) {
            pluginFloatBox.getChildren().setAll(Plugins.get().floatButtons());
            boolean has = !pluginFloatBox.getChildren().isEmpty();
            pluginFloatBox.setVisible(has);
            pluginFloatBox.setManaged(has);
            updateExtras();
        }
    }

    public Page currentPageNode() {
        return currentPage;
    }

    public void refreshRight() {
        refreshRight(false);
    }

    public void refreshRightWithLoading() {
        if (pageHost == null) return;
        clearRefreshLoading();
        if (Data.get().getInt("UiAnimSpeed", 100) <= 0) {
            refreshRight(true);
            return;
        }

        Ui.Loading spinner = new Ui.Loading(180, 76, Lang.t("正在刷新"));
        spinner.start();
        StackPane card = new StackPane(spinner);
        card.setPadding(new Insets(16, 24, 16, 24));
        card.setBackground(Ui.glassFill(12));
        card.setBorder(Ui.glassBorder(12));
        card.setEffect(Theme.shadow(18, 4, 0.30, Theme.text));
        card.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);

        StackPane layer = new StackPane(card);
        layer.setAlignment(Pos.CENTER);
        layer.setPickOnBounds(false);
        layer.setOnMousePressed(MouseEvent::consume);
        layer.setOnMouseClicked(MouseEvent::consume);
        StackPane.setMargin(layer, new Insets(0, 24, 0, Math.max(0, currentLeftWidth) + 24));
        layer.setOpacity(0);

        refreshLoading = layer;
        refreshSpinner = spinner;
        pageHost.getChildren().add(layer);

        FadeTransition in = new FadeTransition(Duration.millis(120), layer);
        in.setToValue(1);
        in.play();

        PauseTransition hold = new PauseTransition(Duration.millis(140));
        refreshLoadingHold = hold;
        hold.setOnFinished(e -> {
            if (refreshLoading != layer) return;
            refreshRight(true);
            FadeTransition out = new FadeTransition(Duration.millis(180), layer);
            refreshLoadingFade = out;
            out.setToValue(0);
            out.setOnFinished(x -> {
                spinner.stop();
                pageHost.getChildren().remove(layer);
                if (refreshLoading == layer) {
                    refreshLoading = null;
                    refreshSpinner = null;
                }
                if (refreshLoadingFade == out) refreshLoadingFade = null;
            });
            out.play();
        });
        hold.play();
    }

    private void clearRefreshLoading() {
        if (refreshLoadingHold != null) {
            refreshLoadingHold.stop();
            refreshLoadingHold = null;
        }
        if (refreshLoadingFade != null) {
            refreshLoadingFade.stop();
            refreshLoadingFade = null;
        }
        if (refreshSpinner != null) {
            refreshSpinner.stop();
            refreshSpinner = null;
        }
        if (refreshLoading != null) {
            pageHost.getChildren().remove(refreshLoading);
            refreshLoading = null;
        }
    }

    public void refreshRight(boolean animate) {
        if (pageHost == null) return;
        if (currentPage == null || curLeft == null || curRight == null) {
            rebuildQuiet();
            return;
        }
        Page oldPage = currentPage;
        Page page;
        Node right;
        try {
            page = createPage(currentKey);
            right = page.right();
        } catch (Exception e) {
            Errors.error(Lang.t("构造「") + currentKey + Lang.t("」右栏失败"), e);
            return;
        }
        cancelRightRefresh();
        hidePage(oldPage);
        final int token = ++rightRefreshToken;
        if (!animate || !animationsOn()) {
            applyRight(oldPage, page, right);
            return;
        }

        // Sub-page switch: exit right blocks, swap at 130 ms, enter 30 ms later; left stays still.
        Node old = curRight;
        rightHost.setMouseTransparent(true);
        syncLeftSelection(page.sectionKey());
        exitRightBlocks(old);

        Timeline swap = new Timeline(new KeyFrame(Duration.millis(Math.max(1, Ui.aniMs(130))), e -> {
            if (token != rightRefreshToken) return;
            old.setCache(false);
            old.setCacheHint(javafx.scene.CacheHint.DEFAULT);
            applyRight(oldPage, page, right);
            right.setOpacity(0);
            rightHost.setMouseTransparent(true);
            Timeline enter = new Timeline(new KeyFrame(Duration.millis(Math.max(1, Ui.aniMs(30))), e2 -> {
                if (token != rightRefreshToken) return;
                rightRefreshAnim = null;
                setOpacitySafe(right, 1);
                rightHost.setMouseTransparent(false);
                int span = enterRight(right, pageAnimOn() && !Performance.struggling() && data.getBool("UiPageBounce", true));
                settleEnter(null, right, span);
            }));
            rightRefreshAnim = enter;
            enter.play();
        }));
        rightRefreshAnim = swap;
        swap.play();
    }

    // Run once per page
    private void hidePage(Page page) {
        if (page == null || page == lastHiddenPage) return;
        lastHiddenPage = page;
        try {
            page.onHide();
        } catch (Exception e) {
            Errors.error("页面退出处理失败", e, Errors.Behavior.NONE);
        }
    }

    // Clear minimum sizes so long text does not widen the pane
    private void constrainRight(Node right) {
        rightHost.setMinWidth(0);
        rightHost.setMinHeight(0);
        if (right instanceof javafx.scene.layout.Region rr) {
            rr.setMinWidth(0);
            rr.setMinHeight(0);
        }
    }

    private void applyRight(Page oldPage, Page page, Node right) {
        switchToken++;
        hidePage(oldPage);
        settlePage(page, right);
    }

    // Puts a new right-hand page in place and resets its animation state.
    private void settlePage(Page page, Node right) {
        currentPage = page;
        lastHiddenPage = null;
        constrainRight(right);
        rightHost.getChildren().setAll(right);
        curRight = right;
        rightHost.setOpacity(1);
        rightHost.setTranslateY(0);
        rightHost.setMouseTransparent(false);
        leftHost.setOpacity(1);
        leftHost.setMouseTransparent(false);
        if (curLeft != null) {
            curLeft.setOpacity(1);
            curLeft.setTranslateY(0);
            curLeft.setScaleX(1);
            curLeft.setScaleY(1);
            resetBlocks(curLeft);
        }
        syncLeftSelection(page.sectionKey());
        bindBackToTop(right);
        right.setOpacity(1);
        right.setTranslateY(0);
        resetBlocks(right);
        syncSubView();
        refreshHeaderTitle();
    }

    private void refreshHeaderTitle() {
        if (titleInner == null || currentPage == null || subViewActive || !titleInnerShown) return;
        String sub = subPageTitle(currentKey);
        if (sub == null || sub.equals(titleInnerLabel.getText())) return;
        switchTitleInner(sub);
    }

    private void syncLeftSelection(String key) {
        if (key == null || curLeft == null) return;
        syncLeftSelection(curLeft, key);
    }

    private static void syncLeftSelection(Node node, String key) {
        if (node instanceof Ui.ListItem item) {
            if (item.getUserData() instanceof String s) item.setSelected(s.equals(key));
            return;
        }
        if (node instanceof ScrollPane sp) {
            if (sp.getContent() != null) syncLeftSelection(sp.getContent(), key);
            return;
        }
        if (node instanceof javafx.scene.Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) syncLeftSelection(child, key);
        }
    }

    private void cancelRightRefresh() {
        if (rightRefreshAnim != null) {
            rightRefreshAnim.stop();
            rightRefreshAnim = null;
        }
        stopEnterAnims();
        rightRefreshToken++;
        if (rightHost != null) {
            rightHost.setMouseTransparent(false);
            if (curRight != null && rightHost.getChildren().size() > 1) {
                rightHost.getChildren().removeIf(n -> n != curRight);
            }
        }
        if (curRight != null) {
            curRight.setOpacity(1);
            curRight.setTranslateY(0);
            resetBlocks(curRight);
        }
    }

    public void openPage(String key, boolean animate) {
        clearRefreshLoading();
        if (pageHidden(key)) key = firstVisiblePage();
        if (Objects.equals(currentKey, key) && currentPage != null && animate) return;
        if ("download".equals(key)) Updates.checkOnDownloadPage(this);
        switch (key) {
            case "launch", "instance", "download", "link", "other" -> lastMainKey = key;
            default -> {
            }
        }
        cancelRightRefresh();
        // page swaps drop frames most often, sample a short window
        Jank.watch(2500);
        Page page;
        try {
            page = createPage(key);
        } catch (Exception e) {
            Errors.error(Lang.t("构造「") + key + Lang.t("」页面失败"), e);
            return;
        }
        String oldKey = currentKey;
        boolean samePage = currentPage != null && Objects.equals(oldKey, key);
        boolean firstShow = currentPage == null;
        currentKey = key;
        applyNav(key);
        final int token = ++switchToken;
        final Page nextPage = page;
        final String nextKey = key;
        boolean anim = animate && pageAnimOn() && pageHost != null && currentPage != null;
        if (!anim) {
            commitPage(page, key, oldKey);
            enterPage(currentPage, !samePage && !suppressPageEnter && !firstShow);
        } else {
            stopEnterAnims();
            exitPage(currentPage);
            PauseTransition swap = new PauseTransition(Duration.millis(Math.max(1, Ui.aniMs(110))));
            swap.setOnFinished(e -> {
                if (token != switchToken) return;
                commitPage(nextPage, nextKey, oldKey);
                if (curLeft != null) setOpacitySafe(curLeft, 0);
                if (curRight != null) setOpacitySafe(curRight, 0);
                leftHost.setMouseTransparent(true);
                rightHost.setMouseTransparent(true);
                PauseTransition enter = new PauseTransition(Duration.millis(Math.max(1, Ui.aniMs(30))));
                enter.setOnFinished(e2 -> {
                    if (token != switchToken) return;
                    enterPage(currentPage, !suppressPageEnter);
                });
                enter.play();
            });
            swap.play();
        }
    }

    private boolean pageHidden(String key) {
        if (key == null) return false;
        String cap = switch (key) {
            case "launch" -> "Launch";
            case "instance" -> "Instance";
            case "download" -> "Download";
            case "link" -> "Link";
            case "other" -> "Other";
            default -> "";
        };
        if (cap.isEmpty()) return false;
        if (!data.getBool("UiHidden" + cap, false)) return false;
        int visible = 0;
        for (String k : new String[]{"Launch", "Instance", "Download", "Link", "Other"}) {
            if (!data.getBool("UiHidden" + k, false)) visible++;
        }
        return visible > 0;
    }

    private String firstVisiblePage() {
        for (String key : new String[]{"launch", "instance", "download", "link", "other"}) {
            if (!pageHidden(key)) return key;
        }
        return "launch";
    }

    private void commitPage(Page page, String key, String previous) {
        try {
            if (previous != null && !previous.equals(key)) {
                Plugins.emit(LauncherEvents.PAGE_CLOSE, "page", previous, "next", key);
            }
            hidePage(currentPage);
                lastHiddenPage = null;
            applyPage(page);
            currentPage = page;
            java.util.Map<String, Object> opened = new java.util.HashMap<>();
            opened.put("page", key);
            opened.put("previous", previous == null ? "" : previous);
            Plugins.get().fire(LauncherEvents.PAGE_OPEN, opened);
        } catch (Exception e) {
            data.log("页面构建失败：" + key + " → " + e);
            Errors.error(Lang.t("打开页面「") + key + Lang.t("」失败"), e);
        } finally {
            leftHost.setOpacity(1);
            rightHost.setOpacity(1);
            leftHost.setTranslateY(0);
            rightHost.setTranslateY(0);
            leftHost.setMouseTransparent(false);
            rightHost.setMouseTransparent(false);
            pageHost.setOpacity(1);
        }
    }

    private void applyPage(Page page) {
        Node left = page.left();
        Node right = page.right();
        pageLeftWidth = Math.max(0, page.leftWidth());
        leftHost.getChildren().clear();
        rightHost.getChildren().clear();
        if (left != null) leftHost.getChildren().add(left);
        if (right != null) rightHost.getChildren().add(right);
        LangFx.localize(left);
        LangFx.localize(right);
        curLeft = left;
        curRight = right;
        pageLeftWidth = fitLeftWidth(left, pageLeftWidth);
        constrainRight(right);
        if (left instanceof javafx.scene.layout.Region lr) {
            lr.setMinWidth(0);
        }
        subViewActive = false;
        updatePageWidth();
        // getWidth lags one page before layout; use computed width for cover
        animateCover(currentLeftWidth);
        pageHost.setOpacity(1);
        bindBackToTop(right);
    }

    private static final java.util.Map<String, Double> TEXT_WIDTHS = new java.util.HashMap<>();

    private static double measureText(String value, javafx.scene.text.Font font) {
        String key = font.getName() + '|' + font.getSize() + '|' + font.getStyle() + '|' + value;
        Double cached = TEXT_WIDTHS.get(key);
        if (cached != null) return cached;
        Text probe = new Text(value);
        probe.setFont(font);
        double width = probe.getLayoutBounds().getWidth();
        if (TEXT_WIDTHS.size() > 1024) TEXT_WIDTHS.clear();
        TEXT_WIDTHS.put(key, width);
        return width;
    }

    private double fitLeftWidth(Node left, double declared) {
        if (left == null || declared <= 0 || declared > 220) return declared;
        List<Ui.ListItem> items = new ArrayList<>();
        collectListItems(left, items);
        double textWidth = 0;
        for (Ui.ListItem item : items) {
            if (item == null || item.title == null || !item.isVisible()) continue;
            String value = item.title.getText();
            if (value == null || value.isEmpty()) continue;
            textWidth = Math.max(textWidth, measureText(value, item.title.getFont()));
        }
        if (textWidth <= 0) return declared;
        double padding = 0;
        if (left instanceof Region region) {
            Insets insets = region.getInsets();
            if (insets != null) padding = insets.getLeft() + insets.getRight();
        }
        // ListItem chrome: 5 selection, 5 padding, 34 icon, 11 gaps, 22 action, 8 trailing
        double natural = Math.ceil(textWidth) + padding + 86;
        return Math.max(136, Math.min(declared, natural));
    }

    private void collectListItems(Node node, List<Ui.ListItem> out) {
        if (node == null) return;
        if (node instanceof Ui.ListItem item) {
            out.add(item);
            return;
        }
        if (node instanceof ScrollPane scroll) {
            collectListItems(scroll.getContent(), out);
            return;
        }
        if (node instanceof Pane pane) {
            for (Node child : pane.getChildren()) collectListItems(child, out);
        }
    }

    // Sidebar width shrinks with the window so the right pane is never squeezed away
    private void updatePageWidth() {
        if (leftHost == null) return;
        double stageW = stage.getWidth();
        if (stageW <= 1) stageW = DEFAULT_WINDOW_WIDTH;
        double w = subViewActive ? 0 : pageLeftWidth;
        if (w > 0) {
            double available = stageW - 340;
            w = Math.min(w, Math.max(160, available));
        }
        currentLeftWidth = w;
        leftHost.setMinWidth(w);
        leftHost.setPrefWidth(w);
        leftHost.setMaxWidth(w);
        leftHost.setVisible(w > 0);
        leftHost.setManaged(w > 0);
    }

    // KeyFrame helper: merges values sharing one timestamp so times are unique.
    private static void addFrame(java.util.TreeMap<Long, List<KeyValue>> map, long ms, KeyValue... values) {
        List<KeyValue> list = map.computeIfAbsent(Math.max(0, ms), k -> new ArrayList<>());
        java.util.Collections.addAll(list, values);
    }

    private static Timeline buildFrames(java.util.TreeMap<Long, List<KeyValue>> map) {
        List<KeyFrame> frames = new ArrayList<>();
        for (var e : map.entrySet()) {
            frames.add(new KeyFrame(Duration.millis(e.getKey()),
                    e.getValue().toArray(new KeyValue[0])));
        }
        return new Timeline(frames.toArray(new KeyFrame[0]));
    }

    // Staggered exit for left items and right content blocks.
    private void exitPage(Page page) {
        if (page == null) return;
        leftHost.setMouseTransparent(true);
        rightHost.setMouseTransparent(true);
        Node left = curLeft;
        Node right = curRight;
        if (left != null) {
            List<Node> items = sidebarAnimItems(left);
            if (!items.isEmpty()) {
                int count = items.size();
                for (int i = 0; i < count; i++) {
                    Node c = items.get(i);
                    double fromOp = c.getOpacity();
                    double fromX = c.getTranslateX();
                    long d = Ui.aniMs((int) Math.round(70.0 / count * i));
                    long dur = Math.max(1, Ui.aniMs(50));
                    var map = new java.util.TreeMap<Long, List<KeyValue>>();
                    addFrame(map, 0, new KeyValue(c.opacityProperty(), fromOp),
                            new KeyValue(c.translateXProperty(), fromX));
                    addFrame(map, d, new KeyValue(c.opacityProperty(), fromOp),
                            new KeyValue(c.translateXProperty(), fromX));
                    addFrame(map, d + dur,
                            new KeyValue(c.opacityProperty(), 0, Interpolator.LINEAR),
                            new KeyValue(c.translateXProperty(), fromX - 6, Interpolator.LINEAR));
                    trackEnter(buildFrames(map));
                }
            } else {
                java.util.TreeMap<Long, List<KeyValue>> scaleMap = new java.util.TreeMap<>();
                addFrame(scaleMap, 0, new KeyValue(left.scaleXProperty(), left.getScaleX()),
                        new KeyValue(left.scaleYProperty(), left.getScaleY()));
                addFrame(scaleMap, Math.max(1, Ui.aniMs(110)),
                        new KeyValue(left.scaleXProperty(), 0.95, Ui.EASE_IN_FLUENT_WEAK),
                        new KeyValue(left.scaleYProperty(), 0.95, Ui.EASE_IN_FLUENT_WEAK));
                trackEnter(buildFrames(scaleMap));
                java.util.TreeMap<Long, List<KeyValue>> opMap = new java.util.TreeMap<>();
                addFrame(opMap, 0, new KeyValue(left.opacityProperty(), left.getOpacity()));
                addFrame(opMap, Ui.aniMs(30), new KeyValue(left.opacityProperty(), left.getOpacity()));
                addFrame(opMap, Math.max(1, Ui.aniMs(110)), new KeyValue(left.opacityProperty(), 0, Interpolator.LINEAR));
                Timeline opTl = buildFrames(opMap);
                opTl.setOnFinished(e -> setOpacitySafe(left, 1));
                trackEnter(opTl);
            }
        }
        exitRightBlocks(right);
    }

    private void exitRightBlocks(Node right) {
        if (right == null) return;
        List<Node> blocks = pageBlocks(right);
        for (int i = 0; i < blocks.size(); i++) {
            Node c = blocks.get(i);
            double fromOp = c.getOpacity();
            double fromY = c.getTranslateY();
            long d = Ui.aniMs(15 * Math.min(i, 4));
            long dur = Math.max(1, Ui.aniMs(70));
            var map = new java.util.TreeMap<Long, List<KeyValue>>();
            addFrame(map, 0, new KeyValue(c.opacityProperty(), fromOp),
                    new KeyValue(c.translateYProperty(), fromY));
            addFrame(map, d, new KeyValue(c.opacityProperty(), fromOp),
                    new KeyValue(c.translateYProperty(), fromY));
            addFrame(map, d + dur,
                    new KeyValue(c.opacityProperty(), 0, Interpolator.LINEAR),
                    new KeyValue(c.translateYProperty(), fromY - 6, Interpolator.LINEAR));
            Timeline tl = buildFrames(map);
            trackEnter(tl);
        }
    }

    private void enterPage(Page page, boolean animate) {
        if (page == null) return;
        stopEnterAnims();
        if (enterSettle != null) {
            enterSettle.stop();
            enterSettle = null;
        }
        boolean on = animate && pageAnimOn() && !Performance.struggling()
                && data.getBool("UiPageBounce", true);
        Node left = curLeft;
        Node right = curRight;
        resetBlocks(left);
        resetBlocks(right);
        int leftMs = enterLeft(left, on);
        int rightMs = enterRight(right, on);
        leftHost.setMouseTransparent(false);
        rightHost.setMouseTransparent(false);
        if (on) settleEnter(left, right, Math.max(leftMs, rightMs));
    }

    // Content entrance timing parameters.
    private static final int BLOCK_STAGGER_MS = 25;
    private static final int BLOCK_ANIM_MS = 350;
    private static final int BLOCK_FADE_MS = 100;
    private static final int BLOCK_LIMIT = 24;
    private static final double BLOCK_RISE = 16;
    private static final String REST_OPACITY = "tcl.blockRestOpacity";

    private List<Node> sidebarAnimItems(Node root) {
        List<Node> all = new ArrayList<>();
        collectSidebarItems(root, all);
        boolean hasListItem = false;
        for (Node n : all) {
            if (n instanceof Ui.ListItem) {
                hasListItem = true;
                break;
            }
        }
        return hasListItem ? all : new ArrayList<>();
    }

    private void collectSidebarItems(Node node, List<Node> out) {
        if (node == null || !node.isVisible()) return;
        if (node instanceof Ui.ListItem) {
            out.add(node);
            return;
        }
        if (node instanceof Label l) {
            if (l.getText() != null && !l.getText().isEmpty()) out.add(node);
            return;
        }
        if (node instanceof ScrollPane sp) {
            collectSidebarItems(sp.getContent(), out);
            return;
        }
        if (node instanceof javafx.scene.layout.Pane p) {
            for (Node child : p.getChildren()) collectSidebarItems(child, out);
        }
    }

    // Staggered left item entrance; returns total span in ms.
    private int enterLeft(Node left, boolean animate) {
        if (left == null) return 0;
        left.setTranslateX(0);
        left.setTranslateY(0);
        left.setScaleX(1);
        left.setScaleY(1);
        left.setCache(false);
        List<Node> items = sidebarAnimItems(left);
        if (!animate) {
            setOpacitySafe(left, 1);
            resetBlocks(left);
            return 0;
        }
        if (items.isEmpty()) {
            setOpacitySafe(left, 0);
            left.setScaleX(0.96);
            left.setScaleY(0.96);
            java.util.TreeMap<Long, List<KeyValue>> map = new java.util.TreeMap<>();
            addFrame(map, 0, new KeyValue(left.opacityProperty(), 0),
                    new KeyValue(left.scaleXProperty(), 0.96),
                    new KeyValue(left.scaleYProperty(), 0.96));
            addFrame(map, Math.max(1, Ui.aniMs(100)),
                    new KeyValue(left.opacityProperty(), 1, Interpolator.LINEAR));
            addFrame(map, Math.max(1, Ui.aniMs(400)),
                    new KeyValue(left.scaleXProperty(), 1, Ui.EASE_OUT_BACK),
                    new KeyValue(left.scaleYProperty(), 1, Ui.EASE_OUT_BACK));
            trackEnter(buildFrames(map));
            return Ui.aniMs(400);
        }
        setOpacitySafe(left, 1);
        int delay = 0;
        int lastEnd = 0;
        for (int id = 0; id < items.size(); id++) {
            Node c = items.get(id);
            boolean boundOpacity = c.opacityProperty().isBound();
            double rest = 1;
            if (!boundOpacity) {
                Object saved = c.getProperties().remove(REST_OPACITY);
                rest = saved instanceof Double d ? d : c.getOpacity();
                c.getProperties().put(REST_OPACITY, rest);
            }
            long d = Ui.aniMs(delay);
            long fade = Math.max(1, Ui.aniMs(100));
            long move = Math.max(1, Ui.aniMs(300));
            long restoreHover = d + Ui.aniMs(280);
            if (c instanceof Ui.ListItem li) li.setHoverAnimEnabled(false);
            setOpacitySafe(c, 0);
            c.setTranslateX(-25);
            var map = new java.util.TreeMap<Long, List<KeyValue>>();
            addFrame(map, 0, new KeyValue(c.opacityProperty(), 0),
                    new KeyValue(c.translateXProperty(), -25));
            addFrame(map, d, new KeyValue(c.opacityProperty(), 0),
                    new KeyValue(c.translateXProperty(), -25));
            addFrame(map, d + fade, new KeyValue(c.opacityProperty(), rest, Ui.EASE_OUT_FLUENT_WEAK));
            addFrame(map, d + move, new KeyValue(c.translateXProperty(), 0, Ui.LEFT_ITEM_ENTER_CURVE));
            trackEnter(buildFrames(map));
            if (c instanceof Ui.ListItem li) {
                Timeline hover = new Timeline(new KeyFrame(Duration.millis(restoreHover), e -> {
                    if (li.getScene() != null) li.setHoverAnimEnabled(true);
                }));
                trackEnter(hover);
            }
            lastEnd = Math.max(lastEnd, (int) Math.max(d + move, restoreHover));
            delay += Math.max(15 - id, 7) * 2;
        }
        return lastEnd;
    }

    private int enterRight(Node right, boolean animate) {
        if (right == null) return 0;
        setOpacitySafe(right, 1);
        right.setTranslateY(0);
        right.setCache(false);
        List<Node> blocks = pageBlocks(right);
        int lastEnd = 0;
        for (int i = 0; i < blocks.size(); i++) {
            Node c = blocks.get(i);
            boolean boundOpacity = c.opacityProperty().isBound();
            double rest = 1;
            if (!boundOpacity) {
                Object saved = c.getProperties().remove(REST_OPACITY);
                rest = saved instanceof Double d ? d : c.getOpacity();
                c.getProperties().put(REST_OPACITY, rest);
            }
            if (!animate || boundOpacity) {
                if (!boundOpacity) setOpacitySafe(c, rest);
                c.setTranslateY(0);
                continue;
            }
            long d = Ui.aniMs(Math.min(i, 10) * BLOCK_STAGGER_MS);
            long fade = Math.max(1, Ui.aniMs(BLOCK_FADE_MS));
            long move = Math.max(1, Ui.aniMs(BLOCK_ANIM_MS));
            setOpacitySafe(c, 0);
            c.setTranslateY(-BLOCK_RISE);
            var map = new java.util.TreeMap<Long, List<KeyValue>>();
            addFrame(map, 0, new KeyValue(c.opacityProperty(), 0),
                    new KeyValue(c.translateYProperty(), -BLOCK_RISE));
            addFrame(map, d, new KeyValue(c.opacityProperty(), 0),
                    new KeyValue(c.translateYProperty(), -BLOCK_RISE));
            addFrame(map, d + fade, new KeyValue(c.opacityProperty(), rest, Ui.EASE_OUT_FLUENT_WEAK));
            addFrame(map, d + move, new KeyValue(c.translateYProperty(), 0, Ui.RIGHT_ITEM_ENTER_CURVE));
            Timeline tl = buildFrames(map);
            trackEnter(tl);
            lastEnd = Math.max(lastEnd, (int) (d + move));
        }
        return lastEnd;
    }

    private void resetBlocks(Node root) {
        if (root == null) return;
        for (Node c : pageBlocks(root)) {
            if (!c.opacityProperty().isBound()) {
                Object rest = c.getProperties().remove(REST_OPACITY);
                if (rest instanceof Double d) setOpacitySafe(c, d);
            }
            c.setTranslateY(0);
        }
        for (Node c : sidebarAnimItems(root)) {
            if (!c.opacityProperty().isBound()) {
                Object rest = c.getProperties().remove(REST_OPACITY);
                if (rest instanceof Double d) setOpacitySafe(c, d);
            }
            c.setTranslateX(0);
            if (c instanceof Ui.ListItem li) li.setHoverAnimEnabled(true);
        }
    }

    // Collect leaf blocks by descending through wrappers; cards and controls become blocks
    private List<Node> pageBlocks(Node root) {
        List<Node> out = new ArrayList<>();
        collectBlocks(root, out, 0);
        return out;
    }

    private void collectBlocks(Node node, List<Node> out, int depth) {
        if (node == null || out.size() >= BLOCK_LIMIT || depth > 8) return;
        if (!node.isVisible() || !node.isManaged()) return;
        if (node instanceof ScrollPane sp) {
            collectBlocks(sp.getContent(), out, depth + 1);
            return;
        }
        if (!(node instanceof javafx.scene.layout.Pane pane) || isWidget(node)) {
            if (!(node instanceof javafx.scene.shape.Shape)
                    && !(node instanceof javafx.scene.canvas.Canvas)) {
                out.add(node);
            }
            return;
        }
        List<Node> kids = pane.getChildren();
        if (kids.size() == 1) {
            collectBlocks(kids.get(0), out, depth + 1);
            return;
        }
        for (Node child : kids) {
            if (out.size() >= BLOCK_LIMIT) return;
            collectBlocks(child, out, depth + 1);
        }
    }

    private static boolean isWidget(Node node) {
        return node instanceof Ui.Card || node instanceof Ui.ListItem
                || node instanceof Ui.Check || node instanceof Ui.RadioBox
                || node instanceof Ui.SliderBar || node instanceof Ui.SearchBox
                || node instanceof Ui.LoadCard
                || node instanceof javafx.scene.control.Control;
    }

    private void bindBackToTop(Node right) {
        if (scrollListener != null && currentScroll != null) {
            currentScroll.vvalueProperty().removeListener(scrollListener);
            scrollListener = null;
        }
        currentScroll = findScroll(right);
        if (currentScroll != null) {
            scrollListener = (o, a, b) -> {
                if (btnExtraTop != null && btnExtraTop.isVisible() != (currentScroll.getVvalue() > 0.03)) {
                    updateExtras();
                }
            };
            currentScroll.vvalueProperty().addListener(scrollListener);
        }
    }

    private ScrollPane findScroll(Node node) {
        if (node instanceof ScrollPane sp) return sp;
        if (node instanceof javafx.scene.Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                ScrollPane found = findScroll(child);
                if (found != null) return found;
            }
        }
        return null;
    }

    // Opacity is bound; skip direct writes
    private static void setOpacitySafe(Node node, double value) {
        if (node == null || node.opacityProperty().isBound()) return;
        node.setOpacity(value);
    }

    private void animateCover(double target) {
        if (cover == null) return;
        double from = cover.getWidth();
        if (Math.abs(from - target) < 0.5) return;
        if (!animationsOn()) {
            cover.setWidth(target);
            return;
        }
        Timeline t = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(cover.widthProperty(), from)),
                new KeyFrame(Duration.millis(Math.max(1, Ui.aniMs(180))),
                        new KeyValue(cover.widthProperty(), target, Ui.EASE_OUT_FLUENT_EXTRA)));
        t.play();
    }

    private boolean animationsOn() {
        return !Performance.lowEnd() && data.getInt("UiAnimSpeed", 100) > 0;
    }

    // Page transitions follow the user animation setting and stay enabled in low-memory mode
    private boolean pageAnimOn() {
        return data.getInt("UiAnimSpeed", 100) > 0;
    }

    private void stopEnterAnims() {
        for (Timeline t : enterAnims) t.stop();
        enterAnims.clear();
    }

    // keep entrance timelines strongly referenced
    private void trackEnter(Timeline tl) {
        enterAnims.removeIf(t -> t.getStatus() == javafx.animation.Animation.Status.STOPPED);
        enterAnims.add(tl);
        tl.play();
    }

    // snap layout to final state after entrance
    private void settleEnter(Node left, Node right, int spanMs) {
        if (enterSettle != null) enterSettle.stop();
        enterSettle = new PauseTransition(Duration.millis(Math.max(1, spanMs + 60)));
        enterSettle.setOnFinished(e -> {
            enterSettle = null;
            enterAnims.clear();
            for (Node n : new Node[]{left, right}) {
                if (n == null) continue;
                setOpacitySafe(n, 1);
                n.setTranslateX(0);
                n.setTranslateY(0);
                n.setScaleX(1);
                n.setScaleY(1);
                n.setCache(false);
                resetBlocks(n);
            }
        });
        enterSettle.play();
    }

    private void applyNav(String key) {
        subViewActive = false;
        String sub = subPageTitle(key);
        if (sub != null) {
            switchTitleInner(sub);
            return;
        }
        hideTitleInner();
        applyNavHighlight(key);
    }

    private void applyNavHighlight(String key) {
        String nav = switch (key) {
            case "instance", "instanceSetup", "versions" -> "instance";
            case "resourceDetail" -> "download";
            case "setup" -> "launch";
            case "tasks" -> "";
            default -> key;
        };
        for (NavTab tab : navTabs) {
            tab.setChecked(Objects.equals(tab.getUserData(), nav));
        }
    }

    // A main page can host a focused sub-view; show the same back arrow and full width as a sub-page.
    public void syncSubView() {
        if (titleInner == null || currentPage == null) return;
        String title = currentPage.subViewTitle();
        boolean active = title != null && !title.isEmpty();
        if (active) switchTitleInner(title);
        else if (subViewActive) {
            hideTitleInner();
            applyNavHighlight(currentKey);
        }
        subViewActive = active;
        updatePageWidth();
        animateCover(currentLeftWidth);
    }

    private String subPageTitle(String key) {
        switch (key) {
            case "account":
                return Lang.t("账户管理");
            case "setup":
                return Lang.t("设置");
            case "tasks":
                return Lang.t("任务管理");
            case "versions":
                return Lang.t("版本选择");
            case "instanceSetup": {
                String sec = data.instanceSection;
                if ("savesinfo".equals(sec) || "savesdatapack".equals(sec)) {
                    String world = data.savesCurrentTitle;
                    return world == null || world.trim().isEmpty()
                            ? Lang.t("存档") : Lang.tf("存档 - %s", world);
                }
                Data.Instance ins = data.instance();
                return Lang.tf("版本设置 - %s", ins == null ? Lang.t("未知版本") : ins.name);
            }
            case "resourceDetail": {
                ResourceInfo ri = pendingResource;
                if (ri == null || ri.name == null || ri.name.isEmpty()) return Lang.t("资源详情");
                return ri.name;
            }
            default:
                return null;
        }
    }

    private Timeline titleBarAnim;
    private boolean titleInnerShown;

    private void switchTitleInner(String text) {
        if (titleInner == null) return;
        if (titleBarAnim != null) titleBarAnim.stop();
        navBox.setMouseTransparent(true);
        leftGroup.setMouseTransparent(true);
        titleInner.setMouseTransparent(false);
        if (titleInnerShown && pageAnimOn() && !Performance.struggling()) {
            long swapMs = Math.max(1, Ui.aniMs(130));
            Timeline t = new Timeline(
                    new KeyFrame(Duration.ZERO, new KeyValue(titleInnerLabel.opacityProperty(), titleInnerLabel.getOpacity())),
                    new KeyFrame(Duration.millis(swapMs), e -> titleInnerLabel.setText(text),
                            new KeyValue(titleInnerLabel.opacityProperty(), 0, Interpolator.LINEAR)),
                    new KeyFrame(Duration.millis(swapMs + Math.max(1, Ui.aniMs(150))),
                            new KeyValue(titleInnerLabel.opacityProperty(), 1, Interpolator.LINEAR)));
            titleBarAnim = t;
            t.setOnFinished(e -> titleBarAnim = null);
            t.play();
            return;
        }
        titleInnerShown = true;
        titleInnerLabel.setText(text);
        titleInnerLabel.setOpacity(1);
        titleInner.setOpacity(0);
        titleInner.setTranslateX(-16);
        navBox.setOpacity(1);
        leftGroup.setOpacity(1);
        navBox.setTranslateX(0);
        leftGroup.setTranslateX(0);
        long navDur = Math.max(1, Ui.aniMs(150));
        var map = new java.util.TreeMap<Long, List<KeyValue>>();
        addFrame(map, 0,
                new KeyValue(titleInner.opacityProperty(), 0),
                new KeyValue(titleInner.translateXProperty(), -16),
                new KeyValue(navBox.opacityProperty(), 1),
                new KeyValue(leftGroup.opacityProperty(), 1),
                new KeyValue(navBox.translateXProperty(), 0),
                new KeyValue(leftGroup.translateXProperty(), 0));
        addFrame(map, navDur,
                new KeyValue(navBox.opacityProperty(), 0, Interpolator.LINEAR),
                new KeyValue(leftGroup.opacityProperty(), 0, Interpolator.LINEAR),
                new KeyValue(navBox.translateXProperty(), 12, Ui.EASE_IN_FLUENT_WEAK),
                new KeyValue(leftGroup.translateXProperty(), 12, Ui.EASE_IN_FLUENT_WEAK));
        addFrame(map, Ui.aniMs(200),
                new KeyValue(titleInner.opacityProperty(), 0),
                new KeyValue(titleInner.translateXProperty(), -16));
        addFrame(map, Math.max(Ui.aniMs(350), Ui.aniMs(200) + navDur),
                new KeyValue(titleInner.opacityProperty(), 1, Interpolator.LINEAR));
        addFrame(map, Math.max(1, Ui.aniMs(550)),
                new KeyValue(titleInner.translateXProperty(), 0, Ui.EASE_OUT_BACK_MIDDLE));
        Timeline t = buildFrames(map);
        titleBarAnim = t;
        t.setOnFinished(e -> titleBarAnim = null);
        t.play();
    }

    private void hideTitleInner() {
        if (titleInner == null || !titleInnerShown) return;
        titleInnerShown = false;
        if (titleBarAnim != null) titleBarAnim.stop();
        titleInnerLabel.setOpacity(1);
        if (!pageAnimOn() || Performance.struggling()) {
            titleInner.setOpacity(0);
            titleInner.setTranslateX(0);
            navBox.setOpacity(1);
            leftGroup.setOpacity(1);
            navBox.setTranslateX(0);
            leftGroup.setTranslateX(0);
            navBox.setMouseTransparent(false);
            leftGroup.setMouseTransparent(false);
            titleInner.setMouseTransparent(true);
            return;
        }
        titleInner.setMouseTransparent(true);
        double inOp = titleInner.getOpacity();
        double inX = titleInner.getTranslateX();
        double navOp = navBox.getOpacity();
        double navX = navBox.getTranslateX();
        long innerDur = Math.max(1, Ui.aniMs(150));
        var map = new java.util.TreeMap<Long, List<KeyValue>>();
        addFrame(map, 0,
                new KeyValue(titleInner.opacityProperty(), inOp),
                new KeyValue(titleInner.translateXProperty(), inX),
                new KeyValue(navBox.opacityProperty(), navOp),
                new KeyValue(leftGroup.opacityProperty(), navOp),
                new KeyValue(navBox.translateXProperty(), navX),
                new KeyValue(leftGroup.translateXProperty(), navX));
        addFrame(map, innerDur,
                new KeyValue(titleInner.opacityProperty(), 0, Interpolator.LINEAR),
                new KeyValue(titleInner.translateXProperty(), -18, Ui.EASE_IN_FLUENT));
        addFrame(map, Ui.aniMs(200),
                new KeyValue(titleInner.opacityProperty(), 0),
                new KeyValue(titleInner.translateXProperty(), -18),
                new KeyValue(navBox.opacityProperty(), navOp),
                new KeyValue(leftGroup.opacityProperty(), navOp),
                new KeyValue(navBox.translateXProperty(), navX),
                new KeyValue(leftGroup.translateXProperty(), navX));
        addFrame(map, Math.max(innerDur, Ui.aniMs(350)),
                new KeyValue(navBox.opacityProperty(), 1, Interpolator.LINEAR),
                new KeyValue(leftGroup.opacityProperty(), 1, Interpolator.LINEAR));
        addFrame(map, Math.max(1, Ui.aniMs(550)),
                new KeyValue(navBox.translateXProperty(), 0, Ui.EASE_OUT_BACK),
                new KeyValue(leftGroup.translateXProperty(), 0, Ui.EASE_OUT_BACK));
        Timeline t = buildFrames(map);
        t.setOnFinished(e -> {
            titleBarAnim = null;
            navBox.setMouseTransparent(false);
            leftGroup.setMouseTransparent(false);
            navBox.setTranslateX(0);
            leftGroup.setTranslateX(0);
        });
        titleBarAnim = t;
        t.play();
    }

    private void pageBack() {
        if (currentPage != null && currentPage.handleBack()) return;
        if (subViewActive && currentPage instanceof PageDownload dl) {
            dl.exitSelectPage();
            return;
        }
        String back = lastMainKey;
        openPage(back == null || back.isEmpty() ? "launch" : back, true);
    }

    // Entry start state: fully transparent, tilted -4 degrees, shifted down 60 px.
    public void prepareIntro() {
        if (isSoftwareRendering()) {
            root.setOpacity(baseOpacity);
            frame.setRotate(0);
            frame.setTranslateY(0);
            frame.setScaleX(1);
            frame.setScaleY(1);
            return;
        }
        introPrepared = true;
        introRunning = true;
        frame.setRotate(-4);
        frame.setTranslateY(60);
        frame.setScaleX(1);
        frame.setScaleY(1);
        frame.setOpacity(1);
        root.setOpacity(0);
    }

    // Show the prepared window; the entry animation starts once the window is actually on screen.
    public void revealMain() {
        if (stage.isShowing()) {
            if (introPrepared) playIntro();
            return;
        }
        revealPending = true;
        stage.show();
    }

    // Weak back-out: p = 2, 1 - (1 - t)^p * cos(1.5 * pi * t).
    private static final Interpolator EASE_OUT_BACK_WEAK = new Interpolator() {
        @Override
        protected double curve(double t) {
            double x = Math.max(0, Math.min(1, t));
            double u = 1 - x;
            return 1 - u * u * Math.cos(1.5 * Math.PI * x);
        }
    };

    public void playIntro() {
        if (!introPrepared) return;
        if (Performance.lowEnd()) {
            // Under software rendering, window scaling and rotation repaint the whole window; jump to the final state
            frame.setTranslateY(0);
            frame.setRotate(0);
            frame.setScaleX(1);
            frame.setScaleY(1);
            root.setOpacity(baseOpacity);
            introRunning = false;
            introPrepared = false;
            if (pendingAccentRebuild && !closing) {
                pendingAccentRebuild = false;
                rebuildUi();
            }
            return;
        }
        // After a 100 ms delay: opacity 250 ms linear, rotation 500 ms and translation 600 ms back-out.
        Timeline move = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(frame.translateYProperty(), 60),
                        new KeyValue(frame.rotateProperty(), -4),
                        new KeyValue(root.opacityProperty(), 0)),
                new KeyFrame(Duration.millis(100),
                        new KeyValue(frame.translateYProperty(), 60),
                        new KeyValue(frame.rotateProperty(), -4),
                        new KeyValue(root.opacityProperty(), 0)),
                new KeyFrame(Duration.millis(350),
                        new KeyValue(root.opacityProperty(), baseOpacity, Interpolator.LINEAR)),
                new KeyFrame(Duration.millis(600),
                        new KeyValue(frame.rotateProperty(), 0, EASE_OUT_BACK_WEAK)),
                new KeyFrame(Duration.millis(700),
                        new KeyValue(frame.translateYProperty(), 0, EASE_OUT_BACK_WEAK)));
        move.setOnFinished(e -> {
            introRunning = false;
            introPrepared = false;
            if (pendingAccentRebuild && !closing) {
                pendingAccentRebuild = false;
                rebuildUi();
            }
        });
        move.play();
    }

    private static boolean isSoftwareRendering() {
        try {
            Class<?> cls = Class.forName("com.sun.prism.GraphicsPipeline");
            Object pipeline = cls.getMethod("getPipeline").invoke(null);
            if (pipeline != null) {
                String name = pipeline.getClass().getName().toLowerCase(java.util.Locale.ROOT);
                if (name.contains(".sw.") || name.endsWith("swpipeline")) return true;
            }
        } catch (Throwable ignored) {
        }
        return "sw".equalsIgnoreCase(System.getProperty("prism.order", ""));
    }

    public void toast(String title, String message) {
        toast(title, message, 0);
    }

    private static final class ActiveToast {
        final VBox stack;
        final javafx.scene.transform.Scale barScale;
        final String title;
        final String message;
        final int totalMs;
        javafx.animation.Timeline life;
        javafx.animation.Timeline entry;
        Runnable expire;
        boolean dismissed = false;
        boolean hovering = false;
        boolean dragging = false;
        boolean paused = false;

        ActiveToast(VBox stack, javafx.scene.transform.Scale barScale,
                    String title, String message, int totalMs) {
            this.stack = stack;
            this.barScale = barScale;
            this.title = title;
            this.message = message == null ? "" : message;
            this.totalMs = totalMs;
        }

        double remainingMs() {
            if (life == null) return totalMs;
            return Math.max(0, totalMs - life.getCurrentTime().toMillis());
        }

        boolean containsScenePoint(double sceneX, double sceneY) {
            if (stack.getScene() == null) return false;
            javafx.geometry.Bounds bounds = stack.localToScene(stack.getBoundsInLocal());
            return bounds != null && bounds.contains(sceneX, sceneY);
        }

        void startLife() {
            if (dismissed) return;
            if (life == null) {
                life = new javafx.animation.Timeline(new javafx.animation.KeyFrame(
                        javafx.util.Duration.millis(totalMs),
                        new javafx.animation.KeyValue(barScale.xProperty(), 0, Interpolator.LINEAR)));
                life.setOnFinished(e -> {
                    if (!dismissed && expire != null) expire.run();
                });
            }
            barScale.setX(1);
            paused = false;
            life.playFromStart();
        }

        void pauseProgress() {
            if (paused || dismissed) return;
            paused = true;
            if (life != null) life.pause();
        }

        void resumeProgress() {
            if (!paused || dismissed) return;
            paused = false;
            if (life == null) return;
            if (life.getStatus() == javafx.animation.Animation.Status.STOPPED) life.playFromStart();
            else life.play();
        }

        void dismiss() {
            if (dismissed) return;
            dismissed = true;
            if (entry != null) entry.stop();
            if (life != null) life.stop();
        }
    }

    private static final double TOAST_DRAG_DEADZONE = 8;
    private static final double TOAST_DISMISS_THRESHOLD_MIN = 80;
    private static final double TOAST_DISMISS_THRESHOLD_RATIO = 0.35;
    private static final double TOAST_DRAG_OPACITY_FLOOR = 0.5;
    private static final double TOAST_MIN_REMAINING_MS = 300;
    private static final int TOAST_RETURN_MS = 150;

    public void toast(String rawTitle, String rawMessage, int type) {
        final String title = Lang.t(rawTitle);
        final String message = Lang.t(rawMessage == null ? "" : rawMessage);
        // Switch back to the FX thread when called in the background
        try {
            if (!javafx.application.Platform.isFxApplicationThread()) {
                javafx.application.Platform.runLater(() -> toast(rawTitle, rawMessage, type));
                return;
            }
        } catch (Throwable t) {
            // Toolkit not ready; Errors already logged the failure
            return;
        }
        // toastList created in buildBody; plugin/startup calls can arrive earlier
        if (toastList == null) {
            data.log(title + (message.isEmpty() ? "" : "：" + message));
            return;
        }
        if (toastLayer != null && toastLayer.getParent() instanceof javafx.scene.layout.Pane pane
                && !pane.getChildren().isEmpty()
                && pane.getChildren().get(pane.getChildren().size() - 1) != toastLayer) {
            toastLayer.toFront();
        }
        for (javafx.scene.Node n : toastList.getChildren()) {
            ActiveToast at = (ActiveToast) n.getProperties().get("toast");
            if (at != null && !at.dismissed && at.title.equals(title) && at.message.equals(message == null ? "" : message)) {
                emphasizeToast(at);
                return;
            }
        }
        // watchdog only runs while toasts exist
        if (toastWatchdog == null) startToastWatchdog();
        HBox card = new HBox(9);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setPadding(new Insets(9, 12, 9, 12));
        double toastMax = toastMaxWidth();
        card.setMaxWidth(toastMax);
        Color c;
        String icon;
        switch (type) {
            // 1 green, 2 orange warning, 3 red error, default accent
            case 1 -> {
                c = Theme.green;
                icon = "circle-check";
            }
            case 2 -> {
                c = Theme.orange;
                icon = "triangle-alert";
            }
            case 3 -> {
                c = Theme.red;
                icon = "circle-minus";
            }
            default -> {
                c = Theme.accent;
                icon = "circle-help";
            }
        }
        card.setBackground(Ui.fill(Theme.popoverBg(), 8));
        card.setBorder(new Border(new BorderStroke(Theme.gray6,
                BorderStrokeStyle.SOLID, new CornerRadii(8),
                new BorderWidths(1))));
        card.setEffect(Theme.shadow(14, 3, 0.16, Theme.text));
        StackPane iconBox = new StackPane(Theme.icon(icon, 18, c));
        iconBox.setMinSize(22, 22);
        iconBox.setMaxSize(22, 22);
        VBox texts = new VBox(2);
        texts.setMinWidth(0);
        texts.setMaxWidth(Math.max(100, toastMax - 76));
        Label t = Ui.bold(title, 12.5, Theme.gray1);
        t.setMinWidth(0);
        Label m = Ui.label(message == null ? "" : message, 11.5, Theme.gray2);
        m.setWrapText(true);
        m.setMinWidth(0);
        m.setMaxWidth(Math.max(100, toastMax - 76));
        boolean hasMessage = message != null && !message.isBlank();
        m.setVisible(hasMessage);
        m.setManaged(hasMessage);
        texts.getChildren().addAll(t, m);
        HBox.setHgrow(texts, Priority.ALWAYS);
        StackPane close = Ui.iconButton("x", 20, 12, null, null);
        card.getChildren().addAll(iconBox, texts, close);
        Region progress = new Region();
        progress.setMinHeight(2);
        progress.setPrefHeight(2);
        progress.setMaxHeight(2);
        progress.setMaxWidth(Double.MAX_VALUE);
        progress.setBackground(Ui.fill(c, 1));
        javafx.scene.transform.Scale barScale = new javafx.scene.transform.Scale(1, 1, 0, 0);
        progress.getTransforms().add(barScale);
        HBox progressTrack = new HBox(progress);
        HBox.setHgrow(progress, Priority.ALWAYS);
        progressTrack.setAlignment(Pos.CENTER_LEFT);
        progressTrack.setMinHeight(2);
        progressTrack.setMaxHeight(2);
        progressTrack.setMaxWidth(Double.MAX_VALUE);
        progressTrack.setMouseTransparent(true);
        progressTrack.setBackground(Ui.fill(Theme.gray6, 1));
        // the bar sits inside the rounded card, so it cannot square off a corner
        StackPane body = new StackPane(card, progressTrack);
        StackPane.setAlignment(progressTrack, Pos.BOTTOM_LEFT);
        StackPane.setMargin(progressTrack, new Insets(0, 8, 3, 8));
        VBox stack = new VBox(body);
        stack.getProperties().put("card", card);
        stack.setMaxWidth(toastMax);
        stack.setOpacity(0);
        stack.setTranslateX(28);
        // Keep toasts visible when aniMs is 0
        int duration = 800 + Math.max(5, Math.min(23, (message == null ? 0 : message.length() + title.length())) * 180);
        ActiveToast at = new ActiveToast(stack, barScale, title, message, duration);
        at.expire = () -> dismissToast(stack);
        stack.getProperties().put("toast", at);
        close.getProperties().put("toastClose", Boolean.TRUE);
        close.setOnMouseClicked(e -> {
            at.dismiss();
            dismissToast(stack);
        });
        stack.addEventHandler(MouseEvent.MOUSE_ENTERED, e -> {
            at.hovering = true;
            at.pauseProgress();
        });
        stack.addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
            // child transitions also bubble MOUSE_EXITED; only whole-toast exit counts
            if (e.getTarget() != stack) return;
            at.hovering = false;
            at.resumeProgress();
        });
        // retry until toastList joins the scene, give up after ~7 s instead of polling forever
        int[] tries = {0};
        Runnable[] addRef = new Runnable[1];
        addRef[0] = () -> {
            if (toastList.getScene() == null) {
                if (++tries[0] > 60) return;
                javafx.animation.PauseTransition retry = new PauseTransition(Duration.millis(120));
                retry.setOnFinished(e -> addRef[0].run());
                retry.play();
                return;
            }
            toastList.getChildren().add(stack);
            if (toastWatchdog == null) startToastWatchdog();
            at.startLife();
            while (toastList.getChildren().size() > 4) {
                javafx.scene.Node oldest = toastList.getChildren().remove(0);
                ActiveToast old = (ActiveToast) oldest.getProperties().get("toast");
                if (old != null) old.dismiss();
            }
            javafx.animation.Timeline in = new javafx.animation.Timeline(
                    new KeyFrame(Duration.ZERO,
                            new KeyValue(stack.opacityProperty(), 0),
                            new KeyValue(stack.translateXProperty(), 28)),
                    new KeyFrame(Duration.millis(260),
                            new KeyValue(stack.opacityProperty(), 1),
                            new KeyValue(stack.translateXProperty(), 0, Ui.EASE_OUT_FLUENT)));
            at.entry = in;
            in.play();
        };
        addRef[0].run();
        installToastDrag(card, stack, at, close);
    }

    private double toastMaxWidth() {
        double host = body != null && body.getWidth() > 1 ? body.getWidth()
                : (stage.getScene() != null ? stage.getScene().getWidth() : DEFAULT_WINDOW_WIDTH);
        return Math.max(200, Math.min(420, host - 56));
    }

    private void updateToastWidths() {
        if (toastList == null) return;
        double max = toastMaxWidth();
        double textMax = Math.max(100, max - 76);
        for (Node n : toastList.getChildren()) {
            if (!(n instanceof VBox stack)) continue;
            stack.setMaxWidth(max);
            if (!(stack.getProperties().get("card") instanceof HBox card)) continue;
            card.setMaxWidth(max);
            for (Node c : card.getChildren()) {
                if (c instanceof VBox texts) {
                    texts.setMaxWidth(Math.max(100, max - 76));
                    if (texts.getChildren().size() > 1
                            && texts.getChildren().get(1) instanceof Label message) {
                        message.setMaxWidth(textMax);
                    }
                }
            }
        }
    }

    // resume on pointer move, clicks elsewhere, focus loss; MOUSE_EXITED alone is unreliable
    private void installToastHoverGuard(Scene scene) {
        scene.addEventFilter(MouseEvent.MOUSE_MOVED, e -> syncToastHover(e.getSceneX(), e.getSceneY()));
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> syncToastHover(e.getSceneX(), e.getSceneY()));
        stage.focusedProperty().addListener((o, a, focused) -> {
            if (!focused) releaseToastHover();
        });
    }

    private void syncToastHover(double sceneX, double sceneY) {
        if (toastList == null) return;
        for (javafx.scene.Node n : toastList.getChildren()) {
            ActiveToast at = (ActiveToast) n.getProperties().get("toast");
            if (at == null || at.dismissed || at.dragging) continue;
            boolean inside = at.containsScenePoint(sceneX, sceneY);
            at.hovering = inside;
            if (inside) at.pauseProgress();
            else at.resumeProgress();
        }
    }

    private void releaseToastHover() {
        if (toastList == null) return;
        for (javafx.scene.Node n : toastList.getChildren()) {
            ActiveToast at = (ActiveToast) n.getProperties().get("toast");
            if (at == null || at.dismissed) continue;
            at.hovering = false;
            at.resumeProgress();
        }
    }

    private void startToastWatchdog() {
        if (toastWatchdog != null) toastWatchdog.stop();
        toastWatchdog = new javafx.animation.Timeline(
                new javafx.animation.KeyFrame(Duration.seconds(1), e -> sweepToasts()));
        toastWatchdog.setCycleCount(javafx.animation.Animation.INDEFINITE);
        toastWatchdog.play();
    }

    private void sweepToasts() {
        if (toastList == null) return;
        for (javafx.scene.Node n : new java.util.ArrayList<>(toastList.getChildren())) {
            ActiveToast at = (ActiveToast) n.getProperties().get("toast");
            if (at == null || at.dismissed) continue;
            if (at.dragging) continue;
            if (at.paused) {
                // paused toast must not survive focus loss or missed hover transition
                if (!stage.isFocused() || !at.hovering) at.resumeProgress();
                continue;
            }
            if (at.remainingMs() <= 0) dismissToast(n);
        }
        // no toast left, stop the 1 Hz timer until the next one
        if (toastWatchdog != null && toastList.getChildren().isEmpty()) {
            toastWatchdog.stop();
            toastWatchdog = null;
        }
    }

    private void emphasizeToast(ActiveToast at) {
        at.stack.toFront();
        at.pauseProgress();
        at.stack.setOpacity(1);
        at.stack.setTranslateX(0);
        javafx.animation.Timeline wobble = new javafx.animation.Timeline(
                new KeyFrame(Duration.millis(0), new KeyValue(at.stack.translateXProperty(), 0)),
                new KeyFrame(Duration.millis(70), new KeyValue(at.stack.translateXProperty(), -8, Ui.EASE_OUT_FLUENT)),
                new KeyFrame(Duration.millis(140), new KeyValue(at.stack.translateXProperty(), 16, Interpolator.LINEAR)),
                new KeyFrame(Duration.millis(210), new KeyValue(at.stack.translateXProperty(), -8, Ui.EASE_OUT_FLUENT)),
                new KeyFrame(Duration.millis(230), new KeyValue(at.stack.translateXProperty(), 0)));
        wobble.setOnFinished(e -> {
            if (!at.hovering) at.resumeProgress();
        });
        wobble.play();
    }

    private void installToastDrag(HBox card, VBox stack, ActiveToast at, StackPane close) {
        final double[] dragStartX = {0};
        final double[] dragStartTranslate = {0};
        final boolean[] dragPending = {false};
        final boolean[] dragging = {false};
        card.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> {
            javafx.scene.Node hit = e.getPickResult().getIntersectedNode();
            while (hit != null) {
                if (hit == close) return;
                hit = hit.getParent();
            }
            if (at.dismissed) return;
            dragPending[0] = true;
            dragging[0] = false;
            dragStartX[0] = e.getSceneX();
            dragStartTranslate[0] = stack.getTranslateX();
            e.consume();
        });
        card.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_DRAGGED, e -> {
            if (at.dismissed) return;
            double dx = e.getSceneX() - dragStartX[0];
            if (!dragging[0]) {
                if (!dragPending[0] || dx < TOAST_DRAG_DEADZONE) return;
                dragging[0] = true;
                dragPending[0] = false;
                at.dragging = true;
                at.pauseProgress();
            }
            double newX = dragStartTranslate[0] + Math.max(0, dx);
            stack.setTranslateX(newX);
            double width = Math.max(1, stack.getWidth());
            stack.setOpacity(Math.max(TOAST_DRAG_OPACITY_FLOOR,
                    1 - (newX / width) * (1 - TOAST_DRAG_OPACITY_FLOOR)));
            e.consume();
        });
        card.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> {
            if (!dragging[0]) {
                dragPending[0] = false;
                return;
            }
            dragging[0] = false;
            dragPending[0] = false;
            e.consume();
            at.dragging = false;
            at.hovering = at.containsScenePoint(e.getSceneX(), e.getSceneY());
            double currentX = stack.getTranslateX();
            double threshold = Math.max(TOAST_DISMISS_THRESHOLD_MIN,
                    Math.max(1, stack.getWidth()) * TOAST_DISMISS_THRESHOLD_RATIO);
            if (currentX >= threshold) {
                at.dismiss();
                dismissToast(stack);
                return;
            }
            double remaining = at.remainingMs();
            if (remaining < TOAST_MIN_REMAINING_MS) {
                at.dismiss();
                dismissToast(stack);
                return;
            }
            double currentOpacity = stack.getOpacity();
            javafx.animation.Timeline back = new javafx.animation.Timeline(
                    new KeyFrame(Duration.ZERO,
                            new KeyValue(stack.translateXProperty(), currentX),
                            new KeyValue(stack.opacityProperty(), currentOpacity)),
                    new KeyFrame(Duration.millis(TOAST_RETURN_MS),
                            new KeyValue(stack.translateXProperty(), 0, Ui.EASE_OUT_FLUENT),
                            new KeyValue(stack.opacityProperty(), 1)));
            back.setOnFinished(ev -> {
                if (!at.hovering) at.resumeProgress();
            });
            back.play();
        });
    }

    private void dismissToast(Node card) {
        if (!toastList.getChildren().contains(card)) return;
        ActiveToast at = (ActiveToast) card.getProperties().get("toast");
        if (at != null) at.dismiss();
        javafx.animation.Timeline out = new javafx.animation.Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(card.opacityProperty(), card.getOpacity()),
                        new KeyValue(card.translateXProperty(), card.getTranslateX())),
                new KeyFrame(Duration.millis(200),
                        new KeyValue(card.opacityProperty(), 0),
                        new KeyValue(card.translateXProperty(), 60, Ui.fluentIn(3))));
        out.setOnFinished(e -> toastList.getChildren().remove(card));
        out.play();
    }

    public void showModal(Node card) {
        showModal(card, true);
    }

    // Auto dialogs never replace an existing modal
    public boolean hasOpenModal() {
        return modalContent != null;
    }

    // current modal layer size, falls back to window size before first layout
    public double[] modalViewport() {
        // Use the frame's laid-out size; modalLayer can be inflated by an oversized card.
        double w = frame == null ? 0 : frame.getWidth();
        double h = frame == null ? 0 : frame.getHeight();
        if (w <= 1 || h <= 1) {
            w = Math.max(0, stage.getWidth() - root.getPadding().getLeft() - root.getPadding().getRight());
            h = Math.max(0, stage.getHeight() - root.getPadding().getTop() - root.getPadding().getBottom());
        }
        return new double[]{Math.max(280, w), Math.max(220, h)};
    }

    // Actual title bar height, falling back to the configured height before layout.
    private double modalTitleBarHeight() {
        if (titleBar == null) return 0;
        double h = titleBar.getHeight();
        return Math.max(0, h > 0 ? h : titleBarHeight());
    }

    // Content area height; the mask fills the window and the card centers below the title bar.
    private double modalContentHeight() {
        return Math.max(180, modalViewport()[1] - modalTitleBarHeight());
    }

    // Center inside the content area; the top margin reserves the title bar.
    private void centerModalNode(Node shown) {
        if (shown == null) return;
        StackPane.setAlignment(shown, Pos.CENTER);
        StackPane.setMargin(shown, new Insets(modalTitleBarHeight(), 0, 0, 0));
    }

    private void refitModalCentering() {
        if (modalContent != null) centerModalNode(modalScrollWrap == null ? modalContent : modalScrollWrap);
        if (modalSubCard != null) centerModalNode(subModalScroll == null ? modalSubCard : subModalScroll);
    }

    private final List<ChangeListener<Number>> modalFitListeners = new ArrayList<>();

    private void dropModalFitListeners() {
        if (modalLayer != null) {
            for (ChangeListener<Number> l : modalFitListeners) {
                modalLayer.widthProperty().removeListener(l);
                modalLayer.heightProperty().removeListener(l);
            }
        }
        modalFitListeners.clear();
    }

    // re-run a dialog's own sizing whenever the window changes size
    public void keepModalFitted(javafx.scene.layout.Region card, Runnable apply) {
        apply.run();
        if (modalLayer == null) return;
        ChangeListener<Number> refit = new ChangeListener<>() {
            @Override
            public void changed(javafx.beans.value.ObservableValue<? extends Number> o, Number a, Number b) {
                if (modalContent == card) {
                    apply.run();
                } else {
                    modalLayer.widthProperty().removeListener(this);
                    modalLayer.heightProperty().removeListener(this);
                }
            }
        };
        modalFitListeners.add(refit);
        modalLayer.widthProperty().addListener(refit);
        modalLayer.heightProperty().addListener(refit);
    }

    // width follows the window, height goes to the scroll area
    public void fitModal(javafx.scene.layout.Region card, ScrollPane area, double wantWidth,
                         double minAreaHeight, double maxAreaHeight) {
        keepModalFitted(card, () -> {
            double[] vp = modalViewport();
            double w = Math.max(260, Math.min(wantWidth, vp[0] - 36));
            card.setMinWidth(Math.min(w, 260));
            card.setPrefWidth(w);
            card.setMaxWidth(w);
            // StackPane stretches resizable children; lock maxHeight to pref,
            // otherwise the card grows near window height with content pinned to the top.
            card.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
            card.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
            // height follows the content, not only the first layout
            card.setPrefHeight(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
            if (area == null || modalBodyScroll != null) return;
            // Card must stay inside the content area below the title bar.
            double maxCardH = Math.max(160, modalContentHeight() - 24);
            // Reserve the real height of the fixed blocks around the scroll area.
            double own = Math.max(area.getPrefViewportHeight(), area.prefHeight(-1));
            double total = card.prefHeight(w);
            double others = Double.isNaN(total) || total <= 0
                    ? Math.max(120, maxCardH * 0.35)
                    : Math.max(60, total - own);
            double room = maxCardH - others - 2;
            double h = Math.max(minAreaHeight, Math.min(maxAreaHeight, room));
            // On short windows minAreaHeight cannot win; the outer scroll wrap takes over.
            h = Math.min(h, Math.max(60, room));
            area.setPrefViewportHeight(h);
            area.setMinHeight(Math.min(minAreaHeight, h));
            area.setMaxHeight(h);
        });
    }

    // Card width follows the viewport; height is delegated to the scroll container.
    private ScrollPane modalScrollWrap;
    // Middle-only scroll for overflowing cards: title block and action row stay pinned.
    private ScrollPane modalBodyScroll;
    private double modalBodyNatural;

    // FlowPane rows wrap at the card's real width; prefWrapLength drives the height estimate.
    // The default 400 would predict one line on a narrow card and get clipped by the parent VBox.
    private void adaptFlowRows(Node node, double cardWidth) {
        if (node instanceof FlowPane fp) {
            fp.setPrefWrapLength(Math.max(120, cardWidth - 48));
        }
        if (node instanceof javafx.scene.Parent p) {
            for (Node c : p.getChildrenUnmodifiable()) adaptFlowRows(c, cardWidth);
        }
    }

    private void fitModalCard(javafx.scene.layout.Region region) {
        double[] vp = modalViewport();
        double maxW = Math.max(260, vp[0] - 72);
        double want = region.getPrefWidth();
        // Use a normal dialog width when prefWidth is unset; never fall back to maxW,
        // which would stretch the scroll wrap and push its scrollbar outside the card.
        if (want <= 0 || Double.isNaN(want)) want = 480;
        double w = Math.min(want, maxW);
        region.setMinWidth(Math.min(260, w));
        region.setPrefWidth(w);
        region.setMaxWidth(w);
        region.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        region.setPrefHeight(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
        adaptFlowRows(region, w);
    }

    // Shrink an existing inner scroll area to the available height first.
    // Otherwise double scrolling leaves the outer scrollbar outside the card background.
    private boolean shrinkModalInnerScroll(javafx.scene.layout.Region card) {
        if (modalBodyScroll != null) return false;
        javafx.scene.layout.Region area = largestScrollArea(card);
        if (area == null) return false;
        double maxH = Math.max(180, modalContentHeight() - 24);
        double w = card.getPrefWidth();
        double own = area instanceof javafx.scene.control.ScrollPane sp
                ? Math.max(sp.getPrefViewportHeight(), sp.getPrefHeight())
                : area.getPrefHeight();
        double total = card.prefHeight(w);
        double others = Double.isNaN(total) ? maxH * 0.35 : Math.max(60, total - own);
        double h = Math.max(100, Math.min(own, maxH - others - 16));
        if (area instanceof javafx.scene.control.ScrollPane sp) {
            sp.setPrefViewportHeight(h);
        } else {
            area.setPrefHeight(h);
        }
        area.setMinHeight(Math.min(100, h));
        area.setMaxHeight(h);
        return true;
    }

    // Pick the tallest shrinkable scroll area in the subtree; skip the outer wrap itself.
    private javafx.scene.layout.Region largestScrollArea(Node node) {
        javafx.scene.layout.Region best = null;
        double bestH = 0;
        java.util.List<Node> queue = new ArrayList<>();
        queue.add(node);
        for (int i = 0; i < queue.size(); i++) {
            Node n = queue.get(i);
            if (n == modalScrollWrap || n == modalBodyScroll) continue;
            if (n instanceof javafx.scene.control.ScrollPane sp) {
                double h = Math.max(sp.getPrefViewportHeight(), sp.getPrefHeight());
                if (h > bestH) {
                    bestH = h;
                    best = sp;
                }
            } else if (n instanceof javafx.scene.control.TextArea ta) {
                double h = ta.getPrefHeight();
                if (h > bestH) {
                    bestH = h;
                    best = ta;
                }
            }
            if (n instanceof javafx.scene.Parent p) queue.addAll(p.getChildrenUnmodifiable());
        }
        return best;
    }

    private void fitModalScrollWrap() {
        if (modalScrollWrap == null) return;
        double[] vp = modalViewport();
        double w = modalScrollWrap.getContent() instanceof javafx.scene.layout.Region r ? r.getPrefWidth() : 400;
        // Keep the wrap width identical to the card width so the scrollbar stays inside the card.
        double ww = Math.min(vp[0] - 8, w);
        modalScrollWrap.setMinWidth(ww);
        modalScrollWrap.setPrefWidth(ww);
        modalScrollWrap.setMaxWidth(ww);
        modalScrollWrap.setMaxHeight(Math.max(180, modalContentHeight() - 24));
    }

    // Keep the dialog title block and bottom action row pinned; only the middle scrolls.
    private boolean wrapModalMiddle(javafx.scene.layout.Region region, double maxH) {
        if (!(region instanceof VBox card)) return false;
        javafx.collections.ObservableList<Node> children = card.getChildren();
        if (children.size() < 3) return false;
        Node footer = modalFooterOf(card);
        if (footer == null) return false;
        Node footerParent = footer.getParent();
        if (!(footerParent instanceof VBox)) return false;
        int header = modalHeaderCount(children);
        double w = card.getPrefWidth() > 0 ? card.getPrefWidth() : 480;
        double innerW = Math.max(120, w - card.getInsets().getLeft() - card.getInsets().getRight());
        ScrollPane sp;
        if (footerParent == card) {
            int footIndex = children.indexOf(footer);
            if (footIndex <= header) return false;
            List<Node> middle = new ArrayList<>(children.subList(header, footIndex));
            VBox midBox = new VBox(card.getSpacing());
            midBox.setFillWidth(true);
            midBox.setMaxWidth(Double.MAX_VALUE);
            midBox.getChildren().addAll(middle);
            children.removeAll(middle);
            sp = modalBodyScrollPane(midBox);
            children.add(header, sp);
        } else {
            VBox body = (VBox) footerParent;
            int bodyIndex = children.indexOf(body);
            if (body.getParent() != card || bodyIndex < header || bodyIndex != children.size() - 1) return false;
            if (body.getChildren().size() < 2) return false;
            body.getChildren().remove(footer);
            sp = modalBodyScrollPane(body);
            children.set(bodyIndex, sp);
            Insets pad = body.getPadding() == null ? Insets.EMPTY : body.getPadding();
            VBox foot = new VBox(0);
            foot.setFillWidth(true);
            foot.setMaxWidth(Double.MAX_VALUE);
            foot.setPadding(new Insets(Math.max(0, body.getSpacing() - card.getSpacing()),
                    pad.getRight(), 0, pad.getLeft()));
            foot.getChildren().add(footer);
            children.add(foot);
        }
        double natural = sp.getContent() instanceof Region content
                ? content.prefHeight(innerW) : sp.prefHeight(innerW);
        natural = Double.isNaN(natural) ? Math.max(200, maxH * 0.5) : Math.max(48, natural);
        sp.setPrefViewportHeight(natural);
        double fixed = card.prefHeight(w) - sp.prefHeight(-1);
        double room = maxH - fixed - 2;
        sp.setPrefViewportHeight(Math.max(48, Math.min(natural, room)));
        sp.setMinHeight(0);
        sp.setMaxHeight(Region.USE_PREF_SIZE);
        modalBodyScroll = sp;
        modalBodyNatural = natural;
        return true;
    }

    private static ScrollPane modalBodyScrollPane(Region content) {
        ScrollPane sp = Ui.scroll(content);
        sp.setPickOnBounds(false);
        sp.setPadding(Insets.EMPTY);
        sp.setMinHeight(0);
        return sp;
    }

    private void fitModalBodyScroll(javafx.scene.layout.Region card) {
        if (modalBodyScroll == null) return;
        double w = card.getPrefWidth() > 0 ? card.getPrefWidth() : 480;
        double innerW = Math.max(120, w - card.getInsets().getLeft() - card.getInsets().getRight());
        if (modalBodyScroll.getContent() instanceof Region content) {
            double natural = content.prefHeight(innerW);
            if (!Double.isNaN(natural) && natural > 0) modalBodyNatural = Math.max(48, natural);
        }
        double maxH = Math.max(180, modalContentHeight() - 24);
        double fixed = card.prefHeight(w) - modalBodyScroll.prefHeight(-1);
        double room = maxH - fixed - 2;
        modalBodyScroll.setPrefViewportHeight(Math.max(48, Math.min(modalBodyNatural, room)));
    }

    private static int modalHeaderCount(javafx.collections.ObservableList<Node> children) {
        if (children.isEmpty() || !(children.get(0) instanceof Label)) return 0;
        if (children.size() > 1 && isModalRule(children.get(1))) return 2;
        return 1;
    }

    // Title underline is a plain Region with a small fixed height (Ui.line).
    private static boolean isModalRule(Node n) {
        if (!(n instanceof Region r)) return false;
        if (n instanceof Pane || n instanceof javafx.scene.control.Control) return false;
        double max = r.getMaxHeight();
        return max > 0 && max <= 6 && r.getMinHeight() >= 0 && r.getMinHeight() <= 6;
    }

    private static Node modalFooterOf(VBox card) {
        if (card.getChildren().isEmpty()) return null;
        Node last = card.getChildren().get(card.getChildren().size() - 1);
        if (isModalActionNode(last)) return last;
        // msgCard usually nests the action row inside the single trailing content VBox.
        if (last instanceof VBox body && !body.getChildren().isEmpty()) {
            Node inner = body.getChildren().get(body.getChildren().size() - 1);
            if (isModalActionNode(inner)) return inner;
        }
        return null;
    }

    private static boolean isModalActionNode(Node n) {
        if (n instanceof FlowPane fp) {
            for (Node c : fp.getChildren()) {
                if (isModalButton(c)) return true;
            }
            return false;
        }
        if (n instanceof HBox hb) {
            boolean hasButton = false;
            boolean onlyActions = true;
            for (Node c : hb.getChildren()) {
                if (isModalButton(c)) {
                    hasButton = true;
                } else if (!(c instanceof Label) && !(c instanceof javafx.scene.control.CheckBox)
                        && !(c instanceof Region && !(c instanceof Pane))) {
                    onlyActions = false;
                }
            }
            if (!hasButton) return false;
            Pos align = hb.getAlignment();
            boolean right = align == Pos.CENTER_RIGHT || align == Pos.TOP_RIGHT
                    || align == Pos.BOTTOM_RIGHT || align == Pos.BASELINE_RIGHT;
            return right || onlyActions;
        }
        return isModalButton(n);
    }

    private static boolean isModalButton(Node n) {
        if (n instanceof javafx.scene.control.Button || n instanceof javafx.scene.control.Hyperlink) return true;
        if (!(n instanceof StackPane sp)) return false;
        if (sp.getCursor() != Cursor.HAND) return false;
        return sp.getChildren().size() == 1 && sp.getChildren().get(0) instanceof Label;
    }

    // Wrap only when content exceeds the available area; most dialogs keep their layout and shadow.
    private void applyModalScrollIfNeeded(javafx.scene.layout.Region region) {
        if (modalScrollWrap != null || modalBodyScroll != null || modalContent != region) return;
        double maxH = Math.max(180, modalContentHeight() - 24);
        double predicted = region.prefHeight(region.getPrefWidth());
        double measured = region.getHeight();
        double h = Math.max(Double.isNaN(predicted) ? 0 : predicted, measured);
        // maxH already leaves a margin inside the content area; only ignore rounding slack.
        if (h <= maxH + 4) return;
        // Prefer shrinking a dialog's own scroll area so two scrollbars never stack.
        if (shrinkModalInnerScroll(region)) {
            double after = region.prefHeight(region.getPrefWidth());
            if (!Double.isNaN(after) && after <= maxH + 4) return;
        }
        if (wrapModalMiddle(region, maxH)) return;
        // Use Ui.scroll for consistent smooth scrolling, keeping only the local overrides.
        double contentMaxWidth = region.getMaxWidth();
        ScrollPane sp = Ui.scroll(region);
        region.setMaxWidth(contentMaxWidth);
        sp.setPickOnBounds(false);
        sp.setPadding(Insets.EMPTY);
        sp.setStyle("-fx-background-color: transparent; -fx-background-insets: 0;");
        modalScrollWrap = sp;
        fitModalScrollWrap();
        modalHost.getChildren().setAll(sp);
        centerModalNode(sp);
        // Wrapping after layout leaves the enter animation targeting the inner card;
        // jump to the final state so nothing is clipped during the animation.
        if (modalEnter != null && modalEnter.getStatus() == javafx.animation.Animation.Status.RUNNING) {
            modalEnter.stop();
            sp.setOpacity(1);
            sp.setTranslateY(0);
            if (modalRotate != null) modalRotate.setAngle(0);
        }
        // Timeline.stop() does not roll back written properties; the inner card may stay
        // at opacity=0 / translateY=40. With the shown node now a ScrollPane, leaving it
        // unfinished makes the whole dialog transparent except for the scrollbar.
        region.setOpacity(1);
        region.setTranslateY(0);
    }

    // Recheck the scroll wrap once content is filled after showModal.
    public void refitModalScroll() {
        if (modalContent instanceof javafx.scene.layout.Region region) {
            shrinkModalInnerScroll(region);
            applyModalScrollIfNeeded(region);
            fitModalBodyScroll(region);
            fitModalScrollWrap();
        }
    }

    // Sub-dialog keeps the main modal; input actions open their own card.
    private StackPane modalSubLayer;
    private Node modalSubCard;
    private boolean modalSubDismissable;
    private ChangeListener<Number> modalSubFit;
    private ScrollPane subModalScroll;

    private void fitSubModal() {
        if (!(modalSubCard instanceof javafx.scene.layout.Region r)) return;
        double[] vp = modalViewport();
        double w = Math.min(r.getPrefWidth() > 0 ? r.getPrefWidth() : 420, Math.max(260, vp[0] - 36));
        r.setMinWidth(Math.min(260, w));
        r.setPrefWidth(w);
        r.setMaxWidth(w);
        // Same as the main modal: height follows content, StackPane must not stretch the card.
        r.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        r.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        r.setPrefHeight(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
        adaptFlowRows(r, w);
        shrinkModalInnerScroll(r);
        applySubModalScrollIfNeeded(r);
        fitSubModalScroll();
    }

    private void fitSubModalScroll() {
        if (subModalScroll == null) return;
        double[] vp = modalViewport();
        double w = subModalScroll.getContent() instanceof javafx.scene.layout.Region r ? r.getPrefWidth() : 420;
        subModalScroll.setMaxSize(Math.min(vp[0] - 8, w), Math.max(180, modalContentHeight() - 24));
    }

    // Wrap only on overflow; input dialogs normally stay a few short rows.
    private void applySubModalScrollIfNeeded(javafx.scene.layout.Region r) {
        if (subModalScroll != null || modalSubCard != r) return;
        double maxH = Math.max(180, modalContentHeight() - 24);
        double predicted = r.prefHeight(r.getPrefWidth());
        double h = Math.max(Double.isNaN(predicted) ? 0 : predicted, r.getHeight());
        if (h <= maxH) return;
        double contentMaxWidth = r.getMaxWidth();
        ScrollPane sp = Ui.scroll(r);
        r.setMaxWidth(contentMaxWidth);
        sp.setPickOnBounds(false);
        sp.setPadding(Insets.EMPTY);
        sp.setStyle("-fx-background-color: transparent; -fx-background-insets: 0;");
        subModalScroll = sp;
        fitSubModalScroll();
        modalSubLayer.getChildren().setAll(sp);
        centerModalNode(sp);
    }

    public void showSubModal(Node card) {
        showSubModal(card, true);
    }

    private Timeline subModalEnter;

    public void showSubModal(Node card, boolean dismissable) {
        if (modalSubLayer == null) return;
        closeSubModal();
        modalSubCard = card;
        modalSubDismissable = dismissable;
        solidifyModal(card);
        subModalScroll = null;
        fitSubModal();
        Node shown = subModalScroll == null ? card : subModalScroll;
        modalSubLayer.getChildren().setAll(shown);
        centerModalNode(shown);
        LangFx.localize(card);
        modalSubLayer.setVisible(true);
        if (subModalEnter != null) subModalEnter.stop();
        if (Ui.aniMs(300) > 0) {
            shown.setOpacity(0);
            shown.setTranslateY(22);
            subModalEnter = new Timeline(
                    new KeyFrame(Duration.ZERO,
                            new KeyValue(shown.opacityProperty(), 0),
                            new KeyValue(shown.translateYProperty(), 22)),
                    new KeyFrame(Duration.millis(Math.max(1, Ui.aniMs(110))),
                            new KeyValue(shown.opacityProperty(), 1, Interpolator.LINEAR)),
                    new KeyFrame(Duration.millis(Math.max(1, Ui.aniMs(320))),
                            new KeyValue(shown.translateYProperty(), 0, Ui.EASE_OUT_BACK)));
            subModalEnter.play();
        } else {
            shown.setOpacity(1);
            shown.setTranslateY(0);
        }
        Platform.runLater(() -> {
            if (modalSubCard == card) fitSubModal();
        });
        modalSubFit = (o, a, b) -> {
            if (modalSubCard == card) fitSubModal();
        };
        modalLayer.widthProperty().addListener(modalSubFit);
        modalLayer.heightProperty().addListener(modalSubFit);
    }

    public void closeSubModal() {
        if (subModalEnter != null) {
            subModalEnter.stop();
            subModalEnter = null;
        }
        if (modalSubFit != null) {
            modalLayer.widthProperty().removeListener(modalSubFit);
            modalLayer.heightProperty().removeListener(modalSubFit);
            modalSubFit = null;
        }
        if (modalSubLayer != null) {
            modalSubLayer.setVisible(false);
            modalSubLayer.getChildren().clear();
        }
        modalSubCard = null;
        subModalScroll = null;
        modalSubDismissable = true;
    }

    public void setSubModalDismissable(boolean dismissable) {
        modalSubDismissable = dismissable;
    }

    public void showModal(Node card, boolean dismissable) {
        showModal(card, dismissable, null);
    }

    public void showModal(Node card, boolean dismissable, Color mask) {
        // Chained dialogs stop the previous animation first
        if (maskFade != null) maskFade.stop();
        if (modalExit != null) modalExit.stop();
        if (modalEnter != null) modalEnter.stop();
        Color target = mask == null ? Theme.modalMask : mask;
        closeSubModal(); // Drop a leftover input dialog when switching the main modal.
        dropModalFitListeners();
        Color from = maskColor(modalLayer);
        // A replaced dialog must still release waiters
        Runnable staleHook = modalCloseHook;
        modalCloseHook = null;
        if (staleHook != null) {
            try {
                staleHook.run();
            } catch (Throwable ignored) {
            }
        }
        modalContent = card;
        modalDismissable = dismissable;
        modalScrollWrap = null;
        modalBodyScroll = null;
        modalBodyNatural = 0;
        // Exit animation used to leave a Rotate on reused cards, stacking a new one each showModal
        // and drifting off center; clear it before the entrance.
        card.getTransforms().removeIf(t -> t instanceof Rotate);
        solidifyModal(card); // Dialogs are always fully opaque
        if (card instanceof javafx.scene.layout.Region region) {
            // Fixed card widths no longer overflow small windows; refit on resize
            // and wrap in a scroll container only when content really exceeds the area.
            fitModalCard(region);
            shrinkModalInnerScroll(region);
            keepModalFitted(region, () -> {
                fitModalCard(region);
                shrinkModalInnerScroll(region);
                // Shrinking the window can make previously fitting content overflow; wrap here.
                applyModalScrollIfNeeded(region);
                fitModalBodyScroll(region);
                fitModalScrollWrap();
                centerModalNode(modalScrollWrap == null ? card : modalScrollWrap);
            });
            applyModalScrollIfNeeded(region);
            Platform.runLater(() -> {
                if (modalContent != card) return;
                applyModalScrollIfNeeded(region);
                fitModalBodyScroll(region);
                centerModalNode(modalScrollWrap == null ? card : modalScrollWrap);
            });
        }
        Node shown = modalScrollWrap == null ? card : modalScrollWrap;
        modalHost.getChildren().setAll(shown);
        LangFx.localize(card);
        centerModalNode(shown);
        modalLayer.setVisible(true);
        modalLayer.setOpacity(1);
        // Fade only the mask color
        int maskMs = Ui.aniMs(200);
        if (maskMs > 0) {
            maskFade = maskTransition(modalLayer, from, target, maskMs, 0, null);
            maskFade.play();
        } else {
            modalLayer.setBackground(Ui.fill(target, 0));
        }
        modalRotate = new Rotate(-4, 0, 0);
        modalRotate.pivotYProperty().bind(Bindings.createDoubleBinding(
                () -> card.getLayoutBounds().getHeight() / 2, card.layoutBoundsProperty()));
        card.getTransforms().add(modalRotate);
        // Animate the shown node; when wrapped in a ScrollPane, move the whole wrap.
        shown.setOpacity(0);
        shown.setTranslateY(40);
        shown.setScaleX(1);
        shown.setScaleY(1);
        int delay = Ui.aniMs(60);
        int moveMs = Ui.aniMs(300);
        if (moveMs <= 0) {
            shown.setOpacity(1);
            shown.setTranslateY(0);
            modalRotate.setAngle(0);
        } else {
            modalEnter = new Timeline(
                    new KeyFrame(Duration.ZERO,
                            new KeyValue(shown.opacityProperty(), 0),
                            new KeyValue(shown.translateYProperty(), 40),
                            new KeyValue(modalRotate.angleProperty(), -4)),
                    new KeyFrame(Duration.millis(delay),
                            new KeyValue(shown.opacityProperty(), 0),
                            new KeyValue(shown.translateYProperty(), 40),
                            new KeyValue(modalRotate.angleProperty(), -4)),
                    new KeyFrame(Duration.millis(delay + Ui.aniMs(120)),
                            new KeyValue(shown.opacityProperty(), 1)),
                    new KeyFrame(Duration.millis(delay + moveMs),
                            new KeyValue(shown.translateYProperty(), 0, Ui.EASE_OUT_BACK),
                            new KeyValue(modalRotate.angleProperty(), 0, Ui.EASE_OUT_FLUENT_WEAK)));
            modalEnter.play();
        }
    }

    private static Color maskColor(Region layer) {
        Background bg = layer.getBackground();
        if (bg == null || bg.getFills().isEmpty()) return Color.TRANSPARENT;
        return bg.getFills().get(0).getFill() instanceof Color c ? c : Color.TRANSPARENT;
    }

    private static Transition maskTransition(Region layer, Color from, Color to, int ms, int delayMs,
                                             Interpolator ease) {
        return new Transition() {
            {
                setDelay(Duration.millis(Math.max(0, delayMs)));
                setCycleDuration(Duration.millis(Math.max(1, ms)));
                if (ease != null) setInterpolator(ease);
            }

            @Override
            protected void interpolate(double frac) {
                layer.setBackground(Ui.fill(from.interpolate(to, frac), 0));
            }
        };
    }

    static void solidifyModal(Node card) {
        if (!(card instanceof javafx.scene.layout.Region region)) return;
        Background bg = region.getBackground();
        if (bg == null || bg.getFills().isEmpty()) {
            region.setBackground(Ui.fill(Theme.dialogBg, 10));
            return;
        }
        List<BackgroundFill> fills = new ArrayList<>();
        boolean changed = false;
        for (BackgroundFill f : bg.getFills()) {
            if (f.getFill() instanceof Color c && c.getOpacity() < 0.999) {
                fills.add(new BackgroundFill(Color.color(c.getRed(), c.getGreen(), c.getBlue()),
                        f.getRadii(), f.getInsets()));
                changed = true;
            } else {
                fills.add(f);
            }
        }
        if (changed) region.setBackground(new Background(fills.toArray(new BackgroundFill[0])));
    }

    public void setModalCloseHook(Runnable hook) {
        modalCloseHook = hook;
    }

    public void closeModal() {
        // Ignore duplicate closes during exit
        if (modalLayer == null || !modalLayer.isVisible() || modalContent == null) return;
        // A busy sub-dialog blocks every close path for the main modal.
        // Esc is filtered earlier; this guards other callers so the sub-dialog and callbacks survive.
        if (modalSubCard != null && !modalSubDismissable) {
            data.log("子弹窗忙碌，已阻止关闭主弹窗");
            return;
        }
        closeSubModal();
        // Stop the entry animation first
        if (modalEnter != null) modalEnter.stop();
        if (maskFade != null) maskFade.stop();
        if (modalExit != null) modalExit.stop();
        dropModalFitListeners();
        // Advance the error queue on close
        Errors.onModalDismissed();
        Runnable hook = modalCloseHook;
        modalCloseHook = null;
        if (hook != null) {
            try {
                hook.run();
            } catch (Throwable ignored) {
            }
        }
        final Node card = modalContent;
        final Node shown = modalScrollWrap == null ? card : modalScrollWrap;
        final Rotate rot = modalRotate;
        modalContent = null;
        modalRotate = null;
        modalScrollWrap = null;
        modalBodyScroll = null;
        modalBodyNatural = 0;
        int moveMs = Ui.aniMs(150);
        if (shown != null && moveMs > 0) {
            Timeline out = new Timeline(
                    new KeyFrame(Duration.ZERO,
                            new KeyValue(shown.opacityProperty(), shown.getOpacity()),
                            new KeyValue(shown.translateYProperty(), shown.getTranslateY()),
                            new KeyValue(rot == null ? card.rotateProperty() : rot.angleProperty(),
                                    rot == null ? card.getRotate() : rot.getAngle())),
                    new KeyFrame(Duration.millis(Ui.aniMs(20)),
                            new KeyValue(shown.opacityProperty(), shown.getOpacity())),
                    new KeyFrame(Duration.millis(Ui.aniMs(20) + Ui.aniMs(80)),
                            new KeyValue(shown.opacityProperty(), 0)),
                    new KeyFrame(Duration.millis(moveMs),
                            new KeyValue(shown.translateYProperty(), 20, Ui.EASE_OUT_FLUENT),
                            new KeyValue(rot == null ? card.rotateProperty() : rot.angleProperty(),
                                    6, Ui.fluentIn(2))));
            out.setOnFinished(e -> {
                if (rot != null) card.getTransforms().remove(rot);
                if (modalContent != null) return;
                modalHost.getChildren().clear();
                finishModalHide();
            });
            modalExit = out;
            out.play();
        } else if (card != null) {
            if (rot != null) card.getTransforms().remove(rot);
            modalHost.getChildren().clear();
        }
        if (modalContent == null) {
            int maskMs = Ui.aniMs(200);
            if (maskMs <= 0) {
                modalLayer.setBackground(Ui.fill(Color.TRANSPARENT, 0));
                finishModalHide();
            } else {
                maskFade = maskTransition(modalLayer, maskColor(modalLayer), Color.TRANSPARENT,
                        maskMs, Ui.aniMs(30), Ui.EASE_OUT_FLUENT_WEAK);
                maskFade.setOnFinished(e -> finishModalHide());
                maskFade.play();
            }
        }
        // an open modal blocks the minimize trim, so retry once it is gone
        scheduleBackgroundTrim();
    }

    private void finishModalHide() {
        if (modalContent != null) return;
        if (modalExit != null && modalExit.getStatus() == javafx.animation.Animation.Status.RUNNING) return;
        if (maskFade != null && maskFade.getStatus() == javafx.animation.Animation.Status.RUNNING) return;
        modalLayer.setVisible(false);
    }

    private ChangeListener<Number> searchFit;

    // Top inset shrinks with window height; results and resize refit share this value.
    private double searchTopMargin() {
        double[] vp = modalViewport();
        return Math.min(70, Math.max(12, vp[1] * 0.08));
    }

    private double searchMaxResults() {
        double[] vp = modalViewport();
        return Math.max(80, Math.min(330, vp[1] - searchTopMargin() - 120));
    }

    private void showGlobalSearch() {
        if (searchLayer == null) return;
        // close fade would fire setOnFinished later and wipe new content
        if (searchCloseFade != null) {
            searchCloseFade.stop();
            searchCloseFade = null;
        }
        if (searchFit != null) {
            searchLayer.widthProperty().removeListener(searchFit);
            searchLayer.heightProperty().removeListener(searchFit);
            searchFit = null;
        }
        searchLayer.getChildren().clear();
        VBox card = new VBox(8);
        card.setMaxWidth(430);
        // Search layer is a StackPane; without a maxHeight cap the card stretches to the bottom.
        card.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        card.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        card.setPadding(new Insets(14, 14, 12, 14));
        card.setBackground(Ui.fill(Theme.dialogBg, 10));
        card.setEffect(Theme.shadow(18, 3, 0.3, Theme.text));
        javafx.scene.control.TextField field = Ui.field("搜索页面、实例与设置（Ctrl+K）");
        field.setPrefHeight(34);
        VBox results = new VBox(2);
        ScrollPane scroll = Ui.scroll(results);
        scroll.setMaxHeight(searchMaxResults());
        Label empty = Ui.label("没有匹配的结果", 12, Theme.gray3);
        empty.setOpacity(0.7);
        empty.setVisible(false);
        empty.setManaged(false);
        card.getChildren().addAll(field, scroll, empty);
        StackPane.setAlignment(card, Pos.TOP_CENTER);
        StackPane.setMargin(card, new Insets(searchTopMargin(), 0, 0, 0));
        List<Object[]> entries = searchEntries();
        final List<Runnable> visibleActions = new ArrayList<>();
        Consumer<String> filter = q -> {
            results.getChildren().clear();
            visibleActions.clear();
            // Locale.ROOT keeps tr/az case folding symmetrical
            String query = q == null ? "" : q.trim().toLowerCase(java.util.Locale.ROOT);
            int count = 0;
            for (Object[] entry : entries) {
                // match both source text and translated text
                String title = (String) entry[4];
                String sub = (String) entry[5];
                String titleRaw = (String) entry[0];
                String subRaw = (String) entry[1];
                if (!query.isEmpty()
                        && !(title.toLowerCase(java.util.Locale.ROOT).contains(query)
                        || titleRaw.toLowerCase(java.util.Locale.ROOT).contains(query))
                        && !(sub.toLowerCase(java.util.Locale.ROOT).contains(query)
                        || subRaw.toLowerCase(java.util.Locale.ROOT).contains(query)))
                    continue;
                Node icon = Theme.icon((String) entry[2], 16, Theme.text);
                Ui.ListItem item = new Ui.ListItem(icon, title, sub, 38);
                Runnable action = (Runnable) entry[3];
                item.setOnMouseClicked(e -> {
                    closeSearch();
                    action.run();
                });
                results.getChildren().add(item);
                visibleActions.add(action);
                count++;
                if (count >= 30) break;
            }
            empty.setVisible(count == 0);
            empty.setManaged(count == 0);
            scroll.setVisible(count > 0);
            scroll.setManaged(count > 0);
            // cap at 7 rows, 40 px each, and never exceed the visible area
            double maxList = searchMaxResults();
            scroll.setMaxHeight(maxList);
            int rowsByHeight = Math.max(1, (int) (maxList / 40.0));
            int rows = Math.min(Math.min(7, rowsByHeight), Math.max(1, count));
            scroll.setPrefViewportHeight(Math.min(rows * 40.0 - 2, maxList));
        };
        filter.accept("");
        searchFit = (o, a, b) -> {
            if (!searchLayer.isVisible() || !searchLayer.getChildren().contains(card)) {
                searchLayer.widthProperty().removeListener(searchFit);
                searchLayer.heightProperty().removeListener(searchFit);
                searchFit = null;
                return;
            }
            double[] vp = modalViewport();
            double w = Math.min(430, Math.max(260, vp[0] - 36));
            card.setMinWidth(Math.min(260, w));
            card.setPrefWidth(w);
            card.setMaxWidth(w);
            StackPane.setMargin(card, new Insets(searchTopMargin(), 0, 0, 0));
            adaptFlowRows(card, w);
            // Rebuild only the result rows so typing is not interrupted.
            filter.accept(field.getText());
        };
        searchLayer.widthProperty().addListener(searchFit);
        searchLayer.heightProperty().addListener(searchFit);
        PauseTransition searchDebounce = new PauseTransition(Duration.millis(130));
        searchDebounce.setOnFinished(e -> filter.accept(field.getText()));
        field.textProperty().addListener((o, a, b) -> searchDebounce.playFromStart());
        field.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) closeSearch();
            if (e.getCode() == KeyCode.ENTER && !visibleActions.isEmpty()) {
                Runnable action = visibleActions.get(0);
                closeSearch();
                action.run();
            }
        });

        searchLayer.getChildren().add(card);
        searchLayer.setVisible(true);
        searchLayer.setOpacity(0);
        FadeTransition ft = new FadeTransition(Duration.millis(120), searchLayer);
        ft.setToValue(1);
        ft.play();
        card.setOpacity(0);
        card.setScaleX(0.96);
        card.setScaleY(0.96);
        card.setTranslateY(8);
        Timeline in = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(card.opacityProperty(), 0),
                        new KeyValue(card.scaleXProperty(), 0.96), new KeyValue(card.scaleYProperty(), 0.96),
                        new KeyValue(card.translateYProperty(), 8)),
                new KeyFrame(Duration.millis(180), new KeyValue(card.opacityProperty(), 1),
                        new KeyValue(card.scaleXProperty(), 1), new KeyValue(card.scaleYProperty(), 1),
                        new KeyValue(card.translateYProperty(), 0, Interpolator.EASE_OUT)));
        in.play();
        Platform.runLater(field::requestFocus);
        searchLayer.setOnMouseClicked(e -> {
            if (e.getTarget() == searchLayer) closeSearch();
        });
    }

    private List<Object[]> searchEntries() {
        List<Object[]> entries = new ArrayList<>();
        // Six columns; hidden switches filter pages and sections
        if (!pageHidden("launch")) entries.add(searchEntry("启动", "主页", "play", (Runnable) () -> openPage("launch", true)));
        if (!data.getBool("UiHiddenFunctionSelect", false)) entries.add(searchEntry("版本选择", "启动 → 版本选择", "layers", (Runnable) () -> openPage("versions", true)));
        if (!pageHidden("instance")) entries.add(searchEntry("实例", "实例管理", "box", (Runnable) () -> openPage("instance", true)));
        if (!pageHidden("download")) entries.add(searchEntry("下载", "原版游戏与社区资源", "download", (Runnable) () -> openPage("download", true)));
        if (!pageHidden("link")) entries.add(searchEntry("联机", "EasyTier 虚拟局域网", "globe", (Runnable) () -> openPage("link", true)));
        if (!pageHidden("other")) entries.add(searchEntry("更多", "关于、新闻与实用工具", "layers", (Runnable) () -> openPage("other", true)));
        entries.add(searchEntry("启动游戏", "启动当前实例", "play", (Runnable) this::launchGame));
        entries.add(searchEntry("检查更新", "启动器更新", "refresh-cw", (Runnable) () -> Updates.check(this, true)));
        if (!pageHidden("link")) {
            entries.add(searchEntry("创建房间", "联机", "create-room", (Runnable) () -> openPage("link", true)));
            entries.add(searchEntry("加入房间", "联机", "join-room", (Runnable) () -> openPage("link", true)));
        }
        if (!pageHidden("instance")) {
            entries.add(searchEntry("导入整合包", "实例", "package-plus", (Runnable) () -> openPage("instance", true)));
            entries.add(searchEntry("添加游戏目录", "实例", "folder-plus", (Runnable) () -> openPage("instance", true)));
        }
        entries.add(searchEntry("更换皮肤", "账户管理", "shirt", (Runnable) this::showAccountDialog));
        entries.add(searchEntry("账户管理", "添加或切换账户", "user", (Runnable) this::showAccountDialog));
        entries.add(searchEntry("任务管理", "下载与安装任务", "layout-list", (Runnable) () -> openPage("tasks", true)));
        if (!pageHidden("other")) {
            entries.add(searchEntry("新闻", "更多", "newspaper", (Runnable) () -> openPage("other", true)));
            entries.add(searchEntry("实用工具", "更多", "tool-case", (Runnable) () -> openPage("other", true)));
            entries.add(searchEntry("插件", "更多", "puzzle", (Runnable) () -> {
                data.otherSection = "plugins";
                openPage("other", true);
            }));
            for (Plugins.PageEntry pe : Plugins.get().pluginPages()) {
                final String section = "plugin:" + pe.key;
                entries.add(searchEntry(pe.title, "插件页面", pe.icon, (Runnable) () -> {
                    data.otherSection = section;
                    openPage("other", true);
                }));
            }
            for (Plugins.CommandInfo c : Plugins.get().allCommands()) {
                entries.add(searchEntry(c.name, Lang.t("插件命令 · ") + c.pluginName, "package",
                        (Runnable) () -> Plugins.get().runCommand(c.name, "")));
            }
            entries.add(searchEntry("今日人品", "实用工具", "coffee", (Runnable) () -> openPage("other", true)));
            if (!data.getBool("UiHiddenOtherAbout", false)) {
                entries.add(searchEntry("关于", "更多", "info", (Runnable) () -> openPage("other", true)));
                entries.add(searchEntry("法律声明", "关于", "scroll", (Runnable) () -> openPage("other", true)));
                entries.add(searchEntry("开源地址", "关于", "git-pull-request-arrow", (Runnable) () -> openPage("other", true)));
                entries.add(searchEntry("参考与致谢", "关于", "heart", (Runnable) () -> openPage("other", true)));
            }
        }
        for (Data.Instance ins : data.instances) {
            final Data.Instance target = ins;
            // Instance names are not looked up
            entries.add(new Object[]{ins.name, "实例 · " + ins.version, "box", (Runnable) () -> {
                data.selectInstance(data.instances.indexOf(target));
                data.instanceSection = "overview";
                data.save();
                if (data.getBool("UiHiddenFunctionInstanceModify", false)) launchGame();
                else openPage("instanceSetup", true);
            }, ins.name, Lang.t("实例 · ") + ins.version});
        }
        String[][] setup = {{"启动", "launch"}, {"联机", "link"}, {"个性化", "ui"}, {"系统", "system"},
                {"Java", "java"}, {"日志", "log"}, {"存储与清理", "cache"}, {"网络", "network"}, {"更多", "more"}};
        if (!data.getBool("UiHiddenPageSetup", false)) {
            for (String[] s : setup) {
                if (setupHidden(s[1])) continue;
                entries.add(new Object[]{"设置 - " + s[0], "设置", "settings", (Runnable) () -> {
                    pendingSetupSection = s[1];
                    openPage("setup", true);
                }, Lang.t("设置 - ") + Lang.t(s[0]), Lang.t("设置")});
            }
        }
        if (!data.getBool("UiHiddenPageSetup", false)) {
            // Generated index covers every label in all nine setup sections.
            // String-only data; no UI nodes, just map lookups and comparisons on search open.
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (Object[] e : entries) seen.add((String) e[0]);
            for (String[] term : SetupSearchIndex.TERMS) {
                final String label = term[1], section = term[0];
                if (setupHidden(section)) continue;
                String title = "设置 - " + label;
                if (!seen.add(title)) continue;
                String sectionName = SetupSearchIndex.sectionName(section);
                String subRaw = "设置 - " + sectionName;
                String sub = Lang.t("设置 - ") + Lang.t(sectionName);
                entries.add(new Object[]{title, subRaw, "settings", (Runnable) () -> {
                    pendingSetupSection = section;
                    openPage("setup", true);
                }, Lang.t("设置 - ") + Lang.t(label), sub});
            }
            // Extra entry so the auto-close master switch is reachable by its colloquial name.
            entries.add(searchEntry("性能模式", "游戏启动后关闭启动器", "cpu",
                    (Runnable) () -> {
                        pendingSetupSection = "launch";
                        openPage("setup", true);
                    }));
        }
        return entries;
    }



    // Entries have six columns
    private Object[] searchEntry(String title, String sub, String icon, Runnable action) {
        return new Object[]{title, sub, icon, action, Lang.t(title), Lang.t(sub)};
    }

    // Hidden sections stay out of search
    private boolean setupHidden(String section) {
        String gate = switch (section) {
            case "launch" -> "UiHiddenSetupLaunch";
            case "link" -> "UiHiddenSetupLink";
            case "ui" -> "UiHiddenSetupUi";
            case "system" -> "UiHiddenSetupSystem";
            default -> null;
        };
        return gate != null && data.getBool(gate, false);
    }

    private void closeSearch() {
        if (searchLayer == null || !searchLayer.isVisible()) return;
        if (searchFit != null) {
            searchLayer.widthProperty().removeListener(searchFit);
            searchLayer.heightProperty().removeListener(searchFit);
            searchFit = null;
        }
        if (searchCloseFade != null) searchCloseFade.stop();
        FadeTransition ft = new FadeTransition(Duration.millis(120), searchLayer);
        ft.setToValue(0);
        ft.setOnFinished(e -> {
            if (searchCloseFade != ft) return;
            searchCloseFade = null;
            searchLayer.setVisible(false);
            searchLayer.getChildren().clear();
        });
        searchCloseFade = ft;
        ft.play();
    }

    public void showAccountDialog() {
        Dialogs.accountManager(this);
    }

    private void showLanguageMenu(Node anchor) {
        if (langPopup != null && langPopup.isShowing()) {
            Ui.closeMenuCard(langPopup);
            langPopup = null;
            return;
        }
        // Same four items as the settings dropdown: three manual plus follow-system.
        // Check against Lang.setting (user choice), not Lang.mode (detect() result when following system).
        String[] names = {"简体中文", "English", "繁體中文", "跟随系统"};
        Ui.MenuRow[] rows = new Ui.MenuRow[names.length + 1];
        for (int i = 0; i < names.length; i++) {
            final int mode = i;
            // Separator takes index 3; follow-system moves to 4, apart from the manual languages.
            int at = i == 3 ? 4 : i;
            rows[at] = Ui.MenuRow.of((Lang.setting == i ? "✓  " : "") + Lang.t(names[i]), null, () -> {
                if (Lang.setting == mode) return;
                Lang.setMode(mode);
                data.set("SystemLanguage", mode);
                rebuildUi();
                toast(Lang.t("界面语言"), Lang.t("已切换为 ") + Lang.langName(), 1);
            });
        }
        rows[3] = Ui.MenuRow.separator();
        langPopup = Ui.menuCard(anchor, rows);
    }

    private void applyRootFont() {
        root.setStyle("-fx-background-color: transparent; -fx-font-family: '" + Theme.fontFamily() + "';");
    }

    public void rebuildUi() {
        // Skip rebuilds while launching
        if (launching) {
            pendingRebuild = true;
            return;
        }
        java.util.List<double[]> scrolls = captureScrolls();
        javafx.scene.image.WritableImage snap = snapshotRoot();
        javafx.scene.image.ImageView snapCover = snapshotCover(snap);
        if (snapCover != null) {
            // cover old UI so rebuild never exposes an empty frame
            root.getChildren().add(snapCover);
        }
        String keep = currentKey;
        hidePage(currentPage);
        lastHiddenPage = null;
        // Release the error queue and waiters before rebuilding
        boolean hadModal = modalContent != null;
        Runnable staleHook = modalCloseHook;
        modalContent = null;
        modalCloseHook = null;
        maskFade = null;
        modalExit = null;
        modalEnter = null;
        modalRotate = null;
        if (hadModal) {
            Errors.onModalDismissed();
            if (staleHook != null) {
                try {
                    staleHook.run();
                } catch (Throwable ignored) {
                }
            }
        }
        // Do not rebuild the player; detach and reattach the view
        detachVideoView();
        // keep old UI snapshot while removing everything else
        root.getChildren().removeIf(n -> n != snapCover);
        // Recompute margins from the visible floating button count
        extraShown = -1;
        loadThemeFromSettings();
        applyRootFont();
        buildFrame();
        currentPage = null;
        switchToken++;
        boolean prev = suppressPageEnter;
        suppressPageEnter = true;
        try {
            openPage(keep, false);
        } finally {
            suppressPageEnter = prev;
        }
        if (videoMode() && vidPlayer != null) attachVideoView();
        else refreshVideoBackground(false);
        startWallpaperRotation();
        restoreScrolls(scrolls);
        commitSnapshot(snapCover);
    }

    private javafx.scene.image.WritableImage snapshotRoot() {
        try {
            if (root.getScene() == null || root.getWidth() < 2 || root.getHeight() < 2) return null;
            javafx.scene.SnapshotParameters sp = new javafx.scene.SnapshotParameters();
            sp.setFill(javafx.scene.paint.Color.TRANSPARENT);
            return root.snapshot(sp, null);
        } catch (Throwable t) {
            return null;
        }
    }

    private javafx.scene.image.ImageView snapshotCover(javafx.scene.image.WritableImage snap) {
        if (snap == null) return null;
        javafx.scene.image.ImageView cover = new javafx.scene.image.ImageView(snap);
        cover.setMouseTransparent(true);
        cover.setManaged(false);
        cover.resize(snap.getWidth(), snap.getHeight());
        cover.setTranslateX(0);
        cover.setTranslateY(0);
        return cover;
    }

    private void commitSnapshot(javafx.scene.image.ImageView cover) {
        if (cover == null) return;
        // lay out new UI before dropping cover; no fade
        root.applyCss();
        root.layout();
        root.getChildren().remove(cover);
    }

    private java.util.List<double[]> captureScrolls() {
        java.util.List<javafx.scene.control.ScrollPane> panes = new java.util.ArrayList<>();
        collectScrollPanes(root, panes);
        java.util.List<double[]> out = new java.util.ArrayList<>();
        for (javafx.scene.control.ScrollPane sp : panes) {
            out.add(new double[]{sp.getVvalue(), sp.getHvalue()});
        }
        return out;
    }

    private static void collectScrollPanes(javafx.scene.Node node,
                                           java.util.List<javafx.scene.control.ScrollPane> out) {
        if (node instanceof javafx.scene.control.ScrollPane sp) out.add(sp);
        if (node instanceof javafx.scene.Parent parent) {
            for (javafx.scene.Node child : parent.getChildrenUnmodifiable()) collectScrollPanes(child, out);
        }
    }

    private void restoreScrolls(java.util.List<double[]> scrolls) {
        if (scrolls.isEmpty()) return;
        javafx.application.Platform.runLater(() -> {
            java.util.List<javafx.scene.control.ScrollPane> panes = new java.util.ArrayList<>();
            collectScrollPanes(root, panes);
            int n = Math.min(scrolls.size(), panes.size());
            for (int i = 0; i < n; i++) {
                panes.get(i).setVvalue(scrolls.get(i)[0]);
                panes.get(i).setHvalue(scrolls.get(i)[1]);
            }
        });
    }

    private static boolean isInteractive(Object target) {
        javafx.scene.Node node = target instanceof javafx.scene.Node n ? n : null;
        while (node != null) {
            if (node.getCursor() == javafx.scene.Cursor.HAND) return true;
            if (node.getOnMouseClicked() != null) return true;
            // Plain labels stay draggable; controls capture the drag
            if (node instanceof javafx.scene.control.Label) {
                node = node.getParent();
                continue;
            }
            if (node instanceof javafx.scene.control.Control) return true;
            node = node.getParent();
        }
        return false;
    }

    public void applyThemeFrom(double sceneX, double sceneY) {
        javafx.geometry.Point2D p = root.sceneToLocal(sceneX, sceneY);
        rebuildUi();

        double w = root.getWidth(), h = root.getHeight();
        if (!animationsOn() || w <= 1 || h <= 1) return;

        double maxR = Math.hypot(Math.max(p.getX(), w - p.getX()), Math.max(p.getY(), h - p.getY())) + 8;
        javafx.scene.shape.Circle ring = new javafx.scene.shape.Circle(p.getX(), p.getY(), 0);
        ring.setFill(Theme.accent);
        ring.setStroke(Theme.accentDark);
        ring.setStrokeWidth(2.5);
        ring.setOpacity(0.22);
        ring.setMouseTransparent(true);
        ring.setManaged(false);
        root.getChildren().add(ring);

        javafx.animation.Transition wave = new javafx.animation.Transition() {
            {
                setCycleDuration(Duration.millis(420));
                setInterpolator(javafx.animation.Interpolator.EASE_OUT);
            }

            @Override
            protected void interpolate(double f) {
                ring.setRadius(maxR * f);
                ring.setOpacity(0.22 * (1 - f) * (1 - f));
                ring.setStrokeWidth(2.5 * (1 - 0.6 * f));
            }
        };
        wave.setOnFinished(e -> root.getChildren().remove(ring));
        wave.play();
    }

    private volatile boolean launchCancelled;
    private Timeline launchProgressAnim;
    private Rectangle launchProgressFill;
    private Label launchPercent;
    private Label launchStep;
    private GridPane launchInfoBox;
    private VBox launchHintBox;
    private BorderPane launchPanel;
    private VBox launchInner;
    private Rectangle launchMask;
    private Ui.Loading launchLoading;
    private boolean launching;
    private long lastLaunchEnterAt;
    // Launch generation; stale threads exit by token
    private volatile int launchToken;
    private volatile Process pendingLaunchProcess;
    private volatile boolean launchWindowReady;
    private volatile boolean launchWindowSignal;
    // Raw stdout/stderr lines for crash dialog copy/export; capped at 500 lines.
    private final LogRing launchNativeLines = new LogRing(500);
    private boolean pendingRebuild;

    private String launchServerIp;

    public void launchGame() {
        launchGame(null);
    }

    // Double-press Enter on Home to launch the selected instance
    private boolean handleLaunchEnter() {
        if (!"launch".equals(currentKey) || launching) return false;
        if ((launchLayer != null && launchLayer.isVisible())
                || (modalLayer != null && modalLayer.isVisible())
                || (searchLayer != null && searchLayer.isVisible())) return false;
        long now = System.currentTimeMillis();
        if (now - lastLaunchEnterAt <= 450) {
            lastLaunchEnterAt = 0;
            launchGame();
            return true;
        }
        lastLaunchEnterAt = now;
        toast("启动游戏", "再按一次 Enter 启动当前实例", 0);
        return true;
    }

    public void launchGame(String serverIp) {
        if (launching) return;
        if (!loginRequirementOk()) return;
        this.launchServerIp = serverIp;
        if (launchServerIp == null && data.instance() != null) {
            String auto = data.getInstance("ServerEnter", "").trim();
            if (!auto.isEmpty()) launchServerIp = auto;
        }
        launching = true;
        gameStopRequested = false;
        pendingLaunchProcess = null;
        launchWindowReady = false;
        launchWindowSignal = false;
        Data.Instance ins = data.instance();
        gameSessionInstance = ins;
        gameLaunchStartedAt = System.currentTimeMillis();
        java.util.Map<String, Object> ev = new java.util.HashMap<>();
        ev.put("instance", ins == null ? "" : ins.name);
        ev.put("version", ins == null ? "" : ins.version);
        ev.put("folder", ins == null ? "" : Isolation.run(ins).toString());
        ev.put("loader", ins == null ? "" : InstanceMeta.loader(ins));
        ev.put("loaderVersion", ins == null || ins.loaderVersion == null ? "" : ins.loaderVersion);
        ev.put("server", launchServerIp == null ? "" : launchServerIp);
        Plugins.get().fire(LauncherEvents.GAME_LAUNCH, ev);
        launchLayer.getChildren().clear();
        launchLayer.setVisible(true);
        launchLayer.setPickOnBounds(true);

        launchMask = new Rectangle();
        launchMask.widthProperty().bind(body.widthProperty());
        launchMask.heightProperty().bind(body.heightProperty());
        launchMask.setFill(Color.web("#000000", 0.25));
        launchMask.setOpacity(0);
        FadeTransition maskIn = new FadeTransition(Duration.millis(200), launchMask);
        maskIn.setToValue(1);
        maskIn.play();

        launchPanel = new BorderPane();
        launchPanel.setBackground(Ui.fill(Theme.panelBg(), 0));
        launchPanel.setBorder(new Border(new BorderStroke(Theme.gray3, BorderStrokeStyle.SOLID, CornerRadii.EMPTY,
                new BorderWidths(0, 1, 0, 0))));
        launchPanel.setPrefWidth(364);
        launchPanel.setMaxWidth(0);
        launchPanel.setMinWidth(0);
        launchPanel.setMaxHeight(Double.MAX_VALUE);
        StackPane.setAlignment(launchPanel, Pos.CENTER_LEFT);
        launchPanel.setEffect(new DropShadow(26, 6, 0,
                new Color(Theme.text.getRed(), Theme.text.getGreen(), Theme.text.getBlue(), 0.45)));
        Rectangle launchClip = new Rectangle();
        launchClip.widthProperty().bind(launchPanel.widthProperty());
        launchClip.heightProperty().bind(launchPanel.heightProperty());
        launchPanel.setClip(launchClip);

        launchInner = new VBox(0);
        launchInner.setPadding(new Insets(26, 26, 24, 26));
        launchInner.setPrefWidth(364);
        launchInner.setMaxWidth(364);
        launchInner.setOpacity(0);

        Label title = Ui.bold("正在启动游戏", 23, Theme.accent);
        Region line = new Region();
        line.setMinHeight(2);
        line.setMaxHeight(2);
        line.setMaxWidth(Double.MAX_VALUE);
        line.setBackground(Ui.fill(Theme.accent, 0));
        VBox.setMargin(line, new Insets(2, 0, 0, 0));

        Ui.Loading load = new Ui.Loading(260, 76, "");
        load.start();
        launchLoading = load;
        VBox.setMargin(load, new Insets(6, 0, 2, 0));

        Label name = Ui.label(ins == null ? "未选择版本" : ins.name, 13, Theme.gray2);
        name.setAlignment(Pos.CENTER);
        name.setMaxWidth(Double.MAX_VALUE);
        VBox.setMargin(name, new Insets(4, 0, 0, 0));

        StackPane bar = new StackPane();
        bar.setMaxWidth(Double.MAX_VALUE);
        Rectangle track = new Rectangle();
        track.setHeight(4);
        track.widthProperty().bind(launchInner.widthProperty().subtract(52));
        track.setFill(Color.web(
                String.format("#%02x%02x%02x",
                        (int) (Theme.gray3.getRed() * 255), (int) (Theme.gray3.getGreen() * 255),
                        (int) (Theme.gray3.getBlue() * 255)), 0.25));
        launchProgressFill = new Rectangle();
        launchProgressFill.setHeight(4);
        launchProgressFill.setWidth(0);
        launchProgressFill.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0, Theme.accentLight), new Stop(0.6, Theme.accent)));
        StackPane.setAlignment(launchProgressFill, Pos.CENTER_LEFT);
        bar.getChildren().addAll(track, launchProgressFill);
        VBox.setMargin(bar, new Insets(16, 0, 14, 0));

        GridPane info = new GridPane();
        info.setHgap(8);
        info.setVgap(5);
        info.setMaxWidth(Double.MAX_VALUE);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setHgrow(Priority.ALWAYS);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setHalignment(javafx.geometry.HPos.RIGHT);
        ColumnConstraints c3 = new ColumnConstraints();
        c3.setMinWidth(15);
        ColumnConstraints c4 = new ColumnConstraints();
        c4.setHgrow(Priority.ALWAYS);
        info.getColumnConstraints().addAll(c1, c2, c3, c4);
        info.add(keyLabel("当前步骤"), 1, 0);
        launchStep = valueLabel("准备启动");
        info.add(launchStep, 3, 0);
        info.add(keyLabel("登录方式"), 1, 1);
        info.add(valueLabel(loginMethodText()), 3, 1);
        info.add(keyLabel("启动进度"), 1, 2);
        launchPercent = valueLabel("0 %");
        info.add(launchPercent, 3, 2);

        VBox hintBox = createHintBox();
        VBox.setMargin(hintBox, new Insets(14, 0, 2, 0));
        launchHintBox = hintBox;
        launchInfoBox = info;

        var actions = Ui.buttonRow(10);
        actions.setAlignment(Pos.CENTER_RIGHT);
        StackPane cancel = Ui.button("取消", Ui.BTN_NORMAL, this::cancelLaunch);
        cancel.setMinWidth(70);
        actions.getChildren().add(cancel);
        VBox.setMargin(actions, new Insets(18, 0, 0, 0));

        launchInner.getChildren().addAll(title, line, load, name, bar, info, hintBox, spacerBox(), actions);
        VBox.setVgrow(load, Priority.ALWAYS);
        launchPanel.setCenter(launchInner);
        launchLayer.getChildren().addAll(launchMask, launchPanel);

        launchInner.setScaleX(0.8);
        launchInner.setScaleY(0.8);
        Timeline slide = new Timeline(new KeyFrame(Duration.millis(190),
                new KeyValue(launchPanel.maxWidthProperty(), 364, Interpolator.EASE_OUT)));
        slide.play();
        Timeline fade = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(launchInner.opacityProperty(), 0.0)),
                new KeyFrame(Duration.millis(150), new KeyValue(launchInner.opacityProperty(), 1,
                        Interpolator.EASE_OUT)));
        fade.setDelay(Duration.millis(100));
        fade.play();
        Timeline grow = new Timeline(new KeyFrame(Duration.millis(500),
                new KeyValue(launchInner.scaleXProperty(), 1, Ui.EASE_OUT_BACK_MIDDLE),
                new KeyValue(launchInner.scaleYProperty(), 1, Ui.EASE_OUT_BACK_MIDDLE)));
        grow.setDelay(Duration.millis(100));
        grow.play();
        PauseTransition startProgress = new PauseTransition(Duration.millis(350));
        startProgress.setOnFinished(e -> {
            if (launching) runLaunchProgress(ins);
        });
        startProgress.play();
    }

    static VBox createHintBox() {
        VBox hintBox = new VBox(0);
        hintBox.setAlignment(Pos.TOP_CENTER);
        hintBox.setMaxWidth(300);
        hintBox.setVisible(false);
        hintBox.setManaged(false);
        Border border = new Border(new BorderStroke(
                new Color(Theme.gray1.getRed(), Theme.gray1.getGreen(), Theme.gray1.getBlue(), 0.5),
                BorderStrokeStyle.SOLID, new CornerRadii(3), new BorderWidths(1)));
        Region frame = new Region();
        frame.setBorder(border);
        frame.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        Label title = Ui.label("你知道吗", 12.5, Theme.gray1);
        title.setOpacity(0.5);
        title.setPadding(new Insets(0, 8, 0, 8));
        // Title background covers the border to form a notch
        title.setBackground(Ui.fill(Theme.panelBg(), 0));
        title.setTranslateY(-8);
        StackPane.setAlignment(title, Pos.TOP_CENTER);
        Label text = Ui.label(randomHint(), 12.5, Theme.text);
        text.setWrapText(true);
        text.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        text.setMinWidth(0);
        text.setMaxWidth(278);
        VBox body = new VBox(text);
        body.setPadding(new Insets(21, 11, 10, 11));
        StackPane stack = new StackPane(frame, body, title);
        stack.setMaxWidth(Double.MAX_VALUE);
        hintBox.getChildren().add(stack);
        return hintBox;
    }

    private Region spacerBox() {
        Region r = new Region();
        VBox.setVgrow(r, Priority.ALWAYS);
        r.setMinHeight(30);
        return r;
    }

    private Label keyLabel(String text) {
        Label l = Ui.label(text, 12.5, Theme.text);
        l.setOpacity(0.5);
        return l;
    }

    private Label valueLabel(String text) {
        Label l = Ui.label(text, 12.5, Theme.text);
        return l;
    }

    private static final String[] HINTS = {
            "Minecraft 的钻石剑其实是参考了经典传说中石中剑的造型！(๑•̀ㅂ•́)و",
            "苦力怕是因为代码 Bug 而诞生的，原本作者只是想制作一头猪……",
            "Minecraft 最初只是一个洞穴游戏，后来才变成了沙盒生存游戏。",
            "Enderman = Slender Man + Minecraft。",
            "金苹果曾经需要八个金块来合成，后来才改为八个金锭。",
            "村庄与掠夺更新让村庄拥有了职业与工作站，这一切都源于村民 AI 重写。",
            "红石电路的设计灵感来自于现实中的数字逻辑电路。",
            "Minecraft 的世界生成基于柏林噪声，这就是地形看起来自然的原因……",
            "史蒂夫的默认名字其实来自社区投票，而亚历克斯则来自另一场投票。",
            "在基岩版中，玩家可以利用一些特性实现快速移动，社区称之为管道飞行。",
            "1.16 下界更新重做了整个下界群系，是史上最大的一次维度更新之一。",
            "Minecraft 是全球销量最高的电子游戏，没有之一。٩(ˊᗜˋ*)۶",
            "创造模式的物品栏曾经非常简陋，连搜索框都没有。",
            "潜影贝的设定参考了现实中的装饰性贝壳与收纳箱的混合体。",
            "养蜂人村民的蜂箱会吸引蜜蜂，而且蜜蜂会记住自己的家。(•̀ᴗ•́)"
    };

    private boolean loginRequirementOk() {
        int require = data.getInstanceInt("LoginRequire", 0);
        if (require <= 0) return true;
        Data.Account account = data.account();
        boolean ok;
        String message;
        if (require == 1) {
            ok = account != null && account.online && "msa".equals(account.userType);
            message = Lang.t("该实例要求正版登录，请先切换为正版账户。");
        } else if (require == 2) {
            ok = account != null && ("nide".equals(account.userType)
                    || "legacy".equals(account.userType) && account.online);
            message = Lang.t("该实例要求第三方登录，请先切换为第三方账户。");
        } else {
            ok = account != null && account.online;
            message = Lang.t("该实例不允许离线登录，请先切换为在线账户。");
        }
        if (!ok) {
            toast("登录要求", message, 3);
            return false;
        }
        return true;
    }

    private String loginMethodText() {
        Data.Account a = data.account();
        if (a == null) return "离线登录";
        if (a.online && "msa".equals(a.userType)) return "正版登录";
        if ("nide".equals(a.userType)) return "统一通行证";
        if ("legacy".equals(a.userType)) return "第三方登录";
        return "离线登录";
    }

    private static String randomHint() {
        return Lang.t("你知道吗：") + Lang.t(HINTS[java.util.concurrent.ThreadLocalRandom.current().nextInt(HINTS.length)]);
    }

    private void runLaunchProgress(Data.Instance ins) {
        final int token = ++launchToken;
        launchCancelled = false;
        if (ins == null) {
            Errors.alert("Minecraft 启动失败", new Exception("还没有选择版本，请先在「实例」页选一个版本再启动。"));
            launching = false;
            closeLaunchPanel();
            return;
        }
        Thread thread = new Thread(() -> {
            try {
                data.launchLog.clear();
                launchNativeLines.clear();
                launchStepText("检查版本文件", 0.08);
                if (stale(token)) return;
                String launchVersion = GameLauncher.resolveLaunchVersion(ins);
                java.nio.file.Path json = Isolation.base(ins).resolve("versions")
                        .resolve(launchVersion).resolve(launchVersion + ".json");
                if (!java.nio.file.Files.isRegularFile(json)) {
                    throw new Exception(Lang.t("未找到版本文件 ") + json + Lang.t("，请先在「下载」页安装 ") + launchVersion);
                }
                data.launchLog("启动版本：" + launchVersion);
                data.launchLog("游戏目录：" + Isolation.run(ins) + (Isolation.on(ins) ? "（已隔离）" : "（共用）"));
                hintIsolation(ins);
                launchStepText("校验资源完整性", 0.3);
                if (stale(token)) return;
                boolean deep = GameLauncher.isAbnormalLastLaunch(ins);
                if (deep) data.launchLog("上次启动未正常退出，本次执行完整哈希校验");
                // Completion runs in passes: a fetched parent JSON or asset index exposes more files on the next pass
                for (int pass = 0; pass < 3; pass++) {
                    if (stale(token)) return;
                    java.util.List<GameLauncher.MissingFile> missing = GameLauncher.scanMissing(ins, deep);
                    if (missing.isEmpty()) break;
                    final int total = missing.size();
                    data.launchLog("启动前补全（第 " + (pass + 1) + " 轮）：" + total + " 个文件");
                    launchStepText(Lang.tf("下载缺失文件 %d / %d", 0, total), 0.35);
                    final long[] lastPush = {0};
                    GameLauncher.downloadMissing(missing, p -> {
                        // Coalesce UI updates to one per 100 ms
                        long now = System.currentTimeMillis();
                        if (p < 1 && now - lastPush[0] < 100) return;
                        lastPush[0] = now;
                        Platform.runLater(() -> {
                            if (stale(token)) return;
                            setLaunchProgress(0.35 + p * 0.2);
                            int done = (int) Math.round(p * total);
                            if (launchStep != null) {
                                launchStep.setText(Lang.tf("下载缺失文件 %d / %d",
                                        Math.min(done + 1, total), total));
                            }
                        });
                    }, () -> stale(token));
                    if (pass == 2) {
                        java.util.List<GameLauncher.MissingFile> left = GameLauncher.scanMissing(ins, deep);
                        if (!left.isEmpty()) {
                            StringBuilder sb = new StringBuilder();
                            for (int i = 0; i < Math.min(3, left.size()); i++) {
                                if (i > 0) sb.append(Lang.t("、"));
                                sb.append(left.get(i).desc);
                            }
                            throw new Exception(Lang.tf("启动前补全后仍缺少 %d 个文件：%s", left.size(), sb.toString()));
                        }
                    }
                }
                GameLauncher.clearLaunchMarker(ins);
                // Prepare the renderer component in a visible stage with progress text.
                // On failure, warn and fall back instead of blocking command building with a 52MB sync download.
                int globalRenderer = data.getInt("LaunchAdvanceRenderer", 0);
                int instanceRenderer = data.getInstanceInt("Renderer", RendererSettings.FOLLOW);
                int renderer = RendererSettings.effective(globalRenderer, instanceRenderer);
                if (RendererSettings.applies(renderer) && !Mesa.ready(renderer)) {
                    launchStepText("准备渲染器组件", 0.5);
                    if (stale(token)) return;
                    try {
                        Mesa.ensure(renderer, p -> {
                            if (p < 0 || p > 1 || stale(token)) return;
                            Platform.runLater(() -> {
                                if (!stale(token)) setLaunchProgress(0.5 + p * 0.07);
                            });
                        });
                        data.launchLog("渲染器组件已就绪：" + RendererSettings.item(renderer));
                    } catch (Exception e) {
                        data.launchLog("渲染器组件准备失败，本次启动回退默认渲染器：" + Log.describe(e));
                        Platform.runLater(() -> {
                            if (!stale(token)) toast("渲染器组件下载失败", "本次启动使用默认渲染器", 2);
                        });
                    }
                }
                launchStepText("检查游戏需要的 Java", 0.58);
                if (stale(token)) return;
                JavaCompat.Check compat = JavaCompat.check(ins);
                data.launchLog(Lang.t("检测 Java 与游戏版本匹配") + "：" + compat.detail());
                String resolvedJava = GameLauncher.resolveJava(ins,
                        s -> {
                            data.launchLog(s);
                            Platform.runLater(() -> {
                                if (launchStep != null && !stale(token)) launchStep.setText(s);
                            });
                        },
                        () -> stale(token),
                        p -> Platform.runLater(() -> {
                            if (!stale(token)) setLaunchProgress(0.58 + p * 0.18);
                        }));
                data.launchLog("Java：" + resolvedJava);
                launchStepText("构建启动参数", 0.8);
                if (stale(token)) return;
                launchStepText("启动游戏", 0.88);
                Process process = GameLauncher.launch(ins, launchServerIp, resolvedJava,
                        () -> stale(token), processRef -> onLaunchProcessStarted(processRef, token),
                        line -> onGameLogLine(line, token));
                launchServerIp = null;
                data.launchLog("游戏进程已启动：" + ins.name);
                launchStepText("启动游戏", 0.94);
                if (stale(token)) return;
                // keep panel visible until game window ready; cancel stops process
                if (!GameLauncher.waitForWindow(process, () -> launchWindowSignal, () -> stale(token))) {
                    if (stale(token)) return;
                    if (!process.isAlive()) {
                        int exit = exitCodeOf(process);
                        Platform.runLater(() -> {
                            if (stale(token)) return;
                            if (launchStep != null) launchStep.setText(Lang.t("启动失败"));
                            toast("启动失败", "游戏已退出", 2);
                            closeLaunchPanel();
                            emitLaunchFailedEvent(ins, "before_window", exit, "游戏进程在窗口出现前退出");
                            reportGameCrash(ins, Lang.t("游戏进程在窗口出现前退出"), exit);
                        });
                    }
                    return;
                }
                Platform.runLater(() -> {
                    if (stale(token)) return;
                    if (!process.isAlive()) {
                        int exit = exitCodeOf(process);
                        if (launchStep != null) launchStep.setText(Lang.t("启动失败"));
                        toast("启动失败", "游戏已退出", 2);
                        closeLaunchPanel();
                        emitLaunchFailedEvent(ins, "before_window", exit, "游戏进程在窗口出现前退出");
                        reportGameCrash(ins, Lang.t("游戏进程在窗口出现前退出"), exit);
                        return;
                    }
                    setLaunchProgress(1);
                    if (launchStep != null) launchStep.setText(Lang.t("启动完成"));
                    if (launchPercent != null) launchPercent.setText("100 %");
                    if (launchInfoBox != null) launchInfoBox.setVisible(false);
                    if (launchHintBox != null) {
                        launchHintBox.setVisible(true);
                        launchHintBox.setManaged(true);
                    }
                    ins.lastPlayed = System.currentTimeMillis();
                    data.set("SystemLaunchCount", String.valueOf(data.getInt("SystemLaunchCount", 0) + 1));
                    data.save();
                    onGameStarted(process);
                    toast("游戏已启动", ins.name, 1);
                    PauseTransition wait = new PauseTransition(Duration.millis(700));
                    wait.setOnFinished(ev -> closeLaunchPanel());
                    wait.play();
                });
            } catch (Exception ex) {
                // Cancellation is not an error
                if (ex instanceof java.util.concurrent.CancellationException || stale(token)) return;
                String msg = ex.getMessage() == null ? "未知错误" : ex.getMessage();
                data.launchLog("启动失败：" + msg);
                emitLaunchFailedEvent(ins, "launch", -1, msg);
                Errors.alert("Minecraft 启动失败", ex);
                Platform.runLater(() -> {
                    if (stale(token)) return;
                    if (launchStep != null) launchStep.setText(Lang.t("启动失败"));
                    if (launchPercent != null) launchPercent.setText("");
                    PauseTransition wait = new PauseTransition(Duration.millis(1800));
                    wait.setOnFinished(ev -> closeLaunchPanel());
                    wait.play();
                });
            }
        }, "TCL-Launch");
        thread.setDaemon(true);
        thread.start();
    }

    // Old threads must not write back after cancel or a new launch
    private boolean stale(int token) {
        return launchCancelled || token != launchToken;
    }

    private final java.util.Set<String> isolationHinted = new java.util.HashSet<>();

    private void hintIsolation(Data.Instance ins) {
        if (!Isolation.on(ins)) return;
        java.nio.file.Path run = Isolation.run(ins);
        java.nio.file.Path sharedMods = Isolation.base(ins).resolve("mods");
        if (java.nio.file.Files.isDirectory(run.resolve("mods"))) return;
        if (!java.nio.file.Files.isDirectory(sharedMods)) return;
        if (!isolationHinted.add(ins.name + "|" + run)) return;
        data.launchLog("提示：已开启版本隔离，共享目录的 mods 不会自动复制到 " + run);
        Platform.runLater(() -> toast("版本隔离已开启",
                Lang.tf("本版本的 mods 在 %s 下，共享 mods 未复制", run.getFileName()), 2));
    }

    private void launchStepText(String step, double progress) {
        final String display = Lang.t(step);
        Platform.runLater(() -> {
            if (launchStep == null) return;
            launchStep.setText(display);
            setLaunchProgress(progress);
            data.launchLog(display);
        });
    }

    private long lastLaunchProgressAt;
    private double lastLaunchProgressValue = -1;

    private void setLaunchProgress(double value) {
        if (launchProgressFill == null || launchInner == null) return;
        long now = System.currentTimeMillis();
        // Throttle Timeline creation
        if (value < 1 && now - lastLaunchProgressAt < 120) {
            if (Math.abs(value - lastLaunchProgressValue) < 0.03) return;
        }
        lastLaunchProgressAt = now;
        lastLaunchProgressValue = value;
        double w = launchInner.getWidth() - 52;
        if (w <= 0) w = 260;
        if (launchProgressAnim != null) launchProgressAnim.stop();
        launchProgressAnim = new Timeline(new KeyFrame(Duration.millis(250),
                new KeyValue(launchProgressFill.widthProperty(), Math.max(0, value * w), Interpolator.EASE_BOTH)));
        launchProgressAnim.play();
        if (launchPercent != null) launchPercent.setText(String.format("%.1f %%", value * 100));
    }

    private void emitLaunchFailedEvent(Data.Instance ins, String stage, int exitCode, String message) {
        Plugins.emit(LauncherEvents.GAME_LAUNCH_FAILED,
                "instance", ins == null || ins.name == null ? "" : ins.name,
                "version", ins == null || ins.version == null ? "" : ins.version,
                "stage", stage == null ? "" : stage,
                "exitCode", exitCode,
                "message", message == null ? "" : message);
    }

    public void cancelLaunch() {
        if (!launching) return;
        launchCancelled = true;
        // Expire the old launch thread immediately
        launchToken++;
        Process process = pendingLaunchProcess;
        if (process == null && launchWindowReady) process = gameProcess;
        pendingLaunchProcess = null;
        Data.Instance current = gameSessionInstance != null ? gameSessionInstance : data.instance();
        String name = current == null || current.name == null ? "" : current.name;
        boolean stoppedProcess = process != null && process.isAlive();
        if (stoppedProcess) {
            // cancel must stop spawned game, not just close panel
            gameStopRequested = true;
            Plugins.emit(LauncherEvents.GAME_STOP, "instance", name, "pid", process.pid());
            terminateLaunchProcess(process);
        }
        Plugins.emit(LauncherEvents.GAME_LAUNCH_CANCELLED, "instance", name, "stoppedProcess", stoppedProcess);
        data.log("已取消启动");
        toast("已取消启动", process == null ? "启动流程已取消" : "启动进程已停止", 0);
        closeLaunchPanel();
    }

    private void onLaunchProcessStarted(Process process, int token) {
        if (stale(token)) {
            gameStopRequested = true;
            terminateLaunchProcess(process);
            return;
        }
        pendingLaunchProcess = process;
        if (launchCancelled) {
            gameStopRequested = true;
            terminateLaunchProcess(process);
        }
    }

    private void onGameLogLine(String line, int token) {
        if (line == null) return;
        // Keep the raw line first for the crash dialog's native log; no timestamp or rewrite.
        if (!stale(token)) launchNativeLines.add(line);
        if (stale(token) || launchWindowSignal) return;
        // lines emitted after client window exists
        if (line.contains("Sound engine started")
                || line.contains("OpenAL initialized")
                || (line.contains("Created:") && line.contains("minecraft:textures/atlas"))) {
            launchWindowSignal = true;
        }
    }

    private void terminateLaunchProcess(Process process) {
        if (process == null) return;
        // send termination synchronously; launcher close must not race it
        try {
            process.descendants().forEach(handle -> {
                if (handle.isAlive()) handle.destroyForcibly();
            });
        } catch (Exception ignored) {
        }
        if (process.isAlive()) process.destroyForcibly();
    }

    private void blockLaunchOutsideClick(MouseEvent event) {
        if (!launching || launchPanel == null) return;
        Node target = event.getTarget() instanceof Node node ? node : null;
        while (target != null) {
            if (target == launchPanel) return;
            target = target.getParent();
        }
        event.consume();
    }

    private void closeLaunchPanel() {
        launching = false;
        pendingLaunchProcess = null;
        if (launchLoading != null) {
            launchLoading.stop();
            launchLoading = null;
        }
        if (launchPanel == null) {
            launchLayer.setVisible(false);
            flushPendingRebuild();
            return;
        }
        final int token = launchToken;
        final BorderPane closing = launchPanel;
        FadeTransition maskOut = new FadeTransition(Duration.millis(180), launchMask);
        maskOut.setToValue(0);
        maskOut.play();
        Timeline close = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(launchInner.opacityProperty(), launchInner.getOpacity()),
                        new KeyValue(launchInner.scaleXProperty(), launchInner.getScaleX()),
                        new KeyValue(launchInner.scaleYProperty(), launchInner.getScaleY())),
                new KeyFrame(Duration.millis(80), new KeyValue(launchInner.opacityProperty(), 0)),
                new KeyFrame(Duration.millis(150),
                        new KeyValue(launchInner.scaleXProperty(), 0.8, Ui.EASE_OUT_FLUENT_WEAK),
                        new KeyValue(launchInner.scaleYProperty(), 0.8, Ui.EASE_OUT_FLUENT_WEAK)),
                new KeyFrame(Duration.millis(240), new KeyValue(launchPanel.maxWidthProperty(), 0,
                        Interpolator.EASE_IN)));
        close.setOnFinished(e -> {
            // Do not close the panel when a new launch already started
            if (launchPanel != closing || token != launchToken) return;
            launchLayer.getChildren().clear();
            launchLayer.setVisible(false);
            launchPanel = null;
            launchInner = null;
            flushPendingRebuild();
        });
        close.play();
    }

    private void flushPendingRebuild() {
        if (!pendingRebuild) return;
        pendingRebuild = false;
        rebuildUi();
    }

    public void requestClose() {
        if (closing) return;
        if (launching) {
            toast("正在启动", "请先点击启动面板的取消按钮", 2);
            return;
        }
        List<Tasks.Task> active = Tasks.INSTANCE.active();
        boolean transfer = importPanel != null && importPanel.isBusy();
        int count = active.size() + (transfer ? 1 : 0);
        if (count == 0) {
            closeWindow();
            return;
        }
        if (hasOpenModal()) return;
        StringBuilder msg = new StringBuilder(Lang.tf("当前有 %d 个任务正在运行：\n", count));
        int shown = 0;
        for (Tasks.Task task : active) {
            if (shown >= 5) break;
            msg.append("· ").append(Lang.t(task.title));
            if (task.stage != null && !task.stage.isBlank()) msg.append("（").append(Lang.t(task.stage)).append("）");
            msg.append('\n');
            shown++;
        }
        if (active.size() > shown) msg.append(Lang.tf("· 还有 %d 个任务\n", active.size() - shown));
        if (transfer) msg.append(Lang.t("· 正在导入或导出数据\n"));
        msg.append(Lang.t("\n退出会中断任务并可能留下不完整文件。仍要退出？"));
        Dialogs.confirm(this, "退出启动器", msg.toString(), this::closeWindow, true, () -> {
        });
    }

    public void closeWindow() {
        if (closing) return;
        closing = true;
        Plugins.emit(LauncherEvents.APP_EXIT, "version", Build.VERSION,
                "standard", Protocol.VERSION, "platform", Protocol.PLATFORM_DESKTOP);
        data.log("关闭启动器");
        saveWindowBounds();
        Timeline exit = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(root.opacityProperty(), root.getOpacity()),
                        new KeyValue(frame.scaleXProperty(), 1),
                        new KeyValue(frame.scaleYProperty(), 1),
                        new KeyValue(frame.translateYProperty(), 0),
                        new KeyValue(frame.rotateProperty(), 0)),
                new KeyFrame(Duration.millis(140),
                        new KeyValue(root.opacityProperty(), 0, Interpolator.EASE_OUT)),
                new KeyFrame(Duration.millis(180),
                        new KeyValue(frame.scaleXProperty(), 0.88, Interpolator.EASE_OUT),
                        new KeyValue(frame.scaleYProperty(), 0.88, Interpolator.EASE_OUT),
                        new KeyValue(frame.translateYProperty(), 20, Interpolator.EASE_OUT),
                        new KeyValue(frame.rotateProperty(), 0.6, Interpolator.EASE_OUT)));
        exit.setOnFinished(e -> {
            // Flush synchronously on exit; a queued async save would be lost right after System.exit
            data.flushSave();
            stopVideo();
            if (shellPump != null) shellPump.shutdownNow();
            if (focusTrimTask != null) focusTrimTask.stop();
            if (wallpaperTask != null) wallpaperTask.cancel(false);
            if (wallpaperPump != null) wallpaperPump.shutdownNow();
            if (toastWatchdog != null) toastWatchdog.stop();
            if (launchProgressAnim != null) launchProgressAnim.stop();
            Platform.exit();
            // Platform.exit leaves background threads running; force exit shortly after
            Thread killer = new Thread(() -> {
                try {
                    Thread.sleep(350);
                } catch (InterruptedException ignored) {
                }
                System.exit(0);
            }, "TCL-Exit");
            killer.setDaemon(true);
            killer.start();
        });
        exit.play();
    }

    private void installDropTarget(Scene scene) {
        scene.addEventFilter(javafx.scene.input.DragEvent.DRAG_OVER, e -> {
            var authServer = AuthlibInjectorDnD.parse(e.getDragboard());
            if (authServer.isPresent() && !hasOpenModal()) {
                e.acceptTransferModes(javafx.scene.input.TransferMode.COPY);
                e.consume();
            }
        });
        scene.addEventFilter(javafx.scene.input.DragEvent.DRAG_DROPPED, e -> {
            var authServer = AuthlibInjectorDnD.parse(e.getDragboard());
            if (authServer.isPresent() && !hasOpenModal()) {
                e.setDropCompleted(true);
                e.consume();
                Dialogs.yggdrasilCard(this, authServer.get());
            }
        });
        scene.setOnDragOver(e -> {
            var authServer = AuthlibInjectorDnD.parse(e.getDragboard());
            if (authServer.isPresent() && !hasOpenModal()) {
                e.acceptTransferModes(javafx.scene.input.TransferMode.COPY);
                e.consume();
                return;
            }
            var files = e.getDragboard().getFiles();
            if (!files.isEmpty() && isDropCandidate(files.get(0))) {
                e.acceptTransferModes(javafx.scene.input.TransferMode.COPY);
                if (dropLayer != null) dropLayer.setVisible(true);
                e.consume();
            }
        });
        scene.setOnDragExited(e -> hideDropHint());
        scene.setOnDragDropped(e -> {
            hideDropHint();
            var authServer = AuthlibInjectorDnD.parse(e.getDragboard());
            if (authServer.isPresent() && !hasOpenModal()) {
                e.setDropCompleted(true);
                e.consume();
                Dialogs.yggdrasilCard(this, authServer.get());
                return;
            }
            var files = e.getDragboard().getFiles();
            if (files.isEmpty()) return;
            boolean done = false;
            java.io.File file = files.get(0);
            if (file.isDirectory()) {
                PageInstance.addGameFolder(this, file.toPath());
                done = true;
            } else {
                String name = file.getName().toLowerCase(java.util.Locale.ROOT);
                if (name.endsWith(".zip") || name.endsWith(".mrpack")) {
                    PageInstance.importModpack(this, file.toPath());
                    done = true;
                } else {
                    toast("无法识别拖入的文件", "支持 .zip / .mrpack 整合包或游戏目录", 2);
                }
            }
            e.setDropCompleted(done);
            e.consume();
        });
    }

    private static boolean isDropCandidate(java.io.File file) {
        if (file.isDirectory()) return true;
        String name = file.getName().toLowerCase(java.util.Locale.ROOT);
        return name.endsWith(".zip") || name.endsWith(".mrpack");
    }

    private void hideDropHint() {
        if (dropLayer != null) dropLayer.setVisible(false);
    }

    // Title-bar drag lives on a scene filter so overlays and snapshots cannot block it
    private void installWindowDrag(Scene scene) {
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
            titleDrag = false;
            if (closing || e.getButton() != MouseButton.PRIMARY || titleBar == null) return;
            // Open modals and search layers keep their own outside-click handling
            if (modalLayer != null && modalLayer.isVisible()) return;
            if (searchLayer != null && searchLayer.isVisible()) return;
            javafx.geometry.Point2D p = titleBar.sceneToLocal(e.getSceneX(), e.getSceneY());
            // Fall back to stage size before layout so startup dragging works
            double barW = titleBar.getWidth() > 1 ? titleBar.getWidth() : stage.getWidth();
            double barH = titleBar.getHeight() > 1 ? titleBar.getHeight() : titleBarHeight();
            // Skip clicks outside the title bar or on the top 8px resize edge
            if (p.getX() < 0 || p.getX() > barW) return;
            if (p.getY() < 8 || p.getY() > barH) return;
            if (isInteractive(e.getTarget())) return;
            titleDrag = true;
            dragX = e.getScreenX() - stage.getX();
            dragY = e.getScreenY() - stage.getY();
        });
        scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, e -> {
            if (!titleDrag || closing) return;
            moveWindowTo(e.getScreenX() - dragX, e.getScreenY() - dragY);
        });
        scene.addEventFilter(MouseEvent.MOUSE_RELEASED, e -> titleDrag = false);
    }

    private void installResize(Scene scene) {
        scene.addEventFilter(MouseEvent.MOUSE_MOVED, e -> {
            if (closing) return;
            int edge = edgeAt(e.getSceneX(), e.getSceneY());
            scene.setCursor(cursorFor(edge));
        });
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
            int edge = edgeAt(e.getSceneX(), e.getSceneY());
            if (edge != 0 && e.getButton() == MouseButton.PRIMARY) {
                resizeEdge = edge;
                pressSceneX = e.getScreenX();
                pressSceneY = e.getScreenY();
                startW = stage.getWidth();
                startH = stage.getHeight();
                startX = stage.getX();
                startY = stage.getY();
            }
        });
        scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, e -> {
            if (resizeEdge == 0) return;
            double dx = e.getScreenX() - pressSceneX;
            double dy = e.getScreenY() - pressSceneY;
            javafx.geometry.Rectangle2D vb = screenForWindow(startX, startY, startW, startH);
            double minW = Math.max(320, stage.getMinWidth()), minH = Math.max(240, stage.getMinHeight());
            double maxW = Math.max(minW, vb.getWidth() - SCREEN_EDGE_MARGIN);
            double maxH = Math.max(minH, vb.getHeight() - SCREEN_EDGE_MARGIN);
            if ((resizeEdge & 1) != 0) {
                stage.setWidth(Math.min(maxW, Math.max(minW, startW + dx)));
            }
            if ((resizeEdge & 2) != 0) {
                double nw = Math.min(maxW, Math.max(minW, startW - dx));
                stage.setX(Math.max(vb.getMinX(), startX + (startW - nw)));
                stage.setWidth(nw);
            }
            if ((resizeEdge & 4) != 0) {
                stage.setHeight(Math.min(maxH, Math.max(minH, startH + dy)));
            }
            if ((resizeEdge & 8) != 0) {
                double nh = Math.min(maxH, Math.max(minH, startH - dy));
                stage.setY(Math.max(vb.getMinY(), startY + (startH - nh)));
                stage.setHeight(nh);
            }
        });
        scene.addEventFilter(MouseEvent.MOUSE_RELEASED, e -> {
            if (resizeEdge != 0) {
                resizeEdge = 0;
                fitWindowToScreen(true);
            }
        });
    }

    private int edgeAt(double x, double y) {
        double w = stage.getScene().getWidth(), h = stage.getScene().getHeight();
        boolean left = x < 8, right = x > w - 8, top = y < 8, bottom = y > h - 8;
        int e = 0;
        if (right) e |= 1;
        if (left) e |= 2;
        if (bottom) e |= 4;
        if (top) e |= 8;
        return e;
    }

    private Cursor cursorFor(int edge) {
        return switch (edge) {
            case 1, 2 -> Cursor.H_RESIZE;
            case 4, 8 -> Cursor.V_RESIZE;
            case 1 | 4, 2 | 8 -> Cursor.SE_RESIZE;
            case 1 | 8, 2 | 4 -> Cursor.NE_RESIZE;
            default -> Cursor.DEFAULT;
        };
    }

    public void openSetup(String section) {
        pendingSetupSection = section;
        openPage("setup", true);
    }

    public void openVersionSelect() {
        openPage("versions", true);
    }

    public void openInstanceSetup() {
        openPage("instanceSetup", true);
    }

    public void openResourceDetail(ResourceInfo info) {
        pendingResource = info;
        openPage("resourceDetail", true);
    }
}
