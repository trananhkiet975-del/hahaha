package com.example.football

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class ShotStyle3D(
    val labelVi: String,
    val badgeVi: String,
    val defaultPower: Int,
    val defaultElevationDeg: Float,
    val defaultImpactX: Float, // -1 (left of ball) .. +1 (right of ball) -> sidespin
    val defaultImpactY: Float, // -1 (bottom/chip) .. +1 (top/dip)
    val knuckleWobble: Boolean = false,
) {
    FINESSE("Cứa lòng góc A", "Xoáy cong", 86, 17f, 0.72f, -0.32f),
    TRIVELA("Má ngoài Trivela", "Cong ngược", 90, 15f, -0.84f, -0.22f),
    KNUCKLE("Mu lạc hướng", "Bóng lắc", 97, 12f, 0.0f, 0.08f, knuckleWobble = true),
    POWER_TOP_BINS("Đạn pháo góc cao", "Sấm sét", 99, 13f, 0.18f, -0.15f),
    PANENKA_CHIP("Lốp bóng Panenka", "Tinh tế", 54, 31f, 0.0f, -0.82f),
}

data class Vec3(val x: Float, val y: Float, val z: Float)

enum class ShotOutcomeType(val labelVi: String) {
    TOP_BINS_GOLAZO("SIÊU PHẨM GÓC CHỮ A!"),
    GOAL("VÀO!!! BÀN THẮNG"),
    SAVED("THỦ MÔN CẢN PHÁ"),
    WALL_BLOCKED("CHẠM HÀNG RÀO"),
    CROSSBAR_POST("XÀ NGANG / CỘT DỌC"),
    MISSED("BÓNG RA NGOÀI"),
}

data class ShotParams3D(
    val distanceM: Float = 20f,         // 11m (penalty) .. 32m (long FK)
    val lateralAngleDeg: Float = 14f,   // -24..+24 horizontal launch angle
    val elevationDeg: Float = 17f,      // 4..40 vertical launch angle
    val powerPercent: Int = 82,         // 40..100
    val impactX: Float = 0.72f,         // -1..+1 horizontal ball strike point (sidespin)
    val impactY: Float = -0.32f,        // -1..+1 vertical ball strike point (loft/dip)
    val keeperX: Float = -0.8f,         // -3.0..+3.0m on goal line
    val wallCenterX: Float = 0.5f,      // -2.5..+2.5m (for FK)
    val hasWall: Boolean = true,
    val style: ShotStyle3D = ShotStyle3D.FINESSE,
)

data class ShotSimulationResult(
    val points: List<Vec3>,
    val goalCrossPoint: Vec3?,
    val outcome: ShotOutcomeType,
    val flightTimeSec: Float,
    val speedKmh: Int,
    val curveMeters: Float,
    val xgPercent: Int,
    val spectacleScore: Int, // 0..100 "độ đẹp mắt & bùng nổ"
    val adviceVi: String,
    val keeperTargetX: Float,
)

data class ShotCertaintyReport(
    val certaintyPercent: Int,    // 0..100 based on real 9-sample physics robustness
    val isGuaranteedGoal: Boolean, // true ONLY when 9/9 samples score with clear post/GK margins
    val passedChecks: Int,
    val totalChecks: Int,
    val summaryVi: String,
)

/**
 * Real 3D soccer ball flight physics engine using FIFA goal dimensions (7.32m x 2.44m),
 * gravity, aerodynamic drag, Magnus lateral/vertical spin forces, and optional knuckleball wobble.
 */
object ShotPhysics3D {
    const val GOAL_HALF_WIDTH = 3.66f // 7.32m total width
    const val GOAL_HEIGHT = 2.44f
    const val BALL_RADIUS = 0.11f
    private const val GRAVITY = 9.81f
    private const val DRAG_COEFF = 0.0155f
    private const val MAGNUS_LAT = 0.24f
    private const val MAGNUS_VERT = 0.14f

