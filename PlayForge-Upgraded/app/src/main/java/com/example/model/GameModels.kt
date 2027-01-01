package com.example.model

import android.graphics.Bitmap
import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class GameGenre(val labelVi: String, val shortTag: String) {
    ARENA_SHOOTER("Đấu trường bắn súng", "SHOOTER"),
    LANE_RUNNER("Chạy né chướng ngại", "RUNNER"),
    PLATFORM_DODGER("Nhảy né bẫy", "DODGER"),
    COLLECTION_RUSH("Thu thập tốc độ", "COLLECT");

    companion object {
        fun fromRaw(raw: String?): GameGenre =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ARENA_SHOOTER
    }
}

enum class Difficulty(val labelVi: String) {
    EASY("Dễ"),
    MEDIUM("Trung bình"),
    HARD("Khó"),
    EXPERT("Chuyên gia");

    companion object {
        fun fromRaw(raw: String?): Difficulty =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

enum class TestMode(val labelVi: String) {
    AUTO_BOT("Bot tự động"),
    MANUAL("Chơi tay"),
    STEP("Từng bước");

    companion object {
        fun fromRaw(raw: String?): TestMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO_BOT
    }
}

enum class RuleTrigger(val labelVi: String) {
    ENEMY_NEAR("Địch lại gần"),
    ITEM_VISIBLE("Thấy vật phẩm"),
    HP_LOW("Máu thấp"),
    SCORE_MILESTONE("Đạt mốc điểm"),
    LANE_BLOCKED("Làn bị chặn"),
    PROJECTILE_INCOMING("Đạn đang tới"),
    TIMER_INTERVAL("Định kỳ");

    companion object {
        fun fromRaw(raw: String?): RuleTrigger =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ENEMY_NEAR
    }
}

enum class RuleAction(val labelVi: String) {
    DODGE("Né tránh"),
    MOVE_TO_TARGET("Tiến tới mục tiêu"),
    SHOOT("Bắn"),
    JUMP("Nhảy"),
    DASH("Lướt nhanh"),
    SHIELD("Bật khiên"),
    COLLECT("Thu thập"),
    WAIT("Giữ vị trí");

    companion object {
        fun fromRaw(raw: String?): RuleAction =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DODGE
    }
}

enum class ElementCategory(val labelVi: String) {
    PLAYER("Nhân vật"),
    ENEMY("Kẻ địch"),
    COLLECTIBLE("Vật phẩm"),
    OBSTACLE("Chướng ngại"),
    PROJECTILE("Đạn"),
    POWERUP("Tăng lực");

    companion object {
        fun fromRaw(raw: String?): ElementCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OBSTACLE
    }
}

enum class ActionFrequency(val labelVi: String) {
    LOW("Ít"),
    MEDIUM("Vừa"),
    HIGH("Cao");

    companion object {
        fun fromRaw(raw: String?): ActionFrequency =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

@Keep
@IgnoreExtraProperties
data class AutomationRule(
    val id: String = "",
    val name: String = "",
    val trigger: String = RuleTrigger.ENEMY_NEAR.name,
    val conditionValue: Double = 0.25,
    val action: String = RuleAction.DODGE.name,
    val priority: Long = 50L,
    val cooldownMs: Long = 200L,
    val enabled: Boolean = true,
    val rationale: String = "",
) {
    fun triggerEnum(): RuleTrigger = RuleTrigger.fromRaw(trigger)
    fun actionEnum(): RuleAction = RuleAction.fromRaw(action)

    fun toMap(): Map<String, Any> = mapOf(
        "id" to id.ifBlank { "rule_${System.nanoTime()}" },
        "name" to name.take(60),
        "trigger" to triggerEnum().name,
        "conditionValue" to (if (conditionValue.isFinite()) conditionValue else 0.25).coerceIn(0.0, 1.0),
        "action" to actionEnum().name,
        "priority" to priority.coerceIn(1L, 100L),
        "cooldownMs" to cooldownMs.coerceIn(0L, 5000L),
        "enabled" to enabled,
        "rationale" to rationale.take(200),
    )
}

@Keep
@IgnoreExtraProperties
data class VisualElement(
    val label: String = "",
    val category: String = ElementCategory.OBSTACLE.name,
    val colorHex: String = "#00E5FF",
    val confidence: Double = 0.85,
    val frameTimestampMs: Long = 0L,
    val description: String = "",
) {
    fun categoryEnum(): ElementCategory = ElementCategory.fromRaw(category)

    fun toMap(): Map<String, Any> = mapOf(
        "label" to label.take(60),
        "category" to categoryEnum().name,
        "colorHex" to sanitizeHex(colorHex, "#00E5FF"),
        "confidence" to (if (confidence.isFinite()) confidence else 0.85).coerceIn(0.0, 1.0),
        "frameTimestampMs" to frameTimestampMs.coerceAtLeast(0L),
        "description" to description.take(180),
    )
}

@Keep
@IgnoreExtraProperties
data class DetectedAction(
    val actionName: String = "DODGE",
    val triggerHint: String = "",
    val frequency: String = ActionFrequency.MEDIUM.name,
    val firstSeenMs: Long = 0L,
    val notes: String = "",
) {
    fun frequencyEnum(): ActionFrequency = ActionFrequency.fromRaw(frequency)

    fun toMap(): Map<String, Any> = mapOf(
        "actionName" to actionName.take(40),
        "triggerHint" to triggerHint.take(120),
        "frequency" to frequencyEnum().name,
        "firstSeenMs" to firstSeenMs.coerceAtLeast(0L),
        "notes" to notes.take(180),
    )
}

@Keep
@IgnoreExtraProperties
data class GameBlueprint(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val sourceSummary: String = "",
    val videoDurationMs: Long = 0L,
    val genre: String = GameGenre.ARENA_SHOOTER.name,
    val objective: String = "",
    val winCondition: String = "",
    val loseCondition: String = "",
    val difficulty: String = Difficulty.MEDIUM.name,
    val themePrimaryHex: String = "#00E5FF",
    val themeAccentHex: String = "#FFB300",
    val themeHazardHex: String = "#FF5252",
    val playerSpeed: Double = 1.0,
    val enemySpeed: Double = 1.0,
    val spawnRate: Double = 1.0,
    val sensorRadius: Double = 0.28,
    val botReactionMs: Long = 90L,
    val gravityEnabled: Boolean = false,
    val hasProjectiles: Boolean = true,
    val rules: List<AutomationRule> = emptyList(),
    val visualElements: List<VisualElement> = emptyList(),
    val detectedActions: List<DetectedAction> = emptyList(),
    val bestScore: Long = 0L,
    val lastTestMode: String = TestMode.AUTO_BOT.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun genreEnum(): GameGenre = GameGenre.fromRaw(genre)
    fun difficultyEnum(): Difficulty = Difficulty.fromRaw(difficulty)
    fun lastTestModeEnum(): TestMode = TestMode.fromRaw(lastTestMode)
}

fun sanitizeHex(raw: String?, fallback: String): String {
    val trimmed = raw?.trim().orEmpty()
    val candidate = if (trimmed.startsWith("#")) trimmed else "#$trimmed"
    return if (Regex("^#[0-9a-fA-F]{6}$").matches(candidate) ||
        Regex("^#[0-9a-fA-F]{3}$").matches(candidate)
    ) candidate.uppercase() else fallback
}

fun parseHexColor(raw: String?, fallback: Color): Color {
    return try {
        val hex = sanitizeHex(raw, "")
        if (hex.isBlank()) return fallback
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class PipelineStage(val stepIndex: Int, val labelVi: String) {
    IDLE(0, "Sẵn sàng"),
    EXTRACTING_FRAMES(1, "Đọc video & trích xuất khung hình"),
    ANALYZING_AI(2, "Phân tích hình ảnh & hành động bằng AI"),
    BUILDING_RULES(3, "Tổng hợp cơ chế & bộ quy tắc"),
    READY(4, "Hoàn tất! Sẵn sàng chơi thử"),
    ERROR(-1, "Xảy ra lỗi"),
}

data class VideoMetadata(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val displayName: String,
)

data class ExtractedFrame(
    val index: Int,
    val timestampMs: Long,
    val bitmap: Bitmap,
    val motionScore: Float, // 0..1 normalized delta vs previous frame
)

data class PipelineResult(
    val blueprint: GameBlueprint,
    val streamingPreview: String,
    val modelUsed: String,
)

data class DebugLogEntry(
    val id: Long,
    val tick: Long,
    val tag: String,
    val message: String,
    val severity: LogSeverity,
)

enum class LogSeverity { RULE, ACTION, HIT, SCORE, WARN }
