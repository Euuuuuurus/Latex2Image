// 桌面端与共享核心。Android 是独立工程（android/ 有自己的 settings.gradle.kts），
// 这样没有安装 Android SDK 的机器也能完整构建、运行桌面端。
//
// 仓库顺序：国内镜像优先，官方仓库兜底。镜像只加速构建期依赖下载，
// 运行时不联网（渲染引擎与字体都随程序打包）。
pluginManagement {
    repositories {
        maven("https://maven.aliyun.com/repository/gradle-plugin")
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/")
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        maven("https://mirrors.cloud.tencent.com/nexus/repository/maven-public/")
        mavenCentral()
    }
}

rootProject.name = "latex2image"

include(":core")
include(":desktop")
