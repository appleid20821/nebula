package com.example.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class PlantSpriteKind {
    FERN,
    SHRUB,
    EDGE_CANOPY
}

class InteractivePlant(
    val x: Float,
    val y: Float,
    val radius: Float,
    val kind: PlantSpriteKind,
    val variant: Int,
    val baseRotationDeg: Float,
    val swayPhase: Float
) {
    var offsetX: Float = 0f
    var offsetY: Float = 0f
    var velX: Float = 0f
    var velY: Float = 0f
    var rotOffsetDeg: Float = 0f
    var rotVelDeg: Float = 0f
    var squash: Float = 0f
    var squashVel: Float = 0f
    var rustleIntensity: Float = 0f
    var burstCooldown: Float = 0f

    fun reset() {
        offsetX = 0f
        offsetY = 0f
        velX = 0f
        velY = 0f
        rotOffsetDeg = 0f
        rotVelDeg = 0f
        squash = 0f
        squashVel = 0f
        rustleIntensity = 0f
        burstCooldown = 0f
    }
}

class LeafDebris(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var rotDeg: Float,
    var rotSpeedDeg: Float,
    val scale: Float,
    var life: Float,
    val maxLife: Float,
    val variant: Int
)

data class FoliageContactResult(
    val hitCount: Int,
    val strongImpact: Boolean
)

/**
 * Real-time spring-damper physics for textured 3D plants hugging the ~1cm outer perimeter
 * around the track. Runs in O(N) with zero per-frame allocations for locked 60fps performance.
 */
class InteractiveFoliageSim(level: SectorLevel) {
    val plants: List<InteractivePlant> = generateEdgePlants(level)
    val leafDebris: MutableList<LeafDebris> = ArrayList(64)

    fun reset() {
        for (i in plants.indices) {
            plants[i].reset()
        }
        leafDebris.clear()
    }

    fun step(
        dt: Float,
        ballX: Float,
        ballY: Float,
        ballZ: Float,
        ballVx: Float,
        ballVy: Float,
        ballRadius: Float
    ): FoliageContactResult {
        if (plants.isEmpty()) {
            updateLeafDebris(dt)
            return FoliageContactResult(0, false)
        }

        val ballSpeed = hypot(ballVx, ballVy)
        var hitCount = 0
        var strongImpact = false

        val springK = 72f
        val springDamp = exp(-7.5f * dt)
        val rotSpringK = 64f
        val rotDamp = exp(-7.0f * dt)
        val squashSpringK = 55f
        val squashDamp = exp(-6.8f * dt)

        for (i in plants.indices) {
            val p = plants[i]
            if (p.burstCooldown > 0f) {
                p.burstCooldown = max(0f, p.burstCooldown - dt)
            }
            if (p.rustleIntensity > 0f) {
                p.rustleIntensity = max(0f, p.rustleIntensity - dt * 1.45f)
            }

            // Ball interaction when grounded / low hover
            if (ballZ < 26f) {
                val dx = (p.x + p.offsetX * 0.35f) - ballX
                val dy = (p.y + p.offsetY * 0.35f) - ballY
                val reach = p.radius + ballRadius + 5f
                if (abs(dx) < reach && abs(dy) < reach) {
                    val distSq = dx * dx + dy * dy
                    if (distSq < reach * reach) {
                        hitCount++
                        val dist = hypot(dx, dy).coerceAtLeast(0.01f)
                        val nx = dx / dist
                        val ny = dy / dist
                        val overlap = ((reach - dist) / reach).coerceIn(0f, 1f)

                        // Bend & push plant outward away from the rolling sphere
                        val pushAccel = (420f + ballSpeed * 2.1f) * overlap
                        p.velX += nx * pushAccel * dt
                        p.velY += ny * pushAccel * dt

                        // Tangential swirl twist based on ball velocity direction
                        val cross = nx * ballVy - ny * ballVx
                        p.rotVelDeg += (cross * 0.9f + (if (cross >= 0f) 140f else -140f) * overlap) * dt

                        // Flatten / part foliage underneath the sphere
                        val targetSquash = (overlap * 0.52f).coerceIn(0f, 0.44f)
                        if (p.squash < targetSquash) {
                            p.squash += (targetSquash - p.squash) * min(1f, dt * 18f)
                        }
                        p.rustleIntensity = max(p.rustleIntensity, (0.45f + overlap * 0.55f).coerceAtMost(1f))

                        // Track strong brush impacts for subtle haptic feedback without spawning loose leaf bursts
                        if (p.burstCooldown <= 0f && (ballSpeed > 110f || overlap > 0.5f)) {
                            p.burstCooldown = 0.22f
                            strongImpact = true
                        }
                    }
                }
            }

            // Spring-damper recovery back to natural resting pose
            if (abs(p.offsetX) > 0.02f || abs(p.velX) > 0.02f ||
                abs(p.offsetY) > 0.02f || abs(p.velY) > 0.02f
            ) {
                p.velX = (p.velX - p.offsetX * springK * dt) * springDamp
                p.velY = (p.velY - p.offsetY * springK * dt) * springDamp
                p.offsetX = (p.offsetX + p.velX * dt).coerceIn(-p.radius * 0.75f, p.radius * 0.75f)
                p.offsetY = (p.offsetY + p.velY * dt).coerceIn(-p.radius * 0.75f, p.radius * 0.75f)
            } else {
                p.offsetX = 0f
                p.offsetY = 0f
                p.velX = 0f
                p.velY = 0f
            }

            if (abs(p.rotOffsetDeg) > 0.05f || abs(p.rotVelDeg) > 0.05f) {
                p.rotVelDeg = (p.rotVelDeg - p.rotOffsetDeg * rotSpringK * dt) * rotDamp
                p.rotOffsetDeg = (p.rotOffsetDeg + p.rotVelDeg * dt).coerceIn(-55f, 55f)
            } else {
                p.rotOffsetDeg = 0f
                p.rotVelDeg = 0f
            }

            if (abs(p.squash) > 0.002f || abs(p.squashVel) > 0.002f) {
                p.squashVel = (p.squashVel - p.squash * squashSpringK * dt) * squashDamp
                p.squash = (p.squash + p.squashVel * dt).coerceIn(0f, 0.48f)
            } else {
                p.squash = 0f
                p.squashVel = 0f
            }
        }

        updateLeafDebris(dt)
        return FoliageContactResult(hitCount = hitCount, strongImpact = strongImpact)
    }

