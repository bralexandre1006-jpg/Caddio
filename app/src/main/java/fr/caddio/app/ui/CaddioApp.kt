package fr.caddio.app.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import fr.caddio.app.CaddioViewModel
import fr.caddio.app.data.Ticket
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Panel { SHARE, MENU }

private class Notice(val text: String, val action: String? = null, val run: () -> Unit = {})

@Composable
fun CaddioApp(vm: CaddioViewModel) = Box(Modifier.fillMaxSize().background(Color.Black), Alignment.TopCenter) {
    val state = vm.state ?: return@Box
    val tickets = state.tickets
    val pager = rememberPagerState { (vm.state?.tickets?.size ?: 0) + 1 }
    val papers = remember { mutableStateMapOf<Long, PaperState>() }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val focus = LocalFocusManager.current
    var panel by remember { mutableStateOf<Panel?>(null) }
    val tools = rememberSaveable(saver = Tools.Saver) { Tools() }
    var notice by remember { mutableStateOf<Notice?>(null) }

    fun paper(id: Long, inPlace: Boolean = true) = papers.getOrPut(id) { PaperState(inPlace) }
    fun ticketAt(i: Int): Ticket? = vm.state?.tickets?.getOrNull(i)
    val current = tickets.getOrNull(pager.currentPage)

    // Premier ticket : il sort de l'imprimante dès que le logo s'efface.
    LaunchedEffect(vm.logoGone) {
        if (!vm.logoGone) {
            delay(1500)
            vm.logoGone = true
        } else if (!vm.printed) {
            vm.printed = true
            ticketAt(0)?.let { paper(it.id, false).print() }
        }
    }
    val darkIcons = panel == null && vm.printed
    LaunchedEffect(darkIcons) {
        (view.context as? Activity)?.window?.let {
            WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = darkIcons
            WindowCompat.getInsetsController(it, view).isAppearanceLightNavigationBars = darkIcons
        }
    }
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(4500)
            notice = null
        }
    }
    LaunchedEffect(pager.currentPage) {
        if (tools.open == Tool.ADD) tools.close()
        papers.values.forEach { it.openQty = null }
    }
    BackHandler(tools.open != null) { tools.close() }

    fun open(id: Long, rename: Boolean) {
        val p = paper(id, false)
        pager.requestScrollToPage((vm.state?.tickets?.size ?: 1) - 1)
        scope.launch {
            p.print(850)
            if (rename) p.renames++
        }
    }

    fun tear(ticket: Ticket) {
        val index = vm.state?.tickets?.indexOfFirst { it.id == ticket.id } ?: return
        val p = paper(ticket.id)
        if (index < 0 || p.rip.isRunning) return
        focus.clearFocus()
        tools.close()
        scope.launch {
            view.thud()
            p.rip.animateTo(1f, tween(760, easing = LinearEasing))
            vm.tear(ticket.id)
            papers.remove(ticket.id)
            ticketAt(index.coerceAtMost((vm.state?.tickets?.size ?: 1) - 1))?.let { next ->
                pager.requestScrollToPage(vm.state!!.tickets.indexOf(next))
                launch { paper(next.id).print(700) }
            }
            notice = Notice("Ticket déchiré", "Recoller") {
                vm.glueBack(index, ticket)
                pager.requestScrollToPage(index)
                scope.launch { paper(ticket.id, false).print(700) }
            }
        }
    }

    fun reprint(id: Long) {
        vm.uncheckAll(id)
        scope.launch { paper(id).print() }
    }

    Box(Modifier.fillMaxSize().widthIn(max = 600.dp)) {
            HorizontalPager(pager, pageSpacing = 18.dp, beyondViewportPageCount = 1, key = { ticketAt(it)?.id ?: -1L }) { i ->
                val ticket = tickets.getOrNull(i)
                if (ticket == null) {
                    NewTicketPage(
                        tickets.isNotEmpty(),
                        state.saved,
                        onBack = { scope.launch { pager.animateScrollToPage(i - 1) } },
                        onNew = { open(vm.newTicket(), true) },
                        onRedo = { view.tap(); open(vm.redo(it), false) },
                        onForget = { gone ->
                            val before = state.saved
                            vm.forget(gone.id)
                            notice = Notice("${gone.title} supprimé", "Annuler") { vm.restoreSaved(before) }
                        },
                    )
                } else {
                    val p = remember(ticket.id) { paper(ticket.id, vm.printed || i > 0) }
                    val isCurrent = i == pager.currentPage
                    val query = if (isCurrent && tools.open == Tool.SEARCH) tools.text else ""
                    val results = remember(query, tickets, state.byAisle) {
                        if (query.isBlank()) null else found(tickets, i, state.byAisle, query)
                    }
                    TicketPage(ticket, i, tickets.size, state.byAisle, p, TicketActions(
                        go = { scope.launch { pager.animateScrollToPage(it) } },
                        share = { tools.close(); focus.clearFocus(); panel = Panel.SHARE },
                        menu = { tools.close(); focus.clearFocus(); panel = Panel.MENU },
                        rename = { vm.rename(ticket.id, it) },
                        renameDone = { if (ticketAt(i)?.title?.isBlank() == true) vm.rename(ticket.id, vm.defaultTitle()) },
                        named = { if (ticket.items.isEmpty()) tools.show(Tool.ADD) },
                        add = { text ->
                            view.tap()
                            val ids = vm.add(ticket.id, text)
                            vm.state?.let { s ->
                                val updated = s.tickets.find { it.id == ticket.id } ?: return@let
                                scope.launch { p.printLines(updated, s.byAisle, ids) }
                            }
                        },
                        tear = { tear(ticket) },
                        reprint = { reprint(ticket.id) },
                        toggle = { view.tap(); vm.toggle(ticket.id, it.id) },
                        qty = { item, by -> view.tap(); vm.changeQty(ticket.id, item.id, by) },
                        remove = { item ->
                            val at = ticket.items.indexOfFirst { it.id == item.id }
                            p.openQty = null
                            vm.removeItem(ticket.id, item.id)
                            notice = Notice("${item.name} retiré", "Annuler") {
                                p.printing[item.id] = 0
                                vm.restoreItem(ticket.id, at, item)
                            }
                        },
                    ), tools, isCurrent, results)
                }
            }
    }

    var lastPanel by remember { mutableStateOf(Panel.MENU) }
    panel?.let { lastPanel = it }
    AnimatedVisibility(
        panel != null && current != null,
        enter = slideInVertically(tween(320)) { it },
        exit = slideOutVertically(tween(240)) { it },
    ) {
        val close = { panel = null }
        BackHandler(panel != null, close)
        val ticket = current ?: return@AnimatedVisibility
        when (lastPanel) {
            Panel.SHARE -> ShareScreen(ticket, state.byAisle, close) { notice = Notice(it) }
            Panel.MENU -> MenuScreen(
                close,
                state.byAisle,
                onSort = { view.tap(); vm.sortByAisle(it) },
                onRename = { close(); paper(ticket.id).renames++ },
                onSave = {
                    close()
                    notice = if (ticket.items.isEmpty()) Notice("Rien à enregistrer, le ticket est vide") else {
                        val before = state.saved
                        vm.save(ticket.id)
                        Notice("Enregistré dans Nouveau ticket", "Annuler") { vm.restoreSaved(before) }
                    }
                },
                onUncheck = { close(); reprint(ticket.id) },
                onTear = { close(); tear(ticket) },
            )
        }
    }
    Toast(notice, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))) { notice = null }
}

