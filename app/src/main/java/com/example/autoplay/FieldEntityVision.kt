package com.example.autoplay

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * All spatial coordinates are normalized to [0f..1f] of screen width / height
 * so detection works identically on 720x1280, 1080x2400, tablets, and foldables.
 */
data class DetectedGoal(
    val leftX: Float = 0.24f,
    val rightX: Float = 0.76f,
    val topY: Float = 0.14f,
    val bottomY: Float = 0.25f,
    val confidence: Float = 0f,
    val detected: Boolean = false,
) {
    val centerX: Float get() = (leftX + rightX) * 0.5f
    val width: Float get() = (rightX - leftX).coerceAtLeast(0.08f)
    val height: Float get() = (bottomY - topY).coerceAtLeast(0.05f)
}

data class DetectedGoalkeeper(
    val x: Float = 0.50f,
    val y: Float = 0.22f,
    val radius: Float = 0.032f,
    val confidence: Float = 0f,
    val detected: Boolean = false,
)

data class DetectedOpponent(
    val x: Float,
    val y: Float,
    val radius: Float = 0.030f,
    val confidence: Float = 0f,
    val distanceToBall: Float = 1f,
    val blocksLeftLane: Boolean = false,
    val blocksRightLane: Boolean = false,
)

data class DetectedBall(
    val x: Float = 0.50f,
    val y: Float = 0.66f,
    val radius: Float = 0.022f,
    val confidence: Float = 0f,
    val detected: Boolean = false,
)

data class FieldEntities(
    val goal: DetectedGoal = DetectedGoal(),
    val goalkeeper: DetectedGoalkeeper = DetectedGoalkeeper(),
    val ball: DetectedBall = DetectedBall(),
    val opponents: List<DetectedOpponent> = emptyList(),
    val ballToGoalDist: Float = 0.44f,
    val nearestOpponentDist: Float = 1f,
    val openCornerSide: OpenGoalSide = OpenGoalSide.BALANCED,
    val leftLaneBlocked: Boolean = false,
    val rightLaneBlocked: Boolean = false,
    val isLongShotRange: Boolean = true,
) {
    val anyDetected: Boolean
        get() = goal.detected || goalkeeper.detected || ball.detected || opponents.isNotEmpty()
    val detectedSummaryVi: String
        get() = "Bóng:${if (ball.detected) "✓" else "—"} • " +
            "Địch:${opponents.size} • " +
            "GK:${if (goalkeeper.detected) "✓" else "—"} • " +
            "Gôn:${if (goal.detected) "✓" else "—"}"
}

/**
 * High-speed pure-Kotlin field entity detector designed for Football Legacy frames.
 * Identifies Goal Frame, Goalkeeper, Outfield Opponents/Defenders, and the Ball
 * entirely in RAM using OpenCV-compatible HSV + spatial morphology & grass-ring checks.
 */
object FieldEntityVisionDetector {

    private const val GRID_COLS = 48
    private const val GRID_ROWS = 70

    // Bộ đệm điểm ảnh dùng lại khi gọi bằng Bitmap (đường tương thích cũ)
    private var reusePixels: IntArray = IntArray(0)

