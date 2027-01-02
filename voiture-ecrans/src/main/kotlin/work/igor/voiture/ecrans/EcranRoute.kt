package work.igor.voiture.ecrans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.frise.Vignettes
import work.igor.commun.guidage.frise.VueFrise
import work.igor.fleches.DistanceTenue
import work.igor.frise.*
import work.igor.frise.Vignette
import work.igor.theme.Lettres
import work.igor.theme.Retour
import work.igor.theme.defileSansCouper
import work.igor.voiture.ecrans.degrade.CarteVehicule
import work.igor.voiture.ecrans.degrade.ColonneSansTelephone
import work.igor.voiture.ecrans.degrade.EncartHorsLigne
import work.igor.voiture.ecrans.degrade.LigneVehicule
import work.igor.voiture.ecrans.degrade.VueHorsLigne
import work.igor.voiture.ecrans.igor.EncartIgor
import work.igor.voiture.ecrans.lanceurs.EcranLanceur
import work.igor.voiture.ecrans.route.BarreGps
import work.igor.voiture.ecrans.route.CadreRadar
import work.igor.voiture.ecrans.route.CarteDernierTrajet
import work.igor.voiture.ecrans.route.CarteTrajetEnCours
import work.igor.voiture.ecrans.route.CarteVitesse
import work.igor.voiture.ecrans.route.CarteVitesseRegles
import work.igor.voiture.ecrans.route.Chercher
import work.igor.voiture.ecrans.route.ChoixItineraires
import work.igor.voiture.ecrans.route.ColonneDroite
import work.igor.voiture.ecrans.route.ColonneGuidage
import work.igor.voiture.ecrans.route.FriseRoute
import work.igor.voiture.ecrans.route.HABILLAGE_AUTORADIO
import work.igor.voiture.ecrans.route.HAUTEUR_ACTIONS
import work.igor.voiture.ecrans.route.HAUTEUR_CARTE_TRAJET
import work.igor.voiture.ecrans.route.PageAcceleration
import work.igor.voiture.ecrans.route.PanneauxVirage
import work.igor.voiture.ecrans.route.PlaceFrise
import work.igor.voiture.ecrans.route.Plaques
import work.igor.voiture.ecrans.route.Stations
import work.igor.voiture.ecrans.route.SuiviVirage
import work.igor.voiture.ecrans.route.TracesVirage
import work.igor.voiture.ecrans.route.VirageCalme
import work.igor.voiture.ecrans.route.VirageVu
import work.igor.voiture.ecrans.route.distanceVive
import work.igor.voiture.ecrans.route.nomBouton
import work.igor.voiture.ecrans.route.phraseMeteoArrivee
import work.igor.voiture.ecrans.route.tracesEnFondu
import work.igor.voiture.guidage.ActionBouton
import work.igor.voiture.guidage.Bouton
import work.igor.voiture.guidage.Boutons
import work.igor.voiture.guidage.EtatColonne
import work.igor.voiture.guidage.LieuxRecents
import work.igor.voiture.guidage.Milieu
import work.igor.voiture.guidage.SorteRecherche

/** Le corps d'une page à onglets : entre la tête et la barre du bas, à 20 des bords. Ses ombres débordent librement. */
internal fun Modifier.corps(): Modifier = fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 106.dp)

/** Les deux colonnes autour du milieu, et l'écart. */
internal val COLONNE = 292.dp
private val ECART = 14.dp

/**
 * L'écran Route (croquis 201) : la vitesse et le guidage à gauche, le téléphone, les messages et la musique à droite, et au
 * milieu les boutons du GPS puis ce qui compte à l'instant ([VueMilieu]) ; pendant un guidage, la frise en bas.
 *
 * Seules les zones qui changent de mode passent en fondu ([FonduModes]) : la colonne du guidage, le milieu, la frise, les
 * boutons quand le choix d'un itinéraire prend leur place. La vitesse, la colonne de droite et la barre du bas ne bougent pas.
 */
