package com.example.autoplay

import com.example.football.FootballPosition
import kotlin.math.roundToInt

enum class StatUpgradeMode(val labelVi: String, val descriptionVi: String) {
    BY_POSITION(
        "Theo vị trí",
        "Tự động phân bổ chỉ số chuẩn vai trò vị trí (ST / CAM / LW-RW / CM / CB) kèm trần mục tiêu tối ưu",
    ),
    AUTO_OPTIMAL(
        "Auto thông minh",
        "Kết hợp vị trí, độ tuổi, mục tiêu săn danh hiệu và lối sống lành mạnh để nâng cân bằng toàn diện",
    ),
    CUSTOM_PRIORITY(
        "Tự chọn",
        "Tự sắp xếp thứ tự ưu tiên chỉ số của riêng bạn để Bot nâng đúng kỹ năng bạn muốn trước",
    ),
}

enum class PlayerStatAttribute(
    val shortCode: String,
    val labelVi: String,
    val keywords: List<String>,
) {
    FINISHING(
        "FIN",
        "Dứt điểm",
        listOf("finish", "dứt điểm", "shooting", "sút bóng", "accuracy", "chính xác", "composure", "chute", "finaliza", "cabeçada", "cabeceio"),
    ),
    SHOT_POWER(
        "POW",
        "Lực sút xa",
        listOf("shot power", "lực sút", "long shot", "sút xa", "power", "volley", "vô lê", "đại bác", "potência", "chute de longe", "voleio"),
    ),
    CURVE_FREE_KICK(
        "CRV",
        "Xoáy & Sút phạt",
        listOf("curve", "curl", "xoáy", "free kick", "sút phạt", "finesse", "cứa lòng", "penalty", "efeito", "cobrança de falta", "pênalti"),
    ),
    DRIBBLING(
        "DRB",
        "Rê bóng",
        listOf("dribbl", "rê bóng", "agility", "khéo léo", "ball control", "kiểm soát", "balance", "thăng bằng", "drible", "controle de bola", "agilidade", "equilíbrio"),
    ),
    SPEED(
        "SPD",
        "Tốc độ",
        listOf("speed", "pace", "tốc độ", "sprint", "bứt tốc", "acceleration", "tăng tốc", "velocidade", "arranque", "aceleração"),
    ),
    PASSING(
        "PAS",
        "Chuyền & Tầm nhìn",
        listOf("pass", "chuyền", "vision", "tầm nhìn", "crossing", "tạt", "tactic", "chiến thuật", "assist", "passe", "cruzamento", "tática", "visão"),
    ),
    STAMINA(
        "STM",
        "Thể lực bền bỉ",
        listOf("stamina", "thể lực", "endurance", "bền bỉ", "fitness", "cardio", "chạy bền", "resistência", "fôlego"),
    ),
    STRENGTH_DEF(
        "PHY",
        "Thể chất & Thủ",
        listOf("strength", "sức mạnh", "physical", "gym", "defend", "phòng ngự", "tackle", "heading", "đánh đầu", "thể chất", "força física", "academia", "defesa", "desarme", "marcação"),
    ),
}

data class PositionStatBlueprint(
    val position: FootballPosition,
    val roleTitleVi: String,
    val descriptionVi: String,
    val priorityOrder: List<PlayerStatAttribute>,
    val targetCaps: Map<PlayerStatAttribute, Int>,
    val weights: Map<PlayerStatAttribute, Int>,
)

