package dev.latex2image.desktop

import dev.latex2image.core.AutoPalette
import dev.latex2image.core.LatexCandidate
import java.awt.Color
import java.beans.PropertyChangeListener
import java.beans.PropertyChangeSupport

/**
 * 全局应用状态：剪贴板文本 -> 候选片段 -> 渲染结果。
 *
 * 用 PropertyChangeSupport 做观察者，不引入额外框架。
 * 剪贴板回调只在这里注册一次（attach），避免窗口/托盘多处争抢同一个槽位。
 */
class AppState(
    val settings: Settings,
    val renderer: LatexRenderer,
    val clipboard: ClipboardHub,
) {
    private val pcs = PropertyChangeSupport(this)

    var candidates: List<LatexCandidate> = emptyList()
        private set

    var renders: List<LatexRenderer.Rendered> = emptyList()
        private set

    var lastError: String? = null
        private set

    /** 当前处理的原始剪贴板文本，供"重新渲染"与设置变更时复用。 */
    var rawText: String = ""
        private set

    /** 首次显示窗口时用于恢复位置。 */
    var isFirstShow: Boolean = true

    val hasResults: Boolean get() = renders.isNotEmpty()

    private var handler: ((String) -> Unit)? = null

    /** 注入唯一的剪贴板回调，并按当前设置开启监听。 */
    fun attach(handler: (String) -> Unit) {
        this.handler = handler
        clipboard.onText = if (settings.enabled) handler else null
    }

    /** 开/关剪贴板监听。关闭时 hub 仍轮询但不回调。 */
    fun setListening(on: Boolean) {
        settings.enabled = on
        clipboard.onText = if (on) handler else null
    }

    val isListening: Boolean get() = settings.enabled

    fun addListener(prop: String, l: PropertyChangeListener) {
        pcs.addPropertyChangeListener(prop, l)
    }

    fun removeListener(l: PropertyChangeListener) {
        pcs.removePropertyChangeListener(l)
    }

    /** 处理一段新的剪贴板文本：识别 -> 渲染。返回是否得到可渲染结果。 */
    @Synchronized
    fun handleText(text: String): Boolean {
        val cands = clipboard.parse(text)
        rawText = text

        if (cands.isEmpty()) {
            val oldC = candidates
            val oldR = renders
            candidates = emptyList()
            renders = emptyList()
            lastError = null
            pcs.firePropertyChange(P_CANDIDATES, oldC, candidates)
            pcs.firePropertyChange(P_RENDERS, oldR, renders)
            pcs.firePropertyChange(P_ERROR, "sentinel", null)
            return false
        }

        val out = ArrayList<LatexRenderer.Rendered>(cands.size)
        var err: String? = null

        for (c in cands) {
            try {
                out += renderer.render(c.latex, c.displayMode, settings.scale, styleFor(c.latex))
            } catch (e: Throwable) {
                if (err == null) {
                    err = "${c.latex.take(40)} → ${e.message ?: e.javaClass.simpleName}"
                }
            }
        }

        val oldC = candidates
        val oldR = renders
        val oldE = lastError
        candidates = cands
        renders = out
        lastError = err
        pcs.firePropertyChange(P_CANDIDATES, oldC, cands)
        pcs.firePropertyChange(P_RENDERS, oldR, out)
        if (oldE != err) pcs.firePropertyChange(P_ERROR, oldE, err)
        return out.isNotEmpty()
    }

    /** 设置（缩放/主题/颜色/描边）变更后重渲染当前文本。 */
    fun rerender() = handleText(rawText)

    private fun styleFor(latex: String): LatexRenderer.RenderStyle {
        val darkUi = UiTheme.current().dark
        val bg = backgroundFor(settings.background, darkUi)
        val bgLuminance = bg?.let { AutoPalette.luminance(0xFF000000.toInt() or it.rgb) }
        val autoDark = bgLuminance?.let { it < 0.5 } ?: darkUi

        val colors = if (settings.autoColor) {
            AutoPalette.forFormula(latex, autoDark).map { Color(it) }
        } else if (settings.foregroundRgb == settings.accentRgb) {
            listOf(Color(settings.foregroundRgb))
        } else {
            listOf(Color(settings.foregroundRgb), Color(settings.accentRgb))
        }

        val outlineWidth = if (settings.outlineEnabled) settings.outlineWidth.toFloat() else 0f
        val outlineColor = when {
            outlineWidth <= 0f -> null
            settings.outlineAuto -> Color(AutoPalette.autoOutlineForTheme(darkUi, bgLuminance))
            else -> Color(settings.outlineRgb)
        }

        return LatexRenderer.RenderStyle(
            colors = colors,
            background = bg,
            outlineColor = outlineColor,
            outlineWidth = outlineWidth,
        )
    }

    private fun backgroundFor(name: String, darkUi: Boolean): Color? = when (name) {
        "transparent" -> null
        "white" -> Color.WHITE
        "dark" -> Color(AutoPalette.backgroundForTheme(true))
        "custom" -> Color(settings.backgroundRgb)
        else -> Color(AutoPalette.backgroundForTheme(darkUi))
    }

    companion object {
        const val P_CANDIDATES = "candidates"
        const val P_RENDERS = "renders"
        const val P_ERROR = "error"
    }
}
