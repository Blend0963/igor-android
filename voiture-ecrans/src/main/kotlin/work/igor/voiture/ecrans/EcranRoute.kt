package work.igor.voiture.ecrans

import work.igor.frise.*

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.text.font.FontWeight
import work.igor.commun.guidage.GesteTrajet
import work.igor.voiture.ecrans.degrade.CarteVehicule
import work.igor.voiture.ecrans.degrade.ColonneSansTelephone
import work.igor.voiture.ecrans.degrade.EncartHorsLigne
import work.igor.voiture.ecrans.degrade.LigneVehicule
import work.igor.voiture.ecrans.degrade.PastillePauses
import work.igor.voiture.ecrans.degrade.VueHorsLigne
import work.igor.voiture.ecrans.igor.EncartIgor
import work.igor.voiture.ecrans.lanceurs.BarreLanceurs
import work.igor.voiture.ecrans.lanceurs.EcranLanceur
import work.igor.voiture.ecrans.lanceurs.Lanceur
import work.igor.voiture.ecrans.lanceurs.RangeeLanceurs
import work.igor.voiture.ecrans.route.BarreGps
import work.igor.voiture.ecrans.route.CadreJonctionEnchaine
import work.igor.voiture.ecrans.route.couleurTronconRoute
import work.igor.voiture.ecrans.route.CarteVitesse
import work.igor.voiture.ecrans.route.CarteVitesseRegles
import work.igor.voiture.ecrans.route.ChoixItineraires
import work.igor.voiture.ecrans.route.ColonneGuidage
import work.igor.voiture.ecrans.route.FriseRoute
import work.igor.voiture.ecrans.route.HAUTEUR_FRISE
import work.igor.voiture.ecrans.route.HABILLAGE_AUTORADIO
import work.igor.voiture.ecrans.route.PictoTrace
import work.igor.voiture.ecrans.route.TracesRoute
import work.igor.voiture.ecrans.route.VueMilieuRoute
import work.igor.voiture.guidage.ActionBouton
import work.igor.voiture.guidage.Bouton
import work.igor.voiture.guidage.Boutons
import work.igor.voiture.guidage.EtatColonne
import work.igor.voiture.guidage.LieuxRecents
import work.igor.voiture.guidage.Milieu
import work.igor.voiture.guidage.SorteRecherche
import work.igor.commun.guidage.frise.Vignettes

/**
 * L'écran Route (croquis 68, montage de l'assemblage du bloc p8) : trois colonnes.
 *
 * - À gauche (250) : la carte de vitesse, puis la colonne de guidage (ou « où allons-nous ? », « sur la route »,
 *   « guidage interrompu », le mode dégradé ; hors ligne, la carte du véhicule).
 * - Au milieu : la barre des boutons du GPS, puis la vue du milieu (trajet, moteur, radar, jonction, itinéraires) ou
 *   l'encart d'Igor quand il y en a un.
 * - À droite (270) : le téléphone, les messages et la musique ; hors ligne,
 *   l'encart « Hors ligne » seul.
 * - La frise « devant vous » sous le milieu et la droite (sa vignette par-dessus), puis les lanceurs.
 */
