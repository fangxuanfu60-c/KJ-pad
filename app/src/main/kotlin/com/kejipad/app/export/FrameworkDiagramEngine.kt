package com.kejipad.app.export

import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque
import java.util.Locale

data class MindmapNode(
    val label: String,
    val note: String = "",
    val children: List<MindmapNode> = emptyList()
)

data class FlowNode(
    val id: String,
    val label: String,
    val subLabel: String = "",
    val kind: String = "step" // "start" / "decision" / "end" / "step"
)

data class FlowEdge(
    val from: String,
    val to: String,
    val label: String = ""
)

sealed class FrameworkSpec {
    abstract val title: String

    data class Mindmap(
        override val title: String,
        val root: MindmapNode
    ) : FrameworkSpec()

    data class Flow(
        override val title: String,
        val direction: String = "TB",
        val nodes: List<FlowNode>,
        val edges: List<FlowEdge>
    ) : FrameworkSpec()
}

/**
 * 原生「思维框架」解析引擎：
 * 1) `mindmap` 支持标准树形 JSON 与缩进 Bullet 树形文本（AI 即使没写 JSON 也能画出结构脑图）；
 * 2) `flow` 支持流程图 JSON（nodes + edges）或 `A -> B -> C` 简写链，自动拓扑分层排布。
 */
object FrameworkDiagramEngine {

    private val TRAILING_COMMA_REGEX = Regex(",\\s*([}\\]])")

    fun parse(rawInput: String, hintLang: String = ""): FrameworkSpec? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null

        if (trimmed.startsWith("{")) {
            val sanitized = trimmed.replace(TRAILING_COMMA_REGEX, "$1")
            val rootJson = runCatching { JSONObject(sanitized) }.getOrNull() ?: return null
            val kind = rootJson.optString("type", hintLang).trim().lowercase(Locale.US)
            return when {
                kind in setOf("flow", "flowchart", "process", "dag") || rootJson.has("edges") || rootJson.has("nodes") ->
                    parseFlowJson(rootJson)
                kind in setOf("mindmap", "tree", "outline", "hierarchy") || rootJson.has("root") || rootJson.has("children") ->
                    parseMindmapJson(rootJson)
                else -> null
            }
        }

