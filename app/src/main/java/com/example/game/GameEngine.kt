package com.example.game

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class GamePhase {
    PLAYING,
    FALLING,
    DESTROYED,
    COMPLETED
}

enum class GameEvent {
    WALL_BOUNCE,
    BUMPER_HIT,
    ORB_COLLECTED,
    SWITCH_ACTIVATED,
    JUMP_LAUNCH,
    CHECKPOINT_REACHED,
    HAZARD_HIT,
    ABYSS_FALL,
    LEVEL_COMPLETE
}

data class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float,
    val maxLife: Float,
    val radius: Float,
    val color: Color
)

data class Shockwave(
    val x: Float,
    val y: Float,
    var progress: Float,
    val maxRadius: Float,
    val color: Color
)

data class PlasmaBolt(
    var x: Float,
    var y: Float,
    val vx: Float,
    val vy: Float,
    val radius: Float = 7.5f,
    var life: Float = 5f
)

data class TrailSample(
    val x: Float,
    val y: Float,
    val z: Float
)

data class GameSnapshot(
    val level: SectorLevel,
    val phase: GamePhase,
    val ballX: Float,
    val ballY: Float,
    val ballZ: Float,
    val ballVx: Float,
    val ballVy: Float,
    val rollPhaseX: Float,
    val rollPhaseY: Float,
    val fallProgress: Float,
    val invulnerableSec: Float,
    val camX: Float,
    val camY: Float,
    val camZoom: Float,
    val shakeMagnitude: Float,
    val elapsedMs: Long,
    val simTimeSec: Float,
    val deaths: Int,
    val collectedOrbIds: Set<Int>,
    val activatedSwitchIds: Set<String>,
    val doorOpenProgress: Map<String, Float>,
    val activeCheckpointId: String?,
    val spawnPos: Vec2,
    val dronePositions: Map<String, Vec2>,
    val bolts: List<PlasmaBolt>,
    val particles: List<Particle>,
    val shockwaves: List<Shockwave>,
    val trail: List<TrailSample>,
    val warpPullProgress: Float,
    val isOffTrack: Boolean,
    val reentryRamps: List<ReentryRamp>,
    val interactivePlants: List<InteractivePlant>,
    val leafDebris: List<LeafDebris>
)

class GameEngine(private val level: SectorLevel) {
    companion object {
        const val BALL_RADIUS = 17.5f
        private const val BASE_ACCEL = 980f
        private const val FRICTION_RATE = 1.9f
        private const val MAX_SPEED = 470f
        private const val BOOST_MAX_SPEED = 680f
        private const val GRAVITY_Z = 980f
        private const val WALL_RESTITUTION = 0.48f
        private const val FALL_DURATION_SEC = 2.0f
        private const val DESTROY_DURATION_SEC = 0.65f
        private const val JUMP_COOLDOWN_SEC = 0.25f
        private const val LASER_CLEAR_Z = 14f
    }

    private var phase = GamePhase.PLAYING
    private var ballX = level.spawn.x
    private var ballY = level.spawn.y
    private var ballZ = 0f
    private var ballVx = 0f
    private var ballVy = 0f
    private var ballVz = 0f
    private var rollPhaseX = 0f
    private var rollPhaseY = 0f
    private var fallTimer = 0f
    private var destroyTimer = 0f
    private var invulnerableSec = 0.6f
    private var jumpCooldownSec = 0f
    private var warpPullProgress = 0f
    private var isOffTrack = false
    private val resolvedRamps: List<ReentryRamp> = resolveRamps(level)

    private var camX = level.spawn.x
    private var camY = level.spawn.y - 72f
    private var camZoom = 1.12f
    private var shakeMagnitude = 0f

    private var simTimeSec = 0f
    private var elapsedMs = 0L
    private var deaths = 0

    private var spawnPos = level.spawn
    private var activeCheckpointId: String? = null
    private val collectedOrbIds = mutableSetOf<Int>()
    private val activatedSwitchIds = mutableSetOf<String>()
    private val doorOpenProgress = level.doors.associate { it.id to 0f }.toMutableMap()
    private val turretCooldowns = level.turrets.associate {
        it.id to (it.fireIntervalSec - (it.phaseOffsetSec % it.fireIntervalSec))
    }.toMutableMap()
    private val dronePositions = level.drones.associate { it.id to it.start }.toMutableMap()

    private val bolts = mutableListOf<PlasmaBolt>()
    private val particles = mutableListOf<Particle>()
    private val shockwaves = mutableListOf<Shockwave>()
    private val trail = ArrayDeque<TrailSample>(24)
    private val foliageSim = InteractiveFoliageSim(level)
    private var trailTick = 0f
    private var bounceSoundCooldown = 0f

