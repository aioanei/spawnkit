package dev.spawnkit.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.spawnkit.app.account.AccountIntent
import dev.spawnkit.app.account.AccountState
import dev.spawnkit.app.assistant.rememberSecretStore
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.persistence.ProjectSession
import dev.spawnkit.app.persistence.rememberProjectFiles
import dev.spawnkit.editing.RecoveryResult

/**
 * Opens the shared builder. [welcome] offers a first-use project chooser on browser and mobile entry points. Accounts
 * use [serverAddress], or the public SpawnKit server when it is `null`.
 */
@Composable
fun App(
    welcome: Boolean = false,
    serverAddress: String? = null,
) {
    CreatorApp(welcome, serverAddress = serverAddress ?: AccountState.PUBLIC_SERVER)
}

/** Launch targets used by public browser links. Unknown targets open the regular workspace. */
@Composable
fun BrowserStudio(
    entry: String,
    templateId: String?,
    serverAddress: String?,
) {
    CreatorApp(
        welcome = entry.isEmpty() && templateId == null,
        browser = true,
        entry = entry,
        serverAddress = serverAddress,
        initialTemplate = templateId,
    )
}

@Composable
private fun CreatorApp(
    welcome: Boolean,
    browser: Boolean = false,
    entry: String = "",
    serverAddress: String? = null,
    initialTemplate: String? = null,
) {
    val files = rememberProjectFiles()
    val secrets = rememberSecretStore()
    val modes = remember(secrets) { CreatorModeState(secrets) }
    val session =
        remember(files) {
            ProjectSession(files).apply {
                if ((welcome || browser) && (recovery as? RecoveryResult.Found)?.fromPrevious == false) restoreRecovery()
            }
        }
    var showWelcome by remember(session) {
        // The first-run choice (#139): shown until the creator chooses how they make games.
        mutableStateOf(welcome && modes.mode == null && session.recovery == null && !session.dirty)
    }
    var selection by remember { mutableStateOf(entry) }

    fun enter(destination: String) {
        session.startNew(null)
        selection = destination
        showWelcome = false
    }
    StudioTheme {
        if (showWelcome) {
            CreatorWelcome(
                onChoose = { choice ->
                    when (choice) {
                        "mode:ai" -> {
                            modes.choose(CreatorMode.WithAi)
                            enter("wizard")
                        }

                        "mode:plain" -> {
                            modes.choose(CreatorMode.Plain)
                            enter("")
                        }

                        else -> {
                            enter(choice)
                        }
                    }
                },
                openFile = files.picker != null,
                showBrand = !browser,
            )
        } else {
            EditorScreen(
                session.state,
                projectSession = session,
                launch = selection,
                initialTemplate = initialTemplate,
                initialAccount =
                    when (selection) {
                        "sign-in" -> AccountIntent.SignIn
                        "sign-up" -> AccountIntent.SignUp
                        else -> null
                    },
                browser = browser,
                defaultServer = serverAddress.orEmpty(),
                secrets = secrets,
                creatorMode = modes,
            )
        }
    }
}
