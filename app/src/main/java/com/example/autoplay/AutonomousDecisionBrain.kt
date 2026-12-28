package com.example.autoplay

import com.example.football.FootballPosition
import com.example.football.MatchSituationType
import kotlin.math.abs
import kotlin.random.Random

enum class DecisionSource(val labelVi: String) {
    LOCAL_BRAIN("Bộ não cục bộ"),
    GEMINI_AI("Gemini AI"),
}

enum class OptionCategory(val labelVi: String) {
    REST_HEALTH("Nghỉ / Hồi phục"),
    TRAINING("Tập luyện"),
    RELATIONSHIP_INTERVIEW("Quan hệ / Họp báo"),
    TRANSFER_CONTRACT("Hợp đồng / Chuyển nhượng"),
    LIFESTYLE_VALUE("Đời sống (Nhà/Thú cưng)"),
    LIFESTYLE_LUXURY("Xa xỉ (Siêu xe/Tiệc)"),
    RISKY_NEGATIVE("Rủi ro / Tiêu cực"),
    CONTINUE_NEUTRAL("Tiếp tục"),
    BLOCKED_UNSAFE("Đã chặn an toàn"),
}

data class LifeProfile(
    val position: FootballPosition = FootballPosition.ST,
    val energy: Int = 72,           // 0..100
    val health: Int = 88,           // 0..100
    val form: Int = 74,             // 0..100
    val morale: Int = 72,           // 0..100
    val age: Int = 21,              // 16..40
    val contractYearsLeft: Int = 1, // 0..5
    val coachTrust: Int = 68,       // 0..100
    val teammateBond: Int = 74,     // 0..100
    val mediaRating: Int = 60,      // 0..100
    val agentBond: Int = 70,        // 0..100
    val fanLove: Int = 76,          // 0..100
) {
    fun weakestRelationship(): Pair<String, Int> {
        return listOf(
            "HLV" to coachTrust,
            "Đồng đội" to teammateBond,
            "Truyền thông" to mediaRating,
            "Người đại diện" to agentBond,
            "Người hâm mộ" to fanLove,
        ).minByOrNull { it.second } ?: ("HLV" to coachTrust)
    }

    fun compactSummary(): String {
        val (weakName, weakVal) = weakestRelationship()
        return "Pos=${position.code}, Age=$age, Energy=$energy%, Health=$health%, Form=$form%, Morale=$morale%, " +
            "ContractLeft=${contractYearsLeft}y, Coach=$coachTrust%, Team=$teammateBond%, Media=$mediaRating%, " +
            "Agent=$agentBond%, Fans=$fanLove% (Lowest=$weakName $weakVal%)"
    }
}

data class BotDecision(
    val timestamp: String = "",
    val chosenIndex: Int,
    val chosenLabel: String,
    val category: OptionCategory,
    val utilityScore: Int,
    val reasonVi: String,
    val source: DecisionSource,
)

data class SmartShotPlan(
    val effectiveSituation: MatchSituationType,
    val aimOffsetRefX: Int,        // negative = left, positive = right (720p ref px)
    val pullDownRefY: Float,       // ~85..148px downward pullback
    val effectivePowerPercent: Int,
    val swipeDurationMs: Long,
    val curveRefPx: Float,         // center giant-ball spin swipe px
    val needsSpinSwipe: Boolean,   // true = swipe center ball horizontally, false = tap center confirm
    val cornerLabelVi: String,
    val reasonVi: String,
)

/**
 * Independent local utility-based reasoning brain for Football Legacy.
 * Evaluates both in-match shooting angles (using HSV open-side detection)
 * and off-pitch career/life decisions (health, energy, relationships, assets, contracts).
 */
object AutonomousDecisionBrain {

