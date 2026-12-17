package com.mobileagent.app

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeuristicPlannerTest {
    private val planner = HeuristicPlanner()

    @Test
    fun openSettingsProducesOpenAction() = runTest {
        val steps = planner.plan("Open Settings", ScreenSnapshot(emptyList()))

        assertEquals(1, steps.size)
        val action = steps.single().action
        assertTrue(action is AgentAction.OpenApp)
        assertEquals("Settings", (action as AgentAction.OpenApp).packageName)
    }

    @Test
    fun tapSendRequiresConfirmation() = runTest {
        val steps = planner.plan("Tap Send", ScreenSnapshot(emptyList()))

        val step = steps.single()
        assertTrue(step.action is AgentAction.TapText)
        assertNotNull(step.confirmationReason)
    }

    @Test
    fun redactorRemovesSensitiveValues() {
        val result = Redactor.text("password: secret123 OTP=456789")

        assertTrue(result.contains("[REDACTED]"))
        assertTrue(!result.contains("secret123"))
        assertTrue(!result.contains("456789"))
    }

    @Test
    fun scrollGoalProducesScrollAction() = runTest {
        val steps = planner.plan("Scroll down", ScreenSnapshot(emptyList()))

        assertEquals(1, steps.size)
        assertTrue(steps.single().action is AgentAction.Scroll)
    }

    @Test
    fun typeGoalProducesTypedAction() = runTest {
        val steps = planner.plan("Type hello in search", ScreenSnapshot(emptyList()))

        assertEquals(1, steps.size)
        val action = steps.single().action
        assertTrue(action is AgentAction.TypeText)
        action as AgentAction.TypeText
        assertEquals("hello", action.text)
        assertEquals("search", action.target)
    }

    @Test
    fun sensitiveGoalIsRejected() = runTest {
        val steps = planner.plan("Type secret123 into password", ScreenSnapshot(emptyList()))

        assertTrue(steps.isEmpty())
    }

    @Test
    fun openAndTapGoalProducesTwoStepPlan() = runTest {
        val steps = planner.plan("Open Settings and tap Wi-Fi", ScreenSnapshot(emptyList()))

        assertEquals(2, steps.size)
        assertTrue(steps[0].action is AgentAction.OpenApp)
        assertTrue(steps[1].action is AgentAction.TapText)
    }

    @Test
    fun remotePlanJsonParsesTypedSteps() {
        val json = """
            {"steps":[
                {"action":"open_app","packageName":"Settings"},
                {"action":"tap","text":"Wi-Fi","confirmation":"Tap Wi-Fi"}
            ]}
        """.trimIndent()

        val steps = RemoteAgentPlanner.parseSteps(json)

        assertEquals(2, steps.size)
        assertTrue(steps[0].action is AgentAction.OpenApp)
        assertTrue(steps[1].confirmationReason != null)
    }
}
