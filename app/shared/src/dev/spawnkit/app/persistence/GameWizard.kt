package dev.spawnkit.app.persistence

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.spawnkit.app.ui.AiText
import dev.spawnkit.app.ui.Button
import dev.spawnkit.app.ui.FilterChip
import dev.spawnkit.app.ui.TextButton
import dev.spawnkit.app.ui.WarningText
import dev.spawnkit.app.ui.focusRing
import dev.spawnkit.gameplay.StandardEngine
import dev.spawnkit.presets.GamePresets

/** A kind of game the AI wizard builds (#139), with the complete example the Game Architect studies first. */
enum class GameType(
    val label: String,
    val pitch: String,
    val example: String,
) {
    Platformer("Platformer", "Run and jump across platforms", "Sky Hopper"),
    Adventure("Top-down adventure", "Explore a world seen from above", "Forest Quest"),
    Shooter("Shooter", "Fly and shoot at waves of enemies", "Star Defender"),
    Puzzle("Puzzle", "Find the way through a maze", "Maze Run"),
    Runner("Endless runner", "Dodge what comes, as long as you can", "NPC Dodge"),
    Tycoon("Idle tycoon", "Tap to earn, buy upgrades, grow", "Toaster Tycoon"),
}

/** How the game looks. */
enum class GameStyle(
    val label: String,
) {
    Kit("Pixel kit"),
    Photo("A character from my photo"),
    Images("My own images"),
}

/** The feeling of the game: its background, colours and sounds. */
enum class GameMood(
    val label: String,
    val looks: String,
) {
    Calm("Calm", "soft greens and blues, the day sky, gentle sounds"),
    Spooky("Spooky", "the night sky, purples and greys, low and crunchy sounds"),
    Sunny("Sunny", "bright yellows and oranges, the day sky, cheerful high sounds"),
    Space("Space", "the night sky full of stars, deep blues, laser and power-up sounds"),
}

/** How the player loses. */
enum class GameLives(
    val label: String,
) {
    Hearts("Hearts"),
    Lives("Lives"),
    None("Neither"),
}

/** Everything the wizard asks (#139). */
data class WizardChoices(
    val type: GameType,
    val style: GameStyle = GameStyle.Kit,
    val mood: GameMood = GameMood.Sunny,
    val lives: GameLives = GameLives.Hearts,
    val timer: Boolean = false,
    val levels: Int = 1,
) {
    /**
     * The description the Game Architect builds from: the choices in plain words, naming the example to study and the
     * kit pieces and blocks that give the game its feel.
     */
    fun prompt(): String =
        buildList {
            add("Make this kind of game: ${type.label.lowercase()}, ${type.pitch.lowercase()}. Study the ${type.example} example first.")
            add(
                when (style) {
                    GameStyle.Kit -> {
                        "Use the pixel kit pieces for the hero, enemies, items and tiles."
                    }

                    GameStyle.Photo -> {
                        "Make the hero from a photo: ask me to attach one, then use make_character. Use kit pieces for the rest."
                    }

                    GameStyle.Images -> {
                        "Use my own images from the game where they fit, and kit pieces for the rest."
                    }
                },
            )
            add("The mood is ${mood.label.lowercase()}: ${mood.looks}.")
            add(
                when (lives) {
                    GameLives.Hearts -> "The player has 3 hearts: add the hearts kit piece, so hits take a heart."
                    GameLives.Lives -> "The player has 3 lives, kept across scenes, shown as Lives."
                    GameLives.None -> "There are no hearts or lives: touching danger starts the level again."
                },
            )
            if (timer) add("Each level has a 30-second time limit: add the timer kit piece.")
            add(
                (if (levels == 1) "Make 1 level" else "Make $levels levels") +
                    ", with a title screen and win and lose scenes.",
            )
            add("Give it feel: sounds and sparkles for collecting, a hit sound and a shake when hurt, and a power-up sound for winning.")
            // Background music (#147) matching the mood.
            add(
                if (mood == GameMood.Spooky) {
                    "Add the spooky music kit piece to each level."
                } else {
                    "Add the music kit piece to each level, and change its tune to suit a ${mood.label.lowercase()} game."
                },
            )
        }.joinToString(" ")
}

