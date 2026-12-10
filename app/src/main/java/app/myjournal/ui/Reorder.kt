package app.myjournal.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

/** The page's scroll position, so a drag can scroll the page when it nears an edge. */
val LocalPageScroll = compositionLocalOf<ScrollState?> { null }

/** One row: a stable id, what it says, and an optional colour dot. */
data class ReorderItem(val id: String, val label: String, val dot: Color? = null)

/**
 * A short list whose rows are dragged by the ≡ handle. Rows sit at fixed
 * offsets and slide to their new slot; the order is reported once, on release.
 */
@Composable
fun ReorderList(items: List<ReorderItem>, onOrder: (List<String>) -> Unit) {
    val t = LocalJournalTheme.current
    val scroll = LocalPageScroll.current
    val view = LocalView.current
    val density = LocalDensity.current
    val step = with(density) { 54.dp.toPx() }
    val edge = with(density) { 130.dp.toPx() }
    val scrollStep = with(density) { 7.dp.toPx() }
    val ids = items.map { it.id }
    val order = remember(ids) { mutableStateListOf<String>().apply { addAll(ids) } }
    val report by rememberUpdatedState(onOrder)
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }
    // Plain holder: read by the scroll loop, never by composition.
    val bounds = remember { arrayOf(Rect.Zero) }

    fun dragBy(dy: Float) {
        val id = dragId ?: return
        dragY = (dragY + dy).coerceIn(0f, (order.size - 1) * step)
        val from = order.indexOf(id)
        val to = (dragY / step).roundToInt()
        if (from >= 0 && to != from) { order.removeAt(from); order.add(to, id) }
    }
    fun drop() { if (dragId != null) { dragId = null; report(order.toList()) } }
    fun nudge(id: String, by: Int): Boolean {
        val from = order.indexOf(id)
        val to = from + by
        if (from < 0 || to !in order.indices) return false
        order.removeAt(from); order.add(to, id)
        report(order.toList())
        return true
    }

    LaunchedEffect(dragId, scroll) {
        if (dragId == null || scroll == null) return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val b = bounds[0]
            val by = if (b.bottom > view.height - edge) scrollStep else if (b.top < edge) -scrollStep else 0f
            if (by != 0f) dragBy(scroll.dispatchRawDelta(by))
        }
    }

    Box(Modifier.fillMaxWidth().height(54.dp * items.size)) {
        items.forEach { item ->
            key(item.id) {
                val dragging = dragId == item.id
                val slot = order.indexOf(item.id).coerceAtLeast(0) * step
                val y by animateFloatAsState(
                    if (dragging) dragY else slot, if (dragging) snap() else spring(dampingRatio = 0.75f, stiffness = 500f), label = "slot",
                )
                val shape = RoundedCornerShape(t.radius.coerceAtLeast(8.dp))
                Row(
                    Modifier
                        .zIndex(if (dragging) 1f else 0f)
                        .offset { IntOffset(0, y.roundToInt()) }
                        .onGloballyPositioned { if (dragId == item.id) bounds[0] = it.boundsInWindow() }
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(t.card, shape)
                        .border(if (dragging) 2.dp else 1.dp, if (dragging) t.accent else t.border, shape)
                        .semantics(mergeDescendants = true) {
                            customActions = listOf(
                                CustomAccessibilityAction("Move up") { nudge(item.id, -1) },
                                CustomAccessibilityAction("Move down") { nudge(item.id, 1) },
                            )
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .pointerInput(order) {
                                detectVerticalDragGestures(
                                    onDragStart = { dragY = order.indexOf(item.id) * step; dragId = item.id },
                                    onDragEnd = { drop() },
                                    onDragCancel = { drop() },
                                ) { change, dy -> change.consume(); dragBy(dy) }
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text("≡", color = t.muted, fontSize = 22.sp) }
                    if (item.dot != null) Box(Modifier.size(12.dp).background(item.dot, RoundedCornerShape(3.dp)))
                    Text(
                        item.label, Modifier.weight(1f).padding(horizontal = 10.dp), color = t.text, fontSize = 15.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
