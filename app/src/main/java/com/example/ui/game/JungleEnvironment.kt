package com.example.ui.game

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.game.DeckRect
import com.example.game.InteractivePlant
import com.example.game.LeafDebris
import com.example.game.PlantSpriteKind
import com.example.game.SectorBiome
import com.example.game.SectorLevel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

data class JungleSpriteBank(
    val fernSprites: List<ImageBitmap>,
    val shrubLowerSprites: List<ImageBitmap>,
    val shrubMidSprites: List<ImageBitmap>,
    val shrubTopSprites: List<ImageBitmap>,
    val trunkSprites: List<ImageBitmap>,
    val canopyLayer1Sprites: List<ImageBitmap>,
    val canopyLayer2Sprites: List<ImageBitmap>,
    val canopyLayer3Sprites: List<ImageBitmap>,
    val canopyLayer4Sprites: List<ImageBitmap>,
    val leafSprites: List<ImageBitmap>
)

data class JungleTree(
    val x: Float,
    val y: Float,
    val radius: Float,
    val height: Float,
    val baseRotationRad: Float,
    val leafCount: Int,
    val hueVariant: Int,
    val hasBlossoms: Boolean,
    val swaySpeed: Float,
    val swayPhase: Float,
    val isOverhangingGiant: Boolean
)

data class JungleFernCluster(
    val x: Float,
    val y: Float,
    val radius: Float,
    val frondCount: Int,
    val rotationRad: Float,
    val brightVariant: Boolean
)

data class MossyPier(
    val x: Float,
    val y: Float,
    val dirX: Float,
    val dirY: Float,
    val length: Float
)

data class JungleVineEdge(
    val x: Float,
    val y: Float,
    val angleRad: Float,
    val length: Float,
    val leafPairs: Int
)

data class JungleSceneProps(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
    val groundTrees: List<JungleTree>,
    val giantCanopyTrees: List<JungleTree>,
    val allTreesSortedByY: List<JungleTree>,
    val ferns: List<JungleFernCluster>,
    val piers: List<MossyPier>,
    val vines: List<JungleVineEdge>
)

// Deep lush rainforest & sunlit 3D leaf palette
private val JungleDeepShadow = Color(0xFF04140B)
private val JungleTrunkDark = Color(0xFF2E1E12)
private val JungleTrunkMoss = Color(0xFF3E5E2A)

private val LeafTier1Dark = Color(0xFF0A2D18)
private val LeafTier1Light = Color(0xFF154F2B)

private val LeafTier2Dark = Color(0xFF134B26)
private val LeafTier2Light = Color(0xFF28823E)

private val LeafTier3Dark = Color(0xFF227535)
private val LeafTier3Light = Color(0xFF56C44D)

private val LeafApexLight = Color(0xFF9AF06C)
private val LeafApexDark = Color(0xFF3FA343)

// Secondary tropical jade-teal leaf variation for natural biodiversity
private val JadeTier1Dark = Color(0xFF082E22)
private val JadeTier1Light = Color(0xFF12543E)
private val JadeTier2Dark = Color(0xFF11523A)
private val JadeTier2Light = Color(0xFF238A5E)
private val JadeTier3Dark = Color(0xFF1E7A50)
private val JadeTier3Light = Color(0xFF4FD17B)

// Warm olive-gold sunlit variation
private val SunTier2Dark = Color(0xFF275C22)
private val SunTier2Light = Color(0xFF4B9432)
private val SunTier3Dark = Color(0xFF488F2A)
private val SunTier3Light = Color(0xFF8CD948)

private val LeafVeinHighlight = Color(0xFFC8FF99)
private val FernBright = Color(0xFF49B848)
private val FernDark = Color(0xFF195729)
private val MossGlow = Color(0xFF3E8C38)
private val PierTimber = Color(0xFF5C4430)
private val PierTimberDark = Color(0xFF2E2015)

fun generateJungleProps(level: SectorLevel): JungleSceneProps {
    val rng = Random(level.number * 4219 + 1337)
    val minX = (level.decks.minOfOrNull { it.left } ?: 0f) - 520f
    val minY = (level.decks.minOfOrNull { it.top } ?: 0f) - 520f
    val maxX = (level.decks.maxOfOrNull { it.right } ?: 1050f) + 520f
    val maxY = (level.decks.maxOfOrNull { it.bottom } ?: 640f) + 520f

    fun isClearOfDecks(x: Float, y: Float, clearance: Float): Boolean =
        level.decks.none { it.contains(x, y, margin = clearance) }

    fun isClearOfRamps(x: Float, y: Float, clearance: Float): Boolean =
        level.reentryRamps.none { it.rect.contains(x, y, margin = clearance) }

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

    // 1. Heavy timber-steel support piers & mossy vines anchoring bridges to the forest floor
    val piers = mutableListOf<MossyPier>()
    val vines = mutableListOf<JungleVineEdge>()
    for (deck in level.decks) {
        val step = 84f
        var x = deck.left + 40f
        while (x <= deck.right - 40f) {
            if (isClearOfDecks(x, deck.top - 18f, 6f) && isClearOfRamps(x, deck.top - 18f, 10f)) {
                piers.add(MossyPier(x, deck.top, 0f, -1f, 22f))
                if (rng.nextFloat() < 0.7f) {
                    vines.add(JungleVineEdge(x + rng.nextFloat() * 34f - 17f, deck.top + 3f, -PI.toFloat() / 2f + rng.nextFloat() * 0.6f - 0.3f, 24f + rng.nextFloat() * 20f, 4))
                }
            }
            if (isClearOfDecks(x, deck.bottom + 18f, 6f) && isClearOfRamps(x, deck.bottom + 18f, 10f)) {
                piers.add(MossyPier(x, deck.bottom, 0f, 1f, 24f))
                if (rng.nextFloat() < 0.7f) {
                    vines.add(JungleVineEdge(x + rng.nextFloat() * 34f - 17f, deck.bottom - 3f, PI.toFloat() / 2f + rng.nextFloat() * 0.6f - 0.3f, 24f + rng.nextFloat() * 20f, 4))
                }
            }
            x += step
        }
        var y = deck.top + 40f
        while (y <= deck.bottom - 40f) {
            if (isClearOfDecks(deck.left - 18f, y, 6f) && isClearOfRamps(deck.left - 18f, y, 10f)) {
                piers.add(MossyPier(deck.left, y, -1f, 0f, 22f))
                if (rng.nextFloat() < 0.65f) {
                    vines.add(JungleVineEdge(deck.left + 3f, y, PI.toFloat() + rng.nextFloat() * 0.6f - 0.3f, 24f + rng.nextFloat() * 18f, 4))
                }
            }
            if (isClearOfDecks(deck.right + 18f, y, 6f) && isClearOfRamps(deck.right + 18f, y, 10f)) {
                piers.add(MossyPier(deck.right, y, 1f, 0f, 24f))
                if (rng.nextFloat() < 0.65f) {
                    vines.add(JungleVineEdge(deck.right - 3f, y, rng.nextFloat() * 0.6f - 0.3f, 24f + rng.nextFloat() * 18f, 4))
                }
            }
            y += step
        }
    }

    // 2. Deep Undergrowth Fern Rosettes framing outside the roamable band
    val ferns = mutableListOf<JungleFernCluster>()
    repeat(110) {
        val x = minX + 80f + rng.nextFloat() * (maxX - minX - 160f)
        val y = minY + 80f + rng.nextFloat() * (maxY - minY - 160f)
        val dist = minDistToDeck(x, y)
        if (dist in 126f..310f && isClearOfRamps(x, y, 12f) && ferns.none { hypot(it.x - x, it.y - y) < 36f }) {
            ferns.add(
                JungleFernCluster(
                    x = x,
                    y = y,
                    radius = 20f + rng.nextFloat() * 22f,
                    frondCount = 7 + rng.nextInt(4),
                    rotationRad = rng.nextFloat() * 2f * PI.toFloat(),
                    brightVariant = rng.nextBoolean()
                )
            )
        }
    }

    // 3. VERY DENSE 3D Deep Forest Canopy Trees forming a crisp natural wall just outside the 118f roam limit
    val groundTrees = mutableListOf<JungleTree>()
    val giantTrees = mutableListOf<JungleTree>()

    val cell = 86f
    var gx = minX
    while (gx <= maxX) {
        var gy = minY
        while (gy <= maxY) {
            val x = gx + rng.nextFloat() * cell * 0.85f
            val y = gy + rng.nextFloat() * cell * 0.85f
            val dist = minDistToDeck(x, y)

            if (dist >= 138f) {
                val isEdgeTree = dist in 138f..200f
                val isGiant = dist in 146f..290f && rng.nextFloat() < 0.25f
                val radius = when {
                    isGiant -> 62f + rng.nextFloat() * 24f
                    isEdgeTree -> 42f + rng.nextFloat() * 18f
                    else -> 48f + rng.nextFloat() * 28f
                }
                val height = when {
                    isGiant -> 56f + rng.nextFloat() * 24f
                    isEdgeTree -> 34f + rng.nextFloat() * 14f
                    else -> 40f + rng.nextFloat() * 22f
                }
                val tree = JungleTree(
                    x = x,
                    y = y,
                    radius = radius,
                    height = height,
                    baseRotationRad = rng.nextFloat() * 2f * PI.toFloat(),
                    leafCount = if (isGiant) 13 else 9 + rng.nextInt(4),
                    hueVariant = rng.nextInt(3),
                    hasBlossoms = rng.nextFloat() < 0.14f,
                    swaySpeed = 1.1f + rng.nextFloat() * 0.8f,
                    swayPhase = rng.nextFloat() * 2f * PI.toFloat(),
                    isOverhangingGiant = isGiant
                )
                if (isGiant) {
                    giantTrees.add(tree)
                } else {
                    groundTrees.add(tree)
                }
            }
            gy += cell
        }
        gx += cell
    }

    groundTrees.sortBy { it.y }
    giantTrees.sortBy { it.y }
    val allTreesSortedByY = (groundTrees + giantTrees).sortedBy { it.y }

    return JungleSceneProps(
        minX = minX,
        minY = minY,
        maxX = maxX,
        maxY = maxY,
        groundTrees = groundTrees,
        giantCanopyTrees = giantTrees,
        allTreesSortedByY = allTreesSortedByY,
        ferns = ferns,
        piers = piers,
        vines = vines
    )
}

fun createJungleStaticCache(
    jungleBitmap: ImageBitmap?,
    props: JungleSceneProps,
    decks: List<DeckRect>,
    biome: SectorBiome = SectorBiome.FOREST_SPRING
): ImageBitmap? {
    try {
        val cacheSize = 2048
        val bmp = ImageBitmap(cacheSize, cacheSize)
        val canvas = androidx.compose.ui.graphics.Canvas(bmp)
        val worldW = (props.maxX - props.minX).coerceAtLeast(100f)
        val worldH = (props.maxY - props.minY).coerceAtLeast(100f)

        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
            density = androidx.compose.ui.unit.Density(1f),
            layoutDirection = androidx.compose.ui.unit.LayoutDirection.Ltr,
            canvas = canvas,
            size = Size(cacheSize.toFloat(), cacheSize.toFloat())
        ) {
            withTransform({
                scale(cacheSize / worldW, cacheSize / worldH, pivot = Offset.Zero)
                translate(-props.minX, -props.minY)
            }) {
                drawJungleStaticBake(jungleBitmap, props, decks, biome)
            }
        }
        return bmp
    } catch (_: Exception) {
        return null
    }
}

