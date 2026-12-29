package com.example.pipeline

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.ExtractedFrame
import com.example.model.VideoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class ExtractedVideoBundle(
    val metadata: VideoMetadata,
    val frames: List<ExtractedFrame>,
    val averageMotion: Float,
)

class VideoFrameExtractor(private val context: Context) {

    suspend fun extract(
        uri: Uri,
        frameCount: Int = DEFAULT_FRAME_COUNT,
        maxDimension: Int = MAX_FRAME_DIM,
    ): ExtractedVideoBundle = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(uri)
        val fileSizeBytes = resolveFileSize(uri)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(500L)
                ?: 1000L
            val width = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()
                ?: 0
            val height = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()
                ?: 0

            val safeCount = frameCount.coerceIn(3, 8)
            val stepMs = if (safeCount > 1) {
                max(100L, (durationMs - 200L) / (safeCount - 1))
            } else durationMs

            val extracted = mutableListOf<ExtractedFrame>()
            var previousSample: IntArray? = null
            var motionSum = 0f

            for (i in 0 until safeCount) {
                val timestampMs = min(durationMs - 50L, 100L + i * stepMs).coerceAtLeast(0L)
                val raw = retriever.getFrameAtTime(
                    timestampMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: retriever.frameAtTime
                if (raw != null) {
                    val scaled = downscaleBitmap(raw, maxDimension)
                    if (scaled !== raw) {
                        raw.recycle()
                    }
                    val currentSample = sampleLuminanceGrid(scaled)
                    val motion = previousSample?.let { computeMotionDelta(it, currentSample) } ?: 0.25f
                    previousSample = currentSample
                    motionSum += motion
                    extracted += ExtractedFrame(
                        index = i,
                        timestampMs = timestampMs,
                        bitmap = scaled,
                        motionScore = motion,
                    )
                }
            }

            if (extracted.isEmpty()) {
                throw IllegalStateException("Không thể đọc khung hình từ video này. Hãy chọn định dạng MP4/WebM khác.")
            }

            val avgMotion = (motionSum / extracted.size).coerceIn(0f, 1f)
            ExtractedVideoBundle(
                metadata = VideoMetadata(
                    durationMs = durationMs,
                    width = width,
                    height = height,
                    fileSizeBytes = fileSizeBytes,
                    displayName = displayName,
                ),
                frames = extracted,
                averageMotion = avgMotion,
            )
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Safe release
            }
        }
    }

    private fun downscaleBitmap(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        val longest = max(w, h)
        if (longest <= maxDim || longest <= 0) return source
        val scale = maxDim.toFloat() / longest.toFloat()
        val targetW = (w * scale).toInt().coerceAtLeast(64)
        val targetH = (h * scale).toInt().coerceAtLeast(64)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun sampleLuminanceGrid(bitmap: Bitmap): IntArray {
        val grid = SAMPLE_GRID_SIZE
        val result = IntArray(grid * grid)
        val w = bitmap.width
        val h = bitmap.height
        var idx = 0
        for (gy in 0 until grid) {
            val py = ((gy + 0.5f) / grid * h).toInt().coerceIn(0, h - 1)
            for (gx in 0 until grid) {
                val px = ((gx + 0.5f) / grid * w).toInt().coerceIn(0, w - 1)
                val pixel = bitmap.getPixel(px, py)
                val lum = (Color.red(pixel) * 299 + Color.green(pixel) * 587 + Color.blue(pixel) * 114) / 1000
                result[idx++] = lum
            }
        }
        return result
    }

    private fun computeMotionDelta(prev: IntArray, curr: IntArray): Float {
        if (prev.size != curr.size || prev.isEmpty()) return 0f
        var diffSum = 0L
        for (i in prev.indices) {
            diffSum += abs(prev[i] - curr[i])
        }
        val avgDiff = diffSum.toFloat() / prev.size.toFloat()
        return (avgDiff / 85f).coerceIn(0f, 1f)
    }

    private fun resolveDisplayName(uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                } ?: "gameplay_video.mp4"
        } catch (_: Exception) {
            "gameplay_video.mp4"
        }
    }

    private fun resolveFileSize(uri: Uri): Long {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getLong(0) else 0L
                } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    companion object {
        const val DEFAULT_FRAME_COUNT = 6
        const val MAX_FRAME_DIM = 512
        private const val SAMPLE_GRID_SIZE = 12
    }
}
