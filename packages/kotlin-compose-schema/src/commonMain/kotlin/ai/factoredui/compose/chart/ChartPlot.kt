package ai.factoredui.compose.chart

import ai.factoredui.compose.schema.ScaledFormatReading
import ai.factoredui.compose.schema.displayedText
import ai.factoredui.compose.schema.readScaledFormat
import ai.factoredui.compose.schema.textFormatOf
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round

enum class ChartSeriesKind(val wire: String) { LINE("line"), AREA("area") }

enum class ChartSide(val wire: String) { LEFT("left"), RIGHT("right") }

data class ChartSeriesDef(
    val id: String,
    val label: String,
    val path: String,
    val kind: ChartSeriesKind,
    val side: ChartSide,
    val colour: String?,
    val stack: String,
)

data class ChartAxis(val unit: String?, val label: String?, val format: Any? = null)

/** A value at an x. A line has [from] and [to] equal to [value]; an area has the band it fills, where the stack puts it, below the zero line when [isBelow]. */
data class PlottedPoint(val x: Double, val value: Double, val from: Double, val to: Double, val isBelow: Boolean = false)

/** A series as unbroken runs of points: a row with no number at the series' path ends a run. */
data class PlottedSeries(val def: ChartSeriesDef, val runs: List<List<PlottedPoint>>)

enum class ChartXLabel(val wire: String) { NUMBER("number"), HOUR_OF_DAY("hour_of_day"), YEAR("year"), MONTH("month") }

data class ChartXAxis(val every: Double, val label: ChartXLabel)

data class ChartXTick(val x: Double, val label: String)

/** When [isDateX], each x is months since January of year 0, read from date text, and the x labels are months and years. */
data class ChartPlot(
    val series: List<PlottedSeries>,
    val axes: Map<ChartSide, ChartAxis>,
    val notices: List<String>,
    val xAxis: ChartXAxis? = null,
    val stackLabels: Map<String, String> = emptyMap(),
    val isDateX: Boolean = false,
)

data class ChartRange(val low: Double, val high: Double, val ticks: List<Double>)

data class ChartReadoutEntry(val id: String, val label: String, val value: Double, val text: String)

data class ChartReadout(val x: Double, val entries: List<ChartReadoutEntry>)

private const val DEFAULT_STACK = "stack"
private const val TARGET_TICK_STEPS = 4

private fun numberIn(fields: Map<*, *>, key: String): Double? = (fields[key] as? Number)?.toDouble()?.takeIf { it.isFinite() }

private fun numberAt(row: Map<*, *>, path: String): Double? {
    val leaf = path.split('.').fold(row as Any?) { current, key -> (current as? Map<*, *>)?.get(key) }
    return (leaf as? Number)?.toDouble()?.takeIf { it.isFinite() }
}

private fun kindOf(wire: Any?): ChartSeriesKind? = if (wire == null) ChartSeriesKind.LINE else ChartSeriesKind.entries.firstOrNull { it.wire == wire }

private fun sideOf(wire: Any?): ChartSide? = if (wire == null) ChartSide.LEFT else ChartSide.entries.firstOrNull { it.wire == wire }

private fun definitionOf(index: Int, entry: Any?): Pair<ChartSeriesDef?, String?> {
    val fields = entry as? Map<*, *> ?: return null to "chart series $index: it is not an object; it is not drawn."
    val id = fields["id"] as? String
    val path = fields["path"] as? String
    if (id == null || path == null) return null to "chart series $index: it needs an id and a path; it is not drawn."
    val kind = kindOf(fields["kind"]) ?: return null to "chart series '$id': kind must be line or area, not '${fields["kind"]}'; it is not drawn."
    val side = sideOf(fields["axis"]) ?: return null to "chart series '$id': axis must be left or right, not '${fields["axis"]}'; it is not drawn."
    return ChartSeriesDef(id, fields["label"] as? String ?: id, path, kind, side, fields["color"] as? String, fields["stack"] as? String ?: DEFAULT_STACK) to null
}

private fun formatNoticeOf(side: ChartSide, format: Any?): String? = when (format) {
    null -> null
    is String -> if (textFormatOf(format) == null) "chart axes.${side.wire}.format '$format' is not a format it knows; its numbers are drawn plain." else null
    is Map<*, *> -> (readScaledFormat(format) as? ScaledFormatReading.Refused)?.let { "chart axes.${side.wire}.${it.notice}; its numbers are drawn plain." }
    else -> "chart axes.${side.wire}.format must be a format name or object, not '$format'; its numbers are drawn plain."
}

