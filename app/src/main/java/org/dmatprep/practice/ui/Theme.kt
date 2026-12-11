package org.dmatprep.practice.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.dmatprep.practice.R
import org.dmatprep.practice.data.ColorMode
import org.dmatprep.practice.data.Settings
import org.dmatprep.practice.domain.Course

private val Ink = Color(0xFF17252E)
private val Amber = Color(0xFFFFC76C)
private val Light = lightColorScheme(
    primary = Color(0xFF264DBC), onPrimary = Color.White, primaryContainer = Color(0xFFE1E9FF), onPrimaryContainer = Color(0xFF172E72),
    secondary = Color(0xFF705020), secondaryContainer = Color(0xFFFFE5B7), onSecondaryContainer = Color(0xFF523600),
    background = Color(0xFFFCFDFE), onBackground = Ink, surface = Color.White, onSurface = Ink,
    surfaceVariant = Color(0xFFEDF2F5), onSurfaceVariant = Color(0xFF4B5C68), outline = Color(0xFF677C8A),
    outlineVariant = Color(0xFFD9E3E8), error = Color(0xFF952F3E), errorContainer = Color(0xFFFFE4E8),
    onErrorContainer = Color(0xFF6A192B), tertiaryContainer = Color(0xFFD8F2E9), onTertiaryContainer = Color(0xFF0C5648),
    surfaceContainer = Color(0xFFF0F4F7)
)
private val Dark = darkColorScheme(
    primary = Color(0xFFAFC4FF), onPrimary = Color(0xFF142B70), primaryContainer = Color(0xFF283F87), onPrimaryContainer = Color(0xFFE0E9FF),
    secondary = Amber, secondaryContainer = Color(0xFF59411E), onSecondaryContainer = Color(0xFFFFDF9D),
    background = Color(0xFF152127), onBackground = Color(0xFFF0F5F7), surface = Color(0xFF1C2A31), onSurface = Color(0xFFF0F5F7),
    surfaceVariant = Color(0xFF263840), onSurfaceVariant = Color(0xFFBECFD8), outline = Color(0xFF9EAFB8), outlineVariant = Color(0xFF3C515B),
    error = Color(0xFFFFB3BF), errorContainer = Color(0xFF542330), onErrorContainer = Color(0xFFFFD8DF),
    tertiaryContainer = Color(0xFF164B3F), onTertiaryContainer = Color(0xFFBCEADC), surfaceContainer = Color(0xFF23343C)
)

private val LightDraft = Light.copy(
    primary = Color(0xFF86145D), onPrimary = Color.White, primaryContainer = Color(0xFFF6E1EF),
    background = Color(0xFFFAF8FA), surface = Color.White, surfaceContainer = Color(0xFFE4EAF0)
)
private val DarkDraft = Dark.copy(
    primary = Color(0xFFF2ADD2), onPrimary = Color(0xFF4C0B38), primaryContainer = Color(0xFF65234D),
    background = Color(0xFF141B24), surface = Color(0xFF1D2732), surfaceContainer = Color(0xFF263443)
)
private val PitchBlack = Dark.copy(
    background = Color.Black, surface = Color.Black, surfaceDim = Color.Black, surfaceContainerLowest = Color.Black,
    onBackground = Color(0xFFF3F4F6), onSurface = Color(0xFFF3F4F6), onSurfaceVariant = Color(0xFFBFC3C8),
    surfaceContainerLow = Color(0xFF111213), surfaceContainer = Color(0xFF1A1B1D),
    surfaceContainerHigh = Color(0xFF232527), surfaceContainerHighest = Color(0xFF2C2E31),
    surfaceBright = Color(0xFF303235), surfaceVariant = Color(0xFF222426),
    outline = Color(0xFF8A8F94), outlineVariant = Color(0xFF414448)
)
private val PitchBlackDraft = PitchBlack.copy(
    primary = DarkDraft.primary, onPrimary = DarkDraft.onPrimary, primaryContainer = DarkDraft.primaryContainer,
    onPrimaryContainer = Color(0xFFFFD8ED)
)

internal val LocalPrepSettings = staticCompositionLocalOf { Settings() }
private fun mix(face: Color, ink: Color, amount: Float) =
    androidx.compose.ui.graphics.lerp(face, if (ink.red > .5f) Color.Black else ink, amount)

