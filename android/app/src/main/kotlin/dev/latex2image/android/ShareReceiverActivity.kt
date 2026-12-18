package dev.latex2image.android

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import dev.latex2image.core.LatexDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 系统「分享文本 -> LaTeX 图片」入口。
 *
 * Android 的 ACTION_SEND 目标不能靠 setResult 把图片回传给来源应用；
 * 所以这里渲染完成后主动拉起图片分享面板，用户可以直接转发到聊天软件。
 */
class ShareReceiverActivity : AppCompatActivity() {

    private val renderer by lazy { LatexImageRenderer() }
    private val sink by lazy { ImageSink(this) }
    private var job: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_share_receiver)
        handleShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShare(intent)
    }

    private fun handleShare(intent: Intent?) {
        val text = intent?.let {
            it.getStringExtra(Intent.EXTRA_TEXT)
                ?: it.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        }
        if (text.isNullOrBlank()) {
            fail(getString(R.string.toast_share_empty))
            return
        }
        if (!LatexDetector.looksLikeLatex(text)) {
            fail(getString(R.string.toast_clipboard_no_latex))
            return
        }

        val prefs = Prefs(this)
        sink.trimCache()
        val args = RenderArgs.from(this, prefs)
        job?.cancel()
        job = lifecycleScope.launch {
            val list = withContext(Dispatchers.Default) {
                renderer.renderAll(text, args.textSizePx, args.foreground, args.background)
            }
            if (isFinishing || isDestroyed) return@launch
            if (list.isEmpty()) {
                fail(getString(R.string.toast_render_failed))
                return@launch
            }
            val uris = list.mapIndexed { index, item ->
                val hash = item.candidate.latex.hashCode().toUInt().toString(16)
                val file = sink.cache(item.pngBytes(), "$hash-$index")
                sink.uriFor(file)
            }
            openImageChooser(uris)
        }
    }

    private fun openImageChooser(uris: List<Uri>) {
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uris.first())
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/png"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            }
        }
        val clip = ClipData.newUri(contentResolver, "LaTeX", uris.first())
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        send.clipData = clip
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        val opened = runCatching {
            startActivity(Intent.createChooser(send, getString(R.string.btn_share)))
            true
        }.getOrDefault(false)
        if (!opened) toast(getString(R.string.toast_share_failed))
        finish()
    }

    private fun fail(message: String) {
        toast(message)
        finish()
    }

    private fun toast(message: String) =
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
