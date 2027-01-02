package com.example.autoplay

/**
 * Tự phục hồi khi bot gặp màn hình lạ trong lúc tự chơi.
 * Thứ tự ưu tiên: lệnh đã học (nếu có) → chuyển cảnh mặc định → chờ quét lại → thử lại → dừng an toàn.
 * Ghi nhớ tối đa [maxLearnedEntries] màn hình đã chuyển cảnh thành công, hết hạn sau [ttlMs].
 * Viết bằng Kotlin thuần (không phụ thuộc Android) để kiểm thử được.
 */
class SelfHealingRecovery(
    private val maxAttemptsPerScreen: Int = 3,
    private val baseWaitMs: Long = 480L,
    private val maxWaitMs: Long = 1600L,
    private val maxLearnedEntries: Int = 20,
    private val ttlMs: Long = 14L * 24 * 60 * 60 * 1000L,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    enum class Step { LEARNED_COMMAND, TRANSITION_FALLBACK, WAIT_AND_RESCAN, STOP }

    data class Decision(val step: Step, val waitMs: Long, val attempt: Int)

    data class LearnedCommand(
        val screenKey: String,
        val label: String,
        val firstRefX: Float,
        val firstRefY: Float,
        val secondRefX: Float,
        val secondRefY: Float,
        val successCount: Int,
        val updatedAtMs: Long,
    )

    private data class Entry(
        val label: String,
        val firstRefX: Float,
        val firstRefY: Float,
        val secondRefX: Float,
        val secondRefY: Float,
        val successCount: Int,
        val updatedAtMs: Long,
    )

    private val learned = LinkedHashMap<String, Entry>()
    private var currentScreen: String? = null
    private var attempts = 0

    /** Đã rời màn hình lạ: xoá bộ đếm để màn hình sau bắt đầu lại từ lần thử 1. */
    fun onRecognized() {
        currentScreen = null
        attempts = 0
    }

    fun reset() {
        onRecognized()
    }

    fun attemptsForCurrentScreen(): Int = attempts

    fun maxAttempts(): Int = maxAttemptsPerScreen

    /** Quyết định bước kế tiếp cho màn hình lạ [screenKey]. */
    fun nextDecision(screenKey: String): Decision {
        if (screenKey != currentScreen) {
            currentScreen = screenKey
            attempts = 0
        }
        attempts++
        if (attempts > maxAttemptsPerScreen) return Decision(Step.STOP, 0L, attempts)
        val known = recall(screenKey)
        return when (attempts) {
            1 -> if (known != null) {
                Decision(Step.LEARNED_COMMAND, 0L, attempts)
            } else {
                Decision(Step.TRANSITION_FALLBACK, 0L, attempts)
            }
            2 -> {
                val wait = (baseWaitMs shl (attempts - 1)).coerceAtMost(maxWaitMs)
                Decision(Step.WAIT_AND_RESCAN, wait, attempts)
            }
            else -> Decision(Step.TRANSITION_FALLBACK, 0L, attempts)
        }
    }

    /** Ghi nhớ chuỗi chạm đã chuyển cảnh thành công cho [screenKey]. Trả về true nếu có thay đổi. */
    fun learn(
        screenKey: String,
        label: String,
        firstRefX: Float,
        firstRefY: Float,
        secondRefX: Float,
        secondRefY: Float,
    ): Boolean {
        if (screenKey.isBlank()) return false
        val now = clock()
        val prev = learned.remove(screenKey)
        learned[screenKey] = Entry(
            label = label.take(40),
            firstRefX = firstRefX,
            firstRefY = firstRefY,
            secondRefX = secondRefX,
            secondRefY = secondRefY,
            successCount = (prev?.successCount ?: 0) + 1,
            updatedAtMs = now,
        )
        trimExpired(now)
        while (learned.size > maxLearnedEntries) {
            val oldest = learned.entries.minByOrNull { it.value.updatedAtMs }?.key ?: break
            learned.remove(oldest)
        }
        return true
    }

    fun recall(screenKey: String): LearnedCommand? {
        val entry = learned[screenKey] ?: return null
        if (clock() - entry.updatedAtMs > ttlMs) {
            learned.remove(screenKey)
            return null
        }
        return LearnedCommand(
            screenKey = screenKey,
            label = entry.label,
            firstRefX = entry.firstRefX,
            firstRefY = entry.firstRefY,
            secondRefX = entry.secondRefX,
            secondRefY = entry.secondRefY,
            successCount = entry.successCount,
            updatedAtMs = entry.updatedAtMs,
        )
    }

    fun learnedCount(): Int = learned.size

    fun learnedKeys(): List<String> = learned.keys.toList()

    /** Lưu vào SharedPreferences dạng chuỗi thuần. */
    fun encode(): String = learned.entries.joinToString("\n") { (key, e) ->
        listOf(
            key, clean(e.label),
            e.firstRefX.toString(), e.firstRefY.toString(),
            e.secondRefX.toString(), e.secondRefY.toString(),
            e.successCount.toString(), e.updatedAtMs.toString(),
        ).joinToString("|")
    }

    fun load(raw: String?) {
        learned.clear()
        if (raw.isNullOrBlank()) return
        val now = clock()
        raw.lineSequence().forEach { line ->
            val p = line.split("|")
            if (p.size != 8) return@forEach
            val key = p[0]
            val x1 = p[2].toFloatOrNull() ?: return@forEach
            val y1 = p[3].toFloatOrNull() ?: return@forEach
            val x2 = p[4].toFloatOrNull() ?: return@forEach
            val y2 = p[5].toFloatOrNull() ?: return@forEach
            val count = p[6].toIntOrNull() ?: 1
            val at = p[7].toLongOrNull() ?: return@forEach
            if (key.isBlank() || now - at > ttlMs) return@forEach
            learned[key] = Entry(p[1], x1, y1, x2, y2, count, at)
        }
        while (learned.size > maxLearnedEntries) {
            val oldest = learned.entries.minByOrNull { it.value.updatedAtMs }?.key ?: break
            learned.remove(oldest)
        }
    }

    private fun trimExpired(now: Long) {
        val expired = learned.entries.filter { now - it.value.updatedAtMs > ttlMs }.map { it.key }
        expired.forEach { learned.remove(it) }
    }

    private fun clean(value: String): String = value.replace('|', ' ').replace('\n', ' ').replace('\r', ' ')

    companion object {
        /**
         * Chữ ký màn hình từ các dòng chữ đang hiển thị: chữ thường, bỏ chữ số biến động (phút, tỷ số...),
         * chỉ lấy vài dòng đầu để ổn định giữa các lần gặp lại.
         */
        fun screenKey(texts: List<String>): String {
            val joined = texts.asSequence()
                .map { it.lowercase().replace(Regex("\\s+"), " ").trim() }
                .filter { it.isNotEmpty() }
                .map { it.replace(Regex("\\d+"), "#") }
                .distinct()
                .take(4)
                .joinToString("~")
            return if (joined.isEmpty()) "blank" else joined.take(96)
        }
    }
}
