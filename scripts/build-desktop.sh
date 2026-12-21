#!/usr/bin/env bash
# 构建桌面端：跑 core 测试 + 产出可执行 fat-jar。
# 产物：desktop/build/libs/latex2image-<version>-all.jar
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
# shellcheck source=/dev/null
source "$ROOT/scripts/_common.sh"
resolve_gradle "$ROOT"

"${GRADLE_CMD[@]}" --no-daemon :core:test :desktop:fatJar "$@"

JAR="$ROOT/desktop/build/libs/latex2image-0.2.1-all.jar"
echo
echo "JAR:  $JAR"
echo "运行:     java -jar \"$JAR\""
echo "只进托盘: java -jar \"$JAR\" --minimized"
echo "渲染公式: java -jar \"$JAR\" --render '\\frac{1}{2}' --out f.png"
echo "抓剪贴板: java -jar \"$JAR\" --clipboard"
