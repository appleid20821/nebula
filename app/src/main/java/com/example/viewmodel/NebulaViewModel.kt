package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ControlMode
import com.example.data.LevelProgress
import com.example.data.PilotProfile
import com.example.data.ProgressStore
import com.example.game.SectorCatalog
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class RunCompletionSummary(
    val levelNumber: Int,
    val timeMs: Long,
    val stars: Int,
    val orbsCollected: Int,
    val totalOrbs: Int,
    val deaths: Int,
    val isNewRecord: Boolean,
    val isCloudBacked: Boolean,
    val syncedToCloud: Boolean,
    val syncError: String? = null
)

class NebulaViewModel(
    private val repository: ProgressStore,
    private val currentUserId: String,
    private val defaultDisplayName: String
) : ViewModel() {

    val isOfflineMode: Boolean get() = !repository.isCloudBacked

    val profileState: StateFlow<UiState<PilotProfile?>> = repository.observeProfile(currentUserId)
        .map<PilotProfile?, UiState<PilotProfile?>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing pilot profile", root)
            emit(UiState.Error(root.message ?: "Failed to sync pilot profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val progressMapState: StateFlow<UiState<Map<Int, LevelProgress>>> =
        repository.observeLevelProgress(currentUserId)
            .map<List<LevelProgress>, UiState<Map<Int, LevelProgress>>> { list ->
                UiState.Success(list.associateBy { it.levelNumber.toInt() })
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing level progress", root)
                emit(UiState.Error(root.message ?: "Failed to sync sector progress"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val _activeSectorNumber = MutableStateFlow<Int?>(null)
    val activeSectorNumber: StateFlow<Int?> = _activeSectorNumber.asStateFlow()

    private val _lastRunSummary = MutableStateFlow<RunCompletionSummary?>(null)
    val lastRunSummary: StateFlow<RunCompletionSummary?> = _lastRunSummary.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureProfileExists(defaultDisplayName)
        }
    }

    fun launchSector(sectorNumber: Int) {
        _lastRunSummary.value = null
        val maxSector = SectorCatalog.sectors.size.coerceAtLeast(1)
        _activeSectorNumber.value = sectorNumber.coerceIn(1, maxSector)
    }

    fun exitToBridge() {
        _lastRunSummary.value = null
        _activeSectorNumber.value = null
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun updateSettings(
        controlMode: ControlMode,
        sensitivity: Double,
        hapticsEnabled: Boolean,
        soundEnabled: Boolean
    ) {
        viewModelScope.launch {
            val result = repository.updateSettings(
                controlMode = controlMode,
                sensitivity = sensitivity,
                hapticsEnabled = hapticsEnabled,
                soundEnabled = soundEnabled
            )
            if (result.isFailure) {
                _statusMessage.value = result.exceptionOrNull()?.localizedMessage
                    ?: "Could not save control settings"
            }
        }
    }

    fun recordSectorVictory(
        levelNumber: Int,
        timeMs: Long,
        stars: Int,
        orbsCollected: Int,
        totalOrbs: Int,
        deaths: Int
    ) {
        val currentMap = (progressMapState.value as? UiState.Success)?.data ?: emptyMap()
        val optimisticRecord = currentMap[levelNumber]?.let { timeMs < it.bestTimeMs } ?: true
        // Show victory modal immediately while syncing to cloud
        _lastRunSummary.value = RunCompletionSummary(
            levelNumber = levelNumber,
            timeMs = timeMs,
            stars = stars,
            orbsCollected = orbsCollected,
            totalOrbs = totalOrbs,
            deaths = deaths,
            isNewRecord = optimisticRecord,
            isCloudBacked = repository.isCloudBacked,
            syncedToCloud = false
        )

        viewModelScope.launch {
            val result = repository.recordLevelCompletion(
                levelNumber = levelNumber,
                timeMs = timeMs,
                starsEarned = stars,
                orbsCollected = orbsCollected,
                existingRecords = currentMap
            )
            _lastRunSummary.value = if (result.isSuccess) {
                _lastRunSummary.value?.copy(
                    isNewRecord = result.getOrDefault(optimisticRecord),
                    syncedToCloud = true,
                    syncError = null
                )
            } else {
                _lastRunSummary.value?.copy(
                    syncedToCloud = false,
                    syncError = result.exceptionOrNull()?.localizedMessage ?: "Cloud sync delayed"
                )
            }
        }
    }

    private companion object {
        const val TAG = "NebulaVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
