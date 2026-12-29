package tcraft.api;

// Plugin entry; callbacks run on the FX thread, do not block.
public interface TcraftPlugin {

    default void onLoad(PluginContext ctx) throws Exception {
    }

    default void onEnable() {
    }

    default void onDisable() {
    }

    default void onInstall(PluginContext ctx) {
    }

    default void onUninstall(PluginContext ctx) {
    }
}