@Composable
internal fun EcranRoute(v: Vue, r: RouteVue) {
    val horsLigne = r.horsLigne ?: if (v.lien != EtatLien.EnDirect) VueHorsLigne(appaire = v.lien != EtatLien.NonAppaire) else null
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.width(GAUCHE).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val vitesse = CarteVitesseRegles.vue(v.voiture, r.guidage.limite, r.rapport, r.conseil, r.conso, r.moyenne)
                CarteVitesse(vitesse, Modifier.fillMaxWidth()) { v.geste(GesteAutoradio.DemarrerLecture) }
                // Croquis 170, V2b : pendant « Parler à Igor », la vitesse reste nette, et la manœuvre d'un guidage aussi.
                val guidee = horsLigne == null && (r.guidage.etat == EtatColonne.Guide || r.guidage.etat == EtatColonne.Arrivee)
                ColonneGauche(v, r, horsLigne, Modifier.fillMaxWidth().weight(1f).let { if (guidee) it else it.sousVitre() })
            }
            Box(Modifier.weight(1f).fillMaxHeight().sousVitre()) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (horsLigne == null) BarreGps(r.boutons, { actionGps(v, r, it) })
                            Milieu(v, r, Modifier.fillMaxWidth().weight(1f).clipToBounds())
                        }
                        ColonneDroite(v, r, horsLigne, Modifier.width(DROITE).fillMaxHeight())
                    }
                    val frise = r.frise.takeIf { horsLigne == null && !r.milieu.friseCachee }
                    if (frise != null) FriseRoute(frise, Modifier.fillMaxWidth().height(HAUTEUR_FRISE), choisi = r.vignette?.id) { v.geste(GesteAutoradio.PointFrise(it)) }
                }
                val vignette = r.vignette
                val place = vignette?.let { g -> r.frise?.place(g.id) }
                if (vignette != null && place != null && horsLigne == null && !r.milieu.friseCachee) {
                    PoseVignette(place.toFloat()) { flecheX ->
                        val etape = Vignettes.etape(r.frise, vignette.id)
                        Vignette(
                            vignette, HABILLAGE_AUTORADIO, flecheX = flecheX, onToucher = { v.geste(GesteAutoradio.ToucheVignette) },
                            onAjouterEtape = etape?.let { g -> { v.geste(GesteAutoradio.Trajet(g)) } },
                            onLigne = { v.geste(GesteAutoradio.PointFrise(it)) },
                        )
                    }
                }
            }
        }
        val apps = v.reglages.applications
        val barre = v.reglages.lanceurs ?: BarreLanceurs.parDefaut(apps)
        RangeeLanceurs(
            barre.visibles(apps), onLanceur = { lance(v, r, it) }, onParler = { v.etat.parler = true }, onPlus = { v.etat.plus = true },
            parlerActif = horsLigne == null, modifier = Modifier.height(LANCEURS).dissous(),
        )
    }
}

private val GAUCHE = 250.dp
private val DROITE = 270.dp
private val LANCEURS = 72.dp

/** La vignette au-dessus de son point de la frise (la piste court sur la largeur de la frise, moins ses marges). */
@Composable
private fun BoxScope.PoseVignette(x: Float, contenu: @Composable (Float) -> Unit) {
    BoxWithConstraints(Modifier.matchParentSize()) {
        val pointe = (maxWidth - 32.dp) * x + 16.dp
        val gauche = (pointe - LARGEUR_VIGNETTE / 2).coerceIn(0.dp, (maxWidth - LARGEUR_VIGNETTE).coerceAtLeast(0.dp))
        val fleche = ((pointe - gauche) / LARGEUR_VIGNETTE).coerceIn(0.08f, 0.92f)
        Box(Modifier.align(Alignment.BottomStart).padding(start = gauche, bottom = HAUTEUR_FRISE - 46.dp)) { contenu(fleche) }
    }
}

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

/** Un lanceur du bas touché : un écran d'Igor, ou une application de l'autoradio. */
private fun lance(v: Vue, r: RouteVue, l: Lanceur) {
    when (l) {
        is Lanceur.Application -> v.geste(GesteAutoradio.OuvrirApplication(l.id))
        is Lanceur.Ecran -> when (l.ecran) {
            EcranLanceur.Telephone -> v.geste(GesteAutoradio.OuvrirTelephone)
            EcranLanceur.Chercher -> v.etat.ouvreChercher(SorteRecherche.Destination)
            EcranLanceur.Stations -> stations(v, r)
            EcranLanceur.Telemetrie -> v.etat.va(Onglet.Telemetrie)
            EcranLanceur.Diagnostic -> v.etat.va(Onglet.Diagnostic)
            EcranLanceur.Carnet -> v.etat.va(Onglet.Carnet)
            EcranLanceur.Reglages -> v.etat.va(Onglet.Reglages)
        }
    }
}

