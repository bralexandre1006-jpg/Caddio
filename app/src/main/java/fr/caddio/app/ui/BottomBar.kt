package fr.caddio.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import fr.caddio.app.data.Ticket
import fr.caddio.app.data.normalized
import kotlinx.coroutines.delay

private val usual = listOf(
    "Lait", "Œufs", "Pain", "Beurre", "Café", "Fromage râpé", "Yaourts", "Pommes", "Jambon", "Papier toilette",
    "Eau gazeuse", "Lessive", "Avocats", "Poulet", "Oignons", "Chocolat", "Pâtes", "Riz", "Tomates", "Bananes",
)

fun suggestions(ticket: Ticket?, typed: String): List<String> {
    val word = typed.substringAfterLast(',').normalized()
    val have = ticket?.items.orEmpty().filter { !it.done }.map { it.name.normalized() }.toSet()
    return usual.filter { val n = it.normalized(); n !in have && word in n }.take(8)
}

@Composable
fun BottomBar(ticket: Ticket?, onAdd: (String) -> Unit, onTear: () -> Unit, onReprint: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    val complete = ticket?.complete == true
    var ended by remember(ticket?.id) { mutableStateOf(complete) }
    var addMore by remember(ticket?.id, complete) { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    // Les boutons de fin attendent que le tampon soit tombé.
    LaunchedEffect(ticket?.id, complete) {
        if (complete && !ended) delay(1000)
        ended = complete
    }
    val end = ended && complete && !addMore

    Column(Modifier.fillMaxWidth().background(Color.Black).windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))) {
        AnimatedVisibility(focused && !end, enter = expandVertically(tween(200)), exit = shrinkVertically(tween(150))) {
            LazyRow(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(suggestions(ticket, text), { it }) { word ->
                    Box(
                        Modifier.press {
                            val before = text.substringBeforeLast(',', "")
                            text = ""
                            onAdd(if (before.isBlank()) word else "$before, $word")
                        }.background(Paper, Pill).heightIn(min = 48.dp).padding(horizontal = 18.dp),
                        Alignment.Center,
                    ) { Label(word.uppercase(), type(15, FontWeight.Bold)) }
                }
            }
        }
        Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            if (end) {
                IconButton(Icons.plus, "Ajouter un oubli", Modifier.border(2.5.dp, Paper, Pill), Paper, box = 56.dp) { addMore = true }
                BigButton("Déchirer", Modifier.weight(1f), Marker, onClick = onTear)
                BigButton("Réimprimer", Modifier.weight(1f), Paper, Ink, onClick = onReprint)
            } else {
                val submit: () -> Unit = {
                    if (text.isNotBlank()) {
                        val t = text
                        text = ""
                        onAdd(t)
                    } else focus.requestFocus()
                }
                BasicTextField(
                    text,
                    { text = it },
                    Modifier.weight(1f).focusRequester(focus).onFocusChanged { focused = it.isFocused }
                        .semantics { contentDescription = "Ajouter des articles" },
                    textStyle = type(16, color = Paper),
                    singleLine = true,
                    cursorBrush = SolidColor(MarkerLight),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions { submit() },
                    decorationBox = { inner ->
                        Box(
                            Modifier.border(2.5.dp, if (focused) MarkerLight else Paper, Pill).heightIn(min = 56.dp).padding(horizontal = 22.dp, vertical = 10.dp),
                            Alignment.CenterStart,
                        ) {
                            if (text.isEmpty()) Label("2 lait, beurre, café", type(16, color = Color(0xFFBDBDBD)), maxLines = 1)
                            inner()
                        }
                    },
                )
                IconButton(Icons.plus, "Ajouter", Modifier.background(Marker, Pill), Paper, box = 56.dp, onClick = submit)
                LaunchedEffect(addMore) { if (addMore) focus.requestFocus() }
            }
        }
    }
}