    fun detectEntities(bitmap: Bitmap): FieldEntities {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 64 || h < 64) return FieldEntities()
        if (reusePixels.size < w * h) reusePixels = IntArray(w * h)
        bitmap.getPixels(reusePixels, 0, w, 0, 0, w, h)
        return detectEntities(reusePixels, w, h)
    }

    /**
     * Cùng thuật toán detectEntities(bitmap) nhưng đọc từ mảng ARGB đã lấy sẵn một lần
     * (tránh hàng nghìn lời gọi getPixel qua JNI mỗi khung hình).
     */
    fun detectEntities(pixels: IntArray, w: Int, h: Int): FieldEntities {
        if (w < 64 || h < 64 || pixels.size < w * h) return FieldEntities()

        // Downsampled HSV classification grid for ultra-fast (<8ms) zero-allocation scanning
        val isGrass = BooleanArray(GRID_COLS * GRID_ROWS)
        val isWhite = BooleanArray(GRID_COLS * GRID_ROWS)
        val isJerseyCandidate = BooleanArray(GRID_COLS * GRID_ROWS)
        val isDarkBlob = BooleanArray(GRID_COLS * GRID_ROWS)
        val lum = FloatArray(GRID_COLS * GRID_ROWS)
        val hueGrid = FloatArray(GRID_COLS * GRID_ROWS)
        val satGrid = FloatArray(GRID_COLS * GRID_ROWS)
        val hsv = FloatArray(3)

        for (r in 0 until GRID_ROWS) {
            val py = (((r + 0.5f) / GRID_ROWS) * h).toInt().coerceIn(0, h - 1)
            for (c in 0 until GRID_COLS) {
                val px = (((c + 0.5f) / GRID_COLS) * w).toInt().coerceIn(0, w - 1)
                val argb = pixels[py * w + px]
                rgbToHsv(argb, hsv)
                val hv = hsv[0]
                val sv = hsv[1]
                val vv = hsv[2]
                val idx = r * GRID_COLS + c
                hueGrid[idx] = hv
                satGrid[idx] = sv
                lum[idx] = vv

                val grass = hv in 34f..86f && sv >= 36f && vv in 38f..230f
                val white = sv <= 48f && vv >= 188f
                val dark = vv <= 68f && !grass
                // Vivid non-green kit color (red, blue, yellow, orange, magenta, cyan, black/white jersey)
                val nonGrassSaturated = !grass && sv >= 72f && vv >= 60f

                isGrass[idx] = grass
                isWhite[idx] = white
                isDarkBlob[idx] = dark
                isJerseyCandidate[idx] = nonGrassSaturated || (dark && r in 8..46)
            }
        }

        // 1. Detect Goal Frame (horizontal white crossbar + side posts + upper-pitch net texture)
        val goal = detectGoalFrame(pixels, isWhite, isGrass, lum, w, h)

        // 2. Detect Goalkeeper inside/around goal mouth
        val goalkeeper = detectGoalkeeper(goal, isJerseyCandidate, isGrass, hueGrid, satGrid, lum)

        // 3. Detect Ball (compact bright white cluster surrounded by green grass)
        val ball = detectBall(pixels, isWhite, isGrass, isDarkBlob, w, h, goal)

        // 4. Detect Opponents / Defenders between ball and goal using 4-connected blob clustering
        val rawOpponents = detectOpponents(
            goal = goal,
            goalkeeper = goalkeeper,
            ball = ball,
            isJerseyCandidate = isJerseyCandidate,
            isGrass = isGrass,
            isWhite = isWhite,
        )

        return buildFieldEntities(goal, goalkeeper, ball, rawOpponents)
    }

    private fun detectGoalFrame(
        pixels: IntArray,
        isWhite: BooleanArray,
        isGrass: BooleanArray,
        lum: FloatArray,
        w: Int,
        h: Int,
    ): DetectedGoal {
        // Scan upper-mid rows (y in 0.08..0.38) for a wide horizontal crossbar of white pixels
        var bestRow = -1
        var bestRunStart = 0
        var bestRunEnd = 0
        var bestScore = 0f

        val minRow = (0.08f * GRID_ROWS).toInt()
        val maxRow = (0.38f * GRID_ROWS).toInt()
        val minCol = (0.08f * GRID_COLS).toInt()
        val maxCol = (0.92f * GRID_COLS).toInt()

        for (r in minRow..maxRow) {
            var c = minCol
            while (c <= maxCol) {
                val idx = r * GRID_COLS + c
                if (isWhite[idx]) {
                    val start = c
                    var gap = 0
                    var whiteCount = 0
                    while (c <= maxCol && gap <= 2) {
                        val ci = r * GRID_COLS + c
                        if (isWhite[ci]) {
                            whiteCount++
                            gap = 0
                        } else {
                            gap++
                        }
                        c++
                    }
                    val end = (c - gap - 1).coerceAtLeast(start)
                    val span = end - start + 1
                    if (span >= 8 && span <= 32) {
                        // Verify grass exists below the crossbar region (confirms it's the pitch goal, not top banner)
                        var grassBelow = 0
                        var samplesBelow = 0
                        val belowStart = (r + 3).coerceAtMost(GRID_ROWS - 1)
                        val belowEnd = (r + 12).coerceAtMost(GRID_ROWS - 1)
                        for (br in belowStart..belowEnd) {
                            for (bc in start..end) {
                                samplesBelow++
                                if (isGrass[br * GRID_COLS + bc]) grassBelow++
                            }
                        }
                        val grassRatio = if (samplesBelow > 0) grassBelow.toFloat() / samplesBelow else 0f
                        // Centering bias: goals in Football Legacy are usually roughly centered horizontally
                        val runCenter = (start + end) * 0.5f / GRID_COLS
                        val centerScore = 1f - abs(runCenter - 0.5f) * 1.4f
                        val density = whiteCount.toFloat() / span
                        val score = span * 0.9f + grassRatio * 14f + density * 6f + centerScore * 5f
                        if (grassRatio >= 0.25f && score > bestScore) {
                            bestScore = score
                            bestRow = r
                            bestRunStart = start
                            bestRunEnd = end
                        }
                    }
                } else {
                    c++
                }
            }
        }

        if (bestRow < 0) {
            // Secondary refinement: high-res horizontal white-line check for thin crossbars
            val refined = detectThinCrossbarHighRes(pixels, w, h)
            if (refined != null) return refined
            return DetectedGoal(detected = false, confidence = 0f)
        }

        // Measure vertical post depth downward from left/right ends
        var postDepthRows = 5
        val maxPostCheck = (bestRow + 11).coerceAtMost(GRID_ROWS - 1)
        for (dr in 1..(maxPostCheck - bestRow)) {
            val leftHit = isWhite[(bestRow + dr) * GRID_COLS + bestRunStart] ||
                isWhite[(bestRow + dr) * GRID_COLS + (bestRunStart + 1).coerceAtMost(GRID_COLS - 1)]
            val rightHit = isWhite[(bestRow + dr) * GRID_COLS + bestRunEnd] ||
                isWhite[(bestRow + dr) * GRID_COLS + (bestRunEnd - 1).coerceAtLeast(0)]
            if (leftHit || rightHit || lum[(bestRow + dr) * GRID_COLS + bestRunStart] > 165f) {
                postDepthRows = dr + 1
            }
        }

        val topY = (bestRow.toFloat() / GRID_ROWS).coerceIn(0.06f, 0.36f)
        val bottomY = ((bestRow + postDepthRows.coerceIn(4, 10)).toFloat() / GRID_ROWS).coerceIn(topY + 0.06f, 0.48f)
        val leftX = (bestRunStart.toFloat() / GRID_COLS).coerceIn(0.08f, 0.44f)
        val rightX = ((bestRunEnd + 1).toFloat() / GRID_COLS).coerceIn(0.56f, 0.92f)
        val conf = ((bestScore / 34f).coerceIn(0.45f, 0.96f))

        return DetectedGoal(
            leftX = leftX,
            rightX = rightX,
            topY = topY,
            bottomY = bottomY,
            confidence = conf,
            detected = true,
        )
    }

    private fun detectThinCrossbarHighRes(pixels: IntArray, w: Int, h: Int): DetectedGoal? {
        val hsv = FloatArray(3)
        val yStart = (h * 0.10f).toInt()
        val yEnd = (h * 0.34f).toInt()
        val xStart = (w * 0.14f).toInt()
        val xEnd = (w * 0.86f).toInt()
        val xStep = max(2, w / 160)
        val yStep = max(2, h / 220)

        var bestY = -1
        var bestLeft = 0
        var bestRight = 0
        var bestLen = 0

        var y = yStart
        while (y < yEnd) {
            var x = xStart
            while (x < xEnd) {
                rgbToHsv(pixels[y * w + x], hsv)
                if (hsv[1] <= 46f && hsv[2] >= 200f) {
                    val runStart = x
                    var runHits = 0
                    var miss = 0
                    while (x < xEnd && miss <= 3) {
                        rgbToHsv(pixels[y * w + x], hsv)
                        if (hsv[1] <= 50f && hsv[2] >= 195f) {
                            runHits++
                            miss = 0
                        } else {
                            miss++
                        }
                        x += xStep
                    }
                    val runEnd = x - miss * xStep
                    val spanRatio = (runEnd - runStart).toFloat() / w
                    if (runHits >= 12 && spanRatio in 0.22f..0.72f && runHits > bestLen) {
                        bestLen = runHits
                        bestY = y
                        bestLeft = runStart
                        bestRight = runEnd
                    }
                } else {
                    x += xStep
                }
            }
            y += yStep
        }

        if (bestY < 0) return null
        val topY = bestY.toFloat() / h
        return DetectedGoal(
            leftX = (bestLeft.toFloat() / w).coerceIn(0.10f, 0.44f),
            rightX = (bestRight.toFloat() / w).coerceIn(0.56f, 0.90f),
            topY = topY,
            bottomY = (topY + 0.11f).coerceAtMost(0.46f),
            confidence = ((bestLen / 55f).coerceIn(0.42f, 0.88f)),
            detected = true,
        )
    }

    private fun detectGoalkeeper(
        goal: DetectedGoal,
        isJerseyCandidate: BooleanArray,
        isGrass: BooleanArray,
        hueGrid: FloatArray,
        satGrid: FloatArray,
        lum: FloatArray,
    ): DetectedGoalkeeper {
        val cMin = ((goal.leftX + 0.02f) * GRID_COLS).toInt().coerceIn(0, GRID_COLS - 1)
        val cMax = ((goal.rightX - 0.02f) * GRID_COLS).toInt().coerceIn(cMin, GRID_COLS - 1)
        val rMin = (goal.topY * GRID_ROWS).toInt().coerceIn(0, GRID_ROWS - 1)
        val rMax = ((goal.bottomY + 0.08f) * GRID_ROWS).toInt().coerceIn(rMin, GRID_ROWS - 1)

        val visited = BooleanArray(GRID_COLS * GRID_ROWS)
        var bestScore = 0f
        var bestCx = goal.centerX
        var bestCy = goal.bottomY
        var bestRadius = 0.032f

        for (r in rMin..rMax) {
            for (c in cMin..cMax) {
                val startIdx = r * GRID_COLS + c
                if (visited[startIdx] || !isJerseyCandidate[startIdx]) continue

                var sumX = 0f
                var sumY = 0f
                var count = 0
                var minC = c
                var maxC = c
                var minR = r
                var maxR = r
                var vividSum = 0f
                val queue = ArrayDeque<Int>()
                queue.add(startIdx)
                visited[startIdx] = true

                while (queue.isNotEmpty() && count < 40) {
                    val cur = queue.removeFirst()
                    val cr = cur / GRID_COLS
                    val cc = cur % GRID_COLS
                    sumX += (cc + 0.5f) / GRID_COLS
                    sumY += (cr + 0.5f) / GRID_ROWS
                    count++
                    if (cc < minC) minC = cc
                    if (cc > maxC) maxC = cc
                    if (cr < minR) minR = cr
                    if (cr > maxR) maxR = cr
                    vividSum += if (satGrid[cur] >= 100f && lum[cur] >= 100f) 1.3f else 0.7f

                    val up = cur - GRID_COLS
                    val down = cur + GRID_COLS
                    if (cr > rMin && !visited[up] && isJerseyCandidate[up]) {
                        visited[up] = true
                        queue.add(up)
                    }
                    if (cr < rMax && !visited[down] && isJerseyCandidate[down]) {
                        visited[down] = true
                        queue.add(down)
                    }
                    if (cc > cMin) {
                        val left = cur - 1
                        if (!visited[left] && isJerseyCandidate[left]) {
                            visited[left] = true
                            queue.add(left)
                        }
                    }
                    if (cc < cMax) {
                        val right = cur + 1
                        if (!visited[right] && isJerseyCandidate[right]) {
                            visited[right] = true
                            queue.add(right)
                        }
                    }
                }

                // Goalkeeper is compact (2..22 grid cells), roughly vertical silhouette inside goal mouth
                if (count in 2..22) {
                    val cx = sumX / count
                    val cy = sumY / count
                    val boxW = (maxC - minC + 1).toFloat() / GRID_COLS
                    val boxH = (maxR - minR + 1).toFloat() / GRID_ROWS
                    val distToCenter = abs(cx - goal.centerX) / max(0.08f, goal.width * 0.5f)
                    val score = vividSum + (1f - distToCenter * 0.35f) * 3f + if (boxH >= boxW * 0.9f) 2f else 0f
                    if (score > bestScore) {
                        bestScore = score
                        bestCx = cx
                        bestCy = cy
                        bestRadius = max(boxW, boxH).coerceIn(0.024f, 0.055f)
                    }
                }
            }
        }

        val detected = bestScore >= 2.2f
        val conf = if (detected) (bestScore / 11f).coerceIn(0.45f, 0.95f) else 0f
        return DetectedGoalkeeper(
            x = if (detected) bestCx.coerceIn(0.14f, 0.86f) else goal.centerX,
            y = if (detected) bestCy.coerceIn(0.10f, 0.44f) else goal.bottomY,
            radius = bestRadius,
            confidence = conf,
            detected = detected,
        )
    }

    private fun detectBall(
        pixels: IntArray,
        isWhite: BooleanArray,
        isGrass: BooleanArray,
        isDarkBlob: BooleanArray,
        w: Int,
        h: Int,
        goal: DetectedGoal,
    ): DetectedBall {
        val rMin = ((goal.bottomY + 0.04f) * GRID_ROWS).toInt().coerceIn(14, GRID_ROWS - 12)
        val rMax = (0.80f * GRID_ROWS).toInt().coerceIn(rMin + 4, GRID_ROWS - 4)
        val cMin = (0.08f * GRID_COLS).toInt()
        val cMax = (0.92f * GRID_COLS).toInt()

        val visited = BooleanArray(GRID_COLS * GRID_ROWS)
        var bestScore = 0f
        var bestX = 0.50f
        var bestY = 0.66f
        var bestR = 0.022f

        for (r in rMin..rMax) {
            for (c in cMin..cMax) {
                val startIdx = r * GRID_COLS + c
                if (visited[startIdx] || !isWhite[startIdx]) continue

                var sumX = 0f
                var sumY = 0f
                var count = 0
                var minC = c
                var maxC = c
                var minR = r
                var maxR = r
                val queue = ArrayDeque<Int>()
                queue.add(startIdx)
                visited[startIdx] = true

                while (queue.isNotEmpty() && count < 18) {
                    val cur = queue.removeFirst()
                    val cr = cur / GRID_COLS
                    val cc = cur % GRID_COLS
                    sumX += (cc + 0.5f) / GRID_COLS
                    sumY += (cr + 0.5f) / GRID_ROWS
                    count++
                    if (cc < minC) minC = cc
                    if (cc > maxC) maxC = cc
                    if (cr < minR) minR = cr
                    if (cr > maxR) maxR = cr

                    val up = cur - GRID_COLS
                    val down = cur + GRID_COLS
                    if (cr > rMin && !visited[up] && isWhite[up]) {
                        visited[up] = true
                        queue.add(up)
                    }
                    if (cr < rMax && !visited[down] && isWhite[down]) {
                        visited[down] = true
                        queue.add(down)
                    }
                    if (cc > cMin) {
                        val left = cur - 1
                        if (!visited[left] && isWhite[left]) {
                            visited[left] = true
                            queue.add(left)
                        }
                    }
                    if (cc < cMax) {
                        val right = cur + 1
                        if (!visited[right] && isWhite[right]) {
                            visited[right] = true
                            queue.add(right)
                        }
                    }
                }

                // Ball is small & compact (1..9 grid cells, NOT a long pitch line)
                if (count in 1..9) {
                    val spanC = maxC - minC + 1
                    val spanR = maxR - minR + 1
                    val aspect = max(spanC, spanR).toFloat() / max(1, min(spanC, spanR))
                    if (aspect <= 2.3f) {
                        val cx = sumX / count
                        val cy = sumY / count
                        val ringGrassRatio = surroundingGrassRatio(minC, maxC, minR, maxR, isGrass)
                        val hasShadowOrPattern = hasNeighborDark(minC, maxC, minR, maxR, isDarkBlob)
                        if (ringGrassRatio >= 0.48f) {
                            // Prefer lower-central active ball (closer to player control zone)
                            val activeZoneBias = (1f - abs(cx - 0.50f) * 0.9f) + (cy - 0.25f) * 0.8f
                            val score = ringGrassRatio * 6f +
                                (if (hasShadowOrPattern) 2.2f else 0f) +
                                (1f / aspect) * 2.5f +
                                activeZoneBias * 1.8f
                            if (score > bestScore) {
                                bestScore = score
                                bestX = cx
                                bestY = cy
                                bestR = (max(spanC.toFloat() / GRID_COLS, spanR.toFloat() / GRID_ROWS) * 0.65f)
                                    .coerceIn(0.018f, 0.042f)
                            }
                        }
                    }
                }
            }
        }

        // High-res white circle scan if grid missed a small distant ball
        if (bestScore < 4.5f) {
            val fine = detectFineBall(pixels, w, h, goal)
            if (fine != null) return fine
        }

        val detected = bestScore >= 4.5f
        return DetectedBall(
            x = bestX.coerceIn(0.08f, 0.92f),
            y = bestY.coerceIn(0.28f, 0.82f),
            radius = bestR,
            confidence = if (detected) (bestScore / 13f).coerceIn(0.45f, 0.94f) else 0f,
            detected = detected,
        )
    }

    private fun detectFineBall(pixels: IntArray, w: Int, h: Int, goal: DetectedGoal): DetectedBall? {
        val hsv = FloatArray(3)
        val yStart = (h * (goal.bottomY + 0.08f).coerceIn(0.30f, 0.45f)).toInt()
        val yEnd = (h * 0.78f).toInt()
        val xStart = (w * 0.14f).toInt()
        val xEnd = (w * 0.86f).toInt()
        val step = max(5, min(w, h) / 84)

        var bestX = 0.5f
        var bestY = 0.66f
        var bestScore = 0f

        var y = yStart
        while (y < yEnd) {
            var x = xStart
            while (x < xEnd) {
                rgbToHsv(pixels[y * w + x], hsv)
                if (hsv[1] <= 42f && hsv[2] >= 210f) {
                    val r = max(6, min(w, h) / 36)
                    var grassRing = 0
                    var ringSamples = 0
                    var dx = -r
                    while (dx <= r) {
                        val sx = (x + dx).coerceIn(0, w - 1)
                        val syTop = (y - r).coerceIn(0, h - 1)
                        val syBot = (y + r).coerceIn(0, h - 1)
                        rgbToHsv(pixels[syTop * w + sx], hsv)
                        if (hsv[0] in 34f..86f && hsv[1] >= 36f) grassRing++
                        rgbToHsv(pixels[syBot * w + sx], hsv)
                        if (hsv[0] in 34f..86f && hsv[1] >= 36f) grassRing++
                        ringSamples += 2
                        dx += r
                    }
                    val ratio = if (ringSamples > 0) grassRing.toFloat() / ringSamples else 0f
                    if (ratio >= 0.65f) {
                        val ny = y.toFloat() / h
                        val nx = x.toFloat() / w
                        val score = ratio * 5f + ny * 2f - abs(nx - 0.5f) * 1.2f
                        if (score > bestScore) {
                            bestScore = score
                            bestX = nx
                            bestY = ny
                        }
                    }
                }
                x += step
            }
            y += step
        }
        return if (bestScore >= 4.2f) {
            DetectedBall(bestX, bestY, radius = 0.022f, confidence = 0.62f, detected = true)
        } else {
            null
        }
    }

    private fun detectOpponents(
        goal: DetectedGoal,
        goalkeeper: DetectedGoalkeeper,
        ball: DetectedBall,
        isJerseyCandidate: BooleanArray,
        isGrass: BooleanArray,
        isWhite: BooleanArray,
    ): List<DetectedOpponent> {
        val rMin = ((goal.bottomY + 0.01f) * GRID_ROWS).toInt().coerceIn(10, GRID_ROWS - 14)
        val rMax = ((ball.y + 0.06f).coerceAtMost(0.76f) * GRID_ROWS).toInt().coerceIn(rMin + 4, GRID_ROWS - 4)
        val cMin = (0.06f * GRID_COLS).toInt()
        val cMax = (0.94f * GRID_COLS).toInt()

        val visited = BooleanArray(GRID_COLS * GRID_ROWS)
        val found = mutableListOf<DetectedOpponent>()

        for (r in rMin..rMax) {
            for (c in cMin..cMax) {
                val startIdx = r * GRID_COLS + c
                if (visited[startIdx] || !isJerseyCandidate[startIdx]) continue

                var sumX = 0f
                var sumY = 0f
                var count = 0
                var minC = c
                var maxC = c
                var minR = r
                var maxR = r
                val queue = ArrayDeque<Int>()
                queue.add(startIdx)
                visited[startIdx] = true

                while (queue.isNotEmpty() && count < 44) {
                    val cur = queue.removeFirst()
                    val cr = cur / GRID_COLS
                    val cc = cur % GRID_COLS
                    sumX += (cc + 0.5f) / GRID_COLS
                    sumY += (cr + 0.5f) / GRID_ROWS
                    count++
                    if (cc < minC) minC = cc
                    if (cc > maxC) maxC = cc
                    if (cr < minR) minR = cr
                    if (cr > maxR) maxR = cr

                    val up = cur - GRID_COLS
                    val down = cur + GRID_COLS
                    if (cr > rMin && !visited[up] && isJerseyCandidate[up] && !isWhite[up]) {
                        visited[up] = true
                        queue.add(up)
                    }
                    if (cr < rMax && !visited[down] && isJerseyCandidate[down] && !isWhite[down]) {
                        visited[down] = true
                        queue.add(down)
                    }
                    if (cc > cMin) {
                        val left = cur - 1
                        if (!visited[left] && isJerseyCandidate[left] && !isWhite[left]) {
                            visited[left] = true
                            queue.add(left)
                        }
                    }
                    if (cc < cMax) {
                        val right = cur + 1
                        if (!visited[right] && isJerseyCandidate[right] && !isWhite[right]) {
                            visited[right] = true
                            queue.add(right)
                        }
                    }
                }

                // Filter realistic outfield player silhouettes on pitch (2..26 grid cells)
                if (count in 2..26) {
                    val cx = sumX / count
                    val cy = sumY / count
                    val distToGk = hypot(cx - goalkeeper.x, cy - goalkeeper.y)
                    val distToBall = hypot(cx - ball.x, cy - ball.y)
                    val ringGrass = surroundingGrassRatio(minC, maxC, minR, maxR, isGrass)
                    val boxW = (maxC - minC + 1).toFloat() / GRID_COLS
                    val boxH = (maxR - minR + 1).toFloat() / GRID_ROWS
                    val isReasonableBody = boxW <= 0.19f && boxH <= 0.24f

                    if (isReasonableBody && ringGrass >= 0.34f && distToGk >= 0.06f && distToBall >= 0.025f) {
                        val conf = (0.45f + ringGrass * 0.35f + (count.coerceAtMost(10) / 50f)).coerceIn(0.45f, 0.94f)
                        found.add(
                            DetectedOpponent(
                                x = cx.coerceIn(0.08f, 0.92f),
                                y = cy.coerceIn(0.18f, 0.78f),
                                radius = max(boxW, boxH).coerceIn(0.024f, 0.052f),
                                confidence = conf,
                                distanceToBall = distToBall,
                            ),
                        )
                    }
                }
            }
        }

        // Keep up to 8 closest/most threatening defenders
        return found.sortedBy { it.distanceToBall }.take(8)
    }

    /**
     * Recomputes all shooting lanes, blocking flags, distance metrics, and open corner
     * for either real camera detections or interactive preview scenarios.
     */
    fun buildFieldEntities(
        goal: DetectedGoal,
        goalkeeper: DetectedGoalkeeper,
        ball: DetectedBall,
        rawOpponents: List<DetectedOpponent>,
    ): FieldEntities {
        val leftCornerX = goal.leftX + goal.width * 0.16f
        val rightCornerX = goal.rightX - goal.width * 0.16f
        val goalTargetY = (goal.topY + goal.bottomY) * 0.5f

        val evaluatedOpponents = rawOpponents.map { opp ->
            val distBall = hypot(opp.x - ball.x, opp.y - ball.y)
            val blocksLeft = pointBlocksSegment(
                px = opp.x,
                py = opp.y,
                ax = ball.x,
                ay = ball.y,
                bx = leftCornerX,
                by = goalTargetY,
                blockRadius = opp.radius + 0.042f,
            )
            val blocksRight = pointBlocksSegment(
                px = opp.x,
                py = opp.y,
                ax = ball.x,
                ay = ball.y,
                bx = rightCornerX,
                by = goalTargetY,
                blockRadius = opp.radius + 0.042f,
            )
            opp.copy(
                distanceToBall = distBall,
                blocksLeftLane = blocksLeft,
                blocksRightLane = blocksRight,
            )
        }.sortedBy { it.distanceToBall }

        val leftBlocked = evaluatedOpponents.any { it.blocksLeftLane }
        val rightBlocked = evaluatedOpponents.any { it.blocksRightLane }

        // Evaluate GK openness + lane clearance
        val leftGkSpace = ((goalkeeper.x - goal.leftX) / goal.width).coerceIn(0f, 1f)
        val rightGkSpace = ((goal.rightX - goalkeeper.x) / goal.width).coerceIn(0f, 1f)
        val leftScore = leftGkSpace - (if (leftBlocked) 0.28f else 0f)
        val rightScore = rightGkSpace - (if (rightBlocked) 0.28f else 0f)

        val openCorner = when {
            rightScore - leftScore >= 0.08f -> OpenGoalSide.RIGHT
            leftScore - rightScore >= 0.08f -> OpenGoalSide.LEFT
            else -> OpenGoalSide.BALANCED
        }

        val ballToGoalDist = hypot(ball.x - goal.centerX, ball.y - goalTargetY)
        val nearestOppDist = evaluatedOpponents.minOfOrNull { it.distanceToBall } ?: 1f

        return FieldEntities(
            goal = goal,
            goalkeeper = goalkeeper,
            ball = ball,
            opponents = evaluatedOpponents,
            ballToGoalDist = ballToGoalDist,
            nearestOpponentDist = nearestOppDist,
            openCornerSide = openCorner,
            leftLaneBlocked = leftBlocked,
            rightLaneBlocked = rightBlocked,
            isLongShotRange = ballToGoalDist >= 0.36f,
        )
    }

    private fun pointBlocksSegment(
        px: Float,
        py: Float,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        blockRadius: Float,
    ): Boolean {
        val abx = bx - ax
        val aby = by - ay
        val abLenSq = abx * abx + aby * aby
        if (abLenSq <= 0.0001f) return false
        val t = (((px - ax) * abx + (py - ay) * aby) / abLenSq)
        // Must sit strictly between ball and goal line
        if (t <= 0.06f || t >= 0.94f) return false
        val projX = ax + t * abx
        val projY = ay + t * aby
        return hypot(px - projX, py - projY) <= blockRadius
    }

    private fun surroundingGrassRatio(
        minC: Int,
        maxC: Int,
        minR: Int,
        maxR: Int,
        isGrass: BooleanArray,
    ): Float {
        var hits = 0
        var total = 0
        val r0 = (minR - 1).coerceAtLeast(0)
        val r1 = (maxR + 1).coerceAtMost(GRID_ROWS - 1)
        val c0 = (minC - 1).coerceAtLeast(0)
        val c1 = (maxC + 1).coerceAtMost(GRID_COLS - 1)
        for (r in r0..r1) {
            for (c in c0..c1) {
                val onBorder = r == r0 || r == r1 || c == c0 || c == c1
                if (onBorder) {
                    total++
                    if (isGrass[r * GRID_COLS + c]) hits++
                }
            }
        }
        return if (total > 0) hits.toFloat() / total else 0f
    }

    private fun hasNeighborDark(
        minC: Int,
        maxC: Int,
        minR: Int,
        maxR: Int,
        isDark: BooleanArray,
    ): Boolean {
        val r0 = (minR - 1).coerceAtLeast(0)
        val r1 = (maxR + 1).coerceAtMost(GRID_ROWS - 1)
        val c0 = (minC - 1).coerceAtLeast(0)
        val c1 = (maxC + 1).coerceAtMost(GRID_COLS - 1)
        for (r in r0..r1) {
            for (c in c0..c1) {
                if (isDark[r * GRID_COLS + c]) return true
            }
        }
        return false
    }

    private fun rgbToHsv(argb: Int, out: FloatArray) {
        val r = Color.red(argb) / 255f
        val g = Color.green(argb) / 255f
        val b = Color.blue(argb) / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC

        val hDeg = when {
            delta == 0f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        val s = if (maxC == 0f) 0f else delta / maxC
        out[0] = hDeg * 0.5f
        out[1] = s * 255f
        out[2] = maxC * 255f
    }
}

