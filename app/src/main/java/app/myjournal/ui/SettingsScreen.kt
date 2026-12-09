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
                Themes.all.forEach { th -> ThemeSwatch(th, th.id == vm.themeId) { vm.setTheme(th.id) } }
            }
        }
        JCard {
            Heading("Backup & move devices")
            Spacer(Modifier.height(6.dp))
            Muted(
                "Export saves days, habits, goals and counters as a JSON file in the web version's format. " +
                    "\"With photos\" makes a zip that also holds your snaps of the week. Import takes either, and " +
                    "replaces what's in the app (a JSON file without photos keeps the snaps you have)."
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                JButton("⇪ Export", filled = true) { exporter.launch("journal-${LocalDate.now()}.json") }
                JButton("⇪ With photos") { zipExporter.launch("journal-${LocalDate.now()}.zip") }
                JButton("⇩ Import") { importer.launch(arrayOf("application/json", "application/zip", "text/plain", "*/*")) }
            }
            Spacer(Modifier.height(10.dp))
            Muted("Your journal and photos are stored only on this device and are included in Android's automatic backup.")
        }
    }
}

@Composable
private fun ThemeSwatch(th: JournalTheme, selected: Boolean, onPick: () -> Unit) {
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
            if (selected) Text("✓", color = th.accent, fontWeight = FontWeight.Black, modifier = Modifier.padding(start = 4.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (th.shoutyHeadings) th.name.uppercase() else th.name,
            color = th.text, fontFamily = th.headingFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2,
        )
        Text(th.tagline, color = th.muted, fontSize = 11.sp, maxLines = 2, lineHeight = 14.sp)
    }
}
