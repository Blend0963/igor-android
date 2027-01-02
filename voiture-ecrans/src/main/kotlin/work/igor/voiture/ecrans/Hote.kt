package work.igor.voiture.ecrans

import work.igor.theme.clavier.auDessusDuClavier
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import java.util.TimeZone
import kotlinx.coroutines.delay
import work.igor.theme.Lettres
import work.igor.theme.LocalFondFlou
import work.igor.theme.LocalPalierDessin
import work.igor.theme.LueursDuFond
import work.igor.theme.fondIgor
import work.igor.theme.gardePourFlou
import work.igor.theme.rememberFondFlou
import work.igor.theme.verreFlottant
import work.igor.voiture.EtatVoiture
import work.igor.voiture.ecrans.degrade.CoucheReprise
import work.igor.voiture.ecrans.lanceurs.BarreLanceurs
import work.igor.voiture.ecrans.messages.EcranMessage
import work.igor.voiture.ecrans.musique.CarteContinuer
import work.igor.voiture.ecrans.parler.SpecEcouteAutoradio
import work.igor.voiture.ecrans.route.Chercher
import work.igor.voiture.ecrans.route.FenetreEtapes
import work.igor.voiture.ecrans.route.FenetreSurLeTrajet
import work.igor.voiture.ecrans.route.Stations

/** Ce qu'un écran reçoit : des copies d'états, l'heure, et où rendre ses gestes. Jamais le réseau. */
class Vue(
    val voiture: EtatVoiture, val lien: EtatLien, val carnet: CarnetVu?, val telephone: TelephoneVu?, val reglages: ReglagesAutoradio,
    val maintenant: Long, val zone: TimeZone, val etat: EtatEcrans,
    /** Un geste demandé : confirmé d'abord s'il le faut (voir [EtatEcrans.demande]). */
    val geste: (GesteAutoradio) -> Unit,
) {
    fun allume(i: Interrupteur): Boolean = i in reglages.allumes
    val ignores: Set<String> get() = reglages.ignores.map { it.code }.toSet()
}

/** La fenêtre de l'autoradio qui s'ouvre (croquis 176) : elle monte de 14 px en fondu, 220 ms ; [posee] : déjà là, sans mouvement. */
@Composable
private fun fenetreQuiSeLeve(posee: Boolean): Modifier {
    val part = remember { Animatable(if (posee) 1f else 0f) }
    LaunchedEffect(Unit) { if (part.value < 1f) part.animateTo(1f, work.igor.theme.mouvement(work.igor.commun.theme.Mouvement.ETAT_MS)) }
    return Modifier.graphicsLayer { val p = part.value; if (p < 1f) { alpha = p; translationY = work.igor.commun.theme.Mouvement.leveeFenetre(p, 14.dp.toPx()) } }
}

/**
 * Les écrans de l'autoradio : le bandeau et ses onglets, les réglages à deux colonnes, « Plus », « Parler à Igor ».
 * [etat], [horloge] et [zone] ont leurs valeurs d'usage ; les captures les fixent.
 */
