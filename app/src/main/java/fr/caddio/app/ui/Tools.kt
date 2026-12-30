package fr.caddio.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import fr.caddio.app.data.Ticket
import fr.caddio.app.data.normalized

enum class Tool { ADD, SEARCH }

/** Ligne d'écriture du ticket, ouverte par + ou par la loupe. */
@Stable
class Tools(open: Tool? = null, text: String = "") {
    var open by mutableStateOf(open)
        private set
    var text by mutableStateOf(text)

    fun show(tool: Tool) {
        if (open != tool) text = ""
        open = tool
    }

    fun close() {
        open = null
        text = ""
    }

    fun toggle(tool: Tool) = if (open == tool) close() else show(tool)

    /** Ajoute ce qui est tapé puis se ferme. Renvoie faux s'il n'y a rien. */
    fun submit(add: (String) -> Unit): Boolean {
        val typed = text
        if (typed.isBlank()) return false
        close()
        add(typed)
        return true
    }

    companion object {
        val Saver = listSaver<Tools, String>(
            { listOf(it.open?.name.orEmpty(), it.text) },
            { (name, text) -> Tools(Tool.entries.find { it.name == name }, text) },
        )
    }
}

private val usual = listOf(
    "Lait", "Œufs", "Pain", "Beurre", "Café", "Fromage râpé", "Yaourts", "Pommes", "Jambon", "Papier toilette",
    "Eau gazeuse", "Lessive", "Avocats", "Poulet", "Oignons", "Chocolat", "Pâtes", "Riz", "Tomates", "Bananes",
)

private fun suggestions(ticket: Ticket, typed: String): List<String> {
    val word = typed.substringAfterLast(',').normalized()
    val have = ticket.items.filter { !it.done }.map { it.name.normalized() }.toSet()
    return usual.filter { val n = it.normalized(); n !in have && word in n }.take(8)
}

@Composable
fun ToolSlot(tools: Tools, ticket: Ticket, current: Boolean, onAdd: (String) -> Unit) =
    AnimatedVisibility(
        current && tools.open != null,
        enter = expandVertically(tween(260, easing = steps(6))),
        exit = shrinkVertically(tween(180, easing = steps(5))),
    ) {
        // Garde l'aspect de l'outil pendant la fermeture.
        var tool by remember { mutableStateOf(tools.open ?: Tool.ADD) }
        tools.open?.let { tool = it }
        val adding = tool == Tool.ADD
        val focus = remember { FocusRequester() }
        LaunchedEffect(tools.open) { if (tools.open != null) focus.requestFocus() }

        Column {
            Row(Modifier.padding(start = 20.dp, end = 8.dp).heightIn(min = 56.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Glyph(if (adding) Icons.plus else Icons.search, Marker)
                BasicTextField(
                    tools.text,
                    { tools.text = it },
                    Modifier.weight(1f).focusRequester(focus)
                        .semantics { contentDescription = if (adding) "Ajouter des articles" else "Chercher un article" },
                    textStyle = type(19, FontWeight.SemiBold),
                    singleLine = true,
                    cursorBrush = SolidColor(Marker),
                    visualTransformation = Uppercase,
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = if (adding) ImeAction.Done else ImeAction.Search),
                    keyboardActions = KeyboardActions {
                        if (!adding) defaultKeyboardAction(ImeAction.Done)
                        else if (!tools.submit(onAdd)) tools.close()
                    },
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (tools.text.isEmpty()) Label(if (adding) "2 LAIT, BEURRE" else "CHERCHER", type(19, color = Dim), maxLines = 1)
                            inner()
                        }
                    },
                )
                if (adding && tools.text.isNotBlank()) IconButton(Icons.check, "Valider", tint = Marker) { tools.submit(onAdd) }
                else IconButton(Icons.close, "Fermer") { tools.close() }
            }
            if (adding) LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(suggestions(ticket, tools.text), { it }) { word ->
                    Box(
                        Modifier.press {
                            val before = tools.text.substringBeforeLast(',', "")
                            tools.close()
                            onAdd(if (before.isBlank()) word else "$before, $word")
                        }.heightIn(min = 48.dp).padding(vertical = 4.dp).border(2.5.dp, Ink, Pill).padding(horizontal = 16.dp),
                        Alignment.Center,
                    ) { Label(word.uppercase(), type(14, FontWeight.Bold)) }
                }
            }
            CutLine(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 6.dp).fillMaxWidth())
        }
    }
