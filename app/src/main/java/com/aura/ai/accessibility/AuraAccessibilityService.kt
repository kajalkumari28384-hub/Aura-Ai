package com.aura.ai.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.aura.ai.agent.AgentAction
import com.aura.ai.agent.Selector
import com.aura.ai.core.util.AppLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The single source of screen truth for AURA.
 *
 * All public methods must be called on the main thread (the executor wraps
 * them in `withContext(Dispatchers.Main)`).
 */
class AuraAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        markConnected(true)
        AppLogger.i(TAG, "Accessibility service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg != packageName) {
            _lastEventPackage.value = pkg
        }
    }

    override fun onInterrupt() {
        AppLogger.w(TAG, "Accessibility service interrupted by system")
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
            markConnected(false)
            AppLogger.w(TAG, "Accessibility service destroyed")
        }
        HighlightOverlay.destroy()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- Observe

    fun capture(): ScreenObservation? = NodeScanner.scan(rootInActiveWindow)

    fun currentPackage(): String? = rootInActiveWindow?.packageName?.toString()

    fun findNodes(selector: Selector): List<AccessibilityNodeInfo> =
        NodeScanner.find(rootInActiveWindow, selector)

    // ------------------------------------------------------------------- Act

    fun performClick(selector: Selector): NodeActionResult {
        val candidates = findNodes(selector)
        if (candidates.isEmpty()) {
            return NodeActionResult.NotFound("Element nahi mila: [${selector.describe()}]")
        }
        val node = candidates.firstOrNull { it.isEnabled } ?: candidates.first()

        // 1. Direct click when clickable.
        if (node.isClickable) {
            return if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                NodeActionResult.Success("clicked '${node.label()}'")
            } else {
                NodeActionResult.Failure("ACTION_CLICK false return '${node.label()}'")
            }
        }

        // 2. Walk up to the nearest clickable ancestor.
        var parent = node.parent
        var hops = 0
        while (parent != null && hops < 8) {
            if (parent.isClickable) {
                return if (parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    NodeActionResult.Success("clicked ancestor of '${node.label()}'")
                } else {
                    NodeActionResult.Failure("ancestor click failed")
                }
            }
            parent = parent.parent
            hops++
        }

        // 3. Fall back to a real tap gesture at the element's centre.
        val rect = NodeScanner.boundsOf(node)
        if (rect.width() > 0 && rect.height() > 0) {
            val ok = tap(rect.centerX(), rect.centerY())
            return if (ok) {
                NodeActionResult.Success("tapped centre of '${node.label()}' at ${rect.centerX()},${rect.centerY()}")
            } else {
                NodeActionResult.Failure("gesture tap failed")
            }
        }
        return NodeActionResult.NotFound("Element has no bounds: [${selector.describe()}]")
    }

    fun performScroll(direction: String, count: Int, selector: Selector? = null): NodeActionResult {
        val scrollable = NodeScanner.findScrollable(rootInActiveWindow, selector)
        val action = when (direction) {
            "down", "right" -> AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            else -> AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        if (scrollable != null && scrollable.isScrollable) {
            var performed = 0
            repeat(count) {
                if (scrollable.performAction(action)) performed++
            }
            return if (performed > 0) {
                NodeActionResult.Success("scrolled '$direction' x$performed via ${scrollable.label()}")
            } else {
                NodeActionResult.Failure("scroll action returned false (end of list?)")
            }
        }

        // No scrollable node → real swipe gesture on screen.
        val metrics = resources.displayMetrics
        val cx = metrics.widthPixels / 2f
        val startY: Float
        val endY: Float
        when (direction) {
            "down" -> { startY = metrics.heightPixels * 0.75f; endY = metrics.heightPixels * 0.25f }
            "up" -> { startY = metrics.heightPixels * 0.25f; endY = metrics.heightPixels * 0.75f }
            else -> {
                val sx = if (direction == "right") metrics.widthPixels * 0.8f else metrics.widthPixels * 0.2f
                val ex = if (direction == "right") metrics.widthPixels * 0.2f else metrics.widthPixels * 0.8f
                repeat(count) { swipe(sx, metrics.heightPixels / 2f, ex, metrics.heightPixels / 2f) }
                return NodeActionResult.Success("swiped '$direction' x$count (gesture)")
            }
        }
        repeat(count) { swipe(cx, startY, cx, endY) }
        return NodeActionResult.Success("swiped '$direction' x$count (gesture)")
    }

    fun performSetText(selector: Selector?, text: String): NodeActionResult {
        val node = NodeScanner.findEditable(rootInActiveWindow, selector)
            ?: return NodeActionResult.NotFound("Editable field nahi mila")
        val args = android.os.Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            node.refresh()
            val now = node.text?.toString().orEmpty()
            if (now.contains(text)) {
                NodeActionResult.Success("typed into '${node.label()}'")
            } else {
                NodeActionResult.Success("SET_TEXT accepted (current value: '${now.take(40)}')")
            }
        } else {
            NodeActionResult.Failure("SET_TEXT rejected by '${node.label()}'")
        }
    }

    fun tap(x: Int, y: Int): Boolean {
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 300): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun performGlobal(kind: String): Boolean = when (kind) {
        "back" -> performGlobalAction(GLOBAL_ACTION_BACK)
        "home" -> performGlobalAction(GLOBAL_ACTION_HOME)
        "recents" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
        else -> false
    }

    // -------------------------------------------------------------- Highlight

    fun highlight(selector: Selector?, mode: String): NodeActionResult {
        if (!HighlightOverlay.canDraw(this)) {
            return NodeActionResult.Failure(
                "Overlay permission nahi hai — Settings → AURA → Display over other apps enable karein",
            )
        }
        val targets = if (selector == null) {
            collectVisibleTargets()
        } else {
            findNodes(selector).map { NodeScanner.boundsOf(it) to it.label() }
                .filter { (r, _) -> r.width() > 0 && r.height() > 0 }
        }
        if (targets.isEmpty()) {
            return NodeActionResult.NotFound(
                if (selector == null) "Koi visible clickable option nahi mila"
                else "Highlight target nahi mila: [${selector.describe()}]",
            )
        }
        HighlightOverlay.show(
            context = this,
            targets = targets,
            label = if (selector == null) "${targets.size} options" else selector.describe(),
            mode = mode,
        )
        return NodeActionResult.Success("highlighted ${targets.size} target(s) ($mode)")
    }

    fun clearHighlight() = HighlightOverlay.hide()

    private fun collectVisibleTargets(): List<Pair<Rect, String>> {
        val out = mutableListOf<Pair<Rect, String>>()
        val queue: ArrayDeque<AccessibilityNodeInfo> = ArrayDeque()
        rootInActiveWindow?.let { queue.add(it) }
        while (queue.isNotEmpty() && out.size < 40) {
            val node = queue.removeFirst()
            if ((node.isClickable || node.isScrollable) && node.isEnabled) {
                val rect = NodeScanner.boundsOf(node)
                if (rect.width() > 10 && rect.height() > 10) out.add(rect to node.label())
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { if (it != null) queue.add(it) }
            }
        }
        return out
    }

    /** OCR match highlight: highlights every node whose text contains [needle]. */
    fun highlightTextMatches(needle: String): NodeActionResult =
        highlight(Selector(textContains = needle), "guide")

    private fun AccessibilityNodeInfo.label(): String =
        text?.toString()?.take(40) ?: contentDescription?.toString()?.take(40)
            ?: className?.toString()?.substringAfterLast('.') ?: "node"

    companion object {
        private const val TAG = "AuraA11y"

        @Volatile
        var instance: AuraAccessibilityService? = null
            private set

        private val _connected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = _connected

        private val _lastEventPackage = MutableStateFlow<String?>(null)
        val lastEventPackage: StateFlow<String?> = _lastEventPackage

        internal fun markConnected(value: Boolean) {
            _connected.value = value
        }
    }
}
