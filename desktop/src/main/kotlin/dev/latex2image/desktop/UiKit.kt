package dev.latex2image.desktop

import java.awt.BasicStroke
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Cursor
import java.awt.Dimension
import java.awt.Font
import java.awt.FontMetrics
import java.awt.GradientPaint
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Paint
import java.awt.Point
import java.awt.RadialGradientPaint
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.geom.RoundRectangle2D
import javax.swing.BorderFactory
import javax.swing.BoxLayout
import javax.swing.ButtonModel
import javax.swing.Icon
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollBar
import javax.swing.JSlider
import javax.swing.JToggleButton
import javax.swing.Scrollable
import javax.swing.SwingConstants
import javax.swing.plaf.basic.BasicComboBoxUI
import javax.swing.plaf.basic.BasicScrollBarUI
import javax.swing.plaf.basic.BasicSliderUI
import kotlin.math.min

enum class SurfaceKind {
    BACKGROUND,
    PANEL,
    SURFACE,
    CANVAS,
    INPUT,
    TRANSPARENT;

    fun color(theme: UiTheme): Color = when (this) {
        BACKGROUND -> theme.background
        PANEL -> theme.panel
        SURFACE -> theme.surface
        CANVAS -> theme.canvas
        INPUT -> theme.input
        TRANSPARENT -> Color(0, 0, 0, 0)
    }
}

enum class ButtonVariant { PRIMARY, SECONDARY, GHOST }

internal fun Color.withAlpha(alpha: Int): Color =
    Color(red, green, blue, alpha.coerceIn(0, 255))

internal fun mix(a: Color, b: Color, t: Float): Color {
    val k = t.coerceIn(0f, 1f)
    return Color(
        (a.red + (b.red - a.red) * k).toInt().coerceIn(0, 255),
        (a.green + (b.green - a.green) * k).toInt().coerceIn(0, 255),
        (a.blue + (b.blue - a.blue) * k).toInt().coerceIn(0, 255),
        (a.alpha + (b.alpha - a.alpha) * k).toInt().coerceIn(0, 255),
    )
}

internal fun Graphics2D.quality() {
    setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
    setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
    setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
}

internal fun drawCenteredString(
    g2: Graphics2D,
    text: String,
    font: Font,
    color: Color,
    centerX: Int,
    baseline: Int,
) {
    g2.font = font
    g2.color = color
    val fm = g2.fontMetrics
    g2.drawString(text, centerX - fm.stringWidth(text) / 2, baseline)
}

/** 圆角卡片容器；颜色跟随主题实时变化。 */
open class RoundedPanel(
    private val radius: Int = 18,
    private val surface: SurfaceKind = SurfaceKind.PANEL,
    private val outlined: Boolean = false,
    private val shadow: Boolean = false,
) : JPanel(BorderLayout()) {

    init {
        isOpaque = false
    }

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        try {
            g2.quality()
            val theme = UiTheme.current()
            val w = width
            val h = height
            if (w <= 0 || h <= 0) return

            if (shadow) {
                g2.color = theme.shadow
                g2.fillRoundRect(2, 3, (w - 4).coerceAtLeast(0), (h - 5).coerceAtLeast(0), radius, radius)
            }

            val fill = surface.color(theme)
            if (fill.alpha > 0) {
                g2.color = fill
                g2.fillRoundRect(0, 0, w - 1, (h - if (shadow) 2 else 1).coerceAtLeast(0), radius, radius)
            }

            if (outlined) {
                g2.color = theme.border
                g2.stroke = BasicStroke(1f)
                g2.drawRoundRect(0, 0, w - 1, (h - if (shadow) 2 else 1).coerceAtLeast(0), radius, radius)
            }
        } finally {
            g2.dispose()
        }
        super.paintComponent(g)
    }
}

/** 使用主题辅助色的标签，避免图标/副标题被统一染成正文色。 */
class MetaLabel(
    text: String,
    private val colorProvider: (UiTheme) -> Color = { it.muted },
) : JLabel(text) {

    init {
        foreground = colorProvider(UiTheme.current())
    }

    override fun paintComponent(g: Graphics) {
        foreground = colorProvider(UiTheme.current())
        super.paintComponent(g)
    }
}