    private data class DeadliestKey(
        val distQuarter: Int,
        val keeperStep: Int,
        val wallStep: Int,
        val hasWall: Boolean,
    )

    /** LRU cache: cùng vùng cự ly/góc thủ môn thì tái dùng ngay kết quả (suy nghĩ tức thì). */
    private val deadliestCache = object : LinkedHashMap<DeadliestKey, Pair<ShotParams3D, ShotSimulationResult>>(48, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<DeadliestKey, Pair<ShotParams3D, ShotSimulationResult>>?,
        ): Boolean = size > 64
    }

    private data class CertaintyKey(
        val distanceM: Float,
        val lateralAngleDeg: Float,
        val elevationDeg: Float,
        val powerPercent: Int,
        val impactX: Float,
        val impactY: Float,
        val keeperX: Float,
        val wallCenterX: Float,
        val hasWall: Boolean,
        val style: ShotStyle3D,
        val laneBlocked: Boolean,
    )

    /** LRU cache: 9 mẫu kiểm chứng 100% của cùng một cú sút chỉ tính một lần (suy nghĩ tức thì). */
    private val certaintyCache = object : LinkedHashMap<CertaintyKey, ShotCertaintyReport>(48, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<CertaintyKey, ShotCertaintyReport>?,
        ): Boolean = size > 64
    }

    fun simulate(params: ShotParams3D): ShotSimulationResult {
        val dt = 0.02f
        val maxSteps = 180

        // Convert power% to real launch speed (m/s): 40% -> ~23 m/s, 100% -> ~37 m/s (~133 km/h)
        val launchSpeed = 13.5f + (params.powerPercent / 100f) * 23.5f
        val speedKmh = (launchSpeed * 3.6f).toInt()

        val latRad = params.lateralAngleDeg * PI.toFloat() / 180f
        // Ball contact Y also subtly influences loft (-1 hits low = chip higher, +1 hits high = drives down)
        val effectiveElevDeg = (params.elevationDeg - params.impactY * 3.5f).coerceIn(3f, 44f)
        val elevRad = effectiveElevDeg * PI.toFloat() / 180f

        var x = 0f
        var y = BALL_RADIUS
        var z = 0f

        var vx = launchSpeed * cos(elevRad) * sin(latRad)
        var vy = launchSpeed * sin(elevRad)
        var vz = launchSpeed * cos(elevRad) * cos(latRad)

        // Striking right side (impactX > 0) imparts left-bending CCW spin (Magnus pushes left: negative X)
        // Striking left side (impactX < 0) imparts right-bending CW spin (Magnus pushes right: positive X)
        val spinX = -params.impactX * 14f * (params.powerPercent / 85f)
        // Topspin (impactY > 0) dips the ball downward; backspin (impactY < 0) lifts slightly
        val spinY = -params.impactY * 9f

        val wallZ = min(9.15f, params.distanceM * 0.48f)
        val points = ArrayList<Vec3>(96)
        points.add(Vec3(x, y, z))

        var hitWall = false
        var goalPoint: Vec3? = null
        var time = 0f

        for (step in 0 until maxSteps) {
            time += dt
            val speed = max(0.1f, hypot(hypot(vx, vy), vz))
            val drag = DRAG_COEFF * speed

            var ax = -drag * vx + MAGNUS_LAT * spinX * (vz / 20f)
            if (params.style.knuckleWobble && z > 3.5f) {
                // Iconic sudden oscillating S-swerve of a low-spin knuckleball
                ax += sin(time * 13.5f) * 8.5f
            }
            val ay = -GRAVITY - drag * vy + MAGNUS_VERT * spinY * (vz / 22f)
            val az = -drag * vz

            vx += ax * dt
            vy += ay * dt
            vz += az * dt

            x += vx * dt
            y += vy * dt
            z += vz * dt

            if (y < BALL_RADIUS && time > 0.1f) {
                y = BALL_RADIUS
                vy = abs(vy) * 0.55f
            }

            points.add(Vec3(x, y, z))

            // Wall collision check (free kick wall of height ~1.92m, half-width ~1.45m)
            if (params.hasWall && z >= wallZ && z - vz * dt < wallZ) {
                if (abs(x - params.wallCenterX) <= 1.38f && y <= 1.94f) {
                    hitWall = true
                    goalPoint = Vec3(x, y, wallZ)
                    break
                }
            }

            // Reached goal plane
            if (z >= params.distanceM) {
                val prev = points[points.size - 2]
                val tFrac = ((params.distanceM - prev.z) / max(0.001f, z - prev.z)).coerceIn(0f, 1f)
                val gx = prev.x + (x - prev.x) * tFrac
                val gy = prev.y + (y - prev.y) * tFrac
                goalPoint = Vec3(gx, gy, params.distanceM)
                points[points.lastIndex] = goalPoint
                break
            }
        }

        val gp = goalPoint
        val straightLineX = params.distanceM * sin(latRad) / max(0.2f, cos(latRad))
        val curveMeters = if (gp != null) abs(gp.x - straightLineX) else 0f

        // Keeper dives toward ball X, limited by human reaction + reach speed over flight time
        val maxDiveDist = 1.15f + (time * 1.45f).coerceAtMost(2.05f)
        val keeperTargetX = if (gp != null) {
            val delta = gp.x - params.keeperX
            (params.keeperX + delta.coerceIn(-maxDiveDist, maxDiveDist)).coerceIn(-3.1f, 3.1f)
        } else {
            params.keeperX
        }

        val outcome = when {
            hitWall -> ShotOutcomeType.WALL_BLOCKED
            gp == null -> ShotOutcomeType.MISSED
            abs(gp.x) > GOAL_HALF_WIDTH + 0.16f || gp.y > GOAL_HEIGHT + 0.16f -> ShotOutcomeType.MISSED
            abs(gp.x) in (GOAL_HALF_WIDTH - 0.12f)..(GOAL_HALF_WIDTH + 0.16f) ||
                gp.y in (GOAL_HEIGHT - 0.12f)..(GOAL_HEIGHT + 0.16f) -> ShotOutcomeType.CROSSBAR_POST
            else -> {
                val keeperDist = hypot(gp.x - keeperTargetX, gp.y - min(gp.y, 1.55f))
                val reachable = keeperDist < 0.68f && gp.y < 1.95f && speedKmh < 118
                if (reachable && !(params.style == ShotStyle3D.PANENKA_CHIP && abs(gp.x - params.keeperX) > 0.65f)) {
                    ShotOutcomeType.SAVED
                } else {
                    val isTopBins = abs(gp.x) >= 2.15f && gp.y >= 1.55f
                    if (isTopBins) ShotOutcomeType.TOP_BINS_GOLAZO else ShotOutcomeType.GOAL
                }
            }
        }

        val xg = computeXg(outcome, gp, keeperTargetX, speedKmh, curveMeters, params.distanceM)
        val spectacle = computeSpectacle(outcome, params, gp, curveMeters, speedKmh)
        val advice = buildAdvice(outcome, params, gp, curveMeters, speedKmh)

        return ShotSimulationResult(
            points = points,
            goalCrossPoint = gp,
            outcome = outcome,
            flightTimeSec = time,
            speedKmh = speedKmh,
            curveMeters = curveMeters,
            xgPercent = xg,
            spectacleScore = spectacle,
            adviceVi = advice,
            keeperTargetX = keeperTargetX,
        )
    }

    /**
     * Searches over launch angles, elevation, power, and ball contact spot to find
     * the highest-scoring + most spectacular 3D shot around the current wall & keeper!
     */
    fun solveOptimalShot(base: ShotParams3D): ShotParams3D {
        // Dùng chung lưới mẫu mở rộng (cả 2 phía, nhiều độ nâng/lực) để luôn tìm được cú sút vào lưới
        var bestParams = base
        var bestScore = -1f
        for (candidate in buildSeedGrid(base)) {
            val score = scoreDeadliness(simulate(candidate))
            if (score > bestScore) {
                bestScore = score
                bestParams = candidate
            }
        }
        return bestParams
    }

    /**
     * Evaluates all 5 shooting styles at the exact live/radar distance, keeper position,
     * and defender wall position, then runs fine-grain refinement around the winning shot
     * to lock onto the most unsaveable, highest-xG top-bins corner possible.
     */
    /**
     * Distance-tailored signature shooting styles across the unified 7–36m range:
     * - 7–11m:  Delicate placed Finesse / Panenka chip
     * - 12–16m: Driven corner Power / sharp Finesse
     * - 17–22m: High-bend Finesse / outside-foot Trivela
     * - 23–28m: Explosive Trivela / Power top-bins / Knuckleball
     * - 29–36m: Swerving Knuckleball / long-range Power rocket
     */
    fun recommendedStylesForDistance(distanceM: Float, hasWall: Boolean = distanceM >= 15f): List<ShotStyle3D> {
        val d = distanceM.coerceIn(7f, 36f)
        return when {
            d <= 11f -> listOf(ShotStyle3D.PANENKA_CHIP, ShotStyle3D.FINESSE, ShotStyle3D.POWER_TOP_BINS)
            d <= 16f -> listOf(ShotStyle3D.FINESSE, ShotStyle3D.POWER_TOP_BINS, ShotStyle3D.TRIVELA)
            d <= 22f -> if (hasWall) {
                listOf(ShotStyle3D.FINESSE, ShotStyle3D.TRIVELA, ShotStyle3D.POWER_TOP_BINS)
            } else {
                listOf(ShotStyle3D.TRIVELA, ShotStyle3D.FINESSE, ShotStyle3D.POWER_TOP_BINS)
            }
            d <= 28f -> listOf(ShotStyle3D.TRIVELA, ShotStyle3D.KNUCKLE, ShotStyle3D.POWER_TOP_BINS, ShotStyle3D.FINESSE)
            else -> listOf(ShotStyle3D.KNUCKLE, ShotStyle3D.POWER_TOP_BINS, ShotStyle3D.TRIVELA, ShotStyle3D.FINESSE)
        }
    }

    fun solveDeadliestShot(
        distanceM: Float,
        keeperX: Float,
        wallCenterX: Float = 0.4f,
        hasWall: Boolean = distanceM >= 15f,
    ): Pair<ShotParams3D, ShotSimulationResult> {
        val clampedDist = distanceM.coerceIn(7f, 36f)
        val clampedKeeper = keeperX.coerceIn(-2.8f, 2.8f)
        val clampedWall = wallCenterX.coerceIn(-2.4f, 2.4f)
        val cacheKey = DeadliestKey(
            distQuarter = (clampedDist * 4f).roundToInt(),
            keeperStep = ((clampedKeeper + 3f) * 20f).roundToInt(),
            wallStep = ((clampedWall + 2.5f) * 20f).roundToInt(),
            hasWall = hasWall,
        )
        synchronized(deadliestCache) { deadliestCache[cacheKey] }?.let { return it }

        val seedBase = ShotParams3D(
            distanceM = clampedDist,
            keeperX = clampedKeeper,
            wallCenterX = clampedWall,
            hasWall = hasWall,
        )
        val candidates = recommendedStylesForDistance(clampedDist, hasWall)

        // Bước 1: quét lưới mẫu gọn cho từng kiểu sút (nhanh hơn ~5 lần so với quét thô toàn bộ)
        var bestParams: ShotParams3D? = null
        var bestRawScore = -1f
        var bestTotalScore = -1f
        var bestResult: ShotSimulationResult? = null
        for ((idx, style) in candidates.withIndex()) {
            // Subtle bonus favoring the signature style for this exact distance when quality is tied
            val signatureBonus = (candidates.size - idx) * 9f
            val styleBase = seedBase.copy(
                style = style,
                powerPercent = style.defaultPower,
                elevationDeg = style.defaultElevationDeg,
                impactX = style.defaultImpactX,
                impactY = style.defaultImpactY,
            )
            for (candidate in buildSeedGrid(styleBase)) {
                val res = simulate(candidate)
                val raw = scoreDeadliness(res)
                val total = raw + signatureBonus
                if (total > bestTotalScore) {
                    bestTotalScore = total
                    bestRawScore = raw
                    bestParams = candidate
                    bestResult = res
                }
            }
        }
        var winner = bestParams ?: seedBase
        var winnerResult = bestResult ?: simulate(winner)
        var winnerRaw = bestRawScore

        // Bước 2: tinh chỉnh cục bộ quanh phương án thắng duy nhất để khóa góc hiểm chính xác
        val angOffsets = floatArrayOf(-1.6f, -0.8f, 0f, 0.8f, 1.6f)
        val elOffsets = floatArrayOf(-1.2f, 0f, 1.2f)
        val pwOffsets = intArrayOf(-2, 0, 2)
        for (da in angOffsets) {
            for (de in elOffsets) {
                for (dp in pwOffsets) {
                    val refined = winner.copy(
                        lateralAngleDeg = (winner.lateralAngleDeg + da).coerceIn(-24f, 24f),
                        elevationDeg = (winner.elevationDeg + de).coerceIn(5f, 38f),
                        powerPercent = (winner.powerPercent + dp).coerceIn(45, 100),
                    )
                    val res = simulate(refined)
                    val sc = scoreDeadliness(res)
                    if (sc > winnerRaw) {
                        winnerRaw = sc
                        winner = refined
                        winnerResult = res
                    }
                }
            }
        }
        val pair = winner to winnerResult
        synchronized(deadliestCache) { deadliestCache[cacheKey] = pair }
        return pair
    }

    /** Lưới mẫu mở rộng: quét cả 2 phía khung thành, nhiều độ nâng & lực để không bỏ lỡ góc chữ A. */
    private fun buildSeedGrid(base: ShotParams3D): List<ShotParams3D> {
        val preferRight = base.keeperX <= 0f
        // Quét cả hai phía để xoáy bóng vòng qua hàng rào hoặc thủ môn
        val angles = floatArrayOf(-22f, -17f, -12f, -7f, 7f, 12f, 17f, 22f)
        val elevations = when (base.style) {
            ShotStyle3D.PANENKA_CHIP -> floatArrayOf(27f, 31f, 35f)
            ShotStyle3D.POWER_TOP_BINS -> floatArrayOf(6f, 9f, 12f)
            ShotStyle3D.KNUCKLE -> floatArrayOf(7f, 10f, 13f)
            ShotStyle3D.TRIVELA -> floatArrayOf(9f, 12f, 15f)
            ShotStyle3D.FINESSE -> floatArrayOf(10f, 13f, 16f)
        }
        val powers = when (base.style) {
            ShotStyle3D.PANENKA_CHIP -> intArrayOf(54, 60)
            ShotStyle3D.POWER_TOP_BINS -> intArrayOf(92, 97, 100)
            ShotStyle3D.KNUCKLE -> intArrayOf(92, 97, 100)
            ShotStyle3D.TRIVELA -> intArrayOf(88, 94, 98)
            ShotStyle3D.FINESSE -> intArrayOf(85, 91, 96)
        }
        val impacts = when (base.style) {
            ShotStyle3D.KNUCKLE, ShotStyle3D.PANENKA_CHIP -> floatArrayOf(0f)
            ShotStyle3D.TRIVELA -> floatArrayOf(if (preferRight) -0.82f else 0.82f, if (preferRight) 0.82f else -0.82f)
            ShotStyle3D.POWER_TOP_BINS -> floatArrayOf(-0.22f, 0f, 0.22f)
            ShotStyle3D.FINESSE -> floatArrayOf(if (preferRight) -0.78f else 0.78f, 0f, if (preferRight) 0.78f else -0.78f)
        }
        val out = ArrayList<ShotParams3D>(angles.size * elevations.size * powers.size * impacts.size)
        for (ang in angles) {
            for (el in elevations) {
                for (pw in powers) {
                    for (ix in impacts) {
                        out.add(
                            base.copy(
                                lateralAngleDeg = ang,
                                elevationDeg = el,
                                powerPercent = pw,
                                impactX = ix,
                                impactY = base.style.defaultImpactY,
                            ),
                        )
                    }
                }
            }
        }
        return out
    }

    /**
     * Strict 100% certainty test: verifies the center shot AND 8 slight angle/elevation/power
     * perturbations ALL score cleanly inside the frame (clearing posts, crossbar, wall & keeper).
     */
    fun evaluateGoalCertainty(
        params: ShotParams3D,
        laneBlocked: Boolean = false,
    ): ShotCertaintyReport {
        val cacheKey = CertaintyKey(
            distanceM = params.distanceM,
            lateralAngleDeg = params.lateralAngleDeg,
            elevationDeg = params.elevationDeg,
            powerPercent = params.powerPercent,
            impactX = params.impactX,
            impactY = params.impactY,
            keeperX = params.keeperX,
            wallCenterX = params.wallCenterX,
            hasWall = params.hasWall,
            style = params.style,
            laneBlocked = laneBlocked,
        )
        synchronized(certaintyCache) { certaintyCache[cacheKey] }?.let { return it }

        val perturbations = listOf(
            Triple(0f, 0f, 0),
            Triple(-0.85f, 0f, 0),
            Triple(0.85f, 0f, 0),
            Triple(0f, -0.8f, 0),
            Triple(0f, 0.8f, 0),
            Triple(-0.6f, -0.6f, -2),
            Triple(0.6f, -0.6f, 2),
            Triple(-0.6f, 0.6f, 2),
            Triple(0.6f, 0.6f, -2),
        )
        var passed = 0
        var failureReason = ""
        for ((da, de, dp) in perturbations) {
            val testParams = params.copy(
                lateralAngleDeg = (params.lateralAngleDeg + da).coerceIn(-24f, 24f),
                elevationDeg = (params.elevationDeg + de).coerceIn(4f, 40f),
                powerPercent = (params.powerPercent + dp).coerceIn(40, 100),
            )
            val res = simulate(testParams)
            val gp = res.goalCrossPoint
            val safeFrame = gp != null &&
                abs(gp.x) <= GOAL_HALF_WIDTH - 0.18f &&
                gp.y >= 0.15f &&
                gp.y <= GOAL_HEIGHT - 0.18f
            val scored = (res.outcome == ShotOutcomeType.TOP_BINS_GOLAZO || res.outcome == ShotOutcomeType.GOAL) && safeFrame
            if (scored) {
                passed++
            } else if (failureReason.isEmpty()) {
                failureReason = when {
                    res.outcome == ShotOutcomeType.WALL_BLOCKED -> "có nguy cơ chạm hàng rào"
                    res.outcome == ShotOutcomeType.SAVED -> "thủ môn có thể chạm bóng"
                    res.outcome == ShotOutcomeType.CROSSBAR_POST || !safeFrame -> "sát xà ngang / cột dọc"
                    else -> "dễ chệch khung thành"
                }
            }
        }
        val total = perturbations.size
        val rawPct = (passed * 100) / total
        // If a defender visibly blocks the shooting lane on radar, cap certainty below 100%
        val effectivePct = if (laneBlocked) min(rawPct, 52) else rawPct
        val guaranteed = !laneBlocked && passed == total
        val summary = when {
            laneBlocked -> "Có hậu vệ chắn hướng sút ($effectivePct%)"
            guaranteed -> "Đủ 100% ($passed/$total góc thử đều vào sạch lưới)"
            else -> "Chưa đạt 100% ($passed/$total • $failureReason)"
        }
        val report = ShotCertaintyReport(
            certaintyPercent = effectivePct,
            isGuaranteedGoal = guaranteed,
            passedChecks = passed,
            totalChecks = total,
            summaryVi = summary,
        )
        synchronized(certaintyCache) { certaintyCache[cacheKey] = report }
        return report
    }

    private fun scoreDeadliness(res: ShotSimulationResult): Float {
        val gp = res.goalCrossPoint
        val cornerBonus = if (gp != null) (abs(gp.x) * 8f + gp.y * 10f) else 0f
        // Ưu tiên cú sút còn biên an toàn so với cột/xà và bóng đi xa tầm với thủ môn
        val frameMargin = if (gp != null) {
            val sideMargin = (GOAL_HALF_WIDTH - 0.14f - abs(gp.x)).coerceAtLeast(0f)
            val barMargin = (GOAL_HEIGHT - 0.14f - gp.y).coerceAtLeast(0f)
            (min(sideMargin, 1.1f) + min(barMargin, 0.85f)) * 12f
        } else {
            0f
        }
        val keeperGap = if (gp != null) {
            (hypot(gp.x - res.keeperTargetX, gp.y - min(gp.y, 1.55f)) * 10f).coerceAtMost(18f)
        } else {
            0f
        }
        return when (res.outcome) {
            ShotOutcomeType.TOP_BINS_GOLAZO -> 260f + res.xgPercent * 1.6f + res.spectacleScore * 0.9f + cornerBonus + res.speedKmh * 0.1f + frameMargin + keeperGap
            ShotOutcomeType.GOAL -> 120f + res.xgPercent * 1.3f + res.spectacleScore * 0.55f + cornerBonus * 0.5f + res.speedKmh * 0.06f + frameMargin * 0.8f + keeperGap
            ShotOutcomeType.CROSSBAR_POST -> 40f + res.xgPercent * 0.3f
            ShotOutcomeType.SAVED -> 20f
            ShotOutcomeType.WALL_BLOCKED -> 5f
            ShotOutcomeType.MISSED -> 0f
        }
    }

    private fun computeXg(
        outcome: ShotOutcomeType,
        gp: Vec3?,
        keeperX: Float,
        speedKmh: Int,
        curveM: Float,
        distanceM: Float,
    ): Int {
        if (gp == null) return 4
        return when (outcome) {
            ShotOutcomeType.TOP_BINS_GOLAZO -> (76 + (speedKmh - 80) * 0.4f + curveM * 3f - distanceM * 0.3f).toInt().coerceIn(68, 97)
            ShotOutcomeType.GOAL -> (54 + abs(gp.x - keeperX) * 14f + (speedKmh - 75) * 0.25f - distanceM * 0.35f).toInt().coerceIn(38, 86)
            ShotOutcomeType.CROSSBAR_POST -> 28
            ShotOutcomeType.SAVED -> 22
            ShotOutcomeType.WALL_BLOCKED -> 10
            ShotOutcomeType.MISSED -> 5
        }
    }

    private fun computeSpectacle(
        outcome: ShotOutcomeType,
        params: ShotParams3D,
        gp: Vec3?,
        curveM: Float,
        speedKmh: Int,
    ): Int {
        var score = 30
        if (outcome == ShotOutcomeType.TOP_BINS_GOLAZO) score += 38
        else if (outcome == ShotOutcomeType.GOAL) score += 20
        score += (curveM * 9.5f).toInt().coerceAtMost(24)
        if (speedKmh >= 102) score += 12
        if (params.style == ShotStyle3D.TRIVELA || params.style == ShotStyle3D.KNUCKLE) score += 10
        if (params.style == ShotStyle3D.PANENKA_CHIP && outcome == ShotOutcomeType.GOAL) score += 22
        if (gp != null && gp.y >= 1.85f && abs(gp.x) >= 2.4f) score += 10
        return score.coerceIn(10, 100)
    }

    private fun buildAdvice(
        outcome: ShotOutcomeType,
        params: ShotParams3D,
        gp: Vec3?,
        curveM: Float,
        speedKmh: Int,
    ): String {
        val sideText = if (params.impactX > 0.15f) "mép phải (xoáy trái)" else if (params.impactX < -0.15f) "mép trái (xoáy phải)" else "tâm bóng"
        return when (outcome) {
            ShotOutcomeType.TOP_BINS_GOLAZO ->
                "Hoàn hảo! Chạm $sideText, lực ${params.powerPercent}% ($speedKmh km/h), cong ${String.format(Locale.getDefault(), "%.1f", curveM)}m găm thẳng góc chữ A!"
            ShotOutcomeType.GOAL ->
                "Bóng vào lưới (${speedKmh} km/h, cong ${String.format(Locale.getDefault(), "%.1f", curveM)}m). Tăng nhẹ góc nâng 1–2° để hướng góc chữ A bùng nổ hơn."
            ShotOutcomeType.WALL_BLOCKED ->
                "Đang đụng hàng rào! Tăng góc nâng +3° hoặc đặt điểm chạm mép ngoài để xoáy vòng qua rào."
            ShotOutcomeType.SAVED ->
                "Quá gần tầm với thủ môn. Bấm \"Tối ưu góc chữ A\" hoặc bẻ thêm xoáy để bóng dạt mép lưới."
            ShotOutcomeType.CROSSBAR_POST ->
                "Sát khung gỗ! Giảm nhẹ góc nâng 1° hoặc hạ lực 3% để bóng găm gọn trong lưới."
            ShotOutcomeType.MISSED ->
                if (gp != null && gp.y > GOAL_HEIGHT) "Bóng vọt xà! Giảm góc nâng hoặc chạm cao hơn trên mặt bóng để tạo xoáy chúi."
                else "Bóng chệch cột! Thu hẹp góc ngang về phía khung thành hoặc đảo chiều xoáy."
        }
    }
}