@Composable
fun HoteAutoradio(
    portes: PortesAutoradio,
    etat: EtatEcrans = remember { EtatEcrans() },
    horloge: () -> Long = System::currentTimeMillis,
    zone: TimeZone = TimeZone.getDefault(),
) {
    // L'écran suit l'état de la voiture au plus quatre fois par seconde : l'OBD en donne une dizaine (KWP2000), et
    // chaque fois tout l'écran se recomposait sur l'Unisoc de l'autoradio. Les barres glissent entre deux ([Fluidite]).
    val voiture by remember(portes.voiture) { portes.voiture.auPlusToutesLes(Fluidite.ECRAN_MS) }.collectAsState(portes.voiture.value)
    val lien by portes.lien.collectAsState()
    val carnet by portes.carnet.collectAsState()
    val telephone by portes.telephone.collectAsState()
    val meteo by portes.meteo.collectAsState()
    val reglages by portes.reglages.etat.collectAsState()
    val route by portes.route.collectAsState()
    val message by portes.message.collectAsState()
    val trajets by portes.trajets.collectAsState()
    val arrivee by portes.arrivee.collectAsState()
    val pleinPropose by portes.pleinPropose.collectAsState()
    val pleinSeul by portes.pleinSeul.collectAsState()
    val peage by portes.peage.collectAsState()
    val notee by portes.carteNotee.collectAsState()

    var maintenant by remember { mutableLongStateOf(horloge()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            maintenant = horloge()
        }
    }
    // Les courbes de la télémétrie gardent chaque relevé, même ceux que l'écran saute ; et l'heure fait encore avancer
    // l'effacement des défauts une fois par seconde.
    LaunchedEffect(portes.voiture) { portes.voiture.collect { etat.recoit(it, portes.reglages.etat.value.moteur, horloge()) } }
    LaunchedEffect(maintenant) { etat.recoit(portes.voiture.value, reglages.moteur, maintenant) }
    LaunchedEffect(etat.refus) {
        if (etat.refus != null) {
            delay(6_000)
            etat.refus = null
        }
    }
    val recouvert = etat.parler || message != null
    // « Reprendre le trajet ? » n'arrête rien : portails, recherche et fenêtres servent pendant qu'elle est là ; elle se
    // retire d'elle-même devant eux, et son choix par défaut s'applique. Les autres cartes, elles, attendent leur tour.
    val repriseLa = route.encartReprise != null
    val repriseAuDepart = remember { repriseLa }
    // Un portail ne se commande pas à travers ce qui le couvre, ni sur une fenêtre oubliée dessous.
    LaunchedEffect(recouvert, etat.portails, reglages.portails.isEmpty()) { if (etat.portails != null && (recouvert || reglages.portails.isEmpty())) etat.fermeFenetres() }
    if (LocalOnBackPressedDispatcherOwner.current != null) {
        BackHandler(enabled = arrivee?.pas == work.igor.voiture.ecrans.musique.PasArrivee.Propose && !recouvert && !repriseLa) { portes.reponseArrivee(false) }
        BackHandler(enabled = pleinPropose?.let { it.gainKm != null && !it.note } == true && !recouvert && !etat.aRefermer) { portes.reponsePlein(ReponsePlein.Fermer) }
        BackHandler(enabled = message != null) { portes.geste(GesteAutoradio.ArreterMessage) }
        BackHandler(enabled = message == null && etat.aRefermer) { etat.retour() }
    }

    val vue = Vue(voiture, lien, carnet, telephone, reglages, maintenant, zone, etat) { g -> etat.demande(g, voiture, reglages, horloge())?.let(portes::geste) }
    // Croquis 201 : « Parler à Igor » étire la pilule rouge sur la barre du bas ; rien d'autre ne bouge à l'écran.
    val reduits = work.igor.theme.animationsReduites()
    val enGuidage = guide(route)
    var largeurParler by remember { mutableStateOf<androidx.compose.ui.unit.Dp?>(null) }
    var motParler by remember { mutableStateOf<String?>(null) }
    // Les lanceurs reviennent dès que la barre de la voix commence à rentrer dans sa pilule.
    var rentre by remember { mutableStateOf(false) }
    LaunchedEffect(etat.parler) { if (etat.parler) { motParler = null; rentre = false } }
    LaunchedEffect(motParler) { if (motParler != null) { delay(SpecEcouteAutoradio.LIBELLE_MS); motParler = null } }
    val palier = LocalPalierDessin.current
    // Croquis 183 : l'écran n'est gardé pour être flouté que lorsqu'un encart est posé dessus.
    val fondFlou = rememberFondFlou(voulu = etat.refus != null || message != null || arrivee != null, palier = palier)
    val vitesseKmh = voiture.mesures[Pids.VITESSE]?.valeur
    val contexte = ContexteEcoute(
        enRoulant = SpecEcouteAutoradio.enRoulant(vitesseKmh),
        manoeuvreProche = enGuidage && SpecEcouteAutoradio.manoeuvreProche(route.guidage.virage?.distance),
        mouvementsReduits = reduits,
        onFin = { mot -> if (mot == null) rentre = true else motParler = mot },
    )
    // Croquis 176 : une fenêtre se lève de 14 px en fondu (220 ms) ; rien d'autre ne bouge. Celles déjà ouvertes quand
    // l'écran se compose (une rotation, les captures) sont posées d'un coup : on retient LESQUELLES (chaque ouverture crée
    // son propre objet), pas « la première composition » : la page se compose plus tard que cet hôte.
    val auDepart = remember { etat.fenetresOuvertes() }
    val arriveeAuDepart = remember { arrivee != null }
    val pleinAuDepart = remember { pleinPropose != null }
    val peageAuDepart = remember { peage != null }
    val noteeAuDepart = remember { notee?.cle }
    val leve: @Composable (Any) -> Modifier = { f -> fenetreQuiSeLeve(posee = reduits || auDepart.any { it === f }) }
    val horsLigne = route.horsLigne != null || lien != EtatLien.EnDirect
    // Un bouton du volant : la barre de la voix sur la page où l'on est, ou l'ordinateur de bord.
    val demande by portes.demande.collectAsState()
    LaunchedEffect(demande) {
        val d = demande ?: return@LaunchedEffect
        portes.demandeFaite()
        if (message == null) when (d) {
            DemandeAutoradio.Parler -> if (horsLigne) etat.refus = TUNNEL_NON_CONNECTE else etat.parler = true
            DemandeAutoradio.Bord -> etat.ouvreBord()
        }
    }
    val lanceurs = remember(reglages.lanceurs) { (reglages.lanceurs ?: BarreLanceurs.DEPART).visibles() }
    // La barre du bas est là sur les cinq onglets ; « Plus » et les pages des Réglages prennent toute la hauteur, comme avant.
    val barre = !etat.plus && !(etat.onglet == Onglet.Reglages && etat.page != PageReglages.Accueil)
    Planche {
      LueursDuFond(LueurAutoradio.voulue(LueurAutoradio.couleur(etat.onglet, etat.plus, route.milieu.milieu, route.guidage.etat, route.guidage.etape != null, route.igor.bandeauRougi)), null)
      CompositionLocalProvider(LocalContexteEcoute provides contexte, LocalMotParler provides motParler, LocalLargeurParler provides largeurParler) {
        Box(Modifier.fillMaxSize().gardePourFlou(fondFlou)) {
        // La page commence sous la tête et va jusqu'au bas de l'écran ; elle se retire elle-même de ses bords ([corps]).
        // Rien ne la coupe en haut ni en bas : ses ombres passent sous la tête et sous la barre.
        Box(Modifier.fillMaxSize().padding(top = HAUTEUR_TETE).auDessusDuClavier()) {
            if (etat.plus) CotesAnciennes { EcranPlus(vue) }
            else PagesOnglets(vue, route, chercheur = portes.geo, trajets = trajets, lisTrajets = portes::lisTrajets)
        }
        Tete(vue, meteo, route.igor, route.carburant)
        // Rien ne doit pouvoir commander un portail à travers une question ou un message posé par-dessus.
        val portailsActif = !recouvert && etat.confirmation == null && etat.refus == null
        if (barre) etat.portails?.takeIf { reglages.portails.isNotEmpty() && etat.confirmation?.geste !is GesteAutoradio.OuvrirPortail }?.let { p ->
            // Croquis 241, choix A : pas de voile, la vitesse et la route restent visibles ; toucher à côté ferme, sans rien d'autre.
            Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClickLabel = "Fermer les portails", role = Role.Button) { etat.fermeFenetres() })
            androidx.compose.runtime.key(p) {
                work.igor.voiture.ecrans.portails.MenuPortails(
                    reglages.portails, voiture.position, maintenant, portailsActif, Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 112.dp).then(leve(p)),
                    onFerme = { etat.fermeFenetres() }, onTenu = { vue.geste(GesteAutoradio.OuvrirPortail(it.numero)) },
                )
            }
        }
        if (barre) BarreBas(
            lanceurs, onLanceur = { lance(vue, route, it) }, onParler = { etat.parler = true }, onPlus = { etat.fermeFenetres(); etat.plus = true },
            parlerActif = !horsLigne, partie = etat.parler && !rentre, reduits = reduits,
            onPilule = { largeurParler = it }, portails = reglages.portails.size, portailsActif = portailsActif, portailsOuverts = etat.portails != null,
            onPortails = { etat.basculePortails() },
            modifier = Modifier.align(Alignment.BottomCenter).padding(start = MARGE_BARRE, end = MARGE_BARRE, bottom = 12.dp),
        )
        // Aux cotes du croquis 238.
        etat.musique?.let { m ->
            Box(Modifier.fillMaxSize().then(leve(m)).arreteToucher().fondIgor(autoradio = true)) {
                work.igor.voiture.ecrans.musique.PageMusique(m, portes.musique, horsLigne = reglages.tunnel.etat == work.igor.voiture.tunnel.EtatTunnel.Direct || lien != EtatLien.EnDirect, onFerme = { etat.fermeFenetres() }, horloge = horloge, partout = portes.partout)
            }
        }
        etat.bord?.let { b ->
            Box(Modifier.fillMaxSize().then(leve(b)).arreteToucher().fondIgor(autoradio = true)) {
                work.igor.voiture.ecrans.bord.PageBord(route.bord, maintenant, zone) { etat.fermeFenetres() }
            }
        }
        etat.carburant?.let { c ->
            Box(Modifier.fillMaxSize().then(leve(c)).arreteToucher().fondIgor(autoradio = true)) {
                val vu = work.igor.voiture.ecrans.bord.CarburantRegles.vue(route.bord, route.reservoir, route.consoApprise, carnet, pleinSeul, maintenant, zone)
                work.igor.voiture.ecrans.bord.PageCarburant(
                    vu, maintenant, zone, onRetour = { etat.fermeFenetres() }, onStations = { etat.ouvreStations(enGuidage, reglages.carburant) },
                    onPlein = { ReglesPlein.blocage(voiture)?.let { etat.refus = it } ?: run { etat.va(Onglet.Carnet); if (carnet?.plein == true) etat.ouvrePlein(voiture, carnet?.km, reglages.dernierPrixLitre) else etat.refus = PLEIN_A_REGLER } },
                    onModifier = { ReglesPlein.blocage(voiture)?.let { etat.refus = it } ?: run { etat.fermeFenetres(); portes.reponsePlein(ReponsePlein.Modifier) } },
                )
            }
        }
        CotesAnciennes {
        // Chercher et Stations : des fenêtres plein écran ; le retour d'Android les ferme.
        etat.chercher?.let { c ->
            Box(Modifier.fillMaxSize().then(leve(c)).arreteToucher().fondIgor(autoradio = true)) {
                Chercher(
                    c, voiture.mesures[Pids.VITESSE]?.valeur?.takeIf { Regles.enLecture(voiture) }, guide(route),
                    onGeste = { g -> etat.fermeFenetres(); vue.geste(GesteAutoradio.Trajet(g)) },
                    onVoix = { etat.fermeFenetres(); etat.parler = true }, onFerme = { etat.fermeFenetres() }, chercheur = portes.geo,
                    historique = route.recents, onEffacer = { vue.geste(GesteAutoradio.EffacerHistorique) },
                )
            }
        }
        etat.stations?.let { st ->
            Box(Modifier.fillMaxSize().then(leve(st)).arreteToucher().fondIgor(autoradio = true)) {
                Stations(
                    st, guide(route), route.reservoir,
                    onGeste = { g -> etat.fermeFenetres(); vue.geste(GesteAutoradio.Trajet(g)) }, onFerme = { etat.fermeFenetres() },
                    chercheur = portes.geo, onCarburant = { vue.geste(GesteAutoradio.ChoisirCarburant(it)) },
                )
            }
        }
        etat.surLeTrajet?.let { s ->
            Box(Modifier.fillMaxSize().then(leve(s)).arreteToucher().fondIgor(autoradio = true)) {
                work.igor.voiture.ecrans.route.FenetreSurLeTrajet(
                    s, route.trajet, maintenant, zone.toZoneId(), onGeste = { g -> etat.fermeFenetres(); vue.geste(GesteAutoradio.Trajet(g)) }, onFerme = { etat.fermeFenetres() }, chercheur = portes.geo,
                )
            }
        }
        etat.appels?.let { t ->
            Box(Modifier.fillMaxSize().then(leve(t)).arreteToucher().fondIgor(autoradio = true)) {
                work.igor.voiture.ecrans.telephone.PageTelephone(t, portes.appels, horsLigne = reglages.tunnel.etat == work.igor.voiture.tunnel.EtatTunnel.Direct || lien != EtatLien.EnDirect, zone = zone.toZoneId(), onFerme = { etat.fermeFenetres() })
            }
        }
        if (etat.etapes) {
            Box(Modifier.fillMaxSize().then(leve(etat.fenetreEtapes)).arreteToucher().fondIgor(autoradio = true)) {
                work.igor.voiture.ecrans.route.FenetreEtapes(
                    route.etapes,
                    onGeste = { g -> vue.geste(GesteAutoradio.Trajet(g)) },
                    onAjouter = { etat.ouvreChercher(work.igor.voiture.guidage.SorteRecherche.Etape) }, onFerme = { etat.fermeFenetres() },
                )
            }
        }
        }
        }
        // La musique retrouvée en montant (croquis 239) : jamais par-dessus une question, un refus ou la voix.
        val arrivante = arrivee?.takeIf { !recouvert && !repriseLa && etat.confirmation == null && etat.refus == null }
        if (arrivante != null) CompositionLocalProvider(LocalFondFlou provides fondFlou) {
            Box(Modifier.fillMaxSize()) { CarteContinuer(arrivante, enGuidage || contexte.enRoulant || etat.portails != null, maintenant, fenetreQuiSeLeve(posee = reduits || arriveeAuDepart), { portes.reponseArrivee(true) }, { portes.reponseArrivee(false) }) }
        }
        // Le plein à noter (croquis 242) : après la musique, jamais par-dessus une question, une fenêtre ou la voix.
        val plein = pleinPropose?.takeIf { barre && arrivante == null && !recouvert && !repriseLa && etat.confirmation == null && etat.refus == null && etat.portails == null && etat.fenetresOuvertes().isEmpty() }
        if (plein != null) {
            Box(Modifier.fillMaxSize()) {
                // L'autonomie a remonté : la page du réservoir (croquis 251). Sinon, la carte du croquis 242.
                if (plein.gainKm != null && !plein.note) Box(Modifier.fillMaxSize().then(fenetreQuiSeLeve(posee = reduits || pleinAuDepart)).arreteToucher().fondIgor(autoradio = true)) {
                    work.igor.voiture.ecrans.bord.PagePlein(plein, route.reservoir, route.bord.autonomieKm, maintenant, zone, pose = reduits || pleinAuDepart, portes::reponsePlein)
                }
                else CartePlein(plein, fenetreQuiSeLeve(posee = reduits || pleinAuDepart)) { r ->
                    // « Montant exact » : le pavé du carnet, déjà rempli.
                    if (r != ReponsePlein.Exact || etat.ouvrePlein(voiture, plein)) portes.reponsePlein(r)
                }
            }
        }
        // Le prix du péage (croquis 244) : sur l'écran Route seulement, jamais par-dessus une carte, une question ou la voix.
        val passage = peage?.takeIf { barre && etat.onglet == Onglet.Route && arrivante == null && plein == null && message == null && route.encartReprise == null && !recouvert && etat.confirmation == null && etat.refus == null && etat.portails == null && etat.fenetresOuvertes().isEmpty() }
        if (passage != null) Box(Modifier.fillMaxSize()) { CartePeagePasse(passage, fenetreQuiSeLeve(posee = reduits || peageAuDepart), guidee = enGuidage) }
        // Un code apparu, un moment noté (croquis 245) : après toutes les autres cartes, jamais pendant une consigne proche ni un encart d'Igor.
        val posee = notee?.takeIf { barre && etat.onglet == Onglet.Route && arrivante == null && plein == null && passage == null && !contexte.manoeuvreProche && route.igor.encart == null && message == null && route.encartReprise == null && !recouvert && etat.confirmation == null && etat.refus == null && etat.portails == null && etat.fenetresOuvertes().isEmpty() }
        if (posee != null) androidx.compose.runtime.key(posee.cle) {
            LaunchedEffect(Unit) { delay(CarteNotee.MONTREE_MS); portes.noteeMontree(posee.cle) }
            Box(Modifier.fillMaxSize()) { CarteNoteePosee(posee, fenetreQuiSeLeve(posee = reduits || noteeAuDepart == posee.cle), guidee = enGuidage) }
        }
        etat.confirmation?.takeIf { it.geste is GesteAutoradio.OuvrirPortail }?.let { c ->
            Voile("Annuler") { etat.annule() }
            Box(Modifier.fillMaxSize(), Alignment.Center) { work.igor.voiture.ecrans.portails.ConfirmePortail(c, onNon = { etat.annule() }) { etat.confirme(voiture, horloge())?.let(portes::geste) } }
        }
        CotesAnciennes {
        CompositionLocalProvider(LocalFondFlou provides fondFlou) { etat.refus?.let { Refus(it) { etat.refus = null } } }
        etat.confirmation?.takeIf { it.geste !is GesteAutoradio.OuvrirPortail }?.let { c ->
            Confirme(c, onNon = { etat.annule() }, onAutre = { etat.prendAutre()?.let(portes::geste) }, onOui = { etat.confirme(voiture, horloge())?.let(portes::geste) })
        }
        }
        // « Reprendre le trajet ? » et « Trajet repris » : au milieu en bas, entre les deux colonnes, jamais sur une fenêtre ni les portails.
        route.encartReprise?.takeIf { barre && !recouvert && etat.confirmation == null && etat.refus == null && etat.portails == null && etat.fenetresOuvertes().isEmpty() }?.let { e ->
            Box(Modifier.fillMaxSize().then(fenetreQuiSeLeve(posee = reduits || repriseAuDepart))) { CoucheReprise(e) { portes.geste(GesteAutoradio.Reprise(it)) } }
        }
        // Parler à Igor : la barre du bas. Le doigt posé à côté ne touche rien de ce qui est derrière.
        if (etat.parler) {
            Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = {})) { portes.Parler { etat.parler = false } }
        }
      }
        // Un message du téléphone lu à voix haute : par-dessus tout, de courtes indications seulement.
        message?.let { m ->
            CotesAnciennes { CompositionLocalProvider(LocalFondFlou provides fondFlou) { EcranMessage(
                m, onOui = { portes.geste(GesteAutoradio.ReponseMessage(true)) }, onNon = { portes.geste(GesteAutoradio.ReponseMessage(false)) },
                onArreter = { portes.geste(GesteAutoradio.ArreterMessage) },
            ) } }
        }
    }
}

