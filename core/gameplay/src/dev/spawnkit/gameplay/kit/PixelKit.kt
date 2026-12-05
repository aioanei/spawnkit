package dev.spawnkit.gameplay.kit

import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.ObjectDoc
import dev.spawnkit.editing.OperationCatalog
import dev.spawnkit.editing.OperationSpec
import dev.spawnkit.editing.Parameter
import dev.spawnkit.editing.ParameterType
import dev.spawnkit.editing.Project
import dev.spawnkit.editing.ProjectImages
import dev.spawnkit.editing.SceneDoc
import dev.spawnkit.editing.sceneParameter
import dev.spawnkit.gameplay.Action
import dev.spawnkit.gameplay.Comparison
import dev.spawnkit.gameplay.Condition
import dev.spawnkit.gameplay.Music
import dev.spawnkit.gameplay.Rule
import dev.spawnkit.gameplay.RuleBlocks
import dev.spawnkit.gameplay.RuleItem
import dev.spawnkit.gameplay.ScreenEffect
import dev.spawnkit.gameplay.SoundEffect
import dev.spawnkit.gameplay.SoundPreset
import dev.spawnkit.gameplay.StandardActions
import dev.spawnkit.gameplay.Target
import dev.spawnkit.gameplay.tagName
import dev.spawnkit.runtime.AuthoringInfo
import dev.spawnkit.runtime.ChoiceOption
import dev.spawnkit.runtime.ValueKind

/** Shelves of the pixel kit, in the order the builder shows them. */
public enum class KitCategory {
    /** Heroes and other people. */
    Characters,

    /** Creatures that send the player back to the start. */
    Enemies,

    /** Things to collect or reach: coins, keys, the goal flag. */
    Items,

    /** Ground, platforms, floors and walls. */
    Tiles,

    /** Trees, rocks, plants and houses. */
    Nature,

    /** Skies and clouds behind everything else. */
    Backgrounds,
}

/** The kind of game a kit piece is drawn for. */
public enum class KitView {
    /** Seen from the side, with gravity: platformers. */
    Side,

    /** Seen from above, without gravity: adventures and mazes. */
    TopDown,

    /** Fits either view. */
    Any,
}

/** A ready-to-play piece of the pixel kit (C20), such as a hero, a coin or a grass floor. */
public class KitPiece(
    /** Stable id, such as `coin`, also the `add_kit_piece` argument. */
    public val id: String,
    /** Name shown to creators; placed objects are named after it. */
    public val name: String,
    /** What the piece does, in plain language. */
    public val help: String,
    /** Shelf it is shown on. */
    public val category: KitCategory,
    /** The kind of game it is drawn for. */
    public val view: KitView,
    /** Its picture and thumbnail; Sky shows its hills and Night sky its stars. */
    public val sheet: PixelSheet,
    private val sizeOf: () -> Pair<Double, Double>,
    private val paintableOf: () -> Boolean = { false },
) {
    /** Whether the tile brush can paint it: a Tiles piece drawn as repeating tiles, such as brick or grass ground. */
    public val paintable: Boolean get() = paintableOf()

    /** Width of the placed piece in world units (the main object's sprite or backdrop, before the camera or labels join). */
    public val width: Double get() = sizeOf().first

    /** Height of the placed piece in world units. */
    public val height: Double get() = sizeOf().second
}

/**
 * The pixel kit's pieces and the one operation that places them, `add_kit_piece`, used by the builder's Kit shelf and by
 * agents alike (ADR-0009). A piece arrives as one undo step with its picture, its components and its rules. A hero also
 * brings a camera that follows it, and a collectible brings the label of the number it adds to, when the scene lacks them.
 */
