package dev.latex2image.desktop

import dev.latex2image.core.LatexCandidate
import java.awt.BorderLayout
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
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.SwingConstants
import javax.swing.TransferHandler

/**
 * 单个公式的预览卡片：图片 + 源码 + 操作按钮。
 *
 * 两种转发方式：
 *  1. 「复制图片」写入系统剪贴板，任何应用 Ctrl+V
 *  2. 按住图片拖进微信/QQ/资源管理器/Word
 *
 * 拖拽识别器只挂在图片区域，避免抢走按钮的鼠标事件。
 */
class PreviewPane(
    private val state: AppState,
    private val candidate: LatexCandidate,
    private val render: LatexRenderer.Rendered?,
    private val onCopyImage: (PreviewPane) -> Unit,
    private val onCopyText: (PreviewPane) -> Unit,
    private val onSave: (PreviewPane) -> Unit,
) : JPanel(BorderLayout()) {

    val image: BufferedImage? get() = render?.image

    private val canvas = ImagePanel()

    init {
        val theme = UiTheme.current()
        add(canvas, BorderLayout.CENTER)
        add(buildFooter(theme), BorderLayout.SOUTH)
        border = BorderFactory.createLineBorder(theme.border)
        background = theme.panel
        toolTipText = buildTooltip()

        // 让 Ctrl+C 在卡片有焦点时也能复制图片
        transferHandler = object : TransferHandler() {
            override fun canImport(support: TransferSupport) = false
            override fun createTransferable(c: JComponent): Transferable? =
                render?.let { LatexTransferable(it) }

            override fun getSourceActions(c: JComponent) = DnDConstants.ACTION_COPY
        }
        isFocusable = true
        installDragOut()
    }

    /** 在图片区域安装"拖出"手势。 */
    private fun installDragOut() {
        val r = render ?: return
        val ds = DragSource.getDefaultDragSource()
        ds.createDefaultDragGestureRecognizer(
            canvas,
            DnDConstants.ACTION_COPY,
        ) { event -> event.startDrag(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR), LatexTransferable(r)) }
    }

    private fun buildFooter(theme: UiTheme): JPanel {
        val p = JPanel()
        p.layout = BoxLayout(p, BoxLayout.X_AXIS)
        p.border = BorderFactory.createEmptyBorder(4, 8, 6, 8)
        p.background = theme.panel

        val src = JLabel(displaySource(candidate.latex)).apply {
            font = Font(Font.MONOSPACED, Font.PLAIN, 12)
            foreground = theme.muted
            toolTipText = candidate.latex
            alignmentX = LEFT_ALIGNMENT
        }
        p.add(src)
        p.add(Box.createHorizontalGlue())
        p.add(button("复制图片", theme) { onCopyImage(this) })
        p.add(Box.createHorizontalStrut(6))
        p.add(button("复制代码", theme) { onCopyText(this) })
        p.add(Box.createHorizontalStrut(6))
        p.add(button("保存 PNG", theme) { onSave(this) })
        return p
    }

    private fun button(text: String, theme: UiTheme, action: () -> Unit): JButton = JButton(text).apply {
        addActionListener { action() }
        isFocusPainted = false
        horizontalAlignment = SwingConstants.CENTER
        maximumSize = Dimension(96, 28)
        preferredSize = Dimension(96, 28)
        background = theme.surface
        foreground = theme.text
        border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(theme.border),
            BorderFactory.createEmptyBorder(2, 8, 2, 8),
        )
        isOpaque = true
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
            (if (candidate.displayMode) "行间公式" else "行内公式") +
            "<br>可拖到微信 / QQ，或点按钮复制</html>"
    }

    private fun displaySource(s: String): String =
        if (s.length <= 60) s else s.take(57) + "…"

    private fun escape(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private inner class ImagePanel : JComponent() {
        init {
            preferredSize = Dimension(400, 120)
            background = UiTheme.current().canvas
            isOpaque = true
        }

        override fun paintComponent(g: Graphics) {
            background = UiTheme.current().canvas
            super.paintComponent(g)
            val theme = UiTheme.current()
            val img = image ?: run {
                g.color = theme.danger
                g.drawString("渲染失败：${state.lastError ?: "无渲染结果"}", 12, 28)
                return
            }
            val g2 = g as Graphics2D
            g2.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR,
            )
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

            val maxW = (width - 24).coerceAtLeast(1)
            val maxH = (height - 24).coerceAtLeast(1)
            val ratio = minOf(maxW.toFloat() / img.width, maxH.toFloat() / img.height, 1f)
            val dw = (img.width * ratio).toInt().coerceAtLeast(1)
            val dh = (img.height * ratio).toInt().coerceAtLeast(1)
            val x = (width - dw) / 2
            val y = (height - dh) / 2

            drawCheckerboard(g2, theme, x, y, dw, dh)
            g2.drawImage(img as Image, x, y, dw, dh, null)
        }

        /** 透明背景下画棋盘格，让用户直观看到"这是透明 PNG"。 */
        private fun drawCheckerboard(g2: Graphics2D, theme: UiTheme, x: Int, y: Int, w: Int, h: Int) {
            if (state.settings.background != "transparent") return
            val cell = 8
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
