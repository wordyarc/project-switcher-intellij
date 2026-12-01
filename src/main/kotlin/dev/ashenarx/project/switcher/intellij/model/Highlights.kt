package dev.ashenarx.project.switcher.intellij.model

internal data class Highlights(val name: List<IntRange>, val location: List<IntRange>, val branch: List<IntRange>) {

    val isNameOnly: Boolean get() = location.isEmpty() && branch.isEmpty()

    companion object {
        val NONE = Highlights(emptyList(), emptyList(), emptyList())
    }
}

val ProjectItem.searchText: String
    get() = searchFields.filter { it.isNotEmpty() }.joinToString(SEPARATOR)

internal fun ProjectItem.splitHighlights(ranges: List<IntRange>): Highlights {
    val fields = searchFields
    val starts = fields.runningFold(0) { start, field ->
        if (field.isEmpty()) start else start + field.length + SEPARATOR.length
    }
    val (name, location, branch) = fields.mapIndexed { i, field -> ranges.within(starts[i], field.length) }

    return Highlights(name, location, branch)
}

private const val SEPARATOR = " "

private val ProjectItem.searchFields: List<String>
    get() = listOf(displayName, location, branch.orEmpty())

private fun List<IntRange>.within(start: Int, length: Int): List<IntRange> = mapNotNull { range ->
    val first = maxOf(range.first, start)
    val last = minOf(range.last, start + length - 1)
    if (first <= last) first - start..last - start else null
}
