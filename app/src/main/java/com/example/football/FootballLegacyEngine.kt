package com.example.football

import com.example.model.ActionFrequency
import com.example.model.AutomationRule
import com.example.model.DetectedAction
import com.example.model.Difficulty
import com.example.model.ElementCategory
import com.example.model.GameBlueprint
import com.example.model.GameGenre
import com.example.model.RuleAction
import com.example.model.RuleTrigger
import com.example.model.TestMode
import com.example.model.VisualElement
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class FootballPosition(val code: String, val labelVi: String) {
    ST("ST", "Tiền đạo"),
    CAM("CAM", "Tiền vệ công"),
    WINGER("LW/RW", "Chạy cánh"),
    CM("CM", "Tiền vệ trung tâm"),
    CB("CB", "Trung vệ"),
}

enum class FootballMoment(val labelVi: String) {
    SHOT_LAB_3D("Phòng Lab Sút 3D"),
    TROPHY_CONQUEST("Chinh phục 100% Danh hiệu"),
    MATCH_PLAY("Tình huống trận đấu"),
    CAREER_WEEK("Sự nghiệp & Thể lực"),
    CONTRACT_MEDIA("Quan hệ & Đời sống"),
}

enum class MatchSituationType(
    val labelVi: String,
    val basePowerMin: Int,
    val basePowerMax: Int,
    val swipeDurationMs: Long,
    val spinFactor: Float,
    val descriptionVi: String,
) {
    AUTO_MIXED(
        "Tổng hợp",
        60,
        92,
        380L,
        1.0f,
        "Bot tự nhận diện vòng đỏ/vàng, hàng rào và góc thoáng để chọn kiểu dứt điểm tối ưu nhất",
    ),
    OPEN_PLAY_SHOT(
        "Sút chính diện",
        78,
        95,
        320L,
        0.48f,
        "Đóng bóng căng trực diện vào khoảng trống trước khung thành, hạn chế xoáy quá mạnh",
    ),
    FREE_KICK(
        "Sút phạt",
        68,
        88,
        460L,
        1.28f,
        "Kéo ngược lực vừa phải + vuốt xoáy vòng qua hàng rào găm góc chữ A",
    ),
    PENALTY(
        "Penalty",
        78,
        96,
        350L,
        0.55f,
        "Đổi góc cao trái/phải linh hoạt với độ xoáy nhẹ tránh tầm với thủ môn",
    ),
    VOLLEY(
        "Vô lê",
        66,
        88,
        290L,
        0.42f,
        "Nhả lực nhanh gọn, giữ xoáy thấp để bóng đi chìm hiểm hóc tránh vọt xà",
    ),
    DRIBBLE(
        "Rê bóng",
        46,
        70,
        350L,
        0.75f,
        "Đẩy bóng nhịp ngắn lách qua hậu vệ áp sát rồi xác nhận hướng thoát pressing",
    ),
}

data class PlayerCareerState(
    val position: FootballPosition = FootballPosition.ST,
    val situation: MatchSituationType = MatchSituationType.AUTO_MIXED,
    val energy: Int = 68,          // 0..100
    val health: Int = 86,          // 0..100
    val form: Int = 74,            // 0..100
    val morale: Int = 72,          // 0..100
    val matchMinute: Int = 72,     // 0..90
    val scoreDiff: Int = 0,        // -4..+4
    val contractYearsLeft: Int = 1, // 0..5
    val age: Int = 21,             // 16..40
    val hasStarterPromise: Boolean = true,
    val coachTrust: Int = 68,      // 0..100
    val teammateBond: Int = 74,    // 0..100
    val mediaRating: Int = 60,     // 0..100
    val agentBond: Int = 70,       // 0..100
    val fanLove: Int = 76,         // 0..100
)

