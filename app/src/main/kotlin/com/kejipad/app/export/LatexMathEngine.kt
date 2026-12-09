package com.kejipad.app.export

/**
 * 纯 JVM 无外部依赖 LaTeX 数学公式 AST 解析器与 Unicode 可读降级器：
 * - 负责将标准 LaTeX（\frac, \sqrt, ^, _, \sum, \int, \lim, \begin{pmatrix}, 希腊字母与运算符）解析为语法树；
 * - 供端内 Compose Canvas 与 PDF Canvas 原生矢量排版，以及 Word/纯文本导出时转优雅 Unicode 数学符号。
 */
sealed class MathNode {
    data class Row(val children: List<MathNode>) : MathNode()
    data class Text(val value: String, val italic: Boolean = false, val bold: Boolean = false) : MathNode()
    data class Frac(val num: MathNode, val den: MathNode) : MathNode()
    data class Sqrt(val body: MathNode, val index: MathNode? = null) : MathNode()
    data class Script(val base: MathNode, val sub: MathNode? = null, val sup: MathNode? = null) : MathNode()
    data class BigOp(val symbol: String, val sub: MathNode? = null, val sup: MathNode? = null, val stackedLimits: Boolean = true) : MathNode()
    data class Accent(val base: MathNode, val accent: String) : MathNode()
    data class Matrix(val rows: List<List<MathNode>>, val leftDelim: String, val rightDelim: String) : MathNode()
    data class Delimited(val body: MathNode, val leftDelim: String, val rightDelim: String) : MathNode()
}

object LatexMathEngine {

    private val GREEK_AND_SYMBOLS: Map<String, String> = mapOf(
        // 小写希腊字母
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ",
        "epsilon" to "ε", "varepsilon" to "ε", "zeta" to "ζ", "eta" to "η",
        "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ",
        "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ",
        "pi" to "π", "varpi" to "ϖ", "rho" to "ρ", "varrho" to "ϱ",
        "sigma" to "σ", "varsigma" to "ς", "tau" to "τ", "upsilon" to "υ",
        "phi" to "φ", "varphi" to "ϕ", "chi" to "χ", "psi" to "ψ", "omega" to "ω",
        // 大写希腊字母
        "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ",
        "Xi" to "Ξ", "Pi" to "Π", "Sigma" to "Σ", "Upsilon" to "Υ",
        "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
        // 运算与关系符
        "pm" to "±", "mp" to "∓", "times" to "×", "cdot" to "·", "div" to "÷",
        "ast" to "∗", "star" to "⋆", "circ" to "∘", "bullet" to "•",
        "le" to "≤", "leq" to "≤", "ge" to "≥", "geq" to "≥",
        "ne" to "≠", "neq" to "≠", "approx" to "≈", "equiv" to "≡",
        "sim" to "∼", "simeq" to "≃", "cong" to "≅", "propto" to "∝",
        "ll" to "≪", "gg" to "≫", "subset" to "⊂", "supset" to "⊃",
        "subseteq" to "⊆", "supseteq" to "⊇", "in" to "∈", "notin" to "∉", "ni" to "∋",
        "cup" to "∪", "cap" to "∩", "setminus" to "∖", "emptyset" to "∅", "varnothing" to "∅",
        "forall" to "∀", "exists" to "∃", "neg" to "¬", "lnot" to "¬",
        "land" to "∧", "wedge" to "∧", "lor" to "∨", "vee" to "∨",
        "oplus" to "⊕", "otimes" to "⊗",
        "infty" to "∞", "partial" to "∂", "nabla" to "∇", "hbar" to "ℏ", "ell" to "ℓ",
        "Re" to "ℜ", "Im" to "ℑ", "aleph" to "ℵ",
        "to" to "→", "rightarrow" to "→", "leftarrow" to "←", "leftrightarrow" to "↔",
        "Rightarrow" to "⇒", "Leftarrow" to "⇐", "Leftrightarrow" to "⇔", "iff" to "⇔",
        "mapsto" to "↦", "uparrow" to "↑", "downarrow" to "↓",
        "angle" to "∠", "triangle" to "△", "perp" to "⊥", "parallel" to "∥",
        "degree" to "°", "therefore" to "∴", "because" to "∵",
        "cdots" to "⋯", "ldots" to "…", "dots" to "…", "vdots" to "⋮", "ddots" to "⋱",
        "prime" to "′", "dagger" to "†",
        // 函数名
        "sin" to "sin", "cos" to "cos", "tan" to "tan", "cot" to "cot",
        "sec" to "sec", "csc" to "csc", "arcsin" to "arcsin", "arccos" to "arccos", "arctan" to "arctan",
        "sinh" to "sinh", "cosh" to "cosh", "tanh" to "tanh",
        "log" to "log", "ln" to "ln", "lg" to "lg", "exp" to "exp",
        "max" to "max", "min" to "min", "sup" to "sup", "inf" to "inf",
        "arg" to "arg", "det" to "det", "dim" to "dim", "gcd" to "gcd",
        "Pr" to "Pr", "mod" to "mod", "bmod" to "mod", "pmod" to "mod",
        // 转义标点与空格
        "{" to "{", "}" to "}", "%" to "%", "_" to "_", "&" to "&", "#" to "#", "$" to "$",
        "," to " ", ";" to " ", ":" to " ", "!" to "", "quad" to "  ", "qquad" to "    ", " " to " "
    )