enum class StatBuildPreset(val labelVi: String, val order: List<PlayerStatAttribute>) {
    LONG_SHOT_SNIPER(
        "Sút xa siêu phẩm",
        listOf(
            PlayerStatAttribute.SHOT_POWER,
            PlayerStatAttribute.CURVE_FREE_KICK,
            PlayerStatAttribute.FINISHING,
            PlayerStatAttribute.DRIBBLING,
            PlayerStatAttribute.SPEED,
            PlayerStatAttribute.STAMINA,
            PlayerStatAttribute.PASSING,
            PlayerStatAttribute.STRENGTH_DEF,
        ),
    ),
    GOLDEN_BOOT(
        "Vua phá lưới",
        listOf(
            PlayerStatAttribute.FINISHING,
            PlayerStatAttribute.SHOT_POWER,
            PlayerStatAttribute.SPEED,
            PlayerStatAttribute.CURVE_FREE_KICK,
            PlayerStatAttribute.DRIBBLING,
            PlayerStatAttribute.STAMINA,
            PlayerStatAttribute.STRENGTH_DEF,
            PlayerStatAttribute.PASSING,
        ),
    ),
    DRIBBLE_MAESTRO(
        "Rê bóng ma thuật",
        listOf(
            PlayerStatAttribute.DRIBBLING,
            PlayerStatAttribute.SPEED,
            PlayerStatAttribute.CURVE_FREE_KICK,
            PlayerStatAttribute.PASSING,
            PlayerStatAttribute.FINISHING,
            PlayerStatAttribute.SHOT_POWER,
            PlayerStatAttribute.STAMINA,
            PlayerStatAttribute.STRENGTH_DEF,
        ),
    ),
    IRON_HEALTHY(
        "Thể lực bền bỉ",
        listOf(
            PlayerStatAttribute.STAMINA,
            PlayerStatAttribute.STRENGTH_DEF,
            PlayerStatAttribute.SPEED,
            PlayerStatAttribute.PASSING,
            PlayerStatAttribute.DRIBBLING,
            PlayerStatAttribute.FINISHING,
            PlayerStatAttribute.SHOT_POWER,
            PlayerStatAttribute.CURVE_FREE_KICK,
        ),
    ),
}

data class PlayerStatProfile(
    val values: Map<PlayerStatAttribute, Int> = mapOf(
        PlayerStatAttribute.FINISHING to 78,
        PlayerStatAttribute.SHOT_POWER to 76,
        PlayerStatAttribute.CURVE_FREE_KICK to 75,
        PlayerStatAttribute.DRIBBLING to 79,
        PlayerStatAttribute.SPEED to 80,
        PlayerStatAttribute.PASSING to 74,
        PlayerStatAttribute.STAMINA to 77,
        PlayerStatAttribute.STRENGTH_DEF to 69,
    ),
    val availablePoints: Int = 5,
) {
    fun getLevel(attr: PlayerStatAttribute): Int = (values[attr] ?: 72).coerceIn(40, 99)

    val overallRating: Int
        get() = if (values.isEmpty()) 72 else values.values.average().roundToInt().coerceIn(40, 99)

    fun positionOverall(position: FootballPosition): Int {
        val weights = StatUpgradeEngine.blueprintFor(position).weights
        var weightedSum = 0f
        var totalWeight = 0f
        PlayerStatAttribute.entries.forEach { attr ->
            val w = (weights[attr] ?: 10).toFloat()
            weightedSum += getLevel(attr) * w
            totalWeight += w
        }
        return if (totalWeight > 0f) (weightedSum / totalWeight).roundToInt().coerceIn(40, 99) else overallRating
    }

    fun withIncrement(attr: PlayerStatAttribute, delta: Int = 1, consumePoint: Boolean = true): PlayerStatProfile {
        val current = getLevel(attr)
        if (current >= 99) return this
        val requested = delta.coerceAtLeast(1)
        val step = if (consumePoint) minOf(requested, availablePoints) else requested
        if (step <= 0) return this
        val nextMap = values.toMutableMap()
        nextMap[attr] = (current + step).coerceIn(40, 99)
        return copy(
            values = nextMap,
            availablePoints = if (consumePoint) (availablePoints - step).coerceAtLeast(0) else availablePoints,
        )
    }

    fun serialize(): String = buildString {
        append(availablePoints)
        append("|")
        append(PlayerStatAttribute.entries.joinToString(",") { "${it.name}:${getLevel(it)}" })
    }

    companion object {
        fun deserialize(raw: String?): PlayerStatProfile {
            if (raw.isNullOrBlank()) return PlayerStatProfile()
            return runCatching {
                val parts = raw.split("|")
                val points = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 999) ?: 5
                val map = mutableMapOf<PlayerStatAttribute, Int>()
                parts.getOrNull(1)?.split(",")?.forEach { entry ->
                    val kv = entry.split(":")
                    if (kv.size == 2) {
                        val attr = PlayerStatAttribute.entries.firstOrNull { it.name == kv[0] }
                        val v = kv[1].toIntOrNull()
                        if (attr != null && v != null) map[attr] = v.coerceIn(40, 99)
                    }
                }
                if (map.isEmpty()) PlayerStatProfile(availablePoints = points)
                else PlayerStatProfile(
                    values = PlayerStatAttribute.entries.associateWith { map[it] ?: 74 },
                    availablePoints = points,
                )
            }.getOrDefault(PlayerStatProfile())
        }
    }
}

