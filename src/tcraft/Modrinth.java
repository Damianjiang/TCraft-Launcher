package tcraft;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Modrinth {

    private static final String API = "https://api.modrinth.com/v2";

    private Modrinth() {
    }

    private static final Map<String, Object[]> SEARCH_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<>(32, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Object[]> eldest) {
                    return size() > 24;
                }
            });
    private static final long SEARCH_TTL_MS = 90_000L;

    public static void clearCache() {
        SEARCH_CACHE.clear();
        UPDATE_CACHE.clear();
        VERSIONS_CACHE.clear();
        VERSIONS_TIME.clear();
        apiPreferenceKnown = false;
        preferMirror = true;
    }

    public static List<Object> search(String query, String projectType, int limit,
                                      List<String> versions, List<String> loaders,
                                      String category, int offset, String index) throws IOException {
        return search(query, projectType, limit, versions, loaders,
                category == null || category.isEmpty() ? List.of() : List.of(category), offset, index);
    }

    public static List<Object> search(String query, String projectType, int limit,
                                      List<String> versions, List<String> loaders,
                                      List<String> categories, int offset, String index) throws IOException {
        boolean hasQuery = query != null && !query.isEmpty();
        // Strip quotes before building the JSON.
        StringBuilder facets = new StringBuilder("[[\"project_type:")
                .append(facet(projectType)).append("\"]");
        if (versions != null && !versions.isEmpty()) {
            facets.append(",[");
            for (int i = 0; i < versions.size(); i++) {
                if (i > 0) facets.append(",");
                facets.append("\"versions:").append(facet(versions.get(i))).append("\"");
            }
            facets.append("]");
        }
        if (loaders != null && !loaders.isEmpty()) {
            facets.append(",[");
            for (int i = 0; i < loaders.size(); i++) {
                if (i > 0) facets.append(",");
                facets.append("\"loaders:").append(facet(loaders.get(i))).append("\"");
            }
            facets.append("]");
        }
        if (categories != null && !categories.isEmpty()) {
            StringBuilder group = new StringBuilder();
            for (String category : categories) {
                String c = facet(category);
                if (c.isEmpty()) continue;
                if (group.length() > 0) group.append(",");
                group.append("\"categories:").append(c).append("\"");
            }
            if (group.length() > 0) facets.append(",[").append(group).append("]");
        }
        facets.append("]");
        StringBuilder url = new StringBuilder(API + "/search?limit=").append(limit)
                .append("&offset=").append(Math.max(0, offset))
                .append("&index=").append(index != null && !index.isEmpty() ? index : (hasQuery ? "relevance" : "downloads"))
                .append("&facets=").append(URLEncoder.encode(facets.toString(), StandardCharsets.UTF_8));
        if (hasQuery) url.append("&query=").append(URLEncoder.encode(query, StandardCharsets.UTF_8));
        String cacheKey = url.toString();
        Object[] hit = SEARCH_CACHE.get(cacheKey);
        if (hit != null && System.currentTimeMillis() - (Long) hit[1] < SEARCH_TTL_MS) {
            @SuppressWarnings("unchecked")
            List<Object> cachedList = (List<Object>) hit[0];
            return cachedList;
        }
        String text = get(url.toString());
        List<Object> hits = Json.arr(Json.obj(Json.parse(text)).get("hits"));
        SEARCH_CACHE.put(cacheKey, new Object[]{hits, System.currentTimeMillis()});
        return hits;
    }

    private static final int CACHE_LIMIT = 64;
    private static final int UPDATE_CACHE_LIMIT = 128;
    private static final long UPDATE_TTL_MS = 600_000L;

    private static final Map<String, Object[]> UPDATE_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Object[]> eldest) {
                    return size() > UPDATE_CACHE_LIMIT;
                }
            });

    private static final long VERSIONS_TTL_MS = 600_000L;
    private static final Map<String, List<Object>> VERSIONS_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<Object>> eldest) {
                    return size() > CACHE_LIMIT;
                }
            });
    private static final Map<String, Long> VERSIONS_TIME = Collections.synchronizedMap(new LinkedHashMap<>());
    private static String facet(String v) {
        return v == null ? "" : v.replace("\"", "").trim();
    }

    public static List<Object> projectVersions(String projectId) throws IOException {
        List<Object> cached = VERSIONS_CACHE.get(projectId);
        Long at = VERSIONS_TIME.get(projectId);
        if (cached != null && at != null && System.currentTimeMillis() - at < VERSIONS_TTL_MS) return cached;
        String text = get(API + "/project/" + URLEncoder.encode(projectId, StandardCharsets.UTF_8)
                + "/version?include_changelog=false");
        List<Object> arr = Json.arr(Json.parse(text));
        VERSIONS_CACHE.put(projectId, arr);
        VERSIONS_TIME.put(projectId, System.currentTimeMillis());
        return arr;
    }

    // Fetch only the known game version: full lists for projects like Fabric API hold thousands of entries.
    // Filtering drops the response from megabytes to kilobytes, with no need for a larger buffer.
    public static List<Object> projectVersions(String projectId, List<String> gameVersions) throws IOException {
        List<String> filter = gameVersions == null ? List.of()
                : gameVersions.stream().filter(v -> v != null && !v.isEmpty()).distinct()
                .collect(java.util.stream.Collectors.toList());
        if (filter.isEmpty()) return projectVersions(projectId);
        StringBuilder facets = new StringBuilder("[");
        for (int i = 0; i < filter.size(); i++) {
            if (i > 0) facets.append(",");
            facets.append("\"").append(filter.get(i).replace("\\", "").replace("\"", "")).append("\"");
        }
        facets.append("]");
        String key = projectId + "@" + String.join(",", filter);
        List<Object> cached = VERSIONS_CACHE.get(key);
        Long at = VERSIONS_TIME.get(key);
        if (cached != null && at != null && System.currentTimeMillis() - at < VERSIONS_TTL_MS) return cached;
        String text = get(API + "/project/" + URLEncoder.encode(projectId, StandardCharsets.UTF_8)
                + "/version?include_changelog=false&game_versions="
                + URLEncoder.encode(facets.toString(), StandardCharsets.UTF_8));
        List<Object> arr = Json.arr(Json.parse(text));
        VERSIONS_CACHE.put(key, arr);
        VERSIONS_TIME.put(key, System.currentTimeMillis());
        return arr;
    }

    public static void clearVersionCache(String projectId) {
        if (projectId == null || projectId.isEmpty()) return;
        synchronized (VERSIONS_CACHE) {
            VERSIONS_CACHE.keySet().removeIf(k -> k.equals(projectId) || k.startsWith(projectId + "@"));
        }
        synchronized (VERSIONS_TIME) {
            VERSIONS_TIME.keySet().removeIf(k -> k.equals(projectId) || k.startsWith(projectId + "@"));
        }
    }

    // One stale id fails the whole batch; single lookup covers the misses.
    public static Map<String, Object> projectInfo(String id) throws IOException {
        String key = id == null ? "" : id.trim();
        if (key.isEmpty()) throw new IOException("empty project id");
        return Json.obj(Json.parse(get(API + "/project/" + URLEncoder.encode(key, StandardCharsets.UTF_8))));
    }

    public static List<Object> projectsInfo(List<String> ids) throws IOException {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) json.append(",");
            json.append("\"").append(ids.get(i).replace("\"", "")).append("\"");
        }
        json.append("]");
        String text = get(API + "/projects?ids=" + URLEncoder.encode(json.toString(), StandardCharsets.UTF_8));
        return Json.arr(Json.parse(text));
    }

    // null only means not indexed.
    public static String[] checkUpdateBySha1(String sha1) throws IOException {
        String key = sha1 == null ? "" : sha1.trim().toLowerCase(java.util.Locale.ROOT);
        // An empty hash query is an API error; treat it as not indexed.
        if (key.isEmpty()) return null;
        Object[] cached = UPDATE_CACHE.get(key);
        if (cached != null && System.currentTimeMillis() - (Long) cached[1] < UPDATE_TTL_MS) {
            String[] value = (String[]) cached[0];
            return value.length == 0 ? null : value;
        }
        String body = "{\"hashes\": [\"{h}\"], \"algorithm\": \"sha1\"}".replace("{h}", key);
        String text = post(API + "/version_files", body);
        Map<String, Object> root = Json.obj(Json.parse(text));
        Map<String, Object> hit = Json.obj(root.get(key));
        if (hit.isEmpty()) {
            UPDATE_CACHE.put(key, new Object[]{new String[0], System.currentTimeMillis()});
            return null;
        }
        String projectId = Json.str(hit, "project_id", "");
        String versionNumber = Json.str(hit, "version_number", "");
        String fileName = "", url = "", hash = "";
        for (Object f : Json.arr(hit.get("files"))) {
            Map<String, Object> fm = Json.obj(f);
            if (Json.bool(fm, "primary", false) || url.isEmpty()) {
                fileName = Json.str(fm, "filename", fileName);
                url = Json.str(fm, "url", url);
                hash = Json.str(Json.obj(fm.get("hashes")), "sha1", hash).toLowerCase(java.util.Locale.ROOT);
            }
        }
        String[] result = projectId.isEmpty() || url.isEmpty()
                ? null : new String[]{projectId, versionNumber, fileName, url, hash};
        UPDATE_CACHE.put(key, new Object[]{result == null ? new String[0] : result, System.currentTimeMillis()});
        return result;
    }

    public static String post(String url, String body) throws IOException {
        Map<String, String> headers = Map.of("Accept", "application/json");
        for (String candidate : Mirrors.apiCandidates(url)) {
            try {
                return Http.postOnce(candidate, body, headers, candidate.equals(url) ? 4 : 10);
            } catch (IOException ignored) {
            }
        }
        return Http.post(url, body, headers);
    }

    public static void downloadUrl(Tasks.Task task, String url, Path target, String sha1) throws IOException {
        downloadUrl(task, url, target, sha1, true);
    }

    static void downloadUrl(Tasks.Task task, String url, Path target, String sha1, boolean report) throws IOException {
        // Resource mirrors use the same candidates, sorted by domain speed.
        Fetch.fileCandidates(task, Sources.rank(Mirrors.images(url)), target, sha1,
                0, report ? 0.98 : 0, report);
        if (report && task != null) task.remainingFiles = 1;
    }

    private static volatile boolean apiPreferenceKnown;
    private static volatile boolean preferMirror = true;

    private static String get(String url) throws IOException {
        return get(url, Http.TEXT_MAX_BYTES);
    }

    private static String get(String url, long maxBytes) throws IOException {
        List<String> candidates = Mirrors.apiCandidates(url);
        if (candidates.isEmpty()) return Http.get(url);
        if (Mirrors.mirrorFirst()) {
            // default/mirror modes must not let the official host win first race
            apiPreferenceKnown = true;
            preferMirror = true;
        }
        if (candidates.size() > 1 && !apiPreferenceKnown) {
            java.util.concurrent.CompletableFuture<String> winnerBody = new java.util.concurrent.CompletableFuture<>();
            java.util.concurrent.atomic.AtomicReference<String> winner = new java.util.concurrent.atomic.AtomicReference<>();
            java.util.concurrent.atomic.AtomicReference<IOException> lastError =
                    new java.util.concurrent.atomic.AtomicReference<>();
            java.util.concurrent.atomic.AtomicInteger left =
                    new java.util.concurrent.atomic.AtomicInteger(candidates.size());
            java.util.List<java.util.concurrent.Future<?>> futures = new java.util.ArrayList<>();
            for (String candidate : candidates) {
                futures.add(Http.pool().submit(() -> {
                    try {
                        String body = Http.getOnce(candidate, Map.of(), 6, maxBytes);
                        if (winner.compareAndSet(null, candidate)) winnerBody.complete(body);
                    } catch (IOException e) {
                        lastError.set(e);
                    } finally {
                        if (left.decrementAndGet() == 0 && !winnerBody.isDone()) {
                            winnerBody.completeExceptionally(lastError.get() == null
                                    ? new IOException(Lang.t("请求失败：") + url) : lastError.get());
                        }
                    }
                }));
            }
            try {
                String body = winnerBody.get(7, java.util.concurrent.TimeUnit.SECONDS);
                String hit = winner.get();
                if (hit != null) {
                    preferMirror = !hit.equals(url);
                    apiPreferenceKnown = true;
                }
                for (java.util.concurrent.Future<?> f : futures) f.cancel(false);
                return body;
            } catch (Exception e) {
                for (java.util.concurrent.Future<?> f : futures) f.cancel(false);
                throw new IOException(Lang.t("请求失败：") + url, e);
            }
        }
        List<String> ordered = new java.util.ArrayList<>(candidates);
        if (!preferMirror && ordered.size() > 1) java.util.Collections.reverse(ordered);
        for (String candidate : ordered) {
            try {
                return Http.getOnce(candidate, Map.of(), candidate.equals(url) ? 4 : 10, maxBytes);
            } catch (IOException ignored) {
            }
        }
        return Http.get(url);
    }
}
