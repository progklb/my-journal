package app.myjournal.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A card with the theme's border, radius and optional hard offset shadow. */
@Composable
fun JCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val t = LocalJournalTheme.current
    val shape = RoundedCornerShape(t.radius)
    Box(modifier.padding(end = t.shadowOffset, bottom = t.shadowOffset)) {
        if (t.shadowOffset > 0.dp) {
            Box(
                Modifier
                    .matchParentSize()
                    .offset(t.shadowOffset, t.shadowOffset)
                    .background(t.accent2.copy(alpha = if (t.dark) 0.55f else 0.9f), shape)
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(t.card)
                .border(t.borderWidth, t.border, shape)
                .padding(padding)
                .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
            content = content,
        )
    }
}

/** Section heading in the theme's heading face. Punk themes shout. */
@Composable
fun Heading(text: String, modifier: Modifier = Modifier, size: TextUnit = 15.sp) {
    val t = LocalJournalTheme.current
    Text(
        if (t.shoutyHeadings) text.uppercase() else text,
        modifier,
        color = t.text,
        fontFamily = t.headingFont,
        fontWeight = FontWeight.Bold,
        fontSize = size,
        letterSpacing = if (t.shoutyHeadings) 1.5.sp else 0.sp,
    )
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, size: TextUnit = 13.sp) {
    Text(text, modifier, color = LocalJournalTheme.current.muted, fontSize = size)
}

/** Chunky button that squashes a little when pressed. At least 44dp tall. */
@Composable
fun JButton(
    text: String,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    description: String? = null,
    textSize: TextUnit = 15.sp,
    onClick: () -> Unit,
) {
    val t = LocalJournalTheme.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "press")
    val shape = RoundedCornerShape(t.radius.coerceAtLeast(6.dp))
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
            .clip(shape)
            .background(if (filled) t.accent else t.card)
            .border(t.borderWidth, if (filled) t.accent else t.border, shape)
            .clickable(source, indication = androidx.compose.material3.ripple(), role = Role.Button, onClick = onClick)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (filled) t.onAccent else t.text, fontWeight = FontWeight.Medium, fontSize = textSize)
    }
}

/** Progress bar whose fill springs to its new width. */
@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, color: Color? = null, height: Dp = 8.dp) {
    val t = LocalJournalTheme.current
    val f by animateFloatAsState(
        fraction.coerceIn(0f, 1f),
        spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
        label = "bar",
    )
    val fill = color ?: t.accent
    val glow = color == null
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(if (t.dark) t.border else t.border.copy(alpha = 0.15f))
            .drawBehind {
                val w = size.width * f
                if (w <= 0f) return@drawBehind
                if (glow) {
                    drawRect(Brush.horizontalGradient(listOf(fill, t.accent2), 0f, size.width), size = size.copy(width = w))
                } else {
                    drawRect(fill, size = size.copy(width = w))
                }
            }
    )
}

/** A text button that opens a menu of choices, standing in for the web <select>. */
@Composable
fun <T> Picker(
    value: T,
    options: List<T>,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    description: String? = null,
    onPick: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        JButton(label(value) + "  ▾", description = description) { open = true }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            options.forEach { o ->
                DropdownMenuItem(text = { Text(label(o)) }, onClick = { open = false; onPick(o) })
            }
        }
    }
}

@Composable
fun JTextField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    label: String? = null,
    actions: androidx.compose.foundation.text.KeyboardActions = androidx.compose.foundation.text.KeyboardActions.Default,
) {
    val t = LocalJournalTheme.current
    OutlinedTextField(
        keyboardActions = actions,
        value = value,
        onValueChange = onChange,
        modifier = modifier,
        placeholder = { Text(placeholder, color = t.muted) },
        label = label?.let { { Text(it) } },
        singleLine = singleLine,
        minLines = minLines,
        keyboardOptions = keyboard,
        shape = RoundedCornerShape(t.radius.coerceAtLeast(6.dp)),
        textStyle = TextStyle(color = t.text, fontSize = 15.sp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = t.bg, unfocusedContainerColor = t.bg,
            focusedBorderColor = t.accent, unfocusedBorderColor = t.border,
            cursorColor = t.accent, focusedLabelColor = t.accent, unfocusedLabelColor = t.muted,
        ),
    )
}

@Composable
fun SpacedRow(
    modifier: Modifier = Modifier,
    gap: Dp = 8.dp,
    content: @Composable RowScope.() -> Unit,
) = Row(modifier, horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically, content = content)

/**
 * The animated stripe under the app title: a slowly scrolling two-tone
 * gradient, like gaffer tape under a gig poster.
 */
@Composable
fun NeonStripe(modifier: Modifier = Modifier) {
    val t = LocalJournalTheme.current
    val shift by rememberInfiniteTransition(label = "stripe").animateFloat(
        0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart), label = "shift",
    )
    Canvas(modifier.fillMaxWidth().height(4.dp)) {
        val w = size.width
        val x = shift * w
        drawRect(
            Brush.linearGradient(
                listOf(t.accent, t.accent2, t.accent, t.accent2, t.accent),
                start = Offset(x - w, 0f), end = Offset(x + w, 0f),
            )
        )
    }
}

/**
 * A one-shot burst of confetti squares and stars, fired when [trigger] changes
 * to a new non-zero value. Drawn over its parent; doesn't take touches.
 */
@Composable
fun ConfettiBurst(trigger: Int, modifier: Modifier = Modifier) {
    val t = LocalJournalTheme.current
    val progress = remember { Animatable(1f) }
    val seed = remember(trigger) { Random(trigger) }
    val pieces = remember(trigger) {
        List(42) {
            Triple(seed.nextFloat() * 6.283f, 0.45f + seed.nextFloat() * 0.75f, seed.nextInt(3))
        }
    }
    LaunchedEffect(trigger) {
        if (trigger == 0) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(1300, easing = LinearEasing))
    }
    if (progress.value >= 1f) return
    val colors = listOf(t.accent, t.accent2, Color(0xFFF6DC7C))
    Canvas(modifier.fillMaxSize()) {
        val p = progress.value
        val c = Offset(size.width / 2, size.height * 0.25f)
        val reach = size.minDimension * 0.9f
        pieces.forEachIndexed { i, (angle, speed, kind) ->
            val d = reach * speed * (1 - (1 - p) * (1 - p))
            val gravity = 900f * p * p
            val pos = Offset(c.x + cos(angle) * d, c.y + sin(angle) * d + gravity)
            val alpha = (1f - p).coerceIn(0f, 1f)
            val s = 7.dp.toPx() * (1 - p * 0.4f)
            val col = colors[i % colors.size].copy(alpha = alpha)
            if (kind == 0) drawCircle(col, s / 2, pos)
            else drawRect(col, topLeft = pos - Offset(s / 2, s / 2), size = androidx.compose.ui.geometry.Size(s, s * (if (kind == 1) 1f else 0.4f)))
        }
    }
}

/** Thin outlined chip for small labels such as "2/3 this week". */
@Composable
fun Chip(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier
            .border(BorderStroke(1.dp, color.copy(alpha = 0.5f)), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        fontSize = 12.sp,
        color = color,
    )
}
