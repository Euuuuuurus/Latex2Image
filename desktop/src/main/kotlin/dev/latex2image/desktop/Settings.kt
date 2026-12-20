package dev.latex2image.desktop

import java.util.prefs.Preferences

/** 用户偏好，走 java.util.prefs，在 Windows 上落到 HKCU 注册表，Linux/mac 落到文件。 */
class Settings private constructor(private val p: Preferences) {

    var enabled: Boolean
        get() = p.getBoolean(KEY_ENABLED, true)
        set(v) = p.putBoolean(KEY_ENABLED, v)

    /** 检测到公式后是否自动把图片写回剪贴板（方便直接 Ctrl+V 转发）。 */
    var autoCopyImage: Boolean
        get() = p.getBoolean(KEY_AUTO_COPY, false)
        set(v) = p.putBoolean(KEY_AUTO_COPY, v)

    /** 检测到公式后是否自动弹出预览窗口。 */
    var autoShowWindow: Boolean
        get() = p.getBoolean(KEY_AUTO_SHOW, true)
        set(v) = p.putBoolean(KEY_AUTO_SHOW, v)

    /** 是否显示系统托盘气球提示。 */
    var showNotifications: Boolean
        get() = p.getBoolean(KEY_NOTIFY, true)
        set(v) = p.putBoolean(KEY_NOTIFY, v)

    /** 界面主题：auto 跟随 Windows，light 浅色，dark 深色。 */
    var themeMode: String
        get() = p.get(KEY_THEME, "auto")
        set(v) = p.put(KEY_THEME, v)

    /** 渲染缩放倍数，1.0 ~ 6.0。 */
    var scale: Float
        get() = p.getFloat(KEY_SCALE, 3.0f)
        set(v) = p.putFloat(KEY_SCALE, v)

    /** 背景：auto / transparent / white / dark / custom。 */
    var background: String
        get() = p.get(KEY_BG, "auto")
        set(v) = p.put(KEY_BG, v)

    /** 自定义背景色 RGB，0xRRGGBB。 */
    var backgroundRgb: Int
        get() = p.getInt(KEY_BG_RGB, 0xFFFFFF)
        set(v) = p.putInt(KEY_BG_RGB, v)

    /** 单色模式下的公式颜色（或自定义渐变起点）RGB。 */
    var foregroundRgb: Int
        get() = p.getInt(KEY_FG, 0x111827)
        set(v) = p.putInt(KEY_FG, v)

    /** 自定义渐变终点 RGB；与 foregroundRgb 相同时即为单色。 */
    var accentRgb: Int
        get() = p.getInt(KEY_ACCENT, 0x7C3AED)
        set(v) = p.putInt(KEY_ACCENT, v)

    /** 是否根据公式自动生成渐变配色；开启时覆盖自定义主色/辅色。 */
    var autoColor: Boolean
        get() = p.getBoolean(KEY_AUTO_COLOR, true)
        set(v) = p.putBoolean(KEY_AUTO_COLOR, v)

    /** 是否绘制文字描边。 */
    var outlineEnabled: Boolean
        get() = p.getBoolean(KEY_OUTLINE_ENABLED, true)
        set(v) = p.putBoolean(KEY_OUTLINE_ENABLED, v)

    /** 描边宽度（输出像素），0 ~ 8。 */
    var outlineWidth: Int
        get() = p.getInt(KEY_OUTLINE_WIDTH, 2).coerceIn(0, 8)
        set(v) = p.putInt(KEY_OUTLINE_WIDTH, v.coerceIn(0, 8))

    /** 描边色是否自动按背景明暗选择对比色。 */
    var outlineAuto: Boolean
        get() = p.getBoolean(KEY_OUTLINE_AUTO, true)
        set(v) = p.putBoolean(KEY_OUTLINE_AUTO, v)

    /** 自定义描边色 RGB。 */
    var outlineRgb: Int
        get() = p.getInt(KEY_OUTLINE_RGB, 0xFFFFFF)
        set(v) = p.putInt(KEY_OUTLINE_RGB, v)

    /** 图片导出目录。 */
    var outputDir: String
        get() = p.get(KEY_OUT, System.getProperty("user.home") + java.io.File.separator + "Pictures" + java.io.File.separator + "latex2image")
        set(v) = p.put(KEY_OUT, v)

    /** 开机自启。 */
    var startOnBoot: Boolean
        get() = p.getBoolean(KEY_BOOT, false)
        set(v) = p.putBoolean(KEY_BOOT, v)

    companion object {
        private const val KEY_ENABLED = "enabled"
        private const val KEY_AUTO_COPY = "autoCopyImage"
        private const val KEY_AUTO_SHOW = "autoShowWindow"
        private const val KEY_NOTIFY = "showNotifications"
        private const val KEY_THEME = "themeMode"
        private const val KEY_SCALE = "scale"
        private const val KEY_BG = "background"
        private const val KEY_BG_RGB = "backgroundRgb"
        private const val KEY_FG = "foreground"
        private const val KEY_ACCENT = "accent"
        private const val KEY_AUTO_COLOR = "autoColor"
        private const val KEY_OUTLINE_ENABLED = "outlineEnabled"
        private const val KEY_OUTLINE_WIDTH = "outlineWidth"
        private const val KEY_OUTLINE_AUTO = "outlineAuto"
        private const val KEY_OUTLINE_RGB = "outlineRgb"
        private const val KEY_OUT = "outputDir"
        private const val KEY_BOOT = "startOnBoot"

        fun load(): Settings = Settings(Preferences.userRoot().node("/dev/latex2image"))
    }
}
