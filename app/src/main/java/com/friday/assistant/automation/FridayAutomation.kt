package com.friday.assistant.automation

/** Safe command bridge for explicit cross-app UI automation. */
object FridayAutomation {
    fun isConnected(): Boolean = FridayAccessibilityService.isConnected()

    fun openQuickSettings(): Boolean = FridayAccessibilityService.openQuickSettings()
    fun openQuickSettingsAndSet(labels: List<String>, desiredEnabled: Boolean): Boolean =
        FridayAccessibilityService.openQuickSettingsAndSet(labels, desiredEnabled)
    fun setQuickSetting(labels: List<String>, desiredEnabled: Boolean): Boolean = FridayAccessibilityService.setQuickSetting(labels, desiredEnabled)
    fun clickVisibleText(text: String): Boolean = FridayAccessibilityService.clickText(text)
    fun scroll(direction: String): Boolean = FridayAccessibilityService.scroll(direction)
    fun typeText(value: String): Boolean = FridayAccessibilityService.typeText(value)
    fun swipe(direction: String): Boolean = FridayAccessibilityService.swipe(direction)

    fun clickSend(): Boolean = FridayAccessibilityService.clickText("Send") || FridayAccessibilityService.clickText("भेजें") || FridayAccessibilityService.clickDescription("Send")

    fun replyToWhatsApp(message: String): Boolean = FridayAccessibilityService.replyToWhatsApp(message)
    fun tryExecute(input: String): Boolean {
        if (!FridayAccessibilityService.isConnected()) return false
        val text = input.trim()
        val lower = text.lowercase()
        return when {
            lower == "go home" || lower == "home" || lower == "ghar jao" ->
                FridayAccessibilityService.goHome()
            lower == "go back" || lower == "back" || lower == "peeche jao" ->
                FridayAccessibilityService.goBack()
            lower == "open recents" || lower == "recent apps" ->
                FridayAccessibilityService.openRecents()
            lower == "open notifications" || lower == "notifications kholo" ->
                FridayAccessibilityService.openNotifications()
            lower.startsWith("click ") -> {
                val target = text.substringAfter("click ", "").trim()
                if (target.isBlank()) return false
                FridayAccessibilityService.clickText(target)
            }
            lower.startsWith("type ") || lower.startsWith("text ") -> {
                val value = text.substringAfter(' ').trim()
                if (value.isBlank()) return false
                FridayAccessibilityService.typeText(value)
            }
            lower == "scroll up" || lower == "upar scroll karo" ->
                FridayAccessibilityService.scroll("up")
            lower == "scroll down" || lower == "neeche scroll karo" ->
                FridayAccessibilityService.scroll("down")
            lower == "swipe up" ->
                FridayAccessibilityService.swipe("up")
            lower == "swipe down" ->
                FridayAccessibilityService.swipe("down")
            lower.startsWith("tap ") -> {
                val parts = text.substringAfter("tap ").trim().split(Regex("\\s+"))
                if (parts.size != 2) return false
                val x = parts[0].toFloatOrNull() ?: return false
                val y = parts[1].toFloatOrNull() ?: return false
                FridayAccessibilityService.tap(x, y)
            }
            else -> false
        }
    }
}
