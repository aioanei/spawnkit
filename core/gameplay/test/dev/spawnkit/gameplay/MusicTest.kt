package dev.spawnkit.gameplay

import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.Editor
import dev.spawnkit.editing.OperationResult
import dev.spawnkit.editing.buildSceneWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Background music (#147): the song format, which song a scene plays, and the Music kit pieces. */
class MusicTest {
    private val engine = StandardEngine()
    private val editor = Editor(engine.runtime, programs = engine.programs)
    private val scene =
        editor.project.scenes
            .first()
            .id

    private fun put(piece: String) =
        assertIs<OperationResult.Applied>(
            editor.apply(
                engine.operations.build(
                    "add_kit_piece",
                    mapOf("scene" to scene, "piece" to piece, "x" to 0.0, "y" to 0.0),
                    editor.catalogContext(),
                ),
            ),
        )

    private fun musicObjects() =
        editor.project
            .scene(scene)!!
            .objects
            .filter { it.component("gameplay:music") != null }

    private fun played() = engine.music(buildSceneWorld(engine.runtime, engine.playProject(editor.project), scene, engine.programs).world)

    @Test
    fun tracksAreSixteenStepsOfNotesDrumsAndRests() {
        val song = Music(melody = "1.8x", bass = "", drums = "ksh.q")
        assertEquals(listOf(0, null, 7, null) + List(12) { null }, song.melodySteps(), "x is a rest, and short tracks are padded")
        assertEquals(List(16) { null }, song.bassSteps())
        assertEquals(listOf(Music.Drum.Kick, Music.Drum.Snare, Music.Drum.HiHat, null, null) + List(11) { null }, song.drumSteps())
        assertFalse(song.silent)
        assertTrue(Music(melody = "", bass = "....", drums = "").silent)
        assertTrue(Music.isNoteTrack(Music.SUNNY.melody) && Music.isDrumTrack(Music.SPOOKY.drums))
        assertFalse(Music.isNoteTrack("19") || Music.isDrumTrack("kx") || Music.isNoteTrack("1".repeat(17)))
    }

    @Test
    fun aSceneLoopsTheSongOfItsMusicObjectAndNoneWithout() {
        assertNull(played(), "no music object, no music")
        assertIs<OperationResult.Applied>(
            editor.apply(
                EditOperation.AddObject(
                    scene,
                    "Song",
                    components = listOf(ComponentDoc("gameplay:music", mapOf("melody" to "1234", "tempo" to 90L, "scale" to "minor"))),
                ),
            ),
        )
        assertEquals(Music(melody = "1234", tempo = 90, scale = Music.MINOR), played())
    }

    @Test
    fun aMusicPieceReplacesTheScenesOtherMusicInOneStep() {
        put("music")
        assertEquals(Music.SUNNY, played())

        put("music-spooky")

        assertEquals(1, musicObjects().size, "one song per scene")
        assertEquals(Music.SPOOKY, played())
        editor.undo()
        assertEquals(Music.SUNNY, played(), "one undo brings the first song back")
    }

    @Test
    fun aMusicPieceTakesMusicOffOtherObjectsWithoutRemovingThem() {
        val player =
            assertIs<OperationResult.Applied>(
                editor.apply(
                    EditOperation.AddObject(
                        scene,
                        "Player",
                        components = listOf(ComponentDoc("gameplay:tag", mapOf("tag" to "player")), ComponentDoc("gameplay:music")),
                    ),
                ),
            ).createdIds.single()

        put("music-spooky")

        val kept = editor.project.scene(scene)!!.find(player)!!
        assertTrue(kept.component("gameplay:tag") != null, "the player stays")
        assertNull(kept.component("gameplay:music"), "only its music goes")
        assertEquals(Music.SPOOKY, played())
    }

    @Test
    fun theMusicComponentIsDescribedForTheInspectorAndAgents() {
        val descriptor = engine.gameplay.musicDescriptor
        assertEquals(listOf("melody", "bass", "drums", "tempo", "scale", "volume"), descriptor.properties.map { it.id })
        assertTrue(descriptor.properties.all { it.authoring.description.isNotBlank() })
    }
}
