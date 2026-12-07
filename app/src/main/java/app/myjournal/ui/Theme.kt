package app.myjournal.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A theme is a small set of tokens, like the web version's CSS variables, plus
 * a few style switches that give each one its own attitude: corner radius, a
 * hard "sticker" offset shadow and the heading typeface.
 */
@Immutable
data class JournalTheme(
    val id: String,
    val name: String,
    val tagline: String,
    val dark: Boolean,
    val bg: Color,
    val card: Color,
    val text: Color,
    val muted: Color,
    val border: Color,
    val accent: Color,
    /** Second accent for highlights, glows and the sticker shadow. */
    val accent2: Color,
    val onAccent: Color,
    val radius: Dp,
    /** Brutalist offset shadow behind cards. Zero for the softer themes. */
    val shadowOffset: Dp,
    val borderWidth: Dp,
    val headingFont: FontFamily,
    val shoutyHeadings: Boolean,
)

object Themes {
    val punk = JournalTheme(
        id = "punk", name = "Edgy Punk Purple", tagline = "Safety pins and ultraviolet",
        dark = true,
        bg = Color(0xFF0D0712), card = Color(0xFF1A0F24), text = Color(0xFFF4EAFF),
        muted = Color(0xFFA690BF), border = Color(0xFF3B2552),
        accent = Color(0xFFB54CFF), accent2 = Color(0xFFFF2E93), onAccent = Color.White,
        radius = 4.dp, shadowOffset = 4.dp, borderWidth = 2.dp,
        headingFont = FontFamily.Monospace, shoutyHeadings = true,
    )
    val acid = JournalTheme(
        id = "acid", name = "Acid Riot", tagline = "Toxic green on black",
        dark = true,
        bg = Color(0xFF0A0A0A), card = Color(0xFF151515), text = Color(0xFFEDEDED),
        muted = Color(0xFF9A9A9A), border = Color(0xFF2E2E2E),
        accent = Color(0xFFC6FF00), accent2 = Color(0xFFFF3D00), onAccent = Color(0xFF0A0A0A),
        radius = 2.dp, shadowOffset = 4.dp, borderWidth = 2.dp,
        headingFont = FontFamily.Monospace, shoutyHeadings = true,
    )
    val bruise = JournalTheme(
        id = "bruise", name = "Bubblegum Bruise", tagline = "Loud pink zine on paper",
        dark = false,
        bg = Color(0xFFFFF0F6), card = Color(0xFFFFFFFF), text = Color(0xFF2B0A1E),
        muted = Color(0xFF85607A), border = Color(0xFF2B0A1E),
        accent = Color(0xFFE0218A), accent2 = Color(0xFF6A1B9A), onAccent = Color.White,
        radius = 4.dp, shadowOffset = 4.dp, borderWidth = 2.dp,
        headingFont = FontFamily.Monospace, shoutyHeadings = true,
    )
    val cyber = JournalTheme(
        id = "cyber", name = "Cyber Teal", tagline = "Neon rain at 2am",
        dark = true,
        bg = Color(0xFF05131A), card = Color(0xFF0C212B), text = Color(0xFFE3FBFF),
        muted = Color(0xFF7FA7B3), border = Color(0xFF1C3D4A),
        accent = Color(0xFF00E5D4), accent2 = Color(0xFFFF4FD8), onAccent = Color(0xFF05131A),
        radius = 10.dp, shadowOffset = 0.dp, borderWidth = 1.dp,
        headingFont = FontFamily.SansSerif, shoutyHeadings = false,
    )
    /** The web version's own dark palette. */
    val midnight = JournalTheme(
        id = "midnight", name = "Midnight", tagline = "The original dark look",
        dark = true,
        bg = Color(0xFF1B1D22), card = Color(0xFF25282F), text = Color(0xFFECEAE4),
        muted = Color(0xFF9AA0AA), border = Color(0xFF363A43),
        accent = Color(0xFFA99BF5), accent2 = Color(0xFFA99BF5), onAccent = Color.White,
        radius = 14.dp, shadowOffset = 0.dp, borderWidth = 1.dp,
        headingFont = FontFamily.SansSerif, shoutyHeadings = false,
    )
    /** The web version's own light palette. */
    val paper = JournalTheme(
        id = "paper", name = "Paper", tagline = "The original light look",
        dark = false,
        bg = Color(0xFFFAF8F4), card = Color(0xFFFFFFFF), text = Color(0xFF2A2F36),
        muted = Color(0xFF6B7280), border = Color(0xFFE5E1D8),
        accent = Color(0xFF6D5BD0), accent2 = Color(0xFF6D5BD0), onAccent = Color.White,
        radius = 14.dp, shadowOffset = 0.dp, borderWidth = 1.dp,
        headingFont = FontFamily.SansSerif, shoutyHeadings = false,
    )

    val all = listOf(punk, acid, bruise, cyber, midnight, paper)
    fun byId(id: String) = all.firstOrNull { it.id == id } ?: punk
}

val LocalJournalTheme = staticCompositionLocalOf { Themes.punk }

/** Colours cross-fade when the theme changes instead of snapping. */
@Composable
fun JournalThemeProvider(target: JournalTheme, content: @Composable () -> Unit) {
    val spec = tween<Color>(durationMillis = 450)
    @Composable fun anim(c: Color, label: String) = animateColorAsState(c, spec, label = label).value
    val bg = anim(target.bg, "bg")
    val card = anim(target.card, "card")
    val text = anim(target.text, "text")
    val muted = anim(target.muted, "muted")
    val border = anim(target.border, "border")
    val accent = anim(target.accent, "accent")
    val accent2 = anim(target.accent2, "accent2")
    val onAccent = anim(target.onAccent, "onAccent")
    val t = target.copy(
        bg = bg, card = card, text = text, muted = muted, border = border,
        accent = accent, accent2 = accent2, onAccent = onAccent,
    )
    val base = if (target.dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = accent, onPrimary = onAccent, secondary = accent2,
        background = bg, onBackground = text, surface = card, onSurface = text,
        surfaceVariant = card, onSurfaceVariant = muted, outline = border,
        surfaceContainer = card, surfaceContainerHigh = card, surfaceContainerHighest = card,
        surfaceContainerLow = card, inverseSurface = text, inverseOnSurface = bg,
    )
    CompositionLocalProvider(LocalJournalTheme provides t) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
