package app.myjournal.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myjournal.JournalViewModel
import app.myjournal.data.toDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.format.DateTimeFormatter
import java.util.Locale

private val weekFormat = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

/** Opens the camera or the gallery to add a photo for one week. */
class SnapActions(val take: () -> Unit, val pick: () -> Unit)

@Composable
fun rememberSnapActions(vm: JournalViewModel, week: String): SnapActions {
    // The week the camera was opened for, kept across rotation and process death.
    var pendingWeek by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingUri by rememberSaveable { mutableStateOf<android.net.Uri?>(null) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val w = pendingWeek; val u = pendingUri
        if (ok && w != null && u != null) vm.addSnap(u, w)
        pendingWeek = null; pendingUri = null
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.addSnap(uri, pendingWeek ?: week)
        pendingWeek = null
    }
    fun takePhoto() {
        val u = vm.snapStore.captureUri()
        pendingWeek = week; pendingUri = u
        try { camera.launch(u) } catch (e: ActivityNotFoundException) { vm.toast = "No camera app found on this device." }
    }
    return SnapActions(
        take = ::takePhoto,
        pick = {
            pendingWeek = week
            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
    )
}

/**
 * "Snap of the week": one optional photo for the Monday-to-Sunday week of the
 * day being viewed. Take it with the camera or pick one from the gallery.
 */
@Composable
fun SnapCard(vm: JournalViewModel) {
    val t = LocalJournalTheme.current
    val week = vm.weekKey(vm.viewed)
    val snap = vm.journal.snaps[week]
    val start = week.toDate()
    val actions = rememberSnapActions(vm, week)

    JCard {
        SpacedRow {
            Heading("Snap of the week", Modifier.weight(1f))
            Muted("${start.format(weekFormat)} – ${start.plusDays(6).format(weekFormat)}")
        }
        Spacer(Modifier.height(10.dp))
        AnimatedContent(
            Triple(week, snap?.file, vm.snapBusy == week),
            transitionSpec = { (fadeIn(tween(250)) + scaleIn(initialScale = 0.92f)).togetherWith(fadeOut(tween(150))) },
            label = "snap",
        ) { (_, file, busy) ->
            when {
                busy -> Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = t.accent)
                }
                file == null -> EmptySnap(actions.take, actions.pick)
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Polaroid(file, vm, Modifier.widthIn(max = 400.dp).fillMaxWidth(0.86f))
                    Spacer(Modifier.height(14.dp))
                    JTextField(
                        vm.journal.snaps[week]?.caption.orEmpty(), { vm.setSnapCaption(week, it) },
                        Modifier.fillMaxWidth(), placeholder = "Caption (optional)",
                    )
                    Spacer(Modifier.height(10.dp))
                    SpacedRow {
                        JButton("📷 Retake") { actions.take() }
                        JButton("🖼 Replace") { actions.pick() }
                        Spacer(Modifier.weight(1f))
                        DeleteButton(vm, "snap:$week") { vm.removeSnap(week) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptySnap(onCamera: () -> Unit, onGallery: () -> Unit) {
    val t = LocalJournalTheme.current
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                drawRoundRect(
                    t.muted.copy(alpha = 0.6f),
                    style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                    cornerRadius = CornerRadius(t.radius.coerceAtLeast(8.dp).toPx()),
                )
            }
            .padding(vertical = 22.dp, horizontal = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("📸", fontSize = 30.sp)
        Spacer(Modifier.height(6.dp))
        Muted("Optional: one photo that sums up this week.", Modifier.padding(bottom = 12.dp))
        SpacedRow {
            JButton("📷 Take photo", filled = true) { onCamera() }
            JButton("🖼 Gallery") { onGallery() }
        }
    }
}

/** Loads a snap off the main thread; null while loading or if the file is missing. */
@Composable
private fun rememberSnapBitmap(vm: JournalViewModel, file: String, maxSide: Int) =
    produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, file, maxSide) {
        value = withContext(Dispatchers.IO) { vm.snapStore.load(file, maxSide)?.asImageBitmap() }
    }.value

/**
 * The photo in a white instant-camera frame with a strip of tape, dropped in
 * with a little spin. Punk themes tilt it; the softer ones keep it straight.
 */
@Composable
private fun Polaroid(file: String, vm: JournalViewModel, modifier: Modifier = Modifier) {
    val t = LocalJournalTheme.current
    val img = rememberSnapBitmap(vm, file, 1200)
    val tilt = if (t.shoutyHeadings) -2.5f else 0f
    val drop = remember(file) { Animatable(0f) }
    LaunchedEffect(file, img != null) {
        if (img != null) drop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow))
    }
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .padding(top = 10.dp)
                .graphicsLayer {
                    val p = drop.value
                    rotationZ = tilt + (1 - p) * -14f
                    scaleX = 0.85f + 0.15f * p; scaleY = scaleX
                    alpha = p.coerceIn(0f, 1f)
                }
                .background(Color(0xFFFAFAF7), RoundedCornerShape(3.dp))
                .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 26.dp)
                .semantics { contentDescription = "Snap of the week photo" },
        ) {
            if (img != null) {
                Image(
                    img, null,
                    // Square crop, like instant film.
                    Modifier.fillMaxWidth().aspectRatio(1f),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xFFE6E2DA)), contentAlignment = Alignment.Center) {
                    Text("Photo not found", color = Color(0xFF6B7280), fontSize = 13.sp)
                }
            }
        }
        // Tape strip
        Box(
            Modifier
                .graphicsLayer { rotationZ = tilt * 2 + 3f; alpha = drop.value }
                .width(90.dp)
                .height(22.dp)
                .background(t.accent2.copy(alpha = 0.55f))
        )
    }
}

/** Recent snaps on the Trends tab. Tapping one opens that week on Today. */
@Composable
fun SnapStrip(vm: JournalViewModel) {
    val t = LocalJournalTheme.current
    val recent = vm.journal.snaps.entries.sortedByDescending { it.key }.take(12)
    if (recent.isEmpty()) return
    JCard {
        SpacedRow {
            Heading("Snaps of the week", Modifier.weight(1f))
            JButton("Year in snaps →") { vm.openSnaps(vm.today.year) }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            recent.forEach { (week, snap) ->
                SnapThumb(vm, week, snap.file, snap.caption, 132.dp) { vm.openDay(week.toDate()) }
            }
        }
    }
}

@Composable
fun SnapThumb(vm: JournalViewModel, week: String, file: String, caption: String, size: Dp, onClick: () -> Unit) {
    val t = LocalJournalTheme.current
    val img = rememberSnapBitmap(vm, file, 400)
    val shape = RoundedCornerShape(t.radius.coerceAtLeast(6.dp))
    Column(
        Modifier
            .width(size)
            .clip(shape)
            .clickable(role = Role.Button, onClickLabel = "Open this week", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "Snap for week of $week" },
    ) {
        Box(Modifier.size(size).clip(shape).background(t.border)) {
            if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Text(
            "Wk of " + week.toDate().format(weekFormat), color = t.text, fontSize = 12.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (caption.isNotBlank()) Text(caption, color = t.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
