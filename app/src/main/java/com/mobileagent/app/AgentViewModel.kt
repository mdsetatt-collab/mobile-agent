package com.mobileagent.app

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AgentUiState(
    val goal: String = "",
    val running: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val screenSummary: String = "",
    val pendingConfirmation: String? = null,
    val messages: List<String> = emptyList()
)

class AgentViewModel(
    private val planner: AgentPlanner = FallbackPlanner(
        RemoteAgentPlanner(
            endpoint = BuildConfig.MOBILE_AGENT_API_URL,
            bearerToken = BuildConfig.MOBILE_AGENT_API_TOKEN
        ),
        HeuristicPlanner()
    )
) : ViewModel() {
    private val _state = MutableStateFlow(AgentUiState())
    val state: StateFlow<AgentUiState> = _state.asStateFlow()
    private var activeJob: Job? = null
    private var confirmedStep: PlannedStep? = null
    private var plannedSteps: List<PlannedStep> = emptyList()
    private var nextStepIndex: Int = 0

    fun updateGoal(goal: String) {
        _state.update { it.copy(goal = goal) }
    }

    fun refreshPermission(context: Context) {
        val enabled = isAccessibilityEnabled(context)
        _state.update { it.copy(accessibilityEnabled = enabled) }
    }

    fun startGoal(context: Context) {
        refreshPermission(context)
        if (!_state.value.accessibilityEnabled) {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK
                )
            )
            return
        }

        val goal = Redactor.text(_state.value.goal)
        activeJob?.cancel()
        _state.update {
            it.copy(
                running = true,
                pendingConfirmation = null,
                messages = listOf("Started: $goal")
            )
        }

        activeJob = viewModelScope.launch {
            executeGoal(context, goal)
        }
    }

    private suspend fun executeGoal(context: Context, goal: String) {
        val service = MobileAccessibilityService.instance
        if (service == null) {
            finish("Accessibility service is not connected.")
            return
        }

        val snapshot = service.inspectScreen()
        _state.update {
            it.copy(
                screenSummary = summarize(snapshot),
                messages = it.messages + "Observed ${snapshot.nodes.size} visible controls."
            )
        }

        val steps = planner.plan(goal, snapshot)
        if (steps.isEmpty()) {
            finish("I could not determine a safe action.")
            return
        }

        plannedSteps = steps
        nextStepIndex = 0
        resumeSteps(context)
    }

    fun confirm() {
        val step = confirmedStep ?: return
        val context = MobileAccessibilityService.instance?.applicationContext
        if (context == null) {
            finish("Accessibility service is not connected.")
            return
        }
        confirmedStep = null
        _state.update { it.copy(pendingConfirmation = null) }
        activeJob = viewModelScope.launch {
            executeStep(context, step)
            nextStepIndex++
            delay(350)
            resumeSteps(context)
        }
    }

    fun cancelConfirmation() {
        confirmedStep = null
        plannedSteps = emptyList()
        nextStepIndex = 0
        finish("Action canceled.")
    }

    fun stop() {
        activeJob?.cancel()
        confirmedStep = null
        plannedSteps = emptyList()
        nextStepIndex = 0
        finish("Stopped.")
    }

    private suspend fun resumeSteps(context: Context) {
        if (!_state.value.running) return

        while (nextStepIndex < plannedSteps.size) {
            val step = plannedSteps[nextStepIndex]
            if (step.confirmationReason != null) {
                confirmedStep = step
                _state.update {
                    it.copy(pendingConfirmation = step.confirmationReason)
                }
                return
            }

            executeStep(context, step)
            nextStepIndex++
            delay(350)
        }

        plannedSteps = emptyList()
        nextStepIndex = 0
        finish("Task completed.")
    }

    private suspend fun executeStep(context: Context, step: PlannedStep) {
        val service = MobileAccessibilityService.instance ?: return
        val result = when (val action = step.action) {
            AgentAction.InspectScreen -> {
                val snapshot = service.inspectScreen()
                _state.update {
                    it.copy(
                        screenSummary = summarize(snapshot),
                        messages = it.messages + "Screen refreshed."
                    )
                }
                true
            }
            is AgentAction.OpenApp -> {
                val packageName = resolvePackageName(context, action.packageName)
                if (packageName != null) {
                    context.packageManager.getLaunchIntentForPackage(packageName)?.let {
                        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(it)
                        true
                    } ?: false
                } else {
                    false
                }
            }
            is AgentAction.TapText -> service.findAndTap(action.text)
            is AgentAction.TypeText -> service.findAndType(action.text, action.target)
            AgentAction.Scroll -> service.scrollForward()
            AgentAction.Stop -> {
                stop()
                true
            }
        }

        _state.update {
            it.copy(messages = it.messages + if (result) "Action completed." else "Action could not be completed.")
        }
        if (result) {
            val snapshot = service.inspectScreen()
            _state.update { it.copy(screenSummary = summarize(snapshot)) }
        }
    }

    private fun finish(message: String) {
        _state.update {
            it.copy(
                running = false,
                pendingConfirmation = null,
                messages = it.messages + message
            )
        }
    }

    private fun resolvePackageName(context: Context, name: String): String? {
        val normalized = name.trim()
        val manager = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = manager.queryIntentActivities(mainIntent, 0)
        val exact = resolved.firstOrNull {
            val label = it.loadLabel(manager).toString()
            label.equals(normalized, ignoreCase = true)
        }
        if (exact != null) return exact.activityInfo.packageName

        val partial = resolved.firstOrNull {
            val label = it.loadLabel(manager).toString()
            label.contains(normalized, ignoreCase = true)
        }
        if (partial != null) return partial.activityInfo.packageName

        val commonAliases = mapOf(
            "settings" to "com.android.settings",
            "phone" to "com.android.dialer",
            "messages" to "com.google.android.apps.messaging",
            "camera" to "com.android.camera",
            "chrome" to "com.android.chrome"
        )
        return commonAliases.entries.firstOrNull {
            normalized.contains(it.key, ignoreCase = true)
        }?.value
    }

    private fun summarize(snapshot: ScreenSnapshot): String {
        val labels = snapshot.nodes
            .map { it.label }
            .filter { it.isNotBlank() }
            .distinct()
            .take(20)
            .joinToString(", ")
        return if (labels.isBlank()) "No readable controls found." else "Visible: $labels"
    }

    private fun isAccessibilityEnabled(context: Context): Boolean {
        val componentName = "${context.packageName}/${MobileAccessibilityService::class.java.name}"
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        return enabledServices.split(':').any { it.equals(componentName, ignoreCase = true) }
    }
}
