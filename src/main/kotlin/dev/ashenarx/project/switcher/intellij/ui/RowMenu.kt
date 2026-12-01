package dev.ashenarx.project.switcher.intellij.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import com.intellij.ide.actions.RevealFileAction
import com.intellij.openapi.keymap.KeymapUtil
import dev.ashenarx.project.switcher.intellij.ProjectSwitcherBundle
import dev.ashenarx.project.switcher.intellij.model.PathAction
import dev.ashenarx.project.switcher.intellij.model.ProjectItem
import org.jetbrains.jewel.ui.component.PopupMenu
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.separator
import javax.swing.KeyStroke

@Composable
internal fun RowMenu(
    item: ProjectItem,
    actions: List<PathAction>,
    isMissing: Boolean,
    keys: PopupKeys,
    onAction: (PathAction) -> Unit,
    onClose: () -> Unit,
    onDismiss: () -> Unit,
) {
    DisposableEffect(item.id) { onDispose(onDismiss) }

    PopupMenu(
        onDismissRequest = {
            onDismiss()
            true
        },
        horizontalAlignment = Alignment.Start,
    ) {
        actions.forEach { action ->
            selectableItem(
                selected = false,
                keybinding = keybindingOf(if (action == PathAction.COPY_PATH) keys.copyPath.firstOrNull() else null),
                onClick = { onAction(action) },
                enabled = action == PathAction.COPY_PATH || !isMissing,
            ) {
                Text(labelOf(action))
            }
        }

        separator()

        selectableItem(selected = false, keybinding = keybindingOf(keys.close), onClick = onClose) {
            val label = if (item is ProjectItem.Open) "popup.menu.close" else "popup.menu.remove"
            Text(ProjectSwitcherBundle.message(label))
        }
    }
}

internal val MENU_LABEL_KEYS = listOf(
    "popup.menu.copy.path",
    "popup.menu.terminal",
    "popup.menu.close",
    "popup.menu.remove",
)

internal fun labelOf(action: PathAction): String = when (action) {
    PathAction.COPY_PATH -> ProjectSwitcherBundle.message("popup.menu.copy.path")
    PathAction.REVEAL -> RevealFileAction.getActionName()
    PathAction.OPEN_IN_TERMINAL -> ProjectSwitcherBundle.message("popup.menu.terminal")
}

private fun keybindingOf(stroke: KeyStroke?): Set<String>? = stroke?.let { setOf(KeymapUtil.getKeystrokeText(it)) }
