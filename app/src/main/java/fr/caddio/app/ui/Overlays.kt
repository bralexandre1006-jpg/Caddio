package fr.caddio.app.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import fr.caddio.app.data.Ticket
import java.io.IOException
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
private fun Choice(first: String, second: String, isFirst: Boolean, onChange: (Boolean) -> Unit) = Row(Modifier.border(2.5.dp, Paper, Pill).padding(5.dp)) {
    for ((label, value) in listOf(first to true, second to false)) {
        val on = isFirst == value
        Box(
            Modifier.weight(1f)
                .selectable(on, remember { MutableInteractionSource() }, null, role = Role.RadioButton) { onChange(value) }
                .background(if (on) Paper else Color.Transparent, Pill).heightIn(min = 48.dp).padding(6.dp),
            Alignment.Center,
        ) { Label(label, type(15, FontWeight.Bold, if (on) Ink else Paper, TextAlign.Center)) }
    }
}

@Composable
fun MenuScreen(onClose: () -> Unit, byAisle: Boolean, onSort: (Boolean) -> Unit, onRename: () -> Unit, onSave: () -> Unit, onUncheck: () -> Unit, onTear: () -> Unit) = RedScreen("Options", onClose) {
    Spacer(Modifier.weight(1f))
    Column(Modifier.padding(14.dp), Arrangement.spacedBy(10.dp)) {
        Label("Tri de toutes les listes", type(16, FontWeight.Bold, Paper), Modifier.padding(start = 6.dp))
        Choice("Par rayon", "Sans tri", byAisle, onSort)
        Label("Ce ticket", type(16, FontWeight.Bold, Paper), Modifier.padding(start = 6.dp, top = 18.dp))
        BigButton("Renommer", Modifier.fillMaxWidth(), Paper, Ink, onRename)
        BigButton("Enregistrer pour le refaire", Modifier.fillMaxWidth(), Paper, Ink, onSave)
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
fun ShareScreen(ticket: Ticket, byAisle: Boolean, onClose: () -> Unit, toast: (String) -> Unit) = RedScreen("Partager", onClose) {
    var onlyLeft by remember { mutableStateOf(true) }
    var qr by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rise = remember { Animatable(0f) }
    val fly = remember { Animatable(0f) }
    val picture by produceState<ImageBitmap?>(null, ticket, byAisle, onlyLeft, qr) {
        val code = if (qr) withContext(Dispatchers.Default) { qrMatrix(ticket.asText(byAisle, onlyLeft)) } else null
        if (qr && code == null) {
            toast("Liste trop longue pour un QR code")
            qr = false
        } else value = withContext(Dispatchers.Default) { ticketPicture(context, ticket, byAisle, onlyLeft, code) }
    }
    LaunchedEffect(picture != null) { if (picture != null) rise.animateTo(1f, tween(850, 120, steps(12))) }

    Box(Modifier.weight(1f).fillMaxWidth().clipToBounds(), Alignment.Center) {
        picture?.let {
            Image(
                it,
                "Photo du ticket " + ticket.title,
                Modifier.fillMaxSize().padding(vertical = 8.dp).graphicsLayer {
                    val f = fly.value
                    translationY = size.height * (1 - rise.value) - size.height * 1.4f * f * f
                    translationX = size.width * .5f * f * f
                    rotationZ = 22f * f
                },
                contentScale = ContentScale.Fit,
            )
        }
    }
    Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), Arrangement.spacedBy(10.dp)) {
        Choice("Ce qui reste", "Tout le ticket", onlyLeft) { onlyLeft = it }
        BigButton(if (qr) "Enlever le QR code" else "Ajouter un QR code", Modifier.fillMaxWidth()) { qr = !qr }
        BigButton("Envoyer la photo", Modifier.fillMaxWidth(), Paper, Ink) {
            val image = picture
            if (image != null && !fly.isRunning) scope.launch {
                try {
                    val uri = withContext(Dispatchers.IO) { savePicture(context, image, ticket) }
                    fly.animateTo(1f, tween(420))
                    context.sendPicture(uri, ticket.title)
                } catch (_: IOException) {
                    toast("Photo impossible à enregistrer")
                }
                onClose()
            }
        }
    }
}

private fun Context.sendPicture(uri: Uri, title: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // Sert aussi à l'aperçu affiché par le menu de partage.
    send.clipData = ClipData.newUri(contentResolver, title, uri)
    startActivity(Intent.createChooser(send, null))
}