private fun DrawScope.drawJungleStaticBake(
    jungleBitmap: ImageBitmap?,
    props: JungleSceneProps,
    decks: List<DeckRect>,
    biome: SectorBiome
) {
    val visLeft = props.minX
    val visTop = props.minY
    val visRight = props.maxX
    val visBottom = props.maxY
    val worldW = (visRight - visLeft).coerceAtLeast(100f)
    val worldH = (visBottom - visTop).coerceAtLeast(100f)
    val rng = Random(biome.ordinal * 8191 + 733)

    val tileSize = 512
    val startTileX = floor(visLeft / tileSize).toInt()
    val endTileX = floor(visRight / tileSize).toInt()
    val startTileY = floor(visTop / tileSize).toInt()
    val endTileY = floor(visBottom / tileSize).toInt()

    val fallbackBg = when (biome) {
        SectorBiome.FOREST_SPRING -> Color(0xFF0E2918)
        SectorBiome.FOREST_AUTUMN -> Color(0xFF2B180D)
        SectorBiome.FOREST_WINTER -> Color(0xFFD5E6F2)
        SectorBiome.FOREST_WILDFIRE -> Color(0xFF1A0D0A)
        SectorBiome.MARS -> Color(0xFF7B3318)
    }

    if (jungleBitmap != null) {
        val baseAlpha = when (biome) {
            SectorBiome.FOREST_WINTER -> 0.24f
            SectorBiome.FOREST_WILDFIRE -> 0.30f
            else -> 1f
        }
        if (baseAlpha < 1f) {
            drawRect(
                color = fallbackBg,
                topLeft = Offset(visLeft, visTop),
                size = Size(worldW, worldH)
            )
        }
        for (tx in startTileX..endTileX) {
            for (ty in startTileY..endTileY) {
                drawImage(
                    image = jungleBitmap,
                    dstOffset = IntOffset(tx * tileSize, ty * tileSize),
                    dstSize = IntSize(tileSize + 1, tileSize + 1),
                    alpha = baseAlpha
                )
            }
        }
    } else {
        drawRect(
            color = fallbackBg,
            topLeft = Offset(visLeft, visTop),
            size = Size(worldW, worldH)
        )
    }

    // Seasonal floor atmosphere tint + baked natural ground details
    when (biome) {
        SectorBiome.FOREST_SPRING -> {
            drawRect(
                color = Color(0xFF072110).copy(alpha = 0.20f),
                topLeft = Offset(visLeft, visTop),
                size = Size(worldW, worldH)
            )
            // Soft sunlit spring meadow moss patches & tiny pastel wildflowers
            repeat(75) {
                val px = visLeft + rng.nextFloat() * worldW
                val py = visTop + rng.nextFloat() * worldH
                val pr = 26f + rng.nextFloat() * 44f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF3E9E46).copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(px, py),
                        radius = pr
                    ),
                    radius = pr,
                    center = Offset(px, py)
                )
            }
            val flowerColors = listOf(Color(0xFFFFB5D0), Color(0xFFFFF5D6), Color(0xFFFFE066), Color(0xFFD8F7FF))
            repeat(220) {
                val fx = visLeft + rng.nextFloat() * worldW
                val fy = visTop + rng.nextFloat() * worldH
                drawCircle(
                    color = flowerColors[it % flowerColors.size].copy(alpha = 0.72f),
                    radius = 1.8f + rng.nextFloat() * 1.6f,
                    center = Offset(fx, fy)
                )
            }
        }
        SectorBiome.FOREST_AUTUMN -> {
            drawRect(
                color = Color(0xFF3A1A09).copy(alpha = 0.56f),
                topLeft = Offset(visLeft, visTop),
                size = Size(worldW, worldH)
            )
            // Rich russet & golden fallen leaf carpet across the autumn forest floor
            repeat(90) {
                val px = visLeft + rng.nextFloat() * worldW
                val py = visTop + rng.nextFloat() * worldH
                val pr = 30f + rng.nextFloat() * 52f
                val patchCol = if (it % 2 == 0) Color(0xFF7D3311) else Color(0xFF9C5418)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(patchCol.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(px, py),
                        radius = pr
                    ),
                    radius = pr,
                    center = Offset(px, py)
                )
            }
            val leafPathCarpet = Path()
            val fallenColors = listOf(
                Color(0xFFD94A1E), Color(0xFFF08A24), Color(0xFFB8291A),
                Color(0xFFE8B42E), Color(0xFF8C3614)
            )
            repeat(520) {
                val lx = visLeft + rng.nextFloat() * worldW
                val ly = visTop + rng.nextFloat() * worldH
                drawNaturalMicroLeaf(
                    path = leafPathCarpet,
                    x = lx,
                    y = ly,
                    angleRad = rng.nextFloat() * 2f * PI.toFloat(),
                    length = 5.5f + rng.nextFloat() * 6f,
                    width = 2.6f + rng.nextFloat() * 2.2f,
                    color = fallenColors[it % fallenColors.size].copy(alpha = 0.78f),
                    curl = (rng.nextFloat() - 0.5f) * 0.4f
                )
            }
        }
        SectorBiome.FOREST_WINTER -> {
            drawRect(
                color = Color(0xFFCDE2F2).copy(alpha = 0.72f),
                topLeft = Offset(visLeft, visTop),
                size = Size(worldW, worldH)
            )
            // Sculpted blue-shadowed snowdrifts & crisp powder-snow mounds
            repeat(110) {
                val px = visLeft + rng.nextFloat() * worldW
                val py = visTop + rng.nextFloat() * worldH
                val pr = 42f + rng.nextFloat() * 78f
                val driftCol = if (it % 3 == 0) Color(0xFF8EB1CC) else Color(0xFFF2F9FF)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(driftCol.copy(alpha = 0.42f), Color.Transparent),
                        center = Offset(px, py),
                        radius = pr
                    ),
                    radius = pr,
                    center = Offset(px, py)
                )
            }
            // Subtle crystalline frost sparkles across snowpack
            repeat(180) {
                val sx = visLeft + rng.nextFloat() * worldW
                val sy = visTop + rng.nextFloat() * worldH
                drawCircle(
                    color = Color.White.copy(alpha = 0.65f),
                    radius = 1.4f + rng.nextFloat() * 1.4f,
                    center = Offset(sx, sy)
                )
            }
        }
        SectorBiome.FOREST_WILDFIRE -> {
            drawRect(
                color = Color(0xFF140907).copy(alpha = 0.76f),
                topLeft = Offset(visLeft, visTop),
                size = Size(worldW, worldH)
            )
            // Scorched volcanic-ash patches & smoldering ember ground beds
            repeat(85) {
                val px = visLeft + rng.nextFloat() * worldW
                val py = visTop + rng.nextFloat() * worldH
                val pr = 34f + rng.nextFloat() * 64f
                val col = if (it % 3 == 0) Color(0xFFFF4D12).copy(alpha = 0.22f) else Color(0xFF2E140D).copy(alpha = 0.36f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(col, Color.Transparent),
                        center = Offset(px, py),
                        radius = pr
                    ),
                    radius = pr,
                    center = Offset(px, py)
                )
            }
            // Glowing molten ember fissures etched into the charred forest floor
            repeat(68) {
                var cx = visLeft + rng.nextFloat() * worldW
                var cy = visTop + rng.nextFloat() * worldH
                var angle = rng.nextFloat() * 2f * PI.toFloat()
                val segs = 3 + rng.nextInt(3)
                for (s in 0 until segs) {
                    val len = 18f + rng.nextFloat() * 24f
                    val nx = cx + cos(angle) * len
                    val ny = cy + sin(angle) * len
                    drawLine(
                        color = Color(0xFFFF3D0A).copy(alpha = 0.34f),
                        start = Offset(cx, cy),
                        end = Offset(nx, ny),
                        strokeWidth = 7f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color(0xFFFFB833).copy(alpha = 0.78f),
                        start = Offset(cx, cy),
                        end = Offset(nx, ny),
                        strokeWidth = 2.0f,
                        cap = StrokeCap.Round
                    )
                    cx = nx
                    cy = ny
                    angle += (rng.nextFloat() - 0.5f) * 1.15f
                }
            }
            // Smoldering glowing coals scattered on ash
            repeat(190) {
                val ex = visLeft + rng.nextFloat() * worldW
                val ey = visTop + rng.nextFloat() * worldH
                drawCircle(
                    color = if (it % 2 == 0) Color(0xFFFF6D1A).copy(alpha = 0.72f) else Color(0xFFFFC947).copy(alpha = 0.65f),
                    radius = 1.6f + rng.nextFloat() * 1.8f,
                    center = Offset(ex, ey)
                )
            }
        }
        SectorBiome.MARS -> Unit
    }

    val shadowTint = when (biome) {
        SectorBiome.FOREST_WINTER -> Color(0xFF3E5E7A)
        SectorBiome.FOREST_WILDFIRE -> Color(0xFF0A0302)
        SectorBiome.FOREST_AUTUMN -> Color(0xFF170A05)
        else -> JungleDeepShadow
    }
    val deckRimColor = when (biome) {
        SectorBiome.FOREST_SPRING -> MossGlow
        SectorBiome.FOREST_AUTUMN -> Color(0xFFD47428)
        SectorBiome.FOREST_WINTER -> Color(0xFFA8D8F8)
        SectorBiome.FOREST_WILDFIRE -> Color(0xFFFF591A)
        SectorBiome.MARS -> Color(0xFF9E4A29)
    }
    val pierDarkColor = when (biome) {
        SectorBiome.FOREST_WINTER -> Color(0xFF283542)
        SectorBiome.FOREST_WILDFIRE -> Color(0xFF170F0D)
        else -> PierTimberDark
    }
    val pierLightColor = when (biome) {
        SectorBiome.FOREST_WINTER -> Color(0xFF6B8094)
        SectorBiome.FOREST_WILDFIRE -> Color(0xFF36241E)
        else -> PierTimber
    }
    val pierCapColor = when (biome) {
        SectorBiome.FOREST_SPRING -> JungleTrunkMoss
        SectorBiome.FOREST_AUTUMN -> Color(0xFFB8541A)
        SectorBiome.FOREST_WINTER -> Color(0xFFEAF6FF)
        SectorBiome.FOREST_WILDFIRE -> Color(0xFFFF5E1A)
        SectorBiome.MARS -> Color(0xFF9E4A29)
    }

    for (deck in decks) {
        val left = deck.left
        val top = deck.top
        val w = deck.right - deck.left
        val h = deck.bottom - deck.top

        drawRoundRect(
            color = shadowTint.copy(alpha = if (biome == SectorBiome.FOREST_WINTER) 0.45f else 0.65f),
            topLeft = Offset(left - 10f, top - 8f),
            size = Size(w + 26f, h + 26f),
            cornerRadius = CornerRadius(18f, 18f)
        )
        drawRoundRect(
            color = deckRimColor.copy(alpha = if (biome == SectorBiome.FOREST_WILDFIRE) 0.48f else 0.36f),
            topLeft = Offset(left - 6f, top - 6f),
            size = Size(w + 12f, h + 12f),
            cornerRadius = CornerRadius(14f, 14f),
            style = Stroke(width = 5f)
        )
    }

    for (pier in props.piers) {
        val ex = pier.x + pier.dirX * pier.length
        val ey = pier.y + pier.dirY * pier.length
        drawLine(
            color = shadowTint.copy(alpha = 0.62f),
            start = Offset(pier.x + 6f, pier.y + 8f),
            end = Offset(ex + 8f, ey + 10f),
            strokeWidth = 11f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = pierDarkColor,
            start = Offset(pier.x, pier.y),
            end = Offset(ex, ey),
            strokeWidth = 10f,
            cap = StrokeCap.Butt
        )
        drawLine(
            color = pierLightColor,
            start = Offset(pier.x - 1f, pier.y - 1f),
            end = Offset(ex - 1f, ey - 1f),
            strokeWidth = 5.5f,
            cap = StrokeCap.Butt
        )
        drawCircle(
            color = pierCapColor,
            radius = 5.5f,
            center = Offset(ex, ey)
        )
    }

    val leafPath = Path()
    for (fern in props.ferns) {
        drawFernRosette3D(fern, 0f, leafPath, biome)
    }

    // Bake soft deep ambient shadow pools on the forest floor beneath every 3D stacked tree
    for (tree in props.allTreesSortedByY) {
        val sx = tree.x + tree.height * 0.35f
        val sy = tree.y + tree.height * 0.42f
        val sr = tree.radius * 1.38f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    shadowTint.copy(alpha = if (biome == SectorBiome.FOREST_WINTER) 0.46f else 0.72f),
                    shadowTint.copy(alpha = if (biome == SectorBiome.FOREST_WINTER) 0.18f else 0.28f),
                    Color.Transparent
                ),
                center = Offset(sx, sy),
                radius = sr
            ),
            radius = sr,
            center = Offset(sx, sy)
        )
        if (biome == SectorBiome.FOREST_WILDFIRE) {
            // Subtle warm ground fire-glow pool baked beneath burning tree trunks
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFF4D0F).copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(tree.x, tree.y),
                    radius = tree.radius * 1.15f
                ),
                radius = tree.radius * 1.15f,
                center = Offset(tree.x, tree.y)
            )
        }
    }

    // Bake edge vines into static cache so zero Bezier leaf paths run per-frame
    val (vineStem, vineLit, vineShade) = when (biome) {
        SectorBiome.FOREST_SPRING -> Triple(LeafTier1Dark, LeafTier3Light, LeafTier2Dark)
        SectorBiome.FOREST_AUTUMN -> Triple(Color(0xFF4F220D), Color(0xFFF28B24), Color(0xFF9C3114))
        SectorBiome.FOREST_WINTER -> Triple(Color(0xFF39566B), Color(0xFFE6F4FF), Color(0xFF7CA4BF))
        SectorBiome.FOREST_WILDFIRE -> Triple(Color(0xFF21120E), Color(0xFFFF6D1F), Color(0xFF54150A))
        SectorBiome.MARS -> Triple(LeafTier1Dark, LeafTier3Light, LeafTier2Dark)
    }
    for (vine in props.vines) {
        val endX = vine.x + cos(vine.angleRad) * vine.length
        val endY = vine.y + sin(vine.angleRad) * vine.length
        drawLine(
            color = vineStem,
            start = Offset(vine.x, vine.y),
            end = Offset(endX, endY),
            strokeWidth = 2.4f,
            cap = StrokeCap.Round
        )
        for (k in 1..vine.leafPairs) {
            val t = k.toFloat() / (vine.leafPairs + 0.5f)
            val lx = vine.x + (endX - vine.x) * t
            val ly = vine.y + (endY - vine.y) * t
            drawDetailedLeaf3D(
                path = leafPath,
                baseX = lx,
                baseY = ly,
                angleRad = vine.angleRad + 0.85f,
                length = 11f,
                width = 4.6f,
                litColor = vineLit,
                shadeColor = vineShade,
                drawLateralVeins = false
            )
            drawDetailedLeaf3D(
                path = leafPath,
                baseX = lx,
                baseY = ly,
                angleRad = vine.angleRad - 0.85f,
                length = 11f,
                width = 4.6f,
                litColor = vineLit,
                shadeColor = vineShade,
                drawLateralVeins = false
            )
        }
    }
}

