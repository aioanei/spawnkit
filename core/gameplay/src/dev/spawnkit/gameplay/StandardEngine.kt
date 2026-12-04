package dev.spawnkit.gameplay

import dev.spawnkit.editing.EditingOperations
import dev.spawnkit.editing.OperationCatalog
import dev.spawnkit.editing.Project
import dev.spawnkit.editing.instantiateObject
import dev.spawnkit.gameplay.kit.PixelKit
import dev.spawnkit.graphics.Graphics2D
import dev.spawnkit.graphics.Transform2D
import dev.spawnkit.program.ProgramFeature
import dev.spawnkit.program.ProgramHost
import dev.spawnkit.program.ProgramHostBuilder
import dev.spawnkit.program.ProgramInstance
import dev.spawnkit.program.ProgramLimits
import dev.spawnkit.program.TextValue
import dev.spawnkit.runtime.AuthoringInfo
import dev.spawnkit.runtime.EntityHandle
import dev.spawnkit.runtime.InputAction
import dev.spawnkit.runtime.Runtime
import dev.spawnkit.runtime.RuntimeBuilder
import dev.spawnkit.runtime.World

/** IDs of the standard input actions. Hosts map keys, buttons and touch controls onto them. */
public object StandardActions {
    /** Move left. */
    public const val LEFT: String = "input:left"

    /** Move right. */
    public const val RIGHT: String = "input:right"

    /** Move up. */
    public const val UP: String = "input:up"

    /** Move down. */
    public const val DOWN: String = "input:down"

    /** Jump or the main action. */
    public const val JUMP: String = "input:jump"

    /** Every standard action with its friendly name. */
    public val ALL: List<Pair<String, String>> = listOf(LEFT to "Left", RIGHT to "Right", UP to "Up", DOWN to "Down", JUMP to "Jump")
}

/**
 * The packages every SpawnKit game installs: 2D presentation, gameplay, standard input actions and rules. The builder
 * and exported players construct the same engine, so a game behaves identically while editing and after release.
 * Extensions register further packages through the public runtime SDK.
 */
