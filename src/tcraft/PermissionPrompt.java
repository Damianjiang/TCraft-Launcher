package tcraft;

import javafx.application.Platform;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

// Shows the TCL permission card on the JavaFX thread and bridges blocking callers.
final class PermissionPrompt {

    private PermissionPrompt() {
    }

    static void askAsync(MainWindow win, String name, String version, String id,
                         String label, String description, Consumer<Boolean> result) {
        if (!Platform.isFxApplicationThread() || win == null || win.stage == null || !win.stage.isShowing()) {
            result.accept(null);
            return;
        }
        Dialogs.permission(win, name, version, id, label, description, result);
    }

    static Boolean askOnFx(MainWindow win, String name, String version, String id,
                           String label, String description) {
        if (!Platform.isFxApplicationThread() || win == null || win.stage == null || !win.stage.isShowing()) {
            return null;
        }
        Object loopKey = new Object();
        AtomicBoolean entered = new AtomicBoolean();
        AtomicBoolean done = new AtomicBoolean();
        AtomicReference<Boolean> result = new AtomicReference<>();
        Dialogs.permission(win, name, version, id, label, description, choice -> {
            result.set(choice);
            done.set(true);
            if (entered.get()) {
                try {
                    Platform.exitNestedEventLoop(loopKey, choice);
                } catch (IllegalArgumentException ignored) {
                }
            }
        });
        entered.set(true);
        if (!done.get()) {
            Object value = Platform.enterNestedEventLoop(loopKey);
            if (value instanceof Boolean bool) result.set(bool);
        }
        return result.get();
    }
}
