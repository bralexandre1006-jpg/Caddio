package fr.caddio.app

import android.app.Application
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import fr.caddio.app.data.TicketStore
import fr.caddio.app.ui.CaddioApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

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
        rule.onNodeWithContentDescription("Ajouter des articles").performTextInput(text)
        rule.onNodeWithContentDescription("Ajouter des articles").performImeAction()
        rule.waitForIdle()
    }
    private fun row(name: String) = rule.onNode(isToggleable() and hasText(name))
    private val items get() = vm.state!!.tickets.first().items

    @Test
    fun `du ticket vierge au tampon puis à la corbeille`() {
        shot("1-vierge")
        type("2 lait, tomates, éponges, 3 pâtes")
        assertEquals(listOf("Lait", "Tomates", "Éponges", "Pâtes"), items.map { it.name })
        shot("2-rayons")

        rule.onNodeWithText("SANS TRI").performClick()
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

        rule.onNodeWithContentDescription("Options").performClick()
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
    fun `partager envoie le texte à Android`() {
        type("2 lait, tomates, baguette, fromage de chèvre du marché très long, 12 œufs")
        shot("6-nom-long")
        row("TOMATES").performClick()
        rule.onNodeWithContentDescription("Partager").performClick()
        rule.waitForIdle()
        shot("7-partage")
        rule.onNodeWithText("QR code").performClick()
        rule.waitForIdle()
        Thread.sleep(300)
        rule.waitForIdle()
        shot("8-qr")
        rule.onNodeWithText("Envoyer (WhatsApp, SMS)").performClick()
        rule.waitForIdle()
        val chooser = shadowOf(app).nextStartedActivity
        @Suppress("DEPRECATION")
        val sent = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!.getStringExtra(Intent.EXTRA_TEXT)!!
        assertTrue(sent, sent.contains("[ ] Lait ×2") && "Tomates" !in sent)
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
