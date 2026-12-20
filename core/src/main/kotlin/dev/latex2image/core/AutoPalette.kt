package dev.latex2image.core

/**
 * 公式自动上色与深色模式配色。
 *
 * 颜色用 0xAARRGGBB 整数表示，供 Windows 与 Android 共用。
 * 同一公式得到稳定配色；深色模式下把颜色略微提亮，保证在深色背景上足够醒目。
 */
object AutoPalette {

    private val palettes: List<IntArray> = listOf(
        intArrayOf(0xFF2563EB.toInt(), 0xFF0891B2.toInt(), 0xFF0D9488.toInt()), // 海洋
        intArrayOf(0xFF7C3AED.toInt(), 0xFFDB2777.toInt(), 0xFFEA580C.toInt()), // 紫霞
        intArrayOf(0xFF15803D.toInt(), 0xFF0D9488.toInt(), 0xFF2563EB.toInt()), // 森林
        intArrayOf(0xFFDC2626.toInt(), 0xFFEA580C.toInt(), 0xFF9333EA.toInt()), // 日落
        intArrayOf(0xFF4338CA.toInt(), 0xFF2563EB.toInt(), 0xFF0891B2.toInt()), // 靛蓝
        intArrayOf(0xFFBE123C.toInt(), 0xFFDB2777.toInt(), 0xFF7C3AED.toInt()), // 玫瑰
        intArrayOf(0xFF0F766E.toInt(), 0xFF0284C7.toInt(), 0xFF6D28D9.toInt()), // 极光
        intArrayOf(0xFFB45309.toInt(), 0xFFDC2626.toInt(), 0xFF7C2D12.toInt()), // 琥珀
    )

    /** 根据公式文本稳定选择一组 3 色渐变。 */
    fun forFormula(formula: String, darkTheme: Boolean): List<Int> {
        val hash = formula.hashCode()
        val index = ((hash % palettes.size) + palettes.size) % palettes.size
        return palettes[index].map { adapt(it, darkTheme) }
    }

    /** 自动背景：浅色模式白底，深色模式深蓝黑底。 */
    fun backgroundForTheme(darkTheme: Boolean): Int =
        if (darkTheme) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt()

    /**
     * 自动描边色。给了背景亮度时按背景明暗选对比色；
     * 透明背景则跟随系统深浅模式选择深/浅描边。
     */
    fun autoOutlineForTheme(darkTheme: Boolean, backgroundLuminance: Double? = null): Int {
        if (backgroundLuminance != null) {
            return if (backgroundLuminance > 0.55) 0xFF0F172A.toInt() else 0xFFF8FAFC.toInt()
        }
        return if (darkTheme) 0xFFF8FAFC.toInt() else 0xFF0F172A.toInt()
    }

    /** sRGB 相对亮度，范围 0..1。 */
    fun luminance(argb: Int): Double {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0
    }

    private fun adapt(argb: Int, darkTheme: Boolean): Int =
        if (darkTheme) mix(argb, 0xFFFFFFFF.toInt(), 0.18) else argb

    private fun mix(a: Int, b: Int, t: Double): Int {
        fun channel(shift: Int): Int {
            val ca = (a shr shift) and 0xFF
            val cb = (b shr shift) and 0xFF
            return (ca + (cb - ca) * t).toInt().coerceIn(0, 255)
        }
        val alpha = (a ushr 24) and 0xFF
        return (alpha shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
}