public object PixelKit {
    private val recipes: List<Recipe> =
        listOf(
            // Characters.
            recipe(
                "hero-side",
                "Side-view hero",
                "The player seen from the side: Left and Right walk, Jump jumps. A camera follows it across, and " +
                    "falling off the level starts the scene over.",
                KitCategory.Characters,
                KitView.Side,
            ) {
                val hero =
                    pieceObject(
                        1.0,
                        tag = PLAYER,
                        extra = listOf(ComponentDoc(BODY), ComponentDoc(CONTROLS), ComponentDoc(ANIMATE)) + heartsIfShown(),
                    )
                val jump =
                    Rule(
                        Condition.KeyPressed(StandardActions.JUMP),
                        listOf(Condition.OnGround),
                        listOf(Action.PlaySound(SoundEffect(SoundPreset.Jump))),
                    )
                // The camera does not follow down, so a fall would leave the player looking at an empty screen.
                val fell = Rule(Condition.LeftArea(), actions = listOf(Action.PlaySound(HIT), Action.GoToScene(sceneId)))
                rules(hero, listOf(jump, fell) + heroHealthRules())
                if (heartsIfShown().isNotEmpty()) switchToHearts(except = null)
                camera(down = false)
            },
            recipe(
                "hero-top",
                "Top-down hero",
                "The player seen from above. Move in eight directions. Walls stop it, villagers walk past it, " +
                    "and a camera follows it.",
                KitCategory.Characters,
                KitView.TopDown,
            ) {
                val hero =
                    pieceObject(
                        1.0,
                        tag = PLAYER,
                        extra =
                            listOf(
                                ComponentDoc(BODY, mapOf("gravity" to 0.0)),
                                ComponentDoc(CONTROLS, mapOf("style" to "eight", "speed" to 4.0)),
                                ComponentDoc(ANIMATE, mapOf("style" to "topdown")),
                            ) + heartsIfShown(),
                    )
                heroHealthRules().takeIf { it.isNotEmpty() }?.let {
                    rules(hero, it)
                    switchToHearts(except = null)
                }
                camera(down = true)
            },
            recipe(
                "villager",
                "Villager",
                "Wanders around the village. The player can walk past them, and pressing Jump beside them makes them talk.",
                KitCategory.Characters,
                KitView.TopDown,
                sheet = "villager-top",
            ) {
                val villager =
                    pieceObject(
                        1.0,
                        tag = "npc",
                        extra =
                            listOf(
                                ComponentDoc(BODY, mapOf("gravity" to 0.0)),
                                ComponentDoc(MOVER, mapOf("pattern" to "wander", "speed" to 1.5)),
                                ComponentDoc(ANIMATE, mapOf("style" to "topdown")),
                            ),
                    )
                val talk =
                    Rule(
                        Condition.Touching(PLAYER),
                        listOf(Condition.KeyPressed(StandardActions.JUMP)),
                        listOf(Action.Say("Villager", "Hello! Lovely day for an adventure.")),
                    )
                rules(villager, listOf(talk))
            },
            // Enemies.
            enemy(
                "slime",
                "Slime",
                "Patrols between walls and ledges.",
                KitView.Side,
                ComponentDoc(BODY),
                ComponentDoc(MOVER),
                ComponentDoc(ANIMATE),
            ),
            enemy(
                "slime-top",
                "Top-down slime",
                "Patrols back and forth across the floor, turning at walls.",
                KitView.TopDown,
                ComponentDoc(BODY, mapOf("gravity" to 0.0)),
                ComponentDoc(MOVER),
                // The slime's sheet is one bouncing row, so the side style plays it and mirrors it as it turns.
                ComponentDoc(ANIMATE),
                sheet = "slime",
            ),
            enemy(
                "bat",
                "Bat",
                "Flies toward a nearby player.",
                KitView.Any,
                ComponentDoc(MOVER, mapOf("pattern" to "chase", "range" to 5.0)),
                ComponentDoc(ANIMATE),
            ),
            enemy(
                "ghost",
                "Ghost",
                "Follows a player who comes close.",
                KitView.TopDown,
                ComponentDoc(BODY, mapOf("gravity" to 0.0)),
                ComponentDoc(MOVER, mapOf("pattern" to "chase", "range" to 4.0)),
                ComponentDoc(ANIMATE),
            ),
            // Items.
            collectible("coin", "Coin", 0.6, Counter.Score, 1, SoundEffect(SoundPreset.Coin), GOLD),
            collectible("gem", "Gem", 0.7, Counter.Score, 5, SoundEffect(SoundPreset.Coin, pitch = 5), CYAN),
            collectible("star", "Star", 0.8, Counter.Score, 10, SoundEffect(SoundPreset.PowerUp), GOLD),
            collectible("heart", "Heart", 0.7, Counter.Lives, 1, SoundEffect(SoundPreset.PowerUp, pitch = 3), RED),
            collectible("key", "Key", 0.7, Counter.Keys, 1, SoundEffect(SoundPreset.Coin, pitch = -5), GOLD),
            recipe(
                "hearts",
                "Hearts",
                "Gives the player $HEARTS hearts, shown at the top of the screen. Enemies, spikes and water then take a " +
                    "heart, and the player blinks for a moment; with no hearts left, the scene starts again.",
                KitCategory.Items,
                KitView.Any,
                sheet = "heart",
            ) { hearts() },
            recipe(
                "flag",
                "Flag",
                "The goal: touching it takes the player to the next scene. Add another scene first when the game has only one.",
                KitCategory.Items,
                KitView.Any,
            ) {
                val flag = pieceObject(1.0, tag = "goal")
                nextScene()?.let {
                    val reached = listOf(Action.PlaySound(SoundEffect(SoundPreset.PowerUp)), Action.GoToScene(it))
                    rules(flag, listOf(Rule(Condition.Touching(PLAYER), actions = reached)))
                }
            },
            recipe(
                "door",
                "Door",
                "A locked door the player cannot pass. Touching it with a key opens it and uses the key.",
                KitCategory.Items,
                KitView.Any,
            ) {
                val door = pieceObject(1.0, solid = true, tag = "door")
                val keys = Target.Tagged(Counter.Keys.tag)
                val open =
                    Rule(
                        Condition.Touching(PLAYER),
                        listOf(Condition.NumberIs(keys, Comparison.AtLeast, 1)),
                        listOf(
                            Action.ChangeNumber(keys, -1),
                            Action.ShowNumber(keys, "${Counter.Keys.label}: "),
                            Action.PlaySound(SoundEffect(SoundPreset.Click, pitch = -5, length = 200)),
                            Action.ShowEffect(ScreenEffect.Burst(BROWN, BURST)),
                            Action.RemoveSelf,
                        ),
                    )
                rules(door, listOf(open))
                label(Counter.Keys)
            },
            recipe(
                "checkpoint",
                "Checkpoint",
                "When the player reaches it, the scene starts here instead of at the beginning.",
                KitCategory.Items,
                KitView.Any,
                sheet = "flag",
            ) {
                val checkpoint = pieceObject(1.0, tag = "checkpoint", extra = listOf(ComponentDoc(NUMBER)))
                val reached =
                    Rule(
                        Condition.Touching(PLAYER),
                        listOf(Condition.NumberIs(Target.Self, Comparison.Equal, 0)),
                        listOf(
                            Action.SetNumber(Target.Self, 1),
                            Action.SaveCheckpoint,
                            Action.PlaySound(SoundEffect(SoundPreset.PowerUp, pitch = -5)),
                            Action.ShowEffect(ScreenEffect.Burst(CYAN, BURST)),
                        ),
                    )
                rules(checkpoint, listOf(reached))
            },
            recipe(
                "timer",
                "Timer",
                "A $TIMER_SECONDS-second countdown at the top of the screen. When it reaches 0, the scene starts again.",
                KitCategory.Items,
                KitView.Any,
                sheet = "hourglass",
            ) { timer() },
            recipe(
                "music",
                "Music",
                "A cheerful song that loops while the scene plays. Change its notes, drums and tempo in its Music " +
                    "properties. It replaces other music in the scene.",
                KitCategory.Items,
                KitView.Any,
                sheet = "note",
            ) { music(Music.SUNNY) },
            recipe(
                "music-spooky",
                "Spooky music",
                "A slow, dark song that loops while the scene plays. It replaces other music in the scene.",
                KitCategory.Items,
                KitView.Any,
                sheet = "note",
            ) { music(Music.SPOOKY) },
            recipe("chest", "Chest", "A treasure chest the player cannot walk through.", KitCategory.Items, KitView.Any) {
                pieceObject(1.0, solid = true)
            },
            // Tiles, side view first.
            recipe("grass-ground", "Grass ground", "Solid grassy ground to stand on.", KitCategory.Tiles, KitView.Side) {
                pieceObject(6.0, 1.0, repeat = true, solid = true)
            },
            recipe("dirt", "Dirt", "A solid block of earth.", KitCategory.Tiles, KitView.Side) {
                pieceObject(1.0, repeat = true, solid = true)
            },
            recipe("brick", "Brick", "A solid brick block.", KitCategory.Tiles, KitView.Any) {
                pieceObject(1.0, repeat = true, solid = true)
            },
            recipe("plank", "Plank", "Jump through this platform from below and land on its top.", KitCategory.Tiles, KitView.Side) {
                pieceObject(3.0, 0.5, repeat = true, extra = listOf(ComponentDoc(SOLID, mapOf("oneWay" to true))))
            },
            recipe("ladder", "Ladder", "Hold Up or Down to climb this ladder.", KitCategory.Tiles, KitView.Side) {
                pieceObject(1.0, 3.0, layer = -5, repeat = true, extra = listOf(ComponentDoc("gameplay:climbable")))
            },
            recipe(
                "spikes",
                "Spikes",
                "Sharp spikes: touching them starts the scene again, or takes a heart when the player has hearts.",
                KitCategory.Tiles,
                KitView.Side,
            ) {
                val spikes = pieceObject(1.0, repeat = true, tag = "hazard")
                rules(spikes, restart())
            },
            recipe(
                "water",
                "Water",
                "Deep water: falling in starts the scene again, or takes a heart when the player has hearts.",
                KitCategory.Tiles,
                KitView.Side,
            ) {
                val water = pieceObject(4.0, 1.0, repeat = true, tag = "hazard")
                rules(water, restart())
            },
            recipe("crate", "Crate", "Walk into the crate to push it. It falls off ledges.", KitCategory.Tiles, KitView.Side) {
                pieceObject(1.0, extra = listOf(ComponentDoc(BODY), ComponentDoc(SOLID, mapOf("pushable" to true))))
            },
            // Tiles, top-down.
            recipe(
                "crate-top",
                "Top-down crate",
                "Walk into the crate to push it across the floor.",
                KitCategory.Tiles,
                KitView.TopDown,
                sheet = "crate",
            ) {
                pieceObject(
                    1.0,
                    extra = listOf(ComponentDoc(BODY, mapOf("gravity" to 0.0)), ComponentDoc(SOLID, mapOf("pushable" to true))),
                )
            },
            recipe("grass-floor", "Grass floor", "A field of grass to walk on.", KitCategory.Tiles, KitView.TopDown) {
                pieceObject(10.0, layer = FLOOR, repeat = true)
            },
            recipe("stone-floor", "Stone floor", "Stone flags to walk on.", KitCategory.Tiles, KitView.TopDown) {
                pieceObject(6.0, layer = FLOOR, repeat = true)
            },
            recipe("path", "Path", "A dirt path, drawn over the floor.", KitCategory.Tiles, KitView.TopDown) {
                pieceObject(1.0, 4.0, layer = FLOOR + 1, repeat = true)
            },
            recipe("wall", "Wall", "A stone wall the player cannot pass.", KitCategory.Tiles, KitView.TopDown) {
                pieceObject(1.0, repeat = true, solid = true)
            },
            recipe("fence", "Fence", "A wooden fence the player cannot pass.", KitCategory.Tiles, KitView.TopDown) {
                pieceObject(1.0, repeat = true, solid = true)
            },
            recipe(
                "pond",
                "Pond",
                "A pond the player walks around.",
                KitCategory.Tiles,
                KitView.TopDown,
                sheet = "water",
            ) { pieceObject(3.0, repeat = true, solid = true) },
            // Nature.
            recipe("tree", "Tree", "A tree the player walks around.", KitCategory.Nature, KitView.TopDown) {
                pieceObject(1.0, 2.0, solid = true)
            },
            recipe("rock", "Rock", "A rock the player cannot walk through.", KitCategory.Nature, KitView.Any) {
                pieceObject(1.0, solid = true)
            },
            recipe("bush", "Bush", "A leafy bush, just for looks.", KitCategory.Nature, KitView.Any) { pieceObject(1.0) },
            recipe("flowers", "Flowers", "Flowers on the ground, just for looks.", KitCategory.Nature, KitView.TopDown) {
                pieceObject(1.0, layer = -8)
            },
            recipe("house", "House", "A cottage the player walks around.", KitCategory.Nature, KitView.TopDown) {
                pieceObject(2.0, solid = true)
            },
            // Backgrounds.
            recipe("cloud", "Cloud", "A cloud drifting behind everything.", KitCategory.Backgrounds, KitView.Side) {
                pieceObject(2.0, 1.0, layer = -50, depth = 0.3)
            },
            recipe(
                "sky",
                "Sky",
                "Distant clouds and nearer hills scroll at different speeds behind the level.",
                KitCategory.Backgrounds,
                KitView.Side,
                sheet = "hills",
            ) {
                val sky = backdrop('c')
                obj(
                    "Hills",
                    listOf(
                        at(0.0, 3.0, depth = 0.6),
                        sprite(piece.sheet, BACKDROP_WIDTH, 2.0, BACKDROP_DETAIL, repeat = true),
                    ),
                    sky,
                )
                val cloud = KitArt.sheet("cloud")
                for ((name, cloudX) in listOf("Left cloud" to -2.5, "Right cloud" to 3.0)) {
                    obj(name, listOf(at(cloudX, -2.5, depth = 0.3), sprite(cloud, 2.0, 1.0, -50)), sky)
                }
            },
            recipe(
                "night",
                "Night sky",
                "A dark sky full of stars, behind everything.",
                KitCategory.Backgrounds,
                KitView.Any,
                sheet = "stars",
            ) {
                val night = backdrop('k')
                obj(
                    "Stars",
                    listOf(at(0.0, 0.0), sprite(piece.sheet, BACKDROP_WIDTH, BACKDROP_HEIGHT, BACKDROP_DETAIL, repeat = true)),
                    night,
                )
            },
        )

