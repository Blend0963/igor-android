package work.igor.voiture.ecrans

import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.SortePoint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Mesure
import kotlin.math.sin

/** Les portes des captures : des états posés, les gestes notés. Aucun réseau, aucun matériel. */
class FaussesPortes(
    voiture: EtatVoiture, lien: EtatLien = EtatLien.EnDirect, carnet: CarnetVu? = Jeu.CARNET, telephone: TelephoneVu? = null,
    meteo: String? = "7 °C · couvert", reglages: ReglagesAutoradio = Jeu.REGLAGES, route: RouteVue = RouteVue(),
    message: work.igor.voiture.ecrans.messages.EtapeMessage? = null, trajets: TrajetsCarnet? = null,
    private val parler: work.igor.voiture.ecrans.parler.EtatParler = work.igor.voiture.ecrans.parler.EtatParler.Repond("La vidange est dans 8 800 km."),
) : PortesAutoradio {
    override val trajets = MutableStateFlow(trajets)
    override val message = MutableStateFlow(message)
    override val route = MutableStateFlow(route)
    override val voiture = MutableStateFlow(voiture)
    override val lien = MutableStateFlow(lien)
    override val carnet = MutableStateFlow(carnet)
    override val telephone = MutableStateFlow(telephone)
    override val meteo = MutableStateFlow(meteo)
    override val reglages = object : ReglagesVus { override val etat = MutableStateFlow(reglages) }
    val gestes = mutableListOf<GesteAutoradio>()
    override fun geste(g: GesteAutoradio) { gestes += g }
    @Composable override fun Parler(onFerme: () -> Unit) =
        work.igor.voiture.ecrans.parler.ZoneParler(parler, "17:00", onFerme, mouvementsReduits = true)
}

/** Ce que l'arbre de sémantique dit d'un écran dessiné : ses cibles tactiles, celles qui sont trop petites, ses textes. */
class Releve(val cibles: List<String>, val tropPetites: List<String>, val textes: List<String>)

/**
 * Toutes les captures, à un gabarit donné. Chaque capture relève aussi l'arbre de sémantique de l'écran dessiné :
 * aucune cible tactile de moins de 48 dp (en dp réels de l'écran, pas de la planche).
 */
