package com.example.autoplay

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

enum class ShotDistanceBand(val labelVi: String, val rangeMetersVi: String) {
    CLOSE_BOX("Trong vòng cấm", "< 11m"),
    MID_BOX("Rìa 11m – 16m50", "11–17m"),
    EDGE_ARC("Vòng cung 16m50", "17–24m"),
    DEEP_LONG("Tầm xa ngoài cấm", "> 24m"),
}

enum class ComboActionType(val labelVi: String, val shortBadge: String, val isPassAction: Boolean = false) {
    DRIBBLE_EVADE_LEFT("Rê né sang trái → Mở góc sút xa", "RÊ TRÁI"),
    DRIBBLE_EVADE_RIGHT("Rê né sang phải → Mở góc sút xa", "RÊ PHẢI"),
    SMART_PASS_ASSIST("Chuyền phối hợp (Giữ phòng thay đồ)", "CHUYỀN ĐĐ", isPassAction = true),
    CLOSE_PLACED_FINISH("Đặt lòng lạnh lùng góc xa", "ĐẶT LÒNG"),
    CLOSE_CORNER_FINISH("Cứa lòng / Vô lê rìa vòng cấm", "GÓC XA"),
    LONG_SHOT_FINESSE("Sút xa cứa lòng góc chữ A", "CỨA XA"),
    LONG_SHOT_POWER("Nã đại bác sút xa uy lực", "ĐẠI BÁC"),
}

data class BalanceSnapshot(
    val shotsTaken: Int = 0,
    val passesMade: Int = 0,
    val consecutiveShots: Int = 0,
    val targetPassPercent: Int = 38,
) {
    val totalActions: Int get() = shotsTaken + passesMade
    val passPercent: Int
        get() = if (totalActions == 0) targetPassPercent else ((passesMade * 100f) / totalActions).roundToInt().coerceIn(0, 100)
    val shootPercent: Int get() = (100 - passPercent).coerceIn(0, 100)

    val lockerRoomStatusVi: String
        get() = when {
            totalActions == 0 -> "Cân bằng (sẵn sàng)"
            consecutiveShots >= 4 -> "Báo động ích kỷ → bắt buộc chuyền"
            consecutiveShots == 3 -> "Hơi ích kỷ → ưu tiên chuyền"
            passPercent < targetPassPercent - 12 -> "Thiếu chuyền → cần phối hợp"
            passPercent in (targetPassPercent - 12)..(targetPassPercent + 18) -> "Rất hài hòa (+Phòng thay đồ)"
            else -> "Đồng đội tin tưởng cao"
        }

    val needsPassToProtectLockerRoom: Boolean
        get() = consecutiveShots >= 3 || (totalActions >= 3 && passPercent < targetPassPercent - 12)
}

data class ComboShotPlan(
    val action: ComboActionType,
    val distanceBand: ShotDistanceBand,
    val distanceMeters: Int,
    val shouldDribbleFirst: Boolean,
    val shouldPassInstead: Boolean,
    val targetX: Float,           // normalized goal corner, dribble pocket, OR teammate pass target
    val targetY: Float,
    val followUpShotX: Float,     // preview corner after dribbling/passing or exact shot target
    val followUpShotY: Float,
    val curveControlX: Float,     // normalized Bezier control point for radar visualization
    val curveControlY: Float,
    val aimOffsetRefX: Int,       // 720p pullback X offset
    val pullDownRefY: Float,      // 720p pullback Y distance
    val curveRefPx: Float,        // 720p center giant-ball spin swipe
    val powerPercent: Int,
    val spinPercent: Int,         // -95..+95
    val swipeDurationMs: Long,
    val needsSpinSwipe: Boolean,
    val spectacleScore: Int,      // 0..99 beauty / top-bins index
    val xGPercent: Int,           // 0..99 estimated scoring probability
    val lockerRoomImpact: Int,    // -8..+6 estimated dressing room morale change
    val cornerLabelVi: String,
    val reasonVi: String,
)

/**
 * Tactical planner combining:
 * 1) Detected Ball, Opponents, Goalkeeper, and Goal Frame
 * 2) Distance-adaptive shot selection (placed finish, box finesse/volley, top-bins banana curve, power rocket)
 * 3) Optimal Pass-vs-Shoot balance to protect locker room chemistry (teammate bond & coach trust)
 */
