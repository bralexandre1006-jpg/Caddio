package fr.caddio.app.data

import java.text.Normalizer

enum class Aisle(val label: String) {
    FRUITS("Fruits et légumes"),
    BOULANGERIE("Boulangerie"),
    FRAIS("Frais"),
    BOISSONS("Boissons"),
    MAISON("Hygiène et maison"),
    EPICERIE("Épicerie");

    companion object {
        // L'ordre compte : « jus d'orange » doit tomber dans les boissons avant les fruits.
        private val rules = listOf(
            MAISON to "\\b(eponges?|lessive|vaisselle|savons?|shampo\\w*|gel douche|dentifrice|brosses?|papier|essuie|sacs?|pansements?|doliprane|creme solaire|deodorant|mouchoirs?|piles?|javel|ampoules?|litiere|couches?|cotons?|rasoirs?)\\b",
            EPICERIE to "\\b(compotes?|confitures?|sauces?|soupes?|chips|cacahuetes?|vinaigre|bouillons?|moutarde|mayonnaise|ketchup|chocolat|biscuits?|cereales?|farine|sucre)\\b",
            BOISSONS to "\\b(eaux?|jus|sodas?|coca|bieres?|vins?|sirops?|limonades?|the glace|champagne)\\b",
            BOULANGERIE to "\\b(pains?|baguettes?|brioches?|croissants?)\\b",
            FRAIS to "\\b(laits?|oeufs?|beurre|yaourts?|fromages?|cremes?|jambons?|poulets?|dindes?|viandes?|steaks?|boeuf|porc|saucisses?|saucissons?|poissons?|saumons?|thon frais|lardons?|mozza\\w*|comte|emmental|gruyere|feta|houmous|tofu|glaces?)\\b",
            FRUITS to "\\b(tomates?|bananes?|kiwis?|ananas|melons?|pasteques?|mangues?|peches?|cerises?|patates?|pommes?|poires?|poireaux?|brocolis?|haricots?|radis|citrons?|clementines?|salades?|laitues?|carottes?|oignons?|echalotes?|ail|avocats?|courgettes?|aubergines?|concombres?|poivrons?|fraises?|framboises?|raisins?|oranges?|champignons?|epinards?|choux?|legumes?|fruits?|persil|basilic|menthe|coriandre)\\b",
        ).map { (aisle, words) -> aisle to Regex(words) }

        fun of(name: String): Aisle {
            val key = name.normalized()
            return rules.firstOrNull { it.second.containsMatchIn(key) }?.first ?: EPICERIE
        }
    }
}

data class Item(
    val id: Long,
    val name: String,
    val qty: Int = 1,
    val done: Boolean = false,
) {
    val aisle: Aisle = Aisle.of(name)
}

data class Ticket(
    val id: Long,
    val number: Int,
    val title: String,
    val createdAt: Long,
    val items: List<Item> = emptyList(),
) {
    val left: Int get() = items.count { !it.done }
    val complete: Boolean get() = items.isNotEmpty() && left == 0

    fun pick(byAisle: Boolean, onlyLeft: Boolean): List<Item> =
        items.filter { !onlyLeft || !it.done }.let { l -> if (byAisle) l.sortedBy { it.aisle } else l }

    fun asText(byAisle: Boolean, onlyLeft: Boolean): String {
        val lines = pick(byAisle, onlyLeft).map {
            (if (it.done) "[x] " else "[ ] ") + it.name + if (it.qty > 1) " ×${it.qty}" else ""
        }
        return title + "\n" + lines.ifEmpty { listOf("Rien à prendre") }.joinToString("\n")
    }
}

data class CaddioState(
    val tickets: List<Ticket>,
    val nextId: Long = 1,
    val nextNumber: Int = 1,
    val byAisle: Boolean = true,
    /** Tickets mis de côté pour être réimprimés, un seul par nom. */
    val saved: List<Ticket> = emptyList(),
)

private val accents = Regex("\\p{Mn}+")
private val quantity = Regex("^(\\d{1,2})(?:\\s*[x×]\\s+|\\s+)(\\S.*)$", RegexOption.IGNORE_CASE)

fun String.normalized(): String =
    Normalizer.normalize(trim().lowercase().replace("œ", "oe"), Normalizer.Form.NFD).replace(accents, "")

/** « 2 lait, beurre » donne [(Lait, 2), (Beurre, 1)]. */
fun parseItems(text: String): List<Pair<String, Int>> = text.split(',', '\n', ';').mapNotNull { part ->
    val raw = part.trim()
    val match = quantity.find(raw)
    val name = (match?.groupValues?.get(2) ?: raw).trim()
    if (name.isEmpty()) null
    else name.replaceFirstChar { it.uppercase() } to (match?.groupValues?.get(1)?.toInt() ?: 1).coerceIn(1, 99)
}
