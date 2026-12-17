package com.mobileagent.app

class HeuristicPlanner : AgentPlanner {
    override suspend fun plan(goal: String, snapshot: ScreenSnapshot): List<PlannedStep> {
        val normalized = goal.trim()
        if (normalized.isBlank()) return emptyList()

        val sensitiveTarget = listOf("password", "otp", "pin", "passcode", "bank", "payment")
            .any { normalized.contains(it, ignoreCase = true) }
        if (sensitiveTarget) return emptyList()

        val consequential = listOf(
            "send", "pay", "purchase", "buy", "delete", "remove",
            "post", "publish", "transfer", "call", "phone"
        ).any { normalized.contains(it, ignoreCase = true) }

        val openAppMatch = Regex(
            """(?i)\b(?:open|launch|go to)\s+(.+?)\s*(?:\b(?:and|then)\b|$)"""
        ).find(normalized)

        val tapMatch = Regex(
            """(?i)\b(?:tap|press|click)\s+(?:on\s+)?(.+)$"""
        ).find(normalized)

        val typeMatch = Regex(
            """(?i)\b(?:type|enter|write)\s+(.+?)\s+(?:in|into)\s+(.+)$"""
        ).find(normalized)

        val scrollRequested = normalized.contains("scroll", ignoreCase = true)

        val steps = mutableListOf<PlannedStep>()
        openAppMatch?.groupValues?.get(1)?.trim()?.let { app ->
            if (app.isNotBlank()) {
                steps += PlannedStep(
                    AgentAction.OpenApp(app),
                    if (consequential) "Open $app and continue a consequential request" else null
                )
            }
        }
        tapMatch?.groupValues?.get(1)?.trim()?.let { target ->
            steps += PlannedStep(
                AgentAction.TapText(target),
                if (consequential) "Tap '$target' for a consequential action" else null
            )
        }
        typeMatch?.let { match ->
            val text = match.groupValues[1].trim()
            val target = match.groupValues[2]
                .replace(Regex("""\b(?:and|then)\b.*$""", RegexOption.IGNORE_CASE), "")
                .trim()
            if (text.isNotBlank() && target.isNotBlank()) {
                steps += PlannedStep(AgentAction.TypeText(text, target))
            }
        }
        if (scrollRequested) steps += PlannedStep(AgentAction.Scroll)
        if (steps.isEmpty()) {
            steps += PlannedStep(
                AgentAction.InspectScreen,
                if (consequential) "Inspect and continue a consequential request" else null
            )
        }
        return steps
    }
}
