package dev.spawnkit.app.persistence

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.spawnkit.ai.AccountException
import dev.spawnkit.ai.CloudProject
import dev.spawnkit.ai.ProjectConflict
import dev.spawnkit.app.account.AccountState
import dev.spawnkit.editing.ProjectCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The account's games for the Project menu (C11c), when the builder has a project session. */
val LocalCloudProjects = compositionLocalOf<CloudProjects?> { null }

/**
 * Save to my account and Open from my account (C11c, design §6). Each save is a revision on the server. Saving over a
 * copy that another device changed since never overwrites it: this device's version is kept as a separate game, which
 * becomes the open game's copy, and the creator is told. Opening asks about unsaved changes first, like Open.
 */
class CloudProjects(
    private val accounts: AccountState,
    private val session: ProjectSession,
    private val scope: CoroutineScope,
) {
    /** The account's games, most recently saved first, while the dialog is open. */
    val list = mutableStateListOf<CloudProject>()

    /** The Open from my account dialog is open. */
    var choosing by mutableStateOf(false)
        private set

    var busy by mutableStateOf(false)
        private set

    /** A plain sentence about the last action, shown in the dialog and the Project menu. */
    var notice by mutableStateOf<String?>(null)
        private set

    val signedIn: Boolean get() = accounts.signedIn

    /** Saves the open game to the account: a new game the first time, then a new revision of the same one. */
    fun save() {
        if (busy || !accounts.signedIn) return
        val (snapshot, document) = session.accountCopy() ?: return
        val generation = session.state.projectGeneration
        val copy = session.cloud
        busy = true
        notice = null
        scope.launch {
            try {
                val saved = if (copy == null) accounts.createProject(document) else accounts.saveProject(copy.id, copy.revision, document)
                session.keptInAccount(generation, snapshot, saved, "Saved to your account (version ${saved.revision})")
            } catch (conflict: ProjectConflict) {
                keepBoth(generation, snapshot, document, conflict)
            } catch (problem: AccountException) {
                if (generation == session.state.projectGeneration) {
                    notice = problem.message
                    session.state.message = problem.message
                }
            } finally {
                busy = false
            }
        }
    }

    private suspend fun keepBoth(
        generation: Int,
        snapshot: dev.spawnkit.editing.Project,
        document: String,
        conflict: ProjectConflict,
    ) {
        try {
            val kept = accounts.createProject(document)
            val message = "${conflict.message} Your version was kept as a separate copy in your account."
            if (session.keptInAccount(generation, snapshot, kept, message)) {
                notice = message
                session.state.message = message
            }
        } catch (problem: AccountException) {
            val message = "${conflict.message} Your version could not be kept as a copy: ${problem.message}"
            if (generation == session.state.projectGeneration) {
                notice = message
                session.state.message = message
            }
        }
    }

    /** Opens the dialog and loads the account's games. */
    fun choose() {
        if (!accounts.signedIn) return
        choosing = true
        notice = null
        refresh()
    }

    fun close() {
        choosing = false
    }

    fun refresh() {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val games = accounts.projects()
                list.clear()
                list += games
            } catch (problem: AccountException) {
                notice = problem.message
            } finally {
                busy = false
            }
        }
    }

    /** Downloads [entry] and opens it once it decodes, asking about unsaved changes first. */
    fun open(entry: CloudProject) {
        if (busy) return
        busy = true
        notice = null
        scope.launch {
            try {
                val (copy, document) = accounts.openProject(entry.id)
                val project =
                    try {
                        ProjectCodec.decode(document)
                    } catch (problem: IllegalArgumentException) {
                        notice = "This game could not be opened; your game is kept. ${problem.message.orEmpty()}".trim()
                        return@launch
                    }
                choosing = false
                session.openFromAccount(project, copy)
            } catch (problem: AccountException) {
                notice = problem.message
            } finally {
                busy = false
            }
        }
    }

    /** Deletes [entry] from the account. The open game, and any project file, stay. */
    fun delete(entry: CloudProject) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                accounts.deleteProject(entry.id)
                list.removeAll { it.id == entry.id }
                session.forgetAccountCopy(entry.id)
                notice = "Deleted ${entry.name} from your account."
            } catch (problem: AccountException) {
                notice = problem.message
            } finally {
                busy = false
            }
        }
    }
}
