package dev.spawnkit.gameplay.kit

import dev.spawnkit.editing.Editor
import dev.spawnkit.editing.ObjectDoc
import dev.spawnkit.editing.OperationResult
import dev.spawnkit.editing.SceneWorld
import dev.spawnkit.editing.buildSceneWorld
import dev.spawnkit.gameplay.StandardActions
import dev.spawnkit.gameplay.StandardEngine
import dev.spawnkit.runtime.EntityHandle
import dev.spawnkit.runtime.InputFrame
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Kit pieces (C20): one `add_kit_piece` step brings a piece's picture, components, rules, camera and label. */
class PixelKitTest {
    private val engine = StandardEngine()
    private var editor = Editor(engine.runtime, programs = engine.programs)
    private val scene =
        editor.project.scenes
            .first()
            .id

    /** Places [piece] through the catalog entry, as the builder and agents do. */
    private fun put(
        piece: String,
        x: Double = 0.0,
        y: Double = 0.0,
    ): OperationResult =
        editor.apply(
            engine.operations.build(
                "add_kit_piece",
                mapOf("scene" to scene, "piece" to piece, "x" to x, "y" to y),
                editor.catalogContext(),
            ),
        )

    private fun objects(): List<ObjectDoc> = editor.project.scene(scene)!!.objects

    private fun tagged(tag: String): List<ObjectDoc> = objects().filter { it.component("gameplay:tag")?.values?.get("tag") == tag }

    private fun play(): SceneWorld = buildSceneWorld(engine.runtime, engine.playProject(editor.project), scene, engine.programs)

    private fun SceneWorld.the(tag: String): EntityHandle = engine.gameplay.tagged(world, tag).single()

    private fun SceneWorld.x(tag: String): Double = world.get(the(tag), engine.graphics.transform)!!.x

    private fun SceneWorld.y(tag: String): Double = world.get(the(tag), engine.graphics.transform)!!.y

    private fun SceneWorld.row(tag: String): Long = world.get(the(tag), engine.graphics.sprite)!!.row

    private fun SceneWorld.hold(
        action: String?,
        ticks: Int,
    ) = apply {
        repeat(ticks) {
            world.submitInput(InputFrame(down = setOfNotNull(action?.let { engine.actions.getValue(it) })))
            world.step()
        }
    }

    private fun assertNear(
        expected: Double,
        actual: Double,
        message: String,
    ) = assertTrue(abs(expected - actual) < 1e-6, "$message: expected $expected, was $actual")

    @Test
    fun theSideHeroAnimatesWhileWalking() {
        put("hero-side", 0.0, 0.0)
        put("grass-ground", 0.0, 1.0)
        val play = play().hold(StandardActions.RIGHT, 15)

        assertEquals(SheetRows.SIDE_WALK.toLong(), play.row("player"))
        assertTrue(play.x("player") > 0.0)
    }

    @Test
    fun theTopDownHeroFacesWhereItWalks() {
        put("hero-top")
        val play = play().hold(StandardActions.UP, 15)

        assertEquals(SheetRows.TOP_UP.toLong(), play.row("player"))
    }

    @Test
    fun aSlimePatrolsWithoutFallingOffItsPlatform() {
        put("grass-ground", 0.0, 1.0)
        put("slime")
        val play = play().hold(null, 85)

        assertNear(0.0, play.y("enemy"), "the slime stays on the grass")
        assertTrue(play.world.get(play.the("enemy"), engine.gameplay.body)!!.vx < 0.0)
    }

    @Test
    fun theHeroPushesACrate() {
        put("grass-ground", 0.0, 1.0)
        put("hero-side", -1.0, 0.0)
        put("crate")
        val play = play().hold(StandardActions.RIGHT, 20)
        val crate = objects().single { it.name == "Crate" }
        val entity = checkNotNull(play.entity(crate.id))

        assertTrue(play.world.get(entity, engine.graphics.transform)!!.x > 1.0)
    }

    @Test
    fun noTopDownPieceFalls() {
        for (piece in PixelKit.pieces.filter { it.view != KitView.Side }) {
            editor = Editor(engine.runtime, programs = engine.programs)
            put(piece.id)
            for (body in objects().mapNotNull { it.component("gameplay:body") }) {
                assertEquals(0.0, body.values["gravity"], "${piece.id} (${piece.view}) has a Body without gravity")
            }
        }
    }

    @Test
    fun aTopDownRoomKeepsItsCrateAndSlimeInPlaceAndTheHeroPushesTheCrate() {
        put("grass-floor")
        put("hero-top", -2.0, 0.0)
        put("crate-top", 0.0, 0.0)
        put("slime-top", -2.0, 3.0)
        val play = play()
        val crate = checkNotNull(play.entity(objects().single { it.name == "Top-down crate" }.id))

        fun crateAt() = play.world.get(crate, engine.graphics.transform)!!

        play.hold(null, 120)
        assertNear(0.0, crateAt().y, "the crate stays where it was put")
        assertNear(0.0, crateAt().x, "the crate stays where it was put")
        assertNear(3.0, play.y("enemy"), "the slime patrols across without falling")
        assertTrue(play.x("enemy") > -2.0, "the slime patrols, was at ${play.x("enemy")}")

        play.hold(StandardActions.RIGHT, 60)
        assertTrue(crateAt().x > 1.0, "walking into the crate pushes it, was at ${crateAt().x}")
        assertNear(0.0, crateAt().y, "the pushed crate stays on its row")
        assertNear(crateAt().x - 1.0, play.x("player"), "the hero stops at the crate's edge")
    }