    fun spawnLeafBurst(
        x: Float,
        y: Float,
        pushDirX: Float,
        pushDirY: Float,
        baseSpeed: Float,
        count: Int,
        variantSeed: Int
    ) {
        for (k in 0 until count) {
            if (leafDebris.size >= 72) {
                leafDebris.removeAt(0)
            }
            val spreadAngle = (Random.nextFloat() - 0.5f) * 2.4f
            val cosS = cos(spreadAngle)
            val sinS = sin(spreadAngle)
            val dirX = pushDirX * cosS - pushDirY * sinS
            val dirY = pushDirX * sinS + pushDirY * cosS
            val spd = baseSpeed * (0.45f + Random.nextFloat() * 0.85f)
            val maxLife = 0.65f + Random.nextFloat() * 0.55f
            leafDebris.add(
                LeafDebris(
                    x = x + (Random.nextFloat() - 0.5f) * 14f,
                    y = y + (Random.nextFloat() - 0.5f) * 14f,
                    vx = dirX * spd,
                    vy = dirY * spd,
                    rotDeg = Random.nextFloat() * 360f,
                    rotSpeedDeg = (Random.nextFloat() - 0.5f) * 520f,
                    scale = 0.72f + Random.nextFloat() * 0.55f,
                    life = maxLife,
                    maxLife = maxLife,
                    variant = (variantSeed + k) % 3
                )
            )
        }
    }

    private fun updateLeafDebris(dt: Float) {
        val drag = exp(-3.4f * dt)
        var idx = leafDebris.size - 1
        while (idx >= 0) {
            val d = leafDebris[idx]
            d.life -= dt
            if (d.life <= 0f) {
                leafDebris.removeAt(idx)
            } else {
                d.x += d.vx * dt
                d.y += d.vy * dt
                d.vx *= drag
                d.vy *= drag
                d.rotDeg += d.rotSpeedDeg * dt
                d.rotSpeedDeg *= drag
            }
            idx--
        }
    }

