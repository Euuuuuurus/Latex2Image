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
import kotlin.math.roundToInt

/**
 * TeX 字符串 -> 位图。基于 JLaTeXMath（纯 Java2D，离线，无需安装 LaTeX 发行版）。
 *
 * 先渲染透明 alpha 蒙版，再按蒙版进行渐变上色和描边，因此文字边缘仍然保留
 * JLaTeXMath 的抗锯齿质量，同时支持任意多段颜色和自定义描边。
 */
class LatexRenderer {

    data class RenderStyle(
        /** 渐变颜色，单色时只给 1 个；为空时退回黑色。 */
        val colors: List<Color> = listOf(Color(0x111111)),
        /** null 表示透明背景。 */
        val background: Color? = null,
        val outlineColor: Color? = null,
        /** 描边宽度，单位为输出像素。 */
        val outlineWidth: Float = 0f,
    )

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
    ): Rendered = render(
        latex,
        displayMode,
        scale,
        RenderStyle(colors = listOf(foreground), background = background),
    )

    fun render(
        latex: String,
        displayMode: Boolean,
        scale: Float,
        style: RenderStyle,
    ): Rendered {
        val texStyle = if (displayMode) TeXConstants.STYLE_DISPLAY else TeXConstants.STYLE_TEXT
        val formula = TeXFormula(latex)
        val icon = formula.createTeXIcon(texStyle, BASE_FONT_SIZE * scale)
        icon.insets = Insets(0, 0, 0, 0)

        val outlinePx = if (style.outlineColor != null) {
            style.outlineWidth.roundToInt().coerceIn(0, 24)
        } else {
            0
        }
        val pad = 8 + if (outlinePx > 0) outlinePx + 2 else 0
        val w = maxOf(1, icon.iconWidth + pad * 2)
        val h = maxOf(1, icon.iconHeight + pad * 2)

        // 1. 用白色绘制公式蒙版；之后只读取 alpha，不再依赖具体前景色。
        val mask = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val mg = mask.createGraphics()
        try {
            mg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            mg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            mg.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            mg.color = Color.WHITE
            icon.paintIcon(null, mg, pad, pad)
        } finally {
            mg.dispose()
        }

        val maskPixels = IntArray(w * h)
        mask.getRGB(0, 0, w, h, maskPixels, 0, w)
        val alpha = ByteArray(w * h) { i -> ((maskPixels[i] ushr 24) and 0xFF).toByte() }

        // 2. 圆形膨胀得到描边蒙版，再做一次 3x3 平滑改善外缘锯齿。
        val outlineAlpha = if (outlinePx > 0) {
            smoothOutline(dilate(alpha, w, h, outlinePx), alpha, w, h)
        } else {
            null
        }

        val colors = style.colors.ifEmpty { listOf(Color(0x111111)) }
            .map { it.rgb and 0xFFFFFF }
        val bgArgb = style.background?.let { (0xFF shl 24) or (it.rgb and 0xFFFFFF) } ?: 0
        val outlineRgb = style.outlineColor?.let { it.rgb and 0xFFFFFF } ?: 0

        // 3. 逐像素合成：背景 -> 描边 -> 渐变填充。
        val out = IntArray(w * h)
        val invW = if (w > 1) 1f / (w - 1) else 0f
        val invH = if (h > 1) 1f / (h - 1) else 0f
        for (y in 0 until h) {
            val row = y * w
            val ty = y * invH
            for (x in 0 until w) {
                val idx = row + x
                var pixel = bgArgb

                val oa = outlineAlpha?.let { it[idx].toInt() and 0xFF } ?: 0
                if (oa > 0) pixel = composite(pixel, outlineRgb, oa)

                val fa = alpha[idx].toInt() and 0xFF
                if (fa > 0) {
                    val t = ((x * invW) * 0.82f + ty * 0.18f).coerceIn(0f, 1f)
                    pixel = composite(pixel, gradientColor(colors, t), fa)
                }
                out[idx] = pixel
            }
        }

        val image = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        image.setRGB(0, 0, w, h, out, 0, w)
        return Rendered(image, latex, displayMode)
    }

    /** 语法体检，返回 null 表示 OK，否则返回错误信息。 */
    fun probe(latex: String): String? = try {
        TeXFormula(latex)
        null
    } catch (e: Throwable) {
        e.message ?: e.javaClass.simpleName
    }

    private fun dilate(alpha: ByteArray, w: Int, h: Int, radius: Int): ByteArray {
        val result = ByteArray(w * h)
        val offsets = ArrayList<Int>(radius * radius * 4)
        for (dy in -radius..radius) {
            for (dx in -radius..radius) {
                if (dx * dx + dy * dy <= radius * radius) offsets += (dy shl 16) or (dx and 0xFFFF)
            }
        }
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val a = alpha[row + x].toInt() and 0xFF
                if (a == 0) continue
                for (encoded in offsets) {
                    val dx = encoded.toShort().toInt()
                    val dy = (encoded shr 16).toShort().toInt()
                    val xx = x + dx
                    val yy = y + dy
                    if (xx !in 0 until w || yy !in 0 until h) continue
                    val i = yy * w + xx
                    val old = result[i].toInt() and 0xFF
                    if (a > old) result[i] = a.toByte()
                }
            }
        }
        return result
    }

    /** 只平滑公式外侧的描边边界，保留公式内部的实心描边。 */
    private fun smoothOutline(outline: ByteArray, alpha: ByteArray, w: Int, h: Int): ByteArray {
        if (w < 3 || h < 3) return outline
        val copy = outline.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                if ((alpha[idx].toInt() and 0xFF) != 0) continue
                var sum = 0
                for (dy in -1..1) {
                    val r = (y + dy) * w
                    for (dx in -1..1) sum += outline[r + x + dx].toInt() and 0xFF
                }
                copy[idx] = (sum / 9).toByte()
            }
        }
        return copy
    }

    private fun gradientColor(colors: List<Int>, t: Float): Int {
        if (colors.size == 1) return colors[0]
        val segments = colors.size - 1
        val scaled = t * segments
        if (scaled >= segments) return colors.last()
        val i = scaled.toInt().coerceIn(0, segments - 1)
        return lerpRgb(colors[i], colors[i + 1], scaled - i)
    }

    private fun lerpRgb(a: Int, b: Int, t: Float): Int {
        val r = (((a shr 16) and 0xFF) + (((b shr 16) and 0xFF) - ((a shr 16) and 0xFF)) * t).roundToInt().coerceIn(0, 255)
        val g = (((a shr 8) and 0xFF) + (((b shr 8) and 0xFF) - ((a shr 8) and 0xFF)) * t).roundToInt().coerceIn(0, 255)
        val bl = ((a and 0xFF) + ((b and 0xFF) - (a and 0xFF)) * t).roundToInt().coerceIn(0, 255)
        return (r shl 16) or (g shl 8) or bl
    }

    /** 将不透明前景色按 srcA 合成到 dst 上，保留正确 alpha。 */
    private fun composite(dst: Int, srcRgb: Int, srcAlpha: Int): Int {
        if (srcAlpha <= 0) return dst
        val dstAlpha = (dst ushr 24) and 0xFF
        if (dstAlpha == 0 && srcAlpha == 255) return (0xFF shl 24) or srcRgb
        if (dstAlpha == 255 && srcAlpha == 255) return (0xFF shl 24) or srcRgb

        val sa = srcAlpha / 255f
        val da = dstAlpha / 255f
        val outA = sa + da * (1f - sa)
        if (outA <= 0f) return 0
        val inv = 1f / outA
        fun blend(shift: Int): Int {
            val s = (srcRgb shr shift) and 0xFF
            val d = (dst shr shift) and 0xFF
            return ((s * sa + d * da * (1f - sa)) * inv).roundToInt().coerceIn(0, 255)
        }
        val a = (outA * 255f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (blend(16) shl 16) or (blend(8) shl 8) or blend(0)
    }

    companion object {
        private const val BASE_FONT_SIZE = 16f
        const val DEFAULT_SCALE = 3.0f
    }
}
