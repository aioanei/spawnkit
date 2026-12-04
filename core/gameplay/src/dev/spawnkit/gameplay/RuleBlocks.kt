package dev.spawnkit.gameplay

import dev.spawnkit.editing.SceneDoc
import dev.spawnkit.program.BinaryOp
import dev.spawnkit.program.BoolValue
import dev.spawnkit.program.DecimalValue
import dev.spawnkit.program.Expr
import dev.spawnkit.program.Handler
import dev.spawnkit.program.IntegerValue
import dev.spawnkit.program.SourceRef
import dev.spawnkit.program.Stmt
import dev.spawnkit.program.TextValue
import dev.spawnkit.program.Trigger
import kotlin.math.abs

/** Who a block acts on: this object, or the first object with a tag. */
public sealed interface Target {
    /** The object the rule belongs to. */
    public data object Self : Target

    /** The first object tagged [tag] (see `firstTagged`). */
    public data class Tagged(
        /** Tag to look for. */
        public val tag: String,
    ) : Target
}

/** A comparison between two whole numbers. */
public enum class Comparison(
    internal val op: BinaryOp,
    /** Symbol shown in blocks. */
    public val symbol: String,
) {
    /** Equal to. */
    Equal(BinaryOp.Equal, "="),

    /** Not equal to. */
    NotEqual(BinaryOp.NotEqual, "≠"),

    /** Less than. */
    Less(BinaryOp.Less, "<"),

    /** Greater than. */
    Greater(BinaryOp.Greater, ">"),

    /** Less than or equal to. */
    AtMost(BinaryOp.LessOrEqual, "≤"),

    /** Greater than or equal to. */
    AtLeast(BinaryOp.GreaterOrEqual, "≥"),
}

/** A screen direction; y points down. */
public enum class Direction(
    internal val property: String,
    internal val positive: Boolean,
    /** Friendly name. */
    public val label: String,
) {
    /** Towards smaller x. */
    Left("x", false, "left"),

    /** Towards larger x. */
    Right("x", true, "right"),

    /** Towards smaller y. */
    Up("y", false, "up"),

    /** Towards larger y. */
    Down("y", true, "down"),
}

/** Where "Spawn a copy" puts the copy. */
public sealed interface SpawnPlace {
    /** Where this object is. */
    public data object Self : SpawnPlace

    /** Where the first object tagged [tag] is. */
    public data class Tagged(
        /** Tag of the object. */
        public val tag: String,
    ) : SpawnPlace

    /** A fixed point in world units. */
    public data class Position(
        /** X. */
        public val x: Double,
        /** Y (down is positive). */
        public val y: Double,
    ) : SpawnPlace

    /** A random whole-number point in a box, from the seeded generator, so a game spawns the same way each time. */
    public data class RandomArea(
        /** Smallest x. */
        public val minX: Long,
        /** Largest x. */
        public val maxX: Long,
        /** Smallest y. */
        public val minY: Long,
        /** Largest y. */
        public val maxY: Long,
    ) : SpawnPlace {
        init {
            require(minX <= maxX && minY <= maxY) { "The smallest position must not be larger than the largest" }
        }
    }
}

/** A "When" or "And if" block: something that is true or false on each tick. */
public sealed interface Condition {
    /** Every tick. */
    public data object Always : Condition

    /** The first tick of play. */
    public data object GameStarts : Condition

    /** Once every [seconds] seconds, at the end of each period. */
    public data class EverySeconds(
        /** Period, from 1 second to one day. */
        public val seconds: Long,
    ) : Condition {
        init {
            require(seconds in 1..MAX_SECONDS) { "Choose from 1 to $MAX_SECONDS seconds" }
        }
    }

    /** This object overlaps an object tagged [tag]. */
    public data class Touching(
        /** Tag of the other object. */
        public val tag: String,
    ) : Condition

    /** A finger or click went down on this object. */
    public data object Tapped : Condition

    /** Input action [action] is held. */
    public data class KeyHeld(
        /** Action ID, for example [StandardActions.RIGHT]. */
        public val action: String,
    ) : Condition

    /** Input action [action] went down this tick. */
    public data class KeyPressed(
        /** Action ID. */
        public val action: String,
    ) : Condition

    /** The [target]'s number compares to [value]. */
    public data class NumberIs(
        /** Object holding the number. */
        public val target: Target,
        /** How to compare. */
        public val comparison: Comparison,
        /** Value to compare with. */
        public val value: Long,
    ) : Condition

    /**
     * This object is wholly outside the play area: a [width] × [height] box centred on the first active camera (or on
     * the scene's origin without one), shrunk by its zoom. The box is the same on every screen, so play stays the same
     * everywhere.
     */
    public data class LeftArea(
        /** Width of the play area in world units. */
        public val width: Double = 40.0,
        /** Height of the play area in world units. */
        public val height: Double = 24.0,
    ) : Condition {
        init {
            require(width.isFinite() && height.isFinite() && width > 0.0 && height > 0.0 && width <= MAX_AREA && height <= MAX_AREA) {
                "Choose a play area from 1 to ${MAX_AREA.toLong()} units"
            }
        }
    }

    /** This object's body stood on a solid object after the last moment (see [Body]). */
    public data object OnGround : Condition

    /** The number of objects tagged [tag] compares to [value]. */
    public data class CountIs(
        /** Tag to count. */
        public val tag: String,
        /** How to compare. */
        public val comparison: Comparison,
        /** Value to compare with. */
        public val value: Long,
    ) : Condition

    /** True once, [seconds] seconds after the scene starts (#136), for timed events such as a door opening. */
    public data class AfterSeconds(
        /** Seconds after the start, from 1 to a day. */
        public val seconds: Long,
    ) : Condition {
        init {
            require(seconds in 1..MAX_SECONDS) { "Choose from 1 to $MAX_SECONDS seconds" }
        }
    }

