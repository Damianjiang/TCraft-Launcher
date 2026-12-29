package tcraft;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

// Small logo-only startup window shown while the main window is built.
final class Splash {

    private static final double LOGO_SIZE = 160;
    private static final Color BACKGROUND = Color.web("#1b1f26");

    private final Stage stage;
    private boolean active;

    Splash(Stage stage) {
        this.stage = stage;
        stage.initStyle(StageStyle.UNDECORATED);
        stage.setTitle("TCraft Launcher");
        Image icon = load("/res/images/icon-256.png");
        if (icon != null) stage.getIcons().add(icon);

        // Opaque dark background: never relies on system transparency and never flashes white.
        StackPane root = new StackPane();
        root.setAlignment(Pos.CENTER);
        root.setStyle("-fx-background-color: #1b1f26;");
        Image logo = load("/res/images/Logo.png");
        if (logo != null) {
            ImageView view = new ImageView(logo);
            view.setFitWidth(LOGO_SIZE);
            view.setFitHeight(LOGO_SIZE);
            view.setPreserveRatio(true);
            view.setSmooth(true);
            root.getChildren().add(view);
        }
        stage.setScene(new Scene(root, LOGO_SIZE, LOGO_SIZE, BACKGROUND));
        stage.setWidth(LOGO_SIZE);
        stage.setHeight(LOGO_SIZE);
        stage.centerOnScreen();
    }

    void show() {
        stage.show();
        active = true;
    }

    // Fades the logo out, reveals the main window, then closes the splash stage.
    void fadeOut(Runnable onDone) {
        Runnable finish = () -> {
            active = false;
            if (onDone != null) onDone.run();
            try {
                stage.close();
            } catch (Throwable ignored) {
            }
        };
        if (!active) {
            finish.run();
            return;
        }
        Timeline fade = new Timeline(new KeyFrame(Duration.millis(180),
                new KeyValue(stage.opacityProperty(), 0, Interpolator.EASE_BOTH)));
        fade.setOnFinished(e -> finish.run());
        fade.play();
    }

    void abort() {
        if (!active) return;
        active = false;
        try {
            stage.hide();
        } catch (Throwable ignored) {
        }
    }

    private static Image load(String path) {
        try (java.io.InputStream in = Splash.class.getResourceAsStream(path)) {
            if (in == null) return null;
            Image img = new Image(in, LOGO_SIZE, LOGO_SIZE, true, true);
            return img.isError() ? null : img;
        } catch (Exception e) {
            return null;
        }
    }
}