    @Test
    fun everyPieceApplies() {
        assertEquals(
            PixelKit.pieces.size,
            PixelKit.pieces
                .map { it.id }
                .toSet()
                .size,
            "piece ids are unique",
        )
        for (piece in PixelKit.pieces) {
            editor = Editor(engine.runtime, programs = engine.programs)
            assertIs<OperationResult.Applied>(put(piece.id, 1.0, 2.0), piece.id)
            assertEquals("Add ${piece.name}", editor.undoLabel, piece.id)
            assertEquals(emptyMap(), play().diagnostics, "${piece.id}: its rules have no problems")
            if (objects().none { it.component("graphics:sprite") != null }) {
                // Only music is heard and not seen (#147).
                assertTrue(objects().single().component("gameplay:music") != null, "${piece.id}: has a picture or music")
                assertTrue(piece.width > 0 && piece.height > 0, "${piece.id}: has a size")
                continue
            }
            val sprite =
                objects().first { it.component("graphics:sprite") != null }.component("graphics:sprite")!!.values
            assertEquals(true, sprite["pixelated"], "${piece.id}: pixelated")
            assertEquals(piece.sheet.columns.toLong(), sprite["columns"], "${piece.id}: columns")
            assertEquals(piece.sheet.rows.toLong(), sprite["rows"], "${piece.id}: rows")
            assertTrue(piece.width > 0 && piece.height > 0, "${piece.id}: has a size")
        }
    }

    @Test
    fun placingASecondCoinReusesItsImage() {
        assertIs<OperationResult.Applied>(put("coin", 1.0, 0.0))
        assertIs<OperationResult.Applied>(put("coin", 2.0, 0.0))

        assertEquals(1, editor.project.images.size)
        assertEquals(2, tagged("coin").size)
    }

    @Test
    fun aCoinInAnEmptySceneBringsAScoreLabel() {
        put("coin")
        val score = tagged("score").single()
        assertEquals("Score: 0", score.component("graphics:text")!!.values["text"])
        assertEquals(100L, score.component("graphics:text")!!.values["layer"], "above scenery")
        assertEquals(0.6, score.component("graphics:text")!!.values["size"])
        assertNotNull(score.component("gameplay:number"))
        assertEquals(mapOf("x" to -2.5, "y" to -4.0), score.component("graphics:transform")!!.values)

        put("coin", 2.0, 0.0)
        assertEquals(1, tagged("score").size, "a second coin adds no label")
    }

    @Test
    fun labelsOfDifferentNumbersStack() {
        put("coin")
        put("heart", 2.0, 0.0)

        val score = tagged("score").single().component("graphics:transform")!!.values
        val lives = tagged("lives").single().component("graphics:transform")!!.values
        assertEquals(mapOf("x" to -2.5, "y" to -4.0), score)
        assertEquals(mapOf("x" to -2.5, "y" to -3.3), lives, "Lives sits below Score")
        assertEquals("Lives: 0", tagged("lives").single().component("graphics:text")!!.values["text"])
    }

    @Test
    fun theScoreLabelGoesInsideTheCamera() {
        put("hero-side")
        put("coin", 2.0, 0.0)

        val camera = objects().single { it.component("graphics:camera") != null }
        val score = tagged("score").single()
        assertEquals(camera.id, score.parent)
        assertEquals(mapOf("x" to -2.5, "y" to -4.0), score.component("graphics:transform")!!.values)
    }

    @Test
    fun oneUndoRemovesEverythingAPiecePlaced() {
        val blank = editor.project
        assertIs<OperationResult.Applied>(put("coin", 3.0, 0.0))
        assertEquals(2, objects().size, "the coin and its Score label")
        assertTrue(editor.undo())
        assertEquals(blank, editor.project, "image, coin, Score label and rules are all gone")

        put("coin", 3.0, 0.0)
        val before = editor.project

        assertIs<OperationResult.Applied>(put("hero-side"))
        assertEquals(1 + 3, objects().size, "hero and camera join the coin and its label")
        assertTrue(editor.undo())

        assertEquals(before, editor.project)
        assertIs<OperationResult.Applied>(put("hero-side"), "placing it again uses fresh IDs past the ones undo retired")
    }

