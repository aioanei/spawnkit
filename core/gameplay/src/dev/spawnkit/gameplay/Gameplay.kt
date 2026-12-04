package dev.spawnkit.gameplay

import dev.spawnkit.graphics.Graphics2D
import dev.spawnkit.graphics.Text2D
import dev.spawnkit.program.BoolType
import dev.spawnkit.program.BoolValue
import dev.spawnkit.program.DecimalType
import dev.spawnkit.program.DecimalValue
import dev.spawnkit.program.EntityType
import dev.spawnkit.program.EntityValue
import dev.spawnkit.program.HostCallContext
import dev.spawnkit.program.IntegerType
import dev.spawnkit.program.IntegerValue
import dev.spawnkit.program.ProgramHostBuilder
import dev.spawnkit.program.ProgramHostException
import dev.spawnkit.program.TextType
import dev.spawnkit.program.TextValue
import dev.spawnkit.runtime.AuthoringInfo
import dev.spawnkit.runtime.CheckpointSystem
import dev.spawnkit.runtime.ChoiceOption
import dev.spawnkit.runtime.ComponentDescriptor
import dev.spawnkit.runtime.ComponentType
import dev.spawnkit.runtime.EntityHandle
import dev.spawnkit.runtime.InputAction
import dev.spawnkit.runtime.InputView
import dev.spawnkit.runtime.ResourceType
import dev.spawnkit.runtime.RuntimeBuilder
import dev.spawnkit.runtime.SeededRandom
import dev.spawnkit.runtime.StateCaptureContext
import dev.spawnkit.runtime.StateCodec
import dev.spawnkit.runtime.StateRestoreContext
import dev.spawnkit.runtime.StateValue
import dev.spawnkit.runtime.ValueKind
import dev.spawnkit.runtime.World
import dev.spawnkit.runtime.WorldCommands
import kotlin.math.abs

/** A group name such as `player`, `coin` or `enemy`. Rules find and test objects by tag. */
public data class Tag(
    /** Group name; compared ignoring case and surrounding spaces. */
    public val name: String = "",
)

/**
 * A whole number kept by an object, such as a score, coins or lives. With [keep], it is a game-wide value: when the
 * game goes to another scene, it carries over to the object with the same tag there (see
 * [StandardEngine.carryKeptNumbers]).
 */
public data class NumberValue(
    /** Current value. */
    public val value: Long = 0,
    /** Whether the value is kept across scenes. */
    public val keep: Boolean = false,
)

/** Marks an object as a template: it stays in the builder, but only copies made by "Spawn a copy" appear in play. */
public data class Template(
    /** Whether the object is a template. */
    public val enabled: Boolean = true,
)

/** Steady movement in world units per second, which the engine applies every tick; spawned copies use it. */
public data class Motion(
    /** Units per second along x (positive is right). */
    public val vx: Double = 0.0,
    /** Units per second along y (positive is down). */
    public val vy: Double = 0.0,
)

/** An axis-aligned box in world units, used for touching and tapping. */
public data class Bounds(
    /** Left edge. */
    public val left: Double,
    /** Top edge (y points down). */
    public val top: Double,
    /** Right edge. */
    public val right: Double,
    /** Bottom edge. */
    public val bottom: Double,
) {
    /** Whether the boxes overlap; boxes whose edges meet count as overlapping. */
    public fun overlaps(other: Bounds): Boolean = left <= other.right && other.left <= right && top <= other.bottom && other.top <= bottom

    /** Whether the point lies inside or on the edge. */
    public fun contains(
        x: Double,
        y: Double,
    ): Boolean = x in left..right && y in top..bottom
}

/**
 * General gameplay facilities for rules: tags, numbers, a seeded random generator and the functions that let rules
 * test touching and tapping. Nothing here is specific to a genre.
 *
 * Touching and tapping use deterministic arithmetic only (no trigonometry), so every target makes the same decisions:
 * bounds are the object's shape (or sprite, or text) box, moved and scaled by the object and its parents. Rotation
 * does not turn the box.
 */
