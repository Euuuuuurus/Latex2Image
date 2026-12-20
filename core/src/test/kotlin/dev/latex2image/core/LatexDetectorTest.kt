package dev.latex2image.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * 注意：Kotlin 字符串里的 `\$` 才是字面美元符，写 `$` 会被当模板插值。
 */
class LatexDetectorTest {

    private fun firstLatex(text: String): String? =
        (LatexDetector.detect(text) as? ClipboardParse.Renderable)?.candidates?.firstOrNull()?.latex

    @Test
    fun inlineDollarFormula() {
        val text = "其中 \$x^2 + y^2 = r^2\$ 是圆方程"
        assertEquals("x^2 + y^2 = r^2", firstLatex(text))
    }

    @Test
    fun displayDollarFormula() {
        val r = LatexDetector.detect("\$\$\\frac{a}{b}\$\$") as ClipboardParse.Renderable
        assertEquals(1, r.candidates.size)
        assertTrue(r.candidates.single().displayMode)
        assertEquals("\\frac{a}{b}", r.candidates.single().latex)
    }

    @Test
    fun bracketDelimiters() {
        assertEquals("\\sum_{i=1}^n i = \\frac{n(n+1)}{2}",
            firstLatex("\\[\\sum_{i=1}^n i = \\frac{n(n+1)}{2}\\]"))
        assertEquals("a^2", firstLatex("\\(a^2\\)"))
    }

    @Test
    fun multipleFormulasInOneText() {
        val text = "设 \$a=1\$ 且 \$b=2\$，则 \$ab=3\$"
        val r = LatexDetector.detect(text) as ClipboardParse.Renderable
        assertEquals(3, r.candidates.size)
    }

    @Test
    fun bareLatexIsAccepted() {
        assertEquals("\\frac{-b \\pm \\sqrt{b^2-4ac}}{2a}",
            firstLatex("\\frac{-b \\pm \\sqrt{b^2-4ac}}{2a}"))
    }

    @Test
    fun plainTextIsIgnored() {
        assertFalse(LatexDetector.looksLikeLatex("Hello, this is a normal sentence."))
        assertFalse(LatexDetector.looksLikeLatex("价格 \$5 和 \$6 不同"))
        assertFalse(LatexDetector.looksLikeLatex(""))
        assertFalse(LatexDetector.looksLikeLatex("   \n  "))
        assertFalse(LatexDetector.looksLikeLatex("val x = 1\nfun f() {}"))
        assertFalse(LatexDetector.looksLikeLatex("这是一段普通的中文说明文字，没有公式。"))
    }

    @Test
    fun crossLineInlineDollarIsIgnored() {
        assertFalse(LatexDetector.looksLikeLatex("first \$ line\nsecond line \$ end"))
    }

    @Test
    fun trailingPunctuationStripped() {
        assertEquals("x=y", firstLatex("\$x=y\$,"))
        assertEquals("\\alpha", firstLatex("\\(\\alpha;\\)"))
    }

    @Test
    fun zeroWidthAndNbspCleaned() {
        assertEquals("x^2", firstLatex("\$\$x\u200B^2\u00A0\$\$"))
    }

    @Test
    fun doubledBackslashFixed() {
        assertEquals("\\frac{1}{2}", firstLatex("\$\$\\\\frac{1}{2}\$\$"))
    }

    @Test
    fun beginEndEnvironmentUnwrapped() {
        assertEquals("E=mc^2", firstLatex("\\begin{equation}E=mc^2\\end{equation}"))
    }

    @Test
    fun oversizedTextIgnored() {
        val big = "x".repeat(LatexDetector.MAX_TEXT_LENGTH + 1)
        assertFalse(LatexDetector.looksLikeLatex(big))
    }

    @Test
    fun pureNumberIsNotFormula() {
        assertFalse(LatexDetector.looksLikeLatex("\$\$3.14\$\$"))
        assertFalse(LatexDetector.looksLikeLatex("\$100"))
    }

    @Test
    fun simpleEquationWithoutBackslashWorks() {
        assertEquals("a=b", firstLatex("\$a=b\$"))
    }

    @Test
    fun greekAndMatrixExamples() {
        val alpha = "\\begin{pmatrix}1&2\\\\3&4\\end{pmatrix}"
        assertEquals(alpha, firstLatex("矩阵 \$\$" + alpha + "\$\$"))
    }

    @Test
    fun autoPaletteIsStableAndAdaptsToTheme() {
        val light = AutoPalette.forFormula("\\frac{1}{2}", darkTheme = false)
        val dark = AutoPalette.forFormula("\\frac{1}{2}", darkTheme = true)
        assertEquals(3, light.size)
        assertEquals(light, AutoPalette.forFormula("\\frac{1}{2}", darkTheme = false))
        assertNotEquals(light, dark)
        assertTrue(AutoPalette.backgroundForTheme(true) != AutoPalette.backgroundForTheme(false))
        assertTrue(AutoPalette.autoOutlineForTheme(true) != AutoPalette.autoOutlineForTheme(false))
    }

    @Test
    fun autoPaletteColorsDifferAcrossFormulas() {
        val a = AutoPalette.forFormula("x^2", darkTheme = false)
        val b = AutoPalette.forFormula("\\frac{1}{2}", darkTheme = false)
        assertTrue(a != b)
    }
}