/**
 * Pre-renders ultra-detailed 3D veined botanical plants, shrubs, giant tree canopies,
 * and individual 3D folded leaves into transparent ImageBitmap textures ONCE at sector load.
 * Every interactive plant and swaying canopy then renders as a single GPU drawImage call at 60fps!
 */
fun createJungleSpriteBank(
    biome: SectorBiome = SectorBiome.FOREST_SPRING
): JungleSpriteBank {
    val leafPath = Path()
    val drawScope = androidx.compose.ui.graphics.drawscope.CanvasDrawScope()
    val density = androidx.compose.ui.unit.Density(1f)
    val dir = androidx.compose.ui.unit.LayoutDirection.Ltr

    fun bakeSprite(sizePx: Int, drawBlock: DrawScope.() -> Unit): ImageBitmap {
        val bmp = ImageBitmap(sizePx, sizePx)
        val canvas = androidx.compose.ui.graphics.Canvas(bmp)
        drawScope.draw(
            density = density,
            layoutDirection = dir,
            canvas = canvas,
            size = Size(sizePx.toFloat(), sizePx.toFloat()),
            block = drawBlock
        )
        return bmp
    }

    // 1. 3D Fern Rosette Textures (3 seasonal biodiversity variants, 128x128)
    val fernSprites = List(3) { variant ->
        bakeSprite(128) {
            val fern = JungleFernCluster(
                x = 64f,
                y = 64f,
                radius = 52f,
                frondCount = 9 + (variant % 2),
                rotationRad = variant * 0.42f,
                brightVariant = variant != 1
            )
            drawFernRosette3D(fern, 0f, leafPath, biome)
            drawFernRosette3D(
                fern = JungleFernCluster(
                    x = 62f,
                    y = 62f,
                    radius = 31f,
                    frondCount = 6,
                    rotationRad = variant * 0.42f + 0.35f,
                    brightVariant = true
                ),
                simTimeSec = 0f,
                leafPath = leafPath,
                biome = biome
            )
        }
    }

    // 2. Volumetric 3-Layer Seasonal Shrub Sprites (base, mid, sunlit top — 128x128 each)
    val shrubLowerSprites = List(3) { variant ->
        bakeSprite(128) {
            val pal = paletteForBiome(biome, variant)
            drawVolumetricBoughTier(
                leafPath = leafPath,
                cx = 64f,
                cy = 64f,
                radius = 48f,
                lobeCount = 8,
                seedOffset = variant * 0.7f,
                shadeColor = pal.t1Dark,
                midColor = pal.t1Lit,
                litColor = pal.t2Dark,
                sunRimColor = pal.sunRim,
                shadowColor = pal.shadowTint,
                branchColor = pal.branchTint,
                blossomPrimary = pal.blossomPrimary,
                blossomCore = pal.blossomCore,
                leafScale = 0.92f,
                shadowAlpha = 0.52f,
                hasBlossoms = false,
                isApex = false
            )
        }
    }
    val shrubMidSprites = List(3) { variant ->
        bakeSprite(128) {
            val pal = paletteForBiome(biome, variant)
            drawVolumetricBoughTier(
                leafPath = leafPath,
                cx = 64f,
                cy = 64f,
                radius = 39f,
                lobeCount = 7,
                seedOffset = variant * 0.7f + 0.48f,
                shadeColor = pal.t2Dark,
                midColor = pal.t2Lit,
                litColor = pal.t3Dark,
                sunRimColor = pal.sunRim,
                shadowColor = pal.shadowTint,
                branchColor = pal.branchTint,
                blossomPrimary = pal.blossomPrimary,
                blossomCore = pal.blossomCore,
                leafScale = 0.88f,
                shadowAlpha = 0.44f,
                hasBlossoms = false,
                isApex = false
            )
        }
    }
    val shrubTopSprites = List(3) { variant ->
        bakeSprite(128) {
            val pal = paletteForBiome(biome, variant)
            drawVolumetricBoughTier(
                leafPath = leafPath,
                cx = 64f,
                cy = 64f,
                radius = 28f,
                lobeCount = 6,
                seedOffset = variant * 0.7f + 0.95f,
                shadeColor = pal.t3Dark,
                midColor = pal.t3Lit,
                litColor = pal.apexLight,
                sunRimColor = pal.sunRim,
                shadowColor = pal.shadowTint,
                branchColor = pal.branchTint,
                blossomPrimary = pal.blossomPrimary,
                blossomCore = pal.blossomCore,
                leafScale = 0.85f,
                shadowAlpha = 0.36f,
                hasBlossoms = pal.showBlossoms && variant == 2,
                isApex = true
            )
        }
    }

    // 3. Layer 0 — Seasonal Gnarled Tree Trunk & Buttress Roots (3 variants, 160x160)
    val trunkSprites = List(3) { variant ->
        bakeSprite(160) {
            val pal = paletteForBiome(biome, variant)
            val cx = 80f
            val cy = 80f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(pal.shadowTint.copy(alpha = 0.78f), Color.Transparent),
                    center = Offset(cx + 8f, cy + 10f),
                    radius = 56f
                ),
                radius = 56f,
                center = Offset(cx + 8f, cy + 10f)
            )
            if (biome == SectorBiome.FOREST_WILDFIRE) {
                // Radiant orange fire-ember bed beneath charred trunk
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFF5512).copy(alpha = 0.62f), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = 44f
                    ),
                    radius = 44f,
                    center = Offset(cx, cy)
                )
            }
            val rootCount = 5 + (variant % 2)
            for (r in 0 until rootCount) {
                val a = variant * 0.65f + (r * 2.0 * PI / rootCount).toFloat()
                val len = 34f + ((r * 7) % 3) * 8f
                val ex = cx + cos(a) * len
                val ey = cy + sin(a) * len
                drawLine(
                    color = pal.shadowTint.copy(alpha = 0.62f),
                    start = Offset(cx + 3f, cy + 4f),
                    end = Offset(ex + 3f, ey + 4f),
                    strokeWidth = 11f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = pal.trunkMid,
                    start = Offset(cx, cy),
                    end = Offset(ex, ey),
                    strokeWidth = 8.5f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = pal.trunkLit,
                    start = Offset(cx - 1.5f, cy - 1.5f),
                    end = Offset(cx + cos(a) * (len * 0.65f) - 1.5f, cy + sin(a) * (len * 0.65f) - 1.5f),
                    strokeWidth = 3.5f,
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = pal.trunkAccent.copy(alpha = 0.88f),
                    radius = 4.5f,
                    center = Offset(cx + cos(a) * (len * 0.5f), cy + sin(a) * (len * 0.5f))
                )
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(pal.trunkLit, pal.trunkMid, pal.trunkDark),
                    center = Offset(cx - 5f, cy - 6f),
                    radius = 24f
                ),
                radius = 22f,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = pal.trunkAccent.copy(alpha = if (biome == SectorBiome.FOREST_WILDFIRE) 0.82f else 0.58f),
                radius = if (biome == SectorBiome.FOREST_WILDFIRE) 9.5f else 12f,
                center = Offset(cx - 5f, cy - 5f)
            )
        }
    }

    // 4. Layer 1 — Wide Deep Shaded Lower Bough Skirt (3 variants, 192x192)
    val canopyLayer1Sprites = List(3) { variant ->
        bakeSprite(192) {
            val pal = paletteForBiome(biome, variant)
            drawVolumetricBoughTier(
                leafPath = leafPath,
                cx = 96f,
                cy = 96f,
                radius = 74f,
                lobeCount = 10,
                seedOffset = variant * 0.82f,
                shadeColor = pal.t1Dark,
                midColor = pal.t1Lit,
                litColor = pal.t2Dark,
                sunRimColor = pal.sunRim,
                shadowColor = pal.shadowTint,
                branchColor = pal.branchTint,
                blossomPrimary = pal.blossomPrimary,
                blossomCore = pal.blossomCore,
                leafScale = 1.05f,
                shadowAlpha = 0.62f,
                hasBlossoms = false,
                isApex = false
            )
        }
    }

    // 5. Layer 2 — Lush Volumetric Mid-Lower Canopy Dome (3 variants, 192x192)
    val canopyLayer2Sprites = List(3) { variant ->
        bakeSprite(192) {
            val pal = paletteForBiome(biome, variant)
            drawVolumetricBoughTier(
                leafPath = leafPath,
                cx = 96f,
                cy = 96f,
                radius = 62f,
                lobeCount = 9,
                seedOffset = variant * 0.82f + 0.42f,
                shadeColor = pal.t2Dark,
                midColor = pal.t2Lit,
                litColor = pal.t3Dark,
                sunRimColor = pal.sunRim,
                shadowColor = pal.shadowTint,
                branchColor = pal.branchTint,
                blossomPrimary = pal.blossomPrimary,
                blossomCore = pal.blossomCore,
                leafScale = 0.96f,
                shadowAlpha = 0.54f,
                hasBlossoms = false,
                isApex = false
            )
        }
    }

    // 6. Layer 3 — Bright Sunlit Mid-Upper Bough Clusters (3 variants, 176x176)
    val canopyLayer3Sprites = List(3) { variant ->
        bakeSprite(176) {
            val pal = paletteForBiome(biome, variant)
            drawVolumetricBoughTier(
                leafPath = leafPath,
                cx = 88f,
                cy = 88f,
                radius = 49f,
                lobeCount = 8,
                seedOffset = variant * 0.82f + 0.88f,
                shadeColor = pal.t3Dark,
                midColor = pal.t3Lit,
                litColor = pal.apexLight,
                sunRimColor = pal.sunRim,
                shadowColor = pal.shadowTint,
                branchColor = pal.branchTint,
                blossomPrimary = pal.blossomPrimary,
                blossomCore = pal.blossomCore,
                leafScale = 0.88f,
                shadowAlpha = 0.46f,
                hasBlossoms = false,
                isApex = false
            )
        }
    }

    // 7. Layer 4 — Radiant Crown Peak (Spring Blossoms / Autumn Gold / Winter Snow Cap / Wildfire Flame Crest)
    val canopyLayer4Sprites = List(3) { variant ->
        bakeSprite(144) {
            val pal = paletteForBiome(biome, variant)
            drawVolumetricBoughTier(
                leafPath = leafPath,
                cx = 72f,
                cy = 72f,
                radius = 34f,
                lobeCount = 6,
                seedOffset = variant * 0.82f + 1.35f,
                shadeColor = pal.t3Dark,
                midColor = pal.apexDark,
                litColor = pal.apexLight,
                sunRimColor = pal.sunRim,
                shadowColor = pal.shadowTint,
                branchColor = pal.branchTint,
                blossomPrimary = pal.blossomPrimary,
                blossomCore = pal.blossomCore,
                leafScale = 0.82f,
                shadowAlpha = 0.38f,
                hasBlossoms = pal.showBlossoms && (variant != 1),
                isApex = true
            )
        }
    }

    // 8. Individual 3D Folded Botanical Leaf Shard Textures (3 seasonal variants, 56x56)
    val leafSprites = List(3) { variant ->
        bakeSprite(56) {
            val pal = paletteForBiome(biome, variant)
            drawDetailedLeaf3D(
                path = leafPath,
                baseX = 6f,
                baseY = 28f,
                angleRad = 0f,
                length = 44f,
                width = 16f,
                litColor = pal.t3Lit,
                shadeColor = pal.t2Dark,
                drawLateralVeins = true
            )
        }
    }

    return JungleSpriteBank(
        fernSprites = fernSprites,
        shrubLowerSprites = shrubLowerSprites,
        shrubMidSprites = shrubMidSprites,
        shrubTopSprites = shrubTopSprites,
        trunkSprites = trunkSprites,
        canopyLayer1Sprites = canopyLayer1Sprites,
        canopyLayer2Sprites = canopyLayer2Sprites,
        canopyLayer3Sprites = canopyLayer3Sprites,
        canopyLayer4Sprites = canopyLayer4Sprites,
        leafSprites = leafSprites
    )
}