/** Waze, vers la destination en cours s'il y en a une. */
private fun waze(v: Vue, r: RouteVue) = v.geste(GesteAutoradio.Waze(Boutons.lienWaze(r.guidage.trame?.destination ?: r.guidage.relaisVoulu)))

@Composable
private fun ColonneGauche(v: Vue, r: RouteVue, horsLigne: VueHorsLigne?, modifier: Modifier) {
    val g = r.guidage
    when {
        horsLigne != null || g.etat == EtatColonne.VehiculeSeul -> CarteVehicule(lignesVehicule(v), modifier)
        ColonneSansTelephone(g, v.reglages.wazeInstalle, { waze(v, r) }, { v.geste(GesteAutoradio.Trajet(GesteTrajet.Arreter)) }, modifier,
            onRouvrir = { v.geste(GesteAutoradio.Trajet(GesteTrajet.Ouvrir)) }) -> Unit
        g.etat == EtatColonne.Guide || g.etat == EtatColonne.Arrivee -> ColonneGuidage(g, modifier)
        r.milieu.milieu is Milieu.Itineraires -> VersDestination(v, r, (r.milieu.milieu as Milieu.Itineraires).vue.titre, modifier)
        g.etat == EtatColonne.SurLaRoute -> SurLaRoute(v, r, modifier)
        else -> OuAllons(v, r, modifier)
    }
}

