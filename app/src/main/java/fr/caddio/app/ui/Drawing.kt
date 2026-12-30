package fr.caddio.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.random.Random

val Tooth = 14.dp

/** Bord dentelé : base sur [y], pointes vers le haut ou vers le bas. */
fun DrawScope.teeth(y: Float, up: Boolean, color: Color) {
    val count = ceil(size.width / Tooth.toPx()).toInt()
    val w = size.width / count
    val tip = if (up) y - w / 2 else y + w / 2
    val path = Path().apply {
        moveTo(0f, y)
        repeat(count) {
            lineTo(it * w + w / 2, tip)
            lineTo((it + 1) * w, y)
        }
        close()
    }
    drawPath(path, color)
}

@Composable
fun CutLine(modifier: Modifier = Modifier) = Spacer(
    modifier.fillMaxWidth().height(2.dp).drawBehind {
        val y = size.height / 2
        drawLine(Ink, Offset(0f, y), Offset(size.width, y), size.height, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 6.dp.toPx())))
    },
)

fun DrawScope.dots() {
    var x = 4.dp.toPx()
    while (x < size.width) {
        drawCircle(Color(0xFF9A9A9A), 1.2.dp.toPx(), Offset(x, size.height * .62f))
        x += 8.dp.toPx()
    }
}

/** Coche au feutre, qui déborde de la case comme à la main. */
fun DrawScope.markerCheck(progress: Float) {
    if (progress <= 0f) return
    val u = 1.dp.toPx()
    val path = Path().apply {
        moveTo(3 * u, 8 * u)
        cubicTo(6 * u, 11 * u, 8 * u, 15 * u, 10 * u, 19 * u)
        cubicTo(14 * u, 8 * u, 21 * u, -1 * u, 31 * u, -8 * u)
    }
    clipRect(-6 * u, -14 * u, (-2 + 38 * progress) * u, 28 * u) {
        drawPath(path, Marker, style = Stroke(5 * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

fun DrawScope.markerStrike(seed: Long, left: Float, right: Float, top: Float, bottom: Float, progress: Float) {
    if (progress <= 0f) return
    val rnd = Random(seed)
    val h = bottom - top
    fun y() = top + h * (.38f + rnd.nextFloat() * .26f)
    val over = 7.dp.toPx()
    val a = left - over
    val w = right + over - a
    val path = Path().apply {
        moveTo(a, y())
        cubicTo(a + w * .18f, y(), a + w * .30f, y(), a + w * .48f, y())
        cubicTo(a + w * .66f, y(), a + w * .82f, y(), a + w, y())
    }
    val pad = 4.dp.toPx()
    clipRect(a - pad, top - pad, a + (w + pad) * progress, bottom + pad) {
        drawPath(path, Marker, style = Stroke(4.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

private class Bar(val x: Float, val w: Float)

/** Code-barres propre à chaque ticket, qui se remplit avec les articles pris. */
@Composable
fun Barcode(seed: Int, fraction: Float, height: Dp, modifier: Modifier = Modifier) {
    val bars = remember(seed) {
        val rnd = Random(seed * 104729)
        val parts = List(42) { (1 + rnd.nextInt(3)) to (1 + rnd.nextInt(2)) }
        val total = parts.sumOf { it.first + it.second }.toFloat()
        var x = 0f
        parts.map { (w, gap) -> Bar(x / total, w / total).also { x += w + gap } }
    }
    val shown by animateFloatAsState(fraction, tween(420), label = "code-barres")
    Canvas(modifier.fillMaxWidth().height(height)) {
        val on = (shown * bars.size).roundToInt()
        bars.forEachIndexed { i, b ->
            val h = if (i < on) size.height else size.height * .72f
            drawRect(if (i < on) Ink else Color(0xFFD8D8D8), Offset(b.x * size.width, size.height - h), Size(b.w * size.width, h))
        }
    }
}
