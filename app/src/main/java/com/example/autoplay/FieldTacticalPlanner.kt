package com.example.autoplay

import com.example.football.ShotParams3D
import com.example.football.ShotPhysics3D
import com.example.football.ShotSimulationResult
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Single unified distance model covering every range continuously (7m–36m+)
 * instead of splitting shots into separate fixed bands.
 */
enum class ShotDistanceBand(val labelVi: String, val rangeMetersVi: String) {
    UNIFIED_ALL("Mọi cự ly (Hợp nhất)", "7–36m"),
}

enum class ComboActionType(val labelVi: String, val shortBadge: String, val isPassAction: Boolean = false) {
    DRIBBLE_EVADE_LEFT("Rê né sang trái → Tìm góc chắc vào", "RÊ TRÁI"),
    DRIBBLE_EVADE_RIGHT("Rê né sang phải → Tìm góc chắc vào", "RÊ PHẢI"),
    SMART_PASS_ASSIST("Tự chuyền (Chưa đủ 100% sút vào)", "CHUYỀN", isPassAction = true),
    UNIFIED_GUARANTEED_SHOT("Sút tự động (Chắc 100% vào lưới)", "SÚT 100%"),
    UNIFIED_LONG_SHOT("Sút xa tự động góc chữ A", "SÚT XA"),
    CROSS_INTO_BOX("Tạt bóng vào cấm địa (góc hẹp)", "TẠT", isPassAction = true),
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
    val certaintyPercent: Int,    // 0..100 strict 9-sample 3D certainty check
    val isGuaranteedGoal: Boolean,// true ONLY when 9/9 physics checks score & shooting lane is open
    val certaintySummaryVi: String,
    val solvedParams3D: ShotParams3D,
    val solvedResult3D: ShotSimulationResult,
    val lockerRoomImpact: Int,    // -8..+6 estimated dressing room morale change
    val cornerLabelVi: String,
    val reasonVi: String,
)