@Composable
internal fun EcranRoute(v: Vue, r: RouteVue) {
    val horsLigne = r.horsLigne ?: if (v.lien != EtatLien.EnDirect) VueHorsLigne(appaire = v.lien != EtatLien.NonAppaire) else null
    val g = r.guidage
    // Un seul décompte pour le chiffre de la colonne et la route du milieu : ils avancent ensemble.
    val horloge = work.igor.fleches.LocalHorlogeDecompte.current
    val tenue = remember { DistanceTenue(distanceVive(g.virage), horloge) }
    // La vitesse réelle, à chaque mesure du boîtier (le pilote, lui, ne passe qu'une fois par seconde). Sans boîtier : celle du GPS, avec la distance.
    val compteur = Regles.valeur(v.voiture, Pids.VITESSE)?.let { it / 3.6 }
    LaunchedEffect(tenue, compteur) { tenue.allure(compteur) }
    val suivi = remember { SuiviVirage() }
    val virage = suivi.vu(r)
    val choix = horsLigne == null && r.igor.encart == null && r.milieu.milieu is Milieu.Itineraires
    // La frise reste sous la route dessinée (croquis 206) ; elle laisse sa place aux itinéraires proposés.
    val frise = r.frise.takeIf { horsLigne == null && !choix }
    val rueAuMilieu = frise != null && r.igor.encart == null && r.milieu.milieu.let { it !is Milieu.Radar && it !is Milieu.Alerte && it !is Milieu.Aire } && r.milieu.milieu !is Milieu.Moteur
    Box(Modifier.corps()) {
        Column(Modifier.width(COLONNE).fillMaxHeight(), Arrangement.spacedBy(ECART)) {
            CarteVitesse(CarteVitesseRegles.vue(v.voiture, g.limite, r.rapport, r.conseil, r.conso, r.moyenne, r.litresReels), Modifier.fillMaxWidth(), onBord = { v.geste(GesteAutoradio.OuvrirBord) }) { v.geste(GesteAutoradio.DemarrerLecture) }
            FonduModes(r, { sorteColonne(it, horsLigne != null, choix) }, Modifier.fillMaxWidth().weight(1f)) { x -> ColonneGauche(v, x, horsLigne, choix, tenue, !rueAuMilieu) }
        }
        Box(Modifier.fillMaxSize().padding(horizontal = COLONNE + ECART)) {
            FonduModes(r, { cleMilieu(it, horsLigne != null, virage) }, Modifier.fillMaxSize()) { x -> Milieu(v, x, horsLigne, virage, tenue) }
            FonduModes(horsLigne == null && !choix, { it }, Modifier.fillMaxWidth()) { la -> if (la) BarreGps(r.boutons, { actionGps(v, r, it) }) }
            FonduModes(frise, { it != null }, Modifier.fillMaxSize(), alignement = Alignment.BottomStart) { f -> if (f != null) Box(Modifier.fillMaxSize()) { Bas(v, r, f, rueAuMilieu) } }
        }
        if (horsLigne != null) Box(Modifier.align(Alignment.TopEnd).width(COLONNE).fillMaxHeight()) { CotesAnciennes { EncartHorsLigne(horsLigne, Modifier.fillMaxSize()) } }
        else ColonneDroite(v.telephone, v.reglages, v.geste, v.etat::ouvreMusique, Modifier.align(Alignment.TopEnd).width(COLONNE).fillMaxHeight())
    }
}

/** Ce que montre la colonne de gauche : quand cela change, elle passe en fondu ; un virage de plus la met à jour sur place. */
private fun sorteColonne(r: RouteVue, horsLigne: Boolean, choix: Boolean): String = when {
    horsLigne || r.guidage.etat == EtatColonne.VehiculeSeul -> "véhicule"
    choix && !guide(r) -> "choix"
    r.guidage.etat == EtatColonne.Guide || r.guidage.etat == EtatColonne.Arrivee -> "guidage"
    else -> r.guidage.etat.name
}

