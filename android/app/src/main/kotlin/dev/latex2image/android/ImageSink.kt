package dev.latex2image.android

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

/** 渲染结果的落地：缓存文件（用于分享/复制）与相册（用于保存）。 */
class ImageSink(private val context: Context) {

    private val cacheDir: File by lazy {
        File(context.cacheDir, "images").apply { mkdirs() }
    }

    /** 写 PNG 到缓存目录，返回可分享的文件。 */
    fun cache(png: ByteArray, tag: String): File {
        cacheDir.mkdirs()
        val file = File(cacheDir, "latex-$tag.png")
        FileOutputStream(file).use { it.write(png) }
        return file
    }

    /** 清理旧缓存，避免长期运行堆满 /data。 */
    fun trimCache() {
        val files = cacheDir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        files.drop(MAX_CACHE).forEach { runCatching { it.delete() } }
    }

    /** 缓存文件的 content://（走 FileProvider，否则新版系统会抛 FileUriExposedException）。 */
    fun uriFor(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /**
     * 保存到系统相册。
     * API 29+ 用 MediaStore 免存储权限；24~28 需要 WRITE_EXTERNAL_STORAGE，
     * 由 MainActivity 在点击保存时申请。
     */
    fun saveToGallery(png: ByteArray, name: String): Uri? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/latex2image")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return null
            val out = openOut(uri)
            if (out == null) {
                runCatching { resolver.delete(uri, null, null) }
                return null
            }
            out.use { it.write(png) }
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                null,
                null,
            )
            uri
        } else {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "latex2image",
            )
            if (!dir.exists() && !dir.mkdirs()) return null
            val file = File(dir, name)
            FileOutputStream(file).use { it.write(png) }
            android.media.MediaScannerConnection.scanFile(
                context, arrayOf(file.absolutePath), arrayOf("image/png"), null,
            )
            Uri.fromFile(file)
        }
    }.getOrNull()

    private fun openOut(uri: Uri): OutputStream? =
        context.contentResolver.openOutputStream(uri, "w")

    private companion object {
        const val MAX_CACHE = 40
    }
}
