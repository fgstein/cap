package fr.cap.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.cap.app.R

val Ground = Color(0xFF0A0D14)
val Panel = Color(0xFF111726)
val Line = Color(0xFF2C4470)
val Hair = Color(0xFF1F3152)
val Ink = Color(0xFFE6EAF2)
val Muted = Color(0xFF98A5BD)
val Blue = Color(0xFF8AB4FF)
val Dim = Color(0xFF5D78A8)
val Red = Color(0xFFFF7D8A)
val RedPanel = Color(0xFF1D1220)

val Corner = RoundedCornerShape(6.dp)

@OptIn(ExperimentalTextApi::class)
private fun inter(w: Int) = Font(R.font.inter_tight, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
val Inter = FontFamily(inter(400), inter(500), inter(600), inter(700), inter(800))

fun text(size: Int, weight: Int = 500, color: Color = Color.Unspecified) =
    TextStyle(fontFamily = Inter, fontSize = size.sp, fontWeight = FontWeight(weight), color = color, lineHeight = (size * 1.3).sp)

@Composable
fun CapTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Blue, onPrimary = Ground, secondary = Blue, onSecondary = Ground, tertiary = Blue, onTertiary = Ground,
        primaryContainer = Blue, onPrimaryContainer = Ground, secondaryContainer = Line, onSecondaryContainer = Ink,
        tertiaryContainer = Line, onTertiaryContainer = Ink,
        background = Ground, onBackground = Ink, surface = Ground, onSurface = Ink, onSurfaceVariant = Muted,
        surfaceContainer = Panel, surfaceContainerLow = Ground, surfaceContainerHigh = Panel, surfaceContainerHighest = Panel,
        inverseSurface = Panel, inverseOnSurface = Ink, inversePrimary = Blue, outline = Line, outlineVariant = Hair, error = Red, onError = Ground,
    ),
    typography = Typography().run {
        copy(bodyLarge = bodyLarge.copy(fontFamily = Inter), bodyMedium = bodyMedium.copy(fontFamily = Inter), bodySmall = bodySmall.copy(fontFamily = Inter),
            labelLarge = labelLarge.copy(fontFamily = Inter), labelMedium = labelMedium.copy(fontFamily = Inter), titleSmall = titleSmall.copy(fontFamily = Inter),
            headlineLarge = headlineLarge.copy(fontFamily = Inter), titleLarge = titleLarge.copy(fontFamily = Inter))
    },
    shapes = Shapes(Corner, Corner, Corner, RoundedCornerShape(12.dp), RoundedCornerShape(12.dp)),
    content = content,
)

enum class Look { Main, Plain, Danger, Alarm }

@Composable
fun CapButton(label: String, modifier: Modifier = Modifier, look: Look = Look.Plain, size: Int = 13, enabled: Boolean = true, onClick: () -> Unit) {
    val (bg, fg, edge) = when (look) {
        Look.Main -> Triple(Blue, Ground, Blue)
        Look.Plain -> Triple(Panel, Ink, Line)
        Look.Danger -> Triple(Panel, Red, Red)
        Look.Alarm -> Triple(Red, Ground, Red)
    }
    Button(
        onClick, modifier.heightIn(min = 44.dp), enabled = enabled, shape = Corner,
        colors = ButtonDefaults.buttonColors(bg, fg, Panel, Muted), border = BorderStroke(1.dp, if (enabled) edge else Hair),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) { Text(label, style = text(size, if (look == Look.Plain) 600 else 700), maxLines = 1) }
}