    fun reset() {
        phase = GamePhase.PLAYING
        ballX = level.spawn.x
        ballY = level.spawn.y
        ballZ = 0f
        ballVx = 0f
        ballVy = 0f
        ballVz = 0f
        rollPhaseX = 0f
        rollPhaseY = 0f
        fallTimer = 0f
        destroyTimer = 0f
        invulnerableSec = 0.6f
        jumpCooldownSec = 0f
        warpPullProgress = 0f
        isOffTrack = false
        camX = level.spawn.x
        camY = level.spawn.y - 72f
        camZoom = 1.12f
        shakeMagnitude = 0f
        simTimeSec = 0f
        elapsedMs = 0L
        deaths = 0
        spawnPos = level.spawn
        activeCheckpointId = null
        collectedOrbIds.clear()
        activatedSwitchIds.clear()
        doorOpenProgress.keys.forEach { doorOpenProgress[it] = 0f }
        level.turrets.forEach {
            turretCooldowns[it.id] = it.fireIntervalSec - (it.phaseOffsetSec % it.fireIntervalSec)
        }
        bolts.clear()
        particles.clear()
        shockwaves.clear()
        trail.clear()
        foliageSim.reset()
    }

    fun step(
        rawDt: Float,
        inputX: Float,
        inputY: Float,
        sensitivity: Float,
        onEvent: (GameEvent) -> Unit
    ): GameSnapshot {
        val dt = rawDt.coerceIn(0.001f, 0.04f)
        simTimeSec += dt
        bounceSoundCooldown = max(0f, bounceSoundCooldown - dt)
        shakeMagnitude = max(0f, shakeMagnitude - dt * 28f)

        updateDoors(dt)
        updateDrones()
        updateTurrets(dt)
        updateParticlesAndShockwaves(dt)

        when (phase) {
            GamePhase.PLAYING -> {
                elapsedMs += (dt * 1000f).toLong()
                invulnerableSec = max(0f, invulnerableSec - dt)
                jumpCooldownSec = max(0f, jumpCooldownSec - dt)
                stepBallPhysics(dt, inputX, inputY, sensitivity, onEvent)
            }
            GamePhase.FALLING -> {
                elapsedMs += (dt * 1000f).toLong()
                fallTimer += dt
                ballX += ballVx * dt * 0.6f
                ballY += ballVy * dt * 0.6f
                rollPhaseX += dt * 14f
                if (Random.nextFloat() < 0.5f) {
                    val isForest = level.biome.isForest
                    spawnParticle(
                        x = ballX + Random.nextFloat() * 24f - 12f,
                        y = ballY + Random.nextFloat() * 24f - 12f,
                        vx = Random.nextFloat() * 50f - 25f,
                        vy = Random.nextFloat() * 50f - 25f,
                        life = 0.45f,
                        radius = 3.8f,
                        color = if (isForest) Color(0xFF56C44D) else Color(0xFFD6784B)
                    )
                }
                if (fallTimer >= FALL_DURATION_SEC) {
                    respawnAtCheckpoint()
                }
            }
            GamePhase.DESTROYED -> {
                elapsedMs += (dt * 1000f).toLong()
                destroyTimer += dt
                if (destroyTimer >= DESTROY_DURATION_SEC) {
                    respawnAtCheckpoint()
                }
            }
            GamePhase.COMPLETED -> {
                warpPullProgress = min(1f, warpPullProgress + dt * 2.2f)
                ballX += (level.exitPos.x - ballX) * min(1f, dt * 9f)
                ballY += (level.exitPos.y - ballY) * min(1f, dt * 9f)
                rollPhaseX += dt * 14f
            }
        }

        val foliageContact = foliageSim.step(
            dt = dt,
            ballX = ballX,
            ballY = ballY,
            ballZ = ballZ,
            ballVx = ballVx,
            ballVy = ballVy,
            ballRadius = BALL_RADIUS
        )
        if (foliageContact.strongImpact) {
            shakeMagnitude = max(shakeMagnitude, 2.8f)
        }

        // Smooth camera tracking with upward forward look-ahead & dynamic zoom (in on-track, out off-track)
        val forwardLeadY = if (isOffTrack) -44f else -76f
        val targetCamX = ballX + (ballVx * 0.14f).coerceIn(-65f, 65f)
        val targetCamY = ballY + forwardLeadY + (ballVy * 0.16f).coerceIn(-75f, 55f)
        val camLerp = 1f - exp(-7.2f * dt)
        camX += (targetCamX - camX) * camLerp
        camY += (targetCamY - camY) * camLerp

        val targetZoom = if (isOffTrack) 0.85f else 1.12f
        val zoomLerp = 1f - exp(-3.4f * dt)
        camZoom += (targetZoom - camZoom) * zoomLerp

        return buildSnapshot()
    }