data class StatUpgradeRecommendation(
    val attribute: PlayerStatAttribute,
    val priorityRank: Int,        // 1..8
    val currentLevel: Int,
    val nextLevel: Int,
    val targetCap: Int,
    val reasonVi: String,
)

object StatUpgradeEngine {

    private val POSITION_BLUEPRINTS: Map<FootballPosition, PositionStatBlueprint> = mapOf(
        FootballPosition.ST to PositionStatBlueprint(
            position = FootballPosition.ST,
            roleTitleVi = "ST • Sát thủ vòng cấm",
            descriptionVi = "Tối đa Dứt điểm, Lực sút xa và Cứa lòng để thâu tóm Vua phá lưới & Quả Bóng Vàng.",
            priorityOrder = listOf(
                PlayerStatAttribute.FINISHING,
                PlayerStatAttribute.SHOT_POWER,
                PlayerStatAttribute.CURVE_FREE_KICK,
                PlayerStatAttribute.SPEED,
                PlayerStatAttribute.DRIBBLING,
                PlayerStatAttribute.STAMINA,
                PlayerStatAttribute.STRENGTH_DEF,
                PlayerStatAttribute.PASSING,
            ),
            targetCaps = mapOf(
                PlayerStatAttribute.FINISHING to 99,
                PlayerStatAttribute.SHOT_POWER to 97,
                PlayerStatAttribute.CURVE_FREE_KICK to 93,
                PlayerStatAttribute.SPEED to 92,
                PlayerStatAttribute.DRIBBLING to 89,
                PlayerStatAttribute.STAMINA to 86,
                PlayerStatAttribute.STRENGTH_DEF to 82,
                PlayerStatAttribute.PASSING to 80,
            ),
            weights = mapOf(
                PlayerStatAttribute.FINISHING to 26,
                PlayerStatAttribute.SHOT_POWER to 20,
                PlayerStatAttribute.SPEED to 14,
                PlayerStatAttribute.CURVE_FREE_KICK to 12,
                PlayerStatAttribute.DRIBBLING to 11,
                PlayerStatAttribute.STAMINA to 7,
                PlayerStatAttribute.STRENGTH_DEF to 6,
                PlayerStatAttribute.PASSING to 4,
            ),
        ),
        FootballPosition.CAM to PositionStatBlueprint(
            position = FootballPosition.CAM,
            roleTitleVi = "CAM • Nhạc trưởng số 10",
            descriptionVi = "Ưu tiên Chuyền & Tầm nhìn, Rê bóng và Xoáy sút phạt để vừa kiến tạo vừa sút xa siêu phẩm.",
            priorityOrder = listOf(
                PlayerStatAttribute.PASSING,
                PlayerStatAttribute.DRIBBLING,
                PlayerStatAttribute.CURVE_FREE_KICK,
                PlayerStatAttribute.SHOT_POWER,
                PlayerStatAttribute.FINISHING,
                PlayerStatAttribute.STAMINA,
                PlayerStatAttribute.SPEED,
                PlayerStatAttribute.STRENGTH_DEF,
            ),
            targetCaps = mapOf(
                PlayerStatAttribute.PASSING to 99,
                PlayerStatAttribute.DRIBBLING to 96,
                PlayerStatAttribute.CURVE_FREE_KICK to 95,
                PlayerStatAttribute.SHOT_POWER to 92,
                PlayerStatAttribute.FINISHING to 89,
                PlayerStatAttribute.STAMINA to 88,
                PlayerStatAttribute.SPEED to 85,
                PlayerStatAttribute.STRENGTH_DEF to 76,
            ),
            weights = mapOf(
                PlayerStatAttribute.PASSING to 24,
                PlayerStatAttribute.DRIBBLING to 20,
                PlayerStatAttribute.CURVE_FREE_KICK to 16,
                PlayerStatAttribute.SHOT_POWER to 12,
                PlayerStatAttribute.FINISHING to 11,
                PlayerStatAttribute.STAMINA to 8,
                PlayerStatAttribute.SPEED to 6,
                PlayerStatAttribute.STRENGTH_DEF to 3,
            ),
        ),
        FootballPosition.WINGER to PositionStatBlueprint(
            position = FootballPosition.WINGER,
            roleTitleVi = "LW/RW • Máy chạy cánh & cứa lòng",
            descriptionVi = "Bùng nổ Tốc độ, Rê bóng qua hậu vệ rồi bó vào trong cứa lòng góc xa.",
            priorityOrder = listOf(
                PlayerStatAttribute.SPEED,
                PlayerStatAttribute.DRIBBLING,
                PlayerStatAttribute.CURVE_FREE_KICK,
                PlayerStatAttribute.FINISHING,
                PlayerStatAttribute.SHOT_POWER,
                PlayerStatAttribute.PASSING,
                PlayerStatAttribute.STAMINA,
                PlayerStatAttribute.STRENGTH_DEF,
            ),
            targetCaps = mapOf(
                PlayerStatAttribute.SPEED to 99,
                PlayerStatAttribute.DRIBBLING to 97,
                PlayerStatAttribute.CURVE_FREE_KICK to 93,
                PlayerStatAttribute.FINISHING to 91,
                PlayerStatAttribute.SHOT_POWER to 88,
                PlayerStatAttribute.PASSING to 87,
                PlayerStatAttribute.STAMINA to 89,
                PlayerStatAttribute.STRENGTH_DEF to 74,
            ),
            weights = mapOf(
                PlayerStatAttribute.SPEED to 24,
                PlayerStatAttribute.DRIBBLING to 22,
                PlayerStatAttribute.CURVE_FREE_KICK to 15,
                PlayerStatAttribute.FINISHING to 13,
                PlayerStatAttribute.PASSING to 9,
                PlayerStatAttribute.STAMINA to 8,
                PlayerStatAttribute.SHOT_POWER to 6,
                PlayerStatAttribute.STRENGTH_DEF to 3,
            ),
        ),
        FootballPosition.CM to PositionStatBlueprint(
            position = FootballPosition.CM,
            roleTitleVi = "CM • Box-to-box toàn diện",
            descriptionVi = "Cân bằng Chuyền bóng, Thể lực bền bỉ và Thể chất để làm chủ tuyến giữa suốt 90 phút.",
            priorityOrder = listOf(
                PlayerStatAttribute.PASSING,
                PlayerStatAttribute.STAMINA,
                PlayerStatAttribute.DRIBBLING,
                PlayerStatAttribute.STRENGTH_DEF,
                PlayerStatAttribute.SHOT_POWER,
                PlayerStatAttribute.SPEED,
                PlayerStatAttribute.CURVE_FREE_KICK,
                PlayerStatAttribute.FINISHING,
            ),
            targetCaps = mapOf(
                PlayerStatAttribute.PASSING to 98,
                PlayerStatAttribute.STAMINA to 97,
                PlayerStatAttribute.DRIBBLING to 92,
                PlayerStatAttribute.STRENGTH_DEF to 90,
                PlayerStatAttribute.SHOT_POWER to 89,
                PlayerStatAttribute.SPEED to 85,
                PlayerStatAttribute.CURVE_FREE_KICK to 84,
                PlayerStatAttribute.FINISHING to 81,
            ),
            weights = mapOf(
                PlayerStatAttribute.PASSING to 24,
                PlayerStatAttribute.STAMINA to 21,
                PlayerStatAttribute.DRIBBLING to 14,
                PlayerStatAttribute.STRENGTH_DEF to 13,
                PlayerStatAttribute.SHOT_POWER to 10,
                PlayerStatAttribute.SPEED to 7,
                PlayerStatAttribute.CURVE_FREE_KICK to 6,
                PlayerStatAttribute.FINISHING to 5,
            ),
        ),
        FootballPosition.CB to PositionStatBlueprint(
            position = FootballPosition.CB,
            roleTitleVi = "CB • Hòn đá tảng phòng ngự",
            descriptionVi = "Ưu tiên tuyệt đối Thể chất & Phòng ngự, Thể lực và Tốc độ bọc lót chống phản công.",
            priorityOrder = listOf(
                PlayerStatAttribute.STRENGTH_DEF,
                PlayerStatAttribute.STAMINA,
                PlayerStatAttribute.SPEED,
                PlayerStatAttribute.PASSING,
                PlayerStatAttribute.SHOT_POWER,
                PlayerStatAttribute.DRIBBLING,
                PlayerStatAttribute.FINISHING,
                PlayerStatAttribute.CURVE_FREE_KICK,
            ),
            targetCaps = mapOf(
                PlayerStatAttribute.STRENGTH_DEF to 99,
                PlayerStatAttribute.STAMINA to 95,
                PlayerStatAttribute.SPEED to 89,
                PlayerStatAttribute.PASSING to 86,
                PlayerStatAttribute.SHOT_POWER to 79,
                PlayerStatAttribute.DRIBBLING to 76,
                PlayerStatAttribute.FINISHING to 72,
                PlayerStatAttribute.CURVE_FREE_KICK to 70,
            ),
            weights = mapOf(
                PlayerStatAttribute.STRENGTH_DEF to 34,
                PlayerStatAttribute.STAMINA to 20,
                PlayerStatAttribute.SPEED to 15,
                PlayerStatAttribute.PASSING to 13,
                PlayerStatAttribute.SHOT_POWER to 6,
                PlayerStatAttribute.DRIBBLING to 5,
                PlayerStatAttribute.FINISHING to 4,
                PlayerStatAttribute.CURVE_FREE_KICK to 3,
            ),
        ),
    )

