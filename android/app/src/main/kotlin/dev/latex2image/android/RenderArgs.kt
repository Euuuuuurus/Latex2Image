package dev.latex2image.android

import android.content.Context
import android.content.res.Configuration
import dev.latex2image.core.AutoPalette
import kotlin.math.roundToInt

/** 一次渲染需要的样式参数，集中处理深浅模式、自动配色、背景与描边。 */
data class RenderArgs(
    val textSizePx: Float,
    val autoColor: Boolean,
    val foreground: Int,
    val accent: Int,
    /** null 表示透明背景 */
    val background: Int?,
    /** null 表示不描边 */
    val outlineColor: Int?,
    val outlineWidthPx: Int,
    val darkTheme: Boolean,
) {
    companion object {
        fun from(context: Context, prefs: Prefs = Prefs(context)): RenderArgs {
            val density = context.resources.displayMetrics.density
            val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            val textSize = prefs.textSizeSp * density * SUPERSAMPLE

            val background = when (prefs.backgroundMode) {
                "transparent" -> null
                "white" -> 0xFFFFFFFF.toInt()
                "dark" -> AutoPalette.backgroundForTheme(true)
                "custom" -> 0xFF000000.toInt() or (prefs.backgroundColor and 0xFFFFFF)
                else -> AutoPalette.backgroundForTheme(night)
            }

            val backgroundIsDark = background?.let { AutoPalette.luminance(it) < 0.5 } ?: night
            val outlineWidth = if (prefs.outlineEnabled) {
                (prefs.outlineWidth * density).roundToInt().coerceIn(1, 24)
            } else {
                0
            }
            val outlineColor = if (outlineWidth <= 0) {
                null
            } else if (prefs.outlineAutoColor) {
                AutoPalette.autoOutlineForTheme(night, background?.let { AutoPalette.luminance(it) })
            } else {
                0xFF000000.toInt() or (prefs.outlineColor and 0xFFFFFF)
            }

            return RenderArgs(
                textSizePx = textSize,
                autoColor = prefs.autoColor,
                foreground = prefs.foreground,
                accent = prefs.accent,
                background = background,
                outlineColor = outlineColor,
                outlineWidthPx = outlineWidth,
                darkTheme = backgroundIsDark,
            )
        }

        /** 额外超采样倍数，让导出的 PNG 在聊天软件里放大也不糊。 */
        private const val SUPERSAMPLE = 2.2f
    }
}