    /** This object lost hearts in the last moment (see [Health]): true once per hit, for sounds and effects. */
    public data object WasHurt : Condition

    /** The [target]'s hearts (see [Health]) compare to [value]; "= 0" means out of hearts. */
    public data class HealthIs(
        /** Object with health. */
        public val target: Target,
        /** How to compare. */
        public val comparison: Comparison,
        /** Hearts to compare with. */
        public val value: Long,
    ) : Condition
}

/** A "Do" block. */
public sealed interface Action {
    /** Moves this object in [direction] at [speed] world units per second. */
    public data class Move(
        /** Direction. */
        public val direction: Direction,
        /** Units per second, from 0 to 1000. */
        public val speed: Double,
    ) : Action {
        init {
            require(speed.isFinite() && speed >= 0.0 && speed <= MAX_SPEED) { "Choose a speed from 0 to $MAX_SPEED" }
        }
    }

    /** Adds [by] (which may be negative) to the [target]'s number. */
    public data class ChangeNumber(
        /** Object holding the number. */
        public val target: Target,
        /** Amount to add. */
        public val by: Long,
    ) : Action

    /** Sets the [target]'s number to [to]. */
    public data class SetNumber(
        /** Object holding the number. */
        public val target: Target,
        /** New value. */
        public val to: Long,
    ) : Action

    /** Sets the [target]'s number to a random whole number from [min] to [max], from the seeded generator. */
    public data class SetRandomNumber(
        /** Object holding the number. */
        public val target: Target,
        /** Smallest possible number. */
        public val min: Long,
        /** Largest possible number. */
        public val max: Long,
    ) : Action {
        init {
            require(min <= max) { "The smallest number must not be larger than the largest" }
        }
    }

    /** Adds [from]'s number to the [target]'s number, for income such as "add Income to Coins every second". */
    public data class AddNumber(
        /** Object whose number grows. */
        public val target: Target,
        /** Object whose number is added. */
        public val from: Target,
    ) : Action

    /** Sets the [target]'s text to [text]. */
    public data class SetText(
        /** Object with text. */
        public val target: Target,
        /** New text. */
        public val text: String,
    ) : Action

    /** Sets the [target]'s text to [prefix] followed by its number, for labels such as "Score: 3". */
    public data class ShowNumber(
        /** Object with both a number and a text. */
        public val target: Target,
        /** Text before the number. */
        public val prefix: String,
    ) : Action

    /** Removes this object (and its children) at the end of the tick. */
    public data object RemoveSelf : Action

    /**
     * Makes a copy of the object tagged [tag] (preferably a template) at [place] after the tick. The copy runs its own
     * rules; with a [direction] it keeps moving that way at [speed] units per second.
     */
    public data class Spawn(
        /** Tag of the object to copy. */
        public val tag: String,
        /** Where the copy appears. */
        public val place: SpawnPlace = SpawnPlace.Self,
        /** Direction the copy keeps moving in, or `null` to stay put. */
        public val direction: Direction? = null,
        /** Units per second, from 0 to 1000. */
        public val speed: Double = 0.0,
    ) : Action {
        init {
            require(speed.isFinite() && speed >= 0.0 && speed <= MAX_SPEED) { "Choose a speed from 0 to $MAX_SPEED" }
        }
    }

    /** If this object's body is on the ground, sets its speed up to [speed] units per second. */
    public data class Jump(
        /** Units per second, from 0 to 1000. */
        public val speed: Double,
    ) : Action {
        init {
            require(speed.isFinite() && speed >= 0.0 && speed <= MAX_SPEED) { "Choose a speed from 0 to $MAX_SPEED" }
        }
    }

    /**
     * Sets this object's body speed in [direction] to [speed] units per second, for launch pads, knock-back and dashes.
     * The speed on the other axis is unchanged.
     */
    public data class SetSpeed(
        /** Direction. */
        public val direction: Direction,
        /** Units per second, from 0 to 1000. */
        public val speed: Double,
    ) : Action {
        init {
            require(speed.isFinite() && speed >= 0.0 && speed <= MAX_SPEED) { "Choose a speed from 0 to $MAX_SPEED" }
        }
    }

    /**
     * A test purchase (C12): after the moment, players ask "Buy [product] for $price?", labelled "TEST PURCHASE: no
     * money is charged". If the player buys, [amount] is added to the [target]'s number, such as coins or lives.
     */
    public data class TestPurchase(
        /** What is sold, as players see it. */
        public val product: String,
        /** Price shown, in cents; no money is ever charged. */
        public val priceCents: Long,
        /** Object whose number grows when bought. */
        public val target: Target,
        /** Amount added to that number. */
        public val amount: Long,
    ) : Action {
        init {
            require(product.isNotBlank() && product.length <= MAX_PRODUCT) { "Name the product in 1 to $MAX_PRODUCT characters" }
            require(priceCents in 0..MAX_PRICE_CENTS) { "Choose a price from $0.00 to $999.99" }
        }
    }

    /** Switches the game to scene [sceneId] at the end of the tick; the new scene starts fresh. */
    public data class GoToScene(
        /** ID of the scene to go to. */
        public val sceneId: String,
    ) : Action

    /**
     * Shows a box with [text] said by [speaker] after the moment (#136). The game waits while it shows; a tap or Jump
     * closes it. Lines asked for together show one after another.
     */
    public data class Say(
        /** Who speaks; may be empty. */
        public val speaker: String,
        /** What they say. */
        public val text: String,
    ) : Action {
        init {
            require(speaker.length <= MAX_SPEAKER) { "Name the speaker in at most $MAX_SPEAKER characters" }
            require(text.isNotBlank() && text.length <= MAX_LINE) { "Write 1 to $MAX_LINE characters to say" }
        }
    }

