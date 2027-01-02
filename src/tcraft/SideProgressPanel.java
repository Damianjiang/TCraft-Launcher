package tcraft;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.util.Locale;

// Left slide-in progress panel matching the launch panel animation.
final class SideProgressPanel {

    private static final double PANEL_WIDTH = 364;

    private final MainWindow win;
    private final StackPane layer;
    private final Rectangle mask;
    private final BorderPane panel;
    private final VBox inner;
    private final Ui.Loading loading;
    private final Label stepValue;
    private final Label filesValue;
    private final Label percentValue;
    private final Rectangle fill;
    private final StackPane cancelBtn;
    private final Runnable cancelAction;
    private final javafx.event.EventHandler<MouseEvent> blocker = this::blockOutside;

    private Timeline progressAnim;
    private PauseTransition closeDelay;
    private long lastProgressAt;
    private double lastProgress = -1;
    private boolean closed;
    private boolean closing;
    private boolean cancelRequested;

    SideProgressPanel(MainWindow win, StackPane layer, String title, String subject, Runnable cancelAction) {
        this.win = win;
        this.layer = layer;
        this.cancelAction = cancelAction;

        mask = new Rectangle();
        mask.widthProperty().bind(layer.widthProperty());
        mask.heightProperty().bind(layer.heightProperty());
        mask.setFill(Color.web("#000000", 0.25));
        mask.setOpacity(0);

        panel = new BorderPane();
        panel.setBackground(Ui.fill(Theme.panelBg(), 0));
        panel.setBorder(new javafx.scene.layout.Border(new javafx.scene.layout.BorderStroke(
                Theme.gray3, javafx.scene.layout.BorderStrokeStyle.SOLID,
                javafx.scene.layout.CornerRadii.EMPTY,
                new javafx.scene.layout.BorderWidths(0, 1, 0, 0))));
        panel.setPrefWidth(PANEL_WIDTH);
        panel.setMaxWidth(0);
        panel.setMinWidth(0);
        panel.setMaxHeight(Double.MAX_VALUE);
        panel.setEffect(new javafx.scene.effect.DropShadow(26, 6, 0,
                new Color(Theme.text.getRed(), Theme.text.getGreen(), Theme.text.getBlue(), 0.45)));
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(panel.widthProperty());
        clip.heightProperty().bind(panel.heightProperty());
        panel.setClip(clip);

        inner = new VBox(0);
        inner.setPadding(new Insets(26, 26, 24, 26));
        inner.setPrefWidth(PANEL_WIDTH);
        inner.setMaxWidth(PANEL_WIDTH);
        inner.setOpacity(0);

        Label titleLabel = Ui.bold(title, 23, Theme.accent);
        Region line = new Region();
        line.setMinHeight(2);
        line.setMaxHeight(2);
        line.setMaxWidth(Double.MAX_VALUE);
        line.setBackground(Ui.fill(Theme.accent, 0));
        VBox.setMargin(line, new Insets(2, 0, 0, 0));

        loading = new Ui.Loading(260, 76, "");
        loading.start();
        VBox.setMargin(loading, new Insets(6, 0, 2, 0));

        Label name = Ui.label("", 13, Theme.gray2);
        name.setText(subject == null ? "" : subject);
        name.setAlignment(Pos.CENTER);
        name.setMaxWidth(Double.MAX_VALUE);
        name.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
        VBox.setMargin(name, new Insets(4, 0, 0, 0));

        StackPane bar = new StackPane();
        bar.setMaxWidth(Double.MAX_VALUE);
        Rectangle track = new Rectangle();
        track.setHeight(4);
        track.widthProperty().bind(inner.widthProperty().subtract(52));
        track.setFill(Color.web(
                String.format("#%02x%02x%02x",
                        (int) (Theme.gray3.getRed() * 255), (int) (Theme.gray3.getGreen() * 255),
                        (int) (Theme.gray3.getBlue() * 255)), 0.25));
        fill = new Rectangle();
        fill.setHeight(4);
        fill.setWidth(0);
        fill.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0, Theme.accentLight), new Stop(0.6, Theme.accent)));
        StackPane.setAlignment(fill, Pos.CENTER_LEFT);
        bar.getChildren().addAll(track, fill);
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
        stepValue = valueLabel(Lang.t("准备中"));
        info.add(stepValue, 3, 0);
        info.add(keyLabel("已处理文件"), 1, 1);
        filesValue = valueLabel("0 / 0");
        info.add(filesValue, 3, 1);
        info.add(keyLabel("完成进度"), 1, 2);
        percentValue = valueLabel("0.0 %");
        info.add(percentValue, 3, 2);

        HBox actions = new HBox(10);
        actions.setAlignment(Pos.CENTER_RIGHT);
        cancelBtn = Ui.button("取消", Ui.BTN_NORMAL, this::cancel);
        cancelBtn.setMinWidth(70);
        actions.getChildren().add(cancelBtn);
        VBox.setMargin(actions, new Insets(18, 0, 0, 0));

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        spacer.setMinHeight(30);
        inner.getChildren().addAll(titleLabel, line, loading, name, bar, info, spacer, actions);
        panel.setCenter(inner);
    }

    private static Label keyLabel(String text) {
        Label l = Ui.label(text, 12.5, Theme.text);
        l.setOpacity(0.5);
        return l;
    }

    private static Label valueLabel(String text) {
        return Ui.label(text, 12.5, Theme.text);
    }

    private void blockOutside(MouseEvent event) {
        Node target = event.getTarget() instanceof Node n ? n : null;
        while (target != null) {
            if (target == panel) return;
            target = target.getParent();
        }
        event.consume();
    }

    void show() {
        layer.getChildren().setAll(mask, panel);
        layer.setVisible(true);
        layer.setPickOnBounds(true);
        layer.addEventFilter(MouseEvent.MOUSE_PRESSED, blocker);
        layer.addEventFilter(MouseEvent.MOUSE_RELEASED, blocker);
        layer.addEventFilter(MouseEvent.MOUSE_CLICKED, blocker);
        StackPane.setAlignment(panel, Pos.CENTER_LEFT);

        FadeTransition maskIn = new FadeTransition(Duration.millis(200), mask);
        maskIn.setToValue(1);
        maskIn.play();

        inner.setScaleX(0.8);
        inner.setScaleY(0.8);
        inner.setOpacity(0);
        Timeline slide = new Timeline(new KeyFrame(Duration.millis(190),
                new KeyValue(panel.maxWidthProperty(), PANEL_WIDTH, Interpolator.EASE_OUT)));
        slide.play();
        Timeline fade = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(inner.opacityProperty(), 0.0)),
                new KeyFrame(Duration.millis(150), new KeyValue(inner.opacityProperty(), 1.0,
                        Interpolator.EASE_OUT)));
        fade.setDelay(Duration.millis(100));
        fade.play();
        Timeline grow = new Timeline(new KeyFrame(Duration.millis(500),
                new KeyValue(inner.scaleXProperty(), 1, Ui.EASE_OUT_BACK_MIDDLE),
                new KeyValue(inner.scaleYProperty(), 1, Ui.EASE_OUT_BACK_MIDDLE)));
        grow.setDelay(Duration.millis(100));
        grow.play();
    }

    void update(String stage, double progress, int done, int total) {
        javafx.application.Platform.runLater(() -> {
            if (closed || closing) return;
            if (stage != null && !stage.isEmpty() && !cancelRequested) stepValue.setText(Lang.t(stage));
            filesValue.setText(Math.max(0, done) + " / " + Math.max(0, total));
            setProgress(progress);
        });
    }

    private void setProgress(double value) {
        double clamped = Math.max(0, Math.min(1, value));
        long now = System.currentTimeMillis();
        if (clamped < 1 && now - lastProgressAt < 120
                && Math.abs(clamped - lastProgress) < 0.03) return;
        lastProgressAt = now;
        lastProgress = clamped;
        double w = inner.getWidth() - 52;
        if (w <= 0) w = 260;
        if (progressAnim != null) progressAnim.stop();
        progressAnim = new Timeline(new KeyFrame(Duration.millis(250),
                new KeyValue(fill.widthProperty(), Math.max(0, clamped * w), Interpolator.EASE_BOTH)));
        progressAnim.play();
        percentValue.setText(String.format(Locale.ROOT, "%.1f %%", clamped * 100));
    }

    private void cancel() {
        if (closing) return;
        cancelRequested = true;
        cancelBtn.setDisable(true);
        stepValue.setText(Lang.t("正在取消…"));
        if (cancelAction != null) cancelAction.run();
    }

    void finish(String stage, boolean success, Runnable onClosed) {
        javafx.application.Platform.runLater(() -> {
            if (closed || closing) {
                if (onClosed != null) onClosed.run();
                return;
            }
            loading.stop();
            cancelBtn.setDisable(true);
            if (stage != null && !stage.isEmpty()) stepValue.setText(Lang.t(stage));
            if (success) setProgress(1);
            if (closeDelay != null) closeDelay.stop();
            closeDelay = new PauseTransition(Duration.millis(success ? 650 : 1100));
            closeDelay.setOnFinished(e -> close(onClosed));
            closeDelay.play();
        });
    }

    void close(Runnable onClosed) {
        if (closing) return;
        closing = true;
        loading.stop();
        if (closeDelay != null) closeDelay.stop();
        if (progressAnim != null) progressAnim.stop();
        layer.removeEventFilter(MouseEvent.MOUSE_PRESSED, blocker);
        layer.removeEventFilter(MouseEvent.MOUSE_RELEASED, blocker);
        layer.removeEventFilter(MouseEvent.MOUSE_CLICKED, blocker);
        FadeTransition maskOut = new FadeTransition(Duration.millis(180), mask);
        maskOut.setToValue(0);
        maskOut.play();
        Timeline close = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(inner.opacityProperty(), inner.getOpacity()),
                        new KeyValue(inner.scaleXProperty(), inner.getScaleX()),
                        new KeyValue(inner.scaleYProperty(), inner.getScaleY())),
                new KeyFrame(Duration.millis(80), new KeyValue(inner.opacityProperty(), 0)),
                new KeyFrame(Duration.millis(150),
                        new KeyValue(inner.scaleXProperty(), 0.8, Ui.EASE_OUT_FLUENT_WEAK),
                        new KeyValue(inner.scaleYProperty(), 0.8, Ui.EASE_OUT_FLUENT_WEAK)),
                new KeyFrame(Duration.millis(240), new KeyValue(panel.maxWidthProperty(), 0,
                        Interpolator.EASE_IN)));
        close.setOnFinished(e -> {
            if (closed) return;
            closed = true;
            layer.getChildren().clear();
            layer.setVisible(false);
            layer.setPickOnBounds(false);
            win.sidePanelClosed(this);
            if (onClosed != null) onClosed.run();
        });
        close.play();
    }
}
