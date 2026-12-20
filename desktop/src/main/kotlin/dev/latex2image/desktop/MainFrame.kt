package dev.latex2image.desktop

import dev.latex2image.core.AutoPalette
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Container
import java.awt.Dimension
import java.awt.Font
import java.awt.Frame
import java.awt.dnd.DnDConstants
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.DefaultListCellRenderer
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JColorChooser
import javax.swing.JComboBox
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JList
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JSlider
import javax.swing.JTextArea
import javax.swing.JViewport
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.UIManager
import javax.swing.WindowConstants

/** 主窗口：渲染结果列表 + 手动输入 + 主题/颜色/描边实时设置。 */
class MainFrame(private val state: AppState) : JFrame("LaTeX → 图片") {

    private val resultsPanel = JPanel().apply {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        border = BorderFactory.createEmptyBorder(10, 10, 10, 10)
    }

    private val scroll = JScrollPane(resultsPanel)

    private val statusLabel = JLabel(STATUS_IDLE).apply {
        border = BorderFactory.createEmptyBorder(6, 10, 6, 10)
    }

    private val inputField = JTextArea(2, 50).apply {
        font = Font(Font.MONOSPACED, Font.PLAIN, 13)
        lineWrap = false
    }

    private var toolbarRoot: JPanel? = null
    private var listenCheck: JCheckBox? = null
    private var themeCombo: JComboBox<String>? = null
    private var backgroundCombo: JComboBox<String>? = null
    private var autoColorCheck: JCheckBox? = null
    private var outlineCheck: JCheckBox? = null
    private var outlineSlider: JSlider? = null
    private var outlineWidthLabel: JLabel? = null
    private var foregroundButton: JButton? = null
    private var accentButton: JButton? = null
    private var outlineButton: JButton? = null
    private var backgroundButton: JButton? = null

    private var updatingControls = false

    /** 设置变更后延时重渲染，避免拖滑块时疯狂渲染。 */
    private val rerenderTimer = Timer(250) { state.rerender() }.apply { isRepeats = false }

    private val flashTimer = Timer(2600) {
        statusLabel.foreground = UiTheme.current().muted
        refreshStatus()
    }.apply { isRepeats = false }