    /**
     * Saves this object's place as the scene's checkpoint (#136): when the scene starts again, the player starts there.
     * The checkpoint lasts until the game goes to another scene.
     */
    public data object SaveCheckpoint : Action

    /** Plays [sound] after the moment (#134). Sound never changes the game, so it plays the same muted. */
    public data class PlaySound(
        /** The sound's settings. */
        public val sound: SoundEffect,
    ) : Action

    /** Shows a [ScreenEffect] after the moment: shake, flash, burst or blink (#134). Effects never change the game. */
    public data class ShowEffect(
        /** The effect. */
        public val effect: ScreenEffect,
    ) : Action {
        init {
            when (effect) {
                is ScreenEffect.Shake -> {
                    require(effect.strength in 1..MAX_SHAKE) { "Choose a strength from 1 to $MAX_SHAKE" }
                    requireSeconds(effect.seconds)
                }

                is ScreenEffect.Flash -> {
                    requireSeconds(effect.seconds)
                }

                is ScreenEffect.Burst -> {
                    require(effect.count in 1..MAX_BURST) { "Choose from 1 to $MAX_BURST pieces" }
                }

                is ScreenEffect.Blink -> {
                    requireSeconds(effect.seconds)
                }
            }
        }
    }

    /**
     * Takes [amount] hearts from the [target]'s [Health] after the moment, unless it is still safe after a hit. A hit
     * knocks a body back and keeps it safe for a moment while it blinks. Nothing happens to an object without health.
     */
    public data class TakeDamage(
        /** Object that is hurt. */
        public val target: Target,
        /** Hearts taken. */
        public val amount: Long,
    ) : Action {
        init {
            require(amount in 1..Health.MAX_HEARTS) { "Choose from 1 to ${Health.MAX_HEARTS} hearts" }
        }
    }

    /** Gives back [amount] hearts to the [target]'s [Health], never past its most hearts. */
    public data class Heal(
        /** Object that heals. */
        public val target: Target,
        /** Hearts given back. */
        public val amount: Long,
    ) : Action {
        init {
            require(amount in 1..Health.MAX_HEARTS) { "Choose from 1 to ${Health.MAX_HEARTS} hearts" }
        }
    }
}

private fun requireSeconds(seconds: Double) {
    require(seconds.isFinite() && seconds >= MIN_EFFECT_SECONDS && seconds <= MAX_EFFECT_SECONDS) {
        "Choose from 0.1 to $MAX_EFFECT_SECONDS seconds"
    }
}

/** A visual rule: When [condition], and if every one of [alsoIf], do [actions] in order. Checked every tick. */
public data class Rule(
    /** The "When" block. */
    public val condition: Condition,
    /** "And if" blocks; all must be true. */
    public val alsoIf: List<Condition> = emptyList(),
    /** "Do" blocks, run in order. */
    public val actions: List<Action> = emptyList(),
)

/** One of an object's rules as the editor shows it. */
public sealed interface RuleItem {
    /** A rule made of blocks. */
    public data class Blocks(
        /** The rule. */
        public val rule: Rule,
    ) : RuleItem

    /** A rule written by another tool or an agent that is not made of blocks; kept exactly as it is. */
    public data class Advanced(
        /** The handler, unchanged. */
        public val handler: Handler,
    ) : RuleItem
}

/** Which part of a rule a block is in. */
public enum class BlockPart {
    /** The "When" block (index 0) or an "And if" block (index 1 and up). */
    Condition,

    /** A "Do" block. */
    Action,
}

/** Where a block sits: rule number, part and position within the part. */
public data class BlockLocation(
    /** Rule index on the object. */
    public val rule: Int,
    /** Condition or action. */
    public val part: BlockPart,
    /** Position: for conditions 0 is "When" and 1.. are "And if"; for actions the "Do" position. */
    public val index: Int,
)

/**
 * The friendly block vocabulary of the standard engine, compiled to and from `core/program` handlers so visual
 * rules, advanced tools and agents share one executable model.
 *
 * A rule compiles to an every-tick handler containing one `if`. Every node of a block carries the block's node ID
 * (`rule<i>.if<k>` or `rule<i>.do<k>`) and its description, so diagnostics and faults point at the block. Decompiling
 * recognises a handler as blocks only when compiling the recognised rule reproduces it exactly; anything else is an
 * [RuleItem.Advanced] rule and is kept unchanged.
 */
public object RuleBlocks {
    /** Compiles [rules], in order. */
    public fun compile(rules: List<Rule>): List<Handler> = rules.mapIndexed { index, rule -> compile(rule, index) }

    /** Compiles [items], keeping advanced rules unchanged. */
    public fun compileItems(items: List<RuleItem>): List<Handler> =
        items.mapIndexed { index, item ->
            when (item) {
                is RuleItem.Blocks -> compile(item.rule, index)
                is RuleItem.Advanced -> item.handler
            }
        }

    /**
     * The editor's view of [handlers]: blocks where a handler is exactly a compiled rule, advanced otherwise. The rule
     * number is read from the handler's own node ID, so rules stay blocks when others are added or removed around
     * them; [compileItems] renumbers by position.
     */
    public fun decompile(handlers: List<Handler>): List<RuleItem> =
        handlers.map { handler ->
            val index =
                RULE_ID
                    .matchEntire(handler.source.nodeId)
                    ?.groupValues
                    ?.get(1)
                    ?.toIntOrNull()
            val rule = index?.let { i -> recognise(handler)?.takeIf { compile(it, i) == handler } }
            rule?.let { RuleItem.Blocks(it) } ?: RuleItem.Advanced(handler)
        }

