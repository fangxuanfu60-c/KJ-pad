package com.kejipad.app.export

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class ChartType {
    LINE,
    SMOOTH,
    BAR,
    SCATTER,
    AREA,
    POLAR
}

data class ChartDataPoint(
    val x: Double,
    val y: Double
)

data class ChartSeries(
    val name: String,
    val colorHex: String? = null,
    val data: List<ChartDataPoint> = emptyList(),
    val categoryValues: List<Double> = emptyList()
)

data class ChartHighlightPoint(
    val x: Double,
    val y: Double,
    val label: String
)

data class ChartSpec(
    val type: ChartType,
    val title: String,
    val xLabel: String = "",
    val yLabel: String = "",
    val categories: List<String> = emptyList(),
    val series: List<ChartSeries>,
    val points: List<ChartHighlightPoint> = emptyList(),
    val equalAspect: Boolean = false
)

/**
 * 零依赖数学表达式求值器：支持 + - * / ^、隐式乘法（2x、3cos(t)）、常见初等函数与常数 pi/π/e，
 * 由客户端以高精度采样计算数学/极坐标/参数方程，杜绝大模型手算坐标幻觉。
 */
internal object MathExprEvaluator {
    private val IMPLICIT_MUL_NUM_ALPHA = Regex("(\\d)([A-Za-zπ(])")
    private val IMPLICIT_MUL_PAREN_CLOSE = Regex("\\)([A-Za-zπ\\d(])")

    fun eval(expr: String, varName: String, value: Double): Double? {
        val norm = expr.trim()
            .replace("θ", "t")
            .replace("theta", "t", ignoreCase = true)
            .replace("π", "pi")
            .replace("−", "-")
            .replace("×", "*")
            .replace("·", "*")
            .replace("÷", "/")
            .let { IMPLICIT_MUL_NUM_ALPHA.replace(it, "$1*$2") }
            .let { IMPLICIT_MUL_PAREN_CLOSE.replace(it, ")*$1") }
        if (norm.isBlank()) return null
        return runCatching {
            val parser = ExprParser(norm, varName.lowercase(Locale.US), value)
            val v = parser.parseExpression()
            parser.skipSpaces()
            if (parser.hasMore() || !v.isFinite()) null else v
        }.getOrNull()
    }