private fun paletteForBiome(biome: SectorBiome, variant: Int): SeasonalLeafPalette = when (biome) {
    SectorBiome.FOREST_SPRING -> when (variant % 3) {
        1 -> SeasonalLeafPalette(
            t1Dark = JadeTier1Dark, t1Lit = JadeTier1Light,
            t2Dark = JadeTier2Dark, t2Lit = JadeTier2Light,
            t3Dark = JadeTier3Dark, t3Lit = JadeTier3Light,
            apexDark = Color(0xFF47BD6D), apexLight = Color(0xFFA8F79B),
            sunRim = Color(0xFFDCFFB5),
            shadowTint = JungleDeepShadow, branchTint = Color(0xFF2B1C10),
            trunkLit = Color(0xFF704E32), trunkMid = Color(0xFF3E2818), trunkDark = Color(0xFF1D1109),
            trunkAccent = JungleTrunkMoss,
            blossomPrimary = Color(0xFFFFA8CC), blossomCore = Color(0xFFFFF2A6),
            showBlossoms = true
        )
        2 -> SeasonalLeafPalette(
            t1Dark = LeafTier1Dark, t1Lit = LeafTier1Light,
            t2Dark = SunTier2Dark, t2Lit = SunTier2Light,
            t3Dark = SunTier3Dark, t3Lit = SunTier3Light,
            apexDark = Color(0xFF62BF3B), apexLight = Color(0xFFC0F774),
            sunRim = Color(0xFFE7FF9E),
            shadowTint = JungleDeepShadow, branchTint = Color(0xFF2B1C10),
            trunkLit = Color(0xFF785437), trunkMid = Color(0xFF422C1A), trunkDark = Color(0xFF1F120A),
            trunkAccent = Color(0xFF4E8A32),
            blossomPrimary = Color(0xFFFFF4F8), blossomCore = Color(0xFFFFD84D),
            showBlossoms = true
        )
        else -> SeasonalLeafPalette(
            t1Dark = LeafTier1Dark, t1Lit = LeafTier1Light,
            t2Dark = LeafTier2Dark, t2Lit = LeafTier2Light,
            t3Dark = LeafTier3Dark, t3Lit = LeafTier3Light,
            apexDark = LeafApexDark, apexLight = LeafApexLight,
            sunRim = Color(0xFFD6FF99),
            shadowTint = JungleDeepShadow, branchTint = Color(0xFF2B1C10),
            trunkLit = Color(0xFF704E32), trunkMid = Color(0xFF3E2818), trunkDark = Color(0xFF1D1109),
            trunkAccent = JungleTrunkMoss,
            blossomPrimary = Color(0xFFFF96BC), blossomCore = Color(0xFFFFED8A),
            showBlossoms = true
        )
    }
    SectorBiome.FOREST_AUTUMN -> when (variant % 3) {
        // Golden Aspen / Ochre Amber
        1 -> SeasonalLeafPalette(
            t1Dark = Color(0xFF3B1E0B), t1Lit = Color(0xFF693511),
            t2Dark = Color(0xFF8C4814), t2Lit = Color(0xFFC9781A),
            t3Dark = Color(0xFFD9901E), t3Lit = Color(0xFFF5BE2E),
            apexDark = Color(0xFFEDB024), apexLight = Color(0xFFFFDF5C),
            sunRim = Color(0xFFFFF09C),
            shadowTint = Color(0xFF1A0904), branchTint = Color(0xFF2E170B),
            trunkLit = Color(0xFF7A4E2F), trunkMid = Color(0xFF452815), trunkDark = Color(0xFF211108),
            trunkAccent = Color(0xFFB3681E),
            blossomPrimary = Color(0xFFFFB53D), blossomCore = Color(0xFFFFEB8F),
            showBlossoms = false
        )
        // Crimson Red Maple
        2 -> SeasonalLeafPalette(
            t1Dark = Color(0xFF330C0A), t1Lit = Color(0xFF631712),
            t2Dark = Color(0xFF8C1E14), t2Lit = Color(0xFFC7321A),
            t3Dark = Color(0xFFD9441E), t3Lit = Color(0xFFF5692C),
            apexDark = Color(0xFFE85622), apexLight = Color(0xFFFF9A47),
            sunRim = Color(0xFFFFC77A),
            shadowTint = Color(0xFF1A0705), branchTint = Color(0xFF2B130B),
            trunkLit = Color(0xFF6E432B), trunkMid = Color(0xFF3D2114), trunkDark = Color(0xFF1C0E08),
            trunkAccent = Color(0xFF9C3418),
            blossomPrimary = Color(0xFFFF7A3B), blossomCore = Color(0xFFFFC866),
            showBlossoms = false
        )
        // Burnt Tangerine & Russet Oak
        else -> SeasonalLeafPalette(
            t1Dark = Color(0xFF38160A), t1Lit = Color(0xFF6B2B10),
            t2Dark = Color(0xFF993D14), t2Lit = Color(0xFFD65E18),
            t3Dark = Color(0xFFE6761E), t3Lit = Color(0xFFFFA333),
            apexDark = Color(0xFFEB8723), apexLight = Color(0xFFFFC95C),
            sunRim = Color(0xFFFFE594),
            shadowTint = Color(0xFF1A0904), branchTint = Color(0xFF2D160C),
            trunkLit = Color(0xFF73482C), trunkMid = Color(0xFF422414), trunkDark = Color(0xFF1F0F08),
            trunkAccent = Color(0xFFA64C1A),
            blossomPrimary = Color(0xFFFF9B3B), blossomCore = Color(0xFFFFE082),
            showBlossoms = false
        )
    }
    SectorBiome.FOREST_WINTER -> when (variant % 3) {
        // Frosted Blue Spruce with Heavy Snow Cap
        1 -> SeasonalLeafPalette(
            t1Dark = Color(0xFF0E232E), t1Lit = Color(0xFF1C3F52),
            t2Dark = Color(0xFF2A586E), t2Lit = Color(0xFF568CA6),
            t3Dark = Color(0xFF7AAEC7), t3Lit = Color(0xFFC4E3F5),
            apexDark = Color(0xFFB5D8ED), apexLight = Color(0xFFF2FAFF),
            sunRim = Color(0xFFFFFFFF),
            shadowTint = Color(0xFF223C52), branchTint = Color(0xFF243340),
            trunkLit = Color(0xFF6B7E8F), trunkMid = Color(0xFF394854), trunkDark = Color(0xFF1C262E),
            trunkAccent = Color(0xFFE6F5FF),
            blossomPrimary = Color(0xFFFFFFFF), blossomCore = Color(0xFFC4ECFF),
            showBlossoms = false
        )
        // Alpine Evergreen Pine dusted in Powder Snow
        2 -> SeasonalLeafPalette(
            t1Dark = Color(0xFF0F2622), t1Lit = Color(0xFF1E4740),
            t2Dark = Color(0xFF2F635B), t2Lit = Color(0xFF649994),
            t3Dark = Color(0xFF8CBAC7), t3Lit = Color(0xFFD2EBF7),
            apexDark = Color(0xFFC2E1F0), apexLight = Color(0xFFF5FCFF),
            sunRim = Color(0xFFFFFFFF),
            shadowTint = Color(0xFF213C4E), branchTint = Color(0xFF25343D),
            trunkLit = Color(0xFF667580), trunkMid = Color(0xFF36424A), trunkDark = Color(0xFF1B2329),
            trunkAccent = Color(0xFFEDF8FF),
            blossomPrimary = Color(0xFFFFFFFF), blossomCore = Color(0xFFD4F2FF),
            showBlossoms = false
        )
        // Crisp Glacial Cedar with Bright Snow Crown
        else -> SeasonalLeafPalette(
            t1Dark = Color(0xFF122433), t1Lit = Color(0xFF234259),
            t2Dark = Color(0xFF3A6582), t2Lit = Color(0xFF76A5C2),
            t3Dark = Color(0xFF9AC5DE), t3Lit = Color(0xFFDAEFFF),
            apexDark = Color(0xFFCBE6F7), apexLight = Color(0xFFF7FCFF),
            sunRim = Color(0xFFFFFFFF),
            shadowTint = Color(0xFF254159), branchTint = Color(0xFF293947),
            trunkLit = Color(0xFF738696), trunkMid = Color(0xFF3F4E5C), trunkDark = Color(0xFF1F2933),
            trunkAccent = Color(0xFFF0F9FF),
            blossomPrimary = Color(0xFFFFFFFF), blossomCore = Color(0xFFCBEFFF),
            showBlossoms = false
        )
    }
    SectorBiome.FOREST_WILDFIRE -> when (variant % 3) {
        // Intense Blazing Crown Fire
        1 -> SeasonalLeafPalette(
            t1Dark = Color(0xFF1A0907), t1Lit = Color(0xFF4A120A),
            t2Dark = Color(0xFF7D1B0B), t2Lit = Color(0xFFD4390E),
            t3Dark = Color(0xFFEB5410), t3Lit = Color(0xFFFF961F),
            apexDark = Color(0xFFFF7A14), apexLight = Color(0xFFFFE566),
            sunRim = Color(0xFFFFF8B8),
            shadowTint = Color(0xFF0A0201), branchTint = Color(0xFF140B09),
            trunkLit = Color(0xFF47251A), trunkMid = Color(0xFF211310), trunkDark = Color(0xFF0D0706),
            trunkAccent = Color(0xFFFF5E14),
            blossomPrimary = Color(0xFFFFB733), blossomCore = Color(0xFFFFFAE0),
            showBlossoms = true
        )
        // Smoldering Charred Timber & Crimson Ember Canopy
        2 -> SeasonalLeafPalette(
            t1Dark = Color(0xFF140807), t1Lit = Color(0xFF360E09),
            t2Dark = Color(0xFF61160B), t2Lit = Color(0xFFB0270D),
            t3Dark = Color(0xFFD13C0F), t3Lit = Color(0xFFFF771A),
            apexDark = Color(0xFFE65310), apexLight = Color(0xFFFFCC47),
            sunRim = Color(0xFFFFF09E),
            shadowTint = Color(0xFF0A0201), branchTint = Color(0xFF120A08),
            trunkLit = Color(0xFF3D2018), trunkMid = Color(0xFF1C100E), trunkDark = Color(0xFF0A0505),
            trunkAccent = Color(0xFFFF430D),
            blossomPrimary = Color(0xFFFF9924), blossomCore = Color(0xFFFFF2B2),
            showBlossoms = true
        )
        // Classic Scorched Base -> Radiant Wildfire Flame Canopy
        else -> SeasonalLeafPalette(
            t1Dark = Color(0xFF170807), t1Lit = Color(0xFF42100A),
            t2Dark = Color(0xFF70180B), t2Lit = Color(0xFFC4310D),
            t3Dark = Color(0xFFE0490F), t3Lit = Color(0xFFFF881C),
            apexDark = Color(0xFFF56A12), apexLight = Color(0xFFFFDB59),
            sunRim = Color(0xFFFFF4AD),
            shadowTint = Color(0xFF0A0201), branchTint = Color(0xFF140B09),
            trunkLit = Color(0xFF422218), trunkMid = Color(0xFF1F110E), trunkDark = Color(0xFF0B0605),
            trunkAccent = Color(0xFFFF5512),
            blossomPrimary = Color(0xFFFFAA29), blossomCore = Color(0xFFFFF6C7),
            showBlossoms = true
        )
    }
    SectorBiome.MARS -> paletteForBiome(SectorBiome.FOREST_SPRING, variant)
}

