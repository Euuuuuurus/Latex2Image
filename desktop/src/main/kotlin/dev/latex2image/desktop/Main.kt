package dev.latex2image.desktop

import dev.latex2image.core.AutoPalette
import java.awt.Color
import java.awt.GraphicsEnvironment
import java.io.File
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import javax.swing.UIManager

/**
 * 桌面端入口。
 *
 * GUI（默认）
 *   --minimized, -m   只进托盘不显示窗口（开机自启推荐）
 *   --no-tray         禁用托盘图标
 *
 * CLI（跑完即退，适合绑全局快捷键 / 被脚本调用）
 *   --render "TeX"    渲染给定公式，--out 指定文件（默认 latex.png）
 *   --clipboard       读取剪贴板文本 -> 渲染 -> 把 PNG 写回剪贴板；
 *                     同时给 --out 可再存一份文件。识别不到公式时退出码 3
 *   --inline          强制行内样式
 *   --scale N         渲染倍率，默认 3.0
 *   --color RRGGBB    公式主色
 *   --accent RRGGBB   渐变辅色
 *   --auto-color      按公式自动生成渐变配色
 *   --background C    透明 transparent / auto / white / dark / RRGGBB
 *   --outline RRGGBB  描边色
 *   --outline-width N 描边宽度（像素）
 *   --no-outline      禁用描边
 *   --dark / --light  自动配色与自动背景使用的主题
 */
fun main(args: Array<String>) {
    System.setProperty("awt.useSystemAAFontSettings", "on")
    System.setProperty("swing.aatext", "true")

    argValue(args, "--render")?.let { tex ->
        kotlin.system.exitProcess(runCli(tex, args))
    }
    if (args.any { it.equals("--clipboard", true) }) {
        kotlin.system.exitProcess(runClipboard(args))
    }

    if (GraphicsEnvironment.isHeadless()) {
        System.err.println(
            "latex2image 需要图形环境（当前 headless）。可用 --render / --clipboard 走命令行模式。"
        )
        kotlin.system.exitProcess(2)
    }

    // Windows 原生 LAF 会忽略 JButton 背景色，跨平台 Metal 能正确呈现自定义色块与深色主题。
    runCatching { UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName()) }

    val minimized = args.any { it.equals("--minimized", true) || it == "-m" }
    val noTray = args.any { it.equals("--no-tray", true) }

    SwingUtilities.invokeLater {
        val settings = Settings.load()
        val clipboard = ClipboardHub()
        val state = AppState(settings, LatexRenderer(), clipboard)
        val frame = MainFrame(state)
        val tray = TrayMenu(state, frame)

        // 唯一剪贴板回调：渲染 -> 自动复制 -> 通知 / 唤窗
        state.attach { text ->
            frame.onClipboardText(text)
            if (state.hasResults) {
                tray.notify("LaTeX → 图片", "已渲染 ${state.renders.size} 个公式")
            }
        }

        if (!noTray) tray.install()
        clipboard.start()
        if (!minimized) frame.isVisible = true

        Runtime.getRuntime().addShutdownHook(Thread { clipboard.stop() })
    }
}

private fun argValue(args: Array<String>, name: String): String? {
    val i = args.indexOf(name)
    return if (i >= 0 && i + 1 < args.size) args[i + 1] else null
}

private fun outArg(args: Array<String>): String? = argValue(args, "--out")

private fun scaleArg(args: Array<String>): Float =
    argValue(args, "--scale")?.toFloatOrNull() ?: LatexRenderer.DEFAULT_SCALE

private fun parseColor(raw: String, option: String): Color {
    val s = raw.trim().removePrefix("#")
    val hex = when (s.length) {
        3 -> s.map { "$it$it" }.joinToString("")
        6 -> s
        else -> throw IllegalArgumentException("$option 需要 RRGGBB 或 #RRGGBB 颜色：$raw")
    }
    val value = hex.toIntOrNull(16)
        ?: throw IllegalArgumentException("$option 颜色格式无效：$raw")
    return Color(value and 0xFFFFFF)
}

private fun isDarkCli(args: Array<String>): Boolean = when {
    args.contains("--dark") -> true
    args.contains("--light") -> false
    else -> SystemTheme.isDark()
}

