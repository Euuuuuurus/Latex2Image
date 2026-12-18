#!/usr/bin/env bash
# 准备 Android SDK。dl.google.com 直连常超时，因此优先走国内镜像手工下载。
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="$ROOT/.tools/android-sdk"
MIRROR="https://mirrors.cloud.tencent.com/AndroidSDK"
mkdir -p "$SDK/.zips"

fetch() {
  local name="$1" dest="$2"
  if [ -e "$dest" ]; then echo "SKIP $name"; return 0; fi
  echo "GET $name"
  curl -fL --retry 4 --retry-delay 3 -C - -o "$SDK/.zips/$name" "$MIRROR/$name" || return 1
  mkdir -p "$(dirname "$dest")"
  rm -rf "$dest"
  unzip -q -o "$SDK/.zips/$name" -d "$(dirname "$dest")"
  echo "DONE -> $dest"
}

# platform：优先 35，退化 34
fetch "platform-35_r02.zip" "$SDK/platforms/android-35" || true
[ -d "$SDK/platforms/android-35" ] || fetch "platform-34_r03.zip" "$SDK/platforms/android-34" || true

# build-tools（镜像里包内目录名是 android-14）
if [ ! -e "$SDK/build-tools/34.0.0/aapt2.exe" ] && [ ! -e "$SDK/build-tools/34.0.0/aapt2" ]; then
  fetch "build-tools_r34-windows.zip" "$SDK/build-tools/_bt" || true
  if [ -d "$SDK/build-tools/_bt/android-14" ]; then
    rm -rf "$SDK/build-tools/34.0.0"
    mv "$SDK/build-tools/_bt/android-14" "$SDK/build-tools/34.0.0"
    rm -rf "$SDK/build-tools/_bt"
    echo "READY build-tools/34.0.0"
  fi
fi

# platform-tools
if [ ! -e "$SDK/platform-tools/adb.exe" ] && [ ! -e "$SDK/platform-tools/adb" ]; then
  fetch "platform-tools_r34.0.5-windows.zip" "$SDK/.pt" || true
  if [ -d "$SDK/.pt/platform-tools" ]; then
    rm -rf "$SDK/platform-tools"
    mv "$SDK/.pt/platform-tools" "$SDK/platform-tools"
    rm -rf "$SDK/.pt"
    echo "READY platform-tools"
  fi
fi

rm -rf "$SDK/.zips"
echo
echo "SDK 目录: $SDK"
ls "$SDK"