    /** 后台线程读取 Windows 深色模式设置，避免阻塞 Swing 事件线程。 */
    private val themeExecutor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "system-theme").apply { isDaemon = true }
    }

    init {
        UiTheme.setActiveDark(UiTheme.resolve(state.settings.themeMode))
        defaultCloseOperation = WindowConstants.DO_NOTHING_ON_CLOSE
        contentPane.layout = BorderLayout()

        toolbarRoot = buildToolbar()
        add(toolbarRoot, BorderLayout.NORTH)
        add(scroll, BorderLayout.CENTER)

        val bottom = JPanel(BorderLayout())
        bottom.add(buildInputRow(), BorderLayout.CENTER)
        bottom.add(statusLabel, BorderLayout.SOUTH)
        add(bottom, BorderLayout.SOUTH)

        size = Dimension(1160, 720)
        minimumSize = Dimension(880, 540)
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
        themeExecutor.scheduleWithFixedDelay({ checkSystemTheme() }, 0, 3, TimeUnit.SECONDS)
        applyTheme()
        rebuild()
    }

    // ---------- 顶部工具栏 ----------

    private fun buildToolbar(): JPanel {
        val s = state.settings
        val theme = UiTheme.current()
        val root = JPanel()
        root.layout = BoxLayout(root, BoxLayout.Y_AXIS)
        root.background = theme.panel
        root.border = BorderFactory.createEmptyBorder(8, 10, 4, 10)

        // 第一行：主题、缩放、背景、目录、监听
        val row1 = JPanel()
        row1.layout = BoxLayout(row1, BoxLayout.X_AXIS)
        row1.background = theme.panel
        row1.alignmentX = LEFT_ALIGNMENT
        row1.maximumSize = Dimension(Int.MAX_VALUE, 40)

        row1.add(JLabel("主题 "))
        val themeIndex = THEME_MODES.indexOf(s.themeMode).let { if (it < 0) 0 else it }
        themeCombo = JComboBox(THEME_LABELS).apply {
            selectedIndex = themeIndex
            maximumSize = Dimension(170, 30)
            toolTipText = "自动模式会跟随 Windows 应用深浅色设置"
            addActionListener {
                if (updatingControls) return@addActionListener
                s.themeMode = THEME_MODES[selectedIndex]
                UiTheme.updateSystemDark(SystemTheme.isDark())
                if (UiTheme.setActiveDark(UiTheme.resolve(s.themeMode))) applyThemeChange()
            }
        }
        row1.add(themeCombo)
        row1.add(Box.createHorizontalStrut(18))

        row1.add(JLabel("缩放 "))
        val scaleLbl = JLabel(fmt(s.scale))
        row1.add(JSlider(JSlider.HORIZONTAL, 10, 60, (s.scale * 10).toInt()).apply {
            preferredSize = Dimension(130, 34)
            maximumSize = Dimension(130, 34)
            addChangeListener {
                val v = value / 10f
                scaleLbl.text = fmt(v)
                s.scale = v
                rerenderTimer.restart()
            }
        })
        row1.add(scaleLbl)
        row1.add(Box.createHorizontalStrut(18))

        row1.add(JLabel("背景 "))
        val bgIndex = BACKGROUND_MODES.indexOf(s.background).let { if (it < 0) 0 else it }
        backgroundCombo = JComboBox(BACKGROUND_LABELS).apply {
            selectedIndex = bgIndex
            maximumSize = Dimension(170, 30)
            addActionListener {
                if (updatingControls) return@addActionListener
                s.background = BACKGROUND_MODES[selectedIndex]
                refreshColorButtons()
                rerenderTimer.restart()
            }
        }
        row1.add(backgroundCombo)

        row1.add(Box.createHorizontalGlue())
        row1.add(JButton("打开图片目录").apply {
            maximumSize = Dimension(120, 30)
            addActionListener { openFolder(s.outputDir) }
        })
        row1.add(Box.createHorizontalStrut(10))

        val check = JCheckBox("监听剪贴板", s.enabled)
        check.isOpaque = true
        check.addActionListener {
            state.setListening(check.isSelected)
            refreshStatus()
        }
        listenCheck = check
        row1.add(check)
        root.add(row1)

        // 第二行：自动上色、描边与颜色
        val row2 = JPanel()
        row2.layout = BoxLayout(row2, BoxLayout.X_AXIS)
        row2.background = theme.panel
        row2.alignmentX = LEFT_ALIGNMENT
        row2.maximumSize = Dimension(Int.MAX_VALUE, 40)
        row2.border = BorderFactory.createEmptyBorder(4, 0, 0, 0)

        autoColorCheck = JCheckBox("自动上色", s.autoColor).apply {
            isOpaque = true
            toolTipText = "按公式生成稳定的三色渐变；点击主色/辅色会自动关闭"
            addActionListener {
                s.autoColor = isSelected
                refreshColorButtons()
                rerenderTimer.restart()
            }
        }
        row2.add(autoColorCheck)
        row2.add(Box.createHorizontalStrut(14))

        outlineCheck = JCheckBox("描边", s.outlineEnabled).apply {
            isOpaque = true
            addActionListener {
                s.outlineEnabled = isSelected
                outlineSlider?.isEnabled = isSelected
                refreshColorButtons()
                rerenderTimer.restart()
            }
        }
        row2.add(outlineCheck)
        outlineWidthLabel = JLabel("${s.outlineWidth.coerceIn(1, 8)}px")
        outlineSlider = JSlider(JSlider.HORIZONTAL, 1, 8, s.outlineWidth.coerceIn(1, 8)).apply {
            preferredSize = Dimension(100, 34)
            maximumSize = Dimension(100, 34)
            isEnabled = s.outlineEnabled
            addChangeListener {
                val v = value
                s.outlineWidth = v
                outlineWidthLabel?.text = "${v}px"
                refreshColorButtons()
                rerenderTimer.restart()
            }
        }
        row2.add(outlineSlider)
        row2.add(outlineWidthLabel)
        row2.add(Box.createHorizontalStrut(14))

        foregroundButton = colorButton("主色") { chooseFillColor(false) }
        accentButton = colorButton("辅色") { chooseFillColor(true) }
        outlineButton = colorButton("描边色") { chooseOutlineColor() }
        backgroundButton = colorButton("背景色") { chooseBackgroundColor() }
        row2.add(foregroundButton)
        row2.add(Box.createHorizontalStrut(6))
        row2.add(accentButton)
        row2.add(Box.createHorizontalStrut(6))
        row2.add(outlineButton)
        row2.add(Box.createHorizontalStrut(6))
        row2.add(backgroundButton)
        row2.add(Box.createHorizontalGlue())
        root.add(row2)

        return root
    }

    private fun colorButton(text: String, action: () -> Unit): JButton =
        JButton(text).apply {
            maximumSize = Dimension(104, 30)
            preferredSize = Dimension(104, 30)
            isFocusPainted = false
            addActionListener { action() }
        }

    private fun chooseFillColor(accent: Boolean) {
        val s = state.settings
        val current = Color(if (accent) s.accentRgb else s.foregroundRgb)
        val chosen = JColorChooser.showDialog(
            this,
            if (accent) "选择渐变辅色" else "选择公式主色",
            current,
        ) ?: return
        s.autoColor = false
        autoColorCheck?.isSelected = false
        if (accent) s.accentRgb = chosen.rgb else s.foregroundRgb = chosen.rgb
        refreshColorButtons()
        rerenderTimer.restart()
    }

    private fun chooseOutlineColor() {
        val s = state.settings
        val options = arrayOf("自动对比色", "自定义颜色…", "取消")
        val choice = JOptionPane.showOptionDialog(
            this,
            "自动模式会根据背景明暗选择深色或浅色描边。",
            "描边颜色",
            JOptionPane.DEFAULT_OPTION,
            JOptionPane.PLAIN_MESSAGE,
            null,
            options,
            options[0],
        )
        when (choice) {
            0 -> {
                s.outlineAuto = true
                enableOutline()
                refreshColorButtons()
                rerenderTimer.restart()
            }
            1 -> {
                val current = if (s.outlineAuto) autoOutlineColor() else Color(s.outlineRgb)
                val chosen = JColorChooser.showDialog(this, "选择自定义描边色", current) ?: return
                s.outlineAuto = false
                s.outlineRgb = chosen.rgb
                enableOutline()
                refreshColorButtons()
                rerenderTimer.restart()
            }
        }
    }

    private fun enableOutline() {
        val s = state.settings
        if (!s.outlineEnabled) {
            s.outlineEnabled = true
            outlineCheck?.isSelected = true
            outlineSlider?.isEnabled = true
        }
        if (s.outlineWidth <= 0) {
            s.outlineWidth = 2
            outlineSlider?.value = 2
        }
    }

    private fun chooseBackgroundColor() {
        val s = state.settings
        val chosen = JColorChooser.showDialog(this, "选择自定义背景色", Color(s.backgroundRgb)) ?: return
        s.backgroundRgb = chosen.rgb
        s.background = "custom"
        updatingControls = true
        backgroundCombo?.selectedIndex = BACKGROUND_MODES.indexOf("custom")
        updatingControls = false
        refreshColorButtons()
        rerenderTimer.restart()
    }

    private fun refreshColorButtons() {
        val s = state.settings
        val theme = UiTheme.current()
        val formula = state.candidates.firstOrNull()?.latex ?: "LaTeX"
        val autoDark = currentBackground()?.let { AutoPalette.luminance(it.rgb) < 0.5 } ?: theme.dark
        val auto = AutoPalette.forFormula(formula, autoDark).map { Color(it) }

        if (s.autoColor) {
            paintColorButton(foregroundButton, auto[0], "主色·自动")
            paintColorButton(accentButton, auto.last(), "辅色·自动")
        } else {
            paintColorButton(foregroundButton, Color(s.foregroundRgb), "主色")
            paintColorButton(accentButton, Color(s.accentRgb), "辅色")
        }

        val outlineColor = when {
            !s.outlineEnabled || s.outlineWidth <= 0 -> theme.muted
            s.outlineAuto -> autoOutlineColor()
            else -> Color(s.outlineRgb)
        }
        paintColorButton(outlineButton, outlineColor, if (s.outlineAuto) "描边·自动" else "描边")

        val bgColor = when (s.background) {
            "transparent" -> theme.canvas
            "white" -> Color.WHITE
            "dark" -> Color(AutoPalette.backgroundForTheme(true))
            "custom" -> Color(s.backgroundRgb)
            else -> Color(AutoPalette.backgroundForTheme(theme.dark))
        }
        paintColorButton(
            backgroundButton,
            bgColor,
            if (s.background == "transparent") "背景·透明" else "背景",
        )
    }

    private fun paintColorButton(button: JButton?, color: Color?, label: String) {
        val b = button ?: return
        val c = color ?: UiTheme.current().canvas
        val lum = AutoPalette.luminance(c.rgb)
        b.text = label
        b.background = c
        b.foreground = if (lum > 0.58) Color(0xFF0F172A.toInt()) else Color.WHITE
        b.isOpaque = true
        b.isContentAreaFilled = true
        b.isBorderPainted = true
        b.border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(UiTheme.current().border),
            BorderFactory.createEmptyBorder(3, 8, 3, 8),
        )
    }

    private fun autoOutlineColor(): Color {
        val bgLum = currentBackground()?.let { AutoPalette.luminance(it.rgb) }
        return Color(AutoPalette.autoOutlineForTheme(UiTheme.current().dark, bgLum))
    }

    private fun currentBackground(): Color? {
        val s = state.settings
        val dark = UiTheme.current().dark
        return when (s.background) {
            "transparent" -> null
            "white" -> Color.WHITE
            "dark" -> Color(AutoPalette.backgroundForTheme(true))
            "custom" -> Color(s.backgroundRgb)
            else -> Color(AutoPalette.backgroundForTheme(dark))
        }
    }

    private fun buildInputRow(): JPanel {
        val theme = UiTheme.current()
        val p = JPanel(BorderLayout())
        p.background = theme.panel
        p.border = BorderFactory.createEmptyBorder(4, 10, 4, 10)
        p.add(JLabel("手动输入 LaTeX："), BorderLayout.WEST)
        p.add(JScrollPane(inputField), BorderLayout.CENTER)

        val buttons = JPanel()
        buttons.layout = BoxLayout(buttons, BoxLayout.Y_AXIS)
        buttons.background = theme.panel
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

    // ---------- 主题应用 ----------

    private fun checkSystemTheme() {
        val dark = SystemTheme.isDark()
        SwingUtilities.invokeLater {
            UiTheme.updateSystemDark(dark)
            if (state.settings.themeMode == "auto" &&
                UiTheme.setActiveDark(UiTheme.resolve("auto"))
            ) {
                applyThemeChange()
            }
        }
    }

    private fun applyThemeChange() {
        applyTheme()
        state.rerender()
        rebuild()
    }

    private fun applyTheme() {
        val theme = UiTheme.current()
        // 同时更新 UIManager，让之后打开的颜色选择器 / 选项对话框也使用当前主题。
        UIManager.put("Panel.background", theme.panel)
        UIManager.put("OptionPane.background", theme.panel)
        UIManager.put("OptionPane.messageForeground", theme.text)
        UIManager.put("Label.foreground", theme.text)
        UIManager.put("Button.background", theme.surface)
        UIManager.put("Button.foreground", theme.text)
        UIManager.put("CheckBox.background", theme.panel)
        UIManager.put("CheckBox.foreground", theme.text)
        UIManager.put("ComboBox.background", theme.input)
        UIManager.put("ComboBox.foreground", theme.text)
        UIManager.put("TextArea.background", theme.input)
        UIManager.put("TextArea.foreground", theme.text)
        UIManager.put("List.background", theme.input)
        UIManager.put("List.foreground", theme.text)
        applyThemeRecursive(contentPane, theme)
        contentPane.background = theme.background
        toolbarRoot?.background = theme.panel
        resultsPanel.background = theme.panel
        scroll.background = theme.panel
        scroll.viewport.background = theme.panel
        scroll.border = BorderFactory.createLineBorder(theme.border)
        statusLabel.foreground = if (state.lastError != null) theme.danger else theme.muted
        refreshColorButtons()
        repaint()
    }

    private fun applyThemeRecursive(component: Component, theme: UiTheme) {
        when (component) {
            is JScrollPane -> {
                component.background = theme.panel
                component.viewport.background = theme.panel
                component.border = BorderFactory.createLineBorder(theme.border)
            }
            is JViewport -> component.background = theme.panel
            is JTextArea -> {
                component.background = theme.input
                component.foreground = theme.text
                component.caretColor = theme.text
                component.selectionColor = theme.accent
                component.border = BorderFactory.createEmptyBorder(4, 6, 4, 6)
            }
            is JComboBox<*> -> {
                @Suppress("UNCHECKED_CAST")
                styleCombo(component as JComboBox<String>, theme)
            }
            is JCheckBox -> {
                component.background = theme.panel
                component.foreground = theme.text
                component.isOpaque = true
            }
            is JButton -> {
                component.background = theme.surface
                component.foreground = theme.text
                component.isOpaque = true
                component.isFocusPainted = false
                component.border = BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(theme.border),
                    BorderFactory.createEmptyBorder(3, 8, 3, 8),
                )
            }
            is JLabel -> component.foreground = theme.text
            is JSlider -> {
                component.background = theme.panel
                component.foreground = theme.text
            }
            is JPanel -> component.background = theme.panel
        }
        if (component is Container) {
            component.components.forEach { applyThemeRecursive(it, theme) }
        }
    }

    private fun styleCombo(combo: JComboBox<String>, theme: UiTheme) {
        combo.background = theme.input
        combo.foreground = theme.text
        combo.border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(theme.border),
            BorderFactory.createEmptyBorder(2, 4, 2, 4),
        )
        combo.renderer = object : DefaultListCellRenderer() {
            override fun getListCellRendererComponent(
                list: JList<*>?,
                value: Any?,
                index: Int,
                isSelected: Boolean,
                cellHasFocus: Boolean,
            ): Component {
                val c = super.getListCellRendererComponent(
                    list, value, index, isSelected, cellHasFocus
                ) as JLabel
                c.background = if (isSelected) theme.accent else theme.input
                c.foreground = if (isSelected) Color.WHITE else theme.text
                return c
            }
        }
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
        val theme = UiTheme.current()
        resultsPanel.background = theme.panel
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
        val theme = UiTheme.current()
        val p = JPanel()
        p.layout = BoxLayout(p, BoxLayout.Y_AXIS)
        p.background = theme.panel
        p.add(JLabel("剪贴板里还没有公式").apply {
            font = font.deriveFont(15f)
            foreground = theme.muted
            alignmentX = CENTER_ALIGNMENT
        })
        p.add(Box.createVerticalStrut(10))
        p.add(JLabel(hintHtml(theme)).apply {
            foreground = theme.muted
            alignmentX = CENTER_ALIGNMENT
        })
        p.add(Box.createVerticalStrut(40))
        return p
    }

    private fun hintHtml(theme: UiTheme): String =
        "<html><div style='color:${theme.mutedHtml()};font-size:12px;text-align:center'>" +
            "复制包含 <b>\$…\$</b>、<b>\$\$…\$\$</b>、<b>\\(…\\)</b>、<b>\\[…\\]</b> 的文本，<br>" +
            "或裸命令如 <b>\\frac{1}{2}</b>，这里会出现可复制、可拖拽的图片。" +
            "</div></html>"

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
        statusLabel.foreground = UiTheme.current().ok
        flashTimer.restart()
    }

    private fun refreshStatus() {
        val theme = UiTheme.current()
        statusLabel.text = when {
            state.lastError != null -> " 渲染失败：${state.lastError}"
            state.renders.isNotEmpty() -> " 已渲染 ${state.renders.size} 个公式" +
                if (state.isListening) " · 监听中" else " · 监听已暂停"
            state.isListening -> STATUS_IDLE
            else -> " 监听已暂停：勾选「监听剪贴板」开始"
        }
        statusLabel.foreground = if (state.lastError != null) theme.danger else theme.muted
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
        const val STATUS_IDLE = " 监听中，等待包含 LaTeX 的复制操作…"
        val THEME_MODES = arrayOf("auto", "light", "dark")
        val THEME_LABELS = arrayOf("自动（跟随系统）", "浅色", "深色")
        val BACKGROUND_MODES = arrayOf("auto", "transparent", "white", "dark", "custom")
        val BACKGROUND_LABELS = arrayOf("自动（跟随深色模式）", "透明", "白色", "深色", "自定义")
    }
}
