package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.LocalProgressRepository
import com.example.data.ProgressRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.GameScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.NebulaCoreTheme
import com.example.viewmodel.NebulaViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            NebulaCoreTheme {
                NebulaAppRoot()
            }
        }
    }
}

@Composable
private fun NebulaAppRoot() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var isOfflineMode by rememberSaveable { mutableStateOf(false) }

    val user = currentUser
    when {
        user != null -> {
            val uid = user.uid
            val displayName = user.displayName?.takeIf { it.isNotBlank() } ?: "Pilot"
            key(uid) {
                AuthenticatedNebulaFlow(
                    currentUserId = uid,
                    defaultDisplayName = displayName
                )
            }
        }
        isOfflineMode -> {
            key(LocalProgressRepository.OFFLINE_UID) {
                OfflineNebulaFlow(
                    onExitOffline = { isOfflineMode = false }
                )
            }
        }
        else -> {
            AuthScreen(
                onAuthSuccess = { isOfflineMode = false },
                onPlayOffline = { isOfflineMode = true }
            )
        }
    }
}

@Composable
private fun AuthenticatedNebulaFlow(
    currentUserId: String,
    defaultDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: NebulaViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                NebulaViewModel(
                    repository = ProgressRepository(db),
                    currentUserId = currentUserId,
                    defaultDisplayName = defaultDisplayName
                )
            }
        }
    )

    NebulaSessionScaffold(
        viewModel = viewModel,
        onExitAccount = {
            signOut(credentialManager = credentialManager, scope = scope)
        }
    )
}

@Composable
private fun OfflineNebulaFlow(
    onExitOffline: () -> Unit
) {
    // Purely local DataStore ViewModel — never initializes Firestore or attaches cloud listeners
    val viewModel: NebulaViewModel = viewModel(
        key = LocalProgressRepository.OFFLINE_UID,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                NebulaViewModel(
                    repository = LocalProgressRepository(app),
                    currentUserId = LocalProgressRepository.OFFLINE_UID,
                    defaultDisplayName = "Offline Pilot"
                )
            }
        }
    )

    NebulaSessionScaffold(
        viewModel = viewModel,
        onExitAccount = onExitOffline
    )
}

@Composable
private fun NebulaSessionScaffold(
    viewModel: NebulaViewModel,
    onExitAccount: () -> Unit
) {
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val progressState by viewModel.progressMapState.collectAsStateWithLifecycle()
    val activeSectorNumber by viewModel.activeSectorNumber.collectAsStateWithLifecycle()
    val lastRunSummary by viewModel.lastRunSummary.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val progressMap = (progressState as? UiState.Success)?.data ?: emptyMap()
    val syncError = statusMessage
        ?: (profileState as? UiState.Error)?.message
        ?: (progressState as? UiState.Error)?.message

    val sectorNum = activeSectorNumber
    if (sectorNum == null) {
        HomeScreen(
            profile = profile,
            progressMap = progressMap,
            isOfflineMode = viewModel.isOfflineMode,
            syncError = syncError,
            onLaunchSector = { viewModel.launchSector(it) },
            onUpdateSettings = { mode, sens, haptics, sound ->
                viewModel.clearStatusMessage()
                viewModel.updateSettings(mode, sens, haptics, sound)
            },
            onSignOut = onExitAccount
        )
    } else {
        GameScreen(
            sectorNumber = sectorNum,
            profile = profile,
            victorySummary = lastRunSummary,
            onSectorVictory = { levelNum, timeMs, stars, orbs, totalOrbs, deaths ->
                viewModel.recordSectorVictory(
                    levelNumber = levelNum,
                    timeMs = timeMs,
                    stars = stars,
                    orbsCollected = orbs,
                    totalOrbs = totalOrbs,
                    deaths = deaths
                )
            },
            onNextSector = { nextNum ->
                viewModel.launchSector(nextNum)
            },
            onExitToBridge = {
                viewModel.exitToBridge()
            }
        )
    }
}