/** 自绘圆角按钮：主按钮使用品牌渐变，次按钮使用柔和描边。 */
class SoftButton(
    text: String,
    var variant: ButtonVariant = ButtonVariant.SECONDARY,
    onClick: (() -> Unit)? = null,
) : JButton(text) {

    private var customFill: Color? = null
    private var customText: Color? = null
    private var customStroke: Color? = null

    init {
        isFocusPainted = false
        isBorderPainted = false
        isContentAreaFilled = false
        isOpaque = false
        isRolloverEnabled = true
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        font = Font(Font.SANS_SERIF, Font.BOLD, 12)
        border = BorderFactory.createEmptyBorder(6, 14, 6, 14)
        if (onClick != null) addActionListener { onClick() }
    }

    fun setSwatch(fill: Color, textColor: Color, strokeColor: Color? = null) {
        customFill = fill
        customText = textColor
        customStroke = strokeColor
        repaint()
    }

    override fun paintComponent(g: Graphics) {
        val theme = UiTheme.current()
        val g2 = g.create() as Graphics2D
        val arc = min(14, height.coerceAtMost(34) / 2 + 2)
        try {
            g2.quality()
            val w = width
            val h = height
            val rollover = model.isRollover && isEnabled
            val pressed = model.isPressed
            val custom = customFill

            if (custom != null) {
                g2.color = when {
                    pressed -> mix(custom, Color.BLACK, 0.12f)
                    rollover -> mix(custom, Color.WHITE, 0.09f)
                    else -> custom
                }
                g2.fillRoundRect(0, 0, w - 1, h - 1, arc, arc)
                if (customStroke != null) {
                    g2.color = customStroke
                    g2.stroke = BasicStroke(1f)
                    g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc)
                }
            } else {
                when (variant) {
                    ButtonVariant.PRIMARY -> {
                        val left = if (rollover) mix(theme.accent, Color.WHITE, 0.10f) else theme.accent
                        val right = if (rollover) mix(theme.accentAlt, Color.WHITE, 0.10f) else theme.accentAlt
                        g2.paint = GradientPaint(0f, 0f, left, w.toFloat(), h.toFloat(), right)
                        g2.fillRoundRect(0, 0, w - 1, h - 1, arc, arc)
                    }

                    ButtonVariant.SECONDARY -> {
                        g2.color = when {
                            pressed -> theme.border
                            rollover -> theme.surfaceHover
                            else -> theme.surface
                        }
                        g2.fillRoundRect(0, 0, w - 1, h - 1, arc, arc)
                        g2.color = theme.border
                        g2.stroke = BasicStroke(1f)
                        g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc)
                    }

                    ButtonVariant.GHOST -> {
                        if (rollover || pressed) {
                            g2.color = if (pressed) theme.border else theme.surfaceHover
                            g2.fillRoundRect(0, 0, w - 1, h - 1, arc, arc)
                        }
                    }
                }
            }
        } finally {
            g2.dispose()
        }

        foreground = customText ?: when (variant) {
            ButtonVariant.PRIMARY -> Color.WHITE
            ButtonVariant.GHOST -> theme.accent
            ButtonVariant.SECONDARY -> theme.text
        }
        if (!isEnabled) foreground = foreground.withAlpha(105)
        super.paintComponent(g)
    }
}

/** 胶囊切换按钮，替代默认 Swing 复选框的陈旧外观。 */
class TogglePill(text: String, selected: Boolean = false) : JToggleButton(text, selected) {

    init {
        isFocusPainted = false
        isBorderPainted = false
        isContentAreaFilled = false
        isOpaque = false
        isRolloverEnabled = true
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        font = Font(Font.SANS_SERIF, Font.BOLD, 12)
        border = BorderFactory.createEmptyBorder(6, 30, 6, 12)
        preferredSize = Dimension(getPreferredSize().width.coerceAtLeast(88), 32)
        maximumSize = Dimension(preferredSize.width + 18, 32)
    }

