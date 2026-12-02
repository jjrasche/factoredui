package ai.factoredui.compose.renderer

import ai.factoredui.compose.format.MISSING_FIGURE
import ai.factoredui.compose.schema.ActionRef
import ai.factoredui.compose.schema.DisplayProfile
import ai.factoredui.compose.schema.ShownColumn
import ai.factoredui.compose.schema.SpecNode
import ai.factoredui.compose.schema.SpecNodeType
import ai.factoredui.compose.schema.SpecValue
import ai.factoredui.compose.schema.LABEL_SORT_COLUMN
import ai.factoredui.compose.schema.TableLayout
import ai.factoredui.compose.schema.TableSort
import ai.factoredui.compose.schema.actionRefOf
import ai.factoredui.compose.schema.bindingPath
import ai.factoredui.compose.schema.nextTableSort
import ai.factoredui.compose.schema.readTableSort
import ai.factoredui.compose.schema.tableRowOrder
import ai.factoredui.compose.schema.readColumnOverrides
import ai.factoredui.compose.schema.mergedProfile
import ai.factoredui.compose.schema.readDisplayProfile
import ai.factoredui.compose.schema.readTableView
import ai.factoredui.compose.schema.tableLayout
import ai.factoredui.compose.schema.ColumnClaim
import ai.factoredui.compose.schema.displayedText
import ai.factoredui.compose.schema.tableColumnWidths
import ai.factoredui.compose.schema.wrappingWordsOf
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp

val LocalDisplayProfile = compositionLocalOf<DisplayProfile?> { null }

private val PROFILE_SCOPES = setOf(
    SpecNodeType.COLUMN, SpecNodeType.ROW, SpecNodeType.STACK, SpecNodeType.SCROLLVIEW, SpecNodeType.GRID,
    SpecNodeType.CARD, SpecNodeType.LIST, SpecNodeType.TABS, SpecNodeType.MODAL,
)

/** The display profile a container's descendant tables inherit: its own `display` when it has one, else its ancestors'. */
internal fun scopedProfileOf(node: SpecNode, resolvedProps: Map<String, Any?>): DisplayProfile? {
    if (node.type !in PROFILE_SCOPES) return null
    return (resolvedProps["display"] as? Map<*, *>)?.let(::readDisplayProfile)
}

private const val LABEL_COLUMN = "label"
private const val LABEL_FLEX = 2.0
private const val VALUE_FLEX = 1.0
private const val ROW_GAP = 8.0
private const val ROW_PADDING = 4.0
private const val CELL_SLACK_DP = 2f
private val NOTICE_INK = Color(0xFFB3261E)

private fun specValueOf(raw: Any?): SpecValue = when (raw) {
    null -> SpecValue.NullValue
    is String -> SpecValue.StringValue(raw)
    is Boolean -> SpecValue.BooleanValue(raw)
    is Number -> SpecValue.NumberValue(raw.toDouble())
    is List<*> -> SpecValue.ArrayValue(raw.map(::specValueOf))
    is Map<*, *> -> SpecValue.ObjectValue(raw.entries.associate { it.key.toString() to specValueOf(it.value) })
    else -> SpecValue.StringValue(raw.toString())
}

private fun cellNode(id: String, value: String, slot: Pair<String, SpecValue>, align: String, extra: Map<String, SpecValue> = emptyMap()) = SpecNode(
    id = id,
    type = SpecNodeType.TEXT,
    props = mapOf("value" to SpecValue.StringValue(value), slot, "align" to SpecValue.StringValue(align)) + extra,
)

private val LABEL_SLOT = "flex" to SpecValue.NumberValue(LABEL_FLEX)

/** A column with a width keeps that many dp; the others share what is left. */
private fun slotOf(column: ShownColumn): Pair<String, SpecValue> =
    column.width?.let { "width" to SpecValue.NumberValue(it) } ?: ("flex" to SpecValue.NumberValue(VALUE_FLEX))

private fun rowLayoutProps(): Map<String, SpecValue> = mapOf("gap" to SpecValue.NumberValue(ROW_GAP), "padding" to SpecValue.NumberValue(ROW_PADDING))

/** Where a table keeps its sort: the bound paths a header tap writes, and what they hold now. */
private class SortControl(val sortPath: String, val descendingPath: String?, val current: TableSort?)

private fun sortControlOf(node: SpecNode, resolvedProps: Map<String, Any?>): SortControl? {
    val sortPath = node.props["sort_by"]?.bindingPath() ?: return null
    return SortControl(sortPath, node.props["sort_desc"]?.bindingPath(), readTableSort(resolvedProps["sort_by"], resolvedProps["sort_desc"]))
}

