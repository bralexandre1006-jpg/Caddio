package fr.caddio.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import fr.caddio.app.data.Ticket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun RedScreen(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(
    // Le pointerInput empêche les gestes de traverser jusqu'au ticket.
    Modifier.fillMaxSize().background(Marker).pointerInput(Unit) { }.statusBarsPadding().navigationBarsPadding(),
) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(title, type(22, FontWeight.ExtraBold, Paper), Modifier.weight(1f).semantics { heading() })
        IconButton(Icons.close, "Fermer", tint = Paper, onClick = onClose)
    }
    content()
}

@Composable
fun MenuScreen(onClose: () -> Unit, onRename: () -> Unit, onUncheck: () -> Unit, onTear: () -> Unit) = RedScreen("Options", onClose) {
    Spacer(Modifier.weight(1f))
    Column(Modifier.padding(14.dp), Arrangement.spacedBy(10.dp)) {
        BigButton("Renommer", Modifier.fillMaxWidth(), Paper, Ink, onRename)
        BigButton("Tout décocher", Modifier.fillMaxWidth(), Paper, Ink, onUncheck)
        BigButton("Déchirer le ticket", Modifier.fillMaxWidth(), onClick = onTear)
    }
}

fun qrMatrix(text: String): BitMatrix? = try {
    QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.MARGIN to 0))
} catch (_: WriterException) {
    null
}

@Composable
fun ShareScreen(ticket: Ticket, onClose: () -> Unit, toast: (String) -> Unit) = RedScreen("Partager", onClose) {
    var onlyLeft by remember { mutableStateOf(true) }
    var qr by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rise = remember { Animatable(0f) }
    val fly = remember { Animatable(0f) }
    val text = remember(ticket, onlyLeft) { ticket.asText(onlyLeft) }
    val code by produceState<Result<BitMatrix?>?>(null, text) {
        value = Result.success(withContext(Dispatchers.Default) { qrMatrix(text) })
    }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(850, 150, steps(12))) }

    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds(), Alignment.Center) {
        val room = ((maxHeight - (if (qr) 330.dp else 210.dp)) / 25.dp).toInt().coerceIn(1, 14)
        val items = remember(ticket, onlyLeft) { ticket.sorted().filter { !onlyLeft || !it.done } }
        val shown = if (items.size > room) items.take((room - 1).coerceAtLeast(1)) else items
        Column(
            Modifier
                .padding(horizontal = 46.dp)
                .graphicsLayer {
                    val f = fly.value
                    translationY = size.height * 1.6f * (1 - rise.value) - this@BoxWithConstraints.constraints.maxHeight * 1.4f * f * f
                    translationX = size.width * .5f * f * f
                    rotationZ = -2f + 22f * f
                }
                .widthIn(max = 310.dp)
                .fillMaxWidth()
                .drawBehind {
                    drawRect(Paper)
                    teeth(.5f, up = true, Paper)
                    teeth(size.height - .5f, up = false, Paper)
                }
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Label(
                ticket.title.uppercase(),
                type(18, FontWeight.ExtraBold, align = TextAlign.Center),
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp).graphicsLayer { scaleY = 1.4f },
                maxLines = 1,
            )
            CutLine(Modifier.padding(bottom = 6.dp))
            shown.forEach {
                val style = type(14, FontWeight.SemiBold, if (it.done) Dim else Ink)
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Label(it.name.uppercase(), if (it.done) style.copy(textDecoration = TextDecoration.LineThrough) else style, Modifier.weight(1f), maxLines = 1)
                    Label("×${it.qty}", style, Modifier.padding(start = 8.dp))
                }
            }
            if (items.isEmpty()) Label("RIEN À PRENDRE", type(14, FontWeight.SemiBold))
            val more = items.size - shown.size
            if (more > 0) Label("+ $more AUTRES", type(14, FontWeight.SemiBold), Modifier.padding(vertical = 2.dp))
            CutLine(Modifier.padding(top = 6.dp, bottom = 10.dp))
            if (!qr) Barcode(ticket.number, 1f, 34.dp)
            else code?.let { result ->
                val matrix = result.getOrNull()
                if (matrix == null) Label("Liste trop longue pour un QR code.", type(14))
                else Canvas(Modifier.size(170.dp).align(Alignment.CenterHorizontally).semantics { contentDescription = "QR code de la liste" }) {
                    val cell = size.width / matrix.width
                    for (y in 0 until matrix.height) for (x in 0 until matrix.width)
                        if (matrix[x, y]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + .5f, cell + .5f))
                }
            } ?: Spacer(Modifier.size(170.dp))
        }
    }

    Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), Arrangement.spacedBy(10.dp)) {
        Row(Modifier.border(2.5.dp, Paper, Pill).padding(5.dp)) {
            for ((label, value) in listOf("Ce qui reste" to true, "Tout le ticket" to false)) {
                val on = onlyLeft == value
                Box(
                    Modifier.weight(1f)
                        .selectable(on, remember { MutableInteractionSource() }, null, role = Role.RadioButton) { onlyLeft = value }
                        .background(if (on) Paper else Color.Transparent, Pill).heightIn(min = 48.dp).padding(6.dp),
                    Alignment.Center,
                ) { Label(label, type(15, FontWeight.Bold, if (on) Ink else Paper, TextAlign.Center)) }
            }
        }
        BigButton("Envoyer (WhatsApp, SMS)", Modifier.fillMaxWidth(), Paper, Ink) {
            if (!fly.isRunning) scope.launch {
                fly.animateTo(1f, tween(420))
                context.send(ticket.title, text)
                onClose()
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigButton("Copier", Modifier.weight(1f)) {
                context.copy(text)
                onClose()
                // Android 13 et plus affiche déjà sa propre confirmation.
                if (Build.VERSION.SDK_INT < 33) toast("Liste copiée")
            }
            BigButton(if (qr) "Sans QR code" else "QR code", Modifier.weight(1f)) { qr = !qr }
        }
    }
}

private fun Context.send(title: String, text: String) = startActivity(
    Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_TITLE, title), null),
)

private fun Context.copy(text: String) =
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Caddio", text))
