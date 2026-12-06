package work.igor.clavier

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.clavier.noyau.Dispositions
import work.igor.clavier.noyau.EtatDictee
import work.igor.clavier.noyau.EtatFrappe
import work.igor.clavier.noyau.Gabarit
import work.igor.clavier.noyau.PageClavier
import work.igor.clavier.noyau.Posture
import work.igor.clavier.noyau.ReglagesClavier
import work.igor.clavier.noyau.Saisie
import work.igor.clavier.noyau.Securite
import work.igor.clavier.ui.Clavier
import work.igor.clavier.ui.VueClavier

/*
 * Les captures du clavier d'Igor (croquis 73), aux deux gabarits de l'autoradio (1024 × 600 et 1280 × 720) et au
 * téléphone / Pixel Fold. Chaque capture relève aussi les cibles tactiles de l'écran dessiné (pour s'assurer qu'il
 * tient debout : des touches, et toujours le repli vers le clavier système). Aucun réseau, aucun matériel.
 */
abstract class CapturesClavier(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config, maxPercentDifference = 0.1)

    protected fun capture(vue: VueClavier): List<String> {
        var cibles = emptyList<String>()
        paparazzi.snapshot {
            val racine = LocalView.current
            Box(Modifier.fillMaxSize().onGloballyPositioned { cibles = cibles(racine as RootForTest) }) { Clavier(vue) }
        }
        return cibles
    }

    private fun cibles(racine: RootForTest): List<String> {
        val noms = ArrayList<String>()
        for (n in racine.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)) {
            val clic = n.config.getOrNull(SemanticsActions.OnClick) ?: continue
            noms += clic.label ?: ""
        }
        return noms
    }

    // ── Les états de la planche 2 ──
    @Test fun lettres() { val c = capture(Jeu.lettres()); assertTrue(c.contains("a") && c.contains("Espace")) }
    @Test fun majuscule() { capture(Jeu.lettres().copy(frappe = EtatFrappe(majuscule = true, verrou = true))) }
    @Test fun accents() { capture(Jeu.lettres().copy(frappe = EtatFrappe(page = PageClavier.Accents))) }
    @Test fun chiffres() { capture(Jeu.lettres().copy(frappe = EtatFrappe(page = PageClavier.Chiffres))) }
    @Test fun suggestionsEtEmojis() { capture(Jeu.lettres().copy(mots = listOf("café", "cafés", "cafétéria"), emojis = listOf("☕"))) }
    @Test fun suggestionsIgorChampVide() {
        capture(Jeu.lettres(igor = true).copy(suggestionsIgor = listOf(
            work.igor.clavier.ipc.SuggestionIgor("Maison"), work.igor.clavier.ipc.SuggestionIgor("Travail"), work.igor.clavier.ipc.SuggestionIgor("Boulangerie"))))
    }
    @Test fun dicteeEcoute() { val c = capture(Jeu.lettres(igor = true).copy(dictee = EtatDictee.Ecoute)); assertTrue(c.contains("Revenir au clavier du système")) }
    @Test fun dicteeProvisoire() { capture(Jeu.lettres(igor = true).copy(dictee = EtatDictee.Provisoire("emmène-moi à la gare"))) }
    @Test fun enRoulant() { val c = capture(Jeu.lettres(igor = true).copy(saisie = Saisie.Voix, propositions = listOf("Oui", "Non", "Plus tard"))); assertTrue(c.contains("Dicter à Igor")) }
    @Test fun motDePasse() { val c = capture(Jeu.motDePasse()); assertTrue("œil fermé, pas de dictée", c.contains("Igor ne regarde pas")) }
    @Test fun motDePasseEnRoulant() { capture(Jeu.motDePasse().copy(saisie = Saisie.Voix)) }
    @Test fun paveNumerique() { capture(Jeu.numerique()) }
    @Test fun nuit() { capture(Jeu.lettres().copy(nuit = true, mots = listOf("bonsoir", "bonne nuit", "à demain"))) }
    @Test fun horsLigne() { val c = capture(Jeu.lettres(igor = false)); assertTrue(c.contains("Dictée indisponible")) }
}

/** Les jeux d'état des captures : le champ, les règles, la disposition. */
object Jeu {
    private fun vue(gabarit: Gabarit, reglages: ReglagesClavier, posture: Posture? = null) = VueClavier(
        disposition = Dispositions.choisir(gabarit, reglages, posture),
        regles = Securite.regles(work.igor.clavier.noyau.Champ()),
        nuit = reglages.nuit,
    )

