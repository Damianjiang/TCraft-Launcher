package tcraft;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.function.DoubleConsumer;

// Renderer agent download and offline checks for Windows software, D3D12 and Zink backends.
// Installed jars are checked by size and ZIP header; downloads are SHA1-checked before atomic move.
public final class Mesa {

    private static final String MIRROR = "https://mirrors.cloud.tencent.com/nexus/repository/maven-public/";
    private static final String CENTRAL = "https://repo1.maven.org/maven2/";

    private static final String MESA_PATH = "org/glavo/mesa-loader-windows/26.2.6/mesa-loader-windows-26.2.6-x64.jar";
    private static final String MESA_FILE = "mesa-loader-windows-26.2.6-x64.jar";
    private static final String MESA_SHA1 = "f3400d97cb312a9bf1b7c8430a8d0c2849383245";
    private static final long MESA_SIZE = 51984314L;

    private static final String LLVMPIPE_PATH = "org/glavo/llvmpipe-loader/1.0/llvmpipe-loader-1.0.jar";
    private static final String LLVMPIPE_FILE = "llvmpipe-loader-1.0.jar";
    private static final String LLVMPIPE_SHA1 = "ff255415e5c4b2a18970da0a8e552b557ca013ae";
    private static final long LLVMPIPE_SIZE = 12964773L;

    private record Component(String path, String file, String sha1, long size) {
    }

    private Mesa() {
    }

    // Picks the component required by the current OS version.
    private static Component component() {
        return RendererSettings.legacyWindows()
                ? new Component(LLVMPIPE_PATH, LLVMPIPE_FILE, LLVMPIPE_SHA1, LLVMPIPE_SIZE)
                : new Component(MESA_PATH, MESA_FILE, MESA_SHA1, MESA_SIZE);
    }

    // Pure path join, no IO.
    public static Path path() {
        return Resources.home().resolve("dependencies").resolve("mesa").resolve(component().file());
    }

    // Offline readiness check for the launch path and settings page.
    // Size + 4-byte ZIP magic catches a same-size corrupt or replaced file without reading the whole jar.
    public static boolean ready(int renderer) {
        if (RendererSettings.valid(renderer) == RendererSettings.DEFAULT) return false;
        return validJar(path(), component().size());
    }

    private static boolean validJar(Path jar, long size) {
        if (!Files.isRegularFile(jar)) return false;
        try {
            if (Files.size(jar) != size) return false;
            try (InputStream in = Files.newInputStream(jar)) {
                byte[] magic = new byte[4];
                if (in.read(magic) != 4) return false;
                // Local header PK\x03\x04; empty archive PK\x05\x06; spanned PK\x07\x08.
                return magic[0] == 'P' && magic[1] == 'K'
                        && ((magic[2] == 3 && magic[3] == 4)
                            || (magic[2] == 5 && magic[3] == 6)
                            || (magic[2] == 7 && magic[3] == 8));
            }
        } catch (Exception ignored) {
            return false;
        }
    }

    public static synchronized Path ensure(int renderer) throws Exception {
        return ensure(renderer, null);
    }

    // Progress may be null; the launch flow wires it to the progress bar.
    public static synchronized Path ensure(int renderer, DoubleConsumer progress) throws Exception {
        // Only prepare a component for renderers that will actually attach the agent.
        if (!RendererSettings.applies(renderer)) {
            throw new IOException(Lang.t("渲染器组件下载校验失败，请重试"));
        }
        Component c = component();
        Path jar = path();
        if (validJar(jar, c.size())) return jar;
        Files.deleteIfExists(jar);
        Path dir = jar.getParent();
        Files.createDirectories(dir);
        Path tmp = dir.resolve(c.file() + ".tmp");
        Files.deleteIfExists(tmp);
        try {
            Downloader.downloadFileTo(progress, MIRROR + c.path(), tmp, "mesa-loader");
        } catch (Exception mirrorError) {
            Files.deleteIfExists(tmp);
            Files.deleteIfExists(tmp.resolveSibling(tmp.getFileName() + ".part"));
            Downloader.downloadFileTo(progress, CENTRAL + c.path(), tmp, "mesa-loader");
        }
        if (!c.sha1().equalsIgnoreCase(sha1(tmp))) {
            Files.deleteIfExists(tmp);
            throw new IOException(Lang.t("渲染器组件下载校验失败，请重试"));
        }
        Files.move(tmp, jar, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return jar;
    }

    private static String sha1(Path file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-1");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        return HexFormat.of().formatHex(md.digest());
    }
}
