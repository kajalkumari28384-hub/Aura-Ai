package com.aura.ai.accessibility

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject

/** One addressable element of the current screen. */
data class NodeDescriptor(
    val index: Int,
    val text: String,
    val desc: String,
    val className: String,
    val viewId: String,
    val bounds: String,
    val clickable: Boolean,
    val scrollable: Boolean,
    val editable: Boolean,
    val focused: Boolean,
    val enabled: Boolean,
)

/**
 * Structured observation of the screen handed to the planning AI.
 * [visibleText] is capped and [nodes] are bounded so a 6 GB device never
 * chokes on an enormous view tree.
 */
data class ScreenObservation(
    val packageName: String?,
    val visibleText: String,
    val nodes: List<NodeDescriptor>,
    val truncated: Boolean,
    val capturedAt: Long = System.currentTimeMillis(),
) {
    fun shortSummary(maxChars: Int = 400): String =
        visibleText.take(maxChars).replace("\n", " | ")
}

/** Outcome of a node-level operation. */
sealed class NodeActionResult {
    data class Success(val detail: String) : NodeActionResult()
    data class NotFound(val reason: String) : NodeActionResult()
    data class Failure(val reason: String) : NodeActionResult()
}

/**
 * Walks an [AccessibilityNodeInfo] tree into a bounded [ScreenObservation]
 * and resolves [Selector]s against it.
 */
object NodeScanner {

    private const val MAX_NODES = 400
    private const val MAX_TEXT = 4000
    private const val MAX_PROMPT_ELEMENTS = 80
    private const val MAX_DEPTH = 30

    fun scan(root: AccessibilityNodeInfo?): ScreenObservation? {
        if (root == null) return null
        val nodes = mutableListOf<NodeDescriptor>()
        val text = StringBuilder()
        var truncated = false

        data class Item(val node: AccessibilityNodeInfo, val depth: Int)
        val queue: ArrayDeque<Item> = ArrayDeque()
        queue.add(Item(root, 0))

        while (queue.isNotEmpty()) {
            val item = queue.removeFirst()
            if (item.depth > MAX_DEPTH) {
                truncated = true
                continue
            }
            val node = item.node
            val nodeText = node.text?.toString().orEmpty()
            val desc = node.contentDescription?.toString().orEmpty()
            val rect = Rect()
            node.getBoundsInScreen(rect)

            if (nodes.size < MAX_NODES) {
                nodes.add(
                    NodeDescriptor(
                        index = nodes.size,
                        text = nodeText.take(200),
                        desc = desc.take(200),
                        className = node.className?.toString().orEmpty().substringAfterLast('.'),
                        viewId = node.viewIdResourceName.orEmpty().substringAfterLast('/'),
                        bounds = "[${rect.left},${rect.top}][${rect.right},${rect.bottom}]",
                        clickable = node.isClickable,
                        scrollable = node.isScrollable,
                        editable = node.isEditable,
                        focused = node.isFocused,
                        enabled = node.isEnabled,
                    ),
                )
            } else {
                truncated = true
            }

            val label = nodeText.ifEmpty { desc }
            if (label.isNotBlank()) {
                if (text.length + label.length + 1 > MAX_TEXT) {
                    truncated = true
                } else {
                    if (text.isNotEmpty()) text.append('\n')
                    text.append(label.take(300))
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { child ->
                    if (child != null) queue.add(Item(child, item.depth + 1))
                }
            }
        }

        return ScreenObservation(
            packageName = root.packageName?.toString(),
            visibleText = text.toString(),
            nodes = nodes,
            truncated = truncated,
        )
    }

    /** Compact JSON of the observation for the planner prompt. */
    fun toPromptJson(obs: ScreenObservation): String {
        val elements = JSONArray()
        obs.nodes.asSequence()
            .filter { it.text.isNotBlank() || it.desc.isNotBlank() || it.clickable || it.scrollable || it.editable }
            .take(MAX_PROMPT_ELEMENTS)
            .forEach { n ->
                elements.put(
                    JSONObject().apply {
                        put("i", n.index)
                        if (n.text.isNotBlank()) put("t", n.text)
                        if (n.desc.isNotBlank()) put("d", n.desc)
                        if (n.className.isNotBlank()) put("c", n.className)
                        if (n.viewId.isNotBlank()) put("id", n.viewId)
                        put("b", n.bounds)
                        if (n.clickable) put("click", true)
                        if (n.scrollable) put("scroll", true)
                        if (n.editable) put("edit", true)
                    },
                )
            }
        return JSONObject()
            .put("package", obs.packageName ?: "?")
            .put("text", obs.visibleText.take(2500))
            .put("elements", elements)
            .put("truncated", obs.truncated)
            .toString()
    }

    /** All nodes matching a selector (index narrows within the matches). */
    fun find(root: AccessibilityNodeInfo?, selector: com.aura.ai.agent.Selector): List<AccessibilityNodeInfo> {
        if (root == null) return emptyList()
        val out = mutableListOf<AccessibilityNodeInfo>()
        val queue: ArrayDeque<AccessibilityNodeInfo> = ArrayDeque()
        queue.add(root)
        while (queue.isNotEmpty() && out.size < 250) {
            val node = queue.removeFirst()
            if (baseMatches(node, selector)) out.add(node)
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { if (it != null) queue.add(it) }
            }
        }
        val idx = selector.index
        return if (idx != null) out.getOrNull(idx)?.let { listOf(it) } ?: emptyList() else out
    }

