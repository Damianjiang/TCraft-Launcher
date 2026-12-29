package tcraft;

// Runtime rendering capability check. Under software rendering, shadows, blurs and
// full-page transitions multiply repaints, so those decorations are skipped.
final class Performance {

    private static volatile boolean checked;
    private static volatile boolean lowEnd;

    private Performance() {
    }

    static boolean lowEnd() {
        if (checked) return lowEnd;
        synchronized (Performance.class) {
            if (checked) return lowEnd;
            lowEnd = detect();
            checked = true;
            return lowEnd;
        }
    }

    private static boolean detect() {
        if (Boolean.getBoolean("tcl.lowMemory")) return true;
        String order = System.getProperty("prism.order", "").toLowerCase(java.util.Locale.ROOT);
        if (order.contains("sw")) return true;
        try {
            Class<?> type = Class.forName("com.sun.prism.GraphicsPipeline");
            Object pipeline = type.getMethod("getPipeline").invoke(null);
            if (pipeline != null) {
                String name = pipeline.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT);
                return name.startsWith("sw");
            }
        } catch (Throwable ignored) {
            // Fall back to config off Windows or on trimmed runtimes.
        }
        return false;
    }

    // Measured jank or a low-end machine. Only transitions and scroll-time
    // shadows follow this flag; static styling still uses lowEnd().
    static boolean struggling() {
        return lowEnd() || Jank.degraded();
    }
}