/** « Où allons-nous ? » : chercher, Maison et Travail, les derniers lieux (croquis 68, écran 1). */
@Composable
private fun OuAllons(v: Vue, r: RouteVue, modifier: Modifier) {
    Carte(modifier) {
        Texte("Où allons-nous ?", 22, poids = FontWeight.Light, lignes = 1)
        Row(
            Modifier.padding(top = 10.dp).fillMaxWidth().height(CIBLE).clip(RoundedCornerShape(12.dp)).background(Couleurs.teinte(Couleurs.cyan, 0.16f))
                .border(1.dp, Couleurs.cyan.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                .cible("Chercher une adresse") { v.etat.ouvreChercher(SorteRecherche.Destination) }.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PictoTrace(TracesRoute.CHERCHER, Couleurs.cyan, 20.dp)
            Texte("Chercher une adresse", 16, Couleurs.cyan, lignes = 1, modifier = Modifier.padding(start = 10.dp))
        }
        val favoris = r.boutons.boutons.filter { it.bouton == Bouton.Maison || it.bouton == Bouton.Travail }
        if (favoris.isNotEmpty()) Row(Modifier.padding(top = 8.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (b in favoris) {
                Row(
                    Modifier.weight(1f).height(CIBLE).clip(RoundedCornerShape(12.dp)).background(Couleurs.carte2)
                        .cible(b.nom, actif = b.action != null) { b.action?.let { actionGps(v, r, it) } }.padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    val k = if (b.action != null) Couleurs.texte else Couleurs.sourd
                    PictoTrace(TracesRoute.duBouton(b.picto), if (b.action != null) Couleurs.cyan else Couleurs.sourd, 18.dp)
                    Texte(b.nom, 15, k, lignes = 1, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
        r.guidage.attente?.let { Texte(it, 14, Couleurs.ambre, lignes = 3, modifier = Modifier.padding(top = 8.dp)) }
        val recents = LieuxRecents.montres(r.recents)
        if (recents.isNotEmpty() && r.guidage.attente == null) {
            Texte("DERNIERS LIEUX", 12, Couleurs.sourd, lignes = 1, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
            for (l in recents) {
                Row(
                    Modifier.fillMaxWidth().height(CIBLE).cible("Aller à ${l.nom}") { v.geste(GesteAutoradio.Trajet(GesteTrajet.Aller(l.lat, l.lon, l.nom))) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Picto(Icone.Horloge, Couleurs.sourd, 16.dp)
                    Texte(l.nom, 15, lignes = 1, modifier = Modifier.padding(start = 8.dp).weight(1f))
                    if (l.detail.isNotEmpty()) Texte(l.detail, 13, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 6.dp))
                }
            }
        } else if (r.guidage.attente == null) {
            Texte(LieuxRecents.SANS_AUCUN, 14, Couleurs.pale, lignes = 2, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

/** L'offre d'itinéraires du téléphone : « Vers … », la météo à l'arrivée, « Annuler la destination » (croquis 68, écran 5). */
@Composable
private fun VersDestination(v: Vue, r: RouteVue, titre: String, modifier: Modifier) {
    Carte(modifier) {
        val nom = r.guidage.trame?.destination?.nom?.takeIf { it.isNotBlank() && it != "destination" }
        Texte(nom?.let { "Vers $it" } ?: titre, 22, poids = FontWeight.Light, lignes = 2)
        Texte("Le téléphone a calculé les itinéraires. Touchez-en un, ou dites « le deuxième ».", 14, Couleurs.pale, lignes = 3, modifier = Modifier.padding(top = 8.dp))
        r.meteoArrivee?.let {
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                PictoTrace(TracesRoute.PLUIE, Couleurs.bleu, 18.dp)
                Texte(it, 14, lignes = 1, modifier = Modifier.padding(start = 6.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        Bouton("Annuler la destination", Icone.Fermer, Couleurs.rouge, Modifier.fillMaxWidth()) { v.geste(GesteAutoradio.Trajet(GesteTrajet.Arreter)) }
    }
}

/** Sans téléphone et sans trajet : la rue et la ville où l'on roule, d'après le GPS de l'autoradio. */
@Composable
private fun SurLaRoute(v: Vue, r: RouteVue, modifier: Modifier) {
    val s = r.guidage.surLaRoute
    Carte(modifier) {
        Titre("Sur la route")
        Texte(s?.rue?.ifEmpty { null } ?: "Position inconnue", 22, poids = FontWeight.Light, lignes = 2)
        s?.ville?.takeIf { it.isNotEmpty() }?.let { Texte(it, 15, Couleurs.pale, lignes = 1, modifier = Modifier.padding(top = 4.dp)) }
        Spacer(Modifier.weight(1f))
        Bouton("Chercher une adresse", null, Couleurs.cyan, Modifier.fillMaxWidth()) { v.etat.ouvreChercher(SorteRecherche.Destination) }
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

@Composable
private fun Milieu(v: Vue, r: RouteVue, modifier: Modifier) {
    val encart = r.igor.encart
    if (encart != null) {
        EncartIgor(encart, r.igor.encartReste, modifier) { a ->
            v.geste(GesteAutoradio.ActionEncart(encart.cle, a))
            // « Voir le carnet » : l'onglet Carnet (l'hôte le relit).
            if (a == work.igor.voiture.igor.ActionIgor.VoirCarnet) v.etat.va(Onglet.Carnet)
        }
        return
    }
    VueMilieuRoute(
        r.milieu, r.croisiere, modifier, r.moteur,
        itineraires = { vue, m -> ChoixItineraires(vue, { n -> v.geste(GesteAutoradio.Itineraire(n)) }, r.meteoArrivee, m) },
        jonction = { j, m -> CadreJonctionEnchaine(j.vue, m, couleurTronconRoute(r.guidage.etape != null)) },
        dernierTrajet = { m -> CarteTrajet(v, r, m) },
    )
}

@Composable
private fun ColonneDroite(v: Vue, r: RouteVue, horsLigne: VueHorsLigne?, modifier: Modifier) {
    if (horsLigne != null) {
        EncartHorsLigne(horsLigne, modifier)
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CarteTelephone(v, Modifier.fillMaxWidth())
        CarteMessages(v, Modifier.fillMaxWidth().weight(1f))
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

@Composable
private fun Chiffre(nom: String, valeur: String, unite: String) {
    Column {
        Texte(nom, 14, Couleurs.pale, lignes = 1)
        Grand(valeur, unite)
    }
}

@Composable
private fun CarteTrajet(v: Vue, r: RouteVue, modifier: Modifier) {
    val t = Regles.trajet(v.voiture, v.carnet, v.zone)
    Carte(modifier) {
        Titre(t?.titre ?: "Dernier trajet", t?.droite ?: "")
        PastillePauses(r.pauses, Modifier.padding(top = 2.dp))
        if (t == null) {
            Texte("Aucun trajet enregistré", 20, Couleurs.pale, modifier = Modifier.padding(top = 8.dp))
        } else {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                Chiffre("distance", Textes.nombre(t.distanceKm, 1), "km")
                Chiffre("durée", Textes.nombre(t.dureeMin), "min")
                Chiffre("conso", Textes.nombre(t.litres, 1), "L")
            }
            if (t.eur != null) {
                Box(Modifier.padding(top = 16.dp)) { Chiffre("coût", Textes.nombre(t.eur, 2), "€") }
            }
        }
        Spacer(Modifier.weight(1f))
        val e = Regles.prochaineEcheance(v.carnet)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Couleurs.carte2).padding(horizontal = 14.dp, vertical = 10.dp)) {
            Texte("prochaine échéance", 14, Couleurs.pale, lignes = 1)
            if (e != null) Texte("${e.nom} · ${Regles.resteEcheance(e)}", 26, Couleurs.de(Regles.niveau(e.etat)), androidx.compose.ui.text.font.FontWeight.Light, lignes = 1)
            else Texte(Regles.phraseCarnet(v.reglages.refusCarnet), 20, if (v.reglages.refusCarnet == null) Couleurs.pale else Couleurs.ambre, lignes = 1)
        }
    }
}

@Composable
private fun CarteTelephone(v: Vue, modifier: Modifier) {
    val e = SocleTelephone.etat(v.telephone)
    val vert = e.ton == SocleTelephone.Ton.Vert
    val couleur = if (vert) Couleurs.vert else Couleurs.ambre
    Carte(modifier, bord = if (vert) null else Couleurs.ambre.copy(alpha = 0.6f), pointille = true) {
        Titre("Téléphone", e.titre, couleur)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Picto(if (v.telephone?.present == true) Icone.Telephone else Icone.TelephonePose, couleur, 34.dp)
            Texte(e.texte, 18, modifier = Modifier.padding(start = 12.dp), lignes = 2)
        }
        // « Ouvrir la navigation » n'est plus ici : la navigation de l'autoradio est un lanceur du bas (croquis 68).
    }
}

@Composable
private fun CarteMessages(v: Vue, modifier: Modifier) {
    val t = v.telephone
    val m = Regles.musique(v.reglages.musiqueLocale, t?.musique)
    // Sans l'accès aux notifications, la musique de l'autoradio (Deezer…) n'est pas visible : on le dit, et on y mène.
    val autoriser = !v.reglages.accesMusique && m?.joue != true
    Carte(modifier) {
        val aLire = (t?.messages ?: 0) > 0
        // Avec des messages, toucher la carte (tout sauf les boutons de la musique) les fait lire à voix haute ;
        // la carte ne montre que qui et l'application, jamais le texte.
        // La zone touchable est posée sous le contenu (et non autour) : les textes gardent leur propre lecture pour TalkBack.
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (aLire) Box(Modifier.matchParentSize().semantics { contentDescription = "Lire mes messages" }.clickable(onClickLabel = "Lire mes messages", role = Role.Button) { v.geste(GesteAutoradio.LireMessages) })
            Column(Modifier.fillMaxSize()) {
                Titre("Messages · ${t?.messages ?: 0}", if (aLire) "lire ›" else if (t?.lectureAuto == true) "lecture auto" else "lecture auto coupée", if (aLire) Couleurs.cyan else Couleurs.pale)
                Texte(t?.dernierMessage ?: "Aucun message récent", 16, if (t?.dernierMessage != null) Couleurs.texte else Couleurs.pale, lignes = 1)
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (autoriser) {
                        Column(Modifier.weight(1f).cible("Autoriser Igor à voir la musique") { v.geste(GesteAutoradio.Systeme(EcranSysteme.AccesNotifications)) }) {
                            Texte("Musique", 14, Couleurs.pale, androidx.compose.ui.text.font.FontWeight.Medium, lignes = 1)
                            Texte("Autoriser Igor à voir la musique ›", 17, Couleurs.ambre, lignes = 1)
                        }
                    } else Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Texte(listOfNotNull("Musique", m?.source).joinToString(" · "), 14, Couleurs.pale, androidx.compose.ui.text.font.FontWeight.Medium, lignes = 1)
                        Texte(m?.titre ?: "Pas de musique", 17, lignes = 1)
                        if (!m?.artiste.isNullOrBlank()) Texte(m!!.artiste!!, 14, Couleurs.pale, lignes = 1)
                    }
                }
            }
        }
        // Les trois boutons se partagent toute la largeur de la carte (retour du 18 déc. 2026).
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BoutonPicto("Morceau précédent", Icone.Precedent, modifier = Modifier.weight(1f), large = true) { v.geste(GesteAutoradio.Musique(CommandeMusique.Precedent)) }
            BoutonPicto(if (m?.joue == true) "Pause" else "Lecture", if (m?.joue == true) Icone.Pause else Icone.Lecture, Couleurs.violet, Modifier.weight(1f), large = true) { v.geste(GesteAutoradio.Musique(CommandeMusique.LecturePause)) }
            BoutonPicto("Morceau suivant", Icone.Suivant, modifier = Modifier.weight(1f), large = true) { v.geste(GesteAutoradio.Musique(CommandeMusique.Suivant)) }
        }
    }
}

/** Croquis 57, planche 16 : toutes les applications de l'autoradio, et le retour. */
@Composable
internal fun EcranPlus(v: Vue) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp)) {
        val hauteur = ((maxHeight - 20.dp) / 3).coerceAtLeast(CIBLE)
        val tuiles: List<Pair<ApplicationVue?, String>> =
            listOf<Pair<ApplicationVue?, String>>(null to "Téléphone") + v.reglages.applications.map { it to it.nom } +
                // Igor est l'écran d'accueil : la sortie vers le lanceur d'origine reste toujours à portée.
                (if (v.allume(Interrupteur.EcranAccueil)) listOf(null to ANCIEN_ACCUEIL) else emptyList()) + listOf(null to "Retour")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (rang in tuiles.chunked(5)) {
                Row(Modifier.fillMaxWidth().height(hauteur), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for ((a, nom) in rang) {
                        val m = Modifier.weight(1f).fillMaxHeight()
                        when {
                            a != null -> Tuile(nom, m, icone(a.genre), centre = true) { v.geste(GesteAutoradio.OuvrirApplication(a.id)) }
                            nom == "Retour" -> Tuile(nom, m, Icone.Retour, centre = true) { v.etat.plus = false }
                            nom == ANCIEN_ACCUEIL -> Tuile(nom, m, Icone.Ecran, centre = true) { v.geste(GesteAutoradio.AncienAccueil) }
                            else -> Tuile(nom, m, Icone.Telephone, centre = true) { v.geste(GesteAutoradio.OuvrirTelephone) }
                        }
                    }
                    repeat(5 - rang.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private const val ANCIEN_ACCUEIL = "Ancien écran d'accueil"
