package fr.caddio.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.util.lerp
import fr.caddio.app.data.Aisle
import fr.caddio.app.data.Item
import fr.caddio.app.data.Ticket
import fr.caddio.app.data.normalized
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Tout ce qui bouge sur un ticket, indépendamment de son contenu. */
@Stable
class PaperState(inPlace: Boolean) {
    val list = LazyListState()
    val feed = Animatable(if (inPlace) 1f else 0f)
    val shake = Animatable(0f)
    val rip = Animatable(0f)
    val printing = mutableStateMapOf<Long, Int>()
    var openQty by mutableStateOf<Long?>(null)
    var renames by mutableIntStateOf(0)

    /** Zone du titre pendant qu'on le modifie, sinon null. */
    var editedTitle: LayoutCoordinates? = null

    suspend fun print(ms: Int = 1200) {
        list.scrollToItem(0)
        rip.snapTo(0f)
        feed.snapTo(0f)
        feed.animateTo(1f, tween(ms, easing = steps(15)))
    }
}

sealed interface Line {
    val key: Any

    data object Head : Line { override val key = "tete" }
    data object Blank : Line { override val key = "vierge" }
    data object Total : Line { override val key = "total" }
    data object NotFound : Line { override val key = "introuvable" }
    data class Elsewhere(val index: Int, val title: String, val names: String) : Line { override val key get() = "ailleurs-$index" }
    data class Section(val aisle: Aisle) : Line { override val key get() = aisle.name }
    data class Entry(val item: Item) : Line { override val key get() = item.id }
}

private fun entries(items: List<Item>, byAisle: Boolean): List<Line> = buildList {
    if (byAisle) items.groupBy { it.aisle }.toSortedMap().forEach { (aisle, group) ->
        add(Line.Section(aisle))
        group.mapTo(this) { Line.Entry(it) }
    } else items.mapTo(this) { Line.Entry(it) }
}

fun lines(t: Ticket, byAisle: Boolean): List<Line> = buildList {
    add(Line.Head)
    if (t.items.isEmpty()) add(Line.Blank)
    addAll(entries(t.items, byAisle))
    add(Line.Total)
}

/** Résultats d'une recherche : ce ticket d'abord, puis les autres. */
fun found(tickets: List<Ticket>, index: Int, byAisle: Boolean, query: String): List<Line> = buildList {
    val word = query.normalized()
    fun Ticket.hits() = items.filter { word in it.name.normalized() }
    addAll(entries(tickets[index].hits(), byAisle))
    tickets.forEachIndexed { i, t ->
        val hits = if (i == index) emptyList() else t.hits()
        if (hits.isNotEmpty()) add(Line.Elsewhere(i, t.title, hits.joinToString(", ") { it.name }))
    }
    if (isEmpty()) add(Line.NotFound)
}

/** Colle le total en bas de l'écran quand la liste est courte. */
private object TotalAtBottom : Arrangement.Vertical {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        var y = 0
        sizes.forEachIndexed { i, s -> outPositions[i] = y; y += s }
        if (sizes.isNotEmpty() && y < totalSize) outPositions[sizes.lastIndex] += totalSize - y
    }
}

class TicketActions(
    val go: (Int) -> Unit,
    val share: () -> Unit,
    val menu: () -> Unit,
    val rename: (String) -> Unit,
    val renameDone: () -> Unit,
    val named: () -> Unit,
    val add: (String) -> Unit,
    val tear: () -> Unit,
    val reprint: () -> Unit,
    val toggle: (Item) -> Unit,
    val qty: (Item, Int) -> Unit,
    val remove: (Item) -> Unit,
)

@Composable
fun PaperSheet(state: PaperState?, content: @Composable BoxScope.() -> Unit) = Box(
    Modifier
        .fillMaxSize()
        .graphicsLayer {
            if (state == null) return@graphicsLayer
            val t = state.rip.value
            val s = state.shake.value
            transformOrigin = TransformOrigin(0f, 1f)
            translationY = size.height * (1 - state.feed.value) + sin(s * 5 * PI).toFloat() * (1 - s) * 9.dp.toPx()
            if (t > 0f) {
                val lift = (t / .45f).coerceAtMost(1f)
                val fly = ((t - .45f) / .55f).coerceAtLeast(0f).let { it * it }
                rotationZ = lerp(-6f * lift, 24f, fly)
                translationX = size.width * .3f * fly
                translationY = lerp(-26.dp.toPx() * lift, -1.5f * size.height, fly)
            }
        }
        .drawWithContent {
            // Ces dents sont hors écran au repos : on ne les voit que quand le ticket bouge.
            teeth(.5f, up = true, Paper)
            teeth(size.height - .5f, up = false, Paper)
            drawRect(Paper)
            drawContent()
            val edge = Color.Black.copy(alpha = .07f)
            drawRect(Brush.horizontalGradient(0f to edge, .06f to Color.Transparent, .94f to Color.Transparent, 1f to edge))
        },
) { content() }

