import org.gradle.api.tasks.Sync
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm")
    application
}

// 桌面入口类：fat-jar 的 Main-Class 与 jpackage 都用它
val mainClassFqcn = "dev.latex2image.desktop.MainKt"

kotlin {
    compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
}

java {
    toolchain { languageVersion.set(JavaLanguageVersion.of(17)) }
}

dependencies {
    implementation(project(":core"))

    // 离线 TeX 渲染引擎：纯 Java2D，不需要任何 LaTeX 发行版
    implementation("org.scilab.forge:jlatexmath:1.0.7")

    testImplementation(kotlin("test"))
}

application {
    mainClass.set(mainClassFqcn)
}

tasks.test { useJUnitPlatform() }

// 单文件可执行 jar：java -jar 直接跑，也是 jpackage 的输入
val fatJar = tasks.register<Jar>("fatJar") {
    group = "distribution"
    archiveBaseName.set("latex2image")
    archiveClassifier.set("all")
    manifest { attributes["Main-Class"] = mainClassFqcn }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    dependsOn(configurations.runtimeClasspath)
    from(sourceSets.main.get().output)
    from(configurations.runtimeClasspath.get().map { if (it.isDirectory) it else zipTree(it) }) {
        exclude(
            "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA",
            "META-INF/*.EC", "module-info.class",
        )
    }
}

tasks.named("assemble") { dependsOn(fatJar) }

val distDir = layout.buildDirectory.dir("dist")
val installerDir = layout.buildDirectory.dir("dist/msi")
val jpackageInputDir = layout.buildDirectory.dir("jpackage-input")

// jpackage 会把 --input 目录里的所有 jar 都打进运行时；先同步到独立目录，
// 只保留当前版本，避免历史版本累积导致安装包越来越大。
val stageJar = tasks.register<Sync>("stageJar") {
    group = "distribution"
    description = "准备只含当前版本 jar 的 jpackage 输入目录"
    dependsOn(fatJar)
    into(jpackageInputDir)
    from(fatJar.flatMap { it.archiveFile })
}

// jpackage 默认把整套 JDK 打进 runtime（实测约 129MB）。
// 本程序只用 AWT/Swing/ImageIO/Preferences，显式列模块可让 jlink 裁掉
// jsound、httpserver、脚本引擎、加密等无关内容，绿色版体积砍掉一大半。
val appModules = listOf(
    "java.base",
    "java.desktop",
    "java.datatransfer",
    "java.xml",        // ImageIO / Swing 部分实现依赖
    "java.prefs",      // Settings 落注册表
    "java.logging",    // java.desktop 的传递依赖
    "jdk.unsupported", // AWT 内部用到 setAccessible
).joinToString(",")

// Windows 可执行文件与 MSI 使用同一枚多尺寸 ico；其他系统忽略。
val appIcon = layout.projectDirectory.file("assets/icon.ico").asFile
val appIconArgs = if (
    appIcon.exists() && System.getProperty("os.name", "").lowercase().contains("win")
) {
    listOf("--icon", appIcon.absolutePath)
} else {
    emptyList()
}

/** 公共 jpackage 参数，两种产物形式共用。 */
fun jpackageArgs(jar: java.io.File, type: String, dest: java.io.File): List<String> = listOf(
    "jpackage",
    "--type", type,
    "--input", jar.absoluteFile.parent,
    "--main-jar", jar.name,
    "--main-class", mainClassFqcn,
    "--name", "LaTeX2Image",
    "--dest", dest.absolutePath,
    "--vendor", "latex2image",
    "--app-version", project.version.toString(),
    "--add-modules", appModules,
    "--java-options", "-Dfile.encoding=UTF-8",
) + appIconArgs

// 免安装绿色版：目录 + LaTeX2Image.exe
tasks.register<Exec>("packageAppImage") {
    group = "distribution"
    description = "生成绿色目录版（jlink 裁剪运行时）"
    dependsOn(stageJar)
    val jar = jpackageInputDir.get().file(fatJar.get().archiveFile.get().asFile.name).asFile
    val dest = distDir.get().asFile
    inputs.file(jar)
    inputs.file(appIcon)
    outputs.dir(File(dest, "LaTeX2Image"))
    doFirst {
        // jpackage 拒绝覆盖已存在的产物目录，先清理以保证可重复构建
        val target = File(dest, "LaTeX2Image")
        if (target.exists()) target.deleteRecursively()
        dest.mkdirs()
    }
    commandLine(jpackageArgs(jar, "app-image", dest))
}

// Windows .msi 安装包（需要 WiX，由 :setupWix / scripts/setup-wix.sh 准备）
tasks.register<Exec>("packageInstaller") {
    group = "distribution"
    description = "生成 Windows .msi 安装包"
    dependsOn(stageJar, ":setupWix")
    val jar = jpackageInputDir.get().file(fatJar.get().archiveFile.get().asFile.name).asFile
    val wix = rootProject.file(".tools/wix314")
    val dest = installerDir.get().asFile
    inputs.file(jar)
    inputs.file(appIcon)
    outputs.file(File(dest, "LaTeX2Image-${project.version}.msi"))
    // jpackage 通过 PATH 查找 candle.exe / light.exe，没有 --resource 选项
    environment("PATH", wix.absolutePath + File.pathSeparator + (System.getenv("PATH") ?: ""))
    doFirst {
        dest.mkdirs()
        File(dest, "LaTeX2Image-${project.version}.msi").delete()
    }
    commandLine(
        jpackageArgs(jar, "msi", dest) + listOf(
            "--win-menu",
            "--win-shortcut",
            "--win-dir-chooser",
        )
    )
}
