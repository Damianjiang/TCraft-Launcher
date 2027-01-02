package tcraft.api;

import java.util.List;

// Runtime permission checks for plugin API calls.
public final class Permissions {

    public static final String STORAGE = "storage";
    public static final String NETWORK = "network";
    public static final String FILES = "files";
    public static final String PROCESSES = "processes";
    public static final String DESKTOP = "desktop";
    public static final String CLIPBOARD = "clipboard";
    public static final String OPENLINK = "openlink";
    public static final String TOAST = "toast";
    public static final String LAUNCHER = "launcher";
    public static final String SYSTEM = "system";

    private static final List<String> ALL = List.of(
            STORAGE, NETWORK, FILES, PROCESSES, DESKTOP,
            CLIPBOARD, OPENLINK, TOAST, LAUNCHER, SYSTEM);
    private static final List<String> PORTABLE = List.of(
            STORAGE, NETWORK, CLIPBOARD, OPENLINK, TOAST);

    private final PluginHost host;

    Permissions(PluginHost host) {
        this.host = host;
    }

    // All permissions accepted for desktop code plugins.
    public static List<String> all() {
        return ALL;
    }

    // Permissions supported by portable packages on both desktop and Android.
    public static List<String> portable() {
        return PORTABLE;
    }

    // Returns whether the user already granted this permission to the current plugin version.
    public boolean has(String permission) {
        return host.hasPermission(permission);
    }

    // Asks the user when needed; returns false when denied or unavailable.
    public boolean request(String permission) {
        return host.requestPermission(permission);
    }

    // Blocks the operation with PermissionDeniedException when the user does not allow it.
    public void require(String permission) {
        if (!request(permission)) throw new PermissionDeniedException(permission);
    }

    // Permissions declared in the plugin manifest.
    public List<String> declared() {
        return host.info().permissions;
    }
}
