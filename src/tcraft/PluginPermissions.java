package tcraft;

import javafx.application.Platform;
import tcraft.api.Permissions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;

// Permission catalog, persistent per-version decisions and TCL prompt flow.
final class PluginPermissions {

    static final String ALLOWED = "allowed";
    static final String DENIED = "denied";
    static final String UNKNOWN = "unknown";

    private static final Object LOCK = new Object();
    private static final Map<String, CompletableFuture<Boolean>> PENDING = new HashMap<>();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static final LinkedHashMap<String, Info> INFO = new LinkedHashMap<>();

    static final class Info {
        final String id;
        final String labelKey;
        final String descKey;

        Info(String id, String labelKey, String descKey) {
            this.id = id;
            this.labelKey = labelKey;
            this.descKey = descKey;
        }
    }

    static {
        INFO.put(Permissions.STORAGE, new Info(Permissions.STORAGE,
                "插件存储", "读写插件自己的配置和数据"));
        INFO.put(Permissions.NETWORK, new Info(Permissions.NETWORK,
                "网络", "访问网络并收发数据"));
        INFO.put(Permissions.FILES, new Info(Permissions.FILES,
                "文件", "读取、修改或删除本机文件"));
        INFO.put(Permissions.PROCESSES, new Info(Permissions.PROCESSES,
                "运行命令", "启动命令行或其他本机程序"));
        INFO.put(Permissions.DESKTOP, new Info(Permissions.DESKTOP,
                "控制桌面", "截取屏幕、移动鼠标或模拟键盘输入"));
        INFO.put(Permissions.CLIPBOARD, new Info(Permissions.CLIPBOARD,
                "剪贴板", "读取或写入系统剪贴板"));
        INFO.put(Permissions.OPENLINK, new Info(Permissions.OPENLINK,
                "打开链接和文件", "调用系统浏览器、默认程序或文件夹"));
        INFO.put(Permissions.TOAST, new Info(Permissions.TOAST,
                "发送提示", "在启动器内显示提示或通知"));
        INFO.put(Permissions.LAUNCHER, new Info(Permissions.LAUNCHER,
                "启动游戏", "切换实例或启动游戏"));
        INFO.put(Permissions.SYSTEM, new Info(Permissions.SYSTEM,
                "系统", "读取用户名、主机名、路径、环境变量或系统属性"));
    }

    private PluginPermissions() {
    }

    static boolean known(String permission) {
        return permission != null && INFO.containsKey(permission);
    }

    static boolean portable(String permission) {
        return Permissions.portable().contains(permission);
    }

    static List<String> portableList() {
        return Permissions.portable();
    }

    static String label(String permission) {
        Info info = INFO.get(permission);
        return info == null ? (permission == null ? "" : permission) : Lang.t(info.labelKey);
    }

    static String description(String permission) {
        Info info = INFO.get(permission);
        return info == null ? "" : Lang.t(info.descKey);
    }

    static String displayNames(List<String> permissions) {
        if (permissions == null || permissions.isEmpty()) return "—";
        List<String> names = new ArrayList<>(permissions.size());
        for (String permission : permissions) names.add(label(permission));
        return String.join(Lang.mode == 1 ? ", " : "、", names);
    }

    private static String versionOf(Plugins.LoadedPlugin lp) {
        String version = lp.manifest.version;
        return version == null ? "" : version.trim();
    }

    private static boolean active(Plugins.LoadedPlugin lp) {
        return lp != null && (lp.ctx != null || lp.portable != null);
    }

    private static boolean declared(Plugins.LoadedPlugin lp, String permission) {
        return lp != null && lp.manifest != null && lp.manifest.permissions != null
                && lp.manifest.permissions.contains(permission);
    }

    private static String versionKey(String id) {
        return "Plugin." + id + ".permVersion";
    }

    private static String stateKey(String id) {
        return "Plugin." + id + ".permState";
    }

