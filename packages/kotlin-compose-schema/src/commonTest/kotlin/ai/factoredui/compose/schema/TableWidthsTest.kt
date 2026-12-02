package ai.factoredui.compose.schema

import kotlin.test.Test
import kotlin.test.assertEquals

class TableWidthsTest {
    @Test
    fun flex_columns_share_the_room_by_weight_when_every_share_is_over_its_minimum() {
        assertEquals(listOf(200f, 100f, 100f), tableColumnWidths(listOf(ColumnClaim(10f, 2f), ColumnClaim(10f, 1f), ColumnClaim(10f, 1f)), 400f))
    }

    @Test
    fun a_column_under_its_minimum_is_held_there_and_the_others_share_what_is_left() {
        assertEquals(listOf(160f, 160f, 80f), tableColumnWidths(listOf(ColumnClaim(10f, 2f), ColumnClaim(160f, 1f), ColumnClaim(10f, 1f)), 400f))
    }

    @Test
    fun a_fixed_column_keeps_its_width_and_minimums_that_overflow_the_room_are_all_kept() {
        assertEquals(listOf(50f, 120f), tableColumnWidths(listOf(ColumnClaim(0f, 1f, fixed = 50f), ColumnClaim(120f, 1f)), 100f))
    }

    @Test
    fun a_header_wraps_only_between_words() {
        assertEquals(listOf("reserves", "never", "run", "out", "2026-12"), wrappingWordsOf(" reserves never  run out 2026-12"))
    }
}
