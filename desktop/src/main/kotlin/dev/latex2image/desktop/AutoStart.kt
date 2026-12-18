package dev.latex2image.desktop

import java.io.File

/**
 * Windows 开机自启：写 HKCU 的 Run 键。
 * 用 reg.exe，避免引入 JNA 之类的依赖。非 Windows 平台静默忽略。
 */
object AutoStart {

    private const val APP_NAME = "LaTeX2Image"
    private val isWindows = System.getProperty("os.name", "").lowercase().contains("win")

    fun isSupported(): Boolean = isWindows

    fun install(): Boolean {
        if (!isWindows) return false
        val cmd = launchCommand() ?: return false
        return reg("add", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run",
            "/v", APP_NAME, "/t", "REG_SZ", "/d", cmd, "/f")
    }

    fun uninstall(): Boolean {
        if (!isWindows) return false
        return reg("delete", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run",
            "/v", APP_NAME, "/f")
    }

    fun isInstalled(): Boolean {
        if (!isWindows) return false
        return regQuery()
    }

    private fun regQuery(): Boolean = try {
        val pb = ProcessBuilder("reg", "query",
            "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run", "/v", APP_NAME)
        pb.redirectErrorStream(true)
        val proc = pb.start()
        val text = proc.inputStream.bufferedReader().readText()
        proc.waitFor() == 0 && text.contains(APP_NAME)
    } catch (_: Exception) {
        false
    }

    /**
     * 优先使用 jpackage 生成的 exe；开发环境下回退到 java -jar。
     */
    private fun launchCommand(): String? {
        val exe = System.getProperty("jpackage.app-image-dir", "")
        val appPath = System.getProperty("jpackage.app-path", "")
        if (appPath.isNotBlank() && File(appPath).exists()) return "\"$appPath\""
        if (exe.isNotBlank() && File(exe).exists()) return "\"$exe\""

        val jar = System.getProperty("latex2image.jar")
        if (!jar.isNullOrBlank() && File(jar).exists()) {
            val java = ProcessHandle.current().info().command().orElse(null)
                ?: "javaw.exe"
            return "\"$java\" -jar \"$jar\""
        }
        return null
    }

    private fun reg(vararg args: String): Boolean = try {
        val pb = ProcessBuilder(*args)
        pb.redirectErrorStream(true)
        val proc = pb.start()
        proc.inputStream.bufferedReader().readText()
        proc.waitFor() == 0
    } catch (_: Exception) {
        false
    }
}
