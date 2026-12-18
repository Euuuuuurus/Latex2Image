package dev.latex2image.core

/**
 * 从剪贴板文本中识别出的一个 LaTeX 片段。
 *
 * @property source 原始片段（含定界符），用于界面回溯展示
 * @property latex 归一化后的 LaTeX 数学代码（已去除定界符），可直接交给渲染器
 * @property displayMode true 为独立公式（居中、\dfrac 等），false 为行内公式
 * @property startInclusive [source] 在原始剪贴板文本中的起始下标
 */
data class LatexCandidate(
    val source: String,
    val latex: String,
    val displayMode: Boolean,
    val startInclusive: Int,
) {
    val endExclusive: Int get() = startInclusive + source.length
}

/** 剪贴板文本的解析结果。 */
sealed interface ClipboardParse {
    /** 文本中没有可渲染的 LaTeX，应当忽略本次剪贴板变化。 */
    data object Ignored : ClipboardParse

    /** 识别到至少一个 LaTeX 片段。 */
    data class Renderable(val candidates: List<LatexCandidate>) : ClipboardParse
}
