package com.example.autoplay

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.max
import kotlin.math.min

enum class LegacyGameState(val code: String, val labelVi: String) {
    MENU_PLAY_MATCH("MENU_PLAY_MATCH", "Menu PLAY MATCH (Cam)"),
    SIMULATION("SIMULATION", "Mô phỏng trận đấu (Tím)"),
    ACTION_SHOOT("ACTION_SHOOT", "Cơ hội SÚT (Vòng đỏ)"),
    ACTION_DRIBBLE_OR_PASS("ACTION_DRIBBLE_OR_PASS", "Rê / Chuyền (Vòng vàng)"),
    ACTION_BALL_SPIN_OR_CONTINUE("ACTION_BALL_SPIN_OR_CONTINUE", "Chỉnh xoáy / Tiếp tục"),
    UNKNOWN_TRANSITION("UNKNOWN_TRANSITION", "Chuyển cảnh / Thông báo"),
}

enum class OpenGoalSide(val labelVi: String) {
    LEFT("Góc trái thoáng"),
    RIGHT("Góc phải thoáng"),
    BALANCED("Cân bằng"),
}

data class VisionMetrics(
    val state: LegacyGameState = LegacyGameState.UNKNOWN_TRANSITION,
    val orangePlayRatio: Float = 0f,
    val purpleSimRatio: Float = 0f,
    val greenPitchRatio: Float = 0f,
    val redCircleRatio: Float = 0f,
    val yellowCircleRatio: Float = 0f,
    val goalLeftGreenRatio: Float = 0f,
    val goalRightGreenRatio: Float = 0f,
    val openGoalSide: OpenGoalSide = OpenGoalSide.BALANCED,
    // Tự định vị: tâm thật của vòng điều khiển (đỏ = sút / vàng = rê-chuyền) theo tỷ lệ màn hình
    val controlCenterX: Float = 0.50f,
    val controlCenterY: Float = 0.769f,
    val controlCenterDetected: Boolean = false,
    val entities: FieldEntities = FieldEntities(),
)

/**
 * Pure-Kotlin OpenCV-compatible HSV state detector ported directly from the
 * Football Legacy 720x1280 color-region bot script.
 * OpenCV HSV scale: H in [0..180], S in [0..255], V in [0..255].
 */
object FootballLegacyVisionDetector {

    // Normalized ROI definitions from 720x1280 reference layout
    private const val REF_W = 720f
    private const val REF_H = 1280f

    // Threshold ratios derived directly from pixel counts / ROI area in the Python bot:
    // orange: 5000 / (280*60) = 0.2976 -> use 0.28 for small anti-aliasing variance across resolutions
    private const val ORANGE_THRESHOLD = 0.28f
    // purple: 60000 / (520*200) = 0.5769 -> use 0.55
    private const val PURPLE_THRESHOLD = 0.55f
    // green: 80000 / (520*500) = 0.3077 -> use 0.30
    private const val GREEN_THRESHOLD = 0.30f
    // red / yellow circle: 1500 / (320*270) = 0.01736 -> 0.014 để bắt vòng mảnh ở màn hình độ phân giải cao
    private const val CIRCLE_THRESHOLD = 0.014f

    // Bộ đệm điểm ảnh dùng lại giữa các khung hình (mỗi lúc chỉ phân tích 1 khung)
    private var reusePixels: IntArray = IntArray(0)

    private fun pixelBuffer(size: Int): IntArray {
        if (reusePixels.size < size) {
            reusePixels = IntArray(size)
        }
        return reusePixels
    }

