package com.saizpardo.portero

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class TapoAutoClickService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var pollScheduled = false

    private val pollRunnable = object : Runnable {
        override fun run() {
            pollScheduled = false
            if (!TapoCameraTrigger.isArmed()) {
                return
            }

            val clicked = tryClickTapoCamera(source = "poll")
            if (!clicked && TapoCameraTrigger.isArmed()) {
                schedulePollIfNeeded()
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !TapoCameraTrigger.isArmed()) return

        val pkg = event.packageName?.toString()
        if (pkg == "com.tplink.iot") {
            val clicked = tryClickTapoCamera(source = "event:${AccessibilityEvent.eventTypeToString(event.eventType)}")
            if (!clicked && TapoCameraTrigger.isArmed()) {
                schedulePollIfNeeded()
            }
        }
    }

    override fun onInterrupt() {
        cancelPoll()
    }

    override fun onDestroy() {
        cancelPoll()
        super.onDestroy()
    }

    private fun schedulePollIfNeeded() {
        if (pollScheduled) return
        pollScheduled = true
        handler.postDelayed(pollRunnable, POLL_INTERVAL_MS)
    }

    private fun cancelPoll() {
        pollScheduled = false
        handler.removeCallbacks(pollRunnable)
    }

    private fun tryClickTapoCamera(source: String): Boolean {
        val root = rootInActiveWindow
        if (root == null) {
            Log.d(TAG, "[$source] rootInActiveWindow es null")
            return false
        }

        val rootPkg = root.packageName?.toString()
        if (rootPkg != null && rootPkg != TAPO_PACKAGE) {
            Log.d(TAG, "[$source] Ventana activa pertenece a $rootPkg, esperando a $TAPO_PACKAGE")
            return false
        }

        val targetNode = findNodeByTextPrefix(root, TARGET_PREFIX)
        if (targetNode == null) {
            Log.d(TAG, "[$source] Nodo '$TARGET_PREFIX' aún no encontrado")
            return false
        }

        val clickableNode = findClickableAncestor(targetNode)
        if (clickableNode == null) {
            Log.w(TAG, "[$source] Nodo '$TARGET_PREFIX' encontrado, pero sin ancestro clickable")
            return false
        }

        val performed = clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        Log.d(
            TAG,
            "[$source] performAction(ACTION_CLICK) sobre '${targetNode.text ?: targetNode.contentDescription}' -> $performed"
        )

        if (performed) {
            TapoCameraTrigger.disarm()
            cancelPoll()
            TapoVerjaLauncher.launchVerjaAfterTapoClick(this@TapoAutoClickService, 500L)
            return true
        }

        return false
    }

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

    companion object {
        private const val TAG = "TapoAutoClick"
        private const val TAPO_PACKAGE = "com.tplink.iot"
        private const val TARGET_PREFIX = "tapo verja c52"
        private const val POLL_INTERVAL_MS = 350L
    }
}