    /** Every piece, shelf by shelf. */
    public val pieces: List<KitPiece> = recipes.map { it.piece }

    /** The piece called [id], or `null`. */
    public fun piece(id: String): KitPiece? = pieces.firstOrNull { it.id == id }

    /**
     * Places piece [pieceId] with its centre at world point ([x], [y]) of scene [sceneId], as one [EditOperation.Batch]
     * labelled "Add <name>". The piece's picture is imported unless the game already has it. New IDs are predicted from
     * [project]'s `nextId`, so pass the editor's catalog context project (or its saved snapshot), which counts IDs retired
     * by undo. Throws [IllegalArgumentException] with a plain message for an unknown piece or scene.
     */
    public fun place(
        project: Project,
        sceneId: String,
        pieceId: String,
        x: Double,
        y: Double,
    ): EditOperation {
        val recipe = requireNotNull(recipes.firstOrNull { it.piece.id == pieceId }) { "The pixel kit has no piece called $pieceId" }
        val scene = requireNotNull(project.scene(sceneId)) { "That scene no longer exists" }
        val placing = Placing(project, scene, recipe.piece, x, y)
        recipe.build(placing)
        return EditOperation.Batch(placing.operations, "Add ${recipe.piece.name}")
    }

    /**
     * Paints tile piece [pieceId] over [runs] of grid cells in scene [sceneId] as one undo step (#135): each run becomes
     * one object of repeating tiles, as wide as the run, so a painted level stays small. A cell is one world unit, cell
     * (i, j) covering x from i to i + 1 and y from j to j + 1. Cells already covered by the same piece are skipped.
     * Throws [IllegalArgumentException] for a piece that cannot be painted or when every cell is already painted.
     */
    public fun paint(
        project: Project,
        sceneId: String,
        pieceId: String,
        runs: List<TileRun>,
    ): EditOperation {
        val recipe = requireNotNull(recipes.firstOrNull { it.piece.id == pieceId }) { "The pixel kit has no piece called $pieceId" }
        require(recipe.piece.paintable) { "${recipe.piece.name} cannot be painted; paint tiles such as Brick or Grass ground" }
        val scene = requireNotNull(project.scene(sceneId)) { "That scene no longer exists" }
        val height = recipe.piece.height.coerceAtMost(1.0)
        val covered = TileBrush.covered(project, scene, recipe.piece.sheet, height)
        val free =
            runs.flatMap { run -> TileBrush.split(run).filter { (column, row) -> (column to row) !in covered } }
        require(free.isNotEmpty()) { "That is already painted with ${recipe.piece.name}" }
        val placing = Placing(project, scene, recipe.piece, 0.0, 0.0)
        for (run in TileBrush.runs(free)) {
            val width = (run.toX - run.fromX + 1).toDouble()
            placing.moveTo(run.fromX + width / 2, run.y + height / 2, width to height)
            recipe.build(placing)
        }
        return EditOperation.Batch(placing.operations, "Paint ${recipe.piece.name}")
    }

