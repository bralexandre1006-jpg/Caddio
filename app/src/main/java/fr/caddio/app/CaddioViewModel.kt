package fr.caddio.app

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.caddio.app.data.CaddioState
import fr.caddio.app.data.Item
import fr.caddio.app.data.Ticket
import fr.caddio.app.data.TicketStore
import fr.caddio.app.data.normalized
import fr.caddio.app.data.parseItems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class CaddioViewModel(app: Application) : AndroidViewModel(app) {
    private val store = TicketStore(File(app.filesDir, "tickets.json"))

    var state by mutableStateOf<CaddioState?>(null)
        private set

    /** Le logo de démarrage s'est effacé. */
    var logoGone by mutableStateOf(false)

    /** Le premier ticket est sorti, ou en train de sortir, de l'imprimante. */
    var printed by mutableStateOf(false)

    init {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { store.load() }
            state = loaded ?: CaddioState(emptyList()).withNew("Mes courses")
            snapshotFlow { state }.filterNotNull().drop(if (loaded == null) 0 else 1).conflate().collect { s ->
                withContext(Dispatchers.IO) {
                    try {
                        store.save(s)
                    } catch (e: IOException) {
                        Log.e("Caddio", "Enregistrement impossible", e)
                    }
                }
            }
        }
    }

    private fun CaddioState.withNew(title: String) = copy(
        tickets = tickets + Ticket(nextId, nextNumber, title, System.currentTimeMillis()),
        nextId = nextId + 1,
        nextNumber = nextNumber + 1,
    )

    private fun edit(id: Long, change: (Ticket) -> Ticket) {
        state = state?.let { s -> s.copy(tickets = s.tickets.map { if (it.id == id) change(it) else it }) }
    }

    private fun editItem(ticket: Long, item: Long, change: (Item) -> Item) =
        edit(ticket) { t -> t.copy(items = t.items.map { if (it.id == item) change(it) else it }) }

    fun newTicket(): Long {
        val s = state ?: return -1
        state = s.withNew(defaultTitle())
        return s.nextId
    }

    /** Met une copie décochée de côté. Elle remplace celle du même nom. */
    fun save(ticketId: Long) {
        val s = state ?: return
        val copy = s.tickets.find { it.id == ticketId }?.let { t ->
            t.copy(id = s.nextId, items = t.items.map { it.copy(done = false) })
        } ?: return
        val at = s.saved.indexOfFirst { it.title.normalized() == copy.title.normalized() }
        state = s.copy(
            saved = if (at < 0) s.saved + copy else s.saved.toMutableList().apply { set(at, copy) },
            nextId = s.nextId + 1,
        )
    }

    fun restoreSaved(saved: List<Ticket>) {
        state = state?.copy(saved = saved)
    }

    fun forget(savedId: Long) {
        state = state?.let { s -> s.copy(saved = s.saved.filter { it.id != savedId }) }
    }

    /** Imprime un nouveau ticket à partir d'un ticket mis de côté. */
    fun redo(saved: Ticket): Long {
        val s = state ?: return -1
        val items = saved.items.mapIndexed { i, item -> item.copy(id = s.nextId + 1 + i) }
        val fresh = s.withNew(saved.title)
        state = fresh.copy(
            tickets = fresh.tickets.dropLast(1) + fresh.tickets.last().copy(items = items),
            nextId = fresh.nextId + items.size,
        )
        return s.nextId
    }

    /** Ajoute le texte tapé et renvoie les articles touchés. Un article déjà présent voit sa quantité monter. */
    fun add(ticketId: Long, text: String): List<Long> {
        val s = state ?: return emptyList()
        val ticket = s.tickets.find { it.id == ticketId } ?: return emptyList()
        var next = s.nextId
        val items = ticket.items.toMutableList()
        val touched = parseItems(text).map { (name, qty) ->
            val at = items.indexOfFirst { it.name.normalized() == name.normalized() }
            if (at >= 0) {
                val old = items[at]
                items[at] = old.copy(qty = if (old.done) qty else (old.qty + qty).coerceAtMost(99), done = false)
                old.id
            } else {
                items += Item(next, name, qty)
                next++
            }
        }
        state = s.copy(
            tickets = s.tickets.map { if (it.id == ticketId) it.copy(items = items) else it },
            nextId = next,
        )
        return touched.distinct()
    }

    fun toggle(ticket: Long, item: Long) = editItem(ticket, item) { it.copy(done = !it.done) }
    fun changeQty(ticket: Long, item: Long, by: Int) = editItem(ticket, item) { it.copy(qty = (it.qty + by).coerceIn(1, 99)) }
    fun removeItem(ticket: Long, item: Long) = edit(ticket) { t -> t.copy(items = t.items.filter { it.id != item }) }
    fun restoreItem(ticket: Long, index: Int, item: Item) =
        edit(ticket) { t -> t.copy(items = t.items.toMutableList().apply { add(index.coerceIn(0, size), item) }) }

    fun rename(ticket: Long, title: String) = edit(ticket) { it.copy(title = title) }

    fun sortByAisle(on: Boolean) {
        state = state?.copy(byAisle = on)
    }

    fun uncheckAll(ticket: Long) = edit(ticket) { t -> t.copy(items = t.items.map { it.copy(done = false) }) }

    fun tear(ticket: Long) {
        state = state?.let { s -> s.copy(tickets = s.tickets.filter { it.id != ticket }) }
    }

    fun glueBack(index: Int, ticket: Ticket) {
        state = state?.let { s ->
            s.copy(tickets = s.tickets.toMutableList().apply { add(index.coerceIn(0, size), ticket) })
        }
    }

    fun defaultTitle(): String = "Liste du " + LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM"))
}
