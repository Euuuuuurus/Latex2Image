package dev.latex2image.desktop

import java.awt.Image
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/**
 * 统一的"公式图片"传输对象，同时支持复制到剪贴板和拖拽到别的应用。
 *
 * 提供多种 DataFlavor 是为了最大化兼容性：
 *  - 文件列表：微信 / QQ / 资源管理器 / Word 识别最好，拖拽基本只认这个
 *  - image/png 流：浏览器、部分聊天工具
 *  - java.awt.Image：传统 Swing/AWT 应用
 *  - 纯文本（原始 LaTeX）：粘贴到编辑器时更实用
 */
class LatexTransferable(
    private val render: LatexRenderer.Rendered,
) : Transferable {

    private val png: ByteArray by lazy { render.pngBytes() }
    private val tempFile: File by lazy { Export.tempPng(render) }

    override fun getTransferDataFlavors(): Array<DataFlavor> = FLAVORS

    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = FLAVORS.any { it.equals(flavor) }

    @Throws(UnsupportedFlavorException::class)
    override fun getTransferData(flavor: DataFlavor): Any = when {
        flavor.equals(FILE_LIST) -> listOf(tempFile)
        flavor.equals(PNG) -> ByteArrayInputStream(png) as InputStream
        flavor.equals(DataFlavor.imageFlavor) -> render.image as Image
        flavor.equals(DataFlavor.stringFlavor) -> render.latex
        else -> throw UnsupportedFlavorException(flavor)
    }

    companion object {
        val PNG: DataFlavor = DataFlavor("image/png", "PNG Image")
        val FILE_LIST: DataFlavor = DataFlavor.javaFileListFlavor

        private val FLAVORS: Array<DataFlavor> = arrayOf(
            FILE_LIST, PNG, DataFlavor.imageFlavor, DataFlavor.stringFlavor,
        )
    }
}

/** 导出相关：临时文件、目标目录。 */
object Export {
    private val tmpDir = File(System.getProperty("java.io.tmpdir"), "latex2image").apply { mkdirs() }

    /** 生成一个内容寻址的临时 PNG，拖拽时作为"文件"给目标应用。 */
    fun tempPng(render: LatexRenderer.Rendered): File {
        val hash = render.latex.hashCode().toUInt().toString(16)
        val name = "latex-$hash-${render.image.width}x${render.image.height}.png"
        val f = File(tmpDir, name)
        if (!f.exists() || f.length() == 0L) {
            runCatching { javax.imageio.ImageIO.write(render.image, "png", f) }
        }
        return f
    }

    /** 带时间戳的稳定文件名，供"保存 PNG"用。 */
    fun suggestName(render: LatexRenderer.Rendered): String {
        val hash = render.latex.hashCode().toUInt().toString(16).take(8)
        val ts = java.time.LocalDateTime.now().format(
            java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
        )
        return "latex-$ts-$hash.png"
    }
}