    /** The `add_kit_piece`, `paint_tiles` and `erase_tiles` entries, used by the builder and agents alike (ADR-0009). */
    public val catalog: OperationCatalog by lazy { OperationCatalog(listOf(addKitPieceSpec, paintTilesSpec, TileBrush.eraseSpec)) }

    // Lazy: it lists the paintable pieces, which places each one once, so it must wait until the kit is set up.
    private val paintTilesSpec by lazy {
        OperationSpec(
            "paint_tiles",
            AuthoringInfo(
                "Paint tiles",
                "Paints a row of grid cells with a tile piece, such as brick, dirt, grass ground, water or wall, as one " +
                    "object of repeating tiles. A cell is one unit: cell x covers x to x + 1. Cells already painted with " +
                    "the same piece are skipped.",
                "Objects",
            ),
            listOf(
                sceneParameter(),
                Parameter(
                    "piece",
                    "Piece",
                    "Which tile to paint.",
                    ParameterType.Value(ValueKind.Choice(pieces.filter { it.paintable }.map { ChoiceOption(it.id, it.name) })),
                ),
            ) + TileBrush.runParameters(),
            listOf("Paint brick from cell -3 to 3 on row 2", "Paint water under the bridge"),
        ) {
            try {
                paint(project, text("scene"), text("piece"), listOf(TileBrush.run(this)))
            } catch (problem: IllegalArgumentException) {
                reject(problem.message ?: "Those tiles cannot be painted")
            }
        }
    }

    private val POSITION = ValueKind.Decimal(-1e6, 1e6)

