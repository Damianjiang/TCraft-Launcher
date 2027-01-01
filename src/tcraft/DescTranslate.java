package tcraft;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class DescTranslate {

    private static final String API = "https://mod.mcimirror.top/translate/";
    private static final Object LOCK = new Object();
    private static final Map<String, String> CACHE = new LinkedHashMap<>(128, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > 1200;
        }
    };
    private static final Map<String, List<Consumer<String>>> WAITERS = new ConcurrentHashMap<>();
    private static final Set<String> PENDING = ConcurrentHashMap.newKeySet();
    private static final java.util.concurrent.ExecutorService POOL =
            Threads.idlePool(2, "TCL-Desc-Translate");

    private DescTranslate() {
    }

    public static boolean enabled() {
        return Lang.mode != 1 && Data.get().getBool("ToolTranslateResourceDesc", true);
    }

    public static boolean needs(String text) {
        if (text == null || text.isBlank()) return false;
        boolean latin = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0x4e00 && c <= 0x9fff) return false;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) latin = true;
        }
        return latin;
    }

    // Delivers every result on the JavaFX thread; empty means unavailable.
    public static void translate(String platform, String projectId, Consumer<String> onDone) {
        String id = projectId == null ? "" : projectId.trim();
        if (id.isEmpty()) {
            javafx.application.Platform.runLater(() -> onDone.accept(""));
            return;
        }
        boolean cf = "curseforge".equalsIgnoreCase(platform);
        if (cf && !id.matches("\\d{1,18}")) {
            javafx.application.Platform.runLater(() -> onDone.accept(""));
            return;
        }
        String key = (cf ? "curseforge:" : "modrinth:") + id;
        boolean start;
        synchronized (LOCK) {
            String cached = CACHE.get(key);
            if (cached != null) {
                String value = cached;
                javafx.application.Platform.runLater(() -> onDone.accept(value));
                return;
            }
            WAITERS.computeIfAbsent(key, k -> new ArrayList<>()).add(onDone);
            start = PENDING.add(key);
        }
        if (!start) return;
        POOL.execute(() -> {
            String result = "";
            try {
                String url = API + (cf ? "curseforge/" : "modrinth/")
                        + URLEncoder.encode(id, StandardCharsets.UTF_8);
                String body = Http.getOnce(url, Map.of("Accept", "application/json"), 8, 256L * 1024);
                String tr = Json.str(Json.obj(Json.parse(body)), "translated", "").trim();
                if (!tr.isEmpty()) result = tr;
            } catch (Exception e) {
                Data.get().log("翻译资源简介失败：" + Log.describe(e));
            } finally {
                List<Consumer<String>> waiters;
                synchronized (LOCK) {
                    CACHE.put(key, result);
                    waiters = WAITERS.remove(key);
                    PENDING.remove(key);
                }
                String value = result;
                javafx.application.Platform.runLater(() -> {
                    if (waiters == null) return;
                    for (Consumer<String> waiter : waiters) waiter.accept(value);
                });
            }
        });
    }
}
