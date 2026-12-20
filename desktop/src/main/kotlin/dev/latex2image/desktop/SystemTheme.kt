package dev.latex2image.desktop

import java.util.concurrent.TimeUnit

/**
 * 读取 Windows 的"应用使用浅色主题"设置。
 *
 * Java/Swing 没有跨平台的系统深色模式 API，直接读 HKCU 下的 Personalize 键
 * 最可靠；非 Windows 环境返回浅色，主题仍可在界面里手动切换。
 */
object SystemTheme {

    private val isWindows = System.getProperty("os.name", "").lowercase().contains("win")

    fun isDark(): Boolean {
        if (!isWindows) return false
        return runCatching {
            val proc = ProcessBuilder(
                "reg.exe", "query",
                "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
                "/v", "AppsUseLightTheme",
            ).redirectErrorStream(true).start()
            val output = proc.inputStream.bufferedReader().use { it.readText() }
            proc.waitFor(2, TimeUnit.SECONDS)
            val match = Regex("""AppsUseLightTheme\s+REG_DWORD\s+0x([0-9a-fA-F]+)""")
                .find(output)
            match?.groupValues?.getOrNull(1)?.toIntOrNull(16) == 0
        }.getOrDefault(false)
    }
}