private fun styleForArgs(args: Array<String>, latex: String): LatexRenderer.RenderStyle {
    val dark = isDarkCli(args)
    val autoColor = args.contains("--auto-color")
    val explicitColor = argValue(args, "--color")?.let { parseColor(it, "--color") }
    val accent = argValue(args, "--accent")?.let { parseColor(it, "--accent") }

    val colors = when {
        autoColor -> AutoPalette.forFormula(latex, dark).map { Color(it) }
        accent != null -> listOf(explicitColor ?: Color(0x111111), accent)
        explicitColor != null -> listOf(explicitColor)
        else -> listOf(Color(0x111111))
    }

    val background = when (val value = argValue(args, "--background")?.lowercase()) {
        null, "transparent" -> null
        "auto" -> Color(AutoPalette.backgroundForTheme(dark))
        "white" -> Color.WHITE
        "dark" -> Color(AutoPalette.backgroundForTheme(true))
        else -> parseColor(value, "--background")
    }

    val outlineWidth = argValue(args, "--outline-width")?.toFloatOrNull()
        ?: if (argValue(args, "--outline") != null) 2f else 0f
    val outlineColor = if (args.contains("--no-outline") || outlineWidth <= 0f) {
        null
    } else {
        argValue(args, "--outline")?.let { parseColor(it, "--outline") }
            ?: Color(AutoPalette.autoOutlineForTheme(dark, background?.let { AutoPalette.luminance(it.rgb) }))
    }

    return LatexRenderer.RenderStyle(
        colors = colors,
        background = background,
        outlineColor = outlineColor,
        outlineWidth = outlineWidth.coerceIn(0f, 24f),
    )
}

/** 渲染公式并写文件（失败抛异常）。 */
private fun renderOne(
    renderer: LatexRenderer,
    latex: String,
    display: Boolean,
    scale: Float,
    args: Array<String>,
): LatexRenderer.Rendered = renderer.render(latex, display, scale, styleForArgs(args, latex))

private fun writePng(render: LatexRenderer.Rendered, path: String): File {
    val file = File(path).absoluteFile
    file.parentFile?.mkdirs()
    ImageIO.write(render.image, "png", file)
    return file
}

/** CLI：渲染一条 TeX 到 PNG。 */
private fun runCli(tex: String, args: Array<String>): Int = try {
    val r = renderOne(LatexRenderer(), tex, !args.contains("--inline"), scaleArg(args), args)
    val out = outArg(args) ?: "latex.png"
    val file = writePng(r, out)
    println("OK ${file.absolutePath} ${r.image.width}x${r.image.height}")
    0
} catch (e: Throwable) {
    System.err.println("渲染失败: ${e.message}")
    1
}

/**
 * CLI：剪贴板 -> 图片 -> 剪贴板。
 * 可直接绑到全局快捷键，比常驻 GUI 更省内存。
 */
private fun runClipboard(args: Array<String>): Int {
    val hub = ClipboardHub()
    val text = hub.readText()
    if (text.isNullOrBlank()) {
        System.err.println("剪贴板里没有文本。")
        return 3
    }
    val cands = hub.parse(text)
    if (cands.isEmpty()) {
        System.err.println("剪贴板文本里没识别到 LaTeX。")
        return 3
    }

    val renderer = LatexRenderer()
    val scale = scaleArg(args)
    val out = outArg(args)
    var ok = 0

    cands.forEachIndexed { i, c ->
        try {
            val r = renderOne(renderer, c.latex, c.displayMode && !args.contains("--inline"), scale, args)
            ok++
            // 第一个结果写回剪贴板，之后直接 Ctrl+V 就能发出去
            if (i == 0) hub.copyImage(r)
            if (out != null) {
                val path = if (cands.size == 1) out else numbered(out, i + 1)
                val file = writePng(r, path)
                println("SAVE ${file.absolutePath}")
            }
            println("OK[${i + 1}/${cands.size}] ${c.latex} -> ${r.image.width}x${r.image.height}")
        } catch (e: Throwable) {
            System.err.println("FAIL[${i + 1}] ${c.latex}: ${e.message}")
        }
    }

    if (ok == 0) return 1
    println(if (out != null) "图片已写回剪贴板，并已保存文件" else "图片已写回剪贴板，可直接 Ctrl+V")
    return 0
}

/** "a.png" + 第 2 个 -> "a-2.png" */
private fun numbered(path: String, index: Int): String {
    val f = File(path)
    val dir = f.parentFile ?: File(".")
    return File(dir, "${f.nameWithoutExtension}-$index.${f.extension}").path
}
