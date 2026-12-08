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
import com.example.game.SectorLevel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

data class MarsCrater(
    val x: Float,
    val y: Float,
    val radius: Float
)

data class MarsBoulder(
    val x: Float,
    val y: Float,
    val radius: Float,
    val height: Float,
    val rotationDeg: Float,
    val sides: Int,
    val isMesa: Boolean
)

enum class OutpostPropKind {
    SOLAR_ARRAY,
    HABITAT_DOME,
    FUEL_SILO,
    COMM_DISH
}

data class OutpostProp(
    val kind: OutpostPropKind,
    val x: Float,
    val y: Float,
    val scale: Float,
    val rotationDeg: Float
)

data class TrackButtress(
    val x: Float,
    val y: Float,
    val dirX: Float,
    val dirY: Float,
    val length: Float
)

data class RoverTrack(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float
)

data class MarsSceneProps(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
    val craters: List<MarsCrater>,
    val boulders: List<MarsBoulder>,
    val outpostProps: List<OutpostProp>,
    val buttresses: List<TrackButtress>,
    val roverTracks: List<RoverTrack>
)

private val MarsShadow = Color(0xFF1F0904)
private val MarsShadowSoft = Color(0xFF2B0E06)
private val MarsDustLight = Color(0xFFD6784B)
private val MarsDustMid = Color(0xFFA94D2A)
private val MarsDustDark = Color(0xFF5D2312)
private val MarsRockHighlight = Color(0xFFE08C5E)
private val MarsRockMid = Color(0xFF9C4625)
private val MarsRockShade = Color(0xFF4F1D0E)
private val SteelStrut = Color(0xFF5D6C80)
private val SteelDark = Color(0xFF2A3442)
private val SolarPanelBlue = Color(0xFF1A4B7C)
private val SolarPanelHighlight = Color(0xFF4CA8E8)
private val DomeWhite = Color(0xFFE4DDD5)
private val DomeShade = Color(0xFF8C7768)
private val HazardOrange = Color(0xFFFF7A1A)