data class PitchScenario(
    val ballX: Float = 0.52f,      // 0..1 normalized pitch width
    val ballY: Float = 0.44f,      // 0 = goal line, 1 = midfield
    val keeperX: Float = 0.50f,    // goalkeeper horizontal pos (0.33..0.67)
    val defender1X: Float = 0.44f,
    val defender1Y: Float = 0.28f,
    val defender2X: Float = 0.63f,
    val defender2Y: Float = 0.31f,
    val teammateX: Float = 0.24f,
    val teammateY: Float = 0.20f,
)

data class ShotSolution(
    val actionLabel: String,       // "Sút xoáy góc xa" / "Sút căng góc gần" / "Chuyền chọc khe"
    val recommendPass: Boolean,
    val targetX: Float,
    val targetY: Float,
    val powerPercent: Int,         // 40..100
    val curveAmount: Float,        // -1f (trái) .. +1f (phải)
    val expectedSuccessPct: Int,   // 0..99 (xG / pass completion)
    val angleDeg: Int,
    val explanation: String,
    val blockerWarning: Boolean,
)

data class OptimalAdvice(
    val priorityLabel: String,
    val primaryAction: String,
    val secondaryAction: String,
    val riskLevel: String,
    val injuryRiskPct: Int,
    val growthScorePct: Int,
    val reasons: List<String>,
)

object FootballLegacyOptimizer {

