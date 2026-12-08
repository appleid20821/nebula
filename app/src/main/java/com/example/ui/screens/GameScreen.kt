package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ControlMode
import com.example.data.PilotProfile
import com.example.game.GameEngine
import com.example.game.GameEvent
import com.example.game.GamePhase
import com.example.game.SectorCatalog
import com.example.game.SoundAndHaptics
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import com.example.game.SectorBiome
import com.example.game.TiltSensorController
import com.example.ui.game.generateJungleProps
import com.example.ui.game.generateMarsProps
import com.example.ui.game.createJungleSpriteBank
import com.example.ui.game.createJungleStaticCache
import com.example.ui.game.createMarsStaticCache
import com.example.ui.game.drawTouchTiltReticle
import com.example.ui.game.renderNebulaSector
import com.example.ui.theme.CheckpointEmerald
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.PlasmaCyan
import com.example.ui.theme.SolarGold
import com.example.ui.theme.VoidBlack
import com.example.viewmodel.RunCompletionSummary
import kotlinx.coroutines.delay
import kotlin.math.hypot

@Composable
fun GameScreen(
    sectorNumber: Int,
    profile: PilotProfile?,
    victorySummary: RunCompletionSummary?,
    onSectorVictory: (levelNumber: Int, timeMs: Long, stars: Int, orbsCollected: Int, totalOrbs: Int, deaths: Int) -> Unit,
    onNextSector: (Int) -> Unit,
    onExitToBridge: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sector = remember(sectorNumber) { SectorCatalog.getSector(sectorNumber) }
    val engine = remember(sectorNumber) { GameEngine(sector) }
    val marsProps = remember(sectorNumber) {
        if (sector.biome == SectorBiome.MARS) generateMarsProps(sector) else null
    }
    val jungleProps = remember(sectorNumber) {
        if (sector.biome.isForest) generateJungleProps(sector) else null
    }
    val terrainBitmap: ImageBitmap? = remember(context, sector.biome) {
        try {
            val resId = if (sector.biome.isForest) {
                R.drawable.img_jungle_floor_1796597949966
            } else {
                R.drawable.img_mars_terrain_1796597595358
            }
            val raw = BitmapFactory.decodeResource(context.resources, resId)
            if (raw != null) {
                val scaled = Bitmap.createScaledBitmap(raw, 512, 512, true)
                if (scaled !== raw) raw.recycle()
                scaled.asImageBitmap()
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }
    val staticCacheBitmap = remember(sectorNumber, terrainBitmap, marsProps, jungleProps) {
        if (sector.biome.isForest && jungleProps != null) {
            createJungleStaticCache(terrainBitmap, jungleProps, sector.decks, sector.biome)
        } else if (sector.biome == SectorBiome.MARS && marsProps != null) {
            createMarsStaticCache(terrainBitmap, marsProps, sector.decks)
        } else {
            null
        }
    }
    val jungleSprites = remember(sector.biome) {
        if (sector.biome.isForest) createJungleSpriteBank(sector.biome) else null
    }
    val tiltController = remember(context) { TiltSensorController(context) }
    val feedback = remember(context, scope) { SoundAndHaptics(context, scope) }

    val controlMode = profile?.resolvedControlMode() ?: ControlMode.HYBRID
    val sensitivity = (profile?.sensitivity ?: 1.0).toFloat()
    val soundEnabled = profile?.soundEnabled ?: true
    val hapticsEnabled = profile?.hapticsEnabled ?: true

    var isPaused by remember(sectorNumber) { mutableStateOf(false) }
    var restartNonce by remember(sectorNumber) { mutableLongStateOf(0L) }
    var victoryDispatched by remember(sectorNumber, restartNonce) { mutableStateOf(false) }
    var calibratedToastVisible by remember { mutableStateOf(false) }
    var showHint by remember(sectorNumber) { mutableStateOf(true) }

    // Touch drag tilt input
    var touchOrigin by remember { mutableStateOf<Offset?>(null) }
    var touchCurrent by remember { mutableStateOf<Offset?>(null) }

    // Latest physics snapshot for Compose Canvas rendering
    var snapshot by remember(sectorNumber, restartNonce) {
        mutableStateOf(engine.step(0.001f, 0f, 0f, sensitivity) {})
    }

    // Hardware back button pauses game or exits if already paused/finished
    BackHandler {
        when {
            victorySummary != null -> onExitToBridge()
            isPaused -> isPaused = false
            else -> isPaused = true
        }
    }

    // Lifecycle-bound accelerometer sensor with automatic entry calibration
    DisposableEffect(tiltController, controlMode) {
        if (controlMode == ControlMode.HYBRID || controlMode == ControlMode.TILT) {
            tiltController.requestAutoCalibrate()
            tiltController.start()
        }
        onDispose {
            tiltController.stop()
        }
    }

    // Automatically calibrate neutral orientation right when entering a sector
    LaunchedEffect(sectorNumber, controlMode) {
        if (controlMode == ControlMode.HYBRID || controlMode == ControlMode.TILT) {
            tiltController.requestAutoCalibrate()
            if (tiltController.hasSensor) {
                calibratedToastVisible = true
            }
        }
    }

    // Auto-hide calibration toast
    LaunchedEffect(calibratedToastVisible) {
        if (calibratedToastVisible) {
            delay(1800)
            calibratedToastVisible = false
        }
    }

    // 60fps simulation loop
    LaunchedEffect(sectorNumber, restartNonce, isPaused, controlMode, sensitivity, soundEnabled, hapticsEnabled) {
        var lastNanos = 0L
        while (true) {
            val frameNanos = withFrameNanos { it }
            if (lastNanos == 0L) {
                lastNanos = frameNanos
                continue
            }
            val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.04f)
            lastNanos = frameNanos

            if (!isPaused) {
                // Compute combined input vector
                var inX = 0f
                var inY = 0f

                if (controlMode == ControlMode.HYBRID || controlMode == ControlMode.TILT) {
                    val tilt = tiltController.readTiltVector()
                    inX += tilt.x
                    inY += tilt.y
                }

                if (controlMode == ControlMode.HYBRID || controlMode == ControlMode.TOUCH) {
                    val origin = touchOrigin
                    val current = touchCurrent
                    if (origin != null && current != null) {
                        val dx = current.x - origin.x
                        val dy = current.y - origin.y
                        val dist = hypot(dx, dy)
                        val maxRadius = 110f
                        if (dist > 6f) {
                            val mag = (dist / maxRadius).coerceIn(0f, 1f)
                            inX = (dx / dist) * mag
                            inY = (dy / dist) * mag
                        }
                    }
                }

                if (showHint && hypot(inX, inY) > 0.18f) {
                    showHint = false
                }

                val next = engine.step(
                    rawDt = dt,
                    inputX = inX,
                    inputY = inY,
                    sensitivity = sensitivity
                ) { event ->
                    feedback.dispatch(event, soundEnabled = soundEnabled, hapticsEnabled = hapticsEnabled)
                }
                snapshot = next
                if (next.phase == GamePhase.COMPLETED && !victoryDispatched) {
                    victoryDispatched = true
                    onSectorVictory(
                        sector.number,
                        next.elapsedMs,
                        engine.calculateStars(),
                        next.collectedOrbIds.size,
                        sector.orbs.size,
                        next.deaths
                    )
                }
            }
        }
    }

    fun triggerRestart() {
        engine.reset()
        touchOrigin = null
        touchCurrent = null
        isPaused = false
        victoryDispatched = false
        restartNonce++
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
            .clipToBounds()
    ) {
        // Full-bleed 3D forward-tilted camera game Canvas (shows further ahead up the path!)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationX = 22f
                    cameraDistance = 14f * density
                    transformOrigin = TransformOrigin(0.5f, 0.58f)
                    scaleX = 1.30f
                    scaleY = 1.30f
                }
        ) {
            renderNebulaSector(
                snapshot = snapshot,
                staticCacheBitmap = staticCacheBitmap,
                marsProps = marsProps,
                jungleProps = jungleProps,
                jungleSprites = jungleSprites,
                touchOrigin = null,
                touchCurrent = null
            )
        }

        // Flat un-tilted screen-space touch control overlay for 1:1 finger tracking
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("game_canvas")
                .pointerInput(controlMode, isPaused) {
                    if (controlMode == ControlMode.TILT || isPaused) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        touchOrigin = down.position
                        touchCurrent = down.position
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                touchOrigin = null
                                touchCurrent = null
                                break
                            }
                            touchCurrent = change.position
                            change.consume()
                        }
                    }
                }
        ) {
            drawTouchTiltReticle(
                touchOrigin = touchOrigin,
                touchCurrent = touchCurrent
            )
        }

        // Translucent Top HUD Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .align(Alignment.TopCenter)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .align(Alignment.CenterHorizontally),
                shape = RoundedCornerShape(16.dp),
                color = VoidBlack.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, PlasmaCyan.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Sector & Timer
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = PlasmaCyan.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = stringResource(R.string.hud_sector_tag, sector.number),
                                style = MaterialTheme.typography.labelMedium,
                                color = PlasmaCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = formatMillis(snapshot.elapsedMs),
                            style = MaterialTheme.typography.titleLarge,
                            color = if (snapshot.elapsedMs <= sector.goldParMs) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                SolarGold
                            }
                        )
                    }

                    // Orbs, Faults, & Action Controls
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = SolarGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(
                                R.string.hud_orbs_count,
                                snapshot.collectedOrbIds.size,
                                sector.orbs.size
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = SolarGold
                        )

                        if (snapshot.deaths > 0) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = LaserCrimson,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.hud_deaths_count, snapshot.deaths),
                                style = MaterialTheme.typography.labelMedium,
                                color = LaserCrimson
                            )
                        }

                        IconButton(
                            onClick = {
                                tiltController.calibrateNeutral()
                                calibratedToastVisible = true
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("hud_calibrate_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MyLocation,
                                contentDescription = stringResource(R.string.cd_calibrate_tilt),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = { triggerRestart() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("hud_restart_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.cd_restart_sector),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = { isPaused = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("hud_pause_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Pause,
                                contentDescription = stringResource(R.string.cd_pause_game),
                                tint = PlasmaCyan,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = calibratedToastVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = CheckpointEmerald.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, CheckpointEmerald)
                ) {
                    Text(
                        text = stringResource(R.string.settings_calibrated_toast),
                        style = MaterialTheme.typography.labelMedium,
                        color = CheckpointEmerald,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Subtle Control Hint Pill (fades once player starts rolling)
        AnimatedVisibility(
            visible = showHint && !isPaused && victorySummary == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(bottom = 24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = VoidBlack.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, PlasmaCyan.copy(alpha = 0.4f))
            ) {
                Text(
                    text = "${sector.name} • ${stringResource(R.string.hud_touch_hint)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = PlasmaCyan,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }

        // Pause Modal Overlay
        if (isPaused && victorySummary == null) {
            PauseOverlay(
                sectorName = sector.name,
                onResume = { isPaused = false },
                onRestart = { triggerRestart() },
                onCalibrate = {
                    tiltController.calibrateNeutral()
                    calibratedToastVisible = true
                    isPaused = false
                },
                onExit = onExitToBridge
            )
        }

        // Victory / Medal Celebration Overlay
        if (victorySummary != null) {
            VictoryOverlay(
                sectorName = sector.name,
                goldParMs = sector.goldParMs,
                summary = victorySummary,
                hasNextSector = sector.number < SectorCatalog.sectors.size,
                onNextSector = { onNextSector(sector.number + 1) },
                onReplay = {
                    triggerRestart()
                    onNextSector(sector.number)
                },
                onExitToBridge = onExitToBridge
            )
        }
    }
}

@Composable
private fun PauseOverlay(
    sectorName: String,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onCalibrate: () -> Unit,
    onExit: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack.copy(alpha = 0.78f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp),
            shape = RoundedCornerShape(22.dp),
            color = DeckSurface,
            border = BorderStroke(1.dp, PlasmaCyan.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.pause_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = PlasmaCyan
                )
                Text(
                    text = sectorName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(6.dp))

                Button(
                    onClick = onResume,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("pause_resume_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PlasmaCyan,
                        contentColor = VoidBlack
                    )
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.pause_resume), style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = onRestart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pause_restart_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.pause_restart), style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = onCalibrate,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pause_calibrate_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.pause_calibrate), style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = onExit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pause_exit_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, LaserCrimson.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = stringResource(R.string.pause_exit),
                        style = MaterialTheme.typography.labelLarge,
                        color = LaserCrimson
                    )
                }
            }
        }
    }
}

