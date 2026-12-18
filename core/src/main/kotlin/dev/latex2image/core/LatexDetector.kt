package dev.latex2image.core

/**
 * 从任意剪贴板文本中识别 LaTeX 片段。
 *
 * 原则：宁可漏检，不可误检。误检会把用户复制的普通文字变成公式图片，
 * 比"没反应"糟糕得多。因此无定界符的裸 LaTeX 走单独的严格通道。
 */
object LatexDetector {

    /** 剪贴板文本长度上限，超过直接忽略（避免把整篇文档当公式）。 */
    const val MAX_TEXT_LENGTH = 20000

    /** 单个公式片段的长度上限。 */
    const val MAX_FORMULA_LENGTH = 4000

    /** 关系/比较运算符，用于判断"这段文字在讲数学"。 */
    private const val RELATIONS = "=<>≠≈≤≥≡∝∈∉⊂⊃⊆⊇"

    /** 算术/结构运算符。 */
    private const val OPERATORS = "+-*/^_%!,"

    /** 裸 LaTeX 必须以这些命令开头，避免把英文句子当公式。 */
    private val BARE_LEADING_COMMANDS = setOf(
        "frac", "dfrac", "tfrac", "cfrac", "sqrt", "sum", "prod", "int", "oint",
        "iint", "iiint", "lim", "limsup", "liminf", "binom", "dbinom", "tbinom",
        "begin", "end", "left", "right", "mathbb", "mathbf", "mathrm", "mathit",
        "mathcal", "mathfrak", "mathsf", "boldsymbol", "text", "textrm",
        "operatorname", "overline", "underline", "hat", "bar", "vec", "tilde",
        "widehat", "widetilde", "cases", "matrix", "pmatrix", "bmatrix",
        "vmatrix", "Vmatrix", "smallmatrix", "array", "aligned", "align",
        "gather", "gathered", "equation", "multline", "split", "matrix*",
        "sin", "cos", "tan", "cot", "sec", "csc", "arcsin", "arccos", "arctan",
        "sinh", "cosh", "tanh", "log", "ln", "exp", "max", "min", "sup", "inf",
        "det", "dim", "ker", "deg", "gcd", "arg", "Pr",
        "alpha", "beta", "gamma", "delta", "epsilon", "varepsilon", "zeta",
        "eta", "theta", "vartheta", "iota", "kappa", "lambda", "mu", "nu", "xi",
        "omicron", "pi", "rho", "sigma", "varsigma", "tau", "upsilon", "phi",
        "varphi", "chi", "psi", "omega", "Gamma", "Delta", "Theta", "Lambda",
        "Xi", "Pi", "Sigma", "Upsilon", "Phi", "Psi", "Omega",
        "infty", "partial", "nabla", "forall", "exists", "nexists", "emptyset",
        "varnothing", "hbar", "ell", "imath", "jmath", "Re", "Im", "aleph",
        "cdot", "cdots", "ldots", "vdots", "ddots", "dots", "times", "div",
        "pm", "mp", "ast", "star", "circ", "bullet", "oplus", "ominus",
        "otimes", "odot", "oslash", "dagger", "ddagger", "wp",
        "to", "gets", "rightarrow", "Rightarrow", "leftarrow", "Leftarrow",
        "leftrightarrow", "Leftrightarrow", "longrightarrow", "Longrightarrow",
        "mapsto", "longmapsto", "implies", "iff", "uparrow", "downarrow",
        "nearrow", "searrow", "swarrow", "nwarrow", "hookrightarrow",
        "ge", "le", "ne", "neq", "leq", "geq", "equiv", "sim", "simeq",
        "cong", "approx", "propto", "ll", "gg", "subset", "supset",
        "subseteq", "supseteq", "sqsubseteq", "in", "ni", "notin", "mid",
        "nmid", "parallel", "perp", "wedge", "vee", "neg", "lnot", "land",
        "lor", "cap", "cup", "setminus", "sqcap", "sqcup", "triangleleft",
        "therefore", "because", "ratio", "colon", "measuredangle", "angle",
        "quad", "qquad", "thinspace", ",", ";", ":", "!",
    )

    /** `\command` 抓取。 */
    private val COMMAND = Regex("""\\([A-Za-z]+)""")

    /** 定界符内部允许任意命令；裸文本才需要白名单。 */
    fun looksLikeLatex(text: String): Boolean = detect(text) is ClipboardParse.Renderable

    /**
     * 扫描文本，返回所有 LaTeX 片段（按出现顺序）。
     * 混合文本里的一句话夹多个 `$...$` 会全部提取。
     */
    fun detect(text: String): ClipboardParse {
        if (text.isBlank()) return ClipboardParse.Ignored
        if (text.length > MAX_TEXT_LENGTH) return ClipboardParse.Ignored

        var spans = scanDelimited(text)
        if (spans.isEmpty()) spans = scanBareLatex(text)
        if (spans.isEmpty()) return ClipboardParse.Ignored

        val candidates = spans.mapNotNull { (source, display, start) ->
            val latex = LatexNormalizer.normalize(source)
            if (latex.isBlank()) return@mapNotNull null
            if (latex.length > MAX_FORMULA_LENGTH) return@mapNotNull null
            if (!hasMathContent(latex)) return@mapNotNull null
            LatexCandidate(source, latex, display, start)
        }

        return if (candidates.isEmpty()) ClipboardParse.Ignored
        else ClipboardParse.Renderable(candidates)
    }

