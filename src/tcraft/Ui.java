package tcraft;

import javafx.animation.AnimationTimer;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.effect.DropShadow;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.paint.CycleMethod;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.FontWeight;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;

public final class Ui {

    public static final int BTN_NORMAL = 0;
    public static final int BTN_THEME = 1;
    public static final int BTN_HIGHLIGHT = 2;
    public static final int BTN_RED = 3;
    public static final int BTN_DARK = 4;

    private Ui() {
    }

    // SPLINE control points must lie in [0,1].
    public static Interpolator fluentOut(final double p) {
        return new Interpolator() {
            @Override
            protected double curve(double t) {
                return 1 - Math.pow(1 - t, p);
            }
        };
    }

    public static Interpolator fluentIn(final double p) {
        return new Interpolator() {
            @Override
            protected double curve(double t) {
                return Math.pow(t, p);
            }
        };
    }

    public static Interpolator backOut(final double p) {
        return new Interpolator() {
            @Override
            protected double curve(double t) {
                return 1 - Math.pow(1 - t, p) * Math.cos(1.5 * Math.PI * t);
            }
        };
    }

    public static final Interpolator EASE_OUT_FLUENT = fluentOut(3);
    public static final Interpolator EASE_OUT_FLUENT_WEAK = fluentOut(2);
    public static final Interpolator EASE_OUT_FLUENT_STRONG = fluentOut(4);
    public static final Interpolator EASE_OUT_BACK = backOut(2);
    public static final Interpolator EASE_OUT_BACK_MIDDLE = backOut(1.5);

    public static final Interpolator EASE_OUT_FLUENT_EXTRA = fluentOut(5);
    public static final Interpolator EASE_IN_FLUENT_WEAK = fluentIn(2);
    public static final Interpolator EASE_IN_FLUENT = fluentIn(3);

    // Sidebar item X (-25 to 0): two additive lanes, 200 ms smooth and 300 ms back-out.
    public static final Interpolator LEFT_ITEM_ENTER_CURVE = new Interpolator() {
        @Override
        protected double curve(double t) {
            double s = Math.min(1, t * 1.5);
            return (5 * easeOutP(3, s) + 20 * easeBackP(2, t)) / 25;
        }
    };

    // Content item Y (-16 to 0): two additive lanes, 250 ms smooth and 350 ms back-out.
    public static final Interpolator RIGHT_ITEM_ENTER_CURVE = new Interpolator() {
        @Override
        protected double curve(double t) {
            double s = Math.min(1, t * 1.4);
            return (5 * easeOutP(3, s) + 11 * easeBackP(1.5, t)) / 16;
        }
    };

    // Check bar grow fraction: 40 percent in 200 ms smooth plus 60 percent in 300 ms back-out.
    public static final Interpolator BAR_GROW_CURVE = new Interpolator() {
        @Override
        protected double curve(double t) {
            double s = Math.min(1, t * 1.5);
            return 0.4 * easeOutP(2, s) + 0.6 * easeBackP(2, t);
        }
    };

    // Floating button show scale (0 to 1) over 500 ms with two additive lanes.
    public static final Interpolator FLOAT_BTN_SHOW_CURVE = new Interpolator() {
        @Override
        protected double curve(double t) {
            return 0.3 * easeOutP(2, t) + 0.7 * easeBackP(2, t);
        }
    };

    static double easeOutP(double p, double t) {
        return 1 - Math.pow(1 - t, p);
    }

    static double easeBackP(double p, double t) {
        return 1 - Math.pow(1 - t, p) * Math.cos(1.5 * Math.PI * t);
    }

    public static Label label(String text, double size, Color color) {
        Label l = new Label(Lang.t(text));
        l.setFont(Theme.font(size));
        l.setTextFill(color);
        return l;
    }

    public static Label bold(String text, double size, Color color) {
        Label l = new Label(Lang.t(text));
        l.setFont(Theme.font(size, true));
        l.setTextFill(color);
        return l;
    }

    public static Label semi(String text, double size, Color color) {
        Label l = new Label(Lang.t(text));
        l.setFont(Theme.font(size, FontWeight.SEMI_BOLD));
        l.setTextFill(color);
        return l;
    }

    public static Label wrap(Label label, double width) {
        label.setWrapText(true);
        label.setMaxWidth(width);
        return label;
    }

