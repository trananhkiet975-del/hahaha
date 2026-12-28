package com.example.pipeline

import android.util.Log
import com.example.model.ActionFrequency
import com.example.model.AutomationRule
import com.example.model.DetectedAction
import com.example.model.Difficulty
import com.example.model.ElementCategory
import com.example.model.GameBlueprint
import com.example.model.GameGenre
import com.example.model.PipelineResult
import com.example.model.RuleAction
import com.example.model.RuleTrigger
import com.example.model.TestMode
import com.example.model.VisualElement
import com.example.model.sanitizeHex
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "VideoPipelineAnalyzer"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class VideoPipelineAnalyzer {

    private val blueprintSchema: Schema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short catchy Vietnamese game title (max 40 chars)"),
            "sourceSummary" to Schema.string(description = "Concise Vietnamese summary of what happens in the video"),
            "genre" to Schema.enumeration(
                values = GameGenre.entries.map { it.name },
                description = "Best matching playable 2D sandbox archetype"
            ),
            "objective" to Schema.string(description = "Vietnamese game objective"),
            "winCondition" to Schema.string(description = "Vietnamese win condition"),
            "loseCondition" to Schema.string(description = "Vietnamese lose condition"),
            "difficulty" to Schema.enumeration(
                values = Difficulty.entries.map { it.name },
                description = "Inferred difficulty"
            ),
            "themePrimaryHex" to Schema.string(description = "Player primary #RRGGBB hex color"),
            "themeAccentHex" to Schema.string(description = "Collectible accent #RRGGBB hex color"),
            "themeHazardHex" to Schema.string(description = "Hazard/enemy #RRGGBB hex color"),
            "playerSpeed" to Schema.double(description = "Normalized speed multiplier between 0.5 and 2.5"),
            "enemySpeed" to Schema.double(description = "Normalized enemy speed multiplier between 0.4 and 2.5"),
            "spawnRate" to Schema.double(description = "Normalized spawn rate multiplier between 0.5 and 3.0"),
            "sensorRadius" to Schema.double(description = "Bot sensor radius between 0.12 and 0.50"),
            "botReactionMs" to Schema.integer(description = "Bot reaction delay in ms between 30 and 450"),
            "gravityEnabled" to Schema.boolean(description = "True for jumping/platformer physics"),
            "hasProjectiles" to Schema.boolean(description = "True if shooting projectiles fits the video"),
            "visualElements" to Schema.array(
                description = "Key visual game elements detected across video keyframes",
                items = Schema.obj(
                    properties = mapOf(
                        "label" to Schema.string(),
                        "category" to Schema.enumeration(ElementCategory.entries.map { it.name }),
                        "colorHex" to Schema.string(),
                        "confidence" to Schema.double(),
                        "frameTimestampMs" to Schema.integer(),
                        "description" to Schema.string(),
                    )
                )
            ),
            "detectedActions" to Schema.array(
                description = "User/player actions observed in the video",
                items = Schema.obj(
                    properties = mapOf(
                        "actionName" to Schema.string(),
                        "triggerHint" to Schema.string(),
                        "frequency" to Schema.enumeration(ActionFrequency.entries.map { it.name }),
                        "firstSeenMs" to Schema.integer(),
                        "notes" to Schema.string(),
                    )
                )
            ),
            "rules" to Schema.array(
                description = "5 to 8 prioritized automation rules driving the bot in the interactive sandbox",
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(),
                        "trigger" to Schema.enumeration(RuleTrigger.entries.map { it.name }),
                        "conditionValue" to Schema.double(description = "Normalized threshold 0.05..0.95"),
                        "action" to Schema.enumeration(RuleAction.entries.map { it.name }),
                        "priority" to Schema.integer(description = "1..100, higher runs first"),
                        "cooldownMs" to Schema.integer(description = "0..2000"),
                        "enabled" to Schema.boolean(),
                        "rationale" to Schema.string(description = "Short Vietnamese reason based on video"),
                    )
                )
            ),
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = blueprintSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = content {
                text(
                    "You are PlayForge AI, an expert tactical coach and rule optimizer for Football Legacy (iOS/Android football player career simulator). " +
                        "Football Legacy follows a player from debut to retirement (~age 40) across 1,600+ clubs, national teams, and continental cups, " +
                        "featuring match moments (free kicks, penalties, volleys, dribbles) with slingshot power/angle/curve aiming, plus off-pitch life " +
                        "(relationships with coach, teammates, media, agent, fans; buying houses/cars/pets; appearance). " +
                        "Analyze the uploaded gameplay video frames and motion telemetry, detect match elements and player actions, and generate " +
                        "an optimized strategy rule profile with 5-8 prioritized rules that maximize scoring, win trophies, preserve energy/health, and grow OVR. " +
                        "Write all human-readable strings in natural Vietnamese."
                )
            }
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(
                    "You are PlayForge AI, an expert tactical coach and rule optimizer for Football Legacy (football player career simulator: " +
                        "free kicks, penalties, volleys, dribbles with power/angle/curve, relationships with coach/teammates/media/agent/fans, career to age 40). " +
                        "Analyze the uploaded gameplay video frames and generate 5-8 prioritized optimization rules in natural Vietnamese."
                )
            }
        )
    }

    suspend fun analyzeVideoBundle(
        bundle: ExtractedVideoBundle,
        userPrompt: String,
        onStreamProgress: (String) -> Unit,
    ): PipelineResult {
        val motionSummary = bundle.frames.joinToString(", ") {
            "f${it.index + 1}@${it.timestampMs}ms=${(it.motionScore * 100).toInt()}%"
        }
        val promptContent = content {
            text(
                buildString {
                    appendLine("Video metadata: name=${bundle.metadata.displayName}, duration=${bundle.metadata.durationMs}ms, resolution=${bundle.metadata.width}x${bundle.metadata.height}, avgMotion=${(bundle.averageMotion * 100).toInt()}%")
                    appendLine("Frame motion deltas: $motionSummary")
                    if (userPrompt.isNotBlank()) {
                        appendLine("User instructions: $userPrompt")
                    }
                    appendLine("Inspect each keyframe in order and generate a complete playable automated game blueprint with 5-8 sharp automation rules, visual elements, and detected user actions.")
                }
            )
            bundle.frames.forEach { frame ->
                text("Keyframe #${frame.index + 1} (${frame.timestampMs}ms, motion=${(frame.motionScore * 100).toInt()}%):")
                image(frame.bitmap)
            }
        }

        val (jsonString, usedModel) = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onStreamProgress(buffer.toString())
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Mô hình AI trả về dữ liệu trống. Vui lòng thử lại.")
        }

        val blueprint = parseBlueprintJson(jsonString, bundle)
        return PipelineResult(
            blueprint = blueprint,
            streamingPreview = jsonString,
            modelUsed = usedModel,
        )
    }

    private suspend fun runWithFallback(
        block: suspend (GenerativeModel) -> String,
    ): Pair<String, String> {
        try {
            val out = withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
            return out to PRIMARY_MODEL
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        val out = withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
        return out to FALLBACK_MODEL
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private fun parseBlueprintJson(jsonString: String, bundle: ExtractedVideoBundle): GameBlueprint {
        val json = JSONObject(jsonString)

        val rulesArr = json.optJSONArray("rules")
        val rules = buildList {
            if (rulesArr != null) {
                for (i in 0 until minOf(rulesArr.length(), 16)) {
                    val obj = rulesArr.optJSONObject(i) ?: continue
                    add(
                        AutomationRule(
                            id = "rule_${i + 1}_${System.nanoTime() % 10_000}",
                            name = obj.optString("name", "Quy tắc #${i + 1}").take(60),
                            trigger = RuleTrigger.fromRaw(obj.optString("trigger")).name,
                            conditionValue = obj.optDouble("conditionValue", 0.25).coerceIn(0.05, 0.95),
                            action = RuleAction.fromRaw(obj.optString("action")).name,
                            priority = obj.optLong("priority", (100 - i * 10).toLong()).coerceIn(1L, 100L),
                            cooldownMs = obj.optLong("cooldownMs", 200L).coerceIn(0L, 5000L),
                            enabled = obj.optBoolean("enabled", true),
                            rationale = obj.optString("rationale", "").take(200),
                        )
                    )
                }
            }
        }

        val elementsArr = json.optJSONArray("visualElements")
        val visualElements = buildList {
            if (elementsArr != null) {
                for (i in 0 until minOf(elementsArr.length(), 16)) {
                    val obj = elementsArr.optJSONObject(i) ?: continue
                    add(
                        VisualElement(
                            label = obj.optString("label", "Phần tử ${i + 1}").take(60),
                            category = ElementCategory.fromRaw(obj.optString("category")).name,
                            colorHex = sanitizeHex(obj.optString("colorHex"), "#00E5FF"),
                            confidence = obj.optDouble("confidence", 0.85).coerceIn(0.0, 1.0),
                            frameTimestampMs = obj.optLong("frameTimestampMs", 0L).coerceAtLeast(0L),
                            description = obj.optString("description", "").take(180),
                        )
                    )
                }
            }
        }

        val actionsArr = json.optJSONArray("detectedActions")
        val detectedActions = buildList {
            if (actionsArr != null) {
                for (i in 0 until minOf(actionsArr.length(), 16)) {
                    val obj = actionsArr.optJSONObject(i) ?: continue
                    add(
                        DetectedAction(
                            actionName = obj.optString("actionName", "DODGE").take(40),
                            triggerHint = obj.optString("triggerHint", "").take(120),
                            frequency = ActionFrequency.fromRaw(obj.optString("frequency")).name,
                            firstSeenMs = obj.optLong("firstSeenMs", 0L).coerceAtLeast(0L),
                            notes = obj.optString("notes", "").take(180),
                        )
                    )
                }
            }
        }

        return GameBlueprint(
            title = json.optString("title", "Trò chơi AI từ Video").take(80),
            sourceSummary = json.optString("sourceSummary", "Phân tích từ ${bundle.frames.size} khung hình video.").take(400),
            videoDurationMs = bundle.metadata.durationMs,
            genre = GameGenre.fromRaw(json.optString("genre")).name,
            objective = json.optString("objective", "Sống sót và đạt điểm cao nhất.").take(240),
            winCondition = json.optString("winCondition", "Đạt 500 điểm").take(200),
            loseCondition = json.optString("loseCondition", "Hết máu (HP = 0)").take(200),
            difficulty = Difficulty.fromRaw(json.optString("difficulty")).name,
            themePrimaryHex = sanitizeHex(json.optString("themePrimaryHex"), "#00E5FF"),
            themeAccentHex = sanitizeHex(json.optString("themeAccentHex"), "#FFB300"),
            themeHazardHex = sanitizeHex(json.optString("themeHazardHex"), "#FF5252"),
            playerSpeed = json.optDouble("playerSpeed", 1.1).coerceIn(0.2, 2.8),
            enemySpeed = json.optDouble("enemySpeed", 1.0).coerceIn(0.2, 2.8),
            spawnRate = json.optDouble("spawnRate", 1.1).coerceIn(0.3, 3.5),
            sensorRadius = json.optDouble("sensorRadius", 0.28).coerceIn(0.10, 0.55),
            botReactionMs = json.optLong("botReactionMs", 90L).coerceIn(0L, 600L),
            gravityEnabled = json.optBoolean("gravityEnabled", false),
            hasProjectiles = json.optBoolean("hasProjectiles", true),
            rules = rules,
            visualElements = visualElements,
            detectedActions = detectedActions,
            bestScore = 0L,
            lastTestMode = TestMode.AUTO_BOT.name,
        )
    }
}
