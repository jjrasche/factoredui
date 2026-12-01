package ai.factoredui.compose.render

import ai.factoredui.compose.crawl.driveScreen
import ai.factoredui.compose.schema.Spec
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val WIDTH_DP = 600
private const val HEIGHT_DP = 800
private const val SHORT_DP = 150f

private fun pageWithRowOf(childType: String) = Json.decodeFromString(
    Spec.serializer(),
    """
    { "spec_version": 1, "renderer_min": 1, "root": { "id": "page", "type": "column", "props": {}, "children": [
      { "id": "controls", "type": "row", "props": { "gap": 8 }, "children": [
        { "id": "left", "type": "$childType", "props": { "flex": 1 }, "children": [ { "id": "left.text", "type": "text", "props": { "value": "left" } } ] },
        { "id": "right", "type": "$childType", "props": { "flex": 1 }, "children": [ { "id": "right.text", "type": "text", "props": { "value": "right" } } ] } ] },
      { "id": "after", "type": "text", "props": { "value": "after the row" } } ] } }
    """,
)

private val PAGE_WITH_FLEX_COLUMN = Json.decodeFromString(
    Spec.serializer(),
    """
    { "spec_version": 1, "renderer_min": 1, "root": { "id": "page", "type": "column", "props": {}, "children": [
      { "id": "top", "type": "text", "props": { "value": "top" } },
      { "id": "body", "type": "column", "props": { "flex": 1 }, "children": [ { "id": "body.text", "type": "text", "props": { "value": "body" } } ] },
      { "id": "after", "type": "text", "props": { "value": "after the body" } } ] } }
    """,
)

class FlexAxisTest {
    @Test
    fun a_column_with_flex_in_a_row_shares_the_width_and_is_only_as_tall_as_its_content() {
        driveScreen(pageWithRowOf("column"), emptyMap(), widthDp = WIDTH_DP, heightDp = HEIGHT_DP).use { screen ->
            val controls = assertNotNull(screen.boundsOf("controls"))
            val after = assertNotNull(screen.boundsOf("after"))
            val left = assertNotNull(screen.boundsOf("left"))
            assertTrue(controls.bottom.value - controls.top.value < SHORT_DP, "the row is ${controls.bottom.value - controls.top.value} dp tall")
            assertTrue(after.top.value < SHORT_DP, "the text after the row starts at ${after.top.value} dp")
            assertTrue(left.right.value - left.left.value > WIDTH_DP * 0.4f, "the left column is ${left.right.value - left.left.value} dp wide")
        }
    }

    @Test
    fun a_row_with_flex_in_a_row_shares_the_width_and_is_only_as_tall_as_its_content() {
        driveScreen(pageWithRowOf("row"), emptyMap(), widthDp = WIDTH_DP, heightDp = HEIGHT_DP).use { screen ->
            val after = assertNotNull(screen.boundsOf("after"))
            assertTrue(after.top.value < SHORT_DP, "the text after the row starts at ${after.top.value} dp")
        }
    }

    @Test
    fun a_column_with_flex_in_a_column_still_takes_the_height_left_over() {
        driveScreen(PAGE_WITH_FLEX_COLUMN, emptyMap(), widthDp = WIDTH_DP, heightDp = HEIGHT_DP).use { screen ->
            val after = assertNotNull(screen.boundsOf("after"))
            assertTrue(after.top.value > HEIGHT_DP * 0.9f, "the text after the flex body starts at ${after.top.value} dp of $HEIGHT_DP")
        }
    }
}