private fun sortTap(control: SortControl, column: String): ActionRef {
    val next = nextTableSort(control.current, column)
    val writes = mapOf(control.sortPath to SpecValue.StringValue(next.column)) +
        listOfNotNull(control.descendingPath?.let { it to SpecValue.BooleanValue(next.isDescending) })
    return ActionRef(SET_BINDING_ACTION, mapOf("values" to SpecValue.ObjectValue(writes)))
}

private fun sortMark(control: SortControl?, column: String): String =
    control?.current?.takeIf { it.column == column }?.let { if (it.isDescending) " v" else " ^" }.orEmpty()

private class TableSlots(val label: Pair<String, SpecValue>, val columns: List<Pair<String, SpecValue>>, val totalDp: Float? = null)

private fun flexSlots(columns: List<ShownColumn>) = TableSlots(LABEL_SLOT, columns.map(::slotOf))

private fun widthSlot(dp: Float): Pair<String, SpecValue> = "width" to SpecValue.NumberValue(dp.toDouble())

private fun headerCell(id: String, column: String, text: String, slot: Pair<String, SpecValue>, align: String, control: SortControl?): SpecNode {
    val bold = mapOf("bold" to SpecValue.BooleanValue(true))
    val cell = cellNode("head/$id", text + sortMark(control, column), slot, align, bold)
    return if (control == null) cell else cell.copy(action = sortTap(control, column))
}

private fun headerNode(columns: List<ShownColumn>, showLabel: Boolean, labelHeader: String, control: SortControl?, slots: TableSlots): SpecNode {
    val label = listOfNotNull(headerCell(LABEL_COLUMN, LABEL_SORT_COLUMN, labelHeader, slots.label, "left", control).takeIf { showLabel })
    val cells = columns.mapIndexed { at, column -> headerCell(column.id, column.id, column.header, slots.columns[at], column.align, control) }
    return SpecNode(id = "head", type = SpecNodeType.ROW, props = rowLayoutProps(), children = label + cells)
}

private fun valueCell(index: Int, column: ShownColumn, slot: Pair<String, SpecValue>): SpecNode {
    val format = column.format?.let { mapOf("format" to specValueOf(it)) }.orEmpty()
    return cellNode("$index/${column.id}", "{row.values.${column.id}}", slot, column.align, format + ("missing" to SpecValue.StringValue(column.missing)))
}

private fun rowNode(index: Int, columns: List<ShownColumn>, showLabel: Boolean, rowTap: ActionRef?, slots: TableSlots): SpecNode {
    val label = listOfNotNull(cellNode("$index/$LABEL_COLUMN", "{row.label}", slots.label, "left").takeIf { showLabel })
    val cells = columns.mapIndexed { at, column -> valueCell(index, column, slots.columns[at]) }
    return SpecNode(id = "$index", type = SpecNodeType.ROW, props = rowLayoutProps(), children = label + cells, action = rowTap)
}

private fun cellValueOf(row: Map<String, Any?>, column: ShownColumn): Any? = (row["values"] as? Map<*, *>)?.get(column.id)

private fun unbrokenPiecesOf(row: Map<String, Any?>, column: ShownColumn): List<String> {
    val value = cellValueOf(row, column)
    val shown = displayedText(value, column.format, column.missing)
    return if (value is Number) listOf(shown) else wrappingWordsOf(shown)
}

@Composable
private fun measuredSlots(columns: List<ShownColumn>, showLabel: Boolean, labelHeader: String, rows: List<Map<String, Any?>>, control: SortControl?, roomDp: Float): TableSlots {
    val measurer = rememberTextMeasurer()
    val body = MaterialTheme.typography.bodyMedium
    val bold = body.copy(fontWeight = FontWeight.Bold)
    val density = LocalDensity.current
    return remember(columns, showLabel, labelHeader, rows, control?.current, roomDp, body, density) {
        val widest = { pieces: List<String>, style: TextStyle ->
            pieces.maxOfOrNull { with(density) { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width.toDp().value } } ?: 0f
        }
        val labelClaim = ColumnClaim(
            maxOf(widest(wrappingWordsOf(labelHeader + sortMark(control, LABEL_SORT_COLUMN)), bold), widest(rows.flatMap { wrappingWordsOf(it["label"] as? String ?: "") }, body)) + CELL_SLACK_DP,
            LABEL_FLEX.toFloat(),
        )
        val columnClaims = columns.map { column ->
            val headerWords = widest(wrappingWordsOf(column.header + sortMark(control, column.id)), bold)
            val cells = widest(rows.flatMap { unbrokenPiecesOf(it, column) }, body)
            ColumnClaim(maxOf(headerWords, cells) + CELL_SLACK_DP, VALUE_FLEX.toFloat(), column.width?.toFloat())
        }
        val claims = listOfNotNull(labelClaim.takeIf { showLabel }) + columnClaims
        val gaps = (ROW_GAP * (claims.size - 1).coerceAtLeast(0) + 2 * ROW_PADDING).toFloat()
        val widths = tableColumnWidths(claims, roomDp - gaps)
        val columnWidths = if (showLabel) widths.drop(1) else widths
        TableSlots(if (showLabel) widthSlot(widths.first()) else LABEL_SLOT, columnWidths.map(::widthSlot), widths.sum() + gaps)
    }
}

