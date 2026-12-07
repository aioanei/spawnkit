package dev.spawnkit.ai

import dev.spawnkit.editing.ObjectDoc
import dev.spawnkit.editing.OperationResult
import dev.spawnkit.editing.Parameter
import dev.spawnkit.editing.Picked
import dev.spawnkit.editing.Project
import dev.spawnkit.editing.SceneDoc
import dev.spawnkit.editing.StagedChanges
import dev.spawnkit.editing.ToolDefinition
import dev.spawnkit.editing.buildFromJson
import dev.spawnkit.editing.capabilityProblems
import dev.spawnkit.editing.encodeArguments
import dev.spawnkit.editing.toolDefinitions
import dev.spawnkit.gameplay.Reachability
import dev.spawnkit.gameplay.RuleBlockCatalog
import dev.spawnkit.gameplay.RuleBlocks
import dev.spawnkit.gameplay.RuleItem
import dev.spawnkit.gameplay.StandardEngine
import dev.spawnkit.presets.GamePresets
import dev.spawnkit.runtime.ValueKind
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs
import kotlin.math.round

/** What a tool call did, so a session can react without parsing the text given to the model. */
public sealed interface ToolOutcome {
    /** Text returned to the model (JSON for structured results). */
    public val text: String

    /** A change was staged; [label] is its review label. */
    public data class Staged(
        override val text: String,
        /** Review label of the staged step. */
        public val label: String,
    ) : ToolOutcome

    /** Information was returned; nothing changed. */
    public data class Looked(
        override val text: String,
    ) : ToolOutcome

    /** The call was refused; nothing changed. */
    public data class Refused(
        override val text: String,
    ) : ToolOutcome

    /** The agent asks the creator a clarifying question and waits for the answer. */
    public data class Question(
        override val text: String,
        /** Question for the creator. */
        public val question: String,
        /** Suggested answers, possibly empty. */
        public val options: List<String>,
    ) : ToolOutcome

    /**
     * The agent wants to send the creator's photo to the image model ([AgentToolbox.MAKE_CHARACTER]). Nothing is sent
     * yet: the session waits until the creator confirms or declines.
     */
    public data class Confirm(
        override val text: String,
        /** What would be made. */
        public val request: CharacterRequest,
    ) : ToolOutcome

    /** The agent finished and summarized its proposal. */
    public data class Finished(
        override val text: String,
        /** Summary in the creator's words. */
        public val summary: String,
    ) : ToolOutcome
}

/**
 * The tools an agent can use on one staged proposal (ADR-0009). Editing tools are derived from the engine's operation
 * catalog, so they are exactly the builder's capabilities, and they only ever change [staged]. Reading tools inspect
 * the staged game, validate it in the real engine and trace rules by headless play. Agents never receive credentials:
 * no tool takes or returns keys, and outward-facing actions such as publishing are not tools. The one tool that sends
 * something off the device, [MAKE_CHARACTER], only asks: the session uploads after the creator confirms, through
 * [characters] (`null` where Character Forge is not available).
 */