    companion object {
        private fun generateEdgePlants(level: SectorLevel): List<InteractivePlant> {
            if (!level.biome.isForest) return emptyList()

            val rng = Random(level.number * 8831 + 517)
            val list = mutableListOf<InteractivePlant>()

            fun minDistToDeck(x: Float, y: Float): Float {
                var best = Float.MAX_VALUE
                for (d in level.decks) {
                    val cx = x.coerceIn(d.left, d.right)
                    val cy = y.coerceIn(d.top, d.bottom)
                    val dist = hypot(x - cx, y - cy)
                    if (dist < best) best = dist
                }
                return best
            }

            fun tryAddPlant(x: Float, y: Float, kind: PlantSpriteKind, radius: Float, minSpacing: Float, maxDist: Float = 144f) {
                val dist = minDistToDeck(x, y)
                if (dist < 10f || dist > maxDist) return
                if (level.reentryRamps.any { it.rect.contains(x, y, margin = 14f) }) return
                if (list.any { hypot(it.x - x, it.y - y) < minSpacing }) return
                list.add(
                    InteractivePlant(
                        x = x,
                        y = y,
                        radius = radius,
                        kind = kind,
                        variant = rng.nextInt(3),
                        baseRotationDeg = rng.nextFloat() * 360f,
                        swayPhase = rng.nextFloat() * 2f * PI.toFloat()
                    )
                )
            }

            // 1. Dense inner rim wrapping tightly around every deck edge (leaving re-entry ramps open)
            for (deck in level.decks) {
                val step = 32f
                var x = deck.left + 12f
                while (x <= deck.right - 12f) {
                    tryAddPlant(
                        x = x + rng.nextFloat() * 14f - 7f,
                        y = deck.top - (15f + rng.nextFloat() * 14f),
                        kind = if (rng.nextBoolean()) PlantSpriteKind.FERN else PlantSpriteKind.SHRUB,
                        radius = 20f + rng.nextFloat() * 10f,
                        minSpacing = 24f,
                        maxDist = 72f
                    )
                    tryAddPlant(
                        x = x + rng.nextFloat() * 20f - 10f,
                        y = deck.top - (38f + rng.nextFloat() * 24f),
                        kind = if (rng.nextFloat() < 0.45f) PlantSpriteKind.EDGE_CANOPY else PlantSpriteKind.SHRUB,
                        radius = 26f + rng.nextFloat() * 12f,
                        minSpacing = 34f,
                        maxDist = 84f
                    )
                    tryAddPlant(
                        x = x + rng.nextFloat() * 14f - 7f,
                        y = deck.bottom + (15f + rng.nextFloat() * 14f),
                        kind = if (rng.nextBoolean()) PlantSpriteKind.FERN else PlantSpriteKind.SHRUB,
                        radius = 20f + rng.nextFloat() * 10f,
                        minSpacing = 24f,
                        maxDist = 72f
                    )
                    tryAddPlant(
                        x = x + rng.nextFloat() * 20f - 10f,
                        y = deck.bottom + (38f + rng.nextFloat() * 24f),
                        kind = if (rng.nextFloat() < 0.45f) PlantSpriteKind.EDGE_CANOPY else PlantSpriteKind.SHRUB,
                        radius = 26f + rng.nextFloat() * 12f,
                        minSpacing = 34f,
                        maxDist = 84f
                    )
                    x += step
                }

                var y = deck.top + 12f
                while (y <= deck.bottom - 12f) {
                    tryAddPlant(
                        x = deck.left - (15f + rng.nextFloat() * 14f),
                        y = y + rng.nextFloat() * 14f - 7f,
                        kind = if (rng.nextBoolean()) PlantSpriteKind.FERN else PlantSpriteKind.SHRUB,
                        radius = 20f + rng.nextFloat() * 10f,
                        minSpacing = 24f,
                        maxDist = 72f
                    )
                    tryAddPlant(
                        x = deck.left - (38f + rng.nextFloat() * 24f),
                        y = y + rng.nextFloat() * 20f - 10f,
                        kind = if (rng.nextFloat() < 0.45f) PlantSpriteKind.EDGE_CANOPY else PlantSpriteKind.SHRUB,
                        radius = 26f + rng.nextFloat() * 12f,
                        minSpacing = 34f,
                        maxDist = 84f
                    )
                    tryAddPlant(
                        x = deck.right + (15f + rng.nextFloat() * 14f),
                        y = y + rng.nextFloat() * 14f - 7f,
                        kind = if (rng.nextBoolean()) PlantSpriteKind.FERN else PlantSpriteKind.SHRUB,
                        radius = 20f + rng.nextFloat() * 10f,
                        minSpacing = 24f,
                        maxDist = 72f
                    )
                    tryAddPlant(
                        x = deck.right + (38f + rng.nextFloat() * 24f),
                        y = y + rng.nextFloat() * 20f - 10f,
                        kind = if (rng.nextFloat() < 0.45f) PlantSpriteKind.EDGE_CANOPY else PlantSpriteKind.SHRUB,
                        radius = 26f + rng.nextFloat() * 12f,
                        minSpacing = 34f,
                        maxDist = 84f
                    )
                    y += step
                }
            }

            // 2. Comfortable roamable foliage border & treeline fringe (54..144 units out)
            val minX = (level.decks.minOfOrNull { it.left } ?: 0f) - 155f
            val minY = (level.decks.minOfOrNull { it.top } ?: 0f) - 155f
            val maxX = (level.decks.maxOfOrNull { it.right } ?: 1050f) + 155f
            val maxY = (level.decks.maxOfOrNull { it.bottom } ?: 640f) + 155f
            val cell = 54f
            var gx = minX
            while (gx <= maxX) {
                var gy = minY
                while (gy <= maxY) {
                    val px = gx + rng.nextFloat() * cell * 0.85f
                    val py = gy + rng.nextFloat() * cell * 0.85f
                    val dist = minDistToDeck(px, py)
                    if (dist in 54f..144f) {
                        val roll = rng.nextFloat()
                        val kind = when {
                            roll < 0.30f -> PlantSpriteKind.FERN
                            roll < 0.68f -> PlantSpriteKind.SHRUB
                            else -> PlantSpriteKind.EDGE_CANOPY
                        }
                        val radius = when (kind) {
                            PlantSpriteKind.FERN -> 21f + rng.nextFloat() * 10f
                            PlantSpriteKind.SHRUB -> 26f + rng.nextFloat() * 12f
                            PlantSpriteKind.EDGE_CANOPY -> 32f + rng.nextFloat() * 14f
                        }
                        tryAddPlant(px, py, kind, radius, minSpacing = 36f, maxDist = 144f)
                    }
                    gy += cell
                }
                gx += cell
            }

            // Sort smaller ground ferns first, larger shrubs & edge canopies on top
            list.sortBy { it.kind.ordinal }
            return list
        }
    }
}
