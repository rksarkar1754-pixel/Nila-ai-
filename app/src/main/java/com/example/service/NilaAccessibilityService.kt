package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

data class AccessibilityActionResult(
    val success: Boolean,
    val message: String
)

class NilaAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityBridge.attach(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString().orEmpty()
        if (pkg.isNotBlank() && pkg != packageName) {
            AccessibilityBridge.updateActivePackage(pkg)
        }
    }

    override fun onInterrupt() {
        DiagnosticLogBus.log("Accessibility", "Accessibility service interrupted")
    }

    override fun onDestroy() {
        AccessibilityBridge.detach()
        super.onDestroy()
    }

    fun readVisibleScreenSummary(maxItems: Int = 32): String {
        val root = rootInActiveWindow ?: return "No active window accessible."
        val pkg = root.packageName?.toString().orEmpty()
        val items = mutableListOf<String>()

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 14 || items.size >= maxItems) return
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val label = when {
                text.isNotEmpty() -> text
                desc.isNotEmpty() -> desc
                else -> ""
            }
            if (label.isNotEmpty()) {
                val flags = buildList {
                    if (node.isClickable) add("clickable")
                    if (node.isEditable) add("editable")
                    if (node.isScrollable) add("scrollable")
                }.joinToString(",")
                val suffix = if (flags.isNotEmpty()) " [$flags]" else ""
                items.add("${label.take(70)}$suffix")
            }
            for (i in 0 until node.childCount) {
                if (items.size >= maxItems) break
                val child = node.getChild(i)
                traverse(child, depth + 1)
            }
        }

        traverse(root, 0)
        return if (items.isEmpty()) {
            "Active app: $pkg (no readable text nodes)"
        } else {
            "Active app: $pkg\nElements:\n- " + items.joinToString("\n- ")
        }
    }

    fun clickNodeByText(query: String): AccessibilityActionResult {
        val root = rootInActiveWindow
            ?: return AccessibilityActionResult(false, "স্ক্রিনের কোনো অ্যাক্টিভ উইন্ডো পাওয়া যায়নি।")

        val normalizedQuery = query.trim().lowercase()
        if (normalizedQuery.isBlank()) {
            return AccessibilityActionResult(false, "ক্লিক করার জন্য কোনো নাম দেওয়া হয়নি।")
        }

        val match = findBestMatchingNode(root, normalizedQuery)
            ?: return AccessibilityActionResult(false, "'$query' নামের কোনো বাটন বা আইটেম স্ক্রিনে পাওয়া যায়নি।")

        val clickableTarget = findClickableAncestor(match)
        val clicked = clickableTarget?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false
        return if (clicked) {
            DiagnosticLogBus.log("Accessibility", "Clicked node matching '$query'")
            AccessibilityActionResult(true, "'$query' ক্লিক করা হয়েছে।")
        } else {
            AccessibilityActionResult(false, "'$query' পাওয়া গেছে কিন্তু ক্লিক করা যায়নি।")
        }
    }

    fun typeText(targetHint: String?, textToType: String, pressSend: Boolean): AccessibilityActionResult {
        val root = rootInActiveWindow
            ?: return AccessibilityActionResult(false, "স্ক্রিনের কোনো অ্যাক্টিভ উইন্ডো পাওয়া যায়নি।")

        val editableNodes = mutableListOf<AccessibilityNodeInfo>()
        collectNodes(root, editableNodes) { it.isEditable }

        val targetNode = when {
            !targetHint.isNullOrBlank() -> {
                editableNodes.firstOrNull { node ->
                    val hint = node.hintText?.toString()?.lowercase().orEmpty()
                    val text = node.text?.toString()?.lowercase().orEmpty()
                    val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
                    val q = targetHint.trim().lowercase()
                    hint.contains(q) || text.contains(q) || desc.contains(q)
                } ?: editableNodes.firstOrNull { it.isFocused } ?: editableNodes.firstOrNull()
            }
            else -> editableNodes.firstOrNull { it.isFocused } ?: editableNodes.firstOrNull()
        }

        if (targetNode == null) {
            return AccessibilityActionResult(false, "টাইপ করার জন্য কোনো টেক্সট বক্স পাওয়া যায়নি।")
        }

        targetNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, textToType)
        }
        val setOk = targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!setOk) {
            return AccessibilityActionResult(false, "টেক্সট বক্সে লেখা বসানো যায়নি।")
        }

        DiagnosticLogBus.log("Accessibility", "Typed text into field (${textToType.length} chars)")

        if (pressSend) {
            val sendKeywords = listOf("send", "পাঠান", "submit", "search", "খুঁজুন", "go", "done")
            val sendNode = sendKeywords.firstNotNullOfOrNull { kw ->
                findBestMatchingNode(root, kw)?.let { findClickableAncestor(it) }
            }
            if (sendNode != null) {
                sendNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                DiagnosticLogBus.log("Accessibility", "Clicked Send/Search button")
                return AccessibilityActionResult(true, "'$textToType' লিখে পাঠানো হয়েছে।")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                targetNode.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            }
        }
        return AccessibilityActionResult(true, "টেক্সট বক্সে '$textToType' লেখা হয়েছে।")
    }

    fun scrollScreen(direction: String): AccessibilityActionResult {
        val root = rootInActiveWindow
            ?: return AccessibilityActionResult(false, "স্ক্রল করার জন্য অ্যাক্টিভ উইন্ডো পাওয়া যায়নি।")

        val normalized = direction.trim().lowercase()
        val isBackward = normalized.contains("up") || normalized.contains("উপরে") || normalized.contains("back") || normalized.contains("left")

        val scrollables = mutableListOf<AccessibilityNodeInfo>()
        collectNodes(root, scrollables) { it.isScrollable }
        val action = if (isBackward) {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        }

        for (node in scrollables) {
            if (node.performAction(action)) {
                DiagnosticLogBus.log("Accessibility", "Scrolled $direction via node action")
                return AccessibilityActionResult(
                    true,
                    if (isBackward) "স্ক্রিন উপরে স্ক্রল করা হয়েছে।" else "স্ক্রিন নিচে স্ক্রল করা হয়েছে।"
                )
            }
        }

        // Gesture fallback
        val metrics = resources.displayMetrics
        val cx = metrics.widthPixels / 2f
        val startY = if (isBackward) metrics.heightPixels * 0.30f else metrics.heightPixels * 0.72f
        val endY = if (isBackward) metrics.heightPixels * 0.72f else metrics.heightPixels * 0.30f
        val path = Path().apply {
            moveTo(cx, startY)
            lineTo(cx, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 280L))
            .build()
        val dispatched = dispatchGesture(gesture, null, null)
        return if (dispatched) {
            AccessibilityActionResult(
                true,
                if (isBackward) "স্ক্রিন উপরে স্ক্রল করা হয়েছে।" else "স্ক্রিন নিচে স্ক্রল করা হয়েছে।"
            )
        } else {
            AccessibilityActionResult(false, "এই স্ক্রিনটি স্ক্রল করা যায়নি।")
        }
    }

    fun performGlobalCommand(command: String): AccessibilityActionResult {
        val norm = command.trim().lowercase()
        val actionId = when {
            norm.contains("back") || norm.contains("পিছনে") -> GLOBAL_ACTION_BACK
            norm.contains("home") || norm.contains("হোম") -> GLOBAL_ACTION_HOME
            norm.contains("recent") || norm.contains("রিসেন্ট") -> GLOBAL_ACTION_RECENTS
            norm.contains("notif") || norm.contains("নোটিফিকেশন") -> GLOBAL_ACTION_NOTIFICATIONS
            norm.contains("screenshot") || norm.contains("স্ক্রিনশট") -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) GLOBAL_ACTION_TAKE_SCREENSHOT else GLOBAL_ACTION_HOME
            }
            else -> return AccessibilityActionResult(false, "অজানা সিস্টেম কমান্ড: $command")
        }
        val ok = performGlobalAction(actionId)
        return if (ok) {
            DiagnosticLogBus.log("Accessibility", "Performed global action: $command")
            AccessibilityActionResult(true, "$command সম্পন্ন হয়েছে।")
        } else {
            AccessibilityActionResult(false, "$command কার্যকর করা যায়নি।")
        }
    }

    private fun findBestMatchingNode(root: AccessibilityNodeInfo, queryLower: String): AccessibilityNodeInfo? {
        val candidates = mutableListOf<AccessibilityNodeInfo>()
        collectNodes(root, candidates) { node ->
            val t = node.text?.toString()?.lowercase().orEmpty()
            val d = node.contentDescription?.toString()?.lowercase().orEmpty()
            t.contains(queryLower) || d.contains(queryLower)
        }
        return candidates.firstOrNull {
            val t = it.text?.toString()?.lowercase().orEmpty()
            val d = it.contentDescription?.toString()?.lowercase().orEmpty()
            t == queryLower || d == queryLower
        } ?: candidates.firstOrNull { findClickableAncestor(it) != null } ?: candidates.firstOrNull()
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var current = node
        var steps = 0
        while (current != null && steps < 6) {
            if (current.isClickable) return current
            current = current.parent
            steps++
        }
        return node
    }

    private fun collectNodes(
        node: AccessibilityNodeInfo?,
        out: MutableList<AccessibilityNodeInfo>,
        depth: Int = 0,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ) {
        if (node == null || depth > 16 || out.size >= 40) return
        if (predicate(node)) {
            out.add(node)
        }
        for (i in 0 until node.childCount) {
            collectNodes(node.getChild(i), out, depth + 1, predicate)
        }
    }
}
