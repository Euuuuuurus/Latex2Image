package dev.latex2image.desktop

import org.scilab.forge.jlatexmath.TeXConstants
import org.scilab.forge.jlatexmath.TeXFormula
import java.awt.Color
import java.awt.Graphics2D
import java.awt.Insets
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/**
 * TeX 字符串 -> 位图。基于 JLaTeXMath（纯 Java2D，离线，无需安装 LaTeX 发行版）。
 */
class LatexRenderer {

    data class Rendered(val image: BufferedImage, val latex: String, val displayMode: Boolean) {
        fun pngBytes(): ByteArray {
            val bos = ByteArrayOutputStream()
            ImageIO.write(image, "png", bos)
            return bos.toByteArray()
        }
    }

    fun render(
        latex: String,
        displayMode: Boolean,
        scale: Float = DEFAULT_SCALE,
        foreground: Color = Color(0x111111),
        background: Color? = null,
    ): Rendered {
        val style = if (displayMode) TeXConstants.STYLE_DISPLAY else TeXConstants.STYLE_TEXT
        val formula = TeXFormula(latex)
        val icon = formula.createTeXIcon(style, BASE_FONT_SIZE * scale)
        icon.insets = Insets(0, 0, 0, 0)

        val w = maxOf(1, icon.iconWidth)
        val h = maxOf(1, icon.iconHeight)
        val image = BufferedImage(
            w, h,
            if (background == null) BufferedImage.TYPE_INT_ARGB else BufferedImage.TYPE_INT_RGB,
        )
        val g: Graphics2D = image.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            if (background != null) {
                g.color = background
                g.fillRect(0, 0, w, h)
            }
            g.color = foreground
            icon.paintIcon(null, g, 0, 0)
        } finally {
            g.dispose()
        }
        return Rendered(image, latex, displayMode)
    }

    /** 语法体检，返回 null 表示 OK，否则返回错误信息。 */
    fun probe(latex: String): String? = try {
        TeXFormula(latex)
        null
    } catch (e: Throwable) {
        e.message ?: e.javaClass.simpleName
    }

    companion object {
        private const val BASE_FONT_SIZE = 16f
        const val DEFAULT_SCALE = 3.0f
    }
}