        if (hintLang in setOf("flow", "flowchart") && trimmed.contains("->")) {
            return parseArrowFlowLines(trimmed)
        }
        return parseIndentedMindmap(trimmed)
    }

    private fun parseMindmapJson(rootJson: JSONObject): FrameworkSpec.Mindmap? {
        val title = rootJson.optString("title", "知识思维框架").trim().ifBlank { "知识思维框架" }
        val rootObj = rootJson.optJSONObject("root") ?: rootJson
        val rootNode = parseMindmapNodeObj(rootObj, fallbackLabel = title) ?: return null
        return FrameworkSpec.Mindmap(title = title, root = rootNode)
    }

    private fun parseMindmapNodeObj(obj: JSONObject, fallbackLabel: String = "节点"): MindmapNode? {
        val label = obj.optString("label", obj.optString("name", obj.optString("title", fallbackLabel))).trim()
        if (label.isBlank()) return null
        val note = obj.optString("note", obj.optString("desc", "")).trim()
        val childrenArr = obj.optJSONArray("children") ?: obj.optJSONArray("items") ?: JSONArray()
        val children = mutableListOf<MindmapNode>()
        for (i in 0 until childrenArr.length()) {
            when (val elem = childrenArr.opt(i)) {
                is JSONObject -> parseMindmapNodeObj(elem)?.let(children::add)
                is String -> elem.trim().takeIf { it.isNotBlank() }?.let { children.add(MindmapNode(it)) }
            }
        }
        return MindmapNode(label = label, note = note, children = children)
    }

    private fun parseFlowJson(rootJson: JSONObject): FrameworkSpec.Flow? {
        val title = rootJson.optString("title", "逻辑流程图").trim().ifBlank { "逻辑流程图" }
        val direction = if (rootJson.optString("direction", "TB").trim().equals("LR", ignoreCase = true)) "LR" else "TB"
        val nodesArr = rootJson.optJSONArray("nodes") ?: return null
        val nodeList = mutableListOf<FlowNode>()
        val seenIds = mutableSetOf<String>()
        for (i in 0 until nodesArr.length()) {
            val no = nodesArr.optJSONObject(i) ?: continue
            val id = no.optString("id", "n$i").trim().ifBlank { "n$i" }
            val label = no.optString("label", no.optString("text", no.optString("name", id))).trim()
            if (label.isBlank() || !seenIds.add(id)) continue
            val sub = no.optString("sub", no.optString("desc", "")).trim()
            val kind = no.optString("kind", no.optString("shape", "step")).trim().lowercase(Locale.US)
            nodeList.add(FlowNode(id = id, label = label, subLabel = sub, kind = kind))
        }
        if (nodeList.isEmpty()) return null

        val edgesArr = rootJson.optJSONArray("edges") ?: JSONArray()
        val edgeList = mutableListOf<FlowEdge>()
        for (j in 0 until edgesArr.length()) {
            val eo = edgesArr.optJSONObject(j) ?: continue
            val from = eo.optString("from", eo.optString("source", "")).trim()
            val to = eo.optString("to", eo.optString("target", "")).trim()
            if (from.isNotBlank() && to.isNotBlank() && seenIds.contains(from) && seenIds.contains(to)) {
                edgeList.add(FlowEdge(from = from, to = to, label = eo.optString("label", "").trim()))
            }
        }
        if (edgeList.isEmpty() && nodeList.size > 1) {
            for (k in 0 until nodeList.lastIndex) {
                edgeList.add(FlowEdge(nodeList[k].id, nodeList[k + 1].id))
            }
        }
        return FrameworkSpec.Flow(title = title, direction = direction, nodes = nodeList, edges = edgeList)
    }

    private fun parseIndentedMindmap(raw: String): FrameworkSpec.Mindmap? {
        val lines = raw.lines()
            .map { it.trimEnd() }
            .filter { it.isNotBlank() && !it.startsWith("```") }
        if (lines.isEmpty()) return null

        data class RawItem(val indent: Int, val label: String)
        val parsedItems = lines.mapNotNull { line ->
            val leading = line.takeWhile { it == ' ' || it == '\t' }
            val indent = leading.count { it == ' ' } + leading.count { it == '\t' } * 2
            val clean = line.trim()
                .removePrefix("- ").removePrefix("* ").removePrefix("+ ")
                .replace(Regex("^#{1,6}\\s*"), "")
                .trim()
            if (clean.isBlank()) null else RawItem(indent, clean)
        }
        if (parsedItems.size < 2) return null

        val minIndent = parsedItems.minOf { it.indent }
        val topRoots = parsedItems.filter { it.indent == minIndent }
        val normalizedItems = if (topRoots.size > 1) {
            listOf(RawItem(-1, "知识结构总览")) + parsedItems
        } else {
            parsedItems
        }

        class MutableTree(val indent: Int, val label: String) {
            val children = mutableListOf<MutableTree>()
            fun toImmutable(): MindmapNode = MindmapNode(label, children = children.map { it.toImmutable() })
        }

        val root = MutableTree(normalizedItems.first().indent, normalizedItems.first().label)
        val stack = ArrayDeque<MutableTree>().apply { addLast(root) }
        for (i in 1 until normalizedItems.size) {
            val cur = normalizedItems[i]
            while (stack.size > 1 && stack.last().indent >= cur.indent) {
                stack.removeLast()
            }
            val node = MutableTree(cur.indent, cur.label)
            stack.last().children.add(node)
            stack.addLast(node)
        }
        val imm = root.toImmutable()
        return FrameworkSpec.Mindmap(title = imm.label, root = imm)
    }

    private fun parseArrowFlowLines(raw: String): FrameworkSpec.Flow? {
        val nodesMap = LinkedHashMap<String, FlowNode>()
        val edges = mutableListOf<FlowEdge>()
        var idSeq = 1
        fun getOrPutNode(rawLabel: String): FlowNode {
            val clean = rawLabel.trim().removeSurrounding("[", "]").removeSurrounding("(", ")")
            return nodesMap.getOrPut(clean) {
                FlowNode(id = "n${idSeq++}", label = clean)
            }
        }
        raw.lines().map { it.trim() }.filter { it.contains("->") }.forEach { line ->
            val parts = line.split("->").map { it.trim() }.filter { it.isNotBlank() }
            for (i in 0 until parts.lastIndex) {
                val a = getOrPutNode(parts[i])
                val b = getOrPutNode(parts[i + 1])
                edges.add(FlowEdge(a.id, b.id))
            }
        }
        val nodes = nodesMap.values.toList()
        if (nodes.isEmpty()) return null
        return FrameworkSpec.Flow(title = "步骤流程图", direction = "TB", nodes = nodes, edges = edges)
    }

    fun toPlainSummary(spec: FrameworkSpec): String = when (spec) {
        is FrameworkSpec.Mindmap -> buildString {
            appendLine("[思维导图：${spec.title}]")
            fun walk(node: MindmapNode, depth: Int) {
                val pad = "  ".repeat(depth + 1)
                appendLine("$pad• ${node.label}" + if (node.note.isNotBlank()) "（${node.note}）" else "")
                node.children.forEach { walk(it, depth + 1) }
            }
            walk(spec.root, 0)
        }.trimEnd()

        is FrameworkSpec.Flow -> buildString {
            appendLine("[流程图：${spec.title}]")
            val byId = spec.nodes.associateBy { it.id }
            if (spec.edges.isNotEmpty()) {
                spec.edges.forEach { e ->
                    val f = byId[e.from]?.label ?: e.from
                    val t = byId[e.to]?.label ?: e.to
                    val lbl = if (e.label.isNotBlank()) " --(${e.label})--> " else " → "
                    appendLine("  $f$lbl$t")
                }
            } else {
                spec.nodes.forEachIndexed { idx, n ->
                    appendLine("  ${idx + 1}. ${n.label}")
                }
            }
        }.trimEnd()
    }
}
