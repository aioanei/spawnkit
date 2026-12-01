package dev.spawnkit.player.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import dev.spawnkit.editing.GamePackage
import dev.spawnkit.editing.GamePackageCodec
import dev.spawnkit.player.GamePlayer
import dev.spawnkit.player.PlayerMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

class GameActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val game by produceState<Result<GamePackage>?>(null) {
                value = withContext(Dispatchers.IO) { readGame() }
            }
            val loaded = game
            if (loaded == null) {
                PlayerMessage("Loading game…")
            } else {
                loaded.fold(
                    onSuccess = { GamePlayer(it, touchControls = true) },
                    onFailure = { PlayerMessage("This game cannot be opened", listOfNotNull(it.message)) },
                )
            }
        }
    }

    private fun readGame(): Result<GamePackage> =
        try {
            val stream =
                requireNotNull(javaClass.getResourceAsStream("/spawnkit/game.spawnkit.json")) {
                    "The installed app is missing its game file."
                }
            Result.success(stream.bufferedReader(Charsets.UTF_8).use { GamePackageCodec.decode(it.readText()) })
        } catch (problem: IllegalArgumentException) {
            Result.failure(problem)
        } catch (_: IOException) {
            Result.failure(IllegalArgumentException("The installed app's game file could not be read."))
        } catch (_: RuntimeException) {
            // Any other decoding failure shows the same message instead of closing the app.
            Result.failure(IllegalArgumentException("The installed app's game file could not be read."))
        }
}
