package ai.factoredui.compose.renderer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

internal enum class ChevronPoint { LEFT, RIGHT, DOWN }

private const val CHEVRON_DP = 12
private const val CHEVRON_STROKE_DP = 2
private const val CUE_WIDTH_DP = 40
private const val INDICATOR_DP = 3
private const val CUE_STEP_SHARE = 0.8f

@Composable
internal fun Chevron(point: ChevronPoint, colour: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(CHEVRON_DP.dp)) {
        val w = size.width
        val h = size.height
        val (from, tip, to) = when (point) {
            ChevronPoint.DOWN -> Triple(Offset(w * 0.2f, h * 0.35f), Offset(w * 0.5f, h * 0.65f), Offset(w * 0.8f, h * 0.35f))
            ChevronPoint.RIGHT -> Triple(Offset(w * 0.35f, h * 0.2f), Offset(w * 0.65f, h * 0.5f), Offset(w * 0.35f, h * 0.8f))
            ChevronPoint.LEFT -> Triple(Offset(w * 0.65f, h * 0.2f), Offset(w * 0.35f, h * 0.5f), Offset(w * 0.65f, h * 0.8f))
        }
        val stroke = CHEVRON_STROKE_DP.dp.toPx()
        drawLine(colour, from, tip, stroke, StrokeCap.Round)
        drawLine(colour, tip, to, stroke, StrokeCap.Round)
    }
}

@Composable
internal fun SlidingTabRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val scroll = rememberScrollState()
    val spans = remember { mutableStateMapOf<Int, Pair<Int, Int>>() }
    val indicator = MaterialTheme.colorScheme.primary
    val selectedSpan = spans[selected]
    LaunchedEffect(selected, selectedSpan, scroll.viewportSize, scroll.maxValue) {
        val (left, right) = selectedSpan ?: return@LaunchedEffect
        scroll.scrollTo((left - (scroll.viewportSize - (right - left)) / 2).coerceIn(0, scroll.maxValue))
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.horizontalScroll(scroll)) {
                labels.forEachIndexed { index, label ->
                    Tab(
                        selected = index == selected,
                        onClick = { onSelect(index) },
                        text = { Text(label, maxLines = 1, softWrap = false) },
                        modifier = Modifier
                            .onPlaced { placed -> placed.positionInParent().x.toInt().let { spans[index] = it to it + placed.size.width } }
                            .drawBehind {
                                if (index == selected) drawRect(indicator, Offset(0f, size.height - INDICATOR_DP.dp.toPx()), Size(size.width, INDICATOR_DP.dp.toPx()))
                            },
                    )
                }
            }
            SideScrollCues(scroll)
        }
        HorizontalDivider()
    }
}

@Composable
internal fun BoxScope.SideScrollCues(scroll: ScrollState) {
    val scope = rememberCoroutineScope()
    Box(modifier = Modifier.matchParentSize()) {
        if (scroll.canScrollBackward) ScrollCue(ChevronPoint.LEFT) { scope.launch { scroll.scrollBy(-scroll.viewportSize * CUE_STEP_SHARE) } }
        if (scroll.canScrollForward) ScrollCue(ChevronPoint.RIGHT) { scope.launch { scroll.scrollBy(scroll.viewportSize * CUE_STEP_SHARE) } }
    }
}

@Composable
private fun BoxScope.ScrollCue(point: ChevronPoint, onTap: () -> Unit) {
    val ground = MaterialTheme.colorScheme.background
    val clear = ground.copy(alpha = 0f)
    val isLeft = point == ChevronPoint.LEFT
    Box(
        contentAlignment = if (isLeft) Alignment.CenterStart else Alignment.CenterEnd,
        modifier = Modifier
            .align(if (isLeft) Alignment.CenterStart else Alignment.CenterEnd)
            .width(CUE_WIDTH_DP.dp)
            .fillMaxHeight()
            .background(Brush.horizontalGradient(if (isLeft) listOf(ground, ground, clear) else listOf(clear, ground, ground)))
            .clickable(onClick = onTap),
    ) {
        Chevron(point, MaterialTheme.colorScheme.primary)
    }
}