    /**
     * Computes optimal slingshot trajectory for Football Legacy match-day moments.
     * Goal spans x = 0.30..0.70 at y = 0.08.
     */
    fun solvePitchMoment(scenario: PitchScenario, state: PlayerCareerState): ShotSolution {
        val goalY = 0.08f
        val leftCornerX = 0.34f
        val rightCornerX = 0.66f

        val leftKeeperGap = abs(scenario.keeperX - leftCornerX)
        val rightKeeperGap = abs(scenario.keeperX - rightCornerX)

        val leftBlocked = isLineBlocked(
            scenario.ballX, scenario.ballY, leftCornerX, goalY,
            scenario.defender1X, scenario.defender1Y,
        ) || isLineBlocked(
            scenario.ballX, scenario.ballY, leftCornerX, goalY,
            scenario.defender2X, scenario.defender2Y,
        )
        val rightBlocked = isLineBlocked(
            scenario.ballX, scenario.ballY, rightCornerX, goalY,
            scenario.defender1X, scenario.defender1Y,
        ) || isLineBlocked(
            scenario.ballX, scenario.ballY, rightCornerX, goalY,
            scenario.defender2X, scenario.defender2Y,
        )

        val passBlocked = isLineBlocked(
            scenario.ballX, scenario.ballY, scenario.teammateX, scenario.teammateY,
            scenario.defender1X, scenario.defender1Y,
        ) || isLineBlocked(
            scenario.ballX, scenario.ballY, scenario.teammateX, scenario.teammateY,
            scenario.defender2X, scenario.defender2Y,
        )

        val chooseRight = when {
            leftBlocked && !rightBlocked -> true
            rightBlocked && !leftBlocked -> false
            else -> rightKeeperGap >= leftKeeperGap
        }
        val shotTargetX = if (chooseRight) rightCornerX else leftCornerX
        val shotBlocked = if (chooseRight) rightBlocked else leftBlocked
        val shotDist = hypot(shotTargetX - scenario.ballX, goalY - scenario.ballY)

        // Score shot vs pass probability
        val formBonus = (state.form - 50) * 0.16f
        val fatiguePenalty = if (state.energy < 35) 14f else if (state.energy < 55) 6f else 0f
        var shotProb = 78f - shotDist * 56f + (if (chooseRight) rightKeeperGap else leftKeeperGap) * 48f + formBonus - fatiguePenalty
        if (shotBlocked) shotProb -= 22f
        if (scenario.ballY > 0.56f) shotProb -= 14f

        val teammateGoalDist = hypot(0.50f - scenario.teammateX, goalY - scenario.teammateY)
        var passProb = 84f - teammateGoalDist * 30f + formBonus * 0.5f - (if (passBlocked) 34f else 0f)
        if (state.position == FootballPosition.CAM || state.position == FootballPosition.CM) passProb += 8f
        if (state.scoreDiff > 0 && state.matchMinute >= 78) passProb += 10f

        val recommendPass = passProb > shotProb && !passBlocked
        val targetX = if (recommendPass) scenario.teammateX else shotTargetX
        val targetY = if (recommendPass) scenario.teammateY else goalY

        // Slingshot curve: bend opposite the closest defender/keeper
        val curveAmount = if (recommendPass) {
            if (scenario.defender1X < scenario.ballX) 0.45f else -0.45f
        } else {
            val keeperSide = if (scenario.keeperX >= shotTargetX) -1f else 1f
            val baseCurve = if (shotBlocked) 0.82f else 0.42f
            (baseCurve * keeperSide).coerceIn(-0.95f, 0.95f)
        }

        val sit = state.situation
        val power = if (recommendPass && sit != MatchSituationType.PENALTY && sit != MatchSituationType.FREE_KICK && sit != MatchSituationType.OPEN_PLAY_SHOT) {
            (46 + hypot(targetX - scenario.ballX, targetY - scenario.ballY) * 58).toInt().coerceIn(45, 78)
        } else {
            val raw = when (sit) {
                MatchSituationType.AUTO_MIXED -> 72 + shotDist * 40f
                MatchSituationType.OPEN_PLAY_SHOT -> 80 + shotDist * 28f
                MatchSituationType.PENALTY -> 76 + abs(shotTargetX - 0.5f) * 85f
                MatchSituationType.FREE_KICK -> 66 + shotDist * 42f
                MatchSituationType.VOLLEY -> 62 + shotDist * 48f
                MatchSituationType.DRIBBLE -> 46 + (if (shotBlocked) 12f else 4f)
            }
            (raw + (if (state.energy < 40) 6 else 0)).toInt().coerceIn(sit.basePowerMin, sit.basePowerMax)
        }

        val dx = targetX - scenario.ballX
        val dy = scenario.ballY - targetY // positive upfield
        val angleDeg = (atan2(dx.toDouble(), max(0.01f, dy).toDouble()) * 180.0 / PI).toInt()

        val effectivePass = recommendPass && sit != MatchSituationType.PENALTY && sit != MatchSituationType.FREE_KICK && sit != MatchSituationType.OPEN_PLAY_SHOT
        val label = when {
            sit == MatchSituationType.OPEN_PLAY_SHOT -> if (chooseRight) "Sút chính diện căng góc phải" else "Sút chính diện căng góc trái"
            sit == MatchSituationType.PENALTY -> if (chooseRight) "Penalty góc cao phải (tránh tay thủ môn)" else "Penalty góc cao trái (tránh tay thủ môn)"
            sit == MatchSituationType.FREE_KICK -> if (chooseRight) "Sút phạt xoáy qua hàng rào sang phải" else "Sút phạt xoáy qua hàng rào sang trái"
            sit == MatchSituationType.VOLLEY -> "Vô lê mu chính diện góc ${if (chooseRight) "phải" else "trái"}"
            sit == MatchSituationType.DRIBBLE -> if (effectivePass) "Chọc khe sau nhịp rê bóng" else "Rê cắt vào khoảng trống góc ${if (chooseRight) "phải" else "trái"}"
            effectivePass -> "Chuyền chọc khe cho đồng đội"
            shotBlocked && chooseRight -> "Sút xoáy vòng phải góc xa"
            shotBlocked && !chooseRight -> "Sút xoáy vòng trái góc xa"
            chooseRight -> "Sút căng góc phải"
            else -> "Sút căng góc trái"
        }

        val explanation = when {
            sit == MatchSituationType.OPEN_PLAY_SHOT -> "Dứt điểm trực diện $power% lực về góc ${if (chooseRight) "phải" else "trái"} — giữ xoáy gọn tránh bóng bay chệch cột."
            sit == MatchSituationType.PENALTY -> "Thủ môn đang lệch nhẹ. Giữ lực $power%, góc ${angleDeg}° hướng mép lưới trong để tối ưu tỷ lệ thành bàn."
            sit == MatchSituationType.FREE_KICK -> "Kéo ngược tạo xoáy ${(curveAmount * 100).toInt()}% vòng qua rào chắn hậu vệ, thả ở $power% lực."
            sit == MatchSituationType.VOLLEY -> "Canh nhịp bóng rơi trước khi vuốt $power% lực về góc ${if (chooseRight) "phải" else "trái"} — giảm độ xoáy tránh vọt xà."
            sit == MatchSituationType.DRIBBLE -> if (effectivePass) "Hậu vệ đã bị hút theo. Tung đường chuyền mở ra cơ hội xG cao hơn." else "Đẩy nhẹ hướng ${angleDeg}° lực $power% để loại bỏ hậu vệ gần nhất."
            effectivePass -> "Đường chuyền thoáng hơn cú sút (${passProb.toInt()}% vs ${shotProb.toInt()}%). Vuốt nhẹ $power% lực kèm xoáy tránh hậu vệ."
            shotBlocked -> "Hậu vệ che góc sút thẳng. Kéo ngược góc ${angleDeg}°, lực $power% và bẻ xoáy để vượt rào."
            state.energy < 35 -> "Thể lực thấp (${state.energy}%) giảm độ chuẩn xác. Ưu tiên đặt lòng an toàn vào góc trống."
            else -> "Thủ môn lệch về phía đối diện. Dứt điểm góc ${if (chooseRight) "phải" else "trái"} với $power% lực."
        }

        return ShotSolution(
            actionLabel = label,
            recommendPass = effectivePass,
            targetX = targetX,
            targetY = targetY,
            powerPercent = power,
            curveAmount = if (sit == MatchSituationType.PENALTY || sit == MatchSituationType.OPEN_PLAY_SHOT || sit == MatchSituationType.VOLLEY) {
                curveAmount * 0.42f
            } else {
                curveAmount
            },
            expectedSuccessPct = (if (effectivePass) passProb else shotProb).toInt().coerceIn(18, 96),
            angleDeg = angleDeg,
            explanation = explanation,
            blockerWarning = if (effectivePass) passBlocked else shotBlocked,
        )
    }

