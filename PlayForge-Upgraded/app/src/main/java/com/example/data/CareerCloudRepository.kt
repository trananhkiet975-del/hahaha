package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class CareerCloudProfile(
    val userId: String = "",
    val targetClubName: String = "Real Madrid",
    val targetClubId: String = "rma",
    val playerPosition: String = "ST",
    val statUpgradeMode: String = "BY_POSITION",
    val customStatPriorityOrder: List<String> = emptyList(),
    val playerStatsSerialized: String = "",
    val conqueredTrophyIds: List<String> = emptyList(),
    val powerPercent: Int = 85,
    val curvePercent: Int = 55,
    val intervalMs: Long = 1100L,
    val ballOriginX: Double = 0.50,
    val ballOriginY: Double = 0.773,
    val targetX: Double = 0.535,
    val targetY: Double = 0.50,
    val calibrationPreset: String = "RATIO_20_9",
    val passShareTargetPercent: Int = 38,
    val healthyLifestyleOnly: Boolean = true,
    val autoStatUpgradeEnabled: Boolean = true,
    val autoEntityVision: Boolean = true,
    val autoDribbleLongShotCombo: Boolean = true,
    val autoDistanceShotStyle: Boolean = true,
    val balancePassShootEnabled: Boolean = true,
    val trophyHunterEnabled: Boolean = true,
    val prioritizeTop1Club: Boolean = true,
    val useGeminiReasoning: Boolean = false,
    val updatedAt: Timestamp? = null,
)

data class CloudProfileState(
    val profile: CareerCloudProfile?,
    /** false khi dữ liệu mới chỉ nằm trong cache hoặc đang chờ ghi. */
    val syncedWithServer: Boolean,
)

class CareerCloudRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Bạn cần đăng nhập Google để đồng bộ hồ sơ sự nghiệp.")

    private fun Double.finiteOr(fallback: Double): Double = if (isFinite()) this else fallback

    fun observeProfile(userId: String): Flow<CloudProfileState> = flow {
        val path = "users/$userId/profiles/$PROFILE_DOC_ID"
        emitAll(
            db.collection("users").document(userId)
                .collection("profiles").document(PROFILE_DOC_ID)
                .snapshots(MetadataChanges.INCLUDE)
                // "Không tồn tại" lấy từ cache chưa chắc đúng: chờ máy chủ xác nhận.
                .filter { it.exists() || !it.metadata.isFromCache }
                .map { snapshot ->
                    CloudProfileState(
                        profile = if (!snapshot.exists()) {
                            null
                        } else {
                            snapshot.toObject(
                                CareerCloudProfile::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                            )
                        },
                        syncedWithServer = !snapshot.metadata.isFromCache &&
                            !snapshot.metadata.hasPendingWrites(),
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                },
        )
    }

    suspend fun saveProfile(profile: CareerCloudProfile): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/profiles/$PROFILE_DOC_ID"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("profiles").document(PROFILE_DOC_ID)
            docPath = docRef.path

            val payload = hashMapOf<String, Any>(
                "userId" to uid,
                "targetClubName" to profile.targetClubName.trim().take(80).ifBlank { "Real Madrid" },
                "targetClubId" to profile.targetClubId.trim().take(40).ifBlank { "rma" },
                "playerPosition" to profile.playerPosition.take(16).ifBlank { "ST" },
                "statUpgradeMode" to profile.statUpgradeMode.take(24).ifBlank { "BY_POSITION" },
                "customStatPriorityOrder" to profile.customStatPriorityOrder
                    .map { it.take(32) }
                    .distinct()
                    .take(8),
                "playerStatsSerialized" to profile.playerStatsSerialized.take(240),
                "conqueredTrophyIds" to profile.conqueredTrophyIds
                    .map { it.take(40) }
                    .distinct()
                    .take(30),
                "powerPercent" to profile.powerPercent.coerceIn(40, 100),
                "curvePercent" to profile.curvePercent.coerceIn(-95, 95),
                "intervalMs" to profile.intervalMs.coerceIn(600L, 5000L),
                "ballOriginX" to profile.ballOriginX.finiteOr(0.50).coerceIn(0.10, 0.90),
                "ballOriginY" to profile.ballOriginY.finiteOr(0.773).coerceIn(0.20, 0.92),
                "targetX" to profile.targetX.finiteOr(0.535).coerceIn(0.12, 0.88),
                "targetY" to profile.targetY.finiteOr(0.50).coerceIn(0.08, 0.65),
                "calibrationPreset" to profile.calibrationPreset.take(32).ifBlank { "RATIO_20_9" },
                "passShareTargetPercent" to profile.passShareTargetPercent.coerceIn(15, 60),
                "healthyLifestyleOnly" to profile.healthyLifestyleOnly,
                "autoStatUpgradeEnabled" to profile.autoStatUpgradeEnabled,
                "autoEntityVision" to profile.autoEntityVision,
                "autoDribbleLongShotCombo" to profile.autoDribbleLongShotCombo,
                "autoDistanceShotStyle" to profile.autoDistanceShotStyle,
                "balancePassShootEnabled" to profile.balancePassShootEnabled,
                "trophyHunterEnabled" to profile.trophyHunterEnabled,
                "prioritizeTop1Club" to profile.prioritizeTop1Club,
                "useGeminiReasoning" to profile.useGeminiReasoning,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            touchUserDocument(uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Document cha users/{uid} phải có ít nhất một trường thì mới hiện trong trình xem database.
     * Lỗi ở đây không làm hỏng việc lưu hồ sơ.
     */
    private suspend fun touchUserDocument(uid: String) {
        try {
            db.collection("users").document(uid)
                .set(mapOf("lastSyncAt" to FieldValue.serverTimestamp()), SetOptions.merge())
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
        }
    }

    companion object {
        const val PROFILE_DOC_ID = "football_legacy"
    }
}
