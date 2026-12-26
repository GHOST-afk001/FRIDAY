package com.friday.assistant.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import com.friday.assistant.runtime.FridayRuntime

/**
 * Optional user-enabled automation bridge. It only acts after Android's Accessibility
 * permission has explicitly been granted by the owner.
 */
class FridayAccessibilityService : AccessibilityService() {
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        FridayRuntime.update("AUTOMATION READY", "Accessibility control is connected", true)
    }

    override fun onAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent?) {
        val currentEvent = event ?: return
        val packageName = currentEvent.packageName?.toString()
        if (packageName != WHATSAPP_PACKAGE) {
            if (currentEvent.eventType == android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                pendingWhatsAppReply = null
                pendingWhatsAppReplyAt = 0L
            }
            return
        }
        if (currentEvent.eventType != android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            currentEvent.eventType != android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return
        val pending = pendingWhatsAppReply ?: return
        if (SystemClock.elapsedRealtime() - pendingWhatsAppReplyAt > WHATSAPP_REPLY_TIMEOUT_MS) {
            pendingWhatsAppReply = null
            pendingWhatsAppReplyAt = 0L
            FridayRuntime.update("WHATSAPP REPLY EXPIRED", "WhatsApp was not ready in time; no message was sent by FRIDAY", false)
            return
        }
        if (replyToWhatsApp(pending)) {
            pendingWhatsAppReply = null
            pendingWhatsAppReplyAt = 0L
        }
    }

    fun replyToWhatsApp(replyText: String): Boolean {
        if (replyText.isBlank()) return false
        return try {
            val root = rootInActiveWindow ?: return false
            val entry = findByViewId(root, "$WHATSAPP_PACKAGE:id/entry")
                ?: findEditableNode(root)
                ?: return false
            val args = android.os.Bundle().apply {
                putCharSequence(
                    AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                    replyText
                )
            }
            val setOk = entry.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) ||
                (entry.isFocused && entry.performAction(AccessibilityNodeInfo.ACTION_FOCUS) &&
                    entry.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args))
            if (!setOk) return false

            val send = findByViewId(root, "$WHATSAPP_PACKAGE:id/send")
                ?: findNode(root, "Send")
                ?: findNode(root, "भेजें")
                ?: findNodeByDescription(root, "Send")
                ?: findNodeByDescription(root, "Send message")
                ?: return false
            performClick(send)
        } catch (_: Throwable) {
            false
        }
    }

    private fun findEditableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? =
        findNodeRecursive(root) { node ->
            node.isVisibleToUser && node.isEditable && node.isEnabled
        }

    private fun findByViewId(root: AccessibilityNodeInfo, viewId: String): AccessibilityNodeInfo? {
        return try {
            root.findAccessibilityNodeInfosByViewId(viewId).firstOrNull { it.isVisibleToUser }
        } catch (_: Throwable) {
            null
        }
    }

    override fun onInterrupt() {
        if (instance === this) instance = null
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun clickText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val node = findNode(root, text) ?: return false
        return performClick(node)
    }

    fun clickDescription(description: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val node = findNodeByDescription(root, description) ?: return false
        return performClick(node)
    }

    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)
    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    fun openQuickSettings(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)

    fun openQuickSettingsAndSet(labels: List<String>, desiredEnabled: Boolean): Boolean {
        if (!openQuickSettings()) return false
        fun attempt(remaining: Int) {
            mainHandler.postDelayed({
                if (!isConnected()) {
                    FridayRuntime.update("SETTING NOT CHANGED", "Accessibility service disconnected before the tile could be controlled", false)
                } else if (setQuickSetting(labels, desiredEnabled)) {
                    FridayRuntime.update("SETTING ACTION ACCEPTED", "Quick Settings tile action was accepted; Android state change is not independently verified", true)
                } else if (remaining > 0) {
                    attempt(remaining - 1)
                } else {
                    FridayRuntime.update("SETTING NOT VERIFIED", "Quick Settings tile was not found or its state could not be read safely", false)
                }
            }, 450L)
        }
        attempt(3)
        return true
    }

    fun setQuickSetting(labels: List<String>, desiredEnabled: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val wanted = labels.map { it.trim().lowercase() }.filter { it.isNotBlank() }
        if (wanted.isEmpty()) return false
        val node = findNodeRecursive(root) { candidate ->
            if (!candidate.isVisibleToUser) return@findNodeRecursive false
            val text = candidate.text?.toString()?.trim()?.lowercase().orEmpty()
            val desc = candidate.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            val haystack = "$text $desc"
            wanted.any { haystack.contains(it) }
        } ?: return false

        val current = readToggleState(node) ?: return false
        if (current == desiredEnabled) return true
        return performClick(node)
    }

    private fun readToggleState(node: AccessibilityNodeInfo): Boolean? {
        if (node.isCheckable) return node.isChecked

        val parent = node.parent
        if (parent?.isCheckable == true) return parent.isChecked

        val stateText = listOfNotNull(
            node.text?.toString(),
            node.contentDescription?.toString(),
            parent?.text?.toString(),
            parent?.contentDescription?.toString()
        ).joinToString(" ").lowercase()

        return when {
            Regex("""\b(on|enabled|active|turned on|चालू)\b""").containsMatchIn(stateText) -> true
            Regex("""\b(off|disabled|inactive|turned off|बंद)\b""").containsMatchIn(stateText) -> false
            stateText.contains("चालू") -> true
            stateText.contains("बंद") -> false
            else -> null
        }
    }

    fun scroll(direction: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val candidates = mutableListOf<AccessibilityNodeInfo>()
        findNodeRecursive(root) { node ->
            if (node.isVisibleToUser && node.isScrollable) {
                candidates += node
            }
            false
        }
        val node = candidates.firstOrNull() ?: return false
        val action = if (direction.equals("up", true)) AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        return node.performAction(action)
    }

    fun typeText(value: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val node = findNodeRecursive(root) { it.isVisibleToUser && it.isEditable && it.isEnabled } ?: return false
        val args = android.os.Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_FOCUS) &&
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun swipe(direction: String): Boolean {
        val metrics = resources.displayMetrics
        val x = metrics.widthPixels / 2f
        val y1 = metrics.heightPixels * 0.78f
        val y2 = metrics.heightPixels * 0.22f
        val path = Path().apply {
            if (direction.equals("up", true)) {
                moveTo(x, y1); lineTo(x, y2)
            } else {
                moveTo(x, y2); lineTo(x, y1)
            }
        }
        return dispatchGesture(
            GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 350)).build(),
            null,
            mainHandler
        )
    }

    fun tap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        return dispatchGesture(
            GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 80)).build(),
            null,
            mainHandler
        )
    }

    private fun performClick(node: AccessibilityNodeInfo): Boolean {
        val target = generateSequence(node) { it.parent }.firstOrNull { it.isClickable }
            ?: node
        return target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun findNode(root: AccessibilityNodeInfo, text: String): AccessibilityNodeInfo? {
        val wanted = text.trim().lowercase()
        if (wanted.isBlank()) return null
        val direct = root.findAccessibilityNodeInfosByText(text)
            .firstOrNull { it.isVisibleToUser }
        if (direct != null) return direct
        return findNodeRecursive(root) { node ->
            node.isVisibleToUser && node.text?.toString()?.trim()?.lowercase() == wanted
        }
    }

    private fun findNodeByDescription(root: AccessibilityNodeInfo, description: String): AccessibilityNodeInfo? =
        findNodeRecursive(root) { node ->
            node.isVisibleToUser && node.contentDescription?.toString()?.trim()?.equals(description.trim(), ignoreCase = true) == true
        }

    private fun findNodeRecursive(root: AccessibilityNodeInfo, predicate: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (predicate(root)) return root
        for (i in 0 until root.childCount) {
            val child = root.getChild(i) ?: continue
            val found = findNodeRecursive(child, predicate)
            if (found != null) return found
        }
        return null
    }

    companion object {
        private const val WHATSAPP_PACKAGE = "com.whatsapp"
        private const val WHATSAPP_REPLY_TIMEOUT_MS = 12_000L
        @Volatile private var pendingWhatsAppReply: String? = null
        @Volatile private var pendingWhatsAppReplyAt: Long = 0L
        @Volatile private var instance: FridayAccessibilityService? = null

        fun isConnected(): Boolean = instance != null
        fun clickText(text: String): Boolean = instance?.clickText(text) == true
        fun clickDescription(description: String): Boolean = instance?.clickDescription(description) == true
        fun goHome(): Boolean = instance?.goHome() == true
        fun goBack(): Boolean = instance?.goBack() == true
        fun openRecents(): Boolean = instance?.openRecents() == true
        fun openNotifications(): Boolean = instance?.openNotifications() == true
        fun openQuickSettings(): Boolean = instance?.openQuickSettings() == true
        fun openQuickSettingsAndSet(labels: List<String>, desiredEnabled: Boolean): Boolean =
            instance?.openQuickSettingsAndSet(labels, desiredEnabled) == true
        fun setQuickSetting(labels: List<String>, desiredEnabled: Boolean): Boolean = instance?.setQuickSetting(labels, desiredEnabled) == true
        fun tap(x: Float, y: Float): Boolean = instance?.tap(x, y) == true
        fun scroll(direction: String): Boolean = instance?.scroll(direction) == true
        fun typeText(value: String): Boolean = instance?.typeText(value) == true
        fun swipe(direction: String): Boolean = instance?.swipe(direction) == true
        fun replyToWhatsApp(replyText: String): Boolean {
            val service = instance ?: return false
            return if (service.replyToWhatsApp(replyText)) true else {
                pendingWhatsAppReply = replyText
                pendingWhatsAppReplyAt = SystemClock.elapsedRealtime()
                false
            }
        }
    }
}
