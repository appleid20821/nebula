package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ControlMode
import com.example.data.LevelProgress
import com.example.data.PilotProfile
import com.example.game.HazardTag
import com.example.game.SectorBiome
import com.example.game.SectorCatalog
import com.example.game.SectorLevel
import com.example.ui.theme.CheckpointEmerald
import com.example.ui.theme.DeckElevated
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.LaserCrimson
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.PlasmaCyan
import com.example.ui.theme.SolarGold
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.WarpViolet
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    profile: PilotProfile?,
    progressMap: Map<Int, LevelProgress>,
    isOfflineMode: Boolean,
    syncError: String?,
    onLaunchSector: (Int) -> Unit,
    onUpdateSettings: (ControlMode, Double, Boolean, Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    var showSettings by remember { mutableStateOf(false) }

    val totalSectors = SectorCatalog.sectors.size
    val activeProgress = remember(progressMap, totalSectors) {
        progressMap.filterKeys { it in 1..totalSectors }
    }
    val totalStars = activeProgress.values.sumOf { it.stars.toInt() }
    val clearedCount = activeProgress.size
    val totalOrbs = activeProgress.values.sumOf { it.bestOrbs.toInt() }
    val nextSectorNumber = remember(activeProgress, totalSectors) {
        (1..totalSectors).firstOrNull { !activeProgress.containsKey(it) } ?: totalSectors
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(VoidBlack, DeepSpace, VoidBlack)
                )
            )
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 166.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp)
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Command Bridge Header
            item(span = { GridItemSpan(maxLineSpan) }) {
                CommandBridgeHero(
                    pilotName = profile?.displayName ?: if (isOfflineMode) "Offline Pilot" else "Pilot",
                    isOfflineMode = isOfflineMode,
                    totalStars = totalStars,
                    maxStars = totalSectors * 3,
                    clearedCount = clearedCount,
                    totalSectors = totalSectors,
                    totalOrbs = totalOrbs,
                    nextSectorNumber = nextSectorNumber,
                    onLaunchNext = { onLaunchSector(nextSectorNumber) },
                    onOpenSettings = { showSettings = true },
                    onSignOut = onSignOut
                )
            }

            if (syncError != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, LaserCrimson.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = syncError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Section Title
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.home_command_bridge),
                        style = MaterialTheme.typography.titleLarge,
                        color = PlasmaCyan
                    )
                    Text(
                        text = "${profile?.resolvedControlMode()?.wireName ?: "HYBRID"} MODE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // All 10 Sectors Grid
            items(SectorCatalog.sectors, key = { it.number }) { sector ->
                SectorCard(
                    sector = sector,
                    progress = progressMap[sector.number],
                    isRecommended = sector.number == nextSectorNumber,
                    onClick = { onLaunchSector(sector.number) }
                )
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showSettings) {
        SettingsBottomSheet(
            profile = profile,
            onDismiss = { showSettings = false },
            onSave = { mode, sens, haptics, sound ->
                onUpdateSettings(mode, sens, haptics, sound)
                showSettings = false
            }
        )
    }
}