    fun blueprintFor(position: FootballPosition): PositionStatBlueprint {
        return POSITION_BLUEPRINTS[position] ?: POSITION_BLUEPRINTS.getValue(FootballPosition.ST)
    }

    fun targetCapFor(position: FootballPosition, attr: PlayerStatAttribute): Int {
        return blueprintFor(position).targetCaps[attr] ?: 92
    }

    /**
     * Returns the full ordered priority list (rank #1 first) depending on
     * BY_POSITION vs AUTO_OPTIMAL vs CUSTOM_PRIORITY.
     */
    fun computeRankedPriorities(
        mode: StatUpgradeMode,
        customOrder: List<PlayerStatAttribute>,
        position: FootballPosition,
        age: Int,
        trophyHunterEnabled: Boolean,
        healthyLifestyleOnly: Boolean,
    ): List<PlayerStatAttribute> {
        if (mode == StatUpgradeMode.BY_POSITION) {
            return blueprintFor(position).priorityOrder
        }
        if (mode == StatUpgradeMode.CUSTOM_PRIORITY && customOrder.isNotEmpty()) {
            val cleaned = customOrder.distinct()
            val remaining = PlayerStatAttribute.entries.filter { it !in cleaned }
            return cleaned + remaining
        }

        // AUTO_OPTIMAL weighted scoring combining Position Blueprint + Age + Trophy Hunter + Healthy Lifestyle
        val bp = blueprintFor(position)
        val scores = mutableMapOf<PlayerStatAttribute, Int>()
        PlayerStatAttribute.entries.forEach { attr ->
            val rankBonus = (8 - bp.priorityOrder.indexOf(attr)) * 11
            scores[attr] = 40 + rankBonus
        }

        when {
            age <= 22 -> {
                scores.bump(PlayerStatAttribute.SPEED, 16)
                scores.bump(PlayerStatAttribute.DRIBBLING, 14)
            }
            age in 23..29 -> {
                scores.bump(PlayerStatAttribute.FINISHING, 12)
                scores.bump(PlayerStatAttribute.SHOT_POWER, 10)
                scores.bump(PlayerStatAttribute.CURVE_FREE_KICK, 10)
            }
            else -> {
                scores.bump(PlayerStatAttribute.STAMINA, 22)
                scores.bump(PlayerStatAttribute.STRENGTH_DEF, 14)
                scores.bump(PlayerStatAttribute.PASSING, 10)
            }
        }

        if (trophyHunterEnabled) {
            scores.bump(PlayerStatAttribute.FINISHING, 14)
            scores.bump(PlayerStatAttribute.SHOT_POWER, 12)
            scores.bump(PlayerStatAttribute.CURVE_FREE_KICK, 10)
        }
        if (healthyLifestyleOnly) {
            scores.bump(PlayerStatAttribute.STAMINA, 16)
            scores.bump(PlayerStatAttribute.STRENGTH_DEF, 8)
        }

        return PlayerStatAttribute.entries.sortedByDescending { scores[it] ?: 0 }
    }

