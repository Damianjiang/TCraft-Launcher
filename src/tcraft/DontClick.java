package tcraft;

import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.layout.Background;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// Easter egg: three identical buttons, each firing a different harmless full-screen effect.
// Every monitor gets a transparent always-on-top stage sharing one timeline.
// All stages close on finish; no settings, theme colors or files are changed.
final class DontClick {

    private static final Random RANDOM = new Random();
    private static final List<Stage> stages = new ArrayList<>();
    private static Timeline running;

    private DontClick() {
    }

    static void show(MainWindow win) {
        VBox card = Dialogs.msgCard("千万别点");
        VBox body = Ui.vbox(10);
        body.setPadding(new Insets(14, 7, 0, 7));
        javafx.scene.control.Label text = Ui.label(
                "三个按钮一模一样… 挑一个？", 13, Theme.text);
        text.setWrapText(true);
        text.setMaxWidth(Double.MAX_VALUE);
        body.getChildren().add(text);
        var actions = Ui.buttonRow(12);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setPadding(new Insets(15, 7, 0, 7));
        for (int i = 0; i < 3; i++) {
            final int which = i;
            actions.getChildren().add(Ui.button("真点啊", i == 1 ? Ui.BTN_RED : Ui.BTN_NORMAL,
                    () -> {
                        win.closeModal();
                        prank(win, which);
                    }));
        }
        card.getChildren().addAll(body, actions);
        win.showModal(card, false, Theme.warnMask);
    }

    private static void prank(MainWindow win, int which) {
        if (!stages.isEmpty()) return;
        stop();
        // One transparent stage per monitor, so the effect covers the whole screen
        // instead of being clipped to the launcher window.
        for (Screen s : Screen.getScreens()) {
            Rectangle2D b = s.getBounds();
            StackPane pane = Ui.stack();
            pane.setMouseTransparent(true);
            pane.setPickOnBounds(false);
            pane.setBackground(Ui.fill(Color.TRANSPARENT, 0));
            pane.setOpacity(0);
            Scene scene = new Scene(pane, b.getWidth(), b.getHeight());
            scene.setFill(Color.TRANSPARENT);
            try {
                Stage st = new Stage(StageStyle.TRANSPARENT);
                st.setScene(scene);
                st.setX(b.getMinX());
                st.setY(b.getMinY());
                st.setWidth(b.getWidth());
                st.setHeight(b.getHeight());
                st.setAlwaysOnTop(true);
                st.setResizable(false);
                st.show();
                stages.add(st);
            } catch (Throwable ignored) {
                // A display without transparent-stage support simply gets no overlay.
            }
        }
        if (stages.isEmpty()) return;

        int effect = which == 0 ? 0 : which == 1 ? 1 : 2;
        String name = switch (effect) {
            case 0 -> "bro，这可是闪光弹啊！";
            case 1 -> "哎哟 白屏了";
            default -> "彩虹攻击 ——";
        };
        win.toast(name, "别慌 几秒就好", 2);

        Timeline tl = new Timeline();
        tl.setCycleCount(1);
        switch (effect) {
            case 0 -> {
                // Full-screen flashbang: solid white, then fade out.
                paint(Ui.fill(Color.WHITE, 0));
                opacityAll(1);
                fadeTo(0, Duration.seconds(1.4), tl);
            }
            case 1 -> {
                // Brief white-out before fading.
                paint(Ui.fill(Color.WHITE, 0));
                opacityAll(0.94);
                fadeTo(0.94, Duration.millis(1100), tl);
                fadeTo(0, Duration.millis(1900), tl);
            }
            default -> {
                // Whole-screen rainbow: a multi-stop gradient whose hue keeps shifting.
                paint(rainbow(0));
                opacityAll(0.72);
                for (int i = 0; i < 18; i++) {
                    double shift = (i * 37 + RANDOM.nextInt(24)) % 360;
                    tl.getKeyFrames().add(new KeyFrame(Duration.millis(i * 110),
                            e -> paint(rainbow(shift))));
                }
                fadeTo(0, Duration.millis(2200), tl);
            }
        }
        tl.setOnFinished(e -> cleanup());
        running = tl;
        tl.play();
    }

    private static Background rainbow(double shift) {
        List<Stop> stops = new ArrayList<>();
        for (int i = 0; i <= 6; i++) {
            stops.add(new Stop(i / 6.0, Color.hsb((shift + i * 60) % 360, 0.8, 1.0)));
        }
        return Ui.fill(new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE, stops), 0);
    }

    private static void paint(Background bg) {
        for (Stage st : stages) {
            ((StackPane) st.getScene().getRoot()).setBackground(bg);
        }
    }

    private static void opacityAll(double value) {
        for (Stage st : stages) {
            ((StackPane) st.getScene().getRoot()).setOpacity(value);
        }
    }

    private static void fadeTo(double value, Duration at, Timeline tl) {
        for (Stage st : stages) {
            StackPane pane = (StackPane) st.getScene().getRoot();
            tl.getKeyFrames().add(new KeyFrame(at, new KeyValue(pane.opacityProperty(), value)));
        }
    }

    private static void stop() {
        if (running != null) {
            running.stop();
            running = null;
        }
    }

    private static void cleanup() {
        stop();
        for (Stage st : stages) {
            try {
                st.close();
            } catch (Throwable ignored) {
            }
        }
        stages.clear();
    }
}
