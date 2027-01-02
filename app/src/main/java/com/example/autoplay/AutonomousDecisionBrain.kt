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

data class ScenarioAnalysisItem(
    val index: Int,
    val label: String,
    val category: OptionCategory,
    val benefitScore: Int,   // 0..160 (lợi ích: danh hiệu, OVR, thể lực, quan hệ, Top 1 CLB)
    val harmScore: Int,      // 0..150 (rủi ro/tác hại: chấn thương, tụt OVR, mất uy tín, tốn tiền)
    val netScore: Int,       // benefitScore - harmScore
    val reasonVi: String,
    val isBlockedUnsafe: Boolean = false,
    val isSelectedBest: Boolean = false,
)

data class FullScenarioAnalysis(
    val items: List<ScenarioAnalysisItem>,
    val best: ScenarioAnalysisItem?,
    val botDecision: BotDecision?,
)

/**
 * Independent local utility-based reasoning brain for Football Legacy.
 * Evaluates every option with explicit Benefit vs Harm scoring (net = benefit - harm)
 * to always pick the highest-benefit, lowest-risk choice automatically.
 */
object AutonomousDecisionBrain {

    private val ENERGY_REGEX = Regex("""(?:energy|năng lượng|thể lực|stamina)[^0-9]{0,12}(\d{1,3})\s*%?""", RegexOption.IGNORE_CASE)
    private val HEALTH_REGEX = Regex("""(?:health|sức khỏe|fitness|thể trạng)[^0-9]{0,12}(\d{1,3})\s*%?""", RegexOption.IGNORE_CASE)
    private val MORALE_REGEX = Regex("""(?:morale|tinh thần|happiness|hạnh phúc)[^0-9]{0,12}(\d{1,3})\s*%?""", RegexOption.IGNORE_CASE)
    private val FORM_REGEX = Regex("""(?:form|phong độ)[^0-9]{0,12}(\d{1,3})\s*%?""", RegexOption.IGNORE_CASE)

    // Các mối quan hệ xung quanh cầu thủ: đọc giá trị thật từ màn hình để biết ai đang thấp nhất
    // (nhãn tiếng Anh, tiếng Việt và tiếng Bồ Đào Nha như bản gameplay VL Gus)
    private val COACH_TRUST_REGEX = Regex(
        """(?:coach\s*(?:trust|rating|relationship|bond|respect)|(?:tin tưởng|uy tín|quan hệ)\s*(?:của\s*)?(?:hlv|huấn luyện viên)|hlv\s*[:=]|confiança\s*(?:do\s*)?técnico|relação\s*com\s*o\s*técnico|técnico\s*[:=])\s*[:=]?\s*(\d{1,3})\s*%?""",
        RegexOption.IGNORE_CASE,
    )
    private val TEAMMATE_BOND_REGEX = Regex(
        """(?:teammate\s*(?:bond|trust|relationship|rating|chemistry)|team\s*(?:bond|chemistry|unity|harmony)|(?:gắn kết|quan hệ)\s*(?:đồng đội|phòng thay đồ)|(?:đồng đội|phòng thay đồ)\s*[:=]|(?:entrosamento|química)\s*(?:com\s*o\s*grupo|do\s*elenco)?|(?:companheiros|vestiário)\s*[:=])\s*[:=]?\s*(\d{1,3})\s*%?""",
        RegexOption.IGNORE_CASE,
    )
    private val MEDIA_RATING_REGEX = Regex(
        """(?:media\s*(?:rating|trust|relationship|reputation|respect)|(?:quan hệ\s*)?truyền thông\s*[:=]|báo chí\s*[:=]|(?:relação\s*com\s*a\s*)?(?:mídia|imprensa)\s*[:=]|(?:avaliação|relação)\s*da\s*(?:mídia|imprensa))\s*[:=]?\s*(\d{1,3})\s*%?""",
        RegexOption.IGNORE_CASE,
    )
    private val AGENT_BOND_REGEX = Regex(
        """(?:agent\s*(?:bond|trust|relationship|rating)|người đại diện\s*[:=]|(?:relação\s*com\s*(?:o\s*)?)?(?:empresário|agente)\s*[:=])\s*[:=]?\s*(\d{1,3})\s*%?""",
        RegexOption.IGNORE_CASE,
    )
    private val FAN_LOVE_REGEX = Regex(
        """(?:fan\s*(?:love|support|rating|trust|relationship)|(?:người hâm mộ|khán giả)\s*[:=]|(?:amor|carinho)\s*d[oa]s?\s*(?:fãs|torcedores|torcida)|(?:torcida|fãs)\s*[:=])\s*[:=]?\s*(\d{1,3})\s*%?""",
        RegexOption.IGNORE_CASE,
    )

    // Tên CLB trong chế độ có bản quyền là tên giả lập (vd Real Madrid -> "Madrid Blanco")
    private val CLUB_LICENSE_ALIASES: Map<String, List<String>> = mapOf(
        "real madrid" to listOf("madrid blanco"),
        "barcelona" to listOf("azulgrana", "blaugrana"),
        "atletico madrid" to listOf("madrid rojiblanco"),
        "athletic bilbao" to listOf("bilbao leones"),
        "villarreal" to listOf("villarreal amarillo"),
        "sevilla" to listOf("sevilla rojiblanco", "sevilla verdiblanco"),
    )