    override fun paintComponent(g: Graphics) {
        val theme = UiTheme.current()
        val selected = isSelected
        val g2 = g.create() as Graphics2D
        try {
            g2.quality()
            val w = width
            val h = height
            val arc = h
            g2.color = when {
                selected -> theme.accent.withAlpha(if (model.isRollover) 48 else 34)
                model.isRollover -> theme.surfaceHover
                else -> theme.surface
            }
            g2.fillRoundRect(0, 0, w - 1, h - 1, arc, arc)
            g2.color = if (selected) theme.accent.withAlpha(145) else theme.border
            g2.stroke = BasicStroke(1f)
            g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc)

            val cx = 15
            val cy = h / 2
            if (selected) {
                g2.color = theme.accent
                g2.fillOval(cx - 7, cy - 7, 14, 14)
                val check = Path2D.Float().apply {
                    moveTo((cx - 3.1).toDouble(), cy.toDouble())
                    lineTo((cx - 0.8).toDouble(), (cy + 2.5).toDouble())
                    lineTo((cx + 3.5).toDouble(), (cy - 2.8).toDouble())
                }
                g2.color = Color.WHITE
                g2.stroke = BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                g2.draw(check)
            } else {
                g2.color = theme.panel
                g2.fillOval(cx - 6, cy - 6, 12, 12)
                g2.color = theme.border
                g2.stroke = BasicStroke(1.4f)
                g2.drawOval(cx - 6, cy - 6, 12, 12)
            }

            if (isFocusOwner) {
                g2.color = theme.accent.withAlpha(90)
                g2.stroke = BasicStroke(1.5f)
                g2.drawRoundRect(2, 2, w - 5, h - 5, arc, arc)
            }
        } finally {
            g2.dispose()
        }
        foreground = if (selected) theme.accent else theme.text
        super.paintComponent(g)
    }
}

/** 细轨道 + 渐变填充的现代滑杆。 */
class AccentSlider(min: Int, max: Int, value: Int) : JSlider(SwingConstants.HORIZONTAL, min, max, value) {
    init {
        isOpaque = false
        font = Font(Font.SANS_SERIF, Font.PLAIN, 12)
        setUI(RoundedSliderUI(this))
    }
}

private class RoundedSliderUI(slider: JSlider) : BasicSliderUI(slider) {

    override fun getThumbSize(): Dimension = Dimension(16, 16)

    override fun paintFocus(g: Graphics) = Unit

    override fun paintTrack(g: Graphics) {
        val g2 = g.create() as Graphics2D
        try {
            g2.quality()
            val theme = UiTheme.current()
            val enabled = slider.isEnabled
            val y = trackRect.y + trackRect.height / 2 - 2
            val height = 4
            val radius = height
            g2.color = if (enabled) theme.surfaceHover else theme.surface
            g2.fillRoundRect(trackRect.x, y, trackRect.width, height, radius, radius)

            val center = thumbRect.x + thumbRect.width / 2
            val filled = (center - trackRect.x).coerceIn(0, trackRect.width)
            if (filled > 0) {
                g2.paint = if (enabled) {
                    GradientPaint(
                        trackRect.x.toFloat(), 0f, theme.accent,
                        (trackRect.x + trackRect.width).toFloat(), 0f, theme.accentAlt,
                    )
                } else {
                    theme.muted.withAlpha(110)
                }
                g2.fillRoundRect(trackRect.x, y, filled, height, radius, radius)
            }
        } finally {
            g2.dispose()
        }
    }

    override fun paintThumb(g: Graphics) {
        val g2 = g.create() as Graphics2D
        try {
            g2.quality()
            val theme = UiTheme.current()
            val cx = thumbRect.x + thumbRect.width / 2
            val cy = thumbRect.y + thumbRect.height / 2
            g2.color = theme.shadow
            g2.fillOval(cx - 7, cy - 5, 16, 16)
            g2.paint = if (slider.isEnabled) {
                GradientPaint(
                    (cx - 8).toFloat(), (cy - 8).toFloat(), theme.accent,
                    (cx + 8).toFloat(), (cy + 8).toFloat(), theme.accentAlt,
                )
            } else {
                theme.muted.withAlpha(150)
            }
            g2.fillOval(cx - 8, cy - 8, 16, 16)
            g2.color = Color.WHITE.withAlpha(230)
            g2.fillOval(cx - 2, cy - 2, 4, 4)
        } finally {
            g2.dispose()
        }
    }
}

/** 极简滚动条，去掉传统箭头按钮。 */
class SoftScrollBarUI : BasicScrollBarUI() {

    override fun paintTrack(g: Graphics, c: JComponent, bounds: Rectangle) = Unit

    override fun paintThumb(g: Graphics, c: JComponent, bounds: Rectangle) {
        if (!c.isEnabled || bounds.width <= 0 || bounds.height <= 0) return
        val g2 = g.create() as Graphics2D
        try {
            g2.quality()
            val theme = UiTheme.current()
            g2.color = if (isThumbRollover) theme.accent.withAlpha(150) else theme.muted.withAlpha(72)
            val x = bounds.x + 3
            val w = (bounds.width - 6).coerceAtLeast(2)
            val h = (bounds.height - 4).coerceAtLeast(2)
            g2.fillRoundRect(x, bounds.y + 2, w, h, w, w)
        } finally {
            g2.dispose()
        }
    }

