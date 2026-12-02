package ai.factoredui.compose.schema

data class ColumnClaim(val minimum: Float, val weight: Float, val fixed: Float? = null)

fun tableColumnWidths(claims: List<ColumnClaim>, room: Float): List<Float> {
    val widths = claims.map { it.fixed }.toMutableList()
    var open = claims.indices.filter { claims[it].fixed == null }
    var left = room - claims.sumOf { (it.fixed ?: 0f).toDouble() }.toFloat()
    while (open.isNotEmpty()) {
        val totalWeight = open.sumOf { claims[it].weight.toDouble() }.toFloat()
        val share = { index: Int -> if (totalWeight > 0f) left.coerceAtLeast(0f) * claims[index].weight / totalWeight else 0f }
        val held = open.filter { share(it) < claims[it].minimum }
        if (held.isEmpty()) {
            open.forEach { widths[it] = share(it) }
            break
        }
        held.forEach { widths[it] = claims[it].minimum }
        left -= held.sumOf { claims[it].minimum.toDouble() }.toFloat()
        open = open - held.toSet()
    }
    return widths.map { it ?: 0f }
}

private val WORD_BREAK = Regex("\\s+")

fun wrappingWordsOf(text: String): List<String> = text.split(WORD_BREAK).filter { it.isNotEmpty() }