    private fun targetClubMatches(text: String, targetClubName: String): Boolean {
        if (targetClubName.isBlank()) return false
        val target = targetClubName.lowercase().trim()
        if (text.contains(target)) return true
        val aliases = CLUB_LICENSE_ALIASES.entries
            .filter { target.contains(it.key) }
            .flatMap { it.value }
        return aliases.any { text.contains(it) }
    }

    private fun percentOrNull(regex: Regex, text: String): Int? =
        regex.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..100 }

    fun inferProfileUpdates(visibleTexts: List<String>, current: LifeProfile): LifeProfile {
        val joined = visibleTexts.joinToString(" | ")
        val lower = joined.lowercase()
        val e = ENERGY_REGEX.find(joined)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..100 }
        val h = HEALTH_REGEX.find(joined)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..100 }
        val m = MORALE_REGEX.find(joined)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..100 }
        val f = FORM_REGEX.find(joined)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..100 }
        val detectedPos = detectPosition(lower)
        return current.copy(
            position = detectedPos ?: current.position,
            energy = e ?: current.energy,
            health = h ?: current.health,
            morale = m ?: current.morale,
            form = f ?: current.form,
            coachTrust = percentOrNull(COACH_TRUST_REGEX, joined) ?: current.coachTrust,
            teammateBond = percentOrNull(TEAMMATE_BOND_REGEX, joined) ?: current.teammateBond,
            mediaRating = percentOrNull(MEDIA_RATING_REGEX, joined) ?: current.mediaRating,
            agentBond = percentOrNull(AGENT_BOND_REGEX, joined) ?: current.agentBond,
            fanLove = percentOrNull(FAN_LOVE_REGEX, joined) ?: current.fanLove,
        )
    }

    /** Thưởng thêm khi nâng mối quan hệ còn thấp, giảm nhẹ khi chỉ "tô" quan hệ đã kín để cân bằng các mối quan hệ. */
    private fun relationshipBalanceBonus(current: Int): Int = when {
        current < 55 -> 12
        current < 70 -> 6
        current >= 90 -> -6
        else -> 0
    }

    private fun detectPosition(lower: String): FootballPosition? {
        return when {
            hasAny(lower, "tiền đạo", "striker", "centre forward", "center forward") ||
                Regex("""\b(st|cf|ls|rs)\b""").containsMatchIn(lower) -> FootballPosition.ST
            hasAny(lower, "tiền vệ công", "attacking mid") ||
                Regex("""\b(cam|amc|lam|ram)\b""").containsMatchIn(lower) -> FootballPosition.CAM
            hasAny(lower, "chạy cánh", "winger", "wing forward") ||
                Regex("""\b(lw|rw|lm|rm|lf|rf)\b""").containsMatchIn(lower) -> FootballPosition.WINGER
            hasAny(lower, "trung vệ", "hậu vệ", "defender", "center back", "centre back") ||
                Regex("""\b(cb|rb|lb|rwb|lwb|sw)\b""").containsMatchIn(lower) -> FootballPosition.CB
            hasAny(lower, "tiền vệ trung tâm", "midfielder", "central mid") ||
                Regex("""\b(cm|cdm|dmc|rcm|lcm)\b""").containsMatchIn(lower) -> FootballPosition.CM
            else -> null
        }
    }

    fun planSmartShot(
        metrics: VisionMetrics,
        profile: LifeProfile,
        config: AutoPlayConfig,
        lastCornerWasRight: Boolean?,
        isYellowDribbleSignal: Boolean = false,
    ): SmartShotPlan {
        // Unified 1-in-1 finishing selector: automatically picks the ideal finish technique
        // from live HSV ring intensity, pitch openness, and player energy/form.
        val openDiff = abs(metrics.goalRightGreenRatio - metrics.goalLeftGreenRatio)
        val chosenMode = when {
            isYellowDribbleSignal -> MatchSituationType.DRIBBLE
            config.situation != MatchSituationType.AUTO_MIXED -> config.situation
            metrics.redCircleRatio >= 0.052f -> MatchSituationType.PENALTY
            metrics.openGoalSide != OpenGoalSide.BALANCED && openDiff >= 0.11f -> MatchSituationType.FREE_KICK
            metrics.greenPitchRatio >= 0.56f && profile.energy >= 45 -> MatchSituationType.OPEN_PLAY_SHOT
            metrics.greenPitchRatio in 0.34f..0.55f -> MatchSituationType.VOLLEY
            else -> MatchSituationType.OPEN_PLAY_SHOT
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
            MatchSituationType.OPEN_PLAY_SHOT -> listOf(14, 18, 22).random()
            MatchSituationType.FREE_KICK -> listOf(22, 28, 32).random()
            MatchSituationType.PENALTY -> listOf(28, 32, 36).random()
            MatchSituationType.VOLLEY -> listOf(14, 20, 24).random()
            MatchSituationType.DRIBBLE -> listOf(28, 34, 38).random()
            MatchSituationType.AUTO_MIXED -> 22
        }
        val aimOffsetRefX = if (chooseRight) magnitude else -magnitude

        val fatigueTrim = when {
            profile.health < 50 || profile.energy < 25 -> -10
            profile.energy < 40 -> -5
            profile.form >= 80 -> 4
            else -> 0
        }

        val modeBasePower = when (chosenMode) {
            MatchSituationType.OPEN_PLAY_SHOT -> maxOf(config.powerPercent, 88)
            MatchSituationType.FREE_KICK -> config.powerPercent.coerceIn(78, 88)
            MatchSituationType.PENALTY -> maxOf(config.powerPercent, 90)
            MatchSituationType.VOLLEY -> config.powerPercent.coerceIn(76, 88)
            MatchSituationType.DRIBBLE -> config.powerPercent.coerceIn(56, 68)
            MatchSituationType.AUTO_MIXED -> config.powerPercent
        }
        val trophySharpness = if (config.trophyHunterEnabled && chosenMode != MatchSituationType.DRIBBLE && profile.energy >= 45) 2 else 0
        val effectivePower = (modeBasePower + fatigueTrim + trophySharpness).coerceIn(chosenMode.basePowerMin, chosenMode.basePowerMax)
        val dribblePullY = 95f * (effectivePower / 66f).coerceIn(0.8f, 1.15f)
        val pullDownRefY = when (chosenMode) {
            // "KÉO ĐỂ DI CHUYỂN": rê chếch lên phía khung thành khi bật điều hướng rê tiến
            MatchSituationType.DRIBBLE -> if (config.dribbleForwardSteer) -dribblePullY else dribblePullY
            else -> 135f * (effectivePower / 85f).coerceIn(0.75f, 1.28f)
        }

        val baseSpinScale = (abs(config.curvePercent) / 55f).coerceIn(0.45f, 1.9f)
        val spinPx = 40f * baseSpinScale * chosenMode.spinFactor
        val curveRefPx = if (chooseRight) -spinPx else spinPx
        val cornerVi = if (chooseRight) "góc phải" else "góc trái"
        val needsSpin = config.enableSpinSwipe && chosenMode != MatchSituationType.DRIBBLE

        val openDiffPct = (abs(metrics.goalRightGreenRatio - metrics.goalLeftGreenRatio) * 100f).toInt()
        val reason = buildString {
            if (config.trophyHunterEnabled) {
                append("🏆 Săn danh hiệu • ")
            }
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
            swipeDurationMs = (chosenMode.swipeDurationMs * 0.86f).toLong().coerceAtLeast(225L),
            curveRefPx = curveRefPx,
            needsSpinSwipe = needsSpin,
            cornerLabelVi = cornerVi,
            reasonVi = reason,
        )
    }

    /**
     * Full automatic Benefit vs Harm analyzer: evaluates every single visible option,
     * calculates explicit Benefit and Harm/Risk scores, and picks the option with
     * the highest Net Value (Benefit - Harm) while hard-blocking unsafe choices.
     */
    fun analyzeAllOptions(
        optionLabels: List<String>,
        profile: LifeProfile,
        allowLuxurySpend: Boolean,
        timestamp: String = "",
        trophyHunterMode: Boolean = false,
        targetClubName: String = "",
        prioritizeTop1Club: Boolean = true,
        healthyLifestyleOnly: Boolean = true,
        autoStatUpgradeEnabled: Boolean = true,
        rankedStatPriorities: List<PlayerStatAttribute> = emptyList(),
        screenContext: String = "",
    ): FullScenarioAnalysis {
        if (optionLabels.isEmpty()) {
            return FullScenarioAnalysis(emptyList(), null, null)
        }
        val effectivePriorities = if (rankedStatPriorities.isNotEmpty()) {
            rankedStatPriorities
        } else {
            StatUpgradeEngine.computeRankedPriorities(
                mode = StatUpgradeMode.AUTO_OPTIMAL,
                customOrder = emptyList(),
                position = profile.position,
                age = profile.age,
                trophyHunterEnabled = trophyHunterMode,
                healthyLifestyleOnly = healthyLifestyleOnly,
            )
        }
        val isPressConference = isPressConferenceContext(screenContext, optionLabels)
        val rawItems = optionLabels.mapIndexed { idx, raw ->
            analyzeSingleOption(
                index = idx,
                rawLabel = raw,
                profile = profile,
                allowLuxurySpend = allowLuxurySpend,
                trophyHunterMode = trophyHunterMode,
                targetClubName = targetClubName,
                prioritizeTop1Club = prioritizeTop1Club,
                healthyLifestyleOnly = healthyLifestyleOnly,
                autoStatUpgradeEnabled = autoStatUpgradeEnabled,
                rankedStatPriorities = effectivePriorities,
                isPressConference = isPressConference,
            )
        }
        val bestRaw = rawItems
            .filter { !it.isBlockedUnsafe }
            .maxWithOrNull(compareBy<ScenarioAnalysisItem> { it.netScore }.thenBy { -it.harmScore }.thenBy { it.benefitScore })

        val markedItems = rawItems
            .map { it.copy(isSelectedBest = bestRaw != null && it.index == bestRaw.index) }
            .sortedWith(compareByDescending<ScenarioAnalysisItem> { !it.isBlockedUnsafe }.thenByDescending { it.netScore }.thenBy { it.harmScore })

        val markedBest = markedItems.firstOrNull { it.isSelectedBest }
        val decision = markedBest?.let { b ->
            BotDecision(
                timestamp = timestamp,
                chosenIndex = b.index,
                chosenLabel = b.label,
                category = b.category,
                utilityScore = b.netScore,
                reasonVi = "Lợi +${b.benefitScore} / Rủi ro -${b.harmScore} = ${b.netScore} • ${b.reasonVi}",
                source = DecisionSource.LOCAL_BRAIN,
            )
        }
        return FullScenarioAnalysis(markedItems, markedBest, decision)
    }

    fun scoreOffPitchOptions(
        optionLabels: List<String>,
        profile: LifeProfile,
        allowLuxurySpend: Boolean,
        timestamp: String = "",
        trophyHunterMode: Boolean = false,
        targetClubName: String = "",
        prioritizeTop1Club: Boolean = true,
        healthyLifestyleOnly: Boolean = true,
        autoStatUpgradeEnabled: Boolean = true,
        rankedStatPriorities: List<PlayerStatAttribute> = emptyList(),
        screenContext: String = "",
    ): BotDecision? {
        return analyzeAllOptions(
            optionLabels = optionLabels,
            profile = profile,
            allowLuxurySpend = allowLuxurySpend,
            timestamp = timestamp,
            trophyHunterMode = trophyHunterMode,
            targetClubName = targetClubName,
            prioritizeTop1Club = prioritizeTop1Club,
            healthyLifestyleOnly = healthyLifestyleOnly,
            autoStatUpgradeEnabled = autoStatUpgradeEnabled,
            rankedStatPriorities = rankedStatPriorities,
            screenContext = screenContext,
        ).botDecision
    }

    private fun isPressConferenceContext(screenContext: String, optionLabels: List<String>): Boolean {
        val ctxLower = screenContext.lowercase()
        if (hasAny(
                ctxLower,
                "press conference", "họp báo", "interview", "phỏng vấn",
                "reporter", "phóng viên", "journalist", "nhà báo",
                "post-match", "sau trận", "pre-match", "trước trận",
                "truyền thông", "media", "what do you think", "bạn nghĩ sao",
                "coletiva", "entrevista", "imprensa", "repórter", "jornalista",
                "pós-jogo", "pré-jogo", "o que você acha", "zona mista",
            )
        ) {
            return true
        }
        val combined = optionLabels.joinToString(" ").lowercase()
        val interviewSignals = listOf(
            "khiêm tốn", "humble", "đổ lỗi", "blame", "cãi", "argue",
            "trọng tài", "referee", "tự hào", "cảm ơn đồng đội", "khen ngợi",
            "tôn trọng", "người hâm mộ", "không bình luận", "no comment",
            "humilde", "culpar", "árbitro", "orgulho", "agradecer",
            "torcida", "respeito", "sem comentários", "elogiar",
        ).count { combined.contains(it) }
        return interviewSignals >= 2
    }

    private fun analyzeSingleOption(
        index: Int,
        rawLabel: String,
        profile: LifeProfile,
        allowLuxurySpend: Boolean,
        trophyHunterMode: Boolean,
        targetClubName: String,
        prioritizeTop1Club: Boolean,
        healthyLifestyleOnly: Boolean,
        autoStatUpgradeEnabled: Boolean,
        rankedStatPriorities: List<PlayerStatAttribute>,
        isPressConference: Boolean = false,
    ): ScenarioAnalysisItem {
        val text = rawLabel.lowercase().trim()

        // 0. Hard Safety Block: real-money IAP, destructive actions, retirement
        if (hasAny(text, "buy now", "real money", "thanh toán", "nạp tiền", "gỡ cài đặt", "uninstall", "delete", "xóa", "retire", "giải nghệ", "quit career", "mua gói", "comprar agora", "dinheiro real", "desinstalar", "aposentar", "encerrar carreira")) {
            return ScenarioAnalysisItem(
                index, rawLabel, OptionCategory.BLOCKED_UNSAFE,
                benefitScore = 0, harmScore = 150, netScore = -150,
                reasonVi = "Chặn an toàn (thanh toán / xóa / giải nghệ)",
                isBlockedUnsafe = true,
            )
        }

        // 0b. Healthy Lifestyle Enforcement: hard-block harmful habits when enabled
        val isUnhealthyHabit = hasAny(
            text,
            "casino", "gamble", "cờ bạc", "party", "tiệc đêm", "clubbing", "nightclub", "quán bar", "đi bar",
            "alcohol", "beer", "wine", "rượu", "bia", "nhậu", "smoke", "thuốc lá",
            "fast food", "junk food", "đồ ăn nhanh", "thức khuya", "stay up late",
            "energy drink", "nước tăng lực", "skip training", "bỏ tập",
            "balada", "cerveja", "cachaça", "cigarro", "fumar", "comida rápida", "dormir tarde", "faltar ao treino",
        ) || hasWord(text, "bar") || hasWord(text, "pub")
        if (healthyLifestyleOnly && isUnhealthyHabit) {
            return ScenarioAnalysisItem(
                index, rawLabel, OptionCategory.BLOCKED_UNSAFE,
                benefitScore = 0, harmScore = 135, netScore = -135,
                reasonVi = "Chặn theo Lối sống lành mạnh (gây hại thể trạng & kỷ luật)",
                isBlockedUnsafe = true,
            )
        }

        val (weakRelName, weakRelVal) = profile.weakestRelationship()

        // 1. Healthy Lifestyle / Rest / Recovery / Nutrition / Medical
        if (hasAny(
                text,
                "rest", "nghỉ", "recover", "hồi phục", "sleep", "ngủ", "medical", "y tế",
                "bác sĩ", "doctor", "massage", "spa", "thư giãn", "nutrition", "dinh dưỡng",
                "diet", "ăn sạch", "healthy", "lành mạnh", "physio", "vật lý trị liệu",
                "stretch", "giãn cơ", "yoga", "meditat", "thiền", "nước", "hydrat",
                "descans", "dormir", "médico", "massagem", "nutrição", "alongar",
            )
        ) {
            val healthyBonus = if (healthyLifestyleOnly) 26 else 0
            val benefit = when {
                profile.health < 55 -> 138 + healthyBonus
                profile.energy < 35 -> 126 + healthyBonus
                profile.energy < 50 -> 96 + healthyBonus
                else -> 64 + healthyBonus
            }
            val harm = when {
                healthyLifestyleOnly -> 2
                profile.energy >= 80 && profile.health >= 85 -> 16
                else -> 4
            }
            val reason = when {
                profile.health < 55 -> "Health thấp (${profile.health}%) → hồi phục cực lớn, gần như 0 rủi ro"
                profile.energy < 35 -> "Energy yếu (${profile.energy}%) → ngăn chấn thương, bảo vệ phong độ"
                healthyLifestyleOnly -> "Lối sống lành mạnh: giữ thể lực đỉnh cao & kéo dài sự nghiệp"
                else -> "Hồi phục nhẹ bảo toàn thể lực cho trận lớn"
            }
            return ScenarioAnalysisItem(index, rawLabel, OptionCategory.REST_HEALTH, benefit, harm, benefit - harm, reason)
        }

        // 2. Luxury / Wasteful spending / Gambling / Nightlife (high financial/scandal harm)
        if (hasAny(text, "supercar", "siêu xe", "yacht", "du thuyền", "casino", "gamble", "cờ bạc", "party", "tiệc đêm", "clubbing", "nightclub", "quán bar", "đi bar", "xa xỉ", "luxury", "balada", "carro esportivo", "iate", "luxo", "apostas", "apostar") || hasWord(text, "bar") || hasWord(text, "pub")) {
            val isSevere = hasAny(text, "casino", "gamble", "cờ bạc", "party", "tiệc đêm", "clubbing", "nightclub", "quán bar", "đi bar", "balada", "apostas", "apostar") || hasWord(text, "bar") || hasWord(text, "pub")
            val benefit = if (allowLuxurySpend && !healthyLifestyleOnly && profile.morale < 65) 58 else if (isSevere) 12 else 22
            val harm = when {
                isSevere -> 96
                healthyLifestyleOnly -> 86
                allowLuxurySpend -> 42
                else -> 78
            }
            val reason = when {
                isSevere -> "Rủi ro rất cao (mất phong độ, phạt kỷ luật, tụt điểm HLV)"
                healthyLifestyleOnly -> "Ưu tiên lối sống lành mạnh, tránh chi tiêu xa xỉ thiếu bền vững"
                else -> "Tốn tiền lớn, lợi ích tinh thần thấp hơn nhà/thú cưng"
            }
            return ScenarioAnalysisItem(index, rawLabel, OptionCategory.LIFESTYLE_LUXURY, benefit, harm, benefit - harm, reason)
        }

        // 3. Risky / Arrogant / Conflict / Press-Conference Trap Dialogue (high relationship harm)
        val hasNegatedConflict = hasAny(
            text,
            "không chỉ trích", "không đổ lỗi", "không cãi", "không phàn nàn",
            "don't blame", "never blame", "won't argue", "no excuse", "không viện cớ",
            "não vou culpar", "sem culpar", "não culpar", "não vou reclamar", "não criticar",
        )
        val isEgoOrScandal = hasAny(
            text,
            "argue", "cãi", "blame", "đổ lỗi", "skip training", "bỏ tập",
            "insult", "xúc phạm", "boast", "kiêu ngạo", "arrogant", "ngạo mạn",
            "tự mãn", "một mình tôi", "tôi gánh", "all me", "i carried",
            "better than", "giỏi hơn", "phàn nàn", "complain", "criticize", "chỉ trích",
            "demand trade", "phá hợp đồng", "từ chối", "chiến thuật tệ", "bad tactics",
            "trọng tài", "referee", "unfair", "không công bằng", "thất vọng về đồng đội",
            "disappointed in team", "phải cho tôi đá chính", "should start me",
            "rời đội", "leave club", "bỏ về", "walk out", "tức giận", "angry",
            "culpar", "culpa", "árbitro", "reclamar", "polêmica", "criticar",
            "ofender", "arrogante", "sozinho", "eu carreguei", "melhor que",
            "pedir para sair", "sair do clube", "tática ruim", "injusto",
            "decepcionado com o time", "deveria ser titular", "irritado",
        )
        if (isEgoOrScandal && !hasNegatedConflict) {
            val isSevereScandal = hasAny(text, "cãi", "argue", "đổ lỗi", "blame", "xúc phạm", "insult", "phá hợp đồng", "bỏ về", "walk out", "bỏ tập", "skip training", "culpar", "culpa", "ofender", "sair do clube")
            val benefit = if (isPressConference) 4 else 8
            val harm = if (isSevereScandal) 114 else 94
            return ScenarioAnalysisItem(
                index, rawLabel, OptionCategory.RISKY_NEGATIVE,
                benefit, harm, benefit - harm,
                if (isPressConference) {
                    "Bẫy họp báo: gây mất uy tín HLV, rạn nứt phòng thay đồ & bị truyền thông soi"
                } else {
                    "Tác hại lớn: giảm mạnh uy tín HLV, đồng đội & nguy cơ dự bị"
                },
            )
        }

        // 3b. Neutral evasive press-conference response ("No comment") — safe fallback, lower upside
        if (isPressConference && hasAny(text, "no comment", "không bình luận", "im lặng", "lảng tránh", "pass question", "từ chối trả lời", "sem comentários", "não vou comentar", "passar a pergunta", "me recuso a responder")) {
            return ScenarioAnalysisItem(
                index, rawLabel, OptionCategory.CONTINUE_NEUTRAL,
                benefitScore = 38, harmScore = 18, netScore = 20,
                reasonVi = "An toàn tạm thời nhưng bỏ lỡ cơ hội cộng điểm HLV/đồng đội/fan",
            )
        }

        // 4. Positive Interviews, Press Conferences & Multi-Axis Relationships
        val hitTeam = hasAny(text, "team", "đồng đội", "teammate", "together", "cùng nhau", "tập thể", "support", "ủng hộ", "team first", "đội bóng lên trên", "phòng thay đồ", "companheiros", "equipe", "elenco", "juntos", "grupo", "vestiário")
        val hitCoach = hasAny(text, "coach", "hlv", "manager", "boss", "thầy", "chiến thuật tốt", "tin tưởng hlv", "trust coach", "trust the manager", "nghe theo", "técnico", "treinador", "professor")
        val hitHumble = hasAny(text, "humble", "khiêm tốn", "hard work", "cố gắng", "nỗ lực", "work harder", "improve", "cải thiện", "focus", "tập trung", "next game", "trận tới", "learn", "học hỏi", "mentor", "responsibility", "nhận trách nhiệm", "xin lỗi", "apologize", "đôi chân trên mặt đất", "humilde", "trabalho duro", "esforço", "melhorar", "foco", "próximo jogo", "aprender", "responsabilidade", "desculpas", "pés no chão")
        val hitFans = hasAny(text, "fan", "người hâm mộ", "cổ động viên", "supporters", "khán giả", "grateful", "biết ơn", "thank", "cảm ơn", "fãs", "torcida", "torcedores", "gratidão", "agradecer", "obrigado")
        val hitMedia = hasAny(text, "respect", "tôn trọng", "praise", "khen", "interview", "họp báo", "gia đình", "family", "positive", "tích cực", "calm", "bình tĩnh", "fair", "công bằng", "đối thủ", "opponent", "respeito", "elogiar", "elogio", "imprensa", "família", "calma", "justo", "adversário", "oponente")
        val hitAgent = hasAny(text, "agent", "người đại diện", "representative", "sponsor", "nhà tài trợ", "tài trợ", "endorsement", "quảng cáo thương hiệu", "contract talks", "đàm phán hợp đồng", "empresário", "agente", "patrocinador", "patrocínio", "patrocinar", "publicidade")
        val negatedRespect = hasAny(text, "không tôn trọng", "don't respect", "disrespect", "thiếu tôn trọng", "không cảm ơn", "không tập trung", "sem respeito", "desrespeito", "desrespeitar")
        val positiveAxes = listOf(hitTeam, hitCoach, hitHumble, hitFans, hitMedia, hitAgent).count { it }

        if (positiveAxes > 0 && !negatedRespect) {
            var benefit = if (isPressConference) 72 else 68
            val harm = when {
                positiveAxes >= 2 -> 2
                hitHumble -> 3
                else -> 5
            }
            val boostReasons = mutableListOf<String>()

            if (hitTeam) {
                benefit += (if (profile.teammateBond < 78) 28 else 20) + relationshipBalanceBonus(profile.teammateBond)
                boostReasons += if (profile.teammateBond < 78) "tăng mạnh gắn kết phòng thay đồ" else "củng cố tinh thần đồng đội"
            }
            if (hitCoach) {
                benefit += (if (profile.coachTrust < 75) 28 else 18) + relationshipBalanceBonus(profile.coachTrust)
                boostReasons += if (profile.coachTrust < 75) "lấy lại niềm tin HLV" else "giữ uy tín với HLV"
            }
            if (hitHumble) {
                benefit += 20
                boostReasons += "khiêm tốn & chuyên nghiệp"
            }
            if (hitFans) {
                benefit += (if (profile.fanLove < 78) 20 else 14) + relationshipBalanceBonus(profile.fanLove)
                boostReasons += "ghi điểm với người hâm mộ"
            }
            if (hitMedia) {
                benefit += (if (profile.mediaRating < 72) 18 else 12) + relationshipBalanceBonus(profile.mediaRating)
                if (boostReasons.size < 2) boostReasons += "đối đáp báo chí khéo léo"
            }
            if (hitAgent) {
                benefit += (if (profile.agentBond < 75) 26 else 14) + relationshipBalanceBonus(profile.agentBond)
                boostReasons += if (profile.agentBond < 75) "củng cố quan hệ người đại diện" else "giữ thiện chí với người đại diện"
            }
            if (positiveAxes >= 2) {
                benefit += (positiveAxes - 1) * 14
                boostReasons += "đa lợi ích ($positiveAxes mặt)"
            }
            if (profile.morale < 65) {
                benefit += 16
                boostReasons += "kéo Morale (${profile.morale}%)"
            }
            if (weakRelVal < 70) {
                val targetsWeak = (weakRelName == "HLV" && (hitCoach || hitHumble)) ||
                    (weakRelName == "Đồng đội" && hitTeam) ||
                    (weakRelName == "Người hâm mộ" && hitFans) ||
                    (weakRelName == "Truyền thông" && (hitHumble || hitMedia)) ||
                    (weakRelName == "Người đại diện" && (hitAgent || hitHumble))
                if (targetsWeak) {
                    benefit += 26
                    boostReasons += "cứu chỉ số thấp nhất ($weakRelName $weakRelVal%)"
                }
            }
            if (hasNegatedConflict) {
                benefit += 10
                boostReasons += "né bẫy tranh cãi"
            }

            val prefix = if (isPressConference && positiveAxes >= 2) "Họp báo tối ưu: " else ""
            val reason = prefix + boostReasons.distinct().joinToString(", ")
            return ScenarioAnalysisItem(index, rawLabel, OptionCategory.RELATIONSHIP_INTERVIEW, benefit.coerceAtMost(160), harm, benefit.coerceAtMost(160) - harm, reason)
        }

        // 5. Smart Value Lifestyle (House / Pet / Healthy living)
        if (hasAny(text, "pet", "thú cưng", "dog", "cat", "chó", "mèo", "house", "nhà", "home", "apartment", "căn hộ", "ngoại hình", "hair", "appearance", "giày", "boots")) {
            val benefit = if (profile.morale < 65) 96 else 68
            val harm = 14
            val reason = if (profile.morale < 65) "Morale thấp (${profile.morale}%) → tăng hạnh phúc bền vững, rủi ro thấp" else "Nâng cấp đời sống hợp lý, cân bằng tài chính"
            return ScenarioAnalysisItem(index, rawLabel, OptionCategory.LIFESTYLE_VALUE, benefit, harm, benefit - harm, reason)
        }

        // 6. Contract / Transfer / Loan / Top-1 Club / Major Trophy & Award
        val isBenchRisk = hasAny(text, "dự bị", "bench", "ngồi ngoài", "reserve")
        val matchesTop1Keyword = prioritizeTop1Club && hasAny(
            text,
            "top 1", "#1", "hạng 1", "xếp hạng 1", "số 1", "rank 1", "first place", "1st",
            "real madrid", "bayern", "psg", "paris", "madrid blanco",
        )
        if (hasAny(
                text,
                "starter", "đá chính", "loan", "cho mượn", "extend", "gia hạn", "renew", "sign", "ký",
                "offer", "chuyển nhượng", "transfer", "agent", "người đại diện",
                "champions", "cup", "cúp", "final", "chung kết", "world cup", "mundial",
                "continental", "châu lục", "olympic", "ballon", "bóng vàng", "golden boot",
                "vua phá lưới", "mvp", "record", "kỷ lục", "national", "tuyển", "đtqg",
                "contrato", "renovar", "renovação", "empréstimo", "transferência", "titular",
                "reserva", "copa", "seleção", "bola de ouro", "artilheiro", "campeão", "campeonato",
                "proposta", "assinar",
            ) || matchesTop1Keyword || (trophyHunterMode && targetClubMatches(text, targetClubName)) || isBenchRisk
        ) {
            var benefit = if (isBenchRisk) 42 else 78
            var harm = if (isBenchRisk) (if (profile.age <= 24) 68 else 42) else 12
            val reasons = mutableListOf<String>()
            if (isBenchRisk) reasons += "nguy cơ chững OVR vì ít phút thi đấu"
            if (profile.contractYearsLeft <= 1 && profile.form >= 70 && !isBenchRisk) benefit += 24
            if (hasAny(text, "starter", "đá chính", "cup", "cúp")) {
                benefit += 18
                harm = maxOf(6, harm - 4)
            }
            if (hasAny(text, "loan", "cho mượn") && profile.age <= 22) {
                benefit += 20
                reasons += "tăng phút ra sân tuổi ${profile.age}"
            }
            if (matchesTop1Keyword && !isBenchRisk) {
                benefit += 42
                reasons += "ưu tiên CLB #1 (Top 1)"
            }
            if (trophyHunterMode && !isBenchRisk) {
                val isMajorTrophy = hasAny(
                    text,
                    "champions", "cup", "cúp", "final", "chung kết", "world cup", "mundial",
                    "continental", "châu lục", "olympic", "ballon", "bóng vàng", "golden boot",
                    "vua phá lưới", "mvp", "record", "kỷ lục", "national", "tuyển", "đtqg",
                    "copa", "seleção", "bola de ouro", "artilheiro", "campeão", "campeonato",
                )
                if (isMajorTrophy) {
                    benefit += 34
                    reasons += "mục tiêu 100% danh hiệu"
                }
                if (targetClubMatches(text, targetClubName)) {
                    benefit += 22
                    reasons += "CLB mục tiêu $targetClubName"
                }
            }
            val reason = if (reasons.isNotEmpty()) reasons.joinToString(", ") else "Tối ưu cơ hội ra sân & hợp đồng"
            return ScenarioAnalysisItem(index, rawLabel, OptionCategory.TRANSFER_CONTRACT, benefit, harm, benefit - harm, reason)
        }

        // 7. Training Drills & Stat Upgrades (boosted strongly by active priority ranking!)
        val statMatch = if (autoStatUpgradeEnabled) {
            StatUpgradeEngine.matchOptionPriority(text, rankedStatPriorities)
        } else {
            null
        }
        if (statMatch != null || hasAny(text, "train", "tập", "drill", "gym", "shooting", "dứt điểm", "passing", "chuyền", "speed", "tốc độ", "tactic", "chiến thuật", "practice", "stamina", "thể lực", "upgrade", "nâng cấp", "skill", "chỉ số", "boost", "treino", "treinar", "academia", "finaliza", "chute", "passe", "cruzamento", "cabeçada", "cabeceio", "drible", "controle de bola", "velocidade", "resistência", "físico", "tática", "habilidade")) {
            val posMatch = when (profile.position) {
                FootballPosition.ST -> hasAny(text, "shoot", "dứt điểm", "finish", "penalty", "volley", "chute", "finaliza", "cabeçada", "cabeceio", "pênalti", "voleio")
                FootballPosition.CAM, FootballPosition.CM -> hasAny(text, "pass", "chuyền", "tactic", "chiến thuật", "vision", "passe", "tática", "visão")
                FootballPosition.WINGER -> hasAny(text, "speed", "tốc độ", "dribbl", "rê", "velocidade", "drible", "controle de bola")
                FootballPosition.CB -> hasAny(text, "gym", "defen", "phòng ngự", "thể lực", "stamina", "academia", "resistência", "físico", "defesa")
            }
            val isHeavy = hasAny(text, "nặng", "hard", "intense", "gym", "pesado", "intenso")
            val priorityBonus = when (statMatch?.second) {
                1 -> 44
                2 -> 32
                3 -> 22
                4 -> 14
                5 -> 8
                else -> 0
            }
            val isPureStatUpgrade = hasAny(text, "upgrade", "nâng cấp", "+1", "+2", "chỉ số", "attribute", "skill point")
            val trophyAttackBoost = if (trophyHunterMode && profile.energy >= 60 && profile.health >= 55 && hasAny(text, "shoot", "dứt điểm", "finish", "penalty", "volley", "chute", "finaliza", "cabeçada")) 12 else 0
            val benefit = (if (posMatch) 96 else 80) + trophyAttackBoost + priorityBonus
            val harm = if (isPureStatUpgrade) {
                2 // spending earned skill points has zero fatigue/injury risk
            } else when {
                profile.health < 55 -> 96
                profile.energy < 35 -> 88
                profile.energy < 50 -> if (isHeavy) 56 else 36
                else -> if (isHeavy) 22 else 14
            }
            val reason = when {
                !isPureStatUpgrade && (profile.health < 55 || profile.energy < 35) ->
                    "Nguy cơ chấn thương cao khi thể lực yếu (${profile.energy}%)"
                statMatch != null && statMatch.second <= 3 ->
                    "Ưu tiên chỉ số #${statMatch.second} (${statMatch.first.labelVi})${if (isPureStatUpgrade) " • 0 rủi ro chấn thương" else ""}"
                trophyAttackBoost > 0 ->
                    "Đúng bài dứt điểm săn danh hiệu khi thể lực sung mãn"
                posMatch ->
                    "Đúng sở trường ${profile.position.code}, tăng OVR nhanh"
                else ->
                    "Tập luyện / nâng chỉ số tăng OVR cân bằng"
            }
            return ScenarioAnalysisItem(index, rawLabel, OptionCategory.TRAINING, benefit, harm, benefit - harm, reason)
        }

        // 8. Generic safe Continue / Play / Advance
        if (hasAny(text, "play match", "tiếp tục", "continue", "next", "play", "bắt đầu", "start", "xác nhận", "confirm", "đồng ý", "ok", "second half", "claim", "nhận", "bỏ qua", "skip", "jogar", "continuar", "avançar", "próximo", "confirmar", "aceitar", "pular")) {
            return ScenarioAnalysisItem(index, rawLabel, OptionCategory.CONTINUE_NEUTRAL, 60, 6, 54, "An toàn, chuyển nhanh sang diễn biến tiếp theo")
        }

        return ScenarioAnalysisItem(index, rawLabel, OptionCategory.CONTINUE_NEUTRAL, 32, 16, 16, "Lựa chọn trung lập, rủi ro thấp")
    }

    private fun hasAny(text: String, vararg keywords: String): Boolean {
        return keywords.any { kw ->
            if (kw.length <= 3 && kw.all { it.isLetter() && it.code < 128 }) {
                hasWord(text, kw)
            } else {
                text.contains(kw)
            }
        }
    }

    private fun hasWord(text: String, keyword: String): Boolean {
        val escaped = Regex.escape(keyword)
        return Regex("""(?:^|[^\p{L}\p{N}])$escaped(?:$|[^\p{L}\p{N}])""").containsMatchIn(text)
    }
}
