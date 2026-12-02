package dev.spawnkit.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.spawnkit.editing.Project
import dev.spawnkit.editing.SceneWorld
import dev.spawnkit.editing.buildSceneWorld
import dev.spawnkit.gameplay.DialogueLine
import dev.spawnkit.gameplay.PurchaseRequest
import dev.spawnkit.gameplay.StandardActions
import dev.spawnkit.gameplay.StandardEngine
import dev.spawnkit.runtime.InputAction
import dev.spawnkit.runtime.InputFrame
import dev.spawnkit.runtime.Pointer
import dev.spawnkit.runtime.World

/**
 * A running play session: an isolated world built from a scene, plus the input the player is giving it. Keyboard
 * keys, on-screen controls and pointers are combined into one [InputFrame] per tick. The builder's Play mode and
 * exported players share this class, so a released game behaves exactly as it did while it was being made.
 *
 * After each tick, [afterTick] asks [sceneRequest] whether a rule asked for another scene ("Go to scene") and then
 * switches to a fresh world from [buildScene]. Create sessions with [StandardEngine.playSession].
 */
class PlaySession(
    scene: SceneWorld,
    private val actions: Map<String, InputAction>,
    startSceneId: String? = null,
    private val sceneRequest: (world: World, sceneId: String?) -> String? = { _, _ -> null },
    private val buildScene: (String) -> SceneWorld? = { null },
    private val onSceneChange: (from: World, to: World) -> Unit = { _, _ -> },
    private val grant: (World, PurchaseRequest) -> Unit = { _, _ -> },
    /** Sounds and screen effects the rules asked for (#134); players play and draw them over the game. */
    val effects: PlayEffects = PlayEffects(),
    /** Moves the player of a fresh world to a saved checkpoint (#136). */
    private val startAt: (World, Pair<Double, Double>) -> Unit = { _, _ -> },
) {
    /** The line a "Say" block is showing (#136), or `null`; play waits while one shows. */
    var line by mutableStateOf<DialogueLine?>(null)
        private set

    private val lines = ArrayDeque<DialogueLine>()
    private val checkpoints = mutableMapOf<String, Pair<Double, Double>>()

    /** Shows [line], or queues it behind the line showing. */
    fun say(line: DialogueLine) {
        if (this.line == null) {
            this.line = line
        } else if (lines.size < MAX_LINES) {
            lines.addLast(line)
        }
    }

    /** Closes the line showing and shows the next one, if any. */
    fun nextLine() {
        line = lines.removeFirstOrNull()
    }

    /** Remembers [at] as where the player starts when the scene being played starts again (#136). */
    fun saveCheckpoint(at: Pair<Double, Double>) {
        sceneId?.let { checkpoints[it] = at }
    }

    /** A test purchase waiting for the player to buy or cancel (C12); play is paused meanwhile. */
    var pendingPurchase by mutableStateOf<PurchaseRequest?>(null)
        private set

    /** Asks the player to confirm [request], unless another purchase is already waiting. */
    fun offer(request: PurchaseRequest) {
        if (pendingPurchase != null) return
        pendingPurchase = request
    }

    /** Ends the waiting purchase: grants it in the current world when [buy], then play continues. */
    fun completePurchase(buy: Boolean): PurchaseRequest? {
        val request = pendingPurchase ?: return null
        if (buy) grant(scene.world, request)
        pendingPurchase = null
        return request.takeIf { buy }
    }

    /** The world being played; replaced when the game goes to another scene. */
    var scene by mutableStateOf(scene)
        private set

    /** ID of the scene being played, when known. */
    var sceneId by mutableStateOf(startSceneId)
        private set

    /** A plain-language problem with the last scene change, or `null`. */
    var message by mutableStateOf<String?>(null)
        private set

    /** Incremented after every presented frame so the play surface redraws. */
    var frame by mutableLongStateOf(0L)

    /** How many times the game changed scene, including restarts of the same scene. */
    var sceneChanges by mutableIntStateOf(0)
        private set

    /** Whether a full-screen ad is showing (C12); play is paused meanwhile. */
    var adShowing by mutableStateOf(false)

    /**
     * Whether the play loop holds the game still: while a full-screen ad shows or a test purchase waits. Each reason
     * clears on its own, so closing the ad never resumes the game under a purchase question, or the other way round.
     */
    val paused: Boolean get() = adShowing || pendingPurchase != null || line != null

    private val held = mutableMapOf<String, MutableSet<String>>()
    private val pointers = LinkedHashMap<Int, Pointer>()
    private val unsubmitted = mutableSetOf<Int>()
    private val releaseAfterSubmit = mutableSetOf<Int>()

    /** Starts holding action [actionId] from [source] (for example "keyboard" or "touch"). */
    fun press(
        actionId: String,
        source: String,
    ) {
        // Jump closes a line being said instead of jumping.
        if (line != null && actionId == StandardActions.JUMP) {
            nextLine()
            return
        }
        if (actionId in actions) held.getOrPut(actionId) { mutableSetOf() } += source
    }

    /** Stops holding action [actionId] from [source]; the action stays held while another source holds it. */
    fun release(
        actionId: String,
        source: String,
    ) {
        held[actionId]?.let {
            it -= source
            if (it.isEmpty()) held -= actionId
        }
    }

    /** A pointer went down at world position ([x], [y]). */
    fun pointerDown(
        id: Int,
        x: Double,
        y: Double,
    ) {
        pointers[id] = Pointer(id, x, y, pressed = true)
        unsubmitted += id
        releaseAfterSubmit -= id
    }

    /** A pressed pointer moved to world position ([x], [y]). */
    fun pointerMoved(
        id: Int,
        x: Double,
        y: Double,
    ) {
        if (id in pointers) pointers[id] = Pointer(id, x, y, pressed = true)
    }

    /** A pointer was lifted. A press no tick has seen yet is still delivered once, so quick taps are never lost. */
    fun pointerUp(id: Int) {
        if (id in unsubmitted) releaseAfterSubmit += id else pointers -= id
    }

    /**
     * Acts on a "Go to scene" request from the tick that just ran: the game continues in a fresh world of that scene.
     * Pointers pressed on the old scene are dropped, so a held finger does not tap the new scene.
     */
    fun afterTick() {
        effects.advance()
        val requested = sceneRequest(scene.world, sceneId) ?: return
        val next = buildScene(requested)
        if (next == null) {
            message = "A rule asked for a scene that no longer exists."
            return
        }
        onSceneChange(scene.world, next.world)
        effects.clearVisuals()
        // A checkpoint lasts while the game stays in its scene: starting it again starts there; leaving forgets it.
        if (requested == sceneId) checkpoints[requested]?.let { startAt(next.world, it) } else checkpoints.clear()
        lines.clear()
        line = null
        scene = next
        sceneId = requested
        sceneChanges++
        message = null
        pointers.clear()
        unsubmitted.clear()
        releaseAfterSubmit.clear()
    }

    /** The input for the next tick. */
    fun nextInput(): InputFrame {
        val frame = InputFrame(down = held.keys.mapNotNull(actions::get).toSet(), pointers = pointers.values.toList())
        unsubmitted.clear()
        releaseAfterSubmit.forEach { pointers -= it }
        releaseAfterSubmit.clear()
        return frame
    }
}

