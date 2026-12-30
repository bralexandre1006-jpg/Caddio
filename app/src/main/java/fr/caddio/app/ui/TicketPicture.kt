package fr.caddio.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.google.zxing.common.BitMatrix
import fr.caddio.app.data.Ticket
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.ceil

private const val WIDTH = 416f
private const val MARGIN = 28f
private const val PAD = 22f
private const val MAX_HEIGHT = 12000f

/** Une bande horizontale du ticket, dans des coordonnées en points. */
private class Strip(val height: Float, val draw: DrawScope.() -> Unit)

/** Photo du ticket entier, posé sur fond rouge. À appeler hors du fil principal. */
fun ticketPicture(context: Context, ticket: Ticket, byAisle: Boolean, onlyLeft: Boolean, qr: BitMatrix?): ImageBitmap {
    // Une densité fixe rend la même image sur tous les téléphones. Un très long ticket est réduit pour tenir en mémoire.
    val full = strips(context, ticket, byAisle, onlyLeft, qr, Density(2.6f, 1f))
    val height = full.sumOf { it.height.toDouble() }.toFloat() + 2 * (MARGIN + 12)
    val density = Density(minOf(2.6f, MAX_HEIGHT / height), 1f)
    val parts = if (density.density == 2.6f) full else strips(context, ticket, byAisle, onlyLeft, qr, density)

    val d = density.density
    val size = Size(ceil(WIDTH * d), ceil(height * d))
    val image = ImageBitmap(size.width.toInt(), size.height.toInt())
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), size) {
        drawRect(Marker)
        val edge = MARGIN * d
        val top = (MARGIN + 6) * d
        fun sheet(color: Color) = inset(edge, top, edge, top) {
            teeth(.5f, up = true, color)
            drawRect(color)
            teeth(this.size.height - .5f, up = false, color)
        }
        translate(9 * d, 11 * d) { sheet(Color(0xFFA5170B)) }
        sheet(Paper)
        var y = (MARGIN + 12) * d
        for (part in parts) {
            val h = part.height * d
            inset(edge + PAD * d, y, edge + PAD * d, size.height - y - h) { part.draw(this) }
            y += h
        }
    }
    return image
}

private fun strips(context: Context, ticket: Ticket, byAisle: Boolean, onlyLeft: Boolean, qr: BitMatrix?, density: Density): List<Strip> {
    val measurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr)
    val d = density.density
    val inner = WIDTH - 2 * (MARGIN + PAD)
    fun text(value: String, style: TextStyle, width: Float = inner): TextLayoutResult =
        measurer.measure(value, style, constraints = Constraints(maxWidth = (width * d).toInt()))
    fun TextLayoutResult.h() = size.height / d

    val items = ticket.pick(byAisle, onlyLeft)
    val out = mutableListOf<Strip>()
    fun gap(h: Float) = out.add(Strip(h) {})
    fun cut() = out.add(Strip(2f) { cutLine() })
    fun pair(left: String, right: String, style: TextStyle, stretch: Float = 1f, space: Float = 4f) {
        val a = text(left, style)
        val b = text(right, style)
        out.add(Strip(a.h() * stretch + space) {
            scale(1f, stretch, Offset.Zero) {
                drawText(a, topLeft = Offset.Zero)
                drawText(b, topLeft = Offset(size.width - b.size.width, 0f))
            }
        })
    }
    fun centered(value: String, style: TextStyle, stretch: Float = 1f) {
        val t = text(value, style)
        out.add(Strip(t.h() * stretch) {
            scale(1f, stretch, Offset.Zero) { drawText(t, topLeft = Offset((size.width - t.size.width) / 2, 0f)) }
        })
    }

    val title = ticket.title.uppercase()
    val titleSize = minOf(32f, inner / (maxOf(title.length, 8) * CHAR_WIDTH))
    gap(12f)
    centered(title, type(32, FontWeight.ExtraBold).copy(fontSize = titleSize.sp), 1.55f)
    gap(10f)
    val date = Instant.ofEpochMilli(ticket.createdAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd/MM HH:mm"))
    pair("CADDIO N°%04d".format(ticket.number), date, type(14, color = Dim))
    gap(8f)
    cut()
    gap(8f)
    if (items.isEmpty()) {
        gap(16f)
        centered("RIEN À PRENDRE", type(18, FontWeight.ExtraBold))
        gap(16f)
    }
    items.forEachIndexed { i, item ->
        if (byAisle && (i == 0 || items[i - 1].aisle != item.aisle)) {
            gap(10f)
            val head = text(item.aisle.label.uppercase(), type(14, FontWeight.ExtraBold))
            out.add(Strip(head.h()) { drawText(head) })
        }
        val qty = text("×${item.qty}", type(18, FontWeight.Bold))
        val name = text(item.name.uppercase(), type(19, FontWeight.SemiBold, if (item.done) Dim else Ink), inner - 36 - 12 - qty.size.width / d)
        out.add(Strip(maxOf(42f, name.h() + 14)) {
            val mid = size.height / 2
            val box = 24 * d
            translate(0f, mid - box / 2) {
                drawRoundRect(Ink, Offset(1.25f * d, 1.25f * d), Size(box - 2.5f * d, box - 2.5f * d), CornerRadius(6 * d), Stroke(2.5f * d))
                if (item.done) markerCheck(1f)
            }
            val x = 36 * d
            val y = mid - name.size.height / 2
            drawText(name, topLeft = Offset(x, y))
            if (item.done) translate(x, y) {
                repeat(name.lineCount) { markerStrike(item.id * 31 + it, name.getLineLeft(it), name.getLineRight(it), name.getLineTop(it), name.getLineBottom(it), 1f) }
            }
            drawText(qty, topLeft = Offset(size.width - qty.size.width, mid - qty.size.height / 2))
            val from = x + name.size.width + 10 * d
            val to = qty.size.width + 8 * d
            if (size.width - from - to > 8 * d) inset(from, mid - 10 * d, to, size.height - mid - 10 * d) { dots() }
        })
    }
    gap(16f)
    cut()
    gap(14f)
    pair("ARTICLES", "${items.size}", type(24, FontWeight.ExtraBold), 1.4f, 12f)
    if (qr == null) out.add(Strip(58f) { barcode(ticket.number, 1f) })
    else out.add(Strip(210f) {
        val side = size.height
        val cell = side / qr.width
        val left = (size.width - side) / 2
        for (y in 0 until qr.height) for (x in 0 until qr.width)
            if (qr[x, y]) drawRect(Color.Black, Offset(left + x * cell, y * cell), Size(cell + .5f, cell + .5f))
    })
    gap(12f)
    centered("CADDIO, MERCI ET À BIENTÔT", type(14, color = Dim))
    gap(10f)
    return out
}

/** Enregistre la photo dans le cache et renvoie une adresse que les autres apps peuvent lire. */
@Throws(IOException::class)
fun savePicture(context: Context, image: ImageBitmap, ticket: Ticket): Uri {
    val dir = File(context.cacheDir, "partage").apply { mkdirs() }
    dir.listFiles()?.forEach { if (it.lastModified() < System.currentTimeMillis() - 86_400_000) it.delete() }
    val file = File(dir, "caddio-${ticket.number}-${System.currentTimeMillis()}.png")
    file.outputStream().use { out ->
        if (!image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, out)) throw IOException("PNG refusé")
    }
    return FileProvider.getUriForFile(context, context.packageName + ".partage", file)
}
