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
import java.awt.event.ActionEvent
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.swing.AbstractAction
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.DefaultListCellRenderer
import javax.swing.JButton
import javax.swing.JColorChooser
import javax.swing.JComboBox
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JList
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.JViewport
import javax.swing.KeyStroke
import javax.swing.ScrollPaneConstants
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.UIManager
import javax.swing.WindowConstants

/** 主窗口：品牌头部 + 样式面板 + 画廊结果 + 输入工作台。 */
class MainFrame(private val state: AppState) : JFrame("LaTeX → 图片") {

    private val resultsPanel = VerticalScrollPanel().apply {
        background = UiTheme.current().background
        border = BorderFactory.createEmptyBorder(4, 22, 14, 22)
    }

    private val scroll = JScrollPane(resultsPanel)

    private val statusLabel = JLabel(STATUS_IDLE).apply {
        font = Font(Font.SANS_SERIF, Font.PLAIN, 12)
        icon = StatusDotIcon()
        iconTextGap = 8
        border = BorderFactory.createEmptyBorder(5, 10, 5, 10)
        isOpaque = false
    }

    private val inputField = JTextArea(2, 50).apply {
        font = Font(Font.MONOSPACED, Font.PLAIN, 13)
        lineWrap = false
        border = BorderFactory.createEmptyBorder(8, 10, 8, 10)
    }

    private var topRoot: JPanel? = null
    private var bottomRoot: JPanel? = null
    private var toolbarRoot: RoundedPanel? = null
    private var inputScroll: JScrollPane? = null
    private var statusPill: RoundedPanel? = null

    private var listenCheck: TogglePill? = null
    private var themeCombo: SoftComboBox<String>? = null
    private var backgroundCombo: SoftComboBox<String>? = null
    private var autoColorCheck: TogglePill? = null
    private var outlineCheck: TogglePill? = null
    private var outlineSlider: AccentSlider? = null
    private var outlineWidthLabel: JLabel? = null
    private var foregroundButton: SoftButton? = null
    private var accentButton: SoftButton? = null
    private var outlineButton: SoftButton? = null
    private var backgroundButton: SoftButton? = null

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
        contentPane.background = UiTheme.current().background

        val top = JPanel(BorderLayout()).apply {
            isOpaque = false
            border = BorderFactory.createEmptyBorder(14, 22, 8, 22)
        }
        toolbarRoot = buildToolbar()
        top.add(BrandHeader(), BorderLayout.NORTH)
        top.add(toolbarRoot, BorderLayout.CENTER)
        topRoot = top
        add(top, BorderLayout.NORTH)

        styleScrollPane(scroll)
        scroll.viewport.background = UiTheme.current().background
        add(scroll, BorderLayout.CENTER)

        val bottom = JPanel(BorderLayout()).apply {
            isOpaque = false
            border = BorderFactory.createEmptyBorder(0, 22, 14, 22)
        }
        bottom.add(buildInputCard(), BorderLayout.CENTER)
        statusPill = RoundedPanel(11, SurfaceKind.SURFACE, outlined = false).apply {
            add(statusLabel, BorderLayout.CENTER)
        }
        val statusWrap = JPanel(BorderLayout()).apply {
            isOpaque = false
            border = BorderFactory.createEmptyBorder(8, 2, 0, 2)
        }
        statusWrap.add(statusPill, BorderLayout.CENTER)
        bottom.add(statusWrap, BorderLayout.SOUTH)
        bottomRoot = bottom
        add(bottom, BorderLayout.SOUTH)