private fun axisOf(side: ChartSide, raw: Any?, notices: MutableList<String>): ChartAxis? {
    val fields = raw as? Map<*, *> ?: return null
    val notice = formatNoticeOf(side, fields["format"])
    notice?.let { notices += it }
    return ChartAxis(fields["unit"] as? String, fields["label"] as? String, fields["format"].takeIf { notice == null })
}

private fun axesOf(raw: Any?, notices: MutableList<String> = mutableListOf()): Map<ChartSide, ChartAxis> =
    ChartSide.entries.mapNotNull { side -> axisOf(side, (raw as? Map<*, *>)?.get(side.wire), notices)?.let { side to it } }.toMap()

private val DATE_TEXT = Regex("""^(\d{4})-(\d{2})(?:-(\d{2}))?(?:[T ].*)?$""")

private fun isLeapYear(year: Int): Boolean = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

private fun daysInMonth(year: Int, month: Int): Int = when (month) {
    2 -> if (isLeapYear(year)) 29 else 28
    4, 6, 9, 11 -> 30
    else -> 31
}

/** Date text (`2026-12` or `2026-12-15`) as months since January of year 0, the day as a share of its month; null for anything else. */
fun chartMonthsOf(raw: Any?): Double? {
    val match = DATE_TEXT.matchEntire(raw as? String ?: return null) ?: return null
    val year = match.groupValues[1].toInt()
    val month = match.groupValues[2].toInt().takeIf { it in 1..12 } ?: return null
    val day = match.groupValues[3].ifEmpty { "1" }.toInt().takeIf { it in 1..daysInMonth(year, month) } ?: return null
    return year * MONTHS_PER_YEAR + (month - 1) + (day - 1).toDouble() / daysInMonth(year, month)
}

private const val MONTHS_PER_YEAR = 12

private val MONTH_NAMES = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

private fun yearOf(months: Double): Int = floor(months / MONTHS_PER_YEAR).toInt()

private fun monthNameOf(months: Double): String = MONTH_NAMES[floor(months).toInt().mod(MONTHS_PER_YEAR)]

private fun valueAt(row: Map<*, *>, path: String): Any? = path.split('.').fold(row as Any?) { current, key -> (current as? Map<*, *>)?.get(key) }

private fun xOf(row: Map<*, *>, path: String, isDateX: Boolean): Double? = if (isDateX) chartMonthsOf(valueAt(row, path)) else numberAt(row, path)

private fun boundOf(bounds: Map<*, *>, key: String): Double? = numberIn(bounds, key) ?: chartMonthsOf(bounds[key])

private fun windowed(rows: List<Pair<Double, Map<*, *>>>, window: Any?): List<Pair<Double, Map<*, *>>> {
    val bounds = window as? Map<*, *> ?: return rows
    val start = boundOf(bounds, "from")
    val from = start ?: Double.NEGATIVE_INFINITY
    val to = boundOf(bounds, "to") ?: start?.let { first -> numberIn(bounds, "length")?.let { first + it } } ?: Double.POSITIVE_INFINITY
    return rows.filter { (x, _) -> x in from..to }
}

private class StackEdges(var up: Double = 0.0, var down: Double = 0.0)

private fun bandOf(value: Double, isBelow: Boolean, edges: StackEdges): Pair<Double, Double> =
    if (isBelow) (edges.down to edges.down + value).also { edges.down += value } else (edges.up to edges.up + value).also { edges.up += value }

private fun signsUpTo(values: List<Double?>): List<Boolean?> {
    var sign: Boolean? = null
    return values.map { value ->
        sign = when {
            value == null -> null
            value < 0 -> true
            value > 0 -> false
            else -> sign
        }
        sign
    }
}

/** Whether each value stacks below zero: by its own sign, and for a zero by the nearest nonzero value before it in its run, else after it, else above. */
private fun belowOf(values: List<Double?>): List<Boolean?> {
    val before = signsUpTo(values)
    val after = signsUpTo(values.asReversed()).asReversed()
    return values.indices.map { index -> values[index]?.let { value -> if (value != 0.0) value < 0 else before[index] ?: after[index] ?: false } }
}