    override fun createDecreaseButton(orientation: Int): JButton = zeroButton()

    override fun createIncreaseButton(orientation: Int): JButton = zeroButton()

    private fun zeroButton(): JButton = JButton().apply {
        preferredSize = Dimension(0, 0)
        minimumSize = Dimension(0, 0)
        maximumSize = Dimension(0, 0)
        isOpaque = false
        isContentAreaFilled = false
        isBorderPainted = false
        isFocusable = false
    }
}

/** 让卡片在滚动视口中自动铺满宽度，同时保留纵向滚动。 */
class VerticalScrollPanel : JPanel(), Scrollable {

    init {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
    }

    override fun getPreferredScrollableViewportSize(): Dimension = preferredSize

    override fun getScrollableUnitIncrement(visibleRect: Rectangle, orientation: Int, direction: Int): Int = 24

    override fun getScrollableBlockIncrement(visibleRect: Rectangle, orientation: Int, direction: Int): Int =
        if (orientation == SwingConstants.VERTICAL) {
            (visibleRect.height - 40).coerceAtLeast(32)
        } else {
            (visibleRect.width - 40).coerceAtLeast(32)
        }

    override fun getScrollableTracksViewportWidth(): Boolean = true

    override fun getScrollableTracksViewportHeight(): Boolean = false
}

/** 顶部品牌栏：渐变徽标、双色标题与离线标识。 */
class BrandHeader : JComponent() {

    init {
        isOpaque = false
        preferredSize = Dimension(720, 80)
        maximumSize = Dimension(Int.MAX_VALUE, 80)
        alignmentX = LEFT_ALIGNMENT
    }

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        try {
            g2.quality()
            val theme = UiTheme.current()
            val tileX = 0
            val tileY = 8
            val tile = 56
            val tileArc = 18

            g2.color = theme.shadow
            g2.fillRoundRect(tileX + 1, tileY + 4, tile, tile, tileArc, tileArc)
            g2.paint = GradientPaint(
                tileX.toFloat(), tileY.toFloat(), theme.accent,
                (tileX + tile).toFloat(), (tileY + tile).toFloat(), theme.accentAlt,
            )
            g2.fillRoundRect(tileX, tileY, tile, tile, tileArc, tileArc)
            g2.color = Color.WHITE.withAlpha(42)
            g2.fillOval(tileX + 8, tileY + 6, 26, 18)

            g2.color = Color.WHITE
            g2.font = Font(Font.SANS_SERIF, Font.BOLD, 34)
            val symbol = "∑"
            val symbolFm = g2.fontMetrics
            val sx = tileX + (tile - symbolFm.stringWidth(symbol)) / 2
            val sy = tileY + (tile - symbolFm.height) / 2 + symbolFm.ascent
            g2.drawString(symbol, sx, sy)

            val titleFont = Font(Font.SANS_SERIF, Font.BOLD, 24)
            g2.font = titleFont
            val titleFm = g2.fontMetrics
            val titleX = 74
            val titleY = 34
            g2.color = theme.text
            g2.drawString("LaTeX", titleX, titleY)
            g2.color = theme.accent
            g2.drawString("2Image", titleX + titleFm.stringWidth("LaTeX"), titleY)

            g2.font = Font(Font.SANS_SERIF, Font.PLAIN, 12)
            g2.color = theme.muted
            g2.drawString("把公式变成可直接转发的图片", titleX, 56)

            if (width > 760) {
                val badgeW = 154
                val badgeH = 28
                val bx = width - badgeW
                val by = 18
                g2.color = theme.surface
                g2.fillRoundRect(bx, by, badgeW, badgeH, badgeH, badgeH)
                g2.color = theme.border
                g2.stroke = BasicStroke(1f)
                g2.drawRoundRect(bx, by, badgeW, badgeH, badgeH, badgeH)
                g2.color = theme.accent
                g2.fillOval(bx + 13, by + 10, 8, 8)
                g2.font = Font(Font.SANS_SERIF, Font.BOLD, 11)
                g2.color = theme.muted
                g2.drawString("离线渲染 · Kotlin", bx + 28, by + 18)
            }
        } finally {
            g2.dispose()
        }
    }
}

/** 空状态：用柔光公式卡片和功能胶囊替代空白区域。 */
class EmptyStatePanel : JComponent() {