    private fun baseMatches(node: AccessibilityNodeInfo, s: com.aura.ai.agent.Selector): Boolean {
        val text = node.text?.toString()
        val desc = node.contentDescription?.toString()
        val id = node.viewIdResourceName
        val cls = node.className?.toString()

        val textOk = when {
            s.text != null -> text == s.text
            s.textContains != null -> text?.contains(s.textContains, ignoreCase = true) == true
            else -> false
        }
        val descOk = s.desc != null &&
            (desc == s.desc || desc?.contains(s.desc, ignoreCase = true) == true)
        val idOk = s.viewId != null && id != null &&
            (id == s.viewId || id.endsWith("/${s.viewId}"))
        val clsOk = s.className != null && cls?.contains(s.className, ignoreCase = true) == true

        // Every criterion that was provided must match.
        var required = false
        var ok = true
        if (s.text != null || s.textContains != null) {
            required = true
            if (!textOk) ok = false
        }
        if (s.desc != null) {
            required = true
            if (!descOk) ok = false
        }
        if (s.viewId != null) {
            required = true
            if (!idOk) ok = false
        }
        if (s.className != null) {
            required = true
            if (!clsOk) ok = false
        }
        return required && ok
    }

    /** First scrollable node (optionally restricted by a selector). */
    fun findScrollable(
        root: AccessibilityNodeInfo?,
        selector: com.aura.ai.agent.Selector? = null,
    ): AccessibilityNodeInfo? {
        if (root == null) return null
        val queue: ArrayDeque<AccessibilityNodeInfo> = ArrayDeque()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isScrollable && (selector == null || baseMatches(node, selector))) return node
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { if (it != null) queue.add(it) }
            }
        }
        return null
    }

    /** First editable node, preferring the focused one. */
    fun findEditable(
        root: AccessibilityNodeInfo?,
        selector: com.aura.ai.agent.Selector? = null,
    ): AccessibilityNodeInfo? {
        if (root == null) return null
        var fallback: AccessibilityNodeInfo? = null
        val queue: ArrayDeque<AccessibilityNodeInfo> = ArrayDeque()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isEditable && (selector == null || baseMatches(node, selector))) {
                if (node.isFocused) return node
                if (fallback == null) fallback = node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { if (it != null) queue.add(it) }
            }
        }
        return fallback
    }

    fun boundsOf(node: AccessibilityNodeInfo): Rect {
        val rect = Rect()
        node.getBoundsInScreen(rect)
        return rect
    }
}