private fun plottedPoint(def: ChartSeriesDef, x: Double, value: Double, isBelow: Boolean, edges: StackEdges): PlottedPoint =
    if (def.kind == ChartSeriesKind.AREA) bandOf(value, isBelow, edges).let { (from, to) -> PlottedPoint(x, value, from, to, isBelow) } else PlottedPoint(x, value, value, value)

private fun pointsOf(defs: List<ChartSeriesDef>, rows: List<Pair<Double, Map<*, *>>>): Map<String, List<PlottedPoint?>> {
    val values = defs.associate { def -> def.id to rows.map { (_, row) -> numberAt(row, def.path) } }
    val below = values.mapValues { (_, series) -> belowOf(series) }
    val points = defs.associate { it.id to mutableListOf<PlottedPoint?>() }
    rows.forEachIndexed { index, (x, _) ->
        val edges = mutableMapOf<Pair<ChartSide, String>, StackEdges>()
        defs.forEach { def ->
            val value = values.getValue(def.id)[index]
            val isBelow = below.getValue(def.id)[index] ?: false
            points.getValue(def.id).add(value?.let { plottedPoint(def, x, it, isBelow, edges.getOrPut(def.side to def.stack) { StackEdges() }) })
        }
    }
    return points
}

private fun runsOf(points: List<PlottedPoint?>): List<List<PlottedPoint>> {
    val runs = mutableListOf<MutableList<PlottedPoint>>()
    var current: MutableList<PlottedPoint>? = null
    points.forEach { point ->
        if (point == null) {
            current = null
        } else {
            val run = current ?: mutableListOf<PlottedPoint>().also { runs.add(it); current = it }
            run.add(point)
        }
    }
    return runs
}

private fun crossingBetween(before: PlottedPoint, after: PlottedPoint): Pair<PlottedPoint, PlottedPoint> {
    val share = abs(before.value) / (abs(before.value) + abs(after.value))
    val x = before.x + (after.x - before.x) * share
    return PlottedPoint(x, 0.0, before.from, before.from, before.isBelow) to PlottedPoint(x, 0.0, after.from, after.from, after.isBelow)
}

/** A run of an area as the pieces to fill: where it goes from above zero to below, a piece ends at the straight-line crossing and the next begins there. */
fun chartAreaPieces(run: List<PlottedPoint>): List<List<PlottedPoint>> {
    val pieces = mutableListOf(mutableListOf<PlottedPoint>())
    run.forEachIndexed { index, point ->
        val before = run.getOrNull(index - 1)
        if (before != null && before.isBelow != point.isBelow) {
            val (ending, beginning) = crossingBetween(before, point)
            pieces.last().add(ending)
            pieces.add(mutableListOf(beginning))
        }
        pieces.last().add(point)
    }
    return pieces
}
private fun noRowsNotice(): String = "chart: rows must be a list of objects."

private fun noXNotice(): String = "chart: x must name the path of each row's x value."

private fun skippedRowsNotice(count: Int, xPath: String, isDateX: Boolean): String? =
    if (count == 0) null else "chart: $count row${if (count == 1) " has" else "s have"} no ${if (isDateX) "date (YYYY-MM or YYYY-MM-DD)" else "number"} at '$xPath'; ${if (count == 1) "it is" else "they are"} not drawn."

private fun dateLabelNotice(xAxis: ChartXAxis?, isDateX: Boolean): String? {
    val isDateLabel = xAxis?.label == ChartXLabel.YEAR || xAxis?.label == ChartXLabel.MONTH
    return if (isDateLabel && !isDateX) "chart x_axis: as ${xAxis?.label?.wire} needs date text (YYYY-MM or YYYY-MM-DD) at x; ticks are labelled as numbers." else null
}