fun generateMarsProps(level: SectorLevel): MarsSceneProps {
    val rng = Random(level.number * 7919 + 42)
    val minX = (level.decks.minOfOrNull { it.left } ?: 0f) - 540f
    val minY = (level.decks.minOfOrNull { it.top } ?: 0f) - 540f
    val maxX = (level.decks.maxOfOrNull { it.right } ?: 1000f) + 540f
    val maxY = (level.decks.maxOfOrNull { it.bottom } ?: 600f) + 540f

    fun isClearOfDecks(x: Float, y: Float, clearance: Float): Boolean =
        level.decks.none { it.contains(x, y, margin = clearance) }

    fun minDistToAnyDeck(x: Float, y: Float): Float {
        var best = Float.MAX_VALUE
        for (d in level.decks) {
            val cx = x.coerceIn(d.left, d.right)
            val cy = y.coerceIn(d.top, d.bottom)
            val dist = hypot(x - cx, y - cy)
            if (dist < best) best = dist
        }
        return best
    }

    // 1. Structural anchor buttresses bolted directly onto deck edges into Mars soil
    val buttresses = mutableListOf<TrackButtress>()
    for (deck in level.decks) {
        val spacing = 95f
        var x = deck.left + 48f
        while (x <= deck.right - 48f) {
            if (isClearOfDecks(x, deck.top - 18f, 6f)) {
                buttresses.add(TrackButtress(x, deck.top, 0f, -1f, 22f))
            }
            if (isClearOfDecks(x, deck.bottom + 18f, 6f)) {
                buttresses.add(TrackButtress(x, deck.bottom, 0f, 1f, 24f))
            }
            x += spacing
        }
        var y = deck.top + 48f
        while (y <= deck.bottom - 48f) {
            if (isClearOfDecks(deck.left - 18f, y, 6f)) {
                buttresses.add(TrackButtress(deck.left, y, -1f, 0f, 22f))
            }
            if (isClearOfDecks(deck.right + 18f, y, 6f)) {
                buttresses.add(TrackButtress(deck.right, y, 1f, 0f, 24f))
            }
            y += spacing
        }
    }

    // 2. 3D Impact Craters across the Martian floor
    val craters = mutableListOf<MarsCrater>()
    repeat(38) {
        val x = minX + rng.nextFloat() * (maxX - minX)
        val y = minY + rng.nextFloat() * (maxY - minY)
        val r = 24f + rng.nextFloat() * 58f
        if (isClearOfDecks(x, y, r * 0.6f) &&
            craters.none { hypot(it.x - x, it.y - y) < (it.radius + r) * 0.9f }
        ) {
            craters.add(MarsCrater(x, y, r))
        }
    }

    // 3. Sci-Fi Mars Outpost Structures clustered right near the main track!
    val outpostProps = mutableListOf<OutpostProp>()
    val kinds = OutpostPropKind.entries
    repeat(55) {
        val x = minX + 120f + rng.nextFloat() * (maxX - minX - 240f)
        val y = minY + 120f + rng.nextFloat() * (maxY - minY - 240f)
        val distToDeck = minDistToAnyDeck(x, y)
        // Hug closely alongside the main road (38..175 units off-deck) so it feels integrated!
        if (distToDeck in 42f..185f &&
            outpostProps.none { hypot(it.x - x, it.y - y) < 88f }
        ) {
            val kind = kinds[rng.nextInt(kinds.size)]
            outpostProps.add(
                OutpostProp(
                    kind = kind,
                    x = x,
                    y = y,
                    scale = 0.85f + rng.nextFloat() * 0.35f,
                    rotationDeg = (rng.nextInt(4) * 90f) + rng.nextFloat() * 14f - 7f
                )
            )
        }
    }

    // 4. 3D Basalt Boulders & Stratified Martian Mesas hugging edges & desert floor
    val boulders = mutableListOf<MarsBoulder>()
    repeat(115) {
        val x = minX + rng.nextFloat() * (maxX - minX)
        val y = minY + rng.nextFloat() * (maxY - minY)
        val distToDeck = minDistToAnyDeck(x, y)
        val isMesa = distToDeck > 140f && rng.nextFloat() < 0.24f
        val r = if (isMesa) 36f + rng.nextFloat() * 34f else 11f + rng.nextFloat() * 22f
        val minClearance = if (isMesa) r + 18f else r * 0.75f + 6f
        if (isClearOfDecks(x, y, minClearance) &&
            outpostProps.none { hypot(it.x - x, it.y - y) < r + 42f } &&
            boulders.none { hypot(it.x - x, it.y - y) < (it.radius + r) * 0.8f }
        ) {
            boulders.add(
                MarsBoulder(
                    x = x,
                    y = y,
                    radius = r,
                    height = if (isMesa) 18f + rng.nextFloat() * 14f else 7f + rng.nextFloat() * 9f,
                    rotationDeg = rng.nextFloat() * 360f,
                    sides = if (isMesa) 7 else 5 + rng.nextInt(3),
                    isMesa = isMesa
                )
            )
        }
    }

    // 5. Subtle rover wheel tracks weaving near outpost structures
    val roverTracks = mutableListOf<RoverTrack>()
    for (i in 0 until minOf(outpostProps.size - 1, 10)) {
        val a = outpostProps[i]
        val b = outpostProps[i + 1]
        if (hypot(a.x - b.x, a.y - b.y) < 280f) {
            roverTracks.add(RoverTrack(a.x, a.y, b.x, b.y))
        }
    }

    return MarsSceneProps(
        minX = minX,
        minY = minY,
        maxX = maxX,
        maxY = maxY,
        craters = craters,
        boulders = boulders,
        outpostProps = outpostProps,
        buttresses = buttresses,
        roverTracks = roverTracks
    )
}

fun createMarsStaticCache(
    marsBitmap: ImageBitmap?,
    props: MarsSceneProps,
    decks: List<DeckRect>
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
                drawMarsStaticBake(marsBitmap, props, decks)
            }
        }
        return bmp
    } catch (_: Exception) {
        return null
    }
}