/** Ce que montre le milieu, et quel virage : chaque virage dessiné est une nouvelle vue, en fondu. */
private fun cleMilieu(r: RouteVue, horsLigne: Boolean, virage: VirageVu?): String = when {
    r.igor.encart != null -> "encart"
    virage != null && !horsLigne -> "virage ${virage.cle}"
    r.milieu.milieu is Milieu.Itineraires -> "choix"
    r.milieu.milieu is Milieu.Radar -> "radar"
    r.milieu.milieu is Milieu.Moteur -> "moteur"
    r.milieu.milieu is Milieu.Alerte -> "alerte"
    r.milieu.milieu is Milieu.Aire -> "aire"
    r.frise != null && !horsLigne -> "trajet"
    else -> "libre"
}

/** Le bas du milieu pendant un guidage : la rue où l'on roule, la frise et la vignette d'un point touché. */
@Composable
private fun BoxScope.Bas(v: Vue, r: RouteVue, frise: VueFrise, rue: Boolean) {
    r.guidage.plaque?.takeIf { rue && it.rue.isNotEmpty() }?.let { Plaques(it, Modifier.align(Alignment.BottomCenter).padding(bottom = PlaceFrise.HAUTEUR + 12.dp)) }
    FriseRoute(frise, Modifier.align(Alignment.BottomStart).fillMaxWidth(), choisi = r.vignette?.id ?: (r.milieu.milieu as? Milieu.Aire)?.vue?.id ?: (r.milieu.milieu as? Milieu.Alerte)?.vue?.id, versEtape = r.guidage.etape != null) { v.geste(GesteAutoradio.PointFrise(it)) }
    val vignette = r.vignette ?: return
    val place = frise.place(vignette.id) ?: return
    PoseVignette(place) {
        val etape = Vignettes.etape(frise, vignette.id)
        Vignette(
            vignette, HABILLAGE_AUTORADIO, onToucher = { v.geste(GesteAutoradio.ToucheVignette) },
            onAjouterEtape = etape?.let { g -> { v.geste(GesteAutoradio.Trajet(g)) } },
            onLigne = { v.geste(GesteAutoradio.PointFrise(it)) },
        )
    }
}

/** La fiche au-dessus de son point de la frise (croquis 201) : 130 à gauche de la pastille, 14 au-dessus, jamais hors du milieu. */
@Composable
private fun BoxScope.PoseVignette(part: Double, contenu: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.matchParentSize()) {
        val x = PlaceFrise.MARGE + PlaceFrise.x(maxWidth.value - 2 * PlaceFrise.MARGE, part) - PlaceFrise.RAYON
        val gauche = (x - 130).coerceIn(0.0, (maxWidth.value - LARGEUR_FICHE).toDouble().coerceAtLeast(0.0)).dp
        Box(Modifier.align(Alignment.BottomStart).padding(start = gauche, bottom = 82.dp)) { contenu() }
    }
}

private const val LARGEUR_FICHE = 290f

/** Un bouton de la barre du GPS touché. */
private fun actionGps(v: Vue, r: RouteVue, a: ActionBouton) {
    when (a) {
        is ActionBouton.Ouvrir -> if (a.sorte == SorteRecherche.Stations) stations(v, r) else v.etat.ouvreChercher(a.sorte)
        is ActionBouton.Trajet -> v.geste(GesteAutoradio.Trajet(a.geste))
        is ActionBouton.Voix -> v.geste(GesteAutoradio.Voix(a.mode))
        is ActionBouton.Waze -> v.geste(GesteAutoradio.Waze(a.lien))
        ActionBouton.Etapes -> v.etat.ouvreEtapes()
        ActionBouton.SurLeTrajet -> v.etat.ouvreSurLeTrajet(v.reglages.carburant.code)
    }
}

