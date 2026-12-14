package app.myjournal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myjournal.JournalViewModel
import app.myjournal.Tab

/**
 * The adaptive shell.
 * - Phone (< 600dp wide): bottom navigation, single column.
 * - Tablet / landscape: navigation rail on the left; once the content area is
 *   700dp or wider, each tab splits into two panes side by side.
 */
@Composable
fun JournalApp(vm: JournalViewModel) {
    val t = LocalJournalTheme.current
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm.toast) {
        vm.toast?.let { snack.showSnackbar(it); if (vm.toast == it) vm.toast = null }
    }
    BackHandler(enabled = vm.settingsOpen || vm.snapsYear != null || vm.editing || vm.tab != Tab.Today) { vm.back() }

    BoxWithConstraints(Modifier.fillMaxSize().background(t.bg)) {
        val compact = maxWidth < 600.dp
        Scaffold(
            containerColor = t.bg,
            contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
            snackbarHost = { SnackbarHost(snack) },
            bottomBar = { if (compact) BottomNav(vm) },
        ) { padding ->
            Row(Modifier.fillMaxSize()) {
                if (!compact) SideRail(vm)
                BoxWithConstraints(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .padding(padding)
                        .consumeWindowInsets(padding)
                        .imePadding(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val wide = maxWidth >= 700.dp
                    val scroll = rememberScrollState()
                    // Each screen starts at the top rather than inheriting the last one's scroll.
                    LaunchedEffect(vm.tab, vm.settingsOpen, vm.snapsYear) { scroll.animateScrollTo(0) }
                    Column(
                        Modifier
                            .widthIn(max = if (wide) 1280.dp else 760.dp)
                            .fillMaxSize()
                            .verticalScroll(scroll)
                            .padding(horizontal = if (compact) 12.dp else 24.dp, vertical = 12.dp),
                    ) {
                        Header(vm, showGear = compact)
                        StorageBanner(vm.storageWarning)
                        CompositionLocalProvider(LocalPageScroll provides scroll) { Content(vm, wide) }
                        if (!vm.settingsOpen) Muted(
                            "Your entries are saved on this device only. Export a backup in Settings.",
                            Modifier.padding(top = 12.dp, bottom = 8.dp),
                        )
                    }
                }
            }
        }
        CelebrationOverlay(vm.celebration) { vm.celebration = null }
    }
}

@Composable
private fun Header(vm: JournalViewModel, showGear: Boolean) {
    val t = LocalJournalTheme.current
    Column(Modifier.padding(bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "📓 " + (if (t.shoutyHeadings) "MY JOURNAL & HABITS" else "My Journal & Habits"),
                Modifier.weight(1f).semantics { heading() },
                color = t.text, fontFamily = t.headingFont, fontWeight = FontWeight.Black,
                fontSize = 22.sp, letterSpacing = if (t.shoutyHeadings) 1.sp else 0.sp,
            )
            if (showGear) GearButton(vm)
        }
        Spacer(Modifier.height(6.dp))
        NeonStripe(Modifier.fillMaxWidth(0.5f))
    }
}

@Composable
private fun GearButton(vm: JournalViewModel) {
    val t = LocalJournalTheme.current
    val spin by animateFloatAsState(if (vm.settingsOpen) 180f else 0f, spring(Spring.DampingRatioMediumBouncy), label = "gear")
    IconButton(onClick = { vm.openSettings(!vm.settingsOpen) }, Modifier.size(48.dp)) {
        Icon(
            Icons.Filled.Settings, contentDescription = if (vm.settingsOpen) "Close settings" else "Settings",
            tint = if (vm.settingsOpen) t.accent else t.text, modifier = Modifier.graphicsLayer { rotationZ = spin },
        )
    }
}

@Composable
private fun StorageBanner(message: String?) {
    val t = LocalJournalTheme.current
    AnimatedVisibility(message != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Text(
            "⚠ ${message.orEmpty()}",
            Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .background(Color(0xFFFFD54F), RoundedCornerShape(t.radius))
                .padding(12.dp),
            color = Color(0xFF3A2A00), fontSize = 14.sp,
        )
    }
}

private enum class Screen { Today, Goals, Plan, Trends, Snaps, Settings }

