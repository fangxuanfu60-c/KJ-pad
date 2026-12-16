package com.kejipad.app.ui.components

// Reveal existing equality chains only. Never split nested expressions or LaTeX environments.
internal fun formulaStages(latex: String): List<String> {
    if (listOf("\\begin", "\\end", "\\\\", "\\left", "\\right", "&", "\n", "<=", ">=", "!=", "==", ":=").any { it in latex }) return emptyList()
    var depth = 0
    val parts = mutableListOf<String>()
    var start = 0
    for ((index, c) in latex.withIndex()) {
        when (c) {
            '{', '(', '[' -> depth++
            '}', ')', ']' -> if (--depth < 0) return emptyList()
            '=' -> if (depth == 0) {
                if (latex.substring(start, index).isBlank()) return emptyList()
                if (start > 0) parts += latex.take(index).trim()
                start = index + 1
            }
        }
    }
    if (depth != 0 || parts.isEmpty() || latex.substring(start).isBlank()) return emptyList()
    return parts + latex
}