    private val addKitPieceSpec =
        OperationSpec(
            "add_kit_piece",
            AuthoringInfo(
                "Add a kit piece",
                "Adds a ready-to-play pixel-art piece in one step: its picture, what it is made of and its rules. A hero " +
                    "walks with the arrows and brings a camera that follows it; coins, gems and stars add to Score, hearts " +
                    "to Lives and keys to Keys, with a sound and a sparkle, bringing that label when the scene has none; " +
                    "enemies, spikes and water start the scene again; the flag goes to the next scene; ground, walls and " +
                    "trees are solid. The hearts piece gives the player hearts: enemies, spikes and water then take a " +
                    "heart instead, and a heart gives one back.",
                "Objects",
            ),
            listOf(
                sceneParameter(),
                Parameter(
                    "piece",
                    "Piece",
                    "Which piece of the pixel kit to add.",
                    ParameterType.Value(ValueKind.Choice(pieces.map { ChoiceOption(it.id, it.name) })),
                ),
                Parameter("x", "X", "Where the piece's centre goes across, in world units.", ParameterType.Value(POSITION), default = 0.0),
                Parameter(
                    "y",
                    "Y",
                    "Where the piece's centre goes down, in world units (down is positive).",
                    ParameterType.Value(POSITION),
                    default = 0.0,
                ),
            ),
            listOf("Add a coin at 2, 0", "Add the side-view hero"),
        ) {
            try {
                place(project, text("scene"), text("piece"), value("x") as Double, value("y") as Double)
            } catch (problem: IllegalArgumentException) {
                reject(problem.message ?: "That piece cannot be added")
            }
        }

    /** A piece and how it is placed: everything about one piece is defined in its [build]. */
    private class Recipe(
        val piece: KitPiece,
        val build: Placing.() -> Unit,
    ) {
        private val sample: Placing by lazy {
            val project = Project.blank()
            Placing(project, project.scenes.single(), piece, 0.0, 0.0).also(build)
        }

        /** The piece's size, found by placing it once into an empty game. */
        val size: Pair<Double, Double> by lazy { checkNotNull(sample.size) { "${piece.id} places no object" } }

        /** Whether it is a Tiles piece whose own object repeats its picture as tiles. */
        val paintable: Boolean by lazy { piece.category == KitCategory.Tiles && sample.repeats }
    }

    private fun recipe(
        id: String,
        name: String,
        help: String,
        category: KitCategory,
        view: KitView,
        sheet: String = id,
        build: Placing.() -> Unit,
    ) = lateinitRecipe(id, name, help, category, view, sheet, build)

    private fun lateinitRecipe(
        id: String,
        name: String,
        help: String,
        category: KitCategory,
        view: KitView,
        sheet: String,
        build: Placing.() -> Unit,
    ): Recipe {
        lateinit var recipe: Recipe
        recipe = Recipe(KitPiece(id, name, help, category, view, KitArt.sheet(sheet), { recipe.size }, { recipe.paintable }), build)
        return recipe
    }

    /** An enemy drawn with sheet [sheet]: touching the player starts the scene again. */
    private fun enemy(
        id: String,
        name: String,
        looks: String,
        view: KitView,
        vararg components: ComponentDoc,
        sheet: String = id,
    ) = recipe(
        id,
        name,
        "$looks Touching the player starts the scene again, or takes a heart when the player has hearts.",
        KitCategory.Enemies,
        view,
        sheet,
    ) {
        val enemy = pieceObject(1.0, tag = "enemy", extra = components.toList())
        rules(enemy, restart())
    }

    /**
     * Something the player collects: it adds [amount] to [counter], shows it, plays [sound], bursts in [color] and goes.
     * A heart gives a heart back instead when the player has hearts.
     */
    private fun collectible(
        id: String,
        name: String,
        size: Double,
        counter: Counter,
        amount: Long,
        sound: SoundEffect,
        color: Long,
    ) = recipe(
        id,
        name,
        "Touching the player adds $amount to ${counter.label} with a sound and a sparkle, then it goes." +
            if (counter == Counter.Lives) " When the player has hearts, it gives a heart back instead." else "",
        KitCategory.Items,
        KitView.Any,
    ) {
        val item = pieceObject(size, tag = id)
        val feel = listOf(Action.PlaySound(sound), Action.ShowEffect(ScreenEffect.Burst(color, BURST)), Action.RemoveSelf)
        if (counter == Counter.Lives && playerHasHearts()) {
            rules(item, listOf(Rule(Condition.Touching(PLAYER), actions = listOf(Action.Heal(Target.Tagged(PLAYER), 1)) + feel)))
        } else {
            val target = Target.Tagged(counter.tag)
            val count = listOf(Action.ChangeNumber(target, amount), Action.ShowNumber(target, "${counter.label}: "))
            rules(item, listOf(Rule(Condition.Touching(PLAYER), actions = count + feel)))
            label(counter)
        }
    }

    /**
     * What touching the player does: start scene [Placing.sceneId] over with a hit sound, or, when the player has
     * hearts, take one (the player's own rules then play the sound and shake).
     */
    private fun Placing.restart(): List<Rule> = hazardRules(sceneId, playerHasHearts())

    /** The rules of a hazard in scene [sceneId]: take a heart when [hurt], else start the scene over. */
    internal fun hazardRules(
        sceneId: String,
        hurt: Boolean,
    ): List<Rule> =
        listOf(
            Rule(
                Condition.Touching(PLAYER),
                actions =
                    if (hurt) {
                        listOf(Action.TakeDamage(Target.Tagged(PLAYER), 1))
                    } else {
                        listOf(Action.PlaySound(HIT), Action.GoToScene(sceneId))
                    },
            ),
        )

