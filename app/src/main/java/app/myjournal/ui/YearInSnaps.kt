package app.myjournal.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myjournal.JournalViewModel
import app.myjournal.data.Logic
import app.myjournal.data.toDate

/** A wall of one year's weekly photos, which can be saved as a single collage picture. */
@Composable
fun YearInSnaps(vm: JournalViewModel) {
    // Keeps the last year on screen while the wall animates out.
    val last = remember { intArrayOf(vm.today.year) }
    vm.snapsYear?.let { last[0] = it }
    val year = last[0]
    val snaps = Logic.snapsIn(vm.journal, year)
    var exportYear by rememberSaveable { mutableIntStateOf(year) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
        if (uri != null) vm.exportCollage(uri, exportYear)
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SpacedRow(Modifier.padding(bottom = 6.dp)) {
            JButton("← Back") { vm.openSnaps(null) }
            Spacer(Modifier.weight(1f))
            if (snaps.isNotEmpty()) JButton("⇩ Save collage", filled = true) {
                exportYear = year
                saver.launch("snaps-$year.jpg")
            }
        }
        JCard {
            SpacedRow {
                JButton("‹", description = "Previous year", textSize = 24.sp) { vm.openSnaps(year - 1) }
                Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                    Heading("$year in snaps", size = 17.sp)
                    Muted("${snaps.size} of 52 weeks")
                }
                JButton("›", description = "Next year", textSize = 24.sp) { vm.openSnaps(year + 1) }
            }
            Spacer(Modifier.height(14.dp))
            if (snaps.isEmpty()) Muted("No snaps from $year. Add one from Today, under the journal.")
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val cols = (maxWidth / 150.dp).toInt().coerceIn(2, 8)
                val size = (maxWidth - 12.dp * (cols - 1)) / cols
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    snaps.chunked(cols).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { (week, s) ->
                                key(week) { SnapThumb(vm, week, s.file, s.caption, size) { vm.openDay(week.toDate()) } }
                            }
                        }
                    }
                }
            }
        }
    }
}