/**
 * Paints a lush, photorealistic volumetric canopy tier using organic branching twigs and
 * dense irregular sprays of 150–260 tiny natural broadleaf leaflets — NO round cartoon balls
 * and NO oversized oval blades! Directional top-left sunlight dapples the upper-left faces
 * of each leafy bough cluster for authentic aerial forest canopy depth across all 4 seasons.
 */
private fun DrawScope.drawVolumetricBoughTier(
    leafPath: Path,
    cx: Float,
    cy: Float,
    radius: Float,
    lobeCount: Int,
    seedOffset: Float,
    shadeColor: Color,
    midColor: Color,
    litColor: Color,
    sunRimColor: Color,
    shadowColor: Color,
    branchColor: Color,
    blossomPrimary: Color,
    blossomCore: Color,
    leafScale: Float,
    shadowAlpha: Float,
    hasBlossoms: Boolean,
    isApex: Boolean
) {
    val rng = Random((seedOffset * 10_000f).toInt() * 31 + lobeCount * 97 + radius.toInt() * 13)

    // Pre-generate organic irregular bough cluster centers (asymmetric, natural branching!)
    data class BoughCluster(val x: Float, val y: Float, val r: Float, val angle: Float)
    val clusters = mutableListOf<BoughCluster>()

    for (i in 0 until lobeCount) {
        val baseAngle = seedOffset + (i * 2.0 * PI / lobeCount).toFloat() + (rng.nextFloat() - 0.5f) * 0.38f
        val dist = radius * (0.42f + rng.nextFloat() * 0.28f)
        val bx = cx + cos(baseAngle) * dist
        val by = cy + sin(baseAngle) * dist
        val br = radius * (0.30f + rng.nextFloat() * 0.14f)
        clusters.add(BoughCluster(bx, by, br, baseAngle))
    }
    val innerCount = if (isApex) 3 else 4
    for (i in 0 until innerCount) {
        val a = seedOffset + 0.5f + (i * 2.0 * PI / innerCount).toFloat() + (rng.nextFloat() - 0.5f) * 0.5f
        val d = radius * (0.12f + rng.nextFloat() * 0.16f)
        clusters.add(
            BoughCluster(
                x = cx + cos(a) * d,
                y = cy + sin(a) * d,
                r = radius * (0.28f + rng.nextFloat() * 0.10f),
                angle = a
            )
        )
    }

    // 1. Soft organic cast shadow underneath each bough cluster (separates stacked 3D tiers!)
    for (c in clusters) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(shadowColor.copy(alpha = shadowAlpha), Color.Transparent),
                center = Offset(c.x + radius * 0.12f, c.y + radius * 0.15f),
                radius = c.r * 1.45f
            ),
            radius = c.r * 1.45f,
            center = Offset(c.x + radius * 0.12f, c.y + radius * 0.15f)
        )
    }

    // 2. Subtle dark gnarled interior bough branches peeking naturally between leaf clusters
    if (!isApex) {
        for (i in 0 until lobeCount) {
            val c = clusters[i]
            drawLine(
                color = branchColor.copy(alpha = 0.72f),
                start = Offset(cx, cy),
                end = Offset(c.x, c.y),
                strokeWidth = (radius * 0.065f).coerceIn(2f, 5.5f),
                cap = StrokeCap.Round
            )
            val forkA = c.angle + (if (i % 2 == 0) 0.55f else -0.55f)
            drawLine(
                color = branchColor.copy(alpha = 0.6f),
                start = Offset((cx + c.x) * 0.55f, (cy + c.y) * 0.55f),
                end = Offset(c.x + cos(forkA) * (c.r * 0.55f), c.y + sin(forkA) * (c.r * 0.55f)),
                strokeWidth = (radius * 0.036f).coerceIn(1.3f, 3.2f),
                cap = StrokeCap.Round
            )
        }
    }

    val sunX = -0.707f
    val sunY = -0.707f

    fun blend(a: Color, b: Color, t: Float): Color {
        val k = t.coerceIn(0f, 1f)
        return Color(
            red = a.red + (b.red - a.red) * k,
            green = a.green + (b.green - a.green) * k,
            blue = a.blue + (b.blue - a.blue) * k,
            alpha = a.alpha + (b.alpha - a.alpha) * k
        )
    }

    val deepCrevice = blend(shadeColor, shadowColor, 0.58f)
    val sunRim = if (isApex) sunRimColor else blend(litColor, sunRimColor, 0.28f)

    // 3. PASS A — Deep underside shadow foliage (tiny irregular dark leaflets forming dense mass)
    for (c in clusters) {
        val darkLeafCount = (11 + (c.r * 0.30f).toInt()).coerceIn(10, 20)
        for (k in 0 until darkLeafCount) {
            val a = rng.nextFloat() * 2f * PI.toFloat()
            val d = c.r * kotlin.math.sqrt(rng.nextFloat()) * 1.08f
            val lx = c.x + cos(a) * d + 2f
            val ly = c.y + sin(a) * d + 2.5f
            val leafAngle = a + (rng.nextFloat() - 0.5f) * 1.4f
            val leafLen = (radius * (0.17f + rng.nextFloat() * 0.11f) * leafScale).coerceIn(6.5f, 17f)
            val leafWid = leafLen * (0.34f + rng.nextFloat() * 0.14f)
            drawNaturalMicroLeaf(
                path = leafPath,
                x = lx,
                y = ly,
                angleRad = leafAngle,
                length = leafLen,
                width = leafWid,
                color = if (rng.nextFloat() < 0.45f) deepCrevice else shadeColor,
                curl = (rng.nextFloat() - 0.5f) * 0.35f
            )
        }
    }

    // 4. PASS B — Rich mid-tone foliage sprays (hundreds of crisp overlapping small tree leaves!)
    for (c in clusters) {
        val midLeafCount = (14 + (c.r * 0.36f).toInt()).coerceIn(13, 24)
        for (k in 0 until midLeafCount) {
            val a = rng.nextFloat() * 2f * PI.toFloat()
            val d = c.r * kotlin.math.sqrt(rng.nextFloat()) * 1.06f
            val lx = c.x + cos(a) * d
            val ly = c.y + sin(a) * d
            val localDot = ((lx - c.x) * sunX + (ly - c.y) * sunY) / c.r.coerceAtLeast(1f)
            val globalDot = ((lx - cx) * sunX + (ly - cy) * sunY) / radius.coerceAtLeast(1f)
            val lightFactor = (0.48f + localDot * 0.38f + globalDot * 0.24f).coerceIn(0f, 1f)

            val leafColor = when {
                lightFactor < 0.38f -> blend(shadeColor, midColor, lightFactor / 0.38f)
                else -> blend(midColor, litColor, (lightFactor - 0.38f) / 0.62f * 0.65f)
            }
            val leafAngle = a + (rng.nextFloat() - 0.5f) * 1.55f
            val leafLen = (radius * (0.15f + rng.nextFloat() * 0.11f) * leafScale).coerceIn(6f, 16f)
            val leafWid = leafLen * (0.33f + rng.nextFloat() * 0.15f)
            drawNaturalMicroLeaf(
                path = leafPath,
                x = lx,
                y = ly,
                angleRad = leafAngle,
                length = leafLen,
                width = leafWid,
                color = leafColor,
                curl = (rng.nextFloat() - 0.5f) * 0.4f
            )
        }
    }

    // 5. PASS C — Dappled sunlit upper-left leaf crests (creates authentic sparkling 3D canopy volume!)
    for (c in clusters) {
        val clusterSunBias = ((c.x - cx) * sunX + (c.y - cy) * sunY) / radius.coerceAtLeast(1f)
        if (clusterSunBias < -0.58f && !isApex) continue

        val litCount = ((8 + (c.r * 0.22f).toInt()) * (0.65f + clusterSunBias * 0.45f)).toInt().coerceIn(5, 16)
        for (k in 0 until litCount) {
            val a = rng.nextFloat() * 2f * PI.toFloat()
            val d = c.r * kotlin.math.sqrt(rng.nextFloat()) * 0.88f
            val lx = c.x + cos(a) * d - c.r * 0.24f
            val ly = c.y + sin(a) * d - c.r * 0.24f
            val leafAngle = a + (rng.nextFloat() - 0.5f) * 1.4f
            val leafLen = (radius * (0.12f + rng.nextFloat() * 0.09f) * leafScale).coerceIn(5f, 13.5f)
            val leafWid = leafLen * (0.34f + rng.nextFloat() * 0.14f)
            val col = if (rng.nextFloat() < (if (isApex) 0.52f else 0.28f)) sunRim else litColor
            drawNaturalMicroLeaf(
                path = leafPath,
                x = lx,
                y = ly,
                angleRad = leafAngle,
                length = leafLen,
                width = leafWid,
                color = col,
                curl = (rng.nextFloat() - 0.5f) * 0.35f
            )
        }
    }

    // 6. Delicate clustered spring blossoms or wildfire incandescent spark-crests on apex crowns
    if (hasBlossoms) {
        for (b in 0 until 5) {
            val ba = seedOffset + b * 1.32f + (rng.nextFloat() - 0.5f) * 0.4f
            val bd = radius * (0.24f + rng.nextFloat() * 0.32f)
            val bx = cx + cos(ba) * bd - radius * 0.06f
            val by = cy + sin(ba) * bd - radius * 0.06f
            for (petal in 0 until 4) {
                val pa = ba + petal * 1.57f
                drawCircle(
                    color = blossomPrimary,
                    radius = 2.5f,
                    center = Offset(bx + cos(pa) * 2.2f, by + sin(pa) * 2.2f)
                )
            }
            drawCircle(color = blossomCore, radius = 1.7f, center = Offset(bx, by))
        }
    }
}

