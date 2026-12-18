package dev.latex2image.desktop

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

    runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }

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

/** 渲染公式并写文件（失败抛异常）。 */
private fun renderOne(
    renderer: LatexRenderer,
    latex: String,
    display: Boolean,
    scale: Float,
): LatexRenderer.Rendered = renderer.render(latex, display, scale)

private fun writePng(render: LatexRenderer.Rendered, path: String): File {
    val file = File(path).absoluteFile
    file.parentFile?.mkdirs()
    ImageIO.write(render.image, "png", file)
    return file
}

/** CLI：渲染一条 TeX 到 PNG。 */
private fun runCli(tex: String, args: Array<String>): Int = try {
    val r = renderOne(LatexRenderer(), tex, !args.contains("--inline"), scaleArg(args))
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
            val r = renderOne(renderer, c.latex, c.displayMode && !args.contains("--inline"), scale)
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
