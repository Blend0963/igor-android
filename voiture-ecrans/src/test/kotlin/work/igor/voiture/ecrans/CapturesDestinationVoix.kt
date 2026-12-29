package work.igor.voiture.ecrans

import work.igor.voiture.guidage.LieuChoisi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.guidage.DestinationTrame
import work.igor.voiture.ecrans.lanceurs.BarreLanceurs
import work.igor.voiture.ecrans.lanceurs.EcranLanceur
import work.igor.voiture.ecrans.lanceurs.EtatReglageLanceurs
import work.igor.voiture.ecrans.lanceurs.Lanceur
import work.igor.voiture.ecrans.lanceurs.ReglageLanceurs
import work.igor.voiture.ecrans.parler.EcouteMicro
import work.igor.voiture.ecrans.parler.ZoneParlerSeule
import work.igor.voiture.ecrans.parler.EtatParler
import work.igor.voiture.ecrans.parler.LectureMicro
import work.igor.voiture.ecrans.parler.PARLEZ_PLUS_FORT
import work.igor.voiture.ecrans.parler.ReglageSensibilite
import work.igor.voiture.ecrans.parler.Sensibilite
import work.igor.voiture.ecrans.parler.Verdict
import work.igor.voiture.ecrans.route.BarreGps
import work.igor.voiture.ecrans.route.Chercher
import work.igor.voiture.ecrans.route.ChoixItineraires
import work.igor.voiture.ecrans.route.EtatChercher
import work.igor.voiture.ecrans.route.EtatStations
import work.igor.voiture.ecrans.route.ListeStations
import work.igor.voiture.ecrans.route.LieuTrouve
import work.igor.voiture.ecrans.route.Resultats
import work.igor.voiture.ecrans.route.StationTrouvee
import work.igor.voiture.ecrans.route.Stations
import work.igor.voiture.ecrans.route.TriStations
import work.igor.voiture.guidage.Boutons
import work.igor.voiture.guidage.EntreeBoutons
import work.igor.voiture.guidage.EtatColonne
import work.igor.voiture.guidage.Favori
import work.igor.voiture.guidage.SorteRecherche
import work.igor.voiture.guidage.VueItineraires
import work.igor.voiture.guidage.VueOption
import work.igor.voiture.portail.EtatPortail
import work.igor.voiture.portail.PortailVu

/*
 * Les captures du lot E3 (croquis 68 : écrans 5, 6a, 6b, 7, 8) aux deux gabarits. Les fenêtres plein écran
 * (Chercher, Stations, Parler) sont posées sur la planche entière ; la barre du GPS, les itinéraires et les lanceurs
 * dans un montage d'essai de l'écran Route (les colonnes des autres lots y sont des cartes vides) ; les réglages dans
 * la colonne de droite des réglages. Chaque capture relève aussi ses cibles : aucune de moins de 48 dp réels.
 * Données inventées, aucune de la maison.
 */