@Composable
fun TicketPage(
    ticket: Ticket,
    index: Int,
    count: Int,
    byAisle: Boolean,
    state: PaperState,
    actions: TicketActions,
    tools: Tools,
    current: Boolean,
    results: List<Line>?,
) {
    val rows = results ?: remember(ticket.items, byAisle) { lines(ticket, byAisle) }
    var ended by remember { mutableStateOf(ticket.complete) }
    val stamp = remember { Animatable(if (ticket.complete) 1f else 0f) }
    val view = LocalView.current

    LaunchedEffect(ticket.complete) {
        if (!ticket.complete) {
            ended = false
            stamp.snapTo(0f)
        } else if (stamp.value < 1f) {
            delay(560)
            ended = true
            repeat(2) { withFrameNanos { } }
            state.list.animateScrollToItem(state.list.layoutInfo.totalItemsCount - 1)
            launch { delay(170); view.thud(); state.shake.snapTo(0f); state.shake.animateTo(1f, tween(320, easing = LinearEasing)) }
            stamp.animateTo(1f, tween(300, easing = { it * it }))
        }
    }

    val manager = LocalFocusManager.current
    var page by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // Toucher ailleurs que sur le titre termine sa modification.
    val endTitle = Modifier.onGloballyPositioned { page = it }.pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val title = state.editedTitle?.takeIf { it.isAttached }
            if (title != null && page?.localBoundingBoxOf(title, false)?.contains(down.position) == false) manager.clearFocus()
        }
    }

    PaperSheet(state) {
        Column(endTitle) {
            Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(Icons.previous, "Ticket précédent", enabled = index > 0) { actions.go(index - 1) }
                Label("${index + 1}/$count", type(16, FontWeight.Bold))
                IconButton(Icons.next, "Ticket suivant") { actions.go(index + 1) }
                Spacer(Modifier.weight(1f))
                IconButton(Icons.search, "Rechercher") { tools.toggle(Tool.SEARCH) }
                IconButton(Icons.plus, "Ajouter") { if (tools.open != Tool.ADD || !tools.submit(actions.add)) tools.toggle(Tool.ADD) }
                IconButton(Icons.share, "Partager", onClick = actions.share)
                IconButton(Icons.menu, "Options", onClick = actions.menu)
            }
            ToolSlot(tools, ticket, current, actions.add)
            val bottom = WindowInsets.navigationBars.union(WindowInsets.ime).asPaddingValues()
            LazyColumn(Modifier.fillMaxSize(), state.list, bottom, verticalArrangement = if (results == null) TotalAtBottom else Arrangement.Top) {
                items(rows, { it.key }, { it::class }) { line ->
                    when (line) {
                        Line.Head -> Head(ticket, state, actions)
                        Line.Blank -> BlankNote { tools.show(Tool.ADD) }
                        Line.NotFound -> Label("RIEN TROUVÉ", type(20, FontWeight.ExtraBold, align = TextAlign.Center), Modifier.fillMaxWidth().padding(34.dp))
                        is Line.Elsewhere -> ElsewhereRow(line, Modifier.slide(this)) { actions.go(line.index) }
                        is Line.Section -> Label(
                            line.aisle.label.uppercase(),
                            type(14, FontWeight.ExtraBold),
                            Modifier.slide(this).padding(start = 20.dp, end = 20.dp, top = 14.dp).semantics { heading() },
                        )
                        is Line.Entry -> ItemRow(line.item, state, actions, Modifier.slide(this))
                        Line.Total -> Total(ticket, { stamp.value }, ended, actions, Modifier.slide(this))
                    }
                }
            }
        }
    }
}

private fun Modifier.slide(scope: LazyItemScope) = with(scope) {
    animateItem(fadeInSpec = null, placementSpec = spring(.72f, 420f), fadeOutSpec = tween(120))
}