private fun DrawScope.drawMarsStaticBake(
    marsBitmap: ImageBitmap?,
    props: MarsSceneProps,
    decks: List<DeckRect>
) {
    val visLeft = props.minX
    val visTop = props.minY
    val visRight = props.maxX
    val visBottom = props.maxY

    val tileSize = 512
    val startTileX = floor(visLeft / tileSize).toInt()
    val endTileX = floor(visRight / tileSize).toInt()
    val startTileY = floor(visTop / tileSize).toInt()
    val endTileY = floor(visBottom / tileSize).toInt()

    if (marsBitmap != null) {
        for (tx in startTileX..endTileX) {
            for (ty in startTileY..endTileY) {
                drawImage(
                    image = marsBitmap,
                    dstOffset = IntOffset(tx * tileSize, ty * tileSize),
                    dstSize = IntSize(tileSize + 1, tileSize + 1)
                )
            }
        }
    } else {
        drawRect(
            color = MarsDustMid,
            topLeft = Offset(visLeft, visTop),
            size = Size(visRight - visLeft, visBottom - visTop)
        )
    }

    drawRect(
        color = Color(0xFF42160A).copy(alpha = 0.22f),
        topLeft = Offset(visLeft, visTop),
        size = Size(visRight - visLeft, visBottom - visTop)
    )

    for (track in props.roverTracks) {
        val dx = track.x2 - track.x1
        val dy = track.y2 - track.y1
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / len * 6f
        val ny = dx / len * 6f
        drawLine(
            color = MarsShadowSoft.copy(alpha = 0.28f),
            start = Offset(track.x1 + nx, track.y1 + ny),
            end = Offset(track.x2 + nx, track.y2 + ny),
            strokeWidth = 3.5f
        )
        drawLine(
            color = MarsShadowSoft.copy(alpha = 0.28f),
            start = Offset(track.x1 - nx, track.y1 - ny),
            end = Offset(track.x2 - nx, track.y2 - ny),
            strokeWidth = 3.5f
        )
    }

    for (crater in props.craters) {
        drawMarsCrater3D(crater)
    }

    for (deck in decks) {
        val left = deck.left
        val top = deck.top
        val w = deck.right - deck.left
        val h = deck.bottom - deck.top

        drawRoundRect(
            color = MarsDustDark.copy(alpha = 0.55f),
            topLeft = Offset(left - 12f, top - 10f),
            size = Size(w + 28f, h + 28f),
            cornerRadius = CornerRadius(18f, 18f)
        )
        drawRoundRect(
            color = MarsDustLight.copy(alpha = 0.30f),
            topLeft = Offset(left - 7f, top - 7f),
            size = Size(w + 14f, h + 14f),
            cornerRadius = CornerRadius(14f, 14f),
            style = Stroke(width = 5f)
        )
    }

    for (b in props.buttresses) {
        val ex = b.x + b.dirX * b.length
        val ey = b.y + b.dirY * b.length
        drawLine(
            color = MarsShadow.copy(alpha = 0.62f),
            start = Offset(b.x + 6f, b.y + 8f),
            end = Offset(ex + 8f, ey + 10f),
            strokeWidth = 11f,
            cap = StrokeCap.Butt
        )
        drawCircle(
            color = MarsDustDark,
            radius = 8.5f,
            center = Offset(ex, ey)
        )
        drawLine(
            color = SteelDark,
            start = Offset(b.x, b.y),
            end = Offset(ex, ey),
            strokeWidth = 10f,
            cap = StrokeCap.Butt
        )
        drawLine(
            color = SteelStrut,
            start = Offset(b.x - 1f, b.y - 1f),
            end = Offset(ex - 1f, ey - 1f),
            strokeWidth = 5f,
            cap = StrokeCap.Butt
        )
        drawCircle(
            color = HazardOrange.copy(alpha = 0.85f),
            radius = 2.6f,
            center = Offset(ex - b.dirX * 4f, ey - b.dirY * 4f)
        )
    }

    for (boulder in props.boulders) {
        drawMarsBoulder3D(boulder)
    }

    for (prop in props.outpostProps) {
        drawOutpostProp3D(prop, 0f)
    }
}

fun DrawScope.drawMarsTerrainAndObjects(
    staticCacheBitmap: ImageBitmap?,
    props: MarsSceneProps,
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

private fun DrawScope.drawMarsCrater3D(crater: MarsCrater) {
    val cx = crater.x
    val cy = crater.y
    val r = crater.radius

    // Raised outer rim highlight (top-left sunlit) & outer shadow (bottom-right)
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(MarsRockHighlight.copy(alpha = 0.55f), MarsShadow.copy(alpha = 0.55f)),
            start = Offset(cx - r, cy - r),
            end = Offset(cx + r, cy + r)
        ),
        radius = r * 1.12f,
        center = Offset(cx, cy)
    )
    // Inner bowl: dark shadow on top-left interior wall, warm sunlit floor on bottom-right!
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(MarsShadow.copy(alpha = 0.82f), MarsDustDark.copy(alpha = 0.72f), MarsDustLight.copy(alpha = 0.6f)),
            start = Offset(cx - r * 0.75f, cy - r * 0.75f),
            end = Offset(cx + r * 0.8f, cy + r * 0.8f)
        ),
        radius = r * 0.88f,
        center = Offset(cx, cy)
    )
    // Crisp sunlit inner lip arc on bottom-right
    drawArc(
        color = MarsRockHighlight.copy(alpha = 0.45f),
        startAngle = 10f,
        sweepAngle = 80f,
        useCenter = false,
        topLeft = Offset(cx - r * 0.88f, cy - r * 0.88f),
        size = Size(r * 1.76f, r * 1.76f),
        style = Stroke(width = 2.5f)
    )
}

