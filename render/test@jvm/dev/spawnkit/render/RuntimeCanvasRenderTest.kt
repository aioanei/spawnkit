package dev.spawnkit.render

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import dev.spawnkit.graphics.Camera2D
import dev.spawnkit.graphics.Graphics2D
import dev.spawnkit.graphics.Shape2D
import dev.spawnkit.graphics.Sprite2D
import dev.spawnkit.graphics.Text2D
import dev.spawnkit.graphics.Transform2D
import dev.spawnkit.graphics.renderList
import dev.spawnkit.runtime.RuntimeBuilder
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Renders a general-runtime scene offscreen with Skia and checks actual pixels. */
class RuntimeCanvasRenderTest {
    @Test
    fun isometricGroundIsADiamondAndSpritesStayUpright() {
        val builder = RuntimeBuilder()
        val graphics = Graphics2D(builder)
        val world = builder.build().createWorld()
        val camera = world.spawn()
        world.set(camera, graphics.camera, Camera2D(view = "isometric"))
        val ground = world.spawn()
        world.set(ground, graphics.shape, Shape2D(width = 4.0, height = 4.0, color = 0xFF3B8A64, layer = -1))
        val person = world.spawn()
        world.set(person, graphics.sprite, Sprite2D("img-1", pixelated = true))
        val scene =
            ImageComposeScene(width = 320, height = 240, density = Density(1f)) {
                RuntimeCanvas(graphics.renderList(world), Modifier.fillMaxSize(), pixelsPerUnit = 30f, images = mapOf("img-1" to redBlue()))
            }
        val image = scene.render()
        scene.close()
        val bitmap = Bitmap.makeFromImage(image)

        assertEquals(0xFF3B8A64.toInt(), bitmap.getColor(240, 120))
        // The empty canvas is the grayscale base (C19), the same in the editor and in exported players.
        assertEquals(0xFF121212.toInt(), bitmap.getColor(240, 145))
        assertEquals(0xFFFF0000.toInt(), bitmap.getColor(135, 105))
        assertEquals(0xFF0000FF.toInt(), bitmap.getColor(151, 105))
        val out = File("build/screenshots").apply { mkdirs() }.resolve("isometric-canvas.png")
        out.writeBytes(checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
    }

    @Test
    fun runtimeSceneRendersShapesInLayerOrderThroughTheCamera() {
        val builder = RuntimeBuilder()
        val graphics = Graphics2D(builder)
        val world = builder.build().createWorld()
        val camera = world.spawn()
        world.set(camera, graphics.transform, Transform2D(x = 0.0, y = 0.0))
        world.set(camera, graphics.camera, Camera2D(zoom = 1.0))
        val ground = world.spawn()
        world.set(ground, graphics.transform, Transform2D(y = 2.0))
        world.set(ground, graphics.shape, Shape2D(width = 12.0, height = 1.0, color = 0xFF8D6E63))
        val sun = world.spawn()
        world.set(sun, graphics.transform, Transform2D(x = 3.0, y = -2.0))
        world.set(sun, graphics.shape, Shape2D(form = Shape2D.ELLIPSE, width = 1.5, height = 1.5, color = 0xFFFFC107))
        val hero = world.spawn()
        world.set(hero, graphics.transform, Transform2D(x = 0.0, y = 1.5, rotation = 15.0))
        world.set(hero, graphics.shape, Shape2D(width = 1.0, height = 1.0, color = 0xFF2196F3, layer = 1))
        val frame = graphics.renderList(world)

        val scene =
            ImageComposeScene(width = 640, height = 360, density = Density(1f)) {
                RuntimeCanvas(
                    frame,
                    Modifier.fillMaxSize(),
                    pixelsPerUnit = 40f,
                    selection = setOf(hero),
                    style = CanvasStyle(showGrid = true),
                )
            }
        val image = scene.render()
        scene.close()
        val bitmap = Bitmap.makeFromImage(image)
        // World (0, 2) is the ground centre: 320 + 0·40, 180 + 2·40.
        assertEquals(0xFF8D6E63.toInt(), bitmap.getColor(320 - 100, 260))
        // World (0, 1.75) lies inside both the ground and the hero; the hero (layer 1) must be drawn on top.
        assertEquals(0xFF2196F3.toInt(), bitmap.getColor(320, 250))
        // The sun's centre at world (3, -2) → pixel (440, 100).
        assertEquals(0xFFFFC107.toInt(), bitmap.getColor(440, 100))
        val out = File("build/screenshots").apply { mkdirs() }.resolve("runtime-canvas.png")
        out.writeBytes(checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
    }

    /** A 2 × 1 PNG: red on the left, blue on the right, decoded the way players decode project images. */
    private fun redBlue(): androidx.compose.ui.graphics.ImageBitmap {
        val image = java.awt.image.BufferedImage(2, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        image.setRGB(0, 0, 0xFFFF0000.toInt())
        image.setRGB(1, 0, 0xFF0000FF.toInt())
        val bytes =
            java.io
                .ByteArrayOutputStream()
                .also { javax.imageio.ImageIO.write(image, "png", it) }
                .toByteArray()
        return bytes.decodeToImageBitmap()
    }

    private fun spriteColorLeftOfCentre(pixelated: Boolean): Int {
        val builder = RuntimeBuilder()
        val graphics = Graphics2D(builder)
        val world = builder.build().createWorld()
        val picture = world.spawn()
        world.set(picture, graphics.transform, Transform2D())
        world.set(picture, graphics.sprite, Sprite2D("img-1", width = 4.0, height = 2.0, pixelated = pixelated))
        val frame = graphics.renderList(world)
        val scene =
            ImageComposeScene(width = 640, height = 360, density = Density(1f)) {
                RuntimeCanvas(frame, Modifier.fillMaxSize(), pixelsPerUnit = 40f, images = mapOf("img-1" to redBlue()))
            }
        val bitmap = Bitmap.makeFromImage(scene.render())
        scene.close()
        // The sprite spans pixels 240..400 across; its two source pixels meet at x = 320.
        assertEquals(0xFF0000FF.toInt(), bitmap.getColor(395, 180), "the right edge shows the blue pixel")
        return bitmap.getColor(310, 180)
    }

    @Test
    fun spritesDrawProjectImagesAndPixelatedOnesStayCrisp() {
        assertEquals(0xFFFF0000.toInt(), spriteColorLeftOfCentre(pixelated = true), "pixel art keeps its hard edge")
        assertTrue(spriteColorLeftOfCentre(pixelated = false) != 0xFFFF0000.toInt(), "smoothed images blend near the edge")
    }

    /** Renders [sprite] (by default a 2 × 1 red/blue image) at the centre of a 640 × 360 view, 40 pixels per unit. */
    private fun renderSprite(
        sprite: Sprite2D,
        image: androidx.compose.ui.graphics.ImageBitmap = redBlue(),
    ): Bitmap {
        val builder = RuntimeBuilder()
        val graphics = Graphics2D(builder)
        val world = builder.build().createWorld()
        val picture = world.spawn()
        world.set(picture, graphics.transform, Transform2D())
        world.set(picture, graphics.sprite, sprite)
        val frame = graphics.renderList(world)
        val scene =
            ImageComposeScene(width = 640, height = 360, density = Density(1f)) {
                RuntimeCanvas(frame, Modifier.fillMaxSize(), pixelsPerUnit = 40f, images = mapOf("img-1" to image))
            }
        val bitmap = Bitmap.makeFromImage(scene.render())
        scene.close()
        return bitmap
    }

    private val red = 0xFFFF0000.toInt()
    private val blue = 0xFF0000FF.toInt()

    @Test
    fun drawsOnlyTheChosenCell() {
        val bitmap = renderSprite(Sprite2D("img-1", width = 4.0, height = 2.0, pixelated = true, columns = 2, frame = 1))
        assertEquals(blue, bitmap.getColor(250, 180), "the whole sprite shows the right-hand cell")
        assertEquals(blue, bitmap.getColor(390, 180))
    }

    @Test
    fun mirroringFlipsTheCell() {
        val bitmap = renderSprite(Sprite2D("img-1", width = 4.0, height = 2.0, pixelated = true, flipX = true))
        assertEquals(blue, bitmap.getColor(300, 180), "the left half is now blue")
        assertEquals(red, bitmap.getColor(340, 180), "the right half is now red")
    }

    /** A 32 × 16 PNG, one hills-sized cell: red on its left half, blue on its right half. */
    private fun wideCell(): androidx.compose.ui.graphics.ImageBitmap {
        val image = java.awt.image.BufferedImage(32, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        for (x in 0 until 32) for (y in 0 until 16) image.setRGB(x, y, if (x < 16) red else blue)
        val bytes =
            java.io
                .ByteArrayOutputStream()
                .also { javax.imageio.ImageIO.write(image, "png", it) }
                .toByteArray()
        return bytes.decodeToImageBitmap()
    }

    @Test
    fun repeatTilesAtTheCellsPixelSize() {
        // A 32 × 16 cell is 2 × 1 units: a 4 × 1 sprite (pixels 240..400 across) shows two unstretched cells.
        val bitmap = renderSprite(Sprite2D("img-1", width = 4.0, height = 1.0, pixelated = true, repeat = true), wideCell())
        for (tile in 0 until 2) {
            assertEquals(red, bitmap.getColor(240 + tile * 80 + 20, 180), "tile $tile left half")
            assertEquals(blue, bitmap.getColor(240 + tile * 80 + 60, 180), "tile $tile right half")
        }
        // A 3 × 1 sprite (pixels 260..380) cuts its second cell short: only that cell's red half shows.
        val cut = renderSprite(Sprite2D("img-1", width = 3.0, height = 1.0, pixelated = true, repeat = true), wideCell())
        assertEquals(blue, cut.getColor(330, 180), "the first cell is whole")
        assertEquals(red, cut.getColor(370, 180), "the last cell shows only its left part")
        assertTrue(cut.getColor(390, 180) != blue, "nothing is drawn past the sprite")
    }

    @Test
    fun textRendersCentredOnItsObjectInLayerOrder() {
        val builder = RuntimeBuilder()
        val graphics = Graphics2D(builder)
        val world = builder.build().createWorld()
        val label = world.spawn()
        world.set(label, graphics.transform, Transform2D(x = 0.0, y = 0.0))
        world.set(label, graphics.text, Text2D("HHHH", size = 2.0, color = 0xFFFFC107))
        // A higher-layer box covers the right half of the text.
        val cover = world.spawn()
        world.set(cover, graphics.transform, Transform2D(x = 4.0, y = 0.0))
        world.set(cover, graphics.shape, Shape2D(width = 8.0, height = 4.0, color = 0xFF2196F3, layer = 1))
        val frame = graphics.renderList(world)
        val scene =
            ImageComposeScene(width = 640, height = 360, density = Density(1f)) {
                RuntimeCanvas(frame, Modifier.fillMaxSize(), pixelsPerUnit = 40f)
            }
        val image = scene.render()
        scene.close()
        val out = File("build/screenshots").apply { mkdirs() }.resolve("runtime-canvas-text.png")
        out.writeBytes(checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
        val bitmap = Bitmap.makeFromImage(image)

        fun textPixels(xs: IntRange) = xs.sumOf { x -> (0 until 360).count { y -> bitmap.getColor(x, y) == 0xFFFFC107.toInt() } }
        // The text is 2 units (80 px) tall centred at pixel (320, 180); its left half is visible.
        assertTrue(textPixels(200 until 320) > 300, "Text is drawn left of centre (${textPixels(200 until 320)} pixels)")
        assertEquals(0, textPixels(320 until 640), "The higher-layer box covers the right half")
        assertEquals(0, textPixels(0 until 150), "Text stays near its object")
        val rows = (0 until 360).filter { y -> (200 until 320).any { x -> bitmap.getColor(x, y) == 0xFFFFC107.toInt() } }
        assertTrue(
            rows.first() >= 130 && rows.last() <= 230,
            "Text is vertically centred on its object (rows ${rows.first()}..${rows.last()})",
        )
    }

    @Test
    fun aSelectionHaloKeepsTheRingVisibleOnAnyArt() {
        val builder = RuntimeBuilder()
        val graphics = Graphics2D(builder)
        val world = builder.build().createWorld()
        val box = world.spawn()
        world.set(box, graphics.shape, Shape2D(width = 4.0, height = 4.0, color = 0xFF8D6E63))
        val scene =
            ImageComposeScene(width = 640, height = 360, density = Density(1f)) {
                RuntimeCanvas(
                    graphics.renderList(world),
                    Modifier.fillMaxSize(),
                    pixelsPerUnit = 40f,
                    selection = setOf(box),
                    style =
                        CanvasStyle(
                            background =
                                androidx.compose.ui.graphics
                                    .Color(0xFF000080),
                            selectionColor = Grayscale.Ink,
                            selectionHalo = Grayscale.Base,
                            selectionWidthPx = 2f,
                            selectionHaloPx = 2f,
                        ),
                )
            }
        val bitmap = Bitmap.makeFromImage(scene.render())
        scene.close()
        // The box spans x 240..400 at y 180. The ink ring covers 239..241, the halo 2 px more on each side.
        assertEquals(0xFF121212.toInt(), bitmap.getColor(238, 180), "halo outside the edge")
        assertEquals(0xFFF5F5F5.toInt(), bitmap.getColor(239, 180), "ink on the edge")
        assertEquals(0xFFF5F5F5.toInt(), bitmap.getColor(240, 180), "ink on the edge")
        assertEquals(0xFF121212.toInt(), bitmap.getColor(242, 180), "halo inside the edge")
        assertEquals(0xFF8D6E63.toInt(), bitmap.getColor(250, 180), "the art itself")
        assertEquals(0xFF000080.toInt(), bitmap.getColor(230, 180), "the background beyond the halo")
    }
}