    init {
        isOpaque = false
        preferredSize = Dimension(640, 366)
        maximumSize = Dimension(Int.MAX_VALUE, 366)
        alignmentX = LEFT_ALIGNMENT
    }

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        try {
            g2.quality()
            val theme = UiTheme.current()
            val cx = width / 2
            val top = 18

            val halo = RadialGradientPaint(
                Point(cx, top + 76),
                104f,
                floatArrayOf(0f, 0.62f, 1f),
                arrayOf(theme.accent.withAlpha(44), theme.accentAlt.withAlpha(18), theme.background.withAlpha(0)),
            )
            g2.paint = halo
            g2.fillOval(cx - 106, top - 28, 212, 212)

            val card = 112
            val cardX = cx - card / 2
            val cardY = top + 18
            g2.color = theme.shadow
            g2.fillRoundRect(cardX, cardY + 5, card, card, 32, 32)
            g2.color = theme.panel
            g2.fillRoundRect(cardX, cardY, card, card, 32, 32)
            g2.color = theme.border
            g2.stroke = BasicStroke(1f)
            g2.drawRoundRect(cardX, cardY, card, card, 32, 32)

            g2.paint = GradientPaint(
                cardX.toFloat(), cardY.toFloat(), theme.accent,
                (cardX + card).toFloat(), (cardY + card).toFloat(), theme.accentAlt,
            )
            g2.font = Font(Font.SANS_SERIF, Font.BOLD, 56)
            val symbol = "∑"
            val fmSym = g2.fontMetrics
            g2.drawString(
                symbol,
                cx - fmSym.stringWidth(symbol) / 2,
                cardY + (card - fmSym.height) / 2 + fmSym.ascent,
            )

            val spark = Path2D.Float().apply {
                moveTo((cardX + 92).toDouble(), (cardY + 20).toDouble())
                lineTo((cardX + 95).toDouble(), (cardY + 27).toDouble())
                lineTo((cardX + 102).toDouble(), (cardY + 30).toDouble())
                lineTo((cardX + 95).toDouble(), (cardY + 33).toDouble())
                lineTo((cardX + 92).toDouble(), (cardY + 40).toDouble())
                lineTo((cardX + 89).toDouble(), (cardY + 33).toDouble())
                lineTo((cardX + 82).toDouble(), (cardY + 30).toDouble())
                lineTo((cardX + 89).toDouble(), (cardY + 27).toDouble())
                closePath()
            }
            g2.color = theme.accentAlt.withAlpha(210)
            g2.fill(spark)

            drawCenteredString(
                g2,
                "剪贴板里还没有公式",
                Font(Font.SANS_SERIF, Font.BOLD, 18),
                theme.text,
                cx,
                cardY + card + 42,
            )
            drawCenteredString(
                g2,
                "复制 LaTeX，或在下方输入，图片会立刻出现在这里。",
                Font(Font.SANS_SERIF, Font.PLAIN, 12),
                theme.muted,
                cx,
                cardY + card + 66,
            )

            val chips = arrayOf("自动上色", "深色模式", "离线渲染")
            val chipFont = Font(Font.SANS_SERIF, Font.BOLD, 11)
            g2.font = chipFont
            val fm = g2.fontMetrics
            val gap = 8
            val widths = chips.map { fm.stringWidth(it) + 24 }
            val total = widths.sum() + gap * (chips.size - 1)
            var x = cx - total / 2
            val chipY = cardY + card + 84
            chips.forEachIndexed { index, label ->
                val w = widths[index]
                g2.color = theme.surface
                g2.fillRoundRect(x, chipY, w, 28, 28, 28)
                g2.color = theme.border
                g2.stroke = BasicStroke(1f)
                g2.drawRoundRect(x, chipY, w, 28, 28, 28)
                g2.color = theme.muted
                g2.font = chipFont
                val fmLabel = g2.fontMetrics
                g2.drawString(label, x + 12, chipY + (28 - fmLabel.height) / 2 + fmLabel.ascent)
                x += w + gap
            }

            drawCenteredString(
                g2,
                "\$…\$   \$\$…\$\$   \\(…\\)   \\[…\\]   裸命令",
                Font(Font.MONOSPACED, Font.PLAIN, 11),
                theme.muted.withAlpha(190),
                cx,
                chipY + 58,
            )
        } finally {
            g2.dispose()
        }
    }
}

/** 状态标签前的呼吸感圆点。 */
class StatusDotIcon : Icon {
    override fun getIconWidth(): Int = 10
    override fun getIconHeight(): Int = 10

