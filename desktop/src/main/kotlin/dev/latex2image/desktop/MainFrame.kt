package dev.latex2image.desktop

import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.dnd.DnDConstants
import java.awt.Font
import java.awt.Frame
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JColorChooser
import javax.swing.JComboBox
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JSlider
import javax.swing.JTextArea
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.WindowConstants

/** 主窗口：渲染结果列表 + 手动输入 + 少量实时设置。 */
class MainFrame(private val state: AppState) : JFrame("LaTeX → 图片") {

    private val resultsPanel = JPanel().apply {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
    }

    private val scroll = JScrollPane(resultsPanel)

    private val statusLabel = JLabel(STATUS_IDLE).apply {
        border = BorderFactory.createEmptyBorder(6, 10, 6, 10)
        foreground = COLOR_MUTED
    }

    private val inputField = JTextArea(2, 50).apply {
        font = Font(Font.MONOSPACED, Font.PLAIN, 13)
        lineWrap = false
    }

    private var listenCheck: JCheckBox? = null

    /** 设置变更后延时重渲染，避免拖滑块时疯狂渲染。 */
    private val rerenderTimer = Timer(250) { state.rerender() }.apply { isRepeats = false }

    private val flashTimer = Timer(2600) {
        statusLabel.foreground = COLOR_MUTED
        refreshStatus()
    }.apply { isRepeats = false }

    init {
        defaultCloseOperation = WindowConstants.DO_NOTHING_ON_CLOSE
        contentPane.layout = BorderLayout()

        add(buildToolbar(), BorderLayout.NORTH)
        add(scroll, BorderLayout.CENTER)

        val bottom = JPanel(BorderLayout())
        bottom.add(buildInputRow(), BorderLayout.CENTER)
        bottom.add(statusLabel, BorderLayout.SOUTH)
        add(bottom, BorderLayout.SOUTH)

        size = Dimension(900, 640)
        minimumSize = Dimension(620, 420)
        setLocationRelativeTo(null)

        // 关闭按钮 = 收进托盘，不退出进程
        addWindowListener(object : WindowAdapter() {
            override fun windowClosing(e: WindowEvent) = hideToTray()
        })

        val listener = java.beans.PropertyChangeListener {
            SwingUtilities.invokeLater { rebuild() }
        }
        state.addListener(AppState.P_RENDERS, listener)
        state.addListener(AppState.P_CANDIDATES, listener)
        state.addListener(AppState.P_ERROR, listener)

        dropTarget = java.awt.dnd.DropTarget(this, DnDConstants.ACTION_COPY, FileDrop(state), true)
        rebuild()
    }

    // ---------- 顶部工具栏 ----------

    private fun buildToolbar(): JPanel {
        val s = state.settings
        val bar = JPanel()
        bar.layout = BoxLayout(bar, BoxLayout.X_AXIS)
        bar.border = BorderFactory.createEmptyBorder(8, 10, 4, 10)

        bar.add(JLabel("缩放 "))
        val scaleLbl = JLabel(fmt(s.scale))
        bar.add(JSlider(JSlider.HORIZONTAL, 10, 60, (s.scale * 10).toInt()).apply {
            preferredSize = Dimension(140, 34)
            maximumSize = Dimension(140, 34)
            addChangeListener {
                val v = value / 10f
                scaleLbl.text = fmt(v)
                s.scale = v
                rerenderTimer.restart()
            }
        })
        bar.add(scaleLbl)
        bar.add(Box.createHorizontalStrut(18))

        bar.add(JLabel("背景 "))
        bar.add(JComboBox(arrayOf("transparent", "white", "dark")).apply {
            selectedItem = s.background
            maximumSize = Dimension(120, 30)
            addActionListener {
                s.background = selectedItem as String
                rerenderTimer.restart()
            }
        })
        bar.add(Box.createHorizontalStrut(18))

        bar.add(JButton("前景色").apply {
            foreground = Color(s.foregroundRgb)
            maximumSize = Dimension(96, 30)
            toolTipText = "选择公式颜色"
            addActionListener {
                val c = JColorChooser.showDialog(this@MainFrame, "前景色", Color(s.foregroundRgb))
                if (c != null) {
                    s.foregroundRgb = c.rgb
                    foreground = c
                    rerenderTimer.restart()
                }
            }
        })
        bar.add(Box.createHorizontalGlue())

        bar.add(JButton("打开图片目录").apply {
            maximumSize = Dimension(120, 30)
            addActionListener { openFolder(s.outputDir) }
        })
        bar.add(Box.createHorizontalStrut(10))

        val check = JCheckBox("监听剪贴板", s.enabled)
        check.addActionListener {
            state.setListening(check.isSelected)
            refreshStatus()
        }
        listenCheck = check
        bar.add(check)
        return bar
    }

    private fun buildInputRow(): JPanel {
        val p = JPanel(BorderLayout())
        p.border = BorderFactory.createEmptyBorder(4, 10, 4, 10)
        p.add(JLabel("手动输入 LaTeX："), BorderLayout.WEST)
        p.add(JScrollPane(inputField), BorderLayout.CENTER)

        val buttons = JPanel()
        buttons.layout = BoxLayout(buttons, BoxLayout.Y_AXIS)
        buttons.border = BorderFactory.createEmptyBorder(0, 8, 0, 0)
        buttons.add(JButton("渲染").apply {
            addActionListener {
                val text = inputField.text
                if (text.isNotBlank()) state.handleText(text)
            }
        })
        buttons.add(Box.createVerticalStrut(4))
        buttons.add(JButton("清空").apply {
            addActionListener {
                inputField.text = ""
                state.handleText("")
            }
        })
        p.add(buttons, BorderLayout.EAST)
        return p
    }

