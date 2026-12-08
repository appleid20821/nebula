package com.example.data

import kotlinx.coroutines.flow.Flow

interface ProgressStore {
    val isCloudBacked: Boolean

    fun observeProfile(userId: String): Flow<PilotProfile?>

    fun observeLevelProgress(userId: String): Flow<List<LevelProgress>>

    suspend fun ensureProfileExists(defaultDisplayName: String): Result<Unit>

    suspend fun updateSettings(
        controlMode: ControlMode,
        sensitivity: Double,
        hapticsEnabled: Boolean,
        soundEnabled: Boolean
    ): Result<Unit>

    suspend fun recordLevelCompletion(
        levelNumber: Int,
        timeMs: Long,
        starsEarned: Int,
        orbsCollected: Int,
        existingRecords: Map<Int, LevelProgress>
    ): Result<Boolean>
}
