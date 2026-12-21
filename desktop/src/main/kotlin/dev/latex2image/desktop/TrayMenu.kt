package dev.latex2image.desktop

import java.awt.CheckboxMenuItem
import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.Image
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.RenderingHints
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.image.BufferedImage
import java.io.File
import javax.swing.SwingUtilities

/**
 * 系统托盘图标 + 右键菜单。
 * 无托盘环境（部分 Linux DE / 全屏游戏）下静默跳过，不影响主窗口。
 */
class TrayMenu(
    private val state: AppState,
    private val frame: MainFrame,
) {

    private var trayIcon: TrayIcon? = null

    val isSupported: Boolean get() = SystemTray.isSupported()

    fun install() {
        if (!isSupported) return
        try {
            val icon = TrayIcon(makeIcon(), "LaTeX → 图片", buildMenu()).apply {
                setImageAutoSize(true)
            }
            // 单击/双击都唤出窗口
            icon.addActionListener { frame.showAndFront() }
            SystemTray.getSystemTray().add(icon)
            trayIcon = icon
        } catch (_: Throwable) {
            // 托盘不可用时忽略
        }
    }

    fun notify(title: String, message: String) {
        if (!state.settings.showNotifications) return
        runCatching { trayIcon?.displayMessage(title, message, TrayIcon.MessageType.NONE) }
    }

    fun remove() {
        trayIcon?.let { runCatching { SystemTray.getSystemTray().remove(it) } }
        trayIcon = null
    }

    private fun buildMenu(): PopupMenu {
        val s = state.settings
        val menu = PopupMenu()

        menu.add(mi("显示 / 隐藏窗口") {
            if (frame.isVisible) frame.hideToTray() else frame.showAndFront()
        })
        menu.add(mi("-") { })
        menu.add(checkbox("监听剪贴板", s.enabled) { on ->
            state.setListening(on)
            frame.syncListeningCheckbox()
        })
        menu.add(checkbox("自动复制图片", s.autoCopyImage) { s.autoCopyImage = it })
        menu.add(checkbox("自动弹出窗口", s.autoShowWindow) { s.autoShowWindow = it })
        menu.add(checkbox("气泡提示", s.showNotifications) { s.showNotifications = it })

        menu.add(mi("-") { })
        menu.add(mi("重新渲染剪贴板内容") {
            if (state.rawText.isNotBlank()) state.handleText(state.rawText)
            frame.showAndFront()
        })
        menu.add(mi("打开图片目录") { openFolder(s.outputDir) })
        menu.add(checkbox("开机自启", AutoStart.isInstalled()) { on ->
            val ok = if (on) AutoStart.install() else AutoStart.uninstall()
            s.startOnBoot = ok
        })

        menu.add(mi("-") { })
        menu.add(mi("退出") { quit() })
        return menu
    }

    private fun quit() {
        remove()
        state.clipboard.stop()
        SwingUtilities.invokeLater {
            frame.dispose()
            System.exit(0)
        }
    }

    private fun mi(label: String, action: () -> Unit): MenuItem =
        if (label == "-") MenuItem("-") else MenuItem(label).apply {
            addActionListener { action() }
        }

    private fun checkbox(label: String, initial: Boolean, onChange: (Boolean) -> Unit): CheckboxMenuItem =
        CheckboxMenuItem(label, initial).apply {
            addItemListener { onChange(state) }
        }

    private fun openFolder(path: String) {
        val dir = File(path)
        if (!dir.exists() && !dir.mkdirs()) return
        val os = System.getProperty("os.name", "").lowercase()
        val cmd = when {
            os.contains("win") -> arrayOf("explorer.exe", dir.absolutePath)
            os.contains("mac") -> arrayOf("open", dir.absolutePath)
            else -> arrayOf("xdg-open", dir.absolutePath)
        }
        runCatching { ProcessBuilder(*cmd).start() }
    }

    /** 程序化生成 16×16 托盘图标，省掉图片资源文件。 */
    private fun makeIcon(): Image {
        val size = 16
        val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val g: Graphics2D = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.paint = GradientPaint(
            0f, 0f, Color(0x2563EB.toInt()),
            size.toFloat(), size.toFloat(), Color(0x7C3AED.toInt()),
        )
        g.fillRoundRect(0, 0, size, size, 5, 5)
        g.color = Color(255, 255, 255, 48)
        g.fillOval(2, 2, 7, 5)
        g.color = Color.WHITE
        g.font = Font(Font.SANS_SERIF, Font.BOLD, 12)
        val fm = g.fontMetrics
        val sym = "∑"
        g.drawString(sym, (size - fm.stringWidth(sym)) / 2, (size + fm.ascent - fm.descent) / 2)
        g.dispose()
        return img
    }
}
