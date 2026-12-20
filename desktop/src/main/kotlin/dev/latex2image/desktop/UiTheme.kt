package dev.latex2image.desktop

import java.awt.Color

/** 桌面界面的浅色/深色配色。 */
data class UiTheme(
    val dark: Boolean,
    val background: Color,
    val panel: Color,
    val surface: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val input: Color,
    val canvas: Color,
    val checkerA: Color,
    val checkerB: Color,
    val ok: Color,
    val danger: Color,
) {
    fun mutedHtml(): String = "#%06X".format(muted.rgb and 0xFFFFFF)

    companion object {
        private val lightTheme = UiTheme(
            dark = false,
            background = Color(0xFFF8FAFC.toInt()),
            panel = Color(0xFFFFFFFF.toInt()),
            surface = Color(0xFFF1F5F9.toInt()),
            border = Color(0xFFCBD5E1.toInt()),
            text = Color(0xFF0F172A.toInt()),
            muted = Color(0xFF64748B.toInt()),
            accent = Color(0xFF2563EB.toInt()),
            input = Color(0xFFFFFFFF.toInt()),
            canvas = Color(0xFFF1F5F9.toInt()),
            checkerA = Color(0xFFFFFFFF.toInt()),
            checkerB = Color(0xFFE2E8F0.toInt()),
            ok = Color(0xFF15803D.toInt()),
            danger = Color(0xFFB91C1C.toInt()),
        )

        private val darkTheme = UiTheme(
            dark = true,
            background = Color(0xFF0B1220.toInt()),
            panel = Color(0xFF111827.toInt()),
            surface = Color(0xFF1F2937.toInt()),
            border = Color(0xFF374151.toInt()),
            text = Color(0xFFF8FAFC.toInt()),
            muted = Color(0xFF94A3B8.toInt()),
            accent = Color(0xFF60A5FA.toInt()),
            input = Color(0xFF0F172A.toInt()),
            canvas = Color(0xFF0B1220.toInt()),
            checkerA = Color(0xFF1F2937.toInt()),
            checkerB = Color(0xFF334155.toInt()),
            ok = Color(0xFF4ADE80.toInt()),
            danger = Color(0xFFF87171.toInt()),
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
