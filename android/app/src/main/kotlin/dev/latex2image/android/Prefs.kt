package dev.latex2image.android

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color

/** 用户偏好。 */
class Prefs(context: Context) {

    private val sp: SharedPreferences =
        context.getSharedPreferences("latex2image", Context.MODE_PRIVATE)

    init {
        migrateOldBackground()
    }

    /** 渲染字号（sp），最终会按 density 和超采样倍数换算成像素。 */
    var textSizeSp: Float
        get() = sp.getFloat(KEY_TEXT, 20f)
        set(v) = sp.edit().putFloat(KEY_TEXT, v).apply()

    /** 是否根据公式自动生成渐变配色。 */
    var autoColor: Boolean
        get() = sp.getBoolean(KEY_AUTO_COLOR, true)
        set(v) = sp.edit().putBoolean(KEY_AUTO_COLOR, v).apply()

    /** 自定义主色（ARGB）。 */
    var foreground: Int
        get() = sp.getInt(KEY_FG, 0xFF111827.toInt())
        set(v) = sp.edit().putInt(KEY_FG, v).apply()

    /** 自定义渐变辅色（ARGB）。 */
    var accent: Int
        get() = sp.getInt(KEY_ACCENT, 0xFF7C3AED.toInt())
        set(v) = sp.edit().putInt(KEY_ACCENT, v).apply()

    /** 背景模式：auto / transparent / white / dark / custom。 */
    var backgroundMode: String
        get() = sp.getString(KEY_BG_MODE, "auto") ?: "auto"
        set(v) = sp.edit().putString(KEY_BG_MODE, v).apply()

    /** 自定义背景色（ARGB）。 */
    var backgroundColor: Int
        get() = sp.getInt(KEY_BG_COLOR, Color.WHITE)
        set(v) = sp.edit().putInt(KEY_BG_COLOR, v).apply()

    /** 是否绘制描边。 */
    var outlineEnabled: Boolean
        get() = sp.getBoolean(KEY_OUTLINE_ENABLED, true)
        set(v) = sp.edit().putBoolean(KEY_OUTLINE_ENABLED, v).apply()

    /** 描边宽度（1~8，导出时按 density 放大）。 */
    var outlineWidth: Int
        get() = sp.getInt(KEY_OUTLINE_WIDTH, 2).coerceIn(0, 8)
        set(v) = sp.edit().putInt(KEY_OUTLINE_WIDTH, v.coerceIn(0, 8)).apply()

    /** 描边色是否自动按背景明暗选择对比色。 */
    var outlineAutoColor: Boolean
        get() = sp.getBoolean(KEY_OUTLINE_AUTO, true)
        set(v) = sp.edit().putBoolean(KEY_OUTLINE_AUTO, v).apply()

    /** 自定义描边色（ARGB）。 */
    var outlineColor: Int
        get() = sp.getInt(KEY_OUTLINE_COLOR, Color.WHITE)
        set(v) = sp.edit().putInt(KEY_OUTLINE_COLOR, v).apply()

    /** 切回本应用时是否自动读取剪贴板。 */
    var autoMonitor: Boolean
        get() = sp.getBoolean(KEY_AUTO, true)
        set(v) = sp.edit().putBoolean(KEY_AUTO, v).apply()

    private fun migrateOldBackground() {
        if (!sp.contains(KEY_BG_OLD) || sp.contains(KEY_BG_MODE)) return
        val old = runCatching { sp.getInt(KEY_BG_OLD, Color.TRANSPARENT) }.getOrDefault(Color.TRANSPARENT)
        val rgb = old and 0xFFFFFF
        val mode = when {
            old == Color.TRANSPARENT -> "transparent"
            old == Color.WHITE -> "white"
            else -> "custom"
        }
        val editor = sp.edit().putString(KEY_BG_MODE, mode).remove(KEY_BG_OLD)
        if (mode == "custom") editor.putInt(KEY_BG_COLOR, 0xFF000000.toInt() or rgb)
        editor.apply()
    }

    private companion object {
        private const val KEY_TEXT = "textSizeSp"
        private const val KEY_AUTO = "autoMonitor"
        private const val KEY_AUTO_COLOR = "autoColor"
        private const val KEY_FG = "foreground"
        private const val KEY_ACCENT = "accent"
        private const val KEY_BG_OLD = "background"
        private const val KEY_BG_MODE = "backgroundMode"
        private const val KEY_BG_COLOR = "backgroundColor"
        private const val KEY_OUTLINE_ENABLED = "outlineEnabled"
        private const val KEY_OUTLINE_WIDTH = "outlineWidth"
        private const val KEY_OUTLINE_AUTO = "outlineAutoColor"
        private const val KEY_OUTLINE_COLOR = "outlineColor"
    }
}