    private class ExprParser(
        private val src: String,
        private val varName: String,
        private val varValue: Double
    ) {
        private var pos = 0

        fun skipSpaces() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        fun hasMore(): Boolean = pos < src.length

        private fun peek(): Char? = if (pos < src.length) src[pos] else null

        fun parseExpression(): Double {
            var v = parseTerm()
            while (true) {
                skipSpaces()
                when (peek()) {
                    '+' -> { pos++; v += parseTerm() }
                    '-' -> { pos++; v -= parseTerm() }
                    else -> return v
                }
            }
        }

        private fun parseTerm(): Double {
            var v = parsePower()
            while (true) {
                skipSpaces()
                when (peek()) {
                    '*' -> { pos++; v *= parsePower() }
                    '/' -> {
                        pos++
                        val den = parsePower()
                        v = if (kotlin.math.abs(den) < 1e-12) Double.NaN else v / den
                    }
                    else -> return v
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            skipSpaces()
            return if (peek() == '^') {
                pos++
                val exp = parsePower()
                Math.pow(base, exp)
            } else {
                base
            }
        }

        private fun parseUnary(): Double {
            skipSpaces()
            return when (peek()) {
                '+' -> { pos++; parseUnary() }
                '-' -> { pos++; -parseUnary() }
                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): Double {
            skipSpaces()
            val ch = peek() ?: return Double.NaN
            if (ch == '(') {
                pos++
                val inner = parseExpression()
                skipSpaces()
                if (peek() == ')') pos++
                return inner
            }
            if (ch.isDigit() || ch == '.') {
                val start = pos
                while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
                return src.substring(start, pos).toDoubleOrNull() ?: Double.NaN
            }
            if (ch.isLetter() || ch == '_') {
                val start = pos
                while (pos < src.length && (src[pos].isLetterOrDigit() || src[pos] == '_')) pos++
                val ident = src.substring(start, pos).lowercase(Locale.US)
                skipSpaces()
                if (peek() == '(') {
                    pos++
                    val arg = parseExpression()
                    skipSpaces()
                    if (peek() == ')') pos++
                    return applyFunc(ident, arg)
                }
                return when (ident) {
                    varName, "x", "t" -> varValue
                    "pi" -> Math.PI
                    "tau" -> 2.0 * Math.PI
                    "e" -> Math.E
                    else -> Double.NaN
                }
            }
            return Double.NaN
        }

        private fun applyFunc(fn: String, x: Double): Double = when (fn) {
            "sin" -> kotlin.math.sin(x)
            "cos" -> kotlin.math.cos(x)
            "tan" -> kotlin.math.tan(x)
            "cot" -> kotlin.math.tan(x).let { if (kotlin.math.abs(it) < 1e-12) Double.NaN else 1.0 / it }
            "sec" -> kotlin.math.cos(x).let { if (kotlin.math.abs(it) < 1e-12) Double.NaN else 1.0 / it }
            "csc" -> kotlin.math.sin(x).let { if (kotlin.math.abs(it) < 1e-12) Double.NaN else 1.0 / it }
            "asin", "arcsin" -> kotlin.math.asin(x)
            "acos", "arccos" -> kotlin.math.acos(x)
            "atan", "arctan" -> kotlin.math.atan(x)
            "sinh" -> kotlin.math.sinh(x)
            "cosh" -> kotlin.math.cosh(x)
            "tanh" -> kotlin.math.tanh(x)
            "sqrt" -> if (x < 0) Double.NaN else kotlin.math.sqrt(x)
            "abs" -> kotlin.math.abs(x)
            "ln" -> if (x <= 0) Double.NaN else kotlin.math.ln(x)
            "log", "lg" -> if (x <= 0) Double.NaN else kotlin.math.log10(x)
            "exp" -> kotlin.math.exp(x)
            "floor" -> kotlin.math.floor(x)
            "ceil" -> kotlin.math.ceil(x)
            "sign" -> kotlin.math.sign(x)
            else -> Double.NaN
        }
    }
}

object ChartDslEngine {

    private val TRAILING_COMMA_REGEX = Regex(",\\s*([}\\]])")

    fun parse(rawInput: String): ChartSpec? {
        val trimmed = rawInput.trim()
        if (!trimmed.startsWith("{")) return null
        val sanitized = trimmed.replace(TRAILING_COMMA_REGEX, "$1")
        val root = runCatching { JSONObject(sanitized) }.getOrNull() ?: return null

        val rawType = root.optString("type", "line").trim().lowercase(Locale.US)
        val hasRootPolarField = root.has("r") || root.has("rFn") || root.has("polar")
        val type = when {
            rawType in setOf("polar", "rose", "cardioid") || (rawType == "line" && hasRootPolarField) -> ChartType.POLAR
            rawType in setOf("smooth", "curve", "spline") -> ChartType.SMOOTH
            rawType in setOf("bar", "column", "histogram") -> ChartType.BAR
            rawType in setOf("scatter", "dot") -> ChartType.SCATTER
            rawType == "area" -> ChartType.AREA
            else -> ChartType.LINE
        }
        val title = root.optString("title", "").trim()
        val xLabel = root.optString("xLabel", root.optString("x_label", if (type == ChartType.POLAR) "x" else "")).trim()
        val yLabel = root.optString("yLabel", root.optString("y_label", if (type == ChartType.POLAR) "y" else "")).trim()
        val rootDomain = parseDomain(root)
        var usesParametricOrPolar = type == ChartType.POLAR || root.optBoolean("equalAspect", false)

        val categoriesArr = root.optJSONArray("categories")
            ?: root.optJSONArray("labels")
            ?: root.optJSONArray("xTicks")
            ?: root.optJSONArray("xAxis")
        val extractedCategories = mutableListOf<String>()
        val explicitCategories = if (categoriesArr != null) {
            (0 until categoriesArr.length()).map { categoriesArr.optString(it, "").trim() }
        } else {
            emptyList()
        }

        val seriesList = mutableListOf<ChartSeries>()
        val rawSeriesArr = root.optJSONArray("series")
        val singleSeriesObj = root.optJSONObject("series")
        if (rawSeriesArr != null && rawSeriesArr.length() > 0) {
            for (i in 0 until rawSeriesArr.length()) {
                val sObj = rawSeriesArr.optJSONObject(i) ?: continue
                if (sObj.has("r") || sObj.has("rFn") || sObj.has("xFn") || sObj.has("yFn")) {
                    usesParametricOrPolar = true
                }
                parseSeriesObject(sObj, i, yLabel, type == ChartType.POLAR, rootDomain, explicitCategories, extractedCategories)?.let {
                    seriesList.add(it)
                }
            }
        } else if (singleSeriesObj != null) {
            if (singleSeriesObj.has("r") || singleSeriesObj.has("rFn") || singleSeriesObj.has("xFn") || singleSeriesObj.has("yFn")) {
                usesParametricOrPolar = true
            }
            parseSeriesObject(singleSeriesObj, 0, yLabel, type == ChartType.POLAR, rootDomain, explicitCategories, extractedCategories)?.let {
                seriesList.add(it)
            }
        } else {
            // 兼容根级表达式/扁平数组输出：{"type":"polar","r":"1-cos(t)"} 或 {"type":"bar","categories":[...],"data":[2,6,3,4,5]}
            parseExpressionSeries(root, title.ifBlank { yLabel.ifBlank { "曲线" } }, null, type == ChartType.POLAR, rootDomain)?.let {
                if (root.has("r") || root.has("rFn") || root.has("xFn") || root.has("yFn")) {
                    usesParametricOrPolar = true
                }
                seriesList.add(it)
            } ?: run {
                val flatData = root.optJSONArray("data")
                    ?: root.optJSONArray("values")
                    ?: root.optJSONArray("y")
                if (flatData != null && flatData.length() > 0) {
                    parseDataArray(
                        dataArr = flatData,
                        seriesName = yLabel.ifBlank { title.ifBlank { "指标" } },
                        colorHex = root.optString("color", "").trim().takeIf { it.startsWith("#") && (it.length == 7 || it.length == 9) },
                        explicitCategories = explicitCategories,
                        extractedCategories = extractedCategories
                    )?.let { seriesList.add(it) }
                }
            }
        }
        val categories = explicitCategories.ifEmpty { extractedCategories.toList() }
        if (seriesList.isEmpty()) return null

        val pointsArr = root.optJSONArray("points") ?: root.optJSONArray("annotations") ?: JSONArray()
        val highlights = mutableListOf<ChartHighlightPoint>()
        for (k in 0 until pointsArr.length()) {
            val po = pointsArr.optJSONObject(k) ?: continue
            val px = po.optDouble("x", Double.NaN)
            val py = po.optDouble("y", Double.NaN)
            val label = po.optString("label", "").trim()
            if (px.isFinite() && py.isFinite() && label.isNotBlank()) {
                highlights.add(ChartHighlightPoint(px, py, label))
            }
        }

        val resolvedType = if (type == ChartType.LINE && categories.isNotEmpty() && seriesList.all { it.categoryValues.isNotEmpty() }) {
            ChartType.LINE
        } else {
            type
        }
        return ChartSpec(
            type = resolvedType,
            title = title.ifBlank { "数据分析图" },
            xLabel = xLabel,
            yLabel = yLabel,
            categories = categories,
            series = seriesList,
            points = highlights,
            equalAspect = usesParametricOrPolar
        )
    }

    private fun parseDomain(obj: JSONObject): Pair<Double, Double>? {
        val arr = obj.optJSONArray("domain") ?: obj.optJSONArray("thetaRange") ?: obj.optJSONArray("range") ?: return null
        val lo = arr.optDouble(0, Double.NaN)
        val hi = arr.optDouble(1, Double.NaN)
        if (!lo.isFinite() || !hi.isFinite() || hi <= lo) return null
        return lo to hi
    }

    private fun parseSeriesObject(
        sObj: JSONObject,
        index: Int,
        fallbackLabel: String,
        isPolarChart: Boolean,
        rootDomain: Pair<Double, Double>?,
        explicitCategories: List<String>,
        extractedCategories: MutableList<String>
    ): ChartSeries? {
        val sName = sObj.optString("name", fallbackLabel.ifBlank { "系列 ${index + 1}" }).trim()
            .ifBlank { "系列 ${index + 1}" }
        val colorHex = sObj.optString("color", "").trim().takeIf { it.startsWith("#") && (it.length == 7 || it.length == 9) }
        parseExpressionSeries(sObj, sName, colorHex, isPolarChart, rootDomain)?.let { return it }
        val dataArr = sObj.optJSONArray("data") ?: sObj.optJSONArray("values") ?: return null
        return parseDataArray(dataArr, sName, colorHex, explicitCategories, extractedCategories)
    }

    private fun parseExpressionSeries(
        obj: JSONObject,
        seriesName: String,
        colorHex: String?,
        isPolarChart: Boolean,
        fallbackDomain: Pair<Double, Double>?
    ): ChartSeries? {
        val rExpr = obj.optString("r", obj.optString("rFn", "")).trim()
        val xExpr = obj.optString("xFn", "").trim()
        val yExpr = obj.optString("yFn", "").trim()
        val fnExpr = obj.optString("fn", obj.optString("expr", "")).trim()
        val domain = parseDomain(obj) ?: fallbackDomain

        val pts = mutableListOf<ChartDataPoint>()
        when {
            rExpr.isNotBlank() || (isPolarChart && fnExpr.isNotBlank()) -> {
                val expr = rExpr.ifBlank { fnExpr }
                val (tLo, tHi) = domain ?: (0.0 to (2.0 * Math.PI))
                val steps = 180
                for (k in 0..steps) {
                    val theta = tLo + (tHi - tLo) * (k.toDouble() / steps.toDouble())
                    val r = MathExprEvaluator.eval(expr, "t", theta) ?: continue
                    val x = r * kotlin.math.cos(theta)
                    val y = r * kotlin.math.sin(theta)
                    if (x.isFinite() && y.isFinite()) {
                        pts.add(ChartDataPoint(x, y))
                    }
                }
            }
            xExpr.isNotBlank() && yExpr.isNotBlank() -> {
                val (tLo, tHi) = domain ?: (0.0 to (2.0 * Math.PI))
                val steps = 180
                for (k in 0..steps) {
                    val t = tLo + (tHi - tLo) * (k.toDouble() / steps.toDouble())
                    val x = MathExprEvaluator.eval(xExpr, "t", t) ?: continue
                    val y = MathExprEvaluator.eval(yExpr, "t", t) ?: continue
                    pts.add(ChartDataPoint(x, y))
                }
            }
            fnExpr.isNotBlank() -> {
                val (xLo, xHi) = domain ?: (-5.0 to 5.0)
                val steps = 140
                for (k in 0..steps) {
                    val x = xLo + (xHi - xLo) * (k.toDouble() / steps.toDouble())
                    val y = MathExprEvaluator.eval(fnExpr, "x", x) ?: continue
                    pts.add(ChartDataPoint(x, y))
                }
            }
            else -> return null
        }
        if (pts.isEmpty()) return null
        return ChartSeries(name = seriesName, colorHex = colorHex, data = pts)
    }

    private fun parseDataArray(
        dataArr: JSONArray,
        seriesName: String,
        colorHex: String?,
        explicitCategories: List<String>,
        extractedCategories: MutableList<String>
    ): ChartSeries? {
        val xyPoints = mutableListOf<ChartDataPoint>()
        val catVals = mutableListOf<Double>()
        for (j in 0 until dataArr.length()) {
            when (val elem = dataArr.opt(j)) {
                is JSONArray -> {
                    val x = elem.optDouble(0, Double.NaN)
                    val y = elem.optDouble(1, Double.NaN)
                    if (x.isFinite() && y.isFinite()) {
                        xyPoints.add(ChartDataPoint(x, y))
                    }
                }
                is Number -> {
                    val y = elem.toDouble()
                    if (y.isFinite()) {
                        catVals.add(y)
                        xyPoints.add(ChartDataPoint(j.toDouble(), y))
                    }
                }
                is String -> {
                    val y = elem.trim().toDoubleOrNull()
                    if (y != null && y.isFinite()) {
                        catVals.add(y)
                        xyPoints.add(ChartDataPoint(j.toDouble(), y))
                    }
                }
                is JSONObject -> {
                    val objLabel = elem.optString("label", elem.optString("name", "")).trim()
                    if (explicitCategories.isEmpty() && objLabel.isNotBlank() && extractedCategories.size == j) {
                        extractedCategories.add(objLabel)
                    }
                    val x = elem.optDouble("x", j.toDouble())
                    val y = elem.optDouble("y", elem.optDouble("value", Double.NaN))
                    if (x.isFinite() && y.isFinite()) {
                        xyPoints.add(ChartDataPoint(x, y))
                        catVals.add(y)
                    }
                }
            }
        }
        if (xyPoints.isEmpty()) return null
        return ChartSeries(
            name = seriesName,
            colorHex = colorHex,
            data = xyPoints,
            categoryValues = if (explicitCategories.isNotEmpty() || extractedCategories.isNotEmpty() || catVals.size == xyPoints.size) {
                catVals.ifEmpty { xyPoints.map { it.y } }
            } else {
                emptyList()
            }
        )
    }

    fun toPlainSummary(spec: ChartSpec): String = buildString {
        appendLine("[图表：${spec.title}]")
        if (spec.xLabel.isNotBlank() || spec.yLabel.isNotBlank()) {
            appendLine("  坐标轴：X=${spec.xLabel.ifBlank { "-" }}  Y=${spec.yLabel.ifBlank { "-" }}")
        }
        spec.series.forEach { s ->
            val preview = s.data.take(6).joinToString(", ") {
                if (spec.categories.isNotEmpty() && it.x.toInt() in spec.categories.indices) {
                    "${spec.categories[it.x.toInt()]}:${formatNum(it.y)}"
                } else {
                    "(${formatNum(it.x)}, ${formatNum(it.y)})"
                }
            }
            val tail = if (s.data.size > 6) " 等${s.data.size}点" else ""
            appendLine("  • ${s.name}：$preview$tail")
        }
        if (spec.points.isNotEmpty()) {
            appendLine("  关键点：" + spec.points.joinToString("；") { "${it.label}(${formatNum(it.x)}, ${formatNum(it.y)})" })
        }
    }.trimEnd()

    internal fun formatNum(v: Double): String {
        val rounded = kotlin.math.round(v * 100.0) / 100.0
        return if (kotlin.math.abs(rounded - rounded.toLong().toDouble()) < 1e-6) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
        }
    }
}
