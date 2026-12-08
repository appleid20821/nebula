package com.example.game

import kotlin.math.hypot

data class Vec2(val x: Float, val y: Float) {
    operator fun plus(other: Vec2) = Vec2(x + other.x, y + other.y)
    operator fun minus(other: Vec2) = Vec2(x - other.x, y - other.y)
    operator fun times(scalar: Float) = Vec2(x * scalar, y * scalar)
    fun length(): Float = hypot(x, y)
    fun normalized(): Vec2 {
        val len = length()
        return if (len > 0.0001f) Vec2(x / len, y / len) else Vec2(0f, 0f)
    }
}

data class DeckRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun contains(x: Float, y: Float, margin: Float = 0f): Boolean =
        x >= left - margin && x <= right + margin && y >= top - margin && y <= bottom + margin
}

data class WallRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class LaserGate(
    val id: String,
    val start: Vec2,
    val end: Vec2,
    val periodSec: Float = 3.0f,
    val onDurationSec: Float = 1.4f,
    val phaseOffsetSec: Float = 0f
)

data class SwitchPad(
    val id: String,
    val pos: Vec2,
    val radius: Float = 24f,
    val label: String = "A"
)

data class SecurityDoor(
    val id: String,
    val switchId: String,
    val closedRect: WallRect,
    val slideOffset: Vec2
)

data class BoostPad(
    val rect: DeckRect,
    val dirX: Float,
    val dirY: Float,
    val strength: Float = 920f
)

data class JumpPad(
    val pos: Vec2,
    val radius: Float = 28f,
    val launchVz: Float = 430f,
    val assistVx: Float = 0f,
    val assistVy: Float = 0f
)

data class BumperNode(
    val pos: Vec2,
    val radius: Float = 22f,
    val impulse: Float = 380f
)

data class PatrolDrone(
    val id: String,
    val start: Vec2,
    val end: Vec2,
    val radius: Float = 17f,
    val cycleSec: Float = 3.6f,
    val phaseOffset: Float = 0f
)

data class PlasmaTurret(
    val id: String,
    val pos: Vec2,
    val dirX: Float,
    val dirY: Float,
    val fireIntervalSec: Float = 2.4f,
    val phaseOffsetSec: Float = 0f,
    val boltSpeed: Float = 230f
)

data class OrbPoint(
    val id: Int,
    val pos: Vec2
)

data class CheckpointPad(
    val id: String,
    val pos: Vec2,
    val radius: Float = 26f
)

enum class HazardTag(val label: String) {
    ABYSS("ABYSS"),
    LASERS("LASERS"),
    GATES("GATES"),
    JUMP_PADS("JUMPS"),
    BUMPERS("BUMPERS"),
    DRONES("DRONES"),
    TURRETS("TURRETS")
}

enum class SectorBiome {
    MARS,
    FOREST_SPRING,
    FOREST_AUTUMN,
    FOREST_WINTER,
    FOREST_WILDFIRE;

    val isForest: Boolean
        get() = this != MARS
}

data class ReentryRamp(
    val rect: DeckRect,
    val dirX: Float,
    val dirY: Float
)

data class SectorLevel(
    val number: Int,
    val name: String,
    val subtitle: String,
    val biome: SectorBiome = SectorBiome.MARS,
    val goldParMs: Long,
    val silverParMs: Long,
    val hazardTags: List<HazardTag>,
    val spawn: Vec2,
    val exitPos: Vec2,
    val exitRadius: Float = 30f,
    val decks: List<DeckRect>,
    val walls: List<WallRect>,
    val lasers: List<LaserGate> = emptyList(),
    val switches: List<SwitchPad> = emptyList(),
    val doors: List<SecurityDoor> = emptyList(),
    val boosts: List<BoostPad> = emptyList(),
    val jumpPads: List<JumpPad> = emptyList(),
    val bumpers: List<BumperNode> = emptyList(),
    val drones: List<PatrolDrone> = emptyList(),
    val turrets: List<PlasmaTurret> = emptyList(),
    val orbs: List<OrbPoint> = emptyList(),
    val checkpoints: List<CheckpointPad> = emptyList(),
    val reentryRamps: List<ReentryRamp> = emptyList()
)
