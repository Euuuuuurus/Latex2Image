#!/usr/bin/env bash
# 下载 WiX 3.14（jpackage 生成 .msi 依赖它）。幂等：已存在则直接返回。
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEST="$ROOT/.tools/wix314"
if [ -x "$DEST/candle.exe" ]; then
  echo "WiX already present at $DEST"
  exit 0
fi
mkdir -p "$DEST"
URL="https://github.com/wixtoolset/wix3/releases/download/wix3141rtm/wix314-binaries.zip"
ZIP="$ROOT/.tools/wix314.zip"
echo "Downloading $URL"
curl -fL --retry 3 -o "$ZIP" "$URL"
( cd "$DEST" && unzip -q -o "$ZIP" )
rm -f "$ZIP"
[ -x "$DEST/candle.exe" ] || { echo "candle.exe missing" >&2; exit 1; }
echo "WiX ready: $DEST"
