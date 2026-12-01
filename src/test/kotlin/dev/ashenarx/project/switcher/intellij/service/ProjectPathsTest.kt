package dev.ashenarx.project.switcher.intellij.service

import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionPlaces
import com.intellij.openapi.actionSystem.ActionUiKind
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.ex.ActionUtil
import com.intellij.openapi.application.EDT
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.testFramework.common.timeoutRunBlocking
import com.intellij.testFramework.junit5.TestApplication
import com.intellij.testFramework.junit5.TestDisposable
import com.intellij.testFramework.junit5.fixture.tempPathFixture
import dev.ashenarx.project.switcher.intellij.model.PathAction
import dev.ashenarx.project.switcher.intellij.model.ProjectItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.awt.datatransfer.DataFlavor
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.createDirectories
import kotlin.io.path.createFile
import kotlin.io.path.invariantSeparatorsPathString

@TestApplication
class ProjectPathsTest {

    private companion object {
        val host = indexedProjectFixture("terminal-host")
        val other = indexedProjectFixture("terminal-other")

        val REWORKED_TERMINAL = ProjectPaths.TERMINAL_ACTION_IDS.first()
        val CLASSIC_TERMINAL = ProjectPaths.TERMINAL_ACTION_IDS.last()
    }

    private val tempDir = tempPathFixture()

    private val paths get() = ProjectPaths.getInstance()

    @Test
    fun `copying a path puts it on the clipboard as the system writes it`() = timeoutRunBlocking {
        val dir = tempDir.get().resolve("copied").createDirectories()

        withContext(Dispatchers.EDT) { paths.perform(recentItem(dir), PathAction.COPY_PATH, contextProject = null) }

        assertEquals(dir.toString(), CopyPasteManager.getInstance().getContents(DataFlavor.stringFlavor))
    }

    @Test
    fun `the IDE's own terminal accepts the project and folder it is handed`() = timeoutRunBlocking {
        val directory = withContext(Dispatchers.IO) {
            checkNotNull(LocalFileSystem.getInstance().refreshAndFindFileByNioFile(tempDir.get()))
        }

        val accepting = withContext(Dispatchers.EDT) {
            val context = terminalContext(host.get(), directory)
            ProjectPaths.TERMINAL_ACTION_IDS.filter { id ->
                val action = checkNotNull(ActionManager.getInstance().getAction(id)) { "the test IDE has no $id" }
                val event =
                    AnActionEvent.createEvent(action, context, null, ActionPlaces.POPUP, ActionUiKind.POPUP, null)
                ActionUtil.updateAction(action, event)
                event.presentation.isEnabled
            }
        }

        assertEquals(
            1,
            accepting.size,
            "one terminal engine is active, and it must take a project and a folder: $accepting",
        )
    }

    @Test
    fun `with the Terminal plugin a terminal is offered, without it none is`(@TestDisposable disposable: Disposable) {
        val item = recentItem(tempDir.get())

        assertTrue(PathAction.OPEN_IN_TERMINAL in paths.actionsFor(item, host.get()))

        ProjectPaths.TERMINAL_ACTION_IDS.forEach { remove(it, disposable) }

        assertFalse(PathAction.OPEN_IN_TERMINAL in paths.actionsFor(item, host.get()))
    }

    @Test
    fun `a recent project gets no terminal when there is no project window to hold it`() {
        assertFalse(
            PathAction.OPEN_IN_TERMINAL in paths.actionsFor(recentItem(tempDir.get()), contextProject = null),
            "the IDE's terminal lives in a project's tool window",
        )
    }

    @Test
    fun `a recent project's terminal opens in the current project, started in its directory`(
        @TestDisposable disposable: Disposable,
    ) = timeoutRunBlocking {
        val terminal = terminal(disposable)
        val dir = tempDir.get().resolve("recent").createDirectories()

        withContext(Dispatchers.EDT) { paths.perform(recentItem(dir), PathAction.OPEN_IN_TERMINAL, host.get()) }

        val (project, directory) = terminal.awaitOpened()
        assertEquals(host.get().name, project)
        assertEquals(dir.invariantSeparatorsPathString, directory)
    }

    @Test
    fun `an open project's terminal opens in its own window`(@TestDisposable disposable: Disposable) =
        timeoutRunBlocking {
            val terminal = terminal(disposable)

            withContext(Dispatchers.EDT) {
                paths.perform(openItem(other.get()), PathAction.OPEN_IN_TERMINAL, host.get())
            }

            val (project, directory) = terminal.awaitOpened()
            assertEquals(
                other.get().name,
                project,
                "the terminal belongs with the project it was asked for, not the current one",
            )
            assertEquals(other.get().basePath, directory)
        }