    fun detect(bitmap: Bitmap): VisionMetrics {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return VisionMetrics()

        // Đọc toàn bộ điểm ảnh một lần và tái sử dụng bộ đệm (nhanh hơn getPixel từng điểm rất nhiều)
        val pixels = pixelBuffer(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        // 1. PLAY MATCH orange button region: y[1110..1170], x[220..500]
        val orangeRatio = measureMaskRatio(
            pixels = pixels,
            w = w,
            h = h,
            x1 = (220f / REF_W * w).toInt(),
            y1 = (1110f / REF_H * h).toInt(),
            x2 = (500f / REF_W * w).toInt(),
            y2 = (1170f / REF_H * h).toInt(),
            step = max(2, min(w, h) / 240),
        ) { hv, sv, vv ->
            hv in 5f..22f && sv >= 150f && vv >= 150f
        }

        // 2. Simulation purple background region: y[250..450], x[100..620]
        val purpleRatio = measureMaskRatio(
            pixels = pixels,
            w = w,
            h = h,
            x1 = (100f / REF_W * w).toInt(),
            y1 = (250f / REF_H * h).toInt(),
            x2 = (620f / REF_W * w).toInt(),
            y2 = (450f / REF_H * h).toInt(),
            step = max(4, min(w, h) / 140),
        ) { hv, sv, vv ->
            hv in 120f..150f && sv >= 80f && vv in 50f..200f
        }

        // 3. Pitch green region: y[300..800], x[100..620]
        val greenRatio = measureMaskRatio(
            pixels = pixels,
            w = w,
            h = h,
            x1 = (100f / REF_W * w).toInt(),
            y1 = (300f / REF_H * h).toInt(),
            x2 = (620f / REF_W * w).toInt(),
            y2 = (800f / REF_H * h).toInt(),
            step = max(5, min(w, h) / 120),
        ) { hv, sv, vv ->
            hv in 35f..85f && sv >= 40f && vv in 40f..220f
        }

        // 4. Control circle region: y[850..1120], x[200..520]
        var redCount = 0
        var yellowCount = 0
        var circleTotal = 0
        var redSumX = 0f
        var redSumY = 0f
        var yellowSumX = 0f
        var yellowSumY = 0f
        var redMinX = w
        var redMaxX = -1
        var redMinY = h
        var redMaxY = -1
        var yellowMinX = w
        var yellowMaxX = -1
        var yellowMinY = h
        var yellowMaxY = -1
        val cx1 = (200f / REF_W * w).toInt().coerceIn(0, w - 1)
        val cy1 = (850f / REF_H * h).toInt().coerceIn(0, h - 1)
        val cx2 = (520f / REF_W * w).toInt().coerceIn(cx1 + 1, w)
        val cy2 = (1120f / REF_H * h).toInt().coerceIn(cy1 + 1, h)
        val circleStep = max(2, min(w, h) / 220)
        val hsvBuf = FloatArray(3)
        val invW = 1f / w
        val invH = 1f / h

        var y = cy1
        while (y < cy2) {
            var x = cx1
            while (x < cx2) {
                val pixel = pixels[y * w + x]
                rgbToOpenCvHsv(pixel, hsvBuf)
                val hv = hsvBuf[0]
                val sv = hsvBuf[1]
                val vv = hsvBuf[2]
                if (sv >= 120f && vv >= 120f) {
                    if (hv <= 10f || hv >= 170f) {
                        redCount++
                        redSumX += x * invW
                        redSumY += y * invH
                        if (x < redMinX) redMinX = x
                        if (x > redMaxX) redMaxX = x
                        if (y < redMinY) redMinY = y
                        if (y > redMaxY) redMaxY = y
                    } else if (hv in 20f..35f) {
                        yellowCount++
                        yellowSumX += x * invW
                        yellowSumY += y * invH
                        if (x < yellowMinX) yellowMinX = x
                        if (x > yellowMaxX) yellowMaxX = x
                        if (y < yellowMinY) yellowMinY = y
                        if (y > yellowMaxY) yellowMaxY = y
                    }
                }
                circleTotal++
                x += circleStep
            }
            y += circleStep
        }

        val redRatio = if (circleTotal > 0) redCount.toFloat() / circleTotal else 0f
        val yellowRatio = if (circleTotal > 0) yellowCount.toFloat() / circleTotal else 0f

        // Tâm vòng điều khiển: chỉ tin khi vòng đủ điểm ảnh và không bị cắt ở mép vùng quét
        val useRedRing = redCount >= yellowCount
        val ringCount = if (useRedRing) redCount else yellowCount
        val ringMinX = if (useRedRing) redMinX else yellowMinX
        val ringMaxX = if (useRedRing) redMaxX else yellowMaxX
        val ringMinY = if (useRedRing) redMinY else yellowMinY
        val ringMaxY = if (useRedRing) redMaxY else yellowMaxY
        val ringClipped = ringMaxX < 0 ||
            ringMinX <= cx1 ||
            ringMaxX + circleStep >= cx2 ||
            ringMinY <= cy1 ||
            ringMaxY + circleStep >= cy2
        val controlDetected = ringCount >= 30 && !ringClipped && circleTotal > 0
        val controlCx = if (controlDetected) (if (useRedRing) redSumX else yellowSumX) / ringCount else 0.50f
        val controlCy = if (controlDetected) (if (useRedRing) redSumY else yellowSumY) / ringCount else 0.769f

        // 5. Goal-zone openness check (left vs right half of upper pitch y[280..520])
        val goalLeftGreen = measureMaskRatio(
            pixels = pixels,
            w = w,
            h = h,
            x1 = (110f / REF_W * w).toInt(),
            y1 = (280f / REF_H * h).toInt(),
            x2 = (360f / REF_W * w).toInt(),
            y2 = (520f / REF_H * h).toInt(),
            step = max(5, min(w, h) / 140),
        ) { hv, sv, vv ->
            hv in 35f..85f && sv >= 40f && vv in 40f..220f
        }
        val goalRightGreen = measureMaskRatio(
            pixels = pixels,
            w = w,
            h = h,
            x1 = (360f / REF_W * w).toInt(),
            y1 = (280f / REF_H * h).toInt(),
            x2 = (610f / REF_W * w).toInt(),
            y2 = (520f / REF_H * h).toInt(),
            step = max(5, min(w, h) / 140),
        ) { hv, sv, vv ->
            hv in 35f..85f && sv >= 40f && vv in 40f..220f
        }
        val openGoalSide = when {
            goalRightGreen - goalLeftGreen >= 0.05f -> OpenGoalSide.RIGHT
            goalLeftGreen - goalRightGreen >= 0.05f -> OpenGoalSide.LEFT
            else -> OpenGoalSide.BALANCED
        }

        val state = when {
            orangeRatio > ORANGE_THRESHOLD -> LegacyGameState.MENU_PLAY_MATCH
            purpleRatio > PURPLE_THRESHOLD -> LegacyGameState.SIMULATION
            greenRatio > GREEN_THRESHOLD -> when {
                redRatio > CIRCLE_THRESHOLD -> LegacyGameState.ACTION_SHOOT
                yellowRatio > CIRCLE_THRESHOLD -> LegacyGameState.ACTION_DRIBBLE_OR_PASS
                else -> LegacyGameState.ACTION_BALL_SPIN_OR_CONTINUE
            }
            else -> LegacyGameState.UNKNOWN_TRANSITION
        }

        // 6. Detect Ball, Opponents, Goalkeeper & Goal whenever on the live pitch
        val entities = if (greenRatio > GREEN_THRESHOLD) {
            FieldEntityVisionDetector.detectEntities(pixels, w, h)
        } else {
            FieldEntities()
        }

        val resolvedOpenSide = when {
            entities.goal.detected || entities.goalkeeper.detected || entities.opponents.isNotEmpty() ->
                entities.openCornerSide
            else -> openGoalSide
        }

        return VisionMetrics(
            state = state,
            orangePlayRatio = orangeRatio,
            purpleSimRatio = purpleRatio,
            greenPitchRatio = greenRatio,
            redCircleRatio = redRatio,
            yellowCircleRatio = yellowRatio,
            goalLeftGreenRatio = goalLeftGreen,
            goalRightGreenRatio = goalRightGreen,
            openGoalSide = resolvedOpenSide,
            controlCenterX = controlCx,
            controlCenterY = controlCy,
            controlCenterDetected = controlDetected,
            entities = entities,
        )
    }

    private inline fun measureMaskRatio(
        pixels: IntArray,
        w: Int,
        h: Int,
        x1: Int,
        y1: Int,
        x2: Int,
        y2: Int,
        step: Int,
        predicate: (h: Float, s: Float, v: Float) -> Boolean,
    ): Float {
        val sx1 = x1.coerceIn(0, w - 1)
        val sy1 = y1.coerceIn(0, h - 1)
        val sx2 = x2.coerceIn(sx1 + 1, w)
        val sy2 = y2.coerceIn(sy1 + 1, h)
        val s = max(1, step)
        val hsv = FloatArray(3)
        var hits = 0
        var total = 0

        var y = sy1
        while (y < sy2) {
            var x = sx1
            while (x < sx2) {
                rgbToOpenCvHsv(pixels[y * w + x], hsv)
                if (predicate(hsv[0], hsv[1], hsv[2])) {
                    hits++
                }
                total++
                x += s
            }
            y += s
        }
        return if (total > 0) hits.toFloat() / total else 0f
    }

    /**
     * Converts Android ARGB color to OpenCV-equivalent HSV:
     * H in [0..180], S in [0..255], V in [0..255].
     */
    private fun rgbToOpenCvHsv(argb: Int, out: FloatArray) {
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
        out[0] = hDeg * 0.5f          // 0..180 (OpenCV scale)
        out[1] = s * 255f             // 0..255
        out[2] = maxC * 255f          // 0..255
    }
}
