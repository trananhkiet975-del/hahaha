package com.example.autoplay

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val ADVISOR_TAG = "GeminiTacticalAdvisor"
private const val ADVISOR_PRIMARY = "gemini-4-hydrogen"
private const val ADVISOR_FALLBACK = "gemini-3.5-flash-lite"
private const val ADVISOR_PRIMARY_TIMEOUT_MS = 8_000L
private const val ADVISOR_FALLBACK_TIMEOUT_MS = 9_000L

/**
 * Lightweight text-only Gemini strategic advisor used by the autonomous Football Legacy bot
 * to reason through complex off-pitch career, interview, relationship, and lifestyle choices.
 * Never uploads screenshots; receives only visible text options and compact stat summary.
 */
object GeminiTacticalAdvisor {

    private val decisionSchema = Schema.obj(
        properties = mapOf(
            "chosenIndex" to Schema.integer(description = "0-based index of the single best option"),
            "category" to Schema.enumeration(
                values = OptionCategory.entries.filter { it != OptionCategory.BLOCKED_UNSAFE }.map { it.name },
                description = "Category matching the selected choice",
            ),
            "confidenceScore" to Schema.integer(description = "Utility score 1..150 indicating benefit to player legacy"),
            "reasonVi" to Schema.string(description = "One concise Vietnamese sentence explaining why this benefits the player"),
        ),
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = decisionSchema
        maxOutputTokens = 512
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = ADVISOR_PRIMARY,
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = content {
                text(
                    "You are the autonomous career brain controlling a Football Legacy player (debut to age 40, 1,600+ clubs, " +
                        "match actions + relationships with coach/teammates/media/agent/fans + houses/cars/pets). " +
                        "Pick the single option index maximizing long-term career legacy: protect health/energy first, " +
                        "grow OVR with smart training when rested, keep coach/team/fans/media/agent balanced, avoid reckless luxury spending or conflicts. " +
                        "Never pick real-money purchases, delete, or retire options. Respond concisely in JSON with natural Vietnamese reasonVi."
                )
            },
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = ADVISOR_FALLBACK,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(
                    "Pick the best Football Legacy career choice index maximizing health, energy, OVR growth, and balanced relationships. " +
                        "Return JSON with a short Vietnamese reasonVi."
                )
            },
        )
    }

    suspend fun chooseBestOption(
        options: List<String>,
        profile: LifeProfile,
        allowLuxurySpend: Boolean,
        contextHint: String = "Màn hình sự nghiệp / đời sống Football Legacy",
    ): BotDecision? {
        if (options.size < 2) return null

        val promptText = buildString {
            appendLine("Ngữ cảnh: $contextHint")
            appendLine("Chỉ số cầu thủ: ${profile.compactSummary()}")
            appendLine("Cho phép mua sắm xa xỉ trong game: $allowLuxurySpend")
            appendLine("Danh sách lựa chọn:")
            options.forEachIndexed { idx, label ->
                appendLine("$idx: ${label.take(80)}")
            }
            appendLine("Chọn đúng 1 chỉ số chosenIndex tối ưu nhất cho sự nghiệp đến tuổi 40.")
        }

        val jsonStr = runModel(primaryModel, promptText, ADVISOR_PRIMARY_TIMEOUT_MS)
            ?: runModel(fallbackModel, promptText, ADVISOR_FALLBACK_TIMEOUT_MS)
            ?: return null

        return parseDecision(jsonStr, options)
    }

    private suspend fun runModel(
        model: GenerativeModel,
        promptText: String,
        timeoutMs: Long,
    ): String? {
        return try {
            withTimeout(timeoutMs) {
                model.generateContent(promptText).text
            }
        } catch (e: TimeoutCancellationException) {
            Log.w(ADVISOR_TAG, "Advisor timeout after ${timeoutMs}ms")
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(ADVISOR_TAG, "Advisor error: ${e.localizedMessage}")
            null
        }
    }

    private fun parseDecision(jsonStr: String, options: List<String>): BotDecision? {
        return runCatching {
            val obj = JSONObject(jsonStr)
            val idx = obj.optInt("chosenIndex", 0).coerceIn(0, options.lastIndex)
            val catRaw = obj.optString("category", OptionCategory.CONTINUE_NEUTRAL.name)
            val cat = OptionCategory.entries.firstOrNull { it.name == catRaw && it != OptionCategory.BLOCKED_UNSAFE }
                ?: OptionCategory.CONTINUE_NEUTRAL
            val score = obj.optInt("confidenceScore", 85).coerceIn(1, 150)
            val reason = obj.optString("reasonVi", "Tối ưu lợi ích dài hạn cho sự nghiệp.").take(160)
            val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            BotDecision(
                timestamp = ts,
                chosenIndex = idx,
                chosenLabel = options[idx],
                category = cat,
                utilityScore = score,
                reasonVi = reason,
                source = DecisionSource.GEMINI_AI,
            )
        }.getOrNull()
    }
}