/** The chart's rows as series of points: the window applied, each value read by its path, each area stacked in series order. */
fun plotChart(props: Map<String, Any?>): ChartPlot {
    val axisNotices = mutableListOf<String>()
    val axes = axesOf(props["axes"], axisNotices)
    val rawRows = (props["rows"] as? List<*>)?.filterIsInstance<Map<*, *>>() ?: return ChartPlot(emptyList(), axes, listOf(noRowsNotice()) + axisNotices)
    val xPath = props["x"] as? String ?: return ChartPlot(emptyList(), axes, listOf(noXNotice()) + axisNotices)
    val isDateX = rawRows.firstNotNullOfOrNull { valueAt(it, xPath) } is String
    val positioned = rawRows.mapNotNull { row -> xOf(row, xPath, isDateX)?.let { it to row } }
    val rows = windowed(positioned, props["window"])
    val entries = (props["series"] as? List<*>).orEmpty().mapIndexed { index, entry -> definitionOf(index, entry) }
    val defs = entries.mapNotNull { it.first }
    val points = pointsOf(defs, rows)
    val drawn = defs.filter { def -> points.getValue(def.id).any { it != null } }
    val absentNotices = defs.filter { it !in drawn }.associate { it.id to "chart series '${it.id}': no row has a number at '${it.path}'; it is not drawn." }
    val seriesNotices = entries.mapNotNull { entry -> entry.second ?: entry.first?.let { absentNotices[it.id] } }
    val plotted = drawn.map { PlottedSeries(it, runsOf(points.getValue(it.id))) }
    val (readAxis, xAxisNotices) = xAxisOf(props["x_axis"])
    val dateNotice = dateLabelNotice(readAxis, isDateX)
    val xAxis = if (dateNotice != null) readAxis?.copy(label = ChartXLabel.NUMBER) else readAxis
    val notices = listOfNotNull(skippedRowsNotice(rawRows.size - positioned.size, xPath, isDateX)) + seriesNotices + xAxisNotices + listOfNotNull(dateNotice) + axisNotices
    return ChartPlot(plotted, axes, notices, xAxis, stackLabelsOf(props["stack_labels"]), isDateX)
}

private fun stackLabelsOf(raw: Any?): Map<String, String> =
    (raw as? Map<*, *>).orEmpty().mapNotNull { (stack, label) -> (stack as? String)?.let { name -> (label as? String)?.takeIf { it.isNotEmpty() }?.let { name to it } } }.toMap()

fun chartWindowLabel(props: Map<String, Any?>): String? {
    val labelPath = props["row_label"] as? String ?: return null
    val xPath = props["x"] as? String ?: return null
    val rows = (props["rows"] as? List<*>)?.filterIsInstance<Map<*, *>>() ?: return null
    val isDateX = rows.firstNotNullOfOrNull { valueAt(it, xPath) } is String
    val first = windowed(rows.mapNotNull { row -> xOf(row, xPath, isDateX)?.let { it to row } }, props["window"]).firstOrNull() ?: return null
    return labelPath.split('.').fold(first.second as Any?) { current, key -> (current as? Map<*, *>)?.get(key) }.let { it as? String }
}

data class ChartLegendEntry(val label: String, val seriesIds: List<String>)

fun chartLegend(plot: ChartPlot): List<ChartLegendEntry> {
    val entries = mutableListOf<ChartLegendEntry>()
    plot.series.forEach { series ->
        val group = plot.stackLabels[series.def.stack]?.takeIf { series.def.kind == ChartSeriesKind.AREA }
        val at = group?.let { label -> entries.indexOfFirst { it.label == label } } ?: -1
        if (at >= 0) entries[at] = entries[at].copy(seriesIds = entries[at].seriesIds + series.def.id) else entries += ChartLegendEntry(group ?: series.def.label, listOf(series.def.id))
    }
    return entries
}

private fun xAxisOf(raw: Any?): Pair<ChartXAxis?, List<String>> {
    val fields = raw as? Map<*, *> ?: return null to emptyList()
    val every = numberIn(fields, "every")?.takeIf { it > 0 } ?: return null to listOf("chart x_axis: every must be a number above zero; no ticks are drawn.")
    val label = if (fields["as"] == null) ChartXLabel.NUMBER else ChartXLabel.entries.firstOrNull { it.wire == fields["as"] }
    if (label == null) return ChartXAxis(every, ChartXLabel.NUMBER) to listOf("chart x_axis: as must be number, hour_of_day, year or month, not '${fields["as"]}'; ticks are labelled as numbers.")
    return ChartXAxis(every, label) to emptyList()
}

private fun twoDigits(value: Int): String = if (value < 10) "0$value" else value.toString()

private fun clockOf(x: Double): String {
    val hours = ((x % 24) + 24) % 24
    val whole = floor(hours).toInt()
    return "${twoDigits(whole)}:${twoDigits(round((hours - whole) * 60).toInt() % 60)}"
}