    private fun stepBallPhysics(
        dt: Float,
        inputX: Float,
        inputY: Float,
        sensitivity: Float,
        onEvent: (GameEvent) -> Unit
    ) {
        val clampedInX = inputX.coerceIn(-1f, 1f)
        val clampedInY = inputY.coerceIn(-1f, 1f)

        // Reduced steering authority while airborne for authentic jump arcs
        val airControl = if (ballZ > 1f) 0.45f else 1.0f
        val accel = BASE_ACCEL * sensitivity.coerceIn(0.4f, 2.5f) * airControl
        ballVx += clampedInX * accel * dt
        ballVy += clampedInY * accel * dt

        // Boost pads (only when on deck)
        var onBoost = false
        if (ballZ <= 2f) {
            for (boost in level.boosts) {
                if (boost.rect.contains(ballX, ballY, margin = 4f)) {
                    ballVx += boost.dirX * boost.strength * dt
                    ballVy += boost.dirY * boost.strength * dt
                    onBoost = true
                    if (Random.nextFloat() < 0.35f) {
                        spawnParticle(
                            x = ballX - boost.dirX * 12f,
                            y = ballY - boost.dirY * 12f,
                            vx = -boost.dirX * 80f + Random.nextFloat() * 40f - 20f,
                            vy = -boost.dirY * 80f + Random.nextFloat() * 40f - 20f,
                            life = 0.25f,
                            radius = 3.2f,
                            color = Color(0xFFFF9E2C)
                        )
                    }
                }
            }
        }

        // Rolling damping
        val damping = exp(-(if (ballZ > 1f) 0.35f else FRICTION_RATE) * dt)
        ballVx *= damping
        ballVy *= damping

        // Speed clamp
        val maxAllowed = if (onBoost || ballZ > 1f) BOOST_MAX_SPEED else MAX_SPEED
        val speed = hypot(ballVx, ballVy)
        if (speed > maxAllowed) {
            val scale = maxAllowed / speed
            ballVx *= scale
            ballVy *= scale
        }

        // Integrate position
        ballX += ballVx * dt
        ballY += ballVy * dt
        rollPhaseX += (ballVx * dt) / BALL_RADIUS
        rollPhaseY += (ballVy * dt) / BALL_RADIUS

        // Z-axis jump arc
        if (ballZ > 0f || ballVz > 0f) {
            ballZ += ballVz * dt
            ballVz -= GRAVITY_Z * dt
            if (ballZ <= 0f) {
                ballZ = 0f
                if (ballVz < -160f) {
                    ballVz = -ballVz * 0.22f
                    spawnShockwave(ballX, ballY, 34f, Color(0xFF00E5FF))
                } else {
                    ballVz = 0f
                }
            }
        }

        // Trail recording
        trailTick += dt
        if (trailTick >= 0.025f) {
            trailTick = 0f
            if (trail.size >= 18) trail.removeFirst()
            trail.addLast(TrailSample(ballX, ballY, ballZ))
        }

        if (!isOffTrack) {
            // Resolve solid wall & closed security door collisions (on elevated deck)
            val allWalls = buildList {
                addAll(level.walls)
                for (door in level.doors) {
                    val p = doorOpenProgress[door.id] ?: 0f
                    if (p < 0.88f) {
                        val ox = door.slideOffset.x * p
                        val oy = door.slideOffset.y * p
                        add(
                            WallRect(
                                left = door.closedRect.left + ox,
                                top = door.closedRect.top + oy,
                                right = door.closedRect.right + ox,
                                bottom = door.closedRect.bottom + oy
                            )
                        )
                    }
                }
            }
            resolveWallCollisions(allWalls, onEvent)

            // Resolve plasma bumpers
            for (bumper in level.bumpers) {
                val dx = ballX - bumper.pos.x
                val dy = ballY - bumper.pos.y
                val dist = hypot(dx, dy)
                val minDist = BALL_RADIUS + bumper.radius
                if (dist < minDist && ballZ < 24f) {
                    val nx = if (dist > 0.001f) dx / dist else 1f
                    val ny = if (dist > 0.001f) dy / dist else 0f
                    ballX = bumper.pos.x + nx * minDist
                    ballY = bumper.pos.y + ny * minDist
                    ballVx = nx * bumper.impulse
                    ballVy = ny * bumper.impulse
                    shakeMagnitude = max(shakeMagnitude, 6.5f)
                    spawnBurst(bumper.pos.x + nx * bumper.radius, bumper.pos.y + ny * bumper.radius, 10, Color(0xFF8B5CF6))
                    spawnShockwave(bumper.pos.x, bumper.pos.y, bumper.radius * 2.5f, Color(0xFF00E5FF))
                    onEvent(GameEvent.BUMPER_HIT)
                }
            }

            // Check jump pads
            if (ballZ <= 3f && jumpCooldownSec <= 0f) {
                for (pad in level.jumpPads) {
                    if (hypot(ballX - pad.pos.x, ballY - pad.pos.y) <= pad.radius + 6f) {
                        ballVz = pad.launchVz
                        ballZ = 2f
                        if (pad.assistVx != 0f) {
                            ballVx = if (pad.assistVx > 0f) max(ballVx, pad.assistVx) else min(ballVx, pad.assistVx)
                        }
                        if (pad.assistVy != 0f) {
                            ballVy = if (pad.assistVy > 0f) max(ballVy, pad.assistVy) else min(ballVy, pad.assistVy)
                        }
                        jumpCooldownSec = JUMP_COOLDOWN_SEC
                        spawnShockwave(pad.pos.x, pad.pos.y, 58f, Color(0xFF8B5CF6))
                        spawnBurst(pad.pos.x, pad.pos.y, 12, Color(0xFF7AF3FF))
                        onEvent(GameEvent.JUMP_LAUNCH)
                        break
                    }
                }
            }

            // Check switches
            if (ballZ < 16f) {
                for (sw in level.switches) {
                    if (sw.id !in activatedSwitchIds && hypot(ballX - sw.pos.x, ballY - sw.pos.y) <= sw.radius + 8f) {
                        activatedSwitchIds.add(sw.id)
                        spawnShockwave(sw.pos.x, sw.pos.y, 70f, Color(0xFF10E896))
                        spawnBurst(sw.pos.x, sw.pos.y, 14, Color(0xFF10E896))
                        onEvent(GameEvent.SWITCH_ACTIVATED)
                    }
                }
            }

            // Check checkpoints
            if (ballZ < 18f) {
                for (cp in level.checkpoints) {
                    if (cp.id != activeCheckpointId && hypot(ballX - cp.pos.x, ballY - cp.pos.y) <= cp.radius + 8f) {
                        activeCheckpointId = cp.id
                        spawnPos = cp.pos
                        spawnShockwave(cp.pos.x, cp.pos.y, 64f, Color(0xFF00E5FF))
                        onEvent(GameEvent.CHECKPOINT_REACHED)
                    }
                }
            }

            // Check energy orbs (collectible even mid-air!)
            for (orb in level.orbs) {
                if (orb.id !in collectedOrbIds && hypot(ballX - orb.pos.x, ballY - orb.pos.y) <= BALL_RADIUS + 14f) {
                    collectedOrbIds.add(orb.id)
                    spawnBurst(orb.pos.x, orb.pos.y, 10, Color(0xFFFFB800))
                    spawnShockwave(orb.pos.x, orb.pos.y, 38f, Color(0xFFFFD866))
                    onEvent(GameEvent.ORB_COLLECTED)
                }
            }

            // Check exit warp gate!
            if (hypot(ballX - level.exitPos.x, ballY - level.exitPos.y) <= level.exitRadius + 4f && ballZ < 22f) {
                phase = GamePhase.COMPLETED
                spawnShockwave(level.exitPos.x, level.exitPos.y, 110f, Color(0xFF00E5FF))
                spawnBurst(level.exitPos.x, level.exitPos.y, 26, Color(0xFF7AF3FF))
                onEvent(GameEvent.LEVEL_COMPLETE)
                return
            }

            // Check if ball dropped off the raised main path down into the foliage shoulder
            if (ballZ <= 0.5f) {
                val onDeck = level.decks.any { it.contains(ballX, ballY, margin = 4f) }
                val onRamp = resolvedRamps.any { it.rect.contains(ballX, ballY, margin = 2f) }
                if (!onDeck && !onRamp) {
                    isOffTrack = true
                    shakeMagnitude = max(shakeMagnitude, 3.8f)
                    if (!level.biome.isForest) {
                        spawnBurst(ballX, ballY, 10, Color(0xFFD6784B))
                    }
                }
            }
        } else {
            // OFF-TRACK MODE: Limited outer foliage shoulder + closed main path with open re-entry ramps!
            val foliageDrag = exp(-2.35f * dt)
            ballVx *= foliageDrag
            ballVy *= foliageDrag

            // 1. Check if ball is entering through one of the designated OPEN re-entry ramps
            val activeRamp = resolvedRamps.firstOrNull { isInsideRampMouth(it, ballX, ballY) }
            if (activeRamp != null) {
                // Gentle assist up the ramp when player steers inward
                val inDot = inputX * activeRamp.dirX + inputY * activeRamp.dirY
                if (inDot > 0.1f) {
                    ballVx += activeRamp.dirX * 150f * dt
                    ballVy += activeRamp.dirY * 150f * dt
                }
                // Climb back onto main deck once past the ramp lip!
                val backOnDeck = level.decks.any { it.contains(ballX, ballY, margin = -5f) }
                if (backOnDeck) {
                    isOffTrack = false
                    spawnShockwave(ballX, ballY, 54f, Color(0xFF10E896))
                    spawnBurst(ballX, ballY, 12, Color(0xFF10E896))
                }
            } else {
                // Main path edges are CLOSED from outside — block & slide along raised deck curb!
                resolveClosedDeckCurbCollisions(onEvent)
            }

            // 2. Comfortable outer movement corridor around the track (118 units forest shoulder)
            var bestX = ballX
            var bestY = ballY
            var minDst = Float.MAX_VALUE
            for (deck in level.decks) {
                val cx = ballX.coerceIn(deck.left, deck.right)
                val cy = ballY.coerceIn(deck.top, deck.bottom)
                val dist = hypot(ballX - cx, ballY - cy)
                if (dist < minDst) {
                    minDst = dist
                    bestX = cx
                    bestY = cy
                }
            }
            val maxOuterDist = 118f
            if (minDst > maxOuterDist) {
                val dx = ballX - bestX
                val dy = ballY - bestY
                val dist = hypot(dx, dy).coerceAtLeast(0.001f)
                val nx = dx / dist
                val ny = dy / dist
                ballX = bestX + nx * maxOuterDist
                ballY = bestY + ny * maxOuterDist

                // Smoothly slide along the deep forest treeline without sticking
                val outwardVn = ballVx * nx + ballVy * ny
                if (outwardVn > 0f) {
                    ballVx -= outwardVn * 1.35f * nx
                    ballVy -= outwardVn * 1.35f * ny
                }
            }

            val isForest = level.biome.isForest
            if (!isForest && Random.nextFloat() < 0.45f) {
                spawnParticle(
                    x = ballX + Random.nextFloat() * 14f - 7f,
                    y = ballY + Random.nextFloat() * 14f - 7f,
                    vx = Random.nextFloat() * 30f - 15f,
                    vy = Random.nextFloat() * 30f - 15f,
                    life = 0.35f,
                    radius = 3f,
                    color = Color(0xFFD6784B)
                )
            }
            return
        }

        // Check lethal hazards (respect brief spawn invulnerability)
        if (invulnerableSec <= 0f) {
            // 1. Active laser beams (jumpable when z > LASER_CLEAR_Z)
            if (ballZ < LASER_CLEAR_Z) {
                for (laser in level.lasers) {
                    if (isLaserActive(laser, simTimeSec)) {
                        val dist = pointToSegmentDist(ballX, ballY, laser.start.x, laser.start.y, laser.end.x, laser.end.y)
                        if (dist <= BALL_RADIUS - 2f) {
                            triggerDestruction(onEvent)
                            return
                        }
                    }
                }
            }

            // 2. Patrol drones
            if (ballZ < 22f) {
                for (drone in level.drones) {
                    val pos = dronePositions[drone.id] ?: drone.start
                    if (hypot(ballX - pos.x, ballY - pos.y) <= BALL_RADIUS + drone.radius - 3f) {
                        triggerDestruction(onEvent)
                        return
                    }
                }
            }

            // 3. Plasma turret bolts
            if (ballZ < 20f) {
                val iter = bolts.iterator()
                while (iter.hasNext()) {
                    val bolt = iter.next()
                    if (hypot(ballX - bolt.x, ballY - bolt.y) <= BALL_RADIUS + bolt.radius - 2f) {
                        iter.remove()
                        triggerDestruction(onEvent)
                        return
                    }
                }
            }
        }
    }