    override fun paintIcon(c: Component?, g: Graphics, x: Int, y: Int) {
        val g2 = g.create() as Graphics2D
        try {
            g2.quality()
            val color = c?.foreground ?: UiTheme.current().muted
            g2.color = color.withAlpha(44)
            g2.fillOval(x, y, 10, 10)
            g2.color = color
            g2.fillOval(x + 2, y + 2, 6, 6)
        } finally {
            g2.dispose()
        }
    }
}

/** 自绘下拉框：圆角输入面 + 细线箭头。 */
class SoftComboBox<E>(items: Array<E>) : JComboBox<E>(items) {

    init {
        setUI(SoftComboBoxUI())
        isOpaque = false
        border = BorderFactory.createEmptyBorder()
        font = Font(Font.SANS_SERIF, Font.PLAIN, 12)
        maximumRowCount = 6
    }
}

private class SoftComboBoxUI : BasicComboBoxUI() {

    override fun createArrowButton(): JButton = object : JButton() {
        init {
            isOpaque = false
            isContentAreaFilled = false
            isBorderPainted = false
            isFocusPainted = false
            isFocusable = false
            preferredSize = Dimension(30, 32)
        }

        override fun paintComponent(g: Graphics) {
            val g2 = g.create() as Graphics2D
            try {
                g2.quality()
                val theme = UiTheme.current()
                val cx = width / 2f
                val cy = height / 2f
                g2.color = when {
                    comboBox.isPopupVisible -> theme.accent
                    comboBox.isEnabled -> theme.muted
                    else -> theme.muted.withAlpha(90)
                }
                g2.stroke = BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                val arrow = Path2D.Float().apply {
                    moveTo((cx - 3.8f).toDouble(), (cy - 1.8f).toDouble())
                    lineTo(cx.toDouble(), (cy + 2.1f).toDouble())
                    lineTo((cx + 3.8f).toDouble(), (cy - 1.8f).toDouble())
                }
                g2.draw(arrow)
            } finally {
                g2.dispose()
            }
        }
    }

    override fun paintCurrentValueBackground(g: Graphics, bounds: Rectangle, hasFocus: Boolean) {
        val g2 = g.create() as Graphics2D
        try {
            g2.quality()
            val theme = UiTheme.current()
            val w = comboBox.width
            val h = comboBox.height
            g2.color = theme.input
            g2.fillRoundRect(0, 0, w - 1, h - 1, 12, 12)
            g2.color = if (comboBox.isPopupVisible || hasFocus) theme.accent.withAlpha(160) else theme.border
            g2.stroke = BasicStroke(1f)
            g2.drawRoundRect(0, 0, w - 1, h - 1, 12, 12)
        } finally {
            g2.dispose()
        }
    }

    override fun paintCurrentValue(g: Graphics, bounds: Rectangle, hasFocus: Boolean) {
        val g2 = g.create() as Graphics2D
        try {
            g2.quality()
            val theme = UiTheme.current()
            val raw = comboBox.selectedItem?.toString().orEmpty()
            g2.font = comboBox.font
            val fm = g2.fontMetrics
            val available = (comboBox.width - 42).coerceAtLeast(0)
            val text = ellipsize(raw, fm, available)
            val baseline = (comboBox.height - fm.height) / 2 + fm.ascent
            g2.color = if (comboBox.isEnabled) theme.text else theme.muted
            val oldClip = g2.clip
            g2.clipRect(11, 0, available, comboBox.height)
            g2.drawString(text, 12, baseline)
            g2.clip = oldClip
        } finally {
            g2.dispose()
        }
    }

    private fun ellipsize(text: String, fm: FontMetrics, maxWidth: Int): String {
        if (maxWidth <= 0) return ""
        if (fm.stringWidth(text) <= maxWidth) return text
        var value = text
        while (value.length > 1 && fm.stringWidth("$value…") > maxWidth) {
            value = value.dropLast(1)
        }
        return "$value…"
    }
}

internal fun styleScrollPane(scroll: javax.swing.JScrollPane) {
    scroll.border = BorderFactory.createEmptyBorder()
    scroll.viewport.border = BorderFactory.createEmptyBorder()
    scroll.horizontalScrollBarPolicy = javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
    scroll.verticalScrollBarPolicy = javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED
    scroll.verticalScrollBar.ui = SoftScrollBarUI()
    scroll.verticalScrollBar.unitIncrement = 22
    scroll.verticalScrollBar.preferredSize = Dimension(10, 10)
}