package com.openminde.jarvis.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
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

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 350L): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    companion object {
        private const val TAG = "JarvisA11y"
        @Volatile var instance: JarvisAccessibilityService? = null
            private set
    }
}
