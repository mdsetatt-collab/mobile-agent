package com.mobileagent.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class MobileAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: MobileAccessibilityService? = null
    }

    override fun onServiceConnected() {
        instance = this
        serviceInfo = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                AccessibilityEvent.TYPE_VIEW_FOCUSED or
                AccessibilityEvent.TYPE_VIEW_CLICKED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun inspectScreen(): ScreenSnapshot {
        val root = rootInActiveWindow ?: return ScreenSnapshot(emptyList())
        val nodes = mutableListOf<VisibleNode>()
        collectNodes(root, nodes)
        root.recycle()
        return ScreenSnapshot(nodes)
    }

    private fun collectNodes(
        source: AccessibilityNodeInfo,
        nodes: MutableList<VisibleNode>,
        depth: Int = 0
    ) {
        if (depth > 40) return

        val bounds = Rect()
        source.getBoundsInScreen(bounds)
        val rawText = source.text?.toString().orEmpty()
        val contentDescription = source.contentDescription?.toString().orEmpty()
        val label = rawText.ifBlank { contentDescription }.take(160)
        val sensitive = source.isPassword || source.isEditable && label.isBlank()

        if (label.isNotBlank() || source.isClickable || source.isScrollable) {
            nodes += VisibleNode(
                label = if (sensitive) "[sensitive field]" else label,
                viewId = source.viewIdResourceName?.substringAfterLast('/'),
                clickable = source.isClickable,
                editable = source.isEditable,
                scrollable = source.isScrollable,
                bounds = bounds
            )
        }

        for (index in 0 until source.childCount) {
            source.getChild(index)?.let {
                collectNodes(it, nodes, depth + 1)
                it.recycle()
            }
        }
    }

    fun findAndTap(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findNode(root, predicate = { node ->
            val label = (node.text?.toString() ?: node.contentDescription?.toString()).orEmpty()
            label.contains(text, ignoreCase = true)
        })
        val clicked = target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        target?.recycle()
        root.recycle()
        return clicked
    }

    fun findAndType(text: String, targetText: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findNode(root, predicate = { node ->
            node.isEditable && (
                node.text?.contains(targetText, ignoreCase = true) == true ||
                    node.contentDescription?.contains(targetText, ignoreCase = true) == true ||
                    node.viewIdResourceName?.contains(targetText, ignoreCase = true) == true ||
                    targetText.isBlank()
            )
        })
        val focused = target?.performAction(AccessibilityNodeInfo.ACTION_FOCUS) == true
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val typed = focused && target?.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            args
        ) == true
        target?.recycle()
        root.recycle()
        return typed
    }

    fun scrollForward(): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findNode(root, predicate = { it.isScrollable })
        val result = target?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) == true
        target?.recycle()
        root.recycle()
        return result
    }

    fun tapBounds(bounds: Rect): Boolean {
        val centerX = (bounds.left + bounds.right) / 2f
        val centerY = (bounds.top + bounds.bottom) / 2f
        val path = Path().apply { moveTo(centerX, centerY) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 80))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    private fun findNode(
        source: AccessibilityNodeInfo,
        predicate: (AccessibilityNodeInfo) -> Boolean,
        depth: Int = 0
    ): AccessibilityNodeInfo? {
        if (depth > 40) return null
        if (predicate(source)) return AccessibilityNodeInfo.obtain(source)
        for (index in 0 until source.childCount) {
            val child = source.getChild(index) ?: continue
            val match = findNode(child, predicate, depth + 1)
            child.recycle()
            if (match != null) return match
        }
        return null
    }
}
