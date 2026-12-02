package com.example.ultron

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Accessibility is used only for user-requested actions.
 * This initial version deliberately exposes a small, safe action surface.
 */
class UltronAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No screen contents are recorded or uploaded.
    }

    override fun onInterrupt() {}

    fun clickVisibleText(exactText: String): Boolean {
        val root = rootInActiveWindow ?: return false
        return clickMatchingNode(root, exactText)
    }

    private fun clickMatchingNode(node: AccessibilityNodeInfo, text: String): Boolean {
        if (node.text?.toString()?.equals(text, ignoreCase = true) == true &&
            node.isClickable && node.isEnabled) {
            return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (clickMatchingNode(child, text)) return true
        }
        return false
    }
}