    /** The player's own rules once it has hearts: a hit sound and shake when hurt, and a restart with no hearts left. */
    internal fun heroHealthRules(sceneId: String): List<Rule> =
        listOf(
            Rule(Condition.WasHurt, actions = listOf(Action.PlaySound(HIT), Action.ShowEffect(ScreenEffect.Shake(SHAKE, SHAKE_SECONDS)))),
            Rule(Condition.HealthIs(Target.Self, Comparison.Equal, 0), actions = listOf(Action.GoToScene(sceneId))),
        )

    /** A number shown on screen that collectibles add to; its label sits at [labelY], below the ones before it. */
    private enum class Counter(
        val tag: String,
        val label: String,
        val labelY: Double,
    ) {
        Score("score", "Score", -4.0),
        Lives("lives", "Lives", -3.3),
        Keys("keys", "Keys", -2.6),
    }

    /**
     * Collects the operations that place one piece into [scene] of [project], predicting the IDs the editor gives new
     * images and objects (as the builder's batches do).
     */
    private class Placing(
        private val project: Project,
        private val scene: SceneDoc,
        val piece: KitPiece,
        x: Double,
        y: Double,
    ) {
        /** Where the piece's centre goes. */
        var x: Double = x
            private set

        /** Where the piece's centre goes. */
        var y: Double = y
            private set

        // The size the tile brush paints the piece's own object at, instead of its usual size.
        private var painted: Pair<Double, Double>? = null
        private val added = mutableMapOf<String, Int>()

        /** Whether the piece's own object repeats its picture as tiles. */
        var repeats: Boolean = false
            private set

        /** Places the next copy of the piece at ([x], [y]) painted at [size] (the tile brush paints several in one step). */
        fun moveTo(
            x: Double,
            y: Double,
            size: Pair<Double, Double>,
        ) {
            this.x = x
            this.y = y
            painted = size
        }

        private var next = project.nextId
        private val taken: Set<String> =
            (project.scenes.map { it.id } + project.scenes.flatMap { s -> s.objects.map { it.id } } + project.images.map { it.id }).toSet()
        private val imagesByHash = project.images.associate { it.hash to it.id }.toMutableMap()
        val operations = mutableListOf<EditOperation>()

        /** Width and height of the piece's own object (the first one placed). */
        var size: Pair<Double, Double>? = null
            private set

        val sceneId: String get() = scene.id

        /**
         * The piece itself at (x, y), showing its sheet at [width] × [height], with a [tag], [solid] when bodies cannot
         * pass it, and [extra] components. Returns its ID.
         */
        fun pieceObject(
            width: Double,
            height: Double = width,
            layer: Long = 0,
            repeat: Boolean = false,
            solid: Boolean = false,
            tag: String? = null,
            extra: List<ComponentDoc> = emptyList(),
            depth: Double = 1.0,
        ): String {
            if (size == null) {
                size = width to height
                repeats = repeat
            }
            val (shownWidth, shownHeight) = painted?.takeIf { repeat } ?: (width to height)
            val components =
                listOf(at(x, y, depth), sprite(piece.sheet, shownWidth, shownHeight, layer, repeat)) +
                    listOfNotNull(tag?.let(::tagged), if (solid) ComponentDoc(SOLID) else null) + extra
            return obj(numbered(piece.name), components)
        }

        /** A [BACKDROP_WIDTH] × [BACKDROP_HEIGHT] backdrop of palette colour [color] at (x, y), far behind everything. */
        fun backdrop(color: Char): String {
            if (size == null) size = BACKDROP_WIDTH to BACKDROP_HEIGHT
            return obj(
                numbered(piece.name),
                listOf(
                    at(x, y),
                    ComponentDoc(
                        SHAPE,
                        mapOf(
                            "width" to BACKDROP_WIDTH,
                            "height" to BACKDROP_HEIGHT,
                            "color" to KitPalette.colors.getValue(color),
                            "layer" to BACKDROP,
                        ),
                    ),
                ),
            )
        }

        /** Adds an object and returns the ID it will get. */
        fun obj(
            name: String,
            components: List<ComponentDoc>,
            parent: String? = null,
        ): String = fresh("obj").also { operations += EditOperation.AddObject(sceneId, name, parent, components) }

        fun rules(
            objectId: String,
            rules: List<Rule>,
        ) {
            operations += EditOperation.SetRules(sceneId, objectId, RuleBlocks.compile(rules))
        }

        /** A pixelated sprite of [sheet]; a [repeat]ing one is drawn as tiles. */
        fun sprite(
            sheet: PixelSheet,
            width: Double,
            height: Double,
            layer: Long = 0,
            repeat: Boolean = false,
        ): ComponentDoc {
            val values =
                mapOf(
                    "asset" to image(sheet),
                    "width" to width,
                    "height" to height,
                    "columns" to sheet.columns.toLong(),
                    "rows" to sheet.rows.toLong(),
                    "pixelated" to true,
                ) + listOfNotNull(if (layer != 0L) "layer" to layer else null, if (repeat) "repeat" to true else null)
            return ComponentDoc(SPRITE, values)
        }

        /** When the scene has no camera, one at the hero that follows the player across, and also [down] when asked. */
        fun camera(down: Boolean) {
            if (camera() != null) return
            obj(
                "Camera",
                listOf(at(x, y), ComponentDoc(CAMERA), ComponentDoc(FOLLOW, mapOf("across" to true, "down" to down))),
            )
        }

        /**
         * When no object of the scene has [counter]'s tag, its label at the top left: inside the first camera (in its
         * coordinates) when the scene has one, else in the scene. Labels stack, so Score, Lives and Keys never overlap.
         */
        fun label(counter: Counter) {
            if (scene.objects.any { it.tagName() == counter.tag }) return
            val components =
                listOf(
                    at(LABEL_X, counter.labelY),
                    ComponentDoc(TEXT, mapOf("text" to "${counter.label}: 0", "size" to LABEL_SIZE, "layer" to LABEL_LAYER)),
                    ComponentDoc(NUMBER),
                    tagged(counter.tag),
                )
            obj(counter.label, components, parent = camera())
        }

        /** A countdown label at the top centre (inside the camera when there is one) that starts the scene over at 0. */
        fun timer() {
            if (size == null) size = TIMER_WIDTH to LABEL_SIZE
            val camera = sceneCamera()
            val (atX, atY) = if (camera != null) 0.0 to HEARTS_Y else x to y
            val label =
                obj(
                    "Timer",
                    listOf(
                        at(atX, atY),
                        ComponentDoc(TEXT, mapOf("text" to "Time: $TIMER_SECONDS", "size" to LABEL_SIZE, "layer" to LABEL_LAYER)),
                        ComponentDoc(NUMBER, mapOf("number" to TIMER_SECONDS)),
                        ComponentDoc(COUNTDOWN),
                        tagged("time"),
                    ),
                    camera,
                )
            obj(
                "Hourglass",
                listOf(at(-TIMER_WIDTH / 2 - HOURGLASS_SIZE / 2, 0.0), sprite(piece.sheet, HOURGLASS_SIZE, HOURGLASS_SIZE)),
                label,
            )
            rules(
                label,
                listOf(
                    Rule(Condition.Always, actions = listOf(Action.ShowNumber(Target.Self, "Time: "))),
                    Rule(Condition.NumberIs(Target.Self, Comparison.Equal, 0), actions = listOf(Action.GoToScene(sceneId))),
                ),
            )
        }

        /**
         * An object that plays [song] while the scene plays (#147), in place of the scene's other music. It has no picture,
         * so it is not seen in the game; it is in the object list.
         */
        fun music(song: Music) {
            // No picture, but a piece has a size for placing and the shelf: one unit.
            if (size == null) size = 1.0 to 1.0
            // Objects that are only music go; other objects keep everything but their Music.
            for (other in scene.objects.filter { it.component(MUSIC) != null }) {
                val onlyMusic = other.components.all { it.componentId == MUSIC || it.componentId == TRANSFORM }
                val inside = scene.objects.any { it.parent == other.id }
                operations +=
                    if (onlyMusic && !inside) {
                        EditOperation.RemoveObject(sceneId, other.id, "Replace the music")
                    } else {
                        EditOperation.RemoveComponent(sceneId, other.id, MUSIC, "Replace the music")
                    }
            }
            val values =
                mapOf(
                    "melody" to song.melody,
                    "bass" to song.bass,
                    "drums" to song.drums,
                    "tempo" to song.tempo,
                    "scale" to song.scale,
                    "volume" to song.volume,
                )
            obj(piece.name, listOf(at(x, y), ComponentDoc(MUSIC, values)))
        }

        /** The scene's player: the first object tagged player, or `null`. */
        fun player(): ObjectDoc? = scene.objects.firstOrNull { it.tagName() == PLAYER }

        /** Whether the scene's player has hearts (Health), so hazards take a heart instead of starting over. */
        fun playerHasHearts(): Boolean = player()?.component(HEALTH) != null

        /** Health for a new hero when the scene already shows hearts. */
        fun heartsIfShown(): List<ComponentDoc> =
            if (scene.objects.any { it.component(HEARTS_DISPLAY) != null }) listOf(ComponentDoc(HEALTH)) else emptyList()

        /** The new hero's health rules when the scene already shows hearts. */
        fun heroHealthRules(): List<Rule> = if (heartsIfShown().isNotEmpty()) heroHealthRules(sceneId) else emptyList()

        /**
         * The hearts display at the top right (inside the camera when there is one), and hearts for the player: Health,
         * its hit and restart rules, and every hazard of the scene switched from starting over to taking a heart.
         */
        fun hearts() {
            if (size == null) size = HEARTS * HEART_SCALE to HEART_SCALE
            val camera = sceneCamera()
            val (atX, atY) = if (camera != null) HEARTS_X to HEARTS_Y else x to y
            obj(
                "Hearts",
                listOf(
                    ComponentDoc(TRANSFORM, mapOf("x" to atX, "y" to atY, "scaleX" to HEART_SCALE, "scaleY" to HEART_SCALE)),
                    sprite(piece.sheet, HEARTS.toDouble(), 1.0, LABEL_LAYER, repeat = true),
                    ComponentDoc(HEARTS_DISPLAY, mapOf("tag" to PLAYER)),
                ),
                parent = camera,
            )
            val hero = player() ?: return
            if (hero.component(HEALTH) != null) return
            operations += EditOperation.AddComponent(sceneId, hero.id, HEALTH, "Add Health")
            setRules(hero, RuleBlocks.decompile(hero.rules) + heroHealthRules(sceneId).map { RuleItem.Blocks(it) })
            switchToHearts(except = hero.id)
        }

        /**
         * Every object of the scene but [except] switched to the player's hearts: hazards take a heart where they started
         * the scene over, and heart pickups give a heart back where they added to Lives. The Lives label goes when no
         * other rule uses it. Called when the player gets hearts, whether the hero or the hearts display came first.
         */
        fun switchToHearts(except: String?) {
            var livesUsed = false
            for (other in scene.objects) {
                if (other.id == except) continue
                val items = RuleBlocks.decompile(other.rules)
                val switched = items.map { item -> (item as? RuleItem.Blocks)?.let { RuleItem.Blocks(heal(hurt(it.rule))) } ?: item }
                if (switched != items) setRules(other, switched)
                if (switched.any { it !is RuleItem.Blocks || it.rule.usesLives() }) livesUsed = true
            }
            if (livesUsed) return
            scene.objects.filter { it.tagName() == Counter.Lives.tag }.forEach {
                operations += EditOperation.RemoveObject(sceneId, it.id, "Remove the Lives label")
            }
        }

        /** [rule] giving a heart back where a heart pickup added to Lives. */
        private fun heal(rule: Rule): Rule {
            val lives = Target.Tagged(Counter.Lives.tag)
            if (rule.condition != Condition.Touching(PLAYER)) return rule
            if (rule.actions.none { it is Action.ChangeNumber && it.target == lives && it.by > 0 }) return rule
            val kept =
                rule.actions.filterNot {
                    (it is Action.ChangeNumber && it.target == lives) ||
                        (it is Action.ShowNumber && it.target == lives)
                }
            return rule.copy(actions = listOf(Action.Heal(Target.Tagged(PLAYER), 1)) + kept)
        }

        private fun Rule.usesLives(): Boolean {
            val lives = Target.Tagged(Counter.Lives.tag)
            return (listOf(condition) + alsoIf).any { it is Condition.NumberIs && it.target == lives } ||
                actions.any { (it is Action.ChangeNumber && it.target == lives) || (it is Action.ShowNumber && it.target == lives) }
        }

        /** [rule] taking a heart where it started the scene over when touching the player. */
        private fun hurt(rule: Rule): Rule {
            val restart = Action.GoToScene(sceneId)
            if (rule.condition != Condition.Touching(PLAYER) || restart !in rule.actions) return rule
            val kept = rule.actions.filterNot { it == restart || it == Action.PlaySound(HIT) }
            return rule.copy(actions = kept + Action.TakeDamage(Target.Tagged(PLAYER), 1))
        }

        private fun setRules(
            target: ObjectDoc,
            items: List<RuleItem>,
        ) {
            operations += EditOperation.SetRules(sceneId, target.id, RuleBlocks.compileItems(items))
        }

        /** The scene the flag goes to: the next one, else the first other scene, else none. */
        fun nextScene(): String? {
            val scenes = project.scenes
            val index = scenes.indexOfFirst { it.id == sceneId }
            return scenes.getOrNull(index + 1)?.id ?: scenes.firstOrNull { it.id != sceneId }?.id
        }

        private fun camera(): String? = sceneCamera()

        /** The scene's first camera, or `null`. */
        fun sceneCamera(): String? = scene.objects.firstOrNull { it.component(CAMERA) != null }?.id

        /** The game's image of [sheet], imported first when the game does not have it yet. */
        private fun image(sheet: PixelSheet): String {
            val png = sheet.png()
            val hash = ProjectImages.check(png).hash
            return imagesByHash.getOrPut(hash) {
                operations += EditOperation.AddImage(sheet.name, ProjectImages.encode(png), "Import image ${sheet.name}", PROVENANCE)
                fresh("img")
            }
        }

        /**
         * The ID the editor gives the next new [kind] (`obj` or `img`). A stale counter fails loudly here rather than
         * letting the batch change an object that already exists.
         */
        private fun fresh(kind: String): String {
            val id = "$kind-${next++}"
            require(id !in taken) { "The game's ID counter is out of date ($id is already used), so the piece was not added" }
            return id
        }

        /** [name], numbered when the scene (or this step) already has objects called that. */
        private fun numbered(name: String): String {
            val taken = scene.objects.count { it.name == name || it.name.startsWith("$name ") } + (added[name] ?: 0)
            added[name] = (added[name] ?: 0) + 1
            return if (taken == 0) name else "$name ${taken + 1}"
        }
    }

