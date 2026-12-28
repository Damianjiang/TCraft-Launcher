package tcraft;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

public final class Memory {

    private Memory() {
    }

    // Called after bulk imports. Below 70% of the max heap a full collection
    // freezes the window for very little memory back.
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
    // A full GC on a small Serial-GC heap costs a few milliseconds; 30 s is enough to keep the
    // committed heap near live data without pulsing in the background.
    private static final long IDLE_TRIM_INTERVAL_MS = 30_000;
    private static volatile long lastIdleTrim;

    // Called when idle or minimized: unconditionally do one full GC (rate limited), because with
    // MaxHeapFreeRatio=10 the Serial GC shrinks the committed heap afterwards and returns the pages
    // to the OS. The old "only above 70% of max" rule left the heap sitting at its high-water mark.
    // Pure Java on every OS so no hidden helper process is spawned.
    public static void trimIdle() {
        long now = System.currentTimeMillis();
        if (now - lastIdleTrim < IDLE_TRIM_INTERVAL_MS) return;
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

    // Elevated on Windows, or root on macOS/Linux
    public static boolean isAdmin() {
        try {
            if (!Shell.windows()) {
                Process p = new ProcessBuilder("id", "-u").redirectErrorStream(true).start();
                String out = new String(Io.read(p.getInputStream(), 4096), StandardCharsets.UTF_8).trim();
                p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS);
                return "0".equals(out);
            }
            Process p = new ProcessBuilder("whoami", "/groups").redirectErrorStream(true).start();
            String out = new String(Io.read(p.getInputStream(), 256 * 1024), StandardCharsets.UTF_8);
            p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS);
            // S-1-16-12288 is the high integrity level present only when elevated
            return out.contains("S-1-16-12288");
        } catch (Throwable t) {
            return false;
        }
    }

    public static Result deepClean() {
        return run(false);
    }

    // Re-run elevated: clearing standby memory needs admin rights; the OS shows UAC
    public static Result deepCleanElevated() {
        return run(true);
    }

    private static Result run(boolean elevated) {
        if (!Shell.windows()) return runUnix();
        Path out = null;
        try {
            out = Files.createTempFile("tcl-mem", ".txt");
            String encoded = Base64.getEncoder().encodeToString(
                    script(out.toString()).getBytes(StandardCharsets.UTF_16LE));
            Process p;
            if (elevated) {
                String wrapper = "Start-Process -FilePath powershell -Verb RunAs -Wait -WindowStyle Hidden "
                        + "-ArgumentList '-NoProfile','-NonInteractive','-EncodedCommand','" + encoded + "'";
                String wrapped = Base64.getEncoder().encodeToString(
                        wrapper.getBytes(StandardCharsets.UTF_16LE));
                p = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive",
                        "-EncodedCommand", wrapped)
                        .redirectErrorStream(true)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .start();
            } else {
                p = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive",
                        "-EncodedCommand", encoded)
                        .redirectErrorStream(true)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .start();
            }
            if (!p.waitFor(elevated ? 120 : 30, java.util.concurrent.TimeUnit.SECONDS)) {
                p.descendants().forEach(ProcessHandle::destroyForcibly);
                p.destroyForcibly();
                Data.get().log("内存清理超时");
                return new Result(0, 0, 0, false, false);
            }
            Result result = parse(Files.readString(out, StandardCharsets.UTF_8));
            Data.get().log("内存深度清理（" + (elevated ? "管理员" : "普通权限") + "）：" + result.describe());
            return result;
        } catch (Throwable t) {
            Data.get().log("内存清理失败：" + Log.describe(t));
            return new Result(0, 0, 0, false, false);
        } finally {
            if (out != null) {
                try {
                    Files.deleteIfExists(out);
                } catch (Exception ignored) {
                }
            }
        }
    }

    // macOS/Linux deep clean: collect the heap, then clear system caches when permitted
    private static Result runUnix() {
        System.gc();
        boolean executed = false;
        if (Shell.linux()) {
            try {
                Path drop = Path.of("/proc/sys/vm/drop_caches");
                if (Files.isWritable(drop)) {
                    Files.writeString(drop, "3");
                    executed = true;
                }
            } catch (Throwable ignored) {
            }
        } else if (Shell.mac() && isAdmin()) {
            try {
                Process p = new ProcessBuilder("purge").redirectErrorStream(true)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
                if (p.waitFor(20, java.util.concurrent.TimeUnit.SECONDS)) {
                    executed = p.exitValue() == 0;
                } else {
                    p.destroyForcibly();
                }
            } catch (Throwable ignored) {
            }
        }
        Result result = new Result(0, 0, 0, false, executed);
        Data.get().log("内存深度清理（" + (Shell.mac() ? "macOS" : "Linux") + "）：" + result.describe());
        return result;
    }

    private static Result parse(String text) {
        for (String line : text.split("\\R")) {
            if (!line.startsWith("TCLMEM|")) continue;
            String[] parts = line.substring("TCLMEM|".length()).split("\\|");
            int before = 0;
            int after = 0;
            long freed = 0;
            boolean standby = false;
            for (String part : parts) {
                int eq = part.indexOf('=');
                if (eq <= 0) continue;
                String key = part.substring(0, eq);
                String value = part.substring(eq + 1).trim();
                try {
                    switch (key) {
                        case "before" -> before = Integer.parseInt(value);
                        case "after" -> after = Integer.parseInt(value);
                        case "freed" -> freed = Long.parseLong(value);
                        case "standby" -> standby = "1".equals(value);
                        default -> {
                        }
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            return new Result(before, after, freed, standby, true);
        }
        return new Result(0, 0, 0, false, false);
    }

    // Deep clean script: page out working sets, clear the file cache and standby list
    private static String script(String resultFile) {
        return """
$ErrorActionPreference = 'SilentlyContinue'
$line = 'TCLMEM|before=0|after=0|freed=0|standby=0'
try {
$src = @"
using System;
using System.Runtime.InteropServices;
public class TCLMem {
    [StructLayout(LayoutKind.Sequential)]
    public class MEMORYSTATUSEX {
        public uint dwLength; public uint dwMemoryLoad;
        public ulong ullTotalPhys; public ulong ullAvailPhys;
        public ulong ullTotalPageFile; public ulong ullAvailPageFile;
        public ulong ullTotalVirtual; public ulong ullAvailVirtual;
        public ulong ullAvailExtendedVirtual;
        public MEMORYSTATUSEX() { dwLength = (uint)Marshal.SizeOf(typeof(MEMORYSTATUSEX)); }
    }
    [StructLayout(LayoutKind.Sequential)]
    public struct TOKEN_PRIVILEGES {
        public uint count; public uint luidLow; public int luidHigh; public uint attr;
    }
    [DllImport("kernel32.dll")] public static extern bool GlobalMemoryStatusEx([In, Out] MEMORYSTATUSEX s);
    [DllImport("psapi.dll")] public static extern bool EmptyWorkingSet(IntPtr h);
    [DllImport("kernel32.dll")] public static extern bool SetSystemFileCacheSize(IntPtr min, IntPtr max, uint flags);
    [DllImport("ntdll.dll")] public static extern int NtSetSystemInformation(int cls, ref int info, int len);
    [DllImport("advapi32.dll", SetLastError = true)] public static extern bool OpenProcessToken(IntPtr p, uint a, out IntPtr t);
    [DllImport("advapi32.dll", SetLastError = true)] public static extern bool LookupPrivilegeValue(string h, string n, out long l);
    [DllImport("advapi32.dll", SetLastError = true)] public static extern bool AdjustTokenPrivileges(IntPtr t, bool d, ref TOKEN_PRIVILEGES tp, uint len, IntPtr prev, IntPtr ret);
    public static void Enable(string name) {
        IntPtr token;
        if (!OpenProcessToken(new IntPtr(-1), 0x28, out token)) return;
        long luid;
        if (!LookupPrivilegeValue(null, name, out luid)) return;
        TOKEN_PRIVILEGES tp = new TOKEN_PRIVILEGES();
        tp.count = 1; tp.luidLow = (uint)(luid & 0xFFFFFFFFL); tp.luidHigh = (int)(luid >> 32); tp.attr = 2;
        AdjustTokenPrivileges(token, false, ref tp, 0, IntPtr.Zero, IntPtr.Zero);
    }
    public static int Load() {
        MEMORYSTATUSEX s = new MEMORYSTATUSEX();
        GlobalMemoryStatusEx(s);
        return (int)s.dwMemoryLoad;
    }
    public static ulong Avail() {
        MEMORYSTATUSEX s = new MEMORYSTATUSEX();
        GlobalMemoryStatusEx(s);
        return s.ullAvailPhys;
    }
}
"@
Add-Type -TypeDefinition $src
$before = [TCLMem]::Load()
$availBefore = [TCLMem]::Avail()
[TCLMem]::Enable('SeProfileSingleProcessPrivilege')
[TCLMem]::Enable('SeIncreaseQuotaPrivilege')
Get-Process | ForEach-Object { try { [TCLMem]::EmptyWorkingSet($_.Handle) | Out-Null } catch {} }
try { [TCLMem]::SetSystemFileCacheSize([IntPtr](-1), [IntPtr](-1), 0) | Out-Null } catch {}
$cmd = 4
$cleared = 0
try { if ([TCLMem]::NtSetSystemInformation(80, [ref]$cmd, 4) -eq 0) { $cleared = 1 } } catch {}
Start-Sleep -Milliseconds 300
$after = [TCLMem]::Load()
$availAfter = [TCLMem]::Avail()
$freed = 0
if ($availAfter -gt $availBefore) { $freed = [math]::Round(($availAfter - $availBefore) / 1MB) }
$line = "TCLMEM|before=$before|after=$after|freed=$freed|standby=$cleared"
} catch {}
[IO.File]::WriteAllText('%s', $line)
""".formatted(resultFile.replace("'", "''"));
    }
}