    /** The block a program node ID belongs to, or `null` for nodes outside blocks. */
    public fun locate(nodeId: String): BlockLocation? {
        val match = BLOCK_ID.matchEntire(nodeId) ?: return null
        val (rule, part, index) = match.destructured
        return BlockLocation(
            rule.toIntOrNull() ?: return null,
            if (part == "if") BlockPart.Condition else BlockPart.Action,
            index.toIntOrNull() ?: return null,
        )
    }

    /** Plain-language description of a condition block. */
    public fun describe(condition: Condition): String =
        when (condition) {
            Condition.Always -> "Every moment"
            Condition.GameStarts -> "Game starts"
            is Condition.EverySeconds -> if (condition.seconds == 1L) "Every second" else "Every ${condition.seconds} seconds"
            is Condition.Touching -> "Touching ${condition.tag}"
            Condition.Tapped -> "Tapped"
            is Condition.KeyHeld -> "Holding ${actionName(condition.action)}"
            is Condition.KeyPressed -> "Pressed ${actionName(condition.action)}"
            is Condition.NumberIs -> "${possessive(condition.target)} number ${condition.comparison.symbol} ${condition.value}"
            is Condition.CountIs -> "Count of ${condition.tag} ${condition.comparison.symbol} ${condition.value}"
            is Condition.LeftArea -> "Left the play area (${number(condition.width)} × ${number(condition.height)})"
            Condition.OnGround -> "On the ground"
            is Condition.HealthIs -> "${possessive(condition.target)} hearts ${condition.comparison.symbol} ${condition.value}"
            Condition.WasHurt -> "Was hurt"
            is Condition.AfterSeconds -> if (condition.seconds == 1L) "After 1 second" else "After ${condition.seconds} seconds"
        }

