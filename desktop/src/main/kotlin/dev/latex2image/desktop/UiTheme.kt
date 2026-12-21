package dev.latex2image.desktop

import java.awt.Color

/** 桌面界面的浅色/深色配色。 */
data class UiTheme(
    val dark: Boolean,
    val background: Color,
    val panel: Color,
    val surface: Color,
    val surfaceHover: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val accentAlt: Color,
    val input: Color,
    val canvas: Color,
    val checkerA: Color,
    val checkerB: Color,
    val ok: Color,
    val danger: Color,
    val shadow: Color,
) {
    fun mutedHtml(): String = "#%06X".format(muted.rgb and 0xFFFFFF)

    companion object {
        private val lightTheme = UiTheme(
            dark = false,
            background = Color(0xFFF3F6FB.toInt()),
            panel = Color(0xFFFFFFFF.toInt()),
            surface = Color(0xFFEEF3FA.toInt()),
            surfaceHover = Color(0xFFE2EAF5.toInt()),
            border = Color(0xFFD7E0EE.toInt()),
            text = Color(0xFF0F172A.toInt()),
            muted = Color(0xFF64748B.toInt()),
            accent = Color(0xFF2563EB.toInt()),
            accentAlt = Color(0xFF7C3AED.toInt()),
            input = Color(0xFFFFFFFF.toInt()),
            canvas = Color(0xFFF8FAFD.toInt()),
            checkerA = Color(0xFFFFFFFF.toInt()),
            checkerB = Color(0xFFE6ECF7.toInt()),
            ok = Color(0xFF059669.toInt()),
            danger = Color(0xFFDC2626.toInt()),
            shadow = Color(15, 23, 42, 28),
        )

        private val darkTheme = UiTheme(
            dark = true,
            background = Color(0xFF070B14.toInt()),
            panel = Color(0xFF0F1523.toInt()),
            surface = Color(0xFF171F30.toInt()),
            surfaceHover = Color(0xFF202A3E.toInt()),
            border = Color(0xFF273247.toInt()),
            text = Color(0xFFF8FAFC.toInt()),
            muted = Color(0xFF94A3B8.toInt()),
            accent = Color(0xFF60A5FA.toInt()),
            accentAlt = Color(0xFFA78BFA.toInt()),
            input = Color(0xFF0B111D.toInt()),
            canvas = Color(0xFF0A101B.toInt()),
            checkerA = Color(0xFF172033.toInt()),
            checkerB = Color(0xFF263149.toInt()),
            ok = Color(0xFF4ADE80.toInt()),
            danger = Color(0xFFFB7185.toInt()),
            shadow = Color(0, 0, 0, 96),
        )

        @Volatile
        private var systemDark: Boolean = SystemTheme.isDark()

        @Volatile
        private var activeDark: Boolean = systemDark

        fun current(): UiTheme = if (activeDark) darkTheme else lightTheme

        fun isSystemDark(): Boolean = systemDark

        /** 返回是否发生变化，便于调用方决定是否重绘。 */
        fun updateSystemDark(value: Boolean): Boolean {
            if (systemDark == value) return false
            systemDark = value
            return true
        }

        fun setActiveDark(value: Boolean): Boolean {
            if (activeDark == value) return false
            activeDark = value
            return true
        }

        fun resolve(mode: String): Boolean = when (mode) {
            "dark" -> true
            "light" -> false
            else -> systemDark
        }
    }
}