@Composable
private fun Head(ticket: Ticket, state: PaperState, actions: TicketActions) = Column(Modifier.padding(horizontal = 20.dp)) {
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    var field by remember(ticket.id) { mutableStateOf(TextFieldValue(ticket.title)) }
    var focused by remember { mutableStateOf(false) }
    if (!focused && field.text != ticket.title) field = TextFieldValue(ticket.title)
    LaunchedEffect(state.renames) {
        if (state.renames > 0) {
            focus.requestFocus()
            field = field.copy(selection = TextRange(0, field.text.length))
            state.renames = 0
        }
    }
    // Fermer le clavier avec le geste retour laisse le champ actif : on le quitte nous-mêmes.
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(ime, density) {
        snapshotFlow { ime.getBottom(density) > 0 }.collect { open -> if (!open && focused) manager.clearFocus() }
    }
    var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 18.dp)) {
        val size = minOf(34.dp, maxWidth / (maxOf(field.text.length, 8) * CHAR_WIDTH))
        BasicTextField(
            field,
            { v ->
                if (v.text.length <= 26 || v.text.length < field.text.length) {
                    val changed = v.text != field.text
                    field = v
                    if (changed) actions.rename(v.text)
                }
            },
            Modifier
                .fillMaxWidth()
                .graphicsLayer { scaleY = 1.55f }
                .focusRequester(focus)
                .onFocusChanged {
                    if (focused && !it.isFocused) actions.renameDone()
                    focused = it.isFocused
                    state.editedTitle = place.takeIf { focused }
                }
                .onGloballyPositioned {
                    place = it
                    if (focused) state.editedTitle = it
                }
                .semantics { contentDescription = "Nom de la liste" },
            textStyle = type(34, FontWeight.ExtraBold, align = TextAlign.Center)
                .copy(fontSize = with(LocalDensity.current) { size.toSp() }, letterSpacing = (-.02).em, lineHeight = 1.em),
            singleLine = true,
            cursorBrush = SolidColor(Marker),
            visualTransformation = Uppercase,
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions {
                manager.clearFocus()
                actions.named()
            },
        )
    }
    val date = remember(ticket.createdAt) {
        Instant.ofEpochMilli(ticket.createdAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd/MM HH:mm"))
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.SpaceBetween) {
        Label("CADDIO N°%04d".format(ticket.number), type(14, color = Dim))
        Label(date, type(14, color = Dim))
    }
    CutLine(Modifier.padding(bottom = 4.dp))
}

@Composable
private fun ElsewhereRow(line: Line.Elsewhere, modifier: Modifier, onClick: () -> Unit) =
    Row(modifier.fillMaxWidth().press(onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Label("DANS " + line.title.uppercase(), type(14, FontWeight.ExtraBold), maxLines = 1)
            Label(line.names, type(16), maxLines = 1)
        }
        Glyph(Icons.next, Ink)
    }