@Composable
private fun NewTicketPage(
    hasPrevious: Boolean,
    saved: List<Ticket>,
    onBack: () -> Unit,
    onNew: () -> Unit,
    onRedo: (Ticket) -> Unit,
    onForget: (Ticket) -> Unit,
) = PaperSheet(null) {
    Column {
        Box(Modifier.statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp).heightIn(min = 48.dp)) {
            if (hasPrevious) IconButton(Icons.previous, "Ticket précédent", onClick = onBack)
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = WindowInsets.navigationBars.asPaddingValues(),
            verticalArrangement = if (saved.isEmpty()) Arrangement.Center else Arrangement.Top,
        ) {
            item(key = "nouveau") {
                Column(
                    Modifier.padding(28.dp).fillMaxWidth().press(onClick = onNew).drawBehind {
                        val dash = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 7.dp.toPx()))
                        drawRoundRect(Ink, cornerRadius = CornerRadius(36.dp.toPx()), style = Stroke(3.dp.toPx(), pathEffect = dash))
                    }.padding(vertical = if (saved.isEmpty()) 48.dp else 26.dp),
                    Arrangement.spacedBy(18.dp),
                    Alignment.CenterHorizontally,
                ) {
                    Glyph(Icons.plus, Ink, size = 52.dp)
                    Label("NOUVEAU TICKET", type(22, FontWeight.ExtraBold))
                }
            }
            if (saved.isNotEmpty()) item(key = "titre") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    CutLine(Modifier.padding(bottom = 14.dp))
                    Label("TICKETS ENREGISTRÉS", type(14, FontWeight.ExtraBold), Modifier.padding(bottom = 4.dp).semantics { heading() })
                }
            }
            items(saved, { it.id }) { ticket ->
                Row(Modifier.animateItem().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).press { onRedo(ticket) }.heightIn(min = 64.dp).padding(vertical = 8.dp), Arrangement.Center) {
                        Label(ticket.title.uppercase(), type(19, FontWeight.SemiBold), maxLines = 1)
                        Label(ticket.items.joinToString(", ") { it.name }, type(14, color = Dim), maxLines = 1)
                    }
                    IconButton(Icons.bin, "Supprimer ${ticket.title}") { onForget(ticket) }
                }
            }
        }
    }
}

@Composable
private fun Toast(notice: Notice?, modifier: Modifier, dismiss: () -> Unit) {
    var last by remember { mutableStateOf(notice) }
    if (notice != null) last = notice
    AnimatedVisibility(notice != null, modifier, enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
        val n = last ?: return@AnimatedVisibility
        Row(
            Modifier.padding(12.dp).fillMaxWidth().background(Color.Black, Pill).border(2.5.dp, Paper, Pill).heightIn(min = 56.dp)
                .padding(start = 22.dp, end = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Label(n.text, type(15, color = Paper), Modifier.weight(1f).padding(vertical = 8.dp))
            if (n.action != null) Box(
                Modifier.press { n.run(); dismiss() }.heightIn(min = 48.dp).padding(horizontal = 10.dp),
                Alignment.Center,
            ) { Label(n.action, type(15, FontWeight.ExtraBold, MarkerLight)) }
        }
    }
}
