package dev.spawnkit.app.presets

import dev.spawnkit.editing.GamePackage
import dev.spawnkit.editing.GamePackageCodec
import dev.spawnkit.presets.GamePresets
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Every preset releases as a game package that reads back unchanged, as the web player and the Arcade receive it. The
 * packages are written to `build/preset-packages/<id>/game.spawnkit.json` for `tools/web-player-perf.py`.
 */
class PresetPackagesTest {
    @Test
    fun everyPresetPacksAndReadsBack() {
        for (preset in GamePresets.all) {
            val encoded = GamePackageCodec.encode(GamePackage.of(preset.project()))
            assertEquals(encoded, GamePackageCodec.encode(GamePackageCodec.decode(encoded)), preset.id)
            File("build/preset-packages/${preset.id}").apply { mkdirs() }.resolve("game.spawnkit.json").writeText(encoded)
        }
    }
}
