# 共享的 Gradle 调用逻辑。优先用项目自带的 wrapper（别人 clone 后能直接构建），
# 只有 wrapper 缺失时才回退到 .tools 里手工下载的 Gradle。
resolve_gradle() {
  local root="$1"
  if [ -x "$root/gradlew" ]; then
    GRADLE_CMD=("$root/gradlew")
  elif [ -x "$root/.tools/gradle-8.12/bin/gradle" ]; then
    GRADLE_CMD=("$root/.tools/gradle-8.12/bin/gradle")
  else
    GRADLE_CMD=(gradle)
  fi
  # 本地 gradle-home 优先，避免污染用户全局缓存
  export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$root/.gradle-home}"
}
