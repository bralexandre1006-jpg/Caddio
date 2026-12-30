package fr.caddio.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.caddio.app.data.Aisle
import fr.caddio.app.data.CaddioState
import fr.caddio.app.data.Item
import fr.caddio.app.data.Ticket
import fr.caddio.app.data.TicketStore
import fr.caddio.app.data.parseItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DataTest {
    @Test
    fun `la saisie est découpée avec ses quantités`() {
        assertEquals(
            listOf("Lait" to 2, "Beurre" to 1, "Œufs" to 12, "Pâtes" to 3),
            parseItems("2 lait, beurre ,, 12 œufs; 3x pâtes"),
        )
        assertEquals(listOf("7up" to 1, "Xérès" to 2), parseItems("7up, 2 xérès"))
        assertEquals(emptyList<Pair<String, Int>>(), parseItems(" , "))
        assertEquals(listOf("Eau" to 1), parseItems("0 eau"))
    }

    @Test
    fun `chaque article trouve son rayon`() {
        val expected = mapOf(
            "Tomates" to Aisle.FRUITS, "Laitue" to Aisle.FRUITS, "Raisin" to Aisle.FRUITS, "Kiwi" to Aisle.FRUITS,
            "Jus d'orange" to Aisle.BOISSONS, "Bières blondes" to Aisle.BOISSONS, "Vin rouge" to Aisle.BOISSONS,
            "Lait demi-écrémé" to Aisle.FRAIS, "Œufs" to Aisle.FRAIS, "Yaourt aux fraises" to Aisle.FRAIS,
            "Pain au lait" to Aisle.BOULANGERIE, "Éponges" to Aisle.MAISON, "Crème solaire" to Aisle.MAISON,
            "Sauce tomate" to Aisle.EPICERIE, "Gâteau" to Aisle.EPICERIE, "Pâtes" to Aisle.EPICERIE,
        )
        assertEquals(expected, expected.keys.associateWith { Aisle.of(it) })
    }

    @Test
    fun `les tickets survivent à l'enregistrement`() {
        val dir = File.createTempFile("caddio", "").apply { delete(); mkdirs() }
        val file = File(dir, "tickets.json")
        val store = TicketStore(file)
        assertNull(store.load())
        val state = CaddioState(
            listOf(Ticket(1, 42, "Apéro « samedi »", 123L, listOf(Item(2, "Œufs", 12, true), Item(3, "Pain")))), 4, 43, false,
            listOf(Ticket(9, 40, "Semaine", 1L, listOf(Item(10, "Riz", 2)))),
        )
        store.save(state)
        assertEquals(state, store.load())
        file.writeText("{cassé")
        assertNull(store.load())
        assertTrue(File(dir, "tickets.json.illisible").exists())
    }

    @Test
    fun `les données de la version 1_0 restent lisibles`() {
        val old = """{"version":1,"nextId":3,"nextNumber":2,"tickets":[{"id":1,"number":1,"title":"Mes courses","createdAt":5,"byAisle":false,"items":[{"id":2,"name":"Lait","qty":2,"done":true}]}]}"""
        assertEquals(CaddioState(listOf(Ticket(1, 1, "Mes courses", 5, listOf(Item(2, "Lait", 2, true)))), 3, 2, false), TicketStore.decode(old))
    }

    @Test
    fun `le texte partagé suit le tri`() {
        val t = Ticket(1, 1, "Courses", 0, listOf(Item(1, "Pâtes", 2), Item(2, "Tomates", 6, true), Item(3, "Lait")))
        assertEquals("Courses\n[x] Tomates ×6\n[ ] Lait\n[ ] Pâtes ×2", t.asText(byAisle = true, onlyLeft = false))
        assertEquals("Courses\n[ ] Pâtes ×2\n[ ] Lait", t.asText(byAisle = false, onlyLeft = true))
    }
}