const val TUNNEL_NON_CONNECTE = "Tunnel non connecté"

/** L'en-tête de la frise : tous ses nombres (« 27 », « 17:33 », « 9 °C ») en Rubik clair. */
internal fun habilleMesuresFrise(t: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    for (m in NOMBRE_FRISE.findAll(t)) {
        append(t.substring(i, m.range.first))
        withStyle(SpanStyle(color = Couleurs.texte, fontFamily = Lettres.rubik)) { append(m.value) }
        i = m.range.last + 1
    }
    append(t.substring(i))
}

private val NOMBRE_FRISE = Regex("""-?\d+(?:[,.:]\d+)?(?:\s?°C)?""")

/** Le voile sous un panneau : le toucher ferme. */
@Composable
internal fun Voile(nom: String, onFerme: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Couleurs.voile)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = nom, role = Role.Button, onClick = onFerme),
    )
}

@Composable
private fun Confirme(c: Confirmation, onNon: () -> Unit, onAutre: () -> Unit, onOui: () -> Unit) {
    Voile("Annuler", onNon)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.width(540.dp).relief(22.dp).padding(24.dp)) {
            Texte(c.titre, 26, poids = FontWeight.Light)
            Texte(c.detail, 16, Couleurs.pale, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Bouton("Annuler", modifier = Modifier.weight(1f).height(CIBLE + 8.dp), onClick = onNon)
                val k: Color = if (c.geste is GesteAutoradio.Carnet || c.geste is GesteAutoradio.RecalerKm) Couleurs.vert else if (c.geste is GesteTunnel && c.geste != GesteTunnel.Oublier) Couleurs.ambre else Couleurs.rouge
                Bouton(c.bouton, k = k, modifier = Modifier.weight(1f).height(CIBLE + 8.dp), onClick = onOui)
            }
            c.autre?.let { Bouton(it.mot, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(CIBLE + 8.dp), onClick = onAutre) }
        }
    }
}

/** Pourquoi un geste n'est pas parti : une bande en bas, qui s'en va seule. */
@Composable
private fun Refus(message: String, onFerme: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(bottom = 18.dp), contentAlignment = Alignment.BottomCenter) {
        Row(
            Modifier.verreFlottant(16.dp, Couleurs.ambre)
                .cible("Fermer le message", onClick = onFerme).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Picto(Icone.Alerte, Couleurs.ambre, 22.dp)
            Texte(message, 18, modifier = Modifier.padding(start = 10.dp), lignes = 2)
        }
    }
}

/** Le contenu du panneau de la voix tel que le croquis le dessine : pour les captures, et pour une application qui n'a pas le sien. */
@Composable
fun PanneauParler(titre: String, sousTitre: String) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(work.igor.theme.Matiere.Autoradio.bosse).padding(start = 26.dp, end = 26.dp, top = 22.dp, bottom = 26.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Oeil(64.dp)
        Column(Modifier.padding(start = 18.dp)) {
            Texte(titre, 24, poids = FontWeight.Light)
            if (sousTitre.isNotEmpty()) Texte(sousTitre, 16, Couleurs.pale)
        }
    }
}
