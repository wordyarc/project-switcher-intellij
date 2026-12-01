package dev.ashenarx.project.switcher.intellij.service

import com.intellij.testFramework.common.timeoutRunBlocking
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import kotlin.io.path.invariantSeparatorsPathString
import kotlin.io.path.name
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class PathChecksTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val hung = CountDownLatch(1)

    @AfterEach
    fun release() {
        hung.countDown()
        scope.cancel("test finished")
    }

    @Test
    fun `paths whose check finishes in time are reported, a hung one is not`() = timeoutRunBlocking {
        val checks = PathChecks(scope, Dispatchers.IO.limitedParallelism(3))

        val found = checks.matching(listOf("/yes", "/no", "/hung"), 500.milliseconds) { path ->
            if (path.name == "hung") hung.await()
            path.name != "no"
        }

        assertEquals(setOf("/yes"), found)
    }

    @Test
    fun `a check still waiting for a thread when the time runs out never starts`() = timeoutRunBlocking {
        val oneThread = Dispatchers.IO.limitedParallelism(1)
        val checks = PathChecks(scope, oneThread)
        val started = ConcurrentHashMap.newKeySet<String>()

        checks.matching(listOf("/hung", "/queued"), 200.milliseconds) { path ->
            started += path.invariantSeparatorsPathString
            if (path.name == "hung") hung.await()
            true
        }
        hung.countDown()
        withContext(oneThread) {}

        assertEquals(
            setOf("/hung"),
            started,
            "a leftover check of a popup that has moved on takes the thread from the checks of the next one",
        )
    }

    @Test
    fun `a check that finished in time is reported even if others are cut off`() = timeoutRunBlocking {
        val checks = PathChecks(scope, Dispatchers.IO.limitedParallelism(1))

        val found = checks.matching(listOf("/fast", "/hung", "/queued"), 1.seconds) { path ->
            if (path.name == "hung") hung.await()
            true
        }

        assertEquals(setOf("/fast"), found)
    }
}