/**
 * Draws a single tiny, naturally tapered, slightly curved organic broadleaf tree leaflet
 * (teardrop/lanceolate silhouette with subtle stem base & pointed apex — zero cucumber ovals!).
 */
private fun DrawScope.drawNaturalMicroLeaf(
    path: Path,
    x: Float,
    y: Float,
    angleRad: Float,
    length: Float,
    width: Float,
    color: Color,
    curl: Float
) {
    val cosA = cos(angleRad)
    val sinA = sin(angleRad)
    val perpX = -sinA
    val perpY = cosA

    // Slight organic curve at the tip so leaves feel alive and varied
    val tipX = x + cosA * length + perpX * (length * curl * 0.24f)
    val tipY = y + sinA * length + perpY * (length * curl * 0.24f)

    // Widest slightly closer to the base (0.36) with a sharp tapered natural tip!
    val c1x = x + cosA * (length * 0.34f) + perpX * width
    val c1y = y + sinA * (length * 0.34f) + perpY * width
    val c2x = x + cosA * (length * 0.38f) - perpX * (width * 0.92f)
    val c2y = y + sinA * (length * 0.38f) - perpY * (width * 0.92f)

    path.reset()
    path.moveTo(x, y)
    path.quadraticTo(c1x, c1y, tipX, tipY)
    path.quadraticTo(c2x, c2y, x, y)
    path.close()
    drawPath(path = path, color = color)
}

fun DrawScope.drawJungleFloorAndForest(
    staticCacheBitmap: ImageBitmap?,
    props: JungleSceneProps,
    camX: Float,
    camY: Float,
    halfViewW: Float,
    halfViewH: Float,
    decks: List<DeckRect>,
    simTimeSec: Float
) {
    val worldW = props.maxX - props.minX
    val worldH = props.maxY - props.minY
    if (staticCacheBitmap != null && worldW > 0f && worldH > 0f) {
        drawImage(
            image = staticCacheBitmap,
            dstOffset = IntOffset(props.minX.toInt(), props.minY.toInt()),
            dstSize = IntSize(worldW.toInt(), worldH.toInt())
        )
    }
}

/**
 * Helper drawing a single stacked tier across all visible rainforest trees with real 3D vertical
 * lift, camera perspective parallax, height-scaled wind sway, and subtle ball proximity parting.
 */
private fun DrawScope.drawForestTreeTier(
    trees: List<JungleTree>,
    tierSprites: List<ImageBitmap>,
    tierT: Float,
    diameterScale: Float,
    alpha: Float,
    camX: Float,
    camY: Float,
    halfViewW: Float,
    halfViewH: Float,
    ballX: Float,
    ballY: Float,
    simTimeSec: Float
) {
    val visLeft = camX - halfViewW - 190f
    val visTop = camY - halfViewH - 190f
    val visRight = camX + halfViewW + 190f
    val visBottom = camY + halfViewH + 220f

    for (i in trees.indices) {
        val tree = trees[i]
        if (tree.x + tree.radius * 2.2f < visLeft || tree.x - tree.radius * 2.2f > visRight ||
            tree.y + tree.radius * 2.2f < visTop || tree.y - tree.radius * 2.2f > visBottom
        ) continue

        val sprite = tierSprites[tree.hueVariant % tierSprites.size]
        val elev = tree.height * tierT

        // Real 3D parallax away from camera center + upward vertical elevation for our 22-deg tilted camera!
        val parallaxX = (tree.x - camX) * elev * 0.0044f
        val parallaxY = (tree.y - camY) * elev * 0.0038f - elev * 0.78f

        var swayX = sin(simTimeSec * tree.swaySpeed + tree.swayPhase) * (elev * 0.12f)
        var swayY = cos(simTimeSec * tree.swaySpeed * 0.78f + tree.swayPhase) * (elev * 0.08f)
        var extraRot = 0f

        if (tierT > 0.2f) {
            val dx = tree.x - ballX
            val dy = tree.y - ballY
            val dist = hypot(dx, dy)
            val reactReach = tree.radius + 34f
            if (dist < reactReach && dist > 0.1f) {
                val push = ((reactReach - dist) / reactReach) * 14f * tierT
                swayX += (dx / dist) * push
                swayY += (dy / dist) * push
                extraRot = ((reactReach - dist) / reactReach) * 5.5f * tierT
            }
        }

        val perspectiveGrow = 1f + tierT * 0.14f
        val drawSize = (tree.radius * diameterScale * perspectiveGrow).toInt().coerceAtLeast(24)
        val half = drawSize / 2
        val rotDeg = Math.toDegrees(tree.baseRotationRad.toDouble()).toFloat() +
            tierT * 18f +
            sin(simTimeSec * tree.swaySpeed + tree.swayPhase) * (2.6f * tierT) + extraRot

        withTransform({
            translate(left = tree.x + parallaxX + swayX, top = tree.y + parallaxY + swayY)
            rotate(degrees = rotDeg, pivot = Offset.Zero)
        }) {
            drawImage(
                image = sprite,
                dstOffset = IntOffset(-half, -half),
                dstSize = IntSize(drawSize, drawSize),
                alpha = alpha
            )
        }
    }
}

/**
 * Draws lower volumetric 3D layers of the surrounding rainforest (mossy trunks + wide lower boughs +
 * mid-lower canopy dome) BELOW the raised track deck.
 */
fun DrawScope.drawVolumetricForestLower(
    props: JungleSceneProps,
    sprites: JungleSpriteBank?,
    camX: Float,
    camY: Float,
    halfViewW: Float,
    halfViewH: Float,
    ballX: Float,
    ballY: Float,
    simTimeSec: Float
) {
    if (sprites == null || props.allTreesSortedByY.isEmpty()) return
    // Tier 0: Rooted mossy trunks
    drawForestTreeTier(
        trees = props.allTreesSortedByY,
        tierSprites = sprites.trunkSprites,
        tierT = 0.0f,
        diameterScale = 1.65f,
        alpha = 1.0f,
        camX = camX,
        camY = camY,
        halfViewW = halfViewW,
        halfViewH = halfViewH,
        ballX = ballX,
        ballY = ballY,
        simTimeSec = simTimeSec
    )
    // Tier 1: Wide shaded lower bough skirt
    drawForestTreeTier(
        trees = props.allTreesSortedByY,
        tierSprites = sprites.canopyLayer1Sprites,
        tierT = 0.26f,
        diameterScale = 2.65f,
        alpha = 0.99f,
        camX = camX,
        camY = camY,
        halfViewW = halfViewW,
        halfViewH = halfViewH,
        ballX = ballX,
        ballY = ballY,
        simTimeSec = simTimeSec
    )
    // Tier 2: Lush mid-lower volumetric boughs
    drawForestTreeTier(
        trees = props.allTreesSortedByY,
        tierSprites = sprites.canopyLayer2Sprites,
        tierT = 0.52f,
        diameterScale = 2.40f,
        alpha = 0.98f,
        camX = camX,
        camY = camY,
        halfViewW = halfViewW,
        halfViewH = halfViewH,
        ballX = ballX,
        ballY = ballY,
        simTimeSec = simTimeSec
    )
}

/**
 * Draws tall volumetric upper canopy crowns (sunlit mid-upper boughs + radiant apex crown peaks)
 * ABOVE the track deck so the entire surrounding jungle rises in true 3D height & parallax!
 */
fun DrawScope.drawVolumetricForestUpper(
    props: JungleSceneProps,
    sprites: JungleSpriteBank?,
    biome: SectorBiome,
    camX: Float,
    camY: Float,
    halfViewW: Float,
    halfViewH: Float,
    ballX: Float,
    ballY: Float,
    simTimeSec: Float
) {
    if (sprites == null || props.allTreesSortedByY.isEmpty()) return
    // Tier 3: Sunlit mid-upper volumetric boughs
    drawForestTreeTier(
        trees = props.allTreesSortedByY,
        tierSprites = sprites.canopyLayer3Sprites,
        tierT = 0.78f,
        diameterScale = 2.05f,
        alpha = 0.97f,
        camX = camX,
        camY = camY,
        halfViewW = halfViewW,
        halfViewH = halfViewH,
        ballX = ballX,
        ballY = ballY,
        simTimeSec = simTimeSec
    )
    // Tier 4: Radiant sunlit apex crown peak
    drawForestTreeTier(
        trees = props.allTreesSortedByY,
        tierSprites = sprites.canopyLayer4Sprites,
        tierT = 1.00f,
        diameterScale = 1.56f,
        alpha = 0.96f,
        camX = camX,
        camY = camY,
        halfViewW = halfViewW,
        halfViewH = halfViewH,
        ballX = ballX,
        ballY = ballY,
        simTimeSec = simTimeSec
    )

    // Live flickering wildfire glow halos pulsing above burning trees (GPU circles, locked 60fps!)
    if (biome == SectorBiome.FOREST_WILDFIRE) {
        val visLeft = camX - halfViewW - 160f
        val visTop = camY - halfViewH - 160f
        val visRight = camX + halfViewW + 160f
        val visBottom = camY + halfViewH + 180f
        val trees = props.allTreesSortedByY
        for (i in trees.indices) {
            val tree = trees[i]
            if (tree.x + tree.radius * 2f < visLeft || tree.x - tree.radius * 2f > visRight ||
                tree.y + tree.radius * 2f < visTop || tree.y - tree.radius * 2f > visBottom
            ) continue
            val elev = tree.height * 0.95f
            val px = tree.x + (tree.x - camX) * elev * 0.0044f
            val py = tree.y + (tree.y - camY) * elev * 0.0038f - elev * 0.78f
            val flicker = 0.72f + 0.28f * sin(simTimeSec * (7.5f + (i % 4) * 2.1f) + tree.swayPhase)
            val glowR = tree.radius * (1.28f + 0.14f * flicker)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFCA45).copy(alpha = 0.24f * flicker),
                        Color(0xFFFF4D0D).copy(alpha = 0.16f * flicker),
                        Color.Transparent
                    ),
                    center = Offset(px, py),
                    radius = glowR
                ),
                radius = glowR,
                center = Offset(px, py)
            )
        }
    }
}

/**
 * Draws every interactive track-edge plant as a volumetric 3D multi-layer sprite stack!
 * When the ball impacts a shrub or edge tree, higher layers bend and lean further than the base,
 * creating realistic 3D volumetric swaying and parting at locked 60fps.
 */
