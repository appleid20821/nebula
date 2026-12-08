package com.example.data

import android.content.Context
import com.example.R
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

class ProgressRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : ProgressStore {
    override val isCloudBacked: Boolean = true

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    override fun observeProfile(userId: String): Flow<PilotProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch for profile stream." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            PilotProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    override fun observeLevelProgress(userId: String): Flow<List<LevelProgress>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch for level progress stream." }
        val path = "users/$uid/level_progress"
        emitAll(
            db.collection("users").document(uid).collection("level_progress")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LevelProgress::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun ensureProfileExists(defaultDisplayName: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val activeUid = requireUserId()
            val docRef = db.collection("users").document(activeUid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val safeName = defaultDisplayName.trim().ifBlank { "Pilot" }.take(60)
                val payload = mapOf(
                    "userId" to activeUid,
                    "displayName" to safeName,
                    "totalStars" to 0L,
                    "completedLevels" to 0L,
                    "totalOrbs" to 0L,
                    "controlMode" to ControlMode.HYBRID.wireName,
                    "sensitivity" to 1.0,
                    "hapticsEnabled" to true,
                    "soundEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateSettings(
        controlMode: ControlMode,
        sensitivity: Double,
        hapticsEnabled: Boolean,
        soundEnabled: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val activeUid = requireUserId()
            val clampedSensitivity = sensitivity.coerceIn(0.4, 2.5)
            val docRef = db.collection("users").document(activeUid)
            docRef.update(
                mapOf(
                    "controlMode" to controlMode.wireName,
                    "sensitivity" to clampedSensitivity,
                    "hapticsEnabled" to hapticsEnabled,
                    "soundEnabled" to soundEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun recordLevelCompletion(
        levelNumber: Int,
        timeMs: Long,
        starsEarned: Int,
        orbsCollected: Int,
        existingRecords: Map<Int, LevelProgress>
    ): Result<Boolean> {
        val uid = auth.currentUser?.uid
        val levelDocId = "level_$levelNumber"
        val levelPath = "users/${uid ?: "unauthenticated"}/level_progress/$levelDocId"
        return try {
            val activeUid = requireUserId()
            val safeLevel = levelNumber.coerceIn(1, 10)
            val safeTime = timeMs.coerceIn(500L, 3_600_000L)
            val safeStars = starsEarned.coerceIn(1, 3)
            val safeOrbs = orbsCollected.coerceIn(0, 50)

            val levelRef = db.collection("users")
                .document(activeUid)
                .collection("level_progress")
                .document("level_$safeLevel")

            val existing = existingRecords[safeLevel]
            val isNewRecord = existing == null || safeTime < existing.bestTimeMs

            val bestTime = if (existing != null) minOf(existing.bestTimeMs, safeTime) else safeTime
            val bestStars = if (existing != null) maxOf(existing.stars.toInt(), safeStars) else safeStars
            val bestOrbs = if (existing != null) maxOf(existing.bestOrbs.toInt(), safeOrbs) else safeOrbs
            val completedCount = (existing?.completedCount ?: 0L) + 1L

            if (existing == null) {
                levelRef.set(
                    mapOf(
                        "userId" to activeUid,
                        "levelNumber" to safeLevel.toLong(),
                        "bestTimeMs" to bestTime,
                        "stars" to bestStars.toLong(),
                        "bestOrbs" to bestOrbs.toLong(),
                        "completedCount" to completedCount,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                levelRef.update(
                    mapOf(
                        "bestTimeMs" to bestTime,
                        "stars" to bestStars.toLong(),
                        "bestOrbs" to bestOrbs.toLong(),
                        "completedCount" to completedCount,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Recompute aggregate stats and update PilotProfile
            val merged = existingRecords.toMutableMap()
            merged[safeLevel] = LevelProgress(
                id = "level_$safeLevel",
                userId = activeUid,
                levelNumber = safeLevel.toLong(),
                bestTimeMs = bestTime,
                stars = bestStars.toLong(),
                bestOrbs = bestOrbs.toLong(),
                completedCount = completedCount
            )
            val totalStars = merged.values.sumOf { it.stars }.coerceIn(0L, 30L)
            val completedLevels = merged.size.toLong().coerceIn(0L, 10L)
            val totalOrbs = merged.values.sumOf { it.bestOrbs }.coerceIn(0L, 100_000L)

            val profilePath = "users/$activeUid"
            try {
                db.collection("users").document(activeUid).update(
                    mapOf(
                        "totalStars" to totalStars,
                        "completedLevels" to completedLevels,
                        "totalOrbs" to totalOrbs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } catch (profileErr: CancellationException) {
                throw profileErr
            } catch (profileErr: Exception) {
                handleFirestoreError(profileErr, OperationType.UPDATE, profilePath)
            }

            Result.success(isNewRecord)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, levelPath)
            Result.failure(e)
        }
    }
}
