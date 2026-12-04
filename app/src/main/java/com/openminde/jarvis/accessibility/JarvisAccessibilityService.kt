package com.openminde.jarvis.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.util.Log

/**
 * User-enabled accessibility bridge for visible UI navigation.
 * Sensitive actions (sending, deleting, purchasing, account changes) must be confirmed
 * by the user in the assistant conversation before a gesture or click is dispatched.
 */
class JarvisAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.i(TAG, "Accessibility bridge connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally do not record screen contents or text globally.
        // The agent will request a scoped snapshot only while executing an approved task.
    }

    override fun onInterrupt() {
        Log.i(TAG, "Accessibility bridge interrupted")
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun clickNode(node: AccessibilityNodeInfo): Boolean {
        if (!node.isVisibleToUser || !node.isEnabled) return false
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    /** Clicks a visible, enabled node matching user-visible text or content description. */
    fun clickByLabel(label: String): Boolean {
        if (label.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(label)
        val target = matches.firstOrNull {
            it.isVisibleToUser && it.isEnabled && it.isClickable
        }
        return target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    /** Enters text only into a visible editable field explicitly targeted by its label. */
    fun setTextByLabel(label: String, value: String): Boolean {
        if (label.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        val target = root.findAccessibilityNodeInfosByText(label).firstOrNull {
            it.isVisibleToUser && it.isEnabled && it.isEditable && !it.isPassword
        } ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    /** Scrolls the first visible scrollable container in the requested direction. */
    fun scroll(forward: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val action = if (forward) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        val target = root.findScrollableNode() ?: return false
        return target.performAction(action)
    }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 350L): Boolean {
        if (durationMs !in 80L..2_000L) return false
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    private fun AccessibilityNodeInfo.findScrollableNode(): AccessibilityNodeInfo? {
        if (isVisibleToUser && isScrollable) return this
        for (index in 0 until childCount) {
            val child = getChild(index) ?: continue
            val match = child.findScrollableNode()
            if (match != null) return match
        }
        return null
    }

    companion object {
        private const val TAG = "JarvisA11y"
        @Volatile var instance: JarvisAccessibilityService? = null
            private set
    }
}
