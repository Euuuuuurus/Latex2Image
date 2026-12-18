package dev.latex2image.android

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri

/** 剪贴板读写封装。 */
object Clipper {

    private fun cm(context: Context): ClipboardManager? =
        context.getSystemService(ClipboardManager::class.java)

    /** 当前剪贴板里的纯文本；没有则 null。 */
    fun readText(context: Context): String? {
        val manager = cm(context) ?: return null
        val clip = manager.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        val item = clip.getItemAt(0)
        return when {
            item.text != null -> item.text.toString()
            // 只把 text/* 的 URI 当作文本读；图片 URI 不是公式输入。
            item.uri != null &&
                context.contentResolver.getType(item.uri!!)?.startsWith("text/") == true ->
                readTextFromUri(context, item.uri!!)
            else -> null
        }
    }

    private fun readTextFromUri(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
    }.getOrNull()?.takeIf { it.length < 64 * 1024 }

    /**
     * 把图片写回剪贴板。
     *
     * Android 10+ 要求应用持有输入焦点才能写剪贴板，所以只在 Activity 可见时调用。
     * 走 content:// URI 而不是 Bitmap，聊天软件能直接当图片收到。
     */
    fun writeImage(context: Context, uri: Uri, label: String): Boolean {
        val manager = cm(context) ?: return false
        val mime = context.contentResolver.getType(uri) ?: "image/png"
        return runCatching {
            val item = ClipData.Item(uri)
            manager.setPrimaryClip(ClipData(label, arrayOf(mime), item))
            true
        }.recoverCatching {
            runCatching {
                manager.setPrimaryClip(ClipData.newUri(context.contentResolver, label, uri))
            }.isSuccess
        }.getOrDefault(false)
    }

    fun writeText(context: Context, text: String) {
        runCatching { cm(context)?.setPrimaryClip(ClipData.newPlainText("LaTeX", text)) }
    }
}
