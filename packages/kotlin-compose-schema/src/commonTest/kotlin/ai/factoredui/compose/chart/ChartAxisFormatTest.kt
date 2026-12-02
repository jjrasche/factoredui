package ai.factoredui.compose.chart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private val MONTHLY_ROWS = listOf("2026-11", "2026-12", "2027-01", "2027-06", "2028-01", "2028-03").mapIndexed { index, month ->
    mapOf("month" to month, "cash" to (index - 2) * 350_000.0, "ratio" to 0.3 + index * 0.02)
}

private fun monthlyProps(xAxis: Map<String, Any?>?, axes: Map<String, Any?> = emptyMap()): Map<String, Any?> = mapOf(
    "rows" to MONTHLY_ROWS,
    "x" to "month",
    "series" to listOf(mapOf("id" to "cash", "path" to "cash"), mapOf("id" to "ratio", "path" to "ratio", "axis" to "right")),
    "axes" to axes,
) + listOfNotNull(xAxis?.let { "x_axis" to it })

class ChartAxisFormatTest {
    @Test
    fun date_text_at_x_places_each_row_by_its_month_and_a_day_as_a_share_of_its_month() {
        assertEquals(2026 * 12 + 11.0, chartMonthsOf("2026-12"))
        assertEquals(2027 * 12 + 1 + 14.0 / 28, chartMonthsOf("2027-02-15"))
        assertEquals(listOf(null, null, null), listOf("2027-13", "2027-02-30", "Dec 2026").map(::chartMonthsOf))
        val plot = plotChart(monthlyProps(null))
        assertTrue(plot.isDateX)
        assertEquals(listOf(24322.0, 24323.0, 24324.0, 24329.0), plot.series.first().runs.single().take(4).map { it.x })
    }

    @Test
    fun a_year_axis_ticks_each_january_by_its_year_and_a_month_axis_ticks_by_month_and_year() {
        assertEquals(listOf("2027", "2028"), chartXTicks(plotChart(monthlyProps(mapOf("as" to "year", "every" to 1)))).map { it.label })
        val months = chartXTicks(plotChart(monthlyProps(mapOf("as" to "month", "every" to 6)))).map { it.label }
        assertEquals(listOf("Jan 2027", "Jul 2027", "Jan 2028"), months)
    }

    @Test
    fun a_date_x_is_read_out_as_its_month_and_year() {
        val plot = plotChart(monthlyProps(null))
        val readout = assertNotNull(chartReadout(plot, assertNotNull(chartMonthsOf("2026-12"))))
        assertEquals("Dec 2026", chartXText(plot, readout.x))
    }

    @Test
    fun an_axis_format_draws_its_ticks_and_the_readout_as_a_text_with_that_format_would() {
        val plot = plotChart(monthlyProps(null, mapOf("left" to mapOf("format" to "usd_compact"), "right" to mapOf("format" to "percent"))))
        assertEquals("-$700k", chartAxisValueText(plot, ChartSide.LEFT, -700_000.0))
        assertEquals("36%", chartAxisValueText(plot, ChartSide.RIGHT, 0.36))
        val readout = assertNotNull(chartReadout(plot, assertNotNull(chartMonthsOf("2026-11"))))
        assertEquals(listOf("-$700k", "30%"), readout.entries.map { it.text })
    }

    @Test
    fun a_format_it_cannot_read_is_named_and_that_axis_is_drawn_plain() {
        val plot = plotChart(monthlyProps(null, mapOf("left" to mapOf("format" to "usdd"))))
        assertTrue(plot.notices.any { it.startsWith("chart axes.left.format 'usdd'") }, plot.notices.toString())
        assertEquals("1500", chartAxisValueText(plot, ChartSide.LEFT, 1500.0))
    }

    @Test
    fun a_year_axis_over_number_x_is_named_and_labelled_as_numbers() {
        val numberRows = listOf(mapOf("t" to 0, "v" to 1), mapOf("t" to 24, "v" to 2))
        val plot = plotChart(mapOf("rows" to numberRows, "x" to "t", "series" to listOf(mapOf("id" to "v", "path" to "v")), "x_axis" to mapOf("as" to "year", "every" to 12)))
        assertTrue(plot.notices.any { it.startsWith("chart x_axis: as year needs date text") }, plot.notices.toString())
        assertEquals(listOf("0", "12", "24"), chartXTicks(plot).map { it.label })
    }
}
