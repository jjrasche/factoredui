package ai.factoredui.compose.render

import ai.factoredui.compose.crawl.driveScreen
import ai.factoredui.compose.schema.Spec
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val PHONE_WIDTH_DP = 390
private const val PHONE_HEIGHT_DP = 844
private const val ONE_LINE_DP = 26f

private val months = listOf("2026-12", "2027-01", "2027-02", "2027-03", "2027-04")

private val VIEW = mapOf(
    "id" to "plan", "label" to "Plan",
    "columns" to months.map { mapOf("id" to it, "label" to it, "unit" to "usd") },
    "rows" to listOf(mapOf("id" to "r", "label" to "reserves never run out", "values" to months.associateWith { -138_899.26 })),
)

private val PAGE = Json.decodeFromString(
    Spec.serializer(),
    """
    { "spec_version": 1, "renderer_min": 1, "root": { "id": "page", "type": "column", "props": {}, "children": [
      { "id": "plan", "type": "table", "props": { "view": "{view}", "title": false, "show_unit": false, "display": { "units": { "usd": "usd_whole" } } } } ] } }
    """,
)

class TableWordWrapTest {
    @Test
    fun on_a_phone_a_month_header_and_a_dollar_cell_each_stay_on_one_line() {
        driveScreen(PAGE, mapOf("view" to VIEW), widthDp = PHONE_WIDTH_DP, heightDp = PHONE_HEIGHT_DP).use { screen ->
            val header = assertNotNull(screen.boundsOfText("2026-12"), "the 2026-12 header is not drawn whole")
            val cell = assertNotNull(screen.boundsOfText("-$138,899"), "the dollar cell is not drawn whole")
            assertTrue(header.bottom.value - header.top.value < ONE_LINE_DP, "the 2026-12 header is ${header.bottom.value - header.top.value} dp tall: it wrapped")
            assertTrue(cell.bottom.value - cell.top.value < ONE_LINE_DP, "the dollar cell is ${cell.bottom.value - cell.top.value} dp tall: it wrapped")
        }
    }

    @Test
    fun a_table_wider_than_a_phone_shows_a_right_edge_arrow_that_slides_the_last_column_into_view() {
        driveScreen(PAGE, mapOf("view" to VIEW), widthDp = PHONE_WIDTH_DP, heightDp = PHONE_HEIGHT_DP).use { screen ->
            val table = assertNotNull(screen.boundsOf("plan"))
            val shownBefore = screen.boundsOfText(months.last())?.let { it.right.value - it.left.value } ?: 0f
            screen.tapAt(PHONE_WIDTH_DP - 6f, (table.top.value + table.bottom.value) / 2)
            val after = assertNotNull(screen.boundsOfText(months.last()), "the last month header is not drawn after the arrow")
            assertTrue(after.right.value - after.left.value > shownBefore + 10f, "the last header shows ${after.right.value - after.left.value} dp after the arrow, $shownBefore before")
        }
    }
}