        size = Dimension(1240, 840)
        minimumSize = Dimension(1000, 660)
        setLocationRelativeTo(null)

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
        installInputShortcut()
        applyTheme()
        rebuild()
    }

    // ---------- 顶部工具栏 ----------

    private fun rowLabel(text: String): MetaLabel = MetaLabel(text).apply {
        font = Font(Font.SANS_SERIF, Font.BOLD, 11)
    }

    private fun buildToolbar(): RoundedPanel {
        val s = state.settings
        val root = RoundedPanel(20, SurfaceKind.PANEL, outlined = true).apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = BorderFactory.createEmptyBorder(10, 14, 10, 14)
        }

        val row1 = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.X_AXIS)
            isOpaque = false
            alignmentX = LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, 34)
        }
        row1.add(rowLabel("主题"))
        row1.add(Box.createHorizontalStrut(8))
        val themeIndex = THEME_MODES.indexOf(s.themeMode).let { if (it < 0) 0 else it }
        themeCombo = SoftComboBox(THEME_LABELS).apply {
            selectedIndex = themeIndex
            preferredSize = Dimension(158, 32)
            maximumSize = Dimension(158, 32)
            toolTipText = "自动模式会跟随 Windows 应用深浅色设置"
            addActionListener {
                if (updatingControls) return@addActionListener
                s.themeMode = THEME_MODES[selectedIndex]
                UiTheme.updateSystemDark(SystemTheme.isDark())
                if (UiTheme.setActiveDark(UiTheme.resolve(s.themeMode))) applyThemeChange()
            }
        }
        row1.add(themeCombo)
        row1.add(Box.createHorizontalStrut(14))

        row1.add(rowLabel("缩放"))
        row1.add(Box.createHorizontalStrut(8))
        val scaleLabel = JLabel(fmt(s.scale)).apply {
            preferredSize = Dimension(40, 30)
            maximumSize = Dimension(40, 30)
            font = Font(Font.SANS_SERIF, Font.BOLD, 12)
        }
        row1.add(AccentSlider(10, 60, (s.scale * 10).toInt()).apply {
            preferredSize = Dimension(126, 30)
            maximumSize = Dimension(126, 30)
            addChangeListener {
                val v = value / 10f
                scaleLabel.text = fmt(v)
                s.scale = v
                rerenderTimer.restart()
            }
        })
        row1.add(scaleLabel)
        row1.add(Box.createHorizontalStrut(14))

        row1.add(rowLabel("背景"))
        row1.add(Box.createHorizontalStrut(8))
        val bgIndex = BACKGROUND_MODES.indexOf(s.background).let { if (it < 0) 0 else it }
        backgroundCombo = SoftComboBox(BACKGROUND_LABELS).apply {
            selectedIndex = bgIndex
            preferredSize = Dimension(176, 32)
            maximumSize = Dimension(176, 32)
            addActionListener {
                if (updatingControls) return@addActionListener
                s.background = BACKGROUND_MODES[selectedIndex]
                refreshColorButtons()
                rerenderTimer.restart()
            }
        }
        row1.add(backgroundCombo)

        row1.add(Box.createHorizontalGlue())
        row1.add(SoftButton("打开目录", ButtonVariant.SECONDARY) { openFolder(s.outputDir) }.apply {
            preferredSize = Dimension(92, 32)
            maximumSize = Dimension(92, 32)
        })
        row1.add(Box.createHorizontalStrut(8))
        listenCheck = TogglePill("监听剪贴板", s.enabled).apply {
            addActionListener {
                state.setListening(isSelected)
                refreshStatus()
            }
        }
        row1.add(listenCheck)
        root.add(row1)
        root.add(Box.createVerticalStrut(6))

        val row2 = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.X_AXIS)
            isOpaque = false
            alignmentX = LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, 34)
        }
        row2.add(rowLabel("样式"))
        row2.add(Box.createHorizontalStrut(8))
        autoColorCheck = TogglePill("自动上色", s.autoColor).apply {
            toolTipText = "按公式生成稳定的三色渐变；点击主色/辅色会自动关闭"
            addActionListener {
                s.autoColor = isSelected
                refreshColorButtons()
                rerenderTimer.restart()
            }
        }
        row2.add(autoColorCheck)
        row2.add(Box.createHorizontalStrut(8))

        outlineCheck = TogglePill("描边", s.outlineEnabled).apply {
            addActionListener {
                s.outlineEnabled = isSelected
                outlineSlider?.isEnabled = isSelected
                refreshColorButtons()
                rerenderTimer.restart()
            }
        }
        row2.add(outlineCheck)
        row2.add(Box.createHorizontalStrut(8))
        outlineWidthLabel = JLabel("${s.outlineWidth.coerceIn(1, 8)} px").apply {
            preferredSize = Dimension(38, 30)
            maximumSize = Dimension(38, 30)
            horizontalAlignment = JLabel.RIGHT
            font = Font(Font.SANS_SERIF, Font.BOLD, 11)
        }
        outlineSlider = AccentSlider(1, 8, s.outlineWidth.coerceIn(1, 8)).apply {
            preferredSize = Dimension(96, 30)
            maximumSize = Dimension(96, 30)
            isEnabled = s.outlineEnabled
            addChangeListener {
                val v = value
                s.outlineWidth = v
                outlineWidthLabel?.text = "$v px"
                refreshColorButtons()
                rerenderTimer.restart()
            }
        }
        row2.add(outlineSlider)
        row2.add(outlineWidthLabel)
        row2.add(Box.createHorizontalStrut(14))

        foregroundButton = SoftButton("主色", ButtonVariant.SECONDARY) { chooseFillColor(false) }
        accentButton = SoftButton("辅色", ButtonVariant.SECONDARY) { chooseFillColor(true) }
        outlineButton = SoftButton("描边色", ButtonVariant.SECONDARY) { chooseOutlineColor() }
        backgroundButton = SoftButton("背景色", ButtonVariant.SECONDARY) { chooseBackgroundColor() }
        listOf(foregroundButton, accentButton, outlineButton, backgroundButton).forEachIndexed { index, button ->
            button?.preferredSize = Dimension(96, 32)
            button?.maximumSize = Dimension(96, 32)
            button?.border = BorderFactory.createEmptyBorder(6, 8, 6, 8)
            if (index > 0) row2.add(Box.createHorizontalStrut(6))
            row2.add(button)
        }
        row2.add(Box.createHorizontalGlue())
        root.add(row2)
        return root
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

    private fun paintColorButton(button: SoftButton?, color: Color?, label: String) {
        val b = button ?: return
        val c = color ?: UiTheme.current().canvas
        val lum = AutoPalette.luminance(c.rgb)
        val textColor = if (lum > 0.58) Color(0xFF0F172A.toInt()) else Color.WHITE
        val stroke = if (lum > 0.58) Color(15, 23, 42, 42) else Color(255, 255, 255, 56)
        b.text = label
        b.setSwatch(c, textColor, stroke)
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

    // ---------- 输入工作台 ----------

    private fun buildInputCard(): RoundedPanel {
        val theme = UiTheme.current()
        val card = RoundedPanel(20, SurfaceKind.PANEL, outlined = true).apply {
            border = BorderFactory.createEmptyBorder(12, 14, 12, 14)
        }
        val header = JPanel(BorderLayout()).apply { isOpaque = false }
        header.add(JLabel("手动输入 LaTeX").apply {
            font = Font(Font.SANS_SERIF, Font.BOLD, 13)
            foreground = theme.text
        }, BorderLayout.WEST)
        header.add(MetaLabel("Ctrl + Enter 快速渲染").apply {
            font = Font(Font.SANS_SERIF, Font.PLAIN, 11)
        }, BorderLayout.EAST)
        card.add(header, BorderLayout.NORTH)

        val body = JPanel(BorderLayout(10, 0)).apply {
            isOpaque = false
            border = BorderFactory.createEmptyBorder(8, 0, 0, 0)
        }
        val inputWrap = RoundedPanel(14, SurfaceKind.INPUT, outlined = true).apply {
            border = BorderFactory.createEmptyBorder(2, 2, 2, 2)
        }
        inputField.background = theme.input
        inputField.foreground = theme.text
        inputField.caretColor = theme.text
        val fieldScroll = JScrollPane(inputField).apply {
            border = BorderFactory.createEmptyBorder()
            isOpaque = false
            viewport.background = theme.input
            horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
            verticalScrollBarPolicy = ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED
            verticalScrollBar.ui = SoftScrollBarUI()
            verticalScrollBar.unitIncrement = 18
            preferredSize = Dimension(520, 58)
        }
        inputScroll = fieldScroll
        inputWrap.add(fieldScroll, BorderLayout.CENTER)

        val actions = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.X_AXIS)
            isOpaque = false
            border = BorderFactory.createEmptyBorder(0, 2, 0, 0)
        }
        actions.add(SoftButton("渲染", ButtonVariant.PRIMARY) {
            val text = inputField.text
            if (text.isNotBlank()) state.handleText(text)
        }.apply {
            preferredSize = Dimension(88, 40)
            maximumSize = Dimension(88, 40)
        })
        actions.add(Box.createHorizontalStrut(6))
        actions.add(SoftButton("清空", ButtonVariant.SECONDARY) {
            inputField.text = ""
            state.handleText("")
        }.apply {
            preferredSize = Dimension(68, 40)
            maximumSize = Dimension(68, 40)
        })
        body.add(inputWrap, BorderLayout.CENTER)
        body.add(actions, BorderLayout.EAST)
        card.add(body, BorderLayout.CENTER)
        return card
    }

    private fun installInputShortcut() {
        inputField.inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK), "render-latex")
        inputField.actionMap.put("render-latex", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent?) {
                val text = inputField.text
                if (text.isNotBlank()) state.handleText(text)
            }
        })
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
        UIManager.put("ComboBox.selectionBackground", theme.accent)
        UIManager.put("ComboBox.selectionForeground", Color.WHITE)
        UIManager.put("TextArea.background", theme.input)
        UIManager.put("TextArea.foreground", theme.text)
        UIManager.put("TextArea.caretForeground", theme.text)
        UIManager.put("List.background", theme.input)
        UIManager.put("List.foreground", theme.text)
        UIManager.put("ColorChooser.background", theme.panel)
        UIManager.put("ColorChooser.foreground", theme.text)
        UIManager.put("Slider.background", theme.panel)

        contentPane.background = theme.background
        topRoot?.background = theme.background
        bottomRoot?.background = theme.background
        toolbarRoot?.repaint()
        resultsPanel.background = theme.background
        scroll.background = theme.background
        scroll.viewport.background = theme.background
        scroll.border = BorderFactory.createEmptyBorder()
        inputScroll?.background = theme.input
        inputScroll?.viewport?.background = theme.input
        inputField.background = theme.input
        inputField.foreground = theme.text
        inputField.caretColor = theme.text
        inputField.selectionColor = theme.accent
        inputScroll?.verticalScrollBar?.ui = SoftScrollBarUI()
        statusPill?.repaint()
        statusLabel.foreground = if (state.lastError != null) theme.danger else theme.muted

        applyThemeRecursive(contentPane, theme)
        refreshColorButtons()
        repaint()
    }

    private fun applyThemeRecursive(component: Component, theme: UiTheme) {
        when (component) {
            is BrandHeader,
            is RoundedPanel,
            is SoftButton,
            is TogglePill,
            is AccentSlider,
            is EmptyStatePanel,
            is MetaLabel -> Unit

            is JScrollPane -> {
                component.background = if (component === inputScroll) theme.input else theme.background
                component.viewport.background = if (component === inputScroll) theme.input else theme.background
                component.border = BorderFactory.createEmptyBorder()
            }

            is JViewport -> {
                component.background = if (component === inputScroll?.viewport) theme.input else theme.background
            }

            is JTextArea -> {
                component.background = theme.input
                component.foreground = theme.text
                component.caretColor = theme.text
                component.selectionColor = theme.accent
            }

            is JComboBox<*> -> {
                @Suppress("UNCHECKED_CAST")
                styleCombo(component as JComboBox<String>, theme)
            }

            is JLabel -> {
                if (component === statusLabel) {
                    component.foreground = if (state.lastError != null) theme.danger else theme.muted
                } else {
                    component.foreground = theme.text
                }
            }

            is JButton -> {
                component.background = theme.surface
                component.foreground = theme.text
                component.isOpaque = true
                component.isFocusPainted = false
            }

            is JPanel -> {
                if (component.isOpaque) component.background = theme.background
            }
        }
        if (component is Container) {
            component.components.forEach { applyThemeRecursive(it, theme) }
        }
    }

    private fun styleCombo(combo: JComboBox<String>, theme: UiTheme) {
        combo.font = Font(Font.SANS_SERIF, Font.PLAIN, 12)
        if (combo !is SoftComboBox<*>) {
            combo.background = theme.input
            combo.foreground = theme.text
            combo.border = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(theme.border),
                BorderFactory.createEmptyBorder(2, 6, 2, 6),
            )
        }
        combo.renderer = object : DefaultListCellRenderer() {
            override fun getListCellRendererComponent(
                list: JList<*>?,
                value: Any?,
                index: Int,
                isSelected: Boolean,
                cellHasFocus: Boolean,
            ): Component {
                val c = super.getListCellRendererComponent(
                    list, value, index, isSelected, cellHasFocus,
                ) as JLabel
                c.background = if (isSelected) theme.accent else theme.input
                c.foreground = if (isSelected) Color.WHITE else theme.text
                c.border = BorderFactory.createEmptyBorder(5, 8, 5, 8)
                c.isOpaque = true
                return c
            }
        }
        combo.repaint()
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
                else "已渲染 ${state.renders.size} 个公式：点「复制图片」或把图片拖进聊天窗口",
            )
        }
    }

    /** 让外部（托盘）同步"监听"胶囊状态。 */
    fun syncListeningCheckbox() {
        SwingUtilities.invokeLater {
            listenCheck?.isSelected = state.settings.enabled
            refreshStatus()
        }
    }

    private fun rebuild() {
        val theme = UiTheme.current()
        resultsPanel.background = theme.background
        resultsPanel.removeAll()
        val cands = state.candidates
        val renders = state.renders

        if (cands.isEmpty()) {
            resultsPanel.add(EmptyStatePanel())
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
                    maximumSize = Dimension(Int.MAX_VALUE, 300)
                    alignmentX = LEFT_ALIGNMENT
                }
                resultsPanel.add(pane)
                resultsPanel.add(Box.createVerticalStrut(14))
            }
        }
        resultsPanel.revalidate()
        resultsPanel.repaint()
        refreshStatus()
    }

    private fun copyPane(pane: PreviewPane) {
        val img = pane.image ?: run {
            flash("当前项没有可复制的图片")
            return
        }
        val rendered = state.renders.firstOrNull { it.image === img } ?: return
        if (state.clipboard.copyImage(rendered)) {
            flash("图片已复制，可直接 Ctrl+V（也可拖进微信 / QQ）")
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
        statusLabel.text = msg
        statusLabel.foreground = UiTheme.current().ok
        flashTimer.restart()
    }

    private fun refreshStatus() {
        val theme = UiTheme.current()
        statusLabel.text = when {
            state.lastError != null -> "渲染失败：${state.lastError}"
            state.renders.isNotEmpty() -> "已渲染 ${state.renders.size} 个公式" +
                if (state.isListening) " · 监听中" else " · 监听已暂停"
            state.isListening -> STATUS_IDLE
            else -> "监听已暂停：打开右上角「监听剪贴板」开始"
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
        const val STATUS_IDLE = "监听中，等待包含 LaTeX 的复制操作…"
        val THEME_MODES = arrayOf("auto", "light", "dark")
        val THEME_LABELS = arrayOf("自动（跟随系统）", "浅色", "深色")
        val BACKGROUND_MODES = arrayOf("auto", "transparent", "white", "dark", "custom")
        val BACKGROUND_LABELS = arrayOf("自动（跟随深色模式）", "透明", "白色", "深色", "自定义")
    }
}