public class StandardEngine(
    seed: Long = DEFAULT_SEED,
    limits: ProgramLimits = ProgramLimits(),
) {
    private val builder = RuntimeBuilder()

    /** Transforms, shapes, sprites, text and cameras. */
    public val graphics: Graphics2D = Graphics2D(builder)

    /** Standard input actions by ID (see [StandardActions]). */
    public val actions: Map<String, InputAction> =
        StandardActions.ALL.associate { (id, name) -> id to builder.action(id, AuthoringInfo(name, category = "Input")) }

    /** Tags, numbers, random numbers, touching and tapping. */
    public val gameplay: Gameplay = Gameplay(builder, graphics, seed, actions)

    /** Everything rules can read, change and call. */
    public val host: ProgramHost = gameplay.bind(ProgramHostBuilder(limits)).inputs(actions.values.toList()).build()

    /** Rules attached to objects. */
    public val programs: ProgramFeature = ProgramFeature(builder, host)

    /** The frozen runtime used for editing, preview, play and export. */
    public val runtime: Runtime = builder.build()

    /**
     * Everything creators and agents can do to a project of this engine: the general editor operations, grouping, rule
     * edits and the pixel kit.
     * The builder's controls and the agent tools both use these entries (ADR-0009).
     */
    public val operations: OperationCatalog =
        EditingOperations.catalog + ObjectOperations.catalog + RuleOperations.catalog + PixelKit.catalog

    /**
     * The scene a "Go to scene" block asked for during the last ticks of [world], or `null`; see [takeRequests]. Spawn
     * requests taken here are dropped, so players that support spawning call [handleRequests] instead.
     */
    public fun takeSceneRequest(world: World): String? = takeRequests(world).scene

    /**
     * What the rules asked for during the last ticks of [world]: a scene change (the last request wins), copies to
     * spawn, purchases, sounds and screen effects, in order. Delivered requests are acknowledged, so each is returned
     * once. With a [watch], requests of objects removed since its previous call for the same world are included, so
     * call it after every tick (and once on a fresh world) to catch an object that asks and removes itself in the same
     * moment. Each caller keeps its own [RequestWatch], so the engine holds no state of any world.
     */
    public fun takeRequests(
        world: World,
        watch: RequestWatch? = null,
    ): EngineRequests {
        val alive = rulesOf(world)
        val removed =
            if (watch != null &&
                watch.world === world
            ) {
                watch.rules.filter { (entity, _) -> !world.isAlive(entity) }
            } else {
                emptyList()
            }
        watch?.remember(world, alive)
        var scene: String? = null
        val spawns = mutableListOf<SpawnRequest>()
        val purchases = mutableListOf<PurchaseRequest>()
        val sounds = mutableListOf<SoundEffect>()
        val screen = mutableListOf<ScreenRequest>()
        val lines = mutableListOf<DialogueLine>()
        var checkpoint: Pair<Double, Double>? = null
        var checkpointBy: EntityHandle? = null
        for ((entity, instance) in removed + alive) {
            val pending = instance.pendingEffects
            if (pending.isEmpty()) continue
            for (effect in pending) {
                val payload = (effect.payload as? TextValue)?.value ?: continue
                when (effect.effect) {
                    RuleBlocks.GO_TO_SCENE -> {
                        scene = payload
                    }

                    RuleBlocks.SPAWN -> {
                        SpawnRequest.parse(payload)?.let(spawns::add)
                    }

                    RuleBlocks.PURCHASE -> {
                        runCatching { PurchaseRequest.action(payload) }.getOrNull()?.let {
                            purchases +=
                                PurchaseRequest(it, entity)
                        }
                    }

                    RuleBlocks.SOUND -> {
                        SoundEffect.decode(payload)?.let(sounds::add)
                    }

                    RuleBlocks.SAY -> {
                        DialogueLine.decode(payload)?.let(lines::add)
                    }

                    RuleBlocks.CHECKPOINT -> {
                        val (x, y) = payload.split('\n').map { it.toDoubleOrNull() } + listOf(null, null)
                        if (x != null && y != null) {
                            checkpoint = x to y
                            checkpointBy = entity
                        }
                    }

                    RuleBlocks.SCREEN -> {
                        ScreenRequest.parse(payload, entity)?.let(screen::add)
                    }
                }
            }
            instance.acknowledgeEffects(pending.last().id)
        }
        return EngineRequests(scene, spawns, purchases, sounds, screen, lines, checkpoint, checkpointBy)
    }

    private fun rulesOf(world: World): List<Pair<EntityHandle, ProgramInstance>> =
        world.entities(programs.behavior).mapNotNull { entity -> world.get(entity, programs.behavior)?.let { entity to it } }

    /** Where [entity] is in [world], with the moves and scales of the objects it is inside; for bursts (#134). */
    public fun position(
        world: World,
        entity: EntityHandle,
    ): Pair<Double, Double> = graphics.worldPose(world, entity).let { it.x to it.y }

    /** Puts [entity] of [world] at world point ([x], [y]), whatever groups it is inside; for Play from here (#135). */
    public fun moveTo(
        world: World,
        entity: EntityHandle,
        x: Double,
        y: Double,
    ) {
        val at = graphics.worldPose(world, entity)
        graphics.translate(world, entity, x - at.x, y - at.y)
    }

    /**
     * The song players loop while [world] plays (#147): the Music of the first object that has it, or `null` for none.
     * Removing that object, or going to a scene without one, stops the music.
     */
    public fun music(world: World): Music? = world.entities(gameplay.music).firstNotNullOfOrNull { world.get(it, gameplay.music) }

    /** Objects of [world] that are safe after a hit (see [Health]), which players show blinking. */
    public fun safeAfterHit(world: World): List<EntityHandle> =
        world.entities(gameplay.health).filter { world.get(it, gameplay.health)?.safe == true }

    /** [project] as it is played: objects marked Template are left out until a rule spawns a copy. */
    public fun playProject(project: Project): Project = project.withoutTemplates()

    /**
     * Makes the copy [request] asks for in [world], from the authored object of scene [sceneId] in [project] with that
     * tag (a template first). The copy runs its own rules. Returns it, or `null` when no object has the tag or the
     * complete copy would exceed [MAX_OBJECTS] objects.
     */
    public fun spawn(
        world: World,
        project: Project,
        sceneId: String,
        request: SpawnRequest,
    ): EntityHandle? {
        val scene = project.scene(sceneId) ?: return null
        val tag = request.tag.trim().lowercase()
        val source =
            scene.objects
                .filter { it.tagName() == tag }
                .sortedBy { !it.isTemplate() }
                .firstOrNull() ?: return null
        if (world.entityCount + scene.subtree(source.id).size > MAX_OBJECTS) return null
        val copy = instantiateObject(runtime, world, project, sceneId, source.id, programs)?.entity(source.id) ?: return null
        world.remove(copy, gameplay.template)
        val at = world.get(copy, graphics.transform) ?: Transform2D()
        world.set(copy, graphics.transform, at.copy(x = request.x, y = request.y))
        if (request.vx != 0.0 || request.vy != 0.0) world.set(copy, gameplay.motion, Motion(request.vx, request.vy))
        return copy
    }

    /**
     * What players do after each tick of [world], playing scene [sceneId] of [project]: makes the requested copies,
     * passes test purchases to [purchase] (players ask the player to confirm, then call [grant]), sounds to [sound] and
     * screen effects to [screen], and returns the scene a rule asked for, or `null`. Pass the session's [watch] (see
     * [takeRequests]) so objects that ask and remove themselves in the same moment still count.
     */
    public fun handleRequests(
        world: World,
        project: Project,
        sceneId: String,
        purchase: (PurchaseRequest) -> Unit = {},
        sound: (SoundEffect) -> Unit = {},
        screen: (ScreenRequest) -> Unit = {},
        say: (DialogueLine) -> Unit = {},
        checkpoint: (at: Pair<Double, Double>, by: EntityHandle) -> Unit = { _, _ -> },
        watch: RequestWatch? = null,
    ): String? {
        val requests = takeRequests(world, watch)
        requests.lines.forEach(say)
        requests.checkpoint?.let { at -> requests.checkpointBy?.let { checkpoint(at, it) } }
        requests.spawns.forEach { spawn(world, project, sceneId, it) }
        // Watch the new copies from their first moment too: a bullet that hits, plays a sound and goes in its first tick.
        if (requests.spawns.isNotEmpty()) watch?.remember(world, rulesOf(world))
        requests.purchases.forEach(purchase)
        requests.sounds.forEach(sound)
        requests.screen.forEach(screen)
        return requests.scene
    }

    /**
     * Grants a confirmed test purchase (C12): adds its amount to the number of its target in [world], the object that
     * asked or the first object with the tag. Nothing happens when the target has no number.
     */
    public fun grant(
        world: World,
        request: PurchaseRequest,
    ) {
        val target =
            when (val chosen = request.action.target) {
                Target.Self -> request.entity.takeIf { world.isAlive(it) }
                is Target.Tagged -> gameplay.tagged(world, chosen.tag).firstOrNull()
            } ?: return
        val number = world.get(target, gameplay.number) ?: return
        world.set(target, gameplay.number, number.copy(value = number.value + request.action.amount))
    }

    /**
     * Carries game-wide values from [from] to [to] when the game changes scene. Every kept number in [from] is recorded
     * in [memory] by tag (the first object with a tag wins, ignoring case and spaces); then every kept number in [to]
     * whose tag is in [memory] takes that value. [memory] lives for the whole play, so a value survives a scene that
     * has no object for it.
     */
    public fun carryKeptNumbers(
        from: World,
        to: World,
        memory: MutableMap<String, Long>,
    ) {
        val seen = mutableSetOf<String>()
        for (entity in from.entities(gameplay.number)) {
            val number = from.get(entity, gameplay.number)?.takeIf { it.keep } ?: continue
            val key = keptKey(from, entity) ?: continue
            if (seen.add(key)) memory[key] = number.value
        }
        for (entity in to.entities(gameplay.number)) {
            val number = to.get(entity, gameplay.number)?.takeIf { it.keep } ?: continue
            val value = keptKey(to, entity)?.let(memory::get) ?: continue
            to.set(entity, gameplay.number, number.copy(value = value))
        }
    }

    private fun keptKey(
        world: World,
        entity: EntityHandle,
    ): String? =
        world
            .get(entity, gameplay.tag)
            ?.name
            ?.trim()
            ?.lowercase()
            ?.takeIf { it.isNotEmpty() }

    /** Engine defaults. */
    public companion object {
        /** Seed used when a game does not choose one. */
        public const val DEFAULT_SEED: Long = 1L

        /** Most objects a play world holds; spawning stops there, so a runaway spawner cannot exhaust memory. */
        public const val MAX_OBJECTS: Int = 2_000
    }
}

/**
 * The rules of one world as [StandardEngine.takeRequests] last saw them, so the requests of objects removed since (a
 * collected coin that plays a sound and goes) are still delivered: removing an object drops its rules. A play session
 * keeps one; it follows whichever world it is passed with and forgets the previous one.
 */
public class RequestWatch {
    internal var world: World? = null
        private set
    internal var rules: List<Pair<EntityHandle, ProgramInstance>> = emptyList()
        private set

    internal fun remember(
        world: World,
        rules: List<Pair<EntityHandle, ProgramInstance>>,
    ) {
        this.world = world
        this.rules = rules
    }
}
