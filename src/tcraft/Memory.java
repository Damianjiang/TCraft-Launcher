package tcraft;

public final class Memory {

    private Memory() {
    }

    // Called after bulk imports; only collect when most of the max heap is in use.
    public static void trim() {
        Runtime runtime = Runtime.getRuntime();
        long max = runtime.maxMemory();
        if (max <= 0) return;
        long used = runtime.totalMemory() - runtime.freeMemory();
        if (used < max / 10 * 7) return;
        System.gc();
    }

    private static final java.util.concurrent.atomic.AtomicBoolean IDLE_TRIM =
            new java.util.concurrent.atomic.AtomicBoolean();
    private static final long IDLE_TRIM_INTERVAL_MS = 30_000;
    private static volatile long lastIdleTrim;

    public static void trimIdle() {
        trimIdle(false);
    }

    // Pure Java idle collection on a daemon thread; Serial GC with MaxHeapFreeRatio=10 returns pages to the OS.
    public static void trimIdle(boolean force) {
        long now = System.currentTimeMillis();
        long minGap = force ? 10_000 : IDLE_TRIM_INTERVAL_MS;
        if (now - lastIdleTrim < minGap) return;
        if (!IDLE_TRIM.compareAndSet(false, true)) return;
        lastIdleTrim = now;
        Thread t = new Thread(() -> {
            try {
                System.gc();
            } finally {
                IDLE_TRIM.set(false);
            }
        }, "TCL-Idle-Trim");
        t.setDaemon(true);
        t.start();
    }

    public record Result(int beforeLoad, int afterLoad, long freedMb, boolean standbyCleared,
                         boolean executed) {
        public String describe() {
            if (!executed) return Lang.t("清理未完成（授权取消或执行失败）");
            if (afterLoad <= 0) return Lang.t("内存清理完成");
            if (freedMb > 0) return Lang.tf("内存占用 %d%% → %d%%，释放约 %d MB", beforeLoad, afterLoad, freedMb);
            return Lang.tf("内存占用 %d%% → %d%%", beforeLoad, afterLoad);
        }
    }

    // Manual "clean memory" button: same pure Java behavior on Windows, macOS and Linux, no shell or UAC.
    public static Result deepClean() {
        try {
            java.lang.management.MemoryMXBean bean = java.lang.management.ManagementFactory.getMemoryMXBean();
            long max = bean.getHeapMemoryUsage().getMax();
            if (max <= 0) max = Runtime.getRuntime().maxMemory();
            long before = bean.getHeapMemoryUsage().getUsed();
            System.gc();
            Thread.sleep(120);
            long after = bean.getHeapMemoryUsage().getUsed();
            int beforePct = (int) Math.min(100, Math.round(before * 100.0 / max));
            int afterPct = (int) Math.min(100, Math.round(after * 100.0 / max));
            long freedMb = Math.max(0, (before - after) / (1024L * 1024L));
            Result result = new Result(beforePct, afterPct, freedMb, false, true);
            Data.get().log("内存清理完成：" + result.describe());
            return result;
        } catch (Throwable t) {
            Data.get().log("内存清理失败：" + Log.describe(t));
            return new Result(0, 0, 0, false, false);
        }
    }
}
