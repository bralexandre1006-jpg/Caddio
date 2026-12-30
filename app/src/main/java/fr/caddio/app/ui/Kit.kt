package fr.caddio.app.ui

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import fr.caddio.app.R
import kotlin.math.ceil

val Paper = Color.White
val Ink = Color(0xFF141414)
val Dim = Color(0xFF6E6E6E)
val Marker = Color(0xFFDD2015)
val MarkerLight = Color(0xFFFF7065)

private val mono = FontFamily(
    Font(R.font.martian_mono_medium, FontWeight.Medium),
    Font(R.font.martian_mono_semibold, FontWeight.SemiBold),
    Font(R.font.martian_mono_bold, FontWeight.Bold),
    Font(R.font.martian_mono_extrabold, FontWeight.ExtraBold),
)

val Pill = RoundedCornerShape(50)

/** Largeur d'un caractère, en fraction de la taille du texte. */
const val CHAR_WIDTH = 0.6f

fun type(size: Int, weight: FontWeight = FontWeight.Medium, color: Color = Ink, align: TextAlign = TextAlign.Start) =
    TextStyle(color, size.sp, weight, fontFamily = mono, lineHeight = 1.25.em, textAlign = align)

@Composable
fun Label(text: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) =
    BasicText(text, modifier, style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)

/** Mouvement saccadé d'imprimante. */
fun steps(n: Int) = Easing { if (it >= 1f) 1f else ceil(it * n) / n }

fun View.tap() = performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
fun View.thud() = performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)

fun Modifier.press(enabled: Boolean = true, onClick: () -> Unit) = composed {
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down) .92f else 1f, spring(.45f, 900f), label = "appui")
    graphicsLayer { scaleX = scale; scaleY = scale }.clickable(source, null, enabled, role = Role.Button, onClick = onClick)
}

private fun icon(path: String) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
    .addPath(PathParser().parsePathString(path).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = 2.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    .build()

object Icons {
    val previous = icon("M15 5l-7 7 7 7")
    val next = icon("M9 5l7 7-7 7")
    val share = icon("M12 15V3M7 8l5-5 5 5M4 13v7h16v-7")
    val menu = icon("M4 6h16M4 12h16M4 18h16")
    val plus = icon("M12 4v16M4 12h16")
    val search = icon("M10.5 4a6.5 6.5 0 1 1 0 13a6.5 6.5 0 1 1 0 -13M15.6 15.6L20.5 20.5")
    val check = icon("M5 12.5l4.5 5L19 7")
    val close = icon("M5 5l14 14M19 5L5 19")
    val bin = icon("M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13")
}

@Composable
fun Glyph(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 24.dp) =
    Image(icon, null, modifier.size(size), colorFilter = ColorFilter.tint(tint))

@Composable
fun IconButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, tint: Color = Ink, enabled: Boolean = true, box: Dp = 48.dp, onClick: () -> Unit) =
    Box(
        modifier.size(box).press(enabled, onClick).semantics { contentDescription = label },
        Alignment.Center,
    ) { Glyph(icon, if (enabled) tint else tint.copy(alpha = .25f)) }

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, back: Color = Color.Black, front: Color = Color.White, onClick: () -> Unit) =
    Box(
        modifier.press(onClick = onClick).background(back, Pill).heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        Alignment.Center,
    ) { Label(text, type(16, FontWeight.ExtraBold, front, TextAlign.Center)) }

val Uppercase = androidx.compose.ui.text.input.VisualTransformation { text ->
    // Lettre à lettre pour garder la même longueur, donc la même position du curseur.
    val upper = String(CharArray(text.length) { text[it].uppercaseChar() })
    androidx.compose.ui.text.input.TransformedText(androidx.compose.ui.text.AnnotatedString(upper), androidx.compose.ui.text.input.OffsetMapping.Identity)
}
