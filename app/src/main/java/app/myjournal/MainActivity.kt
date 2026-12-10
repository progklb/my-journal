package app.myjournal

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import app.myjournal.ui.JournalApp
import app.myjournal.ui.JournalThemeProvider

class MainActivity : ComponentActivity() {
    private val vm: JournalViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val theme = vm.activeTheme(isSystemInDarkTheme())
            SideEffect { vm.currentTheme = theme }
            // Status and navigation bars are transparent over the app background;
            // only their icon colour follows the theme.
            LaunchedEffect(theme.dark) { applyBars(theme.dark) }
            JournalThemeProvider(theme) { JournalApp(vm) }
        }
    }

    private fun applyBars(dark: Boolean) {
        val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
        else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    override fun onResume() {
        super.onResume()
        // "Today" moves on if the app sat in the background past midnight.
        vm.refreshToday()
    }

    override fun onStop() {
        vm.flush()
        super.onStop()
    }
}