private fun DrawScope.drawMarsBoulder3D(boulder: MarsBoulder) {
    val cx = boulder.x
    val cy = boulder.y
    val r = boulder.radius
    val h = boulder.height

    // Build deterministic polygon vertices
    fun polyPath(offsetX: Float, offsetY: Float, radiusScale: Float): Path {
        val path = Path()
        val rotRad = Math.toRadians(boulder.rotationDeg.toDouble())
        for (i in 0 until boulder.sides) {
            val angle = rotRad + (i * 2.0 * PI / boulder.sides)
            val jitter = 0.82f + ((i * 37 + boulder.sides * 13) % 10) * 0.036f
            val vx = offsetX + cos(angle).toFloat() * r * radiusScale * jitter
            val vy = offsetY + sin(angle).toFloat() * r * radiusScale * jitter
            if (i == 0) path.moveTo(vx, vy) else path.lineTo(vx, vy)
        }
        path.close()
        return path
    }

    // 1. Long directional 3D cast shadow onto the Mars sand (sun from top-left)
    drawPath(
        path = polyPath(cx + h * 1.05f, cy + h * 1.25f, 1.04f),
        color = MarsShadow.copy(alpha = 0.62f)
    )

    // 2. Extruded shaded cliff base (3D sides)
    drawPath(
        path = polyPath(cx + h * 0.25f, cy + h * 0.30f, 1.0f),
        brush = Brush.linearGradient(
            colors = listOf(MarsRockMid, MarsRockShade),
            start = Offset(cx - r, cy - r),
            end = Offset(cx + r, cy + r)
        )
    )

    // 3. Elevated sunlit top face (shifted toward top-left by height for true 3D perspective!)
    drawPath(
        path = polyPath(cx - h * 0.14f, cy - h * 0.16f, if (boulder.isMesa) 0.78f else 0.74f),
        brush = Brush.linearGradient(
            colors = listOf(MarsRockHighlight, MarsDustMid),
            start = Offset(cx - r, cy - r),
            end = Offset(cx + r * 0.6f, cy + r * 0.6f)
        )
    )

    // 4. Terraced upper plateau for dramatic Martian mesas
    if (boulder.isMesa) {
        drawPath(
            path = polyPath(cx - h * 0.26f, cy - h * 0.30f, 0.50f),
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFEDA074), MarsDustLight),
                start = Offset(cx - r * 0.5f, cy - r * 0.5f),
                end = Offset(cx + r * 0.4f, cy + r * 0.4f)
            )
        )
    }
}

