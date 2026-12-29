package tcraft.api;

import javafx.stage.Stage;

import java.util.function.Function;

// UI extension; register pages and buttons in onLoad.
public final class Ui {

    private final PluginHost host;

    Ui(PluginHost host) {
        this.host = host;
    }

    // Add a page to More.
    public void page(String id, String title, String icon, Function<PageView, javafx.scene.Node> builder) {
        host.addPage(id, title, icon, builder);
    }

    public void page(String id, String title, Function<PageView, javafx.scene.Node> builder) {
        page(id, title, "puzzle", builder);
    }

    public void toolButton(String text, Runnable action) {
        host.addToolButton(Widgets.button(text, action));
    }

    public void toolButton(javafx.scene.Node node) {
        host.addToolButton(node);
    }

    // Title bar icon button, e.g. star / puzzle.
    public void titleButton(String icon, String tooltip, Runnable action) {
        host.addTitleButton(tcraft.Ui.iconButtonWhite(
                icon == null || icon.isBlank() ? "puzzle" : icon, 28, 16, tooltip, action));
    }

    public void launchButton(String text, Runnable action) {
        host.addLaunchButton(Widgets.button(text, action));
    }

    public void launchButton(javafx.scene.Node node) {
        host.addLaunchButton(node);
    }

    public void floatButton(String icon, String tooltip, Runnable action) {
        host.addFloatButton(tcraft.Ui.iconButton(
                icon == null || icon.isBlank() ? "puzzle" : icon, 38, 18, tooltip, action));
    }

    // Rebuild plugin-related UI.
    public void refresh() {
        tcraft.Plugins.get().refreshUi();
    }

    public Stage stage() {
        return host.stage();
    }

    public javafx.scene.Scene scene() {
        return host.stage() == null ? null : host.stage().getScene();
    }

    // Open a built-in page; see docs for args.
    public void openPage(String key) {
        tcraft.Plugins.get().openPage(key);
    }
}