    private fun resolveWallCollisions(walls: List<WallRect>, onEvent: (GameEvent) -> Unit) {
        for (wall in walls) {
            val closestX = ballX.coerceIn(wall.left, wall.right)
            val closestY = ballY.coerceIn(wall.top, wall.bottom)
            val dx = ballX - closestX
            val dy = ballY - closestY
            val distSq = dx * dx + dy * dy
            if (distSq < BALL_RADIUS * BALL_RADIUS) {
                val dist = hypot(dx, dy)
                val nx: Float
                val ny: Float
                val penetration: Float
                if (dist > 0.0001f) {
                    nx = dx / dist
                    ny = dy / dist
                    penetration = BALL_RADIUS - dist
                } else {
                    // Fallback push along shallowest axis if center penetrated
                    val dLeft = abs(ballX - wall.left)
                    val dRight = abs(wall.right - ballX)
                    val dTop = abs(ballY - wall.top)
                    val dBottom = abs(wall.bottom - ballY)
                    val minEdge = min(min(dLeft, dRight), min(dTop, dBottom))
                    when (minEdge) {
                        dLeft -> { nx = -1f; ny = 0f }
                        dRight -> { nx = 1f; ny = 0f }
                        dTop -> { nx = 0f; ny = -1f }
                        else -> { nx = 0f; ny = 1f }
                    }
                    penetration = BALL_RADIUS
                }
                ballX += nx * penetration
                ballY += ny * penetration

                val vn = ballVx * nx + ballVy * ny
                if (vn < 0f) {
                    ballVx -= (1f + WALL_RESTITUTION) * vn * nx
                    ballVy -= (1f + WALL_RESTITUTION) * vn * ny
                    val impactSpeed = -vn
                    if (impactSpeed > 130f && bounceSoundCooldown <= 0f) {
                        bounceSoundCooldown = 0.09f
                        shakeMagnitude = max(shakeMagnitude, (impactSpeed / 110f).coerceIn(1.5f, 5.5f))
                        spawnBurst(closestX, closestY, 6, Color(0xFF7AF3FF))
                        onEvent(GameEvent.WALL_BOUNCE)
                    }
                }
            }
        }
    }

