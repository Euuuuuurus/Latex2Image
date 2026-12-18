package dev.latex2image.android

import android.content.Context
import android.graphics.Color

/** 从 Prefs 里取出一组渲染参数，避免各处重复计算。 */
data class RenderArgs(
    val textSizePx: Float,
    val foreground: Int,
    /** null 表示透明背景 */
    val background: Int?,
) {
    companion object {
        fun from(context: Context, prefs: Prefs = Prefs(context)): RenderArgs {
            val density = context.resources.displayMetrics.density
            // 输出高清图：字号按 density 放大，再叠加倍率，避免小屏糊
            val px = prefs.textSizeSp * density * SUPERSAMPLE
            val bg = prefs.background
            return RenderArgs(
                textSizePx = px,
                foreground = prefs.foreground,
                background = if (bg == Color.TRANSPARENT) null else bg,
            )
        }

        /** 额外超采样倍数，让导出的 PNG 在聊天软件里放大也不糊。 */
        private const val SUPERSAMPLE = 2.2f
    }
}