    /** 提取带定界符的片段：`$$` > `\[` > `\(` > `$`。 */
    private fun scanDelimited(text: String): List<Span> {
        val out = mutableListOf<Span>()
        var i = 0
        val n = text.length
        while (i < n) {
            val c = text[i]
            val next = if (i + 1 < n) text[i + 1] else ' '
            when {
                c == '\\' && (next == '[' || next == '(') -> {
                    val close = if (next == '[') "\\]" else "\\)"
                    val end = text.indexOf(close, i + 2)
                    if (end < 0) { i++; continue }
                    out += Span(text.substring(i, end + 2), next == '[', i)
                    i = end + 2
                }
                c == '$' && next == '$' -> {
                    val end = text.indexOf("$$", i + 2)
                    if (end < 0) { i += 2; continue }
                    out += Span(text.substring(i, end + 2), true, i)
                    i = end + 2
                }
                c == '$' -> {
                    val end = findInlineDollarEnd(text, i + 1)
                    if (end < 0) { i++; continue }
                    out += Span(text.substring(i, end + 1), false, i)
                    i = end + 1
                }
                else -> i++
            }
        }
        return out
    }

    /**
     * 行内 `$` 的结束符：不允许跨行，右侧不能紧跟数字（避免 "$5 and $6"），
     * 左侧不能紧跟数字，内容不能为空。
     */
    private fun findInlineDollarEnd(text: String, from: Int): Int {
        if (from >= text.length) return -1
        if (text[from].isDigit()) return -1
        var i = from
        while (i < text.length) {
            val c = text[i]
            if (c == '\n' || c == '\r') return -1
            if (c == '$') {
                if (i == from) return -1
                if (i + 1 < text.length && text[i + 1].isDigit()) return -1
                return i
            }
            i++
        }
        return -1
    }

    /**
     * 裸 LaTeX：整段没有定界符，但本身就是一条公式。
     * 只在"整段"成立时接受，不做局部提取，且不允许多行（多行通常是代码）。
     */
    private fun scanBareLatex(text: String): List<Span> {
        val t = text.trim()
        if (t.isEmpty() || t.contains('\n')) return emptyList()
        if (!isBareFormula(t)) return emptyList()
        val display = t.any { it in RELATIONS } || t.length > 40
        return listOf(Span(t, display, text.indexOf(t)))
    }

    /** 判定整段是否是裸 LaTeX 公式。 */
    private fun isBareFormula(s: String): Boolean {
        if (!s.startsWith('\\')) return false // 最硬的一条门槛
        if (s.count { it == '\\' } < 1) return false
        if (s.contains("  ")) {
            // 允许命令间的单个空格，但连续多空格更像自然语言
            if (s.none { it in RELATIONS }) return false
        }

        var depth = 0
        for (c in s) {
            if (c == '{') depth++
            if (c == '}') {
                depth--
                if (depth < 0) return false
            }
        }
        if (depth != 0) return false

        val commands = COMMAND.findAll(s).map { it.groupValues[1] }.toList()
        if (commands.isEmpty()) return false
        if (!commands.all { it in BARE_LEADING_COMMANDS }) return false
        if (commands.first().let { it !in BARE_LEADING_COMMANDS }) return false

        // 必须有结构：参数括号、上下标或关系运算符
        return s.contains('{') || s.contains('^') || s.contains('_') ||
            s.any { it in RELATIONS }
    }

    /**
     * 片段里必须真的有数学内容，否则 "$1$" 这种纯价格也会被渲染。
     */
    private fun hasMathContent(latex: String): Boolean {
        if (latex.isBlank()) return false

        // 纯数字/纯价格不是公式：$$3.14$$、$100
        val core = latex.filter { !it.isWhitespace() }
        if (core.isEmpty()) return false
        if (core.all { it.isDigit() || it == '.' || it == ',' || it == '%' }) return false

        // 含任何已知 LaTeX 命令即可信
        if (COMMAND.findAll(latex).any { it.groupValues[1] in KNOWN_COMMAND_HINTS }) return true
        if (latex.contains('\\')) return true

        val letters = latex.count { it.isLetter() }
        val relations = latex.count { it in RELATIONS }
        if (letters == 0) return false
        // 上下标、关系式，都是明确的数学信号
        if (latex.contains('^') || latex.contains('_')) return true
        if (relations >= 1) return true
        // 其余情况要求有数学括号结构，避免整句英文被误判
        return latex.any { it == '{' || it == '}' } && latex.any { it in OPERATORS }
    }

    /** 快速判定用的高频命令前缀（比全白名单更宽松，用于定界符内部）。 */
    private val KNOWN_COMMAND_HINTS = BARE_LEADING_COMMANDS

    /** 一个候选片段：原文、是否 display、起始下标。 */
    private data class Span(val source: String, val display: Boolean, val start: Int)
}