fun DrawScope.drawInteractiveJunglePlants(
    plants: List<InteractivePlant>,
    sprites: JungleSpriteBank?,
    camX: Float,
    camY: Float,
    halfViewW: Float,
    halfViewH: Float,
    simTimeSec: Float,
    onlyEdgeCanopies: Boolean
) {
    if (sprites == null || plants.isEmpty()) return
    val visLeft = camX - halfViewW - 120f
    val visTop = camY - halfViewH - 120f
    val visRight = camX + halfViewW + 120f
    val visBottom = camY + halfViewH + 140f

    fun drawStackedLayer(
        p: InteractivePlant,
        sprite: ImageBitmap,
        elevHeight: Float,
        layerT: Float,
        diamMult: Float,
        bendScale: Float,
        rotBiasDeg: Float
    ) {
        val elev = elevHeight * layerT
        val parallaxX = (p.x - camX) * elev * 0.0040f
        val parallaxY = (p.y - camY) * elev * 0.0036f - elev * 0.74f

        val windSwayX = sin(simTimeSec * 1.8f + p.swayPhase) * (1.6f + layerT * 2.8f)
        val windSwayY = cos(simTimeSec * 1.4f + p.swayPhase) * (1.2f + layerT * 2.0f)
        val rustleJitterDeg = if (p.rustleIntensity > 0.02f) {
            sin(simTimeSec * 38f + p.swayPhase + layerT * 1.5f) * p.rustleIntensity * (6.5f + layerT * 6.5f)
        } else 0f

        val drawX = p.x + p.offsetX * bendScale + parallaxX + windSwayX
        val drawY = p.y + p.offsetY * bendScale + parallaxY + windSwayY
        val rotDeg = p.baseRotationDeg + rotBiasDeg + p.rotOffsetDeg * bendScale + rustleJitterDeg +
            sin(simTimeSec * 1.5f + p.swayPhase) * (1.5f + layerT * 2.2f)

        val scaleX = 1f + p.squash * (0.28f + layerT * 0.20f)
        val scaleY = (1f - p.squash * (0.24f + layerT * 0.16f)).coerceAtLeast(0.55f)
        val drawDiam = (p.radius * diamMult * (1f + layerT * 0.10f)).toInt().coerceAtLeast(16)
        val half = drawDiam / 2

        withTransform({
            translate(left = drawX, top = drawY)
            rotate(degrees = rotDeg, pivot = Offset.Zero)
            scale(scaleX = scaleX, scaleY = scaleY, pivot = Offset.Zero)
        }) {
            drawImage(
                image = sprite,
                dstOffset = IntOffset(-half, -half),
                dstSize = IntSize(drawDiam, drawDiam)
            )
        }
    }

    for (i in plants.indices) {
        val p = plants[i]
        if (p.x + p.radius * 2.4f < visLeft || p.x - p.radius * 2.4f > visRight ||
            p.y + p.radius * 2.4f < visTop || p.y - p.radius * 2.4f > visBottom
        ) continue

        val v = p.variant
        if (!onlyEdgeCanopies) {
            // Soft shadow anchor that stays rooted while foliage bends away
            if (p.kind != PlantSpriteKind.FERN || p.squash > 0.04f || hypot(p.offsetX, p.offsetY) > 2f) {
                drawCircle(
                    color = JungleDeepShadow.copy(alpha = 0.36f),
                    radius = p.radius * 0.92f,
                    center = Offset(p.x + 5f, p.y + 6f)
                )
            }
            when (p.kind) {
                PlantSpriteKind.FERN -> {
                    drawStackedLayer(
                        p = p,
                        sprite = sprites.fernSprites[v % sprites.fernSprites.size],
                        elevHeight = 6f,
                        layerT = 0.4f,
                        diamMult = 2.45f,
                        bendScale = 1.0f,
                        rotBiasDeg = 0f
                    )
                }
                PlantSpriteKind.SHRUB -> {
                    // 3-layer volumetric 3D bush leaning smoothly from base to tip!
                    drawStackedLayer(p, sprites.shrubLowerSprites[v % sprites.shrubLowerSprites.size], 18f, 0.15f, 2.55f, 0.48f, 0f)
                    drawStackedLayer(p, sprites.shrubMidSprites[v % sprites.shrubMidSprites.size], 18f, 0.56f, 2.25f, 0.88f, 14f)
                    drawStackedLayer(p, sprites.shrubTopSprites[v % sprites.shrubTopSprites.size], 18f, 1.00f, 1.82f, 1.24f, 28f)
                }
                PlantSpriteKind.EDGE_CANOPY -> {
                    // Trunk + Lower volumetric boughs below track level
                    drawStackedLayer(p, sprites.trunkSprites[v % sprites.trunkSprites.size], 38f, 0.0f, 1.55f, 0.16f, 0f)
                    drawStackedLayer(p, sprites.canopyLayer1Sprites[v % sprites.canopyLayer1Sprites.size], 38f, 0.26f, 2.65f, 0.52f, 0f)
                    drawStackedLayer(p, sprites.canopyLayer2Sprites[v % sprites.canopyLayer2Sprites.size], 38f, 0.52f, 2.38f, 0.85f, 12f)
                }
            }
        } else if (p.kind == PlantSpriteKind.EDGE_CANOPY) {
            // Tall upper sunlit crown tiers above track level bending dynamically in 3D!
            drawStackedLayer(p, sprites.canopyLayer3Sprites[v % sprites.canopyLayer3Sprites.size], 38f, 0.78f, 2.02f, 1.15f, 24f)
            drawStackedLayer(p, sprites.canopyLayer4Sprites[v % sprites.canopyLayer4Sprites.size], 38f, 1.00f, 1.54f, 1.38f, 36f)
        }
    }
}

/**
 * Draws crisp pre-rendered 3D spinning leaves knocked loose when the ball impacts plants!
 */
fun DrawScope.drawJungleLeafDebris(
    debris: List<LeafDebris>,
    sprites: JungleSpriteBank?
) {
    if (sprites == null || debris.isEmpty()) return
    for (i in debris.indices) {
        val d = debris[i]
        val alpha = (d.life / d.maxLife).coerceIn(0f, 1f)
        val sprite = sprites.leafSprites[d.variant % sprites.leafSprites.size]
        val sz = (26f * d.scale).toInt().coerceAtLeast(10)
        val half = sz / 2
        withTransform({
            translate(left = d.x, top = d.y)
            rotate(degrees = d.rotDeg, pivot = Offset.Zero)
        }) {
            drawImage(
                image = sprite,
                dstOffset = IntOffset(-half, -half),
                dstSize = IntSize(sz, sz),
                alpha = alpha
            )
        }
    }
}

/**
 * Screen-space drifting golden sunbeams, forest fireflies, and spiraling 3D textured falling leaves!
 */
fun DrawScope.drawJungleAtmosphereOverlay(
    sprites: JungleSpriteBank?,
    biome: SectorBiome,
    camX: Float,
    camY: Float,
    simTimeSec: Float
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    when (biome) {
        SectorBiome.FOREST_SPRING -> {
            // Diagonal golden spring sunlight shafts piercing through lush canopy
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFFFE99A).copy(alpha = 0.14f),
                        Color.Transparent,
                        Color(0xFFFFE99A).copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(w * 0.85f, h * 0.75f)
                )
            )
            // Drifting golden forest fireflies & spring pollen motes
            for (i in 0 until 20) {
                val px = (((i * 223.7f + simTimeSec * (11f + (i % 4) * 5f) - camX * 0.5f) % w) + w) % w
                val py = (((i * 179.3f + sin(simTimeSec * 1.4f + i) * 28f - camY * 0.5f) % h) + h) % h
                val glow = 0.25f + 0.5f * (0.5f + 0.5f * sin(simTimeSec * 3.2f + i * 1.7f))
                drawCircle(
                    color = Color(0xFFD8FF7A).copy(alpha = glow * 0.45f),
                    radius = 5.5f,
                    center = Offset(px, py)
                )
                drawCircle(
                    color = Color(0xFFF6FFD6).copy(alpha = glow),
                    radius = 2f,
                    center = Offset(px, py)
                )
            }
            // Gently drifting spring leaves & pink cherry petals
            if (sprites != null) {
                for (i in 0 until 10) {
                    val driftX = (((i * 317.1f + simTimeSec * (22f + (i % 3) * 9f) + sin(simTimeSec * 1.8f + i) * 32f - camX * 0.65f) % (w + 60f)) + (w + 60f)) % (w + 60f) - 30f
                    val driftY = (((i * 251.9f + simTimeSec * (18f + (i % 4) * 7f) - camY * 0.65f) % (h + 60f)) + (h + 60f)) % (h + 60f) - 30f
                    val rotDeg = ((simTimeSec * (68f + (i % 3) * 28f) + i * 75f) % 360f)
                    if (i % 3 == 0) {
                        // Delicate pink blossom petal
                        drawCircle(
                            color = Color(0xFFFFB2CF).copy(alpha = 0.85f),
                            radius = 3.8f,
                            center = Offset(driftX, driftY)
                        )
                    } else {
                        val sprite = sprites.leafSprites[i % sprites.leafSprites.size]
                        val sz = 24 + (i % 3) * 5
                        val half = sz / 2
                        withTransform({
                            translate(left = driftX, top = driftY)
                            rotate(degrees = rotDeg, pivot = Offset.Zero)
                        }) {
                            drawImage(
                                image = sprite,
                                dstOffset = IntOffset(-half, -half),
                                dstSize = IntSize(sz, sz),
                                alpha = 0.88f
                            )
                        }
                    }
                }
            }
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color(0xFF03140A).copy(alpha = 0.34f)),
                    center = Offset(w * 0.5f, h * 0.5f),
                    radius = maxOf(w, h) * 0.76f
                )
            )
        }
        SectorBiome.FOREST_AUTUMN -> {
            // Warm golden-amber sunset shafts
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFFFB85C).copy(alpha = 0.16f),
                        Color.Transparent,
                        Color(0xFFFF8A33).copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(w * 0.9f, h * 0.8f)
                )
            )
            // Warm amber drifting motes
            for (i in 0 until 16) {
                val px = (((i * 211.3f + simTimeSec * (16f + (i % 4) * 5f) - camX * 0.45f) % w) + w) % w
                val py = (((i * 163.7f + sin(simTimeSec * 1.5f + i) * 22f + simTimeSec * 9f - camY * 0.45f) % h) + h) % h
                drawCircle(
                    color = Color(0xFFFFCF6E).copy(alpha = 0.42f),
                    radius = 2.6f,
                    center = Offset(px, py)
                )
            }
            // Tumbling autumn red/orange/gold leaves drifting across the breeze
            if (sprites != null) {
                for (i in 0 until 14) {
                    val driftX = (((i * 283.1f + simTimeSec * (32f + (i % 3) * 12f) + sin(simTimeSec * 2.1f + i) * 38f - camX * 0.65f) % (w + 64f)) + (w + 64f)) % (w + 64f) - 32f
                    val driftY = (((i * 229.9f + simTimeSec * (26f + (i % 4) * 9f) - camY * 0.65f) % (h + 64f)) + (h + 64f)) % (h + 64f) - 32f
                    val rotDeg = ((simTimeSec * (88f + (i % 3) * 34f) + i * 65f) % 360f)
                    val sprite = sprites.leafSprites[i % sprites.leafSprites.size]
                    val sz = 25 + (i % 3) * 6
                    val half = sz / 2
                    withTransform({
                        translate(left = driftX, top = driftY)
                        rotate(degrees = rotDeg, pivot = Offset.Zero)
                    }) {
                        drawImage(
                            image = sprite,
                            dstOffset = IntOffset(-half, -half),
                            dstSize = IntSize(sz, sz),
                            alpha = 0.92f
                        )
                    }
                }
            }
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color(0xFF1F0B04).copy(alpha = 0.36f)),
                    center = Offset(w * 0.5f, h * 0.5f),
                    radius = maxOf(w, h) * 0.76f
                )
            )
        }
        SectorBiome.FOREST_WINTER -> {
            // Crisp pale arctic sky light shaft
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFDFF4FF).copy(alpha = 0.16f),
                        Color.Transparent,
                        Color(0xFFBFE6FF).copy(alpha = 0.09f),
                        Color.Transparent
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(w * 0.85f, h * 0.8f)
                )
            )
            // Multi-depth falling snowflakes drifting gracefully in winter wind
            for (i in 0 until 38) {
                val depth = 0.55f + (i % 4) * 0.25f
                val px = (((i * 197.3f + simTimeSec * (24f * depth) + sin(simTimeSec * 1.9f + i * 1.3f) * (22f * depth) - camX * (0.45f * depth)) % (w + 40f)) + (w + 40f)) % (w + 40f) - 20f
                val py = (((i * 151.7f + simTimeSec * (44f * depth) - camY * (0.45f * depth)) % (h + 40f)) + (h + 40f)) % (h + 40f) - 20f
                val r = 1.8f + depth * 2.4f
                drawCircle(
                    color = Color(0xFFD9F3FF).copy(alpha = 0.38f),
                    radius = r * 1.9f,
                    center = Offset(px, py)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.88f),
                    radius = r,
                    center = Offset(px, py)
                )
            }
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color(0xFF0E2438).copy(alpha = 0.28f)),
                    center = Offset(w * 0.5f, h * 0.5f),
                    radius = maxOf(w, h) * 0.78f
                )
            )
        }
        SectorBiome.FOREST_WILDFIRE -> {
            // Smoky fiery crimson-orange heat haze across viewport
            val hazePulse = 0.85f + 0.15f * sin(simTimeSec * 4.2f)
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFFF5A14).copy(alpha = 0.14f * hazePulse),
                        Color.Transparent,
                        Color(0xFFFF3308).copy(alpha = 0.12f * hazePulse),
                        Color(0xFF1A0704).copy(alpha = 0.18f)
                    ),
                    start = Offset(0f, h),
                    end = Offset(w, 0f)
                )
            )
            // Subtle drifting dark wildfire smoke wisps
            for (i in 0 until 7) {
                val sx = (((i * 331.7f + simTimeSec * (26f + (i % 3) * 8f) - camX * 0.35f) % (w + 260f)) + (w + 260f)) % (w + 260f) - 130f
                val sy = (((i * 219.3f - simTimeSec * (18f + (i % 3) * 6f) - camY * 0.35f) % (h + 260f)) + (h + 260f)) % (h + 260f) - 130f
                val sr = 90f + (i % 3) * 35f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF140907).copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(sx, sy),
                        radius = sr
                    ),
                    radius = sr,
                    center = Offset(sx, sy)
                )
            }
            // Rising incandescent wildfire sparks & glowing embers swept upward in thermal drafts!
            for (i in 0 until 36) {
                val speed = 52f + (i % 5) * 18f
                val px = (((i * 193.7f + simTimeSec * (20f + (i % 4) * 9f) + sin(simTimeSec * 3.1f + i) * 28f - camX * 0.55f) % (w + 40f)) + (w + 40f)) % (w + 40f) - 20f
                val py = (((i * 173.1f - simTimeSec * speed - camY * 0.55f) % (h + 40f)) + (h + 40f)) % (h + 40f) - 20f
                val flicker = 0.55f + 0.45f * sin(simTimeSec * 9.5f + i * 2.1f)
                val r = 1.6f + (i % 3) * 1.1f
                drawCircle(
                    color = Color(0xFFFF4D0A).copy(alpha = 0.48f * flicker),
                    radius = r * 2.8f,
                    center = Offset(px, py)
                )
                drawCircle(
                    color = if (i % 2 == 0) Color(0xFFFFE57A).copy(alpha = 0.95f * flicker) else Color(0xFFFF9429).copy(alpha = 0.9f * flicker),
                    radius = r,
                    center = Offset(px, py)
                )
            }
            // Deep scorched crimson-charcoal border vignette
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color(0xFF240602).copy(alpha = 0.46f)),
                    center = Offset(w * 0.5f, h * 0.5f),
                    radius = maxOf(w, h) * 0.74f
                )
            )
        }
        SectorBiome.MARS -> Unit
    }
}

