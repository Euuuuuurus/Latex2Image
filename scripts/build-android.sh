#!/usr/bin/env bash
# 构建 Android APK。需要 Android SDK（platform + build-tools）。
# 默认用 .tools/android-sdk，可用 ANDROID_HOME 覆盖。
#   build-android.sh            -> assembleDebug
#   build-android.sh release    -> assembleRelease
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
# shellcheck source=/dev/null
source "$ROOT/scripts/_common.sh"
resolve_gradle "$ROOT"

export ANDROID_HOME="${ANDROID_HOME:-$ROOT/.tools/android-sdk}"

if [ ! -d "$ANDROID_HOME/platforms" ]; then
  echo "找不到 Android SDK：$ANDROID_HOME/platforms" >&2
  echo "先跑 scripts/setup-android-sdk.sh，或把 ANDROID_HOME 指到已有 SDK。" >&2
  exit 1
fi

# Git Bash 里 $ROOT 是 /d/...；Windows 上的 Java/Gradle 需要 D:/...。
# cygpath -m 同时给出正斜杠和盘符，也顺带避免 properties 的反斜杠转义问题。
if command -v cygpath >/dev/null 2>&1; then
  ANDROID_HOME="$(cygpath -m "$ANDROID_HOME")"
  export ANDROID_HOME
  SDK_FWD="$ANDROID_HOME"
else
  SDK_FWD="$(printf '%s' "$ANDROID_HOME" | tr '\\' '/')"
fi
printf 'sdk.dir=%s\n' "$SDK_FWD" > "$ROOT/android/local.properties"

TASK="${1:-assembleDebug}"
case "$TASK" in
  release) TASK="assembleRelease" ;;
  debug)   TASK="assembleDebug" ;;
esac

# Android 是独立工程（自己的 settings.gradle.kts），用 -p 指过去
"${GRADLE_CMD[@]}" --no-daemon -p "$ROOT/android" ":app:$TASK"

echo "APK 输出: $ROOT/android/app/build/outputs/apk/"