    // ---------- 渲染结果 ----------

    /** 由 AppState.attach 注入的唯一回调；可能在轮询线程被调用。 */
    fun onClipboardText(text: String) {
        val found = state.handleText(text)
        if (!found) return
        if (state.settings.autoCopyImage) {
            state.renders.firstOrNull()?.let { state.clipboard.copyImage(it) }
        }
        SwingUtilities.invokeLater {
            if (state.settings.autoShowWindow) showAndFront()
            flash(
                if (state.settings.autoCopyImage) "图片已复制，可直接 Ctrl+V 发送"
                else "已渲染 ${state.renders.size} 个公式：点「复制图片」或把图片拖进聊天窗口"
            )
        }
    }

    /** 让外部（托盘）同步"监听"复选框状态。 */
    fun syncListeningCheckbox() {
        SwingUtilities.invokeLater {
            listenCheck?.isSelected = state.settings.enabled
            refreshStatus()
        }
    }

    private fun rebuild() {
        resultsPanel.removeAll()
        val cands = state.candidates
        val renders = state.renders

        if (cands.isEmpty()) {
            resultsPanel.add(placeholder())
        } else {
            cands.forEachIndexed { i, c ->
                val pane = PreviewPane(
                    state = state,
                    candidate = c,
                    render = renders.getOrNull(i),
                    onCopyImage = { copyPane(it) },
                    onCopyText = {
                        state.clipboard.copyText(c.latex)
                        flash("已复制 LaTeX 源码")
                    },
                    onSave = { savePane(it) },
                ).apply {
                    maximumSize = Dimension(Int.MAX_VALUE, 280)
                    alignmentX = LEFT_ALIGNMENT
                }
                resultsPanel.add(pane)
                resultsPanel.add(Box.createVerticalStrut(10))
            }
        }
        resultsPanel.revalidate()
        resultsPanel.repaint()
        refreshStatus()
    }

    private fun placeholder(): JPanel {
        val p = JPanel()
        p.layout = BoxLayout(p, BoxLayout.Y_AXIS)
        p.add(JLabel("剪贴板里还没有公式").apply {
            font = font.deriveFont(15f)
            foreground = COLOR_MUTED
            alignmentX = CENTER_ALIGNMENT
        })
        p.add(Box.createVerticalStrut(10))
        p.add(JLabel(HINT_HTML).apply { alignmentX = CENTER_ALIGNMENT })
        p.add(Box.createVerticalStrut(40))
        return p
    }

    private fun copyPane(pane: PreviewPane) {
        val img = pane.image ?: run {
            flash("当前项没有可复制的图片")
            return
        }
        val rendered = state.renders.firstOrNull { it.image === img } ?: return
        if (state.clipboard.copyImage(rendered)) {
            flash("图片已复制，可直接 Ctrl+V（也可把图片拖进微信/QQ）")
        } else {
            flash("复制失败：剪贴板被其他程序占用")
        }
    }

    private fun savePane(pane: PreviewPane) {
        val rendered = state.renders.firstOrNull { it.image === pane.image } ?: return
        val target = File(state.settings.outputDir, Export.suggestName(rendered))
        if (pane.writePng(target)) flash("已保存 ${target.absolutePath}")
        else flash("保存失败：${target.absolutePath}")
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

    // ---------- 状态栏 / 窗口 ----------

    private fun flash(msg: String) {
        statusLabel.text = " $msg"
        statusLabel.foreground = COLOR_OK
        flashTimer.restart()
    }

    private fun refreshStatus() {
        statusLabel.text = when {
            state.lastError != null -> " 渲染失败：${state.lastError}"
            state.renders.isNotEmpty() -> " 已渲染 ${state.renders.size} 个公式" +
                if (state.isListening) " · 监听中" else " · 监听已暂停"
            state.isListening -> STATUS_IDLE
            else -> " 监听已暂停：勾选「监听剪贴板」开始"
        }
        if (state.lastError == null) statusLabel.foreground = COLOR_MUTED
    }

    fun hideToTray() {
        isVisible = false
    }

    fun showAndFront() {
        isVisible = true
        extendedState = extendedState and Frame.ICONIFIED.inv()
        toFront()
        requestFocus()
    }

    private fun fmt(v: Float) = String.format("%.1fx", v)

    private companion object {
        val COLOR_MUTED = Color(0x555555)
        val COLOR_OK = Color(0x1A7F37)
        const val STATUS_IDLE = " 监听中，等待包含 LaTeX 的复制操作…"
        const val HINT_HTML =
            "<html><div style='color:#888;font-size:12px;text-align:center'>" +
                "复制包含 <b>\$…\$</b>、<b>\$\$…\$\$</b>、<b>\\(…\\)</b>、<b>\\[…\\]</b> 的文本，<br>" +
                "或裸命令如 <b>\\frac{1}{2}</b>，这里会出现可复制、可拖拽的图片。" +
                "</div></html>"
    }
}
