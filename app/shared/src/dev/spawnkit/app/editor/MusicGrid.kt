package dev.spawnkit.app.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.spawnkit.app.ui.FilterChip
import dev.spawnkit.app.ui.OutlinedButton
import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.ObjectDoc
import dev.spawnkit.gameplay.Music
import dev.spawnkit.player.LocalSoundOutput

/** One track of the step sequencer: its property, its name, and the choices a step can take. */
private enum class Track(
    val property: String,
    val label: String,
    val choices: List<Pair<Char, String>>,
) {
    Melody("melody", "Melody", notes()),
    Bass("bass", "Bass", notes()),
    Drums("drums", "Drums", listOf('.' to "Rest") + Music.Drum.entries.map { it.symbol to it.label }),
}

/** This track of [song]. */
private fun Track.default(song: Music): String =
    when (this) {
        Track.Melody -> song.melody
        Track.Bass -> song.bass
        Track.Drums -> song.drums
    }

private fun notes(): List<Pair<Char, String>> = listOf('.' to "Rest") + ('1'..'8').map { it to it.toString() }

/** What a step shows: the note number, the drum's initial, or nothing for a rest. */
private fun shown(step: Char): String = if (step == '.') "" else step.uppercase()

/**
 * The tiny step sequencer of a Music component (#147): three tracks of [Music.STEPS] steps, eight to a line so each step
 * is big enough to tap on a phone. Tapping a step selects it; the choices below set it. Each change is one ordinary
 * property change, the `set_property` operation agents use. Listen loops the song until it is tapped again or the
 * object is left.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MusicGrid(
    state: EditorState,
    obj: ObjectDoc,
    values: Map<String, Any?>,
) {
    val sound = LocalSoundOutput.current
    var picked by remember(obj.id) { mutableStateOf<Pair<Track, Int>?>(null) }
    var listening by remember(obj.id) { mutableStateOf(false) }
    val song =
        Music(
            melody = values["melody"] as? String ?: Music.SUNNY.melody,
            bass = values["bass"] as? String ?: Music.SUNNY.bass,
            drums = values["drums"] as? String ?: Music.SUNNY.drums,
            tempo = values["tempo"] as? Long ?: Music.DEFAULT_TEMPO,
            scale = values["scale"] as? String ?: Music.MAJOR,
            volume = values["volume"] as? Long ?: Music.DEFAULT_VOLUME,
        )
    // Play plays the game's own music, so Listen steps aside while the game runs.
    val playing = state.play != null
    LaunchedEffect(playing) { if (playing) listening = false }
    // Listening follows every change, and stops when the object is no longer shown. It stops only what it started.
    DisposableEffect(listening, song) {
        if (listening) {
            sound.music(song)
            onDispose { sound.music(null) }
        } else {
            onDispose {}
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("music-grid")) {
        if (!playing) {
            OutlinedButton({ listening = !listening }, Modifier.testTag("music-listen")) {
                Text(if (listening) "Stop listening" else "Listen")
            }
        }
        for (track in Track.entries) {
            // A new Music component stores no tracks yet: it plays, and shows, the default song.
            // Anything but a note, a drum or a rest plays as a rest, so it shows as one.
            val steps =
                Music.steps(values[track.property] as? String ?: track.default(song)).map { step ->
                    if (track.choices.any { it.first == step }) step else '.'
                }
            Text(track.label, style = MaterialTheme.typography.labelMedium)
            for (line in 0 until Music.STEPS / LINE) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
                    for (i in line * LINE until (line + 1) * LINE) {
                        val step = steps[i]
                        val chosen = picked == track to i
                        val choice = track.choices.firstOrNull { it.first == step }?.second ?: "Rest"
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .heightIn(min = 32.dp)
                                .background(
                                    when {
                                        chosen -> MaterialTheme.colorScheme.onSurface
                                        step != '.' -> MaterialTheme.colorScheme.secondaryContainer
                                        else -> MaterialTheme.colorScheme.surface
                                    },
                                    MaterialTheme.shapes.extraSmall,
                                ).border(
                                    if (i % 4 == 0) 2.dp else 1.dp,
                                    MaterialTheme.colorScheme.outline,
                                    MaterialTheme.shapes.extraSmall,
                                ).clickable { picked = if (chosen) null else track to i }
                                .semantics {
                                    selected = chosen
                                    contentDescription = "${track.label} step ${i + 1}: $choice"
                                }.testTag("music-step:${track.property}:$i"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                shown(step),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (chosen) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
            val (pickedTrack, index) = picked ?: continue
            if (pickedTrack != track) continue
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((symbol, label) in track.choices) {
                    FilterChip(
                        steps[index] == symbol,
                        {
                            val changed = steps.toCharArray().also { it[index] = symbol }.concatToString()
                            state.apply(
                                EditOperation.SetProperty(
                                    state.sceneId,
                                    obj.id,
                                    MUSIC,
                                    track.property,
                                    changed,
                                    // The same label as the agent tool's change of this property, so both are one identical undo step.
                                    "Change ${track.label} of ${obj.name}",
                                ),
                            )
                        },
                        { Text(label) },
                        Modifier.testTag("music-choice:${track.property}:$symbol"),
                    )
                }
            }
        }
    }
}

/** The Music component's ID. */
internal const val MUSIC = "gameplay:music"

/** The track properties the grid shows, so the inspector keeps their text fields for advanced options. */
internal val MUSIC_TRACKS: Set<String> = Track.entries.mapTo(mutableSetOf()) { it.property }

private const val LINE = 8
