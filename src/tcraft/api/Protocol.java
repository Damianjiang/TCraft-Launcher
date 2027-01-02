package tcraft.api;

import java.util.List;

// Cross-platform plugin contract shared by desktop and Android launchers.
public final class Protocol {

    public static final String NAME = "TCraft Plugin Standard";
    public static final String NAME_ZH = "TCraft 插件通用标准";
    public static final String SHORT_NAME = "TPS";
    public static final String VERSION = "tps-2027.1";
    public static final String PLATFORM_DESKTOP = "desktop";
    public static final String PLATFORM_ANDROID = "android";
    public static final List<String> SUPPORTED = List.of(VERSION);

    private Protocol() {
    }

    public static boolean isSupported(String standard) {
        return standard != null && SUPPORTED.contains(standard.trim());
    }
}