/**
 * Unified 1-range tactical planner (7m–36m+ continuous curve) integrating:
 * 1) Real 3D trajectory solver & 9-sample perturbation certainty check
 * 2) Automatic Pass-vs-Shoot decision: when requireCertainGoalToShoot is ON,
 *    ONLY shoots when certainty == 100% (9/9 clean goal samples + unblocked lane);
 *    otherwise automatically passes to the cleanest open teammate pocket.
 * 3) Smooth locker room pass/shoot balancing & fatigue compensation.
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

        // Single continuous distance (7m..36m) — no split distance bands
        val distMeters = (entities.ballToGoalDist * 46f).roundToInt().coerceIn(7, 36)
        val distNorm = ((distMeters - 7f) / 29f).coerceIn(0f, 1f) // 0f at 7m, 1f at 36m
        val distanceBand = ShotDistanceBand.UNIFIED_ALL

        val leftCornerX = (goal.leftX + goal.width * 0.14f).coerceIn(0.16f, 0.45f)
        val rightCornerX = (goal.rightX - goal.width * 0.14f).coerceIn(0.55f, 0.84f)
        val topBinsY = (goal.topY + goal.height * 0.24f).coerceIn(0.10f, 0.30f)
        val lowCornerY = (goal.bottomY - goal.height * 0.16f).coerceIn(goal.topY + 0.03f, goal.bottomY)

        // Smoothly interpolate target height from low corner (close 7m) to upper corner (18m+)
        val targetHeightBlend = ((distMeters - 9f) / 8f).coerceIn(0f, 1f)
        val continuousShotY = lowCornerY + (topBinsY - lowCornerY) * targetHeightBlend

        // Real-world FIFA 7.32m goal coordinates derived from radar entities
        val goalHalfWidthNorm = (goal.width / 2f).coerceAtLeast(0.12f)
        val liveKeeperX = ((gk.x - goal.centerX) / goalHalfWidthNorm * 2.8f).coerceIn(-2.8f, 2.8f)
        val nearestBlocker = opponents.minByOrNull { abs(it.y - ball.y) }
        val liveHasWall = distMeters >= 15 && nearestBlocker != null
        val liveWallX = nearestBlocker?.let {
            ((it.x - goal.centerX) / goalHalfWidthNorm * 2.4f).coerceIn(-2.4f, 2.4f)
        } ?: 0.4f

        // Solve the deadliest 3D shot for the exact continuous distance & check 9-sample certainty
        val (solvedParams, solvedResult) = ShotPhysics3D.solveDeadliestShot(
            distanceM = distMeters.toFloat(),
            keeperX = liveKeeperX,
            wallCenterX = liveWallX,
            hasWall = liveHasWall,
        )

        val gkLeftSpace = ((gk.x - goal.leftX) / goal.width).coerceIn(0f, 1f)
        val gkRightSpace = ((goal.rightX - gk.x) / goal.width).coerceIn(0f, 1f)

        val leftLaneValue = gkLeftSpace * 100f - (if (entities.leftLaneBlocked) 34f else 0f)
        val rightLaneValue = gkRightSpace * 100f - (if (entities.rightLaneBlocked) 34f else 0f)

        val preferRight = when {
            rightLaneValue - leftLaneValue >= 6f -> true
            leftLaneValue - rightLaneValue >= 6f -> false
            solvedParams.lateralAngleDeg > 1f -> true
            solvedParams.lateralAngleDeg < -1f -> false
            lastCornerWasRight != null && config.alternateCorners -> !lastCornerWasRight
            else -> ball.x < goal.centerX
        }
        val shotTargetX = if (preferRight) rightCornerX else leftCornerX
        val laneHasNearbyOpp = (preferRight && entities.rightLaneBlocked) || (!preferRight && entities.leftLaneBlocked)

        val blockingThreatAhead = opponents.firstOrNull { opp ->
            opp.y < ball.y && opp.y > goal.bottomY && opp.distanceToBall < 0.22f
        }
        val bothLanesBlocked = entities.leftLaneBlocked && entities.rightLaneBlocked
        val nearestOpp = opponents.minByOrNull { it.distanceToBall }

        // Strict 100% certainty verification (center + 8 perturbed trajectories + clear lane check)
        val laneBlockedStrict = laneHasNearbyOpp || bothLanesBlocked || (blockingThreatAhead != null && blockingThreatAhead.distanceToBall < 0.18f)
        val certaintyReport = ShotPhysics3D.evaluateGoalCertainty(
            params = solvedParams,
            laneBlocked = laneBlockedStrict,
        )
        val isGuaranteed = certaintyReport.isGuaranteedGoal
        val certaintyPct = certaintyReport.certaintyPercent

        val fatigueTrim = when {
            profile.health < 50 || profile.energy < 25 -> -6
            profile.energy < 40 -> -3
            profile.form >= 80 -> 2
            else -> 0
        }

        // --- AUTOMATIC PASS vs SHOOT DECISION BASED ON DISTANCE & 100% CERTAINTY GATE ---
        val teammateBondLow = profile.teammateBond < 60
        val lockerRoomPassNeeded = config.balancePassShootEnabled && (
            balance.consecutiveShots >= 4 ||
                (balance.needsPassToProtectLockerRoom && !isYellowDribbleSignal) ||
                (teammateBondLow && balance.consecutiveShots >= 2)
            )
        val blockedByCertaintyGate = config.requireCertainGoalToShoot && !isGuaranteed
        val shouldPassNow = blockedByCertaintyGate || (lockerRoomPassNeeded && !isGuaranteed) || (
            config.balancePassShootEnabled && balance.consecutiveShots >= 4
            )

        // --- TỰ ĐỘNG CHỌN SÚT HAY TẠT: bóng lệch cánh (góc sút hẹp) thì tạt vào cấm địa cột xa thủ môn ---
        val wideOffset = abs(ball.x - goal.centerX)
        val isWideAngle = wideOffset >= 0.25f && distMeters >= 14
        val closelyPressed = nearestOpp != null && nearestOpp.distanceToBall < 0.12f
        val wantCross = config.autoCrossFromWide && isWideAngle && !closelyPressed && (
            isYellowDribbleSignal || shouldPassNow || (config.requireCertainGoalToShoot && !isGuaranteed)
            )
        if (wantCross) {
            val gkOnLeft = gk.x < goal.centerX - 0.02f
            val gkOnRight = gk.x > goal.centerX + 0.02f
            val crossRight = when {
                gkOnLeft -> true      // thủ môn lệch trái -> tạt cột phải (xa thủ môn)
                gkOnRight -> false    // thủ môn lệch phải -> tạt cột trái
                else -> ball.x < goal.centerX // thủ môn đứng giữa -> tạt về cột xa phía đối diện bóng
            }
            val crossTargetX = if (crossRight) {
                (goal.rightX - goal.width * 0.16f).coerceIn(0.55f, 0.86f)
            } else {
                (goal.leftX + goal.width * 0.16f).coerceIn(0.14f, 0.45f)
            }
            val crossTargetY = (goal.bottomY + 0.12f).coerceIn(goal.topY + 0.04f, 0.50f)
            val crossPower = (76f + distNorm * 14f + fatigueTrim).roundToInt().coerceIn(66, 92)
            val crossPullDownY = 116f * (crossPower / 80f).coerceIn(0.82f, 1.18f)
            val rawCrossAim = ((crossTargetX - ball.x) * 70f).roundToInt()
            val crossAimX = (if (abs(rawCrossAim) < 14) (if (crossRight) 22 else -22) else rawCrossAim)
                .coerceIn(-42, 42)
            val crossSpin = if (crossRight) -28 else 28
            val crossCtrlX = ((ball.x + crossTargetX) * 0.5f + (if (crossRight) 0.12f else -0.12f))
                .coerceIn(0.08f, 0.92f)
            val reason = "Góc hẹp ~${distMeters}m (lệch cánh ${(wideOffset * 100f).roundToInt()}% • " +
                "chắc $certaintyPct%) → TẠT vào cấm địa cột xa ${if (crossRight) "phải" else "trái"} " +
                "(xa thủ môn) • Lực $crossPower%"

            return ComboShotPlan(
                action = ComboActionType.CROSS_INTO_BOX,
                distanceBand = distanceBand,
                distanceMeters = distMeters,
                shouldDribbleFirst = false,
                shouldPassInstead = true,
                targetX = crossTargetX,
                targetY = crossTargetY,
                followUpShotX = crossTargetX,
                followUpShotY = crossTargetY,
                curveControlX = crossCtrlX,
                curveControlY = (ball.y + crossTargetY) * 0.5f,
                aimOffsetRefX = crossAimX,
                pullDownRefY = crossPullDownY,
                curveRefPx = 0f,
                powerPercent = crossPower,
                spinPercent = crossSpin,
                swipeDurationMs = 260L,
                needsSpinSwipe = false,
                spectacleScore = 84,
                xGPercent = solvedResult.xgPercent.coerceAtMost(80),
                certaintyPercent = certaintyPct,
                isGuaranteedGoal = isGuaranteed,
                certaintySummaryVi = certaintyReport.summaryVi,
                solvedParams3D = solvedParams,
                solvedResult3D = solvedResult,
                lockerRoomImpact = +4,
                cornerLabelVi = if (crossRight) "tạt cột xa phải" else "tạt cột xa trái",
                reasonVi = reason,
            )
        }

        // "KÉO ĐỂ DI CHUYỂN": bóng xa khung thành, phía trước thoáng & đang có vòng vàng rê bóng
        // -> tự rê tiến thay vì chuyền vội; chỉ áp dụng khi KHÔNG có cơ hội 100% và không cần cân bằng chuyền
        val spaceAheadForDribble = blockingThreatAhead == null && !bothLanesBlocked &&
            (nearestOpp == null || nearestOpp.distanceToBall >= 0.18f)
        val wantForwardDribble = config.dribbleForwardSteer && isYellowDribbleSignal &&
            distMeters >= 22 && spaceAheadForDribble && !isGuaranteed &&
            !(config.balancePassShootEnabled && balance.consecutiveShots >= 4)

        // Allow dribble evasion only when actively signaled yellow circle & player is closely pressed with no pass needed first
        val shouldDribble = wantForwardDribble || (config.autoDribbleLongShotCombo && !blockedByCertaintyGate && (
            isYellowDribbleSignal ||
                (blockingThreatAhead != null && blockingThreatAhead.distanceToBall < 0.14f)
            ))

        if (shouldPassNow && !wantForwardDribble && !(isYellowDribbleSignal && nearestOpp != null && nearestOpp.distanceToBall < 0.13f)) {
            // Find cleanest open teammate lane (opposite crowded side, advancing closer toward goal)
            val leftPocketX = (ball.x - 0.24f).coerceIn(0.16f, 0.42f)
            val rightPocketX = (ball.x + 0.24f).coerceIn(0.58f, 0.84f)
            val passY = (ball.y - 0.14f).coerceIn(goal.bottomY + 0.16f, 0.64f)

            val leftCrowd = opponents.sumOf { opp -> max(0f, 0.30f - hypot(opp.x - leftPocketX, opp.y - passY)).toDouble() }.toFloat()
            val rightCrowd = opponents.sumOf { opp -> max(0f, 0.30f - hypot(opp.x - rightPocketX, opp.y - passY)).toDouble() }.toFloat()
            val passRight = if (abs(rightCrowd - leftCrowd) > 0.02f) rightCrowd < leftCrowd else preferRight
            val teammateX = if (passRight) rightPocketX else leftPocketX
            val passPower = (54 + distNorm * 16f + fatigueTrim).roundToInt().coerceIn(46, 72)
            val pullDownY = 88f * (passPower / 60f).coerceIn(0.8f, 1.2f)
            val aimRefX = if (passRight) 28 else -28

            val reason = buildString {
                if (blockedByCertaintyGate) {
                    append("Chặn sút (cự ly ${distMeters}m • chắc $certaintyPct% < 100%) → ")
                    append("tự chuyền sang ${if (passRight) "phải" else "trái"} tìm góc chắc 100%")
                } else {
                    append("Cân bằng Chuyền/Sút (${balance.passPercent}%/${balance.shootPercent}%) → ")
                    append("chuyền sang ${if (passRight) "phải" else "trái"} giữ hòa khí phòng thay đồ")
                }
                append(" • ${certaintyReport.summaryVi}")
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
                swipeDurationMs = 245L,
                needsSpinSwipe = false,
                spectacleScore = 82,
                xGPercent = solvedResult.xgPercent.coerceAtMost(88),
                certaintyPercent = certaintyPct,
                isGuaranteedGoal = isGuaranteed,
                certaintySummaryVi = certaintyReport.summaryVi,
                solvedParams3D = solvedParams,
                solvedResult3D = solvedResult,
                lockerRoomImpact = +4,
                cornerLabelVi = if (passRight) "đồng đội phải" else "đồng đội trái",
                reasonVi = reason,
            )
        }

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
            // "KÉO ĐỂ DI CHUYỂN": kéo chếch lên về phía khung thành (trục Y âm); bản cũ kéo xuống
            val pullDownY = if (config.dribbleForwardSteer) {
                -96f * (dribblePower / 60f).coerceIn(0.8f, 1.15f)
            } else {
                92f * (dribblePower / 60f).coerceIn(0.8f, 1.15f)
            }
            val followCornerX = if (evadeRight) leftCornerX else rightCornerX
            val followCtrlX = ((pocketX + followCornerX) * 0.5f + if (evadeRight) 0.14f else -0.14f)
                .coerceIn(0.08f, 0.92f)

            val reason = if (config.dribbleForwardSteer) {
                "Rê bóng tiến tại ${distMeters}m (chắc $certaintyPct%) → kéo chếch lên phía khung thành, né sang ${if (evadeRight) "phải" else "trái"} để mở góc sút chắc 100%"
            } else {
                "Hậu vệ áp sát tại ${distMeters}m (chắc $certaintyPct%) → rê thoát sang ${if (evadeRight) "phải" else "trái"} để mở góc sút chắc 100%"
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
                swipeDurationMs = 275L,
                needsSpinSwipe = false,
                spectacleScore = 86,
                xGPercent = solvedResult.xgPercent,
                certaintyPercent = certaintyPct,
                isGuaranteedGoal = isGuaranteed,
                certaintySummaryVi = certaintyReport.summaryVi,
                solvedParams3D = solvedParams,
                solvedResult3D = solvedResult,
                lockerRoomImpact = 0,
                cornerLabelVi = if (evadeRight) "thoát phải" else "thoát trái",
                reasonVi = reason,
            )
        }

        // --- UNIFIED CONTINUOUS SHOT (Guaranteed 100% when gate is active, or best 3D shot otherwise) ---
        val action = if (isGuaranteed) {
            ComboActionType.UNIFIED_GUARANTEED_SHOT
        } else {
            ComboActionType.UNIFIED_LONG_SHOT
        }
        val cornerVi = when {
            targetHeightBlend < 0.35f -> if (preferRight) "góc thấp phải" else "góc thấp trái"
            else -> if (preferRight) "góc phải chữ A" else "góc trái chữ A"
        }

        // Blend solved 3D power smoothly with distance & fatigue
        val effectivePower = (solvedParams.powerPercent + fatigueTrim).coerceIn(60, 100)
        val pullDownRefY = 135f * (effectivePower / 85f).coerceIn(0.74f, 1.28f)

        val spinFrom3D = (-solvedParams.impactX * 95f).roundToInt()
        val spinPercent = if (abs(spinFrom3D) >= 12) {
            spinFrom3D.coerceIn(-95, 95)
        } else {
            val continuousMag = (30 + distNorm * 56f).roundToInt()
            (if (preferRight) -continuousMag else continuousMag).coerceIn(-95, 95)
        }
        val curveRefPx = (40f * (abs(spinPercent) / 55f).coerceIn(0.45f, 1.95f)) * (if (spinPercent >= 0) 1f else -1f)
        // Vuốt ra chân nhanh hơn (210–345ms) để bóng bay căng, thủ môn không kịp phản ứng
        val durationMs = (215L + (distNorm * 130f).toLong()).coerceIn(205L, 350L)

        val normalizedCornerDelta = ((shotTargetX - ball.x) * 62f).toInt()
        val aimOffsetRefX = normalizedCornerDelta.coerceIn(-36, 36).let {
            if (abs(it) < 12) (if (preferRight) 18 else -18) else it
        }

        val lateralBend = (abs(spinPercent) / 100f) * (0.08f + distNorm * 0.16f)
        val ctrlX = ((ball.x + shotTargetX) * 0.5f + (if (preferRight) 1f else -1f) * lateralBend)
            .coerceIn(0.08f, 0.92f)
        val ctrlY = (ball.y + continuousShotY) * 0.46f

        val lockerImpact = when {
            isGuaranteed -> +2
            balance.consecutiveShots >= 2 -> -3
            balance.passPercent < config.passShareTargetPercent - 8 -> -2
            else -> 0
        }

        val reason = buildString {
            append("${action.shortBadge} (~${distMeters}m • ${solvedParams.style.labelVi}) → $cornerVi • ")
            append(certaintyReport.summaryVi)
            append(" • Lực $effectivePower% / Xoáy $spinPercent%")
        }

        return ComboShotPlan(
            action = action,
            distanceBand = distanceBand,
            distanceMeters = distMeters,
            shouldDribbleFirst = false,
            shouldPassInstead = false,
            targetX = shotTargetX,
            targetY = continuousShotY,
            followUpShotX = shotTargetX,
            followUpShotY = continuousShotY,
            curveControlX = ctrlX,
            curveControlY = ctrlY,
            aimOffsetRefX = aimOffsetRefX,
            pullDownRefY = pullDownRefY,
            curveRefPx = curveRefPx,
            powerPercent = effectivePower,
            spinPercent = spinPercent,
            swipeDurationMs = durationMs,
            needsSpinSwipe = config.enableSpinSwipe && abs(spinPercent) >= 20,
            spectacleScore = solvedResult.spectacleScore.coerceIn(10, 99),
            xGPercent = solvedResult.xgPercent,
            certaintyPercent = certaintyPct,
            isGuaranteedGoal = isGuaranteed,
            certaintySummaryVi = certaintyReport.summaryVi,
            solvedParams3D = solvedParams,
            solvedResult3D = solvedResult,
            lockerRoomImpact = lockerImpact,
            cornerLabelVi = cornerVi,
            reasonVi = reason,
        )
    }
}
