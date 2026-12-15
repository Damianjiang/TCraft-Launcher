package tcraft;

import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

final class Segments {

    private Segments() {
    }

    private static final long MIN_SIZE = 6L * 1024 * 1024;
    private static final long MID_SIZE = 16L * 1024 * 1024;
    private static final long LARGE_SIZE = 64L * 1024 * 1024;
    private static final long NEGATIVE_TTL_MS = 10L * 60 * 1000;

    private static final java.util.concurrent.ConcurrentHashMap<String, Long> UNSUPPORTED =
            new java.util.concurrent.ConcurrentHashMap<>();

    // Returns the declared total length, or -1 when the server cannot serve ranges.
    static long probeTotal(String url) {
        if (isUnsupported(url)) return -1;
        try (Http.Body probe = Http.openOnce(url, Duration.ofSeconds(15), 0, 0)) {
            if (probe.status == 206 && probe.total > 0) return probe.total;
            if (probe.acceptRanges && probe.total > 0) return probe.total;
            UNSUPPORTED.put(hostOf(url), System.currentTimeMillis());
            return -1;
        } catch (Exception e) {
            return -1;
        }
    }

    private static void markUnsupported(String url) {
        UNSUPPORTED.put(hostOf(url), System.currentTimeMillis());
    }

    // Hosts that refuse ranges stay unsegmented for a while, so retries stop paying the probe.
    static boolean isUnsupported(String url) {
        String host = hostOf(url);
        Long at = UNSUPPORTED.get(host);
        if (at == null) return false;
        if (System.currentTimeMillis() - at >= NEGATIVE_TTL_MS) {
            UNSUPPORTED.remove(host, at);
            return false;
        }
        return true;
    }

    private static String hostOf(String url) {
        try {
            return java.net.URI.create(url).getHost();
        } catch (Exception e) {
            return url;
        }
    }

    static int threadCount(long total) {
        int base = total >= LARGE_SIZE ? 8 : total >= MID_SIZE ? 6 : 4;
        return Math.max(1, Math.min(base, Downloader.downloadThreads(64)));
    }

    static boolean useSegments(long total) {
        return total >= MIN_SIZE && threadCount(total) > 1;
    }

    // Writes every range into the same .part at fixed offsets; the caller owns hash check and move.
    static void download(Tasks.Task task, String url, Path part, MessageDigest digest,
                         long total, double from, double to, boolean report,
                         java.util.function.DoubleConsumer legacyProgress) throws IOException {
        int n = threadCount(total);
        if (n <= 1) throw new IOException(Lang.t("分段下载不受支持"));
        Files.deleteIfExists(part);
        try (RandomAccessFile pre = new RandomAccessFile(part.toFile(), "rw")) {
            pre.setLength(total);
        }
        // A leftover .part hashed by the caller is discarded here, so start the digest over
        if (digest != null) digest.reset();
        long segmentSize = (total + n - 1) / n;
        AtomicLong written = new AtomicLong();
        if (report && task != null) task.threads = n;

        ExecutorService pool = Executors.newFixedThreadPool(n, r -> {
            Thread t = new Thread(r, "TCL-Segment");
            t.setDaemon(true);
            return t;
        });
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            long start = i * segmentSize;
            long end = Math.min((i + 1) * segmentSize - 1, total - 1);
            futures.add(pool.submit(() -> {
                segment(task, url, part, start, end, written);
                return null;
            }));
        }

        Thread reporter = Threads.start("TCL-Segment-Report", () -> {
            while (!allDone(futures)) {
                Threads.sleep(200);
                report(task, written.get(), total, from, to, report, legacyProgress);
            }
        });
        try {
            for (Future<?> future : futures) {
                future.get();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(Lang.t("下载被中断"), e);
        } catch (java.util.concurrent.ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof IOException ioe) throw ioe;
            throw new IOException(Lang.t("分段下载失败"), cause);
        } finally {
            pool.shutdownNow();
            reporter.interrupt();
        }
        // Ranges land out of order, so the digest is fed after the whole file is on disk
        if (digest != null) hash(part, digest);
        report(task, written.get(), total, from, to, report, legacyProgress);
    }

    private static boolean allDone(List<Future<?>> futures) {
        for (Future<?> f : futures) if (!f.isDone()) return false;
        return true;
    }

    private static void segment(Tasks.Task task, String url, Path part,
                                long start, long end, AtomicLong written) throws IOException {
        long expected = end - start + 1;
        try (Http.Body body = Http.openOnce(url, Duration.ofSeconds(60), start, end);
             RandomAccessFile raf = new RandomAccessFile(part.toFile(), "rw")) {
            if (body.status != 206) {
                markUnsupported(url);
                throw new IOException(Lang.t("节点未按范围返回内容"));
            }
            byte[] buffer = new byte[65536];
            long segWritten = 0;
            int n;
            while ((n = body.in.read(buffer)) >= 0) {
                if (task != null && task.canceled) throw new IOException(Lang.t("已取消"));
                if (segWritten + n > expected) {
                    // An ignored Range header would run over the next segment
                    markUnsupported(url);
                    throw new IOException(Lang.t("分段响应超过预期长度"));
                }
                raf.seek(start + segWritten);
                raf.write(buffer, 0, n);
                segWritten += n;
                written.addAndGet(n);
                NetSpeed.add(n);
                long limit = Downloader.speedLimitBytes();
                if (limit > 0) Downloader.throttle(n, limit);
            }
            if (segWritten != expected) {
                throw new IOException(Lang.t("分段下载不完整：") + segWritten + " / " + expected);
            }
        }
    }

    // Parallel writes need a sequential pass to keep the digest in file order.
    private static void hash(Path part, MessageDigest digest) throws IOException {
        try (InputStream in = Files.newInputStream(part)) {
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) >= 0) digest.update(buffer, 0, n);
        }
    }

    private static void report(Tasks.Task task, long bytes, long total,
                               double from, double to, boolean report,
                               java.util.function.DoubleConsumer legacyProgress) {
        if (legacyProgress != null && total > 0) {
            legacyProgress.accept(Math.min(1.0, bytes / (double) total));
        }
        if (!report || task == null) return;
        task.speed = Downloader.speed(NetSpeed.current());
        if (to > from && total > 0) {
            task.progress = from + (to - from) * Math.min(1.0, bytes / (double) total);
        }
    }
}