    public static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        VBox.setVgrow(r, Priority.ALWAYS);
        return r;
    }

    public static HBox pager(int page, int totalPages, int totalItems,
                             java.util.function.IntConsumer onPage) {
        int pages = Math.max(1, totalPages);
        int cur = Math.max(0, Math.min(page, pages - 1));
        HBox bar = new HBox(8);
        bar.setAlignment(Pos.CENTER_RIGHT);
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.setPadding(new Insets(8, 6, 2, 6));
        Label info = label(Lang.tf("第 %d / %d 页 · 共 %d 项", cur + 1, pages, totalItems), 11.5, Theme.gray2);
        StackPane prev = button("上一页", BTN_NORMAL, () -> {
            if (cur > 0) onPage.accept(cur - 1);
        });
        StackPane next = button("下一页", BTN_NORMAL, () -> {
            if (cur + 1 < pages) onPage.accept(cur + 1);
        });
        if (cur <= 0) {
            prev.setOpacity(0.4);
            prev.setMouseTransparent(true);
        }
        if (cur + 1 >= pages) {
            next.setOpacity(0.4);
            next.setMouseTransparent(true);
        }
        bar.getChildren().addAll(info, spacer(), prev, next);
        return bar;
    }

    public static ComboBox<String> pageSizeBox(int current) {
        int[] sizes = {10, 15, 20, 30, 50, 100};
        int selected = 0;
        for (int i = 0; i < sizes.length; i++) {
            if (sizes[i] == current) selected = i;
        }
        ComboBox<String> cb = combo(new String[]{"10", "15", "20", "30", "50", "100"}, selected);
        // 68 was too narrow: theme padding plus the arrow elided "100" into "..."
        cb.setPrefWidth(92);
        cb.setMinWidth(92);
        cb.setMaxWidth(92);
        cb.setPrefHeight(28);
        return cb;
    }

    public static void dropFiles(Node node, java.util.function.Consumer<List<java.nio.file.Path>> action) {
        node.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) {
                e.acceptTransferModes(javafx.scene.input.TransferMode.COPY);
            }
            e.consume();
        });
        node.setOnDragDropped(e -> {
            boolean done = false;
            if (e.getDragboard().hasFiles()) {
                List<java.nio.file.Path> paths = new ArrayList<>();
                for (java.io.File file : e.getDragboard().getFiles()) paths.add(file.toPath());
                if (!paths.isEmpty()) {
                    done = true;
                    action.accept(paths);
                }
            }
            e.setDropCompleted(done);
            e.consume();
        });
    }

    public static HBox row(double spacing, Node... nodes) {
        HBox h = new HBox(spacing, nodes);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    public static VBox vbox(double spacing, Node... nodes) {
        return new VBox(spacing, nodes);
    }

    public static StackPane stack(Node... nodes) {
        return new StackPane(nodes);
    }

    public static Region line(Color color, double height) {
        Region r = new Region();
        r.setMinHeight(height);
        r.setMaxHeight(height);
        r.setBackground(fill(color, 0));
        return r;
    }

    public static final class Card extends StackPane {
        public final VBox content;
        public final HBox header;
        private final Label titleLabel;
        private final Node chevron;
        private final javafx.scene.transform.Rotate chevronRot =
                new javafx.scene.transform.Rotate(0, 7, 7);
        private Timeline chevronAnim;
        private boolean collapsed;
        private boolean collapsible;
        private Timeline toggleAnim;
        private Runnable lazyContent;
        private boolean lazyBuilt;

        public Card(String title) {
            if (title == null) title = "";
            setBackground(glassFill(12));
            setBorder(glassBorder(12));
            setAlignment(Pos.TOP_LEFT);
            setMaxWidth(Double.MAX_VALUE);
            setMinWidth(0);
            // Clipping cuts off DropShadow.

            VBox root = new VBox();
            root.setMaxWidth(Double.MAX_VALUE);
            root.setMinWidth(0);
            header = new HBox(8);
            header.setAlignment(Pos.CENTER_LEFT);
            header.setMaxWidth(Double.MAX_VALUE);
            header.setMinWidth(0);
            header.setPadding(new Insets(12, 15, 10, 15));
            titleLabel = bold(title, 13, Theme.text);
            chevron = Theme.icon("chevron-down", 14, Theme.text);
            chevron.getTransforms().add(chevronRot);
            chevron.setOpacity(0);
            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            header.getChildren().addAll(titleLabel, sp, chevron);
            content = new VBox();
            content.setMaxWidth(Double.MAX_VALUE);
            content.setMinWidth(0);
            content.setPadding(new Insets(0, 15, 14, 15));
            root.getChildren().addAll(header, content);
            if (title.isEmpty()) {
                header.setVisible(false);
                header.setManaged(false);
                content.setPadding(new Insets(14, 15, 14, 15));
            }
            getChildren().add(root);

            Region shine = new Region();
            shine.setMouseTransparent(true);
            shine.setMaxHeight(40);
            StackPane.setAlignment(shine, Pos.TOP_CENTER);
            shine.setBackground(new Background(new BackgroundFill(
                    new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                            new Stop(0, Color.web("#ffffff", 0.26)), new Stop(0.55, Color.web("#ffffff", 0.04)),
                            new Stop(1, Color.TRANSPARENT)), new CornerRadii(11, 11, 0, 0, false), Insets.EMPTY)));
            shine.setVisible(!title.isEmpty());
            getChildren().add(shine);

            if (!title.isEmpty()) {
                header.setCursor(Cursor.HAND);
                header.setOnMouseClicked(e -> {
                    if (collapsible) toggle();
                });
            }

            // Keep the same shadow on hover so the card does not deepen on enter.
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_ENTERED, e -> titleLabel.setTextFill(Theme.accentText()));
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> titleLabel.setTextFill(Theme.text));
        }

        public void add(Node... nodes) {
            content.getChildren().addAll(nodes);
        }

        public void setLazyContent(Runnable builder) {
            this.lazyContent = builder;
        }

        private void ensureContent() {
            if (lazyContent != null && !lazyBuilt) {
                lazyBuilt = true;
                lazyContent.run();
            }
        }

        public void setSpacing(double s) {
            content.setSpacing(s);
        }

        public void setContentPadding(Insets insets) {
            content.setPadding(insets);
        }

        public void setCollapsible(boolean value) {
            collapsible = value;
            chevron.setOpacity(value ? 1 : 0);
            if (!value) collapsed = false;
            updateChevron();
        }

        public void setCollapsed(boolean value) {
            setCollapsible(true);
            if (collapsed == value) return;
            stopToggleAnimation();
            collapsed = value;
            content.setOpacity(1);
            content.setTranslateY(0);
            if (value) {
                content.setVisible(false);
                content.setManaged(false);
                resetContentHeight();
            } else {
                ensureContent();
                content.setVisible(true);
                content.setManaged(true);
                resetContentHeight();
            }
            updateChevron();
        }

        public void toggle() {
            if (!collapsible) return;
            boolean builtNow = lazyContent != null && !lazyBuilt;
            ensureContent();
            if (builtNow) {
                // Animate after one layout frame.
                javafx.application.Platform.runLater(this::runToggle);
            } else {
                runToggle();
            }
        }

        private void runToggle() {
            boolean collapse = !collapsed;
            double liveHeight = content.isManaged() ? content.getHeight() : 0;
            boolean wasAnimating = toggleAnim != null;
            stopToggleAnimation();
            applyCss();
            content.applyCss();
            // measure against the card width, prefHeight subtracts the content padding
            double available = getWidth() > 1 ? getWidth() : Math.max(120, content.getWidth());
            double full = Math.max(20, content.prefHeight(available));
            double startH = wasAnimating ? liveHeight : (collapse ? full : 0);
            startH = Math.min(Math.max(0, startH), full);
            content.setVisible(true);
            content.setManaged(true);
            // a shrinking box does not clip its rows, so bind a clip to its live height
            javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle();
            clip.widthProperty().bind(content.widthProperty());
            clip.heightProperty().bind(content.heightProperty());
            content.setClip(clip);

            content.setOpacity(1);
            content.setTranslateY(0);
            int ms = Math.max(1, aniMs(collapse ? 150 : 180));
            double endH = collapse ? 0 : full;
            content.setMinHeight(startH);
            content.setMaxHeight(startH);
            Timeline t = new Timeline(
                    new KeyFrame(Duration.ZERO,
                            new KeyValue(content.minHeightProperty(), startH),
                            new KeyValue(content.maxHeightProperty(), startH)),
                    new KeyFrame(Duration.millis(ms),
                            new KeyValue(content.minHeightProperty(), endH, collapse ? Interpolator.EASE_IN : Interpolator.EASE_OUT),
                            new KeyValue(content.maxHeightProperty(), endH, collapse ? Interpolator.EASE_IN : Interpolator.EASE_OUT)));
            t.setOnFinished(e -> {
                if (collapse) finishCollapse();
                else {
                    resetContentHeight();
                    content.setClip(null);
                    toggleAnim = null;
                }
            });
            toggleAnim = t;
            t.play();
            collapsed = collapse;
            updateChevron();
        }

        private void resetContentHeight() {
            content.setMinHeight(Region.USE_COMPUTED_SIZE);
            content.setMaxHeight(Region.USE_COMPUTED_SIZE);
        }

        private void finishCollapse() {
            content.setVisible(false);
            content.setManaged(false);
            resetContentHeight();
            content.setOpacity(1);
            content.setTranslateY(0);
            content.setCache(false);
            content.setClip(null);
            toggleAnim = null;
            collapsed = true;
            updateChevron();
        }

        private void stopToggleAnimation() {
            if (toggleAnim != null) {
                toggleAnim.stop();
                toggleAnim = null;
            }
            resetContentHeight();
            content.setCache(false);
            content.setClip(null);
        }

        private void updateChevron() {
            double target = collapsed ? 0 : 180;
            if (chevronAnim != null) {
                chevronAnim.stop();
                chevronAnim = null;
            }
            if (getScene() == null || Math.abs(chevronRot.getAngle() - target) < 0.01) {
                chevronRot.setAngle(target);
                return;
            }
            Timeline t = new Timeline(new KeyFrame(Duration.millis(Math.max(1, aniMs(180))),
                    new KeyValue(chevronRot.angleProperty(), target, EASE_OUT_FLUENT)));
            chevronAnim = t;
            t.play();
        }

        public Label titleLabel() {
            return titleLabel;
        }
    }

    public static Card card(String title) {
        return new Card(title);
    }

    public static Card card(String title, Node... nodes) {
        Card c = new Card(title);
        c.setSpacing(6);
        c.add(nodes);
        return c;
    }

    public static VBox pageHead(String title, String subtitle) {
        VBox head = new VBox(5);
        head.setAlignment(Pos.TOP_LEFT);
        Label sub = label(subtitle, 13, Theme.text);
        sub.setOpacity(0.55);
        head.getChildren().addAll(bold(title, 30, Theme.text), sub);
        return head;
    }

    public static void pageHeader(VBox page, String title, String subtitle, double bottom) {
        VBox head = pageHead(title, subtitle);
        VBox.setMargin(head, new Insets(0, 0, bottom, 0));
        page.getChildren().add(head);
    }

    // FlowPane wraps at the available width, so buttons stay inside narrow dialogs.
    // Wide windows look like the old right-aligned HBox; short space wraps to the next line.
    public static FlowPane buttonRow(double gap, Node... children) {
        FlowPane row = new FlowPane(gap, gap);
        row.setAlignment(Pos.CENTER_RIGHT);
        row.setMinWidth(0);
        row.setMaxWidth(Double.MAX_VALUE);
        if (children != null && children.length > 0) row.getChildren().addAll(children);
        return row;
    }

    public static StackPane button(String text, int type) {
        return button(text, type, null);
    }

    public static StackPane button(String text, int type, Runnable action) {
        StackPane pane = new StackPane();
        Label lab = bold(text, 13, Color.WHITE);
        lab.setAlignment(Pos.CENTER);
        pane.getChildren().add(lab);
        pane.setPadding(new Insets(6, 18, 6, 18));
        pane.setMinHeight(34);
        pane.setCursor(Cursor.HAND);
        pane.setAlignment(Pos.CENTER);
        final Color baseBg;
        final Color baseBorder;
        final Color hoverBg;
        final Color hoverBorder;
        final Color textColor;
        final Color hoverText;
        switch (type) {
            case BTN_THEME -> {
                baseBg = Theme.accentDark;
                baseBorder = Color.TRANSPARENT;
                hoverBg = Theme.accent;
                hoverBorder = Color.TRANSPARENT;
                textColor = Color.WHITE;
                hoverText = Color.WHITE;
            }
            case BTN_RED -> {
                baseBg = Theme.halfWhite;
                baseBorder = Theme.redDark;
                hoverBg = Theme.redBack;
                hoverBorder = Theme.red;
                textColor = Theme.redDark;
                hoverText = Theme.red;
            }
            case BTN_DARK -> {
                baseBg = Theme.darkBtnBg;
                baseBorder = Color.WHITE;
                hoverBg = Theme.darkBtnHover;
                hoverBorder = Color.WHITE;
                textColor = Color.WHITE;
                hoverText = Color.WHITE;
            }
            case BTN_HIGHLIGHT -> {
                baseBg = Theme.halfWhite;
                baseBorder = Theme.accentDark;
                hoverBg = Theme.brush7;
                hoverBorder = Theme.accent;
                textColor = Theme.accentDark;
                hoverText = Theme.accent;
            }
            default -> {
                baseBg = Theme.halfWhite;
                baseBorder = Theme.text;
                hoverBg = Theme.brush7;
                hoverBorder = Theme.accent;
                textColor = Theme.text;
                hoverText = Theme.accent;
            }
        }
        lab.setTextFill(textColor);
        pane.setBackground(fill(baseBg, 6));
        pane.setBorder(type == BTN_THEME ? null : border(baseBorder, 6, 1));
        int inMs = 100;
        int outMs = type == BTN_THEME ? 100 : 200;
        pane.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_ENTERED, e -> {
            if (pane.isDisabled()) return;
            animateBg(pane, baseBg, hoverBg, inMs, EASE_OUT_FLUENT);
            if (type != BTN_THEME) animateBorder(pane, baseBorder, hoverBorder, inMs);
            tweenTextFill(pane, lab, textColor, hoverText, inMs);
        });
        pane.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> {
            if (pane.isDisabled()) return;
            animateBg(pane, hoverBg, baseBg, outMs, EASE_OUT_FLUENT);
            if (type != BTN_THEME) animateBorder(pane, hoverBorder, baseBorder, outMs);
            tweenTextFill(pane, lab, hoverText, textColor, outMs);
        });
        pressFeedback(pane, 0.955);
        pane.disabledProperty().addListener((o, was, now) -> {
            if (now) {
                if (type == BTN_THEME) {
                    animateBg(pane, Theme.accentDark, Theme.accentDark, 1);
                    lab.setTextFill(Theme.accentPale);
                } else if (type == BTN_DARK) {
                    lab.setTextFill(Theme.accentPale2);
                } else {
                    animateBorder(pane, baseBorder, Theme.gray4, outMs);
                    lab.setTextFill(Theme.gray4);
                }
            } else {
                if (type == BTN_THEME) {
                    animateBg(pane, Theme.accentDark, Theme.accentDark, 1);
                    lab.setTextFill(Color.WHITE);
                } else if (type == BTN_DARK) {
                    lab.setTextFill(Color.WHITE);
                } else {
                    animateBorder(pane, Theme.gray4, baseBorder, inMs);
                    lab.setTextFill(textColor);
                }
            }
        });
        if (action != null) pane.setOnMouseClicked(e -> action.run());
        return pane;
    }

    public static void animateBg(Region region, Color from, Color to, int ms) {
        animateBg(region, from, to, ms, null);
    }

    static boolean isDisplayed(Node n) {
        if (n == null || !n.isVisible()) return false;
        javafx.scene.Scene scene = n.getScene();
        if (scene == null) return false;
        javafx.stage.Window w = scene.getWindow();
        if (w != null && (!w.isShowing() || (w instanceof javafx.stage.Stage st && st.isIconified()))) {
            return false;
        }
        for (Node p = n.getParent(); p != null; p = p.getParent()) {
            if (!p.isVisible()) return false;
        }
        return true;
    }

    // Re-evaluates a runnable whenever this node, an ancestor or its window visibility changes.
    static void watchDisplayed(Node node, Runnable onChange) {
        new DisplayWatch(node, onChange);
    }

    private static final class DisplayWatch {
        final Node node;
        final Runnable onChange;
        final java.util.Map<Node, javafx.beans.value.ChangeListener<Boolean>> vis = new java.util.HashMap<>();
        final java.util.Map<Node, javafx.beans.value.ChangeListener<javafx.scene.Parent>> ancestors =
                new java.util.HashMap<>();
        final java.util.Map<javafx.stage.Window, javafx.beans.value.ChangeListener<Boolean>> wins =
                new java.util.HashMap<>();
        boolean refreshing;

        DisplayWatch(Node node, Runnable onChange) {
            this.node = node;
            this.onChange = onChange;
            node.parentProperty().addListener((o, a, b) -> refresh());
            node.sceneProperty().addListener((o, a, b) -> refresh());
            refresh();
        }

        void refresh() {
            if (refreshing) return;
            refreshing = true;
            try {
                for (var e : vis.entrySet()) e.getKey().visibleProperty().removeListener(e.getValue());
                vis.clear();
                for (var e : ancestors.entrySet()) e.getKey().parentProperty().removeListener(e.getValue());
                ancestors.clear();
                for (var e : wins.entrySet()) {
                    e.getKey().showingProperty().removeListener(e.getValue());
                    if (e.getKey() instanceof javafx.stage.Stage st) st.iconifiedProperty().removeListener(e.getValue());
                }
                wins.clear();
                for (Node p = node; p != null; p = p.getParent()) {
                    javafx.beans.value.ChangeListener<Boolean> vl = (o, a, b) -> onChange.run();
                    p.visibleProperty().addListener(vl);
                    vis.put(p, vl);
                    if (p != node) {
                        javafx.beans.value.ChangeListener<javafx.scene.Parent> pl = (o, a, b) -> refresh();
                        p.parentProperty().addListener(pl);
                        ancestors.put(p, pl);
                    }
                }
                // Detached nodes drop all external listeners; scene reattachment rebinds everything.
                javafx.stage.Window w = node.getScene() == null ? null : node.getScene().getWindow();
                if (w != null) {
                    javafx.beans.value.ChangeListener<Boolean> wl = (o, a, b) -> onChange.run();
                    w.showingProperty().addListener(wl);
                    if (w instanceof javafx.stage.Stage st) st.iconifiedProperty().addListener(wl);
                    wins.put(w, wl);
                }
            } finally {
                refreshing = false;
            }
            onChange.run();
        }
    }

    // Stop the old animation first.
    static void startExclusive(Node owner, Object slot, javafx.animation.Animation t) {
        stopExclusive(owner, slot);
        owner.getProperties().put(slot, t);
        t.setOnFinished(e -> {
            if (owner.getProperties().get(slot) == t) owner.getProperties().remove(slot);
        });
        t.play();
    }

    private static void stopExclusive(Node owner, Object slot) {
        Object old = owner.getProperties().remove(slot);
        if (old instanceof javafx.animation.Animation running) running.stop();
    }

    public static void animateBg(Region region, Color from, Color to, int ms, Interpolator ease) {
        javafx.animation.Transition t = new javafx.animation.Transition() {
            {
                setCycleDuration(Duration.millis(Math.max(1, ms)));
                if (ease != null) setInterpolator(ease);
            }

            @Override
            protected void interpolate(double frac) {
                Color c = from.interpolate(to, frac);
                region.setBackground(fill(c, corner(region.getBackground())));
            }
        };
        startExclusive(region, "uiBgAnim", t);
    }

    private static double corner(Background bg) {
        if (bg == null || bg.getFills().isEmpty()) return 8;
        return bg.getFills().get(0).getRadii().getTopLeftHorizontalRadius();
    }

    public static void animateBorder(Region region, Color from, Color to, int ms) {
        javafx.animation.Transition t = new javafx.animation.Transition() {
            {
                setCycleDuration(Duration.millis(ms));
            }

            @Override
            protected void interpolate(double frac) {
                Color c = from.interpolate(to, frac);
                double r = 8;
                if (region.getBorder() != null && !region.getBorder().getStrokes().isEmpty()) {
                    BorderStroke s = region.getBorder().getStrokes().get(0);
                    r = s.getRadii().getTopLeftHorizontalRadius();
                }
                region.setBorder(border(c, r, 1));
            }
        };
        startExclusive(region, "uiBorderAnim", t);
    }

    public static void pressFeedback(Node node, double pressed) {
        pressFeedback(node, pressed, false);
    }

    public static void pressFeedback(Node node, double pressed, boolean popRelease) {
        node.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> {
            if (node.isDisabled()) return;
            node.getProperties().put("uiPressDown", Boolean.TRUE);
            double s0 = node.getScaleX();
            if (popRelease) {
                scaleTween(node, "uiPressScale", pressed, 400, 0, f -> s0 + (pressed - s0) * easeOutP(4, f));
            } else {
                scaleTween(node, "uiPressScale", pressed - 0.01, 700, 0,
                        f -> s0 + (pressed - s0) * easeOutP(5, Math.min(1, f * 700 / 80)) - 0.01 * easeOutP(3, f));
            }
        });
        node.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> {
            Object down = node.getProperties().remove("uiPressDown");
            if (!(down instanceof Boolean b && b)) return;
            releasePressScale(node, popRelease);
        });
        node.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> {
            Object down = node.getProperties().remove("uiPressDown");
            if (!(down instanceof Boolean b && b)) return;
            double s0 = node.getScaleX();
            double p = popRelease ? 3 : 4;
            scaleTween(node, "uiPressScale", 1, popRelease ? 250 : 800, 0, f -> s0 + (1 - s0) * easeOutP(p, f));
        });
        // Buttons often disable immediately on click; never leave them shrunk or stuck in pressed state.
        node.disabledProperty().addListener((o, a, disabled) -> {
            if (!disabled) return;
            Object down = node.getProperties().remove("uiPressDown");
            if (down instanceof Boolean b && b) releasePressScale(node, popRelease);
        });
        node.visibleProperty().addListener((o, a, visible) -> {
            if (visible) return;
            node.getProperties().remove("uiPressDown");
            scaleTween(node, "uiPressScale", 1, 1, 0, f -> 1);
        });
    }

    private static void releasePressScale(Node node, boolean popRelease) {
        double s0 = node.getScaleX();
        if (popRelease) {
            scaleTween(node, "uiPressScale", 1, 250, 0,
                    f -> s0 + (1.05 - s0) * easeBackP(2, f) - 0.05 * easeOutP(4, f));
        } else {
            scaleTween(node, "uiPressScale", 1, 300, 10, f -> s0 + (1 - s0) * easeOutP(3, f));
        }
    }

    private static void scaleTween(Node node, String slot, double endScale, int ms, int delayMs,
                                   java.util.function.DoubleUnaryOperator scaleAt) {
        if (Data.get().getInt("UiAnimSpeed", 100) <= 0 || node.getScene() == null) {
            stopExclusive(node, slot);
            node.setScaleX(endScale);
            node.setScaleY(endScale);
            return;
        }
        javafx.animation.Transition t = new javafx.animation.Transition() {
            { setCycleDuration(Duration.millis(Math.max(1, aniMs(ms)))); }

            @Override
            protected void interpolate(double frac) {
                double s = scaleAt.applyAsDouble(frac);
                node.setScaleX(s);
                node.setScaleY(s);
            }
        };
        if (delayMs > 0) t.setDelay(Duration.millis(aniMs(delayMs)));
        startExclusive(node, slot, t);
    }

    static void tweenTextFill(Node owner, Label lab, Color from, Color to, int ms) {
        javafx.animation.Transition t = new javafx.animation.Transition() {
            {
                setCycleDuration(Duration.millis(Math.max(1, ms)));
            }

            @Override
            protected void interpolate(double f) {
                lab.setTextFill(from.interpolate(to, f));
            }
        };
        // startExclusive already plays it; playing twice restarts the tween from 0
        startExclusive(owner, "uiTextFill", t);
    }

    public static final class MenuRow {
        final String title;
        final String icon;
        final Runnable action;
        final boolean sep;
        final boolean keepOpen;

        private MenuRow(String title, String icon, Runnable action, boolean sep, boolean keepOpen) {
            this.title = title;
            this.icon = icon;
            this.action = action;
            this.sep = sep;
            this.keepOpen = keepOpen;
        }

        public static MenuRow of(String title, String icon, Runnable action) {
            return new MenuRow(title, icon, action, false, false);
        }

        public static MenuRow submenu(String title, String icon, Runnable action) {
            return new MenuRow(title, icon, action, false, true);
        }

        public static MenuRow separator() {
            return new MenuRow(null, null, null, true, false);
        }
    }

    private static javafx.stage.Popup activeMenu;

    public static javafx.stage.Popup activeMenu() {
        return activeMenu;
    }

    public static VBox menuRows(MenuRow... rows) {
        VBox box = new VBox(0);
        for (MenuRow row : rows) {
            if (row.sep) {
                Region sep = new Region();
                sep.setMinHeight(1);
                sep.setMaxHeight(1);
                sep.setBackground(fill(Theme.gray6, 0));
                VBox.setMargin(sep, new Insets(5, 8, 5, 8));
                box.getChildren().add(sep);
                continue;
            }
            Node rowIcon = (row.icon == null || row.icon.isBlank()) ? null : Theme.icon(row.icon, 16, Theme.text);
            ListItem item = new ListItem(rowIcon, Lang.t(row.title), null, 36);
            item.setOnMouseClicked(e -> {
                if (!row.keepOpen) closeMenuCard(activeMenu);
                if (row.action != null) row.action.run();
            });
            box.getChildren().add(item);
        }
        return box;
    }

    public static javafx.stage.Popup menuCard(javafx.scene.Node anchor, MenuRow... rows) {
        VBox card = menuCardShell(210);
        card.getChildren().addAll(menuRows(rows).getChildren());
        return showMenuCard(anchor, card);
    }

    public static javafx.stage.Popup menuCardAt(javafx.scene.Node anchor, double screenX, double screenY,
                                                MenuRow... rows) {
        VBox card = menuCardShell(210);
        card.getChildren().addAll(menuRows(rows).getChildren());
        return showMenuCardAt(anchor, new javafx.geometry.BoundingBox(screenX, screenY, 0, 0), card);
    }

    // Room for the shadow.
    private static final double MENU_SHADOW_PAD = 14;

    private static VBox menuCardShell(double width) {
        VBox card = new VBox(0);
        card.setPadding(new Insets(7));
        // Real width is filled in by showMenuCard.
        card.setMinWidth(width);
        card.setBackground(fill(popupBg(), 12));
        card.setBorder(border(Color.color(Theme.text.getRed(), Theme.text.getGreen(), Theme.text.getBlue(), 0.08), 12, 1));
        card.setEffect(Theme.shadow(20, 4, 0.28, Theme.text));
        return card;
    }

    public static Color popupBg() {
        int pct = Data.get().getInt("UiMenuOpacity", 100);
        pct = Math.max(0, Math.min(100, pct));
        Color base = Theme.cardBg;
        // Overlay base color 0.85.
        double alpha = Math.max(base.getOpacity(), 0.85) * pct / 100.0;
        if (pct > 0) alpha = Math.max(alpha, 0.30);
        return Color.color(base.getRed(), base.getGreen(), base.getBlue(), alpha);
    }

    // Usable area is the window/screen intersection.
    private static javafx.geometry.Rectangle2D menuArea(javafx.stage.Window owner,
                                                       javafx.geometry.Rectangle2D screen) {
        if (owner instanceof javafx.stage.Stage) {
            javafx.stage.Stage st = (javafx.stage.Stage) owner;
            double x = st.getX(), y = st.getY(), w = st.getWidth(), h = st.getHeight();
            if (w > 100 && h > 100 && !Double.isNaN(x) && !Double.isNaN(y)) {
                double minX = Math.max(screen.getMinX(), x);
                double minY = Math.max(screen.getMinY(), y);
                double maxX = Math.min(screen.getMaxX(), x + w);
                double maxY = Math.min(screen.getMaxY(), y + h);
                if (maxX - minX > 160 && maxY - minY > 160) {
                    return new javafx.geometry.Rectangle2D(minX, minY, maxX - minX, maxY - minY);
                }
            }
        }
        return screen;
    }

    private static double calcMaxMenuHeight(javafx.geometry.Bounds ab,
                                            javafx.geometry.Rectangle2D area) {
        double below = area.getMaxY() - ab.getMaxY() - 16;
        double above = ab.getMinY() - area.getMinY() - 16;
        double usable = Math.max(below, above);
        if (usable < 200) usable = area.getHeight() - 32; // Use the whole area when anchor coordinates are invalid
        return Math.max(160, Math.min(usable - 48, area.getHeight() - 80));
    }

    private static javafx.stage.Popup showMenuCard(javafx.scene.Node anchor, VBox card) {
        javafx.geometry.Bounds ab = anchor.localToScreen(anchor.getBoundsInLocal());
        if (ab == null) ab = new javafx.geometry.BoundingBox(0, 0, 0, 0);
        return presentMenuCard(anchor, ab, card, false);
    }

    private static javafx.stage.Popup showMenuCardAt(javafx.scene.Node anchor, javafx.geometry.Bounds point, VBox card) {
        return presentMenuCard(anchor, point, card, true);
    }

    private static javafx.stage.Popup presentMenuCard(javafx.scene.Node anchor, javafx.geometry.Bounds ab,
                                                      VBox card, boolean atPoint) {
        javafx.stage.Popup popup = new javafx.stage.Popup();
        popup.setAutoHide(true);
        popup.setHideOnEscape(true);
        card.getProperties().put("popup", popup);

        javafx.geometry.Rectangle2D screen = screenOf(ab);
        javafx.stage.Window owner = anchor.getScene() == null ? null : anchor.getScene().getWindow();
        javafx.geometry.Rectangle2D area = menuArea(owner, screen);

        MenuBox box = layoutMenu(card, ab, area);
        box.visual.setOpacity(0);
        box.visual.setScaleX(0.94);
        box.visual.setScaleY(0.94);
        box.visual.setTranslateY(10);
        box.visual.getProperties().put("menuAnchor", anchor);
        popup.getContent().add(box.visual);

        double[] xy = atPoint ? placeMenuAtPoint(box, ab, area) : placeMenu(box, ab, area);
        if (owner != null) popup.show(owner, xy[0], xy[1]);
        else popup.show(anchor, xy[0], xy[1]);

        activeMenu = popup;
        popup.setOnHidden(e -> {
            if (activeMenu == popup) activeMenu = null;
        });
        attachThemeCss(box.visual);
        expandIn(box.visual);
        return popup;
    }

    public static void swapMenuCard(javafx.stage.Popup popup, javafx.scene.Node content, double width) {
        if (popup == null || !popup.isShowing() || popup.getContent().isEmpty()) return;
        javafx.scene.Node old = popup.getContent().get(0);
        javafx.scene.Node anchor = (javafx.scene.Node) old.getProperties().get("menuAnchor");
        if (anchor == null) return;

        VBox card = menuCardShell(width);
        card.getChildren().add(content);

        javafx.geometry.Bounds ab = anchor.localToScreen(anchor.getBoundsInLocal());
        if (ab == null) ab = new javafx.geometry.BoundingBox(0, 0, 0, 0);
        javafx.geometry.Rectangle2D screen = screenOf(ab);
        javafx.stage.Window owner = anchor.getScene() == null ? null : anchor.getScene().getWindow();
        javafx.geometry.Rectangle2D area = menuArea(owner, screen);

        MenuBox box = layoutMenu(card, ab, area);
        box.visual.setOpacity(0);
        box.visual.getProperties().put("menuAnchor", anchor);

        // Changing width requires reopening the Popup.
        boolean widthChanged = Math.abs(popup.getWidth() - box.vw) > 1;
        popup.getContent().set(0, box.visual);
        popup.setHeight(box.vh);
        double[] xy = placeMenu(box, ab, area);
        if (widthChanged && owner != null) {
            popup.hide();
            popup.show(owner, xy[0], xy[1]);
            activeMenu = popup;
        } else {
            popup.setX(xy[0]);
            popup.setY(xy[1]);
        }
        attachThemeCss(box.visual);

        javafx.animation.Timeline in = new javafx.animation.Timeline(
                new javafx.animation.KeyFrame(javafx.util.Duration.ZERO,
                        new javafx.animation.KeyValue(box.visual.opacityProperty(), 0)),
                new javafx.animation.KeyFrame(javafx.util.Duration.millis(110),
                        new javafx.animation.KeyValue(box.visual.opacityProperty(), 1)));
        in.play();
    }

    // Content node and popup size.
    private static final class MenuBox {
        javafx.scene.layout.Pane visual;
        double w;
        double vw;
        double vh;
    }

    private static MenuBox layoutMenu(VBox card, javafx.geometry.Bounds ab,
                                     javafx.geometry.Rectangle2D area) {
        // prefWidth excludes minWidth.
        card.setMinWidth(Region.USE_COMPUTED_SIZE);
        double naturalMin = card.minWidth(-1);
        double w = Math.max(210, Math.max(naturalMin, card.prefWidth(-1)));
        w = Math.min(w, Math.max(220, area.getWidth() - 48));
        card.setMinWidth(w);
        card.setPrefWidth(w);
        card.setMaxWidth(w);

        double contentH = card.prefHeight(w);
        double panelH = Math.min(contentH, calcMaxMenuHeight(ab, area));

        MenuBox box = new MenuBox();
        box.w = w;
        box.vw = w + MENU_SHADOW_PAD * 2;
        box.vh = panelH + MENU_SHADOW_PAD * 2;
        // Hide the scrollbar when everything fits.
        box.visual = scrollShell(card, w, panelH, contentH);
        return box;
    }

    private static double[] placeMenu(MenuBox box, javafx.geometry.Bounds ab,
                                      javafx.geometry.Rectangle2D area) {
        double pad = MENU_SHADOW_PAD;
        // Take the first position that fits.
        double xRight = ab.getMaxX() - box.w - pad;
        double xLeft = ab.getMinX() - pad;
        double yBelow = ab.getMaxY() + 2 - pad;
        double yAbove = ab.getMinY() - box.vh - 2 + pad;
        double[] xs = {xRight, xRight, xLeft, xLeft};
        double[] ys = {yBelow, yAbove, yBelow, yAbove};
        for (int i = 0; i < xs.length; i++) {
            if (xs[i] >= area.getMinX() + 4 && xs[i] + box.vw <= area.getMaxX() - 4
                    && ys[i] >= area.getMinY() + 4 && ys[i] + box.vh <= area.getMaxY() - 4) {
                return new double[]{xs[i], ys[i]};
            }
        }
        return new double[]{
                Math.max(area.getMinX() + 4, Math.min(xRight, area.getMaxX() - box.vw - 4)),
                Math.max(area.getMinY() + 4, Math.min(yBelow, area.getMaxY() - box.vh - 4))};
    }

    private static double[] placeMenuAtPoint(MenuBox box, javafx.geometry.Bounds point,
                                             javafx.geometry.Rectangle2D area) {
        double panelH = box.vh - MENU_SHADOW_PAD * 2;
        double vx = point.getMinX();
        if (vx + box.w > area.getMaxX() - 4) vx = point.getMinX() - box.w;
        double vy = point.getMinY();
        if (vy + panelH > area.getMaxY() - 4) vy = point.getMinY() - panelH;
        vx = Math.max(area.getMinX() + 4, Math.min(vx, area.getMaxX() - box.w - 4));
        vy = Math.max(area.getMinY() + 4, Math.min(vy, area.getMaxY() - panelH - 4));
        return new double[]{vx - MENU_SHADOW_PAD, vy - MENU_SHADOW_PAD};
    }

    private static void attachThemeCss(javafx.scene.Node visual) {
        // Popup has its own scene; attach CSS manually.
        try {
            if (visual.getScene() != null && Theme.css() != null) {
                visual.getScene().getStylesheets().setAll(Theme.css().toExternalForm());
            }
        } catch (Exception ignored) {
        }
    }

    // Draw the scroll shell ourselves; ScrollPane clips the background.
    private static javafx.scene.layout.Pane scrollShell(VBox card, double w, double viewH, double contentH) {
        final double pad = MENU_SHADOW_PAD;
        final double vw = w + pad * 2;
        final double vh = viewH + pad * 2;
        final boolean scrollable = contentH > viewH + 0.5;

        javafx.scene.layout.Pane root = new javafx.scene.layout.Pane();
        root.setMinSize(vw, vh);
        root.setPrefSize(vw, vh);
        root.setMaxSize(vw, vh);
        // Keep children from stretching bounds.
        root.setClip(new Rectangle(vw, vh));

        javafx.scene.layout.Pane view = new javafx.scene.layout.Pane();
        view.setManaged(false);
        view.resizeRelocate(pad, pad, w, viewH);
        Rectangle clip = new Rectangle(w, viewH);
        clip.setArcWidth(24);
        clip.setArcHeight(24);
        view.setClip(clip);

        // Shadow uses its own backing layer.
        javafx.scene.layout.Region back = new javafx.scene.layout.Region();
        back.setManaged(false);
        back.resizeRelocate(pad, pad, w, viewH);
        back.setBackground(fill(popupBg(), 12));
        back.setEffect(Theme.shadow(20, 4, 0.28, Theme.text));
        root.getChildren().add(back);

        root.getChildren().add(view);

        card.setLayoutX(0);
        card.setLayoutY(0);
        card.setPrefHeight(contentH);
        card.setEffect(null); // Backing plate owns the shadow; drawing it here clips edges
        view.getChildren().add(card);

        final double barW = 5;
        final double barX = pad + w - barW - 4;
        final double trackY = pad + 8;
        final double trackH = Math.max(20, viewH - 16);
        final double thumbH = Math.max(32, trackH * viewH / Math.max(viewH, contentH));
        final double maxScroll = Math.max(1, contentH - viewH);

        javafx.scene.layout.Region track = new javafx.scene.layout.Region();
        track.setManaged(false);
        track.setVisible(scrollable);
        track.setBackground(fill(Color.color(Theme.text.getRed(), Theme.text.getGreen(),
                Theme.text.getBlue(), 0.06), barW / 2.0));
        track.resizeRelocate(barX, trackY, barW, trackH);
        root.getChildren().add(track);

        javafx.scene.layout.Region thumb = new javafx.scene.layout.Region();
        thumb.setManaged(false);
        thumb.setVisible(scrollable);
        thumb.setCursor(Cursor.HAND);
        thumb.setBackground(fill(Color.color(Theme.accent.getRed(), Theme.accent.getGreen(),
                Theme.accent.getBlue(), 0.62), barW / 2.0));
        root.getChildren().add(thumb);

        final double[] off = {0};
        Runnable apply = () -> {
            card.setLayoutY(-off[0]);
            double ty = trackY + (trackH - thumbH) * (off[0] / maxScroll);
            thumb.resizeRelocate(barX, ty, barW, thumbH);
        };
        apply.run();

        if (scrollable) {
            root.setOnScroll(e -> {
                if (e.getDeltaY() == 0) return;
                off[0] = Math.max(0, Math.min(maxScroll, off[0] - e.getDeltaY()));
                apply.run();
                e.consume();
            });

            final double[] drag = new double[2];
            thumb.setOnMousePressed(e -> {
                drag[0] = e.getSceneY();
                drag[1] = off[0];
                e.consume();
            });
            thumb.setOnMouseDragged(e -> {
                double span = Math.max(1, trackH - thumbH);
                off[0] = Math.max(0, Math.min(maxScroll,
                        drag[1] + (e.getSceneY() - drag[0]) / span * maxScroll));
                apply.run();
                e.consume();
            });
        }
        return root;
    }

    private static javafx.geometry.Rectangle2D screenOf(javafx.geometry.Bounds screenBounds) {
        if (screenBounds != null) {
            for (javafx.stage.Screen s : javafx.stage.Screen.getScreensForRectangle(
                    screenBounds.getMinX(), screenBounds.getMinY(),
                    Math.max(1, screenBounds.getWidth()), Math.max(1, screenBounds.getHeight()))) {
                return s.getVisualBounds();
            }
        }
        return javafx.stage.Screen.getPrimary().getVisualBounds();
    }

    private static void expandIn(javafx.scene.Node card) {
        if (!Data.get().getBool("UiMenuAnimation", true)) {
            card.setOpacity(1);
            card.setScaleX(1);
            card.setScaleY(1);
            card.setTranslateY(0);
            return;
        }
        javafx.animation.Timeline in = new javafx.animation.Timeline(
                new javafx.animation.KeyFrame(javafx.util.Duration.ZERO,
                        new javafx.animation.KeyValue(card.opacityProperty(), 0),
                        new javafx.animation.KeyValue(card.scaleXProperty(), 0.94),
                        new javafx.animation.KeyValue(card.scaleYProperty(), 0.94),
                        new javafx.animation.KeyValue(card.translateYProperty(), 10)),
                new javafx.animation.KeyFrame(javafx.util.Duration.millis(130),
                        new javafx.animation.KeyValue(card.opacityProperty(), 1)),
                new javafx.animation.KeyFrame(javafx.util.Duration.millis(220),
                        new javafx.animation.KeyValue(card.scaleXProperty(), 1, EASE_OUT_BACK_MIDDLE),
                        new javafx.animation.KeyValue(card.scaleYProperty(), 1, EASE_OUT_BACK_MIDDLE),
                        new javafx.animation.KeyValue(card.translateYProperty(), 0, EASE_OUT_FLUENT)));
        in.play();
    }

    public static void closeMenuCard(javafx.stage.Popup popup) {
        if (popup == null || !popup.isShowing()) return;
        javafx.scene.Node card = popup.getContent().isEmpty() ? null : popup.getContent().get(0);
        if (card == null) {
            popup.hide();
            return;
        }
        javafx.animation.Timeline out = new javafx.animation.Timeline(
                new javafx.animation.KeyFrame(javafx.util.Duration.ZERO,
                        new javafx.animation.KeyValue(card.opacityProperty(), card.getOpacity())),
                new javafx.animation.KeyFrame(javafx.util.Duration.millis(80),
                        new javafx.animation.KeyValue(card.opacityProperty(), 0)),
                new javafx.animation.KeyFrame(javafx.util.Duration.millis(90),
                        new javafx.animation.KeyValue(card.scaleXProperty(), 0.96),
                        new javafx.animation.KeyValue(card.scaleYProperty(), 0.96)));
        out.setOnFinished(e -> popup.hide());
        out.play();
    }

    // Inline buttons do not bubble events.
    public static StackPane listAction(String icon, double size, double iconSize, String tooltip, Runnable action) {
        StackPane pane = iconButton(icon, size, iconSize, tooltip, null);
        pane.setOnMouseClicked(e -> {
            if (e.getButton() != javafx.scene.input.MouseButton.PRIMARY) return;
            e.consume();
            if (action != null && !pane.isDisabled()) action.run();
        });
        return pane;
    }

    public static StackPane iconButton(String icon, double size, double iconSize, String tooltip, Runnable action) {
        Node glyph = Theme.icon(icon, iconSize, Color.web("#808080"));
        StackPane pane = new StackPane(glyph);
        pane.setPrefSize(size, size);
        pane.setMinSize(size, size);
        pane.setMaxSize(size, size);
        pane.setCursor(Cursor.HAND);
        pane.setBackground(fill(Color.TRANSPARENT, 1000));
        if (tooltip != null) tooltip(pane, tooltip);
        pane.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_ENTERED, e -> {
            pane.setBackground(fill(Color.web("#ffffff", 50 / 255.0), 1000));
            tweenTint(pane, glyph, Color.web("#808080"), Theme.accent, 120);
        });
        pane.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> {
            pane.setBackground(fill(Color.TRANSPARENT, 1000));
            tweenTint(pane, glyph, Theme.accent, Color.web("#808080"), 150);
        });
        pressFeedback(pane, 0.9, true);
        if (action != null) pane.setOnMouseClicked(e -> action.run());
        return pane;
    }

    public static HBox iconTextButton(String icon, String text, boolean highlight, Runnable action) {
        HBox pane = new HBox(7);
        pane.setAlignment(Pos.CENTER_LEFT);
        pane.setMinHeight(27);
        pane.setPrefHeight(27);
        pane.setMaxHeight(27);
        pane.setPadding(new Insets(0, 12, 0, 12));
        pane.setBackground(fill(Theme.semiTransparent, 4));
        pane.setCursor(Cursor.HAND);
        Node glyph = Theme.icon(icon, 16, highlight ? Theme.accent : Theme.text);
        Label lab = label(text, 13, highlight ? Theme.accent : Theme.text);
        final Color baseFg = highlight ? Theme.accent : Theme.text;
        pane.getChildren().addAll(glyph, lab);
        pane.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_ENTERED, e -> {
            if (isDisabledNode(pane)) return;
            animateBg(pane, Theme.semiTransparent, Theme.listHoverBg, aniMs(100));
            colorTween(pane, "uiIconTint", c -> tint(glyph, c), baseFg, Theme.accent, aniMs(100));
            colorTween(pane, "uiLabelText", c -> lab.setTextFill(c), baseFg, Theme.accent, aniMs(100));
        });
        pane.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> {
            animateBg(pane, Theme.listHoverBg, Theme.semiTransparent, aniMs(150));
            colorTween(pane, "uiIconTint", c -> tint(glyph, c), Theme.accent, baseFg, aniMs(150));
            colorTween(pane, "uiLabelText", c -> lab.setTextFill(c), Theme.accent, baseFg, aniMs(150));
        });
        pane.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_PRESSED,
                e -> animateBg(pane, pane.getBackground() == null ? Theme.halfWhite : Theme.listHoverBg,
                        Theme.accentPale2, aniMs(70)));
        pane.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> {
            boolean over = pane.isHover();
            animateBg(pane, Theme.accentPale2, over ? Theme.listHoverBg : Theme.semiTransparent, aniMs(100));
            if (!over) {
                colorTween(pane, "uiIconTint", c -> tint(glyph, c), Theme.accent, baseFg, aniMs(150));
                colorTween(pane, "uiLabelText", c -> lab.setTextFill(c), Theme.accent, baseFg, aniMs(150));
            }
        });
        pane.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, e -> {
            if (isDisabledNode(pane)) return;
            if (action != null) action.run();
        });
        pressFeedback(pane, 0.97);
        pane.disabledProperty().addListener((o, was, now) -> {
            Color c = now ? Theme.gray5 : baseFg;
            tint(glyph, c);
            lab.setTextFill(c);
        });
        return pane;
    }

    private static boolean isDisabledNode(Node n) {
        return n.isDisabled();
    }

    public static StackPane iconButtonWhite(String icon, double size, double iconSize, String tooltip, Runnable action) {
        Node glyph = Theme.icon(icon, iconSize, Theme.accentPale3);
        StackPane pane = new StackPane(glyph);
        pane.setPrefSize(size, size);
        pane.setMinSize(size, size);
        pane.setMaxSize(size, size);
        pane.setCursor(Cursor.HAND);
        pane.setBackground(fill(Color.TRANSPARENT, 1000));
        if (tooltip != null) tooltip(pane, tooltip);
        boolean danger = "x".equals(icon);
        Color hoverFg = danger ? Theme.red : Theme.accent;
        pane.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_ENTERED, e -> {
            javafx.animation.Transition t = new javafx.animation.Transition() {
                {
                    setCycleDuration(Duration.millis(Math.max(1, aniMs(120))));
                }

                @Override
                protected void interpolate(double f) {
                    pane.setBackground(fill(Color.color(1, 1, 1, f * 50 / 255.0), 1000));
                }
            };
            t.play();
            tweenTint(pane, glyph, Theme.accentPale3, hoverFg, aniMs(120));
        });
        pane.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> {
            Color from = pane.getBackground() != null && !pane.getBackground().getFills().isEmpty()
                    ? (Color) pane.getBackground().getFills().get(0).getFill() : Color.TRANSPARENT;
            javafx.animation.Transition t = new javafx.animation.Transition() {
                {
                    setCycleDuration(Duration.millis(Math.max(1, aniMs(150))));
                }

                @Override
                protected void interpolate(double f) {
                    pane.setBackground(fill(Color.color(1, 1, 1, from.getOpacity() * (1 - f)), 1000));
                }
            };
            t.play();
            tweenTint(pane, glyph, hoverFg, Theme.accentPale3, aniMs(150));
        });
        pressFeedback(pane, 0.84, true);
        if (action != null) pane.setOnMouseClicked(e -> action.run());
        return pane;
    }

    static void tweenTint(Node owner, Node glyph, Color from, Color to, int ms) {
        javafx.animation.Transition t = new javafx.animation.Transition() {
            {
                setCycleDuration(Duration.millis(Math.max(1, ms)));
            }

            @Override
            protected void interpolate(double f) {
                tint(glyph, from.interpolate(to, f));
            }
        };
        // startExclusive already plays it; playing twice restarts the tween from 0
        startExclusive(owner, "uiIconTint", t);
    }

    public static final class ListItem extends HBox {
        public final Label title;
        public final Label info;
        private final Region check;
        private final List<Node> actions = new java.util.ArrayList<>();
        private boolean selected;
        private boolean hover;
        private boolean hoverAnimEnabled = true;
        private double currentBarHeight;
        private Color currentBack = Color.TRANSPARENT;

        public ListItem(Node icon, String text, String infoText, double height) {
            super(0);
            setAlignment(Pos.CENTER_LEFT);
            setMinHeight(height);
            setPrefHeight(height);
            setMaxHeight(height);
            setCursor(Cursor.HAND);
            setBackground(fill(Color.TRANSPARENT, 4));
            setMaxWidth(Double.MAX_VALUE);
            check = new Region();
            check.setMinWidth(5);
            check.setPrefWidth(5);
            check.setMaxWidth(5);
            check.setMinHeight(0);
            check.setPrefHeight(0);
            check.setMaxHeight(0);
            check.setOpacity(0);
            check.setBackground(fill(Theme.accent, 2.5));
            HBox.setMargin(check, new Insets(0, 0, 0, -1));
            getChildren().add(check);
            if (icon != null) {
                HBox iconBox = new HBox(icon);
                iconBox.setAlignment(Pos.CENTER);
                iconBox.setMinWidth(34);
                iconBox.setPrefWidth(34);
                iconBox.setMaxWidth(34);
                HBox.setMargin(iconBox, new Insets(0, 9, 0, 2));
                getChildren().add(iconBox);
            }
            VBox texts = new VBox(1);
            texts.setAlignment(Pos.CENTER_LEFT);
            texts.setMinWidth(0);
            texts.setMaxWidth(Double.MAX_VALUE);
            title = label(text, height < 40 ? 13 : 14, Theme.text);
            title.setMinWidth(0);
            title.setMaxWidth(Double.MAX_VALUE);
            title.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
            texts.getChildren().add(title);
            info = label(infoText == null ? "" : infoText, 11.5, Theme.gray2);
            info.setMinWidth(0);
            info.setMaxWidth(Double.MAX_VALUE);
            info.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
            info.setVisible(infoText != null && !infoText.isEmpty());
            info.setManaged(info.isVisible());
            texts.getChildren().add(info);
            HBox.setHgrow(texts, Priority.ALWAYS);
            getChildren().add(texts);
            setPadding(new Insets(0, 4, 0, 1));
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_ENTERED, e -> {
                hover = true;
                if (hoverAnimEnabled) {
                    animateBack(hoverFill(), 120);
                    scaleTo(1, 144);
                }
                refreshActionButtons();
            });
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> {
                hover = false;
                if (hoverAnimEnabled) {
                    animateBack(Color.TRANSPARENT, 180);
                    scaleTo(1, 540);
                }
                refreshActionButtons();
            });
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> {
                if (!hoverAnimEnabled || selected) return;
                animateBack(pressFill(), 120);
                scaleTo(0.98, 108);
            });
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> {
                if (!hoverAnimEnabled) return;
                animateBack(hover ? hoverFill() : Color.TRANSPARENT, 120);
                scaleTo(1, 144);
            });
        }

        public void setHoverAnimEnabled(boolean value) {
            hoverAnimEnabled = value;
            if (value) {
                if (hover) animateBack(hoverFill(), 120);
                refreshActionButtons();
            }
        }

        private Color hoverFill() {
            return Theme.listHoverBg;
        }

        private Color pressFill() {
            return Theme.accentPale2;
        }

        private void animateBack(Color to, int ms) {
            Color from = currentBack;
            currentBack = to;
            if (Data.get().getInt("UiAnimSpeed", 100) <= 0) {
                setBackground(fill(to, 4));
                return;
            }
            javafx.animation.Transition t = new javafx.animation.Transition() {
                { setCycleDuration(Duration.millis(Math.max(1, aniMs(ms)))); }

                @Override protected void interpolate(double f) {
                    setBackground(fill(from.interpolate(to, f), 4));
                }
            };
            t.setInterpolator(EASE_OUT_FLUENT);
            startExclusive(this, "uiListBack", t);
        }

        private void scaleTo(double target, int ms) {
            if (Data.get().getInt("UiAnimSpeed", 100) <= 0) {
                setScaleX(target);
                setScaleY(target);
                return;
            }
            Timeline tl = new Timeline(
                    new KeyFrame(Duration.millis(Math.max(1, aniMs(ms))),
                            new KeyValue(scaleXProperty(), target, EASE_OUT_FLUENT),
                            new KeyValue(scaleYProperty(), target, EASE_OUT_FLUENT)));
            startExclusive(this, "uiListScale", tl);
        }

        public void setSelected(boolean value) {
            if (selected == value) {
                applyFgNow();
                refreshActionButtons();
                return;
            }
            selected = value;
            animateSelection();
        }

        public boolean isSelected() {
            return selected;
        }

        public void addAction(Node action) {
            actions.add(action);
            action.setOpacity(Data.get().getBool("UiListButtonsAlwaysShow", false) ? 1 : 0);
            getChildren().add(action);
            refreshActionButtons();
        }

        private void refreshActionButtons() {
            boolean always = Data.get().getBool("UiListButtonsAlwaysShow", false);
            boolean show = hover || always;
            for (Node n : actions) {
                n.setOpacity(show ? 1 : 0);
                n.setMouseTransparent(!show);
            }
        }

        private void applyFgNow() {
            title.setTextFill(selected ? Theme.accent : Theme.text);
            info.setTextFill(selected ? Theme.accentLight : Theme.gray2);
        }

        private double barTarget() {
            double h = getHeight() > 1 ? getHeight() : getPrefHeight();
            return Math.max(0, h - 12);
        }

        private void animateSelection() {
            refreshActionButtons();
            Color fgTarget = selected ? Theme.accent : Theme.text;
            Color infoTarget = selected ? Theme.accentLight : Theme.gray2;
            double barTo = selected ? barTarget() : 0;
            if (getScene() == null || Data.get().getInt("UiAnimSpeed", 100) <= 0 || Performance.lowEnd()) {
                currentBarHeight = barTo;
                check.setMinHeight(barTo);
                check.setMaxHeight(barTo);
                check.setOpacity(selected ? 1 : 0);
                applyFgNow();
                return;
            }
            double barFrom = currentBarHeight;
            javafx.animation.Transition barH = new javafx.animation.Transition() {
                { setCycleDuration(Duration.millis(Math.max(1, aniMs(selected ? 300 : 120)))); }

                @Override
                protected void interpolate(double f) {
                    double v = selected
                            ? barFrom + (barTo - barFrom) * (0.4 * easeOutP(2, Math.min(1, f * 1.5)) + 0.6 * easeBackP(2, f))
                            : barFrom + (barTo - barFrom) * Math.pow(f, 2);
                    currentBarHeight = v;
                    check.setMinHeight(v);
                    check.setMaxHeight(v);
                }
            };
            startExclusive(this, "listCheckH", barH);

            Timeline barOp = new Timeline();
            if (selected) {
                barOp.getKeyFrames().addAll(
                        new KeyFrame(Duration.ZERO, new KeyValue(check.opacityProperty(), check.getOpacity())),
                        new KeyFrame(Duration.millis(Math.max(1, aniMs(30))),
                                new KeyValue(check.opacityProperty(), 1, Interpolator.LINEAR)));
            } else {
                barOp.getKeyFrames().addAll(
                        new KeyFrame(Duration.ZERO, new KeyValue(check.opacityProperty(), check.getOpacity())),
                        new KeyFrame(Duration.millis(aniMs(40)), new KeyValue(check.opacityProperty(), check.getOpacity())),
                        new KeyFrame(Duration.millis(Math.max(1, aniMs(110))),
                                new KeyValue(check.opacityProperty(), 0, Interpolator.LINEAR)));
            }
            startExclusive(this, "listCheckOp", barOp);

            Color fgFrom = title.getTextFill() instanceof Color c ? c : Theme.text;
            Color infoFrom = info.getTextFill() instanceof Color c ? c : Theme.gray2;
            javafx.animation.Transition fg = new javafx.animation.Transition() {
                { setCycleDuration(Duration.millis(Math.max(1, aniMs(selected ? 200 : 120)))); }

                @Override
                protected void interpolate(double f) {
                    title.setTextFill(fgFrom.interpolate(fgTarget, f));
                    info.setTextFill(infoFrom.interpolate(infoTarget, f));
                }
            };
            startExclusive(this, "listFg", fg);
        }
    }

    public static void tint(Node node, Color color) {
        if (node instanceof Pane pane) {
            for (Node child : pane.getChildren()) tint(child, color);
        } else if (node instanceof javafx.scene.Group group) {
            for (Node child : group.getChildren()) tint(child, color);
        } else if (node instanceof javafx.scene.shape.Shape shape) {
            if (shape.getFill() != null && !(shape.getFill() instanceof Color c && c.getOpacity() == 0)) {
                shape.setFill(color);
            }
            if (shape.getStroke() != null) shape.setStroke(color);
        }
    }

    public static TextField field(String hint) {
        TextField tf = new TextField();
        styleField(tf, hint);
        return tf;
    }

    public static PasswordField password(String hint) {
        PasswordField tf = new PasswordField();
        styleField(tf, hint);
        return tf;
    }

    private static void styleField(TextField tf, String hint) {
        tf.setPromptText(Lang.t(hint));
        tf.setFont(Theme.font(13));
        tf.setPrefHeight(30);
        tf.setStyle(fieldStyle(Theme.fieldBg, Theme.accentPale));
        tf.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_ENTERED, e -> {
            if (!tf.isFocused() && tf.isEditable()) tf.setStyle(fieldStyle(Theme.brush7, Theme.accentLight));
        });
        tf.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> {
            if (!tf.isFocused() && tf.isEditable()) tf.setStyle(fieldStyle(Theme.fieldBg, Theme.accentPale));
        });
        tf.focusedProperty().addListener((o, was, now) ->
                tf.setStyle(fieldStyle(Theme.brush7, now ? Theme.accent : Theme.accentPale)));
        tf.disabledProperty().addListener((o, was, now) -> {
            if (now) tf.setStyle(fieldStyle(Theme.gray6, Theme.gray5));
        });
    }

    private static String fieldStyle(Color bg, Color border) {
        return "-fx-background-color: " + web(bg) + ";"
                + "-fx-background-radius: 3; -fx-border-radius: 3;"
                + "-fx-border-color: " + web(border) + "; -fx-border-width: 1;"
                + "-fx-text-fill: " + web(Theme.gray1) + ";"
                + "-fx-prompt-text-fill: " + web(Theme.gray4) + ";"
                + "-fx-highlight-fill: " + web(Theme.accentPale) + ";"
                + "-fx-highlight-text-fill: " + web(Theme.text) + ";"
                + "-fx-font-size: 13;";
    }

    private static String web(Color c) {
        return c.toString().replace("0x", "#");
    }

    public static ComboBox<String> combo(String[] items, int selected) {
        ComboBox<String> cb = new ComboBox<>();
        for (String item : items) cb.getItems().add(Lang.t(item));
        if (selected >= 0 && selected < items.length) cb.getSelectionModel().select(selected);
        cb.setPrefWidth(180);
        cb.setPrefHeight(30);
        cb.setStyle(comboStyle(Theme.fieldBg, Theme.accentPale));
        cb.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_ENTERED, e -> {
            if (!cb.isShowing()) cb.setStyle(comboStyle(Theme.brush7, Theme.accentLight));
        });
        cb.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> {
            if (!cb.isShowing()) cb.setStyle(comboStyle(Theme.fieldBg, Theme.accentPale));
        });
        cb.showingProperty().addListener((o, was, now) -> {
            if (now) {
                cb.setStyle(comboStyle(Theme.brush7, Theme.accent));
                javafx.application.Platform.runLater(() -> animateComboPopup(cb));
            } else {
                cb.setStyle(comboStyle(Theme.fieldBg, Theme.accentPale));
            }
        });
        return cb;
    }

    private static String comboStyle(Color bg, Color border) {
        return "-fx-font-size: 13;"
                + "-fx-background-color: " + web(bg) + ";"
                + "-fx-background-radius: 3; -fx-border-radius: 3;"
                + "-fx-border-color: " + web(border) + "; -fx-border-width: 1;"
                + "-fx-control-inner-background: " + web(bg) + ";"
                + "-fx-prompt-text-fill: " + web(Theme.gray1) + ";"
                + "-fx-focus-color: transparent; -fx-faint-focus-color: transparent;";
    }

    private static void animateComboPopup(ComboBox<?> cb) {
        if (Data.get().getInt("UiAnimSpeed", 100) <= 0 || cb.getScene() == null) return;
        javafx.stage.Window owner = cb.getScene().getWindow();
        Node card = null;
        for (javafx.stage.Window w : javafx.stage.Window.getWindows()) {
            if (!(w instanceof javafx.stage.PopupWindow pw) || !pw.isShowing()) continue;
            if (pw.getOwnerWindow() != owner || pw.getScene() == null) continue;
            Node listView = pw.getScene().getRoot().lookup(".list-view");
            if (listView != null) card = listView;
        }
        if (card == null) return;
        Node anim = card;
        anim.setScaleX(0.94);
        anim.setScaleY(0.94);
        anim.setTranslateY(10);
        Timeline tl = new Timeline(new KeyFrame(Duration.millis(220),
                new KeyValue(anim.scaleXProperty(), 1, EASE_OUT_BACK_MIDDLE),
                new KeyValue(anim.scaleYProperty(), 1, EASE_OUT_BACK_MIDDLE),
                new KeyValue(anim.translateYProperty(), 0, EASE_OUT_FLUENT_WEAK)));
        tl.play();
    }

    public static final class MultiSelect extends StackPane {
        private final Label summary = new Label();
        private final String[] items;
        private final boolean[] checked;
        private final Runnable onChange;
        private javafx.stage.Popup popup;
        private long closedAt;

        public MultiSelect(String[] items, Runnable onChange) {
            this.items = items == null ? new String[0] : items.clone();
            this.checked = new boolean[this.items.length];
            this.onChange = onChange;
            setMinHeight(30);
            setPrefHeight(30);
            setMaxHeight(30);
            setPadding(new Insets(0, 3, 0, 3));
            setCursor(Cursor.HAND);
            setMaxWidth(Double.MAX_VALUE);
            setMinWidth(0);
            summary.setFont(Theme.font(13));
            summary.setTextFill(Theme.text);
            summary.setMinWidth(0);
            summary.setMaxWidth(46);
            summary.setAlignment(Pos.CENTER);
            summary.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
            summary.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
            javafx.scene.Node arrow = Theme.icon("chevron-down", 10, Theme.gray2);
            HBox content = new HBox(2, summary, arrow);
            content.setAlignment(Pos.CENTER);
            getChildren().add(content);
            applyStyle(false);
            refreshSummary();
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_ENTERED, e -> applyStyle(true));
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> {
                if (popup == null || !popup.isShowing()) applyStyle(false);
            });
            setOnMouseClicked(e -> togglePopup());
        }

        private void applyStyle(boolean hover) {
            setBackground(fill(hover ? Theme.brush7 : Theme.fieldBg, 3));
            setBorder(border(hover ? Theme.accentLight : Theme.accentPale, 3, 1));
        }

        private void togglePopup() {
            if (popup != null && popup.isShowing()) {
                closeMenuCard(popup);
                return;
            }
            if (System.currentTimeMillis() - closedAt < 250) return;
            VBox box = new VBox(0);
            box.setPadding(new Insets(2, 4, 2, 4));
            for (int i = 0; i < items.length; i++) {
                final int idx = i;
                Check check = checkBox(items[i], checked[i]);
                check.setMaxWidth(Double.MAX_VALUE);
                HBox row = new HBox(check);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(6, 8, 6, 8));
                HBox.setHgrow(check, Priority.ALWAYS);
                check.setOnAction(() -> {
                    checked[idx] = check.isSelected();
                    refreshSummary();
                    if (onChange != null) onChange.run();
                });
                box.getChildren().add(row);
            }
            VBox card = menuCardShell(190);
            card.getChildren().add(box);
            javafx.stage.Popup shown = showMenuCard(this, card);
            popup = shown;
            applyStyle(true);
            shown.setOnHidden(e -> {
                applyStyle(false);
                closedAt = System.currentTimeMillis();
                if (activeMenu == shown) activeMenu = null;
                if (popup == shown) popup = null;
            });
        }

        public List<String> selected() {
            List<String> out = new ArrayList<>();
            for (int i = 0; i < checked.length; i++) if (checked[i]) out.add(items[i]);
            return out;
        }

        public void clear() {
            java.util.Arrays.fill(checked, false);
            refreshSummary();
        }

        // Restore a saved selection; names not present in this list are ignored
        public void setSelected(List<String> names) {
            java.util.Arrays.fill(checked, false);
            if (names != null) {
                for (int i = 0; i < items.length; i++) {
                    if (names.contains(items[i])) checked[i] = true;
                }
            }
            refreshSummary();
        }

        private void refreshSummary() {
            List<String> sel = selected();
            if (sel.isEmpty()) {
                summary.setText(Lang.t("全部"));
            } else if (sel.size() == 1) {
                summary.setText(Lang.t(sel.get(0)));
            } else {
                summary.setText("+" + sel.size());
            }
        }
    }

    public static HBox settingRow(String labelText, Node control) {
        HBox row = new HBox(12);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMaxWidth(Double.MAX_VALUE);
        row.setMinHeight(38);
        Label l = label(labelText, 13, Theme.text);
        l.setMinWidth(150);
        row.getChildren().addAll(l, spacer(), control);
        return row;
    }

    public static HBox settingRow(String labelText, Node control, String note) {
        HBox row = new HBox(12);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMaxWidth(Double.MAX_VALUE);
        row.setMinHeight(38);
        Label l = label(labelText, 13, Theme.text);
        l.setMinWidth(150);
        Label n = label(note, 11.5, Theme.gray3);
        HBox.setMargin(n, new Insets(0, 8, 0, 0));
        row.getChildren().addAll(l, spacer(), n, control);
        return row;
    }

    public static HBox hint(String text, int type) {
        HBox box = new HBox(10);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(9, 12, 9, 12));
        double fa = Math.max(0, Math.min(1, Theme.componentOpacity));
        Color bg;
        Color border;
        Color fg;
        String icon;
        switch (type) {
            case 1 -> {
                bg = Theme.dark ? Color.web("#f57a00", Math.min(0.20, fa)) : Color.web("#fff1e2", fa);
                border = Color.web("#f57a00");
                fg = Theme.dark ? Color.web("#ffa94d") : Color.web("#d86c00");
                icon = "triangle-alert";
            }
            case 2 -> {
                bg = Theme.dark ? Color.web("#d82929", Math.min(0.22, fa)) : Color.web("#ffe8e9", fa);
                border = Theme.dark ? Color.web("#ff7b7b") : Color.web("#d82929");
                fg = Theme.dark ? Color.web("#ff8f8f") : Color.web("#bf0b0b");
                icon = "circle-minus";
            }
            default -> {
                Color hb = Theme.blueHintBg;
                bg = Color.color(hb.getRed(), hb.getGreen(), hb.getBlue(), fa);
                border = Theme.accentLight;
                fg = Theme.dark ? Theme.accentLight : Theme.accentDark;
                icon = "info";
            }
        }
        box.setBackground(fill(bg, 7));
        box.setBorder(border(border, 7, 1));
        Node ic = Theme.icon(icon, 16, fg);
        Label lab = label(text, 12.5, fg);
        lab.setWrapText(true);
        HBox.setHgrow(lab, Priority.ALWAYS);
        box.getChildren().addAll(ic, lab);
        return box;
    }

    static int aniMs(int ms) {
        int speed = Data.get().getInt("UiAnimSpeed", 100);
        if (speed <= 0) return 0;
        return Math.max(1, (int) Math.round(ms * speed / 100.0));
    }

    static javafx.animation.Timeline animateSelectBar(javafx.scene.layout.Region bar, boolean show) {
        int dur = aniMs(show ? 200 : 150);
        if (dur <= 0) return null;
        javafx.animation.Timeline t = new javafx.animation.Timeline(
                new javafx.animation.KeyFrame(javafx.util.Duration.ZERO,
                        new javafx.animation.KeyValue(bar.opacityProperty(), bar.getOpacity()),
                        new javafx.animation.KeyValue(bar.translateYProperty(), bar.getTranslateY())),
                new javafx.animation.KeyFrame(javafx.util.Duration.millis(dur),
                        new javafx.animation.KeyValue(bar.opacityProperty(), show ? 1 : 0),
                        new javafx.animation.KeyValue(bar.translateYProperty(), show ? 0 : 22,
                                show ? Interpolator.EASE_OUT : Interpolator.EASE_IN)));
        t.play();
        return t;
    }

    private static javafx.animation.Transition colorTween(Node owner, Object slot,
                                                          javafx.beans.property.ObjectProperty<Color> prop,
                                                          Color from, Color to, int ms) {
        javafx.animation.Transition t = new javafx.animation.Transition() {
            {
                setCycleDuration(Duration.millis(Math.max(1, ms)));
            }

            @Override
            protected void interpolate(double f) {
                prop.set(from.interpolate(to, f));
            }
        };
        startExclusive(owner, slot, t);
        return t;
    }

    public static final class Check extends HBox {
        private final Region box = new Region();
        private final javafx.scene.shape.SVGPath check = new javafx.scene.shape.SVGPath();
        private final Label lab;
        private final javafx.scene.transform.Scale checkScale =
                new javafx.scene.transform.Scale(0, 0, 6, 6);
        private final javafx.scene.transform.Scale boxScale =
                new javafx.scene.transform.Scale(1, 1, 0, 9);
        private boolean selected;
        private boolean pressed;
        private Color textColor = Theme.text;
        private Runnable onAction;
        // Stop the old animation first.
        private javafx.animation.Animation checkAnim;
        private javafx.animation.Animation boxAnim;

        public Check(String text, boolean checked) {
            super(7);
            setAlignment(Pos.CENTER_LEFT);
            setCursor(Cursor.HAND);
            setPickOnBounds(true);
            lab = label(text, 13, Theme.text);
            box.setMinSize(18, 18);
            box.setPrefSize(18, 18);
            box.setMaxSize(18, 18);
            box.setBackground(fill(Theme.halfWhite, 3));
            box.setBorder(border(Theme.text, 3, 1.1));
            box.getTransforms().add(boxScale);
            box.setMouseTransparent(true);
            check.setContent("M0,6L1.5,4.5 4.5,7.5 10.5,1.5 12,3 4.5,10.5 0,6z");
            check.setFill(Theme.text);
            check.setMouseTransparent(true);
            check.getTransforms().add(checkScale);
            HBox.setMargin(box, new Insets(0, 0, 0, 1));
            StackPane boxHolder = new StackPane(box, check);
            boxHolder.setMouseTransparent(true);
            getChildren().addAll(boxHolder, lab);
            lab.setMouseTransparent(true);
            this.selected = checked;
            checkScale.setX(checked ? 1 : 0);
            checkScale.setY(checked ? 1 : 0);
            box.setBorder(border(checked ? Theme.accentText() : Theme.text, 3, 1.1));
            check.setFill(checked ? Theme.accentText() : Theme.text);
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_ENTERED, e -> {
                if (isDisabled()) return;
                colorTween(this, "uiCheckText", c -> { textColor = c; lab.setTextFill(c); }, textColor, Theme.accent, aniMs(100));
                colorTween(this, "uiCheckBorder", boxBorderProperty(), currentBorder(), Theme.accent, aniMs(100));
            });
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> {
                if (pressed) {
                    pressed = false;
                    releaseVisual();
                }
                if (isDisabled()) return;
                colorTween(this, "uiCheckText", c -> { textColor = c; lab.setTextFill(c); }, textColor, Theme.text, aniMs(200));
                colorTween(this, "uiCheckBorder", boxBorderProperty(), currentBorder(),
                        !isDisabled() ? (selected ? Theme.accentText() : Theme.text) : Theme.gray5, aniMs(200));
                box.setBackground(fill(Theme.halfWhite, 3));
            });
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> {
                if (isDisabled()) return;
                pressed = true;
                box.setBackground(fill(Theme.listHoverBg, 3));
                animateBox(16.5 / 18.0, aniMs(1000), EASE_OUT_FLUENT_STRONG);
                if (selected) animateCheck(0.9, aniMs(1000), EASE_OUT_FLUENT_STRONG, 0);
            });
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> {
                if (!pressed) return;
                pressed = false;
                setSelected(!selected);
                releaseVisual();
                if (onAction != null) onAction.run();
            });
            disabledProperty().addListener((o, was, now) -> {
                Color c = now ? Theme.gray5 : (selected ? Theme.accentText() : Theme.text);
                lab.setTextFill(now ? Theme.gray5 : Theme.text);
                box.setBorder(border(c, 3, 1.1));
                check.setFill(c);
            });
        }

        private Color currentBorder() {
            return box.getBorder() != null && !box.getBorder().getStrokes().isEmpty()
                    ? (Color) box.getBorder().getStrokes().get(0).getTopStroke() : Theme.text;
        }

        private javafx.beans.property.ObjectProperty<Color> boxBorderProperty() {
            return new javafx.beans.property.SimpleObjectProperty<>() {
                @Override
                public void set(Color c) {
                    box.setBorder(border(c, 3, 1.1));
                    check.setFill(c);
                }
            };
        }

        private void releaseVisual() {
            box.setBackground(fill(Theme.halfWhite, 3));
            animateBox(1, aniMs(400), EASE_OUT_FLUENT_STRONG);
            animateCheck(selected ? 1 : 0, aniMs(500), EASE_OUT_FLUENT_STRONG, 0);
        }

        private void animateCheck(double target, int ms, Interpolator ease, int delay) {
            if (checkAnim != null) checkAnim.stop();
            Timeline tl = new Timeline(new KeyFrame(Duration.millis(Math.max(1, ms)),
                    new KeyValue(checkScale.xProperty(), target, ease),
                    new KeyValue(checkScale.yProperty(), target, ease)));
            tl.setDelay(Duration.millis(delay));
            checkAnim = tl;
            tl.play();
        }

        private void animateBox(double target, int ms, Interpolator ease) {
            if (boxAnim != null) boxAnim.stop();
            Timeline tl = new Timeline(new KeyFrame(Duration.millis(Math.max(1, ms)),
                    new KeyValue(boxScale.xProperty(), target, ease),
                    new KeyValue(boxScale.yProperty(), target, ease)));
            boxAnim = tl;
            tl.play();
        }

        public boolean isSelected() {
            return selected;
        }

        public void setSelected(boolean value) {
            if (value == selected) return;
            selected = value;
            if (selected) {
                animateCheck(1, aniMs(300), EASE_OUT_BACK, aniMs(105));
                colorTween(this, "uiCheckBorder", boxBorderProperty(), currentBorder(),
                        isHover() && !isDisabled() ? Theme.accent : Theme.accentText(), aniMs(150));
            } else {
                animateCheck(0, aniMs(135), fluentIn(2), 0);
                colorTween(this, "uiCheckBorder", boxBorderProperty(), currentBorder(), Theme.text, aniMs(150));
            }
        }

        public void setTextWidth(double width) {
            lab.setMaxWidth(width);
            lab.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
        }

        public void setOnAction(Runnable action) {
            this.onAction = action;
        }
    }

    public static Check checkBox(String text, boolean checked) {
        return new Check(text, checked);
    }

    public static final class RadioBox extends HBox {
        private final javafx.scene.shape.Ellipse ring = new javafx.scene.shape.Ellipse(9, 9);
        private final javafx.scene.shape.Ellipse dot = new javafx.scene.shape.Ellipse(4.5, 4.5);
        private final Label lab;
        private final javafx.scene.transform.Scale dotScale =
                new javafx.scene.transform.Scale(0, 0, 9, 9);
        private final javafx.scene.transform.Scale ringScale =
                new javafx.scene.transform.Scale(1, 1, 9, 9);
        private boolean selected;
        private Color textColor = Theme.text;
        private Runnable onAction;

        public RadioBox(String text, boolean checked) {
            super(7);
            setAlignment(Pos.CENTER_LEFT);
            setCursor(Cursor.HAND);
            setPickOnBounds(true);
            lab = label(text, 13, Theme.text);
            lab.setMouseTransparent(true);
            StackPane holder = new StackPane(ring, dot);
            holder.setPrefSize(19, 18);
            holder.setMinSize(19, 18);
            holder.setMaxSize(19, 18);
            holder.setMouseTransparent(true);
            ring.setStroke(Theme.text);
            ring.setStrokeWidth(1.1);
            ring.setFill(Theme.halfWhite);
            dot.setFill(Theme.text);
            dot.setMouseTransparent(true);
            ring.getTransforms().add(ringScale);
            dot.getTransforms().add(dotScale);
            dotScale.setX(checked ? 1 : 0);
            dotScale.setY(checked ? 1 : 0);
            if (checked) {
                ring.setStroke(Theme.accentText());
                dot.setFill(Theme.accentText());
            }
            getChildren().addAll(holder, lab);
            this.selected = checked;
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_ENTERED, e -> {
                if (isDisabled()) return;
                colorTween(this, "uiRadioText", c -> { textColor = c; lab.setTextFill(c); }, textColor, Theme.accent, aniMs(100));
                ringColorTween(currentRing(), Theme.accent, aniMs(100));
            });
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> {
                if (isDisabled()) return;
                colorTween(this, "uiRadioText", c -> { textColor = c; lab.setTextFill(c); }, textColor, Theme.text, aniMs(200));
                ringColorTween(currentRing(), selected ? Theme.accentText() : Theme.text, aniMs(200));
            });
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, e -> {
                if (isDisabled()) return;
                if (selected) return;
                javafx.scene.Parent p = getParent();
                if (p != null) {
                    for (Node n : p.getChildrenUnmodifiable()) {
                        if (n instanceof RadioBox r && r != this && r.isSelected()) r.setSelected(false);
                    }
                }
                setSelected(true);
                if (onAction != null) onAction.run();
            });
        }

        private Color currentRing() {
            return ring.getStroke() instanceof Color c ? c : Theme.text;
        }

        private void ringColorTween(Color from, Color to, int ms) {
            javafx.animation.Transition t = new javafx.animation.Transition() {
                {
                    setCycleDuration(Duration.millis(Math.max(1, ms)));
                }

                @Override
                protected void interpolate(double f) {
                    Color c = from.interpolate(to, f);
                    ring.setStroke(c);
                    dot.setFill(c);
                }
            };
            startExclusive(this, "uiRadioRing", t);
        }

        public boolean isSelected() {
            return selected;
        }

        public void setSelected(boolean value) {
            if (value == selected) return;
            selected = value;
            if (selected) {
                javafx.animation.Timeline tl = new javafx.animation.Timeline(new javafx.animation.KeyFrame(
                        Duration.millis(Math.max(1, aniMs(390))),
                        new javafx.animation.KeyValue(dotScale.xProperty(), 1, EASE_OUT_BACK),
                        new javafx.animation.KeyValue(dotScale.yProperty(), 1, EASE_OUT_BACK)));
                tl.play();
                ringColorTween(currentRing(), isHover() && !isDisabled() ? Theme.accent : Theme.accentText(), aniMs(150));
            } else {
                javafx.animation.Timeline tl = new javafx.animation.Timeline(new javafx.animation.KeyFrame(
                        Duration.millis(Math.max(1, aniMs(150))),
                        new javafx.animation.KeyValue(dotScale.xProperty(), 0, Interpolator.EASE_IN),
                        new javafx.animation.KeyValue(dotScale.yProperty(), 0, Interpolator.EASE_IN)));
                tl.play();
                ringColorTween(currentRing(), Theme.text, aniMs(150));
            }
        }

        public void setOnAction(Runnable action) {
            this.onAction = action;
        }
    }

    public static RadioBox radioBox(String text, boolean checked) {
        return new RadioBox(text, checked);
    }

    public static final class SliderBar extends Pane {
        private final Region back = new Region();
        private final Region fore = new Region();
        private final javafx.scene.shape.Ellipse dot = new javafx.scene.shape.Ellipse(0, 8, 5, 5);
        private final javafx.scene.transform.Scale dotScale = new javafx.scene.transform.Scale(1, 1, 0, 8);
        private final double min;
        private final double max;
        private double value;
        private boolean dragging;
        private Color lineColor = Theme.accentPale;
        private java.util.function.DoubleConsumer onChanged;
        private javafx.animation.Transition moveAnim;

        public SliderBar(double min, double max, double value) {
            this.min = min;
            this.max = max;
            this.value = value;
            setPrefHeight(16);
            setMinHeight(16);
            setMaxHeight(16);
            setCursor(Cursor.HAND);
            back.setMouseTransparent(true);
            fore.setMouseTransparent(true);
            dot.setMouseTransparent(true);
            // The slider positions itself.
            back.setManaged(false);
            fore.setManaged(false);
            dot.setManaged(false);
            dot.getTransforms().add(dotScale);
            getChildren().addAll(back, fore, dot);
            widthProperty().addListener((o, a, b) -> layoutValue());
            applyColor(lineColor);
            layoutValue();
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_ENTERED, e -> {
                if (!dragging) colorTween(this, "uiSliderLine", this::applyColor, lineColor, Theme.accent, aniMs(40));
            });
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> {
                if (!dragging && !isDisabled())
                    colorTween(this, "uiSliderLine", this::applyColor, lineColor, Theme.accentPale, aniMs(100));
            });
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> {
                if (isDisabled()) return;
                dragging = true;
                javafx.animation.Timeline tl = new javafx.animation.Timeline(new javafx.animation.KeyFrame(
                        Duration.millis(Math.max(1, aniMs(40))),
                        new javafx.animation.KeyValue(dotScale.xProperty(), 1.3, EASE_OUT_FLUENT),
                        new javafx.animation.KeyValue(dotScale.yProperty(), 1.3, EASE_OUT_FLUENT)));
                tl.play();
                colorTween(this, "uiSliderLine", this::applyColor, lineColor, Theme.accent, aniMs(40));
                jumpTo(e.getX());
            });
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_DRAGGED, e -> {
                if (!dragging) return;
                jumpTo(e.getX());
            });
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> {
                dragging = false;
                javafx.animation.Timeline tl = new javafx.animation.Timeline(new javafx.animation.KeyFrame(
                        Duration.millis(Math.max(1, aniMs(200))),
                        new javafx.animation.KeyValue(dotScale.xProperty(), 1, EASE_OUT_FLUENT),
                        new javafx.animation.KeyValue(dotScale.yProperty(), 1, EASE_OUT_FLUENT)));
                tl.play();
                colorTween(this, "uiSliderLine", this::applyColor, lineColor, isHover() ? Theme.accent : Theme.accentPale, aniMs(100));
            });
            disabledProperty().addListener((o, was, now) ->
                    applyColor(now ? Theme.gray5 : (dragging || isHover() ? Theme.accent : Theme.accentPale)));
        }

        private void applyColor(Color c) {
            lineColor = c;
            back.setBackground(fill(Color.color(c.getRed(), c.getGreen(), c.getBlue(), 0.3), 0));
            fore.setBackground(fill(c, 0));
            dot.setFill(c);
            dot.setStroke(c);
        }

        private void jumpTo(double x) {
            double trackW = Math.max(0, getWidth() - 10);
            double percent = Math.max(0, Math.min(1, (x - 5) / Math.max(1, trackW)));
            double v = min + percent * (max - min);
            if (max - min <= 200) v = Math.round(v);
            setValue(v, true);
        }

        public double getValue() {
            return value;
        }

        public void setValue(double v, boolean animate) {
            v = Math.max(min, Math.min(max, v));
            if (v == value) return;
            double old = value;
            value = v;
            if (animate && getWidth() > 10) {
                double delta = Math.abs(value / (max - min) - old / (max - min));
                int ms = Math.max(1, (int) ((1 - Math.pow(1 - delta, 3)) * 300));
                animateTo(ms);
            } else {
                layoutValue();
            }
            if (onChanged != null) onChanged.accept(value);
        }

        public void setOnChanged(java.util.function.DoubleConsumer c) {
            this.onChanged = c;
        }

        private void animateTo(int ms) {
            double fromX = dot.getLayoutX();
            double trackW = Math.max(0, getWidth() - 10);
            double targetX = (value - min) / (max - min) * trackW;
            if (moveAnim != null) moveAnim.stop();
            moveAnim = new javafx.animation.Transition() {
                {
                    setCycleDuration(Duration.millis(Math.max(1, ms)));
                    setInterpolator(EASE_OUT_FLUENT);
                }

                @Override
                protected void interpolate(double f) {
                    double x = fromX + (targetX - fromX) * f;
                    fore.resizeRelocate(0, 7, Math.max(0, x + 0.5), 2);
                    back.resizeRelocate(x + 0.5, 7.5, Math.max(0, getWidth() - 10 - x), 1);
                    dot.setLayoutX(x);
                }
            };
            moveAnim.play();
        }

        private void layoutValue() {
            double trackW = Math.max(0, getWidth() - 10);
            double x = (value - min) / (max - min) * trackW;
            fore.resizeRelocate(0, 7, Math.max(0, x + 0.5), 2);
            back.resizeRelocate(x + 0.5, 7.5, Math.max(0, getWidth() - 10 - x), 1);
            dot.setLayoutX(x);
        }
    }

    public static SliderBar sliderBar(double min, double max, double value) {
        return new SliderBar(min, max, value);
    }

    private static javafx.animation.Transition colorTween(Node owner, Object slot,
                                                          java.util.function.Consumer<Color> setter,
                                                          Color from, Color to, int ms) {
        javafx.animation.Transition t = new javafx.animation.Transition() {
            {
                setCycleDuration(Duration.millis(Math.max(1, ms)));
            }

            @Override
            protected void interpolate(double f) {
                setter.accept(from.interpolate(to, f));
            }
        };
        startExclusive(owner, slot, t);
        return t;
    }

    public static final class SearchBox extends StackPane {
        public final TextField field;
        private final StackPane clearBtn;
        private final DropShadow glow = new DropShadow(5, 0, 0, Color.web("#343d4a", 0.07));
        private Timeline glowOn;
        private Timeline glowOff;

        public SearchBox(String hint) {
            setAlignment(Pos.CENTER_LEFT);
            setMinHeight(40);
            setPrefHeight(40);
            setMaxHeight(40);
            setBackground(fill(Theme.cardBg, 14));
            setMaxWidth(Double.MAX_VALUE);
            field = new TextField();
            field.setPromptText(Lang.t(hint));
            field.setFont(Theme.font(13.5));
            // Outer padding comes from leftPad, magnifier, rightPad and clear button.
            // Extra 12+32 padding here would clip the prompt text on narrow windows.
            // Theme.font handles UI font scaling; no fixed font size in CSS.
            field.setStyle("-fx-background-color: transparent;"
                    + "-fx-border-color: transparent;"
                    + "-fx-border-width: 0;"
                    + "-fx-focus-color: transparent;"
                    + "-fx-faint-focus-color: transparent;"
                    + "-fx-text-fill: " + web(Theme.text) + ";"
                    + "-fx-prompt-text-fill: " + web(Theme.gray4) + ";"
                    + "-fx-padding: 4 4 4 4;"
                    + "-fx-highlight-fill: " + web(Color.web("#7ebeea", 0.45)) + ";");
            field.setBackground(Background.EMPTY);
            field.setMinWidth(0);
            HBox.setHgrow(field, Priority.ALWAYS);
            field.setMaxWidth(Double.MAX_VALUE);
            Node magnifier = Theme.icon("search", 15, Theme.text);
            clearBtn = iconButton("x", 24, 12, null, null);
            clearBtn.setOpacity(0);
            clearBtn.setMouseTransparent(true);
            clearBtn.setOnMouseClicked(e -> field.clear());
            Region leftPad = new Region();
            leftPad.setPrefWidth(12);
            leftPad.setMinWidth(12);
            Region rightPad = new Region();
            rightPad.setPrefWidth(4);
            HBox content = new HBox(leftPad, magnifier, field, rightPad, clearBtn);
            content.setAlignment(Pos.CENTER_LEFT);
            content.setMaxWidth(Double.MAX_VALUE);
            getChildren().add(content);
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_ENTERED, e -> {
                if (Performance.lowEnd()) return;
                setEffect(glow);
                if (glowOn == null) {
                    glowOn = new Timeline(new KeyFrame(Duration.millis(160),
                            new KeyValue(glow.radiusProperty(), 11, EASE_OUT_FLUENT),
                            new KeyValue(glow.colorProperty(), Color.web(Theme.accent.toString(), 0.16), EASE_OUT_FLUENT)));
                }
                glowOn.playFromStart();
            });
            addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> {
                if (glowOff == null) {
                    glowOff = new Timeline(new KeyFrame(Duration.millis(220),
                            new KeyValue(glow.radiusProperty(), 5, EASE_OUT_FLUENT),
                            new KeyValue(glow.colorProperty(), Color.web("#343d4a", 0.07), EASE_OUT_FLUENT)));
                }
                glowOff.playFromStart();
                glowOff.setOnFinished(ev -> { if (!isHover()) setEffect(null); });
            });
            field.textProperty().addListener((o, a, b) -> {
                boolean has = b != null && !b.isEmpty();
                Timeline t = new Timeline(new KeyFrame(Duration.millis(100),
                        new KeyValue(clearBtn.opacityProperty(), has ? 1 : 0)));
                // Prevent the previous clear-button fade from stacking on the same property
                startExclusive(this, "uiSearchClear", t);
                clearBtn.setMouseTransparent(!has);
            });
        }

        public javafx.beans.property.Property<String> textProperty() {
            return field.textProperty();
        }

        public String getText() {
            return field.getText();
        }

        public void setText(String s) {
            field.setText(s);
        }
    }

    public static SearchBox searchBox(String hint) {
        return new SearchBox(hint);
    }

    public static ScrollPane scroll(Node content) {
        return scroll(content, SmoothScroll.DEFAULT_WHEEL_SPEED);
    }

    // Slow the wheel for small boxes.
    public static ScrollPane scroll(Node content, double wheelSpeed) {
        if (content instanceof Region region) region.setMaxWidth(Double.MAX_VALUE);
        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        sp.setBackground(Background.EMPTY);
        sp.setPannable(false);
        sp.setMaxWidth(Double.MAX_VALUE);
        sp.setMaxHeight(Double.MAX_VALUE);
        sp.setMinWidth(0);
        sp.setMinHeight(0);
        sp.setStyle("-fx-background-color: transparent; -fx-background-insets: 0; -fx-padding: 0;");
        SmoothScroll.install(sp, wheelSpeed);
        return sp;
    }

    public static ImageView image(String file, double w, double h, boolean rounded) {
        Image img = Theme.loadImage(file, (int) Math.ceil(w), (int) Math.ceil(h));
        ImageView iv = new ImageView(img);
        iv.setFitWidth(w);
        iv.setFitHeight(h);
        iv.setPreserveRatio(false);
        iv.setSmooth(false);
        if (rounded) {
            Rectangle clip = new Rectangle(w, h);
            clip.setArcWidth(7);
            clip.setArcHeight(7);
            iv.setClip(clip);
        }
        return iv;
    }

    public static ImageView image(Image img, double w, double h, boolean rounded) {
        ImageView iv = new ImageView(img);
        iv.setFitWidth(w);
        iv.setFitHeight(h);
        iv.setPreserveRatio(false);
        iv.setSmooth(true);
        if (rounded) {
            Rectangle clip = new Rectangle(w, h);
            clip.setArcWidth(10);
            clip.setArcHeight(10);
            iv.setClip(clip);
        }
        return iv;
    }

    public static StackPane avatar(Data.Account account, double size) {
        StackPane box = new StackPane();
        box.setPrefSize(size, size);
        box.setMinSize(size, size);
        box.setMaxSize(size, size);
        box.setBackground(fill(Color.web("#000000", 0.20), 4));
        Image skin = account == null ? null : Theme.loadImage(account.skin);
        if (skin == null) skin = Theme.loadImage("Steve.png");
        if (skin != null) {
            box.getChildren().add(Theme.headImage(skin, size));
        }
        return box;
    }

    public static final class Loading extends StackPane {
        private static final String PICKAXE =
                "M 963.6 858.2 410.816 305.504 C 508.116 213.304 609.204 196.8 711.104 128.6 "
                        + "837.11367 49.573762 879.34045 50.334062 751.5 49.5 611.3 52 471.8 96.2 353.3 182.4 "
                        + "309.8 155.7 252.1 161.2 214.5 198.9 176.9 236.6 171.3 294.2 198 337.7 111.8 456.3 "
                        + "67.6 595.8 65.1 735.9 63.315254 883.82034 65.077966 837.29308 144.2 695.488 212.4 "
                        + "593.588 228.888 492.4 321.088 395.2 L 873.9 948 c 0.60001 0.59999 1.6 0.6 2.2 0 "
                        + "l 87.5 -87.5 c 0.6 -0.7 0.6 -1.6 0 -2.3 z";

        private static final double STAGE_W = 60, STAGE_H = 47;
        private final Timeline swing, debrisFly, debrisFade;
        private final javafx.scene.shape.SVGPath glyph;
        private final javafx.scene.shape.Rectangle bar;
        private final javafx.scene.transform.Rotate rotate;

        public Loading(double width, double height, String text) {
            setPrefSize(width, height);
            setMinSize(width, height);
            VBox box = new VBox(4);
            box.setAlignment(Pos.CENTER);
            boolean hasText = text != null && !text.isEmpty();
            double stageH = Math.max(18, Math.min(STAGE_H, height - (hasText ? 24 : 2)));
            double k = stageH / STAGE_H;

            rotate = new javafx.scene.transform.Rotate(55, 40, 36);

            glyph = new javafx.scene.shape.SVGPath();
            glyph.setContent(PICKAXE);
            glyph.setFill(Color.TRANSPARENT);
            glyph.setStroke(Theme.accent);
            javafx.geometry.Bounds b = glyph.getLayoutBounds();
            double gs = 35.0 / b.getHeight();
            glyph.setStrokeWidth(2 / gs); // Scale-compensate stroke width for the 963x948 path
            double gw = b.getWidth() * gs;
            glyph.setScaleX(gs);
            glyph.setScaleY(gs);
            glyph.setLayoutX(10 + gw / 2 - (b.getMinX() + b.getWidth() / 2));
            glyph.setLayoutY(6 + 17.5 - (b.getMinY() + b.getHeight() / 2));

            bar = new javafx.scene.shape.Rectangle(25, 2);
            bar.setFill(Theme.accent);
            bar.setLayoutY(STAGE_H - 2);

            javafx.scene.shape.SVGPath left = spark(-45);
            javafx.scene.shape.SVGPath right = spark(45);
            left.setLayoutX(7);
            left.setLayoutY(41);
            right.setLayoutX(14);
            right.setLayoutY(41);
            left.setOpacity(0);
            right.setOpacity(0);

            javafx.scene.Group pickaxe = new javafx.scene.Group(glyph);
            pickaxe.getTransforms().add(rotate);
            Pane stage = new Pane(bar, left, right, pickaxe);
            stage.setPrefSize(STAGE_W, STAGE_H);
            stage.setMinSize(STAGE_W, STAGE_H);
            stage.setMaxSize(STAGE_W, STAGE_H);
            javafx.scene.Group spin = new javafx.scene.Group(stage);
            spin.setScaleX(k);
            spin.setScaleY(k);
            spin.setLayoutX(30 * k - 30);
            spin.setLayoutY(STAGE_H / 2 * k - STAGE_H / 2);
            Pane holder = new Pane(spin);
            holder.setPrefSize(STAGE_W * k, STAGE_H * k);
            holder.setMinSize(STAGE_W * k, STAGE_H * k);
            holder.setMaxSize(STAGE_W * k, STAGE_H * k);

            box.getChildren().add(holder);
            if (hasText) {
                Label l = label(text, 16, Theme.text);
                l.setAlignment(Pos.CENTER);
                box.getChildren().add(l);
            }
            getChildren().add(box);

            swing = new Timeline(
                    new KeyFrame(Duration.ZERO, new KeyValue(rotate.angleProperty(), 55)),
                    new KeyFrame(Duration.millis(250), new KeyValue(rotate.angleProperty(), 55)),
                    new KeyFrame(Duration.millis(600), new KeyValue(rotate.angleProperty(), -20, Interpolator.EASE_IN)),
                    new KeyFrame(Duration.millis(1500), new KeyValue(rotate.angleProperty(), 30, Interpolator.EASE_OUT)),
                    new KeyFrame(Duration.millis(2400), new KeyValue(rotate.angleProperty(), 55, EASE_OUT_FLUENT)));
            swing.setCycleCount(Timeline.INDEFINITE);

            debrisFade = new Timeline(
                    new KeyFrame(Duration.ZERO, new KeyValue(left.opacityProperty(), 0),
                            new KeyValue(right.opacityProperty(), 0)),
                    new KeyFrame(Duration.millis(1499), new KeyValue(left.opacityProperty(), 0),
                            new KeyValue(right.opacityProperty(), 0)),
                    new KeyFrame(Duration.millis(1500), new KeyValue(left.opacityProperty(), 1),
                            new KeyValue(right.opacityProperty(), 1)),
                    new KeyFrame(Duration.millis(1650), new KeyValue(left.opacityProperty(), 0),
                            new KeyValue(right.opacityProperty(), 0)),
                    new KeyFrame(Duration.millis(2400), new KeyValue(left.opacityProperty(), 0),
                            new KeyValue(right.opacityProperty(), 0)));
            debrisFade.setCycleCount(Timeline.INDEFINITE);
            debrisFly = new Timeline(
                    new KeyFrame(Duration.ZERO,
                            new KeyValue(left.translateXProperty(), 0), new KeyValue(left.translateYProperty(), 0),
                            new KeyValue(right.translateXProperty(), 0), new KeyValue(right.translateYProperty(), 0)),
                    new KeyFrame(Duration.millis(1500),
                            new KeyValue(left.translateXProperty(), 0), new KeyValue(left.translateYProperty(), 0),
                            new KeyValue(right.translateXProperty(), 0), new KeyValue(right.translateYProperty(), 0)),
                    new KeyFrame(Duration.millis(1680),
                            new KeyValue(left.translateXProperty(), -5, EASE_OUT_FLUENT),
                            new KeyValue(left.translateYProperty(), -6, EASE_OUT_FLUENT),
                            new KeyValue(right.translateXProperty(), 5, EASE_OUT_FLUENT),
                            new KeyValue(right.translateYProperty(), -6, EASE_OUT_FLUENT)),
                    new KeyFrame(Duration.millis(2400),
                            new KeyValue(left.translateXProperty(), 0), new KeyValue(left.translateYProperty(), 0),
                            new KeyValue(right.translateXProperty(), 0), new KeyValue(right.translateYProperty(), 0)));
            debrisFly.setCycleCount(Timeline.INDEFINITE);
            watchDisplayed(this, this::applyRunState);
        }

        private static javafx.scene.shape.SVGPath spark(double angle) {
            javafx.scene.shape.SVGPath p = new javafx.scene.shape.SVGPath();
            p.setContent("M0,0L2,0L1,4");
            p.setFill(Theme.accent);
            p.getTransforms().add(new javafx.scene.transform.Rotate(angle));
            return p;
        }

        private boolean wantRun;

        public void start() {
            wantRun = true;
            applyRunState();
        }

        public void stop() {
            wantRun = false;
            applyRunState();
        }

        private void applyRunState() {
            boolean run = wantRun && isDisplayed(this);
            if (run) {
                glyph.setStroke(Theme.accent);
                bar.setFill(Theme.accent);
                if (swing.getStatus() != javafx.animation.Animation.Status.RUNNING) swing.play();
                if (debrisFly.getStatus() != javafx.animation.Animation.Status.RUNNING) debrisFly.play();
                if (debrisFade.getStatus() != javafx.animation.Animation.Status.RUNNING) debrisFade.play();
            } else {
                swing.stop();
                debrisFly.stop();
                debrisFade.stop();
            }
        }
    }

    public static StackPane extraTextButton(String icon, String text, Runnable action) {
        StackPane pill = new StackPane();
        pill.setMinHeight(52);
        pill.setPrefHeight(52);
        pill.setMaxHeight(52);
        pill.setCursor(Cursor.HAND);
        pill.setBackground(fill(Theme.accent, 21));
        pill.setEffect(Theme.shadow(10, 0, 0.2, Color.BLACK));

        HBox row = new HBox(12);
        row.setAlignment(Pos.CENTER);
        row.setPadding(new Insets(0, 20, 0, 20));
        Node ic = Theme.icon(icon, 16, Color.WHITE);
        Label lab = label(text, 16, Color.WHITE);
        row.getChildren().addAll(ic, lab);
        pill.getChildren().add(row);

        pill.setOnMouseEntered(e -> pill.setBackground(fill(Theme.accentLight, 21)));
        pill.setOnMouseExited(e -> pill.setBackground(fill(Theme.accent, 21)));
        pressFeedback(pill, 0.94);
        if (action != null) pill.setOnMouseClicked(e -> action.run());
        pill.setMaxWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        return pill;
    }

    public static final class LoadCard extends StackPane {
        private static final double BAR_W = 300;
        private final Label titleLabel;
        private final Label stageLabel;
        private final Label pctLabel;
        private final StackPane bar;
        private final javafx.scene.shape.Rectangle fill;
        private Timeline loop;
        private boolean indeterminate = true;

        public LoadCard(String title, String stage) {
            setMaxWidth(360);
            setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
            setBackground(glassFill(10));
            setBorder(glassBorder(10));
            setPadding(new Insets(16, 20, 16, 20));
            titleLabel = bold(title, 13.5, Theme.text);
            titleLabel.setMaxWidth(Double.MAX_VALUE);
            titleLabel.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
            stageLabel = label(stage == null ? "" : stage, 12, Theme.gray2);
            pctLabel = label("", 11, Theme.gray3);
            bar = new StackPane();
            bar.setMaxWidth(BAR_W);
            javafx.scene.shape.Rectangle track = new javafx.scene.shape.Rectangle(BAR_W, 4);
            track.setArcWidth(4);
            track.setArcHeight(4);
            track.setFill(Theme.gray6);
            fill = new javafx.scene.shape.Rectangle(0, 4);
            fill.setArcWidth(4);
            fill.setArcHeight(4);
            fill.setFill(Theme.accent);
            StackPane.setAlignment(fill, Pos.CENTER_LEFT);
            bar.getChildren().addAll(track, fill);
            bar.setVisible(false);
            bar.setManaged(false);
            Loading pickaxe = new Loading(56, 40, null);
            pickaxe.start();
            HBox head = new HBox(10, pickaxe, titleLabel);
            head.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(titleLabel, Priority.ALWAYS);
            HBox foot = new HBox(8, stageLabel, new Region(), pctLabel);
            HBox.setHgrow(foot.getChildren().get(1), Priority.ALWAYS);
            foot.setMaxWidth(BAR_W);
            VBox box = new VBox(9, head, bar, foot);
            box.setFillWidth(true);
            getChildren().add(box);
            watchDisplayed(this, this::refreshLoop);
        }

        public void setStage(String text) {
            stageLabel.setText(text == null ? "" : text);
        }

        public void setProgress(double value) {
            if (value < 0) {
                indeterminate = true;
                bar.setVisible(false);
                bar.setManaged(false);
                refreshLoop();
                pctLabel.setText("");
                return;
            }
            indeterminate = false;
            refreshLoop();
            bar.setVisible(true);
            bar.setManaged(true);
            double v = Math.max(0, Math.min(1, value));
            fill.setTranslateX(0);
            fill.setWidth(BAR_W * v);
            pctLabel.setText(Math.round(v * 100) + "%");
        }

        private void refreshLoop() {
            stopLoop();
            if (!indeterminate || !bar.isVisible() || !isDisplayed(this)) return;
            fill.setWidth(70);
            Timeline t = new Timeline(
                    new KeyFrame(Duration.ZERO, new KeyValue(fill.translateXProperty(), -70)),
                    new KeyFrame(Duration.millis(1100), new KeyValue(fill.translateXProperty(), BAR_W,
                            Interpolator.EASE_BOTH)));
            t.setCycleCount(javafx.animation.Animation.INDEFINITE);
            loop = t;
            t.play();
        }

        private void stopLoop() {
            if (loop != null) {
                loop.stop();
                loop = null;
            }
        }
    }

    public static Node loadingCard(String text) {
        StackPane box = new StackPane();
        box.setPadding(new Insets(8, 0, 10, 0));
        box.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        Loading loading = new Loading(200, 76, text);
        loading.start();
        box.getChildren().add(loading);
        return box;
    }

    public static Background fill(Color color, double radius) {
        return new Background(new BackgroundFill(color, new CornerRadii(radius), Insets.EMPTY));
    }

    public static Background fill(javafx.scene.paint.Paint paint, double radius) {
        return new Background(new BackgroundFill(paint, new CornerRadii(radius), Insets.EMPTY));
    }

    public static Background glassFill(double radius) {
        double a = Theme.cardBg.getOpacity();
        Color top;
        Color bottom;
        if (Theme.dark) {
            top = Color.web("#2b323c", Math.min(1, a + 0.07));
            bottom = Color.web("#1d222a", Math.max(0.34, a * 0.90));
        } else {
            top = Color.web("#ffffff", Math.min(1, a + 0.07));
            bottom = Color.web("#ffffff", Math.max(0.08, a * 0.84));
        }
        return new Background(new BackgroundFill(
                new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0, top), new Stop(0.62, top.interpolate(bottom, 0.35)), new Stop(1, bottom)),
                new CornerRadii(radius), Insets.EMPTY));
    }

    public static Border glassBorder(double radius) {
        Color edge = Theme.dark ? Color.web("#ffffff", 0.08) : Color.web("#ffffff", 0.45);
        return new Border(new BorderStroke(edge, BorderStrokeStyle.SOLID,
                new CornerRadii(radius), new BorderWidths(1)));
    }

    public static Background fill(Color color, CornerRadii radii) {
        return new Background(new BackgroundFill(color, radii, Insets.EMPTY));
    }

    public static Border border(Color color, double radius, double width) {
        return new Border(new BorderStroke(color, BorderStrokeStyle.SOLID, new CornerRadii(radius),
                new BorderWidths(width)));
    }

    public static void tooltip(Node node, String text) {
        Tooltip tip = new Tooltip(Lang.t(text));
        tip.setFont(Theme.font(12));
        tip.setWrapText(true);
        tip.setMaxWidth(280);
        tip.setShowDelay(Duration.millis(350));
        tip.setHideDelay(Duration.millis(120));
        tip.setShowDuration(Duration.seconds(20));
        Tooltip.install(node, tip);
        node.getProperties().put("tclTooltip", tip);
    }

    public static void rawTooltip(Node node, String text) {
        Tooltip tip = new Tooltip(text == null ? "" : text);
        tip.setFont(Theme.font(12));
        tip.setWrapText(true);
        tip.setMaxWidth(380);
        tip.setShowDelay(Duration.millis(300));
        tip.setHideDelay(Duration.millis(120));
        tip.setShowDuration(Duration.seconds(30));
        Tooltip.install(node, tip);
        node.getProperties().put("tclTooltip", tip);
    }

    // Android-style liquid fill: two wave layers plus inertia slosh after progress jumps
    public static final class LiquidProgress extends Region {
        private final Canvas canvas = new Canvas();
        private final AnimationTimer timer;
        private double target;
        private double level;
        private double slosh;
        private double sloshVelocity;
        private double phase;
        private long lastNanos;
        private boolean active;
        private Color frontColor = Color.web("#ffffff", 0.32);
        private Color backColor = Color.web("#ffffff", 0.14);

        public LiquidProgress(double size) {
            setMinSize(size, size);
            setPrefSize(size, size);
            setMaxSize(size, size);
            setPickOnBounds(false);
            setMouseTransparent(true);
            canvas.setWidth(size);
            canvas.setHeight(size);
            canvas.setMouseTransparent(true);
            getChildren().add(canvas);
            // Circular clip so the liquid looks contained in a round vessel
            setClip(new Circle(size / 2, size / 2, size / 2));
            timer = new AnimationTimer() {
                @Override
                public void handle(long now) {
                    tick(now);
                }
            };
            watchDisplayed(this, this::syncTimer);
        }

        public void setFill(Color front, Color back) {
            if (front != null) frontColor = front;
            if (back != null) backColor = back;
        }

        // Progress changes kick the surface; a damped spring settles it
        public void setProgress(double value) {
            double p = Math.max(0, Math.min(1, value));
            double delta = p - target;
            if (Math.abs(delta) > 0.0005) sloshVelocity += delta * 22;
            target = p;
            active = true;
            syncTimer();
            draw();
        }

        public double getProgress() {
            return target;
        }

        // Called when the parent button hides to stop the timer and avoid idle FX pulses
        public void pause() {
            active = false;
            timer.stop();
            lastNanos = 0;
        }

        private void syncTimer() {
            boolean run = active && isDisplayed(this) && branchVisible();
            if (run) {
                if (lastNanos == 0) lastNanos = System.nanoTime();
                timer.start();
            } else {
                timer.stop();
                lastNanos = 0;
            }
        }

        private boolean branchVisible() {
            for (javafx.scene.Node n = this; n != null; n = n.getParent()) {
                if (!n.isVisible()) return false;
            }
            return true;
        }

        private void tick(long now) {
            if (!active || !isDisplayed(this) || !branchVisible()) {
                stopTimerOnly();
                return;
            }
            if (lastNanos == 0) {
                lastNanos = now;
                return;
            }
            double dt = Math.min(0.05, (now - lastNanos) / 1_000_000_000.0);
            lastNanos = now;
            // Surface follows the target with slight lag for a liquid feel
            level += (target - level) * Math.min(1, dt * 7);
            // Damped spring: impulse drives lateral slosh and gradually settles
            sloshVelocity += (-34 * slosh - 5.4 * sloshVelocity) * dt;
            slosh += sloshVelocity * dt;
            phase += dt * 3.1;
            draw();
        }

        private void stopTimerOnly() {
            timer.stop();
            lastNanos = 0;
        }

        private void draw() {
            double w = canvas.getWidth();
            double h = canvas.getHeight();
            if (w <= 0 || h <= 0) return;
            GraphicsContext gc = canvas.getGraphicsContext2D();
            gc.clearRect(0, 0, w, h);
            double surface = h * (1 - level);
            if (surface >= h) return;
            double amp = Math.min(3.4, 1.0 + Math.abs(slosh) * 2.2);
            // Lateral slosh: center wave plus tilt around the midline
            double sway = Math.sin(phase * 0.7) * 1.2 + slosh * 6.0;
            fillWave(gc, w, h, surface - 1.4 + Math.sin(phase * 0.9) * 0.8,
                    amp * 1.35, phase * 0.72, 1.1, backColor, sway * 0.7);
            fillWave(gc, w, h, surface, amp, phase, 1.45, frontColor, sway);
        }

        private static void fillWave(GraphicsContext gc, double w, double h, double baseY,
                double amp, double ph, double freqScale, Color color, double sway) {
            gc.setFill(color);
            gc.beginPath();
            gc.moveTo(-2, h + 2);
            double step = Math.max(1.5, w / 24);
            for (double x = -2; x <= w + 2; x += step) {
                double t = x / w;
                double y = baseY
                        + amp * Math.sin(t * 2 * Math.PI * freqScale + ph)
                        + amp * 0.55 * Math.sin(t * 2 * Math.PI * freqScale * 1.8 - ph * 1.2)
                        + sway * Math.sin(t * Math.PI);
                gc.lineTo(x, Math.max(-2, y));
            }
            gc.lineTo(w + 2, h + 2);
            gc.closePath();
            gc.fill();
        }
    }
}
