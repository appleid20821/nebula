package com.example.ui.game

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.example.game.GameEngine
import com.example.game.GamePhase
import com.example.game.GameSnapshot
import com.example.game.SectorBiome
import com.example.game.isLaserActive
import com.example.game.isLaserWarning
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val MarsBaseBg = Color(0xFF7B3318)
private val JungleBaseBg = Color(0xFF0A2413)
private val DeckBase = Color(0xFF1A2434)
private val DeckHighlight = Color(0xFF2B3A52)
private val DeckGrid = Color(0xFF334766)
private val DeckExtrudeRight = Color(0xFF101824)
private val DeckExtrudeBottom = Color(0xFF0A1019)
private val DeckRustEdge = Color(0xFF9E4A29)
private val WallBody = Color(0xFF364863)
private val WallTop = Color(0xFF566E91)
private val WallSideDark = Color(0xFF192434)
private val WallEdgeCyan = Color(0xFF00E5FF)
private val LaserRed = Color(0xFFFF2A5F)
private val LaserCore = Color(0xFFFFD6E0)
private val LaserWarnAmber = Color(0xFFFFAA00)
private val OrbGold = Color(0xFFFFB800)
private val OrbGlow = Color(0xFFFFEA8A)
private val EmeraldGlow = Color(0xFF10E896)
private val JumpViolet = Color(0xFF8B5CF6)
private val BoostAmber = Color(0xFFFF8A00)

fun DrawScope.renderNebulaSector(
    snapshot: GameSnapshot,
    staticCacheBitmap: ImageBitmap?,
    marsProps: MarsSceneProps?,
    jungleProps: JungleSceneProps?,
    jungleSprites: JungleSpriteBank?,
    touchOrigin: Offset?,
    touchCurrent: Offset?
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    val biome = snapshot.level.biome
    val isForest = biome.isForest

    // Fallback ground color matched to each season
    val fallbackBg = when (biome) {
        SectorBiome.FOREST_SPRING -> JungleBaseBg
        SectorBiome.FOREST_AUTUMN -> Color(0xFF28150B)
        SectorBiome.FOREST_WINTER -> Color(0xFFC7DDF0)
        SectorBiome.FOREST_WILDFIRE -> Color(0xFF170907)
        SectorBiome.MARS -> MarsBaseBg
    }
    drawRect(color = fallbackBg)

    // World Camera Transform (adaptive to screen aspect ratio + smooth on-track/off-track zoom + 3D perspective overscan)
    val shortSide = min(w, h)
    val scale = ((shortSide / 585f) * snapshot.camZoom).coerceIn(0.45f, 2.2f)
    val halfViewW = ((w / 2f) / scale) * 1.45f
    val halfViewH = ((h / 2f) / scale) * 1.45f

    val shakeX = if (snapshot.shakeMagnitude > 0.1f) {
        sin(snapshot.simTimeSec * 92f) * snapshot.shakeMagnitude
    } else 0f
    val shakeY = if (snapshot.shakeMagnitude > 0.1f) {
        cos(snapshot.simTimeSec * 79f) * snapshot.shakeMagnitude
    } else 0f

    withTransform({
        translate(left = w / 2f + shakeX, top = h / 2f + shakeY)
        scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
        translate(left = -snapshot.camX, top = -snapshot.camY)
    }) {
        // 1. Biome Ground & Surrounding 3D Environment (GPU cached static floor + volumetric lower 3D tree tiers)
        if (isForest && jungleProps != null) {
            drawJungleFloorAndForest(
                staticCacheBitmap = staticCacheBitmap,
                props = jungleProps,
                camX = snapshot.camX,
                camY = snapshot.camY,
                halfViewW = halfViewW,
                halfViewH = halfViewH,
                decks = snapshot.level.decks,
                simTimeSec = snapshot.simTimeSec
            )
            // 1a. Volumetric 3D Forest Trunks + Deep Lower & Mid-Lower Canopy Tiers
            drawVolumetricForestLower(
                props = jungleProps,
                sprites = jungleSprites,
                camX = snapshot.camX,
                camY = snapshot.camY,
                halfViewW = halfViewW,
                halfViewH = halfViewH,
                ballX = snapshot.ballX,
                ballY = snapshot.ballY,
                simTimeSec = snapshot.simTimeSec
            )
            // 1b. Interactive Textured 3D Ferns, 3-Layer Shrubs & Lower Edge Tree Tiers (bend in 3D on ball impact!)
            drawInteractiveJunglePlants(
                plants = snapshot.interactivePlants,
                sprites = jungleSprites,
                camX = snapshot.camX,
                camY = snapshot.camY,
                halfViewW = halfViewW,
                halfViewH = halfViewH,
                simTimeSec = snapshot.simTimeSec,
                onlyEdgeCanopies = false
            )
        } else if (marsProps != null) {
            drawMarsTerrainAndObjects(
                staticCacheBitmap = staticCacheBitmap,
                props = marsProps,
                camX = snapshot.camX,
                camY = snapshot.camY,
                halfViewW = halfViewW,
                halfViewH = halfViewH,
                decks = snapshot.level.decks,
                simTimeSec = snapshot.simTimeSec
            )
        }

        // 2. Elevated 3D Outpost Track, Hazards, Rolling Sphere, and Particles
        drawWorldGeometry(snapshot)

        // 3. Tall Volumetric 3D Upper Canopy Crowns & Sunlit Apex Peaks (rising above track with real 3D parallax!)
        if (isForest && jungleProps != null) {
            drawInteractiveJunglePlants(
                plants = snapshot.interactivePlants,
                sprites = jungleSprites,
                camX = snapshot.camX,
                camY = snapshot.camY,
                halfViewW = halfViewW,
                halfViewH = halfViewH,
                simTimeSec = snapshot.simTimeSec,
                onlyEdgeCanopies = true
            )
            drawJungleLeafDebris(
                debris = snapshot.leafDebris,
                sprites = jungleSprites
            )
            drawVolumetricForestUpper(
                props = jungleProps,
                sprites = jungleSprites,
                biome = biome,
                camX = snapshot.camX,
                camY = snapshot.camY,
                halfViewW = halfViewW,
                halfViewH = halfViewH,
                ballX = snapshot.ballX,
                ballY = snapshot.ballY,
                simTimeSec = snapshot.simTimeSec
            )
        }
    }

    // 4. Atmospheric Overlay (Seasonal Forest Sunbeams/Snow/Wildfire Embers vs Martian Dust Motes)
    if (isForest) {
        drawJungleAtmosphereOverlay(
            sprites = jungleSprites,
            biome = biome,
            camX = snapshot.camX,
            camY = snapshot.camY,
            simTimeSec = snapshot.simTimeSec
        )
    } else {
        val time = snapshot.simTimeSec
        for (i in 0 until 22) {
            val px = (((i * 211.7f + time * (16f + (i % 4) * 7f) - snapshot.camX * 0.42f) % w) + w) % w
            val py = (((i * 157.3f + time * (5f + (i % 3) * 4f) - snapshot.camY * 0.42f) % h) + h) % h
            drawCircle(
                color = Color(0xFFFFCCA3).copy(alpha = 0.16f + (i % 3) * 0.06f),
                radius = 1.6f + (i % 3) * 0.7f,
                center = Offset(px, py)
            )
        }

        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color(0xFF1A0703).copy(alpha = 0.32f)),
                center = Offset(w * 0.5f, h * 0.5f),
                radius = maxOf(w, h) * 0.75f
            )
        )
    }

    // Touch tilt reticle is drawn on a flat un-tilted overlay via drawTouchTiltReticle()
    if (touchOrigin != null && touchCurrent != null) {
        drawTouchTiltReticle(touchOrigin, touchCurrent)
    }
}

