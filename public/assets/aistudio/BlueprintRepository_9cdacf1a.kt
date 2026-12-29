package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.GameBlueprint
import com.example.model.sanitizeHex
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class BlueprintRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Bạn cần đăng nhập Google trước khi truy cập dữ liệu.")

    fun observeBlueprints(userId: String): Flow<List<GameBlueprint>> = flow {
        val path = "users/$userId/blueprints"
        emitAll(
            db.collection("users").document(userId).collection("blueprints")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GameBlueprint::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createBlueprint(blueprint: GameBlueprint): Result<GameBlueprint> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/blueprints"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("blueprints").document()
            docPath = docRef.path

            val cleanTitle = blueprint.title.trim().take(80).ifBlank { "Trò chơi tự động" }
            val payload = hashMapOf<String, Any>(
                "userId" to uid,
                "title" to cleanTitle,
                "sourceSummary" to blueprint.sourceSummary.take(400),
                "videoDurationMs" to blueprint.videoDurationMs.coerceIn(0L, 3_600_000L),
                "genre" to blueprint.genreEnum().name,
                "objective" to blueprint.objective.take(240),
                "winCondition" to blueprint.winCondition.take(200),
                "loseCondition" to blueprint.loseCondition.take(200),
                "difficulty" to blueprint.difficultyEnum().name,
                "themePrimaryHex" to sanitizeHex(blueprint.themePrimaryHex, "#00E5FF"),
                "themeAccentHex" to sanitizeHex(blueprint.themeAccentHex, "#FFB300"),
                "themeHazardHex" to sanitizeHex(blueprint.themeHazardHex, "#FF5252"),
                "playerSpeed" to blueprint.playerSpeed.coerceIn(0.1, 3.0),
                "enemySpeed" to blueprint.enemySpeed.coerceIn(0.1, 3.0),
                "spawnRate" to blueprint.spawnRate.coerceIn(0.2, 4.0),
                "sensorRadius" to blueprint.sensorRadius.coerceIn(0.08, 0.60),
                "botReactionMs" to blueprint.botReactionMs.coerceIn(0L, 800L),
                "gravityEnabled" to blueprint.gravityEnabled,
                "hasProjectiles" to blueprint.hasProjectiles,
                "rules" to blueprint.rules.take(20).map { it.toMap() },
                "visualElements" to blueprint.visualElements.take(16).map { it.toMap() },
                "detectedActions" to blueprint.detectedActions.take(16).map { it.toMap() },
                "bestScore" to blueprint.bestScore.coerceIn(0L, 100_000_000L),
                "lastTestMode" to blueprint.lastTestModeEnum().name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(blueprint.copy(id = docRef.id, userId = uid, title = cleanTitle))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateBlueprintTuning(blueprint: GameBlueprint): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/blueprints/${blueprint.id}"
        return try {
            val uid = requireUserId()
            require(blueprint.id.isNotBlank()) { "Mã bản thiết kế không được để trống." }
            val docRef = db.collection("users").document(uid)
                .collection("blueprints").document(blueprint.id)
            docPath = docRef.path

            val updates = mapOf(
                "title" to blueprint.title.trim().take(80).ifBlank { "Trò chơi tự động" },
                "difficulty" to blueprint.difficultyEnum().name,
                "playerSpeed" to blueprint.playerSpeed.coerceIn(0.1, 3.0),
                "enemySpeed" to blueprint.enemySpeed.coerceIn(0.1, 3.0),
                "spawnRate" to blueprint.spawnRate.coerceIn(0.2, 4.0),
                "sensorRadius" to blueprint.sensorRadius.coerceIn(0.08, 0.60),
                "botReactionMs" to blueprint.botReactionMs.coerceIn(0L, 800L),
                "gravityEnabled" to blueprint.gravityEnabled,
                "hasProjectiles" to blueprint.hasProjectiles,
                "rules" to blueprint.rules.take(20).map { it.toMap() },
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateBestScore(
        blueprintId: String,
        bestScore: Long,
        testModeName: String,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/blueprints/$blueprintId"
        return try {
            val uid = requireUserId()
            require(blueprintId.isNotBlank()) { "Mã bản thiết kế không được để trống." }
            val docRef = db.collection("users").document(uid)
                .collection("blueprints").document(blueprintId)
            docPath = docRef.path

            docRef.update(
                mapOf(
                    "bestScore" to bestScore.coerceIn(0L, 100_000_000L),
                    "lastTestMode" to testModeName,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBlueprint(blueprintId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/blueprints/$blueprintId"
        return try {
            val uid = requireUserId()
            require(blueprintId.isNotBlank()) { "Mã bản thiết kế không được để trống." }
            val docRef = db.collection("users").document(uid)
                .collection("blueprints").document(blueprintId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