    fun evaluateCareerWeek(state: PlayerCareerState): OptimalAdvice {
        val injuryRisk = (
            (100 - state.energy) * 0.45f +
                (100 - state.health) * 0.55f +
                (if (state.age >= 30) 10f else 0f)
            ).toInt().coerceIn(2, 95)

        val growthScore = (
            state.form * 0.35f +
                state.energy * 0.30f +
                state.morale * 0.25f +
                (if (state.age <= 23) 14f else if (state.age <= 27) 6f else -4f)
            ).toInt().coerceIn(10, 99)

        val reasons = mutableListOf<String>()
        return when {
            state.health < 55 -> {
                reasons += "Sức khỏe thấp (${state.health}%) — tiếp tục tập nặng sẽ tụt chỉ số OVR dài hạn."
                reasons += "Ưu tiên hồi phục để giữ đỉnh cao phong độ trong các trận then chốt."
                OptimalAdvice(
                    priorityLabel = "ƯU TIÊN CAO NHẤT • Y TẾ",
                    primaryAction = "Kiểm tra y tế & Nghỉ hoàn toàn",
                    secondaryAction = "Tránh tham gia buổi tập Gym hoặc sự kiện tốn sức",
                    riskLevel = "Nguy hiểm",
                    injuryRiskPct = injuryRisk,
                    growthScorePct = growthScore,
                    reasons = reasons,
                )
            }
            state.energy < 35 -> {
                reasons += "Năng lượng dưới ngưỡng an toàn (35%). Nguy cơ chấn thương hiện tại: $injuryRisk%."
                reasons += "Một lượt nghỉ sẽ giúp khôi phục lực sút & độ chuẩn xác trong tình huống quyết định."
                OptimalAdvice(
                    priorityLabel = "CẢNH BÁO MỆT MỎI",
                    primaryAction = "Nghỉ ngơi hồi phục thể lực",
                    secondaryAction = "Chỉ ra sân khi HL viên ép hoặc trận chung kết",
                    riskLevel = "Cao",
                    injuryRiskPct = injuryRisk,
                    growthScorePct = growthScore,
                    reasons = reasons,
                )
            }
            state.morale < 45 -> {
                reasons += "Tinh thần thấp (${state.morale}%) làm giảm hiệu suất ghi bàn và điểm phong độ."
                reasons += "Chọn hoạt động gia đình/đồng đội hoặc trả lời họp báo tích cực."
                OptimalAdvice(
                    priorityLabel = "TỐI ƯU TINH THẦN",
                    primaryAction = "Gặp gỡ đồng đội / Nghỉ giải lao nhẹ",
                    secondaryAction = "Tránh phát biểu gây tranh cãi với truyền thông",
                    riskLevel = "Trung bình",
                    injuryRiskPct = injuryRisk,
                    growthScorePct = growthScore,
                    reasons = reasons,
                )
            }
            state.form >= 75 && state.energy >= 65 -> {
                val drill = when (state.position) {
                    FootballPosition.ST -> "Tập Dứt điểm & Penalty xoáy góc"
                    FootballPosition.CAM, FootballPosition.CM -> "Tập Chuyền dài & Nhãn quan chiến thuật"
                    FootballPosition.WINGER -> "Tập Tốc độ & Rê dắt cắt trong"
                    FootballPosition.CB -> "Tập Thể lực Gym & Kèm người"
                }
                reasons += "Đang vào điểm rơi vàng: Form ${state.form}% + Năng lượng ${state.energy}%."
                reasons += "Tận dụng tuổi ${state.age} để đẩy nhanh tốc độ tăng OVR."
                OptimalAdvice(
                    priorityLabel = "ĐỈNH CAO • TĂNG TỐC OVR",
                    primaryAction = drill,
                    secondaryAction = "Kết hợp học hỏi đàn anh (Mentorship) để lấy trait hiếm",
                    riskLevel = "Thấp",
                    injuryRiskPct = injuryRisk,
                    growthScorePct = min(99, growthScore + 8),
                    reasons = reasons,
                )
            }
            else -> {
                reasons += "Trạng thái cân bằng — đủ thể lực để duy trì nhịp tập luyện đều đặn."
                reasons += "Luôn giữ năng lượng trên 45% trước ngày thi đấu."
                OptimalAdvice(
                    priorityLabel = "DUY TRÌ NHỊP PHÁT TRIỂN",
                    primaryAction = "Tập luyện cùng đội (Team Training)",
                    secondaryAction = "Canh thời điểm hồi năng lượng trước các trận derby",
                    riskLevel = "Thấp",
                    injuryRiskPct = injuryRisk,
                    growthScorePct = growthScore,
                    reasons = reasons,
                )
            }
        }
    }