    fun lettres(igor: Boolean = false) = vue(Gabarit.Autoradio, ReglagesClavier()).copy(igorDisponible = igor)
    fun lettresB(igor: Boolean = true) = vue(Gabarit.Autoradio, ReglagesClavier(autoradio = work.igor.clavier.noyau.DispoAutoradio.B))
        .copy(igorDisponible = igor, propositions = listOf("Maison", "Travail", "Dernière destination"))
    fun motDePasse() = vue(Gabarit.Autoradio, ReglagesClavier()).copy(regles = Securite.regles(work.igor.clavier.noyau.Champ(motDePasse = true)))
    fun numerique() = vue(Gabarit.Autoradio, ReglagesClavier()).copy(
        regles = Securite.regles(work.igor.clavier.noyau.Champ(numerique = true)), paveNumerique = true,
        action = work.igor.clavier.noyau.ActionValider.Aller,
    )
}

private fun gabarit(largeur: Int, hauteur: Int, dpi: Int, densite: Density, orientation: ScreenOrientation = ScreenOrientation.LANDSCAPE) =
    DeviceConfig.NEXUS_7.copy(screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = orientation)

/** L'autoradio, 1024 × 600 à 160 dpi : la planche du croquis, telle quelle (disposition A par défaut). */
class Clavier1024Shots : CapturesClavier(gabarit(1024, 600, 160, Density.MEDIUM))

/** L'autoradio, 1280 × 720 à 240 dpi (853 × 480 dp) : le cas le plus serré. */
class Clavier1280Shots : CapturesClavier(gabarit(1280, 720, 240, Density.HIGH))

/** La disposition B (compacte, colonne « Igor propose »), aux deux gabarits. */
class ClavierBShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = gabarit(1024, 600, 160, Density.MEDIUM), maxPercentDifference = 0.1)
    @Test fun b1024() { paparazzi.snapshot { Clavier(Jeu.lettresB()) } }
    @Test fun b1024Nuit() { paparazzi.snapshot { Clavier(Jeu.lettresB().copy(nuit = true)) } }
}

class ClavierB1280Shots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = gabarit(1280, 720, 240, Density.HIGH), maxPercentDifference = 0.1)
    @Test fun b1280() { paparazzi.snapshot { Clavier(Jeu.lettresB()) } }
}

/** Le téléphone (portrait) et le Pixel Fold (ouvert, coupé en deux ; pleine largeur ; flottant ; table). */
class ClavierTelephoneShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = gabarit(412, 915, 160, Density.MEDIUM, ScreenOrientation.PORTRAIT), maxPercentDifference = 0.1)

    private fun tel(reglages: ReglagesClavier = ReglagesClavier(), posture: Posture? = null, nuit: Boolean = false, mots: List<String> = emptyList()) = VueClavier(
        disposition = Dispositions.choisir(if (posture != null) Gabarit.FoldOuvert else Gabarit.Telephone, reglages, posture),
        regles = Securite.regles(work.igor.clavier.noyau.Champ()), igorDisponible = true, nuit = nuit, mots = mots,
        propositions = listOf("Répondre", "Position", "Presse-papier"),
    )

    @Test fun telephonePortrait() { paparazzi.snapshot { Clavier(tel(mots = listOf("Bonjour", "Bonsoir", "Salut"))) } }
    @Test fun telephoneNuit() { paparazzi.snapshot { Clavier(tel(nuit = true)) } }
}

class ClavierFoldShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = gabarit(820, 791, 160, Density.MEDIUM), maxPercentDifference = 0.1)

    private fun fold(reglages: ReglagesClavier = ReglagesClavier(), posture: Posture? = Posture.Plat) = VueClavier(
        disposition = Dispositions.choisir(Gabarit.FoldOuvert, reglages, posture),
        regles = Securite.regles(work.igor.clavier.noyau.Champ()), igorDisponible = true,
        propositions = listOf("Répondre", "Arrivée", "Position"),
    )

    @Test fun foldCoupeEnDeux() { paparazzi.snapshot { Clavier(fold()) } }
    @Test fun foldPleineLargeur() { paparazzi.snapshot { Clavier(fold(ReglagesClavier(fold = work.igor.clavier.noyau.DispoFold.PleineLargeur))) } }
    @Test fun foldFlottant() { paparazzi.snapshot { Clavier(fold(ReglagesClavier(fold = work.igor.clavier.noyau.DispoFold.Flottant))) } }
    @Test fun foldTable() { paparazzi.snapshot { Clavier(fold(posture = Posture.DemiPlie)) } }
}