public class Gameplay internal constructor(
    builder: RuntimeBuilder,
    private val graphics: Graphics2D,
    seed: Long,
    actions: Map<String, InputAction>,
) {
    /** Installs gameplay in a runtime without the standard movement actions. */
    public constructor(builder: RuntimeBuilder, graphics: Graphics2D, seed: Long) : this(builder, graphics, seed, emptyMap())

    /** Tags. */
    public val tag: ComponentType<Tag> =
        builder.component("gameplay:tag", AuthoringInfo("Tag", "A group name rules can look for", "Gameplay"), TagCodec)

    /** Numbers. */
    public val number: ComponentType<NumberValue> =
        builder.component("gameplay:number", AuthoringInfo("Number", "A score, coins, lives or any count", "Gameplay"), NumberCodec)

    /** Descriptor of [tag]. */
    public val tagDescriptor: ComponentDescriptor<Tag> =
        builder.describe(tag) {
            create { Tag() }
            property(
                "tag",
                ValueKind.Text(maxLength = 100),
                AuthoringInfo("Tag", "For example player, coin or enemy"),
                "",
                { it.name },
                { _, v -> Tag(v) },
            )
        }

    /** Descriptor of [number]. */
    public val numberDescriptor: ComponentDescriptor<NumberValue> =
        builder.describe(number) {
            create { NumberValue() }
            property(
                "number",
                ValueKind.WholeNumber(-NUMBER_LIMIT, NUMBER_LIMIT),
                AuthoringInfo("Value"),
                0L,
                { it.value },
                { n, v -> n.copy(value = v) },
            )
            property(
                "keep",
                ValueKind.YesNo,
                AuthoringInfo(
                    "Keep across scenes",
                    "The number keeps its value in the next scene, on the object with the same tag. Use it for coins, lives or a level.",
                ),
                false,
                { it.keep },
                { n, v -> n.copy(keep = v) },
            )
        }

    /** Templates for spawning. */
    public val template: ComponentType<Template> =
        builder.component(
            "gameplay:template",
            AuthoringInfo("Template", "Only copies of this object appear in play, made by Spawn a copy", "Gameplay"),
            TemplateCodec,
        )

    /** Descriptor of [template]. */
    public val templateDescriptor: ComponentDescriptor<Template> =
        builder.describe(template) {
            create { Template() }
            property(
                "template",
                ValueKind.YesNo,
                AuthoringInfo("Template", "When on, the object is left out of play; Spawn a copy blocks make copies of it."),
                true,
                { it.enabled },
                { t, v -> t.copy(enabled = v) },
            )
        }

    /** Steady movement. */
    public val motion: ComponentType<Motion> =
        builder.component("gameplay:motion", AuthoringInfo("Steady movement", "Moves the object every moment", "Gameplay"), MotionCodec)

    /** Descriptor of [motion]. */
    public val motionDescriptor: ComponentDescriptor<Motion> =
        builder.describe(motion) {
            create { Motion() }
            property(
                "vx",
                ValueKind.Decimal(-MAX_SPEED, MAX_SPEED),
                AuthoringInfo("Speed across", "Units per second; negative moves left."),
                0.0,
                { it.vx },
                { m, v -> m.copy(vx = v) },
            )
            property(
                "vy",
                ValueKind.Decimal(-MAX_SPEED, MAX_SPEED),
                AuthoringInfo("Speed down", "Units per second; negative moves up."),
                0.0,
                { it.vy },
                { m, v -> m.copy(vy = v) },
            )
        }

    /** Physics bodies. */
    public val body: ComponentType<Body> =
        builder.component(
            "gameplay:body",
            AuthoringInfo("Body", "Falls with gravity, jumps and is stopped by solid objects", "Physics"),
            BodyCodec,
        )

    /** Descriptor of [body]. */
    public val bodyDescriptor: ComponentDescriptor<Body> =
        builder.describe(body) {
            create { Body() }
            property(
                "vx",
                ValueKind.Decimal(-MAX_SPEED, MAX_SPEED),
                AuthoringInfo("Speed across", "Units per second; negative moves left. Solids stop it."),
                0.0,
                { it.vx },
                { b, v -> b.copy(vx = v) },
            )
            property(
                "vy",
                ValueKind.Decimal(-MAX_SPEED, MAX_SPEED),
                AuthoringInfo("Speed down", "Units per second; negative moves up. Gravity changes it every moment."),
                0.0,
                { it.vy },
                { b, v -> b.copy(vy = v) },
            )
            property(
                "gravity",
                ValueKind.Decimal(-MAX_SPEED, MAX_SPEED),
                AuthoringInfo("Gravity", "How strongly the body is pulled down. 0 floats, as in a game seen from above."),
                Body.DEFAULT_GRAVITY,
                { it.gravity },
                { b, v -> b.copy(gravity = v) },
            )
            property(
                "bounce",
                ValueKind.Decimal(0.0, 1.0),
                AuthoringInfo("Bounce", "0 stops when it hits something; 1 bounces back as fast as it came."),
                0.0,
                { it.bounce },
                { b, v -> b.copy(bounce = v) },
            )
            property(
                "maxFall",
                ValueKind.Decimal(0.0, MAX_SPEED),
                AuthoringInfo("Fastest fall", "Gravity never makes it fall faster than this, in units per second."),
                Body.DEFAULT_MAX_FALL,
                { it.maxFall },
                { b, v -> b.copy(maxFall = v) },
            )
            property(
                "friction",
                ValueKind.Decimal(0.0, MAX_SPEED),
                AuthoringInfo("Friction", "Slows an undriven body by this much per second on the ground or with zero gravity."),
                0.0,
                { it.friction },
                { b, v -> b.copy(friction = v) },
            )
        }

    /** Solid objects. */
    public val solid: ComponentType<Solid> =
        builder.component(
            "gameplay:solid",
            AuthoringInfo("Solid", "Bodies cannot pass through it: ground, walls and platforms", "Physics"),
            SolidCodec,
        )

    /** Descriptor of [solid]. */
    public val solidDescriptor: ComponentDescriptor<Solid> =
        builder.describe(solid) {
            create { Solid() }
            property(
                "solid",
                ValueKind.YesNo,
                AuthoringInfo("Solid", "When on, bodies stand on it and are stopped by it. Bodies on it move with it."),
                true,
                { it.enabled },
                { s, v -> s.copy(enabled = v) },
            )
            property(
                "oneWay",
                ValueKind.YesNo,
                AuthoringInfo("Only from above", "A body can pass through this platform from below and land on its top."),
                false,
                { it.oneWay },
                { s, v -> s.copy(oneWay = v) },
            )
            property(
                "pushable",
                ValueKind.YesNo,
                AuthoringInfo("Can be pushed", "Bodies can push this solid until another solid blocks it."),
                false,
                { it.pushable },
                { s, v -> s.copy(pushable = v) },
            )
        }

    /** Following another object. */
    public val follow: ComponentType<Follow> =
        builder.component(
            "gameplay:follow",
            AuthoringInfo("Follow", "Stays with an object that has a tag; put it on a camera to follow the player", "View"),
            FollowCodec,
        )

    /** Descriptor of [follow]. */
    public val followDescriptor: ComponentDescriptor<Follow> =
        builder.describe(follow) {
            create { Follow() }
            property(
                "tag",
                ValueKind.Text(maxLength = 100),
                AuthoringInfo("Follow tag", "The first object with this tag is followed, for example player."),
                "player",
                { it.tag },
                { f, v -> f.copy(tag = v) },
            )
            property(
                "across",
                ValueKind.YesNo,
                AuthoringInfo("Follow across", "Moves left and right with the object."),
                true,
                { it.across },
                { f, v -> f.copy(across = v) },
            )
            property(
                "down",
                ValueKind.YesNo,
                AuthoringInfo(
                    "Follow up and down",
                    "Moves up and down with the object. Turn it off for a level that only scrolls sideways.",
                ),
                true,
                { it.down },
                { f, v -> f.copy(down = v) },
            )
        }

    /** Player-controlled movement. */
    public val controls: ComponentType<Controls> =
        builder.component(
            "gameplay:controls",
            AuthoringInfo("Controls", "Moves with the arrows or on-screen controls. Add a Body to collide with solids.", "Movement"),
            ControlsCodec,
            hashWhenEmpty = false,
        )

    /** Descriptor of [controls]. */
    public val controlsDescriptor: ComponentDescriptor<Controls> =
        builder.describe(controls) {
            create { Controls() }
            property(
                "style",
                ValueKind.Choice(
                    listOf(
                        ChoiceOption("side", "Side view: walk and jump"),
                        ChoiceOption("four", "Top-down, 4 directions"),
                        ChoiceOption("eight", "Top-down, 8 directions"),
                        ChoiceOption("isometric", "Isometric: up moves up the screen"),
                    ),
                ),
                AuthoringInfo("Movement style", "For top-down or isometric movement, give its Body zero gravity."),
                "side",
                { it.style },
                { c, v -> c.copy(style = v) },
            )
            property(
                "speed",
                ValueKind.Decimal(0.0, MAX_SPEED),
                AuthoringInfo("Move speed", "How far the object moves per second while you hold a direction."),
                5.0,
                { it.speed },
                { c, v -> c.copy(speed = v) },
            )
            property(
                "acceleration",
                ValueKind.Decimal(0.0, MAX_SPEED),
                AuthoringInfo("Acceleration", "How quickly speed builds up and slows down. Use 0 for an immediate response."),
                0.0,
                { it.acceleration },
                { c, v -> c.copy(acceleration = v) },
            )
            property(
                "jump",
                ValueKind.Decimal(0.0, MAX_SPEED),
                AuthoringInfo("Jump speed", "Upward speed when a side-view Body jumps."),
                15.0,
                { it.jump },
                { c, v -> c.copy(jump = v) },
            )
            property(
                "wallJump",
                ValueKind.YesNo,
                AuthoringInfo("Wall jump", "Lets a side-view Body jump away from a wall it is pressing against."),
                false,
                { it.wallJump },
                { c, v -> c.copy(wallJump = v) },
            )
        }

    /** Ladders for side-view controls. */
    public val climbable: ComponentType<Climbable> =
        builder.component(
            "gameplay:climbable",
            AuthoringInfo("Climbable", "Lets a side-view Body with Controls climb with Up and Down", "Movement"),
            ClimbableCodec,
            hashWhenEmpty = false,
        )

    /** Descriptor of [climbable]. */
    public val climbableDescriptor: ComponentDescriptor<Climbable> =
        builder.describe(climbable) {
            create { Climbable() }
            property(
                "enabled",
                ValueKind.YesNo,
                AuthoringInfo("Climbable", "When on, the object works as a ladder."),
                true,
                { it.enabled },
                { c, v -> c.copy(enabled = v) },
            )
        }

    /** Autonomous movement. */
    public val mover: ComponentType<Mover> =
        builder.component(
            "gameplay:mover",
            AuthoringInfo("Mover", "Moves by itself: patrol, chase, flee or wander", "Movement"),
            MoverCodec,
            hashWhenEmpty = false,
        )

    /** Descriptor of [mover]. */
    public val moverDescriptor: ComponentDescriptor<Mover> =
        builder.describe(mover) {
            create { Mover() }
            property(
                "pattern",
                ValueKind.Choice(
                    listOf(
                        ChoiceOption("patrol", "Patrol"),
                        ChoiceOption("chase", "Chase"),
                        ChoiceOption("flee", "Flee"),
                        ChoiceOption("wander", "Wander"),
                    ),
                ),
                AuthoringInfo("Pattern", "Patrols between points, chases or flees a tagged object, or wanders."),
                "patrol",
                { it.pattern },
                { m, v -> m.copy(pattern = v) },
            )
            property(
                "speed",
                ValueKind.Decimal(0.0, MAX_SPEED),
                AuthoringInfo("Move speed", "World units travelled per second."),
                2.0,
                { it.speed },
                { m, v -> m.copy(speed = v) },
            )
            property(
                "distance",
                ValueKind.Decimal(0.0, MAX_SPEED),
                AuthoringInfo("Patrol distance", "How far a patrol can go from its starting point."),
                3.0,
                { it.distance },
                { m, v -> m.copy(distance = v) },
            )
            property(
                "axis",
                ValueKind.Choice(listOf(ChoiceOption("across", "Across"), ChoiceOption("updown", "Up and down"))),
                AuthoringInfo("Patrol direction", "A body with gravity always patrols across."),
                "across",
                { it.axis },
                { m, v -> m.copy(axis = v) },
            )
            property(
                "target",
                ValueKind.Text(maxLength = 100),
                AuthoringInfo("Target tag", "Chase or flee the first object with this tag."),
                "player",
                { it.target },
                { m, v -> m.copy(target = v) },
            )
            property(
                "range",
                ValueKind.Decimal(0.0, MAX_SPEED),
                AuthoringInfo("Range", "How close the target must be for chase or flee to start."),
                6.0,
                { it.range },
                { m, v -> m.copy(range = v) },
            )
            property(
                "every",
                ValueKind.Decimal(0.1, 60.0),
                AuthoringInfo("Choose direction every", "How many seconds a wanderer keeps each direction."),
                2.0,
                { it.every },
                { m, v -> m.copy(every = v) },
            )
            property(
                "turnAtEdges",
                ValueKind.YesNo,
                AuthoringInfo("Turn at ledges", "A patrol with gravity turns around when the ground runs out."),
                true,
                { it.turnAtEdges },
                { m, v -> m.copy(turnAtEdges = v) },
            )
        }

    /** Movement-driven sprite animation. */
    public val animate: ComponentType<Animate> =
        builder.component(
            "gameplay:animate",
            AuthoringInfo("Animate", "Animates a sprite sheet as the object moves", "Movement"),
            AnimateCodec,
            hashWhenEmpty = false,
        )

    /** Descriptor of [animate]. */
    public val animateDescriptor: ComponentDescriptor<Animate> =
        builder.describe(animate) {
            create { Animate() }
            property(
                "style",
                ValueKind.Choice(listOf(ChoiceOption("side", "Side view"), ChoiceOption("topdown", "Top-down"))),
                AuthoringInfo("Animation style", "Side view uses idle, walk, jump and fall rows. Top-down uses down, left, right and up."),
                "side",
                { it.style },
                { a, v -> a.copy(style = v) },
            )
            property(
                "fps",
                ValueKind.Decimal(0.0, 60.0),
                AuthoringInfo("Frames per second", "How quickly the sprite advances through the cells in a row."),
                8.0,
                { it.fps },
                { a, v -> a.copy(fps = v) },
            )
        }

    /** Hearts (#134). */
    public val health: ComponentType<Health> =
        builder.component(
            "gameplay:health",
            AuthoringInfo("Health", "Hearts that Take damage removes and Heal gives back", "Gameplay"),
            HealthCodec,
            // New in #134: worlds without it keep their saved-state fingerprint.
            hashWhenEmpty = false,
        )

    /** Descriptor of [health]. */
    public val healthDescriptor: ComponentDescriptor<Health> =
        builder.describe(health) {
            create { Health() }
            property(
                "max",
                ValueKind.WholeNumber(1, Health.MAX_HEARTS),
                AuthoringInfo("Most hearts", "Healing never goes past this."),
                Health.DEFAULT_HEARTS,
                { it.max },
                { h, v -> h.copy(max = v) },
            )
            property(
                "current",
                ValueKind.WholeNumber(0, Health.MAX_HEARTS),
                AuthoringInfo("Hearts", "Hearts at the start. When they reach 0, Health is 0 becomes true."),
                Health.DEFAULT_HEARTS,
                { it.current },
                { h, v -> h.copy(current = v) },
            )
            property(
                "safeSeconds",
                ValueKind.Decimal(0.0, MAX_SAFE_SECONDS, unit = "seconds"),
                AuthoringInfo("Safe after a hit", "Seconds the object blinks and cannot be hurt again after a hit."),
                Health.DEFAULT_SAFE_SECONDS,
                { it.safeSeconds },
                { h, v -> h.copy(safeSeconds = v) },
            )
            property(
                "knockback",
                ValueKind.Decimal(0.0, MAX_SPEED),
                AuthoringInfo("Knockback", "How hard a hit pushes a body up and back. 0 for no push."),
                Health.DEFAULT_KNOCKBACK,
                { it.knockback },
                { h, v -> h.copy(knockback = v) },
            )
        }

    /** Hearts displays (#134). */
    public val hearts: ComponentType<HeartsDisplay> =
        builder.component(
            "gameplay:hearts",
            AuthoringInfo("Hearts display", "Shows another object's hearts by repeating this object's picture", "Gameplay"),
            HeartsDisplayCodec,
            // New in #134: worlds without it keep their saved-state fingerprint.
            hashWhenEmpty = false,
        )

    /** Descriptor of [hearts]. */
    public val heartsDescriptor: ComponentDescriptor<HeartsDisplay> =
        builder.describe(hearts) {
            create { HeartsDisplay() }
            property(
                "tag",
                ValueKind.Text(maxLength = 100),
                AuthoringInfo("Whose hearts", "Tag of the object whose hearts are shown, for example player."),
                "player",
                { it.tag },
                { h, v -> h.copy(tag = v) },
            )
            property(
                "heartWidth",
                ValueKind.Decimal(0.1, 10.0),
                AuthoringInfo("Heart width", "Width of one heart; the picture gets this much wider for every heart."),
                1.0,
                { it.heartWidth },
                { h, v -> h.copy(heartWidth = v) },
            )
        }

    /** Countdowns (#136). */
    public val countdown: ComponentType<Countdown> =
        builder.component(
            "gameplay:countdown",
            AuthoringInfo("Countdown", "Counts this object's number down by one every few seconds, for a time limit", "Gameplay"),
            CountdownCodec,
            // New in #136: worlds without it keep their saved-state fingerprint.
            hashWhenEmpty = false,
        )

    /** Descriptor of [countdown]. */
    public val countdownDescriptor: ComponentDescriptor<Countdown> =
        builder.describe(countdown) {
            create { Countdown() }
            property(
                "seconds",
                ValueKind.Decimal(0.1, 3_600.0, unit = "seconds"),
                AuthoringInfo("Every", "Seconds between steps; the number goes down by one each time until it reaches 0."),
                1.0,
                { it.seconds },
                { c, v -> c.copy(seconds = v) },
            )
        }

    /** Background music (#147). */
    public val music: ComponentType<Music> =
        builder.component(
            "gameplay:music",
            AuthoringInfo(
                "Music",
                "Background music: a short song that loops while this object is in the scene being played",
                "Sound",
            ),
            MusicCodec,
            // New in #147: worlds without it keep their saved-state fingerprint.
            hashWhenEmpty = false,
        )

    /** Descriptor of [music]. */
    public val musicDescriptor: ComponentDescriptor<Music> =
        builder.describe(music) {
            create { Music() }
            property(
                "melody",
                ValueKind.Text(maxLength = Music.STEPS),
                AuthoringInfo(
                    "Melody",
                    "${Music.STEPS} steps of the tune: 1 to 8 are notes of the scale from low to high, and . is a rest.",
                ),
                Music.SUNNY.melody,
                { it.melody },
                { m, v -> m.copy(melody = v) },
                examples = listOf(Music.SUNNY.melody, Music.SPOOKY.melody),
            )
            property(
                "bass",
                ValueKind.Text(maxLength = Music.STEPS),
                AuthoringInfo("Bass", "${Music.STEPS} steps of low notes: 1 to 8 are notes of the scale, and . is a rest."),
                Music.SUNNY.bass,
                { it.bass },
                { m, v -> m.copy(bass = v) },
                examples = listOf(Music.SUNNY.bass, Music.SPOOKY.bass),
            )
            property(
                "drums",
                ValueKind.Text(maxLength = Music.STEPS),
                AuthoringInfo("Drums", "${Music.STEPS} steps of the beat: k is a kick, s a snare, h a hi-hat, and . is silence."),
                Music.SUNNY.drums,
                { it.drums },
                { m, v -> m.copy(drums = v) },
                examples = listOf(Music.SUNNY.drums, Music.SPOOKY.drums),
            )
            property(
                "tempo",
                ValueKind.WholeNumber(Music.MIN_TEMPO, Music.MAX_TEMPO, step = 10),
                AuthoringInfo("Tempo", "Beats a minute; each step is half a beat."),
                Music.DEFAULT_TEMPO,
                { it.tempo },
                { m, v -> m.copy(tempo = v) },
            )
            property(
                "scale",
                ValueKind.Choice(Music.SCALES.map { (id, label) -> ChoiceOption(id, label) }),
                AuthoringInfo("Scale", "Which notes 1 to 8 are: bright, dark or calm."),
                Music.MAJOR,
                { it.scale },
                { m, v -> m.copy(scale = v) },
            )
            property(
                "volume",
                ValueKind.WholeNumber(0, 100, step = 10),
                AuthoringInfo("Volume", "How loud the music is, from 0 to 100; sound effects stay as they are."),
                Music.DEFAULT_VOLUME,
                { it.volume },
                { m, v -> m.copy(volume = v) },
            )
        }

    init {
        // After rules, so a rule that changes the speed takes effect in the same moment.
        builder.system("gameplay:motion", after = setOf("program:execute")) { MotionSystem() }
        // After everything that moves objects, so bodies ride platforms and stop at walls wherever they were moved.
        builder.system("gameplay:physics", after = setOf("program:execute", "gameplay:motion")) {
            PhysicsSystem(this, graphics, ControlsSystem(this, graphics, actions), MoverSystem(this, graphics))
        }
        builder.system("gameplay:follow", after = setOf("gameplay:physics")) { FollowSystem(this, graphics, AnimateSystem(this, graphics)) }
    }

    /** Moves objects with [motion] every tick. It keeps no state of its own, so checkpoints capture nothing. */
    private inner class MotionSystem : CheckpointSystem {
        private val animation = AnimateSystem(this@Gameplay, graphics)

        // Health runs here, after rules (which ask for damage) and before physics, so a knockback moves the body in the
        // same moment. It is not a system of its own: a new system would change the saved state of every world.
        private val health = HealthSystem(this@Gameplay, graphics)
        private val countdowns = CountdownSystem(this@Gameplay)

        override fun update(
            world: World,
            commands: WorldCommands,
        ) {
            health.update(world, commands)
            countdowns.update(world, commands)
            animation.trackNew(world)
            for (entity in world.entities(motion, graphics.transform)) {
                val move = world.get(entity, motion) ?: continue
                if (move.vx == 0.0 && move.vy == 0.0) continue
                val at = world.get(entity, graphics.transform) ?: continue
                world.set(entity, graphics.transform, at.copy(x = at.x + move.vx / TICKS, y = at.y + move.vy / TICKS))
            }
        }

        override fun captureState(context: StateCaptureContext): StateValue = StateValue.Null

        override fun restoreState(
            state: StateValue,
            context: StateRestoreContext,
        ) = Unit
    }

    /** Each world's random generator, started from the engine seed and checkpointed with the world. */
    public val random: ResourceType<SeededRandom> =
        builder.resource("gameplay:random", AuthoringInfo("Random numbers"), SeededRandom.codec) { SeededRandom(seed) }

    /** World-space bounds of [entity], or `null` when it has no shape, sprite or text. */
    public fun bounds(
        world: World,
        entity: EntityHandle,
    ): Bounds? {
        val (width, height) = size(world, entity) ?: return null
        // Compose translation and scale up the parent chain with + and * only.
        var x = 0.0
        var y = 0.0
        var scaleX = 1.0
        var scaleY = 1.0
        var current: EntityHandle? = entity
        while (current != null) {
            world.get(current, graphics.transform)?.let {
                x = it.x + it.scaleX * x
                y = it.y + it.scaleY * y
                scaleX *= it.scaleX
                scaleY *= it.scaleY
            }
            current = world.parent(current)
        }
        val halfWidth = abs(width * scaleX) / 2
        val halfHeight = abs(height * scaleY) / 2
        return Bounds(x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight)
    }

    private fun size(
        world: World,
        entity: EntityHandle,
    ): Pair<Double, Double>? {
        world.get(entity, graphics.shape)?.let { return it.width to it.height }
        world.get(entity, graphics.sprite)?.let { return it.width to it.height }
        world.get(entity, graphics.text)?.takeIf { it.text.isNotEmpty() }?.let {
            return it.size * Text2D.ESTIMATED_ADVANCE * it.text.length to it.size
        }
        return null
    }

    /**
     * Whether [entity] is wholly outside a [width] × [height] box centred on the first active camera (or the origin),
     * divided by the camera's zoom. Objects without bounds never leave.
     */
    public fun leftArea(
        world: World,
        entity: EntityHandle,
        width: Double,
        height: Double,
    ): Boolean {
        val own = bounds(world, entity) ?: return false
        var centerX = 0.0
        var centerY = 0.0
        var zoom = 1.0
        val camera = world.entities(graphics.camera).firstOrNull { world.get(it, graphics.camera)?.active == true }
        if (camera != null) {
            var current: EntityHandle? = camera
            while (current != null) {
                world.get(current, graphics.transform)?.let {
                    centerX = it.x + it.scaleX * centerX
                    centerY = it.y + it.scaleY * centerY
                }
                current = world.parent(current)
            }
            zoom = world.get(camera, graphics.camera)?.zoom?.takeIf { it > 0.0 } ?: 1.0
        }
        val halfWidth = width / 2 / zoom
        val halfHeight = height / 2 / zoom
        return own.right < centerX - halfWidth || own.left > centerX + halfWidth || own.bottom < centerY - halfHeight ||
            own.top > centerY + halfHeight
    }

    // Include writes staged earlier in the same rule; reading world components here would see the old position.
    private fun position(
        context: HostCallContext,
        entity: EntityHandle,
    ): Pair<Double, Double> {
        var x = 0.0
        var y = 0.0
        var current: EntityHandle? = entity
        while (current != null) {
            val atX = (context.read(current, "x") as? DecimalValue)?.value ?: 0.0
            val atY = (context.read(current, "y") as? DecimalValue)?.value ?: 0.0
            val scaleX = (context.read(current, "scaleX") as? DecimalValue)?.value ?: 1.0
            val scaleY = (context.read(current, "scaleY") as? DecimalValue)?.value ?: 1.0
            x = atX + scaleX * x
            y = atY + scaleY * y
            current = context.world.parent(current)
        }
        return x to y
    }

    /** Whether [entity] has tag [name] (ignoring case and surrounding spaces). */
    public fun hasTag(
        world: World,
        entity: EntityHandle,
        name: String,
    ): Boolean =
        world
            .get(entity, tag)
            ?.name
            ?.trim()
            ?.equals(name.trim(), ignoreCase = true) == true

    /** Objects tagged [name], in scene order. */
    public fun tagged(
        world: World,
        name: String,
    ): List<EntityHandle> = world.entities(tag).filter { hasTag(world, it, name) }

    /** How many objects are tagged [name]. */
    public fun countTagged(
        world: World,
        name: String,
    ): Int = tagged(world, name).size

    /** Whether [entity]'s bounds overlap another object tagged [name]. An object never touches itself. */
    public fun touching(
        world: World,
        entity: EntityHandle,
        name: String,
    ): Boolean {
        val own = bounds(world, entity) ?: return false
        return tagged(world, name).any { it != entity && bounds(world, it)?.overlaps(own) == true }
    }

    /**
     * Whether a pointer went down on [entity] this tick: pressed now, not pressed by the same pointer on the previous
     * tick, and inside the object's bounds. Pointer positions are world units.
     */
    public fun tapped(
        world: World,
        entity: EntityHandle,
        input: InputView = world.input,
    ): Boolean {
        val own = bounds(world, entity) ?: return false
        return input.pointers.any { pointer ->
            pointer.pressed &&
                input.previousPointers.none { it.id == pointer.id && it.pressed } &&
                own.contains(pointer.x, pointer.y)
        }
    }

    /**
     * Binds presentation and gameplay properties and functions for rules: transform properties without a prefix,
     * other presentation properties prefixed by component (`shape_width`, `text_text`, …), `tag`, `number`, steady
     * movement, body and follow properties (`motion_vx`, `body_vy`, `follow_tag`, …), and the functions `touching`,
     * `tapped`, `onGround`, `firstTagged`, `countTagged`, `textOf`, `random` and `tick`.
     */
    public fun bind(host: ProgramHostBuilder): ProgramHostBuilder =
        host
            .properties(graphics.transformDescriptor)
            .properties(graphics.shapeDescriptor, "shape_")
            .properties(graphics.spriteDescriptor, "sprite_")
            .properties(graphics.textDescriptor, "text_")
            .properties(graphics.cameraDescriptor, "camera_")
            .properties(tagDescriptor)
            .properties(numberDescriptor)
            .properties(motionDescriptor, "motion_")
            .properties(bodyDescriptor, "body_")
            .properties(solidDescriptor, "solid_")
            .properties(followDescriptor, "follow_")
            .properties(controlsDescriptor, "controls_")
            .properties(climbableDescriptor, "climbable_")
            .properties(moverDescriptor, "mover_")
            .properties(animateDescriptor, "animate_")
            .properties(healthDescriptor, HEALTH_PREFIX)
            .properties(heartsDescriptor, "hearts_")
            .properties(countdownDescriptor, "countdown_")
            // Damage and healing a rule asks for this moment; the health system applies them after the rules (#134).
            .property(
                RuleBlocks.HEALTH_DAMAGE,
                health,
                IntegerType,
                info("Damage asked for", "Hearts to take after this moment's rules"),
                { IntegerValue(it.damage) },
                { h, v -> h.copy(damage = ((v as IntegerValue).value).coerceIn(0, Health.MAX_HEARTS)) },
            ).property(
                RuleBlocks.HEALTH_HEALING,
                health,
                IntegerType,
                info("Healing asked for", "Hearts to give back after this moment's rules"),
                { IntegerValue(it.healing) },
                { h, v -> h.copy(healing = ((v as IntegerValue).value).coerceIn(0, Health.MAX_HEARTS)) },
            ).function(
                RuleBlocks.WAS_HURT,
                emptyList(),
                BoolType,
                info("Was hurt", "This object lost hearts in the last moment"),
            ) {
                BoolValue(it.world.get(it.self, health)?.hurt == true)
            }.function(
                RuleBlocks.HAS_HEALTH,
                listOf(EntityType),
                BoolType,
                info("Has health", "The object has hearts"),
            ) {
                BoolValue(it.world.get((it.arguments[0] as EntityValue).entity, health) != null)
            }.function(
                "onGround",
                emptyList(),
                BoolType,
                info("Is on the ground", "This object's body stood on a solid object after the last moment"),
            ) {
                BoolValue(it.world.get(it.self, body)?.onGround == true)
            }.function(
                "touching",
                listOf(TextType),
                BoolType,
                info("Is touching", "This object overlaps an object with the tag"),
                cost = 10,
            ) {
                BoolValue(touching(it.world, it.self, text(it.arguments[0])))
            }.function("tapped", emptyList(), BoolType, info("Was tapped", "A finger or click went down on this object"), cost = 5) {
                BoolValue(tapped(it.world, it.self, it.input))
            }.function("firstTagged", listOf(TextType), EntityType, info("Object tagged", "The first object with the tag"), cost = 5) {
                val name = text(it.arguments[0])
                EntityValue(tagged(it.world, name).firstOrNull() ?: throw ProgramHostException("no object is tagged '$name'"))
            }.function("countTagged", listOf(TextType), IntegerType, info("Count tagged", "How many objects have the tag"), cost = 5) {
                IntegerValue(countTagged(it.world, text(it.arguments[0])).toLong())
            }.function("textOf", listOf(IntegerType), TextType, info("Number as text", "For labels such as Score: 3")) {
                TextValue((it.arguments[0] as IntegerValue).value.toString())
            }.function("random", listOf(IntegerType, IntegerType), IntegerType, info("Random number", "A whole number from min to max")) {
                val min = (it.arguments[0] as IntegerValue).value
                val max = (it.arguments[1] as IntegerValue).value
                if (min > max) throw ProgramHostException("the smallest number ($min) is larger than the largest ($max)")
                if (min < -RANDOM_LIMIT || max > RANDOM_LIMIT) {
                    throw ProgramHostException("random numbers must be between -$RANDOM_LIMIT and $RANDOM_LIMIT")
                }
                IntegerValue(min + it.world.resource(random).nextInt((max - min + 1).toInt()))
            }.function("tick", emptyList(), IntegerType, info("Tick", "Ticks since play started; 60 per second")) {
                IntegerValue(it.tick)
            }.function(
                "leftArea",
                listOf(DecimalType, DecimalType),
                BoolType,
                info("Left the play area", "This object is wholly outside a box of this size around the camera"),
                cost = 5,
            ) {
                BoolValue(leftArea(it.world, it.self, (it.arguments[0] as DecimalValue).value, (it.arguments[1] as DecimalValue).value))
            }.function("decimalText", listOf(DecimalType), TextType, info("Decimal as text", "A decimal number written out")) {
                TextValue((it.arguments[0] as DecimalValue).value.toString())
            }.function(
                "worldX",
                listOf(EntityType),
                DecimalType,
                info("World x", "Horizontal position with parent translation and scale"),
            ) {
                DecimalValue(position(it, (it.arguments[0] as EntityValue).entity).first)
            }.function("worldY", listOf(EntityType), DecimalType, info("World y", "Vertical position with parent translation and scale")) {
                DecimalValue(position(it, (it.arguments[0] as EntityValue).entity).second)
            }.effect(RuleBlocks.GO_TO_SCENE, TextType)
            .effect(RuleBlocks.SPAWN, TextType)
            .effect(RuleBlocks.PURCHASE, TextType)
            .effect(RuleBlocks.SOUND, TextType)
            .effect(RuleBlocks.SCREEN, TextType)
            .effect(RuleBlocks.SAY, TextType)
            .effect(RuleBlocks.CHECKPOINT, TextType)

    private companion object {
        const val TICKS = 60.0
        const val MAX_SPEED = 1_000.0
        const val MAX_SAFE_SECONDS = 60.0
        const val HEALTH_PREFIX = "health_"
        const val NUMBER_LIMIT = 1_000_000_000_000_000L
        const val RANDOM_LIMIT = 1_000_000_000L

        fun info(
            name: String,
            description: String,
        ) = AuthoringInfo(name, description, "Gameplay")

        fun text(value: Any): String = (value as TextValue).value
    }
}