    fun evaluateContractAndMedia(state: PlayerCareerState): OptimalAdvice {
        val reasons = mutableListOf<String>()
        val action: String
        val secondary: String
        val label: String

        val weakestRel = listOf(
            "HLV" to state.coachTrust,
            "Đồng đội" to state.teammateBond,
            "Truyền thông" to state.mediaRating,
            "Người đại diện" to state.agentBond,
            "Người hâm mộ" to state.fanLove,
        ).minByOrNull { it.second }

        when {
            weakestRel != null && weakestRel.second < 45 -> {
                label = "CẦN CẢI THIỆN QUAN HỆ • ${weakestRel.first.uppercase()}"
                action = when (weakestRel.first) {
                    "HLV" -> "Tuân thủ chiến thuật, tập chăm & tránh cãi lệnh HLV"
                    "Đồng đội" -> "Chuyền đồng đội nhiều hơn & tham gia hoạt động tập thể"
                    "Truyền thông" -> "Họp báo lịch sự, tránh phát biểu gây sốc"
                    "Người đại diện" -> "Lắng nghe tư vấn hợp đồng hoặc nâng cấp đại diện"
                    else -> "Giao lưu cổ động viên & cống hiến ở các trận derby"
                }
                secondary = "Mối quan hệ \"${weakestRel.first}\" đang ở mức ${weakestRel.second}% — dễ ảnh hưởng suất đá chính, gọi ĐTQG và danh hiệu cá nhân."
                reasons += "Trong Football Legacy, sự cân bằng giữa 5 nhóm quan hệ giúp mở khóa hợp đồng CLB lớn và Cúp châu lục."
                reasons += if (state.morale < 65) "Cân nhắc mua thú cưng / nhà vừa túi tiền để tăng tinh thần bền vững." else "Chưa cần chi tiêu xa xỉ (siêu xe) lúc này, giữ tiền nâng cấp cuộc sống."
            }
            state.contractYearsLeft <= 1 && state.form >= 72 -> {
                label = "CƠ HỘI CHUYỂN NHƯỢNG VÀNG"
                action = "Đàm phán CLB thuộc 1.600+ đội có suất đá chính & đá cúp châu lục"
                secondary = "Tối ưu thanh xanh đàm phán qua Người đại diện (${state.agentBond}%) để tối đa lương + thưởng danh hiệu."
                reasons += "Còn ≤1 năm hợp đồng trong khi phong độ cao (${state.form}%) — đòn bẩy đàm phán tốt nhất."
                reasons += "Cân nhắc CLB cho suất đá chính để đua kỷ lục bàn thắng & giải thưởng cá nhân đến tuổi 40."
            }
            !state.hasStarterPromise && state.age <= 24 -> {
                label = "THIẾU THỜI LƯỢNG RA SÂN"
                action = "Nhờ người đại diện xin cho mượn (Loan) hoặc sang đội hạng vừa"
                secondary = "Ngồi dự bị ở tuổi ${state.age} làm chững đà tăng chỉ số và cơ hội lên ĐTQG"
                reasons += "Cầu thủ trẻ cần số phút thi đấu thực tế thay vì lương cao trên băng ghế dự bị."
            }
            else -> {
                label = "TỐI ƯU ĐỜI SỐNG & TÀI SẢN"
                action = "Duy trì lịch sinh hoạt cân bằng: ưu tiên Nhà/Thú cưng tăng hạnh phúc"
                secondary = "Hạn chế mua sắm vượt thu nhập; chỉ sắm siêu xe khi lương ổn định sau chuyển nhượng lớn."
                reasons += "Cả 5 nhóm quan hệ đều ổn (thấp nhất: ${weakestRel?.first ?: "—"} ${weakestRel?.second ?: 0}%)."
                reasons += "Giữ hình ảnh tốt để thu hút lời mời từ tuyển quốc gia và bảo toàn phong độ đến giải nghệ (~40 tuổi)."
            }
        }

        return OptimalAdvice(
            priorityLabel = label,
            primaryAction = action,
            secondaryAction = secondary,
            riskLevel = if (state.contractYearsLeft == 0) "Cần xử lý ngay" else "Tối ưu",
            injuryRiskPct = (100 - state.health).coerceIn(5, 80),
            growthScorePct = ((state.form + state.morale) / 2).coerceIn(20, 99),
            reasons = reasons,
        )
    }

