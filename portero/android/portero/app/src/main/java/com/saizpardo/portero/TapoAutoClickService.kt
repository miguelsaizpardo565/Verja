package com.saizpardo.portero

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class TapoAutoClickService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !TapoCameraTrigger.isArmed()) return
        if (event.packageName?.toString() != "com.tplink.iot") return

        val root = rootInActiveWindow ?: return
        val targetNode = findNodeByTextPrefix(root, "tapo verja c52") ?: return
        val clickableNode = findClickableAncestor(targetNode) ?: return

        if (clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            TapoCameraTrigger.disarm()
        }
    }

    override fun onInterrupt() = Unit

    private fun findNodeByTextPrefix(
        node: AccessibilityNodeInfo,
        prefixLower: String
    ): AccessibilityNodeInfo? {
        val text = node.text?.toString()?.trim()?.lowercase()
        val desc = node.contentDescription?.toString()?.trim()?.lowercase()

        if ((text != null && text.startsWith(prefixLower)) ||
            (desc != null && desc.startsWith(prefixLower))
        ) {
            return node
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findNodeByTextPrefix(child, prefixLower)
            if (found != null) return found
        }
        return null
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var current = node
        while (current != null) {
            if (current.isClickable) return current
            current = current.parent
        }
        return null
    }
}