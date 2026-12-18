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

    // Called when idle or minimized: in low-memory mode collect the heap and page out
    // the working set so active memory drops from about 150 MB to tens of MB.
    public static void trimIdle() {
        if (!IDLE_TRIM.compareAndSet(false, true)) return;
        Thread t = new Thread(() -> {
            try {
                Runtime runtime = Runtime.getRuntime();
                long max = runtime.maxMemory();
                long used = runtime.totalMemory() - runtime.freeMemory();
                if (Resources.lowMemory() || (max > 0 && used >= max / 10 * 7)) {
                    System.gc();
                }
                trimWorkingSet();
            } finally {
                IDLE_TRIM.set(false);
            }
        }, "TCL-Idle-Trim");
        t.setDaemon(true);
        t.start();
    }

    // Pages out only this process working set through a short PowerShell helper,
    // avoiding JNI/JNA dependencies for a single system call.
    private static void trimWorkingSet() {
        if (!Shell.windows()) return;
        try {
            String script = """
$ErrorActionPreference='Stop'
Add-Type -TypeDefinition 'using System;using System.Runtime.InteropServices;public class TCLWSTrim{[DllImport("psapi.dll")]public static extern bool EmptyWorkingSet(IntPtr h);[DllImport("kernel32.dll")]public static extern IntPtr OpenProcess(uint a,bool i,int p);[DllImport("kernel32.dll")]public static extern bool CloseHandle(IntPtr h);}'
$h=[TCLWSTrim]::OpenProcess(0x500,$false,[int]$env:TCL_TRIM_PID)
if($h -ne [IntPtr]::Zero){[TCLWSTrim]::EmptyWorkingSet($h)|Out-Null;[TCLWSTrim]::CloseHandle($h)|Out-Null}
""";
            String encoded = Base64.getEncoder().encodeToString(
                    script.getBytes(StandardCharsets.UTF_16LE));
            ProcessBuilder pb = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive",
                    "-WindowStyle", "Hidden", "-EncodedCommand", encoded)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD);
            pb.environment().put("TCL_TRIM_PID", Long.toString(ProcessHandle.current().pid()));
            Process p = pb.start();
            if (!p.waitFor(12, java.util.concurrent.TimeUnit.SECONDS)) {
                p.destroyForcibly();
            }
        } catch (Throwable ignored) {
            // Skip when PowerShell is missing or access is denied
        }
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

    // Whether this process is elevated; decides if deep cleaning shows UAC
    public static boolean isAdmin() {
        try {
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
        if (!Shell.windows()) {
            System.gc();
            return new Result(0, 0, 0, false, true);
        }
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