    private fun isLineBlocked(
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        px: Float, py: Float,
        blockerRadius: Float = 0.068f,
    ): Boolean {
        val dx = x2 - x1
        val dy = y2 - y1
        val lenSq = dx * dx + dy * dy
        if (lenSq < 0.0001f) return false
        val t = (((px - x1) * dx + (py - y1) * dy) / lenSq).coerceIn(0.08f, 0.94f)
        val cx = x1 + t * dx
        val cy = y1 + t * dy
        return hypot(px - cx, py - cy) <= blockerRadius
    }

    fun buildFootballLegacyPreset(presetId: String): GameBlueprint {
        return when (presetId) {
            "zero_injury" -> GameBlueprint(
                title = "Football Legacy: Giữ thể lực & Bền bỉ",
                sourceSummary = "Chiến lược tối ưu tránh chấn thương, quản lý Energy/Health và chuyền an toàn khi dẫn bàn.",
                videoDurationMs = 0L,
                genre = GameGenre.COLLECTION_RUSH.name,
                objective = "Duy trì Energy > 50%, Health > 70% và tối đa hóa số trận ra sân mùa giải.",
                winCondition = "Đạt điểm phong độ cao không dính chấn thương",
                loseCondition = "Cạn Energy/Health dẫn đến nghỉ dài hạn",
                difficulty = Difficulty.EASY.name,
                themePrimaryHex = "#2EE59D",
                themeAccentHex = "#FFB300",
                themeHazardHex = "#FF5252",
                playerSpeed = 1.15,
                enemySpeed = 0.85,
                spawnRate = 0.95,
                sensorRadius = 0.34,
                botReactionMs = 70L,
                gravityEnabled = false,
                hasProjectiles = false,
                rules = listOf(
                    AutomationRule("fl_hp_shield", "Khi Health/Energy < 45% → Bật khiên / Nghỉ", RuleTrigger.HP_LOW.name, 0.45, RuleAction.SHIELD.name, 100L, 600L, true, "Bảo vệ cơ thể khỏi chấn thương nặng trong Football Legacy"),
                    AutomationRule("fl_dodge_early", "Phát hiện áp sát sớm → Né tránh", RuleTrigger.ENEMY_NEAR.name, 0.30, RuleAction.DODGE.name, 90L, 180L, true, "Giảm va chạm tốn thể lực"),
                    AutomationRule("fl_collect_orb", "Thấy cơ hội an toàn → Thu thập điểm Form", RuleTrigger.ITEM_VISIBLE.name, 0.65, RuleAction.COLLECT.name, 70L, 150L, true, "Ưu tiên tích lũy điểm đều đặn"),
                    AutomationRule("fl_dash_lane", "Bị chặn đường → Lướt đổi hướng", RuleTrigger.LANE_BLOCKED.name, 0.25, RuleAction.DASH.name, 80L, 420L, true, "Thoát pressing nhanh"),
                ),
                visualElements = listOf(
                    VisualElement("Cầu thủ chính", ElementCategory.PLAYER.name, "#2EE59D", 0.95, 0L, "Đại diện trạng thái thể lực & vị trí"),
                    VisualElement("Hậu vệ áp sát", ElementCategory.ENEMY.name, "#FF5252", 0.92, 0L, "Nguy cơ mất bóng / chấn thương"),
                    VisualElement("Điểm Form / Hồi phục", ElementCategory.POWERUP.name, "#FFB300", 0.90, 0L, "Cơ hội giữ nhịp phong độ"),
                ),
                detectedActions = listOf(
                    DetectedAction("REST_PROTECT", "Energy < 45%", ActionFrequency.HIGH.name, 0L, "Giữ thể lực cho trận derby"),
                    DetectedAction("SAFE_PASS", "Dẫn bàn cuối trận", ActionFrequency.MEDIUM.name, 0L, "Giảm rủi ro mất bóng"),
                ),
                lastTestMode = TestMode.AUTO_BOT.name,
            )
            else -> GameBlueprint(
                title = "Football Legacy: Săn bàn Tiền đạo (ST)",
                sourceSummary = "Tự động tối ưu tình huống bóng quyết định: sút xoáy góc xa, chọc khe khi bị che, lướt thoát kèm người.",
                videoDurationMs = 0L,
                genre = GameGenre.ARENA_SHOOTER.name,
                objective = "Ghi bàn tối đa từ các tình huống quyết định với xG cao nhất và giữ thể lực ổn định.",
                winCondition = "Đạt 500 điểm phong độ / ghi hat-trick",
                loseCondition = "Mất hết thể lực (0%)",
                difficulty = Difficulty.MEDIUM.name,
                themePrimaryHex = "#00E5FF",
                themeAccentHex = "#FFB300",
                themeHazardHex = "#FF5252",
                playerSpeed = 1.35,
                enemySpeed = 1.05,
                spawnRate = 1.15,
                sensorRadius = 0.30,
                botReactionMs = 60L,
                gravityEnabled = false,
                hasProjectiles = true,
                rules = listOf(
                    AutomationRule("fl_low_hp", "Khi thể lực < 40% → Hồi phục / Bảo vệ", RuleTrigger.HP_LOW.name, 0.40, RuleAction.SHIELD.name, 100L, 700L, true, "Tránh chấn thương và sút hụt do kiệt sức"),
                    AutomationRule("fl_shoot_open", "Khoảng trống mở → Dứt điểm xoáy", RuleTrigger.ENEMY_NEAR.name, 0.48, RuleAction.SHOOT.name, 95L, 260L, true, "Tận dụng nhịp sút nhanh khi thủ môn lệch góc"),
                    AutomationRule("fl_dodge_tackle", "Hậu vệ áp sát gần → Né / Đổi góc", RuleTrigger.LANE_BLOCKED.name, 0.24, RuleAction.DODGE.name, 88L, 180L, true, "Tránh bị xoạc bóng trực diện"),
                    AutomationRule("fl_dash_break", "Pha phản công nhanh → Bứt tốc", RuleTrigger.PROJECTILE_INCOMING.name, 0.26, RuleAction.DASH.name, 82L, 380L, true, "Vượt tuyến hậu vệ lấy góc sút"),
                    AutomationRule("fl_grab_assist", "Thấy cơ hội kiến tạo / bóng bật → Di chuyển tới", RuleTrigger.ITEM_VISIBLE.name, 0.72, RuleAction.MOVE_TO_TARGET.name, 70L, 150L, true, "Đón điểm rơi bóng 2 trong vòng cấm"),
                ),
                visualElements = listOf(
                    VisualElement("Tiền đạo ST", ElementCategory.PLAYER.name, "#00E5FF", 0.96, 0L, "Cầu thủ cầm bóng trong vòng cấm"),
                    VisualElement("Hậu vệ / Thủ môn", ElementCategory.ENEMY.name, "#FF5252", 0.93, 0L, "Vật cản cần sút xoáy hoặc né"),
                    VisualElement("Khoảng trống xG cao", ElementCategory.COLLECTIBLE.name, "#FFB300", 0.89, 0L, "Vị trí sút hoặc đường chuyền chọc khe"),
                ),
                detectedActions = listOf(
                    DetectedAction("FINESSE_SHOT", "Thủ môn lệch góc", ActionFrequency.HIGH.name, 0L, "Kéo ngược lực 68–88% xoáy góc xa"),
                    DetectedAction("THROUGH_PASS", "Bị 2 hậu vệ che", ActionFrequency.MEDIUM.name, 0L, "Chuyền đồng đội trống góc"),
                    DetectedAction("RECOVER_ENERGY", "Energy < 40%", ActionFrequency.LOW.name, 0L, "Nghỉ tuần hoặc đá giữ sức"),
                ),
                lastTestMode = TestMode.AUTO_BOT.name,
            )
        }
    }
}
