package dev.ashenarx.project.switcher.intellij.service

import com.intellij.openapi.actionSystem.ActionPlaces
import com.intellij.openapi.actionSystem.ActionUiKind
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.ex.ActionUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import dev.ashenarx.project.switcher.intellij.model.ProjectItem

internal fun openProjectOf(item: ProjectItem.Open): Project? =
    ProjectManager.getInstance().openProjects
        .firstOrNull { !it.isDisposed && it.locationHash == item.locationHash }

internal fun perform(action: AnAction, dataContext: DataContext) {
    ActionUtil.performAction(action, eventFor(action, dataContext))
}

internal fun performIfEnabled(action: AnAction, dataContext: DataContext): Boolean {
    val event = eventFor(action, dataContext)
    ActionUtil.updateAction(action, event)
    if (!event.presentation.isEnabled) return false

    ActionUtil.performAction(action, event)
    return true
}

private fun eventFor(action: AnAction, dataContext: DataContext): AnActionEvent =
    AnActionEvent.createEvent(action, dataContext, null, ActionPlaces.POPUP, ActionUiKind.POPUP, null)
