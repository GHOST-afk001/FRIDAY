package com.friday.assistant.runtime

import com.friday.assistant.commands.FridayAction
import java.util.Locale

object FridaySafetyPolicy {
    fun requiresConfirmation(action: FridayAction): Boolean = when (action) {
        is FridayAction.DialContact, is FridayAction.DialNumber,
        is FridayAction.SmsContact, FridayAction.EmergencySos -> true
        is FridayAction.AccessibilityCommand -> requiresUiConfirmation(action.command)
        is FridayAction.Sequence -> action.actions.any(::requiresConfirmation)
        else -> false
    }

    private fun requiresUiConfirmation(command: String): Boolean {
        val c = command.trim().lowercase(Locale.ROOT)
        if (c.startsWith("whatsapp_message|") || c.startsWith("tap ")) return true
        if (c.startsWith("type ") || c.startsWith("text ") || c.startsWith("scroll ") || c.startsWith("swipe ")) return false
        if (c == "back" || c == "home" || c == "recents" || c == "open notifications") return false
        if (c.startsWith("click ") || c.startsWith("tap ")) {
            val target = c.substringAfter(' ').trim()
            return listOf("send","submit","purchase","buy","pay","delete","remove","confirm","transfer","order","post","publish","logout").any { word ->
                Regex("(?<![a-z0-9])" + Regex.escape(word) + "(?![a-z0-9])").containsMatchIn(target)
            }
        }
        return false
    }

    fun describeSensitive(action: FridayAction): String? = when (action) {
        is FridayAction.DialContact -> "Call ${action.name}"
        is FridayAction.DialNumber -> "Call ${action.number}"
        is FridayAction.SmsContact -> "Send message to ${action.name}"
        FridayAction.EmergencySos -> "Start emergency call"
        else -> null
    }
}