@Composable
private fun BlankNote(onAdd: () -> Unit) = Column(Modifier.fillMaxWidth().press(onClick = onAdd).padding(horizontal = 28.dp, vertical = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Label("TICKET VIERGE", type(20, FontWeight.ExtraBold), Modifier.padding(bottom = 8.dp))
    Label("Appuie sur + pour noter tes articles.", type(16, align = TextAlign.Center))
}

@Composable
private fun ItemRow(item: Item, state: PaperState, actions: TicketActions, modifier: Modifier) {
    val ink by animateFloatAsState(if (item.done) 1f else 0f, tween(if (item.done) 520 else 160, easing = LinearEasing), label = "feutre")
    val order = state.printing[item.id]
    val reveal = remember { Animatable(if (order != null) 0f else 1f) }
    LaunchedEffect(order) {
        if (order != null) {
            reveal.snapTo(0f)
            delay(120L + order * 150L)
            reveal.animateTo(1f, tween(520, easing = steps(14)))
            state.printing.remove(item.id)
        }
    }
    Row(
        modifier.fillMaxWidth().padding(end = 12.dp).drawWithContent {
            val r = reveal.value
            if (r >= 1f) drawContent() else clipRect(right = size.width * r) { this@drawWithContent.drawContent() }
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .toggleable(item.done, remember { MutableInteractionSource() }, null, role = Role.Checkbox) { actions.toggle(item) }
                .heightIn(min = 52.dp)
                .padding(start = 20.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(24.dp).border(2.5.dp, Ink, RoundedCornerShape(7.dp)).drawBehind { markerCheck((ink / .4f).coerceAtMost(1f)) })
            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
            BasicText(
                item.name.uppercase(),
                Modifier.padding(horizontal = 12.dp).drawWithContent {
                    drawContent()
                    val l = layout ?: return@drawWithContent
                    val p = ((ink - .3f) / .7f).coerceIn(0f, 1f) * l.lineCount
                    repeat(l.lineCount) {
                        markerStrike(item.id * 31 + it, l.getLineLeft(it), l.getLineRight(it), l.getLineTop(it), l.getLineBottom(it), (p - it).coerceIn(0f, 1f))
                    }
                },
                type(19, FontWeight.SemiBold, if (item.done) Dim else Ink),
                onTextLayout = { layout = it },
            )
            Spacer(Modifier.weight(1f).height(20.dp).drawBehind { dots() })
        }
        Quantity(item, state.openQty == item.id, { state.openQty = item.id }, actions)
    }
}

@Composable
private fun Quantity(item: Item, open: Boolean, onOpen: () -> Unit, actions: TicketActions) {
    val style = type(18, FontWeight.Bold)
    if (!open) {
        Box(
            Modifier.defaultMinSize(48.dp, 48.dp).press(onClick = onOpen).semantics { contentDescription = "Quantité ${item.qty} pour ${item.name}, modifier" },
            Alignment.Center,
        ) { Label("×${item.qty}", style, Modifier.padding(horizontal = 4.dp).clearAndSetSemantics { }) }
        return
    }
    Row(Modifier.padding(end = 8.dp).background(Ink, Pill), verticalAlignment = Alignment.CenterVertically) {
        if (item.qty > 1) StepButton("−", "Moins") { actions.qty(item, -1) }
        else IconButton(Icons.bin, "Supprimer ${item.name}", tint = MarkerLight) { actions.remove(item) }
        Label("${item.qty}", style.copy(color = Paper, textAlign = TextAlign.Center), Modifier.widthIn(min = 26.dp))
        StepButton("+", "Plus") { actions.qty(item, 1) }
    }
}

@Composable
private fun StepButton(text: String, label: String, onClick: () -> Unit) = Box(
    Modifier.size(48.dp).press(onClick = onClick).semantics { contentDescription = label },
    Alignment.Center,
) { Label(text, type(20, FontWeight.Bold, Paper), Modifier.clearAndSetSemantics { }) }

@Composable
private fun Total(ticket: Ticket, stamp: () -> Float, ended: Boolean, actions: TicketActions, modifier: Modifier) = Column(modifier.fillMaxWidth()) {
    val all = ticket.items.size
    val left = ticket.left
    Box {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 16.dp)) {
            CutLine(Modifier.padding(bottom = 8.dp))
            for ((name, value) in listOf("ARTICLES" to all, "PRIS" to all - left)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), Arrangement.SpaceBetween) {
                    Label(name, type(16))
                    Label("$value", type(16))
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 14.dp).graphicsLayer { scaleY = 1.4f }, Arrangement.SpaceBetween) {
                Label("RESTE", type(27, FontWeight.ExtraBold))
                Label("$left", type(27, FontWeight.ExtraBold))
            }
            Barcode(ticket.number, if (all == 0) 0f else (all - left).toFloat() / all, 64.dp)
            Label("CADDIO, MERCI ET À BIENTÔT", type(14, color = Dim, align = TextAlign.Center), Modifier.fillMaxWidth().padding(top = 12.dp))
        }
        if (ticket.complete) Box(
        Modifier
            .align(Alignment.Center)
            .graphicsLayer {
                val t = stamp()
                alpha = (t * 3).coerceAtMost(1f)
                rotationZ = lerp(-34f, -13f, t)
                scaleX = lerp(4.2f, 1f, t)
                scaleY = scaleX
            }
            .border(2.5.dp, Marker)
            .padding(6.dp)
            .background(Paper.copy(alpha = .88f))
            .border(6.dp, Marker)
            .padding(horizontal = 26.dp, vertical = 16.dp),
    ) { Label("C’EST BON", type(36, FontWeight.ExtraBold, Marker), maxLines = 1) }
    }
    if (ended && ticket.complete) Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(10.dp)) {
        BigButton("Déchirer", Modifier.weight(1f), Marker, onClick = actions.tear)
        BigButton("Réimprimer", Modifier.weight(1f), Ink, onClick = actions.reprint)
    }
}

/** Sorties d'imprimante pour les lignes qui viennent d'être ajoutées. */
suspend fun PaperState.printLines(ticket: Ticket, byAisle: Boolean, ids: List<Long>) = coroutineScope {
    ids.forEachIndexed { i, id -> printing[id] = i }
    val at = lines(ticket, byAisle).indexOfFirst { it is Line.Entry && it.item.id == ids.firstOrNull() }
    // Laisse la liste se mesurer avec les nouvelles lignes avant de décider s'il faut défiler.
    repeat(2) { withFrameNanos { } }
    val visible = list.layoutInfo.visibleItemsInfo
    if (at >= 0 && visible.none { it.index == at && it.offset >= 0 && it.offset + it.size <= list.layoutInfo.viewportEndOffset }) {
        launch { list.animateScrollToItem(at, -list.layoutInfo.viewportSize.height / 3) }
    }
}
