package dev.latex2image.android

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import dev.latex2image.android.LatexImageRenderer.Rendered
import dev.latex2image.core.LatexDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 主界面：输入 / 读剪贴板 -> 渲染 -> 分享、复制、存相册。
 *
 * Android 10+ 只允许持有输入焦点的应用读取剪贴板，所以本应用不会假装能
 * 在后台监听：切回本界面时自动补抓一次；快捷磁贴则先唤起界面，等拿到焦点
 * 后再读取并直接打开转发面板。另一个可靠入口是系统分享（ShareReceiverActivity）。
 */
class MainActivity : AppCompatActivity() {

    private val renderer by lazy { LatexImageRenderer() }
    private lateinit var prefs: Prefs
    private lateinit var sink: ImageSink

    private lateinit var input: TextInputEditText
    private lateinit var results: LinearLayout
    private lateinit var statusText: TextView

    private var rendered: List<Rendered> = emptyList()
    private var renderJob: Job? = null
    private var lastHandled: String? = null
    private var lastObservedClipboard: String? = null

    private var captureOnFocus = false
    private var shareAfterCapture = false
    private var hasWindowFocusNow = false
    private var listenerRegistered = false

    private val clipboardManager by lazy { getSystemService(ClipboardManager::class.java) }

    /** 本界面持有焦点期间，输入法/浮窗更新剪贴板时也能立即响应。 */
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (hasWindowFocusNow && ::prefs.isInitialized && prefs.autoMonitor) {
            captureClipboard(force = false, thenShare = false)
        }
    }

    private var pendingSave: Rendered? = null
    private val askStoragePermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val pending = pendingSave
            pendingSave = null
            when {
                granted && pending != null -> saveNow(pending)
                pending != null -> toast(getString(R.string.toast_storage_denied))
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)
        sink = ImageSink(this)
        sink.trimCache()

        input = findViewById(R.id.input)
        results = findViewById(R.id.results)
        statusText = findViewById(R.id.status)

        captureOnFocus = intent?.getBooleanExtra(EXTRA_CAPTURE_ON_FOCUS, false) == true
        shareAfterCapture = captureOnFocus && intent?.getBooleanExtra(EXTRA_AUTO_SHARE, false) == true

        findViewById<MaterialSwitch>(R.id.swAuto).apply {
            isChecked = prefs.autoMonitor
            setOnCheckedChangeListener { _, checked ->
                prefs.autoMonitor = checked
                if (checked) captureClipboard(force = false, thenShare = false)
                refreshStatus()
            }
        }
        findViewById<MaterialButton>(R.id.btnRender).setOnClickListener {
            renderText(input.text?.toString().orEmpty())
        }
        findViewById<MaterialButton>(R.id.btnPaste).setOnClickListener { pasteFromClipboard() }
        findViewById<MaterialButton>(R.id.btnClear).setOnClickListener {
            input.setText("")
            clearResults()
        }

        refreshStatus()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val requested = intent.getBooleanExtra(EXTRA_CAPTURE_ON_FOCUS, false)
        if (requested) {
            captureOnFocus = true
            shareAfterCapture = intent.getBooleanExtra(EXTRA_AUTO_SHARE, false)
            if (hasWindowFocusNow) captureOnWindowFocus()
        }
    }

    override fun onResume() {
        super.onResume()
        if (!listenerRegistered) {
            clipboardManager?.addPrimaryClipChangedListener(clipListener)
            listenerRegistered = true
        }
    }

    override fun onPause() {
        if (listenerRegistered) {
            clipboardManager?.removePrimaryClipChangedListener(clipListener)
            listenerRegistered = false
        }
        hasWindowFocusNow = false
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        hasWindowFocusNow = hasFocus
        if (hasFocus) captureOnWindowFocus()
    }

    /**
     * 回到前台后的自动补抓。
     *
     * 用 lastObservedClipboard 比较，避免从分享面板/权限弹窗返回时把用户
     * 手动输入的内容又覆盖成剪贴板里的旧公式；磁贴入口则会显式 force。
     */
    private fun captureOnWindowFocus() {
        val force = captureOnFocus
        val thenShare = force && shareAfterCapture
        captureOnFocus = false
        shareAfterCapture = false

        if (force) {
            captureClipboard(force = true, thenShare = thenShare)
            return
        }
        if (!prefs.autoMonitor) return

        val text = Clipper.readText(this)
        if (text.isNullOrBlank()) {
            lastObservedClipboard = null
            return
        }
        val changed = text != lastObservedClipboard
        lastObservedClipboard = text
        if (changed && text != lastHandled && LatexDetector.looksLikeLatex(text)) {
            input.setText(text)
            renderText(text)
        }
    }

    private fun captureClipboard(force: Boolean, thenShare: Boolean) {
        val text = Clipper.readText(this)
        if (text.isNullOrBlank()) {
            lastObservedClipboard = null
            if (force) toast(getString(R.string.toast_clipboard_empty))
            return
        }
        lastObservedClipboard = text
        if (!LatexDetector.looksLikeLatex(text)) {
            if (force) toast(getString(R.string.toast_clipboard_no_latex))
            return
        }
        if (text == lastHandled) {
            if (thenShare) rendered.firstOrNull()?.let(::share)
            return
        }
        input.setText(text)
        renderText(text, thenShare = thenShare)
    }

    private fun pasteFromClipboard() {
        val text = Clipper.readText(this)
        if (text.isNullOrBlank()) {
            toast(getString(R.string.toast_clipboard_empty))
            return
        }
        lastObservedClipboard = text
        input.setText(text)
        renderText(text)
    }

    /**
     * @param thenShare 渲染完直接拉起系统分享面板（快捷磁贴路径用）
     */
    private fun renderText(text: String, thenShare: Boolean = false) {
        if (text.isBlank()) {
            clearResults()
            return
        }
        lastHandled = text
        val args = RenderArgs.from(this, prefs)
        statusText.text = "…"
        renderJob?.cancel()
        renderJob = lifecycleScope.launch {
            val list = withContext(Dispatchers.Default) {
                renderer.renderAll(text, args.textSizePx, args.foreground, args.background)
            }
            if (isFinishing || isDestroyed) return@launch
            rendered = list
            results.removeAllViews()
            if (list.isEmpty()) {
                statusText.text = getString(R.string.status_no_latex)
                if (thenShare) toast(getString(R.string.toast_clipboard_no_latex))
                return@launch
            }
            list.forEach { r -> results.addView(buildItem(r)) }
            refreshStatus()
            if (thenShare) share(list.first())
        }
    }

    private fun buildItem(r: Rendered): android.view.View {
        val view = LayoutInflater.from(this).inflate(R.layout.item_result, results, false)
        view.findViewById<ImageView>(R.id.image).setImageBitmap(r.bitmap)
        view.findViewById<TextView>(R.id.latex).text = r.candidate.latex
        view.findViewById<MaterialButton>(R.id.btnShare).setOnClickListener { share(r) }
        view.findViewById<MaterialButton>(R.id.btnCopy).setOnClickListener { copy(r) }
        view.findViewById<MaterialButton>(R.id.btnSave).setOnClickListener { save(r) }
        return view
    }

    private fun share(r: Rendered) {
        val uri = uriFor(r)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(contentResolver, "LaTeX", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, getString(R.string.btn_share)))
    }

    private fun copy(r: Rendered) {
        if (Clipper.writeImage(this, uriFor(r), "LaTeX")) {
            lastObservedClipboard = null
            toast(getString(R.string.toast_copied))
        } else {
            toast(getString(R.string.toast_copy_failed))
        }
    }

    private fun save(r: Rendered) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingSave = r
            askStoragePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        saveNow(r)
    }

    private fun saveNow(r: Rendered) {
        val name = "latex-" + System.currentTimeMillis() + ".png"
        val saved = sink.saveToGallery(r.pngBytes(), name)
        toast(getString(if (saved != null) R.string.toast_saved else R.string.toast_save_failed))
    }

    private fun uriFor(r: Rendered): Uri {
        val tag = r.candidate.latex.hashCode().toUInt().toString(16)
        return sink.uriFor(sink.cache(r.pngBytes(), tag))
    }

    private fun clearResults() {
        renderJob?.cancel()
        rendered = emptyList()
        lastHandled = null
        results.removeAllViews()
        statusText.text = getString(R.string.status_ready)
    }

    private fun refreshStatus() {
        val n = rendered.size
        statusText.text = when {
            n > 0 -> getString(R.string.status_rendered, n)
            prefs.autoMonitor -> getString(R.string.status_monitoring)
            else -> getString(R.string.status_ready)
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    companion object {
        const val EXTRA_CAPTURE_ON_FOCUS = "capture_on_focus"
        const val EXTRA_AUTO_SHARE = "auto_share"
    }
}