abstract class CapturesAutoradio(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    protected fun capture(portes: PortesAutoradio, etat: EtatEcrans = EtatEcrans(), courbes: Boolean = false, lueursFigees: Boolean = true, palier: work.igor.commun.theme.PalierVerre? = null): Releve {
        if (courbes) remplit(etat, portes.voiture.value)
        var releve = Releve(emptyList(), emptyList(), emptyList())
        paparazzi.snapshot {
            val racine = LocalView.current
            Box(Modifier.fillMaxSize().onGloballyPositioned { releve = releve(racine as RootForTest, racine.resources.displayMetrics.density) }) {
                // (Une image fixe ne montre pas un fondu : pour voir une lueur du fond, on la demande telle qu'elle sera une fois posée.)
                androidx.compose.runtime.CompositionLocalProvider(work.igor.theme.LocalLueursFigees provides lueursFigees, work.igor.theme.LocalPalierDessin provides (palier ?: work.igor.theme.LocalPalierDessin.current), work.igor.fleches.LocalHorlogeDecompte provides { 0L }) {
                    HoteAutoradio(portes, etat, horloge = { Jeu.MAINTENANT }, zone = Jeu.ZONE)
                }
            }
        }
        assertTrue("aucune cible relevée : le relevé ne voit pas l'écran", releve.cibles.size >= 5)
        assertTrue("cibles de moins de 48 dp : ${releve.tropPetites}", releve.tropPetites.isEmpty())
        return releve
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
            if (n.tropPetite(min)) petites += "$nom (${n.size.width} × ${n.size.height} px)"
        }
        return Releve(cibles, petites, textes)
    }

    /** Une minute de route inventée, pour les courbes. */
    private fun remplit(etat: EtatEcrans, voiture: EtatVoiture) {
        for (s in 60 downTo 1) {
            val a = Jeu.MAINTENANT - s * 1000L
            val x = (60 - s) / 60.0
            val regime = 1500 + 1400 * x + 500 * sin(s / 4.0)
            val m = mapOf(
                Pids.REGIME to regime, Pids.VITESSE to 50 + 45 * x + 4 * sin(s / 7.0), Pids.CHARGE to 35 + 30 * x + 20 * sin(s / 3.0),
                Pids.COLLECTEUR to 120 + 60 * x + 30 * sin(s / 3.0),
            ).mapValues { Mesure(it.key, it.value, a) }
            etat.recoit(Jeu.LECTURE.copy(mesures = m), Jeu.MOTEUR, a)
        }
        etat.recoit(voiture, Jeu.MOTEUR, Jeu.MAINTENANT)
    }

    private fun sur(o: Onglet) = EtatEcrans(o)
    private fun page(p: PageReglages) = EtatEcrans(Onglet.Reglages, p)

    // ── Route (croquis 57, planche 1) ──
    @Test fun route() { capture(FaussesPortes(Jeu.LECTURE, telephone = Jeu.TELEPHONE)) }
    /** Le croquis tel quel : contact mis, rien ne tourne, téléphone absent. */
    @Test fun routeContact() { capture(FaussesPortes(Jeu.CONTACT)) }
    @Test fun routeArret() { capture(FaussesPortes(Jeu.ARRET, carnet = null, meteo = null)) }
    // ── Les messages du téléphone, lus à voix haute : la carte, puis les étapes du déroulé (jamais le texte du message) ──
    private val qui = "Camille · Messagerie"
    private fun messages(e: work.igor.voiture.ecrans.messages.EtapeMessage?) =
        FaussesPortes(Jeu.LECTURE, telephone = Jeu.TELEPHONE.copy(messages = 3, dernierMessage = qui, lectureAuto = true), message = e)
    @Test fun messagesCarte() {
        val r = capture(messages(null))
        assertTrue(r.cibles.any { it.startsWith("Lire mes messages") })
        assertTrue(r.textes.any { it == qui })
    }
    @Test fun messagesLecture() {
        // Une bande en bas, l'écran Route reste visible dessous ; « Arrêter » toujours là.
        val r = capture(messages(work.igor.voiture.ecrans.messages.EtapeMessage.Lecture(qui)))
        assertTrue(r.cibles.any { it.startsWith("Arrêter") })
        assertTrue(r.textes.any { it == "Lecture" })
        assertTrue(r.cibles.any { it.startsWith("Lire mes messages") })
    }
    @Test fun messagesRepondre() {
        val r = capture(messages(work.igor.voiture.ecrans.messages.EtapeMessage.Question(qui, work.igor.voiture.ecrans.messages.QuestionMessage.Repondre)))
        assertTrue(r.cibles.any { it.startsWith("Oui") } && r.cibles.any { it.startsWith("Non") })
    }
    @Test fun messagesDictee() { capture(messages(work.igor.voiture.ecrans.messages.EtapeMessage.Dictee(qui))) }
    @Test fun messagesEnvoyer() { capture(messages(work.igor.voiture.ecrans.messages.EtapeMessage.Question(qui, work.igor.voiture.ecrans.messages.QuestionMessage.Envoyer))) }
    @Test fun messagesEnvoye() { capture(messages(work.igor.voiture.ecrans.messages.EtapeMessage.Fin(qui, "Réponse envoyée.", true))) }

    // ── Le plein proposé après une station (croquis 242) ──
    private fun plein(p: PleinVoiture): Releve {
        val base = FaussesPortes(Jeu.LECTURE, telephone = Jeu.TELEPHONE)
        return capture(object : PortesAutoradio by base { override val pleinPropose = kotlinx.coroutines.flow.MutableStateFlow<PleinVoiture?>(p) })
    }
    // ── Les péages et le coût du trajet (croquis 244) ──
    private fun peage(c: work.igor.commun.voiture.CartePeage, route: RouteVue = RouteVue()): Releve {
        val base = FaussesPortes(Jeu.LECTURE, telephone = Jeu.TELEPHONE, route = route)
        return capture(object : PortesAutoradio by base { override val peage = kotlinx.coroutines.flow.MutableStateFlow<work.igor.commun.voiture.CartePeage?>(c) })
    }
    @Test fun peageApproche() {
        val r = peage(work.igor.commun.voiture.CartePeage.Approche("Péage de Val-Songe", 12.4, false, 1_980))
        assertTrue("${r.textes}", r.textes.containsAll(listOf("Péage de Val-Songe", "dans 2 km", "12,40 €")))
    }
    @Test fun peageApprocheGuidee() { peage(work.igor.commun.voiture.CartePeage.Approche("Péage de Val-Songe", 12.4, true, 1_340), JeuRoute.route(JeuRoute.GUIDEE)) }
    @Test fun peagePasse() {
        val r = peage(work.igor.commun.voiture.CartePeage.Passe("Péage de Val-Songe", 12.4, true, 18.7))
        assertTrue("${r.textes}", r.textes.containsAll(listOf("18,70 € de péages depuis le départ", "12,40 €")))
    }
    // ── Un code qui apparaît, un moment noté (croquis 245) ──
    private fun notee(c: CarteNotee, route: RouteVue = RouteVue()): Releve {
        val base = FaussesPortes(Jeu.LECTURE, telephone = Jeu.TELEPHONE, route = route)
        return capture(object : PortesAutoradio by base { override val carteNotee = kotlinx.coroutines.flow.MutableStateFlow<CarteNotee?>(c) })
    }
    private val turbo = CarteNotee.code(work.igor.commun.voiture.CodeVu(1, "P0299", "Suralimentation insuffisante (turbo)", false), true)
    @Test fun codeApparu() {
        val r = notee(turbo)
        assertTrue("${r.textes}", r.textes.containsAll(listOf("Suralimentation insuffisante (turbo)", "P0299 · mesures enregistrées")))
    }
    @Test fun codeApparuGuidee() {
        // Loin d'un virage : dans la colonne du milieu ; près d'une consigne : elle attend.
        val loin = JeuRoute.GUIDEE.copy(virage = JeuRoute.GUIDEE.virage!!.copy(m = 4_000))
        assertTrue(turbo.titre in notee(turbo, JeuRoute.route(loin)).textes)
    }
    @Test fun codeAttendLaConsigne() { assertFalse(turbo.titre in notee(turbo, JeuRoute.route(JeuRoute.GUIDEE)).textes) }
    @Test fun momentNote() {
        val r = notee(CarteNotee.moment("vibre en accélérant", 1, true))
        assertTrue("${r.textes}", r.textes.containsAll(listOf("« Vibre en accélérant »", "noté · mesures enregistrées")))
    }
    @Test fun codeCedeAuPeage() {
        val base = FaussesPortes(Jeu.LECTURE, telephone = Jeu.TELEPHONE)
        val r = capture(object : PortesAutoradio by base {
            override val carteNotee = kotlinx.coroutines.flow.MutableStateFlow<CarteNotee?>(turbo)
            override val peage = kotlinx.coroutines.flow.MutableStateFlow<work.igor.commun.voiture.CartePeage?>(work.igor.commun.voiture.CartePeage.Approche("Péage de Val-Songe", 12.4, false, 1_980))
        })
        assertTrue("Péage de Val-Songe" in r.textes && turbo.titre !in r.textes)
    }
    @Test fun coutTrajet() {
        val c = work.igor.voiture.ecrans.route.CroisiereVue("trajet en cours", "", 212.0, 13.15, 84, "", emptyList(), null, 5.9, 7.8, 0, 18.7, 134, 1)
        val r = capture(FaussesPortes(Jeu.LECTURE, telephone = Jeu.TELEPHONE, route = RouteVue(croisiere = c)))
        assertTrue("${r.textes}", r.textes.any { it.startsWith("Trajet en cours · 212 km · 2 h 14") } && r.textes.any { "31,85" in it } && r.textes.any { "18,70" in it })
    }
    private val tilleuls = PleinVoiture("station des Tilleuls", "Gazole", 1.689, 84_512, 46.0)
    @Test fun pleinPropose() {
        val r = plein(tilleuls)
        assertTrue("${r.textes}", "46 L" in r.textes && "77,69 € · estimé" in r.textes && "Plein à la station des Tilleuls ?" in r.textes)
        assertTrue("${r.cibles}", r.cibles.containsAll(listOf("Ignorer", "Montant exact", "Noter", "Un litre de moins", "Un litre de plus")))
    }
    @Test fun pleinMontantPaye() { assertTrue("77,70 € payés" in plein(tilleuls.copy(station = "TotalEnergies Access Porte Nord", montant = 77.7)).textes) }
    @Test fun pleinNote() { val r = plein(tilleuls.copy(montant = 77.7, note = true)); assertTrue("Annuler" in r.cibles && "Noter" !in r.cibles) }

    /** Deux portails et les deux pages d'origine : un seul bouton « Portails », cinq boutons de la même taille. */
    @Test fun routeDeuxPortails() { deuxPortails(work.igor.voiture.portail.EtatPortail.Pret) }
    /** La fenêtre des portails : deux cartes identiques, chacune dans un état. */
    @Test fun portailsPrets() { deuxPortails(work.igor.voiture.portail.EtatPortail.Pret, fenetre = true) }
    @Test fun portailsEnvoi() { deuxPortails(work.igor.voiture.portail.EtatPortail.Envoi, work.igor.voiture.portail.EtatPortail.Emis, true) }
    @Test fun portailsSansReponse() { deuxPortails(work.igor.voiture.portail.EtatPortail.SansReponse, work.igor.voiture.portail.EtatPortail.Deconnecte, true) }
    @Test fun portailSeulOuvert() { capture(FaussesPortes(Jeu.LECTURE, telephone = Jeu.TELEPHONE, reglages = Jeu.REGLAGES.copy(portails = listOf(work.igor.voiture.portail.PortailVu(1, null, work.igor.voiture.portail.EtatPortail.Attendre)))), EtatEcrans().apply { basculePortails() }) }
    @Test fun portailLoin() {
        val r = capture(FaussesPortes(Jeu.LECTURE, telephone = Jeu.TELEPHONE, reglages = Jeu.REGLAGES.copy(portails = portails(work.igor.voiture.portail.EtatPortail.Pret, work.igor.voiture.portail.EtatPortail.Pret))),
            EtatEcrans().apply { basculePortails(); demande(GesteAutoradio.OuvrirPortail(0), Jeu.LECTURE, Jeu.REGLAGES.copy(portails = portails(work.igor.voiture.portail.EtatPortail.Pret, work.igor.voiture.portail.EtatPortail.Pret)), Jeu.MAINTENANT) })
        assertTrue("Belle-Rive semble loin" in r.textes); assertTrue("Confirmer" in r.cibles && "Annuler" in r.cibles)
    }
    @Test fun reglagesPortails() { capture(FaussesPortes(Jeu.LECTURE, reglages = Jeu.REGLAGES.copy(portails = portails(work.igor.voiture.portail.EtatPortail.Pret, work.igor.voiture.portail.EtatPortail.Pret))), page(PageReglages.Portails)) }
    private fun portails(un: work.igor.voiture.portail.EtatPortail, deux: work.igor.voiture.portail.EtatPortail) =
        listOf(work.igor.voiture.portail.PortailVu(1, "Val-Songe", un, work.igor.voiture.portail.LieuPortail(48.85696, 2.3522)), work.igor.voiture.portail.PortailVu(work.igor.voiture.portail.PortailVu.INTERPHONE, "Belle-Rive", deux, work.igor.voiture.portail.LieuPortail(46.8, 2.1, "Chemin du Lac, Belle-Rive")))
    private fun deuxPortails(un: work.igor.voiture.portail.EtatPortail, deux: work.igor.voiture.portail.EtatPortail = work.igor.voiture.portail.EtatPortail.Pret, fenetre: Boolean = false) {
        val r = capture(FaussesPortes(Jeu.LECTURE, telephone = Jeu.TELEPHONE, reglages = Jeu.REGLAGES.copy(portails = portails(un, deux))), EtatEcrans().apply { if (fenetre) basculePortails() })
        assertTrue("Portails" in r.cibles); assertTrue((r.cibles + r.textes).none { it.contains("ouvrir le portail", true) })
        if (fenetre) assertTrue(r.textes.any { "Belle-Rive" in it })
    }

    /** La tuile Musique est celle de la maison (Music Assistant), jamais Deezer ni le téléphone. */
    @Test fun routeMusiqueIgor() {
        val r = capture(FaussesPortes(Jeu.LECTURE, telephone = Jeu.TELEPHONE, reglages = Jeu.REGLAGES.copy(musiqueLocale = MusiqueVue("Lecteur inventé", "Un autre", null, true), musiqueIgor = MusiqueVue("Igor", "Un morceau d'ici", "Un groupe inventé", true))))
        assertTrue(r.textes.any { "Un morceau d'ici" in it } && r.textes.none { "Un autre" in it })
    }
    /** Le carnet refusé par le site : la raison à la place de « pas encore reçu ». */
    @Test fun routeCarnetRefuse() {
        val r = capture(FaussesPortes(Jeu.CONTACT, carnet = null, reglages = Jeu.REGLAGES.copy(refusCarnet = work.igor.voiture.envoi.ArretFile.NonAutorise)))
        assertTrue(r.textes.any { it == "carnet : pas autorisé (403)" })
    }
    /** La météo avec ce qui vient : la suite est montrée quand la place le permet (en direct)… */
    @Test fun routeMeteoBientot() { capture(FaussesPortes(Jeu.LECTURE, telephone = Jeu.TELEPHONE, meteo = Jeu.METEO_BIENTOT)) }
    /** … et hors ligne aussi, sans jamais toucher les onglets ni l'heure. */
    @Test fun routeMeteoBientotSansPlace() {
        capture(FaussesPortes(Jeu.HORS_LIGNE, EtatLien.HorsLigne, meteo = Jeu.METEO_BIENTOT, reglages = Jeu.REGLAGES.copy(vehicule = "La Brouette de service")))
    }
    @Test fun routeRecherche() { capture(FaussesPortes(Jeu.RECHERCHE)) }
    @Test fun routeMoteurCoupe() { capture(FaussesPortes(Jeu.MOTEUR_COUPE)) }
    @Test fun routeLiaisonCoupee() { capture(FaussesPortes(Jeu.COUPEE)) }
    @Test fun routeHorsLigne() {
        val r = capture(FaussesPortes(Jeu.HORS_LIGNE, EtatLien.HorsLigne, telephone = Jeu.TELEPHONE))
        sansErreurBloquante(r)
    }
    @Test fun routeReprise() {
        val pas = work.igor.voiture.trajet.PasReprise(null, work.igor.voiture.trajet.QuestionReprise(18, 42.5))
        val r = capture(tel(JeuRoute.route(entree = { it.copy(reprise = pas) })))
        assertTrue(r.cibles.containsAll(listOf("Oui", "Nouveau trajet", "Fermer", "Chercher")))
    }
    /** Les portails servent pendant la question (retour du 1er janvier 2027) : elle se retire, leur fenêtre reste là. */
    private fun repriseEtPortails(fenetre: Boolean): Releve {
        val pret = work.igor.voiture.portail.EtatPortail.Pret
        val pas = work.igor.voiture.trajet.PasReprise(null, work.igor.voiture.trajet.QuestionReprise(18, 42.5))
        return capture(FaussesPortes(Jeu.LECTURE, telephone = Jeu.TELEPHONE, reglages = Jeu.REGLAGES.copy(portails = portails(pret, pret)), route = JeuRoute.route(entree = { it.copy(reprise = pas) })),
            EtatEcrans().apply { if (fenetre) basculePortails() })
    }
    @Test fun reprisePortailsFermes() { assertTrue(repriseEtPortails(false).cibles.containsAll(listOf("Portails", "Oui"))) }
    @Test fun reprisePortailsOuverts() {
        val r = repriseEtPortails(true)
        assertTrue(r.textes.any { "Belle-Rive" in it } && "Oui" !in r.cibles)
    }
    /** La question se retire devant une fenêtre : on peut saisir une adresse. */
    @Test fun repriseFenetreOuverte() {
        val pas = work.igor.voiture.trajet.PasReprise(null, work.igor.voiture.trajet.QuestionReprise(18, 42.5))
        val r = capture(tel(JeuRoute.route(entree = { it.copy(reprise = pas) })), stationsTrajet(false))
        assertTrue(r.cibles.contains("Y aller") && !r.cibles.contains("Nouveau trajet"))
    }
    /** La question par-dessus la route guidée : la colonne des flèches (à gauche) reste visible. */
    @Test fun repriseQuestionGuidee() {
        val pas = work.igor.voiture.trajet.PasReprise(null, work.igor.voiture.trajet.QuestionReprise(52, 214.0, "Lyon", defautReprise = true))
        val r = capture(tel(JeuRoute.route(JeuRoute.GUIDEE, entree = { it.copy(reprise = pas) })))
        assertTrue(r.textes.contains("Reprendre le trajet vers Lyon ?"))
    }
    /** Le bandeau « Trajet repris » sur un autre onglet que la route (la question n'y était jamais vue). */
    @Test fun repriseBandeauTelemetrie() {
        val pas = work.igor.voiture.trajet.PasReprise(null, bandeau = work.igor.voiture.trajet.BandeauReprise(true, "1 pause · 12 min"))
        val etat = EtatEcrans(Onglet.Telemetrie)
        val r = capture(tel(JeuRoute.route(entree = { it.copy(reprise = pas) })), etat)
        assertTrue(r.textes.contains("Trajet repris")); assertTrue(r.cibles.containsAll(listOf("Annuler · 8 s", "Fermer")))
    }
    /** La question hors ligne (sur une aire, souvent) : elle n'est plus cachée par l'encart « hors ligne ». */
    @Test fun repriseHorsLigne() {
        val pas = work.igor.voiture.trajet.PasReprise(null, work.igor.voiture.trajet.QuestionReprise(18, 42.5))
        val r = capture(tel(JeuRoute.route(lien = EtatLien.HorsLigne, entree = { it.copy(reprise = pas) }), lien = EtatLien.HorsLigne))
        assertTrue(r.cibles.containsAll(listOf("Oui", "Nouveau trajet")))
    }

    // ── Route : le montage réel du bloc p8 (croquis 68 et 69), état calculé par PiloteRoute ──
    private fun tel(route: RouteVue, voiture: EtatVoiture = Jeu.LECTURE, lien: EtatLien = EtatLien.EnDirect) =
        FaussesPortes(voiture, lien, telephone = Jeu.TELEPHONE, route = route)
    @Test fun routeSansItineraire() { capture(tel(JeuRoute.route())) }
    /** Croquis 247 : l'accident et son détour ; l'aire touchée dans la frise ; la légende des icônes. */
    private val enRoute = JeuRoute.LOIN.copy(devant = listOf(
        PointDevant(SortePoint.Alerte, 1_800, "Accident", long = 900, sorte = "accident", id = "a1", detail = "voie de droite fermée", a = JeuRoute.T - 4 * 60_000, retardMin = 14, autreMin = 5),
        PointDevant(SortePoint.Aire, 12_000, "Aire des Tilleuls", prix = 1.789, lat = 48.1, lon = 2.1, restos = 2, cafe = "h24", toilettes = true, autoroute = true),
        PointDevant(SortePoint.Peage, 17_000, "Gare de Saint-Arnoult", prix = 8.4), PointDevant(SortePoint.Alerte, 23_000, "Travaux", sorte = "travaux", id = "a2"),
    ))
    @Test fun alerteEnRoute() { capture(tel(JeuRoute.route(enRoute))) }
    @Test fun aireTouchee() { capture(tel(JeuRoute.route(enRoute, avant = { it.geste(GesteAutoradio.PointFrise("a|Aire des Tilleuls"), JeuRoute.T) }))) }
    @Test fun routeGuidee() { capture(tel(JeuRoute.route(JeuRoute.GUIDEE))) }

    // ── Les lueurs du fond (croquis 177, planche D) : une lueur derrière la colonne du guidage, de la couleur de la flèche ──
    private val simple = JeuRoute.GUIDEE.copy(reste = JeuRoute.GUIDEE.reste!!.copy(etape = null), devant = JeuRoute.DEVANT.filter { it.t != work.igor.commun.guidage.SortePoint.Etape })
    @Test fun lueurSansTrajet() { capture(tel(JeuRoute.route()), lueursFigees = true) }
    /** La maison encore inconnue : ses boutons sont grisés, rien d'autre ne change. */
    @Test fun maisonInconnue() { capture(tel(JeuRoute.route(entree = { it.copy(maison = null) }))) }
    @Test fun lueurGuidageSimple() { capture(tel(JeuRoute.route(simple)), lueursFigees = true) }
    @Test fun lueurEtape() { capture(tel(JeuRoute.route(JeuRoute.GUIDEE)), lueursFigees = true) }
    @Test fun lueurGuidageDegrade() {
        val r = JeuRoute.route(simple)
        capture(tel(r.copy(guidage = r.guidage.copy(etat = work.igor.voiture.guidage.EtatColonne.Degrade,
            degrade = work.igor.voiture.guidage.VueDegrade("mode dégradé", "GPS de l'autoradio", "annonces un peu plus tôt, distances arrondies")))), lueursFigees = true)
    }
    /** À l'approche d'un radar : le rouge derrière la vitesse s'ajoute à la lueur du trajet. */
    @Test fun lueurRadar() {
        val r = JeuRoute.route(simple.copy(radar = work.igor.commun.guidage.RadarTrame(400, "Radar fixe", 90)))
        assertTrue("le jeu d'essai n'annonce pas le radar au milieu", r.milieu.milieu is work.igor.voiture.guidage.Milieu.Radar)
        capture(tel(r), lueursFigees = true)
    }

    // ── « Reprendre le trajet ? » par-dessus l'écran (croquis 183) : l'écran flouté dessous, ou un verre presque plein ──
    private fun reprise(question: Boolean, palier: work.igor.commun.theme.PalierVerre) {
        val e = work.igor.voiture.trajet.Reprise.encart(if (question) work.igor.voiture.trajet.PasReprise(null, work.igor.voiture.trajet.QuestionReprise(64, 40.2))
            else work.igor.voiture.trajet.PasReprise(null, bandeau = work.igor.voiture.trajet.BandeauReprise(true, "2 pauses · 25 min", 6)))
        capture(tel(JeuRoute.route(simple).copy(encartReprise = e)), lueursFigees = true, palier = palier)
    }
    @Test fun repriseQuestionFlou() = reprise(true, work.igor.commun.theme.PalierVerre.Flou)
    @Test fun repriseQuestionPlein() = reprise(true, work.igor.commun.theme.PalierVerre.Plein)
    @Test fun repriseFaiteFlou() = reprise(false, work.igor.commun.theme.PalierVerre.Flou)
    @Test fun repriseFaitePlein() = reprise(false, work.igor.commun.theme.PalierVerre.Plein)

    // ── « Parler à Igor » (croquis 170, V2b) : la zone du bas, l'écran sous sa vitre, la vitesse et la manœuvre nettes ──
    private fun parler(e: work.igor.voiture.ecrans.parler.EtatParler, route: RouteVue = JeuRoute.route(JeuRoute.GUIDEE), voiture: EtatVoiture = Jeu.LECTURE, o: Onglet = Onglet.Route) =
        capture(FaussesPortes(voiture, telephone = Jeu.TELEPHONE, route = route, parler = e), EtatEcrans(o).also { it.parler = true })
    private val micro = work.igor.voiture.ecrans.parler.LectureMicro(0.6f, 0.3f, false, true, work.igor.voiture.ecrans.parler.Verdict.Continue, 4)
    @Test fun parlerEcouteGuidee() {
        val r = parler(work.igor.voiture.ecrans.parler.EtatParler.Ecoute(micro, "mets la clim à vingt et un degrés s'il te plaît"))
        assertTrue(r.cibles.contains("Annuler")); assertTrue(r.cibles.contains("Envoyer"))
    }
    @Test fun parlerReflechit() { parler(work.igor.voiture.ecrans.parler.EtatParler.Reflechit(), o = Onglet.Telemetrie) }
    @Test fun parlerReponseEnRoulant() {
        parler(work.igor.voiture.ecrans.parler.EtatParler.Repond("La clim est réglée à 21 °C. Il fait 7 °C dehors, la buée devrait partir en deux minutes."))
    }
    @Test fun parlerReponseArret() {
        parler(work.igor.voiture.ecrans.parler.EtatParler.Repond(
            "Demain à Tours : nuageux le matin, éclaircies l'après-midi, 9 °C au plus. Pas de pluie prévue avant jeudi soir ; le vent reste faible.",
            ouiNon = true,
        ), route = JeuRoute.route(), voiture = Jeu.LECTURE.copy(mesures = Jeu.LECTURE.mesures + (Pids.VITESSE to Mesure(Pids.VITESSE, 0.0, Jeu.MAINTENANT))))
    }
    /** Un nom d'étape trop long : coupé par « … », l'heure reste entière. */
    @Test fun routeEtapeLongue() {
        val g = JeuRoute.GUIDEE
        capture(tel(JeuRoute.route(g.copy(reste = g.reste!!.copy(etape = g.reste!!.etape!!.copy(nom = "Boulangerie-pâtisserie de la place du Grand Marché"))))))
    }
    @Test fun routeJonction() { capture(tel(JeuRoute.route(JeuRoute.GUIDEE, JeuRoute.JONCTION))) }
    /** La fiche d'un point touché de la frise, au-dessus de lui (croquis 201) : une station, ses prix et son étape. */
    @Test fun routeStation() {
        val r = JeuRoute.route(JeuRoute.GUIDEE, JeuRoute.JONCTION); val f = r.frise!!
        val id = f.points.first { it.sorte == work.igor.commun.guidage.frise.SorteFrise.Station }.id
        val v = work.igor.commun.guidage.frise.Vignettes().also { it.touchePoint(id, f, Jeu.MAINTENANT) }.vue(f, JeuRoute.GUIDEE, 87.0, Jeu.MAINTENANT, java.time.ZoneOffset.UTC)!!
        assertTrue(capture(tel(r.copy(vignette = v))).cibles.any { it == "Ajouter en étape" })
    }
    @Test fun routeMoteurSport() { capture(tel(JeuRoute.route(avant = { JeuRoute.pousse(it) }))) }
    @Test fun routeItineraires() { capture(tel(JeuRoute.route(JeuRoute.ITINERAIRES))) }
    @Test fun routeEncartIgor() {
        capture(tel(JeuRoute.route(JeuRoute.LOIN, avant = { it.igor(JeuRoute.message("m1", "conseil", "conseil", "Pause conseillée", "Deux heures de route : une aire dans 12 km."), JeuRoute.T) })))
    }
    @Test fun routeAlerte() {
        capture(tel(JeuRoute.route(JeuRoute.LOIN, avant = { it.igor(JeuRoute.message("m2", "alerte", "alerte", "Alarme de la maison", "Le détecteur de l'entrée s'est déclenché."), JeuRoute.T) })))
    }
    @Test fun routeHorsLigneMontage() {
        val r = capture(tel(JeuRoute.route(lien = EtatLien.HorsLigne), Jeu.HORS_LIGNE, EtatLien.HorsLigne))
        sansErreurBloquante(r)
    }

    // ── Télémétrie (planche 2) ──
    @Test fun telemetrie() { capture(FaussesPortes(Jeu.LECTURE), sur(Onglet.Telemetrie), courbes = true) }
    @Test fun telemetrieHorsLigne() { sansErreurBloquante(capture(FaussesPortes(Jeu.HORS_LIGNE, EtatLien.HorsLigne), sur(Onglet.Telemetrie), courbes = true)) }
    @Test fun telemetrieLiaisonCoupee() { capture(FaussesPortes(Jeu.COUPEE), sur(Onglet.Telemetrie), courbes = true) }
    @Test fun telemetrieArret() { capture(FaussesPortes(Jeu.ARRET, reglages = Jeu.REGLAGES.copy(moteur = null)), sur(Onglet.Telemetrie)) }

    // ── Diagnostic (planche 3) ──
    @Test fun diagnostic() { capture(FaussesPortes(Jeu.CONTACT), sur(Onglet.Diagnostic)) }
    @Test fun diagnosticHorsLigne() { sansErreurBloquante(capture(FaussesPortes(Jeu.HORS_LIGNE, EtatLien.HorsLigne), sur(Onglet.Diagnostic))) }
    @Test fun diagnosticLiaisonCoupee() { capture(FaussesPortes(Jeu.COUPEE), sur(Onglet.Diagnostic)) }
    @Test fun diagnosticDefauts() { capture(FaussesPortes(Jeu.DEFAUTS), sur(Onglet.Diagnostic)) }
    /** Quatre défauts : la colonne défile, rien ne rétrécit. */
    @Test fun diagnosticNombreux() {
        val d = Jeu.EN_DEFAUT.copy(codes = Jeu.EN_DEFAUT.codes + listOf(work.igor.voiture.CodeDefaut("P0420", "catalyseur : rendement insuffisant"), work.igor.voiture.CodeDefaut("U0100", "dialogue avec le calculateur du moteur perdu")))
        capture(FaussesPortes(Jeu.DEFAUTS.copy(defauts = d)), sur(Onglet.Diagnostic))
    }
    @Test fun diagnosticJamaisLu() { capture(FaussesPortes(Jeu.ARRET), sur(Onglet.Diagnostic)) }
    @Test fun effacementConfirmation() {
        val etat = sur(Onglet.Diagnostic)
        etat.demande(GesteAutoradio.EffacerDefauts, Jeu.DEFAUTS)
        capture(FaussesPortes(Jeu.DEFAUTS), etat)
    }
    @Test fun effacementRefuse() {
        val etat = sur(Onglet.Diagnostic)
        etat.demande(GesteAutoradio.EffacerDefauts, Jeu.LECTURE)
        capture(FaussesPortes(Jeu.LECTURE), etat)
    }
    @Test fun effacementEnCours() { capture(FaussesPortes(Jeu.DEFAUTS), sur(Onglet.Diagnostic).also { it.effacement = EtatEffacement.EnCours(Jeu.MAINTENANT, null) }) }
    @Test fun effacementReussi() {
        capture(FaussesPortes(Jeu.efface(true, "Défauts effacés.")), sur(Onglet.Diagnostic).also { it.effacement = EtatEffacement.Reussi("Défauts effacés.", Jeu.MAINTENANT) })
    }
    @Test fun effacementRate() {
        capture(FaussesPortes(Jeu.DEFAUTS), sur(Onglet.Diagnostic).also { it.effacement = EtatEffacement.Rate("La voiture a refusé l'effacement.", Jeu.MAINTENANT) })
    }

    // ── Carnet (planche 4) ──
    @Test fun carnet() { capture(FaussesPortes(Jeu.CONTACT), sur(Onglet.Carnet)) }
    @Test fun carnetEcheancesProches() { sansErreurBloquante(capture(FaussesPortes(Jeu.HORS_LIGNE, EtatLien.HorsLigne, carnet = Jeu.CARNET_PROCHE), sur(Onglet.Carnet))) }
    @Test fun carnetJamaisRecu() { capture(FaussesPortes(Jeu.CONTACT, EtatLien.HorsLigne, carnet = null), sur(Onglet.Carnet)) }
    /** Le kilométrage vivant (12 km roulés depuis la lecture) et le bouton « Recaler » : le site sait recaler. */
    @Test fun carnetKmVivant() {
        val r = capture(FaussesPortes(Jeu.CONTACT, carnet = Jeu.CARNET.copy(recalage = true, roule = 12)), sur(Onglet.Carnet))
        assertTrue(r.cibles.contains("Recaler"))
    }
    /** Le pavé du recalage, une valeur tapée. */
    @Test fun carnetRecalage() {
        val etat = sur(Onglet.Carnet)
        etat.ouvreRecalage(Jeu.CONTACT)
        "123456".forEach { etat.tapeKm(ToucheKm.Chiffre(it.toString())) }
        capture(FaussesPortes(Jeu.CONTACT, carnet = Jeu.CARNET.copy(recalage = true)), etat)
    }
    /** « Plein fait » revient quand le site sait noter un plein, même sans bouton réglé chez la maison (croquis 147). */
    @Test fun carnetPleinSansBouton() {
        val r = capture(FaussesPortes(Jeu.CONTACT, carnet = Jeu.CARNET.copy(gestes = emptyList(), plein = true)), sur(Onglet.Carnet))
        assertTrue(r.cibles.contains(EtatEcrans.nomGeste(GesteCarnet.Plein)))
    }
    /** Rien n'est réglé sur le site : le bouton reste là, et dit ce qui manque. */
    @Test fun carnetPleinARegler() {
        val r = capture(FaussesPortes(Jeu.CONTACT, carnet = Jeu.CARNET.copy(gestes = emptyList(), plein = false)), sur(Onglet.Carnet).apply { refus = PLEIN_A_REGLER })
        assertTrue(r.cibles.contains("Plein fait")); assertTrue(PLEIN_A_REGLER in r.textes)
    }
    /** Le pavé du plein : litres tapés, prix de la station, compteur vivant, total. */
    @Test fun carnetPlein() {
        val etat = sur(Onglet.Carnet)
        etat.ouvrePlein(Jeu.CONTACT, km = 123_456, dernierPrix = 1.859)
        "42,57".forEach { etat.tapePlein(if (it == ',') ToucheKm.Virgule else ToucheKm.Chiffre(it.toString())) }
        etat.prixStation(1.799)
        val r = capture(FaussesPortes(Jeu.CONTACT, carnet = Jeu.CARNET.copy(plein = true)), etat)
        assertTrue(r.cibles.contains("Noter"))
    }
    /** Un recalage qui attend d'être envoyé. */
    @Test fun carnetRecalageEnAttente() {
        capture(FaussesPortes(Jeu.HORS_LIGNE, EtatLien.HorsLigne, carnet = Jeu.CARNET.copy(recalage = true, recalageEnAttente = 123_456, km = 123_456)), sur(Onglet.Carnet))
    }
    /** L'onglet « Trajets » du carnet (croquis 147, C) : la part du téléphone (lieux, péages) et celle de l'autoradio seule. */
    @Test fun carnetTrajets() {
        val etat = sur(Onglet.Carnet).apply { carnetTrajets = true }
        val r = capture(FaussesPortes(Jeu.CONTACT, trajets = Jeu.TRAJETS), etat)
        assertTrue(r.cibles.contains("Entretien"))
    }
    @Test fun carnetTrajetsHorsLigne() {
        val etat = sur(Onglet.Carnet).apply { carnetTrajets = true }
        capture(FaussesPortes(Jeu.HORS_LIGNE, EtatLien.HorsLigne, trajets = TrajetsCarnet(Jeu.MAINTENANT, emptyList(), "hors ligne")), etat)
    }
    @Test fun carnetConfirmation() {
        val etat = sur(Onglet.Carnet)
        etat.demande(GesteAutoradio.Carnet(GesteCarnet.Plein), Jeu.CONTACT)
        capture(FaussesPortes(Jeu.CONTACT), etat)
    }

    // ── Réglages (planches 5 à 15) ──
    @Test fun reglages() { capture(FaussesPortes(Jeu.CONTACT), sur(Onglet.Reglages)) }
    @Test fun obd() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.Obd)) }
    @Test fun obdRecherche() { capture(FaussesPortes(Jeu.RECHERCHE, EtatLien.HorsLigne), page(PageReglages.Obd)) }
    @Test fun obdAdaptateur() { capture(FaussesPortes(Jeu.CONTACT, reglages = Jeu.REGLAGES.copy(essaiLiaison = "L'adaptateur répond (ELM327 v2.3).")), page(PageReglages.Adaptateur)) }
    @Test fun obdProtocole() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.Protocole)) }
    @Test fun obdMesures() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.Mesures)) }
    @Test fun obdDefauts() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.Defauts)) }
    @Test fun obdDefautsPresents() { capture(FaussesPortes(Jeu.DEFAUTS.copy(mesures = Jeu.MESURES)), page(PageReglages.Defauts)) }
    /** Les chiffres d'usine : deux réglés ici, les autres pris du carnet (en gris). */
    @Test fun obdMoteur() {
        val r = Jeu.REGLAGES.copy(
            chiffresLocaux = mapOf(ChampMoteur.Chevaux to 120, ChampMoteur.FinPlateau to 3000),
            chiffresIgor = mapOf(ChampMoteur.Chevaux to 110, ChampMoteur.RegimePuissance to 4200, ChampMoteur.Couple to 280, ChampMoteur.RegimeCouple to 1800),
        )
        capture(FaussesPortes(Jeu.CONTACT, reglages = r), page(PageReglages.Moteur))
    }
    @Test fun obdEnvoi() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.Envoi)) }
    @Test fun obdEnvoiHorsLigne() {
        val r = capture(FaussesPortes(Jeu.HORS_LIGNE.copy(file = Jeu.FILE_HORS_LIGNE.copy(refuses = 1)), EtatLien.HorsLigne), page(PageReglages.Envoi))
        // L'écran 11 redessiné : rien de Home Assistant, ni adresse, ni jeton, ni MQTT, ni YAML.
        for (mot in listOf("Home Assistant", "webhook", "MQTT", "YAML", "jeton", "Jeton", "https")) assertFalse(mot, r.textes.any { it.contains(mot) })
        assertTrue(r.cibles.contains("Envoyer maintenant"))
    }
    /** Le site refuse (non réglé sur la VM) : la raison est dite en clair, dans l'envoi comme pour le carnet ; ni adresse ni jeton. */
    @Test fun obdEnvoiRefuse() {
        val r = capture(
            FaussesPortes(Jeu.CONTACT.copy(file = Jeu.FILE_HORS_LIGNE.copy(horsLigne = false, arret = work.igor.voiture.envoi.ArretFile.NonRegle)), carnet = null,
                reglages = Jeu.REGLAGES.copy(refusCarnet = work.igor.voiture.envoi.ArretFile.NonRegle)),
            page(PageReglages.Envoi),
        )
        assertTrue(r.textes.any { it.contains("non réglé sur la VM d'Igor (503)") })
        for (mot in listOf("https", "jeton", "Jeton")) assertFalse(mot, r.textes.any { it.contains(mot) })
    }
    @Test fun obdEnvoiNonAppaire() { capture(FaussesPortes(Jeu.CONTACT.copy(file = Jeu.FILE_HORS_LIGNE), EtatLien.NonAppaire, reglages = Jeu.REGLAGES.copy(site = null)), page(PageReglages.Envoi)) }
    @Test fun obdQuand() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.Quand)) }
    @Test fun obdJournal() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.Journal)) }
    @Test fun gps() { capture(FaussesPortes(Jeu.LECTURE), page(PageReglages.Gps)) }
    @Test fun gpsSansPosition() { capture(FaussesPortes(Jeu.MOTEUR_COUPE, reglages = Jeu.REGLAGES.copy(positionFictive = false)), page(PageReglages.Gps)) }
    @Test fun igor() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.Igor)) }
    @Test fun igorOublier() {
        val etat = page(PageReglages.Igor)
        etat.demande(GesteAutoradio.OublierAppareil, Jeu.CONTACT)
        capture(FaussesPortes(Jeu.CONTACT), etat)
    }
    @Test fun demarrage() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.Demarrage)) }
    @Test fun cetEcran() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.CetEcran)) }
    /** « Croquis des carrefours : Non » choisi. */
    @Test fun cetEcranChoisis() {
        val r = Jeu.REGLAGES.copy(allumes = Jeu.REGLAGES.allumes + Interrupteur.SansCroquisCarrefours)
        capture(FaussesPortes(Jeu.CONTACT, reglages = r), page(PageReglages.CetEcran))
    }
    @Test fun boite() {
        capture(FaussesPortes(Jeu.CONTACT, reglages = Jeu.REGLAGES.copy(rapportsAppris = listOf(8.1, 14.6, 22.9, 31.0, 39.8))), page(PageReglages.Boite))
    }
    @Test fun voix() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.Voix)) }
    @Test fun igorRoute() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.IgorRoute)) }
    @Test fun essaiMicro() {
        // Des résultats inventés : ce que la capture de l'autoradio pourrait montrer (un micro faible, VC refusé).
        val e = work.igor.voiture.ecrans.parler.EssaiMicro
        fun l(s: Int, hz: Int, c: Int?, m: Int?, refus: String? = null, muet: Boolean = false, mr: Boolean = false) =
            work.igor.voiture.ecrans.parler.LigneEssaiMicro(s, hz, if (mr) work.igor.voiture.ecrans.parler.Lecteur.MediaRecorder else work.igor.voiture.ecrans.parler.Lecteur.AudioRecord, refus, c, m, muet)
        val lignes = listOf(
            l(e.DEFAULT, 16_000, 180, 41), l(e.DEFAULT, 48_000, 175, 40),
            l(e.MIC, 16_000, 210, 47), l(e.MIC, 48_000, 205, 46),
            l(e.VOICE_RECOGNITION, 16_000, 1_840, 320), l(e.VOICE_RECOGNITION, 48_000, 1_790, 311),
            l(e.VOICE_COMMUNICATION, 16_000, null, null, refus = "non initialisé"), l(e.VOICE_COMMUNICATION, 48_000, null, null, refus = "non initialisé"),
            l(e.CAMCORDER, 16_000, 3, 1), l(e.CAMCORDER, 48_000, 0, 0, muet = true),
            l(e.UNPROCESSED, 16_000, null, null, refus = "tampon -2"), l(e.UNPROCESSED, 48_000, null, null, refus = "tampon -2"),
            l(e.MIC, 16_000, 240, null, mr = true),
        )
        val vu = work.igor.voiture.ecrans.parler.EssaiMicroVu(false, e.appareil(29, "UNISOC", "UIS7862"), lignes, autres = 0)
        capture(FaussesPortes(Jeu.CONTACT, reglages = Jeu.REGLAGES.copy(essaiMicro = vu)), page(PageReglages.EssaiMicro))
    }
    /** Réglages → Igor → « Micro de Parler à Igor » : la source (VC choisi) et la méthode. */
    @Test fun micro() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.Micro)) }
    /** Le test du boîtier CAN : avant, pendant, et un résultat inventé. */
    @Test fun essaiCanAvant() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.EssaiCan)) }
    @Test fun essaiCanAutorisation() {
        val e = work.igor.voiture.can.EssaiCanVu(work.igor.voiture.can.EtapeCan.Autorisation, "Android SDK 29")
        capture(FaussesPortes(Jeu.CONTACT, reglages = Jeu.REGLAGES.copy(essaiCan = e)), page(PageReglages.EssaiCan))
    }
    @Test fun essaiCan() {
        val r = work.igor.voiture.can.ReleveCan("Android SDK 29 · UNISOC", emptySet())
        r.voit("exemple.lanceur", "Accueil", listOf("Musique"))
        val t = listOf("Trip1", "Instant fuel", "6,4 L/100KM", "Mileage", "512 KM", "Trip2", "Average fuel", "7,1 L/100KM", "Average speed", "48 KM/H", "Total distance", "1204 KM", "Clear")
        r.voit("exemple.ordinateur", "exemple.ordinateur.TripActivity", t); r.voit("exemple.ordinateur", "", t.map { it.replace("6,4", "6,1") })
        r.touche("F7")
        capture(FaussesPortes(Jeu.CONTACT, reglages = Jeu.REGLAGES.copy(essaiCan = r.vu(work.igor.voiture.can.EtapeCan.Fini, listOf("service CanService", "message TripReceiver")))), page(PageReglages.EssaiCan))
    }
    @Test fun sondeCanAvant() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.SondeCan)) }
    @Test fun sondeCan() {
        fun l(n: String, a: work.igor.voiture.can.AvisSonde, d: String) = work.igor.voiture.can.LigneSonde(n, a, d)
        val b = work.igor.voiture.can.AvisSonde.Bon; val p = work.igor.voiture.can.AvisSonde.Partiel; val n = work.igor.voiture.can.AvisSonde.Aucun
        val vu = work.igor.voiture.can.SondeCanVue(false, 300, listOf(
            l("Page des consommations", b, "412 lectures, 96 changements, dont 90 en roulant, toutes les 1,2 s"), l("Sous la page d'Igor", b, "toujours lisible"),
            l("Autonomie", b, "512 km"), l("Compteur total", n, "absent de la page"), l("Service du boîtier", p, "réponse reçue, langage inconnu"),
            l("Messages du boîtier", n, "18 essayés, 0 reçu"), l("Trames dans le journal", p, "accès à autoriser par câble"), l("Touches du volant", n, "aucune"), l("Kilométrage par OBD", n, "mesure A6 absente"),
        ), "Download/igor-boitier-can.txt")
        capture(FaussesPortes(Jeu.CONTACT, reglages = Jeu.REGLAGES.copy(sondeCan = vu)), page(PageReglages.SondeCan))
    }
    @Test fun volant() { capture(FaussesPortes(Jeu.CONTACT, reglages = Jeu.REGLAGES.copy(allumes = Jeu.REGLAGES.allumes + Interrupteur.BoutonsVolant)), page(PageReglages.Volant)) }
    /** L'ordinateur de bord (croquis 250) : en direct de la voiture, puis calculé par Igor. */
    private val bordLu = work.igor.voiture.can.ValeursBord(Jeu.MAINTENANT, 6.4, 480.0, work.igor.voiture.can.TrajetBord(8.3, 52.0, 3811.0), work.igor.voiture.can.TrajetBord(7.1, 48.0, 214.0))
    private fun bord(e: EtatVoiture, l: work.igor.voiture.can.ValeursBord?, auto: Double?) = work.igor.voiture.ecrans.route.PiloteRoute(zone = Jeu.ZONE).let { p ->
        for (i in 0..40) p.consommation.instant(e.trajet, 50.0)
        p.tour(work.igor.voiture.ecrans.route.EntreeRoute(Jeu.MAINTENANT, e, prixLitre = 1.799, bord = l, bordRecent = l, autonomieKm = auto, consoAutonomie = 7.0)).vue
    }.let { v -> v.copy(bord = v.bord.copy(courbe = List(30) { 6.5 + 2.5 * kotlin.math.sin(it / 3.0) })) }
    @Test fun ordinateurDeBord() {
        val r = capture(FaussesPortes(Jeu.LECTURE, route = bord(Jeu.LECTURE, bordLu, 480.0)), EtatEcrans().also { it.ouvreBord() })
        assertTrue(r.cibles.contains("Retour"))
    }
    @Test fun ordinateurDeBordCalcule() { capture(FaussesPortes(Jeu.LECTURE, route = bord(Jeu.LECTURE, null, 92.0)), EtatEcrans().also { it.ouvreBord() }) }
    /** L'autonomie dans la tête : en direct, puis sur la réserve. */
    @Test fun routeAutonomie() {
        val r = capture(FaussesPortes(Jeu.LECTURE, route = bord(Jeu.LECTURE, bordLu, 480.0)), EtatEcrans())
        assertTrue(r.cibles.contains("Carburant"))
    }
    @Test fun routeReserve() { capture(FaussesPortes(Jeu.LECTURE, route = bord(Jeu.LECTURE, null, 88.0)), EtatEcrans()) }
    /** La page Carburant et le plein détecté (croquis 251). */
    private fun carburant(km: Double, l: work.igor.voiture.can.ValeursBord?, seul: PleinVoiture? = null): Releve {
        val base = FaussesPortes(Jeu.LECTURE, route = bord(Jeu.LECTURE, l, km), carnet = Jeu.CARNET.copy(moisEur = 164.0, plein = true))
        return capture(object : PortesAutoradio by base { override val pleinSeul = MutableStateFlow(seul) }, EtatEcrans().also { it.ouvreCarburant() })
    }
    private val detecte = PleinVoiture("station des Tilleuls", "Gazole", 1.749, 84_512, 45.0, gainKm = 640)
    @Test fun pageCarburant() { val r = carburant(550.0, bordLu.copy(autonomieKm = 550.0)); assertTrue("${r.cibles}", r.cibles.containsAll(listOf("Retour", "Plein fait", "Stations"))) }
    @Test fun pageCarburantReserve() { assertTrue("Modifier" in carburant(74.0, null, detecte.copy(note = true, seul = true)).cibles) }
    @Test fun pageCarburantInconnue() { capture(FaussesPortes(Jeu.CONTACT, carnet = null), EtatEcrans().also { it.ouvreCarburant() }) }
    @Test fun pleinDetecte() {
        val base = FaussesPortes(Jeu.LECTURE, route = bord(Jeu.LECTURE, bordLu, 700.0))
        val r = capture(object : PortesAutoradio by base { override val pleinPropose = MutableStateFlow<PleinVoiture?>(detecte) })
        assertTrue("${r.cibles}", r.cibles.containsAll(listOf("Confirmer", "Ce n'est pas un plein", "Un litre de moins", "Un centime de plus")))
        assertTrue("${r.textes}", r.textes.any { "78,71" in it })
    }
    @Test fun pleinNoteSeul() { assertTrue("Annuler" in plein(detecte.copy(note = true, seul = true)).cibles) }
    @Test fun carnetKmVoiture() { capture(FaussesPortes(Jeu.CONTACT, carnet = Jeu.CARNET.copy(recalage = true, kmVoiture = true)), sur(Onglet.Carnet)) }
    @Test fun essaiMicroAvant() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.EssaiMicro)) }
    @Test fun lanceurs() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.Lanceurs)) }
    @Test fun chercher() { capture(FaussesPortes(Jeu.LECTURE), EtatEcrans().also { it.ouvreChercher(work.igor.voiture.guidage.SorteRecherche.Destination) }) }
    @Test fun stations() { capture(FaussesPortes(Jeu.LECTURE), EtatEcrans().also { it.ouvreStations(false, work.igor.voiture.ecrans.route.Carburant.Gazole) }) }
    /** Croquis 248 : « Trajet », la route en bande et trois pauses. */
    private val jeuTrajet = work.igor.voiture.ecrans.route.SurLeTrajetAutoradioTest
    private val routeTrajet = JeuRoute.route(JeuRoute.GUIDEE).copy(trajet = jeuTrajet.TRAJET, reservoir = work.igor.voiture.ecrans.route.Reservoir(48, 310))
    @Test fun surLeTrajet() {
        val e = EtatEcrans().also { it.ouvreSurLeTrajet("gazole") }
        e.surLeTrajet!!.lieux = jeuTrajet.STATIONS + jeuTrajet.COMMERCES
        val r = capture(FaussesPortes(Jeu.LECTURE, route = routeTrajet), e)
        assertTrue(r.textes.any { it == "Aire des Ormes" } && r.cibles.count { it == "Ajouter en étape" } == 3)
    }
    @Test fun surLeTrajetIndisponible() {
        val e = EtatEcrans().also { it.ouvreSurLeTrajet("gazole") }
        e.surLeTrajet!!.refus = work.igor.voiture.ecrans.route.ReglesSurLeTrajet.INDISPONIBLE
        capture(FaussesPortes(Jeu.LECTURE, route = JeuRoute.route(JeuRoute.GUIDEE)), e)
    }
    private fun stationsTrajet(guide: Boolean) = EtatEcrans().also {
        it.ouvreStations(guide, work.igor.voiture.ecrans.route.Carburant.Gazole)
        it.stations!!.liste = work.igor.voiture.ecrans.route.ListeStations.Trouvees(jeuTrajet.STATIONS.map { s -> work.igor.voiture.ecrans.route.ReglesStations.de(s, work.igor.voiture.ecrans.route.Carburant.Gazole) }, null)
    }
    @Test fun stationsSurLeTrajet() { capture(FaussesPortes(Jeu.LECTURE, route = routeTrajet), stationsTrajet(true)) }
    @Test fun stationsCarburants() { capture(FaussesPortes(Jeu.LECTURE, route = routeTrajet.copy(reservoir = null)), stationsTrajet(true).also { it.stations!!.choix = true }) }
    @Test fun aPropos() { capture(FaussesPortes(Jeu.CONTACT), page(PageReglages.APropos)) }

    // ── Plus et Parler à Igor (planches 16 et 17) ──
    @Test fun plus() {
        val r = capture(FaussesPortes(Jeu.CONTACT), EtatEcrans().also { it.plus = true })
        // Les tuiles sans contenu décidé ne sont montrées nulle part.
        for (mot in listOf("Étalonnage", "Garage", "Favoris", "Carte", "Calendrier", "Historique")) assertFalse(mot, r.textes.any { it == mot })
    }
    @Test fun parler() { capture(FaussesPortes(Jeu.CONTACT), EtatEcrans().also { it.parler = true }) }

    /** Hors ligne : c'est dit, rien ne barre l'écran, les cinq onglets et la voix restent à portée. */
    private fun sansErreurBloquante(r: Releve) {
        assertTrue("« hors ligne » n'est pas dit", r.textes.any { it.contains("hors ligne") })
        for (o in Onglet.entries) assertTrue(o.nom, r.cibles.contains(o.nom))
        for (mot in listOf("Erreur", "erreur", "Impossible", "Réessayer", "Annuler")) assertFalse(mot, r.textes.any { it.contains(mot) })
    }
}

private fun gabarit(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)

/** L'autoradio, 1024 × 600 à 160 dpi : la planche du croquis, telle quelle. */
class Autoradio1024Shots : CapturesAutoradio(gabarit(1024, 600, 160, Density.MEDIUM))

/** L'autoradio, 1280 × 720 à 240 dpi (853 × 480 dp) : le cas le plus serré, la planche à 0,8. */
class Autoradio1280Shots : CapturesAutoradio(gabarit(1280, 720, 240, Density.HIGH))