@Composable
private fun CommandBridgeHero(
    pilotName: String,
    isOfflineMode: Boolean,
    totalStars: Int,
    maxStars: Int,
    clearedCount: Int,
    totalSectors: Int,
    totalOrbs: Int,
    nextSectorNumber: Int,
    onLaunchNext: () -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = DeckSurface,
        border = BorderStroke(1.dp, PlasmaCyan.copy(alpha = 0.35f))
    ) {
        Box {
            Image(
                painter = painterResource(id = R.drawable.img_hero_nebula_core_1796596003152),
                contentDescription = stringResource(R.string.cd_hero_banner),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(232.dp)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to VoidBlack.copy(alpha = 0.55f),
                            0.5f to DeepSpace.copy(alpha = 0.78f),
                            1.0f to DeckSurface.copy(alpha = 0.98f)
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.img_icon_nebula_core_1796596001753),
                            contentDescription = stringResource(R.string.cd_app_emblem),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.app_name).uppercase(),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = pilotName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PlasmaCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isOfflineMode) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = SolarGold.copy(alpha = 0.18f),
                                        border = BorderStroke(0.8.dp, SolarGold.copy(alpha = 0.6f))
                                    ) {
                                        Text(
                                            text = stringResource(R.string.offline_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SolarGold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = stringResource(R.string.cd_settings),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = stringResource(R.string.cd_sign_out),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Telemetry Metrics Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryTile(
                        label = stringResource(R.string.home_stars_label),
                        value = "$totalStars/$maxStars",
                        accent = SolarGold,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryTile(
                        label = stringResource(R.string.home_cleared_label),
                        value = "$clearedCount/$totalSectors",
                        accent = CheckpointEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryTile(
                        label = stringResource(R.string.home_orbs_label),
                        value = "$totalOrbs",
                        accent = PlasmaCyan,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onLaunchNext,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("launch_next_sector_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PlasmaCyan,
                        contentColor = VoidBlack
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.home_play_next, nextSectorNumber),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryTile(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = VoidBlack.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SectorCard(
    sector: SectorLevel,
    progress: LevelProgress?,
    isRecommended: Boolean,
    onClick: () -> Unit
) {
    val stars = progress?.stars?.toInt() ?: 0
    val borderColor = when {
        isRecommended -> PlasmaCyan
        stars == 3 -> SolarGold.copy(alpha = 0.7f)
        stars > 0 -> CheckpointEmerald.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outline
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sector_card_${sector.number}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (isRecommended) DeckElevated else DeckSurface,
        border = BorderStroke(if (isRecommended) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.home_sector_number, sector.number),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isRecommended) PlasmaCyan else MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 3-Star Medal Indicator
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (i in 1..3) {
                        Icon(
                            imageVector = if (i <= stars) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (i <= stars) {
                                stringResource(R.string.cd_star_filled)
                            } else {
                                stringResource(R.string.cd_star_empty)
                            },
                            tint = if (i <= stars) SolarGold else MutedSteel,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Text(
                text = sector.name,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Season + Hazard Badges
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (sector.biome.isForest) {
                    SeasonBiomeChip(biome = sector.biome)
                }
                sector.hazardTags.take(3).forEach { tag ->
                    HazardChip(tag = tag)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (progress != null) {
                        stringResource(R.string.home_sector_best, formatMillis(progress.bestTimeMs))
                    } else {
                        stringResource(R.string.home_sector_unplayed)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (progress != null) CheckpointEmerald else PlasmaCyan
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = SolarGold,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${progress?.bestOrbs ?: 0}/${sector.orbs.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SeasonBiomeChip(biome: SectorBiome) {
    val (labelRes, color) = when (biome) {
        SectorBiome.FOREST_SPRING -> R.string.biome_spring to CheckpointEmerald
        SectorBiome.FOREST_AUTUMN -> R.string.biome_autumn to SolarGold
        SectorBiome.FOREST_WINTER -> R.string.biome_winter to PlasmaCyan
        SectorBiome.FOREST_WILDFIRE -> R.string.biome_wildfire to LaserCrimson
        SectorBiome.MARS -> return
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.22f),
        border = BorderStroke(0.9.dp, color.copy(alpha = 0.7f))
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun HazardChip(tag: HazardTag) {
    val color = when (tag) {
        HazardTag.LASERS, HazardTag.TURRETS, HazardTag.DRONES -> LaserCrimson
        HazardTag.JUMP_PADS -> WarpViolet
        HazardTag.GATES -> CheckpointEmerald
        HazardTag.BUMPERS -> PlasmaCyan
        HazardTag.ABYSS -> SolarGold
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(0.75.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = tag.label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsBottomSheet(
    profile: PilotProfile?,
    onDismiss: () -> Unit,
    onSave: (ControlMode, Double, Boolean, Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedMode by remember(profile) {
        mutableStateOf(profile?.resolvedControlMode() ?: ControlMode.HYBRID)
    }
    var sensitivity by remember(profile) {
        mutableDoubleStateOf((profile?.sensitivity ?: 1.0).coerceIn(0.5, 2.2))
    }
    var haptics by remember(profile) { mutableStateOf(profile?.hapticsEnabled ?: true) }
    var sound by remember(profile) { mutableStateOf(profile?.soundEnabled ?: true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DeckSurface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = PlasmaCyan
            )

            // Control Mode Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.settings_control_mode),
                    style = MaterialTheme.typography.titleMedium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        ControlMode.HYBRID to "Hybrid",
                        ControlMode.TOUCH to "Touch",
                        ControlMode.TILT to "Tilt"
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = { selectedMode = mode },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("control_mode_${mode.wireName.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PlasmaCyan,
                                selectedLabelColor = VoidBlack
                            )
                        )
                    }
                }
            }

            // Sensitivity Slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.settings_sensitivity),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = String.format(Locale.US, "%.1fx", sensitivity),
                        style = MaterialTheme.typography.labelMedium,
                        color = PlasmaCyan
                    )
                }
                Slider(
                    value = sensitivity.toFloat(),
                    onValueChange = { sensitivity = it.toDouble() },
                    valueRange = 0.5f..2.2f,
                    colors = SliderDefaults.colors(
                        thumbColor = PlasmaCyan,
                        activeTrackColor = PlasmaCyan
                    )
                )
            }

            // Haptics & Sound Toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_haptics),
                    style = MaterialTheme.typography.titleMedium
                )
                Switch(
                    checked = haptics,
                    onCheckedChange = { haptics = it },
                    modifier = Modifier.testTag("haptics_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = VoidBlack,
                        checkedTrackColor = PlasmaCyan
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_sound),
                    style = MaterialTheme.typography.titleMedium
                )
                Switch(
                    checked = sound,
                    onCheckedChange = { sound = it },
                    modifier = Modifier.testTag("sound_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = VoidBlack,
                        checkedTrackColor = PlasmaCyan
                    )
                )
            }

            Button(
                onClick = { onSave(selectedMode, sensitivity, haptics, sound) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("settings_save_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PlasmaCyan,
                    contentColor = VoidBlack
                )
            ) {
                Text(
                    text = stringResource(R.string.settings_close),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

fun formatMillis(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalSeconds = clamped / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val centis = (clamped % 1000L) / 10L
    return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centis)
}
