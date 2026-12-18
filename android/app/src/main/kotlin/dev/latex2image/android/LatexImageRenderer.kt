package dev.latex2image.android

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import dev.latex2image.core.ClipboardParse
import dev.latex2image.core.LatexCandidate
import dev.latex2image.core.LatexDetector
import ru.noties.jlatexmath.JLatexMathDrawable
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * TeX -> Bitmap。
 *
 * 用 jlatexmath-android 的 JLatexMathDrawable：它是纯 android.graphics 实现，
 * 不碰 AWT，因此可以直接 draw 到 Bitmap 上导出 PNG。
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

    /**
     * @param scalePx 字号（像素）。想输出高清图就把它调大，例如 density * 16。
     * @param foreground 文字颜色
     * @param background 背景色；null 表示透明
     */
    fun render(
        candidate: LatexCandidate,
        scalePx: Float,
        foreground: Int = Color.BLACK,
        background: Int? = null,
        padding: Int = 12,
    ): Rendered {
        val builder = JLatexMathDrawable.builder(candidate.latex)
            .textSize(scalePx)
            .color(foreground)
            .padding(padding)
            .align(JLatexMathDrawable.ALIGN_CENTER)
        if (background != null) builder.background(background)

        val drawable = builder.build()
        val w = drawable.intrinsicWidth.coerceAtLeast(1)
        val h = drawable.intrinsicHeight.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, w, h)
        drawable.draw(canvas)
        return Rendered(candidate, bitmap)
    }

    fun renderAll(
        text: String,
        scalePx: Float,
        foreground: Int = Color.BLACK,
        background: Int? = null,
    ): List<Rendered> = detect(text).mapNotNull { c ->
        runCatching { render(c, scalePx, foreground, background) }.getOrNull()
    }

    /** 写到缓存目录，供 FileProvider 分享。 */
    fun writeToCache(dir: File, rendered: Rendered, index: Int): File {
        dir.mkdirs()
        val hash = rendered.candidate.latex.hashCode().toUInt().toString(16)
        val file = File(dir, "latex-$index-$hash.png")
        FileOutputStream(file).use { it.write(rendered.pngBytes()) }
        return file
    }
}
