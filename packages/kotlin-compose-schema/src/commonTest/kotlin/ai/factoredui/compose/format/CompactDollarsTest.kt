package ai.factoredui.compose.format

import ai.factoredui.compose.schema.displayedText
import kotlin.test.Test
import kotlin.test.assertEquals

class CompactDollarsTest {
    @Test
    fun dollars_are_cut_to_three_figures_with_k_m_or_b_and_a_leading_minus() {
        assertEquals(
            listOf("$950", "$1.5k", "$500k", "-$700k", "$1.25M", "$1M", "$2.5B", "$0"),
            listOf(950.0, 1500.0, 500_000.0, -700_000.0, 1_250_000.0, 1_000_000.0, 2.5e9, 0.0).map(::compactDollarsText),
        )
    }

    @Test
    fun a_figure_that_rounds_up_to_a_thousand_of_its_mark_moves_to_the_next_mark() {
        assertEquals("$1M", compactDollarsText(999_950.0))
        assertEquals("$1k", compactDollarsText(999.7))
    }

    @Test
    fun a_text_takes_usd_compact_as_its_format() {
        assertEquals("$12.3k", displayedText(12_345, "usd_compact", null))
    }
}
