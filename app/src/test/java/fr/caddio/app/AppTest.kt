package fr.caddio.app

import android.app.Application
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import fr.caddio.app.data.Item
import fr.caddio.app.data.Ticket
import fr.caddio.app.data.TicketStore
import fr.caddio.app.ui.CaddioApp
import fr.caddio.app.ui.ticketPicture
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Parcours complets sur un écran aux proportions d'un grand téléphone récent. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "fr-w393dp-h852dp-xhdpi")
class AppTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var vm: CaddioViewModel

    @Before
    fun start() {
        vm = CaddioViewModel(app)
        vm.logoGone = true
        rule.setContent { CaddioApp(vm) }
        rule.waitUntil(5000) { vm.state != null }
        rule.waitForIdle()
    }

    private fun shot(name: String) {
        // Les delay() ne comptent pas comme une activité à attendre : on avance l'horloge à la main.
        rule.mainClock.advanceTimeBy(2500)
        rule.waitForIdle()
        capture(name)
    }
    private fun capture(name: String) = rule.onRoot().captureRoboImage("build/captures/$name.png")
    private fun type(text: String) {
        if (rule.onAllNodesWithContentDescription("Ajouter des articles").fetchSemanticsNodes().isEmpty())
            tool("Ajouter").performClick()
        rule.onNodeWithContentDescription("Ajouter des articles").performTextInput(text)
        rule.onNodeWithContentDescription("Ajouter des articles").performImeAction()
        rule.waitForIdle()
    }
    /** Les tickets voisins, hors écran, ont les mêmes boutons. */
    private fun tool(name: String): SemanticsNodeInteraction {
        val all = rule.onAllNodesWithContentDescription(name)
        val width = rule.onAllNodes(isRoot())[0].fetchSemanticsNode().size.width
        val i = all.fetchSemanticsNodes().indexOfFirst { it.positionInRoot.x >= 0 && it.positionInRoot.x < width }
        return all[i]
    }

    /** La photo se dessine sur un autre fil. */
    private fun picture() {
        rule.waitForIdle()
        rule.waitUntil(5000) { rule.onAllNodesWithContentDescription("Photo du ticket", substring = true).fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(700)
    }
    private fun row(name: String) = rule.onNode(isToggleable() and hasText(name))
    private val items get() = vm.state!!.tickets.first().items

    @Test
    fun `du ticket vierge au tampon puis à la corbeille`() {
        shot("1-vierge")
        type("2 lait, tomates, éponges, 3 pâtes")
        assertEquals(listOf("Lait", "Tomates", "Éponges", "Pâtes"), items.map { it.name })
        shot("2-rayons")

        tool("Options").performClick()
        shot("11-options")
        rule.onNodeWithText("Sans tri").performClick()
        rule.onNodeWithContentDescription("Fermer").performClick()
        rule.waitForIdle()
        assertFalse(vm.state!!.byAisle)
        row("TOMATES").performClick()
        row("TOMATES").assertIsOn()
        rule.onNodeWithContentDescription("Quantité 3 pour Pâtes, modifier").performClick()
        rule.onNodeWithContentDescription("Plus").performClick()
        assertEquals(4, items.last().qty)
        shot("3-sans-tri")

        listOf("LAIT", "ÉPONGES", "PÂTES").forEach { row(it).performClick() }
        rule.mainClock.advanceTimeBy(3000)
        rule.waitForIdle()
        rule.onNodeWithText("C’EST BON").assertIsDisplayed()
        shot("4-tampon")

        rule.onNodeWithText("Réimprimer").performClick()
        rule.waitForIdle()
        row("LAIT").assertIsOff()

        tool("Options").performClick()
        rule.onNodeWithText("Déchirer le ticket").performClick()
        rule.waitForIdle()
        assertTrue(vm.state!!.tickets.isEmpty())
        shot("5-dechire")
        rule.onNodeWithText("Recoller").performClick()
        rule.waitForIdle()
        assertEquals(4, items.size)
    }

    @Test
    fun `supprimer puis annuler remet l'article à sa place`() {
        type("lait, pain, café")
        rule.onNodeWithContentDescription("Quantité 1 pour Pain, modifier").performClick()
        rule.onNodeWithContentDescription("Supprimer Pain").performClick()
        rule.waitForIdle()
        assertEquals(listOf("Lait", "Café"), items.map { it.name })
        rule.onNodeWithText("Annuler").performClick()
        rule.waitForIdle()
        assertEquals(listOf("Lait", "Pain", "Café"), items.map { it.name })
        row("PAIN").assertIsDisplayed()
    }

    @Test
    fun `partager envoie une photo du ticket`() {
        type("2 lait, tomates, baguette, fromage de chèvre du marché très long, 12 œufs")
        shot("6-nom-long")
        row("TOMATES").performClick()
        tool("Partager").performClick()
        picture()
        shot("7-partage")
        rule.onNodeWithText("Tout le ticket").performClick()
        picture()
        shot("7b-tout")
        rule.onNodeWithText("Ajouter un QR code").performClick()
        picture()
        shot("8-qr")
        rule.onNodeWithText("Envoyer la photo").performClick()
        var chooser: Intent? = null
        rule.waitUntil(5000) { shadowOf(app).nextStartedActivity?.also { chooser = it } != null }
        @Suppress("DEPRECATION")
        val sent = chooser!!.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals("image/png", sent.type)
        assertNull(sent.getStringExtra(Intent.EXTRA_TEXT))
        @Suppress("DEPRECATION")
        val uri = sent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)!!
        val png = app.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        File("build/captures/photo-envoyee.png").writeBytes(png)
        assertEquals(1082, BitmapFactory.decodeByteArray(png, 0, png.size).width)
    }

    @Test
    fun `la ligne d'ajout se ferme après chaque ajout`() {
        val field = { rule.onAllNodesWithContentDescription("Ajouter des articles") }
        type("lait")
        rule.waitForIdle()
        field().assertCountEquals(0)
        tool("Ajouter").performClick()
        rule.waitForIdle()
        field().assertCountEquals(1)
        rule.onNodeWithText("PAIN").performClick()
        rule.waitForIdle()
        field().assertCountEquals(0)
        assertEquals(listOf("Lait", "Pain"), vm.state!!.tickets.single().items.map { it.name })
    }

    @Test
    fun `un ticket enregistré se refait décoché`() {
        type("2 lait, pain")
        row("PAIN").performClick()
        repeat(2) {
            tool("Options").performClick()
            rule.onNodeWithText("Enregistrer pour le refaire").performClick()
            rule.waitForIdle()
        }
        assertEquals("un seul par nom", 1, vm.state!!.saved.size)
        shot("13-enregistre")
        tool("Ticket suivant").performClick()
        shot("14-tickets-enregistres")
        rule.onNodeWithText("Lait, Pain").performClick()
        rule.waitForIdle()
        val (first, second) = vm.state!!.tickets
        assertEquals("Mes courses", second.title)
        assertEquals(listOf("Lait" to 2, "Pain" to 1), second.items.map { it.name to it.qty })
        assertTrue(second.items.none { it.done } && first.items.last().done)
        val ids = vm.state!!.run { (tickets + saved).flatMap { t -> t.items.map { it.id } + t.id } }
        assertTrue("$ids", second.items.none { it.id in first.items.map { i -> i.id } } && ids.all { it < vm.state!!.nextId })
        shot("15-refait")

        tool("Ticket suivant").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Supprimer Mes courses").performClick()
        rule.waitForIdle()
        assertTrue(vm.state!!.saved.isEmpty())
        rule.onNodeWithText("Annuler").performClick()
        rule.waitForIdle()
        assertEquals(1, vm.state!!.saved.size)
    }

    @Test
    fun `le curseur du titre part quand on a fini`() {
        type("lait")
        val title = rule.onNodeWithContentDescription("Nom de la liste")
        fun edit() {
            title.performClick()
            rule.waitForIdle()
            title.assertIsFocused()
        }
        edit()
        title.performImeAction()
        rule.waitForIdle()
        title.assertIsNotFocused()

        edit()
        title.performClick()
        rule.waitForIdle()
        title.assertIsFocused()
        row("LAIT").performClick()
        rule.waitForIdle()
        title.assertIsNotFocused()
        row("LAIT").assertIsOn()

        edit()
        keyboard(600)
        title.assertIsFocused()
        keyboard(0)
        title.assertIsNotFocused()
    }

    /** Annonce à l'app la hauteur du clavier, comme le ferait Android. */
    private fun keyboard(height: Int) {
        rule.runOnUiThread {
            val insets = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height)).build()
            ViewCompat.dispatchApplyWindowInsets(rule.activity.findViewById(android.R.id.content), insets)
        }
        rule.waitForIdle()
    }

    @Test
    fun `la recherche filtre ce ticket et regarde les autres`() {
        type("lait, pain, tomates")
        vm.add(vm.newTicket(), "lait de coco, chips")
        rule.waitForIdle()
        tool("Rechercher").performClick()
        rule.onNodeWithContentDescription("Chercher un article").performTextInput("LAI")
        rule.waitForIdle()
        shot("12-recherche")
        row("LAIT").assertIsDisplayed()
        rule.onAllNodes(isToggleable() and hasText("PAIN")).assertCountEquals(0)
        rule.onNodeWithText("Lait de coco").assertIsDisplayed().performClick()
        rule.waitForIdle()
        row("LAIT DE COCO").assertIsDisplayed()
        rule.onNodeWithContentDescription("Chercher un article").performTextInput("zzz")
        rule.waitForIdle()
        rule.onNodeWithText("RIEN TROUVÉ").assertIsDisplayed()
    }

    @Test
    fun `une très longue liste tient dans la photo`() {
        val long = Ticket(9, 9, "Mariage", 0, List(400) { Item(it + 10L, "Article numéro $it", 1 + it % 9, it % 3 == 0) })
        val image = ticketPicture(app, long, byAisle = false, onlyLeft = false, qr = null)
        assertTrue("${image.width}x${image.height}", image.height in 11_900..12_001)
    }

    @Test
    fun `un second ticket se crée et tout est enregistré`() {
        type("lait")
        rule.onNodeWithContentDescription("Ticket suivant").performClick()
        rule.waitForIdle()
        shot("9-nouveau")
        rule.onNodeWithText("NOUVEAU TICKET").performClick()
        rule.waitForIdle()
        assertEquals(2, vm.state!!.tickets.size)
        type("chips")
        assertEquals("Chips", vm.state!!.tickets[1].items.single().name)
        rule.onAllNodes(isToggleable() and hasText("CHIPS")).assertCountEquals(1)
        shot("10-second")
        val file = TicketStore(File(app.filesDir, "tickets.json"))
        rule.waitUntil(5000) { file.load() == vm.state }
    }
}
