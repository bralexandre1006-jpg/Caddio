package fr.caddio.app.data

import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Tickets enregistrés dans files/tickets.json. L'écriture atomique évite un fichier à moitié écrit. */
class TicketStore(private val file: File) {
    private val atomic = AtomicFile(file)

    fun load(): CaddioState? {
        val text = try {
            atomic.readFully().decodeToString()
        } catch (_: java.io.FileNotFoundException) {
            return null
        }
        return try {
            decode(text)
        } catch (_: org.json.JSONException) {
            file.copyTo(File(file.path + ".illisible"), overwrite = true)
            null
        }
    }

    fun save(state: CaddioState) {
        val out = atomic.startWrite()
        try {
            out.write(encode(state).toByteArray())
            atomic.finishWrite(out)
        } catch (e: java.io.IOException) {
            atomic.failWrite(out)
            throw e
        }
    }

    companion object {
        fun encode(state: CaddioState): String = JSONObject()
            .put("version", 1)
            .put("nextId", state.nextId)
            .put("nextNumber", state.nextNumber)
            .put("byAisle", state.byAisle)
            .put("tickets", JSONArray(state.tickets.map(::encode)))
            .put("saved", JSONArray(state.saved.map(::encode)))
            .toString()

        private fun encode(t: Ticket): JSONObject = JSONObject()
            .put("id", t.id)
            .put("number", t.number)
            .put("title", t.title)
            .put("createdAt", t.createdAt)
            .put("items", JSONArray(t.items.map { i ->
                JSONObject().put("id", i.id).put("name", i.name).put("qty", i.qty).put("done", i.done)
            }))

        fun decode(text: String): CaddioState {
            val root = JSONObject(text)
            // Avant la 1.1, le tri était enregistré ticket par ticket.
            val sorted = root.getJSONArray("tickets").objects().map { it.optBoolean("byAisle", true) }
            return CaddioState(
                tickets = root.getJSONArray("tickets").objects().map(::ticket),
                nextId = root.getLong("nextId"),
                nextNumber = root.getInt("nextNumber"),
                byAisle = root.optBoolean("byAisle", sorted.isEmpty() || sorted.any { it }),
                saved = root.optJSONArray("saved")?.objects().orEmpty().map(::ticket),
            )
        }

        private fun ticket(t: JSONObject) = Ticket(
            id = t.getLong("id"),
            number = t.getInt("number"),
            title = t.getString("title"),
            createdAt = t.getLong("createdAt"),
            items = t.getJSONArray("items").objects().map { i ->
                Item(i.getLong("id"), i.getString("name"), i.getInt("qty"), i.getBoolean("done"))
            },
        )

        private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
    }
}
