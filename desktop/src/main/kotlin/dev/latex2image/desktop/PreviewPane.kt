package dev.latex2image.desktop

import dev.latex2image.core.LatexCandidate
import java.awt.BasicStroke
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Cursor
import java.awt.Dimension
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Image
import java.awt.RenderingHints
import java.awt.datatransfer.Transferable
import java.awt.dnd.DnDConstants
import java.awt.dnd.DragSource
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.TransferHandler

/**
 * 单个公式的预览卡片：圆角画布 + 源码胶囊 + 转发操作。
 *
 * 两种转发方式：
 *  1. 「复制图片」写入系统剪贴板，任何应用 Ctrl+V
 *  2. 按住图片拖进微信/QQ/资源管理器/Word
 */
class PreviewPane(
    private val state: AppState,
    private val candidate: LatexCandidate,
    private val render: LatexRenderer.Rendered?,
    private val onCopyImage: (PreviewPane) -> Unit,
    private val onCopyText: (PreviewPane) -> Unit,
    private val onSave: (PreviewPane) -> Unit,
) : RoundedPanel(20, SurfaceKind.PANEL, outlined = true, shadow = true) {

    val image: BufferedImage? get() = render?.image

    private val canvas = FormulaCanvas()

    init {
        border = BorderFactory.createEmptyBorder()
        add(canvas, BorderLayout.CENTER)
        add(buildFooter(), BorderLayout.SOUTH)
        toolTipText = buildTooltip()

        transferHandler = object : TransferHandler() {
            override fun canImport(support: TransferSupport) = false
            override fun createTransferable(c: JComponent): Transferable? =
                render?.let { LatexTransferable(it) }

            override fun getSourceActions(c: JComponent) = DnDConstants.ACTION_COPY
        }
        isFocusable = true
        installDragOut()
    }

    private fun installDragOut() {
        val r = render ?: return
        canvas.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        val ds = DragSource.getDefaultDragSource()
        ds.createDefaultDragGestureRecognizer(
            canvas,
            DnDConstants.ACTION_COPY,
        ) { event -> event.startDrag(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR), LatexTransferable(r)) }
    }

    private fun buildFooter(): JPanel {
        val wrap = JPanel(BorderLayout())
        wrap.isOpaque = false
        wrap.border = BorderFactory.createEmptyBorder(8, 12, 12, 12)

        val sourceChip = RoundedPanel(10, SurfaceKind.SURFACE, outlined = false).apply {
            border = BorderFactory.createEmptyBorder(6, 10, 6, 10)
        }
        val sourceLabel = MetaLabel(displaySource(candidate.latex)) { it.muted }.apply {
            font = Font(Font.MONOSPACED, Font.PLAIN, 12)
            toolTipText = candidate.latex
        }
        sourceChip.add(sourceLabel, BorderLayout.CENTER)

        val actions = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.X_AXIS)
            isOpaque = false
            border = BorderFactory.createEmptyBorder(0, 10, 0, 0)
        }
        val copyButton = SoftButton("复制图片", ButtonVariant.PRIMARY) { onCopyImage(this) }.apply {
            preferredSize = Dimension(98, 32)
            maximumSize = Dimension(98, 32)
        }
        val codeButton = SoftButton("代码", ButtonVariant.SECONDARY) { onCopyText(this) }.apply {
            preferredSize = Dimension(66, 32)
            maximumSize = Dimension(66, 32)
        }
        val saveButton = SoftButton("保存", ButtonVariant.SECONDARY) { onSave(this) }.apply {
            preferredSize = Dimension(66, 32)
            maximumSize = Dimension(66, 32)
        }
        actions.add(copyButton)
        actions.add(Box.createHorizontalStrut(6))
        actions.add(codeButton)
        actions.add(Box.createHorizontalStrut(6))
        actions.add(saveButton)

        wrap.add(sourceChip, BorderLayout.CENTER)
        wrap.add(actions, BorderLayout.EAST)
        return wrap
    }

    fun writePng(file: File): Boolean {
        val img = image ?: return false
        return try {
            file.parentFile?.mkdirs()
            ImageIO.write(img, "png", file)
        } catch (_: Throwable) {
            false
        }
    }

    private fun buildTooltip(): String {
        val w = render?.image?.width ?: 0
        val h = render?.image?.height ?: 0
        return "<html><b>" + escape(candidate.latex) + "</b><br>" +
            "尺寸 " + w + "×" + h + " · " +
            (if (candidate.displayMode) "行间公式" else "行内公式") + "<br>" +
            "可拖到微信 / QQ，或点「复制图片」</html>"
    }

    private fun displaySource(s: String): String =
        if (s.length <= 44) s else s.take(41) + "…"

    private fun escape(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private inner class FormulaCanvas : JComponent() {

        init {
            preferredSize = Dimension(420, 178)
            isOpaque = false
            toolTipText = "按住图片可拖到聊天窗口"
        }

        override fun paintComponent(g: Graphics) {
            val g2 = g.create() as Graphics2D
            try {
                g2.quality()
                val theme = UiTheme.current()
                val margin = 12
                val cw = (width - margin * 2).coerceAtLeast(1)
                val ch = (height - margin * 2).coerceAtLeast(1)
                val clipShape = RoundRectangle2D.Float(margin.toFloat(), margin.toFloat(), cw.toFloat(), ch.toFloat(), 16f, 16f)

                g2.color = theme.canvas
                g2.fill(clipShape)
                val oldClip = g2.clip
                g2.clip(clipShape)
                if (state.settings.background == "transparent") {
                    drawCheckerboard(g2, theme, margin, margin, cw, ch)
                } else {
                    drawDotGrid(g2, theme, margin, margin, cw, ch)
                }

                val img = image
                if (img == null) {
                    g2.color = theme.danger
                    g2.font = Font(Font.SANS_SERIF, Font.BOLD, 13)
                    val message = "渲染失败：${state.lastError ?: "无渲染结果"}"
                    val fm = g2.fontMetrics
                    g2.drawString(message, (width - fm.stringWidth(message)) / 2, height / 2)
                    g2.clip = oldClip
                } else {
                    g2.setRenderingHint(
                        RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BICUBIC,
                    )
                    val maxW = (cw - 34).coerceAtLeast(1)
                    val maxH = (ch - 30).coerceAtLeast(1)
                    val ratio = minOf(maxW.toFloat() / img.width, maxH.toFloat() / img.height, 1f)
                    val dw = (img.width * ratio).toInt().coerceAtLeast(1)
                    val dh = (img.height * ratio).toInt().coerceAtLeast(1)
                    val x = (width - dw) / 2
                    val y = (height - dh) / 2

                    if (state.settings.background != "transparent") {
                        g2.color = theme.shadow
                        g2.fillRoundRect(x - 4, y - 2, dw + 8, dh + 8, 10, 10)
                    }
                    g2.drawImage(img as Image, x, y, dw, dh, null)
                    g2.clip = oldClip

                    drawBadge(
                        g2,
                        if (candidate.displayMode) "行间公式" else "行内公式",
                        margin + 10,
                        margin + 10,
                    )
                    val sizeText = "${img.width} × ${img.height}"
                    g2.font = Font(Font.SANS_SERIF, Font.BOLD, 10)
                    val fm = g2.fontMetrics
                    val badgeW = fm.stringWidth(sizeText) + 18
                    drawBadge(g2, sizeText, width - margin - badgeW - 10, margin + 10, badgeW)
                }

                g2.color = theme.border
                g2.stroke = BasicStroke(1f)
                g2.draw(clipShape)
            } finally {
                g2.dispose()
            }
        }

        private fun drawBadge(g2: Graphics2D, text: String, x: Int, y: Int, widthOverride: Int? = null) {
            val theme = UiTheme.current()
            g2.font = Font(Font.SANS_SERIF, Font.BOLD, 10)
            val fm = g2.fontMetrics
            val w = widthOverride ?: (fm.stringWidth(text) + 18)
            val h = 22
            g2.color = theme.panel.withAlpha(232)
            g2.fillRoundRect(x, y, w, h, h, h)
            g2.color = theme.border
            g2.stroke = BasicStroke(1f)
            g2.drawRoundRect(x, y, w, h, h, h)
            g2.color = theme.muted
            g2.drawString(text, x + 9, y + (h - fm.height) / 2 + fm.ascent)
        }

        private fun drawDotGrid(g2: Graphics2D, theme: UiTheme, x: Int, y: Int, w: Int, h: Int) {
            g2.color = theme.border.withAlpha(55)
            var yy = y + 8
            while (yy < y + h) {
                var xx = x + 8
                while (xx < x + w) {
                    g2.fillOval(xx, yy, 1, 1)
                    xx += 16
                }
                yy += 16
            }
        }

        private fun drawCheckerboard(g2: Graphics2D, theme: UiTheme, x: Int, y: Int, w: Int, h: Int) {
            val cell = 10
            g2.color = theme.checkerA
            g2.fillRect(x, y, w, h)
            g2.color = theme.checkerB
            var row = 0
            var yy = y
            while (yy < y + h) {
                var col = 0
                var xx = x
                while (xx < x + w) {
                    if ((row + col) % 2 == 0) g2.fillRect(xx, yy, cell, cell)
                    xx += cell
                    col++
                }
                yy += cell
                row++
            }
        }
    }
}