    /**
     * Plain-language description of an action block. [scenes] names the project's scenes for "Go to scene"; without
     * them the scene ID is shown.
     */
    public fun describe(
        action: Action,
        scenes: List<SceneDoc> = emptyList(),
    ): String =
        when (action) {
            is Action.Move -> {
                "Move ${action.direction.label} at ${number(action.speed)} per second"
            }

            is Action.ChangeNumber -> {
                if (action.by >= 0) "Add ${action.by} to ${name(action.target)}" else "Take ${-action.by} from ${name(action.target)}"
            }

            is Action.SetNumber -> {
                "Set ${possessive(action.target)} number to ${action.to}"
            }

            is Action.SetRandomNumber -> {
                "Set ${possessive(action.target)} number to a random number from ${action.min} to ${action.max}"
            }

            is Action.AddNumber -> {
                "Add ${possessive(action.from)} number to ${name(action.target)}"
            }

            is Action.SetText -> {
                "Set ${possessive(action.target)} text to \"${action.text}\""
            }

            is Action.ShowNumber -> {
                "Show ${possessive(action.target)} number as \"${action.prefix}n\""
            }

            Action.RemoveSelf -> {
                "Remove this object"
            }

            is Action.Spawn -> {
                val at =
                    when (val place = action.place) {
                        SpawnPlace.Self -> "this object"
                        is SpawnPlace.Tagged -> place.tag
                        is SpawnPlace.Position -> "(${number(place.x)}, ${number(place.y)})"
                        is SpawnPlace.RandomArea -> "a random spot"
                    }
                val moving =
                    action.direction?.takeIf { action.speed > 0.0 }?.let {
                        ", moving ${it.label} at ${number(
                            action.speed,
                        )} per second"
                    }
                "Spawn a copy of ${action.tag} at $at${moving.orEmpty()}"
            }

            is Action.Jump -> {
                "Jump at ${number(action.speed)} per second"
            }

            is Action.SetSpeed -> {
                "Set speed ${action.direction.label} to ${number(action.speed)} per second"
            }

            is Action.TestPurchase -> {
                "Test purchase \"${action.product}\" for ${price(action.priceCents)}, then add ${action.amount} to ${name(action.target)}"
            }

            is Action.GoToScene -> {
                when {
                    scenes.isEmpty() -> "Go to scene ${action.sceneId}"
                    else -> scenes.firstOrNull { it.id == action.sceneId }?.let { "Go to scene ${it.name}" } ?: "Go to a removed scene"
                }
            }

            is Action.PlaySound -> {
                describe(action.sound)
            }

            is Action.ShowEffect -> {
                when (val effect = action.effect) {
                    is ScreenEffect.Shake -> "Shake the camera (strength ${effect.strength}) for ${seconds(effect.seconds)}"
                    is ScreenEffect.Flash -> "Flash the screen for ${seconds(effect.seconds)}"
                    is ScreenEffect.Burst -> "Burst ${effect.count} pieces from this object"
                    is ScreenEffect.Blink -> "Blink this object for ${seconds(effect.seconds)}"
                }
            }

            is Action.TakeDamage -> {
                "Take ${hearts(action.amount)} from ${name(action.target)}"
            }

            is Action.Say -> {
                if (action.speaker.isBlank()) "Say \"${action.text}\"" else "${action.speaker} says \"${action.text}\""
            }

            Action.SaveCheckpoint -> {
                "Save a checkpoint here"
            }

            is Action.Heal -> {
                "Give ${hearts(action.amount)} back to ${name(action.target)}"
            }
        }

    /** Plain-language description of a sound, as in "Play the Coin sound, 2 higher". */
    public fun describe(sound: SoundEffect): String {
        val changes =
            listOfNotNull(
                when {
                    sound.pitch > 0 -> "${sound.pitch} higher"
                    sound.pitch < 0 -> "${-sound.pitch} lower"
                    else -> null
                },
                if (sound.length != 100L) "${sound.length}% long" else null,
                if (sound.crunch > 0) "crunch ${sound.crunch}" else null,
                if (sound.variation > 0) "variation ${sound.variation}" else null,
            )
        return "Play the ${sound.preset.label} sound" + if (changes.isEmpty()) "" else ", ${changes.joinToString()}"
    }

    private fun hearts(count: Long) = if (count == 1L) "1 heart" else "$count hearts"

    private fun seconds(value: Double) = if (value == 1.0) "1 second" else "${number(value)} seconds"

    private fun compile(
        rule: Rule,
        index: Int,
    ): Handler {
        val conditions = listOf(rule.condition) + rule.alsoIf
        val combined =
            conditions
                .mapIndexed { k, condition -> condition(condition, SourceRef("rule$index.if$k", describe(condition))) }
                .reduceIndexed { k, left, right -> Expr.Binary(BinaryOp.And, left, right, SourceRef("rule$index.and$k", "and")) }
        val actions = rule.actions.mapIndexed { k, action -> action(action, SourceRef("rule$index.do$k", describe(action))) }
        val body = Stmt.If(combined, actions, emptyList(), SourceRef("rule$index.when", "When"))
        return Handler(Trigger.EveryTick, listOf(body), SourceRef("rule$index", "When ${describe(rule.condition).lowercase()}"))
    }

    private fun condition(
        condition: Condition,
        s: SourceRef,
    ): Expr =
        when (condition) {
            Condition.Always -> {
                Expr.Literal(BoolValue(true), s)
            }

            // The world counts ticks from 1: the first tick rules see is tick 1.
            Condition.GameStarts -> {
                Expr.Binary(BinaryOp.Equal, tick(s), int(1, s), s)
            }

            is Condition.EverySeconds -> {
                val period = condition.seconds * TICKS_PER_SECOND
                Expr.Binary(BinaryOp.Equal, Expr.Binary(BinaryOp.Remainder, tick(s), int(period, s), s), int(0, s), s)
            }

            is Condition.Touching -> {
                call("touching", s, text(condition.tag, s))
            }

            Condition.Tapped -> {
                call("tapped", s)
            }

            is Condition.KeyHeld -> {
                call("isDown", s, text(condition.action, s))
            }

            is Condition.KeyPressed -> {
                call("wasPressed", s, text(condition.action, s))
            }

            is Condition.NumberIs -> {
                Expr.Binary(condition.comparison.op, number(condition.target, s), int(condition.value, s), s)
            }

            is Condition.CountIs -> {
                Expr.Binary(condition.comparison.op, call("countTagged", s, text(condition.tag, s)), int(condition.value, s), s)
            }

            is Condition.LeftArea -> {
                call("leftArea", s, Expr.Literal(DecimalValue(condition.width), s), Expr.Literal(DecimalValue(condition.height), s))
            }

            Condition.OnGround -> {
                call(ON_GROUND, s)
            }

            Condition.WasHurt -> {
                call(WAS_HURT, s)
            }

            is Condition.AfterSeconds -> {
                Expr.Binary(BinaryOp.Equal, tick(s), int(condition.seconds * TICKS_PER_SECOND, s), s)
            }

            is Condition.HealthIs -> {
                // Checked for health first: reading hearts an object does not have would stop all its rules for good.
                val who = target(condition.target, s)
                Expr.Binary(
                    BinaryOp.And,
                    call(HAS_HEALTH, s, who),
                    Expr.Binary(condition.comparison.op, Expr.GetProperty(who, HEALTH_CURRENT, s), int(condition.value, s), s),
                    s,
                )
            }
        }

    private fun action(
        action: Action,
        s: SourceRef,
    ): Stmt =
        when (action) {
            is Action.Move -> {
                val step =
                    Expr.Binary(
                        BinaryOp.Divide,
                        Expr.Literal(DecimalValue(action.speed), s),
                        Expr.Literal(DecimalValue(TICKS_PER_SECOND.toDouble()), s),
                        s,
                    )
                val current = Expr.GetProperty(Expr.Self(s), action.direction.property, s)
                val op = if (action.direction.positive) BinaryOp.Add else BinaryOp.Subtract
                Stmt.SetProperty(Expr.Self(s), action.direction.property, Expr.Binary(op, current, step, s), s)
            }

            is Action.ChangeNumber -> {
                Stmt.SetProperty(
                    target(action.target, s),
                    NUMBER,
                    Expr.Binary(BinaryOp.Add, number(action.target, s), int(action.by, s), s),
                    s,
                )
            }

            is Action.SetNumber -> {
                Stmt.SetProperty(target(action.target, s), NUMBER, int(action.to, s), s)
            }

            is Action.SetRandomNumber -> {
                Stmt.SetProperty(target(action.target, s), NUMBER, call("random", s, int(action.min, s), int(action.max, s)), s)
            }

            is Action.AddNumber -> {
                Stmt.SetProperty(
                    target(action.target, s),
                    NUMBER,
                    Expr.Binary(BinaryOp.Add, number(action.target, s), number(action.from, s), s),
                    s,
                )
            }

            is Action.SetText -> {
                Stmt.SetProperty(target(action.target, s), TEXT, text(action.text, s), s)
            }

            is Action.ShowNumber -> {
                Stmt.SetProperty(
                    target(action.target, s),
                    TEXT,
                    Expr.Binary(BinaryOp.Add, text(action.prefix, s), call("textOf", s, number(action.target, s)), s),
                    s,
                )
            }

            Action.RemoveSelf -> {
                Stmt.Destroy(Expr.Self(s), s)
            }

            is Action.Spawn -> {
                val (x, y) = spawnPosition(action.place, s)
                val parts = listOf(text(SpawnRequest.header(action) + "\n", s), x, text("\n", s), y)
                Stmt.RequestEffect(SPAWN, parts.reduce { left, right -> Expr.Binary(BinaryOp.Add, left, right, s) }, s)
            }

            is Action.Jump -> {
                val up = Stmt.SetProperty(Expr.Self(s), BODY_VY, Expr.Literal(DecimalValue(-action.speed), s), s)
                Stmt.If(call(ON_GROUND, s), listOf(up), emptyList(), s)
            }

            is Action.SetSpeed -> {
                val property = if (action.direction.property == "x") BODY_VX else BODY_VY
                val speed = if (action.direction.positive) action.speed else -action.speed
                Stmt.SetProperty(Expr.Self(s), property, Expr.Literal(DecimalValue(speed), s), s)
            }

            is Action.TestPurchase -> {
                Stmt.RequestEffect(PURCHASE, text(PurchaseRequest.header(action), s), s)
            }

            is Action.GoToScene -> {
                Stmt.RequestEffect(GO_TO_SCENE, text(action.sceneId, s), s)
            }

            is Action.PlaySound -> {
                Stmt.RequestEffect(SOUND, text(action.sound.encode(), s), s)
            }

            is Action.ShowEffect -> {
                val header = text(ScreenEffect.encode(action.effect), s)
                if (action.effect is ScreenEffect.Burst) {
                    // A burst records where the object is now: a collected coin is removed before players draw it.
                    val (x, y) = spawnPosition(SpawnPlace.Self, s)
                    val parts = listOf(header, text("\n", s), x, text("\n", s), y)
                    Stmt.RequestEffect(SCREEN, parts.reduce { left, right -> Expr.Binary(BinaryOp.Add, left, right, s) }, s)
                } else {
                    Stmt.RequestEffect(SCREEN, header, s)
                }
            }

            is Action.TakeDamage -> {
                ask(HEALTH_DAMAGE, action.target, action.amount, s)
            }

            is Action.Say -> {
                Stmt.RequestEffect(SAY, text(DialogueLine.encode(DialogueLine(action.speaker, action.text)), s), s)
            }

            Action.SaveCheckpoint -> {
                // Where the object is when the rule runs: the request is acted on after the moment.
                val (x, y) = spawnPosition(SpawnPlace.Self, s)
                Stmt.RequestEffect(CHECKPOINT, Expr.Binary(BinaryOp.Add, Expr.Binary(BinaryOp.Add, x, text("\n", s), s), y, s), s)
            }

            is Action.Heal -> {
                ask(HEALTH_HEALING, action.target, action.amount, s)
            }
        }

    /**
     * Adds [amount] to the damage or healing [property] the target's health applies after the rules. The object is
     * checked for health first, so hurting an object without hearts does nothing instead of stopping the rule.
     */
    private fun ask(
        property: String,
        target: Target,
        amount: Long,
        s: SourceRef,
    ): Stmt {
        val who = target(target, s)
        val add = Stmt.SetProperty(who, property, Expr.Binary(BinaryOp.Add, Expr.GetProperty(who, property, s), int(amount, s), s), s)
        return Stmt.If(call(HAS_HEALTH, s, who), listOf(add), emptyList(), s)
    }

    /** Extracts a candidate rule from a handler's shape; [decompile] then verifies it compiles back exactly. */
    private fun recognise(handler: Handler): Rule? {
        if (handler.trigger != Trigger.EveryTick) return null
        val body = handler.body.singleOrNull() as? Stmt.If ?: return null
        if (body.otherwise.isNotEmpty()) return null
        val conditions = flatten(body.condition).map { recogniseCondition(it) ?: return null }
        val actions = body.then.map { recogniseAction(it) ?: return null }
        return Rule(conditions.first(), conditions.drop(1), actions)
    }

    // A "hearts" condition is itself `hasHealth(t) and …`, so it stays one condition.
    private fun flatten(expr: Expr): List<Expr> =
        if (expr is Expr.Binary && expr.op == BinaryOp.And && !expr.left.isCall(HAS_HEALTH)) {
            flatten(expr.left) + expr.right
        } else {
            listOf(expr)
        }

    private fun recogniseCondition(expr: Expr): Condition? =
        runCatching {
            when {
                expr is Expr.Literal && expr.value == BoolValue(true) -> {
                    Condition.Always
                }

                expr.isCall("tapped") -> {
                    Condition.Tapped
                }

                expr.isCall(ON_GROUND) -> {
                    Condition.OnGround
                }

                expr.isCall(WAS_HURT) -> {
                    Condition.WasHurt
                }

                expr.isCall("touching") -> {
                    Condition.Touching(expr.textArgument())
                }

                expr.isCall("isDown") -> {
                    Condition.KeyHeld(expr.textArgument())
                }

                expr.isCall("wasPressed") -> {
                    Condition.KeyPressed(expr.textArgument())
                }

                expr.isCall("leftArea") -> {
                    val (width, height) = (expr as Expr.CallHost).arguments.map { ((it as Expr.Literal).value as DecimalValue).value }
                    Condition.LeftArea(width, height)
                }

                expr is Expr.Binary && expr.op == BinaryOp.And && expr.left.isCall(HAS_HEALTH) -> {
                    (recogniseComparison(expr.right as Expr.Binary) as? Condition.HealthIs)
                }

                expr is Expr.Binary -> {
                    recogniseComparison(expr)
                }

                else -> {
                    null
                }
            }
        }.getOrNull()

    private fun recogniseComparison(expr: Expr.Binary): Condition? {
        val left = expr.left
        val right = (expr.right as? Expr.Literal)?.value as? IntegerValue ?: return null
        if (expr.op == BinaryOp.Equal && left.isCall("tick")) {
            return if (right.value == 1L) Condition.GameStarts else Condition.AfterSeconds(right.value / TICKS_PER_SECOND)
        }
        if (expr.op == BinaryOp.Equal && left is Expr.Binary && left.op == BinaryOp.Remainder) {
            val period = (left.right as? Expr.Literal)?.value as? IntegerValue ?: return null
            return Condition.EverySeconds(period.value / TICKS_PER_SECOND)
        }
        val comparison = Comparison.entries.firstOrNull { it.op == expr.op } ?: return null
        return when {
            left is Expr.GetProperty && left.property == NUMBER -> {
                Condition.NumberIs(
                    recogniseTarget(left.entity) ?: return null,
                    comparison,
                    right.value,
                )
            }

            left.isCall("countTagged") -> {
                Condition.CountIs(left.textArgument(), comparison, right.value)
            }

            left is Expr.GetProperty && left.property == HEALTH_CURRENT -> {
                Condition.HealthIs(recogniseTarget(left.entity) ?: return null, comparison, right.value)
            }

            else -> {
                null
            }
        }
    }

    private fun recogniseAction(stmt: Stmt): Action? =
        runCatching {
            when {
                stmt is Stmt.Destroy -> {
                    Action.RemoveSelf
                }

                stmt is Stmt.If && stmt.condition.isCall(HAS_HEALTH) -> {
                    val add = stmt.then.single() as Stmt.SetProperty
                    val target = recogniseTarget(add.entity) ?: return@runCatching null
                    val amount = (((add.value as Expr.Binary).right as Expr.Literal).value as IntegerValue).value
                    when (add.property) {
                        HEALTH_DAMAGE -> Action.TakeDamage(target, amount)
                        HEALTH_HEALING -> Action.Heal(target, amount)
                        else -> null
                    }
                }

                stmt is Stmt.RequestEffect && stmt.effect == SAY -> {
                    DialogueLine.decode(((stmt.payload as Expr.Literal).value as TextValue).value)?.let { Action.Say(it.speaker, it.text) }
                }

                stmt is Stmt.RequestEffect && stmt.effect == CHECKPOINT -> {
                    Action.SaveCheckpoint
                }

                stmt is Stmt.RequestEffect && stmt.effect == SOUND -> {
                    SoundEffect.decode(((stmt.payload as Expr.Literal).value as TextValue).value)?.let(Action::PlaySound)
                }

                stmt is Stmt.RequestEffect && stmt.effect == SCREEN -> {
                    var first = stmt.payload
                    while (first is Expr.Binary) first = first.left
                    ScreenEffect.decode(((first as Expr.Literal).value as TextValue).value)?.let(Action::ShowEffect)
                }

                stmt is Stmt.If -> {
                    val up = stmt.then.single() as Stmt.SetProperty
                    if (!stmt.condition.isCall(ON_GROUND) || up.property != BODY_VY) return@runCatching null
                    Action.Jump(-((up.value as Expr.Literal).value as DecimalValue).value)
                }

                stmt is Stmt.SetProperty && (stmt.property == BODY_VX || stmt.property == BODY_VY) -> {
                    val speed = ((stmt.value as Expr.Literal).value as DecimalValue).value
                    // Left or up at speed 0 compiles to -0.0, which only the sign of 1 / speed tells from 0.0.
                    val positive = speed > 0.0 || (speed == 0.0 && 1.0 / speed > 0.0)
                    val axis = if (stmt.property == BODY_VX) "x" else "y"
                    Action.SetSpeed(Direction.entries.first { it.property == axis && it.positive == positive }, abs(speed))
                }

                stmt is Stmt.RequestEffect && stmt.effect == SPAWN -> {
                    var first = stmt.payload
                    while (first is Expr.Binary) first = first.left
                    SpawnRequest.action(((first as Expr.Literal).value as TextValue).value.removeSuffix("\n"))
                }

                stmt is Stmt.RequestEffect && stmt.effect == PURCHASE -> {
                    PurchaseRequest.action(((stmt.payload as Expr.Literal).value as TextValue).value)
                }

                stmt is Stmt.RequestEffect && stmt.effect == GO_TO_SCENE -> {
                    Action.GoToScene(((stmt.payload as Expr.Literal).value as TextValue).value)
                }

                stmt is Stmt.SetProperty && stmt.property == NUMBER -> {
                    val target = recogniseTarget(stmt.entity) ?: return@runCatching null
                    val value = stmt.value
                    when {
                        value is Expr.Literal -> {
                            Action.SetNumber(target, (value.value as IntegerValue).value)
                        }

                        value.isCall("random") -> {
                            val (min, max) = (value as Expr.CallHost).arguments.map { ((it as Expr.Literal).value as IntegerValue).value }
                            Action.SetRandomNumber(target, min, max)
                        }

                        value is Expr.Binary && value.right is Expr.GetProperty -> {
                            Action.AddNumber(target, recogniseTarget((value.right as Expr.GetProperty).entity) ?: return@runCatching null)
                        }

                        value is Expr.Binary -> {
                            Action.ChangeNumber(target, ((value.right as Expr.Literal).value as IntegerValue).value)
                        }

                        else -> {
                            null
                        }
                    }
                }

                stmt is Stmt.SetProperty && stmt.property == TEXT && stmt.value is Expr.Literal -> {
                    val value = stmt.value as Expr.Literal
                    Action.SetText(
                        recogniseTarget(stmt.entity) ?: return@runCatching null,
                        (value.value as TextValue).value,
                    )
                }

                stmt is Stmt.SetProperty && stmt.property == TEXT -> {
                    val value = stmt.value as Expr.Binary
                    Action.ShowNumber(
                        recogniseTarget(stmt.entity) ?: return@runCatching null,
                        ((value.left as Expr.Literal).value as TextValue).value,
                    )
                }

                stmt is Stmt.SetProperty && (stmt.property == "x" || stmt.property == "y") -> {
                    val value = stmt.value as Expr.Binary
                    val positive = value.op == BinaryOp.Add
                    val direction = Direction.entries.first { it.property == stmt.property && it.positive == positive }
                    val speed = (((value.right as Expr.Binary).left as Expr.Literal).value as DecimalValue).value
                    Action.Move(direction, speed)
                }

                else -> {
                    null
                }
            }
        }.getOrNull()

    private fun recogniseTarget(expr: Expr): Target? =
        when {
            expr is Expr.Self -> Target.Self
            expr.isCall("firstTagged") -> Target.Tagged(expr.textArgument())
            else -> null
        }

    private fun Expr.isCall(name: String): Boolean = this is Expr.CallHost && function == name

    private fun Expr.textArgument(): String = (((this as Expr.CallHost).arguments.single() as Expr.Literal).value as TextValue).value

    private fun target(
        target: Target,
        s: SourceRef,
    ): Expr =
        when (target) {
            Target.Self -> Expr.Self(s)
            is Target.Tagged -> call("firstTagged", s, text(target.tag, s))
        }

    private fun number(
        target: Target,
        s: SourceRef,
    ): Expr = Expr.GetProperty(target(target, s), NUMBER, s)

    private fun tick(s: SourceRef) = call("tick", s)

    /** The x and y of a spawn place, as text expressions joined into the effect payload. */
    private fun spawnPosition(
        place: SpawnPlace,
        s: SourceRef,
    ): Pair<Expr, Expr> {
        fun decimal(expr: Expr) = call("decimalText", s, expr)

        fun whole(
            min: Long,
            max: Long,
        ) = call("textOf", s, call("random", s, int(min, s), int(max, s)))
        return when (place) {
            SpawnPlace.Self -> {
                decimal(call("worldX", s, Expr.Self(s))) to decimal(call("worldY", s, Expr.Self(s)))
            }

            is SpawnPlace.Tagged -> {
                val other = call("firstTagged", s, text(place.tag, s))
                decimal(call("worldX", s, other)) to decimal(call("worldY", s, other))
            }

            is SpawnPlace.Position -> {
                decimal(Expr.Literal(DecimalValue(place.x), s)) to decimal(Expr.Literal(DecimalValue(place.y), s))
            }

            is SpawnPlace.RandomArea -> {
                whole(place.minX, place.maxX) to whole(place.minY, place.maxY)
            }
        }
    }

    private fun call(
        name: String,
        s: SourceRef,
        vararg arguments: Expr,
    ) = Expr.CallHost(name, arguments.toList(), s)

    private fun int(
        value: Long,
        s: SourceRef,
    ) = Expr.Literal(IntegerValue(value), s)

    private fun text(
        value: String,
        s: SourceRef,
    ) = Expr.Literal(TextValue(value), s)

    private fun actionName(id: String): String = StandardActions.ALL.firstOrNull { it.first == id }?.second ?: id

    private fun name(target: Target): String =
        when (target) {
            Target.Self -> "this object"
            is Target.Tagged -> target.tag
        }

    private fun possessive(target: Target): String =
        when (target) {
            Target.Self -> "This object's"
            is Target.Tagged -> "${target.tag}'s"
        }

    private fun number(value: Double): String =
        if (value == kotlin.math.floor(value) &&
            value < 1e9
        ) {
            value.toLong().toString()
        } else {
            value.toString()
        }

    private val RULE_ID = Regex("rule(\\d+)")
    private val BLOCK_ID = Regex("rule(\\d+)\\.(if|do)(\\d+)")
    private const val NUMBER = "number"
    private const val TEXT = "text_text"
    private const val BODY_VX = "body_vx"
    private const val BODY_VY = "body_vy"
    private const val ON_GROUND = "onGround"
    private const val HEALTH_CURRENT = "health_current"

    /** Effect a "Go to scene" block requests; its payload is the scene ID. Players act on it after the tick. */
    public const val GO_TO_SCENE: String = "goToScene"

    /** Effect a "Spawn a copy" block requests; see [SpawnRequest]. Players act on it after the tick. */
    public const val SPAWN: String = "spawn"

    /** Effect a "Test purchase" block requests; see [PurchaseRequest]. Players ask to confirm it after the tick. */
    public const val PURCHASE: String = "purchase"

    /** Effect a "Say" block requests; its payload is [DialogueLine.encode]. Players show it after the tick. */
    public const val SAY: String = "say"

    /** Effect a "Save a checkpoint here" block requests; its payload is the object's x and y, one per line. */
    public const val CHECKPOINT: String = "checkpoint"

    /** Effect a "Play sound" block requests; its payload is [SoundEffect.encode]. Players play it after the tick. */
    public const val SOUND: String = "sound"

    /** Effect a shake, flash, burst or blink block requests; its payload is [ScreenEffect.encode]. */
    public const val SCREEN: String = "screen"

    /** Program property holding the damage a rule asked for this moment (see [Health]). */
    public const val HEALTH_DAMAGE: String = "health_damage"

    /** Program property holding the healing a rule asked for this moment (see [Health]). */
    public const val HEALTH_HEALING: String = "health_healing"

    /** Host function telling whether this object lost hearts in the last moment. */
    public const val WAS_HURT: String = "wasHurt"

    /** Host function telling whether an object has [Health]. */
    public const val HAS_HEALTH: String = "hasHealth"

    /** [cents] as dollars, such as $0.99. */
    public fun price(cents: Long): String = "$${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"
}

private const val TICKS_PER_SECOND = 60L
private const val MAX_SECONDS = 86_400L
private const val MAX_SPEED = 1_000.0
private const val MAX_AREA = 100_000.0
private const val MAX_PRODUCT = 60
private const val MAX_PRICE_CENTS = 99_999L
private const val MAX_SHAKE = 10L
private const val MAX_BURST = 50L
private const val MAX_EFFECT_SECONDS = 10.0
private const val MIN_EFFECT_SECONDS = 0.1
private const val MAX_SPEAKER = 40
private const val MAX_LINE = 200
