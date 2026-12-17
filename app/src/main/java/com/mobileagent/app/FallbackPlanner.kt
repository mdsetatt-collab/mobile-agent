package com.mobileagent.app

class FallbackPlanner(
    private val remote: AgentPlanner,
    private val fallback: AgentPlanner
) : AgentPlanner {
    override suspend fun plan(goal: String, snapshot: ScreenSnapshot): List<PlannedStep> {
        val remoteSteps = remote.plan(goal, snapshot)
        return remoteSteps.ifEmpty { fallback.plan(goal, snapshot) }
    }
}