    @Test
    fun `a project kept in an ipr file gets its terminal in the folder that holds the file`(
        @TestDisposable disposable: Disposable,
    ) = timeoutRunBlocking {
        val terminal = terminal(disposable)
        val dir = tempDir.get().resolve("legacy").createDirectories()
        val ipr = dir.resolve("legacy.ipr").createFile()

        withContext(Dispatchers.EDT) { paths.perform(recentItem(ipr), PathAction.OPEN_IN_TERMINAL, host.get()) }

        assertEquals(dir.invariantSeparatorsPathString, terminal.awaitOpened().second, "a shell cannot start in a file")
    }

    @Test
    fun `the classic terminal takes over when the reworked one declines`(@TestDisposable disposable: Disposable) =
        timeoutRunBlocking {
            val reworked = register(REWORKED_TERMINAL, FakeTerminal(enabled = false), disposable)
            val classic = register(CLASSIC_TERMINAL, FakeTerminal(), disposable)

            withContext(Dispatchers.EDT) {
                paths.perform(recentItem(tempDir.get()), PathAction.OPEN_IN_TERMINAL, host.get())
            }

            classic.awaitOpened()
            assertEquals(
                emptyList<Any>(),
                reworked.opened,
                "the reworked terminal is disabled while the classic engine is on",
            )
        }

    @Test
    fun `the reworked terminal is used when it accepts`(@TestDisposable disposable: Disposable) = timeoutRunBlocking {
        val reworked = register(REWORKED_TERMINAL, FakeTerminal(), disposable)
        val classic = register(CLASSIC_TERMINAL, FakeTerminal(), disposable)

        withContext(Dispatchers.EDT) {
            paths.perform(recentItem(tempDir.get()), PathAction.OPEN_IN_TERMINAL, host.get())
        }

        reworked.awaitOpened()
        assertEquals(emptyList<Any>(), classic.opened, "one request opens one terminal")
    }

    @Test
    fun `a directory that is gone opens no terminal`(@TestDisposable disposable: Disposable) = timeoutRunBlocking {
        val terminal = terminal(disposable)
        val gone = tempDir.get().resolve("gone")

        withContext(Dispatchers.EDT) { paths.perform(recentItem(gone), PathAction.OPEN_IN_TERMINAL, host.get()) }
        delay(500)

        assertNull(terminal.opened.firstOrNull())
    }

    private fun terminal(disposable: Disposable): FakeTerminal {
        register(REWORKED_TERMINAL, FakeTerminal(enabled = false), disposable)
        return register(CLASSIC_TERMINAL, FakeTerminal(), disposable)
    }

    private fun register(id: String, action: FakeTerminal, disposable: Disposable): FakeTerminal {
        val manager = ActionManager.getInstance()
        val original = checkNotNull(manager.getAction(id)) { "the test IDE has no $id to stand in for" }

        manager.replaceAction(id, action)
        Disposer.register(disposable) { manager.replaceAction(id, original) }
        return action
    }

    private fun remove(id: String, disposable: Disposable) {
        val manager = ActionManager.getInstance()
        val original = checkNotNull(manager.getAction(id)) { "the test IDE has no $id to remove" }

        manager.unregisterAction(id)
        Disposer.register(disposable) { manager.registerAction(id, original) }
    }

    private fun recentItem(path: Path) = ProjectItem.Recent(
        displayName = path.fileName.toString(),
        path = path.invariantSeparatorsPathString,
        location = path.invariantSeparatorsPathString,
        branch = null,
        isWorktree = false,
    )

    private fun openItem(project: Project) = ProjectItem.Open(
        locationHash = project.locationHash,
        displayName = project.name,
        path = project.basePath.orEmpty(),
        location = project.basePath.orEmpty(),
        branch = null,
        isWorktree = false,
        isCurrent = false,
    )

    private class FakeTerminal(private val enabled: Boolean = true) : AnAction() {

        val opened = CopyOnWriteArrayList<Pair<String?, String?>>()

        override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT

        override fun update(e: AnActionEvent) {
            e.presentation.isEnabled = enabled && e.project != null && e.getData(CommonDataKeys.VIRTUAL_FILE) != null
        }

        override fun actionPerformed(e: AnActionEvent) {
            opened += e.project?.name to e.getData(CommonDataKeys.VIRTUAL_FILE)?.path
        }

        suspend fun awaitOpened(): Pair<String?, String?> {
            while (opened.isEmpty()) delay(20)
            return opened.single()
        }
    }
}