private fun DrawScope.drawOutpostProp3D(prop: OutpostProp, simTimeSec: Float) {
    val x = prop.x
    val y = prop.y
    val s = prop.scale

    when (prop.kind) {
        OutpostPropKind.SOLAR_ARRAY -> {
            withTransform({
                rotate(degrees = prop.rotationDeg, pivot = Offset(x, y))
            }) {
                val w = 52f * s
                val h = 22f * s
                // Cast shadow on Mars ground
                drawRoundRect(
                    color = MarsShadow.copy(alpha = 0.58f),
                    topLeft = Offset(x - w / 2f + 10f, y - h / 2f + 12f),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(3f, 3f)
                )
                // Support mast
                drawCircle(color = SteelDark, radius = 5.5f * s, center = Offset(x, y))
                // Left & Right Photovoltaic Wings
                for (side in listOf(-1f, 1f)) {
                    val left = if (side < 0f) x - w / 2f else x + 4f * s
                    val wingW = w / 2f - 4f * s
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(SolarPanelHighlight, SolarPanelBlue, Color(0xFF0E2947)),
                            start = Offset(left, y - h / 2f),
                            end = Offset(left + wingW, y + h / 2f)
                        ),
                        topLeft = Offset(left, y - h / 2f),
                        size = Size(wingW, h),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                    drawRoundRect(
                        color = Color(0xFFB5C7D9),
                        topLeft = Offset(left, y - h / 2f),
                        size = Size(wingW, h),
                        cornerRadius = CornerRadius(2f, 2f),
                        style = Stroke(width = 1.5f)
                    )
                    // Cell grid lines
                    drawLine(
                        color = Color.White.copy(alpha = 0.28f),
                        start = Offset(left + wingW * 0.5f, y - h / 2f),
                        end = Offset(left + wingW * 0.5f, y + h / 2f),
                        strokeWidth = 1f
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.28f),
                        start = Offset(left, y),
                        end = Offset(left + wingW, y),
                        strokeWidth = 1f
                    )
                }
            }
        }

        OutpostPropKind.HABITAT_DOME -> {
            val r = 24f * s
            // Ground dust ring & cast shadow
            drawCircle(
                color = MarsShadow.copy(alpha = 0.62f),
                radius = r * 1.05f,
                center = Offset(x + 11f * s, y + 13f * s)
            )
            // Base anchor foundation
            drawCircle(
                color = SteelDark,
                radius = r * 1.08f,
                center = Offset(x, y)
            )
            // 3D Spherical Dome shading
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFF5EC), DomeWhite, DomeShade, Color(0xFF47372E)),
                    center = Offset(x - r * 0.35f, y - r * 0.35f),
                    radius = r * 1.3f
                ),
                radius = r,
                center = Offset(x, y)
            )
            // Structural ribs & cyan habitat window strip
            drawCircle(
                color = HazardOrange.copy(alpha = 0.7f),
                radius = r * 0.62f,
                center = Offset(x, y),
                style = Stroke(width = 2.2f)
            )
            drawCircle(
                color = Color(0xFF00E5FF).copy(alpha = 0.75f),
                radius = 4f * s,
                center = Offset(x, y)
            )
        }

        OutpostPropKind.FUEL_SILO -> {
            withTransform({
                rotate(degrees = prop.rotationDeg, pivot = Offset(x, y))
            }) {
                val w = 36f * s
                val h = 18f * s
                // Cast shadow
                drawRoundRect(
                    color = MarsShadow.copy(alpha = 0.6f),
                    topLeft = Offset(x - w / 2f + 9f, y - h / 2f + 11f),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(9f * s, 9f * s)
                )
                // 3D Cylindrical metallic body
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFF0E6DC), Color(0xFFA79A8F), Color(0xFF4B3E36)),
                        startY = y - h / 2f,
                        endY = y + h / 2f
                    ),
                    topLeft = Offset(x - w / 2f, y - h / 2f),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(9f * s, 9f * s)
                )
                // Orange hazard tank bands
                drawLine(
                    color = HazardOrange,
                    start = Offset(x - w * 0.22f, y - h / 2f + 1f),
                    end = Offset(x - w * 0.22f, y + h / 2f - 1f),
                    strokeWidth = 4f * s
                )
                drawLine(
                    color = HazardOrange,
                    start = Offset(x + w * 0.22f, y - h / 2f + 1f),
                    end = Offset(x + w * 0.22f, y + h / 2f - 1f),
                    strokeWidth = 4f * s
                )
            }
        }

        OutpostPropKind.COMM_DISH -> {
            val r = 17f * s
            // Shadow
            drawCircle(
                color = MarsShadow.copy(alpha = 0.6f),
                radius = r,
                center = Offset(x + 12f * s, y + 14f * s)
            )
            // Concrete pad
            drawRoundRect(
                color = SteelDark,
                topLeft = Offset(x - r, y - r),
                size = Size(r * 2f, r * 2f),
                cornerRadius = CornerRadius(4f, 4f)
            )
            // Parabolic dish bowl
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF8A95A5), Color(0xFFECE4DC), Color(0xFF6B5D54)),
                    center = Offset(x + 4f * s, y + 4f * s),
                    radius = r * 1.1f
                ),
                radius = r * 0.9f,
                center = Offset(x - 2f, y - 2f)
            )
            drawCircle(
                color = SteelStrut,
                radius = r * 0.9f,
                center = Offset(x - 2f, y - 2f),
                style = Stroke(width = 2f)
            )
            // Blinking amber aviation beacon LED
            val blink = if (((simTimeSec * 2.2f + x * 0.01f).toInt() % 2) == 0) 1f else 0.25f
            drawCircle(
                color = Color(0xFFFF3D5A).copy(alpha = blink),
                radius = 4.2f * s,
                center = Offset(x - 2f, y - 2f)
            )
        }
    }
}
