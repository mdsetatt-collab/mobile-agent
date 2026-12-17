package com.mobileagent.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class RemoteAgentPlanner(
    private val endpoint: String,
    private val bearerToken: String,
    private val client: OkHttpClient = OkHttpClient()
) : AgentPlanner {
    override suspend fun plan(goal: String, snapshot: ScreenSnapshot): List<PlannedStep> {
        if (endpoint.isBlank() || bearerToken.isBlank()) return emptyList()

        val visibleLabels = snapshot.nodes
            .map { Redactor.text(it.label) }
            .filter { it.isNotBlank() }
            .distinct()
            .take(40)

        val payload = JSONObject()
            .put("goal", Redactor.text(goal))
            .put("visibleControls", JSONArray(visibleLabels))
            .toString()

        val request = Request.Builder()
            .url(endpoint)
            .post(payload.toRequestBody("application/json".toMediaType()))
            .header("Authorization", "Bearer $bearerToken")
            .build()

        return withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) emptyList()
                else parseSteps(response.body?.string().orEmpty())
            }
        }
    }

    companion object {
        fun parseSteps(json: String): List<PlannedStep> {
            if (json.isBlank()) return emptyList()
            val root = JSONObject(json)
            val stepsJson = root.optJSONArray("steps") ?: return emptyList()
            val steps = mutableListOf<PlannedStep>()

            for (index in 0 until stepsJson.length()) {
                val step = stepsJson.optJSONObject(index) ?: continue
                val action = step.optString("action")
                val confirmation = step.optString("confirmation").ifBlank { null }
                val parsed = when (action) {
                    "inspect" -> AgentAction.InspectScreen
                    "open_app" -> AgentAction.OpenApp(step.optString("packageName"))
                    "tap" -> AgentAction.TapText(step.optString("text"))
                    "type" -> AgentAction.TypeText(
                        step.optString("text"),
                        step.optString("target")
                    )
                    "scroll" -> AgentAction.Scroll
                    "stop" -> AgentAction.Stop
                    else -> null
                }

                if (parsed is AgentAction.OpenApp && parsed.packageName.isBlank()) continue
                if (parsed is AgentAction.TapText && parsed.text.isBlank()) continue
                if (parsed is AgentAction.TypeText &&
                    (parsed.text.isBlank() || parsed.target.isBlank())
                ) continue
                parsed?.let { steps += PlannedStep(it, confirmation) }
            }
            return steps
        }
    }
}
