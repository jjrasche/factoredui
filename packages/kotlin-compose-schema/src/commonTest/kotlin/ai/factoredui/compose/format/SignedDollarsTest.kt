package ai.factoredui.compose.format

import ai.factoredui.compose.schema.displayedText
import kotlin.test.Test
import kotlin.test.assertEquals

class SignedDollarsTest {
    @Test
    fun a_negative_dollar_figure_puts_the_minus_before_the_dollar_sign() {
        assertEquals("-$138,899.26", dollarsText(-138_899.26))
        assertEquals("-$1,500", dollarsText(-1500.0))
        assertEquals("$0", dollarsText(-0.001))
    }

    @Test
    fun usd_whole_rounds_to_whole_dollars_and_keeps_the_minus_first() {
        assertEquals("-$138,899", displayedText(-138_899.26, "usd_whole", null))
        assertEquals("$1,235", displayedText(1234.5, "usd_whole", null))
        assertEquals("$0", wholeDollarsText(-0.4))
        assertEquals(MISSING_FIGURE, wholeDollarsText(null))
    }
}
