package com.example.game

object SectorCatalog {

    val sectors: List<SectorLevel> by lazy {
        listOf(
            sector01DockingBay(),
            sector02AbyssWalk(),
            sector03LaserGrid(),
            sector04SecurityVault()
        ).map { orientBottomToTop(it) }
    }

    /**
     * Rotates a horizontal left-to-right sector 90 degrees counter-clockwise
     * (x, y) -> (y, maxX - x) so every sector naturally progresses from bottom to top.
     */
    private fun orientBottomToTop(level: SectorLevel): SectorLevel {
        val maxX = level.decks.maxOfOrNull { it.right } ?: 1050f
        fun rotVec(v: Vec2) = Vec2(v.y, maxX - v.x)
        fun rotDir(dx: Float, dy: Float): Pair<Float, Float> = dy to -dx
        fun rotDeck(r: DeckRect) = DeckRect(
            left = r.top,
            top = maxX - r.right,
            right = r.bottom,
            bottom = maxX - r.left
        )
        fun rotWall(r: WallRect) = WallRect(
            left = r.top,
            top = maxX - r.right,
            right = r.bottom,
            bottom = maxX - r.left
        )

        return level.copy(
            spawn = rotVec(level.spawn),
            exitPos = rotVec(level.exitPos),
            decks = level.decks.map { rotDeck(it) },
            walls = level.walls.map { rotWall(it) },
            bumpers = level.bumpers.map { it.copy(pos = rotVec(it.pos)) },
            boosts = level.boosts.map { b ->
                val (ndx, ndy) = rotDir(b.dirX, b.dirY)
                b.copy(rect = rotDeck(b.rect), dirX = ndx, dirY = ndy)
            },
            jumpPads = level.jumpPads.map { jp ->
                val (avx, avy) = rotDir(jp.assistVx, jp.assistVy)
                jp.copy(pos = rotVec(jp.pos), assistVx = avx, assistVy = avy)
            },
            lasers = level.lasers.map { l ->
                l.copy(start = rotVec(l.start), end = rotVec(l.end))
            },
            switches = level.switches.map { s ->
                s.copy(pos = rotVec(s.pos))
            },
            doors = level.doors.map { d ->
                val (sdx, sdy) = rotDir(d.slideOffset.x, d.slideOffset.y)
                d.copy(closedRect = rotWall(d.closedRect), slideOffset = Vec2(sdx, sdy))
            },
            drones = level.drones.map { dr ->
                dr.copy(start = rotVec(dr.start), end = rotVec(dr.end))
            },
            turrets = level.turrets.map { t ->
                val (tdx, tdy) = rotDir(t.dirX, t.dirY)
                t.copy(pos = rotVec(t.pos), dirX = tdx, dirY = tdy)
            },
            checkpoints = level.checkpoints.map { cp ->
                cp.copy(pos = rotVec(cp.pos))
            },
            orbs = level.orbs.map { o ->
                o.copy(pos = rotVec(o.pos))
            },
            reentryRamps = level.reentryRamps.map { r ->
                val (rdx, rdy) = rotDir(r.dirX, r.dirY)
                r.copy(rect = rotDeck(r.rect), dirX = rdx, dirY = rdy)
            }
        )
    }

    fun getSector(number: Int): SectorLevel =
        sectors.firstOrNull { it.number == number } ?: sectors.first()

    // Helper: create a wall border frame around a rectangle with optional gaps
    private fun hWall(left: Float, right: Float, y: Float, thick: Float = 18f) =
        WallRect(left, y - thick / 2f, right, y + thick / 2f)

    private fun vWall(x: Float, top: Float, bottom: Float, thick: Float = 18f) =
        WallRect(x - thick / 2f, top, x + thick / 2f, bottom)