private fun DrawScope.drawFernRosette3D(
    fern: JungleFernCluster,
    simTimeSec: Float,
    leafPath: Path,
    biome: SectorBiome = SectorBiome.FOREST_SPRING
) {
    val sway = sin(simTimeSec * 2.1f + fern.rotationRad) * 0.05f
    val shadowCol = when (biome) {
        SectorBiome.FOREST_WINTER -> Color(0xFF3E5E7A)
        SectorBiome.FOREST_WILDFIRE -> Color(0xFF0A0302)
        else -> JungleDeepShadow
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(shadowCol.copy(alpha = if (biome == SectorBiome.FOREST_WINTER) 0.34f else 0.52f), Color.Transparent),
            center = Offset(fern.x + 4f, fern.y + 5f),
            radius = fern.radius * 1.05f
        ),
        radius = fern.radius * 1.05f,
        center = Offset(fern.x + 4f, fern.y + 5f)
    )
    val (lit, shade, stemColor) = when (biome) {
        SectorBiome.FOREST_SPRING -> Triple(
            if (fern.brightVariant) FernBright else LeafTier3Light,
            if (fern.brightVariant) FernDark else LeafTier1Light,
            LeafTier1Dark
        )
        SectorBiome.FOREST_AUTUMN -> Triple(
            if (fern.brightVariant) Color(0xFFE88A25) else Color(0xFFD14F1B),
            if (fern.brightVariant) Color(0xFF8C3612) else Color(0xFF6B220E),
            Color(0xFF3D1709)
        )
        SectorBiome.FOREST_WINTER -> Triple(
            if (fern.brightVariant) Color(0xFFE8F6FF) else Color(0xFF9AC5DE),
            if (fern.brightVariant) Color(0xFF5D8AA6) else Color(0xFF325970),
            Color(0xFF213C4E)
        )
        SectorBiome.FOREST_WILDFIRE -> Triple(
            if (fern.brightVariant) Color(0xFFFF6E1A) else Color(0xFFB3290E),
            if (fern.brightVariant) Color(0xFF47120A) else Color(0xFF290E0B),
            Color(0xFF140908)
        )
        SectorBiome.MARS -> Triple(FernBright, FernDark, LeafTier1Dark)
    }

    // Authentic pinnate fern fronds (curved central rachis + pairs of tapered side pinnae!)
    for (i in 0 until fern.frondCount) {
        val baseAngle = fern.rotationRad + sway + (i * 2.0 * PI / fern.frondCount).toFloat()
        val frondLen = fern.radius * (0.86f + (i % 2) * 0.16f)
        val bendDir = if (i % 2 == 0) 1f else -1f
        val cosA = cos(baseAngle)
        val sinA = sin(baseAngle)
        val perpX = -sinA
        val perpY = cosA

        val tipX = fern.x + cosA * frondLen + perpX * (frondLen * 0.10f * bendDir)
        val tipY = fern.y + sinA * frondLen + perpY * (frondLen * 0.10f * bendDir)
        drawLine(
            color = stemColor,
            start = Offset(fern.x, fern.y),
            end = Offset(tipX, tipY),
            strokeWidth = (fern.radius * 0.045f).coerceIn(1.1f, 2.4f),
            cap = StrokeCap.Round
        )

        val pairs = 8
        for (p in 1..pairs) {
            val t = p.toFloat() / (pairs + 0.8f)
            val curve = sin(t * PI.toFloat()) * frondLen * 0.055f * bendDir
            val sx = fern.x + cosA * (frondLen * t) + perpX * curve
            val sy = fern.y + sinA * (frondLen * t) + perpY * curve
            val envelope = sin(t * PI.toFloat() * 0.92f).coerceAtLeast(0.22f)
            val pinnaLen = frondLen * 0.28f * envelope
            val pinnaWid = pinnaLen * 0.28f

            drawNaturalMicroLeaf(
                path = leafPath,
                x = sx,
                y = sy,
                angleRad = baseAngle + 0.98f,
                length = pinnaLen,
                width = pinnaWid,
                color = lit,
                curl = -0.15f
            )
            drawNaturalMicroLeaf(
                path = leafPath,
                x = sx,
                y = sy,
                angleRad = baseAngle - 0.98f,
                length = pinnaLen,
                width = pinnaWid,
                color = shade,
                curl = 0.15f
            )
        }
        drawNaturalMicroLeaf(
            path = leafPath,
            x = tipX - cosA * (frondLen * 0.10f),
            y = tipY - sinA * (frondLen * 0.10f),
            angleRad = baseAngle,
            length = frondLen * 0.16f,
            width = frondLen * 0.045f,
            color = lit,
            curl = 0f
        )
    }
    drawCircle(color = stemColor, radius = 3.2f, center = Offset(fern.x, fern.y))
}

/**
 * Draws a single sculpted 3D botanical leaf with:
 * - Soft underside drop-shadow
 * - Two-tone curved 3D blade (sunlit upper half + shaded lower half folded along midrib)
 * - Crisp central midrib vein + optional lateral leaf veins!
 */
private fun DrawScope.drawDetailedLeaf3D(
    path: Path,
    baseX: Float,
    baseY: Float,
    angleRad: Float,
    length: Float,
    width: Float,
    litColor: Color,
    shadeColor: Color,
    drawLateralVeins: Boolean
) {
    val cosA = cos(angleRad)
    val sinA = sin(angleRad)
    // Perpendicular unit vector
    val perpX = -sinA
    val perpY = cosA

    val tipX = baseX + cosA * length
    val tipY = baseY + sinA * length
    val midX = baseX + cosA * (length * 0.44f)
    val midY = baseY + sinA * (length * 0.44f)

    // Left (sunlit) & Right (shaded) control points forming an authentic pointed botanical leaf
    val ctrl1X = midX + perpX * width
    val ctrl1Y = midY + perpY * width
    val ctrl2X = midX - perpX * width
    val ctrl2Y = midY - perpY * width

    // 1. Subtle 3D leaf shadow on lower canopy beneath
    path.reset()
    path.moveTo(baseX + 2.5f, baseY + 3.2f)
    path.quadraticTo(ctrl1X + 2.5f, ctrl1Y + 3.2f, tipX + 2.5f, tipY + 3.2f)
    path.quadraticTo(ctrl2X + 2.5f, ctrl2Y + 3.2f, baseX + 2.5f, baseY + 3.2f)
    path.close()
    drawPath(path = path, color = JungleDeepShadow.copy(alpha = 0.36f))

    // 2. Shaded half of the 3D folded leaf blade
    path.reset()
    path.moveTo(baseX, baseY)
    path.quadraticTo(ctrl2X, ctrl2Y, tipX, tipY)
    path.lineTo(baseX, baseY)
    path.close()
    drawPath(path = path, color = shadeColor)

    // 3. Sunlit half of the 3D folded leaf blade (gives instant 3D curvature!)
    path.reset()
    path.moveTo(baseX, baseY)
    path.quadraticTo(ctrl1X, ctrl1Y, tipX, tipY)
    path.lineTo(baseX, baseY)
    path.close()
    drawPath(path = path, color = litColor)

    // 4. Crisp central midrib vein
    drawLine(
        color = LeafVeinHighlight.copy(alpha = 0.45f),
        start = Offset(baseX + cosA * (length * 0.08f), baseY + sinA * (length * 0.08f)),
        end = Offset(baseX + cosA * (length * 0.86f), baseY + sinA * (length * 0.86f)),
        strokeWidth = (width * 0.11f).coerceIn(0.9f, 2.0f),
        cap = StrokeCap.Round
    )

    // 5. Fine lateral leaf veins radiating from midrib on large hero crown leaves
    if (drawLateralVeins && length >= 22f) {
        val veinColor = LeafVeinHighlight.copy(alpha = 0.24f)
        for (v in 1..3) {
            val t = v * 0.22f
            val vx = baseX + cosA * (length * t)
            val vy = baseY + sinA * (length * t)
            val vLen = width * (0.58f - v * 0.1f)
            val forward = length * 0.14f
            drawLine(
                color = veinColor,
                start = Offset(vx, vy),
                end = Offset(vx + cosA * forward + perpX * vLen, vy + sinA * forward + perpY * vLen),
                strokeWidth = 0.9f
            )
            drawLine(
                color = veinColor,
                start = Offset(vx, vy),
                end = Offset(vx + cosA * forward - perpX * vLen, vy + sinA * forward - perpY * vLen),
                strokeWidth = 0.9f
            )
        }
    }
}

private data class SeasonalLeafPalette(
    val t1Dark: Color,
    val t1Lit: Color,
    val t2Dark: Color,
    val t2Lit: Color,
    val t3Dark: Color,
    val t3Lit: Color,
    val apexDark: Color,
    val apexLight: Color,
    val sunRim: Color,
    val shadowTint: Color,
    val branchTint: Color,
    val trunkLit: Color,
    val trunkMid: Color,
    val trunkDark: Color,
    val trunkAccent: Color,
    val blossomPrimary: Color,
    val blossomCore: Color,
    val showBlossoms: Boolean
)
