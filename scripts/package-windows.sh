#!/usr/bin/env bash
# 生成 Windows 产物：
#   默认   -> 绿色 app-image 目录（免安装，含 LaTeX2Image.exe）
#   --msi  -> .msi 安装包（需要 WiX 3.14，会自动调用 scripts/setup-wix.sh）
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
# shellcheck source=/dev/null
source "$ROOT/scripts/_common.sh"
resolve_gradle "$ROOT"

if [ "${1:-}" = "--msi" ]; then
  "${GRADLE_CMD[@]}" --no-daemon :desktop:packageInstaller
  echo "MSI 输出: $ROOT/desktop/build/dist/msi"
else
  "${GRADLE_CMD[@]}" --no-daemon :desktop:packageAppImage
  echo "绿色版: $ROOT/desktop/build/dist/LaTeX2Image"
fi