    private val BIG_OPS: Map<String, Pair<String, Boolean>> = mapOf(
        "sum" to ("∑" to true),
        "prod" to ("∏" to true),
        "coprod" to ("∐" to true),
        "int" to ("∫" to false),
        "iint" to ("∬" to false),
        "iiint" to ("∭" to false),
        "oint" to ("∮" to false),
        "lim" to ("lim" to true),
        "limsup" to ("lim sup" to true),
        "liminf" to ("lim inf" to true),
        "bigcup" to ("⋃" to true),
        "bigcap" to ("⋂" to true)
    )

    private val ACCENTS: Map<String, String> = mapOf(
        "hat" to "^",
        "widehat" to "^",
        "bar" to "¯",
        "overline" to "¯",
        "vec" to "→",
        "tilde" to "~",
        "widetilde" to "~",
        "dot" to "˙",
        "ddot" to "¨"
    )

    private val SUPERSCRIPT_MAP = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
        '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
        '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
        'n' to 'ⁿ', 'i' to 'ⁱ', 'T' to 'ᵀ'
    )

    private val SUBSCRIPT_MAP = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
        '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
        '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
        'a' to 'ₐ', 'e' to 'ₑ', 'h' to 'ₕ', 'i' to 'ᵢ', 'j' to 'ⱼ',
        'k' to 'ₖ', 'l' to 'ₗ', 'm' to 'ₘ', 'n' to 'ₙ', 'o' to 'ₒ',
        'p' to 'ₚ', 'r' to 'ᵣ', 's' to 'ₛ', 't' to 'ₜ', 'u' to 'ᵤ',
        'v' to 'ᵥ', 'x' to 'ₓ'
    )

    /**
     * 判断候选 `$...$` 内部文本是否为合法数学公式（过滤 `$100` 等价格文本误判）。
     */
    fun isLikelyInlineMath(inner: String): Boolean {
        val trimmed = inner.trim()
        if (trimmed.isEmpty() || trimmed.length > 260) return false
        if (inner.startsWith(" ") || inner.endsWith(" ")) return false
        if (trimmed.contains('\n')) return false
        // 纯数字或金额（如 100 / 12.50 / 100元）不是数学公式
        if (Regex("^\\d+(?:[.,]\\d+)*\\s*(?:元|美元|万|亿|k|K|M|%)?$").matches(trimmed)) return false
        // 若以数字开头且紧跟中文词（例如 "$100 买到 $200" 中间的 "100 买到 "），直接排除
        if (Regex("^\\d[\\d.,]*\\s+[\\u4e00-\\u9fa5].*").matches(trimmed)) return false
        // 含 LaTeX 命令、上下标、常见数学运算符，或纯单字母/简短变量表达式则视为数学公式
        val hasLatexSignals = trimmed.contains('\\') || trimmed.contains('^') || trimmed.contains('_') ||
            trimmed.contains('=') || trimmed.contains('+') || trimmed.contains('<') || trimmed.contains('>') ||
            trimmed.contains('±') || trimmed.contains('×') || trimmed.contains('÷')
        if (hasLatexSignals) return true
        // 短变量/函数调用如 $x$, $f(x)$, $A_1$, $R^2$, $p < 0.05$
        return Regex("^[A-Za-z][A-Za-z0-9()\\[\\],.'\\-*/\\s]{0,24}$").matches(trimmed)
    }

    fun parse(rawLatex: String): MathNode {
        val clean = rawLatex.trim()
            .removePrefix("$$").removeSuffix("$$")
            .removePrefix("\\[").removeSuffix("\\]")
            .removePrefix("\\(").removeSuffix("\\)")
            .removePrefix("$").removeSuffix("$")
            .trim()
        if (clean.isEmpty()) return MathNode.Text("")
        val parser = Parser(clean)
        val nodes = parser.parseSequence(stopTokens = emptySet())
        return if (nodes.size == 1) nodes.first() else MathNode.Row(nodes)
    }

    /**
     * 将 LaTeX 公式转为干净可读的 Unicode 数学文本（用于纯文本、Word 导出与行内紧凑渲染）。
     */
    fun toReadableUnicode(rawLatex: String): String {
        val ast = parse(rawLatex)
        return renderUnicode(ast).replace(Regex("\\s{2,}"), " ").trim()
    }

    private fun renderUnicode(node: MathNode): String = when (node) {
        is MathNode.Row -> node.children.joinToString("") { renderUnicode(it) }
        is MathNode.Text -> node.value
        is MathNode.Frac -> {
            val n = renderUnicode(node.num)
            val d = renderUnicode(node.den)
            val nWrap = if (n.length > 2 && n.any { it in "+- " }) "($n)" else n
            val dWrap = if (d.length > 2 && d.any { it in "+- " }) "($d)" else d
            "$nWrap/$dWrap"
        }
        is MathNode.Sqrt -> {
            val body = renderUnicode(node.body)
            val idxStr = node.index?.let { toSuperOrFallback(renderUnicode(it)) }.orEmpty()
            "${idxStr}√($body)"
        }
        is MathNode.Script -> {
            val base = renderUnicode(node.base)
            val subStr = node.sub?.let { toSubOrFallback(renderUnicode(it)) }.orEmpty()
            val supStr = node.sup?.let { toSuperOrFallback(renderUnicode(it)) }.orEmpty()
            "$base$subStr$supStr"
        }
        is MathNode.BigOp -> {
            val subStr = node.sub?.let { toSubOrFallback(renderUnicode(it)) }.orEmpty()
            val supStr = node.sup?.let { toSuperOrFallback(renderUnicode(it)) }.orEmpty()
            "${node.symbol}$subStr$supStr"
        }
        is MathNode.Accent -> {
            val b = renderUnicode(node.base)
            when (node.accent) {
                "¯" -> "${b}\u0304"
                "^" -> "${b}\u0302"
                "→" -> "${b}\u20D7"
                "~" -> "${b}\u0303"
                "˙" -> "${b}\u0307"
                else -> b
            }
        }
        is MathNode.Delimited -> "${node.leftDelim}${renderUnicode(node.body)}${node.rightDelim}"
        is MathNode.Matrix -> {
            val inner = node.rows.joinToString("; ") { row -> row.joinToString(", ") { renderUnicode(it) } }
            "${node.leftDelim}$inner${node.rightDelim}"
        }
    }

    private fun toSuperOrFallback(raw: String): String {
        val clean = raw.replace(" ", "").trim()
        if (clean.isEmpty()) return ""
        val mapped = clean.map { SUPERSCRIPT_MAP[it] }
        return if (mapped.all { it != null }) {
            mapped.joinToString("")
        } else if (clean.length == 1) {
            "^$clean"
        } else {
            "^($clean)"
        }
    }

    private fun toSubOrFallback(raw: String): String {
        val clean = raw.replace(" ", "").trim()
        if (clean.isEmpty()) return ""
        val mapped = clean.map { SUBSCRIPT_MAP[it] }
        return if (mapped.all { it != null }) {
            mapped.joinToString("")
        } else if (clean.length == 1) {
            "_$clean"
        } else {
            "_($clean)"
        }
    }

    private class Parser(private val src: String) {
        private var pos = 0

        private fun skipSpaces() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun peek(): Char? = if (pos < src.length) src[pos] else null

        private fun matchWord(prefix: String): Boolean {
            return src.startsWith(prefix, pos)
        }

        fun parseSequence(stopTokens: Set<String>): List<MathNode> {
            val out = mutableListOf<MathNode>()
            while (pos < src.length) {
                skipSpaces()
                if (pos >= src.length) break
                if (stopTokens.any { matchWord(it) }) break
                if (peek() == '}') break

                val atom = parseAtom() ?: break
                var node = attachScripts(atom)
                // 把 BigOp 的上下标直接并入 BigOp 节点，便于居中堆叠绘制
                if (node is MathNode.Script && node.base is MathNode.BigOp) {
                    val bo = node.base
                    node = bo.copy(sub = node.sub ?: bo.sub, sup = node.sup ?: bo.sup)
                }
                out.add(node)
            }
            return out
        }

        private fun attachScripts(base: MathNode): MathNode {
            var sub: MathNode? = null
            var sup: MathNode? = null
            while (pos < src.length) {
                val save = pos
                skipSpaces()
                if (matchWord("\\limits") && !src.getOrNull(pos + "\\limits".length)?.isLetter().let { it == true }) {
                    pos += "\\limits".length
                    continue
                }
                if (matchWord("\\nolimits") && !src.getOrNull(pos + "\\nolimits".length)?.isLetter().let { it == true }) {
                    pos += "\\nolimits".length
                    continue
                }
                when (peek()) {
                    '_' -> {
                        pos++
                        sub = parseGroupOrSingle()
                    }
                    '^' -> {
                        pos++
                        sup = parseGroupOrSingle()
                    }
                    '\'' -> {
                        pos++
                        sup = MathNode.Text("′", italic = false)
                    }
                    else -> {
                        pos = save
                        break
                    }
                }
            }
            return if (sub != null || sup != null) MathNode.Script(base, sub, sup) else base
        }

        private fun parseGroupOrSingle(): MathNode {
            skipSpaces()
            if (peek() == '{') {
                pos++
                val items = parseSequence(emptySet())
                if (peek() == '}') pos++
                return if (items.size == 1) items.first() else MathNode.Row(items)
            }
            return parseAtom() ?: MathNode.Text("")
        }

        private fun parseBracketOptional(): MathNode? {
            skipSpaces()
            if (peek() != '[') return null
            pos++
            val items = parseSequence(setOf("]"))
            if (peek() == ']') pos++
            return if (items.size == 1) items.first() else MathNode.Row(items)
        }

        private fun parseAtom(): MathNode? {
            skipSpaces()
            val ch = peek() ?: return null
            if (ch == '{') {
                pos++
                val items = parseSequence(emptySet())
                if (peek() == '}') pos++
                return if (items.size == 1) items.first() else MathNode.Row(items)
            }
            if (ch == '\\') {
                return parseCommand()
            }
            // 普通符号/数字/字母
            pos++
            return when {
                ch.isDigit() -> {
                    val sb = StringBuilder().append(ch)
                    while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) {
                        sb.append(src[pos++])
                    }
                    MathNode.Text(sb.toString(), italic = false)
                }
                ch in 'a'..'z' || ch in 'A'..'Z' -> MathNode.Text(ch.toString(), italic = true)
                ch == '-' -> MathNode.Text("−", italic = false)
                ch == '+' || ch == '=' || ch == '<' || ch == '>' -> MathNode.Text(" $ch ", italic = false)
                ch == ',' -> MathNode.Text(", ", italic = false)
                else -> MathNode.Text(ch.toString(), italic = false)
            }
        }

        private fun parseCommand(): MathNode {
            pos++ // skip '\'
            if (pos >= src.length) return MathNode.Text("\\")
            val first = src[pos]
            if (!first.isLetter()) {
                pos++
                val key = first.toString()
                return MathNode.Text(GREEK_AND_SYMBOLS[key] ?: key, italic = false)
            }
            val start = pos
            while (pos < src.length && src[pos].isLetter()) pos++
            val cmd = src.substring(start, pos)

            return when (cmd) {
                "frac", "dfrac", "tfrac" -> {
                    val num = parseGroupOrSingle()
                    val den = parseGroupOrSingle()
                    MathNode.Frac(num, den)
                }
                "sqrt" -> {
                    val idx = parseBracketOptional()
                    val body = parseGroupOrSingle()
                    MathNode.Sqrt(body, idx)
                }
                "text", "mathrm", "operatorname", "rm" -> {
                    val raw = parseRawGroupText()
                    MathNode.Text(raw, italic = false)
                }
                "mathbf", "boldsymbol", "bm", "bf" -> {
                    val raw = parseRawGroupText()
                    MathNode.Text(raw, italic = false, bold = true)
                }
                "mathbb" -> {
                    val raw = parseRawGroupText()
                    val mapped = when (raw) {
                        "R" -> "ℝ"
                        "N" -> "ℕ"
                        "Z" -> "ℤ"
                        "Q" -> "ℚ"
                        "C" -> "ℂ"
                        "E" -> "𝔼"
                        "P" -> "ℙ"
                        else -> raw
                    }
                    MathNode.Text(mapped, italic = false, bold = true)
                }
                "left" -> {
                    val leftD = readDelimiter()
                    val inner = parseSequence(setOf("\\right"))
                    var rightD = ""
                    if (matchWord("\\right")) {
                        pos += "\\right".length
                        rightD = readDelimiter()
                    }
                    val body = if (inner.size == 1) inner.first() else MathNode.Row(inner)
                    MathNode.Delimited(body, leftD, rightD)
                }
                "right" -> {
                    MathNode.Text(readDelimiter(), italic = false)
                }
                "begin" -> parseEnvironment()
                "displaystyle", "textstyle", "limits", "nolimits", "big", "Big", "bigg", "Bigg" -> MathNode.Text("")
                else -> {
                    when {
                        BIG_OPS.containsKey(cmd) -> {
                            val (sym, stacked) = BIG_OPS.getValue(cmd)
                            MathNode.BigOp(sym, stackedLimits = stacked)
                        }
                        ACCENTS.containsKey(cmd) -> {
                            val base = parseGroupOrSingle()
                            MathNode.Accent(base, ACCENTS.getValue(cmd))
                        }
                        GREEK_AND_SYMBOLS.containsKey(cmd) -> {
                            val sym = GREEK_AND_SYMBOLS.getValue(cmd)
                            val padded = if (sym in setOf("±", "∓", "×", "÷", "≤", "≥", "≠", "≈", "≡", "∈", "∉", "⊂", "⊆", "∪", "∩", "→", "⇒", "⇔")) {
                                " $sym "
                            } else sym
                            MathNode.Text(padded, italic = false)
                        }
                        else -> MathNode.Text(cmd, italic = false)
                    }
                }
            }
        }

        private fun readDelimiter(): String {
            skipSpaces()
            val ch = peek() ?: return ""
            if (ch == '.') {
                pos++
                return ""
            }
            if (ch == '\\') {
                pos++
                val start = pos
                if (pos < src.length && !src[pos].isLetter()) {
                    return src[pos++].toString()
                }
                while (pos < src.length && src[pos].isLetter()) pos++
                return when (val cmd = src.substring(start, pos)) {
                    "{" -> "{"
                    "}" -> "}"
                    "|", "Vert" -> "‖"
                    "langle" -> "⟨"
                    "rangle" -> "⟩"
                    "lfloor" -> "⌊"
                    "rfloor" -> "⌋"
                    "lceil" -> "⌈"
                    "rceil" -> "⌉"
                    else -> cmd
                }
            }
            pos++
            return ch.toString()
        }

        private fun parseRawGroupText(): String {
            skipSpaces()
            if (peek() != '{') {
                return if (pos < src.length) src[pos++].toString() else ""
            }
            pos++
            val sb = StringBuilder()
            var depth = 1
            while (pos < src.length && depth > 0) {
                val c = src[pos++]
                when (c) {
                    '{' -> {
                        depth++
                        sb.append(c)
                    }
                    '}' -> {
                        depth--
                        if (depth > 0) sb.append(c)
                    }
                    else -> sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun parseEnvironment(): MathNode {
            val envName = parseRawGroupText().trim()
            val endToken = "\\end{$envName}"
            val (leftD, rightD) = when (envName) {
                "pmatrix" -> "(" to ")"
                "bmatrix" -> "[" to "]"
                "Bmatrix" -> "{" to "}"
                "vmatrix" -> "|" to "|"
                "Vmatrix" -> "‖" to "‖"
                "cases" -> "{" to ""
                else -> "" to ""
            }
            val rows = mutableListOf<List<MathNode>>()
            var currentRow = mutableListOf<MathNode>()
            while (pos < src.length && !matchWord(endToken)) {
                val cellNodes = parseSequence(setOf("&", "\\\\", endToken))
                currentRow.add(if (cellNodes.size == 1) cellNodes.first() else MathNode.Row(cellNodes))
                skipSpaces()
                when {
                    matchWord("&") -> pos++
                    matchWord("\\\\") -> {
                        pos += 2
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    matchWord(endToken) -> break
                    else -> break
                }
            }
            if (currentRow.isNotEmpty()) rows.add(currentRow)
            if (matchWord(endToken)) pos += endToken.length
            return MathNode.Matrix(rows, leftD, rightD)
        }
    }
}
