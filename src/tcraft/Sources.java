package tcraft;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public final class Sources {

    private Sources() {
    }

    private static final Map<String, double[]> SPEED = new ConcurrentHashMap<>();
    private static final Map<String, Future<Double>> INFLIGHT = new ConcurrentHashMap<>();
    private static final long TTL_MS = 10 * 60 * 1000L;
    private static final int PROBE_BYTES = 128 * 1024;
    private static final long PROBE_READ_CAP = 256 * 1024;
    // Probes use a separate thread pool.
    private static final java.util.concurrent.ExecutorService PROBE_POOL =
            java.util.concurrent.Executors.newCachedThreadPool(r -> {
                Thread t = new Thread(r, "TCL-SourceProbe");
                t.setDaemon(true);
                return t;
            });

    public static List<String> rank(List<String> urls) {
        if (urls == null || urls.size() < 2) return urls;
        expire();
        // Do not re-rank by speed when mirrors are already first; keep the default priority.
        if (isMirrorHost(host(urls.get(0)))) return urls;
        // One sample URL per domain.
        Map<String, String> sample = new LinkedHashMap<>();
        for (String u : urls) {
            String h = host(u);
            if (h != null && !sample.containsKey(h)) sample.put(h, u);
        }
        if (sample.size() < 2) return urls;

        // Test each domain once.
        Map<String, Future<Double>> jobs = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : sample.entrySet()) {
            if (cached(e.getKey()) != null) continue;
            final String h = e.getKey();
            final String url = e.getValue();
            try {
                jobs.put(h, INFLIGHT.computeIfAbsent(h, k -> PROBE_POOL.submit(() -> {
                    try {
                        double kbps = probe(url);
                        // Cache failures too.
                        SPEED.put(h, new double[]{kbps, System.currentTimeMillis()});
                        return kbps;
                    } finally {
                        INFLIGHT.remove(h);
                    }
                })));
            } catch (Exception ignored) {
            }
        }
        long deadline = System.currentTimeMillis() + 2500;
        for (Map.Entry<String, Future<Double>> e : jobs.entrySet()) {
            long left = deadline - System.currentTimeMillis();
            if (left <= 0) break;
            try {
                e.getValue().get(left, TimeUnit.MILLISECONDS);
            } catch (Exception ignored) {
                // Slow sources rank as -1.
            }
        }

        List<String> out = new ArrayList<>(urls);
        // Take a snapshot first to avoid TimSort errors.
        java.util.Map<String, Double> speeds = new java.util.HashMap<>();
        for (String u : out) speeds.putIfAbsent(host(u), speedOf(u));
        out.sort((a, b) -> Double.compare(speeds.get(host(b)), speeds.get(host(a))));
        return out;
    }

    public static double speedOf(String url) {
        Double k = cached(host(url));
        return k == null ? -1 : k;
    }

    private static Double cached(String host) {
        if (host == null) return null;
        double[] v = SPEED.get(host);
        if (v == null) return null;
        if (System.currentTimeMillis() - (long) v[1] > TTL_MS) {
            SPEED.remove(host);
            return null;
        }
        return v[0];
    }

    private static void expire() {
        long now = System.currentTimeMillis();
        for (Map.Entry<String, double[]> e : SPEED.entrySet()) {
            if (now - (long) e.getValue()[1] > TTL_MS) SPEED.remove(e.getKey());
        }
    }

    private static double probe(String url) {
        long t = System.nanoTime();
        try (Http.Body body = Http.open(url, Duration.ofSeconds(4), 0, PROBE_BYTES - 1)) {
            // If the peer ignores Range, stop once enough is read.
            byte[] data = Fetch.readAll(body.in, 3000, PROBE_READ_CAP);
            long ms = Math.max(1, (System.nanoTime() - t) / 1_000_000);
            if (data.length <= 0) return -1;
            return data.length / 1024.0 / (ms / 1000.0);
        } catch (Exception e) {
            return -1;
        }
    }

    private static String host(String url) {
        try {
            String h = java.net.URI.create(url).getHost();
            return h == null ? null : h.toLowerCase(java.util.Locale.ROOT);
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean isMirrorHost(String h) {
        if (h == null) return false;
        return h.equals("bmclapi2.bangbang93.com")
                || h.equals("bmclapi.bangbang93.com")
                || h.equals("mirrors.cloud.tencent.com")
                || h.equals("mod.mcimirror.top")
                || h.equals("gh-proxy.com")
                || h.equals("gh-proxy.org")
                || h.equals("ghfast.top")
                || h.equals("ghproxy.net")
                || h.equals("ghproxy.imciel.com");
    }
}
