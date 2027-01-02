package tcraft.api;

import java.util.List;

// Canonical event names for the TCraft Plugin Standard.
public final class LauncherEvents {

    public static final String WILDCARD = "*";

    public static final String APP_START = "app.start";
    public static final String APP_EXIT = "app.exit";
    public static final String SETTINGS_CHANGE = "settings.change";
    public static final String DATA_EXPORT = "data.export";
    public static final String DATA_IMPORT = "data.import";
    public static final String PAGE_OPEN = "page.open";
    public static final String PAGE_CLOSE = "page.close";

    public static final String INSTANCE_SELECT = "instance.select";
    public static final String INSTANCE_CREATE = "instance.create";
    public static final String INSTANCE_UPDATE = "instance.update";
    public static final String INSTANCE_DELETE = "instance.delete";
    public static final String INSTANCE_RENAME = "instance.rename";
    public static final String INSTANCE_FAVORITE = "instance.favorite";
    public static final String INSTANCE_UPGRADE = "instance.upgrade";
    public static final String INSTANCE_EXPORT = "instance.export";
    public static final String INSTANCE_SETTINGS_CHANGE = "instance.settings.change";
    public static final String INSTANCE_CONTENT_CHANGE = "instance.content.change";

    public static final String GAME_LAUNCH = "game.launch";
    public static final String GAME_LAUNCH_CANCELLED = "game.launch.cancelled";
    public static final String GAME_LAUNCH_FAILED = "game.launch.failed";
    public static final String GAME_STARTED = "game.started";
    public static final String GAME_EXIT = "game.exit";
    public static final String GAME_CRASH = "game.crash";
    public static final String GAME_STOP = "game.stop";

    public static final String ACCOUNT_SELECT = "account.select";
    public static final String ACCOUNT_ADD = "account.add";
    public static final String ACCOUNT_REMOVE = "account.remove";
    public static final String ACCOUNT_LOGIN_START = "account.login.start";
    public static final String ACCOUNT_LOGIN_SUCCESS = "account.login.success";
    public static final String ACCOUNT_LOGIN_FAILED = "account.login.failed";
    public static final String ACCOUNT_REFRESH = "account.refresh";

    public static final String TASK_ADDED = "task.added";
    public static final String TASK_COMPLETE = "task.complete";
    public static final String TASK_FAILED = "task.failed";
    public static final String TASK_CANCELED = "task.canceled";
    public static final String TASK_CANCEL_REQUESTED = "task.cancel.requested";

    public static final String BACKUP_CREATE = "backup.create";
    public static final String BACKUP_RESTORE = "backup.restore";
    public static final String BACKUP_UPDATE = "backup.update";
    public static final String BACKUP_DELETE = "backup.delete";

    public static final String PLUGIN_INSTALL = "plugin.install";
    public static final String PLUGIN_LOADED = "plugin.loaded";
    public static final String PLUGIN_ENABLED = "plugin.enabled";
    public static final String PLUGIN_DISABLED = "plugin.disabled";
    public static final String PLUGIN_UNLOADED = "plugin.unloaded";
    public static final String PLUGIN_FAILED = "plugin.failed";
    public static final String PLUGIN_RELOAD = "plugin.reload";
    public static final String PLUGIN_UNINSTALL = "plugin.uninstall";
    public static final String PLUGIN_ERROR = "plugin.error";

    public static final String ENGINE_INSTALLED = "engine.installed";

    public static final List<String> ALL = List.of(
            APP_START, APP_EXIT, SETTINGS_CHANGE, DATA_EXPORT, DATA_IMPORT, PAGE_OPEN, PAGE_CLOSE,
            INSTANCE_SELECT, INSTANCE_CREATE, INSTANCE_UPDATE, INSTANCE_DELETE, INSTANCE_RENAME,
            INSTANCE_FAVORITE, INSTANCE_UPGRADE, INSTANCE_EXPORT, INSTANCE_SETTINGS_CHANGE,
            INSTANCE_CONTENT_CHANGE,
            GAME_LAUNCH, GAME_LAUNCH_CANCELLED, GAME_LAUNCH_FAILED, GAME_STARTED, GAME_EXIT,
            GAME_CRASH, GAME_STOP,
            ACCOUNT_SELECT, ACCOUNT_ADD, ACCOUNT_REMOVE, ACCOUNT_LOGIN_START, ACCOUNT_LOGIN_SUCCESS,
            ACCOUNT_LOGIN_FAILED, ACCOUNT_REFRESH,
            TASK_ADDED, TASK_COMPLETE, TASK_FAILED, TASK_CANCELED, TASK_CANCEL_REQUESTED,
            BACKUP_CREATE, BACKUP_RESTORE, BACKUP_UPDATE, BACKUP_DELETE,
            PLUGIN_INSTALL, PLUGIN_LOADED, PLUGIN_ENABLED, PLUGIN_DISABLED, PLUGIN_UNLOADED,
            PLUGIN_FAILED, PLUGIN_RELOAD, PLUGIN_UNINSTALL, PLUGIN_ERROR,
            ENGINE_INSTALLED);

    private LauncherEvents() {
    }

    public static List<String> all() {
        return ALL;
    }
}
