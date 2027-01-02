package tcraft.api;

import java.util.Map;
import java.util.function.Consumer;

// Launcher bridge; plugins should not call it directly.
public interface PluginHost {

    PluginInfo info();

    void addPage(String id, String title, String icon, java.util.function.Function<PageView, javafx.scene.Node> builder);

    void addToolButton(javafx.scene.Node node);

    void addTitleButton(javafx.scene.Node node);

    void addLaunchButton(javafx.scene.Node node);

    void addFloatButton(javafx.scene.Node node);

    void addCommand(String name, String description, Consumer<CommandContext> handler);

    void runCommand(String name, String args);

    void toast(String title, String message, int type);

    void message(String title, String text, boolean error);

    void confirm(String title, String text, Runnable onOk, boolean danger);

    void custom(javafx.scene.Node node);

    void closeModal();

    String input(String title, String hint, String defaultValue);

    String storageGet(String key, String defaultValue);

    void storageSet(String key, String value);

    void storageSave();

    void listen(String event, Consumer<Event> handler);

    // Removes matching listeners for the event; a null handler removes all of them.
    void unlisten(String event, Consumer<Event> handler);

    // Broadcasts a launcher or plugin custom event.
    default void emit(String event, Map<String, Object> data) {
    }

    void log(String message);

    void launchGame();

    void refreshLauncher();

    javafx.stage.Stage stage();

    String launcherVersion();

    // Runtime permission bridge; returns false when denied or unavailable.
    default boolean hasPermission(String permission) {
        return false;
    }

    default boolean requestPermission(String permission) {
        return false;
    }
}
