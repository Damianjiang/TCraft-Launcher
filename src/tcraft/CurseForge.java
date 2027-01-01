package tcraft;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class CurseForge {

    private static final String API = "https://api.curseforge.com/v1";
    // keyless requests use public mirror; configured key uses official API
    private static final String PUBLIC_API = Mirrors.PRESET + "/curseforge/v1";
    public static final int CLASS_MOD = 6;
    public static final int CLASS_WORLD = 17;
    public static final int CLASS_RESOURCEPACK = 12;
    public static final int CLASS_SHADER = 6552;
    public static final int CLASS_DATAPACK = 6945;
    public static final int CLASS_MODPACK = 4471;

    private CurseForge() {
    }

    public static String apiKey() {
        String own = Data.get().get("SystemCurseKey", "").trim();
        if (!own.isEmpty()) return own;
        String built = Build.CURSEFORGE_KEY;
        return built == null ? "" : built.trim();
    }

    private static String base() {
        return apiKey().isEmpty() ? PUBLIC_API : API;
    }

    public static class Project {
        public long id;
        public int classId;
        public String name = "";
        public String slug = "";
        public String summary = "";
        public String icon = "";
        public String website = "";
        public long downloads;
        public final List<String> gameVersions = new ArrayList<>();
        public final java.util.Set<Integer> loaderTypes = new java.util.HashSet<>();
        public final java.util.Set<Integer> categoryIds = new java.util.HashSet<>();
        public final java.util.Map<String, java.util.Set<Integer>> versionLoaders = new java.util.HashMap<>();
    }

    private static final int CACHE_LIMIT = 64;

    private static final Map<Long, List<Object>> FILES_CACHE = java.util.Collections.synchronizedMap(
            new java.util.LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Long, List<Object>> eldest) {
                    return size() > CACHE_LIMIT;
                }
            });
    private static final Map<Long, Project> INFO_CACHE = java.util.Collections.synchronizedMap(
            new java.util.LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Long, Project> eldest) {
                    return size() > CACHE_LIMIT;
                }
            });

    private static final Map<String, Object[]> SEARCH_CACHE = java.util.Collections.synchronizedMap(
            new java.util.LinkedHashMap<>(32, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Object[]> eldest) {
                    return size() > 24;
                }
            });

    private static String section(int classId) {
        return switch (classId) {
            case 12 -> "resourcepacks";
            case 17 -> "worlds";
            case 4471 -> "modpacks";
            case 6552 -> "shaders";
            default -> "mods";
        };
    }

    public static void clearCache() {
        FILES_CACHE.clear();
        INFO_CACHE.clear();
        SEARCH_CACHE.clear();
    }

    // Reset one project's file list without touching other caches.
    public static void clearFilesCache(long id) {
        FILES_CACHE.remove(id);
    }

    private static final long SEARCH_TTL_MS = 90_000L;

    public static List<Project> search(String query, int classId, int limit, int categoryId, int offset,
                                       String gameVersion, int modLoaderType) throws IOException {
        String key = apiKey();
        StringBuilder url = new StringBuilder(base()).append("/mods/search?gameId=432&classId=").append(classId)
                .append("&sortField=2&sortOrder=desc&pageSize=").append(limit)
                .append("&offset=").append(Math.max(0, offset));
        if (categoryId > 0) url.append("&categoryId=").append(categoryId);
        if (gameVersion != null && !gameVersion.isEmpty()) {
            url.append("&gameVersion=").append(URLEncoder.encode(gameVersion, StandardCharsets.UTF_8));
        }
        if (modLoaderType > 0) url.append("&modLoaderType=").append(modLoaderType);
        if (query != null && !query.isEmpty()) {
            url.append("&searchFilter=").append(URLEncoder.encode(query, StandardCharsets.UTF_8));
        }
        String cacheKey = url.toString();
        Object[] hit = SEARCH_CACHE.get(cacheKey);
        if (hit != null && System.currentTimeMillis() - (Long) hit[1] < SEARCH_TTL_MS) {
            @SuppressWarnings("unchecked")
            List<Project> cachedList = (List<Project>) hit[0];
            return cachedList;
        }
        Map<String, Object> root = Json.obj(Json.parse(get(url.toString(), key)));
        List<Project> out = new ArrayList<>();
        for (Object o : Json.arr(root.get("data"))) {
            out.add(readProject(Json.obj(o)));
        }
        SEARCH_CACHE.put(cacheKey, new Object[]{out, System.currentTimeMillis()});
        return out;
    }

    private static Project readProject(Map<String, Object> m) {
        Project p = new Project();
        p.id = (long) Json.num(m, "id", 0);
        p.classId = (int) Json.num(m, "classId", 0);
        p.name = Json.str(m, "name", "");
        p.slug = Json.str(m, "slug", "");
        p.summary = Json.str(m, "summary", "");
        p.downloads = (long) Json.num(m, "downloadCount", 0);
        Map<String, Object> logo = m.get("logo") instanceof Map ? Json.obj(m.get("logo")) : null;
        if (logo != null) p.icon = Json.str(logo, "thumbnailUrl", Json.str(logo, "url", ""));
        Map<String, Object> links = m.get("links") instanceof Map ? Json.obj(m.get("links")) : null;
        if (links != null) p.website = Json.str(links, "websiteUrl", "");
        if (p.website.isEmpty() && !p.slug.isEmpty()) {
            p.website = "https://www.curseforge.com/minecraft/" + section(p.classId) + "/" + p.slug;
        }
        for (Object c : Json.arr(m.get("categories"))) {
            int id = (int) Json.num(Json.obj(c), "id", 0);
            if (id > 0) p.categoryIds.add(id);
        }
        for (Object f : Json.arr(m.get("latestFilesIndexes"))) {
            Map<String, Object> fm = Json.obj(f);
            String gv = Json.str(fm, "gameVersion", "");
            int loader = (int) Json.num(fm, "modLoader", 0);
            if (!gv.isEmpty()) {
                if (!p.gameVersions.contains(gv)) p.gameVersions.add(gv);
                p.versionLoaders.computeIfAbsent(gv, k -> new java.util.HashSet<>()).add(loader);
            }
            if (loader > 0) p.loaderTypes.add(loader);
        }
        return p;
    }

    public static boolean matchesFilters(Project p, List<String> versions,
                                         java.util.Set<Integer> loaders, java.util.Set<Integer> categories) {
        boolean hasVersions = versions != null && !versions.isEmpty();
        boolean hasLoaders = loaders != null && !loaders.isEmpty();
        if (hasVersions && !p.gameVersions.isEmpty()) {
            boolean hit = false;
            for (String v : versions) {
                if (!p.gameVersions.contains(v)) continue;
                if (!hasLoaders || p.loaderTypes.isEmpty()) {
                    hit = true;
                    break;
                }
                java.util.Set<Integer> available = p.versionLoaders.get(v);
                if (available == null || available.isEmpty() || available.contains(0)) {
                    hit = true;
                    break;
                }
                for (Integer l : loaders) {
                    if (available.contains(l)) {
                        hit = true;
                        break;
                    }
                }
                if (hit) break;
            }
            if (!hit) return false;
        } else if (hasLoaders && !p.loaderTypes.isEmpty()) {
            boolean hit = false;
            for (Integer l : loaders) {
                if (p.loaderTypes.contains(l)) {
                    hit = true;
                    break;
                }
            }
            if (!hit) return false;
        }
        if (categories != null && !categories.isEmpty() && !p.categoryIds.isEmpty()) {
            boolean hit = false;
            for (Integer c : categories) {
                if (p.categoryIds.contains(c)) {
                    hit = true;
                    break;
                }
            }
            if (!hit) return false;
        }
        return true;
    }

    // API caps pageSize at 50 and index+pageSize at 10000; a huge page is rejected or amplified by mirrors.
    // 1000 items already exceeds real projects; a Json graph plus a ResourceVersion copy cannot fit
    // tens of thousands of objects in the launcher's -Xmx96m heap.
    private static final int FILES_PAGE_SIZE = 50;
    private static final int FILES_MAX_ITEMS = 1000;
    private static final int FILES_MAX_PAGES = FILES_MAX_ITEMS / FILES_PAGE_SIZE;

    public static List<Object> projectFiles(long id) throws IOException {
        List<Object> cached = FILES_CACHE.get(id);
        if (cached != null) return cached;
        String key = apiKey();
        List<Object> all = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        IOException last = null;
        boolean truncated = false;
        for (int page = 0; page < FILES_MAX_PAGES && all.size() < FILES_MAX_ITEMS; page++) {
            int index = page * FILES_PAGE_SIZE;
            Map<String, Object> root;
            try {
                root = Json.obj(Json.parse(get(base() + "/mods/" + id
                        + "/files?index=" + index + "&pageSize=" + FILES_PAGE_SIZE, key)));
            } catch (IOException e) {
                last = e;
                // Keep partial results when a page fails instead of emptying the list.
                break;
            }
            List<Object> data = Json.arr(root.get("data"));
            Map<String, Object> paging = Json.obj(root.get("pagination"));
            int fresh = 0;
            for (Object o : data) {
                java.util.Map<String, Object> m = Json.obj(o);
                long fid = (long) Json.num(m, "id", -1);
                // Dedupe abnormal entries without ids; repeated mirror pages could fill MAX_PAGES.
                String k = fid > 0 ? "id:" + fid
                        : "raw:" + Json.str(m, "fileName", "") + "|" + Json.str(m, "displayName", "") + "|" + o;
                if (!seen.add(k)) continue;
                all.add(o);
                fresh++;
            }
            if (fresh == 0) break; // Mirror keeps returning the same page; stop.
            // Accept the page before checking pagination; mirrors may ignore index and return everything,
            // so a mismatched pagination.index must not discard the data.
            if ((int) Json.num(paging, "index", index) != index) break;
            // Under 50 means last page; over 50 means the source ignored pageSize and returned everything.
            if (data.size() != FILES_PAGE_SIZE) break;
            int total = (int) Json.num(paging, "totalCount", -1);
            if (total >= 0 && all.size() >= total) break;
        }
        if (all.isEmpty() && last != null) throw last;
        truncated |= all.size() >= FILES_MAX_ITEMS;
        if (last != null) {
            Data.get().log("CurseForge 文件列表只拉到部分（" + id + "）：" + Log.describe(last));
        } else if (truncated) {
            Data.get().log("CurseForge 文件列表已达 " + FILES_MAX_ITEMS + " 条上限（" + id + "），余下版本不再拉取");
        }
        FILES_CACHE.put(id, all);
        return all;
    }

    public static Project projectInfo(long id) throws IOException {
        Project cached = INFO_CACHE.get(id);
        if (cached != null) return cached;
        String key = apiKey();
        Map<String, Object> root = Json.obj(Json.parse(get(base() + "/mods/" + id, key)));
        Project p = readProject(Json.obj(root.get("data")));
        INFO_CACHE.put(id, p);
        return p;
    }

    public static List<Object> filesByIds(List<Long> ids) throws IOException {
        return filesByIds(ids, Map.of());
    }

    public static List<Object> filesByIds(List<Long> ids, Map<Long, Long> projectIds) throws IOException {
        String key = apiKey();
        if (!key.isEmpty()) {
            StringBuilder body = new StringBuilder("{\"fileIds\": [");
            for (int i = 0; i < ids.size(); i++) {
                if (i > 0) body.append(",");
                body.append(ids.get(i));
            }
            body.append("]}");
            try {
                Map<String, Object> root = Json.obj(Json.parse(post(API + "/mods/files", body.toString(), key)));
                return Json.arr(root.get("data"));
            } catch (IOException e) {
                if (projectIds.isEmpty()) throw e;
                // official outage must not block install using public mirror
            }
        }
        return filesByProject(ids, projectIds);
    }

    private static List<Object> filesByProject(List<Long> ids, Map<Long, Long> projectIds) throws IOException {
        java.util.Set<Long> wanted = new java.util.HashSet<>(ids);
        Map<Long, java.util.List<Long>> grouped = new java.util.LinkedHashMap<>();
        for (Long fileId : ids) {
            Long projectId = projectIds.get(fileId);
            if (projectId == null || projectId <= 0) continue;
            grouped.computeIfAbsent(projectId, ignored -> new java.util.ArrayList<>()).add(fileId);
        }
        List<Object> out = new ArrayList<>();
        IOException last = null;
        for (Map.Entry<Long, java.util.List<Long>> entry : grouped.entrySet()) {
            try {
                for (Object o : projectFiles(entry.getKey())) {
                    long id = (long) Json.num(Json.obj(o), "id", -1);
                    if (wanted.contains(id)) out.add(o);
                }
            } catch (IOException e) {
                last = e;
            }
        }
        if (out.isEmpty() && last != null) throw last;
        return out;
    }

    private static String post(String url, String body, String key) throws IOException {
        for (String candidate : Mirrors.apiCandidates(url)) {
            try {
                return Http.postOnce(candidate, body, headers(candidate, key), candidate.equals(url) ? 4 : 10);
            } catch (IOException ignored) {
            }
        }
        return Http.post(url, body, Map.of("Accept", "application/json", "x-api-key", key));
    }

    private static String get(String url, String key) throws IOException {
        IOException last = null;
        boolean keyed = key != null && !key.isEmpty();
        // 4s is enough for the official API with a key; cold mirror requests took 20s, so retry twice at 12s each.
        int attempts = 2;
        int mirrorTimeout = 12;
        for (int attempt = 0; attempt < attempts; attempt++) {
            java.util.List<String> candidates = Mirrors.apiCandidates(url);
            if (keyed) {
                // With a key the official API comes first and mirrors are only a fallback.
                candidates.remove(url);
                candidates.add(0, url);
            }
            for (String candidate : candidates) {
                try {
                    return Http.getOnce(candidate, headers(candidate, key),
                            candidate.equals(url) ? 4 : (keyed ? 10 : mirrorTimeout),
                            Http.TEXT_MAX_BYTES);
                } catch (IOException e) {
                    last = e;
                }
            }
            if (attempt + 1 < attempts) {
                try {
                    Thread.sleep(300L * (attempt + 1));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        if (last != null) throw last;
        throw new IOException("资源接口请求失败");
    }

    // Send the API key to official CurseForge domains only; mirrors never see credentials.
    private static Map<String, String> headers(String url, String key) {
        Map<String, String> out = new java.util.LinkedHashMap<>();
        out.put("Accept", "application/json");
        try {
            String host = java.net.URI.create(url).getHost();
            if (host != null && host.equalsIgnoreCase("api.curseforge.com")) out.put("x-api-key", key);
        } catch (Exception ignored) {
        }
        return out;
    }
}
