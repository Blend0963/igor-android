package work.igor.telephone.page205

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import android.view.MotionEvent
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.Snapshot
import app.cash.paparazzi.SnapshotHandler
import java.awt.image.BufferedImage
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Card
import work.igor.commun.disposition.AppareilAjout
import work.igor.commun.disposition.Brouillon
import work.igor.commun.disposition.CommandePlacee
import work.igor.commun.disposition.Disposition
import work.igor.commun.disposition.EcranModifiable
import work.igor.commun.disposition.NouvelAppareil
import work.igor.commun.disposition.PieceAjout
import work.igor.commun.disposition.SuiteDisposition
import work.igor.telephone.Maquette
import work.igor.telephone.Pliant
import work.igor.theme.LocalFondPose
import work.igor.theme.SocleIgor

/** « Modifier » (croquis 249) sur la maison inventée. */
internal object DispositionEssai {
    private val tuiles = Maquette.board.view("commandes")!!.cartes().filterIsInstance<Card.Tiles>().flatMap { it.tiles }.filter { it.entity != null }
    val telephone = Disposition(
        "v1", "commandes",
        tuiles.mapIndexed { i, t -> CommandePlacee("0.$i", t.entity, t.name, if (i < 5) "Salon" else if (i < 8) "Chambre" else null) },
        listOf(
            PieceAjout("Salon", true, listOf(AppareilAjout("light.lampadaire", "Lampadaire"), AppareilAjout("vacuum.aspi", "Aspirateur"), AppareilAjout(tuiles[0].entity!!, tuiles[0].name ?: "Lampe"), AppareilAjout("switch.cachee", "Prise cachée", discret = true))),
            PieceAjout("Chambre", true, listOf(AppareilAjout("light.chevet", "Chevet"))),
        ),
        listOf(NouvelAppareil("cover.store", "Store du bureau", MaisonEssai.env.now().toInstant().toEpochMilli() - 86_400_000, null)),
        listOf(EcranModifiable("igor-tablette", "maison", "Tablette", true, 12), EcranModifiable("igor-telephone", "commandes", "Téléphone", false, tuiles.size)),
    )
    val connues = tuiles.associateBy { it.entity!! }
    val sans = object : SourceDisposition {
        override suspend fun lis(tableau: String, vue: String?): Disposition? = null
        override suspend fun enregistre(tableau: String, b: Brouillon): SuiteDisposition = SuiteDisposition.Faite(emptyList())
    }
    fun etat() = EtatDisposition("igor-telephone", "commandes", mapOf("igor-telephone" to telephone))

    @Composable fun Vue(e: EtatDisposition, source: SourceDisposition = sans, onFini: () -> Unit = {}) = SocleIgor {
        val l = remember { LueurSocle(LueurMaison.lis(MaisonEssai.env.states.values, true).de(work.igor.commun.ecran.RolePage.MAISON)) }
        Box(Modifier.fillMaxSize().fondSocle(l)) { CompositionLocalProvider(LocalFondPose provides true) {
            BoxWithConstraints { AuxMesures(maxWidth, maxHeight) { EcranDisposition(e, PlaceDisposition("igor-telephone", source), connues, MaisonEssai.env, onFini) } }
        } }
    }
    @Composable fun Maison() = MaisonEssai.Avec(SortiesTelephone(reglages = {}, disposition = PlaceDisposition("igor-telephone", sans)))
}

class DispositionShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.EXTERIEUR))
    @Test fun maison() = paparazzi.snapshot { DispositionEssai.Maison() }
    @Test fun modifier() = paparazzi.snapshot { DispositionEssai.Vue(remember { DispositionEssai.etat() }) }
    @Test fun tenue() = paparazzi.snapshot { DispositionEssai.Vue(remember { DispositionEssai.etat().apply { fais { retire("0.1") }; tenue = "0.3" } }) }
    @Test fun ajouter() = paparazzi.snapshot { DispositionEssai.Vue(remember { DispositionEssai.etat().apply { fais { ajoute("light.lampadaire", "Lampadaire", "Salon") }; ajout = "Salon" } }) }
    @Test fun rechercher() = paparazzi.snapshot { DispositionEssai.Vue(remember { DispositionEssai.etat().apply { ajout = "Salon"; mot = "cachee" } }) }
    @Test fun pieces() = paparazzi.snapshot { DispositionEssai.Vue(remember { DispositionEssai.etat().apply { ajout = "Salon"; choix = true } }) }
}

class DispositionDeplieShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.DEPLIE))
    @Test fun modifierDeplie() = paparazzi.snapshot { DispositionEssai.Vue(remember { DispositionEssai.etat() }) }
}