private fun titleOf(raw: Any?, viewLabel: String): String? = when (raw) {
    false -> null
    is String -> raw
    else -> viewLabel
}

@Composable
private fun TableNotice(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = NOTICE_INK)
}

@Composable
private fun TableRow(path: String, row: SpecNode, rowData: Map<String, Any?>, context: RenderContext) {
    CompositionLocalProvider(LocalPathPrefix provides "$path/row/") {
        RenderNode(node = row, context = context.withAdditionalData(mapOf("row" to rowData, "item" to rowData)))
    }
}

/** A view drawn as a header and one row per view row, each a row of text cells formatted by the display profile. */
@Composable
internal fun RenderTable(node: SpecNode, resolvedProps: Map<String, Any?>, context: RenderContext) {
    val view = readTableView(resolvedProps["view"])
    if (view == null) {
        RecordDrawn { notices = listOf("table '${node.id}' has no view: bind view to the engine's view object") }
        Column(modifier = Modifier.nodeTag(node.id)) { TableNotice("table '${node.id}' has no view: bind view to the engine's view object") }
        return
    }
    val layout: TableLayout = tableLayout(
        view,
        mergedProfile(LocalDisplayProfile.current, (resolvedProps["display"] as? Map<*, *>)?.let(::readDisplayProfile)),
        readColumnOverrides(resolvedProps["columns"]),
        resolvedProps["show_unit"] != false,
        resolvedProps["missing"] as? String ?: MISSING_FIGURE,
    )
    val showLabel = resolvedProps["show_label"] != false
    val title = titleOf(resolvedProps["title"], view.label)
    val emptyText = (resolvedProps["empty_text"] as? String).orEmpty()
    val rowTap = actionRefOf(node.props["on_row_tap"])
    val path = LocalNodeIdentity.current?.path ?: node.id
    val sortControl = sortControlOf(node, resolvedProps)
    val labelHeader = (resolvedProps["label_header"] as? String).orEmpty()
    val drawnRows = tableRowOrder(view.rows, sortControl?.current).map { view.rows[it] }
    BoxWithConstraints(modifier = Modifier.nodeTag(node.id)) {
        val isBounded = constraints.hasBoundedHeight
        val slots = if (constraints.hasBoundedWidth) measuredSlots(layout.columns, showLabel, labelHeader, drawnRows, sortControl, maxWidth.value) else flexSlots(layout.columns)
        val header = headerNode(layout.columns, showLabel, labelHeader, sortControl, slots)
        val rows = drawnRows.indices.map { rowNode(it, layout.columns, showLabel, rowTap, slots) }
        val isShowingEmpty = rows.isEmpty() && emptyText.isNotEmpty()
        RecordDrawn {
            text = title
            notices = listOfNotNull(layout.notice)
            syntheticChildren = listOf("$path/" to header) + rows.map { "$path/row/" to it }
            emptyMessage = if (isShowingEmpty) emptyText else null
            if (!isShowingEmpty) emptyBounds = null
        }
        val overflows = slots.totalDp?.let { it > maxWidth.value + CELL_SLACK_DP } == true
        val sideScroll = rememberScrollState()
        Column(modifier = if (overflows) Modifier.horizontalScroll(sideScroll) else Modifier) {
            title?.let { Text(it, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp)) }
            layout.notice?.let { TableNotice(it) }
            CompositionLocalProvider(LocalPathPrefix provides "$path/") { RenderNode(node = header, context = context) }
            when {
                isShowingEmpty -> Text(emptyText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.emptyMessagePlacement())
                isBounded -> LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                    itemsIndexed(rows) { index, row -> TableRow(path, row, drawnRows[index], context) }
                }
                else -> rows.forEachIndexed { index, row -> TableRow(path, row, drawnRows[index], context) }
            }
        }
        if (overflows) SideScrollCues(sideScroll)
    }
}