/** Guidé à l'instant, par le téléphone ou le mode dégradé : une station devient alors une étape. */
internal fun guide(r: RouteVue): Boolean = r.guidage.etat == EtatColonne.Guide || r.guidage.etat == EtatColonne.Degrade

private fun stations(v: Vue, r: RouteVue) = v.etat.ouvreStations(guide(r), v.reglages.carburant)

/** Un lanceur du bas touché : une page d'Igor. */
internal fun lance(v: Vue, r: RouteVue, e: EcranLanceur) {
    when (e) {
        EcranLanceur.Telephone -> v.etat.ouvreTelephone()
        EcranLanceur.Chercher -> v.etat.ouvreChercher(SorteRecherche.Destination)
        EcranLanceur.Stations -> stations(v, r)
        EcranLanceur.Telemetrie -> v.etat.va(Onglet.Telemetrie)
        EcranLanceur.Diagnostic -> v.etat.va(Onglet.Diagnostic)
        EcranLanceur.Carnet -> v.etat.va(Onglet.Carnet)
        EcranLanceur.Musique -> v.etat.ouvreMusique()
        EcranLanceur.Reglages -> v.etat.va(Onglet.Reglages)
    }
}

/** Waze, vers la destination en cours s'il y en a une. */
private fun waze(v: Vue, r: RouteVue) = v.geste(GesteAutoradio.Waze(Boutons.lienWaze(r.guidage.trame?.destination ?: r.guidage.relaisVoulu)))

/** La colonne de gauche sous la vitesse. */
@Composable
private fun ColonneGauche(v: Vue, r: RouteVue, horsLigne: VueHorsLigne?, choix: Boolean, tenue: DistanceTenue, rueIci: Boolean) {
    val g = r.guidage
    val plein = Modifier.fillMaxSize()
    when {
        horsLigne != null || g.etat == EtatColonne.VehiculeSeul -> CotesAnciennes { CarteVehicule(lignesVehicule(v), plein) }
        g.etat == EtatColonne.Interrompu || g.etat == EtatColonne.Degrade -> CotesAnciennes {
            ColonneSansTelephone(g, v.reglages.wazeInstalle, { waze(v, r) }, plein,
                onRouvrir = { v.geste(GesteAutoradio.Trajet(GesteTrajet.Ouvrir)) })
        }
        g.etat == EtatColonne.Guide || g.etat == EtatColonne.Arrivee -> ColonneGuidage(g, plein, tenue, rueIci)
        choix -> VersDestination(v, r, (r.milieu.milieu as? Milieu.Itineraires)?.vue?.titre.orEmpty(), plein)
        g.etat == EtatColonne.SurLaRoute -> SurLaRoute(v, r, plein)
        else -> OuAllons(v, r, plein)
    }
}

/** « Chercher » : la pastille bleue. */
@Composable
private fun PastilleChercher(v: Vue) = Pilule(
    "Chercher", Modifier.fillMaxWidth().height(64.dp).pleine(32.dp, BLEU_CHERCHER, Color(0x552389BA), flou = 20.dp).touche("Chercher une adresse") { v.etat.ouvreChercher(SorteRecherche.Destination) },
    Trait.Loupe, Color.White, 19f,
)

private val BLEU_CHERCHER = degradeCss(170f, listOf(Color(0xFF3FB4E6), Color(0xFF2389BA)))