abstract class CapturesDestinationVoix(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    private class Releve(val cibles: List<String>, val petites: List<String>, val textes: List<String>)

    private fun capture(minCibles: Int = 3, contenu: @Composable () -> Unit): Releve {
        var r = Releve(emptyList(), emptyList(), emptyList())
        paparazzi.snapshot {
            val racine = LocalView.current
            Box(Modifier.fillMaxSize().onGloballyPositioned { r = releve(racine as RootForTest, racine.resources.displayMetrics.density) }) {
                Planche { contenu() }
            }
        }
        assertTrue("aucune cible relevée", r.cibles.size >= minCibles)
        assertTrue("cibles de moins de 48 dp : ${r.petites}", r.petites.isEmpty())
        return r
    }

    private fun releve(racine: RootForTest, densite: Float): Releve {
        val cibles = ArrayList<String>(); val petites = ArrayList<String>(); val textes = ArrayList<String>()
        val min = 48 * densite - 0.5f
        for (n in racine.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)) {
            val texte = n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
            if (texte.isNotEmpty()) textes += texte
            val clic = n.config.getOrNull(SemanticsActions.OnClick) ?: continue
            val nom = clic.label ?: texte
            cibles += nom
            // Une cible coupée par le bord d'une liste qui défile n'est pas petite : elle se voit en glissant.
            if (n.tropPetite(min) && n.boundsInRoot.height >= n.size.height - 1) petites += "$nom (${n.size.width} × ${n.size.height} px)"
        }
        return Releve(cibles, petites, textes)
    }

    // ── Données inventées ──
    private val apps = listOf(
        ApplicationVue("org.exemple.nav", "Waze", GenreApplication.Navigation, true),
        ApplicationVue("org.exemple.musique", "Deezer", GenreApplication.Musique, true),
        ApplicationVue("org.exemple.radio", "Radio", GenreApplication.Radio, true),
        ApplicationVue("org.exemple.video", "YouTube", GenreApplication.Video),
        ApplicationVue("org.exemple.son", "DSP", GenreApplication.Son),
        ApplicationVue("org.exemple.lecteur", "Lecteur de musique", GenreApplication.Musique),
        ApplicationVue("org.exemple.cartes", "Cartes hors ligne", GenreApplication.Navigation),
        ApplicationVue("org.exemple.camera", "Caméra de recul", GenreApplication.Vehicule),
        ApplicationVue("org.exemple.fichiers", "Fichiers", GenreApplication.Autre),
    )
    private val barre = BarreLanceurs(listOf(
        Lanceur.Ecran(EcranLanceur.Telephone), Lanceur.Application("org.exemple.nav"), Lanceur.Application("org.exemple.musique"),
        Lanceur.Application("org.exemple.radio"), Lanceur.Application("org.exemple.video"), Lanceur.Application("org.exemple.son"),
    ))
    private val bureau = DestinationTrame("Bureau", 48.85, 2.35)
    private val lieux = listOf(
        LieuTrouve("Boulangerie du Marché", "12 place du Marché · Val-Songe", 48.1, 2.1, 2100),
        LieuTrouve("Boulangerie Les Tilleuls", "4 avenue des Tilleuls · Val-Songe", 48.1, 2.1, 2900),
        LieuTrouve("Boulangerie de la Gare", "1 rue de la Gare · Valfleury", 48.1, 2.1, 5200),
        LieuTrouve("Au Pain Doré", "zone des Peupliers · Valfleury", 48.1, 2.1, 6000),
        LieuTrouve("Boulangerie Martin", "3 rue Haute · Les Aulnaies", 48.1, 2.1, 7400),
        LieuTrouve("Le Fournil des Prés", "route de Fontclaire · Val-Songe", 48.1, 2.1, 8100),
        LieuTrouve("La Mie Câline du Centre", "place de l'Église · Valfleury", 48.1, 2.1, 9300),
        LieuTrouve("Boulangerie du Lavoir", "chemin du Lavoir · Pré-Rêvé", 48.1, 2.1, 11400),
    )
    private val stations = listOf(
        StationTrouvee("Station de la Vallée", 48.1, 2.1, 4800, 1.689, false, true, 1),
        StationTrouvee("Relais des Peupliers", 48.1, 2.1, 14200, 1.712, false, true, 3),
        StationTrouvee("Station du Centre", 48.1, 2.1, 3100, 1.729, false, false, 6),
        StationTrouvee("Aire de la Forêt", 48.1, 2.1, 11000, 1.849, false, true, 0),
        StationTrouvee("Garage Moreau", 48.1, 2.1, 2600, null, true, false, 4),
        StationTrouvee("Station du Moulin", 48.1, 2.1, 7300, null, false, false, 9),
    )
    private fun option(d: String, nom: String, detail: String, trafic: String, premier: Boolean = false) = VueOption(d, nom, detail, trafic, trafic == "fluide", premier)
    private val trois = listOf(
        option("24 min", "Le plus rapide", "27 km · péage 2,80 € · total 4,90 €", "fluide", true),
        option("29 min", "Sans péage", "25 km · total 2,10 €", "+4 min"),
        option("33 min", "Le plus court", "23 km · ZFE · total 1,90 €", "+9 min"),
    )
    private val cinq = trois + listOf(
        option("36 min", "Par la vallée", "29 km · total 2,30 € · pluie vers 18 h", "fluide"),
        option("1 h 05", "Par les petites routes", "41 km · total ≈ 3,20 €", "+2 min"),
    )

    // ── Montage d'essai de l'écran Route (les colonnes des autres lots sont vides) ──
    @Composable
    private fun MontageRoute(guide: Boolean, voix: ModeVoix, itineraires: List<VueOption>, lanceurs: BarreLanceurs = barre, parlerActif: Boolean = true, portails: List<PortailVu> = emptyList()) {
        val vb = Boutons.vue(EntreeBoutons(
            if (guide) EtatColonne.Guide else EtatColonne.SansItineraire, telephonePresent = true, guide = guide,
            destination = if (guide) bureau else null, voix = voix, maison = Favori("Maison", 48.0, 2.0), travail = Favori("Travail", 48.2, 2.2), wazeInstalle = true,
        ))
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Carte(Modifier.width(230.dp).fillMaxHeight()) { Titre("colonne de guidage (lot E1)") }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BarreGps(vb, onAction = {})
                    ChoixItineraires(VueItineraires("itinéraires vers Bureau", itineraires, "sans choix, le premier est pris dans 18 s", 18, 1L), onChoix = {}, modifier = Modifier.weight(1f))
                }
                Carte(Modifier.width(200.dp).fillMaxHeight()) { Titre("téléphone, messages") }
            }
            BarreBas(lanceurs.visibles(apps), onLanceur = {}, onParler = {}, onPlus = {}, parlerActif = parlerActif, partie = false, reduits = true, portails = portails)
        }
    }

    @Test fun routeItineraires() {
        val r = capture { MontageRoute(guide = false, voix = ModeVoix.TOUT, itineraires = trois) }
        assertTrue(r.cibles.containsAll(listOf("Chercher", "Maison", "Travail", "Stations", "Étape", "Voix", "Waze", "Parler à Igor", "Plus")))
    }

    /** Le boîtier branché : ses portails après « Parler à Igor » (le second en attente), les six lanceurs et « Plus » toujours là. */
    private fun portails(e: EtatPortail) = capture { MontageRoute(false, ModeVoix.TOUT, trois, portails = listOf(PortailVu(1, "Val-Songe", e), PortailVu(2, "Valfleury", EtatPortail.EnAttente))) }
    @Test fun portailPret() { portails(EtatPortail.Pret) }
    @Test fun portailEmis() { portails(EtatPortail.Emis) }
    @Test fun portailSansReponse() { portails(EtatPortail.SansReponse) }
    /** L'interphone a pris la place du portail en attente. */
    @Test fun portailInterphone() { capture { MontageRoute(false, ModeVoix.TOUT, trois, portails = listOf(PortailVu(1, "Val-Songe", EtatPortail.Pret), PortailVu(PortailVu.INTERPHONE, "Valfleury", EtatPortail.Pret))) } }
    @Test fun portailInterphoneEnvoi() { capture { MontageRoute(false, ModeVoix.TOUT, trois, portails = listOf(PortailVu(1, "Val-Songe", EtatPortail.Pret), PortailVu(PortailVu.INTERPHONE, "Valfleury", EtatPortail.Envoi))) } }
    @Test fun portailSeul() { capture { MontageRoute(false, ModeVoix.TOUT, trois, portails = listOf(PortailVu(1, null, EtatPortail.Pret))) } }

    @Test fun routeCinqItinerairesGuide() { capture { MontageRoute(guide = true, voix = ModeVoix.ALERTES, itineraires = cinq) } }

    /** Hors ligne : Parler à Igor grisé ; deux places vides, les tuiles s'élargissent. */
    @Test fun lanceursMoinsDeHuit() {
        val b = BarreLanceurs(listOf(Lanceur.Ecran(EcranLanceur.Telephone), null, Lanceur.Application("org.exemple.nav"), null, Lanceur.Application("org.exemple.musique"), Lanceur.Ecran(EcranLanceur.Carnet)))
        val r = capture { MontageRoute(guide = false, voix = ModeVoix.MUET, itineraires = trois, lanceurs = b, parlerActif = false) }
        assertFalse(r.textes.contains("vide"))
    }

    // ── Chercher (6a) ──
    private fun chercher(texte: String, guide: Boolean, range: Boolean = false, sorte: SorteRecherche = SorteRecherche.Destination, n: Int = 6) = EtatChercher(sorte).also {
        it.texte = texte
        it.resultats = Resultats.Trouves(lieux.take(n))
        it.clavierRange = range
    }

    @Test fun chercherClavier() {
        val r = capture { Chercher(chercher("boulang", false), 0.0, guide = false, onGeste = {}, onVoix = {}, onFerme = {}) }
        assertTrue(r.cibles.contains("Chercher") && r.cibles.contains("Effacer"))
    }

    @Test fun chercherHuitResultatsGuide() { capture { Chercher(chercher("boulang", true, range = true, n = 8), 0.0, guide = true, onGeste = {}, onVoix = {}, onFerme = {}) } }

    /** En roulant aussi, le clavier (demande du 18 décembre), et le micro à côté du champ. */
    @Test fun chercherEnRoulant() {
        val r = capture { Chercher(chercher("boulang", true, n = 4), 50.0, guide = true, onGeste = {}, onVoix = {}, onFerme = {}) }
        assertTrue(r.cibles.contains("Effacer"))
        assertTrue(r.cibles.contains("Chercher à la voix"))
    }

    @Test fun chercherRefus() {
        capture { Chercher(EtatChercher().also { it.texte = "gare"; it.resultats = Resultats.Refus("Hors ligne : la recherche attend le réseau.") }, 0.0, false, {}, {}, {}) }
    }

    // ── L'historique sous la barre ──
    private val deja = listOf(
        LieuChoisi("Bureau", 48.85, 2.35), LieuChoisi("Gare de l'Est", 48.87, 2.36), LieuChoisi("Boulangerie du Marché", 48.84, 2.33),
        LieuChoisi("Piscine des Halles", 48.86, 2.34), LieuChoisi("Écluse du Pont", 48.80, 2.30), LieuChoisi("Chez Léa", 48.90, 2.40),
        LieuChoisi("Boulodrome", 48.83, 2.31), LieuChoisi("Parking Sud", 48.82, 2.32),
    )

    /** Champ vide : tout l'historique, qui défile, et « Effacer l'historique ». */
    @Test fun chercherHistorique() {
        val e = EtatChercher()
        val r = capture { Chercher(e, 0.0, guide = false, onGeste = {}, onVoix = {}, onFerme = {}, historique = deja, onEffacer = {}) }
        assertTrue(r.textes.contains("Déjà choisis"))
        assertTrue(r.cibles.contains("Effacer l'historique"))
        assertTrue(r.cibles.contains("Y aller : Bureau"))
    }

    /** « boul » : les lieux déjà choisis qui conviennent d'abord, puis les résultats autour de la voiture. */
    @Test fun chercherHistoriqueFiltre() {
        val r = capture { Chercher(chercher("boul", true, range = true, n = 4), 0.0, guide = true, onGeste = {}, onVoix = {}, onFerme = {}, historique = deja, onEffacer = {}) }
        assertTrue(r.cibles.contains("Y aller : Boulodrome"))
        assertFalse(r.cibles.contains("Y aller : Bureau"))
        assertFalse(r.cibles.contains("Effacer l'historique"))
        assertTrue(r.textes.contains("Autour de la voiture"))
    }

    // ── Stations (6b) ──
    @Test fun stationsGuide() {
        val e = EtatStations(guide = true).also { it.liste = ListeStations.Trouvees(stations, Jeu.MAINTENANT - 40 * 60_000) }
        val r = capture { Stations(e, guide = true, maintenant = Jeu.MAINTENANT, onGeste = {}, onFerme = {}) }
        assertTrue(r.textes.any { it.contains("il y a 40 min") })
        assertTrue(r.textes.any { it.contains("rupture") })
    }

    @Test fun stationsNonGuide() {
        val e = EtatStations(guide = false).also { it.tri = TriStations.MoinsCheres; it.liste = ListeStations.Trouvees(stations, null) }
        val r = capture { Stations(e, guide = false, maintenant = Jeu.MAINTENANT, onGeste = {}, onFerme = {}) }
        assertFalse(r.cibles.contains("sur le trajet"))
    }

    // ── Parler à Igor (7, animation A) ──
    private fun micro(vararg morceaux: Pair<Int, Long>, s: Sensibilite = Sensibilite.Automatique): LectureMicro {
        val e = EcouteMicro(s)
        var t = 0L
        var l = LectureMicro.REPOS
        for ((a, ms) in morceaux) repeat((ms / 100).toInt()) { t += 100; l = e.lit(a, t) }
        return l
    }

    @Test fun parlerEcoute() {
        val m = micro(300 to 600L, 6000 to 800L)
        capture(1) { ZoneParlerSeule(EtatParler.Ecoute(m, "emmène-moi à la boulangerie…"), "17:54", onArreter = {}, mouvementsReduits = true) }
    }

    @Test fun parlerFaible() {
        val m = micro(300 to 600L, 600 to 1500L, s = Sensibilite.MoinsSensible)
        assertTrue(m.faible && m.verdict == Verdict.Continue)
        val r = capture(1) { ZoneParlerSeule(EtatParler.Ecoute(m), "17:54", onArreter = {}, mouvementsReduits = true) }
        // Dans la zone du bas, toute la zone se touche (pour annuler) : ses mots se lisent d'un seul tenant.
        assertTrue(r.textes.any { it.contains(PARLEZ_PLUS_FORT) })
    }

    @Test fun parlerReflechit() { capture(1) { ZoneParlerSeule(EtatParler.Reflechit("Je cherche la boulangerie…"), "17:54", onArreter = {}, mouvementsReduits = true) } }

    @Test fun parlerRepond() {
        capture(1) { ZoneParlerSeule(EtatParler.Repond("La Boulangerie du Marché est à 6 min. Je lance le guidage ?", ouiNon = true), "17:54", onArreter = {}, mouvementsReduits = true) }
        // (Sans les mouvements réduits, la capture prend la première image de l'étirement : la zone a encore la largeur de sa tuile.)
    }

    // ── Réglages (8) : la colonne de droite des réglages, qui défile ──
    @Composable
    private fun ColonneReglages(contenu: @Composable () -> Unit) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(270.dp).fillMaxHeight())
            Box(Modifier.fillMaxHeight().width(1.dp).background(Couleurs.trait))
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp)) { contenu() }
        }
    }

    @Test fun reglageLanceurs() {
        val r = capture { ColonneReglages { ReglageLanceurs(barre.retire(4), apps, onChange = {}, etat = EtatReglageLanceurs(choisie = 1)) } }
        assertTrue(r.cibles.containsAll(listOf("Avancer", "Reculer", "Retirer")))
    }

    /** Une place renommée avec un pictogramme choisi ; le clavier d'Igor ouvert pour le nom. */
    @Test fun reglageLanceursRenommer() {
        val b = barre.renomme(1, "Route boulot").pictogramme(1, work.igor.voiture.ecrans.lanceurs.PictoLanceur.Travail)
        val e = EtatReglageLanceurs(choisie = 1).also { it.renomme("Route boulot") }
        val r = capture { ColonneReglages { ReglageLanceurs(b, apps, onChange = {}, etat = e) } }
        assertTrue(r.cibles.containsAll(listOf("Renommer", "Pictogramme", "Rétablir", "Valider")))
    }

    @Test fun reglageLanceursPictogramme() {
        val e = EtatReglageLanceurs(choisie = 1).also { it.edition = work.igor.voiture.ecrans.lanceurs.EditionLanceur.Picto }
        val r = capture { ColonneReglages { ReglageLanceurs(barre, apps, onChange = {}, etat = e) } }
        assertTrue(r.cibles.contains("Maison"))
    }

    /** La rangée de Route montre le nom et le pictogramme choisis. */
    @Test fun rangeeLanceursPerso() {
        val b = barre.renomme(0, "Appels").pictogramme(1, work.igor.voiture.ecrans.lanceurs.PictoLanceur.Travail).renomme(1, "Boulot")
        capture { MontageRoute(false, ModeVoix.TOUT, emptyList(), lanceurs = b) }
    }

    @Test fun reglageLanceursEnRoulant() { capture { ColonneReglages { ReglageLanceurs(barre, apps, onChange = {}, aLArret = false) } } }

    @Test fun reglageSensibilite() {
        val m = micro(300 to 600L, 3000 to 500L)
        capture { ColonneReglages { ReglageSensibilite(Sensibilite.Automatique, onChoix = {}, essai = m) } }
    }
}

private fun gabaritE3(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)

class DestinationVoix1024Shots : CapturesDestinationVoix(gabaritE3(1024, 600, 160, Density.MEDIUM))
class DestinationVoix1280Shots : CapturesDestinationVoix(gabaritE3(1280, 720, 240, Density.HIGH))