/** Les gestes, avec de vrais touchers. */
class DispositionGestesTest {
    private class Rien : SnapshotHandler {
        override fun newFrameHandler(snapshot: Snapshot, frameCount: Int, fps: Int) = object : SnapshotHandler.FrameHandler { override fun handle(image: BufferedImage) {}; override fun close() {} }
        override fun close() {}
    }
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.EXTERIEUR, snapshotHandler = Rien())
    private var fini = false; private val envois = mutableListOf<Pair<String, Brouillon>>()
    private var suite: SuiteDisposition = SuiteDisposition.Faite(emptyList())
    private val source = object : SourceDisposition {
        override suspend fun lis(tableau: String, vue: String?) = DispositionEssai.telephone.copy(version = "v2")
        override suspend fun enregistre(tableau: String, b: Brouillon): SuiteDisposition { envois += tableau to b; return suite }
    }

    private fun joue(e: EtatDisposition, de: Pair<Float, Float>, a: Pair<Float, Float> = de, tenu: Long = 30) {
        val vue = ComposeView(paparazzi.context)
        vue.setContent {
            DispositionEssai.Vue(e, source) { fini = true }
            LaunchedEffect(Unit) {
                var t = 1000L
                fun touche(action: Int, x: Float, y: Float, plus: Long = 16) { t += plus; val m = MotionEvent.obtain(1000L, t, action, x * vue.width, y * vue.height, 0); vue.dispatchTouchEvent(m); m.recycle() }
                delay(100); touche(MotionEvent.ACTION_DOWN, de.first, de.second)
                delay(tenu)
                if (de != a) for (i in 1..8) { delay(20); touche(MotionEvent.ACTION_MOVE, de.first + (a.first - de.first) * i / 8, de.second + (a.second - de.second) * i / 8, if (i == 1) tenu else 20) }
                delay(20); touche(MotionEvent.ACTION_UP, a.first, a.second)
            }
        }
        paparazzi.gif(vue, "geste", start = 0, end = 700 + tenu, fps = 20)
    }
    private val ordre = DispositionEssai.telephone.commandes.map { it.id }

    @Test fun `tenue puis glissee, la commande change de place`() {
        val e = DispositionEssai.etat(); joue(e, PREMIERE, TROISIEME, tenu = 700)
        assertEquals(listOf("0.1", "0.2", "0.0"), e.b!!.ordre.take(3).map { it.id }); assertEquals(ordre.drop(3), e.b!!.ordre.drop(3).map { it.id }); assertNull(e.tenue)
    }
    @Test fun `un glisse rapide fait defiler, rien ne change`() { val e = DispositionEssai.etat(); joue(e, TROISIEME, .8f to .1f); assertFalse(e.change) }
    @Test fun `toucher une commande ne la commande ni ne la change`() { val e = DispositionEssai.etat(); joue(e, PREMIERE); assertFalse(e.change); assertFalse(fini) }
    @Test fun `terminer sans rien changer n'envoie rien`() { joue(DispositionEssai.etat(), TERMINER); assertTrue(fini); assertTrue(envois.isEmpty()) }
    @Test fun `terminer enregistre et ferme`() {
        val e = DispositionEssai.etat().apply { fais { retire("0.1") } }; joue(e, TERMINER)
        assertEquals(listOf("igor-telephone"), envois.map { it.first }); assertEquals(ordre - "0.1", envois[0].second.ordre.map { it.id }); assertTrue(fini)
    }
    @Test fun `modifiee ailleurs, on reste et la version actuelle revient`() {
        suite = SuiteDisposition.Changee; val e = DispositionEssai.etat().apply { fais { retire("0.1") } }; joue(e, TERMINER)
        assertFalse(fini); assertEquals("v2", e.b!!.source.version); assertFalse(e.change)
    }
    @Test fun `la tablette d'abord, puis elle se relira`() {
        val e = EtatDisposition("igor-telephone", "commandes", mapOf("igor-telephone" to DispositionEssai.telephone, "igor-tablette" to DispositionEssai.telephone.copy(vue = "maison")))
        e.ecran = "igor-tablette"; e.fais { retire("0.2") }; e.ecran = "igor-telephone"; e.fais { retire("0.1") }; joue(e, TERMINER)
        assertEquals(listOf("igor-tablette", "igor-telephone"), envois.map { it.first }); assertFalse("igor-tablette" in e.copies); assertTrue(fini)
    }
    private companion object { val PREMIERE = .2f to .31f; val TROISIEME = .8f to .31f; val TERMINER = .85f to .08f }
}