private object TagCodec : StateCodec<Tag> {
    override fun capture(
        value: Tag,
        context: StateCaptureContext,
    ): StateValue = StateValue.Text(value.name)

    override fun restore(
        state: StateValue,
        context: StateRestoreContext,
    ): Tag = Tag((state as StateValue.Text).value)
}

private object TemplateCodec : StateCodec<Template> {
    override fun capture(
        value: Template,
        context: StateCaptureContext,
    ): StateValue = StateValue.Flag(value.enabled)

    override fun restore(
        state: StateValue,
        context: StateRestoreContext,
    ): Template = Template((state as StateValue.Flag).value)
}

private object MotionCodec : StateCodec<Motion> {
    override fun capture(
        value: Motion,
        context: StateCaptureContext,
    ): StateValue = StateValue.Record(mapOf("vx" to StateValue.Decimal(value.vx), "vy" to StateValue.Decimal(value.vy)))

    override fun restore(
        state: StateValue,
        context: StateRestoreContext,
    ): Motion {
        val fields = (state as StateValue.Record).fields
        return Motion((fields.getValue("vx") as StateValue.Decimal).value, (fields.getValue("vy") as StateValue.Decimal).value)
    }
}

private object NumberCodec : StateCodec<NumberValue> {
    override fun capture(
        value: NumberValue,
        context: StateCaptureContext,
    ): StateValue =
        // Numbers that are not kept use the original state, so existing checkpoints and hashes are unchanged.
        if (value.keep) {
            StateValue.Record(mapOf("value" to StateValue.Integer(value.value), "keep" to StateValue.Flag(true)))
        } else {
            StateValue.Integer(value.value)
        }

    override fun restore(
        state: StateValue,
        context: StateRestoreContext,
    ): NumberValue =
        when (state) {
            is StateValue.Record -> NumberValue((state.fields.getValue("value") as StateValue.Integer).value, keep = true)
            else -> NumberValue((state as StateValue.Integer).value)
        }
}