    // -------------------------------------------------------------------------
    // CHAPTER 1 — STAGE 01: SPRING GROVE — Lush blooming spring forest
    // -------------------------------------------------------------------------
    private fun sector01DockingBay(): SectorLevel = SectorLevel(
        number = 1,
        name = "SPRING GROVE",
        subtitle = "Season 1 • Blooming spring forest & calibration bridges",
        biome = SectorBiome.FOREST_SPRING,
        goldParMs = 17_000L,
        silverParMs = 28_000L,
        hazardTags = listOf(HazardTag.BUMPERS),
        spawn = Vec2(100f, 100f),
        exitPos = Vec2(820f, 520f),
        decks = listOf(
            DeckRect(0f, 0f, 600f, 200f),
            DeckRect(420f, 180f, 600f, 440f),
            DeckRect(240f, 340f, 920f, 620f)
        ),
        walls = listOf(
            // Top corridor bounds
            hWall(0f, 600f, 0f),
            vWall(0f, 0f, 200f),
            hWall(0f, 420f, 200f),
            vWall(600f, 0f, 340f),
            // Middle descent left wall
            vWall(420f, 200f, 340f),
            // Lower arena bounds
            hWall(240f, 420f, 340f),
            hWall(600f, 920f, 340f),
            vWall(240f, 340f, 620f),
            hWall(240f, 920f, 620f),
            vWall(920f, 340f, 620f),
            // Interior divider for flow
            WallRect(650f, 440f, 690f, 620f)
        ),
        bumpers = listOf(
            BumperNode(Vec2(320f, 100f), radius = 20f, impulse = 320f),
            BumperNode(Vec2(510f, 480f), radius = 22f, impulse = 340f)
        ),
        boosts = listOf(
            BoostPad(DeckRect(160f, 68f, 250f, 132f), dirX = 1f, dirY = 0f, strength = 680f)
        ),
        checkpoints = listOf(
            CheckpointPad("cp1", Vec2(510f, 280f))
        ),
        orbs = listOf(
            OrbPoint(1, Vec2(210f, 100f)),
            OrbPoint(2, Vec2(460f, 95f)),
            OrbPoint(3, Vec2(510f, 360f)),
            OrbPoint(4, Vec2(340f, 480f)),
            OrbPoint(5, Vec2(750f, 405f))
        )
    )

    // -------------------------------------------------------------------------
    // CHAPTER 1 — STAGE 02: AUTUMN CANOPY — Golden & crimson fall rainforest
    // -------------------------------------------------------------------------
    private fun sector02AbyssWalk(): SectorLevel = SectorLevel(
        number = 2,
        name = "AUTUMN CANOPY",
        subtitle = "Season 1 • Golden amber & crimson autumn catwalks",
        biome = SectorBiome.FOREST_AUTUMN,
        goldParMs = 21_000L,
        silverParMs = 34_000L,
        hazardTags = listOf(HazardTag.ABYSS),
        spawn = Vec2(95f, 120f),
        exitPos = Vec2(940f, 520f),
        decks = listOf(
            // Start platform
            DeckRect(0f, 30f, 200f, 210f),
            // Bridge 1 (horizontal)
            DeckRect(190f, 80f, 540f, 168f),
            // Mid platform 1
            DeckRect(520f, 30f, 700f, 220f),
            // Vertical bridge down
            DeckRect(566f, 210f, 654f, 460f),
            // Lower left turnaround platform
            DeckRect(300f, 440f, 700f, 580f),
            // Narrow final bridge right
            DeckRect(690f, 476f, 870f, 564f),
            // Exit platform
            DeckRect(850f, 430f, 1030f, 610f)
        ),
        walls = listOf(
            // Guard walls only on outer corners to help bank turns
            hWall(0f, 200f, 30f),
            vWall(0f, 30f, 210f),
            vWall(700f, 30f, 220f),
            hWall(520f, 700f, 30f),
            vWall(300f, 440f, 580f),
            hWall(300f, 700f, 580f),
            vWall(1030f, 430f, 610f)
        ),
        boosts = listOf(
            BoostPad(DeckRect(715f, 495f, 825f, 545f), dirX = 1f, dirY = 0f, strength = 620f)
        ),
        checkpoints = listOf(
            CheckpointPad("cp1", Vec2(610f, 125f)),
            CheckpointPad("cp2", Vec2(590f, 510f))
        ),
        orbs = listOf(
            OrbPoint(1, Vec2(310f, 124f)),
            OrbPoint(2, Vec2(440f, 124f)),
            OrbPoint(3, Vec2(610f, 325f)),
            OrbPoint(4, Vec2(380f, 510f)),
            OrbPoint(5, Vec2(460f, 510f)),
            OrbPoint(6, Vec2(780f, 520f))
        ),
        reentryRamps = listOf(
            // Start platform south access ramp
            ReentryRamp(DeckRect(62f, 198f, 138f, 248f), dirX = 0f, dirY = -1f),
            // Bridge 1 north & south access ramps
            ReentryRamp(DeckRect(322f, 38f, 398f, 90f), dirX = 0f, dirY = 1f),
            ReentryRamp(DeckRect(332f, 158f, 408f, 210f), dirX = 0f, dirY = -1f),
            // Vertical bridge west & east access ramps
            ReentryRamp(DeckRect(524f, 296f, 576f, 372f), dirX = 1f, dirY = 0f),
            ReentryRamp(DeckRect(644f, 296f, 696f, 372f), dirX = -1f, dirY = 0f),
            // Lower turnaround north access ramp
            ReentryRamp(DeckRect(376f, 398f, 454f, 450f), dirX = 0f, dirY = 1f),
            // Final bridge south access ramp
            ReentryRamp(DeckRect(742f, 554f, 816f, 604f), dirX = 0f, dirY = -1f),
            // Exit platform north access ramp
            ReentryRamp(DeckRect(898f, 388f, 972f, 440f), dirX = 0f, dirY = 1f)
        )
    )

