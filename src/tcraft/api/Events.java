package tcraft.api;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

// Launcher events and a plugin-to-plugin event bus.
// Subscriptions are removed when the plugin is disabled or reloaded.
public final class Events {

    private final PluginHost host;
    private final PluginContext ctx;

    Events(PluginHost host, PluginContext ctx) {
        this.host = host;
        this.ctx = ctx;
    }

    // Subscribes to a launcher or custom event; the callback runs on the JavaFX thread.
    public void on(String name, Consumer<Event> handler) {
        if (name == null || name.isBlank() || handler == null) return;
        host.listen(name.trim(), handler);
    }

    // Subscribes once; the listener removes itself before the callback runs.
    public void once(String name, Consumer<Event> handler) {
        if (name == null || name.isBlank() || handler == null) return;
        String event = name.trim();
        AtomicReference<Consumer<Event>> ref = new AtomicReference<>();
        ref.set(ev -> {
            host.unlisten(event, ref.get());
            handler.accept(ev);
        });
        host.listen(event, ref.get());
    }

    // Subscribes to every launcher and custom event.
    public void onAny(Consumer<Event> handler) {
        on(LauncherEvents.WILDCARD, handler);
    }

    // Removes one exact on() subscription; use off(name) to also clear once() listeners.
    public void off(String name, Consumer<Event> handler) {
        if (name == null || name.isBlank()) return;
        if (handler == null) {
            off(name);
            return;
        }
        host.unlisten(name.trim(), handler);
    }

    // Removes every subscription this plugin registered for the event.
    public void off(String name) {
        if (name == null || name.isBlank()) return;
        host.unlisten(name.trim(), null);
    }

    public void offAny(Consumer<Event> handler) {
        if (handler == null) {
            off(LauncherEvents.WILDCARD);
            return;
        }
        host.unlisten(LauncherEvents.WILDCARD, handler);
    }

    // Returns every built-in launcher event name in the current standard.
    public List<String> names() {
        return LauncherEvents.all();
    }

    // Fires a custom event to every enabled plugin, including this one.
    public void emit(String name, Map<String, Object> data) {
        if (name == null || name.isBlank()) return;
        host.emit(name.trim(), data == null ? Map.of() : data);
    }

    // Fires a custom event with no payload.
    public void emit(String name) {
        emit(name, Map.of());
    }

    // Writes a message to the launcher log.
    public void log(String message) {
        ctx.log(message);
    }
}
