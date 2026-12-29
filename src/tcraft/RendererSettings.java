package tcraft;

// Renderer defaults and per-instance overrides; pure decisions with no IO or JavaFX.
// Renderer agents apply on Windows only (Win10+ for d3d12/zink, software on older Windows).
public final class RendererSettings {

    public static final int DEFAULT = 0;
    public static final int LLVMPIPE = 1;
    public static final int D3D12 = 2;
    public static final int ZINK = 3;
    // Instance value: inherit the global setting.
    public static final int FOLLOW = -1;

    public static final int PLATFORM_UNSUPPORTED = 0;
    public static final int PLATFORM_MODERN = 1;
    public static final int PLATFORM_LEGACY = 2;

    // Chinese source text; Ui.combo translates it through Lang.t.
    public static final String[] ITEMS = {
            "默认（游戏自带渲染器）", "软件渲染（llvmpipe）", "DirectX 12（d3d12）", "Vulkan（zink）"};

    private static final String[] DRIVERS = {"", "llvmpipe", "d3d12", "zink"};
    private static final String[] DESCRIPTIONS = {
            "默认渲染器，兼容性最好。",
            "CPU 软渲染，无需显卡驱动。",
            "借 DirectX 12 运行，仅供调试。",
            "借 Vulkan 运行，需 Vulkan 驱动。"};

    private RendererSettings() {
    }

    // Out-of-range config falls back to default so no empty -javaagent argument is written.
    public static int valid(int v) {
        return v >= 0 && v < ITEMS.length ? v : DEFAULT;
    }

    // Only FOLLOW and 0..3 are valid instance values.
    public static int validInstance(int v) {
        return v == FOLLOW || (v >= 0 && v < ITEMS.length) ? v : FOLLOW;
    }

    // Instance override wins, otherwise inherit global. Matches GameLauncher's read order.
    public static int effective(int global, int instance) {
        return instance == FOLLOW ? valid(global) : valid(instance);
    }

    public static String driver(int v) {
        return DRIVERS[valid(v)];
    }

    public static String item(int v) {
        return Lang.t(ITEMS[valid(v)]);
    }

    public static String description(int v) {
        return Lang.t(DESCRIPTIONS[valid(v)]);
    }

    public static String[] globalItems() {
        return ITEMS.clone();
    }

    // First instance item follows global and shows the current global choice.
    public static String[] instanceItems(int global) {
        String[] out = new String[ITEMS.length + 1];
        // Dynamic text is already localized; Ui.combo's Lang.t will not match it again.
        out[0] = Lang.tf("跟随全局渲染器（%s）", item(global));
        System.arraycopy(ITEMS, 0, out, 1, ITEMS.length);
        return out;
    }

    // Instance combo index -> stored value; out of range becomes FOLLOW.
    public static int instanceValue(int index) {
        int v = index - 1;
        return validInstance(v);
    }

    // Stored value -> instance combo index.
    public static int instanceIndex(int v) {
        int n = validInstance(v);
        return n == FOLLOW ? 0 : n + 1;
    }

    // Windows os.version is 10.0 / 6.3 / 6.2 / 6.1; parse failure returns {-1,-1}.
    private static int[] windowsVersion() {
        String raw = System.getProperty("os.version", "");
        int dot = raw.indexOf('.');
        String major = dot < 0 ? raw : raw.substring(0, dot);
        String minor = dot < 0 ? "0" : raw.substring(dot + 1);
        int end = 0;
        while (end < minor.length() && Character.isDigit(minor.charAt(end))) end++;
        if (end > 0) minor = minor.substring(0, end);
        else minor = "0";
        try {
            return new int[]{Integer.parseInt(major.trim()), Integer.parseInt(minor.trim())};
        } catch (NumberFormatException e) {
            return new int[]{-1, -1};
        }
    }

    public static int platformState() {
        if (!Shell.windows()) return PLATFORM_UNSUPPORTED;
        int[] v = windowsVersion();
        if (v[0] >= 10) return PLATFORM_MODERN;
        // 6.1 = Windows 7, 6.2 = Windows 8, 6.3 = Windows 8.1
        if (v[0] == 6 && v[1] >= 1) return PLATFORM_LEGACY;
        return PLATFORM_UNSUPPORTED;
    }

    public static boolean platformAvailable() {
        return platformState() != PLATFORM_UNSUPPORTED;
    }

    public static boolean legacyWindows() {
        return platformState() == PLATFORM_LEGACY;
    }

    // Default is always supported because it never loads an agent.
    public static boolean supported(int v) {
        int r = valid(v);
        if (r == DEFAULT) return true;
        int state = platformState();
        if (state == PLATFORM_MODERN) return true;
        if (state == PLATFORM_LEGACY) return r == LLVMPIPE;
        return false;
    }

    // Whether the launch command really needs -javaagent.
    public static boolean applies(int v) {
        return valid(v) != DEFAULT && supported(v);
    }

    public static String platformHint() {
        int state = platformState();
        if (state == PLATFORM_UNSUPPORTED) {
            return Lang.t("仅 Windows 可用，其它系统使用默认渲染器。");
        }
        if (state == PLATFORM_LEGACY) {
            return Lang.t("Win7/8/8.1 仅支持软件渲染。");
        }
        return "";
    }

    public static String effectiveLabel(int global, int instance) {
        int r = effective(global, instance);
        String suffix = r != DEFAULT && !supported(r)
                ? Lang.t("（当前系统不支持，将使用默认渲染器）") : "";
        return Lang.tf("当前实例生效：%s", item(r)) + suffix;
    }
}