internal val LocalDraft = staticCompositionLocalOf { false }
private val StudyFont = FontFamily(
    Font(R.font.nunito_regular, FontWeight.Normal),
    Font(R.font.nunito_semibold, FontWeight.SemiBold),
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold)
)
private val StudyDefaults = Typography()


@Composable
fun PrepTheme(settings: Settings, draft: Boolean, content: @Composable () -> Unit) {
    val dark = settings.color.isDark(isSystemInDarkTheme())
    val palette = when {
        settings.color == ColorMode.PITCH_BLACK -> if (draft) PitchBlackDraft else PitchBlack
        dark -> if (draft) DarkDraft else Dark
        else -> if (draft) LightDraft else Light
    }
    val family = if (draft) FontFamily.SansSerif else StudyFont
    val fonts = Typography(
        displaySmall = TextStyle(fontFamily = family, fontWeight = FontWeight.ExtraBold, fontSize = 42.sp, lineHeight = 45.sp, letterSpacing = (-1.6).sp),
        headlineLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-0.9).sp),
        headlineMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 30.sp, letterSpacing = (-0.5).sp),
        titleLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 25.sp),
        titleMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
        bodyLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
        labelLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp),
        labelMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
        displayLarge = if (draft) StudyDefaults.displayLarge else StudyDefaults.displayLarge.copy(fontFamily = family),
        displayMedium = if (draft) StudyDefaults.displayMedium else StudyDefaults.displayMedium.copy(fontFamily = family),
        headlineSmall = if (draft) StudyDefaults.headlineSmall else StudyDefaults.headlineSmall.copy(fontFamily = family),
        titleSmall = if (draft) StudyDefaults.titleSmall else StudyDefaults.titleSmall.copy(fontFamily = family),
        bodySmall = if (draft) StudyDefaults.bodySmall else StudyDefaults.bodySmall.copy(fontFamily = family),
        labelSmall = if (draft) StudyDefaults.labelSmall else StudyDefaults.labelSmall.copy(fontFamily = family)
    )
    val shapes = if (draft) Shapes(
        small = RoundedCornerShape(5.dp), medium = RoundedCornerShape(8.dp), large = RoundedCornerShape(10.dp)
    ) else Shapes(
        small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(17.dp), large = RoundedCornerShape(24.dp)
    )
    MaterialTheme(colorScheme = palette, typography = fonts, shapes = shapes) {
        CompositionLocalProvider(LocalPrepSettings provides settings, LocalDraft provides draft) { content() }
    }
}

@Composable
internal fun Page(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 650.dp).fillMaxWidth().fillMaxHeight().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp), content = content
        )
    }
}

@Composable
internal fun Primary(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    if (!LocalDraft.current) {
        val palette = MaterialTheme.colorScheme
        RaisedControl(onClick, modifier.heightIn(min = 54.dp), enabled,
            if (enabled) palette.primary else palette.surfaceVariant,
            if (enabled) mix(palette.primary, palette.onPrimary, .26f) else palette.outlineVariant,
            MaterialTheme.shapes.medium, 4.dp) {
            Text(text, Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                color = if (enabled) palette.onPrimary else palette.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge)
        }
        return
    }
    Button(
        onClick = onClick, modifier = modifier.heightIn(min = 50.dp), enabled = enabled, shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 1.dp, pressedElevation = 0.dp)
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
internal fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val palette = MaterialTheme.colorScheme
    val border = if (LocalPrepSettings.current.color == ColorMode.PITCH_BLACK) BorderStroke(1.dp, palette.outlineVariant) else null
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = palette.surface, border = border) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp), content = content)
    }
}

@Composable
internal fun CourseMark(course: Course, modifier: Modifier = Modifier) {
    val colors = when (course) {
        Course.FIGURES -> Color(0xFFE5E9FF) to Color(0xFF333DA2)
        Course.LATIN -> Color(0xFFD8F3EB) to Color(0xFF176C5A)
        Course.MATH -> Color(0xFFFFEAC7) to Color(0xFF7A4816)
        Course.GENERAL -> Color(0xFFEDE4FC) to Color(0xFF673BA1)
    }
    Box(modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(colors.first), contentAlignment = Alignment.Center) {
        Text(course.mark, color = colors.second, fontSize = 25.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun ActionRow(title: String, value: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("›", fontSize = 23.sp, color = MaterialTheme.colorScheme.primary)
    }
}