    private val ENERGY_REGEX = Regex("""(?:energy|năng lượng|thể lực|stamina)[^0-9]{0,12}(\d{1,3})\s*%?""", RegexOption.IGNORE_CASE)
    private val HEALTH_REGEX = Regex("""(?:health|sức khỏe|fitness|thể trạng)[^0-9]{0,12}(\d{1,3})\s*%?""", RegexOption.IGNORE_CASE)
    private val MORALE_REGEX = Regex("""(?:morale|tinh thần|happiness|hạnh phúc)[^0-9]{0,12}(\d{1,3})\s*%?""", RegexOption.IGNORE_CASE)
    private val FORM_REGEX = Regex("""(?:form|phong độ)[^0-9]{0,12}(\d{1,3})\s*%?""", RegexOption.IGNORE_CASE)

    /**
     * Extracts real player state numbers from visible game text without uploading screenshots.
     */
    fun inferProfileUpdates(visibleTexts: List<String>, current: LifeProfile): LifeProfile {
        val joined = visibleTexts.joinToString(" | ")
        val e = ENERGY_REGEX.find(joined)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..100 }
        val h = HEALTH_REGEX.find(joined)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..100 }
        val m = MORALE_REGEX.find(joined)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..100 }
        val f = FORM_REGEX.find(joined)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..100 }
        return current.copy(
            energy = e ?: current.energy,
            health = h ?: current.health,
            morale = m ?: current.morale,
            form = f ?: current.form,
        )
    }

    /**
     * Resolves AUTO_MIXED or explicit finishing mode into a concrete Football Legacy shot/dribble plan
     * with tailored pullback power, swipe speed, horizontal offset, and center-ball spin/tap behavior.
     */
    fun planSmartShot(
        metrics: VisionMetrics,
        profile: LifeProfile,
        config: AutoPlayConfig,
        lastCornerWasRight: Boolean?,
        isYellowDribbleSignal: Boolean = false,
    ): SmartShotPlan {
        val chosenMode = when (config.situation) {
            MatchSituationType.AUTO_MIXED -> when {
                isYellowDribbleSignal -> MatchSituationType.DRIBBLE
                metrics.openGoalSide != OpenGoalSide.BALANCED && abs(metrics.goalRightGreenRatio - metrics.goalLeftGreenRatio) >= 0.12f ->
                    MatchSituationType.FREE_KICK
                metrics.redCircleRatio >= 0.045f -> MatchSituationType.PENALTY
                metrics.greenPitchRatio >= 0.55f -> MatchSituationType.OPEN_PLAY_SHOT
                else -> MatchSituationType.VOLLEY
            }
            else -> config.situation
        }

        val chooseRight = when (metrics.openGoalSide) {
            OpenGoalSide.RIGHT -> true
            OpenGoalSide.LEFT -> false
            OpenGoalSide.BALANCED -> {
                if (config.alternateCorners && lastCornerWasRight != null) {
                    !lastCornerWasRight
                } else {
                    Random.nextBoolean()
                }
            }
        }

        val magnitude = when (chosenMode) {
            MatchSituationType.OPEN_PLAY_SHOT -> listOf(10, 14, 18).random()
            MatchSituationType.FREE_KICK -> listOf(20, 26, 30).random()
            MatchSituationType.PENALTY -> listOf(26, 30, 34).random()
            MatchSituationType.VOLLEY -> listOf(12, 18, 22).random()
            MatchSituationType.DRIBBLE -> listOf(26, 32, 36).random()
            MatchSituationType.AUTO_MIXED -> 20
        }
        val aimOffsetRefX = if (chooseRight) magnitude else -magnitude

        // Fatigue trim prevents skying the ball when energy/health are low
        val fatigueTrim = when {
            profile.health < 50 || profile.energy < 25 -> -10
            profile.energy < 40 -> -5
            profile.form >= 80 -> 4
            else -> 0
        }

        val modeBasePower = when (chosenMode) {
            MatchSituationType.OPEN_PLAY_SHOT -> maxOf(config.powerPercent, 84)
            MatchSituationType.FREE_KICK -> config.powerPercent.coerceIn(72, 88)
            MatchSituationType.PENALTY -> maxOf(config.powerPercent, 82)
            MatchSituationType.VOLLEY -> config.powerPercent.coerceIn(70, 86)
            MatchSituationType.DRIBBLE -> config.powerPercent.coerceIn(54, 68)
            MatchSituationType.AUTO_MIXED -> config.powerPercent
        }
        val effectivePower = (modeBasePower + fatigueTrim).coerceIn(chosenMode.basePowerMin, chosenMode.basePowerMax)
        val pullDownRefY = if (chosenMode == MatchSituationType.DRIBBLE) {
            95f * (effectivePower / 66f).coerceIn(0.8f, 1.15f)
        } else {
            135f * (effectivePower / 85f).coerceIn(0.75f, 1.18f)
        }

        val baseSpinScale = (abs(config.curvePercent) / 55f).coerceIn(0.45f, 1.8f)
        val spinPx = 40f * baseSpinScale * chosenMode.spinFactor
        val curveRefPx = if (chooseRight) -spinPx else spinPx
        val cornerVi = if (chooseRight) "góc phải" else "góc trái"
        val needsSpin = config.enableSpinSwipe && chosenMode != MatchSituationType.DRIBBLE

        val openDiffPct = (abs(metrics.goalRightGreenRatio - metrics.goalLeftGreenRatio) * 100f).toInt()
        val reason = buildString {
            if (config.situation == MatchSituationType.AUTO_MIXED) {
                append("Tổng hợp chọn ${chosenMode.labelVi}: ")
            } else {
                append("${chosenMode.labelVi}: ")
            }
            when (metrics.openGoalSide) {
                OpenGoalSide.RIGHT -> append("phải thoáng (+$openDiffPct%)")
                OpenGoalSide.LEFT -> append("trái thoáng (+$openDiffPct%)")
                OpenGoalSide.BALANCED -> append("đảo $cornerVi")
            }
            append(" • Lực $effectivePower%")
            if (fatigueTrim < 0) append(" (giảm do Energy ${profile.energy}%)")
        }

        return SmartShotPlan(
            effectiveSituation = chosenMode,
            aimOffsetRefX = aimOffsetRefX,
            pullDownRefY = pullDownRefY,
            effectivePowerPercent = effectivePower,
            swipeDurationMs = chosenMode.swipeDurationMs,
            curveRefPx = curveRefPx,
            needsSpinSwipe = needsSpin,
            cornerLabelVi = cornerVi,
            reasonVi = reason,
        )
    }

    /**
     * Scores all visible off-pitch / interview / lifestyle / transfer options and picks the
     * single choice maximizing long-term player career value.
     */
    fun scoreOffPitchOptions(
        optionLabels: List<String>,
        profile: LifeProfile,
        allowLuxurySpend: Boolean,
        timestamp: String = "",
    ): BotDecision? {
        if (optionLabels.isEmpty()) return null
        var best: BotDecision? = null

        optionLabels.forEachIndexed { idx, raw ->
            val decision = evaluateSingleOption(idx, raw, profile, allowLuxurySpend, timestamp)
            if (decision.category != OptionCategory.BLOCKED_UNSAFE) {
                if (best == null || decision.utilityScore > best!!.utilityScore) {
                    best = decision
                }
            }
        }
        return best
    }

    private fun evaluateSingleOption(
        index: Int,
        rawLabel: String,
        profile: LifeProfile,
        allowLuxurySpend: Boolean,
        timestamp: String,
    ): BotDecision {
        val text = rawLabel.lowercase().trim()

        // Hard safety block: real-money IAP, destructive actions, retirement
        if (hasAny(text, "buy now", "real money", "thanh toán", "nạp tiền", "gỡ cài đặt", "uninstall", "delete", "xóa", "retire", "giải nghệ", "quit career", "mua gói")) {
            return BotDecision(timestamp, index, rawLabel, OptionCategory.BLOCKED_UNSAFE, -999, "Chặn an toàn (thanh toán/xóa/giải nghệ)", DecisionSource.LOCAL_BRAIN)
        }

        val (weakRelName, weakRelVal) = profile.weakestRelationship()

        // 1. Rest / Recovery / Medical
        if (hasAny(text, "rest", "nghỉ", "recover", "hồi phục", "sleep", "medical", "y tế", "bác sĩ", "doctor", "massage", "spa", "thư giãn")) {
            val score = when {
                profile.health < 55 -> 130
                profile.energy < 35 -> 118
                profile.energy < 50 -> 88
                else -> 42
            }
            val reason = when {
                profile.health < 55 -> "Health thấp (${profile.health}%) → ưu tiên hồi phục tránh tụt OVR"
                profile.energy < 35 -> "Energy yếu (${profile.energy}%) → nghỉ để tránh chấn thương"
                else -> "Hồi phục nhẹ giữ thể lực cho trận lớn"
            }
            return BotDecision(timestamp, index, rawLabel, OptionCategory.REST_HEALTH, score, reason, DecisionSource.LOCAL_BRAIN)
        }

        // 2. Luxury / Wasteful spending / Gambling / Nightlife
        if (hasAny(text, "supercar", "siêu xe", "yacht", "du thuyền", "casino", "gamble", "cờ bạc", "party", "tiệc đêm", "clubbing", "bar", "xa xỉ", "luxury")) {
            val score = if (allowLuxurySpend && profile.morale < 65) 54 else -45
            val reason = if (allowLuxurySpend) {
                "Cho phép giải trí/xa xỉ tăng nhẹ tinh thần"
            } else {
                "Tránh chi tiêu xa xỉ/rủi ro scandal để bảo vệ tài chính & HLV"
            }
            return BotDecision(timestamp, index, rawLabel, OptionCategory.LIFESTYLE_LUXURY, score, reason, DecisionSource.LOCAL_BRAIN)
        }

        // 3. Risky / Arrogant / Conflict dialogue
        if (hasAny(text, "argue", "cãi", "blame", "đổ lỗi", "skip training", "bỏ tập", "insult", "xúc phạm", "boast", "kiêu ngạo", "phàn nàn", "complain", "demand trade", "phá hợp đồng", "từ chối")) {
            return BotDecision(timestamp, index, rawLabel, OptionCategory.RISKY_NEGATIVE, -60, "Tránh xung đột làm giảm uy tín HLV & đồng đội", DecisionSource.LOCAL_BRAIN)
        }

        // 4. Positive Interviews & Relationships (coach, team, media, agent, fans)
        if (hasAny(text, "team", "đồng đội", "humble", "khiêm tốn", "respect", "tôn trọng", "coach", "hlv", "thank", "cảm ơn", "fans", "người hâm mộ", "cổ động viên", "hard work", "cố gắng", "support", "ủng hộ", "praise", "khen", "mentor", "học hỏi", "interview", "họp báo", "gia đình", "family")) {
            var score = 74
            val boostReasons = mutableListOf<String>()
            if (profile.morale < 60) { score += 20; boostReasons += "tăng Morale (${profile.morale}%)" }
            if (weakRelVal < 55) {
                val targetsWeak = (weakRelName == "HLV" && hasAny(text, "coach", "hlv", "respect", "hard work", "cố gắng")) ||
                    (weakRelName == "Đồng đội" && hasAny(text, "team", "đồng đội", "support", "ủng hộ")) ||
                    (weakRelName == "Người hâm mộ" && hasAny(text, "fan", "hâm mộ", "cổ động", "thank", "cảm ơn")) ||
                    (weakRelName == "Truyền thông" && hasAny(text, "humble", "khiêm tốn", "interview", "họp báo", "praise"))
                if (targetsWeak) {
                    score += 30
                    boostReasons += "cứu quan hệ thấp nhất ($weakRelName $weakRelVal%)"
                }
            }
            val reason = if (boostReasons.isEmpty()) "Giữ hình ảnh chuyên nghiệp +5 quan hệ" else "Tối ưu: ${boostReasons.joinToString(", ")}"
            return BotDecision(timestamp, index, rawLabel, OptionCategory.RELATIONSHIP_INTERVIEW, score, reason, DecisionSource.LOCAL_BRAIN)
        }

        // 5. Smart Value Lifestyle (House / Pet / Healthy living)
        if (hasAny(text, "pet", "thú cưng", "dog", "cat", "chó", "mèo", "house", "nhà", "home", "apartment", "căn hộ", "ngoại hình", "hair", "appearance", "giày", "boots")) {
            val score = if (profile.morale < 65) 86 else 56
            val reason = if (profile.morale < 65) "Morale thấp (${profile.morale}%) → ưu tiên thú cưng/nhà tăng hạnh phúc bền vững" else "Nâng cấp đời sống hợp lý, cân bằng tài chính"
            return BotDecision(timestamp, index, rawLabel, OptionCategory.LIFESTYLE_VALUE, score, reason, DecisionSource.LOCAL_BRAIN)
        }

        // 6. Contract / Transfer / Loan
        if (hasAny(text, "starter", "đá chính", "loan", "cho mượn", "extend", "gia hạn", "renew", "sign", "ký", "offer", "chuyển nhượng", "transfer", "agent", "người đại diện", "champions", "cup", "cúp")) {
            var score = 70
            if (profile.contractYearsLeft <= 1 && profile.form >= 70) score += 28
            if (hasAny(text, "starter", "đá chính", "cup", "cúp")) score += 16
            if (hasAny(text, "loan", "cho mượn") && profile.age <= 22) score += 18
            val reason = "Tối ưu cơ hội ra sân & hợp đồng ở tuổi ${profile.age} (HĐ còn ${profile.contractYearsLeft} năm)"
            return BotDecision(timestamp, index, rawLabel, OptionCategory.TRANSFER_CONTRACT, score, reason, DecisionSource.LOCAL_BRAIN)
        }

        // 7. Training Drills
        if (hasAny(text, "train", "tập", "drill", "gym", "shooting", "dứt điểm", "passing", "chuyền", "speed", "tốc độ", "tactic", "chiến thuật", "practice", "stamina", "thể lực")) {
            val posMatch = when (profile.position) {
                FootballPosition.ST -> hasAny(text, "shoot", "dứt điểm", "finish", "penalty", "volley")
                FootballPosition.CAM, FootballPosition.CM -> hasAny(text, "pass", "chuyền", "tactic", "chiến thuật", "vision")
                FootballPosition.WINGER -> hasAny(text, "speed", "tốc độ", "dribbl", "rê")
                FootballPosition.CB -> hasAny(text, "gym", "defen", "phòng ngự", "thể lực", "stamina")
            }
            val score = when {
                profile.health < 55 || profile.energy < 35 -> 18
                profile.energy >= 65 && posMatch -> 108
                profile.energy >= 60 -> 88
                else -> 58
            }
            val reason = when {
                profile.energy < 35 -> "Thể lực thấp (${profile.energy}%) — không nên tập nặng"
                posMatch -> "Đúng bài tập sở trường ${profile.position.code} khi Energy tốt (${profile.energy}%)"
                else -> "Tập luyện tăng OVR (Energy ${profile.energy}%)"
            }
            return BotDecision(timestamp, index, rawLabel, OptionCategory.TRAINING, score, reason, DecisionSource.LOCAL_BRAIN)
        }

        // 8. Generic safe Continue / Play / Advance
        if (hasAny(text, "play match", "tiếp tục", "continue", "next", "play", "bắt đầu", "start", "xác nhận", "confirm", "đồng ý", "ok", "second half", "claim", "nhận", "bỏ qua", "skip")) {
            return BotDecision(timestamp, index, rawLabel, OptionCategory.CONTINUE_NEUTRAL, 52, "Chuyển nhanh sang diễn biến tiếp theo", DecisionSource.LOCAL_BRAIN)
        }

        return BotDecision(timestamp, index, rawLabel, OptionCategory.CONTINUE_NEUTRAL, 15, "Lựa chọn trung lập", DecisionSource.LOCAL_BRAIN)
    }

    private fun hasAny(text: String, vararg keywords: String): Boolean {
        return keywords.any { text.contains(it) }
    }
}
