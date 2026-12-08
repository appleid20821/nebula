package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.offlineDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nebula_core_offline"
)

class LocalProgressRepository(context: Context) : ProgressStore {
    private val dataStore = context.applicationContext.offlineDataStore

    override val isCloudBacked: Boolean = false

    override fun observeProfile(userId: String): Flow<PilotProfile?> =
        dataStore.data.map { prefs ->
            var totalStars = 0L
            var completedLevels = 0L
            var totalOrbs = 0L
            for (n in 1..10) {
                val stars = prefs[starsKey(n)] ?: 0L
                if (stars > 0L) {
                    completedLevels++
                    totalStars += stars
                    totalOrbs += prefs[orbsKey(n)] ?: 0L
                }
            }
            PilotProfile(
                id = OFFLINE_UID,
                userId = OFFLINE_UID,
                displayName = prefs[KEY_DISPLAY_NAME] ?: "Offline Pilot",
                totalStars = totalStars,
                completedLevels = completedLevels,
                totalOrbs = totalOrbs,
                controlMode = prefs[KEY_CONTROL_MODE] ?: ControlMode.HYBRID.wireName,
                sensitivity = prefs[KEY_SENSITIVITY] ?: 1.0,
                hapticsEnabled = prefs[KEY_HAPTICS] ?: true,
                soundEnabled = prefs[KEY_SOUND] ?: true
            )
        }

    override fun observeLevelProgress(userId: String): Flow<List<LevelProgress>> =
        dataStore.data.map { prefs ->
            buildList {
                for (n in 1..10) {
                    val stars = prefs[starsKey(n)] ?: 0L
                    if (stars > 0L) {
                        add(
                            LevelProgress(
                                id = "level_$n",
                                userId = OFFLINE_UID,
                                levelNumber = n.toLong(),
                                bestTimeMs = prefs[bestTimeKey(n)] ?: 0L,
                                stars = stars,
                                bestOrbs = prefs[orbsKey(n)] ?: 0L,
                                completedCount = prefs[countKey(n)] ?: 1L
                            )
                        )
                    }
                }
            }
        }

    override suspend fun ensureProfileExists(defaultDisplayName: String): Result<Unit> =
        try {
            dataStore.edit { prefs ->
                if (KEY_DISPLAY_NAME !in prefs) {
                    prefs[KEY_DISPLAY_NAME] = defaultDisplayName.ifBlank { "Offline Pilot" }.take(60)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    override suspend fun updateSettings(
        controlMode: ControlMode,
        sensitivity: Double,
        hapticsEnabled: Boolean,
        soundEnabled: Boolean
    ): Result<Unit> = try {
        dataStore.edit { prefs ->
            prefs[KEY_CONTROL_MODE] = controlMode.wireName
            prefs[KEY_SENSITIVITY] = sensitivity.coerceIn(0.4, 2.5)
            prefs[KEY_HAPTICS] = hapticsEnabled
            prefs[KEY_SOUND] = soundEnabled
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun recordLevelCompletion(
        levelNumber: Int,
        timeMs: Long,
        starsEarned: Int,
        orbsCollected: Int,
        existingRecords: Map<Int, LevelProgress>
    ): Result<Boolean> = try {
        val safeLevel = levelNumber.coerceIn(1, 10)
        val safeTime = timeMs.coerceIn(500L, 3_600_000L)
        val safeStars = starsEarned.coerceIn(1, 3).toLong()
        val safeOrbs = orbsCollected.coerceIn(0, 50).toLong()

        var isNewRecord = true
        dataStore.edit { prefs ->
            val prevTime = prefs[bestTimeKey(safeLevel)]
            val prevStars = prefs[starsKey(safeLevel)] ?: 0L
            val prevOrbs = prefs[orbsKey(safeLevel)] ?: 0L
            val prevCount = prefs[countKey(safeLevel)] ?: 0L

            isNewRecord = prevTime == null || safeTime < prevTime
            prefs[bestTimeKey(safeLevel)] = if (prevTime != null) minOf(prevTime, safeTime) else safeTime
            prefs[starsKey(safeLevel)] = maxOf(prevStars, safeStars)
            prefs[orbsKey(safeLevel)] = maxOf(prevOrbs, safeOrbs)
            prefs[countKey(safeLevel)] = prevCount + 1L
        }
        Result.success(isNewRecord)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    companion object {
        const val OFFLINE_UID = "offline_local"

        private val KEY_DISPLAY_NAME = stringPreferencesKey("display_name")
        private val KEY_CONTROL_MODE = stringPreferencesKey("control_mode")
        private val KEY_SENSITIVITY = doublePreferencesKey("sensitivity")
        private val KEY_HAPTICS = booleanPreferencesKey("haptics_enabled")
        private val KEY_SOUND = booleanPreferencesKey("sound_enabled")

        private fun bestTimeKey(n: Int) = longPreferencesKey("sector_${n}_best_time")
        private fun starsKey(n: Int) = longPreferencesKey("sector_${n}_stars")
        private fun orbsKey(n: Int) = longPreferencesKey("sector_${n}_best_orbs")
        private fun countKey(n: Int) = longPreferencesKey("sector_${n}_count")
    }
}