    fun recommendNextUpgrade(
        stats: PlayerStatProfile,
        mode: StatUpgradeMode,
        customOrder: List<PlayerStatAttribute>,
        position: FootballPosition,
        age: Int,
        trophyHunterEnabled: Boolean,
        healthyLifestyleOnly: Boolean,
    ): StatUpgradeRecommendation? {
        val bp = blueprintFor(position)
        val ranked = computeRankedPriorities(
            mode = mode,
            customOrder = customOrder,
            position = position,
            age = age,
            trophyHunterEnabled = trophyHunterEnabled,
            healthyLifestyleOnly = healthyLifestyleOnly,
        )

        val picked = when (mode) {
            StatUpgradeMode.BY_POSITION -> {
                // Upgrade highest-priority position stat that has NOT reached its role target cap yet
                ranked.firstOrNull { stats.getLevel(it) < (bp.targetCaps[it] ?: 99) }
                    ?: ranked.firstOrNull { stats.getLevel(it) < 99 }
            }
            StatUpgradeMode.AUTO_OPTIMAL -> {
                ranked.filter { stats.getLevel(it) < 99 }.maxByOrNull { attr ->
                    val rankWeight = (8 - ranked.indexOf(attr)) * 10
                    val deficitBonus = ((bp.targetCaps[attr] ?: 88) - stats.getLevel(attr)).coerceAtLeast(0)
                    rankWeight + deficitBonus
                }
            }
            StatUpgradeMode.CUSTOM_PRIORITY -> {
                ranked.firstOrNull { stats.getLevel(it) < 99 }
            }
        } ?: return null

        val rank = ranked.indexOf(picked) + 1
        val cur = stats.getLevel(picked)
        val cap = if (mode == StatUpgradeMode.BY_POSITION) (bp.targetCaps[picked] ?: 99) else 99
        val modeText = when (mode) {
            StatUpgradeMode.BY_POSITION -> "Chuẩn vị trí ${position.code} (#$rank)"
            StatUpgradeMode.AUTO_OPTIMAL -> "Auto thông minh ${position.code} (${age}t)"
            StatUpgradeMode.CUSTOM_PRIORITY -> "Theo ưu tiên tự chọn #$rank"
        }
        val extra = when {
            mode == StatUpgradeMode.BY_POSITION -> " • mục tiêu $cap"
            healthyLifestyleOnly && (picked == PlayerStatAttribute.STAMINA || picked == PlayerStatAttribute.STRENGTH_DEF) ->
                " • giữ thể trạng lành mạnh"
            trophyHunterEnabled && (picked == PlayerStatAttribute.FINISHING || picked == PlayerStatAttribute.SHOT_POWER || picked == PlayerStatAttribute.CURVE_FREE_KICK) ->
                " • tối ưu Vua phá lưới & QBV"
            else -> ""
        }
        return StatUpgradeRecommendation(
            attribute = picked,
            priorityRank = rank,
            currentLevel = cur,
            nextLevel = (cur + 1).coerceAtMost(99),
            targetCap = cap,
            reasonVi = "$modeText → nâng ${picked.labelVi} ($cur→${(cur + 1).coerceAtMost(99)})$extra",
        )
    }

