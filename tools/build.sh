#!/bin/sh
# TCraft Launcher 电脑版构建脚本
#
# 产物：build/TCraftLauncher.jar（可执行 jar，主类 tcraft.Boot，资源在 res/ 下）
# 硬性守卫：产物必须 <= 2 MiB（2*1024*1024 字节），超标直接失败并打印分组体积。
#
# 用法：
#   sh tools/build.sh                  # 常规构建，保留行号（崩溃日志可读）
#   sh tools/build.sh --no-debug       # 去掉调试表，体积更小（栈帧行号会消失）
#   sh tools/build.sh --limit 1500000  # 自定义字节上限
#
# 依赖：JDK 17+ 的 javac（或 ECJ）、zip、awk。lib/ 下的 JavaFX 只用于编译期
# classpath，绝不打包进产物（首次启动按需下载到 .tcl）。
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

# 设置项搜索索引由源码生成，构建时校验是否同步（python3 可用才检查，不引入硬依赖）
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

# --release 17 保证三平台一致的 Java 17 基线；-encoding UTF-8 固定源码编码
DEBUG=""
[ "$NO_DEBUG" = 1 ] && DEBUG="-g:none"
# 以换行为界把源码放进位置参数，路径含空格也不会被拆成多个参数
OLD_IFS=$IFS
IFS='
'
set -- $(find "$ROOT/src" -name '*.java' -type f)
IFS=$OLD_IFS

if [ -n "${ECJ_JAR:-}" ] && [ -f "${ECJ_JAR:-}" ]; then
    # ECJ 需要显式指定系统模块，避免用错 JDK 版本
    java -jar "$ECJ_JAR" --release 17 ${ECJ_SYSTEM:+--system "$ECJ_SYSTEM"} \
        -proc:none -warn:none -encoding UTF-8 $DEBUG -cp "$CP" -d "$CLASSES" "$@"
elif command -v javac >/dev/null 2>&1; then
    javac --release 17 -proc:none -encoding UTF-8 $DEBUG -cp "$CP" -d "$CLASSES" "$@"
else
    echo "需要 javac（JDK 17+）或设置 ECJ_JAR" >&2
    exit 1
fi

# 资源按仓库原样打进 jar；只排除开发期/版本控制文件
cp -R "$ROOT/res" "$CLASSES/res"
find "$CLASSES/res" -type f \( -name '.git*' -o -name '*.tmp' -o -name '*.part' \) -exec rm -f {} +
# 只精简构建副本的 SVG 空白，不改仓库图标；python3 缺失时跳过
if command -v python3 >/dev/null 2>&1; then
    python3 "$ROOT/tools/compact-res.py" "$CLASSES/res"
fi

mkdir -p "$CLASSES/META-INF"
printf 'Manifest-Version: 1.0\nMain-Class: tcraft.Boot\n' > "$CLASSES/META-INF/MANIFEST.MF"

# zip -9 比 jar 默认压缩级别更小；-X 去掉多余的文件属性字段；-D 不写目录条目
(cd "$CLASSES" && zip -q -9 -X -D -r "$JAR" .)

SIZE=$(wc -c < "$JAR" | tr -d ' ')
echo "产物：$JAR"
echo "大小：$SIZE 字节（上限 $LIMIT = $((LIMIT / 1024 / 1024)) MiB 内余量 $((LIMIT - SIZE)) 字节）"

# 分组体积，方便定位是谁把包撑大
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