    @Test
    fun theSideHeroLandsWalksAndJumps() {
        put("hero-side", 0.0, 0.0)
        put("grass-ground", 0.0, 2.0)
        val camera = objects().single { it.component("graphics:camera") != null }
        assertEquals(mapOf("across" to true, "down" to false), camera.component("gameplay:follow")!!.values)

        val play = play().hold(null, 120)
        assertNear(1.0, play.y("player"), "the hero stands on the ground's top edge")

        play.hold(StandardActions.RIGHT, 30)
        assertTrue(play.x("player") > 2.0, "holding Right walks right at 5 per second, was ${play.x("player")}")

        play.hold(StandardActions.JUMP, 1).hold(null, 10)
        assertTrue(play.y("player") < 0.0, "Jump rises, was ${play.y("player")}")
    }

    @Test
    fun theTopDownHeroWalksFourWaysAndStopsAtWalls() {
        put("hero-top", 0.0, 0.0)
        put("wall", 2.0, 0.0)
        val camera = objects().single { it.component("graphics:camera") != null }
        assertEquals(mapOf("across" to true, "down" to true), camera.component("gameplay:follow")!!.values)

        val play = play().hold(null, 60)
        assertNear(0.0, play.y("player"), "the top-down hero does not fall")
        play.hold(StandardActions.DOWN, 15)
        assertNear(1.0, play.y("player"), "Down walks down at 4 per second")
        play.hold(StandardActions.UP, 15)
        assertNear(0.0, play.y("player"), "Up walks up")
        play.hold(StandardActions.LEFT, 15)
        assertNear(-1.0, play.x("player"), "Left walks left")
        play.hold(StandardActions.RIGHT, 90)
        assertNear(1.0, play.x("player"), "the wall stops the hero at its left edge")
    }

    @Test
    fun collectingACoinAddsToScore() {
        put("hero-top", 0.0, 0.0)
        put("coin", 2.0, 0.0)

        val play = play().hold(StandardActions.RIGHT, 30)
        val score = play.the("score")
        assertEquals(1L, play.world.get(score, engine.gameplay.number)!!.value)
        assertEquals("Score: 1", play.world.get(score, engine.graphics.text)!!.text)
        assertTrue(engine.gameplay.tagged(play.world, "coin").isEmpty(), "the coin is gone")
    }

    @Test
    fun waterIsAHazardAndTheFlagIsTheGoal() {
        put("water")
        put("flag", 6.0, 0.0)

        assertEquals(listOf("Water"), tagged("hazard").map { it.name }, "water is tagged like spikes")
        assertEquals(listOf("Flag"), tagged("goal").map { it.name })
    }

    @Test
    fun spikesRestartTheScene() {
        put("hero-side", 0.0, 0.0)
        put("spikes", 0.0, 2.0)

        val play = play()
        var requested: String? = null
        repeat(60) {
            play.world.step()
            requested = requested ?: engine.handleRequests(play.world, editor.project, scene)
        }
        assertEquals(scene, requested)
    }

    @Test
    fun aSideHeroThatFallsOffTheLevelStartsTheSceneOver() {
        put("hero-side", 0.0, 0.0)

        val play = play()
        var requested: String? = null
        var ticks = 0
        while (requested == null && ticks < 600) {
            play.world.step()
            requested = engine.handleRequests(play.world, editor.project, scene)
            ticks++
        }
        assertEquals(scene, requested, "falling with no ground under the hero starts the scene over")
        assertTrue(ticks > 30, "the hero falls out of view first, after $ticks moments")
    }

    @Test
    fun aSideHeroOnTheGroundDoesNotStartOver() {
        put("hero-side", 0.0, 0.0)
        put("grass-ground", 0.0, 1.0)

        val play = play()
        repeat(600) { tick ->
            play.hold(StandardActions.JUMP.takeIf { tick % 90 == 60 }, 1)
            assertNull(engine.handleRequests(play.world, editor.project, scene), "standing and jumping restart nothing ($tick)")
        }
    }

    @Test
    fun aChasingGhostReachesTheTopDownHeroAndRestartsTheScene() {
        for (heroX in listOf(-1.1, 0.0, 0.3, 1.7)) {
            editor = Editor(engine.runtime, programs = engine.programs)
            put("hero-top", heroX, 0.0)
            put("ghost", heroX - 3.0, 0.0)

            val play = play()
            var requested: String? = null
            repeat(300) {
                play.world.step()
                requested = requested ?: engine.handleRequests(play.world, editor.project, scene)
            }
            assertEquals(scene, requested, "the ghost reaches the idle hero at x=$heroX")
        }
    }

    @Test
    fun unknownPieceIsRefusedPlainly() {
        val problem = assertFailsWith<IllegalArgumentException> { PixelKit.place(editor.project, scene, "dragon", 0.0, 0.0) }
        assertTrue("dragon" in problem.message.orEmpty(), problem.message)
    }

    @Test
    fun aStaleIdCounterIsRefusedPlainly() {
        put("coin")
        val stale = editor.project.copy(nextId = 2)
        val problem = assertFailsWith<IllegalArgumentException> { PixelKit.place(stale, scene, "gem", 0.0, 0.0) }
        assertTrue("already used" in problem.message.orEmpty(), problem.message)
    }
}
