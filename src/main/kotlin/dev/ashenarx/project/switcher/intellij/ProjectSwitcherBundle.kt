package dev.ashenarx.project.switcher.intellij

import com.intellij.DynamicBundle
import org.jetbrains.annotations.Nls
import org.jetbrains.annotations.PropertyKey

private const val BUNDLE = "messages.ProjectSwitcherBundle"

object ProjectSwitcherBundle {

    private val bundle = DynamicBundle(ProjectSwitcherBundle::class.java, BUNDLE)

    @Nls
    fun message(@PropertyKey(resourceBundle = BUNDLE) key: String, vararg params: Any): String =
        bundle.getMessage(key, *params)
}