    // -------------------------------------------------------------------------
    // CHAPTER 1 — STAGE 03: WINTER FROST — Snow-covered 3D forest & laser grid
    // -------------------------------------------------------------------------
    private fun sector03LaserGrid(): SectorLevel = SectorLevel(
        number = 3,
        name = "WINTER FROST",
        subtitle = "Season 1 • Snow-capped 3D pines & timed laser corridors",
        biome = SectorBiome.FOREST_WINTER,
        goldParMs = 24_000L,
        silverParMs = 38_000L,
        hazardTags = listOf(HazardTag.LASERS),
        spawn = Vec2(90f, 110f),
        exitPos = Vec2(960f, 490f),
        decks = listOf(
            DeckRect(0f, 20f, 1040f, 200f),
            DeckRect(840f, 180f, 1040f, 400f),
            DeckRect(220f, 380f, 1040f, 580f)
        ),
        walls = listOf(
            hWall(0f, 1040f, 20f),
            vWall(0f, 20f, 200f),
            hWall(0f, 840f, 200f),
            vWall(1040f, 20f, 580f),
            vWall(840f, 200f, 380f),
            hWall(220f, 840f, 380f),
            vWall(220f, 380f, 580f),
            hWall(220f, 1040f, 580f),
            // Safe cover blocks inside bottom hall
            WallRect(520f, 380f, 560f, 460f),
            WallRect(680f, 500f, 720f, 580f)
        ),
        lasers = listOf(
            LaserGate("l1", Vec2(280f, 30f), Vec2(280f, 190f), periodSec = 2.8f, onDurationSec = 1.25f, phaseOffsetSec = 0f),
            LaserGate("l2", Vec2(490f, 30f), Vec2(490f, 190f), periodSec = 2.8f, onDurationSec = 1.25f, phaseOffsetSec = 1.1f),
            LaserGate("l3", Vec2(700f, 30f), Vec2(700f, 190f), periodSec = 2.8f, onDurationSec = 1.25f, phaseOffsetSec = 2.1f),
            LaserGate("l4", Vec2(850f, 290f), Vec2(1030f, 290f), periodSec = 3.0f, onDurationSec = 1.3f, phaseOffsetSec = 0.5f),
            LaserGate("l5", Vec2(420f, 390f), Vec2(420f, 570f), periodSec = 2.6f, onDurationSec = 1.2f, phaseOffsetSec = 0.8f),
            LaserGate("l6", Vec2(790f, 390f), Vec2(790f, 570f), periodSec = 2.6f, onDurationSec = 1.2f, phaseOffsetSec = 1.9f)
        ),
        checkpoints = listOf(
            CheckpointPad("cp1", Vec2(940f, 110f)),
            CheckpointPad("cp2", Vec2(320f, 480f))
        ),
        orbs = listOf(
            OrbPoint(1, Vec2(385f, 110f)),
            OrbPoint(2, Vec2(595f, 110f)),
            OrbPoint(3, Vec2(940f, 230f)),
            OrbPoint(4, Vec2(620f, 480f)),
            OrbPoint(5, Vec2(280f, 480f)),
            OrbPoint(6, Vec2(870f, 480f))
        )
    )

