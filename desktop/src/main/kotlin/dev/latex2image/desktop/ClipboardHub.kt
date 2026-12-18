package dev.latex2image.desktop

import dev.latex2image.core.ClipboardParse
import dev.latex2image.core.LatexCandidate
import dev.latex2image.core.LatexDetector
import java.awt.Toolkit
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 剪贴板中枢：轮询读取文本、写回图片、防止自己写的内容再次触发自己。
 *
 * 为什么用轮询：AWT 没有暴露 Windows 的 AddClipboardFormatListener，
 * 想要原生事件必须上 JNA。这里用 300ms 轮询 + 内容指纹去重，
 * 桌面端 CPU 开销可忽略，换来的是零额外依赖与跨平台一致行为。
 */
class ClipboardHub(
    private val pollIntervalMs: Long = 300L,
) {

    private val running = AtomicBoolean(false)
    private var thread: Thread? = null

    /** 我们自己写入剪贴板的文本指纹，用于跳过自触发。 */
    @Volatile
    private var selfWritten: String? = null

    @Volatile
    private var lastSeen: String? = null

    /** 回调在轮询线程执行，更新 UI 需自行 invokeLater。 */
    @Volatile
    var onText: ((String) -> Unit)? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        lastSeen = readText()
        thread = Thread {
            while (running.get()) {
                when (val result = readResult()) {
                    is ReadResult.Text -> {
                        val text = result.value
                        if (text != lastSeen) {
                            lastSeen = text
                            if (text == selfWritten) {
                                selfWritten = null
                            } else {
                                onText?.invoke(text)
                            }
                        }
                    }
                    // 剪贴板变成了纯图片/文件：清空文本指纹，
                    // 否则用户之后再次复制同一条公式会被误判为“没变化”。
                    ReadResult.NoText -> {
                        lastSeen = null
                        selfWritten = null
                    }
                    // 其他程序短暂占用剪贴板：保持原状态，下一轮再试。
                    ReadResult.Unavailable -> Unit
                }
                try {
                    Thread.sleep(pollIntervalMs)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
        }.apply {
            isDaemon = true
            name = "clipboard-poll"
            start()
        }
    }

    fun stop() {
        running.set(false)
        thread?.interrupt()
        thread = null
    }

    /** 把渲染结果写入剪贴板，可被任意应用 Ctrl+V。 */
    fun copyImage(render: LatexRenderer.Rendered): Boolean {
        // 我们提供的传输对象同时带 stringFlavor（原始 TeX）。先登记指纹，
        // 避免轮询线程把这张图里的文本再次当成新剪贴板内容渲染一遍。
        selfWritten = render.latex
        return try {
            clipboard().setContents(LatexTransferable(render), null)
            lastSeen = render.latex
            true
        } catch (_: Throwable) {
            selfWritten = null
            false
        }
    }

    /** 把原始 LaTeX 文本写回剪贴板（"复制代码"）。 */
    fun copyText(text: String) {
        selfWritten = text
        lastSeen = text
        try {
            clipboard().setContents(StringSelection(text), null)
        } catch (_: Throwable) {
            selfWritten = null
        }
    }

    fun parse(text: String): List<LatexCandidate> =
        (LatexDetector.detect(text) as? ClipboardParse.Renderable)?.candidates ?: emptyList()

    /** 公共读取入口：当前剪贴板里的纯文本（无则 null）。 */
    fun readText(): String? = (readResult() as? ReadResult.Text)?.value

    private fun readResult(): ReadResult = try {
        val c = clipboard()
        if (!c.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
            ReadResult.NoText
        } else {
            val text = c.getData(DataFlavor.stringFlavor) as? String
            if (text == null) ReadResult.NoText else ReadResult.Text(text)
        }
    } catch (_: Throwable) {
        ReadResult.Unavailable
    }

    private fun clipboard(): Clipboard = Toolkit.getDefaultToolkit().systemClipboard

    private sealed interface ReadResult {
        data class Text(val value: String) : ReadResult
        data object NoText : ReadResult
        data object Unavailable : ReadResult
    }
}
