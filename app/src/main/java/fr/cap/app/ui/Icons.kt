package fr.cap.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Icônes au trait, dessinées dans un carré de 24. */
enum class Ic(d: String) {
    Plus("M12 5v14M5 12h14"),
    Check("M5 12.5l4.5 4.5L19 7.5"),
    Back("M15 5l-7 7 7 7"),
    Down("M7 10l5 5 5-5"),
    Sliders("M4 7h10M18.2 7H20M4 17h1.8M10.2 17H20M18.2 7a2.2 2.2 0 1 1-4.4 0a2.2 2.2 0 1 1 4.4 0M10.2 17a2.2 2.2 0 1 1-4.4 0a2.2 2.2 0 1 1 4.4 0"),
    Bell("M6 16v-5a6 6 0 0 1 12 0v5l2 2H4zM10 21h4");

    val path by lazy { PathParser().parsePathString(d).toPath() }
}

@Composable
fun Glyph(icon: Ic, color: Color, size: Dp = 22.dp, width: Float = 2f, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) {
    val k = this.size.width / 24f
    scale(k, k, androidx.compose.ui.geometry.Offset.Zero) {
        drawPath(icon.path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