private fun stepInX(axis: ChartXAxis): Double = if (axis.label == ChartXLabel.YEAR) axis.every * MONTHS_PER_YEAR else axis.every

private fun tickLabelOf(axis: ChartXAxis, x: Double): String = when (axis.label) {
    ChartXLabel.HOUR_OF_DAY -> clockOf(x)
    ChartXLabel.YEAR -> yearOf(x).toString()
    ChartXLabel.MONTH -> "${monthNameOf(x)} ${yearOf(x)}"
    ChartXLabel.NUMBER -> formatChartValue(x)
}

/** The labelled marks along the x axis: one at each multiple of the axis step inside the rows drawn; a year step counts whole years from January. */
fun chartXTicks(plot: ChartPlot): List<ChartXTick> {
    val axis = plot.xAxis ?: return emptyList()
    val (low, high) = chartXRange(plot) ?: return emptyList()
    val step = stepInX(axis)
    val first = ceil(low / step).toLong()
    val last = floor(high / step).toLong()
    return (first..last).map { index -> (index * step).let { x -> ChartXTick(x, tickLabelOf(axis, x)) } }
}

/** An x as it is read out: a month and year for date x, else the plain figure. */
fun chartXText(plot: ChartPlot, x: Double): String = if (plot.isDateX) "${monthNameOf(x)} ${yearOf(x)}" else formatChartValue(x)

/** A value on an axis as that axis' format draws it, or the plain figure when it names none. */
fun chartAxisValueText(plot: ChartPlot, side: ChartSide, value: Double): String =
    plot.axes[side]?.format?.let { displayedText(value, it, null) } ?: formatChartValue(value)

private fun valuesOnSide(plot: ChartPlot, side: ChartSide): List<Double> =
    plot.series.filter { it.def.side == side }.flatMap { series ->
        val points = series.runs.flatten()
        if (series.def.kind == ChartSeriesKind.AREA) points.flatMap { listOf(it.from, it.to) } + 0.0 else points.map { it.value }
    }

private fun stepFor(span: Double): Double {
    val raw = span / TARGET_TICK_STEPS
    val magnitude = 10.0.pow(floor(log10(raw)))
    val normalised = raw / magnitude
    val factor = when {
        normalised <= 1.0 -> 1.0
        normalised <= 2.0 -> 2.0
        normalised <= 5.0 -> 5.0
        else -> 10.0
    }
    return factor * magnitude
}

/** The axis on a side: the round numbers that enclose its values, and always zero when it holds an area. */
fun chartRange(plot: ChartPlot, side: ChartSide): ChartRange? {
    val values = valuesOnSide(plot, side).ifEmpty { return null }
    val low = values.min()
    val high = values.max()
    val (spanLow, spanHigh) = if (low == high) (low - 1.0) to (high + 1.0) else low to high
    val step = stepFor(spanHigh - spanLow)
    val first = floor(spanLow / step)
    val count = (ceil(spanHigh / step) - first).toInt()
    val ticks = (0..count).map { (first + it) * step }
    return ChartRange(ticks.first(), ticks.last(), ticks)
}

fun chartXRange(plot: ChartPlot): Pair<Double, Double>? {
    val xs = plot.series.flatMap { series -> series.runs.flatten().map { it.x } }.ifEmpty { return null }
    return xs.min() to xs.max()
}

fun formatChartValue(value: Double): String {
    val rounded = round(value * 100) / 100
    return if (rounded == floor(rounded)) rounded.toLong().toString() else rounded.toString()
}

private fun textOf(plot: ChartPlot, def: ChartSeriesDef, value: Double): String =
    listOfNotNull(chartAxisValueText(plot, def.side, value), plot.axes[def.side]?.unit).joinToString(" ")

/** What every series holds at the x of the row nearest [x]: each series' own value, not the edge it is stacked to. */
fun chartReadout(plot: ChartPlot, x: Double): ChartReadout? {
    val xs = plot.series.flatMap { series -> series.runs.flatten().map { it.x } }.ifEmpty { return null }
    val nearest = xs.distinct().minWith(compareBy({ abs(it - x) }, { it }))
    val entries = plot.series.mapNotNull { series ->
        series.runs.flatten().firstOrNull { it.x == nearest }?.let { ChartReadoutEntry(series.def.id, series.def.label, it.value, textOf(plot, series.def, it.value)) }
    }
    return ChartReadout(nearest, entries)
}
