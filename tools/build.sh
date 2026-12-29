#!/bin/sh
# Desktop build script; output: build/TCraftLauncher.jar (main tcraft.Boot, res/ bundled).
# Hard guard: output must stay <= 2 MiB (2*1024*1024 bytes), else fail and print group sizes.
# Usage: sh tools/build.sh [--no-debug] [--limit BYTES]
# --no-debug drops the debug table (stack line numbers disappear); --limit sets a custom byte cap.
# Needs JDK 17+ javac (or ECJ), zip, awk. JavaFX in lib/ is compile-time classpath only,
# never bundled; first launch downloads it into .tcl on demand.
set -eu

ROOT=$(cd "$(dirname "$0")/.." && pwd)
OUT="$ROOT/build"
CLASSES="$OUT/classes"
JAR="$OUT/TCraftLauncher.jar"
LIMIT=$((2 * 1024 * 1024))
NO_DEBUG=0

while [ $# -gt 0 ]; do
    case "$1" in
        --no-debug) NO_DEBUG=1 ;;
        --limit)
            shift
            [ $# -gt 0 ] || { echo "--limit 需要一个字节数" >&2; exit 2; }
            LIMIT=$1 ;;
        --limit=*) LIMIT=${1#--limit=} ;;
        *) echo "未知参数：$1" >&2; exit 2 ;;
    esac
    shift
done
case "$LIMIT" in
    ''|*[!0-9]*) echo "--limit 必须是十进制字节数，实际：$LIMIT" >&2; exit 2 ;;
esac

# Setup search index is generated from source; verify sync when python3 is available.
if command -v python3 >/dev/null 2>&1; then
    python3 "$ROOT/tools/gen-setup-index.py" --check || {
        echo "设置项索引未同步，请先运行 python3 tools/gen-setup-index.py" >&2
        exit 1
    }
fi

rm -rf "$CLASSES" "$JAR"
mkdir -p "$CLASSES"

CP=""
for j in "$ROOT"/lib/*.jar; do
    [ -f "$j" ] || continue
    [ -z "$CP" ] && CP="$j" || CP="$CP:$j"
done
[ -n "$CP" ] || { echo "缺少 lib/ 下的 JavaFX 编译依赖" >&2; exit 1; }

# --release 17 fixes the Java 17 baseline across platforms; -encoding UTF-8 fixes source encoding.
DEBUG=""
[ "$NO_DEBUG" = 1 ] && DEBUG="-g:none"
# Newline-delimited source paths in positional args keep paths with spaces intact.
OLD_IFS=$IFS
IFS='
'
set -- $(find "$ROOT/src" -name '*.java' -type f)
IFS=$OLD_IFS

if [ -n "${ECJ_JAR:-}" ] && [ -f "${ECJ_JAR:-}" ]; then
    # ECJ needs an explicit system module to avoid picking the wrong JDK version.
    java -jar "$ECJ_JAR" --release 17 ${ECJ_SYSTEM:+--system "$ECJ_SYSTEM"} \
        -proc:none -warn:none -encoding UTF-8 $DEBUG -cp "$CP" -d "$CLASSES" "$@"
elif command -v javac >/dev/null 2>&1; then
    javac --release 17 -proc:none -encoding UTF-8 $DEBUG -cp "$CP" -d "$CLASSES" "$@"
else
    echo "需要 javac（JDK 17+）或设置 ECJ_JAR" >&2
    exit 1
fi

# Bundle resources as-is; exclude only dev and version-control files.
cp -R "$ROOT/res" "$CLASSES/res"
find "$CLASSES/res" -type f \( -name '.git*' -o -name '*.tmp' -o -name '*.part' \) -exec rm -f {} +
# Trim SVG whitespace in the build copy only; skip when python3 is missing.
if command -v python3 >/dev/null 2>&1; then
    python3 "$ROOT/tools/compact-res.py" "$CLASSES/res"
fi

mkdir -p "$CLASSES/META-INF"
printf 'Manifest-Version: 1.0\nMain-Class: tcraft.Boot\n' > "$CLASSES/META-INF/MANIFEST.MF"

# zip -9 beats jar's default compression; -X drops extra attributes; -D omits directory entries.
(cd "$CLASSES" && zip -q -9 -X -D -r "$JAR" .)

SIZE=$(wc -c < "$JAR" | tr -d ' ')
echo "产物：$JAR"
echo "大小：$SIZE 字节（上限 $LIMIT = $((LIMIT / 1024 / 1024)) MiB 内余量 $((LIMIT - SIZE)) 字节）"

# Per-group sizes make it easy to spot what grew the jar.
if command -v python3 >/dev/null 2>&1; then
    python3 - "$JAR" <<'PY'
import sys, zipfile, collections
z = zipfile.ZipFile(sys.argv[1])
g = collections.defaultdict(lambda: [0, 0])
for i in z.infolist():
    if i.filename.endswith('.class'):
        k = 'class'
    elif i.filename.startswith('res/'):
        parts = i.filename.split('/')
        k = 'res/' + (parts[1] if len(parts) > 2 else '(root)')
    else:
        k = '(meta)'
    g[k][0] += i.compress_size
    g[k][1] += i.file_size
for k, v in sorted(g.items(), key=lambda x: -x[1][0]):
    print('  %-22s 压缩 %7.1f KiB  原始 %7.1f KiB' % (k, v[0] / 1024, v[1] / 1024))
PY
fi

if [ "$SIZE" -gt "$LIMIT" ]; then
    echo "包体超过上限 $((SIZE - LIMIT)) 字节，构建失败" >&2
    exit 1
fi
echo "包体守卫通过（<= $LIMIT 字节）"
