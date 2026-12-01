package dev.spawnkit.gameplay

import dev.spawnkit.graphics.Graphics2D
import dev.spawnkit.runtime.EntityHandle
import dev.spawnkit.runtime.World

internal data class WorldPose(
    val x: Double,
    val y: Double,
    val scaleX: Double,
    val scaleY: Double,
)

/** Simulation composes translation and scale. The render transform can also rotate objects. */
internal fun Graphics2D.worldPose(
    world: World,
    entity: EntityHandle?,
): WorldPose {
    var x = 0.0
    var y = 0.0
    var scaleX = 1.0
    var scaleY = 1.0
    var current = entity
    while (current != null) {
        world.get(current, transform)?.let {
            x = it.x + it.scaleX * x
            y = it.y + it.scaleY * y
            scaleX *= it.scaleX
            scaleY *= it.scaleY
        }
        current = world.parent(current)
    }
    return WorldPose(x, y, scaleX, scaleY)
}

internal fun Graphics2D.translate(
    world: World,
    entity: EntityHandle,
    dx: Double,
    dy: Double,
) {
    if (dx == 0.0 && dy == 0.0) return
    val at = world.get(entity, transform) ?: return
    val (_, _, scaleX, scaleY) = worldPose(world, world.parent(entity))
    if (scaleX == 0.0 || scaleY == 0.0) return
    world.set(entity, transform, at.copy(x = at.x + dx / scaleX, y = at.y + dy / scaleY))
}
