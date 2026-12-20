package dev.latex2image.desktop

import java.awt.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LatexRendererTest {

    private val renderer = LatexRenderer()

    @Test
    fun gradientAndOutlineRenderCorrectly() {
        val plain = renderer.render(
            "x^2",
            displayMode = true,
            scale = 2f,
            style = LatexRenderer.RenderStyle(colors = listOf(Color.BLACK)),
        )
        val styled = renderer.render(
            "\\frac{a}{b}+\\sum_{i=1}^{n} i",
            displayMode = true,
            scale = 2f,
            style = LatexRenderer.RenderStyle(
                colors = listOf(Color(0x2563EB), Color(0xDB2777)),
                background = Color.WHITE,
                outlineColor = Color(0x0F172A),
                outlineWidth = 3f,
            ),
        )

        assertTrue(styled.image.width > plain.image.width)
        assertEquals(0xFFFFFFFF.toInt(), styled.image.getRGB(0, 0))

        val rgb = HashSet<Int>()
        for (y in 0 until styled.image.height) {
            for (x in 0 until styled.image.width) {
                val argb = styled.image.getRGB(x, y)
                if ((argb ushr 24) == 0xFF) rgb += (argb and 0xFFFFFF)
            }
        }
        // 渐变会生成大量不同 RGB；纯单色渲染不会。
        assertTrue(rgb.size > 50, "expected gradient colors, got ${rgb.size}")
    }

    @Test
    fun transparentOutlineHasSoftAlphaEdge() {
        val rendered = renderer.render(
            "E=mc^2",
            displayMode = true,
            scale = 2f,
            style = LatexRenderer.RenderStyle(
                colors = listOf(Color(0x2563EB)),
                background = null,
                outlineColor = Color.WHITE,
                outlineWidth = 3f,
            ),
        )

        var transparent = 0
        var semi = 0
        var opaque = 0
        var outlinePixels = 0
        for (y in 0 until rendered.image.height) {
            for (x in 0 until rendered.image.width) {
                val argb = rendered.image.getRGB(x, y)
                when ((argb ushr 24) and 0xFF) {
                    0 -> transparent++
                    255 -> opaque++
                    else -> semi++
                }
                if (argb == 0xFFFFFFFF.toInt()) outlinePixels++
            }
        }

        assertEquals(0, rendered.image.getRGB(0, 0) ushr 24)
        assertTrue(transparent > 0)
        assertTrue(semi > 0, "outline should have antialiased edge pixels")
        assertTrue(opaque > 0)
        assertTrue(outlinePixels > 0, "expected pure white outline pixels")
    }
}