    // -------------------------------------------------------------------------
    // CHAPTER 1 — STAGE 04: WILDFIRE RIDGE — Burning forest & blast vaults
    // -------------------------------------------------------------------------
    private fun sector04SecurityVault(): SectorLevel = SectorLevel(
        number = 4,
        name = "WILDFIRE RIDGE",
        subtitle = "Season 1 • Blazing timberland & ember security vaults",
        biome = SectorBiome.FOREST_WILDFIRE,
        goldParMs = 28_000L,
        silverParMs = 44_000L,
        hazardTags = listOf(HazardTag.GATES, HazardTag.LASERS),
        spawn = Vec2(95f, 310f),
        exitPos = Vec2(940f, 310f),
        decks = listOf(
            // Central entrance & hub
            DeckRect(0f, 220f, 420f, 400f),
            // Upper wing to Switch A
            DeckRect(240f, 40f, 760f, 240f),
            // Lower wing to Switch B
            DeckRect(240f, 380f, 760f, 580f),
            // Locked vault exit corridor
            DeckRect(400f, 220f, 1020f, 400f)
        ),
        walls = listOf(
            // Outer perimeter
            vWall(0f, 220f, 400f),
            hWall(0f, 240f, 220f),
            hWall(0f, 240f, 400f),
            vWall(240f, 40f, 220f),
            hWall(240f, 760f, 40f),
            vWall(760f, 40f, 220f),
            vWall(240f, 400f, 580f),
            hWall(240f, 760f, 580f),
            vWall(760f, 400f, 580f),
            hWall(760f, 1020f, 220f),
            hWall(760f, 1020f, 400f),
            vWall(1020f, 220f, 400f),
            // Internal bulkheads separating hub and wings
            hWall(410f, 760f, 220f),
            hWall(410f, 760f, 400f)
        ),
        switches = listOf(
            SwitchPad("sw_a", Vec2(680f, 130f), label = "A"),
            SwitchPad("sw_b", Vec2(680f, 490f), label = "B")
        ),
        doors = listOf(
            SecurityDoor(
                id = "door_a",
                switchId = "sw_a",
                closedRect = WallRect(540f, 228f, 572f, 392f),
                slideOffset = Vec2(0f, -150f)
            ),
            SecurityDoor(
                id = "door_b",
                switchId = "sw_b",
                closedRect = WallRect(740f, 228f, 772f, 392f),
                slideOffset = Vec2(0f, 150f)
            )
        ),
        lasers = listOf(
            LaserGate("l1", Vec2(460f, 50f), Vec2(460f, 210f), periodSec = 2.8f, onDurationSec = 1.25f, phaseOffsetSec = 0f),
            LaserGate("l2", Vec2(460f, 410f), Vec2(460f, 570f), periodSec = 2.8f, onDurationSec = 1.25f, phaseOffsetSec = 1.4f)
        ),
        bumpers = listOf(
            BumperNode(Vec2(570f, 130f), radius = 18f, impulse = 330f),
            BumperNode(Vec2(570f, 490f), radius = 18f, impulse = 330f)
        ),
        checkpoints = listOf(
            CheckpointPad("cp1", Vec2(330f, 310f))
        ),
        orbs = listOf(
            OrbPoint(1, Vec2(330f, 130f)),
            OrbPoint(2, Vec2(620f, 95f)),
            OrbPoint(3, Vec2(330f, 490f)),
            OrbPoint(4, Vec2(620f, 525f)),
            OrbPoint(5, Vec2(655f, 310f)),
            OrbPoint(6, Vec2(855f, 310f))
        )
    )
}
