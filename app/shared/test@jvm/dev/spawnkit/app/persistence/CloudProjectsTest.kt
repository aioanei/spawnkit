package dev.spawnkit.app.persistence

import dev.spawnkit.app.TestProjectFiles
import dev.spawnkit.app.account.AccountState
import dev.spawnkit.app.account.FakeAccountService
import dev.spawnkit.app.assistant.MemorySecretStore
import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.Project
import dev.spawnkit.editing.ProjectCodec
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Save to my account and Open from my account (C11c), against a fake server with revisions. */
@OptIn(ExperimentalCoroutinesApi::class)
class CloudProjectsTest {
    private val server = FakeAccountService()
    private val session = ProjectSession(TestProjectFiles())

    private fun TestScope.signedIn(signed: Boolean = true): CloudProjects {
        val secrets =
            MemorySecretStore().apply {
                if (signed) {
                    write(AccountState.SERVER_NAME, "https://arcade.example.org")
                    write(AccountState.TOKEN_NAME, FakeAccountService.TOKEN)
                }
            }
        val accounts = AccountState(secrets, this, service = { server })
        accounts.start()
        advanceUntilIdle()
        return CloudProjects(accounts, session, this)
    }

    private fun rename(name: String) {
        session.state.apply(EditOperation.RenameProject(name))
    }

    @Test
    fun theFirstSaveKeepsANewGameAndEachLaterSaveIsAVersionOfIt() =
        runTest {
            val cloud = signedIn()
            rename("Rocket Run")
            cloud.save()
            advanceUntilIdle()

            assertEquals(1, server.kept.size)
            assertEquals(1, session.cloud?.revision)
            assertEquals(
                "Rocket Run",
                server.kept
                    .single()
                    .first.name,
            )
            assertFalse(session.dirty, "a game kept in the account counts as saved")
            assertEquals("Saved to your account (version 1)", session.status)

            rename("Rocket Run 2")
            assertTrue(session.dirty)
            cloud.save()
            advanceUntilIdle()

            assertEquals(1, server.kept.size, "the same game, a new version")
            assertEquals(2, session.cloud?.revision)
            assertEquals("Rocket Run 2", ProjectCodec.decode(server.kept.single().second).name)
        }

    @Test
    fun aLateSaveDoesNotAttachItsCopyToTheNextGame() =
        runTest {
            val cloud = signedIn()
            rename("Rocket Run")
            cloud.save()
            session.startNew(null)
            session.discardAndContinue()
            rename("Moon Run")
            advanceUntilIdle()

            assertNull(session.cloud)
            assertTrue(session.dirty)
            cloud.save()
            advanceUntilIdle()

            assertEquals(setOf("Rocket Run", "Moon Run"), server.kept.map { it.first.name }.toSet())
            assertEquals(1, session.cloud?.revision)
        }

    @Test
    fun savingOverAGameChangedOnAnotherDeviceKeepsBothCopies() =
        runTest {
            val cloud = signedIn()
            rename("Rocket Run")
            cloud.save()
            advanceUntilIdle()
            val first = server.kept.single().first
            // Another device saves a newer version of the same game.
            val other = ProjectCodec.encode(Project.blank("Rocket Run (tablet)"))
            server.saveProject(FakeAccountService.TOKEN, first.id, 1, other)

            rename("Rocket Run (phone)")
            cloud.save()
            advanceUntilIdle()

            assertEquals(2, server.kept.size)
            assertEquals(other, server.kept.first { it.first.id == first.id }.second, "the other device's version is kept")
            val copy = server.kept.single { it.first.id != first.id }
            assertEquals("Rocket Run (phone)", copy.first.name)
            assertEquals(copy.first.id, session.cloud?.id, "this device now saves to its own copy")
            assertContains(cloud.notice.orEmpty(), "Nothing was overwritten")
            assertContains(cloud.notice.orEmpty(), "separate copy")
        }

    @Test
    fun openingAGameFromTheAccountAsksAboutUnsavedChangesFirst() =
        runTest {
            val cloud = signedIn()
            server.createProject(FakeAccountService.TOKEN, ProjectCodec.encode(Project.blank("Moon Run")))
            rename("Unsaved work")

            cloud.choose()
            advanceUntilIdle()
            assertEquals(listOf("Moon Run"), cloud.list.map { it.name })
            cloud.open(cloud.list.single())
            advanceUntilIdle()

            assertEquals(ProjectAction.OpenFromAccount, session.pending)
            assertEquals("Unsaved work", session.state.project.name, "nothing changes before the creator decides")
            session.discardAndContinue()

            assertEquals("Moon Run", session.state.project.name)
            assertEquals(1, session.cloud?.id)
            assertFalse(session.dirty)
            assertFalse(cloud.choosing)
            assertEquals("Opened Moon Run from your account", session.status)
        }

    @Test
    fun cancellingKeepsTheCurrentGameAndDeletingForgetsTheCopy() =
        runTest {
            val cloud = signedIn()
            rename("Rocket Run")
            cloud.save()
            advanceUntilIdle()
            server.createProject(FakeAccountService.TOKEN, ProjectCodec.encode(Project.blank("Moon Run")))
            rename("Rocket Run 2")

            cloud.choose()
            advanceUntilIdle()
            cloud.open(cloud.list.first { it.name == "Moon Run" })
            advanceUntilIdle()
            session.cancelNavigation()
            assertEquals("Rocket Run 2", session.state.project.name)

            cloud.delete(cloud.list.first { it.name == "Rocket Run" })
            advanceUntilIdle()
            assertEquals(listOf("Moon Run"), server.kept.map { it.first.name })
            assertNull(session.cloud, "the open game is no longer kept in the account")
            assertEquals("Rocket Run 2", session.state.project.name, "deleting never touches the open game")
        }

    @Test
    fun signedOutNothingIsSentAndAnotherGameForgetsTheCopy() =
        runTest {
            val cloud = signedIn(signed = false)
            cloud.save()
            cloud.choose()
            advanceUntilIdle()
            assertTrue(server.kept.isEmpty())
            assertFalse(cloud.choosing)

            val signed = signedIn()
            signed.save()
            advanceUntilIdle()
            assertEquals(1, session.cloud?.id)
            session.startNew(null)
            assertNull(session.cloud, "a new game is not the kept one")
        }

    @Test
    fun savedTimesAreShownInUtc() {
        assertEquals("1970-01-01 00:00 UTC", saved(0))
        assertEquals("2000-02-29 00:00 UTC", saved(951_782_400_000), "a leap day")
        assertEquals("2026-11-29 23:48 UTC", saved(1_795_996_080_000))
    }
}
