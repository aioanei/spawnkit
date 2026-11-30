package dev.spawnkit.gameplay

import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.Editor
import dev.spawnkit.editing.OperationResult
import dev.spawnkit.editing.buildSceneWorld
import dev.spawnkit.program.Expr
import dev.spawnkit.program.Handler
import dev.spawnkit.program.IntegerValue
import dev.spawnkit.program.SourceRef
import dev.spawnkit.program.Stmt
import dev.spawnkit.program.Trigger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Sprite sheet fields are rule properties like any other (`sprite_frame`). */
class SpriteSheetRulesTest {
    @Test
    fun rulesCanSetTheFrame() {
        val engine = StandardEngine()
        val editor = Editor(engine.runtime, programs = engine.programs)
        val scene =
            editor.project.scenes
                .first()
                .id
        val ref = SourceRef("frame", "Set frame")
        val rule =
            Handler(
                Trigger.EveryTick,
                listOf(Stmt.SetProperty(Expr.Self(ref), "sprite_frame", Expr.Literal(IntegerValue(3), ref), ref)),
                ref,
            )
        val id =
            assertIs<OperationResult.Applied>(
                editor.apply(
                    EditOperation.AddObject(
                        scene,
                        "Hero",
                        components =
                            listOf(
                                ComponentDoc("graphics:transform"),
                                ComponentDoc("graphics:sprite", mapOf("columns" to 4L)),
                                ComponentDoc("gameplay:tag", mapOf("tag" to "hero")),
                            ),
                    ),
                ),
            ).createdIds.single()
        editor.apply(EditOperation.SetRules(scene, id, listOf(rule)))
        val play = buildSceneWorld(engine.runtime, engine.playProject(editor.project), scene, engine.programs)
        play.world.step()
        val hero = engine.gameplay.tagged(play.world, "hero").single()
        assertEquals(3L, play.world.get(hero, engine.graphics.sprite)!!.frame)
    }
}