public class AgentToolbox(
    private val engine: StandardEngine,
    private val staged: StagedChanges,
    private val sceneId: String,
    private val characters: CharacterMaker? = null,
) {
    /** Every tool, editing tools first. They depend only on [engine], so a server can derive the same list. */
    public val tools: List<ToolDefinition> = definitions(engine)

    /** Runs tool [name] with JSON [input]. Unknown tools and bad inputs are refused with an explanation. */
    public fun call(
        name: String,
        input: JsonObject,
    ): ToolOutcome =
        when (name) {
            LOOK -> scene(input)?.let { ToolOutcome.Looked(look(staged.project, it).toString()) } ?: unknownScene(input)
            EXAMPLE -> example(input)
            COMPONENTS -> ToolOutcome.Looked(components().toString())
            CHECK -> check(input)
            TRACE -> trace(input)
            ASK -> ask(input)
            FINISH -> finish(input)
            MAKE_CHARACTER -> character(input)
            else -> edit(name, input)
        }

    private fun edit(
        name: String,
        input: JsonObject,
    ): ToolOutcome {
        if (engine.operations[name] == null) return ToolOutcome.Refused(problem("There is no tool called '$name'"))
        // Inspection, checks and traces are about this session's scene, so it stays; the creator can delete it by hand.
        if (name == REMOVE_SCENE && (input["scene"] as? JsonPrimitive)?.content == sceneId) {
            return ToolOutcome.Refused(
                problem("The assistant is working on this scene, so it cannot delete it. The creator can delete it in the scene list."),
            )
        }
        val built = engine.operations.buildFromJson(name, input, staged.catalogContext())
        return when (val result = staged.apply(built)) {
            is OperationResult.Rejected -> {
                ToolOutcome.Refused(problem(result.message))
            }

            is OperationResult.Applied -> {
                val label = staged.labels.lastOrNull() ?: "No change"
                val text =
                    JsonObject(
                        mapOf(
                            "ok" to JsonPrimitive(true),
                            "step" to JsonPrimitive(label),
                            "created" to JsonArray(result.createdIds.map(::JsonPrimitive)),
                        ),
                    )
                ToolOutcome.Staged(text.toString(), label)
            }
        }
    }

    /** The scene named by the input's `scene`, or the session's scene; `null` when there is no such scene. */
    private fun scene(input: JsonObject): String? {
        val asked = (input["scene"] as? JsonPrimitive)?.content ?: return sceneId
        return asked.takeIf { staged.project.scene(it) != null }
    }

    private fun unknownScene(input: JsonObject): ToolOutcome.Refused {
        val names = staged.project.scenes.joinToString { "${it.id} (${it.name})" }
        return ToolOutcome.Refused(problem("There is no scene '${(input["scene"] as? JsonPrimitive)?.content}'. Scenes: $names"))
    }

    /**
     * The staged game as the creator sees it: every scene in play order (the first is where play starts), the images
     * and the ad settings, and inside scene [lookAt] the objects with their values and rules as blocks.
     */
    private fun look(
        project: Project,
        lookAt: String,
    ): JsonObject {
        val scene = checkNotNull(project.scene(lookAt))
        return JsonObject(
            mapOf(
                "game" to JsonPrimitive(project.name),
                "scenes" to scenes(project),
                "images" to
                    JsonArray(
                        project.images.map { image ->
                            JsonObject(mapOf("id" to JsonPrimitive(image.id), "name" to JsonPrimitive(image.name)))
                        },
                    ),
                "ads" to
                    JsonObject(
                        mapOf(
                            "banner" to JsonPrimitive(project.ads.banner),
                            "interstitial" to JsonPrimitive(project.ads.interstitial),
                            "every" to JsonPrimitive(project.ads.every),
                        ),
                    ),
                "scene" to JsonPrimitive(scene.id),
                "sceneName" to JsonPrimitive(scene.name),
                "objects" to
                    JsonArray(
                        scene.objects.map { obj ->
                            JsonObject(
                                mapOf(
                                    "id" to JsonPrimitive(obj.id),
                                    "name" to JsonPrimitive(obj.name),
                                    "parent" to (obj.parent?.let(::JsonPrimitive) ?: JsonNull),
                                    "components" to
                                        JsonObject(
                                            obj.components.associate { doc ->
                                                doc.componentId to
                                                    JsonObject(doc.values.mapValues { (_, value) -> plain(value) })
                                            },
                                        ),
                                    "rules" to JsonArray(RuleBlocks.decompile(obj.rules).mapIndexed { i, item -> rule(i, item) }),
                                ),
                            )
                        },
                    ),
            ),
        )
    }

    /** Every scene in play order; the first is where play starts. */
    private fun scenes(project: Project): JsonArray =
        JsonArray(
            project.scenes.mapIndexed { index, doc ->
                JsonObject(
                    mapOf(
                        "id" to JsonPrimitive(doc.id),
                        "name" to JsonPrimitive(doc.name),
                        "start" to JsonPrimitive(index == 0),
                        "objects" to JsonPrimitive(doc.objects.size),
                    ),
                )
            },
        )

    /**
     * The preset games as worked examples (C13a): the list, one game's overview, or one of its scenes in the form
     * [look] gives. Read-only: nothing is staged, and the example's IDs belong to the example.
     */
    private fun example(input: JsonObject): ToolOutcome {
        val id = (input["example"] as? JsonPrimitive)?.content
        if (id == null) {
            val list =
                GamePresets.all.map { preset ->
                    JsonObject(
                        mapOf(
                            "id" to JsonPrimitive(preset.id),
                            "name" to JsonPrimitive(preset.name),
                            "complete" to JsonPrimitive(preset.complete),
                            "pitch" to JsonPrimitive(preset.pitch),
                            "teaches" to JsonArray(preset.teaches.map(::JsonPrimitive)),
                        ),
                    )
                }
            return ToolOutcome.Looked(JsonObject(mapOf("examples" to JsonArray(list))).toString())
        }
        val preset =
            GamePresets.all.firstOrNull { it.id == id }
                ?: return ToolOutcome.Refused(problem("There is no example '$id'. Examples: ${GamePresets.all.joinToString { it.id }}"))
        val project = preset.project()
        val scene = (input["scene"] as? JsonPrimitive)?.content
        if (scene == null) {
            val overview =
                mapOf(
                    "game" to JsonPrimitive(project.name),
                    "pitch" to JsonPrimitive(preset.pitch),
                    "complete" to JsonPrimitive(preset.complete),
                    "scenes" to scenes(project),
                    "note" to JsonPrimitive("Look inside a scene with its ID. These IDs belong to the example; never use them here."),
                )
            return ToolOutcome.Looked(JsonObject(overview).toString())
        }
        if (project.scene(scene) == null) {
            return ToolOutcome.Refused(
                problem("${preset.name} has no scene '$scene'. Scenes: ${project.scenes.joinToString { "${it.id} (${it.name})" }}"),
            )
        }
        return ToolOutcome.Looked(look(project, scene).toString())
    }

    private fun rule(
        index: Int,
        item: RuleItem,
    ): JsonElement =
        when (item) {
            is RuleItem.Advanced -> {
                JsonObject(
                    mapOf(
                        "rule" to JsonPrimitive(index + 1),
                        "advanced" to JsonPrimitive(item.handler.source.label),
                        "note" to
                            JsonPrimitive(
                                "Not made of blocks; it can be moved, duplicated or deleted but not edited block by block.",
                            ),
                    ),
                )
            }

            is RuleItem.Blocks -> {
                val rule = item.rule
                val block = listOf(Parameter("block", "Block", "Block", RuleBlockCatalog.blockType))

                fun json(picked: Picked) = encodeArguments(block, mapOf("block" to picked)).getValue("block")
                JsonObject(
                    mapOf(
                        "rule" to JsonPrimitive(index + 1),
                        "reads" to JsonPrimitive(RuleBlocks.describe(rule.condition)),
                        "when" to json(RuleBlockCatalog.picked(rule.condition)),
                        "and_if" to JsonArray(rule.alsoIf.map { json(RuleBlockCatalog.picked(it)) }),
                        "do" to JsonArray(rule.actions.map { json(RuleBlockCatalog.picked(it)) }),
                    ),
                )
            }
        }

    /** Installed components and their properties, so agents choose valid IDs and values. */
    private fun components(): JsonArray =
        JsonArray(
            engine.runtime.catalog.map { descriptor ->
                JsonObject(
                    mapOf(
                        "id" to JsonPrimitive(descriptor.component.id),
                        "name" to JsonPrimitive(descriptor.component.authoring.name),
                        "help" to JsonPrimitive(descriptor.component.authoring.description),
                        "properties" to
                            JsonArray(
                                descriptor.properties.map { property ->
                                    JsonObject(
                                        mapOf(
                                            "id" to JsonPrimitive(property.id),
                                            "name" to JsonPrimitive(property.authoring.name),
                                            "kind" to JsonPrimitive(kind(property.kind)),
                                            "default" to plain(property.default),
                                        ),
                                    )
                                },
                            ),
                    ),
                )
            },
        )

    /** Problems the real engine finds in one scene or (with `all`) every scene of the staged game, as Play reports them. */
    private fun check(input: JsonObject): ToolOutcome {
        val project = staged.project
        val capabilities = project.capabilityProblems(engine.runtime)
        if (capabilities.isNotEmpty()) return ToolOutcome.Looked("The game cannot run: ${capabilities.joinToString("; ")}")
        if ((input["scene"] as? JsonPrimitive)?.content == ALL) {
            return ToolOutcome.Looked(project.scenes.joinToString("\n") { "${it.name} (${it.id}): ${check(it.id)}" })
        }
        val scene = scene(input) ?: return unknownScene(input)
        return ToolOutcome.Looked(check(scene))
    }

    private fun check(id: String): String {
        val world = staged.buildWorld(id)
        val scene = checkNotNull(staged.project.scene(id))
        val rules =
            if (world.diagnostics.isEmpty()) {
                "No problems: every object's rules are ready to run."
            } else {
                world.diagnostics.entries.joinToString("\n") { (objectId, problems) ->
                    "${scene.find(objectId)?.name ?: objectId}: " + problems.joinToString("; ") { it.message }
                }
            }
        var report = rules + phoneLayout(scene)
        // Whether a level can be played to its end (#9), searched in the real engine with the staged changes.
        val project = staged.project
        runCatching { Reachability.check(engine, project, id) }.getOrNull()?.let { reach ->
            Reachability.describe(reach) { scene -> project.scene(scene)?.name ?: scene }?.let { report += "\n$it" }
        }
        return report
    }

    /**
     * The lines check_game adds about [scene] on a phone held upright (C13c): objects it would not show and text too
     * wide for it, each on a new line; empty when the scene fits.
     */
    internal fun phoneLayout(scene: SceneDoc): String {
        val outside = offScreen(scene)
        val wide = tooWide(scene)
        var lines = ""
        if (outside.isNotEmpty()) {
            lines += "\nOff screen on a phone: ${outside.joinToString(", ")}. A phone held upright shows about x from " +
                "-$PHONE_HALF_WIDTH to $PHONE_HALF_WIDTH and y from -$PHONE_HALF_HEIGHT to $PHONE_HALF_HEIGHT around the centre. " +
                "Move them inside, or add a camera that follows the player for a bigger level."
        }
        if (wide.isNotEmpty()) {
            lines += "\nToo wide for a phone: ${wide.joinToString(", ")}. A line of text is about size × $LETTER_WIDTH × its " +
                "letters wide. Keep it within ${place(PHONE_TEXT_WIDTH)} units. " +
                "Use a smaller size, shorten the text or split it across separate Text objects."
        }
        return lines
    }

    /** Lines of text wider than a phone held upright shows, with their width; templates included, since copies show. */
    private fun tooWide(scene: SceneDoc): List<String> =
        scene.objects.mapNotNull { obj ->
            val text = obj.component(TEXT)?.values ?: return@mapNotNull null
            val line = text["text"] as? String ?: return@mapNotNull null
            val scale = (obj.component(TRANSFORM)?.values?.get("scaleX") as? Number)?.toDouble() ?: 1.0
            val width = ((text["size"] as? Number)?.toDouble() ?: 1.0) * LETTER_WIDTH * line.length * abs(scale)
            if (width > PHONE_TEXT_WIDTH) "${obj.name} (about ${place(round(width * 10) / 10)} units)" else null
        }

    /**
     * Objects players should see that a phone held upright does not show (C13c): drawn objects whose centre is outside
     * the phone's view, in a scene without a camera. Spawn templates and their parts are left out, since they are only
     * copied, and a background bigger than the view is fine because its centre is inside.
     */
    private fun offScreen(scene: SceneDoc): List<String> {
        if (scene.objects.any { it.component(CAMERA) != null }) return emptyList()

        fun ancestry(obj: ObjectDoc): List<ObjectDoc> = listOf(obj) + (obj.parent?.let(scene::find)?.let(::ancestry) ?: emptyList())

        fun coordinate(
            obj: ObjectDoc,
            axis: String,
        ): Double = (obj.component(TRANSFORM)?.values?.get(axis) as? Number)?.toDouble() ?: 0.0
        return scene.objects
            .filter { obj -> VISUALS.any { obj.component(it) != null } && ancestry(obj).none { it.component(TEMPLATE) != null } }
            .mapNotNull { obj ->
                val chain = ancestry(obj)
                val x = chain.sumOf { coordinate(it, "x") }
                val y = chain.sumOf { coordinate(it, "y") }
                if (abs(x) > PHONE_HALF_WIDTH || abs(y) > PHONE_HALF_HEIGHT) "${obj.name} (at ${place(x)}, ${place(y)})" else null
            }
    }

    private fun place(value: Double): String = if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()

    private fun trace(input: JsonObject): ToolOutcome {
        val seconds = (input["seconds"] as? JsonPrimitive)?.doubleOrNull ?: 3.0
        val held =
            (input["hold"] as? JsonArray).orEmpty().map { entry ->
                val item = entry as? JsonObject ?: return ToolOutcome.Refused(problem("Each held input needs action, from and to"))
                HeldInput(
                    item["action"]?.jsonPrimitive?.content ?: return ToolOutcome.Refused(problem("Name the input action to hold")),
                    item["from"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                    item["to"]?.jsonPrimitive?.doubleOrNull ?: seconds,
                )
            }
        val unknown = held.firstOrNull { it.action !in engine.actions }
        if (unknown != null) return ToolOutcome.Refused(problem("There is no input action '${unknown.action}'"))
        val objects = (input["objects"] as? JsonArray).orEmpty().map { it.jsonPrimitive.content }
        if (seconds <= 0.0 ||
            seconds > MAX_TRACE_SECONDS
        ) {
            return ToolOutcome.Refused(problem("Play from 0.1 to $MAX_TRACE_SECONDS seconds"))
        }
        val scene = scene(input) ?: return unknownScene(input)
        return ToolOutcome.Looked(RuleTrace(engine).run(staged.project, scene, seconds, held, objects).explain())
    }

    private fun ask(input: JsonObject): ToolOutcome {
        val question =
            input["question"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return ToolOutcome.Refused(problem("Ask a question"))
        val options = (input["options"] as? JsonArray).orEmpty().map { it.jsonPrimitive.content }
        return ToolOutcome.Question("Waiting for the creator's answer.", question, options)
    }

    private fun finish(input: JsonObject): ToolOutcome {
        val summary =
            input["summary"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return ToolOutcome.Refused(problem("Give a summary"))
        return ToolOutcome.Finished("Done.", summary)
    }

    private fun character(input: JsonObject): ToolOutcome {
        val maker = characters ?: return ToolOutcome.Refused(problem(NO_FORGE))
        maker.unavailable()?.let { return ToolOutcome.Refused(problem(it)) }
        val styles = (input["styles"] as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.content.orEmpty() }.distinct()
        if (styles.isEmpty() || styles.size > CharacterRecipe.STYLES.size) {
            return ToolOutcome.Refused(problem("Choose one to three styles: ${CharacterRecipe.STYLES.keys.joinToString()}"))
        }
        styles.firstOrNull { it !in CharacterRecipe.STYLES }?.let {
            return ToolOutcome.Refused(problem("There is no style '$it'. Choose from ${CharacterRecipe.STYLES.keys.joinToString()}"))
        }
        val use = (input["use"] as? JsonPrimitive)?.content ?: styles.first()
        if (use !in styles) return ToolOutcome.Refused(problem("The character can only use one of the styles being made"))
        val x = (input["x"] as? JsonPrimitive)?.doubleOrNull ?: 0.0
        val y = (input["y"] as? JsonPrimitive)?.doubleOrNull ?: 0.0
        return ToolOutcome.Confirm("Waiting for the creator to confirm sending the photo.", CharacterRequest(styles, use, x, y))
    }

    /**
     * Stages what Character Forge [made] for [request]: every image and a Character, as the one batch the builder's
     * "Character from photo" also makes ([CharacterRecipe]). When the requested style was refused, the Character
     * shows the first image that was made.
     */
    public fun stageCharacter(
        request: CharacterRequest,
        made: CharacterResult,
    ): ToolOutcome {
        val refused = JsonObject(made.refused.mapValues { (_, reason) -> JsonPrimitive(reason) })
        if (made.images.isEmpty()) {
            val reasons =
                made.refused.entries.joinToString("; ") { (style, reason) -> "${CharacterRecipe.describe(listOf(style))}: $reason" }
            return ToolOutcome.Refused(problem("No character could be made. ${reasons.ifEmpty { "The image model returned nothing." }}"))
        }
        val use = request.use.takeIf { style -> made.images.any { it.style == style } } ?: made.images.first().style
        val planned = checkNotNull(CharacterRecipe.batch(made.images, use, sceneId, request.x, request.y, staged.nextId))
        return when (val result = staged.apply(planned.operation)) {
            is OperationResult.Rejected -> {
                ToolOutcome.Refused(problem(result.message))
            }

            is OperationResult.Applied -> {
                val images =
                    made.images.zip(planned.imageIds) { image, id ->
                        JsonObject(
                            mapOf(
                                "id" to JsonPrimitive(id),
                                "style" to JsonPrimitive(image.style),
                                "name" to JsonPrimitive(CharacterRecipe.imageName(image)),
                            ),
                        )
                    }
                val text =
                    JsonObject(
                        mapOf(
                            "ok" to JsonPrimitive(true),
                            "step" to JsonPrimitive(CharacterRecipe.LABEL),
                            "character" to JsonPrimitive(planned.characterId),
                            "shows" to JsonPrimitive(use),
                            "images" to JsonArray(images),
                            "refused" to refused,
                        ),
                    )
                ToolOutcome.Staged(text.toString(), CharacterRecipe.LABEL)
            }
        }
    }

    /** A tool result saying, in plain words, that [message] went wrong; nothing changed. */
    public fun refusal(message: String): ToolOutcome.Refused = ToolOutcome.Refused(problem(message))

    private fun problem(message: String): String =
        JsonObject(mapOf("ok" to JsonPrimitive(false), "problem" to JsonPrimitive(message))).toString()

    private fun kind(kind: ValueKind<*>): String =
        when (kind) {
            is ValueKind.WholeNumber -> "whole number ${kind.min}..${kind.max}"
            is ValueKind.Decimal -> "number ${kind.min}..${kind.max}"
            ValueKind.YesNo -> "yes/no"
            is ValueKind.Text -> "text up to ${kind.maxLength} characters"
            is ValueKind.Choice -> "one of ${kind.options.joinToString { it.id }}"
            ValueKind.Color -> "color such as #FFC107"
            is ValueKind.ObjectReference -> "object (not editable yet)"
        }

    private fun plain(value: Any): JsonElement =
        when (value) {
            is String -> JsonPrimitive(value)
            is Boolean -> JsonPrimitive(value)
            is Long -> JsonPrimitive(value)
            is Int -> JsonPrimitive(value)
            is Double -> JsonPrimitive(value)
            is JsonElement -> value
            else -> JsonPrimitive(value.toString())
        }

    /** Names of the reading tools, and the tool definitions for an engine. */
    public companion object {
        /** Look at the staged game. */
        public const val LOOK: String = "look_at_game"

        /** Describe installed components. */
        public const val COMPONENTS: String = "describe_components"

        /** Validate in the real engine. */
        public const val CHECK: String = "check_game"

        /** Trace rules by headless play. */
        public const val TRACE: String = "trace_rules"

        /** Ask the creator. */
        public const val ASK: String = "ask_creator"

        /** Finish with a summary. */
        public const val FINISH: String = "finish"

        /** Study a preset game as a worked example (C13a). */
        public const val EXAMPLE: String = "look_at_example"

        /** Make characters from the creator's attached photo, after the creator confirms (C16b, ADR-0013). */
        public const val MAKE_CHARACTER: String = "make_character"

        /** The tools for [engine]: its operation catalog as editing tools, then the reading tools (ADR-0009). */
        public fun definitions(engine: StandardEngine): List<ToolDefinition> =
            engine.operations.toolDefinitions(engine.runtime) + readingTools(engine)

        private fun readingTools(engine: StandardEngine): List<ToolDefinition> =
            listOf(
                ToolDefinition(
                    LOOK,
                    "Look at the game. Returns every scene in play order (the first is where play starts), the images and " +
                        "the ad settings, and inside one scene every object with its ID, name, component values and rules as " +
                        "blocks (in the same form the rule tools take). Call it first, and again after changes.",
                    schema("scene" to text("Scene ID to look inside. Default: the scene the creator has open.")),
                ),
                ToolDefinition(
                    EXAMPLE,
                    "Study a ready-made SpawnKit game as a worked example, read-only. Without input it lists the examples; " +
                        "complete ones have a title screen, levels, kept values, a shop with test purchases, ads, and win and lose " +
                        "scenes. With an example it lists its scenes; with a scene too it shows that scene exactly as look_at_game " +
                        "would. Copy its patterns with the editing tools; its IDs belong to the example, never use them here.",
                    schema(
                        "example" to
                            JsonObject(
                                mapOf(
                                    "type" to JsonPrimitive("string"),
                                    "enum" to JsonArray(GamePresets.all.map { JsonPrimitive(it.id) }),
                                    "description" to JsonPrimitive("Which example."),
                                ),
                            ),
                        "scene" to text("Scene ID inside the example."),
                    ),
                ),
                ToolDefinition(
                    COMPONENTS,
                    "Describe the installed components and their properties (IDs, kinds, limits and defaults).",
                    schema(),
                ),
                ToolDefinition(
                    CHECK,
                    "Check the game in the real engine, exactly as Play does, and list rule problems. Call it before finishing.",
                    schema("scene" to text("Scene ID to check, or \"$ALL\" for every scene. Default: the scene the creator has open.")),
                ),
                ToolDefinition(
                    TRACE,
                    "Play the game headlessly in the real engine and report which rules ran, when, and which conditions were " +
                        "never true. Use it to test changes and to explain why a rule did not fire.",
                    schema(
                        "scene" to text("Scene ID to play. Default: the scene the creator has open."),
                        "seconds" to number("How long to play, up to $MAX_TRACE_SECONDS seconds. Default 3."),
                        "hold" to
                            JsonObject(
                                mapOf(
                                    "type" to JsonPrimitive("array"),
                                    "description" to JsonPrimitive("Input actions held while playing, for example input:right."),
                                    "items" to
                                        schema(
                                            "action" to
                                                JsonObject(
                                                    mapOf(
                                                        "type" to JsonPrimitive("string"),
                                                        "enum" to JsonArray(engine.actions.keys.map(::JsonPrimitive)),
                                                    ),
                                                ),
                                            "from" to number("Second when holding starts."),
                                            "to" to number("Second when holding stops."),
                                            required = listOf("action"),
                                        ),
                                ),
                            ),
                        "objects" to
                            JsonObject(
                                mapOf(
                                    "type" to JsonPrimitive("array"),
                                    "items" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
                                    "description" to JsonPrimitive("Object IDs to trace; all objects with rules when omitted."),
                                ),
                            ),
                    ),
                ),
                ToolDefinition(
                    ASK,
                    "Ask the creator a clarifying question when the request is ambiguous, instead of guessing. The session " +
                        "waits for the answer.",
                    schema(
                        "question" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
                        "options" to
                            JsonObject(
                                mapOf(
                                    "type" to JsonPrimitive("array"),
                                    "items" to JsonObject(mapOf("type" to JsonPrimitive("string"))),
                                    "description" to JsonPrimitive("Short suggested answers."),
                                ),
                            ),
                        required = listOf("question"),
                    ),
                ),
                ToolDefinition(
                    MAKE_CHARACTER,
                    "Make game characters from the photo the creator attached in this chat, with an image model, in one to " +
                        "three styles: pixel (pixel art), cartoon or chibi. You never see the photo. The creator is asked to " +
                        "confirm first, because the photo leaves the device and each style uses part of their allowance; they " +
                        "may decline. When made, the images and a Character object (a sprite of the style in use, a body, the " +
                        "player tag, walking and jumping rules) are staged and their IDs returned. Use it only when the " +
                        "creator asks for a character from their photo.",
                    schema(
                        "styles" to
                            JsonObject(
                                mapOf(
                                    "type" to JsonPrimitive("array"),
                                    "items" to
                                        JsonObject(
                                            mapOf(
                                                "type" to JsonPrimitive("string"),
                                                "enum" to JsonArray(CharacterRecipe.STYLES.keys.map(::JsonPrimitive)),
                                            ),
                                        ),
                                    "description" to JsonPrimitive("Styles to make, one image each."),
                                ),
                            ),
                        "use" to
                            JsonObject(
                                mapOf(
                                    "type" to JsonPrimitive("string"),
                                    "enum" to JsonArray(CharacterRecipe.STYLES.keys.map(::JsonPrimitive)),
                                    "description" to JsonPrimitive("Which of the styles the Character shows. Default: the first."),
                                ),
                            ),
                        "x" to number("Where the Character stands, across. Default 0."),
                        "y" to number("Where the Character stands, down. Default 0."),
                        required = listOf("styles"),
                    ),
                ),
                ToolDefinition(
                    FINISH,
                    "Finish and summarize the proposed changes in the creator's words. Nothing changes in the game until the " +
                        "creator accepts.",
                    schema("summary" to JsonObject(mapOf("type" to JsonPrimitive("string"))), required = listOf("summary")),
                ),
            )

        private fun schema(
            vararg properties: Pair<String, JsonElement>,
            required: List<String> = emptyList(),
        ): JsonObject =
            JsonObject(
                mapOf(
                    "type" to JsonPrimitive("object"),
                    "properties" to JsonObject(mapOf(*properties)),
                    "required" to JsonArray(required.map(::JsonPrimitive)),
                    "additionalProperties" to JsonPrimitive(false),
                ),
            )

        private fun number(description: String): JsonObject =
            JsonObject(mapOf("type" to JsonPrimitive("number"), "description" to JsonPrimitive(description)))

        private fun text(description: String): JsonObject =
            JsonObject(mapOf("type" to JsonPrimitive("string"), "description" to JsonPrimitive(description)))

        private const val MAX_TRACE_SECONDS = 120.0

        /** Half of what a phone held upright shows, in world units, as the preset games are laid out (C13c). */
        private const val PHONE_HALF_WIDTH = 4.5
        private const val PHONE_HALF_HEIGHT = 4.5

        /** Widest line of text a phone held upright shows whole, in world units: it shows about 7.7 across. */
        private const val PHONE_TEXT_WIDTH = 7.5

        /** Average letter width as a share of the text size, as the builder's font draws it. */
        private const val LETTER_WIDTH = 0.4
        private const val CAMERA = "graphics:camera"
        private const val TRANSFORM = "graphics:transform"
        private const val TEXT = "graphics:text"
        private const val TEMPLATE = "gameplay:template"
        private val VISUALS = listOf("graphics:shape", "graphics:text", "graphics:sprite")
        private const val REMOVE_SCENE = "remove_scene"
        private const val ALL = "all"
        private const val NO_FORGE =
            "Making characters from photos needs the creator to sign in to a SpawnKit server that offers it (Project, then Account)."
    }
}