/** « Où allons-nous ? » : chercher, Maison et Travail, puis les derniers lieux, ou la phrase à dire. */
@Composable
private fun OuAllons(v: Vue, r: RouteVue, modifier: Modifier) {
    Bloc(modifier) {
        Column(Modifier.fillMaxSize().padding(18.dp), Arrangement.spacedBy(12.dp)) {
            Mot("Où allons-nous ?", 28f, poids = FontWeight.Light)
            PastilleChercher(v)
            val favoris = r.boutons.boutons.filter { it.bouton == Bouton.Maison || it.bouton == Bouton.Travail }
            if (favoris.isNotEmpty()) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                for (b in favoris) Pilule(
                    nomBouton(b), Modifier.weight(1f).height(58.dp).bosse(29.dp).touche(b.nom, actif = b.action != null) { b.action?.let { actionGps(v, r, it) } },
                    if (b.bouton == Bouton.Maison) Trait.Maison else Trait.Valise, if (b.action != null) Tons.texte else Tons.gris, marge = 10.dp,
                )
            }
            val recents = LieuxRecents.montres(r.recents)
            val attente = r.guidage.attente
            if (attente != null) Mot(attente, 16f, Tons.or, lignes = 4, interligne = 1.3f)
            else if (recents.isEmpty()) Mot(LieuxRecents.SANS_AUCUN, 16f, Tons.gris, lignes = 3, interligne = 1.35f)
            else BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                // Autant de lieux que la place en permet, entiers, à 44 chacun.
                val n = ((maxHeight - 18.dp) / 44.dp).toInt().coerceIn(0, recents.size)
                Column {
                    Cap("Derniers lieux")
                    for (l in recents.take(n)) Row(
                        Modifier.fillMaxWidth().height(44.dp).touche("Aller à ${l.nom}") { v.geste(GesteAutoradio.Trajet(GesteTrajet.Aller(l.lat, l.lon, l.nom))) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Mot(l.nom, 17f, modifier = Modifier.weight(1f))
                        if (l.detail.isNotEmpty()) Mot(l.detail, 14f, Tons.gris, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

/** L'offre d'itinéraires du téléphone : « Vers … », la météo à l'arrivée, « Annuler la destination ». */
@Composable
private fun VersDestination(v: Vue, r: RouteVue, titre: String, modifier: Modifier) {
    Bloc(modifier) {
        Column(Modifier.fillMaxSize().padding(18.dp)) {
            val nom = r.guidage.trame?.destination?.nom?.takeIf { it.isNotBlank() && it != "destination" }
            Cap(if (nom != null) "Vers" else "Itinéraires")
            Mot(nom ?: titre, if ((nom ?: titre).length > 14) 24f else 34f, poids = FontWeight.Light, modifier = Modifier.padding(top = 4.dp), lignes = 2)
            Mot("Touchez un trajet, ou dites « le deuxième ».", 17f, Tons.gris, modifier = Modifier.padding(top = 10.dp), lignes = 3, interligne = 1.4f)
            r.meteoArrivee?.let {
                Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { AuTrait(Trait.Pluie, Tons.bleu); Mot(phraseMeteoArrivee(it), 17f, Tons.bleu, lignes = 2) }
            }
            Spacer(Modifier.weight(1f))
            Pilule("Annuler", Modifier.fillMaxWidth().height(58.dp).bosse(29.dp).touche("Annuler la destination") { v.geste(GesteAutoradio.Trajet(GesteTrajet.Arreter)) }, null, Tons.rougeMot)
        }
    }
}

/** Sans téléphone et sans trajet : la rue et la ville où l'on roule, d'après le GPS de l'autoradio. */
@Composable
private fun SurLaRoute(v: Vue, r: RouteVue, modifier: Modifier) {
    val s = r.guidage.surLaRoute
    Bloc(modifier) {
        Column(Modifier.fillMaxSize().padding(18.dp)) {
            Cap("Sur la route")
            Mot(s?.rue?.ifEmpty { null } ?: "Position inconnue", 26f, poids = FontWeight.Light, modifier = Modifier.padding(top = 6.dp), lignes = 2)
            s?.ville?.takeIf { it.isNotEmpty() }?.let { Mot(it, 17f, Tons.gris, modifier = Modifier.padding(top = 6.dp)) }
            Spacer(Modifier.weight(1f))
            PastilleChercher(v)
        }
    }
}

/** Hors ligne : ce que l'OBD lit sur place (croquis 68, écran 9). */
internal fun lignesVehicule(v: Vue): List<LigneVehicule> {
    val e = v.voiture
    val eau = Regles.valeur(e, Pids.EAU)
    val volts = Regles.tension(e)
    val voyant = e.defauts?.voyant
    val echeance = Regles.prochaineEcheance(v.carnet)
    return listOfNotNull(
        LigneVehicule(Icone.Jauge, "eau", eau?.let { "${Textes.nombre(it)} °C" } ?: Textes.VIDE, if (eau == null) Niveau.Inconnu else if (eau >= 105) Niveau.Alerte else Niveau.Ok),
        LigneVehicule(Icone.Demarrage, "batterie", volts?.let { "${Textes.nombre(it, 1)} V" } ?: Textes.VIDE, if (volts == null) Niveau.Inconnu else if (volts < 11.8) Niveau.Alerte else Niveau.Ok),
        LigneVehicule(Icone.Moteur, "voyant moteur", when (voyant) { null -> "non lu"; true -> "allumé"; false -> "éteint" }, when (voyant) { null -> Niveau.Inconnu; true -> Niveau.Alerte; false -> Niveau.Ok }),
        echeance?.let { LigneVehicule(Icone.Huile, it.nom.lowercase(), Regles.resteEcheance(it), Regles.niveau(it.etat)) },
    )
}

/** Le milieu : ce que la page montre à l'instant, de haut en bas de la page. */
@Composable
private fun Milieu(v: Vue, r: RouteVue, horsLigne: VueHorsLigne?, virage: VirageVu?, tenue: DistanceTenue) {
    val barre = if (horsLigne == null) HAUTEUR_ACTIONS else 0.dp
    val frise = if (r.frise != null && horsLigne == null) PlaceFrise.HAUTEUR else 0.dp
    val rue = if (frise > 0.dp && r.guidage.plaque?.rue?.isNotEmpty() == true) 38.dp else 0.dp
    /** Entre les boutons et la frise (ou le bas). */
    val entre = Modifier.fillMaxSize().padding(top = if (barre > 0.dp) barre + ECART else 0.dp, bottom = if (frise > 0.dp) frise + ECART else 0.dp)
    val encart = r.igor.encart
    val m = r.milieu.milieu
    when {
        encart != null -> Box(entre) { CotesAnciennes {
            EncartIgor(encart, r.igor.encartReste, Modifier.fillMaxSize()) { a ->
                v.geste(GesteAutoradio.ActionEncart(encart.cle, a))
                // « Voir le carnet » : l'onglet Carnet (l'hôte le relit).
                if (a == work.igor.voiture.igor.ActionIgor.VoirCarnet) v.etat.va(Onglet.Carnet)
            }
        } }
        virage != null && horsLigne == null -> Box(Modifier.fillMaxSize()) {
            val teintes = when {
                r.guidage.etat == EtatColonne.Degrade -> TracesVirage.degrade
                else -> tracesEnFondu(r.guidage.etape != null)
            }
            VirageCalme(virage.dessin, virage.modele, { virage.metres(tenue) }, { tenue.figee() }, teintes, Modifier.fillMaxSize().padding(top = 74.dp, bottom = PlaceFrise.HAUTEUR))
            PanneauxVirage(virage.panneaux, Modifier.padding(top = 90.dp))
        }
        m is Milieu.Itineraires -> ChoixItineraires(m.vue, { n -> v.geste(GesteAutoradio.Itineraire(n)) }, Modifier.fillMaxSize())
        m is Milieu.Radar -> CadreRadar(m.vue, Modifier.fillMaxSize().padding(top = 84.dp, bottom = 126.dp))
        m is Milieu.Alerte -> work.igor.voiture.ecrans.route.CarteAlerte(
            m.vue, entre, { v.geste(GesteAutoradio.Trajet(work.igor.commun.guidage.GesteTrajet.Contourner(m.vue.id.removePrefix("i|")))) }, {
                // Un détour était proposé : le téléphone apprend que la route reste.
                v.geste(if (m.vue.autre == null) GesteAutoradio.FermerAlerte(m.vue.id) else GesteAutoradio.Trajet(work.igor.commun.guidage.GesteTrajet.Contourner(m.vue.id.removePrefix("i|"), garder = true)))
            },
        )
        m is Milieu.Aire -> work.igor.voiture.ecrans.route.CarteAire(m.vue, entre) { v.geste(GesteAutoradio.Trajet(work.igor.commun.guidage.GesteTrajet.Etape(m.vue.lat, m.vue.lon, m.vue.nom))) }
        m is Milieu.Moteur -> PageAcceleration(m.vue, r.moteur, Regles.valeur(v.voiture, Pids.VITESSE), Modifier.fillMaxSize().padding(bottom = if (frise > 0.dp) frise + ECART else 0.dp))
        else -> {
            val c = r.croisiere.takeIf { m == Milieu.TrajetEnCours }
            val carte: @Composable (Modifier, Boolean) -> Unit = { x, pleine ->
                // Le coût en direct (croquis 244, B) tient la carte sous la voiture dès qu'un prix est connu.
                if (c?.total != null && !pleine) work.igor.voiture.ecrans.route.CarteCoutTrajet(c, x)
                else if (c != null) CarteTrajetEnCours(c, x, pleine) { v.geste(GesteAutoradio.OuvrirBord) }
                else CarteDernierTrajet(Regles.trajet(v.voiture, v.carnet, v.zone, r.correction, r.litres, r.litresReels), r.pauses, v.carnet, v.reglages.refusCarnet, x)
            }
            if (frise > 0.dp) carte(entre.padding(bottom = rue), true)
            else Box(Modifier.fillMaxSize()) {
                Voiture407(Modifier.fillMaxSize().padding(top = if (barre > 0.dp) 78.dp else 4.dp, bottom = HAUTEUR_CARTE_TRAJET))
                carte(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(HAUTEUR_CARTE_TRAJET), false)
            }
        }
    }
}

internal fun icone(g: GenreApplication): Icone = when (g) {
    GenreApplication.Navigation -> Icone.Navigation
    GenreApplication.Musique -> Icone.Musique
    GenreApplication.Radio -> Icone.Radio
    GenreApplication.Video -> Icone.Video
    GenreApplication.Son -> Icone.Son
    GenreApplication.Vehicule -> Icone.Vehicule
    GenreApplication.Navigateur -> Icone.Navigateur
    GenreApplication.Boutique -> Icone.Boutique
    GenreApplication.Reglages -> Icone.Reglages
    GenreApplication.Autre -> Icone.Application
}

/** Les nombres d'une phrase (« 8 800 ») en Rubik, le reste en Barlow. */
internal fun habilleNombres(t: String, tabulaire: Boolean = false, couleur: Color = Color.Unspecified, taille: Float? = null): AnnotatedString = buildAnnotatedString {
    var i = 0
    // [tabulaire] : les « .d-v » du croquis 175 (chiffres de même largeur) ; ailleurs la largeur naturelle.
    val nombre = SpanStyle(color = couleur, fontFamily = Lettres.rubik, fontFeatureSettings = if (tabulaire) "tnum" else null, fontSize = taille?.sp ?: androidx.compose.ui.unit.TextUnit.Unspecified)
    for (m in NOMBRE.findAll(t)) {
        append(t.substring(i, m.range.first))
        withStyle(nombre) { append(m.value) }
        i = m.range.last + 1
    }
    append(t.substring(i))
}

private val NOMBRE = Regex("""(?<![/\d])(?:\d[\d\u00A0\u202F ,.]*\d|\d)""")

/** Croquis 57, planche 16 : les applications de l'autoradio, celles qui ne sont pas à Igor, et le retour. */
@Composable
internal fun EcranPlus(v: Vue) {
    // Croquis 172, planche D (« .d-plus ») : cinq colonnes, trois rangées, 12 autour, 10 entre deux.
    BoxWithConstraints(Modifier.fillMaxSize().padding(MARGE_ECRAN)) {
        val hauteur = ((maxHeight - 20.dp) / 3).coerceAtLeast(CIBLE)
        val tuiles: List<Pair<ApplicationVue?, String>> =
            v.reglages.applications.map<ApplicationVue, Pair<ApplicationVue?, String>> { it to it.nom } +
                // Igor est l'écran d'accueil : la sortie vers le lanceur d'origine reste toujours à portée.
                (if (v.allume(Interrupteur.EcranAccueil)) listOf(null to ANCIEN_ACCUEIL) else emptyList()) + listOf(null to "Retour", null to ORDINATEUR)
        Column(Modifier.fillMaxSize().defileSansCouper(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (rang in tuiles.chunked(5)) {
                Row(Modifier.fillMaxWidth().height(hauteur), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for ((a, nom) in rang) {
                        val m = Modifier.weight(1f).fillMaxHeight()
                        when {
                            a != null -> TuilePlus(nom, m, iconePlus(a.genre, nom)) { v.geste(GesteAutoradio.OuvrirApplication(a.id)) }
                            nom == "Retour" -> TuilePlus(nom, m, Icone.Retour, retour = true) { v.etat.plus = false }
                            nom == ORDINATEUR -> TuilePlus(nom, m, Icone.Vehicule) { v.etat.plus = false; v.geste(GesteAutoradio.OuvrirBord) }
                            else -> TuilePlus(nom, m, Icone.Ecran) { v.geste(GesteAutoradio.AncienAccueil) }
                        }
                    }
                    repeat(5 - rang.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * Une tuile de la grille « Plus » (« .d-plus .d-b ») : du verre de bouton (rayon 20), le pictogramme clair de 34, le
 * nom (17). « Retour » : sans fond, un liseré en tirets, en pâle.
 */
/**
 * Le pictogramme d'une application dans la grille « Plus » (croquis 175, planche D) : celui de son genre ; une
 * application de cartes porte la boussole (la flèche reste à la navigation), les réglages d'Android leur roue crantée.
 */
internal fun iconePlus(g: GenreApplication, nom: String): Icone = when {
    g == GenreApplication.Navigation && CARTES.containsMatchIn(nom) -> Icone.Boussole
    g == GenreApplication.Reglages -> Icone.Developpeur
    else -> icone(g)
}

private val CARTES = Regex("""\b(cartes?|maps?|plans?)\b""", RegexOption.IGNORE_CASE)

@Composable
private fun TuilePlus(nom: String, modifier: Modifier, icone: Icone, retour: Boolean = false, onClick: () -> Unit) {
    val fond = if (retour) Modifier.drawBehind {
        drawRoundRect(
            Color.White.copy(alpha = 0.18f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(20.dp.toPx()),
            style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
        )
    } else Modifier.verreBouton(20.dp)
    val k = if (retour) Couleurs.pale else Couleurs.texte
    Column(modifier.then(fond).cible(nom, onClick = onClick).padding(horizontal = 8.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        // « .d-plus .d-b svg » : 34, au trait de 1,6.
        Picto(icone, k, 34.dp, trait = 1.6f)
        Text(nom, Modifier.padding(top = 12.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = styleTexte(17, k, FontWeight.Medium, centre = true).copy(lineHeight = 20.4.sp))
    }
}

private const val ORDINATEUR = "Ordinateur de bord"
private const val ANCIEN_ACCUEIL = "Ancien écran d'accueil"
