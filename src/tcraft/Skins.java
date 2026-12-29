package tcraft;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public final class Skins {

    private Skins() {
    }

    private static String safeName(String accountName) {
        String safe = accountName == null ? "" : accountName.trim();
        for (char c : "\\/:*?\"<>|".toCharArray()) safe = safe.replace(String.valueOf(c), "_");
        // Windows forbids trailing dots/spaces and device names such as CON, NUL, COM1 and LPT1.
        while (safe.endsWith(".") || safe.endsWith(" ")) safe = safe.substring(0, safe.length() - 1);
        if (safe.length() > 80) safe = safe.substring(0, 80);
        String upper = safe.toUpperCase(java.util.Locale.ROOT);
        int dot = upper.indexOf('.');
        if (dot >= 0) upper = upper.substring(0, dot);
        if (upper.matches("CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]")) safe = "_" + safe;
        return safe.isEmpty() ? "skin" : safe;
    }

    static final long MAX_PNG_BYTES = 8L * 1024 * 1024;

    public static final class Decoded {
        public final byte[] png;
        public final javafx.scene.image.Image image;
        public final int width;
        public final int height;
        public final boolean slim;

        Decoded(byte[] png, javafx.scene.image.Image image, int width, int height, boolean slim) {
            this.png = png;
            this.image = image;
            this.width = width;
            this.height = height;
            this.slim = slim;
        }
    }

    // Validate and decode once so callers never decode the same PNG repeatedly.
    public static Decoded decode(byte[] png, boolean mojangOnly) throws IOException {
        if (png == null || png.length == 0 || png.length > MAX_PNG_BYTES) {
            throw new IOException(png != null && png.length > MAX_PNG_BYTES
                    ? Lang.t("皮肤文件过大") : Lang.t("皮肤文件不是有效的 PNG 图片"));
        }
        int[] size = pngSize(png);
        if (size == null) throw new IOException(Lang.t("皮肤文件不是有效的 PNG 图片"));
        int w = size[0], h = size[1];
        boolean sizeOk = mojangOnly
                ? w == 64 && (h == 32 || h == 64)
                : w >= 64 && w % 64 == 0 && (h == w || h == w / 2) && (long) w * h <= 2048L * 2048L;
        if (!sizeOk) {
            throw new IOException(mojangOnly
                    ? Lang.tf("微软正版皮肤仅支持 64×32 或 64×64 的 PNG（当前为 %d×%d）", w, h)
                    : Lang.tf("皮肤图片尺寸无效（%d×%d，应为 64×32、64×64 或它们的整数倍）", w, h));
        }
        try {
            javafx.scene.image.Image img = new javafx.scene.image.Image(new java.io.ByteArrayInputStream(png));
            if (img.isError() || img.getPixelReader() == null
                    || (int) Math.round(img.getWidth()) != w || (int) Math.round(img.getHeight()) != h) {
                throw new IOException(Lang.t("皮肤文件不是有效的 PNG 图片"));
            }
            return new Decoded(png, img, w, h, h != w / 2 && isSlimTexture(img.getPixelReader(), w, h));
        } catch (IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IOException(Lang.t("皮肤文件不是有效的 PNG 图片"));
        }
    }

    // Classic-only arm columns scale with texture width; opaque pixels there mean classic arms.
    private static boolean isSlimTexture(javafx.scene.image.PixelReader pr, int w, int h) {
        double s = w / 64.0;
        int[][] rects = {{54, 20, 2, 12}, {50, 16, 2, 4}, {46, 52, 2, 12}, {42, 48, 2, 4}};
        for (int[] r : rects) {
            int x0 = (int) Math.round(r[0] * s), x1 = (int) Math.round((r[0] + r[2]) * s);
            int y0 = (int) Math.round(r[1] * s), y1 = (int) Math.round((r[1] + r[3]) * s);
            for (int y = y0; y < y1 && y < h; y++) {
                for (int x = x0; x < x1 && x < w; x++) {
                    if ((pr.getArgb(x, y) >>> 24) >= 8) return false;
                }
            }
        }
        return true;
    }

    public static int[] validatePng(byte[] png, boolean mojangOnly) throws IOException {
        Decoded d = decode(png, mojangOnly);
        return new int[]{d.width, d.height};
    }

    public static boolean detectSlim(byte[] png) {
        try {
            return decode(png, false).slim;
        } catch (Exception e) {
            return false;
        }
    }

    public static String save(String accountName, byte[] png) throws IOException {
        validatePng(png, false);
        return writeValidated(accountName, png);
    }

    // Persist bytes already checked by decode().
    static String writeValidated(String accountName, byte[] png) throws IOException {
        String safe = safeName(accountName);
        Path dir = Theme.skinDir();
        Files.createDirectories(dir);
        Path target = dir.resolve(safe + ".png");
        Path temp = Files.createTempFile(dir, "skin-", ".tmp");
        try {
            Files.write(temp, png);
            Io.moveAtomic(temp, target);
        } finally {
            try {
                Files.deleteIfExists(temp);
            } catch (Exception ignored) {
            }
        }
        String ref = "Skins/" + safe + ".png";
        Theme.evictImage(ref);
        return ref;
    }

    public static String download(String accountName, String url) throws IOException {
        // Hash the texture URL so equal role names on different skin sites
        // cannot share one cached file
        return save(accountName + "-" + textureHash(url), Http.getBytes(url));
    }

    private static String textureHash(String url) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((url == null ? "" : url).getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder(12);
            for (int i = 0; i < 6; i++) out.append(String.format(java.util.Locale.ROOT, "%02x", digest[i]));
            return out.toString();
        } catch (Exception e) {
            return Integer.toHexString(url == null ? 0 : url.hashCode());
        }
    }

    // authlib profiles may omit textures; fall back to public CustomSkinAPI
    public static String fetchThirdParty(Yggdrasil.Server server, Yggdrasil.Profile profile,
                                         String accountName) throws IOException {
        IOException first = null;
        if (server != null && profile != null) {
            try {
                String url = Yggdrasil.skinUrlOf(server, profile);
                if (url != null && !url.isBlank()) return download(accountName, url);
            } catch (Exception e) {
                first = e instanceof IOException io ? io : new IOException(e.getMessage(), e);
            }
        }
        if (profile != null && !profile.name.isBlank()) {
            try {
                String url = cslSkinUrl(server, profile.name);
                if (url != null && !url.isBlank()) return download(accountName, url);
            } catch (Exception e) {
                if (first == null) {
                    first = e instanceof IOException io ? io : new IOException(e.getMessage(), e);
                }
            }
        }
        throw first != null ? first : new IOException(Lang.t("服务器没有返回该账户的皮肤"));
    }

    private static String cslSkinUrl(Yggdrasil.Server server, String roleName) throws IOException {
        String site = siteRoot(server);
        if (site.isEmpty()) return null;
        String csl = site.toLowerCase(java.util.Locale.ROOT).endsWith("/csl") ? site : site + "/csl";
        String role = URLEncoder.encode(roleName, StandardCharsets.UTF_8).replace("+", "%20");
        String body = Http.get(csl + "/" + role + ".json");
        if (body == null || body.isBlank()) return null;
        Map<String, Object> json = Json.obj(Json.parse(body));
        if (Json.str(json, "username", "").isEmpty()) return null;

        Map<String, Object> textures = Json.obj(json, "textures");
        if (textures.isEmpty()) textures = Json.obj(json, "skins");
        String url = firstTextureUrl(textures);
        if (!url.isEmpty()) return absoluteTexture(site, url);

        String hash = firstTextureHash(textures);
        if (hash.isEmpty()) {
            Object raw = json.get("skin");
            if (raw instanceof String s) {
                if (s.startsWith("http://") || s.startsWith("https://") || s.startsWith("//")
                        || s.startsWith("/")) {
                    return absoluteTexture(site, s);
                }
                hash = s;
            } else if (raw != null) {
                String skinUrl = Json.str(Json.obj(raw), "url", "");
                if (!skinUrl.isBlank()) return absoluteTexture(site, skinUrl);
                hash = Json.str(Json.obj(raw), "hash", "");
            }
        }
        if (hash.isEmpty()) return null;
        return csl + "/textures/" + hash;
    }

    private static String absoluteTexture(String site, String value) {
        String url = value == null ? "" : value.trim();
        if (url.startsWith("//")) return "https:" + url;
        if (url.startsWith("/")) return site + url;
        return url;
    }

    private static String firstTextureUrl(Map<String, Object> textures) {
        for (Map.Entry<String, Object> entry : textures.entrySet()) {
            if (entry.getKey() != null
                    && entry.getKey().toLowerCase(java.util.Locale.ROOT).contains("cape")) continue;
            Object raw = entry.getValue();
            if (raw instanceof String s) {
                if (s.startsWith("http://") || s.startsWith("https://") || s.startsWith("/")) {
                    return s;
                }
                continue;
            }
            if (raw != null) {
                String url = Json.str(Json.obj(raw), "url", "");
                if (!url.isBlank()) return url;
            }
        }
        return "";
    }

    private static String firstTextureHash(Map<String, Object> textures) {
        for (Map.Entry<String, Object> entry : textures.entrySet()) {
            if (entry.getKey() != null
                    && entry.getKey().toLowerCase(java.util.Locale.ROOT).contains("cape")) continue;
            Object raw = entry.getValue();
            if (raw instanceof String s && !s.isBlank() && !s.startsWith("http")
                    && !s.startsWith("/")) {
                return s;
            }
            if (raw != null) {
                String hash = Json.str(Json.obj(raw), "hash", "");
                if (!hash.isBlank()) return hash;
            }
        }
        return "";
    }

    private static String siteRoot(Yggdrasil.Server server) {
        String root = server == null || server.apiRoot == null ? "" : server.apiRoot.trim();
        while (root.endsWith("/")) root = root.substring(0, root.length() - 1);
        int cut = root.toLowerCase(java.util.Locale.ROOT).lastIndexOf("/api/yggdrasil");
        if (cut > 0) root = root.substring(0, cut);
        return root;
    }

    // Read only the signature and IHDR.
    private static int[] pngSize(byte[] data) {
        if (data == null || data.length < 24) return null;
        if ((data[0] & 0xFF) != 0x89 || data[1] != 'P' || data[2] != 'N' || data[3] != 'G') return null;
        if (data[12] != 'I' || data[13] != 'H' || data[14] != 'D' || data[15] != 'R') return null;
        int w = readInt(data, 16);
        int h = readInt(data, 20);
        return w <= 0 || h <= 0 ? null : new int[]{w, h};
    }

    private static int readInt(byte[] d, int offset) {
        return ((d[offset] & 0xFF) << 24) | ((d[offset + 1] & 0xFF) << 16)
                | ((d[offset + 2] & 0xFF) << 8) | (d[offset + 3] & 0xFF);
    }
}
