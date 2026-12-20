package dev.latex2image.android

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import dev.latex2image.core.AutoPalette
import dev.latex2image.core.ClipboardParse
import dev.latex2image.core.LatexCandidate
import dev.latex2image.core.LatexDetector
import ru.noties.jlatexmath.JLatexMathDrawable
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * TeX -> Bitmap。
 *
 * 用 jlatexmath-android 先画到透明蒙版，再按 alpha 做渐变填充与描边。
 * 这样自动上色、描边、背景和深色模式都不会影响原引擎的字形抗锯齿。
 */
class LatexImageRenderer {

    data class Rendered(
        val candidate: LatexCandidate,
        val bitmap: Bitmap,
    ) {
        fun pngBytes(): ByteArray {
            val bos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, bos)
            return bos.toByteArray()
        }
    }

    /** 从任意文本中提取所有公式片段。 */
    fun detect(text: String): List<LatexCandidate> =
        (LatexDetector.detect(text) as? ClipboardParse.Renderable)?.candidates ?: emptyList()

    fun render(candidate: LatexCandidate, args: RenderArgs): Rendered {
        val outlinePx = if (args.outlineColor != null) args.outlineWidthPx.coerceIn(0, 24) else 0
        val pad = 8 + if (outlinePx > 0) outlinePx + 2 else 0

        val drawable = JLatexMathDrawable.builder(candidate.latex)
            .textSize(args.textSizePx)
            .color(Color.WHITE)
            .padding(0)
            .align(JLatexMathDrawable.ALIGN_CENTER)
            .build()

        val iconW = drawable.intrinsicWidth.coerceAtLeast(1)
        val iconH = drawable.intrinsicHeight.coerceAtLeast(1)
        val w = iconW + pad * 2
        val h = iconH + pad * 2

        val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(mask)
        drawable.setBounds(pad, pad, pad + iconW, pad + iconH)
        drawable.draw(canvas)

        val pixels = IntArray(w * h)
        mask.getPixels(pixels, 0, w, 0, 0, w, h)
        mask.recycle()
        val alpha = ByteArray(w * h) { i -> ((pixels[i] ushr 24) and 0xFF).toByte() }

        val outlineAlpha = if (outlinePx > 0) {
            smoothOutline(dilate(alpha, w, h, outlinePx), alpha, w, h)
        } else {
            null
        }

        val colors = when {
            args.autoColor -> AutoPalette.forFormula(candidate.latex, args.darkTheme)
                .map { it and 0xFFFFFF }
            (args.foreground and 0xFFFFFF) == (args.accent and 0xFFFFFF) ->
                listOf(args.foreground and 0xFFFFFF)
            else -> listOf(args.foreground and 0xFFFFFF, args.accent and 0xFFFFFF)
        }
        val bgArgb = args.background?.let { (0xFF shl 24) or (it and 0xFFFFFF) } ?: 0
        val outlineRgb = args.outlineColor?.let { it and 0xFFFFFF } ?: 0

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

        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(out, 0, w, 0, 0, w, h)
        return Rendered(candidate, bitmap)
    }

    fun renderAll(text: String, args: RenderArgs): List<Rendered> = detect(text).mapNotNull { c ->
        runCatching { render(c, args) }.getOrNull()
    }

    /** 写到缓存目录，供 FileProvider 分享。 */
    fun writeToCache(dir: File, rendered: Rendered, index: Int): File {
        dir.mkdirs()
        val hash = rendered.candidate.latex.hashCode().toUInt().toString(16)
        val file = File(dir, "latex-$index-$hash.png")
        FileOutputStream(file).use { it.write(rendered.pngBytes()) }
        return file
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
        val ar = (a shr 16) and 0xFF
        val ag = (a shr 8) and 0xFF
        val ab = a and 0xFF
        val br = (b shr 16) and 0xFF
        val bg = (b shr 8) and 0xFF
        val bb = b and 0xFF
        val r = (ar + (br - ar) * t).roundToInt().coerceIn(0, 255)
        val g = (ag + (bg - ag) * t).roundToInt().coerceIn(0, 255)
        val bl = (ab + (bb - ab) * t).roundToInt().coerceIn(0, 255)
        return (r shl 16) or (g shl 8) or bl
    }

    private fun composite(dst: Int, srcRgb: Int, srcAlpha: Int): Int {
        if (srcAlpha <= 0) return dst
        val dstAlpha = (dst ushr 24) and 0xFF
        if (srcAlpha == 255) return (0xFF shl 24) or srcRgb
        if (dstAlpha == 0) return (srcAlpha shl 24) or srcRgb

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
}
