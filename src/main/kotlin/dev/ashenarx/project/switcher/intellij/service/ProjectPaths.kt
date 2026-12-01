package dev.ashenarx.project.switcher.intellij.service

import com.intellij.ide.actions.RevealFileAction
import com.intellij.ide.impl.ProjectUtil
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.CustomizedDataContext
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.application.EDT
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import dev.ashenarx.project.switcher.intellij.model.PathAction
import dev.ashenarx.project.switcher.intellij.model.ProjectItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.datatransfer.StringSelection
import java.nio.file.Files
import java.nio.file.Path

@Service(Service.Level.APP)
class ProjectPaths(private val coroutineScope: CoroutineScope) {

    fun actionsFor(item: ProjectItem, contextProject: Project?): List<PathAction> = buildList {
        add(PathAction.COPY_PATH)
        if (RevealFileAction.isDirectoryOpenSupported()) add(PathAction.REVEAL)
        if (terminalActions().isNotEmpty() && terminalHost(item, contextProject) != null) {
            add(PathAction.OPEN_IN_TERMINAL)
        }
    }

    fun perform(item: ProjectItem, action: PathAction, contextProject: Project?) {
        when (action) {
            PathAction.COPY_PATH -> copyPath(item)
            PathAction.REVEAL -> reveal(item)
            PathAction.OPEN_IN_TERMINAL -> openInTerminal(item, contextProject)
        }
    }

    private fun copyPath(item: ProjectItem) {
        CopyPasteManager.getInstance().setContents(StringSelection(FileUtil.toSystemDependentName(item.path)))
    }

    private fun reveal(item: ProjectItem) {
        val path = Path.of(item.path)
        if (RevealFileAction.isSupported()) {
            RevealFileAction.openFile(path)
        } else {
            RevealFileAction.openDirectory(directoryOf(path))
        }
    }

    private fun openInTerminal(item: ProjectItem, contextProject: Project?) {
        val host = terminalHost(item, contextProject)
        if (host == null) {
            thisLogger().warn("No project to open a terminal in for '${item.path}'")
            return
        }

        coroutineScope.launch {
            val directory = withContext(Dispatchers.IO) {
                LocalFileSystem.getInstance().refreshAndFindFileByNioFile(directoryOf(Path.of(item.path)))
            }
            if (directory == null) {
                thisLogger().warn("Cannot open a terminal in '${item.path}': the directory is gone")
                return@launch
            }

            withContext(Dispatchers.EDT) {
                if (host.isDisposed) return@withContext
                if (item is ProjectItem.Open) ProjectUtil.focusProjectWindow(host, true)

                val context = terminalContext(host, directory)
                if (terminalActions().none { performIfEnabled(it, context) }) {
                    thisLogger().warn("No terminal action accepted '${item.path}'")
                }
            }
        }
    }

    private fun terminalHost(item: ProjectItem, contextProject: Project?): Project? = when (item) {
        is ProjectItem.Open -> openProjectOf(item)
        is ProjectItem.Recent -> contextProject?.takeUnless { it.isDisposed }
    }

    private fun terminalActions(): List<AnAction> =
        TERMINAL_ACTION_IDS.mapNotNull { ActionManager.getInstance().getAction(it) }

    companion object {
        internal val TERMINAL_ACTION_IDS = listOf("Terminal.OpenInReworkedTerminal", "Terminal.OpenInTerminal")

        fun getInstance(): ProjectPaths = service()
    }
}

internal fun terminalContext(host: Project, directory: VirtualFile): DataContext =
    CustomizedDataContext.withSnapshot(DataContext.EMPTY_CONTEXT) { sink ->
        sink[CommonDataKeys.PROJECT] = host
        sink[CommonDataKeys.VIRTUAL_FILE] = directory
    }

internal fun directoryOf(path: Path): Path = if (Files.isRegularFile(path)) path.parent ?: path else path