/**
 * "Make a game with AI" (#139): three short steps (the kind of game; its style and mood; lives, a timer and how many
 * levels), then the Game Architect builds it from a description of the choices, in a new game. Without a model it
 * offers sign-in instead; once signed in, the account screen's "Back to my game choices" brings it back as it was.
 */
@Composable
fun GameWizard(
    session: ProjectSession,
    ai: NewGameAi?,
) {
    // Kept in the session, so signing in from the last step comes back to the same choices.
    var step by session::wizardStep
    var choices by session::wizardChoices
    val ready = ai?.ready == true
    val engine = remember { StandardEngine() }
    AlertDialog(
        onDismissRequest = session::closeWizard,
        modifier = Modifier.testTag("wizard"),
        // The AI wizard's titles carry the AI gradient (good_ideas #11).
        title = { AiText(listOf("What kind of game?", "How does it look?", "A few choices")[step.coerceIn(0, 2)]) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val chosen = choices
                when (step) {
                    0 -> {
                        GameTypeOptions(engine, chosen?.type) { choices = chosen?.copy(type = it) ?: WizardChoices(it) }
                    }

                    1 -> {
                        if (chosen != null) {
                            Options("Style", GameStyle.entries, chosen.style, { it.label }, "wizard-style") {
                                choices =
                                    chosen.copy(style = it)
                            }
                            Options("Mood", GameMood.entries, chosen.mood, { it.label }, "wizard-mood") { choices = chosen.copy(mood = it) }
                        }
                    }

                    else -> {
                        if (chosen != null) {
                            Options("Hearts or lives", GameLives.entries, chosen.lives, { it.label }, "wizard-lives") {
                                choices = chosen.copy(lives = it)
                            }
                            Options("Time limit", listOf(false, true), chosen.timer, { if (it) "30 seconds" else "None" }, "wizard-timer") {
                                choices = chosen.copy(timer = it)
                            }
                            Options("Levels", listOf(1, 2, 3), chosen.levels, { it.toString() }, "wizard-levels") {
                                choices = chosen.copy(levels = it)
                            }
                            if (!ready) WarningText("Building with AI needs SpawnKit AI: sign in first.")
                        }
                    }
                }
            }
        },
        confirmButton = {
            val chosen = choices
            when {
                step < 2 -> {
                    Button({ step++ }, Modifier.testTag("wizard-next"), enabled = chosen != null) { Text("Next") }
                }

                ready && chosen != null -> {
                    Button(
                        {
                            session.closeWizard()
                            session.describe(BuildRequest(chosen.prompt()))
                        },
                        Modifier.testTag("wizard-build"),
                    ) { Text("Build my game") }
                }

                else -> {
                    Button(
                        {
                            session.closeWizardForSignIn()
                            ai?.signInFromWizard?.invoke()
                        },
                        Modifier.testTag("wizard-sign-in"),
                    ) { Text("Sign in") }
                }
            }
        },
        dismissButton = {
            if (step > 0) {
                TextButton({ step-- }, Modifier.testTag("wizard-back")) { Text("Back") }
            } else {
                TextButton(session::closeWizard, Modifier.testTag("wizard-cancel")) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun GameTypeOptions(
    engine: StandardEngine,
    selected: GameType?,
    onSelect: (GameType) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (row in GameType.entries.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (type in row) {
                    val picked = selected == type
                    val outline = if (picked) colors.onSurface else colors.outlineVariant
                    val interaction = remember { MutableInteractionSource() }
                    Column(
                        Modifier
                            .weight(1f)
                            .focusRing(interaction)
                            .border(if (picked) 2.dp else 1.dp, outline, shape)
                            .clip(shape)
                            .selectable(picked, interaction, ripple(), role = Role.RadioButton) { onSelect(type) }
                            .testTag("wizard-type:${type.name}")
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Picture(
                            GamePresets.all.firstOrNull { it.name == type.example },
                            engine,
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(9f / 8f)
                                .clipToBounds()
                                .testTag("wizard-picture:${type.name}"),
                        )
                        Text(type.label, style = MaterialTheme.typography.titleSmall)
                        Text(type.pitch, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> Options(
    title: String,
    options: List<T>,
    chosen: T,
    label: (T) -> String,
    tag: String,
    onChoose: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (option in options) {
                val id = (option as? Enum<*>)?.name ?: option.toString()
                FilterChip(option == chosen, { onChoose(option) }, { Text(label(option)) }, Modifier.testTag("$tag:$id"))
            }
        }
    }
}