object FieldTacticalPlanner {

    fun planFromEntities(
        entities: FieldEntities,
        profile: LifeProfile,
        config: AutoPlayConfig,
        isYellowDribbleSignal: Boolean = false,
        lastCornerWasRight: Boolean? = null,
        balance: BalanceSnapshot = BalanceSnapshot(targetPassPercent = config.passShareTargetPercent),
    ): ComboShotPlan {
        val goal = entities.goal
        val gk = entities.goalkeeper
        val ball = entities.ball
        val opponents = entities.opponents

        val distMeters = (entities.ballToGoalDist * 46f).roundToInt().coerceIn(7, 36)
        val distanceBand = when {
            distMeters < 11 -> ShotDistanceBand.CLOSE_BOX
            distMeters < 17 -> ShotDistanceBand.MID_BOX
            distMeters <= 24 -> ShotDistanceBand.EDGE_ARC
            else -> ShotDistanceBand.DEEP_LONG
        }

        val leftCornerX = (goal.leftX + goal.width * 0.14f).coerceIn(0.16f, 0.45f)
        val rightCornerX = (goal.rightX - goal.width * 0.14f).coerceIn(0.55f, 0.84f)
        val topBinsY = (goal.topY + goal.height * 0.24f).coerceIn(0.10f, 0.30f)
        val lowCornerY = (goal.bottomY - goal.height * 0.16f).coerceIn(goal.topY + 0.03f, goal.bottomY)

        val gkLeftSpace = ((gk.x - goal.leftX) / goal.width).coerceIn(0f, 1f)
        val gkRightSpace = ((goal.rightX - gk.x) / goal.width).coerceIn(0f, 1f)

        val leftLaneValue = gkLeftSpace * 100f - (if (entities.leftLaneBlocked) 34f else 0f)
        val rightLaneValue = gkRightSpace * 100f - (if (entities.rightLaneBlocked) 34f else 0f)

        val preferRight = when {
            rightLaneValue - leftLaneValue >= 6f -> true
            leftLaneValue - rightLaneValue >= 6f -> false
            lastCornerWasRight != null && config.alternateCorners -> !lastCornerWasRight
            else -> ball.x < goal.centerX
        }
        val shotTargetX = if (preferRight) rightCornerX else leftCornerX
        val laneHasNearbyOpp = (preferRight && entities.rightLaneBlocked) || (!preferRight && entities.leftLaneBlocked)
        val openSpaceBonus = ((if (preferRight) gkRightSpace else gkLeftSpace) * 32f).toInt()
        val estXg = (44 + openSpaceBonus - (if (laneHasNearbyOpp) 16 else 0) + (if (distanceBand == ShotDistanceBand.CLOSE_BOX) 24 else if (distanceBand == ShotDistanceBand.MID_BOX) 12 else if (distanceBand == ShotDistanceBand.DEEP_LONG) -10 else 0)).coerceIn(18, 94)

        val blockingThreatAhead = opponents.firstOrNull { opp ->
            opp.y < ball.y && opp.y > goal.bottomY && opp.distanceToBall < 0.22f
        }
        val bothLanesBlocked = entities.leftLaneBlocked && entities.rightLaneBlocked
        val nearestOpp = opponents.minByOrNull { it.distanceToBall }

        val fatigueTrim = when {
            profile.health < 50 || profile.energy < 25 -> -8
            profile.energy < 40 -> -4
            profile.form >= 80 -> 3
            else -> 0
        }

        // --- PASS-VS-SHOOT LOCKER ROOM BALANCE CHECK ---
        val teammateBondLow = profile.teammateBond < 60
        val lowProbLongRange = distanceBand == ShotDistanceBand.DEEP_LONG && laneHasNearbyOpp && estXg < 38
        val shouldPassForBalance = config.balancePassShootEnabled && estXg < 78 && (
            balance.consecutiveShots >= 4 ||
                (balance.needsPassToProtectLockerRoom && !isYellowDribbleSignal) ||
                (teammateBondLow && (balance.consecutiveShots >= 2 || lowProbLongRange)) ||
                (isYellowDribbleSignal && balance.passPercent < config.passShareTargetPercent) ||
                (lowProbLongRange && balance.passPercent <= config.passShareTargetPercent + 4)
            )

        if (shouldPassForBalance) {
            // Find cleanest open teammate lane (opposite crowded side, advancing closer to box)
            val leftPocketX = (ball.x - 0.24f).coerceIn(0.16f, 0.42f)
            val rightPocketX = (ball.x + 0.24f).coerceIn(0.58f, 0.84f)
            val passY = (ball.y - 0.14f).coerceIn(goal.bottomY + 0.16f, 0.64f)

            val leftCrowd = opponents.sumOf { opp -> max(0f, 0.30f - hypot(opp.x - leftPocketX, opp.y - passY)).toDouble() }.toFloat()
            val rightCrowd = opponents.sumOf { opp -> max(0f, 0.30f - hypot(opp.x - rightPocketX, opp.y - passY)).toDouble() }.toFloat()
            val passRight = if (abs(rightCrowd - leftCrowd) > 0.02f) rightCrowd < leftCrowd else preferRight
            val teammateX = if (passRight) rightPocketX else leftPocketX
            val passPower = (56 + fatigueTrim).coerceIn(46, 68)
            val pullDownY = 88f * (passPower / 60f).coerceIn(0.8f, 1.15f)
            val aimRefX = if (passRight) 28 else -28

            val reason = buildString {
                append("Cân bằng Chuyền/Sút (${balance.passPercent}%/${balance.shootPercent}%) • ")
                when {
                    balance.consecutiveShots >= 3 -> append("đã sút ${balance.consecutiveShots} lần liên tiếp → ")
                    teammateBondLow -> append("điểm đồng đội thấp (${profile.teammateBond}%) → ")
                    lowProbLongRange -> append("xG xa thấp ($estXg%) bị chắn → ")
                }
                append("chuyền thoáng sang ${if (passRight) "phải" else "trái"} giữ hòa khí phòng thay đồ")
            }

            return ComboShotPlan(
                action = ComboActionType.SMART_PASS_ASSIST,
                distanceBand = distanceBand,
                distanceMeters = distMeters,
                shouldDribbleFirst = false,
                shouldPassInstead = true,
                targetX = teammateX,
                targetY = passY,
                followUpShotX = if (passRight) rightCornerX else leftCornerX,
                followUpShotY = topBinsY,
                curveControlX = (ball.x + teammateX) * 0.5f,
                curveControlY = (ball.y + passY) * 0.5f,
                aimOffsetRefX = aimRefX,
                pullDownRefY = pullDownY,
                curveRefPx = 0f,
                powerPercent = passPower,
                spinPercent = if (passRight) 18 else -18,
                swipeDurationMs = 310L,
                needsSpinSwipe = false,
                spectacleScore = 82,
                xGPercent = (estXg + 14).coerceAtMost(88),
                lockerRoomImpact = +4,
                cornerLabelVi = if (passRight) "đồng đội phải" else "đồng đội trái",
                reasonVi = reason,
            )
        }

        // --- DRIBBLE EVASION WHEN DEFENDER BLOCKS LANE ---
        val shouldDribble = config.autoDribbleLongShotCombo && (
            isYellowDribbleSignal ||
                bothLanesBlocked ||
                (blockingThreatAhead != null && blockingThreatAhead.distanceToBall < 0.165f)
            )

        if (shouldDribble) {
            val leftPocketX = (ball.x - 0.19f).coerceIn(0.18f, 0.44f)
            val rightPocketX = (ball.x + 0.19f).coerceIn(0.56f, 0.82f)
            val pocketY = (ball.y - 0.11f).coerceIn(goal.bottomY + 0.16f, 0.72f)

            val leftThreatScore = opponents.sumOf { opp ->
                max(0f, 0.30f - hypot(opp.x - leftPocketX, opp.y - pocketY)).toDouble()
            }.toFloat()
            val rightThreatScore = opponents.sumOf { opp ->
                max(0f, 0.30f - hypot(opp.x - rightPocketX, opp.y - pocketY)).toDouble()
            }.toFloat()

            val evadeRight = when {
                rightThreatScore < leftThreatScore - 0.04f -> true
                leftThreatScore < rightThreatScore - 0.04f -> false
                nearestOpp != null -> nearestOpp.x < ball.x
                else -> preferRight
            }

            val pocketX = if (evadeRight) rightPocketX else leftPocketX
            val action = if (evadeRight) ComboActionType.DRIBBLE_EVADE_RIGHT else ComboActionType.DRIBBLE_EVADE_LEFT
            val aimRefX = if (evadeRight) 32 else -32
            val dribblePower = (58 + fatigueTrim).coerceIn(48, 68)
            val pullDownY = 92f * (dribblePower / 60f).coerceIn(0.8f, 1.15f)
            val followCornerX = if (evadeRight) leftCornerX else rightCornerX
            val followCtrlX = ((pocketX + followCornerX) * 0.5f + if (evadeRight) 0.14f else -0.14f)
                .coerceIn(0.08f, 0.92f)

            val reason = buildString {
                if (isYellowDribbleSignal) append("Vòng vàng rê bóng • ")
                else if (bothLanesBlocked) append("2 hướng bị ${opponents.size} hậu vệ khóa • ")
                else append("Hậu vệ áp sát • ")
                append("Rê sang ${if (evadeRight) "phải" else "trái"} mở góc ${distanceBand.labelVi.lowercase()}")
            }

            return ComboShotPlan(
                action = action,
                distanceBand = distanceBand,
                distanceMeters = distMeters,
                shouldDribbleFirst = true,
                shouldPassInstead = false,
                targetX = pocketX,
                targetY = pocketY,
                followUpShotX = followCornerX,
                followUpShotY = topBinsY,
                curveControlX = followCtrlX,
                curveControlY = (pocketY + topBinsY) * 0.5f,
                aimOffsetRefX = aimRefX,
                pullDownRefY = pullDownY,
                curveRefPx = 0f,
                powerPercent = dribblePower,
                spinPercent = if (evadeRight) 35 else -35,
                swipeDurationMs = 340L,
                needsSpinSwipe = false,
                spectacleScore = 88,
                xGPercent = (estXg + 10).coerceAtMost(84),
                lockerRoomImpact = 0,
                cornerLabelVi = if (evadeRight) "thoát phải" else "thoát trái",
                reasonVi = reason,
            )
        }

        // --- DISTANCE-ADAPTIVE FINISHING & SPECTACULAR SHOT ---
        val offsetFromGoalCenter = abs(ball.x - goal.centerX)
        val action = if (config.autoDistanceShotStyle) {
            when (distanceBand) {
                ShotDistanceBand.CLOSE_BOX -> ComboActionType.CLOSE_PLACED_FINISH
                ShotDistanceBand.MID_BOX -> ComboActionType.CLOSE_CORNER_FINISH
                ShotDistanceBand.EDGE_ARC -> ComboActionType.LONG_SHOT_FINESSE
                ShotDistanceBand.DEEP_LONG -> if (laneHasNearbyOpp || offsetFromGoalCenter >= 0.12f) {
                    ComboActionType.LONG_SHOT_FINESSE
                } else {
                    ComboActionType.LONG_SHOT_POWER
                }
            }
        } else {
            when {
                entities.isLongShotRange && (laneHasNearbyOpp || config.enableSpinSwipe) -> ComboActionType.LONG_SHOT_FINESSE
                entities.isLongShotRange -> ComboActionType.LONG_SHOT_POWER
                else -> ComboActionType.CLOSE_CORNER_FINISH
            }
        }

        val shotTargetY = if (action == ComboActionType.CLOSE_PLACED_FINISH) lowCornerY else topBinsY
        val cornerVi = when {
            action == ComboActionType.CLOSE_PLACED_FINISH -> if (preferRight) "góc thấp phải" else "góc thấp trái"
            else -> if (preferRight) "góc phải chữ A" else "góc trái chữ A"
        }

        val basePower = when (action) {
            ComboActionType.CLOSE_PLACED_FINISH -> 68
            ComboActionType.CLOSE_CORNER_FINISH -> 77
            ComboActionType.LONG_SHOT_FINESSE -> 85 + ((distMeters - 17) / 4).coerceIn(0, 5)
            ComboActionType.LONG_SHOT_POWER -> 92 + ((distMeters - 24) / 3).coerceIn(0, 6)
            else -> config.powerPercent
        }
        val effectivePower = (basePower + fatigueTrim).coerceIn(60, 98)
        val pullDownRefY = 135f * (effectivePower / 85f).coerceIn(0.75f, 1.24f)

        val rawSpinMagnitude = when (action) {
            ComboActionType.CLOSE_PLACED_FINISH -> 30
            ComboActionType.CLOSE_CORNER_FINISH -> 54
            ComboActionType.LONG_SHOT_FINESSE -> if (laneHasNearbyOpp) 86 else 74
            ComboActionType.LONG_SHOT_POWER -> 28
            else -> abs(config.curvePercent)
        }
        val curveSign = if (preferRight) -1f else 1f
        val spinPercent = (rawSpinMagnitude * curveSign).toInt().coerceIn(-95, 95)
        val curveRefPx = (40f * (abs(spinPercent) / 55f).coerceIn(0.45f, 1.85f)) * curveSign

        val durationMs = when (action) {
            ComboActionType.CLOSE_PLACED_FINISH -> 270L
            ComboActionType.CLOSE_CORNER_FINISH -> 320L
            ComboActionType.LONG_SHOT_FINESSE -> 410L
            ComboActionType.LONG_SHOT_POWER -> 255L
            else -> 340L
        }

        val normalizedCornerDelta = ((shotTargetX - ball.x) * 62f).toInt()
        val aimOffsetRefX = normalizedCornerDelta.coerceIn(-36, 36).let {
            if (abs(it) < 12) (if (preferRight) 18 else -18) else it
        }

        val lateralBend = abs(spinPercent) / 100f * when (distanceBand) {
            ShotDistanceBand.CLOSE_BOX -> 0.08f
            ShotDistanceBand.MID_BOX -> 0.14f
            ShotDistanceBand.EDGE_ARC -> 0.24f
            ShotDistanceBand.DEEP_LONG -> 0.18f
        }
        val ctrlX = ((ball.x + shotTargetX) * 0.5f + (if (preferRight) 1f else -1f) * lateralBend)
            .coerceIn(0.08f, 0.92f)
        val ctrlY = (ball.y + shotTargetY) * 0.46f

        val spectacle = when (action) {
            ComboActionType.LONG_SHOT_FINESSE -> (84 + (abs(spinPercent) * 0.15f).toInt()).coerceIn(80, 99)
            ComboActionType.LONG_SHOT_POWER -> (82 + ((distMeters - 20) * 0.9f).toInt()).coerceIn(78, 97)
            ComboActionType.CLOSE_CORNER_FINISH -> 76
            ComboActionType.CLOSE_PLACED_FINISH -> 69
            else -> 75
        }
        val lockerImpact = when {
            balance.consecutiveShots >= 2 -> -3
            balance.passPercent < config.passShareTargetPercent - 8 -> -2
            estXg >= 65 -> +1
            else -> 0
        }

        val reason = buildString {
            append("${action.shortBadge} (~${distMeters}m • ${distanceBand.labelVi}) → $cornerVi")
            if (entities.goalkeeper.detected) {
                append(" (GK lệch ${if (gk.x < goal.centerX) "trái" else "phải"})")
            }
            if (laneHasNearbyOpp) append(" • Xoáy vòng qua hậu vệ")
            append(" • Lực $effectivePower% / Xoáy $spinPercent%")
        }

        return ComboShotPlan(
            action = action,
            distanceBand = distanceBand,
            distanceMeters = distMeters,
            shouldDribbleFirst = false,
            shouldPassInstead = false,
            targetX = shotTargetX,
            targetY = shotTargetY,
            followUpShotX = shotTargetX,
            followUpShotY = shotTargetY,
            curveControlX = ctrlX,
            curveControlY = ctrlY,
            aimOffsetRefX = aimOffsetRefX,
            pullDownRefY = pullDownRefY,
            curveRefPx = curveRefPx,
            powerPercent = effectivePower,
            spinPercent = spinPercent,
            swipeDurationMs = durationMs,
            needsSpinSwipe = config.enableSpinSwipe && action != ComboActionType.CLOSE_PLACED_FINISH,
            spectacleScore = spectacle,
            xGPercent = estXg,
            lockerRoomImpact = lockerImpact,
            cornerLabelVi = cornerVi,
            reasonVi = reason,
        )
    }
}
