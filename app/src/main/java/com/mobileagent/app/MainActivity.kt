package com.mobileagent.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    AgentScreen()
                }
            }
        }
    }
}

@Composable
fun AgentScreen(agentViewModel: AgentViewModel = viewModel()) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by agentViewModel.state.collectAsState()

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                agentViewModel.refreshPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Mobile Agent", style = MaterialTheme.typography.headlineMedium)

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (state.accessibilityEnabled) "Accessibility enabled" else "Accessibility is disabled")
                Text(
                    "Grant the service only if you want the agent to inspect and operate visible controls.",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }) {
                    Text("Open Accessibility settings")
                }
            }
        }

        OutlinedTextField(
            value = state.goal,
            onValueChange = agentViewModel::updateGoal,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("What should I do?") },
            minLines = 3
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = state.goal.isNotBlank() && state.accessibilityEnabled && !state.running,
                onClick = { agentViewModel.startGoal(context) }
            ) {
                Text("Run")
            }
            OutlinedButton(
                enabled = state.running,
                onClick = agentViewModel::stop
            ) {
                Text("Stop")
            }
        }

        state.pendingConfirmation?.let { confirmation ->
            Card(colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer
            )) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Confirmation required", style = MaterialTheme.typography.titleMedium)
                    Text(confirmation)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = agentViewModel::confirm) { Text("Confirm") }
                        OutlinedButton(onClick = agentViewModel::cancelConfirmation) { Text("Cancel") }
                    }
                }
            }
        }

        Text("Execution", style = MaterialTheme.typography.titleMedium)
        if (state.screenSummary.isNotBlank()) {
            Text(state.screenSummary)
        }
        state.messages.forEach {
            Text(it, style = MaterialTheme.typography.bodySmall)
        }
    }
}