    private fun triggerDestruction(onEvent: (GameEvent) -> Unit) {
        phase = GamePhase.DESTROYED
        destroyTimer = 0f
        deaths++
        shakeMagnitude = 11f
        spawnBurst(ballX, ballY, 22, Color(0xFFFF2A5F))
        spawnShockwave(ballX, ballY, 72f, Color(0xFFFF2A5F))
        onEvent(GameEvent.HAZARD_HIT)
    }

    private fun respawnAtCheckpoint() {
        phase = GamePhase.PLAYING
        ballX = spawnPos.x
        ballY = spawnPos.y
        ballZ = 0f
        ballVx = 0f
        ballVy = 0f
        ballVz = 0f
        fallTimer = 0f
        destroyTimer = 0f
        isOffTrack = false
        invulnerableSec = 0.9f
        trail.clear()
        spawnShockwave(ballX, ballY, 55f, Color(0xFF00E5FF))
    }

    private fun isInsideRampMouth(ramp: ReentryRamp, x: Float, y: Float): Boolean {
        val r = ramp.rect
        return if (abs(ramp.dirY) > 0.5f) {
            // Vertical ramp (entering north/south): strictly inside left..right mouth width
            x >= r.left + 6f && x <= r.right - 6f && y >= r.top - 10f && y <= r.bottom + 10f
        } else {
            // Horizontal ramp (entering east/west): strictly inside top..bottom mouth height
            y >= r.top + 6f && y <= r.bottom - 6f && x >= r.left - 10f && x <= r.right + 10f
        }
    }