fun DrawScope.drawTouchTiltReticle(
    touchOrigin: Offset?,
    touchCurrent: Offset?
) {
    if (touchOrigin == null || touchCurrent == null) return
    val maxRadius = 110f
    val dx = touchCurrent.x - touchOrigin.x
    val dy = touchCurrent.y - touchOrigin.y
    val dist = kotlin.math.hypot(dx, dy)
    val clampedX = if (dist > maxRadius) touchOrigin.x + (dx / dist) * maxRadius else touchCurrent.x
    val clampedY = if (dist > maxRadius) touchOrigin.y + (dy / dist) * maxRadius else touchCurrent.y

    drawCircle(
        color = WallEdgeCyan.copy(alpha = 0.14f),
        radius = maxRadius,
        center = touchOrigin
    )
    drawCircle(
        color = WallEdgeCyan.copy(alpha = 0.55f),
        radius = maxRadius,
        center = touchOrigin,
        style = Stroke(width = 2.dp.toPx())
    )
    drawLine(
        color = WallEdgeCyan.copy(alpha = 0.65f),
        start = touchOrigin,
        end = Offset(clampedX, clampedY),
        strokeWidth = 2.5.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawCircle(
        color = WallEdgeCyan.copy(alpha = 0.9f),
        radius = 22f,
        center = Offset(clampedX, clampedY)
    )
}

private fun DrawScope.drawWorldGeometry(snapshot: GameSnapshot) {
    val level = snapshot.level
    val time = snapshot.simTimeSec

    // A. 3D Extruded Martian Outpost Decking (grounded directly onto Mars regolith)
    // Pass 1: Grounded cast shadows & 3D vertical embankment skirts
    val extrudeX = 9f
    val extrudeY = 12f
    for (deck in level.decks) {
        val left = deck.left
        val top = deck.top
        val width = deck.right - deck.left
        val height = deck.bottom - deck.top

        // Directional Martian sunlight shadow cast onto the red desert floor
        drawRoundRect(
            color = Color(0xFF1D0803).copy(alpha = 0.62f),
            topLeft = Offset(left + 15f, top + 20f),
            size = Size(width + 4f, height + 4f),
            cornerRadius = CornerRadius(12f, 12f)
        )

        // 3D Extruded steel-and-basalt retaining foundation (right & bottom walls of raised deck)
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(DeckExtrudeRight, DeckExtrudeBottom),
                start = Offset(left + extrudeX, top + extrudeY),
                end = Offset(deck.right + extrudeX, deck.bottom + extrudeY)
            ),
            topLeft = Offset(left + extrudeX, top + extrudeY),
            size = Size(width, height),
            cornerRadius = CornerRadius(9f, 9f)
        )

        // Subtle weathering lip around the base skirt matching each season's environment
        val lipColor = when (level.biome) {
            SectorBiome.FOREST_SPRING -> Color(0xFF3E8C38)
            SectorBiome.FOREST_AUTUMN -> Color(0xFFD47428)
            SectorBiome.FOREST_WINTER -> Color(0xFFA8D8F8)
            SectorBiome.FOREST_WILDFIRE -> Color(0xFFFF591A)
            SectorBiome.MARS -> DeckRustEdge
        }
        drawRoundRect(
            color = lipColor.copy(alpha = 0.5f),
            topLeft = Offset(left + extrudeX, top + extrudeY),
            size = Size(width, height),
            cornerRadius = CornerRadius(9f, 9f),
            style = Stroke(width = 2.5f)
        )
    }

    // Pass 2a: Closed Outer Perimeter Barrier Curb (drawn behind top deck fills so connected bridges never show internal seams!)
    val curbPulse = 0.5f + 0.5f * sin(time * 4.5f)
    for (deck in level.decks) {
        val left = deck.left
        val top = deck.top
        val width = deck.right - deck.left
        val height = deck.bottom - deck.top

        if (snapshot.isOffTrack) {
            drawRoundRect(
                color = Color(0xFFFF6A3D).copy(alpha = 0.36f + 0.24f * curbPulse),
                topLeft = Offset(left - 3.5f, top - 3.5f),
                size = Size(width + 7f, height + 7f),
                cornerRadius = CornerRadius(11f, 11f),
                style = Stroke(width = 7f)
            )
            drawRoundRect(
                color = Color(0xFFFFB066).copy(alpha = 0.92f),
                topLeft = Offset(left - 2f, top - 2f),
                size = Size(width + 4f, height + 4f),
                cornerRadius = CornerRadius(9.5f, 9.5f),
                style = Stroke(width = 3.8f)
            )
        } else {
            drawRoundRect(
                color = Color(0xFF47607E).copy(alpha = 0.85f),
                topLeft = Offset(left - 2.5f, top - 2.5f),
                size = Size(width + 5f, height + 5f),
                cornerRadius = CornerRadius(10f, 10f),
                style = Stroke(width = 5.2f)
            )
            drawRoundRect(
                color = WallEdgeCyan.copy(alpha = 0.52f),
                topLeft = Offset(left - 1.5f, top - 1.5f),
                size = Size(width + 3f, height + 3f),
                cornerRadius = CornerRadius(9f, 9f),
                style = Stroke(width = 2.4f)
            )
        }
    }

    // Pass 2b: Top Metallic Deck Surface (drawn cleanly above curbs & skirts so connected decks merge seamlessly!)
    for (deck in level.decks) {
        val left = deck.left
        val top = deck.top
        val width = deck.right - deck.left
        val height = deck.bottom - deck.top

        // Brushed sunlit titanium deck plate
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(DeckHighlight, DeckBase, Color(0xFF131C2B)),
                start = Offset(left, top),
                end = Offset(deck.right, deck.bottom)
            ),
            topLeft = Offset(left, top),
            size = Size(width, height),
            cornerRadius = CornerRadius(8f, 8f)
        )

        // Panel seam grid lines
        val step = 50f
        var gx = ((left / step).toInt() + 1) * step
        while (gx < deck.right) {
            drawLine(
                color = DeckGrid.copy(alpha = 0.52f),
                start = Offset(gx, top + 4f),
                end = Offset(gx, deck.bottom - 4f),
                strokeWidth = 1.2f
            )
            gx += step
        }
        var gy = ((top / step).toInt() + 1) * step
        while (gy < deck.bottom) {
            drawLine(
                color = DeckGrid.copy(alpha = 0.52f),
                start = Offset(left + 4f, gy),
                end = Offset(deck.right - 4f, gy),
                strokeWidth = 1.2f
            )
            gy += step
        }
    }

    // A2. Open Glowing Re-Entry Ramps (cuts cleanly into closed deck edge so players can climb back up!)
    for (ramp in snapshot.reentryRamps) {
        val rr = ramp.rect
        // Extend slightly into the deck along (dirX, dirY) to seamlessly break the closed curb line
        val rLeft = rr.left - if (ramp.dirX < -0.5f) 6f else 0f
        val rRight = rr.right + if (ramp.dirX > 0.5f) 6f else 0f
        val rTop = rr.top - if (ramp.dirY < -0.5f) 6f else 0f
        val rBottom = rr.bottom + if (ramp.dirY > 0.5f) 6f else 0f
        val rw = rRight - rLeft
        val rh = rBottom - rTop
        val cx = (rLeft + rRight) * 0.5f
        val cy = (rTop + rBottom) * 0.5f
        val isHorizontal = kotlin.math.abs(ramp.dirX) > kotlin.math.abs(ramp.dirY)
        val rampPulse = 0.5f + 0.5f * sin(time * 5.2f)
        val guideAlpha = if (snapshot.isOffTrack) (0.76f + 0.24f * rampPulse) else 0.62f

        // Ground shadow under sloped ramp apron
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.48f),
            topLeft = Offset(rLeft + 5f, rTop + 7f),
            size = Size(rw, rh),
            cornerRadius = CornerRadius(6f, 6f)
        )

        // Sloped ramp deck gradient (darker at outer forest-floor entry -> sunlit deck at top lip)
        val gradStart = Offset(cx - ramp.dirX * rw * 0.5f, cy - ramp.dirY * rh * 0.5f)
        val gradEnd = Offset(cx + ramp.dirX * rw * 0.5f, cy + ramp.dirY * rh * 0.5f)
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF0E231D), Color(0xFF1A3338), DeckHighlight),
                start = gradStart,
                end = gradEnd
            ),
            topLeft = Offset(rLeft, rTop),
            size = Size(rw, rh),
            cornerRadius = CornerRadius(6f, 6f)
        )

        // Emerald luminous wash inviting return when off-track
        drawRoundRect(
            color = EmeraldGlow.copy(alpha = if (snapshot.isOffTrack) (0.16f + 0.12f * rampPulse) else 0.09f),
            topLeft = Offset(rLeft, rTop),
            size = Size(rw, rh),
            cornerRadius = CornerRadius(6f, 6f)
        )

        // Subtle traction tread ribs across the incline
        val ribs = 4
        for (k in 1..ribs) {
            val t = k.toFloat() / (ribs + 1)
            if (isHorizontal) {
                val rx = rLeft + rw * t
                drawLine(
                    color = Color(0xFF3E6178).copy(alpha = 0.5f),
                    start = Offset(rx, rTop + 6f),
                    end = Offset(rx, rBottom - 6f),
                    strokeWidth = 1.6f
                )
            } else {
                val ry = rTop + rh * t
                drawLine(
                    color = Color(0xFF3E6178).copy(alpha = 0.5f),
                    start = Offset(rLeft + 6f, ry),
                    end = Offset(rRight - 6f, ry),
                    strokeWidth = 1.6f
                )
            }
        }

        // Flanking EmeraldGlow side rails (leaving outer entrance & inner deck opening unobstructed!)
        if (isHorizontal) {
            drawLine(
                color = EmeraldGlow.copy(alpha = guideAlpha),
                start = Offset(rLeft, rTop + 2f),
                end = Offset(rRight, rTop + 2f),
                strokeWidth = 3.4f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = EmeraldGlow.copy(alpha = guideAlpha),
                start = Offset(rLeft, rBottom - 2f),
                end = Offset(rRight, rBottom - 2f),
                strokeWidth = 3.4f,
                cap = StrokeCap.Round
            )
            val mouthX = if (ramp.dirX > 0f) rLeft else rRight
            drawCircle(color = EmeraldGlow.copy(alpha = guideAlpha), radius = 4.2f, center = Offset(mouthX, rTop + 2f))
            drawCircle(color = EmeraldGlow.copy(alpha = guideAlpha), radius = 4.2f, center = Offset(mouthX, rBottom - 2f))
        } else {
            drawLine(
                color = EmeraldGlow.copy(alpha = guideAlpha),
                start = Offset(rLeft + 2f, rTop),
                end = Offset(rLeft + 2f, rBottom),
                strokeWidth = 3.4f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = EmeraldGlow.copy(alpha = guideAlpha),
                start = Offset(rRight - 2f, rTop),
                end = Offset(rRight - 2f, rBottom),
                strokeWidth = 3.4f,
                cap = StrokeCap.Round
            )
            val mouthY = if (ramp.dirY > 0f) rTop else rBottom
            drawCircle(color = EmeraldGlow.copy(alpha = guideAlpha), radius = 4.2f, center = Offset(rLeft + 2f, mouthY))
            drawCircle(color = EmeraldGlow.copy(alpha = guideAlpha), radius = 4.2f, center = Offset(rRight - 2f, mouthY))
        }

        // Animated scrolling emerald chevrons pointing inward onto the main path
        val angleDeg = Math.toDegrees(atan2(ramp.dirY.toDouble(), ramp.dirX.toDouble())).toFloat()
        val span = if (isHorizontal) rw else rh
        val scroll = (time * 2.2f) % 1f
        withTransform({
            rotate(degrees = angleDeg, pivot = Offset(cx, cy))
        }) {
            for (k in -1..1) {
                val off = ((k + scroll - 0.5f) * (span * 0.42f)).coerceIn(-span * 0.36f, span * 0.36f)
                val fade = (1f - kotlin.math.abs(off) / (span * 0.44f)).coerceIn(0.25f, 1f)
                val chev = Path().apply {
                    moveTo(cx + off - 7f, cy - 11f)
                    lineTo(cx + off + 5f, cy)
                    lineTo(cx + off - 7f, cy + 11f)
                }
                drawPath(
                    path = chev,
                    color = EmeraldGlow.copy(alpha = fade * guideAlpha),
                    style = Stroke(width = 3.2f, cap = StrokeCap.Round)
                )
            }
        }
    }

    // B. Boost Pads (animated glowing amber chevrons)
    for (boost in level.boosts) {
        val r = boost.rect
        val bw = r.right - r.left
        val bh = r.bottom - r.top
        drawRoundRect(
            color = BoostAmber.copy(alpha = 0.22f),
            topLeft = Offset(r.left, r.top),
            size = Size(bw, bh),
            cornerRadius = CornerRadius(8f, 8f)
        )
        drawRoundRect(
            color = BoostAmber.copy(alpha = 0.72f),
            topLeft = Offset(r.left, r.top),
            size = Size(bw, bh),
            cornerRadius = CornerRadius(8f, 8f),
            style = Stroke(width = 2f)
        )
        val cx = (r.left + r.right) / 2f
        val cy = (r.top + r.bottom) / 2f
        val angleDeg = Math.toDegrees(atan2(boost.dirY.toDouble(), boost.dirX.toDouble())).toFloat()
        val scroll = (time * 3f) % 1f
        withTransform({
            rotate(degrees = angleDeg, pivot = Offset(cx, cy))
        }) {
            for (k in -1..1) {
                val offset = ((k + scroll) * 26f).coerceIn(-bw * 0.38f, bw * 0.38f)
                val alpha = 0.45f + 0.55f * (1f - kotlin.math.abs(offset) / (bw * 0.45f)).coerceIn(0f, 1f)
                val chevron = Path().apply {
                    moveTo(cx + offset - 8f, cy - 13f)
                    lineTo(cx + offset + 6f, cy)
                    lineTo(cx + offset - 8f, cy + 13f)
                }
                drawPath(
                    path = chevron,
                    color = BoostAmber.copy(alpha = alpha),
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                )
            }
        }
    }

    // C. Jump Pads (pulsing kinetic violet-cyan rings)
    for (pad in level.jumpPads) {
        val pulse = 0.5f + 0.5f * sin(time * 5.2f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(JumpViolet.copy(alpha = 0.68f), WallEdgeCyan.copy(alpha = 0.18f), Color.Transparent),
                center = Offset(pad.pos.x, pad.pos.y),
                radius = pad.radius * 1.45f
            ),
            radius = pad.radius * 1.45f,
            center = Offset(pad.pos.x, pad.pos.y)
        )
        drawCircle(
            color = JumpViolet.copy(alpha = 0.9f),
            radius = pad.radius,
            center = Offset(pad.pos.x, pad.pos.y),
            style = Stroke(width = 3f)
        )
        drawCircle(
            color = WallEdgeCyan.copy(alpha = 0.5f + 0.5f * pulse),
            radius = pad.radius * (0.45f + 0.32f * pulse),
            center = Offset(pad.pos.x, pad.pos.y),
            style = Stroke(width = 2.5f)
        )
    }

    // D. Checkpoints
    for (cp in level.checkpoints) {
        val isActive = snapshot.activeCheckpointId == cp.id
        val cpColor = if (isActive) EmeraldGlow else Color(0xFF5D7B9E)
        drawCircle(
            color = cpColor.copy(alpha = if (isActive) 0.24f else 0.14f),
            radius = cp.radius,
            center = Offset(cp.pos.x, cp.pos.y)
        )
        drawCircle(
            color = cpColor,
            radius = cp.radius,
            center = Offset(cp.pos.x, cp.pos.y),
            style = Stroke(
                width = 2.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), time * 24f)
            )
        )
        drawCircle(
            color = cpColor,
            radius = 5f,
            center = Offset(cp.pos.x, cp.pos.y)
        )
    }

    // E. Switches & Energy Link Lines
    for (sw in level.switches) {
        val triggered = sw.id in snapshot.activatedSwitchIds
        val swColor = if (triggered) EmeraldGlow else OrbGold
        level.doors.filter { it.switchId == sw.id }.forEach { door ->
            val doorCenter = Offset(
                (door.closedRect.left + door.closedRect.right) / 2f,
                (door.closedRect.top + door.closedRect.bottom) / 2f
            )
            drawLine(
                color = swColor.copy(alpha = 0.32f),
                start = Offset(sw.pos.x, sw.pos.y),
                end = doorCenter,
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), -time * 30f)
            )
        }
        drawCircle(
            color = swColor.copy(alpha = if (triggered) 0.28f else 0.2f),
            radius = sw.radius,
            center = Offset(sw.pos.x, sw.pos.y)
        )
        drawCircle(
            color = swColor,
            radius = sw.radius,
            center = Offset(sw.pos.x, sw.pos.y),
            style = Stroke(width = 3f)
        )
        drawCircle(
            color = swColor,
            radius = if (triggered) 9f else 6f + 2f * sin(time * 6f),
            center = Offset(sw.pos.x, sw.pos.y)
        )
    }

    // F. Exit Warp Portal
    val ex = level.exitPos.x
    val ey = level.exitPos.y
    val er = level.exitRadius
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.9f),
                WallEdgeCyan.copy(alpha = 0.72f),
                JumpViolet.copy(alpha = 0.38f),
                Color.Transparent
            ),
            center = Offset(ex, ey),
            radius = er * 1.9f
        ),
        radius = er * 1.9f,
        center = Offset(ex, ey)
    )
    for (ring in 0..2) {
        val radius = er * (0.55f + ring * 0.28f)
        val startAngle = (time * (95f - ring * 25f) * if (ring % 2 == 0) 1f else -1f) % 360f
        drawArc(
            color = if (ring == 1) JumpViolet else WallEdgeCyan,
            startAngle = startAngle,
            sweepAngle = 210f,
            useCenter = false,
            topLeft = Offset(ex - radius, ey - radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = 3.2f, cap = StrokeCap.Round)
        )
    }

    // G. 3D Extruded Titanium Bulkhead Walls (consistent top-left Martian sunlight!)
    for (wall in level.walls) {
        val wl = wall.left
        val wt = wall.top
        val ww = wall.right - wall.left
        val wh = wall.bottom - wall.top

        // Cast shadow across deck
        drawRect(
            color = Color.Black.copy(alpha = 0.48f),
            topLeft = Offset(wl + 7f, wt + 9f),
            size = Size(ww, wh)
        )
        // Shaded 3D vertical wall side extrusion
        drawRect(
            color = WallSideDark,
            topLeft = Offset(wl + 3f, wt + 4f),
            size = Size(ww, wh)
        )
        // Elevated sunlit metallic top face
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(WallTop, WallBody),
                start = Offset(wl - 2f, wt - 3f),
                end = Offset(wall.right - 2f, wall.bottom - 3f)
            ),
            topLeft = Offset(wl - 2f, wt - 3f),
            size = Size(ww, wh)
        )
        // Crisp cyan technical rim on top face
        drawRect(
            color = WallEdgeCyan.copy(alpha = 0.58f),
            topLeft = Offset(wl - 2f, wt - 3f),
            size = Size(ww, wh),
            style = Stroke(width = 1.6f)
        )
    }

    // H. Sliding Security Doors
    for (door in level.doors) {
        val openP = snapshot.doorOpenProgress[door.id] ?: 0f
        val ox = door.slideOffset.x * openP
        val oy = door.slideOffset.y * openP
        val dl = door.closedRect.left + ox
        val dt = door.closedRect.top + oy
        val dw = door.closedRect.right - door.closedRect.left
        val dh = door.closedRect.bottom - door.closedRect.top
        val unlocked = door.switchId in snapshot.activatedSwitchIds
        val doorAccent = if (unlocked) EmeraldGlow else OrbGold
        drawRect(
            color = Color.Black.copy(alpha = 0.42f),
            topLeft = Offset(dl + 5f, dt + 6f),
            size = Size(dw, dh)
        )
        drawRect(
            color = Color(0xFF223047),
            topLeft = Offset(dl, dt),
            size = Size(dw, dh)
        )
        drawRect(
            color = doorAccent,
            topLeft = Offset(dl, dt),
            size = Size(dw, dh),
            style = Stroke(width = 2.6f)
        )
        drawLine(
            color = doorAccent.copy(alpha = 0.75f),
            start = Offset(dl + dw * 0.5f, dt + 6f),
            end = Offset(dl + dw * 0.5f, dt + dh - 6f),
            strokeWidth = 3f
        )
    }

    // I. Plasma Bumpers (with 3D drop shadow)
    for (bumper in level.bumpers) {
        val pulse = 0.5f + 0.5f * sin(time * 4.5f + bumper.pos.x * 0.02f)
        drawCircle(
            color = Color.Black.copy(alpha = 0.45f),
            radius = bumper.radius * 1.05f,
            center = Offset(bumper.pos.x + 6f, bumper.pos.y + 8f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(JumpViolet.copy(alpha = 0.55f), Color.Transparent),
                center = Offset(bumper.pos.x, bumper.pos.y),
                radius = bumper.radius * 1.65f
            ),
            radius = bumper.radius * 1.65f,
            center = Offset(bumper.pos.x, bumper.pos.y)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFB3C7E0), Color(0xFF283954)),
                center = Offset(bumper.pos.x - 5f, bumper.pos.y - 5f),
                radius = bumper.radius
            ),
            radius = bumper.radius,
            center = Offset(bumper.pos.x, bumper.pos.y)
        )
        drawCircle(
            color = WallEdgeCyan.copy(alpha = 0.65f + 0.35f * pulse),
            radius = bumper.radius,
            center = Offset(bumper.pos.x, bumper.pos.y),
            style = Stroke(width = 3f)
        )
    }

    // J. Crimson Laser Barriers
    for (laser in level.lasers) {
        val active = isLaserActive(laser, time)
        val warning = isLaserWarning(laser, time)
        val p1 = Offset(laser.start.x, laser.start.y)
        val p2 = Offset(laser.end.x, laser.end.y)

        if (active) {
            drawLine(
                color = LaserRed.copy(alpha = 0.38f),
                start = p1,
                end = p2,
                strokeWidth = 15f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = LaserRed,
                start = p1,
                end = p2,
                strokeWidth = 6f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = LaserCore,
                start = p1,
                end = p2,
                strokeWidth = 2.2f,
                cap = StrokeCap.Round
            )
        } else if (warning) {
            val blink = if (((time * 18f).toInt() % 2) == 0) 0.85f else 0.25f
            drawLine(
                color = LaserWarnAmber.copy(alpha = blink),
                start = p1,
                end = p2,
                strokeWidth = 2.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            )
        }

        for (pod in listOf(p1, p2)) {
            drawCircle(color = Color(0xFF324259), radius = 9f, center = pod)
            drawCircle(
                color = if (active) LaserRed else if (warning) LaserWarnAmber else Color(0xFF607491),
                radius = 4.5f,
                center = pod
            )
        }
    }

    // K. Patrol Drones
    for (drone in level.drones) {
        drawLine(
            color = Color(0xFF2B3F5E),
            start = Offset(drone.start.x, drone.start.y),
            end = Offset(drone.end.x, drone.end.y),
            strokeWidth = 4f,
            cap = StrokeCap.Round
        )
        val pos = snapshot.dronePositions[drone.id] ?: drone.start
        val cx = pos.x
        val cy = pos.y
        val r = drone.radius
        drawCircle(
            color = Color.Black.copy(alpha = 0.45f),
            radius = r,
            center = Offset(cx + 5f, cy + 7f)
        )
        drawCircle(
            color = LaserRed.copy(alpha = 0.22f),
            radius = r * 1.45f,
            center = Offset(cx, cy)
        )
        withTransform({
            rotate(degrees = (time * 220f) % 360f, pivot = Offset(cx, cy))
        }) {
            val teeth = 6
            for (t in 0 until teeth) {
                val a = (t * 2.0 * PI / teeth).toFloat()
                drawLine(
                    color = Color(0xFFD5E1F2),
                    start = Offset(cx + cos(a) * (r * 0.55f), cy + sin(a) * (r * 0.55f)),
                    end = Offset(cx + cos(a) * (r * 1.15f), cy + sin(a) * (r * 1.15f)),
                    strokeWidth = 4f,
                    cap = StrokeCap.Round
                )
            }
        }
        drawCircle(color = Color(0xFF1A2538), radius = r * 0.78f, center = Offset(cx, cy))
        drawCircle(color = LaserRed, radius = r * 0.38f, center = Offset(cx, cy))
    }

    // L. Plasma Turrets & Bolts
    for (turret in level.turrets) {
        val tx = turret.pos.x
        val ty = turret.pos.y
        val angleDeg = Math.toDegrees(atan2(turret.dirY.toDouble(), turret.dirX.toDouble())).toFloat()
        drawCircle(
            color = Color.Black.copy(alpha = 0.45f),
            radius = 17f,
            center = Offset(tx + 5f, ty + 7f)
        )
        withTransform({
            rotate(degrees = angleDeg, pivot = Offset(tx, ty))
        }) {
            drawRoundRect(
                color = Color(0xFF475E7E),
                topLeft = Offset(tx, ty - 6f),
                size = Size(24f, 12f),
                cornerRadius = CornerRadius(3f, 3f)
            )
            drawCircle(
                color = LaserRed,
                radius = 4f,
                center = Offset(tx + 22f, ty)
            )
        }
        drawCircle(color = Color(0xFF283954), radius = 16f, center = Offset(tx, ty))
        drawCircle(color = LaserRed, radius = 16f, center = Offset(tx, ty), style = Stroke(width = 2.5f))
        drawCircle(color = LaserRed.copy(alpha = 0.8f), radius = 6f, center = Offset(tx, ty))
    }

    for (bolt in snapshot.bolts) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(LaserCore, LaserRed, Color.Transparent),
                center = Offset(bolt.x, bolt.y),
                radius = bolt.radius * 2.2f
            ),
            radius = bolt.radius * 2.2f,
            center = Offset(bolt.x, bolt.y)
        )
        drawCircle(color = Color.White, radius = bolt.radius * 0.55f, center = Offset(bolt.x, bolt.y))
    }

    // M. Collectible Energy Orbs
    for (orb in level.orbs) {
        if (orb.id in snapshot.collectedOrbIds) continue
        val bob = sin(time * 4.2f + orb.id) * 3.5f
        val ox = orb.pos.x
        val oy = orb.pos.y + bob
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(OrbGlow, OrbGold.copy(alpha = 0.45f), Color.Transparent),
                center = Offset(ox, oy),
                radius = 19f
            ),
            radius = 19f,
            center = Offset(ox, oy)
        )
        drawCircle(color = OrbGold, radius = 8.5f, center = Offset(ox, oy))
        drawCircle(color = Color.White.copy(alpha = 0.9f), radius = 3.5f, center = Offset(ox - 2f, oy - 2f))
    }

    // N. Expanding Shockwaves
    for (sw in snapshot.shockwaves) {
        val alpha = (1f - sw.progress).coerceIn(0f, 1f)
        drawCircle(
            color = sw.color.copy(alpha = alpha * 0.78f),
            radius = 12f + sw.maxRadius * sw.progress,
            center = Offset(sw.x, sw.y),
            style = Stroke(width = 3.5f * alpha + 1f)
        )
    }

    // O. Subtle Glossy Motion Slipstream (clean silver sheen, no neon glow)
    val trail = snapshot.trail
    if (snapshot.phase == GamePhase.PLAYING && trail.size > 1) {
        for (i in trail.indices) {
            val sample = trail[i]
            val ratio = (i + 1).toFloat() / trail.size.toFloat()
            drawCircle(
                color = Color(0xFFE6EFFA).copy(alpha = ratio * 0.13f),
                radius = GameEngine.BALL_RADIUS * ratio * 0.52f,
                center = Offset(sample.x, sample.y - sample.z * 0.35f)
            )
        }
    }

    // P. Sculpted 3D Glossy Metallic-Lacquer Sphere (no internal glow — pure 3D clearcoat shine!)
    if (snapshot.phase != GamePhase.DESTROYED) {
        val offTrackScale = if (snapshot.isOffTrack) 0.87f else 1f
        val scaleFactor = when (snapshot.phase) {
            GamePhase.FALLING -> (1f - snapshot.fallProgress * 0.65f).coerceAtLeast(0.32f)
            GamePhase.COMPLETED -> (1f - snapshot.warpPullProgress * 0.82f).coerceAtLeast(0.15f)
            else -> (1f + snapshot.ballZ * 0.0045f) * offTrackScale
        }
        val radius = GameEngine.BALL_RADIUS * scaleFactor
        val bx = snapshot.ballX
        val by = snapshot.ballY - snapshot.ballZ * 0.45f

        // 1. Grounded 3D Contact Shadow + Soft Ambient Shadow
        if (snapshot.phase == GamePhase.PLAYING) {
            val shadowAlpha = (0.62f - snapshot.ballZ * 0.004f).coerceIn(0.16f, 0.62f)
            val shadowR = GameEngine.BALL_RADIUS * offTrackScale * (1.12f + snapshot.ballZ * 0.003f)
            val shadowOffX = if (snapshot.isOffTrack) 4.0f else 6.5f
            val shadowOffY = if (snapshot.isOffTrack) 5.5f else 9.0f
            val sx = bx + shadowOffX + snapshot.ballZ * 0.16f
            val sy = snapshot.ballY + shadowOffY + snapshot.ballZ * 0.20f

            // Wide soft ambient drop shadow
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = shadowAlpha * 0.72f), Color.Transparent),
                    center = Offset(sx, sy),
                    radius = shadowR * 1.45f
                ),
                topLeft = Offset(sx - shadowR * 1.38f, sy - shadowR * 1.05f),
                size = Size(shadowR * 2.76f, shadowR * 2.10f)
            )
            // Tight dark contact occlusion right underneath sphere base
            if (snapshot.ballZ < 14f) {
                val contactAlpha = ((1f - snapshot.ballZ / 14f) * 0.62f).coerceIn(0f, 0.62f)
                drawOval(
                    color = Color.Black.copy(alpha = contactAlpha),
                    topLeft = Offset(bx - radius * 0.78f + 2f, snapshot.ballY + radius * 0.25f),
                    size = Size(radius * 1.68f, radius * 0.88f)
                )
            }
        }

        val invulnBlink = snapshot.invulnerableSec > 0f && (((time * 18f).toInt() % 2) == 0)
        val sphereClip = Path().apply {
            addOval(Rect(bx - radius, by - radius, bx + radius, by + radius))
        }

        clipPath(sphereClip) {
            // 2. Deep 3D Physically Shaded Metallic-Ceramic Sphere Body (top-left key light -> deep core shadow)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to Color(0xFFFAFDFF),
                        0.16f to Color(0xFFD5E2F0),
                        0.38f to Color(0xFF7B95B0),
                        0.62f to Color(0xFF2C3E56),
                        0.84f to Color(0xFF101927),
                        1.00f to Color(0xFF060B12)
                    ),
                    center = Offset(bx - radius * 0.34f, by - radius * 0.36f),
                    radius = radius * 1.48f
                ),
                radius = radius,
                center = Offset(bx, by)
            )

            // 3. Subtle Lower-Right Hemisphere Bounce Reflection (makes the 3D sphere pop like real polished chrome/glass!)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to Color.Transparent,
                        0.68f to Color.Transparent,
                        0.90f to Color(0xFF9EC0DF).copy(alpha = 0.28f),
                        1.00f to Color(0xFFDCEEFF).copy(alpha = 0.42f)
                    ),
                    center = Offset(bx - radius * 0.28f, by - radius * 0.30f),
                    radius = radius * 1.24f
                ),
                radius = radius,
                center = Offset(bx, by)
            )

            // 4. True 3D Rolling Surface Contours (machined glossy bands & metallic dimples rotating on a 3D hemisphere!)
            val rx = snapshot.rollPhaseX
            val ry = snapshot.rollPhaseY
            // Project 3D meridian seam curve across front hemisphere
            val sinRx = sin(rx)
            val cosRx = cos(rx)
            val sinRy = sin(ry)
            val cosRy = cos(ry)

            // Subtle machined brushed-steel equator/meridian ring that visibly rolls in 3D
            val seamPath = Path()
            var seamStarted = false
            val steps = 20
            for (s in 0..steps) {
                val t = (s.toFloat() / steps) * (2f * PI.toFloat())
                // Point on unit sphere equator rotated by (rx, ry)
                val x0 = cos(t)
                val y0 = sin(t)
                val z0 = 0f
                // Rotate around Y by rx
                val x1 = x0 * cosRx + z0 * sinRx
                val y1 = y0
                val z1 = -x0 * sinRx + z0 * cosRx
                // Rotate around X by ry
                val x2 = x1
                val y2 = y1 * cosRy - z1 * sinRy
                val z2 = y1 * sinRy + z1 * cosRy
                if (z2 > -0.05f) {
                    val px = bx + x2 * radius * 0.98f
                    val py = by + y2 * radius * 0.98f
                    if (!seamStarted) {
                        seamPath.moveTo(px, py)
                        seamStarted = true
                    } else {
                        seamPath.lineTo(px, py)
                    }
                } else {
                    seamStarted = false
                }
            }
            drawPath(
                path = seamPath,
                color = Color(0xFF0A111C).copy(alpha = 0.42f),
                style = Stroke(width = (radius * 0.11f).coerceIn(1.2f, 2.4f), cap = StrokeCap.Round)
            )
            drawPath(
                path = seamPath,
                color = Color.White.copy(alpha = 0.24f),
                style = Stroke(width = (radius * 0.045f).coerceIn(0.6f, 1.1f), cap = StrokeCap.Round)
            )

            // Subtle 3D rolling glossy polished studs on opposite poles so rolling direction is always unmistakable
            for (poleSign in listOf(-1f, 1f)) {
                val px1 = poleSign * sinRx
                val py1 = 0f
                val pz1 = poleSign * cosRx
                val px2 = px1
                val py2 = py1 * cosRy - pz1 * sinRy
                val pz2 = py1 * sinRy + pz1 * cosRy
                if (pz2 > 0.12f) {
                    val sx = bx + px2 * radius * 0.88f
                    val sy = by + py2 * radius * 0.88f
                    val spotR = radius * (0.14f + 0.10f * pz2)
                    drawCircle(
                        color = Color(0xFF0B131F).copy(alpha = 0.45f * pz2),
                        radius = spotR,
                        center = Offset(sx + 0.8f, sy + 1.0f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFEAF3FC).copy(alpha = 0.65f * pz2),
                                Color(0xFF475F7A).copy(alpha = 0.55f * pz2)
                            ),
                            center = Offset(sx - spotR * 0.3f, sy - spotR * 0.3f),
                            radius = spotR * 1.2f
                        ),
                        radius = spotR * 0.84f,
                        center = Offset(sx, sy)
                    )
                }
            }

            // 5. Wet Clearcoat Studio Reflection Crescent (mirror-gloss curved lacquer sheen!)
            withTransform({
                rotate(degrees = -36f, pivot = Offset(bx - radius * 0.28f, by - radius * 0.34f))
            }) {
                drawOval(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.82f),
                            Color(0xFFEAF6FF).copy(alpha = 0.34f),
                            Color.Transparent
                        ),
                        start = Offset(bx - radius * 0.68f, by - radius * 0.72f),
                        end = Offset(bx + radius * 0.12f, by - radius * 0.02f)
                    ),
                    topLeft = Offset(bx - radius * 0.72f, by - radius * 0.66f),
                    size = Size(radius * 0.92f, radius * 0.56f)
                )
            }

            // 6. Razor-Sharp Glossy Specular Highlight Hotspot + Secondary Glint
            withTransform({
                rotate(degrees = -34f, pivot = Offset(bx - radius * 0.36f, by - radius * 0.39f))
            }) {
                drawOval(
                    color = Color.White.copy(alpha = 0.96f),
                    topLeft = Offset(bx - radius * 0.56f, by - radius * 0.51f),
                    size = Size(radius * 0.42f, radius * 0.23f)
                )
            }
            // Tiny crisp secondary reflection bead
            drawCircle(
                color = Color.White.copy(alpha = 0.84f),
                radius = radius * 0.08f,
                center = Offset(bx - radius * 0.12f, by - radius * 0.58f)
            )
            // Subtle opposite rim clearcoat bounce glint (bottom-right glossy catchlight)
            withTransform({
                rotate(degrees = -38f, pivot = Offset(bx + radius * 0.40f, by + radius * 0.42f))
            }) {
                drawOval(
                    color = Color(0xFFD9EEFF).copy(alpha = 0.42f),
                    topLeft = Offset(bx + radius * 0.24f, by + radius * 0.36f),
                    size = Size(radius * 0.34f, radius * 0.12f)
                )
            }
        }

        // 7. Crisp Glossy Outer Bevel & Inner Fresnel Rim (ultra-clean silhouette on all 4 seasons)
        drawCircle(
            color = Color.White.copy(alpha = if (invulnBlink) 0.75f else 0.28f),
            radius = radius - 0.7f,
            center = Offset(bx, by),
            style = Stroke(width = 1.2f)
        )
        drawCircle(
            color = Color(0xFF09101C).copy(alpha = 0.78f),
            radius = radius,
            center = Offset(bx, by),
            style = Stroke(width = 1.1f)
        )

        // 8. Live Sparkling Clearcoat Glint (subtle star-shine twinkling on the specular peak as the sphere rolls!)
        val shimmer = 0.45f + 0.55f * (0.5f + 0.5f * sin(time * 4.8f + snapshot.rollPhaseX * 1.4f + snapshot.rollPhaseY * 1.4f))
        val glintX = bx - radius * 0.37f
        val glintY = by - radius * 0.40f
        val glintArm = radius * (0.28f + 0.16f * shimmer)
        val glintDiag = glintArm * 0.55f
        val glintColor = Color.White.copy(alpha = 0.72f * shimmer)
        drawLine(
            color = glintColor,
            start = Offset(glintX - glintArm, glintY),
            end = Offset(glintX + glintArm, glintY),
            strokeWidth = 1.5f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = glintColor,
            start = Offset(glintX, glintY - glintArm),
            end = Offset(glintX, glintY + glintArm),
            strokeWidth = 1.5f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White.copy(alpha = 0.42f * shimmer),
            start = Offset(glintX - glintDiag, glintY - glintDiag),
            end = Offset(glintX + glintDiag, glintY + glintDiag),
            strokeWidth = 1.0f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White.copy(alpha = 0.42f * shimmer),
            start = Offset(glintX - glintDiag, glintY + glintDiag),
            end = Offset(glintX + glintDiag, glintY - glintDiag),
            strokeWidth = 1.0f,
            cap = StrokeCap.Round
        )
    }

    // Q. Sparks & Explosion Particles
    for (p in snapshot.particles) {
        val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
        drawCircle(
            color = p.color.copy(alpha = alpha),
            radius = p.radius * (0.4f + 0.6f * alpha),
            center = Offset(p.x, p.y)
        )
    }
}