    private static LinkedHashMap<String, Boolean> parseState(String raw) {
        LinkedHashMap<String, Boolean> out = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String token : raw.split(",")) {
            if (token.length() < 3 || token.charAt(1) != ':') continue;
            char flag = token.charAt(0);
            if (flag != 'a' && flag != 'd') continue;
            String permission = token.substring(2);
            if (known(permission)) out.put(permission, flag == 'a');
        }
        return out;
    }

    private static String encodeState(Map<String, Boolean> state) {
        StringBuilder sb = new StringBuilder();
        for (String permission : INFO.keySet()) {
            Boolean value = state.get(permission);
            if (value == null) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(value ? 'a' : 'd').append(':').append(permission);
        }
        return sb.toString();
    }

    private static LinkedHashMap<String, Boolean> stateLocked(Plugins.LoadedPlugin lp) {
        String id = lp.manifest.id;
        String version = versionOf(lp);
        if (!version.equals(Data.get().get(versionKey(id), ""))) return new LinkedHashMap<>();
        return parseState(Data.get().get(stateKey(id), ""));
    }

    private static Boolean decision(Plugins.LoadedPlugin lp, String permission) {
        synchronized (LOCK) {
            return stateLocked(lp).get(permission);
        }
    }

    static boolean isGranted(Plugins.LoadedPlugin lp, String permission) {
        if (!active(lp) || !known(permission) || !declared(lp, permission)) return false;
        return Boolean.TRUE.equals(decision(lp, permission));
    }

    static boolean hasPermission(Plugins.LoadedPlugin lp, String permission) {
        return isGranted(lp, permission);
    }

    static boolean request(Plugins.LoadedPlugin lp, String permission) {
        if (!known(permission)) throw new IllegalArgumentException("unknown permission: " + permission);
        if (!active(lp)) return false;
        if (!declared(lp, permission)) {
            if (WARNED.add(lp.manifest.id + "|" + permission)) {
                Plugins.get().log(lp.manifest.id, Lang.t("未声明权限：") + permission);
            }
            return false;
        }
        Boolean existing = decision(lp, permission);
        if (existing != null) return existing;
        String key = lp.manifest.id + "|" + versionOf(lp) + "|" + permission;
        CompletableFuture<Boolean> future;
        boolean owner = false;
        synchronized (LOCK) {
            existing = stateLocked(lp).get(permission);
            if (existing != null) return existing;
            future = PENDING.get(key);
            if (future == null) {
                future = new CompletableFuture<>();
                PENDING.put(key, future);
                owner = true;
            }
        }
        if (!owner) return await(future);
        Boolean choice = null;
        try {
            choice = ask(lp, permission);
        } catch (Throwable t) {
            Plugins.get().log(lp.manifest.id, "权限请求失败：" + Log.describe(t));
        }
        boolean result = Boolean.TRUE.equals(choice) && active(lp);
        if (choice != null && active(lp)) {
            saveDecision(lp, permission, result);
            Plugins.get().log(lp.manifest.id, (result ? "权限已授权：" : "权限已拒绝：") + permission);
        }
        synchronized (LOCK) {
            PENDING.remove(key, future);
        }
        future.complete(result);
        return result;
    }

    private static Boolean ask(Plugins.LoadedPlugin lp, String permission) {
        String name = lp.manifest.name == null ? lp.manifest.id : lp.manifest.name;
        String id = lp.manifest.id;
        String version = versionOf(lp);
        String label = label(permission);
        String description = description(permission);
        if (Platform.isFxApplicationThread()) {
            return PermissionPrompt.askOnFx(Plugins.get().window(), name, version, id, label, description);
        }
        CompletableFuture<Boolean> answer = new CompletableFuture<>();
        try {
            Platform.runLater(() -> {
                if (!active(lp)) {
                    answer.complete(null);
                    return;
                }
                PermissionPrompt.askAsync(Plugins.get().window(), name, version, id, label, description,
                        answer::complete);
            });
        } catch (IllegalStateException e) {
            return null;
        }
        return await(answer);
    }

    private static Boolean await(CompletableFuture<Boolean> future) {
        boolean interrupted = false;
        try {
            while (true) {
                try {
                    return future.get();
                } catch (InterruptedException e) {
                    interrupted = true;
                } catch (ExecutionException e) {
                    return null;
                }
            }
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    private static void saveDecision(Plugins.LoadedPlugin lp, String permission, boolean allow) {
        synchronized (LOCK) {
            String id = lp.manifest.id;
            String version = versionOf(lp);
            LinkedHashMap<String, Boolean> state = stateLocked(lp);
            state.put(permission, allow);
            Data.get().set(versionKey(id), version);
            Data.get().set(stateKey(id), encodeState(state));
        }
    }

    static void reset(String id) {
        if (id == null || id.isBlank()) return;
        synchronized (LOCK) {
            Data.get().set(versionKey(id), "");
            Data.get().set(stateKey(id), "");
        }
    }

    static Map<String, String> snapshot(Plugins.LoadedPlugin lp) {
        LinkedHashMap<String, String> out = new LinkedHashMap<>();
        if (lp == null) return out;
        for (String permission : lp.info().permissions) {
            if (known(permission)) out.put(permission, UNKNOWN);
        }
        synchronized (LOCK) {
            for (Map.Entry<String, Boolean> entry : stateLocked(lp).entrySet()) {
                if (lp.info().permissions.contains(entry.getKey())) {
                    out.put(entry.getKey(), entry.getValue() ? ALLOWED : DENIED);
                }
            }
        }
        return out;
    }

    static boolean hasDecisions(Plugins.LoadedPlugin lp) {
        if (lp == null) return false;
        synchronized (LOCK) {
            return !stateLocked(lp).isEmpty();
        }
    }

    static String statusLabel(String status) {
        if (ALLOWED.equals(status)) return Lang.t("已授权");
        if (DENIED.equals(status)) return Lang.t("已拒绝");
        return Lang.t("未授权");
    }

    static List<String> summaryLabels(Plugins.LoadedPlugin lp) {
        Map<String, String> snapshot = snapshot(lp);
        if (snapshot.isEmpty()) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, String> entry : snapshot.entrySet()) {
            out.add(label(entry.getKey()) + "（" + statusLabel(entry.getValue()) + "）");
        }
        return out;
    }
}
