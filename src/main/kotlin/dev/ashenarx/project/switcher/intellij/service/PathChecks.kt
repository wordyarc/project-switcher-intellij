package dev.ashenarx.project.switcher.intellij.service

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.file.Path
import kotlin.time.Duration

internal class PathChecks(private val scope: CoroutineScope, private val dispatcher: CoroutineDispatcher) {

    suspend fun matching(paths: Collection<String>, timeout: Duration, predicate: (Path) -> Boolean): Set<String> {
        val checks = paths.associateWith { path -> scope.async(dispatcher) { predicate(Path.of(path)) } }

        withTimeoutOrNull(timeout) { checks.values.joinAll() }

        val matching = checks.filterValues { it.isCompleted && it.await() }.keys
        checks.values.forEach { it.cancel() }
        return matching
    }
}
