package tcraft;

// JavaFX-only dialog used before the main window exists.
public final class BootDialog extends javafx.application.Application {

    private static volatile String title;
    private static volatile String message;
    private static volatile String primaryLabel;
    private static volatile String secondaryLabel;
    private static volatile boolean primaryClicked;

    // Blocks until the dialog is closed; returns true when the primary button was clicked.
    public static boolean show(String dialogTitle, String text, String primary, String secondary) {
        title = dialogTitle == null ? "TCraft Launcher" : dialogTitle;
        message = text == null ? "" : text;
        primaryLabel = primary == null || primary.isEmpty() ? Lang.t("确定") : primary;
        secondaryLabel = secondary;
        primaryClicked = false;
        try {
            javafx.application.Application.launch(BootDialog.class);
            return primaryClicked;
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public void start(javafx.stage.Stage stage) {
        javafx.scene.control.Label heading = new javafx.scene.control.Label(title);
        heading.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #1f2430;");

        javafx.scene.control.Label body = new javafx.scene.control.Label(message);
        body.setWrapText(true);
        body.setMaxWidth(Double.MAX_VALUE);
        body.setStyle("-fx-font-size: 12.5px; -fx-text-fill: #343d4a;");

        javafx.scene.control.ScrollPane scroll = new javafx.scene.control.ScrollPane(body);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportWidth(440);
        int lines = Math.max(1, message.split("\\R", -1).length);
        scroll.setPrefViewportHeight(Math.min(300, Math.max(44, lines * 19 + 16)));
        scroll.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-padding: 0;");

        javafx.scene.control.Button primary = new javafx.scene.control.Button(primaryLabel);
        primary.setDefaultButton(true);
        primary.setStyle("-fx-background-color: #1370f3; -fx-text-fill: #ffffff; -fx-background-radius: 6;"
                + " -fx-padding: 6 16 6 16; -fx-font-size: 12.5px;");
        primary.setOnAction(e -> {
            primaryClicked = true;
            javafx.application.Platform.exit();
        });

        javafx.scene.layout.HBox buttons = new javafx.scene.layout.HBox(10, primary);
        buttons.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        if (secondaryLabel != null && !secondaryLabel.isEmpty()) {
            javafx.scene.control.Button secondary = new javafx.scene.control.Button(secondaryLabel);
            secondary.setCancelButton(true);
            secondary.setStyle("-fx-background-color: #e6e8eb; -fx-text-fill: #343d4a; -fx-background-radius: 6;"
                    + " -fx-padding: 6 16 6 16; -fx-font-size: 12.5px;");
            secondary.setOnAction(e -> {
                primaryClicked = false;
                javafx.application.Platform.exit();
            });
            buttons.getChildren().add(0, secondary);
        }

        javafx.scene.layout.VBox root = new javafx.scene.layout.VBox(14, heading, scroll, buttons);
        root.setPadding(new javafx.geometry.Insets(18, 20, 16, 20));
        root.setStyle("-fx-background-color: #fbfbfb;");

        stage.setTitle("TCraft Launcher");
        stage.setScene(new javafx.scene.Scene(root));
        stage.setResizable(false);
        try {
            java.net.URL icon = BootDialog.class.getResource("/res/images/icon-256.png");
            if (icon != null) stage.getIcons().add(new javafx.scene.image.Image(icon.toString()));
        } catch (Throwable ignored) {
        }
        stage.setOnCloseRequest(e -> {
            primaryClicked = false;
            javafx.application.Platform.exit();
        });
        stage.show();
        stage.centerOnScreen();
    }
}