    private fun at(
        x: Double,
        y: Double,
        depth: Double = 1.0,
    ) = ComponentDoc(
        TRANSFORM,
        buildMap {
            put("x", x)
            put("y", y)
            if (depth != 1.0) put("depth", depth)
        },
    )

    private fun tagged(tag: String) = ComponentDoc(TAG, mapOf("tag" to tag))

    private const val TRANSFORM = "graphics:transform"
    private const val SPRITE = "graphics:sprite"
    private const val SHAPE = "graphics:shape"
    private const val TEXT = "graphics:text"
    private const val CAMERA = "graphics:camera"
    private const val TAG = "gameplay:tag"
    private const val NUMBER = "gameplay:number"
    private const val BODY = "gameplay:body"
    private const val SOLID = "gameplay:solid"
    private const val FOLLOW = "gameplay:follow"
    private const val HEALTH = "gameplay:health"
    private const val COUNTDOWN = "gameplay:countdown"
    private const val MUSIC = "gameplay:music"
    private const val TIMER_SECONDS = 30L
    private const val TIMER_WIDTH = 2.4
    private const val HOURGLASS_SIZE = 0.6
    private const val BROWN = 0xFF8D6E63
    private const val HEARTS_DISPLAY = "gameplay:hearts"
    private const val HEARTS = 3
    private const val HEART_SCALE = 0.6
    private const val HEARTS_X = 2.6
    private const val HEARTS_Y = -4.0
    private const val BURST = 10L
    private const val SHAKE = 3L
    private const val SHAKE_SECONDS = 0.3
    private const val GOLD = 0xFFFFC107
    private const val CYAN = 0xFF00BCD4
    private const val RED = 0xFFF44336
    private val HIT = SoundEffect(SoundPreset.Hit)

    private const val PLAYER = "player"
    private const val PROVENANCE = "SpawnKit pixel kit"
    private const val CONTROLS = "gameplay:controls"
    private const val MOVER = "gameplay:mover"
    private const val ANIMATE = "gameplay:animate"
    private const val FLOOR = -10L
    private const val BACKDROP = -100L
    private const val BACKDROP_DETAIL = -90L
    private const val BACKDROP_WIDTH = 40.0
    private const val BACKDROP_HEIGHT = 24.0
    private const val LABEL_SIZE = 0.6
    private const val LABEL_X = -2.5
    private const val LABEL_LAYER = 100L
}
