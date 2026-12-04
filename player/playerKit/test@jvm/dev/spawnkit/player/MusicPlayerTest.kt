package dev.spawnkit.player

import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.Editor
import dev.spawnkit.editing.OperationResult
import dev.spawnkit.gameplay.Action
import dev.spawnkit.gameplay.Condition
import dev.spawnkit.gameplay.Music
import dev.spawnkit.gameplay.Rule
import dev.spawnkit.gameplay.RuleBlocks
import dev.spawnkit.gameplay.StandardEngine
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Background music (#147) in players: one seamless loop per song, and the song of the scene being played. */
class MusicPlayerTest {
    @Test
    fun aSongIsOneLoopOfSixteenEighthNotesAtItsTempo() {
        val fast = SoundSynth.renderSong(Music(tempo = 120))
        assertEquals(16 * SoundSynth.SAMPLE_RATE / 4, fast.size, "16 eighth notes at 120 beats a minute are 4 seconds")
        assertEquals(2 * fast.size, SoundSynth.renderSong(Music(tempo = 60)).size)
        assertContentEquals(fast, SoundSynth.renderSong(Music(tempo = 120)), "the same song renders the same")
        assertTrue(fast.any { it.toInt() != 0 })
        assertTrue(SoundSynth.renderSong(Music.SPOOKY).size > fast.size, "slower songs loop longer")
    }

    @Test
    fun aSilentSongIsSilenceOfTheSameLength() {
        val silent = SoundSynth.renderSong(Music(melody = "", bass = "", drums = ""))
        assertEquals(16 * SoundSynth.SAMPLE_RATE / 4, silent.size)
        assertTrue(silent.all { it.toInt() == 0 })
        assertTrue(SoundSynth.renderSong(Music(volume = 0)).all { it.toInt() == 0 }, "volume 0 is silent")
    }

    @Test
    fun theSessionPlaysTheSongOfTheSceneItIsIn() {
        val engine = StandardEngine()
        val editor = Editor(engine.runtime, programs = engine.programs)
        val first =
            editor.project.scenes
                .first()
                .id
        val second = (editor.apply(EditOperation.AddScene("Quiet")) as OperationResult.Applied).createdIds.single()
        val song =
            (
                editor.apply(
                    EditOperation.AddObject(first, "Song", components = listOf(ComponentDoc("gameplay:music", mapOf("tempo" to 100L)))),
                ) as OperationResult.Applied
            ).createdIds.single()
        editor.apply(
            EditOperation.SetRules(
                first,
                song,
                RuleBlocks.compile(listOf(Rule(Condition.AfterSeconds(1), actions = listOf(Action.GoToScene(second))))),
            ),
        )
        val session = engine.playSession(editor.project, first)
        assertEquals(Music(tempo = 100), session.music)
        repeat(61) {
            session.scene.world.submitInput(session.nextInput())
            session.scene.world.step()
            session.afterTick()
        }
        assertEquals(second, session.sceneId)
        assertNull(session.music, "a scene without music is quiet")
    }

    @Test
    fun outputsWithoutMusicIgnoreIt() {
        SilentSound.music(Music.SUNNY)
        SilentSound.music(null)
    }
}
