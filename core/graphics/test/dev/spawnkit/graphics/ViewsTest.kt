package dev.spawnkit.graphics

import dev.spawnkit.runtime.RuntimeBuilder
import kotlin.test.Test
import kotlin.test.assertEquals

class ViewsTest {
    private val builder = RuntimeBuilder()
    private val graphics = Graphics2D(builder)
    private val runtime = builder.build()
    private val world = runtime.createWorld()

    private fun camera(
        x: Double,
        mode: String,
    ) = world.spawn().also {
        world.set(it, graphics.transform, Transform2D(x = x))
        world.set(it, graphics.camera, Camera2D(view = mode))
    }

    private fun box(
        x: Double = 0.0,
        y: Double = 0.0,
        depth: Double = 1.0,
        height: Double = 1.0,
        layer: Long = 0,
    ) = world.spawn().also {
        world.set(it, graphics.transform, Transform2D(x = x, y = y, depth = depth))
        world.set(it, graphics.shape, Shape2D(height = height, layer = layer))
    }

    @Test
    fun oldTransformsAndCamerasCaptureAsBefore() {
        // Recorded on pre-C21 code: a default Transform2D and Camera2D must keep this hash. Never re-record it.
        camera(10.0, "flat")
        assertEquals(-5201722810160606632L, world.stateHash())
    }

    @Test
    fun parallaxOffsetsByDepthAndPassesToChildren() {
        camera(10.0, "flat")
        val near = box()
        val middle = box(depth = 0.5)
        val fixed = box(depth = 0.0)
        val child = box(x = 1.0)
        world.setParent(child, middle)
        val frame = graphics.renderList(world)
        val x = frame.items.associate { it.entity to it.transform.tx }

        assertEquals(0.0, x[near])
        assertEquals(5.0, x[middle])
        assertEquals(10.0, x[fixed])
        assertEquals(6.0, x[child])
        assertEquals(1.0, frame.worldTransform(child).tx)
        assertEquals(
            11.0,
            frame
                .forCamera(CameraView(centerX = 20.0))
                .items
                .single { it.entity == child }
                .transform.tx,
        )
    }

    @Test
    fun depthViewDrawsLowerObjectsInFront() {
        camera(0.0, "depth")
        val hero = box(y = 2.0)
        val tree = box(y = 1.0, height = 2.0)
        val sameFootAsHero = box(y = 1.5, height = 2.0)

        assertEquals(listOf(tree, hero, sameFootAsHero), graphics.renderList(world).items.map { it.entity })
    }

    @Test
    fun depthNeverCrossesLayers() {
        camera(0.0, "depth")
        val character = box(y = -2.0)
        val floor = box(y = 200.0, layer = -1)

        assertEquals(listOf(floor, character), graphics.renderList(world).items.map { it.entity })
    }

    @Test
    fun isometricMapsTheGroundToADiamond() {
        val view = ViewTransform(CameraView(mode = ViewMode.Isometric), 0.0, 0.0, 1.0)

        assertEquals(0.0 to 0.0, view.worldToScreen.apply(0.0, 0.0))
        assertEquals(1.0 to 0.5, view.worldToScreen.apply(1.0, 0.0))
        assertEquals(0.0 to 1.0, view.worldToScreen.apply(1.0, 1.0))
        assertEquals(-1.0 to 0.5, view.worldToScreen.apply(0.0, 1.0))
    }

    @Test
    fun isometricToWorldInvertsWorldToScreen() {
        val view = ViewTransform(CameraView(3.0, -4.0, 1.5, ViewMode.Isometric), 1024.0, 512.0, 48.0)
        for ((x, y) in listOf(0.0 to 0.0, 1.0 to -1.0, 3.0 to -4.0, -3.2 to 4.1, 0.0 to 3.0)) {
            val (screenX, screenY) = view.worldToScreen.apply(x, y)
            val (actualX, actualY) = view.toWorld(screenX, screenY)
            assertEquals(x, actualX, 1e-9)
            assertEquals(y, actualY, 1e-9)
        }
    }

    @Test
    fun theCamerasLabelsKeepTheirPlaceAndSizeInIsometricView() {
        val camera = camera(10.0, "isometric")
        world.set(camera, graphics.transform, Transform2D(x = 10.0, y = 4.0))
        val score = world.spawn()
        world.set(score, graphics.transform, Transform2D(x = -2.5, y = -4.0))
        world.set(score, graphics.text, Text2D("Score: 0", size = 0.6))
        world.setParent(score, camera)
        val tree = box(x = 12.0, y = 6.0)
        val frame = graphics.renderList(world)
        val view = ViewTransform(checkNotNull(frame.camera), 400.0, 300.0, 10.0)
        val screen = view.worldToScreen * frame.items.single { it.entity == score }.transform

        assertEquals(175.0, screen.tx, 1e-9, "the label keeps its offset across from the camera")
        assertEquals(110.0, screen.ty, 1e-9, "the label keeps its offset down from the camera")
        assertEquals(Affine2D(10.0, 0.0, 0.0, 10.0, screen.tx, screen.ty), screen, "drawn upright at its own size")

        val (x, y) = view.toWorld(176.0, 111.0)
        assertEquals(score, frame.hitTest(x, y), "tapped where it is drawn")
        val (worldX, worldY) = frame.toWorld(view, 176.0, 111.0)
        assertEquals(7.6, worldX, 1e-9, "a tap on the label lands on the label in the world")
        assertEquals(0.1, worldY, 1e-9)
        val (treeX, treeY) = view.worldToScreen.apply(12.0, 6.0)
        val (groundX, groundY) = frame.toWorld(view, treeX, treeY)
        assertEquals(tree, frame.hitTest(groundX, groundY), "the ground is still tapped through the projection")
        assertEquals(12.0, groundX, 1e-9)
        assertEquals(6.0, groundY, 1e-9)
    }

    @Test
    fun uprightSpritesStandOnTheirFootPoint() {
        camera(0.0, "isometric")
        val tree = world.spawn()
        world.set(tree, graphics.transform, Transform2D(x = 2.0, y = 3.0))
        world.set(tree, graphics.sprite, Sprite2D(height = 2.0))
        val frame = graphics.renderList(world)
        val view = ViewTransform(checkNotNull(frame.camera), 0.0, 0.0, 1.0)
        val screen = view.worldToScreen * frame.items.single().transform

        assertEquals(view.worldToScreen.apply(2.0, 4.0), screen.apply(0.0, 1.0))
        assertEquals(-2.0 to 1.0, screen.apply(0.0, -1.0))
        assertEquals(1.0, screen.a)
        assertEquals(1.0, screen.d)
    }
}
