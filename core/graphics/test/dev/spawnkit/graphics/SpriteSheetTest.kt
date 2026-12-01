package dev.spawnkit.graphics

import dev.spawnkit.runtime.RuntimeBuilder
import kotlin.test.Test
import kotlin.test.assertEquals

class SpriteSheetTest {
    private val builder = RuntimeBuilder()
    private val graphics = Graphics2D(builder)
    private val runtime = builder.build()

    private fun worldWith(sprite: Sprite2D) =
        runtime.createWorld().also {
            val entity = it.spawn()
            it.set(entity, graphics.transform, Transform2D())
            it.set(entity, graphics.sprite, sprite)
        }

    @Test
    fun aSpriteWithoutSheetFieldsCapturesAsBefore() {
        // Recorded before the sheet fields existed: saves and state hashes of old sprites must not change.
        assertEquals(PRE_SHEET_HASH, worldWith(Sprite2D(asset = "img-1", width = 1.0, height = 1.0)).stateHash())
        val world = worldWith(Sprite2D(asset = "img-1", width = 1.0, height = 1.0))
        val restored = runtime.restore(world.snapshot())
        assertEquals(Sprite2D(asset = "img-1"), restored.get(restored.entities(graphics.sprite).single(), graphics.sprite))
    }

    @Test
    fun sheetFieldsRoundTripThroughTheCodec() {
        val sprite = Sprite2D("img-1", columns = 4, rows = 4, frame = 2, row = 1, flipX = true, repeat = true)
        val world = worldWith(sprite)
        val restored = runtime.restore(world.snapshot())
        assertEquals(sprite, restored.get(restored.entities(graphics.sprite).single(), graphics.sprite))
        assertEquals(world.stateHash(), restored.stateHash())
    }

    @Test
    fun framesAndRowsOutsideTheSheetWrap() {
        val item = graphics.renderList(worldWith(Sprite2D("img-1", columns = 4, rows = 4, frame = 9, row = 6))).items.single()
        item as DrawItem.Sprite
        assertEquals(1L, item.frame)
        assertEquals(2L, item.row)
        val plain = graphics.renderList(worldWith(Sprite2D("img-1", frame = 5, row = 3))).items.single() as DrawItem.Sprite
        assertEquals(0L, plain.frame)
        assertEquals(0L, plain.row)
    }

    private companion object {
        const val PRE_SHEET_HASH = 4554392322366257799L
    }
}
