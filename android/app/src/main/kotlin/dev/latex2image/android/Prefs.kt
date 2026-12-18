package dev.latex2image.android

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color

/** 用户偏好。 */
class Prefs(context: Context) {

    private val sp: SharedPreferences =
        context.getSharedPreferences("latex2image", Context.MODE_PRIVATE)

    /** 渲染字号（sp），最终会按 density 和超采样倍数换算成像素。 */
    var textSizeSp: Float
        get() = sp.getFloat(KEY_TEXT, 20f)
        set(v) = sp.edit().putFloat(KEY_TEXT, v).apply()

    /** 文字颜色。 */
    var foreground: Int
        get() = sp.getInt(KEY_FG, Color.BLACK)
        set(v) = sp.edit().putInt(KEY_FG, v).apply()

    /** 背景：Color.TRANSPARENT 表示透明，其余为具体颜色。 */
    var background: Int
        get() = sp.getInt(KEY_BG, Color.TRANSPARENT)
        set(v) = sp.edit().putInt(KEY_BG, v).apply()

    /** 切回本应用时是否自动读取剪贴板。 */
    var autoMonitor: Boolean
        get() = sp.getBoolean(KEY_AUTO, true)
        set(v) = sp.edit().putBoolean(KEY_AUTO, v).apply()

    private companion object {
        private const val KEY_TEXT = "textSizeSp"
        private const val KEY_FG = "foreground"
        private const val KEY_BG = "background"
        private const val KEY_AUTO = "autoMonitor"
    }
}