    private fun resolveClosedDeckCurbCollisions(onEvent: (GameEvent) -> Unit) {
        val curbRadius = BALL_RADIUS * 0.95f
        for (deck in level.decks) {
            val closestX = ballX.coerceIn(deck.left, deck.right)
            val closestY = ballY.coerceIn(deck.top, deck.bottom)
            val dx = ballX - closestX
            val dy = ballY - closestY
            val distSq = dx * dx + dy * dy
            if (distSq < curbRadius * curbRadius) {
                val dist = hypot(dx, dy)
                val nx: Float
                val ny: Float
                val penetration: Float
                if (dist > 0.0001f) {
                    nx = dx / dist
                    ny = dy / dist
                    penetration = curbRadius - dist
                } else {
                    val dLeft = abs(ballX - deck.left)
                    val dRight = abs(deck.right - ballX)
                    val dTop = abs(ballY - deck.top)
                    val dBottom = abs(deck.bottom - ballY)
                    val minEdge = min(min(dLeft, dRight), min(dTop, dBottom))
                    when (minEdge) {
                        dLeft -> { nx = -1f; ny = 0f }
                        dRight -> { nx = 1f; ny = 0f }
                        dTop -> { nx = 0f; ny = -1f }
                        else -> { nx = 0f; ny = 1f }
                    }
                    penetration = curbRadius
                }
                ballX += nx * penetration
                ballY += ny * penetration

                val vn = ballVx * nx + ballVy * ny
                if (vn < 0f) {
                    ballVx -= (1f + 0.35f) * vn * nx
                    ballVy -= (1f + 0.35f) * vn * ny
                    val impactSpeed = -vn
                    if (impactSpeed > 110f && bounceSoundCooldown <= 0f) {
                        bounceSoundCooldown = 0.11f
                        shakeMagnitude = max(shakeMagnitude, 2.5f)
                        spawnBurst(closestX, closestY, 5, Color(0xFFFFAA00))
                        onEvent(GameEvent.WALL_BOUNCE)
                    }
                }
            }
        }
    }