@Composable
private fun VictoryOverlay(
    sectorName: String,
    goldParMs: Long,
    summary: RunCompletionSummary,
    hasNextSector: Boolean,
    onNextSector: () -> Unit,
    onReplay: () -> Unit,
    onExitToBridge: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack.copy(alpha = 0.82f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(24.dp),
            color = DeckSurface,
            border = BorderStroke(1.5.dp, SolarGold.copy(alpha = 0.7f))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (hasNextSector) {
                        stringResource(R.string.victory_title)
                    } else {
                        stringResource(R.string.victory_all_cleared)
                    },
                    style = MaterialTheme.typography.displaySmall,
                    color = SolarGold,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = sectorName,
                    style = MaterialTheme.typography.labelMedium,
                    color = PlasmaCyan
                )

                // Earned Medal Stars
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    for (i in 1..3) {
                        Icon(
                            imageVector = if (i <= summary.stars) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (i <= summary.stars) {
                                stringResource(R.string.cd_star_filled)
                            } else {
                                stringResource(R.string.cd_star_empty)
                            },
                            tint = if (i <= summary.stars) SolarGold else MutedSteel,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }

                if (summary.isNewRecord) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CheckpointEmerald.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, CheckpointEmerald)
                    ) {
                        Text(
                            text = stringResource(R.string.victory_new_record),
                            style = MaterialTheme.typography.labelMedium,
                            color = CheckpointEmerald,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                // Telemetry Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VictoryMetric(
                        label = stringResource(R.string.victory_time_label),
                        value = formatMillis(summary.timeMs),
                        modifier = Modifier.weight(1f)
                    )
                    VictoryMetric(
                        label = stringResource(R.string.victory_gold_target),
                        value = formatMillis(goldParMs),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VictoryMetric(
                        label = stringResource(R.string.victory_orbs_label),
                        value = "${summary.orbsCollected}/${summary.totalOrbs}",
                        modifier = Modifier.weight(1f)
                    )
                    VictoryMetric(
                        label = stringResource(R.string.victory_deaths_label),
                        value = "${summary.deaths}",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Cloud / Local Save Status
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudDone,
                        contentDescription = null,
                        tint = if (summary.syncedToCloud) CheckpointEmerald else PlasmaCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            !summary.isCloudBacked -> stringResource(R.string.saved_locally)
                            summary.syncedToCloud -> "Synced to cloud"
                            summary.syncError != null -> summary.syncError
                            else -> stringResource(R.string.syncing_cloud)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                if (hasNextSector) {
                    Button(
                        onClick = onNextSector,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("victory_next_sector_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PlasmaCyan,
                            contentColor = VoidBlack
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.victory_next_sector),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onReplay,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("victory_replay_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.victory_replay), style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onExitToBridge,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("victory_bridge_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.victory_bridge), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun VictoryMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = VoidBlack.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
