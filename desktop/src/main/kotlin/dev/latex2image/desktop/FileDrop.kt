package dev.latex2image.desktop

import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDropEvent
import java.io.File
import javax.swing.SwingUtilities

/**
 * 反向拖拽：把 .tex/.txt/.md 文件或纯文本拖进窗口，直接渲染。
 */
class FileDrop(private val state: AppState) : DropTargetAdapter() {

    override fun drop(event: DropTargetDropEvent) {
        try {
            event.acceptDrop(DnDConstants.ACTION_COPY)
            val tr: Transferable = event.transferable ?: run {
                event.dropComplete(false); return
            }

            if (tr.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                @Suppress("UNCHECKED_CAST")
                val files = tr.getTransferData(DataFlavor.javaFileListFlavor) as List<File>
                val texts = files.filter { it.isFile && it.extension.lowercase() in TEXT_EXT }
                    .mapNotNull { f -> runCatching { f.readText(Charsets.UTF_8) }.getOrNull() }
                if (texts.isNotEmpty()) {
                    val joined = texts.joinToString("\n\n")
                    SwingUtilities.invokeLater { state.handleText(joined) }
                    event.dropComplete(true)
                    return
                }
            }

            if (tr.isDataFlavorSupported(DataFlavor.stringFlavor)) {
                val text = tr.getTransferData(DataFlavor.stringFlavor) as? String
                if (!text.isNullOrBlank()) {
                    SwingUtilities.invokeLater { state.handleText(text) }
                    event.dropComplete(true)
                    return
                }
            }
            event.dropComplete(false)
        } catch (_: Throwable) {
            event.dropComplete(false)
        }
    }

    private companion object {
        val TEXT_EXT = setOf("txt", "tex", "md", "markdown", "latex", "ast")
    }
}