@Composable
private fun Content(vm: JournalViewModel, wide: Boolean) {
    val screen = if (vm.settingsOpen) Screen.Settings else if (vm.snapsYear != null) Screen.Snaps else Screen.valueOf(vm.tab.name)
    AnimatedContent(
        screen,
        transitionSpec = {
            if (targetState == Screen.Settings || initialState == Screen.Settings) {
                (slideInVertically(tween(320)) { it / 6 } + fadeIn(tween(260)) + scaleIn(initialScale = 0.97f))
                    .togetherWith(fadeOut(tween(140)) + scaleOut(targetScale = 0.97f))
            } else {
                val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                (slideInHorizontally(tween(300)) { it / 4 * dir } + fadeIn(tween(260)))
                    .togetherWith(slideOutHorizontally(tween(220)) { -it / 4 * dir } + fadeOut(tween(160)))
            }
        },
        label = "screen",
    ) { s ->
        when (s) {
            Screen.Today -> TodayScreen(vm, wide)
            Screen.Goals -> GoalsScreen(vm, wide)
            Screen.Plan -> PlanScreen(vm, wide)
            Screen.Trends -> TrendsScreen(vm, wide)
            Screen.Snaps -> YearInSnaps(vm)
            Screen.Settings -> SettingsScreen(vm)
        }
    }
}

@Composable
private fun TabIcon(tab: Tab, selected: Boolean) {
    // A little bounce when a tab becomes selected.
    val scale by animateFloatAsState(if (selected) 1.15f else 1f, spring(Spring.DampingRatioHighBouncy), label = "tabIcon")
    val m = Modifier.size(24.dp).graphicsLayer { scaleX = scale; scaleY = scale }
    when (tab) {
        Tab.Today -> Icon(Icons.Filled.DateRange, null, m)
        Tab.Goals -> Icon(Icons.Filled.Star, null, m)
        Tab.Plan -> Icon(Icons.Filled.CheckCircle, null, m)
        Tab.Trends -> TrendsGlyph(m)
    }
}

/** Three rising bars, since the core icon set has no chart icon. */
@Composable
private fun TrendsGlyph(modifier: Modifier) {
    val c = androidx.compose.material3.LocalContentColor.current
    Canvas(modifier) {
        val w = size.width
        val sw = w * 0.16f
        listOf(0.25f to 0.55f, 0.5f to 0.3f, 0.75f to 0.12f).forEach { (x, top) ->
            drawLine(c, Offset(w * x, size.height * 0.88f), Offset(w * x, size.height * top), sw, StrokeCap.Round)
        }
    }
}

@Composable
private fun BottomNav(vm: JournalViewModel) {
    val t = LocalJournalTheme.current
    NavigationBar(containerColor = t.card, contentColor = t.text) {
        Tab.entries.forEach { tab ->
            val selected = vm.tab == tab && !vm.settingsOpen
            NavigationBarItem(
                selected = selected,
                onClick = { vm.openSettings(false); vm.selectTab(tab) },
                icon = { TabIcon(tab, selected) },
                label = { Text(tab.label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = t.onAccent, indicatorColor = t.accent,
                    selectedTextColor = t.accent, unselectedIconColor = t.muted, unselectedTextColor = t.muted,
                ),
            )
        }
    }
}

@Composable
private fun SideRail(vm: JournalViewModel) {
    val t = LocalJournalTheme.current
    val colors = NavigationRailItemDefaults.colors(
        selectedIconColor = t.onAccent, indicatorColor = t.accent,
        selectedTextColor = t.accent, unselectedIconColor = t.muted, unselectedTextColor = t.muted,
    )
    NavigationRail(containerColor = t.card, contentColor = t.text, header = {
        Text("📓", fontSize = 26.sp, modifier = Modifier.padding(vertical = 12.dp))
    }) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
            Tab.entries.forEach { tab ->
                val selected = vm.tab == tab && !vm.settingsOpen
                NavigationRailItem(
                    selected = selected,
                    onClick = { vm.openSettings(false); vm.selectTab(tab) },
                    icon = { TabIcon(tab, selected) },
                    label = { Text(tab.label) },
                    colors = colors,
                )
            }
        }
        NavigationRailItem(
            selected = vm.settingsOpen,
            onClick = { vm.openSettings(!vm.settingsOpen) },
            icon = { Icon(Icons.Filled.Settings, null) },
            label = { Text("Settings") },
            colors = colors,
            modifier = Modifier.padding(bottom = 16.dp),
        )
    }
}
