package dev.spawnkit.gameplay

import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.Editor
import dev.spawnkit.editing.OperationResult
import dev.spawnkit.editing.SceneWorld
import dev.spawnkit.editing.buildSceneWorld
import dev.spawnkit.runtime.EntityHandle
import dev.spawnkit.runtime.InputFrame
import kotlin.test.assertIs

abstract class PlayHarness {
    protected val engine = StandardEngine()
    private val editor = Editor(engine.runtime, programs = engine.programs)
    private val scene =
        editor.project.scenes
            .first()
            .id

    protected fun add(
        name: String,
        x: Double,
        y: Double,
        width: Double = 1.0,
        height: Double = 1.0,
        extra: List<ComponentDoc> = emptyList(),
        rules: List<Rule> = emptyList(),
    ): String {
        val components =
            listOf(
                ComponentDoc("graphics:transform", mapOf("x" to x, "y" to y)),
                ComponentDoc("graphics:shape", mapOf("width" to width, "height" to height)),
                ComponentDoc("gameplay:tag", mapOf("tag" to name.lowercase())),
            ) + extra
        val id =
            assertIs<OperationResult.Applied>(
                editor.apply(EditOperation.AddObject(scene, name, components = components)),
            ).createdIds.single()
        if (rules.isNotEmpty()) editor.apply(EditOperation.SetRules(scene, id, RuleBlocks.compile(rules)))
        return id
    }

    protected fun body(vararg values: Pair<String, Any>) = ComponentDoc("gameplay:body", mapOf(*values))

    protected val solid = ComponentDoc("gameplay:solid")

    protected fun motion(
        vx: Double,
        vy: Double = 0.0,
    ) = ComponentDoc("gameplay:motion", mapOf("vx" to vx, "vy" to vy))

    /** A wide floor whose top edge is at y = 4.5. */
    protected fun ground() = add("Ground", 0.0, 5.0, width = 40.0, extra = listOf(solid))

    protected fun play(): SceneWorld = buildSceneWorld(engine.runtime, engine.playProject(editor.project), scene, engine.programs)

    protected fun SceneWorld.tick(times: Int = 1) = apply { repeat(times) { world.step() } }

    protected fun SceneWorld.the(tag: String): EntityHandle = engine.gameplay.tagged(world, tag).single()

    protected fun SceneWorld.x(tag: String): Double = world.get(the(tag), engine.graphics.transform)!!.x

    protected fun SceneWorld.y(tag: String): Double = world.get(the(tag), engine.graphics.transform)!!.y

    protected fun SceneWorld.body(tag: String): Body = world.get(the(tag), engine.gameplay.body)!!

    protected fun SceneWorld.hold(vararg actions: String) =
        apply {
            world.submitInput(InputFrame(down = actions.mapTo(mutableSetOf(), engine.actions::getValue)))
        }
}