/**
 * A play session of [project] starting at scene [sceneId], which follows "Go to scene" blocks to fresh worlds of the
 * same project snapshot, carrying numbers marked "Keep across scenes" and making the copies "Spawn a copy" blocks ask
 * for (C14). Template objects are left out until spawned. Sounds and screen effects go to [PlaySession.effects], and
 * objects safe after a hit blink (#134). The builder's Play and exported players both use it.
 */
fun StandardEngine.playSession(
    project: Project,
    sceneId: String,
): PlaySession {
    val kept = mutableMapOf<String, Long>()
    val played = playProject(project)
    lateinit var session: PlaySession

    // Each fresh world is watched from its start, so an object that asks for a sound and goes in its first moment counts.
    fun build(id: String): SceneWorld? =
        played.scene(id)?.let { buildSceneWorld(runtime, played, it.id, programs) }?.also { takeRequests(it.world) }
    session =
        PlaySession(
            checkNotNull(build(sceneId)) { "Scene $sceneId does not exist" },
            actions,
            sceneId,
            sceneRequest = { world, current ->
                handleRequests(
                    world,
                    project,
                    current ?: sceneId,
                    purchase = { session.offer(it) },
                    sound = { session.effects.sound(it) },
                    screen = { session.effects.show(it, it.at ?: if (world.isAlive(it.entity)) position(world, it.entity) else null) },
                    say = { session.say(it) },
                    checkpoint = { session.saveCheckpoint(it) },
                )
            },
            buildScene = ::build,
            onSceneChange = { from, to -> carryKeptNumbers(from, to, kept) },
            grant = { world, request -> grant(world, request) },
            effects = PlayEffects { world -> safeAfterHit(world) },
            startAt = { world, (x, y) ->
                gameplay.tagged(world, "player").firstOrNull()?.let { player ->
                    world.get(player, graphics.transform)?.let { world.set(player, graphics.transform, it.copy(x = x, y = y)) }
                }
            },
        )
    return session
}

/** Most lines waiting to be said. */
private const val MAX_LINES = 20
