package tcraft;

import java.io.InputStream;
import java.util.Properties;

public final class Build {

    public static final String VERSION;
    public static final String EDITION;
    public static final String MICROSOFT_ID;
    public static final String CURSEFORGE_KEY;

    static {
        Properties p = new Properties();
        try (InputStream in = Build.class.getResourceAsStream("/build.properties")) {
            if (in != null) {
                p.load(in);
            } else {
                try (InputStream fallback = Build.class.getResourceAsStream("/tcraft/build.properties")) {
                    if (fallback != null) p.load(fallback);
                }
            }
        } catch (Exception e) {
            // Early in startup; stderr is the only channel available before the log system runs
            System.err.println("[TCL] 构建元数据读取失败，版本与渠道标识将退化为默认值：" + e);
        }
        VERSION = p.getProperty("version", "dev");
        EDITION = p.getProperty("edition", "dev");
        MICROSOFT_ID = p.getProperty("microsoft.auth.id", "").trim();
        CURSEFORGE_KEY = p.getProperty("curseforge.key", "").trim();
    }

    private Build() {
    }
}
