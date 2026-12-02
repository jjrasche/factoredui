package ai.factoredui.compose.render

import ai.factoredui.compose.crawl.driveScreen
import ai.factoredui.compose.schema.Spec
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val WIDTH_DP = 900
private const val HEIGHT_DP = 900
private const val WIDTH_RULE_MAX_DP = 340f

private fun pageWithChart(fill: Boolean) = Json.decodeFromString(
    Spec.serializer(),
    """
    { "spec_version": 1, "renderer_min": 1, "root": { "id": "page", "type": "column", "props": {}, "children": [
      { "id": "title", "type": "text", "props": { "value": "cash by month" } },
      { "id": "chart", "type": "chart", "props": { "flex": 1, "fill": $fill, "x": "month",
        "rows": [ { "month": "2026-12", "cash": 1 }, { "month": "2027-01", "cash": 3 }, { "month": "2027-02", "cash": 2 } ],
        "series": [ { "id": "cash", "path": "cash" } ] } } ] } }
    """,
)

private fun drawingHeightOf(fill: Boolean): Float = driveScreen(pageWithChart(fill), emptyMap(), widthDp = WIDTH_DP, heightDp = HEIGHT_DP).use { screen ->
    val chart = assertNotNull(screen.boundsOf("chart"))
    chart.bottom.value - chart.top.value
}

class ChartFillTest {
    @Test
    fun a_chart_that_fills_takes_the_height_its_flex_slot_gives_and_one_that_does_not_keeps_its_width_rule() {
        val filled = drawingHeightOf(fill = true)
        val sized = drawingHeightOf(fill = false)
        assertTrue(filled > HEIGHT_DP * 0.8f, "the filling chart is $filled dp tall of $HEIGHT_DP")
        assertTrue(sized < WIDTH_RULE_MAX_DP + 80f, "the chart sized from its width is $sized dp tall")
    }
}