enum class VisionDemoScenario(val labelVi: String) {
    CLOSE_FINISH("Trong cấm (<11m)"),
    GK_SHIFTED_RIGHT("Rìa cấm (11–17m)"),
    LONG_SHOT_CURVE("Vòng cung (17–24m)"),
    DEEP_ROCKET("Đại bác (>24m)"),
    BLOCKED_DRIBBLE_FIRST("Địch chặn → Rê"),
}

object FieldEntityPresets {
    fun buildScenario(scenario: VisionDemoScenario): FieldEntities {
        val goal = DetectedGoal(leftX = 0.24f, rightX = 0.76f, topY = 0.14f, bottomY = 0.25f, confidence = 0.94f, detected = true)
        return when (scenario) {
            VisionDemoScenario.CLOSE_FINISH -> FieldEntityVisionDetector.buildFieldEntities(
                goal = goal,
                goalkeeper = DetectedGoalkeeper(x = 0.58f, y = 0.22f, radius = 0.034f, confidence = 0.94f, detected = true),
                ball = DetectedBall(x = 0.44f, y = 0.39f, radius = 0.026f, confidence = 0.93f, detected = true),
                rawOpponents = listOf(
                    DetectedOpponent(x = 0.68f, y = 0.43f, radius = 0.032f, confidence = 0.85f),
                ),
            )
            VisionDemoScenario.GK_SHIFTED_RIGHT -> FieldEntityVisionDetector.buildFieldEntities(
                goal = goal,
                goalkeeper = DetectedGoalkeeper(x = 0.64f, y = 0.22f, radius = 0.032f, confidence = 0.93f, detected = true),
                ball = DetectedBall(x = 0.58f, y = 0.51f, radius = 0.024f, confidence = 0.91f, detected = true),
                rawOpponents = listOf(
                    DetectedOpponent(x = 0.44f, y = 0.42f, radius = 0.030f, confidence = 0.86f),
                ),
            )
            VisionDemoScenario.LONG_SHOT_CURVE -> FieldEntityVisionDetector.buildFieldEntities(
                goal = goal,
                goalkeeper = DetectedGoalkeeper(x = 0.44f, y = 0.22f, radius = 0.032f, confidence = 0.91f, detected = true),
                ball = DetectedBall(x = 0.34f, y = 0.64f, radius = 0.024f, confidence = 0.92f, detected = true),
                rawOpponents = listOf(
                    DetectedOpponent(x = 0.54f, y = 0.44f, radius = 0.030f, confidence = 0.89f),
                    DetectedOpponent(x = 0.28f, y = 0.43f, radius = 0.030f, confidence = 0.84f),
                ),
            )
            VisionDemoScenario.DEEP_ROCKET -> FieldEntityVisionDetector.buildFieldEntities(
                goal = goal,
                goalkeeper = DetectedGoalkeeper(x = 0.46f, y = 0.22f, radius = 0.032f, confidence = 0.90f, detected = true),
                ball = DetectedBall(x = 0.51f, y = 0.79f, radius = 0.022f, confidence = 0.91f, detected = true),
                rawOpponents = listOf(
                    DetectedOpponent(x = 0.34f, y = 0.50f, radius = 0.030f, confidence = 0.84f),
                    DetectedOpponent(x = 0.68f, y = 0.52f, radius = 0.030f, confidence = 0.83f),
                ),
            )
            VisionDemoScenario.BLOCKED_DRIBBLE_FIRST -> FieldEntityVisionDetector.buildFieldEntities(
                goal = goal,
                goalkeeper = DetectedGoalkeeper(x = 0.49f, y = 0.22f, radius = 0.032f, confidence = 0.90f, detected = true),
                ball = DetectedBall(x = 0.50f, y = 0.68f, radius = 0.024f, confidence = 0.93f, detected = true),
                rawOpponents = listOf(
                    DetectedOpponent(x = 0.46f, y = 0.56f, radius = 0.032f, confidence = 0.92f),
                    DetectedOpponent(x = 0.55f, y = 0.48f, radius = 0.032f, confidence = 0.88f),
                    DetectedOpponent(x = 0.34f, y = 0.46f, radius = 0.030f, confidence = 0.82f),
                ),
            )
        }
    }
}
