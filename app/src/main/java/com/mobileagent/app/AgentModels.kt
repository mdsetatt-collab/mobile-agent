package com.mobileagent.app

import android.graphics.Rect

data class VisibleNode(
    val label: String,
    val viewId: String?,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val bounds: Rect
)

data class ScreenSnapshot(val nodes: List<VisibleNode>)

sealed interface AgentAction {
    data object InspectScreen : AgentAction
    data class OpenApp(val packageName: String) : AgentAction
    data class TapText(val text: String) : AgentAction
    data class TypeText(val text: String, val target: String = "") : AgentAction
    data object Scroll : AgentAction
    data object Stop : AgentAction
}

data class PlannedStep(
    val action: AgentAction,
    val confirmationReason: String? = null
)

interface AgentPlanner {
    suspend fun plan(goal: String, snapshot: ScreenSnapshot): List<PlannedStep>
}

object Redactor {
    private val sensitivePatterns = listOf(
        Regex("""(?i)\b(password|otp|pin|passcode|code)\b\s*[:=]?\s*\S+"""),
        Regex("""\b\d{6,12}\b""")
    )

    fun text(value: String): String {
        var result = value
        sensitivePatterns.forEach { result = it.replace(result, "[REDACTED]") }
        return result
    }
}
