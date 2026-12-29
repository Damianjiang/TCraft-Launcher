#!/bin/sh
# Running as root writes config into /root and leaves files the user cannot edit.
if [ "$(id -u)" -eq 0 ]; then
    echo "请不要用 sudo 运行本启动器，直接执行或用 sh 执行即可。" >&2
    exit 1
fi
# Browser downloads drop the executable bit; restore it before the next run.
if [ ! -x "$0" ]; then chmod +x "$0" 2>/dev/null || true; fi
D="$(cd "$(dirname "$0")" && pwd)/.tcl"
if ! mkdir -p "$D" 2>/dev/null; then
    echo "启动器所在目录不可写，请移动到有写权限的目录后再运行。" >&2
    exit 1
fi
if [ ! -w "$D" ]; then
    echo "数据目录不可写：$D" >&2
    echo "多为曾用 sudo 运行导致，可执行：sudo chown -R $(id -u):$(id -g) \"$D\"" >&2
    exit 1
fi
java_major() {
    "$1" -version 2>&1 | awk -F'"' '/version/ { print $2; exit }' |
        awk -F. '{ if ($1 == "1") { gsub(/[^0-9].*/, "", $2); print $2 } else { gsub(/[^0-9].*/, "", $1); print $1 } }'
}
java_ok() {
    [ -n "$1" ] || return 1
    if [ ! -x "$1" ] && ! command -v "$1" >/dev/null 2>&1; then return 1; fi
    M="$(java_major "$1" 2>/dev/null)"
    case "$M" in ''|*[!0-9]*) return 1 ;; esac
    [ "$M" -ge 17 ]
}
J=""
if [ -n "${JAVA_HOME:-}" ] && java_ok "$JAVA_HOME/bin/java"; then
    J="$JAVA_HOME/bin/java"
fi
if [ -z "$J" ] && java_ok java; then J="java"; fi
if [ -z "$J" ]; then
    for C in "$HOME/.sdkman/candidates/java/current/bin/java" \
             "$HOME/.jdks"/*/bin/java /usr/lib/jvm/*/bin/java \
             /usr/local/openjdk*/bin/java /usr/java/*/bin/java /opt/java/*/bin/java \
             /Library/Java/JavaVirtualMachines/*/Contents/Home/bin/java \
             "$HOME/Library/Java/JavaVirtualMachines"/*/Contents/Home/bin/java; do
        if java_ok "$C"; then J="$C"; break; fi
    done
fi
if [ -z "$J" ]; then
    echo "未找到 Java 17 或更高版本，请安装 64 位 Java 17 后重新运行。" >&2
    exit 1
fi
W="$D/dependencies/libs/webp-0.2.0.jar"
RAM_MB=0
if [ "$(uname -s)" = "Darwin" ]; then
    BYTES="$(sysctl -n hw.memsize 2>/dev/null || echo 0)"
    case "$BYTES" in ''|*[!0-9]*) BYTES=0 ;; esac
    RAM_MB=$((BYTES / 1048576))
elif [ -r /proc/meminfo ]; then
    RAM_MB="$(awk '/^MemTotal:/ {print int($2/1024); exit}' /proc/meminfo 2>/dev/null || echo 0)"
fi
case "$RAM_MB" in ''|*[!0-9]*) RAM_MB=0 ;; esac
XMX=96m
if [ "$RAM_MB" -ge 8192 ]; then XMX=128m
elif [ "$RAM_MB" -ge 4096 ]; then XMX=112m
fi
JVM="-Xms8m -Xmx$XMX -Xss640k -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:CICompilerCount=2 -XX:ActiveProcessorCount=2 -XX:MaxHeapFreeRatio=10 -XX:MinHeapFreeRatio=5 -XX:-ShrinkHeapInSteps -XX:-UsePerfData -XX:MetaspaceSize=10m -XX:MinMetaspaceFreeRatio=5 -XX:MaxMetaspaceFreeRatio=20 -XX:MaxMetaspaceSize=48m -XX:ReservedCodeCacheSize=20m -XX:MaxDirectMemorySize=32m -Djava.net.preferIPv4Stack=true -Djdk.nio.maxCachedBufferSize=65536 -Djdk.httpclient.keepalive.timeout=45 -Dprism.targetvram=32m -Dprism.maxvram=128m -Dtcl.jvmTuned=true"
run_java() {
    if [ "$(uname -s)" = "Darwin" ]; then
        ICON="$D/icon-256.png"
        if [ ! -s "$ICON" ] && command -v unzip >/dev/null 2>&1; then
            # Polyglot sh+jar files make unzip exit with a warning code after extracting fine; check bytes.
            unzip -p "$0" res/images/icon-256.png > "$ICON.tmp" 2>/dev/null
            if [ -s "$ICON.tmp" ]; then mv -f "$ICON.tmp" "$ICON"; else rm -f "$ICON.tmp"; fi
        fi
        if [ -s "$ICON" ]; then
            exec "$J" $JVM "-Xdock:name=TCraft Launcher" "-Xdock:icon=$ICON" "$@"
        fi
        exec "$J" $JVM "-Xdock:name=TCraft Launcher" "$@"
    fi
    exec "$J" $JVM "$@"
}
if [ -f "$W" ]; then
    run_java "-Dfile.encoding=UTF-8" "-Dtcraft.dir=$D" "-Dtcraft.exe=$0" -cp "$0:$W" tcraft.Boot "$@"
    echo "启动失败：无法执行 Java。" >&2
    exit 1
fi
run_java "-Dfile.encoding=UTF-8" "-Dtcraft.dir=$D" "-Dtcraft.exe=$0" -jar "$0" "$@"
echo "启动失败：无法执行 Java。" >&2
exit 1
