package app.myjournal.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Switch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import app.myjournal.data.Logic
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myjournal.JournalViewModel
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: JournalViewModel) {
    val context = LocalContext.current
    val t = LocalJournalTheme.current
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(vm.exportJson().toByteArray(Charsets.UTF_8)) }
        }.onSuccess { vm.toast = "Exported your journal." }
            .onFailure { vm.toast = "Export failed: ${it.message}" }
    }
    val zipExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { vm.exportZip(it) }
        }.onSuccess { vm.toast = "Exported your journal with ${vm.journal.snaps.size} photos." }
            .onFailure { vm.toast = "Export failed: ${it.message}" }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        }.onSuccess(vm::importBytes)
            .onFailure { vm.toast = "Couldn't read that file: ${it.message}" }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        JCard {
            Heading("Theme")
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Themes.all.forEach { th ->
                    val picked = if (vm.followSystem) th.id == vm.darkThemeId || th.id == vm.lightThemeId else th.id == vm.themeId
                    ThemeSwatch(th, picked, if (!vm.followSystem) "✓" else if (th.dark) "☾" else "☀") { vm.pickTheme(th) }
                }
            }
            Spacer(Modifier.height(10.dp))
            SpacedRow(
                Modifier
                    .fillMaxWidth()
                    .toggleable(vm.followSystem, role = Role.Switch, onValueChange = vm::matchSystem)
                    .padding(vertical = 6.dp),
                gap = 12.dp,
            ) {
                Switch(vm.followSystem, onCheckedChange = null)
                Column(Modifier.weight(1f)) {
                    Text("Match my device's light or dark mode", color = t.text, fontSize = 15.sp)
                    Muted(
                        if (vm.followSystem) "Tap a dark theme for ☾ and a light one for ☀. The app switches between them."
                        else "Pick one dark and one light theme, and the app switches with your device."
                    )
                }
            }
        }
        WeightCard(vm)
        JCard {
            Heading("Backup & move devices")
            Spacer(Modifier.height(6.dp))
            Muted(
                "Export saves your whole journal as a JSON file in the web version's format. Import replaces " +
                    "what's in the app with a file you exported." +
                    // Snap of the week is gone, but photos taken before stay saved and can still be backed up.
                    if (vm.journal.snaps.isEmpty()) "" else " \"With photos\" also includes your old snaps of the week."
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                JButton("⇪ Export", filled = true) { exporter.launch("journal-${LocalDate.now()}.json") }
                if (vm.journal.snaps.isNotEmpty()) JButton("⇪ With photos") { zipExporter.launch("journal-${LocalDate.now()}.zip") }
                JButton("⇩ Import") { importer.launch(arrayOf("application/json", "application/zip", "text/plain", "*/*")) }
            }
            Spacer(Modifier.height(10.dp))
            Muted("Your journal is stored only on this device and are included in Android's automatic backup.")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeightCard(vm: JournalViewModel) {
    val unit = vm.journal.weightUnit
    val goal = vm.journal.weightGoal
    var text by remember(unit) { mutableStateOf(Logic.oneDp(Logic.fromKg(goal, unit))) }
    // Picks up a goal changed elsewhere (an import) without disturbing typing.
    LaunchedEffect(goal) {
        val typed = text.toDoubleOrNull()?.let { Logic.toKg(it, unit) }
        if (typed == null || kotlin.math.abs(typed - goal) > 0.1) text = Logic.oneDp(Logic.fromKg(goal, unit))
    }
    JCard {
        Heading("Weight")
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            JTextField(
                text,
                { v ->
                    val clean = v.replace(',', '.').filter { it.isDigit() || it == '.' }
                    if (clean.count { it == '.' } <= 1 && clean.length <= 5) {
                        text = clean
                        clean.toDoubleOrNull()?.takeIf { it >= 1 }?.let { vm.chooseWeightGoal(Logic.toKg(it, unit)) }
                    }
                },
                Modifier.width(140.dp), label = "Goal ($unit)",
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            listOf("kg", "lb").forEach { u ->
                JButton(u, Modifier.align(Alignment.CenterVertically), filled = unit == u, description = "Show weight in $u") { vm.chooseWeightUnit(u) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Muted("Switching units converts what you see. Your entries stay the same.")
    }
}

@Composable
private fun ThemeSwatch(th: JournalTheme, selected: Boolean, mark: String, onPick: () -> Unit) {
    val t = LocalJournalTheme.current
    val scale by animateFloatAsState(if (selected) 1f else 0.96f, spring(Spring.DampingRatioMediumBouncy), label = "sw")
    val shape = RoundedCornerShape(th.radius.coerceAtLeast(6.dp))
    Column(
        Modifier
            .width(170.dp)
            .height(128.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(th.bg)
            .border(if (selected) 3.dp else 1.dp, if (selected) t.accent else th.border, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onPick)
            .padding(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(th.accent, th.accent2, th.card, th.text).forEach {
                Box(Modifier.size(16.dp).clip(CircleShape).background(it).border(1.dp, th.border, CircleShape))
            }
            if (selected) Text(mark, color = th.accent, fontWeight = FontWeight.Black, modifier = Modifier.padding(start = 4.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (th.shoutyHeadings) th.name.uppercase() else th.name,
            color = th.text, fontFamily = th.headingFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2,
        )
        Text(th.tagline, color = th.muted, fontSize = 11.sp, maxLines = 2, lineHeight = 14.sp)
    }
}