    fun autoAllocateAllPoints(
        stats: PlayerStatProfile,
        mode: StatUpgradeMode,
        customOrder: List<PlayerStatAttribute>,
        position: FootballPosition,
        age: Int,
        trophyHunterEnabled: Boolean,
        healthyLifestyleOnly: Boolean,
    ): Pair<PlayerStatProfile, Map<PlayerStatAttribute, Int>> {
        var cur = stats
        val gains = mutableMapOf<PlayerStatAttribute, Int>()
        while (cur.availablePoints > 0) {
            val rec = recommendNextUpgrade(
                stats = cur,
                mode = mode,
                customOrder = customOrder,
                position = position,
                age = age,
                trophyHunterEnabled = trophyHunterEnabled,
                healthyLifestyleOnly = healthyLifestyleOnly,
            ) ?: break
            cur = cur.withIncrement(rec.attribute, delta = 1, consumePoint = true)
            gains[rec.attribute] = (gains[rec.attribute] ?: 0) + 1
        }
        return cur to gains
    }

    private fun matchesKeyword(text: String, keyword: String): Boolean {
        val isShortAscii = keyword.length <= 4 && keyword.all { it in 'a'..'z' }
        if (!isShortAscii) return text.contains(keyword)
        return Regex("(?<![a-z0-9])${Regex.escape(keyword)}(?![a-z0-9])").containsMatchIn(text)
    }

    fun matchOptionPriority(
        rawTextLower: String,
        rankedPriorities: List<PlayerStatAttribute>,
    ): Pair<PlayerStatAttribute, Int>? {
        var bestMatch: Pair<PlayerStatAttribute, Int>? = null
        rankedPriorities.forEachIndexed { idx, attr ->
            val hits = attr.keywords.any { kw -> matchesKeyword(rawTextLower, kw) }
            if (hits && bestMatch == null) {
                bestMatch = attr to (idx + 1)
            }
        }
        return bestMatch
    }

    private fun MutableMap<PlayerStatAttribute, Int>.bump(attr: PlayerStatAttribute, delta: Int) {
        this[attr] = (this[attr] ?: 50) + delta
    }
}
