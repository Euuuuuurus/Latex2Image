package dev.latex2image.core

/**
 * 把剪贴板里拿到的 LaTeX 文本清洗成渲染器能吃的形式。
 *
 * 剪贴板来源很杂：Word 会带不可见字符，网页复制会把 `$` 变成全角，
 * 聊天软件会把 `\` 吞掉一个，Markdown 编辑器会加转义。这里统一处理。
 */
object LatexNormalizer {

    /** 需要丢弃的不可见 / 零宽字符。 */
    private val INVISIBLE = charArrayOf('\uFEFF', '\u200B', '\u200C', '\u200D', '\u2060')

    /** 网页与 Office 常见的"智能引号"，公式里应为直引号。 */
    private val SMART_QUOTES = mapOf(
        '\u2018' to "'", '\u2019' to "'",
        '\u201C' to "\"", '\u201D' to "\"",
    )

    /** 全角符号：中文输入法下复制的公式经常出现。 */
    private val FULLWIDTH = mapOf(
        '\uFF5B' to "{", '\uFF5D' to "}", '\uFF08' to "(", '\uFF09' to ")",
        '\uFF1D' to "=", '\uFF0B' to "+", '\uFF0D' to "-", '\uFF0F' to "/",
    )

    /** `\begin{env}` 起始标记，允许带星号。 */
    private val BEGIN_ENV = Regex("""\\begin\{([A-Za-z*]+)\}""")

    /**
     * 可安全剥离的环境：它们只提供编号/对齐外壳，不改变内容形状。
     *
     * 反过来，matrix 系（pmatrix/bmatrix/vmatrix…）、cases、array 等
     * 环境名本身携带排版语义（外框形状、大括号），必须原样交给渲染器，
     * 否则矩阵会退化成裸数字阵列。
     */
    private val WRAPPER_ENVS = setOf(
        "equation", "displaymath", "math", "center", "flushleft", "flushright",
        "gather", "align", "alignat", "multline", "flalign", "eqnarray",
    )

    fun normalize(raw: String): String {
        var s = raw.trim()
        s = stripDelimiters(s)
        s = cleanInvisible(s)
        s = fixEscapedBackslash(s)
        s = stripTrailingPunctuation(s)
        return s.trim()
    }

    /** 反复剥离外壳，处理 "$$\begin{equation}…\end{equation}$$" 这类嵌套。 */
    private fun stripDelimiters(input: String): String {
        var s = input.trim()
        var guard = 0
        while (guard++ < 4) {
            val before = s
            s = stripOnce(s)
            if (s == before) break
        }
        return s
    }

    /** 剥掉一层定界符或排版环境。 */
    private fun stripOnce(s: String): String {
        // $$...$$ 必须先于 $...$ 判断
        if (s.length >= 4 && s.startsWith("$$") && s.endsWith("$$")) {
            return s.substring(2, s.length - 2).trim()
        }
        if (s.length >= 4 && s.startsWith("\\[") && s.endsWith("\\]")) {
            return s.substring(2, s.length - 2).trim()
        }
        if (s.length >= 4 && s.startsWith("\\(") && s.endsWith("\\)")) {
            return s.substring(2, s.length - 2).trim()
        }
        if (s.length >= 2 && s.first() == '$' && s.last() == '$') {
            return s.substring(1, s.length - 1).trim()
        }

        val begin = BEGIN_ENV.find(s)
        if (begin != null && begin.range.first == 0) {
            val envName = begin.groupValues[1].trimEnd('*')
            if (envName in WRAPPER_ENVS) {
                val end = Regex("""\\end\{${Regex.escape(begin.groupValues[1])}\}""").find(s)
                if (end != null && end.range.last == s.length - 1) {
                    return s.substring(begin.range.last + 1, end.range.first).trim()
                }
            }
        }
        return s
    }

    private fun cleanInvisible(s: String): String {
        var out = s
        INVISIBLE.forEach { out = out.replace(it.toString(), "") }
        SMART_QUOTES.forEach { (k, v) -> out = out.replace(k.toString(), v) }
        FULLWIDTH.forEach { (k, v) -> out = out.replace(k.toString(), v) }
        out = out.replace('\u00A0', ' ')
        return out
    }

    /**
     * 某些聊天工具/富文本会把 `\frac` 变成 `\\frac`（双反斜杠）。
     * 只修"双反斜杠紧跟字母"，保留 `\\` 换行指令。
     *
     * 注意：这里不能用 Regex.replace —— 替换串里的单个 "\" 会被
     * Matcher.appendReplacement 当作转义起始，抛
     * "character to be escaped is missing"。改为手工扫描拼接。
     */
    private fun fixEscapedBackslash(s: String): String {
        if (!s.contains("\\\\")) return s

        // 已经存在单反斜杠命令（如 \frac、\alpha）说明这段是正常 LaTeX，
        // 此时其中的 \\ 一定是矩阵换行等合法语义，绝不能改写。
        if (hasSingleBackslashCommand(s)) return s

        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 2 < s.length && s[i + 1] == '\\' && s[i + 2].isLetter()) {
                sb.append('\\')
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    /** 是否存在"单反斜杠 + 字母"的命令，且该反斜杠不属于一对 \\。 */
    private fun hasSingleBackslashCommand(s: String): Boolean {
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\') {
                val doubled = i + 1 < s.length && s[i + 1] == '\\'
                if (!doubled && i + 1 < s.length && s[i + 1].isLetter()) return true
                i += if (doubled) 2 else 1
            } else {
                i++
            }
        }
        return false
    }

    /** 去掉尾部多余的 `,` / `;`（从列表里复制公式时常见）。 */
    private fun stripTrailingPunctuation(s: String): String {
        var out = s.trim()
        while (out.isNotEmpty() && out.last() in charArrayOf(',', ';')) {
            out = out.substring(0, out.length - 1).trim()
        }
        return out
    }
}