    private fun resolveRamps(level: SectorLevel): List<ReentryRamp> {
        if (level.reentryRamps.isNotEmpty()) return level.reentryRamps
        val auto = mutableListOf<ReentryRamp>()
        fun blockedByWallOrDeck(x: Float, y: Float): Boolean {
            if (level.decks.any { it.contains(x, y, margin = 4f) }) return true
            return level.walls.any { w -> x >= w.left - 14f && x <= w.right + 14f && y >= w.top - 14f && y <= w.bottom + 14f }
        }
        for (deck in level.decks) {
            val midX = (deck.left + deck.right) * 0.5f
            val midY = (deck.top + deck.bottom) * 0.5f
            val w = deck.right - deck.left
            val h = deck.bottom - deck.top
            if (w >= 110f && !blockedByWallOrDeck(midX, deck.bottom + 24f)) {
                auto.add(ReentryRamp(DeckRect(midX - 36f, deck.bottom - 10f, midX + 36f, deck.bottom + 40f), 0f, -1f))
            } else if (w >= 110f && !blockedByWallOrDeck(midX, deck.top - 24f)) {
                auto.add(ReentryRamp(DeckRect(midX - 36f, deck.top - 40f, midX + 36f, deck.top + 10f), 0f, 1f))
            } else if (h >= 110f && !blockedByWallOrDeck(deck.right + 24f, midY)) {
                auto.add(ReentryRamp(DeckRect(deck.right - 10f, midY - 36f, deck.right + 40f, midY + 36f), -1f, 0f))
            } else if (h >= 110f && !blockedByWallOrDeck(deck.left - 24f, midY)) {
                auto.add(ReentryRamp(DeckRect(deck.left - 40f, midY - 36f, deck.left + 10f, midY + 36f), 1f, 0f))
            }
        }
        return auto
    }

    private fun updateDoors(dt: Float) {
        for (door in level.doors) {
            val target = if (door.switchId in activatedSwitchIds) 1f else 0f
            val cur = doorOpenProgress[door.id] ?: 0f
            if (cur != target) {
                val next = if (target > cur) min(1f, cur + dt * 2.2f) else max(0f, cur - dt * 2.2f)
                doorOpenProgress[door.id] = next
            }
        }
    }

    private fun updateDrones() {
        for (drone in level.drones) {
            val t = ((simTimeSec + drone.phaseOffset) / drone.cycleSec) * 2f * PI.toFloat()
            val alpha = 0.5f - 0.5f * cos(t)
            val x = drone.start.x + (drone.end.x - drone.start.x) * alpha
            val y = drone.start.y + (drone.end.y - drone.start.y) * alpha
            dronePositions[drone.id] = Vec2(x, y)
        }
    }

    private fun updateTurrets(dt: Float) {
        for (turret in level.turrets) {
            val remaining = (turretCooldowns[turret.id] ?: turret.fireIntervalSec) - dt
            if (remaining <= 0f) {
                turretCooldowns[turret.id] = turret.fireIntervalSec
                val dir = Vec2(turret.dirX, turret.dirY).normalized()
                bolts.add(
                    PlasmaBolt(
                        x = turret.pos.x + dir.x * 20f,
                        y = turret.pos.y + dir.y * 20f,
                        vx = dir.x * turret.boltSpeed,
                        vy = dir.y * turret.boltSpeed
                    )
                )
            } else {
                turretCooldowns[turret.id] = remaining
            }
        }

        val iter = bolts.iterator()
        while (iter.hasNext()) {
            val bolt = iter.next()
            bolt.x += bolt.vx * dt
            bolt.y += bolt.vy * dt
            bolt.life -= dt
            val hitWall = level.walls.any { w ->
                bolt.x + bolt.radius > w.left && bolt.x - bolt.radius < w.right &&
                    bolt.y + bolt.radius > w.top && bolt.y - bolt.radius < w.bottom
            }
            if (bolt.life <= 0f || hitWall) {
                if (hitWall) {
                    spawnBurst(bolt.x, bolt.y, 5, Color(0xFFFF6B93))
                }
                iter.remove()
            }
        }
    }

