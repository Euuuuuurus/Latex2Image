plugins {
    kotlin("jvm") version "2.1.0" apply false
}

allprojects {
    group = "dev.latex2image"
    version = "0.2.1"
}

// WiX 3.14 是 jpackage 打 .msi 安装包的必需工具，由 scripts/setup-wix.sh 负责下载。
// 这里没有 PowerShell 字符串拼接：脚本统一用 bash，避免多层转义。
val wixDir: java.io.File = layout.projectDirectory.dir(".tools/wix314").asFile

tasks.register<Exec>("setupWix") {
    group = "distribution"
    description = "调用 scripts/setup-wix.sh 下载并校验 WiX（幂等）"
    onlyIf { !File(wixDir, "candle.exe").exists() }
    workingDir = rootProject.projectDir
    commandLine("bash", "scripts/setup-wix.sh")
}