data class StyleRiskAnalysis(
    val style: ShotStyle3D,
    val bestParams: ShotParams3D,
    val result: ShotSimulationResult,
    val benefitScore: Int,
    val harmScore: Int,
    val netScore: Int,
    val isBest: Boolean = false,
)

/**
 * Evaluates all 5 shooting styles at the current distance, wall & keeper position,
 * returning them ranked from highest benefit / lowest risk to highest risk.
 */
fun ShotPhysics3D.analyzeAllStyles(base: ShotParams3D): List<StyleRiskAnalysis> {
    val raw = ShotStyle3D.entries.map { style ->
        val seed = base.copy(
            style = style,
            powerPercent = style.defaultPower,
            elevationDeg = style.defaultElevationDeg,
            impactX = style.defaultImpactX,
            impactY = style.defaultImpactY,
        )
        val solved = solveOptimalShot(seed)
        val res = simulate(solved)
        val outcomeBonus = when (res.outcome) {
            ShotOutcomeType.TOP_BINS_GOLAZO -> 42
            ShotOutcomeType.GOAL -> 28
            ShotOutcomeType.CROSSBAR_POST -> -8
            ShotOutcomeType.SAVED -> -16
            ShotOutcomeType.WALL_BLOCKED -> -24
            ShotOutcomeType.MISSED -> -30
        }
        val benefit = (res.xgPercent + res.spectacleScore * 0.45f + max(0, outcomeBonus)).toInt().coerceIn(0, 160)
        val harm = when (res.outcome) {
            ShotOutcomeType.TOP_BINS_GOLAZO -> 8
            ShotOutcomeType.GOAL -> 14
            ShotOutcomeType.CROSSBAR_POST -> 58
            ShotOutcomeType.SAVED -> 68
            ShotOutcomeType.WALL_BLOCKED -> 82
            ShotOutcomeType.MISSED -> 92
        } + (100 - res.xgPercent) / 3
        val net = benefit - harm
        StyleRiskAnalysis(style, solved, res, benefit, harm, net)
    }.sortedWith(compareByDescending<StyleRiskAnalysis> { it.netScore }.thenBy { it.harmScore })

    return raw.mapIndexed { idx, item -> item.copy(isBest = idx == 0) }
}
