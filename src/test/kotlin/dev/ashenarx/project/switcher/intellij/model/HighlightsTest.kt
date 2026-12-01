package dev.ashenarx.project.switcher.intellij.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class HighlightsTest {

    private val item = ProjectItem.Recent(
        displayName = "switcher",
        path = "/home/me/switcher",
        location = "~/switcher",
        branch = null,
        isWorktree = false,
    )

    @Test
    fun `ranges inside the name stay in name coordinates`() {
        val highlights = item.splitHighlights(listOf(0..2))

        assertEquals(Highlights(name = listOf(0..2), location = emptyList(), branch = emptyList()), highlights)
    }

    @Test
    fun `ranges inside the location are rebased onto the location`() {
        val highlights = item.splitHighlights(listOf(9..11))

        assertEquals(Highlights(name = emptyList(), location = listOf(0..2), branch = emptyList()), highlights)
        assertEquals("~/s", item.location.substring(0..2))
    }

    @Test
    fun `a range spanning the separator is split between the two`() {
        val highlights = item.splitHighlights(listOf(6..10))

        assertEquals(listOf(6..7), highlights.name)
        assertEquals(listOf(0..1), highlights.location)
    }

    @Test
    fun `an item without a location has no location highlights`() {
        val bare = item.copy(location = "")

        assertEquals(
            Highlights(name = listOf(0..7), location = emptyList(), branch = emptyList()),
            bare.splitHighlights(listOf(0..7)),
        )
    }

    @Test
    fun `highlights confined to the name make a name-only match`() {
        assertEquals(true, item.splitHighlights(listOf(0..2)).isNameOnly)
        assertEquals(false, item.splitHighlights(listOf(0..2, 9..9)).isNameOnly)
    }

    @Test
    fun `ranges inside the branch are rebased onto the branch`() {
        val onBranch = item.copy(branch = "feature/login")

        val highlights = onBranch.splitHighlights(listOf(28..32))

        assertEquals(Highlights(name = emptyList(), location = emptyList(), branch = listOf(8..12)), highlights)
        assertEquals("login", onBranch.branch?.substring(8..12))
    }

    @Test
    fun `without a location the branch follows the name`() {
        val bare = item.copy(location = "", branch = "main")

        assertEquals(
            Highlights(name = emptyList(), location = emptyList(), branch = listOf(0..3)),
            bare.splitHighlights(listOf(9..12)),
        )
    }

    @Test
    fun `a range spanning the location and the branch is split between the two`() {
        val highlights = item.copy(branch = "main").splitHighlights(listOf(17..21))

        assertEquals(listOf(8..9), highlights.location)
        assertEquals(listOf(0..1), highlights.branch)
    }

    @Test
    fun `a hit in the branch is not a name-only match`() {
        val highlights = item.copy(branch = "main").splitHighlights(listOf(0..2, 20..23))

        assertEquals(
            false,
            highlights.isNameOnly,
            "a name hit must not outrank a project only because its branch also matched",
        )
    }
}