    private fun updateParticlesAndShockwaves(dt: Float) {
        val pIter = particles.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vx *= 0.94f
            p.vy *= 0.94f
            p.life -= dt
            if (p.life <= 0f) pIter.remove()
        }

        val sIter = shockwaves.iterator()
        while (sIter.hasNext()) {
            val s = sIter.next()
            s.progress += dt * 2.4f
            if (s.progress >= 1f) sIter.remove()
        }
    }

    private fun spawnParticle(
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        life: Float,
        radius: Float,
        color: Color
    ) {
        if (particles.size > 110) particles.removeAt(0)
        particles.add(Particle(x, y, vx, vy, life, life, radius, color))
    }

    private fun spawnBurst(x: Float, y: Float, count: Int, color: Color) {
        repeat(count) {
            val angle = Random.nextFloat() * 2f * PI.toFloat()
            val speed = 60f + Random.nextFloat() * 190f
            spawnParticle(
                x = x,
                y = y,
                vx = cos(angle) * speed,
                vy = sin(angle) * speed,
                life = 0.25f + Random.nextFloat() * 0.3f,
                radius = 2.5f + Random.nextFloat() * 2.8f,
                color = color
            )
        }
    }

    private fun spawnShockwave(x: Float, y: Float, maxRadius: Float, color: Color) {
        shockwaves.add(Shockwave(x, y, 0f, maxRadius, color))
    }

    fun calculateStars(): Int {
        val timeBonus = when {
            elapsedMs <= level.goldParMs -> 3
            elapsedMs <= level.silverParMs -> 2
            else -> 1
        }
        // Zero deaths + all orbs can upgrade a Silver run to Gold!
        val perfectBonus = if (deaths == 0 && collectedOrbIds.size == level.orbs.size && timeBonus == 2) 1 else 0
        return (timeBonus + perfectBonus).coerceIn(1, 3)
    }

    private fun buildSnapshot(): GameSnapshot = GameSnapshot(
        level = level,
        phase = phase,
        ballX = ballX,
        ballY = ballY,
        ballZ = ballZ,
        ballVx = ballVx,
        ballVy = ballVy,
        rollPhaseX = rollPhaseX,
        rollPhaseY = rollPhaseY,
        fallProgress = (fallTimer / FALL_DURATION_SEC).coerceIn(0f, 1f),
        invulnerableSec = invulnerableSec,
        camX = camX,
        camY = camY,
        camZoom = camZoom,
        shakeMagnitude = shakeMagnitude,
        elapsedMs = elapsedMs,
        simTimeSec = simTimeSec,
        deaths = deaths,
        collectedOrbIds = collectedOrbIds.toSet(),
        activatedSwitchIds = activatedSwitchIds.toSet(),
        doorOpenProgress = doorOpenProgress.toMap(),
        activeCheckpointId = activeCheckpointId,
        spawnPos = spawnPos,
        dronePositions = dronePositions.toMap(),
        bolts = bolts.map { it.copy() },
        particles = particles.map { it.copy() },
        shockwaves = shockwaves.map { it.copy() },
        trail = trail.toList(),
        warpPullProgress = warpPullProgress,
        isOffTrack = isOffTrack,
        reentryRamps = resolvedRamps,
        interactivePlants = foliageSim.plants,
        leafDebris = foliageSim.leafDebris
    )
}

fun isLaserActive(laser: LaserGate, simTimeSec: Float): Boolean {
    val cyclePos = ((simTimeSec + laser.phaseOffsetSec) % laser.periodSec + laser.periodSec) % laser.periodSec
    return cyclePos < laser.onDurationSec
}

fun isLaserWarning(laser: LaserGate, simTimeSec: Float): Boolean {
    val cyclePos = ((simTimeSec + laser.phaseOffsetSec) % laser.periodSec + laser.periodSec) % laser.periodSec
    return cyclePos >= laser.periodSec - 0.38f
}

private fun pointToSegmentDist(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
    val dx = x2 - x1
    val dy = y2 - y1
    val lenSq = dx * dx + dy * dy
    if (lenSq < 0.0001f) return hypot(px - x1, py - y1)
    val t = (((px - x1) * dx + (py - y1) * dy) / lenSq).coerceIn(0f, 1f)
    val projX = x1 + t * dx
    val projY = y1 + t * dy
    return hypot(px - projX, py - projY)
}
